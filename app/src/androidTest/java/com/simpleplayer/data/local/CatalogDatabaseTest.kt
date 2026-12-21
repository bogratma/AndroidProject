package com.simpleplayer.data.local

import androidx.room.Room
import com.simpleplayer.search.domain.SearchTracksUseCase
import com.simpleplayer.search.domain.TrackRepository
import com.simpleplayer.data.settings.CatalogSettings
import kotlinx.coroutines.flow.flowOf
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.simpleplayer.data.local.entity.TrackEditEntity
import com.simpleplayer.data.local.entity.SyncTaskEntity
import com.simpleplayer.data.sync.SyncStatus
import com.simpleplayer.search.domain.Track
import com.simpleplayer.search.domain.CatalogError
import com.simpleplayer.search.domain.CatalogException
import com.simpleplayer.search.domain.CACHE_LIFETIME_MILLIS
import com.simpleplayer.search.domain.CatalogQuery
import com.simpleplayer.data.repository.DefaultTrackRepository
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CatalogDatabaseTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun migratesVersionOneAndKeepsTracksAndArtists() = runBlocking {
        val name = "catalog-migration-test.db"
        context.deleteDatabase(name)
        try {
            context.openOrCreateDatabase(name, 0, null).use { old ->
                old.execSQL("CREATE TABLE artists (name TEXT NOT NULL PRIMARY KEY)")
                old.execSQL("""
                    CREATE TABLE tracks (
                        id INTEGER NOT NULL PRIMARY KEY, title TEXT NOT NULL, artistName TEXT NOT NULL,
                        FOREIGN KEY(artistName) REFERENCES artists(name) ON UPDATE NO ACTION ON DELETE NO ACTION
                    )
                """.trimIndent())
                old.execSQL("CREATE INDEX index_tracks_artistName ON tracks (artistName)")
                old.execSQL("INSERT INTO artists VALUES ('Artist')")
                old.execSQL("INSERT INTO tracks VALUES (42, 'Night Jazz', 'Artist')")
                old.version = 1
            }

            Room.databaseBuilder(context, CatalogDatabase::class.java, name)
                .addMigrations(CatalogDatabase.MIGRATION_1_2, CatalogDatabase.MIGRATION_2_3, CatalogDatabase.MIGRATION_3_4).build().useDatabase { database ->
                    val track = database.catalog().observeTrack(42).first()
                    assertEquals(Track(42, "Night Jazz", "Artist"), track?.toTrack())
                    database.catalog().saveEdit(TrackEditEntity(42, "Local title", "Local artist"))
                    assertEquals("Local title", database.catalog().observeTrack(42).first()?.title)
                    val dao = database.syncTasks()
                    dao.insert(SyncTaskEntity("migration-test", 1, searchText = "rock", ascending = false))
                    dao.update("migration-test", SyncStatus.RUNNING, 50, 1)
                    assertEquals(50, dao.observe("migration-test").first()?.progress)
                    assertEquals("rock", dao.find("migration-test")?.searchText)
                    assertEquals(false, dao.find("migration-test")?.ascending)
                    dao.finish("migration-test", SyncStatus.CANCELLED)
                    dao.update("migration-test", SyncStatus.SUCCEEDED, 100, 1)
                    assertEquals(SyncStatus.CANCELLED, dao.find("migration-test")?.status)
                }
        } finally {
            context.deleteDatabase(name)
        }
        Unit
    }

    @Test
    fun manualSearchGraphReadsSavedTracksOffline() = runBlocking {
        Room.inMemoryDatabaseBuilder(context, CatalogDatabase::class.java).build().useDatabase { database ->
            val remote = TestRemote()
            val repository: TrackRepository = DefaultTrackRepository(database, remote, "test")
            val settings = CatalogSettings(context)
            val search = SearchTracksUseCase(repository, settings, flowOf(false))

            repository.refresh(CatalogQuery("jazz", true))
            val (query, online) = search.queries(flowOf("")).first()
            val result = search(query, online).first()
            assertEquals(listOf(42), result.tracks.map(Track::id))
            assertEquals(null, result.nextOffset)
            assertEquals(1, remote.requests)
        }
    }

    @Test
    fun preservesCacheOnNetworkFailureAndRefreshesStaleData() = runBlocking {
        val name = "catalog-offline-test.db"
        val query = CatalogQuery("jazz", true)
        val fake = TestRemote()
        var now = 1_000L
        context.deleteDatabase(name)
        try {
            Room.databaseBuilder(context, CatalogDatabase::class.java, name).build().useDatabase { database ->
                val repository = DefaultTrackRepository(database, fake, "test") { now }
                repository.refresh(query)
                assertEquals(listOf(42), repository.observe(query).first().tracks.map(Track::id))
                assertFalse(repository.observe(query).first().isStale(now))
                repository.refreshIfStale(query)
                assertEquals(1, fake.requests)
            }

            now += CACHE_LIFETIME_MILLIS
            fake.failure = CatalogException(CatalogError.Connection)
            Room.databaseBuilder(context, CatalogDatabase::class.java, name).build().useDatabase { database ->
                val repository = DefaultTrackRepository(database, fake, "test") { now }
                val cache = repository.observe(query).first()
                assertEquals(listOf(42), cache.tracks.map(Track::id))
                assertTrue(cache.isStale(now))
                assertEquals(listOf(42), repository.observe(CatalogQuery("night", true)).first().localMatches.map(Track::id))
                try {
                    repository.refreshIfStale(query)
                    error("Expected connection error")
                } catch (failure: CatalogException) {
                    assertEquals(CatalogError.Connection, failure.error)
                }
                assertEquals(listOf(42), repository.observe(query).first().tracks.map(Track::id))
                fake.failure = null
                fake.tracks = listOf(Track(43, "Evening Jazz", "New Artist"))
                repository.refreshIfStale(query)
                val refreshed = repository.observe(query).first()
                assertEquals(listOf(43), refreshed.tracks.map(Track::id))
                assertEquals(now, refreshed.syncedAt)
            }
        } finally {
            context.deleteDatabase(name)
        }
        Unit
    }

    @Test
    fun pageWritesAreAtomicAndRoomEmitsLocalEdits() = runBlocking {
        Room.inMemoryDatabaseBuilder(context, CatalogDatabase::class.java).build().useDatabase { database ->
            val fake = TestRemote()
            val repository = DefaultTrackRepository(database, fake, "test")
            val query = CatalogQuery("", true)
            repository.refresh(query)
            val updates = Channel<List<Track>>(Channel.UNLIMITED)
            val observer = launch {
                repository.observe(query).map { it.tracks }.distinctUntilChanged().collect { updates.send(it) }
            }
            try {
                withTimeout(5_000) {
                    assertEquals("Night Jazz", updates.receive().single().title)
                    repository.updateLocalTrack(Track(42, "My local title", "My artist"))
                    assertEquals("My local title", updates.receive().single().title)
                }
            } finally {
                observer.cancelAndJoin()
            }

            database.openHelper.writableDatabase.execSQL("""
                CREATE TRIGGER reject_test_page BEFORE INSERT ON catalog_entries
                WHEN NEW.trackId = 43 BEGIN SELECT RAISE(ABORT, 'test failure'); END
            """.trimIndent())
            fake.tracks = listOf(Track(43, "Evening Jazz", "New Artist"))
            assertTrue(runCatching { repository.refresh(query) }.isFailure)
            assertEquals(listOf(42), repository.observe(query).first().tracks.map(Track::id))
            assertEquals(null, repository.observeTrack(43).first())
            database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM artists").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
        }
        Unit
    }

    private inline fun <T> CatalogDatabase.useDatabase(block: (CatalogDatabase) -> T): T {
        try {
            return block(this)
        } finally {
            close()
        }
    }
}

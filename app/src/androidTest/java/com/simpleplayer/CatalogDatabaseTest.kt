package com.simpleplayer

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
                .addMigrations(CatalogDatabase.MIGRATION_1_2).build().useDatabase { database ->
                    val track = database.catalog().observeTrack(42).first()
                    assertEquals(Track(42, "Night Jazz", "Artist"), track?.toTrack())
                    database.catalog().saveEdit(TrackEditEntity(42, "Local title", "Local artist"))
                    assertEquals("Local title", database.catalog().observeTrack(42).first()?.title)
                }
        } finally {
            context.deleteDatabase(name)
        }
        Unit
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
                val repository = TrackRepository(database, fake, "test") { now }
                repository.refresh(query)
                assertEquals(listOf(42), repository.observe(query).first().tracks.map(Track::id))
                assertFalse(repository.observe(query).first().isStale(now))
                repository.refreshIfStale(query)
                assertEquals(1, fake.requests)
            }

            now += CACHE_LIFETIME_MILLIS
            fake.failure = CatalogException(CatalogError.Connection)
            Room.databaseBuilder(context, CatalogDatabase::class.java, name).build().useDatabase { database ->
                val repository = TrackRepository(database, fake, "test") { now }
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
            val repository = TrackRepository(database, fake, "test")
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

            // Abort the final write after the artist and track were inserted.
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

    private class TestRemote : CatalogRemote {
        var tracks = listOf(Track(42, "Night Jazz", "Artist"))
        var failure: CatalogException? = null
        var requests = 0

        override suspend fun search(query: String, ascending: Boolean, offset: Int, limit: Int): TrackPage {
            requests++
            failure?.let { throw it }
            return TrackPage(tracks, nextOffset = null)
        }

        override suspend fun track(id: Int) = tracks.first { it.id == id }
    }
}

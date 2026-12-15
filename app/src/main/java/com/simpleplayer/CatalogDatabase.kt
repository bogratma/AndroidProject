package com.simpleplayer

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "artists")
internal data class ArtistEntity(@PrimaryKey val name: String)

@Entity(
    tableName = "tracks",
    foreignKeys = [ForeignKey(
        entity = ArtistEntity::class, parentColumns = ["name"], childColumns = ["artistName"]
    )],
    indices = [Index("artistName")]
)
internal data class TrackEntity(@PrimaryKey val id: Int, val title: String, val artistName: String)

@Entity(
    tableName = "track_edits",
    foreignKeys = [ForeignKey(
        entity = TrackEntity::class, parentColumns = ["id"], childColumns = ["trackId"],
        onDelete = ForeignKey.CASCADE
    )]
)
internal data class TrackEditEntity(@PrimaryKey val trackId: Int, val title: String, val artist: String)

@Entity(tableName = "catalog_searches")
internal data class CatalogSearchEntity(
    @PrimaryKey val key: String,
    val syncedAt: Long,
    val nextOffset: Int?
)

@Entity(
    tableName = "catalog_entries",
    primaryKeys = ["searchKey", "trackId"],
    foreignKeys = [
        ForeignKey(
            entity = CatalogSearchEntity::class, parentColumns = ["key"], childColumns = ["searchKey"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TrackEntity::class, parentColumns = ["id"], childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("trackId")]
)
internal data class CatalogEntryEntity(val searchKey: String, val trackId: Int, val position: Int)

internal data class CachedTrack(val id: Int, val title: String, val artist: String) {
    fun toTrack() = Track(id, title, artist)
}

internal data class CachedPageRow(
    val syncedAt: Long,
    val nextOffset: Int?,
    @Embedded val track: CachedTrack?
)

@Dao
internal interface CatalogDao {
    @Query(value = "SELECT t.id, COALESCE(e.title, t.title) AS title, COALESCE(e.artist, a.name) AS artist FROM tracks t JOIN artists a ON a.name = t.artistName LEFT JOIN track_edits e ON e.trackId = t.id")
    fun observeTracks(): Flow<List<CachedTrack>>

    @Query(value = "SELECT t.id, COALESCE(e.title, t.title) AS title, COALESCE(e.artist, a.name) AS artist FROM tracks t JOIN artists a ON a.name = t.artistName LEFT JOIN track_edits e ON e.trackId = t.id WHERE t.id = :id")
    fun observeTrack(id: Int): Flow<CachedTrack?>

    @Query(value = "SELECT EXISTS(SELECT 1 FROM tracks WHERE id = :id)")
    suspend fun hasTrack(id: Int): Boolean

    @Query(value = """
        SELECT s.syncedAt, s.nextOffset, t.id, COALESCE(e.title, t.title) AS title, COALESCE(e.artist, a.name) AS artist
        FROM catalog_searches s
        LEFT JOIN catalog_entries p ON p.searchKey = s.[key]
        LEFT JOIN tracks t ON t.id = p.trackId
        LEFT JOIN artists a ON a.name = t.artistName
        LEFT JOIN track_edits e ON e.trackId = t.id
        WHERE s.[key] = :key
        ORDER BY p.position
    """)
    fun observePage(key: String): Flow<List<CachedPageRow>>

    @Query(value = "SELECT * FROM catalog_searches WHERE [key] = :key")
    suspend fun findSearch(key: String): CatalogSearchEntity?

    @Query(value = "SELECT COALESCE(MAX(position) + 1, 0) FROM catalog_entries WHERE searchKey = :key")
    suspend fun nextPosition(key: String): Int

    @Query(value = "DELETE FROM catalog_entries WHERE searchKey = :key")
    suspend fun clearEntries(key: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertArtists(artists: List<ArtistEntity>)

    @Upsert
    suspend fun upsertTracks(tracks: List<TrackEntity>)

    @Upsert
    suspend fun upsertSearch(search: CatalogSearchEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEntries(entries: List<CatalogEntryEntity>)

    @Upsert
    suspend fun saveEdit(edit: TrackEditEntity)
}

@Database(
    entities = [ArtistEntity::class, TrackEntity::class, TrackEditEntity::class,
        CatalogSearchEntity::class, CatalogEntryEntity::class],
    version = 2,
    exportSchema = true
)
internal abstract class CatalogDatabase : RoomDatabase() {
    abstract fun catalog(): CatalogDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS track_edits (
                        trackId INTEGER NOT NULL PRIMARY KEY, title TEXT NOT NULL, artist TEXT NOT NULL,
                        FOREIGN KEY(trackId) REFERENCES tracks(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS catalog_searches (
                        [key] TEXT NOT NULL PRIMARY KEY, syncedAt INTEGER NOT NULL, nextOffset INTEGER
                    )
                """.trimIndent())
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS catalog_entries (
                        searchKey TEXT NOT NULL, trackId INTEGER NOT NULL, position INTEGER NOT NULL,
                        PRIMARY KEY(searchKey, trackId),
                        FOREIGN KEY(searchKey) REFERENCES catalog_searches([key]) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(trackId) REFERENCES tracks(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_catalog_entries_trackId ON catalog_entries(trackId)")
            }
        }
    }
}

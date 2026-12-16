package com.simpleplayer.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.simpleplayer.data.local.entity.ArtistEntity
import com.simpleplayer.data.local.entity.CatalogEntryEntity
import com.simpleplayer.data.local.entity.CatalogSearchEntity
import com.simpleplayer.data.local.entity.TrackEditEntity
import com.simpleplayer.data.local.entity.TrackEntity
import kotlinx.coroutines.flow.Flow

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

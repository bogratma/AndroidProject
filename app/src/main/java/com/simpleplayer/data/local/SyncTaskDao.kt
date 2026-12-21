package com.simpleplayer.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.simpleplayer.data.local.entity.SyncTaskEntity
import com.simpleplayer.data.sync.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
internal interface SyncTaskDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(task: SyncTaskEntity)

    @Query("UPDATE sync_tasks SET searchText = :text, ascending = :ascending WHERE id = :id AND searchText IS NULL")
    suspend fun setQuery(id: String, text: String, ascending: Boolean)

    @Query("SELECT * FROM sync_tasks WHERE id = :id")
    suspend fun find(id: String): SyncTaskEntity?

    @Query("SELECT * FROM sync_tasks WHERE id = :id")
    fun observe(id: String): Flow<SyncTaskEntity?>

    @Query("SELECT * FROM sync_tasks ORDER BY createdAt DESC LIMIT 1")
    fun observeLatest(): Flow<SyncTaskEntity?>

    @Query("""
        UPDATE sync_tasks SET status = :status, progress = :progress, attempt = :attempt,
        error = :error, retryAt = :retryAt
        WHERE id = :id AND status NOT IN ('SUCCEEDED', 'FAILED', 'CANCELLED')
    """)
    suspend fun update(
        id: String, status: SyncStatus, progress: Int, attempt: Int,
        error: String? = null, retryAt: Long = 0
    )

    @Query("""
        UPDATE sync_tasks SET status = :status, progress = CASE WHEN :status = 'SUCCEEDED' THEN 100 ELSE progress END
        WHERE id = :id AND status != :status
    """)
    suspend fun finish(id: String, status: SyncStatus)
}

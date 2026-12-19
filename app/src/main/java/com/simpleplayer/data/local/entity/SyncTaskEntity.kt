package com.simpleplayer.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.simpleplayer.data.sync.SyncStatus

@Entity(tableName = "sync_tasks")
internal data class SyncTaskEntity(
    @PrimaryKey val id: String,
    val createdAt: Long,
    val status: SyncStatus = SyncStatus.QUEUED,
    val progress: Int = 0,
    val attempt: Int = 0,
    val error: String? = null,
    val retryAt: Long = 0,
    val searchText: String? = null,
    val ascending: Boolean? = null
)

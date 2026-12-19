package com.simpleplayer.data.sync

internal enum class SyncStatus {
    QUEUED, RUNNING, RETRYING, SUCCEEDED, FAILED, CANCELLED;

    val finished: Boolean
        get() = this == SUCCEEDED || this == FAILED || this == CANCELLED
}

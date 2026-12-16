package com.simpleplayer.data.local

import androidx.room.Embedded

internal data class CachedPageRow(
    val syncedAt: Long,
    val nextOffset: Int?,
    @Embedded val track: CachedTrack?
)

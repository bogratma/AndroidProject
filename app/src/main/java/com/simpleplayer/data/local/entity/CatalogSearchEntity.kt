package com.simpleplayer.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "catalog_searches")
internal data class CatalogSearchEntity(
    @PrimaryKey val key: String,
    val syncedAt: Long,
    val nextOffset: Int?
)

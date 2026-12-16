package com.simpleplayer.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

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

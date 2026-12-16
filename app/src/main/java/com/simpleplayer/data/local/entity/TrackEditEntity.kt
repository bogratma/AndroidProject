package com.simpleplayer.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

@Entity(
    tableName = "track_edits",
    foreignKeys = [ForeignKey(
        entity = TrackEntity::class, parentColumns = ["id"], childColumns = ["trackId"],
        onDelete = ForeignKey.CASCADE
    )]
)
internal data class TrackEditEntity(@PrimaryKey val trackId: Int, val title: String, val artist: String)

package com.simpleplayer.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "tracks",
    foreignKeys = [ForeignKey(
        entity = ArtistEntity::class, parentColumns = ["name"], childColumns = ["artistName"]
    )],
    indices = [Index("artistName")]
)
internal data class TrackEntity(@PrimaryKey val id: Int, val title: String, val artistName: String)

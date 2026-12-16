package com.simpleplayer.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "artists")
internal data class ArtistEntity(@PrimaryKey val name: String)

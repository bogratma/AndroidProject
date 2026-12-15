package com.simpleplayer

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class JamendoTrack(
    val id: String,
    val name: String,
    @SerialName("artist_name") val artist: String,
    val audio: String? = null
)

package com.simpleplayer.data.remote.jamendo.dto

import kotlinx.serialization.Serializable

@Serializable
internal data class JamendoResponse(
    val headers: JamendoHeaders,
    val results: List<JamendoTrack>? = null
)

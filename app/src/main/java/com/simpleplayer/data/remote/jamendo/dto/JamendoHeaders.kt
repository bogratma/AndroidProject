package com.simpleplayer.data.remote.jamendo.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class JamendoHeaders(
    val code: Int,
    @SerialName("results_fullcount") val total: Int? = null
)

package com.simpleplayer.navigation.routes

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("com.simpleplayer.TrackEdit")
data class TrackEdit(
    val trackId: Int
) : NavKey

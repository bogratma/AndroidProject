package com.simpleplayer.navigation.routes

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("com.simpleplayer.TrackDetail")
data class TrackDetail(
    val trackId : Int
) : NavKey

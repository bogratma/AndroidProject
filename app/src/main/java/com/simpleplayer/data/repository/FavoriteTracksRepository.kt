package com.simpleplayer.data.repository

import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

internal object FavoriteTracksRepository {
    suspend fun loadFavoriteIds(): Set<Int> {
        delay(450.milliseconds)
        return setOf(2, 4)
    }
}

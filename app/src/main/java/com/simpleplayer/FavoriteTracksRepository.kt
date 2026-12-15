package com.simpleplayer

import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

internal object FavoriteTracksRepository {
    suspend fun loadFavoriteIds(): Set<Int> {
        delay(450.milliseconds)
        return setOf(2, 4)
    }
}

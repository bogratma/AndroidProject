package com.simpleplayer.search.domain

data class CachedCatalog(
    val tracks: List<Track>,
    val localMatches: List<Track>,
    val hasLocalTracks: Boolean,
    val syncedAt: Long?,
    val nextOffset: Int?
) {
    fun isStale(now: Long) = syncedAt == null || now - syncedAt >= CACHE_LIFETIME_MILLIS
}

const val CACHE_LIFETIME_MILLIS = 5 * 60 * 1000L

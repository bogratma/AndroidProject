package com.simpleplayer.search.domain

import kotlinx.coroutines.flow.Flow

interface TrackRepository {
    fun observe(query: CatalogQuery): Flow<CachedCatalog>
    suspend fun needsRefresh(query: CatalogQuery): Boolean
    suspend fun refreshIfStale(query: CatalogQuery)
    suspend fun refresh(query: CatalogQuery, onPageLoaded: suspend () -> Unit = {})
    suspend fun loadNext(query: CatalogQuery)
    fun observeTrack(id: Int): Flow<Track?>
    suspend fun audioUrl(id: Int): String
    suspend fun fetchTrackIfMissing(id: Int)
    suspend fun updateLocalTrack(track: Track)
}

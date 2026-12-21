package com.simpleplayer.search.domain

import kotlinx.coroutines.flow.flowOf

internal class FakeTrackRepository(private val cache: CachedCatalog) : TrackRepository {
    override fun observe(query: CatalogQuery) = flowOf(cache)
    override suspend fun needsRefresh(query: CatalogQuery) = error("Unexpected refresh check")
    override suspend fun refreshIfStale(query: CatalogQuery) = error("Unexpected refresh")
    override suspend fun refresh(query: CatalogQuery, onPageLoaded: suspend () -> Unit) = error("Unexpected refresh")
    override suspend fun loadNext(query: CatalogQuery) = error("Unexpected pagination")
    override fun observeTrack(id: Int) = error("Unexpected lookup")
    override suspend fun audioUrl(id: Int) = error("Unexpected playback")
    override suspend fun fetchTrackIfMissing(id: Int) = error("Unexpected fetch")
    override suspend fun updateLocalTrack(track: Track) = error("Unexpected edit")
}

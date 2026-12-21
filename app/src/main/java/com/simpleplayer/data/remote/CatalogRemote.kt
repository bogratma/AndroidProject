package com.simpleplayer.data.remote

import com.simpleplayer.search.domain.Track

internal interface CatalogRemote {
    suspend fun search(query: String, ascending: Boolean, offset: Int, limit: Int = 20): TrackPage
    suspend fun track(id: Int): Track
}

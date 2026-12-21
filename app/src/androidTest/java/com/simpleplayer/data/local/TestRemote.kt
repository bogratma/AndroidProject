package com.simpleplayer.data.local

import com.simpleplayer.search.domain.Track
import com.simpleplayer.search.domain.CatalogException
import com.simpleplayer.data.remote.CatalogRemote
import com.simpleplayer.data.remote.TrackPage
import kotlinx.coroutines.flow.first

internal class TestRemote : CatalogRemote {
    var tracks = listOf(Track(42, "Night Jazz", "Artist"))
    var failure: CatalogException? = null
    var requests = 0

    override suspend fun search(query: String, ascending: Boolean, offset: Int, limit: Int): TrackPage {
        requests++
        failure?.let { throw it }
        return TrackPage(tracks, nextOffset = null)
    }

    override suspend fun track(id: Int) = tracks.first { it.id == id }
}

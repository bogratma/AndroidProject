package com.simpleplayer.data.remote

import com.simpleplayer.search.domain.Track

internal data class TrackPage(val tracks: List<Track>, val nextOffset: Int?)

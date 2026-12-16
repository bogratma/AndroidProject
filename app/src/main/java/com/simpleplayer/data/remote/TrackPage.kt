package com.simpleplayer.data.remote

import com.simpleplayer.data.model.Track

internal data class TrackPage(val tracks: List<Track>, val nextOffset: Int?)

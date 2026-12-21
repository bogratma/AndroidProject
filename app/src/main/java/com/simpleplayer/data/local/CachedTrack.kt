package com.simpleplayer.data.local

import com.simpleplayer.search.domain.Track

internal data class CachedTrack(val id: Int, val title: String, val artist: String) {
    fun toTrack() = Track(id, title, artist)
}

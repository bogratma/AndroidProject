package com.simpleplayer.data.remote.jamendo

import com.simpleplayer.search.domain.Track
import com.simpleplayer.search.domain.CatalogError
import com.simpleplayer.search.domain.CatalogException
import com.simpleplayer.data.remote.jamendo.dto.JamendoTrack

internal fun JamendoTrack.toTrack(): Track {
    val trackId = id.toIntOrNull()?.takeIf { it > 0 }
        ?: throw CatalogException(CatalogError.InvalidData)
    if (name.isBlank() || artist.isBlank()) throw CatalogException(CatalogError.InvalidData)
    return Track(trackId, name, artist, audio)
}

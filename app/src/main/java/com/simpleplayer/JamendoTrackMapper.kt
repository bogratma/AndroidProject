package com.simpleplayer

internal fun JamendoTrack.toTrack(): Track {
    val trackId = id.toIntOrNull()?.takeIf { it > 0 }
        ?: throw CatalogException(CatalogError.InvalidData)
    if (name.isBlank() || artist.isBlank()) throw CatalogException(CatalogError.InvalidData)
    return Track(trackId, name, artist, audio)
}

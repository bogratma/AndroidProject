package com.simpleplayer

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object TrackRepository {
    private val _tracks = MutableStateFlow<Map<Int, Track>>(emptyMap())
    val tracks = _tracks.asStateFlow()

    private val clientId = BuildConfig.JAMENDO_CLIENT_ID
    private val remote by lazy { JamendoDataSource.create(clientId = clientId) }

    internal suspend fun search(query: String, ascending: Boolean, offset: Int): TrackPage {
        requireClientId()
        val page = remote.search(query, ascending, offset)
        rememberTracks(page.tracks)
        return page
    }

    suspend fun loadTrack(id: Int): Track {
        getTrackById(id)?.let { return it }
        requireClientId()
        return remote.track(id).also { rememberTracks(listOf(it)) }
    }

    fun getTrackById(id: Int): Track? = tracks.value[id]

    fun updateTrack(updatedTrack: Track) {
        _tracks.update { it + (updatedTrack.id to updatedTrack) }
    }

    private fun rememberTracks(incoming: List<Track>) {
        _tracks.update { cached -> incoming.associateBy(Track::id) + cached }
    }

    private fun requireClientId() {
        if (clientId.isBlank()) throw CatalogException(CatalogError.Configuration)
    }
}

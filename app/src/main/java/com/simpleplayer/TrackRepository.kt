package com.simpleplayer

import java.io.IOException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlin.time.Duration.Companion.milliseconds

object TrackRepository {
    private val _tracks = MutableStateFlow(demoTracks)

    val tracks = _tracks.asStateFlow()

    fun search(query: String, ascending: Boolean): Flow<SearchResult> = flow {
        val (initialTracks, favoriteIds) = coroutineScope {
            val catalog = async { loadCatalog(query) }
            val favorites = async { FavoriteTracksRepository.loadFavoriteIds() }
            catalog.await() to favorites.await()
        }

        emitAll(
            tracks
                .onStart { emit(initialTracks) }
                .distinctUntilChanged()
                .map { catalog ->
                    val matches = catalog.filter { track ->
                        track.title.contains(query, ignoreCase = true) ||
                            track.artist.contains(query, ignoreCase = true)
                    }
                    val sorted = matches.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
                    when {
                        catalog.isEmpty() -> SearchResult.Empty
                        matches.isEmpty() -> SearchResult.EmptySearch
                        else -> SearchResult.Content(
                            tracks = if (ascending) sorted else sorted.asReversed(),
                            favoriteIds = favoriteIds
                        )
                    }
                }
        )
    }

    private suspend fun loadCatalog(query: String): List<Track> {
        delay(650.milliseconds)
        if (query.equals("error", ignoreCase = true)) throw IOException("Demo catalog failure")
        return tracks.value
    }

    fun getTrackById(id: Int): Track? {
        return _tracks.value.find { track ->
            track.id == id
        }
    }
    fun updateTrack(updatedTrack: Track) {
        _tracks.update { currentTracks ->
            currentTracks.map { track ->
                if (track.id == updatedTrack.id) {
                    updatedTrack
                } else {
                    track
                }
            }
        }
    }
}

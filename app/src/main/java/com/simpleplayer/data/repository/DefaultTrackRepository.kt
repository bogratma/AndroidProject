package com.simpleplayer.data.repository

import com.simpleplayer.search.domain.TrackRepository
import com.simpleplayer.search.domain.CachedCatalog
import com.simpleplayer.search.domain.CatalogQuery
import com.simpleplayer.search.domain.CACHE_LIFETIME_MILLIS
import androidx.room.withTransaction
import com.simpleplayer.data.local.CachedTrack
import com.simpleplayer.data.local.CatalogDatabase
import com.simpleplayer.data.local.entity.ArtistEntity
import com.simpleplayer.data.local.entity.CatalogEntryEntity
import com.simpleplayer.data.local.entity.CatalogSearchEntity
import com.simpleplayer.data.local.entity.TrackEditEntity
import com.simpleplayer.data.local.entity.TrackEntity
import com.simpleplayer.search.domain.Track
import com.simpleplayer.search.domain.CatalogError
import com.simpleplayer.search.domain.CatalogException
import com.simpleplayer.data.remote.CatalogRemote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class DefaultTrackRepository(
    private val database: CatalogDatabase,
    private val remote: CatalogRemote,
    private val clientId: String,
    private val now: () -> Long = System::currentTimeMillis
) : TrackRepository {
    private val local = database.catalog()
    private val pageLock = Mutex()

    override fun observe(query: CatalogQuery) = combine(
        local.observePage(query.key),
        local.observeTracks()
    ) { rows, allTracks ->
        val order = compareBy<Track, String>(String.CASE_INSENSITIVE_ORDER) { it.title }
        val matches = allTracks.asSequence()
            .map(CachedTrack::toTrack)
            .filter { it.title.contains(query.text, ignoreCase = true) }
            .sortedWith(if (query.ascending) order.thenBy { it.id } else order.reversed().thenBy { it.id })
            .toList()
        CachedCatalog(
            tracks = if (rows.isEmpty()) matches else rows.mapNotNull { it.track?.toTrack() },
            localMatches = matches,
            hasLocalTracks = allTracks.isNotEmpty(),
            syncedAt = rows.firstOrNull()?.syncedAt,
            nextOffset = rows.firstOrNull()?.nextOffset
        )
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    override suspend fun needsRefresh(query: CatalogQuery): Boolean {
        val syncedAt = local.findSearch(query.key)?.syncedAt
        return syncedAt == null || now() - syncedAt >= CACHE_LIFETIME_MILLIS
    }

    override suspend fun refreshIfStale(query: CatalogQuery) = pageLock.withLock {
        if (needsRefresh(query)) {
            writePage(query, previous = null)
        }
    }

    override suspend fun refresh(
        query: CatalogQuery,
        onPageLoaded: suspend () -> Unit
    ) = pageLock.withLock {
        writePage(query, previous = null, onPageLoaded = onPageLoaded)
    }

    override suspend fun loadNext(query: CatalogQuery) = pageLock.withLock {
        val previous = local.findSearch(query.key)
        if (previous?.nextOffset != null) writePage(query, previous)
    }

    private suspend fun writePage(
        query: CatalogQuery,
        previous: CatalogSearchEntity?,
        onPageLoaded: suspend () -> Unit = {}
    ) {
        requireClientId()
        val page = remote.search(query.text, query.ascending, previous?.nextOffset ?: 0)
        onPageLoaded()
        database.withTransaction {
            storeTracks(page.tracks)
            local.upsertSearch(CatalogSearchEntity(query.key, previous?.syncedAt ?: now(), page.nextOffset))
            if (previous == null) local.clearEntries(query.key)
            val start = local.nextPosition(query.key)
            local.insertEntries(page.tracks.mapIndexed { index, track ->
                CatalogEntryEntity(query.key, track.id, start + index)
            })
        }
    }

    override fun observeTrack(id: Int) = local.observeTrack(id).map { it?.toTrack() }

    override suspend fun audioUrl(id: Int): String {
        requireClientId()
        return remote.track(id).audioUrl?.takeIf { it.startsWith("https://") }
            ?: throw CatalogException(CatalogError.InvalidData)
    }

    override suspend fun fetchTrackIfMissing(id: Int) {
        if (local.hasTrack(id)) return
        requireClientId()
        val track = remote.track(id)
        database.withTransaction { storeTracks(listOf(track)) }
    }

    override suspend fun updateLocalTrack(track: Track) {
        local.saveEdit(TrackEditEntity(track.id, track.title, track.artist))
    }

    private suspend fun storeTracks(tracks: List<Track>) {
        local.insertArtists(tracks.map { ArtistEntity(it.artist) }.distinct())
        local.upsertTracks(tracks.map { TrackEntity(it.id, it.title, it.artist) })
    }

    private fun requireClientId() {
        if (clientId.isBlank()) throw CatalogException(CatalogError.Configuration)
    }
}

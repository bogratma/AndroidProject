package com.simpleplayer

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.room.Room
import androidx.room.withTransaction
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class CatalogQuery(val text: String, val ascending: Boolean) {
    val key: String get() = "$ascending:${text.lowercase(Locale.ROOT)}"
}

internal data class CachedCatalog(
    val tracks: List<Track>,
    val localMatches: List<Track>,
    val hasLocalTracks: Boolean,
    val syncedAt: Long?,
    val nextOffset: Int?
) {
    fun isStale(now: Long) = syncedAt == null || now - syncedAt >= CACHE_LIFETIME_MILLIS
}

internal const val CACHE_LIFETIME_MILLIS = 5 * 60 * 1000L

internal class TrackRepository(
    private val database: CatalogDatabase,
    private val remote: CatalogRemote,
    private val clientId: String,
    private val now: () -> Long = System::currentTimeMillis
) {
    private val local = database.catalog()
    private val pageLock = Mutex()

    fun observe(query: CatalogQuery) = combine(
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

    suspend fun needsRefresh(query: CatalogQuery): Boolean {
        val syncedAt = local.findSearch(query.key)?.syncedAt
        return syncedAt == null || now() - syncedAt >= CACHE_LIFETIME_MILLIS
    }

    suspend fun refreshIfStale(query: CatalogQuery) = pageLock.withLock {
        if (needsRefresh(query)) {
            writePage(query, previous = null)
        }
    }

    suspend fun refresh(query: CatalogQuery) = pageLock.withLock {
        writePage(query, previous = null)
    }

    suspend fun loadNext(query: CatalogQuery) = pageLock.withLock {
        val previous = local.findSearch(query.key)
        if (previous?.nextOffset != null) writePage(query, previous)
    }

    private suspend fun writePage(query: CatalogQuery, previous: CatalogSearchEntity?) {
        requireClientId()
        val page = remote.search(query.text, query.ascending, previous?.nextOffset ?: 0)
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

    fun observeTrack(id: Int) = local.observeTrack(id).map { it?.toTrack() }

    suspend fun audioUrl(id: Int): String {
        requireClientId()
        return remote.track(id).audioUrl?.takeIf { it.startsWith("https://") }
            ?: throw CatalogException(CatalogError.InvalidData)
    }

    suspend fun fetchTrackIfMissing(id: Int) {
        if (local.hasTrack(id)) return
        requireClientId()
        val track = remote.track(id)
        database.withTransaction { storeTracks(listOf(track)) }
    }

    suspend fun updateLocalTrack(track: Track) {
        local.saveEdit(TrackEditEntity(track.id, track.title, track.artist))
    }

    private suspend fun storeTracks(tracks: List<Track>) {
        local.insertArtists(tracks.map { ArtistEntity(it.artist) }.distinct())
        local.upsertTracks(tracks.map { TrackEntity(it.id, it.title, it.artist) })
    }

    private fun requireClientId() {
        if (clientId.isBlank()) throw CatalogException(CatalogError.Configuration)
    }

    companion object {
        @Volatile private var instance: TrackRepository? = null

        fun get(context: Context): TrackRepository = instance ?: synchronized(this) {
            instance ?: TrackRepository(
                database = Room.databaseBuilder(
                    context.applicationContext, CatalogDatabase::class.java, "catalog.db"
                ).addMigrations(CatalogDatabase.MIGRATION_1_2).build(),
                remote = JamendoDataSource.create(clientId = BuildConfig.JAMENDO_CLIENT_ID),
                clientId = BuildConfig.JAMENDO_CLIENT_ID
            ).also { instance = it }
        }
    }
}

internal fun observeNetwork(context: Context) = callbackFlow {
    val connectivity = context.getSystemService(ConnectivityManager::class.java)
    fun reportNetwork(capabilities: NetworkCapabilities?) {
        val online = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        trySend(online)
    }

    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onLost(network: Network) {
            reportNetwork(null)
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            reportNetwork(networkCapabilities)
        }
    }
    reportNetwork(connectivity.getNetworkCapabilities(connectivity.activeNetwork))
    connectivity.registerDefaultNetworkCallback(callback)
    awaitClose { connectivity.unregisterNetworkCallback(callback) }
}.distinctUntilChanged()

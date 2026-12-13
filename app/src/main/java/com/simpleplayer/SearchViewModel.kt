package com.simpleplayer

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(application: Application, private val savedStateHandle: SavedStateHandle) :
    AndroidViewModel(application) {
    private val repository = TrackRepository.get(application)
    private val settings = CatalogSettings(application)
    private val actions = Channel<Action>(Channel.RENDEZVOUS)
    val query: StateFlow<String> = savedStateHandle.getStateFlow("query", "")

    private val catalogQuery = combine(
        query.map(String::trim).debounce { if (it.isEmpty()) 0L else 300L }.distinctUntilChanged(),
        settings.ascending
    ) { text, ascending -> CatalogQuery(text, ascending) }

    private val catalogState = combine(catalogQuery, observeNetwork(application)) { params, online ->
        params to online
    }.flatMapLatest { (params, online) ->
        if (params.text.length == 1) {
            flowOf(params.ascending to SearchResult.QueryTooShort)
        } else {
            observeCatalog(params, online).map { result -> params.ascending to result }
        }
    }

    val uiState = combine(query, catalogState) { text, (ascending, result) ->
        SearchUiState(
            query = text, result = result, sortAscending = ascending,
            refreshing = (result as? SearchResult.Content)?.refreshing == true
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState(query.value))

    private fun observeCatalog(params: CatalogQuery, online: Boolean) = channelFlow {
        val sync = MutableStateFlow(SyncState(refreshing = online))
        val clock = flow {
            while (true) {
                emit(System.currentTimeMillis())
                delay(15_000)
            }
        }
        launch {
            combine(repository.observe(params), sync, clock) { cache, state, time ->
                val noConnection = !online || state.refreshError?.reason == CatalogError.Connection ||
                    state.nextPageError?.reason == CatalogError.Connection
                val stale = cache.isStale(time) || noConnection || state.refreshError != null
                val tracks = if (noConnection) cache.localMatches else cache.tracks
                when {
                    tracks.isNotEmpty() -> SearchResult.Content(
                        tracks = tracks,
                        canLoadMore = online && cache.nextOffset != null,
                        loadingMore = state.loadingMore,
                        nextPageError = state.nextPageError,
                        refreshing = state.refreshing,
                        refreshError = state.refreshError,
                        stale = stale,
                        syncedAt = cache.syncedAt
                    )
                    state.refreshing && cache.syncedAt == null -> SearchResult.Loading
                    noConnection && cache.syncedAt == null && !cache.hasLocalTracks -> SearchResult.Offline
                    noConnection && params.text.isNotEmpty() -> SearchResult.EmptySearch
                    !online && cache.syncedAt != null -> SearchResult.Offline
                    state.refreshError != null -> state.refreshError
                    params.text.isEmpty() -> SearchResult.Empty
                    else -> SearchResult.EmptySearch
                }
            }.collect { send(it) }
        }

        suspend fun runAction(action: Action, automatic: Boolean = false) {
            if (!online) return
            val previous = sync.value
            val loadingMore = action == Action.NextPage
            val failure = if (loadingMore) previous.nextPageError else previous.refreshError
            if (failure != null && System.currentTimeMillis() < failure.retryAtMillis) return
            sync.value = if (loadingMore) {
                previous.copy(loadingMore = true, nextPageError = null)
            } else {
                SyncState(refreshing = true)
            }
            try {
                when {
                    automatic -> repository.refreshIfStale(params)
                    loadingMore -> repository.loadNext(params)
                    else -> repository.refresh(params)
                }
                sync.value = if (loadingMore) sync.value.copy(loadingMore = false) else SyncState()
            } catch (error: CatalogException) {
                val result = SearchResult.Error(error.error, error.retryAtMillis)
                sync.value = if (loadingMore) {
                    sync.value.copy(loadingMore = false, nextPageError = result)
                } else {
                    SyncState(refreshError = result)
                }
            }
        }

        runAction(Action.Refresh, automatic = true)
        while (true) {
            val action = withTimeoutOrNull(60_000) { actions.receive() }
            if (action != null) {
                runAction(action)
            } else if (online && sync.value.refreshError == null && repository.needsRefresh(params)) {
                runAction(Action.Refresh, automatic = true)
            }
        }
    }

    fun onQueryChange(newQuery: String) {
        savedStateHandle["query"] = newQuery
    }

    suspend fun audioUrl(id: Int) = repository.audioUrl(id)

    fun toggleSortOrder() {
        viewModelScope.launch { settings.toggleSort() }
    }

    fun retrySearch() {
        actions.trySend(Action.Refresh)
    }

    fun loadNextPage() {
        actions.trySend(Action.NextPage)
    }

    fun resetSearch() {
        onQueryChange("")
    }

    private enum class Action { Refresh, NextPage }

    private data class SyncState(
        val refreshing: Boolean = false,
        val loadingMore: Boolean = false,
        val refreshError: SearchResult.Error? = null,
        val nextPageError: SearchResult.Error? = null
    )
}

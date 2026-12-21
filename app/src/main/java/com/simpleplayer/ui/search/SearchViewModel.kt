package com.simpleplayer.ui.search

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.simpleplayer.data.connectivity.observeNetwork
import com.simpleplayer.data.remote.CatalogError
import com.simpleplayer.data.remote.CatalogException
import com.simpleplayer.data.repository.CatalogQuery
import com.simpleplayer.data.repository.TrackRepository
import com.simpleplayer.data.settings.CatalogSettings
import com.simpleplayer.ui.search.state.SearchContent
import com.simpleplayer.ui.search.state.SearchEmpty
import com.simpleplayer.ui.search.state.SearchEmptyResults
import com.simpleplayer.ui.search.state.SearchError
import com.simpleplayer.ui.search.state.SearchLoading
import com.simpleplayer.ui.search.state.SearchOffline
import com.simpleplayer.ui.search.state.SearchQueryTooShort
import com.simpleplayer.ui.search.state.SearchUiState
import java.io.IOException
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
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(application: Application, private val savedStateHandle: SavedStateHandle) :
    AndroidViewModel(application) {
    private val repository = TrackRepository.get(application)
    private val settings = CatalogSettings(application)
    private val actions = Channel<SearchAction>(Channel.RENDEZVOUS)
    val query: StateFlow<String> = savedStateHandle.getStateFlow("query", "")

    private val catalogQuery = combine(
        query.map(String::trim).debounce { if (it.isEmpty()) 0L else 300L }.distinctUntilChanged()
            .onEach { text ->
                if (text.length >= 2) {
                    try {
                        settings.rememberSearch(text)
                    } catch (_: IOException) {
                        // Search still works if preferences cannot be saved.
                    }
                }
            },
        settings.ascending
    ) { text, ascending -> CatalogQuery(text, ascending) }

    private val catalogState = combine(catalogQuery, observeNetwork(application)) { params, online ->
        params to online
    }.flatMapLatest { (params, online) ->
        if (params.text.length == 1) {
            flowOf(params.ascending to SearchQueryTooShort)
        } else {
            observeCatalog(params, online).map { result -> params.ascending to result }
        }
    }

    val uiState = combine(query, catalogState) { text, (ascending, result) ->
        SearchUiState(
            query = text, result = result, sortAscending = ascending,
            refreshing = (result as? SearchContent)?.refreshing == true
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState(query.value))

    private fun observeCatalog(params: CatalogQuery, online: Boolean) = channelFlow {
        val sync = MutableStateFlow(SearchSyncState(refreshing = online))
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
                    tracks.isNotEmpty() -> SearchContent(
                        tracks = tracks,
                        canLoadMore = online && cache.nextOffset != null,
                        loadingMore = state.loadingMore,
                        nextPageError = state.nextPageError,
                        refreshing = state.refreshing,
                        refreshError = state.refreshError,
                        stale = stale,
                        syncedAt = cache.syncedAt
                    )
                    state.refreshing && cache.syncedAt == null -> SearchLoading
                    noConnection && cache.syncedAt == null && !cache.hasLocalTracks -> SearchOffline
                    noConnection && params.text.isNotEmpty() -> SearchEmptyResults
                    !online && cache.syncedAt != null -> SearchOffline
                    state.refreshError != null -> state.refreshError
                    params.text.isEmpty() -> SearchEmpty
                    else -> SearchEmptyResults
                }
            }.collect { send(it) }
        }

        suspend fun runAction(action: SearchAction, automatic: Boolean = false) {
            if (!online) return
            val previous = sync.value
            val loadingMore = action == SearchAction.NextPage
            val failure = if (loadingMore) previous.nextPageError else previous.refreshError
            if (failure != null && System.currentTimeMillis() < failure.retryAtMillis) return
            sync.value = if (loadingMore) {
                previous.copy(loadingMore = true, nextPageError = null)
            } else {
                SearchSyncState(refreshing = true)
            }
            try {
                when {
                    automatic -> repository.refreshIfStale(params)
                    loadingMore -> repository.loadNext(params)
                    else -> repository.refresh(params)
                }
                sync.value = if (loadingMore) sync.value.copy(loadingMore = false) else SearchSyncState()
            } catch (error: CatalogException) {
                val result = SearchError(error.error, error.retryAtMillis)
                sync.value = if (loadingMore) {
                    sync.value.copy(loadingMore = false, nextPageError = result)
                } else {
                    SearchSyncState(refreshError = result)
                }
            }
        }

        runAction(SearchAction.Refresh, automatic = true)
        while (true) {
            val action = withTimeoutOrNull(60_000) { actions.receive() }
            if (action != null) {
                runAction(action)
            } else if (online && sync.value.refreshError == null && repository.needsRefresh(params)) {
                runAction(SearchAction.Refresh, automatic = true)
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
        actions.trySend(SearchAction.Refresh)
    }

    fun loadNextPage() {
        actions.trySend(SearchAction.NextPage)
    }

    fun resetSearch() {
        onQueryChange("")
    }
}

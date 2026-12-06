package com.simpleplayer

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(private val savedStateHandle: SavedStateHandle) : ViewModel() {
    val query: StateFlow<String> = savedStateHandle.getStateFlow("query", "")

    private val sortAscending = savedStateHandle.getStateFlow("sortAscending", true)
    private val retryCount = MutableStateFlow(0)
    private val pageRequests = MutableStateFlow(0)


    private val searchParams = combine(
        query
            .map { it.trim() }
            .debounce { if (it.isEmpty()) 0L else 300L }
            .distinctUntilChanged(),
        sortAscending
    ) { request, ascending ->
        SearchParams(request, ascending)
    }

    private val searchResult = combine(searchParams, retryCount) { params, _ -> params }
        .flatMapLatest(::searchPages)
        .combine(TrackRepository.tracks) { result, catalog ->
            if (result is SearchResult.Content) {
                result.copy(tracks = result.tracks.map { catalog[it.id] ?: it })
            } else {
                result
            }
        }

    val uiState: StateFlow<SearchUiState> = combine(
        query, sortAscending, searchResult
    ) { text, ascending, result ->
        SearchUiState(
            query = text,
            result = result,

            sortAscending = ascending
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SearchUiState(query = query.value, sortAscending = sortAscending.value)
    )

    private fun searchPages(params: SearchParams): Flow<SearchResult> = flow {
        var handledRequest = pageRequests.value
        emit(SearchResult.Loading)
        val firstPage = try {
            TrackRepository.search(params.query, params.ascending, offset = 0)
        } catch (failure: CatalogException) {
            emit(SearchResult.Error(failure.error, failure.retryAtMillis))
            return@flow
        }

        if (firstPage.tracks.isEmpty()) {
            emit(if (params.query.isEmpty()) SearchResult.Empty else SearchResult.EmptySearch)
            return@flow
        }

        var tracks = firstPage.tracks
        var nextOffset = firstPage.nextOffset
        emit(SearchResult.Content(tracks, canLoadMore = nextOffset != null))

        while (nextOffset != null) {
            val offset = nextOffset
            handledRequest = pageRequests.first { it != handledRequest }
            emit(SearchResult.Content(tracks, canLoadMore = true, loadingMore = true))
            try {
                val page = TrackRepository.search(params.query, params.ascending, offset)
                tracks = (tracks + page.tracks).distinctBy(Track::id)
                nextOffset = page.nextOffset
                emit(SearchResult.Content(tracks, canLoadMore = nextOffset != null))
            } catch (failure: CatalogException) {
                emit(
                    SearchResult.Content(
                        tracks,
                        canLoadMore = true,
                        nextPageError = SearchResult.Error(failure.error, failure.retryAtMillis)
                    )
                )
            }
        }
    }

    fun onQueryChange(newQuery: String) {
        savedStateHandle["query"] = newQuery
    }

    fun toggleSortOrder() {
        savedStateHandle["sortAscending"] = !sortAscending.value
    }

    fun retrySearch() {
        val state = uiState.value.result
        val failure = when (state) {
            is SearchResult.Error -> state
            is SearchResult.Content -> state.nextPageError
            else -> null
        }
        if (failure != null && System.currentTimeMillis() >= failure.retryAtMillis) {
            retryCount.update { it + 1 }
        }
    }

    fun loadNextPage() {
        val result = uiState.value.result as? SearchResult.Content ?: return
        val retryAt = result.nextPageError?.retryAtMillis ?: 0
        if (result.canLoadMore && !result.loadingMore && System.currentTimeMillis() >= retryAt) {
            pageRequests.update { it + 1 }
        }
    }

    fun resetSearch() {
        onQueryChange("")
    }


    private data class SearchParams(val query: String, val ascending: Boolean)
}

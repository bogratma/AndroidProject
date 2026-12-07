package com.simpleplayer

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(private val savedStateHandle: SavedStateHandle) : ViewModel() {
    val query: StateFlow<String> = savedStateHandle.getStateFlow("query", "")

    private val sortAscending = savedStateHandle.getStateFlow("sortAscending", true)
    private val retryCount = MutableStateFlow(0)
    private val message = MutableStateFlow<String?>(null)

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
        .flatMapLatest { params ->
            TrackRepository.search(params.query, params.ascending)
                .onStart { emit(SearchResult.Loading) }
                .catch { error ->
                    if (error is IOException) {
                        emit(SearchResult.Error)
                    } else {
                        throw error
                    }
                }
                .onCompletion { cause ->
                    if (cause is CancellationException) {
                        Log.d("Lab7Search", "Отменён поиск по запросу: ${params.query}")
                    }
                }
        }

    val uiState: StateFlow<SearchUiState> = combine(
        query, sortAscending, searchResult, message
    ) { text, ascending, result, playbackMessage ->
        SearchUiState(
            query = text,
            result = result,
            message = playbackMessage,
            sortAscending = ascending
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SearchUiState(query = query.value, sortAscending = sortAscending.value)
    )

    fun onQueryChange(newQuery: String) {
        savedStateHandle["query"] = newQuery
    }

    fun toggleSortOrder() {
        savedStateHandle["sortAscending"] = !sortAscending.value
    }

    fun retrySearch() {
        retryCount.update { it + 1 }
    }

    fun resetSearch() {
        onQueryChange("")
    }

    fun onPlayClick(track: Track) {
        message.value = "Play: ${track.title}"
    }

    fun onMessageShow() {
        message.value = null
    }

    private data class SearchParams(val query: String, val ascending: Boolean)
}

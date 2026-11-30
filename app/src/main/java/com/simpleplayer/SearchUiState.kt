package com.simpleplayer

sealed interface SearchResult {
    data object Loading : SearchResult

    data class Content(
        val tracks: List<Track>,
        val favoriteIds: Set<Int> = emptySet()
    ) : SearchResult

    data object Empty : SearchResult
    data object EmptySearch : SearchResult
    data object Error : SearchResult
}

data class SearchUiState(
    val query: String = "",
    val result: SearchResult = SearchResult.Loading,
    val message: String? = null,
    val sortAscending: Boolean = true
)

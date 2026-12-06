package com.simpleplayer

sealed interface SearchResult {
    data object Loading : SearchResult

    data class Content(
        val tracks: List<Track>,
        val favoriteIds: Set<Int> = emptySet(),
        val canLoadMore: Boolean = false,
        val loadingMore: Boolean = false,
        val nextPageError: Error? = null
    ) : SearchResult

    data object Empty : SearchResult
    data object EmptySearch : SearchResult

    data class Error(val reason: CatalogError, val retryAtMillis: Long = 0) : SearchResult
}

data class SearchUiState(
    val query: String = "",
    val result: SearchResult = SearchResult.Loading,

    val sortAscending: Boolean = true
)

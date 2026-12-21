package com.simpleplayer.ui.search.state

data class SearchUiState(
    val query: String = "",
    val result: SearchResult = SearchLoading,

    val sortAscending: Boolean = true,
    val refreshing: Boolean = false
)

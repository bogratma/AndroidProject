package com.simpleplayer.ui.search

import com.simpleplayer.ui.search.state.SearchError

internal data class SearchSyncState(
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val refreshError: SearchError? = null,
    val nextPageError: SearchError? = null
)

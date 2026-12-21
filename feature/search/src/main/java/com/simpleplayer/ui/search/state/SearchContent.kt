package com.simpleplayer.ui.search.state

import com.simpleplayer.search.domain.Track

data class SearchContent(
    val tracks: List<Track>,
    val favoriteIds: Set<Int> = emptySet(),
    val canLoadMore: Boolean = false,
    val loadingMore: Boolean = false,
    val nextPageError: SearchError? = null,
    val refreshing: Boolean = false,
    val refreshError: SearchError? = null,
    val stale: Boolean = false,
    val syncedAt: Long? = null
) : SearchResult

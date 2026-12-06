package com.simpleplayer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun SearchContainer(
    searchViewModel: SearchViewModel = viewModel(),
    onOpenTrack: (Int) -> Unit = {}
) {
    val uiState by searchViewModel.uiState.collectAsStateWithLifecycle()
    SearchScreen(
        uiState = uiState,
        onQueryChange = searchViewModel::onQueryChange,
        onSortChange = searchViewModel::toggleSortOrder,
        onRetry = searchViewModel::retrySearch,
        onLoadMore = searchViewModel::loadNextPage,
        onReset = searchViewModel::resetSearch,
        onOpenTrack = onOpenTrack
    )
}

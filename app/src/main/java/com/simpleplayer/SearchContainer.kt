package com.simpleplayer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun SearchContainer(
    searchViewModel: SearchViewModel = viewModel(),
    onOpenTrack: (Int) -> Unit = {}
) {
    val uiState by searchViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedForPlay by remember { mutableStateOf<Track?>(null) }

    val playMessage = selectedForPlay?.let { stringResource(R.string.play_track_message, it.title) }

    LaunchedEffect(playMessage) {
        val message = playMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        selectedForPlay = null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        SearchScreen(
            uiState = uiState,
            onQueryChange = searchViewModel::onQueryChange,
            onSortChange = searchViewModel::toggleSortOrder,
            onRetry = searchViewModel::retrySearch,
            onLoadMore = searchViewModel::loadNextPage,
            onReset = searchViewModel::resetSearch,
            onOpenTrack = onOpenTrack,
            onPlayClick = { selectedForPlay = it }
        )
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).safeDrawingPadding().imePadding()
        )
    }
}

package com.simpleplayer.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.simpleplayer.search.R
import com.simpleplayer.search.domain.Track
import com.simpleplayer.search.domain.demoTracks
import com.simpleplayer.search.domain.CatalogError
import com.simpleplayer.ui.components.EmptyContent
import com.simpleplayer.ui.components.LoadingComponent
import com.simpleplayer.ui.search.components.CatalogCacheNotice
import com.simpleplayer.ui.search.components.CatalogErrorContent
import com.simpleplayer.ui.search.components.SearchField
import com.simpleplayer.ui.search.components.TrackItem
import com.simpleplayer.ui.search.state.SearchContent
import com.simpleplayer.ui.search.state.SearchEmpty
import com.simpleplayer.ui.search.state.SearchEmptyResults
import com.simpleplayer.ui.search.state.SearchError
import com.simpleplayer.ui.search.state.SearchLoading
import com.simpleplayer.ui.search.state.SearchOffline
import com.simpleplayer.ui.search.state.SearchQueryTooShort
import com.simpleplayer.ui.search.state.SearchUiState
import com.simpleplayer.ui.theme.MusicTheme
import com.simpleplayer.ui.theme.ScreenSizes

@Composable
fun SearchScreen(
    uiState: SearchUiState,
    onQueryChange: (String) -> Unit,
    onSortChange: () -> Unit,
    onRetry: () -> Unit,
    onReset: () -> Unit,
    onOpenTrack: (Int) -> Unit = {},
    onLoadMore: () -> Unit = {},
    playingId: Int? = null,
    onPlayClick: (Int) -> Unit = {}
) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().safeDrawingPadding()
    ) {
        val compact = maxHeight < 400.dp
        val gap = if (compact) ScreenSizes.smallGap else ScreenSizes.gap
        val sortLabel = stringResource(
            if (uiState.sortAscending) R.string.sort_ascending else R.string.sort_descending
        )

        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = ScreenSizes.gap, vertical = gap),
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
            if (!compact) {
                Text(
                    text = stringResource(R.string.search),
                    style = MaterialTheme.typography.headlineSmall
                )
            }

            SearchField(
                query = uiState.query,
                onQueryChange = onQueryChange,
                trailingIcon = if (compact) {
                    {
                        IconButton(
                            onClick = onSortChange,
                            modifier = Modifier.semantics { contentDescription = sortLabel }
                        ) {
                            Text(
                                text = if (uiState.sortAscending) "↑" else "↓",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.clearAndSetSemantics {}
                            )
                        }
                    }
                } else {
                    null
                }
            )

            val content = uiState.result as? SearchContent
            if (content != null || uiState.result == SearchEmpty || uiState.result == SearchEmptyResults) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ScreenSizes.smallGap)
                ) {
                    if (!compact) {
                        OutlinedButton(onClick = onSortChange) { Text(sortLabel) }
                    }
                    if (content?.refreshError == null) {
                        TextButton(onClick = onRetry, enabled = !uiState.refreshing) {
                            Text(stringResource(if (uiState.refreshing) R.string.loading else R.string.catalog_refresh))
                        }
                    }
                }
            } else if (!compact) {
                OutlinedButton(onClick = onSortChange) { Text(sortLabel) }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                when (val result = uiState.result) {
                    SearchLoading -> {
                        LoadingComponent(
                            modifier = Modifier.align(Alignment.TopStart)
                        )
                    }

                    is SearchContent -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(ScreenSizes.smallGap)
                        ) {
                            if (result.stale || result.refreshError != null) {
                                item {
                                    CatalogCacheNotice(result.stale, result.refreshError, result.syncedAt, onRetry)
                                }
                            }
                            items(result.tracks, key = { it.id }) { track ->
                                TrackItem(
                                    track = track,
                                    onOpenDetail = { onOpenTrack(track.id) },
                                    playing = playingId == track.id,
                                    onPlayClick = { onPlayClick(track.id) },
                                    isFavorite = track.id in result.favoriteIds
                                )
                            }
                            if (result.canLoadMore) {
                                item {
                                    when {
                                        result.loadingMore -> Text(
                                            text = stringResource(R.string.loading),
                                            modifier = Modifier.padding(ScreenSizes.smallGap)
                                        )
                                        result.nextPageError != null -> CatalogErrorContent(
                                            error = result.nextPageError,
                                            onRetry = onLoadMore,
                                            onReload = onRetry,
                                            append = true
                                        )
                                        else -> OutlinedButton(
                                            onClick = onLoadMore,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(stringResource(R.string.catalog_load_more))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SearchQueryTooShort -> {
                        Text(stringResource(R.string.search_min_length))
                    }

                    SearchOffline -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(R.string.catalog_offline))
                            OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
                        }
                    }

                    SearchEmpty -> {
                        EmptyContent()
                    }

                    SearchEmptyResults -> {
                        EmptyContent(onReset = onReset)
                    }

                    is SearchError -> {
                        LazyColumn(modifier = Modifier.fillMaxWidth()) {
                            item { CatalogErrorContent(error = result, onRetry = onRetry) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchPreviewContent(uiState: SearchUiState) {
    MusicTheme(darkTheme = false) {
        Surface(modifier = Modifier.fillMaxSize()) {
            SearchScreen(
                uiState = uiState,
                onQueryChange = {},
                onSortChange = {},
                onRetry = {},
                onReset = {}
            )
        }
    }
}

@Preview(
    name = "Content",
    widthDp = 360,
    heightDp = 800,
    fontScale = 1.5f
)
@Composable
fun SearchContentPreview() {
    SearchPreviewContent(
        uiState = SearchUiState(
            query = "Track",
            result = SearchContent(demoTracks)
        )
    )
}

@Preview(
    name = "Empty",
    widthDp = 360,
    heightDp = 800,
    fontScale = 1.5f
)
@Composable
fun SearchEmptyPreview() {
    SearchPreviewContent(
        uiState = SearchUiState(
            query = "фвфвфвфы",
            result = SearchEmptyResults
        )
    )
}

@Preview(
    name = "Error",
    widthDp = 360,
    heightDp = 800,
    fontScale = 1.5f
)
@Composable
fun SearchErrorPreview() {
    SearchPreviewContent(
        uiState = SearchUiState(
            query = "error",
            result = SearchError(CatalogError.Server)
        )
    )
}

@Preview(
    name = "Loading",
    widthDp = 360,
    heightDp = 800,
    fontScale = 1.5f
)
@Composable
fun SearchLoadingPreview() {
    SearchPreviewContent(
        uiState = SearchUiState(
            query = "Track",
            result = SearchLoading
        )
    )
}

@Preview(name = "Compact search pane", widthDp = 300, heightDp = 300, fontScale = 1.5f)
@Composable
private fun SearchCompactPreview() {
    SearchPreviewContent(
        uiState = SearchUiState(result = SearchContent(demoTracks, setOf(2, 4)))
    )
}

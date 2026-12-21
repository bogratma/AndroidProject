package com.simpleplayer.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.simpleplayer.R
import com.simpleplayer.search.R as SearchR
import com.simpleplayer.data.sync.SyncScheduler
import com.simpleplayer.search.domain.SearchSettings
import com.simpleplayer.ui.search.SearchViewModel
import kotlinx.coroutines.flow.Flow
import com.simpleplayer.search.domain.Track
import com.simpleplayer.search.domain.CatalogException
import com.simpleplayer.search.domain.TrackRepository
import com.simpleplayer.navigation.routes.Library
import com.simpleplayer.navigation.routes.Profile
import com.simpleplayer.navigation.routes.TrackDetail
import com.simpleplayer.navigation.routes.TrackEdit
import com.simpleplayer.navigation.routes.TrackList
import com.simpleplayer.ui.components.SecondaryTabScreen
import com.simpleplayer.ui.search.SearchContainer
import com.simpleplayer.ui.sync.LibraryScreen
import com.simpleplayer.ui.search.components.CatalogErrorContent
import com.simpleplayer.ui.search.state.SearchError
import com.simpleplayer.ui.theme.ScreenSizes
import com.simpleplayer.ui.track.TrackDetailScreen
import com.simpleplayer.ui.track.TrackEditScreen
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun AppNavigation(
    searchViewModel: SearchViewModel,
    repository: TrackRepository,
    scheduler: SyncScheduler,
    settings: SearchSettings,
    network: Flow<Boolean>,
    deepLinkStack: List<NavKey>? = null,
    onDeepLinkHandled: () -> Unit = {}
) {
    val online by network.collectAsStateWithLifecycle(initialValue = true)
    val scope = rememberCoroutineScope()
    val backStack = rememberNavBackStack(TrackList)
    val adaptiveInfo = currentWindowAdaptiveInfoV2()
    val listDetailStrategy = rememberListDetailSceneStrategy<NavKey>(
        backNavigationBehavior = BackNavigationBehavior.PopLatest,
        directive = calculatePaneScaffoldDirective(adaptiveInfo)
    )

    LaunchedEffect(deepLinkStack) {
        if (deepLinkStack != null) {
            backStack.clear()
            backStack.addAll(deepLinkStack)
            onDeepLinkHandled()
        }
    }

    val goBack: () -> Unit = {
        if (backStack.size > 1) {
            backStack.removeLastOrNull()
        }
    }

    val currentRoute = backStack.last()
    val selectedTab = when (currentRoute) {
        Library -> Library
        Profile -> Profile
        else -> TrackList
    }

    val entries = entryProvider {
        entry<TrackList>(
            metadata = ListDetailSceneStrategy.listPane(
                detailPlaceholder = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .safeDrawingPadding()
                            .padding(ScreenSizes.gap),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.select_track),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            )
        ) {
            SearchContainer(
                searchViewModel = searchViewModel,
                onOpenTrack = { trackId ->
                    if (backStack.lastOrNull() != TrackEdit(trackId)) {
                        while (backStack.lastOrNull().let { it is TrackDetail || it is TrackEdit }) {
                            backStack.removeLastOrNull()
                        }
                        backStack.add(TrackDetail(trackId = trackId))
                    }
                }
            )
        }

        entry<TrackDetail>(
            metadata = ListDetailSceneStrategy.detailPane()
        ) { route ->
            CatalogTrack(route.trackId, goBack, repository) { track ->
                TrackDetailScreen(
                    track = track,
                    onBack = goBack,
                    onEdit = {
                        backStack.add(TrackEdit(trackId = route.trackId))
                    },
                    modifier = Modifier.safeDrawingPadding()
                )
            }
        }

        entry<TrackEdit>(
            metadata = ListDetailSceneStrategy.detailPane()
        ) { route ->
            CatalogTrack(route.trackId, goBack, repository) { track ->
                var title by rememberSaveable(route.trackId) {
                    mutableStateOf(track.title)
                }

                var artist by rememberSaveable(route.trackId) {
                    mutableStateOf(track.artist)
                }

                TrackEditScreen(
                    title = title,
                    artist = artist,
                    onTitleChange = { title = it },
                    onArtistChange = { artist = it },
                    onSave = {
                        if (title.isNotBlank() && artist.isNotBlank()) {
                            scope.launch {
                                repository.updateLocalTrack(
                                    track.copy(title = title.trim(), artist = artist.trim())
                                )
                                if (backStack.lastOrNull() == route) goBack()
                            }
                        }
                    },
                    onBack = goBack,
                    modifier = Modifier.safeDrawingPadding()
                )
            }
        }
        entry<Library> {
            LibraryScreen(scheduler, settings)
        }

        entry<Profile> {
            SecondaryTabScreen(title = stringResource(R.string.profile))
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            Column {
                if (!online) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ) {
                        val textModifier = if (currentRoute is TrackEdit) {
                            Modifier.navigationBarsPadding()
                        } else {
                            Modifier
                        }
                        Text(
                            text = stringResource(R.string.offline_status),
                            modifier = textModifier.padding(vertical = ScreenSizes.smallGap),
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                if (currentRoute !is TrackEdit) {
                    BottomNavigationBar(
                        selectedTab = selectedTab,
                        onSelectTab = { tab ->
                            if (currentRoute != tab) {
                                while (backStack.size > 1) {
                                    backStack.removeLastOrNull()
                                }

                                if (tab != TrackList) {
                                    backStack.add(tab)
                                }
                            }
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavDisplay(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
            backStack = backStack,
            onBack = goBack,
            sceneStrategies = listOf(listDetailStrategy),
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator()
            ),
            entryProvider = entries
        )
    }
}

@Composable
private fun CatalogTrack(
    id: Int,
    onBack: () -> Unit,
    repository: TrackRepository,
    content: @Composable (Track) -> Unit
) {
    val trackFlow = remember(repository, id) { repository.observeTrack(id) }
    val track by trackFlow.collectAsStateWithLifecycle(initialValue = null)
    var attempt by remember(id) { mutableStateOf(0) }
    var error by remember(id, attempt) { mutableStateOf<SearchError?>(null) }

    LaunchedEffect(id, attempt) {
        try {
            repository.fetchTrackIfMissing(id)
        } catch (failure: CatalogException) {
            error = SearchError(failure.error, failure.retryAtMillis)
        }
    }

    val currentTrack = track
    if (currentTrack != null) {
        content(currentTrack)
    } else {
        Column(modifier = Modifier.safeDrawingPadding().padding(ScreenSizes.gap)) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.catalog_back)) }
            val failure = error
            if (failure == null) {
                Text(stringResource(SearchR.string.loading))
            } else {
                CatalogErrorContent(error = failure, onRetry = { attempt++ })
            }
        }
    }
}

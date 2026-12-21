package com.simpleplayer

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavKey
import com.simpleplayer.navigation.AppNavigation
import com.simpleplayer.navigation.getDeepLinkStack
import com.simpleplayer.ui.theme.MusicTheme

import androidx.activity.viewModels
import com.simpleplayer.data.sync.SyncScheduler
import com.simpleplayer.search.domain.SearchSettings
import com.simpleplayer.search.domain.TrackRepository
import com.simpleplayer.ui.search.SearchViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var repository: TrackRepository
    @Inject lateinit var settings: SearchSettings
    @Inject lateinit var network: Flow<Boolean>
    @Inject internal lateinit var scheduler: SyncScheduler
    private val searchViewModel by viewModels<SearchViewModel>()

    private var pendingDeepLinkStack by mutableStateOf<List<NavKey>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            pendingDeepLinkStack = getDeepLinkStack(intent)
        }
        enableEdgeToEdge()
        setContent {
            MusicTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation(
                        searchViewModel, repository, scheduler, settings, network,
                        deepLinkStack = pendingDeepLinkStack,
                        onDeepLinkHandled = {
                            pendingDeepLinkStack = null
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingDeepLinkStack = getDeepLinkStack(intent)
    }
}

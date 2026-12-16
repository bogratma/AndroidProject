package com.simpleplayer.ui.search

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.simpleplayer.R
import com.simpleplayer.data.remote.CatalogException

@Composable
fun SearchContainer(
    searchViewModel: SearchViewModel = viewModel(),
    onOpenTrack: (Int) -> Unit = {}
) {
    val uiState by searchViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val player = remember {
        ExoPlayer.Builder(context).setAudioAttributes(AudioAttributes.DEFAULT, true).build()
    }
    var playingId by remember { mutableStateOf<Int?>(null) }

    fun playbackError() {
        playingId = null
        player.clearMediaItems()
        Toast.makeText(context, R.string.play_error, Toast.LENGTH_SHORT).show()
    }

    DisposableEffect(player) {
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) playingId = null
            }

            override fun onPlayerError(error: PlaybackException) = playbackError()

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady) playingId = null
            }
        })
        onDispose { player.release() }
    }

    LifecycleStartEffect(player) {
        onStopOrDispose {
            playingId = null
            player.pause()
        }
    }

    LaunchedEffect(playingId) {
        val id = playingId
        if (id == null) {
            player.pause()
            return@LaunchedEffect
        }

        if (player.currentMediaItem?.mediaId != id.toString()) {
            player.stop()
            player.clearMediaItems()
            val url = try {
                searchViewModel.audioUrl(id)
            } catch (_: CatalogException) {
                playbackError()
                return@LaunchedEffect
            }
            player.setMediaItem(MediaItem.Builder().setMediaId(id.toString()).setUri(url).build())
            player.prepare()
        } else if (player.playbackState == Player.STATE_ENDED) {
            player.seekTo(0)
        }
        player.play()
    }

    SearchScreen(
        uiState = uiState,
        onQueryChange = searchViewModel::onQueryChange,
        onSortChange = searchViewModel::toggleSortOrder,
        onRetry = searchViewModel::retrySearch,
        onLoadMore = searchViewModel::loadNextPage,
        onReset = searchViewModel::resetSearch,
        onOpenTrack = onOpenTrack,
        playingId = playingId,
        onPlayClick = { id -> playingId = if (playingId == id) null else id }
    )
}

package com.simpleplayer.ui.search.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.tooling.preview.Preview
import com.simpleplayer.search.R
import com.simpleplayer.search.domain.Track
import com.simpleplayer.ui.theme.MusicTheme
import com.simpleplayer.ui.theme.ScreenSizes

@Composable
fun TrackItem(
    track: Track,
    onOpenDetail: () -> Unit = {},
    isFavorite: Boolean = false,
    playing: Boolean = false,
    onPlayClick: () -> Unit = {}
) {
    Card(
        onClick = onOpenDetail,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(ScreenSizes.smallGap),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ScreenSizes.gap)
        ) {
            Box(
                modifier = Modifier
                    .size(ScreenSizes.cover)
                    .background(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small
                    )
            )

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium
                )

                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (isFavorite) {
                    Text(
                        text = stringResource(R.string.favorite_track),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            FilledIconButton(onClick = onPlayClick) {
                Icon(
                    painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow),
                    contentDescription = stringResource(
                        if (playing) R.string.pause_track else R.string.play_track, track.title
                    )
                )
            }
        }
    }
}

@Preview(
    showBackground = true,
    widthDp = 360
)
@Composable
fun TrackItemPreview() {
    MusicTheme {
        TrackItem(
            track = Track(
                id = 1,
                title = "Track 1",
                artist = "Vlad"
            )
        )
    }
}

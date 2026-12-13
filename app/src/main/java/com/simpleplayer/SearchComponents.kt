package com.simpleplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import com.simpleplayer.ui.theme.MusicTheme
import com.simpleplayer.ui.theme.ScreenSizes

@Composable
fun TrackItem(
    track: Track,
    onClick: () -> Unit,
    onOpenDetail: () -> Unit = {},
    isFavorite: Boolean = false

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

            FilledIconButton(
                onClick = onClick,
                modifier = Modifier.size(ScreenSizes.touch)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_play_arrow),
                    contentDescription = stringResource(
                        R.string.play_track,
                        track.title
                    )
                )
            }
        }
    }
}

@Composable
fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    val description = stringResource(R.string.search_hint)

    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = description
            },
        singleLine = true,
        placeholder = {
            Text(description)
        },
        leadingIcon = {
            Icon(
                painter = painterResource(
                    R.drawable.ic_search
                ),
                contentDescription = stringResource(R.string.search_icon)
            )
        },
        trailingIcon = if (query.isNotEmpty()) {
            {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    trailingIcon?.invoke()
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.search_clear)
                        )
                    }
                }
            }
        } else {
            trailingIcon
        },
        keyboardOptions = KeyboardOptions(
            imeAction = ImeAction.Search
        ),
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor =
                MaterialTheme.colorScheme.surfaceContainer,
            unfocusedContainerColor =
                MaterialTheme.colorScheme.surfaceContainer,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent
        )
    )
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
            ),
            onClick = {}
        )
    }
}

@Preview(
    showBackground = true,
    widthDp = 360
)
@Composable
fun SearchFieldPreview() {
    var text by remember {
        mutableStateOf("")
    }
    MusicTheme {
        SearchField(
            query = text,
            onQueryChange = { text = it }
        )
    }
}

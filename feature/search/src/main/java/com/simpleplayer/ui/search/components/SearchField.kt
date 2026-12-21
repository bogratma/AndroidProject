package com.simpleplayer.ui.search.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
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
import com.simpleplayer.search.R
import com.simpleplayer.ui.theme.MusicTheme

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

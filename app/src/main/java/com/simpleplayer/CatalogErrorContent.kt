package com.simpleplayer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.simpleplayer.ui.theme.ScreenSizes
import kotlinx.coroutines.delay

@Composable
internal fun CatalogErrorContent(
    error: SearchResult.Error,
    onRetry: () -> Unit,
    onReload: () -> Unit = onRetry,
    append: Boolean = false
) {
    var retryAllowed by remember(error) {
        mutableStateOf(System.currentTimeMillis() >= error.retryAtMillis)
    }
    LaunchedEffect(error) {
        while (!retryAllowed) {
            val remaining = error.retryAtMillis - System.currentTimeMillis()
            if (remaining <= 0) retryAllowed = true
            else delay(remaining.coerceAtMost(1_000))
        }
    }
    val uriHandler = LocalUriHandler.current
    val message = when (error.reason) {
        CatalogError.Configuration -> R.string.catalog_configuration
        CatalogError.Unauthorized -> R.string.catalog_unauthorized
        CatalogError.NotFound -> R.string.catalog_not_found
        CatalogError.Conflict -> R.string.catalog_conflict
        CatalogError.RateLimited -> if (retryAllowed) R.string.catalog_rate_ready else R.string.catalog_rate_limited
        CatalogError.Server -> R.string.catalog_server
        CatalogError.Timeout -> R.string.catalog_timeout
        CatalogError.InvalidData -> R.string.catalog_invalid
        CatalogError.Connection -> R.string.error_message
        CatalogError.Unknown -> R.string.catalog_unknown
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ScreenSizes.smallGap)
    ) {
        Text(
            text = stringResource(if (append) R.string.catalog_next_error else R.string.error_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        Text(stringResource(message), textAlign = TextAlign.Center)
        when (error.reason) {
            CatalogError.Configuration, CatalogError.Unauthorized ->
                OutlinedButton(onClick = { uriHandler.openUri("https://devportal.jamendo.com/") }) {
                    Text(stringResource(R.string.catalog_authorize))
                }
            CatalogError.Conflict ->
                OutlinedButton(onClick = onReload) { Text(stringResource(R.string.catalog_reload)) }
            else ->
                OutlinedButton(onClick = onRetry, enabled = retryAllowed) {
                    Text(stringResource(R.string.retry))
                }
        }
    }
}

@Composable
internal fun CatalogCacheNotice(
    stale: Boolean,
    error: SearchResult.Error?,
    syncedAt: Long?,
    onRetry: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(ScreenSizes.smallGap)) {
        if (error != null) {
            CatalogErrorContent(error = error, onRetry = onRetry)
        }
        if (stale) {
            Text(stringResource(R.string.catalog_stale), style = MaterialTheme.typography.bodySmall)
        }
        if (syncedAt != null) {
            val formatted = android.text.format.DateUtils.formatDateTime(
                context,
                syncedAt,
                android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_SHOW_TIME
            )
            Text(stringResource(R.string.catalog_last_sync, formatted), style = MaterialTheme.typography.bodySmall)
        }
    }
}

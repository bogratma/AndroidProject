package com.simpleplayer.ui.search.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.simpleplayer.search.R
import com.simpleplayer.ui.search.state.SearchError
import com.simpleplayer.ui.theme.ScreenSizes

@Composable
internal fun CatalogCacheNotice(
    stale: Boolean,
    error: SearchError?,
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

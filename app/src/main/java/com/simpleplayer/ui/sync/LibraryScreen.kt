package com.simpleplayer.ui.sync

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simpleplayer.R
import com.simpleplayer.data.settings.CatalogSettings
import com.simpleplayer.data.sync.CatalogSyncWorker
import com.simpleplayer.data.sync.SyncScheduler
import com.simpleplayer.data.sync.SyncStatus
import com.simpleplayer.ui.theme.ScreenSizes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun LibraryScreen() {
    val context = LocalContext.current
    val scheduler = remember(context) { SyncScheduler(context) }
    val settings = remember(context) { CatalogSettings(context) }
    val nextQuery by settings.syncQuery.collectAsStateWithLifecycle(initialValue = null)
    val task by scheduler.task.collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var actionFailed by remember { mutableStateOf(false) }

    fun start() {
        val query = nextQuery ?: return
        if (busy) return
        busy = true
        actionFailed = false
        scope.launch {
            try {
                scheduler.start(query)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                actionFailed = true
            } finally {
                busy = false
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { start() }
    val current = task
    val active = current?.status?.finished == false
    val statusText = when (current?.status) {
        null -> R.string.sync_idle
        SyncStatus.QUEUED -> R.string.sync_queued
        SyncStatus.RUNNING -> R.string.sync_running
        SyncStatus.RETRYING -> R.string.sync_retrying
        SyncStatus.SUCCEEDED -> R.string.sync_succeeded
        SyncStatus.FAILED -> R.string.sync_failed
        SyncStatus.CANCELLED -> R.string.sync_cancelled
    }

    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
            .padding(ScreenSizes.gap),
        verticalArrangement = Arrangement.spacedBy(ScreenSizes.gap)
    ) {
        Text(stringResource(R.string.library), style = MaterialTheme.typography.headlineSmall)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(ScreenSizes.gap),
                verticalArrangement = Arrangement.spacedBy(ScreenSizes.smallGap)
            ) {
                Text(stringResource(R.string.sync_title), style = MaterialTheme.typography.titleLarge)
                if (current != null) {
                    Text(stringResource(R.string.sync_task_target,
                        targetLabel(current.searchText.orEmpty(), current.ascending ?: true)))
                }
                Text(stringResource(statusText), style = MaterialTheme.typography.titleMedium)
                if (current?.status == SyncStatus.RUNNING && current.progress == 0) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(
                        progress = { (current?.progress ?: 0) / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (current != null) {
                    Text(stringResource(R.string.sync_progress, current.progress))
                    Text(stringResource(R.string.sync_attempt, current.attempt, CatalogSyncWorker.MAX_ATTEMPTS))
                    Text(current.id, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    current.error?.let { Text(stringResource(R.string.sync_error, it)) }
                }
                if (!active) {
                    nextQuery?.let {
                        Text(stringResource(R.string.sync_description, targetLabel(it.text, it.ascending)))
                    }
                }
                if (actionFailed) Text(stringResource(R.string.sync_action_error), color = MaterialTheme.colorScheme.error)
                Row(horizontalArrangement = Arrangement.spacedBy(ScreenSizes.smallGap)) {
                    Button(
                        enabled = !active && !busy && nextQuery != null,
                        onClick = {
                            if (Build.VERSION.SDK_INT >= 33 &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) {
                                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else start()
                        }
                    ) {
                        Text(stringResource(R.string.sync_start))
                    }
                    if (active) {
                        OutlinedButton(enabled = !busy, onClick = {
                            busy = true
                            actionFailed = false
                            scope.launch {
                                try {
                                    scheduler.cancel(current.id)
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    actionFailed = true
                                } finally {
                                    busy = false
                                }
                            }
                        }) { Text(stringResource(R.string.sync_cancel)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun targetLabel(text: String, ascending: Boolean): String {
    val name = if (text.isEmpty()) stringResource(R.string.sync_general) else "«$text»"
    val sort = stringResource(if (ascending) R.string.sort_ascending else R.string.sort_descending)
    return "$name · $sort"
}

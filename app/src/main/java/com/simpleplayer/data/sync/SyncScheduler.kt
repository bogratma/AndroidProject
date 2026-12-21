package com.simpleplayer.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.simpleplayer.data.local.SyncTaskDao
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import com.simpleplayer.data.local.entity.SyncTaskEntity
import com.simpleplayer.search.domain.CatalogQuery
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

internal class SyncScheduler @Inject constructor(
    @ApplicationContext context: Context,
    private val dao: SyncTaskDao
) {
    private val appContext = context.applicationContext
    private val manager = WorkManager.getInstance(appContext)

    @OptIn(ExperimentalCoroutinesApi::class)
    val task = manager.getWorkInfosForUniqueWorkFlow(WORK_NAME).flatMapLatest { infos ->
        flow {
            val latestId = dao.observeLatest().first()?.id
            val info = infos.firstOrNull { !it.state.isFinished }
                ?: infos.firstOrNull { it.id.toString() == latestId }
                ?: infos.firstOrNull()
            if (info == null) {
                emitAll(dao.observeLatest())
            } else {
                val taskId = info.id.toString()
                dao.insert(SyncTaskEntity(taskId, System.currentTimeMillis()))
                val terminal = when (info.state) {
                    WorkInfo.State.SUCCEEDED -> SyncStatus.SUCCEEDED
                    WorkInfo.State.FAILED -> SyncStatus.FAILED
                    WorkInfo.State.CANCELLED -> SyncStatus.CANCELLED
                    else -> null
                }
                if (terminal != null) dao.finish(taskId, terminal)
                if (info.state == WorkInfo.State.ENQUEUED) {
                    val saved = dao.find(taskId)
                    if (saved?.status == SyncStatus.RUNNING && info.runAttemptCount >= saved.attempt) {
                        dao.update(taskId, SyncStatus.RETRYING, 0, saved.attempt)
                    }
                }
                emitAll(dao.observe(taskId).map { saved ->
                    if (!info.state.isFinished && saved?.status?.finished == true) {
                        saved.copy(status = SyncStatus.RUNNING)
                    } else saved
                })
            }
        }
    }

    suspend fun start(query: CatalogQuery) = withContext(Dispatchers.IO) {
        if (manager.getWorkInfosForUniqueWork(WORK_NAME).get().any { !it.state.isFinished }) {
            return@withContext
        }
        val createdAt = System.currentTimeMillis()
        val request = OneTimeWorkRequestBuilder<CatalogSyncWorker>()
            .setInputData(workDataOf(
                CREATED_AT to createdAt,
                SEARCH_TEXT to query.text,
                ASCENDING to query.ascending
            ))
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        val notifications = SyncNotifications(appContext)
        notifications.show(SyncStatus.QUEUED)
        try {
            manager.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request).result.get()
            if (manager.getWorkInfoById(request.id).get() != null) {
                dao.insert(SyncTaskEntity(request.id.toString(), createdAt))
                dao.setQuery(request.id.toString(), query.text, query.ascending)
            }
        } catch (error: Exception) {
            notifications.show(SyncStatus.FAILED)
            throw error
        }
    }

    suspend fun cancel(id: String) = withContext(Dispatchers.IO) {
        val workId = UUID.fromString(id)
        manager.cancelWorkById(workId).result.get()
        if (manager.getWorkInfoById(workId).get()?.state == WorkInfo.State.CANCELLED) {
            dao.finish(id, SyncStatus.CANCELLED)
            SyncNotifications(appContext).show(SyncStatus.CANCELLED)
        }
    }

    companion object {
        const val WORK_NAME = "catalog-sync"
        const val SEARCH_TEXT = "searchText"
        const val ASCENDING = "ascending"
        const val CREATED_AT = "createdAt"
    }
}

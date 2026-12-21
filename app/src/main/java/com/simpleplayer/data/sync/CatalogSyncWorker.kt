package com.simpleplayer.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.simpleplayer.data.local.CatalogDatabase
import com.simpleplayer.data.local.entity.SyncTaskEntity
import com.simpleplayer.data.remote.CatalogError
import com.simpleplayer.data.remote.CatalogException
import com.simpleplayer.data.repository.CatalogQuery
import com.simpleplayer.data.repository.TrackRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class CatalogSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val dao = CatalogDatabase.get(context).syncTasks()

    override suspend fun doWork(): Result {
        val taskId = id.toString()
        val attempt = runAttemptCount + 1
        dao.insert(SyncTaskEntity(taskId, inputData.getLong(SyncScheduler.CREATED_AT, System.currentTimeMillis())))
        val query = CatalogQuery(
            inputData.getString(SyncScheduler.SEARCH_TEXT).orEmpty(),
            inputData.getBoolean(SyncScheduler.ASCENDING, true)
        )
        dao.setQuery(taskId, query.text, query.ascending)
        val previous = dao.find(taskId)
        if (previous?.status == SyncStatus.CANCELLED) return Result.failure()
        if (previous?.status == SyncStatus.SUCCEEDED) {
            SyncNotifications(applicationContext).show(SyncStatus.SUCCEEDED)
            return Result.success()
        }
        if (previous?.status == SyncStatus.FAILED) return Result.failure()

        if (attempt > MAX_ATTEMPTS) return fail(taskId, MAX_ATTEMPTS, previous?.error ?: CatalogError.Unknown.name)
        if (previous != null && previous.retryAt > System.currentTimeMillis()) {
            if (attempt == MAX_ATTEMPTS) return fail(taskId, attempt, previous.error ?: CatalogError.RateLimited.name)
            dao.update(taskId, SyncStatus.RETRYING, 0, attempt, previous.error, previous.retryAt)
            SyncNotifications(applicationContext).show(SyncStatus.RETRYING)
            return Result.retry()
        }

        return try {
            dao.update(taskId, SyncStatus.RUNNING, 0, attempt)
            setProgress(workDataOf("percent" to 0))
            SyncNotifications(applicationContext).show(SyncStatus.RUNNING)
            TrackRepository.get(applicationContext).refresh(query) {
                dao.update(taskId, SyncStatus.RUNNING, 50, attempt)
                setProgress(workDataOf("percent" to 50))
                SyncNotifications(applicationContext).show(SyncStatus.RUNNING, 50)
            }
            currentCoroutineContext().ensureActive()
            dao.update(taskId, SyncStatus.SUCCEEDED, 100, attempt)
            SyncNotifications(applicationContext).show(SyncStatus.SUCCEEDED)
            Result.success()
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable) {
                dao.update(taskId, SyncStatus.RETRYING, 0, attempt)
                if (dao.find(taskId)?.status == SyncStatus.RETRYING) {
                    SyncNotifications(applicationContext).show(SyncStatus.QUEUED)
                }
            }
            throw cancelled
        } catch (error: CatalogException) {
            currentCoroutineContext().ensureActive()
            val retryable = error.error in setOf(
                CatalogError.Connection, CatalogError.Timeout, CatalogError.Server, CatalogError.RateLimited
            )
            if (retryable && attempt < MAX_ATTEMPTS) {
                dao.update(taskId, SyncStatus.RETRYING, 0, attempt, error.error.name, error.retryAtMillis)
                SyncNotifications(applicationContext).show(SyncStatus.RETRYING)
                Result.retry()
            } else {
                fail(taskId, attempt, error.error.name)
            }
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            fail(taskId, attempt, CatalogError.Unknown.name)
        }
    }

    private suspend fun fail(taskId: String, attempt: Int, error: String): Result {
        dao.update(taskId, SyncStatus.FAILED, 0, attempt, error)
        SyncNotifications(applicationContext).show(SyncStatus.FAILED)
        return Result.failure()
    }

    companion object {
        const val MAX_ATTEMPTS = 3
    }
}

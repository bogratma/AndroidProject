package com.simpleplayer.data.sync

import android.content.Context
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.simpleplayer.data.local.SyncTaskDao
import com.simpleplayer.search.domain.TrackRepository
import javax.inject.Inject

internal class CatalogWorkerFactory @Inject constructor(
    private val dao: SyncTaskDao,
    private val repository: TrackRepository
) : WorkerFactory() {
    override fun createWorker(context: Context, workerClassName: String, params: WorkerParameters) =
        if (workerClassName == CatalogSyncWorker::class.java.name) {
            CatalogSyncWorker(context, params, dao, repository)
        } else null
}

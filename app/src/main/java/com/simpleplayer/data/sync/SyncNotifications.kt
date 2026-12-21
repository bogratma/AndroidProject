package com.simpleplayer.data.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.simpleplayer.MainActivity
import com.simpleplayer.R

internal class SyncNotifications(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun show(status: SyncStatus, progress: Int = 0) {
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, context.getString(R.string.sync_channel), NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val message = when (status) {
            SyncStatus.SUCCEEDED -> R.string.sync_succeeded
            SyncStatus.FAILED -> R.string.sync_failed
            SyncStatus.CANCELLED -> R.string.sync_cancelled
            SyncStatus.QUEUED -> R.string.sync_queued
            SyncStatus.RUNNING -> R.string.sync_running
            SyncStatus.RETRYING -> R.string.sync_retrying
        }
        val openApp = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(context.getString(R.string.sync_title))
            .setContentText(context.getString(message))
            .setContentIntent(openApp)
            .setOngoing(!status.finished)
            .setOnlyAlertOnce(!status.finished)
            .setAutoCancel(status.finished)
            .setProgress(
                if (status.finished) 0 else 100,
                if (status.finished) 0 else progress,
                !status.finished && progress == 0
            )
            .build()
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    companion object {
        private const val CHANNEL_ID = "catalog_sync"
        private const val NOTIFICATION_ID = 104
    }
}

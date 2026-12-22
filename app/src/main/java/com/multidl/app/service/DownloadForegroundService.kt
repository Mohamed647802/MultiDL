package com.multidl.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.multidl.app.MainActivity
import com.multidl.app.MultiDLApp
import com.multidl.app.R
import com.multidl.app.core.DownloadStatus
import com.multidl.app.core.DownloadTask
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class DownloadForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    companion object {
        const val CHANNEL_ID = "multidl_downloads"
        const val NOTIFICATION_ID = 4201
        const val ACTION_PAUSE_ALL = "com.multidl.app.ACTION_PAUSE_ALL"
        const val ACTION_CANCEL_TASK = "com.multidl.app.ACTION_CANCEL_TASK"
        const val EXTRA_TASK_ID = "extra_task_id"
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val queue = (application as MultiDLApp).container.queueManager
        ensureForeground(activeTasksFrom(queue.tasks.value))

        scope.launch {
            queue.tasks.collectLatest { tasks ->
                val active = activeTasksFrom(tasks)
                if (active.isEmpty()) {
                    kotlinx.coroutines.delay(400)
                    if (activeTasksFrom(queue.tasks.value).isEmpty()) {
                        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
                        stopSelf()
                    }
                } else {
                    runCatching {
                        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        nm.notify(NOTIFICATION_ID, buildNotification(active))
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val queue = (application as MultiDLApp).container.queueManager
        ensureForeground(activeTasksFrom(queue.tasks.value))
        when (intent?.action) {
            ACTION_PAUSE_ALL -> queue.pauseAllActive()
            ACTION_CANCEL_TASK -> {
                intent.getStringExtra(EXTRA_TASK_ID)?.let { queue.cancelTask(it) }
            }
        }
        return START_NOT_STICKY
    }

    private fun activeTasksFrom(tasks: List<DownloadTask>): List<DownloadTask> {
        return tasks.filter {
            it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.MERGING ||
                it.status == DownloadStatus.QUEUED
        }
    }

    private fun ensureForeground(activeTasks: List<DownloadTask>) {
        runCatching {
            val notification = buildNotification(activeTasks)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure {
            android.util.Log.w("MultiDL.Service", "startForeground failed safely: ${it.message}")
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun buildNotification(activeTasks: List<DownloadTask>): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseIntent = Intent(this, DownloadForegroundService::class.java).apply {
            action = ACTION_PAUSE_ALL
        }
        val pausePending = PendingIntent.getService(
            this,
            1,
            pauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val primary = activeTasks.firstOrNull {
            it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.MERGING
        } ?: activeTasks.firstOrNull()

        val title = when {
            primary == null -> getString(R.string.app_name)
            activeTasks.size > 1 -> "${primary.title.take(36)} (+${activeTasks.size - 1})"
            else -> primary.title.take(46)
        }

        val statusText = when {
            primary == null -> "..."
            primary.status == DownloadStatus.MERGING -> "Merging video + audio..."
            primary.status == DownloadStatus.QUEUED -> "Queued (${activeTasks.size})"
            else -> {
                val pct = "${primary.progress.toInt()}%"
                val speed = if (primary.speedText.isNotBlank()) " • ${primary.speedText}" else ""
                val eta = if (primary.etaSeconds > 0) " • ${formatEta(primary.etaSeconds)}" else ""
                "$pct$speed$eta"
            }
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(statusText)
            .setContentIntent(openPending)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (primary != null && primary.status == DownloadStatus.DOWNLOADING) {
            builder.setProgress(100, primary.progress.toInt(), false)
        } else {
            builder.setProgress(100, 0, true)
        }

        if (activeTasks.isNotEmpty()) {
            builder.addAction(
                android.R.drawable.ic_media_pause,
                "Pause",
                pausePending
            )
            if (primary != null) {
                val cancelIntent = Intent(this, DownloadForegroundService::class.java).apply {
                    action = ACTION_CANCEL_TASK
                    putExtra(EXTRA_TASK_ID, primary.id)
                }
                val cancelPending = PendingIntent.getService(
                    this,
                    2,
                    cancelIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    "Cancel",
                    cancelPending
                )
            }
        }

        return builder.build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.notification_channel_desc)
                }
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun formatEta(seconds: Long): String {
        val m = seconds / 60
        val s = seconds % 60
        return if (m > 0) "${m}m ${s}s" else "${s}s"
    }
}

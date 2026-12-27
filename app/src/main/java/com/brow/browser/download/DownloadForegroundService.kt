package com.brow.browser.download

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
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.brow.browser.BrowApp
import com.brow.browser.MainActivity
import com.brow.browser.data.DownloadStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class DownloadForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wakeLock: PowerManager.WakeLock? = null
    private val notifiedCompletedIds = mutableSetOf<String>()
    private val notifiedIssueIds = mutableSetOf<String>()
    private var lastNotifiedExportKey: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep downloads running, but stop any background video/audio when user swipes app from Recents
        com.brow.browser.media.MediaPlaybackController.stopAllPlayback(this)
        super.onTaskRemoved(rootIntent)
    }

    override fun onCreate() {
        super.onCreate()
        createChannels()
        acquireWakeLock()
        startForegroundCompat(buildProgressNotification("Preparing...", 0, true))

        val manager = (application as BrowApp).downloadManager
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        scope.launch {
            combine(manager.downloads, manager.exportState) { list, export -> list to export }
                .collect { (list, export) ->
                    // Post a one-time completion notification for any newly finished download
                    list.filter { it.status == DownloadStatus.COMPLETED && it.id !in notifiedCompletedIds }
                        .forEach { doneTask ->
                            notifiedCompletedIds.add(doneTask.id)
                            nm.notify(
                                doneTask.id.hashCode(),
                                buildCompletedNotification(doneTask.title, doneTask.statusText)
                            )
                        }

                    // Notify immediately if a download is corrupted or stopped unexpectedly
                    list.filter {
                        (it.status == DownloadStatus.CORRUPTED || (it.status == DownloadStatus.STOPPED && !it.userCancelled)) &&
                            it.id !in notifiedIssueIds
                    }.forEach { issueTask ->
                        notifiedIssueIds.add(issueTask.id)
                        val heading = if (issueTask.status == DownloadStatus.CORRUPTED) {
                            "Corrupt download detected"
                        } else {
                            "Download stopped · Tap to redownload"
                        }
                        nm.notify(
                            issueTask.id.hashCode(),
                            buildIssueNotification(heading, "${issueTask.title} • ${issueTask.errorReason ?: issueTask.statusText}")
                        )
                    }

                    // Notify on playlist export completion or error
                    if (export != null && !export.isRunning) {
                        val key = "${export.playlistName}:${export.isCompleted}:${export.error}:${export.outputUri}"
                        if (key != lastNotifiedExportKey) {
                            lastNotifiedExportKey = key
                            if (export.isCompleted) {
                                nm.notify(
                                    EXPORT_DONE_NOTIF_ID,
                                    buildCompletedNotification("Playlist exported: ${export.playlistName}", export.statusText)
                                )
                            } else if (!export.error.isNullOrBlank()) {
                                nm.notify(
                                    EXPORT_DONE_NOTIF_ID,
                                    buildIssueNotification("Playlist export failed", "${export.playlistName} • ${export.error}")
                                )
                            }
                        }
                    }

                    val active = list.filter {
                        it.status == DownloadStatus.DOWNLOADING ||
                            it.status == DownloadStatus.MUXING ||
                            it.status == DownloadStatus.QUEUED
                    }
                    val isExportRunning = export?.isRunning == true
                    if (active.isEmpty() && !isExportRunning) {
                        releaseWakeLock()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else if (isExportRunning && active.isEmpty()) {
                        val pct = ((export?.progress ?: 0f) * 100f).toInt().coerceIn(0, 100)
                        nm.notify(
                            NOTIF_ID,
                            buildProgressNotification(
                                "Exporting ${export?.playlistName} • ${export?.statusText}",
                                pct,
                                pct == 0
                            )
                        )
                    } else {
                        val avgProgress = ((active.sumOf { it.progress.toDouble() } / active.size) * 100).toInt()
                        val title = if (active.size == 1) {
                            active.first().title
                        } else {
                            "Downloading ${active.size} videos ($avgProgress%)"
                        }
                        val detail = if (isExportRunning) {
                            "${active.first().statusText} • Exporting ${export?.playlistName}"
                        } else {
                            active.first().statusText
                        }
                        nm.notify(NOTIF_ID, buildProgressNotification("$title • $detail", avgProgress, false))
                    }
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onDestroy() {
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Brow:DownloadWakeLock").apply {
                setReferenceCounted(false)
                acquire(60 * 60 * 1000L) // max 1 hour safety cap
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {
        }
        wakeLock = null
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val progressChannel = NotificationChannel(
                CHANNEL_PROGRESS,
                "Active Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows live progress for active background video downloads"
            }
            val doneChannel = NotificationChannel(
                CHANNEL_DONE,
                "Completed Downloads",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifies when a video finishes downloading"
            }
            nm.createNotificationChannel(progressChannel)
            nm.createNotificationChannel(doneChannel)
        }
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun buildProgressNotification(text: String, progress: Int, indeterminate: Boolean): Notification {
        return NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Brow Downloading")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress.coerceIn(0, 100), indeterminate)
            .setContentIntent(openAppIntent())
            .build()
    }

    private fun buildCompletedNotification(title: String, detail: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Download complete")
            .setContentText("$title • $detail")
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
    }

    private fun buildIssueNotification(title: String, detail: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
    }

    companion object {
        private const val CHANNEL_PROGRESS = "brow_downloads_progress"
        private const val CHANNEL_DONE = "brow_downloads_done"
        private const val NOTIF_ID = 4401
        private const val EXPORT_DONE_NOTIF_ID = 4402

        fun ensureRunning(context: Context) {
            try {
                val intent = Intent(context.applicationContext, DownloadForegroundService::class.java)
                ContextCompat.startForegroundService(context.applicationContext, intent)
            } catch (_: Exception) {
            }
        }
    }
}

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
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.brow.browser.BrowApp
import com.brow.browser.MainActivity
import com.brow.browser.data.DownloadStatus
import com.brow.browser.data.DownloadTask
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class DownloadForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wakeLock: PowerManager.WakeLock? = null

    // Track IDs already in terminal states when this service session starts so history never re-notifies
    private val knownCompletedIds = mutableSetOf<String>()
    private val knownIssueIds = mutableSetOf<String>()

    // Track newly finished/errored items in this session for a single consolidated summary notification
    private val sessionCompletedTitles = mutableListOf<String>()
    private val sessionIssueLines = mutableListOf<String>()

    private var lastNotifiedExportKey: String? = null
    private var lastProgressNotifyAtMs: Long = 0L
    private var lastProgressSummaryKey: String = ""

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

        // Seed baseline with already-completed / already-errored tasks & prior export state so restarting
        // the foreground service never replays notifications for old history.
        manager.downloads.value.forEach { task ->
            if (task.status == DownloadStatus.COMPLETED) {
                knownCompletedIds.add(task.id)
            } else if (task.status == DownloadStatus.CORRUPTED || (task.status == DownloadStatus.STOPPED && !task.userCancelled)) {
                knownIssueIds.add(task.id)
            }
        }
        manager.exportState.value?.takeIf { !it.isRunning }?.let { prevExport ->
            lastNotifiedExportKey = exportNotificationKey(prevExport)
        }

        scope.launch {
            combine(manager.downloads, manager.exportState) { list, export -> list to export }
                .collect { (list, export) ->
                    // Detect newly completed downloads in this session and update ONE consolidated notification
                    val newlyCompleted = list.filter {
                        it.status == DownloadStatus.COMPLETED && it.id !in knownCompletedIds
                    }
                    if (newlyCompleted.isNotEmpty()) {
                        newlyCompleted.forEach { doneTask ->
                            knownCompletedIds.add(doneTask.id)
                            sessionCompletedTitles.add(0, doneTask.title)
                        }
                        nm.notify(
                            COMPLETED_SUMMARY_NOTIF_ID,
                            buildCompletedSummaryNotification(sessionCompletedTitles)
                        )
                    }

                    // Detect newly corrupted/stopped downloads in this session and update ONE consolidated issue notification
                    val newlyErrored = list.filter {
                        (it.status == DownloadStatus.CORRUPTED || (it.status == DownloadStatus.STOPPED && !it.userCancelled)) &&
                            it.id !in knownIssueIds
                    }
                    if (newlyErrored.isNotEmpty()) {
                        newlyErrored.forEach { issueTask ->
                            knownIssueIds.add(issueTask.id)
                            val tag = if (issueTask.status == DownloadStatus.CORRUPTED) "Corrupt" else "Stopped"
                            val reason = issueTask.errorReason ?: issueTask.statusText
                            sessionIssueLines.add(0, "$tag: ${issueTask.title} • $reason")
                        }
                        nm.notify(
                            ISSUE_SUMMARY_NOTIF_ID,
                            buildIssueSummaryNotification(sessionIssueLines)
                        )
                    }

                    // Notify once on playlist export completion or error
                    if (export != null && !export.isRunning) {
                        val key = exportNotificationKey(export)
                        if (key != lastNotifiedExportKey) {
                            lastNotifiedExportKey = key
                            if (export.isCompleted) {
                                nm.notify(
                                    EXPORT_DONE_NOTIF_ID,
                                    buildSingleCompletedNotification(
                                        "Playlist exported: ${export.playlistName}",
                                        export.statusText
                                    )
                                )
                            } else if (!export.error.isNullOrBlank()) {
                                nm.notify(
                                    EXPORT_DONE_NOTIF_ID,
                                    buildSingleIssueNotification(
                                        "Playlist export failed",
                                        "${export.playlistName} • ${export.error}"
                                    )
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
                    } else {
                        updateProgressNotificationThrottled(nm, active, export, isExportRunning)
                    }
                }
        }
    }

    private fun updateProgressNotificationThrottled(
        nm: NotificationManager,
        active: List<DownloadTask>,
        export: com.brow.browser.data.PlaylistExportState?,
        isExportRunning: Boolean
    ) {
        val now = SystemClock.elapsedRealtime()
        val progress: Int
        val indeterminate: Boolean
        val text: String
        val summaryKey: String

        if (isExportRunning && active.isEmpty()) {
            progress = ((export?.progress ?: 0f) * 100f).toInt().coerceIn(0, 100)
            indeterminate = progress == 0
            text = "Exporting ${export?.playlistName} • ${export?.statusText}"
            summaryKey = "exp:${export?.playlistName}:$progress"
        } else {
            progress = ((active.sumOf { it.progress.toDouble() } / active.size) * 100).toInt().coerceIn(0, 100)
            indeterminate = false
            val title = if (active.size == 1) {
                active.first().title
            } else {
                "Downloading ${active.size} videos ($progress%)"
            }
            val detail = if (isExportRunning) {
                "${active.first().statusText} • Exporting ${export?.playlistName}"
            } else {
                active.first().statusText
            }
            text = "$title • $detail"
            summaryKey = "dl:${active.size}:${active.first().id}"
        }

        val countOrTargetChanged = summaryKey != lastProgressSummaryKey
        if (countOrTargetChanged || now - lastProgressNotifyAtMs >= PROGRESS_THROTTLE_MS) {
            lastProgressSummaryKey = summaryKey
            lastProgressNotifyAtMs = now
            nm.notify(NOTIF_ID, buildProgressNotification(text, progress, indeterminate))
        }
    }

    private fun exportNotificationKey(export: com.brow.browser.data.PlaylistExportState): String =
        "${export.playlistName}:${export.isCompleted}:${export.error}:${export.outputUri}"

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
                description = "Consolidated summary when videos finish downloading"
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

    private fun buildCompletedSummaryNotification(titles: List<String>): Notification {
        val count = titles.size
        val heading = if (count == 1) "Download complete" else "$count downloads complete"
        val summary = if (count == 1) {
            titles.first()
        } else {
            "Latest: ${titles.first()}"
        }
        val builder = NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(heading)
            .setContentText(summary)
            .setNumber(count)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())

        if (count > 1) {
            val inbox = NotificationCompat.InboxStyle().setBigContentTitle(heading)
            titles.take(5).forEach { inbox.addLine(it) }
            if (count > 5) {
                inbox.setSummaryText("+${count - 5} more videos")
            }
            builder.setStyle(inbox)
        }
        return builder.build()
    }

    private fun buildIssueSummaryNotification(lines: List<String>): Notification {
        val count = lines.size
        val heading = if (count == 1) "Download issue · Tap to redownload" else "$count downloads need attention"
        val builder = NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(heading)
            .setContentText(lines.first())
            .setNumber(count)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())

        if (count == 1) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(lines.first()))
        } else {
            val inbox = NotificationCompat.InboxStyle().setBigContentTitle(heading)
            lines.take(5).forEach { inbox.addLine(it) }
            if (count > 5) {
                inbox.setSummaryText("+${count - 5} more issues")
            }
            builder.setStyle(inbox)
        }
        return builder.build()
    }

    private fun buildSingleCompletedNotification(title: String, detail: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(detail)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
    }

    private fun buildSingleIssueNotification(title: String, detail: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
    }

    companion object {
        private const val CHANNEL_PROGRESS = "brow_downloads_progress"
        private const val CHANNEL_DONE = "brow_downloads_done"
        private const val NOTIF_ID = 4401
        private const val EXPORT_DONE_NOTIF_ID = 4402
        private const val COMPLETED_SUMMARY_NOTIF_ID = 4403
        private const val ISSUE_SUMMARY_NOTIF_ID = 4404
        private const val PROGRESS_THROTTLE_MS = 400L

        fun ensureRunning(context: Context) {
            try {
                val intent = Intent(context.applicationContext, DownloadForegroundService::class.java)
                ContextCompat.startForegroundService(context.applicationContext, intent)
            } catch (_: Exception) {
            }
        }
    }
}

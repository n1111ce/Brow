package com.brow.browser.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.brow.browser.MainActivity

interface BackgroundPlaybackControl {
    val title: String
    val subtitle: String
    val isPlaying: Boolean
    fun play()
    fun pause()
    fun stop()
}

object MediaPlaybackController {
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile var geckoControl: BackgroundPlaybackControl? = null
    @Volatile var popupControl: BackgroundPlaybackControl? = null
    @Volatile var studioControl: BackgroundPlaybackControl? = null

    @Volatile private var isAppInBackground: Boolean = false
    @Volatile private var pausedFromNotification: Boolean = false
    @Volatile private var lastActiveControl: BackgroundPlaybackControl? = null

    fun onAppBackgrounded(context: Context) {
        isAppInBackground = true
        pausedFromNotification = false
        syncNotification(context)
    }

    fun onAppForegrounded(context: Context) {
        isAppInBackground = false
        pausedFromNotification = false
        MediaPlaybackService.stopService(context)
    }

    fun syncNotification(context: Context) {
        val appCtx = context.applicationContext
        if (!isAppInBackground) {
            MediaPlaybackService.stopService(appCtx)
            return
        }

        val playing = findPlayingControl()
        if (playing != null) {
            lastActiveControl = playing
            pausedFromNotification = false
            MediaPlaybackService.startOrUpdate(
                context = appCtx,
                title = playing.title.ifBlank { "Playing video" },
                subtitle = playing.subtitle.ifBlank { "Playing in background · Swipe away to stop" },
                isPlaying = true
            )
        } else if (pausedFromNotification && lastActiveControl != null) {
            val ctrl = lastActiveControl!!
            MediaPlaybackService.startOrUpdate(
                context = appCtx,
                title = ctrl.title.ifBlank { "Video paused" },
                subtitle = "Paused · Swipe away to close",
                isPlaying = false
            )
        } else {
            lastActiveControl = null
            MediaPlaybackService.stopService(appCtx)
        }
    }

    fun togglePlayPause(context: Context) {
        val appCtx = context.applicationContext
        mainHandler.post {
            val playing = findPlayingControl()
            if (playing != null) {
                lastActiveControl = playing
                pausedFromNotification = true
                try {
                    playing.pause()
                } catch (_: Exception) {
                }
                syncNotification(appCtx)
            } else {
                val target = lastActiveControl ?: popupControl ?: studioControl ?: geckoControl
                if (target != null) {
                    pausedFromNotification = false
                    try {
                        target.play()
                    } catch (_: Exception) {
                    }
                    syncNotification(appCtx)
                } else {
                    stopAllPlayback(appCtx)
                }
            }
        }
    }

    fun stopAllPlayback(context: Context) {
        val appCtx = context.applicationContext
        pausedFromNotification = false
        lastActiveControl = null
        mainHandler.post {
            try { popupControl?.stop() } catch (_: Exception) {}
            try { studioControl?.stop() } catch (_: Exception) {}
            try { geckoControl?.stop() } catch (_: Exception) {}
        }
        MediaPlaybackService.stopService(appCtx)
    }

    private fun findPlayingControl(): BackgroundPlaybackControl? {
        popupControl?.takeIf { it.isPlaying }?.let { return it }
        studioControl?.takeIf { it.isPlaying }?.let { return it }
        geckoControl?.takeIf { it.isPlaying }?.let { return it }
        return null
    }
}

class MediaPlaybackService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_ALL -> {
                MediaPlaybackController.stopAllPlayback(this)
                stopForegroundAndSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PLAY_PAUSE -> {
                MediaPlaybackController.togglePlayPause(this)
                return START_NOT_STICKY
            }
            ACTION_DISMISS_ONLY -> {
                stopForegroundAndSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE, null -> {
                val title = intent?.getStringExtra(EXTRA_TITLE) ?: "Playing video"
                val subtitle = intent?.getStringExtra(EXTRA_SUBTITLE) ?: "Playing in background"
                val isPlaying = intent?.getBooleanExtra(EXTRA_IS_PLAYING, true) ?: true
                val notification = buildNotification(title, subtitle, isPlaying)
                if (isPlaying) {
                    startForegroundCompat(notification)
                } else {
                    // Detach from foreground when paused so the notification is swipe-dismissible on ALL Android versions
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        stopForeground(STOP_FOREGROUND_DETACH)
                    } else {
                        @Suppress("DEPRECATION")
                        stopForeground(false)
                    }
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(NOTIF_ID, notification)
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // User swiped Brow away from Recents / Task Manager -> immediately stop all background playback!
        MediaPlaybackController.stopAllPlayback(this)
        stopForegroundAndSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIF_ID)
        super.onDestroy()
    }

    private fun stopForegroundAndSelf() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (_: Exception) {
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIF_ID)
        stopSelf()
    }

    private fun startForegroundCompat(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIF_ID, notification)
            }
        } catch (_: Exception) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIF_ID, notification)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Background Video Playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Controls for videos playing in the background. Swipe away to stop."
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(title: String, subtitle: String, isPlaying: Boolean): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            301,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = Intent(this, MediaPlaybackService::class.java).apply {
            action = ACTION_TOGGLE_PLAY_PAUSE
        }
        val togglePending = PendingIntent.getService(
            this,
            302,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, MediaPlaybackService::class.java).apply {
            action = ACTION_STOP_ALL
        }
        val stopPending = PendingIntent.getService(
            this,
            303,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val toggleLabel = if (isPlaying) "Pause" else "Play"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(if (isPlaying) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(false)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setContentIntent(openPending)
            .setDeleteIntent(stopPending)
            .addAction(toggleIcon, toggleLabel, togglePending)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPending)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "brow_media_playback"
        private const val NOTIF_ID = 4910
        const val ACTION_UPDATE = "com.brow.browser.media.UPDATE"
        const val ACTION_TOGGLE_PLAY_PAUSE = "com.brow.browser.media.TOGGLE_PLAY_PAUSE"
        const val ACTION_STOP_ALL = "com.brow.browser.media.STOP_ALL"
        const val ACTION_DISMISS_ONLY = "com.brow.browser.media.DISMISS_ONLY"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_SUBTITLE = "subtitle"
        private const val EXTRA_IS_PLAYING = "isPlaying"

        fun startOrUpdate(context: Context, title: String, subtitle: String, isPlaying: Boolean) {
            try {
                val intent = Intent(context.applicationContext, MediaPlaybackService::class.java).apply {
                    action = ACTION_UPDATE
                    putExtra(EXTRA_TITLE, title)
                    putExtra(EXTRA_SUBTITLE, subtitle)
                    putExtra(EXTRA_IS_PLAYING, isPlaying)
                }
                if (isPlaying) {
                    ContextCompat.startForegroundService(context.applicationContext, intent)
                } else {
                    context.applicationContext.startService(intent)
                }
            } catch (_: Exception) {
            }
        }

        fun stopService(context: Context) {
            try {
                val nm = context.applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(NOTIF_ID)
                context.applicationContext.stopService(
                    Intent(context.applicationContext, MediaPlaybackService::class.java)
                )
            } catch (_: Exception) {
            }
        }
    }
}

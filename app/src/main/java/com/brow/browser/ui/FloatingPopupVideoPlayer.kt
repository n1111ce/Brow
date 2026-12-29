package com.brow.browser.ui

import android.net.Uri
import android.view.TextureView
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.brow.browser.data.MediaKind
import com.brow.browser.data.PopupVideoState
import com.brow.browser.engine.GeckoEngineManager
import com.brow.browser.ui.theme.AccentCyan
import com.brow.browser.ui.theme.AccentOrange
import com.brow.browser.ui.theme.AccentRed
import com.brow.browser.ui.theme.SurfaceSlate
import com.brow.browser.ui.theme.TextPrimary
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@Composable
fun FloatingPopupVideoPlayer(
    video: PopupVideoState,
    geckoEngine: GeckoEngineManager,
    forcePausedAndMuted: Boolean,
    pauseForBackground: Boolean,
    externalPauseToken: Int,
    onPopupStartedPlaying: () -> Unit,
    onClose: (lastPositionMs: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    var isExpanded by remember(video.id) { mutableStateOf(video.startExpanded) }
    var showControls by remember { mutableStateOf(true) }
    var isPlaying by remember(video.id) { mutableStateOf(true) }
    var isBuffering by remember(video.id) { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var playerVolume by remember { mutableFloatStateOf(1.0f) } // Independent per-video volume (0.0..1.0)
    var isScrubbing by remember(video.id) { mutableStateOf(false) }
    var scrubFraction by remember(video.id) { mutableFloatStateOf(0f) }
    var errorText by remember(video.id) { mutableStateOf<String?>(null) }
    var positionMs by remember(video.id) { mutableLongStateOf(video.startPositionMs) }
    var durationMs by remember(video.id) { mutableLongStateOf(0L) }
    // Native video aspect ratio (width / height), updated dynamically from ExoPlayer onVideoSizeChanged
    var videoAspectRatio by remember(video.id) { mutableFloatStateOf(16f / 9f) }

    var useGeckoBridge by remember(video.id) { mutableStateOf(false) }
    var triedHlsFallback by remember(video.id, useGeckoBridge) { mutableStateOf(false) }

    val exoPlayer = remember(video.id, useGeckoBridge) {
        val requestHeaders = buildMap {
            putAll(video.headers)
            if (keys.none { it.equals("Referer", ignoreCase = true) } && video.pageUrl.isNotBlank()) {
                put("Referer", video.pageUrl)
            }
            if (keys.none { it.equals("User-Agent", ignoreCase = true) }) {
                put(
                    "User-Agent",
                    geckoEngine.resolveEffectiveUserAgentForUrl(video.pageUrl.ifBlank { video.url })
                )
            }
        }
        val dataSourceFactory: DataSource.Factory = if (useGeckoBridge) {
            val ref = requestHeaders.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value
                ?: video.pageUrl
            GeckoBridgeDataSourceFactory(
                geckoEngine = geckoEngine,
                referer = ref,
                headers = requestHeaders
            )
        } else {
            val okHttp = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()

            OkHttpDataSource.Factory(okHttp)
                .setDefaultRequestProperties(requestHeaders)
        }

        val mediaSourceFactory = DefaultMediaSourceFactory(context)
            .setDataSourceFactory(dataSourceFactory)

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        // handleAudioFocus = false lets background music apps keep playing while this video uses
        // its own independent volume slider (0%..100%)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttrs, false)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                volume = if (forcePausedAndMuted || isMuted) 0f else playerVolume
                val itemBuilder = MediaItem.Builder().setUri(Uri.parse(video.url))
                when {
                    video.kind == MediaKind.HLS || video.url.contains(".m3u8", ignoreCase = true) -> {
                        itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
                    }
                    video.kind == MediaKind.DASH || video.url.contains(".mpd", ignoreCase = true) -> {
                        itemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
                    }
                }
                setMediaItem(itemBuilder.build())
                if (video.startPositionMs > 0L) {
                    seekTo(video.startPositionMs)
                }
                playWhenReady = !forcePausedAndMuted
                prepare()
            }
    }

    DisposableEffect(exoPlayer) {
        val control = object : com.brow.browser.media.BackgroundPlaybackControl {
            override val title: String get() = video.title.ifBlank { "Popup video" }
            override val subtitle: String get() = "Popup player · Swipe away to stop"
            override val isPlaying: Boolean get() = exoPlayer.isPlaying
            override fun play() { exoPlayer.play() }
            override fun pause() { exoPlayer.pause() }
            override fun stop() {
                exoPlayer.pause()
                exoPlayer.stop()
            }
        }
        com.brow.browser.media.MediaPlaybackController.popupControl = control

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) {
                    onPopupStartedPlaying()
                }
                com.brow.browser.media.MediaPlaybackController.syncNotification(context)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) /
                        videoSize.height.toFloat()
                    if (ratio.isFinite() && ratio > 0f) {
                        videoAspectRatio = ratio.coerceIn(0.45f, 2.5f)
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    errorText = null
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                // 1. If OkHttp was rejected by Cloudflare/CDN (403/HTML -> container/manifest error),
                //    automatically switch to Firefox's own Gecko network stack (full TLS + HttpOnly cookies)!
                val isProtectedOrMalformed =
                    error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                        error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ||
                        error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                        error.errorCode == PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE
                if (isProtectedOrMalformed && !useGeckoBridge && geckoEngine.isBrowserFetchAvailable()) {
                    isBuffering = true
                    errorText = null
                    useGeckoBridge = true
                    return
                }

                // 2. Extensionless HLS streams can still fail progressive container parsing; retry once as HLS
                if (
                    error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED &&
                    !triedHlsFallback &&
                    video.kind != MediaKind.HLS
                ) {
                    triedHlsFallback = true
                    isBuffering = true
                    errorText = null
                    val hlsItem = MediaItem.Builder()
                        .setUri(Uri.parse(video.url))
                        .setMimeType(MimeTypes.APPLICATION_M3U8)
                        .build()
                    exoPlayer.setMediaItem(hlsItem)
                    if (video.startPositionMs > 0L) exoPlayer.seekTo(video.startPositionMs)
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = !forcePausedAndMuted
                    return
                }
                isBuffering = false
                errorText = "Unable to play stream"
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            if (com.brow.browser.media.MediaPlaybackController.popupControl === control) {
                com.brow.browser.media.MediaPlaybackController.popupControl = null
                com.brow.browser.media.MediaPlaybackController.syncNotification(context)
            }
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Pause popup cleanly if the user starts playing an in-page video (prevents double playback)
    LaunchedEffect(externalPauseToken) {
        if (externalPauseToken > 0 && exoPlayer.isPlaying) {
            exoPlayer.pause()
        }
    }

    // Safe Browsing Bluetooth lock, Background Video toggle, and independent volume enforcement
    LaunchedEffect(exoPlayer, forcePausedAndMuted, pauseForBackground, isMuted, playerVolume) {
        if (forcePausedAndMuted) {
            exoPlayer.pause()
            exoPlayer.volume = 0f
        } else {
            exoPlayer.volume = if (isMuted) 0f else playerVolume.coerceIn(0f, 1f)
            if (pauseForBackground) {
                exoPlayer.pause()
            }
        }
    }

    // Poll playback position smoothly for progress bar
    LaunchedEffect(exoPlayer, isPlaying, isScrubbing) {
        while (true) {
            if (!isScrubbing) {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            }
            val dur = exoPlayer.duration
            if (dur > 0L) durationMs = dur
            delay(350L)
        }
    }

    // Auto-hide controls after 3.5s while playing (never while actively scrubbing)
    LaunchedEffect(showControls, isPlaying, isScrubbing) {
        if (showControls && isPlaying && !isScrubbing && errorText == null) {
            delay(3500L)
            showControls = false
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val containerW = constraints.maxWidth.toFloat()
        val containerH = constraints.maxHeight.toFloat()
        val containerWDp = with(density) { containerW.toDp().value }
        val containerHDp = with(density) { containerH.toDp().value }

        val minWidthDp = if (videoAspectRatio < 1f) 128f else 160f
        val maxWidthByScreenW = (containerWDp - 16f).coerceAtLeast(180f)
        val maxWidthByScreenH = ((containerHDp - 48f) * videoAspectRatio).coerceAtLeast(180f)
        val maxWidthDp = minOf(maxWidthByScreenW, maxWidthByScreenH).coerceAtLeast(minWidthDp)

        var playerWidthDp by remember(video.id) {
            val initialW = if (video.startExpanded) maxWidthDp else 232f
            mutableFloatStateOf(initialW.coerceIn(minWidthDp, maxWidthDp))
        }
        val clampedWidthDp = playerWidthDp.coerceIn(minWidthDp, maxWidthDp)
        val playerHeightDp = clampedWidthDp / videoAspectRatio
        val playerWPx = with(density) { clampedWidthDp.dp.toPx() }
        val playerHPx = with(density) { playerHeightDp.dp.toPx() }
        val marginPx = with(density) { 8.dp.toPx() }

        var offsetX by remember(video.id) {
            val initX = if (video.startExpanded) {
                ((containerW - playerWPx) / 2f).coerceAtLeast(marginPx)
            } else {
                (containerW - playerWPx - marginPx).coerceAtLeast(marginPx)
            }
            mutableFloatStateOf(initX)
        }
        var offsetY by remember(video.id) {
            val initY = if (video.startExpanded) {
                ((containerH - playerHPx) / 2f).coerceAtLeast(marginPx)
            } else {
                (containerH - playerHPx - with(density) { 84.dp.toPx() }).coerceAtLeast(marginPx)
            }
            mutableFloatStateOf(initY)
        }

        // Sync isExpanded indicator for top-right quick-resize button
        isExpanded = clampedWidthDp >= (minWidthDp + maxWidthDp) * 0.55f

        // Keep floating window inside screen bounds if resized, aspect ratio updates, or rotated
        LaunchedEffect(containerW, containerH, playerWPx, playerHPx) {
            offsetX = offsetX.coerceIn(marginPx, (containerW - playerWPx - marginPx).coerceAtLeast(marginPx))
            offsetY = offsetY.coerceIn(marginPx, (containerH - playerHPx - marginPx).coerceAtLeast(marginPx))
        }

        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .width(clampedWidthDp.dp)
                .height(playerHeightDp.dp)
                .shadow(16.dp, RoundedCornerShape(14.dp))
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black)
                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(14.dp))
                .pointerInput(containerW, containerH, minWidthDp, maxWidthDp, videoAspectRatio) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val oldW = playerWidthDp.coerceIn(minWidthDp, maxWidthDp)
                        val newW = (oldW * zoom).coerceIn(minWidthDp, maxWidthDp)
                        val oldWPx = oldW * density.density
                        val oldHPx = (oldW / videoAspectRatio) * density.density
                        val newWPx = newW * density.density
                        val newHPx = (newW / videoAspectRatio) * density.density

                        // Keep zoom centered around the popup center while applying pan
                        val centerShiftX = (oldWPx - newWPx) / 2f
                        val centerShiftY = (oldHPx - newHPx) / 2f
                        playerWidthDp = newW
                        offsetX = (offsetX + pan.x + centerShiftX)
                            .coerceIn(marginPx, (containerW - newWPx - marginPx).coerceAtLeast(marginPx))
                        offsetY = (offsetY + pan.y + centerShiftY)
                            .coerceIn(marginPx, (containerH - newHPx - marginPx).coerceAtLeast(marginPx))
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    showControls = !showControls
                }
        ) {
            // Hardware-accelerated TextureView (clips cleanly to rounded corners & drags with zero flicker)
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        exoPlayer.setVideoTextureView(this)
                    }
                },
                update = { view ->
                    exoPlayer.setVideoTextureView(view)
                },
                modifier = Modifier.fillMaxSize()
            )

            if (isBuffering && errorText == null) {
                CircularProgressIndicator(
                    color = Color.White.copy(alpha = 0.9f),
                    strokeWidth = 2.dp,
                    modifier = Modifier
                        .size(26.dp)
                        .align(Alignment.Center)
                )
            }

            if (errorText != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.82f))
                        .padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = errorText!!,
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2
                    )
                }
            }

            if (showControls || errorText != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.44f))
                        .padding(horizontal = 7.dp, vertical = 6.dp)
                ) {
                    // Top bar: Title + Resize + Close
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = video.title,
                            color = TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(start = 4.dp)
                        )
                        PopupControlIcon(
                            icon = if (isExpanded) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull,
                            contentDescription = "Resize popup",
                            onClick = {
                                playerWidthDp = if (isExpanded) 232f.coerceIn(minWidthDp, maxWidthDp) else (maxWidthDp * 0.94f).coerceIn(minWidthDp, maxWidthDp)
                            }
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        PopupControlIcon(
                            icon = Icons.Default.Close,
                            contentDescription = "Close popup",
                            onClick = {
                                val latestPos = exoPlayer.currentPosition.coerceAtLeast(positionMs).coerceAtLeast(0L)
                                onClose(latestPos)
                            }
                        )
                    }

                    // Center controls: -10s, Play/Pause, +10s
                    if (errorText == null) {
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PopupControlIcon(
                                icon = Icons.Default.Replay10,
                                contentDescription = "Back 10s",
                                size = 30.dp,
                                onClick = {
                                    exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                                }
                            )
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.94f))
                                    .clickable {
                                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.Black,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            PopupControlIcon(
                                icon = Icons.Default.Forward10,
                                contentDescription = "Forward 10s",
                                size = 30.dp,
                                onClick = {
                                    val maxPos = if (durationMs > 0L) durationMs else Long.MAX_VALUE
                                    exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(maxPos))
                                }
                            )
                        }
                    }

                    // Bottom controls: Seekable progress bar + independent Video Volume slider (0-100%)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .padding(start = 2.dp, end = 26.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        val liveFraction = if (durationMs > 0L) {
                            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        val displayFraction = if (isScrubbing) scrubFraction else liveFraction
                        val displayPosMs = if (isScrubbing && durationMs > 0L) {
                            (scrubFraction * durationMs).toLong()
                        } else positionMs

                        // Row 1: Interactive seekable progress bar (tap or drag left/right)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PopupScrubberBar(
                                fraction = displayFraction,
                                activeColor = Color.White,
                                enabled = durationMs > 0L,
                                onScrubStart = { f ->
                                    isScrubbing = true
                                    scrubFraction = f
                                    showControls = true
                                },
                                onScrubChange = { f ->
                                    scrubFraction = f
                                    if (durationMs > 0L) {
                                        exoPlayer.seekTo((f * durationMs).toLong())
                                    }
                                },
                                onScrubEnd = { f ->
                                    if (durationMs > 0L) {
                                        val target = (f * durationMs).toLong()
                                        positionMs = target
                                        exoPlayer.seekTo(target)
                                    }
                                    isScrubbing = false
                                },
                                modifier = Modifier.weight(1f)
                            )
                            if (durationMs > 0L) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${formatTimeMs(displayPosMs)} / ${formatTimeMs(durationMs)}",
                                    color = Color.White.copy(alpha = 0.88f),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        // Row 2: Mute toggle + Independent Video Volume slider (0%..100%)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val effectiveVol = if (isMuted) 0f else playerVolume
                            PopupControlIcon(
                                icon = if (isMuted || playerVolume <= 0.01f) {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                },
                                contentDescription = if (isMuted) "Unmute" else "Mute",
                                size = 22.dp,
                                iconSize = 14.dp,
                                onClick = {
                                    isMuted = !isMuted
                                    if (!isMuted && playerVolume <= 0.02f) playerVolume = 0.5f
                                }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            PopupScrubberBar(
                                fraction = effectiveVol,
                                activeColor = AccentCyan,
                                enabled = true,
                                onScrubStart = { f ->
                                    isMuted = f <= 0.01f
                                    playerVolume = f.coerceIn(0f, 1f)
                                    showControls = true
                                },
                                onScrubChange = { f ->
                                    isMuted = f <= 0.01f
                                    playerVolume = f.coerceIn(0f, 1f)
                                },
                                onScrubEnd = { f ->
                                    isMuted = f <= 0.01f
                                    playerVolume = f.coerceIn(0f, 1f)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${(effectiveVol * 100f).roundToInt()}%",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Always-grabbable Bottom-Right Corner Resize Handle (drag outward/inward to zoom popup)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(28.dp)
                    .pointerInput(containerW, containerH, minWidthDp, maxWidthDp, videoAspectRatio) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val deltaDp = (dragAmount.x + dragAmount.y * 0.75f) / density.density
                            val newW = (playerWidthDp + deltaDp).coerceIn(minWidthDp, maxWidthDp)
                            val newWPx = newW * density.density
                            val newHPx = (newW / videoAspectRatio) * density.density
                            playerWidthDp = newW
                            offsetX = offsetX.coerceIn(marginPx, (containerW - newWPx - marginPx).coerceAtLeast(marginPx))
                            offsetY = offsetY.coerceIn(marginPx, (containerH - newHPx - marginPx).coerceAtLeast(marginPx))
                        }
                    },
                contentAlignment = Alignment.BottomEnd
            ) {
                Canvas(
                    modifier = Modifier
                        .size(15.dp)
                        .padding(end = 4.dp, bottom = 4.dp)
                ) {
                    val stroke = 1.75.dp.toPx()
                    val gripColor = Color.White.copy(alpha = if (showControls) 0.75f else 0.35f)
                    drawLine(
                        color = gripColor,
                        start = androidx.compose.ui.geometry.Offset(size.width * 0.25f, size.height),
                        end = androidx.compose.ui.geometry.Offset(size.width, size.height * 0.25f),
                        strokeWidth = stroke,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                    drawLine(
                        color = gripColor,
                        start = androidx.compose.ui.geometry.Offset(size.width * 0.62f, size.height),
                        end = androidx.compose.ui.geometry.Offset(size.width, size.height * 0.62f),
                        strokeWidth = stroke,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                }
            }
        }
    }
}

@Composable
private fun PopupControlIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    size: androidx.compose.ui.unit.Dp = 26.dp,
    iconSize: androidx.compose.ui.unit.Dp = 16.dp,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun PopupScrubberBar(
    fraction: Float,
    activeColor: Color,
    enabled: Boolean,
    onScrubStart: (Float) -> Unit,
    onScrubChange: (Float) -> Unit,
    onScrubEnd: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val clamped = fraction.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .height(18.dp)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val f = (offset.x / w).coerceIn(0f, 1f)
                    onScrubStart(f)
                    onScrubEnd(f)
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                var currentFrac = clamped
                detectHorizontalDragGestures(
                    onDragStart = { startOffset ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        currentFrac = (startOffset.x / w).coerceIn(0f, 1f)
                        onScrubStart(currentFrac)
                    },
                    onDragEnd = {
                        onScrubEnd(currentFrac)
                    },
                    onDragCancel = {
                        onScrubEnd(currentFrac)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        currentFrac = (change.position.x / w).coerceIn(0f, 1f)
                        onScrubChange(currentFrac)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
        ) {
            val cy = size.height / 2f
            val trackH = 3.5.dp.toPx()
            val thumbR = 5.5.dp.toPx()
            val usableW = (size.width - thumbR * 2f).coerceAtLeast(1f)
            val thumbX = thumbR + usableW * clamped

            // Background track
            drawLine(
                color = SurfaceSlate.copy(alpha = 0.85f),
                start = androidx.compose.ui.geometry.Offset(thumbR, cy),
                end = androidx.compose.ui.geometry.Offset(size.width - thumbR, cy),
                strokeWidth = trackH,
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
            // Active filled track
            drawLine(
                color = activeColor,
                start = androidx.compose.ui.geometry.Offset(thumbR, cy),
                end = androidx.compose.ui.geometry.Offset(thumbX, cy),
                strokeWidth = trackH,
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
            // Draggable circular thumb
            drawCircle(
                color = Color.White,
                radius = thumbR,
                center = androidx.compose.ui.geometry.Offset(thumbX, cy)
            )
            drawCircle(
                color = activeColor,
                radius = thumbR * 0.6f,
                center = androidx.compose.ui.geometry.Offset(thumbX, cy)
            )
        }
    }
}

private fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0L) {
        String.format("%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format("%d:%02d", mins, secs)
    }
}

@OptIn(UnstableApi::class)
private class GeckoBridgeDataSourceFactory(
    private val geckoEngine: GeckoEngineManager,
    private val referer: String,
    private val headers: Map<String, String>
) : DataSource.Factory {
    override fun createDataSource(): DataSource = GeckoBridgeDataSource(geckoEngine, referer, headers)
}

@OptIn(UnstableApi::class)
private class GeckoBridgeDataSource(
    private val geckoEngine: GeckoEngineManager,
    private val referer: String,
    private val headers: Map<String, String>
) : BaseDataSource(true) {

    private var currentUri: Uri? = null
    private var data: ByteArray = ByteArray(0)
    private var readPosition: Int = 0
    private var bytesRemaining: Int = 0
    private var opened: Boolean = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        currentUri = dataSpec.uri
        val url = dataSpec.uri.toString()
        val rangeHeader = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() ->
                "bytes=${dataSpec.position}-${dataSpec.position + dataSpec.length - 1}"
            dataSpec.position > 0L ->
                "bytes=${dataSpec.position}-"
            else -> null
        }

        val fetched = runBlocking {
            geckoEngine.fetchBytesViaBrowser(url, referer, rangeHeader, headers)
        }.getOrElse { err ->
            throw IOException(err.message ?: "Browser fetch failed", err)
        }

        // Detect HTML error/challenge pages instead of letting Media3 fail with a cryptic parser error
        if (fetched.size >= 14) {
            val head = String(fetched, 0, min(64, fetched.size), Charsets.UTF_8).trimStart().lowercase()
            if (head.startsWith("<!doctype html") || head.startsWith("<html")) {
                throw IOException("Stream returned HTML instead of video")
            }
        }

        data = fetched
        readPosition = 0
        bytesRemaining = fetched.size
        opened = true
        transferStarted(dataSpec)
        return bytesRemaining.toLong()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0) return C.RESULT_END_OF_INPUT
        val toRead = min(length, bytesRemaining)
        System.arraycopy(data, readPosition, buffer, offset, toRead)
        readPosition += toRead
        bytesRemaining -= toRead
        bytesTransferred(toRead)
        return toRead
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        currentUri = null
        data = ByteArray(0)
        readPosition = 0
        bytesRemaining = 0
        if (opened) {
            opened = false
            transferEnded()
        }
    }
}

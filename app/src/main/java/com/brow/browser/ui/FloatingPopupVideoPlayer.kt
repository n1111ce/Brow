package com.brow.browser.ui

import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.brow.browser.R
import com.brow.browser.data.PopupVideoState
import com.brow.browser.engine.GeckoEngineManager
import com.brow.browser.media.BackgroundPlaybackControl
import com.brow.browser.media.GeckoBridgeDataSourceFactory
import com.brow.browser.media.MediaPlaybackController
import com.brow.browser.media.SharedMediaHttpClient
import com.brow.browser.ui.components.formatClockTime
import com.brow.browser.ui.media.MediaScrubberBar
import com.brow.browser.ui.theme.AccentCyan
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.BgObsidian
import com.brow.browser.ui.theme.BrowRadius
import com.brow.browser.ui.theme.PillShape
import com.brow.browser.ui.theme.ScrimHeavy
import com.brow.browser.ui.theme.ScrimMedium
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Draggable, pinch-resizable floating Media3 popup video player:
 * - Uses SharedMediaHttpClient & extracted GeckoBridgeDataSourceFactory (no per-video thread-pool leaks)
 * - Derived isExpanded state (zero composition-time state mutations)
 * - Adaptive controls: clean mute toggle in compact mode, independent volume slider when expanded
 * - Interactive Retry button on stream error, corner resize grip fades with controls
 */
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

    var showControls by remember { mutableStateOf(true) }
    var isPlaying by remember(video.id) { mutableStateOf(true) }
    var isBuffering by remember(video.id) { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var playerVolume by remember { mutableFloatStateOf(1.0f) }
    var isScrubbing by remember(video.id) { mutableStateOf(false) }
    var errorText by remember(video.id) { mutableStateOf<String?>(null) }
    var positionMs by remember(video.id) { mutableLongStateOf(video.startPositionMs) }
    var durationMs by remember(video.id) { mutableLongStateOf(0L) }
    var videoAspectRatio by remember(video.id) { mutableFloatStateOf(16f / 9f) }

    var useGeckoBridge by remember(video.id) { mutableStateOf(false) }
    var retryCounter by remember(video.id) { mutableIntStateOf(0) }
    var triedHlsFallback by remember(video.id, useGeckoBridge, retryCounter) { mutableStateOf(false) }

    val exoPlayer = remember(video.id, useGeckoBridge, retryCounter) {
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
            OkHttpDataSource.Factory(SharedMediaHttpClient.instance).apply {
                setDefaultRequestProperties(requestHeaders)
            }
        }

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
            .apply {
                val lowerUrl = video.url.lowercase()
                val mimeType = when {
                    lowerUrl.contains(".m3u8") -> MimeTypes.APPLICATION_M3U8
                    lowerUrl.contains(".mpd") -> MimeTypes.APPLICATION_MPD
                    else -> null
                }
                val itemBuilder = MediaItem.Builder().setUri(video.url)
                if (mimeType != null) itemBuilder.setMimeType(mimeType)
                setMediaItem(itemBuilder.build())
                if (video.startPositionMs > 0L) {
                    seekTo(video.startPositionMs)
                }
                playWhenReady = !forcePausedAndMuted && !pauseForBackground
                prepare()
            }
    }

    // Lifecycle & BackgroundPlaybackControl
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    errorText = null
                    durationMs = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) {
                    onPopupStartedPlaying()
                }
                MediaPlaybackController.syncNotification(context)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) /
                        videoSize.height.toFloat()
                    if (ratio in 0.35f..3.0f) {
                        videoAspectRatio = ratio
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                if (!triedHlsFallback && !video.url.lowercase().contains(".m3u8")) {
                    triedHlsFallback = true
                    val item = MediaItem.Builder()
                        .setUri(video.url)
                        .setMimeType(MimeTypes.APPLICATION_M3U8)
                        .build()
                    exoPlayer.setMediaItem(item)
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                } else if (!useGeckoBridge) {
                    useGeckoBridge = true
                } else {
                    errorText = "Unable to play this stream"
                }
            }
        }

        exoPlayer.addListener(listener)

        MediaPlaybackController.popupControl = object : BackgroundPlaybackControl {
            override val title: String get() = video.title.ifBlank { "Popup Video" }
            override val subtitle: String get() = "Floating Player"
            override val isPlaying: Boolean get() = exoPlayer.isPlaying
            override fun play() { exoPlayer.play() }
            override fun pause() { exoPlayer.pause() }
            override fun stop() {
                exoPlayer.pause()
                onClose(exoPlayer.currentPosition.coerceAtLeast(0L))
            }
        }

        onDispose {
            MediaPlaybackController.popupControl = null
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Sync volume/mute & forced pause states
    LaunchedEffect(exoPlayer, isMuted, playerVolume, forcePausedAndMuted) {
        exoPlayer.volume = if (isMuted || forcePausedAndMuted) 0f else playerVolume.coerceIn(0f, 1f)
        if (forcePausedAndMuted && exoPlayer.isPlaying) {
            exoPlayer.pause()
        }
    }

    LaunchedEffect(pauseForBackground) {
        if (pauseForBackground && exoPlayer.isPlaying) {
            exoPlayer.pause()
        }
    }

    LaunchedEffect(externalPauseToken) {
        if (externalPauseToken > 0 && exoPlayer.isPlaying) {
            exoPlayer.pause()
        }
    }

    // Auto-hide controls after 3.5s while playing
    LaunchedEffect(showControls, isPlaying, isScrubbing) {
        if (showControls && isPlaying && !isScrubbing && errorText == null) {
            delay(3500L)
            showControls = false
        }
    }

    // Position ticker (paused during drag scrubbing)
    LaunchedEffect(exoPlayer, isPlaying, isScrubbing) {
        while (true) {
            if (!isScrubbing) {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                val d = exoPlayer.duration
                if (d > 0L && d != C.TIME_UNSET) durationMs = d
            }
            delay(if (isPlaying) 250L else 600L)
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val parentW = maxWidth
        val parentH = maxHeight
        val marginDp = 12.dp
        val maxW = (parentW - marginDp * 2).coerceAtLeast(220.dp)
        val maxH = (parentH - 96.dp).coerceAtLeast(180.dp)
        val minW = if (videoAspectRatio < 0.85f) 152.dp else 232.dp

        var widthDpFloat by remember(video.id) {
            mutableFloatStateOf(
                if (video.startExpanded) maxW.value else 264f.coerceAtMost(maxW.value)
            )
        }
        val clampedWidthDp = widthDpFloat.coerceIn(minW.value, maxW.value)
        val computedHeightDp = (clampedWidthDp / videoAspectRatio).coerceIn(136f, maxH.value)
        val isExpanded by remember(clampedWidthDp, minW, maxW) {
            derivedStateOf { clampedWidthDp >= (minW.value + maxW.value) * 0.55f }
        }

        val widthPx = with(density) { clampedWidthDp.dp.toPx() }
        val heightPx = with(density) { computedHeightDp.dp.toPx() }
        val parentWPx = with(density) { parentW.toPx() }
        val parentHPx = with(density) { parentH.toPx() }
        val marginPx = with(density) { marginDp.toPx() }

        var offsetX by remember(video.id) {
            mutableFloatStateOf(((parentWPx - widthPx) - marginPx).coerceAtLeast(marginPx))
        }
        var offsetY by remember(video.id) {
            mutableFloatStateOf(with(density) { 86.dp.toPx() })
        }

        val maxOffsetX = (parentWPx - widthPx - marginPx).coerceAtLeast(marginPx)
        val maxOffsetY = (parentHPx - heightPx - marginPx).coerceAtLeast(marginPx)
        val safeX = offsetX.coerceIn(marginPx, maxOffsetX)
        val safeY = offsetY.coerceIn(marginPx, maxOffsetY)

        val shape = RoundedCornerShape(BrowRadius.lg)

        Box(
            modifier = Modifier
                .offset { IntOffset(safeX.roundToInt(), safeY.roundToInt()) }
                .width(clampedWidthDp.dp)
                .height(computedHeightDp.dp)
                .shadow(18.dp, shape)
                .clip(shape)
                .background(Color.Black)
                .border(1.dp, SurfaceBorder, shape)
                .pointerInput(video.id) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        if (zoom != 1f) {
                            widthDpFloat = (widthDpFloat * zoom).coerceIn(minW.value, maxW.value)
                        }
                        offsetX += pan.x
                        offsetY += pan.y
                    }
                }
                .pointerInput(video.id) {
                    detectTapGestures(
                        onTap = { showControls = !showControls },
                        onDoubleTap = {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        }
                    )
                }
        ) {
            AndroidView(
                factory = { ctx ->
                    val pv = LayoutInflater.from(ctx).inflate(R.layout.studio_player_view, null) as PlayerView
                    pv.player = exoPlayer
                    pv.useController = false
                    pv.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    pv
                },
                update = { pv ->
                    if (pv.player !== exoPlayer) pv.player = exoPlayer
                },
                modifier = Modifier.fillMaxSize()
            )

            // Loading spinner
            if (isBuffering && errorText == null) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(28.dp),
                    strokeWidth = 2.5.dp,
                    color = TextPrimary
                )
            }

            // Stream error overlay with Retry CTA
            errorText?.let { msg ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ScrimHeavy)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        maxLines = 2
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .clip(PillShape)
                                .background(TextPrimary)
                                .clickable {
                                    errorText = null
                                    isBuffering = true
                                    useGeckoBridge = !useGeckoBridge
                                    retryCounter += 1
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = BgObsidian, modifier = Modifier.size(14.dp))
                            Text("Retry", style = MaterialTheme.typography.labelMedium, color = BgObsidian, fontWeight = FontWeight.SemiBold)
                        }
                        Row(
                            modifier = Modifier
                                .clip(PillShape)
                                .background(ScrimMedium)
                                .border(1.dp, SurfaceBorder, PillShape)
                                .clickable { onClose(positionMs) }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Close", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                        }
                    }
                }
            }

            // Adaptive Overlay Controls
            AnimatedVisibility(
                visible = showControls && errorText == null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Top bar
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(ScrimHeavy.copy(alpha = 0.78f), Color.Transparent)))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = video.title.ifBlank { "Popup Video" },
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        PopupControlButton(
                            icon = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isMuted) "Unmute" else "Mute",
                            onClick = { isMuted = !isMuted }
                        )
                        PopupControlButton(
                            icon = if (isExpanded) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull,
                            contentDescription = if (isExpanded) "Compact" else "Expand",
                            onClick = {
                                widthDpFloat = if (isExpanded) minW.value.coerceAtLeast(248f) else maxW.value
                            }
                        )
                        PopupControlButton(
                            icon = Icons.Default.Close,
                            contentDescription = "Close popup",
                            onClick = { onClose(exoPlayer.currentPosition.coerceAtLeast(0L)) }
                        )
                    }

                    // Center playback controls
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isExpanded) 16.dp else 10.dp)
                    ) {
                        PopupControlButton(
                            icon = Icons.Default.Replay10,
                            contentDescription = "Rewind 10s",
                            size = 34.dp,
                            onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)) }
                        )
                        Box(
                            modifier = Modifier
                                .size(if (isExpanded) 44.dp else 38.dp)
                                .clip(CircleShape)
                                .background(TextPrimary)
                                .clickable { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = BgObsidian,
                                modifier = Modifier.size(if (isExpanded) 24.dp else 20.dp)
                            )
                        }
                        PopupControlButton(
                            icon = Icons.Default.Forward10,
                            contentDescription = "Forward 10s",
                            size = 34.dp,
                            onClick = {
                                val next = exoPlayer.currentPosition + 10_000L
                                exoPlayer.seekTo(if (durationMs > 0L) next.coerceAtMost(durationMs) else next)
                            }
                        )
                    }

                    // Bottom scrubber (+ independent volume bar ONLY in expanded mode to avoid compact crowding)
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(Color.Transparent, ScrimHeavy.copy(alpha = 0.85f))))
                            .padding(start = 8.dp, end = 22.dp, bottom = 5.dp, top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        val safeDur = durationMs.coerceAtLeast(1L)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = formatClockTime(positionMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary
                            )
                            MediaScrubberBar(
                                fraction = (positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f),
                                onSeekFraction = { f ->
                                    val target = (f * safeDur).toLong()
                                    positionMs = target
                                    exoPlayer.seekTo(target)
                                },
                                onScrubbingChanged = { isScrubbing = it },
                                activeColor = AccentPrimary,
                                touchHeight = 22.dp,
                                modifier = Modifier.weight(1f)
                            )
                            if (durationMs > 0L) {
                                Text(
                                    text = formatClockTime(durationMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }

                        if (isExpanded) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isMuted || playerVolume <= 0.01f) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "Volume",
                                    tint = AccentCyan,
                                    modifier = Modifier.size(14.dp)
                                )
                                MediaScrubberBar(
                                    fraction = if (isMuted) 0f else playerVolume,
                                    onSeekFraction = { f ->
                                        isMuted = f <= 0.01f
                                        playerVolume = f.coerceIn(0f, 1f)
                                    },
                                    activeColor = AccentCyan,
                                    touchHeight = 20.dp,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Bottom-right corner drag resize handle (fades cleanly with controls)
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(26.dp)
                            .pointerInput(video.id) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val deltaDp = with(density) { dragAmount.x.toDp().value }
                                    widthDpFloat = (widthDpFloat + deltaDp).coerceIn(minW.value, maxW.value)
                                }
                            },
                        contentAlignment = Alignment.BottomEnd
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(5.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(TextPrimary.copy(alpha = 0.6f))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PopupControlButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    size: Dp = 30.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(ScrimMedium)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = TextPrimary,
            modifier = Modifier.size(size * 0.56f)
        )
    }
}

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
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    var isExpanded by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var isPlaying by remember(video.id) { mutableStateOf(true) }
    var isBuffering by remember(video.id) { mutableStateOf(true) }
    var isMuted by remember(video.id) { mutableStateOf(false) }
    var errorText by remember(video.id) { mutableStateOf<String?>(null) }
    var positionMs by remember(video.id) { mutableLongStateOf(video.startPositionMs) }
    var durationMs by remember(video.id) { mutableLongStateOf(0L) }
    // Native video aspect ratio (width / height), updated dynamically from ExoPlayer onVideoSizeChanged
    var videoAspectRatio by remember(video.id) { mutableFloatStateOf(16f / 9f) }

    var useGeckoBridge by remember(video.id) { mutableStateOf(false) }
    var triedHlsFallback by remember(video.id, useGeckoBridge) { mutableStateOf(false) }

    val exoPlayer = remember(video.id, useGeckoBridge) {
        val dataSourceFactory: DataSource.Factory = if (useGeckoBridge) {
            val ref = video.headers.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value
                ?: video.pageUrl
            GeckoBridgeDataSourceFactory(geckoEngine = geckoEngine, referer = ref)
        } else {
            val okHttp = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()

            val requestHeaders = buildMap {
                putAll(video.headers)
                if (keys.none { it.equals("Referer", ignoreCase = true) } && video.pageUrl.isNotBlank()) {
                    put("Referer", video.pageUrl)
                }
                if (keys.none { it.equals("User-Agent", ignoreCase = true) }) {
                    put(
                        "User-Agent",
                        "Mozilla/5.0 (Android 14; Mobile; rv:135.0) Gecko/135.0 Firefox/135.0"
                    )
                }
            }

            OkHttpDataSource.Factory(okHttp)
                .setDefaultRequestProperties(requestHeaders)
        }

        val mediaSourceFactory = DefaultMediaSourceFactory(context)
            .setDataSourceFactory(dataSourceFactory)

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                volume = if (forcePausedAndMuted) 0f else 1f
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
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) {
                    onPopupStartedPlaying()
                }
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
                errorText = "Stream error (${error.errorCodeName})"
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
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

    // Safe Browsing Bluetooth lock & Background Video toggle enforcement
    LaunchedEffect(forcePausedAndMuted, pauseForBackground) {
        if (forcePausedAndMuted) {
            exoPlayer.pause()
            exoPlayer.volume = 0f
        } else {
            exoPlayer.volume = if (isMuted) 0f else 1f
            if (pauseForBackground) {
                exoPlayer.pause()
            }
        }
    }

    // Poll playback position smoothly for progress bar
    LaunchedEffect(exoPlayer, isPlaying) {
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            val dur = exoPlayer.duration
            if (dur > 0L) durationMs = dur
            delay(500L)
        }
    }

    // Auto-hide controls after 3.5s while playing
    LaunchedEffect(showControls, isPlaying) {
        if (showControls && isPlaying && errorText == null) {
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

        var playerWidthDp by remember { mutableFloatStateOf(232f.coerceIn(minWidthDp, maxWidthDp)) }
        val clampedWidthDp = playerWidthDp.coerceIn(minWidthDp, maxWidthDp)
        val playerHeightDp = clampedWidthDp / videoAspectRatio
        val playerWPx = with(density) { clampedWidthDp.dp.toPx() }
        val playerHPx = with(density) { playerHeightDp.dp.toPx() }
        val marginPx = with(density) { 8.dp.toPx() }

        var offsetX by remember { mutableFloatStateOf((containerW - playerWPx - marginPx).coerceAtLeast(marginPx)) }
        var offsetY by remember { mutableFloatStateOf((containerH - playerHPx - with(density) { 84.dp.toPx() }).coerceAtLeast(marginPx)) }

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
                .shadow(14.dp, RoundedCornerShape(14.dp))
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black)
                .border(1.dp, AccentCyan.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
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
                    color = AccentOrange,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier
                        .size(28.dp)
                        .align(Alignment.Center)
                )
            }

            if (errorText != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.78f))
                        .padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = errorText!!,
                        color = AccentRed,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2
                    )
                }
            }

            if (showControls || errorText != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.42f))
                        .padding(horizontal = 6.dp, vertical = 5.dp)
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
                            fontWeight = FontWeight.SemiBold,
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
                            onClick = onClose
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
                                    .background(AccentOrange.copy(alpha = 0.9f))
                                    .clickable {
                                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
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

                    // Bottom bar: Mute toggle + progress bar (leaves corner clear for drag-resize grip)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .padding(start = 2.dp, end = 26.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PopupControlIcon(
                            icon = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isMuted) "Unmute" else "Mute",
                            size = 24.dp,
                            iconSize = 15.dp,
                            onClick = {
                                isMuted = !isMuted
                                exoPlayer.volume = if (isMuted || forcePausedAndMuted) 0f else 1f
                            }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        val fraction = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = AccentOrange,
                            trackColor = SurfaceSlate.copy(alpha = 0.7f)
                        )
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
                        .size(16.dp)
                        .padding(end = 4.dp, bottom = 4.dp)
                ) {
                    val stroke = 2.dp.toPx()
                    val gripColor = AccentCyan.copy(alpha = if (showControls) 0.95f else 0.55f)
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

@OptIn(UnstableApi::class)
private class GeckoBridgeDataSourceFactory(
    private val geckoEngine: GeckoEngineManager,
    private val referer: String
) : DataSource.Factory {
    override fun createDataSource(): DataSource = GeckoBridgeDataSource(geckoEngine, referer)
}

@OptIn(UnstableApi::class)
private class GeckoBridgeDataSource(
    private val geckoEngine: GeckoEngineManager,
    private val referer: String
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
            geckoEngine.fetchBytesViaBrowser(url, referer, rangeHeader)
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

package com.brow.browser.ui.studio

import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.brow.browser.R
import com.brow.browser.data.DownloadTask
import com.brow.browser.download.ExportAspectRatio
import com.brow.browser.ui.components.BrowBadge
import com.brow.browser.ui.components.formatClockTime
import com.brow.browser.ui.media.MediaScrubberBar
import com.brow.browser.ui.theme.AccentOrange
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.AccentRed
import com.brow.browser.ui.theme.BgObsidian
import com.brow.browser.ui.theme.BrowRadius
import com.brow.browser.ui.theme.PillShape
import com.brow.browser.ui.theme.ScrimHeavy
import com.brow.browser.ui.theme.ScrimMedium
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary
import kotlinx.coroutines.delay

/**
 * Polished Studio preview player stage:
 * - Accurate aspect-ratio crop frame + smooth quarter-turn rotation preview
 * - Tap video to toggle chrome in fullscreen (auto-hides after 3s while playing)
 * - Jitter-free MediaScrubberBar with onScrubbingChanged guard
 * - Clear mute indicator distinguishing player mute vs clip's export-mute setting
 * - Hours-aware playback clock
 */
@OptIn(UnstableApi::class)
@Composable
fun StudioPlayerStage(
    exoPlayer: ExoPlayer,
    currentTask: DownloadTask?,
    currentIndex: Int,
    totalClips: Int,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    isPlayerMuted: Boolean,
    previewAspect: ExportAspectRatio?,
    isFullscreen: Boolean,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekToMs: (Long) -> Unit,
    onScrubbingChanged: (Boolean) -> Unit,
    onToggleMute: () -> Unit,
    onToggleClipExportMute: (() -> Unit)?,
    onClearPreviewAspect: () -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    var chromeVisible by remember(isFullscreen) { mutableStateOf(true) }
    var isScrubbingLocal by remember { mutableStateOf(false) }

    // Auto-hide chrome in fullscreen after 3.2s while actively playing
    LaunchedEffect(isFullscreen, isPlaying, chromeVisible, isScrubbingLocal) {
        if (isFullscreen && isPlaying && chromeVisible && !isScrubbingLocal) {
            delay(3200L)
            chromeVisible = false
        }
    }

    val effectiveRotation = currentTask?.normalizedRotationDegrees ?: 0
    val isQuarterTurn = effectiveRotation == 90 || effectiveRotation == 270
    val clipMuted = currentTask?.muteInExport == true
    val effectivelyMuted = isPlayerMuted || clipMuted
    val safeDuration = durationMs.coerceAtLeast(1L)
    val fraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (isFullscreen) {
                    chromeVisible = !chromeVisible
                } else {
                    onTogglePlayPause()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Video surface (optionally framed inside selected export aspect ratio)
        val stageFrameModifier = if (previewAspect != null) {
            Modifier
                .aspectRatio(previewAspect.ratioW.toFloat() / previewAspect.ratioH.toFloat())
                .clip(RoundedCornerShape(4.dp))
                .border(1.dp, AccentPrimary.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
        } else {
            Modifier.fillMaxSize()
        }

        BoxWithConstraints(
            modifier = stageFrameModifier.clipToBounds(),
            contentAlignment = Alignment.Center
        ) {
            val playerModifier = if (isQuarterTurn) {
                Modifier
                    .requiredSize(width = maxHeight, height = maxWidth)
                    .graphicsLayer { rotationZ = effectiveRotation.toFloat() }
            } else {
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = effectiveRotation.toFloat() }
            }

            AndroidView(
                factory = { ctx ->
                    val pv = LayoutInflater.from(ctx).inflate(R.layout.studio_player_view, null) as PlayerView
                    pv.player = exoPlayer
                    pv.useController = false
                    pv.resizeMode = if (previewAspect != null) {
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    } else {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                    pv
                },
                update = { pv ->
                    if (pv.player !== exoPlayer) pv.player = exoPlayer
                    pv.resizeMode = if (previewAspect != null) {
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    } else {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                modifier = playerModifier
            )
        }

        // Empty placeholder when no clips exist
        if (currentTask == null) {
            Text(
                text = "Tap any clip below to preview",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            return@Box
        }

        // Top & Bottom Chrome overlays (fade cleanly in fullscreen)
        AnimatedVisibility(
            visible = !isFullscreen || chromeVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top gradient + status badges
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(ScrimHeavy.copy(alpha = 0.72f), Color.Transparent)
                            )
                        )
                        .then(if (isFullscreen) Modifier.statusBarsPadding() else Modifier)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (totalClips > 0) {
                        BrowBadge(
                            text = "${(currentIndex + 1).coerceAtLeast(1)}/$totalClips",
                            containerColor = ScrimHeavy,
                            contentColor = TextPrimary
                        )
                    }
                    Text(
                        text = currentTask.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (previewAspect != null) {
                        Box(
                            modifier = Modifier
                                .clip(PillShape)
                                .background(AccentPrimary)
                                .clickable(onClick = onClearPreviewAspect)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "${previewAspect.label} Crop ×",
                                style = MaterialTheme.typography.labelSmall,
                                color = BgObsidian
                            )
                        }
                    }
                    if (clipMuted) {
                        Box(
                            modifier = Modifier
                                .clip(PillShape)
                                .background(AccentRed.copy(alpha = 0.28f))
                                .border(1.dp, AccentRed.copy(alpha = 0.6f), PillShape)
                                .then(
                                    if (onToggleClipExportMute != null) {
                                        Modifier.clickable(onClick = onToggleClipExportMute)
                                    } else Modifier
                                )
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "Clip Muted",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary
                            )
                        }
                    }
                    if (currentTask.trimStartMs > 0L || currentTask.trimEndMs > 0L) {
                        BrowBadge(
                            text = "Trimmed",
                            containerColor = AccentOrange.copy(alpha = 0.25f),
                            contentColor = AccentOrange
                        )
                    }
                }

                // Bottom transport bar + scrubber
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, ScrimHeavy.copy(alpha = 0.88f))
                            )
                        )
                        .then(if (isFullscreen) Modifier.navigationBarsPadding() else Modifier)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = formatClockTime(positionMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary
                        )
                        MediaScrubberBar(
                            fraction = fraction,
                            onSeekFraction = { f -> onSeekToMs((f * safeDuration).toLong()) },
                            onScrubbingChanged = { scrubbing ->
                                isScrubbingLocal = scrubbing
                                onScrubbingChanged(scrubbing)
                            },
                            activeColor = TextPrimary,
                            modifier = Modifier.weight(1f),
                            touchHeight = 26.dp
                        )
                        Text(
                            text = formatClockTime(durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Mute button: unmutes clip export-mute if clip is muted and player isn't, so tapping NEVER feels dead
                        StageIconButton(
                            icon = if (effectivelyMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (effectivelyMuted) "Unmute" else "Mute",
                            tint = if (effectivelyMuted) AccentRed else TextPrimary,
                            onClick = {
                                if (clipMuted && !isPlayerMuted && onToggleClipExportMute != null) {
                                    onToggleClipExportMute()
                                } else {
                                    onToggleMute()
                                }
                            }
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StageIconButton(
                                icon = Icons.Default.SkipPrevious,
                                contentDescription = "Previous clip",
                                enabled = totalClips > 1,
                                onClick = onPrevious
                            )
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(TextPrimary)
                                    .clickable(onClick = onTogglePlayPause),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = BgObsidian,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            StageIconButton(
                                icon = Icons.Default.SkipNext,
                                contentDescription = "Next clip",
                                enabled = totalClips > 1,
                                onClick = onNext
                            )
                        }

                        StageIconButton(
                            icon = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                            contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen",
                            onClick = onToggleFullscreen
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StageIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = TextPrimary,
    enabled: Boolean = true
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(ScrimMedium.copy(alpha = 0.45f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else TextSecondary.copy(alpha = 0.4f),
            modifier = Modifier.size(19.dp)
        )
    }
}

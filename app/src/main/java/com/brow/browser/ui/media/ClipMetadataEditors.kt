package com.brow.browser.ui.media

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.brow.browser.data.DownloadTask
import com.brow.browser.ui.components.BrowAlertDialog
import com.brow.browser.ui.components.BrowBadge
import com.brow.browser.ui.components.BrowPillChip
import com.brow.browser.ui.components.BrowPrimaryButton
import com.brow.browser.ui.components.MediaThumbnail
import com.brow.browser.ui.components.formatClockTime
import com.brow.browser.ui.theme.AccentOrange
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.AccentRed
import com.brow.browser.ui.theme.BgObsidian
import com.brow.browser.ui.theme.BrowRadius
import com.brow.browser.ui.theme.PillShape
import com.brow.browser.ui.theme.ScrimHeavy
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.SurfaceHover
import com.brow.browser.ui.theme.SurfaceSlate
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary
import com.brow.browser.ui.theme.TextTertiary
import kotlin.math.roundToLong

/**
 * Clean, calm per-clip export controls (Audio / Trim / Rotate).
 * Fixes inverted alarming color semantics: neutral when untouched, distinct semantic accents
 * only when modified (Red = Muted, Orange = Trimmed, Primary = Rotated).
 */
@Composable
fun ExportSoundAndTrimControls(
    muteInExport: Boolean,
    onMuteChange: (Boolean) -> Unit,
    trimStartMs: Long,
    trimEndMs: Long,
    onTrimChange: (startMs: Long, endMs: Long) -> Unit,
    durationMs: Long,
    rotationDegrees: Int = 0,
    onRotationChange: ((Int) -> Unit)? = null,
    onTrimPreview: ((active: Boolean, trimStartMs: Long, trimEndMs: Long) -> Unit)? = null,
    initiallyExpanded: Boolean = trimStartMs > 0L || trimEndMs > 0L
) {
    val isTrimActive = trimStartMs > 0L || trimEndMs > 0L
    val normalizedRotation = DownloadTask.normalizeRotationDegrees(rotationDegrees)
    var showTrimEditor by remember { mutableStateOf(initiallyExpanded || isTrimActive) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ClipControlTile(
                icon = if (muteInExport) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                label = if (muteInExport) "Muted" else "Sound",
                isActive = muteInExport,
                activeAccent = AccentRed,
                onClick = { onMuteChange(!muteInExport) },
                modifier = Modifier.weight(1f)
            )
            ClipControlTile(
                icon = Icons.Default.ContentCut,
                label = if (isTrimActive) "Trimmed" else "Trim",
                isActive = isTrimActive || showTrimEditor,
                activeAccent = AccentOrange,
                onClick = {
                    val next = !showTrimEditor
                    showTrimEditor = next
                    if (!next) {
                        onTrimPreview?.invoke(false, 0L, 0L)
                    }
                },
                modifier = Modifier.weight(1f)
            )
            if (onRotationChange != null) {
                ClipControlTile(
                    icon = Icons.AutoMirrored.Filled.RotateRight,
                    label = if (normalizedRotation == 0) "Rotate" else "${normalizedRotation}°",
                    isActive = normalizedRotation != 0,
                    activeAccent = AccentPrimary,
                    onClick = { onRotationChange(DownloadTask.nextClockwiseRotation(normalizedRotation)) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        AnimatedVisibility(
            visible = showTrimEditor,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            TouchTrimTimelineEditor(
                trimStartMs = trimStartMs,
                trimEndMs = trimEndMs,
                durationMs = durationMs,
                onTrimChange = onTrimChange,
                onTrimPreview = onTrimPreview
            )
        }
    }
}

@Composable
private fun ClipControlTile(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    activeAccent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(
        targetValue = if (isActive) activeAccent.copy(alpha = 0.14f) else SurfaceElevated,
        label = "clip_tile_bg"
    )
    val border by animateColorAsState(
        targetValue = if (isActive) activeAccent.copy(alpha = 0.6f) else SurfaceBorder,
        label = "clip_tile_border"
    )
    val fg by animateColorAsState(
        targetValue = if (isActive) activeAccent else TextSecondary,
        label = "clip_tile_fg"
    )

    Row(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(BrowRadius.md))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(BrowRadius.md))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (isActive) TextPrimary else TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Tactile trim timeline editor with RangeSlider (when duration is known) or dual Sliders
 * (when duration is unknown) plus ±0.5s fine-nudge pills.
 */
@Composable
fun TouchTrimTimelineEditor(
    trimStartMs: Long,
    trimEndMs: Long,
    durationMs: Long,
    onTrimChange: (startMs: Long, endMs: Long) -> Unit,
    onTrimPreview: ((active: Boolean, trimStartMs: Long, trimEndMs: Long) -> Unit)? = null
) {
    val safeDurationMs = durationMs.coerceAtLeast(0L)
    val hasKnownDuration = safeDurationMs >= 1000L

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(BrowRadius.md),
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, SurfaceBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (hasKnownDuration) {
                val durF = safeDurationMs.toFloat()
                val startPosMs = trimStartMs.coerceIn(0L, (safeDurationMs - 500L).coerceAtLeast(0L))
                val endPosMs = (safeDurationMs - trimEndMs).coerceIn(startPosMs + 500L, safeDurationMs)
                val keptMs = (endPosMs - startPosMs).coerceAtLeast(500L)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${formatClockTime(startPosMs)} → ${formatClockTime(endPosMs)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BrowBadge(
                            text = "Keep ${formatClockTime(keptMs)}",
                            containerColor = AccentOrange.copy(alpha = 0.16f),
                            contentColor = AccentOrange
                        )
                        if (trimStartMs > 0L || trimEndMs > 0L) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(SurfaceHover)
                                    .clickable {
                                        onTrimChange(0L, 0L)
                                        onTrimPreview?.invoke(false, 0L, 0L)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.RestartAlt,
                                    contentDescription = "Reset trim",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }

                RangeSlider(
                    value = startPosMs.toFloat()..endPosMs.toFloat(),
                    onValueChange = { range ->
                        val newStart = range.start.roundToLong().coerceIn(0L, safeDurationMs - 500L)
                        val newEndPos = range.endInclusive.roundToLong().coerceIn(newStart + 500L, safeDurationMs)
                        val newEndTrim = (safeDurationMs - newEndPos).coerceAtLeast(0L)
                        onTrimChange(newStart, newEndTrim)
                        onTrimPreview?.invoke(true, newStart, newEndTrim)
                    },
                    valueRange = 0f..durF,
                    colors = SliderDefaults.colors(
                        thumbColor = AccentOrange,
                        activeTrackColor = AccentOrange,
                        inactiveTrackColor = SurfaceBorder
                    )
                )

                // Fine ±0.5s nudge pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TrimNudgePill("-0.5s", enabled = startPosMs > 0L) {
                            val next = (startPosMs - 500L).coerceAtLeast(0L)
                            onTrimChange(next, trimEndMs)
                            onTrimPreview?.invoke(true, next, trimEndMs)
                        }
                        TrimNudgePill("+0.5s", enabled = startPosMs + 500L < endPosMs - 500L) {
                            val next = (startPosMs + 500L).coerceAtMost(endPosMs - 500L)
                            onTrimChange(next, trimEndMs)
                            onTrimPreview?.invoke(true, next, trimEndMs)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TrimNudgePill("-0.5s", enabled = endPosMs - 500L > startPosMs + 500L) {
                            val nextEndTrim = (trimEndMs + 500L).coerceAtMost(safeDurationMs - startPosMs - 500L)
                            onTrimChange(startPosMs, nextEndTrim)
                            onTrimPreview?.invoke(true, startPosMs, nextEndTrim)
                        }
                        TrimNudgePill("+0.5s", enabled = trimEndMs > 0L) {
                            val nextEndTrim = (trimEndMs - 500L).coerceAtLeast(0L)
                            onTrimChange(startPosMs, nextEndTrim)
                            onTrimPreview?.invoke(true, startPosMs, nextEndTrim)
                        }
                    }
                }
            } else {
                // Unknown duration fallback: cut from start & cut from end (up to 60s each)
                val maxCutSec = 60f
                val startSec = (trimStartMs / 1000f).coerceIn(0f, maxCutSec)
                val endSec = (trimEndMs / 1000f).coerceIn(0f, maxCutSec)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Cut start: ${DownloadTask.formatTrimSeconds(trimStartMs)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary
                    )
                    if (trimStartMs > 0L || trimEndMs > 0L) {
                        Text(
                            text = "Reset",
                            style = MaterialTheme.typography.labelMedium,
                            color = AccentOrange,
                            modifier = Modifier.clickable { onTrimChange(0L, 0L) }
                        )
                    }
                }
                Slider(
                    value = startSec,
                    onValueChange = { s ->
                        val ms = (s * 2f).roundToLong() * 500L
                        onTrimChange(ms, trimEndMs)
                    },
                    valueRange = 0f..maxCutSec,
                    colors = SliderDefaults.colors(
                        thumbColor = AccentOrange,
                        activeTrackColor = AccentOrange,
                        inactiveTrackColor = SurfaceBorder
                    )
                )

                Text(
                    text = "Cut end: ${DownloadTask.formatTrimSeconds(trimEndMs)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary
                )
                Slider(
                    value = endSec,
                    onValueChange = { s ->
                        val ms = (s * 2f).roundToLong() * 500L
                        onTrimChange(trimStartMs, ms)
                    },
                    valueRange = 0f..maxCutSec,
                    colors = SliderDefaults.colors(
                        thumbColor = AccentOrange,
                        activeTrackColor = AccentOrange,
                        inactiveTrackColor = SurfaceBorder
                    )
                )
            }
        }
    }
}

@Composable
private fun TrimNudgePill(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(PillShape)
            .background(if (enabled) SurfaceHover else SurfaceSlate)
            .border(1.dp, SurfaceBorder, PillShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) TextPrimary else TextTertiary
        )
    }
}

/**
 * Unified Single-Clip Export Metadata Editor Dialog (live rotation preview + Audio + Trim).
 */
@Composable
fun ClipExportMetadataDialog(
    task: DownloadTask,
    onSave: (muteInExport: Boolean, trimStartMs: Long, trimEndMs: Long, rotationDegrees: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var mute by remember(task.id) { mutableStateOf(task.muteInExport) }
    var trimStart by remember(task.id) { mutableLongStateOf(task.trimStartMs) }
    var trimEnd by remember(task.id) { mutableLongStateOf(task.trimEndMs) }
    var rotation by remember(task.id) { mutableIntStateOf(task.normalizedRotationDegrees) }

    BrowAlertDialog(
        onDismissRequest = onDismiss,
        title = "Edit Clip",
        confirmButton = {
            BrowPrimaryButton(
                text = "Save",
                onClick = {
                    onSave(mute, trimStart, trimEnd, rotation)
                    onDismiss()
                }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    ) {
        Text(
            text = task.title,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(10.dp))

        // Live rotation preview
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        ) {
            MediaThumbnail(
                savedUri = task.savedUri,
                fallbackPosterUrl = task.thumbnailUrl,
                rotationDegrees = rotation,
                cornerRadius = BrowRadius.md,
                decodeWidthPx = 480,
                decodeHeightPx = 300,
                modifier = Modifier.matchParentSize()
            ) {
                if (rotation != 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .clip(PillShape)
                            .background(ScrimHeavy)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "↻ ${rotation}°",
                            style = MaterialTheme.typography.labelSmall,
                            color = AccentPrimary
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        ExportSoundAndTrimControls(
            muteInExport = mute,
            onMuteChange = { mute = it },
            trimStartMs = trimStart,
            trimEndMs = trimEnd,
            onTrimChange = { s, e ->
                trimStart = s
                trimEnd = e
            },
            durationMs = task.durationMs,
            rotationDegrees = rotation,
            onRotationChange = { rotation = it },
            initiallyExpanded = true
        )
    }
}

/**
 * Partial-patch Batch Export Metadata Editor for multi-selected clips.
 * Any field left as "Keep" is untouched across the selected clips.
 */
@Composable
fun BatchClipExportMetadataDialog(
    selectedCount: Int,
    onApply: (
        muteInExport: Boolean?,
        trimStartMs: Long?,
        trimEndMs: Long?,
        rotationDegrees: Int?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    // null = keep unchanged
    var mutePatch by remember { mutableStateOf<Boolean?>(null) }
    var rotationPatch by remember { mutableStateOf<Int?>(null) }
    var trimStartPatch by remember { mutableStateOf<Long?>(null) }
    var trimEndPatch by remember { mutableStateOf<Long?>(null) }

    val hasAnyPatch = mutePatch != null || rotationPatch != null ||
        trimStartPatch != null || trimEndPatch != null

    BrowAlertDialog(
        onDismissRequest = onDismiss,
        title = "Batch Edit ($selectedCount clips)",
        confirmButton = {
            BrowPrimaryButton(
                text = "Apply",
                enabled = hasAnyPatch,
                onClick = {
                    onApply(mutePatch, trimStartPatch, trimEndPatch, rotationPatch)
                    onDismiss()
                }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    ) {
        Text(
            text = "Only changed fields will be updated across selected clips.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Spacer(Modifier.height(14.dp))

        // Sound section
        Text(
            text = "Audio",
            style = MaterialTheme.typography.labelLarge,
            color = TextPrimary
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BrowPillChip("Keep", mutePatch == null, { mutePatch = null }, Modifier.weight(1f))
            BrowPillChip("Sound", mutePatch == false, { mutePatch = false }, Modifier.weight(1f))
            BrowPillChip(
                label = "Mute",
                selected = mutePatch == true,
                onClick = { mutePatch = true },
                selectedContainerColor = AccentRed,
                selectedContentColor = Color.White,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(14.dp))

        // Rotation section
        Text(
            text = "Rotation",
            style = MaterialTheme.typography.labelLarge,
            color = TextPrimary
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            BrowPillChip("Keep", rotationPatch == null, { rotationPatch = null }, Modifier.weight(1.2f))
            listOf(0, 90, 180, 270).forEach { deg ->
                BrowPillChip(
                    label = "${deg}°",
                    selected = rotationPatch == deg,
                    onClick = { rotationPatch = deg },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Trim start & end steppers
        Text(
            text = "Trim",
            style = MaterialTheme.typography.labelLarge,
            color = TextPrimary
        )
        Spacer(Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BatchTrimStepper(
                label = "Cut Start",
                valueMs = trimStartPatch,
                onValueChange = { trimStartPatch = it }
            )
            BatchTrimStepper(
                label = "Cut End",
                valueMs = trimEndPatch,
                onValueChange = { trimEndPatch = it }
            )
        }
    }
}

@Composable
private fun BatchTrimStepper(
    label: String,
    valueMs: Long?,
    onValueChange: (Long?) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(BrowRadius.md))
            .background(SurfaceElevated)
            .border(
                width = 1.dp,
                color = if (valueMs != null) AccentOrange.copy(alpha = 0.55f) else SurfaceBorder,
                shape = RoundedCornerShape(BrowRadius.md)
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(label, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            Text(
                text = valueMs?.let { DownloadTask.formatTrimSeconds(it) } ?: "Keep unchanged",
                style = MaterialTheme.typography.bodySmall,
                color = if (valueMs != null) AccentOrange else TextTertiary
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (valueMs != null) {
                Box(
                    modifier = Modifier
                        .clip(PillShape)
                        .background(SurfaceHover)
                        .clickable { onValueChange(null) }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text("Keep", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(SurfaceHover)
                    .clickable {
                        val cur = valueMs ?: 0L
                        onValueChange((cur - 500L).coerceAtLeast(0L))
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease", tint = TextPrimary, modifier = Modifier.size(16.dp))
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(SurfaceHover)
                    .clickable {
                        val cur = valueMs ?: 0L
                        onValueChange(cur + 500L)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Add, contentDescription = "Increase", tint = TextPrimary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

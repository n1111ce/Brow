package com.brow.browser.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.brow.browser.data.DownloadTask
import com.brow.browser.ui.components.MediaThumbnail
import com.brow.browser.ui.components.formatPlaylistDuration
import com.brow.browser.ui.resolveTaskQualityLabel
import com.brow.browser.ui.theme.AccentGreen
import com.brow.browser.ui.theme.AccentOrange
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.AccentRed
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

/**
 * Clean, spacious Studio clip card:
 * - Two-tier layout gives full width to the clip title & duration (never crushed to 10 chars!)
 * - Calm, non-inverted 1-tap Mute / Trim / Rotate pills (neutral when untouched, colored only when edited)
 * - Comfortable reorder buttons + properly wired Archive action (fixing previously dead onArchive bug)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StudioClipCard(
    task: DownloadTask,
    orderNumber: Int,
    isActive: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onPlay: () -> Unit,
    onToggleSelect: () -> Unit,
    onLongPressSelect: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenTrimEditor: () -> Unit,
    onRotateClockwise: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onArchive: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isTrimmed = task.trimStartMs > 0L || task.trimEndMs > 0L
    val rotation = task.normalizedRotationDegrees
    val effDurMs = task.effectiveExportDurationMs()
    val quality = resolveTaskQualityLabel(task)
    val shape = RoundedCornerShape(BrowRadius.md)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(
                onClick = { if (selectionMode) onToggleSelect() else onPlay() },
                onLongClick = { if (!selectionMode) onLongPressSelect() }
            ),
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = when {
                isSelected -> SurfaceHover
                isActive -> SurfaceElevated
                else -> SurfaceElevated.copy(alpha = 0.72f)
            }
        ),
        border = BorderStroke(
            width = if (isActive || isSelected) 1.5.dp else 1.dp,
            color = when {
                isSelected -> AccentPrimary
                isActive -> AccentGreen.copy(alpha = 0.75f)
                else -> SurfaceBorder
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top row: Selection/Index + Thumbnail + Full-width Title & Metadata + Reorder arrows
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (selectionMode) {
                    Icon(
                        imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = if (isSelected) "Selected" else "Select",
                        tint = if (isSelected) AccentPrimary else TextTertiary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                MediaThumbnail(
                    savedUri = task.savedUri,
                    fallbackPosterUrl = task.thumbnailUrl,
                    rotationDegrees = rotation,
                    cornerRadius = BrowRadius.sm,
                    modifier = Modifier.size(width = 76.dp, height = 46.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(3.dp)
                            .clip(CircleShape)
                            .background(if (isActive) AccentGreen else ScrimHeavy)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "$orderNumber",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isActive) Color.Black else TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    val durationText = when {
                        task.durationMs <= 0L -> null
                        isTrimmed -> "${formatPlaylistDuration(task.durationMs)} → ${formatPlaylistDuration(effDurMs)}"
                        else -> formatPlaylistDuration(task.durationMs)
                    }
                    val meta = listOfNotNull(durationText, quality).joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isTrimmed) AccentOrange else TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!selectionMode && (canMoveUp || canMoveDown)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        ReorderIconButton(
                            icon = Icons.Default.KeyboardArrowUp,
                            contentDescription = "Move clip up",
                            enabled = canMoveUp,
                            onClick = onMoveUp
                        )
                        ReorderIconButton(
                            icon = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Move clip down",
                            enabled = canMoveDown,
                            onClick = onMoveDown
                        )
                    }
                }
            }

            // Bottom quick-edit action bar (1-tap Mute / Trim / Rotate + Archive)
            if (!selectionMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ClipQuickPill(
                        icon = if (task.muteInExport) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        label = if (task.muteInExport) "Muted" else "Sound",
                        active = task.muteInExport,
                        activeColor = AccentRed,
                        onClick = onToggleMute,
                        modifier = Modifier.weight(1f)
                    )
                    ClipQuickPill(
                        icon = Icons.Default.ContentCut,
                        label = if (isTrimmed) "Trimmed" else "Trim",
                        active = isTrimmed,
                        activeColor = AccentOrange,
                        onClick = onOpenTrimEditor,
                        modifier = Modifier.weight(1f)
                    )
                    ClipQuickPill(
                        icon = Icons.AutoMirrored.Filled.RotateRight,
                        label = if (rotation == 0) "Rotate" else "${rotation}°",
                        active = rotation != 0,
                        activeColor = AccentPrimary,
                        onClick = onRotateClockwise,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(SurfaceSlate)
                            .border(1.dp, SurfaceBorder, CircleShape)
                            .clickable(onClick = onArchive),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Archive,
                            contentDescription = "Archive clip",
                            tint = TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClipQuickPill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(32.dp)
            .clip(PillShape)
            .background(if (active) activeColor.copy(alpha = 0.14f) else SurfaceSlate)
            .border(
                width = 1.dp,
                color = if (active) activeColor.copy(alpha = 0.55f) else SurfaceBorder,
                shape = PillShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) activeColor else TextSecondary,
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (active) TextPrimary else TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ReorderIconButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(if (enabled) SurfaceSlate else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) TextPrimary else TextTertiary.copy(alpha = 0.35f),
            modifier = Modifier.size(18.dp)
        )
    }
}

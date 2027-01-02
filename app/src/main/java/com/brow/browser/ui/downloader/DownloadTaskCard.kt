package com.brow.browser.ui.downloader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.brow.browser.data.DownloadStatus
import com.brow.browser.data.DownloadTask
import com.brow.browser.ui.approxAspectRatioLabel
import com.brow.browser.ui.components.BrowBadge
import com.brow.browser.ui.components.MediaThumbnail
import com.brow.browser.ui.components.formatBytesCompact
import com.brow.browser.ui.components.formatClockTime
import com.brow.browser.ui.components.isActiveDownload
import com.brow.browser.ui.components.isIssue
import com.brow.browser.ui.components.isPlayableCompleted
import com.brow.browser.ui.resolveTaskQualityLabel
import com.brow.browser.ui.theme.AccentGold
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
 * Clean, scannable downloaded-video card.
 * Tapping the card plays the video directly (eliminating the redundant Play icon button),
 * badges wrap cleanly via FlowRow without technical HLS/MP4 clutter, and touch targets are generous.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun DownloadTaskCard(
    task: DownloadTask,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    onArchive: (() -> Unit)? = null,
    onEditExportMeta: (() -> Unit)? = null,
    similarityTag: String? = null,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: (() -> Unit)? = null,
    onLongPressSelect: (() -> Unit)? = null
) {
    val isActive = task.isActiveDownload
    val isPlayable = task.isPlayableCompleted
    val isIssue = task.status.isIssue()
    val qualityLabel = resolveTaskQualityLabel(task)
    val aspectLabel = approxAspectRatioLabel(task.effectiveVideoWidth, task.effectiveVideoHeight)
    val exportMeta = task.exportMetadataBadgeText()
    val shape = RoundedCornerShape(BrowRadius.md)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(
                onClick = {
                    when {
                        selectionMode -> onToggleSelect?.invoke()
                        isPlayable -> onOpen()
                        isIssue -> onRetry()
                    }
                },
                onLongClick = {
                    if (!selectionMode && onLongPressSelect != null) {
                        onLongPressSelect()
                    }
                }
            ),
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) SurfaceHover else SurfaceElevated
        ),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                isSelected -> AccentPrimary
                isIssue -> AccentRed.copy(alpha = 0.45f)
                else -> SurfaceBorder
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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

                // Cached, rotated thumbnail with clean duration pill
                MediaThumbnail(
                    savedUri = task.savedUri,
                    fallbackPosterUrl = task.thumbnailUrl,
                    rotationDegrees = task.normalizedRotationDegrees,
                    cornerRadius = BrowRadius.sm,
                    modifier = Modifier.size(width = 80.dp, height = 50.dp)
                ) {
                    if (task.durationMs > 0L) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(3.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(ScrimHeavy)
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = formatClockTime(task.effectiveExportDurationMs()),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary
                            )
                        }
                    }
                }

                // Title + clean wrapping metadata
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(3.dp))

                    val metaSummary = buildList {
                        if (!qualityLabel.isNullOrBlank()) add(qualityLabel)
                        if (!aspectLabel.isNullOrBlank()) add(aspectLabel)
                        if (task.fileSizeBytes > 0L) add(formatBytesCompact(task.fileSizeBytes))
                        if (!task.playlistName.isNullOrBlank()) add(task.playlistName)
                    }.joinToString(" · ")

                    if (metaSummary.isNotBlank() && !isActive && !isIssue) {
                        Text(
                            text = metaSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (isActive || isIssue) {
                        Text(
                            text = task.errorReason?.takeIf { isIssue } ?: task.statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isIssue) AccentRed else AccentPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // High-signal badges only (export edits, duplicate hint, issue status)
                    if (exportMeta != null || !similarityTag.isNullOrBlank() || task.status == DownloadStatus.CORRUPTED) {
                        Spacer(Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (exportMeta != null) {
                                BrowBadge(
                                    text = exportMeta,
                                    containerColor = AccentOrange.copy(alpha = 0.14f),
                                    contentColor = AccentOrange
                                )
                            }
                            if (!similarityTag.isNullOrBlank()) {
                                BrowBadge(
                                    text = similarityTag,
                                    containerColor = AccentGold.copy(alpha = 0.15f),
                                    contentColor = AccentGold
                                )
                            }
                            if (task.status == DownloadStatus.CORRUPTED) {
                                BrowBadge(
                                    text = "Incomplete",
                                    containerColor = AccentRed.copy(alpha = 0.15f),
                                    contentColor = AccentRed
                                )
                            }
                        }
                    }
                }

                // Decluttered right-side action buttons with comfortable 36dp targets
                if (!selectionMode) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        when {
                            isActive -> {
                                TaskIconChip(
                                    icon = Icons.Default.Stop,
                                    contentDescription = "Cancel download",
                                    tint = AccentRed,
                                    onClick = onCancel
                                )
                            }
                            isIssue -> {
                                TaskIconChip(
                                    icon = Icons.Default.Refresh,
                                    contentDescription = "Retry download",
                                    tint = AccentPrimary,
                                    onClick = onRetry
                                )
                                TaskIconChip(
                                    icon = Icons.Default.Close,
                                    contentDescription = "Remove",
                                    tint = TextSecondary,
                                    onClick = onRemove
                                )
                            }
                            isPlayable -> {
                                if (onEditExportMeta != null) {
                                    TaskIconChip(
                                        icon = Icons.Default.ContentCut,
                                        contentDescription = "Edit clip",
                                        tint = if (task.hasExportEdits) AccentOrange else TextSecondary,
                                        onClick = onEditExportMeta
                                    )
                                }
                                if (onArchive != null) {
                                    TaskIconChip(
                                        icon = Icons.Default.Archive,
                                        contentDescription = "Archive or delete",
                                        tint = TextSecondary,
                                        onClick = onArchive
                                    )
                                } else {
                                    TaskIconChip(
                                        icon = Icons.Default.Close,
                                        contentDescription = "Remove",
                                        tint = TextSecondary,
                                        onClick = onRemove
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isActive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { task.progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .weight(1f)
                            .height(3.5.dp)
                            .clip(PillShape),
                        color = if (task.status == DownloadStatus.MUXING) AccentGreen else AccentPrimary,
                        trackColor = SurfaceBorder
                    )
                    Text(
                        text = "${(task.progress.coerceIn(0f, 1f) * 100f).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun TaskIconChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(SurfaceSlate)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(17.dp)
        )
    }
}

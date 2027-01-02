package com.brow.browser.ui.downloader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.brow.browser.data.DownloadTask
import com.brow.browser.data.PlaylistExportState
import com.brow.browser.ui.PlaylistSortMode
import com.brow.browser.ui.components.BrowEmptyCard
import com.brow.browser.ui.components.BrowPrimaryButton
import com.brow.browser.ui.components.formatBytesCompact
import com.brow.browser.ui.components.formatPlaylistDuration
import com.brow.browser.ui.components.isPlayableCompleted
import com.brow.browser.ui.computePlaylistStats
import com.brow.browser.ui.media.ExportProgressBanner
import com.brow.browser.ui.media.SelectionActionBar
import com.brow.browser.ui.media.SortModeBar
import com.brow.browser.ui.sortPlaylistTasks
import com.brow.browser.ui.theme.BrowRadius
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary
import com.brow.browser.ui.theme.TextTertiary

@Composable
fun PlaylistDetailView(
    playlistName: String,
    tasks: List<DownloadTask>,
    exportState: PlaylistExportState?,
    sortMode: PlaylistSortMode,
    sortAscending: Boolean,
    randomSeed: Int,
    selectionMode: Boolean,
    selectedTaskIds: Set<String>,
    onBack: () -> Unit,
    onSelectSortMode: (PlaylistSortMode) -> Unit,
    onToggleSelectionMode: () -> Unit,
    onToggleSelectTask: (String) -> Unit,
    onLongPressSelectTask: (String) -> Unit,
    onToggleSelectAll: () -> Unit,
    onExitSelection: () -> Unit,
    onOpenBatchEdit: () -> Unit,
    onOpenMove: () -> Unit,
    onOpenExport: () -> Unit,
    onCancelExport: () -> Unit,
    onDismissExport: () -> Unit,
    onArchivePlaylist: () -> Unit,
    onArchiveTask: (DownloadTask) -> Unit,
    onEditTaskMeta: (DownloadTask) -> Unit,
    onRetryTask: (DownloadTask) -> Unit,
    onCancelTask: (String) -> Unit,
    onRemoveTask: (String) -> Unit,
    onOpenVideo: (DownloadTask) -> Unit,
    modifier: Modifier = Modifier
) {
    val sortedResult = remember(tasks, sortMode, sortAscending, randomSeed) {
        sortPlaylistTasks(tasks, sortMode, sortAscending, randomSeed)
    }
    val sortedTasks = sortedResult.items
    val playableTasks = remember(sortedTasks) { sortedTasks.filter { it.isPlayableCompleted } }
    val stats = remember(playableTasks) { computePlaylistStats(playableTasks) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Clean navigation & primary Combine CTA bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(SurfaceElevated)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to collections",
                    tint = TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlistName,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append("${playableTasks.size} clip${if (playableTasks.size == 1) "" else "s"}")
                        if (stats.totalDurationMs > 0L) {
                            append(" · ${formatPlaylistDuration(stats.totalDurationMs)}")
                        }
                        if (stats.totalSizeBytes > 0L) {
                            append(" · ${formatBytesCompact(stats.totalSizeBytes)}")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (playableTasks.isNotEmpty() && !selectionMode) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(SurfaceElevated)
                        .clickable(onClick = onToggleSelectionMode),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckBox,
                        contentDescription = "Select clips",
                        tint = TextSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(SurfaceElevated)
                    .clickable(onClick = onArchivePlaylist),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Archive,
                    contentDescription = "Archive collection",
                    tint = TextSecondary,
                    modifier = Modifier.size(17.dp)
                )
            }

            if (playableTasks.isNotEmpty()) {
                BrowPrimaryButton(
                    text = "Combine",
                    icon = Icons.Default.MovieCreation,
                    onClick = onOpenExport,
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp)
                )
            }
        }

        // Export banner (unified)
        if (exportState != null && exportState.playlistName.equals(playlistName, ignoreCase = true)) {
            ExportProgressBanner(
                state = exportState,
                onCancel = onCancelExport,
                onDismiss = onDismissExport
            )
        }

        // Selection bar (supports Export Selected as well as Edit & Move)
        if (selectionMode) {
            SelectionActionBar(
                selectedCount = selectedTaskIds.size,
                totalCount = playableTasks.size,
                onToggleSelectAll = onToggleSelectAll,
                onBatchEdit = onOpenBatchEdit,
                onMove = onOpenMove,
                onExportSelected = if (selectedTaskIds.isNotEmpty()) onOpenExport else null,
                onDone = onExitSelection
            )
        }

        // Compact overview pill (only when stats are meaningful)
        if (stats.resolutions.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(BrowRadius.md),
                colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                border = BorderStroke(1.dp, SurfaceBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val topRes = stats.resolutions.take(3).joinToString(" · ") {
                        "${it.label} (${it.count})"
                    }
                    Text(
                        text = topRes,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (stats.minSizeBytes > 0L && stats.maxSizeBytes > stats.minSizeBytes) {
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = "${formatBytesCompact(stats.minSizeBytes)}–${formatBytesCompact(stats.maxSizeBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextTertiary
                        )
                    }
                }
            }
        }

        // Unified sort bar
        if (tasks.size > 1) {
            SortModeBar(
                activeMode = sortMode,
                ascending = sortAscending,
                onSelectMode = onSelectSortMode
            )
        }

        // Clip list
        if (sortedTasks.isEmpty()) {
            BrowEmptyCard(
                icon = Icons.Default.VideoLibrary,
                title = "No clips in \"$playlistName\"",
                subtitle = "Save videos from any page directly into this collection, or move clips from Library."
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(sortedTasks, key = { it.id }) { task ->
                    val canSelect = task.isPlayableCompleted
                    DownloadTaskCard(
                        task = task,
                        onRetry = { onRetryTask(task) },
                        onCancel = { onCancelTask(task.id) },
                        onRemove = { onRemoveTask(task.id) },
                        onOpen = { onOpenVideo(task) },
                        onArchive = { onArchiveTask(task) },
                        onEditExportMeta = { onEditTaskMeta(task) },
                        similarityTag = sortedResult.similarityTags[task.id],
                        selectionMode = selectionMode && canSelect,
                        isSelected = task.id in selectedTaskIds,
                        onToggleSelect = { if (canSelect) onToggleSelectTask(task.id) },
                        onLongPressSelect = { if (canSelect) onLongPressSelectTask(task.id) }
                    )
                }
            }
        }
    }
}

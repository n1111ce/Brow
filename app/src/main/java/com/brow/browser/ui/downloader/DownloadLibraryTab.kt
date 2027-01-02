package com.brow.browser.ui.downloader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.brow.browser.data.DownloadStatus
import com.brow.browser.data.DownloadTask
import com.brow.browser.ui.components.BrowEmptyCard
import com.brow.browser.ui.components.BrowPillChip
import com.brow.browser.ui.components.isActiveDownload
import com.brow.browser.ui.components.isIssue
import com.brow.browser.ui.media.SelectionActionBar
import com.brow.browser.ui.theme.AccentRed
import com.brow.browser.ui.theme.TextSecondary

enum class DownloadFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    COMPLETED("Saved"),
    ISSUES("Issues")
}

@Composable
fun DownloadLibraryTab(
    downloads: List<DownloadTask>,
    activeFilter: DownloadFilter,
    onSelectFilter: (DownloadFilter) -> Unit,
    onRetryTask: (DownloadTask) -> Unit,
    onCancelTask: (String) -> Unit,
    onRemoveTask: (String) -> Unit,
    onOpenVideo: (DownloadTask) -> Unit,
    onArchiveVideo: (DownloadTask) -> Unit,
    onEditExportMeta: (DownloadTask) -> Unit,
    onBatchMoveRequested: (Set<String>) -> Unit,
    onBatchEditRequested: (Set<String>) -> Unit,
    onClearFailed: () -> Unit,
    onClearCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }

    val activeCount = remember(downloads) { downloads.count { it.isActiveDownload } }
    val completedCount = remember(downloads) { downloads.count { it.status == DownloadStatus.COMPLETED } }
    val issueCount = remember(downloads) { downloads.count { it.status.isIssue() } }

    val filtered = remember(downloads, activeFilter) {
        when (activeFilter) {
            DownloadFilter.ALL -> downloads
            DownloadFilter.ACTIVE -> downloads.filter { it.isActiveDownload }
            DownloadFilter.COMPLETED -> downloads.filter { it.status == DownloadStatus.COMPLETED }
            DownloadFilter.ISSUES -> downloads.filter { it.status.isIssue() }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Filter pills + quick Select / Clear actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(DownloadFilter.entries, key = { it.name }) { filter ->
                    val count = when (filter) {
                        DownloadFilter.ALL -> downloads.size
                        DownloadFilter.ACTIVE -> activeCount
                        DownloadFilter.COMPLETED -> completedCount
                        DownloadFilter.ISSUES -> issueCount
                    }
                    BrowPillChip(
                        label = if (count > 0) "${filter.label} ($count)" else filter.label,
                        selected = activeFilter == filter,
                        onClick = { onSelectFilter(filter) }
                    )
                }
            }

            if (activeFilter == DownloadFilter.ISSUES && issueCount > 0) {
                TextButton(
                    onClick = onClearFailed,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("Clear", color = AccentRed, style = MaterialTheme.typography.labelMedium)
                }
            } else if (activeFilter == DownloadFilter.COMPLETED && completedCount > 0 && !selectionMode) {
                TextButton(
                    onClick = onClearCompleted,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("Clear list", color = TextSecondary, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Multi-select bar in Library so uncategorized downloads can be organized into collections in 2 taps!
        if (selectionMode) {
            val selectableIds = remember(filtered) {
                filtered.filter { it.status == DownloadStatus.COMPLETED }.map { it.id }.toSet()
            }
            SelectionActionBar(
                selectedCount = selectedIds.size,
                totalCount = selectableIds.size,
                onToggleSelectAll = {
                    selectedIds = if (selectedIds.size == selectableIds.size && selectableIds.isNotEmpty()) {
                        emptySet()
                    } else {
                        selectableIds
                    }
                },
                onBatchEdit = { if (selectedIds.isNotEmpty()) onBatchEditRequested(selectedIds) },
                onMove = { if (selectedIds.isNotEmpty()) onBatchMoveRequested(selectedIds) },
                onDone = {
                    selectionMode = false
                    selectedIds = emptySet()
                }
            )
        }

        if (filtered.isEmpty()) {
            BrowEmptyCard(
                icon = Icons.Default.DownloadDone,
                title = when (activeFilter) {
                    DownloadFilter.ALL -> "Your library is empty"
                    DownloadFilter.ACTIVE -> "No active downloads"
                    DownloadFilter.COMPLETED -> "No saved videos yet"
                    DownloadFilter.ISSUES -> "No download issues"
                },
                subtitle = "Long-press any saved video to select multiple clips and organize them into collections."
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(filtered, key = { it.id }) { task ->
                    val canSelect = task.status == DownloadStatus.COMPLETED
                    DownloadTaskCard(
                        task = task,
                        onRetry = { onRetryTask(task) },
                        onCancel = { onCancelTask(task.id) },
                        onRemove = { onRemoveTask(task.id) },
                        onOpen = { onOpenVideo(task) },
                        onArchive = { onArchiveVideo(task) },
                        onEditExportMeta = { onEditExportMeta(task) },
                        selectionMode = selectionMode && canSelect,
                        isSelected = task.id in selectedIds,
                        onToggleSelect = {
                            if (canSelect) {
                                selectedIds = if (task.id in selectedIds) {
                                    selectedIds - task.id
                                } else {
                                    selectedIds + task.id
                                }
                            }
                        },
                        onLongPressSelect = {
                            if (canSelect) {
                                selectionMode = true
                                selectedIds = setOf(task.id)
                            }
                        }
                    )
                }
                item { Spacer(Modifier.height(6.dp)) }
            }
        }
    }
}

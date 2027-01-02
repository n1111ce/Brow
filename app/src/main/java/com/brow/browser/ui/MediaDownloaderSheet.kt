package com.brow.browser.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.brow.browser.data.DetectedMedia
import com.brow.browser.data.DownloadTask
import com.brow.browser.data.PlaylistExportState
import com.brow.browser.download.ExportAspectRatio
import com.brow.browser.download.ExportBitrateTier
import com.brow.browser.download.ExportQuality
import com.brow.browser.download.HlsVariant
import com.brow.browser.ui.components.BrowBottomSheet
import com.brow.browser.ui.components.BrowConfirmDialog
import com.brow.browser.ui.components.BrowSheetHeader
import com.brow.browser.ui.components.isActiveDownload
import com.brow.browser.ui.components.isPlayableCompleted
import com.brow.browser.ui.downloader.DetectedMediaTab
import com.brow.browser.ui.downloader.DownloadFilter
import com.brow.browser.ui.downloader.DownloadLibraryTab
import com.brow.browser.ui.downloader.PlaylistDetailView
import com.brow.browser.ui.downloader.PlaylistsBrowserTab
import com.brow.browser.ui.media.ArchiveConfirmDialog
import com.brow.browser.ui.media.BatchClipExportMetadataDialog
import com.brow.browser.ui.media.ClipExportMetadataDialog
import com.brow.browser.ui.media.CombinedExportSheet
import com.brow.browser.ui.media.CreatePlaylistDialog
import com.brow.browser.ui.media.MoveToPlaylistDialog
import com.brow.browser.ui.theme.BgObsidian
import com.brow.browser.ui.theme.BrowRadius
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaDownloaderSheet(
    detectedMedia: List<DetectedMedia>,
    hlsVariantsMap: Map<String, List<HlsVariant>>,
    downloads: List<DownloadTask>,
    playlists: List<String>,
    exportState: PlaylistExportState?,
    onInspectHls: (DetectedMedia) -> Unit,
    onDownloadDirect: (DetectedMedia) -> Unit,
    onDownloadHls: (DetectedMedia, variantUrl: String, label: String) -> Unit,
    onAddToPlaylist: (DetectedMedia) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onMoveTasksToPlaylist: (taskIds: Set<String>, targetPlaylist: String) -> Unit,
    onStartPlaylistExport: (
        playlistName: String,
        tasks: List<DownloadTask>,
        aspectRatio: ExportAspectRatio,
        quality: ExportQuality,
        bitrateTier: ExportBitrateTier
    ) -> Unit,
    onCancelPlaylistExport: () -> Unit,
    onDismissPlaylistExport: () -> Unit,
    onUpdateTaskExportMetadata: (taskId: String, muteInExport: Boolean, trimStartMs: Long, trimEndMs: Long, rotationDegrees: Int) -> Unit = { _, _, _, _, _ -> },
    onBatchUpdateExportMetadata: (taskIds: Set<String>, muteInExport: Boolean?, trimStartMs: Long?, trimEndMs: Long?, rotationDegrees: Int?) -> Unit = { _, _, _, _, _ -> },
    onArchiveVideo: (DownloadTask, deleteOriginalFile: Boolean) -> Unit,
    onArchivePlaylist: (String, deleteOriginalFiles: Boolean) -> Unit,
    onRetryTask: (DownloadTask) -> Unit,
    onCancelTask: (String) -> Unit,
    onRemoveTask: (String) -> Unit,
    onClearFailed: () -> Unit,
    onClearCompleted: () -> Unit,
    onOpenVideo: (DownloadTask) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(if (detectedMedia.isNotEmpty()) 0 else 1) }
    var activeFilter by remember { mutableStateOf(DownloadFilter.ALL) }
    var selectedPlaylist by remember { mutableStateOf<String?>(null) }

    // Dialog states
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var deletePlaylistConfirm by remember { mutableStateOf<String?>(null) }
    var archiveVideoPrompt by remember { mutableStateOf<DownloadTask?>(null) }
    var archivePlaylistPrompt by remember { mutableStateOf<String?>(null) }
    var editExportMetaTask by remember { mutableStateOf<DownloadTask?>(null) }
    var moveTaskIdsPrompt by remember { mutableStateOf<Set<String>?>(null) }
    var batchEditTaskIdsPrompt by remember { mutableStateOf<Set<String>?>(null) }
    var showExportSheet by remember { mutableStateOf(false) }

    // Playlist detail state
    var playlistSortMode by remember(selectedPlaylist) { mutableStateOf(PlaylistSortMode.NEWEST) }
    var playlistSortAscending by remember(selectedPlaylist) { mutableStateOf(false) }
    var playlistRandomSeed by remember(selectedPlaylist) { mutableIntStateOf(1) }
    var selectionMode by remember(selectedPlaylist) { mutableStateOf(false) }
    var selectedTaskIds by remember(selectedPlaylist) { mutableStateOf(emptySet<String>()) }

    val activeCount = remember(downloads) { downloads.count { it.isActiveDownload } }
    val activePlaylistTasks = remember(downloads, selectedPlaylist) {
        val pl = selectedPlaylist ?: return@remember emptyList()
        downloads.filter { it.playlistName.equals(pl, ignoreCase = true) }
    }
    val sortedActivePlaylistTasks = remember(
        activePlaylistTasks,
        playlistSortMode,
        playlistSortAscending,
        playlistRandomSeed
    ) {
        sortPlaylistTasks(activePlaylistTasks, playlistSortMode, playlistSortAscending, playlistRandomSeed).items
    }
    val playablePlaylistTasks = remember(sortedActivePlaylistTasks) {
        sortedActivePlaylistTasks.filter { it.isPlayableCompleted }
    }

    BrowBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BrowSheetHeader(
                title = "Media & Collections",
                subtitle = when {
                    activeCount > 0 -> "$activeCount downloading right now"
                    detectedMedia.isNotEmpty() -> "${detectedMedia.size} stream${if (detectedMedia.size == 1) "" else "s"} ready on this page"
                    else -> "${downloads.size} saved · ${playlists.size} collections"
                },
                onClose = onDismiss
            )

            // Sleek iOS/Arc-style segmented tab bar
            DownloaderSegmentedTabs(
                selectedTab = selectedTab,
                pageCount = detectedMedia.size,
                libraryCount = downloads.size,
                collectionsCount = playlists.size,
                onSelectTab = { tab ->
                    selectedTab = tab
                    if (tab != 2) selectedPlaylist = null
                }
            )

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (selectedTab) {
                    0 -> DetectedMediaTab(
                        detectedMedia = detectedMedia,
                        hlsVariantsMap = hlsVariantsMap,
                        onInspectHls = onInspectHls,
                        onDownloadDirect = onDownloadDirect,
                        onDownloadHls = onDownloadHls,
                        onAddToPlaylist = onAddToPlaylist
                    )

                    1 -> DownloadLibraryTab(
                        downloads = downloads,
                        activeFilter = activeFilter,
                        onSelectFilter = { activeFilter = it },
                        onRetryTask = onRetryTask,
                        onCancelTask = onCancelTask,
                        onRemoveTask = onRemoveTask,
                        onOpenVideo = onOpenVideo,
                        onArchiveVideo = { archiveVideoPrompt = it },
                        onEditExportMeta = { editExportMetaTask = it },
                        onBatchMoveRequested = { ids -> moveTaskIdsPrompt = ids },
                        onBatchEditRequested = { ids -> batchEditTaskIdsPrompt = ids },
                        onClearFailed = onClearFailed,
                        onClearCompleted = onClearCompleted
                    )

                    2 -> {
                        val openPl = selectedPlaylist
                        if (openPl == null) {
                            PlaylistsBrowserTab(
                                playlists = playlists,
                                downloads = downloads,
                                onSelectPlaylist = { selectedPlaylist = it },
                                onCreatePlaylistClick = { showCreatePlaylistDialog = true },
                                onDeletePlaylistClick = { deletePlaylistConfirm = it }
                            )
                        } else {
                            PlaylistDetailView(
                                playlistName = openPl,
                                tasks = activePlaylistTasks,
                                exportState = exportState,
                                sortMode = playlistSortMode,
                                sortAscending = playlistSortAscending,
                                randomSeed = playlistRandomSeed,
                                selectionMode = selectionMode,
                                selectedTaskIds = selectedTaskIds,
                                onBack = {
                                    selectedPlaylist = null
                                    selectionMode = false
                                    selectedTaskIds = emptySet()
                                },
                                onSelectSortMode = { mode ->
                                    if (mode == PlaylistSortMode.RANDOM) {
                                        playlistSortMode = PlaylistSortMode.RANDOM
                                        playlistRandomSeed += 1
                                    } else if (playlistSortMode == mode) {
                                        playlistSortAscending = !playlistSortAscending
                                    } else {
                                        playlistSortMode = mode
                                        playlistSortAscending = mode == PlaylistSortMode.NAME
                                    }
                                },
                                onToggleSelectionMode = {
                                    selectionMode = !selectionMode
                                    if (!selectionMode) selectedTaskIds = emptySet()
                                },
                                onToggleSelectTask = { id ->
                                    selectedTaskIds = if (id in selectedTaskIds) {
                                        selectedTaskIds - id
                                    } else {
                                        selectedTaskIds + id
                                    }
                                },
                                onLongPressSelectTask = { id ->
                                    selectionMode = true
                                    selectedTaskIds = setOf(id)
                                },
                                onToggleSelectAll = {
                                    val allIds = playablePlaylistTasks.map { it.id }.toSet()
                                    selectedTaskIds = if (selectedTaskIds.size == allIds.size && allIds.isNotEmpty()) {
                                        emptySet()
                                    } else {
                                        allIds
                                    }
                                },
                                onExitSelection = {
                                    selectionMode = false
                                    selectedTaskIds = emptySet()
                                },
                                onOpenBatchEdit = {
                                    if (selectedTaskIds.isNotEmpty()) batchEditTaskIdsPrompt = selectedTaskIds
                                },
                                onOpenMove = {
                                    if (selectedTaskIds.isNotEmpty()) moveTaskIdsPrompt = selectedTaskIds
                                },
                                onOpenExport = { showExportSheet = true },
                                onCancelExport = onCancelPlaylistExport,
                                onDismissExport = onDismissPlaylistExport,
                                onArchivePlaylist = { archivePlaylistPrompt = openPl },
                                onArchiveTask = { archiveVideoPrompt = it },
                                onEditTaskMeta = { editExportMetaTask = it },
                                onRetryTask = onRetryTask,
                                onCancelTask = onCancelTask,
                                onRemoveTask = onRemoveTask,
                                onOpenVideo = onOpenVideo
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }

    // Unified dialogs
    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onCreate = onCreatePlaylist,
            onDismiss = { showCreatePlaylistDialog = false }
        )
    }

    deletePlaylistConfirm?.let { pl ->
        BrowConfirmDialog(
            title = "Delete \"$pl\"?",
            message = "This removes the collection folder. Videos remain in your library unless archived or deleted.",
            confirmLabel = "Delete",
            onConfirm = {
                onDeletePlaylist(pl)
                if (selectedPlaylist.equals(pl, ignoreCase = true)) {
                    selectedPlaylist = null
                }
                deletePlaylistConfirm = null
            },
            onDismiss = { deletePlaylistConfirm = null }
        )
    }

    moveTaskIdsPrompt?.let { ids ->
        MoveToPlaylistDialog(
            selectedCount = ids.size,
            playlists = playlists,
            currentPlaylistName = selectedPlaylist,
            onMoveToPlaylist = { target ->
                onMoveTasksToPlaylist(ids, target)
                selectionMode = false
                selectedTaskIds = emptySet()
            },
            onCreateAndMove = { newName ->
                onCreatePlaylist(newName)
                onMoveTasksToPlaylist(ids, newName)
                selectionMode = false
                selectedTaskIds = emptySet()
            },
            onDismiss = { moveTaskIdsPrompt = null }
        )
    }

    editExportMetaTask?.let { task ->
        ClipExportMetadataDialog(
            task = task,
            onSave = { mute, s, e, rot -> onUpdateTaskExportMetadata(task.id, mute, s, e, rot) },
            onDismiss = { editExportMetaTask = null }
        )
    }

    batchEditTaskIdsPrompt?.let { ids ->
        BatchClipExportMetadataDialog(
            selectedCount = ids.size,
            onApply = { mute, s, e, rot ->
                // Keep selection alive so user can immediately Export or Move next!
                onBatchUpdateExportMetadata(ids, mute, s, e, rot)
            },
            onDismiss = { batchEditTaskIdsPrompt = null }
        )
    }

    archiveVideoPrompt?.let { task ->
        ArchiveConfirmDialog(
            title = "Archive or Delete Video",
            message = "\"${task.title}\" — archive saves its source link in Settings so you can re-download later.",
            archiveLabel = "Archive & Free Storage",
            deleteLabel = "Keep Link & Keep File",
            onArchive = { onArchiveVideo(task, true) },
            onDeletePermanently = { onArchiveVideo(task, false) },
            onDismiss = { archiveVideoPrompt = null }
        )
    }

    archivePlaylistPrompt?.let { pl ->
        val plCount = downloads.count { it.playlistName.equals(pl, ignoreCase = true) }
        ArchiveConfirmDialog(
            title = "Archive \"$pl\" ($plCount clips)",
            message = "Save all $plCount video links into your Settings archive before freeing device storage.",
            archiveLabel = "Archive & Free Storage",
            deleteLabel = "Archive Links (Keep Files)",
            onArchive = {
                onArchivePlaylist(pl, true)
                selectedPlaylist = null
            },
            onDeletePermanently = {
                onArchivePlaylist(pl, false)
            },
            onDismiss = { archivePlaylistPrompt = null }
        )
    }

    val exportPl = selectedPlaylist
    if (showExportSheet && exportPl != null && playablePlaylistTasks.isNotEmpty()) {
        val selectedClips = remember(playablePlaylistTasks, selectedTaskIds) {
            playablePlaylistTasks.filter { it.id in selectedTaskIds }
        }
        CombinedExportSheet(
            playlistName = exportPl,
            allClips = playablePlaylistTasks,
            selectedClips = selectedClips,
            sortMode = playlistSortMode,
            sortAscending = playlistSortAscending,
            onSelectSortMode = { mode ->
                if (mode == PlaylistSortMode.RANDOM) {
                    playlistSortMode = PlaylistSortMode.RANDOM
                    playlistRandomSeed += 1
                } else if (playlistSortMode == mode) {
                    playlistSortAscending = !playlistSortAscending
                } else {
                    playlistSortMode = mode
                    playlistSortAscending = mode == PlaylistSortMode.NAME
                }
            },
            onRandomize = {
                playlistSortMode = PlaylistSortMode.RANDOM
                playlistRandomSeed += 1
            },
            onStartExport = { orderedClips, aspect, quality, bitrate ->
                onStartPlaylistExport(exportPl, orderedClips, aspect, quality, bitrate)
            },
            onDismiss = { showExportSheet = false }
        )
    }
}

@Composable
private fun DownloaderSegmentedTabs(
    selectedTab: Int,
    pageCount: Int,
    libraryCount: Int,
    collectionsCount: Int,
    onSelectTab: (Int) -> Unit
) {
    val tabs = listOf(
        "Page" to pageCount,
        "Library" to libraryCount,
        "Collections" to collectionsCount
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(BrowRadius.md))
            .background(SurfaceElevated)
            .border(1.dp, SurfaceBorder, RoundedCornerShape(BrowRadius.md))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        tabs.forEachIndexed { idx, (label, count) ->
            val selected = selectedTab == idx
            val bg by animateColorAsState(
                targetValue = if (selected) TextPrimary else Color.Transparent,
                label = "seg_bg"
            )
            val fg by animateColorAsState(
                targetValue = if (selected) BgObsidian else TextSecondary,
                label = "seg_fg"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(bg)
                    .clickable { onSelectTab(idx) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (count > 0) "$label · $count" else label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = fg,
                    maxLines = 1
                )
            }
        }
    }
}

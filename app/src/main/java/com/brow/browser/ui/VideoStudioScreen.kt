package com.brow.browser.ui

import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.brow.browser.data.DownloadTask
import com.brow.browser.data.PlaylistExportState
import com.brow.browser.download.ExportAspectRatio
import com.brow.browser.download.ExportBitrateTier
import com.brow.browser.download.ExportQuality
import com.brow.browser.download.PlaylistExporter
import com.brow.browser.media.BackgroundPlaybackControl
import com.brow.browser.media.MediaPlaybackController
import com.brow.browser.ui.components.BrowDivider
import com.brow.browser.ui.components.BrowEmptyCard
import com.brow.browser.ui.components.BrowPrimaryButton
import com.brow.browser.ui.components.formatPlaylistDuration
import com.brow.browser.ui.components.isPlayableCompleted
import com.brow.browser.ui.media.ArchiveConfirmDialog
import com.brow.browser.ui.media.BatchClipExportMetadataDialog
import com.brow.browser.ui.media.ClipExportMetadataDialog
import com.brow.browser.ui.media.CombinedExportSheet
import com.brow.browser.ui.media.CreatePlaylistDialog
import com.brow.browser.ui.media.ExportProgressBanner
import com.brow.browser.ui.media.MoveToPlaylistDialog
import com.brow.browser.ui.media.SelectionActionBar
import com.brow.browser.ui.media.SortModeBar
import com.brow.browser.ui.studio.STUDIO_SCOPE_ALL
import com.brow.browser.ui.studio.StudioClipCard
import com.brow.browser.ui.studio.StudioHomeScreen
import com.brow.browser.ui.studio.StudioPlayerStage
import com.brow.browser.ui.theme.BgObsidian
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.SurfaceSlate
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun VideoStudioScreen(
    downloads: List<DownloadTask>,
    playlists: List<String>,
    exportState: PlaylistExportState?,
    onCreatePlaylist: (String) -> Unit,
    onMoveTasksToPlaylist: (Set<String>, String) -> Unit,
    onStartPlaylistExport: (String, List<DownloadTask>, ExportAspectRatio, ExportQuality, ExportBitrateTier) -> Unit,
    onCancelPlaylistExport: () -> Unit,
    onDismissPlaylistExport: () -> Unit,
    onUpdateTaskExportMetadata: (taskId: String, muteInExport: Boolean, trimStartMs: Long, trimEndMs: Long, rotationDegrees: Int) -> Unit = { _, _, _, _, _ -> },
    onBatchUpdateExportMetadata: (taskIds: Set<String>, muteInExport: Boolean?, trimStartMs: Long?, trimEndMs: Long?, rotationDegrees: Int?) -> Unit = { _, _, _, _, _ -> },
    onArchiveVideo: (DownloadTask, deleteOriginalFile: Boolean) -> Unit,
    onArchivePlaylist: (String, deleteOriginalFiles: Boolean) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val allPlayable = remember(downloads) { downloads.filter { it.isPlayableCompleted } }

    // Navigation: null = Studio Home; non-null = Collection Workbench
    var activeScope by remember { mutableStateOf<String?>(null) }
    var lastOpenedPlaylist by remember { mutableStateOf<String?>(null) }
    var isPlayerFullscreen by remember { mutableStateOf(false) }

    // Pending quick triggers from Home hero card / recent strip
    var pendingAutoPlayAll by remember { mutableStateOf(false) }
    var pendingInitialClipId by remember { mutableStateOf<String?>(null) }

    // Workbench sort / custom order / selection state
    var sortMode by remember(activeScope) { mutableStateOf(PlaylistSortMode.NEWEST) }
    var sortAscending by remember(activeScope) { mutableStateOf(false) }
    var randomSeed by remember(activeScope) { mutableIntStateOf(1) }
    var customOrderIds by remember(activeScope) { mutableStateOf<List<String>>(emptyList()) }
    var selectionMode by remember(activeScope) { mutableStateOf(false) }
    var selectedTaskIds by remember(activeScope) { mutableStateOf(emptySet<String>()) }
    var previewAspect by remember(activeScope) { mutableStateOf<ExportAspectRatio?>(null) }

    // Dialog states
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showBatchEditDialog by remember { mutableStateOf(false) }
    var editExportMetaTask by remember { mutableStateOf<DownloadTask?>(null) }
    var archiveVideoPrompt by remember { mutableStateOf<DownloadTask?>(null) }
    var archivePlaylistPrompt by remember { mutableStateOf<String?>(null) }

    // Filtered & ordered clips for active workbench scope
    val scopeClips = remember(allPlayable, activeScope) {
        val scope = activeScope ?: return@remember emptyList()
        if (scope == STUDIO_SCOPE_ALL) {
            allPlayable
        } else {
            allPlayable.filter { it.playlistName.equals(scope, ignoreCase = true) }
        }
    }

    val orderedClips = remember(scopeClips, sortMode, sortAscending, randomSeed, customOrderIds) {
        if (customOrderIds.isNotEmpty()) {
            val byId = scopeClips.associateBy { it.id }
            val pinned = customOrderIds.mapNotNull { byId[it] }
            val pinnedSet = pinned.mapTo(mutableSetOf()) { it.id }
            val remaining = scopeClips.filterNot { it.id in pinnedSet }
            pinned + remaining
        } else {
            sortPlaylistTasks(scopeClips, sortMode, sortAscending, randomSeed).items
        }
    }

    // ExoPlayer instance for the Studio session
    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
        }
    }

    var currentQueue by remember { mutableStateOf<List<DownloadTask>>(emptyList()) }
    var currentMediaIndex by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isPlayerMuted by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }

    val currentTask = currentQueue.getOrNull(currentMediaIndex)
        ?.let { qTask -> allPlayable.firstOrNull { it.id == qTask.id } ?: qTask }

    fun loadQueue(clips: List<DownloadTask>, startIndex: Int, autoPlay: Boolean) {
        currentQueue = clips
        if (clips.isEmpty()) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            currentMediaIndex = 0
            positionMs = 0L
            durationMs = 0L
            return
        }
        val safeIdx = startIndex.coerceIn(0, clips.lastIndex)
        val items = clips.mapNotNull { clip ->
            val uri = clip.savedUri?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return@mapNotNull null
            PlaylistExporter.buildClippedMediaItem(uri, clip)
        }
        if (items.isEmpty()) return
        currentMediaIndex = safeIdx.coerceIn(0, items.lastIndex)
        exoPlayer.setMediaItems(items, currentMediaIndex, 0L)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = autoPlay
    }

    // Keep player volume synced with player mute + clip's muteInExport
    LaunchedEffect(isPlayerMuted, currentTask?.muteInExport) {
        val shouldMute = isPlayerMuted || (currentTask?.muteInExport == true)
        exoPlayer.volume = if (shouldMute) 0f else 1f
    }

    // Re-sync trim points when the currently playing clip's trim changes
    LaunchedEffect(currentTask?.id, currentTask?.trimStartMs, currentTask?.trimEndMs) {
        val active = currentTask ?: return@LaunchedEffect
        val idx = currentQueue.indexOfFirst { it.id == active.id }
        if (idx >= 0) {
            val prev = currentQueue[idx]
            if (prev.trimStartMs != active.trimStartMs || prev.trimEndMs != active.trimEndMs) {
                val updated = currentQueue.toMutableList().apply { set(idx, active) }
                val wasPlaying = exoPlayer.isPlaying
                loadQueue(updated, currentMediaIndex, wasPlaying)
            }
        }
    }

    // Auto-load workbench clips when entering a scope
    LaunchedEffect(activeScope, orderedClips.size) {
        if (activeScope == null) {
            exoPlayer.pause()
            return@LaunchedEffect
        }
        if (orderedClips.isEmpty()) {
            loadQueue(emptyList(), 0, false)
            return@LaunchedEffect
        }
        val requestedId = pendingInitialClipId
        val startIdx = if (requestedId != null) {
            orderedClips.indexOfFirst { it.id == requestedId }.coerceAtLeast(0)
        } else 0
        if (currentQueue.isEmpty() || requestedId != null || pendingAutoPlayAll) {
            loadQueue(orderedClips, startIdx, pendingAutoPlayAll || requestedId != null)
            pendingAutoPlayAll = false
            pendingInitialClipId = null
        }
    }

    // Player listener + BackgroundPlaybackControl registration
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                MediaPlaybackController.syncNotification(context)
            }

            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                currentMediaIndex = exoPlayer.currentMediaItemIndex.coerceAtLeast(0)
                positionMs = 0L
                durationMs = exoPlayer.duration.takeIf { it > 0L } ?: (currentTask?.effectiveExportDurationMs() ?: 0L)
                MediaPlaybackController.syncNotification(context)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.takeIf { it > 0L } ?: (currentTask?.effectiveExportDurationMs() ?: 0L)
                }
            }
        }
        exoPlayer.addListener(listener)

        MediaPlaybackController.studioControl = object : BackgroundPlaybackControl {
            override val title: String
                get() = currentTask?.title ?: activeScope ?: "Video Studio"
            override val subtitle: String
                get() = if (activeScope != null && activeScope != STUDIO_SCOPE_ALL) {
                    "$activeScope · Video Studio"
                } else {
                    "Video Studio"
                }
            override val isPlaying: Boolean
                get() = exoPlayer.isPlaying
            override fun play() {
                exoPlayer.play()
            }
            override fun pause() {
                exoPlayer.pause()
            }
            override fun stop() {
                exoPlayer.pause()
            }
        }

        onDispose {
            MediaPlaybackController.studioControl = null
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Smooth position polling (paused while user is scrubbing so thumb never jitters!)
    LaunchedEffect(exoPlayer, isPlaying, isScrubbing) {
        while (true) {
            if (!isScrubbing) {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration
                if (dur > 0L) durationMs = dur
            }
            delay(if (isPlaying) 200L else 500L)
        }
    }

    // Clean back handling: Fullscreen -> Exit Selection -> Home -> Close Studio
    BackHandler {
        when {
            isPlayerFullscreen -> isPlayerFullscreen = false
            selectionMode -> {
                selectionMode = false
                selectedTaskIds = emptySet()
            }
            activeScope != null -> {
                exoPlayer.pause()
                currentQueue = emptyList()
                activeScope = null
            }
            else -> onClose()
        }
    }

    val openScope = activeScope
    if (openScope == null) {
        StudioHomeScreen(
            allDownloads = downloads,
            allPlayable = allPlayable,
            playlists = playlists,
            lastOpenedPlaylist = lastOpenedPlaylist,
            exportState = exportState,
            onOpenScope = { scope, autoPlay, openExport, clipId ->
                if (scope != STUDIO_SCOPE_ALL) lastOpenedPlaylist = scope
                pendingAutoPlayAll = autoPlay
                pendingInitialClipId = clipId
                currentQueue = emptyList()
                activeScope = scope
                if (openExport) showExportSheet = true
            },
            onCreatePlaylistClick = { showCreatePlaylistDialog = true },
            onCancelExport = onCancelPlaylistExport,
            onDismissExport = onDismissPlaylistExport,
            onClose = onClose
        )
    } else {
        val scopeDisplayTitle = if (openScope == STUDIO_SCOPE_ALL) "All Saved Videos" else openScope
        val totalTrimmedMs = remember(orderedClips) { orderedClips.sumOf { it.effectiveExportDurationMs() } }

        val playerStageBlock: @Composable (Modifier) -> Unit = { stageMod ->
            StudioPlayerStage(
                exoPlayer = exoPlayer,
                currentTask = currentTask,
                currentIndex = currentMediaIndex,
                totalClips = currentQueue.size,
                isPlaying = isPlaying,
                positionMs = positionMs,
                durationMs = durationMs.takeIf { it > 0L } ?: (currentTask?.effectiveExportDurationMs() ?: 0L),
                isPlayerMuted = isPlayerMuted,
                previewAspect = previewAspect,
                isFullscreen = isPlayerFullscreen,
                onTogglePlayPause = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                onPrevious = {
                    if (exoPlayer.hasPreviousMediaItem()) exoPlayer.seekToPreviousMediaItem()
                },
                onNext = {
                    if (exoPlayer.hasNextMediaItem()) exoPlayer.seekToNextMediaItem()
                },
                onSeekToMs = { targetMs ->
                    positionMs = targetMs
                    exoPlayer.seekTo(targetMs)
                },
                onScrubbingChanged = { isScrubbing = it },
                onToggleMute = { isPlayerMuted = !isPlayerMuted },
                onToggleClipExportMute = currentTask?.let { clip ->
                    {
                        onUpdateTaskExportMetadata(
                            clip.id,
                            !clip.muteInExport,
                            clip.trimStartMs,
                            clip.trimEndMs,
                            clip.normalizedRotationDegrees
                        )
                    }
                },
                onClearPreviewAspect = { previewAspect = null },
                onToggleFullscreen = { isPlayerFullscreen = !isPlayerFullscreen },
                modifier = stageMod
            )
        }

        val clipListBlock: @Composable (Modifier) -> Unit = { listMod ->
            Column(
                modifier = listMod
                    .fillMaxSize()
                    .background(BgObsidian)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (exportState != null) {
                    ExportProgressBanner(
                        state = exportState,
                        onCancel = onCancelPlaylistExport,
                        onDismiss = onDismissPlaylistExport
                    )
                }

                // Single clean sort bar (all 8 modes including Quality & Aspect) + Select button
                if (!selectionMode && orderedClips.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SortModeBar(
                            activeMode = sortMode,
                            ascending = sortAscending,
                            isCustomOrderActive = customOrderIds.isNotEmpty(),
                            onSelectMode = { mode ->
                                customOrderIds = emptyList()
                                if (mode == PlaylistSortMode.RANDOM) {
                                    sortMode = PlaylistSortMode.RANDOM
                                    randomSeed += 1
                                } else if (sortMode == mode) {
                                    sortAscending = !sortAscending
                                } else {
                                    sortMode = mode
                                    sortAscending = mode == PlaylistSortMode.NAME
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(SurfaceElevated)
                                .border(1.dp, SurfaceBorder, CircleShape)
                                .clickable { selectionMode = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckBox,
                                contentDescription = "Select clips",
                                tint = TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                if (selectionMode) {
                    SelectionActionBar(
                        selectedCount = selectedTaskIds.size,
                        totalCount = orderedClips.size,
                        onToggleSelectAll = {
                            val allIds = orderedClips.map { it.id }.toSet()
                            selectedTaskIds = if (selectedTaskIds.size == allIds.size && allIds.isNotEmpty()) {
                                emptySet()
                            } else {
                                allIds
                            }
                        },
                        onBatchEdit = { if (selectedTaskIds.isNotEmpty()) showBatchEditDialog = true },
                        onMove = { if (selectedTaskIds.isNotEmpty()) showMoveDialog = true },
                        onExportSelected = if (selectedTaskIds.isNotEmpty()) {
                            { showExportSheet = true }
                        } else null,
                        onDone = {
                            selectionMode = false
                            selectedTaskIds = emptySet()
                        }
                    )
                }

                if (orderedClips.isEmpty()) {
                    BrowEmptyCard(
                        icon = Icons.Default.VideoLibrary,
                        title = "No playable clips yet",
                        subtitle = "Save videos into this collection while browsing and they'll appear here ready to arrange and combine."
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .navigationBarsPadding(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        itemsIndexed(orderedClips, key = { _, t -> t.id }) { idx, clip ->
                            StudioClipCard(
                                task = clip,
                                orderNumber = idx + 1,
                                isActive = currentTask?.id == clip.id,
                                selectionMode = selectionMode,
                                isSelected = clip.id in selectedTaskIds,
                                canMoveUp = idx > 0,
                                canMoveDown = idx < orderedClips.lastIndex,
                                onPlay = { loadQueue(orderedClips, idx, true) },
                                onToggleSelect = {
                                    selectedTaskIds = if (clip.id in selectedTaskIds) {
                                        selectedTaskIds - clip.id
                                    } else {
                                        selectedTaskIds + clip.id
                                    }
                                },
                                onLongPressSelect = {
                                    selectionMode = true
                                    selectedTaskIds = setOf(clip.id)
                                },
                                onToggleMute = {
                                    onUpdateTaskExportMetadata(
                                        clip.id,
                                        !clip.muteInExport,
                                        clip.trimStartMs,
                                        clip.trimEndMs,
                                        clip.normalizedRotationDegrees
                                    )
                                },
                                onOpenTrimEditor = { editExportMetaTask = clip },
                                onRotateClockwise = {
                                    onUpdateTaskExportMetadata(
                                        clip.id,
                                        clip.muteInExport,
                                        clip.trimStartMs,
                                        clip.trimEndMs,
                                        DownloadTask.nextClockwiseRotation(clip.normalizedRotationDegrees)
                                    )
                                },
                                onMoveUp = {
                                    if (idx > 0) {
                                        val ids = orderedClips.map { it.id }.toMutableList()
                                        val moved = ids.removeAt(idx)
                                        ids.add(idx - 1, moved)
                                        customOrderIds = ids
                                    }
                                },
                                onMoveDown = {
                                    if (idx < orderedClips.lastIndex) {
                                        val ids = orderedClips.map { it.id }.toMutableList()
                                        val moved = ids.removeAt(idx)
                                        ids.add(idx + 1, moved)
                                        customOrderIds = ids
                                    }
                                },
                                onArchive = { archiveVideoPrompt = clip }
                            )
                        }
                    }
                }
            }
        }

        if (isPlayerFullscreen) {
            playerStageBlock(Modifier.fillMaxSize())
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(BgObsidian)
            ) {
                // Workbench Top Bar (seamless behind status bar, zero redundant randomize clutter)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceSlate)
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(SurfaceElevated)
                                .border(1.dp, SurfaceBorder, CircleShape)
                                .clickable {
                                    exoPlayer.pause()
                                    currentQueue = emptyList()
                                    activeScope = null
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to Studio Home",
                                tint = TextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = scopeDisplayTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append("${orderedClips.size} clip${if (orderedClips.size == 1) "" else "s"}")
                                    if (totalTrimmedMs > 0L) append(" · ${formatPlaylistDuration(totalTrimmedMs)}")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1
                            )
                        }

                        if (openScope != STUDIO_SCOPE_ALL) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(SurfaceElevated)
                                    .border(1.dp, SurfaceBorder, CircleShape)
                                    .clickable { archivePlaylistPrompt = openScope },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Archive,
                                    contentDescription = "Archive collection",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        if (orderedClips.isNotEmpty()) {
                            BrowPrimaryButton(
                                text = "Combine",
                                icon = Icons.Default.MovieCreation,
                                onClick = { showExportSheet = true },
                                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp)
                            )
                        }
                    }
                    BrowDivider()
                }

                if (isLandscape) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        playerStageBlock(Modifier.weight(0.52f).fillMaxHeight())
                        clipListBlock(Modifier.weight(0.48f).fillMaxHeight())
                    }
                } else {
                    playerStageBlock(Modifier.fillMaxWidth().height(242.dp))
                    BrowDivider()
                    clipListBlock(Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }

    // Unified Dialogs & Sheets
    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onCreate = { created ->
                onCreatePlaylist(created)
                lastOpenedPlaylist = created
                activeScope = created
            },
            onDismiss = { showCreatePlaylistDialog = false }
        )
    }

    if (showMoveDialog && selectedTaskIds.isNotEmpty()) {
        MoveToPlaylistDialog(
            selectedCount = selectedTaskIds.size,
            playlists = playlists,
            currentPlaylistName = activeScope?.takeUnless { it == STUDIO_SCOPE_ALL },
            onMoveToPlaylist = { target ->
                onMoveTasksToPlaylist(selectedTaskIds, target)
                selectionMode = false
                selectedTaskIds = emptySet()
            },
            onCreateAndMove = { newPl ->
                onCreatePlaylist(newPl)
                onMoveTasksToPlaylist(selectedTaskIds, newPl)
                selectionMode = false
                selectedTaskIds = emptySet()
            },
            onDismiss = { showMoveDialog = false }
        )
    }

    editExportMetaTask?.let { clip ->
        ClipExportMetadataDialog(
            task = clip,
            onSave = { mute, s, e, rot -> onUpdateTaskExportMetadata(clip.id, mute, s, e, rot) },
            onDismiss = { editExportMetaTask = null }
        )
    }

    if (showBatchEditDialog && selectedTaskIds.isNotEmpty()) {
        BatchClipExportMetadataDialog(
            selectedCount = selectedTaskIds.size,
            onApply = { mute, s, e, rot ->
                // Preserve selection after batch edit so user can immediately Combine or Move!
                onBatchUpdateExportMetadata(selectedTaskIds, mute, s, e, rot)
            },
            onDismiss = { showBatchEditDialog = false }
        )
    }

    archiveVideoPrompt?.let { clip ->
        ArchiveConfirmDialog(
            title = "Archive or Delete Video",
            message = "\"${clip.title}\" — archiving saves its link in Settings so you can re-download it later.",
            archiveLabel = "Archive & Free Storage",
            deleteLabel = "Archive Link (Keep File)",
            onArchive = { onArchiveVideo(clip, true) },
            onDeletePermanently = { onArchiveVideo(clip, false) },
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
                exoPlayer.pause()
                activeScope = null
            },
            onDeletePermanently = { onArchivePlaylist(pl, false) },
            onDismiss = { archivePlaylistPrompt = null }
        )
    }

    if (showExportSheet && activeScope != null && orderedClips.isNotEmpty()) {
        val exportName = if (activeScope == STUDIO_SCOPE_ALL) "Combined_Video" else activeScope!!
        val selectedClips = remember(orderedClips, selectedTaskIds) {
            orderedClips.filter { it.id in selectedTaskIds }
        }
        CombinedExportSheet(
            playlistName = exportName,
            allClips = orderedClips,
            selectedClips = selectedClips,
            sortMode = sortMode,
            sortAscending = sortAscending,
            onSelectSortMode = { mode ->
                customOrderIds = emptyList()
                if (mode == PlaylistSortMode.RANDOM) {
                    sortMode = PlaylistSortMode.RANDOM
                    randomSeed += 1
                } else if (sortMode == mode) {
                    sortAscending = !sortAscending
                } else {
                    sortMode = mode
                    sortAscending = mode == PlaylistSortMode.NAME
                }
            },
            onRandomize = {
                customOrderIds = emptyList()
                sortMode = PlaylistSortMode.RANDOM
                randomSeed += 1
            },
            onClipTap = { clip ->
                val idx = orderedClips.indexOfFirst { it.id == clip.id }
                if (idx >= 0) loadQueue(orderedClips, idx, true)
            },
            onPreviewOutput = { aspect, clipsToPreview ->
                previewAspect = aspect
                loadQueue(clipsToPreview, 0, true)
            },
            onStartExport = { clipsToExport, aspect, quality, bitrate ->
                onStartPlaylistExport(exportName, clipsToExport, aspect, quality, bitrate)
            },
            onDismiss = { showExportSheet = false }
        )
    }
}

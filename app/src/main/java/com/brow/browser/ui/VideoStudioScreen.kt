package com.brow.browser.ui

import android.content.res.Configuration
import android.net.Uri
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.brow.browser.R
import com.brow.browser.data.DownloadStatus
import com.brow.browser.data.DownloadTask
import com.brow.browser.data.PlaylistExportState
import com.brow.browser.download.ExportAspectRatio
import com.brow.browser.download.ExportBitrateTier
import com.brow.browser.download.ExportQuality
import com.brow.browser.download.PlaylistExporter
import com.brow.browser.ui.theme.AccentGold
import com.brow.browser.ui.theme.AccentGreen
import com.brow.browser.ui.theme.AccentOrange
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.AccentRed
import com.brow.browser.ui.theme.BgObsidian
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.SurfaceSlate
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary
import com.brow.browser.ui.theme.TextTertiary
import kotlinx.coroutines.delay

private const val SCOPE_ALL = "__ALL_DOWNLOADED__"

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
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

    // All completed playable videos (newest first)
    val allPlayable = remember(downloads) {
        downloads.filter { it.status == DownloadStatus.COMPLETED && !it.savedUri.isNullOrBlank() }
    }

    // Two-screen navigation: null = Studio Home (Continue Working + Playlist Grid); non-null = Playlist Workbench
    var activeScope by remember { mutableStateOf<String?>(null) }
    var lastOpenedPlaylist by remember { mutableStateOf<String?>(null) }
    var isPlayerFullscreen by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }

    // Pending actions when jumping directly from Home card ("Play All" or "Export")
    var pendingAutoPlayAll by remember { mutableStateOf(false) }
    var pendingInitialClipId by remember { mutableStateOf<String?>(null) }

    // Sorting & shuffle state
    var sortMode by remember(activeScope) { mutableStateOf(PlaylistSortMode.NEWEST) }
    var sortAscending by remember(activeScope) { mutableStateOf(false) }
    var randomSeed by remember(activeScope) { mutableIntStateOf(1) }
    var customOrderIds by remember(activeScope) { mutableStateOf<List<String>>(emptyList()) }

    // Batch selection state
    var selectionMode by remember(activeScope) { mutableStateOf(false) }
    var selectedTaskIds by remember(activeScope) { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchEditDialog by remember(activeScope) { mutableStateOf(false) }

    // Export settings & live crop preview (auto-matches clips' effective post-rotation orientation unless overridden)
    var chosenAspect by remember(activeScope) { mutableStateOf(ExportAspectRatio.RATIO_16_9) }
    var userPickedAspect by remember(activeScope) { mutableStateOf(false) }
    var chosenQuality by remember { mutableStateOf(ExportQuality.Q_1080P) }
    var chosenTier by remember { mutableStateOf(ExportBitrateTier.BALANCED) }
    var previewCropEnabled by remember { mutableStateOf(false) }

    // Dialogs
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var showMoveDialog by remember { mutableStateOf(false) }
    var moveNewPlaylistName by remember { mutableStateOf("") }
    var archiveVideoPrompt by remember { mutableStateOf<DownloadTask?>(null) }
    var archivePlaylistPrompt by remember { mutableStateOf<String?>(null) }
    var editExportMetaTaskId by remember { mutableStateOf<String?>(null) }

    // Scoped videos for the active Workbench
    val scopedTasks = remember(allPlayable, activeScope) {
        when (activeScope) {
            null -> emptyList()
            SCOPE_ALL -> allPlayable
            else -> allPlayable.filter { it.playlistName.equals(activeScope, ignoreCase = true) }
        }
    }
    val sortedResult = remember(scopedTasks, sortMode, sortAscending, randomSeed) {
        sortPlaylistTasks(scopedTasks, sortMode, sortAscending, randomSeed)
    }
    val similarityTags = sortedResult.similarityTags

    // Final ordered clips for BOTH playback (Play All) and Export
    val orderedClips = remember(sortedResult.items, customOrderIds) {
        val base = sortedResult.items
        if (customOrderIds.isEmpty()) {
            base
        } else {
            val byId = base.associateBy { it.id }
            val inOrder = customOrderIds.mapNotNull { byId[it] }
            val remaining = base.filter { it.id !in customOrderIds.toSet() }
            inOrder + remaining
        }
    }
    val exportQueue = remember(orderedClips, selectedTaskIds) {
        if (selectedTaskIds.isNotEmpty()) orderedClips.filter { it.id in selectedTaskIds }
        else orderedClips
    }
    val recommendedAspect = remember(exportQueue) {
        PlaylistExporter.recommendedAspectRatio(exportQueue)
    }
    LaunchedEffect(activeScope, recommendedAspect, userPickedAspect) {
        if (!userPickedAspect) {
            chosenAspect = recommendedAspect
        }
    }

    // Active playback queue & state
    var activeQueue by remember { mutableStateOf<List<DownloadTask>>(emptyList()) }
    var currentPlayingId by remember { mutableStateOf<String?>(null) }
    var isPlayAllMode by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var isPlayerMuted by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var currentQueueIndex by remember { mutableIntStateOf(0) }

    // ExoPlayer instance
    val exoPlayer = remember {
        ExoPlayer.Builder(context)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
    }

    // Listen to ExoPlayer state changes & sync dismissible background notification
    DisposableEffect(exoPlayer) {
        val control = object : com.brow.browser.media.BackgroundPlaybackControl {
            override val title: String
                get() = activeQueue.firstOrNull { it.id == currentPlayingId }?.title?.ifBlank { "Video Studio" }
                    ?: "Video Studio"
            override val subtitle: String
                get() = "Video Studio · Swipe away to stop"
            override val isPlaying: Boolean
                get() = exoPlayer.isPlaying
            override fun play() { exoPlayer.play() }
            override fun pause() { exoPlayer.pause() }
            override fun stop() {
                exoPlayer.pause()
                exoPlayer.stop()
            }
        }
        com.brow.browser.media.MediaPlaybackController.studioControl = control

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                com.brow.browser.media.MediaPlaybackController.syncNotification(context)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentQueueIndex = exoPlayer.currentMediaItemIndex
                val id = mediaItem?.mediaId
                if (!id.isNullOrBlank()) {
                    currentPlayingId = id
                }
                com.brow.browser.media.MediaPlaybackController.syncNotification(context)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val d = exoPlayer.duration
                if (d > 0L) durationMs = d
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            if (com.brow.browser.media.MediaPlaybackController.studioControl === control) {
                com.brow.browser.media.MediaPlaybackController.studioControl = null
                com.brow.browser.media.MediaPlaybackController.syncNotification(context)
            }
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Poll player progress smoothly
    LaunchedEffect(exoPlayer) {
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            val d = exoPlayer.duration
            if (d > 0L) durationMs = d
            delay(200L)
        }
    }

    // Always build MediaItems with trim clipping applied so trims are ALWAYS previewed accurately!
    fun playQueue(
        queue: List<DownloadTask>,
        startIndex: Int,
        autoPlay: Boolean,
        playAll: Boolean
    ) {
        val valid = queue.filter { !it.savedUri.isNullOrBlank() }
        if (valid.isEmpty()) return
        val clampedIdx = startIndex.coerceIn(0, valid.lastIndex)
        activeQueue = valid
        isPlayAllMode = playAll
        currentQueueIndex = clampedIdx
        currentPlayingId = valid[clampedIdx].id
        val items = valid.map { task ->
            val uri = Uri.parse(task.savedUri!!)
            PlaylistExporter.buildClippedMediaItem(uri, task)
                .buildUpon()
                .setMediaId(task.id)
                .build()
        }
        exoPlayer.setMediaItems(items, clampedIdx, 0L)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = autoPlay
    }

    fun randomizeOrder() {
        customOrderIds = emptyList()
        sortMode = PlaylistSortMode.RANDOM
        randomSeed = (randomSeed * 31 + 7) xor (System.currentTimeMillis().toInt())
    }

    fun openPlaylist(scope: String, autoPlayAll: Boolean = false, openExport: Boolean = false, clipId: String? = null) {
        if (scope != SCOPE_ALL) lastOpenedPlaylist = scope
        activeScope = scope
        pendingAutoPlayAll = autoPlayAll
        pendingInitialClipId = clipId
        if (openExport) showExportSheet = true
    }

    // Pause playback when returning to the Home grid
    LaunchedEffect(activeScope) {
        if (activeScope == null) {
            exoPlayer.pause()
            isPlayerFullscreen = false
            showExportSheet = false
            previewCropEnabled = false
        }
    }

    // Keep ExoPlayer audio synchronized with per-clip muteInExport + global player mute
    val liveCurrentTask = remember(allPlayable, currentPlayingId) {
        allPlayable.firstOrNull { it.id == currentPlayingId }
    }
    LaunchedEffect(liveCurrentTask?.id, liveCurrentTask?.muteInExport, isPlayerMuted) {
        val shouldMute = isPlayerMuted || (liveCurrentTask?.muteInExport == true)
        exoPlayer.volume = if (shouldMute) 0f else 1f
    }

    // Auto-load queue when entering a playlist or handling Play All / clip jump from Home
    LaunchedEffect(activeScope, orderedClips) {
        if (activeScope == null || orderedClips.isEmpty()) return@LaunchedEffect
        val targetClipId = pendingInitialClipId
        if (pendingAutoPlayAll) {
            pendingAutoPlayAll = false
            pendingInitialClipId = null
            playQueue(orderedClips, startIndex = 0, autoPlay = true, playAll = true)
        } else if (targetClipId != null) {
            pendingInitialClipId = null
            val idx = orderedClips.indexOfFirst { it.id == targetClipId }.coerceAtLeast(0)
            playQueue(orderedClips, startIndex = idx, autoPlay = true, playAll = false)
        } else if (currentPlayingId == null || orderedClips.none { it.id == currentPlayingId }) {
            playQueue(orderedClips, startIndex = 0, autoPlay = false, playAll = false)
        }
    }

    // If the currently playing clip's trim bounds change, immediately reload it so the new trim takes effect live!
    LaunchedEffect(liveCurrentTask?.id, liveCurrentTask?.trimStartMs, liveCurrentTask?.trimEndMs) {
        val task = liveCurrentTask ?: return@LaunchedEffect
        if (activeScope == null || activeQueue.isEmpty()) return@LaunchedEffect
        val oldInQueue = activeQueue.firstOrNull { it.id == task.id } ?: return@LaunchedEffect
        if (oldInQueue.trimStartMs != task.trimStartMs || oldInQueue.trimEndMs != task.trimEndMs) {
            val updatedQueue = activeQueue.map { if (it.id == task.id) task else it }
            val idx = updatedQueue.indexOfFirst { it.id == task.id }.coerceAtLeast(0)
            playQueue(updatedQueue, startIndex = idx, autoPlay = isPlaying, playAll = isPlayAllMode)
        }
    }

    BackHandler {
        when {
            isPlayerFullscreen -> isPlayerFullscreen = false
            showExportSheet -> showExportSheet = false
            activeScope != null -> activeScope = null
            else -> onClose()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        if (activeScope == null) {
            // ════════════════════════════════════════════════════════════════
            // SCREEN 1: STUDIO HOME ("Refresh My Brain" + Playlist Grid)
            // ════════════════════════════════════════════════════════════════
            StudioHomeScreen(
                downloads = downloads,
                allPlayable = allPlayable,
                playlists = playlists,
                lastOpenedPlaylist = lastOpenedPlaylist,
                exportState = exportState,
                onOpenPlaylist = { scope -> openPlaylist(scope) },
                onPlayAllPlaylist = { scope -> openPlaylist(scope, autoPlayAll = true) },
                onExportPlaylist = { scope -> openPlaylist(scope, openExport = true) },
                onOpenClip = { task ->
                    val scope = task.playlistName?.takeIf { it.isNotBlank() } ?: SCOPE_ALL
                    openPlaylist(scope, clipId = task.id)
                },
                onCreatePlaylistClick = {
                    newPlaylistName = ""
                    showCreatePlaylistDialog = true
                },
                onCancelExport = onCancelPlaylistExport,
                onDismissExport = onDismissPlaylistExport,
                onClose = onClose
            )
        } else {
            // ════════════════════════════════════════════════════════════════
            // SCREEN 2: PLAYLIST WORKBENCH (Trim-Aware Player + Fast Clip List)
            // ════════════════════════════════════════════════════════════════
            val scopeName = if (activeScope == SCOPE_ALL) "All Videos" else activeScope!!
            val totalTrimmedMs = remember(orderedClips) {
                orderedClips.sumOf { it.effectiveExportDurationMs() }
            }
            val config = LocalConfiguration.current
            val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.screenWidthDp >= 640
            val portraitPlayerHeight = (config.screenHeightDp * 0.30f).dp.coerceIn(190.dp, 260.dp)

            val playerBlock: @Composable (Modifier) -> Unit = { mod ->
                StudioPlayerStage(
                    exoPlayer = exoPlayer,
                    currentTask = liveCurrentTask,
                    hasClips = orderedClips.isNotEmpty(),
                    isPlaying = isPlaying,
                    isPlayAllMode = isPlayAllMode,
                    queueIndex = currentQueueIndex,
                    queueSize = activeQueue.size,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    isPlayerMuted = isPlayerMuted,
                    previewCropEnabled = previewCropEnabled,
                    chosenAspect = chosenAspect,
                    isFullscreen = isPlayerFullscreen,
                    onTogglePlayPause = {
                        if (exoPlayer.isPlaying) {
                            exoPlayer.pause()
                        } else if (exoPlayer.mediaItemCount == 0 && orderedClips.isNotEmpty()) {
                            playQueue(orderedClips, 0, autoPlay = true, playAll = false)
                        } else {
                            exoPlayer.play()
                        }
                    },
                    onPlayAll = {
                        if (orderedClips.isNotEmpty()) {
                            playQueue(orderedClips, startIndex = 0, autoPlay = true, playAll = true)
                        }
                    },
                    onPrev = {
                        if (exoPlayer.hasPreviousMediaItem()) exoPlayer.seekToPreviousMediaItem()
                        else exoPlayer.seekTo(0L)
                    },
                    onNext = {
                        if (exoPlayer.hasNextMediaItem()) exoPlayer.seekToNextMediaItem()
                    },
                    onSeek = { targetMs -> exoPlayer.seekTo(targetMs) },
                    onToggleMute = { isPlayerMuted = !isPlayerMuted },
                    onToggleCrop = { previewCropEnabled = !previewCropEnabled },
                    onToggleFullscreen = { isPlayerFullscreen = !isPlayerFullscreen },
                    modifier = mod
                )
            }

            val clipListBlock: @Composable (Modifier) -> Unit = { mod ->
                Column(modifier = mod) {
                    if (exportState != null) {
                        StudioExportProgressBanner(
                            state = exportState,
                            onCancel = onCancelPlaylistExport,
                            onDismiss = onDismissPlaylistExport,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    // Slim single-row Sort + Select bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LazyRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val quickModes = listOf(
                                PlaylistSortMode.NEWEST,
                                PlaylistSortMode.RANDOM,
                                PlaylistSortMode.LENGTH,
                                PlaylistSortMode.SIZE,
                                PlaylistSortMode.NAME,
                                PlaylistSortMode.SIMILARITY
                            )
                            items(quickModes) { mode ->
                                val isSel = sortMode == mode
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (isSel) TextPrimary else SurfaceElevated)
                                        .border(1.dp, if (isSel) TextPrimary else SurfaceBorder, CircleShape)
                                        .clickable {
                                            customOrderIds = emptyList()
                                            if (mode == PlaylistSortMode.RANDOM) {
                                                randomizeOrder()
                                            } else if (sortMode == mode) {
                                                sortAscending = !sortAscending
                                            } else {
                                                sortMode = mode
                                                sortAscending = (mode == PlaylistSortMode.NAME)
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (mode == PlaylistSortMode.RANDOM) {
                                            Icon(
                                                imageVector = Icons.Default.Casino,
                                                contentDescription = null,
                                                tint = if (isSel) BgObsidian else AccentGreen,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                        Text(
                                            text = if (isSel && mode != PlaylistSortMode.RANDOM && mode != PlaylistSortMode.SIMILARITY) {
                                                "${mode.label} ${if (sortAscending) "↑" else "↓"}"
                                            } else {
                                                mode.label
                                            },
                                            color = if (isSel) BgObsidian else TextSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }

                        // Select toggle for batch move
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selectionMode) AccentPrimary.copy(alpha = 0.2f) else SurfaceElevated)
                                .border(
                                    1.dp,
                                    if (selectionMode) AccentPrimary else SurfaceBorder,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    selectionMode = !selectionMode
                                    if (!selectionMode) selectedTaskIds = emptySet()
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = if (selectionMode) "Done (${selectedTaskIds.size})" else "Select",
                                color = if (selectionMode) AccentPrimary else TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (activeScope != SCOPE_ALL && orderedClips.isNotEmpty()) {
                            IconButton(
                                onClick = { archivePlaylistPrompt = activeScope },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Archive,
                                    contentDescription = "Archive playlist",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }

                    // Batch action bar when selecting clips (All/None, Edit, Move, Export)
                    if (selectionMode && orderedClips.isNotEmpty()) {
                        val allSelected = selectedTaskIds.size == orderedClips.size && orderedClips.isNotEmpty()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .padding(bottom = 6.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceElevated)
                                .border(1.dp, AccentPrimary.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${selectedTaskIds.size} selected",
                                    color = TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                TextButton(
                                    onClick = {
                                        selectedTaskIds = if (allSelected) {
                                            emptySet()
                                        } else {
                                            orderedClips.map { it.id }.toSet()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                ) {
                                    Text(
                                        text = if (allSelected) "None" else "All",
                                        color = TextSecondary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                TextButton(
                                    onClick = { showBatchEditDialog = true },
                                    enabled = selectedTaskIds.isNotEmpty(),
                                    contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp)
                                ) {
                                    Icon(Icons.Default.Tune, null, tint = AccentPrimary, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Edit", color = AccentPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                TextButton(
                                    onClick = { showMoveDialog = true },
                                    enabled = selectedTaskIds.isNotEmpty(),
                                    contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp)
                                ) {
                                    Icon(Icons.Default.DriveFileMove, null, tint = TextPrimary, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Move", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                TextButton(
                                    onClick = { showExportSheet = true },
                                    enabled = selectedTaskIds.isNotEmpty(),
                                    contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp)
                                ) {
                                    Icon(Icons.Default.MovieCreation, null, tint = AccentGreen, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Export", color = AccentGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Clean, fast clip list
                    if (orderedClips.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No completed videos in this playlist yet.",
                                color = TextSecondary,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(orderedClips, key = { _, t -> t.id }) { idx, task ->
                                val isCurrent = task.id == currentPlayingId
                                val isSel = task.id in selectedTaskIds
                                StudioClipCard(
                                    index = idx + 1,
                                    task = task,
                                    isPlayingNow = isCurrent,
                                    similarityTag = similarityTags[task.id],
                                    selectionMode = selectionMode,
                                    isSelected = isSel,
                                    canMoveUp = idx > 0,
                                    canMoveDown = idx < orderedClips.lastIndex,
                                    onClick = {
                                        if (selectionMode) {
                                            selectedTaskIds = if (isSel) selectedTaskIds - task.id else selectedTaskIds + task.id
                                        } else {
                                            playQueue(orderedClips, startIndex = idx, autoPlay = true, playAll = false)
                                        }
                                    },
                                    onLongClick = {
                                        if (!selectionMode) selectionMode = true
                                        selectedTaskIds = selectedTaskIds + task.id
                                    },
                                    onToggleMute = {
                                        onUpdateTaskExportMetadata(
                                            task.id,
                                            !task.muteInExport,
                                            task.trimStartMs,
                                            task.trimEndMs,
                                            task.normalizedRotationDegrees
                                        )
                                    },
                                    onOpenTrim = { editExportMetaTaskId = task.id },
                                    onRotate = {
                                        onUpdateTaskExportMetadata(
                                            task.id,
                                            task.muteInExport,
                                            task.trimStartMs,
                                            task.trimEndMs,
                                            DownloadTask.nextClockwiseRotation(task.rotationDegrees)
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
                                    onArchive = { archiveVideoPrompt = task }
                                )
                            }
                        }
                    }
                }
            }

            Column(modifier = Modifier.fillMaxSize()) {
                // Minimal Workbench Top Bar
                if (!isPlayerFullscreen) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfaceSlate)
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = { activeScope = null },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to playlists",
                                tint = TextPrimary
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = scopeName,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${orderedClips.size} clip${if (orderedClips.size == 1) "" else "s"}" +
                                    if (totalTrimmedMs > 0L) " · ${formatPlaylistDuration(totalTrimmedMs)}" else "",
                                color = TextSecondary,
                                fontSize = 11.5.sp,
                                maxLines = 1
                            )
                        }

                        // Quick Dice Shuffle button right in the header!
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (sortMode == PlaylistSortMode.RANDOM) AccentGreen.copy(alpha = 0.2f)
                                    else SurfaceElevated
                                )
                                .border(
                                    1.dp,
                                    if (sortMode == PlaylistSortMode.RANDOM) AccentGreen else SurfaceBorder,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { randomizeOrder() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Casino,
                                contentDescription = "Randomize order",
                                tint = if (sortMode == PlaylistSortMode.RANDOM) AccentGreen else TextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Primary Export button
                        Button(
                            onClick = { showExportSheet = true },
                            enabled = orderedClips.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AccentGreen,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Icon(Icons.Default.MovieCreation, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Export", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        }
                    }
                    HorizontalDivider(color = SurfaceBorder)
                }

                if (isPlayerFullscreen) {
                    playerBlock(Modifier.fillMaxSize())
                } else if (isLandscape) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        playerBlock(Modifier.weight(0.52f).fillMaxHeight())
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(SurfaceBorder)
                        )
                        clipListBlock(Modifier.weight(0.48f).fillMaxHeight())
                    }
                } else {
                    playerBlock(Modifier.fillMaxWidth().height(portraitPlayerHeight))
                    HorizontalDivider(color = SurfaceBorder)
                    clipListBlock(Modifier.fillMaxWidth().weight(1f))
                }
            }

            // ════════════════════════════════════════════════════════════════
            // STREAMLINED EXPORT BOTTOM SHEET (with Dice Shuffle & Preview Output)
            // ════════════════════════════════════════════════════════════════
            if (showExportSheet) {
                val exportSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                val exportDurationMs = remember(exportQueue) {
                    exportQueue.sumOf { it.effectiveExportDurationMs() }
                }
                val hasAnyAudio = remember(exportQueue) {
                    exportQueue.any { !it.muteInExport && it.hasAudio != false }
                }
                val (outW, outH) = remember(chosenAspect, chosenQuality) {
                    PlaylistExporter.computeDimensions(chosenAspect, chosenQuality)
                }
                val estBytes = remember(exportDurationMs, chosenQuality, chosenTier, hasAnyAudio) {
                    PlaylistExporter.estimateSizeBytes(exportDurationMs, chosenQuality, chosenTier, hasAnyAudio)
                }

                ModalBottomSheet(
                    onDismissRequest = { showExportSheet = false },
                    sheetState = exportSheetState,
                    containerColor = SurfaceSlate,
                    scrimColor = Color.Black.copy(alpha = 0.65f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Header + live estimate summary
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Export \"$scopeName\"",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${exportQueue.size} clips · ${formatPlaylistDuration(exportDurationMs)} · ${outW}×${outH} · ~${formatBytesCompact(estBytes)}",
                                    color = AccentGreen,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            IconButton(
                                onClick = { showExportSheet = false },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Close, "Close", tint = TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }

                        // Clip Order & Big Dice Randomize Row
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Clip Order",
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                // Big tactile Dice Randomize button!
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(AccentGreen.copy(alpha = 0.16f))
                                        .border(1.dp, AccentGreen.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                                        .clickable { randomizeOrder() }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Casino,
                                        contentDescription = "Randomize clip order",
                                        tint = AccentGreen,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Randomize",
                                        color = AccentGreen,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // Quick sort pills inside Export sheet
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val exportSortModes = listOf(
                                    PlaylistSortMode.NEWEST,
                                    PlaylistSortMode.RANDOM,
                                    PlaylistSortMode.LENGTH,
                                    PlaylistSortMode.SIZE,
                                    PlaylistSortMode.NAME,
                                    PlaylistSortMode.SIMILARITY
                                )
                                items(exportSortModes) { mode ->
                                    val isSel = sortMode == mode
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (isSel) TextPrimary else SurfaceElevated)
                                            .border(1.dp, if (isSel) TextPrimary else SurfaceBorder, CircleShape)
                                            .clickable {
                                                customOrderIds = emptyList()
                                                if (mode == PlaylistSortMode.RANDOM) {
                                                    randomizeOrder()
                                                } else if (sortMode == mode) {
                                                    sortAscending = !sortAscending
                                                } else {
                                                    sortMode = mode
                                                    sortAscending = (mode == PlaylistSortMode.NAME)
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = if (isSel && mode != PlaylistSortMode.RANDOM && mode != PlaylistSortMode.SIMILARITY) {
                                                "${mode.label} ${if (sortAscending) "↑" else "↓"}"
                                            } else mode.label,
                                            color = if (isSel) BgObsidian else TextSecondary,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }

                            // Mini visual thumbnail strip of the exact export order
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                itemsIndexed(exportQueue, key = { _, t -> "exp_${t.id}" }) { idx, clip ->
                                    val clipRot = clip.normalizedRotationDegrees
                                    val isQuarterTurn = clipRot == 90 || clipRot == 270
                                    Box(
                                        modifier = Modifier
                                            .width(70.dp)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(SurfaceElevated)
                                            .border(1.dp, SurfaceBorder, RoundedCornerShape(8.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        PlaylistCoverThumbnail(
                                            thumbnailUrl = clip.thumbnailUrl,
                                            localVideoUri = clip.savedUri,
                                            modifier = Modifier
                                                .requiredSize(
                                                    width = if (isQuarterTurn) 48.dp else 70.dp,
                                                    height = if (isQuarterTurn) 70.dp else 48.dp
                                                )
                                                .graphicsLayer {
                                                    rotationZ = clipRot.toFloat()
                                                }
                                        )
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(3.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(Color.Black.copy(alpha = 0.72f))
                                                .padding(horizontal = 4.dp, vertical = 1.dp)
                                        ) {
                                            Text(
                                                text = "${idx + 1}",
                                                color = Color.White,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        if (clip.hasExportEdits) {
                                            Row(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(3.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(Color.Black.copy(alpha = 0.72f))
                                                    .padding(horizontal = 3.dp, vertical = 1.dp),
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                if (clip.muteInExport) {
                                                    Icon(
                                                        Icons.AutoMirrored.Filled.VolumeOff,
                                                        null,
                                                        tint = AccentRed,
                                                        modifier = Modifier.size(10.dp)
                                                    )
                                                }
                                                if (clip.trimStartMs > 0L || clip.trimEndMs > 0L) {
                                                    Icon(
                                                        Icons.Default.ContentCut,
                                                        null,
                                                        tint = AccentGreen,
                                                        modifier = Modifier.size(10.dp)
                                                    )
                                                }
                                                if (clip.normalizedRotationDegrees != 0) {
                                                    Icon(
                                                        Icons.Default.RotateRight,
                                                        null,
                                                        tint = AccentPrimary,
                                                        modifier = Modifier.size(10.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Aspect Ratio Presets
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Aspect Ratio (Cropped to fit)", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(ExportAspectRatio.entries) { ratio ->
                                    val isSel = ratio == chosenAspect
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isSel) TextPrimary else SurfaceElevated)
                                            .border(1.dp, if (isSel) TextPrimary else SurfaceBorder, RoundedCornerShape(10.dp))
                                            .clickable {
                                                userPickedAspect = true
                                                chosenAspect = ratio
                                            }
                                            .padding(horizontal = 12.dp, vertical = 7.dp)
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = ratio.label,
                                                color = if (isSel) BgObsidian else TextPrimary,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = ratio.subtitle,
                                                color = if (isSel) BgObsidian.copy(alpha = 0.75f) else TextTertiary,
                                                fontSize = 9.5.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Quality & Bitrate Row
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Quality & Size", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ExportQuality.entries.forEach { q ->
                                    val isSel = q == chosenQuality
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(if (isSel) AccentPrimary.copy(alpha = 0.2f) else SurfaceElevated)
                                            .border(1.dp, if (isSel) AccentPrimary else SurfaceBorder, RoundedCornerShape(9.dp))
                                            .clickable { chosenQuality = q }
                                            .padding(vertical = 7.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = q.label,
                                            color = if (isSel) AccentPrimary else TextPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ExportBitrateTier.entries.forEach { tier ->
                                    val isSel = tier == chosenTier
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(if (isSel) TextPrimary else SurfaceElevated)
                                            .border(1.dp, if (isSel) TextPrimary else SurfaceBorder, RoundedCornerShape(9.dp))
                                            .clickable { chosenTier = tier }
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = tier.label,
                                            color = if (isSel) BgObsidian else TextSecondary,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }

                        // Bottom Action Row: Preview Output + Export Video
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    showExportSheet = false
                                    previewCropEnabled = true
                                    playQueue(exportQueue, startIndex = 0, autoPlay = true, playAll = true)
                                },
                                enabled = exportQueue.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SurfaceElevated,
                                    contentColor = TextPrimary
                                ),
                                border = BorderStroke(1.dp, AccentGreen.copy(alpha = 0.65f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, null, tint = AccentGreen, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Preview Output", color = AccentGreen, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }

                            Button(
                                onClick = {
                                    showExportSheet = false
                                    onStartPlaylistExport(scopeName, exportQueue, chosenAspect, chosenQuality, chosenTier)
                                },
                                enabled = exportQueue.isNotEmpty() && exportState?.isRunning != true,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AccentGreen,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Default.MovieCreation, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Export Video", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    // ── Dialogs ─────────────────────────────────────────────────────────────

    // Edit Trim / Mute / Rotate Dialog (shares phone-first touch-swipe timeline!)
    val editTask = editExportMetaTaskId?.let { id -> allPlayable.firstOrNull { it.id == id } }
    if (editTask != null) {
        ClipExportMetadataDialog(
            task = editTask,
            onSave = { mute, startMs, endMs, rotationDeg ->
                onUpdateTaskExportMetadata(editTask.id, mute, startMs, endMs, rotationDeg)
                editExportMetaTaskId = null
            },
            onDismiss = { editExportMetaTaskId = null }
        )
    }

    if (showBatchEditDialog && selectedTaskIds.isNotEmpty()) {
        BatchClipExportMetadataDialog(
            selectedCount = selectedTaskIds.size,
            onDismiss = { showBatchEditDialog = false },
            onApply = { mutePatch, trimStartPatch, trimEndPatch, rotationPatch ->
                onBatchUpdateExportMetadata(
                    selectedTaskIds,
                    mutePatch,
                    trimStartPatch,
                    trimEndPatch,
                    rotationPatch
                )
                showBatchEditDialog = false
                selectedTaskIds = emptySet()
                selectionMode = false
            }
        )
    }

    // Create Playlist Dialog
    if (showCreatePlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            containerColor = SurfaceSlate,
            title = { Text("New Playlist", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("Playlist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newPlaylistName.trim()
                        if (trimmed.isNotEmpty()) {
                            onCreatePlaylist(trimmed)
                            showCreatePlaylistDialog = false
                            openPlaylist(trimmed)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentGreen, contentColor = Color.White)
                ) {
                    Text("Create", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    // Batch Move Selected Videos Dialog
    if (showMoveDialog) {
        AlertDialog(
            onDismissRequest = { showMoveDialog = false },
            containerColor = SurfaceSlate,
            title = { Text("Move ${selectedTaskIds.size} Video(s)", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = moveNewPlaylistName,
                        onValueChange = { moveNewPlaylistName = it },
                        label = { Text("New playlist name...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val q = moveNewPlaylistName.trim()
                    if (q.isNotEmpty() && playlists.none { it.equals(q, ignoreCase = true) }) {
                        Button(
                            onClick = {
                                onCreatePlaylist(q)
                                onMoveTasksToPlaylist(selectedTaskIds, q)
                                selectedTaskIds = emptySet()
                                selectionMode = false
                                showMoveDialog = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = BgObsidian),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Create & Move to \"$q\"", fontWeight = FontWeight.Bold)
                        }
                    }
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.heightIn(max = 220.dp)
                    ) {
                        items(playlists) { pl ->
                            Button(
                                onClick = {
                                    onMoveTasksToPlaylist(selectedTaskIds, pl)
                                    selectedTaskIds = emptySet()
                                    selectionMode = false
                                    showMoveDialog = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(pl, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showMoveDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    // Archive Single Video Prompt
    if (archiveVideoPrompt != null) {
        val target = archiveVideoPrompt!!
        AlertDialog(
            onDismissRequest = { archiveVideoPrompt = null },
            containerColor = SurfaceSlate,
            title = { Text("Archive Video", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Save \"${target.title}\" (thumbnail, title & link) to your Archive in Settings?",
                    color = TextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        onArchiveVideo(target, false)
                        archiveVideoPrompt = null
                    }) {
                        Text("Keep file", color = TextPrimary)
                    }
                    Button(
                        onClick = {
                            onArchiveVideo(target, true)
                            archiveVideoPrompt = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentRed, contentColor = Color.White)
                    ) {
                        Text("Archive & Delete", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { archiveVideoPrompt = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    // Archive Playlist Prompt
    if (archivePlaylistPrompt != null) {
        val plName = archivePlaylistPrompt!!
        AlertDialog(
            onDismissRequest = { archivePlaylistPrompt = null },
            containerColor = SurfaceSlate,
            title = { Text("Archive \"$plName\"", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Save all thumbnails, titles & source links from \"$plName\" to your Archive?",
                    color = TextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        onArchivePlaylist(plName, false)
                        archivePlaylistPrompt = null
                    }) {
                        Text("Keep files", color = TextPrimary)
                    }
                    Button(
                        onClick = {
                            onArchivePlaylist(plName, true)
                            archivePlaylistPrompt = null
                            activeScope = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentRed, contentColor = Color.White)
                    ) {
                        Text("Archive & Delete", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { archivePlaylistPrompt = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

// ════════════════════════════════════════════════════════════════════════════
// SCREEN 1: STUDIO HOME (Continue Working + Recent Clips + Playlist Grid)
// ════════════════════════════════════════════════════════════════════════════

@Composable
private fun StudioHomeScreen(
    downloads: List<DownloadTask>,
    allPlayable: List<DownloadTask>,
    playlists: List<String>,
    lastOpenedPlaylist: String?,
    exportState: PlaylistExportState?,
    onOpenPlaylist: (String) -> Unit,
    onPlayAllPlaylist: (String) -> Unit,
    onExportPlaylist: (String) -> Unit,
    onOpenClip: (DownloadTask) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onCancelExport: () -> Unit,
    onDismissExport: () -> Unit,
    onClose: () -> Unit
) {
    // Most recently worked-on playlist: prefer explicitly opened, else the playlist of the newest added clip
    val continuePlaylistName = remember(lastOpenedPlaylist, downloads, playlists) {
        lastOpenedPlaylist?.takeIf { pl -> playlists.any { it.equals(pl, ignoreCase = true) } }
            ?: downloads.firstOrNull { !it.playlistName.isNullOrBlank() }?.playlistName
            ?: playlists.firstOrNull()
    }
    val recentClips = remember(allPlayable) { allPlayable.take(8) }
    val uncategorizedCount = remember(allPlayable) {
        allPlayable.count { it.playlistName.isNullOrBlank() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Clean Studio Home Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceSlate)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to browser", tint = TextPrimary)
            }
            Icon(
                imageVector = Icons.Default.Theaters,
                contentDescription = null,
                tint = AccentGreen,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Video Studio",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Text(
                    text = "${playlists.size} playlist${if (playlists.size == 1) "" else "s"} · ${allPlayable.size} video${if (allPlayable.size == 1) "" else "s"}",
                    color = TextSecondary,
                    fontSize = 11.5.sp
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceElevated)
                    .border(1.dp, SurfaceBorder, RoundedCornerShape(10.dp))
                    .clickable(onClick = onCreatePlaylistClick)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Default.Add, null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                    Text("New", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        HorizontalDivider(color = SurfaceBorder)

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 152.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Active Export Progress Banner
            if (exportState != null) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "export_banner") {
                    StudioExportProgressBanner(
                        state = exportState,
                        onCancel = onCancelExport,
                        onDismiss = onDismissExport
                    )
                }
            }

            // "Continue Where You Left Off" Hero Card (refreshes your brain!)
            if (!continuePlaylistName.isNullOrBlank()) {
                val plTasks = allPlayable.filter { it.playlistName.equals(continuePlaylistName, ignoreCase = true) }
                val activeDownloads = downloads.count {
                    it.playlistName.equals(continuePlaylistName, ignoreCase = true) &&
                        (it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.MUXING)
                }
                val trimmedMs = plTasks.sumOf { it.effectiveExportDurationMs() }
                val editedCount = plTasks.count { it.hasExportEdits }
                val cover = plTasks.firstOrNull()

                item(span = { GridItemSpan(maxLineSpan) }, key = "continue_card") {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceSlate),
                        border = BorderStroke(1.dp, AccentGreen.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenPlaylist(continuePlaylistName) }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(96.dp)
                                        .height(64.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SurfaceElevated)
                                ) {
                                    PlaylistCoverThumbnail(
                                        thumbnailUrl = cover?.thumbnailUrl,
                                        localVideoUri = cover?.savedUri,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "CONTINUE WORKING ON",
                                        color = AccentGreen,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp
                                    )
                                    Text(
                                        text = continuePlaylistName,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append("${plTasks.size} clip${if (plTasks.size == 1) "" else "s"}")
                                            if (trimmedMs > 0L) append(" · ${formatPlaylistDuration(trimmedMs)}")
                                            if (editedCount > 0) append(" · $editedCount edited")
                                            if (activeDownloads > 0) append(" · $activeDownloads↓")
                                        },
                                        color = TextSecondary,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onPlayAllPlaylist(continuePlaylistName) },
                                    enabled = plTasks.isNotEmpty(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AccentGreen,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                ) {
                                    Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Play All", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                                Button(
                                    onClick = { onOpenPlaylist(continuePlaylistName) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SurfaceElevated,
                                        contentColor = TextPrimary
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                ) {
                                    Text("Open", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                }
                                Button(
                                    onClick = { onExportPlaylist(continuePlaylistName) },
                                    enabled = plTasks.isNotEmpty(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SurfaceElevated,
                                        contentColor = AccentPrimary
                                    ),
                                    border = BorderStroke(1.dp, AccentPrimary.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                ) {
                                    Icon(Icons.Default.MovieCreation, null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Export", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }

            // "Recently Added Clips" Strip (instant mental refresh of what you were collecting!)
            if (recentClips.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "recent_clips_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Recently Added",
                            color = TextSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(recentClips, key = { "recent_${it.id}" }) { clip ->
                                Box(
                                    modifier = Modifier
                                        .width(120.dp)
                                        .height(78.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(SurfaceElevated)
                                        .border(1.dp, SurfaceBorder, RoundedCornerShape(12.dp))
                                        .clickable { onOpenClip(clip) }
                                ) {
                                    PlaylistCoverThumbnail(
                                        thumbnailUrl = clip.thumbnailUrl,
                                        localVideoUri = clip.savedUri,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(34.dp)
                                            .align(Alignment.BottomCenter)
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))
                                                )
                                            )
                                    )
                                    if (!clip.playlistName.isNullOrBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(4.dp)
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(Color.Black.copy(alpha = 0.68f))
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        ) {
                                            Text(
                                                text = clip.playlistName,
                                                color = Color.White,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Text(
                                        text = clip.title,
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(horizontal = 6.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Playlists Grid Header
            item(span = { GridItemSpan(maxLineSpan) }, key = "playlists_header") {
                Text(
                    text = if (playlists.isEmpty()) "Playlists" else "Choose a Playlist (${playlists.size})",
                    color = TextSecondary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (playlists.isEmpty() && allPlayable.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "empty_studio") {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                        border = BorderStroke(1.dp, SurfaceBorder),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Theaters, null, tint = TextTertiary, modifier = Modifier.size(36.dp))
                            Text("No playlists yet", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(
                                text = "Long-press any video while browsing and tap Add to playlist to start building a collection.",
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            } else {
                // 2-Column Thumbnail Grid of Playlists (cover = first video in playlist)
                gridItems(playlists, key = { "studio_pl_$it" }) { plName ->
                    val plTasks = downloads.filter { it.playlistName.equals(plName, ignoreCase = true) }
                    val completed = plTasks.filter { it.status == DownloadStatus.COMPLETED && !it.savedUri.isNullOrBlank() }
                    val activeCount = plTasks.count {
                        it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.MUXING
                    }
                    val trimmedDurationMs = completed.sumOf { it.effectiveExportDurationMs() }
                    val cover = completed.firstOrNull() ?: plTasks.firstOrNull()

                    PlaylistGridCard(
                        playlistName = plName,
                        firstVideo = cover,
                        videoCount = completed.size,
                        activeCount = activeCount,
                        totalDurationMs = trimmedDurationMs,
                        onClick = { onOpenPlaylist(plName) }
                    )
                }

                // "All Videos" tile if user has uncategorized or multiple videos
                if (allPlayable.isNotEmpty() && (uncategorizedCount > 0 || playlists.isEmpty())) {
                    item(key = "studio_all_videos") {
                        PlaylistGridCard(
                            playlistName = "All Videos",
                            firstVideo = allPlayable.firstOrNull(),
                            videoCount = allPlayable.size,
                            totalDurationMs = allPlayable.sumOf { it.effectiveExportDurationMs() },
                            onClick = { onOpenPlaylist(SCOPE_ALL) }
                        )
                    }
                }
            }
        }
    }
}

// ════════════════════════════════════════════════════════════════════════════
// TRIM-AWARE LIVE PREVIEW PLAYER STAGE
// ════════════════════════════════════════════════════════════════════════════

@OptIn(UnstableApi::class)
@Composable
private fun StudioPlayerStage(
    exoPlayer: ExoPlayer,
    currentTask: DownloadTask?,
    hasClips: Boolean,
    isPlaying: Boolean,
    isPlayAllMode: Boolean,
    queueIndex: Int,
    queueSize: Int,
    positionMs: Long,
    durationMs: Long,
    isPlayerMuted: Boolean,
    previewCropEnabled: Boolean,
    chosenAspect: ExportAspectRatio,
    isFullscreen: Boolean,
    onTogglePlayPause: () -> Unit,
    onPlayAll: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleMute: () -> Unit,
    onToggleCrop: () -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.background(Color.Black)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (!hasClips) {
                Text("No playable videos", color = TextSecondary, fontSize = 13.sp)
            } else {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    val containerRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else 1.77f
                    val targetRatio = chosenAspect.ratioW.toFloat() / chosenAspect.ratioH.toFloat()
                    val frameMod = if (previewCropEnabled) {
                        val fitted = if (targetRatio > containerRatio) {
                            Modifier.fillMaxWidth().aspectRatio(targetRatio)
                        } else {
                            Modifier.fillMaxHeight().aspectRatio(targetRatio)
                        }
                        fitted.border(1.5.dp, AccentGreen)
                    } else {
                        Modifier.fillMaxSize()
                    }

                    val rotationDeg = currentTask?.normalizedRotationDegrees ?: 0
                    BoxWithConstraints(
                        modifier = frameMod.clipToBounds(),
                        contentAlignment = Alignment.Center
                    ) {
                        val isQuarterTurn = rotationDeg == 90 || rotationDeg == 270
                        val playerW = if (isQuarterTurn) maxHeight else maxWidth
                        val playerH = if (isQuarterTurn) maxWidth else maxHeight
                        AndroidView(
                            factory = { ctx ->
                                (LayoutInflater.from(ctx).inflate(R.layout.studio_player_view, null, false) as PlayerView).apply {
                                    player = exoPlayer
                                    useController = false
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                }
                            },
                            update = { view ->
                                view.resizeMode = if (previewCropEnabled) {
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                } else {
                                    AspectRatioFrameLayout.RESIZE_MODE_FIT
                                }
                            },
                            modifier = Modifier
                                .requiredSize(width = playerW, height = playerH)
                                .graphicsLayer {
                                    rotationZ = rotationDeg.toFloat()
                                }
                        )
                    }
                }

                // Top-start live status badges (Play All progress, Trimmed, Muted, Rotated)
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isPlayAllMode && queueSize > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(AccentGreen.copy(alpha = 0.88f))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "PREVIEW ${queueIndex + 1}/$queueSize",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (currentTask != null && (currentTask.trimStartMs > 0L || currentTask.trimEndMs > 0L)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.Black.copy(alpha = 0.72f))
                                .border(1.dp, AccentGreen.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = buildString {
                                    if (currentTask.trimStartMs > 0L) append("+${DownloadTask.formatTrimSeconds(currentTask.trimStartMs)}")
                                    if (currentTask.trimStartMs > 0L && currentTask.trimEndMs > 0L) append(" / ")
                                    if (currentTask.trimEndMs > 0L) append("-${DownloadTask.formatTrimSeconds(currentTask.trimEndMs)}")
                                },
                                color = AccentGreen,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (currentTask?.muteInExport == true) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(AccentRed.copy(alpha = 0.85f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text("MUTED", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    val activeRot = currentTask?.normalizedRotationDegrees ?: 0
                    if (activeRot != 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(AccentPrimary.copy(alpha = 0.88f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text("↻ ${activeRot}°", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Top-end Crop Preview + Fullscreen controls
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(
                                if (previewCropEnabled) AccentGreen.copy(alpha = 0.88f)
                                else Color.Black.copy(alpha = 0.62f)
                            )
                            .clickable(onClick = onToggleCrop)
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Icon(Icons.Default.Crop, "Crop preview", tint = Color.White, modifier = Modifier.size(13.dp))
                            Text(
                                text = if (previewCropEnabled) chosenAspect.label else "Fit",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.62f))
                            .clickable(onClick = onToggleFullscreen),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isFullscreen) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull,
                            contentDescription = "Fullscreen",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        // Compact Transport Bar with prominent Play All button
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceSlate)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            val safeDur = durationMs.coerceAtLeast(1L)
            val safePos = positionMs.coerceIn(0L, safeDur)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = formatClockTime(safePos),
                    color = TextSecondary,
                    fontSize = 10.5.sp
                )
                Slider(
                    value = safePos.toFloat(),
                    onValueChange = { onSeek(it.toLong()) },
                    valueRange = 0f..safeDur.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = AccentGreen,
                        activeTrackColor = AccentGreen,
                        inactiveTrackColor = SurfaceBorder
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp)
                )
                Text(
                    text = formatClockTime(durationMs),
                    color = TextSecondary,
                    fontSize = 10.5.sp
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Prominent Play All pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isPlayAllMode && isPlaying) AccentGreen else AccentGreen.copy(alpha = 0.16f))
                        .border(1.dp, AccentGreen.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                        .clickable(enabled = hasClips, onClick = onPlayAll)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play All",
                        tint = if (isPlayAllMode && isPlaying) Color.White else AccentGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Play All",
                        color = if (isPlayAllMode && isPlaying) Color.White else AccentGreen,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Prev / Play-Pause / Next
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(onClick = onPrev, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.SkipPrevious, "Previous", tint = TextPrimary, modifier = Modifier.size(20.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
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
                    IconButton(onClick = onNext, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.SkipNext, "Next", tint = TextPrimary, modifier = Modifier.size(20.dp))
                    }
                }

                // Global player mute toggle
                IconButton(onClick = onToggleMute, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = if (isPlayerMuted || currentTask?.muteInExport == true) {
                            Icons.AutoMirrored.Filled.VolumeOff
                        } else {
                            Icons.AutoMirrored.Filled.VolumeUp
                        },
                        contentDescription = "Toggle audio",
                        tint = if (isPlayerMuted || currentTask?.muteInExport == true) AccentRed else TextSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

// ════════════════════════════════════════════════════════════════════════════
// FAST, ZERO-CLUTTER CLIP CARD (1-Tap Mute + 1-Tap Trim + 1-Tap Rotate + Reorder)
// ════════════════════════════════════════════════════════════════════════════

@kotlin.OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StudioClipCard(
    index: Int,
    task: DownloadTask,
    isPlayingNow: Boolean,
    similarityTag: String?,
    selectionMode: Boolean,
    isSelected: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenTrim: () -> Unit,
    onRotate: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onArchive: () -> Unit
) {
    val hasTrim = task.trimStartMs > 0L || task.trimEndMs > 0L
    val rotDeg = task.normalizedRotationDegrees
    val hasRotation = rotDeg != 0
    val effDurMs = task.effectiveExportDurationMs()
    val soundColor = if (task.muteInExport) AccentRed else AccentGreen
    val trimColor = if (hasTrim) AccentGreen else AccentRed
    val rotateColor = if (hasRotation) AccentPrimary else TextSecondary

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isPlayingNow) SurfaceElevated else SurfaceSlate
        ),
        border = BorderStroke(
            width = if (isPlayingNow || isSelected) 1.5.dp else 1.dp,
            color = when {
                isSelected -> AccentPrimary
                isPlayingNow -> AccentGreen
                else -> SurfaceBorder
            }
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (selectionMode) {
                Icon(
                    imageVector = if (isSelected) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                    contentDescription = "Select",
                    tint = if (isSelected) AccentPrimary else TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Thumbnail with order number (rotates in realtime)
            Box(
                modifier = Modifier
                    .width(68.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(BgObsidian),
                contentAlignment = Alignment.Center
            ) {
                val isQuarterTurn = rotDeg == 90 || rotDeg == 270
                PlaylistCoverThumbnail(
                    thumbnailUrl = task.thumbnailUrl,
                    localVideoUri = task.savedUri,
                    modifier = Modifier
                        .requiredSize(
                            width = if (isQuarterTurn) 48.dp else 68.dp,
                            height = if (isQuarterTurn) 68.dp else 48.dp
                        )
                        .graphicsLayer {
                            rotationZ = rotDeg.toFloat()
                        }
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(3.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (isPlayingNow) AccentGreen else Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "#$index",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Clip info
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = task.title,
                    color = TextPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = if (isPlayingNow) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (task.durationMs > 0L) {
                        Text(
                            text = if (hasTrim) {
                                "${formatPlaylistDuration(task.durationMs)} → ${formatPlaylistDuration(effDurMs)}"
                            } else {
                                formatPlaylistDuration(task.durationMs)
                            },
                            color = if (hasTrim) AccentGreen else TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (hasTrim) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                    if (!task.qualityLabel.isNullOrBlank()) {
                        Text(
                            text = task.qualityLabel,
                            color = TextTertiary,
                            fontSize = 10.5.sp
                        )
                    }
                    if (task.hasAudio == false) {
                        Text(
                            text = "No audio",
                            color = TextTertiary,
                            fontSize = 10.sp
                        )
                    }
                }
                if (hasTrim || hasRotation || similarityTag != null) {
                    Text(
                        text = buildList {
                            if (task.trimStartMs > 0L) add("+${DownloadTask.formatTrimSeconds(task.trimStartMs)}")
                            if (task.trimEndMs > 0L) add("-${DownloadTask.formatTrimSeconds(task.trimEndMs)}")
                            if (hasRotation) add("↻ ${rotDeg}°")
                            if (similarityTag != null) add(similarityTag)
                        }.joinToString(" · "),
                        color = when {
                            hasTrim -> AccentGreen
                            hasRotation -> AccentPrimary
                            else -> AccentGold
                        },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 1-Tap Green/Red Sound Toggle right on the clip row!
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(soundColor.copy(alpha = 0.14f))
                    .border(1.dp, soundColor.copy(alpha = 0.6f), RoundedCornerShape(9.dp))
                    .clickable(onClick = onToggleMute),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (task.muteInExport) {
                        Icons.AutoMirrored.Filled.VolumeOff
                    } else {
                        Icons.AutoMirrored.Filled.VolumeUp
                    },
                    contentDescription = if (task.muteInExport) "Unmute in export" else "Mute in export",
                    tint = soundColor,
                    modifier = Modifier.size(17.dp)
                )
            }

            // 1-Tap Red/Green Scissors Trim button!
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(trimColor.copy(alpha = 0.12f))
                    .border(1.dp, trimColor.copy(alpha = 0.6f), RoundedCornerShape(9.dp))
                    .clickable(onClick = onOpenTrim),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCut,
                    contentDescription = "Trim clip",
                    tint = trimColor,
                    modifier = Modifier.size(16.dp)
                )
            }

            // 1-Tap Clockwise Rotate button!
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(
                        if (hasRotation) AccentPrimary.copy(alpha = 0.16f)
                        else SurfaceElevated
                    )
                    .border(
                        1.dp,
                        if (hasRotation) AccentPrimary.copy(alpha = 0.65f) else SurfaceBorder,
                        RoundedCornerShape(9.dp)
                    )
                    .clickable(onClick = onRotate),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.RotateRight,
                    contentDescription = "Rotate clockwise",
                    tint = rotateColor,
                    modifier = Modifier.size(17.dp)
                )
            }

            // Compact vertical reorder column
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(enabled = canMoveUp, onClick = onMoveUp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowUpward,
                        contentDescription = "Move up",
                        tint = if (canMoveUp) TextSecondary else SurfaceBorder,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(enabled = canMoveDown, onClick = onMoveDown),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowDownward,
                        contentDescription = "Move down",
                        tint = if (canMoveDown) TextSecondary else SurfaceBorder,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

// ════════════════════════════════════════════════════════════════════════════
// EXPORT PROGRESS BANNER
// ════════════════════════════════════════════════════════════════════════════

@Composable
private fun StudioExportProgressBanner(
    state: PlaylistExportState,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = when {
        state.error != null -> AccentRed
        state.isCompleted -> AccentGreen
        else -> AccentPrimary
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.65f)),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            state.error != null -> "Export failed: ${state.playlistName}"
                            state.isRunning -> "Exporting ${state.playlistName}…"
                            else -> "Exported ${state.playlistName}"
                        },
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = state.error ?: state.statusText,
                        color = if (state.error != null) AccentRed else TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (state.isRunning) {
                    TextButton(onClick = onCancel) {
                        Text("Cancel", color = AccentRed, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, "Dismiss", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }
            if (state.isRunning) {
                LinearProgressIndicator(
                    progress = { state.progress.coerceIn(0f, 1f) },
                    color = AccentGreen,
                    trackColor = SurfaceBorder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                )
            }
        }
    }
}

private fun formatClockTime(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format("%d:%02d", mins, secs)
}

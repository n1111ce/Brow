package com.brow.browser.ui

import android.content.res.Configuration
import android.net.Uri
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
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

/**
 * Extensible studio workspace tabs. Future editing tools (e.g. Trim, Audio, Filters, Speed)
 * can be added here while sharing the same live ExoPlayer stage and clip timeline state.
 */
enum class StudioToolTab(val label: String) {
    CLIPS("Clips"),
    PRODUCE("Produce & Export")
}

private const val SCOPE_ALL = "__ALL_DOWNLOADED__"

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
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
    onUpdateTaskExportMetadata: (taskId: String, muteInExport: Boolean, trimStartMs: Long, trimEndMs: Long) -> Unit = { _, _, _, _ -> },
    onArchiveVideo: (DownloadTask, deleteOriginalFile: Boolean) -> Unit,
    onArchivePlaylist: (String, deleteOriginalFiles: Boolean) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current

    // Playable downloaded videos
    val allPlayable = remember(downloads) {
        downloads.filter { it.status == DownloadStatus.COMPLETED && !it.savedUri.isNullOrBlank() }
    }

    // Active playlist filter (SCOPE_ALL or a playlist name)
    var activeScope by remember { mutableStateOf(SCOPE_ALL) }
    var activeTab by remember { mutableStateOf(StudioToolTab.CLIPS) }
    var detailsExpanded by remember { mutableStateOf(true) }
    var isPlayerFullscreen by remember { mutableStateOf(false) }

    // Sorting state (reuses PlaylistSortAndStats)
    var sortMode by remember { mutableStateOf(PlaylistSortMode.NEWEST) }
    var sortAscending by remember { mutableStateOf(false) }
    var randomSeed by remember { mutableIntStateOf(1) }

    // Multi-select & clip curation state (shared with Produce tab & future editors)
    var selectionMode by remember { mutableStateOf(false) }
    var selectedTaskIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var customOrderIds by remember(activeScope) { mutableStateOf<List<String>>(emptyList()) }
    var excludedFromProduceIds by remember(activeScope) { mutableStateOf<Set<String>>(emptySet()) }

    // Dialogs
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var showMoveDialog by remember { mutableStateOf(false) }
    var moveNewPlaylistName by remember { mutableStateOf("") }
    var archiveVideoPrompt by remember { mutableStateOf<DownloadTask?>(null) }
    var archivePlaylistPrompt by remember { mutableStateOf<String?>(null) }
    var editExportMetaTask by remember { mutableStateOf<DownloadTask?>(null) }
    var showPlaylistsGridDialog by remember { mutableStateOf(false) }

    // Production / Export settings + live crop preview state
    var chosenAspect by remember { mutableStateOf(ExportAspectRatio.RATIO_16_9) }
    var chosenQuality by remember { mutableStateOf(ExportQuality.Q_1080P) }
    var chosenTier by remember { mutableStateOf(ExportBitrateTier.BALANCED) }
    var previewCropEnabled by remember { mutableStateOf(false) }

    // Compute scoped videos + sorted result + stats
    val scopedTasks = remember(allPlayable, activeScope) {
        if (activeScope == SCOPE_ALL) {
            allPlayable
        } else {
            allPlayable.filter { it.playlistName == activeScope }
        }
    }
    val sortedResult = remember(scopedTasks, sortMode, sortAscending, randomSeed) {
        sortPlaylistTasks(scopedTasks, sortMode, sortAscending, randomSeed)
    }
    val displayedTasks = sortedResult.items
    val similarityTags = sortedResult.similarityTags
    val scopeStats = remember(scopedTasks) { computePlaylistStats(scopedTasks) }

    // Curated production queue: respects selection (if active & non-empty), custom reorder, and exclusions
    val produceQueue = remember(displayedTasks, selectedTaskIds, customOrderIds, excludedFromProduceIds) {
        val base = if (selectedTaskIds.isNotEmpty()) {
            displayedTasks.filter { it.id in selectedTaskIds }
        } else {
            displayedTasks
        }
        val ordered = if (customOrderIds.isEmpty()) {
            base
        } else {
            val byId = base.associateBy { it.id }
            val inOrder = customOrderIds.mapNotNull { byId[it] }
            val remaining = base.filter { it.id !in customOrderIds.toSet() }
            inOrder + remaining
        }
        ordered.filter { it.id !in excludedFromProduceIds }
    }

    // Active playback queue & current video tracking
    var activeQueue by remember { mutableStateOf<List<DownloadTask>>(emptyList()) }
    var currentPlayingId by remember { mutableStateOf<String?>(null) }
    var isPreviewSequenceMode by remember { mutableStateOf(false) }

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

    var isPlaying by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var currentQueueIndex by remember { mutableIntStateOf(0) }

    // Listen to ExoPlayer state changes
    DisposableEffect(exoPlayer) {
        val control = object : com.brow.browser.media.BackgroundPlaybackControl {
            override val title: String
                get() = activeQueue.firstOrNull { it.id == currentPlayingId }?.title?.ifBlank { "Video Studio" } ?: "Video Studio"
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
                val idx = exoPlayer.currentMediaItemIndex
                currentQueueIndex = idx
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

    // Poll player progress smoothly while open
    LaunchedEffect(exoPlayer) {
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            val d = exoPlayer.duration
            if (d > 0L) durationMs = d
            delay(250L)
        }
    }

    // Helper to load a queue into ExoPlayer and start playing at startIndex
    fun playQueue(queue: List<DownloadTask>, startIndex: Int, autoPlay: Boolean, sequencePreview: Boolean) {
        val valid = queue.filter { !it.savedUri.isNullOrBlank() }
        if (valid.isEmpty()) return
        val clampedIdx = startIndex.coerceIn(0, valid.lastIndex)
        activeQueue = valid
        isPreviewSequenceMode = sequencePreview
        currentQueueIndex = clampedIdx
        currentPlayingId = valid[clampedIdx].id
        val items = valid.map { task ->
            val uri = Uri.parse(task.savedUri!!)
            val baseItem = if (sequencePreview) {
                PlaylistExporter.buildClippedMediaItem(uri, task)
            } else {
                MediaItem.Builder().setUri(uri).build()
            }
            baseItem.buildUpon().setMediaId(task.id).build()
        }
        exoPlayer.setMediaItems(items, clampedIdx, 0L)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = autoPlay
    }

    // Respect per-clip muteInExport during sequence preview (and global mute toggle)
    LaunchedEffect(isPreviewSequenceMode, currentPlayingId, activeQueue, isMuted) {
        val playingTask = activeQueue.firstOrNull { it.id == currentPlayingId }
        val shouldMute = isMuted || (isPreviewSequenceMode && playingTask?.muteInExport == true)
        exoPlayer.volume = if (shouldMute) 0f else 1f
    }

    // Auto-load the first video of the active scope if nothing is loaded yet
    LaunchedEffect(displayedTasks) {
        if (currentPlayingId == null && displayedTasks.isNotEmpty()) {
            playQueue(displayedTasks, startIndex = 0, autoPlay = false, sequencePreview = false)
        }
    }

    // Auto-enable crop preview when switching to Produce tab so aspect ratio tweaks give instant visual feedback
    LaunchedEffect(activeTab) {
        if (activeTab == StudioToolTab.PRODUCE) {
            previewCropEnabled = true
        }
    }

    BackHandler {
        if (isPlayerFullscreen) {
            isPlayerFullscreen = false
        } else {
            onClose()
        }
    }

    val currentTask = remember(activeQueue, currentPlayingId, allPlayable) {
        activeQueue.firstOrNull { it.id == currentPlayingId }
            ?: allPlayable.firstOrNull { it.id == currentPlayingId }
    }

    val scopeDisplayName = if (activeScope == SCOPE_ALL) "All Downloaded Videos" else activeScope

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // ── Top Studio Bar ──────────────────────────────────────────────────
        if (!isPlayerFullscreen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceSlate)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to browser",
                        tint = TextPrimary
                    )
                }
                Icon(
                    imageVector = Icons.Default.Theaters,
                    contentDescription = null,
                    tint = AccentOrange,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Video Studio",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = currentTask?.title ?: scopeDisplayName,
                        color = TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                // Quick crop preview toggle in header
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (previewCropEnabled) AccentOrange.copy(alpha = 0.2f) else SurfaceElevated)
                        .border(
                            1.dp,
                            if (previewCropEnabled) AccentOrange else SurfaceBorder,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { previewCropEnabled = !previewCropEnabled }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Crop,
                            contentDescription = "Toggle crop preview",
                            tint = if (previewCropEnabled) AccentOrange else TextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (previewCropEnabled) chosenAspect.label else "Fit",
                            color = if (previewCropEnabled) AccentOrange else TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(
                    onClick = { isPlayerFullscreen = true },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.OpenInFull,
                        contentDescription = "Expand player",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            HorizontalDivider(color = SurfaceBorder)
        }

        val config = LocalConfiguration.current
        val isLandscapeLayout = config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.screenWidthDp >= 640
        val portraitPlayerHeight = (config.screenHeightDp * 0.27f).dp.coerceIn(170.dp, 240.dp)

        // ── Live Video Player Stage + Transport Controls ────────────────────
        val playerSection: @Composable (Modifier) -> Unit = { mod ->
        Column(modifier = mod) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (allPlayable.isEmpty()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Theaters,
                        contentDescription = null,
                        tint = TextTertiary,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "No downloaded videos yet",
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "Download videos or add them to a playlist to watch and produce here.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
            } else {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    val containerRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else 1.77f
                    val targetRatio = chosenAspect.ratioW.toFloat() / chosenAspect.ratioH.toFloat()
                    val playerFrameModifier = if (previewCropEnabled) {
                        val fitted = if (targetRatio > containerRatio) {
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(targetRatio)
                        } else {
                            Modifier
                                .fillMaxHeight()
                                .aspectRatio(targetRatio, matchHeightConstraintsFirst = true)
                        }
                        fitted.border(1.5.dp, AccentOrange.copy(alpha = 0.85f))
                    } else {
                        Modifier.fillMaxSize()
                    }

                Box(
                    modifier = playerFrameModifier,
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = exoPlayer
                                useController = false
                                setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                                setShutterBackgroundColor(android.graphics.Color.BLACK)
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        },
                        update = { pv ->
                            pv.resizeMode = if (previewCropEnabled) {
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            } else {
                                AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            }
                    )
                }
                }

                // Overlay badges on top of the player stage
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (previewCropEnabled) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(AccentOrange.copy(alpha = 0.88f))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "Crop Preview · ${chosenAspect.label}",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (isPreviewSequenceMode && activeQueue.size > 1) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(AccentPrimary.copy(alpha = 0.88f))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "Sequence ${currentQueueIndex + 1}/${activeQueue.size}",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (isPlayerFullscreen) {
                    IconButton(
                        onClick = { isPlayerFullscreen = false },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.6f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloseFullscreen,
                            contentDescription = "Exit fullscreen",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // ── Compact Transport Controls ──────────────────────────────────────
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceSlate)
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            val safeDuration = durationMs.coerceAtLeast(1L)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = formatTimecode(positionMs),
                    color = TextSecondary,
                    fontSize = 10.sp,
                    modifier = Modifier.width(38.dp)
                )
                Slider(
                    value = positionMs.coerceIn(0L, safeDuration).toFloat(),
                    onValueChange = { exoPlayer.seekTo(it.toLong()) },
                    valueRange = 0f..safeDuration.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = AccentOrange,
                        activeTrackColor = AccentOrange,
                        inactiveTrackColor = SurfaceBorder
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(24.dp)
                )
                Text(
                    text = formatTimecode(durationMs),
                    color = TextSecondary,
                    fontSize = 10.sp,
                    modifier = Modifier.width(38.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            if (exoPlayer.hasPreviousMediaItem()) exoPlayer.seekToPreviousMediaItem()
                            else exoPlayer.seekTo(0L)
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = TextPrimary)
                    }
                    IconButton(
                        onClick = {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        },
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(AccentOrange)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            if (exoPlayer.hasNextMediaItem()) exoPlayer.seekToNextMediaItem()
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = TextPrimary)
                    }
                    IconButton(
                        onClick = {
                            isMuted = !isMuted
                            exoPlayer.volume = if (isMuted) 0f else 1f
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isMuted) "Unmute" else "Mute",
                            tint = if (isMuted) AccentRed else TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Current clip quick metadata
                currentTask?.let { t ->
                    val res = resolveTaskQualityLabel(t)
                    val ar = approxAspectRatioLabel(t.videoWidth, t.videoHeight)
                    val meta = buildString {
                        if (!res.isNullOrBlank()) append(res)
                        if (!ar.isNullOrBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append(ar)
                        }
                        if (t.fileSizeBytes > 0L) {
                            if (isNotEmpty()) append(" · ")
                            append(formatBytesCompact(t.fileSizeBytes))
                        }
                    }
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            color = TextTertiary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        }
        }

        val workspaceSection: @Composable (Modifier) -> Unit = { mod ->
            Column(modifier = mod) {
            // ── Export Progress Banner (always visible when active) ─────────
            if (exportState != null) {
                val accent = when {
                    exportState.error != null -> AccentRed
                    exportState.isCompleted -> AccentGreen
                    else -> AccentPrimary
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(accent.copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Export · ${exportState.playlistName}",
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                        Text(
                            text = exportState.error ?: exportState.statusText,
                            color = if (exportState.error != null) AccentRed else TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (exportState.isRunning) {
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { exportState.progress.coerceIn(0f, 1f) },
                                color = AccentPrimary,
                                trackColor = SurfaceBorder,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                            )
                        }
                    }
                    if (exportState.isRunning) {
                        TextButton(onClick = onCancelPlaylistExport) {
                            Text("Cancel", color = AccentRed, fontSize = 12.sp)
                        }
                    } else {
                        if (exportState.isCompleted && !exportState.outputUri.isNullOrBlank()) {
                            TextButton(onClick = {
                                val exported = allPlayable.firstOrNull { it.savedUri == exportState.outputUri }
                                if (exported != null) {
                                    previewCropEnabled = false
                                    playQueue(listOf(exported), startIndex = 0, autoPlay = true, sequencePreview = false)
                                }
                            }) {
                                Text("Watch", color = AccentGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        IconButton(onClick = onDismissPlaylistExport, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = TextTertiary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                HorizontalDivider(color = SurfaceBorder)
            }

            // ── Fast Playlist Switcher Strip ────────────────────────────────
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BgObsidian)
                    .padding(vertical = 8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (playlists.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(SurfaceElevated)
                                .border(1.dp, AccentOrange.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                                .clickable { showPlaylistsGridDialog = true }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.GridView,
                                contentDescription = "Playlists grid",
                                tint = AccentOrange,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Playlists",
                                color = AccentOrange,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                item {
                    val selected = activeScope == SCOPE_ALL
                    StudioChip(
                        label = "All Videos (${allPlayable.size})",
                        selected = selected,
                        accent = AccentPrimary,
                        onClick = {
                            activeScope = SCOPE_ALL
                            selectedTaskIds = emptySet()
                            selectionMode = false
                        }
                    )
                }
                items(playlists) { plName ->
                    val count = allPlayable.count { it.playlistName == plName }
                    val selected = activeScope == plName
                    StudioChip(
                        label = "$plName ($count)",
                        selected = selected,
                        accent = AccentOrange,
                        onClick = {
                            activeScope = plName
                            selectedTaskIds = emptySet()
                            selectionMode = false
                        }
                    )
                }
                item {
                    StudioChip(
                        label = "+ Playlist",
                        selected = false,
                        accent = AccentGreen,
                        onClick = {
                            newPlaylistName = ""
                            showCreatePlaylistDialog = true
                        }
                    )
                }
            }

            // ── Studio Mode Switcher (Clips | Produce & Export) ─────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioToolTab.entries.forEach { tab ->
                    val isSelected = activeTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) AccentOrange else SurfaceElevated)
                            .border(
                                1.dp,
                                if (isSelected) AccentOrange else SurfaceBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { activeTab = tab }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (tab == StudioToolTab.PRODUCE) {
                                "${tab.label} (${produceQueue.size})"
                            } else {
                                "${tab.label} (${displayedTasks.size})"
                            },
                            color = if (isSelected) Color.White else TextSecondary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // ── Active Tab Body ─────────────────────────────────────────────
            when (activeTab) {
                StudioToolTab.CLIPS -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Collapsible Playlist Overview Card
                        item(key = "studio_overview") {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                                border = BorderStroke(1.dp, SurfaceBorder),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { detailsExpanded = !detailsExpanded },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = scopeDisplayName,
                                                color = TextPrimary,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val quickSummary = buildString {
                                                append("${scopeStats.totalCount} video${if (scopeStats.totalCount == 1) "" else "s"}")
                                                if (scopeStats.totalDurationMs > 0L) {
                                                    append(" · ${formatPlaylistDuration(scopeStats.totalDurationMs)}")
                                                }
                                                if (scopeStats.totalSizeBytes > 0L) {
                                                    append(" · ${formatBytesCompact(scopeStats.totalSizeBytes)}")
                                                }
                                            }
                                            Text(
                                                text = quickSummary,
                                                color = TextSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                        if (activeScope != SCOPE_ALL) {
                                            IconButton(
                                                onClick = { archivePlaylistPrompt = activeScope },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Archive,
                                                    contentDescription = "Archive playlist",
                                                    tint = AccentGold,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = if (detailsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = "Toggle details",
                                            tint = TextTertiary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    if (detailsExpanded && scopeStats.totalCount > 0) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        if (scopeStats.minSizeBytes > 0L && scopeStats.maxSizeBytes > 0L) {
                                            val sizeRange = if (scopeStats.minSizeBytes == scopeStats.maxSizeBytes) {
                                                "Size: ${formatBytesCompact(scopeStats.minSizeBytes)}"
                                            } else {
                                                "Size range: ${formatBytesCompact(scopeStats.minSizeBytes)} – ${formatBytesCompact(scopeStats.maxSizeBytes)}"
                                            }
                                            Text(text = sizeRange, color = TextTertiary, fontSize = 11.sp)
                                        }
                                        if (scopeStats.resolutions.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                scopeStats.resolutions.forEach { res ->
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(AccentPrimary.copy(alpha = 0.14f))
                                                            .border(1.dp, AccentPrimary.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                                    ) {
                                                        Text(
                                                            text = "${res.label} ${res.percent}% (${res.count})",
                                                            color = TextPrimary,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Medium
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Sort By Row + Select Mode Toggle
                        item(key = "studio_sort_bar") {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Sort & Select",
                                        color = TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (selectionMode) {
                                            TextButton(
                                                onClick = {
                                                    selectedTaskIds = if (selectedTaskIds.size == displayedTasks.size) {
                                                        emptySet()
                                                    } else {
                                                        displayedTasks.map { it.id }.toSet()
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                modifier = Modifier.height(28.dp)
                                            ) {
                                                Text(
                                                    text = if (selectedTaskIds.size == displayedTasks.size) "Clear" else "All",
                                                    color = AccentPrimary,
                                                    fontSize = 11.sp
                                                )
                                            }
                                            if (selectedTaskIds.isNotEmpty()) {
                                                FilledTonalButton(
                                                    onClick = {
                                                        moveNewPlaylistName = ""
                                                        showMoveDialog = true
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                                    modifier = Modifier.height(28.dp)
                                                ) {
                                                    Icon(Icons.Default.DriveFileMove, contentDescription = null, modifier = Modifier.size(13.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Move (${selectedTaskIds.size})", fontSize = 11.sp)
                                                }
                                                Button(
                                                    onClick = { activeTab = StudioToolTab.PRODUCE },
                                                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                                    modifier = Modifier.height(28.dp)
                                                ) {
                                                    Text("Produce", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                        TextButton(
                                            onClick = {
                                                selectionMode = !selectionMode
                                                if (!selectionMode) selectedTaskIds = emptySet()
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            modifier = Modifier.height(28.dp)
                                        ) {
                                            Text(
                                                text = if (selectionMode) "Done" else "Select",
                                                color = if (selectionMode) AccentOrange else TextSecondary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }

                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(PlaylistSortMode.entries) { mode ->
                                        val isChosen = sortMode == mode
                                        val dirArrow = when {
                                            !isChosen -> ""
                                            mode == PlaylistSortMode.RANDOM -> " ↻"
                                            mode == PlaylistSortMode.SIMILARITY -> ""
                                            sortAscending -> " ↑"
                                            else -> " ↓"
                                        }
                                        StudioChip(
                                            label = "${mode.label}$dirArrow",
                                            selected = isChosen,
                                            accent = AccentPrimary,
                                            onClick = {
                                                if (sortMode == mode) {
                                                    if (mode == PlaylistSortMode.RANDOM) randomSeed++
                                                    else sortAscending = !sortAscending
                                                } else {
                                                    sortMode = mode
                                                    sortAscending = mode == PlaylistSortMode.NAME
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Video Clip Cards
                        if (displayedTasks.isEmpty()) {
                            item(key = "studio_empty_scope") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "No completed videos in \"$scopeDisplayName\"",
                                        color = TextTertiary,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(displayedTasks, key = { _, t -> t.id }) { idx, task ->
                                val isCurrent = task.id == currentPlayingId
                                val isSelected = task.id in selectedTaskIds
                                val simTag = similarityTags[task.id]
                                StudioVideoRow(
                                    task = task,
                                    isPlayingThis = isCurrent,
                                    selectionMode = selectionMode,
                                    isSelected = isSelected,
                                    similarityBadge = simTag,
                                    onClick = {
                                        if (selectionMode) {
                                            selectedTaskIds = if (isSelected) {
                                                selectedTaskIds - task.id
                                            } else {
                                                selectedTaskIds + task.id
                                            }
                                        } else {
                                            playQueue(displayedTasks, startIndex = idx, autoPlay = true, sequencePreview = false)
                                        }
                                    },
                                    onLongClick = {
                                        selectionMode = true
                                        selectedTaskIds = selectedTaskIds + task.id
                                    },
                                    onEditExportMetadata = { editExportMetaTask = task },
                                    onArchive = { archiveVideoPrompt = task }
                                )
                            }
                        }
                    }
                }

                StudioToolTab.PRODUCE -> {
                    val combinedDurationMs = remember(produceQueue) {
                        produceQueue.sumOf { it.effectiveExportDurationMs() }
                    }
                    val hasAnyAudio = remember(produceQueue) {
                        produceQueue.any { !it.muteInExport && it.hasAudio != false }
                    }
                    val (outW, outH) = PlaylistExporter.computeDimensions(chosenAspect, chosenQuality)
                    val predictedBytes = PlaylistExporter.estimateSizeBytes(
                        combinedDurationMs,
                        chosenQuality,
                        chosenTier,
                        hasAnyAudio = hasAnyAudio
                    )

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Live Prediction + Preview + Export Action Card
                        item(key = "produce_summary") {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                                border = BorderStroke(1.dp, AccentOrange.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(
                                                text = "Predicted Export Size",
                                                color = TextSecondary,
                                                fontSize = 11.sp
                                            )
                                            Text(
                                                text = if (predictedBytes > 0L) "~${formatBytesCompact(predictedBytes)}" else "Calculating...",
                                                color = AccentOrange,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 20.sp
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "${outW}×${outH} · ${chosenAspect.label}",
                                                color = TextPrimary,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 12.sp
                                            )
                                            Text(
                                                text = "${produceQueue.size} clips · ${if (combinedDurationMs > 0L) formatPlaylistDuration(combinedDurationMs) else "0s"}",
                                                color = TextSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilledTonalButton(
                                            onClick = {
                                                previewCropEnabled = true
                                                playQueue(produceQueue, startIndex = 0, autoPlay = true, sequencePreview = true)
                                            },
                                            enabled = produceQueue.isNotEmpty(),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Preview Cut", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }

                                        Button(
                                            onClick = {
                                                onStartPlaylistExport(
                                                    scopeDisplayName,
                                                    produceQueue,
                                                    chosenAspect,
                                                    chosenQuality,
                                                    chosenTier
                                                )
                                            },
                                            enabled = produceQueue.isNotEmpty() && exportState?.isRunning != true,
                                            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Default.MovieCreation, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Export Video", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        // Aspect Ratio Presets (live updates player crop frame above!)
                        item(key = "produce_aspect") {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Aspect Ratio (center-cropped · live preview above)",
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ExportAspectRatio.entries.forEach { ratio ->
                                        val selected = chosenAspect == ratio
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (selected) AccentOrange else SurfaceElevated)
                                                .border(1.dp, if (selected) AccentOrange else SurfaceBorder, RoundedCornerShape(8.dp))
                                                .clickable {
                                                    chosenAspect = ratio
                                                    previewCropEnabled = true
                                                }
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Column {
                                                Text(
                                                    text = ratio.label,
                                                    color = if (selected) Color.White else TextPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp
                                                )
                                                Text(
                                                    text = ratio.subtitle,
                                                    color = if (selected) Color.White.copy(alpha = 0.85f) else TextTertiary,
                                                    fontSize = 10.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Quality & Bitrate Controls
                        item(key = "produce_quality") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Resolution Quality",
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ExportQuality.entries.forEach { q ->
                                        StudioChip(
                                            label = q.label,
                                            selected = chosenQuality == q,
                                            accent = AccentPrimary,
                                            onClick = { chosenQuality = q }
                                        )
                                    }
                                }
                                Text(
                                    text = "Bitrate / Size Target",
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ExportBitrateTier.entries.forEach { tier ->
                                        StudioChip(
                                            label = tier.label,
                                            selected = chosenTier == tier,
                                            accent = AccentGold,
                                            onClick = { chosenTier = tier }
                                        )
                                    }
                                }
                            }
                        }

                        // Curated Sequence Order (reorder / remove clips before export)
                        item(key = "produce_sequence_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Export Sequence (${produceQueue.size} clips)",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                                if (excludedFromProduceIds.isNotEmpty() || customOrderIds.isNotEmpty()) {
                                    TextButton(
                                        onClick = {
                                            excludedFromProduceIds = emptySet()
                                            customOrderIds = emptyList()
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                        modifier = Modifier.height(26.dp)
                                    ) {
                                        Text("Reset", color = AccentPrimary, fontSize = 11.sp)
                                    }
                                }
                            }
                        }

                        itemsIndexed(produceQueue, key = { _, t -> "prod_${t.id}" }) { idx, task ->
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (task.id == currentPlayingId) AccentOrange.copy(alpha = 0.14f) else SurfaceElevated
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (task.id == currentPlayingId) AccentOrange else SurfaceBorder
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        previewCropEnabled = true
                                        playQueue(produceQueue, startIndex = idx, autoPlay = true, sequencePreview = true)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        color = AccentOrange,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        modifier = Modifier.width(20.dp)
                                    )
                                    VideoThumbnailBox(
                                        thumbnailUrl = task.thumbnailUrl,
                                        localVideoUri = task.savedUri
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = task.title,
                                            color = TextPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sub = buildString {
                                            if (task.durationMs > 0L) append(formatPlaylistDuration(task.durationMs))
                                            resolveTaskQualityLabel(task)?.let {
                                                if (isNotEmpty()) append(" · ")
                                                append(it)
                                            }
                                        }
                                        if (sub.isNotBlank()) {
                                            Text(text = sub, color = TextSecondary, fontSize = 10.sp)
                                        }
                                    }
                                    // Reorder up / down / exclude
                                    IconButton(
                                        onClick = {
                                            if (idx > 0) {
                                                val ids = produceQueue.map { it.id }.toMutableList()
                                                val tmp = ids[idx - 1]
                                                ids[idx - 1] = ids[idx]
                                                ids[idx] = tmp
                                                customOrderIds = ids
                                            }
                                        },
                                        enabled = idx > 0,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.ArrowUpward,
                                            contentDescription = "Move up",
                                            tint = if (idx > 0) TextSecondary else TextTertiary.copy(alpha = 0.35f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (idx < produceQueue.lastIndex) {
                                                val ids = produceQueue.map { it.id }.toMutableList()
                                                val tmp = ids[idx + 1]
                                                ids[idx + 1] = ids[idx]
                                                ids[idx] = tmp
                                                customOrderIds = ids
                                            }
                                        },
                                        enabled = idx < produceQueue.lastIndex,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.ArrowDownward,
                                            contentDescription = "Move down",
                                            tint = if (idx < produceQueue.lastIndex) TextSecondary else TextTertiary.copy(alpha = 0.35f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { excludedFromProduceIds = excludedFromProduceIds + task.id },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Exclude clip",
                                            tint = TextTertiary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        // Responsive layout: side-by-side split studio on landscape/tablets, balanced stacked studio on portrait
        if (isPlayerFullscreen) {
            playerSection(Modifier.fillMaxWidth().weight(1f))
        } else if (isLandscapeLayout) {
            Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                playerSection(Modifier.weight(0.52f).fillMaxHeight())
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(SurfaceBorder)
                )
                workspaceSection(Modifier.weight(0.48f).fillMaxHeight())
            }
        } else {
            playerSection(Modifier.fillMaxWidth().height(portraitPlayerHeight + 76.dp))
            HorizontalDivider(color = SurfaceBorder)
            workspaceSection(Modifier.fillMaxWidth().weight(1f))
        }
    }

    // ── Create Playlist Dialog ──────────────────────────────────────────────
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
                            activeScope = trimmed
                            showCreatePlaylistDialog = false
                        }
                    },
                    enabled = newPlaylistName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    // ── Move Selected Videos Dialog ─────────────────────────────────────────
    if (showMoveDialog) {
        val targetPlaylists = playlists.filter { it != activeScope }
        AlertDialog(
            onDismissRequest = { showMoveDialog = false },
            containerColor = SurfaceSlate,
            title = {
                Text(
                    text = "Move ${selectedTaskIds.size} Video${if (selectedTaskIds.size == 1) "" else "s"}",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (targetPlaylists.isNotEmpty()) {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 240.dp)
                        ) {
                            items(targetPlaylists) { target ->
                                Button(
                                    onClick = {
                                        onMoveTasksToPlaylist(selectedTaskIds, target)
                                        selectedTaskIds = emptySet()
                                        selectionMode = false
                                        showMoveDialog = false
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(target, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = moveNewPlaylistName,
                        onValueChange = { moveNewPlaylistName = it },
                        label = { Text("Or move to new playlist...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (moveNewPlaylistName.isNotBlank()) {
                        Button(
                            onClick = {
                                onMoveTasksToPlaylist(selectedTaskIds, moveNewPlaylistName.trim())
                                selectedTaskIds = emptySet()
                                selectionMode = false
                                showMoveDialog = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Create & Move", fontWeight = FontWeight.Bold)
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

    // Archive Single Video Dialog
    archiveVideoPrompt?.let { taskToArchive ->
        AlertDialog(
            onDismissRequest = { archiveVideoPrompt = null },
            containerColor = SurfaceSlate,
            title = { Text("Archive Video", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Saves thumbnail, title, and source link of \"${taskToArchive.title}\" in Settings → Archive.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    Button(
                        onClick = {
                            onArchiveVideo(taskToArchive, true)
                            archiveVideoPrompt = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentGold, contentColor = BgObsidian),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Archive & Delete Video File", fontWeight = FontWeight.Bold)
                    }
                    FilledTonalButton(
                        onClick = {
                            onArchiveVideo(taskToArchive, false)
                            archiveVideoPrompt = null
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Archive & Keep Video File", fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { archiveVideoPrompt = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    // Archive Playlist Dialog
    archivePlaylistPrompt?.let { plToArchive ->
        val plCount = allPlayable.count { it.playlistName == plToArchive }
        AlertDialog(
            onDismissRequest = { archivePlaylistPrompt = null },
            containerColor = SurfaceSlate,
            title = { Text("Archive Playlist", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Saves thumbnails, titles, and source links for all $plCount video${if (plCount == 1) "" else "s"} in \"$plToArchive\" under Settings → Archive.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    Button(
                        onClick = {
                            onArchivePlaylist(plToArchive, true)
                            archivePlaylistPrompt = null
                            activeScope = SCOPE_ALL
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentGold, contentColor = BgObsidian),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Archive & Delete Playlist Files", fontWeight = FontWeight.Bold)
                    }
                    FilledTonalButton(
                        onClick = {
                            onArchivePlaylist(plToArchive, false)
                            archivePlaylistPrompt = null
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Archive & Keep Playlist Files", fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { archivePlaylistPrompt = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    val editingTask = editExportMetaTask
    if (editingTask != null) {
        ClipExportMetadataDialog(
            task = editingTask,
            onSave = { mute, startMs, endMs ->
                onUpdateTaskExportMetadata(editingTask.id, mute, startMs, endMs)
                editExportMetaTask = null
            },
            onDismiss = { editExportMetaTask = null }
        )
    }

    if (showPlaylistsGridDialog) {
        AlertDialog(
            onDismissRequest = { showPlaylistsGridDialog = false },
            containerColor = SurfaceSlate,
            title = {
                Text(
                    text = "Playlists (${playlists.size})",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                ) {
                    gridItems(playlists, key = { it }) { plName ->
                        val plTasks = allPlayable.filter { it.playlistName.equals(plName, ignoreCase = true) }
                        val firstVideo = plTasks.firstOrNull()
                        val totalDur = plTasks.sumOf { it.effectiveExportDurationMs() }
                        PlaylistGridCard(
                            playlistName = plName,
                            firstVideo = firstVideo,
                            videoCount = plTasks.size,
                            totalDurationMs = totalDur,
                            isSelected = activeScope == plName,
                            onClick = {
                                activeScope = plName
                                selectedTaskIds = emptySet()
                                selectionMode = false
                                showPlaylistsGridDialog = false
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlaylistsGridDialog = false }) {
                    Text("Close", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun StudioChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) accent else SurfaceElevated)
            .border(1.dp, if (selected) accent else SurfaceBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else TextSecondary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@kotlin.OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StudioVideoRow(
    task: DownloadTask,
    isPlayingThis: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    similarityBadge: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onEditExportMetadata: () -> Unit,
    onArchive: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = when {
                isSelected -> AccentPrimary.copy(alpha = 0.16f)
                isPlayingThis -> AccentOrange.copy(alpha = 0.14f)
                else -> SurfaceElevated
            }
        ),
        border = BorderStroke(
            1.dp,
            when {
                isSelected -> AccentPrimary
                isPlayingThis -> AccentOrange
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
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectionMode) {
                Icon(
                    imageVector = if (isSelected) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                    contentDescription = null,
                    tint = if (isSelected) AccentPrimary else TextTertiary,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(20.dp)
                )
            }
            VideoThumbnailBox(
                thumbnailUrl = task.thumbnailUrl,
                localVideoUri = task.savedUri
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = task.title,
                        color = TextPrimary,
                        fontWeight = if (isPlayingThis) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (isPlayingThis) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(AccentOrange)
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text("PLAYING", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (task.hasAudio != null) {
                        Icon(
                            imageVector = if (task.hasAudio) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = if (task.hasAudio) "Has audio" else "No audio",
                            tint = if (task.hasAudio) AccentGreen else AccentRed,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    val res = resolveTaskQualityLabel(task)
                    if (!res.isNullOrBlank()) {
                        Text(text = res, color = AccentPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                    val ar = approxAspectRatioLabel(task.videoWidth, task.videoHeight)
                    if (!ar.isNullOrBlank()) {
                        Text(text = ar, color = TextSecondary, fontSize = 11.sp)
                    }
                    if (task.durationMs > 0L) {
                        Text(text = formatPlaylistDuration(task.durationMs), color = TextSecondary, fontSize = 11.sp)
                    }
                    if (task.fileSizeBytes > 0L) {
                        Text(text = formatBytesCompact(task.fileSizeBytes), color = TextTertiary, fontSize = 11.sp)
                    }
                }
                if (!similarityBadge.isNullOrBlank() || !task.playlistName.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!similarityBadge.isNullOrBlank()) {
                            val isDup = similarityBadge.startsWith("Duplicate")
                            val badgeColor = if (isDup) AccentRed else AccentGold
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(badgeColor.copy(alpha = 0.16f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(similarityBadge, color = badgeColor, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (!task.playlistName.isNullOrBlank()) {
                            Text(
                                text = task.playlistName,
                                color = TextTertiary,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                val exportBadge = task.exportMetadataBadgeText()
                if (!exportBadge.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(AccentOrange.copy(alpha = 0.16f))
                            .border(1.dp, AccentOrange.copy(alpha = 0.42f), RoundedCornerShape(4.dp))
                            .clickable(onClick = onEditExportMetadata)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "Export: $exportBadge",
                            color = AccentOrange,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (!selectionMode) {
                IconButton(onClick = onEditExportMetadata, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = Icons.Default.ContentCut,
                        contentDescription = "Export trim & audio",
                        tint = if (task.hasExportEdits) AccentOrange else TextTertiary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(onClick = onArchive, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = Icons.Default.Archive,
                        contentDescription = "Archive video",
                        tint = AccentGold,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

private fun formatTimecode(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format("%d:%02d", mins, secs)
}

package com.brow.browser.ui

import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import kotlin.math.roundToLong
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.brow.browser.data.DetectedMedia
import com.brow.browser.data.DownloadStatus
import com.brow.browser.data.DownloadTask
import com.brow.browser.data.MediaKind
import com.brow.browser.data.PlaylistExportState
import com.brow.browser.download.ExportAspectRatio
import com.brow.browser.download.ExportBitrateTier
import com.brow.browser.download.ExportQuality
import com.brow.browser.download.HlsVariant
import com.brow.browser.download.PlaylistExporter
import com.brow.browser.ui.theme.AccentGold
import com.brow.browser.ui.theme.AccentGreen
import com.brow.browser.ui.theme.AccentOrange
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.AccentRed
import com.brow.browser.ui.theme.BgObsidian
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.SurfaceHover
import com.brow.browser.ui.theme.SurfaceSlate
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary
import com.brow.browser.ui.theme.TextTertiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class DownloadFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    DONE("Saved"),
    FAILED("Issues")
}

private fun DownloadStatus.isIssue(): Boolean =
    this == DownloadStatus.FAILED || this == DownloadStatus.CORRUPTED || this == DownloadStatus.STOPPED

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(if (detectedMedia.isNotEmpty()) 0 else 1) }
    var activeFilter by remember { mutableStateOf(DownloadFilter.ALL) }
    var selectedPlaylist by remember { mutableStateOf<String?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var archiveVideoPrompt by remember { mutableStateOf<DownloadTask?>(null) }
    var archivePlaylistPrompt by remember { mutableStateOf<String?>(null) }
    var editExportMetaTask by remember { mutableStateOf<DownloadTask?>(null) }

    // Playlist detail state: Sort, Multi-select Move/Edit, and Export dialog
    var playlistSortMode by remember(selectedPlaylist) { mutableStateOf(PlaylistSortMode.NEWEST) }
    var playlistSortAscending by remember(selectedPlaylist) { mutableStateOf(false) }
    var playlistRandomSeed by remember(selectedPlaylist) { mutableIntStateOf(1) }
    var selectionMode by remember(selectedPlaylist) { mutableStateOf(false) }
    var selectedTaskIds by remember(selectedPlaylist) { mutableStateOf(emptySet<String>()) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showBatchEditDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }

    val activeCount = downloads.count {
        it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.MUXING || it.status == DownloadStatus.QUEUED
    }
    val doneCount = downloads.count { it.status == DownloadStatus.COMPLETED }
    val failedCount = downloads.count { it.status.isIssue() }

    val filteredDownloads = remember(downloads, activeFilter) {
        when (activeFilter) {
            DownloadFilter.ALL -> downloads
            DownloadFilter.ACTIVE -> downloads.filter {
                it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.MUXING || it.status == DownloadStatus.QUEUED
            }
            DownloadFilter.DONE -> downloads.filter { it.status == DownloadStatus.COMPLETED }
            DownloadFilter.FAILED -> downloads.filter { it.status.isIssue() }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceSlate
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 26.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                Text(
                    text = "Downloads",
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp
                )
                Text(
                    text = "Movies/Brow  ·  $activeCount active  ·  $doneCount saved  ·  ${playlists.size} playlists",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = SurfaceSlate,
                contentColor = TextPrimary,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        height = 2.dp,
                        color = TextPrimary
                    )
                },
                divider = { HorizontalDivider(color = SurfaceBorder) }
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    selectedContentColor = TextPrimary,
                    unselectedContentColor = TextSecondary,
                    text = {
                        Text(
                            text = "Page (${detectedMedia.size})",
                            fontWeight = if (selectedTab == 0) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 12.5.sp,
                            maxLines = 1
                        )
                    }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    selectedContentColor = TextPrimary,
                    unselectedContentColor = TextSecondary,
                    text = {
                        Text(
                            text = "Library (${downloads.size})",
                            fontWeight = if (selectedTab == 1) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 12.5.sp,
                            maxLines = 1
                        )
                    }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    selectedContentColor = TextPrimary,
                    unselectedContentColor = TextSecondary,
                    text = {
                        Text(
                            text = "Playlists (${playlists.size})",
                            fontWeight = if (selectedTab == 2) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 12.5.sp,
                            maxLines = 1
                        )
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (selectedTab == 0) {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (detectedMedia.isEmpty()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                                border = BorderStroke(1.dp, SurfaceBorder),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(26.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Default.Movie, contentDescription = null, tint = TextTertiary)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "No media detected yet",
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 14.sp
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Start playing a video on the page to detect available qualities.",
                                        color = TextSecondary,
                                        fontSize = 12.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        items(detectedMedia, key = { it.id }) { media ->
                            val variants = hlsVariantsMap[media.id]

                            Card(
                                colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                                border = BorderStroke(1.dp, SurfaceBorder),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        VideoThumbnailBox(
                                            thumbnailUrl = media.thumbnailUrl,
                                            localVideoUri = null
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(SurfaceHover)
                                                        .border(1.dp, SurfaceBorder, RoundedCornerShape(6.dp))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = media.kind.name,
                                                        color = TextSecondary,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 10.sp
                                                    )
                                                }
                                                val resolvedQuality = media.resolvedQualityLabel
                                                if (!resolvedQuality.isNullOrBlank()) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(AccentPrimary.copy(alpha = 0.14f))
                                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                                    ) {
                                                        Text(
                                                            text = resolvedQuality,
                                                            color = AccentPrimary,
                                                            fontWeight = FontWeight.SemiBold,
                                                            fontSize = 10.sp
                                                        )
                                                    }
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(5.dp))
                                            Text(
                                                text = media.fileNameHint,
                                                color = TextPrimary,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = media.url
                                                    .removePrefix("https://")
                                                    .removePrefix("http://"),
                                                color = TextTertiary,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    if (media.kind == MediaKind.HLS) {
                                        if (variants == null) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                FilledTonalButton(
                                                    onClick = { onInspectHls(media) },
                                                    colors = ButtonDefaults.filledTonalButtonColors(
                                                        containerColor = SurfaceHover,
                                                        contentColor = TextPrimary
                                                    ),
                                                    shape = RoundedCornerShape(12.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) { Text("Qualities", fontWeight = FontWeight.Medium) }
                                                Button(
                                                    onClick = {
                                                        onDownloadHls(media, media.url, media.resolvedQualityLabel ?: "")
                                                        selectedTab = 1
                                                    },
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = TextPrimary,
                                                        contentColor = BgObsidian
                                                    ),
                                                    shape = RoundedCornerShape(12.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    val q = media.resolvedQualityLabel
                                                    Text(if (!q.isNullOrBlank()) "Save $q" else "Save", fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        } else {
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                variants.forEach { v ->
                                                    Button(
                                                        onClick = {
                                                            onDownloadHls(media, v.url, v.shortQuality ?: v.resolution ?: "hls")
                                                            selectedTab = 1
                                                        },
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = TextPrimary,
                                                            contentColor = BgObsidian
                                                        ),
                                                        shape = RoundedCornerShape(12.dp),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text("Save ${v.label}", fontWeight = FontWeight.SemiBold)
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        Button(
                                            onClick = {
                                                onDownloadDirect(media)
                                                selectedTab = 1
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = TextPrimary,
                                                contentColor = BgObsidian
                                            ),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            val q = media.resolvedQualityLabel
                                            Text(if (!q.isNullOrBlank()) "Save Video ($q)" else "Save Video", fontWeight = FontWeight.SemiBold)
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))
                                    FilledTonalButton(
                                        onClick = { onAddToPlaylist(media) },
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = SurfaceHover,
                                            contentColor = TextPrimary
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Add to playlist", fontWeight = FontWeight.Medium, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (selectedTab == 1) {
                // Library Tab with pill filters + subtle bulk actions
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(DownloadFilter.entries) { filter ->
                        val count = when (filter) {
                            DownloadFilter.ALL -> downloads.size
                            DownloadFilter.ACTIVE -> activeCount
                            DownloadFilter.DONE -> doneCount
                            DownloadFilter.FAILED -> failedCount
                        }
                        val isSelected = activeFilter == filter
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isSelected) TextPrimary else SurfaceElevated)
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) TextPrimary else SurfaceBorder,
                                    shape = CircleShape
                                )
                                .clickable { activeFilter = filter }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${filter.label} ($count)",
                                color = if (isSelected) BgObsidian else TextSecondary,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                if (failedCount > 0 || doneCount > 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        if (failedCount > 0) {
                            TextButton(onClick = onClearFailed) {
                                Text("Clear issues ($failedCount)", color = AccentRed, fontSize = 12.sp)
                            }
                        }
                        if (doneCount > 0) {
                            TextButton(onClick = onClearCompleted) {
                                Text("Clear history", color = TextSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(6.dp))
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (filteredDownloads.isEmpty()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                                border = BorderStroke(1.dp, SurfaceBorder),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = if (activeFilter == DownloadFilter.ALL) "No downloads yet" else "No ${activeFilter.label.lowercase()} downloads",
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 14.sp
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Videos you save appear here for offline playback.",
                                        color = TextSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    } else {
                        items(filteredDownloads, key = { it.id }) { task ->
                            DownloadTaskCard(
                                task = task,
                                onArchive = { archiveVideoPrompt = task },
                                onRetry = { onRetryTask(task) },
                                onCancel = { onCancelTask(task.id) },
                                onRemove = { onRemoveTask(task.id) },
                                onPlay = { onOpenVideo(task) }
                            )
                        }
                    }
                }
            } else {
                // Playlists Collection Tab
                if (selectedPlaylist != null && playlists.none { it.equals(selectedPlaylist, ignoreCase = true) }) {
                    selectedPlaylist = null
                }

                if (selectedPlaylist == null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Saved in Movies/Brow/<Playlist>",
                            color = TextTertiary,
                            fontSize = 11.5.sp
                        )
                        FilledTonalButton(
                            onClick = { showCreatePlaylistDialog = true },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = SurfaceElevated,
                                contentColor = TextPrimary
                            ),
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("New Playlist", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    if (playlists.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 4.dp)
                        ) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                                border = BorderStroke(1.dp, SurfaceBorder),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(26.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(28.dp))
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "No playlists yet",
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 14.sp
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Long-press any video and tap \"Add to playlist\" to download it into a playlist folder.",
                                        color = TextSecondary,
                                        fontSize = 12.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 152.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            gridItems(playlists, key = { it }) { plName ->
                                val plTasks = downloads.filter { it.playlistName.equals(plName, ignoreCase = true) }
                                val savedCount = plTasks.count { it.status == DownloadStatus.COMPLETED }
                                val plActive = plTasks.count {
                                    it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.MUXING || it.status == DownloadStatus.QUEUED
                                }
                                val totalDurationMs = plTasks.sumOf { it.effectiveExportDurationMs() }
                                // Playlist thumbnail is explicitly the first video in the playlist
                                val firstVideo = plTasks.firstOrNull()

                                PlaylistGridCard(
                                    playlistName = plName,
                                    firstVideo = firstVideo,
                                    videoCount = savedCount,
                                    activeCount = plActive,
                                    totalDurationMs = totalDurationMs,
                                    onClick = { selectedPlaylist = plName },
                                    onDelete = { onDeletePlaylist(plName) }
                                )
                            }
                        }
                    }
                } else {
                    val activePl = selectedPlaylist!!
                    val plTasks = remember(downloads, activePl) {
                        downloads.filter { it.playlistName.equals(activePl, ignoreCase = true) }
                    }
                    val stats = remember(plTasks) { computePlaylistStats(plTasks) }
                    val sortedResult = remember(plTasks, playlistSortMode, playlistSortAscending, playlistRandomSeed) {
                        sortPlaylistTasks(plTasks, playlistSortMode, playlistSortAscending, playlistRandomSeed)
                    }
                    val sortedTasks = sortedResult.items
                    val similarityTags = sortedResult.similarityTags

                    // Top Navigation Row: Back + Name + Select / Export actions
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                selectionMode = false
                                selectedTaskIds = emptySet()
                                selectedPlaylist = null
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to playlists",
                                tint = TextPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activePl,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Movies/Brow/$activePl",
                                color = TextTertiary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (plTasks.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (selectionMode) TextPrimary else SurfaceElevated)
                                    .border(1.dp, if (selectionMode) TextPrimary else SurfaceBorder, CircleShape)
                                    .clickable {
                                        selectionMode = !selectionMode
                                        if (!selectionMode) selectedTaskIds = emptySet()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = if (selectionMode) "Done" else "Select",
                                    color = if (selectionMode) BgObsidian else TextPrimary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(AccentPrimary.copy(alpha = 0.16f))
                                    .border(1.dp, AccentPrimary.copy(alpha = 0.45f), CircleShape)
                                    .clickable { showExportDialog = true }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.MovieCreation,
                                        contentDescription = "Export combined video",
                                        tint = AccentPrimary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Export",
                                        color = AccentPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(
                                onClick = { archivePlaylistPrompt = activePl },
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
                    }

                    // Active or Finished Background Export Progress Banner
                    if (exportState != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Card(
                            colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                            border = BorderStroke(
                                1.dp,
                                when {
                                    exportState.error != null -> AccentRed.copy(alpha = 0.5f)
                                    exportState.isCompleted -> AccentGreen.copy(alpha = 0.5f)
                                    else -> AccentPrimary.copy(alpha = 0.45f)
                                }
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = when {
                                                exportState.isRunning -> "Exporting \"${exportState.playlistName}\""
                                                exportState.isCompleted -> "Export complete · ${exportState.playlistName}"
                                                else -> "Export failed · ${exportState.playlistName}"
                                            },
                                            color = TextPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = exportState.error ?: exportState.statusText,
                                            color = when {
                                                exportState.error != null -> AccentRed
                                                exportState.isCompleted -> AccentGreen
                                                else -> TextSecondary
                                            },
                                            fontSize = 11.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            if (exportState.isRunning) onCancelPlaylistExport() else onDismissPlaylistExport()
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier.height(26.dp)
                                    ) {
                                        Text(
                                            text = if (exportState.isRunning) "Cancel" else "Dismiss",
                                            color = if (exportState.isRunning) AccentRed else TextSecondary,
                                            fontSize = 11.5.sp
                                        )
                                    }
                                }
                                if (exportState.isRunning) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    LinearProgressIndicator(
                                        progress = { exportState.progress.coerceIn(0.03f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(2.5.dp)
                                            .clip(RoundedCornerShape(4.dp)),
                                        color = AccentPrimary,
                                        trackColor = SurfaceBorder
                                    )
                                }
                            }
                        }
                    }

                    // Multi-Select Move Action Bar
                    if (selectionMode) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceElevated)
                                .border(1.dp, AccentPrimary.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${selectedTaskIds.size} selected",
                                color = TextPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = {
                                        selectedTaskIds = if (selectedTaskIds.size == plTasks.size) {
                                            emptySet()
                                        } else {
                                            plTasks.map { it.id }.toSet()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Text(
                                        text = if (selectedTaskIds.size == plTasks.size) "None" else "All",
                                        color = TextSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                                Button(
                                    onClick = { showBatchEditDialog = true },
                                    enabled = selectedTaskIds.isNotEmpty(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AccentPrimary,
                                        contentColor = Color.White
                                    ),
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Edit", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Button(
                                    onClick = { showMoveDialog = true },
                                    enabled = selectedTaskIds.isNotEmpty(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = TextPrimary,
                                        contentColor = BgObsidian
                                    ),
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Icon(Icons.Default.DriveFileMove, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Move", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    // Sort By Bar
                    if (plTasks.size > 1) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(PlaylistSortMode.entries) { mode ->
                                val isSel = playlistSortMode == mode
                                val dirSuffix = when {
                                    !isSel -> ""
                                    mode == PlaylistSortMode.RANDOM -> " ↻"
                                    mode == PlaylistSortMode.SIMILARITY -> ""
                                    playlistSortAscending -> " ↑"
                                    else -> " ↓"
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (isSel) TextPrimary else SurfaceElevated)
                                        .border(1.dp, if (isSel) TextPrimary else SurfaceBorder, CircleShape)
                                        .clickable {
                                            if (mode == PlaylistSortMode.RANDOM) {
                                                playlistSortMode = mode
                                                playlistRandomSeed++
                                            } else if (playlistSortMode == mode) {
                                                playlistSortAscending = !playlistSortAscending
                                            } else {
                                                playlistSortMode = mode
                                                playlistSortAscending = mode == PlaylistSortMode.NAME
                                            }
                                        }
                                        .padding(horizontal = 11.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = "${mode.label}$dirSuffix",
                                        color = if (isSel) BgObsidian else TextSecondary,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        // Playlist Overview Summary Card (Name, Length, Resolutions & Prevalence, Size Range)
                        if (plTasks.isNotEmpty()) {
                            item(key = "playlist_overview_card") {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                                    border = BorderStroke(1.dp, SurfaceBorder),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "$activePl Overview",
                                                color = TextPrimary,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = buildString {
                                                    append("${stats.totalCount} video${if (stats.totalCount == 1) "" else "s"}")
                                                    if (stats.totalDurationMs > 0L) {
                                                        append(" · ${formatPlaylistDuration(stats.totalDurationMs)}")
                                                    }
                                                },
                                                color = AccentPrimary,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 11.5.sp
                                            )
                                        }

                                        if (stats.totalSizeBytes > 0L) {
                                            val rangeText = if (stats.minSizeBytes > 0L && stats.maxSizeBytes > stats.minSizeBytes) {
                                                "Size range: ${formatBytesCompact(stats.minSizeBytes)} – ${formatBytesCompact(stats.maxSizeBytes)}  ·  Total ${formatBytesCompact(stats.totalSizeBytes)}"
                                            } else {
                                                "Total size: ${formatBytesCompact(stats.totalSizeBytes)}"
                                            }
                                            Text(
                                                text = rangeText,
                                                color = TextSecondary,
                                                fontSize = 11.5.sp
                                            )
                                        }

                                        if (stats.resolutions.isNotEmpty()) {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                stats.resolutions.forEach { res ->
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(SurfaceSlate)
                                                            .border(1.dp, SurfaceBorder, RoundedCornerShape(6.dp))
                                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                                    ) {
                                                        Text(
                                                            text = "${res.label} · ${res.percent}% (${res.count})",
                                                            color = TextPrimary,
                                                            fontSize = 10.5.sp,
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

                        if (sortedTasks.isEmpty()) {
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                                    border = BorderStroke(1.dp, SurfaceBorder),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "No videos in \"$activePl\" yet",
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 14.sp
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Long-press any video and tap \"Add to playlist\" to save it here.",
                                            color = TextSecondary,
                                            fontSize = 12.sp,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        } else {
                            items(sortedTasks, key = { it.id }) { task ->
                                val isChecked = task.id in selectedTaskIds
                                DownloadTaskCard(
                                    task = task,
                                    selectionMode = selectionMode,
                                    isSelected = isChecked,
                                    similarityTag = similarityTags[task.id],
                                    onToggleSelect = {
                                        selectedTaskIds = if (isChecked) {
                                            selectedTaskIds - task.id
                                        } else {
                                            selectedTaskIds + task.id
                                        }
                                    },
                                    onLongPress = {
                                        if (!selectionMode) {
                                            selectionMode = true
                                            selectedTaskIds = setOf(task.id)
                                        }
                                    },
                                    onArchive = { archiveVideoPrompt = task },
                                    onEditExportMetadata = { editExportMetaTask = task },
                                    onRetry = { onRetryTask(task) },
                                    onCancel = { onCancelTask(task.id) },
                                    onRemove = { onRemoveTask(task.id) },
                                    onPlay = { onOpenVideo(task) }
                                )
                            }
                        }
                    }

                    // Batch Edit Export Metadata Dialog (partial patch: only modified fields apply)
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

                    // Move Selected Videos to Another Playlist Dialog
                    if (showMoveDialog && selectedTaskIds.isNotEmpty()) {
                        var newTargetName by remember { mutableStateOf("") }
                        val otherPlaylists = playlists.filterNot { it.equals(activePl, ignoreCase = true) }
                        AlertDialog(
                            onDismissRequest = { showMoveDialog = false },
                            containerColor = SurfaceSlate,
                            title = {
                                Text(
                                    text = "Move ${selectedTaskIds.size} Video${if (selectedTaskIds.size == 1) "" else "s"}",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (otherPlaylists.isNotEmpty()) {
                                        Text("Choose destination playlist:", color = TextSecondary, fontSize = 12.sp)
                                        LazyColumn(
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 240.dp)
                                        ) {
                                            items(otherPlaylists) { target ->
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
                                        value = newTargetName,
                                        onValueChange = { newTargetName = it },
                                        label = { Text("Or create new playlist...") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (newTargetName.isNotBlank()) {
                                        Button(
                                            onClick = {
                                                onMoveTasksToPlaylist(selectedTaskIds, newTargetName)
                                                selectedTaskIds = emptySet()
                                                selectionMode = false
                                                showMoveDialog = false
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = TextPrimary,
                                                contentColor = BgObsidian
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Create & Move to \"$newTargetName\"", fontWeight = FontWeight.SemiBold)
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

                    // Export Combined Long Video Dialog (Aspect Ratio Crop + Quality + Live Predicted Size)
                    if (showExportDialog) {
                        val exportableTasks = remember(sortedTasks) {
                            sortedTasks.filter { it.status == DownloadStatus.COMPLETED && !it.savedUri.isNullOrBlank() }
                        }
                        var chosenAspect by remember(activePl) {
                            mutableStateOf(PlaylistExporter.recommendedAspectRatio(exportableTasks))
                        }
                        var chosenQuality by remember { mutableStateOf(ExportQuality.Q_1080P) }
                        var chosenTier by remember { mutableStateOf(ExportBitrateTier.BALANCED) }

                        val combinedDurationMs = remember(exportableTasks) {
                            exportableTasks.sumOf { it.effectiveExportDurationMs() }
                        }
                        val hasAnyAudio = remember(exportableTasks) {
                            exportableTasks.any { !it.muteInExport && it.hasAudio != false }
                        }
                        val (outW, outH) = PlaylistExporter.computeDimensions(chosenAspect, chosenQuality)
                        val predictedBytes = PlaylistExporter.estimateSizeBytes(
                            combinedDurationMs,
                            chosenQuality,
                            chosenTier,
                            hasAnyAudio = hasAnyAudio
                        )

                        AlertDialog(
                            onDismissRequest = { showExportDialog = false },
                            containerColor = SurfaceSlate,
                            title = {
                                Text(
                                    text = "Export Combined Video",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp
                                )
                            },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = "${exportableTasks.size} video${if (exportableTasks.size == 1) "" else "s"} in current sort order · Center-cropped to fit aspect ratio · Runs in background",
                                        color = TextSecondary,
                                        fontSize = 12.sp
                                    )

                                    // Aspect Ratio Presets
                                    Text("Aspect Ratio (Crop)", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        ExportAspectRatio.entries.forEach { ar ->
                                            val isSel = ar == chosenAspect
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (isSel) TextPrimary else SurfaceElevated)
                                                    .border(1.dp, if (isSel) TextPrimary else SurfaceBorder, RoundedCornerShape(10.dp))
                                                    .clickable { chosenAspect = ar }
                                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                    Text(
                                                        text = ar.label,
                                                        color = if (isSel) BgObsidian else TextPrimary,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = ar.subtitle,
                                                        color = if (isSel) BgObsidian.copy(alpha = 0.72f) else TextTertiary,
                                                        fontSize = 9.5.sp
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Quality Presets
                                    Text("Quality", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        ExportQuality.entries.forEach { q ->
                                            val isSel = q == chosenQuality
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (isSel) TextPrimary else SurfaceElevated)
                                                    .border(1.dp, if (isSel) TextPrimary else SurfaceBorder, RoundedCornerShape(10.dp))
                                                    .clickable { chosenQuality = q }
                                                    .padding(vertical = 7.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = q.label,
                                                    color = if (isSel) BgObsidian else TextPrimary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }

                                    // Bitrate / Compression Tier
                                    Text("Bitrate / File Size", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        ExportBitrateTier.entries.forEach { tier ->
                                            val isSel = tier == chosenTier
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (isSel) TextPrimary else SurfaceElevated)
                                                    .border(1.dp, if (isSel) TextPrimary else SurfaceBorder, RoundedCornerShape(10.dp))
                                                    .clickable { chosenTier = tier }
                                                    .padding(vertical = 7.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = tier.label,
                                                    color = if (isSel) BgObsidian else TextPrimary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }

                                    // Live Predicted Export Size Card
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                                        border = BorderStroke(1.dp, AccentPrimary.copy(alpha = 0.4f)),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text("Predicted size", color = TextSecondary, fontSize = 12.sp)
                                                Text(
                                                    text = if (predictedBytes > 0L) "~${formatBytesCompact(predictedBytes)}" else "Calculating…",
                                                    color = AccentPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text("Output frame", color = TextTertiary, fontSize = 11.sp)
                                                Text(
                                                    text = "${outW}×${outH}  ·  ${if (combinedDurationMs > 0L) formatPlaylistDuration(combinedDurationMs) else "${exportableTasks.size} clips"}",
                                                    color = TextSecondary,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        showExportDialog = false
                                        onStartPlaylistExport(
                                            activePl,
                                            exportableTasks,
                                            chosenAspect,
                                            chosenQuality,
                                            chosenTier
                                        )
                                    },
                                    enabled = exportableTasks.isNotEmpty() && exportState?.isRunning != true,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = TextPrimary,
                                        contentColor = BgObsidian
                                    ),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Export in Background", fontWeight = FontWeight.SemiBold)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showExportDialog = false }) {
                                    Text("Cancel", color = TextSecondary)
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showCreatePlaylistDialog) {
        var newName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            containerColor = SurfaceSlate,
            title = { Text("New Video Playlist", color = TextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Playlist folder name") },
                    placeholder = { Text("Favorites", color = TextTertiary) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newName.isNotBlank()) {
                            onCreatePlaylist(newName)
                            showCreatePlaylistDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = BgObsidian)
                ) { Text("Create", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) {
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
        val plCount = downloads.count { it.playlistName == plToArchive }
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
                            selectedPlaylist = null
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
            onSave = { mute, startMs, endMs, rotationDeg ->
                onUpdateTaskExportMetadata(editingTask.id, mute, startMs, endMs, rotationDeg)
                editExportMetaTask = null
            },
            onDismiss = { editExportMetaTask = null }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DownloadTaskCard(
    task: DownloadTask,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    similarityTag: String? = null,
    onToggleSelect: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    onArchive: (() -> Unit)? = null,
    onEditExportMetadata: (() -> Unit)? = null,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
    onPlay: () -> Unit
) {
    val isActive = task.status == DownloadStatus.DOWNLOADING ||
        task.status == DownloadStatus.MUXING ||
        task.status == DownloadStatus.QUEUED
    val isIssue = task.status.isIssue()

    val statusColor = when (task.status) {
        DownloadStatus.COMPLETED -> AccentGreen
        DownloadStatus.CORRUPTED, DownloadStatus.FAILED -> AccentRed
        DownloadStatus.STOPPED -> AccentGold
        else -> AccentPrimary
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) SurfaceHover else SurfaceElevated
        ),
        border = BorderStroke(
            1.dp,
            when {
                isSelected -> AccentPrimary
                task.status == DownloadStatus.CORRUPTED -> AccentRed.copy(alpha = 0.5f)
                task.status == DownloadStatus.STOPPED -> AccentGold.copy(alpha = 0.45f)
                else -> SurfaceBorder
            }
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                enabled = selectionMode || task.status == DownloadStatus.COMPLETED || isIssue || onLongPress != null,
                onClick = {
                    if (selectionMode) {
                        onToggleSelect?.invoke()
                    } else if (task.status == DownloadStatus.COMPLETED) {
                        onPlay()
                    } else if (isIssue) {
                        onRetry()
                    }
                },
                onLongClick = { onLongPress?.invoke() }
            )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectionMode) {
                    Icon(
                        imageVector = if (isSelected) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                        contentDescription = if (isSelected) "Selected" else "Not selected",
                        tint = if (isSelected) AccentPrimary else TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                VideoThumbnailBox(
                    thumbnailUrl = task.thumbnailUrl,
                    localVideoUri = if (task.status == DownloadStatus.COMPLETED) task.savedUri else null,
                    rotationDegrees = task.normalizedRotationDegrees
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(SurfaceHover)
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = task.kind.name,
                                color = TextSecondary,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        val qLabel = resolveTaskQualityLabel(task)
                        if (!qLabel.isNullOrBlank()) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(AccentPrimary.copy(alpha = 0.16f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = qLabel,
                                    color = AccentPrimary,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        val arLabel = approxAspectRatioLabel(task.effectiveVideoWidth, task.effectiveVideoHeight)
                        if (arLabel != null) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(SurfaceSlate)
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = arLabel,
                                    color = TextSecondary,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        if (!similarityTag.isNullOrBlank()) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(AccentGold.copy(alpha = 0.22f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = similarityTag,
                                    color = AccentGold,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (task.status == DownloadStatus.CORRUPTED || task.status == DownloadStatus.STOPPED) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(statusColor.copy(alpha = 0.18f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = if (task.status == DownloadStatus.CORRUPTED) "Corrupt" else "Stopped",
                                    color = statusColor,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = task.title,
                        color = TextPrimary,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val metaLine = buildString {
                        if (task.durationMs > 0L) append(formatPlaylistDuration(task.durationMs))
                        if (task.fileSizeBytes > 0L) {
                            if (isNotEmpty()) append(" · ")
                            append(formatBytesCompact(task.fileSizeBytes))
                        }
                        if (!task.playlistName.isNullOrBlank() && onLongPress == null) {
                            if (isNotEmpty()) append(" · ")
                            append(task.playlistName)
                        }
                    }
                    Text(
                        text = if (task.status == DownloadStatus.COMPLETED && metaLine.isNotBlank()) metaLine else task.statusText,
                        color = if (task.status == DownloadStatus.COMPLETED && metaLine.isNotBlank()) TextSecondary else statusColor,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val exportBadge = task.exportMetadataBadgeText()
                    if (!exportBadge.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(AccentOrange.copy(alpha = 0.16f))
                                .border(1.dp, AccentOrange.copy(alpha = 0.42f), RoundedCornerShape(5.dp))
                                .clickable(enabled = onEditExportMetadata != null) { onEditExportMetadata?.invoke() }
                                .padding(horizontal = 6.dp, vertical = 1.5.dp)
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
                    if (onEditExportMetadata != null) {
                        IconButton(onClick = onEditExportMetadata, modifier = Modifier.size(30.dp)) {
                            Icon(
                                imageVector = Icons.Default.ContentCut,
                                contentDescription = "Export trim & audio",
                                tint = if (task.hasExportEdits) AccentOrange else TextTertiary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (task.status == DownloadStatus.COMPLETED && task.savedUri != null) {
                        IconButton(onClick = onPlay, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = TextPrimary, modifier = Modifier.size(20.dp))
                        }
                        if (onArchive != null) {
                            IconButton(onClick = onArchive, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Default.Archive, contentDescription = "Archive", tint = AccentGold, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                    if (isIssue) {
                        IconButton(onClick = onRetry, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.Refresh, contentDescription = "Redownload", tint = statusColor, modifier = Modifier.size(18.dp))
                        }
                    }
                    if (isActive) {
                        IconButton(onClick = onCancel, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel", tint = AccentRed, modifier = Modifier.size(17.dp))
                        }
                    } else {
                        IconButton(onClick = onRemove, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Remove", tint = TextTertiary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            if (isActive) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { task.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = AccentPrimary,
                    trackColor = SurfaceBorder
                )
            }
        }
    }
}

@Composable
internal fun VideoThumbnailBox(
    thumbnailUrl: String?,
    localVideoUri: String?,
    rotationDegrees: Int = 0
) {
    val context = LocalContext.current
    var localBitmap by remember(localVideoUri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(localVideoUri) {
        if (!localVideoUri.isNullOrBlank() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            localBitmap = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.loadThumbnail(Uri.parse(localVideoUri), Size(240, 144), null)
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    val normRot = DownloadTask.normalizeRotationDegrees(rotationDegrees)
    val isQuarterTurn = normRot == 90 || normRot == 270
    val mediaMod = Modifier
        .requiredSize(
            width = if (isQuarterTurn) 48.dp else 76.dp,
            height = if (isQuarterTurn) 76.dp else 48.dp
        )
        .graphicsLayer {
            rotationZ = normRot.toFloat()
        }

    Box(
        modifier = Modifier
            .size(width = 76.dp, height = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(SurfaceSlate)
            .border(1.dp, SurfaceBorder, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        when {
            localBitmap != null -> {
                Image(
                    bitmap = localBitmap!!.asImageBitmap(),
                    contentDescription = "Video thumbnail",
                    contentScale = ContentScale.Crop,
                    modifier = mediaMod
                )
            }
            !thumbnailUrl.isNullOrBlank() -> {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = "Video thumbnail",
                    contentScale = ContentScale.Crop,
                    modifier = mediaMod
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Default.Movie,
                    contentDescription = null,
                    tint = TextTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

internal fun formatPlaylistDuration(totalMs: Long): String {
    val totalSec = (totalMs / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return when {
        hrs > 0L && mins > 0L -> "${hrs}h ${mins}m"
        hrs > 0L -> "${hrs}h"
        mins > 0L && secs > 0L -> "${mins}m ${secs}s"
        mins > 0L -> "${mins}m"
        else -> "${secs}s"
    }
}

@Composable
internal fun PlaylistGridCard(
    playlistName: String,
    firstVideo: DownloadTask?,
    videoCount: Int,
    activeCount: Int = 0,
    totalDurationMs: Long = 0L,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) AccentOrange else SurfaceBorder
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .background(SurfaceSlate)
            ) {
                PlaylistCoverThumbnail(
                    thumbnailUrl = firstVideo?.thumbnailUrl,
                    localVideoUri = if (firstVideo?.status == DownloadStatus.COMPLETED) firstVideo.savedUri else null,
                    modifier = Modifier.fillMaxSize()
                )

                // Subtle bottom scrim for readable duration/status overlay
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                            )
                        )
                )

                // Video count pill (top-start)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.66f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "$videoCount video${if (videoCount == 1) "" else "s"}",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Optional remove playlist button (top-end)
                if (onDelete != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.56f))
                            .clickable(onClick = onDelete),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Remove playlist",
                            tint = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }

                // Duration & active downloading badge (bottom-end)
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (activeCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(AccentPrimary.copy(alpha = 0.88f))
                                .padding(horizontal = 5.dp, vertical = 1.5.dp)
                        ) {
                            Text(
                                text = "$activeCount↓",
                                color = Color.White,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (totalDurationMs > 0L) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color.Black.copy(alpha = 0.72f))
                                .padding(horizontal = 5.dp, vertical = 1.5.dp)
                        ) {
                            Text(
                                text = formatPlaylistDuration(totalDurationMs),
                                color = Color.White,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    text = playlistName,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = if (videoCount == 0 && activeCount == 0) {
                        "Empty playlist"
                    } else {
                        "Movies/Brow/$playlistName"
                    },
                    color = TextTertiary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun PlaylistCoverThumbnail(
    thumbnailUrl: String?,
    localVideoUri: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val context = LocalContext.current
    var localBitmap by remember(localVideoUri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(localVideoUri) {
        if (!localVideoUri.isNullOrBlank()) {
            localBitmap = withContext(Dispatchers.IO) {
                var bmp: Bitmap? = null
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    bmp = try {
                        context.contentResolver.loadThumbnail(Uri.parse(localVideoUri), Size(480, 300), null)
                    } catch (_: Exception) {
                        null
                    }
                }
                if (bmp == null) {
                    val retriever = android.media.MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, Uri.parse(localVideoUri))
                        bmp = retriever.getFrameAtTime(500_000L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            ?: retriever.frameAtTime
                    } catch (_: Exception) {
                    } finally {
                        try {
                            retriever.release()
                        } catch (_: Exception) {
                        }
                    }
                }
                bmp
            }
        } else {
            localBitmap = null
        }
    }

    Box(
        modifier = modifier.background(if (contentScale == ContentScale.Fit) Color.Transparent else SurfaceSlate),
        contentAlignment = Alignment.Center
    ) {
        when {
            localBitmap != null -> {
                Image(
                    bitmap = localBitmap!!.asImageBitmap(),
                    contentDescription = "Playlist cover",
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize()
                )
            }
            !thumbnailUrl.isNullOrBlank() -> {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = "Playlist cover",
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = null,
                    tint = AccentPrimary.copy(alpha = 0.7f),
                    modifier = Modifier.size(30.dp)
                )
            }
        }
    }
}

/**
 * Phone-first touch controls for per-clip export metadata:
 * - Large green Sound icon that flips to red crossed-out when muted
 * - Large red Scissors icon (when no trim is active) that expands a touch-swipe
 *   timeline scrubber and turns green when a start/end cut is active
 */
@Composable
internal fun ExportSoundAndTrimControls(
    muteInExport: Boolean,
    onMuteChange: (Boolean) -> Unit,
    trimStartMs: Long,
    trimEndMs: Long,
    onTrimChange: (startMs: Long, endMs: Long) -> Unit,
    rotationDegrees: Int = 0,
    onRotateClockwise: (() -> Unit)? = null,
    durationMs: Long = 0L,
    trimExpanded: Boolean,
    onToggleTrimExpanded: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasTrim = trimStartMs > 0L || trimEndMs > 0L
    val normRotation = DownloadTask.normalizeRotationDegrees(rotationDegrees)
    val isRotated = normRotation != 0
    val trimSummary = when {
        trimStartMs > 0L && trimEndMs > 0L ->
            "+${DownloadTask.formatTrimSeconds(trimStartMs)} / -${DownloadTask.formatTrimSeconds(trimEndMs)}"
        trimStartMs > 0L ->
            "+${DownloadTask.formatTrimSeconds(trimStartMs)}"
        trimEndMs > 0L ->
            "-${DownloadTask.formatTrimSeconds(trimEndMs)}"
        else -> "No Trim"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Large, thumb-friendly toggle tiles side-by-side (Sound, Trim, Rotate)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Large Sound Toggle Tile (Green when sound ON -> Red crossed when muted)
            val soundColor = if (muteInExport) AccentRed else AccentGreen
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = soundColor.copy(alpha = 0.14f)
                ),
                border = BorderStroke(1.5.dp, soundColor.copy(alpha = 0.68f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(82.dp)
                    .clickable { onMuteChange(!muteInExport) }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (muteInExport) {
                            Icons.AutoMirrored.Filled.VolumeOff
                        } else {
                            Icons.AutoMirrored.Filled.VolumeUp
                        },
                        contentDescription = if (muteInExport) "Muted in export" else "Sound on in export",
                        tint = soundColor,
                        modifier = Modifier.size(30.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (muteInExport) "Muted" else "Sound On",
                        color = soundColor,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 2. Large Scissors Trim Tile (Red when no trim -> Green when trimmed)
            val trimColor = if (hasTrim) AccentGreen else AccentRed
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (hasTrim) {
                        AccentGreen.copy(alpha = 0.14f)
                    } else if (trimExpanded) {
                        AccentRed.copy(alpha = 0.16f)
                    } else {
                        AccentRed.copy(alpha = 0.10f)
                    }
                ),
                border = BorderStroke(
                    width = if (trimExpanded || hasTrim) 1.5.dp else 1.dp,
                    color = trimColor.copy(alpha = if (trimExpanded || hasTrim) 0.72f else 0.55f)
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(82.dp)
                    .clickable(onClick = onToggleTrimExpanded)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCut,
                        contentDescription = if (hasTrim) "Trim active" else "No trim",
                        tint = trimColor,
                        modifier = Modifier.size(30.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = trimSummary,
                        color = trimColor,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 3. Large Clockwise Rotate Tile (rotates 90° CW per tap)
            if (onRotateClockwise != null) {
                val rotateColor = if (isRotated) AccentPrimary else TextSecondary
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isRotated) {
                            AccentPrimary.copy(alpha = 0.16f)
                        } else {
                            SurfaceElevated
                        }
                    ),
                    border = BorderStroke(
                        width = if (isRotated) 1.5.dp else 1.dp,
                        color = if (isRotated) AccentPrimary.copy(alpha = 0.72f) else SurfaceBorder
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(82.dp)
                        .clickable(onClick = onRotateClockwise)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.RotateRight,
                            contentDescription = "Rotate clockwise",
                            tint = rotateColor,
                            modifier = Modifier.size(30.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isRotated) "${normRotation}°" else "Rotate",
                            color = rotateColor,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Expandable touch-and-swipe Trim panel
        AnimatedVisibility(visible = trimExpanded) {
            TouchTrimTimelineEditor(
                trimStartMs = trimStartMs,
                trimEndMs = trimEndMs,
                durationMs = durationMs,
                onTrimChange = onTrimChange
            )
        }
    }
}

@Composable
internal fun TouchTrimTimelineEditor(
    trimStartMs: Long,
    trimEndMs: Long,
    durationMs: Long,
    onTrimChange: (startMs: Long, endMs: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val hasTrim = trimStartMs > 0L || trimEndMs > 0L

    fun snapHalfSecond(sec: Float): Long =
        ((sec * 2f).roundToLong().coerceAtLeast(0L)) * 500L

    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(
            1.dp,
            if (hasTrim) AccentGreen.copy(alpha = 0.5f) else SurfaceBorder
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (durationMs >= 1000L) {
                // Visual dual-handle timeline scrubber when video duration is known
                val totalSec = (durationMs / 1000f).coerceAtLeast(1f)
                val minKeepMs = 500L.coerceAtMost(durationMs / 2L)
                val safeStartMs = trimStartMs.coerceIn(0L, (durationMs - minKeepMs).coerceAtLeast(0L))
                val safeEndMs = trimEndMs.coerceIn(0L, (durationMs - safeStartMs - minKeepMs).coerceAtLeast(0L))
                val keptMs = (durationMs - safeStartMs - safeEndMs).coerceAtLeast(minKeepMs)

                val startSec = safeStartMs / 1000f
                val endKeepSec = ((durationMs - safeEndMs) / 1000f).coerceIn(startSec, totalSec)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (safeStartMs > 0L) "Start +${DownloadTask.formatTrimSeconds(safeStartMs)}" else "Start 0s",
                        color = if (safeStartMs > 0L) AccentRed else TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (hasTrim) AccentGreen.copy(alpha = 0.16f) else SurfaceSlate)
                            .border(
                                1.dp,
                                if (hasTrim) AccentGreen.copy(alpha = 0.6f) else SurfaceBorder,
                                CircleShape
                            )
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Keep ${formatPlaylistDuration(keptMs)}",
                            color = if (hasTrim) AccentGreen else TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = if (safeEndMs > 0L) "End -${DownloadTask.formatTrimSeconds(safeEndMs)}" else "End 0s",
                        color = if (safeEndMs > 0L) AccentRed else TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Swipe left handle inward to trim start; swipe right handle inward to trim end
                RangeSlider(
                    value = startSec..endKeepSec,
                    onValueChange = { range ->
                        val nextStart = snapHalfSecond(range.start)
                            .coerceIn(0L, (durationMs - minKeepMs).coerceAtLeast(0L))
                        val nextKeepEnd = snapHalfSecond(range.endInclusive)
                            .coerceIn((nextStart + minKeepMs).coerceAtMost(durationMs), durationMs)
                        val nextEnd = (durationMs - nextKeepEnd).coerceAtLeast(0L)
                        onTrimChange(nextStart, nextEnd)
                    },
                    valueRange = 0f..totalSec,
                    colors = SliderDefaults.colors(
                        thumbColor = if (hasTrim) AccentGreen else TextPrimary,
                        activeTrackColor = AccentGreen,
                        inactiveTrackColor = AccentRed.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // Tactile fine-tune +/-0.5s buttons + Reset
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TrimNudgePill(
                            label = "-0.5s",
                            enabled = safeStartMs > 0L,
                            onClick = { onTrimChange((safeStartMs - 500L).coerceAtLeast(0L), safeEndMs) }
                        )
                        TrimNudgePill(
                            label = "+0.5s",
                            enabled = (safeStartMs + 500L + safeEndMs + minKeepMs) <= durationMs,
                            onClick = {
                                val next = (safeStartMs + 500L).coerceAtMost((durationMs - safeEndMs - minKeepMs).coerceAtLeast(0L))
                                onTrimChange(next, safeEndMs)
                            }
                        )
                    }

                    if (hasTrim) {
                        TrimNudgePill(
                            label = "Reset",
                            enabled = true,
                            accent = true,
                            onClick = { onTrimChange(0L, 0L) }
                        )
                    } else {
                        Text(
                            text = "Swipe handles to trim",
                            color = TextTertiary,
                            fontSize = 10.sp
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TrimNudgePill(
                            label = "+0.5s",
                            enabled = (safeStartMs + safeEndMs + 500L + minKeepMs) <= durationMs,
                            onClick = {
                                val next = (safeEndMs + 500L).coerceAtMost((durationMs - safeStartMs - minKeepMs).coerceAtLeast(0L))
                                onTrimChange(safeStartMs, next)
                            }
                        )
                        TrimNudgePill(
                            label = "-0.5s",
                            enabled = safeEndMs > 0L,
                            onClick = { onTrimChange(safeStartMs, (safeEndMs - 500L).coerceAtLeast(0L)) }
                        )
                    }
                }
            } else {
                // Unknown duration fallback: smooth swipe sliders for Start & End + instant preset chips
                val maxFallbackSec = 20f
                val startSec = (trimStartMs / 1000f).coerceIn(0f, maxFallbackSec)
                val endSec = (trimEndMs / 1000f).coerceIn(0f, maxFallbackSec)

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Cut from start",
                            color = TextSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (trimStartMs > 0L) "+${DownloadTask.formatTrimSeconds(trimStartMs)}" else "0s",
                            color = if (trimStartMs > 0L) AccentGreen else TextTertiary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Slider(
                        value = startSec,
                        onValueChange = { v -> onTrimChange(snapHalfSecond(v), trimEndMs) },
                        valueRange = 0f..maxFallbackSec,
                        colors = SliderDefaults.colors(
                            thumbColor = if (trimStartMs > 0L) AccentGreen else TextPrimary,
                            activeTrackColor = AccentGreen,
                            inactiveTrackColor = SurfaceBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0L, 1000L, 2000L, 3000L, 5000L).forEach { presetMs ->
                            val isSel = trimStartMs == presetMs
                            TrimNudgePill(
                                label = if (presetMs == 0L) "0s" else "+${presetMs / 1000}s",
                                enabled = true,
                                accent = isSel && presetMs > 0L,
                                onClick = { onTrimChange(presetMs, trimEndMs) }
                            )
                        }
                    }
                }

                HorizontalDivider(color = SurfaceBorder.copy(alpha = 0.6f))

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Cut from end",
                            color = TextSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (trimEndMs > 0L) "-${DownloadTask.formatTrimSeconds(trimEndMs)}" else "0s",
                            color = if (trimEndMs > 0L) AccentGreen else TextTertiary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Slider(
                        value = endSec,
                        onValueChange = { v -> onTrimChange(trimStartMs, snapHalfSecond(v)) },
                        valueRange = 0f..maxFallbackSec,
                        colors = SliderDefaults.colors(
                            thumbColor = if (trimEndMs > 0L) AccentGreen else TextPrimary,
                            activeTrackColor = AccentGreen,
                            inactiveTrackColor = SurfaceBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(0L, 1000L, 2000L, 3000L, 5000L).forEach { presetMs ->
                            val isSel = trimEndMs == presetMs
                            TrimNudgePill(
                                label = if (presetMs == 0L) "0s" else "-${presetMs / 1000}s",
                                enabled = true,
                                accent = isSel && presetMs > 0L,
                                onClick = { onTrimChange(trimStartMs, presetMs) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrimNudgePill(
    label: String,
    enabled: Boolean,
    accent: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                when {
                    accent -> AccentGreen.copy(alpha = 0.18f)
                    enabled -> SurfaceSlate
                    else -> SurfaceSlate.copy(alpha = 0.45f)
                }
            )
            .border(
                1.dp,
                if (accent) AccentGreen.copy(alpha = 0.65f) else SurfaceBorder,
                RoundedCornerShape(8.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = when {
                accent -> AccentGreen
                enabled -> TextPrimary
                else -> TextTertiary
            },
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
internal fun ClipExportMetadataDialog(
    task: DownloadTask,
    onSave: (muteInExport: Boolean, trimStartMs: Long, trimEndMs: Long, rotationDegrees: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var mute by remember(task.id) { mutableStateOf(task.muteInExport) }
    var trimStartMs by remember(task.id) { mutableStateOf(task.trimStartMs) }
    var trimEndMs by remember(task.id) { mutableStateOf(task.trimEndMs) }
    var rotationDegrees by remember(task.id) { mutableIntStateOf(task.normalizedRotationDegrees) }
    var displayRotation by remember(task.id) { mutableFloatStateOf(task.normalizedRotationDegrees.toFloat()) }
    var trimExpanded by remember(task.id) {
        mutableStateOf(task.trimStartMs > 0L || task.trimEndMs > 0L)
    }
    val animatedRotation by animateFloatAsState(
        targetValue = displayRotation,
        animationSpec = tween(durationMillis = 180),
        label = "clip_meta_rotate"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceSlate,
        title = {
            Column {
                Text(
                    text = "Export Clip Settings",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                Text(
                    text = task.title,
                    color = TextSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Live visual orientation preview that rotates clockwise in realtime on each tap
                if (!task.savedUri.isNullOrBlank() || !task.thumbnailUrl.isNullOrBlank()) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(136.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black)
                            .border(1.dp, SurfaceBorder, RoundedCornerShape(12.dp))
                            .clipToBounds(),
                        contentAlignment = Alignment.Center
                    ) {
                        val isQuarterTurn = rotationDegrees == 90 || rotationDegrees == 270
                        val previewW = if (isQuarterTurn) maxHeight else maxWidth
                        val previewH = if (isQuarterTurn) maxWidth else maxHeight
                        PlaylistCoverThumbnail(
                            thumbnailUrl = task.thumbnailUrl,
                            localVideoUri = task.savedUri,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .requiredSize(width = previewW, height = previewH)
                                .graphicsLayer {
                                    rotationZ = animatedRotation
                                }
                        )
                        if (rotationDegrees != 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(AccentPrimary.copy(alpha = 0.88f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "↻ ${rotationDegrees}°",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                ExportSoundAndTrimControls(
                    muteInExport = mute,
                    onMuteChange = { mute = it },
                    trimStartMs = trimStartMs,
                    trimEndMs = trimEndMs,
                    onTrimChange = { s, e ->
                        trimStartMs = s
                        trimEndMs = e
                    },
                    rotationDegrees = rotationDegrees,
                    onRotateClockwise = {
                        rotationDegrees = DownloadTask.nextClockwiseRotation(rotationDegrees)
                        displayRotation += 90f
                    },
                    durationMs = task.durationMs,
                    trimExpanded = trimExpanded,
                    onToggleTrimExpanded = { trimExpanded = !trimExpanded }
                )

                if (mute || trimStartMs > 0L || trimEndMs > 0L || rotationDegrees != 0) {
                    TextButton(
                        onClick = {
                            mute = false
                            trimStartMs = 0L
                            trimEndMs = 0L
                            rotationDegrees = 0
                            displayRotation = 0f
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Text("Reset all to original", color = TextSecondary, fontSize = 11.5.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(mute, trimStartMs, trimEndMs, rotationDegrees) },
                colors = ButtonDefaults.buttonColors(containerColor = AccentGreen, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}

/**
 * Partial-patch batch metadata editor shared by Video Studio and Playlists.
 * Any section left on "Keep" passes `null` so each clip's existing setting for that field is preserved.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BatchClipExportMetadataDialog(
    selectedCount: Int,
    onDismiss: () -> Unit,
    onApply: (
        muteInExport: Boolean?,
        trimStartMs: Long?,
        trimEndMs: Long?,
        rotationDegrees: Int?
    ) -> Unit
) {
    // null = Keep existing value on each clip
    var rotationPatch by remember { mutableStateOf<Int?>(null) }
    var mutePatch by remember { mutableStateOf<Boolean?>(null) }
    // 0 = Keep, 1 = Clear trim (0/0), 2 = Set custom start/end trim
    var trimMode by remember { mutableIntStateOf(0) }
    var trimStartMs by remember { mutableStateOf(0L) }
    var trimEndMs by remember { mutableStateOf(0L) }

    val hasAnyChange = rotationPatch != null || mutePatch != null || trimMode != 0

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceSlate,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Edit $selectedCount Video${if (selectedCount == 1) "" else "s"}",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                Text(
                    text = "Only changed fields apply — \"Keep\" preserves per-clip edits",
                    color = TextSecondary,
                    fontSize = 11.5.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Rotation
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Rotation", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val rotOptions: List<Pair<String, Int?>> = listOf(
                            "Keep" to null,
                            "0°" to 0,
                            "90°" to 90,
                            "180°" to 180,
                            "270°" to 270
                        )
                        rotOptions.forEach { (label, value) ->
                            val isSel = rotationPatch == value
                            val activeColor = if (value == null) TextPrimary else AccentPrimary
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) activeColor.copy(alpha = 0.22f) else SurfaceElevated)
                                    .border(
                                        1.dp,
                                        if (isSel) activeColor else SurfaceBorder,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { rotationPatch = value }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = if (value != null && value != 0) "↻ $label" else label,
                                    color = if (isSel) activeColor else TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // 2. Audio
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Export Audio", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val audioOptions: List<Triple<String, Boolean?, Color>> = listOf(
                            Triple("Keep", null, TextPrimary),
                            Triple("Sound On", false, AccentGreen),
                            Triple("Muted", true, AccentRed)
                        )
                        audioOptions.forEach { (label, value, activeColor) ->
                            val isSel = mutePatch == value
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) activeColor.copy(alpha = 0.2f) else SurfaceElevated)
                                    .border(
                                        1.dp,
                                        if (isSel) activeColor else SurfaceBorder,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { mutePatch = value }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (isSel) activeColor else TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // 3. Trim
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Trim", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val trimOptions = listOf(
                            Triple("Keep", 0, TextPrimary),
                            Triple("Clear", 1, AccentRed),
                            Triple("Set", 2, AccentGreen)
                        )
                        trimOptions.forEach { (label, mode, activeColor) ->
                            val isSel = trimMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) activeColor.copy(alpha = 0.2f) else SurfaceElevated)
                                    .border(
                                        1.dp,
                                        if (isSel) activeColor else SurfaceBorder,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { trimMode = mode }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (isSel) activeColor else TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }

                    if (trimMode == 2) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            BatchTrimStepper(
                                label = "Cut Start",
                                valueMs = trimStartMs,
                                onChange = { trimStartMs = it },
                                modifier = Modifier.weight(1f)
                            )
                            BatchTrimStepper(
                                label = "Cut End",
                                valueMs = trimEndMs,
                                onChange = { trimEndMs = it },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val outTrimStart: Long? = when (trimMode) {
                        1 -> 0L
                        2 -> trimStartMs.coerceAtLeast(0L)
                        else -> null
                    }
                    val outTrimEnd: Long? = when (trimMode) {
                        1 -> 0L
                        2 -> trimEndMs.coerceAtLeast(0L)
                        else -> null
                    }
                    onApply(mutePatch, outTrimStart, outTrimEnd, rotationPatch)
                },
                enabled = hasAnyChange,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentGreen,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Apply to $selectedCount", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun BatchTrimStepper(
    label: String,
    valueMs: Long,
    onChange: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceElevated)
            .border(1.dp, SurfaceBorder, RoundedCornerShape(10.dp))
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(label, color = TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = { onChange((valueMs - 500L).coerceAtLeast(0L)) },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(Icons.Default.Remove, "Decrease", tint = TextPrimary, modifier = Modifier.size(16.dp))
            }
            Text(
                text = DownloadTask.formatTrimSeconds(valueMs),
                color = AccentGreen,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            )
            IconButton(
                onClick = { onChange((valueMs + 500L).coerceAtMost(600_000L)) },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(Icons.Default.Add, "Increase", tint = TextPrimary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

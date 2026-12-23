package com.brow.browser.ui

import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.brow.browser.data.DetectedMedia
import com.brow.browser.data.DownloadStatus
import com.brow.browser.data.DownloadTask
import com.brow.browser.data.MediaKind
import com.brow.browser.download.HlsVariant
import com.brow.browser.ui.theme.AccentGreen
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
    FAILED("Failed")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaDownloaderSheet(
    detectedMedia: List<DetectedMedia>,
    hlsVariantsMap: Map<String, List<HlsVariant>>,
    downloads: List<DownloadTask>,
    onInspectHls: (DetectedMedia) -> Unit,
    onDownloadDirect: (DetectedMedia) -> Unit,
    onDownloadHls: (DetectedMedia, variantUrl: String, label: String) -> Unit,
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

    val activeCount = downloads.count {
        it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.MUXING || it.status == DownloadStatus.QUEUED
    }
    val doneCount = downloads.count { it.status == DownloadStatus.COMPLETED }
    val failedCount = downloads.count { it.status == DownloadStatus.FAILED }

    val filteredDownloads = remember(downloads, activeFilter) {
        when (activeFilter) {
            DownloadFilter.ALL -> downloads
            DownloadFilter.ACTIVE -> downloads.filter {
                it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.MUXING || it.status == DownloadStatus.QUEUED
            }
            DownloadFilter.DONE -> downloads.filter { it.status == DownloadStatus.COMPLETED }
            DownloadFilter.FAILED -> downloads.filter { it.status == DownloadStatus.FAILED }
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
                    text = "Movies/Brow  ·  $activeCount active  ·  $doneCount saved",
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
                            text = "On This Page (${detectedMedia.size})",
                            fontWeight = if (selectedTab == 0) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 13.sp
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
                            fontSize = 13.sp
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
                                                if (!media.qualityLabel.isNullOrBlank()) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(AccentPrimary.copy(alpha = 0.14f))
                                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                                    ) {
                                                        Text(
                                                            text = media.qualityLabel,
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
                                                        onDownloadHls(media, media.url, "")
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
                                                    Text("Save", fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        } else {
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                variants.forEach { v ->
                                                    Button(
                                                        onClick = {
                                                            onDownloadHls(media, v.url, v.resolution ?: "hls")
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
                                            Text("Save Video", fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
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
                                Text("Clear failed ($failedCount)", color = AccentRed, fontSize = 12.sp)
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
                                onRetry = { onRetryTask(task) },
                                onCancel = { onCancelTask(task.id) },
                                onRemove = { onRemoveTask(task.id) },
                                onPlay = { onOpenVideo(task) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadTask,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
    onPlay: () -> Unit
) {
    val isActive = task.status == DownloadStatus.DOWNLOADING ||
        task.status == DownloadStatus.MUXING ||
        task.status == DownloadStatus.QUEUED

    val statusColor = when (task.status) {
        DownloadStatus.COMPLETED -> AccentGreen
        DownloadStatus.FAILED -> AccentRed
        else -> AccentPrimary
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, SurfaceBorder),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = task.status == DownloadStatus.COMPLETED) { onPlay() }
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VideoThumbnailBox(
                    thumbnailUrl = task.thumbnailUrl,
                    localVideoUri = if (task.status == DownloadStatus.COMPLETED) task.savedUri else null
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
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = task.title,
                            color = TextPrimary,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = task.statusText,
                        color = statusColor,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (task.status == DownloadStatus.COMPLETED && task.savedUri != null) {
                    IconButton(onClick = onPlay, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = TextPrimary, modifier = Modifier.size(20.dp))
                    }
                }
                if (task.status == DownloadStatus.FAILED) {
                    IconButton(onClick = onRetry, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Refresh, contentDescription = "Retry", tint = TextPrimary, modifier = Modifier.size(18.dp))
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
private fun VideoThumbnailBox(
    thumbnailUrl: String?,
    localVideoUri: String?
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
                    modifier = Modifier.fillMaxSize()
                )
            }
            !thumbnailUrl.isNullOrBlank() -> {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = "Video thumbnail",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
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

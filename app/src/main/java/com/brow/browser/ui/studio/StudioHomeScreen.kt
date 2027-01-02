package com.brow.browser.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.brow.browser.data.DownloadTask
import com.brow.browser.data.PlaylistExportState
import com.brow.browser.ui.components.BrowDivider
import com.brow.browser.ui.components.BrowEmptyCard
import com.brow.browser.ui.components.BrowPrimaryButton
import com.brow.browser.ui.components.BrowSecondaryButton
import com.brow.browser.ui.components.BrowSectionHeader
import com.brow.browser.ui.components.MediaThumbnail
import com.brow.browser.ui.components.formatBytesCompact
import com.brow.browser.ui.components.formatClockTime
import com.brow.browser.ui.components.formatPlaylistDuration
import com.brow.browser.ui.components.isActiveDownload
import com.brow.browser.ui.components.isPlayableCompleted
import com.brow.browser.ui.media.ExportProgressBanner
import com.brow.browser.ui.media.PlaylistGridCard
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.BgObsidian
import com.brow.browser.ui.theme.BrowRadius
import com.brow.browser.ui.theme.ScrimHeavy
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.SurfaceSlate
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary

const val STUDIO_SCOPE_ALL = "__ALL_DOWNLOADED__"

@Composable
fun StudioHomeScreen(
    allDownloads: List<DownloadTask>,
    allPlayable: List<DownloadTask>,
    playlists: List<String>,
    lastOpenedPlaylist: String?,
    exportState: PlaylistExportState?,
    onOpenScope: (scope: String, autoPlay: Boolean, openExport: Boolean, initialClipId: String?) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onCancelExport: () -> Unit,
    onDismissExport: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Pre-group tasks once O(D)
    val tasksByPlaylist = remember(allDownloads) {
        allDownloads
            .filter { !it.playlistName.isNullOrBlank() }
            .groupBy { it.playlistName!!.lowercase() }
    }

    val heroPlaylist = remember(playlists, lastOpenedPlaylist, tasksByPlaylist) {
        val preferred = lastOpenedPlaylist?.takeIf { pref ->
            playlists.any { it.equals(pref, ignoreCase = true) }
        }
        preferred ?: playlists.firstOrNull { pl ->
            tasksByPlaylist[pl.lowercase()].orEmpty().any { it.isPlayableCompleted }
        } ?: playlists.firstOrNull()
    }

    val recentClips = remember(allPlayable) { allPlayable.take(10) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BgObsidian)
    ) {
        // Seamless OLED header extending behind status bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceSlate)
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(SurfaceElevated)
                        .border(1.dp, SurfaceBorder, CircleShape)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Studio",
                        tint = TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Video Studio",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${allPlayable.size} clip${if (allPlayable.size == 1) "" else "s"} · ${playlists.size} collection${if (playlists.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                BrowPrimaryButton(
                    text = "New",
                    icon = Icons.Default.Add,
                    onClick = onCreatePlaylistClick,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                )
            }
            BrowDivider()
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 158.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (exportState != null) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "export_banner") {
                    ExportProgressBanner(
                        state = exportState,
                        onCancel = onCancelExport,
                        onDismiss = onDismissExport
                    )
                }
            }

            // Streamlined Continue Working hero card (tapping card opens workbench; 2 clear actions: Play All + Combine)
            if (heroPlaylist != null) {
                val heroTasks = tasksByPlaylist[heroPlaylist.lowercase()].orEmpty().filter { it.isPlayableCompleted }
                if (heroTasks.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "hero_card") {
                        ContinueWorkingHeroCard(
                            playlistName = heroPlaylist,
                            clips = heroTasks,
                            onOpen = { onOpenScope(heroPlaylist, false, false, null) },
                            onPlayAll = { onOpenScope(heroPlaylist, true, false, null) },
                            onCombine = { onOpenScope(heroPlaylist, false, true, null) }
                        )
                    }
                }
            }

            // Collections section header
            item(span = { GridItemSpan(maxLineSpan) }, key = "collections_header") {
                BrowSectionHeader(
                    title = "Collections",
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (playlists.isEmpty() && allPlayable.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "empty_studio") {
                    BrowEmptyCard(
                        icon = Icons.Default.VideoLibrary,
                        title = "Start your first video collection",
                        subtitle = "Save clips from any site as you browse, then arrange, trim, rotate, and export them into one smooth video.",
                        action = {
                            BrowPrimaryButton(
                                text = "Create Collection",
                                icon = Icons.Default.Add,
                                onClick = onCreatePlaylistClick
                            )
                        }
                    )
                }
            } else {
                // "All Videos" quick access tile
                if (allPlayable.isNotEmpty()) {
                    item(key = "scope_all") {
                        PlaylistGridCard(
                            name = "All Saved Videos",
                            clipCount = allPlayable.size,
                            totalDurationMs = allPlayable.sumOf { it.effectiveExportDurationMs() },
                            totalSizeBytes = allPlayable.sumOf { it.fileSizeBytes },
                            coverTask = allPlayable.firstOrNull(),
                            onClick = { onOpenScope(STUDIO_SCOPE_ALL, false, false, null) }
                        )
                    }
                }

                items(playlists, key = { "pl_${it.lowercase()}" }) { plName ->
                    val plTasks = tasksByPlaylist[plName.lowercase()].orEmpty()
                    val playable = plTasks.filter { it.isPlayableCompleted }
                    val activeCount = plTasks.count { it.isActiveDownload }
                    PlaylistGridCard(
                        name = plName,
                        clipCount = playable.size.takeIf { it > 0 } ?: plTasks.size,
                        totalDurationMs = playable.sumOf { it.effectiveExportDurationMs() },
                        totalSizeBytes = playable.sumOf { it.fileSizeBytes },
                        activeCount = activeCount,
                        coverTask = playable.firstOrNull() ?: plTasks.firstOrNull(),
                        onClick = { onOpenScope(plName, false, false, null) }
                    )
                }
            }

            // Recent clips strip cleanly positioned below collections so collections stay above the fold
            if (recentClips.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "recent_header") {
                    BrowSectionHeader(
                        title = "Recently Added",
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                item(span = { GridItemSpan(maxLineSpan) }, key = "recent_strip") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        items(recentClips, key = { "rec_${it.id}" }) { clip ->
                            RecentClipTile(
                                clip = clip,
                                onClick = {
                                    val scope = clip.playlistName?.takeIf { it.isNotBlank() } ?: STUDIO_SCOPE_ALL
                                    onOpenScope(scope, true, false, clip.id)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueWorkingHeroCard(
    playlistName: String,
    clips: List<DownloadTask>,
    onOpen: () -> Unit,
    onPlayAll: () -> Unit,
    onCombine: () -> Unit
) {
    val cover = clips.firstOrNull()
    val totalMs = remember(clips) { clips.sumOf { it.effectiveExportDurationMs() } }
    val totalBytes = remember(clips) { clips.sumOf { it.fileSizeBytes } }
    val shape = RoundedCornerShape(BrowRadius.xl)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onOpen),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, SurfaceBorder)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
            ) {
                MediaThumbnail(
                    savedUri = cover?.savedUri,
                    fallbackPosterUrl = cover?.thumbnailUrl,
                    rotationDegrees = cover?.normalizedRotationDegrees ?: 0,
                    cornerRadius = 0.dp,
                    borderColor = Color.Transparent,
                    decodeWidthPx = 640,
                    decodeHeightPx = 360,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to ScrimHeavy.copy(alpha = 0.25f),
                                0.55f to ScrimHeavy.copy(alpha = 0.55f),
                                1f to SurfaceElevated
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "CONTINUE WORKING",
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentPrimary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = playlistName,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("${clips.size} clip${if (clips.size == 1) "" else "s"}")
                            if (totalMs > 0L) append(" · ${formatPlaylistDuration(totalMs)}")
                            if (totalBytes > 0L) append(" · ${formatBytesCompact(totalBytes)}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BrowSecondaryButton(
                    text = "Play All",
                    icon = Icons.Default.PlayArrow,
                    onClick = onPlayAll,
                    modifier = Modifier.weight(1f)
                )
                BrowPrimaryButton(
                    text = "Combine",
                    icon = Icons.Default.MovieCreation,
                    onClick = onCombine,
                    modifier = Modifier.weight(1.15f)
                )
            }
        }
    }
}

@Composable
private fun RecentClipTile(
    clip: DownloadTask,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(136.dp)
            .clip(RoundedCornerShape(BrowRadius.md))
            .clickable(onClick = onClick)
    ) {
        MediaThumbnail(
            savedUri = clip.savedUri,
            fallbackPosterUrl = clip.thumbnailUrl,
            rotationDegrees = clip.normalizedRotationDegrees,
            cornerRadius = BrowRadius.md,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
        ) {
            if (clip.durationMs > 0L) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(ScrimHeavy)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = formatClockTime(clip.effectiveExportDurationMs()),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary
                    )
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = clip.title,
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        clip.playlistName?.takeIf { it.isNotBlank() }?.let { pl ->
            Text(
                text = pl,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

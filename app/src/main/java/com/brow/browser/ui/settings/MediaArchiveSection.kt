package com.brow.browser.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.brow.browser.data.ArchivedPlaylistEntry
import com.brow.browser.data.ArchivedVideoEntry
import com.brow.browser.ui.components.BrowPillChip
import com.brow.browser.ui.components.BrowTextField
import com.brow.browser.ui.components.MediaThumbnail
import com.brow.browser.ui.components.formatBytesCompact
import com.brow.browser.ui.components.formatDisplayUrl
import com.brow.browser.ui.components.formatPlaylistDuration
import com.brow.browser.ui.theme.AccentGold
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.AccentRed
import com.brow.browser.ui.theme.BrowRadius
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceHover
import com.brow.browser.ui.theme.SurfaceSlate
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary
import com.brow.browser.ui.theme.TextTertiary

private enum class ArchiveFilter(val label: String) {
    ALL("All"),
    PLAYLISTS("Collections"),
    VIDEOS("Videos")
}

@Composable
fun ExpandableMediaArchiveSection(
    archivedVideos: List<ArchivedVideoEntry>,
    archivedPlaylists: List<ArchivedPlaylistEntry>,
    onOpenUrl: (String) -> Unit,
    onCopyUrl: (String) -> Unit,
    onDeleteVideo: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onClearArchive: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(ArchiveFilter.ALL) }
    var expandedPlaylistIds by remember { mutableStateOf(emptySet<String>()) }

    val totalCount = archivedVideos.size + archivedPlaylists.sumOf { it.videos.size }
    val q = query.trim().lowercase()

    val filteredPlaylists = remember(archivedPlaylists, q, filter) {
        if (filter == ArchiveFilter.VIDEOS) emptyList()
        else if (q.isEmpty()) archivedPlaylists
        else archivedPlaylists.filter { pl ->
            pl.playlistName.lowercase().contains(q) ||
                pl.videos.any { it.title.lowercase().contains(q) || it.videoUrl.lowercase().contains(q) }
        }
    }

    val filteredVideos = remember(archivedVideos, q, filter) {
        if (filter == ArchiveFilter.PLAYLISTS) emptyList()
        else if (q.isEmpty()) archivedVideos
        else archivedVideos.filter { v ->
            v.title.lowercase().contains(q) ||
                v.videoUrl.lowercase().contains(q) ||
                v.pageUrl.lowercase().contains(q)
        }
    }

    SettingsExpandableGroup(
        title = "Archived Videos & Links",
        count = totalCount,
        expanded = expanded,
        onToggleExpanded = { expanded = !expanded },
        clearLabel = "Clear",
        onClearConfirmed = onClearArchive
    ) {
        if (totalCount == 0) {
            Text(
                text = "Archived videos and collections are saved here so you can free device storage without losing their links.",
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary,
                modifier = Modifier.padding(vertical = 4.dp)
            )
            return@SettingsExpandableGroup
        }

        BrowTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = "Search archived titles or URLs",
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(18.dp))
            }
        )

        Spacer(Modifier.height(6.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ArchiveFilter.entries.forEach { f ->
                BrowPillChip(
                    label = f.label,
                    selected = filter == f,
                    onClick = { filter = f }
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        filteredPlaylists.forEach { pl ->
            val isOpen = pl.id in expandedPlaylistIds
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(BrowRadius.md))
                    .background(SurfaceSlate)
                    .border(1.dp, SurfaceBorder, RoundedCornerShape(BrowRadius.md))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            expandedPlaylistIds = if (isOpen) expandedPlaylistIds - pl.id else expandedPlaylistIds + pl.id
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.VideoLibrary,
                        contentDescription = null,
                        tint = AccentGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pl.playlistName,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${pl.videos.size} video${if (pl.videos.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable { onDeletePlaylist(pl.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Delete archived collection",
                            tint = AccentRed,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Icon(
                        imageVector = if (isOpen) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                if (isOpen) {
                    pl.videos.forEach { entry ->
                        ArchivedVideoRow(
                            entry = entry,
                            onOpen = { onOpenUrl(entry.pageUrl.takeIf { it.isNotBlank() } ?: entry.videoUrl) },
                            onCopy = { onCopyUrl(entry.pageUrl.takeIf { it.isNotBlank() } ?: entry.videoUrl) },
                            onDelete = null
                        )
                    }
                }
            }
        }

        filteredVideos.forEach { entry ->
            ArchivedVideoRow(
                entry = entry,
                onOpen = { onOpenUrl(entry.pageUrl.takeIf { it.isNotBlank() } ?: entry.videoUrl) },
                onCopy = { onCopyUrl(entry.pageUrl.takeIf { it.isNotBlank() } ?: entry.videoUrl) },
                onDelete = { onDeleteVideo(entry.id) }
            )
        }
    }
}

@Composable
private fun ArchivedVideoRow(
    entry: ArchivedVideoEntry,
    onOpen: () -> Unit,
    onCopy: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(BrowRadius.sm))
            .background(SurfaceHover.copy(alpha = 0.6f))
            .clickable(onClick = onOpen)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MediaThumbnail(
            savedUri = null,
            fallbackPosterUrl = entry.thumbnailUrl,
            cornerRadius = 6.dp,
            modifier = Modifier.size(width = 58.dp, height = 38.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val meta = buildList {
                if (entry.durationMs > 0L) add(formatPlaylistDuration(entry.durationMs))
                if (!entry.qualityLabel.isNullOrBlank()) add(entry.qualityLabel)
            }.joinToString(" · ")
            Text(
                text = meta.ifBlank { formatDisplayUrl(entry.pageUrl.ifBlank { entry.videoUrl }) },
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable(onClick = onCopy),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.ContentCopy, contentDescription = "Copy link", tint = TextSecondary, modifier = Modifier.size(15.dp))
        }
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable(onClick = onOpen),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open", tint = AccentPrimary, modifier = Modifier.size(15.dp))
        }
        if (onDelete != null) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = AccentRed, modifier = Modifier.size(15.dp))
            }
        }
    }
}

package com.brow.browser.ui.downloader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.brow.browser.data.DownloadTask
import com.brow.browser.ui.components.BrowEmptyCard
import com.brow.browser.ui.components.BrowPrimaryButton
import com.brow.browser.ui.components.isActiveDownload
import com.brow.browser.ui.components.isPlayableCompleted
import com.brow.browser.ui.media.PlaylistGridCard
import com.brow.browser.ui.theme.TextSecondary

/**
 * Tab 2a: Pre-grouped O(D) Collections Grid using flagship PlaylistGridCard.
 */
@Composable
fun PlaylistsBrowserTab(
    playlists: List<String>,
    downloads: List<DownloadTask>,
    onSelectPlaylist: (String) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onDeletePlaylistClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    // Pre-group downloads once per list change (O(D) instead of O(P * D) per recomposition)
    val tasksByPlaylist = remember(downloads) {
        downloads
            .filter { !it.playlistName.isNullOrBlank() }
            .groupBy { it.playlistName!!.lowercase() }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (playlists.isEmpty()) {
                    "Organize clips & export combined videos"
                } else {
                    "${playlists.size} collection${if (playlists.size == 1) "" else "s"}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            BrowPrimaryButton(
                text = "New",
                icon = Icons.Default.Add,
                onClick = onCreatePlaylistClick,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
            )
        }

        if (playlists.isEmpty()) {
            BrowEmptyCard(
                icon = Icons.Default.VideoLibrary,
                title = "No video collections yet",
                subtitle = "Create a collection to group saved videos, trim or rotate clips, and combine them into one seamless video.",
                action = {
                    BrowPrimaryButton(
                        text = "Create Collection",
                        icon = Icons.Default.Add,
                        onClick = onCreatePlaylistClick
                    )
                }
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 152.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(playlists, key = { it.lowercase() }) { name ->
                    val plTasks = tasksByPlaylist[name.lowercase()].orEmpty()
                    val playable = plTasks.filter { it.isPlayableCompleted }
                    val activeCount = plTasks.count { it.isActiveDownload }
                    val totalDurationMs = playable.sumOf { it.effectiveExportDurationMs() }
                    val totalSizeBytes = playable.sumOf { it.fileSizeBytes }
                    val coverTask = playable.firstOrNull() ?: plTasks.firstOrNull()

                    PlaylistGridCard(
                        name = name,
                        clipCount = playable.size.takeIf { it > 0 } ?: plTasks.size,
                        totalDurationMs = totalDurationMs,
                        totalSizeBytes = totalSizeBytes,
                        activeCount = activeCount,
                        coverTask = coverTask,
                        onClick = { onSelectPlaylist(name) },
                        onDelete = { onDeletePlaylistClick(name) }
                    )
                }
            }
        }
    }
}

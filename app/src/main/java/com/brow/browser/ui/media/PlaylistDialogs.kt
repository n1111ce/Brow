package com.brow.browser.ui.media

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.brow.browser.data.DownloadTask
import com.brow.browser.download.ExportAspectRatio
import com.brow.browser.download.ExportBitrateTier
import com.brow.browser.download.ExportQuality
import com.brow.browser.download.PlaylistExporter
import com.brow.browser.ui.PlaylistSortMode
import com.brow.browser.ui.components.BrowAlertDialog
import com.brow.browser.ui.components.BrowBottomSheet
import com.brow.browser.ui.components.BrowDestructiveButton
import com.brow.browser.ui.components.BrowDivider
import com.brow.browser.ui.components.BrowPillChip
import com.brow.browser.ui.components.BrowPrimaryButton
import com.brow.browser.ui.components.BrowSecondaryButton
import com.brow.browser.ui.components.BrowSectionHeader
import com.brow.browser.ui.components.BrowSheetHeader
import com.brow.browser.ui.components.BrowTextField
import com.brow.browser.ui.components.MediaThumbnail
import com.brow.browser.ui.components.formatBytesCompact
import com.brow.browser.ui.components.formatPlaylistDuration
import com.brow.browser.ui.theme.AccentGold
import com.brow.browser.ui.theme.AccentOrange
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.AccentRed
import com.brow.browser.ui.theme.BgObsidian
import com.brow.browser.ui.theme.BrowRadius
import com.brow.browser.ui.theme.PillShape
import com.brow.browser.ui.theme.ScrimHeavy
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.SurfaceHover
import com.brow.browser.ui.theme.SurfaceSlate
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary
import com.brow.browser.ui.theme.TextTertiary

/**
 * Unified Create Playlist dialog shared by Downloader & Video Studio.
 */
@Composable
fun CreatePlaylistDialog(
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    val trimmed = name.trim()

    BrowAlertDialog(
        onDismissRequest = onDismiss,
        title = "New Collection",
        confirmButton = {
            BrowPrimaryButton(
                text = "Create",
                enabled = trimmed.isNotEmpty(),
                onClick = {
                    if (trimmed.isNotEmpty()) {
                        onCreate(trimmed)
                        onDismiss()
                    }
                }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    ) {
        Text(
            text = "Group videos together to play seamlessly or export into a single combined video.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Spacer(Modifier.height(12.dp))
        BrowTextField(
            value = name,
            onValueChange = { name = it },
            label = "Collection name",
            placeholder = "e.g. Highlights, Clips, Favorites"
        )
    }
}

/**
 * Unified Move Selected Clips dialog: filters out the current collection,
 * lets the user tap an existing collection or create a new one inline.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoveToPlaylistDialog(
    selectedCount: Int,
    playlists: List<String>,
    currentPlaylistName: String?,
    onMoveToPlaylist: (String) -> Unit,
    onCreateAndMove: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    val destinations = remember(playlists, currentPlaylistName) {
        playlists.filterNot {
            !currentPlaylistName.isNullOrBlank() && it.equals(currentPlaylistName, ignoreCase = true)
        }
    }
    val trimmed = newName.trim()

    BrowAlertDialog(
        onDismissRequest = onDismiss,
        title = if (selectedCount == 1) "Move 1 Video" else "Move $selectedCount Videos",
        confirmButton = {
            if (trimmed.isNotEmpty()) {
                BrowPrimaryButton(
                    text = "Create & Move",
                    icon = Icons.Default.Add,
                    onClick = {
                        onCreateAndMove(trimmed)
                        onDismiss()
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    ) {
        if (destinations.isNotEmpty()) {
            Text(
                text = "Tap a destination collection:",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                destinations.forEach { target ->
                    BrowPillChip(
                        label = target,
                        selected = false,
                        onClick = {
                            onMoveToPlaylist(target)
                            onDismiss()
                        },
                        unselectedContainerColor = SurfaceElevated,
                        unselectedContentColor = TextPrimary
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            BrowDivider()
            Spacer(Modifier.height(12.dp))
        }

        BrowTextField(
            value = newName,
            onValueChange = { newName = it },
            label = "Or create new collection",
            placeholder = "Enter collection name"
        )
    }
}

/**
 * Unified Archive / Delete confirmation dialog for a single video or an entire collection.
 * Stacked full-width action buttons guarantee clean layout on every screen width.
 */
@Composable
fun ArchiveConfirmDialog(
    title: String,
    message: String,
    archiveLabel: String,
    deleteLabel: String,
    onArchive: () -> Unit,
    onDeletePermanently: () -> Unit,
    onDismiss: () -> Unit
) {
    BrowAlertDialog(
        onDismissRequest = onDismiss,
        title = title,
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        Spacer(Modifier.height(16.dp))
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BrowPrimaryButton(
                text = archiveLabel,
                icon = Icons.Default.Archive,
                containerColor = AccentGold,
                contentColor = BgObsidian,
                shape = RoundedCornerShape(BrowRadius.md),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onArchive()
                    onDismiss()
                }
            )
            BrowDestructiveButton(
                text = deleteLabel,
                icon = Icons.Default.DeleteForever,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onDeletePermanently()
                    onDismiss()
                }
            )
        }
    }
}

/**
 * Unified Combined Video Export Sheet shared by Downloader and Video Studio.
 * Scrollable, high-contrast, shows exact scope (Selected vs All), optional interactive clip strip,
 * aspect/quality/bitrate presets, accurate size estimate, and Preview + Export actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CombinedExportSheet(
    playlistName: String,
    allClips: List<DownloadTask>,
    selectedClips: List<DownloadTask> = emptyList(),
    initialAspect: ExportAspectRatio = PlaylistExporter.recommendedAspectRatio(allClips),
    initialQuality: ExportQuality = ExportQuality.Q_1080P,
    initialBitrate: ExportBitrateTier = ExportBitrateTier.BALANCED,
    sortMode: PlaylistSortMode? = null,
    sortAscending: Boolean = false,
    onSelectSortMode: ((PlaylistSortMode) -> Unit)? = null,
    onRandomize: (() -> Unit)? = null,
    onClipTap: ((DownloadTask) -> Unit)? = null,
    onPreviewOutput: ((aspect: ExportAspectRatio, clips: List<DownloadTask>) -> Unit)? = null,
    onStartExport: (
        orderedClips: List<DownloadTask>,
        aspect: ExportAspectRatio,
        quality: ExportQuality,
        bitrate: ExportBitrateTier
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val hasSelectionScope = selectedClips.isNotEmpty() && selectedClips.size < allClips.size
    var useSelectedOnly by remember(selectedClips.size, allClips.size) {
        mutableStateOf(hasSelectionScope)
    }
    val activeClips = if (hasSelectionScope && useSelectedOnly) selectedClips else allClips

    val recommendedAspect = remember(activeClips) {
        PlaylistExporter.recommendedAspectRatio(activeClips)
    }
    var selectedAspect by remember(playlistName) { mutableStateOf(initialAspect) }
    var selectedQuality by remember(playlistName) { mutableStateOf(initialQuality) }
    var selectedBitrate by remember(playlistName) { mutableStateOf(initialBitrate) }

    val totalEffectiveMs = remember(activeClips) {
        activeClips.sumOf { it.effectiveExportDurationMs() }
    }
    val hasAnyAudio = remember(activeClips) {
        activeClips.any { !it.muteInExport && it.hasAudio != false }
    }
    val (outW, outH) = remember(selectedAspect, selectedQuality) {
        PlaylistExporter.computeDimensions(selectedAspect, selectedQuality)
    }
    val estimatedBytes = remember(totalEffectiveMs, selectedQuality, selectedBitrate, hasAnyAudio) {
        PlaylistExporter.estimateSizeBytes(totalEffectiveMs, selectedQuality, selectedBitrate, hasAnyAudio)
    }

    BrowBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            BrowSheetHeader(
                title = "Combine & Export",
                subtitle = "$playlistName · ${activeClips.size} clip${if (activeClips.size == 1) "" else "s"} · ${formatPlaylistDuration(totalEffectiveMs)}",
                onClose = onDismiss
            )

            // Explicit scope switch when clips are selected (eliminates silent selected-only confusion)
            if (hasSelectionScope) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BrowPillChip(
                        label = "Selected (${selectedClips.size})",
                        selected = useSelectedOnly,
                        onClick = { useSelectedOnly = true },
                        modifier = Modifier.weight(1f)
                    )
                    BrowPillChip(
                        label = "All clips (${allClips.size})",
                        selected = !useSelectedOnly,
                        onClick = { useSelectedOnly = false },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Output summary card (resolution, duration, estimated size)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(BrowRadius.md),
                colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                border = BorderStroke(1.dp, SurfaceBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "${outW} × ${outH} MP4",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${selectedAspect.label} · ${selectedAspect.subtitle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (estimatedBytes > 0L) "~${formatBytesCompact(estimatedBytes)}" else "Estimating",
                            style = MaterialTheme.typography.titleSmall,
                            color = AccentPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (hasAnyAudio) "Video + Audio" else "Silent Video",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            // Optional interactive clip order strip + shuffle
            if (activeClips.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BrowSectionHeader(
                        title = "Clip Order (${activeClips.size})",
                        trailing = if (onRandomize != null) {
                            {
                                Row(
                                    modifier = Modifier
                                        .clip(PillShape)
                                        .background(SurfaceElevated)
                                        .border(1.dp, SurfaceBorder, PillShape)
                                        .clickable(onClick = onRandomize)
                                        .padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Casino,
                                        contentDescription = null,
                                        tint = AccentPrimary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        "Shuffle",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextPrimary
                                    )
                                }
                            }
                        } else null
                    )

                    if (sortMode != null && onSelectSortMode != null) {
                        SortModeBar(
                            activeMode = sortMode,
                            ascending = sortAscending,
                            onSelectMode = onSelectSortMode
                        )
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        itemsIndexed(activeClips, key = { idx, t -> "${t.id}_$idx" }) { idx, clip ->
                            Box(
                                modifier = Modifier
                                    .width(86.dp)
                                    .height(54.dp)
                                    .clip(RoundedCornerShape(BrowRadius.sm))
                                    .then(
                                        if (onClipTap != null) {
                                            Modifier.clickable { onClipTap(clip) }
                                        } else Modifier
                                    )
                            ) {
                                MediaThumbnail(
                                    savedUri = clip.savedUri,
                                    fallbackPosterUrl = clip.thumbnailUrl,
                                    rotationDegrees = clip.normalizedRotationDegrees,
                                    cornerRadius = BrowRadius.sm,
                                    decodeWidthPx = 220,
                                    decodeHeightPx = 150,
                                    modifier = Modifier.matchParentSize()
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(4.dp)
                                            .clip(CircleShape)
                                            .background(ScrimHeavy)
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = "${idx + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextPrimary
                                        )
                                    }
                                    if (clip.hasExportEdits) {
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(3.dp)
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(ScrimHeavy)
                                                .padding(horizontal = 4.dp, vertical = 2.dp),
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            if (clip.muteInExport) {
                                                Icon(
                                                    Icons.AutoMirrored.Filled.VolumeOff,
                                                    contentDescription = null,
                                                    tint = AccentRed,
                                                    modifier = Modifier.size(10.dp)
                                                )
                                            }
                                            if (clip.trimStartMs > 0L || clip.trimEndMs > 0L) {
                                                Icon(
                                                    Icons.Default.ContentCut,
                                                    contentDescription = null,
                                                    tint = AccentOrange,
                                                    modifier = Modifier.size(10.dp)
                                                )
                                            }
                                            if (clip.normalizedRotationDegrees != 0) {
                                                Icon(
                                                    Icons.AutoMirrored.Filled.RotateRight,
                                                    contentDescription = null,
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
                }
            }

            // Aspect ratio presets
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BrowSectionHeader(
                    title = "Aspect Ratio",
                    trailing = {
                        Text(
                            text = "Best match: ${recommendedAspect.label}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextTertiary
                        )
                    }
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ExportAspectRatio.entries.size) { index ->
                        val preset = ExportAspectRatio.entries[index]
                        val isSelected = selectedAspect == preset
                        val isRec = preset == recommendedAspect
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(BrowRadius.md))
                                .background(if (isSelected) TextPrimary else SurfaceElevated)
                                .border(
                                    width = 1.dp,
                                    color = when {
                                        isSelected -> Color.Transparent
                                        isRec -> AccentPrimary.copy(alpha = 0.5f)
                                        else -> SurfaceBorder
                                    },
                                    shape = RoundedCornerShape(BrowRadius.md)
                                )
                                .clickable { selectedAspect = preset }
                                .padding(horizontal = 13.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isSelected) BgObsidian else TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = preset.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) BgObsidian.copy(alpha = 0.7f) else TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Resolution & Bitrate
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BrowSectionHeader(title = "Resolution")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExportQuality.entries.forEach { quality ->
                        BrowPillChip(
                            label = quality.label,
                            selected = selectedQuality == quality,
                            onClick = { selectedQuality = quality },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BrowSectionHeader(title = "Bitrate Quality")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExportBitrateTier.entries.forEach { tier ->
                        BrowPillChip(
                            label = tier.label,
                            selected = selectedBitrate == tier,
                            onClick = { selectedBitrate = tier },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Actions row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (onPreviewOutput != null) {
                    BrowSecondaryButton(
                        text = "Preview",
                        icon = Icons.Default.PlayArrow,
                        enabled = activeClips.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onPreviewOutput(selectedAspect, activeClips)
                            onDismiss()
                        }
                    )
                }
                BrowPrimaryButton(
                    text = "Export Video",
                    icon = Icons.Default.MovieCreation,
                    enabled = activeClips.isNotEmpty(),
                    modifier = Modifier.weight(1.4f),
                    onClick = {
                        onStartExport(activeClips, selectedAspect, selectedQuality, selectedBitrate)
                        onDismiss()
                    }
                )
            }
        }
    }
}

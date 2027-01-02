package com.brow.browser.ui.browser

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.VideoSettings
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.brow.browser.data.DownloadIssueEvent
import com.brow.browser.data.DownloadTask
import com.brow.browser.data.LinkContextMenuData
import com.brow.browser.download.HlsVariant
import com.brow.browser.ui.BrowViewModel
import com.brow.browser.ui.components.BrowAlertDialog
import com.brow.browser.ui.components.BrowBottomSheet
import com.brow.browser.ui.components.BrowDivider
import com.brow.browser.ui.components.BrowFloatingBanner
import com.brow.browser.ui.components.BrowPillChip
import com.brow.browser.ui.components.BrowPrimaryButton
import com.brow.browser.ui.components.BrowSheetHeader
import com.brow.browser.ui.components.BrowTextField
import com.brow.browser.ui.components.formatDisplayUrl
import com.brow.browser.ui.components.isActiveDownload
import com.brow.browser.ui.components.isPlayableCompleted
import com.brow.browser.ui.media.ExportSoundAndTrimControls
import com.brow.browser.ui.media.PlaylistGridCard
import com.brow.browser.ui.theme.AccentGold
import com.brow.browser.ui.theme.AccentGreen
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.AccentRed
import com.brow.browser.ui.theme.BgObsidian
import com.brow.browser.ui.theme.BrowRadius
import com.brow.browser.ui.theme.PillShape
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.SurfaceHover
import com.brow.browser.ui.theme.SurfaceSlate
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary
import com.brow.browser.ui.theme.TextTertiary

/**
 * Deduplicated Browser Page & Link Context Menu Bottom Sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserContextMenuSheet(
    menu: LinkContextMenuData,
    activePageUrl: String,
    activePageTitle: String,
    isCurrentSiteDesktop: Boolean,
    isCurrentSiteChromeMode: Boolean,
    isVideoTarget: Boolean,
    onOpenInNewTab: (String) -> Unit,
    onOpenInBackgroundTab: (String) -> Unit,
    onPlayInBuiltInPlayer: (String) -> Unit,
    onSaveToList: (url: String, title: String) -> Unit,
    onCopyUrl: (String) -> Unit,
    onShareUrl: (String, String?) -> Unit,
    onToggleDesktopSite: () -> Unit,
    onToggleChromeMode: () -> Unit,
    onMarkSiteAsAd: () -> Unit,
    onDismiss: () -> Unit
) {
    val targetUrl = menu.linkUrl?.takeIf { it.isNotBlank() }
        ?: menu.srcUrl?.takeIf { it.isNotBlank() }
        ?: activePageUrl
    val targetTitle = menu.title?.takeIf { it.isNotBlank() } ?: activePageTitle
    val isBlank = menu.isBlankPageMenu

    BrowBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BrowSheetHeader(
                title = if (isBlank) targetTitle.ifBlank { "Page Actions" } else targetTitle.ifBlank { "Link" },
                subtitle = formatDisplayUrl(targetUrl),
                onClose = onDismiss
            )

            BrowDivider(modifier = Modifier.padding(vertical = 4.dp))

            if (!isBlank && targetUrl.isNotBlank()) {
                ContextMenuRow(Icons.AutoMirrored.Filled.OpenInNew, "Open in new tab") {
                    onOpenInNewTab(targetUrl)
                    onDismiss()
                }
                ContextMenuRow(Icons.Default.Add, "Open in background tab") {
                    onOpenInBackgroundTab(targetUrl)
                    onDismiss()
                }
                if (isVideoTarget) {
                    ContextMenuRow(Icons.Default.PlayArrow, "Play in floating player", tint = AccentGreen) {
                        onPlayInBuiltInPlayer(targetUrl)
                        onDismiss()
                    }
                }
            }

            if (targetUrl.isNotBlank()) {
                ContextMenuRow(Icons.Default.Star, "Save to shortcut list", tint = AccentGold) {
                    onSaveToList(targetUrl, targetTitle)
                    onDismiss()
                }
                ContextMenuRow(Icons.Default.ContentCopy, "Copy link") {
                    onCopyUrl(targetUrl)
                    onDismiss()
                }
                ContextMenuRow(Icons.Default.Share, "Share link") {
                    onShareUrl(targetUrl, targetTitle)
                    onDismiss()
                }
            }

            BrowDivider(modifier = Modifier.padding(vertical = 4.dp))

            ContextMenuRow(
                icon = Icons.Default.DesktopWindows,
                label = if (isCurrentSiteDesktop) "Switch to mobile view" else "Request desktop site",
                tint = if (isCurrentSiteDesktop) AccentPrimary else TextPrimary
            ) {
                onToggleDesktopSite()
                onDismiss()
            }

            ContextMenuRow(
                icon = Icons.Default.VideoSettings,
                label = if (isCurrentSiteChromeMode) "Disable Chrome Video Mode" else "Enable Chrome Video Mode",
                tint = if (isCurrentSiteChromeMode) AccentPrimary else TextPrimary
            ) {
                onToggleChromeMode()
                onDismiss()
            }

            if (isBlank) {
                ContextMenuRow(
                    icon = Icons.Default.Block,
                    label = "Mark this domain as ad & close",
                    tint = AccentRed
                ) {
                    onMarkSiteAsAd()
                    onDismiss()
                }
            }
        }
    }
}

@Composable
private fun ContextMenuRow(
    icon: ImageVector,
    label: String,
    tint: Color = TextPrimary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(BrowRadius.md))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * 1-tap Add-to-Collection Sheet when saving a video directly from a webpage.
 * Pre-groups collection stats once O(D), supports sticky Pin defaults, Audio/Trim/Rotate,
 * quality selection, and creating a new collection inline.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlaylistDownloadPickerSheet(
    picker: BrowViewModel.PlaylistDownloadPickerState,
    playlists: List<String>,
    downloads: List<DownloadTask>,
    stickyMetadata: BrowViewModel.StickyDownloadMetadata,
    onToggleStickyPin: (Boolean, Boolean, Long, Long, Int) -> Unit,
    onSyncStickyMetadata: (Boolean, Long, Long, Int) -> Unit,
    onTrimPreview: (active: Boolean, trimStartMs: Long, trimEndMs: Long, muteInExport: Boolean, rotationDegrees: Int) -> Unit,
    onConfirm: (
        playlistName: String,
        variant: HlsVariant?,
        muteInExport: Boolean,
        trimStartMs: Long,
        trimEndMs: Long,
        rotationDegrees: Int
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var chosenVariantIdx by remember(picker.media.id) { mutableIntStateOf(picker.initialVariantIdx) }
    var muteInExport by remember(picker.media.id) { mutableStateOf(picker.initialMuteInExport) }
    var trimStartMs by remember(picker.media.id) { mutableLongStateOf(picker.initialTrimStartMs) }
    var trimEndMs by remember(picker.media.id) { mutableLongStateOf(picker.initialTrimEndMs) }
    var rotationDegrees by remember(picker.media.id) { mutableIntStateOf(picker.initialRotationDegrees) }
    var newPlaylistName by remember { mutableStateOf("") }
    var filterQuery by remember { mutableStateOf("") }

    // Pre-group downloads by playlist once O(D)
    val tasksByPlaylist = remember(downloads) {
        downloads
            .filter { !it.playlistName.isNullOrBlank() }
            .groupBy { it.playlistName!!.lowercase() }
    }
    val filteredPlaylists = remember(playlists, filterQuery) {
        val q = filterQuery.trim().lowercase()
        if (q.isEmpty()) playlists else playlists.filter { it.lowercase().contains(q) }
    }
    val chosenVariant = picker.variants.getOrNull(chosenVariantIdx)
    val trimmedNew = newPlaylistName.trim()

    BrowBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BrowSheetHeader(
                title = "Save to Collection",
                subtitle = picker.title,
                trailing = {
                    Row(
                        modifier = Modifier
                            .clip(PillShape)
                            .background(if (stickyMetadata.pinned) AccentGold.copy(alpha = 0.16f) else SurfaceElevated)
                            .border(
                                1.dp,
                                if (stickyMetadata.pinned) AccentGold.copy(alpha = 0.55f) else SurfaceBorder,
                                PillShape
                            )
                            .clickable {
                                onToggleStickyPin(
                                    !stickyMetadata.pinned,
                                    muteInExport,
                                    trimStartMs,
                                    trimEndMs,
                                    rotationDegrees
                                )
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (stickyMetadata.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                            contentDescription = "Pin clip defaults",
                            tint = if (stickyMetadata.pinned) AccentGold else TextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (stickyMetadata.pinned) "Pinned" else "Pin",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (stickyMetadata.pinned) AccentGold else TextSecondary
                        )
                    }
                },
                onClose = onDismiss
            )

            // HLS Quality selector pills
            if (picker.variants.size > 1) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    picker.variants.forEachIndexed { idx, v ->
                        BrowPillChip(
                            label = v.shortQuality ?: v.resolution ?: v.label,
                            selected = idx == chosenVariantIdx,
                            onClick = { chosenVariantIdx = idx }
                        )
                    }
                }
            }

            // Audio / Trim / Rotate controls
            ExportSoundAndTrimControls(
                muteInExport = muteInExport,
                onMuteChange = { m ->
                    muteInExport = m
                    onSyncStickyMetadata(m, trimStartMs, trimEndMs, rotationDegrees)
                    onTrimPreview(true, trimStartMs, trimEndMs, m, rotationDegrees)
                },
                trimStartMs = trimStartMs,
                trimEndMs = trimEndMs,
                onTrimChange = { s, e ->
                    trimStartMs = s
                    trimEndMs = e
                    onSyncStickyMetadata(muteInExport, s, e, rotationDegrees)
                },
                durationMs = picker.durationMs,
                rotationDegrees = rotationDegrees,
                onRotationChange = { r ->
                    rotationDegrees = r
                    onSyncStickyMetadata(muteInExport, trimStartMs, trimEndMs, r)
                    onTrimPreview(true, trimStartMs, trimEndMs, muteInExport, r)
                },
                onTrimPreview = { active, s, e ->
                    onTrimPreview(active, s, e, muteInExport, rotationDegrees)
                },
                initiallyExpanded = trimStartMs > 0L || trimEndMs > 0L
            )

            // Inline new collection quick-create row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BrowTextField(
                    value = newPlaylistName,
                    onValueChange = {
                        newPlaylistName = it
                        filterQuery = it
                    },
                    placeholder = "Filter or create new collection…",
                    modifier = Modifier.weight(1f)
                )
                if (trimmedNew.isNotEmpty() && playlists.none { it.equals(trimmedNew, ignoreCase = true) }) {
                    BrowPrimaryButton(
                        text = "Create",
                        icon = Icons.Default.Add,
                        onClick = {
                            onConfirm(trimmedNew, chosenVariant, muteInExport, trimStartMs, trimEndMs, rotationDegrees)
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            // Collection grid (1 tap saves immediately!)
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 148.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 18.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                items(filteredPlaylists, key = { it.lowercase() }) { name ->
                    val plTasks = tasksByPlaylist[name.lowercase()].orEmpty()
                    val playable = plTasks.filter { it.isPlayableCompleted }
                    val active = plTasks.count { it.isActiveDownload }
                    PlaylistGridCard(
                        name = name,
                        clipCount = playable.size.takeIf { it > 0 } ?: plTasks.size,
                        totalDurationMs = playable.sumOf { it.effectiveExportDurationMs() },
                        totalSizeBytes = playable.sumOf { it.fileSizeBytes },
                        activeCount = active,
                        coverTask = playable.firstOrNull() ?: plTasks.firstOrNull(),
                        onClick = {
                            onConfirm(name, chosenVariant, muteInExport, trimStartMs, trimEndMs, rotationDegrees)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun DirectDownloadQualityDialog(
    picker: BrowViewModel.DirectDownloadPickerState,
    onSelectVariant: (HlsVariant) -> Unit,
    onDismiss: () -> Unit
) {
    BrowAlertDialog(
        onDismissRequest = onDismiss,
        title = "Choose Quality",
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    ) {
        Text(
            text = picker.title,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            picker.variants.forEach { variant ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(BrowRadius.md))
                        .background(SurfaceElevated)
                        .border(1.dp, SurfaceBorder, RoundedCornerShape(BrowRadius.md))
                        .clickable { onSelectVariant(variant) }
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = variant.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = null,
                        tint = AccentPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SaveToListDialog(
    prompt: BrowViewModel.SaveToListPromptState,
    onSaveToList: (Long?) -> Unit,
    onCreateListAndSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newListName by remember { mutableStateOf("") }
    val trimmed = newListName.trim()

    BrowAlertDialog(
        onDismissRequest = onDismiss,
        title = "Save to ${prompt.site.displayName}",
        confirmButton = {
            if (trimmed.isNotEmpty()) {
                BrowPrimaryButton(
                    text = "Create & Save",
                    icon = Icons.Default.Add,
                    onClick = { onCreateListAndSave(trimmed) }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    ) {
        Text(
            text = prompt.title.ifBlank { formatDisplayUrl(prompt.url) },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(12.dp))
        if (prompt.lists.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                prompt.lists.forEach { list ->
                    BrowPillChip(
                        label = list.name,
                        selected = false,
                        unselectedContentColor = TextPrimary,
                        onClick = { onSaveToList(list.id) }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            BrowDivider()
            Spacer(Modifier.height(10.dp))
        }
        BrowTextField(
            value = newListName,
            onValueChange = { newListName = it },
            label = "Or create new list",
            placeholder = "e.g. Watch Later"
        )
    }
}

@Composable
fun DownloadIssueDialog(
    issue: DownloadIssueEvent,
    onRedownloadSelected: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedIds by remember(issue) { mutableStateOf(issue.tasks.map { it.id }.toSet()) }

    BrowAlertDialog(
        onDismissRequest = onDismiss,
        title = "Download Issues (${issue.tasks.size})",
        confirmButton = {
            BrowPrimaryButton(
                text = "Retry (${selectedIds.size})",
                enabled = selectedIds.isNotEmpty(),
                onClick = { onRedownloadSelected(selectedIds) }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Dismiss", color = TextSecondary)
            }
        }
    ) {
        Text(
            text = "Some downloads couldn't finish cleanly. Select which ones to retry:",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            issue.tasks.forEach { task ->
                val checked = task.id in selectedIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(BrowRadius.sm))
                        .background(if (checked) SurfaceHover else SurfaceElevated)
                        .border(
                            1.dp,
                            if (checked) AccentPrimary.copy(alpha = 0.6f) else SurfaceBorder,
                            RoundedCornerShape(BrowRadius.sm)
                        )
                        .clickable {
                            selectedIds = if (checked) selectedIds - task.id else selectedIds + task.id
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (checked) AccentPrimary else TextTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        task.errorReason?.takeIf { it.isNotBlank() }?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.labelSmall,
                                color = AccentRed,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Animated floating Undo / Edit banner shown after 1-tap save to a collection.
 * Includes both navigationBarsPadding() AND imePadding() so the keyboard never hides it.
 */
@Composable
fun RecentPlaylistAddBanner(
    recent: BrowViewModel.RecentPlaylistAddState?,
    onEdit: () -> Unit,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    BrowFloatingBanner(
        visible = recent != null,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        if (recent != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(BrowRadius.lg),
                colors = CardDefaults.cardColors(containerColor = SurfaceSlate),
                border = BorderStroke(1.dp, AccentGreen.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = AccentGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Saved to ${recent.playlistName}",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = recent.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(PillShape)
                            .background(SurfaceElevated)
                            .border(1.dp, SurfaceBorder, PillShape)
                            .clickable(onClick = onEdit)
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, tint = AccentPrimary, modifier = Modifier.size(13.dp))
                        Text("Edit", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    }
                    Row(
                        modifier = Modifier
                            .clip(PillShape)
                            .background(SurfaceElevated)
                            .border(1.dp, SurfaceBorder, PillShape)
                            .clickable(onClick = onUndo)
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, tint = AccentGold, modifier = Modifier.size(13.dp))
                        Text("Undo", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = TextSecondary, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
    }
}

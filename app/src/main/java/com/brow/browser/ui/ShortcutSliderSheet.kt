package com.brow.browser.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.brow.browser.data.SavedLinkEntity
import com.brow.browser.data.SavedSiteEntity
import com.brow.browser.data.ShortcutListEntity
import com.brow.browser.data.SiteWithLinks
import com.brow.browser.data.TabItem
import com.brow.browser.ui.components.BrowAlertDialog
import com.brow.browser.ui.components.BrowBottomSheet
import com.brow.browser.ui.components.BrowConfirmDialog
import com.brow.browser.ui.components.BrowEmptyCard
import com.brow.browser.ui.components.BrowPillChip
import com.brow.browser.ui.components.BrowPrimaryButton
import com.brow.browser.ui.components.BrowSecondaryButton
import com.brow.browser.ui.components.BrowSheetCloseButton
import com.brow.browser.ui.components.BrowTextField
import com.brow.browser.ui.components.MediaThumbnail
import com.brow.browser.ui.components.SiteFavicon
import com.brow.browser.ui.components.TabRowCard
import com.brow.browser.ui.components.formatDisplayUrl
import com.brow.browser.ui.dashboard.EditShortcutDialog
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

private sealed interface SliderSection {
    data object OpenTabs : SliderSection
    data class ListTab(val listId: Long) : SliderSection
    data object AllLinks : SliderSection
}

/**
 * Shortcut Slider Sheet:
 * - Replaces magic -1001L sentinel with typed SliderSection
 * - Fixes horizontal scroll vs drag-reorder conflict (clean horizontal scroll + reorder arrows in Edit List)
 * - Explicit "Open Site" button so users never have to guess "tap outside"
 * - Shares TabRowCard & EditShortcutDialog, adds confirmation before destructive deletes
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun ShortcutSliderSheet(
    siteWithLinks: SiteWithLinks,
    openTabs: List<TabItem>,
    canSetCurrentAsDefault: Boolean,
    isCurrentPageDefault: Boolean,
    onSetCurrentAsDefault: (SavedSiteEntity) -> Unit,
    onSelectOpenTab: (String) -> Unit,
    onCloseOpenTab: (String) -> Unit,
    onOpenLink: (String) -> Unit,
    onUpdateShortcut: (site: SavedSiteEntity, newName: String, newUrl: String) -> Unit,
    onDeleteSite: (SavedSiteEntity) -> Unit,
    onUpdateLink: (link: SavedLinkEntity, newTitle: String, newListId: Long?) -> Unit,
    onClearLinkThumbnail: (link: SavedLinkEntity) -> Unit,
    onDeleteLink: (SavedLinkEntity) -> Unit,
    onCreateList: (siteId: Long, name: String) -> Unit,
    onRenameList: (list: ShortcutListEntity, newName: String) -> Unit,
    onReorderLists: (ordered: List<ShortcutListEntity>) -> Unit,
    onDeleteList: (list: ShortcutListEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val site = siteWithLinks.site
    val lists = siteWithLinks.lists
    val allLinks = siteWithLinks.links
    val hasPlayingAudio = openTabs.any { it.isPlayingAudio }

    var activeSection by remember(site.id) {
        mutableStateOf<SliderSection>(
            when {
                openTabs.isNotEmpty() -> SliderSection.OpenTabs
                lists.isNotEmpty() -> SliderSection.ListTab(lists.first().id)
                else -> SliderSection.AllLinks
            }
        )
    }
    var editingShortcut by remember { mutableStateOf<SavedSiteEntity?>(null) }
    var editingLink by remember { mutableStateOf<SavedLinkEntity?>(null) }
    var linkToDelete by remember { mutableStateOf<SavedLinkEntity?>(null) }
    var showCreateList by remember { mutableStateOf(false) }
    var editingList by remember { mutableStateOf<ShortcutListEntity?>(null) }

    // Keep activeSection valid when tabs close or lists change
    LaunchedEffect(site.id, lists, openTabs.size) {
        when (val cur = activeSection) {
            SliderSection.OpenTabs -> {
                if (openTabs.isEmpty()) {
                    activeSection = lists.firstOrNull()?.let { SliderSection.ListTab(it.id) } ?: SliderSection.AllLinks
                }
            }
            is SliderSection.ListTab -> {
                if (lists.none { it.id == cur.listId }) {
                    activeSection = lists.firstOrNull()?.let { SliderSection.ListTab(it.id) } ?: SliderSection.AllLinks
                }
            }
            SliderSection.AllLinks -> Unit
        }
    }

    val visibleLinks = remember(allLinks, lists, activeSection) {
        when (val cur = activeSection) {
            SliderSection.OpenTabs -> emptyList()
            SliderSection.AllLinks -> allLinks
            is SliderSection.ListTab -> {
                val firstId = lists.firstOrNull()?.id
                allLinks.filter { link ->
                    link.listId == cur.listId || (link.listId == null && cur.listId == firstId)
                }
            }
        }
    }

    BrowBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.76f)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header: Site Favicon + Title + Open Home / Set Default / Edit / Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SiteFavicon(
                    label = site.displayName.ifBlank { site.domain },
                    iconUrl = site.iconUrl,
                    size = 40.dp,
                    cornerRadius = BrowRadius.md
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = site.displayName.ifBlank { site.domain },
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatDisplayUrl(site.homepageUrl),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(SurfaceElevated)
                        .border(1.dp, SurfaceBorder, CircleShape)
                        .clickable { editingShortcut = site },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit shortcut", tint = TextSecondary, modifier = Modifier.size(16.dp))
                }

                BrowSheetCloseButton(onClick = onDismiss)
            }

            // Quick Site Actions Row: Open Default Page + optional Set Current Page as Default
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BrowPrimaryButton(
                    text = "Open Homepage",
                    icon = Icons.Default.Home,
                    onClick = {
                        onOpenLink(site.homepageUrl)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                )
                if (canSetCurrentAsDefault) {
                    BrowSecondaryButton(
                        text = if (isCurrentPageDefault) "Default Page" else "Set as Default",
                        icon = Icons.Default.Star,
                        contentColor = if (isCurrentPageDefault) AccentGold else TextPrimary,
                        onClick = { onSetCurrentAsDefault(site) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Smooth horizontally-scrollable section & list pill strip (no gesture conflict!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (openTabs.isNotEmpty()) {
                    BrowPillChip(
                        label = "Tabs (${openTabs.size})",
                        selected = activeSection == SliderSection.OpenTabs,
                        leadingIcon = if (hasPlayingAudio) Icons.AutoMirrored.Filled.VolumeUp else null,
                        selectedContainerColor = if (hasPlayingAudio) AccentGreen else TextPrimary,
                        selectedContentColor = BgObsidian,
                        onClick = { activeSection = SliderSection.OpenTabs }
                    )
                }

                if (lists.isEmpty()) {
                    BrowPillChip(
                        label = "Saved (${allLinks.size})",
                        selected = activeSection == SliderSection.AllLinks,
                        onClick = { activeSection = SliderSection.AllLinks }
                    )
                } else {
                    lists.forEachIndexed { idx, list ->
                        val isSelected = activeSection == SliderSection.ListTab(list.id)
                        val count = allLinks.count {
                            it.listId == list.id || (it.listId == null && idx == 0)
                        }
                        Box(
                            modifier = Modifier
                                .clip(PillShape)
                                .background(if (isSelected) TextPrimary else SurfaceElevated)
                                .border(
                                    1.dp,
                                    if (isSelected) BgObsidian else SurfaceBorder,
                                    PillShape
                                )
                                .combinedClickable(
                                    onClick = { activeSection = SliderSection.ListTab(list.id) },
                                    onLongClick = { editingList = list }
                                )
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = "${list.name} ($count)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) BgObsidian else TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }

                // "+ List" pill
                Row(
                    modifier = Modifier
                        .clip(PillShape)
                        .background(SurfaceElevated)
                        .border(1.dp, SurfaceBorder, PillShape)
                        .clickable { showCreateList = true }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = AccentPrimary, modifier = Modifier.size(14.dp))
                    Text("List", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                }
            }

            // Content Area
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (activeSection) {
                    SliderSection.OpenTabs -> {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            items(openTabs, key = { it.id }) { tab ->
                                TabRowCard(
                                    tab = tab,
                                    isActive = false,
                                    onSelect = {
                                        onSelectOpenTab(tab.id)
                                        onDismiss()
                                    },
                                    onClose = { onCloseOpenTab(tab.id) }
                                )
                            }
                        }
                    }

                    else -> {
                        if (visibleLinks.isEmpty()) {
                            BrowEmptyCard(
                                icon = Icons.Default.BookmarkBorder,
                                title = "No saved links in this list yet",
                                subtitle = "Tap the star icon while browsing ${site.displayName} to save pages here, or tap Open Homepage above."
                            )
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(bottom = 16.dp)
                            ) {
                                items(visibleLinks, key = { it.id }) { link ->
                                    SavedLinkRowCard(
                                        link = link,
                                        siteIconUrl = site.iconUrl,
                                        siteName = site.displayName,
                                        onOpen = {
                                            onOpenLink(link.url)
                                            onDismiss()
                                        },
                                        onEdit = { editingLink = link },
                                        onDelete = { linkToDelete = link }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Shared Edit Shortcut dialog
    editingShortcut?.let { s ->
        EditShortcutDialog(
            site = s,
            onSave = { newName, newUrl -> onUpdateShortcut(s, newName, newUrl) },
            onDelete = {
                onDeleteSite(s)
                onDismiss()
            },
            onDismiss = { editingShortcut = null }
        )
    }

    // Create List dialog
    if (showCreateList) {
        var newListName by remember { mutableStateOf("") }
        val trimmed = newListName.trim()
        BrowAlertDialog(
            onDismissRequest = { showCreateList = false },
            title = "New List",
            confirmButton = {
                BrowPrimaryButton(
                    text = "Create",
                    enabled = trimmed.isNotEmpty(),
                    onClick = {
                        onCreateList(site.id, trimmed)
                        showCreateList = false
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { showCreateList = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        ) {
            BrowTextField(
                value = newListName,
                onValueChange = { newListName = it },
                label = "List name",
                placeholder = "e.g. Watch Later, Channels, Best"
            )
        }
    }

    // Edit / Reorder / Delete List dialog
    editingList?.let { list ->
        var name by remember(list.id) { mutableStateOf(list.name) }
        var confirmDeleteList by remember { mutableStateOf(false) }
        val idx = lists.indexOfFirst { it.id == list.id }
        val trimmed = name.trim()

        BrowAlertDialog(
            onDismissRequest = { editingList = null },
            title = "Edit List",
            confirmButton = {
                BrowPrimaryButton(
                    text = "Save",
                    enabled = trimmed.isNotEmpty(),
                    onClick = {
                        onRenameList(list, trimmed)
                        editingList = null
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteList = true }) {
                    Text("Delete", color = AccentRed)
                }
            }
        ) {
            BrowTextField(value = name, onValueChange = { name = it }, label = "List name")
            if (lists.size > 1 && idx >= 0) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BrowSecondaryButton(
                        text = "Move Left",
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        enabled = idx > 0,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val mutable = lists.toMutableList()
                            val moved = mutable.removeAt(idx)
                            mutable.add(idx - 1, moved)
                            onReorderLists(mutable)
                        }
                    )
                    BrowSecondaryButton(
                        text = "Move Right",
                        icon = Icons.AutoMirrored.Filled.ArrowForward,
                        enabled = idx < lists.lastIndex,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val mutable = lists.toMutableList()
                            val moved = mutable.removeAt(idx)
                            mutable.add(idx + 1, moved)
                            onReorderLists(mutable)
                        }
                    )
                }
            }
        }

        if (confirmDeleteList) {
            BrowConfirmDialog(
                title = "Delete list \"${list.name}\"?",
                message = "Saved links in this list will remain under your shortcut.",
                confirmLabel = "Delete",
                onConfirm = {
                    onDeleteList(list)
                    confirmDeleteList = false
                    editingList = null
                },
                onDismiss = { confirmDeleteList = false }
            )
        }
    }

    // Edit / Move Saved Link dialog
    editingLink?.let { link ->
        var title by remember(link.id) { mutableStateOf(link.title) }
        var chosenListId by remember(link.id) { mutableStateOf(link.listId ?: lists.firstOrNull()?.id) }
        val trimmed = title.trim()

        BrowAlertDialog(
            onDismissRequest = { editingLink = null },
            title = "Edit Saved Link",
            confirmButton = {
                BrowPrimaryButton(
                    text = "Save",
                    enabled = trimmed.isNotEmpty(),
                    onClick = {
                        onUpdateLink(link, trimmed, chosenListId)
                        editingLink = null
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { editingLink = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        ) {
            BrowTextField(value = title, onValueChange = { title = it }, label = "Title")
            if (lists.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text("List", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    lists.forEach { list ->
                        BrowPillChip(
                            label = list.name,
                            selected = chosenListId == list.id,
                            onClick = { chosenListId = list.id }
                        )
                    }
                }
            }
            if (!link.thumbnailUrl.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = {
                    onClearLinkThumbnail(link)
                    editingLink = null
                }) {
                    Text("Clear thumbnail preview", color = TextSecondary, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }

    // Confirmation before removing a saved link
    linkToDelete?.let { link ->
        BrowConfirmDialog(
            title = "Remove saved link?",
            message = "\"${link.title.ifBlank { formatDisplayUrl(link.url) }}\" will be removed from this shortcut.",
            confirmLabel = "Remove",
            onConfirm = {
                onDeleteLink(link)
                linkToDelete = null
            },
            onDismiss = { linkToDelete = null }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SavedLinkRowCard(
    link: SavedLinkEntity,
    siteIconUrl: String?,
    siteName: String,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(BrowRadius.md)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(onClick = onOpen, onLongClick = onEdit),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, SurfaceBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!link.thumbnailUrl.isNullOrBlank()) {
                MediaThumbnail(
                    savedUri = null,
                    fallbackPosterUrl = link.thumbnailUrl,
                    cornerRadius = BrowRadius.sm,
                    modifier = Modifier.size(width = 96.dp, height = 56.dp)
                )
            } else {
                SiteFavicon(
                    label = link.title.ifBlank { siteName },
                    iconUrl = siteIconUrl,
                    size = 42.dp,
                    cornerRadius = BrowRadius.sm
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = link.title.ifBlank { formatDisplayUrl(link.url) },
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = formatDisplayUrl(link.url),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(SurfaceSlate),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Remove saved link",
                        tint = TextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

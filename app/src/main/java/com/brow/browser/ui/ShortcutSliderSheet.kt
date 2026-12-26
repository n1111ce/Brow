package com.brow.browser.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.WebAsset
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.brow.browser.data.SavedLinkEntity
import com.brow.browser.data.SavedSiteEntity
import com.brow.browser.data.ShortcutListEntity
import com.brow.browser.data.SiteWithLinks
import com.brow.browser.data.TabItem
import com.brow.browser.ui.theme.AccentGreen
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.AccentRed
import com.brow.browser.ui.theme.BgObsidian
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.SurfaceSlate
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary
import com.brow.browser.ui.theme.TextTertiary

private const val OPEN_TABS_LIST_ID = -1001L

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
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
    val firstListId = lists.firstOrNull()?.id
    val hasPlayingAudio = openTabs.any { it.isPlayingAudio }

    var selectedListId by remember(site.id) {
        mutableStateOf(
            if (openTabs.isNotEmpty()) OPEN_TABS_LIST_ID else firstListId
        )
    }
    var editingShortcut by remember { mutableStateOf<SavedSiteEntity?>(null) }
    var editingLink by remember { mutableStateOf<SavedLinkEntity?>(null) }
    var showCreateList by remember { mutableStateOf(false) }
    var editingList by remember { mutableStateOf<ShortcutListEntity?>(null) }

    LaunchedEffect(site.id, lists, openTabs.size) {
        if (selectedListId == OPEN_TABS_LIST_ID) {
            if (openTabs.isEmpty()) selectedListId = lists.firstOrNull()?.id
        } else if (lists.isNotEmpty() && lists.none { it.id == selectedListId }) {
            selectedListId = lists.first().id
        } else if (lists.isEmpty() && openTabs.isEmpty()) {
            selectedListId = null
        }
    }

    val activeListId = selectedListId ?: if (openTabs.isNotEmpty()) OPEN_TABS_LIST_ID else firstListId
    val activeListLinks = remember(allLinks, activeListId, firstListId) {
        if (activeListId == null || activeListId == OPEN_TABS_LIST_ID) {
            emptyList()
        } else {
            allLinks.filter { link ->
                link.listId == activeListId || (link.listId == null && activeListId == firstListId)
            }
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val openTabsListState = rememberLazyListState()
    val linksListState = rememberLazyListState()
    val lockSheetHeight = remember(site.id) { openTabs.size > 3 || allLinks.size > 3 }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceSlate
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (lockSheetHeight) Modifier.fillMaxHeight(0.76f) else Modifier)
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp)
        ) {
            // Header: Shortcut icon, name, optional Set Default pill, and Edit button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(SurfaceElevated)
                        .border(1.dp, SurfaceBorder, RoundedCornerShape(11.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = site.iconUrl,
                        contentDescription = site.displayName,
                        modifier = Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = site.displayName,
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.3).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(site.domain)
                            if (openTabs.isNotEmpty()) {
                                append(" · ${openTabs.size} open")
                            }
                            append(" · ${allLinks.size} saved")
                        },
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }

                if (canSetCurrentAsDefault) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(AccentGreen.copy(alpha = 0.14f))
                            .border(1.dp, AccentGreen.copy(alpha = 0.4f), CircleShape)
                            .clickable { onSetCurrentAsDefault(site) }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Set Default",
                            color = AccentGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                } else if (isCurrentPageDefault) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(AccentGreen.copy(alpha = 0.12f))
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Default",
                            color = AccentGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }

                IconButton(onClick = { editingShortcut = site }) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = "Edit Shortcut",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Open Tabs Pill + Draggable Saved List Tabs
            val density = LocalDensity.current
            val swapThresholdPx = with(density) { 56.dp.toPx() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (openTabs.isNotEmpty()) {
                    val isOpenSelected = activeListId == OPEN_TABS_LIST_ID
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                when {
                                    isOpenSelected -> TextPrimary
                                    hasPlayingAudio -> AccentGreen.copy(alpha = 0.14f)
                                    else -> SurfaceElevated
                                }
                            )
                            .border(
                                width = 1.dp,
                                color = when {
                                    isOpenSelected -> TextPrimary
                                    hasPlayingAudio -> AccentGreen.copy(alpha = 0.55f)
                                    else -> SurfaceBorder
                                },
                                shape = RoundedCornerShape(999.dp)
                            )
                            .clickable { selectedListId = OPEN_TABS_LIST_ID }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (hasPlayingAudio) Icons.AutoMirrored.Filled.VolumeUp else Icons.Default.WebAsset,
                                contentDescription = "Open tabs",
                                tint = when {
                                    isOpenSelected -> BgObsidian
                                    hasPlayingAudio -> AccentGreen
                                    else -> TextSecondary
                                },
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Open",
                                color = when {
                                    isOpenSelected -> BgObsidian
                                    hasPlayingAudio -> AccentGreen
                                    else -> TextPrimary
                                },
                                fontWeight = if (isOpenSelected || hasPlayingAudio) FontWeight.SemiBold else FontWeight.Medium,
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "${openTabs.size}",
                                color = when {
                                    isOpenSelected -> BgObsidian.copy(alpha = 0.65f)
                                    hasPlayingAudio -> AccentGreen.copy(alpha = 0.85f)
                                    else -> TextTertiary
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                lists.forEachIndexed { index, listItem ->
                    val isSelected = listItem.id == activeListId
                    val count = allLinks.count { link ->
                        link.listId == listItem.id || (link.listId == null && listItem.id == firstListId)
                    }
                    var dragOffsetX by remember(listItem.id, lists.size) { mutableFloatStateOf(0f) }

                    Box(
                        modifier = Modifier
                            .zIndex(if (dragOffsetX != 0f) 5f else 0f)
                            .graphicsLayer { translationX = dragOffsetX }
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (isSelected) TextPrimary else SurfaceElevated)
                            .border(
                                width = 1.dp,
                                color = when {
                                    dragOffsetX != 0f -> AccentPrimary
                                    isSelected -> TextPrimary
                                    else -> SurfaceBorder
                                },
                                shape = RoundedCornerShape(999.dp)
                            )
                            .combinedClickable(
                                onClick = { selectedListId = listItem.id },
                                onLongClick = { editingList = listItem }
                            )
                            .pointerInput(listItem.id, index, lists) {
                                if (lists.size <= 1) return@pointerInput
                                detectHorizontalDragGestures(
                                    onDragEnd = { dragOffsetX = 0f },
                                    onDragCancel = { dragOffsetX = 0f },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetX += dragAmount
                                        if (dragOffsetX > swapThresholdPx && index < lists.lastIndex) {
                                            val mutable = lists.toMutableList()
                                            val moved = mutable.removeAt(index)
                                            mutable.add(index + 1, moved)
                                            dragOffsetX = 0f
                                            onReorderLists(mutable)
                                        } else if (dragOffsetX < -swapThresholdPx && index > 0) {
                                            val mutable = lists.toMutableList()
                                            val moved = mutable.removeAt(index)
                                            mutable.add(index - 1, moved)
                                            dragOffsetX = 0f
                                            onReorderLists(mutable)
                                        }
                                    }
                                )
                            }
                            .padding(horizontal = 13.dp, vertical = 7.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = listItem.name,
                                color = if (isSelected) BgObsidian else TextPrimary,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                            if (count > 0) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "$count",
                                    color = if (isSelected) BgObsidian.copy(alpha = 0.65f) else TextTertiary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // + New List pill
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(SurfaceElevated)
                        .border(1.dp, SurfaceBorder, RoundedCornerShape(999.dp))
                        .clickable { showCreateList = true }
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "New List",
                            tint = TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("List", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(thickness = 0.5.dp, color = SurfaceBorder)
            Spacer(modifier = Modifier.height(12.dp))

            if (activeListId == OPEN_TABS_LIST_ID) {
                val sortedOpenTabs = remember(openTabs) {
                    openTabs.sortedByDescending { it.isPlayingAudio }
                }
                LazyColumn(
                    state = openTabsListState,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (lockSheetHeight) Modifier.weight(1f) else Modifier)
                ) {
                    items(sortedOpenTabs, key = { it.id }) { tab ->
                        val isAudio = tab.isPlayingAudio
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (isAudio) AccentGreen.copy(alpha = 0.11f) else SurfaceElevated
                            ),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isAudio) AccentGreen.copy(alpha = 0.55f) else SurfaceBorder
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelectOpenTab(tab.id) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (isAudio) AccentGreen.copy(alpha = 0.18f) else SurfaceSlate)
                                        .border(
                                            0.5.dp,
                                            if (isAudio) AccentGreen.copy(alpha = 0.45f) else SurfaceBorder,
                                            RoundedCornerShape(9.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isAudio) Icons.AutoMirrored.Filled.VolumeUp else Icons.Default.WebAsset,
                                        contentDescription = if (isAudio) "Playing audio" else "Open tab",
                                        tint = if (isAudio) AccentGreen else TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = tab.title.ifBlank { tab.url },
                                            color = TextPrimary,
                                            fontWeight = if (isAudio) FontWeight.SemiBold else FontWeight.Medium,
                                            fontSize = 13.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (isAudio) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(AccentGreen.copy(alpha = 0.2f))
                                                    .padding(horizontal = 6.dp, vertical = 1.5.dp)
                                            ) {
                                                Text(
                                                    text = "Playing",
                                                    color = AccentGreen,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = tab.url.removePrefix("https://").removePrefix("http://").removePrefix("www."),
                                        color = TextTertiary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onCloseOpenTab(tab.id) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Close tab",
                                        tint = TextTertiary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (activeListLinks.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Nothing saved in this list",
                        color = TextPrimary,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tap ★ while browsing to save pages here, or tap outside to view the default page.",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    state = linksListState,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (lockSheetHeight) Modifier.weight(1f) else Modifier)
                ) {
                    items(activeListLinks, key = { it.id }) { link ->
                        SavedLinkThumbnailCard(
                            link = link,
                            fallbackIconUrl = site.iconUrl,
                            onClick = { onOpenLink(link.url) },
                            onLongClick = { editingLink = link },
                            onDelete = { onDeleteLink(link) }
                        )
                    }
                }
            }
        }
    }

    // Edit Shortcut Dialog
    if (editingShortcut != null) {
        val target = editingShortcut!!
        var nameInput by remember(target.id) { mutableStateOf(target.displayName) }
        var urlInput by remember(target.id) { mutableStateOf(target.homepageUrl) }
        AlertDialog(
            onDismissRequest = { editingShortcut = null },
            containerColor = SurfaceSlate,
            title = { Text("Edit Shortcut", color = TextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Default link") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateShortcut(target, nameInput, urlInput)
                        editingShortcut = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = BgObsidian)
                ) { Text("Save", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        onDeleteSite(target)
                        editingShortcut = null
                        onDismiss()
                    }) {
                        Text("Delete", color = AccentRed)
                    }
                    TextButton(onClick = { editingShortcut = null }) { Text("Cancel", color = TextSecondary) }
                }
            }
        )
    }

    // Create New List Dialog
    if (showCreateList) {
        var listName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateList = false },
            containerColor = SurfaceSlate,
            title = { Text("New List", color = TextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = listName,
                    onValueChange = { listName = it },
                    label = { Text("List name") },
                    placeholder = { Text("Watch Later", color = TextTertiary) },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateList(site.id, listName)
                        showCreateList = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = BgObsidian)
                ) { Text("Create", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateList = false }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }

    // Long-Press Edit List Dialog
    if (editingList != null) {
        val targetList = editingList!!
        val currentIdx = lists.indexOfFirst { it.id == targetList.id }
        var nameInput by remember(targetList.id) { mutableStateOf(targetList.name) }
        AlertDialog(
            onDismissRequest = { editingList = null },
            containerColor = SurfaceSlate,
            title = { Text("Edit List", color = TextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Name") },
                        singleLine = true
                    )
                    if (lists.size > 1 && currentIdx >= 0) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    if (currentIdx > 0) {
                                        val m = lists.toMutableList()
                                        val item = m.removeAt(currentIdx)
                                        m.add(currentIdx - 1, item)
                                        onReorderLists(m)
                                    }
                                },
                                enabled = currentIdx > 0,
                                modifier = Modifier.weight(1f)
                            ) { Text("Move Left", fontSize = 12.sp) }
                            FilledTonalButton(
                                onClick = {
                                    if (currentIdx < lists.lastIndex) {
                                        val m = lists.toMutableList()
                                        val item = m.removeAt(currentIdx)
                                        m.add(currentIdx + 1, item)
                                        onReorderLists(m)
                                    }
                                },
                                enabled = currentIdx < lists.lastIndex,
                                modifier = Modifier.weight(1f)
                            ) { Text("Move Right", fontSize = 12.sp) }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameList(targetList, nameInput)
                        editingList = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = BgObsidian)
                ) { Text("Save", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (lists.size > 1) {
                        TextButton(onClick = {
                            onDeleteList(targetList)
                            editingList = null
                        }) {
                            Text("Delete", color = AccentRed)
                        }
                    }
                    TextButton(onClick = { editingList = null }) { Text("Cancel", color = TextSecondary) }
                }
            }
        )
    }

    // Long-Press Edit / Move Link Dialog
    if (editingLink != null) {
        val targetLink = editingLink!!
        var titleInput by remember(targetLink.id) { mutableStateOf(targetLink.title) }
        var chosenListId by remember(targetLink.id) { mutableStateOf(targetLink.listId ?: lists.firstOrNull()?.id) }
        AlertDialog(
            onDismissRequest = { editingLink = null },
            containerColor = SurfaceSlate,
            title = { Text("Edit Link", color = TextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("Title") },
                        singleLine = true
                    )
                    if (lists.size > 1) {
                        Text("List", color = TextSecondary, fontSize = 12.sp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            lists.forEach { listOption ->
                                val selected = listOption.id == chosenListId
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (selected) TextPrimary else SurfaceElevated)
                                        .border(1.dp, if (selected) TextPrimary else SurfaceBorder, RoundedCornerShape(999.dp))
                                        .clickable { chosenListId = listOption.id }
                                        .padding(horizontal = 11.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = listOption.name,
                                        color = if (selected) BgObsidian else TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                    if (!targetLink.thumbnailUrl.isNullOrBlank()) {
                        FilledTonalButton(
                            onClick = {
                                onClearLinkThumbnail(targetLink)
                                editingLink = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Refresh Thumbnail on Next Visit", fontSize = 12.sp)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateLink(targetLink, titleInput, chosenListId)
                        editingLink = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = BgObsidian)
                ) { Text("Save", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        onDeleteLink(targetLink)
                        editingLink = null
                    }) {
                        Text("Delete", color = AccentRed)
                    }
                    TextButton(onClick = { editingLink = null }) { Text("Cancel", color = TextSecondary) }
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SavedLinkThumbnailCard(
    link: SavedLinkEntity,
    fallbackIconUrl: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, SurfaceBorder),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(108.dp)
                    .height(62.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(BgObsidian)
                    .border(0.5.dp, SurfaceBorder, RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (!link.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = link.thumbnailUrl,
                        contentDescription = link.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.72f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                } else {
                    AsyncImage(
                        model = fallbackIconUrl,
                        contentDescription = link.title,
                        modifier = Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = link.title,
                    color = TextPrimary,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = link.url.removePrefix("https://").removePrefix("http://").removePrefix("www."),
                    color = TextTertiary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Remove",
                    tint = TextTertiary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

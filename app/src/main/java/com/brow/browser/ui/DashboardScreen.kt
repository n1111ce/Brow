package com.brow.browser.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.brow.browser.data.UpdateInfo
import com.brow.browser.data.VpnStatus
import com.brow.browser.data.VpnUiState
import com.brow.browser.ui.theme.AccentCyan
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DashboardScreen(
    sitesWithLinks: List<SiteWithLinks>,
    vpnState: VpnUiState,
    adBlockedCount: Int,
    updateInfo: UpdateInfo?,
    otaProgress: Float?,
    otaStatusMessage: String?,
    onOpenUrl: (String) -> Unit,
    onAddSite: (url: String, name: String) -> Unit,
    onUpdateShortcut: (site: SavedSiteEntity, newName: String, newUrl: String) -> Unit,
    onReorderShortcuts: (ordered: List<SavedSiteEntity>) -> Unit,
    onAddLink: (url: String, title: String, listId: Long?) -> Unit,
    onUpdateLink: (link: SavedLinkEntity, newTitle: String, newListId: Long?) -> Unit,
    onClearLinkThumbnail: (link: SavedLinkEntity) -> Unit,
    onDeleteSite: (SavedSiteEntity) -> Unit,
    onDeleteLink: (SavedLinkEntity) -> Unit,
    onCreateList: (siteId: Long, name: String) -> Unit,
    onRenameList: (list: ShortcutListEntity, newName: String) -> Unit,
    onReorderLists: (ordered: List<ShortcutListEntity>) -> Unit,
    onDeleteList: (list: ShortcutListEntity) -> Unit,
    onConnectVpnClick: () -> Unit,
    onDisconnectVpnClick: () -> Unit,
    onInstallUpdateClick: () -> Unit
) {
    var selectedSiteId by remember { mutableStateOf<Long?>(null) }
    var selectedListId by remember { mutableStateOf<Long?>(null) }
    var showAddSiteDialog by remember { mutableStateOf(false) }
    var editingShortcut by remember { mutableStateOf<SavedSiteEntity?>(null) }
    var showAddLinkForSite by remember { mutableStateOf<SavedSiteEntity?>(null) }
    var editingLink by remember { mutableStateOf<SavedLinkEntity?>(null) }
    var showCreateListForSiteId by remember { mutableStateOf<Long?>(null) }
    var editingList by remember { mutableStateOf<ShortcutListEntity?>(null) }

    val selectedSiteWithLinks = sitesWithLinks.find { it.site.id == selectedSiteId }
    val isVpnBusy = vpnState.status == VpnStatus.CONNECTING || vpnState.status == VpnStatus.REGISTERING

    // Default to the first list tab whenever opening a shortcut or if the selected list was deleted
    LaunchedEffect(selectedSiteWithLinks?.site?.id, selectedSiteWithLinks?.lists) {
        val lists = selectedSiteWithLinks?.lists.orEmpty()
        if (lists.isNotEmpty() && lists.none { it.id == selectedListId }) {
            selectedListId = lists.first().id
        } else if (lists.isEmpty()) {
            selectedListId = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))

        // Flagship Privacy & Protection Status Card
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceSlate),
            border = BorderStroke(1.dp, SurfaceBorder),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable {
                    if (isVpnBusy) onDisconnectVpnClick() else onConnectVpnClick()
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val vpnColor = when (vpnState.status) {
                        VpnStatus.CONNECTED -> AccentGreen
                        VpnStatus.CONNECTING, VpnStatus.REGISTERING -> AccentGold
                        VpnStatus.ERROR -> AccentRed
                        VpnStatus.DISCONNECTED -> TextSecondary
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(
                                if (vpnState.status == VpnStatus.DISCONNECTED) SurfaceElevated
                                else vpnColor.copy(alpha = 0.14f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = "Private Connection",
                            tint = vpnColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (vpnState.status) {
                                VpnStatus.CONNECTED -> "Protected"
                                VpnStatus.CONNECTING, VpnStatus.REGISTERING -> "Connecting · ${vpnState.elapsedSeconds}s"
                                VpnStatus.ERROR -> "Connection Failed"
                                VpnStatus.DISCONNECTED -> "Private Connection"
                            },
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            letterSpacing = (-0.2).sp
                        )
                        Text(
                            text = when {
                                isVpnBusy -> vpnState.statusMessage
                                vpnState.status == VpnStatus.CONNECTED -> "${vpnState.statusMessage} · $adBlockedCount blocked"
                                vpnState.status == VpnStatus.ERROR -> vpnState.statusMessage
                                else -> "Off · $adBlockedCount trackers blocked"
                            },
                            color = if (vpnState.status == VpnStatus.ERROR) AccentRed else TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    val pillBg = when {
                        vpnState.status == VpnStatus.CONNECTED -> AccentGreen.copy(alpha = 0.14f)
                        isVpnBusy -> SurfaceElevated
                        else -> TextPrimary
                    }
                    val pillTextColor = when {
                        vpnState.status == VpnStatus.CONNECTED -> AccentGreen
                        isVpnBusy -> TextSecondary
                        else -> BgObsidian
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(pillBg)
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when {
                                vpnState.status == VpnStatus.CONNECTED -> "Active"
                                isVpnBusy -> "Cancel"
                                else -> "Connect"
                            },
                            color = pillTextColor,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    }
                }
                if (isVpnBusy) {
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { (vpnState.connectProgress ?: 0.1f).coerceIn(0.05f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = AccentPrimary,
                        trackColor = SurfaceElevated
                    )
                }
            }
        }

        // Flagship Update Banner (single-flight with live progress)
        if (updateInfo?.isUpdateAvailable == true) {
            val isUpdating = otaProgress != null
            val pct = ((otaProgress ?: 0f) * 100f).toInt().coerceIn(0, 100)
            Spacer(modifier = Modifier.height(10.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceSlate),
                border = BorderStroke(1.dp, AccentPrimary.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = !isUpdating) { onInstallUpdateClick() }
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.SystemUpdate,
                            contentDescription = null,
                            tint = AccentPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isUpdating) {
                                    "Updating to ${updateInfo.latestVersionName}"
                                } else {
                                    "Brow ${updateInfo.latestVersionName} Available"
                                },
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = when {
                                    isUpdating -> otaStatusMessage ?: "Downloading update…"
                                    otaStatusMessage?.contains("failed", ignoreCase = true) == true -> otaStatusMessage
                                    else -> "Tap to install update"
                                },
                                color = if (!isUpdating && otaStatusMessage?.contains("failed", ignoreCase = true) == true) AccentRed else TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isUpdating) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "$pct%",
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        }
                    }
                    if (isUpdating) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { (otaProgress ?: 0f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = AccentPrimary,
                            trackColor = SurfaceElevated
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Shortcuts Section Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Shortcuts",
                color = TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.3).sp
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(SurfaceElevated)
                    .border(1.dp, SurfaceBorder, RoundedCornerShape(999.dp))
                    .clickable { showAddSiteDialog = true }
                    .padding(horizontal = 11.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "New Shortcut",
                        tint = TextPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "New",
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (sitesWithLinks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(SurfaceSlate)
                            .border(1.dp, SurfaceBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Language,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Your shortcuts live here",
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        letterSpacing = (-0.2).sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Pin favorite sites and organize saved videos into custom lists.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Button(
                        onClick = { showAddSiteDialog = true },
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TextPrimary,
                            contentColor = BgObsidian
                        )
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Shortcut", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            }
        } else {
            // Symmetrical Grid of Shortcuts (tap to open, long-press to edit, long-press & drag to reorder)
            val gridState = rememberLazyGridState()
            val haptics = LocalHapticFeedback.current
            var orderedSites by remember { mutableStateOf(sitesWithLinks) }
            var draggingSiteId by remember { mutableStateOf<Long?>(null) }
            var dragVisualOffset by remember { mutableStateOf(Offset.Zero) }
            var dragFingerPos by remember { mutableStateOf(Offset.Zero) }
            var dragStartFingerPos by remember { mutableStateOf(Offset.Zero) }
            var hasDragged by remember { mutableStateOf(false) }

            LaunchedEffect(sitesWithLinks, draggingSiteId) {
                if (draggingSiteId == null) {
                    orderedSites = sitesWithLinks
                }
            }

            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = 100.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .pointerInput(Unit) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { startOffset ->
                                val hit = gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                    startOffset.x >= info.offset.x &&
                                        startOffset.x <= info.offset.x + info.size.width &&
                                        startOffset.y >= info.offset.y &&
                                        startOffset.y <= info.offset.y + info.size.height
                                }
                                val id = hit?.key as? Long
                                if (id != null) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    draggingSiteId = id
                                    dragFingerPos = startOffset
                                    dragStartFingerPos = startOffset
                                    dragVisualOffset = Offset.Zero
                                    hasDragged = false
                                }
                            },
                            onDrag = { change, dragAmount ->
                                val activeId = draggingSiteId ?: return@detectDragGesturesAfterLongPress
                                change.consume()
                                dragFingerPos += dragAmount
                                dragVisualOffset += dragAmount
                                if (!hasDragged && (dragFingerPos - dragStartFingerPos).getDistance() > 16f) {
                                    hasDragged = true
                                }
                                val visible = gridState.layoutInfo.visibleItemsInfo
                                val currentInfo = visible.firstOrNull { it.key == activeId }
                                val targetInfo = visible.firstOrNull { info ->
                                    info.key != activeId &&
                                        dragFingerPos.x >= info.offset.x &&
                                        dragFingerPos.x <= info.offset.x + info.size.width &&
                                        dragFingerPos.y >= info.offset.y &&
                                        dragFingerPos.y <= info.offset.y + info.size.height
                                }
                                if (currentInfo != null && targetInfo != null) {
                                    val fromIndex = orderedSites.indexOfFirst { it.site.id == activeId }
                                    val toIndex = orderedSites.indexOfFirst { it.site.id == targetInfo.key }
                                    if (fromIndex >= 0 && toIndex >= 0 && fromIndex != toIndex) {
                                        val updated = orderedSites.toMutableList()
                                        val moved = updated.removeAt(fromIndex)
                                        updated.add(toIndex, moved)
                                        orderedSites = updated
                                        dragVisualOffset -= Offset(
                                            (targetInfo.offset.x - currentInfo.offset.x).toFloat(),
                                            (targetInfo.offset.y - currentInfo.offset.y).toFloat()
                                        )
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            },
                            onDragEnd = {
                                val activeId = draggingSiteId
                                val didDrag = hasDragged
                                val finalOrder = orderedSites.map { it.site }
                                draggingSiteId = null
                                dragVisualOffset = Offset.Zero
                                hasDragged = false
                                if (activeId != null) {
                                    if (didDrag) {
                                        onReorderShortcuts(finalOrder)
                                    } else {
                                        editingShortcut = orderedSites.firstOrNull { it.site.id == activeId }?.site
                                    }
                                }
                            },
                            onDragCancel = {
                                draggingSiteId = null
                                dragVisualOffset = Offset.Zero
                                hasDragged = false
                                orderedSites = sitesWithLinks
                            }
                        )
                    }
            ) {
                items(orderedSites, key = { it.site.id }) { item ->
                    val isDragging = item.site.id == draggingSiteId
                    val itemModifier = if (isDragging) {
                        Modifier
                            .zIndex(10f)
                            .graphicsLayer {
                                translationX = dragVisualOffset.x
                                translationY = dragVisualOffset.y
                                scaleX = 1.06f
                                scaleY = 1.06f
                                shadowElevation = 24f
                            }
                    } else {
                        Modifier.animateItem()
                    }
                    ShortcutIconCard(
                        item = item,
                        isDragging = isDragging,
                        modifier = itemModifier,
                        onClick = {
                            if (draggingSiteId == null) {
                                selectedListId = item.lists.firstOrNull()?.id
                                selectedSiteId = item.site.id
                            }
                        }
                    )
                }
            }
        }
    }

    // Shortcut Lists & Saved Links Bottom Sheet
    if (selectedSiteWithLinks != null) {
        val site = selectedSiteWithLinks.site
        val lists = selectedSiteWithLinks.lists
        val allLinks = selectedSiteWithLinks.links
        val firstListId = lists.firstOrNull()?.id
        val activeListId = selectedListId ?: firstListId
        val activeListLinks = remember(allLinks, activeListId, firstListId) {
            if (activeListId == null) {
                allLinks
            } else {
                allLinks.filter { link ->
                    link.listId == activeListId || (link.listId == null && activeListId == firstListId)
                }
            }
        }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        ModalBottomSheet(
            onDismissRequest = { selectedSiteId = null },
            sheetState = sheetState,
            containerColor = SurfaceSlate
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp)
            ) {
                // Header: Shortcut icon, title, Edit button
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
                            text = "${site.domain} · ${allLinks.size} saved",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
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

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            selectedSiteId = null
                            onOpenUrl(site.homepageUrl)
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TextPrimary,
                            contentColor = BgObsidian
                        ),
                        modifier = Modifier.weight(1f).height(42.dp)
                    ) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Site", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                    FilledTonalButton(
                        onClick = { showAddLinkForSite = site },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = SurfaceElevated,
                            contentColor = TextPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .border(1.dp, SurfaceBorder, RoundedCornerShape(12.dp))
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save Link", fontWeight = FontWeight.Medium, fontSize = 13.sp)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Draggable Pill List Tabs (Crisp white active pill, subtle bordered inactive pills)
                val density = LocalDensity.current
                val swapThresholdPx = with(density) { 56.dp.toPx() }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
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
                            .clickable { showCreateListForSiteId = site.id }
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

                if (activeListLinks.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Nothing saved yet",
                            color = TextPrimary,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tap ★ while browsing to save pages and video previews here.",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(activeListLinks, key = { it.id }) { link ->
                            SavedLinkThumbnailCard(
                                link = link,
                                fallbackIconUrl = site.iconUrl,
                                onClick = {
                                    selectedSiteId = null
                                    onOpenUrl(link.url)
                                },
                                onLongClick = { editingLink = link },
                                onDelete = { onDeleteLink(link) }
                            )
                        }
                    }
                }
            }
        }
    }

    // New Shortcut Dialog
    if (showAddSiteDialog) {
        var urlInput by remember { mutableStateOf("") }
        var nameInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddSiteDialog = false },
            containerColor = SurfaceSlate,
            title = { Text("New Shortcut", color = TextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Website address") },
                        placeholder = { Text("youtube.com", color = TextTertiary) },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Name (optional)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddSite(urlInput, nameInput)
                        showAddSiteDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = BgObsidian)
                ) { Text("Add", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showAddSiteDialog = false }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }

    // Long-Press Edit Shortcut Dialog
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
                        label = { Text("Address") },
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
                        if (selectedSiteId == target.id) selectedSiteId = null
                        editingShortcut = null
                    }) {
                        Text("Delete", color = AccentRed)
                    }
                    TextButton(onClick = { editingShortcut = null }) { Text("Cancel", color = TextSecondary) }
                }
            }
        )
    }

    // Create New List Dialog
    if (showCreateListForSiteId != null) {
        val targetSiteId = showCreateListForSiteId!!
        var listName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateListForSiteId = null },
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
                        onCreateList(targetSiteId, listName)
                        showCreateListForSiteId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = BgObsidian)
                ) { Text("Create", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateListForSiteId = null }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }

    // Long-Press Edit List Dialog
    if (editingList != null) {
        val targetList = editingList!!
        val siblingLists = selectedSiteWithLinks?.lists.orEmpty()
        val currentIdx = siblingLists.indexOfFirst { it.id == targetList.id }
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
                    if (siblingLists.size > 1 && currentIdx >= 0) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    if (currentIdx > 0) {
                                        val m = siblingLists.toMutableList()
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
                                    if (currentIdx < siblingLists.lastIndex) {
                                        val m = siblingLists.toMutableList()
                                        val item = m.removeAt(currentIdx)
                                        m.add(currentIdx + 1, item)
                                        onReorderLists(m)
                                    }
                                },
                                enabled = currentIdx < siblingLists.lastIndex,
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
                    if (siblingLists.size > 1) {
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

    // Save Link Dialog
    if (showAddLinkForSite != null) {
        val targetSite = showAddLinkForSite!!
        var urlInput by remember { mutableStateOf("https://${targetSite.domain}/") }
        var titleInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddLinkForSite = null },
            containerColor = SurfaceSlate,
            title = { Text("Save Link", color = TextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("Title") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Address") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddLink(urlInput, titleInput, selectedListId)
                        showAddLinkForSite = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = BgObsidian)
                ) { Text("Save", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showAddLinkForSite = null }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }

    // Long-Press Edit / Move Link Dialog
    if (editingLink != null) {
        val targetLink = editingLink!!
        val availableLists = selectedSiteWithLinks?.lists.orEmpty()
        var titleInput by remember(targetLink.id) { mutableStateOf(targetLink.title) }
        var chosenListId by remember(targetLink.id) { mutableStateOf(targetLink.listId ?: availableLists.firstOrNull()?.id) }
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
                    if (availableLists.size > 1) {
                        Text("List", color = TextSecondary, fontSize = 12.sp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            availableLists.forEach { listOption ->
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
            // 16:9 Streamable Video Thumbnail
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

@Composable
private fun ShortcutIconCard(
    item: SiteWithLinks,
    isDragging: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isDragging) SurfaceElevated else SurfaceSlate
        ),
        border = BorderStroke(
            width = if (isDragging) 1.5.dp else 1.dp,
            color = if (isDragging) TextPrimary.copy(alpha = 0.65f) else SurfaceBorder
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .height(112.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (item.links.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(SurfaceElevated)
                        .border(0.5.dp, SurfaceBorder, RoundedCornerShape(999.dp))
                        .padding(horizontal = 6.dp, vertical = 1.5.dp)
                ) {
                    Text(
                        text = "${item.links.size}",
                        color = TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(SurfaceElevated)
                        .border(0.5.dp, SurfaceBorder, RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = item.site.iconUrl,
                        contentDescription = item.site.displayName,
                        modifier = Modifier.size(30.dp).clip(RoundedCornerShape(7.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = item.site.displayName,
                    color = TextPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

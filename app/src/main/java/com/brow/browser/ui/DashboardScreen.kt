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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SystemUpdate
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
import com.brow.browser.data.TabItem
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

@Composable
fun DashboardScreen(
    sitesWithLinks: List<SiteWithLinks>,
    openTabs: List<TabItem>,
    vpnState: VpnUiState,
    adBlockedCount: Int,
    updateInfo: UpdateInfo?,
    otaProgress: Float?,
    otaStatusMessage: String?,
    onShortcutClick: (SavedSiteEntity) -> Unit,
    onAddSite: (url: String, name: String) -> Unit,
    onUpdateShortcut: (site: SavedSiteEntity, newName: String, newUrl: String) -> Unit,
    onReorderShortcuts: (ordered: List<SavedSiteEntity>) -> Unit,
    onDeleteSite: (SavedSiteEntity) -> Unit,
    onConnectVpnClick: () -> Unit,
    onDisconnectVpnClick: () -> Unit,
    onInstallUpdateClick: () -> Unit
) {
    var showAddSiteDialog by remember { mutableStateOf(false) }
    var editingShortcut by remember { mutableStateOf<SavedSiteEntity?>(null) }

    val isVpnBusy = vpnState.status == VpnStatus.CONNECTING || vpnState.status == VpnStatus.REGISTERING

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
                    val siteOpenTabs = openTabs.filter { it.siteDomain == item.site.domain }
                    ShortcutIconCard(
                        item = item,
                        openTabCount = siteOpenTabs.size,
                        hasPlayingAudio = siteOpenTabs.any { it.isPlayingAudio },
                        isDragging = isDragging,
                        modifier = itemModifier,
                        onClick = {
                            if (draggingSiteId == null) {
                                onShortcutClick(item.site)
                            }
                        }
                    )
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
                    }) {
                        Text("Delete", color = AccentRed)
                    }
                    TextButton(onClick = { editingShortcut = null }) { Text("Cancel", color = TextSecondary) }
                }
            }
        )
    }
}

@Composable
private fun ShortcutIconCard(
    item: SiteWithLinks,
    openTabCount: Int,
    hasPlayingAudio: Boolean,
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
            color = when {
                isDragging -> TextPrimary.copy(alpha = 0.65f)
                hasPlayingAudio -> AccentGreen.copy(alpha = 0.55f)
                else -> SurfaceBorder
            }
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .height(112.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Top-left: Mini-window open tabs badge (+ audio indicator when playing)
            if (openTabCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(7.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (hasPlayingAudio) AccentGreen.copy(alpha = 0.16f) else SurfaceElevated
                        )
                        .border(
                            0.5.dp,
                            if (hasPlayingAudio) AccentGreen.copy(alpha = 0.55f) else SurfaceBorder,
                            RoundedCornerShape(999.dp)
                        )
                        .padding(horizontal = 5.5.dp, vertical = 2.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (hasPlayingAudio) Icons.AutoMirrored.Filled.VolumeUp else Icons.Default.WebAsset,
                            contentDescription = "Open tabs",
                            tint = if (hasPlayingAudio) AccentGreen else TextPrimary.copy(alpha = 0.85f),
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "$openTabCount",
                            color = if (hasPlayingAudio) AccentGreen else TextPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Top-right: Saved links count badge with mini star icon
            if (item.links.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(SurfaceElevated)
                        .border(0.5.dp, SurfaceBorder, RoundedCornerShape(999.dp))
                        .padding(horizontal = 5.5.dp, vertical = 2.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = "Saved links",
                            tint = AccentGold.copy(alpha = 0.85f),
                            modifier = Modifier.size(10.5.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "${item.links.size}",
                            color = TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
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

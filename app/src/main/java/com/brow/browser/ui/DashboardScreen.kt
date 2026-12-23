package com.brow.browser.ui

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
import com.brow.browser.data.UpdateInfo
import com.brow.browser.data.VpnStatus
import com.brow.browser.data.VpnUiState
import com.brow.browser.ui.theme.AccentCyan
import com.brow.browser.ui.theme.AccentGreen
import com.brow.browser.ui.theme.AccentOrange
import com.brow.browser.ui.theme.AccentRed
import com.brow.browser.ui.theme.BgObsidian
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.SurfaceSlate
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary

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
        Spacer(modifier = Modifier.height(12.dp))

        // Compact Status Banner (WARP VPN + Ad Blocker + live connect progress)
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceSlate),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    if (isVpnBusy) onDisconnectVpnClick() else onConnectVpnClick()
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val vpnColor = when (vpnState.status) {
                        VpnStatus.CONNECTED -> AccentGreen
                        VpnStatus.CONNECTING, VpnStatus.REGISTERING -> AccentOrange
                        VpnStatus.ERROR -> AccentRed
                        VpnStatus.DISCONNECTED -> TextSecondary
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(vpnColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = "WARP VPN",
                            tint = vpnColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (vpnState.status) {
                                VpnStatus.CONNECTED -> "Cloudflare WARP Active"
                                VpnStatus.CONNECTING, VpnStatus.REGISTERING -> "Connecting WARP (${vpnState.elapsedSeconds}s)..."
                                VpnStatus.ERROR -> "WARP Connection Failed"
                                VpnStatus.DISCONNECTED -> "WARP VPN Off"
                            },
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = if (isVpnBusy) vpnState.statusMessage else "${vpnState.statusMessage} • $adBlockedCount ads blocked",
                            color = if (vpnState.status == VpnStatus.ERROR) AccentRed else TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            vpnState.status == VpnStatus.CONNECTED -> "ON"
                            isVpnBusy -> "CANCEL"
                            else -> "CONNECT"
                        },
                        color = if (isVpnBusy) AccentRed else vpnColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
                if (isVpnBusy) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { (vpnState.connectProgress ?: 0.1f).coerceIn(0.05f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = AccentOrange,
                        trackColor = SurfaceElevated
                    )
                }
            }
        }

        // OTA Update Banner if a new GitHub Release is available (single-flight with live progress)
        if (updateInfo?.isUpdateAvailable == true) {
            val isUpdating = otaProgress != null
            val pct = ((otaProgress ?: 0f) * 100f).toInt().coerceIn(0, 100)
            Spacer(modifier = Modifier.height(10.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = AccentOrange.copy(alpha = 0.18f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !isUpdating) { onInstallUpdateClick() }
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = AccentOrange)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isUpdating) {
                                    "Updating to v${updateInfo.latestVersionName}..."
                                } else {
                                    "Update v${updateInfo.latestVersionName} Ready"
                                },
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = when {
                                    isUpdating -> otaStatusMessage ?: "Downloading update..."
                                    otaStatusMessage?.contains("failed", ignoreCase = true) == true -> otaStatusMessage
                                    updateInfo.deltaDownloadUrl != null -> "Tap to install fast Delta OTA update"
                                    else -> "Tap to download & install OTA update"
                                },
                                color = if (!isUpdating && otaStatusMessage?.contains("failed", ignoreCase = true) == true) AccentRed else TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isUpdating) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "$pct%",
                                color = AccentOrange,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                    if (isUpdating) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { (otaProgress ?: 0f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = AccentOrange,
                            trackColor = SurfaceSlate
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Shortcuts",
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = { showAddSiteDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Shortcut")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (sitesWithLinks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = TextSecondary.copy(alpha = 0.5f),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No shortcuts yet",
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Add your favorite shortcuts or tap the ★ button\nwhile browsing to save links into lists.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { showAddSiteDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add First Shortcut")
                    }
                }
            }
        } else {
            // Main Menu: Grid of Shortcut Icons (tap to open lists, long-press to edit shortcut)
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 104.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(sitesWithLinks, key = { it.site.id }) { item ->
                    ShortcutIconCard(
                        item = item,
                        onClick = {
                            selectedListId = item.lists.firstOrNull()?.id
                            selectedSiteId = item.site.id
                        },
                        onLongClick = { editingShortcut = item.site }
                    )
                }
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceSlate.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .height(116.dp)
                            .clickable { showAddSiteDialog = true }
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Add Shortcut",
                                tint = AccentOrange,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Add Shortcut", color = TextSecondary, fontSize = 12.sp)
                        }
                    }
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
                    .padding(bottom = 26.dp)
            ) {
                // Header: Shortcut icon, title, Open & Edit buttons
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AsyncImage(
                        model = site.iconUrl,
                        contentDescription = site.displayName,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(SurfaceElevated),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = site.displayName,
                            color = TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${site.domain} • ${allLinks.size} link${if (allLinks.size == 1) "" else "s"}",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    IconButton(onClick = { editingShortcut = site }) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Shortcut", tint = TextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            selectedSiteId = null
                            onOpenUrl(site.homepageUrl)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open")
                    }
                    FilledTonalButton(
                        onClick = { showAddLinkForSite = site },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Link")
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Draggable Named List Tabs Bar (tap to switch, long-press to edit, drag horizontally to reorder)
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
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) AccentOrange else SurfaceElevated)
                                .then(
                                    if (dragOffsetX != 0f) {
                                        Modifier.border(1.dp, AccentCyan, RoundedCornerShape(10.dp))
                                    } else {
                                        Modifier
                                    }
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
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = listItem.name,
                                    color = if (isSelected) Color.White else TextPrimary,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 13.sp,
                                    maxLines = 1
                                )
                                if (count > 0) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "$count",
                                        color = if (isSelected) Color.White.copy(alpha = 0.85f) else TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    // + New List button
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(SurfaceElevated)
                            .clickable { showCreateListForSiteId = site.id }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "New List",
                                tint = AccentOrange,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("List", color = AccentOrange, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Long-press a list to rename • Drag left/right to reorder",
                    color = TextSecondary.copy(alpha = 0.7f),
                    fontSize = 10.sp
                )

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = SurfaceElevated)
                Spacer(modifier = Modifier.height(10.dp))

                if (activeListLinks.isEmpty()) {
                    Text(
                        text = "No saved links in this list yet.\nOpen the shortcut and tap ★ to save links with their video thumbnails.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 18.dp)
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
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

    // Add Shortcut Dialog
    if (showAddSiteDialog) {
        var urlInput by remember { mutableStateOf("") }
        var nameInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddSiteDialog = false },
            containerColor = SurfaceSlate,
            title = { Text("Add Shortcut", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Site URL (e.g. youtube.com)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Shortcut name (optional)") },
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
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddSiteDialog = false }) { Text("Cancel") }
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
            title = { Text("Edit Shortcut", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Shortcut Name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Homepage URL") },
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
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
                ) { Text("Save") }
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
                    TextButton(onClick = { editingShortcut = null }) { Text("Cancel") }
                }
            }
        )
    }

    // Create New List Tab Dialog
    if (showCreateListForSiteId != null) {
        val targetSiteId = showCreateListForSiteId!!
        var listName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateListForSiteId = null },
            containerColor = SurfaceSlate,
            title = { Text("New List Tab", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = listName,
                    onValueChange = { listName = it },
                    label = { Text("List name (e.g. Favorites, Watch Later)") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateList(targetSiteId, listName)
                        showCreateListForSiteId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateListForSiteId = null }) { Text("Cancel") }
            }
        )
    }

    // Long-Press Edit List Tab Dialog (Rename, Move Left/Right, Delete)
    if (editingList != null) {
        val targetList = editingList!!
        val siblingLists = selectedSiteWithLinks?.lists.orEmpty()
        val currentIdx = siblingLists.indexOfFirst { it.id == targetList.id }
        var nameInput by remember(targetList.id) { mutableStateOf(targetList.name) }
        AlertDialog(
            onDismissRequest = { editingList = null },
            containerColor = SurfaceSlate,
            title = { Text("Edit List", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("List Name") },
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
                            ) { Text("◀ Move Left", fontSize = 12.sp) }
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
                            ) { Text("Move Right ▶", fontSize = 12.sp) }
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
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
                ) { Text("Save") }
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
                    TextButton(onClick = { editingList = null }) { Text("Cancel") }
                }
            }
        )
    }

    // Add Link Dialog (saves directly into the currently selected List Tab)
    if (showAddLinkForSite != null) {
        val targetSite = showAddLinkForSite!!
        var urlInput by remember { mutableStateOf("https://${targetSite.domain}/") }
        var titleInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddLinkForSite = null },
            containerColor = SurfaceSlate,
            title = { Text("Save Link in ${targetSite.displayName}", color = TextPrimary) },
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
                        label = { Text("Link URL") },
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
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddLinkForSite = null }) { Text("Cancel") }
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
            title = { Text("Edit Saved Link", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("Title") },
                        singleLine = true
                    )
                    if (availableLists.size > 1) {
                        Text("Move to list:", color = TextSecondary, fontSize = 12.sp)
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
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) AccentOrange else SurfaceElevated)
                                        .clickable { chosenListId = listOption.id }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = listOption.name,
                                        color = if (selected) Color.White else TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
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
                            Text("Reset Thumbnail (re-fetch on next visit)", fontSize = 12.sp)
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
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
                ) { Text("Save") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        onDeleteLink(targetLink)
                        editingLink = null
                    }) {
                        Text("Delete", color = AccentRed)
                    }
                    TextButton(onClick = { editingLink = null }) { Text("Cancel") }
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
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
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
            // 16:9 Streamable Video Thumbnail (falls back cleanly to shortcut icon if not yet visited)
            Box(
                modifier = Modifier
                    .width(104.dp)
                    .height(60.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(BgObsidian),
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
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.65f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                } else {
                    AsyncImage(
                        model = fallbackIconUrl,
                        contentDescription = link.title,
                        modifier = Modifier.size(28.dp).clip(RoundedCornerShape(6.dp)),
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
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = link.url.removePrefix("https://").removePrefix("http://").removePrefix("www."),
                    color = TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Remove link",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShortcutIconCard(
    item: SiteWithLinks,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceSlate),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .height(116.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Link count badge in top-right corner
            if (item.links.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(CircleShape)
                        .background(AccentCyan.copy(alpha = 0.2f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "${item.links.size}",
                        color = AccentCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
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
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(SurfaceElevated),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = item.site.iconUrl,
                        contentDescription = item.site.displayName,
                        modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = item.site.displayName,
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

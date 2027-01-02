package com.brow.browser.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.brow.browser.data.SavedSiteEntity
import com.brow.browser.data.SiteWithLinks
import com.brow.browser.data.TabItem
import com.brow.browser.data.UpdateInfo
import com.brow.browser.data.VpnStatus
import com.brow.browser.data.VpnUiState
import com.brow.browser.ui.components.BrowEmptyCard
import com.brow.browser.ui.components.BrowPrimaryButton
import com.brow.browser.ui.components.BrowSectionHeader
import com.brow.browser.ui.components.SiteFavicon
import com.brow.browser.ui.components.VpnStatusVisuals
import com.brow.browser.ui.dashboard.AddShortcutDialog
import com.brow.browser.ui.dashboard.EditShortcutDialog
import com.brow.browser.ui.theme.AccentGreen
import com.brow.browser.ui.theme.AccentPrimary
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

    // Pre-group open tabs by siteDomain once (O(T) instead of O(S * T))
    val tabsByDomain = remember(openTabs) { openTabs.groupBy { it.siteDomain } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(14.dp))

        // Refined OLED Protection Status Card
        VpnStatusBannerCard(
            vpnState = vpnState,
            adBlockedCount = adBlockedCount,
            onConnectClick = onConnectVpnClick,
            onDisconnectClick = onDisconnectVpnClick
        )

        // Optional OTA Update Banner
        if (updateInfo?.isUpdateAvailable == true) {
            Spacer(Modifier.height(10.dp))
            OtaUpdateCard(
                updateInfo = updateInfo,
                otaProgress = otaProgress,
                otaStatusMessage = otaStatusMessage,
                onInstallClick = onInstallUpdateClick
            )
        }

        Spacer(Modifier.height(18.dp))

        // Shortcuts Section Header
        BrowSectionHeader(
            title = "Shortcuts",
            trailing = {
                Row(
                    modifier = Modifier
                        .clip(PillShape)
                        .background(SurfaceElevated)
                        .border(1.dp, SurfaceBorder, PillShape)
                        .clickable { showAddSiteDialog = true }
                        .padding(horizontal = 11.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "New",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        )

        Spacer(Modifier.height(10.dp))

        if (sitesWithLinks.isEmpty()) {
            BrowEmptyCard(
                icon = Icons.Default.Bookmarks,
                title = "Your quick-launch shelf is empty",
                subtitle = "Add your favorite video sites for 1-tap browsing, saved lists, and instant open-tab switching.",
                action = {
                    BrowPrimaryButton(
                        text = "Add First Shortcut",
                        icon = Icons.Default.Add,
                        onClick = { showAddSiteDialog = true }
                    )
                }
            )
        } else {
            DraggableShortcutGrid(
                sitesWithLinks = sitesWithLinks,
                tabsByDomain = tabsByDomain,
                onShortcutClick = onShortcutClick,
                onEditShortcut = { editingShortcut = it },
                onReorderShortcuts = onReorderShortcuts,
                modifier = Modifier.weight(1f)
            )
        }
    }

    if (showAddSiteDialog) {
        AddShortcutDialog(
            onAdd = onAddSite,
            onDismiss = { showAddSiteDialog = false }
        )
    }

    editingShortcut?.let { site ->
        EditShortcutDialog(
            site = site,
            onSave = { newName, newUrl -> onUpdateShortcut(site, newName, newUrl) },
            onDelete = { onDeleteSite(site) },
            onDismiss = { editingShortcut = null }
        )
    }
}

@Composable
private fun VpnStatusBannerCard(
    vpnState: VpnUiState,
    adBlockedCount: Int,
    onConnectClick: () -> Unit,
    onDisconnectClick: () -> Unit
) {
    val isConnected = vpnState.status == VpnStatus.CONNECTED
    val isBusy = VpnStatusVisuals.isBusy(vpnState.status)
    val accent = VpnStatusVisuals.accentColor(vpnState.status)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(BrowRadius.lg),
        colors = CardDefaults.cardColors(containerColor = SurfaceSlate),
        border = BorderStroke(
            width = 1.dp,
            color = if (isConnected) AccentGreen.copy(alpha = 0.35f) else SurfaceBorder
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(BrowRadius.md))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (isConnected) {
                                if (vpnState.isExternalVpn) "System VPN Active" else "Private Tunnel Active"
                            } else {
                                VpnStatusVisuals.shortLabel(vpnState)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                    }
                    val sub = buildString {
                        if (isConnected) {
                            vpnState.exitColo?.takeIf { it.isNotBlank() }?.let { append("$it · ") }
                            append(if (adBlockedCount > 0) "$adBlockedCount ads blocked" else "Kill switch armed")
                        } else {
                            append(vpnState.statusMessage)
                        }
                    }
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(PillShape)
                        .background(if (isConnected) SurfaceElevated else TextPrimary)
                        .border(
                            width = 1.dp,
                            color = if (isConnected) SurfaceBorder else BgObsidian,
                            shape = PillShape
                        )
                        .clickable(enabled = !isBusy) {
                            if (isConnected) onDisconnectClick() else onConnectClick()
                        }
                        .padding(horizontal = 13.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = when {
                            isBusy -> "..."
                            isConnected -> "Disconnect"
                            else -> "Connect"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isConnected) TextSecondary else BgObsidian
                    )
                }
            }

            if (isBusy) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(PillShape),
                    color = accent,
                    trackColor = SurfaceBorder
                )
            }
        }
    }
}

@Composable
private fun OtaUpdateCard(
    updateInfo: UpdateInfo,
    otaProgress: Float?,
    otaStatusMessage: String?,
    onInstallClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(BrowRadius.md),
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, AccentGreen.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.SystemUpdate,
                    contentDescription = null,
                    tint = AccentGreen,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Brow v${updateInfo.latestVersionName} available",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = otaStatusMessage ?: "Fast in-app update ready",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(PillShape)
                        .background(AccentGreen)
                        .clickable(enabled = otaProgress == null, onClick = onInstallClick)
                        .padding(horizontal = 13.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (otaProgress != null) "${(otaProgress * 100f).toInt()}%" else "Update",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = BgObsidian
                    )
                }
            }
            if (otaProgress != null) {
                LinearProgressIndicator(
                    progress = { otaProgress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(PillShape),
                    color = AccentGreen,
                    trackColor = SurfaceBorder
                )
            }
        }
    }
}

@Composable
private fun DraggableShortcutGrid(
    sitesWithLinks: List<SiteWithLinks>,
    tabsByDomain: Map<String, List<TabItem>>,
    onShortcutClick: (SavedSiteEntity) -> Unit,
    onEditShortcut: (SavedSiteEntity) -> Unit,
    onReorderShortcuts: (List<SavedSiteEntity>) -> Unit,
    modifier: Modifier = Modifier
) {
    val gridState = rememberLazyGridState()
    val haptic = LocalHapticFeedback.current
    var orderedSites by remember { mutableStateOf(sitesWithLinks) }
    var draggingSiteId by remember { mutableStateOf<Long?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var didDragMove by remember { mutableStateOf(false) }

    LaunchedEffect(sitesWithLinks) {
        if (draggingSiteId == null) {
            orderedSites = sitesWithLinks
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 104.dp),
        state = gridState,
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(orderedSites.size) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { startOffset ->
                        val hit = gridState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                            startOffset.x.toInt() in item.offset.x..(item.offset.x + item.size.width) &&
                                startOffset.y.toInt() in item.offset.y..(item.offset.y + item.size.height)
                        }
                        if (hit != null && hit.index in orderedSites.indices) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            draggingSiteId = orderedSites[hit.index].site.id
                            dragOffsetX = 0f
                            dragOffsetY = 0f
                            didDragMove = false
                        }
                    },
                    onDrag = { change, dragAmount ->
                        val dragId = draggingSiteId ?: return@detectDragGesturesAfterLongPress
                        change.consume()
                        dragOffsetX += dragAmount.x
                        dragOffsetY += dragAmount.y
                        if (kotlin.math.abs(dragOffsetX) > 14f || kotlin.math.abs(dragOffsetY) > 14f) {
                            didDragMove = true
                        }
                        val currentIndex = orderedSites.indexOfFirst { it.site.id == dragId }
                        if (currentIndex < 0) return@detectDragGesturesAfterLongPress
                        val currentInfo = gridState.layoutInfo.visibleItemsInfo
                            .firstOrNull { it.index == currentIndex }
                            ?: return@detectDragGesturesAfterLongPress
                        val center = Offset(
                            x = currentInfo.offset.x + currentInfo.size.width / 2f + dragOffsetX,
                            y = currentInfo.offset.y + currentInfo.size.height / 2f + dragOffsetY
                        )
                        val targetInfo = gridState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                            item.index != currentIndex &&
                                center.x.toInt() in item.offset.x..(item.offset.x + item.size.width) &&
                                center.y.toInt() in item.offset.y..(item.offset.y + item.size.height)
                        }
                        if (targetInfo != null && targetInfo.index in orderedSites.indices) {
                            val mutable = orderedSites.toMutableList()
                            val moved = mutable.removeAt(currentIndex)
                            mutable.add(targetInfo.index, moved)
                            orderedSites = mutable
                            dragOffsetX -= (targetInfo.offset.x - currentInfo.offset.x)
                            dragOffsetY -= (targetInfo.offset.y - currentInfo.offset.y)
                            didDragMove = true
                        }
                    },
                    onDragEnd = {
                        val dragId = draggingSiteId
                        draggingSiteId = null
                        dragOffsetX = 0f
                        dragOffsetY = 0f
                        if (dragId != null) {
                            if (didDragMove) {
                                onReorderShortcuts(orderedSites.map { it.site })
                            } else {
                                orderedSites.firstOrNull { it.site.id == dragId }?.site?.let(onEditShortcut)
                            }
                        }
                    },
                    onDragCancel = {
                        draggingSiteId = null
                        dragOffsetX = 0f
                        dragOffsetY = 0f
                    }
                )
            },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        items(orderedSites, key = { it.site.id }) { item ->
            val siteTabs = tabsByDomain[item.site.domain].orEmpty()
            val isDragging = draggingSiteId == item.site.id
            ShortcutIconCard(
                site = item.site,
                savedLinksCount = item.links.size,
                openTabsCount = siteTabs.size,
                hasPlayingAudio = siteTabs.any { it.isPlayingAudio },
                isDragging = isDragging,
                onClick = { onShortcutClick(item.site) },
                onLongClick = { onEditShortcut(item.site) },
                modifier = Modifier
                    .zIndex(if (isDragging) 1f else 0f)
                    .graphicsLayer {
                        if (isDragging) {
                            translationX = dragOffsetX
                            translationY = dragOffsetY
                            scaleX = 1.05f
                            scaleY = 1.05f
                        }
                    }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShortcutIconCard(
    site: SavedSiteEntity,
    savedLinksCount: Int,
    openTabsCount: Int,
    hasPlayingAudio: Boolean,
    isDragging: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(BrowRadius.lg)
    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(114.dp)
            .clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = if (isDragging) SurfaceHover else SurfaceElevated
        ),
        border = BorderStroke(
            width = if (isDragging || hasPlayingAudio) 1.5.dp else 1.dp,
            color = when {
                isDragging -> AccentPrimary
                hasPlayingAudio -> AccentGreen.copy(alpha = 0.7f)
                else -> SurfaceBorder
            }
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            // Non-colliding top badges: open-tabs on left, saved-links count on right
            if (openTabsCount > 0) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .clip(PillShape)
                        .background(
                            if (hasPlayingAudio) AccentGreen.copy(alpha = 0.18f)
                            else AccentPrimary.copy(alpha = 0.16f)
                        )
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (hasPlayingAudio) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Playing audio",
                            tint = AccentGreen,
                            modifier = Modifier.size(10.dp)
                        )
                    }
                    Text(
                        text = "$openTabsCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasPlayingAudio) AccentGreen else AccentPrimary
                    )
                }
            }

            if (savedLinksCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(PillShape)
                        .background(SurfaceSlate)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "$savedLinksCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary
                    )
                }
            }

            // Centered favicon + crisp site label (padded down slightly so badges never overlap)
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(top = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                SiteFavicon(
                    label = site.displayName.ifBlank { site.domain },
                    iconUrl = site.iconUrl,
                    size = 42.dp,
                    cornerRadius = BrowRadius.md
                )
                Text(
                    text = site.displayName.ifBlank { site.domain },
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

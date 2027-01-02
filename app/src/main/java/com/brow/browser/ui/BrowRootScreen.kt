package com.brow.browser.ui

import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.brow.browser.data.VpnStatus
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
import org.mozilla.geckoview.GeckoView

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun BrowRootScreen(
    viewModel: BrowViewModel,
    onRequestVpnConnect: () -> Unit,
    onRequestBluetoothPermission: () -> Unit
) {
    val sitesWithLinks by viewModel.sitesWithLinks.collectAsState()
    val vpnState by viewModel.vpnState.collectAsState()
    val safeBrowsingState by viewModel.safeBrowsingState.collectAsState()
    val adBlockedCount by viewModel.adBlockedCount.collectAsState()
    val adBlockEnabled by viewModel.adBlockEnabled.collectAsState()
    val ublockState by viewModel.ublockState.collectAsState()
    val adguardState by viewModel.adguardState.collectAsState()
    val blockPopups by viewModel.blockPopups.collectAsState()
    val learnedAdDomains by viewModel.learnedAdDomains.collectAsState()
    val allowedPopupOrigins by viewModel.allowedPopupOrigins.collectAsState()
    val blockedPopups by viewModel.blockedPopups.collectAsState()
    val detectedMedia by viewModel.detectedMedia.collectAsState()
    val downloads by viewModel.downloads.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val pendingDownloadIssue by viewModel.pendingDownloadIssue.collectAsState()
    val hlsVariantsMap by viewModel.hlsVariantsMap.collectAsState()
    val tabs by viewModel.tabs.collectAsState()
    val activeTabId by viewModel.activeTabId.collectAsState()
    val isCurrentPageSaved by viewModel.isCurrentPageSaved.collectAsState()
    val isCurrentPageDefaultLink by viewModel.isCurrentPageDefaultLink.collectAsState()
    val shortcutSliderSiteId by viewModel.shortcutSliderSiteId.collectAsState()
    val speculativeDefaultTabId by viewModel.speculativeDefaultTabId.collectAsState()
    val showDashboard by viewModel.showDashboard.collectAsState()
    val pendingBlockedUrl by viewModel.pendingBlockedUrl.collectAsState()
    val updateInfo by viewModel.updateInfo.collectAsState()
    val otaProgress by viewModel.otaProgress.collectAsState()
    val otaStatusMessage by viewModel.otaStatusMessage.collectAsState()
    val contextMenuData by viewModel.contextMenuData.collectAsState()
    val lastBlockedPopup by viewModel.lastBlockedPopup.collectAsState()
    val videoCompatPrompt by viewModel.videoCompatPrompt.collectAsState()
    val isFullscreen by viewModel.isFullscreen.collectAsState()
    val allowBackgroundVideo by viewModel.allowBackgroundVideo.collectAsState()
    val disableInfiniteScroll by viewModel.disableInfiniteScroll.collectAsState()
    val desktopMode by viewModel.desktopMode.collectAsState()
    val desktopSiteDomains by viewModel.desktopSiteDomains.collectAsState()
    val chromeCompatMode by viewModel.chromeCompatMode.collectAsState()
    val chromeSiteDomains by viewModel.chromeSiteDomains.collectAsState()
    val startupEnforcedSettings by viewModel.startupEnforcedSettings.collectAsState()
    val directDownloadPicker by viewModel.directDownloadPicker.collectAsState()
    val playlistDownloadPicker by viewModel.playlistDownloadPicker.collectAsState()
    val stickyDownloadMetadata by viewModel.stickyDownloadMetadata.collectAsState()
    val recentPlaylistAdd by viewModel.recentPlaylistAdd.collectAsState()
    val saveToListPrompt by viewModel.saveToListPrompt.collectAsState()
    val playlistExportState by viewModel.playlistExportState.collectAsState()
    val archivedVideos by viewModel.archivedVideos.collectAsState()
    val archivedPlaylists by viewModel.archivedPlaylists.collectAsState()
    val wifiSyncState by viewModel.wifiSyncState.collectAsState()
    val popupVideo by viewModel.popupVideo.collectAsState()
    val activeWebPrompt by viewModel.activeWebPrompt.collectAsState()
    val popupExternalPauseToken by viewModel.popupExternalPauseToken.collectAsState()
    val isAppInBackground by viewModel.isAppInBackground.collectAsState()

    val activeTab = tabs.find { it.id == activeTabId }
    val activeSession = activeTabId?.let { viewModel.getSession(it) }

    var urlBarText by remember { mutableStateOf("") }
    var isUrlEditing by remember { mutableStateOf(false) }
    var showTabsSheet by remember { mutableStateOf(false) }
    var showMediaSheet by remember { mutableStateOf(false) }
    var showVideoStudio by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val urlFocusRequester = remember { FocusRequester() }
    val context = LocalContext.current

    fun collapseUrlEditor() {
        isUrlEditing = false
        focusManager.clearFocus()
        urlBarText = if (showDashboard) "" else (activeTab?.url ?: "")
    }

    // Swiping back while URL editor is open collapses it cleanly
    BackHandler(enabled = isUrlEditing) {
        collapseUrlEditor()
    }

    LaunchedEffect(activeTab?.url, showDashboard) {
        if (!isUrlEditing) {
            urlBarText = if (showDashboard) "" else (activeTab?.url ?: "")
        }
    }

    LaunchedEffect(isUrlEditing) {
        if (isUrlEditing) {
            try {
                urlFocusRequester.requestFocus()
            } catch (_: Exception) {
            }
        }
    }

    val isKillSwitchBlocking = vpnState.killSwitchEnabled && vpnState.status != VpnStatus.CONNECTED
    val isImmersiveVideo = isFullscreen && !showDashboard && !isKillSwitchBlocking && activeTab?.loadError == null

    if (safeBrowsingState.isLocked) {
        val activeDownloadsCount = downloads.count {
            it.status == com.brow.browser.data.DownloadStatus.DOWNLOADING ||
                it.status == com.brow.browser.data.DownloadStatus.MUXING
        }
        SafeBrowsingLockGate(
            deviceName = safeBrowsingState.targetDeviceName ?: "Bluetooth device",
            activeDownloadsCount = activeDownloadsCount,
            onRecheck = { viewModel.safeBrowsingManager.refreshConnectionState() },
            onOpenSettings = { showSettingsSheet = true }
        )
    } else {
    val rootModifier = if (isImmersiveVideo) {
        Modifier
            .fillMaxSize()
            .background(Color.Black)
    } else {
        Modifier
            .fillMaxSize()
            .background(BgObsidian)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    }
    Column(modifier = rootModifier) {
        if (!isImmersiveVideo) {
        // Flagship Single-Row Top Bar with Unified Address Capsule
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceSlate)
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isUrlEditing) {
                ToolbarIcon(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    tooltip = "Back",
                    tint = TextPrimary,
                    onClick = { collapseUrlEditor() }
                )
                Spacer(modifier = Modifier.width(4.dp))
            }

            // Unified Address / Search Pill (Shield integrated inside left, Reload inside right)
            val pillBorderColor = if (isUrlEditing) AccentPrimary.copy(alpha = 0.65f) else SurfaceBorder
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(19.dp))
                    .background(SurfaceElevated)
                    .border(1.dp, pillBorderColor, RoundedCornerShape(19.dp))
                    .clickable(enabled = !isUrlEditing) {
                        urlBarText = if (showDashboard) "" else (activeTab?.url ?: "")
                        isUrlEditing = true
                    }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isUrlEditing) {
                    val vpnTint = when (vpnState.status) {
                        VpnStatus.CONNECTED -> AccentGreen
                        VpnStatus.CONNECTING, VpnStatus.REGISTERING -> AccentGold
                        VpnStatus.ERROR -> AccentRed
                        VpnStatus.DISCONNECTED -> TextTertiary
                    }
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .combinedClickable(
                                onClick = {
                                    if (vpnState.status == VpnStatus.CONNECTED) {
                                        showSettingsSheet = true
                                    } else {
                                        onRequestVpnConnect()
                                    }
                                },
                                onLongClick = {
                                    Toast.makeText(context, vpnState.statusMessage, Toast.LENGTH_SHORT).show()
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = "Private Connection",
                            tint = vpnTint,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (isUrlEditing) {
                        BasicTextField(
                            value = urlBarText,
                            onValueChange = { urlBarText = it },
                            singleLine = true,
                            textStyle = TextStyle(color = TextPrimary, fontSize = 14.sp),
                            cursorBrush = SolidColor(AccentPrimary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    if (urlBarText.isNotBlank()) {
                                        isUrlEditing = false
                                        focusManager.clearFocus()
                                        viewModel.openUrlInActiveOrNewTab(urlBarText)
                                    }
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(urlFocusRequester)
                                .onFocusChanged { state ->
                                    if (state.isFocused) isUrlEditing = true
                                },
                            decorationBox = { inner ->
                                if (urlBarText.isEmpty()) {
                                    Text("Search or enter address", color = TextTertiary, fontSize = 13.sp)
                                }
                                inner()
                            }
                        )
                    } else {
                        val displayUrl = if (showDashboard) "" else formatDisplayUrl(activeTab?.url ?: "")
                        Text(
                            text = displayUrl.ifBlank { "Search or enter address" },
                            color = if (displayUrl.isBlank()) TextTertiary else TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (displayUrl.isBlank()) FontWeight.Normal else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isUrlEditing && urlBarText.isNotEmpty()) {
                    ToolbarIcon(
                        icon = Icons.Default.Close,
                        tooltip = "Clear",
                        tint = TextSecondary,
                        size = 24.dp,
                        iconSize = 15.dp,
                        onClick = { urlBarText = "" }
                    )
                } else if (!isUrlEditing && !showDashboard && activeTab != null) {
                    ToolbarIcon(
                        icon = Icons.Default.Refresh,
                        tooltip = "Reload",
                        tint = TextSecondary,
                        size = 24.dp,
                        iconSize = 15.dp,
                        onClick = { viewModel.reload() }
                    )
                }
            }

            if (isUrlEditing) {
                val targetUrl = urlBarText.ifBlank { activeTab?.url ?: "" }
                Spacer(modifier = Modifier.width(4.dp))
                ToolbarIcon(
                    icon = Icons.Default.ContentCopy,
                    tooltip = "Copy link",
                    tint = if (targetUrl.isNotBlank()) TextPrimary else TextTertiary,
                    size = 32.dp,
                    iconSize = 18.dp,
                    onClick = {
                        if (targetUrl.isNotBlank()) {
                            viewModel.copyUrlToClipboard(targetUrl)
                            collapseUrlEditor()
                        }
                    }
                )
                ToolbarIcon(
                    icon = Icons.Default.Share,
                    tooltip = "Share",
                    tint = if (targetUrl.isNotBlank()) TextPrimary else TextTertiary,
                    size = 32.dp,
                    iconSize = 18.dp,
                    onClick = {
                        if (targetUrl.isNotBlank()) {
                            collapseUrlEditor()
                            viewModel.shareUrl(targetUrl)
                        }
                    }
                )
                ToolbarIcon(
                    icon = Icons.Default.ContentPaste,
                    tooltip = "Paste & Go",
                    tint = TextPrimary,
                    size = 32.dp,
                    iconSize = 18.dp,
                    onClick = {
                        val clip = viewModel.readClipboardText()
                        if (!clip.isNullOrBlank()) {
                            isUrlEditing = false
                            focusManager.clearFocus()
                            viewModel.openUrlInActiveOrNewTab(clip)
                        } else {
                            Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            } else {
                Spacer(modifier = Modifier.width(4.dp))
                if (!showDashboard && activeTab != null) {
                    val starFilled = isCurrentPageDefaultLink || isCurrentPageSaved
                    val starTint = when {
                        isCurrentPageDefaultLink -> AccentGreen
                        isCurrentPageSaved -> AccentGold
                        else -> TextSecondary
                    }
                    ToolbarIcon(
                        icon = if (starFilled) Icons.Default.Star else Icons.Outlined.StarBorder,
                        tooltip = when {
                            isCurrentPageDefaultLink -> "Default shortcut link · Hold to edit"
                            isCurrentPageSaved -> "Saved · Hold to edit shortcut"
                            else -> "Save · Hold to edit shortcut"
                        },
                        tint = starTint,
                        size = 32.dp,
                        iconSize = 19.dp,
                        onClick = { viewModel.toggleSaveCurrentPage() },
                        onLongClick = { viewModel.openShortcutEditorForCurrentPage() }
                    )
                }

                // Film / Video Studio button (built-in player, playlists, preview & export)
                Box {
                    ToolbarIcon(
                        icon = Icons.Default.Theaters,
                        tooltip = "Video Studio",
                        tint = if (playlistExportState?.isRunning == true) AccentOrange else TextSecondary,
                        size = 32.dp,
                        iconSize = 19.dp,
                        onClick = {
                            viewModel.onPopupStartedPlaying()
                            showVideoStudio = true
                        }
                    )
                    if (playlistExportState?.isRunning == true) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 4.dp, end = 4.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(AccentOrange)
                        )
                    }
                }

                // Media Downloads button with subtle indicator badge
                Box {
                    ToolbarIcon(
                        icon = Icons.Default.Download,
                        tooltip = "Downloads",
                        tint = if (detectedMedia.isNotEmpty()) TextPrimary else TextSecondary,
                        size = 32.dp,
                        iconSize = 19.dp,
                        onClick = { showMediaSheet = true }
                    )
                    if (detectedMedia.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 2.dp, end = 2.dp)
                                .clip(CircleShape)
                                .background(AccentPrimary)
                                .padding(horizontal = 4.dp, vertical = 0.5.dp)
                        ) {
                            Text(
                                text = "${detectedMedia.size}",
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Tabs Counter Pill (scoped to current site when browsing, total when on Shortcuts Grid)
                val scopedTabCount = if (!showDashboard && activeTab != null) {
                    tabs.count { it.siteDomain == activeTab.siteDomain }
                } else {
                    tabs.size
                }
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .size(24.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(SurfaceElevated)
                        .border(1.dp, SurfaceBorder, RoundedCornerShape(7.dp))
                        .combinedClickable(
                            onClick = { showTabsSheet = true },
                            onLongClick = {
                                val label = if (!showDashboard && activeTab != null) {
                                    "${activeTab.siteDomain} tabs"
                                } else {
                                    "All open tabs"
                                }
                                Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$scopedTabCount",
                        color = TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Shortcuts Grid button on right side
                ToolbarIcon(
                    icon = Icons.Default.GridView,
                    tooltip = "Shortcuts",
                    tint = if (showDashboard) TextPrimary else TextSecondary,
                    size = 32.dp,
                    iconSize = 18.dp,
                    onClick = { viewModel.showHomeDashboard() }
                )

                // Settings with subtle update dot
                Box {
                    ToolbarIcon(
                        icon = Icons.Default.Tune,
                        tooltip = "Settings",
                        tint = TextSecondary,
                        size = 32.dp,
                        iconSize = 18.dp,
                        onClick = { showSettingsSheet = true }
                    )
                    if (updateInfo?.isUpdateAvailable == true) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 5.dp, end = 5.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(AccentPrimary)
                        )
                    }
                }
            }
        }

        // Loading indicator or crisp hairline chrome divider
        if (!showDashboard && activeTab != null && activeTab.isLoading) {
            LinearProgressIndicator(
                progress = { (activeTab.progress / 100f).coerceIn(0.05f, 1f) },
                modifier = Modifier.fillMaxWidth().height(1.5.dp),
                color = AccentPrimary,
                trackColor = SurfaceSlate
            )
        } else {
            HorizontalDivider(thickness = 0.5.dp, color = SurfaceBorder)
        }

        // Subtle Blocked Popup Bar
        if (lastBlockedPopup != null && !showDashboard) {
            val popup = lastBlockedPopup!!
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceSlate)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Popup blocked · ${popup.popupDomain}",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { viewModel.openBlockedPopupOnce() },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text("Open", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                if (popup.sourceDomain.isNotBlank()) {
                    TextButton(
                        onClick = { viewModel.allowPopupsForBlockedSource() },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text("Always Allow", color = AccentPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                ToolbarIcon(
                    icon = Icons.Default.Close,
                    tooltip = "Dismiss",
                    tint = TextTertiary,
                    size = 24.dp,
                    iconSize = 15.dp,
                    onClick = { viewModel.dismissBlockedPopup() }
                )
            }
            HorizontalDivider(thickness = 0.5.dp, color = SurfaceBorder)
        }

        // Subtle 1-Tap Video Compatibility Bar when a site asks to download/open an external video player app
        if (videoCompatPrompt != null && !showDashboard) {
            val prompt = videoCompatPrompt!!
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceSlate)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "External player prompt · ${prompt.domain}",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (detectedMedia.isNotEmpty()) {
                    TextButton(
                        onClick = { viewModel.playDetectedStreamInBuiltInPlayer() },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text("Play Here", color = AccentGreen, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                TextButton(
                    onClick = { viewModel.enableChromeForGatePrompt() },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text("Chrome Mode", color = AccentPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                ToolbarIcon(
                    icon = Icons.Default.Close,
                    tooltip = "Dismiss",
                    tint = TextTertiary,
                    size = 24.dp,
                    iconSize = 15.dp,
                    onClick = { viewModel.dismissVideoCompatPrompt() }
                )
            }
            HorizontalDivider(thickness = 0.5.dp, color = SurfaceBorder)
        }
        } // end if (!isImmersiveVideo)

        // Main Content Area
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (showDashboard) {
                DashboardScreen(
                    sitesWithLinks = sitesWithLinks,
                    openTabs = tabs,
                    vpnState = vpnState,
                    adBlockedCount = adBlockedCount,
                    updateInfo = updateInfo,
                    otaProgress = otaProgress,
                    otaStatusMessage = otaStatusMessage,
                    onShortcutClick = { site -> viewModel.openShortcutWithSlider(site) },
                    onAddSite = { url, name -> viewModel.addSiteManually(url, name) },
                    onUpdateShortcut = { site, newName, newUrl -> viewModel.updateShortcut(site, newName, newUrl) },
                    onReorderShortcuts = { ordered -> viewModel.reorderShortcuts(ordered) },
                    onDeleteSite = { viewModel.deleteSite(it) },
                    onConnectVpnClick = {
                        if (vpnState.status == VpnStatus.CONNECTED) {
                            showSettingsSheet = true
                        } else {
                            onRequestVpnConnect()
                        }
                    },
                    onDisconnectVpnClick = { viewModel.vpnManager.disconnect() },
                    onInstallUpdateClick = { viewModel.downloadAndInstallUpdate() }
                )
            } else if (isKillSwitchBlocking) {
                VpnKillSwitchGate(
                    vpnState = vpnState,
                    blockedUrl = pendingBlockedUrl ?: activeTab?.url,
                    onConnectClick = onRequestVpnConnect,
                    onCancelClick = { viewModel.vpnManager.disconnect() },
                    onBackHome = { viewModel.showHomeDashboard() }
                )
            } else if (activeTab?.loadError != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BgObsidian)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Page Unavailable",
                        color = TextPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.3).sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = activeTab.loadError,
                        color = TextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(22.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { viewModel.reload() },
                            shape = RoundedCornerShape(22.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TextPrimary,
                                contentColor = BgObsidian
                            )
                        ) {
                            Text("Try Again", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                        TextButton(onClick = {
                            viewModel.vpnManager.disconnect()
                            onRequestVpnConnect()
                        }) {
                            Text("Reconnect VPN", color = TextSecondary, fontSize = 13.sp)
                        }
                    }
                }
            } else if (activeSession != null) {
                val surfaceResetToken by viewModel.geckoSurfaceResetToken.collectAsState()
                AndroidView(
                    factory = { ctx ->
                        GeckoView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            coverUntilFirstPaint(0xFF09090B.toInt())
                            setDynamicToolbarMaxHeight(0)
                            activeSession.setActive(true)
                            setSession(activeSession)
                            tag = Pair(surfaceResetToken, isImmersiveVideo)
                        }
                    },
                    update = { view ->
                        val prev = view.tag as? Pair<*, *>
                        val lastToken = prev?.first as? Int
                        val lastFs = prev?.second as? Boolean
                        if (view.session !== activeSession || lastToken != surfaceResetToken) {
                            view.releaseSession()
                            activeSession.setActive(true)
                            view.setSession(activeSession)
                        }
                        if (lastFs != isImmersiveVideo) {
                            view.setDynamicToolbarMaxHeight(0)
                            view.post { view.requestLayout() }
                        }
                        view.tag = Pair(surfaceResetToken, isImmersiveVideo)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Tap anywhere outside the expanded URL bar to collapse back to the control bar
            if (isUrlEditing) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.25f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            collapseUrlEditor()
                        }
                )
            }
        }
    }
    }

    // Draggable Floating Popup Video Player (floats over tabs, pages, and Shortcuts)
    if (popupVideo != null && !safeBrowsingState.isLocked) {
        FloatingPopupVideoPlayer(
            video = popupVideo!!,
            geckoEngine = viewModel.geckoEngine,
            forcePausedAndMuted = safeBrowsingState.isLocked,
            pauseForBackground = isAppInBackground && !allowBackgroundVideo,
            externalPauseToken = popupExternalPauseToken,
            onPopupStartedPlaying = { viewModel.onPopupStartedPlaying() },
            onClose = { lastPosMs -> viewModel.closePopupVideo(lastPosMs) },
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        )
    }

    // Floating quick Undo / Edit banner right after tapping a playlist in Add-to-Playlist
    if (recentPlaylistAdd != null && !showVideoStudio && !safeBrowsingState.isLocked) {
        val recent = recentPlaylistAdd!!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceSlate)
                    .border(1.dp, AccentGreen.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Added to \"${recent.playlistName}\"",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val metaSummary = buildList {
                        if (recent.muteInExport) add("Muted")
                        if (recent.trimStartMs > 0L) add("+${com.brow.browser.data.DownloadTask.formatTrimSeconds(recent.trimStartMs)}")
                        if (recent.trimEndMs > 0L) add("-${com.brow.browser.data.DownloadTask.formatTrimSeconds(recent.trimEndMs)}")
                        val rot = com.brow.browser.data.DownloadTask.normalizeRotationDegrees(recent.rotationDegrees)
                        if (rot != 0) add("↻ ${rot}°")
                    }.joinToString(" · ")
                    Text(
                        text = if (metaSummary.isNotEmpty()) metaSummary else recent.title,
                        color = if (metaSummary.isNotEmpty()) AccentGreen else TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceElevated)
                        .border(1.dp, SurfaceBorder, RoundedCornerShape(10.dp))
                        .clickable { viewModel.editRecentPlaylistAdd() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Edit",
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(AccentRed.copy(alpha = 0.16f))
                        .border(1.dp, AccentRed.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                        .clickable { viewModel.undoRecentPlaylistAdd() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Undo",
                        color = AccentRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable { viewModel.dismissRecentPlaylistAdd() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss",
                        tint = TextTertiary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }

    // Full-screen Video Studio (built-in player, playlists overview, crop preview & export producer)
    if (showVideoStudio && !safeBrowsingState.isLocked) {
        VideoStudioScreen(
            downloads = downloads,
            playlists = playlists,
            exportState = playlistExportState,
            onCreatePlaylist = { name -> viewModel.createPlaylist(name) },
            onMoveTasksToPlaylist = { ids, target -> viewModel.moveTasksToPlaylist(ids, target) },
            onStartPlaylistExport = { name, tasks, aspectRatio, quality, bitrateTier ->
                viewModel.startPlaylistExport(name, tasks, aspectRatio, quality, bitrateTier)
            },
            onCancelPlaylistExport = { viewModel.cancelPlaylistExport() },
            onDismissPlaylistExport = { viewModel.dismissPlaylistExport() },
            onUpdateTaskExportMetadata = { id, mute, startMs, endMs, rotationDeg ->
                viewModel.updateTaskExportMetadata(id, mute, startMs, endMs, rotationDeg)
            },
            onBatchUpdateExportMetadata = { ids, mute, startMs, endMs, rotationDeg ->
                viewModel.batchUpdateTaskExportMetadata(ids, mute, startMs, endMs, rotationDeg)
            },
            onArchiveVideo = { task, del -> viewModel.archiveVideo(task, del) },
            onArchivePlaylist = { pl, del -> viewModel.archivePlaylist(pl, del) },
            onClose = { showVideoStudio = false }
        )
    }

    if (showTabsSheet && !safeBrowsingState.isLocked) {
        TabsSheet(
            tabs = tabs,
            activeTabId = activeTabId,
            initialSiteDomain = if (!showDashboard) activeTab?.siteDomain else null,
            onSelectTab = { viewModel.selectTab(it) },
            onCloseTab = { viewModel.closeTab(it) },
            onCloseSiteGroup = { viewModel.closeAllTabsForSite(it) },
            onNewTab = { viewModel.showHomeDashboard() },
            onDismiss = { showTabsSheet = false }
        )
    }

    if (showMediaSheet && !safeBrowsingState.isLocked) {
        MediaDownloaderSheet(
            detectedMedia = detectedMedia,
            hlsVariantsMap = hlsVariantsMap,
            downloads = downloads,
            playlists = playlists,
            exportState = playlistExportState,
            onInspectHls = { viewModel.inspectHls(it) },
            onDownloadDirect = { viewModel.downloadDirect(it) },
            onDownloadHls = { media, url, label -> viewModel.downloadHls(media, url, label) },
            onAddToPlaylist = { media ->
                showMediaSheet = false
                viewModel.openAddToPlaylistForMedia(media)
            },
            onCreatePlaylist = { name -> viewModel.createPlaylist(name) },
            onDeletePlaylist = { name -> viewModel.deletePlaylist(name) },
            onMoveTasksToPlaylist = { ids, target -> viewModel.moveTasksToPlaylist(ids, target) },
            onStartPlaylistExport = { name, tasks, aspectRatio, quality, bitrateTier ->
                viewModel.startPlaylistExport(name, tasks, aspectRatio, quality, bitrateTier)
            },
            onCancelPlaylistExport = { viewModel.cancelPlaylistExport() },
            onDismissPlaylistExport = { viewModel.dismissPlaylistExport() },
            onUpdateTaskExportMetadata = { id, mute, startMs, endMs, rotationDeg ->
                viewModel.updateTaskExportMetadata(id, mute, startMs, endMs, rotationDeg)
            },
            onBatchUpdateExportMetadata = { ids, mute, startMs, endMs, rotationDeg ->
                viewModel.batchUpdateTaskExportMetadata(ids, mute, startMs, endMs, rotationDeg)
            },
            onArchiveVideo = { task, del -> viewModel.archiveVideo(task, del) },
            onArchivePlaylist = { pl, del -> viewModel.archivePlaylist(pl, del) },
            onRetryTask = { viewModel.retryDownload(it) },
            onCancelTask = { viewModel.cancelDownload(it) },
            onRemoveTask = { viewModel.removeDownload(it) },
            onClearFailed = { viewModel.clearFailedDownloads() },
            onClearCompleted = { viewModel.clearCompletedDownloads() },
            onOpenVideo = { viewModel.openDownloadedVideo(it) },
            onDismiss = { showMediaSheet = false }
        )
    }

    if (showSettingsSheet) {
        LaunchedEffect(Unit) {
            viewModel.refreshWifiSyncMetrics()
        }
        SettingsSheet(
            wifiSyncState = wifiSyncState,
            vpnState = vpnState,
            safeBrowsingState = safeBrowsingState,
            adBlockEnabled = adBlockEnabled,
            adBlockedCount = adBlockedCount,
            ublockState = ublockState,
            adguardState = adguardState,
            blockPopups = blockPopups,
            allowBackgroundVideo = allowBackgroundVideo,
            disableInfiniteScroll = disableInfiniteScroll,
            desktopMode = desktopMode,
            chromeCompatMode = chromeCompatMode,
            learnedAdDomains = learnedAdDomains,
            allowedPopupOrigins = allowedPopupOrigins,
            blockedPopups = blockedPopups,
            desktopSiteDomains = desktopSiteDomains,
            chromeSiteDomains = chromeSiteDomains,
            startupEnforcedSettings = startupEnforcedSettings,
            archivedVideos = archivedVideos,
            archivedPlaylists = archivedPlaylists,
            updateInfo = updateInfo,
            otaProgress = otaProgress,
            otaStatusMessage = otaStatusMessage,
            onToggleWifiSync = { viewModel.toggleWifiSync(it) },
            onStartWifiPairing = { viewModel.startWifiPairing() },
            onCancelWifiPairing = { viewModel.cancelWifiPairing() },
            onPairWifiPeer = { host, port, code -> viewModel.pairWifiPeer(host, port, code) },
            onSyncWifiNow = { deviceId -> viewModel.syncWifiNow(deviceId) },
            onUnpairWifiDevice = { deviceId -> viewModel.unpairWifiDevice(deviceId) },
            onConnectVpn = onRequestVpnConnect,
            onDisconnectVpn = { viewModel.vpnManager.disconnect() },
            onToggleKillSwitch = { viewModel.toggleKillSwitch(it) },
            onToggleSafeBrowsing = { viewModel.safeBrowsingManager.setEnabled(it) },
            onToggleStartupEnforcedSetting = { key, enabled -> viewModel.toggleStartupEnforcedSetting(key, enabled) },
            onSelectBluetoothDevice = { viewModel.safeBrowsingManager.selectTargetDevice(it) },
            onRequestBluetoothPermission = onRequestBluetoothPermission,
            onToggleAdBlock = { viewModel.toggleAdBlock(it) },
            onToggleUblock = { viewModel.toggleUblock(it) },
            onToggleAdguard = { viewModel.toggleAdguard(it) },
            onToggleBlockPopups = { viewModel.toggleBlockPopups(it) },
            onToggleAllowBackgroundVideo = { viewModel.toggleAllowBackgroundVideo(it) },
            onToggleDisableInfiniteScroll = { viewModel.toggleDisableInfiniteScroll(it) },
            onToggleDesktopMode = { viewModel.toggleDesktopMode(it) },
            onToggleChromeCompatMode = { viewModel.toggleChromeCompatMode(it) },
            onRemoveLearnedAdDomain = { viewModel.removeLearnedAdDomain(it) },
            onClearLearnedAdDomains = { viewModel.clearLearnedAdDomains() },
            onRemoveAllowedPopupOrigin = { viewModel.removeAllowedPopupOrigin(it) },
            onClearAllowedPopupOrigins = { viewModel.clearAllowedPopupOrigins() },
            onAllowBlockedPopup = { viewModel.allowBlockedPopupEvent(it) },
            onRemoveBlockedPopup = { viewModel.removeBlockedPopupEvent(it) },
            onClearBlockedPopups = { viewModel.clearBlockedPopups() },
            onRemoveDesktopSiteDomain = { viewModel.removeDesktopSiteDomain(it) },
            onClearDesktopSiteDomains = { viewModel.clearDesktopSiteDomains() },
            onRemoveChromeSiteDomain = { viewModel.removeChromeSiteDomain(it) },
            onClearChromeSiteDomains = { viewModel.clearChromeSiteDomains() },
            onOpenArchivedUrl = { url -> viewModel.openUrlInActiveOrNewTab(url) },
            onCopyArchivedUrl = { url -> viewModel.copyUrlToClipboard(url) },
            onDeleteArchivedVideo = { viewModel.deleteArchivedVideo(it) },
            onDeleteArchivedPlaylist = { viewModel.deleteArchivedPlaylist(it) },
            onClearArchive = { viewModel.clearArchive() },
            onCheckUpdates = { viewModel.checkForUpdates(silent = false) },
            onInstallUpdate = { viewModel.downloadAndInstallUpdate() },
            onDebugSite = {
                showSettingsSheet = false
                viewModel.triggerDebugSite()
            },
            onDismiss = { showSettingsSheet = false }
        )
    }

    val activeShortcutSlider = sitesWithLinks.find { it.site.id == shortcutSliderSiteId }
    if (activeShortcutSlider != null && !safeBrowsingState.isLocked) {
        val sameSiteAsActiveTab = !showDashboard && activeTab != null &&
            activeTab.siteDomain == activeShortcutSlider.site.domain
        val siteOpenTabs = tabs.filter { tab ->
            tab.siteDomain == activeShortcutSlider.site.domain && tab.id != speculativeDefaultTabId
        }
        ShortcutSliderSheet(
            siteWithLinks = activeShortcutSlider,
            openTabs = siteOpenTabs,
            canSetCurrentAsDefault = sameSiteAsActiveTab && !isCurrentPageDefaultLink,
            isCurrentPageDefault = sameSiteAsActiveTab && isCurrentPageDefaultLink,
            onSetCurrentAsDefault = { site -> viewModel.setCurrentPageAsShortcutDefault(site) },
            onSelectOpenTab = { tabId -> viewModel.selectTabFromShortcutSlider(tabId) },
            onCloseOpenTab = { tabId -> viewModel.closeTab(tabId) },
            onOpenLink = { url -> viewModel.openLinkFromShortcutSlider(url) },
            onUpdateShortcut = { site, newName, newUrl -> viewModel.updateShortcut(site, newName, newUrl) },
            onDeleteSite = { viewModel.deleteSite(it) },
            onUpdateLink = { link, newTitle, newListId -> viewModel.updateSavedLink(link, newTitle, newListId) },
            onClearLinkThumbnail = { link -> viewModel.clearSavedLinkThumbnail(link) },
            onDeleteLink = { viewModel.deleteLink(it) },
            onCreateList = { siteId, name -> viewModel.createShortcutList(siteId, name) },
            onRenameList = { list, newName -> viewModel.renameShortcutList(list, newName) },
            onReorderLists = { ordered -> viewModel.reorderShortcutLists(ordered) },
            onDeleteList = { list -> viewModel.deleteShortcutList(list) },
            onDismiss = { viewModel.dismissShortcutSlider() }
        )
    }

    // Focused Resolution Picker triggered by the Hovering Download button on a paused HLS video
    if (directDownloadPicker != null && !safeBrowsingState.isLocked) {
        val picker = directDownloadPicker!!
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { viewModel.dismissDirectDownloadPicker() },
            containerColor = SurfaceSlate,
            title = {
                Text(
                    text = "Choose Quality",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = picker.title,
                        color = TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    picker.variants.forEach { variant ->
                        Button(
                            onClick = {
                                viewModel.downloadHls(
                                    picker.media,
                                    variant.url,
                                    variant.shortQuality ?: variant.resolution ?: variant.label,
                                    audioUrl = variant.audioUrl
                                )
                                viewModel.dismissDirectDownloadPicker()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = variant.label,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = "Download",
                                    color = AccentOrange,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { viewModel.dismissDirectDownloadPicker() }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    // Add to Playlist Picker (phone-first ModalBottomSheet with large Sound/Trim touch controls + playlist thumbnail grid)
    if (playlistDownloadPicker != null && !safeBrowsingState.isLocked) {
        val picker = playlistDownloadPicker!!
        var newPlaylistName by remember(picker.media.id) { mutableStateOf("") }
        var selectedVariantIdx by remember(picker.media.id, picker.variants.size, picker.initialVariantIdx) {
            mutableStateOf(picker.initialVariantIdx.coerceIn(0, (picker.variants.size - 1).coerceAtLeast(0)))
        }
        var muteInExport by remember(picker.media.id, picker.initialMuteInExport) { mutableStateOf(picker.initialMuteInExport) }
        var trimStartMs by remember(picker.media.id, picker.initialTrimStartMs) { mutableStateOf(picker.initialTrimStartMs) }
        var trimEndMs by remember(picker.media.id, picker.initialTrimEndMs) { mutableStateOf(picker.initialTrimEndMs) }
        var rotationDegrees by remember(picker.media.id, picker.initialRotationDegrees) {
            mutableStateOf(com.brow.browser.data.DownloadTask.normalizeRotationDegrees(picker.initialRotationDegrees))
        }
        var trimExpanded by remember(picker.media.id) { mutableStateOf(false) }
        val chosenVariant = picker.variants.getOrNull(selectedVariantIdx)
        val playlistSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        var previewActivated by remember(picker.media.id) { mutableStateOf(false) }

        // Keep pinned sticky defaults in sync whenever the user edits metadata on the active sheet
        LaunchedEffect(muteInExport, trimStartMs, trimEndMs, rotationDegrees, stickyDownloadMetadata.pinned) {
            if (stickyDownloadMetadata.pinned) {
                viewModel.syncStickyDownloadMetadataIfPinned(
                    muteInExport = muteInExport,
                    trimStartMs = trimStartMs,
                    trimEndMs = trimEndMs,
                    rotationDegrees = rotationDegrees
                )
            }
        }

        // Drive live looping trimmed/rotated playback on the background <video> as soon as the user trims, mutes, or rotates
        LaunchedEffect(picker.media.id, trimExpanded, trimStartMs, trimEndMs, muteInExport, rotationDegrees) {
            if (trimExpanded || trimStartMs > 0L || trimEndMs > 0L || muteInExport || rotationDegrees != 0) {
                previewActivated = true
            }
            if (previewActivated) {
                viewModel.updateTrimPreview(
                    active = true,
                    trimStartMs = trimStartMs,
                    trimEndMs = trimEndMs,
                    muteInExport = muteInExport,
                    rotationDegrees = rotationDegrees,
                    pageUrl = picker.pageUrl
                )
            }
        }
        DisposableEffect(picker.media.id) {
            onDispose {
                viewModel.updateTrimPreview(active = false)
            }
        }

        ModalBottomSheet(
            onDismissRequest = { viewModel.dismissPlaylistDownloadPicker() },
            sheetState = playlistSheetState,
            containerColor = SurfaceSlate,
            scrimColor = if (trimExpanded || rotationDegrees != 0) Color.Black.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.65f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header row: title + pin sticky metadata toggle + quality badge + close button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (trimExpanded) "Live Trim Preview" else "Add to Playlist",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Text(
                            text = if (trimExpanded) {
                                "Background video loops your trimmed range"
                            } else if (stickyDownloadMetadata.pinned) {
                                "Pinned settings carry to next video"
                            } else {
                                picker.title
                            },
                            color = if (trimExpanded) AccentGreen else if (stickyDownloadMetadata.pinned) AccentPrimary else TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    // Pin toggle: keeps current rotation / mute / trim pre-applied for subsequent videos in a streak
                    val isPinned = stickyDownloadMetadata.pinned
                    Row(
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clip(CircleShape)
                            .background(if (isPinned) AccentPrimary.copy(alpha = 0.2f) else SurfaceElevated)
                            .border(
                                1.dp,
                                if (isPinned) AccentPrimary else SurfaceBorder,
                                CircleShape
                            )
                            .clickable {
                                viewModel.setStickyDownloadMetadata(
                                    pinned = !isPinned,
                                    muteInExport = muteInExport,
                                    trimStartMs = trimStartMs,
                                    trimEndMs = trimEndMs,
                                    rotationDegrees = rotationDegrees
                                )
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = if (isPinned) "Unpin download settings" else "Pin settings for next downloads",
                            tint = if (isPinned) AccentPrimary else TextSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (isPinned) "Pinned" else "Pin",
                            color = if (isPinned) AccentPrimary else TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (isPinned) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                    if (picker.variants.size <= 1) {
                        val q = picker.variants.firstOrNull()?.shortQuality ?: picker.media.resolvedQualityLabel
                        if (!q.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .clip(CircleShape)
                                    .background(AccentPrimary.copy(alpha = 0.16f))
                                    .border(1.dp, AccentPrimary.copy(alpha = 0.5f), CircleShape)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = q,
                                    color = AccentPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(SurfaceElevated)
                            .clickable { viewModel.dismissPlaylistDownloadPicker() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // Quality selector chips (when HLS has multiple resolutions and not in compact trim preview)
                if (picker.variants.size > 1 && !trimExpanded) {
                    androidx.compose.foundation.lazy.LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(picker.variants.size) { idx ->
                            val v = picker.variants[idx]
                            val isSel = idx == selectedVariantIdx
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isSel) TextPrimary else SurfaceElevated)
                                    .border(1.dp, if (isSel) TextPrimary else SurfaceBorder, CircleShape)
                                    .clickable { selectedVariantIdx = idx }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = v.shortQuality ?: v.label,
                                    color = if (isSel) BgObsidian else TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // Large Sound Toggle + Scissors Trim + Clockwise Rotate + Touch-Swipe Editor
                ExportSoundAndTrimControls(
                    muteInExport = muteInExport,
                    onMuteChange = { muteInExport = it },
                    trimStartMs = trimStartMs,
                    trimEndMs = trimEndMs,
                    onTrimChange = { s, e ->
                        trimStartMs = s
                        trimEndMs = e
                    },
                    rotationDegrees = rotationDegrees,
                    onRotateClockwise = {
                        rotationDegrees = com.brow.browser.data.DownloadTask.nextClockwiseRotation(rotationDegrees)
                    },
                    durationMs = picker.durationMs,
                    trimExpanded = trimExpanded,
                    onToggleTrimExpanded = { trimExpanded = !trimExpanded }
                )

                if (trimExpanded) {
                    // Compact mode while trimming so the top ~65% of the screen clearly shows the live looping video
                    Button(
                        onClick = { trimExpanded = false },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentGreen,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Done Trimming — Choose Playlist", fontWeight = FontWeight.Bold)
                    }
                } else {
                    // Search or create playlist input
                    androidx.compose.material3.OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        label = {
                            Text(
                                if (playlists.isEmpty()) "New playlist name"
                                else "Search or create playlist..."
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    val query = newPlaylistName.trim()
                    val exactMatch = playlists.any { it.equals(query, ignoreCase = true) }
                    if (query.isNotEmpty() && !exactMatch) {
                        Button(
                            onClick = {
                                viewModel.confirmDownloadToPlaylist(
                                    playlistName = query,
                                    chosenVariant = chosenVariant,
                                    muteInExport = muteInExport,
                                    trimStartMs = trimStartMs,
                                    trimEndMs = trimEndMs,
                                    rotationDegrees = rotationDegrees
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TextPrimary,
                                contentColor = BgObsidian
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Create & Download to \"$query\"", fontWeight = FontWeight.Bold)
                        }
                    }

                    // 2-column thumbnail grid of playlists (matching Playlists tab & Video Studio)
                    val filteredPlaylists = remember(playlists, query) {
                        if (query.isEmpty()) playlists
                        else playlists.filter { it.contains(query, ignoreCase = true) }
                    }
                    if (filteredPlaylists.isNotEmpty()) {
                        Text(
                            text = if (query.isEmpty()) {
                                "Choose playlist (${filteredPlaylists.size})"
                            } else {
                                "Matching playlists (${filteredPlaylists.size})"
                            },
                            color = TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 148.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp)
                        ) {
                            gridItems(filteredPlaylists, key = { "add_pl_$it" }) { plName ->
                                val plTasks = downloads.filter { it.playlistName.equals(plName, ignoreCase = true) }
                                val completedCount = plTasks.count { it.status == com.brow.browser.data.DownloadStatus.COMPLETED }
                                val activeCount = plTasks.count {
                                    it.status == com.brow.browser.data.DownloadStatus.QUEUED ||
                                        it.status == com.brow.browser.data.DownloadStatus.DOWNLOADING ||
                                        it.status == com.brow.browser.data.DownloadStatus.MUXING
                                }
                                val totalDurationMs = plTasks
                                    .filter { it.status == com.brow.browser.data.DownloadStatus.COMPLETED && it.durationMs > 0L }
                                    .sumOf { it.durationMs }
                                val coverTask = plTasks.firstOrNull {
                                    it.status == com.brow.browser.data.DownloadStatus.COMPLETED &&
                                        (!it.savedUri.isNullOrBlank() || !it.thumbnailUrl.isNullOrBlank())
                                } ?: plTasks.firstOrNull()

                                PlaylistGridCard(
                                    playlistName = plName,
                                    firstVideo = coverTask,
                                    videoCount = completedCount,
                                    activeCount = activeCount,
                                    totalDurationMs = totalDurationMs,
                                    onClick = {
                                        viewModel.confirmDownloadToPlaylist(
                                            playlistName = plName,
                                            chosenVariant = chosenVariant,
                                            muteInExport = muteInExport,
                                            trimStartMs = trimStartMs,
                                            trimEndMs = trimEndMs,
                                            rotationDegrees = rotationDegrees
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Save to List Picker (always shown when adding a link to favourites/shortcuts)
    if (saveToListPrompt != null && !safeBrowsingState.isLocked) {
        val prompt = saveToListPrompt!!
        var newListName by remember(prompt.url) { mutableStateOf("") }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { viewModel.dismissSaveToListPrompt() },
            containerColor = SurfaceSlate,
            title = {
                Text(
                    text = "Save to ${prompt.site.displayName}",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Choose a list or create a new one:",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    androidx.compose.foundation.lazy.LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                    ) {
                        items(prompt.lists.size) { idx ->
                            val listItem = prompt.lists[idx]
                            Button(
                                onClick = { viewModel.confirmSaveToList(listItem.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = listItem.name,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                    androidx.compose.material3.OutlinedTextField(
                        value = newListName,
                        onValueChange = { newListName = it },
                        label = { Text("Or create new list...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (newListName.isNotBlank()) {
                        Button(
                            onClick = { viewModel.createListAndSavePrompt(newListName) },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Create & Save to \"$newListName\"", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { viewModel.dismissSaveToListPrompt() }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    // Native HTML <select> dropdowns, JS alert/confirm/prompt, and date/time pickers
    if (activeWebPrompt != null && !safeBrowsingState.isLocked) {
        WebPromptHost(request = activeWebPrompt!!)
    }

    // Corrupt or Stopped Download Alert Dialog (informs user and asks to redownload)
    if (pendingDownloadIssue != null && !safeBrowsingState.isLocked) {
        val issue = pendingDownloadIssue!!
        val isCorrupt = issue.kind == com.brow.browser.data.DownloadIssueKind.CORRUPTED
        val accent = if (isCorrupt) AccentRed else AccentGold
        val heading = when {
            isCorrupt && issue.tasks.size == 1 -> "Corrupt Download Detected"
            isCorrupt -> "Corrupt Downloads Detected"
            issue.tasks.size == 1 -> "Download Stopped"
            else -> "Downloads Stopped"
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { viewModel.dismissDownloadIssue() },
            containerColor = SurfaceSlate,
            title = {
                Text(
                    text = heading,
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isCorrupt) {
                            "${issue.message}. The damaged file was not saved. Would you like to redownload it?"
                        } else {
                            "${issue.message} Would you like to redownload?"
                        },
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                    issue.tasks.take(5).forEach { task ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceElevated)
                                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!task.qualityLabel.isNullOrBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(AccentPrimary.copy(alpha = 0.16f))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = task.qualityLabel,
                                            color = AccentPrimary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text(
                                    text = task.title,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val detail = task.errorReason ?: task.statusText
                            if (detail.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = detail,
                                    color = accent,
                                    fontSize = 11.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (issue.tasks.size > 5) {
                        Text(
                            text = "+${issue.tasks.size - 5} more in Downloads Library",
                            color = TextTertiary,
                            fontSize = 11.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.redownloadIssueTasks(issue.tasks) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TextPrimary,
                        contentColor = BgObsidian
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = if (issue.tasks.size > 1) "Redownload All" else "Redownload",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissDownloadIssue() }) {
                    Text(if (isCorrupt) "Dismiss" else "Later", color = TextSecondary)
                }
            }
        )
    }

    // Long-Press Link / Media / Blank Space Context Menu ("Right Click")
    if (contextMenuData != null) {
        val data = contextMenuData!!
        val primaryUrl = data.linkUrl ?: data.srcUrl ?: activeTab?.url ?: ""
        val isBlankPage = data.isBlankPageMenu || (data.linkUrl == null && data.srcUrl == null)
        val currentSiteDesktop = remember(activeTab?.url, desktopMode, desktopSiteDomains) {
            viewModel.isCurrentSiteDesktop()
        }
        val currentSiteChrome = remember(activeTab?.url, chromeCompatMode, chromeSiteDomains) {
            viewModel.isCurrentSiteChromeMode()
        }
        val streamCandidateUrl = remember(data.linkUrl, data.srcUrl) {
            listOfNotNull(data.linkUrl, data.srcUrl).firstOrNull { u ->
                (u.startsWith("http://") || u.startsWith("https://")) &&
                    viewModel.geckoEngine.isVideoFileOrStreamUrl(u)
            }
        }
        val contextSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { viewModel.dismissContextMenu() },
            sheetState = contextSheetState,
            containerColor = SurfaceSlate
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp)
            ) {
                if (!data.title.isNullOrBlank()) {
                    Text(
                        text = data.title,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }
                if (primaryUrl.isNotBlank()) {
                    Text(
                        text = primaryUrl,
                        color = AccentCyan,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = SurfaceElevated)
                Spacer(modifier = Modifier.height(6.dp))

                if (isBlankPage) {
                    ContextMenuActionRow(
                        icon = if (currentSiteDesktop) Icons.Default.PhoneAndroid else Icons.Default.DesktopWindows,
                        label = if (currentSiteDesktop) "Request Mobile Version" else "Request Desktop Version",
                        onClick = {
                            viewModel.dismissContextMenu()
                            viewModel.toggleDesktopForCurrentSite()
                        }
                    )
                    ContextMenuActionRow(
                        icon = Icons.Default.PlayCircle,
                        label = if (currentSiteChrome) "Disable Chrome Video Mode" else "Enable Chrome Video Mode",
                        onClick = {
                            viewModel.dismissContextMenu()
                            viewModel.toggleChromeForCurrentSite()
                        }
                    )
                    ContextMenuActionRow(
                        icon = Icons.Default.Refresh,
                        label = "Reload Page",
                        onClick = {
                            viewModel.dismissContextMenu()
                            viewModel.reload()
                        }
                    )
                    if (primaryUrl.isNotBlank()) {
                        ContextMenuActionRow(
                            icon = Icons.Default.ContentCopy,
                            label = "Copy Page Link",
                            onClick = {
                                viewModel.dismissContextMenu()
                                viewModel.copyUrlToClipboard(primaryUrl)
                            }
                        )
                        ContextMenuActionRow(
                            icon = Icons.Default.Share,
                            label = "Share Page",
                            onClick = {
                                viewModel.dismissContextMenu()
                                viewModel.shareUrl(primaryUrl)
                            }
                        )
                        ContextMenuActionRow(
                            icon = Icons.Outlined.StarBorder,
                            label = "Save to Shortcuts",
                            onClick = {
                                viewModel.dismissContextMenu()
                                viewModel.toggleSaveCurrentPage()
                            }
                        )
                    }
                } else {
                    if (streamCandidateUrl != null) {
                        ContextMenuActionRow(
                            icon = Icons.Default.PlayCircle,
                            label = "Play in Built-in Player",
                            onClick = {
                                viewModel.dismissContextMenu()
                                viewModel.playUrlInBuiltInPlayer(streamCandidateUrl, data.title)
                            }
                        )
                    }
                    ContextMenuActionRow(
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        label = "Open in New Tab",
                        onClick = {
                            viewModel.dismissContextMenu()
                            viewModel.openUrlInNewTab(primaryUrl)
                        }
                    )
                    ContextMenuActionRow(
                        icon = Icons.Default.Tab,
                        label = "Open in Background",
                        onClick = {
                            viewModel.dismissContextMenu()
                            viewModel.openUrlInBackgroundTab(primaryUrl)
                        }
                    )
                    ContextMenuActionRow(
                        icon = Icons.Default.ContentCopy,
                        label = "Copy Link",
                        onClick = {
                            viewModel.dismissContextMenu()
                            viewModel.copyUrlToClipboard(primaryUrl)
                        }
                    )
                    ContextMenuActionRow(
                        icon = Icons.Default.Share,
                        label = "Share",
                        onClick = {
                            viewModel.dismissContextMenu()
                            viewModel.shareUrl(primaryUrl)
                        }
                    )
                    ContextMenuActionRow(
                        icon = Icons.Outlined.StarBorder,
                        label = "Save to Shortcuts",
                        onClick = {
                            viewModel.dismissContextMenu()
                            viewModel.promptSaveUrlToList(primaryUrl, data.title ?: "")
                        }
                    )
                    ContextMenuActionRow(
                        icon = if (currentSiteDesktop) Icons.Default.PhoneAndroid else Icons.Default.DesktopWindows,
                        label = if (currentSiteDesktop) "Request Mobile Version" else "Request Desktop Version",
                        onClick = {
                            viewModel.dismissContextMenu()
                            viewModel.toggleDesktopForCurrentSite()
                        }
                    )
                    ContextMenuActionRow(
                        icon = Icons.Default.PlayCircle,
                        label = if (currentSiteChrome) "Disable Chrome Video Mode" else "Enable Chrome Video Mode",
                        onClick = {
                            viewModel.dismissContextMenu()
                            viewModel.toggleChromeForCurrentSite()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ContextMenuActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = TextSecondary,
            modifier = Modifier.size(19.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            color = TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ToolbarIcon(
    icon: ImageVector,
    tooltip: String,
    tint: Color,
    size: androidx.compose.ui.unit.Dp = 34.dp,
    iconSize: androidx.compose.ui.unit.Dp = 20.dp,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    if (onLongClick != null) {
                        onLongClick()
                    } else {
                        Toast.makeText(context, tooltip, Toast.LENGTH_SHORT).show()
                    }
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = tooltip,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun VpnKillSwitchGate(
    vpnState: com.brow.browser.data.VpnUiState,
    blockedUrl: String?,
    onConnectClick: () -> Unit,
    onCancelClick: () -> Unit,
    onBackHome: () -> Unit
) {
    val vpnStatus = vpnState.status
    val isBusy = vpnStatus == VpnStatus.CONNECTING || vpnStatus == VpnStatus.REGISTERING
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(SurfaceElevated)
                .border(1.dp, SurfaceBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (isBusy) {
                CircularProgressIndicator(
                    color = TextPrimary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(28.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = if (isBusy) "Connecting · ${vpnState.elapsedSeconds}s" else "Private Connection Required",
            color = TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Kill Switch pauses browsing until your connection is encrypted.",
            color = TextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
        if (!blockedUrl.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = formatDisplayUrl(blockedUrl),
                color = TextTertiary,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = vpnState.statusMessage,
            color = if (vpnStatus == VpnStatus.ERROR) AccentRed else TextSecondary,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
        if (isBusy) {
            Spacer(modifier = Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { (vpnState.connectProgress ?: 0.1f).coerceIn(0.05f, 1f) },
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .height(3.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = AccentPrimary,
                trackColor = SurfaceElevated
            )
        }
        Spacer(modifier = Modifier.height(26.dp))
        if (isBusy) {
            Button(
                onClick = onCancelClick,
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SurfaceElevated,
                    contentColor = TextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .height(46.dp)
                    .border(1.dp, SurfaceBorder, RoundedCornerShape(24.dp))
            ) {
                Text(text = "Cancel", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        } else {
            Button(
                onClick = onConnectClick,
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TextPrimary,
                    contentColor = BgObsidian
                ),
                modifier = Modifier.fillMaxWidth(0.68f).height(46.dp)
            ) {
                Text(text = "Connect", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        TextButton(onClick = onBackHome) {
            Text("Return to Shortcuts", color = TextSecondary, fontSize = 13.sp)
        }
    }
}

private fun formatDisplayUrl(rawUrl: String): String {
    if (rawUrl.isBlank()) return ""
    var cleaned = rawUrl.trim()
        .removePrefix("https://")
        .removePrefix("http://")
        .removePrefix("www.")
    if (cleaned.endsWith("/") && cleaned.count { it == '/' } == 1) {
        cleaned = cleaned.dropLast(1)
    }
    return cleaned
}

@Composable
private fun SafeBrowsingLockGate(
    deviceName: String,
    activeDownloadsCount: Int,
    onRecheck: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(SurfaceElevated)
                .border(1.dp, SurfaceBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Bluetooth,
                contentDescription = "Safe Browsing",
                tint = TextPrimary,
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "Locked",
            color = TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Connect $deviceName via Bluetooth to resume browsing.",
            color = TextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
        if (activeDownloadsCount > 0) {
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(AccentGreen.copy(alpha = 0.12f))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "$activeDownloadsCount download${if (activeDownloadsCount == 1) "" else "s"} active in background",
                    color = AccentGreen,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        Spacer(modifier = Modifier.height(28.dp))
        Button(
            onClick = onRecheck,
            shape = RoundedCornerShape(24.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = TextPrimary,
                contentColor = BgObsidian
            ),
            modifier = Modifier.fillMaxWidth(0.65f).height(46.dp)
        ) {
            Text("Check Again", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
        Spacer(modifier = Modifier.height(10.dp))
        TextButton(onClick = onOpenSettings) {
            Text("Settings", color = TextSecondary, fontSize = 13.sp)
        }
    }
}

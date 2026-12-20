package com.brow.browser.ui

import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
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
import com.brow.browser.ui.theme.AccentGreen
import com.brow.browser.ui.theme.AccentOrange
import com.brow.browser.ui.theme.AccentRed
import com.brow.browser.ui.theme.BgObsidian
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.SurfaceSlate
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary
import org.mozilla.geckoview.GeckoView

@Composable
fun BrowRootScreen(
    viewModel: BrowViewModel,
    onRequestVpnConnect: () -> Unit
) {
    val sitesWithLinks by viewModel.sitesWithLinks.collectAsState()
    val vpnState by viewModel.vpnState.collectAsState()
    val adBlockedCount by viewModel.adBlockedCount.collectAsState()
    val adBlockEnabled by viewModel.adBlockEnabled.collectAsState()
    val ublockState by viewModel.ublockState.collectAsState()
    val adguardState by viewModel.adguardState.collectAsState()
    val detectedMedia by viewModel.detectedMedia.collectAsState()
    val downloads by viewModel.downloads.collectAsState()
    val hlsVariantsMap by viewModel.hlsVariantsMap.collectAsState()
    val tabs by viewModel.tabs.collectAsState()
    val activeTabId by viewModel.activeTabId.collectAsState()
    val isCurrentPageSaved by viewModel.isCurrentPageSaved.collectAsState()
    val showDashboard by viewModel.showDashboard.collectAsState()
    val pendingBlockedUrl by viewModel.pendingBlockedUrl.collectAsState()
    val updateInfo by viewModel.updateInfo.collectAsState()
    val otaProgress by viewModel.otaProgress.collectAsState()
    val otaStatusMessage by viewModel.otaStatusMessage.collectAsState()

    val activeTab = tabs.find { it.id == activeTabId }
    val activeSession = activeTabId?.let { viewModel.getSession(it) }

    var urlBarText by remember { mutableStateOf("") }
    var isUrlEditing by remember { mutableStateOf(false) }
    var showTabsSheet by remember { mutableStateOf(false) }
    var showMediaSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(activeTab?.url, showDashboard) {
        if (!isUrlEditing) {
            urlBarText = if (showDashboard) "" else (activeTab?.url ?: "")
        }
    }

    val isKillSwitchBlocking = vpnState.killSwitchEnabled && vpnState.status != VpnStatus.CONNECTED

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Top Browser Bar (expands full-width when editing URL!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceSlate)
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isUrlEditing) {
                IconButton(
                    onClick = {
                        isUrlEditing = false
                        focusManager.clearFocus()
                        urlBarText = if (showDashboard) "" else (activeTab?.url ?: "")
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "Close URL editor",
                        tint = TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                // Home / Site Grid Dashboard button
                IconButton(onClick = { viewModel.showHomeDashboard() }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Default.Home,
                        contentDescription = "Dashboard",
                        tint = if (showDashboard) AccentOrange else TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // VPN Status Pill
                val vpnTint = when (vpnState.status) {
                    VpnStatus.CONNECTED -> AccentGreen
                    VpnStatus.CONNECTING, VpnStatus.REGISTERING -> AccentOrange
                    VpnStatus.ERROR -> AccentRed
                    VpnStatus.DISCONNECTED -> TextSecondary
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(vpnTint.copy(alpha = 0.16f))
                        .clickable {
                            if (vpnState.status == VpnStatus.CONNECTED) {
                                showSettingsSheet = true
                            } else {
                                onRequestVpnConnect()
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = "WARP VPN",
                        tint = vpnTint,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))
            }

            // URL / Search Bar (full-width when expanded)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceElevated)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    BasicTextField(
                        value = urlBarText,
                        onValueChange = { urlBarText = it },
                        singleLine = true,
                        textStyle = TextStyle(color = TextPrimary, fontSize = 14.sp),
                        cursorBrush = SolidColor(AccentOrange),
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
                            .onFocusChanged { state ->
                                if (state.isFocused) isUrlEditing = true
                            },
                        decorationBox = { inner ->
                            if (urlBarText.isEmpty()) {
                                Text("Search or enter URL...", color = TextSecondary, fontSize = 13.sp)
                            }
                            inner()
                        }
                    )
                }
                if (isUrlEditing && urlBarText.isNotEmpty()) {
                    IconButton(
                        onClick = { urlBarText = "" },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear URL",
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (!isUrlEditing) {
                // Save Star (gray outline when unsaved, orange filled when saved) & Reload
                if (!showDashboard && activeTab != null) {
                    IconButton(onClick = { viewModel.toggleSaveCurrentPage() }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = if (isCurrentPageSaved) Icons.Default.Star else Icons.Outlined.StarBorder,
                            contentDescription = if (isCurrentPageSaved) "Saved (tap to remove)" else "Save link to Site",
                            tint = if (isCurrentPageSaved) AccentOrange else TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = { viewModel.reload() }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reload",
                            tint = TextPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                // Video / HLS Downloader button with live badge
                Box {
                    IconButton(onClick = { showMediaSheet = true }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Video & HLS Downloader",
                            tint = if (detectedMedia.isNotEmpty()) AccentCyan else TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (detectedMedia.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .clip(CircleShape)
                                .background(AccentOrange)
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "${detectedMedia.size}",
                                color = TextPrimary,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Site-Separated Tabs Counter Button
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(SurfaceElevated)
                        .clickable { showTabsSheet = true },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${tabs.size}",
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Settings / VPN / OTA Menu
                IconButton(onClick = { showSettingsSheet = true }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Control Center",
                        tint = if (updateInfo?.isUpdateAvailable == true) AccentOrange else TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Expanded URL Action Strip: Copy, Share, Paste & Go
        if (isUrlEditing) {
            val targetUrl = urlBarText.ifBlank { activeTab?.url ?: "" }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceSlate)
                    .padding(horizontal = 10.dp)
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = {
                        viewModel.copyUrlToClipboard(targetUrl)
                    },
                    enabled = targetUrl.isNotBlank(),
                    modifier = Modifier.weight(1f).height(34.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Copy", fontSize = 12.sp)
                }
                FilledTonalButton(
                    onClick = {
                        isUrlEditing = false
                        focusManager.clearFocus()
                        viewModel.shareUrl(targetUrl)
                    },
                    enabled = targetUrl.isNotBlank(),
                    modifier = Modifier.weight(1f).height(34.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Share", fontSize = 12.sp)
                }
                FilledTonalButton(
                    onClick = {
                        val clip = viewModel.readClipboardText()
                        if (!clip.isNullOrBlank()) {
                            isUrlEditing = false
                            focusManager.clearFocus()
                            viewModel.openUrlInActiveOrNewTab(clip)
                        }
                    },
                    modifier = Modifier.weight(1f).height(34.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Paste & Go", fontSize = 12.sp)
                }
            }
        }

        // Loading progress bar
        if (!showDashboard && activeTab != null && activeTab.isLoading) {
            LinearProgressIndicator(
                progress = { (activeTab.progress / 100f).coerceIn(0.05f, 1f) },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = AccentOrange,
                trackColor = SurfaceSlate
            )
        }

        // Main Content Area
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (showDashboard) {
                DashboardScreen(
                    sitesWithLinks = sitesWithLinks,
                    vpnState = vpnState,
                    adBlockedCount = adBlockedCount,
                    updateInfo = updateInfo,
                    onOpenUrl = { url -> viewModel.openUrlInNewTab(url) },
                    onAddSite = { url, name -> viewModel.addSiteManually(url, name) },
                    onAddLink = { url, title -> viewModel.addLinkManually(url, title) },
                    onDeleteSite = { viewModel.deleteSite(it) },
                    onDeleteLink = { viewModel.deleteLink(it) },
                    onConnectVpnClick = {
                        if (vpnState.status == VpnStatus.CONNECTED) {
                            showSettingsSheet = true
                        } else {
                            onRequestVpnConnect()
                        }
                    },
                    onInstallUpdateClick = { viewModel.downloadAndInstallUpdate() }
                )
            } else if (isKillSwitchBlocking) {
                // Strict VPN Kill Switch Gate — pages NEVER load when WARP isn't connected
                VpnKillSwitchGate(
                    vpnStatus = vpnState.status,
                    statusMessage = vpnState.statusMessage,
                    blockedUrl = pendingBlockedUrl ?: activeTab?.url,
                    onConnectClick = onRequestVpnConnect,
                    onBackHome = { viewModel.showHomeDashboard() }
                )
            } else if (activeTab?.loadError != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BgObsidian)
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Couldn't load page",
                        color = TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = activeTab.loadError,
                        color = TextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Button(
                        onClick = { viewModel.reload() },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
                    ) {
                        Text("Retry", fontWeight = FontWeight.Bold)
                    }
                }
            } else if (activeSession != null) {
                AndroidView(
                    factory = { ctx ->
                        GeckoView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            coverUntilFirstPaint(0xFF0B0E14.toInt())
                            setDynamicToolbarMaxHeight(0)
                            activeSession.setActive(true)
                            setSession(activeSession)
                        }
                    },
                    update = { view ->
                        if (view.session !== activeSession) {
                            view.releaseSession()
                            activeSession.setActive(true)
                            view.setSession(activeSession)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    if (showTabsSheet) {
        TabsSheet(
            tabs = tabs,
            activeTabId = activeTabId,
            onSelectTab = { viewModel.selectTab(it) },
            onCloseTab = { viewModel.closeTab(it) },
            onCloseSiteGroup = { viewModel.closeAllTabsForSite(it) },
            onNewTab = { viewModel.showHomeDashboard() },
            onDismiss = { showTabsSheet = false }
        )
    }

    if (showMediaSheet) {
        MediaDownloaderSheet(
            detectedMedia = detectedMedia,
            hlsVariantsMap = hlsVariantsMap,
            downloads = downloads,
            onInspectHls = { viewModel.inspectHls(it) },
            onDownloadDirect = { viewModel.downloadDirect(it) },
            onDownloadHls = { media, url, label -> viewModel.downloadHls(media, url, label) },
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
        SettingsSheet(
            vpnState = vpnState,
            adBlockEnabled = adBlockEnabled,
            adBlockedCount = adBlockedCount,
            ublockState = ublockState,
            adguardState = adguardState,
            updateInfo = updateInfo,
            otaProgress = otaProgress,
            otaStatusMessage = otaStatusMessage,
            onConnectVpn = onRequestVpnConnect,
            onDisconnectVpn = { viewModel.vpnManager.disconnect() },
            onToggleKillSwitch = { viewModel.toggleKillSwitch(it) },
            onSaveCustomWgConfig = { viewModel.vpnManager.saveCustomWireGuardConfig(it) },
            onResetAutoWarp = { viewModel.vpnManager.resetToAutoWarp() },
            onToggleAdBlock = { viewModel.toggleAdBlock(it) },
            onToggleUblock = { viewModel.toggleUblock(it) },
            onToggleAdguard = { viewModel.toggleAdguard(it) },
            onCheckUpdates = { viewModel.checkForUpdates(silent = false) },
            onInstallUpdate = { viewModel.downloadAndInstallUpdate() },
            onDebugSite = {
                showSettingsSheet = false
                viewModel.triggerDebugSite()
            },
            onDismiss = { showSettingsSheet = false }
        )
    }
}

@Composable
private fun VpnKillSwitchGate(
    vpnStatus: VpnStatus,
    statusMessage: String,
    blockedUrl: String?,
    onConnectClick: () -> Unit,
    onBackHome: () -> Unit
) {
    val isBusy = vpnStatus == VpnStatus.CONNECTING || vpnStatus == VpnStatus.REGISTERING
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian)
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(AccentOrange.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            if (isBusy) {
                CircularProgressIndicator(color = AccentOrange, modifier = Modifier.size(36.dp))
            } else {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = AccentOrange,
                    modifier = Modifier.size(38.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = "WARP VPN Required",
            color = TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Strict Kill Switch is active. Pages will not load until Cloudflare WARP is connected.",
            color = TextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
        if (!blockedUrl.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Waiting: $blockedUrl",
                color = AccentCyan,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = statusMessage,
            color = if (vpnStatus == VpnStatus.ERROR) AccentRed else TextSecondary,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(22.dp))
        Button(
            onClick = onConnectClick,
            enabled = !isBusy,
            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
            modifier = Modifier.fillMaxWidth(0.75f).height(48.dp)
        ) {
            Text(
                text = if (isBusy) "Connecting..." else "Connect Cloudflare WARP",
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        TextButton(onClick = onBackHome) {
            Text("Back to Saved Sites", color = TextSecondary)
        }
    }
}

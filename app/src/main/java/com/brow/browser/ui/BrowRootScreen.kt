package com.brow.browser.ui

import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.VideoSettings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.viewinterop.AndroidView
import com.brow.browser.data.VpnStatus
import com.brow.browser.ui.browser.BrowserContextMenuSheet
import com.brow.browser.ui.browser.BrowserTopBar
import com.brow.browser.ui.browser.DirectDownloadQualityDialog
import com.brow.browser.ui.browser.DownloadIssueDialog
import com.brow.browser.ui.browser.PageErrorView
import com.brow.browser.ui.browser.PlaylistDownloadPickerSheet
import com.brow.browser.ui.browser.RecentPlaylistAddBanner
import com.brow.browser.ui.browser.SafeBrowsingLockGate
import com.brow.browser.ui.browser.SaveToListDialog
import com.brow.browser.ui.browser.VpnKillSwitchGate
import com.brow.browser.ui.components.BrowTopNoticeBanner
import com.brow.browser.ui.components.isActiveDownload
import com.brow.browser.ui.theme.AccentGold
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.BgObsidian
import com.brow.browser.ui.theme.ScrimLight
import org.mozilla.geckoview.GeckoView

@Composable
fun BrowRootScreen(
    viewModel: BrowViewModel,
    onRequestVpnConnect: () -> Unit,
    onRequestBluetoothPermission: () -> Unit
) {
    // Core shell state only — sheet/studio-specific flows are scoped to their leaf hosts below
    val vpnState by viewModel.vpnState.collectAsState()
    val safeBrowsingState by viewModel.safeBrowsingState.collectAsState()
    val tabs by viewModel.tabs.collectAsState()
    val activeTabId by viewModel.activeTabId.collectAsState()
    val showDashboard by viewModel.showDashboard.collectAsState()
    val pendingBlockedUrl by viewModel.pendingBlockedUrl.collectAsState()
    val isCurrentPageSaved by viewModel.isCurrentPageSaved.collectAsState()
    val detectedMedia by viewModel.detectedMedia.collectAsState()
    val downloads by viewModel.downloads.collectAsState()
    val isFullscreen by viewModel.isFullscreen.collectAsState()
    val isAppInBackground by viewModel.isAppInBackground.collectAsState()
    val allowBackgroundVideo by viewModel.allowBackgroundVideo.collectAsState()

    // Active overlays
    val lastBlockedPopup by viewModel.lastBlockedPopup.collectAsState()
    val videoCompatPrompt by viewModel.videoCompatPrompt.collectAsState()
    val contextMenuData by viewModel.contextMenuData.collectAsState()
    val activeWebPrompt by viewModel.activeWebPrompt.collectAsState()
    val popupVideo by viewModel.popupVideo.collectAsState()
    val popupExternalPauseToken by viewModel.popupExternalPauseToken.collectAsState()
    val directDownloadPicker by viewModel.directDownloadPicker.collectAsState()
    val playlistDownloadPicker by viewModel.playlistDownloadPicker.collectAsState()
    val recentPlaylistAdd by viewModel.recentPlaylistAdd.collectAsState()
    val saveToListPrompt by viewModel.saveToListPrompt.collectAsState()
    val pendingDownloadIssue by viewModel.pendingDownloadIssue.collectAsState()
    val shortcutSliderSiteId by viewModel.shortcutSliderSiteId.collectAsState()

    // Modal visibility toggles
    var showTabsSheet by remember { mutableStateOf(false) }
    var showMediaSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showVideoStudio by remember { mutableStateOf(false) }
    var isEditingUrl by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    fun collapseUrlEditor() {
        isEditingUrl = false
        focusManager.clearFocus()
        keyboard?.hide()
    }

    val activeTab = remember(tabs, activeTabId) { tabs.find { it.id == activeTabId } }
    val activeSession = remember(activeTabId, tabs) { activeTabId?.let { viewModel.getSession(it) } }
    val activeDownloadCount = remember(downloads) { downloads.count { it.isActiveDownload } }
    val isVpnBlocking = vpnState.killSwitchEnabled && vpnState.status != VpnStatus.CONNECTED
    val isImmersiveVideo = isFullscreen && !showDashboard && !safeBrowsingState.isLocked

    // Bluetooth Safe Browsing Lock Gate overrides all browser surfaces
    if (safeBrowsingState.isLocked) {
        SafeBrowsingLockGate(
            state = safeBrowsingState,
            onRefreshConnection = { viewModel.refreshSafeBrowsingState() },
            onRequestPermission = onRequestBluetoothPermission
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Seamless Top Chrome (hidden cleanly during immersive video fullscreen)
            if (!isImmersiveVideo) {
                BrowserTopBar(
                    showDashboard = showDashboard,
                    activeTab = activeTab,
                    tabsCount = tabs.size,
                    vpnState = vpnState,
                    isCurrentPageSaved = isCurrentPageSaved,
                    detectedMediaCount = detectedMedia.size,
                    activeDownloadCount = activeDownloadCount,
                    isEditingUrl = isEditingUrl,
                    onStartEditingUrl = { isEditingUrl = true },
                    onCancelEditingUrl = { collapseUrlEditor() },
                    onSubmitUrl = { input -> viewModel.openUrlInActiveOrNewTab(input) },
                    onCopyCurrentUrl = {
                        activeTab?.url?.takeIf { it.isNotBlank() }?.let { viewModel.copyUrlToClipboard(it) }
                    },
                    onShareCurrentUrl = {
                        activeTab?.url?.takeIf { it.isNotBlank() }?.let {
                            viewModel.shareUrl(it)
                        }
                    },
                    onPasteAndGo = {
                        val clip = viewModel.readClipboardText()?.trim()
                        if (!clip.isNullOrBlank()) {
                            viewModel.openUrlInActiveOrNewTab(clip)
                        }
                    },
                    onReloadOrStop = {
                        if (activeTab?.isLoading == true) viewModel.stopLoading() else viewModel.reload()
                    },
                    onToggleSaveCurrentPage = { viewModel.toggleSaveCurrentPage() },
                    onOpenStudio = { showVideoStudio = true },
                    onOpenDownloads = { showMediaSheet = true },
                    onOpenTabs = { showTabsSheet = true },
                    onOpenDashboard = { viewModel.showHomeDashboard() },
                    onOpenSettings = { showSettingsSheet = true }
                )

                // Animated Blocked Popup Notice Banner
                BrowTopNoticeBanner(
                    visible = !showDashboard && lastBlockedPopup != null,
                    icon = Icons.Default.Block,
                    accentColor = AccentGold,
                    title = "Popup blocked",
                    subtitle = lastBlockedPopup?.popupUrl ?: "",
                    primaryLabel = "Open once",
                    onPrimaryClick = { viewModel.openBlockedPopupOnce() },
                    secondaryLabel = "Always",
                    onSecondaryClick = { viewModel.allowPopupsForBlockedSource() },
                    onDismiss = { viewModel.dismissBlockedPopup() }
                )

                // Animated Video Compatibility Notice Banner
                BrowTopNoticeBanner(
                    visible = !showDashboard && videoCompatPrompt != null,
                    icon = Icons.Default.VideoSettings,
                    accentColor = AccentPrimary,
                    title = "Video player compatibility",
                    subtitle = videoCompatPrompt?.reason ?: "Try Chrome Video Mode or Built-in Player",
                    primaryLabel = "Chrome Mode",
                    onPrimaryClick = { viewModel.enableChromeForGatePrompt() },
                    secondaryLabel = "Play Here",
                    onSecondaryClick = { viewModel.playDetectedStreamInBuiltInPlayer() },
                    onDismiss = { viewModel.dismissVideoCompatPrompt() }
                )
            }

            // Main Viewport: Dashboard / Kill-Switch Gate / Error View / GeckoView
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .then(if (!isImmersiveVideo && !showDashboard) Modifier.navigationBarsPadding() else Modifier)
            ) {
                when {
                    showDashboard -> {
                        DashboardHost(
                            viewModel = viewModel,
                            onRequestVpnConnect = onRequestVpnConnect
                        )
                    }

                    isVpnBlocking -> {
                        VpnKillSwitchGate(
                            vpnState = vpnState,
                            blockedUrl = pendingBlockedUrl ?: activeTab?.url,
                            onConnectVpn = onRequestVpnConnect,
                            onDisableKillSwitch = { viewModel.toggleKillSwitch(false) },
                            onGoHome = { viewModel.showHomeDashboard() }
                        )
                    }

                    activeTab?.loadError != null -> {
                        PageErrorView(
                            errorMessage = activeTab.loadError,
                            onRetry = { viewModel.reload() },
                            onGoHome = { viewModel.showHomeDashboard() },
                            onReconnectVpn = {
                                viewModel.disconnectVpn()
                                onRequestVpnConnect()
                            }
                        )
                    }

                    activeSession != null -> {
                        val surfaceResetToken by viewModel.geckoSurfaceResetToken.collectAsState()
                        val bgArgb = BgObsidian.toArgb()
                        AndroidView(
                            factory = { ctx ->
                                GeckoView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    coverUntilFirstPaint(bgArgb)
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
                }

                // Scrim to dismiss URL editor on outside tap
                if (isEditingUrl) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ScrimLight)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { collapseUrlEditor() }
                            )
                    )
                }
            }
        }

        // Draggable Floating Popup Media3 Player
        popupVideo?.let { video ->
            FloatingPopupVideoPlayer(
                video = video,
                geckoEngine = viewModel.geckoEngine,
                forcePausedAndMuted = false,
                pauseForBackground = isAppInBackground && !allowBackgroundVideo,
                externalPauseToken = popupExternalPauseToken,
                onPopupStartedPlaying = { viewModel.onPopupStartedPlaying() },
                onClose = { lastPosMs -> viewModel.closePopupVideo(lastPosMs) },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Animated Floating Undo/Edit Banner after 1-tap save to Collection
        RecentPlaylistAddBanner(
            recent = recentPlaylistAdd,
            onEdit = { viewModel.editRecentPlaylistAdd() },
            onUndo = { viewModel.undoRecentPlaylistAdd() },
            onDismiss = { viewModel.dismissRecentPlaylistAdd() },
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        // Fullscreen Video Studio Overlay (leaf host scopes Studio-only flows)
        if (showVideoStudio) {
            VideoStudioHost(
                viewModel = viewModel,
                onClose = { showVideoStudio = false }
            )
        }
    }

    // Scoped Bottom Sheets & Dialogs
    if (showTabsSheet) {
        TabsSheet(
            tabs = tabs,
            activeTabId = activeTabId,
            initialSiteDomain = if (!showDashboard) activeTab?.siteDomain else null,
            onSelectTab = { viewModel.selectTab(it) },
            onCloseTab = { viewModel.closeTab(it) },
            onCloseSiteGroup = { viewModel.closeAllTabsForSite(it) },
            onNewTab = {
                viewModel.showHomeDashboard()
                isEditingUrl = true
            },
            onDismiss = { showTabsSheet = false }
        )
    }

    if (showMediaSheet) {
        MediaDownloaderHost(
            viewModel = viewModel,
            onDismiss = { showMediaSheet = false }
        )
    }

    if (showSettingsSheet) {
        SettingsSheetHost(
            viewModel = viewModel,
            onRequestVpnConnect = onRequestVpnConnect,
            onRequestBluetoothPermission = onRequestBluetoothPermission,
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (shortcutSliderSiteId != null) {
        ShortcutSliderHost(
            viewModel = viewModel,
            siteId = shortcutSliderSiteId!!,
            tabs = tabs,
            showDashboard = showDashboard,
            activeTab = activeTab,
            onDismiss = { viewModel.dismissShortcutSlider() }
        )
    }

    directDownloadPicker?.let { picker ->
        DirectDownloadQualityDialog(
            picker = picker,
            onSelectVariant = { variant ->
                val label = variant.shortQuality ?: variant.resolution ?: variant.label
                viewModel.downloadHls(picker.media, variant.url, label)
                viewModel.dismissDirectDownloadPicker()
            },
            onDismiss = { viewModel.dismissDirectDownloadPicker() }
        )
    }

    playlistDownloadPicker?.let { picker ->
        val playlists by viewModel.playlists.collectAsState()
        val stickyMetadata by viewModel.stickyDownloadMetadata.collectAsState()
        PlaylistDownloadPickerSheet(
            picker = picker,
            playlists = playlists,
            downloads = downloads,
            stickyMetadata = stickyMetadata,
            onToggleStickyPin = { pinned, mute, s, e, rot ->
                viewModel.setStickyDownloadMetadata(pinned, mute, s, e, rot)
            },
            onSyncStickyMetadata = { mute, s, e, rot ->
                viewModel.syncStickyDownloadMetadataIfPinned(mute, s, e, rot)
            },
            onTrimPreview = { active, s, e, mute, rot ->
                viewModel.updateTrimPreview(
                    active = active,
                    trimStartMs = s,
                    trimEndMs = e,
                    muteInExport = mute,
                    rotationDegrees = rot,
                    pageUrl = picker.pageUrl
                )
            },
            onConfirm = { plName, variant, mute, s, e, rot ->
                viewModel.confirmDownloadToPlaylist(plName, variant, mute, s, e, rot)
            },
            onDismiss = { viewModel.dismissPlaylistDownloadPicker() }
        )
    }

    saveToListPrompt?.let { prompt ->
        SaveToListDialog(
            prompt = prompt,
            onSaveToList = { listId -> viewModel.confirmSaveToList(listId) },
            onCreateListAndSave = { name -> viewModel.createListAndSavePrompt(name) },
            onDismiss = { viewModel.dismissSaveToListPrompt() }
        )
    }

    activeWebPrompt?.let { request ->
        WebPromptHost(request = request)
    }

    pendingDownloadIssue?.let { issue ->
        DownloadIssueDialog(
            issue = issue,
            onRedownloadSelected = { selectedIds ->
                val chosenTasks = issue.tasks.filter { it.id in selectedIds }
                viewModel.redownloadIssueTasks(chosenTasks)
            },
            onDismiss = { viewModel.dismissDownloadIssue() }
        )
    }

    // Properly gated behind !safeBrowsingState.isLocked (via early return above)
    contextMenuData?.let { menu ->
        val targetUrl = menu.linkUrl?.takeIf { it.isNotBlank() }
            ?: menu.srcUrl?.takeIf { it.isNotBlank() }
            ?: activeTab?.url.orEmpty()
        val isVideo = remember(targetUrl) {
            targetUrl.isNotBlank() && viewModel.isVideoFileOrStreamUrl(targetUrl)
        }
        BrowserContextMenuSheet(
            menu = menu,
            activePageUrl = activeTab?.url.orEmpty(),
            activePageTitle = activeTab?.title.orEmpty(),
            isCurrentSiteDesktop = viewModel.isCurrentSiteDesktop(),
            isCurrentSiteChromeMode = viewModel.isCurrentSiteChromeMode(),
            isVideoTarget = isVideo,
            onOpenInNewTab = { viewModel.openUrlInNewTab(it) },
            onOpenInBackgroundTab = { viewModel.openUrlInBackgroundTab(it) },
            onPlayInBuiltInPlayer = { viewModel.playUrlInBuiltInPlayer(it) },
            onSaveToList = { url, title -> viewModel.promptSaveUrlToList(url, title) },
            onCopyUrl = { viewModel.copyUrlToClipboard(it) },
            onShareUrl = { url, _ -> viewModel.shareUrl(url) },
            onToggleDesktopSite = { viewModel.toggleDesktopForCurrentSite() },
            onToggleChromeMode = { viewModel.toggleChromeForCurrentSite() },
            onMarkSiteAsAd = { viewModel.markActiveTabAsAd() },
            onDismiss = { viewModel.dismissContextMenu() }
        )
    }
}

// ============================================================================
// Scoped Leaf Hosts — keep root recomposition minimal by collecting domain
// flows only while each surface is actually active on screen.
// ============================================================================

@Composable
private fun DashboardHost(
    viewModel: BrowViewModel,
    onRequestVpnConnect: () -> Unit
) {
    val sitesWithLinks by viewModel.sitesWithLinks.collectAsState()
    val tabs by viewModel.tabs.collectAsState()
    val vpnState by viewModel.vpnState.collectAsState()
    val adBlockedCount by viewModel.adBlockedCount.collectAsState()
    val updateInfo by viewModel.updateInfo.collectAsState()
    val otaProgress by viewModel.otaProgress.collectAsState()
    val otaStatusMessage by viewModel.otaStatusMessage.collectAsState()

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
        onUpdateShortcut = { site, name, url -> viewModel.updateShortcut(site, name, url) },
        onReorderShortcuts = { ordered -> viewModel.reorderShortcuts(ordered) },
        onDeleteSite = { site -> viewModel.deleteSite(site) },
        onConnectVpnClick = onRequestVpnConnect,
        onDisconnectVpnClick = { viewModel.disconnectVpn() },
        onInstallUpdateClick = { viewModel.downloadAndInstallUpdate() }
    )
}

@Composable
private fun VideoStudioHost(
    viewModel: BrowViewModel,
    onClose: () -> Unit
) {
    val downloads by viewModel.downloads.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val exportState by viewModel.playlistExportState.collectAsState()

    VideoStudioScreen(
        downloads = downloads,
        playlists = playlists,
        exportState = exportState,
        onCreatePlaylist = { viewModel.createPlaylist(it) },
        onMoveTasksToPlaylist = { ids, target -> viewModel.moveTasksToPlaylist(ids, target) },
        onStartPlaylistExport = { pl, tasks, ar, q, tier ->
            viewModel.startPlaylistExport(pl, tasks, ar, q, tier)
        },
        onCancelPlaylistExport = { viewModel.cancelPlaylistExport() },
        onDismissPlaylistExport = { viewModel.dismissPlaylistExport() },
        onUpdateTaskExportMetadata = { id, mute, s, e, rot ->
            viewModel.updateTaskExportMetadata(id, mute, s, e, rot)
        },
        onBatchUpdateExportMetadata = { ids, mute, s, e, rot ->
            viewModel.batchUpdateTaskExportMetadata(ids, mute, s, e, rot)
        },
        onArchiveVideo = { task, del -> viewModel.archiveVideo(task, del) },
        onArchivePlaylist = { pl, del -> viewModel.archivePlaylist(pl, del) },
        onClose = onClose
    )
}

@Composable
private fun MediaDownloaderHost(
    viewModel: BrowViewModel,
    onDismiss: () -> Unit
) {
    val detectedMedia by viewModel.detectedMedia.collectAsState()
    val hlsVariantsMap by viewModel.hlsVariantsMap.collectAsState()
    val downloads by viewModel.downloads.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val exportState by viewModel.playlistExportState.collectAsState()

    MediaDownloaderSheet(
        detectedMedia = detectedMedia,
        hlsVariantsMap = hlsVariantsMap,
        downloads = downloads,
        playlists = playlists,
        exportState = exportState,
        onInspectHls = { viewModel.inspectHls(it) },
        onDownloadDirect = { viewModel.downloadDirect(it) },
        onDownloadHls = { media, url, label -> viewModel.downloadHls(media, url, label) },
        onAddToPlaylist = { viewModel.openAddToPlaylistForMedia(it) },
        onCreatePlaylist = { viewModel.createPlaylist(it) },
        onDeletePlaylist = { viewModel.deletePlaylist(it) },
        onMoveTasksToPlaylist = { ids, target -> viewModel.moveTasksToPlaylist(ids, target) },
        onStartPlaylistExport = { pl, tasks, ar, q, tier ->
            viewModel.startPlaylistExport(pl, tasks, ar, q, tier)
        },
        onCancelPlaylistExport = { viewModel.cancelPlaylistExport() },
        onDismissPlaylistExport = { viewModel.dismissPlaylistExport() },
        onUpdateTaskExportMetadata = { id, mute, s, e, rot ->
            viewModel.updateTaskExportMetadata(id, mute, s, e, rot)
        },
        onBatchUpdateExportMetadata = { ids, mute, s, e, rot ->
            viewModel.batchUpdateTaskExportMetadata(ids, mute, s, e, rot)
        },
        onArchiveVideo = { task, del -> viewModel.archiveVideo(task, del) },
        onArchivePlaylist = { pl, del -> viewModel.archivePlaylist(pl, del) },
        onRetryTask = { viewModel.retryDownload(it) },
        onCancelTask = { viewModel.cancelDownload(it) },
        onRemoveTask = { viewModel.removeDownload(it) },
        onClearFailed = { viewModel.clearFailedDownloads() },
        onClearCompleted = { viewModel.clearCompletedDownloads() },
        onOpenVideo = { viewModel.openDownloadedVideo(it) },
        onDismiss = onDismiss
    )
}

@Composable
private fun SettingsSheetHost(
    viewModel: BrowViewModel,
    onRequestVpnConnect: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onDismiss: () -> Unit
) {
    val wifiSyncState by viewModel.wifiSyncState.collectAsState()
    val vpnState by viewModel.vpnState.collectAsState()
    val safeBrowsingState by viewModel.safeBrowsingState.collectAsState()
    val adBlockEnabled by viewModel.adBlockEnabled.collectAsState()
    val adBlockedCount by viewModel.adBlockedCount.collectAsState()
    val ublockState by viewModel.ublockState.collectAsState()
    val adguardState by viewModel.adguardState.collectAsState()
    val blockPopups by viewModel.blockPopups.collectAsState()
    val allowBackgroundVideo by viewModel.allowBackgroundVideo.collectAsState()
    val disableInfiniteScroll by viewModel.disableInfiniteScroll.collectAsState()
    val desktopMode by viewModel.desktopMode.collectAsState()
    val chromeCompatMode by viewModel.chromeCompatMode.collectAsState()
    val learnedAdDomains by viewModel.learnedAdDomains.collectAsState()
    val allowedPopupOrigins by viewModel.allowedPopupOrigins.collectAsState()
    val blockedPopups by viewModel.blockedPopups.collectAsState()
    val desktopSiteDomains by viewModel.desktopSiteDomains.collectAsState()
    val chromeSiteDomains by viewModel.chromeSiteDomains.collectAsState()
    val startupEnforcedSettings by viewModel.startupEnforcedSettings.collectAsState()
    val archivedVideos by viewModel.archivedVideos.collectAsState()
    val archivedPlaylists by viewModel.archivedPlaylists.collectAsState()
    val updateInfo by viewModel.updateInfo.collectAsState()
    val otaProgress by viewModel.otaProgress.collectAsState()
    val otaStatusMessage by viewModel.otaStatusMessage.collectAsState()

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
        onSyncWifiNow = { viewModel.syncWifiNow(it) },
        onUnpairWifiDevice = { viewModel.unpairWifiDevice(it) },
        onConnectVpn = onRequestVpnConnect,
        onDisconnectVpn = { viewModel.disconnectVpn() },
        onToggleKillSwitch = { viewModel.toggleKillSwitch(it) },
        onToggleSafeBrowsing = { viewModel.setSafeBrowsingEnabled(it) },
        onToggleStartupEnforcedSetting = { key, on -> viewModel.toggleStartupEnforcedSetting(key, on) },
        onSelectBluetoothDevice = { dev -> viewModel.selectSafeBrowsingDevice(dev) },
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
        onOpenArchivedUrl = { viewModel.openUrlInNewTab(it) },
        onCopyArchivedUrl = { viewModel.copyUrlToClipboard(it) },
        onDeleteArchivedVideo = { viewModel.deleteArchivedVideo(it) },
        onDeleteArchivedPlaylist = { viewModel.deleteArchivedPlaylist(it) },
        onClearArchive = { viewModel.clearArchive() },
        onCheckUpdates = { viewModel.checkForUpdates(silent = false) },
        onInstallUpdate = { viewModel.downloadAndInstallUpdate() },
        onDebugSite = { viewModel.triggerDebugSite() },
        onDismiss = onDismiss
    )
}

@Composable
private fun ShortcutSliderHost(
    viewModel: BrowViewModel,
    siteId: Long,
    tabs: List<com.brow.browser.data.TabItem>,
    showDashboard: Boolean,
    activeTab: com.brow.browser.data.TabItem?,
    onDismiss: () -> Unit
) {
    val sitesWithLinks by viewModel.sitesWithLinks.collectAsState()
    val isCurrentPageDefault by viewModel.isCurrentPageDefaultLink.collectAsState()
    val target = remember(sitesWithLinks, siteId) { sitesWithLinks.find { it.site.id == siteId } }
    if (target == null) {
        onDismiss()
        return
    }
    val siteTabs = remember(tabs, target.site.domain) {
        tabs.filter { it.siteDomain == target.site.domain }
    }
    val canSetDefault = !showDashboard && activeTab != null && activeTab.url.isNotBlank() &&
        activeTab.siteDomain.equals(target.site.domain, ignoreCase = true)

    ShortcutSliderSheet(
        siteWithLinks = target,
        openTabs = siteTabs,
        canSetCurrentAsDefault = canSetDefault,
        isCurrentPageDefault = isCurrentPageDefault,
        onSetCurrentAsDefault = { viewModel.setCurrentPageAsShortcutDefault(it) },
        onSelectOpenTab = { viewModel.selectTabFromShortcutSlider(it) },
        onCloseOpenTab = { viewModel.closeTab(it) },
        onOpenLink = { viewModel.openLinkFromShortcutSlider(it) },
        onUpdateShortcut = { site, name, url -> viewModel.updateShortcut(site, name, url) },
        onDeleteSite = { viewModel.deleteSite(it) },
        onUpdateLink = { link, title, listId -> viewModel.updateSavedLink(link, title, listId) },
        onClearLinkThumbnail = { viewModel.clearSavedLinkThumbnail(it) },
        onDeleteLink = { viewModel.deleteLink(it) },
        onCreateList = { sId, name -> viewModel.createShortcutList(sId, name) },
        onRenameList = { list, name -> viewModel.renameShortcutList(list, name) },
        onReorderLists = { ordered -> viewModel.reorderShortcutLists(ordered) },
        onDeleteList = { viewModel.deleteShortcutList(it) },
        onDismiss = onDismiss
    )
}

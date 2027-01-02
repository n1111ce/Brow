package com.brow.browser.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.brow.browser.BrowApp
import com.brow.browser.data.BlockedPopupEvent
import com.brow.browser.data.BrowRepository
import com.brow.browser.data.DetectedMedia
import com.brow.browser.data.DownloadTask
import com.brow.browser.data.LinkContextMenuData
import com.brow.browser.data.MediaKind
import com.brow.browser.data.SavedLinkEntity
import com.brow.browser.data.SavedSiteEntity
import com.brow.browser.data.SiteWithLinks
import com.brow.browser.data.TabItem
import com.brow.browser.data.UpdateInfo
import com.brow.browser.data.VpnStatus
import com.brow.browser.data.VpnUiState
import com.brow.browser.download.HlsVariant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.GeckoSession
import java.io.File
import java.util.UUID

@OptIn(FlowPreview::class)
class BrowViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as BrowApp
    private val repo = app.repository
    val adBlockRuleStore = app.adBlockRuleStore
    val safeBrowsingManager = app.safeBrowsingManager
    val vpnManager = app.vpnManager
    val geckoEngine = app.geckoEngine
    val downloadManager = app.downloadManager
    val otaUpdater = app.otaUpdater

    val sitesWithLinks: StateFlow<List<SiteWithLinks>> = repo.sitesWithLinks
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val vpnState: StateFlow<VpnUiState> = vpnManager.state
    val safeBrowsingState = safeBrowsingManager.state
    val adBlockedCount: StateFlow<Int> = geckoEngine.adBlockedCount
    val detectedMedia: StateFlow<List<DetectedMedia>> = geckoEngine.detectedMedia
    val geckoSurfaceResetToken: StateFlow<Int> = geckoEngine.surfaceResetToken
    val activeWebPrompt = geckoEngine.activeWebPrompt
    val downloads: StateFlow<List<DownloadTask>> = downloadManager.downloads
    val playlists: StateFlow<List<String>> = downloadManager.playlists
    val playlistExportState = downloadManager.exportState
    val archivedVideos = downloadManager.archivedVideos
    val archivedPlaylists = downloadManager.archivedPlaylists
    val pendingDownloadIssue = downloadManager.pendingDownloadIssue

    private val wifiSyncManager = com.brow.browser.sync.LocalWifiSyncManager(
        context = app,
        buildLocalSyncPayload = { buildLocalSyncPayload() },
        applyRemoteSyncPayload = { payload, peerId, peerName ->
            applyRemoteSyncPayload(payload, peerId, peerName)
        }
    )
    val wifiSyncState = wifiSyncManager.state
    val ublockState = geckoEngine.ublockState
    val adguardState = geckoEngine.adguardState
    val learnedAdDomains: StateFlow<Set<String>> = adBlockRuleStore.blockedDomains
    val blockPopups: StateFlow<Boolean> = adBlockRuleStore.blockPopups
    val allowedPopupOrigins: StateFlow<Set<String>> = adBlockRuleStore.allowedPopupOrigins
    val blockedPopups: StateFlow<List<BlockedPopupEvent>> = adBlockRuleStore.blockedPopups

    private val browserPrefs = app.getSharedPreferences("brow_browser_prefs", Context.MODE_PRIVATE)

    private val _adBlockEnabled = MutableStateFlow(browserPrefs.getBoolean("ad_block_enabled", true))
    val adBlockEnabled: StateFlow<Boolean> = _adBlockEnabled.asStateFlow()

    private val _tabs = MutableStateFlow<List<TabItem>>(emptyList())
    val tabs: StateFlow<List<TabItem>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow<String?>(null)
    val activeTabId: StateFlow<String?> = _activeTabId.asStateFlow()

    // Tracks which tab opened a child tab so swipe-back returns cleanly to parent tab when history is empty
    private val tabParentMap = mutableMapOf<String, String>()

    val isCurrentPageSaved: StateFlow<Boolean> = combine(
        sitesWithLinks,
        tabs,
        activeTabId
    ) { sites, tabList, activeId ->
        val currentUrl = tabList.find { it.id == activeId }?.url ?: return@combine false
        if (currentUrl.isBlank()) return@combine false
        val normalized = BrowRepository.normalizeUrl(currentUrl)
        sites.any { swl -> swl.links.any { it.url == normalized || it.url == currentUrl } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val isCurrentPageDefaultLink: StateFlow<Boolean> = combine(
        sitesWithLinks,
        tabs,
        activeTabId
    ) { sites, tabList, activeId ->
        val currentUrl = tabList.find { it.id == activeId }?.url ?: return@combine false
        if (currentUrl.isBlank()) return@combine false
        val normCurrent = normalizeComparableUrl(currentUrl)
        sites.any { swl -> normalizeComparableUrl(swl.site.homepageUrl) == normCurrent }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _shortcutSliderSiteId = MutableStateFlow<Long?>(null)
    val shortcutSliderSiteId: StateFlow<Long?> = _shortcutSliderSiteId.asStateFlow()

    private val _speculativeDefaultTabId = MutableStateFlow<String?>(null)
    val speculativeDefaultTabId: StateFlow<String?> = _speculativeDefaultTabId.asStateFlow()

    private fun normalizeComparableUrl(raw: String): String {
        val normalized = BrowRepository.normalizeUrl(raw).trim()
        return try {
            val uri = android.net.Uri.parse(normalized)
            val host = (uri.host ?: "").lowercase().removePrefix("www.").removePrefix("m.").removePrefix("mobile.")
            val path = (uri.path ?: "").trimEnd('/')
            val query = uri.query?.let { "?$it" } ?: ""
            "$host$path$query"
        } catch (_: Exception) {
            normalized.trimEnd('/').lowercase()
        }
    }

    private val _showDashboard = MutableStateFlow(true)
    val showDashboard: StateFlow<Boolean> = _showDashboard.asStateFlow()

    private val _pendingBlockedUrl = MutableStateFlow<String?>(null)
    val pendingBlockedUrl: StateFlow<String?> = _pendingBlockedUrl.asStateFlow()

    private val _updateInfo = MutableStateFlow<UpdateInfo?>(null)
    val updateInfo: StateFlow<UpdateInfo?> = _updateInfo.asStateFlow()

    private val _otaProgress = MutableStateFlow<Float?>(null)
    val otaProgress: StateFlow<Float?> = _otaProgress.asStateFlow()

    private val _otaStatusMessage = MutableStateFlow<String?>(null)
    val otaStatusMessage: StateFlow<String?> = _otaStatusMessage.asStateFlow()

    private val _hlsVariantsMap = MutableStateFlow<Map<String, List<HlsVariant>>>(emptyMap())
    val hlsVariantsMap: StateFlow<Map<String, List<HlsVariant>>> = _hlsVariantsMap.asStateFlow()

    private val _contextMenuData = MutableStateFlow<LinkContextMenuData?>(null)
    val contextMenuData: StateFlow<LinkContextMenuData?> = _contextMenuData.asStateFlow()

    private val _lastBlockedPopup = MutableStateFlow<BlockedPopupEvent?>(null)
    val lastBlockedPopup: StateFlow<BlockedPopupEvent?> = _lastBlockedPopup.asStateFlow()

    private val _videoCompatPrompt = MutableStateFlow<com.brow.browser.data.VideoCompatGateEvent?>(null)
    val videoCompatPrompt: StateFlow<com.brow.browser.data.VideoCompatGateEvent?> = _videoCompatPrompt.asStateFlow()

    private val _allowBackgroundVideo = MutableStateFlow(browserPrefs.getBoolean("allow_background_video", false))
    val allowBackgroundVideo: StateFlow<Boolean> = _allowBackgroundVideo.asStateFlow()

    private val _disableInfiniteScroll = MutableStateFlow(browserPrefs.getBoolean("disable_infinite_scroll", true))
    val disableInfiniteScroll: StateFlow<Boolean> = _disableInfiniteScroll.asStateFlow()

    private val _desktopMode = MutableStateFlow(browserPrefs.getBoolean("desktop_mode", false))
    val desktopMode: StateFlow<Boolean> = _desktopMode.asStateFlow()

    private val _desktopSiteDomains = MutableStateFlow(
        browserPrefs.getStringSet("desktop_site_domains", emptySet())?.toSet() ?: emptySet()
    )
    val desktopSiteDomains: StateFlow<Set<String>> = _desktopSiteDomains.asStateFlow()

    private val _chromeCompatMode = MutableStateFlow(browserPrefs.getBoolean("chrome_compat_mode", false))
    val chromeCompatMode: StateFlow<Boolean> = _chromeCompatMode.asStateFlow()

    private val _chromeSiteDomains = MutableStateFlow(
        browserPrefs.getStringSet("chrome_site_domains", emptySet())?.toSet() ?: emptySet()
    )
    val chromeSiteDomains: StateFlow<Set<String>> = _chromeSiteDomains.asStateFlow()

    // Settings that automatically re-enable every time the user opens Brow (cold launch or returning from background)
    private val _startupEnforcedSettings = MutableStateFlow(
        browserPrefs.getStringSet("startup_enforced_settings", emptySet())?.toSet() ?: emptySet()
    )
    val startupEnforcedSettings: StateFlow<Set<String>> = _startupEnforcedSettings.asStateFlow()

    private var wasAppBackgroundedSinceLastForeground = false
    private var suppressNextForegroundEnforce = false

    data class DirectDownloadPickerState(
        val media: DetectedMedia,
        val title: String,
        val variants: List<HlsVariant>
    )

    data class PlaylistDownloadPickerState(
        val media: DetectedMedia,
        val title: String,
        val pageUrl: String,
        val variants: List<HlsVariant> = emptyList(),
        val durationMs: Long = 0L,
        val initialMuteInExport: Boolean = false,
        val initialTrimStartMs: Long = 0L,
        val initialTrimEndMs: Long = 0L,
        val initialRotationDegrees: Int = 0,
        val initialVariantIdx: Int = 0
    )

    data class StickyDownloadMetadata(
        val pinned: Boolean = false,
        val muteInExport: Boolean = false,
        val trimStartMs: Long = 0L,
        val trimEndMs: Long = 0L,
        val rotationDegrees: Int = 0
    )

    data class RecentPlaylistAddState(
        val taskId: String,
        val playlistName: String,
        val title: String,
        val pickerSnapshot: PlaylistDownloadPickerState,
        val muteInExport: Boolean,
        val trimStartMs: Long,
        val trimEndMs: Long,
        val rotationDegrees: Int = 0,
        val chosenVariantIdx: Int,
        val addedAt: Long = System.currentTimeMillis()
    )

    data class SaveToListPromptState(
        val url: String,
        val title: String,
        val thumbnailUrl: String?,
        val site: SavedSiteEntity,
        val lists: List<com.brow.browser.data.ShortcutListEntity>
    )

    private val _directDownloadPicker = MutableStateFlow<DirectDownloadPickerState?>(null)
    val directDownloadPicker: StateFlow<DirectDownloadPickerState?> = _directDownloadPicker.asStateFlow()

    private val _playlistDownloadPicker = MutableStateFlow<PlaylistDownloadPickerState?>(null)
    val playlistDownloadPicker: StateFlow<PlaylistDownloadPickerState?> = _playlistDownloadPicker.asStateFlow()

    private val _stickyDownloadMetadata = MutableStateFlow(StickyDownloadMetadata())
    val stickyDownloadMetadata: StateFlow<StickyDownloadMetadata> = _stickyDownloadMetadata.asStateFlow()

    private val _recentPlaylistAdd = MutableStateFlow<RecentPlaylistAddState?>(null)
    val recentPlaylistAdd: StateFlow<RecentPlaylistAddState?> = _recentPlaylistAdd.asStateFlow()
    private var recentPlaylistAddDismissJob: kotlinx.coroutines.Job? = null

    private val _saveToListPrompt = MutableStateFlow<SaveToListPromptState?>(null)
    val saveToListPrompt: StateFlow<SaveToListPromptState?> = _saveToListPrompt.asStateFlow()

    private val _popupVideo = MutableStateFlow<com.brow.browser.data.PopupVideoState?>(null)
    val popupVideo: StateFlow<com.brow.browser.data.PopupVideoState?> = _popupVideo.asStateFlow()

    private val _popupExternalPauseToken = MutableStateFlow(0)
    val popupExternalPauseToken: StateFlow<Int> = _popupExternalPauseToken.asStateFlow()

    private val _isAppInBackground = MutableStateFlow(false)
    val isAppInBackground: StateFlow<Boolean> = _isAppInBackground.asStateFlow()

    private var _nativeFullscreen: Boolean = false
    private var _cssFullscreen: Boolean = false
    private val _isFullscreen = MutableStateFlow(false)
    val isFullscreen: StateFlow<Boolean> = _isFullscreen.asStateFlow()

    private fun clearFullscreenState() {
        _nativeFullscreen = false
        _cssFullscreen = false
        _isFullscreen.value = false
    }

    private var popupDismissJob: kotlinx.coroutines.Job? = null
    private var videoCompatDismissJob: kotlinx.coroutines.Job? = null
    private var otaDownloadJob: kotlinx.coroutines.Job? = null

    private val autoInspectedHlsIds = mutableSetOf<String>()

    init {
        applyStartupEnforcedSettings()
        geckoEngine.setDesktopMode(_desktopMode.value)
        geckoEngine.setDesktopDomains(_desktopSiteDomains.value)
        geckoEngine.setChromeCompatMode(_chromeCompatMode.value)
        geckoEngine.setChromeDomains(_chromeSiteDomains.value)
        restorePersistedTabs()

        // Auto-persist open tabs & active tab state so tabs survive restarts and OTA upgrades
        // Project only persisted fields, deduplicate, debounce, and serialize off the main thread.
        viewModelScope.launch {
            combine(_tabs, _activeTabId, _showDashboard) { tabList, activeId, dashboard ->
                val persisted = tabList.map { t -> listOf(t.id, t.url, t.initialUrl, t.title, t.siteDomain) }
                Triple(persisted, activeId, dashboard)
            }
                .distinctUntilChanged()
                .debounce(250L)
                .collect { (_, activeId, dashboard) ->
                    val snapshot = _tabs.value
                    withContext(Dispatchers.IO) {
                        persistTabsState(snapshot, activeId, dashboard)
                    }
                }
        }

        // Sync VPN & AdBlock state to the GeckoView built-in WebExtension only when connectivity or kill-switch changes
        viewModelScope.launch {
            var wasVpnUp = false
            vpnState
                .map { (it.status == VpnStatus.CONNECTED) to it.killSwitchEnabled }
                .distinctUntilChanged()
                .collect { (isUp, killSwitchEnabled) ->
                    geckoEngine.updateExtensionConfig(
                        adBlock = _adBlockEnabled.value,
                        killSwitch = killSwitchEnabled,
                        vpnUp = isUp
                    )
                    if (isUp && !wasVpnUp) {
                        val waiting = _pendingBlockedUrl.value
                        if (waiting != null) {
                            _pendingBlockedUrl.value = null
                            openUrlInActiveOrNewTab(waiting)
                        } else if (!_showDashboard.value) {
                            val active = getActiveTab()
                            if (active != null && active.url.isNotBlank()) {
                                val session = ensureSession(active.id, initialUrl = active.url)
                                val revived = geckoEngine.recoverSessionIfNeeded(active.id, active.url)
                                if (!revived) {
                                    geckoEngine.bumpSurfaceReset()
                                    session.stop()
                                    session.loadUri(active.url)
                                }
                            }
                        }
                    }
                    wasVpnUp = isUp
                }
        }

        viewModelScope.launch {
            app.killSwitchBlockedUrl.collect { blockedUrl ->
                _pendingBlockedUrl.value = blockedUrl
            }
        }

        // Auto-inspect newly detected HLS playlists so all resolutions appear automatically
        viewModelScope.launch {
            detectedMedia.collect { list ->
                if (autoInspectedHlsIds.size > 200) {
                    val liveIds = list.mapTo(mutableSetOf()) { it.id }
                    autoInspectedHlsIds.retainAll(liveIds)
                }
                list.filter { it.kind == MediaKind.HLS && it.id !in autoInspectedHlsIds }
                    .forEach { hlsMedia ->
                        autoInspectedHlsIds.add(hlsMedia.id)
                        launch {
                            val pageUrl = getActiveTab()?.url ?: ""
                            downloadManager.inspectHlsVariants(hlsMedia, fallbackPageUrl = pageUrl)
                                .onSuccess { variants ->
                                    if (variants.isNotEmpty()) {
                                        _hlsVariantsMap.update { it + (hlsMedia.id to variants) }
                                    }
                                }
                        }
                    }
            }
        }

        // Export sanitized Debug Site snapshot as a .txt file and open Android Share Sheet
        viewModelScope.launch {
            geckoEngine.debugSnapshotFlow.collect { report ->
                try {
                    val dir = File(app.cacheDir, "debug").apply { mkdirs() }
                    val file = File(dir, "brow_debug_site_${System.currentTimeMillis() / 1000}.txt")
                    file.writeText(report)
                    val uri = FileProvider.getUriForFile(
                        app,
                        "${app.packageName}.fileprovider",
                        file
                    )
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, "Brow Anonymized Site Debug")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    val chooser = Intent.createChooser(shareIntent, "Share Debug Site .txt").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    app.startActivity(chooser)
                } catch (e: Exception) {
                    Toast.makeText(app, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }

        // Surface blocked popups as an interactive banner (auto-dismisses after 7s) and record for Settings undo list
        viewModelScope.launch {
            geckoEngine.popupBlockedFlow.collect { event ->
                adBlockRuleStore.recordBlockedPopup(event)
                _lastBlockedPopup.value = event
                popupDismissJob?.cancel()
                popupDismissJob = launch {
                    kotlinx.coroutines.delay(7000)
                    if (_lastBlockedPopup.value == event) {
                        _lastBlockedPopup.value = null
                    }
                }
            }
        }

        // Surface 1-tap Chrome Video Compatibility bar when a video site asks to open/download another player app
        viewModelScope.launch {
            geckoEngine.videoCompatGateFlow.collect { event ->
                if (!geckoEngine.shouldUseChromeForUrl(event.pageUrl)) {
                    _videoCompatPrompt.value = event
                    videoCompatDismissJob?.cancel()
                    videoCompatDismissJob = launch {
                        kotlinx.coroutines.delay(14000)
                        if (_videoCompatPrompt.value == event) {
                            _videoCompatPrompt.value = null
                        }
                    }
                }
            }
        }

        // Keep GeckoView WebExtensions (uBlock Origin & AdGuard) synced with the active tab
        viewModelScope.launch {
            activeTabId.collect { id ->
                _videoCompatPrompt.value = null
                geckoEngine.setActiveTab(id)
            }
        }

        // Real-time top-frame URL sync from content script (catches SPA pushState/replaceState/hash sublinks)
        viewModelScope.launch {
            geckoEngine.pageUrlSyncFlow.collect { (newUrl, pageTitle) ->
                if (_showDashboard.value) return@collect
                val activeId = _activeTabId.value ?: return@collect
                val newDomain = BrowRepository.extractDomain(newUrl)
                _tabs.update { list ->
                    list.map { tab ->
                        if (tab.id == activeId) {
                            tab.copy(
                                url = newUrl,
                                siteDomain = newDomain.ifBlank { tab.siteDomain },
                                title = pageTitle.ifBlank { tab.title },
                                loadError = null
                            )
                        } else {
                            tab
                        }
                    }
                }
            }
        }

        // CSS pseudo-fullscreen fallback (only for explicit player fallback classes on the active tab's top frame)
        viewModelScope.launch {
            geckoEngine.pageFullscreenFlow.collect { (fullScreen, pageUrl) ->
                if (!fullScreen) {
                    _cssFullscreen = false
                    _isFullscreen.value = _nativeFullscreen
                } else if (!_showDashboard.value && _activeTabId.value != null) {
                    val activeUrl = getActiveTab()?.url.orEmpty()
                    val matchesActiveTab = pageUrl.isBlank() ||
                        activeUrl.isBlank() ||
                        pageUrl == activeUrl ||
                        pageUrl.substringBefore("#") == activeUrl.substringBefore("#")
                    if (matchesActiveTab) {
                        _cssFullscreen = true
                        _isFullscreen.value = true
                    }
                }
            }
        }

        // Safe Browsing: shut streaming audio/video immediately when Bluetooth device disconnects
        viewModelScope.launch {
            var wasLocked = false
            safeBrowsingState.collect { sb ->
                if (sb.isLocked) {
                    if (_isFullscreen.value) {
                        getActiveSession()?.exitFullScreen()
                        geckoEngine.exitPageFullscreen()
                        clearFullscreenState()
                    }
                    geckoEngine.pauseAndMuteAllMedia()
                    wasLocked = true
                } else if (wasLocked) {
                    geckoEngine.resumeActiveSession(_activeTabId.value)
                    wasLocked = false
                }
            }
        }

        // Sync persisted Disable Infinite Scroll preference into GeckoView extension
        geckoEngine.setDisableInfiniteScroll(_disableInfiniteScroll.value)

        // Hovering paused-video Download button: download directly or open focused resolution picker
        viewModelScope.launch {
            geckoEngine.directDownloadFlow.collect { event ->
                if (event.notFound || event.media == null) {
                    Toast.makeText(
                        app,
                        "Play video for 1 second first so Brow can detect its stream",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@collect
                }
                val media = event.media
                val active = getActiveTab()
                val title = event.title.ifBlank { active?.title?.ifBlank { "video" } ?: "video" }
                val pageUrl = media.pageUrl.ifBlank { active?.url ?: "" }

                if (media.kind == MediaKind.HLS) {
                    Toast.makeText(app, "Checking resolutions for $title...", Toast.LENGTH_SHORT).show()
                    launch {
                        val variants = downloadManager.inspectHlsVariants(media, fallbackPageUrl = pageUrl)
                            .getOrDefault(emptyList())
                        if (variants.size > 1) {
                            _directDownloadPicker.value = DirectDownloadPickerState(
                                media = media,
                                title = title,
                                variants = variants
                            )
                        } else {
                            val chosenVariant = variants.firstOrNull()
                            val chosenUrl = chosenVariant?.url ?: media.url
                            val qLabel = chosenVariant?.shortQuality ?: chosenVariant?.resolution ?: media.resolvedQualityLabel
                            val name = if (!qLabel.isNullOrBlank()) "${title}_$qLabel" else title
                            downloadManager.startHlsDownload(
                                media = media,
                                variantUrl = chosenUrl,
                                customName = name,
                                qualityLabel = qLabel,
                                fallbackPageUrl = pageUrl,
                                audioPlaylistUrl = chosenVariant?.audioUrl
                            )
                            val qSuffix = if (!qLabel.isNullOrBlank()) " ($qLabel)" else ""
                            Toast.makeText(app, "Downloading$qSuffix · $title", Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    downloadManager.startDirectDownload(
                        media = media,
                        customName = title,
                        fallbackPageUrl = pageUrl
                    )
                    val qLabel = media.resolvedQualityLabel
                    val qSuffix = if (!qLabel.isNullOrBlank()) " ($qLabel)" else ""
                    Toast.makeText(app, "Downloading$qSuffix · $title", Toast.LENGTH_SHORT).show()
                }
            }
        }

        // Auto-backfill video thumbnails for saved links whenever a streamable video thumbnail is detected
        viewModelScope.launch {
            geckoEngine.latestPageThumbnail.collect { thumb ->
                val activeUrl = getActiveTab()?.url
                if (!thumb.isNullOrBlank() && !activeUrl.isNullOrBlank()) {
                    repo.updateLinkThumbnailIfSaved(activeUrl, thumb)
                }
            }
        }

        // Hovering Popup Video Player button: pause in-page media & launch draggable floating Media3 player
        viewModelScope.launch {
            geckoEngine.popupVideoFlow.collect { req ->
                if (req.notFound || req.url.isBlank()) {
                    Toast.makeText(
                        app,
                        "Play video for 1 second first so Brow can detect its stream",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    geckoEngine.pauseAllMediaWithoutMuting(deactivateSessions = false)
                    _popupVideo.value = req
                }
            }
        }

        // If user starts playing an in-page video while Popup is open, pause Popup cleanly (no double playback)
        viewModelScope.launch {
            geckoEngine.pageVideoPlayingFlow.collect {
                if (_popupVideo.value != null) {
                    _popupExternalPauseToken.update { it + 1 }
                }
            }
        }

        // Long-press on blank space -> open page context menu (with Request desktop version)
        viewModelScope.launch {
            geckoEngine.blankContextMenuFlow.collect { (_, pageTitle) ->
                if (!_showDashboard.value && _contextMenuData.value == null) {
                    _contextMenuData.value = LinkContextMenuData(
                        linkUrl = null,
                        srcUrl = null,
                        title = pageTitle.ifBlank { getActiveTab()?.title },
                        isBlankPageMenu = true
                    )
                }
            }
        }

        // Hovering Add to Playlist pill: resolve stream variants (if HLS) and show playlist picker
        viewModelScope.launch {
            geckoEngine.addToPlaylistFlow.collect { event ->
                if (event.notFound || event.media == null) {
                    Toast.makeText(
                        app,
                        "Play video for 1 second first so Brow can detect its stream",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@collect
                }
                val media = event.media
                val active = getActiveTab()
                val title = event.title.ifBlank { active?.title?.ifBlank { "video" } ?: "video" }
                val pageUrl = media.pageUrl.ifBlank { active?.url ?: "" }
                launch {
                    val variants = if (media.kind == MediaKind.HLS) {
                        downloadManager.inspectHlsVariants(media, fallbackPageUrl = pageUrl).getOrDefault(emptyList())
                    } else {
                        emptyList()
                    }
                    val sticky = _stickyDownloadMetadata.value
                    val (initStart, initEnd) = if (sticky.pinned) {
                        clampStickyTrim(sticky.trimStartMs, sticky.trimEndMs, event.durationMs)
                    } else {
                        0L to 0L
                    }
                    _playlistDownloadPicker.value = PlaylistDownloadPickerState(
                        media = media,
                        title = title,
                        pageUrl = pageUrl,
                        variants = variants,
                        durationMs = event.durationMs,
                        initialMuteInExport = if (sticky.pinned) sticky.muteInExport else false,
                        initialTrimStartMs = initStart,
                        initialTrimEndMs = initEnd,
                        initialRotationDegrees = if (sticky.pinned) sticky.rotationDegrees else 0
                    )
                }
            }
        }

        // Silent OTA check on startup
        checkForUpdates(silent = true)
    }

    private fun clampStickyTrim(startMs: Long, endMs: Long, durationMs: Long): Pair<Long, Long> {
        val s = startMs.coerceAtLeast(0L)
        val e = endMs.coerceAtLeast(0L)
        if (durationMs <= 0L) return s to e
        val maxTotal = (durationMs - 500L).coerceAtLeast(0L)
        val clampedStart = s.coerceAtMost(maxTotal)
        val clampedEnd = e.coerceAtMost((maxTotal - clampedStart).coerceAtLeast(0L))
        return clampedStart to clampedEnd
    }

    fun openAddToPlaylistForMedia(media: DetectedMedia) {
        val active = getActiveTab()
        val title = active?.title?.ifBlank { media.fileNameHint } ?: media.fileNameHint
        val pageUrl = media.pageUrl.ifBlank { active?.url ?: "" }
        val cachedVariants = _hlsVariantsMap.value[media.id] ?: emptyList()
        val sticky = _stickyDownloadMetadata.value
        val (initStart, initEnd) = if (sticky.pinned) {
            clampStickyTrim(sticky.trimStartMs, sticky.trimEndMs, 0L)
        } else {
            0L to 0L
        }
        _playlistDownloadPicker.value = PlaylistDownloadPickerState(
            media = media,
            title = title,
            pageUrl = pageUrl,
            variants = cachedVariants,
            initialMuteInExport = if (sticky.pinned) sticky.muteInExport else false,
            initialTrimStartMs = initStart,
            initialTrimEndMs = initEnd,
            initialRotationDegrees = if (sticky.pinned) sticky.rotationDegrees else 0
        )
        if (media.kind == MediaKind.HLS && cachedVariants.isEmpty()) {
            viewModelScope.launch {
                val variants = downloadManager.inspectHlsVariants(media, fallbackPageUrl = pageUrl).getOrDefault(emptyList())
                if (variants.isNotEmpty()) {
                    _hlsVariantsMap.update { it + (media.id to variants) }
                    _playlistDownloadPicker.update { cur ->
                        if (cur != null && cur.media.id == media.id) cur.copy(variants = variants) else cur
                    }
                }
            }
        }
    }

    fun confirmDownloadToPlaylist(
        playlistName: String,
        chosenVariant: HlsVariant? = null,
        muteInExport: Boolean = false,
        trimStartMs: Long = 0L,
        trimEndMs: Long = 0L,
        rotationDegrees: Int = 0
    ) {
        val picker = _playlistDownloadPicker.value ?: return
        val created = downloadManager.createPlaylist(playlistName)
        if (created == null) {
            Toast.makeText(app, "Enter a valid playlist name", Toast.LENGTH_SHORT).show()
            return
        }
        val safeRotation = com.brow.browser.data.DownloadTask.normalizeRotationDegrees(rotationDegrees)
        _playlistDownloadPicker.value = null
        geckoEngine.updateTrimPreview(active = false)
        val taskId = java.util.UUID.randomUUID().toString()
        val chosenIdx = if (chosenVariant != null) {
            picker.variants.indexOfFirst { it.url == chosenVariant.url }.coerceAtLeast(0)
        } else 0
        val media = picker.media
        if (media.kind == MediaKind.HLS) {
            val v = chosenVariant ?: picker.variants.firstOrNull()
            val targetUrl = v?.url ?: media.url
            val qLabel = v?.shortQuality ?: v?.resolution ?: media.resolvedQualityLabel
            val name = if (!qLabel.isNullOrBlank()) "${picker.title}_$qLabel" else picker.title
            downloadManager.startHlsDownload(
                media = media,
                variantUrl = targetUrl,
                customName = name,
                qualityLabel = qLabel,
                fallbackPageUrl = picker.pageUrl,
                playlistName = created,
                replaceTaskId = taskId,
                audioPlaylistUrl = v?.audioUrl,
                muteInExport = muteInExport,
                trimStartMs = trimStartMs,
                trimEndMs = trimEndMs,
                rotationDegrees = safeRotation
            )
        } else {
            downloadManager.startDirectDownload(
                media = media,
                customName = picker.title,
                fallbackPageUrl = picker.pageUrl,
                playlistName = created,
                replaceTaskId = taskId,
                muteInExport = muteInExport,
                trimStartMs = trimStartMs,
                trimEndMs = trimEndMs,
                rotationDegrees = safeRotation
            )
        }
        recentPlaylistAddDismissJob?.cancel()
        _recentPlaylistAdd.value = RecentPlaylistAddState(
            taskId = taskId,
            playlistName = created,
            title = picker.title,
            pickerSnapshot = picker,
            muteInExport = muteInExport,
            trimStartMs = trimStartMs,
            trimEndMs = trimEndMs,
            rotationDegrees = safeRotation,
            chosenVariantIdx = chosenIdx
        )
        recentPlaylistAddDismissJob = viewModelScope.launch {
            kotlinx.coroutines.delay(7000L)
            if (_recentPlaylistAdd.value?.taskId == taskId) {
                _recentPlaylistAdd.value = null
            }
        }
    }

    fun dismissRecentPlaylistAdd() {
        recentPlaylistAddDismissJob?.cancel()
        _recentPlaylistAdd.value = null
    }

    fun undoRecentPlaylistAdd() {
        val recent = _recentPlaylistAdd.value ?: return
        recentPlaylistAddDismissJob?.cancel()
        _recentPlaylistAdd.value = null
        downloadManager.cancelDownload(recent.taskId)
        downloadManager.removeTask(recent.taskId)
        Toast.makeText(app, "Undone: removed from \"${recent.playlistName}\"", Toast.LENGTH_SHORT).show()
    }

    fun editRecentPlaylistAdd() {
        val recent = _recentPlaylistAdd.value ?: return
        recentPlaylistAddDismissJob?.cancel()
        _recentPlaylistAdd.value = null
        downloadManager.cancelDownload(recent.taskId)
        downloadManager.removeTask(recent.taskId)
        _playlistDownloadPicker.value = recent.pickerSnapshot.copy(
            initialMuteInExport = recent.muteInExport,
            initialTrimStartMs = recent.trimStartMs,
            initialTrimEndMs = recent.trimEndMs,
            initialRotationDegrees = recent.rotationDegrees,
            initialVariantIdx = recent.chosenVariantIdx
        )
    }

    fun updateTaskExportMetadata(
        taskId: String,
        muteInExport: Boolean,
        trimStartMs: Long,
        trimEndMs: Long,
        rotationDegrees: Int = 0
    ) {
        downloadManager.updateTaskExportMetadata(taskId, muteInExport, trimStartMs, trimEndMs, rotationDegrees)
    }

    fun batchUpdateTaskExportMetadata(
        taskIds: Set<String>,
        muteInExport: Boolean? = null,
        trimStartMs: Long? = null,
        trimEndMs: Long? = null,
        rotationDegrees: Int? = null
    ) {
        val count = downloadManager.batchUpdateTaskExportMetadata(
            taskIds = taskIds,
            muteInExport = muteInExport,
            trimStartMs = trimStartMs,
            trimEndMs = trimEndMs,
            rotationDegrees = rotationDegrees
        )
        if (count > 0) {
            Toast.makeText(
                app,
                "Updated $count video${if (count == 1) "" else "s"}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun setStickyDownloadMetadata(
        pinned: Boolean,
        muteInExport: Boolean,
        trimStartMs: Long,
        trimEndMs: Long,
        rotationDegrees: Int
    ) {
        _stickyDownloadMetadata.value = if (pinned) {
            StickyDownloadMetadata(
                pinned = true,
                muteInExport = muteInExport,
                trimStartMs = trimStartMs.coerceAtLeast(0L),
                trimEndMs = trimEndMs.coerceAtLeast(0L),
                rotationDegrees = com.brow.browser.data.DownloadTask.normalizeRotationDegrees(rotationDegrees)
            )
        } else {
            StickyDownloadMetadata(pinned = false)
        }
    }

    fun syncStickyDownloadMetadataIfPinned(
        muteInExport: Boolean,
        trimStartMs: Long,
        trimEndMs: Long,
        rotationDegrees: Int
    ) {
        if (_stickyDownloadMetadata.value.pinned) {
            _stickyDownloadMetadata.value = StickyDownloadMetadata(
                pinned = true,
                muteInExport = muteInExport,
                trimStartMs = trimStartMs.coerceAtLeast(0L),
                trimEndMs = trimEndMs.coerceAtLeast(0L),
                rotationDegrees = com.brow.browser.data.DownloadTask.normalizeRotationDegrees(rotationDegrees)
            )
        }
    }

    fun updateTrimPreview(
        active: Boolean,
        trimStartMs: Long = 0L,
        trimEndMs: Long = 0L,
        muteInExport: Boolean = false,
        rotationDegrees: Int = 0,
        pageUrl: String = ""
    ) {
        geckoEngine.updateTrimPreview(
            active = active,
            trimStartMs = trimStartMs,
            trimEndMs = trimEndMs,
            muteInExport = muteInExport,
            rotationDegrees = rotationDegrees,
            pageUrl = pageUrl
        )
    }

    fun dismissPlaylistDownloadPicker() {
        _playlistDownloadPicker.value = null
        geckoEngine.updateTrimPreview(active = false)
    }

    fun createPlaylist(name: String) {
        val created = downloadManager.createPlaylist(name)
        if (created != null) {
            Toast.makeText(app, "Playlist \"$created\" created", Toast.LENGTH_SHORT).show()
        }
    }

    fun deletePlaylist(name: String) {
        downloadManager.deletePlaylist(name)
        Toast.makeText(app, "Removed playlist \"$name\"", Toast.LENGTH_SHORT).show()
    }

    fun moveTasksToPlaylist(taskIds: Set<String>, targetPlaylist: String) {
        val movedTo = downloadManager.moveTasksToPlaylist(taskIds, targetPlaylist)
        if (movedTo != null) {
            Toast.makeText(
                app,
                "Moved ${taskIds.size} video${if (taskIds.size == 1) "" else "s"} to \"$movedTo\"",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun startPlaylistExport(
        playlistName: String,
        tasks: List<DownloadTask>,
        aspectRatio: com.brow.browser.download.ExportAspectRatio,
        quality: com.brow.browser.download.ExportQuality,
        bitrateTier: com.brow.browser.download.ExportBitrateTier
    ) {
        downloadManager.startPlaylistExport(playlistName, tasks, aspectRatio, quality, bitrateTier)
        Toast.makeText(app, "Exporting \"$playlistName\" in background…", Toast.LENGTH_SHORT).show()
    }

    fun cancelPlaylistExport() = downloadManager.cancelPlaylistExport()

    fun dismissPlaylistExport() = downloadManager.dismissPlaylistExport()

    fun archiveVideo(task: DownloadTask, deleteOriginalFile: Boolean) {
        downloadManager.archiveVideo(task, deleteOriginalFile)
        val msg = if (deleteOriginalFile) {
            "Archived & removed \"${task.title}\""
        } else {
            "Archived \"${task.title}\""
        }
        Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
    }

    fun archivePlaylist(playlistName: String, deleteOriginalFiles: Boolean) {
        downloadManager.archivePlaylist(playlistName, deleteOriginalFiles)
        val msg = if (deleteOriginalFiles) {
            "Archived & removed playlist \"$playlistName\""
        } else {
            "Archived playlist \"$playlistName\""
        }
        Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
    }

    fun deleteArchivedVideo(entryId: String) = downloadManager.deleteArchivedVideo(entryId)

    fun deleteArchivedPlaylist(entryId: String) = downloadManager.deleteArchivedPlaylist(entryId)

    fun clearArchive() {
        downloadManager.clearArchive()
        Toast.makeText(app, "Archive cleared", Toast.LENGTH_SHORT).show()
    }

    fun onPopupStartedPlaying() {
        geckoEngine.pauseAllMediaWithoutMuting(deactivateSessions = false)
    }

    fun closePopupVideo(lastPositionMs: Long = 0L) {
        val current = _popupVideo.value
        _popupVideo.value = null
        if (current != null && lastPositionMs >= 0L) {
            geckoEngine.syncVideoPosition(
                positionMs = lastPositionMs,
                videoUrl = current.url,
                pageUrl = current.pageUrl
            )
        }
    }

    fun dismissDirectDownloadPicker() {
        _directDownloadPicker.value = null
    }

    fun toggleAllowBackgroundVideo(enabled: Boolean) {
        browserPrefs.edit().putBoolean("allow_background_video", enabled).apply()
        _allowBackgroundVideo.value = enabled
    }

    fun toggleDisableInfiniteScroll(disabled: Boolean) {
        browserPrefs.edit().putBoolean("disable_infinite_scroll", disabled).apply()
        _disableInfiniteScroll.value = disabled
        geckoEngine.setDisableInfiniteScroll(disabled)
        Toast.makeText(
            app,
            if (disabled) "Classic pagination enabled · Reload page to apply" else "Continuous scrolling enabled",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun reloadActiveTabAfterExtensionConfigSync() {
        if (!_showDashboard.value && !vpnManager.isBlockingTraffic()) {
            geckoEngine.clearTabSessionCache()
            viewModelScope.launch {
                kotlinx.coroutines.delay(90)
                if (!_showDashboard.value && !vpnManager.isBlockingTraffic()) {
                    getActiveSession()?.reload(GeckoSession.LOAD_FLAGS_BYPASS_CACHE)
                }
            }
        }
    }

    fun toggleDesktopMode(enabled: Boolean) {
        browserPrefs.edit().putBoolean("desktop_mode", enabled).apply()
        _desktopMode.value = enabled
        geckoEngine.setDesktopMode(enabled)
        reloadActiveTabAfterExtensionConfigSync()
        Toast.makeText(
            app,
            if (enabled) "Desktop site enabled for all sites" else "Mobile site enabled",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun normalizeDesktopDomain(raw: String): String {
        return raw.trim().lowercase()
            .removePrefix("www.")
            .removePrefix("m.")
            .removePrefix("mobile.")
    }

    fun isCurrentSiteDesktop(): Boolean {
        val active = getActiveTab() ?: return _desktopMode.value
        return geckoEngine.shouldUseDesktopForUrl(active.url)
    }

    fun toggleDesktopForCurrentSite() {
        val active = getActiveTab() ?: return
        val domain = normalizeDesktopDomain(active.siteDomain.ifBlank { BrowRepository.extractDomain(active.url) })
        if (domain.isBlank() || domain == "other") {
            toggleDesktopMode(!_desktopMode.value)
            return
        }
        val currentlyRemembered = _desktopSiteDomains.value.any { domain == it || domain.endsWith(".$it") }
        if (_desktopMode.value && !currentlyRemembered) {
            toggleDesktopMode(false)
            return
        }
        val updated = if (currentlyRemembered) {
            _desktopSiteDomains.value.filterNot { domain == it || domain.endsWith(".$it") }.toSet()
        } else {
            _desktopSiteDomains.value + domain
        }
        browserPrefs.edit().putStringSet("desktop_site_domains", updated).apply()
        _desktopSiteDomains.value = updated
        geckoEngine.setDesktopDomains(updated)
        reloadActiveTabAfterExtensionConfigSync()
        Toast.makeText(
            app,
            if (currentlyRemembered) "Mobile version restored for $domain" else "Desktop version remembered for $domain",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun removeDesktopSiteDomain(domain: String) {
        val norm = normalizeDesktopDomain(domain)
        val updated = _desktopSiteDomains.value - norm
        browserPrefs.edit().putStringSet("desktop_site_domains", updated).apply()
        _desktopSiteDomains.value = updated
        geckoEngine.setDesktopDomains(updated)
        val active = getActiveTab()
        if (active != null && !_showDashboard.value && !vpnManager.isBlockingTraffic()) {
            val activeNorm = normalizeDesktopDomain(active.siteDomain)
            if (activeNorm == norm || activeNorm.endsWith(".$norm")) {
                reloadActiveTabAfterExtensionConfigSync()
            }
        }
        Toast.makeText(app, "Removed $norm from desktop sites", Toast.LENGTH_SHORT).show()
    }

    fun clearDesktopSiteDomains() {
        browserPrefs.edit().remove("desktop_site_domains").apply()
        _desktopSiteDomains.value = emptySet()
        geckoEngine.setDesktopDomains(emptySet())
        reloadActiveTabAfterExtensionConfigSync()
        Toast.makeText(app, "Reset remembered desktop sites", Toast.LENGTH_SHORT).show()
    }

    fun toggleChromeCompatMode(enabled: Boolean) {
        browserPrefs.edit().putBoolean("chrome_compat_mode", enabled).apply()
        _chromeCompatMode.value = enabled
        geckoEngine.setChromeCompatMode(enabled)
        if (enabled) {
            _videoCompatPrompt.value = null
        }
        reloadActiveTabAfterExtensionConfigSync()
        Toast.makeText(
            app,
            if (enabled) "Chrome Video Mode enabled for all sites" else "Standard browser identity restored",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun isCurrentSiteChromeMode(): Boolean {
        val active = getActiveTab() ?: return _chromeCompatMode.value
        return geckoEngine.shouldUseChromeForUrl(active.url)
    }

    fun toggleChromeForCurrentSite() {
        val active = getActiveTab() ?: return
        val domain = normalizeDesktopDomain(active.siteDomain.ifBlank { BrowRepository.extractDomain(active.url) })
        if (domain.isBlank() || domain == "other") {
            toggleChromeCompatMode(!_chromeCompatMode.value)
            return
        }
        val currentlyRemembered = _chromeSiteDomains.value.any { domain == it || domain.endsWith(".$it") }
        if (_chromeCompatMode.value && !currentlyRemembered) {
            toggleChromeCompatMode(false)
            return
        }
        val updated = if (currentlyRemembered) {
            _chromeSiteDomains.value.filterNot { domain == it || domain.endsWith(".$it") }.toSet()
        } else {
            _chromeSiteDomains.value + domain
        }
        browserPrefs.edit().putStringSet("chrome_site_domains", updated).apply()
        _chromeSiteDomains.value = updated
        geckoEngine.setChromeDomains(updated)
        if (!currentlyRemembered) {
            _videoCompatPrompt.value = null
        }
        reloadActiveTabAfterExtensionConfigSync()
        Toast.makeText(
            app,
            if (currentlyRemembered) "Standard mode restored for $domain" else "Chrome Video Mode remembered for $domain",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun enableChromeForGatePrompt() {
        val prompt = _videoCompatPrompt.value
        _videoCompatPrompt.value = null
        videoCompatDismissJob?.cancel()
        val active = getActiveTab()
        val rawDomain = prompt?.domain?.ifBlank { null }
            ?: active?.siteDomain?.ifBlank { BrowRepository.extractDomain(active.url) }.orEmpty()
        val domain = normalizeDesktopDomain(rawDomain)
        if (domain.isBlank() || domain == "other") {
            toggleChromeCompatMode(true)
            return
        }
        val updated = _chromeSiteDomains.value + domain
        browserPrefs.edit().putStringSet("chrome_site_domains", updated).apply()
        _chromeSiteDomains.value = updated
        geckoEngine.setChromeDomains(updated)
        reloadActiveTabAfterExtensionConfigSync()
        Toast.makeText(app, "Chrome Video Mode enabled for $domain", Toast.LENGTH_SHORT).show()
    }

    fun dismissVideoCompatPrompt() {
        videoCompatDismissJob?.cancel()
        _videoCompatPrompt.value = null
    }

    fun playDetectedStreamInBuiltInPlayer() {
        val media = detectedMedia.value.firstOrNull()
        if (media == null) {
            Toast.makeText(app, "No stream detected yet — try Chrome Mode first", Toast.LENGTH_SHORT).show()
            return
        }
        _videoCompatPrompt.value = null
        val active = getActiveTab()
        geckoEngine.launchBuiltInVideoPlayer(
            tabId = active?.id,
            streamUrl = media.url,
            contentType = media.contentType,
            titleHint = active?.title.orEmpty(),
            fallbackPageUrl = media.pageUrl.ifBlank { active?.url.orEmpty() }
        )
    }

    fun playUrlInBuiltInPlayer(url: String, titleHint: String? = null) {
        val active = getActiveTab()
        geckoEngine.launchBuiltInVideoPlayer(
            tabId = active?.id,
            streamUrl = url,
            titleHint = titleHint ?: active?.title.orEmpty(),
            fallbackPageUrl = active?.url.orEmpty()
        )
    }

    fun removeChromeSiteDomain(domain: String) {
        val norm = normalizeDesktopDomain(domain)
        val updated = _chromeSiteDomains.value - norm
        browserPrefs.edit().putStringSet("chrome_site_domains", updated).apply()
        _chromeSiteDomains.value = updated
        geckoEngine.setChromeDomains(updated)
        val active = getActiveTab()
        if (active != null && !_showDashboard.value && !vpnManager.isBlockingTraffic()) {
            val activeNorm = normalizeDesktopDomain(active.siteDomain)
            if (activeNorm == norm || activeNorm.endsWith(".$norm")) {
                reloadActiveTabAfterExtensionConfigSync()
            }
        }
        Toast.makeText(app, "Removed $norm from Chrome-mode sites", Toast.LENGTH_SHORT).show()
    }

    fun clearChromeSiteDomains() {
        browserPrefs.edit().remove("chrome_site_domains").apply()
        _chromeSiteDomains.value = emptySet()
        geckoEngine.setChromeDomains(emptySet())
        if (!_showDashboard.value && !vpnManager.isBlockingTraffic()) {
            reloadActiveTabAfterExtensionConfigSync()
        }
        Toast.makeText(app, "Reset remembered Chrome-mode sites", Toast.LENGTH_SHORT).show()
    }

    private fun ensureGeckoPlaybackControllerRegistered() {
        if (com.brow.browser.media.MediaPlaybackController.geckoControl == null) {
            com.brow.browser.media.MediaPlaybackController.geckoControl =
                object : com.brow.browser.media.BackgroundPlaybackControl {
                    private fun playingTab() =
                        _tabs.value.firstOrNull { it.isPlayingAudio }
                            ?: _tabs.value.firstOrNull { it.id == _activeTabId.value }

                    override val title: String
                        get() = playingTab()?.title?.takeIf { it.isNotBlank() } ?: "Playing video"

                    override val subtitle: String
                        get() {
                            val domain = playingTab()?.siteDomain?.takeIf { it.isNotBlank() }
                            return if (domain != null) "$domain · Swipe away to stop" else "Playing in background · Swipe away to stop"
                        }

                    override val isPlaying: Boolean
                        get() = _tabs.value.any { it.isPlayingAudio }

                    override fun play() {
                        geckoEngine.resumeActiveMediaSession(_activeTabId.value)
                    }

                    override fun pause() {
                        geckoEngine.pauseAllMediaWithoutMuting(deactivateSessions = false)
                    }

                    override fun stop() {
                        geckoEngine.stopAllMediaPlayback()
                        _tabs.update { list -> list.map { it.copy(isPlayingAudio = false) } }
                    }
                }
        }
    }

    fun suppressNextForegroundEnforce() {
        suppressNextForegroundEnforce = true
    }

    fun toggleStartupEnforcedSetting(key: String, enforceOnOpen: Boolean) {
        val updated = if (enforceOnOpen) {
            _startupEnforcedSettings.value + key
        } else {
            _startupEnforcedSettings.value - key
        }
        _startupEnforcedSettings.value = updated
        browserPrefs.edit().putStringSet("startup_enforced_settings", updated).apply()
        if (enforceOnOpen) {
            applySingleStartupEnforcedSetting(key)
        }
    }

    fun applyStartupEnforcedSettings() {
        val keys = _startupEnforcedSettings.value
        if (keys.isEmpty()) return
        keys.forEach { applySingleStartupEnforcedSetting(it) }
    }

    private fun applySingleStartupEnforcedSetting(key: String) {
        when (key) {
            STARTUP_SAFE_BROWSING -> {
                if (!safeBrowsingManager.state.value.enabled) {
                    safeBrowsingManager.setEnabled(true)
                }
            }
            STARTUP_KILL_SWITCH -> {
                if (!vpnManager.state.value.killSwitchEnabled) {
                    toggleKillSwitch(true)
                }
            }
            STARTUP_AD_BLOCK -> {
                if (!_adBlockEnabled.value) {
                    toggleAdBlock(true)
                }
            }
            STARTUP_BLOCK_POPUPS -> {
                if (!adBlockRuleStore.blockPopups.value) {
                    toggleBlockPopups(true)
                }
            }
            STARTUP_DISABLE_INFINITE_SCROLL -> {
                if (!_disableInfiniteScroll.value) {
                    toggleDisableInfiniteScroll(true)
                }
            }
            STARTUP_CHROME_COMPAT -> {
                if (!_chromeCompatMode.value) {
                    toggleChromeCompatMode(true)
                }
            }
        }
    }

    fun onAppBackgrounded() {
        ensureGeckoPlaybackControllerRegistered()
        _isAppInBackground.value = true
        wasAppBackgroundedSinceLastForeground = true
        if (safeBrowsingState.value.isLocked) {
            geckoEngine.pauseAndMuteAllMedia()
            com.brow.browser.media.MediaPlaybackController.stopAllPlayback(app)
            return
        }
        if (!_allowBackgroundVideo.value) {
            geckoEngine.pauseAllMediaWithoutMuting(deactivateSessions = true)
            com.brow.browser.media.MediaPlaybackController.stopAllPlayback(app)
        } else {
            com.brow.browser.media.MediaPlaybackController.onAppBackgrounded(app)
        }
    }

    fun onAppForegrounded() {
        ensureGeckoPlaybackControllerRegistered()
        _isAppInBackground.value = false
        if (wasAppBackgroundedSinceLastForeground) {
            wasAppBackgroundedSinceLastForeground = false
            if (suppressNextForegroundEnforce) {
                suppressNextForegroundEnforce = false
            } else {
                applyStartupEnforcedSettings()
            }
        }
        com.brow.browser.media.MediaPlaybackController.onAppForegrounded(app)
        if (!safeBrowsingState.value.isLocked) {
            geckoEngine.resumeActiveSession(_activeTabId.value)
        } else {
            geckoEngine.pauseAndMuteAllMedia()
        }
    }

    fun openBlockedPopupOnce() {
        val event = _lastBlockedPopup.value ?: return
        _lastBlockedPopup.value = null
        popupDismissJob?.cancel()
        openUrlInNewTab(event.popupUrl)
    }

    fun allowPopupsForBlockedSource() {
        val event = _lastBlockedPopup.value ?: return
        _lastBlockedPopup.value = null
        popupDismissJob?.cancel()
        if (event.sourceDomain.isNotBlank()) {
            adBlockRuleStore.allowPopupOrigin(event.sourceDomain)
            Toast.makeText(app, "Popups allowed for ${event.sourceDomain}", Toast.LENGTH_SHORT).show()
        }
        openUrlInNewTab(event.popupUrl)
    }

    fun dismissBlockedPopup() {
        _lastBlockedPopup.value = null
        popupDismissJob?.cancel()
    }

    fun clearAllowedPopupOrigins() {
        adBlockRuleStore.clearAllowedPopupOrigins()
        Toast.makeText(app, "Reset allowed popup sites", Toast.LENGTH_SHORT).show()
    }

    fun removeAllowedPopupOrigin(domain: String) {
        adBlockRuleStore.removeAllowedPopupOrigin(domain)
        Toast.makeText(app, "Removed $domain from allowed popup sites", Toast.LENGTH_SHORT).show()
    }

    fun allowBlockedPopupEvent(event: BlockedPopupEvent) {
        if (event.popupDomain.isNotBlank() && adBlockRuleStore.isUrlBlocked("https://${event.popupDomain}")) {
            adBlockRuleStore.removeBlockedDomain(event.popupDomain)
            geckoEngine.syncCustomBlockedDomains()
        }
        if (event.sourceDomain.isNotBlank()) {
            adBlockRuleStore.allowPopupOrigin(event.sourceDomain)
            Toast.makeText(app, "Popups allowed for ${event.sourceDomain}", Toast.LENGTH_SHORT).show()
        } else if (event.popupDomain.isNotBlank()) {
            Toast.makeText(app, "Unblocked ${event.popupDomain}", Toast.LENGTH_SHORT).show()
        }
        adBlockRuleStore.removeBlockedPopup(event)
    }

    fun removeBlockedPopupEvent(event: BlockedPopupEvent) {
        adBlockRuleStore.removeBlockedPopup(event)
    }

    fun clearBlockedPopups() {
        adBlockRuleStore.clearBlockedPopups()
        Toast.makeText(app, "Cleared blocked popups list", Toast.LENGTH_SHORT).show()
    }

    fun getActiveTab(): TabItem? {
        val id = _activeTabId.value ?: return null
        return _tabs.value.find { it.id == id }
    }

    fun getSession(tabId: String): GeckoSession? = geckoEngine.getSession(tabId)

    fun getActiveSession(): GeckoSession? {
        val id = _activeTabId.value ?: return null
        return geckoEngine.getSession(id)
    }

    fun showHomeDashboard() {
        if (_isFullscreen.value) {
            getActiveSession()?.exitFullScreen()
            geckoEngine.exitPageFullscreen()
            clearFullscreenState()
        }
        if (!_allowBackgroundVideo.value) {
            geckoEngine.pauseAllMediaWithoutMuting(deactivateSessions = false)
        }
        _showDashboard.value = true
    }

    fun toggleAdBlock(enabled: Boolean) {
        _adBlockEnabled.value = enabled
        browserPrefs.edit().putBoolean("ad_block_enabled", enabled).apply()
        val vpn = vpnState.value
        geckoEngine.updateExtensionConfig(
            adBlock = enabled,
            killSwitch = vpn.killSwitchEnabled,
            vpnUp = vpn.status == VpnStatus.CONNECTED
        )
    }

    fun toggleUblock(enabled: Boolean) {
        geckoEngine.setAddonEnabled(com.brow.browser.engine.GeckoEngineManager.UBLOCK_ID, enabled)
    }

    fun toggleAdguard(enabled: Boolean) {
        geckoEngine.setAddonEnabled(com.brow.browser.engine.GeckoEngineManager.ADGUARD_ID, enabled)
    }

    fun toggleBlockPopups(enabled: Boolean) {
        adBlockRuleStore.setBlockPopups(enabled)
    }

    fun removeLearnedAdDomain(domain: String) {
        adBlockRuleStore.removeBlockedDomain(domain)
        geckoEngine.syncCustomBlockedDomains()
        Toast.makeText(app, "Unblocked $domain", Toast.LENGTH_SHORT).show()
    }

    fun clearLearnedAdDomains() {
        adBlockRuleStore.clearAll()
        geckoEngine.syncCustomBlockedDomains()
        Toast.makeText(app, "Reset custom blocked domains", Toast.LENGTH_SHORT).show()
    }

    fun markActiveTabAsAd() {
        val active = getActiveTab() ?: return
        val domainsToBlock = buildList {
            if (active.siteDomain.isNotBlank()) add(active.siteDomain)
            val initDomain = BrowRepository.extractDomain(active.initialUrl)
            if (initDomain.isNotBlank()) add(initDomain)
        }
        val added = adBlockRuleStore.addBlockedDomains(domainsToBlock)
        geckoEngine.syncCustomBlockedDomains()
        closeTab(active.id)
        val summary = if (added.isNotEmpty()) added.joinToString(", ") else active.siteDomain
        Toast.makeText(app, "Domain blocked: $summary", Toast.LENGTH_LONG).show()
    }

    fun toggleKillSwitch(enabled: Boolean) {
        vpnManager.setKillSwitchEnabled(enabled)
        if (!enabled) {
            val waiting = _pendingBlockedUrl.value
            _pendingBlockedUrl.value = null
            if (waiting != null) openUrlInActiveOrNewTab(waiting)
        }
    }

    fun openUrlInNewTab(rawInput: String) {
        openUrlInNewTabInternal(rawInput)
    }

    private fun openUrlInNewTabInternal(rawInput: String): String? {
        val url = BrowRepository.normalizeUrl(rawInput)
        if (vpnManager.isBlockingTraffic()) {
            _pendingBlockedUrl.value = url
            _showDashboard.value = false
            return null
        }
        val parentId = if (!_showDashboard.value) _activeTabId.value else null
        val tabId = UUID.randomUUID().toString()
        if (parentId != null) {
            tabParentMap[tabId] = parentId
        }
        val domain = BrowRepository.extractDomain(url)
        val tab = TabItem(id = tabId, url = url, title = domain, siteDomain = domain, isLoading = true)
        _tabs.update { it + tab }
        _activeTabId.value = tabId
        _showDashboard.value = false
        val session = ensureSession(tabId, initialUrl = url)
        session.loadUri(url)
        return tabId
    }

    /**
     * Tapping a Shortcut tile starts buffering its default link live behind the Shortcut slider.
     * - Dismissing the slider lands immediately on the buffered default link.
     * - Picking another saved link closes the speculative default tab and opens the chosen link.
     */
    fun openShortcutWithSlider(site: SavedSiteEntity) {
        val createdTabId = openUrlInNewTabInternal(site.homepageUrl)
        _speculativeDefaultTabId.value = createdTabId
        _shortcutSliderSiteId.value = site.id
    }

    fun dismissShortcutSlider() {
        _shortcutSliderSiteId.value = null
        _speculativeDefaultTabId.value = null
    }

    fun openLinkFromShortcutSlider(url: String) {
        _shortcutSliderSiteId.value = null
        val defaultTabId = _speculativeDefaultTabId.value
        _speculativeDefaultTabId.value = null
        openUrlInNewTabInternal(url)
        if (defaultTabId != null) {
            closeTab(defaultTabId)
        }
    }

    fun selectTabFromShortcutSlider(tabId: String) {
        _shortcutSliderSiteId.value = null
        val defaultTabId = _speculativeDefaultTabId.value
        _speculativeDefaultTabId.value = null
        selectTab(tabId)
        if (defaultTabId != null && defaultTabId != tabId) {
            closeTab(defaultTabId)
        }
    }

    private fun createPopupSession(parentTabId: String, uri: String): GeckoSession? {
        val isHttp = uri.startsWith("http://") || uri.startsWith("https://")
        if (isHttp && vpnManager.isBlockingTraffic()) {
            _pendingBlockedUrl.value = uri
            _showDashboard.value = false
            return null
        }
        val tabId = UUID.randomUUID().toString()
        tabParentMap[tabId] = parentTabId
        val cleanUrl = if (isHttp) uri else ""
        val domain = if (isHttp) BrowRepository.extractDomain(uri) else "Sign In"
        val tab = TabItem(
            id = tabId,
            url = cleanUrl,
            initialUrl = cleanUrl,
            title = domain,
            siteDomain = domain,
            isLoading = true
        )
        _tabs.update { it + tab }
        _activeTabId.value = tabId
        _showDashboard.value = false
        // Do NOT open or call loadUri here — GeckoView requires an unopened GeckoSession from onNewSession
        // and opens/loads it internally while preserving window.opener for Google Sign-In / OAuth!
        return ensureSession(tabId, openImmediately = false, initialUrl = cleanUrl.ifBlank { null })
    }

    fun openShortcutEditorForCurrentPage() {
        val active = getActiveTab() ?: return
        if (active.url.isBlank()) return
        val normalized = BrowRepository.normalizeUrl(active.url)
        val domain = BrowRepository.extractDomain(normalized)
        viewModelScope.launch {
            val existing = sitesWithLinks.value.firstOrNull { it.site.domain == domain }?.site
            val site = existing ?: repo.addSiteOnly(normalized, "")
            _speculativeDefaultTabId.value = null
            _shortcutSliderSiteId.value = site.id
        }
    }

    fun setCurrentPageAsShortcutDefault(site: SavedSiteEntity) {
        val active = getActiveTab() ?: return
        if (active.url.isBlank()) return
        viewModelScope.launch {
            repo.updateSite(site, site.displayName, active.url)
            Toast.makeText(app, "Default link updated", Toast.LENGTH_SHORT).show()
        }
    }

    fun openUrlInBackgroundTab(rawInput: String) {
        val url = BrowRepository.normalizeUrl(rawInput)
        if (vpnManager.isBlockingTraffic()) {
            _pendingBlockedUrl.value = url
            Toast.makeText(app, "Connect Private Connection to load page", Toast.LENGTH_SHORT).show()
            return
        }
        val tabId = UUID.randomUUID().toString()
        val domain = BrowRepository.extractDomain(url)
        val tab = TabItem(id = tabId, url = url, title = domain, siteDomain = domain, isLoading = true)
        _tabs.update { it + tab }
        val session = ensureSession(tabId, initialUrl = url)
        session.loadUri(url)
        Toast.makeText(app, "Opened in background · $domain", Toast.LENGTH_SHORT).show()
    }

    fun dismissContextMenu() {
        _contextMenuData.value = null
    }

    fun openUrlInActiveOrNewTab(rawInput: String) {
        val url = BrowRepository.normalizeUrl(rawInput)
        if (vpnManager.isBlockingTraffic()) {
            _pendingBlockedUrl.value = url
            _showDashboard.value = false
            return
        }
        val currentId = _activeTabId.value
        if (currentId == null || _showDashboard.value) {
            openUrlInNewTab(url)
        } else {
            val domain = BrowRepository.extractDomain(url)
            _tabs.update { list ->
                list.map { if (it.id == currentId) it.copy(url = url, siteDomain = domain, loadError = null) else it }
            }
            val session = ensureSession(currentId, initialUrl = url)
            if (!geckoEngine.recoverSessionIfNeeded(currentId, url)) {
                session.stop()
                session.loadUri(url)
            }
        }
    }

    fun selectTab(tabId: String) {
        if (_isFullscreen.value) {
            getActiveSession()?.exitFullScreen()
            geckoEngine.exitPageFullscreen()
            clearFullscreenState()
        }
        if (!_allowBackgroundVideo.value && _activeTabId.value != null && _activeTabId.value != tabId) {
            geckoEngine.pauseAllMediaWithoutMuting(deactivateSessions = false)
        }
        val tab = _tabs.value.find { it.id == tabId } ?: return
        _activeTabId.value = tabId
        _showDashboard.value = false
        // Lazily hydrate restored tabs or revive background-killed sessions on selection
        if (geckoEngine.getSession(tabId) == null && tab.url.isNotBlank()) {
            if (vpnManager.isBlockingTraffic()) {
                _pendingBlockedUrl.value = tab.url
            } else {
                ensureSession(tabId, initialUrl = tab.url).loadUri(tab.url)
            }
        } else if (!vpnManager.isBlockingTraffic()) {
            geckoEngine.recoverSessionIfNeeded(tabId, tab.url)
        }
    }

    fun closeTab(tabId: String) {
        if (_activeTabId.value == tabId && _isFullscreen.value) {
            clearFullscreenState()
        }
        val parentId = tabParentMap.remove(tabId)
        geckoEngine.closeSession(tabId)
        _tabs.update { list -> list.filterNot { it.id == tabId } }
        if (_activeTabId.value == tabId) {
            val remaining = _tabs.value
            if (remaining.isEmpty()) {
                _activeTabId.value = null
                _showDashboard.value = true
            } else {
                val nextId = if (parentId != null && remaining.any { it.id == parentId }) {
                    parentId
                } else {
                    remaining.last().id
                }
                if (_showDashboard.value) {
                    _activeTabId.value = nextId
                } else {
                    selectTab(nextId)
                }
            }
        }
    }

    fun closeAllTabsForSite(domain: String) {
        val toClose = _tabs.value.filter { it.siteDomain == domain }.map { it.id }.toSet()
        if (_activeTabId.value in toClose && _isFullscreen.value) {
            clearFullscreenState()
        }
        toClose.forEach {
            tabParentMap.remove(it)
            geckoEngine.closeSession(it)
        }
        tabParentMap.entries.removeAll { it.value in toClose }
        _tabs.update { list -> list.filterNot { it.siteDomain == domain } }
        if (_activeTabId.value in toClose) {
            val remaining = _tabs.value
            if (remaining.isEmpty()) {
                _activeTabId.value = null
                _showDashboard.value = true
            } else if (_showDashboard.value) {
                _activeTabId.value = remaining.last().id
            } else {
                selectTab(remaining.last().id)
            }
        }
    }

    fun goBack(): Boolean {
        if (safeBrowsingState.value.isLocked) return false
        if (_isFullscreen.value) {
            getActiveSession()?.exitFullScreen()
            geckoEngine.exitPageFullscreen()
            clearFullscreenState()
            return true
        }
        if (_showDashboard.value) return false
        val active = getActiveTab() ?: return false
        if (active.canGoBack) {
            getActiveSession()?.goBack()
            return true
        }
        // If this tab was opened from another tab, return to the parent tab cleanly
        val parentId = tabParentMap.remove(active.id)
        if (parentId != null && _tabs.value.any { it.id == parentId }) {
            selectTab(parentId)
            return true
        }
        _showDashboard.value = true
        return true
    }

    fun goForward() {
        getActiveSession()?.goForward()
    }

    fun stopLoading() {
        getActiveSession()?.stop()
        val activeId = _activeTabId.value ?: return
        _tabs.update { list ->
            list.map { if (it.id == activeId) it.copy(isLoading = false, progress = 100) else it }
        }
    }

    fun disconnectVpn() {
        vpnManager.disconnect()
    }

    fun setSafeBrowsingEnabled(enabled: Boolean) {
        safeBrowsingManager.setEnabled(enabled)
    }

    fun selectSafeBrowsingDevice(device: com.brow.browser.safebrowsing.PairedBtDevice) {
        safeBrowsingManager.selectTargetDevice(device)
    }

    fun refreshSafeBrowsingState() {
        safeBrowsingManager.refreshConnectionState()
    }

    fun isVideoFileOrStreamUrl(url: String): Boolean =
        geckoEngine.isVideoFileOrStreamUrl(url)

    fun reload() {
        val active = getActiveTab() ?: return
        if (vpnManager.isBlockingTraffic()) {
            _pendingBlockedUrl.value = active.url
            return
        }
        _tabs.update { list ->
            list.map { if (it.id == active.id) it.copy(loadError = null, isLoading = true) else it }
        }
        val session = ensureSession(active.id, initialUrl = active.url)
        if (!geckoEngine.recoverSessionIfNeeded(active.id, active.url)) {
            session.stop()
            session.loadUri(active.url)
        }
    }

    private fun currentBestVideoThumbnail(): String? {
        return geckoEngine.detectedMedia.value.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl
            ?: geckoEngine.latestPageThumbnail.value
    }

    fun toggleSaveCurrentPage() {
        val active = getActiveTab() ?: return
        if (active.url.isBlank()) return
        val normalized = BrowRepository.normalizeUrl(active.url)
        val thumb = currentBestVideoThumbnail()
        viewModelScope.launch {
            val existing = sitesWithLinks.value
                .flatMap { it.links }
                .firstOrNull { it.url == normalized || it.url == active.url }
            if (existing != null) {
                repo.deleteLink(existing)
                Toast.makeText(app, "Removed from ${active.siteDomain}", Toast.LENGTH_SHORT).show()
            } else {
                openSaveToListPromptInternal(active.url, active.title, thumb)
            }
        }
    }

    fun promptSaveUrlToList(url: String, title: String) {
        if (url.isBlank()) return
        val thumb = if (getActiveTab()?.url == url) currentBestVideoThumbnail() else null
        viewModelScope.launch {
            openSaveToListPromptInternal(url, title, thumb)
        }
    }

    private suspend fun openSaveToListPromptInternal(url: String, title: String, thumbnailUrl: String?) {
        val normalized = BrowRepository.normalizeUrl(url)
        val domain = BrowRepository.extractDomain(normalized)
        val existingGroup = sitesWithLinks.value.firstOrNull { it.site.domain == domain }
        val site = existingGroup?.site ?: repo.addSiteOnly(normalized, "")
        val lists = existingGroup?.lists?.takeIf { it.isNotEmpty() } ?: repo.getListsForSite(site.id)
        _saveToListPrompt.value = SaveToListPromptState(
            url = url,
            title = title.ifBlank { domain },
            thumbnailUrl = thumbnailUrl,
            site = site,
            lists = lists
        )
    }

    fun confirmSaveToList(listId: Long?) {
        val prompt = _saveToListPrompt.value ?: return
        _saveToListPrompt.value = null
        viewModelScope.launch {
            repo.saveLinkForUrl(
                url = prompt.url,
                title = prompt.title,
                listId = listId,
                thumbnailUrl = prompt.thumbnailUrl
            )
            val listName = prompt.lists.firstOrNull { it.id == listId }?.name ?: prompt.site.displayName
            Toast.makeText(app, "Saved to $listName", Toast.LENGTH_SHORT).show()
        }
    }

    fun createListAndSavePrompt(newListName: String) {
        val prompt = _saveToListPrompt.value ?: return
        _saveToListPrompt.value = null
        viewModelScope.launch {
            val created = repo.createList(prompt.site.id, newListName)
            repo.saveLinkForUrl(
                url = prompt.url,
                title = prompt.title,
                listId = created.id,
                thumbnailUrl = prompt.thumbnailUrl
            )
            Toast.makeText(app, "Saved to ${created.name}", Toast.LENGTH_SHORT).show()
        }
    }

    fun dismissSaveToListPrompt() {
        _saveToListPrompt.value = null
    }

    fun triggerDebugSite() {
        if (_showDashboard.value || getActiveTab() == null) {
            Toast.makeText(app, "Open a web page first to debug it", Toast.LENGTH_SHORT).show()
            return
        }
        geckoEngine.requestDebugSiteSnapshot()
    }

    fun copyUrlToClipboard(url: String) {
        if (url.isBlank()) return
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("URL", url))
        Toast.makeText(app, "Link copied", Toast.LENGTH_SHORT).show()
    }

    fun readClipboardText(): String? {
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        return cm.primaryClip?.getItemAt(0)?.coerceToText(app)?.toString()?.trim()?.takeIf { it.isNotBlank() }
    }

    fun shareUrl(url: String) {
        if (url.isBlank()) return
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
        }
        val chooser = Intent.createChooser(send, "Share link").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        app.startActivity(chooser)
    }

    fun addSiteManually(url: String, displayName: String) {
        if (url.isBlank()) return
        viewModelScope.launch {
            repo.addSiteOnly(url, displayName)
        }
    }

    fun updateShortcut(site: SavedSiteEntity, newName: String, newUrl: String) {
        viewModelScope.launch {
            repo.updateSite(site, newName, newUrl)
        }
    }

    fun reorderShortcuts(ordered: List<SavedSiteEntity>) {
        viewModelScope.launch {
            repo.reorderSites(ordered)
        }
    }

    fun addLinkManually(url: String, title: String, listId: Long? = null) {
        if (url.isBlank()) return
        val thumb = if (getActiveTab()?.url == url) currentBestVideoThumbnail() else null
        viewModelScope.launch {
            repo.saveLinkForUrl(url, title, listId = listId, thumbnailUrl = thumb)
        }
    }

    fun updateSavedLink(link: SavedLinkEntity, newTitle: String, newListId: Long?) {
        viewModelScope.launch {
            repo.updateLink(link, newTitle, newListId)
        }
    }

    fun clearSavedLinkThumbnail(link: SavedLinkEntity) {
        viewModelScope.launch {
            repo.clearLinkThumbnail(link)
            Toast.makeText(app, "Thumbnail reset · Open link to refresh", Toast.LENGTH_SHORT).show()
        }
    }

    fun createShortcutList(siteId: Long, name: String) {
        viewModelScope.launch {
            repo.createList(siteId, name)
        }
    }

    fun renameShortcutList(list: com.brow.browser.data.ShortcutListEntity, newName: String) {
        viewModelScope.launch {
            repo.renameList(list, newName)
        }
    }

    fun reorderShortcutLists(ordered: List<com.brow.browser.data.ShortcutListEntity>) {
        viewModelScope.launch {
            repo.reorderLists(ordered)
        }
    }

    fun deleteShortcutList(list: com.brow.browser.data.ShortcutListEntity) {
        viewModelScope.launch {
            repo.deleteList(list)
        }
    }

    fun deleteSite(site: SavedSiteEntity) {
        viewModelScope.launch { repo.deleteSite(site) }
    }

    fun deleteLink(link: SavedLinkEntity) {
        viewModelScope.launch { repo.deleteLink(link) }
    }

    fun inspectHls(media: DetectedMedia) {
        viewModelScope.launch {
            val pageUrl = getActiveTab()?.url ?: ""
            val res = downloadManager.inspectHlsVariants(media, fallbackPageUrl = pageUrl)
            res.onSuccess { variants ->
                _hlsVariantsMap.update { it + (media.id to variants) }
            }.onFailure { err ->
                Toast.makeText(app, "Could not load stream qualities: ${err.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun downloadDirect(media: DetectedMedia) {
        val active = getActiveTab()
        downloadManager.startDirectDownload(
            media = media,
            customName = active?.title ?: "",
            fallbackPageUrl = active?.url ?: ""
        )
        val q = media.resolvedQualityLabel
        Toast.makeText(app, if (!q.isNullOrBlank()) "Saving $q video…" else "Saving video…", Toast.LENGTH_SHORT).show()
    }

    fun downloadHls(media: DetectedMedia, variantUrl: String, label: String = "", audioUrl: String? = null) {
        val active = getActiveTab()
        val baseTitle = active?.title?.ifBlank { "hls_video" } ?: "hls_video"
        val cleanLabel = label.trim().takeIf { it.isNotBlank() && !it.equals("hls", ignoreCase = true) }
        val name = if (cleanLabel != null) "${baseTitle}_$cleanLabel" else baseTitle
        downloadManager.startHlsDownload(
            media = media,
            variantUrl = variantUrl,
            customName = name,
            qualityLabel = cleanLabel,
            fallbackPageUrl = active?.url ?: "",
            audioPlaylistUrl = audioUrl
        )
        Toast.makeText(app, if (cleanLabel != null) "Saving $cleanLabel stream…" else "Saving stream…", Toast.LENGTH_SHORT).show()
    }

    fun retryDownload(task: DownloadTask) = downloadManager.retryTask(task)
    fun cancelDownload(taskId: String) = downloadManager.cancelDownload(taskId)
    fun removeDownload(taskId: String) = downloadManager.removeTask(taskId)
    fun clearFailedDownloads() = downloadManager.clearFailed()
    fun clearCompletedDownloads() = downloadManager.clearCompleted()
    fun openDownloadedVideo(task: DownloadTask) = downloadManager.openDownloadedVideo(task)
    fun dismissDownloadIssue() = downloadManager.dismissDownloadIssue()
    fun redownloadIssueTasks(tasks: List<DownloadTask>) = downloadManager.redownloadIssueTasks(tasks)

    fun checkForUpdates(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) _otaStatusMessage.value = "Checking for updates…"
            val res = otaUpdater.checkForUpdate()
            res.onSuccess { info ->
                _updateInfo.value = info
                if (!silent) {
                    _otaStatusMessage.value = if (info.isUpdateAvailable) {
                        "Version ${info.latestVersionName} is available"
                    } else {
                        "Brow is up to date"
                    }
                }
            }.onFailure { err ->
                if (!silent) {
                    _otaStatusMessage.value = "Could not check for updates: ${err.message}"
                }
            }
        }
    }

    fun downloadAndInstallUpdate() {
        if (otaDownloadJob?.isActive == true || _otaProgress.value != null) return
        val info = _updateInfo.value ?: return
        if (info.apkDownloadUrl.isBlank()) return
        otaDownloadJob = viewModelScope.launch {
            try {
                _otaProgress.value = 0f
                _otaStatusMessage.value = "Preparing ${info.latestVersionName}…"
                val res = otaUpdater.downloadOrPatchUpdate(
                    info = info,
                    onStatus = { status -> _otaStatusMessage.value = status },
                    onProgress = { p -> _otaProgress.value = p }
                )
                res.onSuccess { file ->
                    _otaStatusMessage.value = "Opening installer…"
                    otaUpdater.installApk(file)
                }.onFailure { err ->
                    _otaStatusMessage.value = "Update failed: ${err.message}"
                }
            } finally {
                _otaProgress.value = null
            }
        }
    }

    private fun persistTabsState(tabList: List<TabItem>, activeId: String?, dashboard: Boolean) {
        try {
            val arr = org.json.JSONArray()
            tabList.forEach { tab ->
                if (tab.url.isNotBlank()) {
                    arr.put(
                        org.json.JSONObject().apply {
                            put("id", tab.id)
                            put("url", tab.url)
                            put("initialUrl", tab.initialUrl)
                            put("title", tab.title)
                            put("siteDomain", tab.siteDomain)
                        }
                    )
                }
            }
            val root = org.json.JSONObject().apply {
                put("activeTabId", activeId ?: "")
                put("showDashboard", dashboard)
                put("tabs", arr)
            }
            browserPrefs.edit().putString("persisted_tabs_v1", root.toString()).apply()
        } catch (_: Exception) {
        }
    }

    private fun restorePersistedTabs() {
        try {
            val raw = browserPrefs.getString("persisted_tabs_v1", null) ?: return
            val root = org.json.JSONObject(raw)
            val arr = root.optJSONArray("tabs") ?: return
            val restored = mutableListOf<TabItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() }
                val url = obj.optString("url", "")
                if (url.isBlank()) continue
                val initialUrl = obj.optString("initialUrl", url).ifBlank { url }
                val domain = obj.optString("siteDomain", "").ifBlank { BrowRepository.extractDomain(url) }
                val title = obj.optString("title", domain).ifBlank { domain }
                restored.add(
                    TabItem(
                        id = id,
                        url = url,
                        initialUrl = initialUrl,
                        title = title,
                        siteDomain = domain
                    )
                )
            }
            if (restored.isNotEmpty()) {
                _tabs.value = restored
                val savedActive = root.optString("activeTabId", "").takeIf { id -> restored.any { it.id == id } }
                _activeTabId.value = savedActive ?: restored.last().id
                val wasDashboard = root.optBoolean("showDashboard", true)
                _showDashboard.value = wasDashboard
                if (!wasDashboard) {
                    val active = restored.firstOrNull { it.id == _activeTabId.value }
                    if (active != null) {
                        if (vpnManager.isBlockingTraffic()) {
                            _pendingBlockedUrl.value = active.url
                        } else {
                            ensureSession(active.id, initialUrl = active.url).loadUri(active.url)
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun ensureSession(
        tabId: String,
        openImmediately: Boolean = true,
        initialUrl: String? = null
    ): GeckoSession {
        return geckoEngine.getOrCreateSession(
            tabId = tabId,
            openImmediately = openImmediately,
            initialUrl = initialUrl,
            onLocationChange = { newUrl ->
                val newDomain = BrowRepository.extractDomain(newUrl)
                _tabs.update { list ->
                    list.map {
                        if (it.id == tabId) it.copy(url = newUrl, siteDomain = newDomain, loadError = null) else it
                    }
                }
            },
            onTitleChange = { newTitle ->
                _tabs.update { list ->
                    list.map { if (it.id == tabId) it.copy(title = newTitle) else it }
                }
            },
            onProgressChange = { progress ->
                _tabs.update { list ->
                    list.map { if (it.id == tabId) it.copy(progress = progress) else it }
                }
            },
            onLoadingChange = { loading ->
                _tabs.update { list ->
                    list.map {
                        if (it.id == tabId) it.copy(isLoading = loading, loadError = if (loading) null else it.loadError)
                        else it
                    }
                }
            },
            onCanGoBackChange = { canBack ->
                _tabs.update { list ->
                    list.map { if (it.id == tabId) it.copy(canGoBack = canBack) else it }
                }
            },
            onCanGoForwardChange = { canFwd ->
                _tabs.update { list ->
                    list.map { if (it.id == tabId) it.copy(canGoForward = canFwd) else it }
                }
            },
            onCreatePopupSession = { uri ->
                createPopupSession(parentTabId = tabId, uri = uri)
            },
            onCloseRequest = {
                closeTab(tabId)
            },
            onAudioPlayingChange = { playing ->
                ensureGeckoPlaybackControllerRegistered()
                _tabs.update { list ->
                    list.map { if (it.id == tabId) it.copy(isPlayingAudio = playing) else it }
                }
                com.brow.browser.media.MediaPlaybackController.syncNotification(app)
            },
            onLoadError = { _, errMsg ->
                _tabs.update { list ->
                    list.map { if (it.id == tabId) it.copy(isLoading = false, loadError = errMsg) else it }
                }
            },
            onContextMenu = { linkUrl, srcUrl, title ->
                _contextMenuData.value = LinkContextMenuData(
                    linkUrl = linkUrl,
                    srcUrl = srcUrl,
                    title = title ?: getActiveTab()?.title,
                    isBlankPageMenu = linkUrl == null && srcUrl == null
                )
            },
            onFullScreenChange = { fullScreen ->
                if (_activeTabId.value == tabId) {
                    _nativeFullscreen = fullScreen
                    if (!fullScreen) {
                        // Exiting native DOM fullscreen must always restore the browser top bar cleanly
                        _cssFullscreen = false
                    }
                    _isFullscreen.value = fullScreen
                }
            }
        )
    }

    // ── Local Wi-Fi Auto-Sync ───────────────────────────────────────────────

    fun toggleWifiSync(enabled: Boolean) {
        wifiSyncManager.setEnabled(enabled)
    }

    fun startWifiPairing() {
        val code = wifiSyncManager.startPairingMode()
        Toast.makeText(app, "Pairing code: $code", Toast.LENGTH_SHORT).show()
    }

    fun cancelWifiPairing() {
        wifiSyncManager.cancelPairingMode()
    }

    fun pairWifiPeer(host: String, port: Int, code: String) {
        wifiSyncManager.pairWithPeer(host, port, code) { _, message ->
            viewModelScope.launch {
                Toast.makeText(app, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun syncWifiNow(deviceId: String? = null) {
        wifiSyncManager.syncNow(deviceId)
    }

    fun unpairWifiDevice(deviceId: String) {
        wifiSyncManager.unpairDevice(deviceId)
        Toast.makeText(app, "Device unpaired", Toast.LENGTH_SHORT).show()
    }

    fun refreshWifiSyncMetrics() {
        wifiSyncManager.refreshMetrics()
    }

    private fun buildLocalSyncPayload(): org.json.JSONObject {
        val root = org.json.JSONObject()

        // 1. Shortcuts, custom lists & saved links
        val sitesArr = org.json.JSONArray()
        sitesWithLinks.value.forEach { swl ->
            val listNameById = swl.lists.associate { it.id to it.name }
            val listNamesArr = org.json.JSONArray()
            swl.lists.forEach { listNamesArr.put(it.name) }

            val linksArr = org.json.JSONArray()
            swl.links.forEach { link ->
                linksArr.put(
                    org.json.JSONObject().apply {
                        put("url", link.url)
                        put("title", link.title)
                        put("listName", link.listId?.let { listNameById[it] } ?: "")
                        put("thumbnailUrl", link.thumbnailUrl ?: "")
                    }
                )
            }
            sitesArr.put(
                org.json.JSONObject().apply {
                    put("domain", swl.site.domain)
                    put("displayName", swl.site.displayName)
                    put("homepageUrl", swl.site.homepageUrl)
                    put("lists", listNamesArr)
                    put("links", linksArr)
                }
            )
        }
        root.put("sites", sitesArr)

        // 2. Playlists, downloaded video metadata, archive & compressed thumbnails
        root.put("media", downloadManager.exportSyncMediaJson())

        // 3. Open tabs (shared as "Tabs from other devices")
        val tabsArr = org.json.JSONArray()
        _tabs.value.forEach { t ->
            if (t.url.isNotBlank()) {
                tabsArr.put(
                    org.json.JSONObject().apply {
                        put("url", t.url)
                        put("title", t.title)
                        put("siteDomain", t.siteDomain)
                    }
                )
            }
        }
        root.put("tabs", tabsArr)

        // 4. Remembered desktop sites & Chrome-mode video sites
        val desktopArr = org.json.JSONArray()
        _desktopSiteDomains.value.forEach { desktopArr.put(it) }
        root.put("desktopSites", desktopArr)

        val chromeArr = org.json.JSONArray()
        _chromeSiteDomains.value.forEach { chromeArr.put(it) }
        root.put("chromeSites", chromeArr)

        return root
    }

    private suspend fun applyRemoteSyncPayload(
        payload: org.json.JSONObject,
        peerDeviceId: String,
        peerDeviceName: String
    ): String {
        var addedLinks = 0

        // 1. Merge shortcuts, lists & saved links
        val sitesArr = payload.optJSONArray("sites")
        if (sitesArr != null) {
            for (i in 0 until sitesArr.length()) {
                val so = sitesArr.optJSONObject(i) ?: continue
                val domain = so.optString("domain", "")
                if (domain.isBlank()) continue
                val displayName = so.optString("displayName", domain)
                val homepageUrl = so.optString("homepageUrl", "https://$domain")
                val listsJson = so.optJSONArray("lists")
                val listNames = buildList {
                    if (listsJson != null) {
                        for (j in 0 until listsJson.length()) {
                            val n = listsJson.optString(j, "").trim()
                            if (n.isNotBlank()) add(n)
                        }
                    }
                }
                val linksJson = so.optJSONArray("links")
                val links = buildList {
                    if (linksJson != null) {
                        for (j in 0 until linksJson.length()) {
                            val lo = linksJson.optJSONObject(j) ?: continue
                            val u = lo.optString("url", "")
                            if (u.isNotBlank()) {
                                add(
                                    BrowRepository.SyncedLinkInput(
                                        url = u,
                                        title = lo.optString("title", u),
                                        listName = lo.optString("listName", "").ifBlank { null },
                                        thumbnailUrl = lo.optString("thumbnailUrl", "").ifBlank { null }
                                    )
                                )
                            }
                        }
                    }
                }
                addedLinks += repo.mergeSyncedSite(domain, displayName, homepageUrl, listNames, links)
            }
        }

        // 2. Merge playlists, video metadata, archive & thumbnails
        val mediaObj = payload.optJSONObject("media")
        val (addedPlaylists, addedVideos, addedArchive) = if (mediaObj != null) {
            downloadManager.mergeSyncMediaJson(mediaObj, peerDeviceName)
        } else {
            Triple(0, 0, 0)
        }

        // 3. Store remote open tabs
        val tabsArr = payload.optJSONArray("tabs")
        val remoteTabs = buildList {
            if (tabsArr != null) {
                for (i in 0 until tabsArr.length()) {
                    val to = tabsArr.optJSONObject(i) ?: continue
                    val u = to.optString("url", "")
                    if (u.isNotBlank()) {
                        add(
                            com.brow.browser.sync.SyncedTabSnapshot(
                                url = u,
                                title = to.optString("title", u),
                                siteDomain = to.optString("siteDomain", "")
                            )
                        )
                    }
                }
            }
        }
        wifiSyncManager.updateRemoteTabs(peerDeviceId, peerDeviceName, remoteTabs)

        // 4. Merge remembered desktop sites & Chrome-mode video sites
        val desktopArr = payload.optJSONArray("desktopSites")
        if (desktopArr != null && desktopArr.length() > 0) {
            val merged = _desktopSiteDomains.value.toMutableSet()
            for (i in 0 until desktopArr.length()) {
                val d = normalizeDesktopDomain(desktopArr.optString(i, ""))
                if (d.isNotBlank()) merged.add(d)
            }
            if (merged.size != _desktopSiteDomains.value.size) {
                browserPrefs.edit().putStringSet("desktop_site_domains", merged).apply()
                _desktopSiteDomains.value = merged
                geckoEngine.setDesktopDomains(merged)
            }
        }

        val chromeArr = payload.optJSONArray("chromeSites")
        if (chromeArr != null && chromeArr.length() > 0) {
            val mergedChrome = _chromeSiteDomains.value.toMutableSet()
            for (i in 0 until chromeArr.length()) {
                val d = normalizeDesktopDomain(chromeArr.optString(i, ""))
                if (d.isNotBlank()) mergedChrome.add(d)
            }
            if (mergedChrome.size != _chromeSiteDomains.value.size) {
                browserPrefs.edit().putStringSet("chrome_site_domains", mergedChrome).apply()
                _chromeSiteDomains.value = mergedChrome
                geckoEngine.setChromeDomains(mergedChrome)
            }
        }

        val parts = buildList {
            if (addedLinks > 0) add("+$addedLinks links")
            if (addedPlaylists > 0) add("+$addedPlaylists playlists")
            if (addedVideos > 0) add("+$addedVideos videos")
            if (addedArchive > 0) add("+$addedArchive archived")
            if (remoteTabs.isNotEmpty()) add("${remoteTabs.size} remote tabs")
        }
        return if (parts.isEmpty()) "Everything up to date" else "Synced: ${parts.joinToString(", ")}"
    }

    override fun onCleared() {
        super.onCleared()
        com.brow.browser.media.MediaPlaybackController.geckoControl = null
    }

    companion object {
        const val STARTUP_SAFE_BROWSING = "safe_browsing"
        const val STARTUP_KILL_SWITCH = "kill_switch"
        const val STARTUP_AD_BLOCK = "ad_block"
        const val STARTUP_BLOCK_POPUPS = "block_popups"
        const val STARTUP_DISABLE_INFINITE_SCROLL = "disable_infinite_scroll"
        const val STARTUP_CHROME_COMPAT = "chrome_compat"
    }
}

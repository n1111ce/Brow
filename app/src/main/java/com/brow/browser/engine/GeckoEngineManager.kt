package com.brow.browser.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.brow.browser.data.AdBlockRuleStore
import com.brow.browser.data.AddonUiState
import com.brow.browser.data.BlockedPopupEvent
import com.brow.browser.data.BrowRepository
import com.brow.browser.data.DetectedMedia
import com.brow.browser.data.MediaKind
import com.brow.browser.data.VideoCompatGateEvent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.MediaSession
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse
import java.io.File
import java.net.URLDecoder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class GeckoEngineManager(
    context: Context,
    private val adBlockRuleStore: AdBlockRuleStore,
    private val isKillSwitchBlocking: () -> Boolean,
    private val onBlockedByKillSwitch: (String) -> Unit
) {
    private val appContext = context.applicationContext

    val runtime: GeckoRuntime

    private val sessions = ConcurrentHashMap<String, GeckoSession>()
    private val sessionCurrentUrls = ConcurrentHashMap<String, String>()
    private val deadSessions = ConcurrentHashMap.newKeySet<String>()
    private val installedAddons = ConcurrentHashMap<String, WebExtension>()
    private val pendingFetches = ConcurrentHashMap<String, CompletableDeferred<Result<String>>>()
    private var nativePort: WebExtension.Port? = null
    private var activeTabIdForExtensions: String? = null

    private var adBlockEnabled: Boolean = true
    private var killSwitchActive: Boolean = false
    private var vpnConnected: Boolean = true
    private var disableInfiniteScroll: Boolean = true
    private var desktopMode: Boolean = false
    private var desktopDomains: Set<String> = emptySet()
    private var chromeCompatMode: Boolean = false
    private var chromeDomains: Set<String> = emptySet()

    private val _adBlockedCount = MutableStateFlow(0)
    val adBlockedCount: StateFlow<Int> = _adBlockedCount.asStateFlow()

    private val _detectedMedia = MutableStateFlow<List<DetectedMedia>>(emptyList())
    val detectedMedia: StateFlow<List<DetectedMedia>> = _detectedMedia.asStateFlow()

    private val _surfaceResetToken = MutableStateFlow(0)
    val surfaceResetToken: StateFlow<Int> = _surfaceResetToken.asStateFlow()

    fun bumpSurfaceReset() {
        _surfaceResetToken.update { it + 1 }
    }

    private val _debugSnapshotFlow = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val debugSnapshotFlow: SharedFlow<String> = _debugSnapshotFlow.asSharedFlow()

    private val _popupBlockedFlow = MutableSharedFlow<BlockedPopupEvent>(extraBufferCapacity = 4)
    val popupBlockedFlow: SharedFlow<BlockedPopupEvent> = _popupBlockedFlow.asSharedFlow()

    private val _directDownloadFlow = MutableSharedFlow<com.brow.browser.data.DirectDownloadEvent>(extraBufferCapacity = 4)
    val directDownloadFlow: SharedFlow<com.brow.browser.data.DirectDownloadEvent> = _directDownloadFlow.asSharedFlow()

    private val _addToPlaylistFlow = MutableSharedFlow<com.brow.browser.data.DirectDownloadEvent>(extraBufferCapacity = 4)
    val addToPlaylistFlow: SharedFlow<com.brow.browser.data.DirectDownloadEvent> = _addToPlaylistFlow.asSharedFlow()

    private val _popupVideoFlow = MutableSharedFlow<com.brow.browser.data.PopupVideoState>(extraBufferCapacity = 4)
    val popupVideoFlow: SharedFlow<com.brow.browser.data.PopupVideoState> = _popupVideoFlow.asSharedFlow()

    private val _videoCompatGateFlow = MutableSharedFlow<VideoCompatGateEvent>(extraBufferCapacity = 4)
    val videoCompatGateFlow: SharedFlow<VideoCompatGateEvent> = _videoCompatGateFlow.asSharedFlow()

    private val _pageVideoPlayingFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val pageVideoPlayingFlow: SharedFlow<Unit> = _pageVideoPlayingFlow.asSharedFlow()

    private val _blankContextMenuFlow = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 2)
    val blankContextMenuFlow: SharedFlow<Pair<String, String>> = _blankContextMenuFlow.asSharedFlow()

    private val _pageUrlSyncFlow = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 8)
    val pageUrlSyncFlow: SharedFlow<Pair<String, String>> = _pageUrlSyncFlow.asSharedFlow()

    private val _pageFullscreenFlow = MutableSharedFlow<Pair<Boolean, String>>(extraBufferCapacity = 4)
    val pageFullscreenFlow: SharedFlow<Pair<Boolean, String>> = _pageFullscreenFlow.asSharedFlow()

    private val _activeWebPrompt = MutableStateFlow<WebPromptRequest?>(null)
    val activeWebPrompt: StateFlow<WebPromptRequest?> = _activeWebPrompt.asStateFlow()

    private val _latestPageThumbnail = MutableStateFlow<String?>(null)
    val latestPageThumbnail: StateFlow<String?> = _latestPageThumbnail.asStateFlow()

    private val _ublockState = MutableStateFlow(
        AddonUiState(
            id = UBLOCK_ID,
            name = "uBlock Origin",
            statusText = "Tap to enable"
        )
    )
    val ublockState: StateFlow<AddonUiState> = _ublockState.asStateFlow()

    private val _adguardState = MutableStateFlow(
        AddonUiState(
            id = ADGUARD_ID,
            name = "AdGuard",
            statusText = "Tap to enable"
        )
    )
    val adguardState: StateFlow<AddonUiState> = _adguardState.asStateFlow()

    init {
        val cbSettings = ContentBlocking.Settings.Builder()
            .antiTracking(ContentBlocking.AntiTracking.DEFAULT)
            .safeBrowsing(ContentBlocking.SafeBrowsing.DEFAULT)
            .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
            .enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.DEFAULT)
            .build()

        val configPath = ensureGeckoMediaConfigFile()

        // CRITICAL: extensionsProcessEnabled(true) + extensionsWebAPIEnabled(true)
        // are required in GeckoView for uBlock Origin & AdGuard to actually run!
        val settingsBuilder = GeckoRuntimeSettings.Builder()
            .contentBlocking(cbSettings)
            .javaScriptEnabled(true)
            .extensionsProcessEnabled(true)
            .extensionsWebAPIEnabled(true)
            .preferredColorScheme(GeckoRuntimeSettings.COLOR_SCHEME_DARK)
            .automaticFontSizeAdjustment(false)
            .fontInflation(false)
            .consoleOutput(false)
        if (configPath != null) {
            settingsBuilder.configFilePath(configPath)
        }
        val settings = settingsBuilder.build()

        runtime = GeckoRuntime.create(appContext, settings)
        runtime.webExtensionController.enableExtensionProcessSpawning()
        setupExtensionPromptDelegate()
        installCoreExtension()
        refreshInstalledAddons()
    }

    private fun ensureGeckoMediaConfigFile(): String? {
        return try {
            val file = File(appContext.filesDir, "brow-gecko-config.yaml")
            // Keep media.hls.enabled = false (matching Desktop Chrome) so hls.js/Video.js/JWPlayer
            // use MSE over fetch/XHR with full cookies & Referer instead of GeckoView's cookie-less
            // GeckoHlsPlayer, while keeping Widevine EME (media.eme.*) enabled for DRM players.
            val yaml = """
                prefs:
                  media.hevc.enabled: true
                  media.hls.enabled: false
                  media.eme.enabled: true
                  media.eme.require-app-approval: false
                  media.mediadrm-widevinecdm.visible: true
                  media.eme.encrypted-media-encryption-scheme.enabled: true
                  media.av1.enabled: true
                  media.mediasource.enabled: true
                  media.mediasource.mp4.enabled: true
                  media.mediasource.webm.enabled: true
            """.trimIndent() + "\n"
            if (!file.exists() || file.readText() != yaml) {
                file.writeText(yaml)
            }
            file.absolutePath
        } catch (t: Throwable) {
            Log.w("BrowGecko", "Could not write gecko media config file", t)
            null
        }
    }

    private fun setupExtensionPromptDelegate() {
        runtime.webExtensionController.setPromptDelegate(object : WebExtensionController.PromptDelegate {
            override fun onInstallPromptRequest(
                extension: WebExtension,
                permissions: Array<out String>,
                origins: Array<out String>
            ): GeckoResult<WebExtension.PermissionPromptResponse> {
                return GeckoResult.fromValue(WebExtension.PermissionPromptResponse(true, true))
            }

            override fun onUpdatePrompt(
                currentlyInstalled: WebExtension,
                updatedExtension: WebExtension,
                newPermissions: Array<out String>,
                newOrigins: Array<out String>
            ): GeckoResult<AllowOrDeny> {
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }
        })
    }

    private fun refreshInstalledAddons() {
        try {
            runtime.webExtensionController.list().accept(
                { list ->
                    list?.forEach { ext ->
                        val id = ext.id
                        if (id.equals(UBLOCK_ID, ignoreCase = true) || id.contains("uBlock", ignoreCase = true)) {
                            installedAddons[UBLOCK_ID] = ext
                            val enabled = ext.metaData.enabled
                            _ublockState.value = AddonUiState(
                                id = UBLOCK_ID,
                                name = "uBlock Origin",
                                isInstalled = true,
                                isEnabled = enabled,
                                isBusy = false,
                                statusText = if (enabled) "Active" else "Off"
                            )
                        } else if (id.equals(ADGUARD_ID, ignoreCase = true) || id.contains("adguard", ignoreCase = true)) {
                            installedAddons[ADGUARD_ID] = ext
                            val enabled = ext.metaData.enabled
                            _adguardState.value = AddonUiState(
                                id = ADGUARD_ID,
                                name = "AdGuard",
                                isInstalled = true,
                                isEnabled = enabled,
                                isBusy = false,
                                statusText = if (enabled) "Active" else "Off"
                            )
                        }
                    }
                },
                { err ->
                    Log.e("BrowGecko", "Failed to list installed addons", err)
                }
            )
        } catch (t: Throwable) {
            Log.e("BrowGecko", "Error listing installed addons", t)
        }
    }

    fun setAddonEnabled(addonId: String, enable: Boolean) {
        val stateFlow = if (addonId == UBLOCK_ID) _ublockState else _adguardState
        val xpiUrl = if (addonId == UBLOCK_ID) UBLOCK_XPI_URL else ADGUARD_XPI_URL
        val displayName = if (addonId == UBLOCK_ID) "uBlock Origin" else "AdGuard"

        if (stateFlow.value.isBusy) return

        val existing = installedAddons[addonId]
        if (existing != null) {
            stateFlow.update {
                it.copy(
                    isBusy = true,
                    statusText = if (enable) "Enabling…" else "Turning off…"
                )
            }
            val op = if (enable) {
                runtime.webExtensionController.enable(existing, WebExtensionController.EnableSource.USER)
            } else {
                runtime.webExtensionController.disable(existing, WebExtensionController.EnableSource.USER)
            }
            op.accept(
                { updated ->
                    if (updated != null) installedAddons[addonId] = updated
                    stateFlow.value = AddonUiState(
                        id = addonId,
                        name = displayName,
                        isInstalled = true,
                        isEnabled = enable,
                        isBusy = false,
                        statusText = if (enable) "Active" else "Off"
                    )
                },
                { err ->
                    stateFlow.update {
                        it.copy(
                            isBusy = false,
                            statusText = "Could not update: ${err?.message ?: "Try again"}"
                        )
                    }
                }
            )
        } else if (enable) {
            stateFlow.update {
                it.copy(
                    isBusy = true,
                    statusText = "Installing extension…"
                )
            }
            runtime.webExtensionController.install(xpiUrl).accept(
                { ext ->
                    if (ext != null) {
                        installedAddons[addonId] = ext
                        runtime.webExtensionController.setAllowedInPrivateBrowsing(ext, true)
                        runtime.webExtensionController.enable(ext, WebExtensionController.EnableSource.USER).accept(
                            { enabledExt ->
                                if (enabledExt != null) installedAddons[addonId] = enabledExt
                                stateFlow.value = AddonUiState(
                                    id = addonId,
                                    name = displayName,
                                    isInstalled = true,
                                    isEnabled = true,
                                    isBusy = false,
                                    statusText = "Active"
                                )
                            },
                            { _ ->
                                stateFlow.value = AddonUiState(
                                    id = addonId,
                                    name = displayName,
                                    isInstalled = true,
                                    isEnabled = true,
                                    isBusy = false,
                                    statusText = "Active"
                                )
                            }
                        )
                    } else {
                        stateFlow.update {
                            it.copy(isBusy = false, statusText = "Installation incomplete")
                        }
                    }
                },
                { err ->
                    stateFlow.update {
                        it.copy(
                            isBusy = false,
                            isEnabled = false,
                            statusText = "Check internet connection and retry"
                        )
                    }
                }
            )
        }
    }

    private fun installCoreExtension() {
        try {
            runtime.webExtensionController
                .ensureBuiltIn("resource://android/assets/extensions/brow-core/", "brow-core@brow.browser")
                .accept(
                    { extension ->
                        if (extension != null) {
                            extension.setMessageDelegate(
                                object : WebExtension.MessageDelegate {
                                    override fun onConnect(port: WebExtension.Port) {
                                        nativePort = port
                                        port.setDelegate(object : WebExtension.PortDelegate {
                                            override fun onPortMessage(
                                                message: Any,
                                                port: WebExtension.Port
                                            ) {
                                                handleExtensionMessage(message)
                                            }

                                            override fun onDisconnect(port: WebExtension.Port) {
                                                if (nativePort == port) nativePort = null
                                            }
                                        })
                                        pushConfigToExtension()
                                    }
                                },
                                "browCore"
                            )
                        }
                    },
                    { err ->
                        Log.e("BrowGecko", "Failed to install brow-core extension", err)
                    }
                )
        } catch (t: Throwable) {
            Log.e("BrowGecko", "Error installing brow-core extension", t)
        }
    }

    private fun handleExtensionMessage(message: Any) {
        val json = message as? JSONObject ?: return
        when (json.optString("type")) {
            "ready" -> pushConfigToExtension()
            "adBlocked" -> {
                val count = json.optInt("count", _adBlockedCount.value + 1)
                _adBlockedCount.value = count
            }
            "debugSiteResult" -> {
                val report = json.optString("report", "")
                if (report.isNotBlank()) {
                    _debugSnapshotFlow.tryEmit(report)
                }
            }
            "browserFetchResult" -> {
                val reqId = json.optString("reqId", "")
                val deferred = pendingFetches.remove(reqId) ?: return
                val ok = json.optBoolean("ok", false)
                if (ok) {
                    deferred.complete(Result.success(json.optString("data", "")))
                } else {
                    val err = json.optString("error", "Browser fetch failed")
                    deferred.complete(Result.failure(IllegalStateException(err)))
                }
            }
            "pageThumbnail" -> {
                val thumb = json.optString("url", "").ifBlank { null }
                if (thumb != null) {
                    _latestPageThumbnail.value = thumb
                }
            }
            "mediaDetected" -> {
                val url = json.optString("url", "")
                if (url.isBlank()) return
                val kind = when (json.optString("kind", "VIDEO").uppercase()) {
                    "HLS" -> MediaKind.HLS
                    "DASH" -> MediaKind.DASH
                    else -> MediaKind.VIDEO
                }
                val headersObj = json.optJSONObject("headers")
                val headers = mutableMapOf<String, String>()
                if (headersObj != null) {
                    val keys = headersObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        headers[k] = headersObj.optString(k, "")
                    }
                }
                val quality = json.optString("qualityLabel", "").ifBlank { null }
                val thumb = json.optString("thumbnailUrl", "").ifBlank { null }
                if (thumb != null) {
                    _latestPageThumbnail.value = thumb
                }
                val item = DetectedMedia(
                    id = UUID.randomUUID().toString(),
                    url = url,
                    kind = kind,
                    contentType = json.optString("contentType", ""),
                    sizeBytes = json.optLong("sizeBytes", -1L),
                    pageUrl = json.optString("pageUrl", ""),
                    headers = headers,
                    qualityLabel = quality,
                    thumbnailUrl = thumb
                )
                _detectedMedia.update { current ->
                    val existingIdx = current.indexOfFirst { it.url == item.url }
                    val updatedList = if (existingIdx >= 0) {
                        val existing = current[existingIdx]
                        val merged = existing.copy(
                            headers = existing.headers + item.headers,
                            pageUrl = item.pageUrl.ifBlank { existing.pageUrl },
                            contentType = item.contentType.ifBlank { existing.contentType },
                            sizeBytes = if (item.sizeBytes > 0) maxOf(item.sizeBytes, existing.sizeBytes) else existing.sizeBytes,
                            qualityLabel = item.qualityLabel ?: existing.qualityLabel,
                            thumbnailUrl = item.thumbnailUrl ?: existing.thumbnailUrl
                        )
                        current.toMutableList().apply { set(existingIdx, merged) }
                    } else {
                        (listOf(item) + current).take(40)
                    }
                    updatedList.sortedWith(
                        compareByDescending<DetectedMedia> {
                            when (it.kind) {
                                MediaKind.HLS -> 3
                                MediaKind.DASH -> 2
                                MediaKind.VIDEO -> if (it.sizeBytes >= 1_500_000L) 2 else 1
                            }
                        }.thenByDescending { it.sizeBytes }
                    )
                }
            }
            "directDownloadRequest", "addToPlaylistRequest" -> {
                val isPlaylist = json.optString("type") == "addToPlaylistRequest"
                val url = json.optString("url", "")
                if (url.isBlank()) return
                val kind = when (json.optString("kind", "VIDEO").uppercase()) {
                    "HLS" -> MediaKind.HLS
                    "DASH" -> MediaKind.DASH
                    else -> MediaKind.VIDEO
                }
                val headersObj = json.optJSONObject("headers")
                val headers = mutableMapOf<String, String>()
                if (headersObj != null) {
                    val keys = headersObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        headers[k] = headersObj.optString(k, "")
                    }
                }
                val quality = json.optString("qualityLabel", "").ifBlank { null }
                val thumb = json.optString("thumbnailUrl", "").ifBlank { null }
                val title = json.optString("title", "").ifBlank { "video" }
                val audioUrl = json.optString("audioUrl", "").ifBlank { null }
                val videoSegs = mutableListOf<String>()
                json.optJSONArray("videoSegmentUrls")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i, "")
                        if (s.startsWith("http")) videoSegs.add(s)
                    }
                }
                val audioSegs = mutableListOf<String>()
                json.optJSONArray("audioSegmentUrls")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i, "")
                        if (s.startsWith("http")) audioSegs.add(s)
                    }
                }
                val item = DetectedMedia(
                    id = UUID.randomUUID().toString(),
                    url = url,
                    kind = kind,
                    contentType = json.optString("contentType", ""),
                    sizeBytes = json.optLong("sizeBytes", -1L),
                    pageUrl = json.optString("pageUrl", ""),
                    headers = headers,
                    qualityLabel = quality,
                    thumbnailUrl = thumb,
                    audioUrl = audioUrl,
                    videoSegmentUrls = videoSegs,
                    audioSegmentUrls = audioSegs
                )
                val durationMs = json.optLong("durationMs", 0L).coerceAtLeast(0L)
                val ev = com.brow.browser.data.DirectDownloadEvent(
                    media = item,
                    title = title,
                    durationMs = durationMs
                )
                if (isPlaylist) {
                    _addToPlaylistFlow.tryEmit(ev)
                } else {
                    _directDownloadFlow.tryEmit(ev)
                }
            }
            "directDownloadNotFound", "addToPlaylistNotFound" -> {
                val isPlaylist = json.optString("type") == "addToPlaylistNotFound"
                val title = json.optString("title", "").ifBlank { "video" }
                val ev = com.brow.browser.data.DirectDownloadEvent(media = null, title = title, notFound = true)
                if (isPlaylist) {
                    _addToPlaylistFlow.tryEmit(ev)
                } else {
                    _directDownloadFlow.tryEmit(ev)
                }
            }
            "pageUrlChanged" -> {
                val url = json.optString("url", "")
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    val title = json.optString("title", "")
                    _pageUrlSyncFlow.tryEmit(url to title)
                }
            }
            "pageFullscreenChange" -> {
                _pageFullscreenFlow.tryEmit(
                    json.optBoolean("fullScreen", false) to json.optString("pageUrl", "")
                )
            }
            "popupVideoPlayer" -> {
                val url = json.optString("url", "")
                if (url.isBlank()) return
                val kind = when (json.optString("kind", "VIDEO").uppercase()) {
                    "HLS" -> MediaKind.HLS
                    "DASH" -> MediaKind.DASH
                    else -> MediaKind.VIDEO
                }
                val headersObj = json.optJSONObject("headers")
                val headers = mutableMapOf<String, String>()
                if (headersObj != null) {
                    val keys = headersObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        headers[k] = headersObj.optString(k, "")
                    }
                }
                _popupVideoFlow.tryEmit(
                    com.brow.browser.data.PopupVideoState(
                        id = UUID.randomUUID().toString(),
                        url = url,
                        kind = kind,
                        title = json.optString("title", "").ifBlank { "Video" },
                        pageUrl = json.optString("pageUrl", ""),
                        headers = headers,
                        startPositionMs = json.optLong("startPositionMs", 0L),
                        startExpanded = json.optBoolean("startExpanded", false)
                    )
                )
            }
            "popupVideoNotFound" -> {
                _popupVideoFlow.tryEmit(
                    com.brow.browser.data.PopupVideoState(
                        id = UUID.randomUUID().toString(),
                        url = "",
                        kind = MediaKind.VIDEO,
                        title = json.optString("title", "Video"),
                        pageUrl = "",
                        notFound = true
                    )
                )
            }
            "externalPlayerGateDetected" -> {
                val pageUrl = json.optString("pageUrl", "")
                val reason = json.optString("reason", "Site requested another video player")
                val host = normalizeDesktopHost(BrowRepository.extractDomain(pageUrl))
                if (host.isNotBlank() && host != "other" && !shouldUseChromeForUrl(pageUrl)) {
                    _videoCompatGateFlow.tryEmit(
                        VideoCompatGateEvent(
                            pageUrl = pageUrl,
                            domain = host,
                            reason = reason
                        )
                    )
                }
            }
            "pageVideoPlaying" -> {
                _pageVideoPlayingFlow.tryEmit(Unit)
            }
            "blankContextMenu" -> {
                val pageUrl = json.optString("pageUrl", "")
                val pageTitle = json.optString("pageTitle", "")
                _blankContextMenuFlow.tryEmit(pageUrl to pageTitle)
            }
        }
    }

    fun requestDebugSiteSnapshot() {
        val port = nativePort
        if (port == null) {
            _debugSnapshotFlow.tryEmit("Browser engine bridge not ready yet. Open a page and try again.")
            return
        }
        try {
            port.postMessage(JSONObject().put("type", "debugSite"))
        } catch (e: Exception) {
            _debugSnapshotFlow.tryEmit("Failed to request debug snapshot: ${e.message}")
        }
    }

    fun isBrowserFetchAvailable(): Boolean = nativePort != null

    suspend fun fetchTextViaBrowser(
        url: String,
        referer: String?,
        headers: Map<String, String> = emptyMap()
    ): Result<String> {
        return performBrowserFetch(url, referer, asBase64 = false, headers = headers)
    }

    suspend fun fetchBytesViaBrowser(
        url: String,
        referer: String?,
        rangeHeader: String? = null,
        headers: Map<String, String> = emptyMap()
    ): Result<ByteArray> {
        return performBrowserFetch(
            url = url,
            referer = referer,
            asBase64 = true,
            rangeHeader = rangeHeader,
            headers = headers
        ).mapCatching { b64 ->
            Base64.decode(b64, Base64.DEFAULT)
        }
    }

    private suspend fun performBrowserFetch(
        url: String,
        referer: String?,
        asBase64: Boolean,
        rangeHeader: String? = null,
        headers: Map<String, String> = emptyMap()
    ): Result<String> {
        val port = nativePort ?: return Result.failure(IllegalStateException("Browser bridge not ready"))
        val reqId = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<Result<String>>()
        pendingFetches[reqId] = deferred
        return try {
            val headersJson = JSONObject()
            headers.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank()) {
                    headersJson.put(k, v)
                }
            }
            val payload = JSONObject().apply {
                put("type", "browserFetch")
                put("reqId", reqId)
                put("url", url)
                put("referer", referer ?: "")
                put("asBase64", asBase64)
                if (!rangeHeader.isNullOrBlank()) {
                    put("range", rangeHeader)
                }
                if (headersJson.length() > 0) {
                    put("headers", headersJson)
                }
            }
            port.postMessage(payload)
            withTimeout(45_000L) { deferred.await() }
        } catch (e: Exception) {
            pendingFetches.remove(reqId)
            Result.failure(e)
        }
    }

    fun updateExtensionConfig(adBlock: Boolean, killSwitch: Boolean, vpnUp: Boolean) {
        adBlockEnabled = adBlock
        killSwitchActive = killSwitch
        vpnConnected = vpnUp
        pushConfigToExtension()
    }

    fun clearDetectedMedia() {
        _detectedMedia.value = emptyList()
        _latestPageThumbnail.value = null
        try {
            nativePort?.postMessage(JSONObject().put("type", "resetMedia"))
        } catch (_: Exception) {
        }
    }

    fun clearTabSessionCache() {
        try {
            nativePort?.postMessage(JSONObject().put("type", "clearTabSessionCache"))
        } catch (_: Exception) {
        }
    }

    fun syncCustomBlockedDomains() {
        pushConfigToExtension()
    }

    fun setDisableInfiniteScroll(disabled: Boolean) {
        disableInfiniteScroll = disabled
        pushConfigToExtension()
    }

    private fun normalizeDesktopHost(raw: String): String {
        return raw.trim().lowercase()
            .removePrefix("www.")
            .removePrefix("m.")
            .removePrefix("mobile.")
    }

    private fun isChromeSpoofExcludedHost(host: String): Boolean {
        if (host.isBlank() || host == "other") return true
        return host == "mozilla.org" ||
            host.endsWith(".mozilla.org") ||
            host == "mozilla.net" ||
            host.endsWith(".mozilla.net") ||
            host == "firefox.com" ||
            host.endsWith(".firefox.com") ||
            host == "accounts.google.com" ||
            host.endsWith(".accounts.google.com") ||
            host == "challenges.cloudflare.com" ||
            host.endsWith(".challenges.cloudflare.com")
    }

    fun shouldUseDesktopForUrl(url: String?): Boolean {
        if (desktopMode) return true
        if (url.isNullOrBlank()) return false
        val host = normalizeDesktopHost(BrowRepository.extractDomain(url))
        if (host.isBlank() || host == "other") return false
        return desktopDomains.any { host == it || host.endsWith(".$it") }
    }

    fun shouldUseChromeForUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return chromeCompatMode
        val host = normalizeDesktopHost(BrowRepository.extractDomain(url))
        if (isChromeSpoofExcludedHost(host)) return false
        if (chromeDomains.any { host == it || host.endsWith(".$it") }) return true
        if (!chromeCompatMode) return false
        // Keep Google Search & YouTube on native Gecko unless explicitly added per-site
        if (
            host == "google.com" ||
            host.endsWith(".google.com") ||
            host == "youtube.com" ||
            host.endsWith(".youtube.com")
        ) {
            return false
        }
        return true
    }

    fun resolveUserAgentOverrideForUrl(
        url: String?,
        useDesktop: Boolean = shouldUseDesktopForUrl(url)
    ): String? {
        if (!shouldUseChromeForUrl(url)) return null
        return if (useDesktop) CHROME_DESKTOP_UA else CHROME_MOBILE_UA
    }

    fun resolveEffectiveUserAgentForUrl(url: String?): String {
        val useDesktop = shouldUseDesktopForUrl(url)
        resolveUserAgentOverrideForUrl(url, useDesktop)?.let { return it }
        return if (useDesktop) GECKO_DESKTOP_UA else GECKO_MOBILE_UA
    }

    private fun applyDesktopModeToSession(session: GeckoSession, url: String?) {
        val useDesktop = shouldUseDesktopForUrl(url)
        val uaMode = if (useDesktop) {
            GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
        } else {
            GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        }
        val vpMode = if (useDesktop) {
            GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
        } else {
            GeckoSessionSettings.VIEWPORT_MODE_MOBILE
        }
        val uaOverride = resolveUserAgentOverrideForUrl(url, useDesktop)
        try {
            if (session.settings.userAgentMode != uaMode) {
                session.settings.userAgentMode = uaMode
            }
            if (session.settings.viewportMode != vpMode) {
                session.settings.viewportMode = vpMode
            }
            if (session.settings.userAgentOverride != uaOverride) {
                session.settings.userAgentOverride = uaOverride
            }
        } catch (_: Exception) {
        }
    }

    fun setDesktopMode(enabled: Boolean) {
        desktopMode = enabled
        sessions.forEach { (tabId, session) ->
            applyDesktopModeToSession(session, sessionCurrentUrls[tabId])
        }
        pushConfigToExtension()
    }

    fun setDesktopDomains(domains: Set<String>) {
        desktopDomains = domains.map { normalizeDesktopHost(it) }.filter { it.isNotBlank() }.toSet()
        sessions.forEach { (tabId, session) ->
            applyDesktopModeToSession(session, sessionCurrentUrls[tabId])
        }
        pushConfigToExtension()
    }

    fun setChromeCompatMode(enabled: Boolean) {
        chromeCompatMode = enabled
        sessions.forEach { (tabId, session) ->
            applyDesktopModeToSession(session, sessionCurrentUrls[tabId])
        }
        pushConfigToExtension()
    }

    fun setChromeDomains(domains: Set<String>) {
        chromeDomains = domains.map { normalizeDesktopHost(it) }.filter { it.isNotBlank() }.toSet()
        sessions.forEach { (tabId, session) ->
            applyDesktopModeToSession(session, sessionCurrentUrls[tabId])
        }
        pushConfigToExtension()
    }

    fun syncVideoPosition(positionMs: Long, videoUrl: String, pageUrl: String) {
        if (positionMs < 0L) return
        try {
            nativePort?.postMessage(
                JSONObject().apply {
                    put("type", "seekVideoPosition")
                    put("positionMs", positionMs)
                    put("videoUrl", videoUrl)
                    put("pageUrl", pageUrl)
                }
            )
        } catch (_: Exception) {
        }
    }

    /**
     * Drives live repeating trim-window preview on the background <video> element while
     * the user adjusts Start/End trim handles or Mute in the Add-to-Playlist sheet.
     */
    fun updateTrimPreview(
        active: Boolean,
        trimStartMs: Long = 0L,
        trimEndMs: Long = 0L,
        muteInExport: Boolean = false,
        rotationDegrees: Int = 0,
        pageUrl: String = ""
    ) {
        try {
            nativePort?.postMessage(
                JSONObject().apply {
                    put("type", "trimPreviewUpdate")
                    put("active", active)
                    put("trimStartMs", trimStartMs.coerceAtLeast(0L))
                    put("trimEndMs", trimEndMs.coerceAtLeast(0L))
                    put("muteInExport", muteInExport)
                    put("rotationDegrees", com.brow.browser.data.DownloadTask.normalizeRotationDegrees(rotationDegrees))
                    put("pageUrl", pageUrl)
                }
            )
        } catch (_: Exception) {
        }
    }

    fun exitPageFullscreen() {
        try {
            nativePort?.postMessage(JSONObject().put("type", "exitPageFullscreen"))
        } catch (_: Exception) {
        }
    }

    /**
     * Immediately pauses and mutes all streaming video/audio across all open tabs & iframes
     * when Safe Browsing locks (e.g., Bluetooth device disconnected), while keeping sessions
     * and background downloads alive.
     */
    fun pauseAndMuteAllMedia() {
        try {
            nativePort?.postMessage(
                JSONObject().apply {
                    put("type", "pauseAllMedia")
                    put("mute", true)
                }
            )
        } catch (_: Exception) {
        }
        sessions.values.forEach { session ->
            try {
                session.setActive(false)
            } catch (_: Exception) {
            }
        }
    }

    private val activeMediaSessions = ConcurrentHashMap<String, MediaSession>()

    /**
     * Pauses all playing video/audio without muting them (used when background video playback
     * is disabled and the user leaves Brow or switches tabs).
     */
    fun pauseAllMediaWithoutMuting(deactivateSessions: Boolean = true) {
        activeMediaSessions.values.forEach { ms ->
            try {
                ms.pause()
            } catch (_: Exception) {
            }
        }
        try {
            nativePort?.postMessage(
                JSONObject().apply {
                    put("type", "pauseAllMedia")
                    put("mute", false)
                }
            )
        } catch (_: Exception) {
        }
        if (deactivateSessions) {
            sessions.values.forEach { session ->
                try {
                    session.setActive(false)
                } catch (_: Exception) {
                }
            }
        }
    }

    fun resumeActiveMediaSession(tabId: String?) {
        val target = (tabId?.let { activeMediaSessions[it] }) ?: activeMediaSessions.values.firstOrNull()
        try {
            target?.play()
        } catch (_: Exception) {
        }
    }

    fun stopAllMediaPlayback() {
        activeMediaSessions.values.forEach { ms ->
            try {
                ms.pause()
                ms.stop()
            } catch (_: Exception) {
            }
        }
        pauseAllMediaWithoutMuting(deactivateSessions = true)
    }

    fun recoverSessionIfNeeded(tabId: String, targetUrl: String? = null): Boolean {
        val session = sessions[tabId] ?: return false
        val wasDead = deadSessions.remove(tabId) || !session.isOpen
        if (!wasDead) return false
        try {
            if (!session.isOpen) {
                session.open(runtime)
            }
            session.setActive(true)
            setActiveTab(tabId)
            bumpSurfaceReset()
            val urlToLoad = targetUrl?.takeIf { it.isNotBlank() } ?: sessionCurrentUrls[tabId]
            if (!urlToLoad.isNullOrBlank() && !isKillSwitchBlocking()) {
                session.loadUri(urlToLoad)
            }
            return true
        } catch (_: Exception) {
            return false
        }
    }

    fun resumeActiveSession(tabId: String?) {
        try {
            nativePort?.postMessage(JSONObject().put("type", "unmuteAutoMutedMedia"))
        } catch (_: Exception) {
        }
        if (tabId == null) return
        if (recoverSessionIfNeeded(tabId)) return
        sessions[tabId]?.let { session ->
            try {
                session.setActive(true)
                setActiveTab(tabId)
            } catch (_: Exception) {
            }
        }
    }

    fun setActiveTab(tabId: String?) {
        val prevId = activeTabIdForExtensions
        if (prevId != null && prevId != tabId) {
            sessions[prevId]?.let { prevSession ->
                if (prevSession.isOpen) {
                    try {
                        runtime.webExtensionController.setTabActive(prevSession, false)
                    } catch (_: Exception) {
                    }
                }
            }
        }
        activeTabIdForExtensions = tabId
        if (tabId != null) {
            sessions[tabId]?.let { curSession ->
                if (curSession.isOpen) {
                    try {
                        runtime.webExtensionController.setTabActive(curSession, true)
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    private fun pushConfigToExtension() {
        val port = nativePort ?: return
        try {
            val customArray = JSONArray()
            adBlockRuleStore.blockedDomains.value.forEach { customArray.put(it) }
            val chromeArray = JSONArray()
            chromeDomains.forEach { chromeArray.put(it) }
            val desktopArray = JSONArray()
            desktopDomains.forEach { desktopArray.put(it) }
            val payload = JSONObject().apply {
                put("type", "config")
                put("adBlockEnabled", adBlockEnabled)
                put("killSwitchActive", killSwitchActive)
                put("vpnConnected", vpnConnected)
                put("disableInfiniteScroll", disableInfiniteScroll)
                put("chromeCompatMode", chromeCompatMode)
                put("desktopMode", desktopMode)
                put("chromeDomains", chromeArray)
                put("desktopDomains", desktopArray)
                put("customBlockedDomains", customArray)
            }
            port.postMessage(payload)
        } catch (_: Exception) {
        }
    }

    private fun isInternalBrowserScheme(uri: String): Boolean {
        val lower = uri.lowercase()
        return lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("about:") ||
            lower.startsWith("blob:") ||
            lower.startsWith("data:") ||
            lower.startsWith("javascript:") ||
            lower.startsWith("moz-extension:") ||
            lower.startsWith("resource:") ||
            lower.startsWith("file:") ||
            lower.startsWith("view-source:")
    }

    fun isVideoFileOrStreamUrl(raw: String): Boolean {
        if (raw.isBlank()) return false
        val lower = raw.lowercase()
        if (VIDEO_FILE_EXT_REGEX.containsMatchIn(lower)) return true
        if (lower.contains("/hls/") || lower.contains("mime=video") || lower.contains("mime_type=video")) {
            return true
        }
        return false
    }

    private fun inferMediaKind(url: String, contentType: String = ""): MediaKind {
        val lowerUrl = url.lowercase()
        val lowerCt = contentType.lowercase()
        return when {
            lowerCt.contains("mpegurl") || Regex("\\.m3u8(\\?|\$|#)").containsMatchIn(lowerUrl) -> MediaKind.HLS
            lowerCt.contains("dash+xml") || Regex("\\.mpd(\\?|\$|#)").containsMatchIn(lowerUrl) -> MediaKind.DASH
            else -> MediaKind.VIDEO
        }
    }

    private fun isExternalVideoPlayerTarget(rawUri: String): Boolean {
        val lower = rawUri.lowercase()
        return EXTERNAL_PLAYER_KEYWORDS.any { lower.contains(it) } ||
            lower.contains("type=video/") ||
            lower.contains("application/vnd.apple.mpegurl") ||
            lower.contains("application/x-mpegurl")
    }

    private fun decodeUrlCandidate(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        var candidate = raw.trim()
        if (candidate.startsWith("http%3A", ignoreCase = true) || candidate.startsWith("https%3A", ignoreCase = true)) {
            try {
                candidate = URLDecoder.decode(candidate, "UTF-8").trim()
            } catch (_: Exception) {
            }
        }
        if (candidate.startsWith("//")) candidate = "https:$candidate"
        return candidate.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    }

    private fun extractHttpStreamFromExternalUri(rawUri: String): String? {
        val trimmed = rawUri.trim()
        val lower = trimmed.lowercase()

        // 1. Direct external video player URI wrappers (vlc://, nplayer-https://, potplayer://, mxplayer://, playit://, etc.)
        val directPrefixSchemes = listOf(
            "vlc://",
            "mxplayer://",
            "potplayer://",
            "kmplayer://",
            "justplayer://",
            "mpv://",
            "playit://"
        )
        for (prefix in directPrefixSchemes) {
            if (lower.startsWith(prefix)) {
                val rest = trimmed.substring(prefix.length).trimStart('/')
                if (rest.startsWith("http://", ignoreCase = true) || rest.startsWith("https://", ignoreCase = true)) {
                    return rest
                }
                decodeUrlCandidate(rest)?.let { return it }
                // Also inspect query params like playit://playerv2/video?url=https%3A...
                try {
                    val parsed = Uri.parse(trimmed)
                    for (param in STREAM_QUERY_KEYS) {
                        decodeUrlCandidate(parsed.getQueryParameter(param))?.let { return it }
                    }
                } catch (_: Exception) {
                }
                // Bare host/path after vlc://cdn.example.com/video.mkv
                if (rest.contains(".") && rest.contains("/") && isVideoFileOrStreamUrl("https://$rest")) {
                    return "https://$rest"
                }
            }
        }

        if (lower.startsWith("nplayer-https://")) {
            return "https://" + trimmed.substring("nplayer-https://".length)
        }
        if (lower.startsWith("nplayer-http://")) {
            return "http://" + trimmed.substring("nplayer-http://".length)
        }

        // 2. Callback-style player schemes (vlc-x-callback://, infuse://, outplayer://)
        if (
            lower.startsWith("vlc-x-callback://") ||
            lower.startsWith("infuse://") ||
            lower.startsWith("outplayer://")
        ) {
            try {
                val parsed = Uri.parse(trimmed)
                for (param in STREAM_QUERY_KEYS) {
                    decodeUrlCandidate(parsed.getQueryParameter(param))?.let { return it }
                }
            } catch (_: Exception) {
            }
        }

        // 3. Android intent:// URIs (e.g. intent://cdn.../video.mkv#Intent;scheme=https;type=video/*;package=com.mxtech...;end)
        if (lower.startsWith("intent://") || lower.startsWith("intent:")) {
            try {
                val parsedIntent = Intent.parseUri(trimmed, Intent.URI_INTENT_SCHEME)
                val dataStr = parsedIntent.dataString
                val mime = parsedIntent.type.orEmpty().lowercase()
                val pkg = parsedIntent.`package`.orEmpty().lowercase()
                val isVideoIntent =
                    mime.startsWith("video/") ||
                        mime.contains("mpegurl") ||
                        mime.contains("dash+xml") ||
                        mime.contains("matroska") ||
                        isExternalVideoPlayerTarget(pkg) ||
                        isExternalVideoPlayerTarget(trimmed)

                decodeUrlCandidate(dataStr)?.let { httpData ->
                    if (isVideoIntent || isVideoFileOrStreamUrl(httpData)) {
                        return httpData
                    }
                }

                // Check Intent String extras (S.url=..., S.video_url=..., S.stream=..., etc.)
                val extras = parsedIntent.extras
                if (extras != null) {
                    for (key in STREAM_QUERY_KEYS) {
                        val extraVal = extras.getString(key) ?: extras.getString(key.uppercase())
                        decodeUrlCandidate(extraVal)?.let { candidate ->
                            if (isVideoIntent || isVideoFileOrStreamUrl(candidate)) {
                                return candidate
                            }
                        }
                    }
                }

                // Check query parameters embedded in the intent data URI
                parsedIntent.data?.let { dUri ->
                    for (key in STREAM_QUERY_KEYS) {
                        decodeUrlCandidate(dUri.getQueryParameter(key))?.let { candidate ->
                            if (isVideoIntent || isVideoFileOrStreamUrl(candidate)) {
                                return candidate
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        return null
    }

    fun launchBuiltInVideoPlayer(
        tabId: String?,
        streamUrl: String,
        contentType: String = "",
        titleHint: String = "",
        fallbackPageUrl: String = ""
    ) {
        if (!streamUrl.startsWith("http://") && !streamUrl.startsWith("https://")) return
        val pageUrl = (tabId?.let { sessionCurrentUrls[it] }).orEmpty().ifBlank { fallbackPageUrl }
        val existing = _detectedMedia.value.firstOrNull { it.url == streamUrl }
        val kind = existing?.kind ?: inferMediaKind(streamUrl, contentType)
        val headers = existing?.headers.orEmpty()

        val cleanPath = streamUrl.substringBefore("?").substringBefore("#")
        val urlFileName = cleanPath.substringAfterLast("/", "").takeIf { it.length in 3..80 }
        val resolvedTitle = titleHint.takeIf { it.isNotBlank() }
            ?: urlFileName
            ?: "Video"

        val mediaItem = DetectedMedia(
            id = existing?.id ?: UUID.randomUUID().toString(),
            url = streamUrl,
            kind = kind,
            contentType = contentType.ifBlank { existing?.contentType.orEmpty() },
            sizeBytes = existing?.sizeBytes ?: -1L,
            pageUrl = pageUrl,
            headers = headers,
            qualityLabel = existing?.qualityLabel,
            thumbnailUrl = existing?.thumbnailUrl ?: _latestPageThumbnail.value
        )
        _detectedMedia.update { current ->
            if (current.any { it.url == streamUrl }) current else (listOf(mediaItem) + current).take(40)
        }

        _popupVideoFlow.tryEmit(
            com.brow.browser.data.PopupVideoState(
                id = UUID.randomUUID().toString(),
                url = streamUrl,
                kind = kind,
                title = resolvedTitle,
                pageUrl = pageUrl,
                headers = headers,
                startPositionMs = 0L,
                startExpanded = true
            )
        )
    }

    private fun handleNonHttpNavigation(
        tabId: String,
        session: GeckoSession,
        uri: String
    ): Boolean {
        if (isInternalBrowserScheme(uri)) return false
        if (isKillSwitchBlocking()) return true

        // 1. If the external intent / player URI embeds a playable HTTP(S) video stream, play it directly in Brow!
        val extractedStream = extractHttpStreamFromExternalUri(uri)
        if (extractedStream != null && !adBlockRuleStore.isUrlBlocked(extractedStream)) {
            launchBuiltInVideoPlayer(tabId = tabId, streamUrl = extractedStream)
            return true
        }

        val currentUrl = sessionCurrentUrls[tabId].orEmpty()

        // 2. If the site is trying to kick the user out to install/open an external video player app (e.g. PlayIt, VLC, MX Player, Play Store)
        if (isExternalVideoPlayerTarget(uri)) {
            val pageMedia = _detectedMedia.value.firstOrNull()
            if (pageMedia != null && pageMedia.url.startsWith("http")) {
                launchBuiltInVideoPlayer(
                    tabId = tabId,
                    streamUrl = pageMedia.url,
                    contentType = pageMedia.contentType
                )
            } else if (currentUrl.isNotBlank() && !shouldUseChromeForUrl(currentUrl)) {
                val host = normalizeDesktopHost(BrowRepository.extractDomain(currentUrl))
                if (host.isNotBlank() && host != "other") {
                    _videoCompatGateFlow.tryEmit(
                        VideoCompatGateEvent(
                            pageUrl = currentUrl,
                            domain = host,
                            reason = "Site tried to open an external video player app"
                        )
                    )
                }
            }
            return true
        }

        // 3. For non-player intent:// links with a safe web browser_fallback_url (not Play Store / ad domain), open the web fallback
        if (uri.startsWith("intent://", ignoreCase = true) || uri.startsWith("intent:", ignoreCase = true)) {
            try {
                val parsedIntent = Intent.parseUri(uri, Intent.URI_INTENT_SCHEME)
                val fallback = decodeUrlCandidate(parsedIntent.getStringExtra("browser_fallback_url"))
                if (
                    fallback != null &&
                    !fallback.contains("play.google.com/store", ignoreCase = true) &&
                    !adBlockRuleStore.isUrlBlocked(fallback)
                ) {
                    applyDesktopModeToSession(session, fallback)
                    session.loadUri(fallback)
                    return true
                }
            } catch (_: Exception) {
            }
        }

        // Deny unknown custom schemes so GeckoView never replaces the active web page with ERROR_UNKNOWN_PROTOCOL
        return true
    }

    private fun extractFileNameFromContentDisposition(contentDisp: String): String {
        if (contentDisp.isBlank()) return ""
        val utf8Match = Regex("filename\\*=UTF-8''([^;\\s]+)", RegexOption.IGNORE_CASE).find(contentDisp)
        if (utf8Match != null) {
            return try {
                URLDecoder.decode(utf8Match.groupValues[1].trim('"', '\''), "UTF-8")
            } catch (_: Exception) {
                utf8Match.groupValues[1].trim('"', '\'')
            }
        }
        val plainMatch = Regex("filename\\s*=\\s*\"?([^\";]+)\"?", RegexOption.IGNORE_CASE).find(contentDisp)
        return plainMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }

    private fun isPlayableExternalVideoResponse(
        uri: String,
        contentType: String,
        fileName: String
    ): Boolean {
        val lowerCt = contentType.lowercase().substringBefore(";").trim()
        if (
            lowerCt.startsWith("video/") ||
            lowerCt == "application/vnd.apple.mpegurl" ||
            lowerCt == "application/x-mpegurl" ||
            lowerCt == "audio/mpegurl" ||
            lowerCt == "audio/x-mpegurl" ||
            lowerCt == "application/dash+xml" ||
            lowerCt == "application/mp4" ||
            lowerCt == "application/x-matroska"
        ) {
            return true
        }
        if (lowerCt.isBlank() || lowerCt == "application/octet-stream" || lowerCt == "binary/octet-stream") {
            if (isVideoFileOrStreamUrl(uri) || (fileName.isNotBlank() && VIDEO_FILE_EXT_REGEX.containsMatchIn(fileName))) {
                return true
            }
        }
        return false
    }

    private fun isAuthPopupUrl(uri: String, targetDomain: String): Boolean {
        val host = targetDomain.lowercase()
        val lowerUri = uri.lowercase()
        if (
            host == "accounts.google.com" ||
            host.endsWith(".accounts.google.com") ||
            host == "google.com" && (lowerUri.contains("/accounts/") || lowerUri.contains("/o/oauth") || lowerUri.contains("/gsi/")) ||
            host == "appleid.apple.com" ||
            host == "login.microsoftonline.com" ||
            host == "login.live.com" ||
            host == "auth0.com" ||
            host.endsWith(".auth0.com") ||
            host == "okta.com" ||
            host.endsWith(".okta.com") ||
            host == "accounts.youtube.com" ||
            host == "id.twitch.tv" ||
            host == "discord.com" && lowerUri.contains("/oauth") ||
            host == "github.com" && lowerUri.contains("/login") ||
            host == "facebook.com" && lowerUri.contains("/dialog/oauth")
        ) {
            return true
        }
        return lowerUri.contains("/oauth") ||
            lowerUri.contains("/openid") ||
            lowerUri.contains("/gsi/") ||
            lowerUri.contains("/auth/google") ||
            lowerUri.contains("accounts.google.com")
    }

    fun getOrCreateSession(
        tabId: String,
        openImmediately: Boolean = true,
        initialUrl: String? = null,
        onLocationChange: (url: String) -> Unit,
        onTitleChange: (title: String) -> Unit,
        onProgressChange: (progress: Int) -> Unit,
        onLoadingChange: (isLoading: Boolean) -> Unit,
        onCanGoBackChange: (Boolean) -> Unit,
        onCanGoForwardChange: (Boolean) -> Unit,
        onCreatePopupSession: (String) -> GeckoSession?,
        onCloseRequest: () -> Unit,
        onAudioPlayingChange: (Boolean) -> Unit,
        onLoadError: (url: String?, errorMessage: String) -> Unit,
        onContextMenu: (linkUrl: String?, srcUrl: String?, title: String?) -> Unit,
        onFullScreenChange: (Boolean) -> Unit
    ): GeckoSession {
        sessions[tabId]?.let { existing ->
            if (!initialUrl.isNullOrBlank()) {
                applyDesktopModeToSession(existing, initialUrl)
            }
            return existing
        }

        val initialDesktop = shouldUseDesktopForUrl(initialUrl)
        val initialUaOverride = resolveUserAgentOverrideForUrl(initialUrl, initialDesktop)
        val sessionSettingsBuilder = GeckoSessionSettings.Builder()
            .useTrackingProtection(true)
            .userAgentMode(
                if (initialDesktop) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            )
            .viewportMode(
                if (initialDesktop) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            )
        if (initialUaOverride != null) {
            sessionSettingsBuilder.userAgentOverride(initialUaOverride)
        }
        val sessionSettings = sessionSettingsBuilder.build()

        val session = GeckoSession(sessionSettings)

        val handleLocationUpdate: (GeckoSession, String?) -> Unit = { s, url ->
            if (!url.isNullOrBlank() && url != "about:blank") {
                sessionCurrentUrls[tabId] = url
                applyDesktopModeToSession(s, url)
                if (activeTabIdForExtensions == tabId && s.isOpen) {
                    try {
                        runtime.webExtensionController.setTabActive(s, true)
                    } catch (_: Exception) {
                    }
                }
                onLocationChange(url)
            }
        }

        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                handleLocationUpdate(session, url)
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                onCanGoBackChange(canGoBack)
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                onCanGoForwardChange(canGoForward)
            }

            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny> {
                val uri = request.uri
                if (handleNonHttpNavigation(tabId, session, uri)) {
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                if (uri.startsWith("http://") || uri.startsWith("https://")) {
                    if (isKillSwitchBlocking()) {
                        onBlockedByKillSwitch(uri)
                        return GeckoResult.fromValue(AllowOrDeny.DENY)
                    }
                    // Block user-trained ad domains before they can even start loading
                    if (adBlockRuleStore.isUrlBlocked(uri)) {
                        _adBlockedCount.update { it + 1 }
                        val currentUrl = sessionCurrentUrls[tabId] ?: ""
                        val currentDomain = if (currentUrl.isNotBlank()) BrowRepository.extractDomain(currentUrl) else ""
                        _popupBlockedFlow.tryEmit(
                            BlockedPopupEvent(
                                popupUrl = uri,
                                popupDomain = BrowRepository.extractDomain(uri),
                                sourceDomain = currentDomain
                            )
                        )
                        return GeckoResult.fromValue(AllowOrDeny.DENY)
                    }
                    // Apply per-site desktop/mobile + Chrome compatibility UA before main-frame navigation loads
                    if (request.target == GeckoSession.NavigationDelegate.TARGET_WINDOW_CURRENT) {
                        applyDesktopModeToSession(session, uri)
                    }
                }
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }

            override fun onNewSession(
                session: GeckoSession,
                uri: String
            ): GeckoResult<GeckoSession> {
                if (handleNonHttpNavigation(tabId, session, uri)) {
                    return GeckoResult.fromValue(null)
                }
                if (uri.startsWith("http://") || uri.startsWith("https://")) {
                    val targetDomain = BrowRepository.extractDomain(uri)
                    val currentUrl = sessionCurrentUrls[tabId] ?: ""
                    val currentDomain = if (currentUrl.isNotBlank()) BrowRepository.extractDomain(currentUrl) else ""
                    val isAuthPopup = isAuthPopupUrl(uri, targetDomain)

                    // Always block learned ad domains (never OAuth providers)
                    if (!isAuthPopup && adBlockRuleStore.isUrlBlocked(uri)) {
                        _adBlockedCount.update { it + 1 }
                        _popupBlockedFlow.tryEmit(
                            BlockedPopupEvent(
                                popupUrl = uri,
                                popupDomain = targetDomain,
                                sourceDomain = currentDomain
                            )
                        )
                        return GeckoResult.fromValue(null)
                    }

                    // Block unwanted cross-domain popups unless user allowed popups on this site or it's an OAuth/Sign-In popup
                    if (
                        !isAuthPopup &&
                        adBlockRuleStore.blockPopups.value &&
                        currentDomain.isNotBlank() &&
                        !adBlockRuleStore.isPopupOriginAllowed(currentDomain) &&
                        targetDomain != currentDomain &&
                        !targetDomain.endsWith(".$currentDomain")
                    ) {
                        _adBlockedCount.update { it + 1 }
                        _popupBlockedFlow.tryEmit(
                            BlockedPopupEvent(
                                popupUrl = uri,
                                popupDomain = targetDomain,
                                sourceDomain = currentDomain
                            )
                        )
                        return GeckoResult.fromValue(null)
                    }
                }
                // Return a real connected GeckoSession so window.opener (Google Sign-In / OAuth) works natively!
                val childSession = onCreatePopupSession(uri)
                return GeckoResult.fromValue(childSession)
            }

            override fun onLoadError(
                session: GeckoSession,
                uri: String?,
                error: WebRequestError
            ): GeckoResult<String> {
                if (!uri.isNullOrBlank() && error.code == WebRequestError.ERROR_UNKNOWN_PROTOCOL) {
                    handleNonHttpNavigation(tabId, session, uri)
                    return GeckoResult.fromValue(null)
                }
                val reason = when (error.code) {
                    WebRequestError.ERROR_UNKNOWN_HOST -> "DNS lookup failed — host not found (ERROR_UNKNOWN_HOST)"
                    WebRequestError.ERROR_NET_TIMEOUT -> "Connection timed out (ERROR_NET_TIMEOUT)"
                    WebRequestError.ERROR_NET_INTERRUPT -> "Network connection interrupted (ERROR_NET_INTERRUPT)"
                    WebRequestError.ERROR_CONNECTION_REFUSED -> "Connection refused (ERROR_CONNECTION_REFUSED)"
                    WebRequestError.ERROR_SECURITY_SSL,
                    WebRequestError.ERROR_SECURITY_BAD_CERT -> "SSL/TLS security error (code ${error.code})"
                    else -> "Page failed to load (code ${error.code})"
                }
                onLoadError(uri, reason)
                return GeckoResult.fromValue(null)
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                if (!title.isNullOrBlank()) {
                    onTitleChange(title)
                }
            }

            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                try {
                    response.body?.close()
                } catch (_: Exception) {
                }
                val respUri = response.uri
                if (!respUri.startsWith("http://") && !respUri.startsWith("https://")) return
                val contentType = response.headers.entries
                    .firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }
                    ?.value.orEmpty()
                val contentDisp = response.headers.entries
                    .firstOrNull { it.key.equals("Content-Disposition", ignoreCase = true) }
                    ?.value.orEmpty()
                val fileName = extractFileNameFromContentDisposition(contentDisp)
                if (isPlayableExternalVideoResponse(respUri, contentType, fileName)) {
                    onLoadingChange(false)
                    launchBuiltInVideoPlayer(
                        tabId = tabId,
                        streamUrl = respUri,
                        contentType = contentType,
                        titleHint = fileName
                    )
                }
            }

            override fun onContextMenu(
                session: GeckoSession,
                screenX: Int,
                screenY: Int,
                element: GeckoSession.ContentDelegate.ContextElement
            ) {
                val link = element.linkUri?.takeIf { it.isNotBlank() }
                val src = element.srcUri?.takeIf { it.isNotBlank() }
                // Long-pressing a video reveals the in-frame video pills instead of the link context menu
                if (element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_VIDEO && link == null) {
                    return
                }
                onContextMenu(link, src, element.title?.takeIf { it.isNotBlank() })
            }

            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                onFullScreenChange(fullScreen)
            }

            override fun onCloseRequest(session: GeckoSession) {
                onCloseRequest()
            }

            override fun onCrash(session: GeckoSession) {
                deadSessions.add(tabId)
                if (activeTabIdForExtensions == tabId) {
                    recoverSessionIfNeeded(tabId)
                }
            }

            override fun onKill(session: GeckoSession) {
                deadSessions.add(tabId)
                if (activeTabIdForExtensions == tabId) {
                    recoverSessionIfNeeded(tabId)
                }
            }
        }

        session.mediaSessionDelegate = object : MediaSession.Delegate {
            override fun onActivated(session: GeckoSession, mediaSession: MediaSession) {
                activeMediaSessions[tabId] = mediaSession
            }

            override fun onPlay(session: GeckoSession, mediaSession: MediaSession) {
                activeMediaSessions[tabId] = mediaSession
                onAudioPlayingChange(true)
            }

            override fun onPause(session: GeckoSession, mediaSession: MediaSession) {
                activeMediaSessions[tabId] = mediaSession
                onAudioPlayingChange(false)
            }

            override fun onStop(session: GeckoSession, mediaSession: MediaSession) {
                onAudioPlayingChange(false)
            }

            override fun onDeactivated(session: GeckoSession, mediaSession: MediaSession) {
                activeMediaSessions.remove(tabId)
                onAudioPlayingChange(false)
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    handleLocationUpdate(session, url)
                }
                onLoadingChange(true)
                onAudioPlayingChange(false)
                clearDetectedMedia()
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                onLoadingChange(false)
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                onProgressChange(progress)
            }
        }

        session.permissionDelegate = object : GeckoSession.PermissionDelegate {
            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: GeckoSession.PermissionDelegate.ContentPermission
            ): GeckoResult<Int> {
                return when (perm.permission) {
                    GeckoSession.PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS,
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE,
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE,
                    GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS -> {
                        GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                    }
                    else -> {
                        GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                    }
                }
            }
        }

        session.promptDelegate = object : GeckoSession.PromptDelegate {
            private fun showPrompt(
                basePrompt: GeckoSession.PromptDelegate.BasePrompt,
                buildRequest: (onDone: () -> Unit) -> WebPromptRequest
            ) {
                val prev = _activeWebPrompt.value
                if (prev != null) {
                    try { prev.dismiss() } catch (_: Exception) {}
                }
                lateinit var req: WebPromptRequest
                req = buildRequest {
                    if (_activeWebPrompt.value?.id == req.id) {
                        _activeWebPrompt.value = null
                    }
                }
                basePrompt.setDelegate(object : GeckoSession.PromptDelegate.PromptInstanceDelegate {
                    override fun onPromptDismiss(prompt: GeckoSession.PromptDelegate.BasePrompt) {
                        if (_activeWebPrompt.value?.id == req.id) {
                            _activeWebPrompt.value = null
                        }
                    }
                })
                _activeWebPrompt.value = req
            }

            override fun onChoicePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.ChoicePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val res = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                showPrompt(prompt) { onDone ->
                    WebPromptRequest.Choice(prompt = prompt, result = res, onDone = onDone)
                }
                return res
            }

            override fun onAlertPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.AlertPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val res = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                showPrompt(prompt) { onDone ->
                    WebPromptRequest.Alert(prompt = prompt, result = res, onDone = onDone)
                }
                return res
            }

            override fun onButtonPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.ButtonPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val res = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                showPrompt(prompt) { onDone ->
                    WebPromptRequest.Confirm(prompt = prompt, result = res, onDone = onDone)
                }
                return res
            }

            override fun onTextPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.TextPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val res = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                showPrompt(prompt) { onDone ->
                    WebPromptRequest.TextInput(prompt = prompt, result = res, onDone = onDone)
                }
                return res
            }

            override fun onDateTimePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.DateTimePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val res = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                showPrompt(prompt) { onDone ->
                    WebPromptRequest.DateTime(prompt = prompt, result = res, onDone = onDone)
                }
                return res
            }

            override fun onColorPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.ColorPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val res = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                showPrompt(prompt) { onDone ->
                    WebPromptRequest.ColorPicker(prompt = prompt, result = res, onDone = onDone)
                }
                return res
            }
        }

        sessions[tabId] = session
        if (openImmediately) {
            session.open(runtime)
            session.setActive(true)
            setActiveTab(tabId)
        }
        return session
    }

    fun getSession(tabId: String): GeckoSession? = sessions[tabId]

    fun closeSession(tabId: String) {
        sessionCurrentUrls.remove(tabId)
        sessions.remove(tabId)?.let { session ->
            try {
                runtime.webExtensionController.setTabActive(session, false)
            } catch (_: Exception) {
            }
            session.close()
        }
        if (activeTabIdForExtensions == tabId) {
            activeTabIdForExtensions = null
        }
    }

    companion object {
        const val UBLOCK_ID = "uBlock0@raymondhill.net"
        const val ADGUARD_ID = "adguardadblocker@adguard.com"
        const val UBLOCK_XPI_URL = "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi"
        const val ADGUARD_XPI_URL = "https://addons.mozilla.org/firefox/downloads/latest/adguard-adblocker/latest.xpi"

        const val CHROME_MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
        const val CHROME_DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
        const val GECKO_MOBILE_UA =
            "Mozilla/5.0 (Android 14; Mobile; rv:140.0) Gecko/140.0 Firefox/140.0"
        const val GECKO_DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64; rv:140.0) Gecko/20100101 Firefox/140.0"

        private val VIDEO_FILE_EXT_REGEX =
            Regex("\\.(mp4|mkv|webm|mov|m4v|avi|flv|ts|m2ts|3gp|m3u8|mpd)(\\?|\$|#|\")", RegexOption.IGNORE_CASE)

        private val STREAM_QUERY_KEYS = listOf(
            "url",
            "video_url",
            "video",
            "stream",
            "stream_url",
            "src",
            "file",
            "media",
            "link",
            "play",
            "v",
            "u"
        )

        private val EXTERNAL_PLAYER_KEYWORDS = listOf(
            "org.videolan.vlc",
            "com.mxtech.videoplayer",
            "com.playit.videoplayer",
            "com.brouken.player",
            "com.kmplayer",
            "com.olimsoft.android.oplayer",
            "is.xyz.mpv",
            "video.player",
            "player.video",
            "videoplayer",
            "mxplayer",
            "playit",
            "nplayer",
            "potplayer",
            "vlc://"
        )
    }
}

sealed class WebPromptRequest {
    abstract val id: String
    abstract fun dismiss()

    class Choice(
        override val id: String = UUID.randomUUID().toString(),
        val prompt: GeckoSession.PromptDelegate.ChoicePrompt,
        private val result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>,
        private val onDone: () -> Unit
    ) : WebPromptRequest() {
        fun confirmSingle(choiceId: String) {
            if (!prompt.isComplete) result.complete(prompt.confirm(choiceId))
            onDone()
        }

        fun confirmMultiple(choiceIds: Array<String>) {
            if (!prompt.isComplete) result.complete(prompt.confirm(choiceIds))
            onDone()
        }

        override fun dismiss() {
            if (!prompt.isComplete) result.complete(prompt.dismiss())
            onDone()
        }
    }

    class Alert(
        override val id: String = UUID.randomUUID().toString(),
        val prompt: GeckoSession.PromptDelegate.AlertPrompt,
        private val result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>,
        private val onDone: () -> Unit
    ) : WebPromptRequest() {
        override fun dismiss() {
            if (!prompt.isComplete) result.complete(prompt.dismiss())
            onDone()
        }
    }

    class Confirm(
        override val id: String = UUID.randomUUID().toString(),
        val prompt: GeckoSession.PromptDelegate.ButtonPrompt,
        private val result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>,
        private val onDone: () -> Unit
    ) : WebPromptRequest() {
        fun confirm(positive: Boolean) {
            val type = if (positive) {
                GeckoSession.PromptDelegate.ButtonPrompt.Type.POSITIVE
            } else {
                GeckoSession.PromptDelegate.ButtonPrompt.Type.NEGATIVE
            }
            if (!prompt.isComplete) result.complete(prompt.confirm(type))
            onDone()
        }

        override fun dismiss() {
            if (!prompt.isComplete) result.complete(prompt.dismiss())
            onDone()
        }
    }

    class TextInput(
        override val id: String = UUID.randomUUID().toString(),
        val prompt: GeckoSession.PromptDelegate.TextPrompt,
        private val result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>,
        private val onDone: () -> Unit
    ) : WebPromptRequest() {
        fun confirm(text: String) {
            if (!prompt.isComplete) result.complete(prompt.confirm(text))
            onDone()
        }

        override fun dismiss() {
            if (!prompt.isComplete) result.complete(prompt.dismiss())
            onDone()
        }
    }

    class DateTime(
        override val id: String = UUID.randomUUID().toString(),
        val prompt: GeckoSession.PromptDelegate.DateTimePrompt,
        private val result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>,
        private val onDone: () -> Unit
    ) : WebPromptRequest() {
        fun confirm(value: String) {
            if (!prompt.isComplete) result.complete(prompt.confirm(value))
            onDone()
        }

        override fun dismiss() {
            if (!prompt.isComplete) result.complete(prompt.dismiss())
            onDone()
        }
    }

    class ColorPicker(
        override val id: String = UUID.randomUUID().toString(),
        val prompt: GeckoSession.PromptDelegate.ColorPrompt,
        private val result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>,
        private val onDone: () -> Unit
    ) : WebPromptRequest() {
        fun confirm(hexColor: String) {
            if (!prompt.isComplete) result.complete(prompt.confirm(hexColor))
            onDone()
        }

        override fun dismiss() {
            if (!prompt.isComplete) result.complete(prompt.dismiss())
            onDone()
        }
    }
}

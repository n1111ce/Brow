package com.brow.browser.engine

import android.content.Context
import android.util.Log
import com.brow.browser.data.DetectedMedia
import com.brow.browser.data.MediaKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.WebExtension
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class GeckoEngineManager(
    context: Context,
    private val isKillSwitchBlocking: () -> Boolean,
    private val onBlockedByKillSwitch: (String) -> Unit
) {
    private val appContext = context.applicationContext

    val runtime: GeckoRuntime

    private val sessions = ConcurrentHashMap<String, GeckoSession>()
    private var nativePort: WebExtension.Port? = null

    private var adBlockEnabled: Boolean = true
    private var killSwitchActive: Boolean = true
    private var vpnConnected: Boolean = false

    private val _adBlockedCount = MutableStateFlow(0)
    val adBlockedCount: StateFlow<Int> = _adBlockedCount.asStateFlow()

    private val _detectedMedia = MutableStateFlow<List<DetectedMedia>>(emptyList())
    val detectedMedia: StateFlow<List<DetectedMedia>> = _detectedMedia.asStateFlow()

    init {
        val cbSettings = ContentBlocking.Settings.Builder()
            .antiTracking(ContentBlocking.AntiTracking.STRICT)
            .safeBrowsing(ContentBlocking.SafeBrowsing.DEFAULT)
            .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
            .enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.STRICT)
            .build()

        val settings = GeckoRuntimeSettings.Builder()
            .contentBlocking(cbSettings)
            .javaScriptEnabled(true)
            .preferredColorScheme(GeckoRuntimeSettings.COLOR_SCHEME_DARK)
            .automaticFontSizeAdjustment(false)
            .fontInflation(false)
            .consoleOutput(false)
            .build()

        runtime = GeckoRuntime.create(appContext, settings)
        installCoreExtension()
    }

    private fun installCoreExtension() {
        try {
            runtime.webExtensionController
                .installBuiltIn("resource://android/assets/extensions/brow-core/")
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
                val item = DetectedMedia(
                    id = UUID.randomUUID().toString(),
                    url = url,
                    kind = kind,
                    contentType = json.optString("contentType", ""),
                    sizeBytes = json.optLong("sizeBytes", -1L),
                    pageUrl = json.optString("pageUrl", ""),
                    headers = headers
                )
                _detectedMedia.update { current ->
                    if (current.any { it.url == item.url }) current
                    else (listOf(item) + current).take(30)
                }
            }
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
        try {
            nativePort?.postMessage(JSONObject().put("type", "resetMedia"))
        } catch (_: Exception) {
        }
    }

    private fun pushConfigToExtension() {
        val port = nativePort ?: return
        try {
            val payload = JSONObject().apply {
                put("type", "config")
                put("adBlockEnabled", adBlockEnabled)
                put("killSwitchActive", killSwitchActive)
                put("vpnConnected", vpnConnected)
            }
            port.postMessage(payload)
        } catch (_: Exception) {
        }
    }

    fun getOrCreateSession(
        tabId: String,
        onLocationChange: (url: String) -> Unit,
        onTitleChange: (title: String) -> Unit,
        onProgressChange: (progress: Int) -> Unit,
        onLoadingChange: (isLoading: Boolean) -> Unit,
        onCanGoBackChange: (Boolean) -> Unit,
        onCanGoForwardChange: (Boolean) -> Unit,
        onNewTabRequest: (String) -> Unit,
        onLoadError: (url: String?, errorMessage: String) -> Unit
    ): GeckoSession {
        sessions[tabId]?.let { return it }

        val sessionSettings = GeckoSessionSettings.Builder()
            .useTrackingProtection(true)
            .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
            .viewportMode(GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
            .build()

        val session = GeckoSession(sessionSettings)

        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                if (!url.isNullOrBlank() && url != "about:blank") {
                    onLocationChange(url)
                }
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
                if ((uri.startsWith("http://") || uri.startsWith("https://")) && isKillSwitchBlocking()) {
                    onBlockedByKillSwitch(uri)
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }

            override fun onNewSession(
                session: GeckoSession,
                uri: String
            ): GeckoResult<GeckoSession> {
                onNewTabRequest(uri)
                return GeckoResult.fromValue(null)
            }

            override fun onLoadError(
                session: GeckoSession,
                uri: String?,
                error: org.mozilla.geckoview.WebRequestError
            ): GeckoResult<String> {
                onLoadError(uri, "Page failed to load (code ${error.code})")
                return GeckoResult.fromValue(null)
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                if (!title.isNullOrBlank()) {
                    onTitleChange(title)
                }
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                onLoadingChange(true)
                clearDetectedMedia()
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                onLoadingChange(false)
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                onProgressChange(progress)
            }
        }

        session.open(runtime)
        sessions[tabId] = session
        return session
    }

    fun getSession(tabId: String): GeckoSession? = sessions[tabId]

    fun closeSession(tabId: String) {
        sessions.remove(tabId)?.close()
    }
}

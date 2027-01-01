package com.brow.browser.vpn

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.brow.browser.data.VpnStatus
import com.brow.browser.data.VpnUiState
import com.wireguard.android.backend.BackendException
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.BadConfigException
import com.wireguard.config.Config
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.StringReader
import java.util.Collections
import java.util.Locale
import java.util.concurrent.TimeUnit

private data class TraceInfo(
    val ip: String?,
    val countryLabel: String,
    val colo: String?,
    val warpActive: Boolean,
    val summary: String
)

class WarpVpnManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val registration = WarpRegistration(context)
    private val prefs = context.getSharedPreferences("brow_vpn_settings", Context.MODE_PRIVATE)
    private val backend: GoBackend by lazy { GoBackend(context.applicationContext) }
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _state = MutableStateFlow(
        VpnUiState(
            status = VpnStatus.DISCONNECTED,
            killSwitchEnabled = prefs.getBoolean("kill_switch", true),
            statusMessage = "Tap to encrypt traffic",
            isCustomConfig = registration.getSavedProfile()?.customConfig != null
        )
    )
    val state: StateFlow<VpnUiState> = _state.asStateFlow()

    @Volatile
    private var isVerifyingHandshake = false

    @Volatile
    private var internalTunnelUp = false

    private val activeSystemVpnNetworks = Collections.synchronizedSet(mutableSetOf<Network>())
    private var connectJob: Job? = null
    private var externalTraceJob: Job? = null

    private val tunnel = object : Tunnel {
        override fun getName(): String = "brow_warp"
        override fun onStateChange(newState: Tunnel.State) {
            internalTunnelUp = (newState == Tunnel.State.UP)
            if (newState == Tunnel.State.DOWN && !isVerifyingHandshake) {
                if (hasActiveExternalSystemVpn()) {
                    markExternalVpnConnected()
                } else {
                    _state.update { current ->
                        current.copy(
                            status = VpnStatus.DISCONNECTED,
                            isExternalVpn = false,
                            statusMessage = "Tap to encrypt traffic",
                            exitIp = null,
                            exitCountry = null,
                            exitColo = null,
                            warpActive = false,
                            connectProgress = null,
                            elapsedSeconds = 0
                        )
                    }
                }
            }
        }
    }

    private val vpnNetworkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            activeSystemVpnNetworks.add(network)
            syncExternalVpnState()
        }

        override fun onLost(network: Network) {
            activeSystemVpnNetworks.remove(network)
            syncExternalVpnState()
        }
    }

    init {
        registerExternalVpnMonitor()
    }

    private fun registerExternalVpnMonitor() {
        val cm = connectivityManager ?: return
        try {
            // Seed with any already-active system VPN (e.g., 1.1.1.1 app already connected before Brow launched)
            @Suppress("DEPRECATION")
            cm.allNetworks.forEach { net ->
                val caps = cm.getNetworkCapabilities(net)
                if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) {
                    activeSystemVpnNetworks.add(net)
                }
            }
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()
            cm.registerNetworkCallback(request, vpnNetworkCallback)
            syncExternalVpnState()
        } catch (_: Exception) {
        }
    }

    private fun hasActiveExternalSystemVpn(): Boolean {
        if (internalTunnelUp || isVerifyingHandshake) return false
        if (activeSystemVpnNetworks.isNotEmpty()) return true
        val cm = connectivityManager ?: return false
        return try {
            val activeNet = cm.activeNetwork
            val caps = activeNet?.let { cm.getNetworkCapabilities(it) }
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        } catch (_: Exception) {
            false
        }
    }

    private fun syncExternalVpnState() {
        if (internalTunnelUp || isVerifyingHandshake) return
        if (hasActiveExternalSystemVpn()) {
            markExternalVpnConnected()
        } else if (_state.value.isExternalVpn) {
            externalTraceJob?.cancel()
            externalTraceJob = null
            _state.update { current ->
                current.copy(
                    status = VpnStatus.DISCONNECTED,
                    isExternalVpn = false,
                    endpoint = registration.getSavedProfile()?.endpoint ?: WarpRegistration.DEFAULT_WARP_ENDPOINT,
                    statusMessage = "Tap to encrypt traffic",
                    exitIp = null,
                    exitCountry = null,
                    exitColo = null,
                    warpActive = false,
                    connectProgress = null,
                    elapsedSeconds = 0
                )
            }
        }
    }

    private fun markExternalVpnConnected() {
        val alreadyExternal = _state.value.isExternalVpn && _state.value.status == VpnStatus.CONNECTED
        if (!alreadyExternal) {
            _state.update { current ->
                current.copy(
                    status = VpnStatus.CONNECTED,
                    isExternalVpn = true,
                    endpoint = "System VPN",
                    statusMessage = "Protected via System VPN",
                    connectProgress = null,
                    elapsedSeconds = 0
                )
            }
            externalTraceJob?.cancel()
            externalTraceJob = scope.launch {
                val trace = fetchTraceOnce(requireWarpFlag = false)
                if (trace != null && _state.value.isExternalVpn && !internalTunnelUp) {
                    _state.update { current ->
                        current.copy(
                            exitIp = trace.ip,
                            exitCountry = trace.countryLabel,
                            exitColo = trace.colo,
                            warpActive = trace.warpActive,
                            statusMessage = "System VPN · ${trace.summary}"
                        )
                    }
                }
            }
        }
    }

    fun prepareVpnIntent(): Intent? {
        if (hasActiveExternalSystemVpn()) return null
        return GoBackend.VpnService.prepare(context)
    }

    fun isConnected(): Boolean = _state.value.status == VpnStatus.CONNECTED

    fun isBlockingTraffic(): Boolean = _state.value.killSwitchEnabled && !isConnected()

    fun setKillSwitchEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("kill_switch", enabled).apply()
        _state.update { it.copy(killSwitchEnabled = enabled) }
    }

    fun saveCustomWireGuardConfig(configIni: String) {
        registration.saveCustomConfig(configIni)
        _state.update {
            it.copy(
                isCustomConfig = true,
                endpoint = "Custom WireGuard",
                statusMessage = "Custom profile ready · Tap Connect"
            )
        }
    }

    fun resetToAutoWarp() {
        disconnect()
        registration.resetProfile()
        _state.update {
            it.copy(
                isCustomConfig = false,
                endpoint = WarpRegistration.DEFAULT_WARP_ENDPOINT,
                statusMessage = "Restored automatic Cloudflare WARP"
            )
        }
    }

    fun connect() {
        if (hasActiveExternalSystemVpn()) {
            markExternalVpnConnected()
            return
        }
        val currentStatus = _state.value.status
        if (connectJob?.isActive == true || currentStatus == VpnStatus.CONNECTING || currentStatus == VpnStatus.REGISTERING) return

        connectJob = scope.launch {
            isVerifyingHandshake = true
            val startMs = System.currentTimeMillis()
            val tickerJob = launch {
                while (isActive) {
                    val elapsed = ((System.currentTimeMillis() - startMs) / 1000L).toInt()
                    _state.update { it.copy(elapsedSeconds = elapsed) }
                    delay(1000L)
                }
            }
            try {
                _state.update {
                    it.copy(
                        status = VpnStatus.REGISTERING,
                        isExternalVpn = false,
                        connectProgress = 0.10f,
                        elapsedSeconds = 0,
                        statusMessage = "Preparing secure profile…"
                    )
                }

                val profileResult = registration.getOrRegisterProfile()
                val profile = profileResult.getOrElse { err ->
                    _state.update {
                        it.copy(
                            status = VpnStatus.ERROR,
                            isExternalVpn = false,
                            connectProgress = null,
                            elapsedSeconds = 0,
                            statusMessage = "Profile unavailable · ${err.message ?: "Check connection"}"
                        )
                    }
                    return@launch
                }

                // Build ordered candidate endpoints (saved working endpoint first, then standard + non-VPN alternate WARP ports)
                val endpointsToTry = if (profile.customConfig != null) {
                    listOf(profile.endpoint)
                } else {
                    (listOf(profile.endpoint) + WarpRegistration.FALLBACK_ENDPOINTS).distinct()
                }

                val totalEndpoints = endpointsToTry.size.coerceAtLeast(1)
                var lastErrorMsg = "UDP blocked or unreachable on this network"
                var sawAnyRx = false
                for ((idx, endpoint) in endpointsToTry.withIndex()) {
                    val portLabel = endpoint.substringAfterLast(":", endpoint)
                    val epStartProgress = 0.18f + (idx.toFloat() / totalEndpoints) * 0.76f
                    val epSpan = 0.76f / totalEndpoints

                    _state.update {
                        it.copy(
                            status = VpnStatus.CONNECTING,
                            isExternalVpn = false,
                            endpoint = endpoint,
                            isCustomConfig = profile.customConfig != null,
                            connectProgress = epStartProgress,
                            statusMessage = "Opening tunnel on :$portLabel (${idx + 1}/$totalEndpoints)…"
                        )
                    }

                    try {
                        // Cleanly tear down any previous attempt
                        try {
                            backend.setState(tunnel, Tunnel.State.DOWN, null)
                        } catch (_: Exception) {
                        }

                        val ini = profile.toWireGuardIni(
                            packageName = context.packageName,
                            overrideEndpoint = if (profile.customConfig == null) endpoint else null
                        )
                        val wgConfig = Config.parse(BufferedReader(StringReader(ini)))
                        val upState = backend.setState(tunnel, Tunnel.State.UP, wgConfig)
                        if (upState != Tunnel.State.UP) {
                            lastErrorMsg = "Port $portLabel unavailable"
                            continue
                        }

                        // Verify real WireGuard handshake + DNS + warp=on inside the tunnel!
                        val requireWarpFlag = profile.customConfig == null
                        val trace = verifyTunnelDnsAndTrace(
                            requireWarpFlag = requireWarpFlag,
                            onProbeUpdate = { attempt, totalProbes, note ->
                                val rx = try { backend.getStatistics(tunnel).totalRx() } catch (_: Exception) { 0L }
                                val tx = try { backend.getStatistics(tunnel).totalTx() } catch (_: Exception) { 0L }
                                if (rx > 0L) sawAnyRx = true
                                val frac = (epStartProgress + epSpan * (attempt.toFloat() / totalProbes.toFloat())).coerceAtMost(0.96f)
                                val trafficLabel = if (rx > 0) "${rx} B in" else "${tx} B sent"
                                val detail = if (note != null) " · $note" else ""
                                _state.update {
                                    it.copy(
                                        connectProgress = frac,
                                        statusMessage = "Testing :$portLabel ($attempt/$totalProbes · $trafficLabel)$detail"
                                    )
                                }
                            },
                            hasReceivedBytes = {
                                val rx = try { backend.getStatistics(tunnel).totalRx() } catch (_: Exception) { 0L }
                                if (rx > 0L) sawAnyRx = true
                                rx > 0L
                            }
                        )
                        if (trace != null) {
                            if (profile.customConfig == null) {
                                registration.saveWorkingEndpoint(endpoint)
                            }
                            _state.update {
                                it.copy(
                                    status = VpnStatus.CONNECTED,
                                    isExternalVpn = false,
                                    endpoint = endpoint,
                                    exitIp = trace.ip,
                                    exitCountry = trace.countryLabel,
                                    exitColo = trace.colo,
                                    warpActive = trace.warpActive,
                                    connectProgress = null,
                                    elapsedSeconds = 0,
                                    statusMessage = trace.summary
                                )
                            }
                            return@launch
                        } else {
                            val rx = try { backend.getStatistics(tunnel).totalRx() } catch (_: Exception) { 0L }
                            if (rx > 0L) sawAnyRx = true
                            lastErrorMsg = if (rx == 0L) "No response on :$portLabel" else "Route unverified on :$portLabel"
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: BadConfigException) {
                        _state.update {
                            it.copy(
                                status = VpnStatus.ERROR,
                                isExternalVpn = false,
                                connectProgress = null,
                                elapsedSeconds = 0,
                                statusMessage = "Config error: ${e.section}.${e.location} (${e.reason})"
                            )
                        }
                        return@launch
                    } catch (e: BackendException) {
                        _state.update {
                            it.copy(
                                status = VpnStatus.ERROR,
                                isExternalVpn = false,
                                connectProgress = null,
                                elapsedSeconds = 0,
                                statusMessage = "VPN backend error: ${e.reason}"
                            )
                        }
                        return@launch
                    } catch (e: Exception) {
                        lastErrorMsg = e.message ?: e.javaClass.simpleName
                    }
                }

                // All endpoints failed handshake — cleanly shut down dead TUN so DNS isn't blackholed
                try {
                    backend.setState(tunnel, Tunnel.State.DOWN, null)
                } catch (_: Exception) {
                }
                val finalMessage = if (!sawAnyRx && profile.customConfig == null) {
                    "WireGuard UDP blocked on this Wi-Fi · Use 1.1.1.1 app (auto-detected)"
                } else {
                    "Could not connect · $lastErrorMsg"
                }
                _state.update {
                    it.copy(
                        status = VpnStatus.ERROR,
                        isExternalVpn = false,
                        connectProgress = null,
                        elapsedSeconds = 0,
                        statusMessage = finalMessage
                    )
                }
            } catch (_: CancellationException) {
                // User canceled connection attempt cleanly
            } finally {
                tickerJob.cancel()
                isVerifyingHandshake = false
                if (!internalTunnelUp && hasActiveExternalSystemVpn()) {
                    markExternalVpnConnected()
                }
            }
        }
    }

    private suspend fun verifyTunnelDnsAndTrace(
        requireWarpFlag: Boolean,
        onProbeUpdate: (attempt: Int, total: Int, note: String?) -> Unit,
        hasReceivedBytes: () -> Boolean
    ): TraceInfo? {
        // Give Android's VpnService route table time to bind to our UID, then verify
        // real DNS + HTTPS + warp=on using a fresh non-pooled client with tight timeouts.
        val freshHttp = OkHttpClient.Builder()
            .connectionPool(okhttp3.ConnectionPool(0, 1, TimeUnit.SECONDS))
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .build()

        val delaysMs = longArrayOf(600L, 800L, 1000L, 1200L)
        val total = delaysMs.size
        var lastNote: String? = null
        for ((index, waitMs) in delaysMs.withIndex()) {
            onProbeUpdate(index + 1, total, lastNote)
            delay(waitMs)
            val result = executeTraceRequest(freshHttp, requireWarpFlag)
            if (result.first != null) return result.first
            lastNote = result.second
            // Fast-fail: if 0 bytes received after 2 probes (~2.5–4s), this UDP port is blocked by firewall
            if (index >= 1 && !hasReceivedBytes()) {
                return null
            }
        }
        return null
    }

    private fun fetchTraceOnce(requireWarpFlag: Boolean): TraceInfo? {
        val freshHttp = OkHttpClient.Builder()
            .connectionPool(okhttp3.ConnectionPool(0, 1, TimeUnit.SECONDS))
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .build()
        return executeTraceRequest(freshHttp, requireWarpFlag).first
    }

    private fun executeTraceRequest(client: OkHttpClient, requireWarpFlag: Boolean): Pair<TraceInfo?, String?> {
        return try {
            val req = Request.Builder()
                .url("https://www.cloudflare.com/cdn-cgi/trace")
                .header("User-Agent", "Brow-Android")
                .header("Connection", "close")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string() ?: ""
                    val kv = body.lineSequence()
                        .mapNotNull { line ->
                            val idx = line.indexOf('=')
                            if (idx > 0) line.substring(0, idx) to line.substring(idx + 1).trim() else null
                        }.toMap()
                    val ip = kv["ip"]
                    val locCode = kv["loc"]?.uppercase(Locale.US)
                    val colo = kv["colo"]
                    val warpFlag = kv["warp"]?.equals("on", ignoreCase = true) == true ||
                        kv["warp"]?.equals("plus", ignoreCase = true) == true

                    // CRITICAL: Never accept warp=off (ISP IP bypass) when verifying Brow's own WARP tunnel!
                    if (requireWarpFlag && !warpFlag) {
                        return null to "direct route"
                    }

                    val countryLabel = if (!locCode.isNullOrBlank() && locCode.length == 2) {
                        val flag = countryCodeToFlag(locCode)
                        val name = Locale("", locCode).getDisplayCountry(Locale.ENGLISH).ifBlank { locCode }
                        "$flag $name"
                    } else {
                        "Encrypted"
                    }
                    val summary = buildString {
                        append(countryLabel)
                        if (!colo.isNullOrBlank()) append(" · $colo")
                        if (!ip.isNullOrBlank()) append(" · $ip")
                    }
                    TraceInfo(ip, countryLabel, colo, warpFlag, summary) to null
                } else {
                    null to "HTTP ${resp.code}"
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null to "retrying"
        }
    }

    fun disconnect() {
        connectJob?.cancel()
        connectJob = null
        scope.launch {
            try {
                backend.setState(tunnel, Tunnel.State.DOWN, null)
            } catch (_: Exception) {
            }
            if (hasActiveExternalSystemVpn()) {
                markExternalVpnConnected()
            } else {
                _state.update {
                    it.copy(
                        status = VpnStatus.DISCONNECTED,
                        isExternalVpn = false,
                        statusMessage = "Tap to encrypt traffic",
                        exitIp = null,
                        exitCountry = null,
                        exitColo = null,
                        warpActive = false,
                        connectProgress = null,
                        elapsedSeconds = 0
                    )
                }
            }
        }
    }

    private fun countryCodeToFlag(code: String): String {
        val first = Character.codePointAt(code, 0) - 0x41 + 0x1F1E6
        val second = Character.codePointAt(code, 1) - 0x41 + 0x1F1E6
        return String(Character.toChars(first)) + String(Character.toChars(second))
    }
}

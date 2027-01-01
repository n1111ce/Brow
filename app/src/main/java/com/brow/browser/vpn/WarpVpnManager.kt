package com.brow.browser.vpn

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import com.brow.browser.data.VpnStatus
import com.brow.browser.data.VpnUiState
import com.brow.browser.vpn.masque.Masque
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

private sealed class ConnectCandidate {
    data class WireGuard(val endpoint: String) : ConnectCandidate()
    data class MasqueH3(val sni: String = "") : ConnectCandidate()
    data class MasqueH2(val sni: String = "") : ConnectCandidate()
}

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
    private var internalWgUp = false

    @Volatile
    private var internalMasqueUp = false

    private val activeSystemVpnNetworks = Collections.synchronizedSet(mutableSetOf<Network>())
    private var connectJob: Job? = null
    private var externalTraceJob: Job? = null

    private val isAnyInternalTunnelUp: Boolean
        get() = internalWgUp || internalMasqueUp || MasqueVpnService.isTunnelRunning

    private val tunnel = object : Tunnel {
        override fun getName(): String = "brow_warp"
        override fun onStateChange(newState: Tunnel.State) {
            internalWgUp = (newState == Tunnel.State.UP)
            if (newState == Tunnel.State.DOWN && !isVerifyingHandshake && !internalMasqueUp) {
                handleInternalTunnelDown()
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
        MasqueVpnService.onTunnelRevoked = {
            internalMasqueUp = false
            if (!isVerifyingHandshake && !internalWgUp) {
                handleInternalTunnelDown()
            }
        }
        registerExternalVpnMonitor()
    }

    private fun handleInternalTunnelDown() {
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

    private fun registerExternalVpnMonitor() {
        val cm = connectivityManager ?: return
        try {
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
        if (isAnyInternalTunnelUp || isVerifyingHandshake) return false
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
        if (isAnyInternalTunnelUp || isVerifyingHandshake) return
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
                if (trace != null && _state.value.isExternalVpn && !isAnyInternalTunnelUp) {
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
        return VpnService.prepare(context)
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

    private fun stopAllInternalTunnels() {
        internalMasqueUp = false
        try {
            MasqueVpnService.stopTunnel(context)
        } catch (_: Exception) {
        }
        internalWgUp = false
        try {
            backend.setState(tunnel, Tunnel.State.DOWN, null)
        } catch (_: Exception) {
        }
    }

    private fun buildCandidatePlan(profile: WarpProfile): List<ConnectCandidate> {
        if (profile.customConfig != null) {
            return listOf(ConnectCandidate.WireGuard(profile.endpoint))
        }
        val wgEndpoints = (listOf(profile.endpoint) + WarpRegistration.FALLBACK_ENDPOINTS).distinct()
        val fastWg = wgEndpoints.take(2).map { ConnectCandidate.WireGuard(it) }
        val restWg = wgEndpoints.drop(2).take(4).map { ConnectCandidate.WireGuard(it) }

        return when (registration.getPreferredProtocol()) {
            WarpRegistration.PROTO_MASQUE_H2 -> listOf(
                ConnectCandidate.MasqueH2(),
                ConnectCandidate.MasqueH3()
            ) + fastWg + restWg

            WarpRegistration.PROTO_MASQUE_H3 -> listOf(
                ConnectCandidate.MasqueH3(),
                ConnectCandidate.MasqueH2()
            ) + fastWg + restWg

            else -> fastWg + listOf(
                ConnectCandidate.MasqueH3(),
                ConnectCandidate.MasqueH2()
            ) + restWg
        }
    }

    private fun getOrRegisterMasqueAccount(): Result<String> {
        registration.getSavedMasqueAccountJson()?.let { return Result.success(it) }
        return try {
            val json = Masque.register()
            if (json.isNullOrBlank()) {
                Result.failure(IllegalStateException("Empty MASQUE registration response"))
            } else {
                registration.saveMasqueAccountJson(json)
                Result.success(json)
            }
        } catch (e: Exception) {
            Result.failure(e)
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
                        connectProgress = 0.08f,
                        elapsedSeconds = 0,
                        statusMessage = "Preparing secure profile…"
                    )
                }

                val savedCustom = registration.getSavedProfile()?.takeIf { it.customConfig != null }
                val wgProfile = savedCustom ?: registration.getOrRegisterProfile().getOrNull()

                val candidates = if (wgProfile != null) {
                    buildCandidatePlan(wgProfile)
                } else {
                    // Even if WireGuard registration endpoint is blocked, still try MASQUE H3 + H2 directly
                    listOf(ConnectCandidate.MasqueH3(), ConnectCandidate.MasqueH2())
                }

                val totalSteps = candidates.size.coerceAtLeast(1)
                var lastErrorMsg = "Blocked or unreachable on this network"
                var masqueAccountJson: String? = null

                for ((idx, candidate) in candidates.withIndex()) {
                    val stepStart = 0.14f + (idx.toFloat() / totalSteps) * 0.80f
                    val stepSpan = 0.80f / totalSteps

                    when (candidate) {
                        is ConnectCandidate.WireGuard -> {
                            val profile = wgProfile ?: continue
                            val endpoint = candidate.endpoint
                            val portLabel = endpoint.substringAfterLast(":", endpoint)
                            _state.update {
                                it.copy(
                                    status = VpnStatus.CONNECTING,
                                    isExternalVpn = false,
                                    endpoint = endpoint,
                                    isCustomConfig = profile.customConfig != null,
                                    connectProgress = stepStart,
                                    statusMessage = "WireGuard :$portLabel (${idx + 1}/$totalSteps)…"
                                )
                            }
                            try {
                                stopAllInternalTunnels()
                                val ini = profile.toWireGuardIni(
                                    packageName = context.packageName,
                                    overrideEndpoint = if (profile.customConfig == null) endpoint else null
                                )
                                val wgConfig = Config.parse(BufferedReader(StringReader(ini)))
                                val upState = backend.setState(tunnel, Tunnel.State.UP, wgConfig)
                                if (upState != Tunnel.State.UP) {
                                    lastErrorMsg = "WireGuard :$portLabel unavailable"
                                    continue
                                }
                                internalWgUp = true

                                val requireWarpFlag = profile.customConfig == null
                                val trace = verifyTunnelDnsAndTrace(
                                    requireWarpFlag = requireWarpFlag,
                                    onProbeUpdate = { attempt, totalProbes, note ->
                                        val rx = try { backend.getStatistics(tunnel).totalRx() } catch (_: Exception) { 0L }
                                        val tx = try { backend.getStatistics(tunnel).totalTx() } catch (_: Exception) { 0L }
                                        val frac = (stepStart + stepSpan * (attempt.toFloat() / totalProbes.toFloat())).coerceAtMost(0.96f)
                                        val trafficLabel = if (rx > 0) "${rx} B in" else "${tx} B sent"
                                        val detail = if (note != null) " · $note" else ""
                                        _state.update {
                                            it.copy(
                                                connectProgress = frac,
                                                statusMessage = "WireGuard :$portLabel ($attempt/$totalProbes · $trafficLabel)$detail"
                                            )
                                        }
                                    },
                                    hasReceivedBytes = {
                                        (try { backend.getStatistics(tunnel).totalRx() } catch (_: Exception) { 0L }) > 0L
                                    }
                                )
                                if (trace != null) {
                                    if (profile.customConfig == null) {
                                        registration.saveWorkingEndpoint(endpoint)
                                        registration.savePreferredProtocol(WarpRegistration.PROTO_WIREGUARD)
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
                                    lastErrorMsg = if (rx == 0L) "No reply on WG :$portLabel" else "Unverified WG :$portLabel"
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

                        is ConnectCandidate.MasqueH3, is ConnectCandidate.MasqueH2 -> {
                            val useHTTP2 = candidate is ConnectCandidate.MasqueH2
                            val sni = when (candidate) {
                                is ConnectCandidate.MasqueH3 -> candidate.sni
                                is ConnectCandidate.MasqueH2 -> candidate.sni
                                else -> ""
                            }
                            val protoLabel = if (useHTTP2) "MASQUE TCP 443" else "MASQUE HTTP/3 443"
                            val protoKey = if (useHTTP2) WarpRegistration.PROTO_MASQUE_H2 else WarpRegistration.PROTO_MASQUE_H3

                            _state.update {
                                it.copy(
                                    status = VpnStatus.CONNECTING,
                                    isExternalVpn = false,
                                    endpoint = protoLabel,
                                    isCustomConfig = false,
                                    connectProgress = stepStart,
                                    statusMessage = "Switching to $protoLabel (${idx + 1}/$totalSteps)…"
                                )
                            }

                            try {
                                stopAllInternalTunnels()
                                if (masqueAccountJson == null) {
                                    _state.update {
                                        it.copy(statusMessage = "Enrolling $protoLabel profile…")
                                    }
                                    val acctRes = getOrRegisterMasqueAccount()
                                    if (acctRes.isFailure) {
                                        lastErrorMsg = "MASQUE enroll failed: ${acctRes.exceptionOrNull()?.message ?: "network error"}"
                                        continue
                                    }
                                    masqueAccountJson = acctRes.getOrNull()
                                }

                                val startRes = MasqueVpnService.startTunnel(
                                    context = context,
                                    accountJson = masqueAccountJson!!,
                                    useHTTP2 = useHTTP2,
                                    sni = sni
                                )
                                if (startRes.isFailure) {
                                    lastErrorMsg = startRes.exceptionOrNull()?.message ?: "$protoLabel start failed"
                                    continue
                                }
                                internalMasqueUp = true

                                val trace = verifyTunnelDnsAndTrace(
                                    requireWarpFlag = true,
                                    onProbeUpdate = { attempt, totalProbes, note ->
                                        val st = MasqueVpnService.getStats()
                                        val frac = (stepStart + stepSpan * (attempt.toFloat() / totalProbes.toFloat())).coerceAtMost(0.96f)
                                        val trafficLabel = if (st.rxBytes > 0) "${st.rxBytes} B in" else "${st.txBytes} B sent"
                                        val detail = if (note != null) " · $note" else ""
                                        _state.update {
                                            it.copy(
                                                connectProgress = frac,
                                                statusMessage = "$protoLabel ($attempt/$totalProbes · $trafficLabel)$detail"
                                            )
                                        }
                                    },
                                    hasReceivedBytes = { MasqueVpnService.getStats().rxBytes > 0L },
                                    allowExtraWarmup = true
                                )
                                if (trace != null) {
                                    registration.savePreferredProtocol(protoKey)
                                    val modeTag = if (useHTTP2) "TCP 443" else "H3 443"
                                    _state.update {
                                        it.copy(
                                            status = VpnStatus.CONNECTED,
                                            isExternalVpn = false,
                                            endpoint = protoLabel,
                                            exitIp = trace.ip,
                                            exitCountry = trace.countryLabel,
                                            exitColo = trace.colo,
                                            warpActive = trace.warpActive,
                                            connectProgress = null,
                                            elapsedSeconds = 0,
                                            statusMessage = "${trace.summary} · $modeTag"
                                        )
                                    }
                                    return@launch
                                } else {
                                    lastErrorMsg = "No reply on $protoLabel"
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                lastErrorMsg = "$protoLabel: ${e.message ?: e.javaClass.simpleName}"
                            }
                        }
                    }
                }

                // All tiers (WireGuard + MASQUE H3 + MASQUE H2 TCP 443) failed — cleanly shut down dead TUN
                stopAllInternalTunnels()
                _state.update {
                    it.copy(
                        status = VpnStatus.ERROR,
                        isExternalVpn = false,
                        connectProgress = null,
                        elapsedSeconds = 0,
                        statusMessage = "Could not connect · $lastErrorMsg"
                    )
                }
            } catch (_: CancellationException) {
                // User canceled connection attempt cleanly
            } finally {
                tickerJob.cancel()
                isVerifyingHandshake = false
                if (!isAnyInternalTunnelUp && hasActiveExternalSystemVpn()) {
                    markExternalVpnConnected()
                }
            }
        }
    }

    private suspend fun verifyTunnelDnsAndTrace(
        requireWarpFlag: Boolean,
        onProbeUpdate: (attempt: Int, total: Int, note: String?) -> Unit,
        hasReceivedBytes: () -> Boolean,
        allowExtraWarmup: Boolean = false
    ): TraceInfo? {
        val freshHttp = OkHttpClient.Builder()
            .connectionPool(okhttp3.ConnectionPool(0, 1, TimeUnit.SECONDS))
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .build()

        val delaysMs = if (allowExtraWarmup) {
            longArrayOf(1000L, 1200L, 1400L, 1600L)
        } else {
            longArrayOf(600L, 800L, 1000L, 1200L)
        }
        val total = delaysMs.size
        var lastNote: String? = null
        for ((index, waitMs) in delaysMs.withIndex()) {
            onProbeUpdate(index + 1, total, lastNote)
            delay(waitMs)
            val result = executeTraceRequest(freshHttp, requireWarpFlag)
            if (result.first != null) return result.first
            lastNote = result.second
            // Fast-fail WireGuard ports with 0 RX after 2 probes (~2.5s); give MASQUE 3 probes for TLS+CONNECT-IP handshake
            val minProbesBeforeFastFail = if (allowExtraWarmup) 2 else 1
            if (index >= minProbesBeforeFastFail && !hasReceivedBytes()) {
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
            stopAllInternalTunnels()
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

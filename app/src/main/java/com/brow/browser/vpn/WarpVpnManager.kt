package com.brow.browser.vpn

import android.content.Context
import android.content.Intent
import com.brow.browser.data.VpnStatus
import com.brow.browser.data.VpnUiState
import com.wireguard.android.backend.BackendException
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.BadConfigException
import com.wireguard.config.Config
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.StringReader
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
    private val traceHttp = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(
        VpnUiState(
            status = VpnStatus.DISCONNECTED,
            killSwitchEnabled = prefs.getBoolean("kill_switch", true),
            statusMessage = "Tap Connect to start Cloudflare WARP",
            isCustomConfig = registration.getSavedProfile()?.customConfig != null
        )
    )
    val state: StateFlow<VpnUiState> = _state.asStateFlow()

    @Volatile
    private var isVerifyingHandshake = false

    private val tunnel = object : Tunnel {
        override fun getName(): String = "brow_warp"
        override fun onStateChange(newState: Tunnel.State) {
            if (newState == Tunnel.State.DOWN && !isVerifyingHandshake) {
                _state.update { current ->
                    current.copy(
                        status = VpnStatus.DISCONNECTED,
                        statusMessage = "Disconnected",
                        exitIp = null,
                        exitCountry = null,
                        exitColo = null,
                        warpActive = false
                    )
                }
            }
        }
    }

    fun prepareVpnIntent(): Intent? = GoBackend.VpnService.prepare(context)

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
                statusMessage = "Custom config saved — tap Connect"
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
                statusMessage = "Reset to automatic Cloudflare WARP"
            )
        }
    }

    fun connect() {
        val currentStatus = _state.value.status
        if (currentStatus == VpnStatus.CONNECTING || currentStatus == VpnStatus.REGISTERING) return

        scope.launch {
            isVerifyingHandshake = true
            try {
                _state.update {
                    it.copy(
                        status = VpnStatus.REGISTERING,
                        statusMessage = "Setting up Cloudflare WARP profile..."
                    )
                }

                val profileResult = registration.getOrRegisterProfile()
                val profile = profileResult.getOrElse { err ->
                    _state.update {
                        it.copy(
                            status = VpnStatus.ERROR,
                            statusMessage = "WARP setup failed: ${err.message ?: "Network error"}"
                        )
                    }
                    return@launch
                }

                // Build ordered candidate endpoints (saved endpoint first, then official WARP multi-port fallbacks)
                val endpointsToTry = if (profile.customConfig != null) {
                    listOf(profile.endpoint)
                } else {
                    (listOf(profile.endpoint) + WarpRegistration.FALLBACK_ENDPOINTS).distinct()
                }

                var lastErrorMsg = "Handshake timed out (ISP may be blocking UDP)"
                for (endpoint in endpointsToTry) {
                    _state.update {
                        it.copy(
                            status = VpnStatus.CONNECTING,
                            endpoint = endpoint,
                            isCustomConfig = profile.customConfig != null,
                            statusMessage = "Connecting & verifying DNS ($endpoint)..."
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
                            lastErrorMsg = "Tunnel failed to start on $endpoint"
                            continue
                        }

                        // Verify real WireGuard handshake + DNS + warp=on inside the tunnel!
                        val requireWarpFlag = profile.customConfig == null
                        val trace = verifyTunnelDnsAndTrace(requireWarpFlag = requireWarpFlag)
                        if (trace != null) {
                            if (profile.customConfig == null) {
                                registration.saveWorkingEndpoint(endpoint)
                            }
                            _state.update {
                                it.copy(
                                    status = VpnStatus.CONNECTED,
                                    endpoint = endpoint,
                                    exitIp = trace.ip,
                                    exitCountry = trace.countryLabel,
                                    exitColo = trace.colo,
                                    warpActive = trace.warpActive,
                                    statusMessage = trace.summary
                                )
                            }
                            return@launch
                        } else {
                            val rx = try { backend.getStatistics(tunnel).totalRx() } catch (_: Exception) { 0L }
                            val tx = try { backend.getStatistics(tunnel).totalTx() } catch (_: Exception) { 0L }
                            lastErrorMsg = "WARP not verified on $endpoint (rx=${rx}B, tx=${tx}B)"
                        }
                    } catch (e: BadConfigException) {
                        _state.update {
                            it.copy(
                                status = VpnStatus.ERROR,
                                statusMessage = "Config error: ${e.section}.${e.location} (${e.reason})"
                            )
                        }
                        return@launch
                    } catch (e: BackendException) {
                        _state.update {
                            it.copy(
                                status = VpnStatus.ERROR,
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
                _state.update {
                    it.copy(
                        status = VpnStatus.ERROR,
                        statusMessage = "WARP handshake failed: $lastErrorMsg"
                    )
                }
            } finally {
                isVerifyingHandshake = false
            }
        }
    }

    private suspend fun verifyTunnelDnsAndTrace(requireWarpFlag: Boolean): TraceInfo? {
        // Give Android's VpnService route table time to bind to our UID, then verify
        // real DNS + HTTPS + warp=on using a fresh non-pooled client
        val freshHttp = OkHttpClient.Builder()
            .connectionPool(okhttp3.ConnectionPool(0, 1, TimeUnit.SECONDS))
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()

        val delaysMs = longArrayOf(800L, 1000L, 1200L, 1500L)
        for (waitMs in delaysMs) {
            delay(waitMs)
            try {
                val req = Request.Builder()
                    .url("https://www.cloudflare.com/cdn-cgi/trace")
                    .header("User-Agent", "Brow-Android")
                    .header("Connection", "close")
                    .build()
                freshHttp.newCall(req).execute().use { resp ->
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

                        // CRITICAL: Never accept warp=off (ISP IP bypass) as Connected!
                        if (requireWarpFlag && !warpFlag) {
                            return@use
                        }

                        val countryLabel = if (!locCode.isNullOrBlank() && locCode.length == 2) {
                            val flag = countryCodeToFlag(locCode)
                            val name = Locale("", locCode).getDisplayCountry(Locale.ENGLISH).ifBlank { locCode }
                            "$flag $name"
                        } else {
                            "Unknown"
                        }
                        val summary = buildString {
                            append(countryLabel)
                            if (!colo.isNullOrBlank()) append(" ($colo)")
                            if (!ip.isNullOrBlank()) append(" • $ip")
                        }
                        return TraceInfo(ip, countryLabel, colo, warpFlag, summary)
                    }
                }
            } catch (_: Exception) {
                // Continue polling until timeout
            }
        }
        return null
    }

    fun disconnect() {
        scope.launch {
            try {
                backend.setState(tunnel, Tunnel.State.DOWN, null)
            } catch (_: Exception) {
            }
            _state.update {
                it.copy(
                    status = VpnStatus.DISCONNECTED,
                    statusMessage = "Disconnected",
                    exitIp = null,
                    exitCountry = null,
                    exitColo = null,
                    warpActive = false
                )
            }
        }
    }

    private fun countryCodeToFlag(code: String): String {
        val first = Character.codePointAt(code, 0) - 0x41 + 0x1F1E6
        val second = Character.codePointAt(code, 1) - 0x41 + 0x1F1E6
        return String(Character.toChars(first)) + String(Character.toChars(second))
    }
}

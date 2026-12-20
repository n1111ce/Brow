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

class WarpVpnManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val registration = WarpRegistration(context)
    private val prefs = context.getSharedPreferences("brow_vpn_settings", Context.MODE_PRIVATE)
    private val backend: GoBackend by lazy { GoBackend(context.applicationContext) }
    private val traceHttp = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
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

    private val tunnel = object : Tunnel {
        override fun getName(): String = "brow_warp"
        override fun onStateChange(newState: Tunnel.State) {
            _state.update { current ->
                when (newState) {
                    Tunnel.State.UP -> current.copy(
                        status = VpnStatus.CONNECTED,
                        statusMessage = current.exitCountry?.let { c ->
                            "$c (${current.exitColo ?: "CF"}) • ${current.exitIp ?: ""}"
                        } ?: "Connected • Checking IP & location..."
                    )
                    Tunnel.State.DOWN -> current.copy(
                        status = VpnStatus.DISCONNECTED,
                        statusMessage = "Disconnected",
                        exitIp = null,
                        exitCountry = null,
                        exitColo = null,
                        warpActive = false
                    )
                    Tunnel.State.TOGGLE -> current
                }
            }
            if (newState == Tunnel.State.UP) {
                refreshExitInfo()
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

    fun refreshExitInfo() {
        scope.launch {
            delay(700)
            if (_state.value.status != VpnStatus.CONNECTED) return@launch
            try {
                val req = Request.Builder()
                    .url("https://www.cloudflare.com/cdn-cgi/trace")
                    .header("User-Agent", "Brow-Android")
                    .build()
                traceHttp.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val body = resp.body?.string() ?: return@use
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

                    _state.update { current ->
                        if (current.status != VpnStatus.CONNECTED) current
                        else current.copy(
                            exitIp = ip,
                            exitCountry = countryLabel,
                            exitColo = colo,
                            warpActive = warpFlag,
                            statusMessage = summary
                        )
                    }
                }
            } catch (_: Exception) {
                // Keep connected status even if trace endpoint fails transiently
            }
        }
    }

    fun connect() {
        val currentStatus = _state.value.status
        if (currentStatus == VpnStatus.CONNECTING || currentStatus == VpnStatus.REGISTERING) return

        scope.launch {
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

            _state.update {
                it.copy(
                    status = VpnStatus.CONNECTING,
                    endpoint = profile.endpoint,
                    isCustomConfig = profile.customConfig != null,
                    statusMessage = "Connecting tunnel (${profile.endpoint})..."
                )
            }

            try {
                val ini = profile.toWireGuardIni(context.packageName)
                val wgConfig = Config.parse(BufferedReader(StringReader(ini)))
                val newState = backend.setState(tunnel, Tunnel.State.UP, wgConfig)
                if (newState == Tunnel.State.UP) {
                    _state.update {
                        it.copy(
                            status = VpnStatus.CONNECTED,
                            statusMessage = "Connected • Checking IP & location..."
                        )
                    }
                    refreshExitInfo()
                } else {
                    _state.update {
                        it.copy(
                            status = VpnStatus.ERROR,
                            statusMessage = "Tunnel failed to come up"
                        )
                    }
                }
            } catch (e: BadConfigException) {
                _state.update {
                    it.copy(
                        status = VpnStatus.ERROR,
                        statusMessage = "Config error: ${e.section}.${e.location} (${e.reason})"
                    )
                }
            } catch (e: BackendException) {
                _state.update {
                    it.copy(
                        status = VpnStatus.ERROR,
                        statusMessage = "VPN backend error: ${e.reason}"
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        status = VpnStatus.ERROR,
                        statusMessage = "VPN error: ${e.message ?: e.javaClass.simpleName}"
                    )
                }
            }
        }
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

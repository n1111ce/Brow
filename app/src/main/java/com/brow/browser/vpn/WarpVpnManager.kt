package com.brow.browser.vpn

import android.content.Context
import android.content.Intent
import com.brow.browser.data.VpnStatus
import com.brow.browser.data.VpnUiState
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.StringReader

class WarpVpnManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val registration = WarpRegistration(context)
    private val prefs = context.getSharedPreferences("brow_vpn_settings", Context.MODE_PRIVATE)
    private val backend: GoBackend by lazy { GoBackend(context.applicationContext) }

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
                        statusMessage = "Connected via Cloudflare WARP"
                    )
                    Tunnel.State.DOWN -> current.copy(
                        status = VpnStatus.DISCONNECTED,
                        statusMessage = "Disconnected"
                    )
                    Tunnel.State.TOGGLE -> current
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
                            statusMessage = "Connected via Cloudflare WARP"
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            status = VpnStatus.ERROR,
                            statusMessage = "Tunnel failed to come up"
                        )
                    }
                }
            } catch (e: com.wireguard.config.BadConfigException) {
                _state.update {
                    it.copy(
                        status = VpnStatus.ERROR,
                        statusMessage = "Config error: ${e.section}.${e.location} (${e.reason})"
                    )
                }
            } catch (e: com.wireguard.android.backend.BackendException) {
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
                    statusMessage = "Disconnected"
                )
            }
        }
    }
}

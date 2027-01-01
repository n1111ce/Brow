package com.brow.browser.vpn

import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import com.brow.browser.vpn.masque.Masque
import go.Seq
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetAddress

/**
 * Isolated Android VpnService (`android:process=":masque"`) hosting the Go MASQUE native engine
 * (`libgojni.so`). Running in its own process ensures `libgojni.so` never shares a process with
 * WireGuard's `libwg-go.so`.
 */
class MasqueVpnService : VpnService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var ipcThread: HandlerThread
    private lateinit var controlMessenger: Messenger

    @Volatile
    private var isTunnelRunning = false

    @Volatile
    private var revokeCallback: Messenger? = null

    override fun onCreate() {
        super.onCreate()
        try {
            Seq.setContext(applicationContext)
        } catch (_: Throwable) {
        }
        ipcThread = HandlerThread("MasqueIpcServer").apply { start() }
        controlMessenger = Messenger(object : Handler(ipcThread.looper) {
            override fun handleMessage(msg: Message) {
                val reqId = msg.arg1
                val replyTo = msg.replyTo
                val data = msg.data?.let { Bundle(it) } ?: Bundle()
                when (msg.what) {
                    MasqueIpcProtocol.MSG_REGISTER -> handleRegister(reqId, replyTo)
                    MasqueIpcProtocol.MSG_START -> handleStart(reqId, data, replyTo)
                    MasqueIpcProtocol.MSG_STOP -> handleStop(reqId, replyTo)
                    MasqueIpcProtocol.MSG_STATS -> handleStats(reqId, replyTo)
                }
            }
        })
    }

    override fun onBind(intent: Intent?): IBinder? {
        if (intent?.action == MasqueIpcProtocol.ACTION_CONTROL) {
            return controlMessenger.binder
        }
        return super.onBind(intent)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_NOT_STICKY
    }

    override fun onRevoke() {
        val wasRunning = isTunnelRunning
        isTunnelRunning = false
        try {
            Masque.stopTunnel()
        } catch (_: Throwable) {
        }
        if (wasRunning) {
            try {
                revokeCallback?.send(Message.obtain(null, MasqueIpcProtocol.MSG_REVOKED))
            } catch (_: Exception) {
            }
        }
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        isTunnelRunning = false
        try {
            Masque.stopTunnel()
        } catch (_: Throwable) {
        }
        serviceScope.cancel()
        if (::ipcThread.isInitialized) {
            ipcThread.quitSafely()
        }
        super.onDestroy()
    }

    private fun sendReply(replyTo: Messenger?, reqId: Int, payload: Bundle) {
        if (replyTo == null) return
        try {
            val reply = Message.obtain(null, MasqueIpcProtocol.MSG_REPLY, reqId, 0).apply {
                data = payload
            }
            replyTo.send(reply)
        } catch (_: Exception) {
        }
    }

    private fun handleRegister(reqId: Int, replyTo: Messenger?) {
        serviceScope.launch {
            val bundle = Bundle()
            try {
                val json = Masque.register()
                if (json.isNullOrBlank()) {
                    bundle.putBoolean(MasqueIpcProtocol.KEY_OK, false)
                    bundle.putString(MasqueIpcProtocol.KEY_ERROR, "Empty MASQUE registration response")
                } else {
                    bundle.putBoolean(MasqueIpcProtocol.KEY_OK, true)
                    bundle.putString(MasqueIpcProtocol.KEY_ACCOUNT_JSON, json)
                }
            } catch (t: Throwable) {
                bundle.putBoolean(MasqueIpcProtocol.KEY_OK, false)
                bundle.putString(MasqueIpcProtocol.KEY_ERROR, t.message ?: t.javaClass.simpleName)
            }
            sendReply(replyTo, reqId, bundle)
        }
    }

    private fun handleStart(reqId: Int, data: Bundle, replyTo: Messenger?) {
        data.classLoader = Messenger::class.java.classLoader
        val revokeMessenger: Messenger? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            data.getParcelable(MasqueIpcProtocol.KEY_REVOKE_MESSENGER, Messenger::class.java)
        } else {
            @Suppress("DEPRECATION")
            data.getParcelable(MasqueIpcProtocol.KEY_REVOKE_MESSENGER)
        }
        if (revokeMessenger != null) {
            revokeCallback = revokeMessenger
        }
        val accountJson = data.getString(MasqueIpcProtocol.KEY_ACCOUNT_JSON).orEmpty()
        val useHTTP2 = data.getBoolean(MasqueIpcProtocol.KEY_USE_HTTP2, false)
        val sni = data.getString(MasqueIpcProtocol.KEY_SNI).orEmpty()

        serviceScope.launch {
            val bundle = Bundle()
            try {
                try {
                    Masque.stopTunnel()
                } catch (_: Throwable) {
                }

                val json = JSONObject(accountJson)
                val ipv4 = json.optString("ipv4", "172.16.0.2").ifBlank { "172.16.0.2" }
                val endpointIp = if (useHTTP2) {
                    json.optString("endpoint_h2_v4", "162.159.198.2").ifBlank { "162.159.198.2" }
                } else {
                    json.optString("endpoint_v4", "162.159.198.1").ifBlank { "162.159.198.1" }
                }

                val builder = Builder()
                    .setSession(if (useHTTP2) "Brow WARP MASQUE (TCP)" else "Brow WARP MASQUE (H3)")
                    .setMtu(1280)
                    .addAddress(ipv4, 32)
                    .addDnsServer("1.1.1.1")
                    .addDnsServer("1.0.0.1")

                try {
                    builder.addAllowedApplication(packageName)
                } catch (_: Exception) {
                }

                // Route all public IPv4 traffic through the MASQUE TUN except local LANs and the MASQUE edge IP itself
                // (preventing routing loops on all Android API levels 26+ while keeping local Wi-Fi Sync reachable).
                val excluded = buildList {
                    add(CidrBlock(ipv4ToUInt("10.0.0.0"), 8))
                    add(CidrBlock(ipv4ToUInt("172.16.0.0"), 12))
                    add(CidrBlock(ipv4ToUInt("192.168.0.0"), 16))
                    add(CidrBlock(ipv4ToUInt("169.254.0.0"), 16))
                    ipv4ToUIntOrNull(endpointIp)?.let { add(CidrBlock(it, 32)) }
                }
                for (route in computeComplementRoutes(excluded)) {
                    builder.addRoute(uintToIpv4(route.network), route.prefixLen)
                }

                val pfd = builder.establish()
                    ?: throw IllegalStateException("Android VPN permission not granted or revoked")
                val rawFd = pfd.detachFd()

                // Go takes ownership of rawFd and closes it on StopTunnel() or error.
                Masque.startTunnel(rawFd.toLong(), accountJson, useHTTP2, sni)
                isTunnelRunning = true
                bundle.putBoolean(MasqueIpcProtocol.KEY_OK, true)
            } catch (t: Throwable) {
                isTunnelRunning = false
                bundle.putBoolean(MasqueIpcProtocol.KEY_OK, false)
                bundle.putString(MasqueIpcProtocol.KEY_ERROR, t.message ?: t.javaClass.simpleName)
                stopSelf()
            }
            sendReply(replyTo, reqId, bundle)
        }
    }

    private fun handleStop(reqId: Int, replyTo: Messenger?) {
        serviceScope.launch {
            isTunnelRunning = false
            try {
                Masque.stopTunnel()
            } catch (_: Throwable) {
            }
            stopSelf()
            val bundle = Bundle().apply {
                putBoolean(MasqueIpcProtocol.KEY_OK, true)
            }
            sendReply(replyTo, reqId, bundle)
        }
    }

    private fun handleStats(reqId: Int, replyTo: Messenger?) {
        serviceScope.launch {
            val bundle = Bundle()
            try {
                val raw = Masque.getStatsJSON()
                val obj = JSONObject(raw)
                bundle.putBoolean(MasqueIpcProtocol.KEY_RUNNING, obj.optBoolean("running", false))
                bundle.putString(MasqueIpcProtocol.KEY_MODE, obj.optString("mode", ""))
                bundle.putLong(MasqueIpcProtocol.KEY_RX, obj.optLong("rx", 0L))
                bundle.putLong(MasqueIpcProtocol.KEY_TX, obj.optLong("tx", 0L))
            } catch (_: Throwable) {
                bundle.putBoolean(MasqueIpcProtocol.KEY_RUNNING, false)
            }
            sendReply(replyTo, reqId, bundle)
        }
    }

    companion object {
        private data class CidrBlock(val network: Long, val prefixLen: Int)

        private fun ipv4ToUInt(ip: String): Long =
            ipv4ToUIntOrNull(ip) ?: throw IllegalArgumentException("Invalid IPv4: $ip")

        private fun ipv4ToUIntOrNull(ip: String): Long? {
            return try {
                val addr = InetAddress.getByName(ip) as? Inet4Address ?: return null
                val b = addr.address
                ((b[0].toLong() and 0xFF) shl 24) or
                    ((b[1].toLong() and 0xFF) shl 16) or
                    ((b[2].toLong() and 0xFF) shl 8) or
                    (b[3].toLong() and 0xFF)
            } catch (_: Exception) {
                null
            }
        }

        private fun uintToIpv4(v: Long): String =
            "${(v ushr 24) and 0xFF}.${(v ushr 16) and 0xFF}.${(v ushr 8) and 0xFF}.${v and 0xFF}"

        private fun computeComplementRoutes(excluded: List<CidrBlock>): List<CidrBlock> {
            var remaining = listOf(CidrBlock(0L, 0))
            for (ex in excluded) {
                val next = mutableListOf<CidrBlock>()
                for (block in remaining) {
                    next.addAll(subtractCidr(block, ex))
                }
                remaining = next
            }
            return remaining
        }

        private fun subtractCidr(base: CidrBlock, exclude: CidrBlock): List<CidrBlock> {
            val baseMask = if (base.prefixLen == 0) 0L else (0xFFFFFFFFL shl (32 - base.prefixLen)) and 0xFFFFFFFFL
            val exMask = if (exclude.prefixLen == 0) 0L else (0xFFFFFFFFL shl (32 - exclude.prefixLen)) and 0xFFFFFFFFL
            val baseNet = base.network and baseMask
            val exNet = exclude.network and exMask

            if (exclude.prefixLen >= base.prefixLen) {
                if ((exNet and baseMask) != baseNet) return listOf(base)
            } else {
                if ((baseNet and exMask) != exNet) return listOf(base)
                return emptyList()
            }
            if (base.prefixLen == exclude.prefixLen && baseNet == exNet) {
                return emptyList()
            }

            val nextPrefix = base.prefixLen + 1
            val bit = 1L shl (32 - nextPrefix)
            val left = CidrBlock(baseNet, nextPrefix)
            val right = CidrBlock(baseNet or bit, nextPrefix)
            return subtractCidr(left, exclude) + subtractCidr(right, exclude)
        }
    }
}

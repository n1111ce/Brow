package com.brow.browser.vpn

import android.content.Context
import android.content.Intent
import android.net.VpnService
import com.brow.browser.vpn.masque.Masque
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetAddress

data class MasqueStats(
    val running: Boolean = false,
    val mode: String = "",
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L
)

class MasqueVpnService : VpnService() {

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val accountJson = intent.getStringExtra(EXTRA_ACCOUNT_JSON).orEmpty()
                val useHTTP2 = intent.getBooleanExtra(EXTRA_USE_HTTP2, false)
                val sni = intent.getStringExtra(EXTRA_SNI).orEmpty()
                startMasqueInternal(accountJson, useHTTP2, sni)
            }
            ACTION_STOP -> {
                stopMasqueInternal(notifyRevoked = false)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onRevoke() {
        stopMasqueInternal(notifyRevoked = true)
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopMasqueInternal(notifyRevoked = false)
        super.onDestroy()
    }

    private fun startMasqueInternal(accountJson: String, useHTTP2: Boolean, sni: String) {
        try {
            Masque.stopTunnel()
        } catch (_: Exception) {
        }

        try {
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
            pendingStartResult?.complete(Result.success(Unit))
            pendingStartResult = null
        } catch (e: Exception) {
            isTunnelRunning = false
            pendingStartResult?.complete(Result.failure(e))
            pendingStartResult = null
            stopSelf()
        }
    }

    private fun stopMasqueInternal(notifyRevoked: Boolean) {
        val wasRunning = isTunnelRunning
        isTunnelRunning = false
        try {
            Masque.stopTunnel()
        } catch (_: Exception) {
        }
        if (notifyRevoked && wasRunning) {
            onTunnelRevoked?.invoke()
        }
    }

    companion object {
        private const val ACTION_START = "com.brow.browser.vpn.MASQUE_START"
        private const val ACTION_STOP = "com.brow.browser.vpn.MASQUE_STOP"
        private const val EXTRA_ACCOUNT_JSON = "account_json"
        private const val EXTRA_USE_HTTP2 = "use_http2"
        private const val EXTRA_SNI = "sni"

        @Volatile
        var isTunnelRunning: Boolean = false
            private set

        @Volatile
        var onTunnelRevoked: (() -> Unit)? = null

        @Volatile
        private var pendingStartResult: CompletableDeferred<Result<Unit>>? = null

        suspend fun startTunnel(
            context: Context,
            accountJson: String,
            useHTTP2: Boolean,
            sni: String = ""
        ): Result<Unit> {
            val deferred = CompletableDeferred<Result<Unit>>()
            pendingStartResult = deferred
            val intent = Intent(context.applicationContext, MasqueVpnService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_ACCOUNT_JSON, accountJson)
                putExtra(EXTRA_USE_HTTP2, useHTTP2)
                putExtra(EXTRA_SNI, sni)
            }
            context.applicationContext.startService(intent)
            return withTimeoutOrNull(8_000L) { deferred.await() }
                ?: Result.failure(IllegalStateException("Timed out starting MASQUE VPN service"))
        }

        fun stopTunnel(context: Context) {
            isTunnelRunning = false
            try {
                Masque.stopTunnel()
            } catch (_: Exception) {
            }
            try {
                val intent = Intent(context.applicationContext, MasqueVpnService::class.java).apply {
                    action = ACTION_STOP
                }
                context.applicationContext.startService(intent)
            } catch (_: Exception) {
            }
        }

        fun getStats(): MasqueStats {
            return try {
                val raw = Masque.getStatsJSON()
                val obj = JSONObject(raw)
                MasqueStats(
                    running = obj.optBoolean("running", false),
                    mode = obj.optString("mode", ""),
                    rxBytes = obj.optLong("rx", 0L),
                    txBytes = obj.optLong("tx", 0L)
                )
            } catch (_: Exception) {
                MasqueStats()
            }
        }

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

            // No overlap
            if (exclude.prefixLen >= base.prefixLen) {
                if ((exNet and baseMask) != baseNet) return listOf(base)
            } else {
                if ((baseNet and exMask) != exNet) return listOf(base)
                // exclude completely covers base
                return emptyList()
            }
            if (base.prefixLen == exclude.prefixLen && baseNet == exNet) {
                return emptyList()
            }

            // Split base into two halves and recurse
            val nextPrefix = base.prefixLen + 1
            val bit = 1L shl (32 - nextPrefix)
            val left = CidrBlock(baseNet, nextPrefix)
            val right = CidrBlock(baseNet or bit, nextPrefix)
            return subtractCidr(left, exclude) + subtractCidr(right, exclude)
        }
    }
}

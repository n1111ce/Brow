package com.brow.browser.vpn

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class MasqueStats(
    val running: Boolean = false,
    val mode: String = "",
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L
)

/**
 * IPC protocol constants shared between the main app process ([MasqueIpcClient]) and
 * the isolated `:masque` process ([MasqueVpnService]).
 *
 * Keeping this in a separate file without any reference to `com.brow.browser.vpn.masque.Masque`
 * guarantees `libgojni.so` is NEVER loaded into the main process alongside WireGuard's `libwg-go.so`
 * (loading two Go c-shared runtimes in one Linux/Android process crashes immediately due to
 * conflicting Go signal handlers).
 */
internal object MasqueIpcProtocol {
    const val ACTION_CONTROL = "com.brow.browser.vpn.MASQUE_CONTROL"
    const val SERVICE_CLASS = "com.brow.browser.vpn.MasqueVpnService"

    const val MSG_REGISTER = 1
    const val MSG_START = 2
    const val MSG_STOP = 3
    const val MSG_STATS = 4
    const val MSG_REPLY = 100
    const val MSG_REVOKED = 101

    const val KEY_OK = "ok"
    const val KEY_ERROR = "error"
    const val KEY_ACCOUNT_JSON = "account_json"
    const val KEY_USE_HTTP2 = "use_http2"
    const val KEY_SNI = "sni"
    const val KEY_RUNNING = "running"
    const val KEY_MODE = "mode"
    const val KEY_RX = "rx"
    const val KEY_TX = "tx"
    const val KEY_REVOKE_MESSENGER = "revoke_messenger"
}

/**
 * Main-process IPC client for [MasqueVpnService] running in `:masque`.
 * Lazily binds only when MASQUE is actually needed, so WireGuard-only sessions have zero overhead.
 */
class MasqueIpcClient(private val context: Context) {

    private val appContext = context.applicationContext
    private val bindMutex = Mutex()
    private val nextRequestId = AtomicInteger(1)
    private val pendingReplies = ConcurrentHashMap<Int, CompletableDeferred<Bundle>>()

    private val replyThread = HandlerThread("MasqueIpcClient").apply { start() }
    private val replyMessenger = Messenger(object : Handler(replyThread.looper) {
        override fun handleMessage(msg: Message) {
            when (msg.what) {
                MasqueIpcProtocol.MSG_REPLY -> {
                    val reqId = msg.arg1
                    val deferred = pendingReplies.remove(reqId)
                    deferred?.complete(msg.data ?: Bundle())
                }
                MasqueIpcProtocol.MSG_REVOKED -> {
                    val wasRunning = isTunnelRunning
                    isTunnelRunning = false
                    if (wasRunning) {
                        onTunnelRevoked?.invoke()
                    }
                }
            }
        }
    })

    @Volatile
    var isTunnelRunning: Boolean = false
        private set

    @Volatile
    var onTunnelRevoked: (() -> Unit)? = null

    @Volatile
    private var serviceMessenger: Messenger? = null

    @Volatile
    private var pendingBind: CompletableDeferred<Messenger?>? = null

    @Volatile
    private var isBound = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val m = service?.let { Messenger(it) }
            serviceMessenger = m
            isBound = (m != null)
            pendingBind?.complete(m)
            pendingBind = null
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            handleProcessDisconnected()
        }

        override fun onBindingDied(name: ComponentName?) {
            handleProcessDisconnected()
        }
    }

    private fun handleProcessDisconnected() {
        val wasRunning = isTunnelRunning
        isTunnelRunning = false
        serviceMessenger = null
        isBound = false
        pendingBind?.complete(null)
        pendingBind = null
        val errBundle = Bundle().apply {
            putBoolean(MasqueIpcProtocol.KEY_OK, false)
            putString(MasqueIpcProtocol.KEY_ERROR, "MASQUE service disconnected")
        }
        for ((key, deferred) in pendingReplies) {
            if (pendingReplies.remove(key) != null) {
                deferred.complete(errBundle)
            }
        }
        if (wasRunning) {
            onTunnelRevoked?.invoke()
        }
    }

    private suspend fun ensureBound(): Messenger? = bindMutex.withLock {
        serviceMessenger?.let { return@withLock it }
        val deferred = CompletableDeferred<Messenger?>()
        pendingBind = deferred
        val intent = Intent(MasqueIpcProtocol.ACTION_CONTROL).apply {
            component = ComponentName(appContext.packageName, MasqueIpcProtocol.SERVICE_CLASS)
        }
        val ok = try {
            appContext.bindService(intent, connection, Context.BIND_AUTO_CREATE)
        } catch (_: Exception) {
            false
        }
        if (!ok) {
            pendingBind = null
            return@withLock null
        }
        withTimeoutOrNull(5_000L) { deferred.await() }
    }

    private suspend fun sendRequest(what: Int, data: Bundle?, timeoutMs: Long): Bundle? {
        val target = ensureBound() ?: return null
        val reqId = nextRequestId.getAndIncrement()
        val deferred = CompletableDeferred<Bundle>()
        pendingReplies[reqId] = deferred

        val msg = Message.obtain(null, what, reqId, 0).apply {
            replyTo = replyMessenger
            if (data != null) {
                this.data = data
            }
        }
        try {
            target.send(msg)
        } catch (e: Exception) {
            pendingReplies.remove(reqId)
            handleProcessDisconnected()
            return Bundle().apply {
                putBoolean(MasqueIpcProtocol.KEY_OK, false)
                putString(MasqueIpcProtocol.KEY_ERROR, e.message ?: "IPC send failed")
            }
        }

        val reply = withTimeoutOrNull(timeoutMs) { deferred.await() }
        if (reply == null) {
            pendingReplies.remove(reqId)
        }
        return reply
    }

    suspend fun register(): Result<String> {
        val reply = sendRequest(MasqueIpcProtocol.MSG_REGISTER, null, 15_000L)
            ?: return Result.failure(IllegalStateException("Timed out connecting to MASQUE service"))
        val ok = reply.getBoolean(MasqueIpcProtocol.KEY_OK, false)
        val json = reply.getString(MasqueIpcProtocol.KEY_ACCOUNT_JSON).orEmpty()
        return if (ok && json.isNotBlank()) {
            Result.success(json)
        } else {
            Result.failure(
                IllegalStateException(
                    reply.getString(MasqueIpcProtocol.KEY_ERROR)?.ifBlank { null }
                        ?: "MASQUE registration failed"
                )
            )
        }
    }

    suspend fun startTunnel(
        accountJson: String,
        useHTTP2: Boolean,
        sni: String = ""
    ): Result<Unit> {
        // Keep the VpnService started in addition to bound so Android preserves the tunnel cleanly.
        try {
            val startIntent = Intent(MasqueIpcProtocol.ACTION_CONTROL).apply {
                component = ComponentName(appContext.packageName, MasqueIpcProtocol.SERVICE_CLASS)
            }
            appContext.startService(startIntent)
        } catch (_: Exception) {
        }

        val payload = Bundle().apply {
            putString(MasqueIpcProtocol.KEY_ACCOUNT_JSON, accountJson)
            putBoolean(MasqueIpcProtocol.KEY_USE_HTTP2, useHTTP2)
            putString(MasqueIpcProtocol.KEY_SNI, sni)
            putParcelable(MasqueIpcProtocol.KEY_REVOKE_MESSENGER, replyMessenger)
        }
        val reply = sendRequest(MasqueIpcProtocol.MSG_START, payload, 10_000L)
            ?: return Result.failure(IllegalStateException("Timed out starting MASQUE tunnel"))
        val ok = reply.getBoolean(MasqueIpcProtocol.KEY_OK, false)
        return if (ok) {
            isTunnelRunning = true
            Result.success(Unit)
        } else {
            isTunnelRunning = false
            Result.failure(
                IllegalStateException(
                    reply.getString(MasqueIpcProtocol.KEY_ERROR)?.ifBlank { null }
                        ?: "MASQUE start failed"
                )
            )
        }
    }

    suspend fun stopTunnel() {
        val hadTunnel = isTunnelRunning
        isTunnelRunning = false
        // Avoid spawning :masque if it was never bound or started!
        if (!hadTunnel && serviceMessenger == null) {
            return
        }
        sendRequest(MasqueIpcProtocol.MSG_STOP, null, 3_000L)
    }

    suspend fun getStats(): MasqueStats {
        if (!isTunnelRunning && serviceMessenger == null) {
            return MasqueStats()
        }
        val reply = sendRequest(MasqueIpcProtocol.MSG_STATS, null, 2_000L) ?: return MasqueStats()
        return MasqueStats(
            running = reply.getBoolean(MasqueIpcProtocol.KEY_RUNNING, false),
            mode = reply.getString(MasqueIpcProtocol.KEY_MODE).orEmpty(),
            rxBytes = reply.getLong(MasqueIpcProtocol.KEY_RX, 0L),
            txBytes = reply.getLong(MasqueIpcProtocol.KEY_TX, 0L)
        )
    }
}

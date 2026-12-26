package com.brow.browser.sync

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.CoroutineExceptionHandler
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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class PairedSyncDevice(
    val deviceId: String,
    val deviceName: String,
    val secretKeyBase64: String,
    val lastKnownHost: String? = null,
    val lastKnownPort: Int = 0,
    val lastSyncedAt: Long = 0L
)

data class DiscoveredSyncPeer(
    val serviceName: String,
    val deviceId: String,
    val deviceName: String,
    val host: String,
    val port: Int
)

data class SyncedTabSnapshot(
    val url: String,
    val title: String,
    val siteDomain: String
)

data class RemoteDeviceTabs(
    val deviceId: String,
    val deviceName: String,
    val updatedAt: Long,
    val tabs: List<SyncedTabSnapshot>
)

data class WifiSyncUiState(
    val enabled: Boolean = false,
    val deviceId: String = "",
    val deviceName: String = "",
    val localAddress: String? = null,
    val listeningPort: Int = 0,
    val activePairingCode: String? = null,
    val pairingExpiresAt: Long = 0L,
    val isSyncing: Boolean = false,
    val statusMessage: String = "Off",
    val lastSyncSummary: String? = null,
    val syncStorageBytes: Long = 0L,
    val maxSyncBytes: Long = 24L * 1024L * 1024L,
    val lastSyncedAt: Long = 0L,
    val unsyncedItemCount: Int = 0,
    val unsyncedBytes: Long = 0L,
    val lastPairingFeedback: String? = null,
    val lastPairingIsError: Boolean = false,
    val pairedDevices: List<PairedSyncDevice> = emptyList(),
    val nearbyPeers: List<DiscoveredSyncPeer> = emptyList(),
    val remoteDeviceTabs: List<RemoteDeviceTabs> = emptyList()
)

class LocalWifiSyncManager(
    private val context: Context,
    private val buildLocalSyncPayload: suspend () -> JSONObject,
    private val applyRemoteSyncPayload: suspend (payload: JSONObject, peerDeviceId: String, peerDeviceName: String) -> String
) {
    private val appCtx = context.applicationContext
    private val prefs = appCtx.getSharedPreferences("brow_wifi_sync_v1", Context.MODE_PRIVATE)
    private val exceptionHandler = CoroutineExceptionHandler { _, _ -> }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)

    private val http = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val deviceId: String = prefs.getString("device_id", null) ?: run {
        val created = UUID.randomUUID().toString().replace("-", "").take(12)
        prefs.edit().putString("device_id", created).apply()
        created
    }
    private val deviceName: String = prefs.getString("device_name", null) ?: run {
        val raw = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}".trim()
        val clean = raw.ifBlank { "Android Device" }.take(32)
        prefs.edit().putString("device_name", clean).apply()
        clean
    }

    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private var nsdManager: NsdManager? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    private val lastAutoSyncAttemptMs = ConcurrentHashMap<String, Long>()
    private val resolvingServices = ConcurrentHashMap.newKeySet<String>()

    private val _state = MutableStateFlow(
        WifiSyncUiState(
            enabled = prefs.getBoolean("sync_enabled", false),
            deviceId = deviceId,
            deviceName = deviceName,
            pairedDevices = loadPairedDevices(),
            remoteDeviceTabs = loadRemoteTabs()
        )
    )
    val state: StateFlow<WifiSyncUiState> = _state.asStateFlow()

    init {
        if (_state.value.enabled || _state.value.pairedDevices.isNotEmpty()) {
            setEnabled(true)
        }
    }

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("sync_enabled", enabled).apply()
        if (enabled) {
            if (serverSocket != null && serverJob?.isActive == true) {
                _state.update { it.copy(enabled = true) }
                return
            }
            _state.update {
                it.copy(
                    enabled = true,
                    localAddress = findLocalIpv4(),
                    statusMessage = "Starting local Wi-Fi sync..."
                )
            }
            startServerAndNsd()
        } else {
            stopServerAndNsd()
            _state.update {
                it.copy(
                    enabled = false,
                    listeningPort = 0,
                    activePairingCode = null,
                    pairingExpiresAt = 0L,
                    nearbyPeers = emptyList(),
                    isSyncing = false,
                    statusMessage = "Off"
                )
            }
        }
    }

    fun startPairingMode(): String {
        if (!_state.value.enabled) {
            setEnabled(true)
        }
        val code = (100000 + SecureRandom().nextInt(900000)).toString()
        val expiresAt = System.currentTimeMillis() + PAIRING_TTL_MS
        _state.update {
            it.copy(
                activePairingCode = code,
                pairingExpiresAt = expiresAt,
                localAddress = findLocalIpv4(),
                statusMessage = "Ready to pair · Code $code"
            )
        }
        return code
    }

    fun cancelPairingMode() {
        _state.update {
            it.copy(
                activePairingCode = null,
                pairingExpiresAt = 0L,
                statusMessage = if (it.enabled) "Listening on Wi-Fi" else "Off"
            )
        }
    }

    fun unpairDevice(targetDeviceId: String) {
        val updated = _state.value.pairedDevices.filterNot { it.deviceId == targetDeviceId }
        val updatedTabs = _state.value.remoteDeviceTabs.filterNot { it.deviceId == targetDeviceId }
        savePairedDevices(updated)
        saveRemoteTabs(updatedTabs)
        _state.update {
            it.copy(
                pairedDevices = updated,
                remoteDeviceTabs = updatedTabs,
                statusMessage = "Unpaired device"
            )
        }
    }

    fun pairWithPeer(
        host: String,
        port: Int,
        pairingCode: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val cleanHost = host.trim()
        val cleanCode = pairingCode.replace(Regex("[^0-9]"), "")
        if (cleanHost.isBlank() || port !in 1..65535) {
            onResult(false, "Invalid host or port")
            return
        }
        if (cleanCode.length != 6) {
            onResult(false, "Enter the 6-digit pairing code shown on the other device")
            return
        }
        if (!_state.value.enabled) {
            setEnabled(true)
        }

        _state.update {
            it.copy(
                lastPairingFeedback = "Connecting to $cleanHost:$port...",
                lastPairingIsError = false
            )
        }

        scope.launch {
            try {
                val reqJson = JSONObject().apply {
                    put("deviceId", deviceId)
                    put("deviceName", deviceName)
                    put("port", _state.value.listeningPort)
                    put("pairingCode", cleanCode)
                }
                val req = Request.Builder()
                    .url("http://$cleanHost:$port/pair")
                    .post(reqJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                val resp = try {
                    wifiHttpClient().newCall(req).execute()
                } catch (_: Exception) {
                    http.newCall(req).execute()
                }
                resp.use { r ->
                    val bodyStr = r.body?.string().orEmpty()
                    if (!r.isSuccessful) {
                        val err = try {
                            JSONObject(bodyStr).optString("error", "Pairing failed (${r.code})")
                        } catch (_: Exception) {
                            "Pairing failed (${r.code})"
                        }
                        _state.update { it.copy(lastPairingFeedback = err, lastPairingIsError = true) }
                        onResult(false, err)
                        return@launch
                    }
                    val res = JSONObject(bodyStr)
                    val peerId = res.getString("deviceId")
                    val peerName = res.optString("deviceName", "Brow Device")
                    val secretKey = res.getString("secretKey")
                    val peer = PairedSyncDevice(
                        deviceId = peerId,
                        deviceName = peerName,
                        secretKeyBase64 = secretKey,
                        lastKnownHost = cleanHost,
                        lastKnownPort = port,
                        lastSyncedAt = 0L
                    )
                    upsertPairedDevice(peer)
                    _state.update {
                        it.copy(
                            lastPairingFeedback = "Paired with $peerName!",
                            lastPairingIsError = false,
                            statusMessage = "Paired with $peerName"
                        )
                    }
                    onResult(true, "Paired with $peerName")
                    // Immediately run initial bidirectional sync!
                    syncWithPairedDevice(peer, cleanHost, port)
                }
            } catch (e: Exception) {
                val hint = when (e) {
                    is java.net.SocketTimeoutException ->
                        "Timed out reaching $cleanHost:$port. Your Wi-Fi router likely has AP/Client Isolation enabled (blocks device-to-device traffic), or VPN is on the other device."
                    is java.net.ConnectException ->
                        "Connection refused by $cleanHost:$port. Keep the other device awake and tap Show QR again."
                    else ->
                        "Could not reach $cleanHost:$port (${e.javaClass.simpleName}: ${e.message ?: "network error"})."
                }
                _state.update { it.copy(lastPairingFeedback = hint, lastPairingIsError = true) }
                onResult(false, hint)
            }
        }
    }

    fun syncNow(targetDeviceId: String? = null) {
        if (!_state.value.enabled) {
            setEnabled(true)
        }
        scope.launch {
            val paired = _state.value.pairedDevices
            if (paired.isEmpty()) {
                _state.update { it.copy(statusMessage = "No paired devices yet") }
                return@launch
            }
            val targets = if (targetDeviceId != null) {
                paired.filter { it.deviceId == targetDeviceId }
            } else {
                paired
            }
            val nearbyById = _state.value.nearbyPeers.associateBy { it.deviceId }
            var anySynced = false
            for (dev in targets) {
                val live = nearbyById[dev.deviceId]
                val host = live?.host ?: dev.lastKnownHost
                val port = live?.port ?: dev.lastKnownPort
                if (!host.isNullOrBlank() && port in 1..65535) {
                    val ok = syncWithPairedDevice(dev, host, port)
                    if (ok) anySynced = true
                }
            }
            if (!anySynced) {
                _state.update {
                    it.copy(
                        isSyncing = false,
                        statusMessage = "No paired device reachable on Wi-Fi right now"
                    )
                }
            }
        }
    }

    fun triggerAutoSyncIfPeersNearby() {
        if (!_state.value.enabled) return
        val pairedById = _state.value.pairedDevices.associateBy { it.deviceId }
        if (pairedById.isEmpty()) return
        val now = System.currentTimeMillis()
        _state.value.nearbyPeers.forEach { peer ->
            val paired = pairedById[peer.deviceId] ?: return@forEach
            val lastTry = lastAutoSyncAttemptMs[peer.deviceId] ?: 0L
            if (now - lastTry >= AUTO_SYNC_COOLDOWN_MS) {
                lastAutoSyncAttemptMs[peer.deviceId] = now
                scope.launch {
                    syncWithPairedDevice(paired, peer.host, peer.port)
                }
            }
        }
    }

    fun updateRemoteTabs(peerId: String, peerName: String, tabs: List<SyncedTabSnapshot>) {
        val updated = _state.value.remoteDeviceTabs
            .filterNot { it.deviceId == peerId } +
            RemoteDeviceTabs(
                deviceId = peerId,
                deviceName = peerName,
                updatedAt = System.currentTimeMillis(),
                tabs = tabs
            )
        saveRemoteTabs(updated)
        _state.update { it.copy(remoteDeviceTabs = updated) }
    }

    fun refreshMetrics() {
        scope.launch {
            try {
                val payload = buildLocalSyncPayload()
                val totalBytes = payload.toString().toByteArray(Charsets.UTF_8).size.toLong()
                val currentKeys = extractItemKeys(payload)
                val lastKeys = prefs.getStringSet("last_synced_keys_v1", emptySet()).orEmpty()
                val lastBytes = prefs.getLong("last_synced_bytes_v1", 0L)
                val lastSynced = _state.value.pairedDevices.maxOfOrNull { it.lastSyncedAt } ?: 0L
                val unsyncedCount = if (lastSynced <= 0L) {
                    currentKeys.size
                } else {
                    currentKeys.count { it !in lastKeys }
                }
                val unsyncedBytes = when {
                    lastSynced <= 0L -> totalBytes
                    unsyncedCount == 0 -> 0L
                    totalBytes > lastBytes -> totalBytes - lastBytes
                    else -> (unsyncedCount * 1024L).coerceAtMost(totalBytes)
                }
                _state.update {
                    it.copy(
                        syncStorageBytes = totalBytes,
                        maxSyncBytes = MAX_SYNC_BODY_BYTES.toLong(),
                        lastSyncedAt = lastSynced,
                        unsyncedItemCount = unsyncedCount,
                        unsyncedBytes = unsyncedBytes
                    )
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun markSnapshotSynced(payload: JSONObject, syncTimeMs: Long) {
        try {
            val totalBytes = payload.toString().toByteArray(Charsets.UTF_8).size.toLong()
            val keys = extractItemKeys(payload)
            prefs.edit()
                .putStringSet("last_synced_keys_v1", keys)
                .putLong("last_synced_bytes_v1", totalBytes)
                .apply()
            _state.update {
                it.copy(
                    syncStorageBytes = totalBytes,
                    maxSyncBytes = MAX_SYNC_BODY_BYTES.toLong(),
                    lastSyncedAt = syncTimeMs,
                    unsyncedItemCount = 0,
                    unsyncedBytes = 0L
                )
            }
        } catch (_: Exception) {
        }
    }

    private fun extractItemKeys(payload: JSONObject): Set<String> {
        val keys = mutableSetOf<String>()
        val sites = payload.optJSONArray("sites")
        if (sites != null) {
            for (i in 0 until sites.length()) {
                val so = sites.optJSONObject(i) ?: continue
                val domain = so.optString("domain", "")
                if (domain.isNotBlank()) keys.add("site:$domain")
                val links = so.optJSONArray("links")
                if (links != null) {
                    for (j in 0 until links.length()) {
                        val u = links.optJSONObject(j)?.optString("url", "") ?: ""
                        if (u.isNotBlank()) keys.add("link:$u")
                    }
                }
            }
        }
        val media = payload.optJSONObject("media")
        if (media != null) {
            val pls = media.optJSONArray("playlists")
            if (pls != null) {
                for (i in 0 until pls.length()) {
                    val p = pls.optString(i, "")
                    if (p.isNotBlank()) keys.add("pl:$p")
                }
            }
            val dls = media.optJSONArray("downloads")
            if (dls != null) {
                for (i in 0 until dls.length()) {
                    val o = dls.optJSONObject(i) ?: continue
                    val u = o.optString("url", "")
                    val t = o.optString("title", "")
                    if (u.isNotBlank()) keys.add("dl:$u|$t")
                }
            }
            val av = media.optJSONArray("archivedVideos")
            if (av != null) {
                for (i in 0 until av.length()) {
                    val id = av.optJSONObject(i)?.optString("id", "") ?: ""
                    if (id.isNotBlank()) keys.add("av:$id")
                }
            }
            val ap = media.optJSONArray("archivedPlaylists")
            if (ap != null) {
                for (i in 0 until ap.length()) {
                    val id = ap.optJSONObject(i)?.optString("id", "") ?: ""
                    if (id.isNotBlank()) keys.add("ap:$id")
                }
            }
        }
        val desktop = payload.optJSONArray("desktopSites")
        if (desktop != null) {
            for (i in 0 until desktop.length()) {
                val d = desktop.optString(i, "")
                if (d.isNotBlank()) keys.add("desk:$d")
            }
        }
        return keys
    }

    private suspend fun syncWithPairedDevice(
        peer: PairedSyncDevice,
        host: String,
        port: Int
    ): Boolean {
        _state.update {
            it.copy(
                isSyncing = true,
                statusMessage = "Syncing with ${peer.deviceName}..."
            )
        }
        return try {
            val localPayload = buildLocalSyncPayload()
            val encryptedBody = encryptJson(localPayload.toString(), peer.secretKeyBase64)
            val envelope = JSONObject().apply {
                put("deviceId", deviceId)
                put("deviceName", deviceName)
                put("payload", encryptedBody)
            }
            val req = Request.Builder()
                .url("http://$host:$port/sync")
                .post(envelope.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
            wifiHttpClient().newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    _state.update {
                        it.copy(
                            isSyncing = false,
                            statusMessage = "Sync with ${peer.deviceName} failed (${resp.code})"
                        )
                    }
                    return false
                }
                val respJson = JSONObject(resp.body?.string().orEmpty())
                val encResp = respJson.getString("payload")
                val decryptedStr = decryptJson(encResp, peer.secretKeyBase64)
                val remotePayload = JSONObject(decryptedStr)
                val summary = applyRemoteSyncPayload(remotePayload, peer.deviceId, peer.deviceName)
                val nowMs = System.currentTimeMillis()
                val updatedPeer = peer.copy(
                    lastKnownHost = host,
                    lastKnownPort = port,
                    lastSyncedAt = nowMs
                )
                upsertPairedDevice(updatedPeer)
                markSnapshotSynced(buildLocalSyncPayload(), nowMs)
                _state.update {
                    it.copy(
                        isSyncing = false,
                        statusMessage = "Synced with ${peer.deviceName}",
                        lastSyncSummary = summary
                    )
                }
                true
            }
        } catch (e: Exception) {
            _state.update {
                it.copy(
                    isSyncing = false,
                    statusMessage = "Could not reach ${peer.deviceName} on Wi-Fi"
                )
            }
            false
        }
    }

    // ── Embedded Local HTTP Server (ServerSocket) + NSD mDNS Discovery ────────

    private fun startServerAndNsd() {
        serverJob?.cancel()
        serverJob = scope.launch {
            try {
                val ss = ServerSocket().apply {
                    reuseAddress = true
                    bind(java.net.InetSocketAddress("0.0.0.0", 0), 50)
                }
                serverSocket = ss
                val port = ss.localPort
                val localIp = findLocalIpv4()
                _state.update {
                    it.copy(
                        listeningPort = port,
                        localAddress = localIp,
                        statusMessage = "Listening on Wi-Fi"
                    )
                }
                acquireMulticastLock()
                registerNsdService(port)
                startNsdDiscovery()

                while (isActive && !ss.isClosed) {
                    val client = try {
                        ss.accept()
                    } catch (_: Exception) {
                        break
                    }
                    scope.launch {
                        handleClientSocket(client)
                    }
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        statusMessage = "Sync listener error: ${e.message ?: "unknown"}"
                    )
                }
            }
        }
    }

    private fun stopServerAndNsd() {
        serverJob?.cancel()
        serverJob = null
        try { serverSocket?.close() } catch (_: Exception) {}
        serverSocket = null
        try {
            registrationListener?.let { nsdManager?.unregisterService(it) }
        } catch (_: Exception) {}
        registrationListener = null
        try {
            discoveryListener?.let { nsdManager?.stopServiceDiscovery(it) }
        } catch (_: Exception) {}
        discoveryListener = null
        resolvingServices.clear()
        releaseMulticastLock()
    }

    private suspend fun handleClientSocket(socket: Socket) {
        socket.use { s ->
            s.soTimeout = 20_000
            val input = BufferedInputStream(s.getInputStream())
            val output = s.getOutputStream()

            val headerBytes = ByteArrayOutputStream()
            var prev3 = 0
            var prev2 = 0
            var prev1 = 0
            var b: Int
            var totalHeader = 0
            while (totalHeader < 16 * 1024) {
                b = input.read()
                if (b == -1) return
                headerBytes.write(b)
                totalHeader++
                if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) {
                    break
                }
                prev3 = prev2
                prev2 = prev1
                prev1 = b
            }

            val headerText = headerBytes.toString("UTF-8")
            val lines = headerText.split("\r\n")
            val requestLine = lines.firstOrNull()?.split(" ") ?: return
            if (requestLine.size < 2) return
            val method = requestLine[0].uppercase()
            val path = requestLine[1].substringBefore("?")

            var contentLength = 0
            for (i in 1 until lines.size) {
                val line = lines[i]
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val name = line.substring(0, colon).trim().lowercase()
                    if (name == "content-length") {
                        contentLength = line.substring(colon + 1).trim().toIntOrNull() ?: 0
                    }
                }
            }

            if (contentLength < 0 || contentLength > MAX_SYNC_BODY_BYTES) {
                writeHttpResponse(output, 413, """{"error":"Payload too large"}""")
                return
            }

            val bodyBuf = ByteArray(contentLength)
            var readSoFar = 0
            while (readSoFar < contentLength) {
                val n = input.read(bodyBuf, readSoFar, contentLength - readSoFar)
                if (n == -1) break
                readSoFar += n
            }
            val bodyStr = String(bodyBuf, 0, readSoFar, Charsets.UTF_8)
            val remoteHost = s.inetAddress?.hostAddress

            when {
                method == "GET" && path == "/info" -> {
                    val info = JSONObject().apply {
                        put("deviceId", deviceId)
                        put("deviceName", deviceName)
                        put("port", _state.value.listeningPort)
                    }
                    writeHttpResponse(output, 200, info.toString())
                }

                method == "POST" && path == "/pair" -> {
                    handlePairRequest(bodyStr, remoteHost, output)
                }

                method == "POST" && path == "/sync" -> {
                    handleSyncRequest(bodyStr, remoteHost, output)
                }

                else -> {
                    writeHttpResponse(output, 404, """{"error":"Not found"}""")
                }
            }
        }
    }

    private fun handlePairRequest(bodyStr: String, remoteHost: String?, output: OutputStream) {
        val currentCode = _state.value.activePairingCode
        val expiresAt = _state.value.pairingExpiresAt
        if (currentCode.isNullOrBlank() || System.currentTimeMillis() > expiresAt) {
            writeHttpResponse(output, 403, """{"error":"Pairing mode is not active on this device"}""")
            return
        }
        try {
            val req = JSONObject(bodyStr)
            val providedCode = req.optString("pairingCode", "").trim()
            if (providedCode != currentCode) {
                writeHttpResponse(output, 403, """{"error":"Wrong pairing code"}""")
                return
            }
            val peerId = req.getString("deviceId")
            val peerName = req.optString("deviceName", "Brow Device")
            val peerPort = req.optInt("port", 0)

            val secretBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
            val secretKeyB64 = Base64.encodeToString(secretBytes, Base64.NO_WRAP)

            val peer = PairedSyncDevice(
                deviceId = peerId,
                deviceName = peerName,
                secretKeyBase64 = secretKeyB64,
                lastKnownHost = remoteHost,
                lastKnownPort = peerPort,
                lastSyncedAt = 0L
            )
            upsertPairedDevice(peer)
            _state.update {
                it.copy(
                    activePairingCode = null,
                    pairingExpiresAt = 0L,
                    statusMessage = "Paired with $peerName"
                )
            }

            val resp = JSONObject().apply {
                put("deviceId", deviceId)
                put("deviceName", deviceName)
                put("secretKey", secretKeyB64)
            }
            writeHttpResponse(output, 200, resp.toString())
        } catch (e: Exception) {
            writeHttpResponse(output, 400, """{"error":"Invalid pairing request"}""")
        }
    }

    private suspend fun handleSyncRequest(bodyStr: String, remoteHost: String?, output: OutputStream) {
        try {
            val envelope = JSONObject(bodyStr)
            val peerId = envelope.getString("deviceId")
            val peerName = envelope.optString("deviceName", "Brow Device")
            val encPayload = envelope.getString("payload")
            val paired = _state.value.pairedDevices.firstOrNull { it.deviceId == peerId }
            if (paired == null) {
                writeHttpResponse(output, 401, """{"error":"Device is not paired"}""")
                return
            }

            val decryptedStr = decryptJson(encPayload, paired.secretKeyBase64)
            val remotePayload = JSONObject(decryptedStr)

            _state.update { it.copy(isSyncing = true, statusMessage = "Receiving sync from $peerName...") }
            val summary = applyRemoteSyncPayload(remotePayload, peerId, peerName)

            val updatedLocalPayload = buildLocalSyncPayload()
            val encResponse = encryptJson(updatedLocalPayload.toString(), paired.secretKeyBase64)
            val respObj = JSONObject().apply {
                put("deviceId", deviceId)
                put("deviceName", deviceName)
                put("payload", encResponse)
            }

            val nowMs = System.currentTimeMillis()
            upsertPairedDevice(
                paired.copy(
                    deviceName = peerName,
                    lastKnownHost = remoteHost ?: paired.lastKnownHost,
                    lastSyncedAt = nowMs
                )
            )
            markSnapshotSynced(updatedLocalPayload, nowMs)
            _state.update {
                it.copy(
                    isSyncing = false,
                    statusMessage = "Synced with $peerName",
                    lastSyncSummary = summary
                )
            }
            writeHttpResponse(output, 200, respObj.toString())
        } catch (e: Exception) {
            _state.update {
                it.copy(isSyncing = false, statusMessage = "Incoming sync failed")
            }
            writeHttpResponse(output, 400, """{"error":"Sync verification failed"}""")
        }
    }

    private fun writeHttpResponse(output: OutputStream, statusCode: Int, jsonBody: String) {
        val bodyBytes = jsonBody.toByteArray(Charsets.UTF_8)
        val statusText = when (statusCode) {
            200 -> "OK"
            401 -> "Unauthorized"
            403 -> "Forbidden"
            404 -> "Not Found"
            413 -> "Payload Too Large"
            else -> "Bad Request"
        }
        val headers = "HTTP/1.1 $statusCode $statusText\r\n" +
            "Content-Type: application/json; charset=utf-8\r\n" +
            "Content-Length: ${bodyBytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        output.write(headers.toByteArray(Charsets.UTF_8))
        output.write(bodyBytes)
        output.flush()
    }

    private fun registerNsdService(port: Int) {
        try {
            val mgr = appCtx.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
            nsdManager = mgr
            val serviceInfo = NsdServiceInfo().apply {
                serviceName = "BrowSync-$deviceId"
                serviceType = NSD_SERVICE_TYPE
                setPort(port)
            }
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(info: NsdServiceInfo) {}
                override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
                override fun onServiceUnregistered(info: NsdServiceInfo) {}
                override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
            }
            registrationListener = listener
            mgr.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (_: Exception) {
        }
    }

    private fun startNsdDiscovery() {
        try {
            val mgr = nsdManager ?: (appCtx.getSystemService(Context.NSD_SERVICE) as? NsdManager) ?: return
            nsdManager = mgr
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) {}
                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}

                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    val sName = serviceInfo.serviceName ?: return
                    if (!sName.startsWith("BrowSync-")) return
                    val foundId = sName.removePrefix("BrowSync-")
                    if (foundId == deviceId) return
                    if (!resolvingServices.add(sName)) return

                    @Suppress("DEPRECATION")
                    mgr.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(si: NsdServiceInfo, errorCode: Int) {
                            resolvingServices.remove(sName)
                        }

                        override fun onServiceResolved(si: NsdServiceInfo) {
                            resolvingServices.remove(sName)
                            @Suppress("DEPRECATION")
                            val host = si.host?.hostAddress ?: return
                            val port = si.port
                            if (port <= 0) return
                            scope.launch {
                                val resolvedName = fetchPeerDeviceName(host, port) ?: foundId
                                val peer = DiscoveredSyncPeer(
                                    serviceName = sName,
                                    deviceId = foundId,
                                    deviceName = resolvedName,
                                    host = host,
                                    port = port
                                )
                                _state.update { cur ->
                                    val filtered = cur.nearbyPeers.filterNot { it.deviceId == foundId }
                                    cur.copy(nearbyPeers = filtered + peer)
                                }
                                // Auto-sync immediately if this peer is already paired!
                                triggerAutoSyncIfPeersNearby()
                            }
                        }
                    })
                }

                override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                    val sName = serviceInfo.serviceName ?: return
                    val lostId = sName.removePrefix("BrowSync-")
                    _state.update { cur ->
                        cur.copy(nearbyPeers = cur.nearbyPeers.filterNot { it.deviceId == lostId })
                    }
                }
            }
            discoveryListener = listener
            mgr.discoverServices(NSD_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (_: Exception) {
        }
    }

    private fun fetchPeerDeviceName(host: String, port: Int): String? {
        return try {
            val req = Request.Builder().url("http://$host:$port/info").get().build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                JSONObject(resp.body?.string().orEmpty()).optString("deviceName", "").ifBlank { null }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun acquireMulticastLock() {
        try {
            val wm = appCtx.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
            if (multicastLock == null) {
                multicastLock = wm.createMulticastLock("BrowWifiSyncLock").apply {
                    setReferenceCounted(false)
                }
            }
            if (multicastLock?.isHeld != true) {
                multicastLock?.acquire()
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseMulticastLock() {
        try {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        } catch (_: Exception) {
        }
    }

    // ── AES-256-GCM Encryption ──────────────────────────────────────────────

    private fun encryptJson(plainText: String, keyBase64: String): String {
        val keyBytes = Base64.decode(keyBase64, Base64.NO_WRAP)
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        val cipherText = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + cipherText.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherText, 0, combined, iv.size, cipherText.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptJson(encoded: String, keyBase64: String): String {
        val keyBytes = Base64.decode(keyBase64, Base64.NO_WRAP)
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        val iv = combined.copyOfRange(0, 12)
        val cipherText = combined.copyOfRange(12, combined.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(cipherText), Charsets.UTF_8)
    }

    // ── Persistence & Network Helpers ───────────────────────────────────────

    private fun upsertPairedDevice(device: PairedSyncDevice) {
        val updated = _state.value.pairedDevices
            .filterNot { it.deviceId == device.deviceId } + device
        savePairedDevices(updated)
        _state.update { it.copy(pairedDevices = updated) }
    }

    private fun loadPairedDevices(): List<PairedSyncDevice> {
        return try {
            val raw = prefs.getString("paired_devices_v1", null) ?: return emptyList()
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("deviceId", "")
                    val key = o.optString("secretKey", "")
                    if (id.isNotBlank() && key.isNotBlank()) {
                        add(
                            PairedSyncDevice(
                                deviceId = id,
                                deviceName = o.optString("deviceName", "Brow Device"),
                                secretKeyBase64 = key,
                                lastKnownHost = o.optString("lastKnownHost", "").ifBlank { null },
                                lastKnownPort = o.optInt("lastKnownPort", 0),
                                lastSyncedAt = o.optLong("lastSyncedAt", 0L)
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun savePairedDevices(list: List<PairedSyncDevice>) {
        try {
            val arr = JSONArray()
            list.forEach { d ->
                arr.put(
                    JSONObject().apply {
                        put("deviceId", d.deviceId)
                        put("deviceName", d.deviceName)
                        put("secretKey", d.secretKeyBase64)
                        put("lastKnownHost", d.lastKnownHost ?: "")
                        put("lastKnownPort", d.lastKnownPort)
                        put("lastSyncedAt", d.lastSyncedAt)
                    }
                )
            }
            prefs.edit().putString("paired_devices_v1", arr.toString()).apply()
        } catch (_: Exception) {
        }
    }

    private fun loadRemoteTabs(): List<RemoteDeviceTabs> {
        return try {
            val raw = prefs.getString("remote_tabs_v1", null) ?: return emptyList()
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val tArr = o.optJSONArray("tabs") ?: JSONArray()
                    val tabs = buildList {
                        for (j in 0 until tArr.length()) {
                            val to = tArr.optJSONObject(j) ?: continue
                            val url = to.optString("url", "")
                            if (url.isNotBlank()) {
                                add(
                                    SyncedTabSnapshot(
                                        url = url,
                                        title = to.optString("title", url),
                                        siteDomain = to.optString("siteDomain", "")
                                    )
                                )
                            }
                        }
                    }
                    add(
                        RemoteDeviceTabs(
                            deviceId = o.optString("deviceId", ""),
                            deviceName = o.optString("deviceName", "Other Device"),
                            updatedAt = o.optLong("updatedAt", 0L),
                            tabs = tabs
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveRemoteTabs(list: List<RemoteDeviceTabs>) {
        try {
            val arr = JSONArray()
            list.forEach { r ->
                val tArr = JSONArray()
                r.tabs.forEach { t ->
                    tArr.put(
                        JSONObject().apply {
                            put("url", t.url)
                            put("title", t.title)
                            put("siteDomain", t.siteDomain)
                        }
                    )
                }
                arr.put(
                    JSONObject().apply {
                        put("deviceId", r.deviceId)
                        put("deviceName", r.deviceName)
                        put("updatedAt", r.updatedAt)
                        put("tabs", tArr)
                    }
                )
            }
            prefs.edit().putString("remote_tabs_v1", arr.toString()).apply()
        } catch (_: Exception) {
        }
    }

    private fun findWifiNetwork(): android.net.Network? {
        return try {
            val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return null
            @Suppress("DEPRECATION")
            val networks = cm.allNetworks
            networks.firstOrNull { net ->
                val caps = cm.getNetworkCapabilities(net) ?: return@firstOrNull false
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) &&
                    !caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun wifiHttpClient(): OkHttpClient {
        val wifiNet = findWifiNetwork() ?: return http
        return try {
            http.newBuilder()
                .socketFactory(wifiNet.socketFactory)
                .build()
        } catch (_: Exception) {
            http
        }
    }

    private fun findLocalIpv4(): String? {
        // 1. Prefer ConnectivityManager Wi-Fi LinkProperties (immune to VPN tun0/wg0 interfaces)
        try {
            val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            val wifiNet = findWifiNetwork()
            if (cm != null && wifiNet != null) {
                val lp = cm.getLinkProperties(wifiNet)
                val wifiIp = lp?.linkAddresses
                    ?.map { it.address }
                    ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress && !it.isLinkLocalAddress }
                    ?.hostAddress
                if (!wifiIp.isNullOrBlank()) return wifiIp
            }
        } catch (_: Exception) {
        }

        // 2. Fallback: scan NetworkInterfaces, strictly preferring wlan/wifi and skipping VPN/cellular
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val excludedPrefixes = listOf("tun", "wg", "ppp", "rmnet", "ccmni", "v4-rmnet", "dummy", "lo")
            val candidates = mutableListOf<Pair<Int, String>>()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                val name = iface.name.lowercase()
                if (excludedPrefixes.any { name.startsWith(it) }) continue
                val priority = when {
                    name.startsWith("wlan") || name.startsWith("wifi") -> 0
                    name.startsWith("ap") || name.startsWith("swlan") -> 1
                    name.startsWith("eth") -> 2
                    else -> 3
                }
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        val host = addr.hostAddress
                        if (!host.isNullOrBlank() && !host.startsWith("169.254.") && !host.startsWith("172.16.0.2")) {
                            candidates.add(priority to host)
                        }
                    }
                }
            }
            candidates.minByOrNull { it.first }?.second
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val NSD_SERVICE_TYPE = "_browsync._tcp."
        private const val PAIRING_TTL_MS = 5 * 60 * 1000L
        private const val AUTO_SYNC_COOLDOWN_MS = 30_000L
        private const val MAX_SYNC_BODY_BYTES = 24 * 1024 * 1024 // 24 MB cap for metadata + thumbnails
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}

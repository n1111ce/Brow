package com.brow.browser.download

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.brow.browser.data.DetectedMedia
import com.brow.browser.data.DownloadStatus
import com.brow.browser.data.DownloadTask
import com.brow.browser.data.MediaKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

import com.brow.browser.engine.GeckoEngineManager

class MediaDownloadManager(
    private val context: Context,
    private val geckoProvider: () -> GeckoEngineManager
) {

    private val exceptionHandler = CoroutineExceptionHandler { _, _ -> }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .build()

    private val prefs = context.applicationContext.getSharedPreferences("brow_downloads_history", Context.MODE_PRIVATE)

    private val _downloads = MutableStateFlow<List<DownloadTask>>(emptyList())
    val downloads: StateFlow<List<DownloadTask>> = _downloads.asStateFlow()

    init {
        restorePersistedDownloads()
    }

    suspend fun inspectHlsVariants(
        media: DetectedMedia,
        fallbackPageUrl: String = ""
    ): Result<List<HlsVariant>> = withContext(Dispatchers.IO) {
        try {
            val effHeaders = enrichHeaders(media.headers, media.pageUrl.ifBlank { fallbackPageUrl })
            val text = fetchText(media.url, effHeaders)
            val parsed = HlsParser.parse(text, media.url)
            if (parsed.isMaster && parsed.variants.isNotEmpty()) {
                Result.success(parsed.variants)
            } else {
                Result.success(
                    listOf(
                        HlsVariant(
                            label = "Default Stream (${parsed.segments.size} segments)",
                            bandwidth = 0L,
                            resolution = null,
                            url = media.url
                        )
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun startDirectDownload(
        media: DetectedMedia,
        customName: String = "",
        fallbackPageUrl: String = "",
        replaceTaskId: String? = null
    ) {
        val taskId = replaceTaskId ?: UUID.randomUUID().toString()
        val ext = guessVideoExtension(media.url, media.contentType)
        val safeName = sanitizeFileName(customName.ifBlank { media.fileNameHint })
        val finalFileName = if (safeName.endsWith(".$ext", ignoreCase = true)) safeName else "$safeName.$ext"
        val effPageUrl = media.pageUrl.ifBlank { fallbackPageUrl }
        val effHeaders = enrichHeaders(media.headers, effPageUrl)
        val enrichedMedia = media.copy(pageUrl = effPageUrl, headers = effHeaders)

        upsertTask(
            DownloadTask(
                id = taskId,
                title = finalFileName,
                url = media.url,
                kind = media.kind,
                progress = 0f,
                status = DownloadStatus.DOWNLOADING,
                statusText = "Starting turbo download...",
                thumbnailUrl = media.thumbnailUrl,
                sourceMedia = enrichedMedia
            )
        )
        DownloadForegroundService.ensureRunning(context)

        activeJobs[taskId]?.cancel()
        activeJobs[taskId] = scope.launch {
            val tempFile = File(context.cacheDir, "direct_$taskId.tmp")
            try {
                val mime = when (ext) {
                    "webm" -> "video/webm"
                    "mkv" -> "video/x-matroska"
                    else -> "video/mp4"
                }

                // Probe file size & Range support for 6-part parallel turbo download
                var contentLength = -1L
                var supportsRanges = false
                try {
                    val headReq = buildRequest(media.url, effHeaders).newBuilder().head().build()
                    http.newCall(headReq).execute().use { headResp ->
                        if (headResp.isSuccessful) {
                            contentLength = headResp.header("Content-Length")?.toLongOrNull() ?: -1L
                            supportsRanges = headResp.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                        }
                    }
                } catch (_: Exception) {
                }

                val startTime = System.currentTimeMillis()
                val saved: Pair<String, String?>

                if (supportsRanges && contentLength > 4L * 1024L * 1024L) {
                    // Turbo 6-connection parallel byte-range download (IDM-style) with proper structured concurrency
                    val parts = 6
                    val chunkSize = contentLength / parts
                    val downloadedBytes = java.util.concurrent.atomic.AtomicLong(0L)
                    java.io.RandomAccessFile(tempFile, "rw").use { it.setLength(contentLength) }

                    coroutineScope {
                        (0 until parts).map { partIdx ->
                            async(Dispatchers.IO) {
                                val rangeStart = partIdx * chunkSize
                                val rangeEnd = if (partIdx == parts - 1) contentLength - 1 else (rangeStart + chunkSize - 1)
                                var writtenInPart = 0L
                                var lastErr: Exception? = null
                                val maxPartRetries = 4

                                for (attempt in 1..maxPartRetries) {
                                    val curStart = rangeStart + writtenInPart
                                    if (curStart > rangeEnd) break
                                    try {
                                        val partReq = buildRequest(media.url, effHeaders).newBuilder()
                                            .header("Range", "bytes=$curStart-$rangeEnd")
                                            .build()
                                        http.newCall(partReq).execute().use { resp ->
                                            if (!resp.isSuccessful && resp.code != 206) {
                                                throw IllegalStateException("Range HTTP ${resp.code}")
                                            }
                                            val body = resp.body ?: throw IllegalStateException("Empty range body")
                                            java.io.RandomAccessFile(tempFile, "rw").use { raf ->
                                                raf.seek(curStart)
                                                body.byteStream().use { input ->
                                                    val buf = ByteArray(64 * 1024)
                                                    var read: Int
                                                    while (input.read(buf).also { read = it } != -1) {
                                                        raf.write(buf, 0, read)
                                                        writtenInPart += read
                                                        val totalDone = downloadedBytes.addAndGet(read.toLong())
                                                        val p = (totalDone.toFloat() / contentLength.toFloat()).coerceIn(0f, 0.96f)
                                                        val elapsedSec = ((System.currentTimeMillis() - startTime) / 1000.0).coerceAtLeast(0.2)
                                                        val speedMbps = (totalDone / (1024.0 * 1024.0)) / elapsedSec
                                                        updateTask(taskId) {
                                                            it.copy(
                                                                progress = p,
                                                                statusText = "${formatMb(totalDone)} / ${formatMb(contentLength)} • ${String.format("%.1f", speedMbps)} MB/s"
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        lastErr = null
                                        break
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        lastErr = e
                                        if (attempt < maxPartRetries) delay(attempt * 1000L)
                                    }
                                }
                                if (lastErr != null) throw lastErr
                            }
                        }.awaitAll()
                    }

                    updateTask(taskId) { it.copy(status = DownloadStatus.MUXING, statusText = "Saving to Movies/Brow...") }
                    saved = writeToMovies(finalFileName, mime) { out ->
                        tempFile.inputStream().use { input -> input.copyTo(out, 64 * 1024) }
                    }
                } else {
                    // Single high-throughput buffered stream fallback
                    http.newCall(buildRequest(media.url, effHeaders)).execute().use { resp ->
                        if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                        val body = resp.body ?: throw IllegalStateException("Empty body")
                        val total = body.contentLength()
                        saved = writeToMovies(finalFileName, mime) { out ->
                            body.byteStream().use { input ->
                                val buf = ByteArray(64 * 1024)
                                var copied = 0L
                                var read: Int
                                while (input.read(buf).also { read = it } != -1) {
                                    out.write(buf, 0, read)
                                    copied += read
                                    val elapsedSec = ((System.currentTimeMillis() - startTime) / 1000.0).coerceAtLeast(0.2)
                                    val speedMbps = (copied / (1024.0 * 1024.0)) / elapsedSec
                                    if (total > 0) {
                                        val p = (copied.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                        updateTask(taskId) {
                                            it.copy(
                                                progress = p,
                                                statusText = "${formatMb(copied)} / ${formatMb(total)} • ${String.format("%.1f", speedMbps)} MB/s"
                                            )
                                        }
                                    } else {
                                        updateTask(taskId) {
                                            it.copy(statusText = "${formatMb(copied)} • ${String.format("%.1f", speedMbps)} MB/s")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                updateTask(taskId) {
                    it.copy(
                        progress = 1f,
                        status = DownloadStatus.COMPLETED,
                        statusText = "Saved to Movies/Brow",
                        savedLocation = saved.first,
                        savedUri = saved.second
                    )
                }
            } catch (_: CancellationException) {
                updateTask(taskId) {
                    it.copy(status = DownloadStatus.FAILED, statusText = "Cancelled")
                }
            } catch (e: Exception) {
                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        statusText = "Failed: ${e.message ?: "Error"}"
                    )
                }
            } finally {
                tempFile.delete()
                activeJobs.remove(taskId)
            }
        }
    }

    fun startHlsDownload(
        media: DetectedMedia,
        variantUrl: String,
        customName: String = "",
        fallbackPageUrl: String = "",
        replaceTaskId: String? = null
    ) {
        val taskId = replaceTaskId ?: UUID.randomUUID().toString()
        val safeName = sanitizeFileName(customName.ifBlank { "hls_${System.currentTimeMillis() / 1000}" })
        val effPageUrl = media.pageUrl.ifBlank { fallbackPageUrl }
        val effHeaders = enrichHeaders(media.headers, effPageUrl)
        val enrichedMedia = media.copy(pageUrl = effPageUrl, headers = effHeaders)

        upsertTask(
            DownloadTask(
                id = taskId,
                title = safeName,
                url = variantUrl,
                kind = MediaKind.HLS,
                progress = 0f,
                status = DownloadStatus.DOWNLOADING,
                statusText = "Fetching HLS playlist...",
                thumbnailUrl = media.thumbnailUrl,
                sourceMedia = enrichedMedia,
                variantUrl = variantUrl
            )
        )
        DownloadForegroundService.ensureRunning(context)

        activeJobs[taskId]?.cancel()
        activeJobs[taskId] = scope.launch {
            val tempDir = File(context.cacheDir, "hls_$taskId").apply { mkdirs() }
            try {
                var targetUrl = variantUrl
                var parsed = HlsParser.parse(fetchText(targetUrl, effHeaders), targetUrl)
                if (parsed.isMaster && parsed.variants.isNotEmpty()) {
                    targetUrl = parsed.variants.first().url
                    parsed = HlsParser.parse(fetchText(targetUrl, effHeaders), targetUrl)
                }
                if (parsed.segments.isEmpty()) {
                    throw IllegalStateException("No segments found in HLS playlist")
                }

                val totalSegments = parsed.segments.size
                val isFmp4 = parsed.initMapUrl != null ||
                    parsed.segments.first().url.substringBefore("?").endsWith(".m4s", ignoreCase = true)
                val ext = if (isFmp4) "mp4" else "ts"
                val finalFileName = "$safeName.$ext"

                updateTask(taskId) {
                    it.copy(title = finalFileName, statusText = "0 / $totalSegments segments (0%)")
                }

                val keyCache = mutableMapOf<String, ByteArray>()
                val initBytes = parsed.initMapUrl?.let { fetchBytesWithRetry(it, effHeaders) }

                val completed = AtomicInteger(0)
                val totalBytes = java.util.concurrent.atomic.AtomicLong(0L)
                val startTime = System.currentTimeMillis()
                // Turbo 8 concurrent Firefox HTTP/2 streams
                val semaphore = Semaphore(8)

                val segmentFiles = coroutineScope {
                    parsed.segments.mapIndexed { idx, seg ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                val raw = fetchBytesWithRetry(seg.url, effHeaders)
                                val decrypted = decryptIfNeeded(raw, seg, keyCache, effHeaders)
                                val segFile = File(tempDir, "seg_${idx.toString().padStart(6, '0')}.bin")
                                segFile.writeBytes(decrypted)
                                val done = completed.incrementAndGet()
                                val bytesSoFar = totalBytes.addAndGet(decrypted.size.toLong())
                                val p = (done.toFloat() / totalSegments.toFloat()).coerceIn(0f, 0.95f)
                                val elapsedSec = ((System.currentTimeMillis() - startTime) / 1000.0).coerceAtLeast(0.2)
                                val speedMbps = (bytesSoFar / (1024.0 * 1024.0)) / elapsedSec
                                updateTask(taskId) {
                                    it.copy(
                                        progress = p,
                                        statusText = "$done/$totalSegments (${(p * 100).toInt()}%) • ${String.format("%.1f", speedMbps)} MB/s"
                                    )
                                }
                                segFile
                            }
                        }
                    }.awaitAll()
                }

                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.MUXING,
                        statusText = "Saving to Movies/Brow..."
                    )
                }

                val mime = if (isFmp4) "video/mp4" else "video/mp2t"
                val saved = writeToMovies(finalFileName, mime) { out ->
                    if (initBytes != null) out.write(initBytes)
                    segmentFiles.forEach { file ->
                        file.inputStream().use { input -> input.copyTo(out, 64 * 1024) }
                    }
                }

                updateTask(taskId) {
                    it.copy(
                        progress = 1f,
                        status = DownloadStatus.COMPLETED,
                        statusText = "Saved (${formatMb(totalBytes.get())}) to Movies/Brow",
                        savedLocation = saved.first,
                        savedUri = saved.second
                    )
                }
            } catch (_: CancellationException) {
                updateTask(taskId) {
                    it.copy(status = DownloadStatus.FAILED, statusText = "Cancelled")
                }
            } catch (e: Exception) {
                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        statusText = "HLS failed: ${e.message ?: "Error"}"
                    )
                }
            } finally {
                activeJobs.remove(taskId)
                tempDir.deleteRecursively()
            }
        }
    }

    fun retryTask(task: DownloadTask) {
        val media = task.sourceMedia ?: DetectedMedia(
            id = task.id,
            url = task.url,
            kind = task.kind
        )
        if (task.kind == MediaKind.HLS) {
            startHlsDownload(
                media = media,
                variantUrl = task.variantUrl ?: task.url,
                customName = task.title.substringBeforeLast("."),
                replaceTaskId = task.id
            )
        } else {
            startDirectDownload(
                media = media,
                customName = task.title,
                replaceTaskId = task.id
            )
        }
    }

    fun cancelDownload(taskId: String) {
        activeJobs[taskId]?.cancel()
        activeJobs.remove(taskId)
    }

    fun removeTask(taskId: String) {
        cancelDownload(taskId)
        _downloads.update { list -> list.filterNot { it.id == taskId } }
        persistDownloadsHistory()
    }

    fun clearFailed() {
        _downloads.update { list -> list.filterNot { it.status == DownloadStatus.FAILED } }
        persistDownloadsHistory()
    }

    fun clearCompleted() {
        _downloads.update { list -> list.filterNot { it.status == DownloadStatus.COMPLETED } }
        persistDownloadsHistory()
    }

    fun openDownloadedVideo(task: DownloadTask) {
        val uriStr = task.savedUri ?: return
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(uriStr), "video/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun enrichHeaders(rawHeaders: Map<String, String>, pageUrl: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        rawHeaders.forEach { (k, v) ->
            if (v.isNotBlank()) out[k] = v
        }
        val hasReferer = out.keys.any { it.equals("referer", ignoreCase = true) }
        val hasUa = out.keys.any { it.equals("user-agent", ignoreCase = true) }
        val hasAccept = out.keys.any { it.equals("accept", ignoreCase = true) }

        // Only fill Referer/User-Agent/Accept if absent; never synthesize Origin for GET requests
        if (!hasReferer && (pageUrl.startsWith("http://") || pageUrl.startsWith("https://"))) {
            out["Referer"] = pageUrl
        }
        if (!hasUa) {
            out["User-Agent"] = "Mozilla/5.0 (Android 14; Mobile; rv:135.0) Gecko/135.0 Firefox/135.0"
        }
        if (!hasAccept) {
            out["Accept"] = "*/*"
        }
        return out
    }

    private suspend fun decryptIfNeeded(
        data: ByteArray,
        segment: HlsSegment,
        keyCache: MutableMap<String, ByteArray>,
        headers: Map<String, String>
    ): ByteArray {
        val keyInfo = segment.keyInfo ?: return data
        if (!keyInfo.method.equals("AES-128", ignoreCase = true) || keyInfo.keyUrl == null) {
            return data
        }
        val keyBytes = synchronized(keyCache) { keyCache[keyInfo.keyUrl] }
            ?: fetchBytesWithRetry(keyInfo.keyUrl, headers).also { fetched ->
                synchronized(keyCache) { keyCache[keyInfo.keyUrl] = fetched }
            }
        val ivBytes = if (keyInfo.ivHex != null) {
            hexToBytes(keyInfo.ivHex.padStart(32, '0'))
        } else {
            ByteBuffer.allocate(16).putLong(0L).putLong(segment.index.toLong()).array()
        }
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(ivBytes))
        return cipher.doFinal(data)
    }

    private fun buildRequest(url: String, headers: Map<String, String>): Request {
        val reqBuilder = Request.Builder().url(url)
        headers.forEach { (k, v) ->
            if (v.isNotBlank()) reqBuilder.header(k, v)
        }
        return reqBuilder.build()
    }

    private suspend fun fetchText(url: String, headers: Map<String, String>): String {
        val referer = headers.entries.firstOrNull { it.key.equals("referer", ignoreCase = true) }?.value
        val engine = geckoProvider()
        if (engine.isBrowserFetchAvailable()) {
            val browserRes = engine.fetchTextViaBrowser(url, referer)
            if (browserRes.isSuccess) return browserRes.getOrThrow()
        }
        http.newCall(buildRequest(url, headers)).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            return resp.body?.string() ?: ""
        }
    }

    private suspend fun fetchBytesWithRetry(
        url: String,
        headers: Map<String, String>,
        maxAttempts: Int = 4
    ): ByteArray {
        val referer = headers.entries.firstOrNull { it.key.equals("referer", ignoreCase = true) }?.value
        val engine = geckoProvider()
        var lastError: Exception? = null

        for (attempt in 1..maxAttempts) {
            try {
                // Primary path: fetch through Firefox's own Gecko network stack
                // (genuine Firefox TLS/HTTP2 fingerprint + live session cookies)
                if (engine.isBrowserFetchAvailable()) {
                    val res = engine.fetchBytesViaBrowser(url, referer)
                    if (res.isSuccess) {
                        val bytes = res.getOrThrow()
                        if (bytes.isNotEmpty()) return bytes
                    } else {
                        lastError = res.exceptionOrNull() as? Exception
                            ?: IllegalStateException(res.exceptionOrNull()?.message ?: "Browser fetch failed")
                    }
                } else {
                    http.newCall(buildRequest(url, headers)).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val bytes = resp.body?.bytes()
                            if (bytes != null && bytes.isNotEmpty()) return bytes
                            throw IllegalStateException("Empty segment body")
                        }
                        lastError = IllegalStateException("HTTP ${resp.code}")
                    }
                }
            } catch (e: Exception) {
                lastError = e
            }
            if (attempt < maxAttempts) {
                delay(attempt * 800L)
            }
        }
        throw lastError ?: IllegalStateException("Segment download failed")
    }

    private fun writeToMovies(
        fileName: String,
        mimeType: String,
        writer: (OutputStream) -> Unit
    ): Pair<String, String?> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Brow")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("MediaStore insert failed")
            resolver.openOutputStream(uri)?.use { out ->
                writer(out)
            } ?: throw IllegalStateException("Cannot open MediaStore output stream")
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return "Movies/Brow/$fileName" to uri.toString()
        } else {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                "Brow"
            ).apply { mkdirs() }
            val file = File(dir, fileName)
            FileOutputStream(file).use { out -> writer(out) }
            return file.absolutePath to Uri.fromFile(file).toString()
        }
    }

    private fun upsertTask(task: DownloadTask) {
        _downloads.update { list ->
            // Remove existing entry with same ID OR any previous FAILED entry for the same URL
            val cleaned = list.filterNot {
                it.id == task.id || (it.url == task.url && it.status == DownloadStatus.FAILED)
            }
            listOf(task) + cleaned
        }
    }

    private fun updateTask(id: String, transform: (DownloadTask) -> DownloadTask) {
        var shouldPersist = false
        _downloads.update { list ->
            list.map {
                if (it.id == id) {
                    val updated = transform(it)
                    if (updated.status != it.status &&
                        (updated.status == DownloadStatus.COMPLETED || updated.status == DownloadStatus.FAILED)
                    ) {
                        shouldPersist = true
                    }
                    updated
                } else {
                    it
                }
            }
        }
        if (shouldPersist) {
            persistDownloadsHistory()
        }
    }

    private fun persistDownloadsHistory() {
        try {
            val arr = org.json.JSONArray()
            _downloads.value
                .filter { it.status == DownloadStatus.COMPLETED || it.status == DownloadStatus.FAILED }
                .take(200)
                .forEach { task ->
                    arr.put(
                        org.json.JSONObject().apply {
                            put("id", task.id)
                            put("title", task.title)
                            put("url", task.url)
                            put("kind", task.kind.name)
                            put("status", task.status.name)
                            put("statusText", task.statusText)
                            put("savedLocation", task.savedLocation ?: "")
                            put("savedUri", task.savedUri ?: "")
                            put("thumbnailUrl", task.thumbnailUrl ?: "")
                            put("variantUrl", task.variantUrl ?: "")
                        }
                    )
                }
            prefs.edit().putString("downloads_v1", arr.toString()).apply()
        } catch (_: Exception) {
        }
    }

    private fun restorePersistedDownloads() {
        try {
            val raw = prefs.getString("downloads_v1", null) ?: return
            val arr = org.json.JSONArray(raw)
            val restored = mutableListOf<DownloadTask>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() }
                val url = obj.optString("url", "")
                if (url.isBlank()) continue
                val title = obj.optString("title", "video.mp4").ifBlank { "video.mp4" }
                val kind = try {
                    MediaKind.valueOf(obj.optString("kind", "VIDEO"))
                } catch (_: Exception) {
                    MediaKind.VIDEO
                }
                val status = try {
                    DownloadStatus.valueOf(obj.optString("status", "COMPLETED"))
                } catch (_: Exception) {
                    DownloadStatus.COMPLETED
                }
                restored.add(
                    DownloadTask(
                        id = id,
                        title = title,
                        url = url,
                        kind = kind,
                        progress = if (status == DownloadStatus.COMPLETED) 1f else 0f,
                        statusText = obj.optString("statusText", if (status == DownloadStatus.COMPLETED) "Saved" else "Failed"),
                        status = status,
                        savedLocation = obj.optString("savedLocation", "").ifBlank { null },
                        savedUri = obj.optString("savedUri", "").ifBlank { null },
                        thumbnailUrl = obj.optString("thumbnailUrl", "").ifBlank { null },
                        variantUrl = obj.optString("variantUrl", "").ifBlank { null }
                    )
                )
            }
            if (restored.isNotEmpty()) {
                _downloads.value = restored
            }
        } catch (_: Exception) {
        }
    }

    private fun guessVideoExtension(url: String, contentType: String): String {
        val clean = url.substringBefore("?").substringBefore("#").lowercase()
        return when {
            clean.endsWith(".webm") || contentType.contains("webm") -> "webm"
            clean.endsWith(".mkv") || contentType.contains("matroska") -> "mkv"
            clean.endsWith(".mov") -> "mov"
            else -> "mp4"
        }
    }

    private fun sanitizeFileName(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(48).ifBlank { "video" }
    }

    private fun formatMb(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return String.format("%.1f MB", mb)
    }

    private fun hexToBytes(hex: String): ByteArray {
        val len = hex.length
        val out = ByteArray(len / 2)
        for (i in 0 until len step 2) {
            out[i / 2] = ((Character.digit(hex[i], 16) shl 4) + Character.digit(hex[i + 1], 16)).toByte()
        }
        return out
    }
}

package com.brow.browser.download

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.brow.browser.data.DetectedMedia
import com.brow.browser.data.DownloadIssueEvent
import com.brow.browser.data.DownloadIssueKind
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
import java.io.IOException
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

    private class CorruptDownloadException(message: String) : Exception(message)

    private data class VideoProbeMeta(
        val qualityLabel: String? = null,
        val durationMs: Long = 0L,
        val width: Int = 0,
        val height: Int = 0,
        val fileSizeBytes: Long = 0L,
        val fingerprint: String? = null,
        val hasAudio: Boolean? = null
    )

    private val exceptionHandler = CoroutineExceptionHandler { _, _ -> }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val userCancelledIds = ConcurrentHashMap.newKeySet<String>()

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

    private val _pendingDownloadIssue = MutableStateFlow<DownloadIssueEvent?>(null)
    val pendingDownloadIssue: StateFlow<DownloadIssueEvent?> = _pendingDownloadIssue.asStateFlow()

    private val _playlists = MutableStateFlow<List<String>>(emptyList())
    val playlists: StateFlow<List<String>> = _playlists.asStateFlow()

    private val _archivedVideos = MutableStateFlow<List<com.brow.browser.data.ArchivedVideoEntry>>(emptyList())
    val archivedVideos: StateFlow<List<com.brow.browser.data.ArchivedVideoEntry>> = _archivedVideos.asStateFlow()

    private val _archivedPlaylists = MutableStateFlow<List<com.brow.browser.data.ArchivedPlaylistEntry>>(emptyList())
    val archivedPlaylists: StateFlow<List<com.brow.browser.data.ArchivedPlaylistEntry>> = _archivedPlaylists.asStateFlow()

    private val playlistExporter = PlaylistExporter(
        context = context.applicationContext,
        onExportSaved = { playlistName, outputFile, fileName, qualityLabel, width, height, durationMs ->
            val saved = writeToMovies(fileName, "video/mp4", subfolder = "Exports") { out ->
                outputFile.inputStream().use { input -> input.copyTo(out, 64 * 1024) }
            }
            val sizeBytes = outputFile.length()
            val fp = computeFileFingerprint(outputFile)
            val exportTask = DownloadTask(
                id = UUID.randomUUID().toString(),
                title = fileName,
                url = saved.second ?: saved.first,
                kind = MediaKind.VIDEO,
                progress = 1f,
                status = DownloadStatus.COMPLETED,
                statusText = "Exported from \"$playlistName\" (${formatMb(sizeBytes)})",
                savedLocation = saved.first,
                savedUri = saved.second,
                qualityLabel = qualityLabel,
                durationMs = durationMs.coerceAtLeast(0L),
                fileSizeBytes = sizeBytes,
                videoWidth = width,
                videoHeight = height,
                contentFingerprint = fp
            )
            _downloads.update { listOf(exportTask) + it }
            persistDownloadsHistory()
            saved
        }
    )

    val exportState: StateFlow<com.brow.browser.data.PlaylistExportState?> = playlistExporter.state

    init {
        _playlists.value = loadPlaylists()
        loadArchiveState()
        restorePersistedDownloads()
    }

    fun startPlaylistExport(
        playlistName: String,
        tasks: List<DownloadTask>,
        aspectRatio: ExportAspectRatio,
        quality: ExportQuality,
        bitrateTier: ExportBitrateTier
    ) {
        playlistExporter.startExport(playlistName, tasks, aspectRatio, quality, bitrateTier)
    }

    fun cancelPlaylistExport() = playlistExporter.cancelExport()

    fun dismissPlaylistExport() = playlistExporter.dismissState()

    fun moveTasksToPlaylist(taskIds: Set<String>, targetPlaylistRaw: String): String? {
        if (taskIds.isEmpty()) return null
        val target = createPlaylist(targetPlaylistRaw) ?: return null
        val movedTasks = _downloads.value.filter { it.id in taskIds }
        if (movedTasks.isEmpty()) return target

        _downloads.update { list ->
            list.map { task ->
                if (task.id in taskIds) {
                    val newLocation = if (task.savedLocation != null) {
                        "Movies/Brow/$target/${task.title}"
                    } else null
                    val newStatusText = if (task.status == DownloadStatus.COMPLETED && task.fileSizeBytes > 0L) {
                        "Saved (${formatMb(task.fileSizeBytes)}) to Movies/Brow/$target"
                    } else task.statusText
                    task.copy(
                        playlistName = target,
                        savedLocation = newLocation ?: task.savedLocation,
                        statusText = newStatusText
                    )
                } else {
                    task
                }
            }
        }
        persistDownloadsHistory()

        // Move underlying files on disk / MediaStore into Movies/Brow/<target>/
        scope.launch {
            movedTasks.forEach { task ->
                val uriStr = task.savedUri ?: return@forEach
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val values = ContentValues().apply {
                            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Brow/$target")
                        }
                        context.contentResolver.update(Uri.parse(uriStr), values, null, null)
                    } else {
                        val srcFile = Uri.parse(uriStr).path?.let { File(it) }
                        if (srcFile != null && srcFile.exists()) {
                            val dstDir = File(
                                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                                "Brow/$target"
                            ).apply { mkdirs() }
                            val dstFile = File(dstDir, srcFile.name)
                            if (srcFile.absolutePath != dstFile.absolutePath && srcFile.renameTo(dstFile)) {
                                _downloads.update { list ->
                                    list.map {
                                        if (it.id == task.id) {
                                            it.copy(
                                                savedLocation = dstFile.absolutePath,
                                                savedUri = Uri.fromFile(dstFile).toString()
                                            )
                                        } else it
                                    }
                                }
                                persistDownloadsHistory()
                            }
                        }
                    }
                } catch (_: Exception) {
                }
            }
        }
        return target
    }

    fun createPlaylist(rawName: String): String? {
        val clean = sanitizePlaylistFolder(rawName) ?: return null
        val current = _playlists.value
        val existing = current.firstOrNull { it.equals(clean, ignoreCase = true) }
        val target = existing ?: clean
        val updated = listOf(target) + current.filterNot { it.equals(target, ignoreCase = true) }
        if (updated != current) {
            _playlists.value = updated
            savePlaylists(updated)
        }
        return target
    }

    fun deletePlaylist(name: String) {
        val updated = _playlists.value.filterNot { it.equals(name, ignoreCase = true) }
        _playlists.value = updated
        savePlaylists(updated)
    }

    private fun sanitizePlaylistFolder(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(40)
        return cleaned.ifBlank { null }
    }

    private fun loadPlaylists(): List<String> {
        return try {
            val raw = prefs.getString("video_playlists_v1", null) ?: return emptyList()
            val arr = org.json.JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i, "").trim()
                    if (s.isNotBlank() && none { it.equals(s, ignoreCase = true) }) add(s)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun savePlaylists(list: List<String>) {
        try {
            val arr = org.json.JSONArray()
            list.forEach { arr.put(it) }
            prefs.edit().putString("video_playlists_v1", arr.toString()).apply()
        } catch (_: Exception) {
        }
    }

    fun dismissDownloadIssue() {
        _pendingDownloadIssue.value = null
    }

    fun redownloadIssueTasks(tasks: List<DownloadTask>) {
        _pendingDownloadIssue.value = null
        tasks.forEach { retryTask(it) }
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

    fun updateTaskExportMetadata(
        taskId: String,
        muteInExport: Boolean,
        trimStartMs: Long,
        trimEndMs: Long
    ) {
        val safeStart = trimStartMs.coerceAtLeast(0L)
        val safeEnd = trimEndMs.coerceAtLeast(0L)
        var changed = false
        _downloads.update { list ->
            list.map { task ->
                if (task.id == taskId) {
                    changed = true
                    task.copy(
                        muteInExport = muteInExport,
                        trimStartMs = safeStart,
                        trimEndMs = safeEnd
                    )
                } else {
                    task
                }
            }
        }
        if (changed) {
            persistDownloadsHistory()
        }
    }

    fun startDirectDownload(
        media: DetectedMedia,
        customName: String = "",
        fallbackPageUrl: String = "",
        playlistName: String? = null,
        replaceTaskId: String? = null,
        muteInExport: Boolean = false,
        trimStartMs: Long = 0L,
        trimEndMs: Long = 0L
    ) {
        val taskId = replaceTaskId ?: UUID.randomUUID().toString()
        userCancelledIds.remove(taskId)
        val resolvedPlaylist = playlistName?.let { createPlaylist(it) }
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
                qualityLabel = media.resolvedQualityLabel,
                playlistName = resolvedPlaylist,
                pageUrl = effPageUrl.ifBlank { null },
                errorReason = null,
                userCancelled = false,
                sourceMedia = enrichedMedia,
                muteInExport = muteInExport,
                trimStartMs = trimStartMs.coerceAtLeast(0L),
                trimEndMs = trimEndMs.coerceAtLeast(0L)
            )
        )
        persistDownloadsHistory()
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
                            val ct = headResp.header("Content-Type")?.lowercase() ?: ""
                            if (isErrorContentType(ct)) {
                                throw CorruptDownloadException("Server returned an error page instead of video")
                            }
                            contentLength = headResp.header("Content-Length")?.toLongOrNull() ?: -1L
                            supportsRanges = headResp.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                        }
                    }
                } catch (e: CorruptDownloadException) {
                    throw e
                } catch (_: Exception) {
                }

                val startTime = System.currentTimeMillis()
                var expectedBytes = contentLength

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
                                            val ct = resp.header("Content-Type")?.lowercase() ?: ""
                                            if (isErrorContentType(ct)) {
                                                throw CorruptDownloadException("Server returned an error page instead of video")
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
                                                        val p = (totalDone.toFloat() / contentLength.toFloat()).coerceIn(0f, 0.94f)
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
                                    } catch (e: CorruptDownloadException) {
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
                } else {
                    // Single high-throughput buffered stream into tempFile first so corrupt/partial files never pollute Movies/Brow
                    var totalExpectedFromRange = -1L
                    var copied = 0L
                    http.newCall(buildRequest(media.url, effHeaders)).execute().use { resp ->
                        if (!resp.isSuccessful && resp.code != 206) throw IllegalStateException("HTTP ${resp.code}")
                        val ct = resp.header("Content-Type")?.lowercase() ?: ""
                        if (isErrorContentType(ct)) {
                            throw CorruptDownloadException("Server returned an error page instead of video")
                        }
                        val cr = resp.header("Content-Range")
                        if (!cr.isNullOrBlank()) {
                            Regex("/(\\d+)\\s*$").find(cr)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let {
                                if (it > 0L) totalExpectedFromRange = it
                            }
                        }
                        val body = resp.body ?: throw IllegalStateException("Empty body")
                        val total = if (totalExpectedFromRange > 0L) totalExpectedFromRange else body.contentLength()
                        if (total > 0L) expectedBytes = total
                        FileOutputStream(tempFile).use { out ->
                            body.byteStream().use { input ->
                                val buf = ByteArray(64 * 1024)
                                var read: Int
                                while (input.read(buf).also { read = it } != -1) {
                                    out.write(buf, 0, read)
                                    copied += read
                                    val elapsedSec = ((System.currentTimeMillis() - startTime) / 1000.0).coerceAtLeast(0.2)
                                    val speedMbps = (copied / (1024.0 * 1024.0)) / elapsedSec
                                    if (total > 0) {
                                        val p = (copied.toFloat() / total.toFloat()).coerceIn(0f, 0.94f)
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

                    // If CDN forced a 206 Partial Content chunk on a plain GET, fetch remaining byte ranges until complete!
                    var rangeLoops = 0
                    while (totalExpectedFromRange > 0L && copied < totalExpectedFromRange && rangeLoops < 500) {
                        rangeLoops++
                        val nextReq = buildRequest(media.url, effHeaders).newBuilder()
                            .header("Range", "bytes=$copied-${totalExpectedFromRange - 1}")
                            .build()
                        var chunkBytes = 0L
                        http.newCall(nextReq).execute().use { resp ->
                            if (!resp.isSuccessful && resp.code != 206) throw IllegalStateException("Range HTTP ${resp.code}")
                            val body = resp.body ?: throw IllegalStateException("Empty continuation body")
                            FileOutputStream(tempFile, true).use { out ->
                                body.byteStream().use { input ->
                                    val buf = ByteArray(64 * 1024)
                                    var read: Int
                                    while (input.read(buf).also { read = it } != -1) {
                                        out.write(buf, 0, read)
                                        copied += read
                                        chunkBytes += read
                                        val elapsedSec = ((System.currentTimeMillis() - startTime) / 1000.0).coerceAtLeast(0.2)
                                        val speedMbps = (copied / (1024.0 * 1024.0)) / elapsedSec
                                        val p = (copied.toFloat() / totalExpectedFromRange.toFloat()).coerceIn(0f, 0.94f)
                                        updateTask(taskId) {
                                            it.copy(
                                                progress = p,
                                                statusText = "${formatMb(copied)} / ${formatMb(totalExpectedFromRange)} • ${String.format("%.1f", speedMbps)} MB/s"
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (chunkBytes <= 0L) break
                    }
                }

                // Auto-detect HLS playlist (#EXTM3U) served without .m3u8 extension and seamlessly hand off to HLS downloader!
                if (tempFile.exists() && tempFile.length() in 16..512 * 1024) {
                    val headText = try {
                        tempFile.inputStream().use { inp ->
                            val b = ByteArray(64)
                            val n = inp.read(b)
                            if (n > 0) String(b, 0, n, Charsets.UTF_8).trimStart() else ""
                        }
                    } catch (_: Exception) {
                        ""
                    }
                    if (headText.startsWith("#EXTM3U")) {
                        tempFile.delete()
                        removeTask(taskId)
                        startHlsDownload(
                            media = enrichedMedia.copy(kind = MediaKind.HLS),
                            variantUrl = media.url,
                            customName = customName,
                            qualityLabel = media.resolvedQualityLabel,
                            fallbackPageUrl = effPageUrl,
                            playlistName = resolvedPlaylist,
                            muteInExport = muteInExport,
                            trimStartMs = trimStartMs,
                            trimEndMs = trimEndMs
                        )
                        return@launch
                    }
                }

                updateTask(taskId) { it.copy(status = DownloadStatus.MUXING, progress = 0.96f, statusText = "Verifying video integrity...") }
                val meta = validateVideoFile(tempFile, ext, expectedBytes)

                val targetFolder = if (resolvedPlaylist != null) "Movies/Brow/$resolvedPlaylist" else "Movies/Brow"
                updateTask(taskId) { it.copy(status = DownloadStatus.MUXING, progress = 0.98f, statusText = "Saving to $targetFolder...") }
                val saved = writeToMovies(finalFileName, mime, subfolder = resolvedPlaylist) { out ->
                    tempFile.inputStream().use { input -> input.copyTo(out, 64 * 1024) }
                }

                updateTask(taskId) {
                    it.copy(
                        progress = 1f,
                        status = DownloadStatus.COMPLETED,
                        statusText = "Saved (${formatMb(meta.fileSizeBytes)}) to $targetFolder",
                        qualityLabel = it.qualityLabel ?: meta.qualityLabel,
                        durationMs = meta.durationMs,
                        fileSizeBytes = meta.fileSizeBytes,
                        videoWidth = meta.width,
                        videoHeight = meta.height,
                        contentFingerprint = meta.fingerprint,
                        hasAudio = meta.hasAudio,
                        errorReason = null,
                        savedLocation = saved.first,
                        savedUri = saved.second
                    )
                }
            } catch (_: CancellationException) {
                val intentional = userCancelledIds.remove(taskId)
                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.STOPPED,
                        userCancelled = intentional,
                        errorReason = if (intentional) null else "Download stopped unexpectedly",
                        statusText = if (intentional) "Stopped" else "Stopped before finishing"
                    )
                }
                if (!intentional) {
                    findTask(taskId)?.let {
                        reportDownloadIssue(it, DownloadIssueKind.STOPPED, "Download stopped before finishing.")
                    }
                }
            } catch (e: CorruptDownloadException) {
                val reason = e.message ?: "Downloaded file is corrupted"
                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.CORRUPTED,
                        errorReason = reason,
                        statusText = "Corrupt: $reason"
                    )
                }
                findTask(taskId)?.let {
                    reportDownloadIssue(it, DownloadIssueKind.CORRUPTED, reason)
                }
            } catch (e: Exception) {
                val stopped = isNetworkOrInterruptError(e) || (findTask(taskId)?.progress ?: 0f) > 0.02f
                val reason = friendlyErrorReason(e)
                if (stopped) {
                    updateTask(taskId) {
                        it.copy(
                            status = DownloadStatus.STOPPED,
                            userCancelled = false,
                            errorReason = reason,
                            statusText = "Stopped: $reason"
                        )
                    }
                    findTask(taskId)?.let {
                        reportDownloadIssue(it, DownloadIssueKind.STOPPED, reason)
                    }
                } else {
                    updateTask(taskId) {
                        it.copy(
                            status = DownloadStatus.FAILED,
                            errorReason = reason,
                            statusText = "Failed: $reason"
                        )
                    }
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
        qualityLabel: String? = null,
        fallbackPageUrl: String = "",
        playlistName: String? = null,
        replaceTaskId: String? = null,
        muteInExport: Boolean = false,
        trimStartMs: Long = 0L,
        trimEndMs: Long = 0L
    ) {
        val taskId = replaceTaskId ?: UUID.randomUUID().toString()
        userCancelledIds.remove(taskId)
        val resolvedPlaylist = playlistName?.let { createPlaylist(it) }
        val safeName = sanitizeFileName(customName.ifBlank { "hls_${System.currentTimeMillis() / 1000}" })
        val effPageUrl = media.pageUrl.ifBlank { fallbackPageUrl }
        val effHeaders = enrichHeaders(media.headers, effPageUrl)
        val enrichedMedia = media.copy(pageUrl = effPageUrl, headers = effHeaders)
        val initialQuality = qualityLabel?.takeIf { it.isNotBlank() } ?: media.resolvedQualityLabel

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
                qualityLabel = initialQuality,
                playlistName = resolvedPlaylist,
                pageUrl = effPageUrl.ifBlank { null },
                errorReason = null,
                userCancelled = false,
                sourceMedia = enrichedMedia,
                variantUrl = variantUrl,
                muteInExport = muteInExport,
                trimStartMs = trimStartMs.coerceAtLeast(0L),
                trimEndMs = trimEndMs.coerceAtLeast(0L)
            )
        )
        persistDownloadsHistory()
        DownloadForegroundService.ensureRunning(context)

        activeJobs[taskId]?.cancel()
        activeJobs[taskId] = scope.launch {
            val tempDir = File(context.cacheDir, "hls_$taskId").apply { mkdirs() }
            try {
                var targetUrl = variantUrl
                val rawPlaylist = fetchText(targetUrl, effHeaders)
                if (looksLikeHtmlText(rawPlaylist)) {
                    throw CorruptDownloadException("Playlist returned an error page instead of video stream")
                }
                var parsed = HlsParser.parse(rawPlaylist, targetUrl)
                var resolvedQuality = initialQuality
                if (parsed.isMaster && parsed.variants.isNotEmpty()) {
                    val best = parsed.variants.first()
                    targetUrl = best.url
                    if (resolvedQuality.isNullOrBlank()) {
                        resolvedQuality = best.shortQuality ?: best.resolution
                    }
                    val childPlaylist = fetchText(targetUrl, effHeaders)
                    if (looksLikeHtmlText(childPlaylist)) {
                        throw CorruptDownloadException("Stream playlist returned an error page")
                    }
                    parsed = HlsParser.parse(childPlaylist, targetUrl)
                }
                if (parsed.segments.isEmpty()) {
                    throw CorruptDownloadException("No playable video segments found in stream")
                }

                val totalSegments = parsed.segments.size
                val isFmp4 = parsed.initMapUrl != null ||
                    parsed.segments.first().url.substringBefore("?").endsWith(".m4s", ignoreCase = true)
                val ext = if (isFmp4) "mp4" else "ts"
                val finalFileName = "$safeName.$ext"

                updateTask(taskId) {
                    it.copy(
                        title = finalFileName,
                        qualityLabel = resolvedQuality ?: it.qualityLabel,
                        statusText = "0 / $totalSegments segments (0%)"
                    )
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
                                val p = (done.toFloat() / totalSegments.toFloat()).coerceIn(0f, 0.93f)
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
                        progress = 0.95f,
                        statusText = "Assembling & verifying video..."
                    )
                }

                val tempMuxFile = File(tempDir, "assembled.$ext")
                FileOutputStream(tempMuxFile).use { out ->
                    if (initBytes != null) out.write(initBytes)
                    segmentFiles.forEach { file ->
                        file.inputStream().use { input -> input.copyTo(out, 64 * 1024) }
                    }
                }

                val meta = validateVideoFile(tempMuxFile, ext, expectedBytes = -1L)

                val targetFolder = if (resolvedPlaylist != null) "Movies/Brow/$resolvedPlaylist" else "Movies/Brow"
                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.MUXING,
                        progress = 0.98f,
                        statusText = "Saving to $targetFolder..."
                    )
                }

                val mime = if (isFmp4) "video/mp4" else "video/mp2t"
                val saved = writeToMovies(finalFileName, mime, subfolder = resolvedPlaylist) { out ->
                    tempMuxFile.inputStream().use { input -> input.copyTo(out, 64 * 1024) }
                }

                updateTask(taskId) {
                    it.copy(
                        progress = 1f,
                        status = DownloadStatus.COMPLETED,
                        statusText = "Saved (${formatMb(meta.fileSizeBytes)}) to $targetFolder",
                        qualityLabel = it.qualityLabel ?: meta.qualityLabel,
                        durationMs = meta.durationMs,
                        fileSizeBytes = meta.fileSizeBytes,
                        videoWidth = meta.width,
                        videoHeight = meta.height,
                        contentFingerprint = meta.fingerprint,
                        hasAudio = meta.hasAudio,
                        errorReason = null,
                        savedLocation = saved.first,
                        savedUri = saved.second
                    )
                }
            } catch (_: CancellationException) {
                val intentional = userCancelledIds.remove(taskId)
                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.STOPPED,
                        userCancelled = intentional,
                        errorReason = if (intentional) null else "Download stopped unexpectedly",
                        statusText = if (intentional) "Stopped" else "Stopped before finishing"
                    )
                }
                if (!intentional) {
                    findTask(taskId)?.let {
                        reportDownloadIssue(it, DownloadIssueKind.STOPPED, "Download stopped before finishing.")
                    }
                }
            } catch (e: CorruptDownloadException) {
                val reason = e.message ?: "Stream output is corrupted"
                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.CORRUPTED,
                        errorReason = reason,
                        statusText = "Corrupt: $reason"
                    )
                }
                findTask(taskId)?.let {
                    reportDownloadIssue(it, DownloadIssueKind.CORRUPTED, reason)
                }
            } catch (e: Exception) {
                val stopped = isNetworkOrInterruptError(e) || (findTask(taskId)?.progress ?: 0f) > 0.02f
                val reason = friendlyErrorReason(e)
                if (stopped) {
                    updateTask(taskId) {
                        it.copy(
                            status = DownloadStatus.STOPPED,
                            userCancelled = false,
                            errorReason = reason,
                            statusText = "Stopped: $reason"
                        )
                    }
                    findTask(taskId)?.let {
                        reportDownloadIssue(it, DownloadIssueKind.STOPPED, reason)
                    }
                } else {
                    updateTask(taskId) {
                        it.copy(
                            status = DownloadStatus.FAILED,
                            errorReason = reason,
                            statusText = "HLS failed: $reason"
                        )
                    }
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
            kind = task.kind,
            pageUrl = task.pageUrl ?: "",
            qualityLabel = task.qualityLabel,
            thumbnailUrl = task.thumbnailUrl
        )
        if (task.kind == MediaKind.HLS) {
            startHlsDownload(
                media = media,
                variantUrl = task.variantUrl ?: task.url,
                customName = task.title.substringBeforeLast("."),
                qualityLabel = task.qualityLabel,
                fallbackPageUrl = task.pageUrl ?: "",
                playlistName = task.playlistName,
                replaceTaskId = task.id,
                muteInExport = task.muteInExport,
                trimStartMs = task.trimStartMs,
                trimEndMs = task.trimEndMs
            )
        } else {
            startDirectDownload(
                media = media,
                customName = task.title,
                fallbackPageUrl = task.pageUrl ?: "",
                playlistName = task.playlistName,
                replaceTaskId = task.id,
                muteInExport = task.muteInExport,
                trimStartMs = task.trimStartMs,
                trimEndMs = task.trimEndMs
            )
        }
    }

    fun cancelDownload(taskId: String) {
        userCancelledIds.add(taskId)
        activeJobs[taskId]?.cancel()
        activeJobs.remove(taskId)
    }

    fun removeTask(taskId: String) {
        cancelDownload(taskId)
        _downloads.update { list -> list.filterNot { it.id == taskId } }
        persistDownloadsHistory()
    }

    fun clearFailed() {
        _downloads.update { list ->
            list.filterNot {
                it.status == DownloadStatus.FAILED ||
                    it.status == DownloadStatus.CORRUPTED ||
                    it.status == DownloadStatus.STOPPED
            }
        }
        persistDownloadsHistory()
    }

    fun clearCompleted() {
        _downloads.update { list -> list.filterNot { it.status == DownloadStatus.COMPLETED } }
        persistDownloadsHistory()
    }

    fun openDownloadedVideo(task: DownloadTask) {
        val uriStr = task.savedUri
        if (uriStr.isNullOrBlank()) {
            if (task.savedLocation?.startsWith("Synced from") == true && task.url.startsWith("http")) {
                retryTask(task)
                return
            }
            markTaskCorruptedAndNotify(task, "Saved video file reference is missing")
            return
        }
        val integrityError = verifySavedUriIntegrity(uriStr)
        if (integrityError != null) {
            markTaskCorruptedAndNotify(task, integrityError)
            return
        }
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(uriStr), "video/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            markTaskCorruptedAndNotify(task, "Video file could not be opened or is corrupted")
        }
    }

    private fun markTaskCorruptedAndNotify(task: DownloadTask, reason: String) {
        updateTask(task.id) {
            it.copy(
                status = DownloadStatus.CORRUPTED,
                errorReason = reason,
                statusText = "Corrupt: $reason"
            )
        }
        findTask(task.id)?.let { updated ->
            reportDownloadIssue(updated, DownloadIssueKind.CORRUPTED, reason)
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
                        if (bytes.isNotEmpty() && !looksLikeHtmlOrErrorBytes(bytes)) return bytes
                        lastError = CorruptDownloadException("Segment returned an error page")
                    } else {
                        lastError = res.exceptionOrNull() as? Exception
                            ?: IllegalStateException(res.exceptionOrNull()?.message ?: "Browser fetch failed")
                    }
                } else {
                    http.newCall(buildRequest(url, headers)).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val ct = resp.header("Content-Type")?.lowercase() ?: ""
                            if (isErrorContentType(ct)) {
                                throw CorruptDownloadException("Segment returned an error page")
                            }
                            val bytes = resp.body?.bytes()
                            if (bytes != null && bytes.isNotEmpty() && !looksLikeHtmlOrErrorBytes(bytes)) return bytes
                            throw CorruptDownloadException("Empty or invalid segment body")
                        }
                        lastError = IllegalStateException("HTTP ${resp.code}")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
            if (attempt < maxAttempts) {
                delay(attempt * 800L)
            }
        }
        throw lastError ?: IllegalStateException("Segment download failed")
    }

    private fun isErrorContentType(contentType: String): Boolean {
        return contentType.startsWith("text/html") ||
            contentType.startsWith("text/plain") ||
            contentType.startsWith("application/json") ||
            contentType.startsWith("application/xml")
    }

    private fun looksLikeHtmlText(text: String): Boolean {
        val head = text.trimStart().take(128).lowercase()
        return head.startsWith("<!doctype") ||
            head.startsWith("<html") ||
            head.startsWith("<head") ||
            head.startsWith("<body") ||
            head.startsWith("{\"error")
    }

    private fun looksLikeHtmlOrErrorBytes(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return true
        val sampleLen = minOf(bytes.size, 256)
        val head = String(bytes, 0, sampleLen, Charsets.UTF_8).trimStart().lowercase()
        return head.startsWith("<!doctype") ||
            head.startsWith("<html") ||
            head.startsWith("<head") ||
            head.startsWith("<?xml") ||
            head.startsWith("{\"error") ||
            head.startsWith("{\"status")
    }

    /**
     * Validates a downloaded video file before it is moved into Movies/Brow.
     * Throws [CorruptDownloadException] with a clear human-readable reason if the file is truncated,
     * an HTML error page, has invalid container magic bytes, or fails MediaMetadataRetriever checks.
     * Returns an inferred resolution label (e.g. "1080p") if MediaMetadataRetriever detects video height.
     */
    private fun validateVideoFile(file: File, ext: String, expectedBytes: Long): VideoProbeMeta {
        if (!file.exists()) {
            throw CorruptDownloadException("Downloaded file is missing")
        }
        val actualSize = file.length()
        if (actualSize <= 0L) {
            throw CorruptDownloadException("Downloaded file is empty (0 bytes)")
        }
        if (expectedBytes > 0L && actualSize < (expectedBytes * 0.98).toLong()) {
            throw CorruptDownloadException(
                "File is incomplete (${formatMb(actualSize)} of ${formatMb(expectedBytes)})"
            )
        }

        val header = ByteArray(minOf(actualSize.toInt(), 512))
        file.inputStream().use { input ->
            var offset = 0
            while (offset < header.size) {
                val n = input.read(header, offset, header.size - offset)
                if (n <= 0) break
                offset += n
            }
        }
        if (looksLikeHtmlOrErrorBytes(header)) {
            throw CorruptDownloadException("Server returned an error page instead of a video")
        }
        if (actualSize < 16L * 1024L) {
            throw CorruptDownloadException("Downloaded file is too small (${actualSize / 1024} KB)")
        }

        val lowerExt = ext.lowercase()
        when (lowerExt) {
            "mp4", "mov", "m4v" -> {
                // ISO BMFF containers have a 4-byte box type (ftyp/styp/moov/mdat/free/wide/moof) at offset 4
                val boxType = if (header.size >= 8) String(header, 4, 4, Charsets.US_ASCII) else ""
                val validBox = boxType in setOf("ftyp", "styp", "moov", "mdat", "free", "wide", "moof", "skip")
                if (!validBox) {
                    throw CorruptDownloadException("Video container header is damaged (invalid MP4)")
                }
            }
            "webm", "mkv" -> {
                val isEbml = header.size >= 4 &&
                    (header[0].toInt() and 0xFF) == 0x1A &&
                    (header[1].toInt() and 0xFF) == 0x45 &&
                    (header[2].toInt() and 0xFF) == 0xDF &&
                    (header[3].toInt() and 0xFF) == 0xA3
                if (!isEbml) {
                    throw CorruptDownloadException("Video container header is damaged (invalid WebM/MKV)")
                }
            }
            "ts" -> {
                // MPEG-TS packets start with 0x47 sync byte (offset 0, or 188-byte cadence)
                val hasSync = header.isNotEmpty() && (
                    header[0] == 0x47.toByte() ||
                        (header.size > 188 && header[188] == 0x47.toByte()) ||
                        header.indexOf(0x47.toByte()) in 0..32
                    )
                if (!hasSync) {
                    throw CorruptDownloadException("Stream data is corrupted (missing MPEG-TS sync)")
                }
            }
        }

        val fp = computeFileFingerprint(file)

        // Verify playability and extract real video dimensions & duration using Android's MediaMetadataRetriever
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            val hasAudioTrack = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
                ?.equals("yes", ignoreCase = true) ?: false
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val width = if (rot == 90 || rot == 270) rawH else rawW
            val height = if (rot == 90 || rot == 270) rawW else rawH
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L

            if (lowerExt != "ts" && hasVideo != "yes" && width <= 0 && durationMs <= 0L) {
                throw CorruptDownloadException("Video file cannot be decoded or has no playable track")
            }
            val shortSide = if (width > 0 && height > 0) minOf(width, height) else height
            val q = if (shortSide > 0) formatHeightAsQuality(shortSide) else null
            VideoProbeMeta(
                qualityLabel = q,
                durationMs = durationMs.coerceAtLeast(0L),
                width = width.coerceAtLeast(0),
                height = height.coerceAtLeast(0),
                fileSizeBytes = actualSize,
                fingerprint = fp,
                hasAudio = hasAudioTrack
            )
        } catch (e: CorruptDownloadException) {
            throw e
        } catch (_: Exception) {
            if (lowerExt == "ts") {
                // Some devices don't parse raw .ts metadata in MediaMetadataRetriever even when valid
                VideoProbeMeta(fileSizeBytes = actualSize, fingerprint = fp)
            } else {
                throw CorruptDownloadException("Video file is damaged and cannot be played")
            }
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun computeFileFingerprint(file: File): String? {
        return try {
            val len = file.length()
            if (len <= 0L) return null
            val md = java.security.MessageDigest.getInstance("SHA-256")
            md.update(len.toString().toByteArray())
            val sampleSize = 64 * 1024
            java.io.RandomAccessFile(file, "r").use { raf ->
                val buf = ByteArray(sampleSize)
                val offsets = if (len <= sampleSize * 3L) {
                    longArrayOf(0L)
                } else {
                    longArrayOf(0L, (len / 2L) - (sampleSize / 2L), len - sampleSize)
                }
                for (off in offsets) {
                    raf.seek(off.coerceAtLeast(0L))
                    val read = raf.read(buf)
                    if (read > 0) md.update(buf, 0, read)
                }
            }
            md.digest().take(12).joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            null
        }
    }

    private fun computeUriFingerprint(uriStr: String): Pair<Long, String?> {
        return try {
            val uri = Uri.parse(uriStr)
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                val len = afd.length.coerceAtLeast(0L)
                val md = java.security.MessageDigest.getInstance("SHA-256")
                md.update(len.toString().toByteArray())
                afd.createInputStream().use { input ->
                    val buf = ByteArray(64 * 1024)
                    val firstRead = input.read(buf)
                    if (firstRead > 0) md.update(buf, 0, firstRead)
                    if (len > 192 * 1024L) {
                        val toSkip = (len / 2L) - firstRead
                        if (toSkip > 0) input.skip(toSkip)
                        val midRead = input.read(buf)
                        if (midRead > 0) md.update(buf, 0, midRead)
                    }
                }
                len to md.digest().take(12).joinToString("") { "%02x".format(it) }
            } ?: (0L to null)
        } catch (_: Exception) {
            0L to null
        }
    }

    private fun verifySavedUriIntegrity(uriStr: String): String? {
        val uri = try {
            Uri.parse(uriStr)
        } catch (_: Exception) {
            return "Invalid video file path"
        }
        try {
            val size = context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            if (size == 0L) return "Saved video file is empty (0 bytes)"
        } catch (_: Exception) {
            // Some MediaStore providers reject openAssetFileDescriptor on relocated files; verify via openInputStream
            val readable = try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val first = stream.read()
                    first != -1
                } ?: false
            } catch (_: Exception) {
                false
            }
            if (!readable) {
                return "Saved video file is missing or deleted"
            }
        }
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (hasVideo != "yes" && width <= 0 && duration <= 0L && !uriStr.endsWith(".ts", ignoreCase = true)) {
                "Video file is corrupted and cannot be played"
            } else {
                null
            }
        } catch (_: Exception) {
            if (uriStr.endsWith(".ts", ignoreCase = true)) null else "Video file is corrupted and cannot be played"
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun formatHeightAsQuality(h: Int): String {
        return when {
            h >= 2100 -> "2160p"
            h in 1400..1480 -> "1440p"
            h in 1060..1100 -> "1080p"
            h in 700..740 -> "720p"
            h in 520..560 -> "540p"
            h in 460..500 -> "480p"
            h in 340..380 -> "360p"
            h in 220..260 -> "240p"
            else -> "${h}p"
        }
    }

    private fun isNetworkOrInterruptError(e: Exception): Boolean {
        if (e is IOException) return true
        val msg = (e.message ?: "").lowercase()
        return msg.contains("timeout") ||
            msg.contains("timed out") ||
            msg.contains("reset") ||
            msg.contains("closed") ||
            msg.contains("eof") ||
            msg.contains("network") ||
            msg.contains("connect") ||
            msg.contains("abort")
    }

    private fun friendlyErrorReason(e: Exception): String {
        val msg = e.message?.trim().orEmpty()
        val lower = msg.lowercase()
        return when {
            lower.contains("timeout") || lower.contains("timed out") -> "Connection timed out"
            lower.contains("unable to resolve host") || lower.contains("unknownhost") -> "No internet connection"
            lower.contains("reset") || lower.contains("broken pipe") || lower.contains("eof") -> "Connection dropped mid-download"
            lower.contains("http 403") -> "Access expired (HTTP 403)"
            lower.contains("http 404") -> "Video link expired (HTTP 404)"
            msg.isNotBlank() -> msg
            else -> "Download interrupted"
        }
    }

    private fun findTask(taskId: String): DownloadTask? = _downloads.value.firstOrNull { it.id == taskId }

    private fun reportDownloadIssue(task: DownloadTask, kind: DownloadIssueKind, message: String) {
        _pendingDownloadIssue.update { existing ->
            if (existing != null && existing.kind == kind) {
                val merged = (existing.tasks.filterNot { it.id == task.id } + task)
                existing.copy(tasks = merged, message = message)
            } else {
                DownloadIssueEvent(tasks = listOf(task), kind = kind, message = message)
            }
        }
    }

    private fun writeToMovies(
        fileName: String,
        mimeType: String,
        subfolder: String? = null,
        writer: (OutputStream) -> Unit
    ): Pair<String, String?> {
        val cleanSub = sanitizePlaylistFolder(subfolder)
        val relDir = if (cleanSub != null) "${Environment.DIRECTORY_MOVIES}/Brow/$cleanSub" else "${Environment.DIRECTORY_MOVIES}/Brow"
        val displayDir = if (cleanSub != null) "Movies/Brow/$cleanSub" else "Movies/Brow"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("MediaStore insert failed")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    writer(out)
                } ?: throw IllegalStateException("Cannot open MediaStore output stream")
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                return "$displayDir/$fileName" to uri.toString()
            } catch (e: Exception) {
                try {
                    resolver.delete(uri, null, null)
                } catch (_: Exception) {
                }
                throw e
            }
        } else {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                if (cleanSub != null) "Brow/$cleanSub" else "Brow"
            ).apply { mkdirs() }
            val file = File(dir, fileName)
            try {
                FileOutputStream(file).use { out -> writer(out) }
                return file.absolutePath to Uri.fromFile(file).toString()
            } catch (e: Exception) {
                file.delete()
                throw e
            }
        }
    }

    private fun upsertTask(task: DownloadTask) {
        _downloads.update { list ->
            // Remove existing entry with same ID OR any previous FAILED/CORRUPTED/STOPPED entry for the same URL
            val cleaned = list.filterNot {
                it.id == task.id || (
                    it.url == task.url && (
                        it.status == DownloadStatus.FAILED ||
                            it.status == DownloadStatus.CORRUPTED ||
                            it.status == DownloadStatus.STOPPED
                        )
                    )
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
                    if (updated.status != it.status) {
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
                .take(200)
                .forEach { task ->
                    arr.put(
                        org.json.JSONObject().apply {
                            put("id", task.id)
                            put("title", task.title)
                            put("url", task.url)
                            put("kind", task.kind.name)
                            put("status", task.status.name)
                            put("progress", task.progress.toDouble())
                            put("statusText", task.statusText)
                            put("savedLocation", task.savedLocation ?: "")
                            put("savedUri", task.savedUri ?: "")
                            put("thumbnailUrl", task.thumbnailUrl ?: "")
                            put("qualityLabel", task.qualityLabel ?: "")
                            put("playlistName", task.playlistName ?: "")
                            put("durationMs", task.durationMs)
                            put("fileSizeBytes", task.fileSizeBytes)
                            put("videoWidth", task.videoWidth)
                            put("videoHeight", task.videoHeight)
                            put("contentFingerprint", task.contentFingerprint ?: "")
                            if (task.hasAudio != null) put("hasAudio", task.hasAudio)
                            put("pageUrl", task.pageUrl ?: "")
                            put("errorReason", task.errorReason ?: "")
                            put("userCancelled", task.userCancelled)
                            put("variantUrl", task.variantUrl ?: "")
                            put("muteInExport", task.muteInExport)
                            put("trimStartMs", task.trimStartMs)
                            put("trimEndMs", task.trimEndMs)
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
            val interruptedTasks = mutableListOf<DownloadTask>()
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
                val rawStatus = try {
                    DownloadStatus.valueOf(obj.optString("status", "COMPLETED"))
                } catch (_: Exception) {
                    DownloadStatus.COMPLETED
                }
                val wasActive = rawStatus == DownloadStatus.QUEUED ||
                    rawStatus == DownloadStatus.DOWNLOADING ||
                    rawStatus == DownloadStatus.MUXING
                val status = if (wasActive) DownloadStatus.STOPPED else rawStatus
                val progress = if (status == DownloadStatus.COMPLETED) {
                    1f
                } else {
                    obj.optDouble("progress", 0.0).toFloat().coerceIn(0f, 1f)
                }
                val errorReason = if (wasActive) {
                    "Download stopped when Brow was closed"
                } else {
                    obj.optString("errorReason", "").ifBlank { null }
                }
                val statusText = if (wasActive) {
                    val pct = (progress * 100).toInt()
                    if (pct > 0) "Stopped at $pct% · Tap to redownload" else "Stopped before finishing"
                } else {
                    obj.optString("statusText", if (status == DownloadStatus.COMPLETED) "Saved" else "Failed")
                }
                val plName = obj.optString("playlistName", "").ifBlank { null }
                if (plName != null) createPlaylist(plName)
                val task = DownloadTask(
                    id = id,
                    title = title,
                    url = url,
                    kind = kind,
                    progress = progress,
                    statusText = statusText,
                    status = status,
                    savedLocation = obj.optString("savedLocation", "").ifBlank { null },
                    savedUri = obj.optString("savedUri", "").ifBlank { null },
                    thumbnailUrl = obj.optString("thumbnailUrl", "").ifBlank { null },
                    qualityLabel = obj.optString("qualityLabel", "").ifBlank { null },
                    playlistName = plName,
                    durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
                    fileSizeBytes = obj.optLong("fileSizeBytes", 0L).coerceAtLeast(0L),
                    videoWidth = obj.optInt("videoWidth", 0).coerceAtLeast(0),
                    videoHeight = obj.optInt("videoHeight", 0).coerceAtLeast(0),
                    contentFingerprint = obj.optString("contentFingerprint", "").ifBlank { null },
                    hasAudio = when {
                        obj.has("hasAudio") && !obj.isNull("hasAudio") -> obj.optBoolean("hasAudio")
                        else -> null
                    },
                    pageUrl = obj.optString("pageUrl", "").ifBlank { null },
                    errorReason = errorReason,
                    userCancelled = if (wasActive) false else obj.optBoolean("userCancelled", false),
                    variantUrl = obj.optString("variantUrl", "").ifBlank { null },
                    muteInExport = obj.optBoolean("muteInExport", false),
                    trimStartMs = obj.optLong("trimStartMs", 0L).coerceAtLeast(0L),
                    trimEndMs = obj.optLong("trimEndMs", 0L).coerceAtLeast(0L)
                )
                restored.add(task)
                if (wasActive) {
                    interruptedTasks.add(task)
                }
            }
            if (restored.isNotEmpty()) {
                _downloads.value = restored
                if (interruptedTasks.isNotEmpty()) {
                    persistDownloadsHistory()
                    val msg = if (interruptedTasks.size == 1) {
                        "\"${interruptedTasks.first().title}\" stopped before finishing."
                    } else {
                        "${interruptedTasks.size} downloads stopped before finishing."
                    }
                    _pendingDownloadIssue.value = DownloadIssueEvent(
                        tasks = interruptedTasks,
                        kind = DownloadIssueKind.STOPPED,
                        message = msg
                    )
                }
                // Backfill duration, size, dimensions, audio flag & content fingerprint for older completed downloads
                val needProbe = restored.filter {
                    it.status == DownloadStatus.COMPLETED &&
                        !it.savedUri.isNullOrBlank() &&
                        (it.durationMs <= 0L || it.fileSizeBytes <= 0L || it.videoWidth <= 0 || it.contentFingerprint.isNullOrBlank() || it.hasAudio == null)
                }
                if (needProbe.isNotEmpty()) {
                    scope.launch {
                        var updatedAny = false
                        needProbe.forEach { t ->
                            val probed = probeSavedUriMeta(t.savedUri!!)
                            if (probed.durationMs > 0L || probed.fileSizeBytes > 0L || probed.width > 0 || probed.fingerprint != null || probed.hasAudio != null) {
                                _downloads.update { list ->
                                    list.map { cur ->
                                        if (cur.id == t.id) {
                                            cur.copy(
                                                durationMs = if (cur.durationMs > 0L) cur.durationMs else probed.durationMs,
                                                fileSizeBytes = if (cur.fileSizeBytes > 0L) cur.fileSizeBytes else probed.fileSizeBytes,
                                                videoWidth = if (cur.videoWidth > 0) cur.videoWidth else probed.width,
                                                videoHeight = if (cur.videoHeight > 0) cur.videoHeight else probed.height,
                                                qualityLabel = cur.qualityLabel ?: probed.qualityLabel,
                                                contentFingerprint = cur.contentFingerprint ?: probed.fingerprint,
                                                hasAudio = cur.hasAudio ?: probed.hasAudio
                                            )
                                        } else cur
                                    }
                                }
                                updatedAny = true
                            }
                        }
                        if (updatedAny) persistDownloadsHistory()
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun probeSavedUriMeta(uriStr: String): VideoProbeMeta {
        val (sizeBytes, fp) = computeUriFingerprint(uriStr)
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, Uri.parse(uriStr))
            val hasAudioTrack = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
                ?.equals("yes", ignoreCase = true) ?: false
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val width = if (rot == 90 || rot == 270) rawH else rawW
            val height = if (rot == 90 || rot == 270) rawW else rawH
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val shortSide = if (width > 0 && height > 0) minOf(width, height) else height
            val q = if (shortSide > 0) formatHeightAsQuality(shortSide) else null
            VideoProbeMeta(
                qualityLabel = q,
                durationMs = dur,
                width = width.coerceAtLeast(0),
                height = height.coerceAtLeast(0),
                fileSizeBytes = sizeBytes,
                fingerprint = fp,
                hasAudio = hasAudioTrack
            )
        } catch (_: Exception) {
            VideoProbeMeta(fileSizeBytes = sizeBytes, fingerprint = fp)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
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

    // ── Video & Playlist Archive (lightweight metadata + local thumbnail snapshot) ──

    fun archiveVideo(task: DownloadTask, deleteOriginalFile: Boolean) {
        scope.launch {
            val entry = buildArchivedVideoEntry(task)
            _archivedVideos.update { current -> listOf(entry) + current }
            saveArchiveState()
            if (deleteOriginalFile) {
                deleteSavedMediaFile(task.savedUri)
                removeTask(task.id)
            }
        }
    }

    fun archivePlaylist(playlistName: String, deleteOriginalFiles: Boolean) {
        val cleanName = playlistName.trim()
        if (cleanName.isBlank()) return
        scope.launch {
            val tasksInPlaylist = _downloads.value.filter { it.playlistName == cleanName }
            val archivedItems = tasksInPlaylist.map { buildArchivedVideoEntry(it) }
            val plEntry = com.brow.browser.data.ArchivedPlaylistEntry(
                id = UUID.randomUUID().toString(),
                playlistName = cleanName,
                archivedAt = System.currentTimeMillis(),
                videos = archivedItems
            )
            _archivedPlaylists.update { current -> listOf(plEntry) + current }
            saveArchiveState()
            if (deleteOriginalFiles) {
                tasksInPlaylist.forEach { t ->
                    deleteSavedMediaFile(t.savedUri)
                    removeTask(t.id)
                }
                deletePlaylist(cleanName)
            }
        }
    }

    fun deleteArchivedVideo(entryId: String) {
        val removed = _archivedVideos.value.firstOrNull { it.id == entryId }
        _archivedVideos.update { it.filterNot { e -> e.id == entryId } }
        removed?.thumbnailPath?.let { path ->
            try { File(path).delete() } catch (_: Exception) {}
        }
        saveArchiveState()
    }

    fun deleteArchivedPlaylist(entryId: String) {
        val removed = _archivedPlaylists.value.firstOrNull { it.id == entryId }
        _archivedPlaylists.update { it.filterNot { e -> e.id == entryId } }
        removed?.videos?.forEach { v ->
            v.thumbnailPath?.let { path ->
                try { File(path).delete() } catch (_: Exception) {}
            }
        }
        saveArchiveState()
    }

    fun clearArchive() {
        _archivedVideos.value = emptyList()
        _archivedPlaylists.value = emptyList()
        saveArchiveState()
        scope.launch {
            try {
                File(context.filesDir, "archive_thumbs").deleteRecursively()
            } catch (_: Exception) {}
        }
    }

    private fun buildArchivedVideoEntry(task: DownloadTask): com.brow.browser.data.ArchivedVideoEntry {
        val entryId = UUID.randomUUID().toString()
        val thumbPath = captureAndSaveArchiveThumbnail(entryId, task.savedUri, task.thumbnailUrl)
        val resolvedPage = task.pageUrl?.takeIf { it.isNotBlank() }
            ?: task.sourceMedia?.pageUrl?.takeIf { it.isNotBlank() }
            ?: task.url
        return com.brow.browser.data.ArchivedVideoEntry(
            id = entryId,
            title = task.title,
            videoUrl = task.url,
            pageUrl = resolvedPage,
            thumbnailPath = thumbPath,
            thumbnailUrl = task.thumbnailUrl,
            qualityLabel = task.qualityLabel,
            durationMs = task.durationMs,
            playlistName = task.playlistName,
            archivedAt = System.currentTimeMillis()
        )
    }

    private fun captureAndSaveArchiveThumbnail(
        entryId: String,
        savedUri: String?,
        remoteThumbUrl: String?
    ): String? {
        val dir = File(context.filesDir, "archive_thumbs").apply { mkdirs() }
        val outFile = File(dir, "$entryId.jpg")
        // 1. Try local video frame first
        if (!savedUri.isNullOrBlank()) {
            val bmp = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver.loadThumbnail(Uri.parse(savedUri), android.util.Size(320, 180), null)
                } else {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, Uri.parse(savedUri))
                        retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    } finally {
                        try { retriever.release() } catch (_: Exception) {}
                    }
                }
            } catch (_: Exception) {
                null
            }
            if (bmp != null) {
                return try {
                    FileOutputStream(outFile).use { fos ->
                        bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, fos)
                    }
                    bmp.recycle()
                    outFile.absolutePath
                } catch (_: Exception) {
                    null
                }
            }
        }
        // 2. Fallback: download remote thumbnail URL if available
        if (!remoteThumbUrl.isNullOrBlank() && remoteThumbUrl.startsWith("http")) {
            try {
                val req = Request.Builder().url(remoteThumbUrl).build()
                http.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val bytes = resp.body?.bytes()
                        if (bytes != null && bytes.isNotEmpty() && bytes.size < 2 * 1024 * 1024) {
                            outFile.writeBytes(bytes)
                            return outFile.absolutePath
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun deleteSavedMediaFile(savedUri: String?) {
        if (savedUri.isNullOrBlank()) return
        try {
            val uri = Uri.parse(savedUri)
            if (uri.scheme == "content") {
                context.contentResolver.delete(uri, null, null)
            } else if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                File(uri.path!!).delete()
            }
        } catch (_: Exception) {
        }
    }

    private fun loadArchiveState() {
        try {
            val raw = prefs.getString("brow_media_archive_v1", null) ?: return
            val root = org.json.JSONObject(raw)
            val vidsArr = root.optJSONArray("videos") ?: org.json.JSONArray()
            val vids = buildList {
                for (i in 0 until vidsArr.length()) {
                    val o = vidsArr.optJSONObject(i) ?: continue
                    add(parseArchivedVideoJson(o))
                }
            }
            val plsArr = root.optJSONArray("playlists") ?: org.json.JSONArray()
            val pls = buildList {
                for (i in 0 until plsArr.length()) {
                    val o = plsArr.optJSONObject(i) ?: continue
                    val itemsArr = o.optJSONArray("videos") ?: org.json.JSONArray()
                    val items = buildList {
                        for (j in 0 until itemsArr.length()) {
                            val vo = itemsArr.optJSONObject(j) ?: continue
                            add(parseArchivedVideoJson(vo))
                        }
                    }
                    add(
                        com.brow.browser.data.ArchivedPlaylistEntry(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            playlistName = o.optString("playlistName", "Playlist"),
                            archivedAt = o.optLong("archivedAt", 0L),
                            videos = items
                        )
                    )
                }
            }
            _archivedVideos.value = vids
            _archivedPlaylists.value = pls
        } catch (_: Exception) {
        }
    }

    private fun saveArchiveState() {
        try {
            val root = org.json.JSONObject()
            val vidsArr = org.json.JSONArray()
            _archivedVideos.value.forEach { vidsArr.put(toArchivedVideoJson(it)) }
            root.put("videos", vidsArr)

            val plsArr = org.json.JSONArray()
            _archivedPlaylists.value.forEach { pl ->
                val po = org.json.JSONObject()
                po.put("id", pl.id)
                po.put("playlistName", pl.playlistName)
                po.put("archivedAt", pl.archivedAt)
                val itemsArr = org.json.JSONArray()
                pl.videos.forEach { itemsArr.put(toArchivedVideoJson(it)) }
                po.put("videos", itemsArr)
                plsArr.put(po)
            }
            root.put("playlists", plsArr)
            prefs.edit().putString("brow_media_archive_v1", root.toString()).apply()
        } catch (_: Exception) {
        }
    }

    private fun toArchivedVideoJson(v: com.brow.browser.data.ArchivedVideoEntry): org.json.JSONObject {
        return org.json.JSONObject().apply {
            put("id", v.id)
            put("title", v.title)
            put("videoUrl", v.videoUrl)
            put("pageUrl", v.pageUrl)
            put("thumbnailPath", v.thumbnailPath ?: "")
            put("thumbnailUrl", v.thumbnailUrl ?: "")
            put("qualityLabel", v.qualityLabel ?: "")
            put("durationMs", v.durationMs)
            put("playlistName", v.playlistName ?: "")
            put("archivedAt", v.archivedAt)
        }
    }

    private fun parseArchivedVideoJson(o: org.json.JSONObject): com.brow.browser.data.ArchivedVideoEntry {
        return com.brow.browser.data.ArchivedVideoEntry(
            id = o.optString("id", UUID.randomUUID().toString()),
            title = o.optString("title", "Video"),
            videoUrl = o.optString("videoUrl", ""),
            pageUrl = o.optString("pageUrl", ""),
            thumbnailPath = o.optString("thumbnailPath", "").ifBlank { null },
            thumbnailUrl = o.optString("thumbnailUrl", "").ifBlank { null },
            qualityLabel = o.optString("qualityLabel", "").ifBlank { null },
            durationMs = o.optLong("durationMs", 0L),
            playlistName = o.optString("playlistName", "").ifBlank { null },
            archivedAt = o.optLong("archivedAt", 0L)
        )
    }

    // ── Local Wi-Fi Sync Export & Merge (playlists, video metadata, archive, thumbnails) ──

    fun exportSyncMediaJson(): org.json.JSONObject {
        val obj = org.json.JSONObject()

        val plArr = org.json.JSONArray()
        _playlists.value.forEach { plArr.put(it) }
        obj.put("playlists", plArr)

        val dlArr = org.json.JSONArray()
        _downloads.value
            .filter { it.status == DownloadStatus.COMPLETED }
            .take(400)
            .forEach { t ->
                dlArr.put(
                    org.json.JSONObject().apply {
                        put("id", t.id)
                        put("title", t.title)
                        put("url", t.url)
                        put("kind", t.kind.name)
                        put("pageUrl", t.pageUrl ?: t.sourceMedia?.pageUrl ?: "")
                        put("playlistName", t.playlistName ?: "")
                        put("qualityLabel", t.qualityLabel ?: "")
                        put("thumbnailUrl", t.thumbnailUrl ?: "")
                        put("durationMs", t.durationMs)
                        put("fileSizeBytes", t.fileSizeBytes)
                        put("videoWidth", t.videoWidth)
                        put("videoHeight", t.videoHeight)
                        put("contentFingerprint", t.contentFingerprint ?: "")
                        put("muteInExport", t.muteInExport)
                        put("trimStartMs", t.trimStartMs)
                        put("trimEndMs", t.trimEndMs)
                    }
                )
            }
        obj.put("downloads", dlArr)

        val thumbsObj = org.json.JSONObject()
        var thumbsAdded = 0
        fun packThumb(id: String, path: String?) {
            if (thumbsAdded >= 120 || path.isNullOrBlank()) return
            try {
                val f = File(path)
                if (f.exists() && f.length() in 1..90_000) {
                    val b64 = android.util.Base64.encodeToString(f.readBytes(), android.util.Base64.NO_WRAP)
                    thumbsObj.put(id, b64)
                    thumbsAdded++
                }
            } catch (_: Exception) {
            }
        }

        val archVidsArr = org.json.JSONArray()
        _archivedVideos.value.forEach { v ->
            archVidsArr.put(toArchivedVideoJson(v))
            packThumb(v.id, v.thumbnailPath)
        }
        obj.put("archivedVideos", archVidsArr)

        val archPlsArr = org.json.JSONArray()
        _archivedPlaylists.value.forEach { pl ->
            val po = org.json.JSONObject().apply {
                put("id", pl.id)
                put("playlistName", pl.playlistName)
                put("archivedAt", pl.archivedAt)
                val items = org.json.JSONArray()
                pl.videos.forEach { v ->
                    items.put(toArchivedVideoJson(v))
                    packThumb(v.id, v.thumbnailPath)
                }
                put("videos", items)
            }
            archPlsArr.put(po)
        }
        obj.put("archivedPlaylists", archPlsArr)
        obj.put("thumbnails", thumbsObj)
        return obj
    }

    fun mergeSyncMediaJson(mediaJson: org.json.JSONObject, peerDeviceName: String): Triple<Int, Int, Int> {
        var addedPlaylists = 0
        var addedVideos = 0
        var addedArchive = 0

        // 1. Merge playlists
        val plArr = mediaJson.optJSONArray("playlists")
        if (plArr != null) {
            val existingLower = _playlists.value.map { it.lowercase() }.toMutableSet()
            for (i in 0 until plArr.length()) {
                val name = plArr.optString(i, "").trim()
                if (name.isNotBlank() && existingLower.add(name.lowercase())) {
                    createPlaylist(name)
                    addedPlaylists++
                }
            }
        }

        // 2. Unpack any synced archive thumbnails to local archive_thumbs dir
        val thumbsDir = File(context.filesDir, "archive_thumbs").apply { mkdirs() }
        val thumbsObj = mediaJson.optJSONObject("thumbnails")
        val savedThumbPathById = mutableMapOf<String, String>()
        if (thumbsObj != null) {
            val keys = thumbsObj.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val safeId = id.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val outFile = File(thumbsDir, "$safeId.jpg")
                if (!outFile.exists()) {
                    try {
                        val b64 = thumbsObj.optString(id, "")
                        if (b64.isNotBlank()) {
                            val bytes = android.util.Base64.decode(b64, android.util.Base64.NO_WRAP)
                            if (bytes.isNotEmpty() && bytes.size <= 120_000) {
                                outFile.writeBytes(bytes)
                            }
                        }
                    } catch (_: Exception) {
                    }
                }
                if (outFile.exists()) {
                    savedThumbPathById[id] = outFile.absolutePath
                }
            }
        }

        // 3. Merge downloaded video metadata (links, titles, playlist membership)
        val dlArr = mediaJson.optJSONArray("downloads")
        if (dlArr != null) {
            val current = _downloads.value
            val existingKeys = current.map { "${it.url}|${it.title}|${it.playlistName ?: ""}" }.toMutableSet()
            val toAdd = mutableListOf<DownloadTask>()
            for (i in 0 until dlArr.length()) {
                val o = dlArr.optJSONObject(i) ?: continue
                val title = o.optString("title", "Video")
                val url = o.optString("url", "")
                val plName = o.optString("playlistName", "").ifBlank { null }
                if (url.isBlank()) continue
                val key = "$url|$title|${plName ?: ""}"
                if (!existingKeys.add(key)) continue
                val kind = try {
                    MediaKind.valueOf(o.optString("kind", MediaKind.VIDEO.name))
                } catch (_: Exception) {
                    MediaKind.VIDEO
                }
                toAdd.add(
                    DownloadTask(
                        id = UUID.randomUUID().toString(),
                        title = title,
                        url = url,
                        kind = kind,
                        progress = 1f,
                        status = DownloadStatus.COMPLETED,
                        statusText = "Synced from $peerDeviceName (metadata)",
                        savedLocation = "Synced from $peerDeviceName",
                        savedUri = null,
                        thumbnailUrl = o.optString("thumbnailUrl", "").ifBlank { null },
                        qualityLabel = o.optString("qualityLabel", "").ifBlank { null },
                        playlistName = plName,
                        durationMs = o.optLong("durationMs", 0L),
                        fileSizeBytes = o.optLong("fileSizeBytes", 0L),
                        videoWidth = o.optInt("videoWidth", 0),
                        videoHeight = o.optInt("videoHeight", 0),
                        contentFingerprint = o.optString("contentFingerprint", "").ifBlank { null },
                        pageUrl = o.optString("pageUrl", "").ifBlank { null },
                        muteInExport = o.optBoolean("muteInExport", false),
                        trimStartMs = o.optLong("trimStartMs", 0L).coerceAtLeast(0L),
                        trimEndMs = o.optLong("trimEndMs", 0L).coerceAtLeast(0L)
                    )
                )
                addedVideos++
            }
            if (toAdd.isNotEmpty()) {
                _downloads.update { it + toAdd }
                persistDownloadsHistory()
            }
        }

        // 4. Merge archived videos
        val archVidsArr = mediaJson.optJSONArray("archivedVideos")
        if (archVidsArr != null) {
            val cur = _archivedVideos.value
            val existingIds = cur.map { it.id }.toMutableSet()
            val existingSig = cur.map { "${it.title}|${it.pageUrl}" }.toMutableSet()
            val newEntries = mutableListOf<com.brow.browser.data.ArchivedVideoEntry>()
            for (i in 0 until archVidsArr.length()) {
                val o = archVidsArr.optJSONObject(i) ?: continue
                val parsed = parseArchivedVideoJson(o)
                val sig = "${parsed.title}|${parsed.pageUrl}"
                if (parsed.id in existingIds || sig in existingSig) continue
                existingIds.add(parsed.id)
                existingSig.add(sig)
                val localThumb = savedThumbPathById[parsed.id]
                    ?: parsed.thumbnailPath?.takeIf { File(it).exists() }
                newEntries.add(parsed.copy(thumbnailPath = localThumb))
                addedArchive++
            }
            if (newEntries.isNotEmpty()) {
                _archivedVideos.update { newEntries + it }
            }
        }

        // 5. Merge archived playlists
        val archPlsArr = mediaJson.optJSONArray("archivedPlaylists")
        if (archPlsArr != null) {
            val cur = _archivedPlaylists.value
            val existingIds = cur.map { it.id }.toMutableSet()
            val newPls = mutableListOf<com.brow.browser.data.ArchivedPlaylistEntry>()
            for (i in 0 until archPlsArr.length()) {
                val o = archPlsArr.optJSONObject(i) ?: continue
                val id = o.optString("id", UUID.randomUUID().toString())
                if (id in existingIds) continue
                existingIds.add(id)
                val itemsArr = o.optJSONArray("videos") ?: org.json.JSONArray()
                val items = buildList {
                    for (j in 0 until itemsArr.length()) {
                        val vo = itemsArr.optJSONObject(j) ?: continue
                        val parsed = parseArchivedVideoJson(vo)
                        val localThumb = savedThumbPathById[parsed.id]
                            ?: parsed.thumbnailPath?.takeIf { File(it).exists() }
                        add(parsed.copy(thumbnailPath = localThumb))
                    }
                }
                newPls.add(
                    com.brow.browser.data.ArchivedPlaylistEntry(
                        id = id,
                        playlistName = o.optString("playlistName", "Playlist"),
                        archivedAt = o.optLong("archivedAt", 0L),
                        videos = items
                    )
                )
                addedArchive++
            }
            if (newPls.isNotEmpty()) {
                _archivedPlaylists.update { newPls + it }
            }
        }

        if (addedArchive > 0) {
            saveArchiveState()
        }

        return Triple(addedPlaylists, addedVideos, addedArchive)
    }
}

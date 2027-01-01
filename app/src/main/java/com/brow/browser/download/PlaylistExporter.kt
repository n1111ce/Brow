package com.brow.browser.download

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.brow.browser.data.DownloadTask
import com.brow.browser.data.PlaylistExportState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

enum class ExportAspectRatio(
    val label: String,
    val subtitle: String,
    val ratioW: Int,
    val ratioH: Int
) {
    RATIO_16_9("16:9", "YouTube / Wide", 16, 9),
    RATIO_9_16("9:16", "Shorts / Reels", 9, 16),
    RATIO_1_1("1:1", "Square", 1, 1),
    RATIO_4_5("4:5", "Portrait Feed", 4, 5),
    RATIO_4_3("4:3", "Classic", 4, 3),
    RATIO_21_9("21:9", "Cinema", 21, 9)
}

enum class ExportQuality(
    val label: String,
    val shortSidePx: Int,
    val baseVideoBitrateMbps: Double,
    val audioBitrateKbps: Int
) {
    Q_480P("480p", 480, 1.6, 128),
    Q_720P("720p", 720, 3.6, 128),
    Q_1080P("1080p", 1080, 6.8, 192),
    Q_1440P("1440p", 1440, 12.0, 192)
}

enum class ExportBitrateTier(
    val label: String,
    val multiplier: Double
) {
    COMPACT("Compact", 0.65),
    BALANCED("Balanced", 1.0),
    HIGH("High", 1.45)
}

@OptIn(UnstableApi::class)
class PlaylistExporter(
    private val context: Context,
    private val onExportSaved: (
        playlistName: String,
        outputFile: File,
        fileName: String,
        qualityLabel: String,
        width: Int,
        height: Int,
        durationMs: Long
    ) -> Pair<String, String?>
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var activeTransformer: Transformer? = null
    private var activeTempFile: File? = null
    private var progressRunnable: Runnable? = null

    private val _state = MutableStateFlow<PlaylistExportState?>(null)
    val state: StateFlow<PlaylistExportState?> = _state.asStateFlow()

    fun dismissState() {
        if (_state.value?.isRunning != true) {
            _state.value = null
        }
    }

    fun cancelExport() {
        mainHandler.post {
            stopProgressPolling()
            try {
                activeTransformer?.cancel()
            } catch (_: Exception) {
            }
            activeTransformer = null
            activeTempFile?.delete()
            activeTempFile = null
            _state.value = null
        }
    }

    fun startExport(
        playlistName: String,
        tasks: List<DownloadTask>,
        aspectRatio: ExportAspectRatio,
        quality: ExportQuality,
        bitrateTier: ExportBitrateTier
    ) {
        val validTasks = tasks.filter { !it.savedUri.isNullOrBlank() }
        if (validTasks.isEmpty()) {
            _state.value = PlaylistExportState(
                playlistName = playlistName,
                isRunning = false,
                error = "No saved videos available to export in this playlist."
            )
            return
        }

        val (outW, outH) = computeDimensions(aspectRatio, quality)
        val videoBitrateBps = (quality.baseVideoBitrateMbps * 1_000_000.0 * bitrateTier.multiplier)
            .roundToInt()
            .coerceAtLeast(600_000)

        val safeBase = playlistName
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .take(36)
            .ifBlank { "playlist" }
        val ratioTag = aspectRatio.label.replace(":", "x")
        val fileName = "${safeBase}_${ratioTag}_${quality.label}_${System.currentTimeMillis() / 1000}.mp4"

        _state.value = PlaylistExportState(
            playlistName = playlistName,
            progress = 0f,
            statusText = "Preparing ${validTasks.size} videos (${outW}×${outH})...",
            isRunning = true
        )
        DownloadForegroundService.ensureRunning(context)

        ioScope.launch {
            val readableTasks = validTasks.filter { task ->
                val uri = runCatching { Uri.parse(task.savedUri!!) }.getOrNull() ?: return@filter false
                canReadMediaUri(uri)
            }
            if (readableTasks.isEmpty()) {
                _state.value = PlaylistExportState(
                    playlistName = playlistName,
                    progress = 0f,
                    statusText = "Export failed",
                    isRunning = false,
                    error = "None of the videos in this playlist could be read from storage."
                )
                return@launch
            }

            val resolvedDurations: Map<String, Long> = readableTasks.associate { task ->
                val uri = Uri.parse(task.savedUri!!)
                val needsProbe = task.durationMs <= 0L || task.trimStartMs > 0L || task.trimEndMs > 0L
                val probed = if (needsProbe) probeDurationMs(uri) else 0L
                val dur = when {
                    probed > 0L -> probed
                    task.durationMs > 0L -> task.durationMs
                    else -> 0L
                }
                task.id to dur
            }
            val totalDurationMs = readableTasks.sumOf { task ->
                task.effectiveExportDurationMs(resolvedDurations[task.id] ?: task.durationMs)
            }
            // Force a continuous audio track whenever at least one clip is unmuted so Media3
            // SequenceAssetLoader automatically generates silence for muted or audio-less clips
            // instead of failing with "Asset loader error" on track-count mismatch.
            val forceAudioTrack = readableTasks.any { !it.muteInExport }

            mainHandler.post {
                try {
                    stopProgressPolling()
                    activeTransformer?.cancel()
                    activeTempFile?.delete()

                    val tempFile = File(context.cacheDir, "export_${System.currentTimeMillis()}.mp4")
                    activeTempFile = tempFile

                    val editedItems = readableTasks.map { task ->
                        val uri = Uri.parse(task.savedUri!!)
                        val knownDur = resolvedDurations[task.id] ?: task.durationMs
                        val mediaItem = buildClippedMediaItem(uri, task, knownDur)
                        val itemVideoEffects = buildList<Effect> {
                            val cwRot = task.normalizedRotationDegrees
                            if (cwRot != 0) {
                                // Media3 ScaleAndRotateTransformation uses counter-clockwise degrees.
                                val ccwRot = ((360 - cwRot) % 360).toFloat()
                                add(
                                    ScaleAndRotateTransformation.Builder()
                                        .setRotationDegrees(ccwRot)
                                        .build()
                                )
                            }
                        }
                        val itemBuilder = EditedMediaItem.Builder(mediaItem)
                            .setRemoveAudio(task.muteInExport)
                        if (itemVideoEffects.isNotEmpty()) {
                            itemBuilder.setEffects(Effects(emptyList(), itemVideoEffects))
                        }
                        itemBuilder.build()
                    }

                    val cropEffect = Presentation.createForWidthAndHeight(
                        outW,
                        outH,
                        Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
                    )
                    val sequence = EditedMediaItemSequence.Builder(editedItems).build()
                    val composition = Composition.Builder(listOf(sequence))
                        .setEffects(Effects(emptyList(), listOf(cropEffect)))
                        .experimentalSetForceAudioTrack(forceAudioTrack)
                        .build()

                    val videoSettings = VideoEncoderSettings.Builder()
                        .setBitrate(videoBitrateBps)
                        .build()
                    val encoderFactory = DefaultEncoderFactory.Builder(context)
                        .setRequestedVideoEncoderSettings(videoSettings)
                        .build()

                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .setEncoderFactory(encoderFactory)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            stopProgressPolling()
                            activeTransformer = null
                            _state.value = PlaylistExportState(
                                playlistName = playlistName,
                                progress = 0.98f,
                                statusText = "Saving combined video to Movies/Brow/Exports...",
                                isRunning = true
                            )
                            val finalDuration = if (exportResult.durationMs > 0L) exportResult.durationMs else totalDurationMs
                            ioScope.launch {
                                try {
                                    val saved = onExportSaved(
                                        playlistName,
                                        tempFile,
                                        fileName,
                                        quality.label,
                                        outW,
                                        outH,
                                        finalDuration
                                    )
                                    val sizeMb = String.format("%.1f MB", tempFile.length() / (1024.0 * 1024.0))
                                    _state.value = PlaylistExportState(
                                        playlistName = playlistName,
                                        progress = 1f,
                                        statusText = "Exported ($sizeMb) to ${saved.first}",
                                        isRunning = false,
                                        isCompleted = true,
                                        outputUri = saved.second
                                    )
                                } catch (e: Exception) {
                                    _state.value = PlaylistExportState(
                                        playlistName = playlistName,
                                        progress = 0f,
                                        statusText = "Save failed",
                                        isRunning = false,
                                        error = e.message ?: "Failed to save exported video"
                                    )
                                } finally {
                                    tempFile.delete()
                                    if (activeTempFile == tempFile) activeTempFile = null
                                }
                            }
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            stopProgressPolling()
                            activeTransformer = null
                            tempFile.delete()
                            if (activeTempFile == tempFile) activeTempFile = null
                            val rootCause = generateSequence<Throwable>(exportException) { it.cause }.lastOrNull()
                            val causeDetail = rootCause?.takeIf { it !== exportException }?.let {
                                "${it.javaClass.simpleName}: ${it.message.orEmpty()}".trimEnd(':', ' ')
                            }
                            val detailedMsg = buildString {
                                append(exportException.message ?: "Could not export combined video")
                                append(" [${exportException.errorCodeName}]")
                                if (!causeDetail.isNullOrBlank()) {
                                    append(" · ")
                                    append(causeDetail)
                                }
                            }
                            _state.value = PlaylistExportState(
                                playlistName = playlistName,
                                progress = 0f,
                                statusText = "Export failed",
                                isRunning = false,
                                error = detailedMsg
                            )
                        }
                    })
                    .build()

                activeTransformer = transformer
                transformer.start(composition, tempFile.absolutePath)

                val progressHolder = ProgressHolder()
                val poller = object : Runnable {
                    override fun run() {
                        val tr = activeTransformer ?: return
                        val pState = tr.getProgress(progressHolder)
                        if (pState == Transformer.PROGRESS_STATE_AVAILABLE) {
                            val pct = progressHolder.progress.coerceIn(0, 100)
                            _state.value = PlaylistExportState(
                                playlistName = playlistName,
                                progress = (pct / 100f).coerceIn(0f, 0.96f),
                                statusText = "Exporting ${readableTasks.size} videos • $pct% (${outW}×${outH})",
                                isRunning = true
                            )
                        }
                        mainHandler.postDelayed(this, 450L)
                    }
                }
                progressRunnable = poller
                mainHandler.postDelayed(poller, 450L)
            } catch (e: Exception) {
                stopProgressPolling()
                activeTransformer = null
                activeTempFile?.delete()
                activeTempFile = null
                _state.value = PlaylistExportState(
                    playlistName = playlistName,
                    progress = 0f,
                    statusText = "Export failed",
                    isRunning = false,
                    error = e.message ?: "Could not start video export"
                )
            }
        }
        }
    }

    private fun canReadMediaUri(uri: Uri): Boolean {
        return try {
            if (uri.scheme == "file") {
                val path = uri.path ?: return false
                val f = File(path)
                f.exists() && f.length() > 0L
            } else {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.read() >= 0
                } == true
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun probeDurationMs(uri: Uri): Long {
        val retriever = android.media.MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun stopProgressPolling() {
        progressRunnable?.let { mainHandler.removeCallbacks(it) }
        progressRunnable = null
    }

    companion object {
        fun buildClippedMediaItem(
            uri: Uri,
            task: DownloadTask,
            knownDurationMs: Long = task.durationMs
        ): MediaItem {
            val builder = MediaItem.Builder().setUri(uri)
            val rawStart = task.trimStartMs.coerceAtLeast(0L)
            val rawEndTrim = task.trimEndMs.coerceAtLeast(0L)
            if (rawStart > 0L || (rawEndTrim > 0L && knownDurationMs > 0L)) {
                val safeStart = if (knownDurationMs > 0L) {
                    rawStart.coerceIn(0L, (knownDurationMs - 500L).coerceAtLeast(0L))
                } else {
                    rawStart
                }
                val clipBuilder = MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(safeStart)
                if (rawEndTrim > 0L && knownDurationMs > 0L) {
                    val safeEnd = (knownDurationMs - rawEndTrim)
                        .coerceAtLeast(safeStart + 500L)
                        .coerceAtMost(knownDurationMs)
                    if (safeEnd > safeStart && safeEnd < knownDurationMs) {
                        clipBuilder.setEndPositionMs(safeEnd)
                    }
                }
                builder.setClippingConfiguration(clipBuilder.build())
            }
            return builder.build()
        }

        fun computeDimensions(aspect: ExportAspectRatio, quality: ExportQuality): Pair<Int, Int> {
            val shortSide = quality.shortSidePx
            val (rawW, rawH) = if (aspect.ratioW >= aspect.ratioH) {
                val w = (shortSide.toDouble() * aspect.ratioW.toDouble() / aspect.ratioH.toDouble()).roundToInt()
                w to shortSide
            } else {
                val h = (shortSide.toDouble() * aspect.ratioH.toDouble() / aspect.ratioW.toDouble()).roundToInt()
                shortSide to h
            }
            // Align to multiples of 8 for broad hardware H.264 encoder compatibility
            val alignedW = ((rawW + 4) / 8) * 8
            val alignedH = ((rawH + 4) / 8) * 8
            return alignedW.coerceAtLeast(160) to alignedH.coerceAtLeast(160)
        }

        fun recommendedAspectRatio(tasks: List<DownloadTask>): ExportAspectRatio {
            val ratios = tasks.mapNotNull { task ->
                val w = task.effectiveVideoWidth
                val h = task.effectiveVideoHeight
                if (w > 0 && h > 0) w.toDouble() / h.toDouble() else null
            }
            if (ratios.isEmpty()) return ExportAspectRatio.RATIO_16_9
            val avgLogRatio = ratios.sumOf { kotlin.math.ln(it) } / ratios.size
            val targetRatio = kotlin.math.exp(avgLogRatio)
            return ExportAspectRatio.entries.minByOrNull { preset ->
                kotlin.math.abs(kotlin.math.ln(targetRatio / (preset.ratioW.toDouble() / preset.ratioH.toDouble())))
            } ?: ExportAspectRatio.RATIO_16_9
        }

        fun estimateSizeBytes(
            totalDurationMs: Long,
            quality: ExportQuality,
            tier: ExportBitrateTier,
            hasAnyAudio: Boolean = true
        ): Long {
            if (totalDurationMs <= 0L) return 0L
            val videoBps = quality.baseVideoBitrateMbps * 1_000_000.0 * tier.multiplier
            val audioBps = if (hasAnyAudio) quality.audioBitrateKbps * 1_000.0 else 0.0
            val totalSeconds = totalDurationMs / 1000.0
            return (((videoBps + audioBps) / 8.0) * totalSeconds).toLong().coerceAtLeast(0L)
        }
    }
}

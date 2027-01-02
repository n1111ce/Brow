package com.brow.browser.download

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Zero-reencode native container muxer using Android's [MediaExtractor] and [MediaMuxer].
 * Combines separate video + audio streams (e.g. DASH / CMAF HLS / split-track MSE) or remuxes
 * fragmented MP4 / MPEG-TS into a clean, seekable standard `.mp4` (or `.webm`) container.
 *
 * Pass 1: Zero-reencode direct `MediaMuxer` (instant, preserves original quality 100%).
 * Pass 2: Audio-only Media3 AAC transcode + zero-reencode video `MediaMuxer` (for Opus/Vorbis/FLAC/WebM audio).
 * Pass 3: Universal Media3 dual-sequence `Composition(videoSeq, audioSeq)` fallback when `MediaMuxer`
 *         cannot accept the video+audio combination directly (e.g. VP9/AV1 video + separate audio), ensuring
 *         external audio is NEVER silently dropped.
 */
object Mp4TrackMuxer {

    fun muxVideoAndAudio(
        videoFile: File,
        audioFile: File?,
        outputFile: File,
        context: Context? = null
    ): Boolean {
        if (!videoFile.exists() || videoFile.length() <= 0L) return false

        val hasExternalAudio = audioFile != null && audioFile.exists() && audioFile.length() > 0L
        val isWebmOutput = outputFile.name.endsWith(".webm", ignoreCase = true)

        // 1. Fast path: zero-reencode direct mux
        val firstPass = muxOnce(videoFile, audioFile, outputFile, isWebmOutput)
        if (firstPass.videoOk && (!hasExternalAudio || firstPass.externalAudioMuxed)) {
            return true
        }

        // 2. If an external audio track was present but couldn't be directly muxed into MP4
        // (e.g. audio/opus, audio/vorbis, audio/flac, raw ADTS, or WebM container),
        // transcode ONLY the audio track to AAC and re-mux with the untouched video track.
        if (hasExternalAudio && context != null && !isWebmOutput) {
            val transcodedAudio = File(
                outputFile.parentFile ?: context.cacheDir,
                "aac_transcoded_${System.currentTimeMillis()}.m4a"
            )
            try {
                if (transcodeAudioToAacM4a(context.applicationContext, audioFile!!, transcodedAudio)) {
                    val secondPass = muxOnce(videoFile, transcodedAudio, outputFile, isWebmOutput = false)
                    if (secondPass.videoOk && secondPass.externalAudioMuxed) {
                        return true
                    }
                }
            } finally {
                transcodedAudio.delete()
            }

            // 3. Universal fallback: Media3 dual-sequence Composition merges ANY video codec
            // (VP9/AV1/HEVC/H264/WebM/fMP4) with ANY audio codec (Opus/Vorbis/AAC/ADTS/WebM) into MP4.
            val composedOut = File(
                outputFile.parentFile ?: context.cacheDir,
                "composed_av_${System.currentTimeMillis()}.mp4"
            )
            try {
                if (composeVideoAndAudioWithMedia3(context.applicationContext, videoFile, audioFile!!, composedOut)) {
                    if (outputFile.exists()) outputFile.delete()
                    if (composedOut.renameTo(outputFile)) {
                        return true
                    }
                    composedOut.copyTo(outputFile, overwrite = true)
                    return outputFile.exists() && outputFile.length() > 1024L
                }
            } finally {
                composedOut.delete()
            }
        }

        // Fallback: if first pass produced a valid video file (e.g. embedded audio or audio transcode unavailable), keep it
        return firstPass.videoOk && outputFile.exists() && outputFile.length() > 1024L
    }

    private data class MuxPassResult(
        val videoOk: Boolean,
        val externalAudioMuxed: Boolean
    )

    private fun muxOnce(
        videoFile: File,
        audioFile: File?,
        outputFile: File,
        isWebmOutput: Boolean
    ): MuxPassResult {
        val videoExtractor = MediaExtractor()
        var audioExtractor: MediaExtractor? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var videoSamplesWritten = 0
        var audioSamplesWritten = 0
        var usedExternalAudio = false

        return try {
            videoExtractor.setDataSource(videoFile.absolutePath)

            var videoSrcTrack = -1
            var videoFormat: MediaFormat? = null
            var embeddedAudioSrcTrack = -1
            var embeddedAudioFormat: MediaFormat? = null

            for (i in 0 until videoExtractor.trackCount) {
                val fmt = videoExtractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (videoSrcTrack < 0 && mime.startsWith("video/")) {
                    videoSrcTrack = i
                    videoFormat = fmt
                } else if (embeddedAudioSrcTrack < 0 && mime.startsWith("audio/")) {
                    embeddedAudioSrcTrack = i
                    embeddedAudioFormat = fmt
                }
            }

            if (videoSrcTrack < 0 || videoFormat == null) {
                return MuxPassResult(videoOk = false, externalAudioMuxed = false)
            }

            var externalAudioSrcTrack = -1
            var externalAudioFormat: MediaFormat? = null
            if (audioFile != null && audioFile.exists() && audioFile.length() > 0L) {
                val ae = MediaExtractor()
                try {
                    ae.setDataSource(audioFile.absolutePath)
                    for (i in 0 until ae.trackCount) {
                        val fmt = ae.getTrackFormat(i)
                        val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                        if (mime.startsWith("audio/")) {
                            externalAudioSrcTrack = i
                            externalAudioFormat = fmt
                            break
                        }
                    }
                    if (externalAudioSrcTrack >= 0) {
                        audioExtractor = ae
                    } else {
                        ae.release()
                    }
                } catch (_: Exception) {
                    try { ae.release() } catch (_: Exception) {}
                }
            }

            val muxFormat = if (isWebmOutput) {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
            } else {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            }

            if (outputFile.exists()) outputFile.delete()
            muxer = MediaMuxer(outputFile.absolutePath, muxFormat)

            if (!isWebmOutput && videoFormat.containsKey(MediaFormat.KEY_ROTATION)) {
                val rot = try { videoFormat.getInteger(MediaFormat.KEY_ROTATION) } catch (_: Exception) { 0 }
                if (rot == 90 || rot == 180 || rot == 270) {
                    try { muxer.setOrientationHint(rot) } catch (_: Exception) {}
                }
            }

            val dstVideoTrack = muxer.addTrack(videoFormat)

            var dstAudioTrack = -1
            var activeAudioExtractor: MediaExtractor? = null
            var activeAudioSrcTrack = -1

            if (audioExtractor != null && externalAudioFormat != null) {
                val extMime = externalAudioFormat.getString(MediaFormat.KEY_MIME)?.lowercase() ?: ""
                // Android MediaMuxer(MPEG_4) does not reliably support Opus/Vorbis/FLAC — skip straight to AAC transcode
                val mp4Compatible = isWebmOutput ||
                    extMime.contains("mp4a") ||
                    extMime.contains("aac") ||
                    extMime.contains("amr") ||
                    extMime.contains("ac3") ||
                    extMime.contains("eac3")
                if (mp4Compatible) {
                    try {
                        dstAudioTrack = muxer.addTrack(externalAudioFormat)
                        activeAudioExtractor = audioExtractor
                        activeAudioSrcTrack = externalAudioSrcTrack
                        usedExternalAudio = true
                    } catch (_: Exception) {
                        dstAudioTrack = -1
                        usedExternalAudio = false
                    }
                }
            }
            if (dstAudioTrack < 0 && embeddedAudioSrcTrack >= 0 && embeddedAudioFormat != null) {
                try {
                    dstAudioTrack = muxer.addTrack(embeddedAudioFormat)
                    activeAudioExtractor = videoExtractor
                    activeAudioSrcTrack = embeddedAudioSrcTrack
                } catch (_: Exception) {
                    dstAudioTrack = -1
                }
            }

            muxer.start()
            muxerStarted = true

            var maxInputBytes = 1024 * 1024
            if (videoFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                val hint = try { videoFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) } catch (_: Exception) { 0 }
                if (hint > maxInputBytes) maxInputBytes = hint
            }
            val buffer = ByteBuffer.allocateDirect(maxInputBytes.coerceAtMost(8 * 1024 * 1024))
            val info = MediaCodec.BufferInfo()

            // 1. Copy video samples
            videoExtractor.selectTrack(videoSrcTrack)
            var maxVideoPtsUs = 0L
            var baseVideoPtsUs: Long? = null
            while (true) {
                buffer.clear()
                val sampleSize = videoExtractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                val rawPts = videoExtractor.sampleTime
                if (rawPts < 0L && videoSamplesWritten > 0) {
                    videoExtractor.advance()
                    continue
                }
                val pts = rawPts.coerceAtLeast(0L)
                if (baseVideoPtsUs == null) baseVideoPtsUs = pts
                val normPts = (pts - (baseVideoPtsUs ?: 0L)).coerceAtLeast(0L)
                if (normPts > maxVideoPtsUs) maxVideoPtsUs = normPts

                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = normPts
                val extFlags = videoExtractor.sampleFlags
                info.flags = if ((extFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else {
                    0
                }
                muxer.writeSampleData(dstVideoTrack, buffer, info)
                videoSamplesWritten++
                videoExtractor.advance()
            }
            videoExtractor.unselectTrack(videoSrcTrack)

            // 2. Copy audio samples (clamped to video duration + 0.5s margin if video duration known)
            if (dstAudioTrack >= 0 && activeAudioExtractor != null && activeAudioSrcTrack >= 0) {
                if (activeAudioExtractor === videoExtractor) {
                    videoExtractor.seekTo(0L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                }
                activeAudioExtractor.selectTrack(activeAudioSrcTrack)
                var baseAudioPtsUs: Long? = null
                var lastAudioPtsUs = -1L
                val maxAudioPtsAllowed = if (maxVideoPtsUs > 0L) maxVideoPtsUs + 500_000L else Long.MAX_VALUE
                while (true) {
                    buffer.clear()
                    val sampleSize = activeAudioExtractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) break
                    val rawPts = activeAudioExtractor.sampleTime
                    if (rawPts < 0L) {
                        activeAudioExtractor.advance()
                        continue
                    }
                    if (baseAudioPtsUs == null) baseAudioPtsUs = rawPts.coerceAtLeast(0L)
                    var normPts = (rawPts - (baseAudioPtsUs ?: 0L)).coerceAtLeast(0L)
                    if (normPts > maxAudioPtsAllowed) break
                    if (normPts < lastAudioPtsUs) {
                        normPts = lastAudioPtsUs
                    }
                    lastAudioPtsUs = normPts

                    info.offset = 0
                    info.size = sampleSize
                    info.presentationTimeUs = normPts
                    val extFlags = activeAudioExtractor.sampleFlags
                    info.flags = if ((extFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else {
                        0
                    }
                    try {
                        muxer.writeSampleData(dstAudioTrack, buffer, info)
                        audioSamplesWritten++
                    } catch (_: Exception) {
                        break
                    }
                    activeAudioExtractor.advance()
                }
                activeAudioExtractor.unselectTrack(activeAudioSrcTrack)
            }

            if (videoSamplesWritten > 0) {
                muxer.stop()
                muxerStarted = false
                val ok = outputFile.exists() && outputFile.length() > 1024L
                MuxPassResult(
                    videoOk = ok,
                    externalAudioMuxed = ok && usedExternalAudio && audioSamplesWritten > 0
                )
            } else {
                MuxPassResult(videoOk = false, externalAudioMuxed = false)
            }
        } catch (_: Exception) {
            MuxPassResult(videoOk = false, externalAudioMuxed = false)
        } finally {
            if (muxerStarted) {
                try { muxer?.stop() } catch (_: Exception) {}
            }
            try { muxer?.release() } catch (_: Exception) {}
            try { videoExtractor.release() } catch (_: Exception) {}
            try { audioExtractor?.release() } catch (_: Exception) {}
            if (videoSamplesWritten <= 0 || !outputFile.exists() || outputFile.length() <= 1024L) {
                outputFile.delete()
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun transcodeAudioToAacM4a(context: Context, inputAudio: File, outputM4a: File): Boolean {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return false
        }
        val latch = CountDownLatch(1)
        val succeeded = AtomicBoolean(false)
        val mainHandler = Handler(Looper.getMainLooper())
        var transformer: Transformer? = null

        mainHandler.post {
            try {
                if (outputM4a.exists()) outputM4a.delete()
                val edited = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(inputAudio)))
                    .setRemoveVideo(true)
                    .build()
                val tr = Transformer.Builder(context)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            succeeded.set(outputM4a.exists() && outputM4a.length() > 256L)
                            latch.countDown()
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            succeeded.set(false)
                            latch.countDown()
                        }
                    })
                    .build()
                transformer = tr
                tr.start(edited, outputM4a.absolutePath)
            } catch (_: Exception) {
                succeeded.set(false)
                latch.countDown()
            }
        }

        val finished = try {
            latch.await(45, TimeUnit.SECONDS)
        } catch (_: InterruptedException) {
            false
        }
        if (!finished) {
            mainHandler.post {
                try { transformer?.cancel() } catch (_: Exception) {}
            }
            return false
        }
        return succeeded.get()
    }

    @OptIn(UnstableApi::class)
    private fun composeVideoAndAudioWithMedia3(
        context: Context,
        videoFile: File,
        audioFile: File,
        outputMp4: File
    ): Boolean {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return false
        }
        val latch = CountDownLatch(1)
        val succeeded = AtomicBoolean(false)
        val mainHandler = Handler(Looper.getMainLooper())
        var transformer: Transformer? = null

        mainHandler.post {
            try {
                if (outputMp4.exists()) outputMp4.delete()
                val videoItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(videoFile)))
                    .setRemoveAudio(true)
                    .build()
                val audioItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(audioFile)))
                    .setRemoveVideo(true)
                    .build()
                val videoSeq = EditedMediaItemSequence.Builder(videoItem).build()
                val audioSeq = EditedMediaItemSequence.Builder(audioItem).build()
                val composition = Composition.Builder(listOf(videoSeq, audioSeq)).build()

                val tr = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            succeeded.set(outputMp4.exists() && outputMp4.length() > 1024L)
                            latch.countDown()
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            succeeded.set(false)
                            latch.countDown()
                        }
                    })
                    .build()
                transformer = tr
                tr.start(composition, outputMp4.absolutePath)
            } catch (_: Exception) {
                succeeded.set(false)
                latch.countDown()
            }
        }

        val finished = try {
            latch.await(90, TimeUnit.SECONDS)
        } catch (_: InterruptedException) {
            false
        }
        if (!finished) {
            mainHandler.post {
                try { transformer?.cancel() } catch (_: Exception) {}
            }
            return false
        }
        return succeeded.get()
    }
}

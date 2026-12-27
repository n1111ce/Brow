package com.brow.browser.download

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/**
 * Zero-reencode native container muxer using Android's [MediaExtractor] and [MediaMuxer].
 * Combines separate video + audio streams (e.g. DASH / CMAF HLS / split-track MSE) or remuxes
 * fragmented MP4 / MPEG-TS into a clean, seekable standard `.mp4` (or `.webm`) container.
 */
object Mp4TrackMuxer {

    fun muxVideoAndAudio(
        videoFile: File,
        audioFile: File?,
        outputFile: File
    ): Boolean {
        if (!videoFile.exists() || videoFile.length() <= 0L) return false

        val videoExtractor = MediaExtractor()
        var audioExtractor: MediaExtractor? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var videoSamplesWritten = 0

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
                return false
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

            val isWebmOutput = outputFile.name.endsWith(".webm", ignoreCase = true)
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
                try {
                    dstAudioTrack = muxer.addTrack(externalAudioFormat)
                    activeAudioExtractor = audioExtractor
                    activeAudioSrcTrack = externalAudioSrcTrack
                } catch (_: Exception) {
                    dstAudioTrack = -1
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
                    val normPts = (rawPts - (baseAudioPtsUs ?: 0L)).coerceAtLeast(0L)
                    if (normPts > maxAudioPtsAllowed) break

                    info.offset = 0
                    info.size = sampleSize
                    info.presentationTimeUs = normPts
                    val extFlags = activeAudioExtractor.sampleFlags
                    info.flags = if ((extFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else {
                        0
                    }
                    muxer.writeSampleData(dstAudioTrack, buffer, info)
                    activeAudioExtractor.advance()
                }
                activeAudioExtractor.unselectTrack(activeAudioSrcTrack)
            }

            if (videoSamplesWritten > 0) {
                muxer.stop()
                muxerStarted = false
                outputFile.exists() && outputFile.length() > 1024L
            } else {
                false
            }
        } catch (_: Exception) {
            false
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
}

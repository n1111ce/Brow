package com.brow.browser.download

import java.net.URI

data class HlsVariant(
    val label: String,
    val bandwidth: Long,
    val resolution: String?,
    val url: String,
    val audioUrl: String? = null
) {
    val shortQuality: String?
        get() {
            val res = resolution ?: return null
            val parts = res.lowercase().split("x")
            val w = parts.getOrNull(0)?.toIntOrNull() ?: 0
            val h = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val shortSide = if (w > 0 && h > 0) minOf(w, h) else h
            return if (shortSide > 0) "${shortSide}p" else res
        }
}

data class HlsKeyInfo(
    val method: String,
    val keyUrl: String?,
    val ivHex: String?
)

data class HlsSegment(
    val index: Int,
    val url: String,
    val keyInfo: HlsKeyInfo?
)

data class ParsedHlsPlaylist(
    val isMaster: Boolean,
    val variants: List<HlsVariant> = emptyList(),
    val initMapUrl: String? = null,
    val segments: List<HlsSegment> = emptyList()
)

object HlsParser {

    private data class AudioRendition(
        val groupId: String,
        val uri: String,
        val isDefault: Boolean,
        val isAutoSelect: Boolean
    )

    fun parse(playlistText: String, baseUrl: String): ParsedHlsPlaylist {
        val lines = playlistText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()

        if (lines.any { it.startsWith("#EXT-X-STREAM-INF") }) {
            // 1. Collect demuxed #EXT-X-MEDIA:TYPE=AUDIO renditions by GROUP-ID (CMAF / modern HLS)
            val audioRenditions = mutableListOf<AudioRendition>()
            for (line in lines) {
                if (line.startsWith("#EXT-X-MEDIA:")) {
                    val attrs = line.substringAfter(":")
                    val type = Regex("TYPE=([^,\\s\"]+)").find(attrs)?.groupValues?.get(1) ?: ""
                    if (type.equals("AUDIO", ignoreCase = true)) {
                        val groupId = Regex("GROUP-ID=\"([^\"]+)\"").find(attrs)?.groupValues?.get(1)
                        val uri = Regex("URI=\"([^\"]+)\"").find(attrs)?.groupValues?.get(1)
                        val isDef = Regex("DEFAULT=(YES|NO)", RegexOption.IGNORE_CASE)
                            .find(attrs)?.groupValues?.get(1)?.equals("YES", ignoreCase = true) == true
                        val isAuto = Regex("AUTOSELECT=(YES|NO)", RegexOption.IGNORE_CASE)
                            .find(attrs)?.groupValues?.get(1)?.equals("YES", ignoreCase = true) == true
                        if (!groupId.isNullOrBlank() && !uri.isNullOrBlank()) {
                            audioRenditions.add(
                                AudioRendition(
                                    groupId = groupId,
                                    uri = resolveUrl(baseUrl, uri),
                                    isDefault = isDef,
                                    isAutoSelect = isAuto
                                )
                            )
                        }
                    }
                }
            }

            val bestAudioByGroup: Map<String, String> = audioRenditions
                .groupBy { it.groupId }
                .mapValues { (_, list) ->
                    val chosen = list.firstOrNull { it.isDefault }
                        ?: list.firstOrNull { it.isAutoSelect }
                        ?: list.first()
                    chosen.uri
                }
            val fallbackAnyAudioUrl = bestAudioByGroup.values.firstOrNull()

            // 2. Parse video #EXT-X-STREAM-INF variants (filtering out audio-only stream-inf entries)
            val variants = mutableListOf<HlsVariant>()
            var i = 0
            while (i < lines.size) {
                val line = lines[i]
                if (line.startsWith("#EXT-X-STREAM-INF:")) {
                    val attrs = line.substringAfter(":")
                    val bandwidth = Regex("BANDWIDTH=(\\d+)").find(attrs)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                    val resolution = Regex("RESOLUTION=([0-9xX]+)").find(attrs)?.groupValues?.get(1)
                    val codecs = Regex("CODECS=\"([^\"]+)\"").find(attrs)?.groupValues?.get(1).orEmpty().lowercase()
                    val audioGroup = Regex("AUDIO=\"([^\"]+)\"").find(attrs)?.groupValues?.get(1)

                    // Skip audio-only #EXT-X-STREAM-INF entries (have audio codec only and no resolution/video codec)
                    val hasVideoCodec = codecs.isEmpty() ||
                        Regex("(avc1|hvc1|hev1|vp09|vp9|vp8|av01|mp4v)").containsMatchIn(codecs)
                    val isAudioOnlyVariant = resolution == null && !hasVideoCodec &&
                        Regex("(mp4a|opus|vorbis|ac-3|ec-3)").containsMatchIn(codecs)

                    var j = i + 1
                    while (j < lines.size && lines[j].startsWith("#")) j++
                    if (j < lines.size && !isAudioOnlyVariant) {
                        val variantUrl = resolveUrl(baseUrl, lines[j])
                        val resParts = resolution?.lowercase()?.split("x")
                        val w = resParts?.getOrNull(0)?.toIntOrNull() ?: 0
                        val h = resParts?.getOrNull(1)?.toIntOrNull() ?: 0
                        val shortSide = if (w > 0 && h > 0) minOf(w, h) else h
                        val label = buildString {
                            if (shortSide > 0) {
                                append("${shortSide}p ($resolution)")
                            } else if (resolution != null) {
                                append(resolution)
                            } else {
                                append("Stream")
                            }
                            if (bandwidth > 0) append(" · ${bandwidth / 1000} kbps")
                        }
                        val matchedAudioUrl = if (!audioGroup.isNullOrBlank()) {
                            bestAudioByGroup[audioGroup] ?: fallbackAnyAudioUrl
                        } else {
                            null
                        }
                        variants.add(
                            HlsVariant(
                                label = label,
                                bandwidth = bandwidth,
                                resolution = resolution,
                                url = variantUrl,
                                audioUrl = matchedAudioUrl?.takeIf { it != variantUrl }
                            )
                        )
                        i = j
                    }
                }
                i++
            }
            return ParsedHlsPlaylist(
                isMaster = true,
                variants = variants.sortedByDescending { it.bandwidth }
            )
        }

        var currentKey: HlsKeyInfo? = null
        var initMapUrl: String? = null
        val segments = mutableListOf<HlsSegment>()
        var seqIndex = 0

        for (line in lines) {
            when {
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> {
                    seqIndex = line.substringAfter(":").trim().toIntOrNull() ?: 0
                }
                line.startsWith("#EXT-X-MAP:") -> {
                    val uri = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1)
                    if (uri != null) initMapUrl = resolveUrl(baseUrl, uri)
                }
                line.startsWith("#EXT-X-KEY:") -> {
                    val method = Regex("METHOD=([^,\\s]+)").find(line)?.groupValues?.get(1) ?: "NONE"
                    val uri = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1)
                    val iv = Regex("IV=0x([0-9a-fA-F]+)").find(line)?.groupValues?.get(1)
                    currentKey = if (method.equals("NONE", ignoreCase = true)) {
                        null
                    } else {
                        HlsKeyInfo(
                            method = method,
                            keyUrl = uri?.let { resolveUrl(baseUrl, it) },
                            ivHex = iv
                        )
                    }
                }
                !line.startsWith("#") -> {
                    segments.add(
                        HlsSegment(
                            index = seqIndex++,
                            url = resolveUrl(baseUrl, line),
                            keyInfo = currentKey
                        )
                    )
                }
            }
        }

        return ParsedHlsPlaylist(
            isMaster = false,
            initMapUrl = initMapUrl,
            segments = segments
        )
    }

    fun resolveUrl(baseUrl: String, relative: String): String {
        if (relative.startsWith("http://") || relative.startsWith("https://")) {
            return relative
        }
        return try {
            URI(baseUrl).resolve(relative).toString()
        } catch (_: Exception) {
            relative
        }
    }
}

package com.brow.browser.download

import java.net.URI

data class HlsVariant(
    val label: String,
    val bandwidth: Long,
    val resolution: String?,
    val url: String,
    val audioUrl: String? = null,
    val codecs: String = ""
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

    val isDolbyVision: Boolean
        get() = Regex("\\b(dvh1|dvhe|dav1)\\b", RegexOption.IGNORE_CASE).containsMatchIn(codecs)

    val pixelCount: Long
        get() {
            val res = resolution ?: return 0L
            val parts = res.lowercase().split("x")
            val w = parts.getOrNull(0)?.toLongOrNull() ?: 0L
            val h = parts.getOrNull(1)?.toLongOrNull() ?: 0L
            return if (w > 0L && h > 0L) w * h else 0L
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
    val keyInfo: HlsKeyInfo?,
    val byteRange: Pair<Long, Long>? = null
)

data class ParsedHlsPlaylist(
    val isMaster: Boolean,
    val variants: List<HlsVariant> = emptyList(),
    val initMapUrl: String? = null,
    val initMapByteRange: Pair<Long, Long>? = null,
    val segments: List<HlsSegment> = emptyList(),
    val drmMethod: String? = null
)

object HlsParser {

    private data class AudioRendition(
        val groupId: String,
        val uri: String,
        val isDefault: Boolean,
        val isAutoSelect: Boolean
    )

    private fun parseEncryptionMethod(line: String): String {
        return Regex("METHOD=\"?([^,\\s\"]+)\"?", RegexOption.IGNORE_CASE)
            .find(line)?.groupValues?.get(1) ?: "NONE"
    }

    private fun isUnsupportedDrmMethod(method: String): Boolean {
        return !method.equals("NONE", ignoreCase = true) &&
            !method.equals("AES-128", ignoreCase = true)
    }

    private fun parseByteRangeSpec(spec: String, prevEndExclusive: Long): Pair<Pair<Long, Long>, Long>? {
        val parts = spec.trim().split("@")
        val length = parts.getOrNull(0)?.trim()?.toLongOrNull() ?: return null
        if (length <= 0L) return null
        val start = parts.getOrNull(1)?.trim()?.toLongOrNull() ?: prevEndExclusive.coerceAtLeast(0L)
        val endInclusive = start + length - 1L
        return (start to endInclusive) to (start + length)
    }

    fun parse(playlistText: String, baseUrl: String): ParsedHlsPlaylist {
        val lines = playlistText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()

        if (lines.any { it.startsWith("#EXT-X-STREAM-INF") }) {
            var sessionDrmMethod: String? = null
            var hasClearOrAes128SessionKey = false
            // 1. Collect demuxed #EXT-X-MEDIA:TYPE=AUDIO renditions by GROUP-ID (CMAF / modern HLS)
            val audioRenditions = mutableListOf<AudioRendition>()
            for (line in lines) {
                if (line.startsWith("#EXT-X-SESSION-KEY:")) {
                    val m = parseEncryptionMethod(line)
                    if (isUnsupportedDrmMethod(m)) {
                        sessionDrmMethod = m
                    } else {
                        hasClearOrAes128SessionKey = true
                    }
                } else if (line.startsWith("#EXT-X-MEDIA:")) {
                    val attrs = line.substringAfter(":")
                    val type = Regex("TYPE=\"?([^,\\s\"]+)\"?").find(attrs)?.groupValues?.get(1) ?: ""
                    if (type.equals("AUDIO", ignoreCase = true)) {
                        val groupId = Regex("GROUP-ID=\"?([^,\\s\"]+)\"?").find(attrs)?.groupValues?.get(1) ?: "__default__"
                        val uri = Regex("URI=\"([^\"]+)\"").find(attrs)?.groupValues?.get(1)
                        val isDef = Regex("DEFAULT=(YES|NO)", RegexOption.IGNORE_CASE)
                            .find(attrs)?.groupValues?.get(1)?.equals("YES", ignoreCase = true) == true
                        val isAuto = Regex("AUTOSELECT=(YES|NO)", RegexOption.IGNORE_CASE)
                            .find(attrs)?.groupValues?.get(1)?.equals("YES", ignoreCase = true) == true
                        if (!uri.isNullOrBlank()) {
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
            val fallbackAnyAudioUrl = audioRenditions.firstOrNull { it.isDefault }?.uri
                ?: audioRenditions.firstOrNull { it.isAutoSelect }?.uri
                ?: bestAudioByGroup.values.firstOrNull()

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
                    val audioGroup = Regex("AUDIO=\"?([^,\\s\"]+)\"?").find(attrs)?.groupValues?.get(1)

                    // Skip audio-only #EXT-X-STREAM-INF entries (have audio codec only and no resolution/video codec)
                    val hasVideoCodec = codecs.isEmpty() ||
                        Regex("(avc1|hvc1|hev1|dvh1|dvhe|vp09|vp9|vp8|av01|mp4v)").containsMatchIn(codecs)
                    val hasAudioCodec = Regex("(mp4a|opus|vorbis|flac|ac-3|ec-3)").containsMatchIn(codecs)
                    val isAudioOnlyVariant = resolution == null && !hasVideoCodec && hasAudioCodec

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
                        val matchedAudioUrl = when {
                            !audioGroup.isNullOrBlank() -> bestAudioByGroup[audioGroup] ?: fallbackAnyAudioUrl
                            fallbackAnyAudioUrl != null && !hasAudioCodec -> fallbackAnyAudioUrl
                            else -> null
                        }
                        variants.add(
                            HlsVariant(
                                label = label,
                                bandwidth = bandwidth,
                                resolution = resolution,
                                url = variantUrl,
                                audioUrl = matchedAudioUrl?.takeIf { it != variantUrl },
                                codecs = codecs
                            )
                        )
                        i = j
                    }
                }
                i++
            }
            // Prefer standard SDR/HDR YCbCr streams over Dolby Vision Profile 5 (dvh1/dvhe),
            // which decodes as solid green/magenta when remuxed without dvcC metadata.
            val sortedVariants = variants.sortedWith(
                compareByDescending<HlsVariant> { !it.isDolbyVision }
                    .thenByDescending { it.pixelCount }
                    .thenByDescending { it.bandwidth }
            )
            return ParsedHlsPlaylist(
                isMaster = true,
                variants = sortedVariants,
                drmMethod = if (!hasClearOrAes128SessionKey) sessionDrmMethod else null
            )
        }

        var currentKey: HlsKeyInfo? = null
        var initMapUrl: String? = null
        var initMapByteRange: Pair<Long, Long>? = null
        var playlistDrmMethod: String? = null
        val segments = mutableListOf<HlsSegment>()
        var seqIndex = 0
        var pendingByteRange: Pair<Long, Long>? = null
        var lastByteRangeEndExclusive = 0L

        for (line in lines) {
            when {
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> {
                    seqIndex = line.substringAfter(":").trim().toIntOrNull() ?: 0
                }
                line.startsWith("#EXT-X-MAP:") -> {
                    val uri = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1)
                    if (uri != null) initMapUrl = resolveUrl(baseUrl, uri)
                    val brSpec = Regex("BYTERANGE=\"([^\"]+)\"").find(line)?.groupValues?.get(1)
                    if (brSpec != null) {
                        val parsedBr = parseByteRangeSpec(brSpec, 0L)
                        if (parsedBr != null) {
                            initMapByteRange = parsedBr.first
                        }
                    }
                }
                line.startsWith("#EXT-X-BYTERANGE:") -> {
                    val brSpec = line.substringAfter(":").trim()
                    val parsedBr = parseByteRangeSpec(brSpec, lastByteRangeEndExclusive)
                    if (parsedBr != null) {
                        pendingByteRange = parsedBr.first
                        lastByteRangeEndExclusive = parsedBr.second
                    }
                }
                line.startsWith("#EXT-X-KEY:") -> {
                    val method = parseEncryptionMethod(line)
                    val uri = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1)
                    val iv = Regex("IV=0x([0-9a-fA-F]+)").find(line)?.groupValues?.get(1)
                    if (isUnsupportedDrmMethod(method)) {
                        playlistDrmMethod = method
                    }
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
                            keyInfo = currentKey,
                            byteRange = pendingByteRange
                        )
                    )
                    pendingByteRange = null
                }
            }
        }

        return ParsedHlsPlaylist(
            isMaster = false,
            initMapUrl = initMapUrl,
            initMapByteRange = initMapByteRange,
            segments = segments,
            drmMethod = playlistDrmMethod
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

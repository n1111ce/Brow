package com.brow.browser.download

import java.net.URI

data class HlsVariant(
    val label: String,
    val bandwidth: Long,
    val resolution: String?,
    val url: String
) {
    val shortQuality: String?
        get() {
            val res = resolution ?: return null
            val height = res.lowercase().substringAfter("x", "").toIntOrNull()
            return if (height != null && height > 0) "${height}p" else res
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

    fun parse(playlistText: String, baseUrl: String): ParsedHlsPlaylist {
        val lines = playlistText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()

        if (lines.any { it.startsWith("#EXT-X-STREAM-INF") }) {
            val variants = mutableListOf<HlsVariant>()
            var i = 0
            while (i < lines.size) {
                val line = lines[i]
                if (line.startsWith("#EXT-X-STREAM-INF:")) {
                    val attrs = line.substringAfter(":")
                    val bandwidth = Regex("BANDWIDTH=(\\d+)").find(attrs)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                    val resolution = Regex("RESOLUTION=([0-9xX]+)").find(attrs)?.groupValues?.get(1)
                    var j = i + 1
                    while (j < lines.size && lines[j].startsWith("#")) j++
                    if (j < lines.size) {
                        val variantUrl = resolveUrl(baseUrl, lines[j])
                        val height = resolution?.lowercase()?.substringAfter("x", "")?.toIntOrNull()
                        val label = buildString {
                            if (height != null && height > 0) {
                                append("${height}p ($resolution)")
                            } else if (resolution != null) {
                                append(resolution)
                            } else {
                                append("Stream")
                            }
                            if (bandwidth > 0) append(" · ${bandwidth / 1000} kbps")
                        }
                        variants.add(HlsVariant(label, bandwidth, resolution, variantUrl))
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

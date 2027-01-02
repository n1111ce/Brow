package com.brow.browser.download

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.URI
import kotlin.math.ceil

data class DashTrackPlan(
    val id: String,
    val label: String,
    val bandwidth: Long,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val initUrl: String?,
    val segmentUrls: List<String>
) {
    val shortQuality: String?
        get() {
            val shortSide = if (width > 0 && height > 0) minOf(width, height) else height
            return if (shortSide > 0) "${shortSide}p" else null
        }
}

data class ParsedDashManifest(
    val videoTracks: List<DashTrackPlan>,
    val audioTracks: List<DashTrackPlan>
)

/**
 * Standards-compliant MPEG-DASH (`.mpd`) parser supporting `<BaseURL>` / `<SegmentBase>` single-file
 * tracks, `<SegmentTemplate>` (`$RepresentationID$`, `$Number$`, `$Time$`, `$Bandwidth$`, and
 * `<SegmentTimeline>` `<S t d r/>`), and `<SegmentList>`.
 */
object DashParser {

    private data class TimelineEntry(
        val t: Long?,
        val d: Long,
        val r: Int
    )

    private data class SegmentTemplateDef(
        val initialization: String? = null,
        val media: String? = null,
        val startNumber: Long = 1L,
        val timescale: Long = 1L,
        val duration: Long = 0L,
        val timeline: List<TimelineEntry> = emptyList()
    ) {
        fun mergeOver(parent: SegmentTemplateDef?): SegmentTemplateDef {
            if (parent == null) return this
            return SegmentTemplateDef(
                initialization = initialization ?: parent.initialization,
                media = media ?: parent.media,
                startNumber = if (startNumber != 1L) startNumber else parent.startNumber,
                timescale = if (timescale != 1L) timescale else parent.timescale,
                duration = if (duration > 0L) duration else parent.duration,
                timeline = if (timeline.isNotEmpty()) timeline else parent.timeline
            )
        }
    }

    private data class SegmentListDef(
        val initSourceUrl: String? = null,
        val mediaUrls: List<String> = emptyList()
    )

    fun parse(mpdXml: String, mpdUrl: String): ParsedDashManifest {
        val videoTracks = mutableListOf<DashTrackPlan>()
        val audioTracks = mutableListOf<DashTrackPlan>()

        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = false
        }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(mpdXml))

        var mpdDurationSec = 0.0
        var mpdBaseUrl = mpdUrl

        var inPeriod = false
        var periodDurationSec = 0.0
        var periodBaseUrl: String? = null

        var inAdaptationSet = false
        var adaptMime = ""
        var adaptContentType = ""
        var adaptCodecs = ""
        var adaptWidth = 0
        var adaptHeight = 0
        var adaptBaseUrl: String? = null
        var adaptTemplate: SegmentTemplateDef? = null
        var adaptSegmentList: SegmentListDef? = null

        var inRepresentation = false
        var repId = ""
        var repBandwidth = 0L
        var repWidth = 0
        var repHeight = 0
        var repMime = ""
        var repCodecs = ""
        var repBaseUrl: String? = null
        var repTemplate: SegmentTemplateDef? = null
        var repSegmentList: SegmentListDef? = null

        var activeTemplateTarget = "" // "adapt" | "rep"
        var curInitAttr: String? = null
        var curMediaAttr: String? = null
        var curStartNum = 1L
        var curTimescale = 1L
        var curSegDur = 0L
        var curTimeline = mutableListOf<TimelineEntry>()

        var activeSegListTarget = "" // "adapt" | "rep"
        var curSegListInit: String? = null
        var curSegListUrls = mutableListOf<String>()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.substringAfterLast(':')
                    when (tag) {
                        "MPD" -> {
                            parser.getAttributeValue(null, "mediaPresentationDuration")?.let {
                                mpdDurationSec = parseIsoDurationSeconds(it)
                            }
                        }
                        "Period" -> {
                            inPeriod = true
                            periodBaseUrl = null
                            periodDurationSec = parser.getAttributeValue(null, "duration")
                                ?.let { parseIsoDurationSeconds(it) }
                                ?: 0.0
                        }
                        "AdaptationSet" -> {
                            inAdaptationSet = true
                            adaptMime = parser.getAttributeValue(null, "mimeType").orEmpty()
                            adaptContentType = parser.getAttributeValue(null, "contentType").orEmpty()
                            adaptCodecs = parser.getAttributeValue(null, "codecs").orEmpty()
                            adaptWidth = parser.getAttributeValue(null, "width")?.toIntOrNull() ?: 0
                            adaptHeight = parser.getAttributeValue(null, "height")?.toIntOrNull() ?: 0
                            adaptBaseUrl = null
                            adaptTemplate = null
                            adaptSegmentList = null
                        }
                        "Representation" -> {
                            inRepresentation = true
                            repId = parser.getAttributeValue(null, "id").orEmpty()
                            repBandwidth = parser.getAttributeValue(null, "bandwidth")?.toLongOrNull() ?: 0L
                            repWidth = parser.getAttributeValue(null, "width")?.toIntOrNull() ?: adaptWidth
                            repHeight = parser.getAttributeValue(null, "height")?.toIntOrNull() ?: adaptHeight
                            repMime = parser.getAttributeValue(null, "mimeType") ?: adaptMime
                            repCodecs = parser.getAttributeValue(null, "codecs") ?: adaptCodecs
                            repBaseUrl = null
                            repTemplate = null
                            repSegmentList = null
                        }
                        "BaseURL" -> {
                            val text = parser.nextText().trim()
                            if (text.isNotEmpty()) {
                                when {
                                    inRepresentation -> repBaseUrl = text
                                    inAdaptationSet -> adaptBaseUrl = text
                                    inPeriod -> periodBaseUrl = text
                                    else -> mpdBaseUrl = resolveUrl(mpdUrl, text)
                                }
                            }
                        }
                        "SegmentTemplate" -> {
                            activeTemplateTarget = if (inRepresentation) "rep" else "adapt"
                            curInitAttr = parser.getAttributeValue(null, "initialization")
                            curMediaAttr = parser.getAttributeValue(null, "media")
                            curStartNum = parser.getAttributeValue(null, "startNumber")?.toLongOrNull() ?: 1L
                            curTimescale = (parser.getAttributeValue(null, "timescale")?.toLongOrNull() ?: 1L).coerceAtLeast(1L)
                            curSegDur = parser.getAttributeValue(null, "duration")?.toLongOrNull() ?: 0L
                            curTimeline = mutableListOf()
                        }
                        "S" -> {
                            if (activeTemplateTarget.isNotEmpty()) {
                                val t = parser.getAttributeValue(null, "t")?.toLongOrNull()
                                val d = parser.getAttributeValue(null, "d")?.toLongOrNull() ?: 0L
                                val r = parser.getAttributeValue(null, "r")?.toIntOrNull() ?: 0
                                if (d > 0L) {
                                    curTimeline.add(TimelineEntry(t = t, d = d, r = r))
                                }
                            }
                        }
                        "SegmentList" -> {
                            activeSegListTarget = if (inRepresentation) "rep" else "adapt"
                            curSegListInit = null
                            curSegListUrls = mutableListOf()
                        }
                        "Initialization" -> {
                            if (activeSegListTarget.isNotEmpty()) {
                                curSegListInit = parser.getAttributeValue(null, "sourceURL")
                            }
                        }
                        "SegmentURL" -> {
                            if (activeSegListTarget.isNotEmpty()) {
                                val m = parser.getAttributeValue(null, "media")
                                if (!m.isNullOrBlank()) curSegListUrls.add(m)
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.substringAfterLast(':')
                    when (tag) {
                        "SegmentTemplate" -> {
                            val built = SegmentTemplateDef(
                                initialization = curInitAttr,
                                media = curMediaAttr,
                                startNumber = curStartNum,
                                timescale = curTimescale,
                                duration = curSegDur,
                                timeline = curTimeline.toList()
                            )
                            if (activeTemplateTarget == "rep") repTemplate = built
                            else if (activeTemplateTarget == "adapt") adaptTemplate = built
                            activeTemplateTarget = ""
                        }
                        "SegmentList" -> {
                            val built = SegmentListDef(
                                initSourceUrl = curSegListInit,
                                mediaUrls = curSegListUrls.toList()
                            )
                            if (activeSegListTarget == "rep") repSegmentList = built
                            else if (activeSegListTarget == "adapt") adaptSegmentList = built
                            activeSegListTarget = ""
                        }
                        "Representation" -> {
                            val effBase = buildEffectiveBaseUrl(
                                mpdBaseUrl,
                                periodBaseUrl,
                                adaptBaseUrl,
                                repBaseUrl
                            )
                            val effDurSec = if (periodDurationSec > 0.0) periodDurationSec else mpdDurationSec
                            val effTemplate = repTemplate?.mergeOver(adaptTemplate) ?: adaptTemplate
                            val effSegList = repSegmentList ?: adaptSegmentList

                            var initUrl: String? = null
                            val segUrls = mutableListOf<String>()

                            if (effTemplate != null && !effTemplate.media.isNullOrBlank()) {
                                if (!effTemplate.initialization.isNullOrBlank()) {
                                    val relInit = formatTemplate(
                                        effTemplate.initialization,
                                        repId,
                                        repBandwidth,
                                        effTemplate.startNumber,
                                        0L
                                    )
                                    initUrl = resolveUrl(effBase, relInit)
                                }
                                if (effTemplate.timeline.isNotEmpty()) {
                                    var curNum = effTemplate.startNumber
                                    var curTime = 0L
                                    val totalTicks = (effDurSec * effTemplate.timescale).toLong()
                                    for (entry in effTemplate.timeline) {
                                        if (entry.t != null) curTime = entry.t
                                        val repeat = when {
                                            entry.r >= 0 -> entry.r
                                            totalTicks > curTime && entry.d > 0L ->
                                                (((totalTicks - curTime) / entry.d).toInt() - 1).coerceAtLeast(0)
                                            else -> 0
                                        }.coerceAtMost(4000)
                                        for (k in 0..repeat) {
                                            val relSeg = formatTemplate(
                                                effTemplate.media,
                                                repId,
                                                repBandwidth,
                                                curNum,
                                                curTime
                                            )
                                            segUrls.add(resolveUrl(effBase, relSeg))
                                            curNum++
                                            curTime += entry.d
                                            if (segUrls.size >= 4000) break
                                        }
                                        if (segUrls.size >= 4000) break
                                    }
                                } else if (effTemplate.duration > 0L && effDurSec > 0.0) {
                                    val segSec = effTemplate.duration.toDouble() / effTemplate.timescale.toDouble()
                                    val totalCount = ceil(effDurSec / segSec).toInt().coerceIn(1, 4000)
                                    for (idx in 0 until totalCount) {
                                        val num = effTemplate.startNumber + idx
                                        val time = idx * effTemplate.duration
                                        val relSeg = formatTemplate(
                                            effTemplate.media,
                                            repId,
                                            repBandwidth,
                                            num,
                                            time
                                        )
                                        segUrls.add(resolveUrl(effBase, relSeg))
                                    }
                                }
                            } else if (effSegList != null && effSegList.mediaUrls.isNotEmpty()) {
                                initUrl = effSegList.initSourceUrl?.let { resolveUrl(effBase, it) }
                                effSegList.mediaUrls.take(4000).forEach { m ->
                                    segUrls.add(resolveUrl(effBase, m))
                                }
                            } else if (!repBaseUrl.isNullOrBlank() || !adaptBaseUrl.isNullOrBlank()) {
                                // Single-file <BaseURL> / <SegmentBase> representation
                                segUrls.add(effBase)
                            }

                            if (segUrls.isNotEmpty()) {
                                val lowerMime = repMime.lowercase()
                                val lowerContent = adaptContentType.lowercase()
                                val lowerCodecs = repCodecs.lowercase()
                                val isAudio = lowerMime.startsWith("audio/") ||
                                    lowerContent == "audio" ||
                                    (repWidth == 0 && repHeight == 0 && Regex("(mp4a|opus|vorbis|flac|ac-3|ec-3)").containsMatchIn(lowerCodecs))
                                val isVideo = !isAudio && (
                                    lowerMime.startsWith("video/") ||
                                        lowerContent == "video" ||
                                        repHeight > 0 ||
                                        repWidth > 0
                                    )
                                val shortSide = if (repWidth > 0 && repHeight > 0) minOf(repWidth, repHeight) else repHeight
                                val label = buildString {
                                    if (shortSide > 0) append("${shortSide}p")
                                    else if (isAudio) append("Audio")
                                    else append("Stream")
                                    if (repBandwidth > 0L) append(" · ${repBandwidth / 1000} kbps")
                                }
                                val plan = DashTrackPlan(
                                    id = repId,
                                    label = label,
                                    bandwidth = repBandwidth,
                                    width = repWidth,
                                    height = repHeight,
                                    mimeType = repMime,
                                    initUrl = initUrl,
                                    segmentUrls = segUrls
                                )
                                if (isVideo) videoTracks.add(plan)
                                else if (isAudio) audioTracks.add(plan)
                            }
                            inRepresentation = false
                        }
                        "AdaptationSet" -> {
                            inAdaptationSet = false
                        }
                        "Period" -> {
                            inPeriod = false
                        }
                    }
                }
            }
            event = parser.next()
        }

        return ParsedDashManifest(
            videoTracks = videoTracks.sortedWith(
                compareByDescending<DashTrackPlan> { maxOf(it.width, it.height) }
                    .thenByDescending { it.bandwidth }
            ),
            audioTracks = audioTracks.sortedByDescending { it.bandwidth }
        )
    }

    private fun buildEffectiveBaseUrl(
        mpdBase: String,
        periodBase: String?,
        adaptBase: String?,
        repBase: String?
    ): String {
        var cur = mpdBase
        if (!periodBase.isNullOrBlank()) cur = resolveUrl(cur, periodBase)
        if (!adaptBase.isNullOrBlank()) cur = resolveUrl(cur, adaptBase)
        if (!repBase.isNullOrBlank()) cur = resolveUrl(cur, repBase)
        return cur
    }

    private val TEMPLATE_TOKEN_REGEX = Regex("\\$(RepresentationID|Number|Time|Bandwidth)(%0\\d+d)?\\$|\\$\\$")

    private fun formatTemplate(
        template: String,
        repId: String,
        bandwidth: Long,
        number: Long,
        time: Long
    ): String {
        return TEMPLATE_TOKEN_REGEX.replace(template) { m ->
            if (m.value == "$$") return@replace "$"
            val key = m.groupValues[1]
            val fmt = m.groupValues[2]
            val numVal: Long? = when (key) {
                "Number" -> number
                "Time" -> time
                "Bandwidth" -> bandwidth
                else -> null
            }
            if (key == "RepresentationID") {
                repId
            } else if (numVal != null) {
                if (fmt.isNotEmpty()) String.format(fmt, numVal) else numVal.toString()
            } else {
                m.value
            }
        }
    }

    private val ISO_DURATION_REGEX =
        Regex("P(?:(\\d+)D)?T?(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+(?:\\.\\d+)?)S)?", RegexOption.IGNORE_CASE)

    private fun parseIsoDurationSeconds(raw: String): Double {
        val m = ISO_DURATION_REGEX.matchEntire(raw.trim()) ?: return 0.0
        val days = m.groupValues[1].toDoubleOrNull() ?: 0.0
        val hours = m.groupValues[2].toDoubleOrNull() ?: 0.0
        val mins = m.groupValues[3].toDoubleOrNull() ?: 0.0
        val secs = m.groupValues[4].toDoubleOrNull() ?: 0.0
        return days * 86400.0 + hours * 3600.0 + mins * 60.0 + secs
    }

    private fun resolveUrl(baseUrl: String, relative: String): String {
        if (relative.startsWith("http://") || relative.startsWith("https://")) {
            return relative
        }
        return try {
            val normalizedBase = if (!baseUrl.endsWith("/") &&
                !baseUrl.substringAfterLast("/").contains(".")
            ) {
                "$baseUrl/"
            } else {
                baseUrl
            }
            URI(normalizedBase).resolve(relative).toString()
        } catch (_: Exception) {
            relative
        }
    }
}

package com.brow.browser.ui

import com.brow.browser.data.DownloadStatus
import com.brow.browser.data.DownloadTask
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

enum class PlaylistSortMode(val label: String) {
    NEWEST("Newest"),
    NAME("Name"),
    LENGTH("Length"),
    SIZE("Size"),
    QUALITY("Quality"),
    ASPECT("Aspect"),
    SIMILARITY("Similarity"),
    RANDOM("Random")
}

data class ResolutionPrevalence(
    val label: String,
    val count: Int,
    val percent: Int
)

data class PlaylistStats(
    val totalCount: Int,
    val completedCount: Int,
    val totalDurationMs: Long,
    val totalSizeBytes: Long,
    val minSizeBytes: Long,
    val maxSizeBytes: Long,
    val resolutions: List<ResolutionPrevalence>
)

data class SortedPlaylistResult(
    val items: List<DownloadTask>,
    val similarityTags: Map<String, String> = emptyMap()
)

fun computePlaylistStats(tasks: List<DownloadTask>): PlaylistStats {
    val completed = tasks.filter { it.status == DownloadStatus.COMPLETED }
    val totalDuration = tasks.sumOf { it.durationMs.coerceAtLeast(0L) }
    val knownSizes = tasks.mapNotNull { it.fileSizeBytes.takeIf { s -> s > 0L } }
    val totalSize = knownSizes.sum()
    val minSize = knownSizes.minOrNull() ?: 0L
    val maxSize = knownSizes.maxOrNull() ?: 0L

    val resLabels = tasks.mapNotNull { resolveTaskQualityLabel(it) }
    val resTotal = resLabels.size.coerceAtLeast(1)
    val prevalence = resLabels
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { parseQualityRank(it.key) })
        .map { (label, count) ->
            ResolutionPrevalence(
                label = label,
                count = count,
                percent = ((count * 100.0) / resTotal).roundToInt().coerceIn(1, 100)
            )
        }

    return PlaylistStats(
        totalCount = tasks.size,
        completedCount = completed.size,
        totalDurationMs = totalDuration,
        totalSizeBytes = totalSize,
        minSizeBytes = minSize,
        maxSizeBytes = maxSize,
        resolutions = prevalence
    )
}

fun resolveTaskQualityLabel(task: DownloadTask): String? {
    if (!task.qualityLabel.isNullOrBlank()) return task.qualityLabel
    val shortSide = if (task.videoWidth > 0 && task.videoHeight > 0) {
        minOf(task.videoWidth, task.videoHeight)
    } else {
        task.videoHeight
    }
    if (shortSide <= 0) return null
    return when {
        shortSide >= 2100 -> "2160p"
        shortSide in 1400..1480 -> "1440p"
        shortSide in 1060..1100 -> "1080p"
        shortSide in 700..740 -> "720p"
        shortSide in 520..560 -> "540p"
        shortSide in 460..500 -> "480p"
        shortSide in 340..380 -> "360p"
        shortSide in 220..260 -> "240p"
        else -> "${shortSide}p"
    }
}

fun parseQualityRank(label: String?): Int {
    if (label.isNullOrBlank()) return 0
    return Regex("(\\d{3,4})").find(label)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
}

fun approxAspectRatioValue(task: DownloadTask): Double {
    if (task.videoWidth <= 0 || task.videoHeight <= 0) return -1.0
    return task.videoWidth.toDouble() / task.videoHeight.toDouble()
}

fun approxAspectRatioLabel(width: Int, height: Int): String? {
    if (width <= 0 || height <= 0) return null
    val r = width.toDouble() / height.toDouble()
    val presets = listOf(
        "9:16" to (9.0 / 16.0),
        "4:5" to (4.0 / 5.0),
        "1:1" to 1.0,
        "4:3" to (4.0 / 3.0),
        "16:9" to (16.0 / 9.0),
        "21:9" to (21.0 / 9.0)
    )
    return presets.minByOrNull { abs(it.second - r) }?.first
}

fun formatBytesCompact(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    if (gb >= 1.0) return String.format("%.2f GB", gb)
    val mb = bytes / (1024.0 * 1024.0)
    if (mb >= 1.0) return String.format("%.1f MB", mb)
    val kb = bytes / 1024.0
    return String.format("%.0f KB", kb)
}

fun sortPlaylistTasks(
    tasks: List<DownloadTask>,
    mode: PlaylistSortMode,
    ascending: Boolean,
    randomSeed: Int
): SortedPlaylistResult {
    if (tasks.size <= 1) return SortedPlaylistResult(tasks)
    return when (mode) {
        PlaylistSortMode.NEWEST -> {
            SortedPlaylistResult(if (ascending) tasks.reversed() else tasks)
        }
        PlaylistSortMode.NAME -> {
            val sorted = tasks.sortedBy { it.title.lowercase() }
            SortedPlaylistResult(if (ascending) sorted else sorted.reversed())
        }
        PlaylistSortMode.LENGTH -> {
            val sorted = tasks.sortedBy { it.durationMs }
            SortedPlaylistResult(if (ascending) sorted else sorted.reversed())
        }
        PlaylistSortMode.SIZE -> {
            val sorted = tasks.sortedBy { it.fileSizeBytes }
            SortedPlaylistResult(if (ascending) sorted else sorted.reversed())
        }
        PlaylistSortMode.QUALITY -> {
            val sorted = tasks.sortedBy {
                parseQualityRank(resolveTaskQualityLabel(it))
            }
            SortedPlaylistResult(if (ascending) sorted else sorted.reversed())
        }
        PlaylistSortMode.ASPECT -> {
            val withRatio = tasks.filter { approxAspectRatioValue(it) > 0.0 }
            val withoutRatio = tasks.filter { approxAspectRatioValue(it) <= 0.0 }
            val sorted = withRatio.sortedWith(
                compareBy<DownloadTask> { approxAspectRatioValue(it) }
                    .thenByDescending { it.durationMs }
            )
            val ordered = (if (ascending) sorted else sorted.reversed()) + withoutRatio
            SortedPlaylistResult(ordered)
        }
        PlaylistSortMode.RANDOM -> {
            SortedPlaylistResult(tasks.shuffled(Random(randomSeed)))
        }
        PlaylistSortMode.SIMILARITY -> {
            sortTasksBySimilarity(tasks)
        }
    }
}

private fun normalizeTitleTokens(raw: String): Set<String> {
    val cleaned = raw.lowercase()
        .substringBeforeLast(".")
        .replace(Regex("(2160|1440|1080|720|540|480|360|240)p"), " ")
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()
    if (cleaned.isBlank()) return emptySet()
    return cleaned.split(" ").filter { it.length >= 2 }.toSet()
}

private fun pairSimilarityScore(a: DownloadTask, b: DownloadTask): Double {
    if (!a.contentFingerprint.isNullOrBlank() && a.contentFingerprint == b.contentFingerprint) {
        return 1.0
    }
    var score = 0.0

    // Duration proximity
    if (a.durationMs > 0L && b.durationMs > 0L) {
        val diffMs = abs(a.durationMs - b.durationMs)
        when {
            diffMs <= 500L -> score += 0.55
            diffMs <= 2000L -> score += 0.42
            diffMs <= 5000L -> score += 0.20
        }
    }

    // File size proximity
    if (a.fileSizeBytes > 0L && b.fileSizeBytes > 0L) {
        val maxS = maxOf(a.fileSizeBytes, b.fileSizeBytes).toDouble()
        val relDiff = abs(a.fileSizeBytes - b.fileSizeBytes) / maxS
        when {
            relDiff <= 0.01 -> score += 0.45
            relDiff <= 0.08 -> score += 0.30
            relDiff <= 0.18 -> score += 0.12
        }
    }

    // Normalized title token overlap
    val ta = normalizeTitleTokens(a.title)
    val tb = normalizeTitleTokens(b.title)
    if (ta.isNotEmpty() && tb.isNotEmpty()) {
        val inter = ta.intersect(tb).size.toDouble()
        val union = ta.union(tb).size.toDouble()
        val jaccard = inter / union
        if (jaccard >= 0.85) {
            score += 0.50
        } else if (jaccard >= 0.5) {
            score += jaccard * 0.45
        }
    }

    // Same approximate aspect ratio bonus
    val arA = approxAspectRatioLabel(a.videoWidth, a.videoHeight)
    val arB = approxAspectRatioLabel(b.videoWidth, b.videoHeight)
    if (arA != null && arA == arB) {
        score += 0.10
    }

    return score.coerceAtMost(1.0)
}

private fun sortTasksBySimilarity(tasks: List<DownloadTask>): SortedPlaylistResult {
    val n = tasks.size
    val parent = IntArray(n) { it }
    fun find(x: Int): Int {
        var cur = x
        while (parent[cur] != cur) {
            parent[cur] = parent[parent[cur]]
            cur = parent[cur]
        }
        return cur
    }
    fun union(a: Int, b: Int) {
        val ra = find(a)
        val rb = find(b)
        if (ra != rb) parent[rb] = ra
    }

    val isExactDup = BooleanArray(n)
    for (i in 0 until n) {
        for (j in i + 1 until n) {
            val s = pairSimilarityScore(tasks[i], tasks[j])
            if (s >= 0.72) {
                union(i, j)
                if (s >= 0.99) {
                    isExactDup[i] = true
                    isExactDup[j] = true
                }
            }
        }
    }

    val groups = (0 until n).groupBy { find(it) }.values.toList()
    val multiGroups = groups.filter { it.size >= 2 }.sortedWith(
        compareByDescending<List<Int>> { grp -> grp.any { isExactDup[it] } }
            .thenByDescending { it.size }
    )
    val singletons = groups.filter { it.size == 1 }.map { tasks[it.first()] }.sortedWith(
        compareBy<DownloadTask> { approxAspectRatioLabel(it.videoWidth, it.videoHeight) ?: "zz" }
            .thenByDescending { it.durationMs }
            .thenByDescending { it.fileSizeBytes }
    )

    val tags = mutableMapOf<String, String>()
    val result = mutableListOf<DownloadTask>()
    var dupGroupIdx = 1
    var simGroupIdx = 1

    multiGroups.forEach { indices ->
        val exact = indices.any { isExactDup[it] }
        val tag = if (exact) "Duplicate #$dupGroupIdx" else "Similar #$simGroupIdx"
        if (exact) dupGroupIdx++ else simGroupIdx++
        indices.map { tasks[it] }
            .sortedByDescending { parseQualityRank(resolveTaskQualityLabel(it)) }
            .forEach { task ->
                tags[task.id] = tag
                result.add(task)
            }
    }
    result.addAll(singletons)
    return SortedPlaylistResult(items = result, similarityTags = tags)
}

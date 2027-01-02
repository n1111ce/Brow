package com.brow.browser.ui.components

import com.brow.browser.data.DownloadStatus
import com.brow.browser.data.DownloadTask
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatDisplayUrl(rawUrl: String): String {
    if (rawUrl.isBlank()) return ""
    return rawUrl
        .removePrefix("https://")
        .removePrefix("http://")
        .removePrefix("www.")
        .trimEnd('/')
}

fun formatPlaylistDuration(totalMs: Long): String {
    val totalSec = (totalMs / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return when {
        h > 0 -> "${h}h ${m}m"
        m > 0 -> "${m}m ${s}s"
        else -> "${s}s"
    }
}

/**
 * Hours-aware media playback clock (`0:45`, `12:04`, `1:05:10`).
 */
fun formatClockTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%d:%02d", m, s)
    }
}

fun formatBytesCompact(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
        bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
        bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
        else -> "$bytes B"
    }
}

private val relativeSyncTimeFormat = ThreadLocal.withInitial {
    SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
}

fun formatRelativeSyncTime(epochMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    val diffSec = ((nowMs - epochMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 10L -> "just now"
        diffSec < 60L -> "${diffSec}s ago"
        diffSec < 3600L -> "${diffSec / 60L}m ago"
        diffSec < 86400L -> "${diffSec / 3600L}h ago"
        else -> relativeSyncTimeFormat.get()?.format(Date(epochMs)) ?: ""
    }
}

fun DownloadStatus.isIssue(): Boolean =
    this == DownloadStatus.FAILED || this == DownloadStatus.CORRUPTED || this == DownloadStatus.STOPPED

fun DownloadStatus.isActive(): Boolean =
    this == DownloadStatus.QUEUED || this == DownloadStatus.DOWNLOADING || this == DownloadStatus.MUXING

val DownloadTask.isActiveDownload: Boolean
    get() = status.isActive()

val DownloadTask.isPlayableCompleted: Boolean
    get() = status == DownloadStatus.COMPLETED && !savedUri.isNullOrBlank()

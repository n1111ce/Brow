package com.brow.browser.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "saved_sites",
    indices = [Index(value = ["domain"], unique = true)]
)
data class SavedSiteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val domain: String,
    val displayName: String,
    val homepageUrl: String,
    val iconUrl: String,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "shortcut_lists",
    foreignKeys = [
        ForeignKey(
            entity = SavedSiteEntity::class,
            parentColumns = ["id"],
            childColumns = ["siteId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["siteId"])]
)
data class ShortcutListEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val siteId: Long,
    val name: String,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "saved_links",
    foreignKeys = [
        ForeignKey(
            entity = SavedSiteEntity::class,
            parentColumns = ["id"],
            childColumns = ["siteId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["siteId"]), Index(value = ["url"]), Index(value = ["listId"])]
)
data class SavedLinkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val siteId: Long,
    val title: String,
    val url: String,
    val createdAt: Long = System.currentTimeMillis(),
    val listId: Long? = null,
    val thumbnailUrl: String? = null
)

data class SiteWithLinks(
    val site: SavedSiteEntity,
    val lists: List<ShortcutListEntity> = emptyList(),
    val links: List<SavedLinkEntity> = emptyList()
)

enum class MediaKind {
    HLS, VIDEO, DASH
}

data class DetectedMedia(
    val id: String,
    val url: String,
    val kind: MediaKind,
    val contentType: String = "",
    val sizeBytes: Long = -1L,
    val pageUrl: String = "",
    val headers: Map<String, String> = emptyMap(),
    val qualityLabel: String? = null,
    val thumbnailUrl: String? = null,
    val audioUrl: String? = null,
    val videoSegmentUrls: List<String> = emptyList(),
    val audioSegmentUrls: List<String> = emptyList(),
    val detectedAt: Long = System.currentTimeMillis()
) {
    val fileNameHint: String
        get() {
            val clean = url.substringBefore("?").substringBefore("#")
            val seg = clean.substringAfterLast("/", "")
            return if (seg.length in 3..64) seg else "${kind.name.lowercase()}_video"
        }

    val resolvedQualityLabel: String?
        get() {
            if (!qualityLabel.isNullOrBlank()) return qualityLabel
            val match = QUALITY_URL_REGEX.find(url)
            return match?.groupValues?.getOrNull(1)?.let { "${it}p" }
        }

    companion object {
        private val QUALITY_URL_REGEX =
            Regex("(?:^|[_\\-/.?=])(2160|1440|1080|720|540|480|360|240)p?(?:[_\\-/.?&#]|$)", RegexOption.IGNORE_CASE)
    }
}

enum class DownloadStatus {
    QUEUED, DOWNLOADING, MUXING, COMPLETED, STOPPED, CORRUPTED, FAILED
}

data class DownloadTask(
    val id: String,
    val title: String,
    val url: String,
    val kind: MediaKind,
    val progress: Float = 0f,
    val statusText: String = "Queued",
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val savedLocation: String? = null,
    val savedUri: String? = null,
    val thumbnailUrl: String? = null,
    val qualityLabel: String? = null,
    val playlistName: String? = null,
    val durationMs: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val contentFingerprint: String? = null,
    val hasAudio: Boolean? = null,
    val pageUrl: String? = null,
    val errorReason: String? = null,
    val userCancelled: Boolean = false,
    val sourceMedia: DetectedMedia? = null,
    val variantUrl: String? = null,
    val audioUrl: String? = null,
    val muteInExport: Boolean = false,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val rotationDegrees: Int = 0
) {
    val normalizedRotationDegrees: Int
        get() = normalizeRotationDegrees(rotationDegrees)

    val effectiveVideoWidth: Int
        get() = if (normalizedRotationDegrees == 90 || normalizedRotationDegrees == 270) videoHeight else videoWidth

    val effectiveVideoHeight: Int
        get() = if (normalizedRotationDegrees == 90 || normalizedRotationDegrees == 270) videoWidth else videoHeight

    val hasExportEdits: Boolean
        get() = muteInExport || trimStartMs > 0L || trimEndMs > 0L || normalizedRotationDegrees != 0

    fun effectiveExportDurationMs(knownDurationMs: Long = durationMs): Long {
        if (knownDurationMs <= 0L) return 0L
        val start = trimStartMs.coerceAtLeast(0L)
        val end = trimEndMs.coerceAtLeast(0L)
        return (knownDurationMs - start - end).coerceAtLeast(500L).coerceAtMost(knownDurationMs)
    }

    fun exportMetadataBadgeText(): String? {
        if (!hasExportEdits) return null
        val parts = mutableListOf<String>()
        if (muteInExport) parts.add("Muted")
        val trimParts = mutableListOf<String>()
        if (trimStartMs > 0L) trimParts.add("+${formatTrimSeconds(trimStartMs)}")
        if (trimEndMs > 0L) trimParts.add("-${formatTrimSeconds(trimEndMs)}")
        if (trimParts.isNotEmpty()) {
            parts.add("Trim ${trimParts.joinToString("/")}")
        }
        val rot = normalizedRotationDegrees
        if (rot != 0) parts.add("↻ ${rot}°")
        return parts.joinToString(" · ")
    }

    companion object {
        fun formatTrimSeconds(ms: Long): String {
            val sec = ms.coerceAtLeast(0L) / 1000.0
            return if (sec % 1.0 == 0.0) "${sec.toLong()}s" else String.format(java.util.Locale.US, "%.1fs", sec)
        }

        fun normalizeRotationDegrees(degrees: Int): Int {
            val norm = ((degrees % 360) + 360) % 360
            return when {
                norm in 45..134 -> 90
                norm in 135..224 -> 180
                norm in 225..314 -> 270
                else -> 0
            }
        }

        fun nextClockwiseRotation(degrees: Int): Int = (normalizeRotationDegrees(degrees) + 90) % 360
    }
}

data class PlaylistExportState(
    val playlistName: String,
    val progress: Float = 0f,
    val statusText: String = "",
    val isRunning: Boolean = false,
    val isCompleted: Boolean = false,
    val error: String? = null,
    val outputUri: String? = null
)

data class ArchivedVideoEntry(
    val id: String,
    val title: String,
    val videoUrl: String,
    val pageUrl: String,
    val thumbnailPath: String? = null,
    val thumbnailUrl: String? = null,
    val qualityLabel: String? = null,
    val durationMs: Long = 0L,
    val playlistName: String? = null,
    val archivedAt: Long = System.currentTimeMillis()
)

data class ArchivedPlaylistEntry(
    val id: String,
    val playlistName: String,
    val archivedAt: Long = System.currentTimeMillis(),
    val videos: List<ArchivedVideoEntry>
)

enum class DownloadIssueKind {
    CORRUPTED, STOPPED
}

data class DownloadIssueEvent(
    val tasks: List<DownloadTask>,
    val kind: DownloadIssueKind,
    val message: String
)

data class TabItem(
    val id: String,
    val url: String,
    val initialUrl: String = url,
    val title: String,
    val siteDomain: String,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isPlayingAudio: Boolean = false,
    val loadError: String? = null
)

enum class VpnStatus {
    DISCONNECTED,
    REGISTERING,
    CONNECTING,
    CONNECTED,
    ERROR
}

data class VpnUiState(
    val status: VpnStatus = VpnStatus.DISCONNECTED,
    val killSwitchEnabled: Boolean = true,
    val statusMessage: String = "Disconnected",
    val endpoint: String = "engage.cloudflareclient.com:2408",
    val isCustomConfig: Boolean = false,
    val isExternalVpn: Boolean = false,
    val exitIp: String? = null,
    val exitCountry: String? = null,
    val exitColo: String? = null,
    val warpActive: Boolean = false,
    val connectProgress: Float? = null,
    val elapsedSeconds: Int = 0
)

data class UpdateInfo(
    val latestVersionName: String,
    val latestVersionCode: Int,
    val apkDownloadUrl: String,
    val releaseNotes: String,
    val isUpdateAvailable: Boolean,
    val apkSha256: String? = null,
    val apkSizeBytes: Long = -1L,
    val deltaFromVersionCode: Int = -1,
    val deltaDownloadUrl: String? = null,
    val deltaSizeBytes: Long = -1L
)

data class AddonUiState(
    val id: String,
    val name: String,
    val isInstalled: Boolean = false,
    val isEnabled: Boolean = false,
    val isBusy: Boolean = false,
    val statusText: String = "Tap to install & enable"
)

data class LinkContextMenuData(
    val linkUrl: String?,
    val srcUrl: String?,
    val title: String?,
    val isBlankPageMenu: Boolean = false
)

data class BlockedPopupEvent(
    val popupUrl: String,
    val popupDomain: String,
    val sourceDomain: String
)

data class DirectDownloadEvent(
    val media: DetectedMedia?,
    val title: String,
    val notFound: Boolean = false,
    val durationMs: Long = 0L
)

data class PopupVideoState(
    val id: String,
    val url: String,
    val kind: MediaKind,
    val title: String,
    val pageUrl: String,
    val headers: Map<String, String> = emptyMap(),
    val startPositionMs: Long = 0L,
    val notFound: Boolean = false,
    val startExpanded: Boolean = false
)

data class VideoCompatGateEvent(
    val pageUrl: String,
    val domain: String,
    val reason: String
)


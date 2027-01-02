package com.brow.browser.ui.downloader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.brow.browser.data.DetectedMedia
import com.brow.browser.data.MediaKind
import com.brow.browser.download.HlsVariant
import com.brow.browser.ui.components.BrowBadge
import com.brow.browser.ui.components.BrowEmptyCard
import com.brow.browser.ui.components.BrowPrimaryButton
import com.brow.browser.ui.components.BrowSecondaryButton
import com.brow.browser.ui.components.MediaThumbnail
import com.brow.browser.ui.components.formatDisplayUrl
import com.brow.browser.ui.theme.AccentCyan
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.BrowRadius
import com.brow.browser.ui.theme.PillShape
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.SurfaceHover
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary
import com.brow.browser.ui.theme.TextTertiary

@Composable
fun DetectedMediaTab(
    detectedMedia: List<DetectedMedia>,
    hlsVariantsMap: Map<String, List<HlsVariant>>,
    onInspectHls: (DetectedMedia) -> Unit,
    onDownloadDirect: (DetectedMedia) -> Unit,
    onDownloadHls: (DetectedMedia, variantUrl: String, label: String) -> Unit,
    onAddToPlaylist: (DetectedMedia) -> Unit,
    modifier: Modifier = Modifier
) {
    if (detectedMedia.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            BrowEmptyCard(
                icon = Icons.Default.VideoFile,
                title = "No videos detected on this page",
                subtitle = "Start playing a video for 1 second and Brow will automatically capture its highest quality streams here."
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        items(detectedMedia, key = { it.id }) { media ->
            DetectedMediaCard(
                media = media,
                variants = hlsVariantsMap[media.id].orEmpty(),
                onInspectHls = { onInspectHls(media) },
                onDownloadDirect = { onDownloadDirect(media) },
                onDownloadHls = { url, label -> onDownloadHls(media, url, label) },
                onAddToPlaylist = { onAddToPlaylist(media) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetectedMediaCard(
    media: DetectedMedia,
    variants: List<HlsVariant>,
    onInspectHls: () -> Unit,
    onDownloadDirect: () -> Unit,
    onDownloadHls: (variantUrl: String, label: String) -> Unit,
    onAddToPlaylist: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(BrowRadius.lg),
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, SurfaceBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MediaThumbnail(
                    savedUri = null,
                    fallbackPosterUrl = media.thumbnailUrl,
                    cornerRadius = BrowRadius.sm,
                    modifier = Modifier.size(width = 76.dp, height = 48.dp)
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = media.fileNameHint,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = formatDisplayUrl(media.url),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        media.resolvedQualityLabel?.let { q ->
                            BrowBadge(
                                text = q,
                                containerColor = AccentPrimary.copy(alpha = 0.16f),
                                contentColor = AccentPrimary
                            )
                        }
                        if (media.kind == MediaKind.HLS && variants.isNotEmpty()) {
                            BrowBadge(
                                text = "${variants.size} qualities",
                                containerColor = AccentCyan.copy(alpha = 0.14f),
                                contentColor = AccentCyan
                            )
                        }
                    }
                }
            }

            // Compact FlowRow of HLS qualities so "Add to Collection" is never pushed off-screen
            if (media.kind == MediaKind.HLS && variants.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    variants.forEach { variant ->
                        val label = variant.shortQuality ?: variant.resolution ?: variant.label
                        Row(
                            modifier = Modifier
                                .clip(PillShape)
                                .background(SurfaceHover)
                                .border(1.dp, SurfaceBorder, PillShape)
                                .clickable { onDownloadHls(variant.url, label) }
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                tint = AccentPrimary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }

            // Primary actions: 1-tap Add to Collection + Save Video (stays on tab so collecting multiple clips is effortless)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BrowPrimaryButton(
                    text = "Add to Collection",
                    icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                    onClick = onAddToPlaylist,
                    modifier = Modifier.weight(1.25f)
                )
                if (media.kind == MediaKind.HLS && variants.isEmpty()) {
                    BrowSecondaryButton(
                        text = "Qualities",
                        icon = Icons.Default.Refresh,
                        onClick = onInspectHls,
                        modifier = Modifier.weight(0.9f)
                    )
                } else {
                    BrowSecondaryButton(
                        text = "Save",
                        icon = Icons.Default.Download,
                        onClick = {
                            if (media.kind == MediaKind.HLS && variants.isNotEmpty()) {
                                val best = variants.first()
                                onDownloadHls(best.url, best.shortQuality ?: best.resolution ?: best.label)
                            } else {
                                onDownloadDirect()
                            }
                        },
                        modifier = Modifier.weight(0.85f)
                    )
                }
            }
        }
    }
}

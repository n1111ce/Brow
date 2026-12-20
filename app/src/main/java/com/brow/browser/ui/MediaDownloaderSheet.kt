package com.brow.browser.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brow.browser.data.DetectedMedia
import com.brow.browser.data.DownloadStatus
import com.brow.browser.data.DownloadTask
import com.brow.browser.data.MediaKind
import com.brow.browser.download.HlsVariant
import com.brow.browser.ui.theme.AccentCyan
import com.brow.browser.ui.theme.AccentGreen
import com.brow.browser.ui.theme.AccentOrange
import com.brow.browser.ui.theme.AccentRed
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.SurfaceSlate
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaDownloaderSheet(
    detectedMedia: List<DetectedMedia>,
    hlsVariantsMap: Map<String, List<HlsVariant>>,
    downloads: List<DownloadTask>,
    onInspectHls: (DetectedMedia) -> Unit,
    onDownloadDirect: (DetectedMedia) -> Unit,
    onDownloadHls: (DetectedMedia, variantUrl: String, label: String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SurfaceSlate
    ) {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp)
        ) {
            item {
                Text(
                    text = "Video & HLS Downloader",
                    color = TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Detected streams on this page (saved to Movies/Brow)",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }

            if (detectedMedia.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.Movie, contentDescription = null, tint = TextSecondary)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "No videos detected yet on this page.\nPress play on a video so Brow can sniff the stream.",
                                color = TextSecondary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            } else {
                items(detectedMedia, key = { it.id }) { media ->
                    val badgeColor = when (media.kind) {
                        MediaKind.HLS -> AccentOrange
                        MediaKind.VIDEO -> AccentCyan
                        MediaKind.DASH -> AccentGreen
                    }
                    val variants = hlsVariantsMap[media.id]

                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(badgeColor.copy(alpha = 0.2f))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = media.kind.name,
                                        color = badgeColor,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = media.fileNameHint,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = media.url,
                                color = TextSecondary,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            if (media.kind == MediaKind.HLS) {
                                if (variants == null) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilledTonalButton(
                                            onClick = { onInspectHls(media) },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Pick Quality")
                                        }
                                        Button(
                                            onClick = { onDownloadHls(media, media.url, "") },
                                            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Best HLS")
                                        }
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        variants.forEach { v ->
                                            Button(
                                                onClick = { onDownloadHls(media, v.url, v.resolution ?: "hls") },
                                                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Download ${v.label}")
                                            }
                                        }
                                    }
                                }
                            } else {
                                Button(
                                    onClick = { onDownloadDirect(media) },
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentCyan),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Download Video")
                                }
                            }
                        }
                    }
                }
            }

            if (downloads.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    HorizontalDivider(color = SurfaceElevated)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Downloads (${downloads.size})",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }

                items(downloads, key = { it.id }) { task ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = task.title,
                                color = TextPrimary,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            val statusColor = when (task.status) {
                                DownloadStatus.COMPLETED -> AccentGreen
                                DownloadStatus.FAILED -> AccentRed
                                else -> AccentCyan
                            }
                            Text(
                                text = task.statusText,
                                color = statusColor,
                                fontSize = 12.sp
                            )
                            if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.MUXING) {
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { task.progress },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = AccentOrange
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

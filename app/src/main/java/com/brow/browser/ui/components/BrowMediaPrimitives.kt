package com.brow.browser.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.brow.browser.data.TabItem
import com.brow.browser.data.VpnStatus
import com.brow.browser.data.VpnUiState
import com.brow.browser.ui.theme.AccentGold
import com.brow.browser.ui.theme.AccentGreen
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.AccentRed
import com.brow.browser.ui.theme.BrowRadius
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.SurfaceHover
import com.brow.browser.ui.theme.SurfaceSlate
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary
import com.brow.browser.ui.theme.TextTertiary

/**
 * Privacy-first site favicon: loads a local/provided favicon URL when present,
 * and gracefully falls back to a crisp deterministic monogram without leaking
 * browsed domains to third-party favicon APIs.
 */
@Composable
fun SiteFavicon(
    label: String,
    iconUrl: String? = null,
    size: Dp = 32.dp,
    cornerRadius: Dp = BrowRadius.sm,
    modifier: Modifier = Modifier
) {
    val cleanInitial = remember(label) {
        label.removePrefix("www.")
            .trim()
            .firstOrNull { it.isLetterOrDigit() }
            ?.uppercaseChar()
            ?.toString()
            ?: "B"
    }
    var imageFailed by remember(iconUrl) { mutableStateOf(false) }
    val showRemote = !iconUrl.isNullOrBlank() && !imageFailed

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(SurfaceHover)
            .border(1.dp, SurfaceBorder, RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = cleanInitial,
            style = MaterialTheme.typography.titleSmall,
            color = TextPrimary,
            fontWeight = FontWeight.Bold
        )
        if (showRemote) {
            AsyncImage(
                model = iconUrl,
                contentDescription = label,
                contentScale = ContentScale.Crop,
                onError = { imageFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Unified open-tab row card shared by TabsSheet and ShortcutSliderSheet.
 * Properly clips ripples to RoundedCornerShape and keeps comfortable close hit targets.
 */
@Composable
fun TabRowCard(
    tab: TabItem,
    isActive: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    showFavicon: Boolean = false,
    faviconUrl: String? = null
) {
    val shape = RoundedCornerShape(BrowRadius.md)
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onSelect),
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) SurfaceHover else SurfaceElevated
        ),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                isActive -> AccentPrimary.copy(alpha = 0.7f)
                tab.isPlayingAudio -> AccentGreen.copy(alpha = 0.45f)
                else -> SurfaceBorder
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showFavicon) {
                SiteFavicon(
                    label = tab.siteDomain.ifBlank { tab.title },
                    iconUrl = faviconUrl,
                    size = 28.dp,
                    cornerRadius = 7.dp
                )
                Spacer(Modifier.width(10.dp))
            } else {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                tab.isPlayingAudio -> AccentGreen
                                isActive -> AccentPrimary
                                else -> SurfaceBorder
                            }
                        )
                )
                Spacer(Modifier.width(10.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = tab.title.ifBlank { tab.siteDomain.ifBlank { "New Tab" } },
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (tab.isPlayingAudio) {
                        BrowBadge(
                            text = "Playing",
                            containerColor = AccentGreen.copy(alpha = 0.16f),
                            contentColor = AccentGreen,
                            leadingIcon = Icons.AutoMirrored.Filled.VolumeUp
                        )
                    } else if (isActive) {
                        BrowBadge(
                            text = "Active",
                            containerColor = AccentPrimary.copy(alpha = 0.16f),
                            contentColor = AccentPrimary
                        )
                    }
                }
                Text(
                    text = formatDisplayUrl(tab.url).ifBlank { tab.siteDomain },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(SurfaceSlate),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close tab",
                        tint = TextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

/**
 * Single source of truth for VPN visual status across Top Bar, Dashboard, Settings, and Gates.
 */
object VpnStatusVisuals {
    fun isBusy(status: VpnStatus): Boolean =
        status == VpnStatus.REGISTERING || status == VpnStatus.CONNECTING

    fun accentColor(status: VpnStatus): Color = when (status) {
        VpnStatus.CONNECTED -> AccentGreen
        VpnStatus.CONNECTING, VpnStatus.REGISTERING -> AccentGold
        VpnStatus.ERROR -> AccentRed
        VpnStatus.DISCONNECTED -> TextSecondary
    }

    fun shortLabel(state: VpnUiState): String = when (state.status) {
        VpnStatus.CONNECTED -> if (state.isExternalVpn) "System VPN" else "Protected"
        VpnStatus.REGISTERING -> "Setting up"
        VpnStatus.CONNECTING -> "Connecting"
        VpnStatus.ERROR -> "Retry VPN"
        VpnStatus.DISCONNECTED -> "VPN Off"
    }
}

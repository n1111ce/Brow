package com.brow.browser.ui.browser

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPasteGo
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brow.browser.data.TabItem
import com.brow.browser.data.VpnUiState
import com.brow.browser.ui.components.BrowDivider
import com.brow.browser.ui.components.BrowToolbarIcon
import com.brow.browser.ui.components.VpnStatusVisuals
import com.brow.browser.ui.components.formatDisplayUrl
import com.brow.browser.ui.theme.AccentGold
import com.brow.browser.ui.theme.AccentGreen
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.BgObsidian
import com.brow.browser.ui.theme.BrowRadius
import com.brow.browser.ui.theme.PillShape
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.SurfaceHover
import com.brow.browser.ui.theme.SurfaceSlate
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary
import com.brow.browser.ui.theme.TextTertiary

/**
 * Flagship seamless Browser Top Chrome:
 * - Extends SurfaceSlate behind the system status bar (no dark seam!)
 * - Clean, unobstructed address capsule with generous URL width
 * - Auto-selects all text when entering URL edit mode (TextFieldValue) + dedicated quick-action bar underneath
 *   (Copy · Share · Paste & Go) so the URL input keeps 100% full screen width
 * - Switches Reload <-> Stop icon live during page load
 * - 1-tap access to Save Star, Studio, Media/Downloads (with live badge), Tabs counter, Shortcuts, and Settings
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BrowserTopBar(
    showDashboard: Boolean,
    activeTab: TabItem?,
    tabsCount: Int,
    vpnState: VpnUiState,
    isCurrentPageSaved: Boolean,
    detectedMediaCount: Int,
    activeDownloadCount: Int,
    isEditingUrl: Boolean,
    onStartEditingUrl: () -> Unit,
    onCancelEditingUrl: () -> Unit,
    onSubmitUrl: (String) -> Unit,
    onCopyCurrentUrl: () -> Unit,
    onShareCurrentUrl: () -> Unit,
    onPasteAndGo: () -> Unit,
    onReloadOrStop: () -> Unit,
    onToggleSaveCurrentPage: () -> Unit,
    onOpenStudio: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenDashboard: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val vpnColor = VpnStatusVisuals.accentColor(vpnState.status)
    val focusRequester = remember { FocusRequester() }
    var urlFieldValue by remember { mutableStateOf(TextFieldValue("")) }

    LaunchedEffect(isEditingUrl) {
        if (isEditingUrl) {
            val seed = if (showDashboard) "" else activeTab?.url.orEmpty()
            urlFieldValue = TextFieldValue(text = seed, selection = TextRange(0, seed.length))
            runCatching { focusRequester.requestFocus() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceSlate)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (isEditingUrl) {
                BrowToolbarIcon(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Cancel",
                    tint = TextPrimary,
                    size = 36.dp,
                    onClick = onCancelEditingUrl
                )
            }

            // Address Bar Capsule
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(PillShape)
                    .background(SurfaceElevated)
                    .border(
                        width = 1.dp,
                        color = if (isEditingUrl) AccentPrimary.copy(alpha = 0.75f) else SurfaceBorder,
                        shape = PillShape
                    )
                    .then(
                        if (!isEditingUrl) {
                            Modifier.clickable(onClick = onStartEditingUrl)
                        } else Modifier
                    )
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                // VPN shield dot/icon inside capsule
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(vpnColor.copy(alpha = 0.14f))
                        .clickable(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = "VPN & Privacy",
                        tint = vpnColor,
                        modifier = Modifier.size(14.dp)
                    )
                }

                if (isEditingUrl) {
                    BasicTextField(
                        value = urlFieldValue,
                        onValueChange = { urlFieldValue = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                        cursorBrush = SolidColor(AccentPrimary),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go
                        ),
                        keyboardActions = KeyboardActions(
                            onGo = {
                                val target = urlFieldValue.text.trim()
                                onCancelEditingUrl()
                                if (target.isNotEmpty()) onSubmitUrl(target)
                            }
                        ),
                        decorationBox = { inner ->
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (urlFieldValue.text.isEmpty()) {
                                    Text(
                                        text = "Search or enter website URL",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextTertiary,
                                        maxLines = 1
                                    )
                                }
                                inner()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                    )

                    if (urlFieldValue.text.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(SurfaceHover)
                                .clickable { urlFieldValue = TextFieldValue("") },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear URL",
                                tint = TextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                } else {
                    val displayText = if (showDashboard || activeTab == null || activeTab.url.isBlank()) {
                        "Search or enter URL"
                    } else {
                        formatDisplayUrl(activeTab.url)
                    }
                    Text(
                        text = displayText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (showDashboard || activeTab?.url.isNullOrBlank()) TextTertiary else TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (!showDashboard && activeTab != null) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onReloadOrStop),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (activeTab.isLoading) Icons.Default.Close else Icons.Default.Refresh,
                                contentDescription = if (activeTab.isLoading) "Stop loading" else "Reload",
                                tint = TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Outer Chrome Actions (hidden while editing URL so input gets 100% full width)
            if (!isEditingUrl) {
                if (!showDashboard && activeTab != null) {
                    BrowToolbarIcon(
                        icon = if (isCurrentPageSaved) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (isCurrentPageSaved) "Saved" else "Save link",
                        tint = if (isCurrentPageSaved) AccentGold else TextSecondary,
                        size = 34.dp,
                        iconSize = 19.dp,
                        onClick = onToggleSaveCurrentPage
                    )
                }

                // 1-tap Video Studio
                BrowToolbarIcon(
                    icon = Icons.Default.MovieCreation,
                    contentDescription = "Video Studio",
                    tint = TextPrimary,
                    size = 34.dp,
                    iconSize = 18.dp,
                    onClick = onOpenStudio
                )

                // Downloads & Detected Streams button with high-signal live dot/count
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .combinedClickable(
                            onClick = onOpenDownloads,
                            onLongClick = onOpenStudio
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val hasAlert = detectedMediaCount > 0 || activeDownloadCount > 0
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "Media & Downloads",
                        tint = when {
                            activeDownloadCount > 0 -> AccentGreen
                            detectedMediaCount > 0 -> AccentPrimary
                            else -> TextSecondary
                        },
                        modifier = Modifier.size(19.dp)
                    )
                    if (hasAlert) {
                        val badgeCount = if (activeDownloadCount > 0) activeDownloadCount else detectedMediaCount
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 2.dp, end = 2.dp)
                                .clip(CircleShape)
                                .background(if (activeDownloadCount > 0) AccentGreen else AccentPrimary)
                                .padding(horizontal = 4.dp, vertical = 0.5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = badgeCount.coerceAtMost(9).toString(),
                                color = BgObsidian,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Compact Tabs Counter Pill
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenTabs),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .border(1.5.dp, TextSecondary, RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (tabsCount > 99) "∞" else tabsCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (!showDashboard) {
                    BrowToolbarIcon(
                        icon = Icons.Default.GridView,
                        contentDescription = "Shortcuts Dashboard",
                        tint = TextSecondary,
                        size = 34.dp,
                        iconSize = 18.dp,
                        onClick = onOpenDashboard
                    )
                }

                BrowToolbarIcon(
                    icon = Icons.Default.Tune,
                    contentDescription = "Settings",
                    tint = TextSecondary,
                    size = 34.dp,
                    iconSize = 19.dp,
                    onClick = onOpenSettings
                )
            }
        }

        // Clean URL-editing quick-action strip underneath (keeps address bar 100% wide!)
        AnimatedVisibility(
            visible = isEditingUrl,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UrlQuickActionChip(
                    icon = Icons.Default.ContentPasteGo,
                    label = "Paste & Go",
                    onClick = {
                        onCancelEditingUrl()
                        onPasteAndGo()
                    },
                    modifier = Modifier.weight(1.2f)
                )
                if (!showDashboard && !activeTab?.url.isNullOrBlank()) {
                    UrlQuickActionChip(
                        icon = Icons.Default.ContentCopy,
                        label = "Copy",
                        onClick = {
                            onCopyCurrentUrl()
                            onCancelEditingUrl()
                        },
                        modifier = Modifier.weight(0.9f)
                    )
                    UrlQuickActionChip(
                        icon = Icons.Default.Share,
                        label = "Share",
                        onClick = {
                            onShareCurrentUrl()
                            onCancelEditingUrl()
                        },
                        modifier = Modifier.weight(0.9f)
                    )
                }
            }
        }

        // Smooth page-load progress hairline
        if (!showDashboard && activeTab != null && activeTab.isLoading && activeTab.progress in 1..99) {
            LinearProgressIndicator(
                progress = { (activeTab.progress / 100f).coerceIn(0.05f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = AccentPrimary,
                trackColor = SurfaceSlate
            )
        } else {
            BrowDivider()
        }
    }
}

@Composable
private fun UrlQuickActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(BrowRadius.sm))
            .background(SurfaceElevated)
            .border(1.dp, SurfaceBorder, RoundedCornerShape(BrowRadius.sm))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = AccentPrimary, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary,
            maxLines = 1
        )
    }
}

package com.brow.browser.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brow.browser.BuildConfig
import com.brow.browser.data.AddonUiState
import com.brow.browser.data.BlockedPopupEvent
import com.brow.browser.data.UpdateInfo
import com.brow.browser.data.VpnStatus
import com.brow.browser.data.VpnUiState
import com.brow.browser.safebrowsing.PairedBtDevice
import com.brow.browser.safebrowsing.SafeBrowsingState
import com.brow.browser.ui.theme.AccentGold
import com.brow.browser.ui.theme.AccentGreen
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.AccentRed
import com.brow.browser.ui.theme.BgObsidian
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.SurfaceHover
import com.brow.browser.ui.theme.SurfaceSlate
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary
import com.brow.browser.ui.theme.TextTertiary

@Composable
private fun browSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = BgObsidian,
    checkedTrackColor = TextPrimary,
    checkedBorderColor = TextPrimary,
    uncheckedThumbColor = TextSecondary,
    uncheckedTrackColor = SurfaceSlate,
    uncheckedBorderColor = SurfaceBorder
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    vpnState: VpnUiState,
    safeBrowsingState: SafeBrowsingState,
    adBlockEnabled: Boolean,
    adBlockedCount: Int,
    ublockState: AddonUiState,
    adguardState: AddonUiState,
    blockPopups: Boolean,
    allowBackgroundVideo: Boolean,
    disableInfiniteScroll: Boolean,
    desktopMode: Boolean,
    learnedAdDomains: Set<String>,
    allowedPopupOrigins: Set<String>,
    blockedPopups: List<BlockedPopupEvent>,
    desktopSiteDomains: Set<String>,
    updateInfo: UpdateInfo?,
    otaProgress: Float?,
    otaStatusMessage: String?,
    onConnectVpn: () -> Unit,
    onDisconnectVpn: () -> Unit,
    onToggleKillSwitch: (Boolean) -> Unit,
    onToggleSafeBrowsing: (Boolean) -> Unit,
    onSelectBluetoothDevice: (PairedBtDevice) -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onToggleAdBlock: (Boolean) -> Unit,
    onToggleUblock: (Boolean) -> Unit,
    onToggleAdguard: (Boolean) -> Unit,
    onToggleBlockPopups: (Boolean) -> Unit,
    onToggleAllowBackgroundVideo: (Boolean) -> Unit,
    onToggleDisableInfiniteScroll: (Boolean) -> Unit,
    onToggleDesktopMode: (Boolean) -> Unit,
    onRemoveLearnedAdDomain: (String) -> Unit,
    onClearLearnedAdDomains: () -> Unit,
    onRemoveAllowedPopupOrigin: (String) -> Unit,
    onClearAllowedPopupOrigins: () -> Unit,
    onAllowBlockedPopup: (BlockedPopupEvent) -> Unit,
    onRemoveBlockedPopup: (BlockedPopupEvent) -> Unit,
    onClearBlockedPopups: () -> Unit,
    onRemoveDesktopSiteDomain: (String) -> Unit,
    onClearDesktopSiteDomains: () -> Unit,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: () -> Unit,
    onDebugSite: () -> Unit,
    onDismiss: () -> Unit
) {
    var showBtPickerDialog by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceSlate
    ) {
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 30.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item(key = "header") {
                Column(modifier = Modifier.padding(bottom = 2.dp)) {
                    Text(
                        text = "Settings",
                        color = TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.3).sp
                    )
                    Text(
                        text = "Privacy, playback & updates",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            // 1. Private Connection (Cloudflare WARP)
            item(key = "vpn") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                    border = BorderStroke(1.dp, SurfaceBorder),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        val isVpnBusy = vpnState.status == VpnStatus.CONNECTING || vpnState.status == VpnStatus.REGISTERING
                        val isVpnOn = vpnState.status == VpnStatus.CONNECTED || isVpnBusy
                        val statusColor = when (vpnState.status) {
                            VpnStatus.CONNECTED -> AccentGreen
                            VpnStatus.ERROR -> AccentRed
                            VpnStatus.DISCONNECTED -> TextTertiary
                            else -> AccentGold
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(statusColor)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        "Private Connection",
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (isVpnBusy) {
                                        "${vpnState.statusMessage}  ·  ${vpnState.elapsedSeconds}s"
                                    } else {
                                        vpnState.statusMessage
                                    },
                                    color = if (vpnState.status == VpnStatus.DISCONNECTED) TextSecondary else statusColor,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Switch(
                                checked = isVpnOn,
                                onCheckedChange = { enable ->
                                    if (enable) onConnectVpn() else onDisconnectVpn()
                                },
                                colors = browSwitchColors()
                            )
                        }

                        if (isVpnBusy) {
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { (vpnState.connectProgress ?: 0.1f).coerceIn(0.05f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.5.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = AccentGold,
                                trackColor = SurfaceBorder
                            )
                        }

                        if (vpnState.status == VpnStatus.CONNECTED && vpnState.exitIp != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "${vpnState.exitCountry ?: "Encrypted"} (${vpnState.exitColo ?: "CF"})  ·  ${vpnState.exitIp}",
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                        }

                        HorizontalDivider(
                            color = SurfaceBorder,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Kill Switch", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    "Pause browsing whenever Private Connection is off",
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Switch(
                                checked = vpnState.killSwitchEnabled,
                                onCheckedChange = onToggleKillSwitch,
                                colors = browSwitchColors()
                            )
                        }
                    }
                }
            }

            // 2. Safe Browsing (Trusted Bluetooth Device)
            item(key = "safe_browsing") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                    border = BorderStroke(1.dp, SurfaceBorder),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Safe Browsing",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    "Lock screen and pause media when your trusted Bluetooth device disconnects",
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Switch(
                                checked = safeBrowsingState.enabled,
                                onCheckedChange = { enable ->
                                    if (enable && !safeBrowsingState.hasBluetoothPermission) {
                                        onRequestBluetoothPermission()
                                    }
                                    onToggleSafeBrowsing(enable)
                                },
                                colors = browSwitchColors()
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        val deviceLabel = safeBrowsingState.targetDeviceName
                        val statusText = when {
                            !safeBrowsingState.hasBluetoothPermission -> "Bluetooth permission required"
                            deviceLabel.isNullOrBlank() -> "No trusted device selected"
                            safeBrowsingState.isTargetConnected -> "$deviceLabel  ·  Active audio output"
                            safeBrowsingState.isTargetLinkPresentButNotAudioOutput -> "$deviceLabel  ·  Audio routed to another device"
                            else -> "$deviceLabel  ·  Disconnected"
                        }
                        val statusColor = when {
                            !safeBrowsingState.hasBluetoothPermission -> AccentGold
                            deviceLabel.isNullOrBlank() -> TextTertiary
                            safeBrowsingState.isTargetConnected -> AccentGreen
                            safeBrowsingState.isTargetLinkPresentButNotAudioOutput -> AccentGold
                            else -> AccentRed
                        }
                        Text(text = statusText, color = statusColor, fontSize = 12.sp, fontWeight = FontWeight.Medium)

                        Spacer(modifier = Modifier.height(10.dp))

                        FilledTonalButton(
                            onClick = {
                                onRequestBluetoothPermission()
                                showBtPickerDialog = true
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = SurfaceHover,
                                contentColor = TextPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (deviceLabel.isNullOrBlank()) "Select Device" else "Change Device",
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // 3. Content Blocking
            item(key = "adblockers") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                    border = BorderStroke(1.dp, SurfaceBorder),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Content Blocking",
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        )

                        AddonToggleRow(
                            addon = ublockState,
                            onToggle = onToggleUblock
                        )

                        HorizontalDivider(color = SurfaceBorder)

                        AddonToggleRow(
                            addon = adguardState,
                            onToggle = onToggleAdguard
                        )

                        HorizontalDivider(color = SurfaceBorder)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Built-in Shield",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp
                                )
                                Text(
                                    "$adBlockedCount trackers & ads blocked",
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Switch(
                                checked = adBlockEnabled,
                                onCheckedChange = onToggleAdBlock,
                                colors = browSwitchColors()
                            )
                        }

                        HorizontalDivider(color = SurfaceBorder)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Popup Protection",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp
                                )
                                Text(
                                    "Block unwanted redirects into new tabs",
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Switch(
                                checked = blockPopups,
                                onCheckedChange = onToggleBlockPopups,
                                colors = browSwitchColors()
                            )
                        }

                        HorizontalDivider(color = SurfaceBorder)
                        ExpandableBlockedPopupsSection(
                            blockedPopups = blockedPopups,
                            onAllow = onAllowBlockedPopup,
                            onRemove = onRemoveBlockedPopup,
                            onClearAll = onClearBlockedPopups
                        )

                        HorizontalDivider(color = SurfaceBorder)
                        ExpandableDomainListSection(
                            title = "Allowed popup sites",
                            emptyText = "No sites allowed yet",
                            domains = allowedPopupOrigins.sorted(),
                            onRemoveDomain = onRemoveAllowedPopupOrigin,
                            onResetAll = onClearAllowedPopupOrigins
                        )

                        HorizontalDivider(color = SurfaceBorder)
                        ExpandableDomainListSection(
                            title = "Custom blocked domains",
                            emptyText = "No custom blocked domains",
                            domains = learnedAdDomains.sorted(),
                            onRemoveDomain = onRemoveLearnedAdDomain,
                            onResetAll = onClearLearnedAdDomains
                        )
                    }
                }
            }

            // 4. Browsing & Media
            item(key = "browsing_playback") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                    border = BorderStroke(1.dp, SurfaceBorder),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "Browsing & Media",
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Desktop Site (All)",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp
                                )
                                Text(
                                    if (desktopMode) {
                                        "Requesting desktop layouts for all web pages"
                                    } else {
                                        "Request desktop layouts globally (or long-press blank space per site)"
                                    },
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Switch(
                                checked = desktopMode,
                                onCheckedChange = onToggleDesktopMode,
                                colors = browSwitchColors()
                            )
                        }

                        HorizontalDivider(
                            color = SurfaceBorder,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )

                        ExpandableDomainListSection(
                            title = "Remembered desktop sites",
                            emptyText = "Long-press blank space on any page to request desktop version",
                            domains = desktopSiteDomains.sorted(),
                            onRemoveDomain = onRemoveDesktopSiteDomain,
                            onResetAll = onClearDesktopSiteDomains
                        )

                        HorizontalDivider(
                            color = SurfaceBorder,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Background Playback",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp
                                )
                                Text(
                                    if (allowBackgroundVideo) {
                                        "Keep audio and video playing when switching tabs or apps"
                                    } else {
                                        "Pause media automatically when switching tabs or apps"
                                    },
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Switch(
                                checked = allowBackgroundVideo,
                                onCheckedChange = onToggleAllowBackgroundVideo,
                                colors = browSwitchColors()
                            )
                        }

                        HorizontalDivider(
                            color = SurfaceBorder,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Classic Pagination",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp
                                )
                                Text(
                                    "Prefer numbered pages over endless auto-scrolling",
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Switch(
                                checked = disableInfiniteScroll,
                                onCheckedChange = onToggleDisableInfiniteScroll,
                                colors = browSwitchColors()
                            )
                        }
                    }
                }
            }

            // 5. Software Update
            item(key = "ota") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                    border = BorderStroke(1.dp, SurfaceBorder),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Software Update", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                        if (!otaStatusMessage.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(otaStatusMessage, color = TextSecondary, fontSize = 12.sp)
                        }
                        if (otaProgress != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { otaProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.5.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = AccentPrimary,
                                trackColor = SurfaceBorder
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = onCheckUpdates,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = SurfaceHover,
                                    contentColor = TextPrimary
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) { Text("Check for Updates", fontWeight = FontWeight.Medium) }
                            if (updateInfo?.isUpdateAvailable == true) {
                                val isUpdating = otaProgress != null
                                val pct = ((otaProgress ?: 0f) * 100f).toInt().coerceIn(0, 100)
                                Button(
                                    onClick = onInstallUpdate,
                                    enabled = !isUpdating,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = TextPrimary,
                                        contentColor = BgObsidian
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        if (isUpdating) "Downloading $pct%" else "Install ${updateInfo.latestVersionName}",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 6. Diagnostics
            item(key = "debug_site") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                    border = BorderStroke(1.dp, SurfaceBorder),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "Diagnostics",
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Export an anonymized page structure snapshot with all URLs, text, and identifiers removed.",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        FilledTonalButton(
                            onClick = onDebugSite,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = SurfaceHover,
                                contentColor = TextPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Export Anonymized Snapshot", fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }

    if (showBtPickerDialog) {
        AlertDialog(
            onDismissRequest = { showBtPickerDialog = false },
            containerColor = SurfaceSlate,
            title = { Text("Trusted Bluetooth Device", color = TextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                if (!safeBrowsingState.hasBluetoothPermission) {
                    Text(
                        "Allow Bluetooth access first, then tap Select Device again.",
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                } else if (safeBrowsingState.pairedDevices.isEmpty()) {
                    Text(
                        "No paired Bluetooth devices found. Pair your headphones or watch in system Settings first.",
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        safeBrowsingState.pairedDevices.forEach { dev ->
                            val isSelected = dev.address.equals(safeBrowsingState.targetDeviceAddress, ignoreCase = true)
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) SurfaceHover else SurfaceElevated
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) TextPrimary.copy(alpha = 0.45f) else SurfaceBorder
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectBluetoothDevice(dev)
                                        showBtPickerDialog = false
                                    }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = dev.name,
                                        color = TextPrimary,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = dev.address,
                                        color = TextTertiary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBtPickerDialog = false }) { Text("Done", color = TextPrimary) }
            }
        )
    }
}

@Composable
private fun AddonToggleRow(
    addon: AddonUiState,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = addon.name,
                color = TextPrimary,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp
            )
            Text(
                text = addon.statusText,
                color = if (addon.isEnabled) AccentGreen else TextTertiary,
                fontSize = 12.sp
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        if (addon.isBusy) {
            CircularProgressIndicator(
                color = TextPrimary,
                strokeWidth = 2.dp,
                modifier = Modifier.size(22.dp)
            )
        } else {
            Switch(
                checked = addon.isEnabled,
                onCheckedChange = onToggle,
                colors = browSwitchColors()
            )
        }
    }
}

@Composable
private fun ExpandableDomainListSection(
    title: String,
    emptyText: String,
    domains: List<String>,
    onRemoveDomain: (String) -> Unit,
    onResetAll: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = !expanded }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "$title (${domains.size})",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            if (domains.isNotEmpty()) {
                TextButton(
                    onClick = onResetAll,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text("Reset", color = AccentRed, fontSize = 12.sp)
                }
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            ) {
                if (domains.isEmpty()) {
                    Text(
                        text = emptyText,
                        color = TextTertiary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 24.dp, bottom = 4.dp)
                    )
                } else {
                    domains.forEach { domain ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceSlate)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = domain,
                                color = TextPrimary,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onRemoveDomain(domain) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Undo $domain",
                                    tint = AccentRed,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandableBlockedPopupsSection(
    blockedPopups: List<BlockedPopupEvent>,
    onAllow: (BlockedPopupEvent) -> Unit,
    onRemove: (BlockedPopupEvent) -> Unit,
    onClearAll: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = !expanded }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Blocked popups (${blockedPopups.size})",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            if (blockedPopups.isNotEmpty()) {
                TextButton(
                    onClick = onClearAll,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text("Clear", color = AccentRed, fontSize = 12.sp)
                }
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            ) {
                if (blockedPopups.isEmpty()) {
                    Text(
                        text = "No blocked popups recorded",
                        color = TextTertiary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 24.dp, bottom = 4.dp)
                    )
                } else {
                    blockedPopups.forEach { event ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceSlate)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = event.popupDomain.ifBlank { event.popupUrl },
                                    color = TextPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (event.sourceDomain.isNotBlank()) {
                                    Text(
                                        text = "from ${event.sourceDomain}",
                                        color = TextTertiary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            TextButton(
                                onClick = { onAllow(event) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Text("Undo", color = AccentPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            IconButton(
                                onClick = { onRemove(event) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Dismiss",
                                    tint = TextTertiary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

package com.brow.browser.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brow.browser.BuildConfig
import com.brow.browser.data.AddonUiState
import com.brow.browser.data.UpdateInfo
import com.brow.browser.data.VpnStatus
import com.brow.browser.data.VpnUiState
import com.brow.browser.safebrowsing.PairedBtDevice
import com.brow.browser.safebrowsing.SafeBrowsingState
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
    learnedAdDomainsCount: Int,
    allowedPopupOriginsCount: Int,
    updateInfo: UpdateInfo?,
    otaProgress: Float?,
    otaStatusMessage: String?,
    onConnectVpn: () -> Unit,
    onDisconnectVpn: () -> Unit,
    onToggleKillSwitch: (Boolean) -> Unit,
    onSaveCustomWgConfig: (String) -> Unit,
    onResetAutoWarp: () -> Unit,
    onToggleSafeBrowsing: (Boolean) -> Unit,
    onSelectBluetoothDevice: (PairedBtDevice) -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onToggleAdBlock: (Boolean) -> Unit,
    onToggleUblock: (Boolean) -> Unit,
    onToggleAdguard: (Boolean) -> Unit,
    onToggleBlockPopups: (Boolean) -> Unit,
    onToggleAllowBackgroundVideo: (Boolean) -> Unit,
    onToggleDisableInfiniteScroll: (Boolean) -> Unit,
    onClearLearnedAdDomains: () -> Unit,
    onClearAllowedPopupOrigins: () -> Unit,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: () -> Unit,
    onDebugSite: () -> Unit,
    onDismiss: () -> Unit
) {
    var showCustomWgDialog by remember { mutableStateOf(false) }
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
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 28.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item(key = "header") {
                Text(
                    text = "Brow Control Center",
                    color = TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // 1. Built-in Cloudflare WARP VPN Section
            item(key = "vpn") {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Cloudflare WARP VPN", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    val isVpnBusy = vpnState.status == VpnStatus.CONNECTING || vpnState.status == VpnStatus.REGISTERING
                    val statusColor = when (vpnState.status) {
                        VpnStatus.CONNECTED -> AccentGreen
                        VpnStatus.ERROR -> AccentRed
                        VpnStatus.DISCONNECTED -> TextSecondary
                        else -> AccentOrange
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = vpnState.statusMessage,
                            color = statusColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        if (isVpnBusy) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${vpnState.elapsedSeconds}s",
                                color = AccentOrange,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (isVpnBusy) {
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { (vpnState.connectProgress ?: 0.1f).coerceIn(0.05f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)),
                            color = AccentOrange,
                            trackColor = SurfaceSlate
                        )
                    }
                    if (vpnState.status == VpnStatus.CONNECTED && vpnState.exitIp != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Location: ${vpnState.exitCountry ?: "Unknown"} (${vpnState.exitColo ?: "CF"})  •  IP: ${vpnState.exitIp}" +
                                if (vpnState.warpActive) "  •  WARP Verified" else "",
                            color = AccentCyan,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (vpnState.status == VpnStatus.CONNECTED) {
                            Button(
                                onClick = onDisconnectVpn,
                                colors = ButtonDefaults.buttonColors(containerColor = AccentRed),
                                modifier = Modifier.weight(1f)
                            ) { Text("Disconnect") }
                        } else if (isVpnBusy) {
                            Button(
                                onClick = onDisconnectVpn,
                                colors = ButtonDefaults.buttonColors(containerColor = AccentRed),
                                modifier = Modifier.weight(1f)
                            ) { Text("Cancel (${vpnState.elapsedSeconds}s)") }
                        } else {
                            Button(
                                onClick = onConnectVpn,
                                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                                modifier = Modifier.weight(1f)
                            ) { Text("Connect WARP") }
                        }
                        FilledTonalButton(
                            onClick = { showCustomWgDialog = true },
                            modifier = Modifier.weight(1f)
                        ) { Text("Custom WG") }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Strict Kill Switch", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text(
                                "Block all web pages if WARP VPN is not connected",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = vpnState.killSwitchEnabled,
                            onCheckedChange = onToggleKillSwitch
                        )
                    }

                    if (vpnState.isCustomConfig) {
                        TextButton(onClick = onResetAutoWarp) {
                            Text("Reset to Auto Cloudflare WARP", color = AccentCyan, fontSize = 12.sp)
                        }
                    }
                }
            }
            }

            // 2. Safe Browsing (Bluetooth Device Lock)
            item(key = "safe_browsing") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Safe Browsing (Bluetooth Lock)",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    "Only view browser & play audio/video when your chosen Bluetooth device is connected",
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = safeBrowsingState.enabled,
                                onCheckedChange = { enable ->
                                    if (enable && !safeBrowsingState.hasBluetoothPermission) {
                                        onRequestBluetoothPermission()
                                    }
                                    onToggleSafeBrowsing(enable)
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        val deviceLabel = safeBrowsingState.targetDeviceName
                        val statusText = when {
                            !safeBrowsingState.hasBluetoothPermission -> "Bluetooth permission required"
                            deviceLabel.isNullOrBlank() -> "No Bluetooth device selected"
                            safeBrowsingState.isTargetConnected -> "$deviceLabel • Connected"
                            else -> "$deviceLabel • Disconnected"
                        }
                        val statusColor = when {
                            !safeBrowsingState.hasBluetoothPermission -> AccentOrange
                            deviceLabel.isNullOrBlank() -> TextSecondary
                            safeBrowsingState.isTargetConnected -> AccentGreen
                            else -> AccentRed
                        }
                        Text(text = statusText, color = statusColor, fontSize = 12.sp, fontWeight = FontWeight.Medium)

                        Spacer(modifier = Modifier.height(8.dp))

                        FilledTonalButton(
                            onClick = {
                                onRequestBluetoothPermission()
                                showBtPickerDialog = true
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (deviceLabel.isNullOrBlank()) "Pick Bluetooth Device" else "Change Bluetooth Device")
                        }
                    }
                }
            }

            // 3. Ad Blockers & Extensions (uBlock Origin + AdGuard + Brow Fast Blocker)
            item(key = "adblockers") {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Ad Blockers & Extensions",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )

                    // uBlock Origin toggle
                    AddonToggleRow(
                        addon = ublockState,
                        onToggle = onToggleUblock
                    )

                    HorizontalDivider(color = SurfaceSlate)

                    // AdGuard AdBlocker toggle
                    AddonToggleRow(
                        addon = adguardState,
                        onToggle = onToggleAdguard
                    )

                    HorizontalDivider(color = SurfaceSlate)

                    // Built-in Brow Fast Blocker toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Brow Fast Blocker",
                                color = TextPrimary,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp
                            )
                            Text(
                                "$adBlockedCount ads/trackers blocked this session",
                                color = AccentGreen,
                                fontSize = 12.sp
                            )
                        }
                        Switch(
                            checked = adBlockEnabled,
                            onCheckedChange = onToggleAdBlock
                        )
                    }

                    HorizontalDivider(color = SurfaceSlate)

                    // Cross-Domain Ad Popup Blocker toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Block Ad Popups",
                                color = TextPrimary,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp
                            )
                            Text(
                                "Stop pages from opening cross-domain ad tabs on click",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                        Switch(
                            checked = blockPopups,
                            onCheckedChange = onToggleBlockPopups
                        )
                    }

                    if (learnedAdDomainsCount > 0) {
                        HorizontalDivider(color = SurfaceSlate)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Learned Ad Domains: $learnedAdDomainsCount",
                                color = AccentCyan,
                                fontSize = 12.sp
                            )
                            TextButton(onClick = onClearLearnedAdDomains) {
                                Text("Clear", color = AccentRed, fontSize = 12.sp)
                            }
                        }
                    }

                    if (allowedPopupOriginsCount > 0) {
                        HorizontalDivider(color = SurfaceSlate)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Popups Allowed Sites: $allowedPopupOriginsCount",
                                color = AccentGreen,
                                fontSize = 12.sp
                            )
                            TextButton(onClick = onClearAllowedPopupOrigins) {
                                Text("Clear", color = AccentRed, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
            }

            // Browsing & Playback Controls
            item(key = "browsing_playback") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            "Browsing & Playback",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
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
                                    "Background Video Playback",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp
                                )
                                Text(
                                    if (allowBackgroundVideo) {
                                        "Videos & audio keep playing when you leave Brow or switch tabs"
                                    } else {
                                        "Pause videos automatically when you leave Brow or switch tabs"
                                    },
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = allowBackgroundVideo,
                                onCheckedChange = onToggleAllowBackgroundVideo
                            )
                        }

                        HorizontalDivider(
                            color = SurfaceSlate,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Disable Infinite Scroll",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp
                                )
                                Text(
                                    "Keep classic 1, 2, 3… page numbers instead of auto-appending endless pages",
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = disableInfiniteScroll,
                                onCheckedChange = onToggleDisableInfiniteScroll
                            )
                        }
                    }
                }
            }

            // 3. OTA Live Update Section
            item(key = "ota") {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("OTA Live Updates", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        text = "Current: v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    if (!otaStatusMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(otaStatusMessage, color = AccentCyan, fontSize = 12.sp)
                    }
                    if (otaProgress != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { otaProgress },
                            modifier = Modifier.fillMaxWidth(),
                            color = AccentOrange
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = onCheckUpdates,
                            modifier = Modifier.weight(1f)
                        ) { Text("Check Now") }
                        if (updateInfo?.isUpdateAvailable == true) {
                            val isUpdating = otaProgress != null
                            val pct = ((otaProgress ?: 0f) * 100f).toInt().coerceIn(0, 100)
                            Button(
                                onClick = onInstallUpdate,
                                enabled = !isUpdating,
                                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (isUpdating) "Updating $pct%" else "Install v${updateInfo.latestVersionName}")
                            }
                        }
                    }
                }
            }
            }

            // 4. Privacy-Preserving Debug Site Button
            item(key = "debug_site") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            "Debug Site",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Strips all site names, text, URLs, class/ID names, and scripts, then exports and shares an anonymized .txt file.",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        FilledTonalButton(
                            onClick = onDebugSite,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Debug Site (Export & Share .txt)")
                        }
                    }
                }
            }
        }
    }

    if (showCustomWgDialog) {
        var configText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCustomWgDialog = false },
            containerColor = SurfaceSlate,
            title = { Text("Paste WireGuard Config", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = configText,
                    onValueChange = { configText = it },
                    label = { Text("[Interface] ... [Peer] ...") },
                    minLines = 6,
                    maxLines = 12
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (configText.isNotBlank()) {
                            onSaveCustomWgConfig(configText)
                        }
                        showCustomWgDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomWgDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showBtPickerDialog) {
        AlertDialog(
            onDismissRequest = { showBtPickerDialog = false },
            containerColor = SurfaceSlate,
            title = { Text("Select Bluetooth Device", color = TextPrimary) },
            text = {
                if (!safeBrowsingState.hasBluetoothPermission) {
                    Text(
                        "Grant Bluetooth permission first, then tap Pick Bluetooth Device again.",
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                } else if (safeBrowsingState.pairedDevices.isEmpty()) {
                    Text(
                        "No paired Bluetooth devices found. Turn Bluetooth ON and pair your earbuds/device in Samsung Settings first.",
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        safeBrowsingState.pairedDevices.forEach { dev ->
                            val isSelected = dev.address.equals(safeBrowsingState.targetDeviceAddress, ignoreCase = true)
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) AccentOrange.copy(alpha = 0.2f) else SurfaceElevated
                                ),
                                shape = RoundedCornerShape(10.dp),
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
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = dev.address,
                                        color = TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBtPickerDialog = false }) { Text("Close") }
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
                color = if (addon.isEnabled) AccentGreen else TextSecondary,
                fontSize = 12.sp
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (addon.isBusy) {
            CircularProgressIndicator(
                color = AccentOrange,
                strokeWidth = 2.dp,
                modifier = Modifier.size(24.dp)
            )
        } else {
            Switch(
                checked = addon.isEnabled,
                onCheckedChange = onToggle
            )
        }
    }
}

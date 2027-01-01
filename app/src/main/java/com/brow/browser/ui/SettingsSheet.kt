package com.brow.browser.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TabUnselected
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.brow.browser.BuildConfig
import com.brow.browser.data.AddonUiState
import com.brow.browser.data.ArchivedPlaylistEntry
import com.brow.browser.data.ArchivedVideoEntry
import com.brow.browser.data.BlockedPopupEvent
import com.brow.browser.data.UpdateInfo
import com.brow.browser.data.VpnStatus
import com.brow.browser.data.VpnUiState
import com.brow.browser.safebrowsing.PairedBtDevice
import com.brow.browser.safebrowsing.SafeBrowsingState
import com.brow.browser.sync.DiscoveredSyncPeer
import com.brow.browser.sync.WifiSyncQrHelper
import com.brow.browser.sync.WifiSyncUiState
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.brow.browser.ui.theme.AccentGold
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
    wifiSyncState: WifiSyncUiState,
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
    chromeCompatMode: Boolean = false,
    learnedAdDomains: Set<String>,
    allowedPopupOrigins: Set<String>,
    blockedPopups: List<BlockedPopupEvent>,
    desktopSiteDomains: Set<String>,
    chromeSiteDomains: Set<String> = emptySet(),
    startupEnforcedSettings: Set<String> = emptySet(),
    archivedVideos: List<ArchivedVideoEntry>,
    archivedPlaylists: List<ArchivedPlaylistEntry>,
    updateInfo: UpdateInfo?,
    otaProgress: Float?,
    otaStatusMessage: String?,
    onToggleWifiSync: (Boolean) -> Unit,
    onStartWifiPairing: () -> Unit,
    onCancelWifiPairing: () -> Unit,
    onPairWifiPeer: (host: String, port: Int, code: String) -> Unit,
    onSyncWifiNow: (deviceId: String?) -> Unit,
    onUnpairWifiDevice: (String) -> Unit,
    onConnectVpn: () -> Unit,
    onDisconnectVpn: () -> Unit,
    onToggleKillSwitch: (Boolean) -> Unit,
    onToggleSafeBrowsing: (Boolean) -> Unit,
    onToggleStartupEnforcedSetting: (key: String, enforceOnOpen: Boolean) -> Unit = { _, _ -> },
    onSelectBluetoothDevice: (PairedBtDevice) -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onToggleAdBlock: (Boolean) -> Unit,
    onToggleUblock: (Boolean) -> Unit,
    onToggleAdguard: (Boolean) -> Unit,
    onToggleBlockPopups: (Boolean) -> Unit,
    onToggleAllowBackgroundVideo: (Boolean) -> Unit,
    onToggleDisableInfiniteScroll: (Boolean) -> Unit,
    onToggleDesktopMode: (Boolean) -> Unit,
    onToggleChromeCompatMode: (Boolean) -> Unit = {},
    onRemoveLearnedAdDomain: (String) -> Unit,
    onClearLearnedAdDomains: () -> Unit,
    onRemoveAllowedPopupOrigin: (String) -> Unit,
    onClearAllowedPopupOrigins: () -> Unit,
    onAllowBlockedPopup: (BlockedPopupEvent) -> Unit,
    onRemoveBlockedPopup: (BlockedPopupEvent) -> Unit,
    onClearBlockedPopups: () -> Unit,
    onRemoveDesktopSiteDomain: (String) -> Unit,
    onClearDesktopSiteDomains: () -> Unit,
    onRemoveChromeSiteDomain: (String) -> Unit = {},
    onClearChromeSiteDomains: () -> Unit = {},
    onOpenArchivedUrl: (String) -> Unit,
    onCopyArchivedUrl: (String) -> Unit,
    onDeleteArchivedVideo: (String) -> Unit,
    onDeleteArchivedPlaylist: (String) -> Unit,
    onClearArchive: () -> Unit,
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Settings",
                        color = TextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp
                    )
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(SurfaceElevated)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Close, "Close", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }

            // 0. Privacy Glance Strip — instant visual status at a glance
            item(key = "privacy_glance") {
                val vpnConnected = vpnState.status == VpnStatus.CONNECTED
                val vpnConnecting = vpnState.status == VpnStatus.CONNECTING || vpnState.status == VpnStatus.REGISTERING
                val vpnTint = when {
                    vpnConnected -> AccentGreen
                    vpnConnecting -> AccentGold
                    vpnState.status == VpnStatus.ERROR -> AccentRed
                    else -> TextSecondary
                }
                val btEnforced = BrowViewModel.STARTUP_SAFE_BROWSING in startupEnforcedSettings
                val btTint = when {
                    safeBrowsingState.enabled && safeBrowsingState.isTargetConnected -> AccentGreen
                    safeBrowsingState.enabled -> AccentRed
                    btEnforced -> AccentGold
                    else -> TextSecondary
                }
                val btLabel = when {
                    safeBrowsingState.enabled && safeBrowsingState.isTargetConnected -> "BT Ready"
                    safeBrowsingState.enabled -> "BT Locked"
                    btEnforced -> "1-Visit"
                    else -> "BT Off"
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PrivacyGlanceTile(
                        icon = Icons.Default.Shield,
                        label = when {
                            vpnConnected -> "VPN On"
                            vpnConnecting -> "Linking…"
                            else -> "VPN Off"
                        },
                        tint = vpnTint,
                        active = vpnConnected || vpnConnecting,
                        onClick = { if (vpnConnected) onDisconnectVpn() else onConnectVpn() },
                        modifier = Modifier.weight(1f)
                    )
                    PrivacyGlanceTile(
                        icon = Icons.Default.Bluetooth,
                        label = btLabel,
                        tint = btTint,
                        active = safeBrowsingState.enabled || btEnforced,
                        onClick = {
                            onRequestBluetoothPermission()
                            showBtPickerDialog = true
                        },
                        modifier = Modifier.weight(1f)
                    )
                    PrivacyGlanceTile(
                        icon = Icons.Default.VerifiedUser,
                        label = if (adBlockEnabled) "$adBlockedCount Blocked" else "Shields Off",
                        tint = if (adBlockEnabled) AccentGreen else TextSecondary,
                        active = adBlockEnabled,
                        onClick = { onToggleAdBlock(!adBlockEnabled) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 0. Local Wi-Fi Auto-Sync (first item in Settings)
            item(key = "wifi_sync") {
                LocalWifiSyncSettingsCard(
                    state = wifiSyncState,
                    isVpnConnected = vpnState.status == VpnStatus.CONNECTED,
                    onToggleEnabled = onToggleWifiSync,
                    onStartPairing = onStartWifiPairing,
                    onCancelPairing = onCancelWifiPairing,
                    onPairPeer = onPairWifiPeer,
                    onSyncNow = onSyncWifiNow,
                    onUnpairDevice = onUnpairWifiDevice,
                    onOpenRemoteTab = { url ->
                        onDismiss()
                        onOpenArchivedUrl(url)
                    }
                )
            }

            // 2. PRIVACY (VPN + Kill Switch + Bluetooth Lock with inline Pin-on-Open icons)
            item(key = "privacy_section") {
                val ctx = androidx.compose.ui.platform.LocalContext.current
                fun togglePinWithHint(key: String, label: String, nextPinned: Boolean) {
                    if (nextPinned && key == BrowViewModel.STARTUP_SAFE_BROWSING && !safeBrowsingState.hasBluetoothPermission) {
                        onRequestBluetoothPermission()
                    }
                    onToggleStartupEnforcedSetting(key, nextPinned)
                    Toast.makeText(
                        ctx,
                        if (nextPinned) "$label: auto-ON every time you open Brow" else "$label: stays as you set it",
                        Toast.LENGTH_SHORT
                    ).show()
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        SettingsSectionLabel("PRIVACY")
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PushPin,
                                contentDescription = null,
                                tint = AccentGreen,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = "Pin = auto-ON every open",
                                color = TextTertiary,
                                fontSize = 10.5.sp
                            )
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                        border = BorderStroke(1.dp, SurfaceBorder),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                            // Private VPN Row
                            val isVpnBusy = vpnState.status == VpnStatus.CONNECTING || vpnState.status == VpnStatus.REGISTERING
                            val isVpnOn = vpnState.status == VpnStatus.CONNECTED || isVpnBusy
                            val vpnColor = when (vpnState.status) {
                                VpnStatus.CONNECTED -> AccentGreen
                                VpnStatus.ERROR -> AccentRed
                                VpnStatus.DISCONNECTED -> AccentPrimary
                                else -> AccentGold
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SettingsIconBadge(icon = Icons.Default.Shield, tint = vpnColor)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Private VPN", color = TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = when {
                                            isVpnBusy -> "Connecting… ${vpnState.elapsedSeconds}s"
                                            vpnState.isExternalVpn && vpnState.exitIp != null ->
                                                "System VPN · ${vpnState.exitCountry ?: "Encrypted"} · ${vpnState.exitIp}"
                                            vpnState.isExternalVpn -> "Protected via System VPN"
                                            vpnState.status == VpnStatus.CONNECTED && vpnState.exitIp != null ->
                                                "${vpnState.exitCountry ?: "Encrypted"} · ${vpnState.exitIp}"
                                            vpnState.status == VpnStatus.CONNECTED -> "Encrypted · Active"
                                            vpnState.status == VpnStatus.ERROR -> vpnState.statusMessage.ifBlank { "Connection error" }
                                            else -> "Cloudflare WARP"
                                        },
                                        color = if (vpnState.status == VpnStatus.DISCONNECTED) TextSecondary else vpnColor,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Switch(
                                    checked = isVpnOn,
                                    enabled = !vpnState.isExternalVpn,
                                    onCheckedChange = { enable -> if (enable) onConnectVpn() else onDisconnectVpn() },
                                    colors = browSwitchColors()
                                )
                            }

                            if (isVpnBusy) {
                                LinearProgressIndicator(
                                    progress = { (vpnState.connectProgress ?: 0.1f).coerceIn(0.05f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 8.dp)
                                        .height(2.5.dp)
                                        .clip(CircleShape),
                                    color = AccentGold,
                                    trackColor = SurfaceBorder
                                )
                            }

                            HorizontalDivider(color = SurfaceBorder.copy(alpha = 0.7f))

                            // Kill Switch Row (with inline Pin-on-Open)
                            val killPinned = BrowViewModel.STARTUP_KILL_SWITCH in startupEnforcedSettings
                            SettingToggleRow(
                                icon = Icons.Default.VpnLock,
                                iconTint = if (vpnState.killSwitchEnabled) AccentPrimary else TextSecondary,
                                title = "Kill Switch",
                                subtitle = if (killPinned && !vpnState.killSwitchEnabled) {
                                    "Off for this visit only"
                                } else {
                                    "Pause browsing if VPN drops"
                                },
                                subtitleColor = if (killPinned && !vpnState.killSwitchEnabled) AccentGold else TextSecondary,
                                checked = vpnState.killSwitchEnabled,
                                onCheckedChange = onToggleKillSwitch,
                                isPinnedOnOpen = killPinned,
                                onTogglePinOnOpen = { togglePinWithHint(BrowViewModel.STARTUP_KILL_SWITCH, "Kill Switch", !killPinned) }
                            )

                            HorizontalDivider(color = SurfaceBorder.copy(alpha = 0.7f))

                            // Bluetooth Lock Row (with inline Pin-on-Open + tap row to pick device!)
                            val btPinned = BrowViewModel.STARTUP_SAFE_BROWSING in startupEnforcedSettings
                            val deviceLabel = safeBrowsingState.targetDeviceName
                            val btSub = when {
                                btPinned && !safeBrowsingState.enabled -> "Off for this visit · Re-locks next open"
                                !safeBrowsingState.hasBluetoothPermission -> "Tap to allow Bluetooth"
                                deviceLabel.isNullOrBlank() -> "Tap to pick trusted device"
                                safeBrowsingState.isTargetConnected -> "$deviceLabel · Connected"
                                safeBrowsingState.isTargetLinkPresentButNotAudioOutput -> "$deviceLabel · Not active audio"
                                else -> "$deviceLabel · Disconnected"
                            }
                            val btSubColor = when {
                                btPinned && !safeBrowsingState.enabled -> AccentGold
                                !safeBrowsingState.hasBluetoothPermission -> AccentGold
                                deviceLabel.isNullOrBlank() -> AccentPrimary
                                safeBrowsingState.isTargetConnected -> AccentGreen
                                safeBrowsingState.isTargetLinkPresentButNotAudioOutput -> AccentGold
                                else -> AccentRed
                            }
                            SettingToggleRow(
                                icon = Icons.Default.Bluetooth,
                                iconTint = if (safeBrowsingState.enabled) btSubColor else TextSecondary,
                                title = "Bluetooth Lock",
                                subtitle = btSub,
                                subtitleColor = btSubColor,
                                checked = safeBrowsingState.enabled,
                                onCheckedChange = { enable ->
                                    if (enable && !safeBrowsingState.hasBluetoothPermission) {
                                        onRequestBluetoothPermission()
                                    }
                                    onToggleSafeBrowsing(enable)
                                },
                                isPinnedOnOpen = btPinned,
                                onTogglePinOnOpen = { togglePinWithHint(BrowViewModel.STARTUP_SAFE_BROWSING, "Bluetooth Lock", !btPinned) },
                                onRowClick = {
                                    onRequestBluetoothPermission()
                                    showBtPickerDialog = true
                                }
                            )
                        }
                    }
                }
            }

            // 3. SHIELDS (Ad Blocker + Popups + uBlock/AdGuard + Exceptions)
            item(key = "shields_section") {
                val ctx = androidx.compose.ui.platform.LocalContext.current
                fun togglePinWithHint(key: String, label: String, nextPinned: Boolean) {
                    onToggleStartupEnforcedSetting(key, nextPinned)
                    Toast.makeText(
                        ctx,
                        if (nextPinned) "$label: auto-ON every time you open Brow" else "$label: stays as you set it",
                        Toast.LENGTH_SHORT
                    ).show()
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsSectionLabel("SHIELDS", modifier = Modifier.padding(horizontal = 4.dp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                        border = BorderStroke(1.dp, SurfaceBorder),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                            val adPinned = BrowViewModel.STARTUP_AD_BLOCK in startupEnforcedSettings
                            SettingToggleRow(
                                icon = Icons.Default.Block,
                                iconTint = if (adBlockEnabled) AccentGreen else TextSecondary,
                                title = "Ad Blocker",
                                subtitle = if (adPinned && !adBlockEnabled) {
                                    "Off for this visit only"
                                } else {
                                    "$adBlockedCount ads & trackers blocked"
                                },
                                subtitleColor = if (adPinned && !adBlockEnabled) AccentGold else TextSecondary,
                                checked = adBlockEnabled,
                                onCheckedChange = onToggleAdBlock,
                                isPinnedOnOpen = adPinned,
                                onTogglePinOnOpen = { togglePinWithHint(BrowViewModel.STARTUP_AD_BLOCK, "Ad Blocker", !adPinned) }
                            )

                            HorizontalDivider(color = SurfaceBorder.copy(alpha = 0.7f))

                            val popupPinned = BrowViewModel.STARTUP_BLOCK_POPUPS in startupEnforcedSettings
                            SettingToggleRow(
                                icon = Icons.Default.TabUnselected,
                                iconTint = if (blockPopups) AccentPrimary else TextSecondary,
                                title = "Block Popups",
                                subtitle = if (popupPinned && !blockPopups) {
                                    "Off for this visit only"
                                } else {
                                    "Stop unwanted redirect tabs"
                                },
                                subtitleColor = if (popupPinned && !blockPopups) AccentGold else TextSecondary,
                                checked = blockPopups,
                                onCheckedChange = onToggleBlockPopups,
                                isPinnedOnOpen = popupPinned,
                                onTogglePinOnOpen = { togglePinWithHint(BrowViewModel.STARTUP_BLOCK_POPUPS, "Block Popups", !popupPinned) }
                            )

                            HorizontalDivider(color = SurfaceBorder.copy(alpha = 0.7f))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SettingsIconBadge(
                                    icon = Icons.Default.Security,
                                    tint = if (ublockState.isEnabled) AccentRed else TextSecondary
                                )
                                Box(modifier = Modifier.weight(1f)) {
                                    AddonToggleRow(addon = ublockState, onToggle = onToggleUblock)
                                }
                            }

                            HorizontalDivider(color = SurfaceBorder.copy(alpha = 0.7f))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SettingsIconBadge(
                                    icon = Icons.Default.VerifiedUser,
                                    tint = if (adguardState.isEnabled) AccentGreen else TextSecondary
                                )
                                Box(modifier = Modifier.weight(1f)) {
                                    AddonToggleRow(addon = adguardState, onToggle = onToggleAdguard)
                                }
                            }

                            HorizontalDivider(color = SurfaceBorder.copy(alpha = 0.7f))
                            Box(modifier = Modifier.padding(vertical = 8.dp)) {
                                ExpandableBlockedPopupsSection(
                                    blockedPopups = blockedPopups,
                                    onAllow = onAllowBlockedPopup,
                                    onRemove = onRemoveBlockedPopup,
                                    onClearAll = onClearBlockedPopups
                                )
                            }

                            HorizontalDivider(color = SurfaceBorder.copy(alpha = 0.7f))
                            Box(modifier = Modifier.padding(vertical = 8.dp)) {
                                ExpandableDomainListSection(
                                    title = "Allowed popup sites",
                                    emptyText = "No sites allowed yet",
                                    domains = allowedPopupOrigins.sorted(),
                                    onRemoveDomain = onRemoveAllowedPopupOrigin,
                                    onResetAll = onClearAllowedPopupOrigins
                                )
                            }

                            HorizontalDivider(color = SurfaceBorder.copy(alpha = 0.7f))
                            Box(modifier = Modifier.padding(vertical = 8.dp)) {
                                ExpandableDomainListSection(
                                    title = "Blocked ad domains",
                                    emptyText = "No custom blocked domains",
                                    domains = learnedAdDomains.sorted(),
                                    onRemoveDomain = onRemoveLearnedAdDomain,
                                    onResetAll = onClearLearnedAdDomains
                                )
                            }
                        }
                    }
                }
            }

            // 4. BROWSING (Stop Doomscroll + Background Play + Desktop Sites)
            item(key = "browsing_section") {
                val ctx = androidx.compose.ui.platform.LocalContext.current
                val scrollPinned = BrowViewModel.STARTUP_DISABLE_INFINITE_SCROLL in startupEnforcedSettings

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsSectionLabel("BROWSING", modifier = Modifier.padding(horizontal = 4.dp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                        border = BorderStroke(1.dp, SurfaceBorder),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                            SettingToggleRow(
                                icon = Icons.Default.PauseCircle,
                                iconTint = if (disableInfiniteScroll) AccentPrimary else TextSecondary,
                                title = "Stop Doomscroll",
                                subtitle = if (scrollPinned && !disableInfiniteScroll) {
                                    "Off for this visit only"
                                } else {
                                    "Show page numbers instead"
                                },
                                subtitleColor = if (scrollPinned && !disableInfiniteScroll) AccentGold else TextSecondary,
                                checked = disableInfiniteScroll,
                                onCheckedChange = onToggleDisableInfiniteScroll,
                                isPinnedOnOpen = scrollPinned,
                                onTogglePinOnOpen = {
                                    val next = !scrollPinned
                                    onToggleStartupEnforcedSetting(BrowViewModel.STARTUP_DISABLE_INFINITE_SCROLL, next)
                                    Toast.makeText(
                                        ctx,
                                        if (next) "Stop Doomscroll: auto-ON every open" else "Stop Doomscroll: stays as you set it",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )

                            HorizontalDivider(color = SurfaceBorder.copy(alpha = 0.7f))

                            SettingToggleRow(
                                icon = Icons.Default.PlayCircle,
                                iconTint = if (allowBackgroundVideo) AccentGreen else TextSecondary,
                                title = "Background Play",
                                subtitle = if (allowBackgroundVideo) "Keep playing off-screen" else "Pause when leaving app",
                                checked = allowBackgroundVideo,
                                onCheckedChange = onToggleAllowBackgroundVideo
                            )

                            HorizontalDivider(color = SurfaceBorder.copy(alpha = 0.7f))

                            SettingToggleRow(
                                icon = Icons.Default.DesktopWindows,
                                iconTint = if (desktopMode) AccentPrimary else TextSecondary,
                                title = "Desktop Mode",
                                subtitle = if (desktopMode) "Active for all websites" else "Long-press page for per-site",
                                checked = desktopMode,
                                onCheckedChange = onToggleDesktopMode
                            )

                            HorizontalDivider(color = SurfaceBorder.copy(alpha = 0.7f))
                            Box(modifier = Modifier.padding(vertical = 8.dp)) {
                                ExpandableDomainListSection(
                                    title = "Remembered desktop sites",
                                    emptyText = "Long-press blank space on a site to save it here",
                                    domains = desktopSiteDomains.sorted(),
                                    onRemoveDomain = onRemoveDesktopSiteDomain,
                                    onResetAll = onClearDesktopSiteDomains
                                )
                            }

                            HorizontalDivider(color = SurfaceBorder.copy(alpha = 0.7f))

                            val chromePinned = BrowViewModel.STARTUP_CHROME_COMPAT in startupEnforcedSettings
                            SettingToggleRow(
                                icon = Icons.Default.Movie,
                                iconTint = if (chromeCompatMode) AccentGreen else TextSecondary,
                                title = "Chrome Video Mode",
                                subtitle = if (chromeCompatMode) {
                                    "Active for all sites · Bypasses external-app prompts"
                                } else {
                                    "Fixes sites asking for another app · Long-press page per-site"
                                },
                                checked = chromeCompatMode,
                                onCheckedChange = onToggleChromeCompatMode,
                                isPinnedOnOpen = chromePinned,
                                onTogglePinOnOpen = {
                                    val next = !chromePinned
                                    onToggleStartupEnforcedSetting(BrowViewModel.STARTUP_CHROME_COMPAT, next)
                                    Toast.makeText(
                                        ctx,
                                        if (next) "Chrome Video Mode: auto-ON every open" else "Chrome Video Mode: stays as you set it",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )

                            HorizontalDivider(color = SurfaceBorder.copy(alpha = 0.7f))
                            Box(modifier = Modifier.padding(vertical = 8.dp)) {
                                ExpandableDomainListSection(
                                    title = "Remembered Chrome-mode sites",
                                    emptyText = "Long-press blank space on a video site to save it here",
                                    domains = chromeSiteDomains.sorted(),
                                    onRemoveDomain = onRemoveChromeSiteDomain,
                                    onResetAll = onClearChromeSiteDomains
                                )
                            }
                        }
                    }
                }
            }

            // 5. LIBRARY & APP (Archive + Updates + Diagnostics)
            item(key = "library_app_section") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsSectionLabel("LIBRARY & APP", modifier = Modifier.padding(horizontal = 4.dp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                        border = BorderStroke(1.dp, SurfaceBorder),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                            ExpandableMediaArchiveSection(
                                archivedVideos = archivedVideos,
                                archivedPlaylists = archivedPlaylists,
                                onOpenUrl = { url ->
                                    onDismiss()
                                    onOpenArchivedUrl(url)
                                },
                                onCopyUrl = onCopyArchivedUrl,
                                onDeleteVideo = onDeleteArchivedVideo,
                                onDeletePlaylist = onDeleteArchivedPlaylist,
                                onClearAll = onClearArchive
                            )

                            HorizontalDivider(color = SurfaceBorder.copy(alpha = 0.7f), modifier = Modifier.padding(vertical = 8.dp))

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    SettingsIconBadge(
                                        icon = Icons.Default.SystemUpdate,
                                        tint = if (updateInfo?.isUpdateAvailable == true) AccentGreen else AccentPrimary
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("App Updates", color = TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = otaStatusMessage?.takeIf { it.isNotBlank() }
                                                ?: "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                            color = if (updateInfo?.isUpdateAvailable == true) AccentGreen else TextSecondary,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (updateInfo?.isUpdateAvailable == true) {
                                        val isUpdating = otaProgress != null
                                        val pct = ((otaProgress ?: 0f) * 100f).toInt().coerceIn(0, 100)
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(AccentGreen)
                                                .clickable(enabled = !isUpdating, onClick = onInstallUpdate)
                                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                        ) {
                                            Text(
                                                text = if (isUpdating) "$pct%" else "Install",
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(SurfaceHover)
                                                .clickable(onClick = onCheckUpdates)
                                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                        ) {
                                            Text("Check", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                                if (otaProgress != null) {
                                    LinearProgressIndicator(
                                        progress = { otaProgress },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .clip(CircleShape),
                                        color = AccentGreen,
                                        trackColor = SurfaceBorder
                                    )
                                }
                            }

                            HorizontalDivider(color = SurfaceBorder.copy(alpha = 0.7f), modifier = Modifier.padding(vertical = 8.dp))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SettingsIconBadge(icon = Icons.Default.BugReport, tint = TextSecondary)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Site Diagnostics", color = TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Export anonymous page report", color = TextSecondary, fontSize = 12.sp)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SurfaceHover)
                                        .clickable(onClick = onDebugSite)
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Text("Export", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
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
private fun PrivacyGlanceTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) tint.copy(alpha = 0.13f) else SurfaceElevated)
            .border(
                width = 1.dp,
                color = if (active) tint.copy(alpha = 0.55f) else SurfaceBorder,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            color = if (active) tint else TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SettingsSectionLabel(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        color = TextTertiary,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        modifier = modifier
    )
}

@Composable
private fun SettingsIconBadge(
    icon: ImageVector,
    tint: Color
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun SettingToggleRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    subtitleColor: Color = TextSecondary,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    isPinnedOnOpen: Boolean? = null,
    onTogglePinOnOpen: (() -> Unit)? = null,
    onRowClick: (() -> Unit)? = null
) {
    val rowMod = Modifier
        .fillMaxWidth()
        .then(if (onRowClick != null) Modifier.clickable(onClick = onRowClick) else Modifier)
        .padding(vertical = 10.dp)

    Row(
        modifier = rowMod,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsIconBadge(icon = icon, tint = iconTint)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = subtitleColor,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isPinnedOnOpen != null && onTogglePinOnOpen != null) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (isPinnedOnOpen) AccentGreen.copy(alpha = 0.16f) else SurfaceHover)
                    .border(
                        width = 1.dp,
                        color = if (isPinnedOnOpen) AccentGreen.copy(alpha = 0.65f) else SurfaceBorder,
                        shape = RoundedCornerShape(9.dp)
                    )
                    .clickable(onClick = onTogglePinOnOpen),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PushPin,
                    contentDescription = if (isPinnedOnOpen) "Auto-ON every open" else "Pin to auto-ON on open",
                    tint = if (isPinnedOnOpen) AccentGreen else TextTertiary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = browSwitchColors()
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

@Composable
private fun ExpandableMediaArchiveSection(
    archivedVideos: List<ArchivedVideoEntry>,
    archivedPlaylists: List<ArchivedPlaylistEntry>,
    onOpenUrl: (String) -> Unit,
    onCopyUrl: (String) -> Unit,
    onDeleteVideo: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onClearAll: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var filterTab by remember { mutableStateOf(0) } // 0 = All, 1 = Playlists, 2 = Videos
    var expandedPlaylistIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val totalCount = archivedPlaylists.size + archivedVideos.size
    val query = searchQuery.trim().lowercase()

    val filteredPlaylists = remember(archivedPlaylists, query) {
        if (query.isBlank()) archivedPlaylists
        else archivedPlaylists.filter { pl ->
            pl.playlistName.lowercase().contains(query) ||
                pl.videos.any { v ->
                    v.title.lowercase().contains(query) ||
                        v.pageUrl.lowercase().contains(query) ||
                        v.videoUrl.lowercase().contains(query)
                }
        }
    }
    val filteredVideos = remember(archivedVideos, query) {
        if (query.isBlank()) archivedVideos
        else archivedVideos.filter { v ->
            v.title.lowercase().contains(query) ||
                v.pageUrl.lowercase().contains(query) ||
                v.videoUrl.lowercase().contains(query) ||
                (v.playlistName?.lowercase()?.contains(query) == true)
        }
    }

    val dateFormatter = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = !expanded }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Archive,
                contentDescription = null,
                tint = AccentGold,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Video & Playlist Archive ($totalCount)",
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                Text(
                    text = "${archivedPlaylists.size} playlist${if (archivedPlaylists.size == 1) "" else "s"} · ${archivedVideos.size} video${if (archivedVideos.size == 1) "" else "s"}",
                    color = TextSecondary,
                    fontSize = 11.5.sp
                )
            }
            if (totalCount > 0) {
                TextButton(
                    onClick = onClearAll,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text("Clear", color = AccentRed, fontSize = 12.sp)
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (totalCount == 0) {
                    Text(
                        text = "Nothing archived yet. Tap the Archive icon on any downloaded video or playlist to save its thumbnail, title, and source link here.",
                        color = TextTertiary,
                        fontSize = 12.sp
                    )
                } else {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search archived titles or links...", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            0 to "All ($totalCount)",
                            1 to "Playlists (${archivedPlaylists.size})",
                            2 to "Videos (${archivedVideos.size})"
                        ).forEach { (idx, label) ->
                            val selected = filterTab == idx
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) AccentGold else SurfaceSlate)
                                    .clickable { filterTab = idx }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) BgObsidian else TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }

                    if (filterTab == 0 || filterTab == 1) {
                        filteredPlaylists.forEach { pl ->
                            val isPlExpanded = pl.id in expandedPlaylistIds
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SurfaceSlate),
                                border = BorderStroke(1.dp, SurfaceBorder),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                expandedPlaylistIds = if (isPlExpanded) {
                                                    expandedPlaylistIds - pl.id
                                                } else {
                                                    expandedPlaylistIds + pl.id
                                                }
                                            },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = pl.playlistName,
                                                color = TextPrimary,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val dateStr = if (pl.archivedAt > 0L) dateFormatter.format(Date(pl.archivedAt)) else ""
                                            Text(
                                                text = "${pl.videos.size} video${if (pl.videos.size == 1) "" else "s"}${if (dateStr.isNotBlank()) " · $dateStr" else ""}",
                                                color = TextSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeletePlaylist(pl.id) },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Delete archived playlist",
                                                tint = TextTertiary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        Icon(
                                            imageVector = if (isPlExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    if (isPlExpanded) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            pl.videos.forEach { vid ->
                                                ArchivedVideoRow(
                                                    entry = vid,
                                                    onOpenUrl = onOpenUrl,
                                                    onCopyUrl = onCopyUrl,
                                                    onDelete = null
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (filterTab == 0 || filterTab == 2) {
                        filteredVideos.forEach { vid ->
                            ArchivedVideoRow(
                                entry = vid,
                                onOpenUrl = onOpenUrl,
                                onCopyUrl = onCopyUrl,
                                onDelete = { onDeleteVideo(vid.id) }
                            )
                        }
                    }

                    val nothingMatched = (filterTab == 1 && filteredPlaylists.isEmpty()) ||
                        (filterTab == 2 && filteredVideos.isEmpty()) ||
                        (filterTab == 0 && filteredPlaylists.isEmpty() && filteredVideos.isEmpty())
                    if (nothingMatched) {
                        Text(
                            text = "No archived items match \"$searchQuery\".",
                            color = TextTertiary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArchivedVideoRow(
    entry: ArchivedVideoEntry,
    onOpenUrl: (String) -> Unit,
    onCopyUrl: (String) -> Unit,
    onDelete: (() -> Unit)?
) {
    val openTarget = entry.pageUrl.ifBlank { entry.videoUrl }
    val thumbModel: Any? = remember(entry.thumbnailPath, entry.thumbnailUrl) {
        val f = entry.thumbnailPath?.let { File(it) }
        when {
            f != null && f.exists() -> f
            !entry.thumbnailUrl.isNullOrBlank() -> entry.thumbnailUrl
            else -> null
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(BgObsidian.copy(alpha = 0.55f))
            .clickable { if (openTarget.isNotBlank()) onOpenUrl(openTarget) }
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(width = 64.dp, height = 40.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(SurfaceSlate),
            contentAlignment = Alignment.Center
        ) {
            if (thumbModel != null) {
                AsyncImage(
                    model = thumbModel,
                    contentDescription = "Archived thumbnail",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 64.dp, height = 40.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Movie,
                    contentDescription = null,
                    tint = TextTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                color = TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val meta = buildString {
                if (!entry.qualityLabel.isNullOrBlank()) append(entry.qualityLabel)
                if (entry.durationMs > 0L) {
                    if (isNotEmpty()) append(" · ")
                    append(formatPlaylistDuration(entry.durationMs))
                }
                if (!entry.playlistName.isNullOrBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(entry.playlistName)
                }
            }
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    color = AccentGold,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (openTarget.isNotBlank()) {
                Text(
                    text = openTarget,
                    color = TextTertiary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (openTarget.isNotBlank()) {
            IconButton(
                onClick = { onCopyUrl(openTarget) },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = "Copy link",
                    tint = TextSecondary,
                    modifier = Modifier.size(14.dp)
                )
            }
            IconButton(
                onClick = { onOpenUrl(openTarget) },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "Open source page",
                    tint = AccentPrimary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        if (onDelete != null) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(26.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Delete archived video",
                    tint = TextTertiary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun LocalWifiSyncSettingsCard(
    state: WifiSyncUiState,
    isVpnConnected: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onStartPairing: () -> Unit,
    onCancelPairing: () -> Unit,
    onPairPeer: (host: String, port: Int, code: String) -> Unit,
    onSyncNow: (deviceId: String?) -> Unit,
    onUnpairDevice: (String) -> Unit,
    onOpenRemoteTab: (String) -> Unit
) {
    val context = LocalContext.current
    var pairingTargetPeer by remember { mutableStateOf<DiscoveredSyncPeer?>(null) }
    var showManualPairDialog by remember { mutableStateOf(false) }
    var pairCodeInput by remember { mutableStateOf("") }
    var manualHostInput by remember { mutableStateOf("") }
    var manualPortInput by remember { mutableStateOf("") }
    var remoteTabsExpanded by remember { mutableStateOf(false) }

    val qrScannerLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val raw = result.contents
        if (!raw.isNullOrBlank()) {
            val parsed = WifiSyncQrHelper.parsePairingQrUri(raw)
            if (parsed != null) {
                onPairPeer(parsed.host, parsed.port, parsed.code)
            } else {
                Toast.makeText(context, "Not a valid Brow Sync QR code", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val nearbyIds = remember(state.nearbyPeers) { state.nearbyPeers.map { it.deviceId }.toSet() }
    val pairedIds = remember(state.pairedDevices) { state.pairedDevices.map { it.deviceId }.toSet() }
    val unpairedNearby = remember(state.nearbyPeers, pairedIds) {
        state.nearbyPeers.filter { it.deviceId !in pairedIds }
    }
    val totalRemoteTabs = remember(state.remoteDeviceTabs) {
        state.remoteDeviceTabs.sumOf { it.tabs.size }
    }
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, if (state.enabled) AccentPrimary.copy(alpha = 0.45f) else SurfaceBorder),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Wifi,
                        contentDescription = null,
                        tint = if (state.enabled) AccentPrimary else TextTertiary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Local Wi-Fi Auto-Sync",
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        )
                        Text(
                            text = state.statusMessage,
                            color = if (state.isSyncing) AccentPrimary else TextSecondary,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Switch(
                    checked = state.enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = browSwitchColors()
                )
            }

            // Clear Paired Device Status Indicator
            Spacer(modifier = Modifier.height(8.dp))
            val isPaired = state.pairedDevices.isNotEmpty()
            val onlinePairedNames = state.pairedDevices.filter { it.deviceId in nearbyIds }.map { it.deviceName }
            val pairedBadgeText = when {
                !isPaired -> "Not paired with any device yet"
                state.pairedDevices.size == 1 -> {
                    val d = state.pairedDevices.first()
                    val statusTag = if (d.deviceId in nearbyIds) "Online" else "Offline"
                    "Paired with ${d.deviceName} · $statusTag"
                }
                else -> {
                    val names = state.pairedDevices.joinToString(", ") { it.deviceName }
                    val onlineTag = if (onlinePairedNames.isNotEmpty()) "${onlinePairedNames.size} online" else "Offline"
                    "Paired with $names · $onlineTag"
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (isPaired) AccentGreen.copy(alpha = 0.14f)
                        else SurfaceSlate
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                onlinePairedNames.isNotEmpty() -> AccentGreen
                                isPaired -> AccentGold
                                else -> TextTertiary
                            }
                        )
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = pairedBadgeText,
                    color = if (isPaired) TextPrimary else TextTertiary,
                    fontSize = 11.5.sp,
                    fontWeight = if (isPaired) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (state.isSyncing) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    color = AccentPrimary,
                    trackColor = SurfaceBorder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
            }

            // Visible Pairing Feedback / Error Banner
            if (!state.lastPairingFeedback.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (state.lastPairingIsError) AccentRed.copy(alpha = 0.16f)
                            else AccentGreen.copy(alpha = 0.16f)
                        )
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = state.lastPairingFeedback,
                        color = if (state.lastPairingIsError) AccentRed else AccentGreen,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (isVpnConnected) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "VPN is ON (LAN bypass enabled). If pairing fails, reconnect VPN once or pause it briefly.",
                    color = AccentGold,
                    fontSize = 10.5.sp
                )
            }

            // Compact Sync Storage, Last Sync & Unsynced Meter
            Spacer(modifier = Modifier.height(10.dp))
            val usedBytes = state.syncStorageBytes.coerceAtLeast(0L)
            val maxBytes = state.maxSyncBytes.coerceAtLeast(1L)
            val usageFraction = (usedBytes.toFloat() / maxBytes.toFloat()).coerceIn(0f, 1f)
            val unsyncedCount = state.unsyncedItemCount.coerceAtLeast(0)
            val unsyncedLabel = when {
                unsyncedCount == 0 && state.lastSyncedAt > 0L -> "All synced"
                unsyncedCount == 0 -> "0 items pending"
                state.unsyncedBytes > 0L -> "$unsyncedCount item${if (unsyncedCount == 1) "" else "s"} (~${formatBytesCompact(state.unsyncedBytes)}) not synced"
                else -> "$unsyncedCount item${if (unsyncedCount == 1) "" else "s"} not synced"
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceSlate)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sync data: ${formatBytesCompact(usedBytes)} / ${formatBytesCompact(maxBytes)}",
                        color = TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Last sync: ${formatRelativeSyncTime(state.lastSyncedAt)}",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }
                LinearProgressIndicator(
                    progress = { usageFraction.coerceAtLeast(if (usedBytes > 0L) 0.02f else 0f) },
                    color = if (usageFraction > 0.85f) AccentRed else AccentPrimary,
                    trackColor = SurfaceBorder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
                Text(
                    text = unsyncedLabel,
                    color = if (unsyncedCount == 0 && state.lastSyncedAt > 0L) AccentGreen else AccentGold,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            if (state.enabled) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = buildString {
                        append("This device: ${state.deviceName}")
                        if (!state.localAddress.isNullOrBlank() && state.listeningPort > 0) {
                            append(" · ${state.localAddress}:${state.listeningPort}")
                        }
                    },
                    color = TextTertiary,
                    fontSize = 11.sp
                )
                if (!state.lastSyncSummary.isNullOrBlank()) {
                    Text(
                        text = state.lastSyncSummary,
                        color = AccentGreen,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            if (state.activePairingCode != null) onCancelPairing() else onStartPairing()
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (state.activePairingCode != null) "Hide QR" else "Show QR",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            val opts = ScanOptions().apply {
                                setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                setPrompt("Scan the Brow Sync QR code on your other device")
                                setBeepEnabled(false)
                                setOrientationLocked(false)
                            }
                            qrScannerLauncher.launch(opts)
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Scan QR", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    Button(
                        onClick = { onSyncNow(null) },
                        enabled = state.pairedDevices.isNotEmpty() && !state.isSyncing,
                        colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(0.95f)
                    ) {
                        Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sync", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }

                // Active QR Code + 6-digit fallback banner
                if (!state.activePairingCode.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    val spacedCode = state.activePairingCode.chunked(3).joinToString(" ")
                    val qrBitmap = remember(state.localAddress, state.listeningPort, state.activePairingCode) {
                        val host = state.localAddress
                        if (!host.isNullOrBlank() && state.listeningPort > 0) {
                            val uri = WifiSyncQrHelper.buildPairingQrUri(
                                host = host,
                                port = state.listeningPort,
                                code = state.activePairingCode,
                                deviceName = state.deviceName,
                                deviceId = state.deviceId
                            )
                            WifiSyncQrHelper.generateQrBitmap(uri, 512)
                        } else {
                            null
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(AccentPrimary.copy(alpha = 0.14f))
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Scan this QR code from your other device",
                            color = TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        if (qrBitmap != null) {
                            Box(
                                modifier = Modifier
                                    .size(184.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White)
                                    .padding(8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = "Wi-Fi Sync Pairing QR Code",
                                    modifier = Modifier.size(168.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        } else {
                            Text(
                                text = "Waiting for Wi-Fi IP address...",
                                color = AccentGold,
                                fontSize = 11.sp
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                        Text(
                            text = "Code: $spacedCode",
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp
                        )
                        if (!state.localAddress.isNullOrBlank() && state.listeningPort > 0) {
                            Text(
                                text = "${state.localAddress}:${state.listeningPort}",
                                color = TextTertiary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                // Nearby unpaired Brow devices discovered over Wi-Fi mDNS
                if (unpairedNearby.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Nearby Brow Devices",
                        color = TextSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        unpairedNearby.forEach { peer ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SurfaceSlate)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Devices,
                                    contentDescription = null,
                                    tint = AccentPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = peer.deviceName,
                                        color = TextPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "${peer.host}:${peer.port}",
                                        color = TextTertiary,
                                        fontSize = 10.5.sp
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        pairCodeInput = ""
                                        pairingTargetPeer = peer
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Text("Pair", color = AccentPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Paired devices list
                if (state.pairedDevices.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Paired Devices (${state.pairedDevices.size}) · Auto-syncs on Wi-Fi",
                        color = TextSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.pairedDevices.forEach { dev ->
                            val isOnline = dev.deviceId in nearbyIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SurfaceSlate)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (isOnline) AccentGreen else TextTertiary)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = dev.deviceName,
                                        color = TextPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = buildString {
                                        append(if (isOnline) "Online on Wi-Fi" else "Offline")
                                        if (dev.lastSyncedAt > 0L) {
                                            append(" · Synced ${timeFormatter.format(Date(dev.lastSyncedAt))}")
                                        }
                                    }
                                    Text(text = sub, color = TextTertiary, fontSize = 10.5.sp)
                                }
                                IconButton(
                                    onClick = { onSyncNow(dev.deviceId) },
                                    enabled = !state.isSyncing,
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Sync,
                                        contentDescription = "Sync device",
                                        tint = AccentPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onUnpairDevice(dev.deviceId) },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Unpair device",
                                        tint = TextTertiary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Manual IP pair fallback (for routers that block mDNS)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            manualHostInput = ""
                            manualPortInput = ""
                            pairCodeInput = ""
                            showManualPairDialog = true
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(26.dp)
                    ) {
                        Text("Pair by IP instead", color = TextTertiary, fontSize = 11.sp)
                    }
                }

                // Synced Tabs from Other Devices
                if (totalRemoteTabs > 0) {
                    HorizontalDivider(
                        color = SurfaceBorder,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { remoteTabsExpanded = !remoteTabsExpanded }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tabs from other devices ($totalRemoteTabs)",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (remoteTabsExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    AnimatedVisibility(visible = remoteTabsExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            state.remoteDeviceTabs.forEach { group ->
                                if (group.tabs.isNotEmpty()) {
                                    Text(
                                        text = "${group.deviceName} (${group.tabs.size})",
                                        color = AccentPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    group.tabs.forEach { tab ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(SurfaceSlate)
                                                .clickable { onOpenRemoteTab(tab.url) }
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = tab.title.ifBlank { tab.siteDomain },
                                                    color = TextPrimary,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = tab.url,
                                                    color = TextTertiary,
                                                    fontSize = 10.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                                contentDescription = "Open tab",
                                                tint = AccentPrimary,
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
        }
    }

    // Pair with discovered nearby peer dialog
    pairingTargetPeer?.let { target ->
        AlertDialog(
            onDismissRequest = { pairingTargetPeer = null },
            containerColor = SurfaceSlate,
            title = { Text("Pair with ${target.deviceName}", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Tap \"Pair Device\" on ${target.deviceName} and enter its 6-digit code:",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = pairCodeInput,
                        onValueChange = { pairCodeInput = it.filter { ch -> ch.isDigit() }.take(6) },
                        label = { Text("6-digit code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onPairPeer(target.host, target.port, pairCodeInput)
                        pairingTargetPeer = null
                    },
                    enabled = pairCodeInput.length == 6,
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary)
                ) {
                    Text("Pair & Sync")
                }
            },
            dismissButton = {
                TextButton(onClick = { pairingTargetPeer = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    // Manual IP:Port pair dialog
    if (showManualPairDialog) {
        AlertDialog(
            onDismissRequest = { showManualPairDialog = false },
            containerColor = SurfaceSlate,
            title = { Text("Pair by IP Address", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Tap \"Pair Device\" on the other phone and enter its IP, port, and 6-digit code:",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = manualHostInput,
                        onValueChange = { manualHostInput = it },
                        label = { Text("IP address (e.g. 192.168.1.42)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = manualPortInput,
                        onValueChange = { manualPortInput = it.filter { ch -> ch.isDigit() }.take(5) },
                        label = { Text("Port") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pairCodeInput,
                        onValueChange = { pairCodeInput = it.filter { ch -> ch.isDigit() }.take(6) },
                        label = { Text("6-digit code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val port = manualPortInput.toIntOrNull() ?: 0
                        onPairPeer(manualHostInput.trim(), port, pairCodeInput)
                        showManualPairDialog = false
                    },
                    enabled = manualHostInput.isNotBlank() && (manualPortInput.toIntOrNull() ?: 0) in 1..65535 && pairCodeInput.length == 6,
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary)
                ) {
                    Text("Pair & Sync")
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualPairDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

private fun formatRelativeSyncTime(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Never"
    val diffMs = (System.currentTimeMillis() - timestampMs).coerceAtLeast(0L)
    val mins = diffMs / 60_000L
    val hours = mins / 60L
    return when {
        mins < 1L -> "Just now"
        mins < 60L -> "${mins}m ago"
        hours < 24L -> "${hours}h ago"
        else -> SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(timestampMs))
    }
}

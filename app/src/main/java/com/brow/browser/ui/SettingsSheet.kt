package com.brow.browser.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VideoSettings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.unit.dp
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
import com.brow.browser.sync.WifiSyncUiState
import com.brow.browser.ui.components.BrowBottomSheet
import com.brow.browser.ui.components.BrowDivider
import com.brow.browser.ui.components.BrowSheetHeader
import com.brow.browser.ui.components.VpnStatusVisuals
import com.brow.browser.ui.settings.BluetoothDevicePickerDialog
import com.brow.browser.ui.settings.ExpandableBlockedPopupsSection
import com.brow.browser.ui.settings.ExpandableDomainListSection
import com.brow.browser.ui.settings.ExpandableMediaArchiveSection
import com.brow.browser.ui.settings.LocalWifiSyncSettingsCard
import com.brow.browser.ui.settings.PrivacyGlanceStrip
import com.brow.browser.ui.settings.SettingActionRow
import com.brow.browser.ui.settings.SettingToggleRow
import com.brow.browser.ui.settings.SettingsSectionCard
import com.brow.browser.ui.theme.AccentGold
import com.brow.browser.ui.theme.AccentGreen
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.BgObsidian
import com.brow.browser.ui.theme.PillShape
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceHover
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary
import com.brow.browser.ui.theme.TextTertiary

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

    val vpnConnected = vpnState.status == VpnStatus.CONNECTED
    val vpnBusy = VpnStatusVisuals.isBusy(vpnState.status)
    val vpnAccent = VpnStatusVisuals.accentColor(vpnState.status)

    val pinLegend: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(Icons.Default.PushPin, contentDescription = null, tint = AccentGold, modifier = Modifier.size(11.dp))
            Text("Auto-ON every open", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
        }
    }

    BrowBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "header") {
                BrowSheetHeader(
                    title = "Settings",
                    subtitle = "v${BuildConfig.VERSION_NAME} · Privacy-first video browser",
                    onClose = onDismiss
                )
            }

            // 1. Privacy Glance Strip (1-tap toggles at top)
            item(key = "privacy_glance") {
                PrivacyGlanceStrip(
                    vpnState = vpnState,
                    safeBrowsingState = safeBrowsingState,
                    adBlockEnabled = adBlockEnabled,
                    adBlockedCount = adBlockedCount,
                    onToggleVpn = {
                        if (vpnConnected) onDisconnectVpn() else if (!vpnBusy) onConnectVpn()
                    },
                    onToggleBluetoothLock = {
                        if (!safeBrowsingState.enabled && safeBrowsingState.targetDeviceAddress.isNullOrBlank()) {
                            showBtPickerDialog = true
                        } else {
                            onToggleSafeBrowsing(!safeBrowsingState.enabled)
                        }
                    },
                    onToggleAdBlock = { onToggleAdBlock(!adBlockEnabled) }
                )
            }

            // 2. PRIVACY section right above the fold
            item(key = "privacy_section") {
                val killPinned = BrowViewModel.STARTUP_KILL_SWITCH in startupEnforcedSettings
                val btPinned = BrowViewModel.STARTUP_SAFE_BROWSING in startupEnforcedSettings

                SettingsSectionCard(title = "Privacy", trailing = pinLegend) {
                    SettingToggleRow(
                        icon = Icons.Default.Security,
                        iconTint = vpnAccent,
                        title = "Private VPN (WARP)",
                        subtitle = buildString {
                            append(vpnState.statusMessage)
                            vpnState.exitColo?.takeIf { vpnConnected && it.isNotBlank() }?.let { append(" · $it") }
                        },
                        subtitleColor = if (vpnConnected) AccentGreen else TextSecondary,
                        checked = vpnConnected || vpnBusy,
                        switchEnabled = !vpnBusy,
                        activeTrackColor = AccentGreen,
                        onCheckedChange = { wantOn ->
                            if (wantOn) onConnectVpn() else onDisconnectVpn()
                        }
                    )
                    if (vpnBusy) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .height(3.dp)
                                .clip(PillShape),
                            color = AccentGold,
                            trackColor = SurfaceBorder
                        )
                    }

                    BrowDivider()

                    SettingToggleRow(
                        icon = Icons.Default.Lock,
                        iconTint = if (vpnState.killSwitchEnabled) AccentPrimary else TextSecondary,
                        title = "Strict Kill Switch",
                        subtitle = if (!vpnState.killSwitchEnabled && killPinned) {
                            "Off for this visit only"
                        } else {
                            "Block all pages when VPN is disconnected"
                        },
                        subtitleColor = if (!vpnState.killSwitchEnabled && killPinned) AccentGold else TextSecondary,
                        checked = vpnState.killSwitchEnabled,
                        onCheckedChange = onToggleKillSwitch,
                        isPinnedOnOpen = killPinned,
                        onTogglePinOnOpen = { onToggleStartupEnforcedSetting(BrowViewModel.STARTUP_KILL_SWITCH, it) }
                    )

                    BrowDivider()

                    SettingToggleRow(
                        icon = Icons.Default.Bluetooth,
                        iconTint = if (safeBrowsingState.enabled) AccentGreen else TextSecondary,
                        title = "Bluetooth Lock",
                        subtitle = when {
                            !safeBrowsingState.enabled && btPinned -> "Off for this visit only"
                            !safeBrowsingState.targetDeviceName.isNullOrBlank() ->
                                "Trusted: ${safeBrowsingState.targetDeviceName} · Tap to change"
                            else -> "Tap to choose trusted earbuds/headset"
                        },
                        subtitleColor = if (!safeBrowsingState.enabled && btPinned) AccentGold else TextSecondary,
                        checked = safeBrowsingState.enabled,
                        activeTrackColor = AccentGreen,
                        onCheckedChange = { wantOn ->
                            if (wantOn && safeBrowsingState.targetDeviceAddress.isNullOrBlank()) {
                                showBtPickerDialog = true
                            } else {
                                onToggleSafeBrowsing(wantOn)
                            }
                        },
                        isPinnedOnOpen = btPinned,
                        onTogglePinOnOpen = { onToggleStartupEnforcedSetting(BrowViewModel.STARTUP_SAFE_BROWSING, it) },
                        onRowClick = { showBtPickerDialog = true }
                    )
                }
            }

            // 3. SHIELDS section
            item(key = "shields_section") {
                val adPinned = BrowViewModel.STARTUP_AD_BLOCK in startupEnforcedSettings
                val popupPinned = BrowViewModel.STARTUP_BLOCK_POPUPS in startupEnforcedSettings

                SettingsSectionCard(title = "Shields", trailing = pinLegend) {
                    SettingToggleRow(
                        icon = Icons.Default.Shield,
                        iconTint = if (adBlockEnabled) AccentPrimary else TextSecondary,
                        title = "Built-in Ad Blocker",
                        subtitle = if (!adBlockEnabled && adPinned) {
                            "Off for this visit only"
                        } else if (adBlockedCount > 0) {
                            "$adBlockedCount trackers & ads blocked"
                        } else {
                            "Blocks ad networks & cosmetic clutter"
                        },
                        subtitleColor = if (!adBlockEnabled && adPinned) AccentGold else TextSecondary,
                        checked = adBlockEnabled,
                        onCheckedChange = onToggleAdBlock,
                        isPinnedOnOpen = adPinned,
                        onTogglePinOnOpen = { onToggleStartupEnforcedSetting(BrowViewModel.STARTUP_AD_BLOCK, it) }
                    )

                    BrowDivider()

                    SettingToggleRow(
                        icon = Icons.Default.Block,
                        iconTint = if (blockPopups) AccentPrimary else TextSecondary,
                        title = "Block Popups & Redirects",
                        subtitle = if (!blockPopups && popupPinned) {
                            "Off for this visit only"
                        } else {
                            "Stops popunders and hijacked tabs"
                        },
                        subtitleColor = if (!blockPopups && popupPinned) AccentGold else TextSecondary,
                        checked = blockPopups,
                        onCheckedChange = onToggleBlockPopups,
                        isPinnedOnOpen = popupPinned,
                        onTogglePinOnOpen = { onToggleStartupEnforcedSetting(BrowViewModel.STARTUP_BLOCK_POPUPS, it) }
                    )

                    BrowDivider()

                    SettingToggleRow(
                        icon = Icons.Default.Extension,
                        iconTint = if (ublockState.isEnabled) AccentGreen else TextSecondary,
                        title = ublockState.name,
                        subtitle = ublockState.statusText,
                        checked = ublockState.isEnabled,
                        isBusy = ublockState.isBusy,
                        activeTrackColor = AccentGreen,
                        onCheckedChange = onToggleUblock
                    )

                    BrowDivider()

                    SettingToggleRow(
                        icon = Icons.Default.Extension,
                        iconTint = if (adguardState.isEnabled) AccentGreen else TextSecondary,
                        title = adguardState.name,
                        subtitle = adguardState.statusText,
                        checked = adguardState.isEnabled,
                        isBusy = adguardState.isBusy,
                        activeTrackColor = AccentGreen,
                        onCheckedChange = onToggleAdguard
                    )

                    BrowDivider()
                    ExpandableBlockedPopupsSection(
                        blockedPopups = blockedPopups,
                        onAllowPopup = onAllowBlockedPopup,
                        onRemovePopup = onRemoveBlockedPopup,
                        onClearAll = onClearBlockedPopups
                    )

                    BrowDivider()
                    ExpandableDomainListSection(
                        title = "Allowed popup sites",
                        domains = allowedPopupOrigins,
                        emptyText = "No sites are allowed to open popups.",
                        onRemove = onRemoveAllowedPopupOrigin,
                        onClearAll = onClearAllowedPopupOrigins
                    )

                    BrowDivider()
                    ExpandableDomainListSection(
                        title = "Blocked ad domains",
                        domains = learnedAdDomains,
                        emptyText = "No custom ad domains learned yet.",
                        onRemove = onRemoveLearnedAdDomain,
                        onClearAll = onClearLearnedAdDomains
                    )
                }
            }

            // 4. BROWSING section
            item(key = "browsing_section") {
                val doomPinned = BrowViewModel.STARTUP_DISABLE_INFINITE_SCROLL in startupEnforcedSettings
                val chromePinned = BrowViewModel.STARTUP_CHROME_COMPAT in startupEnforcedSettings

                SettingsSectionCard(title = "Browsing & Video", trailing = pinLegend) {
                    SettingToggleRow(
                        icon = Icons.Default.PauseCircleOutline,
                        iconTint = if (disableInfiniteScroll) AccentPrimary else TextSecondary,
                        title = "Stop Doomscroll",
                        subtitle = if (!disableInfiniteScroll && doomPinned) {
                            "Off for this visit only"
                        } else {
                            "Prevents endless auto-loading feeds"
                        },
                        subtitleColor = if (!disableInfiniteScroll && doomPinned) AccentGold else TextSecondary,
                        checked = disableInfiniteScroll,
                        onCheckedChange = onToggleDisableInfiniteScroll,
                        isPinnedOnOpen = doomPinned,
                        onTogglePinOnOpen = { onToggleStartupEnforcedSetting(BrowViewModel.STARTUP_DISABLE_INFINITE_SCROLL, it) }
                    )

                    BrowDivider()

                    SettingToggleRow(
                        icon = Icons.Default.Headphones,
                        iconTint = if (allowBackgroundVideo) AccentPrimary else TextSecondary,
                        title = "Background Video Play",
                        subtitle = "Keep audio playing when switching apps",
                        checked = allowBackgroundVideo,
                        onCheckedChange = onToggleAllowBackgroundVideo
                    )

                    BrowDivider()

                    SettingToggleRow(
                        icon = Icons.Default.DesktopWindows,
                        iconTint = if (desktopMode) AccentPrimary else TextSecondary,
                        title = "Desktop Mode (Global)",
                        subtitle = "Request desktop layout across all sites",
                        checked = desktopMode,
                        onCheckedChange = onToggleDesktopMode
                    )

                    BrowDivider()
                    ExpandableDomainListSection(
                        title = "Remembered desktop sites",
                        domains = desktopSiteDomains,
                        emptyText = "No per-site desktop overrides saved.",
                        onRemove = onRemoveDesktopSiteDomain,
                        onClearAll = onClearDesktopSiteDomains
                    )

                    BrowDivider()

                    SettingToggleRow(
                        icon = Icons.Default.VideoSettings,
                        iconTint = if (chromeCompatMode) AccentPrimary else TextSecondary,
                        title = "Chrome Video Mode",
                        subtitle = if (!chromeCompatMode && chromePinned) {
                            "Off for this visit only"
                        } else {
                            "Spoofs Chrome UA for strict video hosts"
                        },
                        subtitleColor = if (!chromeCompatMode && chromePinned) AccentGold else TextSecondary,
                        checked = chromeCompatMode,
                        onCheckedChange = onToggleChromeCompatMode,
                        isPinnedOnOpen = chromePinned,
                        onTogglePinOnOpen = { onToggleStartupEnforcedSetting(BrowViewModel.STARTUP_CHROME_COMPAT, it) }
                    )

                    BrowDivider()
                    ExpandableDomainListSection(
                        title = "Remembered Chrome-mode sites",
                        domains = chromeSiteDomains,
                        emptyText = "No per-site Chrome-mode overrides saved.",
                        onRemove = onRemoveChromeSiteDomain,
                        onClearAll = onClearChromeSiteDomains
                    )
                }
            }

            // 5. LOCAL WI-FI AUTO-SYNC (compact when off, full controls when on)
            item(key = "wifi_sync") {
                LocalWifiSyncSettingsCard(
                    state = wifiSyncState,
                    onToggleEnabled = onToggleWifiSync,
                    onStartPairing = onStartWifiPairing,
                    onCancelPairing = onCancelWifiPairing,
                    onPairPeer = onPairWifiPeer,
                    onSyncNow = onSyncWifiNow,
                    onUnpairDevice = onUnpairWifiDevice,
                    onOpenRemoteTab = { url ->
                        onOpenArchivedUrl(url)
                        onDismiss()
                    }
                )
            }

            // 6. ARCHIVE & APP section
            item(key = "library_app_section") {
                val hasUpdate = updateInfo?.isUpdateAvailable == true
                SettingsSectionCard(title = "Archive & App") {
                    ExpandableMediaArchiveSection(
                        archivedVideos = archivedVideos,
                        archivedPlaylists = archivedPlaylists,
                        onOpenUrl = { url ->
                            onOpenArchivedUrl(url)
                            onDismiss()
                        },
                        onCopyUrl = onCopyArchivedUrl,
                        onDeleteVideo = onDeleteArchivedVideo,
                        onDeletePlaylist = onDeleteArchivedPlaylist,
                        onClearArchive = onClearArchive
                    )

                    BrowDivider()

                    SettingActionRow(
                        icon = Icons.Default.SystemUpdate,
                        iconTint = if (hasUpdate) AccentGreen else AccentPrimary,
                        title = if (hasUpdate) "Update Ready (v${updateInfo?.latestVersionName})" else "App Updates",
                        subtitle = otaStatusMessage ?: if (hasUpdate) {
                            "Fast delta update ready to install"
                        } else {
                            "Installed: v${BuildConfig.VERSION_NAME}"
                        },
                        actionLabel = when {
                            otaProgress != null -> "${(otaProgress * 100f).toInt()}%"
                            hasUpdate -> "Install"
                            else -> "Check"
                        },
                        actionContainerColor = if (hasUpdate) AccentGreen else SurfaceHover,
                        actionContentColor = if (hasUpdate) BgObsidian else TextPrimary,
                        enabled = otaProgress == null,
                        onActionClick = { if (hasUpdate) onInstallUpdate() else onCheckUpdates() }
                    )

                    if (otaProgress != null) {
                        LinearProgressIndicator(
                            progress = { otaProgress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .height(3.dp)
                                .clip(PillShape),
                            color = AccentGreen,
                            trackColor = SurfaceBorder
                        )
                    }

                    BrowDivider()

                    SettingActionRow(
                        icon = Icons.Default.BugReport,
                        iconTint = TextSecondary,
                        title = "Site Diagnostics",
                        subtitle = "Export sanitized media & player snapshot",
                        actionLabel = "Export",
                        onActionClick = {
                            onDebugSite()
                            onDismiss()
                        }
                    )
                }
            }

            item { Spacer(Modifier.height(6.dp)) }
        }
    }

    if (showBtPickerDialog) {
        BluetoothDevicePickerDialog(
            safeBrowsingState = safeBrowsingState,
            onSelectDevice = { dev ->
                onSelectBluetoothDevice(dev)
                if (!safeBrowsingState.enabled) {
                    onToggleSafeBrowsing(true)
                }
            },
            onRequestPermission = onRequestBluetoothPermission,
            onDismiss = { showBtPickerDialog = false }
        )
    }
}

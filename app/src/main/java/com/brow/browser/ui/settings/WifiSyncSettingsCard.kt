package com.brow.browser.ui.settings

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brow.browser.sync.DiscoveredSyncPeer
import com.brow.browser.sync.PairedSyncDevice
import com.brow.browser.sync.WifiSyncQrHelper
import com.brow.browser.sync.WifiSyncUiState
import com.brow.browser.ui.components.BrowAlertDialog
import com.brow.browser.ui.components.BrowBadge
import com.brow.browser.ui.components.BrowConfirmDialog
import com.brow.browser.ui.components.BrowDivider
import com.brow.browser.ui.components.BrowPrimaryButton
import com.brow.browser.ui.components.BrowSecondaryButton
import com.brow.browser.ui.components.BrowSectionHeader
import com.brow.browser.ui.components.BrowTextField
import com.brow.browser.ui.components.browSwitchColors
import com.brow.browser.ui.components.formatBytesCompact
import com.brow.browser.ui.components.formatDisplayUrl
import com.brow.browser.ui.components.formatRelativeSyncTime
import com.brow.browser.ui.theme.AccentGreen
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.AccentRed
import com.brow.browser.ui.theme.BrowRadius
import com.brow.browser.ui.theme.PillShape
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.SurfaceHover
import com.brow.browser.ui.theme.SurfaceSlate
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary
import com.brow.browser.ui.theme.TextTertiary
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Local Wi-Fi Auto-Sync settings card:
 * - Compact single-row card when disabled so Privacy & Shields stay above the fold
 * - Generates QR bitmaps asynchronously off the UI thread (produceState on Dispatchers.Default)
 * - Uses numeric keyboards, separate dialog inputs, accurate "Show QR" copy, and Unpair confirmation
 */
@Composable
fun LocalWifiSyncSettingsCard(
    state: WifiSyncUiState,
    onToggleEnabled: (Boolean) -> Unit,
    onStartPairing: () -> Unit,
    onCancelPairing: () -> Unit,
    onPairPeer: (host: String, port: Int, code: String) -> Unit,
    onSyncNow: (deviceId: String?) -> Unit,
    onUnpairDevice: (String) -> Unit,
    onOpenRemoteTab: (String) -> Unit
) {
    val context = LocalContext.current
    var peerToPair by remember { mutableStateOf<DiscoveredSyncPeer?>(null) }
    var showManualPairDialog by remember { mutableStateOf(false) }
    var deviceToUnpair by remember { mutableStateOf<PairedSyncDevice?>(null) }
    var remoteTabsExpanded by remember { mutableStateOf(false) }

    val qrScannerLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val raw = result.contents?.trim()
        if (!raw.isNullOrBlank()) {
            val parsed = WifiSyncQrHelper.parsePairingQrUri(raw)
            if (parsed != null) {
                onPairPeer(parsed.host, parsed.port, parsed.code)
            } else {
                Toast.makeText(context, "Not a valid Brow Sync QR code", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val qrUri = remember(state.activePairingCode, state.localAddress, state.listeningPort, state.deviceName, state.deviceId) {
        val code = state.activePairingCode
        val host = state.localAddress
        if (!code.isNullOrBlank() && !host.isNullOrBlank() && state.listeningPort > 0) {
            WifiSyncQrHelper.buildPairingQrUri(
                host = host,
                port = state.listeningPort,
                code = code,
                deviceName = state.deviceName,
                deviceId = state.deviceId
            )
        } else null
    }

    // Offload QR encoding to Dispatchers.Default so Compose never janks
    val qrBitmap by produceState<Bitmap?>(initialValue = null, qrUri) {
        value = if (qrUri == null) null else withContext(Dispatchers.Default) {
            WifiSyncQrHelper.generateQrBitmap(qrUri, 512)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BrowSectionHeader(
            title = "Device Sync",
            trailing = if (state.pairedDevices.isNotEmpty()) {
                {
                    Text(
                        text = "${state.pairedDevices.size} paired",
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentGreen
                    )
                }
            } else null
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(BrowRadius.lg),
            colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
            border = BorderStroke(
                width = 1.dp,
                color = if (state.enabled) AccentPrimary.copy(alpha = 0.45f) else SurfaceBorder
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header row (always visible — compact when disabled!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SettingsIconBadge(
                        icon = Icons.Default.Wifi,
                        tint = if (state.enabled) AccentGreen else TextSecondary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Local Wi-Fi Auto-Sync",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = when {
                                !state.enabled -> "Private LAN-only sync · Zero cloud"
                                state.isSyncing -> "Syncing on local Wi-Fi..."
                                state.lastSyncedAt > 0L -> "Synced ${formatRelativeSyncTime(state.lastSyncedAt)}"
                                else -> state.statusMessage
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.enabled) AccentGreen else TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = state.enabled,
                        onCheckedChange = onToggleEnabled,
                        colors = browSwitchColors(AccentGreen)
                    )
                }

                // Expand full sync controls only while enabled
                if (state.enabled) {
                    if (state.isSyncing) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(PillShape),
                            color = AccentGreen,
                            trackColor = SurfaceBorder
                        )
                    }

                    state.lastPairingFeedback?.takeIf { it.isNotBlank() }?.let { fb ->
                        val fbColor = if (state.lastPairingIsError) AccentRed else AccentGreen
                        Text(
                            text = fb,
                            style = MaterialTheme.typography.bodySmall,
                            color = fbColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(BrowRadius.sm))
                                .background(fbColor.copy(alpha = 0.12f))
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }

                    // Local address + storage summary
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(BrowRadius.sm))
                            .background(SurfaceSlate)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (!state.localAddress.isNullOrBlank() && state.listeningPort > 0) {
                                "${state.localAddress}:${state.listeningPort}"
                            } else {
                                "Waiting for Wi-Fi address"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        Text(
                            text = "${formatBytesCompact(state.syncStorageBytes)} / ${formatBytesCompact(state.maxSyncBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextTertiary
                        )
                    }

                    // Primary 3-button action strip: Scan QR · Show QR · Sync Now
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BrowSecondaryButton(
                            text = "Scan QR",
                            icon = Icons.Default.QrCodeScanner,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            onClick = {
                                val opts = ScanOptions().apply {
                                    setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                    setPrompt("Scan Brow Sync QR on your other device")
                                    setBeepEnabled(false)
                                    setOrientationLocked(true)
                                }
                                qrScannerLauncher.launch(opts)
                            }
                        )
                        BrowSecondaryButton(
                            text = if (state.activePairingCode != null) "Hide QR" else "Show QR",
                            icon = Icons.Default.QrCode2,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            onClick = {
                                if (state.activePairingCode != null) onCancelPairing() else onStartPairing()
                            }
                        )
                        if (state.pairedDevices.isNotEmpty()) {
                            BrowPrimaryButton(
                                text = "Sync",
                                icon = Icons.Default.Sync,
                                enabled = !state.isSyncing,
                                modifier = Modifier.weight(0.85f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                onClick = { onSyncNow(null) }
                            )
                        }
                    }

                    // Inline QR & 6-digit pairing code panel
                    state.activePairingCode?.let { code ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(BrowRadius.md))
                                .background(SurfaceSlate)
                                .border(1.dp, AccentPrimary.copy(alpha = 0.4f), RoundedCornerShape(BrowRadius.md))
                                .padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            qrBitmap?.let { bmp ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(BrowRadius.md))
                                        .background(Color.White)
                                        .padding(10.dp)
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Pairing QR code",
                                        modifier = Modifier.size(164.dp)
                                    )
                                }
                            }
                            Text(
                                text = code.chunked(3).joinToString(" "),
                                style = MaterialTheme.typography.headlineSmall.copy(letterSpacing = 4.sp),
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Scan with your other phone or enter this 6-digit code",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    // Nearby unpaired devices
                    val unpairedPeers = remember(state.nearbyPeers, state.pairedDevices) {
                        val pairedIds = state.pairedDevices.mapTo(mutableSetOf()) { it.deviceId }
                        state.nearbyPeers.filterNot { it.deviceId in pairedIds }
                    }
                    if (unpairedPeers.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Nearby on Wi-Fi", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                            unpairedPeers.forEach { peer ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(BrowRadius.sm))
                                        .background(SurfaceSlate)
                                        .clickable { peerToPair = peer }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.Devices, contentDescription = null, tint = AccentPrimary, modifier = Modifier.size(18.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(peer.deviceName, style = MaterialTheme.typography.labelLarge, color = TextPrimary, maxLines = 1)
                                        Text("${peer.host}:${peer.port}", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                                    }
                                    BrowBadge(
                                        text = "Pair",
                                        containerColor = AccentPrimary.copy(alpha = 0.16f),
                                        contentColor = AccentPrimary
                                    )
                                }
                            }
                        }
                    }

                    // Paired devices
                    if (state.pairedDevices.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Paired Devices", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                            state.pairedDevices.forEach { device ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(BrowRadius.sm))
                                        .background(SurfaceSlate)
                                        .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.Devices, contentDescription = null, tint = AccentGreen, modifier = Modifier.size(18.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(device.deviceName, style = MaterialTheme.typography.labelLarge, color = TextPrimary, maxLines = 1)
                                        Text(
                                            text = if (device.lastSyncedAt > 0L) {
                                                "Synced ${formatRelativeSyncTime(device.lastSyncedAt)}"
                                            } else {
                                                device.lastKnownHost ?: "Ready on Wi-Fi"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextTertiary
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .clickable { onSyncNow(device.deviceId) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Sync, contentDescription = "Sync now", tint = AccentPrimary, modifier = Modifier.size(16.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .clickable { deviceToUnpair = device },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.LinkOff, contentDescription = "Unpair", tint = AccentRed, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }

                    // Remote open tabs from paired devices
                    val remoteTabCount = state.remoteDeviceTabs.sumOf { it.tabs.size }
                    if (remoteTabCount > 0) {
                        BrowDivider()
                        SettingsExpandableGroup(
                            title = "Tabs from other devices",
                            count = remoteTabCount,
                            expanded = remoteTabsExpanded,
                            onToggleExpanded = { remoteTabsExpanded = !remoteTabsExpanded }
                        ) {
                            state.remoteDeviceTabs.forEach { deviceGroup ->
                                Text(
                                    text = deviceGroup.deviceName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AccentPrimary
                                )
                                deviceGroup.tabs.forEach { tab ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(BrowRadius.sm))
                                            .background(SurfaceSlate)
                                            .clickable { onOpenRemoteTab(tab.url) }
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = tab.title.ifBlank { tab.siteDomain },
                                                style = MaterialTheme.typography.labelLarge,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = formatDisplayUrl(tab.url),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextTertiary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Icon(
                                            Icons.AutoMirrored.Filled.OpenInNew,
                                            contentDescription = "Open tab",
                                            tint = AccentPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = { showManualPairDialog = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("Pair by IP instead", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        }
                    }
                }
            }
        }
    }

    // Nearby peer pairing dialog (separate state + accurate "Show QR" copy + numeric keyboard)
    peerToPair?.let { peer ->
        var code by remember(peer.deviceId) { mutableStateOf("") }
        BrowAlertDialog(
            onDismissRequest = { peerToPair = null },
            title = "Pair with ${peer.deviceName}",
            confirmButton = {
                BrowPrimaryButton(
                    text = "Pair",
                    enabled = code.length == 6,
                    onClick = {
                        onPairPeer(peer.host, peer.port, code)
                        peerToPair = null
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { peerToPair = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        ) {
            Text(
                text = "Tap \"Show QR\" on ${peer.deviceName} and enter the 6-digit code shown there.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Spacer(Modifier.height(10.dp))
            BrowTextField(
                value = code,
                onValueChange = { code = it.filter { ch -> ch.isDigit() }.take(6) },
                label = "6-digit pairing code",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
        }
    }

    // Manual IP pairing dialog
    if (showManualPairDialog) {
        var host by remember { mutableStateOf("") }
        var portText by remember { mutableStateOf("47821") }
        var code by remember { mutableStateOf("") }
        val portNum = portText.toIntOrNull() ?: 0
        BrowAlertDialog(
            onDismissRequest = { showManualPairDialog = false },
            title = "Pair by IP Address",
            confirmButton = {
                BrowPrimaryButton(
                    text = "Pair",
                    enabled = host.isNotBlank() && portNum in 1..65535 && code.length == 6,
                    onClick = {
                        onPairPeer(host.trim(), portNum, code)
                        showManualPairDialog = false
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { showManualPairDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        ) {
            Text(
                text = "Tap \"Show QR\" on the other phone and enter its Wi-Fi IP, port, and 6-digit code.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Spacer(Modifier.height(10.dp))
            BrowTextField(value = host, onValueChange = { host = it }, label = "Local IP (e.g. 192.168.1.42)")
            Spacer(Modifier.height(8.dp))
            BrowTextField(
                value = portText,
                onValueChange = { portText = it.filter { ch -> ch.isDigit() }.take(5) },
                label = "Port",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            Spacer(Modifier.height(8.dp))
            BrowTextField(
                value = code,
                onValueChange = { code = it.filter { ch -> ch.isDigit() }.take(6) },
                label = "6-digit code",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
        }
    }

    deviceToUnpair?.let { dev ->
        BrowConfirmDialog(
            title = "Unpair ${dev.deviceName}?",
            message = "This stops automatic local Wi-Fi syncing with ${dev.deviceName}. Existing synced data stays on both devices.",
            confirmLabel = "Unpair",
            onConfirm = {
                onUnpairDevice(dev.deviceId)
                deviceToUnpair = null
            },
            onDismiss = { deviceToUnpair = null }
        )
    }
}

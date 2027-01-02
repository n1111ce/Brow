package com.brow.browser.ui.browser

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.brow.browser.data.VpnUiState
import com.brow.browser.safebrowsing.SafeBrowsingState
import com.brow.browser.ui.components.BrowBadge
import com.brow.browser.ui.components.BrowPrimaryButton
import com.brow.browser.ui.components.BrowSecondaryButton
import com.brow.browser.ui.components.BrowStatusGate
import com.brow.browser.ui.components.VpnStatusVisuals
import com.brow.browser.ui.theme.AccentGold
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.AccentRed
import com.brow.browser.ui.theme.PillShape
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.TextSecondary

@Composable
fun VpnKillSwitchGate(
    vpnState: VpnUiState,
    blockedUrl: String?,
    onConnectVpn: () -> Unit,
    onDisableKillSwitch: () -> Unit,
    onGoHome: () -> Unit
) {
    val isBusy = VpnStatusVisuals.isBusy(vpnState.status)
    val accent = VpnStatusVisuals.accentColor(vpnState.status)

    BrowStatusGate(
        icon = Icons.Default.Security,
        accentColor = if (isBusy) accent else AccentPrimary,
        title = if (isBusy) "Connecting Private Tunnel…" else "Kill Switch Active",
        subtitle = buildString {
            append(vpnState.statusMessage)
            if (!blockedUrl.isNullOrBlank()) {
                append("\nWaiting to load: $blockedUrl")
            }
        },
        extraContent = if (isBusy) {
            {
                LinearProgressIndicator(
                    modifier = Modifier
                        .width(200.dp)
                        .height(3.5.dp)
                        .clip(PillShape),
                    color = accent,
                    trackColor = SurfaceBorder
                )
            }
        } else null,
        primaryAction = {
            BrowPrimaryButton(
                text = if (isBusy) "Connecting…" else "Connect Private VPN",
                icon = Icons.Default.Security,
                enabled = !isBusy,
                onClick = onConnectVpn
            )
        },
        secondaryAction = {
            TextButton(onClick = onDisableKillSwitch) {
                Text("Temporarily disable Kill Switch", color = TextSecondary)
            }
            TextButton(onClick = onGoHome) {
                Text("Back to Shortcuts", color = TextSecondary)
            }
        }
    )
}

@Composable
fun SafeBrowsingLockGate(
    state: SafeBrowsingState,
    onRefreshConnection: () -> Unit,
    onRequestPermission: () -> Unit
) {
    val targetName = state.targetDeviceName?.takeIf { it.isNotBlank() } ?: "Trusted Bluetooth Device"
    val subtitle = when {
        !state.hasBluetoothPermission ->
            "Grant Bluetooth permission so Brow can verify that \"$targetName\" is actively connected."
        state.isTargetLinkPresentButNotAudioOutput ->
            "\"$targetName\" is connected, but audio is not routed to it yet. Switch media output to \"$targetName\" to unlock."
        else ->
            "Connect your trusted device \"$targetName\" to unlock Brow and resume browsing."
    }

    BrowStatusGate(
        icon = Icons.Default.BluetoothDisabled,
        accentColor = AccentGold,
        title = "Bluetooth Lock Active",
        subtitle = subtitle,
        badge = {
            BrowBadge(
                text = targetName,
                containerColor = AccentGold.copy(alpha = 0.16f),
                contentColor = AccentGold
            )
        },
        primaryAction = {
            if (!state.hasBluetoothPermission) {
                BrowPrimaryButton(
                    text = "Grant Bluetooth Permission",
                    onClick = onRequestPermission
                )
            } else {
                BrowPrimaryButton(
                    text = "Check Connection",
                    icon = Icons.Default.Refresh,
                    onClick = onRefreshConnection
                )
            }
        }
    )
}

@Composable
fun PageErrorView(
    errorMessage: String,
    onRetry: () -> Unit,
    onGoHome: () -> Unit,
    onReconnectVpn: () -> Unit
) {
    BrowStatusGate(
        icon = Icons.Default.CloudOff,
        accentColor = AccentRed,
        title = "Page Unavailable",
        subtitle = errorMessage,
        primaryAction = {
            BrowPrimaryButton(
                text = "Try Again",
                icon = Icons.Default.Refresh,
                onClick = onRetry
            )
        },
        secondaryAction = {
            Spacer(Modifier.height(4.dp))
            BrowSecondaryButton(
                text = "Reconnect VPN",
                icon = Icons.Default.Security,
                onClick = onReconnectVpn,
                modifier = Modifier.fillMaxWidth(0.65f)
            )
            TextButton(onClick = onGoHome) {
                Text("Back to Shortcuts", color = TextSecondary)
            }
        }
    )
}

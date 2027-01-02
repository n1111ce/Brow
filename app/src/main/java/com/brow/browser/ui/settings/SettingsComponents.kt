package com.brow.browser.ui.settings

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.brow.browser.data.BlockedPopupEvent
import com.brow.browser.data.VpnStatus
import com.brow.browser.data.VpnUiState
import com.brow.browser.safebrowsing.PairedBtDevice
import com.brow.browser.safebrowsing.SafeBrowsingState
import com.brow.browser.ui.components.BrowAlertDialog
import com.brow.browser.ui.components.BrowConfirmDialog
import com.brow.browser.ui.components.BrowPrimaryButton
import com.brow.browser.ui.components.BrowSectionHeader
import com.brow.browser.ui.components.VpnStatusVisuals
import com.brow.browser.ui.components.browSwitchColors
import com.brow.browser.ui.theme.AccentGold
import com.brow.browser.ui.theme.AccentGreen
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.AccentRed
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

@Composable
fun SettingsSectionCard(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BrowSectionHeader(title = title, trailing = trailing)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(BrowRadius.lg),
            colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
            border = BorderStroke(1.dp, SurfaceBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                content = content
            )
        }
    }
}

@Composable
fun SettingsIconBadge(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(34.dp)
            .clip(RoundedCornerShape(BrowRadius.sm))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * Unified settings toggle row supporting icon badge, optional pin-on-open button,
 * busy spinner (for uBlock/AdGuard installs), disabled state, and row tap action.
 */
@Composable
fun SettingToggleRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitleColor: Color = TextSecondary,
    switchEnabled: Boolean = true,
    activeTrackColor: Color = AccentPrimary,
    isBusy: Boolean = false,
    isPinnedOnOpen: Boolean? = null,
    onTogglePinOnOpen: ((Boolean) -> Unit)? = null,
    onRowClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onRowClick != null) {
                    Modifier
                        .clip(RoundedCornerShape(BrowRadius.sm))
                        .clickable(onClick = onRowClick)
                } else Modifier
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SettingsIconBadge(icon = icon, tint = iconTint)

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isPinnedOnOpen != null && onTogglePinOnOpen != null) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (isPinnedOnOpen) AccentGold.copy(alpha = 0.16f) else Color.Transparent)
                    .clickable {
                        val next = !isPinnedOnOpen
                        onTogglePinOnOpen(next)
                        Toast.makeText(
                            context,
                            if (next) "$title pinned: auto-ON every open" else "$title unpinned",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPinnedOnOpen) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = if (isPinnedOnOpen) "Unpin auto-on" else "Pin auto-on every open",
                    tint = if (isPinnedOnOpen) AccentGold else TextTertiary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        if (isBusy) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
                color = AccentPrimary
            )
        } else {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = switchEnabled,
                colors = browSwitchColors(activeTrackColor)
            )
        }
    }
}

/**
 * Unified icon + title/subtitle + pill CTA row (used for App Updates & Site Diagnostics).
 */
@Composable
fun SettingActionRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    actionLabel: String,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier,
    actionContainerColor: Color = SurfaceHover,
    actionContentColor: Color = TextPrimary,
    enabled: Boolean = true
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SettingsIconBadge(icon = icon, tint = iconTint)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .clip(PillShape)
                .background(if (enabled) actionContainerColor else SurfaceSlate)
                .border(1.dp, SurfaceBorder, PillShape)
                .clickable(enabled = enabled, onClick = onActionClick)
                .padding(horizontal = 13.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) actionContentColor else TextTertiary
            )
        }
    }
}

/**
 * Consistent expandable accordion row with trailing chevron and optional destructive Clear action.
 */
@Composable
fun SettingsExpandableGroup(
    title: String,
    count: Int,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    modifier: Modifier = Modifier,
    clearLabel: String? = null,
    onClearConfirmed: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    var confirmClear by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(BrowRadius.sm))
                .clickable(onClick = onToggleExpanded)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$title ($count)",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
            if (expanded && count > 0 && clearLabel != null && onClearConfirmed != null) {
                TextButton(
                    onClick = { confirmClear = true },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(clearLabel, style = MaterialTheme.typography.labelMedium, color = AccentRed)
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                content = content
            )
        }
    }

    if (confirmClear && onClearConfirmed != null) {
        BrowConfirmDialog(
            title = "${clearLabel ?: "Clear"} $title?",
            message = "This will clear all $count saved entries in $title.",
            confirmLabel = clearLabel ?: "Clear",
            onConfirm = {
                onClearConfirmed()
                confirmClear = false
            },
            onDismiss = { confirmClear = false }
        )
    }
}

@Composable
fun ExpandableDomainListSection(
    title: String,
    domains: Set<String>,
    emptyText: String,
    onRemove: (String) -> Unit,
    onClearAll: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val sortedDomains = remember(domains) { domains.sorted() }

    SettingsExpandableGroup(
        title = title,
        count = sortedDomains.size,
        expanded = expanded,
        onToggleExpanded = { expanded = !expanded },
        clearLabel = "Reset",
        onClearConfirmed = onClearAll
    ) {
        if (sortedDomains.isEmpty()) {
            Text(
                text = emptyText,
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        } else {
            sortedDomains.forEach { domain ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(BrowRadius.sm))
                        .background(SurfaceSlate)
                        .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = domain,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable { onRemove(domain) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Remove $domain",
                            tint = TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ExpandableBlockedPopupsSection(
    blockedPopups: List<BlockedPopupEvent>,
    onAllowPopup: (BlockedPopupEvent) -> Unit,
    onRemovePopup: (BlockedPopupEvent) -> Unit,
    onClearAll: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    SettingsExpandableGroup(
        title = "Blocked popups",
        count = blockedPopups.size,
        expanded = expanded,
        onToggleExpanded = { expanded = !expanded },
        clearLabel = "Clear",
        onClearConfirmed = onClearAll
    ) {
        if (blockedPopups.isEmpty()) {
            Text(
                text = "No popups blocked in this session.",
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        } else {
            blockedPopups.forEach { event ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(BrowRadius.sm))
                        .background(SurfaceSlate)
                        .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = event.popupUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "From ${event.sourceDomain.ifBlank { "page" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextTertiary,
                            maxLines = 1
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable { onAllowPopup(event) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "Allow popup",
                            tint = AccentPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable { onRemovePopup(event) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Remove",
                            tint = TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * 3-tile privacy status glance bar at the top of Settings.
 * Consistent mental model: tapping each tile toggles its protection directly
 * (BT Lock opens picker only if no device has been chosen yet).
 */
@Composable
fun PrivacyGlanceStrip(
    vpnState: VpnUiState,
    safeBrowsingState: SafeBrowsingState,
    adBlockEnabled: Boolean,
    adBlockedCount: Int,
    onToggleVpn: () -> Unit,
    onToggleBluetoothLock: () -> Unit,
    onToggleAdBlock: () -> Unit
) {
    val vpnConnected = vpnState.status == VpnStatus.CONNECTED
    val vpnAccent = VpnStatusVisuals.accentColor(vpnState.status)
    val btActive = safeBrowsingState.enabled
    val btAccent = when {
        !btActive -> TextSecondary
        safeBrowsingState.isLocked -> AccentGold
        else -> AccentGreen
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PrivacyGlanceTile(
            icon = Icons.Default.Security,
            title = "VPN",
            status = VpnStatusVisuals.shortLabel(vpnState),
            active = vpnConnected,
            accentColor = vpnAccent,
            onClick = onToggleVpn,
            modifier = Modifier.weight(1f)
        )
        PrivacyGlanceTile(
            icon = if (safeBrowsingState.isTargetConnected) Icons.Default.BluetoothConnected else Icons.Default.Bluetooth,
            title = "BT Lock",
            status = when {
                !btActive -> "Off"
                safeBrowsingState.targetDeviceName.isNullOrBlank() -> "Pick device"
                safeBrowsingState.isLocked -> "Locked"
                else -> "Unlocked"
            },
            active = btActive,
            accentColor = btAccent,
            onClick = onToggleBluetoothLock,
            modifier = Modifier.weight(1f)
        )
        PrivacyGlanceTile(
            icon = Icons.Default.Shield,
            title = "Shields",
            status = if (adBlockEnabled) {
                if (adBlockedCount > 0) "$adBlockedCount blocked" else "Active"
            } else "Paused",
            active = adBlockEnabled,
            accentColor = if (adBlockEnabled) AccentPrimary else TextSecondary,
            onClick = onToggleAdBlock,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun PrivacyGlanceTile(
    icon: ImageVector,
    title: String,
    status: String,
    active: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(BrowRadius.md)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (active) accentColor.copy(alpha = 0.12f) else SurfaceElevated)
            .border(
                width = 1.dp,
                color = if (active) accentColor.copy(alpha = 0.45f) else SurfaceBorder,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) accentColor else TextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (active) accentColor else SurfaceBorder)
            )
        }
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                maxLines = 1
            )
            Text(
                text = status,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) accentColor else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun BluetoothDevicePickerDialog(
    safeBrowsingState: SafeBrowsingState,
    onSelectDevice: (PairedBtDevice) -> Unit,
    onRequestPermission: () -> Unit,
    onDismiss: () -> Unit
) {
    BrowAlertDialog(
        onDismissRequest = onDismiss,
        title = "Trusted Bluetooth Device",
        confirmButton = {
            if (!safeBrowsingState.hasBluetoothPermission) {
                BrowPrimaryButton(
                    text = "Grant Permission",
                    onClick = {
                        onRequestPermission()
                        onDismiss()
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = TextSecondary)
            }
        }
    ) {
        if (!safeBrowsingState.hasBluetoothPermission) {
            Text(
                text = "Bluetooth permission is required to check if your trusted earbuds or headset are actively connected.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        } else if (safeBrowsingState.pairedDevices.isEmpty()) {
            Text(
                text = "No paired Bluetooth devices found. Pair your headphones in Android Settings first.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        } else {
            Text(
                text = "Brow stays unlocked only while audio is routed to your chosen device:",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                safeBrowsingState.pairedDevices.forEach { device ->
                    val isSelected = device.address == safeBrowsingState.targetDeviceAddress
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(BrowRadius.md))
                            .background(if (isSelected) AccentPrimary.copy(alpha = 0.14f) else SurfaceElevated)
                            .border(
                                1.dp,
                                if (isSelected) AccentPrimary.copy(alpha = 0.6f) else SurfaceBorder,
                                RoundedCornerShape(BrowRadius.md)
                            )
                            .clickable {
                                onSelectDevice(device)
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bluetooth,
                            contentDescription = null,
                            tint = if (isSelected) AccentPrimary else TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = device.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = device.address,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextTertiary
                            )
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Selected",
                                tint = AccentPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

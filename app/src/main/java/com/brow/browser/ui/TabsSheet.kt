package com.brow.browser.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.brow.browser.data.TabItem
import com.brow.browser.ui.components.BrowBottomSheet
import com.brow.browser.ui.components.BrowEmptyCard
import com.brow.browser.ui.components.BrowPillChip
import com.brow.browser.ui.components.BrowPrimaryButton
import com.brow.browser.ui.components.BrowSheetHeader
import com.brow.browser.ui.components.SiteFavicon
import com.brow.browser.ui.components.TabRowCard
import com.brow.browser.ui.theme.AccentRed
import com.brow.browser.ui.theme.PillShape
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary

/**
 * Site-grouped Tabs sheet:
 * - Fixes the vanishing This-Site / All-Sites toggle bug (checks site-specific count vs total tabs)
 * - Uses privacy-safe SiteFavicon (removes Google S2 external domain leak!)
 * - Uses shared TabRowCard (proper rounded ripple clipping & comfortable close targets)
 * - Uses BrowBottomSheet with guaranteed navigation-bar insets
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabsSheet(
    tabs: List<TabItem>,
    activeTabId: String?,
    initialSiteDomain: String? = null,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onCloseSiteGroup: (String) -> Unit,
    onNewTab: () -> Unit,
    onDismiss: () -> Unit
) {
    val siteTabsCount = remember(tabs, initialSiteDomain) {
        if (initialSiteDomain.isNullOrBlank()) 0
        else tabs.count { it.siteDomain == initialSiteDomain }
    }
    val canFilterBySite = !initialSiteDomain.isNullOrBlank() && siteTabsCount > 0 && tabs.size > siteTabsCount
    var showAllSites by remember(initialSiteDomain) { mutableStateOf(initialSiteDomain.isNullOrBlank()) }

    val visibleTabs = remember(tabs, initialSiteDomain, showAllSites, canFilterBySite) {
        if (showAllSites || !canFilterBySite) {
            tabs
        } else {
            tabs.filter { it.siteDomain == initialSiteDomain }
        }
    }
    val groupedTabs = remember(visibleTabs) { visibleTabs.groupBy { it.siteDomain } }
    val listState = rememberLazyListState()
    val lockSheetHeight = remember { tabs.size > 3 }

    BrowBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (lockSheetHeight) Modifier.fillMaxHeight(0.76f) else Modifier)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BrowSheetHeader(
                title = if (!showAllSites && canFilterBySite) initialSiteDomain!! else "Open Tabs",
                subtitle = "${visibleTabs.size} tab${if (visibleTabs.size == 1) "" else "s"} across ${groupedTabs.size} site${if (groupedTabs.size == 1) "" else "s"}",
                trailing = {
                    BrowPrimaryButton(
                        text = "New",
                        icon = Icons.Default.Add,
                        onClick = {
                            onNewTab()
                            onDismiss()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    )
                },
                onClose = onDismiss
            )

            // Fixed toggle pill: stays visible in BOTH states so user can freely switch back & forth
            if (canFilterBySite) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BrowPillChip(
                        label = "This site ($siteTabsCount)",
                        selected = !showAllSites,
                        onClick = { showAllSites = false }
                    )
                    BrowPillChip(
                        label = "All sites (${tabs.size})",
                        selected = showAllSites,
                        onClick = { showAllSites = true }
                    )
                }
            }

            if (visibleTabs.isEmpty()) {
                BrowEmptyCard(
                    icon = Icons.Default.Tab,
                    title = "No open tabs",
                    subtitle = "Tap New or pick a shortcut from your dashboard to start browsing."
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    groupedTabs.forEach { (domain, siteTabs) ->
                        item(key = "header_$domain") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SiteFavicon(
                                    label = domain.ifBlank { "Tab" },
                                    size = 22.dp,
                                    cornerRadius = 6.dp
                                )
                                Text(
                                    text = domain.ifBlank { "Other" },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(PillShape)
                                        .background(SurfaceElevated)
                                        .border(1.dp, SurfaceBorder, PillShape)
                                        .clickable { onCloseSiteGroup(domain) }
                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "Close ${siteTabs.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AccentRed
                                    )
                                }
                            }
                        }

                        items(siteTabs, key = { it.id }) { tab ->
                            TabRowCard(
                                tab = tab,
                                isActive = tab.id == activeTabId,
                                onSelect = {
                                    onSelectTab(tab.id)
                                    onDismiss()
                                },
                                onClose = { onCloseTab(tab.id) }
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}

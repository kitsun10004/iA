package com.triple.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.triple.browser.data.AppSettings
import com.triple.browser.data.TabId
import com.triple.browser.data.TabLoadStatus
import com.triple.browser.data.TabRuntimeState
import com.triple.browser.ui.theme.StatusErrorRed
import com.triple.browser.ui.theme.StatusLoadedGreen
import com.triple.browser.ui.theme.StatusLoadingAmber

@Composable
fun TripleDrawerContent(
    settings: AppSettings,
    activeTab: TabId,
    tabStates: Map<TabId, TabRuntimeState>,
    isDesktopMode: Boolean,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onSelectTab: (TabId) -> Unit,
    onScrollToTop: () -> Unit,
    onOpenInExternalBrowser: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onRequestClearTabData: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visibleTabs = settings.visibleTabs
    val subtitle = visibleTabs.joinToString(" \u2022 ") { settings.labelFor(it) }

    Surface(
        modifier = modifier.width(320.dp).heightIn(max = 640.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(vertical = 12.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
            ) {
                Text(
                    text = "Triple",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            NavigationDrawerItem(
                label = { Text(if (isLoading) "Refreshing…" else "Refresh current tab") },
                selected = false,
                onClick = onRefresh,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null
                    )
                },
                colors = NavigationDrawerItemDefaults.colors(
                    unselectedContainerColor = Color.Transparent
                ),
                modifier = Modifier
                    .padding(NavigationDrawerItemDefaults.ItemPadding)
                    .testTag("menu_refresh_tab")
            )

            visibleTabs.forEach { tabId ->
                val state = tabStates[tabId]
                val selected = tabId == activeTab
                val (dotColor, statusLabel) = statusIndicator(state)

                NavigationDrawerItem(
                    label = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = settings.labelFor(tabId),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    selected = selected,
                    onClick = { onSelectTab(tabId) },
                    icon = {
                        Icon(
                            painter = painterResource(tabId.iconRes),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    badge = {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                                .semantics {
                                    contentDescription = statusLabel
                                }
                        )
                    },
                    colors = NavigationDrawerItemDefaults.colors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        unselectedContainerColor = Color.Transparent
                    ),
                    modifier = Modifier
                        .padding(NavigationDrawerItemDefaults.ItemPadding)
                        .testTag("drawer_tab_${tabId.name.lowercase()}")
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            NavigationDrawerItem(
                label = { Text(stringResource(R.string.action_scroll_to_top)) },
                selected = false,
                onClick = onScrollToTop,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = null
                    )
                },
                colors = NavigationDrawerItemDefaults.colors(
                    unselectedContainerColor = Color.Transparent
                ),
                modifier = Modifier
                    .padding(NavigationDrawerItemDefaults.ItemPadding)
                    .testTag("drawer_scroll_to_top")
            )

            NavigationDrawerItem(
                label = { Text(stringResource(R.string.action_open_in_browser)) },
                selected = false,
                onClick = onOpenInExternalBrowser,
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_open_in_browser),
                        contentDescription = null
                    )
                },
                colors = NavigationDrawerItemDefaults.colors(
                    unselectedContainerColor = Color.Transparent
                ),
                modifier = Modifier
                    .padding(NavigationDrawerItemDefaults.ItemPadding)
                    .testTag("drawer_open_in_browser")
            )

            NavigationDrawerItem(
                label = {
                    Text(
                        if (isDesktopMode) "Desktop site (On)" else "Desktop site"
                    )
                },
                selected = false,
                onClick = onToggleDesktopMode,
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_desktop),
                        contentDescription = null
                    )
                },
                badge = if (isDesktopMode) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Enabled",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    null
                },
                colors = NavigationDrawerItemDefaults.colors(
                    unselectedContainerColor = Color.Transparent
                ),
                modifier = Modifier
                    .padding(NavigationDrawerItemDefaults.ItemPadding)
                    .testTag("drawer_toggle_desktop")
            )

            NavigationDrawerItem(
                label = { Text("Clear current tab data") },
                selected = false,
                onClick = onRequestClearTabData,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = null
                    )
                },
                colors = NavigationDrawerItemDefaults.colors(
                    unselectedContainerColor = Color.Transparent
                ),
                modifier = Modifier
                    .padding(NavigationDrawerItemDefaults.ItemPadding)
                    .testTag("drawer_clear_tab_data")
            )
            }

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            NavigationDrawerItem(
                label = { Text("Settings") },
                selected = false,
                onClick = onOpenSettings,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null
                    )
                },
                colors = NavigationDrawerItemDefaults.colors(
                    unselectedContainerColor = Color.Transparent
                ),
                modifier = Modifier
                    .padding(NavigationDrawerItemDefaults.ItemPadding)
                    .testTag("drawer_settings_button")
            )
        }
    }
}

@Composable
private fun statusIndicator(state: TabRuntimeState?): Pair<Color, String> {
    if (state == null) {
        return MaterialTheme.colorScheme.outlineVariant to "Not loaded"
    }
    return when {
        state.loadStatus == TabLoadStatus.ERROR ->
            StatusErrorRed to "Load failed"
        state.initialLoadSucceeded ->
            StatusLoadedGreen to "Loaded"
        state.loadStatus == TabLoadStatus.LOADING ->
            StatusLoadingAmber to "Loading"
        else ->
            MaterialTheme.colorScheme.outlineVariant to "Pending"
    }
}

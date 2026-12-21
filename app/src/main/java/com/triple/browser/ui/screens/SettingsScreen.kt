package com.triple.browser.ui.screens

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.triple.browser.data.AppSettings
import com.triple.browser.data.TabId
import com.triple.browser.data.ThemeMode
import com.triple.browser.ui.components.ClearAllDataDialog
import com.triple.browser.util.UrlValidationResult
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onCustomTabEnabledChange: (Boolean) -> Unit,
    onCustomTabNameSave: suspend (String) -> Unit,
    onTabOrderChange: (List<TabId>) -> Unit,
    onTabHiddenChange: (TabId, Boolean) -> Unit,
    onToggleDesktopMode: (TabId, Boolean) -> Unit,
    onSaveTabUrl: suspend (TabId, String) -> UrlValidationResult,
    onResetUrls: suspend () -> Unit,
    onClearTabCacheOnly: (TabId) -> Unit,
    onClearAllBrowsingData: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    var showClearAllDialog by remember { mutableStateOf(false) }

    val draftUrls = remember {
        mutableStateMapOf<TabId, String>().apply {
            TabId.ordered.forEach { put(it, settings.urlFor(it)) }
        }
    }
    val urlErrors = remember { mutableStateMapOf<TabId, String?>() }
    var draftCustomName by remember { mutableStateOf(settings.customTabName) }

    LaunchedEffect(settings.urls) {
        TabId.ordered.forEach { tabId ->
            if (urlErrors[tabId] == null) {
                draftUrls[tabId] = settings.urlFor(tabId)
            }
        }
    }
    LaunchedEffect(settings.customTabName) {
        draftCustomName = settings.customTabName
    }

    val configurableTabs = remember(settings.customTabEnabled) {
        if (settings.customTabEnabled) TabId.ordered else TabId.builtIn
    }
    val orderedAvailableTabs = remember(settings.tabOrder, settings.customTabEnabled) {
        settings.tabOrder.filter { it != TabId.CUSTOM || settings.customTabEnabled }
    }
    val visibleCount = settings.visibleTabs.size

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    // Match the main screen so the transparent status bar feels continuous.
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // --- Tabs, Order & Fourth Custom Tab ---
            SettingsSectionCard(
                title = "Tabs & display",
                iconRes = R.drawable.ic_gemini
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onKeepScreenOnChange(!settings.keepScreenOn) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Keep screen on",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = "Prevents screen timeout while Triple is active or generating.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.keepScreenOn,
                        onCheckedChange = onKeepScreenOnChange,
                        modifier = Modifier.testTag("keep_screen_on_switch")
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                Text(
                    text = "Reorder or hide tabs in the navigation drawer (at least one must stay visible).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))

                orderedAvailableTabs.forEachIndexed { idx, tabId ->
                    val isVisible = settings.isTabVisible(tabId)
                    val canHide = !isVisible || visibleCount > 1

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(tabId.iconRes),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = settings.labelFor(tabId),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 10.dp)
                        )
                        IconButton(
                            enabled = idx > 0,
                            onClick = {
                                val next = settings.tabOrder.toMutableList()
                                val from = next.indexOf(tabId)
                                val targetTab = orderedAvailableTabs[idx - 1]
                                val to = next.indexOf(targetTab)
                                if (from >= 0 && to >= 0) {
                                    next[from] = next[to]
                                    next[to] = tabId
                                    onTabOrderChange(next)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "Move ${settings.labelFor(tabId)} up"
                            )
                        }
                        IconButton(
                            enabled = idx < orderedAvailableTabs.lastIndex,
                            onClick = {
                                val next = settings.tabOrder.toMutableList()
                                val from = next.indexOf(tabId)
                                val targetTab = orderedAvailableTabs[idx + 1]
                                val to = next.indexOf(targetTab)
                                if (from >= 0 && to >= 0) {
                                    next[from] = next[to]
                                    next[to] = tabId
                                    onTabOrderChange(next)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Move ${settings.labelFor(tabId)} down"
                            )
                        }
                        Switch(
                            checked = isVisible,
                            enabled = canHide,
                            onCheckedChange = { visible ->
                                onTabHiddenChange(tabId, !visible)
                            }
                        )
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onCustomTabEnabledChange(!settings.customTabEnabled) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Fourth custom tab",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = "Add your own extra HTTPS web app tab.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.customTabEnabled,
                        onCheckedChange = onCustomTabEnabledChange,
                        modifier = Modifier.testTag("custom_tab_switch")
                    )
                }

                if (settings.customTabEnabled) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = draftCustomName,
                        onValueChange = { draftCustomName = it.take(24) },
                        label = { Text("Custom tab name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            enabled = draftCustomName.trim() != settings.customTabName,
                            onClick = {
                                scope.launch {
                                    onCustomTabNameSave(draftCustomName)
                                    onShowMessage("Custom tab name saved")
                                }
                            }
                        ) {
                            Text("Save name")
                        }
                    }
                }
            }

            // --- Web App URLs ---
            SettingsSectionCard(
                title = "Web App URLs",
                iconRes = R.drawable.ic_link
            ) {
                Text(
                    text = "Only valid https:// URLs are allowed. Saving a changed URL reloads that tab.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))

                configurableTabs.forEachIndexed { index, tabId ->
                    val label = settings.labelFor(tabId)
                    val currentDraft = draftUrls[tabId] ?: settings.urlFor(tabId)
                    val errorText = urlErrors[tabId]
                    val isDirty = currentDraft.trim() != settings.urlFor(tabId)

                    Column(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = currentDraft,
                            onValueChange = { updated ->
                                draftUrls[tabId] = updated
                                if (urlErrors[tabId] != null) {
                                    urlErrors[tabId] = null
                                }
                            },
                            label = { Text(label) },
                            placeholder = { Text(tabId.defaultUrl) },
                            isError = errorText != null,
                            supportingText = errorText?.let { msg -> { Text(msg) } },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                enabled = isDirty || errorText != null,
                                onClick = {
                                    scope.launch {
                                        when (val res = onSaveTabUrl(tabId, currentDraft)) {
                                            is UrlValidationResult.Valid -> {
                                                draftUrls[tabId] = res.normalizedUrl
                                                urlErrors[tabId] = null
                                                onShowMessage("$label URL saved")
                                            }
                                            is UrlValidationResult.Invalid -> {
                                                urlErrors[tabId] = res.reason
                                            }
                                        }
                                    }
                                }
                            ) {
                                Text("Save $label")
                            }
                        }
                    }

                    if (index < configurableTabs.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            onResetUrls()
                            TabId.ordered.forEach { tabId ->
                                draftUrls[tabId] = tabId.defaultUrl
                                urlErrors[tabId] = null
                            }
                            onShowMessage("URLs reset to defaults")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Reset to defaults")
                }
            }

            // --- Theme ---
            SettingsSectionCard(
                title = "Theme",
                iconRes = R.drawable.ic_palette
            ) {
                ThemeMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onThemeModeChange(mode) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = settings.themeMode == mode,
                            onClick = { onThemeModeChange(mode) }
                        )
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                val dynamicNote = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    "Material You dynamic colors are active on this device (Android 12+)."
                } else {
                    "Using Triple's static Gemini-inspired palette (dynamic colors require Android 12+)."
                }
                Text(
                    text = dynamicNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // --- Desktop site ---
            SettingsSectionCard(
                title = "Desktop site",
                iconRes = R.drawable.ic_desktop
            ) {
                Text(
                    text = "Uses a desktop Chrome-compatible User-Agent derived from WebView and enables wide viewport scaling.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))

                configurableTabs.forEachIndexed { index, tabId ->
                    val enabled = settings.isDesktopMode(tabId)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleDesktopMode(tabId, !enabled) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                painter = painterResource(tabId.iconRes),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = settings.labelFor(tabId),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = { onToggleDesktopMode(tabId, it) }
                        )
                    }
                    if (index < configurableTabs.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }

            // --- Storage & browsing data ---
            SettingsSectionCard(
                title = "Storage & browsing data",
                iconRes = R.drawable.ic_delete_sweep
            ) {
                Text(
                    text = "Clearing an individual tab's cache removes its cached files, form data, " +
                        "and navigation history while keeping session cookies. Android's WebView " +
                        "CookieManager is shared process-wide across all tabs — clearing all " +
                        "browsing data removes WebStorage and shared cookies, which will likely sign " +
                        "you out of Google accounts in every tab.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))

                configurableTabs.forEach { tabId ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${settings.labelFor(tabId)} cache",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        OutlinedButton(onClick = { onClearTabCacheOnly(tabId) }) {
                            Text("Clear cache")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = { showClearAllDialog = true },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Clear all browsing data & cookies")
                }
            }

            // --- Sign-in limitation ---
            SettingsSectionCard(
                title = "Google sign-in limitation",
                iconRes = R.drawable.ic_shield_warning
            ) {
                Text(
                    text = "Google blocks OAuth sign-in inside embedded Android WebViews " +
                        "(disallowed_useragent). Triple strips WebView markers from the User-Agent " +
                        "as a best-effort workaround, though Google may still reject embedded sign-in " +
                        "at any time. When a block is detected, the banner lets you reload the tab or " +
                        "open the page in your browser (Custom Tabs / default browser). External " +
                        "browsers use separate cookies and cannot sign you in inside Triple.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(modifier = Modifier.padding(start = 12.dp)) {
                        Text(
                            text = "Triple",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Version ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showClearAllDialog) {
        ClearAllDataDialog(
            onConfirm = {
                showClearAllDialog = false
                onClearAllBrowsingData()
            },
            onDismiss = { showClearAllDialog = false }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    iconRes: Int,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            content()
        }
    }
}

package com.triple.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.triple.browser.data.AppSettings
import com.triple.browser.data.PopupWindowState
import com.triple.browser.data.TabId
import com.triple.browser.data.TabLoadStatus
import com.triple.browser.data.TabRuntimeState
import com.triple.browser.data.ThemeMode
import com.triple.browser.data.WebContextMenuRequest
import com.triple.browser.ui.components.AuthFallbackBanner
import com.triple.browser.ui.components.ClearTabDataDialog
import com.triple.browser.ui.components.ErrorOverlay
import com.triple.browser.ui.components.JsDialogHost
import com.triple.browser.ui.components.PopupWebViewOverlay
import com.triple.browser.ui.components.TripleDrawerContent
import com.triple.browser.ui.components.TripleTopBar
import com.triple.browser.ui.components.WebContextMenuDialog
import com.triple.browser.util.ExternalBrowserHelper
import com.triple.browser.util.UrlValidationResult
import com.triple.browser.webview.JsDialogRequest
import com.triple.browser.webview.WebViewController
import kotlinx.coroutines.launch

@Composable
fun MainScreen(
    settings: AppSettings,
    activeTab: TabId,
    tabStates: Map<TabId, TabRuntimeState>,
    popupState: PopupWindowState?,
    contextMenuRequest: WebContextMenuRequest?,
    pendingJsDialog: JsDialogRequest?,
    snackbarHostState: SnackbarHostState,
    webViewController: WebViewController,
    onSelectTab: (TabId) -> Unit,
    onReloadActiveTab: () -> Unit,
    onRetryTab: (TabId) -> Unit,
    onToggleDesktopMode: (TabId, Boolean) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onCustomTabEnabledChange: (Boolean) -> Unit,
    onCustomTabNameSave: suspend (String) -> Unit,
    onTabOrderChange: (List<TabId>) -> Unit,
    onTabHiddenChange: (TabId, Boolean) -> Unit,
    onSaveTabUrl: suspend (TabId, String) -> UrlValidationResult,
    onResetUrls: suspend () -> Unit,
    onClearTabCacheOnly: (TabId) -> Unit,
    onClearTabDataWithCookies: (TabId) -> Unit,
    onClearAllBrowsingData: () -> Unit,
    onDismissAuthBanner: (TabId) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    var showSettings by remember { mutableStateOf(false) }
    var showClearTabDialog by remember { mutableStateOf(false) }

    val activeState = tabStates[activeTab] ?: TabRuntimeState(tabId = activeTab)
    val activeLabel = settings.labelFor(activeTab)
    val isDesktopMode = settings.isDesktopMode(activeTab)
    val canGoBack = activeState.canGoBack
    val homeTab = settings.visibleTabs.first()

    val shouldInterceptBack = popupState != null ||
        drawerState.isOpen ||
        showSettings ||
        canGoBack ||
        activeTab != homeTab

    BackHandler(enabled = shouldInterceptBack) {
        when {
            popupState != null -> {
                if (!webViewController.goBackPopup()) {
                    webViewController.closePopupWindow()
                }
            }
            drawerState.isOpen -> {
                scope.launch { drawerState.close() }
            }
            showSettings -> {
                showSettings = false
            }
            webViewController.canActiveTabGoBack() -> {
                webViewController.goBackActiveTab()
            }
            activeTab != homeTab -> {
                onSelectTab(homeTab)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = !showSettings && popupState == null,
            drawerContent = {
                TripleDrawerContent(
                    settings = settings,
                    activeTab = activeTab,
                    tabStates = tabStates,
                    onSelectTab = { tabId ->
                        onSelectTab(tabId)
                        scope.launch { drawerState.close() }
                    },
                    onOpenSettings = {
                        scope.launch {
                            drawerState.close()
                            showSettings = true
                        }
                    }
                )
            }
        ) {
            Scaffold(
                topBar = {
                    TripleTopBar(
                        title = activeState.displayTitle(activeLabel),
                        progress = activeState.progress,
                        isLoading = activeState.loadStatus == TabLoadStatus.LOADING,
                        isDesktopMode = isDesktopMode,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onRefresh = onReloadActiveTab,
                        onScrollToTop = { webViewController.scrollToTopActiveTab() },
                        onOpenInExternalBrowser = {
                            val currentUrl = webViewController.activeTabUrl()
                            if (!ExternalBrowserHelper.openInExternalBrowser(context, currentUrl)) {
                                onShowMessage("No browser app found to open this URL")
                            }
                        },
                        onRequestClearTabData = { showClearTabDialog = true },
                        onToggleDesktopMode = {
                            onToggleDesktopMode(activeTab, !isDesktopMode)
                        }
                    )
                },
                snackbarHost = {
                    if (!showSettings) {
                        SnackbarHost(hostState = snackbarHostState)
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                        .imePadding()
                ) {
                    val blockedUrl = activeState.authBlockedUrl
                    AnimatedVisibility(
                        visible = blockedUrl != null,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        if (blockedUrl != null) {
                            AuthFallbackBanner(
                                onOpenInBrowser = {
                                    if (!ExternalBrowserHelper.openInCustomTab(context, blockedUrl)) {
                                        onShowMessage("No browser app available to open this URL")
                                    }
                                },
                                onReloadTab = onReloadActiveTab,
                                onDismiss = { onDismissAuthBanner(activeTab) }
                            )
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        AndroidView(
                            factory = { webViewController.container },
                            modifier = Modifier.fillMaxSize()
                        )

                        val errorMessage = activeState.errorMessage
                        if (errorMessage != null) {
                            ErrorOverlay(
                                tabName = activeLabel,
                                errorMessage = errorMessage,
                                onRetry = { onRetryTab(activeTab) },
                                onOpenInBrowser = {
                                    val url = webViewController.activeTabUrl()
                                    if (!ExternalBrowserHelper.openInCustomTab(context, url)) {
                                        onShowMessage("No browser app available to open this URL")
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = popupState != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            if (popupState != null) {
                PopupWebViewOverlay(
                    popupState = popupState,
                    popupContainer = webViewController.popupContainer,
                    onOpenInBrowser = {
                        val url = webViewController.popupUrl()
                        if (url.isBlank() || !ExternalBrowserHelper.openInCustomTab(context, url)) {
                            onShowMessage("No browser app available to open this URL")
                        }
                    },
                    onClose = { webViewController.closePopupWindow() }
                )
            }
        }

        if (showSettings) {
            SettingsScreen(
                settings = settings,
                snackbarHostState = snackbarHostState,
                onNavigateBack = { showSettings = false },
                onThemeModeChange = onThemeModeChange,
                onKeepScreenOnChange = onKeepScreenOnChange,
                onCustomTabEnabledChange = onCustomTabEnabledChange,
                onCustomTabNameSave = onCustomTabNameSave,
                onTabOrderChange = onTabOrderChange,
                onTabHiddenChange = onTabHiddenChange,
                onToggleDesktopMode = onToggleDesktopMode,
                onSaveTabUrl = onSaveTabUrl,
                onResetUrls = onResetUrls,
                onClearTabCacheOnly = onClearTabCacheOnly,
                onClearAllBrowsingData = onClearAllBrowsingData,
                onShowMessage = onShowMessage
            )
        }
    }

    WebContextMenuDialog(
        request = contextMenuRequest,
        onOpenInBrowser = { url ->
            if (!ExternalBrowserHelper.openInCustomTab(context, url)) {
                onShowMessage("No browser app available to open this link")
            }
        },
        onCopyLink = { url ->
            webViewController.copyToClipboard(url, "Link copied to clipboard")
        },
        onSaveImage = { imageUrl ->
            webViewController.saveImage(imageUrl)
        },
        onDismiss = { webViewController.dismissContextMenu() }
    )

    JsDialogHost(
        request = pendingJsDialog,
        onConfirm = { input -> webViewController.confirmJsDialog(input) },
        onDismiss = { webViewController.dismissJsDialog() }
    )

    if (showClearTabDialog) {
        ClearTabDataDialog(
            tabName = activeLabel,
            onConfirm = {
                showClearTabDialog = false
                onClearTabDataWithCookies(activeTab)
            },
            onDismiss = { showClearTabDialog = false }
        )
    }
}

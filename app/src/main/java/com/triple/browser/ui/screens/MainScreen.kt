package com.triple.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
import com.triple.browser.ui.components.FloatingTopControls
import com.triple.browser.ui.components.JsDialogHost
import com.triple.browser.ui.components.PopupWebViewOverlay
import com.triple.browser.ui.components.TripleDrawerContent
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
    onFullscreenChanged: (Boolean) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    var showSettings by remember { mutableStateOf(false) }
    var showClearTabDialog by remember { mutableStateOf(false) }

    LaunchedEffect(showSettings) {
        onFullscreenChanged(!showSettings)
    }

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
                    isDesktopMode = isDesktopMode,
                    onSelectTab = { tabId ->
                        onSelectTab(tabId)
                        scope.launch { drawerState.close() }
                    },
                    onScrollToTop = {
                        scope.launch { drawerState.close() }
                        webViewController.scrollToTopActiveTab()
                    },
                    onOpenInExternalBrowser = {
                        scope.launch { drawerState.close() }
                        val currentUrl = webViewController.activeTabUrl()
                        if (!ExternalBrowserHelper.openInExternalBrowser(context, currentUrl)) {
                            onShowMessage("No browser app found to open this URL")
                        }
                    },
                    onToggleDesktopMode = {
                        scope.launch { drawerState.close() }
                        onToggleDesktopMode(activeTab, !isDesktopMode)
                    },
                    onRequestClearTabData = {
                        scope.launch { drawerState.close() }
                        showClearTabDialog = true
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
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    if (!showSettings) {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .navigationBarsPadding()
                                .imePadding()
                        )
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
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
                                onDismiss = { onDismissAuthBanner(activeTab) },
                                modifier = Modifier.windowInsetsPadding(
                                    WindowInsets.safeDrawing.only(
                                        WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                                    )
                                )
                            )
                        }
                    }

                    val overlayInsetModifier = if (blockedUrl == null) {
                        Modifier.windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                            )
                        )
                    } else {
                        Modifier.windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
                        )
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

                        androidx.compose.animation.AnimatedVisibility(
                            visible = activeState.loadStatus == TabLoadStatus.LOADING &&
                                activeState.progress in 0..99,
                            enter = fadeIn(animationSpec = tween(120)),
                            exit = fadeOut(animationSpec = tween(180)),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .then(overlayInsetModifier)
                        ) {
                            val animatedProgress by animateFloatAsState(
                                targetValue = activeState.progress.coerceIn(0, 100) / 100f,
                                animationSpec = tween(durationMillis = 160),
                                label = "pageLoadProgress"
                            )
                            LinearProgressIndicator(
                                progress = { animatedProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.background.copy(alpha = 0.25f)
                            )
                        }

                        FloatingTopControls(
                            isLoading = activeState.loadStatus == TabLoadStatus.LOADING,
                            onRefresh = onReloadActiveTab,
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .then(overlayInsetModifier)
                                .padding(top = 12.dp, end = 12.dp)
                        )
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

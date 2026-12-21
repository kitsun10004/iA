package com.triple.browser.webview

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.example.BuildConfig
import com.triple.browser.data.AppSettings
import com.triple.browser.data.PopupWindowState
import com.triple.browser.data.TabId
import com.triple.browser.data.TabLoadStatus
import com.triple.browser.data.TabRuntimeState
import com.triple.browser.data.WebContextMenuRequest
import com.triple.browser.util.DownloadHelper
import com.triple.browser.util.ExternalBrowserHelper
import com.triple.browser.util.UrlValidator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject

sealed class JsDialogRequest {
    abstract val tabId: TabId
    abstract val message: String

    data class Alert(
        override val tabId: TabId,
        override val message: String,
        val result: JsResult
    ) : JsDialogRequest()

    data class Confirm(
        override val tabId: TabId,
        override val message: String,
        val result: JsResult
    ) : JsDialogRequest()

    data class Prompt(
        override val tabId: TabId,
        override val message: String,
        val defaultValue: String,
        val result: JsPromptResult
    ) : JsDialogRequest()
}

/**
 * Activity-scoped owner of the persistent tab WebViews (each wrapped in its own
 * [SwipeRefreshLayout]) and an optional dismissible popup WebView overlay that
 * preserves window.opener and postMessage links.
 */
class WebViewController(
    private val activity: ComponentActivity,
    private val onShowMessage: (String) -> Unit,
    private val onRequestFileChooser: (
        filePathCallback: ValueCallback<Array<Uri>>,
        fileChooserParams: WebChromeClient.FileChooserParams
    ) -> Boolean,
    private val onWebPermissionRequest: (request: PermissionRequest, configuredUrls: Collection<String>) -> Unit,
    private val onWebPermissionCanceled: (request: PermissionRequest) -> Unit,
    private val onSaveLastUrl: (tabId: TabId, url: String) -> Unit = { _, _ -> }
) : WebViewClientListener, WebChromeClientListener {

    val container: FrameLayout = FrameLayout(activity).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
    }

    val popupContainer: FrameLayout = FrameLayout(activity).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
    }

    private val webViews = mutableMapOf<TabId, WebView>()
    private val swipeLayouts = mutableMapOf<TabId, SwipeRefreshLayout>()
    private var popupWebView: WebView? = null
    private var popupParentTabId: TabId = TabId.defaultTab
    private var currentSettings: AppSettings = AppSettings()
    private var initialized = false
    private var destroyed = false
    private var pendingSharedText: String? = null

    private val blobDownloadBridge = BlobDownloadBridge(
        context = activity.applicationContext,
        onResult = { message ->
            activity.runOnUiThread {
                if (!destroyed) {
                    onShowMessage(message)
                }
            }
        }
    )

    private val _activeTab = MutableStateFlow(TabId.defaultTab)
    val activeTab: StateFlow<TabId> = _activeTab.asStateFlow()

    private val _tabStates = MutableStateFlow(
        TabId.ordered.associateWith { TabRuntimeState(tabId = it) }
    )
    val tabStates: StateFlow<Map<TabId, TabRuntimeState>> = _tabStates.asStateFlow()

    private val _pendingJsDialog = MutableStateFlow<JsDialogRequest?>(null)
    val pendingJsDialog: StateFlow<JsDialogRequest?> = _pendingJsDialog.asStateFlow()

    private val _popupState = MutableStateFlow<PopupWindowState?>(null)
    val popupState: StateFlow<PopupWindowState?> = _popupState.asStateFlow()

    private val _contextMenuRequest = MutableStateFlow<WebContextMenuRequest?>(null)
    val contextMenuRequest: StateFlow<WebContextMenuRequest?> = _contextMenuRequest.asStateFlow()

    fun initialize(settings: AppSettings) {
        if (initialized || destroyed) return
        currentSettings = settings
        initialized = true
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)

        TabId.ordered.forEach { tabId ->
            updateTabState(tabId) {
                it.copy(currentUrl = settings.resumeUrlFor(tabId))
            }
        }

        val initialTab = settings.visibleTabs.firstOrNull() ?: TabId.defaultTab
        _activeTab.value = initialTab
        ensureTabWebViewLoaded(initialTab, visible = true)
    }

    private fun ensureTabWebViewLoaded(tabId: TabId, visible: Boolean): WebView {
        webViews[tabId]?.let { existing ->
            swipeLayouts[tabId]?.visibility = if (visible) View.VISIBLE else View.GONE
            return existing
        }

        val webView = createAndAttachWebView(tabId, currentSettings)
        swipeLayouts[tabId]?.visibility = if (visible) View.VISIBLE else View.GONE
        val initialUrl = currentSettings.resumeUrlFor(tabId)
        updateTabState(tabId) {
            it.copy(
                currentUrl = initialUrl,
                loadStatus = TabLoadStatus.LOADING,
                errorMessage = null
            )
        }
        webView.loadUrl(initialUrl)
        return webView
    }

    fun applySettings(settings: AppSettings) {
        val previous = currentSettings
        currentSettings = settings
        if (!initialized || destroyed) return

        // If the currently active tab was hidden/disabled, switch cleanly to the first visible tab.
        val visible = settings.visibleTabs
        if (_activeTab.value !in visible) {
            selectTab(visible.first())
        }

        TabId.ordered.forEach { tabId ->
            val webView = webViews[tabId] ?: return@forEach
            val desktopChanged = previous.isDesktopMode(tabId) != settings.isDesktopMode(tabId)
            if (desktopChanged) {
                WebViewConfig.applyViewportAndUserAgent(webView, settings.isDesktopMode(tabId))
                webView.reload()
            }

            val urlChanged = previous.urlFor(tabId) != settings.urlFor(tabId)
            if (urlChanged) {
                val newUrl = settings.urlFor(tabId)
                updateTabState(tabId) {
                    it.copy(
                        currentUrl = newUrl,
                        errorMessage = null,
                        authBlockedUrl = null,
                        loadStatus = TabLoadStatus.LOADING
                    )
                }
                webView.loadUrl(newUrl)
            }
        }
    }

    fun selectTab(tabId: TabId) {
        if (destroyed) return
        val previousTab = _activeTab.value
        if (previousTab == tabId && webViews.containsKey(tabId)) return

        if (previousTab != tabId) {
            swipeLayouts[previousTab]?.visibility = View.GONE
            webViews[previousTab]?.onPause()
            WebViewConfig.flushCookies()
        }

        _activeTab.value = tabId
        val activeView = ensureTabWebViewLoaded(tabId, visible = true)
        swipeLayouts.forEach { (id, layout) ->
            layout.visibility = if (id == tabId) View.VISIBLE else View.GONE
        }
        activeView.onResume()
        updateTabState(tabId) { it.copy(canGoBack = activeView.canGoBack()) }
    }

    fun reloadActiveTab() {
        reloadTab(_activeTab.value)
    }

    fun reloadTab(tabId: TabId) {
        if (destroyed) return
        val webView = webViews[tabId] ?: return
        val configuredUrl = currentSettings.urlFor(tabId)
        updateTabState(tabId) {
            it.copy(errorMessage = null, authBlockedUrl = null, loadStatus = TabLoadStatus.LOADING)
        }
        val loadedUrl = webView.url
        if (loadedUrl.isNullOrBlank() || loadedUrl == "about:blank") {
            webView.loadUrl(configuredUrl)
        } else {
            webView.reload()
        }
    }

    fun scrollToTopActiveTab() {
        val webView = webViews[_activeTab.value] ?: return
        // Do not follow the smooth JS scroll with an immediate native jump:
        // that cancels the animation on many pages.
        webView.evaluateJavascript(
            "window.scrollTo({ top: 0, behavior: 'smooth' });",
            null
        )
    }

    fun pasteSharedText(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty() || destroyed) return
        val activeView = webViews[_activeTab.value]
        val state = _tabStates.value[_activeTab.value]
        if (activeView == null || state?.initialLoadSucceeded != true) {
            pendingSharedText = text
            copyToClipboard(text, "Shared text copied; waiting for page to load")
            return
        }
        injectTextIntoActiveInput(activeView, text)
    }

    private fun injectTextIntoActiveInput(webView: WebView, text: String) {
        val quoted = JSONObject.quote(text)
        val script = """
            (function() {
                try {
                    var value = $quoted;
                    var el = document.activeElement;
                    var isEditable = el && (
                        el.tagName === "TEXTAREA" ||
                        (el.tagName === "INPUT" && (!el.type || el.type === "text" || el.type === "search")) ||
                        el.isContentEditable
                    );
                    if (!isEditable) {
                        el = document.querySelector("textarea, [contenteditable='true'], input[type='text'], input[type='search']");
                    }
                    if (!el) return "no_input";
                    el.focus();
                    if (el.isContentEditable) {
                        el.textContent = value;
                        el.dispatchEvent(new Event("input", { bubbles: true }));
                    } else {
                        var proto = el.tagName === "TEXTAREA" ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
                        var setter = Object.getOwnPropertyDescriptor(proto, "value");
                        if (setter && setter.set) {
                            setter.set.call(el, value);
                        } else {
                            el.value = value;
                        }
                        el.dispatchEvent(new Event("input", { bubbles: true }));
                        el.dispatchEvent(new Event("change", { bubbles: true }));
                    }
                    return "ok";
                } catch (e) {
                    return "error";
                }
            })();
        """.trimIndent()

        webView.evaluateJavascript(script) { result ->
            if (result == "\"ok\"") {
                onShowMessage("Shared text pasted into ${_activeTab.value.displayName}")
            } else {
                copyToClipboard(text, "Copied shared text — tap an input field to paste")
            }
        }
    }

    fun copyToClipboard(text: String, confirmationMessage: String = "Copied to clipboard") {
        val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Triple", text))
        onShowMessage(confirmationMessage)
    }

    fun saveImage(imageUrl: String) {
        val activeView = webViews[_activeTab.value]
        if (imageUrl.startsWith("blob:", ignoreCase = true) && activeView != null) {
            val script = BlobDownloadBridge.buildFetchBlobScript(
                blobUrl = imageUrl,
                suggestedFileName = "triple_image_${System.currentTimeMillis()}",
                mimeType = "image/*"
            )
            activeView.evaluateJavascript(script, null)
            return
        }
        DownloadHelper.enqueueDownload(
            context = activity,
            url = imageUrl,
            userAgent = activeView?.settings?.userAgentString,
            contentDisposition = null,
            mimeType = null
        ).onSuccess { message ->
            onShowMessage(message)
        }.onFailure { error ->
            onShowMessage(error.message ?: "Failed to save image")
        }
    }

    fun dismissContextMenu() {
        _contextMenuRequest.value = null
    }

    fun retryTab(tabId: TabId) {
        if (destroyed) return
        val webView = webViews[tabId] ?: return
        val state = _tabStates.value[tabId]
        val targetUrl = state?.currentUrl?.takeIf { it.isNotBlank() && it != "about:blank" }
            ?: currentSettings.urlFor(tabId)

        updateTabState(tabId) {
            it.copy(
                errorMessage = null,
                progress = 0,
                loadStatus = TabLoadStatus.LOADING
            )
        }

        webView.loadUrl(targetUrl)
    }

    fun canActiveTabGoBack(): Boolean {
        return webViews[_activeTab.value]?.canGoBack() == true
    }

    fun goBackActiveTab(): Boolean {
        val activeId = _activeTab.value
        val webView = webViews[activeId] ?: return false
        return if (webView.canGoBack()) {
            updateTabState(activeId) { it.copy(errorMessage = null) }
            webView.goBack()
            updateTabState(activeId) { it.copy(canGoBack = webView.canGoBack()) }
            true
        } else {
            false
        }
    }

    fun goBackPopup(): Boolean {
        val view = popupWebView ?: return false
        return if (view.canGoBack()) {
            view.goBack()
            true
        } else {
            false
        }
    }

    fun activeTabUrl(): String {
        val activeId = _activeTab.value
        return webViews[activeId]?.url?.takeIf { it.isNotBlank() }
            ?: _tabStates.value[activeId]?.currentUrl
            ?: currentSettings.urlFor(activeId)
    }

    fun popupUrl(): String {
        return popupWebView?.url?.takeIf { it.isNotBlank() }
            ?: _popupState.value?.currentUrl.orEmpty()
    }

    fun dismissAuthBanner(tabId: TabId) {
        updateTabState(tabId) { it.copy(authBlockedUrl = null) }
    }

    fun closePopupWindow() {
        val existing = popupWebView ?: run {
            _popupState.value = null
            return
        }
        popupWebView = null
        _popupState.value = null
        runCatching { existing.removeJavascriptInterface(BlobDownloadBridge.JS_INTERFACE_NAME) }
        existing.stopLoading()
        existing.setDownloadListener(null)
        popupContainer.removeView(existing)
        existing.destroy()
    }

    fun clearTabCacheOnly(tabId: TabId) {
        val webView = webViews[tabId] ?: return
        WebViewConfig.clearTabCacheOnly(webView)
        updateTabState(tabId) {
            it.copy(canGoBack = webView.canGoBack())
        }
        onShowMessage("${currentSettings.labelFor(tabId)} cache cleared (shared cookies kept)")
    }

    fun clearTabDataWithCookies(tabId: TabId) {
        val webView = webViews[tabId] ?: return
        WebViewConfig.clearTabDataWithCookies(webView) {
            activity.runOnUiThread {
                if (destroyed) return@runOnUiThread
                val startUrl = currentSettings.urlFor(tabId)
                updateTabState(tabId) {
                    it.copy(
                        currentUrl = startUrl,
                        canGoBack = webView.canGoBack(),
                        errorMessage = null,
                        authBlockedUrl = null
                    )
                }
                webView.loadUrl(startUrl)
                onShowMessage("${currentSettings.labelFor(tabId)} data and shared cookies cleared")
            }
        }
    }

    fun clearAllBrowsingData() {
        closePopupWindow()
        val allViews = webViews.values.toList()
        if (allViews.isEmpty()) {
            TabId.ordered.forEach { tabId ->
                updateTabState(tabId) {
                    it.copy(
                        currentUrl = currentSettings.urlFor(tabId),
                        progress = 0,
                        canGoBack = false,
                        errorMessage = null,
                        authBlockedUrl = null,
                        loadStatus = TabLoadStatus.IDLE
                    )
                }
            }
            onShowMessage("All cache, storage, and shared cookies cleared")
            return
        }
        WebViewConfig.clearAllBrowsingData(allViews) {
            activity.runOnUiThread {
                if (destroyed) return@runOnUiThread
                TabId.ordered.forEach { tabId ->
                    val targetUrl = currentSettings.urlFor(tabId)
                    val view = webViews[tabId]
                    updateTabState(tabId) {
                        it.copy(
                            currentUrl = targetUrl,
                            progress = 0,
                            canGoBack = false,
                            errorMessage = null,
                            authBlockedUrl = null,
                            loadStatus = if (view != null) TabLoadStatus.LOADING else TabLoadStatus.IDLE
                        )
                    }
                    view?.loadUrl(targetUrl)
                }
                onShowMessage("All cache, storage, and shared cookies cleared")
            }
        }
    }

    fun dismissJsDialog() {
        val dialog = _pendingJsDialog.value ?: return
        _pendingJsDialog.value = null
        when (dialog) {
            is JsDialogRequest.Alert -> dialog.result.cancel()
            is JsDialogRequest.Confirm -> dialog.result.cancel()
            is JsDialogRequest.Prompt -> dialog.result.cancel()
        }
    }

    fun confirmJsDialog(promptInput: String = "") {
        val dialog = _pendingJsDialog.value ?: return
        _pendingJsDialog.value = null
        when (dialog) {
            is JsDialogRequest.Alert -> dialog.result.confirm()
            is JsDialogRequest.Confirm -> dialog.result.confirm()
            is JsDialogRequest.Prompt -> dialog.result.confirm(promptInput)
        }
    }

    fun onPause() {
        if (destroyed) return
        webViews[_activeTab.value]?.onPause()
        popupWebView?.onPause()
        WebViewConfig.flushCookies()
    }

    fun onResume() {
        if (destroyed) return
        webViews[_activeTab.value]?.onResume()
        popupWebView?.onResume()
    }

    fun onStop() {
        if (destroyed) return
        WebViewConfig.flushCookies()
    }

    fun destroyAll() {
        if (destroyed) return
        destroyed = true
        dismissJsDialog()
        dismissContextMenu()
        closePopupWindow()
        WebViewConfig.flushCookies()

        webViews.values.forEach { webView ->
            runCatching { webView.removeJavascriptInterface(BlobDownloadBridge.JS_INTERFACE_NAME) }
            webView.stopLoading()
            webView.setDownloadListener(null)
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
        swipeLayouts.values.forEach { container.removeView(it) }
        swipeLayouts.clear()
        webViews.clear()
        container.removeAllViews()
        popupContainer.removeAllViews()
        blobDownloadBridge.shutdown()
    }

    private fun attachDownloadSupport(webView: WebView) {
        webView.addJavascriptInterface(blobDownloadBridge, BlobDownloadBridge.JS_INTERFACE_NAME)
        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            if (url.startsWith("blob:", ignoreCase = true)) {
                val suggestedName = DownloadHelper.extractFileNameFromDisposition(contentDisposition)
                    ?: runCatching {
                        URLUtil.guessFileName(url, contentDisposition, mimeType)
                    }.getOrNull()
                val script = BlobDownloadBridge.buildFetchBlobScript(
                    blobUrl = url,
                    suggestedFileName = suggestedName,
                    mimeType = mimeType
                )
                webView.evaluateJavascript(script, null)
                return@setDownloadListener
            }

            DownloadHelper.enqueueDownload(
                context = activity,
                url = url,
                userAgent = userAgent,
                contentDisposition = contentDisposition,
                mimeType = mimeType
            ).onSuccess { message ->
                onShowMessage(message)
            }.onFailure { error ->
                onShowMessage(error.message ?: "Download failed")
            }
        }
    }

    private fun attachLongPressMenu(webView: WebView) {
        webView.setOnLongClickListener {
            val hit = webView.hitTestResult
            when (hit.type) {
                WebView.HitTestResult.IMAGE_TYPE -> {
                    val imgUrl = hit.extra
                    if (!imgUrl.isNullOrBlank()) {
                        _contextMenuRequest.value = WebContextMenuRequest(imageUrl = imgUrl)
                        true
                    } else {
                        false
                    }
                }
                WebView.HitTestResult.SRC_ANCHOR_TYPE,
                WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                    val handler = Handler(Looper.getMainLooper()) { msg ->
                        val link = msg.data.getString("url")?.takeIf { it.isNotBlank() }
                        val src = msg.data.getString("src")?.takeIf { it.isNotBlank() }
                            ?: if (hit.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) hit.extra else null
                        if (link != null || src != null) {
                            _contextMenuRequest.value = WebContextMenuRequest(
                                linkUrl = link,
                                imageUrl = src
                            )
                        }
                        true
                    }
                    val message = handler.obtainMessage()
                    webView.requestFocusNodeHref(message)
                    true
                }
                else -> false
            }
        }
    }

    private fun createAndAttachWebView(tabId: TabId, settings: AppSettings): WebView {
        val webView = WebView(activity).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            webViewClient = TripleWebViewClient(tabId, this@WebViewController)
            webChromeClient = TripleWebChromeClient(tabId, this@WebViewController)
        }

        WebViewConfig.configureWebView(
            webView = webView,
            desktopMode = settings.isDesktopMode(tabId)
        )
        attachDownloadSupport(webView)
        attachLongPressMenu(webView)

        val swipeLayout = SwipeRefreshLayout(activity).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            addView(webView)
            setOnChildScrollUpCallback { _, _ -> webView.scrollY > 0 }
            setOnRefreshListener { reloadTab(tabId) }
        }

        webViews[tabId] = webView
        swipeLayouts[tabId] = swipeLayout
        container.addView(swipeLayout)
        return webView
    }

    private fun updateTabState(
        tabId: TabId,
        transform: (TabRuntimeState) -> TabRuntimeState
    ) {
        _tabStates.update { current ->
            val existing = current[tabId] ?: TabRuntimeState(tabId = tabId)
            current + (tabId to transform(existing))
        }
    }

    // --- WebViewClientListener ---

    override fun onPageStarted(tabId: TabId, url: String, canGoBack: Boolean) {
        updateTabState(tabId) {
            it.copy(
                currentUrl = url.ifBlank { it.currentUrl },
                progress = 0,
                loadStatus = TabLoadStatus.LOADING,
                errorMessage = null,
                canGoBack = canGoBack
            )
        }
    }

    override fun onPageFinished(
        tabId: TabId,
        url: String,
        title: String,
        canGoBack: Boolean
    ) {
        swipeLayouts[tabId]?.isRefreshing = false
        updateTabState(tabId) {
            it.copy(
                currentUrl = url.ifBlank { it.currentUrl },
                pageTitle = title.ifBlank { it.pageTitle },
                progress = 100,
                loadStatus = TabLoadStatus.LOADED,
                initialLoadSucceeded = true,
                canGoBack = canGoBack,
                errorMessage = null
            )
        }
        if (url.startsWith("https://", ignoreCase = true) &&
            !url.equals("about:blank", ignoreCase = true) &&
            !UrlValidator.isDisallowedAuthUrl(url) &&
            !UrlValidator.isGoogleAuthHost(url)
        ) {
            onSaveLastUrl(tabId, url)
        }
        val queued = pendingSharedText
        if (queued != null && tabId == _activeTab.value) {
            pendingSharedText = null
            webViews[tabId]?.let { injectTextIntoActiveInput(it, queued) }
        }
    }

    override fun onFatalError(
        tabId: TabId,
        message: String,
        failedUrl: String?,
        canGoBack: Boolean
    ) {
        swipeLayouts[tabId]?.isRefreshing = false
        updateTabState(tabId) {
            it.copy(
                currentUrl = failedUrl?.takeIf { url -> url.isNotBlank() } ?: it.currentUrl,
                progress = 100,
                loadStatus = TabLoadStatus.ERROR,
                canGoBack = canGoBack,
                errorMessage = message
            )
        }
    }

    override fun onAuthBlocked(tabId: TabId, blockedUrl: String) {
        updateTabState(tabId) {
            it.copy(authBlockedUrl = blockedUrl)
        }
    }

    override fun onExternalLinkFailed(tabId: TabId, scheme: String?) {
        val label = scheme?.takeIf { it.isNotBlank() } ?: "this link"
        onShowMessage("No app found to open $label")
    }

    override fun onRenderProcessGone(tabId: TabId, didCrash: Boolean) {
        if (destroyed) return
        val oldView = webViews.remove(tabId)
        val oldSwipe = swipeLayouts.remove(tabId)
        val resumeUrl = oldView?.url?.takeIf { it.isNotBlank() }
            ?: _tabStates.value[tabId]?.currentUrl
            ?: currentSettings.urlFor(tabId)

        if (oldView != null) {
            runCatching { oldView.removeJavascriptInterface(BlobDownloadBridge.JS_INTERFACE_NAME) }
            (oldView.parent as? ViewGroup)?.removeView(oldView)
            oldView.destroy()
        }
        if (oldSwipe != null) {
            container.removeView(oldSwipe)
        }

        val replacement = createAndAttachWebView(tabId, currentSettings)
        swipeLayouts[tabId]?.visibility = if (tabId == _activeTab.value) View.VISIBLE else View.GONE
        updateTabState(tabId) {
            it.copy(
                currentUrl = resumeUrl,
                progress = 0,
                loadStatus = TabLoadStatus.LOADING,
                errorMessage = null,
                canGoBack = false
            )
        }
        replacement.loadUrl(resumeUrl)

        val reason = if (didCrash) "crashed" else "was reclaimed by Android"
        onShowMessage("${currentSettings.labelFor(tabId)} renderer $reason. Reloading tab.")
    }

    // --- WebChromeClientListener ---

    override fun onProgressChanged(tabId: TabId, progress: Int) {
        if (progress >= 100) {
            swipeLayouts[tabId]?.isRefreshing = false
        }

        // WebView can report dozens of progress callbacks per page. Avoid
        // recomposing the whole Compose screen for tiny changes while still
        // allowing resets (redirects/reloads) and the final 100% update through.
        val currentProgress = _tabStates.value[tabId]?.progress ?: 0
        if (progress < 100 &&
            progress >= currentProgress &&
            progress - currentProgress < PROGRESS_UPDATE_STEP
        ) {
            return
        }

        updateTabState(tabId) {
            it.copy(progress = progress.coerceIn(0, 100))
        }
    }

    override fun onReceivedTitle(tabId: TabId, title: String) {
        updateTabState(tabId) {
            it.copy(pageTitle = title)
        }
    }

    override fun onJsAlert(tabId: TabId, message: String, result: JsResult) {
        dismissJsDialog()
        _pendingJsDialog.value = JsDialogRequest.Alert(tabId, message, result)
    }

    override fun onJsConfirm(tabId: TabId, message: String, result: JsResult) {
        dismissJsDialog()
        _pendingJsDialog.value = JsDialogRequest.Confirm(tabId, message, result)
    }

    override fun onJsPrompt(
        tabId: TabId,
        message: String,
        defaultValue: String,
        result: JsPromptResult
    ) {
        dismissJsDialog()
        _pendingJsDialog.value = JsDialogRequest.Prompt(tabId, message, defaultValue, result)
    }

    override fun onShowFileChooser(
        tabId: TabId,
        filePathCallback: ValueCallback<Array<Uri>>,
        fileChooserParams: WebChromeClient.FileChooserParams
    ): Boolean {
        return onRequestFileChooser(filePathCallback, fileChooserParams)
    }

    override fun onPermissionRequest(tabId: TabId, request: PermissionRequest) {
        // A tab may request camera/microphone access only from its own configured
        // service origin, not from the other tabs' configured services.
        onWebPermissionRequest(request, listOf(currentSettings.urlFor(tabId)))
    }

    override fun onPermissionRequestCanceled(tabId: TabId, request: PermissionRequest) {
        onWebPermissionCanceled(request)
    }

    override fun onCreatePopupWindow(tabId: TabId, resultMsg: Message): Boolean {
        if (destroyed) return false
        val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false

        closePopupWindow()
        popupParentTabId = tabId

        val overlayWebView = WebView(activity).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        WebViewConfig.configureWebView(
            webView = overlayWebView,
            desktopMode = currentSettings.isDesktopMode(tabId)
        )
        overlayWebView.settings.setSupportMultipleWindows(false)
        attachDownloadSupport(overlayWebView)
        attachLongPressMenu(overlayWebView)

        overlayWebView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri = request?.url ?: return false
                if (UrlValidator.isHttpOrHttps(uri)) {
                    if (request.isForMainFrame && UrlValidator.isDisallowedAuthUrl(uri.toString())) {
                        onAuthBlocked(popupParentTabId, uri.toString())
                    }
                    return false
                }
                val launched = ExternalBrowserHelper.openExternalUri(activity, uri)
                if (!launched) {
                    onExternalLinkFailed(popupParentTabId, uri.scheme)
                }
                return true
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                _popupState.update { current ->
                    (current ?: PopupWindowState()).copy(
                        currentUrl = url.orEmpty(),
                        isLoading = true,
                        errorMessage = null
                    )
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                val safeUrl = url.orEmpty()
                _popupState.update { current ->
                    (current ?: PopupWindowState()).copy(
                        title = view?.title.orEmpty().ifBlank { current?.title.orEmpty() },
                        currentUrl = safeUrl.ifBlank { current?.currentUrl.orEmpty() },
                        progress = 100,
                        isLoading = false
                    )
                }
                if (UrlValidator.isDisallowedAuthUrl(safeUrl)) {
                    onAuthBlocked(popupParentTabId, safeUrl)
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame != true) return
                if (error?.errorCode == ERROR_ABORTED) return
                _popupState.update { current ->
                    (current ?: PopupWindowState()).copy(
                        isLoading = false,
                        errorMessage = error?.description?.toString()?.takeIf { it.isNotBlank() }
                            ?: "Could not load popup page"
                    )
                }
            }

            override fun onReceivedSslError(
                view: WebView?,
                handler: SslErrorHandler?,
                error: SslError?
            ) {
                handler?.cancel()
                _popupState.update { current ->
                    (current ?: PopupWindowState()).copy(
                        isLoading = false,
                        errorMessage = "Secure connection failed (SSL)."
                    )
                }
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?
            ): Boolean {
                closePopupWindow()
                onShowMessage("Popup window closed unexpectedly.")
                return true
            }
        }

        overlayWebView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                _popupState.update { current ->
                    (current ?: PopupWindowState()).copy(
                        progress = newProgress.coerceIn(0, 100),
                        isLoading = newProgress < 100
                    )
                }
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) {
                    _popupState.update { current ->
                        (current ?: PopupWindowState()).copy(title = title)
                    }
                }
            }

            override fun onCloseWindow(window: WebView?) {
                closePopupWindow()
            }

            override fun onJsAlert(
                view: WebView?,
                url: String?,
                message: String?,
                result: JsResult?
            ): Boolean {
                if (result == null) return false
                onJsAlert(popupParentTabId, message.orEmpty(), result)
                return true
            }

            override fun onJsConfirm(
                view: WebView?,
                url: String?,
                message: String?,
                result: JsResult?
            ): Boolean {
                if (result == null) return false
                onJsConfirm(popupParentTabId, message.orEmpty(), result)
                return true
            }

            override fun onJsPrompt(
                view: WebView?,
                url: String?,
                message: String?,
                defaultValue: String?,
                result: JsPromptResult?
            ): Boolean {
                if (result == null) return false
                onJsPrompt(popupParentTabId, message.orEmpty(), defaultValue.orEmpty(), result)
                return true
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                if (filePathCallback == null || fileChooserParams == null) {
                    filePathCallback?.onReceiveValue(null)
                    return false
                }
                return onRequestFileChooser(filePathCallback, fileChooserParams)
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                // Popups inherit the permission scope of the tab that opened them.
                onWebPermissionRequest(request, listOf(currentSettings.urlFor(popupParentTabId)))
            }

            override fun onPermissionRequestCanceled(request: PermissionRequest?) {
                if (request == null) return
                onWebPermissionCanceled(request)
            }
        }

        popupWebView = overlayWebView
        popupContainer.removeAllViews()
        popupContainer.addView(overlayWebView)
        _popupState.value = PopupWindowState()

        transport.webView = overlayWebView
        resultMsg.sendToTarget()
        return true
    }

    override fun onClosePopupWindow(tabId: TabId) {
        closePopupWindow()
    }

    companion object {
        private const val ERROR_ABORTED = -3
        private const val PROGRESS_UPDATE_STEP = 3
    }
}

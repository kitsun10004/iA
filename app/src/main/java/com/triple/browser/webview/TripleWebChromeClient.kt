package com.triple.browser.webview

import android.net.Uri
import android.os.Message
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import com.triple.browser.data.TabId

interface WebChromeClientListener {
    fun onProgressChanged(tabId: TabId, progress: Int)
    fun onReceivedTitle(tabId: TabId, title: String)
    fun onJsAlert(tabId: TabId, message: String, result: JsResult)
    fun onJsConfirm(tabId: TabId, message: String, result: JsResult)
    fun onJsPrompt(tabId: TabId, message: String, defaultValue: String, result: JsPromptResult)
    fun onShowFileChooser(
        tabId: TabId,
        filePathCallback: ValueCallback<Array<Uri>>,
        fileChooserParams: WebChromeClient.FileChooserParams
    ): Boolean
    fun onPermissionRequest(tabId: TabId, request: PermissionRequest)
    fun onPermissionRequestCanceled(tabId: TabId, request: PermissionRequest)
    fun onCreatePopupWindow(tabId: TabId, resultMsg: Message): Boolean
    fun onClosePopupWindow(tabId: TabId)
}

class TripleWebChromeClient(
    private val tabId: TabId,
    private val listener: WebChromeClientListener
) : WebChromeClient() {

    override fun onProgressChanged(view: WebView?, newProgress: Int) {
        super.onProgressChanged(view, newProgress)
        listener.onProgressChanged(tabId, newProgress.coerceIn(0, 100))
    }

    override fun onReceivedTitle(view: WebView?, title: String?) {
        super.onReceivedTitle(view, title)
        if (!title.isNullOrBlank()) {
            listener.onReceivedTitle(tabId, title)
        }
    }

    override fun onJsAlert(
        view: WebView?,
        url: String?,
        message: String?,
        result: JsResult?
    ): Boolean {
        if (result == null) return false
        listener.onJsAlert(tabId, message.orEmpty(), result)
        return true
    }

    override fun onJsConfirm(
        view: WebView?,
        url: String?,
        message: String?,
        result: JsResult?
    ): Boolean {
        if (result == null) return false
        listener.onJsConfirm(tabId, message.orEmpty(), result)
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
        listener.onJsPrompt(tabId, message.orEmpty(), defaultValue.orEmpty(), result)
        return true
    }

    /**
     * Delegates user-initiated window.open() and target="_blank" requests to a
     * managed overlay WebView so window.opener and postMessage links stay intact.
     * Unsolicited script-created windows are rejected to prevent popup spam.
     */
    override fun onCreateWindow(
        view: WebView?,
        isDialog: Boolean,
        isUserGesture: Boolean,
        resultMsg: Message?
    ): Boolean {
        if (resultMsg == null || !isUserGesture) return false
        return listener.onCreatePopupWindow(tabId, resultMsg)
    }

    override fun onCloseWindow(window: WebView?) {
        super.onCloseWindow(window)
        listener.onClosePopupWindow(tabId)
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
        return listener.onShowFileChooser(tabId, filePathCallback, fileChooserParams)
    }

    override fun onPermissionRequest(request: PermissionRequest?) {
        if (request == null) return
        listener.onPermissionRequest(tabId, request)
    }

    override fun onPermissionRequestCanceled(request: PermissionRequest?) {
        if (request == null) return
        listener.onPermissionRequestCanceled(tabId, request)
    }
}

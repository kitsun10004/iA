package com.triple.browser.webview

import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.triple.browser.data.TabId
import com.triple.browser.util.ExternalBrowserHelper
import com.triple.browser.util.UrlValidator

interface WebViewClientListener {
    fun onPageStarted(tabId: TabId, url: String, canGoBack: Boolean)
    fun onPageFinished(tabId: TabId, url: String, title: String, canGoBack: Boolean)
    fun onFatalError(tabId: TabId, message: String, failedUrl: String?, canGoBack: Boolean)
    fun onAuthBlocked(tabId: TabId, blockedUrl: String)
    fun onExternalLinkFailed(tabId: TabId, scheme: String?)
    fun onRenderProcessGone(tabId: TabId, didCrash: Boolean)
}

class TripleWebViewClient(
    private val tabId: TabId,
    private val listener: WebViewClientListener
) : WebViewClient() {

    private var hadMainFrameError: Boolean = false
    private var pendingHttpError: PendingHttpError? = null
    private var lastStartedUrl: String = ""

    private data class PendingHttpError(
        val statusCode: Int,
        val reason: String,
        val failedUrl: String
    )

    override fun shouldOverrideUrlLoading(
        view: WebView?,
        request: WebResourceRequest?
    ): Boolean {
        val uri = request?.url ?: return false
        val context = view?.context ?: return false

        if (UrlValidator.isHttpOrHttps(uri)) {
            val urlString = uri.toString()
            if (request.isForMainFrame && UrlValidator.isDisallowedAuthUrl(urlString)) {
                listener.onAuthBlocked(tabId, urlString)
            }
            return false
        }

        val launched = ExternalBrowserHelper.openExternalUri(context, uri)
        if (!launched) {
            listener.onExternalLinkFailed(tabId, uri.scheme)
        }
        return true
    }

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        super.onPageStarted(view, url, favicon)
        hadMainFrameError = false
        pendingHttpError = null
        val safeUrl = url.orEmpty()
        lastStartedUrl = safeUrl
        listener.onPageStarted(
            tabId = tabId,
            url = safeUrl,
            canGoBack = view?.canGoBack() == true
        )
        if (UrlValidator.isDisallowedAuthUrl(safeUrl)) {
            listener.onAuthBlocked(tabId, safeUrl)
        }
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        super.onPageFinished(view, url)
        val safeUrl = url.orEmpty()
        val title = view?.title.orEmpty()
        val canGoBack = view?.canGoBack() == true
        val httpError = pendingHttpError
        pendingHttpError = null

        if (!hadMainFrameError) {
            listener.onPageFinished(
                tabId = tabId,
                url = safeUrl,
                title = title,
                canGoBack = canGoBack
            )
            // Only cover HTTP 404/5xx responses with the error overlay when
            // the rendered page body is effectively empty so custom 404 pages
            // and SPA routes stay usable.
            if (view != null && httpError != null) {
                inspectPageForEmptyHttpError(view, httpError, canGoBack)
            }
        }

        if (UrlValidator.isDisallowedAuthUrl(safeUrl)) {
            listener.onAuthBlocked(tabId, safeUrl)
        } else if (view != null && UrlValidator.isGoogleAuthHost(safeUrl)) {
            inspectPageForAuthBlock(view, safeUrl)
        }
    }

    override fun onReceivedError(
        view: WebView?,
        request: WebResourceRequest?,
        error: WebResourceError?
    ) {
        if (request?.isForMainFrame != true) return
        val errorCode = error?.errorCode ?: ERROR_UNKNOWN
        if (errorCode == ERROR_ABORTED) return

        hadMainFrameError = true
        pendingHttpError = null
        val description = error?.description?.toString()?.takeIf { it.isNotBlank() }
            ?: "Unable to load this page"
        val friendlyMessage = formatNetworkError(errorCode, description)
        listener.onFatalError(
            tabId = tabId,
            message = friendlyMessage,
            failedUrl = request.url?.toString(),
            canGoBack = view?.canGoBack() == true
        )
    }

    override fun onReceivedHttpError(
        view: WebView?,
        request: WebResourceRequest?,
        errorResponse: WebResourceResponse?
    ) {
        if (request?.isForMainFrame != true) return
        val statusCode = errorResponse?.statusCode ?: return
        if (statusCode < 400) return

        val failedUrl = request.url?.toString().orEmpty()
        if ((statusCode == 401 || statusCode == 403) &&
            UrlValidator.isDisallowedAuthUrl(failedUrl)
        ) {
            listener.onAuthBlocked(tabId, failedUrl)
            return
        }

        if (statusCode >= 500 || statusCode == 404) {
            val reason = errorResponse.reasonPhrase?.takeIf { it.isNotBlank() } ?: "Server error"
            pendingHttpError = PendingHttpError(
                statusCode = statusCode,
                reason = reason,
                failedUrl = failedUrl
            )
        }
    }

    override fun onReceivedSslError(
        view: WebView?,
        handler: SslErrorHandler?,
        error: SslError?
    ) {
        handler?.cancel()

        val failingUrl = error?.url
        val referenceUrl = lastStartedUrl.ifBlank { view?.url.orEmpty() }
        val failingHost = failingUrl?.let { runCatching { Uri.parse(it).host }.getOrNull() }
        val referenceHost = referenceUrl.takeIf { it.isNotBlank() }
            ?.let { runCatching { Uri.parse(it).host }.getOrNull() }
        val isMainFrame = failingHost.isNullOrBlank() ||
            referenceHost.isNullOrBlank() ||
            failingHost.equals(referenceHost, ignoreCase = true)

        if (isMainFrame) {
            hadMainFrameError = true
            pendingHttpError = null
            val detail = when (error?.primaryError) {
                SslError.SSL_UNTRUSTED -> "The site's security certificate is not trusted."
                SslError.SSL_EXPIRED -> "The site's security certificate has expired."
                SslError.SSL_IDMISMATCH -> "The security certificate does not match this host."
                SslError.SSL_NOTYETVALID -> "The site's security certificate is not yet valid."
                SslError.SSL_DATE_INVALID -> "The site's security certificate date is invalid."
                else -> "A secure connection could not be verified."
            }
            listener.onFatalError(
                tabId = tabId,
                message = "Secure connection failed (SSL). $detail",
                failedUrl = failingUrl ?: referenceUrl.ifBlank { null },
                canGoBack = view?.canGoBack() == true
            )
        }
    }

    override fun onRenderProcessGone(
        view: WebView?,
        detail: RenderProcessGoneDetail?
    ): Boolean {
        val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            detail?.didCrash() == true
        } else {
            false
        }
        listener.onRenderProcessGone(tabId, didCrash)
        return true
    }

    private fun inspectPageForEmptyHttpError(
        view: WebView,
        httpError: PendingHttpError,
        canGoBack: Boolean
    ) {
        val emptyCheckScript = """
            (function() {
                try {
                    var body = document.body;
                    if (!body) return true;
                    var text = (body.innerText || "").trim();
                    if (text.length > 16) return false;
                    var meaningful = body.querySelector("img, svg, canvas, iframe, video, input, button, a, main");
                    return !meaningful;
                } catch (e) {
                    return false;
                }
            })();
        """.trimIndent()

        view.evaluateJavascript(emptyCheckScript) { result ->
            if (result == "true" && !hadMainFrameError) {
                hadMainFrameError = true
                listener.onFatalError(
                    tabId = tabId,
                    message = "HTTP ${httpError.statusCode} — ${httpError.reason}",
                    failedUrl = httpError.failedUrl,
                    canGoBack = canGoBack
                )
            }
        }
    }

    private fun inspectPageForAuthBlock(view: WebView, currentUrl: String) {
        val checkScript = """
            (function() {
                try {
                    var text = (document.body && document.body.innerText) ? document.body.innerText.toLowerCase() : "";
                    return text.indexOf("disallowed_useragent") !== -1 ||
                        text.indexOf("this browser or app may not be secure") !== -1;
                } catch (e) {
                    return false;
                }
            })();
        """.trimIndent()

        view.evaluateJavascript(checkScript) { result ->
            if (result == "true") {
                listener.onAuthBlocked(tabId, currentUrl)
            }
        }
    }

    private fun formatNetworkError(errorCode: Int, fallback: String): String {
        return when (errorCode) {
            ERROR_HOST_LOOKUP -> "Could not find server. Check your internet connection."
            ERROR_CONNECT -> "Could not connect to the server. Please try again."
            ERROR_TIMEOUT -> "Connection timed out. Please try again."
            ERROR_FAILED_SSL_HANDSHAKE -> "Secure SSL handshake failed."
            ERROR_TOO_MANY_REQUESTS -> "Too many requests. Please wait a moment and retry."
            ERROR_REDIRECT_LOOP -> "Too many redirects occurred while loading this page."
            ERROR_FILE_NOT_FOUND -> "The requested resource could not be found."
            else -> fallback
        }
    }

    companion object {
        private const val ERROR_ABORTED = -3
    }
}

package com.triple.browser.webview

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature

/**
 * Configures WebView instances and manages shared cookie/cache operations.
 *
 * Important cookie behavior:
 * Android's [CookieManager] is a process-wide singleton shared across all
 * WebViews (Gemini, AI Studio, Antigravity, and any active popup overlay).
 * Clearing cookies affects every tab and may sign out Google accounts across
 * the whole app.
 */
object WebViewConfig {

    private val WV_TOKEN_REGEX = Regex(";\\s*wv\\b", RegexOption.IGNORE_CASE)
    private val VERSION_TOKEN_REGEX = Regex("Version/\\d+\\.\\d+\\s*", RegexOption.IGNORE_CASE)
    private val CHROME_TOKEN_REGEX = Regex("Chrome/[\\d.]+")
    private val MOBILE_TOKEN_REGEX = Regex("\\bMobile\\s*", RegexOption.IGNORE_CASE)
    private val PLATFORM_PAREN_REGEX = Regex("\\([^)]*\\)")
    private val EXTRA_SPACES_REGEX = Regex("\\s{2,}")

    /**
     * Derives a clean mobile User-Agent from the device WebView default UA by
     * stripping the "; wv" marker and "Version/x.y " token. Treated strictly as
     * best-effort since Google may still block embedded WebView sign-in.
     */
    fun buildMobileUserAgent(context: Context): String {
        val defaultUa = WebSettings.getDefaultUserAgent(context)
        return defaultUa
            .replace(WV_TOKEN_REGEX, "")
            .replace(VERSION_TOKEN_REGEX, "")
            .replace("; )", ")")
            .replace(EXTRA_SPACES_REGEX, " ")
            .trim()
    }

    fun buildDesktopUserAgent(context: Context): String {
        val defaultUa = WebSettings.getDefaultUserAgent(context)
        val chromeToken = CHROME_TOKEN_REGEX.find(defaultUa)?.value
        return if (chromeToken != null) {
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) $chromeToken Safari/537.36"
        } else {
            defaultUa
                .replace(PLATFORM_PAREN_REGEX, "(X11; Linux x86_64)")
                .replace(WV_TOKEN_REGEX, "")
                .replace(VERSION_TOKEN_REGEX, "")
                .replace(MOBILE_TOKEN_REGEX, "")
                .replace(EXTRA_SPACES_REGEX, " ")
                .trim()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Suppress("DEPRECATION")
    fun configureWebView(webView: WebView, desktopMode: Boolean) {
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        webView.isVerticalScrollBarEnabled = true
        webView.isHorizontalScrollBarEnabled = false
        webView.overScrollMode = View.OVER_SCROLL_NEVER

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_DEFAULT
            allowFileAccess = false
            allowContentAccess = true
            allowFileAccessFromFileURLs = false
            allowUniversalAccessFromFileURLs = false
            setGeolocationEnabled(false)
            mediaPlaybackRequiresUserGesture = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
        }

        suppressRequestedWithHeader(webView)
        applyViewportAndUserAgent(webView, desktopMode)

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)
    }

    /**
     * By default WebView adds an `X-Requested-With: <package name>` header to
     * every request, which is one of the signals sites (including Google sign-in)
     * use to recognise an embedded WebView. An empty allow-list stops it being
     * sent to any origin. Best-effort only: it needs a recent WebView and does not
     * guarantee that Google will accept sign-in inside an embedded browser.
     */
    private fun suppressRequestedWithHeader(webView: WebView) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) return
        runCatching {
            WebSettingsCompat.setRequestedWithHeaderOriginAllowList(webView.settings, emptySet())
        }
    }

    fun applyViewportAndUserAgent(webView: WebView, desktopMode: Boolean) {
        val context = webView.context
        webView.settings.apply {
            userAgentString = if (desktopMode) {
                buildDesktopUserAgent(context)
            } else {
                buildMobileUserAgent(context)
            }
            useWideViewPort = desktopMode
            loadWithOverviewMode = desktopMode
        }
    }

    fun flushCookies() {
        runCatching {
            CookieManager.getInstance().flush()
        }
    }

    fun clearTabCacheOnly(webView: WebView) {
        webView.clearCache(true)
        webView.clearFormData()
        webView.clearHistory()
    }

    fun clearTabDataWithCookies(webView: WebView, onComplete: () -> Unit) {
        clearTabCacheOnly(webView)
        val cookieManager = CookieManager.getInstance()
        cookieManager.removeAllCookies {
            flushCookies()
            onComplete()
        }
    }

    fun clearAllBrowsingData(webViews: Collection<WebView>, onComplete: () -> Unit) {
        webViews.forEach { clearTabCacheOnly(it) }
        runCatching {
            WebStorage.getInstance().deleteAllData()
        }
        val cookieManager = CookieManager.getInstance()
        cookieManager.removeAllCookies {
            flushCookies()
            onComplete()
        }
    }
}

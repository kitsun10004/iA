package com.triple.browser.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import java.util.Locale

object ExternalBrowserHelper {

    /**
     * Schemes a web page must never be able to hand to the system: they either
     * reach local files/content providers or are handled by the WebView itself.
     * Everything else (mailto:, tel:, market:, app deep links, ...) is passed to
     * whichever app can handle it.
     */
    private val BLOCKED_EXTERNAL_SCHEMES = setOf(
        "file",
        "content",
        "javascript",
        "data",
        "blob",
        "about",
        "intent",
        "filesystem"
    )

    /**
     * Opens [url] in a Custom Tab, falling back to the default external browser.
     *
     * Important limitation: Custom Tabs and external browsers maintain their own
     * cookie jar and do NOT share cookies with Android's embedded WebView
     * CookieManager. Opening a URL here lets the user continue in the browser
     * rather than signing them in inside Triple.
     */
    fun openInCustomTab(context: Context, url: String): Boolean {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        if (!UrlValidator.isHttpOrHttps(uri)) {
            return openExternalUri(context, uri)
        }

        val launchedCustomTab = runCatching {
            val customTabsIntent = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
            customTabsIntent.launchUrl(context, uri)
        }.isSuccess

        return if (launchedCustomTab) {
            true
        } else {
            openInExternalBrowser(context, url)
        }
    }

    fun openInExternalBrowser(context: Context, url: String): Boolean {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        return openExternalUri(context, uri)
    }

    fun openExternalUri(context: Context, uri: Uri): Boolean {
        if (!isExternalSchemeAllowed(uri)) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
    }

    internal fun isExternalSchemeAllowed(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        return !scheme.isNullOrBlank() && scheme !in BLOCKED_EXTERNAL_SCHEMES
    }
}

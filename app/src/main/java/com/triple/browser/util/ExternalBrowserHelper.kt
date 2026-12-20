package com.triple.browser.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent

object ExternalBrowserHelper {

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
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
    }
}

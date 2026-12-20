package com.triple.browser.util

import android.net.Uri
import java.util.Locale

sealed class UrlValidationResult {
    data class Valid(val normalizedUrl: String) : UrlValidationResult()
    data class Invalid(val reason: String) : UrlValidationResult()
}

object UrlValidator {

    private val HOST_PATTERN = Regex(
        pattern = "^[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(\\.[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)*$"
    )

    private val AUTH_ERROR_MARKERS = listOf(
        "disallowed_useragent",
        "signin/rejected",
        "v3/signin/rejected",
        "error=access_denied",
        "oauth/error"
    )

    fun validateHttpsUrl(rawInput: String): UrlValidationResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return UrlValidationResult.Invalid("URL cannot be empty")
        }
        if (trimmed.any { it.isWhitespace() }) {
            return UrlValidationResult.Invalid("URL cannot contain spaces")
        }

        val uri = runCatching { Uri.parse(trimmed) }.getOrNull()
            ?: return UrlValidationResult.Invalid("URL could not be parsed")

        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "https") {
            return UrlValidationResult.Invalid("Only https:// URLs are allowed")
        }

        val host = uri.host?.lowercase(Locale.ROOT)
        if (host.isNullOrBlank() || !HOST_PATTERN.matches(host)) {
            return UrlValidationResult.Invalid("Enter a valid host name (for example gemini.google.com)")
        }

        val port = uri.port
        if (port != -1 && port !in 1..65535) {
            return UrlValidationResult.Invalid("Port number must be between 1 and 65535")
        }

        val normalized = uri.buildUpon()
            .scheme("https")
            .encodedAuthority(
                if (port == -1) {
                    host
                } else {
                    "$host:$port"
                }
            )
            .build()
            .toString()

        return UrlValidationResult.Valid(normalized)
    }

    fun isHttpOrHttps(uri: Uri?): Boolean {
        val scheme = uri?.scheme?.lowercase(Locale.ROOT) ?: return false
        return scheme == "https" || scheme == "http"
    }

    fun isHttps(uri: Uri?): Boolean {
        val scheme = uri?.scheme?.lowercase(Locale.ROOT) ?: return false
        return scheme == "https"
    }

    /**
     * Checks whether [origin] is HTTPS and its host matches (or is a subdomain of)
     * one of the currently configured app URLs.
     */
    fun isAllowedOrigin(origin: Uri?, configuredUrls: Collection<String>): Boolean {
        if (!isHttps(origin)) return false
        val originHost = origin?.host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return false
        if (originHost.isEmpty()) return false
        val originPort = origin.port.takeUnless { it == -1 } ?: 443

        return configuredUrls.any { configuredUrl ->
            val allowedUri = runCatching { Uri.parse(configuredUrl) }.getOrNull()
            val allowedHost = allowedUri?.host
                ?.lowercase(Locale.ROOT)
                ?.trimEnd('.')
                .orEmpty()
            if (allowedHost.isEmpty()) {
                false
            } else {
                val allowedPort = allowedUri?.port.takeUnless { it == -1 } ?: 443
                originPort == allowedPort &&
                    (originHost == allowedHost || originHost.endsWith(".$allowedHost"))
            }
        }
    }

    fun isDisallowedAuthUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lowered = url.lowercase(Locale.ROOT)
        return AUTH_ERROR_MARKERS.any { lowered.contains(it) }
    }

    fun isGoogleAuthHost(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host = runCatching { Uri.parse(url).host }
            .getOrNull()
            ?.lowercase(Locale.ROOT)
            ?: return false
        return host == "accounts.google.com" || host == "myaccount.google.com"
    }
}

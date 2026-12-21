package com.triple.browser.util

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UrlValidatorTest {

    @Test
    fun `validateHttpsUrl accepts valid https url and normalizes host and scheme`() {
        val result = UrlValidator.validateHttpsUrl("  HTTPS://Gemini.Google.COM/app?hl=en  ")
        assertTrue(result is UrlValidationResult.Valid)
        assertEquals(
            "https://gemini.google.com/app?hl=en",
            (result as UrlValidationResult.Valid).normalizedUrl
        )
    }

    @Test
    fun `validateHttpsUrl preserves valid custom port`() {
        val result = UrlValidator.validateHttpsUrl("https://antigravity.google:8443/remote")
        assertTrue(result is UrlValidationResult.Valid)
        assertEquals(
            "https://antigravity.google:8443/remote",
            (result as UrlValidationResult.Valid).normalizedUrl
        )
    }

    @Test
    fun `validateHttpsUrl rejects non-https schemes`() {
        assertTrue(UrlValidator.validateHttpsUrl("http://gemini.google.com") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validateHttpsUrl("javascript:alert(1)") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validateHttpsUrl("file:///etc/passwd") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validateHttpsUrl("ftp://example.com") is UrlValidationResult.Invalid)
    }

    @Test
    fun `validateHttpsUrl rejects blank, whitespace, and malformed hosts`() {
        assertTrue(UrlValidator.validateHttpsUrl("") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validateHttpsUrl("   ") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validateHttpsUrl("https://gemini .google.com") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validateHttpsUrl("https://") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validateHttpsUrl("https://-invalid.example.com") is UrlValidationResult.Invalid)
    }

    @Test
    fun `validateHttpsUrl rejects out-of-range port`() {
        assertTrue(UrlValidator.validateHttpsUrl("https://example.com:0") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validateHttpsUrl("https://example.com:70000") is UrlValidationResult.Invalid)
    }

    @Test
    fun `isAllowedOrigin matches exact host and subdomains over https only`() {
        val configured = listOf(
            "https://gemini.google.com/app",
            "https://aistudio.google.com",
            "https://antigravity.google"
        )

        assertTrue(UrlValidator.isAllowedOrigin(Uri.parse("https://gemini.google.com"), configured))
        assertTrue(UrlValidator.isAllowedOrigin(Uri.parse("https://api.aistudio.google.com"), configured))
        assertTrue(UrlValidator.isAllowedOrigin(Uri.parse("https://remote.antigravity.google."), configured))

        // Reject lookalike domains, different schemes, and null/empty origins
        assertFalse(UrlValidator.isAllowedOrigin(Uri.parse("https://evilgemini.google.com"), configured))
        assertFalse(UrlValidator.isAllowedOrigin(Uri.parse("https://antigravity.google.evil.com"), configured))
        assertFalse(UrlValidator.isAllowedOrigin(Uri.parse("http://gemini.google.com"), configured))
        assertFalse(UrlValidator.isAllowedOrigin(Uri.parse("https://example.com"), configured))
        assertFalse(UrlValidator.isAllowedOrigin(null, configured))
    }

    @Test
    fun `isAllowedOrigin does not trust another configured service when scoped to one tab`() {
        val geminiOnly = listOf("https://gemini.google.com/app")

        assertTrue(
            UrlValidator.isAllowedOrigin(
                Uri.parse("https://gemini.google.com"),
                geminiOnly
            )
        )
        assertFalse(
            UrlValidator.isAllowedOrigin(
                Uri.parse("https://aistudio.google.com"),
                geminiOnly
            )
        )
        assertFalse(
            UrlValidator.isAllowedOrigin(
                Uri.parse("https://evilgemini.google.com"),
                geminiOnly
            )
        )
    }

    @Test
    fun `isAllowedOrigin requires matching explicit ports`() {
        val configured = listOf("https://antigravity.google:8443/remote")

        assertTrue(
            UrlValidator.isAllowedOrigin(
                Uri.parse("https://api.antigravity.google:8443"),
                configured
            )
        )
        assertFalse(
            UrlValidator.isAllowedOrigin(
                Uri.parse("https://antigravity.google"),
                configured
            )
        )
        assertFalse(
            UrlValidator.isAllowedOrigin(
                Uri.parse("https://antigravity.google:9443"),
                configured
            )
        )
    }

    @Test
    fun `isDisallowedAuthUrl detects explicit webview auth error markers only`() {
        assertTrue(
            UrlValidator.isDisallowedAuthUrl(
                "https://accounts.google.com/o/oauth2/auth?error=disallowed_useragent"
            )
        )
        assertTrue(UrlValidator.isDisallowedAuthUrl("https://accounts.google.com/v3/signin/rejected"))
        assertFalse(UrlValidator.isDisallowedAuthUrl("https://accounts.google.com/ServiceLogin"))
        assertFalse(UrlValidator.isDisallowedAuthUrl("https://gemini.google.com/app"))
    }

    @Test
    fun `isGoogleAuthHost matches only google account hosts`() {
        assertTrue(UrlValidator.isGoogleAuthHost("https://accounts.google.com/signin"))
        assertTrue(UrlValidator.isGoogleAuthHost("https://myaccount.google.com/"))
        assertFalse(UrlValidator.isGoogleAuthHost("https://accounts.google.com.evil.com/signin"))
        assertFalse(UrlValidator.isGoogleAuthHost("https://gemini.google.com/app"))
    }
}

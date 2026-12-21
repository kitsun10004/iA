package com.triple.browser.webview

import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Robolectric is needed because the script builder uses android's org.json.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BlobFetchScriptTest {

    @Test
    fun `fetch script embeds a fresh nonce each time`() {
        val a = BlobDownloadBridge.buildFetchBlobScript("blob:https://x/1", "a.txt", "text/plain")
        val b = BlobDownloadBridge.buildFetchBlobScript("blob:https://x/1", "a.txt", "text/plain")
        assertNotEquals(a, b)
    }

    @Test
    fun `fetch script passes the nonce to every bridge call`() {
        val script = BlobDownloadBridge.buildFetchBlobScript("blob:https://x/1", "a.txt", "text/plain")
        assertTrue(script.contains("bridge.saveBlob(reader.result, suggestedName, mime, nonce)"))
        assertTrue(script.contains("bridge.reportError(msg, nonce)"))
        assertTrue(script.contains("window.TripleBlobBridge"))
    }
}

package com.triple.browser.webview

import android.content.Context
import android.webkit.JavascriptInterface
import com.triple.browser.util.DownloadHelper
import org.json.JSONObject
import java.security.SecureRandom
import java.util.concurrent.Executors

/**
 * Constrained JavaScript bridge used exclusively to receive `blob:` download
 * payloads read in-page via `fetch` + `FileReader` and save them to Downloads.
 *
 * Android exposes a `@JavascriptInterface` object to every frame of the page,
 * including third-party iframes and any site the user navigates to inside a tab.
 * To stop such content from writing arbitrary files into Downloads, every call
 * must carry a single-use nonce that Triple generated and injected itself when the
 * user started a download (see [buildFetchBlobScript]). Calls with a missing,
 * unknown, reused or expired nonce are ignored silently.
 */
class BlobDownloadBridge(
    private val context: Context,
    private val onResult: (String) -> Unit
) {

    private val ioExecutor = Executors.newSingleThreadExecutor()

    @JavascriptInterface
    fun saveBlob(base64Data: String?, fileName: String?, mimeType: String?, nonce: String?) {
        if (!nonces.consume(nonce)) return
        val payload = base64Data.orEmpty()
        if (payload.isBlank()) {
            onResult("Download failed: empty blob data")
            return
        }
        if (ioExecutor.isShutdown) return
        try {
            ioExecutor.execute {
                val result = DownloadHelper.saveBase64Blob(
                    context = context,
                    base64Data = payload,
                    requestedFileName = fileName,
                    mimeType = mimeType
                )
                result
                    .onSuccess { message -> onResult(message) }
                    .onFailure { error -> onResult(error.message ?: "Failed to save blob download") }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            // Ignored: Activity is already shutting down.
        }
    }

    @JavascriptInterface
    fun reportError(message: String?, nonce: String?) {
        if (!nonces.consume(nonce)) return
        val text = message?.trim()?.takeIf { it.isNotEmpty() }?.take(200) ?: "Blob download failed"
        onResult(text)
    }

    fun shutdown() {
        ioExecutor.shutdown()
    }

    companion object {
        const val JS_INTERFACE_NAME = "TripleBlobBridge"

        private val nonces = BlobNonceStore()

        /**
         * Builds the script that reads [blobUrl] inside the page and hands it to the
         * bridge. Each call issues a fresh single-use nonce embedded in the script.
         */
        fun buildFetchBlobScript(
            blobUrl: String,
            suggestedFileName: String?,
            mimeType: String?
        ): String {
            val quotedUrl = JSONObject.quote(blobUrl)
            val quotedName = JSONObject.quote(suggestedFileName.orEmpty())
            val quotedMime = JSONObject.quote(mimeType.orEmpty())
            val quotedNonce = JSONObject.quote(nonces.issue())
            val maxBytes = DownloadHelper.MAX_BLOB_BYTES

            return """
                (function() {
                    var targetUrl = $quotedUrl;
                    var suggestedName = $quotedName;
                    var fallbackMime = $quotedMime;
                    var nonce = $quotedNonce;
                    var maxBytes = $maxBytes;
                    var bridge = window.$JS_INTERFACE_NAME;
                    if (!bridge) {
                        return;
                    }
                    fetch(targetUrl)
                        .then(function(response) {
                            if (!response.ok) {
                                throw new Error("Blob fetch failed (" + response.status + ")");
                            }
                            return response.blob();
                        })
                        .then(function(blob) {
                            if (blob.size > maxBytes) {
                                bridge.reportError("File exceeds 25 MB download limit", nonce);
                                return;
                            }
                            var mime = blob.type || fallbackMime || "application/octet-stream";
                            var reader = new FileReader();
                            reader.onloadend = function() {
                                if (typeof reader.result === "string") {
                                    bridge.saveBlob(reader.result, suggestedName, mime, nonce);
                                } else {
                                    bridge.reportError("Could not read blob download", nonce);
                                }
                            };
                            reader.onerror = function() {
                                bridge.reportError("Failed to read blob download", nonce);
                            };
                            reader.readAsDataURL(blob);
                        })
                        .catch(function(err) {
                            var msg = (err && err.message) ? err.message : "Blob download failed. Try Open in browser.";
                            bridge.reportError(msg, nonce);
                        });
                })();
            """.trimIndent()
        }
    }
}

/**
 * Issues and redeems single-use, short-lived nonces for [BlobDownloadBridge].
 * Pure Kotlin (no Android types) so it can be unit tested on the JVM.
 */
internal class BlobNonceStore(
    private val ttlMillis: Long = DEFAULT_TTL_MILLIS,
    private val maxOutstanding: Int = DEFAULT_MAX_OUTSTANDING,
    private val nowMillis: () -> Long = { System.nanoTime() / 1_000_000L }
) {
    private val random = SecureRandom()
    private val outstanding = LinkedHashMap<String, Long>()

    @Synchronized
    fun issue(): String {
        purgeExpired()
        while (outstanding.size >= maxOutstanding) {
            outstanding.remove(outstanding.keys.first())
        }
        val bytes = ByteArray(NONCE_BYTES).also { random.nextBytes(it) }
        val nonce = bytes.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
        outstanding[nonce] = nowMillis() + ttlMillis
        return nonce
    }

    /** Returns true exactly once for a valid, unexpired nonce. */
    @Synchronized
    fun consume(nonce: String?): Boolean {
        if (nonce.isNullOrEmpty()) return false
        val expiresAt = outstanding.remove(nonce) ?: return false
        return nowMillis() <= expiresAt
    }

    private fun purgeExpired() {
        val now = nowMillis()
        val iterator = outstanding.entries.iterator()
        while (iterator.hasNext()) {
            if (iterator.next().value < now) iterator.remove()
        }
    }

    companion object {
        const val DEFAULT_TTL_MILLIS = 120_000L
        const val DEFAULT_MAX_OUTSTANDING = 32
        private const val NONCE_BYTES = 16
    }
}

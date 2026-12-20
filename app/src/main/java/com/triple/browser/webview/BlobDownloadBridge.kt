package com.triple.browser.webview

import android.content.Context
import android.webkit.JavascriptInterface
import com.triple.browser.util.DownloadHelper
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * Constrained JavaScript bridge used exclusively to receive `blob:` download
 * payloads read in-page via `fetch` + `FileReader` and save them to Downloads.
 */
class BlobDownloadBridge(
    private val context: Context,
    private val onResult: (String) -> Unit
) {

    private val ioExecutor = Executors.newSingleThreadExecutor()

    @JavascriptInterface
    fun saveBlob(base64Data: String?, fileName: String?, mimeType: String?) {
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
    fun reportError(message: String?) {
        val text = message?.trim()?.takeIf { it.isNotEmpty() } ?: "Blob download failed"
        onResult(text)
    }

    fun shutdown() {
        ioExecutor.shutdown()
    }

    companion object {
        const val JS_INTERFACE_NAME = "TripleBlobBridge"

        fun buildFetchBlobScript(
            blobUrl: String,
            suggestedFileName: String?,
            mimeType: String?
        ): String {
            val quotedUrl = JSONObject.quote(blobUrl)
            val quotedName = JSONObject.quote(suggestedFileName.orEmpty())
            val quotedMime = JSONObject.quote(mimeType.orEmpty())
            val maxBytes = DownloadHelper.MAX_BLOB_BYTES

            return """
                (function() {
                    var targetUrl = $quotedUrl;
                    var suggestedName = $quotedName;
                    var fallbackMime = $quotedMime;
                    var maxBytes = $maxBytes;
                    if (!window.$JS_INTERFACE_NAME) {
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
                                window.$JS_INTERFACE_NAME.reportError("File exceeds 25 MB download limit");
                                return;
                            }
                            var mime = blob.type || fallbackMime || "application/octet-stream";
                            var reader = new FileReader();
                            reader.onloadend = function() {
                                if (typeof reader.result === "string") {
                                    window.$JS_INTERFACE_NAME.saveBlob(reader.result, suggestedName, mime);
                                } else {
                                    window.$JS_INTERFACE_NAME.reportError("Could not read blob download");
                                }
                            };
                            reader.onerror = function() {
                                window.$JS_INTERFACE_NAME.reportError("Failed to read blob download");
                            };
                            reader.readAsDataURL(blob);
                        })
                        .catch(function(err) {
                            var msg = (err && err.message) ? err.message : "Blob download failed. Try Open in browser.";
                            window.$JS_INTERFACE_NAME.reportError(msg);
                        });
                })();
            """.trimIndent()
        }
    }
}

package com.triple.browser.util

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

object DownloadHelper {

    const val MAX_BLOB_BYTES = 25 * 1024 * 1024 // 25 MB safety limit for JS bridge payloads

    fun enqueueDownload(
        context: Context,
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?
    ): Result<String> {
        val uri = runCatching { Uri.parse(url) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("Invalid download URL"))

        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme == "data") {
            return saveDataUrl(context, url, contentDisposition, mimeType)
        }
        if (scheme == "blob") {
            return Result.failure(
                UnsupportedOperationException(
                    "Blob download must be handled through the in-page bridge."
                )
            )
        }
        if (scheme != "http" && scheme != "https") {
            return Result.failure(
                UnsupportedOperationException("Unsupported download scheme: ${scheme ?: "unknown"}")
            )
        }

        return try {
            val fileName = sanitizeFileName(
                URLUtil.guessFileName(url, contentDisposition, mimeType)
            )

            val request = DownloadManager.Request(uri).apply {
                setTitle(fileName)
                setDescription("Downloading via Triple")
                setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                if (!mimeType.isNullOrBlank()) {
                    setMimeType(mimeType)
                }
                if (!userAgent.isNullOrBlank()) {
                    addRequestHeader("User-Agent", userAgent)
                }
                val cookies = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
                if (!cookies.isNullOrBlank()) {
                    addRequestHeader("Cookie", cookies)
                }
            }

            val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                ?: return Result.failure(
                    IllegalStateException("DownloadManager is unavailable on this device")
                )

            manager.enqueue(request)
            Result.success("Downloading $fileName")
        } catch (securityException: SecurityException) {
            Result.failure(
                IllegalStateException("Download blocked by system permission policy", securityException)
            )
        } catch (exception: Exception) {
            Result.failure(
                IllegalStateException(exception.localizedMessage ?: "Failed to start download", exception)
            )
        }
    }

    /**
     * Decodes a `data:` URL directly in Kotlin and writes it to Downloads.
     */
    fun saveDataUrl(
        context: Context,
        dataUrl: String,
        contentDisposition: String?,
        fallbackMimeType: String?
    ): Result<String> {
        val commaIndex = dataUrl.indexOf(',')
        if (commaIndex <= 5) {
            return Result.failure(IllegalArgumentException("Invalid data URL"))
        }

        val header = dataUrl.substring(5, commaIndex)
        val payload = dataUrl.substring(commaIndex + 1)
        val isBase64 = header.endsWith(";base64", ignoreCase = true)
        val rawMime = header
            .substringBefore(';')
            .trim()
            .takeIf { it.contains('/') }
            ?: fallbackMimeType?.trim()?.takeIf { it.contains('/') }
            ?: "application/octet-stream"

        val bytes = try {
            if (isBase64) {
                val cleanPayload = payload.replace(Regex("\\s+"), "")
                if (cleanPayload.length > MAX_BLOB_BYTES * 4L / 3L + 16) {
                    return Result.failure(IllegalStateException("File exceeds 25 MB download limit"))
                }
                Base64.decode(cleanPayload, Base64.DEFAULT)
            } else {
                if (payload.length > MAX_BLOB_BYTES * 3L) {
                    return Result.failure(IllegalStateException("File exceeds 25 MB download limit"))
                }
                val safeEncoded = payload.replace("+", "%2B")
                val decoded = URLDecoder.decode(safeEncoded, StandardCharsets.UTF_8.name())
                decoded.toByteArray(StandardCharsets.UTF_8)
            }
        } catch (e: Exception) {
            return Result.failure(IllegalArgumentException("Could not decode data URL", e))
        }

        val guessedName = extractFileNameFromDisposition(contentDisposition)
            ?: buildFallbackFileName(rawMime)

        return saveBytesToDownloads(
            context = context,
            bytes = bytes,
            requestedFileName = guessedName,
            mimeType = rawMime
        )
    }

    /**
     * Decodes a base64 payload sent from the WebView JS blob bridge and saves it
     * to the device Downloads collection.
     */
    fun saveBase64Blob(
        context: Context,
        base64Data: String,
        requestedFileName: String?,
        mimeType: String?
    ): Result<String> {
        val safeMime = mimeType?.trim()?.takeIf { it.contains('/') } ?: "application/octet-stream"
        val cleanPayload = base64Data
            .substringAfter("base64,", base64Data)
            .replace(Regex("\\s+"), "")

        if (cleanPayload.isEmpty()) {
            return Result.failure(IllegalArgumentException("Downloaded blob was empty"))
        }
        if (cleanPayload.length > MAX_BLOB_BYTES * 4L / 3L + 16) {
            return Result.failure(IllegalStateException("File exceeds 25 MB download limit"))
        }

        val bytes = try {
            Base64.decode(cleanPayload, Base64.DEFAULT)
        } catch (e: IllegalArgumentException) {
            return Result.failure(IllegalArgumentException("Invalid blob encoding", e))
        }

        val rawName = requestedFileName?.takeIf { it.isNotBlank() } ?: buildFallbackFileName(safeMime)
        return saveBytesToDownloads(
            context = context,
            bytes = bytes,
            requestedFileName = rawName,
            mimeType = safeMime
        )
    }

    fun saveBytesToDownloads(
        context: Context,
        bytes: ByteArray,
        requestedFileName: String,
        mimeType: String
    ): Result<String> {
        if (bytes.size > MAX_BLOB_BYTES) {
            return Result.failure(IllegalStateException("File exceeds 25 MB download limit"))
        }

        val fileName = ensureExtension(sanitizeFileName(requestedFileName), mimeType)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return Result.failure(IllegalStateException("Could not create file in Downloads"))

                try {
                    resolver.openOutputStream(itemUri)?.use { output ->
                        output.write(bytes)
                    } ?: run {
                        resolver.delete(itemUri, null, null)
                        return Result.failure(IllegalStateException("Could not write to Downloads"))
                    }
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                    Result.success("Saved $fileName to Downloads")
                } catch (writeError: Exception) {
                    runCatching { resolver.delete(itemUri, null, null) }
                    Result.failure(
                        IllegalStateException(
                            writeError.localizedMessage ?: "Failed to save $fileName",
                            writeError
                        )
                    )
                }
            } else {
                @Suppress("DEPRECATION")
                val downloadsDir = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS
                )
                if (!downloadsDir.exists()) {
                    downloadsDir.mkdirs()
                }
                var target = File(downloadsDir, fileName)
                if (target.exists()) {
                    val base = target.nameWithoutExtension
                    val ext = target.extension.takeIf { it.isNotEmpty() }?.let { ".$it" }.orEmpty()
                    target = File(downloadsDir, "${base}_${System.currentTimeMillis()}$ext")
                }
                FileOutputStream(target).use { it.write(bytes) }
                Result.success("Saved ${target.name} to Downloads")
            }
        } catch (securityException: SecurityException) {
            Result.failure(
                IllegalStateException(
                    "Storage permission is required on Android 9 and older to save this file.",
                    securityException
                )
            )
        } catch (exception: Exception) {
            Result.failure(
                IllegalStateException(exception.localizedMessage ?: "Failed to save download", exception)
            )
        }
    }

    fun extractFileNameFromDisposition(contentDisposition: String?): String? {
        if (contentDisposition.isNullOrBlank()) return null
        val utf8Match = Regex("filename\\*=UTF-8''([^;]+)", RegexOption.IGNORE_CASE)
            .find(contentDisposition)
            ?.groupValues
            ?.getOrNull(1)
        if (!utf8Match.isNullOrBlank()) {
            return runCatching {
                URLDecoder.decode(utf8Match.trim().trim('"'), StandardCharsets.UTF_8.name())
            }.getOrNull()
        }
        val plainMatch = Regex("filename=\"?([^\";]+)\"?", RegexOption.IGNORE_CASE)
            .find(contentDisposition)
            ?.groupValues
            ?.getOrNull(1)
        return plainMatch?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun buildFallbackFileName(mimeType: String): String {
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
            ?.takeIf { it.isNotBlank() }
            ?: "bin"
        return "triple_export_${System.currentTimeMillis()}.$ext"
    }

    private fun sanitizeFileName(raw: String): String {
        val base = raw
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim()
            .trimStart('.')
        return base.take(120).ifBlank { "download" }
    }

    private fun ensureExtension(fileName: String, mimeType: String): String {
        if (fileName.contains('.') && !fileName.endsWith('.')) return fileName
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
            ?.takeIf { it.isNotBlank() }
            ?: return fileName
        return "$fileName.$ext"
    }
}

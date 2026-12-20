package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "AiEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AiReplyResult(
    val text: String,
    val modelLabel: String
)

class AiEngine {

    private fun buildModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstructionText: String,
        temperatureValue: Double
    ): GenerativeModel {
        val sysContent = systemInstructionText.trim()
            .takeIf { it.isNotEmpty() }
            ?.let { content { text(it) } }
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = temperatureValue.toFloat().coerceIn(0f, 2f)
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = sysContent
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    suspend fun streamReply(
        historyMessages: List<ChatMessage>,
        userText: String,
        attachmentBitmap: Bitmap?,
        modelOption: StudioModelOption,
        thinkingLevel: ThinkingLevel,
        systemInstruction: String,
        temperature: Double,
        onChunk: (accumulatedText: String, modelLabel: String) -> Unit
    ): AiReplyResult {
        val safePrimaryLevel = if (thinkingLevel in modelOption.supportedThinkingLevels) {
            thinkingLevel
        } else {
            modelOption.defaultThinkingLevel
        }

        // Convert prior persisted messages to Gemini Content history (bounded to last 24 turns for speed).
        val chatHistory: List<Content> = historyMessages
            .takeLast(24)
            .filter { it.text.isNotBlank() }
            .map { msg ->
                val role = if (msg.role == "model") "model" else "user"
                content(role) { text(msg.text) }
            }

        val userTurnContent: Content = content("user") {
            if (attachmentBitmap != null) {
                image(attachmentBitmap)
            }
            text(userText)
        }

        val primaryLabel = modelOption.displayName
        val fallbackOption = StudioModelOption.FLASH_LITE
        val useDistinctFallback = modelOption != fallbackOption

        try {
            val text = withTimeout(PRIMARY_TIMEOUT_MS) {
                val primaryModel = buildModel(
                    modelName = modelOption.id,
                    level = safePrimaryLevel,
                    systemInstructionText = systemInstruction,
                    temperatureValue = temperature
                )
                collectStream(primaryModel, chatHistory, userTurnContent, primaryLabel, onChunk)
            }
            return AiReplyResult(text = text, modelLabel = primaryLabel)
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (!useDistinctFallback) throw e
            Log.w(TAG, "Primary model $primaryLabel timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!useDistinctFallback || !isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model $primaryLabel hit transient failure; falling back to Flash-Lite", e)
        }

        val fallbackLabel = "${fallbackOption.displayName} (fallback)"
        val fallbackText = withTimeout(FALLBACK_TIMEOUT_MS) {
            val fallbackModel = buildModel(
                modelName = fallbackOption.id,
                level = ThinkingLevel.MINIMAL,
                systemInstructionText = systemInstruction,
                temperatureValue = temperature
            )
            collectStream(fallbackModel, chatHistory, userTurnContent, fallbackLabel, onChunk)
        }
        return AiReplyResult(text = fallbackText, modelLabel = fallbackLabel)
    }

    private suspend fun collectStream(
        model: GenerativeModel,
        chatHistory: List<Content>,
        userTurn: Content,
        modelLabel: String,
        onChunk: (accumulatedText: String, modelLabel: String) -> Unit
    ): String {
        val chat = model.startChat(history = chatHistory)
        val buffer = StringBuilder()
        var lastEmitNs = 0L
        chat.sendMessageStream(userTurn).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
                val now = System.nanoTime()
                // Throttle UI emissions to ~33ms (30fps cinematic cadence) for smooth streaming on armeabi-v7a.
                if (lastEmitNs == 0L || (now - lastEmitNs) >= 33_000_000L) {
                    lastEmitNs = now
                    onChunk(buffer.toString(), modelLabel)
                }
            }
        }
        val finalText = buffer.toString()
        if (finalText.isNotEmpty()) {
            onChunk(finalText, modelLabel)
        }
        return finalText
    }
}

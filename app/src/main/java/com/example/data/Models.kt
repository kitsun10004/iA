package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class StudioModelOption(
    val id: String,
    val displayName: String,
    val shortName: String,
    val tagline: String,
    val supportedThinkingLevels: List<ThinkingLevel>,
    val defaultThinkingLevel: ThinkingLevel
) {
    HYDROGEN(
        id = "gemini-4-hydrogen",
        displayName = "Gemini 4 Hydrogen",
        shortName = "Hydrogen",
        tagline = "Balanced reasoning & fast everyday coding",
        supportedThinkingLevels = listOf(ThinkingLevel.LOW, ThinkingLevel.MEDIUM, ThinkingLevel.HIGH),
        defaultThinkingLevel = ThinkingLevel.LOW
    ),
    FLASH_38(
        id = "gemini-3.8-flash",
        displayName = "Gemini 3.8 Flash",
        shortName = "3.8 Flash",
        tagline = "High-throughput drafting & multimodal tasks",
        supportedThinkingLevels = listOf(ThinkingLevel.LOW, ThinkingLevel.MEDIUM, ThinkingLevel.HIGH),
        defaultThinkingLevel = ThinkingLevel.LOW
    ),
    FLASH_LITE(
        id = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        shortName = "Flash-Lite",
        tagline = "Instant replies & ultra-low latency",
        supportedThinkingLevels = listOf(ThinkingLevel.MINIMAL, ThinkingLevel.LOW, ThinkingLevel.MEDIUM, ThinkingLevel.HIGH),
        defaultThinkingLevel = ThinkingLevel.MINIMAL
    );

    companion object {
        fun fromId(id: String): StudioModelOption =
            entries.firstOrNull { it.id == id } ?: HYDROGEN

        fun coerceThinkingLevel(model: StudioModelOption, raw: String): ThinkingLevel {
            val parsed = when (raw.uppercase()) {
                "MINIMAL" -> ThinkingLevel.MINIMAL
                "LOW" -> ThinkingLevel.LOW
                "MEDIUM" -> ThinkingLevel.MEDIUM
                "HIGH" -> ThinkingLevel.HIGH
                else -> model.defaultThinkingLevel
            }
            return if (parsed in model.supportedThinkingLevels) parsed else model.defaultThinkingLevel
        }

        fun thinkingLevelName(level: ThinkingLevel): String = when (level) {
            ThinkingLevel.MINIMAL -> "MINIMAL"
            ThinkingLevel.LOW -> "LOW"
            ThinkingLevel.MEDIUM -> "MEDIUM"
            ThinkingLevel.HIGH -> "HIGH"
            else -> "LOW"
        }
    }
}

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New chat",
    val modelId: String = StudioModelOption.HYDROGEN.id,
    val systemInstruction: String = "",
    val thinkingLevel: String = "LOW",
    val temperature: Double = 0.7,
    val lastMessagePreview: String = "",
    val messageCount: Long = 0L,
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val conversationId: String = "",
    val role: String = "user",
    val text: String = "",
    val modelUsed: String = "",
    val hasAttachment: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedArtifact(
    @DocumentId val id: String = "",
    val userId: String = "",
    val conversationId: String = "",
    val title: String = "",
    val language: String = "text",
    val content: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PromptPreset(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val systemInstruction: String = "",
    val preferredModelId: String = StudioModelOption.HYDROGEN.id,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class ArtifactPreview(
    val title: String,
    val language: String,
    val content: String,
    val savedId: String? = null,
    val conversationId: String = ""
)

data class StarterPrompt(
    val title: String,
    val subtitle: String,
    val prompt: String
)

enum class AppDestination {
    CHAT,
    ARTIFACTS,
    PRESETS,
    AI_STUDIO_WEB
}

sealed interface GenerationState {
    data object Idle : GenerationState
    data object Thinking : GenerationState
    data class Streaming(val text: String, val modelLabel: String) : GenerationState
    data class CompletedUnsynced(val text: String, val modelLabel: String) : GenerationState
    data class Error(val message: String) : GenerationState
}

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

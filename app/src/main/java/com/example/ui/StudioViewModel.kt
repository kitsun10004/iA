package com.example.ui

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiEngine
import com.example.data.AppDestination
import com.example.data.ArtifactPreview
import com.example.data.ChatMessage
import com.example.data.Conversation
import com.example.data.DataUiState
import com.example.data.GenerationState
import com.example.data.PromptPreset
import com.example.data.SavedArtifact
import com.example.data.StudioModelOption
import com.example.data.StudioRepository
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "StudioViewModel"

@OptIn(ExperimentalCoroutinesApi::class)
class StudioViewModel(
    private val repository: StudioRepository,
    private val aiEngine: AiEngine = AiEngine()
) : ViewModel() {

    private val _destination = MutableStateFlow(AppDestination.CHAT)
    val destination: StateFlow<AppDestination> = _destination.asStateFlow()

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    // Draft / Run settings used for a new conversation or synced to the active conversation
    private val _selectedModel = MutableStateFlow(StudioModelOption.HYDROGEN)
    val selectedModel: StateFlow<StudioModelOption> = _selectedModel.asStateFlow()

    private val _selectedThinkingLevel = MutableStateFlow(ThinkingLevel.LOW)
    val selectedThinkingLevel: StateFlow<ThinkingLevel> = _selectedThinkingLevel.asStateFlow()

    private val _systemInstruction = MutableStateFlow("")
    val systemInstruction: StateFlow<String> = _systemInstruction.asStateFlow()

    private val _temperature = MutableStateFlow(0.7)
    val temperature: StateFlow<Double> = _temperature.asStateFlow()

    private val _generationState = MutableStateFlow<GenerationState>(GenerationState.Idle)
    val generationState: StateFlow<GenerationState> = _generationState.asStateFlow()

    private val _pendingAttachment = MutableStateFlow<Bitmap?>(null)
    val pendingAttachment: StateFlow<Bitmap?> = _pendingAttachment.asStateFlow()

    private val _activeArtifact = MutableStateFlow<ArtifactPreview?>(null)
    val activeArtifact: StateFlow<ArtifactPreview?> = _activeArtifact.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _showRunSettings = MutableStateFlow(false)
    val showRunSettings: StateFlow<Boolean> = _showRunSettings.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private var streamingJob: Job? = null

    val conversationsState: StateFlow<DataUiState<List<Conversation>>> =
        repository.observeConversations()
            .map<List<Conversation>, DataUiState<List<Conversation>>> { DataUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(DataUiState.Error(rootError.message ?: "Failed to load conversations"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = DataUiState.Loading
            )

    val messagesState: StateFlow<DataUiState<List<ChatMessage>>> =
        _activeConversationId
            .flatMapLatest { convId ->
                if (convId.isNullOrBlank()) {
                    flowOf<DataUiState<List<ChatMessage>>>(DataUiState.Success(emptyList()))
                } else {
                    repository.observeMessages(convId)
                        .map<List<ChatMessage>, DataUiState<List<ChatMessage>>> { DataUiState.Success(it) }
                        .catch { error ->
                            val firestoreError = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (firestoreError == null && error is CancellationException) throw error
                            val rootError = firestoreError ?: error
                            emit(DataUiState.Error(rootError.message ?: "Failed to load messages"))
                        }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = DataUiState.Success(emptyList())
            )

    val artifactsState: StateFlow<DataUiState<List<SavedArtifact>>> =
        repository.observeArtifacts()
            .map<List<SavedArtifact>, DataUiState<List<SavedArtifact>>> { DataUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(DataUiState.Error(rootError.message ?: "Failed to load artifacts"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = DataUiState.Loading
            )

    val presetsState: StateFlow<DataUiState<List<PromptPreset>>> =
        repository.observePresets()
            .map<List<PromptPreset>, DataUiState<List<PromptPreset>>> { DataUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(DataUiState.Error(rootError.message ?: "Failed to load presets"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = DataUiState.Loading
            )

    fun setDestination(destination: AppDestination) {
        _destination.value = destination
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setShowRunSettings(show: Boolean) {
        _showRunSettings.value = show
    }

    fun openArtifact(preview: ArtifactPreview) {
        _activeArtifact.value = preview
    }

    fun closeArtifact() {
        _activeArtifact.value = null
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun clearGenerationError() {
        if (_generationState.value is GenerationState.Error) {
            _generationState.value = GenerationState.Idle
        }
    }

    fun setAttachment(bitmap: Bitmap?) {
        _pendingAttachment.value = bitmap
    }

    fun startNewChat() {
        stopGeneration()
        _activeConversationId.value = null
        _destination.value = AppDestination.CHAT
        _generationState.value = GenerationState.Idle
        _pendingAttachment.value = null
    }

    fun selectConversation(conversation: Conversation) {
        stopGeneration()
        _activeConversationId.value = conversation.id
        val model = StudioModelOption.fromId(conversation.modelId)
        _selectedModel.value = model
        _selectedThinkingLevel.value = StudioModelOption.coerceThinkingLevel(model, conversation.thinkingLevel)
        _systemInstruction.value = conversation.systemInstruction
        _temperature.value = conversation.temperature.coerceIn(0.0, 2.0)
        _destination.value = AppDestination.CHAT
        _generationState.value = GenerationState.Idle
        _pendingAttachment.value = null
    }

    fun updateRunSettings(
        model: StudioModelOption,
        thinkingLevel: ThinkingLevel,
        systemInstruction: String,
        temperature: Double
    ) {
        val coercedLevel = if (thinkingLevel in model.supportedThinkingLevels) {
            thinkingLevel
        } else {
            model.defaultThinkingLevel
        }
        val clampedTemp = temperature.coerceIn(0.0, 2.0)
        val trimmedSystem = systemInstruction.trim().take(4000)

        _selectedModel.value = model
        _selectedThinkingLevel.value = coercedLevel
        _systemInstruction.value = trimmedSystem
        _temperature.value = clampedTemp

        val convId = _activeConversationId.value
        if (!convId.isNullOrBlank()) {
            viewModelScope.launch {
                repository.updateConversationSettings(
                    conversationId = convId,
                    modelId = model.id,
                    systemInstruction = trimmedSystem,
                    thinkingLevel = StudioModelOption.thinkingLevelName(coercedLevel),
                    temperature = clampedTemp
                ).onFailure {
                    _statusBanner.value = "Failed to sync settings: ${it.localizedMessage ?: "unknown error"}"
                }
            }
        }
    }

    fun applyPreset(preset: PromptPreset) {
        val model = StudioModelOption.fromId(preset.preferredModelId)
        updateRunSettings(
            model = model,
            thinkingLevel = model.defaultThinkingLevel,
            systemInstruction = preset.systemInstruction,
            temperature = _temperature.value
        )
        _destination.value = AppDestination.CHAT
        _statusBanner.value = "Applied preset \"${preset.name}\""
    }

    fun savePreset(name: String, instruction: String, model: StudioModelOption) {
        val safeName = name.trim()
        val safeInstruction = instruction.trim()
        if (safeName.isEmpty() || safeInstruction.isEmpty()) {
            _statusBanner.value = "Preset name and system instruction are required."
            return
        }
        viewModelScope.launch {
            repository.savePreset(safeName, safeInstruction, model.id)
                .onSuccess {
                    _statusBanner.value = "Saved preset \"$safeName\""
                }
                .onFailure {
                    _statusBanner.value = it.localizedMessage ?: "Could not save preset."
                }
        }
    }

    fun deletePreset(presetId: String) {
        viewModelScope.launch {
            repository.deletePreset(presetId)
                .onFailure { _statusBanner.value = "Could not delete preset." }
        }
    }

    fun saveArtifact(title: String, language: String, content: String) {
        val convId = _activeConversationId.value.orEmpty()
        viewModelScope.launch {
            repository.saveArtifact(
                conversationId = convId,
                title = title,
                language = language,
                content = content
            ).onSuccess { id ->
                _statusBanner.value = "Saved to Artifacts"
                val active = _activeArtifact.value
                if (active != null && active.content == content) {
                    _activeArtifact.value = active.copy(savedId = id)
                }
            }.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Could not save artifact."
            }
        }
    }

    fun deleteArtifact(artifactId: String) {
        viewModelScope.launch {
            repository.deleteArtifact(artifactId)
                .onSuccess {
                    if (_activeArtifact.value?.savedId == artifactId) {
                        _activeArtifact.value = null
                    }
                    _statusBanner.value = "Artifact deleted"
                }
                .onFailure {
                    _statusBanner.value = "Could not delete artifact."
                }
        }
    }

    fun renameConversation(conversationId: String, title: String) {
        viewModelScope.launch {
            repository.renameConversation(conversationId, title)
                .onFailure { _statusBanner.value = "Could not rename chat." }
        }
    }

    fun togglePinConversation(conversation: Conversation) {
        viewModelScope.launch {
            repository.togglePinConversation(conversation.id, !conversation.pinned)
                .onFailure { _statusBanner.value = "Could not update pin state." }
        }
    }

    fun deleteConversation(conversationId: String) {
        if (_activeConversationId.value == conversationId) {
            startNewChat()
        }
        viewModelScope.launch {
            repository.deleteConversation(conversationId)
                .onFailure { _statusBanner.value = "Could not delete conversation." }
        }
    }

    fun stopGeneration() {
        streamingJob?.cancel()
        streamingJob = null
        val current = _generationState.value
        if (current is GenerationState.Thinking || current is GenerationState.Streaming) {
            _generationState.value = GenerationState.Idle
        }
    }

    fun sendMessage(rawText: String) {
        val trimmed = rawText.trim()
        val bitmap = _pendingAttachment.value
        if (trimmed.isEmpty() && bitmap == null) return
        val promptText = trimmed.ifEmpty { "Analyze this attached image." }

        if (_generationState.value is GenerationState.Thinking ||
            _generationState.value is GenerationState.Streaming
        ) {
            return
        }

        val currentMessages = (messagesState.value as? DataUiState.Success)?.data.orEmpty()
        val model = _selectedModel.value
        val thinkingLevel = _selectedThinkingLevel.value
        val sysInstruction = _systemInstruction.value
        val temp = _temperature.value

        _pendingAttachment.value = null
        _generationState.value = GenerationState.Thinking

        streamingJob = viewModelScope.launch {
            try {
                // 1. Ensure a cloud conversation exists before sending.
                val convId = _activeConversationId.value ?: run {
                    val autoTitle = promptText.replace(Regex("\\s+"), " ").take(48)
                    val createResult = withTimeoutOrNull(12_000L) {
                        repository.createConversation(
                            title = autoTitle,
                            modelId = model.id,
                            systemInstruction = sysInstruction,
                            thinkingLevel = StudioModelOption.thinkingLevelName(thinkingLevel),
                            temperature = temp,
                            firstPreview = promptText
                        )
                    }
                    if (createResult == null) {
                        _generationState.value = GenerationState.Error(
                            "Could not reach the cloud database (timed out). Check your connection and try again."
                        )
                        return@launch
                    }
                    val createdId = createResult.getOrElse { error ->
                        _generationState.value = GenerationState.Error(
                            error.localizedMessage ?: "Failed to create conversation."
                        )
                        return@launch
                    }
                    _activeConversationId.value = createdId
                    createdId
                }

                // 2. Await user turn persistence (bounded) so message timestamps stay strictly ordered.
                val userSaved = withTimeoutOrNull(10_000L) {
                    repository.addMessage(
                        conversationId = convId,
                        role = "user",
                        text = promptText,
                        modelUsed = "",
                        hasAttachment = bitmap != null
                    )
                }
                if (userSaved == null || userSaved.isFailure) {
                    userSaved?.exceptionOrNull()?.let { Log.w(TAG, "Failed to persist user turn", it) }
                    _statusBanner.value = "Prompt sent, but failed to sync to cloud."
                }

                // 3. Stream Gemini reply via Firebase AI Logic with automatic Flash-Lite failover.
                val reply = aiEngine.streamReply(
                    historyMessages = currentMessages,
                    userText = promptText,
                    attachmentBitmap = bitmap,
                    modelOption = model,
                    thinkingLevel = thinkingLevel,
                    systemInstruction = sysInstruction,
                    temperature = temp,
                    onChunk = { accumulated, modelLabel ->
                        _generationState.value = GenerationState.Streaming(
                            text = accumulated,
                            modelLabel = modelLabel
                        )
                    }
                )

                if (reply.text.isBlank()) {
                    _generationState.value = GenerationState.Error("Model returned an empty response.")
                    return@launch
                }

                // 4. Persist completed model reply; keep it on screen if cloud sync fails or times out.
                val saved = withTimeoutOrNull(15_000L) {
                    repository.addMessage(
                        conversationId = convId,
                        role = "model",
                        text = reply.text,
                        modelUsed = reply.modelLabel,
                        hasAttachment = false
                    )
                }
                if (saved == null || saved.isFailure) {
                    _statusBanner.value = "Reply received, but failed to sync to cloud."
                    _generationState.value = GenerationState.CompletedUnsynced(
                        text = reply.text,
                        modelLabel = "${reply.modelLabel} · Local only"
                    )
                } else {
                    _generationState.value = GenerationState.Idle
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini streaming timed out after fallback attempt", e)
                _generationState.value = GenerationState.Error(
                    "Request timed out. Check your connection and try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini streaming failed", e)
                _generationState.value = GenerationState.Error(
                    e.localizedMessage ?: "Unable to reach Gemini right now."
                )
            } finally {
                streamingJob = null
            }
        }
    }
}

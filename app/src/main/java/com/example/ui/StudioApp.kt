package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AppDestination
import com.example.data.DataUiState
import com.example.data.GenerationState
import com.example.data.StarterPrompt
import com.example.ui.auth.signOut
import com.example.ui.components.AssistantMessageItem
import com.example.ui.components.ComposerBar
import com.example.ui.components.StudioDrawerContent
import com.example.ui.components.StudioEmblem
import com.example.ui.components.UserMessageBubble
import com.example.ui.sheets.ArtifactViewerSheet
import com.example.ui.sheets.ArtifactsLibraryScreen
import com.example.ui.sheets.PresetsLibraryScreen
import com.example.ui.sheets.RunSettingsSheet
import com.example.ui.web.AiStudioWebScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val DEFAULT_STARTERS = listOf(
    StarterPrompt(
        title = "Kotlin Compose card",
        subtitle = "Smooth 60fps UI snippet",
        prompt = "Write a clean, minimal Jetpack Compose Material 3 profile card in Kotlin with zero allocations during recomposition."
    ),
    StarterPrompt(
        title = "Debug a prompt",
        subtitle = "AI Studio system tuning",
        prompt = "Help me write a crisp system instruction that forces structured JSON output with strict edge-case handling."
    ),
    StarterPrompt(
        title = "Lean Android audit",
        subtitle = "Shrink APK for armv7a",
        prompt = "Give me a practical checklist to keep an online Android Jetpack Compose app fast and under 15MB on armeabi-v7a devices."
    ),
    StarterPrompt(
        title = "Summarize architecture",
        subtitle = "MVVM + Flow walkthrough",
        prompt = "Explain MVVM with Kotlin StateFlow and Firestore snapshots in 5 concise bullet points with a small code example."
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioApp(
    viewModel: StudioViewModel,
    userEmail: String,
    userDisplayName: String,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val destination by viewModel.destination.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val artifactsState by viewModel.artifactsState.collectAsStateWithLifecycle()
    val presetsState by viewModel.presetsState.collectAsStateWithLifecycle()
    val selectedModel by viewModel.selectedModel.collectAsStateWithLifecycle()
    val selectedThinking by viewModel.selectedThinkingLevel.collectAsStateWithLifecycle()
    val systemInstruction by viewModel.systemInstruction.collectAsStateWithLifecycle()
    val temperature by viewModel.temperature.collectAsStateWithLifecycle()
    val generationState by viewModel.generationState.collectAsStateWithLifecycle()
    val pendingAttachment by viewModel.pendingAttachment.collectAsStateWithLifecycle()
    val activeArtifact by viewModel.activeArtifact.collectAsStateWithLifecycle()
    val showRunSettings by viewModel.showRunSettings.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()

    var inputText by rememberSaveable { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    LaunchedEffect(statusBanner) {
        statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val bmp = decodeScaledBitmap(context, uri, maxDimension = 1280)
                if (bmp != null) {
                    viewModel.setAttachment(bmp)
                }
            }
        }
    }

    // Close drawer on back press if open
    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp

        val drawerContent: @Composable () -> Unit = {
            StudioDrawerContent(
                destination = destination,
                activeConversationId = activeConversationId,
                conversationsState = conversationsState,
                searchQuery = searchQuery,
                userEmail = userEmail,
                userDisplayName = userDisplayName,
                darkTheme = darkTheme,
                onToggleTheme = onToggleTheme,
                onSearchChange = viewModel::setSearchQuery,
                onNewChat = {
                    viewModel.startNewChat()
                    if (!isExpanded) scope.launch { drawerState.close() }
                },
                onNavigate = { target ->
                    viewModel.setDestination(target)
                    if (!isExpanded) scope.launch { drawerState.close() }
                },
                onSelectConversation = { conv ->
                    viewModel.selectConversation(conv)
                    if (!isExpanded) scope.launch { drawerState.close() }
                },
                onTogglePin = viewModel::togglePinConversation,
                onDeleteConversation = viewModel::deleteConversation,
                onSignOut = {
                    viewModel.stopGeneration()
                    signOut(credentialManager, scope)
                }
            )
        }

        val activeTitle = remember(destination, activeConversationId, conversationsState) {
            when (destination) {
                AppDestination.ARTIFACTS -> "Artifacts"
                AppDestination.PRESETS -> "System presets"
                AppDestination.AI_STUDIO_WEB -> "AI Studio Web"
                AppDestination.CHAT -> {
                    val convs = (conversationsState as? DataUiState.Success)?.data.orEmpty()
                    convs.firstOrNull { it.id == activeConversationId }?.title ?: "Studio"
                }
            }
        }

        val mainScaffold: @Composable () -> Unit = {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.statusBars,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            scrolledContainerColor = MaterialTheme.colorScheme.background
                        ),
                        navigationIcon = {
                            if (!isExpanded) {
                                if (destination != AppDestination.CHAT) {
                                    IconButton(
                                        onClick = { viewModel.setDestination(AppDestination.CHAT) },
                                        modifier = Modifier.testTag("top_back_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = stringResource(R.string.back)
                                        )
                                    }
                                } else {
                                    IconButton(
                                        onClick = { scope.launch { drawerState.open() } },
                                        modifier = Modifier.testTag("open_drawer_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Menu,
                                            contentDescription = stringResource(R.string.menu)
                                        )
                                    }
                                }
                            }
                        },
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = activeTitle,
                                    style = if (destination == AppDestination.CHAT && activeConversationId == null) {
                                        MaterialTheme.typography.headlineSmall
                                    } else {
                                        MaterialTheme.typography.titleLarge
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        actions = {
                            if (destination == AppDestination.CHAT) {
                                IconButton(
                                    onClick = { viewModel.setDestination(AppDestination.AI_STUDIO_WEB) },
                                    modifier = Modifier.testTag("topbar_web_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Language,
                                        contentDescription = stringResource(R.string.ai_studio_web),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.setShowRunSettings(true) },
                                    modifier = Modifier.testTag("topbar_settings_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tune,
                                        contentDescription = stringResource(R.string.run_settings),
                                        tint = if (systemInstruction.isNotBlank()) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        }
                    )
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    AnimatedContent(
                        targetState = destination,
                        label = "destination_switch"
                    ) { target ->
                        when (target) {
                            AppDestination.CHAT -> {
                                ChatPane(
                                    conversationId = activeConversationId.orEmpty(),
                                    messagesState = messagesState,
                                    generationState = generationState,
                                    inputText = inputText,
                                    onInputChange = { inputText = it },
                                    selectedModel = selectedModel,
                                    hasSystemInstruction = systemInstruction.isNotBlank(),
                                    attachmentBitmap = pendingAttachment,
                                    onPickImage = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onRemoveImage = { viewModel.setAttachment(null) },
                                    onOpenSettings = { viewModel.setShowRunSettings(true) },
                                    onOpenWeb = { viewModel.setDestination(AppDestination.AI_STUDIO_WEB) },
                                    onOpenArtifacts = { viewModel.setDestination(AppDestination.ARTIFACTS) },
                                    onStarterClick = { starter ->
                                        inputText = ""
                                        viewModel.sendMessage(starter.prompt)
                                    },
                                    onSend = {
                                        val payload = inputText
                                        inputText = ""
                                        viewModel.sendMessage(payload)
                                    },
                                    onStop = viewModel::stopGeneration,
                                    onDismissError = viewModel::clearGenerationError,
                                    onOpenArtifact = viewModel::openArtifact,
                                    onSaveArtifact = viewModel::saveArtifact
                                )
                            }

                            AppDestination.ARTIFACTS -> {
                                ArtifactsLibraryScreen(
                                    state = artifactsState,
                                    onOpenArtifact = viewModel::openArtifact,
                                    onDeleteArtifact = viewModel::deleteArtifact,
                                    onBack = { viewModel.setDestination(AppDestination.CHAT) }
                                )
                            }

                            AppDestination.PRESETS -> {
                                PresetsLibraryScreen(
                                    state = presetsState,
                                    onApplyPreset = viewModel::applyPreset,
                                    onCreatePreset = viewModel::savePreset,
                                    onDeletePreset = viewModel::deletePreset,
                                    onBack = { viewModel.setDestination(AppDestination.CHAT) }
                                )
                            }

                            AppDestination.AI_STUDIO_WEB -> {
                                AiStudioWebScreen(
                                    onBack = { viewModel.setDestination(AppDestination.CHAT) }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isExpanded) {
            Row(modifier = Modifier.fillMaxSize()) {
                drawerContent()
                Box(modifier = Modifier.weight(1f)) {
                    mainScaffold()
                }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        drawerContent()
                    }
                }
            ) {
                mainScaffold()
            }
        }
    }

    if (showRunSettings) {
        RunSettingsSheet(
            currentModel = selectedModel,
            currentThinkingLevel = selectedThinking,
            currentSystemInstruction = systemInstruction,
            currentTemperature = temperature,
            onDismiss = { viewModel.setShowRunSettings(false) },
            onApply = viewModel::updateRunSettings,
            onSaveAsPreset = viewModel::savePreset
        )
    }

    activeArtifact?.let { preview ->
        ArtifactViewerSheet(
            artifact = preview,
            onDismiss = viewModel::closeArtifact,
            onSave = viewModel::saveArtifact,
            onDelete = viewModel::deleteArtifact
        )
    }
}

@Composable
private fun ChatPane(
    conversationId: String,
    messagesState: DataUiState<List<com.example.data.ChatMessage>>,
    generationState: GenerationState,
    inputText: String,
    onInputChange: (String) -> Unit,
    selectedModel: com.example.data.StudioModelOption,
    hasSystemInstruction: Boolean,
    attachmentBitmap: Bitmap?,
    onPickImage: () -> Unit,
    onRemoveImage: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenWeb: () -> Unit,
    onOpenArtifacts: () -> Unit,
    onStarterClick: (StarterPrompt) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onDismissError: () -> Unit,
    onOpenArtifact: (com.example.data.ArtifactPreview) -> Unit,
    onSaveArtifact: (title: String, language: String, content: String) -> Unit
) {
    val listState = rememberLazyListState()
    val messages = (messagesState as? DataUiState.Success)?.data.orEmpty()
    val isGenerating = generationState is GenerationState.Thinking || generationState is GenerationState.Streaming
    val showWelcome = messages.isEmpty() && generationState is GenerationState.Idle

    val streamedLength = (generationState as? GenerationState.Streaming)?.text?.length ?: 0
    LaunchedEffect(messages.size, streamedLength, generationState is GenerationState.Thinking) {
        val total = messages.size + if (isGenerating) 1 else 0
        if (total > 0) {
            listState.scrollToItem(total - 1)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            if (showWelcome) {
                WelcomeCanvas(
                    modelDisplayName = selectedModel.displayName,
                    onStarterClick = onStarterClick,
                    onOpenWeb = onOpenWeb,
                    onOpenArtifacts = onOpenArtifacts
                )
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 760.dp)
                ) {
                    items(messages, key = { it.id.ifBlank { "${it.role}_${it.text.hashCode()}" } }) { msg ->
                        if (msg.role == "user") {
                            UserMessageBubble(message = msg)
                        } else {
                            AssistantMessageItem(
                                text = msg.text,
                                modelLabel = msg.modelUsed,
                                conversationId = conversationId,
                                isStreaming = false,
                                onOpenArtifact = onOpenArtifact,
                                onSaveArtifact = onSaveArtifact
                            )
                        }
                    }

                    when (generationState) {
                        is GenerationState.Thinking -> {
                            item(key = "live_thinking") {
                                ThinkingPulseIndicator(modelName = selectedModel.displayName)
                            }
                        }

                        is GenerationState.Streaming -> {
                            item(key = "live_streaming") {
                                AssistantMessageItem(
                                    text = generationState.text,
                                    modelLabel = generationState.modelLabel,
                                    conversationId = conversationId,
                                    isStreaming = true,
                                    onOpenArtifact = onOpenArtifact,
                                    onSaveArtifact = onSaveArtifact
                                )
                            }
                        }

                        else -> Unit
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = generationState is GenerationState.Error,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val errMsg = (generationState as? GenerationState.Error)?.message.orEmpty()
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .padding(horizontal = 14.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = errMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismissError) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss error",
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        ComposerBar(
            inputText = inputText,
            onInputChange = onInputChange,
            selectedModel = selectedModel,
            hasSystemInstruction = hasSystemInstruction,
            attachmentBitmap = attachmentBitmap,
            isGenerating = isGenerating,
            onPickImage = onPickImage,
            onRemoveImage = onRemoveImage,
            onOpenSettings = onOpenSettings,
            onSend = onSend,
            onStop = onStop,
            modifier = Modifier.widthIn(max = 780.dp)
        )
    }
}

@Composable
private fun WelcomeCanvas(
    modelDisplayName: String,
    onStarterClick: (StarterPrompt) -> Unit,
    onOpenWeb: () -> Unit,
    onOpenArtifacts: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 620.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        StudioEmblem(size = 48.dp)
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.greeting_title),
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.greeting_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Surface(
            shape = RoundedCornerShape(99.dp),
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {
            Text(
                text = "$modelDisplayName · Online",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }

        Spacer(modifier = Modifier.height(26.dp))

        // 2x2 starter prompt grid
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DEFAULT_STARTERS.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { starter ->
                        Surface(
                            onClick = { onStarterClick(starter) },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("starter_${starter.title.lowercase().replace(' ', '_')}")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = starter.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = starter.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                onClick = onOpenWeb,
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.ai_studio_web),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Surface(
                onClick = onOpenArtifacts,
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Code,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.artifacts),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun ThinkingPulseIndicator(modelName: String) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
            .alpha(alpha),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        StudioEmblem(size = 20.dp)
        Text(
            text = "Thinking with $modelName…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private suspend fun decodeScaledBitmap(
    context: Context,
    uri: Uri,
    maxDimension: Int
): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        var sampleSize = 1
        while (boundsOpts.outWidth / sampleSize > maxDimension || boundsOpts.outHeight / sampleSize > maxDimension) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
    }.getOrNull()
}

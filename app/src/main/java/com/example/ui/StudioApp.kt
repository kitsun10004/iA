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
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
import com.example.ui.components.geminiAuraBackground
import com.example.ui.sheets.ArtifactViewerSheet
import com.example.ui.sheets.ArtifactsLibraryScreen
import com.example.ui.sheets.PresetsLibraryScreen
import com.example.ui.sheets.RunSettingsSheet
import com.example.ui.theme.SparkleBlue
import com.example.ui.theme.SparkleCyan
import com.example.ui.theme.SparkleViolet
import com.example.ui.web.AiStudioWebScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val DEFAULT_STARTERS = listOf(
    StarterPrompt(
        title = "Kotlin Compose card",
        subtitle = "Smooth UI snippet",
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
                            containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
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
                                if (destination == AppDestination.CHAT && activeConversationId == null) {
                                    StudioEmblem(size = 20.dp)
                                }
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
                        transitionSpec = {
                            val forward = targetState.ordinal >= initialState.ordinal
                            val slideOffset = if (forward) 1 else -1
                            (fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                                slideInHorizontally(
                                    animationSpec = tween(260, easing = FastOutSlowInEasing),
                                    initialOffsetX = { (it * 0.06f * slideOffset).toInt() }
                                )) togetherWith
                                (fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                                    slideOutHorizontally(
                                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                                        targetOffsetX = { (-it * 0.04f * slideOffset).toInt() }
                                    )) using SizeTransform(clip = false)
                        },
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
                Box(modifier = Modifier.width(304.dp)) {
                    drawerContent()
                }
                Box(modifier = Modifier.weight(1f)) {
                    mainScaffold()
                }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        windowInsets = WindowInsets(0, 0, 0, 0),
                        modifier = Modifier.width(304.dp)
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
    val scope = rememberCoroutineScope()
    val messages = (messagesState as? DataUiState.Success)?.data.orEmpty()
    val isGenerating = generationState is GenerationState.Thinking || generationState is GenerationState.Streaming
    val showWelcome = messages.isEmpty() && generationState is GenerationState.Idle

    // Only auto-follow streaming output if user hasn't deliberately scrolled up.
    val isNearBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount == 0 || lastVisible >= info.totalItemsCount - 2
        }
    }

    val hasTrailingItem = isGenerating || generationState is GenerationState.CompletedUnsynced
    val totalItems = messages.size + if (hasTrailingItem) 1 else 0
    val streamedLength = (generationState as? GenerationState.Streaming)?.text?.length ?: 0

    // Scroll smoothly on new user message / start of thinking
    LaunchedEffect(messages.size, generationState is GenerationState.Thinking) {
        if (totalItems > 0 && isNearBottom) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    // Keep pinned cleanly during streaming without fighting upward gestures
    LaunchedEffect(streamedLength) {
        if (streamedLength > 0 && totalItems > 0 && isNearBottom) {
            listState.scrollToItem(totalItems - 1, scrollOffset = Int.MAX_VALUE)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (showWelcome) Modifier.geminiAuraBackground() else Modifier),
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
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 760.dp)
                ) {
                    items(messages, key = { it.id.ifBlank { "${it.role}_${it.text.hashCode()}" } }) { msg ->
                        if (msg.role == "user") {
                            UserMessageBubble(
                                message = msg,
                                modifier = Modifier.animateItem()
                            )
                        } else {
                            AssistantMessageItem(
                                text = msg.text,
                                modelLabel = msg.modelUsed,
                                conversationId = conversationId,
                                isStreaming = false,
                                onOpenArtifact = onOpenArtifact,
                                onSaveArtifact = onSaveArtifact,
                                modifier = Modifier.animateItem()
                            )
                        }
                    }

                    when (generationState) {
                        is GenerationState.Thinking -> {
                            item(key = "live_thinking") {
                                ThinkingWaveIndicator(modelName = selectedModel.displayName)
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

                        is GenerationState.CompletedUnsynced -> {
                            item(key = "completed_unsynced") {
                                AssistantMessageItem(
                                    text = generationState.text,
                                    modelLabel = generationState.modelLabel,
                                    conversationId = conversationId,
                                    isStreaming = false,
                                    onOpenArtifact = onOpenArtifact,
                                    onSaveArtifact = onSaveArtifact
                                )
                            }
                        }

                        else -> Unit
                    }
                }

                // Floating Jump-to-Latest pill when scrolled upward
                androidx.compose.animation.AnimatedVisibility(
                    visible = !isNearBottom && totalItems > 2,
                    enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.85f),
                    exit = fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.85f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp)
                ) {
                    Surface(
                        onClick = {
                            scope.launch {
                                listState.animateScrollToItem(maxOf(0, totalItems - 1))
                            }
                        },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        tonalElevation = 4.dp,
                        modifier = Modifier.testTag("jump_to_latest_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowDownward,
                                contentDescription = "Jump to latest",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Latest",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = generationState is GenerationState.Error,
            enter = fadeIn(tween(200)) + slideInVertically { it / 2 },
            exit = fadeOut(tween(160))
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
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 620.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AnimatedVisibility(
            visible = revealed,
            enter = fadeIn(tween(380)) + scaleIn(tween(380, easing = FastOutSlowInEasing), initialScale = 0.85f)
        ) {
            StudioEmblem(size = 54.dp, animated = true)
        }

        Spacer(modifier = Modifier.height(18.dp))

        AnimatedVisibility(
            visible = revealed,
            enter = fadeIn(tween(420, delayMillis = 60)) + slideInVertically(
                animationSpec = tween(420, delayMillis = 60, easing = FastOutSlowInEasing),
                initialOffsetY = { it / 5 }
            )
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = stringResource(R.string.greeting_title),
                    style = MaterialTheme.typography.displayMedium.copy(
                        brush = Brush.linearGradient(
                            colors = listOf(SparkleBlue, SparkleViolet, SparkleCyan)
                        )
                    ),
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
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                ) {
                    Text(
                        text = "$modelDisplayName · Online",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(26.dp))

        AnimatedVisibility(
            visible = revealed,
            enter = fadeIn(tween(450, delayMillis = 120)) + slideInVertically(
                animationSpec = tween(450, delayMillis = 120, easing = FastOutSlowInEasing),
                initialOffsetY = { it / 6 }
            )
        ) {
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
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.9f),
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

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        onClick = onOpenWeb,
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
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
                                tint = MaterialTheme.colorScheme.primary,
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
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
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
                                tint = MaterialTheme.colorScheme.secondary,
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
    }
}

@Composable
private fun ThinkingWaveIndicator(modelName: String) {
    val transition = rememberInfiniteTransition(label = "shimmer_wave")
    val offsetX by transition.animateFloat(
        initialValue = -300f,
        targetValue = 700f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_offset"
    )
    val shimmerBrush = Brush.linearGradient(
        colors = listOf(
            SparkleBlue.copy(alpha = 0.16f),
            SparkleViolet.copy(alpha = 0.48f),
            SparkleCyan.copy(alpha = 0.35f),
            SparkleBlue.copy(alpha = 0.16f)
        ),
        start = Offset(offsetX, 0f),
        end = Offset(offsetX + 320f, 0f)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            StudioEmblem(size = 20.dp, animated = true)
            Text(
                text = "Thinking with $modelName…",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .height(10.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(shimmerBrush)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.68f)
                .height(10.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(shimmerBrush)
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

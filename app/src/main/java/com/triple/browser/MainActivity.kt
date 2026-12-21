package com.triple.browser

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.triple.browser.data.AppSettings
import com.triple.browser.data.SettingsRepository
import com.triple.browser.ui.screens.MainScreen
import com.triple.browser.ui.theme.TripleTheme
import com.triple.browser.ui.theme.resolveDarkTheme
import com.triple.browser.util.PermissionHelper
import com.triple.browser.util.UrlValidator
import com.triple.browser.webview.WebViewController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var settingsRepository: SettingsRepository
    private lateinit var webViewController: WebViewController
    private val snackbarHostState = SnackbarHostState()
    private val loadedSettingsFlow = MutableStateFlow<AppSettings?>(null)

    @Volatile
    private var settingsLoaded = false

    private var isFullscreenWebView = true

    private var pendingFileCallback: ValueCallback<Array<Uri>>? = null
    private var fileChooserInFlight: Boolean = false

    private var pendingPermissionRequest: PermissionRequest? = null
    private var pendingSupportedResources: List<String> = emptyList()

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = pendingFileCallback
        pendingFileCallback = null
        fileChooserInFlight = false

        if (callback == null) return@registerForActivityResult

        val uris = if (result.resultCode == Activity.RESULT_OK) {
            extractSelectedUris(result.data)
        } else {
            null
        }
        callback.onReceiveValue(uris)
    }

    private val runtimePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grantResults ->
        val request = pendingPermissionRequest
        val requestedResources = pendingSupportedResources
        pendingPermissionRequest = null
        pendingSupportedResources = emptyList()

        if (request == null) return@registerForActivityResult

        val allowedWebResources = PermissionHelper.resourcesAllowedByPermissions(
            requestedResources = requestedResources,
            context = this
        )

        if (allowedWebResources.isNotEmpty()) {
            request.grant(allowedWebResources.toTypedArray())
        } else {
            request.deny()
        }

        val permanentlyDenied = grantResults.entries.any { (permission, granted) ->
            !granted && !shouldShowRequestPermissionRationale(permission)
        }
        if (permanentlyDenied) {
            showPermissionSettingsSnackbar()
        } else if (allowedWebResources.isEmpty()) {
            showSnackbar("Camera or microphone permission was denied.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        splashScreen.setKeepOnScreenCondition { !settingsLoaded }

        settingsRepository = SettingsRepository(applicationContext)
        webViewController = WebViewController(
            activity = this,
            onShowMessage = { message -> showSnackbar(message) },
            onRequestFileChooser = { callback, params -> launchFileChooser(callback, params) },
            onWebPermissionRequest = { request, configuredUrls ->
                handleWebPermissionRequest(request, configuredUrls)
            },
            onWebPermissionCanceled = { request ->
                if (pendingPermissionRequest === request) {
                    pendingPermissionRequest = null
                    pendingSupportedResources = emptyList()
                }
            },
            onSaveLastUrl = { tabId, url ->
                lifecycleScope.launch {
                    settingsRepository.setLastTabUrl(tabId, url)
                }
            }
        )

        lifecycleScope.launch {
            settingsRepository.migrateAntigravityWebAppUrl()
            val initialSettings = settingsRepository.settingsFlow.first()
            loadedSettingsFlow.value = initialSettings
            settingsLoaded = true
            applyKeepScreenOn(initialSettings.keepScreenOn)
            webViewController.initialize(initialSettings)
            handleShareIntent(intent)

            settingsRepository.settingsFlow.collect { updatedSettings ->
                loadedSettingsFlow.value = updatedSettings
                applyKeepScreenOn(updatedSettings.keepScreenOn)
                webViewController.applySettings(updatedSettings)
            }
        }

        setContent {
            val loadedSettings by loadedSettingsFlow.collectAsStateWithLifecycle()
            val settings = loadedSettings ?: return@setContent

            val activeTab by webViewController.activeTab.collectAsStateWithLifecycle()
            val tabStates by webViewController.tabStates.collectAsStateWithLifecycle()
            val popupState by webViewController.popupState.collectAsStateWithLifecycle()
            val contextMenuRequest by webViewController.contextMenuRequest.collectAsStateWithLifecycle()
            val pendingJsDialog by webViewController.pendingJsDialog.collectAsStateWithLifecycle()
            val isDarkTheme = resolveDarkTheme(settings.themeMode)

            LaunchedEffect(isDarkTheme) {
                val barStyle = if (isDarkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }

            TripleTheme(themeMode = settings.themeMode) {
                MainScreen(
                    settings = settings,
                    activeTab = activeTab,
                    tabStates = tabStates,
                    popupState = popupState,
                    contextMenuRequest = contextMenuRequest,
                    pendingJsDialog = pendingJsDialog,
                    snackbarHostState = snackbarHostState,
                    webViewController = webViewController,
                    onSelectTab = { tabId -> webViewController.selectTab(tabId) },
                    onReloadActiveTab = { webViewController.reloadActiveTab() },
                    onRetryTab = { tabId -> webViewController.retryTab(tabId) },
                    onToggleDesktopMode = { tabId, enabled ->
                        lifecycleScope.launch {
                            settingsRepository.setDesktopMode(tabId, enabled)
                        }
                    },
                    onThemeModeChange = { mode ->
                        lifecycleScope.launch {
                            settingsRepository.setThemeMode(mode)
                        }
                    },
                    onKeepScreenOnChange = { enabled ->
                        lifecycleScope.launch {
                            settingsRepository.setKeepScreenOn(enabled)
                        }
                    },
                    onCustomTabEnabledChange = { enabled ->
                        lifecycleScope.launch {
                            settingsRepository.setCustomTabEnabled(enabled)
                        }
                    },
                    onCustomTabNameSave = { name ->
                        settingsRepository.setCustomTabName(name)
                    },
                    onTabOrderChange = { order ->
                        lifecycleScope.launch {
                            settingsRepository.setTabOrder(order)
                        }
                    },
                    onTabHiddenChange = { tabId, hidden ->
                        lifecycleScope.launch {
                            settingsRepository.setTabHidden(tabId, hidden)
                        }
                    },
                    onSaveTabUrl = { tabId, rawUrl ->
                        settingsRepository.setTabUrl(tabId, rawUrl)
                    },
                    onResetUrls = {
                        settingsRepository.resetUrlsToDefaults()
                    },
                    onClearTabCacheOnly = { tabId ->
                        webViewController.clearTabCacheOnly(tabId)
                    },
                    onClearTabDataWithCookies = { tabId ->
                        lifecycleScope.launch {
                            settingsRepository.clearLastTabUrl(tabId)
                        }
                        webViewController.clearTabDataWithCookies(tabId)
                    },
                    onClearAllBrowsingData = {
                        lifecycleScope.launch {
                            settingsRepository.clearAllLastTabUrls()
                        }
                        webViewController.clearAllBrowsingData()
                    },
                    onDismissAuthBanner = { tabId ->
                        webViewController.dismissAuthBanner(tabId)
                    },
                    onFullscreenChanged = { fullscreen ->
                        isFullscreenWebView = fullscreen
                        applySystemBarsVisibility()
                    },
                    onShowMessage = { message -> showSnackbar(message) }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (::webViewController.isInitialized) {
            handleShareIntent(intent)
        }
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val type = intent.type ?: return
        if (!type.startsWith("text/")) return
        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()?.takeIf { it.isNotEmpty() }
            ?: return
        // Consume once so rotation/re-entry doesn't re-paste.
        intent.removeExtra(Intent.EXTRA_TEXT)
        webViewController.pasteSharedText(sharedText)
    }

    private fun applyKeepScreenOn(enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun applySystemBarsVisibility() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (isFullscreenWebView) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applySystemBarsVisibility()
        }
    }

    override fun onResume() {
        super.onResume()
        applySystemBarsVisibility()
        if (::webViewController.isInitialized) {
            webViewController.onResume()
        }
    }

    override fun onPause() {
        if (::webViewController.isInitialized) {
            webViewController.onPause()
        }
        super.onPause()
    }

    override fun onStop() {
        if (::webViewController.isInitialized) {
            webViewController.onStop()
        }
        super.onStop()
    }

    override fun onDestroy() {
        cancelPendingFileCallback()
        cancelPendingPermissionRequest()
        // WebViewController is Activity-scoped. Activities can be recreated for
        // configuration changes that are not listed in android:configChanges, so
        // release its WebViews and executor on every destruction, not only finish.
        if (::webViewController.isInitialized) {
            webViewController.destroyAll()
        }
        super.onDestroy()
    }

    private fun launchFileChooser(
        filePathCallback: ValueCallback<Array<Uri>>,
        fileChooserParams: WebChromeClient.FileChooserParams
    ): Boolean {
        if (fileChooserInFlight) {
            filePathCallback.onReceiveValue(null)
            return false
        }

        cancelPendingFileCallback()
        pendingFileCallback = filePathCallback
        fileChooserInFlight = true

        val intent = runCatching {
            fileChooserParams.createIntent().apply {
                if (fileChooserParams.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }
            }
        }.getOrElse {
            Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                if (fileChooserParams.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }
            }
        }

        return try {
            fileChooserLauncher.launch(intent)
            true
        } catch (exception: Exception) {
            cancelPendingFileCallback()
            showSnackbar("No file picker app available.")
            false
        }
    }

    private fun extractSelectedUris(data: Intent?): Array<Uri>? {
        if (data == null) return null

        val clipData = data.clipData
        if (clipData != null && clipData.itemCount > 0) {
            val uris = buildList {
                for (i in 0 until clipData.itemCount) {
                    clipData.getItemAt(i)?.uri?.let { add(it) }
                }
            }
            return if (uris.isNotEmpty()) uris.toTypedArray() else null
        }

        return data.data?.let { arrayOf(it) }
    }

    private fun cancelPendingFileCallback() {
        val callback = pendingFileCallback
        pendingFileCallback = null
        fileChooserInFlight = false
        callback?.onReceiveValue(null)
    }

    private fun handleWebPermissionRequest(
        request: PermissionRequest,
        configuredUrls: Collection<String>
    ) {
        runOnUiThread {
            if (!UrlValidator.isAllowedOrigin(request.origin, configuredUrls)) {
                request.deny()
                showSnackbar("Blocked camera/microphone request from untrusted origin.")
                return@runOnUiThread
            }

            val mapping = PermissionHelper.mapRequestedResources(request.resources)
            if (mapping.supportedWebResources.isEmpty()) {
                request.deny()
                return@runOnUiThread
            }

            val missing = PermissionHelper.missingPermissions(
                context = this,
                required = mapping.requiredAndroidPermissions
            )
            if (missing.isEmpty()) {
                request.grant(mapping.supportedWebResources.toTypedArray())
                return@runOnUiThread
            }

            cancelPendingPermissionRequest()
            pendingPermissionRequest = request
            pendingSupportedResources = mapping.supportedWebResources
            runtimePermissionLauncher.launch(missing.toTypedArray())
        }
    }

    private fun cancelPendingPermissionRequest() {
        val existing = pendingPermissionRequest
        pendingPermissionRequest = null
        pendingSupportedResources = emptyList()
        runCatching { existing?.deny() }
    }

    private fun showSnackbar(message: String) {
        lifecycleScope.launch {
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short
            )
        }
    }

    private fun showPermissionSettingsSnackbar() {
        lifecycleScope.launch {
            val result = snackbarHostState.showSnackbar(
                message = "Permission permanently denied. Enable it in App Settings.",
                actionLabel = "Settings",
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                PermissionHelper.openAppSettings(this@MainActivity)
            }
        }
    }
}

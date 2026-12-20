# TRIPLE — Android project (full source as text, ready to paste into Google AI Studio)

## HOW TO USE THIS FILE IN AI STUDIO
Paste this whole file as the first message (or upload it as a text file), then add your request.
Instructions for the AI:
- This is an existing native Android app (Kotlin, Jetpack Compose, Material 3, minSdk 24, AGP 8.7.3, Kotlin 2.0.21). It is NOT a web app.
- Keep the package name `com.triple.browser` and the folder structure shown in the FILE TREE.
- When you change something, output the COMPLETE updated file with its full path as a heading. Never output partial snippets or "...rest unchanged".
- Do not add native (C/C++) libraries.
- Work through the IMPROVEMENT NOTES below in priority order unless I say otherwise. Do one priority level per reply.

## WHAT THE APP DOES
Triple is a tabbed WebView wrapper holding three persistent tabs: Gemini, AI Studio and Antigravity. Each tab is its own WebView kept alive in memory and switched with VISIBLE/GONE. Features: navigation drawer, per-tab desktop-site mode, editable start URLs (https only), light/dark/system theme (DataStore), file uploads, camera/mic permission bridging with origin checks, DownloadManager downloads, JS alert/confirm/prompt dialogs, error overlay with retry, a "sign-in blocked" banner, and cache/cookie clearing. CI builds a debug APK with GitHub Actions.

---

# IMPROVEMENT NOTES (from reading the code)

## Priority 1 — Things that are likely broken or misleading
1. **"Open in Chrome" cannot fix Google sign-in.** `ExternalBrowserHelper` itself documents that Custom Tabs/Chrome do not share cookies with WebView. So the sign-in banner (`AuthFallbackBanner`) sends the user somewhere that cannot sign them in inside Triple. Reword the banner honestly ("Google blocks sign-in inside embedded browsers"), and pick a real strategy:
   - Keep the User-Agent trick (strip `; wv` and `Version/x.y`) but treat it as best-effort; Google can break it at any time.
   - Offer an alternative sign-in path, e.g. open the sign-in page in a Custom Tab and, after login, reload the WebView only if the site uses a flow that works that way. Otherwise be upfront in the UI that this tab needs a different approach.
   - Consider a different engine (e.g. GeckoView) only if the UA workaround stops working; it is a big change and adds native libraries.
2. **Popups lose their opener.** `onCreateWindow` captures only the target URL and loads it in the current WebView. Any flow that relies on `window.opener` / `postMessage` (some OAuth and payment popups) will break. If you see this, load popups in a second visible WebView overlay instead of discarding the opener link.
3. **Blob/data downloads are rejected.** `DownloadHelper` returns an error for `blob:` and `data:` URLs, and many AI exports (code, images, files from Gemini/AI Studio) are blobs. Fix: inject a small JS bridge (`@JavascriptInterface`) that reads the blob via `fetch` + `FileReader` and passes base64 back, then save with `MediaStore.Downloads` (works without storage permission on Android 10+). Update ProGuard rules for the interface when you enable R8.
4. **Open-in-browser fallback text is wrong in a few places.** The error overlay button says "Open in Chrome" but uses Custom Tabs/default browser. Rename to "Open in browser".
5. **404/5xx replace the page with the error overlay.** In `TripleWebViewClient.onReceivedHttpError`, sites with their own 404 page (or SPAs that return 404 for a route but render content) get covered by the overlay. Show the overlay only for network errors, or only for HTTP errors when the page body is effectively empty.

## Priority 2 — Performance and battery
6. **Lazy-load tabs.** `WebViewController.initialize` creates and loads all three WebViews at launch. On a mid-range phone that is a lot of RAM and data. Create/load the Gemini tab first; create the other two the first time they are selected.
7. **Pause hidden tabs.** Hidden WebViews keep running JS timers and media. When switching tabs call `onPause()` on the tab being hidden and `onResume()` on the new one (keep the cookie flush in `onPause`). Note `pauseTimers()` is global to all WebViews, so use per-view `onPause/onResume` only.
8. **Remember where each tab was.** After process death or app restart every tab reloads its configured start URL. Persist each tab's last URL in DataStore (on `onPageFinished`) and restore it, or use `WebView.saveState(Bundle)` per tab.
9. **Avoid the startup flash.** The manifest theme is `@android:style/Theme.Material.Light.NoActionBar`, so dark-mode users see a white window before Compose draws, and `collectAsStateWithLifecycle(initialValue = AppSettings())` briefly shows the default theme. Add a real `Theme.Triple` (DayNight, dark `windowBackground`) and use `androidx.core:core-splashscreen` with `setKeepOnScreenCondition { !settingsLoaded }`.

## Priority 3 — Build, release and maintenance
10. **Add the Gradle wrapper** (`gradlew`, `gradlew.bat`, `gradle/wrapper/*`). The CI uses `setup-gradle` with a pinned 8.9, which works, but the project cannot be opened/built reproducibly elsewhere without the wrapper. Then change CI to `./gradlew assembleDebug` and add `gradle/actions/wrapper-validation@v4`.
11. **Release build.** `isMinifyEnabled = false`. For a release APK set `isMinifyEnabled = true`, `isShrinkResources = true`, add a `signingConfig` read from GitHub Secrets, and add a `assembleRelease` job that uploads the signed APK.
12. **CI hygiene.** Add `permissions: contents: read`, `concurrency` with `cancel-in-progress: true`, and upload the APK only from the `main` branch.
13. **Update dependencies.** AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.12.01 and compileSdk/targetSdk 35 were current in late 2024. Check for newer stable versions in `gradle/libs.versions.toml` and bump them together (AGP, Kotlin and Gradle versions must stay compatible).
14. **Enable WebView debugging in debug builds only:** `WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)` (buildConfig is already enabled). This lets you inspect pages via `chrome://inspect`.
15. **Predictive back.** Add `android:enableOnBackInvokedCallback="true"` to `<application>`; the Compose `BackHandler` already fits it.

## Priority 4 — Small code-quality fixes
16. `MainActivity` calls `enableEdgeToEdge` twice (in `onCreate` and in a `LaunchedEffect`). Keep only the effect, or only `onCreate` with the resolved theme.
17. In `onReceivedSslError`, deciding "is this the main frame" with `startsWith` on the URL is fragile. Track the URL passed to `onPageStarted` and compare hosts instead.
18. `SettingsRepository.settingsFlow` re-validates every URL on every emission. Harmless, but validate on write only and trust stored values (fall back to default if parsing fails).
19. `AuthFallbackBanner` shows even for a plain 401/403 on Google hosts. Restrict to the `disallowed_useragent` / "may not be secure" cases so it does not cry wolf.
20. Add a few unit tests for `UrlValidator` (https-only, ports, subdomain matching in `isAllowedOrigin`) — it is pure logic and the security-sensitive part of the app.
21. Verify the default URLs in `TabId` are still correct, in particular `https://antigravity.google.com/remote`, and keep them editable in Settings as they are now.

## Priority 5 — Nice-to-have features
- "Share to Triple": accept `ACTION_SEND` text and paste it into the active tab's input via a JS snippet.
- Per-tab pull-to-refresh (`SwipeRefreshLayout`) and a "scroll to top" action.
- Optional "keep screen on" toggle while a tab is generating.
- Long-press on links/images: open in browser, copy link, save image.
- Reorderable/hideable tabs and an option to add a fourth custom tab.

---

# FILE TREE
- Triple/.github/workflows/build.yml
- Triple/app/build.gradle.kts
- Triple/app/proguard-rules.pro
- Triple/app/src/main/AndroidManifest.xml
- Triple/app/src/main/java/com/triple/browser/MainActivity.kt
- Triple/app/src/main/java/com/triple/browser/data/AppSettings.kt
- Triple/app/src/main/java/com/triple/browser/data/AppTab.kt
- Triple/app/src/main/java/com/triple/browser/data/SettingsRepository.kt
- Triple/app/src/main/java/com/triple/browser/ui/components/AuthFallbackBanner.kt
- Triple/app/src/main/java/com/triple/browser/ui/components/ErrorOverlay.kt
- Triple/app/src/main/java/com/triple/browser/ui/components/JsDialogHost.kt
- Triple/app/src/main/java/com/triple/browser/ui/components/TripleDrawer.kt
- Triple/app/src/main/java/com/triple/browser/ui/components/TripleTopBar.kt
- Triple/app/src/main/java/com/triple/browser/ui/screens/MainScreen.kt
- Triple/app/src/main/java/com/triple/browser/ui/screens/SettingsScreen.kt
- Triple/app/src/main/java/com/triple/browser/ui/theme/Color.kt
- Triple/app/src/main/java/com/triple/browser/ui/theme/Theme.kt
- Triple/app/src/main/java/com/triple/browser/ui/theme/Type.kt
- Triple/app/src/main/java/com/triple/browser/util/DownloadHelper.kt
- Triple/app/src/main/java/com/triple/browser/util/ExternalBrowserHelper.kt
- Triple/app/src/main/java/com/triple/browser/util/PermissionHelper.kt
- Triple/app/src/main/java/com/triple/browser/util/UrlValidator.kt
- Triple/app/src/main/java/com/triple/browser/webview/TripleWebChromeClient.kt
- Triple/app/src/main/java/com/triple/browser/webview/TripleWebViewClient.kt
- Triple/app/src/main/java/com/triple/browser/webview/WebViewConfig.kt
- Triple/app/src/main/java/com/triple/browser/webview/WebViewController.kt
- Triple/app/src/main/res/drawable/ic_ai_studio.xml
- Triple/app/src/main/res/drawable/ic_antigravity.xml
- Triple/app/src/main/res/drawable/ic_delete_sweep.xml
- Triple/app/src/main/res/drawable/ic_desktop.xml
- Triple/app/src/main/res/drawable/ic_error_outline.xml
- Triple/app/src/main/res/drawable/ic_gemini.xml
- Triple/app/src/main/res/drawable/ic_launcher_background.xml
- Triple/app/src/main/res/drawable/ic_launcher_foreground.xml
- Triple/app/src/main/res/drawable/ic_launcher_monochrome.xml
- Triple/app/src/main/res/drawable/ic_link.xml
- Triple/app/src/main/res/drawable/ic_open_in_browser.xml
- Triple/app/src/main/res/drawable/ic_palette.xml
- Triple/app/src/main/res/drawable/ic_shield_warning.xml
- Triple/app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml
- Triple/app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml
- Triple/app/src/main/res/mipmap-anydpi/ic_launcher.xml
- Triple/app/src/main/res/mipmap-anydpi/ic_launcher_round.xml
- Triple/app/src/main/res/values/colors.xml
- Triple/app/src/main/res/values/strings.xml
- Triple/app/src/main/res/xml/backup_rules.xml
- Triple/app/src/main/res/xml/data_extraction_rules.xml
- Triple/build.gradle.kts
- Triple/gradle.properties
- Triple/gradle/libs.versions.toml
- Triple/settings.gradle.kts

---

# SOURCE FILES

## FILE: Triple/.github/workflows/build.yml
```yaml
name: Build Debug APK

on:
  push:
    branches: [ main, master ]
  pull_request:
    branches: [ main, master ]
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest

    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Set up JDK 17 (Eclipse Temurin)
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'

      - name: Set up Gradle 8.9
        uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: '8.9'

      - name: Build Debug APK
        run: gradle assembleDebug --no-daemon

      - name: Upload Debug APK
        uses: actions/upload-artifact@v4
        with:
          name: triple-debug-apk
          path: app/build/outputs/apk/debug/*.apk
          if-no-files-found: error
```

## FILE: Triple/app/build.gradle.kts
```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.triple.browser"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.triple.browser"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.browser)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
```

## FILE: Triple/app/proguard-rules.pro
```text
# Triple ProGuard / R8 rules
# WebView JavaScript interfaces (none currently registered) and AndroidX rules
# are supplied automatically by consumer ProGuard configs.
-keepattributes *Annotation*
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
```

## FILE: Triple/app/src/main/AndroidManifest.xml
```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.CAMERA" />
    <uses-permission android:name="android.permission.RECORD_AUDIO" />
    <uses-permission android:name="android.permission.MODIFY_AUDIO_SETTINGS" />

    <uses-feature
        android:name="android.hardware.camera"
        android:required="false" />
    <uses-feature
        android:name="android.hardware.microphone"
        android:required="false" />

    <queries>
        <intent>
            <action android:name="android.intent.action.VIEW" />
            <category android:name="android.intent.category.BROWSABLE" />
            <data android:scheme="https" />
        </intent>
        <intent>
            <action android:name="android.support.customtabs.action.CustomTabsService" />
        </intent>
    </queries>

    <application
        android:allowBackup="false"
        android:dataExtractionRules="@xml/data_extraction_rules"
        android:fullBackupContent="@xml/backup_rules"
        android:hardwareAccelerated="true"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:supportsRtl="true"
        android:theme="@android:style/Theme.Material.Light.NoActionBar"
        android:usesCleartextTraffic="false">

        <activity
            android:name=".MainActivity"
            android:configChanges="orientation|screenSize|smallestScreenSize|screenLayout|keyboardHidden|keyboard|uiMode|density|layoutDirection|locale"
            android:exported="true"
            android:launchMode="singleTask"
            android:windowSoftInputMode="adjustResize">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

    </application>

</manifest>
```

## FILE: Triple/app/src/main/java/com/triple/browser/MainActivity.kt
```kotlin
package com.triple.browser

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var settingsRepository: SettingsRepository
    private lateinit var webViewController: WebViewController
    private val snackbarHostState = SnackbarHostState()

    // File upload state guarded against duplicate launches and safe cancellation.
    private var pendingFileCallback: ValueCallback<Array<Uri>>? = null
    private var fileChooserInFlight: Boolean = false

    // Origin-verified WebView media permission request state.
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
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )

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
            }
        )

        // Load persisted preferences before creating WebViews so each tab
        // initializes once with its saved URL and desktop-site setting.
        lifecycleScope.launch {
            val initialSettings = settingsRepository.settingsFlow.first()
            webViewController.initialize(initialSettings)

            settingsRepository.settingsFlow.collect { updatedSettings ->
                webViewController.applySettings(updatedSettings)
            }
        }

        setContent {
            val settings by settingsRepository.settingsFlow.collectAsStateWithLifecycle(
                initialValue = AppSettings()
            )
            val activeTab by webViewController.activeTab.collectAsStateWithLifecycle()
            val tabStates by webViewController.tabStates.collectAsStateWithLifecycle()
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
                        webViewController.clearTabDataWithCookies(tabId)
                    },
                    onClearAllBrowsingData = {
                        webViewController.clearAllBrowsingData()
                    },
                    onDismissAuthBanner = { tabId ->
                        webViewController.dismissAuthBanner(tabId)
                    },
                    onShowMessage = { message -> showSnackbar(message) }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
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
        if (isFinishing && ::webViewController.isInitialized) {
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
```

## FILE: Triple/app/src/main/java/com/triple/browser/data/AppSettings.kt
```kotlin
package com.triple.browser.data

enum class ThemeMode(val storageKey: String, val label: String) {
    SYSTEM("system", "System Default"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromStorageKey(key: String?): ThemeMode {
            return entries.firstOrNull { it.storageKey == key } ?: SYSTEM
        }
    }
}

enum class TabLoadStatus {
    IDLE,
    LOADING,
    LOADED,
    ERROR
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val urls: Map<TabId, String> = TabId.ordered.associateWith { it.defaultUrl },
    val desktopModes: Map<TabId, Boolean> = TabId.ordered.associateWith { false }
) {
    fun urlFor(tabId: TabId): String = urls[tabId] ?: tabId.defaultUrl

    fun isDesktopMode(tabId: TabId): Boolean = desktopModes[tabId] ?: false
}

data class TabRuntimeState(
    val tabId: TabId,
    val pageTitle: String = "",
    val currentUrl: String = tabId.defaultUrl,
    val progress: Int = 0,
    val loadStatus: TabLoadStatus = TabLoadStatus.IDLE,
    val initialLoadSucceeded: Boolean = false,
    val canGoBack: Boolean = false,
    val errorMessage: String? = null,
    val authBlockedUrl: String? = null
) {
    val displayTitle: String
        get() = pageTitle.trim().takeIf {
            it.isNotEmpty() && !it.equals("about:blank", ignoreCase = true)
        } ?: tabId.displayName
}
```

## FILE: Triple/app/src/main/java/com/triple/browser/data/AppTab.kt
```kotlin
package com.triple.browser.data

import androidx.annotation.DrawableRes
import com.triple.browser.R

enum class TabId(
    val index: Int,
    val displayName: String,
    val defaultUrl: String,
    @DrawableRes val iconRes: Int,
    val isDefault: Boolean = false
) {
    GEMINI(
        index = 0,
        displayName = "Gemini",
        defaultUrl = "https://gemini.google.com/app",
        iconRes = R.drawable.ic_gemini,
        isDefault = true
    ),
    AI_STUDIO(
        index = 1,
        displayName = "AI Studio",
        defaultUrl = "https://aistudio.google.com",
        iconRes = R.drawable.ic_ai_studio
    ),
    ANTIGRAVITY(
        index = 2,
        displayName = "Antigravity",
        defaultUrl = "https://antigravity.google.com/remote",
        iconRes = R.drawable.ic_antigravity
    );

    companion object {
        val defaultTab: TabId = GEMINI
        val ordered: List<TabId> = entries.sortedBy { it.index }
    }
}
```

## FILE: Triple/app/src/main/java/com/triple/browser/data/SettingsRepository.kt
```kotlin
package com.triple.browser.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.triple.browser.util.UrlValidationResult
import com.triple.browser.util.UrlValidator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "triple_preferences"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val URL_GEMINI = stringPreferencesKey("url_gemini")
        val URL_AI_STUDIO = stringPreferencesKey("url_ai_studio")
        val URL_ANTIGRAVITY = stringPreferencesKey("url_antigravity")
        val DESKTOP_GEMINI = booleanPreferencesKey("desktop_gemini")
        val DESKTOP_AI_STUDIO = booleanPreferencesKey("desktop_ai_studio")
        val DESKTOP_ANTIGRAVITY = booleanPreferencesKey("desktop_antigravity")

        fun urlKey(tabId: TabId): Preferences.Key<String> = when (tabId) {
            TabId.GEMINI -> URL_GEMINI
            TabId.AI_STUDIO -> URL_AI_STUDIO
            TabId.ANTIGRAVITY -> URL_ANTIGRAVITY
        }

        fun desktopKey(tabId: TabId): Preferences.Key<Boolean> = when (tabId) {
            TabId.GEMINI -> DESKTOP_GEMINI
            TabId.AI_STUDIO -> DESKTOP_AI_STUDIO
            TabId.ANTIGRAVITY -> DESKTOP_ANTIGRAVITY
        }
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val themeMode = ThemeMode.fromStorageKey(prefs[Keys.THEME_MODE])
            val urls = TabId.ordered.associateWith { tabId ->
                val stored = prefs[Keys.urlKey(tabId)]
                when (val validated = UrlValidator.validateHttpsUrl(stored.orEmpty())) {
                    is UrlValidationResult.Valid -> validated.normalizedUrl
                    is UrlValidationResult.Invalid -> tabId.defaultUrl
                }
            }
            val desktopModes = TabId.ordered.associateWith { tabId ->
                prefs[Keys.desktopKey(tabId)] ?: false
            }
            AppSettings(
                themeMode = themeMode,
                urls = urls,
                desktopModes = desktopModes
            )
        }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = themeMode.storageKey
        }
    }

    suspend fun setTabUrl(tabId: TabId, rawUrl: String): UrlValidationResult {
        val result = UrlValidator.validateHttpsUrl(rawUrl)
        if (result is UrlValidationResult.Valid) {
            context.settingsDataStore.edit { prefs ->
                prefs[Keys.urlKey(tabId)] = result.normalizedUrl
            }
        }
        return result
    }

    suspend fun setDesktopMode(tabId: TabId, enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.desktopKey(tabId)] = enabled
        }
    }

    suspend fun resetUrlsToDefaults() {
        context.settingsDataStore.edit { prefs ->
            TabId.ordered.forEach { tabId ->
                prefs[Keys.urlKey(tabId)] = tabId.defaultUrl
            }
        }
    }
}
```

## FILE: Triple/app/src/main/java/com/triple/browser/ui/components/AuthFallbackBanner.kt
```kotlin
package com.triple.browser.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.triple.browser.R

@Composable
fun AuthFallbackBanner(
    onOpenInChrome: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_shield_warning),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = "Sign-in blocked here. Open this tab in Chrome",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss sign-in notice",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 12.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onOpenInChrome,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text("Open in Chrome")
                }
            }
        }
    }
}
```

## FILE: Triple/app/src/main/java/com/triple/browser/ui/components/ErrorOverlay.kt
```kotlin
package com.triple.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.triple.browser.R

@Composable
fun ErrorOverlay(
    tabName: String,
    errorMessage: String,
    onRetry: () -> Unit,
    onOpenInBrowser: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_error_outline),
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Couldn't load $tabName",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(onClick = onRetry) {
                    Text("Retry")
                }
                OutlinedButton(onClick = onOpenInBrowser) {
                    Text("Open in Chrome")
                }
            }
        }
    }
}
```

## FILE: Triple/app/src/main/java/com/triple/browser/ui/components/JsDialogHost.kt
```kotlin
package com.triple.browser.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.triple.browser.webview.JsDialogRequest

@Composable
fun JsDialogHost(
    request: JsDialogRequest?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (request == null) return

    when (request) {
        is JsDialogRequest.Alert -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(request.tabId.displayName) },
                text = { Text(request.message) },
                confirmButton = {
                    TextButton(onClick = { onConfirm("") }) {
                        Text("OK")
                    }
                }
            )
        }

        is JsDialogRequest.Confirm -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(request.tabId.displayName) },
                text = { Text(request.message) },
                confirmButton = {
                    TextButton(onClick = { onConfirm("") }) {
                        Text("OK")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                }
            )
        }

        is JsDialogRequest.Prompt -> {
            var inputValue by remember(request) { mutableStateOf(request.defaultValue) }
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(request.tabId.displayName) },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(request.message)
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = inputValue,
                            onValueChange = { inputValue = it },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { onConfirm(inputValue) }) {
                        Text("OK")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

@Composable
fun ClearTabDataDialog(
    tabName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Clear $tabName data?") },
        text = {
            Text(
                text = "This clears cached files, form data, and history for $tabName and removes " +
                    "cookies from Android's WebView CookieManager. Because CookieManager is shared " +
                    "process-wide across Gemini, AI Studio, and Antigravity, clearing cookies may " +
                    "sign out your Google accounts in all three tabs.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = "Clear data",
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ClearAllDataDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Clear all browsing data?") },
        text = {
            Text(
                text = "This clears cache, form data, history, WebStorage, and all shared " +
                    "CookieManager cookies across Gemini, AI Studio, and Antigravity. " +
                    "You will likely be signed out of Google accounts in all three tabs.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = "Clear all",
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
```

## FILE: Triple/app/src/main/java/com/triple/browser/ui/components/TripleDrawer.kt
```kotlin
package com.triple.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.triple.browser.data.TabId
import com.triple.browser.data.TabLoadStatus
import com.triple.browser.data.TabRuntimeState
import com.triple.browser.ui.theme.StatusErrorRed
import com.triple.browser.ui.theme.StatusLoadedGreen
import com.triple.browser.ui.theme.StatusLoadingAmber

@Composable
fun TripleDrawerContent(
    activeTab: TabId,
    tabStates: Map<TabId, TabRuntimeState>,
    onSelectTab: (TabId) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    ModalDrawerSheet(
        modifier = modifier.width(296.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(vertical = 12.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
            ) {
                Text(
                    text = "Triple",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Gemini \u2022 AI Studio \u2022 Antigravity",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            TabId.ordered.forEach { tabId ->
                val state = tabStates[tabId]
                val selected = tabId == activeTab
                val (dotColor, statusLabel) = statusIndicator(state)

                NavigationDrawerItem(
                    label = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = tabId.displayName,
                                maxLines = 1
                            )
                        }
                    },
                    selected = selected,
                    onClick = { onSelectTab(tabId) },
                    icon = {
                        Icon(
                            painter = painterResource(tabId.iconRes),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    badge = {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                                .semantics {
                                    contentDescription = statusLabel
                                }
                        )
                    },
                    colors = NavigationDrawerItemDefaults.colors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        unselectedContainerColor = Color.Transparent
                    ),
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            NavigationDrawerItem(
                label = { Text("Settings") },
                selected = false,
                onClick = onOpenSettings,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null
                    )
                },
                colors = NavigationDrawerItemDefaults.colors(
                    unselectedContainerColor = Color.Transparent
                ),
                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
            )
        }
    }
}

@Composable
private fun statusIndicator(state: TabRuntimeState?): Pair<Color, String> {
    if (state == null) {
        return MaterialTheme.colorScheme.outlineVariant to "Not loaded"
    }
    return when {
        state.loadStatus == TabLoadStatus.ERROR ->
            StatusErrorRed to "Load failed"
        state.initialLoadSucceeded ->
            StatusLoadedGreen to "Loaded"
        state.loadStatus == TabLoadStatus.LOADING ->
            StatusLoadingAmber to "Loading"
        else ->
            MaterialTheme.colorScheme.outlineVariant to "Pending"
    }
}
```

## FILE: Triple/app/src/main/java/com/triple/browser/ui/components/TripleTopBar.kt
```kotlin
package com.triple.browser.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.triple.browser.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripleTopBar(
    title: String,
    progress: Int,
    isLoading: Boolean,
    isDesktopMode: Boolean,
    onOpenDrawer: () -> Unit,
    onRefresh: () -> Unit,
    onOpenInExternalBrowser: () -> Unit,
    onRequestClearTabData: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        TopAppBar(
            title = {
                Text(
                    text = title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium
                )
            },
            navigationIcon = {
                IconButton(onClick = onOpenDrawer) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = "Open navigation menu"
                    )
                }
            },
            actions = {
                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Reload current tab"
                    )
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "More options"
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Open in external browser") },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_open_in_browser),
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onOpenInExternalBrowser()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Clear current tab data") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onRequestClearTabData()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (isDesktopMode) "Desktop site (On)" else "Desktop site"
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_desktop),
                                    contentDescription = null
                                )
                            },
                            trailingIcon = if (isDesktopMode) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Enabled",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            } else {
                                null
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleDesktopMode()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Reload current tab") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onRefresh()
                            }
                        )
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                titleContentColor = MaterialTheme.colorScheme.onSurface,
                navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        )

        if (isLoading && progress in 0..99) {
            LinearProgressIndicator(
                progress = { (progress.coerceIn(0, 100)) / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        }
    }
}
```

## FILE: Triple/app/src/main/java/com/triple/browser/ui/screens/MainScreen.kt
```kotlin
package com.triple.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.triple.browser.data.AppSettings
import com.triple.browser.data.TabId
import com.triple.browser.data.TabLoadStatus
import com.triple.browser.data.TabRuntimeState
import com.triple.browser.data.ThemeMode
import com.triple.browser.ui.components.AuthFallbackBanner
import com.triple.browser.ui.components.ClearTabDataDialog
import com.triple.browser.ui.components.ErrorOverlay
import com.triple.browser.ui.components.JsDialogHost
import com.triple.browser.ui.components.TripleDrawerContent
import com.triple.browser.ui.components.TripleTopBar
import com.triple.browser.util.ExternalBrowserHelper
import com.triple.browser.util.UrlValidationResult
import com.triple.browser.webview.JsDialogRequest
import com.triple.browser.webview.WebViewController
import kotlinx.coroutines.launch

@Composable
fun MainScreen(
    settings: AppSettings,
    activeTab: TabId,
    tabStates: Map<TabId, TabRuntimeState>,
    pendingJsDialog: JsDialogRequest?,
    snackbarHostState: SnackbarHostState,
    webViewController: WebViewController,
    onSelectTab: (TabId) -> Unit,
    onReloadActiveTab: () -> Unit,
    onRetryTab: (TabId) -> Unit,
    onToggleDesktopMode: (TabId, Boolean) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onSaveTabUrl: suspend (TabId, String) -> UrlValidationResult,
    onResetUrls: suspend () -> Unit,
    onClearTabCacheOnly: (TabId) -> Unit,
    onClearTabDataWithCookies: (TabId) -> Unit,
    onClearAllBrowsingData: () -> Unit,
    onDismissAuthBanner: (TabId) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    var showSettings by remember { mutableStateOf(false) }
    var showClearTabDialog by remember { mutableStateOf(false) }

    val activeState = tabStates[activeTab] ?: TabRuntimeState(tabId = activeTab)
    val isDesktopMode = settings.isDesktopMode(activeTab)
    val canGoBack = activeState.canGoBack

    // Strict back navigation priority:
    // 1. Close navigation drawer if open.
    // 2. Close Settings overlay if open.
    // 3. Navigate back inside the active WebView if it has history.
    // 4. Switch to Gemini if on another tab.
    // 5. Otherwise disable BackHandler so the system handles app exit.
    val shouldInterceptBack = drawerState.isOpen ||
        showSettings ||
        canGoBack ||
        activeTab != TabId.defaultTab

    BackHandler(enabled = shouldInterceptBack) {
        when {
            drawerState.isOpen -> {
                scope.launch { drawerState.close() }
            }
            showSettings -> {
                showSettings = false
            }
            webViewController.canActiveTabGoBack() -> {
                webViewController.goBackActiveTab()
            }
            activeTab != TabId.defaultTab -> {
                onSelectTab(TabId.defaultTab)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = !showSettings,
            drawerContent = {
                TripleDrawerContent(
                    activeTab = activeTab,
                    tabStates = tabStates,
                    onSelectTab = { tabId ->
                        onSelectTab(tabId)
                        scope.launch { drawerState.close() }
                    },
                    onOpenSettings = {
                        scope.launch {
                            drawerState.close()
                            showSettings = true
                        }
                    }
                )
            }
        ) {
            Scaffold(
                topBar = {
                    TripleTopBar(
                        title = activeState.displayTitle,
                        progress = activeState.progress,
                        isLoading = activeState.loadStatus == TabLoadStatus.LOADING,
                        isDesktopMode = isDesktopMode,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onRefresh = onReloadActiveTab,
                        onOpenInExternalBrowser = {
                            val currentUrl = webViewController.activeTabUrl()
                            if (!ExternalBrowserHelper.openInExternalBrowser(context, currentUrl)) {
                                onShowMessage("No browser app found to open this URL")
                            }
                        },
                        onRequestClearTabData = { showClearTabDialog = true },
                        onToggleDesktopMode = {
                            onToggleDesktopMode(activeTab, !isDesktopMode)
                        }
                    )
                },
                snackbarHost = {
                    if (!showSettings) {
                        SnackbarHost(hostState = snackbarHostState)
                    }
                }
            ) { innerPadding ->
                // System bar insets are applied once via Scaffold's innerPadding,
                // consumed here, and imePadding() is applied once at this single
                // layout boundary so web chat inputs remain visible without double gaps.
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                        .imePadding()
                ) {
                    val blockedUrl = activeState.authBlockedUrl
                    if (blockedUrl != null) {
                        AuthFallbackBanner(
                            onOpenInChrome = {
                                if (!ExternalBrowserHelper.openInCustomTab(context, blockedUrl)) {
                                    onShowMessage("No browser app available to open this tab")
                                }
                            },
                            onDismiss = { onDismissAuthBanner(activeTab) }
                        )
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        // Single persistent FrameLayout holding all three WebViews.
                        // Never remove or swap this composable when changing tabs or
                        // opening Settings so full WebView state stays alive in memory.
                        AndroidView(
                            factory = { webViewController.container },
                            modifier = Modifier.fillMaxSize()
                        )

                        val errorMessage = activeState.errorMessage
                        if (errorMessage != null) {
                            ErrorOverlay(
                                tabName = activeTab.displayName,
                                errorMessage = errorMessage,
                                onRetry = { onRetryTab(activeTab) },
                                onOpenInBrowser = {
                                    val url = webViewController.activeTabUrl()
                                    if (!ExternalBrowserHelper.openInCustomTab(context, url)) {
                                        onShowMessage("No browser app available to open this URL")
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        // Settings renders as a sibling overlay above the browser tree so the
        // AndroidView container underneath is never disposed.
        if (showSettings) {
            SettingsScreen(
                settings = settings,
                snackbarHostState = snackbarHostState,
                onNavigateBack = { showSettings = false },
                onThemeModeChange = onThemeModeChange,
                onToggleDesktopMode = onToggleDesktopMode,
                onSaveTabUrl = onSaveTabUrl,
                onResetUrls = onResetUrls,
                onClearTabCacheOnly = onClearTabCacheOnly,
                onClearAllBrowsingData = onClearAllBrowsingData,
                onShowMessage = onShowMessage
            )
        }
    }

    JsDialogHost(
        request = pendingJsDialog,
        onConfirm = { input -> webViewController.confirmJsDialog(input) },
        onDismiss = { webViewController.dismissJsDialog() }
    )

    if (showClearTabDialog) {
        ClearTabDataDialog(
            tabName = activeTab.displayName,
            onConfirm = {
                showClearTabDialog = false
                onClearTabDataWithCookies(activeTab)
            },
            onDismiss = { showClearTabDialog = false }
        )
    }
}
```

## FILE: Triple/app/src/main/java/com/triple/browser/ui/screens/SettingsScreen.kt
```kotlin
package com.triple.browser.ui.screens

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.triple.browser.BuildConfig
import com.triple.browser.R
import com.triple.browser.data.AppSettings
import com.triple.browser.data.TabId
import com.triple.browser.data.ThemeMode
import com.triple.browser.ui.components.ClearAllDataDialog
import com.triple.browser.util.UrlValidationResult
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onToggleDesktopMode: (TabId, Boolean) -> Unit,
    onSaveTabUrl: suspend (TabId, String) -> UrlValidationResult,
    onResetUrls: suspend () -> Unit,
    onClearTabCacheOnly: (TabId) -> Unit,
    onClearAllBrowsingData: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    var showClearAllDialog by remember { mutableStateOf(false) }

    val draftUrls = remember {
        mutableStateMapOf<TabId, String>().apply {
            TabId.ordered.forEach { put(it, settings.urlFor(it)) }
        }
    }
    val urlErrors = remember { mutableStateMapOf<TabId, String?>() }

    LaunchedEffect(settings.urls) {
        TabId.ordered.forEach { tabId ->
            if (urlErrors[tabId] == null) {
                draftUrls[tabId] = settings.urlFor(tabId)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // --- Web App URLs ---
            SettingsSectionCard(
                title = "Web App URLs",
                iconRes = R.drawable.ic_link
            ) {
                Text(
                    text = "Only valid https:// URLs are allowed. Saving a changed URL reloads that tab.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))

                TabId.ordered.forEachIndexed { index, tabId ->
                    val currentDraft = draftUrls[tabId] ?: settings.urlFor(tabId)
                    val errorText = urlErrors[tabId]
                    val isDirty = currentDraft.trim() != settings.urlFor(tabId)

                    Column(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = currentDraft,
                            onValueChange = { updated ->
                                draftUrls[tabId] = updated
                                if (urlErrors[tabId] != null) {
                                    urlErrors[tabId] = null
                                }
                            },
                            label = { Text(tabId.displayName) },
                            placeholder = { Text(tabId.defaultUrl) },
                            isError = errorText != null,
                            supportingText = errorText?.let { msg -> { Text(msg) } },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                enabled = isDirty || errorText != null,
                                onClick = {
                                    scope.launch {
                                        when (val res = onSaveTabUrl(tabId, currentDraft)) {
                                            is UrlValidationResult.Valid -> {
                                                draftUrls[tabId] = res.normalizedUrl
                                                urlErrors[tabId] = null
                                                onShowMessage("${tabId.displayName} URL saved")
                                            }
                                            is UrlValidationResult.Invalid -> {
                                                urlErrors[tabId] = res.reason
                                            }
                                        }
                                    }
                                }
                            ) {
                                Text("Save ${tabId.displayName}")
                            }
                        }
                    }

                    if (index < TabId.ordered.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            onResetUrls()
                            TabId.ordered.forEach { tabId ->
                                draftUrls[tabId] = tabId.defaultUrl
                                urlErrors[tabId] = null
                            }
                            onShowMessage("URLs reset to defaults")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Reset to defaults")
                }
            }

            // --- Appearance / Theme ---
            SettingsSectionCard(
                title = "Theme",
                iconRes = R.drawable.ic_palette
            ) {
                ThemeMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onThemeModeChange(mode) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = settings.themeMode == mode,
                            onClick = { onThemeModeChange(mode) }
                        )
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                val dynamicNote = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    "Material You dynamic colors are active on this device (Android 12+)."
                } else {
                    "Using Triple's static Gemini-inspired palette (dynamic colors require Android 12+)."
                }
                Text(
                    text = dynamicNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // --- Per-tab Desktop Site ---
            SettingsSectionCard(
                title = "Desktop site",
                iconRes = R.drawable.ic_desktop
            ) {
                Text(
                    text = "Uses a desktop Chrome-compatible User-Agent derived from WebView and enables wide viewport scaling.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))

                TabId.ordered.forEachIndexed { index, tabId ->
                    val enabled = settings.isDesktopMode(tabId)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleDesktopMode(tabId, !enabled) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                painter = painterResource(tabId.iconRes),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = tabId.displayName,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = { onToggleDesktopMode(tabId, it) }
                        )
                    }
                    if (index < TabId.ordered.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }

            // --- Storage & Browsing Data ---
            SettingsSectionCard(
                title = "Storage & browsing data",
                iconRes = R.drawable.ic_delete_sweep
            ) {
                Text(
                    text = "Clearing an individual tab's cache removes its cached files, form data, " +
                        "and navigation history while keeping session cookies. Android's WebView " +
                        "CookieManager is shared process-wide across all three tabs — clearing all " +
                        "browsing data removes WebStorage and shared cookies, which will likely sign " +
                        "you out of Google accounts in every tab.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))

                TabId.ordered.forEach { tabId ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${tabId.displayName} cache",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        OutlinedButton(onClick = { onClearTabCacheOnly(tabId) }) {
                            Text("Clear cache")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = { showClearAllDialog = true },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Clear all browsing data & cookies")
                }
            }

            // --- Sign-in Limitation Notice ---
            SettingsSectionCard(
                title = "Google sign-in limitation",
                iconRes = R.drawable.ic_shield_warning
            ) {
                Text(
                    text = "Google blocks OAuth sign-in inside embedded Android WebViews " +
                        "(disallowed_useragent). When Triple detects a blocked sign-in screen, " +
                        "it displays a banner allowing you to open that tab in a Chrome Custom Tab. " +
                        "Chrome Custom Tabs maintain their own browser cookie jar and do NOT share " +
                        "cookies with the embedded WebView — opening a tab in Chrome lets you use " +
                        "the site in the browser rather than signing you in inside Triple.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // --- About ---
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column {
                            Text(
                                text = "Triple",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Version ${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showClearAllDialog) {
        ClearAllDataDialog(
            onConfirm = {
                showClearAllDialog = false
                onClearAllBrowsingData()
            },
            onDismiss = { showClearAllDialog = false }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    iconRes: Int,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            content()
        }
    }
}
```

## FILE: Triple/app/src/main/java/com/triple/browser/ui/theme/Color.kt
```kotlin
package com.triple.browser.ui.theme

import androidx.compose.ui.graphics.Color

// Gemini-inspired static Material 3 fallback palettes (used on Android < 12)
val TriplePrimaryLight = Color(0xFF1A56DB)
val TripleOnPrimaryLight = Color(0xFFFFFFFF)
val TriplePrimaryContainerLight = Color(0xFFDAE2FF)
val TripleOnPrimaryContainerLight = Color(0xFF001849)

val TripleSecondaryLight = Color(0xFF5B5F97)
val TripleOnSecondaryLight = Color(0xFFFFFFFF)
val TripleSecondaryContainerLight = Color(0xFFE3E0FF)
val TripleOnSecondaryContainerLight = Color(0xFF17184A)

val TripleTertiaryLight = Color(0xFF8C3B7E)
val TripleOnTertiaryLight = Color(0xFFFFFFFF)
val TripleTertiaryContainerLight = Color(0xFFFFD7F2)
val TripleOnTertiaryContainerLight = Color(0xFF390032)

val TripleErrorLight = Color(0xFFBA1A1A)
val TripleOnErrorLight = Color(0xFFFFFFFF)
val TripleErrorContainerLight = Color(0xFFFFDAD6)
val TripleOnErrorContainerLight = Color(0xFF410002)

val TripleBackgroundLight = Color(0xFFF8FAFF)
val TripleOnBackgroundLight = Color(0xFF181C24)
val TripleSurfaceLight = Color(0xFFF8FAFF)
val TripleOnSurfaceLight = Color(0xFF181C24)
val TripleSurfaceVariantLight = Color(0xFFE1E5F0)
val TripleOnSurfaceVariantLight = Color(0xFF444A58)
val TripleSurfaceContainerLowestLight = Color(0xFFFFFFFF)
val TripleSurfaceContainerLowLight = Color(0xFFF1F4FC)
val TripleSurfaceContainerLight = Color(0xFFEBEEF7)
val TripleSurfaceContainerHighLight = Color(0xFFE5E9F2)
val TripleSurfaceContainerHighestLight = Color(0xFFDFE3EC)
val TripleOutlineLight = Color(0xFF747987)
val TripleOutlineVariantLight = Color(0xFFC4C8D4)

val TriplePrimaryDark = Color(0xFFB2C5FF)
val TripleOnPrimaryDark = Color(0xFF002B74)
val TriplePrimaryContainerDark = Color(0xFF0040A3)
val TripleOnPrimaryContainerDark = Color(0xFFDAE2FF)

val TripleSecondaryDark = Color(0xFFC5C2FF)
val TripleOnSecondaryDark = Color(0xFF2C2F66)
val TripleSecondaryContainerDark = Color(0xFF43477E)
val TripleOnSecondaryContainerDark = Color(0xFFE3E0FF)

val TripleTertiaryDark = Color(0xFFFFACE9)
val TripleOnTertiaryDark = Color(0xFF560A4D)
val TripleTertiaryContainerDark = Color(0xFF712264)
val TripleOnTertiaryContainerDark = Color(0xFFFFD7F2)

val TripleErrorDark = Color(0xFFFFB4AB)
val TripleOnErrorDark = Color(0xFF690005)
val TripleErrorContainerDark = Color(0xFF93000A)
val TripleOnErrorContainerDark = Color(0xFFFFDAD6)

val TripleBackgroundDark = Color(0xFF10131A)
val TripleOnBackgroundDark = Color(0xFFE1E4EE)
val TripleSurfaceDark = Color(0xFF10131A)
val TripleOnSurfaceDark = Color(0xFFE1E4EE)
val TripleSurfaceVariantDark = Color(0xFF444A58)
val TripleOnSurfaceVariantDark = Color(0xFFC4C8D4)
val TripleSurfaceContainerLowestDark = Color(0xFF0B0E14)
val TripleSurfaceContainerLowDark = Color(0xFF181C24)
val TripleSurfaceContainerDark = Color(0xFF1C2029)
val TripleSurfaceContainerHighDark = Color(0xFF272B35)
val TripleSurfaceContainerHighestDark = Color(0xFF323640)
val TripleOutlineDark = Color(0xFF8E92A0)
val TripleOutlineVariantDark = Color(0xFF444A58)

val StatusLoadedGreen = Color(0xFF22C55E)
val StatusErrorRed = Color(0xFFEF4444)
val StatusLoadingAmber = Color(0xFFF59E0B)
```

## FILE: Triple/app/src/main/java/com/triple/browser/ui/theme/Theme.kt
```kotlin
package com.triple.browser.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.triple.browser.data.ThemeMode

private val LightColorScheme = lightColorScheme(
    primary = TriplePrimaryLight,
    onPrimary = TripleOnPrimaryLight,
    primaryContainer = TriplePrimaryContainerLight,
    onPrimaryContainer = TripleOnPrimaryContainerLight,
    secondary = TripleSecondaryLight,
    onSecondary = TripleOnSecondaryLight,
    secondaryContainer = TripleSecondaryContainerLight,
    onSecondaryContainer = TripleOnSecondaryContainerLight,
    tertiary = TripleTertiaryLight,
    onTertiary = TripleOnTertiaryLight,
    tertiaryContainer = TripleTertiaryContainerLight,
    onTertiaryContainer = TripleOnTertiaryContainerLight,
    error = TripleErrorLight,
    onError = TripleOnErrorLight,
    errorContainer = TripleErrorContainerLight,
    onErrorContainer = TripleOnErrorContainerLight,
    background = TripleBackgroundLight,
    onBackground = TripleOnBackgroundLight,
    surface = TripleSurfaceLight,
    onSurface = TripleOnSurfaceLight,
    surfaceVariant = TripleSurfaceVariantLight,
    onSurfaceVariant = TripleOnSurfaceVariantLight,
    surfaceContainerLowest = TripleSurfaceContainerLowestLight,
    surfaceContainerLow = TripleSurfaceContainerLowLight,
    surfaceContainer = TripleSurfaceContainerLight,
    surfaceContainerHigh = TripleSurfaceContainerHighLight,
    surfaceContainerHighest = TripleSurfaceContainerHighestLight,
    outline = TripleOutlineLight,
    outlineVariant = TripleOutlineVariantLight
)

private val DarkColorScheme = darkColorScheme(
    primary = TriplePrimaryDark,
    onPrimary = TripleOnPrimaryDark,
    primaryContainer = TriplePrimaryContainerDark,
    onPrimaryContainer = TripleOnPrimaryContainerDark,
    secondary = TripleSecondaryDark,
    onSecondary = TripleOnSecondaryDark,
    secondaryContainer = TripleSecondaryContainerDark,
    onSecondaryContainer = TripleOnSecondaryContainerDark,
    tertiary = TripleTertiaryDark,
    onTertiary = TripleOnTertiaryDark,
    tertiaryContainer = TripleTertiaryContainerDark,
    onTertiaryContainer = TripleOnTertiaryContainerDark,
    error = TripleErrorDark,
    onError = TripleOnErrorDark,
    errorContainer = TripleErrorContainerDark,
    onErrorContainer = TripleOnErrorContainerDark,
    background = TripleBackgroundDark,
    onBackground = TripleOnBackgroundDark,
    surface = TripleSurfaceDark,
    onSurface = TripleOnSurfaceDark,
    surfaceVariant = TripleSurfaceVariantDark,
    onSurfaceVariant = TripleOnSurfaceVariantDark,
    surfaceContainerLowest = TripleSurfaceContainerLowestDark,
    surfaceContainerLow = TripleSurfaceContainerLowDark,
    surfaceContainer = TripleSurfaceContainerDark,
    surfaceContainerHigh = TripleSurfaceContainerHighDark,
    surfaceContainerHighest = TripleSurfaceContainerHighestDark,
    outline = TripleOutlineDark,
    outlineVariant = TripleOutlineVariantDark
)

@Composable
fun resolveDarkTheme(themeMode: ThemeMode): Boolean {
    return when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
}

@Composable
fun TripleTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = resolveDarkTheme(themeMode)
    val context = LocalContext.current

    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = TripleTypography,
        content = content
    )
}
```

## FILE: Triple/app/src/main/java/com/triple/browser/ui/theme/Type.kt
```kotlin
package com.triple.browser.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val TripleTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.15.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.15.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp
    )
)
```

## FILE: Triple/app/src/main/java/com/triple/browser/util/DownloadHelper.kt
```kotlin
package com.triple.browser.util

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.URLUtil
import java.util.Locale

object DownloadHelper {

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
        if (scheme == "blob" || scheme == "data") {
            return Result.failure(
                UnsupportedOperationException(
                    "In-page blob/data downloads cannot be queued with DownloadManager. Try opening this tab in Chrome."
                )
            )
        }
        if (scheme != "http" && scheme != "https") {
            return Result.failure(
                UnsupportedOperationException("Unsupported download scheme: ${scheme ?: "unknown"}")
            )
        }

        return try {
            val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .ifBlank { "download" }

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
                // Passes cookies from WebView's shared process-wide CookieManager so
                // authenticated downloads can succeed when the server accepts them.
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
}
```

## FILE: Triple/app/src/main/java/com/triple/browser/util/ExternalBrowserHelper.kt
```kotlin
package com.triple.browser.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent

object ExternalBrowserHelper {

    /**
     * Opens [url] in a Chrome Custom Tab, falling back to the default external browser.
     *
     * Important limitation: Chrome Custom Tabs maintain their own browser profile and
     * cookie jar and do NOT share cookies with Android's embedded WebView CookieManager.
     * Launching a URL here opens the page in the browser rather than signing the user in
     * inside Triple's WebView.
     */
    fun openInCustomTab(context: Context, url: String): Boolean {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        if (!UrlValidator.isHttpOrHttps(uri)) {
            return openExternalUri(context, uri)
        }

        val launchedCustomTab = runCatching {
            val customTabsIntent = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
            customTabsIntent.launchUrl(context, uri)
        }.isSuccess

        return if (launchedCustomTab) {
            true
        } else {
            openInExternalBrowser(context, url)
        }
    }

    fun openInExternalBrowser(context: Context, url: String): Boolean {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        return openExternalUri(context, uri)
    }

    fun openExternalUri(context: Context, uri: Uri): Boolean {
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
    }
}
```

## FILE: Triple/app/src/main/java/com/triple/browser/util/PermissionHelper.kt
```kotlin
package com.triple.browser.util

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.webkit.PermissionRequest

object PermissionHelper {

    data class ResourceMapping(
        val supportedWebResources: List<String>,
        val requiredAndroidPermissions: List<String>
    )

    /**
     * Maps requested WebView PermissionRequest resources to only the supported
     * media capture resources and their corresponding Android runtime permissions.
     */
    fun mapRequestedResources(requestedResources: Array<String>): ResourceMapping {
        val supported = mutableListOf<String>()
        val androidPermissions = linkedSetOf<String>()

        for (resource in requestedResources) {
            when (resource) {
                PermissionRequest.RESOURCE_VIDEO_CAPTURE -> {
                    supported.add(resource)
                    androidPermissions.add(Manifest.permission.CAMERA)
                }
                PermissionRequest.RESOURCE_AUDIO_CAPTURE -> {
                    supported.add(resource)
                    androidPermissions.add(Manifest.permission.RECORD_AUDIO)
                }
            }
        }

        return ResourceMapping(
            supportedWebResources = supported,
            requiredAndroidPermissions = androidPermissions.toList()
        )
    }

    fun hasPermission(context: Context, permission: String): Boolean {
        return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    }

    fun missingPermissions(context: Context, required: List<String>): List<String> {
        return required.filterNot { hasPermission(context, it) }
    }

    fun resourcesAllowedByPermissions(
        requestedResources: List<String>,
        context: Context
    ): List<String> {
        return requestedResources.filter { resource ->
            when (resource) {
                PermissionRequest.RESOURCE_VIDEO_CAPTURE ->
                    hasPermission(context, Manifest.permission.CAMERA)
                PermissionRequest.RESOURCE_AUDIO_CAPTURE ->
                    hasPermission(context, Manifest.permission.RECORD_AUDIO)
                else -> false
            }
        }
    }

    fun openAppSettings(context: Context): Boolean {
        return runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
    }
}
```

## FILE: Triple/app/src/main/java/com/triple/browser/util/UrlValidator.kt
```kotlin
package com.triple.browser.util

import android.net.Uri
import java.util.Locale

sealed class UrlValidationResult {
    data class Valid(val normalizedUrl: String) : UrlValidationResult()
    data class Invalid(val reason: String) : UrlValidationResult()
}

object UrlValidator {

    private val HOST_PATTERN = Regex(
        pattern = "^[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(\\.[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)*$"
    )

    private val AUTH_ERROR_MARKERS = listOf(
        "disallowed_useragent",
        "signin/rejected",
        "v3/signin/rejected",
        "error=access_denied",
        "oauth/error"
    )

    fun validateHttpsUrl(rawInput: String): UrlValidationResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return UrlValidationResult.Invalid("URL cannot be empty")
        }
        if (trimmed.any { it.isWhitespace() }) {
            return UrlValidationResult.Invalid("URL cannot contain spaces")
        }

        val uri = runCatching { Uri.parse(trimmed) }.getOrNull()
            ?: return UrlValidationResult.Invalid("URL could not be parsed")

        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "https") {
            return UrlValidationResult.Invalid("Only https:// URLs are allowed")
        }

        val host = uri.host?.lowercase(Locale.ROOT)
        if (host.isNullOrBlank() || !HOST_PATTERN.matches(host)) {
            return UrlValidationResult.Invalid("Enter a valid host name (for example gemini.google.com)")
        }

        val port = uri.port
        if (port != -1 && port !in 1..65535) {
            return UrlValidationResult.Invalid("Port number must be between 1 and 65535")
        }

        val normalized = uri.buildUpon()
            .scheme("https")
            .authority(
                if (port == -1) {
                    host
                } else {
                    "$host:$port"
                }
            )
            .build()
            .toString()

        return UrlValidationResult.Valid(normalized)
    }

    fun isHttpOrHttps(uri: Uri?): Boolean {
        val scheme = uri?.scheme?.lowercase(Locale.ROOT) ?: return false
        return scheme == "https" || scheme == "http"
    }

    fun isHttps(uri: Uri?): Boolean {
        val scheme = uri?.scheme?.lowercase(Locale.ROOT) ?: return false
        return scheme == "https"
    }

    /**
     * Checks whether [origin] is HTTPS and its host matches (or is a subdomain of)
     * one of the currently configured app URLs.
     */
    fun isAllowedOrigin(origin: Uri?, configuredUrls: Collection<String>): Boolean {
        if (!isHttps(origin)) return false
        val originHost = origin?.host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return false
        if (originHost.isEmpty()) return false

        return configuredUrls.any { configuredUrl ->
            val allowedHost = runCatching { Uri.parse(configuredUrl).host }
                .getOrNull()
                ?.lowercase(Locale.ROOT)
                ?.trimEnd('.')
                .orEmpty()
            allowedHost.isNotEmpty() &&
                (originHost == allowedHost || originHost.endsWith(".$allowedHost"))
        }
    }

    fun isDisallowedAuthUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lowered = url.lowercase(Locale.ROOT)
        if (AUTH_ERROR_MARKERS.any { lowered.contains(it) }) {
            return true
        }
        return false
    }

    fun isGoogleAuthHost(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host = runCatching { Uri.parse(url).host }
            .getOrNull()
            ?.lowercase(Locale.ROOT)
            ?: return false
        return host == "accounts.google.com" || host == "myaccount.google.com"
    }
}
```

## FILE: Triple/app/src/main/java/com/triple/browser/webview/TripleWebChromeClient.kt
```kotlin
package com.triple.browser.webview

import android.net.Uri
import android.os.Message
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.triple.browser.data.TabId
import com.triple.browser.util.ExternalBrowserHelper
import com.triple.browser.util.UrlValidator

interface WebChromeClientListener {
    fun onProgressChanged(tabId: TabId, progress: Int)
    fun onReceivedTitle(tabId: TabId, title: String)
    fun onJsAlert(tabId: TabId, message: String, result: JsResult)
    fun onJsConfirm(tabId: TabId, message: String, result: JsResult)
    fun onJsPrompt(tabId: TabId, message: String, defaultValue: String, result: JsPromptResult)
    fun onShowFileChooser(
        tabId: TabId,
        filePathCallback: ValueCallback<Array<Uri>>,
        fileChooserParams: WebChromeClient.FileChooserParams
    ): Boolean
    fun onPermissionRequest(tabId: TabId, request: PermissionRequest)
    fun onPermissionRequestCanceled(tabId: TabId, request: PermissionRequest)
    fun onExternalLinkFailed(tabId: TabId, scheme: String?)
}

class TripleWebChromeClient(
    private val tabId: TabId,
    private val listener: WebChromeClientListener
) : WebChromeClient() {

    override fun onProgressChanged(view: WebView?, newProgress: Int) {
        super.onProgressChanged(view, newProgress)
        listener.onProgressChanged(tabId, newProgress.coerceIn(0, 100))
    }

    override fun onReceivedTitle(view: WebView?, title: String?) {
        super.onReceivedTitle(view, title)
        if (!title.isNullOrBlank()) {
            listener.onReceivedTitle(tabId, title)
        }
    }

    override fun onJsAlert(
        view: WebView?,
        url: String?,
        message: String?,
        result: JsResult?
    ): Boolean {
        if (result == null) return false
        listener.onJsAlert(tabId, message.orEmpty(), result)
        return true
    }

    override fun onJsConfirm(
        view: WebView?,
        url: String?,
        message: String?,
        result: JsResult?
    ): Boolean {
        if (result == null) return false
        listener.onJsConfirm(tabId, message.orEmpty(), result)
        return true
    }

    override fun onJsPrompt(
        view: WebView?,
        url: String?,
        message: String?,
        defaultValue: String?,
        result: JsPromptResult?
    ): Boolean {
        if (result == null) return false
        listener.onJsPrompt(tabId, message.orEmpty(), defaultValue.orEmpty(), result)
        return true
    }

    /**
     * Handles target="_blank" and window.open() without spawning unmanaged WebViews.
     * Uses a short-lived transient WebView solely to capture the target URL from
     * [WebView.WebViewTransport], loads it in the current WebView, and immediately
     * destroys the transient instance.
     */
    override fun onCreateWindow(
        view: WebView?,
        isDialog: Boolean,
        isUserGesture: Boolean,
        resultMsg: Message?
    ): Boolean {
        val currentWebView = view ?: return false
        val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false

        val transientWebView = WebView(currentWebView.context)
        var consumed = false

        fun disposeTransient() {
            if (!consumed) {
                consumed = true
                transientWebView.stopLoading()
                transientWebView.webViewClient = WebViewClient()
                transientWebView.destroy()
            }
        }

        transientWebView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                popupView: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val targetUri = request?.url
                if (targetUri != null) {
                    if (UrlValidator.isHttpOrHttps(targetUri)) {
                        currentWebView.loadUrl(targetUri.toString())
                    } else {
                        val opened = ExternalBrowserHelper.openExternalUri(
                            currentWebView.context,
                            targetUri
                        )
                        if (!opened) {
                            listener.onExternalLinkFailed(tabId, targetUri.scheme)
                        }
                    }
                }
                disposeTransient()
                return true
            }
        }

        // Guard against window.open() calls that never navigate so the transient
        // WebView cannot linger in memory.
        currentWebView.postDelayed({ disposeTransient() }, TRANSIENT_TIMEOUT_MS)

        transport.webView = transientWebView
        resultMsg.sendToTarget()
        return true
    }

    override fun onShowFileChooser(
        webView: WebView?,
        filePathCallback: ValueCallback<Array<Uri>>?,
        fileChooserParams: FileChooserParams?
    ): Boolean {
        if (filePathCallback == null || fileChooserParams == null) {
            filePathCallback?.onReceiveValue(null)
            return false
        }
        return listener.onShowFileChooser(tabId, filePathCallback, fileChooserParams)
    }

    override fun onPermissionRequest(request: PermissionRequest?) {
        if (request == null) return
        listener.onPermissionRequest(tabId, request)
    }

    override fun onPermissionRequestCanceled(request: PermissionRequest?) {
        if (request == null) return
        listener.onPermissionRequestCanceled(tabId, request)
    }

    companion object {
        private const val TRANSIENT_TIMEOUT_MS = 5_000L
    }
}
```

## FILE: Triple/app/src/main/java/com/triple/browser/webview/TripleWebViewClient.kt
```kotlin
package com.triple.browser.webview

import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Build
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.triple.browser.data.TabId
import com.triple.browser.util.ExternalBrowserHelper
import com.triple.browser.util.UrlValidator

interface WebViewClientListener {
    fun onPageStarted(tabId: TabId, url: String, canGoBack: Boolean)
    fun onPageFinished(tabId: TabId, url: String, title: String, canGoBack: Boolean)
    fun onFatalError(tabId: TabId, message: String, failedUrl: String?, canGoBack: Boolean)
    fun onAuthBlocked(tabId: TabId, blockedUrl: String)
    fun onExternalLinkFailed(tabId: TabId, scheme: String?)
    fun onRenderProcessGone(tabId: TabId, didCrash: Boolean)
}

class TripleWebViewClient(
    private val tabId: TabId,
    private val listener: WebViewClientListener
) : WebViewClient() {

    private var hadMainFrameError: Boolean = false

    override fun shouldOverrideUrlLoading(
        view: WebView?,
        request: WebResourceRequest?
    ): Boolean {
        val uri = request?.url ?: return false
        val context = view?.context ?: return false

        if (UrlValidator.isHttpOrHttps(uri)) {
            val urlString = uri.toString()
            if (request.isForMainFrame && UrlValidator.isDisallowedAuthUrl(urlString)) {
                listener.onAuthBlocked(tabId, urlString)
            }
            // Return false so WebView handles HTTP/HTTPS navigation and redirects itself.
            return false
        }

        // Route non-HTTP(S) schemes (mailto:, tel:, market:, etc.) externally.
        val launched = ExternalBrowserHelper.openExternalUri(context, uri)
        if (!launched) {
            listener.onExternalLinkFailed(tabId, uri.scheme)
        }
        return true
    }

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        super.onPageStarted(view, url, favicon)
        hadMainFrameError = false
        val safeUrl = url.orEmpty()
        listener.onPageStarted(
            tabId = tabId,
            url = safeUrl,
            canGoBack = view?.canGoBack() == true
        )
        if (UrlValidator.isDisallowedAuthUrl(safeUrl)) {
            listener.onAuthBlocked(tabId, safeUrl)
        }
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        super.onPageFinished(view, url)
        val safeUrl = url.orEmpty()
        val title = view?.title.orEmpty()
        val canGoBack = view?.canGoBack() == true

        if (!hadMainFrameError) {
            listener.onPageFinished(
                tabId = tabId,
                url = safeUrl,
                title = title,
                canGoBack = canGoBack
            )
        }

        if (UrlValidator.isDisallowedAuthUrl(safeUrl)) {
            listener.onAuthBlocked(tabId, safeUrl)
        } else if (view != null && UrlValidator.isGoogleAuthHost(safeUrl)) {
            inspectPageForAuthBlock(view, safeUrl)
        }
    }

    override fun onReceivedError(
        view: WebView?,
        request: WebResourceRequest?,
        error: WebResourceError?
    ) {
        if (request?.isForMainFrame != true) return
        val errorCode = error?.errorCode ?: ERROR_UNKNOWN
        // Ignore aborted navigations caused by redirects, tab refreshes, or user stops.
        if (errorCode == ERROR_ABORTED) return

        hadMainFrameError = true
        val description = error?.description?.toString()?.takeIf { it.isNotBlank() }
            ?: "Unable to load this page"
        val friendlyMessage = formatNetworkError(errorCode, description)
        listener.onFatalError(
            tabId = tabId,
            message = friendlyMessage,
            failedUrl = request.url?.toString(),
            canGoBack = view?.canGoBack() == true
        )
    }

    override fun onReceivedHttpError(
        view: WebView?,
        request: WebResourceRequest?,
        errorResponse: WebResourceResponse?
    ) {
        if (request?.isForMainFrame != true) return
        val statusCode = errorResponse?.statusCode ?: return
        if (statusCode < 400) return

        val failedUrl = request.url?.toString().orEmpty()
        if ((statusCode == 401 || statusCode == 403) &&
            (UrlValidator.isGoogleAuthHost(failedUrl) || UrlValidator.isDisallowedAuthUrl(failedUrl))
        ) {
            listener.onAuthBlocked(tabId, failedUrl)
            return
        }

        if (statusCode >= 500 || statusCode == 404) {
            hadMainFrameError = true
            val reason = errorResponse.reasonPhrase?.takeIf { it.isNotBlank() } ?: "Server error"
            listener.onFatalError(
                tabId = tabId,
                message = "HTTP $statusCode — $reason",
                failedUrl = failedUrl,
                canGoBack = view?.canGoBack() == true
            )
        }
    }

    override fun onReceivedSslError(
        view: WebView?,
        handler: SslErrorHandler?,
        error: SslError?
    ) {
        // Security requirement: never bypass SSL certificate errors.
        handler?.cancel()

        val failingUrl = error?.url
        val currentUrl = view?.url
        val isMainFrame = failingUrl.isNullOrBlank() ||
            currentUrl.isNullOrBlank() ||
            failingUrl.startsWith(currentUrl.substringBefore("?"), ignoreCase = true)

        if (isMainFrame) {
            hadMainFrameError = true
            val detail = when (error?.primaryError) {
                SslError.SSL_UNTRUSTED -> "The site's security certificate is not trusted."
                SslError.SSL_EXPIRED -> "The site's security certificate has expired."
                SslError.SSL_IDMISMATCH -> "The security certificate does not match this host."
                SslError.SSL_NOTYETVALID -> "The site's security certificate is not yet valid."
                SslError.SSL_DATE_INVALID -> "The site's security certificate date is invalid."
                else -> "A secure connection could not be verified."
            }
            listener.onFatalError(
                tabId = tabId,
                message = "Secure connection failed (SSL). $detail",
                failedUrl = failingUrl ?: currentUrl,
                canGoBack = view?.canGoBack() == true
            )
        }
    }

    override fun onRenderProcessGone(
        view: WebView?,
        detail: RenderProcessGoneDetail?
    ): Boolean {
        val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            detail?.didCrash() == true
        } else {
            false
        }
        listener.onRenderProcessGone(tabId, didCrash)
        // Return true to indicate we handled the crash and prevent killing the host app.
        return true
    }

    private fun inspectPageForAuthBlock(view: WebView, currentUrl: String) {
        val checkScript = """
            (function() {
                try {
                    var text = (document.body && document.body.innerText) ? document.body.innerText.toLowerCase() : "";
                    return text.indexOf("disallowed_useragent") !== -1 ||
                        text.indexOf("this browser or app may not be secure") !== -1 ||
                        text.indexOf("couldn\u2019t sign you in") !== -1 ||
                        text.indexOf("couldn't sign you in") !== -1;
                } catch (e) {
                    return false;
                }
            })();
        """.trimIndent()

        view.evaluateJavascript(checkScript) { result ->
            if (result == "true") {
                listener.onAuthBlocked(tabId, currentUrl)
            }
        }
    }

    private fun formatNetworkError(errorCode: Int, fallback: String): String {
        return when (errorCode) {
            ERROR_HOST_LOOKUP -> "Could not find server. Check your internet connection."
            ERROR_CONNECT -> "Could not connect to the server. Please try again."
            ERROR_TIMEOUT -> "Connection timed out. Please try again."
            ERROR_FAILED_SSL_HANDSHAKE -> "Secure SSL handshake failed."
            ERROR_TOO_MANY_REQUESTS -> "Too many requests. Please wait a moment and retry."
            ERROR_REDIRECT_LOOP -> "Too many redirects occurred while loading this page."
            ERROR_FILE_NOT_FOUND -> "The requested resource could not be found."
            else -> fallback
        }
    }

    companion object {
        // Matches Chromium net::ERR_ABORTED (-3) surfaced via WebResourceError.errorCode
        // on cancelled navigations; distinct from public WebViewClient.ERROR_* constants.
        private const val ERROR_ABORTED = -3
    }
}
```

## FILE: Triple/app/src/main/java/com/triple/browser/webview/WebViewConfig.kt
```kotlin
package com.triple.browser.webview

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView

/**
 * Configures WebView instances and manages shared cookie/cache operations.
 *
 * Important cookie behavior:
 * Android's [CookieManager] is a process-wide singleton shared across all three
 * WebViews (Gemini, AI Studio, Antigravity). There is no per-WebView cookie jar
 * in standard Android WebView, so clearing cookies affects every tab and may
 * sign out Google accounts across the whole app.
 */
object WebViewConfig {

    private val WV_TOKEN_REGEX = Regex(";\\s*wv\\b", RegexOption.IGNORE_CASE)
    private val VERSION_TOKEN_REGEX = Regex("Version/\\d+\\.\\d+\\s*", RegexOption.IGNORE_CASE)
    private val CHROME_TOKEN_REGEX = Regex("Chrome/[\\d.]+")
    private val MOBILE_TOKEN_REGEX = Regex("\\bMobile\\s*", RegexOption.IGNORE_CASE)
    private val PLATFORM_PAREN_REGEX = Regex("\\([^)]*\\)")
    private val EXTRA_SPACES_REGEX = Regex("\\s{2,}")

    /**
     * Derives a clean mobile User-Agent from the device WebView default UA by
     * stripping the "; wv" marker and "Version/x.y " token without hardcoding
     * any Chrome version number.
     */
    fun buildMobileUserAgent(context: Context): String {
        val defaultUa = WebSettings.getDefaultUserAgent(context)
        return defaultUa
            .replace(WV_TOKEN_REGEX, "")
            .replace(VERSION_TOKEN_REGEX, "")
            .replace("; )", ")")
            .replace(EXTRA_SPACES_REGEX, " ")
            .trim()
    }

    /**
     * Derives a desktop Chrome-compatible User-Agent dynamically from the
     * device WebView default UA (extracting the system Chrome version token
     * rather than hardcoding one).
     */
    fun buildDesktopUserAgent(context: Context): String {
        val defaultUa = WebSettings.getDefaultUserAgent(context)
        val chromeToken = CHROME_TOKEN_REGEX.find(defaultUa)?.value
        return if (chromeToken != null) {
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) $chromeToken Safari/537.36"
        } else {
            defaultUa
                .replace(PLATFORM_PAREN_REGEX, "(X11; Linux x86_64)")
                .replace(WV_TOKEN_REGEX, "")
                .replace(VERSION_TOKEN_REGEX, "")
                .replace(MOBILE_TOKEN_REGEX, "")
                .replace(EXTRA_SPACES_REGEX, " ")
                .trim()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Suppress("DEPRECATION")
    fun configureWebView(webView: WebView, desktopMode: Boolean) {
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        webView.isVerticalScrollBarEnabled = true
        webView.isHorizontalScrollBarEnabled = false
        webView.overScrollMode = View.OVER_SCROLL_NEVER

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_DEFAULT
            allowFileAccess = false
            allowContentAccess = true
            allowFileAccessFromFileURLs = false
            allowUniversalAccessFromFileURLs = false
            setGeolocationEnabled(false)
            mediaPlaybackRequiresUserGesture = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
        }

        applyViewportAndUserAgent(webView, desktopMode)

        // CookieManager is process-wide across all three WebViews.
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)
    }

    fun applyViewportAndUserAgent(webView: WebView, desktopMode: Boolean) {
        val context = webView.context
        webView.settings.apply {
            userAgentString = if (desktopMode) {
                buildDesktopUserAgent(context)
            } else {
                buildMobileUserAgent(context)
            }
            useWideViewPort = desktopMode
            loadWithOverviewMode = desktopMode
        }
    }

    fun flushCookies() {
        runCatching {
            CookieManager.getInstance().flush()
        }
    }

    /**
     * Clears only cache, form data, and history for the given [webView].
     * Note: [WebView.clearCache] with includeDiskFiles=true affects the
     * shared WebView HTTP disk cache for this app process, but does NOT clear
     * [CookieManager] session cookies.
     */
    fun clearTabCacheOnly(webView: WebView) {
        webView.clearCache(true)
        webView.clearFormData()
        webView.clearHistory()
    }

    /**
     * Clears cache, form data, and history for [webView] AND removes all cookies
     * from the process-wide [CookieManager]. This may sign out Google accounts
     * across all three tabs.
     */
    fun clearTabDataWithCookies(webView: WebView, onComplete: () -> Unit) {
        clearTabCacheOnly(webView)
        val cookieManager = CookieManager.getInstance()
        cookieManager.removeAllCookies {
            flushCookies()
            onComplete()
        }
    }

    /**
     * Clears cache, form data, and history across all [webViews], clears
     * WebStorage (localStorage / IndexedDB), and removes all process-wide cookies.
     */
    fun clearAllBrowsingData(webViews: Collection<WebView>, onComplete: () -> Unit) {
        webViews.forEach { clearTabCacheOnly(it) }
        runCatching {
            WebStorage.getInstance().deleteAllData()
        }
        val cookieManager = CookieManager.getInstance()
        cookieManager.removeAllCookies {
            flushCookies()
            onComplete()
        }
    }
}
```

## FILE: Triple/app/src/main/java/com/triple/browser/webview/WebViewController.kt
```kotlin
package com.triple.browser.webview

import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import com.triple.browser.data.AppSettings
import com.triple.browser.data.TabId
import com.triple.browser.data.TabLoadStatus
import com.triple.browser.data.TabRuntimeState
import com.triple.browser.util.DownloadHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

sealed class JsDialogRequest {
    abstract val tabId: TabId
    abstract val message: String

    data class Alert(
        override val tabId: TabId,
        override val message: String,
        val result: JsResult
    ) : JsDialogRequest()

    data class Confirm(
        override val tabId: TabId,
        override val message: String,
        val result: JsResult
    ) : JsDialogRequest()

    data class Prompt(
        override val tabId: TabId,
        override val message: String,
        val defaultValue: String,
        val result: JsPromptResult
    ) : JsDialogRequest()
}

/**
 * Activity-scoped owner of the three persistent WebView instances and their
 * shared [FrameLayout] container.
 *
 * Never store this controller or any WebView inside a ViewModel: WebViews hold
 * an Activity context reference and would leak across Activity teardown.
 *
 * Tabs are switched exclusively via [View.VISIBLE] / [View.GONE] so DOM state,
 * scroll position, JS state, inputs, and history stay intact in memory.
 */
class WebViewController(
    private val activity: ComponentActivity,
    private val onShowMessage: (String) -> Unit,
    private val onRequestFileChooser: (
        filePathCallback: ValueCallback<Array<Uri>>,
        fileChooserParams: WebChromeClient.FileChooserParams
    ) -> Boolean,
    private val onWebPermissionRequest: (request: PermissionRequest, configuredUrls: Collection<String>) -> Unit,
    private val onWebPermissionCanceled: (request: PermissionRequest) -> Unit
) : WebViewClientListener, WebChromeClientListener {

    val container: FrameLayout = FrameLayout(activity).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
    }

    private val webViews = mutableMapOf<TabId, WebView>()
    private var currentSettings: AppSettings = AppSettings()
    private var initialized = false
    private var destroyed = false

    private val _activeTab = MutableStateFlow(TabId.defaultTab)
    val activeTab: StateFlow<TabId> = _activeTab.asStateFlow()

    private val _tabStates = MutableStateFlow(
        TabId.ordered.associateWith { TabRuntimeState(tabId = it) }
    )
    val tabStates: StateFlow<Map<TabId, TabRuntimeState>> = _tabStates.asStateFlow()

    private val _pendingJsDialog = MutableStateFlow<JsDialogRequest?>(null)
    val pendingJsDialog: StateFlow<JsDialogRequest?> = _pendingJsDialog.asStateFlow()

    fun initialize(settings: AppSettings) {
        if (initialized || destroyed) return
        currentSettings = settings
        initialized = true

        TabId.ordered.forEach { tabId ->
            val webView = createAndAttachWebView(tabId, settings)
            webView.visibility = if (tabId == _activeTab.value) View.VISIBLE else View.GONE
            val initialUrl = settings.urlFor(tabId)
            updateTabState(tabId) {
                it.copy(currentUrl = initialUrl, loadStatus = TabLoadStatus.LOADING)
            }
            webView.loadUrl(initialUrl)
        }
    }

    fun applySettings(settings: AppSettings) {
        val previous = currentSettings
        currentSettings = settings
        if (!initialized || destroyed) return

        TabId.ordered.forEach { tabId ->
            val webView = webViews[tabId] ?: return@forEach
            val desktopChanged = previous.isDesktopMode(tabId) != settings.isDesktopMode(tabId)
            if (desktopChanged) {
                WebViewConfig.applyViewportAndUserAgent(webView, settings.isDesktopMode(tabId))
                webView.reload()
            }

            val urlChanged = previous.urlFor(tabId) != settings.urlFor(tabId)
            if (urlChanged) {
                val newUrl = settings.urlFor(tabId)
                updateTabState(tabId) {
                    it.copy(
                        currentUrl = newUrl,
                        errorMessage = null,
                        authBlockedUrl = null,
                        loadStatus = TabLoadStatus.LOADING
                    )
                }
                webView.loadUrl(newUrl)
            }
        }
    }

    fun selectTab(tabId: TabId) {
        if (destroyed) return
        _activeTab.value = tabId
        webViews.forEach { (id, webView) ->
            webView.visibility = if (id == tabId) View.VISIBLE else View.GONE
        }
        val activeView = webViews[tabId]
        if (activeView != null) {
            updateTabState(tabId) { it.copy(canGoBack = activeView.canGoBack()) }
        }
    }

    fun reloadActiveTab() {
        reloadTab(_activeTab.value)
    }

    fun reloadTab(tabId: TabId) {
        if (destroyed) return
        val webView = webViews[tabId] ?: return
        val configuredUrl = currentSettings.urlFor(tabId)
        updateTabState(tabId) {
            it.copy(errorMessage = null, loadStatus = TabLoadStatus.LOADING)
        }
        val loadedUrl = webView.url
        if (loadedUrl.isNullOrBlank() || loadedUrl == "about:blank") {
            webView.loadUrl(configuredUrl)
        } else {
            webView.reload()
        }
    }

    fun retryTab(tabId: TabId) {
        if (destroyed) return
        val webView = webViews[tabId] ?: return
        val state = _tabStates.value[tabId]
        val targetUrl = state?.currentUrl?.takeIf { it.isNotBlank() && it != "about:blank" }
            ?: currentSettings.urlFor(tabId)

        updateTabState(tabId) {
            it.copy(
                errorMessage = null,
                progress = 0,
                loadStatus = TabLoadStatus.LOADING
            )
        }

        webView.loadUrl(targetUrl)
    }

    fun canActiveTabGoBack(): Boolean {
        return webViews[_activeTab.value]?.canGoBack() == true
    }

    fun goBackActiveTab(): Boolean {
        val activeId = _activeTab.value
        val webView = webViews[activeId] ?: return false
        return if (webView.canGoBack()) {
            updateTabState(activeId) { it.copy(errorMessage = null) }
            webView.goBack()
            updateTabState(activeId) { it.copy(canGoBack = webView.canGoBack()) }
            true
        } else {
            false
        }
    }

    fun activeTabUrl(): String {
        val activeId = _activeTab.value
        return webViews[activeId]?.url?.takeIf { it.isNotBlank() }
            ?: _tabStates.value[activeId]?.currentUrl
            ?: currentSettings.urlFor(activeId)
    }

    fun dismissAuthBanner(tabId: TabId) {
        updateTabState(tabId) { it.copy(authBlockedUrl = null) }
    }

    fun clearTabCacheOnly(tabId: TabId) {
        val webView = webViews[tabId] ?: return
        WebViewConfig.clearTabCacheOnly(webView)
        updateTabState(tabId) {
            it.copy(canGoBack = webView.canGoBack())
        }
        onShowMessage("${tabId.displayName} cache cleared (shared cookies kept)")
    }

    fun clearTabDataWithCookies(tabId: TabId) {
        val webView = webViews[tabId] ?: return
        WebViewConfig.clearTabDataWithCookies(webView) {
            activity.runOnUiThread {
                if (destroyed) return@runOnUiThread
                updateTabState(tabId) {
                    it.copy(
                        canGoBack = webView.canGoBack(),
                        errorMessage = null,
                        authBlockedUrl = null
                    )
                }
                webView.loadUrl(currentSettings.urlFor(tabId))
                onShowMessage("${tabId.displayName} data and shared cookies cleared")
            }
        }
    }

    fun clearAllBrowsingData() {
        val allViews = webViews.values.toList()
        if (allViews.isEmpty()) return
        WebViewConfig.clearAllBrowsingData(allViews) {
            activity.runOnUiThread {
                if (destroyed) return@runOnUiThread
                TabId.ordered.forEach { tabId ->
                    val targetUrl = currentSettings.urlFor(tabId)
                    updateTabState(tabId) {
                        it.copy(
                            currentUrl = targetUrl,
                            progress = 0,
                            canGoBack = false,
                            errorMessage = null,
                            authBlockedUrl = null,
                            loadStatus = TabLoadStatus.LOADING
                        )
                    }
                    webViews[tabId]?.loadUrl(targetUrl)
                }
                onShowMessage("All cache, storage, and shared cookies cleared")
            }
        }
    }

    fun dismissJsDialog() {
        val dialog = _pendingJsDialog.value ?: return
        _pendingJsDialog.value = null
        when (dialog) {
            is JsDialogRequest.Alert -> dialog.result.cancel()
            is JsDialogRequest.Confirm -> dialog.result.cancel()
            is JsDialogRequest.Prompt -> dialog.result.cancel()
        }
    }

    fun confirmJsDialog(promptInput: String = "") {
        val dialog = _pendingJsDialog.value ?: return
        _pendingJsDialog.value = null
        when (dialog) {
            is JsDialogRequest.Alert -> dialog.result.confirm()
            is JsDialogRequest.Confirm -> dialog.result.confirm()
            is JsDialogRequest.Prompt -> dialog.result.confirm(promptInput)
        }
    }

    fun onPause() {
        if (destroyed) return
        webViews.values.forEach { it.onPause() }
        WebViewConfig.flushCookies()
    }

    fun onResume() {
        if (destroyed) return
        webViews.values.forEach { it.onResume() }
    }

    fun onStop() {
        if (destroyed) return
        WebViewConfig.flushCookies()
    }

    /**
     * Destroys all WebView instances and clears references.
     * Call ONLY when the hosting Activity is actually finishing.
     */
    fun destroyAll() {
        if (destroyed) return
        destroyed = true
        dismissJsDialog()
        WebViewConfig.flushCookies()

        webViews.values.forEach { webView ->
            webView.stopLoading()
            webView.setDownloadListener(null)
            container.removeView(webView)
            webView.destroy()
        }
        webViews.clear()
        container.removeAllViews()
    }

    private fun createAndAttachWebView(tabId: TabId, settings: AppSettings): WebView {
        val webView = WebView(activity).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            webViewClient = TripleWebViewClient(tabId, this@WebViewController)
            webChromeClient = TripleWebChromeClient(tabId, this@WebViewController)
            setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                DownloadHelper.enqueueDownload(
                    context = activity,
                    url = url,
                    userAgent = userAgent,
                    contentDisposition = contentDisposition,
                    mimeType = mimeType
                ).onSuccess { message ->
                    onShowMessage(message)
                }.onFailure { error ->
                    onShowMessage(error.message ?: "Download failed")
                }
            }
        }

        WebViewConfig.configureWebView(
            webView = webView,
            desktopMode = settings.isDesktopMode(tabId)
        )

        webViews[tabId] = webView
        container.addView(webView)
        return webView
    }

    private fun updateTabState(
        tabId: TabId,
        transform: (TabRuntimeState) -> TabRuntimeState
    ) {
        _tabStates.update { current ->
            val existing = current[tabId] ?: TabRuntimeState(tabId = tabId)
            current + (tabId to transform(existing))
        }
    }

    // --- WebViewClientListener ---

    override fun onPageStarted(tabId: TabId, url: String, canGoBack: Boolean) {
        updateTabState(tabId) {
            it.copy(
                currentUrl = url.ifBlank { it.currentUrl },
                loadStatus = TabLoadStatus.LOADING,
                errorMessage = null,
                canGoBack = canGoBack
            )
        }
    }

    override fun onPageFinished(
        tabId: TabId,
        url: String,
        title: String,
        canGoBack: Boolean
    ) {
        updateTabState(tabId) {
            it.copy(
                currentUrl = url.ifBlank { it.currentUrl },
                pageTitle = title.ifBlank { it.pageTitle },
                progress = 100,
                loadStatus = TabLoadStatus.LOADED,
                initialLoadSucceeded = true,
                canGoBack = canGoBack,
                errorMessage = null
            )
        }
    }

    override fun onFatalError(
        tabId: TabId,
        message: String,
        failedUrl: String?,
        canGoBack: Boolean
    ) {
        updateTabState(tabId) {
            it.copy(
                currentUrl = failedUrl?.takeIf { url -> url.isNotBlank() } ?: it.currentUrl,
                progress = 100,
                loadStatus = TabLoadStatus.ERROR,
                canGoBack = canGoBack,
                errorMessage = message
            )
        }
    }

    override fun onAuthBlocked(tabId: TabId, blockedUrl: String) {
        updateTabState(tabId) {
            it.copy(authBlockedUrl = blockedUrl)
        }
    }

    override fun onExternalLinkFailed(tabId: TabId, scheme: String?) {
        val label = scheme?.takeIf { it.isNotBlank() } ?: "this link"
        onShowMessage("No app found to open $label")
    }

    override fun onRenderProcessGone(tabId: TabId, didCrash: Boolean) {
        if (destroyed) return
        val oldView = webViews.remove(tabId)
        val resumeUrl = oldView?.url?.takeIf { it.isNotBlank() }
            ?: _tabStates.value[tabId]?.currentUrl
            ?: currentSettings.urlFor(tabId)

        if (oldView != null) {
            container.removeView(oldView)
            oldView.destroy()
        }

        val replacement = createAndAttachWebView(tabId, currentSettings)
        replacement.visibility = if (tabId == _activeTab.value) View.VISIBLE else View.GONE
        updateTabState(tabId) {
            it.copy(
                currentUrl = resumeUrl,
                progress = 0,
                loadStatus = TabLoadStatus.LOADING,
                errorMessage = null,
                canGoBack = false
            )
        }
        replacement.loadUrl(resumeUrl)

        val reason = if (didCrash) "crashed" else "was reclaimed by Android"
        onShowMessage("${tabId.displayName} renderer $reason. Reloading tab.")
    }

    // --- WebChromeClientListener ---

    override fun onProgressChanged(tabId: TabId, progress: Int) {
        updateTabState(tabId) {
            it.copy(progress = progress)
        }
    }

    override fun onReceivedTitle(tabId: TabId, title: String) {
        updateTabState(tabId) {
            it.copy(pageTitle = title)
        }
    }

    override fun onJsAlert(tabId: TabId, message: String, result: JsResult) {
        dismissJsDialog()
        _pendingJsDialog.value = JsDialogRequest.Alert(tabId, message, result)
    }

    override fun onJsConfirm(tabId: TabId, message: String, result: JsResult) {
        dismissJsDialog()
        _pendingJsDialog.value = JsDialogRequest.Confirm(tabId, message, result)
    }

    override fun onJsPrompt(
        tabId: TabId,
        message: String,
        defaultValue: String,
        result: JsPromptResult
    ) {
        dismissJsDialog()
        _pendingJsDialog.value = JsDialogRequest.Prompt(tabId, message, defaultValue, result)
    }

    override fun onShowFileChooser(
        tabId: TabId,
        filePathCallback: ValueCallback<Array<Uri>>,
        fileChooserParams: WebChromeClient.FileChooserParams
    ): Boolean {
        return onRequestFileChooser(filePathCallback, fileChooserParams)
    }

    override fun onPermissionRequest(tabId: TabId, request: PermissionRequest) {
        onWebPermissionRequest(request, currentSettings.urls.values)
    }

    override fun onPermissionRequestCanceled(tabId: TabId, request: PermissionRequest) {
        onWebPermissionCanceled(request)
    }
}
```

## FILE: Triple/app/src/main/res/drawable/ic_ai_studio.xml
```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FF000000"
        android:pathData="M9.4,16.6L4.8,12l4.6,-4.6L8,6l-6,6l6,6L9.4,16.6zM14.6,16.6l4.6,-4.6l-4.6,-4.6L16,6l6,6l-6,6L14.6,16.6z" />
    <path
        android:fillColor="#FF000000"
        android:pathData="M12,7.5C12.25,9.7 13.3,10.75 15.5,11C13.3,11.25 12.25,12.3 12,14.5C11.75,12.3 10.7,11.25 8.5,11C10.7,10.75 11.75,9.7 12,7.5Z" />
</vector>
```

## FILE: Triple/app/src/main/res/drawable/ic_antigravity.xml
```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FF000000"
        android:pathData="M12,3L5,20l2.1,0.9L12,10.2l4.9,10.7L19,20L12,3z" />
    <path
        android:fillColor="#FF000000"
        android:pathData="M8.5,14.5c2.2,-1.1 4.8,-1.1 7,0l-0.9,1.8c-1.6,-0.8 -3.6,-0.8 -5.2,0L8.5,14.5z" />
</vector>
```

## FILE: Triple/app/src/main/res/drawable/ic_delete_sweep.xml
```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FF000000"
        android:pathData="M15,16h4v2h-4V16zM15,8h7v2h-7V8zM15,12h6v2h-6V12zM3,18c0,1.1 0.9,2 2,2h6c1.1,0 2,-0.9 2,-2V8H3V18zM14,5h-3l-1,-1H6L5,5H2v2h12V5z" />
</vector>
```

## FILE: Triple/app/src/main/res/drawable/ic_desktop.xml
```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FF000000"
        android:pathData="M21,2H3C1.9,2 1,2.9 1,4v12c0,1.1 0.9,2 2,2h7v2H8v2h8v-2h-2v-2h7c1.1,0 2,-0.9 2,-2V4C23,2.9 22.1,2 21,2zM21,16H3V4h18V16z" />
</vector>
```

## FILE: Triple/app/src/main/res/drawable/ic_error_outline.xml
```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FF000000"
        android:pathData="M11,15h2v2h-2v-2zM11,7h2v6h-2V7zM11.99,2C6.47,2 2,6.48 2,12s4.47,10 9.99,10C17.52,22 22,17.52 22,12S17.52,2 11.99,2zM12,20c-4.42,0 -8,-3.58 -8,-8s3.58,-8 8,-8s8,3.58 8,8S16.42,20 12,20z" />
</vector>
```

## FILE: Triple/app/src/main/res/drawable/ic_gemini.xml
```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FF000000"
        android:pathData="M12,2C12.7,7.5 16.5,11.3 22,12C16.5,12.7 12.7,16.5 12,22C11.3,16.5 7.5,12.7 2,12C7.5,11.3 11.3,7.5 12,2Z" />
</vector>
```

## FILE: Triple/app/src/main/res/drawable/ic_launcher_background.xml
```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor">
            <gradient
                android:endX="108"
                android:endY="108"
                android:startX="0"
                android:startY="0"
                android:type="linear">
                <item android:color="#0F172A" android:offset="0.0" />
                <item android:color="#1E1B4B" android:offset="0.55" />
                <item android:color="#172554" android:offset="1.0" />
            </gradient>
        </aapt:attr>
    </path>
</vector>
```

## FILE: Triple/app/src/main/res/drawable/ic_launcher_foreground.xml
```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <!-- Primary Gemini-inspired four-point star (center) -->
    <path android:pathData="M54,28 C55.8,42.5 65.5,52.2 80,54 C65.5,55.8 55.8,65.5 54,80 C52.2,65.5 42.5,55.8 28,54 C42.5,52.2 52.2,42.5 54,28 Z">
        <aapt:attr name="android:fillColor">
            <gradient
                android:endX="80"
                android:endY="80"
                android:startX="28"
                android:startY="28"
                android:type="linear">
                <item android:color="#60A5FA" android:offset="0.0" />
                <item android:color="#A78BFA" android:offset="0.5" />
                <item android:color="#F472B6" android:offset="1.0" />
            </gradient>
        </aapt:attr>
    </path>
    <!-- Top-right companion star (AI Studio) -->
    <path
        android:fillColor="#93C5FD"
        android:pathData="M73,30 C73.7,34.8 76.2,37.3 81,38 C76.2,38.7 73.7,41.2 73,46 C72.3,41.2 69.8,38.7 65,38 C69.8,37.3 72.3,34.8 73,30 Z" />
    <!-- Bottom-left companion star (Antigravity) -->
    <path
        android:fillColor="#C4B5FD"
        android:pathData="M35,64 C35.5,67.4 37.6,69.5 41,70 C37.6,70.5 35.5,72.6 35,76 C34.5,72.6 32.4,70.5 29,70 C32.4,69.5 34.5,67.4 35,64 Z" />
</vector>
```

## FILE: Triple/app/src/main/res/drawable/ic_launcher_monochrome.xml
```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M54,28 C55.8,42.5 65.5,52.2 80,54 C65.5,55.8 55.8,65.5 54,80 C52.2,65.5 42.5,55.8 28,54 C42.5,52.2 52.2,42.5 54,28 Z" />
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M73,30 C73.7,34.8 76.2,37.3 81,38 C76.2,38.7 73.7,41.2 73,46 C72.3,41.2 69.8,38.7 65,38 C69.8,37.3 72.3,34.8 73,30 Z" />
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M35,64 C35.5,67.4 37.6,69.5 41,70 C37.6,70.5 35.5,72.6 35,76 C34.5,72.6 32.4,70.5 29,70 C32.4,69.5 34.5,67.4 35,64 Z" />
</vector>
```

## FILE: Triple/app/src/main/res/drawable/ic_link.xml
```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FF000000"
        android:pathData="M3.9,12c0,-1.71 1.39,-3.1 3.1,-3.1h4V7H7c-2.76,0 -5,2.24 -5,5s2.24,5 5,5h4v-1.9H7C5.29,15.1 3.9,13.71 3.9,12zM8,13h8v-2H8V13zM17,7h-4v1.9h4c1.71,0 3.1,1.39 3.1,3.1s-1.39,3.1 -3.1,3.1h-4V17h4c2.76,0 5,-2.24 5,-5S19.76,7 17,7z" />
</vector>
```

## FILE: Triple/app/src/main/res/drawable/ic_open_in_browser.xml
```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FF000000"
        android:pathData="M19,19H5V5h7V3H5C3.9,3 3,3.9 3,5v14c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2v-7h-2V19zM14,3v2h3.59l-9.83,9.83l1.41,1.41L19,6.41V10h2V3H14z" />
</vector>
```

## FILE: Triple/app/src/main/res/drawable/ic_palette.xml
```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FF000000"
        android:pathData="M12,2C6.49,2 2,6.49 2,12s4.49,10 10,10c1.38,0 2.5,-1.12 2.5,-2.5c0,-0.61 -0.23,-1.2 -0.64,-1.67c-0.08,-0.1 -0.13,-0.21 -0.13,-0.33c0,-0.28 0.22,-0.5 0.5,-0.5H16c3.31,0 6,-2.69 6,-6C22,6.04 17.51,2 12,2zM16,15h-1.77c-1.38,0 -2.5,1.12 -2.5,2.5c0,0.61 0.22,1.19 0.63,1.65c0.09,0.1 0.14,0.22 0.14,0.35c0,0.28 -0.22,0.5 -0.5,0.5c-4.41,0 -8,-3.59 -8,-8s3.59,-8 8,-8s8,3.14 8,7C20,13.21 18.21,15 16,15zM6.5,12C7.33,12 8,11.33 8,10.5S7.33,9 6.5,9S5,9.67 5,10.5S5.67,12 6.5,12zM9.5,8C10.33,8 11,7.33 11,6.5S10.33,5 9.5,5S8,5.67 8,6.5S8.67,8 9.5,8zM14.5,8C15.33,8 16,7.33 16,6.5S15.33,5 14.5,5S13,5.67 13,6.5S13.67,8 14.5,8zM17.5,12C18.33,12 19,11.33 19,10.5S18.33,9 17.5,9S16,9.67 16,10.5S16.67,12 17.5,12z" />
</vector>
```

## FILE: Triple/app/src/main/res/drawable/ic_shield_warning.xml
```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FF000000"
        android:pathData="M12,1L3,5v6c0,5.55 3.84,10.74 9,12c5.16,-1.26 9,-6.45 9,-12V5L12,1zM13,16h-2v-2h2V16zM13,12h-2V7h2V12z" />
</vector>
```

## FILE: Triple/app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml
```xml
<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
```

## FILE: Triple/app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml
```xml
<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
```

## FILE: Triple/app/src/main/res/mipmap-anydpi/ic_launcher.xml
```xml
<?xml version="1.0" encoding="utf-8"?>
<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
    <item android:drawable="@drawable/ic_launcher_background" />
    <item android:drawable="@drawable/ic_launcher_foreground" />
</layer-list>
```

## FILE: Triple/app/src/main/res/mipmap-anydpi/ic_launcher_round.xml
```xml
<?xml version="1.0" encoding="utf-8"?>
<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
    <item android:drawable="@drawable/ic_launcher_background" />
    <item android:drawable="@drawable/ic_launcher_foreground" />
</layer-list>
```

## FILE: Triple/app/src/main/res/values/colors.xml
```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="ic_launcher_bg">#111827</color>
</resources>
```

## FILE: Triple/app/src/main/res/values/strings.xml
```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">Triple</string>
</resources>
```

## FILE: Triple/app/src/main/res/xml/backup_rules.xml
```xml
<?xml version="1.0" encoding="utf-8"?>
<full-backup-content>
    <exclude domain="database" path="." />
    <exclude domain="sharedpref" path="." />
    <exclude domain="file" path="." />
</full-backup-content>
```

## FILE: Triple/app/src/main/res/xml/data_extraction_rules.xml
```xml
<?xml version="1.0" encoding="utf-8"?>
<data-extraction-rules>
    <cloud-backup>
        <exclude domain="database" path="." />
        <exclude domain="sharedpref" path="." />
        <exclude domain="file" path="." />
    </cloud-backup>
    <device-transfer>
        <exclude domain="database" path="." />
        <exclude domain="sharedpref" path="." />
        <exclude domain="file" path="." />
    </device-transfer>
</data-extraction-rules>
```

## FILE: Triple/build.gradle.kts
```kotlin
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
```

## FILE: Triple/gradle.properties
```properties
org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
android.useAndroidX=true
android.nonTransitiveRClass=true
kotlin.code.style=official
```

## FILE: Triple/gradle/libs.versions.toml
```toml
[versions]
agp = "8.7.3"
kotlin = "2.0.21"
composeBom = "2024.12.01"
lifecycle = "2.8.7"
activityCompose = "1.9.3"
datastorePreferences = "1.1.1"
browser = "1.8.0"

[libraries]
androidx-activity-compose = { group = "androidx.activity", name = "activity-compose", version.ref = "activityCompose" }
androidx-lifecycle-runtime-ktx = { group = "androidx.lifecycle", name = "lifecycle-runtime-ktx", version.ref = "lifecycle" }
androidx-lifecycle-runtime-compose = { group = "androidx.lifecycle", name = "lifecycle-runtime-compose", version.ref = "lifecycle" }
androidx-compose-bom = { group = "androidx.compose", name = "compose-bom", version.ref = "composeBom" }
androidx-compose-ui = { group = "androidx.compose.ui", name = "ui" }
androidx-compose-ui-graphics = { group = "androidx.compose.ui", name = "ui-graphics" }
androidx-compose-ui-tooling = { group = "androidx.compose.ui", name = "ui-tooling" }
androidx-compose-ui-tooling-preview = { group = "androidx.compose.ui", name = "ui-tooling-preview" }
androidx-compose-material3 = { group = "androidx.compose.material3", name = "material3" }
androidx-compose-material-icons-core = { group = "androidx.compose.material", name = "material-icons-core" }
androidx-datastore-preferences = { group = "androidx.datastore", name = "datastore-preferences", version.ref = "datastorePreferences" }
androidx-browser = { group = "androidx.browser", name = "browser", version.ref = "browser" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
```

## FILE: Triple/settings.gradle.kts
```kotlin
pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Triple"
include(":app")
```

package com.triple.browser.data

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.triple.browser.util.UrlValidationResult
import com.triple.browser.util.UrlValidator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private const val LEGACY_ANTIGRAVITY_DEFAULT_URL = "https://antigravity.google"

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "triple_preferences"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val CUSTOM_TAB_ENABLED = booleanPreferencesKey("custom_tab_enabled")
        val CUSTOM_TAB_NAME = stringPreferencesKey("custom_tab_name")
        val TAB_ORDER = stringPreferencesKey("tab_order")
        val HIDDEN_TABS = stringSetPreferencesKey("hidden_tabs")

        val URL_GEMINI = stringPreferencesKey("url_gemini")
        val URL_AI_STUDIO = stringPreferencesKey("url_ai_studio")
        val URL_ANTIGRAVITY = stringPreferencesKey("url_antigravity")
        val URL_CUSTOM = stringPreferencesKey("url_custom")

        val LAST_URL_GEMINI = stringPreferencesKey("last_url_gemini")
        val LAST_URL_AI_STUDIO = stringPreferencesKey("last_url_ai_studio")
        val LAST_URL_ANTIGRAVITY = stringPreferencesKey("last_url_antigravity")
        val LAST_URL_CUSTOM = stringPreferencesKey("last_url_custom")

        val DESKTOP_GEMINI = booleanPreferencesKey("desktop_gemini")
        val DESKTOP_AI_STUDIO = booleanPreferencesKey("desktop_ai_studio")
        val DESKTOP_ANTIGRAVITY = booleanPreferencesKey("desktop_antigravity")
        val DESKTOP_CUSTOM = booleanPreferencesKey("desktop_custom")

        fun urlKey(tabId: TabId): Preferences.Key<String> = when (tabId) {
            TabId.GEMINI -> URL_GEMINI
            TabId.AI_STUDIO -> URL_AI_STUDIO
            TabId.ANTIGRAVITY -> URL_ANTIGRAVITY
            TabId.CUSTOM -> URL_CUSTOM
        }

        fun lastUrlKey(tabId: TabId): Preferences.Key<String> = when (tabId) {
            TabId.GEMINI -> LAST_URL_GEMINI
            TabId.AI_STUDIO -> LAST_URL_AI_STUDIO
            TabId.ANTIGRAVITY -> LAST_URL_ANTIGRAVITY
            TabId.CUSTOM -> LAST_URL_CUSTOM
        }

        fun desktopKey(tabId: TabId): Preferences.Key<Boolean> = when (tabId) {
            TabId.GEMINI -> DESKTOP_GEMINI
            TabId.AI_STUDIO -> DESKTOP_AI_STUDIO
            TabId.ANTIGRAVITY -> DESKTOP_ANTIGRAVITY
            TabId.CUSTOM -> DESKTOP_CUSTOM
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
                parseStoredHttpsOrNull(prefs[Keys.urlKey(tabId)]) ?: tabId.defaultUrl
            }
            val lastUrls = buildMap {
                TabId.ordered.forEach { tabId ->
                    parseStoredHttpsOrNull(prefs[Keys.lastUrlKey(tabId)])?.let { put(tabId, it) }
                }
            }
            val desktopModes = TabId.ordered.associateWith { tabId ->
                prefs[Keys.desktopKey(tabId)] ?: false
            }
            val customEnabled = prefs[Keys.CUSTOM_TAB_ENABLED] ?: false
            val customName = prefs[Keys.CUSTOM_TAB_NAME]?.trim().orEmpty()
                .ifBlank { TabId.CUSTOM.displayName }
            val parsedOrder = parseTabOrder(prefs[Keys.TAB_ORDER])
            val parsedHidden = prefs[Keys.HIDDEN_TABS]
                ?.mapNotNull { TabId.fromNameOrNull(it) }
                ?.toSet()
                .orEmpty()

            AppSettings(
                themeMode = themeMode,
                urls = urls,
                lastUrls = lastUrls,
                desktopModes = desktopModes,
                keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: false,
                customTabEnabled = customEnabled,
                customTabName = customName,
                tabOrder = parsedOrder,
                hiddenTabs = parsedHidden
            )
        }

    suspend fun migrateAntigravityWebAppUrl() {
        context.settingsDataStore.edit { prefs ->
            val configuredUrl = prefs[Keys.URL_ANTIGRAVITY]
            val isUsingLegacyDefault = configuredUrl.isNullOrBlank() ||
                configuredUrl == LEGACY_ANTIGRAVITY_DEFAULT_URL

            if (isUsingLegacyDefault) {
                prefs[Keys.URL_ANTIGRAVITY] = TabId.ANTIGRAVITY.defaultUrl

                val lastUrl = prefs[Keys.LAST_URL_ANTIGRAVITY]
                val lastHost = runCatching { Uri.parse(lastUrl).host }.getOrNull()
                if (lastHost?.equals("antigravity.google", ignoreCase = true) == true) {
                    prefs.remove(Keys.LAST_URL_ANTIGRAVITY)
                }
            }
        }
    }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = themeMode.storageKey
        }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.KEEP_SCREEN_ON] = enabled
        }
    }

    suspend fun setCustomTabEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_TAB_ENABLED] = enabled
            if (enabled) {
                val hidden = prefs[Keys.HIDDEN_TABS]?.toMutableSet() ?: mutableSetOf()
                hidden.remove(TabId.CUSTOM.name)
                prefs[Keys.HIDDEN_TABS] = hidden
            }
        }
    }

    suspend fun setCustomTabName(name: String) {
        val cleaned = name.trim().take(24).ifBlank { TabId.CUSTOM.displayName }
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_TAB_NAME] = cleaned
        }
    }

    suspend fun setTabOrder(order: List<TabId>) {
        val normalized = normalizeTabOrder(order)
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.TAB_ORDER] = normalized.joinToString(",") { it.name }
        }
    }

    suspend fun setTabHidden(tabId: TabId, hidden: Boolean) {
        context.settingsDataStore.edit { prefs ->
            val currentHidden = prefs[Keys.HIDDEN_TABS]
                ?.mapNotNull { TabId.fromNameOrNull(it) }
                ?.toMutableSet()
                ?: mutableSetOf()
            val customEnabled = prefs[Keys.CUSTOM_TAB_ENABLED] ?: false
            val available = TabId.ordered.filter { it != TabId.CUSTOM || customEnabled }
            if (hidden) {
                val remainingVisible = available.count { it != tabId && it !in currentHidden }
                if (remainingVisible == 0) return@edit
                currentHidden.add(tabId)
            } else {
                currentHidden.remove(tabId)
            }
            prefs[Keys.HIDDEN_TABS] = currentHidden.map { it.name }.toSet()
        }
    }

    suspend fun setTabUrl(tabId: TabId, rawUrl: String): UrlValidationResult {
        val result = UrlValidator.validateHttpsUrl(rawUrl)
        if (result is UrlValidationResult.Valid) {
            context.settingsDataStore.edit { prefs ->
                prefs[Keys.urlKey(tabId)] = result.normalizedUrl
                prefs.remove(Keys.lastUrlKey(tabId))
            }
        }
        return result
    }

    suspend fun setLastTabUrl(tabId: TabId, url: String) {
        val validated = UrlValidator.validateHttpsUrl(url)
        if (validated is UrlValidationResult.Valid) {
            context.settingsDataStore.edit { prefs ->
                if (prefs[Keys.lastUrlKey(tabId)] != validated.normalizedUrl) {
                    prefs[Keys.lastUrlKey(tabId)] = validated.normalizedUrl
                }
            }
        }
    }

    suspend fun clearLastTabUrl(tabId: TabId) {
        context.settingsDataStore.edit { prefs ->
            prefs.remove(Keys.lastUrlKey(tabId))
        }
    }

    suspend fun clearAllLastTabUrls() {
        context.settingsDataStore.edit { prefs ->
            TabId.ordered.forEach { tabId ->
                prefs.remove(Keys.lastUrlKey(tabId))
            }
        }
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
                prefs.remove(Keys.lastUrlKey(tabId))
            }
        }
    }

    private fun parseTabOrder(raw: String?): List<TabId> {
        if (raw.isNullOrBlank()) return TabId.ordered
        val parsed = raw.split(',').mapNotNull { TabId.fromNameOrNull(it) }
        return normalizeTabOrder(parsed)
    }

    private fun normalizeTabOrder(order: List<TabId>): List<TabId> {
        val unique = LinkedHashSet<TabId>()
        unique.addAll(order)
        unique.addAll(TabId.ordered)
        return unique.toList()
    }

    private fun parseStoredHttpsOrNull(stored: String?): String? {
        val candidate = stored?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val uri = runCatching { Uri.parse(candidate) }.getOrNull() ?: return null
        return if (UrlValidator.isHttps(uri) && !uri.host.isNullOrBlank()) candidate else null
    }
}

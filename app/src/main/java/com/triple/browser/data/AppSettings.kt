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
    val lastUrls: Map<TabId, String> = emptyMap(),
    val desktopModes: Map<TabId, Boolean> = TabId.ordered.associateWith { false },
    val keepScreenOn: Boolean = false,
    val customTabEnabled: Boolean = false,
    val customTabName: String = TabId.CUSTOM.displayName,
    val tabOrder: List<TabId> = TabId.ordered,
    val hiddenTabs: Set<TabId> = emptySet()
) {
    fun urlFor(tabId: TabId): String = urls[tabId] ?: tabId.defaultUrl

    fun resumeUrlFor(tabId: TabId): String =
        lastUrls[tabId]?.takeIf { it.isNotBlank() } ?: urlFor(tabId)

    fun isDesktopMode(tabId: TabId): Boolean = desktopModes[tabId] ?: false

    fun labelFor(tabId: TabId): String {
        if (tabId == TabId.CUSTOM) {
            return customTabName.trim().ifBlank { TabId.CUSTOM.displayName }
        }
        return tabId.displayName
    }

    fun isTabVisible(tabId: TabId): Boolean {
        if (tabId == TabId.CUSTOM && !customTabEnabled) return false
        return tabId !in hiddenTabs
    }

    val visibleTabs: List<TabId>
        get() = tabOrder.filter { isTabVisible(it) }
            .ifEmpty { listOf(TabId.defaultTab) }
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
    fun displayTitle(labelOverride: String = tabId.displayName): String =
        pageTitle.trim().takeIf {
            it.isNotEmpty() && !it.equals("about:blank", ignoreCase = true)
        } ?: labelOverride
}

data class PopupWindowState(
    val title: String = "",
    val currentUrl: String = "",
    val progress: Int = 0,
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

data class WebContextMenuRequest(
    val linkUrl: String? = null,
    val imageUrl: String? = null
)

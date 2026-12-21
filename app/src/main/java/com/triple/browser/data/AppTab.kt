package com.triple.browser.data

import androidx.annotation.DrawableRes
import com.example.R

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
        defaultUrl = "https://antigravity.google.com",
        iconRes = R.drawable.ic_antigravity
    ),
    CUSTOM(
        index = 3,
        displayName = "Custom",
        defaultUrl = "https://www.google.com",
        iconRes = R.drawable.ic_link
    );

    companion object {
        val defaultTab: TabId = GEMINI
        val ordered: List<TabId> = entries.sortedBy { it.index }
        val builtIn: List<TabId> = listOf(GEMINI, AI_STUDIO, ANTIGRAVITY)

        fun fromNameOrNull(name: String): TabId? =
            entries.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
    }
}

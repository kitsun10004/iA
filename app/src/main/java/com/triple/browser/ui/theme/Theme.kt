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

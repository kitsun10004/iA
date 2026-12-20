package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Tracks the active in-app dark mode state so code cards, gradients, and surfaces
 * stay synchronized when the user toggles theme manually inside the app.
 */
val LocalIsDarkTheme = staticCompositionLocalOf { false }

private val StudioLightColorScheme = lightColorScheme(
    primary = SapphirePrimary,
    onPrimary = Color.White,
    primaryContainer = SapphireContainer,
    onPrimaryContainer = SapphireOnContainer,
    secondary = IndigoSecondary,
    onSecondary = Color.White,
    secondaryContainer = IndigoContainer,
    onSecondaryContainer = IndigoOnContainer,
    tertiary = CyanAccent,
    onTertiary = Color.White,
    background = CloudBackground,
    onBackground = SlateInk,
    surface = CloudBackground,
    onSurface = SlateInk,
    surfaceVariant = CloudSurface,
    onSurfaceVariant = SlateSecondary,
    surfaceContainerLowest = CloudCard,
    surfaceContainerLow = CloudSurface,
    surfaceContainer = CloudSurface,
    surfaceContainerHigh = CloudSurfaceHigh,
    surfaceContainerHighest = CloudBorder,
    outline = CloudBorder,
    outlineVariant = Color(0xFFE7EDF6),
    error = ErrorLight,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = Color(0xFF601410)
)

private val StudioDarkColorScheme = darkColorScheme(
    primary = SkyPrimary,
    onPrimary = Color(0xFF062E6F),
    primaryContainer = SkyContainer,
    onPrimaryContainer = SkyOnContainer,
    secondary = VioletSecondary,
    onSecondary = Color(0xFF1E1454),
    secondaryContainer = VioletContainer,
    onSecondaryContainer = VioletOnContainer,
    tertiary = AquaAccent,
    onTertiary = Color(0xFF00363D),
    background = MidnightBackground,
    onBackground = StarlightInk,
    surface = MidnightBackground,
    onSurface = StarlightInk,
    surfaceVariant = MidnightSurface,
    onSurfaceVariant = StarlightSecondary,
    surfaceContainerLowest = Color(0xFF0A0D12),
    surfaceContainerLow = MidnightSurface,
    surfaceContainer = MidnightCard,
    surfaceContainerHigh = MidnightSurfaceHigh,
    surfaceContainerHighest = MidnightBorder,
    outline = MidnightBorder,
    outlineVariant = Color(0xFF1D2330),
    error = ErrorDark,
    onError = Color(0xFF601410),
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFAD2CF)
)

val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun StudioTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) StudioDarkColorScheme else StudioLightColorScheme

    CompositionLocalProvider(LocalIsDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = StudioTypography,
            shapes = StudioShapes,
            content = content
        )
    }
}

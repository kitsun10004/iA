package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val StudioLightColorScheme = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = Color.White,
    primaryContainer = TerracottaContainer,
    onPrimaryContainer = TerracottaOnContainer,
    secondary = StudioCobalt,
    onSecondary = Color.White,
    secondaryContainer = StudioCobaltContainer,
    onSecondaryContainer = StudioCobaltOnContainer,
    tertiary = InkSecondary,
    onTertiary = Color.White,
    background = CreamBackground,
    onBackground = InkPrimary,
    surface = CreamBackground,
    onSurface = InkPrimary,
    surfaceVariant = CreamSurface,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = CreamCard,
    surfaceContainerLow = CreamSurface,
    surfaceContainer = CreamSurface,
    surfaceContainerHigh = CreamSurfaceVariant,
    surfaceContainerHighest = WarmBorder,
    outline = WarmBorder,
    outlineVariant = Color(0xFFECE6DA),
    error = ErrorLight,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = Color(0xFF410E0B)
)

private val StudioDarkColorScheme = darkColorScheme(
    primary = TerracottaDark,
    onPrimary = Color(0xFF2B1209),
    primaryContainer = TerracottaDarkContainer,
    onPrimaryContainer = TerracottaDarkOnContainer,
    secondary = StudioCobaltDark,
    onSecondary = Color(0xFF0E213F),
    secondaryContainer = StudioCobaltDarkContainer,
    onSecondaryContainer = StudioCobaltDarkOnContainer,
    tertiary = ParchmentSecondary,
    onTertiary = ObsidianBackground,
    background = ObsidianBackground,
    onBackground = ParchmentPrimary,
    surface = ObsidianBackground,
    onSurface = ParchmentPrimary,
    surfaceVariant = ObsidianSurface,
    onSurfaceVariant = ParchmentSecondary,
    surfaceContainerLowest = Color(0xFF12110F),
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianSurfaceVariant,
    surfaceContainerHighest = ObsidianBorder,
    outline = ObsidianBorder,
    outlineVariant = Color(0xFF2E2B26),
    error = ErrorDark,
    onError = Color(0xFF601410),
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFF9DEDC)
)

val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun StudioTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) StudioDarkColorScheme else StudioLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}

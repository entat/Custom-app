package com.example.custom.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val TransitLightColors = lightColorScheme(
    primary = TransitPalette.accent,
    onPrimary = TransitPalette.white,
    primaryContainer = TransitPalette.accent,
    onPrimaryContainer = TransitPalette.white,
    secondary = TransitPalette.active,
    onSecondary = TransitPalette.white,
    secondaryContainer = TransitPalette.elevated,
    onSecondaryContainer = TransitPalette.ink,
    tertiary = TransitPalette.accent,
    onTertiary = TransitPalette.white,
    tertiaryContainer = TransitPalette.elevated,
    onTertiaryContainer = TransitPalette.ink,
    background = TransitPalette.screen,
    onBackground = TransitPalette.ink,
    surface = TransitPalette.surface,
    onSurface = TransitPalette.ink,
    surfaceVariant = TransitPalette.elevated,
    onSurfaceVariant = TransitPalette.muted,
    outline = TransitPalette.line,
    outlineVariant = TransitPalette.line,
    error = TransitPalette.warning,
    onError = TransitPalette.white,
    errorContainer = TransitPalette.warning,
    onErrorContainer = TransitPalette.white
)

private val TransitDarkColors = darkColorScheme(
    primary = TransitPalette.accent,
    onPrimary = TransitPalette.white,
    primaryContainer = TransitPalette.accent,
    onPrimaryContainer = TransitPalette.white,
    secondary = TransitPalette.active,
    onSecondary = TransitPalette.white,
    secondaryContainer = TransitPalette.elevated,
    onSecondaryContainer = TransitPalette.ink,
    tertiary = TransitPalette.accent,
    onTertiary = TransitPalette.white,
    tertiaryContainer = TransitPalette.elevated,
    onTertiaryContainer = TransitPalette.ink,
    background = TransitPalette.screen,
    onBackground = TransitPalette.ink,
    surface = TransitPalette.surface,
    onSurface = TransitPalette.ink,
    surfaceVariant = TransitPalette.elevated,
    onSurfaceVariant = TransitPalette.muted,
    outline = TransitPalette.line,
    outlineVariant = TransitPalette.line,
    error = TransitPalette.warning,
    onError = TransitPalette.white,
    errorContainer = TransitPalette.warning,
    onErrorContainer = TransitPalette.white
)

private val TransitShapes = Shapes(
    extraSmall = TransitShape,
    small = TransitShape,
    medium = TransitShape,
    large = TransitShape,
    extraLarge = TransitShape
)

@Composable
fun CustomHubTheme(
    darkTheme: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) TransitDarkColors else TransitLightColors
    MaterialTheme(
        colorScheme = colors,
        shapes = TransitShapes,
        typography = MaterialTheme.typography.copy(
            labelSmall = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.2.sp
            )
        ),
        content = content
    )
}

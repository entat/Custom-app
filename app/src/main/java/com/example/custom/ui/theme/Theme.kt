package com.example.custom.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val TransitLightColors = lightColorScheme(
    primary = TransitPalette.light.accent,
    onPrimary = TransitPalette.light.white,
    primaryContainer = TransitPalette.light.accent,
    onPrimaryContainer = TransitPalette.light.white,
    secondary = TransitPalette.light.active,
    onSecondary = TransitPalette.light.white,
    secondaryContainer = TransitPalette.light.elevated,
    onSecondaryContainer = TransitPalette.light.ink,
    tertiary = TransitPalette.light.accent,
    onTertiary = TransitPalette.light.white,
    tertiaryContainer = TransitPalette.light.elevated,
    onTertiaryContainer = TransitPalette.light.ink,
    background = TransitPalette.light.screen,
    onBackground = TransitPalette.light.ink,
    surface = TransitPalette.light.surface,
    onSurface = TransitPalette.light.ink,
    surfaceVariant = TransitPalette.light.elevated,
    onSurfaceVariant = TransitPalette.light.muted,
    outline = TransitPalette.light.line,
    outlineVariant = TransitPalette.light.line,
    error = TransitPalette.light.warning,
    onError = TransitPalette.light.white,
    errorContainer = TransitPalette.light.warning,
    onErrorContainer = TransitPalette.light.white
)

private val TransitDarkColors = darkColorScheme(
    primary = TransitPalette.dark.accent,
    onPrimary = TransitPalette.dark.white,
    primaryContainer = TransitPalette.dark.elevated,
    onPrimaryContainer = TransitPalette.dark.ink,
    secondary = TransitPalette.dark.active,
    onSecondary = Color(0xFF10251A),
    secondaryContainer = TransitPalette.dark.successSurface,
    onSecondaryContainer = TransitPalette.dark.ink,
    tertiary = TransitPalette.dark.accent,
    onTertiary = Color(0xFF101A2D),
    tertiaryContainer = TransitPalette.dark.elevated,
    onTertiaryContainer = TransitPalette.dark.ink,
    background = TransitPalette.dark.screen,
    onBackground = TransitPalette.dark.ink,
    surface = TransitPalette.dark.surface,
    onSurface = TransitPalette.dark.ink,
    surfaceVariant = TransitPalette.dark.elevated,
    onSurfaceVariant = TransitPalette.dark.muted,
    outline = TransitPalette.dark.line,
    outlineVariant = TransitPalette.dark.line,
    error = TransitPalette.dark.warning,
    onError = Color(0xFF2C0907),
    errorContainer = TransitPalette.dark.warningSurface,
    onErrorContainer = TransitPalette.dark.ink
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
    CompositionLocalProvider(
        LocalTransitColors provides if (darkTheme) TransitPalette.dark else TransitPalette.light
    ) {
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
}

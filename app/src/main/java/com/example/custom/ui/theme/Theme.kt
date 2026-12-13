package com.example.custom.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

// Calm, high-contrast Material 3 palettes tuned for long utility screens.
private val LightColors = lightColorScheme(
    primary = Color(0xFF2F6FED),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDDE8FF),
    onPrimaryContainer = Color(0xFF102A63),
    secondary = Color(0xFF197B74),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD7F3EF),
    onSecondaryContainer = Color(0xFF0D403C),
    tertiary = Color(0xFF7C5CC9),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFEAE2FF),
    onTertiaryContainer = Color(0xFF34245F),
    background = Color(0xFFF6F7FB),
    onBackground = Color(0xFF172033),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF172033),
    surfaceVariant = Color(0xFFEAF0F7),
    onSurfaceVariant = Color(0xFF536178),
    outline = Color(0xFFB8C2D2),
    outlineVariant = Color(0xFFD9E1EC),
    error = Color(0xFFC43D4B),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDDE1),
    onErrorContainer = Color(0xFF671923)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA9C2FF),
    onPrimary = Color(0xFF0D2557),
    primaryContainer = Color(0xFF294A8C),
    onPrimaryContainer = Color(0xFFDDE8FF),
    secondary = Color(0xFF7FD8CE),
    onSecondary = Color(0xFF063B37),
    secondaryContainer = Color(0xFF17544F),
    onSecondaryContainer = Color(0xFFD7F3EF),
    tertiary = Color(0xFFCDB8FF),
    onTertiary = Color(0xFF382465),
    tertiaryContainer = Color(0xFF4E3980),
    onTertiaryContainer = Color(0xFFEAE2FF),
    background = Color(0xFF0C111D),
    onBackground = Color(0xFFF2F5FA),
    surface = Color(0xFF151C2C),
    onSurface = Color(0xFFF2F5FA),
    surfaceVariant = Color(0xFF222C41),
    onSurfaceVariant = Color(0xFFC3CEDF),
    outline = Color(0xFF536178),
    outlineVariant = Color(0xFF303B50),
    error = Color(0xFFFF9AA5),
    onError = Color(0xFF5B111B),
    errorContainer = Color(0xFF7C2530),
    onErrorContainer = Color(0xFFFFDDE1)
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CustomHubTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        shapes = AppShapes,
        content = content
    )
}

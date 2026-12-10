package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = OpticalCyan,
    onPrimary = SlateNavy950,
    primaryContainer = OpticalCyanContainerDark,
    onPrimaryContainer = OpticalCyanContainerLight,
    secondary = LoomAmber,
    onSecondary = SlateNavy950,
    secondaryContainer = LoomAmberContainerDark,
    onSecondaryContainer = LoomAmberContainerLight,
    tertiary = DefectWeavingColor,
    onTertiary = SlateNavy950,
    background = SlateNavy950,
    onBackground = InkLight,
    surface = SlateNavy900,
    onSurface = InkLight,
    surfaceVariant = SlateNavy800,
    onSurfaceVariant = InkMutedLight,
    surfaceContainerLowest = SlateNavy950,
    surfaceContainerLow = SlateNavy900,
    surfaceContainer = SlateNavy800,
    surfaceContainerHigh = SlateNavy700,
    surfaceContainerHighest = SlateNavy600,
    outline = Color(0xFF3B4B66),
    outlineVariant = Color(0xFF232F43),
    error = SignalCrimson,
    onError = Color.White,
    errorContainer = Color(0xFF451215),
    onErrorContainer = Color(0xFFFECACA)
)

private val LightColorScheme = lightColorScheme(
    primary = OpticalCyanDark,
    onPrimary = Color.White,
    primaryContainer = OpticalCyanContainerLight,
    onPrimaryContainer = Color(0xFF003640),
    secondary = LoomAmberDark,
    onSecondary = Color.White,
    secondaryContainer = LoomAmberContainerLight,
    onSecondaryContainer = Color(0xFF451A03),
    tertiary = Color(0xFF0E7490),
    onTertiary = Color.White,
    background = LoomIvory50,
    onBackground = InkDark,
    surface = Color.White,
    onSurface = InkDark,
    surfaceVariant = LoomIvory100,
    onSurfaceVariant = InkMutedDark,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LoomIvory50,
    surfaceContainer = LoomIvory100,
    surfaceContainerHigh = LoomIvory200,
    surfaceContainerHighest = Color(0xFFC9D4E3),
    outline = Color(0xFF94A3B8),
    outlineVariant = Color(0xFFD9E1EC),
    error = SignalCrimsonDark,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

val TexVisionShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun TexVisionTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkTexVisionColors else LightTexVisionColors

    CompositionLocalProvider(LocalTexVisionColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = TexVisionTypography,
            shapes = TexVisionShapes,
            content = content
        )
    }
}

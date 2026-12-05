package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val AuroraVelvetColorScheme = darkColorScheme(
    primary = IndigoPrimary,
    onPrimary = SnowTextPrimary,
    primaryContainer = IndigoDark,
    onPrimaryContainer = SnowTextPrimary,
    secondary = SeafoamCyan,
    onSecondary = Color(0xFF041C18),
    secondaryContainer = OceanBgCardAlt,
    onSecondaryContainer = SnowTextPrimary,
    tertiary = HoneyAmber,
    onTertiary = Color(0xFF1D1202),
    background = OceanBgApp,
    onBackground = SnowTextPrimary,
    surface = OceanBgCard,
    onSurface = SnowTextPrimary,
    surfaceVariant = OceanBgCardAlt,
    onSurfaceVariant = SlateTextSecondary,
    outline = OceanBorderSubtle,
    error = CoralRed,
    onError = SnowTextPrimary
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AuroraVelvetColorScheme,
        typography = Typography,
        content = content
    )
}

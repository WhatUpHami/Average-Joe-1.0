package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val BubbleShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(18.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

private val DeepOceanBubbleColorScheme = darkColorScheme(
    primary = IndigoPrimary,
    onPrimary = SnowTextPrimary,
    primaryContainer = IndigoDark,
    onPrimaryContainer = SnowTextPrimary,
    secondary = SeafoamCyan,
    onSecondary = Color(0xFF051322),
    secondaryContainer = OceanBgCardAlt,
    onSecondaryContainer = SnowTextPrimary,
    tertiary = EmeraldGreen,
    onTertiary = Color(0xFF041812),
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
        colorScheme = DeepOceanBubbleColorScheme,
        typography = Typography,
        shapes = BubbleShapes,
        content = content
    )
}

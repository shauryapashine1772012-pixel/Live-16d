package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val VelvetDarkColorScheme = darkColorScheme(
    primary = CyanPearl,
    onPrimary = OnCyanPearl,
    primaryContainer = CyanContainer,
    onPrimaryContainer = TextPrimary,
    secondary = Orchid,
    onSecondary = OnOrchid,
    secondaryContainer = OrchidContainer,
    onSecondaryContainer = TextPrimary,
    tertiary = AmberSilk,
    onTertiary = OnAmberSilk,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = TextPrimary,
    background = Obsidian,
    onBackground = TextPrimary,
    surface = Plum,
    onSurface = TextPrimary,
    surfaceVariant = PlumHigh,
    onSurfaceVariant = TextSecondary,
    outline = PlumOutline,
    error = CoralAlert,
    onError = TextPrimary
)

val Live16DShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp)
)

@Composable
fun Live16DTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VelvetDarkColorScheme,
        typography = Live16DTypography,
        shapes = Live16DShapes,
        content = content
    )
}

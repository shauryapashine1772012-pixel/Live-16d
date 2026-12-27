package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val HexaDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnElectricCyan,
    primaryContainer = ElectricCyanContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = WarmAmber,
    onSecondary = OnWarmAmber,
    secondaryContainer = WarmAmberContainer,
    onSecondaryContainer = WarmAmber,
    tertiary = StadiumViolet,
    onTertiary = OnStadiumViolet,
    tertiaryContainer = StadiumVioletContainer,
    onTertiaryContainer = StadiumViolet,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SlateSurfaceLow,
    onSurface = TextPrimary,
    surfaceVariant = SlateSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SlateSurfaceLow,
    surfaceContainer = SlateSurface,
    surfaceContainerHigh = SlateSurfaceHigh,
    surfaceContainerHighest = SlateSurfaceHighest,
    outline = SlateOutline,
    outlineVariant = SlateOutlineSubtle,
    error = CoralAlert,
    onError = TextPrimary,
    errorContainer = CoralContainer,
    onErrorContainer = CoralAlert,
)

private val HexaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun Hexa16DTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = HexaDarkColorScheme,
        typography = AppTypography,
        shapes = HexaShapes,
        content = content,
    )
}

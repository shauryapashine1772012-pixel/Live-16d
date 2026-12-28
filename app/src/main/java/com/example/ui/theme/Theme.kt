package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class LiquidGlassTokens(
    val fillTop: Color = GlassFillTop,
    val fillMid: Color = GlassFillMid,
    val fillBottom: Color = GlassFillBottom,
    val rimBright: Color = GlassRimBright,
    val rimSoft: Color = GlassRimSoft,
    val rimShadow: Color = GlassRimShadow,
    val highlightArc: Color = GlassHighlightArc,
    val dockBackground: Color = GlassDockBg,
    val auroraCyan: Color = ElectricCyan,
    val auroraViolet: Color = StadiumViolet,
    val auroraAmber: Color = WarmAmber,
    val auroraEmerald: Color = EmeraldActive,
) {
    fun surfaceBrush(accent: Color? = null): Brush = Brush.linearGradient(
        colors = if (accent != null) {
            listOf(
                accent.copy(alpha = 0.20f),
                fillTop.copy(alpha = 0.14f),
                fillMid,
                fillBottom,
            )
        } else {
            listOf(
                fillTop,
                fillMid,
                fillBottom,
            )
        }
    )

    fun rimBrush(accent: Color? = null): Brush = Brush.linearGradient(
        colors = if (accent != null) {
            listOf(
                Color.White.copy(alpha = 0.62f),
                accent.copy(alpha = 0.62f),
                Color.White.copy(alpha = 0.16f),
                accent.copy(alpha = 0.38f),
            )
        } else {
            listOf(
                rimBright,
                rimSoft,
                rimShadow,
                rimSoft.copy(alpha = 0.28f),
            )
        }
    )
}

val LocalLiquidGlass = staticCompositionLocalOf { LiquidGlassTokens() }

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
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

@Composable
fun Hexa16DTheme(
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalLiquidGlass provides LiquidGlassTokens()) {
        MaterialTheme(
            colorScheme = HexaDarkColorScheme,
            typography = AppTypography,
            shapes = HexaShapes,
            content = content,
        )
    }
}

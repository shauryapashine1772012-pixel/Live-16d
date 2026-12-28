package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.theme.ObsidianBg
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    customWallpaperPath: String = "",
    wallpaperDim: Float = 0.48f,
    content: @Composable BoxScope.() -> Unit,
) {
    val glass = LocalLiquidGlass.current
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_midnight_aurora_wallpaper_1798437449631)
    } else {
        null
    }
    val customFile = remember(customWallpaperPath) {
        customWallpaperPath.takeIf { it.isNotBlank() }?.let { path ->
            File(path).takeIf { it.exists() && it.length() > 0L }
        }
    }
    val wallpaperModel: Any = customFile ?: R.drawable.img_midnight_aurora_wallpaper_1798437449631
    val dim = wallpaperDim.coerceIn(0.15f, 0.85f)

    val transition = rememberInfiniteTransition(label = "liquid_wallpaper_glow")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "glow_phase",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
    ) {
        AsyncImage(
            model = wallpaperModel,
            contentDescription = null,
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                ObsidianBg.copy(alpha = (dim * 1.15f).coerceIn(0.12f, 0.92f)),
                                ObsidianBg.copy(alpha = (dim * 0.72f).coerceIn(0.08f, 0.86f)),
                                ObsidianBg.copy(alpha = (dim * 0.98f).coerceIn(0.12f, 0.90f)),
                                ObsidianBg.copy(alpha = (dim * 1.32f).coerceIn(0.20f, 0.95f)),
                            )
                        )
                    )
                    val p = (sin(pulse.toDouble()).toFloat() * 0.5f + 0.5f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                glass.auroraCyan.copy(alpha = 0.10f + p * 0.06f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.25f, size.height * 0.18f),
                            radius = size.width * 0.72f,
                        ),
                        center = Offset(size.width * 0.25f, size.height * 0.18f),
                        radius = size.width * 0.72f,
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                glass.auroraViolet.copy(alpha = 0.11f + (1f - p) * 0.06f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.80f, size.height * 0.65f),
                            radius = size.width * 0.78f,
                        ),
                        center = Offset(size.width * 0.80f, size.height * 0.65f),
                        radius = size.width * 0.78f,
                    )
                },
        )

        content()
    }
}

@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 28.dp,
    accentBorder: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val glass = LocalLiquidGlass.current
    val shape = RoundedCornerShape(cornerRadius)

    Surface(
        modifier = modifier,
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(width = 1.15.dp, brush = glass.rimBrush(accentBorder)),
    ) {
        Box(
            modifier = Modifier
                .background(glass.surfaceBrush(accentBorder))
                .drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                glass.highlightArc,
                                Color.White.copy(alpha = 0.05f),
                                Color.Transparent,
                            ),
                            startY = 0f,
                            endY = size.height * 0.34f,
                        ),
                        size = Size(size.width, size.height * 0.34f),
                    )
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.60f),
                                (accentBorder ?: glass.auroraCyan).copy(alpha = 0.42f),
                                Color.Transparent,
                            )
                        ),
                        start = Offset(size.width * 0.08f, 1.dp.toPx()),
                        end = Offset(size.width * 0.92f, 1.dp.toPx()),
                        strokeWidth = 1.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                },
            content = content,
        )
    }
}

@Composable
fun StudioSectionCard(
    modifier: Modifier = Modifier,
    accentBorder: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    LiquidGlassSurface(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 28.dp,
        accentBorder = accentBorder,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            content = content,
        )
    }
}

@Composable
fun StudioSectionHeader(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.size(38.dp),
            shape = RoundedCornerShape(13.dp),
            color = accentColor.copy(alpha = 0.18f),
            border = BorderStroke(
                1.dp,
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.50f),
                        accentColor.copy(alpha = 0.42f),
                        Color.Transparent,
                    )
                ),
            ),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun StatusPillBadge(
    label: String,
    active: Boolean,
    activeColor: Color = EmeraldActive,
    modifier: Modifier = Modifier,
) {
    val dotColor = if (active) activeColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = dotColor.copy(alpha = if (active) 0.18f else 0.12f),
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.48f),
                    dotColor.copy(alpha = if (active) 0.58f else 0.28f),
                )
            ),
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (active) dotColor else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun StudioSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true,
    helperText: String? = null,
    testTag: String? = null,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    },
                )
                if (helperText != null) {
                    Text(
                        text = helperText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = accentColor.copy(alpha = if (enabled) 0.16f else 0.06f),
                border = BorderStroke(
                    0.9.dp,
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = if (enabled) 0.42f else 0.12f),
                            accentColor.copy(alpha = if (enabled) 0.46f else 0.12f),
                        )
                    ),
                ),
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (enabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                activeTrackColor = accentColor,
                inactiveTrackColor = Color.White.copy(alpha = 0.15f),
                disabledThumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                disabledActiveTrackColor = Color.White.copy(alpha = 0.2f),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        )
    }
}

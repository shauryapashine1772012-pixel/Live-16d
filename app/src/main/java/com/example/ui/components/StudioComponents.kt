package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
import com.example.audio.AudioDspParams
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StadiumViolet
import com.example.ui.theme.WarmAmber
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * Full-bleed aesthetic Velvet Dusk silk wallpaper backdrop with gentle breathing ambient light
 * and soft plum vignette scrim so every frosted Liquid Glass card glows vividly & reads crisply.
 */
@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    customWallpaperPath: String = "",
    wallpaperDim: Float = 0.48f,
    content: @Composable BoxScope.() -> Unit,
) {
    val glass = LocalLiquidGlass.current
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_aesthetic_wallpaper_1798421395122)
    } else {
        null
    }
    val customFile = androidx.compose.runtime.remember(customWallpaperPath) {
        customWallpaperPath.takeIf { it.isNotBlank() }?.let { path ->
            java.io.File(path).takeIf { it.exists() && it.length() > 0L }
        }
    }
    val wallpaperModel: Any = customFile ?: R.drawable.img_aesthetic_wallpaper_1798421395122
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
        // Custom gallery wallpaper or built-in Velvet Dusk silk wallpaper
        AsyncImage(
            model = wallpaperModel,
            contentDescription = null,
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        // Adjustable velvet vignette scrim + soft breathing pearl/orchid shimmer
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

/**
 * Translucent Liquid Glass container with diagonal frosted sheen, inner top specular
 * meniscus highlight, and crisp iridescent pearl-rose rim border.
 */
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
fun LiveEqualizerBars(
    active: Boolean,
    audioLevel: Float,
    color: Color = ElectricCyan,
    secondaryColor: Color = StadiumViolet,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.5.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        val weights = listOf(0.55f, 0.95f, 0.72f, 1.0f, 0.62f)
        weights.forEachIndexed { idx, w ->
            val h = if (active) {
                val boost = (0.35f + audioLevel * 0.65f) * w
                (6f + boost * 19f).dp
            } else {
                (4f + (idx % 2) * 2.5f).dp
            }
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(h)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (active) {
                            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.92f), color, secondaryColor))
                        } else {
                            Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.28f),
                                    Color.White.copy(alpha = 0.08f),
                                )
                            )
                        }
                    ),
            )
        }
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

/**
 * Upgraded Celestial Acoustic Sphere 16D Soundstage graph:
 * - Smoked rose-plum glass lens with specular upper crescent
 * - 3D tilted holographic orbital rings for true 16D depth perception
 * - Rotating outer degree bezel with 32 micro-ticks & major compass markers
 * - Smooth glowing comet arc sweeping behind the orbiting sound orb
 * - Pulsing soundwave ripple expanding from the orb & dynamic L/R ear-level indicators
 * - Pure scroll-safe display (no accidental touch-to-lock interruption)
 */
@Composable
fun OrbitalSoundstageCanvas(
    params: AudioDspParams,
    orbitAngleRad: Float,
    audioLevel: Float,
    isLive: Boolean,
    modifier: Modifier = Modifier,
) {
    val roseGold = ElectricCyan
    val orchid = StadiumViolet
    val champagne = WarmAmber

    val panRaw = sin(orbitAngleRad.toDouble()).toFloat() * (if (params.orbitEnabled) params.orbitDepth else 0f)
    val leftActive = (0.5f - panRaw * 0.5f).coerceIn(0f, 1f)
    val rightActive = (0.5f + panRaw * 0.5f).coerceIn(0f, 1f)

    val anim = rememberInfiniteTransition(label = "soundstage_fx")
    val wavePulse by anim.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orb_ripple",
    )
    val slowSpin by anim.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 36000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "bezel_spin",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.02f),
        shape = RoundedCornerShape(32.dp),
        color = Color.Transparent,
        border = BorderStroke(
            width = 1.25.dp,
            brush = Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.58f),
                    roseGold.copy(alpha = if (isLive) 0.58f else 0.28f),
                    Color.White.copy(alpha = 0.12f),
                    orchid.copy(alpha = 0.48f),
                )
            ),
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            orchid.copy(alpha = if (isLive) 0.26f + params.stadiumMix * 0.12f else 0.12f),
                            roseGold.copy(alpha = if (isLive) 0.12f else 0.04f),
                            Color(0x9E100516),
                        )
                    )
                ),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxR = min(size.width, size.height) * 0.415f
                val orbitR = maxR * (0.44f + params.orbitDepth * 0.46f)
                val nodeX = center.x + sin(orbitAngleRad.toDouble()).toFloat() * orbitR
                val nodeY = center.y - cos(orbitAngleRad.toDouble()).toFloat() * orbitR
                val nodePos = Offset(nodeX, nodeY)

                // Soft directional spotlight glow cast by the orbiting sound orb
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            roseGold.copy(alpha = if (isLive) 0.30f else 0.12f),
                            orchid.copy(alpha = if (isLive) 0.12f else 0.04f),
                            Color.Transparent,
                        ),
                        center = nodePos,
                        radius = maxR * 0.95f,
                    ),
                    radius = maxR * 0.95f,
                    center = nodePos,
                )

                // Smoked sphere glass lens dome fill
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x552E143A),
                            Color(0x8814071A),
                            Color(0xAA0C0410),
                        ),
                        center = Offset(center.x - maxR * 0.25f, center.y - maxR * 0.3f),
                        radius = maxR * 1.35f,
                    ),
                    radius = maxR,
                    center = center,
                )

                // Curved glossy specular glare arc along the top-left of the glass dome
                drawArc(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.24f),
                            Color.Transparent,
                        ),
                        startY = center.y - maxR,
                        endY = center.y - maxR * 0.1f,
                    ),
                    startAngle = 202f,
                    sweepAngle = 136f,
                    useCenter = false,
                    topLeft = Offset(center.x - maxR * 0.93f, center.y - maxR * 0.93f),
                    size = Size(maxR * 1.86f, maxR * 1.86f),
                    style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round),
                )

                // Outer precision bezel ring + shimmering iridescent stroke
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            roseGold.copy(alpha = 0.65f),
                            Color.White.copy(alpha = 0.45f),
                            orchid.copy(alpha = 0.62f),
                            champagne.copy(alpha = 0.45f),
                            roseGold.copy(alpha = 0.65f),
                        ),
                        center = center,
                    ),
                    radius = maxR,
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )

                // Slowly rotating 32-tick astrolabe ring outside the sphere
                rotate(degrees = if (isLive) slowSpin else 0f, pivot = center) {
                    for (i in 0 until 32) {
                        val theta = (i / 32.0) * 2.0 * PI
                        val isMajor = i % 4 == 0
                        val inner = maxR * if (isMajor) 0.90f else 0.95f
                        val outer = maxR * if (isMajor) 1.04f else 1.00f
                        drawLine(
                            color = when {
                                isMajor && i % 8 == 0 -> roseGold.copy(alpha = 0.85f)
                                isMajor -> orchid.copy(alpha = 0.65f)
                                else -> Color.White.copy(alpha = 0.22f)
                            },
                            start = Offset(
                                center.x + sin(theta).toFloat() * inner,
                                center.y - cos(theta).toFloat() * inner,
                            ),
                            end = Offset(
                                center.x + sin(theta).toFloat() * outer,
                                center.y - cos(theta).toFloat() * outer,
                            ),
                            strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }

                // Delicate cross-axis starburst rays
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.18f), Color.Transparent),
                        startX = center.x - maxR,
                        endX = center.x + maxR,
                    ),
                    start = Offset(center.x - maxR, center.y),
                    end = Offset(center.x + maxR, center.y),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    brush = Brush.verticalGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.18f), Color.Transparent),
                        startY = center.y - maxR,
                        endY = center.y + maxR,
                    ),
                    start = Offset(center.x, center.y - maxR),
                    end = Offset(center.x, center.y + maxR),
                    strokeWidth = 1.dp.toPx(),
                )

                // 3D tilted dual elliptical orbital planes for authentic 16D holographic feel
                rotate(degrees = 24f, pivot = center) {
                    drawOval(
                        color = orchid.copy(alpha = if (isLive) 0.26f else 0.12f),
                        topLeft = Offset(center.x - orbitR, center.y - orbitR * 0.40f),
                        size = Size(orbitR * 2f, orbitR * 0.80f),
                        style = Stroke(width = 1.2.dp.toPx()),
                    )
                }
                rotate(degrees = -24f, pivot = center) {
                    drawOval(
                        color = roseGold.copy(alpha = if (isLive) 0.26f else 0.12f),
                        topLeft = Offset(center.x - orbitR, center.y - orbitR * 0.40f),
                        size = Size(orbitR * 2f, orbitR * 0.80f),
                        style = Stroke(width = 1.2.dp.toPx()),
                    )
                }

                // Concentric acoustic zone rings
                listOf(0.30f, 0.58f, 0.86f).forEachIndexed { idx, frac ->
                    drawCircle(
                        color = if (idx == 2) champagne.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.12f),
                        radius = maxR * frac,
                        center = center,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }

                // Active orbit track circle
                drawCircle(
                    color = Color.White.copy(alpha = 0.24f),
                    radius = orbitR,
                    center = center,
                    style = Stroke(width = 1.6.dp.toPx()),
                )

                // Luminous comet sweep arc trailing behind the orbiting orb
                val orbDegCanvas = Math.toDegrees(orbitAngleRad.toDouble()).toFloat() - 90f
                val trailSweep = 115f
                val trailSteps = 18
                for (s in 0 until trailSteps) {
                    val frac = (s + 1).toFloat() / trailSteps
                    val segStart = orbDegCanvas - trailSweep * (1f - s.toFloat() / trailSteps)
                    val segColor = when {
                        frac > 0.65f -> Color.White.copy(alpha = frac * 0.85f)
                        frac > 0.35f -> roseGold.copy(alpha = frac * 0.72f)
                        else -> orchid.copy(alpha = frac * 0.58f)
                    }
                    drawArc(
                        color = if (isLive) segColor else segColor.copy(alpha = segColor.alpha * 0.45f),
                        startAngle = segStart,
                        sweepAngle = (trailSweep / trailSteps) + 1.5f,
                        useCenter = false,
                        topLeft = Offset(center.x - orbitR, center.y - orbitR),
                        size = Size(orbitR * 2f, orbitR * 2f),
                        style = Stroke(width = (2f + frac * 4.5f).dp.toPx(), cap = StrokeCap.Round),
                    )
                }

                // Sparkling echo ghost beads trailing dynamically with echoDelayMs & feedback
                val echoGhostCount = if (params.echoEnabled) 5 else 2
                val angleStep = (params.echoDelayMs / 1200f) * 0.42f + 0.14f
                for (g in echoGhostCount downTo 1) {
                    val gAngle = orbitAngleRad - g * angleStep
                    val gx = center.x + sin(gAngle.toDouble()).toFloat() * orbitR
                    val gy = center.y - cos(gAngle.toDouble()).toFloat() * orbitR
                    val fade = (1f - g / (echoGhostCount + 1f)) *
                        (if (params.echoEnabled) (0.42f + params.echoFeedback * 0.52f) else 0.25f)
                    val ghostColor = when (g % 3) {
                        0 -> champagne
                        1 -> roseGold
                        else -> orchid
                    }
                    drawCircle(
                        color = ghostColor.copy(alpha = fade * if (isLive) 0.5f else 0.28f),
                        radius = (11f - g * 1.1f).dp.toPx(),
                        center = Offset(gx, gy),
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = fade * if (isLive) 0.85f else 0.42f),
                        radius = (4.2f - g * 0.45f).dp.toPx(),
                        center = Offset(gx, gy),
                    )
                }

                // Glowing spatial ray connecting center listener dome to active sound orb
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            orchid.copy(alpha = 0.22f),
                            roseGold.copy(alpha = if (isLive) 0.85f else 0.45f),
                            Color.White,
                        ),
                        start = center,
                        end = nodePos,
                    ),
                    start = center,
                    end = nodePos,
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round,
                )

                // Expanding soundwave ripple ring around active orb when live
                if (isLive) {
                    val rippleR = (14f + wavePulse * 34f + audioLevel * 10f).dp.toPx()
                    drawCircle(
                        color = roseGold.copy(alpha = (1f - wavePulse) * 0.65f),
                        radius = rippleR,
                        center = nodePos,
                        style = Stroke(width = 1.6.dp.toPx()),
                    )
                }

                // Center luxury glass listener medallion with headphones & soundwave core
                val headR = 23.dp.toPx() + audioLevel * 4.dp.toPx()
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.34f),
                            roseGold.copy(alpha = 0.24f),
                            Color(0xDD1A0820),
                        ),
                        center = Offset(center.x - headR * 0.3f, center.y - headR * 0.35f),
                        radius = headR * 1.45f,
                    ),
                    radius = headR,
                    center = center,
                )
                drawCircle(
                    brush = Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.85f), roseGold, orchid),
                    ),
                    radius = headR,
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )

                // Stylized headphone headband arc over center listener
                drawArc(
                    color = Color.White.copy(alpha = if (isLive) 0.92f else 0.60f),
                    startAngle = 195f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(center.x - headR * 0.56f, center.y - headR * 0.54f),
                    size = Size(headR * 1.12f, headR * 1.12f),
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
                )
                // Headphone earcups pulsing with stereo L/R balance
                drawRoundRect(
                    color = roseGold.copy(alpha = 0.45f + leftActive * 0.55f),
                    topLeft = Offset(center.x - headR * 0.68f, center.y - 3.dp.toPx()),
                    size = Size(5.5.dp.toPx(), 13.dp.toPx()),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )
                drawRoundRect(
                    color = roseGold.copy(alpha = 0.45f + rightActive * 0.55f),
                    topLeft = Offset(center.x + headR * 0.68f - 5.5.dp.toPx(), center.y - 3.dp.toPx()),
                    size = Size(5.5.dp.toPx(), 13.dp.toPx()),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )
                // Mini equalizer pulse bars inside listener dome
                val eqHeights = floatArrayOf(0.45f, 0.90f, 0.60f)
                eqHeights.forEachIndexed { idx, frac ->
                    val bx = center.x + (idx - 1) * 5.dp.toPx()
                    val halfH = (4f + frac * (if (isLive) 5f + audioLevel * 4f else 1.5f)).dp.toPx()
                    drawLine(
                        color = if (isLive) champagne else Color.White.copy(alpha = 0.45f),
                        start = Offset(bx, center.y + 4.dp.toPx() - halfH * 0.5f),
                        end = Offset(bx, center.y + 4.dp.toPx() + halfH * 0.5f),
                        strokeWidth = 2.3.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                // Active luminous Vocal orbiting acoustic pearl orb (primary side)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.92f),
                            roseGold.copy(alpha = 0.72f),
                            orchid.copy(alpha = 0.25f),
                            Color.Transparent,
                        ),
                        center = nodePos,
                        radius = (26f + audioLevel * 10f).dp.toPx(),
                    ),
                    radius = (26f + audioLevel * 10f).dp.toPx(),
                    center = nodePos,
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White, roseGold, orchid),
                        center = Offset(nodePos.x - 3.dp.toPx(), nodePos.y - 3.dp.toPx()),
                        radius = 13.dp.toPx(),
                    ),
                    radius = 11.5.dp.toPx(),
                    center = nodePos,
                )
                drawCircle(
                    color = Color.White,
                    radius = 3.5.dp.toPx(),
                    center = Offset(nodePos.x - 3.dp.toPx(), nodePos.y - 3.dp.toPx()),
                )

                // Opposite-side Bass & Low-Mid orb (180° opposite when Split-Band 16D is enabled!)
                if (params.splitBandEnabled && params.splitBandSeparation > 0.02f) {
                    val bassAngle = orbitAngleRad + PI.toFloat()
                    val bassX = center.x + sin(bassAngle.toDouble()).toFloat() * orbitR
                    val bassY = center.y - cos(bassAngle.toDouble()).toFloat() * orbitR
                    val bassPos = Offset(bassX, bassY)

                    drawLine(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                champagne.copy(alpha = 0.16f),
                                champagne.copy(alpha = if (isLive) 0.72f else 0.35f),
                            ),
                            start = center,
                            end = bassPos,
                        ),
                        start = center,
                        end = bassPos,
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    if (isLive) {
                        val bassRippleR = (11f + ((wavePulse + 0.5f) % 1f) * 26f).dp.toPx()
                        drawCircle(
                            color = champagne.copy(alpha = (1f - ((wavePulse + 0.5f) % 1f)) * 0.55f),
                            radius = bassRippleR,
                            center = bassPos,
                            style = Stroke(width = 1.4.dp.toPx()),
                        )
                    }
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                champagne.copy(alpha = 0.85f),
                                champagne.copy(alpha = 0.30f),
                                Color.Transparent,
                            ),
                            center = bassPos,
                            radius = (22f + audioLevel * 10f).dp.toPx(),
                        ),
                        radius = (22f + audioLevel * 10f).dp.toPx(),
                        center = bassPos,
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White, champagne, Color(0xFFB36B1E)),
                            center = Offset(bassPos.x - 2.5.dp.toPx(), bassPos.y - 2.5.dp.toPx()),
                            radius = 11.dp.toPx(),
                        ),
                        radius = 9.5.dp.toPx(),
                        center = bassPos,
                    )
                }
            }

            // Glass compass labels with live Vocal vs Bass/Low-Mid dominance
            val showSplit = params.splitBandEnabled && params.splitBandSeparation > 0.02f
            val vocalOnRight = panRaw >= 0f
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0x6616071C),
                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.22f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp),
            ) {
                Text(
                    text = if (showSplit) "VOCAL ↔ BASS 16D" else "FRONT • 0°",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0x6616071C),
                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.18f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp),
            ) {
                Text(
                    text = "REAR • 180°",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
            val leftTint = if (showSplit) (if (vocalOnRight) champagne else roseGold) else roseGold
            val rightTint = if (showSplit) (if (vocalOnRight) roseGold else champagne) else roseGold
            Surface(
                shape = RoundedCornerShape(50),
                color = leftTint.copy(alpha = 0.16f + (if (showSplit) 0.24f else leftActive * 0.26f)),
                border = BorderStroke(0.9.dp, leftTint.copy(alpha = 0.45f + abs(panRaw) * 0.45f)),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 10.dp),
            ) {
                Text(
                    text = if (showSplit && abs(panRaw) > 0.18f) {
                        if (vocalOnRight) "L • LOW" else "L • VOC"
                    } else {
                        "L"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = rightTint.copy(alpha = 0.16f + (if (showSplit) 0.24f else rightActive * 0.26f)),
                border = BorderStroke(0.9.dp, rightTint.copy(alpha = 0.45f + abs(panRaw) * 0.45f)),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp),
            ) {
                Text(
                    text = if (showSplit && abs(panRaw) > 0.18f) {
                        if (vocalOnRight) "R • VOC" else "R • LOW"
                    } else {
                        "R"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/**
 * Liquid Glass impulse response envelope visualizer tuned to Velvet Dusk accents.
 */
@Composable
fun DecayImpulseCanvas(
    params: AudioDspParams,
    modifier: Modifier = Modifier,
) {
    val roseGold = ElectricCyan
    val champagne = WarmAmber
    val orchid = StadiumViolet
    val gridColor = Color.White

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(132.dp),
        shape = RoundedCornerShape(22.dp),
        color = Color(0x66120617),
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.42f),
                    orchid.copy(alpha = 0.32f),
                    Color.White.copy(alpha = 0.08f),
                )
            ),
        ),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 14.dp),
        ) {
            val w = size.width
            val h = size.height
            val baseY = h * 0.90f
            val maxAmp = h * 0.78f

            listOf(0.25f, 0.55f, 0.90f).forEach { frac ->
                drawLine(
                    color = gridColor.copy(alpha = 0.14f),
                    start = Offset(0f, h * frac),
                    end = Offset(w, h * frac),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            val windowMs = maxOf(2200f, params.decayTimeMs * 1.12f)
            val preDelayX = (params.preDelayMs / windowMs) * w

            val fillPath = Path().apply {
                moveTo(preDelayX, baseY)
                val steps = 60
                for (i in 0..steps) {
                    val tFrac = i / steps.toFloat()
                    val tMs = tFrac * windowMs
                    if (tMs >= params.preDelayMs) {
                        val elapsed = (tMs - params.preDelayMs).coerceAtLeast(0f)
                        val decayNorm = elapsed / params.decayTimeMs.coerceAtLeast(100f)
                        val amp = exp((-3.2f * decayNorm).toDouble()).toFloat() *
                            (0.28f + params.stadiumMix * 0.62f + params.roomLevel * 0.22f).coerceAtMost(1f)
                        lineTo(tFrac * w, baseY - amp * maxAmp)
                    }
                }
                lineTo(w, baseY)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        orchid.copy(alpha = 0.58f),
                        roseGold.copy(alpha = 0.22f),
                        Color.Transparent,
                    )
                ),
            )

            val strokePath = Path().apply {
                var started = false
                val steps = 60
                for (i in 0..steps) {
                    val tFrac = i / steps.toFloat()
                    val tMs = tFrac * windowMs
                    if (tMs >= params.preDelayMs) {
                        val elapsed = (tMs - params.preDelayMs).coerceAtLeast(0f)
                        val decayNorm = elapsed / params.decayTimeMs.coerceAtLeast(100f)
                        val amp = exp((-3.2f * decayNorm).toDouble()).toFloat() *
                            (0.28f + params.stadiumMix * 0.62f + params.roomLevel * 0.22f).coerceAtMost(1f)
                        val y = baseY - amp * maxAmp
                        if (!started) {
                            moveTo(tFrac * w, y)
                            started = true
                        } else {
                            lineTo(tFrac * w, y)
                        }
                    }
                }
            }
            drawPath(
                path = strokePath,
                brush = Brush.horizontalGradient(listOf(roseGold, orchid)),
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
            )

            val erStrength = params.roomLevel * 0.55f + params.earlyReflections * 0.45f
            listOf(0.01f, 0.025f, 0.044f, 0.068f).forEachIndexed { idx, frac ->
                val x = (preDelayX + w * frac).coerceAtMost(w)
                val spikeH = maxAmp * erStrength * (0.85f - idx * 0.16f)
                drawLine(
                    color = roseGold.copy(alpha = 0.90f),
                    start = Offset(x, baseY),
                    end = Offset(x, baseY - spikeH),
                    strokeWidth = 2.4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            drawLine(
                color = Color.White,
                start = Offset(2.dp.toPx(), baseY),
                end = Offset(2.dp.toPx(), baseY - maxAmp),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )

            if (params.echoEnabled && params.echoMix > 0.02f) {
                var tapAmp = params.echoMix * 0.92f
                var tapTimeMs = params.echoDelayMs
                var tapCount = 0
                while (tapTimeMs < windowMs && tapCount < 10 && tapAmp > 0.04f) {
                    val tx = (tapTimeMs / windowMs) * w
                    drawLine(
                        color = champagne.copy(alpha = (0.48f + tapAmp * 0.52f).coerceIn(0f, 1f)),
                        start = Offset(tx, baseY),
                        end = Offset(tx, baseY - tapAmp * maxAmp),
                        strokeWidth = 2.8.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 3.2.dp.toPx(),
                        center = Offset(tx, baseY - tapAmp * maxAmp),
                    )
                    tapAmp *= params.echoFeedback.coerceIn(0f, 0.92f)
                    tapTimeMs += params.echoDelayMs
                    tapCount++
                }
            }
        }
    }
}

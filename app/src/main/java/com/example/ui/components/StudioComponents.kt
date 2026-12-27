package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.AudioDspParams
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.StadiumViolet
import com.example.ui.theme.WarmAmber
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

@Composable
fun StudioSectionCard(
    modifier: Modifier = Modifier,
    accentBorder: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val borderBrush = if (accentBorder != null) {
        Brush.linearGradient(
            colors = listOf(
                accentBorder.copy(alpha = 0.55f),
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                accentBorder.copy(alpha = 0.18f),
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.10f),
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f),
                Color.White.copy(alpha = 0.03f),
            )
        )
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        border = BorderStroke(width = 1.dp, brush = borderBrush),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
                            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.90f),
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                content = content,
            )
        }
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
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        val weights = listOf(0.55f, 0.95f, 0.70f, 1.0f, 0.60f)
        weights.forEachIndexed { idx, w ->
            val h = if (active) {
                val boost = (0.35f + audioLevel * 0.65f) * w
                (6f + boost * 18f).dp
            } else {
                (4f + (idx % 2) * 2f).dp
            }
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height(h)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (active) {
                            Brush.verticalGradient(listOf(color, secondaryColor))
                        } else {
                            Brush.verticalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f),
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
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accentColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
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
    val dotColor = if (active) activeColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = dotColor.copy(alpha = if (active) 0.16f else 0.10f),
        border = BorderStroke(1.dp, dotColor.copy(alpha = if (active) 0.45f else 0.22f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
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
                fontWeight = FontWeight.SemiBold,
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = accentColor.copy(alpha = if (enabled) 0.13f else 0.06f),
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (enabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                disabledThumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                disabledActiveTrackColor = MaterialTheme.colorScheme.outline,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        )
    }
}

/**
 * Interactive 16D orbital soundstage radar canvas.
 * Drag or tap anywhere inside the ring to manually position the sound source around the listener.
 */
@Composable
fun OrbitalSoundstageCanvas(
    params: AudioDspParams,
    orbitAngleRad: Float,
    audioLevel: Float,
    isLive: Boolean,
    onManualAngleChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cyan = ElectricCyan
    val violet = StadiumViolet
    val amber = WarmAmber
    val bgColor = MaterialTheme.colorScheme.surfaceContainerLowest
    val ringColor = MaterialTheme.colorScheme.outline

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.12f)
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        violet.copy(alpha = if (isLive) 0.16f + params.stadiumMix * 0.12f else 0.07f),
                        cyan.copy(alpha = if (isLive) 0.08f else 0.03f),
                        bgColor,
                    )
                )
            )
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val deg = Math.toDegrees(atan2((offset.x - cx).toDouble(), (cy - offset.y).toDouble())).toFloat()
                    onManualAngleChange(deg)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val pos = change.position
                    val deg = Math.toDegrees(atan2((pos.x - cx).toDouble(), (cy - pos.y).toDouble())).toFloat()
                    onManualAngleChange(deg)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = min(size.width, size.height) * 0.43f
            val orbitR = maxR * (0.45f + params.orbitDepth * 0.48f)

            // Ambient stadium decay aura
            val auraScale = 0.72f + (params.decayTimeMs / 20000f) * 0.35f + audioLevel * 0.15f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        violet.copy(alpha = if (isLive) 0.22f * params.stadiumMix else 0.08f),
                        cyan.copy(alpha = if (isLive) 0.10f else 0.02f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = maxR * auraScale * 1.15f,
                ),
                radius = maxR * auraScale * 1.15f,
                center = center,
            )

            // Crosshair grid lines
            drawLine(
                color = ringColor.copy(alpha = 0.35f),
                start = Offset(center.x - maxR, center.y),
                end = Offset(center.x + maxR, center.y),
                strokeWidth = 1.dp.toPx(),
            )
            drawLine(
                color = ringColor.copy(alpha = 0.35f),
                start = Offset(center.x, center.y - maxR),
                end = Offset(center.x, center.y + maxR),
                strokeWidth = 1.dp.toPx(),
            )

            // 16D radial tick marks (16 compass directions around the listener)
            for (i in 0 until 16) {
                val theta = (i / 16.0) * 2.0 * PI
                val inner = maxR * if (i % 4 == 0) 0.86f else 0.93f
                val outer = maxR * 1.01f
                drawLine(
                    color = if (i % 4 == 0) cyan.copy(alpha = 0.55f) else ringColor.copy(alpha = 0.42f),
                    start = Offset(center.x + sin(theta).toFloat() * inner, center.y - cos(theta).toFloat() * inner),
                    end = Offset(center.x + sin(theta).toFloat() * outer, center.y - cos(theta).toFloat() * outer),
                    strokeWidth = if (i % 4 == 0) 2.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            // Concentric acoustic space rings
            listOf(0.32f, 0.62f, 0.88f, 1.0f).forEachIndexed { idx, frac ->
                drawCircle(
                    color = if (idx == 2) cyan.copy(alpha = 0.24f) else ringColor.copy(alpha = 0.30f),
                    radius = maxR * frac,
                    center = center,
                    style = Stroke(width = if (idx == 2) 1.5.dp.toPx() else 1.dp.toPx()),
                )
            }

            // Active orbit path circle
            drawCircle(
                color = (if (isLive) cyan else violet).copy(alpha = 0.22f),
                radius = orbitR,
                center = center,
                style = Stroke(width = 1.6.dp.toPx()),
            )

            // Trailing echo ghost nodes
            val echoGhostCount = if (params.echoEnabled) 5 else 2
            val angleStep = (params.echoDelayMs / 1200f) * 0.45f + 0.14f
            for (g in echoGhostCount downTo 1) {
                val gAngle = orbitAngleRad - g * angleStep
                val gx = center.x + sin(gAngle.toDouble()).toFloat() * orbitR
                val gy = center.y - cos(gAngle.toDouble()).toFloat() * orbitR
                val fade = (1f - g / (echoGhostCount + 1f)) *
                    (if (params.echoEnabled) (0.28f + params.echoFeedback * 0.55f) else 0.2f)
                val ghostColor = if (g % 2 == 0) violet else amber
                drawCircle(
                    color = ghostColor.copy(alpha = fade * if (isLive) 1f else 0.55f),
                    radius = (11f - g * 1.2f).dp.toPx(),
                    center = Offset(gx, gy),
                )
            }

            // Sound beam from listener head to orbiting node
            val nodeX = center.x + sin(orbitAngleRad.toDouble()).toFloat() * orbitR
            val nodeY = center.y - cos(orbitAngleRad.toDouble()).toFloat() * orbitR
            val nodePos = Offset(nodeX, nodeY)

            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(cyan.copy(alpha = 0.10f), cyan.copy(alpha = if (isLive) 0.72f else 0.35f)),
                    start = center,
                    end = nodePos,
                ),
                start = center,
                end = nodePos,
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // Listener core head & headphones silhouette
            val headR = 16.dp.toPx() + audioLevel * 3.dp.toPx()
            drawCircle(
                color = bgColor,
                radius = headR,
                center = center,
            )
            drawCircle(
                color = cyan.copy(alpha = if (isLive) 0.75f else 0.35f),
                radius = headR,
                center = center,
                style = Stroke(width = 2.dp.toPx()),
            )
            // Left & right ear cups
            drawRoundRect(
                color = cyan.copy(alpha = if (isLive) 0.9f else 0.45f),
                topLeft = Offset(center.x - headR - 5.dp.toPx(), center.y - 6.dp.toPx()),
                size = Size(5.dp.toPx(), 12.dp.toPx()),
                cornerRadius = CornerRadius(3.dp.toPx()),
            )
            drawRoundRect(
                color = cyan.copy(alpha = if (isLive) 0.9f else 0.45f),
                topLeft = Offset(center.x + headR, center.y - 6.dp.toPx()),
                size = Size(5.dp.toPx(), 12.dp.toPx()),
                cornerRadius = CornerRadius(3.dp.toPx()),
            )

            // Active 16D orbiting acoustic orb
            drawCircle(
                color = cyan.copy(alpha = if (isLive) 0.28f else 0.14f),
                radius = (24f + audioLevel * 10f).dp.toPx(),
                center = nodePos,
            )
            drawCircle(
                color = cyan,
                radius = 10.dp.toPx(),
                center = nodePos,
            )
            drawCircle(
                color = Color.White,
                radius = 4.dp.toPx(),
                center = nodePos,
            )
        }

        // Spatial axis labels (Front / Rear / L / R)
        Text(
            text = "FRONT • 0°",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 10.dp),
        )
        Text(
            text = "REAR • 180°",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp),
        )
        Text(
            text = "L",
            style = MaterialTheme.typography.labelMedium,
            color = ElectricCyan.copy(alpha = 0.7f),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 12.dp),
        )
        Text(
            text = "R",
            style = MaterialTheme.typography.labelMedium,
            color = ElectricCyan.copy(alpha = 0.7f),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp),
        )
    }
}

/**
 * Real-time impulse response envelope visualizing:
 * - Pre-delay gap (ms)
 * - Early Room Reflections cluster
 * - Exponential Stadium Reverb decay tail (RT60 in seconds)
 * - Discrete Echo Feedback taps spaced by echoDelayMs
 */
@Composable
fun DecayImpulseCanvas(
    params: AudioDspParams,
    modifier: Modifier = Modifier,
) {
    val cyan = ElectricCyan
    val amber = WarmAmber
    val violet = StadiumViolet
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(128.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .padding(horizontal = 12.dp, vertical = 14.dp),
    ) {
        val w = size.width
        val h = size.height
        val baseY = h * 0.90f
        val maxAmp = h * 0.78f

        // Subtle horizontal guide lines
        listOf(0.25f, 0.55f, 0.90f).forEach { frac ->
            drawLine(
                color = gridColor.copy(alpha = 0.55f),
                start = Offset(0f, h * frac),
                end = Offset(w, h * frac),
                strokeWidth = 1.dp.toPx(),
            )
        }

        // Fixed time window scales cleanly with decay time (min 2s, max 20s)
        val windowMs = maxOf(2200f, params.decayTimeMs * 1.12f)
        val preDelayX = (params.preDelayMs / windowMs) * w

        // Exponential reverb decay envelope fill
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
                    violet.copy(alpha = 0.48f),
                    cyan.copy(alpha = 0.14f),
                    Color.Transparent,
                )
            ),
        )

        // Crisp envelope stroke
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
            color = violet,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
        )

        // Early room reflections spikes
        val erStrength = params.roomLevel * 0.55f + params.earlyReflections * 0.45f
        listOf(0.01f, 0.025f, 0.044f, 0.068f).forEachIndexed { idx, frac ->
            val x = (preDelayX + w * frac).coerceAtMost(w)
            val spikeH = maxAmp * erStrength * (0.85f - idx * 0.16f)
            drawLine(
                color = cyan.copy(alpha = 0.85f),
                start = Offset(x, baseY),
                end = Offset(x, baseY - spikeH),
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        // Direct impulse spike at t=0
        drawLine(
            color = Color.White,
            start = Offset(2.dp.toPx(), baseY),
            end = Offset(2.dp.toPx(), baseY - maxAmp),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round,
        )

        // Echo delay feedback taps
        if (params.echoEnabled && params.echoMix > 0.02f) {
            var tapAmp = params.echoMix * 0.92f
            var tapTimeMs = params.echoDelayMs
            var tapCount = 0
            while (tapTimeMs < windowMs && tapCount < 10 && tapAmp > 0.04f) {
                val tx = (tapTimeMs / windowMs) * w
                drawLine(
                    color = amber.copy(alpha = (0.4f + tapAmp * 0.6f).coerceIn(0f, 1f)),
                    start = Offset(tx, baseY),
                    end = Offset(tx, baseY - tapAmp * maxAmp),
                    strokeWidth = 2.8.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = amber,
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

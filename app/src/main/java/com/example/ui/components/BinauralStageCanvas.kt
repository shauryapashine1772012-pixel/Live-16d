package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.BinauralTelemetry
import com.example.audio.MotionPattern
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StadiumViolet
import com.example.ui.theme.WarmAmber
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Interactive 3D/16D Holographic Soundstage Sphere.
 * Displays real-time binaural azimuth, elevation, ITD microsecond cue, L/R ear energy,
 * and allows dragging/tapping anywhere around the head to position sound manually.
 */
@Composable
fun BinauralStageCanvas(
    telemetry: BinauralTelemetry,
    pattern: MotionPattern,
    enabled: Boolean,
    isPlaying: Boolean,
    depth: Float,
    elevationRange: Float,
    onManualDrag: (azimuthDeg: Float, elevationDeg: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestOnManualDrag by rememberUpdatedState(onManualDrag)
    val latestElev by rememberUpdatedState(telemetry.elevationDeg)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.12f)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dx = offset.x - cx
                        val dy = offset.y - cy
                        val azDeg = Math.toDegrees(atan2(dx.toDouble(), (-dy).toDouble())).toFloat()
                        val distNorm = (sqrt(dx * dx + dy * dy) / (minOf(size.width, size.height) * 0.42f)).coerceIn(0f, 1.2f)
                        val elDeg = ((1f - distNorm.coerceAtMost(1f)) * 45f - 5f).coerceIn(-40f, 55f)
                        latestOnManualDrag(azDeg, elDeg)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dx = change.position.x - cx
                        val dy = change.position.y - cy
                        val azDeg = Math.toDegrees(atan2(dx.toDouble(), (-dy).toDouble())).toFloat()
                        val distNorm = (sqrt(dx * dx + dy * dy) / (minOf(size.width, size.height) * 0.42f)).coerceIn(0f, 1.2f)
                        val elDeg = ((1f - distNorm.coerceAtMost(1f)) * 42f).coerceIn(-35f, 55f)
                        latestOnManualDrag(azDeg, if (distNorm < 0.25f) 50f else elDeg.coerceAtLeast(latestElev * 0.2f))
                    }
                }
                .testTag("binaural_stage_canvas"),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val center = Offset(cx, cy)
                val maxR = minOf(size.width, size.height) * 0.43f
                val orbitR = maxR * (0.58f + 0.36f * depth.coerceIn(0.1f, 1f))

                // Soft atmospheric core aura
                val auraColor = if (enabled) {
                    if (isPlaying) ElectricCyan else StadiumViolet
                } else {
                    Color.White
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            auraColor.copy(alpha = if (isPlaying && enabled) 0.19f else 0.10f),
                            StadiumViolet.copy(alpha = if (enabled) 0.08f else 0.03f),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = maxR * 1.18f,
                    ),
                    radius = maxR * 1.18f,
                    center = center,
                )

                // Concentric distance rings
                val ringDash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 7.dp.toPx()), 0f)
                for (scale in floatArrayOf(0.42f, 0.72f, 1.0f)) {
                    drawCircle(
                        color = Color.White.copy(alpha = if (scale == 1.0f) 0.16f else 0.09f),
                        radius = maxR * scale,
                        center = center,
                        style = Stroke(
                            width = if (scale == 1.0f) 1.2.dp.toPx() else 0.85.dp.toPx(),
                            pathEffect = if (scale == 0.72f) ringDash else null,
                        ),
                    )
                }

                // Crosshair axes (Front/Back, Left/Right)
                drawLine(
                    color = Color.White.copy(alpha = 0.08f),
                    start = Offset(cx, cy - maxR),
                    end = Offset(cx, cy + maxR),
                    strokeWidth = 0.9.dp.toPx(),
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.08f),
                    start = Offset(cx - maxR, cy),
                    end = Offset(cx + maxR, cy),
                    strokeWidth = 0.9.dp.toPx(),
                )

                // Orbit path preview
                drawOrbitPath(
                    center = center,
                    radius = orbitR,
                    pattern = pattern,
                    elevationRange = elevationRange,
                    active = enabled,
                )

                // Listener Head + Ear Level Glow Arcs
                drawListenerHead(
                    center = center,
                    headRadius = maxR * 0.21f,
                    leftLevel = if (isPlaying) telemetry.leftLevel else 0.15f,
                    rightLevel = if (isPlaying) telemetry.rightLevel else 0.15f,
                    enabled = enabled,
                )

                // Active Sound Orb coordinates (0° = top/front, +90° = right ear, ±180° = behind/bottom)
                val azRad = Math.toRadians(telemetry.azimuthDeg.toDouble())
                val elNorm = (telemetry.elevationDeg / 50f).coerceIn(-1f, 1f)
                // Elevation lifts orb subtly upward/inward like a 3D dome projection
                val projectedR = orbitR * (1f - (elNorm.coerceAtLeast(0f) * 0.16f))
                val orbX = cx + (sin(azRad) * projectedR).toFloat()
                val orbY = cy - (cos(azRad) * projectedR).toFloat() - (elNorm * maxR * 0.10f)
                val orbPos = Offset(orbX, orbY)

                // Color encodes front / overhead / behind cues clearly
                val frontMix = ((cos(azRad).toFloat() + 1f) * 0.5f).coerceIn(0f, 1f)
                val baseOrbColor = if (!enabled) {
                    Color.White.copy(alpha = 0.5f)
                } else {
                    val fbColor = lerp(StadiumViolet, ElectricCyan, frontMix)
                    lerp(fbColor, WarmAmber, (elNorm.coerceAtLeast(0f) * 0.72f))
                }

                // Connecting ray from head center to sound orb
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(baseOrbColor.copy(alpha = 0.08f), baseOrbColor.copy(alpha = 0.55f)),
                        start = center,
                        end = orbPos,
                    ),
                    start = center,
                    end = orbPos,
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )

                // Orb outer glow scales slightly with front closeness & height
                val orbScale = 1f + elNorm * 0.22f + (frontMix - 0.5f) * 0.18f
                val glowRadius = 28.dp.toPx() * orbScale
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            baseOrbColor.copy(alpha = if (enabled) 0.55f else 0.18f),
                            baseOrbColor.copy(alpha = if (enabled) 0.16f else 0.04f),
                            Color.Transparent,
                        ),
                        center = orbPos,
                        radius = glowRadius,
                    ),
                    radius = glowRadius,
                    center = orbPos,
                )

                // Orb specular rim & core
                drawCircle(
                    color = baseOrbColor,
                    radius = 10.5.dp.toPx() * orbScale,
                    center = orbPos,
                )
                drawCircle(
                    color = Color.White,
                    radius = 4.5.dp.toPx() * orbScale,
                    center = Offset(orbPos.x - 1.5.dp.toPx(), orbPos.y - 1.5.dp.toPx()),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.72f),
                    radius = 14.dp.toPx() * orbScale,
                    center = orbPos,
                    style = Stroke(width = 1.2.dp.toPx()),
                )
            }

            // Cardinal direction labels
            Text(
                text = "FRONT",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 1.2.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 2.dp),
            )
            Text(
                text = "BEHIND",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 1.2.sp),
                color = StadiumViolet.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp),
            )
            Text(
                text = "L",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = ElectricCyan.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 10.dp),
            )
            Text(
                text = "R",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = WarmAmber.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp),
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Live Acoustic Physics Telemetry Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TelemetryPill(
                label = "POSITION",
                value = telemetry.positionLabel,
                accent = if (enabled) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1.35f),
            )
            TelemetryPill(
                label = "ITD DELAY",
                value = "${telemetry.itdMicros.roundToInt()} µs",
                accent = WarmAmber,
                modifier = Modifier.weight(0.9f),
            )
            TelemetryPill(
                label = "HEIGHT",
                value = "${if (telemetry.elevationDeg >= 0f) "+" else ""}${telemetry.elevationDeg.roundToInt()}°",
                accent = StadiumViolet,
                modifier = Modifier.weight(0.75f),
            )
        }
    }
}

private fun DrawScope.drawOrbitPath(
    center: Offset,
    radius: Float,
    pattern: MotionPattern,
    elevationRange: Float,
    active: Boolean,
) {
    if (pattern == MotionPattern.MANUAL) return

    val path = Path()
    val steps = 96
    for (i in 0..steps) {
        val phi = (2.0 * PI * i) / steps
        val azRad: Double
        val elDeg: Float
        val elAmp = 42f * elevationRange
        when (pattern) {
            MotionPattern.ORBIT_360 -> {
                azRad = phi
                elDeg = (sin(phi * 2.0) * elAmp * 0.45).toFloat()
            }
            MotionPattern.SPIRAL_3D -> {
                azRad = phi
                elDeg = (sin(phi * 0.5) * elAmp * 1.15).toFloat()
            }
            MotionPattern.FIGURE_8 -> {
                azRad = sin(phi) * (PI * 0.88)
                elDeg = (sin(phi * 2.0) * elAmp * 0.72).toFloat()
            }
            MotionPattern.CROSS_WAVE -> {
                azRad = sin(phi) * (PI * 0.58)
                elDeg = (cos(phi * 2.0) * elAmp * 0.30).toFloat()
            }
            MotionPattern.MANUAL -> {
                azRad = 0.0
                elDeg = 0f
            }
        }
        val elNorm = (elDeg / 50f).coerceIn(-1f, 1f)
        val r = radius * (1f - (elNorm.coerceAtLeast(0f) * 0.16f))
        val x = center.x + (sin(azRad) * r).toFloat()
        val y = center.y - (cos(azRad) * r).toFloat() - (elNorm * radius * 0.10f)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }

    drawPath(
        path = path,
        brush = Brush.sweepGradient(
            colors = listOf(
                ElectricCyan.copy(alpha = if (active) 0.52f else 0.18f),
                WarmAmber.copy(alpha = if (active) 0.42f else 0.14f),
                StadiumViolet.copy(alpha = if (active) 0.52f else 0.18f),
                ElectricCyan.copy(alpha = if (active) 0.52f else 0.18f),
            ),
            center = center,
        ),
        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawListenerHead(
    center: Offset,
    headRadius: Float,
    leftLevel: Float,
    rightLevel: Float,
    enabled: Boolean,
) {
    // Nose indicator pointing straight FRONT (top)
    val nosePath = Path().apply {
        moveTo(center.x - headRadius * 0.24f, center.y - headRadius * 0.88f)
        lineTo(center.x, center.y - headRadius * 1.24f)
        lineTo(center.x + headRadius * 0.24f, center.y - headRadius * 0.88f)
        close()
    }
    drawPath(
        path = nosePath,
        color = if (enabled) ElectricCyan.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.28f),
    )

    // Stylized ears reacting to L/R binaural energy
    val earW = headRadius * 0.26f
    val earH = headRadius * 0.58f
    val leftGlow = (0.35f + leftLevel * 0.65f).coerceIn(0.25f, 1f)
    val rightGlow = (0.35f + rightLevel * 0.65f).coerceIn(0.25f, 1f)

    drawRoundRect(
        color = (if (enabled) ElectricCyan else Color.White).copy(alpha = leftGlow),
        topLeft = Offset(center.x - headRadius - earW * 0.65f, center.y - earH * 0.5f),
        size = Size(earW, earH),
        cornerRadius = CornerRadius(earW * 0.5f, earW * 0.5f),
    )
    drawRoundRect(
        color = (if (enabled) WarmAmber else Color.White).copy(alpha = rightGlow),
        topLeft = Offset(center.x + headRadius - earW * 0.35f, center.y - earH * 0.5f),
        size = Size(earW, earH),
        cornerRadius = CornerRadius(earW * 0.5f, earW * 0.5f),
    )

    // Headphone band arc over the head
    drawArc(
        color = Color.White.copy(alpha = 0.48f),
        startAngle = 190f,
        sweepAngle = 160f,
        useCenter = false,
        topLeft = Offset(center.x - headRadius * 1.06f, center.y - headRadius * 0.96f),
        size = Size(headRadius * 2.12f, headRadius * 1.92f),
        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
    )

    // Frosted glass head sphere
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.24f),
                StadiumViolet.copy(alpha = 0.28f),
                Color(0xFF1A0920).copy(alpha = 0.90f),
            ),
            center = Offset(center.x - headRadius * 0.28f, center.y - headRadius * 0.28f),
            radius = headRadius * 1.25f,
        ),
        radius = headRadius,
        center = center,
    )
    drawCircle(
        color = Color.White.copy(alpha = if (enabled) 0.52f else 0.25f),
        radius = headRadius,
        center = center,
        style = Stroke(width = 1.4.dp.toPx()),
    )

    // Subtle ear energy rings
    if (leftLevel > 0.2f && enabled) {
        drawCircle(
            color = ElectricCyan.copy(alpha = (leftLevel * 0.45f).coerceAtMost(0.45f)),
            radius = earH * (0.65f + leftLevel * 0.55f),
            center = Offset(center.x - headRadius * 1.05f, center.y),
            style = Stroke(width = 1.5.dp.toPx()),
        )
    }
    if (rightLevel > 0.2f && enabled) {
        drawCircle(
            color = WarmAmber.copy(alpha = (rightLevel * 0.45f).coerceAtMost(0.45f)),
            radius = earH * (0.65f + rightLevel * 0.55f),
            center = Offset(center.x + headRadius * 1.05f, center.y),
            style = Stroke(width = 1.5.dp.toPx()),
        )
    }
}

@Composable
private fun TelemetryPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, letterSpacing = 0.8.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                maxLines = 1,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (value.contains("REAR")) StadiumViolet else accent,
                maxLines = 1,
            )
        }
    }
}

package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.BinauralTelemetry
import com.example.audio.MotionPattern
import com.example.ui.theme.AmberSilk
import com.example.ui.theme.CyanPearl
import com.example.ui.theme.Orchid
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure visual non-touch 3D/16D binaural orbit visualizer with live telemetry readout.
 */
@Composable
fun BinauralStageCanvas(
    telemetry: BinauralTelemetry,
    pattern: MotionPattern,
    enabled: Boolean,
    isPlaying: Boolean,
    depth: Float,
    elevationRange: Float,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.18f)
                .semantics {
                    contentDescription = "Binaural 16D sound stage showing orbiting audio at ${telemetry.positionLabel}"
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val maxR = min(size.width, size.height) * 0.43f
                val clampedDepth = depth.coerceIn(0.1f, 1f)
                val orbitR = maxR * (0.58f + 0.36f * clampedDepth)

                // 1. Central aura glow
                val auraColor = if (enabled) (if (isPlaying) CyanPearl else Orchid) else Color.White
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            auraColor.copy(alpha = if (isPlaying && enabled) 0.24f else 0.11f),
                            Orchid.copy(alpha = if (enabled) 0.09f else 0.03f),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = maxR * 1.18f
                    ),
                    radius = maxR * 1.18f,
                    center = Offset(cx, cy)
                )

                // 2. Concentric guide rings
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 16f), 0f)
                listOf(0.42f, 0.72f, 1.0f).forEach { scale ->
                    drawCircle(
                        color = Color.White.copy(alpha = if (scale == 1.0f) 0.16f else 0.09f),
                        radius = maxR * scale,
                        center = Offset(cx, cy),
                        style = Stroke(
                            width = if (scale == 1.0f) 2.2f else 1.5f,
                            pathEffect = if (scale == 0.72f) dashEffect else null
                        )
                    )
                }

                // 3. Crosshair axes
                drawLine(
                    color = Color.White.copy(alpha = 0.08f),
                    start = Offset(cx, cy - maxR),
                    end = Offset(cx, cy + maxR),
                    strokeWidth = 1.6f
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.08f),
                    start = Offset(cx - maxR, cy),
                    end = Offset(cx + maxR, cy),
                    strokeWidth = 1.6f
                )

                // 4. Motion trajectory path
                val steps = 96
                val elAmp = 42f * elevationRange
                val path = Path()
                for (i in 0..steps) {
                    val phi = (2.0 * PI * i) / steps
                    val (azRad, elDeg) = when (pattern) {
                        MotionPattern.ORBIT_360 -> phi to (sin(phi * 2.0) * elAmp * 0.45)
                        MotionPattern.SPIRAL_3D -> phi to (sin(phi * 0.5) * elAmp * 1.15)
                        MotionPattern.FIGURE_8 -> (sin(phi) * (PI * 0.88)) to (sin(phi * 2.0) * elAmp * 0.72)
                        MotionPattern.CROSS_WAVE -> (sin(phi) * (PI * 0.62)) to (cos(phi * 2.0) * elAmp * 0.34)
                    }
                    val elNorm = (elDeg / 50.0).coerceIn(-1.0, 1.0).toFloat()
                    val r = orbitR * (1f - max(0f, elNorm) * 0.16f)
                    val x = cx + sin(azRad).toFloat() * r
                    val y = cy - cos(azRad).toFloat() * r - elNorm * orbitR * 0.1f
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }

                val sweepAlpha = if (enabled) 0.60f else 0.18f
                drawPath(
                    path = path,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            CyanPearl.copy(alpha = sweepAlpha),
                            AmberSilk.copy(alpha = if (enabled) 0.48f else 0.14f),
                            Orchid.copy(alpha = sweepAlpha)
                        ),
                        start = Offset(cx - orbitR, cy - orbitR),
                        end = Offset(cx + orbitR, cy + orbitR)
                    ),
                    style = Stroke(width = 4.2f, cap = StrokeCap.Round)
                )

                // 5. Listener head & reactive ear cups
                val headR = maxR * 0.21f
                val leftLevel = if (isPlaying) telemetry.leftLevel else 0.15f
                val rightLevel = if (isPlaying) telemetry.rightLevel else 0.15f

                val nosePath = Path().apply {
                    moveTo(cx - headR * 0.24f, cy - headR * 0.88f)
                    lineTo(cx, cy - headR * 1.24f)
                    lineTo(cx + headR * 0.24f, cy - headR * 0.88f)
                    close()
                }
                drawPath(
                    path = nosePath,
                    color = if (enabled) CyanPearl.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.28f)
                )

                val earW = headR * 0.26f
                val earH = headR * 0.58f
                drawRoundRect(
                    color = (if (enabled) CyanPearl else Color.White).copy(alpha = (0.35f + leftLevel * 0.65f).coerceIn(0.25f, 1f)),
                    topLeft = Offset(cx - headR - earW * 0.65f, cy - earH * 0.5f),
                    size = Size(earW, earH),
                    cornerRadius = CornerRadius(earW * 0.5f, earW * 0.5f)
                )
                drawRoundRect(
                    color = (if (enabled) AmberSilk else Color.White).copy(alpha = (0.35f + rightLevel * 0.65f).coerceIn(0.25f, 1f)),
                    topLeft = Offset(cx + headR - earW * 0.35f, cy - earH * 0.5f),
                    size = Size(earW, earH),
                    cornerRadius = CornerRadius(earW * 0.5f, earW * 0.5f)
                )

                // Headband arc
                drawArc(
                    color = Color.White.copy(alpha = 0.5f),
                    startAngle = 190f,
                    sweepAngle = 160f,
                    useCenter = false,
                    topLeft = Offset(cx - headR * 1.06f, cy - headR * 0.96f),
                    size = Size(headR * 2.12f, headR * 1.92f),
                    style = Stroke(width = 4.6f, cap = StrokeCap.Round)
                )

                // Head sphere
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.24f),
                            Orchid.copy(alpha = 0.28f),
                            Color(0xEB1A0920)
                        ),
                        center = Offset(cx - headR * 0.28f, cy - headR * 0.28f),
                        radius = headR * 1.25f
                    ),
                    radius = headR,
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = Color.White.copy(alpha = if (enabled) 0.52f else 0.25f),
                    radius = headR,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.6f)
                )

                // Ear ripple rings
                if (leftLevel > 0.2f && enabled) {
                    drawCircle(
                        color = CyanPearl.copy(alpha = (leftLevel * 0.45f).coerceAtMost(0.45f)),
                        radius = earH * (0.65f + leftLevel * 0.55f),
                        center = Offset(cx - headR * 1.05f, cy),
                        style = Stroke(width = 2.6f)
                    )
                }
                if (rightLevel > 0.2f && enabled) {
                    drawCircle(
                        color = AmberSilk.copy(alpha = (rightLevel * 0.45f).coerceAtMost(0.45f)),
                        radius = earH * (0.65f + rightLevel * 0.55f),
                        center = Offset(cx + headR * 1.05f, cy),
                        style = Stroke(width = 2.6f)
                    )
                }

                // 6. Active orbiting sound orb
                val azRad = telemetry.azimuthDeg * PI / 180.0
                val elNorm = (telemetry.elevationDeg / 50f).coerceIn(-1f, 1f)
                val projectedR = orbitR * (1f - max(0f, elNorm) * 0.16f)
                val orbX = cx + sin(azRad).toFloat() * projectedR
                val orbY = cy - cos(azRad).toFloat() * projectedR - elNorm * maxR * 0.1f

                val frontMix = ((cos(azRad).toFloat() + 1f) * 0.5f).coerceIn(0f, 1f)
                val orbColor = if (!enabled) {
                    Color.White.copy(alpha = 0.5f)
                } else {
                    lerp(
                        lerp(Orchid, CyanPearl, frontMix),
                        AmberSilk,
                        max(0f, elNorm) * 0.72f
                    )
                }

                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(orbColor.copy(alpha = 0.08f), orbColor.copy(alpha = 0.62f)),
                        start = Offset(cx, cy),
                        end = Offset(orbX, orbY)
                    ),
                    start = Offset(cx, cy),
                    end = Offset(orbX, orbY),
                    strokeWidth = 3.8f,
                    cap = StrokeCap.Round
                )

                val orbScale = 1f + elNorm * 0.22f + (frontMix - 0.5f) * 0.18f
                val glowR = 54f * orbScale
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            orbColor.copy(alpha = if (enabled) 0.58f else 0.18f),
                            orbColor.copy(alpha = if (enabled) 0.18f else 0.04f),
                            Color.Transparent
                        ),
                        center = Offset(orbX, orbY),
                        radius = glowR
                    ),
                    radius = glowR,
                    center = Offset(orbX, orbY)
                )
                drawCircle(color = orbColor, radius = 19f * orbScale, center = Offset(orbX, orbY))
                drawCircle(color = Color.White, radius = 8f * orbScale, center = Offset(orbX - 3f, orbY - 3f))
                drawCircle(
                    color = Color.White.copy(alpha = 0.78f),
                    radius = 25f * orbScale,
                    center = Offset(orbX, orbY),
                    style = Stroke(width = 2.2f)
                )
            }

            Text(
                text = "FRONT",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary.copy(alpha = 0.8f),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 2.dp)
            )
            Text(
                text = "BEHIND",
                style = MaterialTheme.typography.labelSmall,
                color = Orchid.copy(alpha = 0.85f),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp)
            )
            Text(
                text = "L",
                style = MaterialTheme.typography.labelMedium,
                color = CyanPearl.copy(alpha = 0.9f),
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp)
            )
            Text(
                text = "R",
                style = MaterialTheme.typography.labelMedium,
                color = AmberSilk.copy(alpha = 0.9f),
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp)
            )
        }

        Spacer(Modifier.height(8.dp))

        val posColor = when {
            !enabled -> TextSecondary
            telemetry.positionLabel.contains("REAR") -> Orchid
            else -> CyanPearl
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TelemetryTile(
                label = "POSITION",
                value = telemetry.positionLabel,
                accent = posColor,
                modifier = Modifier.weight(1.35f)
            )
            TelemetryTile(
                label = "ITD DELAY",
                value = "${telemetry.itdMicros.roundToInt()} µs",
                accent = AmberSilk,
                modifier = Modifier.weight(0.9f)
            )
            TelemetryTile(
                label = "HEIGHT",
                value = "${if (telemetry.elevationDeg >= 0f) "+" else ""}${telemetry.elevationDeg.roundToInt()}°",
                accent = Orchid,
                modifier = Modifier.weight(0.75f)
            )
        }
    }
}

@Composable
private fun TelemetryTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, accent.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary.copy(alpha = 0.75f),
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

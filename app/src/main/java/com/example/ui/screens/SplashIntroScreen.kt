package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StadiumViolet
import com.example.ui.theme.WarmAmber
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SplashIntroScreen(
    onFinished: () -> Unit,
    customWallpaperPath: String = "",
    wallpaperDim: Float = 0.48f,
    modifier: Modifier = Modifier,
) {
    var revealed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        revealed = true
        delay(2400L)
        onFinished()
    }

    val titleAlpha by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
        label = "intro_alpha",
    )
    val titleScale by animateFloatAsState(
        targetValue = if (revealed) 1f else 0.86f,
        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "intro_scale",
    )
    val progress by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(durationMillis = 2200, easing = LinearEasing),
        label = "intro_progress",
    )

    val infiniteTransition = rememberInfiniteTransition(label = "splash_orbit")
    val ringRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ring_rotation",
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glow_pulse",
    )

    com.example.ui.components.LiquidGlassBackdrop(
        customWallpaperPath = customWallpaperPath,
        wallpaperDim = wallpaperDim,
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished,
            )
            .testTag("splash_intro_screen"),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseR = (minOf(size.width, size.height) * 0.36f) * pulse

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ElectricCyan.copy(alpha = 0.24f),
                        StadiumViolet.copy(alpha = 0.14f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = baseR * 1.38f,
                ),
                radius = baseR * 1.38f,
                center = center,
            )

            listOf(0.76f, 0.98f, 1.20f).forEachIndexed { idx, factor ->
                val ringColor = when (idx) {
                    0 -> Color.White.copy(alpha = 0.34f)
                    1 -> ElectricCyan.copy(alpha = 0.32f)
                    else -> StadiumViolet.copy(alpha = 0.20f)
                }
                drawCircle(
                    color = ringColor,
                    radius = baseR * factor,
                    center = center,
                    style = Stroke(width = if (idx == 0) 1.8.dp.toPx() else 1.2.dp.toPx()),
                )
            }

            val rad1 = Math.toRadians(ringRotation.toDouble())
            val rad2 = Math.toRadians((ringRotation + 180f).toDouble())
            val orbitR1 = baseR * 0.98f
            val orbitR2 = baseR * 1.20f

            val p1 = Offset(
                center.x + (cos(rad1) * orbitR1).toFloat(),
                center.y + (sin(rad1) * orbitR1).toFloat(),
            )
            val p2 = Offset(
                center.x + (cos(rad2) * orbitR2).toFloat(),
                center.y + (sin(rad2) * orbitR2).toFloat(),
            )
            drawCircle(color = ElectricCyan.copy(alpha = 0.40f), radius = 15.dp.toPx(), center = p1)
            drawCircle(color = Color.White, radius = 5.dp.toPx(), center = p1)
            drawCircle(color = StadiumViolet.copy(alpha = 0.40f), radius = 13.dp.toPx(), center = p2)
            drawCircle(color = StadiumViolet, radius = 4.5.dp.toPx(), center = p2)

            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(Color.Transparent, Color.White, ElectricCyan, StadiumViolet, Color.Transparent),
                    center = center,
                ),
                startAngle = ringRotation,
                sweepAngle = 115f,
                useCenter = false,
                topLeft = Offset(center.x - baseR * 0.76f, center.y - baseR * 0.76f),
                size = Size(baseR * 1.52f, baseR * 1.52f),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
            )
        }

        com.example.ui.components.LiquidGlassSurface(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .alpha(titleAlpha)
                .scale(titleScale),
            cornerRadius = 36.dp,
            accentBorder = ElectricCyan,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 34.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.12f),
                    border = BorderStroke(
                        width = 1.dp,
                        brush = Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.65f), ElectricCyan, StadiumViolet)),
                    ),
                ) {
                    Text(
                        text = "LIVE 16D • VELVET GLASS",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                Text(
                    text = "丂卄卂ㄩ尺ㄚ卂",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 36.sp,
                        letterSpacing = 3.sp,
                        fontWeight = FontWeight.Bold,
                        brush = Brush.linearGradient(
                            colors = listOf(Color.White, ElectricCyan, StadiumViolet),
                        ),
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("splash_creator_name"),
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Live 16D Audio Studio",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 1.2.sp,
                )

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val barHeights = listOf(12f, 22f, 30f, 18f, 32f, 20f, 14f)
                    barHeights.forEachIndexed { idx, h ->
                        val phase = sin((ringRotation / 360.0) * 2.0 * PI + idx * 0.9).toFloat()
                        val animatedH = (h * (0.55f + 0.45f * (phase * 0.5f + 0.5f))).dp
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(animatedH)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.White, ElectricCyan, StadiumViolet),
                                    )
                                ),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .width(156.dp)
                        .height(3.5.dp)
                        .clip(RoundedCornerShape(50)),
                    color = ElectricCyan,
                    trackColor = Color.White.copy(alpha = 0.16f),
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Tap anywhere to enter",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                )
            }
        }
    }
}

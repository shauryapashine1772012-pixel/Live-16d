package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.LosslessParams
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.StadiumViolet
import com.example.ui.theme.WarmAmber
import kotlin.math.roundToInt

/**
 * Compact Velvet Glass card for the real-time Lossless / Hi-Res Audio Clarity Enhancer.
 */
@Composable
fun LosslessSectionCard(
    lossless: LosslessParams,
    onToggle: () -> Unit,
    onClarityChange: (Float) -> Unit,
    onAirChange: (Float) -> Unit,
    onBassChange: (Float) -> Unit,
    onWidthChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    StudioSectionCard(
        modifier = modifier,
        accentBorder = if (lossless.enabled) WarmAmber else null,
    ) {
        StudioSectionHeader(
            icon = Icons.Rounded.HighQuality,
            title = "Lossless HD Audio",
            subtitle = "De-mud • vocal clarity • air sparkle • tight bass",
            accentColor = WarmAmber,
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = if (lossless.enabled) "ON" else "OFF",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (lossless.enabled) WarmAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Switch(
                        checked = lossless.enabled,
                        onCheckedChange = { onToggle() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = WarmAmber,
                            uncheckedTrackColor = Color.White.copy(alpha = 0.14f),
                        ),
                        modifier = Modifier.testTag("lossless_switch"),
                    )
                }
            },
        )

        Spacer(modifier = Modifier.height(12.dp))

        StudioSliderRow(
            label = "Vocal & Detail Clarity",
            valueText = "${(lossless.clarity * 100).roundToInt()}%",
            value = lossless.clarity,
            valueRange = 0f..1f,
            onValueChange = onClarityChange,
            accentColor = WarmAmber,
            enabled = lossless.enabled,
            testTag = "slider_lossless_clarity",
        )
        Spacer(modifier = Modifier.height(6.dp))

        StudioSliderRow(
            label = "Air Sparkle (Hi-Res)",
            valueText = "${(lossless.airSparkle * 100).roundToInt()}%",
            value = lossless.airSparkle,
            valueRange = 0f..1f,
            onValueChange = onAirChange,
            accentColor = ElectricCyan,
            enabled = lossless.enabled,
            testTag = "slider_lossless_air",
        )
        Spacer(modifier = Modifier.height(6.dp))

        StudioSliderRow(
            label = "Bass Tightness",
            valueText = "${(lossless.bassTightness * 100).roundToInt()}%",
            value = lossless.bassTightness,
            valueRange = 0f..1f,
            onValueChange = onBassChange,
            accentColor = EmeraldActive,
            enabled = lossless.enabled,
            testTag = "slider_lossless_bass",
        )
        Spacer(modifier = Modifier.height(6.dp))

        StudioSliderRow(
            label = "HD Stereo Detail",
            valueText = "${(lossless.wideDetail * 100).roundToInt()}%",
            value = lossless.wideDetail,
            valueRange = 0f..1f,
            onValueChange = onWidthChange,
            accentColor = StadiumViolet,
            enabled = lossless.enabled,
            testTag = "slider_lossless_width",
        )
    }
}

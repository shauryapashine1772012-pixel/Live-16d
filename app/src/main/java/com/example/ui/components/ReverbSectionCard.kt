package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.ReverbParams
import com.example.audio.ReverbPreset
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.StadiumViolet
import com.example.ui.theme.WarmAmber
import kotlin.math.roundToInt

/**
 * Upgraded compact Velvet Glass card for the lightweight stereo algorithmic reverb.
 * Offers 8 studio spaces and 8 clean real-time sculpting controls.
 */
@Composable
fun ReverbSectionCard(
    reverb: ReverbParams,
    onToggleReverb: () -> Unit,
    onSelectPreset: (ReverbPreset) -> Unit,
    onMixChange: (Float) -> Unit,
    onSizeChange: (Float) -> Unit,
    onToneChange: (Float) -> Unit,
    onPreDelayChange: (Float) -> Unit,
    onWidthChange: (Float) -> Unit,
    onLowCutChange: (Float) -> Unit,
    onDiffusionChange: (Float) -> Unit,
    onModulationChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    StudioSectionCard(
        modifier = modifier,
        accentBorder = if (reverb.enabled) EmeraldActive else null,
    ) {
        StudioSectionHeader(
            icon = Icons.Rounded.BlurOn,
            title = "Real-Time Reverb",
            subtitle = "8 studio spaces • lightweight • background-ready",
            accentColor = EmeraldActive,
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = if (reverb.enabled) "ON" else "OFF",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (reverb.enabled) EmeraldActive else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Switch(
                        checked = reverb.enabled,
                        onCheckedChange = { onToggleReverb() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = EmeraldActive,
                            uncheckedTrackColor = Color.White.copy(alpha = 0.14f),
                        ),
                        modifier = Modifier.testTag("reverb_switch"),
                    )
                }
            },
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Scrollable 8-space preset bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ReverbPreset.entries.forEach { preset ->
                val selected = reverb.enabled && reverb.preset == preset
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) {
                        EmeraldActive.copy(alpha = 0.22f)
                    } else {
                        Color.White.copy(alpha = 0.06f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (selected) EmeraldActive else Color.White.copy(alpha = 0.16f),
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = true, color = EmeraldActive),
                            onClick = { onSelectPreset(preset) },
                        )
                        .testTag("reverb_preset_${preset.name.lowercase()}"),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        StudioSliderRow(
            label = "Mix (Wet)",
            valueText = "${(reverb.mix * 100).roundToInt()}%",
            value = reverb.mix,
            valueRange = 0f..0.85f,
            onValueChange = onMixChange,
            accentColor = EmeraldActive,
            enabled = reverb.enabled,
            testTag = "slider_reverb_mix",
        )
        Spacer(modifier = Modifier.height(6.dp))

        StudioSliderRow(
            label = "Room Size / Decay",
            valueText = "${(reverb.roomSize * 100).roundToInt()}%",
            value = reverb.roomSize,
            valueRange = 0.05f..1f,
            onValueChange = onSizeChange,
            accentColor = ElectricCyan,
            enabled = reverb.enabled,
            testTag = "slider_reverb_size",
        )
        Spacer(modifier = Modifier.height(6.dp))

        StudioSliderRow(
            label = "Tone / Damping",
            valueText = when {
                reverb.tone < 0.35f -> "Warm"
                reverb.tone > 0.72f -> "Bright"
                else -> "Balanced"
            },
            value = reverb.tone,
            valueRange = 0f..1f,
            onValueChange = onToneChange,
            accentColor = WarmAmber,
            enabled = reverb.enabled,
            testTag = "slider_reverb_tone",
        )
        Spacer(modifier = Modifier.height(6.dp))

        StudioSliderRow(
            label = "Pre-Delay",
            valueText = "${reverb.preDelayMs.roundToInt()} ms",
            value = reverb.preDelayMs,
            valueRange = 0f..60f,
            onValueChange = onPreDelayChange,
            accentColor = StadiumViolet,
            enabled = reverb.enabled,
            testTag = "slider_reverb_predelay",
        )
        Spacer(modifier = Modifier.height(6.dp))

        StudioSliderRow(
            label = "Stereo Width",
            valueText = "${(reverb.stereoWidth * 100).roundToInt()}%",
            value = reverb.stereoWidth,
            valueRange = 0f..1f,
            onValueChange = onWidthChange,
            accentColor = ElectricCyan,
            enabled = reverb.enabled,
            testTag = "slider_reverb_width",
        )
        Spacer(modifier = Modifier.height(6.dp))

        StudioSliderRow(
            label = "Low Cut (Clean Bass)",
            valueText = "${reverb.lowCutHz.roundToInt()} Hz",
            value = reverb.lowCutHz,
            valueRange = 60f..320f,
            onValueChange = onLowCutChange,
            accentColor = WarmAmber,
            enabled = reverb.enabled,
            testTag = "slider_reverb_lowcut",
        )
        Spacer(modifier = Modifier.height(6.dp))

        StudioSliderRow(
            label = "Diffusion",
            valueText = "${(reverb.diffusion * 100).roundToInt()}%",
            value = reverb.diffusion,
            valueRange = 0.15f..1f,
            onValueChange = onDiffusionChange,
            accentColor = EmeraldActive,
            enabled = reverb.enabled,
            testTag = "slider_reverb_diffusion",
        )
        Spacer(modifier = Modifier.height(6.dp))

        StudioSliderRow(
            label = "Shimmer / Modulation",
            valueText = "${(reverb.modulation * 100).roundToInt()}%",
            value = reverb.modulation,
            valueRange = 0f..1f,
            onValueChange = onModulationChange,
            accentColor = StadiumViolet,
            enabled = reverb.enabled,
            helperText = "Subtle alive chorus motion on long Hall, Cathedral & Dream tails",
            testTag = "slider_reverb_mod",
        )
    }
}

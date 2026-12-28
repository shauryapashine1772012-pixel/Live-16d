package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
 * Compact, lightweight Real-Time Reverb card styled in Velvet Glass.
 * Controls the pure-DSP [com.example.audio.LightweightReverb] Freeverb engine.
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
    modifier: Modifier = Modifier,
) {
    StudioSectionCard(
        modifier = modifier,
        accentBorder = if (reverb.enabled) EmeraldActive else null,
    ) {
        StudioSectionHeader(
            icon = Icons.Rounded.BlurOn,
            title = "Real-Time Reverb",
            subtitle = "Lightweight stereo engine • works on songs & live audio",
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

        Row(
            modifier = Modifier.fillMaxWidth(),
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
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = true, color = EmeraldActive),
                            onClick = { onSelectPreset(preset) },
                        )
                        .testTag("reverb_preset_${preset.name.lowercase()}"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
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
            valueRange = 0f..0.80f,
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
            label = "Tone",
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
            valueRange = 0f..50f,
            onValueChange = onPreDelayChange,
            accentColor = StadiumViolet,
            enabled = reverb.enabled,
            helperText = "Keeps vocals crisp before the reverb tail blooms",
            testTag = "slider_reverb_predelay",
        )
    }
}

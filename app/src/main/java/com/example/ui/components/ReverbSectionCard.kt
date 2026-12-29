package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.ReverbParams
import com.example.audio.ReverbPreset
import com.example.ui.theme.AmberSilk
import com.example.ui.theme.CyanPearl
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.Orchid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun ReverbSectionCard(
    reverb: ReverbParams,
    onToggleReverb: () -> Unit,
    onSelectPreset: (ReverbPreset) -> Unit,
    onUpdate: ((ReverbParams) -> ReverbParams) -> Unit,
    modifier: Modifier = Modifier
) {
    StudioSectionCard(
        accent = if (reverb.enabled) GlassAccent.AMBER else GlassAccent.NONE,
        modifier = modifier
    ) {
        StudioSectionHeader(
            icon = Icons.Rounded.GraphicEq,
            title = "Real-Time Reverb",
            subtitle = "Lightweight 8-space engine · ${reverb.preset.label}",
            accentColor = AmberSilk,
            trailing = {
                StudioSwitch(
                    checked = reverb.enabled,
                    onCheckedChange = { onToggleReverb() },
                    accentColor = AmberSilk,
                    contentDescriptionText = "Toggle real-time reverb"
                )
            }
        )

        Spacer(Modifier.height(12.dp))

        // 8 scrollable studio presets with >= 48.dp touch height
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReverbPreset.entries.forEach { preset ->
                val selected = reverb.preset == preset
                Surface(
                    onClick = { onSelectPreset(preset) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) AmberSilk.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f),
                    border = BorderStroke(
                        1.dp,
                        if (selected) AmberSilk else Color.White.copy(alpha = 0.16f)
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("reverb_preset_${preset.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) TextPrimary else TextSecondary
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            StudioSliderRow(
                label = "Mix (Wet)",
                valueText = "${(reverb.mix * 100).roundToInt()}%",
                value = reverb.mix,
                valueRange = 0f..0.85f,
                onValueChange = { v -> onUpdate { it.copy(mix = v) } },
                accentColor = AmberSilk,
                enabled = reverb.enabled
            )
            StudioSliderRow(
                label = "Room Size",
                valueText = "${(reverb.roomSize * 100).roundToInt()}%",
                value = reverb.roomSize,
                valueRange = 0f..1f,
                onValueChange = { v -> onUpdate { it.copy(roomSize = v) } },
                accentColor = CyanPearl,
                enabled = reverb.enabled
            )
            StudioSliderRow(
                label = "Tone (Warm / Bright)",
                valueText = "${(reverb.tone * 100).roundToInt()}%",
                value = reverb.tone,
                valueRange = 0f..1f,
                onValueChange = { v -> onUpdate { it.copy(tone = v) } },
                accentColor = Orchid,
                enabled = reverb.enabled
            )
            StudioSliderRow(
                label = "Pre-Delay",
                valueText = "${reverb.preDelayMs.roundToInt()} ms",
                value = reverb.preDelayMs,
                valueRange = 0f..48f,
                onValueChange = { v -> onUpdate { it.copy(preDelayMs = v) } },
                accentColor = EmeraldLive,
                enabled = reverb.enabled
            )
            StudioSliderRow(
                label = "Stereo Width",
                valueText = "${(reverb.stereoWidth * 100).roundToInt()}%",
                value = reverb.stereoWidth,
                valueRange = 0f..1f,
                onValueChange = { v -> onUpdate { it.copy(stereoWidth = v) } },
                accentColor = CyanPearl,
                enabled = reverb.enabled
            )
            StudioSliderRow(
                label = "Low Cut (Clean Tail)",
                valueText = "${reverb.lowCutHz.roundToInt()} Hz",
                value = reverb.lowCutHz,
                valueRange = 60f..340f,
                onValueChange = { v -> onUpdate { it.copy(lowCutHz = v) } },
                accentColor = AmberSilk,
                enabled = reverb.enabled
            )
            StudioSliderRow(
                label = "Diffusion",
                valueText = "${(reverb.diffusion * 100).roundToInt()}%",
                value = reverb.diffusion,
                valueRange = 0f..1f,
                onValueChange = { v -> onUpdate { it.copy(diffusion = v) } },
                accentColor = Orchid,
                enabled = reverb.enabled
            )
            StudioSliderRow(
                label = "Shimmer / Modulation",
                valueText = "${(reverb.modulation * 100).roundToInt()}%",
                value = reverb.modulation,
                valueRange = 0f..1f,
                onValueChange = { v -> onUpdate { it.copy(modulation = v) } },
                accentColor = EmeraldLive,
                enabled = reverb.enabled
            )
        }
    }
}

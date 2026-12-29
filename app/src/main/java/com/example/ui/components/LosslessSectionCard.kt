package com.example.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.audio.LosslessParams
import com.example.ui.theme.CyanPearl
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.Orchid
import com.example.ui.theme.AmberSilk
import kotlin.math.roundToInt

@Composable
fun LosslessSectionCard(
    lossless: LosslessParams,
    onToggle: () -> Unit,
    onUpdate: ((LosslessParams) -> LosslessParams) -> Unit,
    modifier: Modifier = Modifier
) {
    StudioSectionCard(
        accent = if (lossless.enabled) GlassAccent.EMERALD else GlassAccent.NONE,
        modifier = modifier
    ) {
        StudioSectionHeader(
            icon = Icons.Rounded.AutoAwesome,
            title = "Lossless HD Audio",
            subtitle = "De-mud clarity · air brilliance · tight bass · wide detail",
            accentColor = EmeraldLive,
            trailing = {
                StudioSwitch(
                    checked = lossless.enabled,
                    onCheckedChange = { onToggle() },
                    accentColor = EmeraldLive,
                    contentDescriptionText = "Toggle Lossless HD Audio enhancer"
                )
            }
        )

        Spacer(Modifier.height(14.dp))

        Column {
            StudioSliderRow(
                label = "Clarity (Vocal Presence)",
                valueText = "${(lossless.clarity * 100).roundToInt()}%",
                value = lossless.clarity,
                valueRange = 0f..1f,
                onValueChange = { v -> onUpdate { it.copy(clarity = v) } },
                accentColor = EmeraldLive,
                enabled = lossless.enabled
            )
            StudioSliderRow(
                label = "Air Sparkle (HD Highs)",
                valueText = "${(lossless.airSparkle * 100).roundToInt()}%",
                value = lossless.airSparkle,
                valueRange = 0f..1f,
                onValueChange = { v -> onUpdate { it.copy(airSparkle = v) } },
                accentColor = CyanPearl,
                enabled = lossless.enabled
            )
            StudioSliderRow(
                label = "Bass Tightness",
                valueText = "${(lossless.bassTightness * 100).roundToInt()}%",
                value = lossless.bassTightness,
                valueRange = 0f..1f,
                onValueChange = { v -> onUpdate { it.copy(bassTightness = v) } },
                accentColor = AmberSilk,
                enabled = lossless.enabled
            )
            StudioSliderRow(
                label = "HD Stereo Detail",
                valueText = "${(lossless.wideDetail * 100).roundToInt()}%",
                value = lossless.wideDetail,
                valueRange = 0f..1f,
                onValueChange = { v -> onUpdate { it.copy(wideDetail = v) } },
                accentColor = Orchid,
                enabled = lossless.enabled
            )
        }
    }
}

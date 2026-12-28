package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Stadium
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.audio.AcousticSpace
import com.example.audio.AudioDspParams
import com.example.audio.ReverbBackend
import com.example.audio.ReverbFocusTab
import com.example.ui.HexaUiState
import com.example.ui.components.DecayImpulseCanvas
import com.example.ui.components.StudioSectionCard
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.StudioSliderRow
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StadiumViolet
import com.example.ui.theme.WarmAmber
import java.util.Locale

@Composable
fun ReverbScreen(
    state: HexaUiState,
    onSelectFocus: (ReverbFocusTab) -> Unit,
    onSelectSpace: (AcousticSpace) -> Unit,
    onSelectReverbBackend: (ReverbBackend) -> Unit,
    onToggleLiveCapture: () -> Unit,
    onToggleAudition: () -> Unit,
    onUpdateParams: ((AudioDspParams) -> AudioDspParams) -> Unit,
    onResetRoom: () -> Unit,
    onResetStadium: () -> Unit,
    onResetEcho: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = state.params
    val isStadiumFocus = state.reverbFocusTab == ReverbFocusTab.STADIUM
    val heroRes = if (isStadiumFocus) {
        R.drawable.img_stadium_reverb_1798348014564
    } else {
        R.drawable.img_room_reverb_1798348016750
    }
    val heroAccent = if (isStadiumFocus) StadiumViolet else WarmAmber
    val previewPainter = if (LocalInspectionMode.current) painterResource(heroRes) else null

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Header + Audition Button
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Reverb Studio",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Room, Stadium, Echo & Decay shaping",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(
                    onClick = onToggleAudition,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("reverb_audition_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (state.isAuditionPlaying) WarmAmber else MaterialTheme.colorScheme.outline,
                    ),
                ) {
                    Icon(
                        imageVector = if (state.isAuditionPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = if (state.isAuditionPlaying) WarmAmber else ElectricCyan,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (state.isAuditionPlaying) "Stop" else "Test",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (state.isAuditionPlaying) WarmAmber else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        // Visual Hero Card switching between Room Reverb & Stadium Reverb art
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .aspectRatio(16f / 7.5f),
                shape = RoundedCornerShape(28.dp),
                color = Color.Transparent,
                border = BorderStroke(
                    1.2.dp,
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.56f),
                            heroAccent.copy(alpha = 0.55f),
                            Color.White.copy(alpha = 0.10f),
                        )
                    ),
                ),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                AsyncImage(
                    model = heroRes,
                    contentDescription = if (isStadiumFocus) "Stadium reverb acoustic hall" else "Studio room reverb panels",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    ObsidianBg.copy(alpha = 0.65f),
                                    ObsidianBg.copy(alpha = 0.92f),
                                )
                            )
                        ),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = heroAccent.copy(alpha = 0.24f),
                        border = BorderStroke(1.dp, heroAccent.copy(alpha = 0.55f)),
                    ) {
                        Text(
                            text = if (state.isCaptureActive) "LIVE BUILT-IN REVERB" else "STUDIO REVERB",
                            style = MaterialTheme.typography.labelSmall,
                            color = heroAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (p.space == AcousticSpace.OFF) {
                            "Reverb Bypassed • Dry 16D Only"
                        } else if (isStadiumFocus) {
                            "${p.space.label} • ${String.format(Locale.US, "%.1fs", p.decayTimeMs / 1000f)} Tail"
                        } else {
                            "${p.space.label} Room • ${(p.roomLevel * 100).toInt()}% Wet"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            }
        }

        // Room vs Stadium focus switcher
        item {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
            ) {
                ReverbFocusTab.entries.forEachIndexed { idx, tab ->
                    val selected = state.reverbFocusTab == tab
                    SegmentedButton(
                        selected = selected,
                        onClick = { onSelectFocus(tab) },
                        shape = SegmentedButtonDefaults.itemShape(idx, ReverbFocusTab.entries.size),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = if (tab == ReverbFocusTab.STADIUM) {
                                StadiumViolet.copy(alpha = 0.22f)
                            } else {
                                WarmAmber.copy(alpha = 0.22f)
                            },
                            activeContentColor = if (tab == ReverbFocusTab.STADIUM) StadiumViolet else WarmAmber,
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("reverb_tab_${tab.name.lowercase()}"),
                        icon = {
                            Icon(
                                imageVector = if (tab == ReverbFocusTab.STADIUM) {
                                    Icons.Rounded.Stadium
                                } else {
                                    Icons.Rounded.MeetingRoom
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    ) {
                        Text(tab.label, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }

        // Clean Built-in Studio Reverb Spaces + Engine Backend Card (Zero IRS!)
        item {
            StudioSectionCard(
                modifier = Modifier.widthIn(max = 640.dp),
                accentBorder = if (state.isCaptureActive) EmeraldActive else StadiumViolet,
            ) {
                StudioSectionHeader(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Studio Reverb Spaces",
                    subtitle = "Built-in Dry, Small, Medium, Large, Hall, Stadium & Cathedral",
                    accentColor = StadiumViolet,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AcousticSpace.entries.forEach { space ->
                        val selected = p.space == space
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectSpace(space) },
                            label = {
                                Text(
                                    text = space.label,
                                    style = MaterialTheme.typography.titleSmall,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StadiumViolet.copy(alpha = 0.24f),
                                selectedLabelColor = StadiumViolet,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                selectedBorderColor = StadiumViolet.copy(alpha = 0.65f),
                                borderColor = MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("reverb_space_chip_${space.name.lowercase()}"),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "System Reverb Mode (switch if one feels quiet on your phone)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ReverbBackend.entries.forEach { backend ->
                        val selected = p.reverbBackend == backend
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectReverbBackend(backend) },
                            label = {
                                Text(
                                    text = backend.label,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricCyan.copy(alpha = 0.20f),
                                selectedLabelColor = ElectricCyan,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                selectedBorderColor = ElectricCyan.copy(alpha = 0.65f),
                                borderColor = MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("reverb_backend_chip_${backend.name.lowercase()}"),
                        )
                    }
                }
                if (state.captureSupported) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onToggleLiveCapture,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("toggle_live_reverb_overlay_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            if (state.isCaptureActive) EmeraldActive else ElectricCyan.copy(alpha = 0.7f),
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SurroundSound,
                            contentDescription = null,
                            tint = if (state.isCaptureActive) EmeraldActive else ElectricCyan,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (state.isCaptureActive) {
                                "Stop Built-in Live Reverb (${state.captureStatus})"
                            } else {
                                "Start Built-in Live Reverb Overlay"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = if (state.isCaptureActive) EmeraldActive else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        // Real-Time Impulse Response & Echo Decay Graph
        item {
            StudioSectionCard(
                modifier = Modifier.widthIn(max = 640.dp),
                accentBorder = heroAccent,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Impulse Response & Echo Decay",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LegendDot(label = "Room", color = ElectricCyan)
                        LegendDot(label = "Tail", color = StadiumViolet)
                        LegendDot(label = "Echo", color = WarmAmber)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                DecayImpulseCanvas(params = p)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Pre-Delay: ${p.preDelayMs.toInt()} ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Echo Tap: ${if (p.echoEnabled) "${p.echoDelayMs.toInt()} ms" else "Bypassed"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmAmber,
                    )
                    Text(
                        text = "RT60: ${String.format(Locale.US, "%.2fs", p.decayTimeMs / 1000f)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = StadiumViolet,
                    )
                }
            }
        }

        // Room OR Stadium focused parameter card (both remain accessible cleanly!)
        if (!isStadiumFocus) {
            item {
                StudioSectionCard(
                    modifier = Modifier.widthIn(max = 640.dp),
                    accentBorder = WarmAmber,
                ) {
                    StudioSectionHeader(
                        icon = Icons.Rounded.MeetingRoom,
                        title = "Room Reverb Parameters",
                        subtitle = "Wall reflections, density & diffusion",
                        accentColor = WarmAmber,
                        trailing = {
                            IconButton(
                                onClick = onResetRoom,
                                modifier = Modifier.testTag("reset_room_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RestartAlt,
                                    contentDescription = "Reset room reverb",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    StudioSliderRow(
                        label = "Room Level",
                        valueText = "${(p.roomLevel * 100).toInt()}%",
                        value = p.roomLevel,
                        valueRange = 0f..1f,
                        onValueChange = { v -> onUpdateParams { it.copy(roomLevel = v) } },
                        accentColor = WarmAmber,
                        testTag = "slider_room_level",
                    )
                    StudioSliderRow(
                        label = "Room Density",
                        valueText = "${(p.roomDensity * 100).toInt()}%",
                        value = p.roomDensity,
                        valueRange = 0f..1f,
                        onValueChange = { v -> onUpdateParams { it.copy(roomDensity = v) } },
                        accentColor = WarmAmber,
                        testTag = "slider_room_density",
                    )
                    StudioSliderRow(
                        label = "Wall Diffusion",
                        valueText = "${(p.diffusion * 100).toInt()}%",
                        value = p.diffusion,
                        valueRange = 0f..1f,
                        onValueChange = { v -> onUpdateParams { it.copy(diffusion = v) } },
                        accentColor = ElectricCyan,
                        testTag = "slider_diffusion",
                    )
                    StudioSliderRow(
                        label = "Early Reflections",
                        valueText = "${(p.earlyReflections * 100).toInt()}%",
                        value = p.earlyReflections,
                        valueRange = 0f..1f,
                        onValueChange = { v -> onUpdateParams { it.copy(earlyReflections = v) } },
                        accentColor = ElectricCyan,
                        testTag = "slider_early_reflections",
                    )
                }
            }
        } else {
            item {
                StudioSectionCard(
                    modifier = Modifier.widthIn(max = 640.dp),
                    accentBorder = StadiumViolet,
                ) {
                    StudioSectionHeader(
                        icon = Icons.Rounded.Stadium,
                        title = "Stadium Reverb Parameters",
                        subtitle = "Massive hall wet mix, pre-delay & air damping",
                        accentColor = StadiumViolet,
                        trailing = {
                            IconButton(
                                onClick = onResetStadium,
                                modifier = Modifier.testTag("reset_stadium_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RestartAlt,
                                    contentDescription = "Reset stadium reverb",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    StudioSliderRow(
                        label = "Stadium Reverb Mix",
                        valueText = "${(p.stadiumMix * 100).toInt()}%",
                        value = p.stadiumMix,
                        valueRange = 0f..1f,
                        onValueChange = { v -> onUpdateParams { it.copy(stadiumMix = v) } },
                        accentColor = StadiumViolet,
                        testTag = "slider_stadium_mix",
                    )
                    StudioSliderRow(
                        label = "Pre-Delay (Hall Depth)",
                        valueText = "${p.preDelayMs.toInt()} ms",
                        value = p.preDelayMs,
                        valueRange = 0f..100f,
                        onValueChange = { v -> onUpdateParams { it.copy(preDelayMs = v) } },
                        accentColor = StadiumViolet,
                        helperText = "Time gap before huge arena tail blooms",
                        testTag = "slider_pre_delay",
                    )
                    StudioSliderRow(
                        label = "Wall Diffusion",
                        valueText = "${(p.diffusion * 100).toInt()}%",
                        value = p.diffusion,
                        valueRange = 0f..1f,
                        onValueChange = { v -> onUpdateParams { it.copy(diffusion = v) } },
                        accentColor = ElectricCyan,
                        testTag = "slider_stadium_diffusion",
                    )
                }
            }
        }

        // Dedicated Decay Controls (Always visible!)
        item {
            StudioSectionCard(
                modifier = Modifier.widthIn(max = 640.dp),
                accentBorder = ElectricCyan,
            ) {
                StudioSectionHeader(
                    icon = Icons.Rounded.Waves,
                    title = "Decay Tail Controls",
                    subtitle = "Exact reverberation hang time & high-frequency warmth",
                    accentColor = ElectricCyan,
                )
                Spacer(modifier = Modifier.height(8.dp))
                StudioSliderRow(
                    label = "Decay Time (RT60)",
                    valueText = String.format(Locale.US, "%.2f s", p.decayTimeMs / 1000f),
                    value = p.decayTimeMs,
                    valueRange = 100f..20000f,
                    onValueChange = { v -> onUpdateParams { it.copy(decayTimeMs = v) } },
                    accentColor = ElectricCyan,
                    helperText = "From tight 0.1s room to cavernous 20s stadium",
                    testTag = "slider_decay_time",
                )
                StudioSliderRow(
                    label = "HF Decay Ratio (Air Brightness)",
                    valueText = String.format(Locale.US, "%.2fx", p.hfDampingRatio),
                    value = p.hfDampingRatio,
                    valueRange = 0.10f..2.00f,
                    onValueChange = { v -> onUpdateParams { it.copy(hfDampingRatio = v) } },
                    accentColor = StadiumViolet,
                    helperText = "Lower = warm dark hall • Higher = crisp airy shimmer",
                    testTag = "slider_hf_damping",
                )
            }
        }

        // Dedicated Adjustable Echo Parameters (Always visible!)
        item {
            StudioSectionCard(
                modifier = Modifier.widthIn(max = 640.dp),
                accentBorder = if (p.echoEnabled) WarmAmber else null,
            ) {
                StudioSectionHeader(
                    icon = Icons.Rounded.Repeat,
                    title = "Echo Delay Engine",
                    subtitle = "Adjustable delay time, repeats & stereo ping-pong",
                    accentColor = WarmAmber,
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onResetEcho,
                                modifier = Modifier.testTag("reset_echo_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RestartAlt,
                                    contentDescription = "Reset echo",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = p.echoEnabled,
                                onCheckedChange = { enabled -> onUpdateParams { it.copy(echoEnabled = enabled) } },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                                    checkedTrackColor = WarmAmber,
                                ),
                                modifier = Modifier.testTag("echo_enable_switch"),
                            )
                        }
                    },
                )
                Spacer(modifier = Modifier.height(8.dp))
                StudioSliderRow(
                    label = "Echo Delay Time",
                    valueText = "${p.echoDelayMs.toInt()} ms",
                    value = p.echoDelayMs,
                    valueRange = 50f..1200f,
                    onValueChange = { v -> onUpdateParams { it.copy(echoDelayMs = v) } },
                    enabled = p.echoEnabled,
                    accentColor = WarmAmber,
                    testTag = "slider_echo_delay",
                )
                StudioSliderRow(
                    label = "Echo Feedback (Repeats)",
                    valueText = "${(p.echoFeedback * 100).toInt()}%",
                    value = p.echoFeedback,
                    valueRange = 0f..0.92f,
                    onValueChange = { v -> onUpdateParams { it.copy(echoFeedback = v) } },
                    enabled = p.echoEnabled,
                    accentColor = WarmAmber,
                    testTag = "slider_echo_feedback",
                )
                StudioSliderRow(
                    label = "Echo Wet Mix",
                    valueText = "${(p.echoMix * 100).toInt()}%",
                    value = p.echoMix,
                    valueRange = 0f..1f,
                    onValueChange = { v -> onUpdateParams { it.copy(echoMix = v) } },
                    enabled = p.echoEnabled,
                    accentColor = WarmAmber,
                    testTag = "slider_echo_mix",
                )
                StudioSliderRow(
                    label = "Stereo Ping-Pong Spread",
                    valueText = "${(p.echoPingPong * 100).toInt()}%",
                    value = p.echoPingPong,
                    valueRange = 0f..1f,
                    onValueChange = { v -> onUpdateParams { it.copy(echoPingPong = v) } },
                    enabled = p.echoEnabled,
                    accentColor = ElectricCyan,
                    helperText = "Bounces echo taps alternately between L & R ears",
                    testTag = "slider_echo_ping_pong",
                )
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(RoundedCornerShape(50))
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

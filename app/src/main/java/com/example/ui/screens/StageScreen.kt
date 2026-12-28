package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.AcousticSpace
import com.example.audio.OrbitMode
import com.example.ui.HexaUiState
import com.example.ui.components.OrbitalSoundstageCanvas
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StudioSectionCard
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.StudioSliderRow
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.StadiumViolet
import com.example.ui.theme.WarmAmber
import java.util.Locale

@Composable
fun StageScreen(
    state: HexaUiState,
    onToggleEngine: () -> Unit,
    onToggleLiveCapture: () -> Unit,
    onToggleAudition: () -> Unit,
    onPickWallpaper: () -> Unit,
    onSelectSpace: (AcousticSpace) -> Unit,
    onSelectOrbitMode: (OrbitMode) -> Unit,
    onToggleOrbit: (Boolean) -> Unit,
    onToggleSplitBand: (Boolean) -> Unit,
    onSplitSeparationChange: (Float) -> Unit,
    onOrbitSpeedChange: (Float) -> Unit,
    onOrbitDepthChange: (Float) -> Unit,
    onSpatialWidthChange: (Float) -> Unit,
    onBassBoostChange: (Float) -> Unit,
    onOpenReverb: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val params = state.params
    val isLive = params.engineEnabled || state.isAuditionPlaying || state.isCaptureActive
    val sessionCount = state.diagnostics.activeSessions.size
    val displayDeg = (((Math.toDegrees(state.orbitAngleRad.toDouble()).toFloat()) % 360f) + 360f) % 360f

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Live 16D",
                            style = MaterialTheme.typography.displaySmall.copy(
                                brush = androidx.compose.ui.graphics.Brush.linearGradient(
                                    colors = listOf(
                                        androidx.compose.ui.graphics.Color.White,
                                        ElectricCyan,
                                        StadiumViolet,
                                    )
                                )
                            ),
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = StadiumViolet.copy(alpha = 0.16f),
                            border = BorderStroke(
                                1.dp,
                                androidx.compose.ui.graphics.Brush.horizontalGradient(
                                    listOf(ElectricCyan.copy(alpha = 0.5f), StadiumViolet.copy(alpha = 0.5f))
                                ),
                            ),
                        ) {
                            Text(
                                text = "丂卄卂ㄩ尺ㄚ卂",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Text(
                        text = "All-apps spatial audio & reverb studio",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IconButton(
                        onClick = onPickWallpaper,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("stage_wallpaper_picker_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Wallpaper,
                            contentDescription = "Change wallpaper",
                            tint = ElectricCyan.copy(alpha = 0.90f),
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    StatusPillBadge(
                        label = if (params.engineEnabled) "LIVE ON" else "STANDBY",
                        active = params.engineEnabled,
                        activeColor = EmeraldActive,
                    )
                }
            }
        }

        // Master Power + Audition Strip in luminous Liquid Glass
        item {
            com.example.ui.components.LiquidGlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                cornerRadius = 30.dp,
                accentBorder = if (params.engineEnabled || state.isCaptureActive) EmeraldActive else ElectricCyan,
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (params.engineEnabled) {
                                            androidx.compose.ui.graphics.Brush.linearGradient(
                                                listOf(ElectricCyan, EmeraldActive)
                                            )
                                        } else {
                                            androidx.compose.ui.graphics.Brush.linearGradient(
                                                listOf(
                                                    MaterialTheme.colorScheme.surfaceContainerHighest,
                                                    MaterialTheme.colorScheme.surfaceContainerHigh,
                                                )
                                            )
                                        }
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PowerSettingsNew,
                                    contentDescription = null,
                                    tint = if (params.engineEnabled) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        ElectricCyan.copy(alpha = 0.85f)
                                    },
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (params.engineEnabled) "Live 16D Engine Active" else "Enable Live 16D Engine",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (params.engineEnabled) {
                                        "${params.space.label} • ${String.format(Locale.US, "%.1fs", params.decayTimeMs / 1000f)} decay • $sessionCount session(s)"
                                    } else {
                                        "Runs persistently across all apps in background"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            com.example.ui.components.LiveEqualizerBars(
                                active = isLive,
                                audioLevel = when {
                                    state.isCaptureActive && state.captureLevel > 0.01f -> state.captureLevel
                                    state.isAuditionPlaying -> state.auditionLevel
                                    params.engineEnabled -> 0.65f
                                    else -> 0f
                                },
                                modifier = Modifier.height(24.dp),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = onToggleEngine,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("global_engine_toggle_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (params.engineEnabled) {
                                        EmeraldActive
                                    } else {
                                        ElectricCyan
                                    },
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SurroundSound,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (params.engineEnabled) "Stop All" else "Start 16D",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }

                            OutlinedButton(
                                onClick = onToggleAudition,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("audition_synth_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (state.isAuditionPlaying) WarmAmber else ElectricCyan.copy(alpha = 0.45f),
                                ),
                            ) {
                                Icon(
                                    imageVector = if (state.isAuditionPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = if (state.isAuditionPlaying) WarmAmber else ElectricCyan,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (state.isAuditionPlaying) "Stop Test" else "Hear 16D",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (state.isAuditionPlaying) WarmAmber else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }

                        if (state.captureSupported) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (state.isCaptureActive) EmeraldActive
                                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                            ),
                                    )
                                    Text(
                                        text = if (state.isCaptureActive) {
                                            state.captureStatus
                                        } else if (params.engineEnabled) {
                                            "Engine live • Tap to enable Live Reverb"
                                        } else {
                                            "Starts Vocal/Bass 16D + Live Reverb in 1 tap"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (state.isCaptureActive) EmeraldActive else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (params.engineEnabled && !state.isCaptureActive) {
                                    Surface(
                                        onClick = onToggleLiveCapture,
                                        shape = RoundedCornerShape(50),
                                        color = StadiumViolet.copy(alpha = 0.20f),
                                        border = BorderStroke(1.dp, StadiumViolet.copy(alpha = 0.55f)),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("live_capture_reverb_button"),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.GraphicEq,
                                                contentDescription = null,
                                                tint = StadiumViolet,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = "Enable Reverb",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = StadiumViolet,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Interactive 16D Orbital Soundstage Radar
        item {
            StudioSectionCard(
                modifier = Modifier.widthIn(max = 640.dp),
                accentBorder = if (isLive) ElectricCyan else null,
            ) {
                StudioSectionHeader(
                    icon = Icons.Rounded.Radar,
                    title = "16D Orbital Soundstage",
                    subtitle = if (params.splitBandEnabled) {
                        "Vocals & Bass/Low-Mid rotate on opposite ears"
                    } else {
                        "Smooth 360° auto-orbit around headphones"
                    },
                    trailing = {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ElectricCyan.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = "${displayDeg.toInt()}°",
                                style = MaterialTheme.typography.labelLarge,
                                color = ElectricCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    },
                )
                Spacer(modifier = Modifier.height(12.dp))
                OrbitalSoundstageCanvas(
                    params = params,
                    orbitAngleRad = state.orbitAngleRad,
                    audioLevel = state.auditionLevel,
                    isLive = isLive,
                )
                if (params.splitBandEnabled) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OrbLegendPill(label = "Vocals / High", color = ElectricCyan)
                        Spacer(modifier = Modifier.width(12.dp))
                        OrbLegendPill(label = "Bass / Low-Mid", color = WarmAmber)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))

                // Quick Acoustic Metrics Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MetricChip(
                        label = "SPACE",
                        value = params.space.label.uppercase(Locale.US),
                        accent = StadiumViolet,
                        modifier = Modifier.weight(1f),
                    )
                    MetricChip(
                        label = "ECHO",
                        value = if (params.echoEnabled) "${params.echoDelayMs.toInt()}ms" else "OFF",
                        accent = WarmAmber,
                        modifier = Modifier.weight(1f),
                    )
                    MetricChip(
                        label = "DECAY",
                        value = String.format(Locale.US, "%.1fs", params.decayTimeMs / 1000f),
                        accent = ElectricCyan,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Acoustic Space Selector Row
        item {
            StudioSectionCard(modifier = Modifier.widthIn(max = 640.dp)) {
                StudioSectionHeader(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Studio Reverb Space",
                    subtitle = "Dry, Small, Medium, Large, Hall, Stadium & Cathedral",
                    accentColor = StadiumViolet,
                    trailing = {
                        OutlinedButton(
                            onClick = onOpenReverb,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("open_reverb_studio_button"),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Tune", style = MaterialTheme.typography.labelMedium)
                        }
                    },
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AcousticSpace.entries.forEach { space ->
                        val selected = params.space == space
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
                                .testTag("space_chip_${space.name.lowercase()}"),
                        )
                    }
                }
            }
        }

        // 16D Motion & Spatial Width Rack
        item {
            StudioSectionCard(modifier = Modifier.widthIn(max = 640.dp)) {
                StudioSectionHeader(
                    icon = Icons.Rounded.Hearing,
                    title = "16D Orbit Motion",
                    subtitle = "Headphone panning path & virtual width",
                    accentColor = ElectricCyan,
                    trailing = {
                        Switch(
                            checked = params.orbitEnabled,
                            onCheckedChange = onToggleOrbit,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = ElectricCyan,
                            ),
                            modifier = Modifier.testTag("orbit_enable_switch"),
                        )
                    },
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OrbitMode.entries.forEach { mode ->
                        val selected = params.orbitMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectOrbitMode(mode) },
                            label = {
                                Text(
                                    text = mode.shortLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricCyan.copy(alpha = 0.20f),
                                selectedLabelColor = ElectricCyan,
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("orbit_mode_${mode.name.lowercase()}"),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Vocal / Bass Opposite Split",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Vocals on one side, Bass & Low-Mid on the other ear",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = params.splitBandEnabled,
                        onCheckedChange = onToggleSplitBand,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = WarmAmber,
                        ),
                        modifier = Modifier.testTag("split_band_enable_switch"),
                    )
                }
                StudioSliderRow(
                    label = "Opposite-Side Split",
                    valueText = "${(params.splitBandSeparation * 100).toInt()}%",
                    value = params.splitBandSeparation,
                    valueRange = 0f..1f,
                    onValueChange = onSplitSeparationChange,
                    enabled = params.orbitEnabled && params.splitBandEnabled,
                    accentColor = WarmAmber,
                    helperText = "Higher = stronger Vocal L/R vs Bass & Low-Mid separation",
                    testTag = "slider_split_separation",
                )
                Spacer(modifier = Modifier.height(4.dp))
                StudioSliderRow(
                    label = "Orbit Speed",
                    valueText = String.format(Locale.US, "%.2f Hz", params.orbitSpeedHz),
                    value = params.orbitSpeedHz,
                    valueRange = 0.05f..2.0f,
                    onValueChange = onOrbitSpeedChange,
                    enabled = params.orbitEnabled,
                    accentColor = ElectricCyan,
                    testTag = "slider_orbit_speed",
                )
                StudioSliderRow(
                    label = "Orbit Depth",
                    valueText = "${(params.orbitDepth * 100).toInt()}%",
                    value = params.orbitDepth,
                    valueRange = 0f..1f,
                    onValueChange = onOrbitDepthChange,
                    enabled = params.orbitEnabled,
                    accentColor = ElectricCyan,
                    testTag = "slider_orbit_depth",
                )
                StudioSliderRow(
                    label = "Spatial Width (Virtualizer)",
                    valueText = "${(params.spatialWidth * 100).toInt()}%",
                    value = params.spatialWidth,
                    valueRange = 0f..1f,
                    onValueChange = onSpatialWidthChange,
                    accentColor = StadiumViolet,
                    testTag = "slider_spatial_width",
                )
                StudioSliderRow(
                    label = "Sub Bass Depth",
                    valueText = "${(params.bassBoost * 100).toInt()}%",
                    value = params.bassBoost,
                    valueRange = 0f..1f,
                    onValueChange = onBassBoostChange,
                    accentColor = WarmAmber,
                    testTag = "slider_bass_boost",
                )
            }
        }
    }
}

@Composable
private fun MetricChip(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(
            1.dp,
            androidx.compose.ui.graphics.Brush.linearGradient(
                listOf(
                    androidx.compose.ui.graphics.Color.White.copy(alpha = 0.42f),
                    accent.copy(alpha = 0.42f),
                    androidx.compose.ui.graphics.Color.White.copy(alpha = 0.08f),
                )
            ),
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = accent,
            )
        }
    }
}

@Composable
private fun OrbLegendPill(
    label: String,
    color: androidx.compose.ui.graphics.Color,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(0.8.dp, color.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.90f),
            )
        }
    }
}

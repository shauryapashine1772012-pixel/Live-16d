package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.AudioSourceMode
import com.example.audio.MotionPattern
import com.example.audio.ReverbPreset
import com.example.ui.HexaUiState
import com.example.ui.components.BinauralStageCanvas
import com.example.ui.components.LosslessSectionCard
import com.example.ui.components.ReverbSectionCard
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StudioSectionCard
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.StudioSliderRow
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.StadiumViolet
import com.example.ui.theme.WarmAmber
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    state: HexaUiState,
    onSelectSource: (AudioSourceMode) -> Unit,
    onToggleMaster16D: () -> Unit,
    onSelectPattern: (MotionPattern) -> Unit,
    onPickSong: () -> Unit,
    onToggleSongPlay: () -> Unit,
    onSeekSong: (Long) -> Unit,
    onToggleSongLoop: () -> Unit,
    onToggleTestAudio: () -> Unit,
    onStartLiveCapture: () -> Unit,
    onToggleCapturePause: () -> Unit,
    onStopLiveCapture: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onDepthChange: (Float) -> Unit,
    onHeadShadowChange: (Float) -> Unit,
    onExternalizationChange: (Float) -> Unit,
    onElevationChange: (Float) -> Unit,
    onBassWarmthChange: (Float) -> Unit,
    onStereoWidthChange: (Float) -> Unit,
    onToggleReverb: () -> Unit,
    onSelectReverbPreset: (ReverbPreset) -> Unit,
    onReverbMixChange: (Float) -> Unit,
    onReverbSizeChange: (Float) -> Unit,
    onReverbToneChange: (Float) -> Unit,
    onReverbPreDelayChange: (Float) -> Unit,
    onReverbWidthChange: (Float) -> Unit,
    onReverbLowCutChange: (Float) -> Unit,
    onReverbDiffusionChange: (Float) -> Unit,
    onReverbModulationChange: (Float) -> Unit,
    onToggleLossless: () -> Unit,
    onLosslessClarityChange: (Float) -> Unit,
    onLosslessAirChange: (Float) -> Unit,
    onLosslessBassChange: (Float) -> Unit,
    onLosslessWidthChange: (Float) -> Unit,
    onResetDefaults: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isAnyPlaying = state.songState.isPlaying ||
        state.isTestPlaying ||
        (state.isCaptureActive && !state.isCapturePaused)
    val params = state.params
    val reverb = state.reverb
    val lossless = state.lossless
    val anyEffectOn = params.enabled || reverb.enabled || lossless.enabled

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Header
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
                                brush = Brush.linearGradient(
                                    colors = listOf(Color.White, ElectricCyan, StadiumViolet)
                                )
                            ),
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = StadiumViolet.copy(alpha = 0.16f),
                            border = BorderStroke(
                                1.dp,
                                Brush.horizontalGradient(
                                    listOf(ElectricCyan.copy(alpha = 0.5f), StadiumViolet.copy(alpha = 0.5f))
                                ),
                            ),
                        ) {
                            Text(
                                text = "HRTF",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ElectricCyan,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Text(
                        text = "Use headphones for true binaural 3D orbit",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                StatusPillBadge(
                    label = when {
                        !anyEffectOn -> "DRY"
                        isAnyPlaying -> "LIVE"
                        else -> "READY"
                    },
                    active = isAnyPlaying && anyEffectOn,
                    activeColor = if (anyEffectOn) EmeraldActive else WarmAmber,
                )
            }
        }

        // Source Mode Switcher (My Song / Test 16D / Live Apps)
        item {
            SourceModeBar(
                selectedMode = state.sourceMode,
                onSelectMode = onSelectSource,
                modifier = Modifier.widthIn(max = 640.dp),
            )
        }

        // Active Source Deck
        item {
            StudioSectionCard(
                modifier = Modifier.widthIn(max = 640.dp),
                accentBorder = when (state.sourceMode) {
                    AudioSourceMode.SONG_FILE -> ElectricCyan
                    AudioSourceMode.TEST_AUDIO -> StadiumViolet
                    AudioSourceMode.LIVE_CAPTURE -> WarmAmber
                },
            ) {
                AnimatedContent(
                    targetState = state.sourceMode,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "source_deck",
                ) { mode ->
                    when (mode) {
                        AudioSourceMode.SONG_FILE -> SongDeckContent(
                            state = state,
                            onPickSong = onPickSong,
                            onTogglePlay = onToggleSongPlay,
                            onSeek = onSeekSong,
                            onToggleLoop = onToggleSongLoop,
                        )
                        AudioSourceMode.TEST_AUDIO -> TestAudioDeckContent(
                            isPlaying = state.isTestPlaying,
                            onToggleTest = onToggleTestAudio,
                        )
                        AudioSourceMode.LIVE_CAPTURE -> LiveCaptureDeckContent(
                            isActive = state.isCaptureActive,
                            isPaused = state.isCapturePaused,
                            statusText = state.captureStatusText,
                            drmHint = state.captureDrmSilentHint,
                            onStart = onStartLiveCapture,
                            onTogglePause = onToggleCapturePause,
                            onStop = onStopLiveCapture,
                            onSwitchToSong = { onSelectSource(AudioSourceMode.SONG_FILE) },
                        )
                    }
                }
            }
        }

        // Interactive 3D / 16D Binaural Stage Card
        item {
            StudioSectionCard(
                modifier = Modifier.widthIn(max = 640.dp),
                accentBorder = if (params.enabled) ElectricCyan else null,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    StudioSectionHeader(
                        icon = Icons.Rounded.Headphones,
                        title = "Binaural 16D Stage",
                        subtitle = params.pattern.description,
                        accentColor = ElectricCyan,
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = if (params.enabled) "ON" else "OFF",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (params.enabled) EmeraldActive else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Switch(
                                    checked = params.enabled,
                                    onCheckedChange = { onToggleMaster16D() },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = ElectricCyan,
                                        uncheckedTrackColor = Color.White.copy(alpha = 0.14f),
                                    ),
                                    modifier = Modifier.testTag("master_16d_switch"),
                                )
                            }
                        },
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                BinauralStageCanvas(
                    telemetry = state.telemetry,
                    pattern = params.pattern,
                    enabled = params.enabled,
                    isPlaying = isAnyPlaying,
                    depth = params.depth,
                    elevationRange = params.elevationRange,
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Motion Pattern Selector Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MotionPattern.entries.forEach { pattern ->
                        val selected = params.pattern == pattern
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) {
                                ElectricCyan.copy(alpha = 0.22f)
                            } else {
                                Color.White.copy(alpha = 0.06f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selected) ElectricCyan else Color.White.copy(alpha = 0.16f),
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(bounded = true, color = ElectricCyan),
                                    onClick = { onSelectPattern(pattern) },
                                )
                                .testTag("pattern_chip_${pattern.name.lowercase()}"),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = pattern.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Expanded Lightweight Real-Time Reverb Card
        item {
            ReverbSectionCard(
                reverb = reverb,
                onToggleReverb = onToggleReverb,
                onSelectPreset = onSelectReverbPreset,
                onMixChange = onReverbMixChange,
                onSizeChange = onReverbSizeChange,
                onToneChange = onReverbToneChange,
                onPreDelayChange = onReverbPreDelayChange,
                onWidthChange = onReverbWidthChange,
                onLowCutChange = onReverbLowCutChange,
                onDiffusionChange = onReverbDiffusionChange,
                onModulationChange = onReverbModulationChange,
                modifier = Modifier.widthIn(max = 640.dp),
            )
        }

        // Spatial Physics Tuning Card
        item {
            StudioSectionCard(
                modifier = Modifier.widthIn(max = 640.dp),
                accentBorder = StadiumViolet,
            ) {
                StudioSectionHeader(
                    icon = Icons.Rounded.Tune,
                    title = "16D Acoustics",
                    subtitle = "True ITD delay • spherical head-shadow • pinna cues",
                    accentColor = StadiumViolet,
                    trailing = {
                        TextButton(
                            onClick = onResetDefaults,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("reset_16d_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = "Reset tuning",
                                tint = WarmAmber,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Reset",
                                style = MaterialTheme.typography.labelMedium,
                                color = WarmAmber,
                            )
                        }
                    },
                )

                Spacer(modifier = Modifier.height(14.dp))

                val cycleSec = (1f / params.speedHz.coerceAtLeast(0.03f)).roundToInt()
                StudioSliderRow(
                    label = "Orbit Speed",
                    valueText = "${cycleSec}s / loop",
                    value = params.speedHz,
                    valueRange = 0.03f..0.35f,
                    onValueChange = onSpeedChange,
                    accentColor = ElectricCyan,
                    enabled = params.enabled,
                    helperText = "Smooth speed around your head (default ~8s loop)",
                    testTag = "slider_speed",
                )
                Spacer(modifier = Modifier.height(8.dp))

                StudioSliderRow(
                    label = "3D Depth",
                    valueText = "${(params.depth * 100).roundToInt()}%",
                    value = params.depth,
                    valueRange = 0.1f..1f,
                    onValueChange = onDepthChange,
                    accentColor = StadiumViolet,
                    enabled = params.enabled,
                    helperText = "Controls ITD time delay & front/back separation",
                    testTag = "slider_depth",
                )
                Spacer(modifier = Modifier.height(8.dp))

                StudioSliderRow(
                    label = "Head Shadow (ILD)",
                    valueText = "${(params.headShadow * 100).roundToInt()}%",
                    value = params.headShadow,
                    valueRange = 0f..1f,
                    onValueChange = onHeadShadowChange,
                    accentColor = WarmAmber,
                    enabled = params.enabled,
                    helperText = "Natural high-frequency shadowing on the far ear",
                    testTag = "slider_head_shadow",
                )
                Spacer(modifier = Modifier.height(8.dp))

                StudioSliderRow(
                    label = "Externalization (Out-of-Head)",
                    valueText = "${(params.externalization * 100).roundToInt()}%",
                    value = params.externalization,
                    valueRange = 0f..1f,
                    onValueChange = onExternalizationChange,
                    accentColor = EmeraldActive,
                    enabled = params.enabled,
                    helperText = "Ultra-short Haas reflections — crisp, never muddy",
                    testTag = "slider_externalization",
                )
                Spacer(modifier = Modifier.height(8.dp))

                StudioSliderRow(
                    label = "Elevation Arc",
                    valueText = "${(params.elevationRange * 100).roundToInt()}%",
                    value = params.elevationRange,
                    valueRange = 0f..1f,
                    onValueChange = onElevationChange,
                    accentColor = ElectricCyan,
                    enabled = params.enabled,
                    helperText = "Pinna air cues that lift the sound above your head",
                    testTag = "slider_elevation",
                )
                Spacer(modifier = Modifier.height(8.dp))

                StudioSliderRow(
                    label = "Stereo Width",
                    valueText = "${(params.stereoWidth * 100).roundToInt()}%",
                    value = params.stereoWidth,
                    valueRange = 0f..1f,
                    onValueChange = onStereoWidthChange,
                    accentColor = StadiumViolet,
                    enabled = params.enabled,
                    helperText = "Keeps instruments wide instead of mono-narrow",
                    testTag = "slider_stereo_width",
                )
                Spacer(modifier = Modifier.height(8.dp))

                StudioSliderRow(
                    label = "Bass Anchor",
                    valueText = "${(params.bassWarmth * 100).roundToInt()}%",
                    value = params.bassWarmth,
                    valueRange = 0f..1f,
                    onValueChange = onBassWarmthChange,
                    accentColor = WarmAmber,
                    enabled = params.enabled,
                    helperText = "Keeps sub-bass rich & warm while vocals orbit",
                    testTag = "slider_bass_warmth",
                )
            }
        }

        // Lossless / Hi-Res Clarity Enhancer Card (relocated to lowest section)
        item {
            LosslessSectionCard(
                lossless = lossless,
                onToggle = onToggleLossless,
                onClarityChange = onLosslessClarityChange,
                onAirChange = onLosslessAirChange,
                onBassChange = onLosslessBassChange,
                onWidthChange = onLosslessWidthChange,
                modifier = Modifier.widthIn(max = 640.dp),
            )
        }
    }
}

@Composable
private fun SourceModeBar(
    selectedMode: AudioSourceMode,
    onSelectMode: (AudioSourceMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = Color.White.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            AudioSourceMode.entries.forEach { mode ->
                val selected = mode == selectedMode
                val accent = when (mode) {
                    AudioSourceMode.SONG_FILE -> ElectricCyan
                    AudioSourceMode.TEST_AUDIO -> StadiumViolet
                    AudioSourceMode.LIVE_CAPTURE -> WarmAmber
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .clip(RoundedCornerShape(17.dp))
                        .background(
                            if (selected) {
                                Brush.verticalGradient(
                                    listOf(accent.copy(alpha = 0.30f), accent.copy(alpha = 0.14f))
                                )
                            } else {
                                Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                            }
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = true, color = accent),
                            onClick = { onSelectMode(mode) },
                        )
                        .testTag("source_mode_${mode.name.lowercase()}"),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Surface(
                            modifier = Modifier.matchParentSize(),
                            shape = RoundedCornerShape(17.dp),
                            color = Color.Transparent,
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                        ) {}
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        Text(
                            text = mode.badge,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, letterSpacing = 0.8.sp),
                            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SongDeckContent(
    state: HexaUiState,
    onPickSong: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleLoop: () -> Unit,
) {
    val song = state.songState
    Column(modifier = Modifier.fillMaxWidth()) {
        StudioSectionHeader(
            icon = Icons.Rounded.AudioFile,
            title = if (song.uriString.isBlank()) "Pick Any Song (Pure 16D)" else song.title,
            subtitle = "Zero dry doubling • MP3, M4A, WAV, FLAC, OGG",
            accentColor = ElectricCyan,
        )
        if (song.errorMessage != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = song.errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = CoralAlert,
            )
        }

        if (song.uriString.isNotBlank() && song.durationMs > 0L) {
            Spacer(modifier = Modifier.height(10.dp))
            Slider(
                value = song.positionMs.toFloat().coerceIn(0f, song.durationMs.toFloat()),
                onValueChange = { onSeek(it.toLong()) },
                valueRange = 0f..song.durationMs.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = ElectricCyan,
                    inactiveTrackColor = Color.White.copy(alpha = 0.16f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("song_seek_slider"),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatTime(song.positionMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = formatTime(song.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onPickSong,
                modifier = Modifier
                    .weight(if (song.uriString.isBlank()) 1f else 0.9f)
                    .height(48.dp)
                    .testTag("pick_song_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AudioFile,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (song.uriString.isBlank()) "Choose Song" else "Change",
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (song.uriString.isNotBlank()) {
                Button(
                    onClick = onTogglePlay,
                    modifier = Modifier
                        .weight(1.1f)
                        .height(48.dp)
                        .testTag("song_play_pause_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    if (song.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(
                            imageVector = if (song.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (song.isPlaying) "Pause song" else "Play song",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (song.isPlaying) "Pause" else "Play 16D",
                        fontWeight = FontWeight.Bold,
                    )
                }

                IconButton(
                    onClick = onToggleLoop,
                    modifier = Modifier.testTag("song_loop_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Repeat,
                        contentDescription = "Toggle loop",
                        tint = if (song.isLooping) EmeraldActive else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun TestAudioDeckContent(
    isPlaying: Boolean,
    onToggleTest: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        StudioSectionHeader(
            icon = Icons.Rounded.GraphicEq,
            title = "Built-in 16D Sound Test",
            subtitle = "Deep sub-bass • warm chords • orbiting pluck • airy highs",
            accentColor = StadiumViolet,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Tap below with headphones on to hear true binaural front-to-back, ear-to-ear, and overhead motion instantly with zero doubling.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(14.dp))
        Button(
            onClick = onToggleTest,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("toggle_test_16d_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isPlaying) CoralAlert else StadiumViolet,
                contentColor = if (isPlaying) Color.White else MaterialTheme.colorScheme.onTertiary,
            ),
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.Waves,
                contentDescription = if (isPlaying) "Stop 16D test" else "Start 16D test",
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isPlaying) "Stop Test Audio" else "Play Live 16D Test",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun LiveCaptureDeckContent(
    isActive: Boolean,
    isPaused: Boolean,
    statusText: String,
    drmHint: Boolean,
    onStart: () -> Unit,
    onTogglePause: () -> Unit,
    onStop: () -> Unit,
    onSwitchToSong: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        StudioSectionHeader(
            icon = Icons.Rounded.Hearing,
            title = "Live App Capture (Android 10+)",
            subtitle = statusText,
            accentColor = WarmAmber,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (drmHint) {
                "No capturable sound detected. DRM apps like Spotify/Netflix block capture on Android — use My Song for 100% pure 16D."
            } else {
                "Processes live audio from capture-allowed apps in real time. Tip: for zero dry doubling on your own songs, use the My Song tab."
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (drmHint) WarmAmber else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(14.dp))
        if (!isActive) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onStart,
                    modifier = Modifier
                        .weight(1.25f)
                        .height(48.dp)
                        .testTag("start_live_capture_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WarmAmber,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Start Capture",
                        fontWeight = FontWeight.Bold,
                    )
                }
                OutlinedButton(
                    onClick = onSwitchToSong,
                    modifier = Modifier
                        .weight(0.95f)
                        .height(48.dp)
                        .testTag("switch_to_song_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f)),
                ) {
                    Text(
                        text = "Use My Song",
                        color = ElectricCyan,
                        maxLines = 1,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onTogglePause,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("pause_live_capture_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, WarmAmber.copy(alpha = 0.7f)),
                ) {
                    Icon(
                        imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = null,
                        tint = WarmAmber,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isPaused) "Resume" else "Pause",
                        color = Color.White,
                    )
                }
                Button(
                    onClick = onStop,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("stop_live_capture_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CoralAlert,
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Stop",
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.example.audio.Binaural16DParams
import com.example.audio.LiveCaptureMode
import com.example.audio.LosslessParams
import com.example.audio.MotionPattern
import com.example.audio.ReverbParams
import com.example.audio.ReverbPreset
import com.example.ui.Live16DUiState
import com.example.ui.components.AdbDiagnosticsCard
import com.example.ui.components.BinauralStageCanvas
import com.example.ui.components.GlassAccent
import com.example.ui.components.LosslessSectionCard
import com.example.ui.components.ReverbSectionCard
import com.example.ui.components.StatusIndicator
import com.example.ui.components.StudioSectionCard
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.StudioSliderRow
import com.example.ui.components.StudioSwitch
import com.example.ui.theme.AmberSilk
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CyanPearl
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.OnAmberSilk
import com.example.ui.theme.OnCyanPearl
import com.example.ui.theme.OnOrchid
import com.example.ui.theme.Orchid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.max
import kotlin.math.roundToInt

private fun formatTime(ms: Long): String {
    val totalSec = max(0L, ms / 1000L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "$min:${sec.toString().padStart(2, '0')}"
}

@Composable
fun HomeScreen(
    state: Live16DUiState,
    onSelectSource: (AudioSourceMode) -> Unit,
    onSelectLiveCaptureMode: (LiveCaptureMode) -> Unit,
    onRefreshAdb: () -> Unit,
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
    onUpdateParam: ((Binaural16DParams) -> Binaural16DParams) -> Unit,
    onToggleReverb: () -> Unit,
    onSelectReverbPreset: (ReverbPreset) -> Unit,
    onUpdateReverb: ((ReverbParams) -> ReverbParams) -> Unit,
    onToggleLossless: () -> Unit,
    onUpdateLossless: ((LosslessParams) -> LosslessParams) -> Unit,
    onResetDefaults: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isAnyPlaying = state.songState.isPlaying || state.isTestPlaying || (state.isCaptureActive && !state.isCapturePaused)
    val anyEffectOn = state.params.enabled || state.reverb.enabled || state.lossless.enabled
    val cycleSec = (1f / max(0.03f, state.params.speedHz)).roundToInt()

    val sourceAccent = when (state.sourceMode) {
        AudioSourceMode.LIVE_CAPTURE -> GlassAccent.AMBER
        AudioSourceMode.SONG_FILE -> GlassAccent.CYAN
        AudioSourceMode.TEST_AUDIO -> GlassAccent.VIOLET
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Live 16D",
                                style = MaterialTheme.typography.displaySmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "HRTF",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = CyanPearl,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Orchid.copy(alpha = 0.18f))
                                    .border(1.dp, CyanPearl.copy(alpha = 0.48f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = "Use headphones for smooth constant-power 16D orbit",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    StatusIndicator(
                        label = when {
                            !anyEffectOn -> "DRY"
                            isAnyPlaying -> "LIVE"
                            else -> "READY"
                        },
                        active = isAnyPlaying && anyEffectOn,
                        activeColor = if (anyEffectOn) EmeraldLive else AmberSilk
                    )
                }
            }

            // 2. Source Switcher (Live Apps first!)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AudioSourceMode.entries.forEach { mode ->
                        val selected = mode == state.sourceMode
                        val accent = when (mode) {
                            AudioSourceMode.LIVE_CAPTURE -> AmberSilk
                            AudioSourceMode.SONG_FILE -> CyanPearl
                            AudioSourceMode.TEST_AUDIO -> Orchid
                        }
                        Surface(
                            onClick = { onSelectSource(mode) },
                            shape = RoundedCornerShape(17.dp),
                            color = Color.Transparent,
                            border = BorderStroke(
                                1.dp,
                                if (selected) accent.copy(alpha = 0.65f) else Color.Transparent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(17.dp))
                                .background(
                                    if (selected) {
                                        Brush.verticalGradient(
                                            listOf(accent.copy(alpha = 0.30f), accent.copy(alpha = 0.12f))
                                        )
                                    } else {
                                        Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                                    }
                                )
                                .testTag("source_tab_${mode.name.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 12.sp
                                    ),
                                    color = if (selected) TextPrimary else TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = mode.badge,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                    color = if (selected) accent else TextSecondary.copy(alpha = 0.58f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // 3. Active Source Deck
            item {
                StudioSectionCard(accent = sourceAccent) {
                    when (state.sourceMode) {
                        AudioSourceMode.LIVE_CAPTURE -> {
                            StudioSectionHeader(
                                icon = Icons.Rounded.Hearing,
                                title = "Live Apps Capture",
                                subtitle = state.captureStatusText,
                                accentColor = AmberSilk
                            )
                            Spacer(Modifier.height(10.dp))
                            // Mode toggle: Anti-Double (Zero Echo) vs Full 16D Orbit
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LiveCaptureMode.entries.forEach { mode ->
                                    val selected = state.liveCaptureMode == mode
                                    Surface(
                                        onClick = { onSelectLiveCaptureMode(mode) },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) AmberSilk.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.05f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) AmberSilk else Color.White.copy(alpha = 0.16f)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("capture_mode_${mode.name.lowercase()}")
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                                            Text(
                                                text = mode.label,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                ),
                                                color = if (selected) TextPrimary else TextSecondary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = when {
                                    state.captureDrmSilentHint ->
                                        "No capturable audio detected. Some DRM apps block capture — try YouTube/Games or use My Song for 100% pure 16D."
                                    state.liveCaptureMode == LiveCaptureMode.ANTI_DOUBLE && !state.reverb.enabled ->
                                        "Anti-Double ON (zero echo/feedback). Turn ON Reverb below for wide 16D space, or pick Full 16D with source muted."
                                    else -> state.liveCaptureMode.subtitle
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.captureDrmSilentHint) AmberSilk else TextSecondary
                            )
                            Spacer(Modifier.height(14.dp))
                            if (!state.isCaptureActive) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = onStartLiveCapture,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = AmberSilk,
                                            contentColor = OnAmberSilk
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1.25f)
                                            .height(48.dp)
                                            .testTag("start_live_capture_button")
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Start Capture", fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { onSelectSource(AudioSourceMode.SONG_FILE) },
                                        border = BorderStroke(1.dp, CyanPearl.copy(alpha = 0.6f)),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(0.95f)
                                            .height(48.dp)
                                            .testTag("switch_to_song_button")
                                    ) {
                                        Text("Use My Song", color = CyanPearl, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onToggleCapturePause,
                                        border = BorderStroke(1.dp, AmberSilk.copy(alpha = 0.7f)),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("pause_capture_button")
                                    ) {
                                        Icon(
                                            if (state.isCapturePaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                            contentDescription = null,
                                            tint = AmberSilk,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            if (state.isCapturePaused) "Resume" else "Pause",
                                            color = TextPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Button(
                                        onClick = onStopLiveCapture,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = CoralAlert,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("stop_capture_button")
                                    ) {
                                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Stop", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        AudioSourceMode.SONG_FILE -> {
                            StudioSectionHeader(
                                icon = Icons.Rounded.AudioFile,
                                title = if (state.songState.hasSong) state.songState.title else "Pick Any Song (Pure 16D)",
                                subtitle = "100% HRTF 16D · zero dry doubling · MP3, M4A, WAV, FLAC",
                                accentColor = CyanPearl
                            )
                            state.songState.errorMessage?.let { err ->
                                Spacer(Modifier.height(8.dp))
                                Text(err, style = MaterialTheme.typography.bodySmall, color = CoralAlert)
                            }
                            if (state.songState.hasSong && state.songState.durationMs > 0L) {
                                Spacer(Modifier.height(10.dp))
                                Slider(
                                    value = state.songState.positionMs.toFloat().coerceIn(0f, state.songState.durationMs.toFloat()),
                                    onValueChange = { onSeekSong(it.toLong()) },
                                    valueRange = 0f..state.songState.durationMs.toFloat(),
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color.White,
                                        activeTrackColor = CyanPearl,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                                    )
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(formatTime(state.songState.positionMs), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    Text(formatTime(state.songState.durationMs), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = onPickSong,
                                    border = BorderStroke(1.dp, CyanPearl.copy(alpha = 0.65f)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("pick_song_button")
                                ) {
                                    Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = CyanPearl, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        if (state.songState.hasSong) "Change" else "Choose Song",
                                        color = TextPrimary,
                                        maxLines = 1
                                    )
                                }
                                if (state.songState.hasSong) {
                                    Button(
                                        onClick = onToggleSongPlay,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = CyanPearl,
                                            contentColor = OnCyanPearl
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1.2f)
                                            .height(48.dp)
                                            .testTag("toggle_song_play_button")
                                    ) {
                                        if (state.songState.isLoading) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = OnCyanPearl)
                                        } else {
                                            Icon(
                                                if (state.songState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            if (state.songState.isPlaying) "Pause" else "Play 16D",
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                    Surface(
                                        onClick = onToggleSongLoop,
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color.White.copy(alpha = 0.06f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (state.songState.isLooping) EmeraldLive.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.16f)
                                        ),
                                        modifier = Modifier.size(48.dp).testTag("toggle_loop_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.Repeat,
                                                contentDescription = "Toggle song loop",
                                                tint = if (state.songState.isLooping) EmeraldLive else TextSecondary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        AudioSourceMode.TEST_AUDIO -> {
                            StudioSectionHeader(
                                icon = Icons.Rounded.GraphicEq,
                                title = "Built-in 16D Sound Test",
                                subtitle = "Deep sub-bass · warm chords · orbiting pluck · airy highs",
                                accentColor = Orchid
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Put on headphones to hear smooth, constant-power binaural 360° motion with zero doubling.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Spacer(Modifier.height(14.dp))
                            Button(
                                onClick = onToggleTestAudio,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (state.isTestPlaying) CoralAlert else Orchid,
                                    contentColor = if (state.isTestPlaying) Color.White else OnOrchid
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("toggle_test_audio_button")
                            ) {
                                Icon(
                                    if (state.isTestPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (state.isTestPlaying) "Stop Test Audio" else "Play Live 16D Test",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // 4. Binaural 16D Stage Card (non-touch visual sphere)
            item {
                StudioSectionCard(accent = if (state.params.enabled) GlassAccent.CYAN else GlassAccent.NONE) {
                    StudioSectionHeader(
                        icon = Icons.Rounded.Headphones,
                        title = "Binaural 16D Stage",
                        subtitle = state.params.pattern.description,
                        accentColor = CyanPearl,
                        trailing = {
                            StudioSwitch(
                                checked = state.params.enabled,
                                onCheckedChange = { onToggleMaster16D() },
                                accentColor = CyanPearl,
                                contentDescriptionText = "Toggle Binaural 16D"
                            )
                        }
                    )
                    Spacer(Modifier.height(12.dp))
                    BinauralStageCanvas(
                        telemetry = state.telemetry,
                        pattern = state.params.pattern,
                        enabled = state.params.enabled,
                        isPlaying = isAnyPlaying,
                        depth = state.params.depth,
                        elevationRange = state.params.elevationRange
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MotionPattern.entries.forEach { pattern ->
                            val selected = state.params.pattern == pattern
                            Surface(
                                onClick = { onSelectPattern(pattern) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) CyanPearl.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f),
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) CyanPearl else Color.White.copy(alpha = 0.16f)
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("pattern_${pattern.name.lowercase()}")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = pattern.label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) TextPrimary else TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Real-Time Reverb Card (8 presets + 8 controls)
            item {
                ReverbSectionCard(
                    reverb = state.reverb,
                    onToggleReverb = onToggleReverb,
                    onSelectPreset = onSelectReverbPreset,
                    onUpdate = onUpdateReverb
                )
            }

            // 6. 16D Acoustics Card
            item {
                StudioSectionCard(accent = GlassAccent.VIOLET) {
                    StudioSectionHeader(
                        icon = Icons.Rounded.Tune,
                        title = "16D Acoustics",
                        subtitle = "Equal-power pan · ITD delay · smooth HRTF cues",
                        accentColor = Orchid,
                        trailing = {
                            TextButton(
                                onClick = onResetDefaults,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("reset_defaults_button")
                            ) {
                                Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = AmberSilk, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Reset", color = AmberSilk, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    )
                    Spacer(Modifier.height(12.dp))
                    StudioSliderRow(
                        label = "Orbit Speed",
                        valueText = "${cycleSec}s / loop",
                        value = state.params.speedHz,
                        valueRange = 0.03f..0.35f,
                        onValueChange = { v -> onUpdateParam { it.copy(speedHz = v) } },
                        accentColor = CyanPearl,
                        enabled = state.params.enabled,
                        helperText = "Silky smooth loop around your head (default ~8s)"
                    )
                    StudioSliderRow(
                        label = "3D Depth",
                        valueText = "${(state.params.depth * 100).roundToInt()}%",
                        value = state.params.depth,
                        valueRange = 0.1f..1f,
                        onValueChange = { v -> onUpdateParam { it.copy(depth = v) } },
                        accentColor = Orchid,
                        enabled = state.params.enabled,
                        helperText = "ITD time delay & front-to-back separation"
                    )
                    StudioSliderRow(
                        label = "Head Shadow (ILD)",
                        valueText = "${(state.params.headShadow * 100).roundToInt()}%",
                        value = state.params.headShadow,
                        valueRange = 0f..1f,
                        onValueChange = { v -> onUpdateParam { it.copy(headShadow = v) } },
                        accentColor = AmberSilk,
                        enabled = state.params.enabled,
                        helperText = "Natural high-frequency shadowing on the far ear"
                    )
                    StudioSliderRow(
                        label = "Externalization (Haas Space)",
                        valueText = "${(state.params.externalization * 100).roundToInt()}%",
                        value = state.params.externalization,
                        valueRange = 0f..1f,
                        onValueChange = { v -> onUpdateParam { it.copy(externalization = v) } },
                        accentColor = EmeraldLive,
                        enabled = state.params.enabled,
                        helperText = "Tight <13 ms reflections — crisp, never doubled"
                    )
                    StudioSliderRow(
                        label = "Elevation Arc",
                        valueText = "${(state.params.elevationRange * 100).roundToInt()}%",
                        value = state.params.elevationRange,
                        valueRange = 0f..1f,
                        onValueChange = { v -> onUpdateParam { it.copy(elevationRange = v) } },
                        accentColor = CyanPearl,
                        enabled = state.params.enabled,
                        helperText = "Pinna air cues that lift sound overhead"
                    )
                    StudioSliderRow(
                        label = "Stereo Width",
                        valueText = "${(state.params.stereoWidth * 100).roundToInt()}%",
                        value = state.params.stereoWidth,
                        valueRange = 0f..1f,
                        onValueChange = { v -> onUpdateParam { it.copy(stereoWidth = v) } },
                        accentColor = Orchid,
                        enabled = state.params.enabled,
                        helperText = "Keeps instruments wide around the stage"
                    )
                    StudioSliderRow(
                        label = "Bass Anchor",
                        valueText = "${(state.params.bassWarmth * 100).roundToInt()}%",
                        value = state.params.bassWarmth,
                        valueRange = 0f..1f,
                        onValueChange = { v -> onUpdateParam { it.copy(bassWarmth = v) } },
                        accentColor = AmberSilk,
                        enabled = state.params.enabled,
                        helperText = "Keeps sub-bass rich & warm while vocals orbit"
                    )
                }
            }

            // 7. Real ADB & Permissions Diagnostics Panel (Android 11 & below only)
            if (state.adbReport.adbSupported) {
                item {
                    AdbDiagnosticsCard(
                        report = state.adbReport,
                        onRefresh = onRefreshAdb
                    )
                }
            }

            // 8. Lossless HD Audio Card (lowest bottom position)
            item {
                LosslessSectionCard(
                    lossless = state.lossless,
                    onToggle = onToggleLossless,
                    onUpdate = onUpdateLossless
                )
            }
        }
    }
}

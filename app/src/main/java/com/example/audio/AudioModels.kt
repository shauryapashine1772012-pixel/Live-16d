package com.example.audio

import android.media.audiofx.PresetReverb

enum class OrbitMode(val label: String, val shortLabel: String) {
    VIRAL_16D("Viral 16D Wave", "16D WAVE"),
    CIRCULAR("Circular 360°", "360°"),
    FIGURE_EIGHT("Figure-8 Cross", "FIG-8"),
    STADIUM_SWEEP("Stadium Arc", "SWEEP"),
}

enum class ReverbBackend(val label: String, val shortLabel: String) {
    AUTO("Auto (Env)", "AUTO"),
    ENV("Env Reverb", "ENV"),
    PRESET("Preset Reverb", "PRESET"),
}

enum class AcousticSpace(
    val label: String,
    val presetReverbId: Short,
    val defaultRoomLevel: Float,
    val defaultStadiumMix: Float,
    val defaultDecayMs: Float,
    val defaultPreDelayMs: Float,
    val defaultDiffusion: Float,
    val defaultDensity: Float,
    val defaultEchoDelayMs: Float,
    val defaultEchoFeedback: Float,
    val defaultEchoMix: Float,
) {
    OFF(
        label = "Dry",
        presetReverbId = PresetReverb.PRESET_NONE,
        defaultRoomLevel = 0.0f,
        defaultStadiumMix = 0.0f,
        defaultDecayMs = 200f,
        defaultPreDelayMs = 0f,
        defaultDiffusion = 0.50f,
        defaultDensity = 0.50f,
        defaultEchoDelayMs = 180f,
        defaultEchoFeedback = 0.0f,
        defaultEchoMix = 0.0f,
    ),
    SMALL(
        label = "Small",
        presetReverbId = PresetReverb.PRESET_SMALLROOM,
        defaultRoomLevel = 0.72f,
        defaultStadiumMix = 0.28f,
        defaultDecayMs = 600f,
        defaultPreDelayMs = 10f,
        defaultDiffusion = 0.78f,
        defaultDensity = 0.85f,
        defaultEchoDelayMs = 120f,
        defaultEchoFeedback = 0.18f,
        defaultEchoMix = 0.16f,
    ),
    MEDIUM(
        label = "Medium",
        presetReverbId = PresetReverb.PRESET_MEDIUMROOM,
        defaultRoomLevel = 0.76f,
        defaultStadiumMix = 0.48f,
        defaultDecayMs = 1400f,
        defaultPreDelayMs = 20f,
        defaultDiffusion = 0.82f,
        defaultDensity = 0.82f,
        defaultEchoDelayMs = 220f,
        defaultEchoFeedback = 0.28f,
        defaultEchoMix = 0.24f,
    ),
    LARGE(
        label = "Large",
        presetReverbId = PresetReverb.PRESET_LARGEROOM,
        defaultRoomLevel = 0.74f,
        defaultStadiumMix = 0.68f,
        defaultDecayMs = 2600f,
        defaultPreDelayMs = 30f,
        defaultDiffusion = 0.86f,
        defaultDensity = 0.82f,
        defaultEchoDelayMs = 310f,
        defaultEchoFeedback = 0.36f,
        defaultEchoMix = 0.32f,
    ),
    HALL(
        label = "Hall",
        presetReverbId = PresetReverb.PRESET_MEDIUMHALL,
        defaultRoomLevel = 0.66f,
        defaultStadiumMix = 0.84f,
        defaultDecayMs = 4200f,
        defaultPreDelayMs = 44f,
        defaultDiffusion = 0.90f,
        defaultDensity = 0.86f,
        defaultEchoDelayMs = 390f,
        defaultEchoFeedback = 0.42f,
        defaultEchoMix = 0.36f,
    ),
    STADIUM(
        label = "Stadium",
        presetReverbId = PresetReverb.PRESET_LARGEHALL,
        defaultRoomLevel = 0.56f,
        defaultStadiumMix = 0.94f,
        defaultDecayMs = 8200f,
        defaultPreDelayMs = 66f,
        defaultDiffusion = 0.94f,
        defaultDensity = 0.88f,
        defaultEchoDelayMs = 520f,
        defaultEchoFeedback = 0.52f,
        defaultEchoMix = 0.44f,
    ),
    CATHEDRAL(
        label = "Cathedral",
        presetReverbId = PresetReverb.PRESET_PLATE,
        defaultRoomLevel = 0.48f,
        defaultStadiumMix = 0.98f,
        defaultDecayMs = 12400f,
        defaultPreDelayMs = 82f,
        defaultDiffusion = 0.96f,
        defaultDensity = 0.92f,
        defaultEchoDelayMs = 650f,
        defaultEchoFeedback = 0.58f,
        defaultEchoMix = 0.48f,
    ),
}

enum class ReverbFocusTab(val label: String) {
    ROOM("Room Reverb"),
    STADIUM("Hall / Stadium"),
}

data class AudioDspParams(
    val engineEnabled: Boolean = false,
    val space: AcousticSpace = AcousticSpace.HALL,
    val reverbBackend: ReverbBackend = ReverbBackend.AUTO,
    val orbitEnabled: Boolean = true,
    val orbitMode: OrbitMode = OrbitMode.CIRCULAR,
    val orbitSpeedHz: Float = 0.28f,          // 0.05..2.0 Hz
    val orbitDepth: Float = 0.94f,            // 0..1
    val splitBandEnabled: Boolean = true,     // Vocals one side, Bass & Low-Mid opposite side
    val splitBandSeparation: Float = 0.90f,   // 0..1 opposite-ear Vocal/Bass separation strength
    val spatialWidth: Float = 0.90f,          // 0..1 (Virtualizer strength)
    val bassBoost: Float = 0.48f,             // 0..1 (BassBoost strength)

    // Room Reverb
    val roomLevel: Float = 0.66f,             // 0..1
    val roomDensity: Float = 0.84f,           // 0..1
    val diffusion: Float = 0.90f,             // 0..1
    val earlyReflections: Float = 0.68f,      // 0..1

    // Hall / Stadium Reverb
    val stadiumMix: Float = 0.84f,            // 0..1 (master reverb wet / hall level)
    val preDelayMs: Float = 44f,              // 0..100 ms
    val hfDampingRatio: Float = 0.82f,        // 0.10..2.00

    // Echo
    val echoEnabled: Boolean = true,
    val echoDelayMs: Float = 390f,            // 50..1200 ms
    val echoFeedback: Float = 0.42f,          // 0..0.92
    val echoMix: Float = 0.36f,               // 0..1
    val echoPingPong: Float = 0.80f,          // 0..1

    // Decay
    val decayTimeMs: Float = 4200f,           // 100..20000 ms
) {
    fun withSpaceDefaults(targetSpace: AcousticSpace): AudioDspParams = copy(
        space = targetSpace,
        roomLevel = targetSpace.defaultRoomLevel,
        stadiumMix = targetSpace.defaultStadiumMix,
        decayTimeMs = targetSpace.defaultDecayMs,
        preDelayMs = targetSpace.defaultPreDelayMs,
        diffusion = targetSpace.defaultDiffusion,
        roomDensity = targetSpace.defaultDensity,
        echoDelayMs = targetSpace.defaultEchoDelayMs,
        echoFeedback = targetSpace.defaultEchoFeedback,
        echoMix = targetSpace.defaultEchoMix,
    )
}

data class AudioPreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val params: AudioDspParams,
    val isCustom: Boolean = false,
)

object BuiltInPresets {
    val ALL: List<AudioPreset> = listOf(
        AudioPreset(
            id = "preset_viral_16d_deewane",
            name = "Viral 16D (Deewane Vibe)",
            subtitle = "Slow 9s hypnotic ear-linger orbit, deep bass, dreamy Hall & Vocal/Bass split",
            params = AudioDspParams(
                space = AcousticSpace.HALL,
                orbitEnabled = true,
                orbitMode = OrbitMode.VIRAL_16D,
                orbitSpeedHz = 0.11f,
                orbitDepth = 0.96f,
                splitBandEnabled = true,
                splitBandSeparation = 0.94f,
                spatialWidth = 0.98f,
                bassBoost = 0.64f,
                roomLevel = 0.62f,
                roomDensity = 0.88f,
                diffusion = 0.94f,
                earlyReflections = 0.72f,
                stadiumMix = 0.88f,
                preDelayMs = 52f,
                hfDampingRatio = 0.64f,
                echoEnabled = true,
                echoDelayMs = 340f,
                echoFeedback = 0.36f,
                echoMix = 0.32f,
                echoPingPong = 0.88f,
                decayTimeMs = 6200f,
            ),
        ),
        AudioPreset(
            id = "preset_16d_concert",
            name = "16D Vocal/Bass Split",
            subtitle = "Vocals on one side, deep Bass & Low-Mid opposite + Concert Hall",
            params = AudioDspParams(
                space = AcousticSpace.HALL,
                orbitEnabled = true,
                orbitMode = OrbitMode.CIRCULAR,
                orbitSpeedHz = 0.28f,
                orbitDepth = 0.96f,
                splitBandEnabled = true,
                splitBandSeparation = 0.92f,
                spatialWidth = 0.92f,
                bassBoost = 0.48f,
                roomLevel = 0.66f,
                roomDensity = 0.86f,
                diffusion = 0.90f,
                earlyReflections = 0.68f,
                stadiumMix = 0.84f,
                preDelayMs = 44f,
                hfDampingRatio = 0.82f,
                echoEnabled = true,
                echoDelayMs = 390f,
                echoFeedback = 0.42f,
                echoMix = 0.36f,
                echoPingPong = 0.80f,
                decayTimeMs = 4200f,
            ),
        ),
        AudioPreset(
            id = "preset_small_room",
            name = "Small Room Reverb",
            subtitle = "Intimate tight booth with crisp L/R Vocal & Bass split",
            params = AudioDspParams(
                space = AcousticSpace.SMALL,
                orbitEnabled = true,
                orbitMode = OrbitMode.FIGURE_EIGHT,
                orbitSpeedHz = 0.24f,
                orbitDepth = 0.86f,
                splitBandEnabled = true,
                splitBandSeparation = 0.85f,
                spatialWidth = 0.80f,
                bassBoost = 0.36f,
                roomLevel = 0.72f,
                roomDensity = 0.85f,
                diffusion = 0.78f,
                earlyReflections = 0.66f,
                stadiumMix = 0.30f,
                preDelayMs = 10f,
                hfDampingRatio = 1.05f,
                echoEnabled = true,
                echoDelayMs = 120f,
                echoFeedback = 0.18f,
                echoMix = 0.16f,
                echoPingPong = 0.56f,
                decayTimeMs = 600f,
            ),
        ),
        AudioPreset(
            id = "preset_medium_room",
            name = "Medium Studio Room",
            subtitle = "Balanced warm live-room acoustics for everyday listening",
            params = AudioDspParams(
                space = AcousticSpace.MEDIUM,
                orbitEnabled = true,
                orbitMode = OrbitMode.CIRCULAR,
                orbitSpeedHz = 0.26f,
                orbitDepth = 0.90f,
                splitBandEnabled = true,
                splitBandSeparation = 0.88f,
                spatialWidth = 0.86f,
                bassBoost = 0.42f,
                roomLevel = 0.76f,
                roomDensity = 0.82f,
                diffusion = 0.82f,
                earlyReflections = 0.68f,
                stadiumMix = 0.48f,
                preDelayMs = 20f,
                hfDampingRatio = 0.96f,
                echoEnabled = true,
                echoDelayMs = 220f,
                echoFeedback = 0.28f,
                echoMix = 0.24f,
                echoPingPong = 0.68f,
                decayTimeMs = 1400f,
            ),
        ),
        AudioPreset(
            id = "preset_large_room",
            name = "Large Wooden Chamber",
            subtitle = "Wide airy chamber with clear opposite-ear bass warmth",
            params = AudioDspParams(
                space = AcousticSpace.LARGE,
                orbitEnabled = true,
                orbitMode = OrbitMode.STADIUM_SWEEP,
                orbitSpeedHz = 0.22f,
                orbitDepth = 0.92f,
                splitBandEnabled = true,
                splitBandSeparation = 0.90f,
                spatialWidth = 0.90f,
                bassBoost = 0.46f,
                roomLevel = 0.74f,
                roomDensity = 0.82f,
                diffusion = 0.86f,
                earlyReflections = 0.72f,
                stadiumMix = 0.68f,
                preDelayMs = 30f,
                hfDampingRatio = 0.88f,
                echoEnabled = true,
                echoDelayMs = 310f,
                echoFeedback = 0.36f,
                echoMix = 0.32f,
                echoPingPong = 0.76f,
                decayTimeMs = 2600f,
            ),
        ),
        AudioPreset(
            id = "preset_mega_stadium",
            name = "Mega Stadium 16D",
            subtitle = "Arena-scale 8.5s tail with rolling echo & wide bass split",
            params = AudioDspParams(
                space = AcousticSpace.STADIUM,
                orbitEnabled = true,
                orbitMode = OrbitMode.STADIUM_SWEEP,
                orbitSpeedHz = 0.18f,
                orbitDepth = 0.98f,
                splitBandEnabled = true,
                splitBandSeparation = 0.94f,
                spatialWidth = 1.0f,
                bassBoost = 0.58f,
                roomLevel = 0.56f,
                roomDensity = 0.88f,
                diffusion = 0.94f,
                earlyReflections = 0.74f,
                stadiumMix = 0.94f,
                preDelayMs = 66f,
                hfDampingRatio = 0.68f,
                echoEnabled = true,
                echoDelayMs = 520f,
                echoFeedback = 0.52f,
                echoMix = 0.44f,
                echoPingPong = 0.90f,
                decayTimeMs = 8500f,
            ),
        ),
        AudioPreset(
            id = "preset_cathedral_echo",
            name = "Cathedral Echo",
            subtitle = "Towering 12s decay with silky ping-pong vocal shimmer",
            params = AudioDspParams(
                space = AcousticSpace.CATHEDRAL,
                orbitEnabled = true,
                orbitMode = OrbitMode.CIRCULAR,
                orbitSpeedHz = 0.15f,
                orbitDepth = 0.96f,
                splitBandEnabled = true,
                splitBandSeparation = 0.90f,
                spatialWidth = 0.98f,
                bassBoost = 0.38f,
                roomLevel = 0.48f,
                roomDensity = 0.92f,
                diffusion = 0.96f,
                earlyReflections = 0.76f,
                stadiumMix = 0.98f,
                preDelayMs = 82f,
                hfDampingRatio = 0.52f,
                echoEnabled = true,
                echoDelayMs = 650f,
                echoFeedback = 0.58f,
                echoMix = 0.48f,
                echoPingPong = 0.94f,
                decayTimeMs = 12400f,
            ),
        ),
        AudioPreset(
            id = "preset_midnight_club",
            name = "Midnight Bass Split",
            subtitle = "Punchy bass opposite crisp vocals, brisk 16D orbit",
            params = AudioDspParams(
                space = AcousticSpace.MEDIUM,
                orbitEnabled = true,
                orbitMode = OrbitMode.FIGURE_EIGHT,
                orbitSpeedHz = 0.48f,
                orbitDepth = 0.98f,
                splitBandEnabled = true,
                splitBandSeparation = 1.0f,
                spatialWidth = 0.94f,
                bassBoost = 0.80f,
                roomLevel = 0.72f,
                roomDensity = 0.80f,
                diffusion = 0.78f,
                earlyReflections = 0.68f,
                stadiumMix = 0.48f,
                preDelayMs = 18f,
                hfDampingRatio = 0.92f,
                echoEnabled = true,
                echoDelayMs = 240f,
                echoFeedback = 0.42f,
                echoMix = 0.36f,
                echoPingPong = 0.88f,
                decayTimeMs = 2100f,
            ),
        ),
    )
}

data class PermissionStatusItem(
    val id: String,
    val title: String,
    val permissionName: String,
    val description: String,
    val isGranted: Boolean,
    val adbCommand: String? = null,
    val isAdbPermission: Boolean = false,
)

data class HardwareEffectInfo(
    val name: String,
    val type: String,
    val implementor: String,
)

data class ActiveSessionInfo(
    val sessionId: Int,
    val packageName: String,
    val attachedEffects: List<String>,
)

data class SystemDiagnostics(
    val packageName: String = "",
    val modifyAudioGranted: Boolean = false,
    val postNotificationsGranted: Boolean = false,
    val dumpPermissionGranted: Boolean = false,
    val writeSecureSettingsGranted: Boolean = false,
    val ignoringBatteryOptimizations: Boolean = false,
    val foregroundServiceRunning: Boolean = false,
    val dynamicsAvailable: Boolean = false,
    val equalizerAvailable: Boolean = false,
    val envReverbAvailable: Boolean = false,
    val virtualizerAvailable: Boolean = false,
    val bassBoostAvailable: Boolean = false,
    val presetReverbAvailable: Boolean = false,
    val sessionZeroAttached: Boolean = false,
    val adbScanStatus: String = "Idle",
    val diagnosticLog: String = "",
    val engineStatusNote: String = "Standby",
    val permissions: List<PermissionStatusItem> = emptyList(),
    val adbCommands: List<AdbCommandItem> = emptyList(),
    val hardwareEffects: List<HardwareEffectInfo> = emptyList(),
    val activeSessions: List<ActiveSessionInfo> = emptyList(),
)

data class AdbCommandItem(
    val id: String,
    val title: String,
    val description: String,
    val command: String,
    val verifiedGranted: Boolean? = null,
)

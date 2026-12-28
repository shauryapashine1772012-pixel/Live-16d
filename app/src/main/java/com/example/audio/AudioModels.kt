package com.example.audio

import android.media.audiofx.PresetReverb

enum class OrbitMode(val label: String, val shortLabel: String) {
    CIRCULAR("Circular 360°", "360°"),
    FIGURE_EIGHT("Figure-8 Cross", "FIG-8"),
    STADIUM_SWEEP("Stadium Arc", "SWEEP"),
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
    SMALL(
        label = "Small",
        presetReverbId = PresetReverb.PRESET_SMALLROOM,
        defaultRoomLevel = 0.65f,
        defaultStadiumMix = 0.24f,
        defaultDecayMs = 550f,
        defaultPreDelayMs = 8f,
        defaultDiffusion = 0.78f,
        defaultDensity = 0.85f,
        defaultEchoDelayMs = 110f,
        defaultEchoFeedback = 0.18f,
        defaultEchoMix = 0.16f,
    ),
    MEDIUM(
        label = "Medium",
        presetReverbId = PresetReverb.PRESET_MEDIUMROOM,
        defaultRoomLevel = 0.72f,
        defaultStadiumMix = 0.44f,
        defaultDecayMs = 1350f,
        defaultPreDelayMs = 18f,
        defaultDiffusion = 0.82f,
        defaultDensity = 0.82f,
        defaultEchoDelayMs = 210f,
        defaultEchoFeedback = 0.28f,
        defaultEchoMix = 0.24f,
    ),
    LARGE(
        label = "Large",
        presetReverbId = PresetReverb.PRESET_LARGEROOM,
        defaultRoomLevel = 0.68f,
        defaultStadiumMix = 0.66f,
        defaultDecayMs = 2650f,
        defaultPreDelayMs = 28f,
        defaultDiffusion = 0.86f,
        defaultDensity = 0.80f,
        defaultEchoDelayMs = 310f,
        defaultEchoFeedback = 0.36f,
        defaultEchoMix = 0.32f,
    ),
    HALL(
        label = "Hall",
        presetReverbId = PresetReverb.PRESET_LARGEHALL,
        defaultRoomLevel = 0.60f,
        defaultStadiumMix = 0.82f,
        defaultDecayMs = 4200f,
        defaultPreDelayMs = 42f,
        defaultDiffusion = 0.90f,
        defaultDensity = 0.84f,
        defaultEchoDelayMs = 390f,
        defaultEchoFeedback = 0.44f,
        defaultEchoMix = 0.38f,
    ),
    STADIUM(
        label = "Stadium",
        presetReverbId = PresetReverb.PRESET_LARGEHALL,
        defaultRoomLevel = 0.48f,
        defaultStadiumMix = 0.94f,
        defaultDecayMs = 8800f,
        defaultPreDelayMs = 68f,
        defaultDiffusion = 0.94f,
        defaultDensity = 0.88f,
        defaultEchoDelayMs = 540f,
        defaultEchoFeedback = 0.56f,
        defaultEchoMix = 0.48f,
    ),
    CATHEDRAL(
        label = "Cathedral",
        presetReverbId = PresetReverb.PRESET_PLATE,
        defaultRoomLevel = 0.42f,
        defaultStadiumMix = 0.98f,
        defaultDecayMs = 13800f,
        defaultPreDelayMs = 86f,
        defaultDiffusion = 0.96f,
        defaultDensity = 0.92f,
        defaultEchoDelayMs = 680f,
        defaultEchoFeedback = 0.64f,
        defaultEchoMix = 0.52f,
    ),
    CUSTOM_IRS(
        label = "Custom IRS",
        presetReverbId = PresetReverb.PRESET_LARGEHALL,
        defaultRoomLevel = 0.60f,
        defaultStadiumMix = 0.88f,
        defaultDecayMs = 3600f,
        defaultPreDelayMs = 24f,
        defaultDiffusion = 0.90f,
        defaultDensity = 0.88f,
        defaultEchoDelayMs = 340f,
        defaultEchoFeedback = 0.32f,
        defaultEchoMix = 0.28f,
    ),
}

enum class ReverbFocusTab(val label: String) {
    ROOM("Room Reverb"),
    STADIUM("IRS / Hall"),
}

data class AudioDspParams(
    val engineEnabled: Boolean = false,
    val space: AcousticSpace = AcousticSpace.HALL,
    val customIrsName: String = "",
    val orbitEnabled: Boolean = true,
    val orbitMode: OrbitMode = OrbitMode.CIRCULAR,
    val orbitSpeedHz: Float = 0.28f,      // 0.05..2.0 Hz
    val orbitDepth: Float = 0.92f,        // 0..1
    val spatialWidth: Float = 0.90f,      // 0..1 (Virtualizer strength)
    val bassBoost: Float = 0.45f,         // 0..1 (BassBoost strength)

    // Room Reverb
    val roomLevel: Float = 0.52f,         // 0..1
    val roomDensity: Float = 0.80f,       // 0..1
    val diffusion: Float = 0.88f,         // 0..1
    val earlyReflections: Float = 0.64f,  // 0..1

    // Stadium Reverb
    val stadiumMix: Float = 0.84f,        // 0..1 (master reverb wet / hall level)
    val preDelayMs: Float = 62f,          // 0..100 ms
    val hfDampingRatio: Float = 0.72f,    // 0.10..2.00

    // Echo
    val echoEnabled: Boolean = true,
    val echoDelayMs: Float = 420f,        // 50..1200 ms
    val echoFeedback: Float = 0.50f,      // 0..0.92
    val echoMix: Float = 0.42f,           // 0..1
    val echoPingPong: Float = 0.78f,      // 0..1

    // Decay
    val decayTimeMs: Float = 7200f,       // 100..20000 ms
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
            id = "preset_16d_concert",
            name = "16D Concert Hall",
            subtitle = "Lush wide 360° orbit with balanced Hall IRS shimmer",
            params = AudioDspParams(
                space = AcousticSpace.HALL,
                orbitEnabled = true,
                orbitMode = OrbitMode.CIRCULAR,
                orbitSpeedHz = 0.28f,
                orbitDepth = 0.94f,
                spatialWidth = 0.92f,
                bassBoost = 0.44f,
                roomLevel = 0.60f,
                roomDensity = 0.84f,
                diffusion = 0.90f,
                earlyReflections = 0.68f,
                stadiumMix = 0.82f,
                preDelayMs = 42f,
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
            id = "preset_small_room_irs",
            name = "Small Room IRS",
            subtitle = "Tight intimate booth reflections with crisp 16D motion",
            params = AudioDspParams(
                space = AcousticSpace.SMALL,
                orbitEnabled = true,
                orbitMode = OrbitMode.FIGURE_EIGHT,
                orbitSpeedHz = 0.24f,
                orbitDepth = 0.78f,
                spatialWidth = 0.78f,
                bassBoost = 0.30f,
                roomLevel = 0.68f,
                roomDensity = 0.86f,
                diffusion = 0.78f,
                earlyReflections = 0.64f,
                stadiumMix = 0.28f,
                preDelayMs = 8f,
                hfDampingRatio = 1.05f,
                echoEnabled = true,
                echoDelayMs = 115f,
                echoFeedback = 0.18f,
                echoMix = 0.18f,
                echoPingPong = 0.56f,
                decayTimeMs = 600f,
            ),
        ),
        AudioPreset(
            id = "preset_medium_room_irs",
            name = "Medium Room IRS",
            subtitle = "Warm studio live-room acoustics for balanced vocals",
            params = AudioDspParams(
                space = AcousticSpace.MEDIUM,
                orbitEnabled = true,
                orbitMode = OrbitMode.CIRCULAR,
                orbitSpeedHz = 0.26f,
                orbitDepth = 0.86f,
                spatialWidth = 0.84f,
                bassBoost = 0.38f,
                roomLevel = 0.72f,
                roomDensity = 0.82f,
                diffusion = 0.82f,
                earlyReflections = 0.66f,
                stadiumMix = 0.46f,
                preDelayMs = 18f,
                hfDampingRatio = 0.96f,
                echoEnabled = true,
                echoDelayMs = 210f,
                echoFeedback = 0.28f,
                echoMix = 0.24f,
                echoPingPong = 0.68f,
                decayTimeMs = 1350f,
            ),
        ),
        AudioPreset(
            id = "preset_large_room_irs",
            name = "Large Room IRS",
            subtitle = "Wide wooden chamber with lush early reflections",
            params = AudioDspParams(
                space = AcousticSpace.LARGE,
                orbitEnabled = true,
                orbitMode = OrbitMode.STADIUM_SWEEP,
                orbitSpeedHz = 0.22f,
                orbitDepth = 0.90f,
                spatialWidth = 0.90f,
                bassBoost = 0.42f,
                roomLevel = 0.68f,
                roomDensity = 0.80f,
                diffusion = 0.86f,
                earlyReflections = 0.70f,
                stadiumMix = 0.68f,
                preDelayMs = 28f,
                hfDampingRatio = 0.88f,
                echoEnabled = true,
                echoDelayMs = 310f,
                echoFeedback = 0.36f,
                echoMix = 0.32f,
                echoPingPong = 0.76f,
                decayTimeMs = 2650f,
            ),
        ),
        AudioPreset(
            id = "preset_mega_stadium",
            name = "Mega Stadium IRS",
            subtitle = "Arena-scale 9.5s tail with rolling crowd echo",
            params = AudioDspParams(
                space = AcousticSpace.STADIUM,
                orbitEnabled = true,
                orbitMode = OrbitMode.STADIUM_SWEEP,
                orbitSpeedHz = 0.18f,
                orbitDepth = 0.98f,
                spatialWidth = 1.0f,
                bassBoost = 0.56f,
                roomLevel = 0.48f,
                roomDensity = 0.88f,
                diffusion = 0.94f,
                earlyReflections = 0.72f,
                stadiumMix = 0.94f,
                preDelayMs = 68f,
                hfDampingRatio = 0.64f,
                echoEnabled = true,
                echoDelayMs = 540f,
                echoFeedback = 0.56f,
                echoMix = 0.48f,
                echoPingPong = 0.90f,
                decayTimeMs = 9200f,
            ),
        ),
        AudioPreset(
            id = "preset_cathedral_echo",
            name = "Cathedral Echo IRS",
            subtitle = "Towering 14s decay with hypnotic ping-pong taps",
            params = AudioDspParams(
                space = AcousticSpace.CATHEDRAL,
                orbitEnabled = true,
                orbitMode = OrbitMode.CIRCULAR,
                orbitSpeedHz = 0.15f,
                orbitDepth = 0.96f,
                spatialWidth = 0.98f,
                bassBoost = 0.34f,
                roomLevel = 0.40f,
                roomDensity = 0.92f,
                diffusion = 0.96f,
                earlyReflections = 0.76f,
                stadiumMix = 0.96f,
                preDelayMs = 86f,
                hfDampingRatio = 0.48f,
                echoEnabled = true,
                echoDelayMs = 680f,
                echoFeedback = 0.64f,
                echoMix = 0.54f,
                echoPingPong = 0.95f,
                decayTimeMs = 14200f,
            ),
        ),
        AudioPreset(
            id = "preset_midnight_club",
            name = "Midnight Club 16D",
            subtitle = "Punchy bass, brisk 16D orbit & slap ping-pong echo",
            params = AudioDspParams(
                space = AcousticSpace.MEDIUM,
                orbitEnabled = true,
                orbitMode = OrbitMode.FIGURE_EIGHT,
                orbitSpeedHz = 0.50f,
                orbitDepth = 0.96f,
                spatialWidth = 0.94f,
                bassBoost = 0.82f,
                roomLevel = 0.74f,
                roomDensity = 0.80f,
                diffusion = 0.76f,
                earlyReflections = 0.68f,
                stadiumMix = 0.48f,
                preDelayMs = 18f,
                hfDampingRatio = 0.92f,
                echoEnabled = true,
                echoDelayMs = 240f,
                echoFeedback = 0.44f,
                echoMix = 0.38f,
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

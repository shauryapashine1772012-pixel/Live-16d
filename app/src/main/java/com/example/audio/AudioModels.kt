package com.example.audio

import android.media.audiofx.PresetReverb

enum class OrbitMode(val label: String, val shortLabel: String) {
    CIRCULAR("Circular 360°", "360°"),
    FIGURE_EIGHT("Figure-8 Cross", "FIG-8"),
    STADIUM_SWEEP("Stadium Arc", "SWEEP"),
    MANUAL("Manual Lock", "LOCK"),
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
    ROOM(
        label = "Room",
        presetReverbId = PresetReverb.PRESET_MEDIUMROOM,
        defaultRoomLevel = 0.62f,
        defaultStadiumMix = 0.18f,
        defaultDecayMs = 1100f,
        defaultPreDelayMs = 14f,
        defaultDiffusion = 0.72f,
        defaultDensity = 0.78f,
        defaultEchoDelayMs = 180f,
        defaultEchoFeedback = 0.24f,
        defaultEchoMix = 0.22f,
    ),
    STUDIO(
        label = "Studio",
        presetReverbId = PresetReverb.PRESET_SMALLROOM,
        defaultRoomLevel = 0.48f,
        defaultStadiumMix = 0.08f,
        defaultDecayMs = 680f,
        defaultPreDelayMs = 9f,
        defaultDiffusion = 0.85f,
        defaultDensity = 0.90f,
        defaultEchoDelayMs = 115f,
        defaultEchoFeedback = 0.16f,
        defaultEchoMix = 0.14f,
    ),
    HALL(
        label = "Hall",
        presetReverbId = PresetReverb.PRESET_LARGEHALL,
        defaultRoomLevel = 0.56f,
        defaultStadiumMix = 0.58f,
        defaultDecayMs = 3400f,
        defaultPreDelayMs = 32f,
        defaultDiffusion = 0.82f,
        defaultDensity = 0.74f,
        defaultEchoDelayMs = 320f,
        defaultEchoFeedback = 0.36f,
        defaultEchoMix = 0.34f,
    ),
    STADIUM(
        label = "Stadium",
        presetReverbId = PresetReverb.PRESET_LARGEHALL,
        defaultRoomLevel = 0.42f,
        defaultStadiumMix = 0.92f,
        defaultDecayMs = 9500f,
        defaultPreDelayMs = 68f,
        defaultDiffusion = 0.92f,
        defaultDensity = 0.86f,
        defaultEchoDelayMs = 540f,
        defaultEchoFeedback = 0.56f,
        defaultEchoMix = 0.48f,
    ),
    CATHEDRAL(
        label = "Cathedral",
        presetReverbId = PresetReverb.PRESET_PLATE,
        defaultRoomLevel = 0.36f,
        defaultStadiumMix = 0.96f,
        defaultDecayMs = 14200f,
        defaultPreDelayMs = 86f,
        defaultDiffusion = 0.96f,
        defaultDensity = 0.90f,
        defaultEchoDelayMs = 680f,
        defaultEchoFeedback = 0.64f,
        defaultEchoMix = 0.52f,
    ),
}

enum class ReverbFocusTab(val label: String) {
    ROOM("Room Reverb"),
    STADIUM("Stadium Reverb"),
}

data class AudioDspParams(
    val engineEnabled: Boolean = false,
    val space: AcousticSpace = AcousticSpace.STADIUM,
    val orbitEnabled: Boolean = true,
    val orbitMode: OrbitMode = OrbitMode.CIRCULAR,
    val orbitSpeedHz: Float = 0.28f,      // 0.05..2.0 Hz
    val orbitDepth: Float = 0.86f,        // 0..1
    val manualAngleDeg: Float = 35f,      // 0..360
    val spatialWidth: Float = 0.85f,      // 0..1 (Virtualizer strength)
    val bassBoost: Float = 0.42f,         // 0..1 (BassBoost strength)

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
            subtitle = "Lush wide orbit with balanced hall shimmer",
            params = AudioDspParams(
                space = AcousticSpace.HALL,
                orbitEnabled = true,
                orbitMode = OrbitMode.CIRCULAR,
                orbitSpeedHz = 0.24f,
                orbitDepth = 0.88f,
                spatialWidth = 0.86f,
                bassBoost = 0.36f,
                roomLevel = 0.56f,
                roomDensity = 0.76f,
                diffusion = 0.84f,
                earlyReflections = 0.62f,
                stadiumMix = 0.62f,
                preDelayMs = 34f,
                hfDampingRatio = 0.85f,
                echoEnabled = true,
                echoDelayMs = 310f,
                echoFeedback = 0.34f,
                echoMix = 0.32f,
                echoPingPong = 0.72f,
                decayTimeMs = 3600f,
            ),
        ),
        AudioPreset(
            id = "preset_mega_stadium",
            name = "Mega Stadium",
            subtitle = "Arena-scale 9.5s tail with rolling crowd echo",
            params = AudioDspParams(
                space = AcousticSpace.STADIUM,
                orbitEnabled = true,
                orbitMode = OrbitMode.STADIUM_SWEEP,
                orbitSpeedHz = 0.16f,
                orbitDepth = 0.96f,
                spatialWidth = 1.0f,
                bassBoost = 0.55f,
                roomLevel = 0.44f,
                roomDensity = 0.86f,
                diffusion = 0.92f,
                earlyReflections = 0.70f,
                stadiumMix = 0.94f,
                preDelayMs = 74f,
                hfDampingRatio = 0.62f,
                echoEnabled = true,
                echoDelayMs = 560f,
                echoFeedback = 0.58f,
                echoMix = 0.50f,
                echoPingPong = 0.88f,
                decayTimeMs = 9500f,
            ),
        ),
        AudioPreset(
            id = "preset_warm_room",
            name = "Warm Studio Room",
            subtitle = "Intimate wooden reflections for crisp detail",
            params = AudioDspParams(
                space = AcousticSpace.ROOM,
                orbitEnabled = true,
                orbitMode = OrbitMode.FIGURE_EIGHT,
                orbitSpeedHz = 0.20f,
                orbitDepth = 0.58f,
                spatialWidth = 0.68f,
                bassBoost = 0.24f,
                roomLevel = 0.68f,
                roomDensity = 0.84f,
                diffusion = 0.76f,
                earlyReflections = 0.58f,
                stadiumMix = 0.20f,
                preDelayMs = 12f,
                hfDampingRatio = 1.05f,
                echoEnabled = true,
                echoDelayMs = 145f,
                echoFeedback = 0.22f,
                echoMix = 0.20f,
                echoPingPong = 0.44f,
                decayTimeMs = 950f,
            ),
        ),
        AudioPreset(
            id = "preset_cathedral_echo",
            name = "Cathedral Echo",
            subtitle = "Towering 14s decay with hypnotic ping-pong taps",
            params = AudioDspParams(
                space = AcousticSpace.CATHEDRAL,
                orbitEnabled = true,
                orbitMode = OrbitMode.CIRCULAR,
                orbitSpeedHz = 0.14f,
                orbitDepth = 0.95f,
                spatialWidth = 0.96f,
                bassBoost = 0.30f,
                roomLevel = 0.34f,
                roomDensity = 0.92f,
                diffusion = 0.96f,
                earlyReflections = 0.76f,
                stadiumMix = 0.96f,
                preDelayMs = 88f,
                hfDampingRatio = 0.48f,
                echoEnabled = true,
                echoDelayMs = 710f,
                echoFeedback = 0.68f,
                echoMix = 0.56f,
                echoPingPong = 0.95f,
                decayTimeMs = 14200f,
            ),
        ),
        AudioPreset(
            id = "preset_midnight_club",
            name = "Midnight Club",
            subtitle = "Punchy bass, tight slap echo & brisk 16D motion",
            params = AudioDspParams(
                space = AcousticSpace.ROOM,
                orbitEnabled = true,
                orbitMode = OrbitMode.FIGURE_EIGHT,
                orbitSpeedHz = 0.48f,
                orbitDepth = 0.92f,
                spatialWidth = 0.90f,
                bassBoost = 0.82f,
                roomLevel = 0.74f,
                roomDensity = 0.78f,
                diffusion = 0.72f,
                earlyReflections = 0.68f,
                stadiumMix = 0.42f,
                preDelayMs = 18f,
                hfDampingRatio = 0.92f,
                echoEnabled = true,
                echoDelayMs = 240f,
                echoFeedback = 0.44f,
                echoMix = 0.38f,
                echoPingPong = 0.85f,
                decayTimeMs = 2100f,
            ),
        ),
        AudioPreset(
            id = "preset_airy_vocal",
            name = "Vocal Air 16D",
            subtitle = "Subtle stereo sheen with gentle spatial halo",
            params = AudioDspParams(
                space = AcousticSpace.STUDIO,
                orbitEnabled = true,
                orbitMode = OrbitMode.STADIUM_SWEEP,
                orbitSpeedHz = 0.18f,
                orbitDepth = 0.48f,
                spatialWidth = 0.72f,
                bassBoost = 0.12f,
                roomLevel = 0.46f,
                roomDensity = 0.88f,
                diffusion = 0.86f,
                earlyReflections = 0.40f,
                stadiumMix = 0.28f,
                preDelayMs = 24f,
                hfDampingRatio = 1.25f,
                echoEnabled = true,
                echoDelayMs = 190f,
                echoFeedback = 0.18f,
                echoMix = 0.16f,
                echoPingPong = 0.56f,
                decayTimeMs = 1400f,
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

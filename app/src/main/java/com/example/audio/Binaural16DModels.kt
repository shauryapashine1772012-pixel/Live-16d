package com.example.audio

enum class MotionPattern(
    val label: String,
    val shortLabel: String,
    val description: String,
) {
    ORBIT_360(
        label = "360° Orbit",
        shortLabel = "360°",
        description = "Smooth full-circle rotation floating around your head",
    ),
    SPIRAL_3D(
        label = "3D Spiral",
        shortLabel = "Spiral",
        description = "Lifts overhead and dips behind your neck in a 3D helix",
    ),
    FIGURE_8(
        label = "Figure-8",
        shortLabel = "Fig-8",
        description = "Infinity wave weaving left, front, right, and rear",
    ),
    CROSS_WAVE(
        label = "Ear Wave",
        shortLabel = "Wave",
        description = "Hypnotic ear-to-ear sweep across the front arc",
    ),
}

enum class AudioSourceMode(
    val label: String,
    val badge: String,
) {
    LIVE_CAPTURE(label = "Live Apps", badge = "LIVE 16D"),
    SONG_FILE(label = "My Song", badge = "PURE 16D"),
    TEST_AUDIO(label = "Test 16D", badge = "INSTANT"),
}

data class Binaural16DParams(
    val enabled: Boolean = true,
    val pattern: MotionPattern = MotionPattern.ORBIT_360,
    val speedHz: Float = 0.12f,         // ~8.3s crisp hypnotic 16D orbit
    val depth: Float = 0.96f,           // 0..1 spatial distance/intensity
    val headShadow: Float = 0.90f,      // 0..1 frequency-dependent ILD strength
    val externalization: Float = 0.42f, // 0..1 subtle micro early-reflections (non-muddy)
    val elevationRange: Float = 0.65f,  // 0..1 vertical height cue swing
    val bassWarmth: Float = 0.48f,      // 0..1 keeps low-end full and grounded
    val stereoWidth: Float = 0.86f,     // 0..1 preserves stereo image while orbiting
    val outputGain: Float = 1.06f,      // clean makeup gain
)

data class BinauralTelemetry(
    val azimuthDeg: Float = 0f,     // 0 = front, +90 = right, -90 = left, ±180 = rear
    val elevationDeg: Float = 0f,   // -45..+60
    val itdMicros: Float = 0f,      // -656..+656 µs
    val leftLevel: Float = 0.5f,    // 0..1 normalized meter
    val rightLevel: Float = 0.5f,   // 0..1 normalized meter
    val positionLabel: String = "FRONT",
    val isSilentDrmWarning: Boolean = false,
)

data class SongPlaybackState(
    val uriString: String = "",
    val title: String = "No song selected",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isLooping: Boolean = true,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

enum class ReverbPreset(
    val label: String,
    val roomSize: Float,
    val mix: Float,
    val tone: Float,
    val preDelayMs: Float,
    val stereoWidth: Float,
    val lowCutHz: Float,
    val diffusion: Float,
    val modulation: Float,
) {
    ROOM(
        label = "Room",
        roomSize = 0.34f, mix = 0.24f, tone = 0.62f, preDelayMs = 10f,
        stereoWidth = 0.72f, lowCutHz = 140f, diffusion = 0.65f, modulation = 0.12f,
    ),
    STUDIO(
        label = "Studio",
        roomSize = 0.44f, mix = 0.28f, tone = 0.68f, preDelayMs = 18f,
        stereoWidth = 0.84f, lowCutHz = 180f, diffusion = 0.78f, modulation = 0.18f,
    ),
    PLATE(
        label = "Plate",
        roomSize = 0.58f, mix = 0.34f, tone = 0.80f, preDelayMs = 14f,
        stereoWidth = 0.92f, lowCutHz = 200f, diffusion = 0.92f, modulation = 0.26f,
    ),
    HALL(
        label = "Hall",
        roomSize = 0.74f, mix = 0.38f, tone = 0.56f, preDelayMs = 26f,
        stereoWidth = 0.95f, lowCutHz = 155f, diffusion = 0.82f, modulation = 0.32f,
    ),
    CONCERT(
        label = "Concert",
        roomSize = 0.82f, mix = 0.42f, tone = 0.60f, preDelayMs = 32f,
        stereoWidth = 1.0f, lowCutHz = 170f, diffusion = 0.88f, modulation = 0.38f,
    ),
    STADIUM(
        label = "Stadium",
        roomSize = 0.89f, mix = 0.45f, tone = 0.50f, preDelayMs = 42f,
        stereoWidth = 1.0f, lowCutHz = 190f, diffusion = 0.70f, modulation = 0.42f,
    ),
    CATHEDRAL(
        label = "Cathedral",
        roomSize = 0.94f, mix = 0.48f, tone = 0.46f, preDelayMs = 38f,
        stereoWidth = 1.0f, lowCutHz = 135f, diffusion = 0.95f, modulation = 0.52f,
    ),
    DREAM(
        label = "Dream",
        roomSize = 0.96f, mix = 0.52f, tone = 0.42f, preDelayMs = 34f,
        stereoWidth = 1.0f, lowCutHz = 160f, diffusion = 1.0f, modulation = 0.74f,
    ),
}

data class ReverbParams(
    val enabled: Boolean = false,
    val preset: ReverbPreset = ReverbPreset.HALL,
    val mix: Float = 0.34f,           // 0..0.85 wet amount
    val roomSize: Float = 0.72f,      // 0..1 tail decay & space
    val tone: Float = 0.56f,          // 0 (warm dark) .. 1 (bright airy)
    val preDelayMs: Float = 24f,      // 0..60 ms clarity gap
    val stereoWidth: Float = 0.92f,   // 0..1 mono-tight to lush wide
    val lowCutHz: Float = 160f,       // 60..320 Hz clean bass cut
    val diffusion: Float = 0.82f,     // 0.15..1.0 reflection smoothness
    val modulation: Float = 0.30f,    // 0..1 gentle alive shimmer/chorus drift
)

data class LosslessParams(
    val enabled: Boolean = false,
    val clarity: Float = 0.60f,       // 0..1 de-mud + vocal presence separation
    val airSparkle: Float = 0.55f,    // 0..1 silky harmonic high-frequency restoration
    val bassTightness: Float = 0.50f, // 0..1 sub-rumble cleanup + punchy low warmth
    val wideDetail: Float = 0.45f,    // 0..1 phase-safe hi-res stereo imaging
)

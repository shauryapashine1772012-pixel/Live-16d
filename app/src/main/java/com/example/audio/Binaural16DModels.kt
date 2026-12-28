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
    MANUAL(
        label = "Manual",
        shortLabel = "Manual",
        description = "Drag the glowing orb to lock any 3D angle and height",
    ),
}

enum class AudioSourceMode(
    val label: String,
    val badge: String,
) {
    SONG_FILE(label = "My Song", badge = "PURE 16D"),
    TEST_AUDIO(label = "Test 16D", badge = "INSTANT"),
    LIVE_CAPTURE(label = "Live Apps", badge = "CAPTURE"),
}

data class Binaural16DParams(
    val enabled: Boolean = true,
    val pattern: MotionPattern = MotionPattern.ORBIT_360,
    val speedHz: Float = 0.11f,         // ~9.1s full 360° cycle (classic smooth 16D tempo)
    val depth: Float = 0.92f,           // 0..1 spatial distance/intensity
    val headShadow: Float = 0.85f,      // 0..1 frequency-dependent ILD strength
    val externalization: Float = 0.36f, // 0..1 subtle micro early-reflections (non-muddy)
    val elevationRange: Float = 0.55f,  // 0..1 vertical height cue swing
    val bassWarmth: Float = 0.45f,      // 0..1 keeps low-end full and grounded
    val stereoWidth: Float = 0.80f,     // 0..1 preserves stereo image while orbiting
    val manualAzimuthDeg: Float = 45f,  // -180..180
    val manualElevationDeg: Float = 15f,// -45..60
    val outputGain: Float = 1.0f,       // 0.5..1.35 clean makeup gain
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
) {
    ROOM(label = "Room", roomSize = 0.34f, mix = 0.24f, tone = 0.62f, preDelayMs = 12f),
    PLATE(label = "Plate", roomSize = 0.56f, mix = 0.32f, tone = 0.78f, preDelayMs = 16f),
    HALL(label = "Hall", roomSize = 0.74f, mix = 0.38f, tone = 0.55f, preDelayMs = 26f),
    DREAM(label = "Dream", roomSize = 0.90f, mix = 0.48f, tone = 0.42f, preDelayMs = 34f),
}

data class ReverbParams(
    val enabled: Boolean = false,
    val preset: ReverbPreset = ReverbPreset.HALL,
    val mix: Float = 0.32f,          // 0..0.80 wet amount
    val roomSize: Float = 0.68f,     // 0..1 tail decay & space
    val tone: Float = 0.58f,         // 0 (warm dark) .. 1 (bright airy)
    val preDelayMs: Float = 20f,     // 0..50 ms clarity gap
)

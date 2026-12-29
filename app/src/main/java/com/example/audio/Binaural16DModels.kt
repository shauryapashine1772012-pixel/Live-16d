package com.example.audio

enum class MotionPattern(
    val label: String,
    val shortLabel: String,
    val description: String
) {
    ORBIT_360(
        label = "360° Orbit",
        shortLabel = "360°",
        description = "Smooth full-circle rotation floating around your head"
    ),
    SPIRAL_3D(
        label = "3D Spiral",
        shortLabel = "Spiral",
        description = "Lifts overhead and dips behind your neck in a 3D helix"
    ),
    FIGURE_8(
        label = "Figure-8",
        shortLabel = "Fig-8",
        description = "Infinity wave weaving left, front, right, and rear"
    ),
    CROSS_WAVE(
        label = "Ear Wave",
        shortLabel = "Wave",
        description = "Hypnotic ear-to-ear sweep across the front arc"
    )
}

enum class AudioSourceMode(
    val label: String,
    val badge: String
) {
    LIVE_CAPTURE(label = "Live Apps", badge = "ANTI-ECHO"),
    SONG_FILE(label = "My Song", badge = "PURE 16D"),
    TEST_AUDIO(label = "Test 16D", badge = "INSTANT")
}

enum class LiveCaptureMode(
    val label: String,
    val subtitle: String
) {
    ANTI_DOUBLE(
        label = "Anti-Double",
        subtitle = "Zero echo — wet reverb + orbiting 16D air on top of Android audio"
    ),
    FULL_16D(
        label = "Full 16D",
        subtitle = "Maximum HRTF 360° orbit — best when source volume is low or muted"
    )
}

data class Binaural16DParams(
    val enabled: Boolean = true,
    val pattern: MotionPattern = MotionPattern.ORBIT_360,
    val speedHz: Float = 0.12f,
    val depth: Float = 0.96f,
    val headShadow: Float = 0.90f,
    val externalization: Float = 0.25f,
    val elevationRange: Float = 0.65f,
    val bassWarmth: Float = 0.48f,
    val stereoWidth: Float = 0.86f,
    val outputGain: Float = 1.02f
)

data class BinauralTelemetry(
    val azimuthDeg: Float = 0f,
    val elevationDeg: Float = 0f,
    val itdMicros: Float = 0f,
    val leftLevel: Float = 0.08f,
    val rightLevel: Float = 0.08f,
    val positionLabel: String = "FRONT",
    val isSilentDrmWarning: Boolean = false
)

data class SongPlaybackState(
    val hasSong: Boolean = false,
    val title: String = "No song selected",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isLooping: Boolean = true,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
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
    val modulation: Float
) {
    ROOM("Room", 0.34f, 0.24f, 0.62f, 10f, 0.72f, 140f, 0.65f, 0.12f),
    STUDIO("Studio", 0.44f, 0.28f, 0.68f, 18f, 0.84f, 180f, 0.78f, 0.18f),
    PLATE("Plate", 0.58f, 0.34f, 0.80f, 14f, 0.92f, 200f, 0.92f, 0.26f),
    HALL("Hall", 0.74f, 0.38f, 0.56f, 26f, 0.95f, 155f, 0.82f, 0.32f),
    CONCERT("Concert", 0.82f, 0.42f, 0.60f, 32f, 1.00f, 170f, 0.88f, 0.38f),
    STADIUM("Stadium", 0.89f, 0.45f, 0.50f, 42f, 1.00f, 190f, 0.70f, 0.42f),
    CATHEDRAL("Cathedral", 0.94f, 0.48f, 0.46f, 38f, 1.00f, 135f, 0.95f, 0.52f),
    DREAM("Dream", 0.96f, 0.52f, 0.42f, 34f, 1.00f, 160f, 1.00f, 0.74f)
}

data class ReverbParams(
    val enabled: Boolean = false,
    val preset: ReverbPreset = ReverbPreset.HALL,
    val mix: Float = 0.34f,
    val roomSize: Float = 0.72f,
    val tone: Float = 0.56f,
    val preDelayMs: Float = 24f,
    val stereoWidth: Float = 0.92f,
    val lowCutHz: Float = 160f,
    val diffusion: Float = 0.82f,
    val modulation: Float = 0.30f
)

data class LosslessParams(
    val enabled: Boolean = false,
    val clarity: Float = 0.60f,
    val airSparkle: Float = 0.55f,
    val bassTightness: Float = 0.50f,
    val wideDetail: Float = 0.45f
)

enum class NavTab(val label: String) {
    HOME("16D"),
    THEME("Theme")
}

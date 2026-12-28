package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Process
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * Clean 48/44.1kHz stereo audition synth routed through [StudioReverbProcessor].
 * Plays BOTH a rich Bass/Low-Mid pulse (< 280 Hz) AND a warm vocal-range chord melody
 * (520–1050 Hz) so tapping "Hear 16D" instantly demonstrates Vocals on one side,
 * Bass & Low-Mid on the opposite side, and clean built-in Studio Reverb!
 */
class AuditionSynthEngine(
    private val getParams: () -> AudioDspParams,
    private val getOrbitAngleRad: () -> Float,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var renderJob: Job? = null

    @Volatile
    var preferredSampleRate: Int = 48000

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _levelMeter = MutableStateFlow(0f)
    val levelMeter: StateFlow<Float> = _levelMeter.asStateFlow()

    fun toggle() {
        if (_isPlaying.value) stop() else start()
    }

    fun start() {
        if (_isPlaying.value) return
        _isPlaying.value = true
        renderJob = scope.launch { runSynthLoop() }
    }

    fun stop() {
        _isPlaying.value = false
        renderJob?.cancel()
        renderJob = null
        _levelMeter.value = 0f
    }

    private fun runSynthLoop() {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }

        val sampleRate = preferredSampleRate.takeIf { it == 44100 || it == 48000 } ?: 48000
        val framesPerBuffer = 1024
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val bufBytes = maxOf(minBuf * 2, framesPerBuffer * 4 * 6).coerceAtLeast(24576)

        val attrsBuilder = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            attrsBuilder.setAllowedCapturePolicy(AudioAttributes.ALLOW_CAPTURE_BY_NONE)
        }

        val audioTrack = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(attrsBuilder.build())
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(bufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull()

        if (audioTrack == null || audioTrack.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { audioTrack?.release() }
            _isPlaying.value = false
            return
        }

        val processor = StudioReverbProcessor(sampleRate)
        val bufL = FloatArray(framesPerBuffer)
        val bufR = FloatArray(framesPerBuffer)
        val pcmBuffer = ShortArray(framesPerBuffer * 2)

        // Separate Bass/Low-Mid notes vs bright Vocal/Mid-High harmony notes so Split-Band 16D shines!
        val bassNotes = floatArrayOf(73.42f, 87.31f, 65.41f, 55.00f) // D2, F2, C2, A1
        val vocalChords = arrayOf(
            floatArrayOf(587.33f, 698.46f, 880.00f), // Dm vocal pad
            floatArrayOf(523.25f, 659.25f, 880.00f), // Fmaj vocal pad
            floatArrayOf(523.25f, 587.33f, 783.99f), // Cmaj9 vocal pad
            floatArrayOf(440.00f, 523.25f, 659.25f), // Am vocal pad
        )
        val vocalPhases = DoubleArray(3)
        var bassPhase = 0.0
        var lowMidPhase = 0.0
        var vibratoPhase = 0.0
        var totalFrames = 0L
        var bassEnv = 0f
        var vocalEnv = 0f
        var fadeDone = 0
        val fadeTotal = (sampleRate * 0.035f).toInt().coerceAtLeast(256)

        try {
            audioTrack.write(pcmBuffer, 0, pcmBuffer.size)
            audioTrack.play()
            while (scope.isActive && _isPlaying.value) {
                val p = getParams()
                val angle = getOrbitAngleRad()
                val bassGain = 0.34f + p.bassBoost * 0.28f

                for (i in 0 until framesPerBuffer) {
                    val chordLen = sampleRate * 3L
                    val chordIdx = ((totalFrames / chordLen) % bassNotes.size).toInt()
                    val beatTimeSec = (totalFrames % (sampleRate / 2L)).toFloat() / sampleRate // rhythmic pulse
                    val barTimeSec = (totalFrames % chordLen).toFloat() / sampleRate

                    // Punchy Bass / Low-Mid rhythmic pulse (~120 BPM)
                    val targetBassEnv = when {
                        beatTimeSec < 0.02f -> beatTimeSec / 0.02f
                        beatTimeSec < 0.26f -> 1f - (beatTimeSec - 0.02f) * 3.2f
                        else -> 0.10f
                    }.coerceIn(0f, 1f)
                    bassEnv += (targetBassEnv - bassEnv) * 0.012f

                    // Smooth expressive vocal-like swell across each chord
                    val targetVocalEnv = when {
                        barTimeSec < 0.08f -> barTimeSec / 0.08f
                        barTimeSec < 1.80f -> 0.88f - (barTimeSec - 0.08f) * 0.16f
                        barTimeSec < 2.65f -> (0.60f - (barTimeSec - 1.80f) * 0.65f).coerceAtLeast(0f)
                        else -> 0f
                    }.coerceIn(0f, 1f)
                    vocalEnv += (targetVocalEnv - vocalEnv) * 0.005f

                    // Deep sub + warm low-mid body (< 260 Hz)
                    val bFreq = bassNotes[chordIdx].toDouble()
                    bassPhase += (2.0 * PI * bFreq) / sampleRate
                    if (bassPhase > 2.0 * PI) bassPhase -= 2.0 * PI
                    lowMidPhase += (2.0 * PI * bFreq * 2.0) / sampleRate
                    if (lowMidPhase > 2.0 * PI) lowMidPhase -= 2.0 * PI
                    val bassSample = (sin(bassPhase).toFloat() * 0.72f + sin(lowMidPhase).toFloat() * 0.36f) *
                        bassEnv * bassGain

                    // Warm vocal-range chord pad with gentle vibrato (440–880 Hz)
                    vibratoPhase += (2.0 * PI * 4.8) / sampleRate
                    if (vibratoPhase > 2.0 * PI) vibratoPhase -= 2.0 * PI
                    val vib = 1.0 + sin(vibratoPhase) * 0.0035
                    var vocalSample = 0f
                    val vChord = vocalChords[chordIdx]
                    for (v in vChord.indices) {
                        vocalPhases[v] += (2.0 * PI * vChord[v].toDouble() * vib) / sampleRate
                        if (vocalPhases[v] > 2.0 * PI) vocalPhases[v] -= 2.0 * PI
                        vocalSample += (sin(vocalPhases[v]).toFloat() + sin(vocalPhases[v] * 2.0).toFloat() * 0.18f) * 0.16f
                    }
                    vocalSample *= vocalEnv

                    val dry = (bassSample + vocalSample).coerceIn(-1f, 1f)
                    bufL[i] = dry
                    bufR[i] = dry
                    totalFrames++
                }

                val peak = processor.processStereoBuffer(
                    inOutL = bufL,
                    inOutR = bufR,
                    frames = framesPerBuffer,
                    params = p,
                    orbitAngleRad = angle,
                    wetOnly = false,
                )

                for (i in 0 until framesPerBuffer) {
                    val env = if (fadeDone < fadeTotal) {
                        val g = fadeDone.toFloat() / fadeTotal.toFloat()
                        fadeDone++
                        g
                    } else 1f
                    val outIdx = i * 2
                    pcmBuffer[outIdx] = (bufL[i] * env * 27000f).toInt().coerceIn(-31500, 31500).toShort()
                    pcmBuffer[outIdx + 1] = (bufR[i] * env * 27000f).toInt().coerceIn(-31500, 31500).toShort()
                }

                val written = audioTrack.write(pcmBuffer, 0, pcmBuffer.size)
                if (written < 0) break
                _levelMeter.value = peak
            }
        } finally {
            runCatching { audioTrack.stop() }
            runCatching { audioTrack.release() }
            _levelMeter.value = 0f
        }
    }
}

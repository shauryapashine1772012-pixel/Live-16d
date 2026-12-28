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
 * Clean, glitch-free 48/44.1kHz stereo AudioTrack synthesizer routed through [IrsReverbProcessor]
 * with URGENT_AUDIO priority, generous buffer headroom, smooth startup fade-in, and
 * ALLOW_CAPTURE_BY_NONE so previewing never collides with Live Capture.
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

        val processor = IrsReverbProcessor(sampleRate)
        val bufL = FloatArray(framesPerBuffer)
        val bufR = FloatArray(framesPerBuffer)
        val pcmBuffer = ShortArray(framesPerBuffer * 2)

        // Lush minor-9th / major-7th ambient chord progression (Hz)
        val chords = arrayOf(
            floatArrayOf(146.83f, 220.00f, 261.63f, 329.63f), // Dm7
            floatArrayOf(174.61f, 220.00f, 261.63f, 349.23f), // Fmaj7
            floatArrayOf(130.81f, 196.00f, 246.94f, 293.66f), // Cmaj9
            floatArrayOf(110.00f, 164.81f, 196.00f, 261.63f), // Am7
        )
        val phases = DoubleArray(4)
        var subPhase = 0.0
        var totalFrames = 0L
        var envState = 0f
        var fadeDone = 0
        val fadeTotal = (sampleRate * 0.035f).toInt().coerceAtLeast(256)

        try {
            audioTrack.write(pcmBuffer, 0, pcmBuffer.size)
            audioTrack.play()
            while (scope.isActive && _isPlaying.value) {
                val p = getParams()
                val angle = getOrbitAngleRad()
                val bassGain = 0.14f + p.bassBoost * 0.24f

                for (i in 0 until framesPerBuffer) {
                    val beatTimeSec = (totalFrames % (sampleRate * 3L)).toFloat() / sampleRate
                    val chordIndex = ((totalFrames / (sampleRate * 3L)) % chords.size).toInt()
                    val chord = chords[chordIndex]

                    val targetEnv = when {
                        beatTimeSec < 0.03f -> beatTimeSec / 0.03f
                        beatTimeSec < 0.42f -> 1f - (beatTimeSec - 0.03f) * 1.1f
                        beatTimeSec < 1.25f -> (0.57f - (beatTimeSec - 0.42f) * 0.68f).coerceAtLeast(0f)
                        else -> 0f
                    }
                    envState += (targetEnv - envState) * 0.006f

                    var sample = 0f
                    for (v in 0 until 4) {
                        val freq = chord[v].toDouble()
                        phases[v] += (2.0 * PI * freq) / sampleRate
                        if (phases[v] > 2.0 * PI) phases[v] -= 2.0 * PI
                        val fundamental = sin(phases[v]).toFloat()
                        val overtone = sin(phases[v] * 2.0).toFloat() * 0.20f
                        sample += (fundamental + overtone) * 0.14f
                    }
                    subPhase += (2.0 * PI * (chord[0] * 0.5)) / sampleRate
                    if (subPhase > 2.0 * PI) subPhase -= 2.0 * PI
                    sample += sin(subPhase).toFloat() * bassGain * 0.34f

                    val dry = sample * envState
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

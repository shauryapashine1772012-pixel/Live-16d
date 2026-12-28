package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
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
 * Real-time 44.1kHz stereo AudioTrack synthesizer routed through [IrsReverbProcessor]
 * so auditioning uses the exact same binaural 16D ITD + head-shadow + Small/Medium/Large/
 * Hall/Stadium/Cathedral/Custom WAV IRS engine as Live App Capture.
 */
class AuditionSynthEngine(
    private val getParams: () -> AudioDspParams,
    private val getOrbitAngleRad: () -> Float,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var renderJob: Job? = null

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
        val sampleRate = 44100
        val framesPerBuffer = 1024
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(framesPerBuffer * 4)

        val audioTrack = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull()

        if (audioTrack == null) {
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

        try {
            audioTrack.play()
            while (scope.isActive && _isPlaying.value) {
                val p = getParams()
                val angle = getOrbitAngleRad()
                val bassGain = 0.14f + p.bassBoost * 0.28f

                for (i in 0 until framesPerBuffer) {
                    val beatTimeSec = (totalFrames % (sampleRate * 3L)).toFloat() / sampleRate
                    val chordIndex = ((totalFrames / (sampleRate * 3L)) % chords.size).toInt()
                    val chord = chords[chordIndex]

                    // Soft musical pulse envelope so echo & IRS reverb tails clearly breathe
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
                        val overtone = sin(phases[v] * 2.0).toFloat() * 0.22f
                        sample += (fundamental + overtone) * 0.14f
                    }
                    subPhase += (2.0 * PI * (chord[0] * 0.5)) / sampleRate
                    if (subPhase > 2.0 * PI) subPhase -= 2.0 * PI
                    sample += sin(subPhase).toFloat() * bassGain * 0.35f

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
                )

                for (i in 0 until framesPerBuffer) {
                    val outIdx = i * 2
                    pcmBuffer[outIdx] = (bufL[i] * 28000f).toInt().coerceIn(-32767, 32767).toShort()
                    pcmBuffer[outIdx + 1] = (bufR[i] * 28000f).toInt().coerceIn(-32767, 32767).toShort()
                }

                audioTrack.write(pcmBuffer, 0, pcmBuffer.size)
                _levelMeter.value = peak
            }
        } finally {
            runCatching { audioTrack.stop() }
            runCatching { audioTrack.release() }
            _levelMeter.value = 0f
        }
    }
}

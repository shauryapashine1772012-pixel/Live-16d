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
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Real-time 44.1kHz stereo AudioTrack synthesizer with built-in 16D orbital panning,
 * stereo ping-pong echo delay line, and parallel damped comb + allpass reverb
 * representing Room and Stadium acoustic spaces. Allows immediate auditioning of
 * every DSP parameter even when no external media app is playing.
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

        // Echo delay line (max 1.35 seconds stereo)
        val maxEchoSamples = (sampleRate * 1.35f).toInt()
        val echoL = FloatArray(maxEchoSamples)
        val echoR = FloatArray(maxEchoSamples)
        var echoIdx = 0

        // Pre-delay line (max 120 ms)
        val maxPreDelay = (sampleRate * 0.12f).toInt()
        val preDelayL = FloatArray(maxPreDelay)
        val preDelayR = FloatArray(maxPreDelay)
        var preIdx = 0

        // Parallel damped comb filter bank (Schroeder/Moorer inspired)
        val combSizesL = intArrayOf(1557, 1617, 1491, 1422, 1277, 1356)
        val combSizesR = intArrayOf(1580, 1640, 1514, 1445, 1300, 1379)
        val combsL = Array(combSizesL.size) { FloatArray(combSizesL[it]) }
        val combsR = Array(combSizesR.size) { FloatArray(combSizesR[it]) }
        val combPosL = IntArray(combSizesL.size)
        val combPosR = IntArray(combSizesR.size)
        val combStoreL = FloatArray(combSizesL.size)
        val combStoreR = FloatArray(combSizesR.size)

        // Allpass diffusers
        val apSizesL = intArrayOf(225, 556)
        val apSizesR = intArrayOf(248, 579)
        val apL = Array(apSizesL.size) { FloatArray(apSizesL[it]) }
        val apR = Array(apSizesR.size) { FloatArray(apSizesR[it]) }
        val apPosL = IntArray(apSizesL.size)
        val apPosR = IntArray(apSizesR.size)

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

        val pcmBuffer = ShortArray(framesPerBuffer * 2)

        try {
            audioTrack.play()
            while (scope.isActive && _isPlaying.value) {
                val p = getParams()
                val angle = getOrbitAngleRad()
                val depth = if (p.orbitEnabled) p.orbitDepth else 0f

                // Map 16D orbital angle into stereo pan (-1..+1) and subtle front/back distance
                val pan = (sin(angle.toDouble()).toFloat() * depth).coerceIn(-1f, 1f)
                val frontBack = cos(angle.toDouble()).toFloat() * depth // +1 front, -1 rear
                val gainL = cos(((pan + 1f) * 0.25f * PI).toDouble()).toFloat()
                val gainR = sin(((pan + 1f) * 0.25f * PI).toDouble()).toFloat()
                val distanceScale = 0.72f + 0.28f * ((frontBack + 1f) * 0.5f)

                val echoDelaySamples = ((p.echoDelayMs / 1000f) * sampleRate)
                    .toInt()
                    .coerceIn(1, maxEchoSamples - 1)
                val echoFb = if (p.echoEnabled) p.echoFeedback.coerceIn(0f, 0.90f) else 0f
                val echoWet = if (p.echoEnabled) p.echoMix.coerceIn(0f, 1f) else 0f
                val pingPong = p.echoPingPong.coerceIn(0f, 1f)

                val preDelaySamples = ((p.preDelayMs / 1000f) * sampleRate)
                    .toInt()
                    .coerceIn(1, maxPreDelay - 1)

                // Derive stable comb feedback from decay time in ms (RT60 approximation)
                val avgCombSec = 1480f / sampleRate.toFloat()
                val decaySec = (p.decayTimeMs / 1000f).coerceIn(0.15f, 20f)
                val combFbBase = (10.0.pow((-3.0 * avgCombSec / decaySec))).toFloat()
                val roomInfluence = (p.roomDensity * 0.08f + p.roomLevel * 0.05f)
                val combFb = (combFbBase + roomInfluence * (1f - combFbBase)).coerceIn(0.32f, 0.96f)
                val damp = (1.15f - p.hfDampingRatio * 0.45f).coerceIn(0.08f, 0.85f)
                val reverbWet = (p.stadiumMix * 0.68f + p.roomLevel * 0.36f).coerceIn(0f, 1.0f)
                val apGain = (0.35f + p.diffusion * 0.32f).coerceIn(0.2f, 0.68f)
                val bassGain = 0.14f + p.bassBoost * 0.28f

                var peak = 0f
                for (i in 0 until framesPerBuffer) {
                    val beatTimeSec = (totalFrames % (sampleRate * 3L)).toFloat() / sampleRate
                    val chordIndex = ((totalFrames / (sampleRate * 3L)) % chords.size).toInt()
                    val chord = chords[chordIndex]

                    // Soft musical pulse envelope so echo & reverb tails clearly breathe!
                    val targetEnv = when {
                        beatTimeSec < 0.03f -> beatTimeSec / 0.03f
                        beatTimeSec < 0.42f -> 1f - (beatTimeSec - 0.03f) * 1.1f
                        beatTimeSec < 1.25f -> (0.57f - (beatTimeSec - 0.42f) * 0.68f).coerceAtLeast(0f)
                        else -> 0f
                    }
                    envState += (targetEnv - envState) * 0.006f

                    // Gentle chord arpeggiator shimmer + warm sub bass
                    var sample = 0f
                    for (v in 0 until 4) {
                        val freq = chord[v].toDouble()
                        phases[v] += (2.0 * PI * freq) / sampleRate
                        if (phases[v] > 2.0 * PI) phases[v] -= 2.0 * PI
                        val fundamental = sin(phases[v]).toFloat()
                        val overtone = sin(phases[v] * 2.0).toFloat() * 0.22f
                        sample += (fundamental + overtone) * 0.13f
                    }
                    subPhase += (2.0 * PI * (chord[0] * 0.5)) / sampleRate
                    if (subPhase > 2.0 * PI) subPhase -= 2.0 * PI
                    sample += sin(subPhase).toFloat() * bassGain * 0.35f

                    val dryMono = sample * envState
                    var inL = dryMono * gainL * distanceScale
                    var inR = dryMono * gainR * distanceScale

                    // Stereo ping-pong echo delay line
                    val readEchoIdx = (echoIdx - echoDelaySamples + maxEchoSamples) % maxEchoSamples
                    val dL = echoL[readEchoIdx]
                    val dR = echoR[readEchoIdx]

                    val fbL = inL + (dL * (1f - pingPong) + dR * pingPong) * echoFb
                    val fbR = inR + (dR * (1f - pingPong) + dL * pingPong) * echoFb
                    echoL[echoIdx] = tanh(fbL.toDouble()).toFloat()
                    echoR[echoIdx] = tanh(fbR.toDouble()).toFloat()
                    echoIdx = (echoIdx + 1) % maxEchoSamples

                    val withEchoL = inL + dL * echoWet * 0.85f
                    val withEchoR = inR + dR * echoWet * 0.85f

                    // Pre-delay feed for room/stadium reverb
                    val readPreIdx = (preIdx - preDelaySamples + maxPreDelay) % maxPreDelay
                    val revInL = preDelayL[readPreIdx]
                    val revInR = preDelayR[readPreIdx]
                    preDelayL[preIdx] = withEchoL
                    preDelayR[preIdx] = withEchoR
                    preIdx = (preIdx + 1) % maxPreDelay

                    val revMonoIn = (revInL + revInR) * 0.20f
                    var wetL = 0f
                    var wetR = 0f

                    for (c in combsL.indices) {
                        val cPosL = combPosL[c]
                        val outL = combsL[c][cPosL]
                        combStoreL[c] = outL * (1f - damp) + combStoreL[c] * damp
                        combsL[c][cPosL] = revMonoIn + combStoreL[c] * combFb
                        combPosL[c] = (cPosL + 1) % combsL[c].size
                        wetL += outL

                        val cPosR = combPosR[c]
                        val outR = combsR[c][cPosR]
                        combStoreR[c] = outR * (1f - damp) + combStoreR[c] * damp
                        combsR[c][cPosR] = revMonoIn + combStoreR[c] * combFb
                        combPosR[c] = (cPosR + 1) % combsR[c].size
                        wetR += outR
                    }
                    wetL /= combsL.size
                    wetR /= combsR.size

                    // Diffusion all-pass filters
                    for (a in apL.indices) {
                        val pL = apPosL[a]
                        val bufL = apL[a][pL]
                        val outL = -wetL + bufL
                        apL[a][pL] = wetL + bufL * apGain
                        apPosL[a] = (pL + 1) % apL[a].size
                        wetL = outL

                        val pR = apPosR[a]
                        val bufR = apR[a][pR]
                        val outR = -wetR + bufR
                        apR[a][pR] = wetR + bufR * apGain
                        apPosR[a] = (pR + 1) % apR[a].size
                        wetR = outR
                    }

                    // Stereo width blend
                    val mid = (wetL + wetR) * 0.5f
                    val side = (wetL - wetR) * 0.5f * (0.4f + p.spatialWidth * 0.9f)
                    val spreadWetL = mid + side
                    val spreadWetR = mid - side

                    val mixOutL = tanh(((withEchoL * (1f - reverbWet * 0.32f)) + spreadWetL * reverbWet * 1.4f).toDouble()).toFloat()
                    val mixOutR = tanh(((withEchoR * (1f - reverbWet * 0.32f)) + spreadWetR * reverbWet * 1.4f).toDouble()).toFloat()

                    val absMax = maxOf(kotlin.math.abs(mixOutL), kotlin.math.abs(mixOutR))
                    if (absMax > peak) peak = absMax

                    val outIdx = i * 2
                    pcmBuffer[outIdx] = (mixOutL * 28000f).toInt().coerceIn(-32767, 32767).toShort()
                    pcmBuffer[outIdx + 1] = (mixOutR * 28000f).toInt().coerceIn(-32767, 32767).toShort()

                    totalFrames++
                }

                audioTrack.write(pcmBuffer, 0, pcmBuffer.size)
                _levelMeter.value = peak.coerceIn(0f, 1f)
            }
        } finally {
            runCatching { audioTrack.stop() }
            runCatching { audioTrack.release() }
            _levelMeter.value = 0f
        }
    }
}

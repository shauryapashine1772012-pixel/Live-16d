package com.example.audio

import android.content.Context
import android.net.Uri
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Shared WAV Impulse Response (IRS) loader for real-time custom convolution reverb.
 * Parses standard PCM 16-bit, 24-bit, or 32-bit float mono/stereo WAV files via
 * Android's zero-permission Document Picker URI.
 */
object CustomIrsStore {
    @Volatile
    var loadedName: String = ""
        private set

    @Volatile
    var kernelL: FloatArray = FloatArray(0)
        private set

    @Volatile
    var kernelR: FloatArray = FloatArray(0)
        private set

    fun clear() {
        loadedName = ""
        kernelL = FloatArray(0)
        kernelR = FloatArray(0)
    }

    fun loadFromUri(context: Context, uri: Uri, displayName: String): Result<String> = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
            val maxBytes = 12 * 1024 * 1024
            val chunk = ByteArray(16 * 1024)
            val out = java.io.ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = stream.read(chunk)
                if (read <= 0) break
                total += read
                if (total > maxBytes) error("IRS file is too large (max 12 MB .wav)")
                out.write(chunk, 0, read)
            }
            out.toByteArray()
        } ?: error("Could not read selected IRS file")
        if (bytes.size < 44) error("File is too small to be a valid WAV IRS")

        val riff = String(bytes, 0, 4, Charsets.US_ASCII)
        val wave = String(bytes, 8, 4, Charsets.US_ASCII)
        if (riff != "RIFF" || wave != "WAVE") error("Please select a standard .wav IRS file")

        var audioFormat = 1
        var channels = 1
        var sampleRate = 44100
        var bitsPerSample = 16
        var dataOffset = -1
        var dataSize = 0

        var pos = 12
        while (pos + 8 <= bytes.size) {
            val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = readIntLE(bytes, pos + 4)
            pos += 8
            if (chunkId == "fmt " && pos + 16 <= bytes.size) {
                audioFormat = readShortLE(bytes, pos).toInt() and 0xFFFF
                channels = readShortLE(bytes, pos + 2).toInt() and 0xFFFF
                sampleRate = readIntLE(bytes, pos + 4).coerceAtLeast(8000)
                bitsPerSample = readShortLE(bytes, pos + 14).toInt() and 0xFFFF
            } else if (chunkId == "data") {
                dataOffset = pos
                dataSize = chunkSize.coerceAtMost(bytes.size - pos)
                break
            }
            pos += chunkSize + (chunkSize and 1)
        }

        if (dataOffset < 0 || dataSize <= 0) error("No PCM audio data found in WAV file")

        val bytesPerSample = (bitsPerSample / 8).coerceAtLeast(1)
        val frameSize = bytesPerSample * channels.coerceAtLeast(1)
        val totalFrames = dataSize / frameSize
        // Cap kernel length to keep mobile real-time convolution smooth & glitch-free (~190 taps sparse/downsampled)
        val rawL = FloatArray(totalFrames)
        val rawR = FloatArray(totalFrames)

        var peak = 0.0001f
        for (i in 0 until totalFrames) {
            val base = dataOffset + i * frameSize
            val sL = decodeSample(bytes, base, audioFormat, bitsPerSample)
            val sR = if (channels >= 2) decodeSample(bytes, base + bytesPerSample, audioFormat, bitsPerSample) else sL
            rawL[i] = sL
            rawR[i] = sR
            val m = maxOf(abs(sL), abs(sR))
            if (m > peak) peak = m
        }

        // Extract peak-preserving impulse taps across the WAV duration (~1.1s max) for rich low-CPU real-time convolution
        val maxDurationSamples = minOf(totalFrames, sampleRate)
        val tapCount = 128
        val step = maxOf(1, maxDurationSamples / tapCount)
        val outL = FloatArray(tapCount)
        val outR = FloatArray(tapCount)
        var energySum = 0f
        for (t in 0 until tapCount) {
            val start = (t * step).coerceAtMost(totalFrames - 1)
            val end = ((t + 1) * step).coerceAtMost(totalFrames)
            var bestL = 0f
            var bestR = 0f
            for (k in start until end) {
                if (abs(rawL[k]) > abs(bestL)) bestL = rawL[k]
                if (abs(rawR[k]) > abs(bestR)) bestR = rawR[k]
            }
            val vL = bestL / peak
            val vR = bestR / peak
            outL[t] = vL
            outR[t] = vR
            energySum += abs(vL) + abs(vR)
        }
        val norm = if (energySum > 0.01f) 3.8f / sqrt(energySum) else 1f
        for (t in 0 until tapCount) {
            outL[t] *= norm
            outR[t] *= norm
        }

        kernelL = outL
        kernelR = outR
        loadedName = displayName.ifBlank { "Custom IRS.wav" }
        loadedName
    }

    private fun decodeSample(bytes: ByteArray, offset: Int, format: Int, bits: Int): Float {
        if (offset + (bits / 8) > bytes.size) return 0f
        return when {
            format == 3 && bits == 32 -> Float.fromBits(readIntLE(bytes, offset))
            bits == 16 -> readShortLE(bytes, offset) / 32768f
            bits == 24 -> {
                val b0 = bytes[offset].toInt() and 0xFF
                val b1 = bytes[offset + 1].toInt() and 0xFF
                val b2 = bytes[offset + 2].toInt()
                ((b2 shl 16) or (b1 shl 8) or b0) / 8388608f
            }
            bits == 8 -> ((bytes[offset].toInt() and 0xFF) - 128) / 128f
            else -> readShortLE(bytes, offset) / 32768f
        }
    }

    private fun readShortLE(b: ByteArray, i: Int): Short =
        ((b[i].toInt() and 0xFF) or ((b[i + 1].toInt() and 0xFF) shl 8)).toShort()

    private fun readIntLE(b: ByteArray, i: Int): Int =
        (b[i].toInt() and 0xFF) or
            ((b[i + 1].toInt() and 0xFF) shl 8) or
            ((b[i + 2].toInt() and 0xFF) shl 16) or
            ((b[i + 3].toInt() and 0xFF) shl 24)
}

/**
 * True Binaural 16D + IRS Convolution / FDN Reverb + Stereo Ping-Pong Echo processor.
 * Used identically by both the Live App Audio Capture engine and the built-in Audition Synth.
 */
class IrsReverbProcessor(private val sampleRate: Int = 44100) {

    // True ITD (Interaural Time Difference) fractional ear delay buffer (~2 ms max)
    private val itdBufSize = (sampleRate * 0.004f).toInt().coerceAtLeast(128)
    private val itdBufL = FloatArray(itdBufSize)
    private val itdBufR = FloatArray(itdBufSize)
    private var itdIdx = 0

    // Head-shadow low-pass filter states (makes sound genuinely go BEHIND your head!)
    private var shadowL = 0f
    private var shadowR = 0f

    // Real-time sub-bass low-shelf filter states (~110 Hz) so Sub Bass Depth works in Live IRS & Audition
    private var bassLpL = 0f
    private var bassLpR = 0f

    // Ping-pong stereo echo delay line (1.35s)
    private val maxEchoSamples = (sampleRate * 1.35f).toInt()
    private val echoL = FloatArray(maxEchoSamples)
    private val echoR = FloatArray(maxEchoSamples)
    private var echoIdx = 0

    // Pre-delay line (max 120 ms)
    private val maxPreDelay = (sampleRate * 0.12f).toInt()
    private val preDelayL = FloatArray(maxPreDelay)
    private val preDelayR = FloatArray(maxPreDelay)
    private var preIdx = 0

    // Early reflections FIR buffer (120ms) for authentic Small / Medium / Large / Hall acoustics
    private val erBufSize = (sampleRate * 0.16f).toInt()
    private val erBuf = FloatArray(erBufSize)
    private var erIdx = 0

    // Custom WAV IRS sparse convolution ring buffer (~1.1s)
    private val convBufSize = (sampleRate * 1.15f).toInt()
    private val convBufL = FloatArray(convBufSize)
    private val convBufR = FloatArray(convBufSize)
    private var convIdx = 0

    // 8-comb stereo FDN Reverb Bank + 4 all-pass diffusers
    private val combSizesL = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617)
    private val combSizesR = intArrayOf(1139, 1211, 1300, 1379, 1445, 1514, 1580, 1640)
    private val combsL = Array(combSizesL.size) { FloatArray(combSizesL[it]) }
    private val combsR = Array(combSizesR.size) { FloatArray(combSizesR[it]) }
    private val combPosL = IntArray(combSizesL.size)
    private val combPosR = IntArray(combSizesR.size)
    private val combStoreL = FloatArray(combSizesL.size)
    private val combStoreR = FloatArray(combSizesR.size)

    private val apSizesL = intArrayOf(225, 341, 441, 556)
    private val apSizesR = intArrayOf(248, 364, 464, 579)
    private val apL = Array(apSizesL.size) { FloatArray(apSizesL[it]) }
    private val apR = Array(apSizesR.size) { FloatArray(apSizesR[it]) }
    private val apPosL = IntArray(apSizesL.size)
    private val apPosR = IntArray(apSizesR.size)

    // Smooth parameter interpolation state to eliminate zipper noise
    private var smoothPan = 0f
    private var smoothRear = 0f

    /**
     * Processes stereo PCM buffers in-place for crisp, zero-allocation 16D + IRS audio.
     */
    fun processStereoBuffer(
        inOutL: FloatArray,
        inOutR: FloatArray,
        frames: Int,
        params: AudioDspParams,
        orbitAngleRad: Float,
    ): Float {
        val depth = if (params.orbitEnabled) params.orbitDepth.coerceIn(0f, 1f) else 0f
        val targetPan = sin(orbitAngleRad.toDouble()).toFloat() * depth // -1 left .. +1 right
        val targetRear = ((1f - cos(orbitAngleRad.toDouble()).toFloat()) * 0.5f) * depth // 0 front .. 1 rear

        val echoDelaySamples = ((params.echoDelayMs / 1000f) * sampleRate)
            .toInt()
            .coerceIn(1, maxEchoSamples - 1)
        val echoFb = if (params.echoEnabled) params.echoFeedback.coerceIn(0f, 0.90f) else 0f
        val echoWet = if (params.echoEnabled) params.echoMix.coerceIn(0f, 1f) else 0f
        val pingPong = params.echoPingPong.coerceIn(0f, 1f)

        val preDelaySamples = ((params.preDelayMs / 1000f) * sampleRate)
            .toInt()
            .coerceIn(1, maxPreDelay - 1)

        // Tune comb delay feedback directly to RT60 decayTimeMs
        val spaceScale = when (params.space) {
            AcousticSpace.SMALL -> 0.55f
            AcousticSpace.MEDIUM -> 0.85f
            AcousticSpace.LARGE -> 1.15f
            AcousticSpace.HALL -> 1.38f
            AcousticSpace.STADIUM -> 1.65f
            AcousticSpace.CATHEDRAL -> 1.85f
            AcousticSpace.CUSTOM_IRS -> 1.10f
        }
        val avgCombSec = (1380f * spaceScale) / sampleRate.toFloat()
        val decaySec = (params.decayTimeMs / 1000f).coerceIn(0.15f, 20f)
        val combFbBase = (10.0.pow((-3.0 * avgCombSec / decaySec))).toFloat()
        val combFb = (combFbBase + params.roomDensity * 0.04f * (1f - combFbBase)).coerceIn(0.28f, 0.968f)
        val damp = (1.12f - params.hfDampingRatio * 0.44f).coerceIn(0.08f, 0.84f)
        val apGain = (0.38f + params.diffusion * 0.30f).coerceIn(0.2f, 0.68f)
        val reverbWet = (params.stadiumMix * 0.66f + params.roomLevel * 0.38f).coerceIn(0f, 1.0f)

        // Early reflection tap timings scaled by Small / Med / Large / Hall / Stadium
        val erScale = when (params.space) {
            AcousticSpace.SMALL -> 0.32f
            AcousticSpace.MEDIUM -> 0.62f
            AcousticSpace.LARGE -> 0.95f
            AcousticSpace.HALL -> 1.25f
            AcousticSpace.STADIUM -> 1.85f
            AcousticSpace.CATHEDRAL -> 2.15f
            AcousticSpace.CUSTOM_IRS -> 1.0f
        }
        val erTap1 = ((sampleRate * 0.009f * erScale).toInt()).coerceIn(1, erBufSize - 1)
        val erTap2 = ((sampleRate * 0.017f * erScale).toInt()).coerceIn(1, erBufSize - 1)
        val erTap3 = ((sampleRate * 0.029f * erScale).toInt()).coerceIn(1, erBufSize - 1)
        val erTap4 = ((sampleRate * 0.043f * erScale).toInt()).coerceIn(1, erBufSize - 1)
        val erLevel = params.earlyReflections * (0.28f + params.roomLevel * 0.40f)

        val useCustomWav = params.space == AcousticSpace.CUSTOM_IRS && CustomIrsStore.kernelL.isNotEmpty()
        val kL = CustomIrsStore.kernelL
        val kR = CustomIrsStore.kernelR
        val convStride = if (kL.isNotEmpty()) maxOf(1, (sampleRate * 0.95f / kL.size).toInt()) else 1

        val bassDrive = params.bassBoost.coerceIn(0f, 1f) * 1.15f
        val bassAlpha = (2.0 * PI * 110.0 / sampleRate).toFloat().coerceIn(0.005f, 0.08f)

        var peak = 0f
        for (i in 0 until frames) {
            smoothPan += (targetPan - smoothPan) * 0.0038f
            smoothRear += (targetRear - smoothRear) * 0.0038f

            val rawL = inOutL[i]
            val rawR = inOutR[i]

            // Real sub-bass enhancement (~110Hz shelf)
            bassLpL += (rawL - bassLpL) * bassAlpha
            bassLpR += (rawR - bassLpR) * bassAlpha
            val dryL = rawL + bassLpL * bassDrive
            val dryR = rawR + bassLpR * bassDrive

            // Preserve original stereo image near front/center while cleanly focusing & orbiting left-right
            val mono = (dryL + dryR) * 0.5f
            val sideKeep = (1f - abs(smoothPan) * 0.65f) * (0.55f + params.spatialWidth * 0.45f)
            val srcL = mono + (dryL - mono) * sideKeep
            val srcR = mono + (dryR - mono) * sideKeep

            // Equal-power stereo panning
            val panAngle = ((smoothPan + 1f) * 0.25f * PI)
            val gainL = cos(panAngle).toFloat()
            val gainR = sin(panAngle).toFloat()

            // True Interaural Time Difference (up to 0.70ms ear offset)
            val itdSamples = (abs(smoothPan) * 0.00070f * sampleRate).toInt().coerceIn(0, itdBufSize - 1)
            itdBufL[itdIdx] = srcL * gainL
            itdBufR[itdIdx] = srcR * gainR
            val delayedIdx = (itdIdx - itdSamples + itdBufSize) % itdBufSize
            var spL = if (smoothPan > 0f) itdBufL[delayedIdx] else itdBufL[itdIdx]
            var spR = if (smoothPan < 0f) itdBufR[delayedIdx] else itdBufR[itdIdx]
            itdIdx = (itdIdx + 1) % itdBufSize

            // Head-shadow low-pass filter when sound goes behind the listener's head
            val lpCoeff = (0.14f + (1f - smoothRear) * 0.86f).coerceIn(0.14f, 1.0f)
            shadowL += (spL - shadowL) * lpCoeff
            shadowR += (spR - shadowR) * lpCoeff
            val distGain = 1.0f - smoothRear * 0.20f
            spL = shadowL * distGain * 1.25f
            spR = shadowR * distGain * 1.25f

            // Ping-pong stereo echo delay line
            val readEchoIdx = (echoIdx - echoDelaySamples + maxEchoSamples) % maxEchoSamples
            val dL = echoL[readEchoIdx]
            val dR = echoR[readEchoIdx]
            echoL[echoIdx] = tanh((spL + (dL * (1f - pingPong) + dR * pingPong) * echoFb).toDouble()).toFloat()
            echoR[echoIdx] = tanh((spR + (dR * (1f - pingPong) + dL * pingPong) * echoFb).toDouble()).toFloat()
            echoIdx = (echoIdx + 1) % maxEchoSamples

            val withEchoL = spL + dL * echoWet * 0.82f
            val withEchoR = spR + dR * echoWet * 0.82f

            // Early reflections FIR for authentic Small/Med/Large room sense
            erBuf[erIdx] = (withEchoL + withEchoR) * 0.5f
            val erL = (
                erBuf[(erIdx - erTap1 + erBufSize) % erBufSize] * 0.50f +
                    erBuf[(erIdx - erTap3 + erBufSize) % erBufSize] * 0.34f
                ) * erLevel
            val erR = (
                erBuf[(erIdx - erTap2 + erBufSize) % erBufSize] * 0.48f +
                    erBuf[(erIdx - erTap4 + erBufSize) % erBufSize] * 0.32f
                ) * erLevel
            erIdx = (erIdx + 1) % erBufSize

            // Pre-delay feed
            val readPreIdx = (preIdx - preDelaySamples + maxPreDelay) % maxPreDelay
            val revInL = preDelayL[readPreIdx]
            val revInR = preDelayR[readPreIdx]
            preDelayL[preIdx] = withEchoL
            preDelayR[preIdx] = withEchoR
            preIdx = (preIdx + 1) % maxPreDelay

            var wetL = 0f
            var wetR = 0f

            if (useCustomWav) {
                // Real-time sparse stereo convolution with user's imported .wav IRS!
                convBufL[convIdx] = revInL
                convBufR[convIdx] = revInR
                var accL = 0f
                var accR = 0f
                for (t in kL.indices) {
                    val tapIdx = (convIdx - t * convStride + convBufSize) % convBufSize
                    accL += convBufL[tapIdx] * kL[t]
                    accR += convBufR[tapIdx] * kR[t]
                }
                convIdx = (convIdx + 1) % convBufSize
                wetL = accL * 0.55f + erL
                wetR = accR * 0.55f + erR
            } else {
                // Rich 8-comb + 4-allpass stereo FDN reverb matching Small/Med/Large/Hall/Stadium/Cathedral IRS
                val revMonoIn = (revInL + revInR) * 0.28f
                for (c in combsL.indices) {
                    val pL = combPosL[c]
                    val oL = combsL[c][pL]
                    combStoreL[c] = oL * (1f - damp) + combStoreL[c] * damp
                    combsL[c][pL] = revMonoIn + combStoreL[c] * combFb
                    combPosL[c] = (pL + 1) % combsL[c].size
                    wetL += oL

                    val pR = combPosR[c]
                    val oR = combsR[c][pR]
                    combStoreR[c] = oR * (1f - damp) + combStoreR[c] * damp
                    combsR[c][pR] = revMonoIn + combStoreR[c] * combFb
                    combPosR[c] = (pR + 1) % combsR[c].size
                    wetR += oR
                }
                wetL = (wetL / combsL.size) + erL * 0.45f
                wetR = (wetR / combsR.size) + erR * 0.45f

                for (a in apL.indices) {
                    val pL = apPosL[a]
                    val bL = apL[a][pL]
                    val oL = -wetL + bL
                    apL[a][pL] = wetL + bL * apGain
                    apPosL[a] = (pL + 1) % apL[a].size
                    wetL = oL

                    val pR = apPosR[a]
                    val bR = apR[a][pR]
                    val oR = -wetR + bR
                    apR[a][pR] = wetR + bR * apGain
                    apPosR[a] = (pR + 1) % apR[a].size
                    wetR = oR
                }
            }

            // Mid/Side spatial width enhancer
            val mid = (wetL + wetR) * 0.5f
            val side = (wetL - wetR) * 0.5f * (0.45f + params.spatialWidth * 1.1f)
            val spreadL = mid + side
            val spreadR = mid - side

            val outL = tanh(((withEchoL * (1f - reverbWet * 0.35f)) + spreadL * reverbWet * 1.55f).toDouble()).toFloat()
            val outR = tanh(((withEchoR * (1f - reverbWet * 0.35f)) + spreadR * reverbWet * 1.55f).toDouble()).toFloat()

            inOutL[i] = outL
            inOutR[i] = outR

            val p = maxOf(abs(outL), abs(outR))
            if (p > peak) peak = p
        }
        return peak.coerceIn(0f, 1f)
    }
}

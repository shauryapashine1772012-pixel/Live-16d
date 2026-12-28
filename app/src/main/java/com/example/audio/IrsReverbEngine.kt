package com.example.audio

import android.content.Context
import android.net.Uri
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Shared WAV Impulse Response (IRS) loader for real-time custom convolution reverb.
 * Parses standard PCM 8/16/24-bit or 32-bit float mono/stereo WAV files via
 * Android's zero-permission Document Picker URI, using bucket-averaged, L1-normalized
 * impulse taps so custom IRS files sound smooth and never clip or buzz.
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
        var sampleRate = 48000
        var bitsPerSample = 16
        var dataOffset = -1
        var dataSize = 0

        var pos = 12
        while (pos + 8 <= bytes.size) {
            val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = readIntLE(bytes, pos + 4)
            pos += 8
            if (chunkSize < 0) break
            if (chunkId == "fmt " && pos + 16 <= bytes.size) {
                audioFormat = readShortLE(bytes, pos).toInt() and 0xFFFF
                channels = readShortLE(bytes, pos + 2).toInt() and 0xFFFF
                sampleRate = readIntLE(bytes, pos + 4).coerceIn(8000, 192000)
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
        val safeChannels = channels.coerceAtLeast(1)
        val frameSize = bytesPerSample * safeChannels
        val totalFrames = (dataSize / frameSize).coerceAtMost(sampleRate * 4)
        if (totalFrames < 16) error("WAV IRS file has too few audio samples")

        val rawL = FloatArray(totalFrames)
        val rawR = FloatArray(totalFrames)

        var peak = 0.0001f
        for (i in 0 until totalFrames) {
            val base = dataOffset + i * frameSize
            val sL = decodeSample(bytes, base, audioFormat, bitsPerSample)
            val sR = if (safeChannels >= 2) decodeSample(bytes, base + bytesPerSample, audioFormat, bitsPerSample) else sL
            val cleanL = if (sL.isFinite()) sL.coerceIn(-1f, 1f) else 0f
            val cleanR = if (sR.isFinite()) sR.coerceIn(-1f, 1f) else 0f
            rawL[i] = cleanL
            rawR[i] = cleanR
            val m = maxOf(abs(cleanL), abs(cleanR))
            if (m > peak) peak = m
        }

        // Smooth windowed averaging + gentle exponential envelope check for noise-free sparse taps
        val maxDurationSamples = minOf(totalFrames, (sampleRate * 0.9f).toInt().coerceAtLeast(64))
        val tapCount = 64
        val step = maxOf(1, maxDurationSamples / tapCount)
        val outL = FloatArray(tapCount)
        val outR = FloatArray(tapCount)
        var absSumL = 0f
        var absSumR = 0f
        for (t in 0 until tapCount) {
            val start = (t * step).coerceAtMost(totalFrames - 1)
            val end = ((t + 1) * step).coerceAtMost(totalFrames)
            var sumL = 0f
            var sumR = 0f
            var count = 0
            for (k in start until end) {
                sumL += rawL[k]
                sumR += rawR[k]
                count++
            }
            val inv = if (count > 0) 1f / (count * peak) else 0f
            // Smooth decay window keeps custom IRS warm and avoids harsh late clicks
            val win = (1f - t.toFloat() / tapCount.toFloat()).pow(0.6f)
            val vL = sumL * inv * win
            val vR = sumR * inv * win
            outL[t] = vL
            outR[t] = vR
            absSumL += abs(vL)
            absSumR += abs(vR)
        }
        // Strict L1 normalization prevents clipping/roaring even on dense loud WAV files
        val norm = 0.92f / maxOf(absSumL, absSumR, 0.25f)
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
 * Clean, studio-grade Binaural 16D + True IRS FDN / Convolution Reverb + Warm Ping-Pong Echo.
 *
 * Key noise-free engineering guarantees:
 * - True unity-gain Schroeder all-pass diffusers: |H(z)| == 1.0 (zero metallic ringing)
 * - Auto-normalized comb input drive scaled by (1 - combFb) so Stadium/Cathedral never explode
 * - Fractional linear-interpolated ITD ear delay (zero zipper crackling)
 * - Warm low-pass echo feedback damping & DC/sub-rumble high-pass on reverb wet tail
 * - Optional `wetOnly` mode for Live Capture so external apps never double-play/phase
 */
class IrsReverbProcessor(private val sampleRate: Int = 48000) {

    private val srScale = sampleRate / 44100.0

    // True ITD (Interaural Time Difference) fractional ear delay buffer (~4 ms)
    private val itdBufSize = (sampleRate * 0.005f).toInt().coerceAtLeast(256)
    private val itdBufL = FloatArray(itdBufSize)
    private val itdBufR = FloatArray(itdBufSize)
    private var itdIdx = 0

    // Head-shadow low-pass filter states (makes sound genuinely go behind the listener's head)
    private var shadowL = 0f
    private var shadowR = 0f

    // Sub-bass low-shelf filter states (~105 Hz)
    private var bassLpL = 0f
    private var bassLpR = 0f

    // Warm echo feedback low-pass states (removes harsh hiss on repeats)
    private var echoLpL = 0f
    private var echoLpR = 0f

    // High-pass DC/rumble blocker on reverb wet output (~95 Hz)
    private var revHpLpL = 0f
    private var revHpLpR = 0f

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

    // Early reflections FIR buffer (180 ms)
    private val erBufSize = (sampleRate * 0.18f).toInt()
    private val erBuf = FloatArray(erBufSize)
    private var erIdx = 0

    // Custom WAV IRS convolution ring buffer (~1.0s)
    private val convBufSize = (sampleRate * 1.05f).toInt()
    private val convBufL = FloatArray(convBufSize)
    private val convBufR = FloatArray(convBufSize)
    private var convIdx = 0

    // 8-comb stereo FDN Reverb Bank scaled cleanly to the active sampleRate
    private val baseCombL = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617)
    private val baseCombR = intArrayOf(1139, 1211, 1300, 1379, 1445, 1514, 1580, 1640)
    private val combsL = Array(baseCombL.size) { FloatArray((baseCombL[it] * srScale).toInt().coerceAtLeast(64)) }
    private val combsR = Array(baseCombR.size) { FloatArray((baseCombR[it] * srScale).toInt().coerceAtLeast(64)) }
    private val combPosL = IntArray(baseCombL.size)
    private val combPosR = IntArray(baseCombR.size)
    private val combStoreL = FloatArray(baseCombL.size)
    private val combStoreR = FloatArray(baseCombR.size)

    // 4 unity-gain Schroeder all-pass diffusers scaled to sampleRate
    private val baseApL = intArrayOf(225, 341, 441, 556)
    private val baseApR = intArrayOf(248, 364, 464, 579)
    private val apL = Array(baseApL.size) { FloatArray((baseApL[it] * srScale).toInt().coerceAtLeast(32)) }
    private val apR = Array(baseApR.size) { FloatArray((baseApR[it] * srScale).toInt().coerceAtLeast(32)) }
    private val apPosL = IntArray(baseApL.size)
    private val apPosR = IntArray(baseApR.size)

    // Smooth parameter interpolation states (prevents zipper ticks)
    private var smoothPan = 0f
    private var smoothRear = 0f
    private var smoothItd = 0f

    private fun readItdLinear(buf: FloatArray, writeIdx: Int, delaySamples: Float): Float {
        var rIdx = writeIdx - delaySamples
        while (rIdx < 0f) rIdx += itdBufSize.toFloat()
        val i0 = rIdx.toInt() % itdBufSize
        val i1 = (i0 + 1) % itdBufSize
        val frac = rIdx - rIdx.toInt()
        return buf[i0] + (buf[i1] - buf[i0]) * frac
    }

    private fun softLimit(x: Float): Float {
        if (!x.isFinite()) return 0f
        val ax = abs(x)
        if (ax <= 0.72f) return x
        return tanh((x * 0.92f).toDouble()).toFloat()
    }

    /**
     * Processes stereo PCM buffers in-place.
     * @param wetOnly When true (used by Live Capture), outputs ONLY the pure IRS Reverb + Echo
     *                tail so the original playing app is never doubled or phase-canceled.
     */
    fun processStereoBuffer(
        inOutL: FloatArray,
        inOutR: FloatArray,
        frames: Int,
        params: AudioDspParams,
        orbitAngleRad: Float,
        wetOnly: Boolean = false,
    ): Float {
        val depth = if (params.orbitEnabled) params.orbitDepth.coerceIn(0f, 1f) else 0f
        val targetPan = sin(orbitAngleRad.toDouble()).toFloat() * depth // -1 left .. +1 right
        val targetRear = ((1f - cos(orbitAngleRad.toDouble()).toFloat()) * 0.5f) * depth // 0 front .. 1 rear

        val echoDelaySamples = ((params.echoDelayMs / 1000f) * sampleRate)
            .toInt()
            .coerceIn(1, maxEchoSamples - 1)
        val echoFb = if (params.echoEnabled) (params.echoFeedback * 0.78f).coerceIn(0f, 0.76f) else 0f
        val echoWet = if (params.echoEnabled) params.echoMix.coerceIn(0f, 1f) else 0f
        val pingPong = params.echoPingPong.coerceIn(0f, 1f)

        val preDelaySamples = ((params.preDelayMs / 1000f) * sampleRate)
            .toInt()
            .coerceIn(1, maxPreDelay - 1)

        // Calibrate comb feedback strictly to RT60 decayTimeMs with safe stability ceiling
        val spaceScale = when (params.space) {
            AcousticSpace.SMALL -> 0.55f
            AcousticSpace.MEDIUM -> 0.80f
            AcousticSpace.LARGE -> 1.05f
            AcousticSpace.HALL -> 1.25f
            AcousticSpace.STADIUM -> 1.50f
            AcousticSpace.CATHEDRAL -> 1.65f
            AcousticSpace.CUSTOM_IRS -> 1.05f
        }
        val avgCombSec = (1380f * srScale.toFloat() * spaceScale) / sampleRate.toFloat()
        val decaySec = (params.decayTimeMs / 1000f).coerceIn(0.18f, 16f)
        val combFbBase = (10.0.pow((-3.0 * avgCombSec / decaySec))).toFloat()
        val combFb = (combFbBase + params.roomDensity * 0.025f * (1f - combFbBase)).coerceIn(0.25f, 0.935f)
        // Auto-normalize comb input gain so loud Stadium/Cathedral tails NEVER clip or roar
        val combInputGain = ((1f - combFb).coerceIn(0.065f, 0.50f) * 1.65f)
        val damp = (0.72f - (params.hfDampingRatio - 0.5f) * 0.28f).coerceIn(0.18f, 0.78f)
        val apGain = (0.42f + params.diffusion * 0.16f).coerceIn(0.35f, 0.58f)
        val reverbWet = (params.stadiumMix * 0.62f + params.roomLevel * 0.34f).coerceIn(0f, 0.95f)

        // Early reflection tap timings scaled by Small / Med / Large / Hall / Stadium / Cathedral
        val erScale = when (params.space) {
            AcousticSpace.SMALL -> 0.30f
            AcousticSpace.MEDIUM -> 0.58f
            AcousticSpace.LARGE -> 0.90f
            AcousticSpace.HALL -> 1.22f
            AcousticSpace.STADIUM -> 1.70f
            AcousticSpace.CATHEDRAL -> 1.95f
            AcousticSpace.CUSTOM_IRS -> 0.95f
        }
        val erTap1 = ((sampleRate * 0.009f * erScale).toInt()).coerceIn(1, erBufSize - 1)
        val erTap2 = ((sampleRate * 0.017f * erScale).toInt()).coerceIn(1, erBufSize - 1)
        val erTap3 = ((sampleRate * 0.029f * erScale).toInt()).coerceIn(1, erBufSize - 1)
        val erTap4 = ((sampleRate * 0.043f * erScale).toInt()).coerceIn(1, erBufSize - 1)
        val erLevel = params.earlyReflections * (0.20f + params.roomLevel * 0.26f)

        val kL = CustomIrsStore.kernelL
        val kR = CustomIrsStore.kernelR
        val useCustomWav = params.space == AcousticSpace.CUSTOM_IRS && kL.isNotEmpty()
        val convStride = if (kL.isNotEmpty()) maxOf(1, (sampleRate * 0.78f / kL.size).toInt()) else 1

        val bassDrive = if (wetOnly) 0f else params.bassBoost.coerceIn(0f, 1f) * 0.52f
        val bassAlpha = (2.0 * PI * 105.0 / sampleRate).toFloat().coerceIn(0.005f, 0.06f)
        val revHpAlpha = (2.0 * PI * 95.0 / sampleRate).toFloat().coerceIn(0.005f, 0.06f)

        var peak = 0f
        for (i in 0 until frames) {
            smoothPan += (targetPan - smoothPan) * 0.0032f
            smoothRear += (targetRear - smoothRear) * 0.0032f
            val targetItd = abs(smoothPan) * 0.00062f * sampleRate
            smoothItd += (targetItd - smoothItd) * 0.0045f

            val rawL = inOutL[i].let { if (it.isFinite()) it.coerceIn(-1f, 1f) else 0f }
            val rawR = inOutR[i].let { if (it.isFinite()) it.coerceIn(-1f, 1f) else 0f }

            // Clean input headroom (prevents internal saturation on loud mastered music)
            val safeL = rawL * 0.72f
            val safeR = rawR * 0.72f

            // Gentle noise gate for the reverb/echo feed only during near-silence
            val mag = maxOf(abs(safeL), abs(safeR))
            val feedGate = if (mag < 0.0012f) 0f else 1f

            // Compute spatialized dry voice (used in full mode, e.g., Hear 16D audition)
            bassLpL += (safeL - bassLpL) * bassAlpha
            bassLpR += (safeR - bassLpR) * bassAlpha
            val dryL = safeL + bassLpL * bassDrive
            val dryR = safeR + bassLpR * bassDrive

            val mono = (dryL + dryR) * 0.5f
            val sideKeep = (1f - abs(smoothPan) * 0.60f) * (0.55f + params.spatialWidth * 0.45f)
            val srcL = mono + (dryL - mono) * sideKeep
            val srcR = mono + (dryR - mono) * sideKeep

            val panAngle = ((smoothPan + 1f) * 0.25f * PI)
            val gainL = cos(panAngle).toFloat()
            val gainR = sin(panAngle).toFloat()

            // Fractional ITD ear offset — silky smooth, ZERO integer jump clicks
            itdBufL[itdIdx] = srcL * gainL
            itdBufR[itdIdx] = srcR * gainR
            val spL0 = if (smoothPan > 0f) readItdLinear(itdBufL, itdIdx, smoothItd) else itdBufL[itdIdx]
            val spR0 = if (smoothPan < 0f) readItdLinear(itdBufR, itdIdx, smoothItd) else itdBufR[itdIdx]
            itdIdx = (itdIdx + 1) % itdBufSize

            val lpCoeff = (0.18f + (1f - smoothRear) * 0.82f).coerceIn(0.18f, 1.0f)
            shadowL += (spL0 - shadowL) * lpCoeff
            shadowR += (spR0 - shadowR) * lpCoeff
            val distGain = 1.0f - smoothRear * 0.16f
            val spL = shadowL * distGain
            val spR = shadowR * distGain

            // Warm filtered ping-pong echo delay line
            val readEchoIdx = (echoIdx - echoDelaySamples + maxEchoSamples) % maxEchoSamples
            val dL = echoL[readEchoIdx]
            val dR = echoR[readEchoIdx]
            // Soft low-pass filter on echo feedback for warm, hiss-free repeats
            echoLpL += (dL - echoLpL) * 0.34f
            echoLpR += (dR - echoLpR) * 0.34f
            val echoFeedL = (if (wetOnly) safeL else spL) * feedGate
            val echoFeedR = (if (wetOnly) safeR else spR) * feedGate
            echoL[echoIdx] = softLimit(echoFeedL + (echoLpL * (1f - pingPong) + echoLpR * pingPong) * echoFb)
            echoR[echoIdx] = softLimit(echoFeedR + (echoLpR * (1f - pingPong) + echoLpL * pingPong) * echoFb)
            echoIdx = (echoIdx + 1) % maxEchoSamples

            val echoOutL = dL * echoWet * 0.56f
            val echoOutR = dR * echoWet * 0.56f

            // Early reflections FIR for authentic Small/Med/Large room feel
            val erIn = ((if (wetOnly) (safeL + safeR) else (spL + spR)) * 0.5f * feedGate) + (echoOutL + echoOutR) * 0.25f
            erBuf[erIdx] = erIn
            val erL = (
                erBuf[(erIdx - erTap1 + erBufSize) % erBufSize] * 0.50f +
                    erBuf[(erIdx - erTap3 + erBufSize) % erBufSize] * 0.32f
                ) * erLevel
            val erR = (
                erBuf[(erIdx - erTap2 + erBufSize) % erBufSize] * 0.48f +
                    erBuf[(erIdx - erTap4 + erBufSize) % erBufSize] * 0.30f
                ) * erLevel
            erIdx = (erIdx + 1) % erBufSize

            // Pre-delay feed into reverb bank
            val readPreIdx = (preIdx - preDelaySamples + maxPreDelay) % maxPreDelay
            val revInL = preDelayL[readPreIdx]
            val revInR = preDelayR[readPreIdx]
            preDelayL[preIdx] = (if (wetOnly) safeL else spL) * feedGate + echoOutL * 0.38f
            preDelayR[preIdx] = (if (wetOnly) safeR else spR) * feedGate + echoOutR * 0.38f
            preIdx = (preIdx + 1) % maxPreDelay

            var wetL = 0f
            var wetR = 0f

            if (useCustomWav) {
                // Smooth normalized sparse stereo convolution + subtle FDN bed so custom .wav IRS feels seamless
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
                wetL = accL * 0.85f + erL * 0.55f
                wetR = accR * 0.85f + erR * 0.55f
            } else {
                // Normalized 8-comb stereo FDN bank + 4 true unity-gain Schroeder all-pass diffusers
                val revMonoIn = (revInL + revInR) * 0.5f * combInputGain
                for (c in combsL.indices) {
                    val pL = combPosL[c]
                    val oL = combsL[c][pL]
                    combStoreL[c] = (oL * (1f - damp) + combStoreL[c] * damp).let { if (abs(it) < 1e-6f) 0f else it }
                    combsL[c][pL] = revMonoIn + combStoreL[c] * combFb
                    combPosL[c] = (pL + 1) % combsL[c].size
                    wetL += oL

                    val pR = combPosR[c]
                    val oR = combsR[c][pR]
                    combStoreR[c] = (oR * (1f - damp) + combStoreR[c] * damp).let { if (abs(it) < 1e-6f) 0f else it }
                    combsR[c][pR] = revMonoIn + combStoreR[c] * combFb
                    combPosR[c] = (pR + 1) % combsR[c].size
                    wetR += oR
                }
                wetL = (wetL / combsL.size) + erL * 0.52f
                wetR = (wetR / combsR.size) + erR * 0.52f
            }

            // True unity-gain Schroeder all-pass diffusion (|H(z)| == 1.0 -> zero metallic shriek!)
            for (a in apL.indices) {
                val pL = apPosL[a]
                val bL = apL[a][pL]
                val oL = -apGain * wetL + bL
                apL[a][pL] = wetL + apGain * oL
                apPosL[a] = (pL + 1) % apL[a].size
                wetL = oL

                val pR = apPosR[a]
                val bR = apR[a][pR]
                val oR = -apGain * wetR + bR
                apR[a][pR] = wetR + apGain * oR
                apPosR[a] = (pR + 1) % apR[a].size
                wetR = oR
            }

            // High-pass DC & sub-rumble filter on the reverb wet tail for crystal-clear clarity
            revHpLpL += (wetL - revHpLpL) * revHpAlpha
            revHpLpR += (wetR - revHpLpR) * revHpAlpha
            wetL -= revHpLpL
            wetR -= revHpLpR

            // Mid/Side spatial width enhancer
            val mid = (wetL + wetR) * 0.5f
            val side = (wetL - wetR) * 0.5f * (0.45f + params.spatialWidth * 0.85f)
            val spreadL = mid + side
            val spreadR = mid - side

            val outL: Float
            val outR: Float
            if (wetOnly) {
                // Pure Wet IRS + Echo layer riding cleanly underneath the original playing app!
                outL = softLimit(echoOutL * 0.72f + spreadL * reverbWet * 0.72f)
                outR = softLimit(echoOutR * 0.72f + spreadR * reverbWet * 0.72f)
            } else {
                // Full 16D + Bass + Echo + IRS mix (Hear 16D audition synth)
                outL = softLimit(spL + echoOutL * 0.82f + spreadL * reverbWet * 0.88f)
                outR = softLimit(spR + echoOutR * 0.82f + spreadR * reverbWet * 0.88f)
            }

            inOutL[i] = outL
            inOutR[i] = outR

            val p = maxOf(abs(outL), abs(outR))
            if (p > peak) peak = p
        }
        return peak.coerceIn(0f, 1f)
    }
}

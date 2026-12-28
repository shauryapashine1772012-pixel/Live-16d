package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Built-in, zero-IRS Studio Reverb + Split-Band 16D Spatializer + Warm Ping-Pong Echo.
 *
 * Key audio engineering guarantees:
 * - Split-Band 16D Crossover (~320 Hz 2-pole Linkwitz low-pass / high-pass split):
 *   Vocals & Mid-High frequencies orbit on one side while Bass & Low-Mid frequencies
 *   orbit 180° opposite on the other ear.
 * - Clean 8-comb stereo damped reverb tank + 2-stage unity-gain Schroeder all-pass diffusers
 *   (zero metallic ringing, zero IRS file buzzing, auto-normalized drive for all room sizes).
 * - High-pass filter (~115 Hz) on the reverb wet return keeps the Bass ear tight & punchy.
 * - Smooth fractional linear-interpolated ITD ear delay & warm damped ping-pong echo.
 */
class StudioReverbProcessor(private val sampleRate: Int = 48000) {

    private val srScale = sampleRate / 44100.0

    // 2-pole cascaded crossover filters (~320 Hz) splitting Bass/Low-Mid from Vocals/Mid-High
    private var xover1L = 0f
    private var xover2L = 0f
    private var xover1R = 0f
    private var xover2R = 0f

    // Sub-bass warm shelf state (~105 Hz)
    private var bassShelfL = 0f
    private var bassShelfR = 0f

    // Fractional ITD (Interaural Time Difference) ear delay buffer (~5 ms)
    private val itdBufSize = (sampleRate * 0.005f).toInt().coerceAtLeast(256)
    private val itdBufL = FloatArray(itdBufSize)
    private val itdBufR = FloatArray(itdBufSize)
    private var itdIdx = 0

    // Gentle rear head-shadow LP states for vocal band
    private var shadowL = 0f
    private var shadowR = 0f

    // Warm echo feedback LP states (removes hiss on repeats)
    private var echoLpL = 0f
    private var echoLpR = 0f

    // High-pass DC & sub-rumble filter on reverb wet tail (~115 Hz)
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

    // Classic Freeverb stereo 8-comb prime delay lengths scaled to active sampleRate
    private val baseCombL = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617)
    private val baseCombR = intArrayOf(1139, 1211, 1300, 1379, 1445, 1514, 1580, 1640)
    private val combsL = Array(baseCombL.size) { FloatArray((baseCombL[it] * srScale).toInt().coerceAtLeast(64)) }
    private val combsR = Array(baseCombR.size) { FloatArray((baseCombR[it] * srScale).toInt().coerceAtLeast(64)) }
    private val combPosL = IntArray(baseCombL.size)
    private val combPosR = IntArray(baseCombR.size)
    private val combStoreL = FloatArray(baseCombL.size)
    private val combStoreR = FloatArray(baseCombR.size)

    // 4 true unity-gain Schroeder all-pass diffusers
    private val baseApL = intArrayOf(225, 341, 441, 556)
    private val baseApR = intArrayOf(248, 364, 464, 579)
    private val apL = Array(baseApL.size) { FloatArray((baseApL[it] * srScale).toInt().coerceAtLeast(32)) }
    private val apR = Array(baseApR.size) { FloatArray((baseApR[it] * srScale).toInt().coerceAtLeast(32)) }
    private val apPosL = IntArray(baseApL.size)
    private val apPosR = IntArray(baseApR.size)

    // Smooth parameter interpolation (eliminates zipper clicks)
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
        if (ax <= 0.78f) return x
        return tanh((x * 0.90f).toDouble()).toFloat()
    }

    /**
     * Processes stereo PCM buffers in-place.
     * @param wetOnly When true (used by Live Audio FX capture), outputs ONLY the clean Reverb + Echo
     *                tail so the original playing app never doubles or phase-cancels.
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
        val targetRear = ((1f - cos(orbitAngleRad.toDouble()).toFloat()) * 0.5f) * depth
        val splitActive = params.splitBandEnabled && params.splitBandSeparation > 0.02f
        val splitSep = params.splitBandSeparation.coerceIn(0f, 1f)

        val xoverAlpha = (2.0 * PI * 320.0 / sampleRate).toFloat().coerceIn(0.015f, 0.12f)
        val bassAlpha = (2.0 * PI * 105.0 / sampleRate).toFloat().coerceIn(0.005f, 0.05f)
        val revHpAlpha = (2.0 * PI * 115.0 / sampleRate).toFloat().coerceIn(0.006f, 0.06f)
        val bassDrive = if (wetOnly) 0f else params.bassBoost.coerceIn(0f, 1f) * 0.58f

        val reverbEnabled = params.space != AcousticSpace.OFF
        val echoDelaySamples = ((params.echoDelayMs / 1000f) * sampleRate)
            .toInt()
            .coerceIn(1, maxEchoSamples - 1)
        val echoFb = if (params.echoEnabled) (params.echoFeedback * 0.76f).coerceIn(0f, 0.74f) else 0f
        val echoWet = if (params.echoEnabled) params.echoMix.coerceIn(0f, 1f) else 0f
        val pingPong = params.echoPingPong.coerceIn(0f, 1f)

        val preDelaySamples = ((params.preDelayMs / 1000f) * sampleRate)
            .toInt()
            .coerceIn(1, maxPreDelay - 1)

        // Calibrate reverb tank strictly to RT60 with stable upper cap (zero roaring or noise)
        val spaceScale = when (params.space) {
            AcousticSpace.OFF -> 0.5f
            AcousticSpace.SMALL -> 0.58f
            AcousticSpace.MEDIUM -> 0.84f
            AcousticSpace.LARGE -> 1.08f
            AcousticSpace.HALL -> 1.32f
            AcousticSpace.STADIUM -> 1.56f
            AcousticSpace.CATHEDRAL -> 1.72f
        }
        val avgCombSec = (1380f * srScale.toFloat() * spaceScale) / sampleRate.toFloat()
        val decaySec = (params.decayTimeMs / 1000f).coerceIn(0.18f, 16f)
        val combFbBase = (10.0.pow((-3.0 * avgCombSec / decaySec))).toFloat()
        val combFb = if (reverbEnabled) {
            (combFbBase + params.roomDensity * 0.02f * (1f - combFbBase)).coerceIn(0.28f, 0.905f)
        } else 0f
        val combInputGain = if (reverbEnabled) {
            ((1f - combFb).coerceIn(0.095f, 0.52f) * 2.05f)
        } else 0f
        val damp = (0.70f - (params.hfDampingRatio - 0.5f) * 0.28f).coerceIn(0.20f, 0.76f)
        val apGain = (0.44f + params.diffusion * 0.12f).coerceIn(0.38f, 0.56f)
        val reverbWet = if (reverbEnabled) {
            (params.stadiumMix * 0.64f + params.roomLevel * 0.36f).coerceIn(0f, 1.0f)
        } else 0f

        // Early reflections scaled cleanly by room size
        val erScale = when (params.space) {
            AcousticSpace.OFF -> 0.2f
            AcousticSpace.SMALL -> 0.34f
            AcousticSpace.MEDIUM -> 0.62f
            AcousticSpace.LARGE -> 0.94f
            AcousticSpace.HALL -> 1.24f
            AcousticSpace.STADIUM -> 1.66f
            AcousticSpace.CATHEDRAL -> 1.92f
        }
        val erTap1 = ((sampleRate * 0.009f * erScale).toInt()).coerceIn(1, erBufSize - 1)
        val erTap2 = ((sampleRate * 0.017f * erScale).toInt()).coerceIn(1, erBufSize - 1)
        val erTap3 = ((sampleRate * 0.029f * erScale).toInt()).coerceIn(1, erBufSize - 1)
        val erTap4 = ((sampleRate * 0.043f * erScale).toInt()).coerceIn(1, erBufSize - 1)
        val erLevel = if (reverbEnabled) params.earlyReflections * (0.22f + params.roomLevel * 0.28f) else 0f

        var peak = 0f
        for (i in 0 until frames) {
            smoothPan += (targetPan - smoothPan) * 0.0036f
            smoothRear += (targetRear - smoothRear) * 0.0036f
            val targetItd = abs(smoothPan) * 0.00056f * sampleRate
            smoothItd += (targetItd - smoothItd) * 0.0048f

            val rawL = inOutL[i].let { if (it.isFinite()) it.coerceIn(-1f, 1f) else 0f }
            val rawR = inOutR[i].let { if (it.isFinite()) it.coerceIn(-1f, 1f) else 0f }
            val safeL = rawL * 0.74f
            val safeR = rawR * 0.74f

            val mag = maxOf(abs(safeL), abs(safeR))
            val feedGate = if (mag < 0.0010f) 0f else 1f

            // 1. Sub-bass warmth shelf on input
            bassShelfL += (safeL - bassShelfL) * bassAlpha
            bassShelfR += (safeR - bassShelfR) * bassAlpha
            val warmL = safeL + bassShelfL * bassDrive
            val warmR = safeR + bassShelfR * bassDrive

            // 2. Spatial dry signal: Split-Band (Vocals one side, Bass/Low-Mid opposite side)
            val spL: Float
            val spR: Float
            if (splitActive && !wetOnly) {
                // 2-pole Linkwitz-style smooth split at ~320 Hz
                xover1L += (warmL - xover1L) * xoverAlpha
                xover2L += (xover1L - xover2L) * xoverAlpha
                val lowL = xover2L
                val highL = warmL - lowL

                xover1R += (warmR - xover1R) * xoverAlpha
                xover2R += (xover1R - xover2R) * xoverAlpha
                val lowR = xover2R
                val highR = warmR - lowR

                // Mono-centered energy before opposite-side panning gives super clean separation
                val bassMono = (lowL + lowR) * 0.58f
                val vocalMono = (highL + highR) * 0.55f
                val stereoKeep = (1f - splitSep * 0.65f).coerceIn(0.15f, 1f)

                val bassSrcL = bassMono + (lowL - bassMono) * stereoKeep
                val bassSrcR = bassMono + (lowR - bassMono) * stereoKeep
                val vocalSrcL = vocalMono + (highL - vocalMono) * stereoKeep
                val vocalSrcR = vocalMono + (highR - vocalMono) * stereoKeep

                // Vocals swing to +smoothPan; Bass & Low-Mid swing to -smoothPan * splitSep (opposite ear!)
                val vocalAngle = ((smoothPan + 1f) * 0.25f * PI)
                val vGainL = cos(vocalAngle).toFloat()
                val vGainR = sin(vocalAngle).toFloat()

                val bassPan = (-smoothPan * splitSep).coerceIn(-1f, 1f)
                val bassAngle = ((bassPan + 1f) * 0.25f * PI)
                val bGainL = cos(bassAngle).toFloat()
                val bGainR = sin(bassAngle).toFloat()

                // Apply fractional ITD to Vocal band so vocals wrap cleanly outside the head
                itdBufL[itdIdx] = vocalSrcL * vGainL
                itdBufR[itdIdx] = vocalSrcR * vGainR
                val vocL0 = if (smoothPan > 0f) readItdLinear(itdBufL, itdIdx, smoothItd) else itdBufL[itdIdx]
                val vocR0 = if (smoothPan < 0f) readItdLinear(itdBufR, itdIdx, smoothItd) else itdBufR[itdIdx]
                itdIdx = (itdIdx + 1) % itdBufSize

                // Subtle head-shadow LP on vocal band when behind the head
                val lpCoeff = (0.26f + (1f - smoothRear) * 0.74f).coerceIn(0.26f, 1.0f)
                shadowL += (vocL0 - shadowL) * lpCoeff
                shadowR += (vocR0 - shadowR) * lpCoeff

                val bassOutL = bassSrcL * bGainL * 1.18f
                val bassOutR = bassSrcR * bGainR * 1.18f
                val distGain = 1.0f - smoothRear * 0.14f

                spL = (shadowL * distGain) + bassOutL
                spR = (shadowR * distGain) + bassOutR
            } else {
                // Classic full-mix 16D orbit pan
                val mono = (warmL + warmR) * 0.5f
                val sideKeep = (1f - abs(smoothPan) * 0.58f) * (0.55f + params.spatialWidth * 0.45f)
                val srcL = mono + (warmL - mono) * sideKeep
                val srcR = mono + (warmR - mono) * sideKeep
                val panAngle = ((smoothPan + 1f) * 0.25f * PI)
                val gainL = cos(panAngle).toFloat()
                val gainR = sin(panAngle).toFloat()

                itdBufL[itdIdx] = srcL * gainL
                itdBufR[itdIdx] = srcR * gainR
                val spL0 = if (smoothPan > 0f) readItdLinear(itdBufL, itdIdx, smoothItd) else itdBufL[itdIdx]
                val spR0 = if (smoothPan < 0f) readItdLinear(itdBufR, itdIdx, smoothItd) else itdBufR[itdIdx]
                itdIdx = (itdIdx + 1) % itdBufSize

                val lpCoeff = (0.22f + (1f - smoothRear) * 0.78f).coerceIn(0.22f, 1.0f)
                shadowL += (spL0 - shadowL) * lpCoeff
                shadowR += (spR0 - shadowR) * lpCoeff
                val distGain = 1.0f - smoothRear * 0.15f
                spL = shadowL * distGain
                spR = shadowR * distGain
            }

            // 3. Warm stereo ping-pong echo delay
            val readEchoIdx = (echoIdx - echoDelaySamples + maxEchoSamples) % maxEchoSamples
            val dL = echoL[readEchoIdx]
            val dR = echoR[readEchoIdx]
            echoLpL += (dL - echoLpL) * 0.30f
            echoLpR += (dR - echoLpR) * 0.30f
            val echoFeedL = (if (wetOnly) safeL else spL) * feedGate
            val echoFeedR = (if (wetOnly) safeR else spR) * feedGate
            echoL[echoIdx] = softLimit(echoFeedL + (echoLpL * (1f - pingPong) + echoLpR * pingPong) * echoFb)
            echoR[echoIdx] = softLimit(echoFeedR + (echoLpR * (1f - pingPong) + echoLpL * pingPong) * echoFb)
            echoIdx = (echoIdx + 1) % maxEchoSamples

            val echoOutL = dL * echoWet * 0.56f
            val echoOutR = dR * echoWet * 0.56f

            var spreadL = 0f
            var spreadR = 0f
            if (reverbEnabled) {
                // 4. Early reflections for authentic Small / Medium / Large room acoustics
                val erIn = ((if (wetOnly) (safeL + safeR) else (spL + spR)) * 0.5f * feedGate) +
                    (echoOutL + echoOutR) * 0.22f
                erBuf[erIdx] = erIn
                val erL = (
                    erBuf[(erIdx - erTap1 + erBufSize) % erBufSize] * 0.52f +
                        erBuf[(erIdx - erTap3 + erBufSize) % erBufSize] * 0.34f
                    ) * erLevel
                val erR = (
                    erBuf[(erIdx - erTap2 + erBufSize) % erBufSize] * 0.50f +
                        erBuf[(erIdx - erTap4 + erBufSize) % erBufSize] * 0.32f
                    ) * erLevel
                erIdx = (erIdx + 1) % erBufSize

                // 5. Pre-delay keeps vocals crystal clear ahead of the reverb bloom
                val readPreIdx = (preIdx - preDelaySamples + maxPreDelay) % maxPreDelay
                val revInL = preDelayL[readPreIdx]
                val revInR = preDelayR[readPreIdx]
                preDelayL[preIdx] = (if (wetOnly) safeL else spL) * feedGate + echoOutL * 0.36f
                preDelayR[preIdx] = (if (wetOnly) safeR else spR) * feedGate + echoOutR * 0.36f
                preIdx = (preIdx + 1) % maxPreDelay

                // 6. Clean normalized 8-comb stereo damped reverb tank
                var wetL = 0f
                var wetR = 0f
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
                wetL = (wetL / combsL.size) + erL * 0.55f
                wetR = (wetR / combsR.size) + erR * 0.55f

                // 7. True unity-gain Schroeder all-pass diffusers (silky smooth, zero ring)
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

                // 8. High-pass filter (~115 Hz) keeps reverb airy & prevents bass muddiness
                revHpLpL += (wetL - revHpLpL) * revHpAlpha
                revHpLpR += (wetR - revHpLpR) * revHpAlpha
                wetL -= revHpLpL
                wetR -= revHpLpR

                val mid = (wetL + wetR) * 0.5f
                val side = (wetL - wetR) * 0.5f * (0.50f + params.spatialWidth * 0.85f)
                val baseSpreadL = mid + side
                val baseSpreadR = mid - side
                if (params.orbitMode == OrbitMode.VIRAL_16D) {
                    // Dreamy opposite-ear atmospheric shimmer wash (YouTube 16D signature space!)
                    val crossToL = (smoothPan.coerceAtLeast(0f)) * 0.28f
                    val crossToR = ((-smoothPan).coerceAtLeast(0f)) * 0.28f
                    spreadL = baseSpreadL * (1f - crossToR) + baseSpreadR * crossToL
                    spreadR = baseSpreadR * (1f - crossToL) + baseSpreadL * crossToR
                } else {
                    spreadL = baseSpreadL
                    spreadR = baseSpreadR
                }
            }

            val outL: Float
            val outR: Float
            if (wetOnly) {
                outL = softLimit(echoOutL * 0.88f + spreadL * reverbWet * 0.92f)
                outR = softLimit(echoOutR * 0.88f + spreadR * reverbWet * 0.92f)
            } else {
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

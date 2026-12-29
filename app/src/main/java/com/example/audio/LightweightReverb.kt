package com.example.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin

/**
 * Lightweight stereo algorithmic reverb with pre-delay, low-cut HP, 4 parallel
 * damped comb filters per channel, 2 all-pass diffusers, gentle tail chorus modulation,
 * stereo width spread, and strict Anti-Double Wet-Only Mode for Live Apps capture.
 */
class LightweightReverb(private val sampleRate: Int = 48_000) {

    private class CombFilter(size: Int) {
        private val buffer = FloatArray(size)
        private var idx = 0
        private var filterStore = 0.0

        fun process(input: Double, feedback: Double, damp: Double): Double {
            val out = buffer[idx].toDouble()
            val safeOut = if (out.isFinite()) out else 0.0
            filterStore = safeOut * (1.0 - damp) + filterStore * damp
            if (!filterStore.isFinite()) filterStore = 0.0
            val next = (input + filterStore * feedback).coerceIn(-2.0, 2.0)
            buffer[idx] = next.toFloat()
            idx++
            if (idx >= buffer.size) idx = 0
            return safeOut
        }

        fun reset() {
            buffer.fill(0f)
            idx = 0
            filterStore = 0.0
        }
    }

    private class AllPassFilter(size: Int) {
        private val buffer = FloatArray(size)
        private var idx = 0

        fun process(input: Double, coeff: Double): Double {
            val rawBuf = buffer[idx].toDouble()
            val bufOut = if (rawBuf.isFinite()) rawBuf else 0.0
            val out = (-coeff * input + bufOut).coerceIn(-2.0, 2.0)
            buffer[idx] = (input + coeff * out).coerceIn(-2.0, 2.0).toFloat()
            idx++
            if (idx >= buffer.size) idx = 0
            return out
        }

        fun reset() {
            buffer.fill(0f)
            idx = 0
        }
    }

    private val srScale = sampleRate / 44_100.0
    private val combL = arrayOf(
        CombFilter((1116 * srScale).toInt().coerceAtLeast(128)),
        CombFilter((1277 * srScale).toInt().coerceAtLeast(128)),
        CombFilter((1422 * srScale).toInt().coerceAtLeast(128)),
        CombFilter((1617 * srScale).toInt().coerceAtLeast(128))
    )
    private val combR = arrayOf(
        CombFilter((1139 * srScale).toInt().coerceAtLeast(128)),
        CombFilter((1300 * srScale).toInt().coerceAtLeast(128)),
        CombFilter((1445 * srScale).toInt().coerceAtLeast(128)),
        CombFilter((1640 * srScale).toInt().coerceAtLeast(128))
    )
    private val allPassL = arrayOf(
        AllPassFilter((556 * srScale).toInt().coerceAtLeast(64)),
        AllPassFilter((225 * srScale).toInt().coerceAtLeast(32))
    )
    private val allPassR = arrayOf(
        AllPassFilter((579 * srScale).toInt().coerceAtLeast(64)),
        AllPassFilter((248 * srScale).toInt().coerceAtLeast(32))
    )

    private val maxPreDelay = (sampleRate * 0.068).toInt().coerceAtLeast(512)
    private val preDelayBufL = FloatArray(maxPreDelay)
    private val preDelayBufR = FloatArray(maxPreDelay)
    private var preWriteIdx = 0

    private val modBufSize = (sampleRate * 0.018).toInt().coerceAtLeast(256)
    private val modBufL = FloatArray(modBufSize)
    private val modBufR = FloatArray(modBufSize)
    private var modWriteIdx = 0
    private var modPhase = 0.0
    private val modPhaseInc = (2.0 * PI * 0.58) / sampleRate

    private var hpX1L = 0.0
    private var hpY1L = 0.0
    private var hpX1R = 0.0
    private var hpY1R = 0.0
    private var hpCoeff = exp((-2.0 * PI * 160.0) / sampleRate)

    private var smoothWet = 0.0
    private var smoothFeedback = 0.68
    private var smoothDamp = 0.35
    private var smoothWidth = 0.92
    private var smoothDiffusion = 0.52
    private var smoothModDepth = 0.22
    private val smoothCoeff = 1.0 - exp(-1.0 / (sampleRate * 0.025))

    @Volatile private var targetWet = 0.0
    @Volatile private var targetFeedback = 0.68
    @Volatile private var targetDamp = 0.35
    @Volatile private var targetWidth = 0.92
    @Volatile private var targetDiffusion = 0.52
    @Volatile private var targetModDepth = 0.22
    @Volatile private var targetLowCutHz = 160.0
    @Volatile private var preDelaySamples = (sampleRate * 0.024).toInt().coerceIn(1, maxPreDelay - 2)
    @Volatile private var wetOnlyMode = false

    private var ctrlCounter = 0
    private var buffersDirty = false

    fun setWetOnlyMode(enabled: Boolean) {
        wetOnlyMode = enabled
    }

    fun updateParams(params: ReverbParams) {
        if (!params.enabled || params.mix <= 0.001f) {
            targetWet = 0.0
            return
        }
        targetWet = params.mix.toDouble().coerceIn(0.0, 0.85)
        targetFeedback = 0.44 + params.roomSize.toDouble().coerceIn(0.0, 1.0) * 0.36
        targetDamp = 0.76 - params.tone.toDouble().coerceIn(0.0, 1.0) * 0.56
        targetWidth = params.stereoWidth.toDouble().coerceIn(0.0, 1.0)
        targetDiffusion = 0.22 + params.diffusion.toDouble().coerceIn(0.0, 1.0) * 0.48
        targetModDepth = params.modulation.toDouble().coerceIn(0.0, 1.0)
        targetLowCutHz = params.lowCutHz.toDouble().coerceIn(60.0, 340.0)
        preDelaySamples = (sampleRate * (params.preDelayMs.toDouble().coerceIn(0.0, 48.0) / 1000.0))
            .toInt()
            .coerceIn(1, maxPreDelay - 2)
    }

    private fun clearBuffers() {
        combL.forEach { it.reset() }
        combR.forEach { it.reset() }
        allPassL.forEach { it.reset() }
        allPassR.forEach { it.reset() }
        preDelayBufL.fill(0f)
        preDelayBufR.fill(0f)
        modBufL.fill(0f)
        modBufR.fill(0f)
        preWriteIdx = 0
        modWriteIdx = 0
        hpX1L = 0.0
        hpY1L = 0.0
        hpX1R = 0.0
        hpY1R = 0.0
        buffersDirty = false
    }

    fun reset() {
        clearBuffers()
        smoothWet = 0.0
        smoothFeedback = targetFeedback
        smoothDamp = targetDamp
        smoothWidth = targetWidth
        smoothDiffusion = targetDiffusion
        smoothModDepth = targetModDepth
        modPhase = 0.0
        ctrlCounter = 0
    }

    fun processStereo(inL: Double, inR: Double, outPair: DoubleArray) {
        smoothWet += (targetWet - smoothWet) * smoothCoeff
        smoothFeedback += (targetFeedback - smoothFeedback) * smoothCoeff
        smoothDamp += (targetDamp - smoothDamp) * smoothCoeff
        smoothWidth += (targetWidth - smoothWidth) * smoothCoeff
        smoothDiffusion += (targetDiffusion - smoothDiffusion) * smoothCoeff
        smoothModDepth += (targetModDepth - smoothModDepth) * smoothCoeff

        if (smoothWet < 0.0005 && targetWet < 0.0005) {
            if (buffersDirty) clearBuffers()
            if (wetOnlyMode) {
                outPair[0] = 0.0
                outPair[1] = 0.0
            } else {
                outPair[0] = inL
                outPair[1] = inR
            }
            return
        }
        buffersDirty = true

        if (ctrlCounter <= 0) {
            ctrlCounter = 64
            hpCoeff = exp((-2.0 * PI * targetLowCutHz) / sampleRate)
        }
        ctrlCounter--

        val hpL = hpCoeff * (hpY1L + inL - hpX1L)
        hpX1L = inL
        hpY1L = hpL

        val hpR = hpCoeff * (hpY1R + inR - hpX1R)
        hpX1R = inR
        hpY1R = hpR

        val sendL = (hpL * 0.78 + hpR * 0.22) * 0.52
        val sendR = (hpR * 0.78 + hpL * 0.22) * 0.52

        preDelayBufL[preWriteIdx] = sendL.toFloat()
        preDelayBufR[preWriteIdx] = sendR.toFloat()

        var readIdx = preWriteIdx - preDelaySamples
        if (readIdx < 0) readIdx += maxPreDelay
        val delayedL = preDelayBufL[readIdx].toDouble()
        val delayedR = preDelayBufR[readIdx].toDouble()

        preWriteIdx++
        if (preWriteIdx >= maxPreDelay) preWriteIdx = 0

        var wetL = 0.0
        var wetR = 0.0
        for (i in 0 until 4) {
            wetL += combL[i].process(delayedL, smoothFeedback, smoothDamp)
            wetR += combR[i].process(delayedR, smoothFeedback, smoothDamp)
        }
        wetL *= 0.25
        wetR *= 0.25

        wetL = allPassL[1].process(allPassL[0].process(wetL, smoothDiffusion), smoothDiffusion)
        wetR = allPassR[1].process(allPassR[0].process(wetR, smoothDiffusion), smoothDiffusion)

        modBufL[modWriteIdx] = wetL.toFloat()
        modBufR[modWriteIdx] = wetR.toFloat()
        modPhase += modPhaseInc
        if (modPhase >= 2.0 * PI) modPhase -= 2.0 * PI

        val depthSamples = smoothModDepth * (sampleRate * 0.0009)
        if (depthSamples > 0.25) {
            val lfo = sin(modPhase)
            val baseTap = sampleRate * 0.0018
            val delayL = (baseTap + lfo * depthSamples).coerceIn(2.0, (modBufSize - 4).toDouble())
            val delayR = (baseTap - lfo * depthSamples).coerceIn(2.0, (modBufSize - 4).toDouble())
            wetL = readLinear(modBufL, modWriteIdx, delayL)
            wetR = readLinear(modBufR, modWriteIdx, delayR)
        }
        modWriteIdx++
        if (modWriteIdx >= modBufSize) modWriteIdx = 0

        val midW = (wetL + wetR) * 0.5
        val sideW = (wetL - wetR) * 0.5 * (0.2 + smoothWidth * 1.0)
        val spreadL = midW + sideW
        val spreadR = midW - sideW

        if (wetOnlyMode) {
            val wetGain = smoothWet * 0.90
            outPair[0] = spreadL * wetGain
            outPair[1] = spreadR * wetGain
        } else {
            val dryGain = 1.0 - smoothWet * 0.24
            val wetGain = smoothWet * 0.78
            outPair[0] = inL * dryGain + spreadL * wetGain
            outPair[1] = inR * dryGain + spreadR * wetGain
        }
    }

    private fun readLinear(buf: FloatArray, writePos: Int, delaySamples: Double): Double {
        val intD = floor(delaySamples).toInt()
        val frac = delaySamples - intD
        var i0 = writePos - intD
        while (i0 < 0) i0 += buf.size
        var i1 = i0 - 1
        if (i1 < 0) i1 += buf.size
        val y0 = buf[i0].toDouble()
        val y1 = buf[i1].toDouble()
        return y0 + (y1 - y0) * frac
    }
}

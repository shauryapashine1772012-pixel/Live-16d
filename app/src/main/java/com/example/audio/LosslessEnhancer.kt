package com.example.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Lossless HD clarity enhancer: sub-rumble HP cleanup, de-mud cut (~285 Hz),
 * vocal presence lift (~2.95 kHz), tight bass shelf (~88 Hz), air brilliance
 * shelf (~10.8 kHz), gentle harmonic exciter (~6.2 kHz), and mid/side stereo detail.
 */
class LosslessEnhancer(private val sampleRate: Int = 48_000) {

    private class Biquad {
        private var b0 = 1.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var a1 = 0.0
        private var a2 = 0.0
        private var z1 = 0.0
        private var z2 = 0.0

        fun setPeaking(freqHz: Double, q: Double, gainDb: Double, sr: Double) {
            val a = 10.0.pow(gainDb / 40.0)
            val clampedFreq = freqHz.coerceIn(40.0, sr * 0.45)
            val omega = (2.0 * PI * clampedFreq) / sr
            val sinW = sin(omega)
            val cosW = cos(omega)
            val alpha = sinW / (2.0 * q.coerceAtLeast(0.1))
            val norm = 1.0 / (1.0 + alpha / a)
            b0 = (1.0 + alpha * a) * norm
            b1 = (-2.0 * cosW) * norm
            b2 = (1.0 - alpha * a) * norm
            a1 = (-2.0 * cosW) * norm
            a2 = (1.0 - alpha / a) * norm
        }

        fun setLowShelf(freqHz: Double, q: Double, gainDb: Double, sr: Double) {
            val a = 10.0.pow(gainDb / 40.0)
            val clampedFreq = freqHz.coerceIn(30.0, sr * 0.45)
            val omega = (2.0 * PI * clampedFreq) / sr
            val sinW = sin(omega)
            val cosW = cos(omega)
            val alpha = sinW / (2.0 * q.coerceAtLeast(0.1))
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha
            val inv = 1.0 / a0
            b0 = (a * ((a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha)) * inv
            b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cosW)) * inv
            b2 = (a * ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha)) * inv
            a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cosW)) * inv
            a2 = ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha) * inv
        }

        fun setHighShelf(freqHz: Double, q: Double, gainDb: Double, sr: Double) {
            val a = 10.0.pow(gainDb / 40.0)
            val clampedFreq = freqHz.coerceIn(400.0, sr * 0.45)
            val omega = (2.0 * PI * clampedFreq) / sr
            val sinW = sin(omega)
            val cosW = cos(omega)
            val alpha = sinW / (2.0 * q.coerceAtLeast(0.1))
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha
            val inv = 1.0 / a0
            b0 = (a * ((a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha)) * inv
            b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cosW)) * inv
            b2 = (a * ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha)) * inv
            a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cosW)) * inv
            a2 = ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha) * inv
        }

        fun process(x: Double): Double {
            val y = b0 * x + z1
            val nz1 = b1 * x - a1 * y + z2
            val nz2 = b2 * x - a2 * y
            z1 = if (nz1.isFinite()) nz1 else 0.0
            z2 = if (nz2.isFinite()) nz2 else 0.0
            return if (y.isFinite()) y else 0.0
        }

        fun reset() {
            z1 = 0.0
            z2 = 0.0
        }
    }

    @Volatile private var targetEnabled = 0.0
    @Volatile private var targetClarity = 0.60
    @Volatile private var targetAir = 0.55
    @Volatile private var targetBass = 0.50
    @Volatile private var targetWidth = 0.45

    private var smoothEnabled = 0.0
    private var smoothWidth = 0.45
    private val fadeCoeff = 1.0 - exp(-1.0 / (sampleRate * 0.025))

    private var subHpX1L = 0.0
    private var subHpY1L = 0.0
    private var subHpX1R = 0.0
    private var subHpY1R = 0.0
    private val subHpCoeff = exp((-2.0 * PI * 28.0) / sampleRate)

    private val deMudL = Biquad()
    private val deMudR = Biquad()
    private val presenceL = Biquad()
    private val presenceR = Biquad()
    private val bassShelfL = Biquad()
    private val bassShelfR = Biquad()
    private val airShelfL = Biquad()
    private val airShelfR = Biquad()

    private var excLpL = 0.0
    private var excLpR = 0.0
    private val excLpCoeff = 1.0 - exp((-2.0 * PI * 6200.0) / sampleRate)
    private var ctrlCounter = 0

    fun updateParams(params: LosslessParams) {
        targetEnabled = if (params.enabled) 1.0 else 0.0
        targetClarity = params.clarity.toDouble().coerceIn(0.0, 1.0)
        targetAir = params.airSparkle.toDouble().coerceIn(0.0, 1.0)
        targetBass = params.bassTightness.toDouble().coerceIn(0.0, 1.0)
        targetWidth = params.wideDetail.toDouble().coerceIn(0.0, 1.0)
    }

    fun reset() {
        subHpX1L = 0.0
        subHpY1L = 0.0
        subHpX1R = 0.0
        subHpY1R = 0.0
        excLpL = 0.0
        excLpR = 0.0
        deMudL.reset()
        deMudR.reset()
        presenceL.reset()
        presenceR.reset()
        bassShelfL.reset()
        bassShelfR.reset()
        airShelfL.reset()
        airShelfR.reset()
        smoothEnabled = 0.0
        ctrlCounter = 0
    }

    fun processStereo(inL: Double, inR: Double, outPair: DoubleArray) {
        smoothEnabled += (targetEnabled - smoothEnabled) * fadeCoeff
        smoothWidth += (targetWidth - smoothWidth) * fadeCoeff

        if (smoothEnabled < 0.0005 && targetEnabled < 0.0005) {
            outPair[0] = inL
            outPair[1] = inR
            return
        }

        if (ctrlCounter <= 0) {
            ctrlCounter = 64
            val sr = sampleRate.toDouble()
            val deMudDb = -(0.2 + targetClarity * 2.4)
            deMudL.setPeaking(285.0, 1.15, deMudDb, sr)
            deMudR.setPeaking(285.0, 1.15, deMudDb, sr)

            val presDb = 0.3 + targetClarity * 2.9
            presenceL.setPeaking(2950.0, 0.95, presDb, sr)
            presenceR.setPeaking(2950.0, 0.95, presDb, sr)

            val bassDb = 0.2 + targetBass * 3.2
            bassShelfL.setLowShelf(88.0, 0.72, bassDb, sr)
            bassShelfR.setLowShelf(88.0, 0.72, bassDb, sr)

            val airDb = 0.2 + targetAir * 3.6
            airShelfL.setHighShelf(10800.0, 0.70, airDb, sr)
            airShelfR.setHighShelf(10800.0, 0.70, airDb, sr)
        }
        ctrlCounter--

        val cleanL = subHpCoeff * (subHpY1L + inL - subHpX1L)
        subHpX1L = inL
        subHpY1L = if (cleanL.isFinite()) cleanL else 0.0

        val cleanR = subHpCoeff * (subHpY1R + inR - subHpX1R)
        subHpX1R = inR
        subHpY1R = if (cleanR.isFinite()) cleanR else 0.0

        var procL = airShelfL.process(presenceL.process(deMudL.process(bassShelfL.process(subHpY1L))))
        var procR = airShelfR.process(presenceR.process(deMudR.process(bassShelfR.process(subHpY1R))))

        val nextExcL = excLpL + excLpCoeff * (procL - excLpL)
        excLpL = if (nextExcL.isFinite()) nextExcL else 0.0
        val nextExcR = excLpR + excLpCoeff * (procR - excLpR)
        excLpR = if (nextExcR.isFinite()) nextExcR else 0.0
        val hiL = procL - excLpL
        val hiR = procR - excLpR
        val excAmt = targetAir * 0.14
        if (excAmt > 0.002) {
            procL += (tanh(hiL * 2.2) - hiL * 0.8) * excAmt
            procR += (tanh(hiR * 2.2) - hiR * 0.8) * excAmt
        }

        val mid = (procL + procR) * 0.5
        val side = (procL - procR) * 0.5 * (1.0 + smoothWidth * 0.34)
        val wetL = (mid + side) * 0.96
        val wetR = (mid - side) * 0.96

        outPair[0] = inL * (1.0 - smoothEnabled) + wetL * smoothEnabled
        outPair[1] = inR * (1.0 - smoothEnabled) + wetR * smoothEnabled
    }
}

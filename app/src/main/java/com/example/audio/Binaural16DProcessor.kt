package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Real-time Binaural 16D HRTF processor featuring:
 * - Woodworth spherical-head fractional ITD delay line (4-point Hermite interpolation)
 * - Brown & Duda 1st-order head-shadow ILD filters
 * - Smooth constant-power equal-power panning (cos/sin * sqrt(2))
 * - Per-sample angle glide (28 ms) & 16-sample (3 kHz) HRTF coefficient updates
 * - Tight Haas early reflections (< 13 ms fusion zone, zero slapback echo)
 * - Strict Anti-Double Wet-Only Mode for Android Live Apps capture
 */
class Binaural16DProcessor(private val sampleRate: Int = 48_000) {

    private class HeadShadowFilter {
        private var b0 = 1.0
        private var b1 = 0.0
        private var a1 = 0.0
        private var x1 = 0.0
        private var y1 = 0.0

        fun configure(alpha: Double, headTimeConst: Double, sr: Double) {
            val beta = 2.0 * sr * headTimeConst
            val inv = 1.0 / (1.0 + beta)
            b0 = (1.0 + alpha * beta) * inv
            b1 = (1.0 - alpha * beta) * inv
            a1 = (1.0 - beta) * inv
        }

        fun process(x: Double): Double {
            val y = b0 * x + b1 * x1 - a1 * y1
            x1 = x
            y1 = y
            return y
        }

        fun reset() {
            x1 = 0.0
            y1 = 0.0
        }
    }

    private class OnePoleLP {
        private var a = 0.85
        private var y = 0.0

        fun setCutoff(hz: Double, sr: Double) {
            val clamped = hz.coerceIn(500.0, sr * 0.45)
            a = (1.0 - exp((-2.0 * PI * clamped) / sr)).coerceIn(0.02, 0.995)
        }

        fun process(x: Double): Double {
            y += a * (x - y)
            return y
        }

        fun reset() {
            y = 0.0
        }
    }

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
            val omega = (2.0 * PI * freqHz.coerceIn(40.0, sr * 0.45)) / sr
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

        fun setHighShelf(freqHz: Double, q: Double, gainDb: Double, sr: Double) {
            val a = 10.0.pow(gainDb / 40.0)
            val omega = (2.0 * PI * freqHz.coerceIn(400.0, sr * 0.45)) / sr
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
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }

        fun reset() {
            z1 = 0.0
            z2 = 0.0
        }
    }

    @Volatile private var params = Binaural16DParams()
    @Volatile private var paused = false
    @Volatile private var wetOnlyMode = false

    val lossless = LosslessEnhancer(sampleRate)
    private val losslessOut = DoubleArray(2)
    val reverb = LightweightReverb(sampleRate)
    private val reverbOut = DoubleArray(2)

    private var phaseRad = 0.0
    @Volatile private var latestTelemetry = BinauralTelemetry()

    private var targetAzimuth = 0.0
    private var targetElevation = 0.0
    private var smoothAzimuth = 0.0
    private var smoothElevation = 0.0
    private var smoothWet = 1.0
    private var fadeGain = 0.0

    private val delayCapacity = 256
    private val delayMask = 255
    private val midDelayBuf = FloatArray(delayCapacity)
    private val sideDelayBuf = FloatArray(delayCapacity)
    private val bassDelayBufL = FloatArray(delayCapacity)
    private val bassDelayBufR = FloatArray(delayCapacity)
    private var writeIdx = 0

    private val reflCapacity = nextPow2(max(1024, (sampleRate * 0.045).toInt()))
    private val reflMask = reflCapacity - 1
    private val reflBufL = FloatArray(reflCapacity)
    private val reflBufR = FloatArray(reflCapacity)
    private var reflWriteIdx = 0

    // Tight Haas fusion zone early-reflection taps (< 13 ms, zero slapback echo)
    private val tap1L = (sampleRate * 0.0034).toInt().coerceIn(4, reflCapacity - 4)
    private val tap2L = (sampleRate * 0.0058).toInt().coerceIn(4, reflCapacity - 4)
    private val tap3L = (sampleRate * 0.0087).toInt().coerceIn(4, reflCapacity - 4)
    private val tap4L = (sampleRate * 0.0119).toInt().coerceIn(4, reflCapacity - 4)
    private val tap1R = (sampleRate * 0.0041).toInt().coerceIn(4, reflCapacity - 4)
    private val tap2R = (sampleRate * 0.0067).toInt().coerceIn(4, reflCapacity - 4)
    private val tap3R = (sampleRate * 0.0094).toInt().coerceIn(4, reflCapacity - 4)
    private val tap4R = (sampleRate * 0.0128).toInt().coerceIn(4, reflCapacity - 4)

    private var reflLpL = 0.0
    private var reflLpR = 0.0
    private val reflLpCoeff = (1.0 - exp((-2.0 * PI * 3800.0) / sampleRate)).coerceIn(0.001, 0.999)

    private var bassLpL = 0.0
    private var bassLpR = 0.0
    private val bassLpCoeff = (1.0 - exp((-2.0 * PI * 135.0) / sampleRate)).coerceIn(0.001, 0.999)

    // Dedicated Anti-Double side & airy presence filter states (never shared with full-mode filters)
    private var ambHpX1 = 0.0
    private var ambHpY1 = 0.0
    private var ambMidHpX1 = 0.0
    private var ambMidHpY1 = 0.0
    private val ambHpCoeff = exp((-2.0 * PI * 320.0) / sampleRate)
    private val ambMidHpCoeff = exp((-2.0 * PI * 900.0) / sampleRate)
    private var ambLpL = 0.0
    private var ambLpR = 0.0
    private val ambLpCoeff = (1.0 - exp((-2.0 * PI * 5400.0) / sampleRate)).coerceIn(0.005, 0.95)
    private var smoothAmbPanL = 1.0
    private var smoothAmbPanR = 1.0

    private val shadowL = HeadShadowFilter()
    private val shadowR = HeadShadowFilter()
    private val shadowSideL = HeadShadowFilter()
    private val shadowSideR = HeadShadowFilter()

    private val pinnaFrontBackL = Biquad()
    private val pinnaFrontBackR = Biquad()
    private val pinnaElevL = Biquad()
    private val pinnaElevR = Biquad()

    private val rearLpL = OnePoleLP()
    private val rearLpR = OnePoleLP()

    private var ctrlCounter = 0
    private val baseDelay = 48.0
    private var currentItdSamplesL = baseDelay
    private var currentItdSamplesR = baseDelay
    private var smoothItdL = baseDelay
    private var smoothItdR = baseDelay

    private val headRadiusM = 0.0875
    private val speedOfSound = 343.0
    private val maxItdSec = (headRadiusM / speedOfSound) * (PI / 2.0 + 1.0)
    private val sqrt2 = sqrt(2.0)

    private var meterPeakL = 0f
    private var meterPeakR = 0f
    private var telemetryCounter = 0

    private var nearGainL = 1.0
    private var nearGainR = 1.0
    private var smoothGainL = 1.0
    private var smoothGainR = 1.0
    private var targetPanL = 1.0
    private var targetPanR = 1.0
    private var smoothPanL = 1.0
    private var smoothPanR = 1.0

    // Silky smooth panning time constants
    private val sampleSmoothCoeff = 1.0 - exp(-1.0 / (sampleRate * 0.022))
    private val angleSmoothCoeff = 1.0 - exp(-1.0 / (sampleRate * 0.028))
    private val fadeCoeff = 1.0 - exp(-1.0 / (sampleRate * 0.036))

    private var dcX1L = 0.0
    private var dcY1L = 0.0
    private var dcX1R = 0.0
    private var dcY1R = 0.0
    private val dcCoeff = 1.0 - (2.0 * PI * 12.0) / sampleRate

    fun setWetOnlyMode(enabled: Boolean) {
        if (wetOnlyMode != enabled) {
            wetOnlyMode = enabled
            reverb.setWetOnlyMode(enabled)
        }
    }

    fun updateParams(newParams: Binaural16DParams) {
        params = newParams
    }

    fun updateReverbParams(newReverb: ReverbParams) {
        reverb.updateParams(newReverb)
    }

    fun updateLosslessParams(newLossless: LosslessParams) {
        lossless.updateParams(newLossless)
    }

    fun setPaused(isPaused: Boolean) {
        paused = isPaused
    }

    fun getTelemetry(): BinauralTelemetry = latestTelemetry

    fun resetState() {
        midDelayBuf.fill(0f)
        sideDelayBuf.fill(0f)
        bassDelayBufL.fill(0f)
        bassDelayBufR.fill(0f)
        reflBufL.fill(0f)
        reflBufR.fill(0f)
        writeIdx = 0
        reflWriteIdx = 0
        reflLpL = 0.0
        reflLpR = 0.0
        bassLpL = 0.0
        bassLpR = 0.0
        ambHpX1 = 0.0
        ambHpY1 = 0.0
        ambMidHpX1 = 0.0
        ambMidHpY1 = 0.0
        ambLpL = 0.0
        ambLpR = 0.0
        smoothAmbPanL = 1.0
        smoothAmbPanR = 1.0
        shadowL.reset()
        shadowR.reset()
        shadowSideL.reset()
        shadowSideR.reset()
        pinnaFrontBackL.reset()
        pinnaFrontBackR.reset()
        pinnaElevL.reset()
        pinnaElevR.reset()
        rearLpL.reset()
        rearLpR.reset()
        dcX1L = 0.0
        dcY1L = 0.0
        dcX1R = 0.0
        dcY1R = 0.0
        lossless.reset()
        reverb.reset()
        phaseRad = 0.0
        targetAzimuth = 0.0
        targetElevation = 0.0
        smoothAzimuth = 0.0
        smoothElevation = 0.0
        smoothWet = if (params.enabled) 1.0 else 0.0
        ctrlCounter = 0
        currentItdSamplesL = baseDelay
        currentItdSamplesR = baseDelay
        smoothItdL = baseDelay
        smoothItdR = baseDelay
        nearGainL = 1.0
        nearGainR = 1.0
        smoothGainL = 1.0
        smoothGainR = 1.0
        targetPanL = 1.0
        targetPanR = 1.0
        smoothPanL = 1.0
        smoothPanR = 1.0
        fadeGain = 0.0
        meterPeakL = 0f
        meterPeakR = 0f
        telemetryCounter = 0
    }

    fun processStereoShorts(inBuf: ShortArray, outBuf: ShortArray, frameCount: Int) {
        if (frameCount <= 0) return

        val p = params
        val targetWet = if (p.enabled) 1.0 else 0.0
        val targetFade = if (paused) 0.0 else 1.0
        val depth = p.depth.toDouble().coerceIn(0.0, 1.0)
        val shadowAmount = p.headShadow.toDouble().coerceIn(0.0, 1.0)
        val extMix = p.externalization.toDouble().coerceIn(0.0, 1.0) * 0.16
        val bassAnchor = p.bassWarmth.toDouble().coerceIn(0.0, 1.0)
        val stereoW = p.stereoWidth.toDouble().coerceIn(0.0, 1.0)
        val makeup = p.outputGain.toDouble().coerceIn(0.4, 1.45)
        val dPhase = (2.0 * PI * p.speedHz.toDouble().coerceIn(0.02, 0.55)) / sampleRate
        val wetOnly = wetOnlyMode

        var localPeakL = 0f
        var localPeakR = 0f

        for (i in 0 until frameCount) {
            val sIdx = i * 2
            val rawL = inBuf[sIdx] / 32768.0
            val rawR = inBuf[sIdx + 1] / 32768.0

            lossless.processStereo(rawL, rawR, losslessOut)
            val dryL = losslessOut[0]
            val dryR = losslessOut[1]

            if (!paused) {
                phaseRad += dPhase
                if (phaseRad >= 2.0 * PI) phaseRad -= 2.0 * PI
            }

            smoothWet += (targetWet - smoothWet) * fadeCoeff
            fadeGain += (targetFade - fadeGain) * fadeCoeff

            // Continuous per-sample angle glide for silky smooth panning
            val azDiff = wrapAngleRad(targetAzimuth - smoothAzimuth)
            smoothAzimuth = wrapAngleRad(smoothAzimuth + azDiff * angleSmoothCoeff)
            smoothElevation += (targetElevation - smoothElevation) * angleSmoothCoeff

            if (ctrlCounter <= 0) {
                ctrlCounter = 16 // Faster 3 kHz HRTF coefficient update rate
                computeTrajectory(p, phaseRad)
                updateHrtfCoefficients(smoothAzimuth, smoothElevation, depth, shadowAmount)
            }
            ctrlCounter--

            // Anti-Double Wet-Only Mode for Live Apps:
            // Zero low/vocal dry bleed (Android plays the original app dry voice at 0 ms).
            // Emit pure wet reverb tail + subtle orbiting high-passed stereo side & airy presence
            // so even mono videos/songs get smooth audible 16D motion with zero slapback echo.
            if (wetOnly) {
                val sideDelta = (dryL - dryR) * 0.5
                val hpSide = ambHpCoeff * (ambHpY1 + sideDelta - ambHpX1)
                ambHpX1 = sideDelta
                ambHpY1 = hpSide

                val midMono = (dryL + dryR) * 0.5
                val hpMidAir = ambMidHpCoeff * (ambMidHpY1 + midMono - ambMidHpX1)
                ambMidHpX1 = midMono
                ambMidHpY1 = hpMidAir

                smoothAmbPanL += (targetPanL - smoothAmbPanL) * sampleSmoothCoeff
                smoothAmbPanR += (targetPanR - smoothAmbPanR) * sampleSmoothCoeff

                val sideGain = 0.34 * depth * smoothWet
                val airOrbitGain = 0.14 * depth * smoothWet
                val lossDiffL = dryL - rawL
                val lossDiffR = dryR - rawR

                ambLpL += ambLpCoeff * (hpSide * smoothAmbPanL * sideGain + hpMidAir * smoothAmbPanL * airOrbitGain - ambLpL)
                ambLpR += ambLpCoeff * (-hpSide * smoothAmbPanR * sideGain + hpMidAir * smoothAmbPanR * airOrbitGain - ambLpR)

                reverb.processStereo(dryL, dryR, reverbOut)

                val mixedL = (reverbOut[0] + ambLpL + lossDiffL * 0.85) * makeup * fadeGain
                val mixedR = (reverbOut[1] + ambLpR + lossDiffR * 0.85) * makeup * fadeGain
                val limL = softLimit(mixedL)
                val limR = softLimit(mixedR)

                val absL = abs(limL).toFloat()
                val absR = abs(limR).toFloat()
                if (absL > localPeakL) localPeakL = absL
                if (absR > localPeakR) localPeakR = absR

                outBuf[sIdx] = (limL * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
                outBuf[sIdx + 1] = (limR * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
                continue
            }

            smoothItdL += (currentItdSamplesL - smoothItdL) * sampleSmoothCoeff
            smoothItdR += (currentItdSamplesR - smoothItdR) * sampleSmoothCoeff
            smoothGainL += (nearGainL - smoothGainL) * sampleSmoothCoeff
            smoothGainR += (nearGainR - smoothGainR) * sampleSmoothCoeff
            smoothPanL += (targetPanL - smoothPanL) * sampleSmoothCoeff
            smoothPanR += (targetPanR - smoothPanR) * sampleSmoothCoeff

            bassLpL += bassLpCoeff * (dryL - bassLpL)
            bassLpR += bassLpCoeff * (dryR - bassLpR)
            val highL = dryL - bassLpL
            val highR = dryR - bassLpR

            val midHigh = (highL + highR) * 0.5
            val sideHigh = (highL - highR) * 0.5 * (0.45 + 0.75 * stereoW)

            midDelayBuf[writeIdx] = midHigh.toFloat()
            sideDelayBuf[writeIdx] = sideHigh.toFloat()
            bassDelayBufL[writeIdx] = bassLpL.toFloat()
            bassDelayBufR[writeIdx] = bassLpR.toFloat()

            val midAtL = readHermite(midDelayBuf, writeIdx, smoothItdL)
            val midAtR = readHermite(midDelayBuf, writeIdx, smoothItdR)
            val sideAtL = readHermite(sideDelayBuf, writeIdx, smoothItdL)
            val sideAtR = readHermite(sideDelayBuf, writeIdx, smoothItdR)
            val alignedBassIdx = (writeIdx - 48) and delayMask
            val alignedBassL = bassDelayBufL[alignedBassIdx].toDouble()
            val alignedBassR = bassDelayBufR[alignedBassIdx].toDouble()

            writeIdx = (writeIdx + 1) and delayMask

            // Constant-power equal-power pan law mixed cleanly with head-shadow ILD
            val eqPanL = 0.62 + 0.38 * smoothPanL
            val eqPanR = 0.62 + 0.38 * smoothPanR

            var earL = (shadowL.process(midAtL) * smoothGainL + shadowSideL.process(sideAtL) * 0.88) * eqPanL
            var earR = (shadowR.process(midAtR) * smoothGainR - shadowSideR.process(sideAtR) * 0.88) * eqPanR

            earL = pinnaElevL.process(pinnaFrontBackL.process(earL))
            earR = pinnaElevR.process(pinnaFrontBackR.process(earR))
            earL = rearLpL.process(earL)
            earR = rearLpR.process(earR)

            val bassPanL = 0.76 + 0.24 * smoothPanL
            val bassPanR = 0.76 + 0.24 * smoothPanR
            val bassMixL = alignedBassL * (bassAnchor + (1.0 - bassAnchor) * bassPanL)
            val bassMixR = alignedBassR * (bassAnchor + (1.0 - bassAnchor) * bassPanR)

            var wetL = earL + bassMixL
            var wetR = earR + bassMixR

            if (extMix > 0.001) {
                reflBufL[reflWriteIdx] = (wetL * 0.72 + wetR * 0.28).toFloat()
                reflBufR[reflWriteIdx] = (wetR * 0.72 + wetL * 0.28).toFloat()

                val rawReflL =
                    reflBufR[(reflWriteIdx - tap1L) and reflMask] * 0.42 +
                        reflBufL[(reflWriteIdx - tap2L) and reflMask] * 0.28 +
                        reflBufR[(reflWriteIdx - tap3L) and reflMask] * 0.19 +
                        reflBufL[(reflWriteIdx - tap4L) and reflMask] * 0.11

                val rawReflR =
                    reflBufL[(reflWriteIdx - tap1R) and reflMask] * 0.42 +
                        reflBufR[(reflWriteIdx - tap2R) and reflMask] * 0.28 +
                        reflBufL[(reflWriteIdx - tap3R) and reflMask] * 0.19 +
                        reflBufR[(reflWriteIdx - tap4R) and reflMask] * 0.11

                reflWriteIdx = (reflWriteIdx + 1) and reflMask

                reflLpL += reflLpCoeff * (rawReflL - reflLpL)
                reflLpR += reflLpCoeff * (rawReflR - reflLpR)

                wetL += reflLpL * extMix
                wetR += reflLpR * extMix
            } else {
                reflLpL = 0.0
                reflLpR = 0.0
            }

            val cleanL = wetL - dcX1L + dcCoeff * dcY1L
            dcX1L = wetL
            dcY1L = cleanL
            val cleanR = wetR - dcX1R + dcCoeff * dcY1R
            dcX1R = wetR
            dcY1R = cleanR

            val spatialL = dryL * (1.0 - smoothWet) + cleanL * smoothWet
            val spatialR = dryR * (1.0 - smoothWet) + cleanR * smoothWet

            reverb.processStereo(spatialL, spatialR, reverbOut)

            val mixedL = reverbOut[0] * makeup * fadeGain
            val mixedR = reverbOut[1] * makeup * fadeGain
            val limitedL = softLimit(mixedL)
            val limitedR = softLimit(mixedR)

            val absL = abs(limitedL).toFloat()
            val absR = abs(limitedR).toFloat()
            if (absL > localPeakL) localPeakL = absL
            if (absR > localPeakR) localPeakR = absR

            outBuf[sIdx] = (limitedL * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
            outBuf[sIdx + 1] = (limitedR * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
        }

        meterPeakL = max(localPeakL, meterPeakL * 0.86f).coerceIn(0f, 1f)
        meterPeakR = max(localPeakR, meterPeakR * 0.86f).coerceIn(0f, 1f)

        telemetryCounter += frameCount
        if (telemetryCounter >= sampleRate / 45) {
            telemetryCounter = 0
            val azDeg = (smoothAzimuth * 180.0 / PI).toFloat()
            val elDeg = (smoothElevation * 180.0 / PI).toFloat()
            val itdUs = (computeItdSec(smoothAzimuth * p.depth) * 1_000_000.0).toFloat()
            latestTelemetry = BinauralTelemetry(
                azimuthDeg = azDeg,
                elevationDeg = elDeg,
                itdMicros = itdUs,
                leftLevel = meterPeakL,
                rightLevel = meterPeakR,
                positionLabel = describeAngle(azDeg, elDeg),
                isSilentDrmWarning = false
            )
        }
    }

    private fun computeTrajectory(p: Binaural16DParams, phi: Double) {
        val elRangeRad = (42.0 * p.elevationRange.toDouble().coerceIn(0.0, 1.0) * PI) / 180.0
        when (p.pattern) {
            MotionPattern.ORBIT_360 -> {
                targetAzimuth = wrapAngleRad(phi)
                targetElevation = sin(phi * 2.0) * elRangeRad * 0.45
            }
            MotionPattern.SPIRAL_3D -> {
                targetAzimuth = wrapAngleRad(phi)
                targetElevation = sin(phi * 0.5) * elRangeRad * 1.15
            }
            MotionPattern.FIGURE_8 -> {
                targetAzimuth = sin(phi) * (PI * 0.88)
                targetElevation = sin(phi * 2.0) * elRangeRad * 0.72
            }
            MotionPattern.CROSS_WAVE -> {
                targetAzimuth = sin(phi) * (PI * 0.62)
                targetElevation = cos(phi * 2.0) * elRangeRad * 0.34
            }
        }
    }

    private fun updateHrtfCoefficients(
        azimuthRad: Double,
        elevationRad: Double,
        depth: Double,
        shadowAmount: Double
    ) {
        val effAz = azimuthRad * (0.28 + 0.72 * depth)
        val effEl = elevationRad * (0.35 + 0.65 * depth)

        val itdSec = computeItdSec(effAz)
        val halfItd = itdSec * sampleRate * 0.5
        currentItdSamplesL = (baseDelay + halfItd).coerceIn(4.0, (delayCapacity - 8).toDouble())
        currentItdSamplesR = (baseDelay - halfItd).coerceIn(4.0, (delayCapacity - 8).toDouble())

        val sinAz = sin(effAz)
        val cosAz = cos(effAz)

        // True constant-power equal-power pan law (zero center dip / zero pumping)
        val panAngle = ((sinAz * depth) + 1.0) * (PI * 0.25)
        targetPanL = cos(panAngle) * sqrt2
        targetPanR = sin(panAngle) * sqrt2

        val w0 = (2.0 * headRadiusM) / speedOfSound
        shadowL.configure((1.0 - 0.86 * shadowAmount * sinAz).coerceIn(0.16, 1.84), w0, sampleRate.toDouble())
        shadowR.configure((1.0 + 0.86 * shadowAmount * sinAz).coerceIn(0.16, 1.84), w0, sampleRate.toDouble())
        shadowSideL.configure((1.0 - 0.58 * shadowAmount * sinAz).coerceIn(0.22, 1.78), w0, sampleRate.toDouble())
        shadowSideR.configure((1.0 + 0.58 * shadowAmount * sinAz).coerceIn(0.22, 1.78), w0, sampleRate.toDouble())

        // Gentler, cleaner ILD + rear proximity cues so vocals stay crystal clear 360°
        val ildDb = 2.8 * shadowAmount * depth * sinAz
        val rearProxDb = if (cosAz < 0.0) cosAz * 0.90 * depth else cosAz * 0.35 * depth
        nearGainR = dbToLin(ildDb + rearProxDb)
        nearGainL = dbToLin(-ildDb + rearProxDb)

        val fbDb = (if (cosAz >= 0.0) cosAz * 2.4 else cosAz * 5.2) * depth
        val fbFreq = if (cosAz >= 0.0) 3250.0 else 2850.0
        val fbQ = if (cosAz >= 0.0) 0.95 else 1.15
        pinnaFrontBackL.setPeaking(fbFreq, fbQ, fbDb, sampleRate.toDouble())
        pinnaFrontBackR.setPeaking(fbFreq, fbQ, fbDb, sampleRate.toDouble())

        val elevDb = sin(effEl) * 4.6 * depth
        pinnaElevL.setHighShelf(6600.0, 0.72, elevDb, sampleRate.toDouble())
        pinnaElevR.setHighShelf(6600.0, 0.72, elevDb, sampleRate.toDouble())

        val rearAmt = max(0.0, -cosAz) * depth * (0.55 + 0.45 * shadowAmount)
        val rearCutoff = (18_500.0 - rearAmt * 12_300.0).coerceAtLeast(6_200.0)
        rearLpL.setCutoff(rearCutoff, sampleRate.toDouble())
        rearLpR.setCutoff(rearCutoff, sampleRate.toDouble())
    }

    private fun computeItdSec(azimuthRad: Double): Double {
        val wrapped = wrapAngleRad(azimuthRad)
        val absA = abs(wrapped)
        val lateral = if (absA <= PI * 0.5) absA else PI - absA
        val raw = (headRadiusM / speedOfSound) * (lateral + sin(lateral))
        val sign = if (wrapped >= 0.0) 1.0 else -1.0
        return (sign * raw).coerceIn(-maxItdSec, maxItdSec)
    }

    private fun readHermite(buf: FloatArray, writePos: Int, delaySamples: Double): Double {
        val intDelay = floor(delaySamples).toInt()
        val frac = delaySamples - intDelay
        val idx0 = (writePos - intDelay + 1) and delayMask
        val idx1 = (writePos - intDelay) and delayMask
        val idx2 = (writePos - intDelay - 1) and delayMask
        val idx3 = (writePos - intDelay - 2) and delayMask

        val y0 = buf[idx0].toDouble()
        val y1 = buf[idx1].toDouble()
        val y2 = buf[idx2].toDouble()
        val y3 = buf[idx3].toDouble()

        val c0 = y1
        val c1 = 0.5 * (y2 - y0)
        val c2 = y0 - 2.5 * y1 + 2.0 * y2 - 0.5 * y3
        val c3 = 0.5 * (y3 - y0) + 1.5 * (y1 - y2)
        return ((c3 * frac + c2) * frac + c1) * frac + c0
    }

    private fun softLimit(x: Double): Double {
        if (abs(x) <= 0.80) return x
        return tanh(x * 0.92) / tanh(1.0)
    }

    companion object {
        private fun wrapAngleRad(angle: Double): Double {
            var a = angle % (2.0 * PI)
            if (a > PI) a -= 2.0 * PI
            if (a < -PI) a += 2.0 * PI
            return a
        }

        private fun dbToLin(db: Double): Double = 10.0.pow(db / 20.0)

        private fun nextPow2(value: Int): Int {
            var p = 1
            while (p < value) p = p shl 1
            return p
        }

        fun describeAngle(azDeg: Float, elDeg: Float): String {
            val elSuffix = when {
                elDeg >= 20f -> " · HIGH"
                elDeg <= -18f -> " · LOW"
                else -> ""
            }
            val absAz = abs(azDeg)
            val dir = when {
                absAz < 25f -> "FRONT"
                absAz > 152f -> "REAR"
                azDeg in 25f..65f -> "FRONT-RIGHT"
                azDeg > 65f && azDeg <= 115f -> "RIGHT EAR"
                azDeg > 115f -> "REAR-RIGHT"
                azDeg in -65f..-25f -> "FRONT-LEFT"
                azDeg < -65f && azDeg >= -115f -> "LEFT EAR"
                else -> "REAR-LEFT"
            }
            return dir + elSuffix
        }
    }
}

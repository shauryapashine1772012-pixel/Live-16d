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
 * Unified Real-Time Binaural 16D HRTF Processor:
 * - Woodworth spherical-head fractional ITD delay line (4-point Hermite cubic interpolation)
 * - Brown & Duda 1st-order frequency-dependent head-shadow ILD filters
 * - Deep, silky-smooth constant-power equal-power 360° panning (unmistakable 16D orbit)
 * - Pinna front/back & overhead elevation spectral cues
 * - Single Unified Smart Live Mode combining Anti-Double vocal guard + Full 16D orbit
 *   via `liveBlend` (0.0 = ultra-clean wet/air anti-double, 0.55 = balanced, 1.0 = full-band 16D)
 * - NaN/Inf hardened soft limiter and zero-slapback Haas fusion taps (< 13 ms)
 */
class Binaural16DProcessor(val sampleRate: Int = 48_000) {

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
            y1 = if (y.isFinite()) y else 0.0
            return y1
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
            val next = y + a * (x - y)
            y = if (next.isFinite()) next else 0.0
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

    @Volatile private var params = Binaural16DParams()
    @Volatile private var cachedReverb = ReverbParams()
    @Volatile private var cachedLossless = LosslessParams()
    @Volatile private var paused = false
    @Volatile private var liveMode = false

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

    // Unified Live Anti-Double HP guard (removes doubled kick/sub/chest-vocal clash dynamically)
    private var liveHpX1L = 0.0
    private var liveHpY1L = 0.0
    private var liveHpX1R = 0.0
    private var liveHpY1R = 0.0
    private var liveHpCoeff = exp((-2.0 * PI * 165.0) / sampleRate)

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
    private val sampleSmoothCoeff = 1.0 - exp(-1.0 / (sampleRate * 0.020))
    private val angleSmoothCoeff = 1.0 - exp(-1.0 / (sampleRate * 0.026))
    private val fadeCoeff = 1.0 - exp(-1.0 / (sampleRate * 0.032))

    private var dcX1L = 0.0
    private var dcY1L = 0.0
    private var dcX1R = 0.0
    private var dcY1R = 0.0
    private val dcCoeff = 1.0 - (2.0 * PI * 12.0) / sampleRate

    fun setLiveMode(enabled: Boolean) {
        if (liveMode != enabled) {
            liveMode = enabled
            // Reverb uses wet-only in Live Mode so reverb never adds an extra dry vocal copy!
            reverb.setWetOnlyMode(enabled)
        }
    }

    fun isLiveMode(): Boolean = liveMode

    fun updateParams(newParams: Binaural16DParams) {
        params = newParams
    }

    fun updateReverbParams(newReverb: ReverbParams) {
        cachedReverb = newReverb
        reverb.updateParams(newReverb)
    }

    fun updateLosslessParams(newLossless: LosslessParams) {
        cachedLossless = newLossless
        lossless.updateParams(newLossless)
    }

    fun getParams(): Binaural16DParams = params
    fun getReverbParams(): ReverbParams = cachedReverb
    fun getLosslessParams(): LosslessParams = cachedLossless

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
        liveHpX1L = 0.0
        liveHpY1L = 0.0
        liveHpX1R = 0.0
        liveHpY1R = 0.0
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
        val extMix = p.externalization.toDouble().coerceIn(0.0, 1.0) * 0.14
        val bassAnchor = p.bassWarmth.toDouble().coerceIn(0.0, 1.0)
        val stereoW = p.stereoWidth.toDouble().coerceIn(0.0, 1.0)
        val makeup = p.outputGain.toDouble().coerceIn(0.4, 1.45)
        val blend = p.liveBlend.toDouble().coerceIn(0.0, 1.0)
        val isLive = liveMode
        val dPhase = (2.0 * PI * p.speedHz.toDouble().coerceIn(0.02, 0.55)) / sampleRate

        // Unified Smart Live curve:
        // - blend 0.0: pure Anti-Double (0% center vocal delay, orbiting side/air + wet reverb)
        // - blend 0.55: balanced Smart Live 16D (minimal center echo, rich rotating stereo + reverb)
        // - blend 1.0: Full-Band 16D (100% direct HRTF orbit — best with source app volume lowered)
        val hpCutoffHz = 380.0 - blend * 355.0 // 380 Hz @ 0% -> 167 Hz @ 60% -> 25 Hz @ 100%
        liveHpCoeff = exp((-2.0 * PI * hpCutoffHz) / sampleRate)
        val liveMidWeight = blend * blend * 0.85
        val liveSideWeight = 0.65 + blend * 0.55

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

            // Continuous per-sample angle glide for silky smooth 360° panning
            val azDiff = wrapAngleRad(targetAzimuth - smoothAzimuth)
            smoothAzimuth = wrapAngleRad(smoothAzimuth + azDiff * angleSmoothCoeff)
            smoothElevation += (targetElevation - smoothElevation) * angleSmoothCoeff

            if (ctrlCounter <= 0) {
                ctrlCounter = 16
                computeTrajectory(p, phaseRad)
                updateHrtfCoefficients(smoothAzimuth, smoothElevation, depth, shadowAmount)
            }
            ctrlCounter--

            smoothItdL += (currentItdSamplesL - smoothItdL) * sampleSmoothCoeff
            smoothItdR += (currentItdSamplesR - smoothItdR) * sampleSmoothCoeff
            smoothGainL += (nearGainL - smoothGainL) * sampleSmoothCoeff
            smoothGainR += (nearGainR - smoothGainR) * sampleSmoothCoeff
            smoothPanL += (targetPanL - smoothPanL) * sampleSmoothCoeff
            smoothPanR += (targetPanR - smoothPanR) * sampleSmoothCoeff

            // In Unified Live Mode, keep centered dry vocals ultra-clean (anti-double) while letting
            // stereo instruments & high-passed air enter the 16D orbit smoothly.
            val stageInL: Double
            val stageInR: Double
            if (isLive) {
                val hpL = liveHpCoeff * (liveHpY1L + dryL - liveHpX1L)
                liveHpX1L = dryL
                liveHpY1L = if (hpL.isFinite()) hpL else 0.0

                val hpR = liveHpCoeff * (liveHpY1R + dryR - liveHpX1R)
                liveHpX1R = dryR
                liveHpY1R = if (hpR.isFinite()) hpR else 0.0

                val hpMid = (liveHpY1L + liveHpY1R) * 0.5 * liveMidWeight
                val hpSide = (liveHpY1L - liveHpY1R) * 0.5 * liveSideWeight
                stageInL = hpMid + hpSide
                stageInR = hpMid - hpSide
            } else {
                stageInL = dryL
                stageInR = dryR
            }

            bassLpL += bassLpCoeff * (stageInL - bassLpL)
            bassLpR += bassLpCoeff * (stageInR - bassLpR)
            val highL = stageInL - bassLpL
            val highR = stageInR - bassLpR

            val midHigh = (highL + highR) * 0.5
            val sideHigh = (highL - highR) * 0.5 * (0.35 + 0.65 * stereoW)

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

            // Authentic viral YouTube 16D pan law:
            // Far ear drops cleanly (~6% at depth 100%) while near ear holds full clarity,
            // wrapping smoothly into the opposite ear with lush hall reverb tails.
            val farFloor = 0.06 + (1.0 - depth) * 0.64
            val eqPanL = farFloor + (1.0 - farFloor) * smoothPanL
            val eqPanR = farFloor + (1.0 - farFloor) * smoothPanR

            var earL = (shadowL.process(midAtL) * smoothGainL + shadowSideL.process(sideAtL) * 0.72) * eqPanL
            var earR = (shadowR.process(midAtR) * smoothGainR - shadowSideR.process(sideAtR) * 0.72) * eqPanR

            earL = pinnaElevL.process(pinnaFrontBackL.process(earL))
            earR = pinnaElevR.process(pinnaFrontBackR.process(earR))
            earL = rearLpL.process(earL)
            earR = rearLpR.process(earR)

            // Let bass move smoothly around the head like real 16D videos while staying warm
            val bassPanFloor = 0.20 + (1.0 - depth) * 0.55
            val bassPanL = bassPanFloor + (1.0 - bassPanFloor) * smoothPanL
            val bassPanR = bassPanFloor + (1.0 - bassPanFloor) * smoothPanR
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
            dcY1L = if (cleanL.isFinite()) cleanL else 0.0
            val cleanR = wetR - dcX1R + dcCoeff * dcY1R
            dcX1R = wetR
            dcY1R = if (cleanR.isFinite()) cleanR else 0.0

            val mixedL: Double
            val mixedR: Double
            if (isLive) {
                // Unified Live Mode:
                // Orbit BOTH the anti-double 16D bus and the wet-only hall reverb tail sharply around your head
                // with zero extra dry copy added on top of Android's original playback stream.
                val orbitGain = (0.52 + blend * 0.52) * smoothWet
                reverb.processStereo(dryL, dryR, reverbOut) // wet-only in Live Mode
                val revOrbitFloor = 0.14 + (1.0 - depth) * 0.55
                val revPanL = revOrbitFloor + (1.0 - revOrbitFloor) * smoothPanL
                val revPanR = revOrbitFloor + (1.0 - revOrbitFloor) * smoothPanR
                val revScaleL = if (smoothWet > 0.01) revPanL else 1.0
                val revScaleR = if (smoothWet > 0.01) revPanR else 1.0
                mixedL = (dcY1L * orbitGain + reverbOut[0] * revScaleL) * makeup * fadeGain
                mixedR = (dcY1R * orbitGain + reverbOut[1] * revScaleR) * makeup * fadeGain
            } else {
                // Pure Studio 16D Mode (My Song / Test 16D): 100% full-band HRTF, ZERO dry bleed!
                val spatialL = dryL * (1.0 - smoothWet) + dcY1L * smoothWet
                val spatialR = dryR * (1.0 - smoothWet) + dcY1R * smoothWet
                reverb.processStereo(spatialL, spatialR, reverbOut)
                mixedL = reverbOut[0] * makeup * fadeGain
                mixedR = reverbOut[1] * makeup * fadeGain
            }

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

        // True normalized constant-power equal-power pan law (zero center dip / unmistakable 360° swing)
        val panAngle = ((sinAz * depth) + 1.0) * (PI * 0.25)
        targetPanL = cos(panAngle) * sqrt2
        targetPanR = sin(panAngle) * sqrt2

        val w0 = (2.0 * headRadiusM) / speedOfSound
        shadowL.configure((1.0 - 0.92 * shadowAmount * sinAz).coerceIn(0.14, 1.86), w0, sampleRate.toDouble())
        shadowR.configure((1.0 + 0.92 * shadowAmount * sinAz).coerceIn(0.14, 1.86), w0, sampleRate.toDouble())
        shadowSideL.configure((1.0 - 0.62 * shadowAmount * sinAz).coerceIn(0.20, 1.80), w0, sampleRate.toDouble())
        shadowSideR.configure((1.0 + 0.62 * shadowAmount * sinAz).coerceIn(0.20, 1.80), w0, sampleRate.toDouble())

        // Dramatic viral 16D spherical ILD + rear skull proximity cues
        val ildDb = 6.2 * shadowAmount * depth * sinAz
        val rearProxDb = if (cosAz < 0.0) cosAz * 2.4 * depth else cosAz * 0.7 * depth
        nearGainR = dbToLin(ildDb + rearProxDb)
        nearGainL = dbToLin(-ildDb + rearProxDb)

        val fbDb = (if (cosAz >= 0.0) cosAz * 3.4 else cosAz * 7.8) * depth
        val fbFreq = if (cosAz >= 0.0) 3250.0 else 2650.0
        val fbQ = if (cosAz >= 0.0) 0.92 else 1.25
        pinnaFrontBackL.setPeaking(fbFreq, fbQ, fbDb, sampleRate.toDouble())
        pinnaFrontBackR.setPeaking(fbFreq, fbQ, fbDb, sampleRate.toDouble())

        val elevDb = sin(effEl) * 5.8 * depth
        pinnaElevL.setHighShelf(6400.0, 0.72, elevDb, sampleRate.toDouble())
        pinnaElevR.setHighShelf(6400.0, 0.72, elevDb, sampleRate.toDouble())

        val rearAmt = max(0.0, -cosAz) * depth * (0.62 + 0.38 * shadowAmount)
        val rearCutoff = (18_500.0 - rearAmt * 14_700.0).coerceAtLeast(3_800.0)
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
        val out = ((c3 * frac + c2) * frac + c1) * frac + c0
        return if (out.isFinite()) out else 0.0
    }

    private fun softLimit(x: Double): Double {
        if (!x.isFinite()) return 0.0
        if (abs(x) <= 0.78) return x
        return (tanh(x * 0.86) * 0.95).coerceIn(-0.95, 0.95)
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

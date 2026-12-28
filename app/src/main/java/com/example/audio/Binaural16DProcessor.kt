package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Pure-DSP real-time Binaural HRTF 16D spatializer.
 *
 * Unlike simple L/R volume panning or heavy muddy reverb:
 * 1. Continuous 3D orbital trajectory (360° Orbit, 3D Spiral, Figure-8, Ear Wave, Manual)
 * 2. True Woodworth spherical-head ITD delay line with 4-point Hermite cubic interpolation
 * 3. Frequency-dependent Head-Shadow ILD filter (lows wrap around head, highs shadow cleanly)
 * 4. Pinna front/back & elevation spectral cues so sounds pass behind your neck and overhead
 * 5. Preserves stereo song width (dual virtual speakers orbiting around the listener)
 * 6. Clean low-end bass anchor + subtle micro Haas externalization taps (no muddy room reverb)
 * 7. Smooth parameter ramping + soft-knee limiter for zero clicks, pops, or clipping
 */
class Binaural16DProcessor(private val sampleRate: Int = 48_000) {

    @Volatile
    private var params = Binaural16DParams()

    @Volatile
    private var paused = false

    private val lossless = LosslessEnhancer(sampleRate)
    private val losslessOut = DoubleArray(2)
    private val reverb = LightweightReverb(sampleRate)
    private val reverbOut = DoubleArray(2)

    @Volatile
    private var phaseRad = 0.0

    @Volatile
    private var latestTelemetry = BinauralTelemetry()

    // Smoothed live motion & parameters (updated per sample / control block)
    private var smoothAzimuth = 0.0
    private var smoothElevation = 0.0
    private var smoothWet = 1.0
    private var fadeGain = 0.0

    // Sample-rate-scaled delay line for fractional ITD (supports up to 4 ms comfortably)
    private val delayCapacity = 256
    private val delayMask = delayCapacity - 1
    private val midDelayBuf = FloatArray(delayCapacity)
    private val sideDelayBuf = FloatArray(delayCapacity)
    private var writeIdx = 0

    // Micro Haas externalization early-reflection buffer (~40 ms @ 48 kHz)
    private val reflCapacity = nextPow2((sampleRate * 0.045).toInt().coerceAtLeast(1024))
    private val reflMask = reflCapacity - 1
    private val reflBufL = FloatArray(reflCapacity)
    private val reflBufR = FloatArray(reflCapacity)
    private var reflWriteIdx = 0

    // Precomputed early-reflection tap offsets (prime-like ms to avoid metallic ringing)
    private val tap1L = (sampleRate * 0.0073).toInt().coerceIn(8, reflCapacity - 4)
    private val tap2L = (sampleRate * 0.0131).toInt().coerceIn(8, reflCapacity - 4)
    private val tap3L = (sampleRate * 0.0197).toInt().coerceIn(8, reflCapacity - 4)
    private val tap4L = (sampleRate * 0.0271).toInt().coerceIn(8, reflCapacity - 4)

    private val tap1R = (sampleRate * 0.0089).toInt().coerceIn(8, reflCapacity - 4)
    private val tap2R = (sampleRate * 0.0149).toInt().coerceIn(8, reflCapacity - 4)
    private val tap3R = (sampleRate * 0.0211).toInt().coerceIn(8, reflCapacity - 4)
    private val tap4R = (sampleRate * 0.0293).toInt().coerceIn(8, reflCapacity - 4)

    // Early reflection 1-pole LP state for warm airy tails (not harsh/bright)
    private var reflLpL = 0.0
    private var reflLpR = 0.0
    private val reflLpCoeff = expCoeff(4600.0)

    // Bass crossover 1-pole split (~135 Hz) so sub-bass stays warm and anchored
    private var bassLpL = 0.0
    private var bassLpR = 0.0
    private val bassLpCoeff = expCoeff(135.0)

    // Head-shadow 1-pole shelving filter state (Brown & Duda spherical head approximation)
    private val shadowL = HeadShadowFilter()
    private val shadowR = HeadShadowFilter()

    // Secondary virtual-speaker head-shadow (for wide stereo side preservation)
    private val shadowSideL = HeadShadowFilter()
    private val shadowSideR = HeadShadowFilter()

    // Pinna front/back presence & rear notch biquads
    private val pinnaFrontBackL = Biquad()
    private val pinnaFrontBackR = Biquad()

    // Pinna elevation air cue biquads (~7.6 kHz overhead clue)
    private val pinnaElevL = Biquad()
    private val pinnaElevR = Biquad()

    // Subtle rear low-pass damping so sound genuinely dips behind the head
    private val rearLpL = OnePoleLP()
    private val rearLpR = OnePoleLP()

    // Control-rate update counter (recompute filter coefficients every 32 samples)
    private var ctrlCounter = 0
    private var currentItdSamplesL = 0.0
    private var currentItdSamplesR = 0.0
    private var currentItdSamplesSideL = 0.0
    private var currentItdSamplesSideR = 0.0

    // Base center delay keeps both ears strictly causal even for negative fractional offsets
    private val baseDelay = 48.0

    // Physical spherical-head constants (average adult head)
    private val headRadiusM = 0.0875
    private val speedOfSound = 343.0
    private val maxItdSec = (headRadiusM / speedOfSound) * (PI / 2.0 + 1.0) // ~0.656 ms

    // Output metering
    private var meterPeakL = 0f
    private var meterPeakR = 0f
    private var telemetryCounter = 0

    // Reusable gain ramps
    private var nearGainL = 1.0
    private var nearGainR = 1.0
    private var smoothGainL = 1.0
    private var smoothGainR = 1.0
    private var smoothItdL = baseDelay
    private var smoothItdR = baseDelay
    private var smoothItdSideL = baseDelay
    private var smoothItdSideR = baseDelay

    // Gentle makeup smoothing
    private val sampleSmoothCoeff = 1.0 - kotlin.math.exp(-1.0 / (sampleRate * 0.012))
    private val fadeCoeff = 1.0 - kotlin.math.exp(-1.0 / (sampleRate * 0.032))

    // DC blocker (~12 Hz)
    private var dcX1L = 0.0
    private var dcY1L = 0.0
    private var dcX1R = 0.0
    private var dcY1R = 0.0
    private val dcCoeff = 1.0 - (2.0 * PI * 12.0 / sampleRate)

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

    fun resetState() {
        midDelayBuf.fill(0f)
        sideDelayBuf.fill(0f)
        reflBufL.fill(0f)
        reflBufR.fill(0f)
        writeIdx = 0
        reflWriteIdx = 0
        reflLpL = 0.0
        reflLpR = 0.0
        bassLpL = 0.0
        bassLpR = 0.0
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
        fadeGain = 0.0
        meterPeakL = 0f
        meterPeakR = 0f
    }

    fun getTelemetry(): BinauralTelemetry = latestTelemetry

    /**
     * Process interleaved stereo 16-bit PCM frames in place.
     */
    fun processInterleavedPcm16(pcm: ShortArray, frameCount: Int) {
        if (frameCount <= 0) return

        val p = params
        val targetWet = if (p.enabled) 1.0 else 0.0
        val targetFade = if (paused) 0.0 else 1.0
        val depth = p.depth.toDouble().coerceIn(0.0, 1.0)
        val shadowAmount = p.headShadow.toDouble().coerceIn(0.0, 1.0)
        val extMix = p.externalization.toDouble().coerceIn(0.0, 1.0) * 0.24
        val bassAnchor = p.bassWarmth.toDouble().coerceIn(0.0, 1.0)
        val stereoW = p.stereoWidth.toDouble().coerceIn(0.0, 1.0)
        val makeup = p.outputGain.toDouble().coerceIn(0.4, 1.45)

        val dPhase = (2.0 * PI * p.speedHz.toDouble().coerceIn(0.02, 0.55)) / sampleRate.toDouble()

        var localPeakL = 0f
        var localPeakR = 0f

        for (i in 0 until frameCount) {
            val lIdx = i * 2
            val rIdx = lIdx + 1
            if (rIdx >= pcm.size) break

            val rawL = pcm[lIdx] / 32768.0
            val rawR = pcm[rIdx] / 32768.0

            // Lossless / Hi-Res clarity enhancer runs FIRST so 16D pinna & air cues pop crisply
            lossless.processStereo(rawL, rawR, losslessOut)
            val dryL = losslessOut[0]
            val dryR = losslessOut[1]

            // Advance continuous automatic 16D orbital trajectory cleanly at audio rate
            if (!paused) {
                phaseRad += dPhase
                if (phaseRad >= 2.0 * PI) phaseRad -= 2.0 * PI
            }

            // Smooth fades
            smoothWet += (targetWet - smoothWet) * fadeCoeff
            fadeGain += (targetFade - fadeGain) * fadeCoeff

            // Recompute HRTF cues every 32 samples (smooth 1.5 kHz control rate)
            if (ctrlCounter <= 0) {
                ctrlCounter = 32
                val targetAngles = computeTrajectory(p, phaseRad)
                val targetAz = targetAngles.first
                val targetEl = targetAngles.second

                // Shortest angular interpolation so azimuth wraps seamlessly at ±180°
                val azDiff = wrapAngleRad(targetAz - smoothAzimuth)
                smoothAzimuth += azDiff * 0.14
                smoothAzimuth = wrapAngleRad(smoothAzimuth)
                smoothElevation += (targetEl - smoothElevation) * 0.12

                updateHrtfCoefficients(
                    azimuthRad = smoothAzimuth,
                    elevationRad = smoothElevation,
                    depth = depth,
                    shadowAmount = shadowAmount,
                    stereoWidth = stereoW,
                )
            }
            ctrlCounter--

            // Smooth fractional delay taps & gains per sample (zero zipper clicks)
            smoothItdL += (currentItdSamplesL - smoothItdL) * sampleSmoothCoeff
            smoothItdR += (currentItdSamplesR - smoothItdR) * sampleSmoothCoeff
            smoothItdSideL += (currentItdSamplesSideL - smoothItdSideL) * sampleSmoothCoeff
            smoothItdSideR += (currentItdSamplesSideR - smoothItdSideR) * sampleSmoothCoeff
            smoothGainL += (nearGainL - smoothGainL) * sampleSmoothCoeff
            smoothGainR += (nearGainR - smoothGainR) * sampleSmoothCoeff

            // Split sub-bass cleanly so low end stays warm, punchy, and grounded
            bassLpL += bassLpCoeff * (dryL - bassLpL)
            bassLpR += bassLpCoeff * (dryR - bassLpR)
            val highL = dryL - bassLpL
            val highR = dryR - bassLpR

            // Mid/Side decomposition for spacious stereo-preserving binauralization
            val midHigh = (highL + highR) * 0.5
            val sideHigh = (highL - highR) * 0.5 * (0.45 + 0.75 * stereoW)

            // Write into ITD circular delay buffers
            midDelayBuf[writeIdx] = midHigh.toFloat()
            sideDelayBuf[writeIdx] = sideHigh.toFloat()

            // Fractional 4-point Hermite reads for TRUE ITD per ear
            val midAtL = readHermite(midDelayBuf, writeIdx, smoothItdL)
            val midAtR = readHermite(midDelayBuf, writeIdx, smoothItdR)
            val sideAtL = readHermite(sideDelayBuf, writeIdx, smoothItdSideL)
            val sideAtR = readHermite(sideDelayBuf, writeIdx, smoothItdSideR)

            writeIdx = (writeIdx + 1) and delayMask

            // Apply spherical-head frequency-dependent shadow filters (ILD)
            var earL = shadowL.process(midAtL) * smoothGainL + shadowSideL.process(sideAtL) * 0.88
            var earR = shadowR.process(midAtR) * smoothGainR - shadowSideR.process(sideAtR) * 0.88

            // Apply outer-ear pinna front/back & elevation spectral cues
            earL = pinnaFrontBackL.process(earL)
            earR = pinnaFrontBackR.process(earR)
            earL = pinnaElevL.process(earL)
            earR = pinnaElevR.process(earR)

            // Subtle rear low-pass damping when sound orbits behind the listener's head
            earL = rearLpL.process(earL)
            earR = rearLpR.process(earR)

            // Subtle bass spatial blend: keeps kick/sub rich while still subtly breathing L/R
            val bassPan = sin(smoothAzimuth) * 0.28 * depth
            val bassGainL = (1.0 - bassPan).coerceIn(0.65, 1.25)
            val bassGainR = (1.0 + bassPan).coerceIn(0.65, 1.25)
            val bassMixL = bassLpL * (bassAnchor + (1.0 - bassAnchor) * bassGainL)
            val bassMixR = bassLpR * (bassAnchor + (1.0 - bassAnchor) * bassGainR)

            // Combine anchored bass + full HRTF mids/highs
            var wetL = earL + bassMixL
            var wetR = earR + bassMixR

            // Micro Haas early-reflections for "outside the skull" externalization (NO muddy reverb!)
            reflBufL[reflWriteIdx] = (wetL * 0.72 + wetR * 0.28).toFloat()
            reflBufR[reflWriteIdx] = (wetR * 0.72 + wetL * 0.28).toFloat()

            val rawReflL = (
                reflBufR[(reflWriteIdx - tap1L) and reflMask] * 0.42f +
                    reflBufL[(reflWriteIdx - tap2L) and reflMask] * 0.28f +
                    reflBufR[(reflWriteIdx - tap3L) and reflMask] * 0.19f +
                    reflBufL[(reflWriteIdx - tap4L) and reflMask] * 0.11f
                ).toDouble()

            val rawReflR = (
                reflBufL[(reflWriteIdx - tap1R) and reflMask] * 0.42f +
                    reflBufR[(reflWriteIdx - tap2R) and reflMask] * 0.28f +
                    reflBufL[(reflWriteIdx - tap3R) and reflMask] * 0.19f +
                    reflBufR[(reflWriteIdx - tap4R) and reflMask] * 0.11f
                ).toDouble()

            reflWriteIdx = (reflWriteIdx + 1) and reflMask

            // Warm soft LP on micro-reflections so they feel like natural air around your head
            reflLpL += reflLpCoeff * (rawReflL - reflLpL)
            reflLpR += reflLpCoeff * (rawReflR - reflLpR)

            if (extMix > 0.001) {
                wetL += reflLpL * extMix
                wetR += reflLpR * extMix
            }

            // Clean DC blocker
            val cleanL = wetL - dcX1L + dcCoeff * dcY1L
            dcX1L = wetL
            dcY1L = cleanL
            val cleanR = wetR - dcX1R + dcCoeff * dcY1R
            dcX1R = wetR
            dcY1R = cleanR

            // Blend dry/wet 16D seamlessly for instant bypass comparison
            val spatialL = dryL * (1.0 - smoothWet) + cleanL * smoothWet
            val spatialR = dryR * (1.0 - smoothWet) + cleanR * smoothWet

            // Lightweight real-time stereo algorithmic reverb (fast-path bypass when OFF)
            reverb.processStereo(spatialL, spatialR, reverbOut)

            val mixedL = reverbOut[0] * makeup * fadeGain
            val mixedR = reverbOut[1] * makeup * fadeGain

            // Soft-knee headroom limiter (preserves dynamic punch without digital clipping)
            val outL = softLimit(mixedL)
            val outR = softLimit(mixedR)

            val absL = abs(outL).toFloat()
            val absR = abs(outR).toFloat()
            if (absL > localPeakL) localPeakL = absL
            if (absR > localPeakR) localPeakR = absR

            pcm[lIdx] = (outL * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
            pcm[rIdx] = (outR * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
        }

        // Smooth meter release
        meterPeakL = max(localPeakL, meterPeakL * 0.86f).coerceIn(0f, 1f)
        meterPeakR = max(localPeakR, meterPeakR * 0.86f).coerceIn(0f, 1f)

        telemetryCounter += frameCount
        if (telemetryCounter >= sampleRate / 45) {
            telemetryCounter = 0
            val azDeg = Math.toDegrees(smoothAzimuth).toFloat()
            val elDeg = Math.toDegrees(smoothElevation).toFloat()
            val itdUs = computeItdSec(smoothAzimuth * p.depth) * 1_000_000.0
            latestTelemetry = BinauralTelemetry(
                azimuthDeg = azDeg,
                elevationDeg = elDeg,
                itdMicros = itdUs.toFloat(),
                leftLevel = meterPeakL,
                rightLevel = meterPeakR,
                positionLabel = describeAngle(azDeg, elDeg),
            )
        }
    }

    private fun computeTrajectory(p: Binaural16DParams, phi: Double): Pair<Double, Double> {
        val elRangeRad = Math.toRadians(42.0 * p.elevationRange.toDouble().coerceIn(0.0, 1.0))
        return when (p.pattern) {
            MotionPattern.ORBIT_360 -> {
                // Smooth 360° circular orbit with subtle organic height float
                val az = wrapAngleRad(phi)
                val el = sin(phi * 2.0) * elRangeRad * 0.45
                az to el
            }
            MotionPattern.SPIRAL_3D -> {
                // Dramatic helix lifting overhead at front/sides and dipping behind neck
                val az = wrapAngleRad(phi)
                val el = sin(phi * 0.5) * elRangeRad * 1.15
                az to el
            }
            MotionPattern.FIGURE_8 -> {
                // Infinity weave looping behind left ear, across front center, behind right ear
                val az = sin(phi) * (PI * 0.88)
                val el = sin(phi * 2.0) * elRangeRad * 0.72
                az to el
            }
            MotionPattern.CROSS_WAVE -> {
                // Wide ear-to-ear front-arc sweep
                val az = sin(phi) * (PI * 0.62)
                val el = cos(phi * 2.0) * elRangeRad * 0.34
                az to el
            }
        }
    }

    private fun updateHrtfCoefficients(
        azimuthRad: Double,
        elevationRad: Double,
        depth: Double,
        shadowAmount: Double,
        stereoWidth: Double,
    ) {
        val effAz = azimuthRad * (0.28 + 0.72 * depth)
        val effEl = elevationRad * (0.35 + 0.65 * depth)

        // Woodworth ITD: +theta means source is to listener's RIGHT -> right arrives earlier, left delayed
        val itdSec = computeItdSec(effAz)
        val itdSamples = itdSec * sampleRate.toDouble()
        val halfItd = itdSamples * 0.5

        currentItdSamplesL = (baseDelay + halfItd).coerceIn(4.0, delayCapacity - 8.0)
        currentItdSamplesR = (baseDelay - halfItd).coerceIn(4.0, delayCapacity - 8.0)

        // Wider virtual side-speaker pair so stereo songs stay crisp and enveloping
        val sideSpread = 0.42 * stereoWidth
        val sideItdL = computeItdSec(wrapAngleRad(effAz - sideSpread)) * sampleRate * 0.5
        val sideItdR = computeItdSec(wrapAngleRad(effAz + sideSpread)) * sampleRate * 0.5
        currentItdSamplesSideL = (baseDelay + sideItdL).coerceIn(4.0, delayCapacity - 8.0)
        currentItdSamplesSideR = (baseDelay - sideItdR).coerceIn(4.0, delayCapacity - 8.0)

        // Frequency-dependent Brown & Duda spherical-head shadow filter
        // theta=0 is straight ahead; sin(effAz) = +1 right ear (near), -1 left ear (far)
        val sinAz = sin(effAz)
        val alphaRight = 1.0 + (0.94 * shadowAmount) * sinAz   // >1 near (brighter), <1 far (shadowed)
        val alphaLeft = 1.0 - (0.94 * shadowAmount) * sinAz

        val w0 = 2.0 * headRadiusM / speedOfSound // acoustic corner time constant
        shadowL.configure(alphaLeft.coerceIn(0.12, 1.88), w0, sampleRate.toDouble())
        shadowR.configure(alphaRight.coerceIn(0.12, 1.88), w0, sampleRate.toDouble())

        shadowSideL.configure((1.0 - 0.65 * shadowAmount * sinAz).coerceIn(0.18, 1.82), w0, sampleRate.toDouble())
        shadowSideR.configure((1.0 + 0.65 * shadowAmount * sinAz).coerceIn(0.18, 1.82), w0, sampleRate.toDouble())

        // Stronger yet velvety ILD gain tilt + subtle rear proximity dip for unmistakable 3D orbit
        val cosAz = cos(effAz)
        val ildDb = 4.4 * shadowAmount * depth * sinAz
        val rearProxDb = if (cosAz < 0.0) cosAz * 1.35 * depth else cosAz * 0.45 * depth
        nearGainR = dbToLin(ildDb + rearProxDb)
        nearGainL = dbToLin(-ildDb + rearProxDb)

        // Pinna Front-vs-Back cue: front (+cos) boosts crisp 3.25 kHz presence; rear (-cos) carves deep 2.75 kHz notch
        val fbDb = (if (cosAz >= 0.0) cosAz * 3.2 else cosAz * 7.8) * depth
        val fbFreq = if (cosAz >= 0.0) 3250.0 else 2700.0
        val fbQ = if (cosAz >= 0.0) 0.95 else 1.45
        pinnaFrontBackL.setPeaking(fbFreq, fbQ, fbDb, sampleRate.toDouble())
        pinnaFrontBackR.setPeaking(fbFreq, fbQ, fbDb, sampleRate.toDouble())

        // Elevation cue: positive height adds crisp 6.6 kHz air shelf for clear overhead sensation
        val sinEl = sin(effEl)
        val elevDb = sinEl * 5.8 * depth
        pinnaElevL.setHighShelf(6600.0, 0.72, elevDb, sampleRate.toDouble())
        pinnaElevR.setHighShelf(6600.0, 0.72, elevDb, sampleRate.toDouble())

        // Rear damping LP filter (18.5 kHz front -> ~4.8 kHz behind the neck)
        val rearAmt = ((-cosAz).coerceAtLeast(0.0)) * depth * (0.58 + 0.42 * shadowAmount)
        val rearCutoff = 18_500.0 - rearAmt * 13_700.0
        rearLpL.setCutoff(rearCutoff, sampleRate.toDouble())
        rearLpR.setCutoff(rearCutoff, sampleRate.toDouble())
    }

    private fun computeItdSec(azimuthRad: Double): Double {
        // Angle mapped so 0 = front, ±π/2 = ears, ±π = back
        val wrapped = wrapAngleRad(azimuthRad)
        val absA = abs(wrapped)
        // Front hemisphere: [0, π/2], back hemisphere mirrors back smoothly to 0 at ±π
        val lateral = if (absA <= PI * 0.5) absA else PI - absA
        val raw = (headRadiusM / speedOfSound) * (lateral + sin(lateral))
        val sign = if (wrapped >= 0.0) 1.0 else -1.0
        return (sign * raw).coerceIn(-maxItdSec, maxItdSec)
    }

    /**
     * 4-point Hermite cubic fractional delay reader — zero clicks or zippering as ITD slides continuously.
     */
    private fun readHermite(buf: FloatArray, writePos: Int, delaySamples: Double): Double {
        val intDelay = delaySamples.toInt()
        val frac = delaySamples - intDelay
        val idx0 = (writePos - intDelay - 1) and delayMask
        val idx1 = (writePos - intDelay) and delayMask
        val idx2 = (writePos - intDelay + 1) and delayMask
        val idx3 = (writePos - intDelay + 2) and delayMask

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
        val absX = abs(x)
        if (absX <= 0.80) return x
        return tanh(x * 0.92) / tanh(1.0)
    }

    private fun expCoeff(cutoffHz: Double): Double {
        return (1.0 - kotlin.math.exp(-2.0 * PI * cutoffHz / sampleRate.toDouble())).coerceIn(0.001, 0.999)
    }

    private fun wrapAngleRad(angle: Double): Double {
        var a = angle % (2.0 * PI)
        if (a > PI) a -= 2.0 * PI
        if (a < -PI) a += 2.0 * PI
        return a
    }

    private fun dbToLin(db: Double): Double = 10.0.pow(db / 20.0)

    private fun describeAngle(azDeg: Float, elDeg: Float): String {
        val elSuffix = when {
            elDeg >= 20f -> " • HIGH"
            elDeg <= -18f -> " • LOW"
            else -> ""
        }
        val dir = when {
            abs(azDeg) < 25f -> "FRONT"
            abs(azDeg) > 152f -> "REAR"
            azDeg in 25f..65f -> "FRONT-RIGHT"
            azDeg in 65f..115f -> "RIGHT EAR"
            azDeg > 115f -> "REAR-RIGHT"
            azDeg in -65f..-25f -> "FRONT-LEFT"
            azDeg in -115f..-65f -> "LEFT EAR"
            else -> "REAR-LEFT"
        }
        return dir + elSuffix
    }

    private fun nextPow2(value: Int): Int {
        var p = 1
        while (p < value) p = p shl 1
        return p
    }

    /**
     * First-order Brown & Duda spherical-head shadowing filter.
     * H(s) = (alpha * w0 * s + 1) / (w0 * s + 1) discretized via bilinear transform.
     */
    private class HeadShadowFilter {
        private var b0 = 1.0
        private var b1 = 0.0
        private var a1 = 0.0
        private var x1 = 0.0
        private var y1 = 0.0

        fun configure(alpha: Double, headTimeConst: Double, sr: Double) {
            val beta = 2.0 * sr * headTimeConst // w_0 * 2 * fs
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
            a = (1.0 - kotlin.math.exp(-2.0 * PI * clamped / sr)).coerceIn(0.02, 0.995)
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
            val omega = 2.0 * PI * freqHz.coerceIn(40.0, sr * 0.45) / sr
            val sinW = sin(omega)
            val cosW = cos(omega)
            val alpha = sinW / (2.0 * max(q, 0.1))

            val norm = 1.0 / (1.0 + alpha / a)
            b0 = (1.0 + alpha * a) * norm
            b1 = (-2.0 * cosW) * norm
            b2 = (1.0 - alpha * a) * norm
            a1 = (-2.0 * cosW) * norm
            a2 = (1.0 - alpha / a) * norm
        }

        fun setHighShelf(freqHz: Double, q: Double, gainDb: Double, sr: Double) {
            val a = 10.0.pow(gainDb / 40.0)
            val omega = 2.0 * PI * freqHz.coerceIn(400.0, sr * 0.45) / sr
            val sinW = sin(omega)
            val cosW = cos(omega)
            val alpha = sinW / (2.0 * max(q, 0.1))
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
}

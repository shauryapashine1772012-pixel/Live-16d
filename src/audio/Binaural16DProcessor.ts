import {
  DEFAULT_BINAURAL_PARAMS,
  DEFAULT_TELEMETRY,
  MotionPattern,
  type Binaural16DParams,
  type BinauralTelemetry,
  type LosslessParams,
  type ReverbParams,
} from './models';
import { LightweightReverb } from './LightweightReverb';
import { LosslessEnhancer } from './LosslessEnhancer';

function clamp(v: number, min: number, max: number): number {
  return v < min ? min : v > max ? max : v;
}

function nextPow2(value: number): number {
  let p = 1;
  while (p < value) p <<= 1;
  return p;
}

function wrapAngleRad(angle: number): number {
  let a = angle % (2.0 * Math.PI);
  if (a > Math.PI) a -= 2.0 * Math.PI;
  if (a < -Math.PI) a += 2.0 * Math.PI;
  return a;
}

function dbToLin(db: number): number {
  return Math.pow(10.0, db / 20.0);
}

export function describeAngle(azDeg: number, elDeg: number): string {
  const elSuffix = elDeg >= 20 ? ' · HIGH' : elDeg <= -18 ? ' · LOW' : '';
  const absAz = Math.abs(azDeg);
  let dir = 'REAR-LEFT';
  if (absAz < 25) dir = 'FRONT';
  else if (absAz > 152) dir = 'REAR';
  else if (azDeg >= 25 && azDeg <= 65) dir = 'FRONT-RIGHT';
  else if (azDeg > 65 && azDeg <= 115) dir = 'RIGHT EAR';
  else if (azDeg > 115) dir = 'REAR-RIGHT';
  else if (azDeg <= -25 && azDeg >= -65) dir = 'FRONT-LEFT';
  else if (azDeg < -65 && azDeg >= -115) dir = 'LEFT EAR';
  return dir + elSuffix;
}

class HeadShadowFilter {
  private b0 = 1.0;
  private b1 = 0.0;
  private a1 = 0.0;
  private x1 = 0.0;
  private y1 = 0.0;

  configure(alpha: number, headTimeConst: number, sr: number): void {
    const beta = 2.0 * sr * headTimeConst;
    const inv = 1.0 / (1.0 + beta);
    this.b0 = (1.0 + alpha * beta) * inv;
    this.b1 = (1.0 - alpha * beta) * inv;
    this.a1 = (1.0 - beta) * inv;
  }

  process(x: number): number {
    const y = this.b0 * x + this.b1 * this.x1 - this.a1 * this.y1;
    this.x1 = x;
    this.y1 = y;
    return y;
  }

  reset(): void {
    this.x1 = 0.0;
    this.y1 = 0.0;
  }
}

class OnePoleLP {
  private a = 0.85;
  private y = 0.0;

  setCutoff(hz: number, sr: number): void {
    const clamped = clamp(hz, 500.0, sr * 0.45);
    this.a = clamp(1.0 - Math.exp((-2.0 * Math.PI * clamped) / sr), 0.02, 0.995);
  }

  process(x: number): number {
    this.y += this.a * (x - this.y);
    return this.y;
  }

  reset(): void {
    this.y = 0.0;
  }
}

class Biquad {
  private b0 = 1.0;
  private b1 = 0.0;
  private b2 = 0.0;
  private a1 = 0.0;
  private a2 = 0.0;
  private z1 = 0.0;
  private z2 = 0.0;

  setPeaking(freqHz: number, q: number, gainDb: number, sr: number): void {
    const a = Math.pow(10.0, gainDb / 40.0);
    const omega = (2.0 * Math.PI * clamp(freqHz, 40.0, sr * 0.45)) / sr;
    const sinW = Math.sin(omega);
    const cosW = Math.cos(omega);
    const alpha = sinW / (2.0 * Math.max(q, 0.1));

    const norm = 1.0 / (1.0 + alpha / a);
    this.b0 = (1.0 + alpha * a) * norm;
    this.b1 = (-2.0 * cosW) * norm;
    this.b2 = (1.0 - alpha * a) * norm;
    this.a1 = (-2.0 * cosW) * norm;
    this.a2 = (1.0 - alpha / a) * norm;
  }

  setHighShelf(freqHz: number, q: number, gainDb: number, sr: number): void {
    const a = Math.pow(10.0, gainDb / 40.0);
    const omega = (2.0 * Math.PI * clamp(freqHz, 400.0, sr * 0.45)) / sr;
    const sinW = Math.sin(omega);
    const cosW = Math.cos(omega);
    const alpha = sinW / (2.0 * Math.max(q, 0.1));
    const twoSqrtAAlpha = 2.0 * Math.sqrt(a) * alpha;

    const a0 = (a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha;
    const inv = 1.0 / a0;
    this.b0 = (a * ((a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha)) * inv;
    this.b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cosW)) * inv;
    this.b2 = (a * ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha)) * inv;
    this.a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cosW)) * inv;
    this.a2 = ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha) * inv;
  }

  process(x: number): number {
    const y = this.b0 * x + this.z1;
    this.z1 = this.b1 * x - this.a1 * y + this.z2;
    this.z2 = this.b2 * x - this.a2 * y;
    return y;
  }

  reset(): void {
    this.z1 = 0.0;
    this.z2 = 0.0;
  }
}

/**
 * Exact TypeScript port of Binaural16DProcessor.kt:
 * True Woodworth spherical-head ITD delay line with 4-point Hermite cubic interpolation,
 * Brown & Duda frequency-dependent head-shadow ILD filters, outer-ear pinna front/back
 * & elevation spectral cues, stereo-preserving mid/side virtual speakers, anchored bass
 * crossover, micro Haas early-reflections, Lossless enhancer, and 8-space algorithmic reverb.
 */
export class Binaural16DProcessor {
  private readonly sampleRate: number;
  private params: Binaural16DParams = { ...DEFAULT_BINAURAL_PARAMS };
  private paused = false;

  private readonly lossless: LosslessEnhancer;
  private readonly losslessOut = new Float64Array(2);
  private readonly reverb: LightweightReverb;
  private readonly reverbOut = new Float64Array(2);

  private phaseRad = 0.0;
  private latestTelemetry: BinauralTelemetry = { ...DEFAULT_TELEMETRY };

  private smoothAzimuth = 0.0;
  private smoothElevation = 0.0;
  private smoothWet = 1.0;
  private fadeGain = 0.0;

  private readonly delayCapacity = 256;
  private readonly delayMask = 255;
  private readonly midDelayBuf = new Float32Array(256);
  private readonly sideDelayBuf = new Float32Array(256);
  private readonly bassDelayBufL = new Float32Array(256);
  private readonly bassDelayBufR = new Float32Array(256);
  private writeIdx = 0;

  private readonly reflCapacity: number;
  private readonly reflMask: number;
  private readonly reflBufL: Float32Array;
  private readonly reflBufR: Float32Array;
  private reflWriteIdx = 0;

  private readonly tap1L: number;
  private readonly tap2L: number;
  private readonly tap3L: number;
  private readonly tap4L: number;
  private readonly tap1R: number;
  private readonly tap2R: number;
  private readonly tap3R: number;
  private readonly tap4R: number;

  private reflLpL = 0.0;
  private reflLpR = 0.0;
  private readonly reflLpCoeff: number;

  private bassLpL = 0.0;
  private bassLpR = 0.0;
  private readonly bassLpCoeff: number;

  private readonly shadowL = new HeadShadowFilter();
  private readonly shadowR = new HeadShadowFilter();
  private readonly shadowSideL = new HeadShadowFilter();
  private readonly shadowSideR = new HeadShadowFilter();

  private readonly pinnaFrontBackL = new Biquad();
  private readonly pinnaFrontBackR = new Biquad();
  private readonly pinnaElevL = new Biquad();
  private readonly pinnaElevR = new Biquad();

  private readonly rearLpL = new OnePoleLP();
  private readonly rearLpR = new OnePoleLP();

  private ctrlCounter = 0;
  private currentItdSamplesL = 48.0;
  private currentItdSamplesR = 48.0;
  private currentItdSamplesSideL = 48.0;
  private currentItdSamplesSideR = 48.0;

  private readonly baseDelay = 48.0;
  private readonly headRadiusM = 0.0875;
  private readonly speedOfSound = 343.0;
  private readonly maxItdSec: number;

  private meterPeakL = 0;
  private meterPeakR = 0;
  private telemetryCounter = 0;

  private nearGainL = 1.0;
  private nearGainR = 1.0;
  private smoothGainL = 1.0;
  private smoothGainR = 1.0;
  private smoothItdL = 48.0;
  private smoothItdR = 48.0;
  private smoothItdSideL = 48.0;
  private smoothItdSideR = 48.0;

  private readonly sampleSmoothCoeff: number;
  private readonly fadeCoeff: number;

  private dcX1L = 0.0;
  private dcY1L = 0.0;
  private dcX1R = 0.0;
  private dcY1R = 0.0;
  private readonly dcCoeff: number;

  constructor(sampleRate = 48_000) {
    this.sampleRate = sampleRate;
    this.lossless = new LosslessEnhancer(sampleRate);
    this.reverb = new LightweightReverb(sampleRate);

    this.reflCapacity = nextPow2(Math.max(1024, Math.floor(sampleRate * 0.045)));
    this.reflMask = this.reflCapacity - 1;
    this.reflBufL = new Float32Array(this.reflCapacity);
    this.reflBufR = new Float32Array(this.reflCapacity);

    this.tap1L = clamp(Math.floor(sampleRate * 0.0018), 4, this.reflCapacity - 4);
    this.tap2L = clamp(Math.floor(sampleRate * 0.0031), 4, this.reflCapacity - 4);
    this.tap3L = clamp(Math.floor(sampleRate * 0.0047), 4, this.reflCapacity - 4);
    this.tap4L = clamp(Math.floor(sampleRate * 0.0064), 4, this.reflCapacity - 4);
    this.tap1R = clamp(Math.floor(sampleRate * 0.0023), 4, this.reflCapacity - 4);
    this.tap2R = clamp(Math.floor(sampleRate * 0.0037), 4, this.reflCapacity - 4);
    this.tap3R = clamp(Math.floor(sampleRate * 0.0052), 4, this.reflCapacity - 4);
    this.tap4R = clamp(Math.floor(sampleRate * 0.0071), 4, this.reflCapacity - 4);

    this.reflLpCoeff = clamp(1.0 - Math.exp((-2.0 * Math.PI * 3800.0) / sampleRate), 0.001, 0.999);
    this.bassLpCoeff = clamp(1.0 - Math.exp((-2.0 * Math.PI * 135.0) / sampleRate), 0.001, 0.999);
    this.maxItdSec = (this.headRadiusM / this.speedOfSound) * (Math.PI / 2.0 + 1.0);
    this.sampleSmoothCoeff = 1.0 - Math.exp(-1.0 / (sampleRate * 0.012));
    this.fadeCoeff = 1.0 - Math.exp(-1.0 / (sampleRate * 0.024));
    this.dcCoeff = 1.0 - (2.0 * Math.PI * 12.0) / sampleRate;
  }

  updateParams(newParams: Binaural16DParams): void {
    this.params = newParams;
  }

  updateReverbParams(newReverb: ReverbParams): void {
    this.reverb.updateParams(newReverb);
  }

  updateLosslessParams(newLossless: LosslessParams): void {
    this.lossless.updateParams(newLossless);
  }

  setPaused(isPaused: boolean): void {
    this.paused = isPaused;
  }

  resetState(): void {
    this.midDelayBuf.fill(0);
    this.sideDelayBuf.fill(0);
    this.bassDelayBufL.fill(0);
    this.bassDelayBufR.fill(0);
    this.reflBufL.fill(0);
    this.reflBufR.fill(0);
    this.writeIdx = 0;
    this.reflWriteIdx = 0;
    this.reflLpL = 0.0;
    this.reflLpR = 0.0;
    this.bassLpL = 0.0;
    this.bassLpR = 0.0;
    this.shadowL.reset();
    this.shadowR.reset();
    this.shadowSideL.reset();
    this.shadowSideR.reset();
    this.pinnaFrontBackL.reset();
    this.pinnaFrontBackR.reset();
    this.pinnaElevL.reset();
    this.pinnaElevR.reset();
    this.rearLpL.reset();
    this.rearLpR.reset();
    this.dcX1L = 0.0;
    this.dcY1L = 0.0;
    this.dcX1R = 0.0;
    this.dcY1R = 0.0;
    this.lossless.reset();
    this.reverb.reset();
    this.phaseRad = 0.0;
    this.smoothAzimuth = 0.0;
    this.smoothElevation = 0.0;
    this.smoothWet = this.params.enabled ? 1.0 : 0.0;
    this.ctrlCounter = 0;
    this.currentItdSamplesL = this.baseDelay;
    this.currentItdSamplesR = this.baseDelay;
    this.currentItdSamplesSideL = this.baseDelay;
    this.currentItdSamplesSideR = this.baseDelay;
    this.smoothItdL = this.baseDelay;
    this.smoothItdR = this.baseDelay;
    this.smoothItdSideL = this.baseDelay;
    this.smoothItdSideR = this.baseDelay;
    this.nearGainL = 1.0;
    this.nearGainR = 1.0;
    this.smoothGainL = 1.0;
    this.smoothGainR = 1.0;
    this.fadeGain = 0.0;
    this.meterPeakL = 0;
    this.meterPeakR = 0;
    this.telemetryCounter = 0;
  }

  getTelemetry(): BinauralTelemetry {
    return this.latestTelemetry;
  }

  processStereoBuffers(
    inL: Float32Array,
    inR: Float32Array,
    outL: Float32Array,
    outR: Float32Array,
    frameCount: number,
  ): void {
    if (frameCount <= 0) return;

    const p = this.params;
    const targetWet = p.enabled ? 1.0 : 0.0;
    const targetFade = this.paused ? 0.0 : 1.0;
    const depth = clamp(p.depth, 0.0, 1.0);
    const shadowAmount = clamp(p.headShadow, 0.0, 1.0);
    const extMix = clamp(p.externalization, 0.0, 1.0) * 0.06;
    const bassAnchor = clamp(p.bassWarmth, 0.0, 1.0);
    const stereoW = clamp(p.stereoWidth, 0.0, 1.0);
    const makeup = clamp(p.outputGain, 0.4, 1.45);
    const dPhase = (2.0 * Math.PI * clamp(p.speedHz, 0.02, 0.55)) / this.sampleRate;

    let localPeakL = 0;
    let localPeakR = 0;

    for (let i = 0; i < frameCount; i++) {
      const rawL = inL[i];
      const rawR = inR[i];

      this.lossless.processStereo(rawL, rawR, this.losslessOut);
      const dryL = this.losslessOut[0];
      const dryR = this.losslessOut[1];

      if (!this.paused) {
        this.phaseRad += dPhase;
        if (this.phaseRad >= 2.0 * Math.PI) this.phaseRad -= 2.0 * Math.PI;
      }

      this.smoothWet += (targetWet - this.smoothWet) * this.fadeCoeff;
      this.fadeGain += (targetFade - this.fadeGain) * this.fadeCoeff;

      if (this.ctrlCounter <= 0) {
        this.ctrlCounter = 32;
        const [targetAz, targetEl] = this.computeTrajectory(p, this.phaseRad);
        const azDiff = wrapAngleRad(targetAz - this.smoothAzimuth);
        this.smoothAzimuth = wrapAngleRad(this.smoothAzimuth + azDiff * 0.14);
        this.smoothElevation += (targetEl - this.smoothElevation) * 0.12;

        this.updateHrtfCoefficients(
          this.smoothAzimuth,
          this.smoothElevation,
          depth,
          shadowAmount,
          stereoW,
        );
      }
      this.ctrlCounter--;

      this.smoothItdL += (this.currentItdSamplesL - this.smoothItdL) * this.sampleSmoothCoeff;
      this.smoothItdR += (this.currentItdSamplesR - this.smoothItdR) * this.sampleSmoothCoeff;
      this.smoothItdSideL += (this.currentItdSamplesSideL - this.smoothItdSideL) * this.sampleSmoothCoeff;
      this.smoothItdSideR += (this.currentItdSamplesSideR - this.smoothItdSideR) * this.sampleSmoothCoeff;
      this.smoothGainL += (this.nearGainL - this.smoothGainL) * this.sampleSmoothCoeff;
      this.smoothGainR += (this.nearGainR - this.smoothGainR) * this.sampleSmoothCoeff;

      this.bassLpL += this.bassLpCoeff * (dryL - this.bassLpL);
      this.bassLpR += this.bassLpCoeff * (dryR - this.bassLpR);
      const highL = dryL - this.bassLpL;
      const highR = dryR - this.bassLpR;

      const midHigh = (highL + highR) * 0.5;
      const sideHigh = (highL - highR) * 0.5 * (0.45 + 0.75 * stereoW);

      this.midDelayBuf[this.writeIdx] = midHigh;
      this.sideDelayBuf[this.writeIdx] = sideHigh;
      this.bassDelayBufL[this.writeIdx] = this.bassLpL;
      this.bassDelayBufR[this.writeIdx] = this.bassLpR;

      const midAtL = this.readHermite(this.midDelayBuf, this.writeIdx, this.smoothItdL);
      const midAtR = this.readHermite(this.midDelayBuf, this.writeIdx, this.smoothItdR);
      const sideAtL = this.readHermite(this.sideDelayBuf, this.writeIdx, this.smoothItdSideL);
      const sideAtR = this.readHermite(this.sideDelayBuf, this.writeIdx, this.smoothItdSideR);
      const alignedBassIdx = (this.writeIdx - 48) & this.delayMask;
      const alignedBassL = this.bassDelayBufL[alignedBassIdx];
      const alignedBassR = this.bassDelayBufR[alignedBassIdx];

      this.writeIdx = (this.writeIdx + 1) & this.delayMask;

      let earL =
        this.shadowL.process(midAtL) * this.smoothGainL +
        this.shadowSideL.process(sideAtL) * 0.88;
      let earR =
        this.shadowR.process(midAtR) * this.smoothGainR -
        this.shadowSideR.process(sideAtR) * 0.88;

      earL = this.pinnaFrontBackL.process(earL);
      earR = this.pinnaFrontBackR.process(earR);
      earL = this.pinnaElevL.process(earL);
      earR = this.pinnaElevR.process(earR);

      earL = this.rearLpL.process(earL);
      earR = this.rearLpR.process(earR);

      const bassPan = Math.sin(this.smoothAzimuth) * 0.28 * depth;
      const bassGainL = clamp(1.0 - bassPan, 0.65, 1.25);
      const bassGainR = clamp(1.0 + bassPan, 0.65, 1.25);
      const bassMixL = alignedBassL * (bassAnchor + (1.0 - bassAnchor) * bassGainL);
      const bassMixR = alignedBassR * (bassAnchor + (1.0 - bassAnchor) * bassGainR);

      let wetL = earL + bassMixL;
      let wetR = earR + bassMixR;

      if (extMix > 0.001) {
        this.reflBufL[this.reflWriteIdx] = wetL * 0.72 + wetR * 0.28;
        this.reflBufR[this.reflWriteIdx] = wetR * 0.72 + wetL * 0.28;

        const rawReflL =
          this.reflBufR[(this.reflWriteIdx - this.tap1L) & this.reflMask] * 0.42 +
          this.reflBufL[(this.reflWriteIdx - this.tap2L) & this.reflMask] * 0.28 +
          this.reflBufR[(this.reflWriteIdx - this.tap3L) & this.reflMask] * 0.19 +
          this.reflBufL[(this.reflWriteIdx - this.tap4L) & this.reflMask] * 0.11;

        const rawReflR =
          this.reflBufL[(this.reflWriteIdx - this.tap1R) & this.reflMask] * 0.42 +
          this.reflBufR[(this.reflWriteIdx - this.tap2R) & this.reflMask] * 0.28 +
          this.reflBufL[(this.reflWriteIdx - this.tap3R) & this.reflMask] * 0.19 +
          this.reflBufR[(this.reflWriteIdx - this.tap4R) & this.reflMask] * 0.11;

        this.reflWriteIdx = (this.reflWriteIdx + 1) & this.reflMask;

        this.reflLpL += this.reflLpCoeff * (rawReflL - this.reflLpL);
        this.reflLpR += this.reflLpCoeff * (rawReflR - this.reflLpR);

        wetL += this.reflLpL * extMix;
        wetR += this.reflLpR * extMix;
      } else {
        this.reflLpL = 0.0;
        this.reflLpR = 0.0;
      }

      const cleanL = wetL - this.dcX1L + this.dcCoeff * this.dcY1L;
      this.dcX1L = wetL;
      this.dcY1L = cleanL;
      const cleanR = wetR - this.dcX1R + this.dcCoeff * this.dcY1R;
      this.dcX1R = wetR;
      this.dcY1R = cleanR;

      const spatialL = dryL * (1.0 - this.smoothWet) + cleanL * this.smoothWet;
      const spatialR = dryR * (1.0 - this.smoothWet) + cleanR * this.smoothWet;

      this.reverb.processStereo(spatialL, spatialR, this.reverbOut);

      const mixedL = this.reverbOut[0] * makeup * this.fadeGain;
      const mixedR = this.reverbOut[1] * makeup * this.fadeGain;

      const limitedL = this.softLimit(mixedL);
      const limitedR = this.softLimit(mixedR);

      const absL = Math.abs(limitedL);
      const absR = Math.abs(limitedR);
      if (absL > localPeakL) localPeakL = absL;
      if (absR > localPeakR) localPeakR = absR;

      outL[i] = limitedL;
      outR[i] = limitedR;
    }

    this.meterPeakL = clamp(Math.max(localPeakL, this.meterPeakL * 0.86), 0, 1);
    this.meterPeakR = clamp(Math.max(localPeakR, this.meterPeakR * 0.86), 0, 1);

    this.telemetryCounter += frameCount;
    if (this.telemetryCounter >= this.sampleRate / 45) {
      this.telemetryCounter = 0;
      const azDeg = (this.smoothAzimuth * 180.0) / Math.PI;
      const elDeg = (this.smoothElevation * 180.0) / Math.PI;
      const itdUs = this.computeItdSec(this.smoothAzimuth * p.depth) * 1_000_000.0;
      this.latestTelemetry = {
        azimuthDeg: azDeg,
        elevationDeg: elDeg,
        itdMicros: itdUs,
        leftLevel: this.meterPeakL,
        rightLevel: this.meterPeakR,
        positionLabel: describeAngle(azDeg, elDeg),
        isSilentDrmWarning: false,
      };
    }
  }

  private computeTrajectory(p: Binaural16DParams, phi: number): [number, number] {
    const elRangeRad = (42.0 * clamp(p.elevationRange, 0.0, 1.0) * Math.PI) / 180.0;
    switch (p.pattern) {
      case MotionPattern.ORBIT_360:
        return [wrapAngleRad(phi), Math.sin(phi * 2.0) * elRangeRad * 0.45];
      case MotionPattern.SPIRAL_3D:
        return [wrapAngleRad(phi), Math.sin(phi * 0.5) * elRangeRad * 1.15];
      case MotionPattern.FIGURE_8:
        return [Math.sin(phi) * (Math.PI * 0.88), Math.sin(phi * 2.0) * elRangeRad * 0.72];
      case MotionPattern.CROSS_WAVE:
        return [Math.sin(phi) * (Math.PI * 0.62), Math.cos(phi * 2.0) * elRangeRad * 0.34];
    }
  }

  private updateHrtfCoefficients(
    azimuthRad: number,
    elevationRad: number,
    depth: number,
    shadowAmount: number,
    _stereoWidth: number,
  ): void {
    const effAz = azimuthRad * (0.28 + 0.72 * depth);
    const effEl = elevationRad * (0.35 + 0.65 * depth);

    const itdSec = this.computeItdSec(effAz);
    const halfItd = itdSec * this.sampleRate * 0.5;
    this.currentItdSamplesL = clamp(this.baseDelay + halfItd, 4.0, this.delayCapacity - 8.0);
    this.currentItdSamplesR = clamp(this.baseDelay - halfItd, 4.0, this.delayCapacity - 8.0);

    // Lock side ITD exactly to mid ITD so stereo vocals/instruments never split or chorus-double
    this.currentItdSamplesSideL = this.currentItdSamplesL;
    this.currentItdSamplesSideR = this.currentItdSamplesR;

    const sinAz = Math.sin(effAz);
    const alphaRight = 1.0 + 0.94 * shadowAmount * sinAz;
    const alphaLeft = 1.0 - 0.94 * shadowAmount * sinAz;

    const w0 = (2.0 * this.headRadiusM) / this.speedOfSound;
    this.shadowL.configure(clamp(alphaLeft, 0.12, 1.88), w0, this.sampleRate);
    this.shadowR.configure(clamp(alphaRight, 0.12, 1.88), w0, this.sampleRate);

    this.shadowSideL.configure(clamp(1.0 - 0.65 * shadowAmount * sinAz, 0.18, 1.82), w0, this.sampleRate);
    this.shadowSideR.configure(clamp(1.0 + 0.65 * shadowAmount * sinAz, 0.18, 1.82), w0, this.sampleRate);

    const cosAz = Math.cos(effAz);
    const ildDb = 4.4 * shadowAmount * depth * sinAz;
    const rearProxDb = cosAz < 0.0 ? cosAz * 1.35 * depth : cosAz * 0.45 * depth;
    this.nearGainR = dbToLin(ildDb + rearProxDb);
    this.nearGainL = dbToLin(-ildDb + rearProxDb);

    const fbDb = (cosAz >= 0.0 ? cosAz * 3.2 : cosAz * 7.8) * depth;
    const fbFreq = cosAz >= 0.0 ? 3250.0 : 2700.0;
    const fbQ = cosAz >= 0.0 ? 0.95 : 1.45;
    this.pinnaFrontBackL.setPeaking(fbFreq, fbQ, fbDb, this.sampleRate);
    this.pinnaFrontBackR.setPeaking(fbFreq, fbQ, fbDb, this.sampleRate);

    const sinEl = Math.sin(effEl);
    const elevDb = sinEl * 5.8 * depth;
    this.pinnaElevL.setHighShelf(6600.0, 0.72, elevDb, this.sampleRate);
    this.pinnaElevR.setHighShelf(6600.0, 0.72, elevDb, this.sampleRate);

    const rearAmt = Math.max(0.0, -cosAz) * depth * (0.58 + 0.42 * shadowAmount);
    const rearCutoff = 18_500.0 - rearAmt * 13_700.0;
    this.rearLpL.setCutoff(rearCutoff, this.sampleRate);
    this.rearLpR.setCutoff(rearCutoff, this.sampleRate);
  }

  private computeItdSec(azimuthRad: number): number {
    const wrapped = wrapAngleRad(azimuthRad);
    const absA = Math.abs(wrapped);
    const lateral = absA <= Math.PI * 0.5 ? absA : Math.PI - absA;
    const raw = (this.headRadiusM / this.speedOfSound) * (lateral + Math.sin(lateral));
    const sign = wrapped >= 0.0 ? 1.0 : -1.0;
    return clamp(sign * raw, -this.maxItdSec, this.maxItdSec);
  }

  private readHermite(buf: Float32Array, writePos: number, delaySamples: number): number {
    const intDelay = Math.floor(delaySamples);
    const frac = delaySamples - intDelay;
    // Order samples from newer (idx0) to older (idx3) so frac in [0,1) interpolates
    // smoothly forward in delay from y1 (intDelay) toward y2 (intDelay + 1)
    const idx0 = (writePos - intDelay + 1) & this.delayMask;
    const idx1 = (writePos - intDelay) & this.delayMask;
    const idx2 = (writePos - intDelay - 1) & this.delayMask;
    const idx3 = (writePos - intDelay - 2) & this.delayMask;

    const y0 = buf[idx0];
    const y1 = buf[idx1];
    const y2 = buf[idx2];
    const y3 = buf[idx3];

    const c0 = y1;
    const c1 = 0.5 * (y2 - y0);
    const c2 = y0 - 2.5 * y1 + 2.0 * y2 - 0.5 * y3;
    const c3 = 0.5 * (y3 - y0) + 1.5 * (y1 - y2);
    return ((c3 * frac + c2) * frac + c1) * frac + c0;
  }

  private softLimit(x: number): number {
    if (Math.abs(x) <= 0.80) return x;
    return Math.tanh(x * 0.92) / Math.tanh(1.0);
  }
}

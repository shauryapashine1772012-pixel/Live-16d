import { type ReverbParams } from './models';

class CombFilter {
  private readonly buffer: Float32Array;
  private idx = 0;
  private filterStore = 0.0;

  constructor(size: number) {
    this.buffer = new Float32Array(size);
  }

  process(input: number, feedback: number, damp: number): number {
    const out = this.buffer[this.idx];
    this.filterStore = out * (1.0 - damp) + this.filterStore * damp;
    this.buffer[this.idx] = input + this.filterStore * feedback;
    this.idx++;
    if (this.idx >= this.buffer.length) this.idx = 0;
    return out;
  }

  reset(): void {
    this.buffer.fill(0);
    this.idx = 0;
    this.filterStore = 0.0;
  }
}

class AllPassFilter {
  private readonly buffer: Float32Array;
  private idx = 0;

  constructor(size: number) {
    this.buffer = new Float32Array(size);
  }

  process(input: number, coeff: number): number {
    const bufOut = this.buffer[this.idx];
    const out = -coeff * input + bufOut;
    this.buffer[this.idx] = input + coeff * out;
    this.idx++;
    if (this.idx >= this.buffer.length) this.idx = 0;
    return out;
  }

  reset(): void {
    this.buffer.fill(0);
    this.idx = 0;
  }
}

function clamp(v: number, min: number, max: number): number {
  return v < min ? min : v > max ? max : v;
}

/**
 * Exact TypeScript port of LightweightReverb.kt:
 * Pre-delay ring buffer, adjustable high-pass low cut, 4 stereo-spread damped comb
 * filters per channel, 2 series all-pass diffusers, gentle tail chorus modulation,
 * stereo width spread, and smooth click-free parameter ramping.
 */
export class LightweightReverb {
  private readonly sampleRate: number;
  private readonly combL: CombFilter[];
  private readonly combR: CombFilter[];
  private readonly allPassL: AllPassFilter[];
  private readonly allPassR: AllPassFilter[];

  private readonly maxPreDelay: number;
  private readonly preDelayBufL: Float32Array;
  private readonly preDelayBufR: Float32Array;
  private preWriteIdx = 0;

  private readonly modBufSize: number;
  private readonly modBufL: Float32Array;
  private readonly modBufR: Float32Array;
  private modWriteIdx = 0;
  private modPhase = 0.0;
  private readonly modPhaseInc: number;

  private hpX1L = 0.0;
  private hpY1L = 0.0;
  private hpX1R = 0.0;
  private hpY1R = 0.0;
  private hpCoeff: number;

  private smoothWet = 0.0;
  private smoothFeedback = 0.68;
  private smoothDamp = 0.35;
  private smoothWidth = 0.92;
  private smoothDiffusion = 0.52;
  private smoothModDepth = 0.22;
  private readonly smoothCoeff: number;

  private targetWet = 0.0;
  private targetFeedback = 0.68;
  private targetDamp = 0.35;
  private targetWidth = 0.92;
  private targetDiffusion = 0.52;
  private targetModDepth = 0.22;
  private targetLowCutHz = 160.0;
  private preDelaySamples: number;
  private ctrlCounter = 0;
  private buffersDirty = false;

  constructor(sampleRate = 48_000) {
    this.sampleRate = sampleRate;
    const srScale = sampleRate / 44_100.0;

    this.combL = [
      new CombFilter(Math.max(128, Math.floor(1116 * srScale))),
      new CombFilter(Math.max(128, Math.floor(1277 * srScale))),
      new CombFilter(Math.max(128, Math.floor(1422 * srScale))),
      new CombFilter(Math.max(128, Math.floor(1617 * srScale))),
    ];
    this.combR = [
      new CombFilter(Math.max(128, Math.floor(1139 * srScale))),
      new CombFilter(Math.max(128, Math.floor(1300 * srScale))),
      new CombFilter(Math.max(128, Math.floor(1445 * srScale))),
      new CombFilter(Math.max(128, Math.floor(1640 * srScale))),
    ];

    this.allPassL = [
      new AllPassFilter(Math.max(64, Math.floor(556 * srScale))),
      new AllPassFilter(Math.max(32, Math.floor(225 * srScale))),
    ];
    this.allPassR = [
      new AllPassFilter(Math.max(64, Math.floor(579 * srScale))),
      new AllPassFilter(Math.max(32, Math.floor(248 * srScale))),
    ];

    this.maxPreDelay = Math.max(512, Math.floor(sampleRate * 0.068));
    this.preDelayBufL = new Float32Array(this.maxPreDelay);
    this.preDelayBufR = new Float32Array(this.maxPreDelay);

    this.modBufSize = Math.max(256, Math.floor(sampleRate * 0.018));
    this.modBufL = new Float32Array(this.modBufSize);
    this.modBufR = new Float32Array(this.modBufSize);
    this.modPhaseInc = (2.0 * Math.PI * 0.58) / sampleRate;

    this.hpCoeff = Math.exp((-2.0 * Math.PI * 160.0) / sampleRate);
    this.smoothCoeff = 1.0 - Math.exp(-1.0 / (sampleRate * 0.025));
    this.preDelaySamples = clamp(Math.floor(sampleRate * 0.024), 1, this.maxPreDelay - 2);
  }

  updateParams(params: ReverbParams): void {
    if (!params.enabled || params.mix <= 0.001) {
      this.targetWet = 0.0;
      return;
    }
    this.targetWet = clamp(params.mix, 0.0, 0.85);
    this.targetFeedback = 0.48 + clamp(params.roomSize, 0.0, 1.0) * 0.36;
    this.targetDamp = 0.76 - clamp(params.tone, 0.0, 1.0) * 0.56;
    this.targetWidth = clamp(params.stereoWidth, 0.0, 1.0);
    this.targetDiffusion = 0.22 + clamp(params.diffusion, 0.0, 1.0) * 0.48;
    this.targetModDepth = clamp(params.modulation, 0.0, 1.0);
    this.targetLowCutHz = clamp(params.lowCutHz, 60.0, 340.0);
    this.preDelaySamples = clamp(
      Math.floor(this.sampleRate * (clamp(params.preDelayMs, 0.0, 48.0) / 1000.0)),
      1,
      this.maxPreDelay - 2,
    );
  }

  private clearBuffers(): void {
    for (const c of this.combL) c.reset();
    for (const c of this.combR) c.reset();
    for (const a of this.allPassL) a.reset();
    for (const a of this.allPassR) a.reset();
    this.preDelayBufL.fill(0);
    this.preDelayBufR.fill(0);
    this.modBufL.fill(0);
    this.modBufR.fill(0);
    this.preWriteIdx = 0;
    this.modWriteIdx = 0;
    this.hpX1L = 0.0;
    this.hpY1L = 0.0;
    this.hpX1R = 0.0;
    this.hpY1R = 0.0;
    this.buffersDirty = false;
  }

  reset(): void {
    this.clearBuffers();
    this.smoothWet = 0.0;
    this.smoothFeedback = this.targetFeedback;
    this.smoothDamp = this.targetDamp;
    this.smoothWidth = this.targetWidth;
    this.smoothDiffusion = this.targetDiffusion;
    this.smoothModDepth = this.targetModDepth;
    this.modPhase = 0.0;
    this.ctrlCounter = 0;
  }

  processStereo(inL: number, inR: number, outPair: Float64Array): void {
    this.smoothWet += (this.targetWet - this.smoothWet) * this.smoothCoeff;
    this.smoothFeedback += (this.targetFeedback - this.smoothFeedback) * this.smoothCoeff;
    this.smoothDamp += (this.targetDamp - this.smoothDamp) * this.smoothCoeff;
    this.smoothWidth += (this.targetWidth - this.smoothWidth) * this.smoothCoeff;
    this.smoothDiffusion += (this.targetDiffusion - this.smoothDiffusion) * this.smoothCoeff;
    this.smoothModDepth += (this.targetModDepth - this.smoothModDepth) * this.smoothCoeff;

    if (this.smoothWet < 0.0005 && this.targetWet < 0.0005) {
      if (this.buffersDirty) {
        this.clearBuffers();
      }
      outPair[0] = inL;
      outPair[1] = inR;
      return;
    }
    this.buffersDirty = true;

    if (this.ctrlCounter <= 0) {
      this.ctrlCounter = 64;
      this.hpCoeff = Math.exp((-2.0 * Math.PI * this.targetLowCutHz) / this.sampleRate);
    }
    this.ctrlCounter--;

    const hpL = this.hpCoeff * (this.hpY1L + inL - this.hpX1L);
    this.hpX1L = inL;
    this.hpY1L = hpL;

    const hpR = this.hpCoeff * (this.hpY1R + inR - this.hpX1R);
    this.hpX1R = inR;
    this.hpY1R = hpR;

    const sendL = (hpL * 0.78 + hpR * 0.22) * 0.42;
    const sendR = (hpR * 0.78 + hpL * 0.22) * 0.42;

    this.preDelayBufL[this.preWriteIdx] = sendL;
    this.preDelayBufR[this.preWriteIdx] = sendR;

    let readIdx = this.preWriteIdx - this.preDelaySamples;
    if (readIdx < 0) readIdx += this.maxPreDelay;
    const delayedL = this.preDelayBufL[readIdx];
    const delayedR = this.preDelayBufR[readIdx];

    this.preWriteIdx++;
    if (this.preWriteIdx >= this.maxPreDelay) this.preWriteIdx = 0;

    const fb = this.smoothFeedback;
    const damp = this.smoothDamp;
    const diffCoeff = this.smoothDiffusion;

    let wetL = 0.0;
    let wetR = 0.0;
    for (let i = 0; i < 4; i++) {
      wetL += this.combL[i].process(delayedL, fb, damp);
      wetR += this.combR[i].process(delayedR, fb, damp);
    }
    // Normalize 4 parallel comb filters so wet tail never spikes 4x over dry audio
    wetL *= 0.25;
    wetR *= 0.25;

    wetL = this.allPassL[1].process(this.allPassL[0].process(wetL, diffCoeff), diffCoeff);
    wetR = this.allPassR[1].process(this.allPassR[0].process(wetR, diffCoeff), diffCoeff);

    // Pure single-tap gentle chorus modulation on tail (never self-mixed into a second echo)
    this.modBufL[this.modWriteIdx] = wetL;
    this.modBufR[this.modWriteIdx] = wetR;
    this.modPhase += this.modPhaseInc;
    if (this.modPhase >= 2.0 * Math.PI) this.modPhase -= 2.0 * Math.PI;

    const depthSamples = this.smoothModDepth * (this.sampleRate * 0.0009);
    if (depthSamples > 0.25) {
      const lfo = Math.sin(this.modPhase);
      const baseTap = this.sampleRate * 0.0018;
      const delayL = clamp(baseTap + lfo * depthSamples, 2.0, this.modBufSize - 4);
      const delayR = clamp(baseTap - lfo * depthSamples, 2.0, this.modBufSize - 4);
      wetL = this.readLinear(this.modBufL, this.modWriteIdx, delayL);
      wetR = this.readLinear(this.modBufR, this.modWriteIdx, delayR);
    }
    this.modWriteIdx++;
    if (this.modWriteIdx >= this.modBufSize) this.modWriteIdx = 0;

    const midW = (wetL + wetR) * 0.5;
    const sideW = (wetL - wetR) * 0.5 * (0.2 + this.smoothWidth * 1.0);
    const spreadL = midW + sideW;
    const spreadR = midW - sideW;

    const dryGain = 1.0 - this.smoothWet * 0.22;
    const wetGain = this.smoothWet * 0.62;
    outPair[0] = inL * dryGain + spreadL * wetGain;
    outPair[1] = inR * dryGain + spreadR * wetGain;
  }

  private readLinear(buf: Float32Array, writePos: number, delaySamples: number): number {
    const intD = Math.floor(delaySamples);
    const frac = delaySamples - intD;
    let i0 = writePos - intD;
    while (i0 < 0) i0 += buf.length;
    let i1 = i0 - 1;
    if (i1 < 0) i1 += buf.length;
    const y0 = buf[i0];
    const y1 = buf[i1];
    return y0 + (y1 - y0) * frac;
  }
}

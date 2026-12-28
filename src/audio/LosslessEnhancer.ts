import { type LosslessParams } from './models';

class Biquad {
  private b0 = 1.0;
  private b1 = 0.0;
  private b2 = 0.0;
  private a1 = 0.0;
  private a2 = 0.0;
  private z1 = 0.0;
  private z2 = 0.0;

  setPeaking(freqHz: number, q: number, gainDb: number, sr: number): void {
    const a = Math.pow(10, gainDb / 40.0);
    const clampedFreq = Math.min(Math.max(freqHz, 40.0), sr * 0.45);
    const omega = (2.0 * Math.PI * clampedFreq) / sr;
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

  setLowShelf(freqHz: number, q: number, gainDb: number, sr: number): void {
    const a = Math.pow(10, gainDb / 40.0);
    const clampedFreq = Math.min(Math.max(freqHz, 30.0), sr * 0.45);
    const omega = (2.0 * Math.PI * clampedFreq) / sr;
    const sinW = Math.sin(omega);
    const cosW = Math.cos(omega);
    const alpha = sinW / (2.0 * Math.max(q, 0.1));
    const twoSqrtAAlpha = 2.0 * Math.sqrt(a) * alpha;

    const a0 = (a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha;
    const inv = 1.0 / a0;
    this.b0 = (a * ((a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha)) * inv;
    this.b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cosW)) * inv;
    this.b2 = (a * ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha)) * inv;
    this.a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cosW)) * inv;
    this.a2 = ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha) * inv;
  }

  setHighShelf(freqHz: number, q: number, gainDb: number, sr: number): void {
    const a = Math.pow(10, gainDb / 40.0);
    const clampedFreq = Math.min(Math.max(freqHz, 400.0), sr * 0.45);
    const omega = (2.0 * Math.PI * clampedFreq) / sr;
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

function clamp01(v: number): number {
  return v < 0 ? 0 : v > 1 ? 1 : v;
}

/**
 * Exact TypeScript port of LosslessEnhancer.kt:
 * Sub-rumble HP cleanup, de-mud cut (~285 Hz), vocal presence lift (~2.95 kHz),
 * tight bass shelf (~88 Hz), air brilliance shelf (~10.8 kHz), gentle harmonic
 * exciter (~6.2 kHz), and phase-safe mid/side stereo detail widener.
 */
export class LosslessEnhancer {
  private readonly sampleRate: number;
  private targetEnabled = 0.0;
  private targetClarity = 0.60;
  private targetAir = 0.55;
  private targetBass = 0.50;
  private targetWidth = 0.45;

  private smoothEnabled = 0.0;
  private smoothWidth = 0.45;
  private readonly fadeCoeff: number;

  private subHpX1L = 0.0;
  private subHpY1L = 0.0;
  private subHpX1R = 0.0;
  private subHpY1R = 0.0;
  private readonly subHpCoeff: number;

  private readonly deMudL = new Biquad();
  private readonly deMudR = new Biquad();
  private readonly presenceL = new Biquad();
  private readonly presenceR = new Biquad();
  private readonly bassShelfL = new Biquad();
  private readonly bassShelfR = new Biquad();
  private readonly airShelfL = new Biquad();
  private readonly airShelfR = new Biquad();

  private excLpL = 0.0;
  private excLpR = 0.0;
  private readonly excLpCoeff: number;

  private ctrlCounter = 0;

  constructor(sampleRate = 48_000) {
    this.sampleRate = sampleRate;
    this.fadeCoeff = 1.0 - Math.exp(-1.0 / (sampleRate * 0.025));
    this.subHpCoeff = Math.exp((-2.0 * Math.PI * 28.0) / sampleRate);
    this.excLpCoeff = 1.0 - Math.exp((-2.0 * Math.PI * 6200.0) / sampleRate);
  }

  updateParams(params: LosslessParams): void {
    this.targetEnabled = params.enabled ? 1.0 : 0.0;
    this.targetClarity = clamp01(params.clarity);
    this.targetAir = clamp01(params.airSparkle);
    this.targetBass = clamp01(params.bassTightness);
    this.targetWidth = clamp01(params.wideDetail);
  }

  reset(): void {
    this.subHpX1L = 0.0;
    this.subHpY1L = 0.0;
    this.subHpX1R = 0.0;
    this.subHpY1R = 0.0;
    this.excLpL = 0.0;
    this.excLpR = 0.0;
    this.deMudL.reset();
    this.deMudR.reset();
    this.presenceL.reset();
    this.presenceR.reset();
    this.bassShelfL.reset();
    this.bassShelfR.reset();
    this.airShelfL.reset();
    this.airShelfR.reset();
    this.smoothEnabled = 0.0;
    this.ctrlCounter = 0;
  }

  processStereo(inL: number, inR: number, outPair: Float64Array): void {
    this.smoothEnabled += (this.targetEnabled - this.smoothEnabled) * this.fadeCoeff;
    this.smoothWidth += (this.targetWidth - this.smoothWidth) * this.fadeCoeff;

    if (this.smoothEnabled < 0.0005 && this.targetEnabled < 0.0005) {
      outPair[0] = inL;
      outPair[1] = inR;
      return;
    }

    if (this.ctrlCounter <= 0) {
      this.ctrlCounter = 64;
      const deMudDb = -(0.2 + this.targetClarity * 2.4);
      this.deMudL.setPeaking(285.0, 1.15, deMudDb, this.sampleRate);
      this.deMudR.setPeaking(285.0, 1.15, deMudDb, this.sampleRate);

      const presDb = 0.3 + this.targetClarity * 2.9;
      this.presenceL.setPeaking(2950.0, 0.95, presDb, this.sampleRate);
      this.presenceR.setPeaking(2950.0, 0.95, presDb, this.sampleRate);

      const bassDb = 0.2 + this.targetBass * 3.2;
      this.bassShelfL.setLowShelf(88.0, 0.72, bassDb, this.sampleRate);
      this.bassShelfR.setLowShelf(88.0, 0.72, bassDb, this.sampleRate);

      const airDb = 0.2 + this.targetAir * 3.6;
      this.airShelfL.setHighShelf(10800.0, 0.70, airDb, this.sampleRate);
      this.airShelfR.setHighShelf(10800.0, 0.70, airDb, this.sampleRate);
    }
    this.ctrlCounter--;

    const cleanL = this.subHpCoeff * (this.subHpY1L + inL - this.subHpX1L);
    this.subHpX1L = inL;
    this.subHpY1L = cleanL;

    const cleanR = this.subHpCoeff * (this.subHpY1R + inR - this.subHpX1R);
    this.subHpX1R = inR;
    this.subHpY1R = cleanR;

    let procL = this.airShelfL.process(
      this.presenceL.process(this.deMudL.process(this.bassShelfL.process(cleanL))),
    );
    let procR = this.airShelfR.process(
      this.presenceR.process(this.deMudR.process(this.bassShelfR.process(cleanR))),
    );

    this.excLpL += this.excLpCoeff * (procL - this.excLpL);
    this.excLpR += this.excLpCoeff * (procR - this.excLpR);
    const hiL = procL - this.excLpL;
    const hiR = procR - this.excLpR;
    const excAmt = this.targetAir * 0.14;
    if (excAmt > 0.002) {
      procL += (Math.tanh(hiL * 2.2) - hiL * 0.8) * excAmt;
      procR += (Math.tanh(hiR * 2.2) - hiR * 0.8) * excAmt;
    }

    const mid = (procL + procR) * 0.5;
    const side = (procL - procR) * 0.5 * (1.0 + this.smoothWidth * 0.34);
    const wetL = (mid + side) * 0.96;
    const wetR = (mid - side) * 0.96;

    outPair[0] = inL * (1.0 - this.smoothEnabled) + wetL * this.smoothEnabled;
    outPair[1] = inR * (1.0 - this.smoothEnabled) + wetR * this.smoothEnabled;
  }
}

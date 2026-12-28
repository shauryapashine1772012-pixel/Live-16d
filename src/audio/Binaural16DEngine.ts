import { Binaural16DProcessor } from './Binaural16DProcessor';
import {
  DEFAULT_BINAURAL_PARAMS,
  DEFAULT_LOSSLESS_PARAMS,
  DEFAULT_REVERB_PARAMS,
  DEFAULT_SONG_STATE,
  DEFAULT_TELEMETRY,
  type Binaural16DParams,
  type BinauralTelemetry,
  type LosslessParams,
  type ReverbParams,
  type SongPlaybackState,
} from './models';

export interface EngineCallbacks {
  onSongStateChange: (state: SongPlaybackState) => void;
  onTestPlayingChange: (playing: boolean) => void;
  onCaptureStateChange: (
    active: boolean,
    paused: boolean,
    statusText: string,
    drmSilentHint: boolean,
  ) => void;
}

const CHORDS = [
  [220.0, 261.63, 329.63, 392.0], // Am7
  [174.61, 220.0, 261.63, 329.63], // Fmaj7
  [261.63, 329.63, 392.0, 493.88], // Cmaj7
  [196.0, 246.94, 293.66, 392.0], // G6
];
const BASS_ROOTS = [55.0, 43.65, 65.41, 49.0];
const ARP_ORDER = [0, 2, 1, 3, 2, 3, 1, 0];

/**
 * Real-time Web Audio engine wrapping Binaural16DProcessor.
 * Zero dry doubling: every audio source (My Song, Test 16D, Live Capture)
 * flows 100% through the Binaural16DProcessor DSP node before reaching destination.
 */
export class Binaural16DEngine {
  private audioCtx: AudioContext | null = null;
  private scriptNode: ScriptProcessorNode | null = null;
  private processor: Binaural16DProcessor = new Binaural16DProcessor(48_000);

  private binauralParams: Binaural16DParams = { ...DEFAULT_BINAURAL_PARAMS };
  private reverbParams: ReverbParams = { ...DEFAULT_REVERB_PARAMS };
  private losslessParams: LosslessParams = { ...DEFAULT_LOSSLESS_PARAMS };

  // Source nodes
  private audioEl: HTMLAudioElement | null = null;
  private mediaElSource: MediaElementAudioSourceNode | null = null;
  private currentObjectUrl: string | null = null;
  private songState: SongPlaybackState = { ...DEFAULT_SONG_STATE };

  private testPlaying = false;
  private testSampleIndex = 0;
  private padPhases = [0, 0, 0, 0];
  private subPhase = 0;
  private kickPhase = 0;
  private arpPhase = 0;
  private hatNoiseState = 1234567;

  private captureStream: MediaStream | null = null;
  private captureSource: MediaStreamAudioSourceNode | null = null;
  private captureActive = false;
  private capturePaused = false;
  private captureSilentMs = 0;
  private captureDrmHint = false;

  // Scratch buffers for DSP (512 samples ≈ 10.7 ms @ 48 kHz for crisp zero-slapback playback)
  private readonly bufferSize = 512;
  private scratchInL = new Float32Array(512);
  private scratchInR = new Float32Array(512);
  private mediaElConnected = false;
  private disposed = false;
  private songLoadId = 0;

  private callbacks: EngineCallbacks;

  constructor(callbacks: EngineCallbacks) {
    this.callbacks = callbacks;
  }

  private ensureAudioContext(): AudioContext {
    if (!this.audioCtx) {
      const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
      this.audioCtx = new AudioCtx({ latencyHint: 'interactive' });
      this.processor = new Binaural16DProcessor(this.audioCtx.sampleRate);
      this.processor.updateParams(this.binauralParams);
      this.processor.updateReverbParams(this.reverbParams);
      this.processor.updateLosslessParams(this.losslessParams);

      this.scriptNode = this.audioCtx.createScriptProcessor(this.bufferSize, 2, 2);
      this.scriptNode.onaudioprocess = (event: AudioProcessingEvent) => {
        const outL = event.outputBuffer.getChannelData(0);
        const outR = event.outputBuffer.getChannelData(1);
        const frames = outL.length;

        if (this.disposed || !this.audioCtx) {
          outL.fill(0);
          outR.fill(0);
          return;
        }

        const songActive = this.songState.isPlaying && !this.audioEl?.paused;
        const captureLive = this.captureActive && !this.capturePaused;
        if (!this.testPlaying && !songActive && !captureLive) {
          outL.fill(0);
          outR.fill(0);
          return;
        }

        if (this.scratchInL.length < frames) {
          this.scratchInL = new Float32Array(frames);
          this.scratchInR = new Float32Array(frames);
        }

        if (this.testPlaying) {
          this.fillTestSynth(this.scratchInL, this.scratchInR, frames, this.audioCtx.sampleRate);
        } else {
          const inL = event.inputBuffer.getChannelData(0);
          const inR = event.inputBuffer.numberOfChannels > 1 ? event.inputBuffer.getChannelData(1) : inL;
          this.scratchInL.set(inL);
          this.scratchInR.set(inR);

          if (captureLive) {
            let energy = 0;
            for (let i = 0; i < frames; i += 8) {
              energy += Math.abs(inL[i]) + Math.abs(inR[i]);
            }
            const avg = energy / (frames / 4);
            if (avg < 0.0008) {
              this.captureSilentMs += (frames / this.audioCtx.sampleRate) * 1000;
              if (this.captureSilentMs > 2800 && !this.captureDrmHint) {
                this.captureDrmHint = true;
                this.callbacks.onCaptureStateChange(
                  true,
                  false,
                  'Waiting for capturable audio...',
                  true,
                );
              }
            } else {
              this.captureSilentMs = 0;
              if (this.captureDrmHint) {
                this.captureDrmHint = false;
                this.callbacks.onCaptureStateChange(
                  true,
                  false,
                  'Live 16D capture active',
                  false,
                );
              }
            }
          }
        }

        this.processor.processStereoBuffers(
          this.scratchInL,
          this.scratchInR,
          outL,
          outR,
          frames,
        );
      };
      this.scriptNode.connect(this.audioCtx.destination);
    }

    if (this.audioCtx.state === 'suspended') {
      void this.audioCtx.resume();
    }
    return this.audioCtx;
  }

  private fillTestSynth(outL: Float32Array, outR: Float32Array, frames: number, sr: number): void {
    const bpm = 116.0;
    const beatSamples = (sr * 60.0) / bpm;

    for (let i = 0; i < frames; i++) {
      const tBeats = this.testSampleIndex / beatSamples;
      const barIndex = Math.floor(tBeats / 4.0) % CHORDS.length;
      const beatInBar = tBeats % 4.0;
      const beatFrac = tBeats % 1.0;
      const eighthIdx = Math.floor(tBeats * 2.0) % ARP_ORDER.length;
      const eighthFrac = (tBeats * 2.0) % 1.0;

      const chord = CHORDS[barIndex];

      // Warm velvety stereo pad
      let padL = 0.0;
      let padR = 0.0;
      const padEnv = 0.78 + 0.22 * Math.sin(2.0 * Math.PI * (beatInBar / 4.0));
      for (let n = 0; n < chord.length; n++) {
        this.padPhases[n] += (2.0 * Math.PI * chord[n]) / sr;
        if (this.padPhases[n] > 2.0 * Math.PI) this.padPhases[n] -= 2.0 * Math.PI;
        const ph = this.padPhases[n];
        const voice = Math.sin(ph) * 0.65 + Math.sin(ph * 2.0) * 0.16;
        if (n % 2 === 0) {
          padL += voice * 0.85;
          padR += voice * 0.45;
        } else {
          padL += voice * 0.45;
          padR += voice * 0.85;
        }
      }
      padL *= 0.085 * padEnv;
      padR *= 0.085 * padEnv;

      // Deep sub-bass groove
      const subFreq = BASS_ROOTS[barIndex];
      this.subPhase += (2.0 * Math.PI * subFreq) / sr;
      if (this.subPhase > 2.0 * Math.PI) this.subPhase -= 2.0 * Math.PI;
      const bassPulse = Math.exp(-beatFrac * 2.6) * 0.55 + 0.45;
      const sub = Math.sin(this.subPhase) * 0.24 * bassPulse;

      // Soft studio kick on every beat
      const kickEnv = Math.exp(-beatFrac * 18.0);
      const kickHz = 48.0 + 108.0 * Math.exp(-beatFrac * 34.0);
      this.kickPhase += (2.0 * Math.PI * kickHz) / sr;
      if (this.kickPhase > 2.0 * Math.PI) this.kickPhase -= 2.0 * Math.PI;
      const kick = Math.sin(this.kickPhase) * kickEnv * 0.30;

      // Crisp single-voice vocal-range plucked arpeggio (zero chorus/doubling)
      const arpFreq = chord[ARP_ORDER[eighthIdx]] * 2.0;
      this.arpPhase += (2.0 * Math.PI * arpFreq) / sr;
      if (this.arpPhase > 2.0 * Math.PI) this.arpPhase -= 2.0 * Math.PI;
      const arpEnv = Math.exp(-eighthFrac * 7.2) * (1.0 - Math.exp(-eighthFrac * 140.0));
      const pluck =
        (Math.sin(this.arpPhase) * 0.72 +
          Math.sin(this.arpPhase * 2.0) * 0.2 +
          Math.sin(this.arpPhase * 3.0) * 0.08) *
        arpEnv *
        0.21;
      const pluckL = pluck;
      const pluckR = pluck;

      // Airy hi-hat tick
      const offBeatFrac = (tBeats + 0.5) % 1.0;
      this.hatNoiseState = (Math.imul(this.hatNoiseState, 1664525) + 1013904223) | 0;
      const noise = ((this.hatNoiseState >>> 16) / 32768.0) - 1.0;
      const hatEnv = Math.exp(-offBeatFrac * 42.0);
      const hat = noise * hatEnv * 0.055;

      outL[i] = Math.tanh((padL + sub + kick + pluckL + hat) * 1.05);
      outR[i] = Math.tanh((padR + sub + kick + pluckR + hat) * 1.05);
      this.testSampleIndex++;
    }
  }

  updateBinauralParams(params: Binaural16DParams): void {
    this.binauralParams = params;
    this.processor.updateParams(params);
  }

  updateReverbParams(params: ReverbParams): void {
    this.reverbParams = params;
    this.processor.updateReverbParams(params);
  }

  updateLosslessParams(params: LosslessParams): void {
    this.losslessParams = params;
    this.processor.updateLosslessParams(params);
  }

  getTelemetry(): BinauralTelemetry {
    return this.audioCtx ? this.processor.getTelemetry() : DEFAULT_TELEMETRY;
  }

  // --- Song Player ---

  selectSongFile(file: File): void {
    this.stopTestAudio();
    this.stopLiveCapture();

    const ctx = this.ensureAudioContext();
    if (!this.audioEl) {
      this.audioEl = new Audio();
      this.audioEl.crossOrigin = 'anonymous';
      this.audioEl.loop = this.songState.isLooping;
      this.audioEl.preload = 'auto';

      this.mediaElSource = ctx.createMediaElementSource(this.audioEl);
      this.mediaElSource.connect(this.scriptNode!);
      this.mediaElConnected = true;

      this.audioEl.addEventListener('timeupdate', () => {
        if (!this.audioEl) return;
        this.emitSongState({
          positionMs: Math.floor(this.audioEl.currentTime * 1000),
          durationMs: Number.isFinite(this.audioEl.duration)
            ? Math.floor(this.audioEl.duration * 1000)
            : this.songState.durationMs,
        });
      });

      this.audioEl.addEventListener('loadedmetadata', () => {
        if (!this.audioEl) return;
        this.emitSongState({
          durationMs: Number.isFinite(this.audioEl.duration)
            ? Math.floor(this.audioEl.duration * 1000)
            : 0,
          isLoading: false,
          errorMessage: null,
        });
      });

      this.audioEl.addEventListener('ended', () => {
        if (!this.audioEl?.loop) {
          this.emitSongState({ isPlaying: false, positionMs: 0 });
        }
      });

      this.audioEl.addEventListener('error', () => {
        this.emitSongState({
          isPlaying: false,
          isLoading: false,
          errorMessage: 'Could not decode this audio file. Try MP3, WAV, M4A, FLAC, or OGG.',
        });
      });
    }

    if (this.mediaElSource && !this.mediaElConnected && this.scriptNode) {
      this.mediaElSource.connect(this.scriptNode);
      this.mediaElConnected = true;
    }

    if (this.currentObjectUrl) {
      URL.revokeObjectURL(this.currentObjectUrl);
    }
    this.currentObjectUrl = URL.createObjectURL(file);

    const displayTitle = file.name.replace(/\.[^/.]+$/, '') || 'Selected Song';
    this.audioEl.src = this.currentObjectUrl;
    this.audioEl.loop = this.songState.isLooping;
    this.processor.resetState();
    this.processor.setPaused(false);

    this.emitSongState({
      hasSong: true,
      title: displayTitle,
      isPlaying: true,
      isLoading: true,
      positionMs: 0,
      durationMs: 0,
      errorMessage: null,
    });

    const loadId = ++this.songLoadId;
    this.audioEl
      .play()
      .then(() => {
        if (this.disposed || loadId !== this.songLoadId) {
          this.audioEl?.pause();
          return;
        }
        this.emitSongState({ isPlaying: true, isLoading: false, errorMessage: null });
      })
      .catch((err: unknown) => {
        if (this.disposed || loadId !== this.songLoadId) return;
        const msg = err instanceof Error ? err.message : 'Playback blocked. Tap Play 16D.';
        this.emitSongState({ isPlaying: false, isLoading: false, errorMessage: msg });
      });
  }

  toggleSongPlayPause(): void {
    if (!this.audioEl || !this.songState.hasSong) return;
    this.stopTestAudio();
    this.stopLiveCapture();
    this.ensureAudioContext();

    if (this.mediaElSource && !this.mediaElConnected && this.scriptNode) {
      this.mediaElSource.connect(this.scriptNode);
      this.mediaElConnected = true;
    }

    if (this.audioEl.paused) {
      const loadId = ++this.songLoadId;
      this.processor.setPaused(false);
      this.audioEl
        .play()
        .then(() => {
          if (this.disposed || loadId !== this.songLoadId) {
            this.audioEl?.pause();
            return;
          }
          this.emitSongState({ isPlaying: true, errorMessage: null });
        })
        .catch(() => {
          if (this.disposed || loadId !== this.songLoadId) return;
          this.emitSongState({ isPlaying: false });
        });
    } else {
      this.songLoadId++;
      this.audioEl.pause();
      this.processor.setPaused(true);
      this.emitSongState({ isPlaying: false });
    }
  }

  seekSongTo(positionMs: number): void {
    if (!this.audioEl || !this.songState.hasSong) return;
    const clampedMs = Math.max(0, Math.min(positionMs, this.songState.durationMs || positionMs));
    this.audioEl.currentTime = clampedMs / 1000;
    this.emitSongState({ positionMs: clampedMs });
  }

  toggleSongLoop(): void {
    const nextLoop = !this.songState.isLooping;
    if (this.audioEl) {
      this.audioEl.loop = nextLoop;
    }
    this.emitSongState({ isLooping: nextLoop });
  }

  stopSongPlayback(): void {
    this.songLoadId++;
    if (this.audioEl && !this.audioEl.paused) {
      this.audioEl.pause();
    }
    if (this.mediaElSource && this.mediaElConnected) {
      try {
        this.mediaElSource.disconnect();
      } catch {
        // ignore
      }
      this.mediaElConnected = false;
    }
    if (this.songState.isPlaying || this.songState.isLoading) {
      this.emitSongState({ isPlaying: false, isLoading: false });
    }
  }

  private emitSongState(patch: Partial<SongPlaybackState>): void {
    this.songState = { ...this.songState, ...patch };
    this.callbacks.onSongStateChange(this.songState);
  }

  // --- Built-in Test 16D Synth ---

  toggleTestAudio(): boolean {
    if (this.testPlaying) {
      this.stopTestAudio();
      return false;
    }
    this.stopSongPlayback();
    this.stopLiveCapture();
    this.ensureAudioContext();

    this.processor.resetState();
    this.processor.setPaused(false);
    this.testSampleIndex = 0;
    this.padPhases = [0, 0, 0, 0];
    this.subPhase = 0;
    this.kickPhase = 0;
    this.arpPhase = 0;
    this.testPlaying = true;
    this.callbacks.onTestPlayingChange(true);
    return true;
  }

  stopTestAudio(): void {
    if (!this.testPlaying) return;
    this.testPlaying = false;
    this.callbacks.onTestPlayingChange(false);
  }

  // --- Live Tab / System Audio Capture ---

  async startLiveCapture(): Promise<void> {
    this.stopSongPlayback();
    this.stopTestAudio();

    if (!navigator.mediaDevices?.getDisplayMedia) {
      this.callbacks.onCaptureStateChange(
        false,
        false,
        'Browser tab/system audio capture is unavailable here. Try My Song or Test 16D.',
        true,
      );
      return;
    }

    try {
      const constraints: DisplayMediaStreamOptions & {
        selfBrowserSurface?: 'include' | 'exclude';
        surfaceSwitching?: 'include' | 'exclude';
      } = {
        video: true,
        audio: {
          echoCancellation: false,
          noiseSuppression: false,
          autoGainControl: false,
        },
        selfBrowserSurface: 'exclude',
        surfaceSwitching: 'exclude',
      };
      const stream = await navigator.mediaDevices.getDisplayMedia(constraints);

      if (this.disposed) {
        stream.getTracks().forEach((t) => t.stop());
        return;
      }

      const audioTracks = stream.getAudioTracks();
      if (audioTracks.length === 0) {
        stream.getTracks().forEach((t) => t.stop());
        this.callbacks.onCaptureStateChange(
          false,
          false,
          'No audio track shared. Enable "Share tab audio" or use My Song for pure 16D.',
          true,
        );
        return;
      }

      const videoSettings = stream.getVideoTracks()[0]?.getSettings() as
        | (MediaTrackSettings & { displaySurface?: string })
        | undefined;
      const surface = videoSettings?.displaySurface;
      const needsMuteWarning =
        surface === 'browser' || surface === 'window' || surface === 'monitor';

      const ctx = this.ensureAudioContext();
      this.captureStream = stream;
      this.captureSource = ctx.createMediaStreamSource(stream);
      this.captureSource.connect(this.scriptNode!);
      this.captureActive = true;
      this.capturePaused = false;
      this.captureSilentMs = 0;
      this.captureDrmHint = false;
      this.processor.resetState();
      this.processor.setPaused(false);

      stream.getTracks().forEach((track) => {
        track.addEventListener('ended', () => {
          this.stopLiveCapture();
        });
      });

      this.callbacks.onCaptureStateChange(
        true,
        false,
        needsMuteWarning
          ? 'Live 16D active · Mute the shared tab/app to stop double audio'
          : 'Live 16D capture active',
        false,
      );
    } catch {
      if (this.disposed) return;
      this.callbacks.onCaptureStateChange(
        false,
        false,
        'Capture permission canceled.',
        false,
      );
    }
  }

  toggleCapturePause(): void {
    if (!this.captureActive) return;
    this.capturePaused = !this.capturePaused;
    this.processor.setPaused(this.capturePaused);
    this.callbacks.onCaptureStateChange(
      true,
      this.capturePaused,
      this.capturePaused ? 'Live 16D capture paused' : 'Live 16D capture active',
      this.captureDrmHint,
    );
  }

  stopLiveCapture(): void {
    if (this.captureSource) {
      try {
        this.captureSource.disconnect();
      } catch {
        // ignore
      }
      this.captureSource = null;
    }
    if (this.captureStream) {
      this.captureStream.getTracks().forEach((t) => t.stop());
      this.captureStream = null;
    }
    if (this.captureActive) {
      this.captureActive = false;
      this.capturePaused = false;
      this.captureDrmHint = false;
      this.captureSilentMs = 0;
      this.callbacks.onCaptureStateChange(
        false,
        false,
        'Ready for live playback capture',
        false,
      );
    }
  }

  dispose(): void {
    this.disposed = true;
    this.stopSongPlayback();
    this.stopTestAudio();
    this.stopLiveCapture();
    if (this.scriptNode) {
      this.scriptNode.onaudioprocess = null;
      try {
        this.scriptNode.disconnect();
      } catch {
        // ignore
      }
      this.scriptNode = null;
    }
    if (this.mediaElSource) {
      try {
        this.mediaElSource.disconnect();
      } catch {
        // ignore
      }
      this.mediaElSource = null;
      this.mediaElConnected = false;
    }
    if (this.audioEl) {
      this.audioEl.pause();
      this.audioEl.src = '';
      this.audioEl = null;
    }
    if (this.currentObjectUrl) {
      URL.revokeObjectURL(this.currentObjectUrl);
      this.currentObjectUrl = null;
    }
    if (this.audioCtx) {
      void this.audioCtx.close();
      this.audioCtx = null;
    }
  }
}

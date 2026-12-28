export enum MotionPattern {
  ORBIT_360 = 'ORBIT_360',
  SPIRAL_3D = 'SPIRAL_3D',
  FIGURE_8 = 'FIGURE_8',
  CROSS_WAVE = 'CROSS_WAVE',
}

export interface MotionPatternMeta {
  id: MotionPattern;
  label: string;
  shortLabel: string;
  description: string;
}

export const MOTION_PATTERNS: MotionPatternMeta[] = [
  {
    id: MotionPattern.ORBIT_360,
    label: '360° Orbit',
    shortLabel: '360°',
    description: 'Smooth full-circle rotation floating around your head',
  },
  {
    id: MotionPattern.SPIRAL_3D,
    label: '3D Spiral',
    shortLabel: 'Spiral',
    description: 'Lifts overhead and dips behind your neck in a 3D helix',
  },
  {
    id: MotionPattern.FIGURE_8,
    label: 'Figure-8',
    shortLabel: 'Fig-8',
    description: 'Infinity wave weaving left, front, right, and rear',
  },
  {
    id: MotionPattern.CROSS_WAVE,
    label: 'Ear Wave',
    shortLabel: 'Wave',
    description: 'Hypnotic ear-to-ear sweep across the front arc',
  },
];

export function getMotionPatternMeta(pattern: MotionPattern): MotionPatternMeta {
  return MOTION_PATTERNS.find((m) => m.id === pattern) ?? MOTION_PATTERNS[0];
}

export enum AudioSourceMode {
  LIVE_CAPTURE = 'LIVE_CAPTURE',
  SONG_FILE = 'SONG_FILE',
  TEST_AUDIO = 'TEST_AUDIO',
}

export interface AudioSourceModeMeta {
  id: AudioSourceMode;
  label: string;
  badge: string;
}

export const AUDIO_SOURCE_MODES: AudioSourceModeMeta[] = [
  { id: AudioSourceMode.LIVE_CAPTURE, label: 'Live Apps', badge: 'LIVE 16D' },
  { id: AudioSourceMode.SONG_FILE, label: 'My Song', badge: 'PURE 16D' },
  { id: AudioSourceMode.TEST_AUDIO, label: 'Test 16D', badge: 'INSTANT' },
];

export interface Binaural16DParams {
  enabled: boolean;
  pattern: MotionPattern;
  speedHz: number;
  depth: number;
  headShadow: number;
  externalization: number;
  elevationRange: number;
  bassWarmth: number;
  stereoWidth: number;
  outputGain: number;
}

export const DEFAULT_BINAURAL_PARAMS: Binaural16DParams = {
  enabled: true,
  pattern: MotionPattern.ORBIT_360,
  speedHz: 0.12,
  depth: 0.96,
  headShadow: 0.90,
  externalization: 0.18,
  elevationRange: 0.65,
  bassWarmth: 0.48,
  stereoWidth: 0.86,
  outputGain: 1.02,
};

export interface BinauralTelemetry {
  azimuthDeg: number;
  elevationDeg: number;
  itdMicros: number;
  leftLevel: number;
  rightLevel: number;
  positionLabel: string;
  isSilentDrmWarning: boolean;
}

export const DEFAULT_TELEMETRY: BinauralTelemetry = {
  azimuthDeg: 0,
  elevationDeg: 0,
  itdMicros: 0,
  leftLevel: 0.08,
  rightLevel: 0.08,
  positionLabel: 'FRONT',
  isSilentDrmWarning: false,
};

export interface SongPlaybackState {
  hasSong: boolean;
  title: string;
  isPlaying: boolean;
  positionMs: number;
  durationMs: number;
  isLooping: boolean;
  isLoading: boolean;
  errorMessage: string | null;
}

export const DEFAULT_SONG_STATE: SongPlaybackState = {
  hasSong: false,
  title: 'No song selected',
  isPlaying: false,
  positionMs: 0,
  durationMs: 0,
  isLooping: true,
  isLoading: false,
  errorMessage: null,
};

export enum ReverbPreset {
  ROOM = 'ROOM',
  STUDIO = 'STUDIO',
  PLATE = 'PLATE',
  HALL = 'HALL',
  CONCERT = 'CONCERT',
  STADIUM = 'STADIUM',
  CATHEDRAL = 'CATHEDRAL',
  DREAM = 'DREAM',
}

export interface ReverbPresetMeta {
  id: ReverbPreset;
  label: string;
  roomSize: number;
  mix: number;
  tone: number;
  preDelayMs: number;
  stereoWidth: number;
  lowCutHz: number;
  diffusion: number;
  modulation: number;
}

export const REVERB_PRESETS: ReverbPresetMeta[] = [
  {
    id: ReverbPreset.ROOM,
    label: 'Room',
    roomSize: 0.34,
    mix: 0.24,
    tone: 0.62,
    preDelayMs: 10,
    stereoWidth: 0.72,
    lowCutHz: 140,
    diffusion: 0.65,
    modulation: 0.12,
  },
  {
    id: ReverbPreset.STUDIO,
    label: 'Studio',
    roomSize: 0.44,
    mix: 0.28,
    tone: 0.68,
    preDelayMs: 18,
    stereoWidth: 0.84,
    lowCutHz: 180,
    diffusion: 0.78,
    modulation: 0.18,
  },
  {
    id: ReverbPreset.PLATE,
    label: 'Plate',
    roomSize: 0.58,
    mix: 0.34,
    tone: 0.80,
    preDelayMs: 14,
    stereoWidth: 0.92,
    lowCutHz: 200,
    diffusion: 0.92,
    modulation: 0.26,
  },
  {
    id: ReverbPreset.HALL,
    label: 'Hall',
    roomSize: 0.74,
    mix: 0.38,
    tone: 0.56,
    preDelayMs: 26,
    stereoWidth: 0.95,
    lowCutHz: 155,
    diffusion: 0.82,
    modulation: 0.32,
  },
  {
    id: ReverbPreset.CONCERT,
    label: 'Concert',
    roomSize: 0.82,
    mix: 0.42,
    tone: 0.60,
    preDelayMs: 32,
    stereoWidth: 1.0,
    lowCutHz: 170,
    diffusion: 0.88,
    modulation: 0.38,
  },
  {
    id: ReverbPreset.STADIUM,
    label: 'Stadium',
    roomSize: 0.89,
    mix: 0.45,
    tone: 0.50,
    preDelayMs: 42,
    stereoWidth: 1.0,
    lowCutHz: 190,
    diffusion: 0.70,
    modulation: 0.42,
  },
  {
    id: ReverbPreset.CATHEDRAL,
    label: 'Cathedral',
    roomSize: 0.94,
    mix: 0.48,
    tone: 0.46,
    preDelayMs: 38,
    stereoWidth: 1.0,
    lowCutHz: 135,
    diffusion: 0.95,
    modulation: 0.52,
  },
  {
    id: ReverbPreset.DREAM,
    label: 'Dream',
    roomSize: 0.96,
    mix: 0.52,
    tone: 0.42,
    preDelayMs: 34,
    stereoWidth: 1.0,
    lowCutHz: 160,
    diffusion: 1.0,
    modulation: 0.74,
  },
];

export interface ReverbParams {
  enabled: boolean;
  preset: ReverbPreset;
  mix: number;
  roomSize: number;
  tone: number;
  preDelayMs: number;
  stereoWidth: number;
  lowCutHz: number;
  diffusion: number;
  modulation: number;
}

export const DEFAULT_REVERB_PARAMS: ReverbParams = {
  enabled: false,
  preset: ReverbPreset.HALL,
  mix: 0.34,
  roomSize: 0.72,
  tone: 0.56,
  preDelayMs: 24,
  stereoWidth: 0.92,
  lowCutHz: 160,
  diffusion: 0.82,
  modulation: 0.30,
};

export interface LosslessParams {
  enabled: boolean;
  clarity: number;
  airSparkle: number;
  bassTightness: number;
  wideDetail: number;
}

export const DEFAULT_LOSSLESS_PARAMS: LosslessParams = {
  enabled: false,
  clarity: 0.60,
  airSparkle: 0.55,
  bassTightness: 0.50,
  wideDetail: 0.45,
};

export enum NavTab {
  HOME = 'HOME',
  THEME = 'THEME',
}

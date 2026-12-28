import {
  DEFAULT_BINAURAL_PARAMS,
  DEFAULT_LOSSLESS_PARAMS,
  DEFAULT_REVERB_PARAMS,
  MotionPattern,
  ReverbPreset,
  type Binaural16DParams,
  type LosslessParams,
  type ReverbParams,
} from '../audio/models';

const STORAGE_KEY = 'live_16d_preferences_v3';

export interface StoredAppState {
  customWallpaperUrl: string;
  wallpaperDim: number;
  binauralParams: Binaural16DParams;
  reverbParams: ReverbParams;
  losslessParams: LosslessParams;
}

export const DEFAULT_STORED_STATE: StoredAppState = {
  customWallpaperUrl: '',
  wallpaperDim: 0.48,
  binauralParams: { ...DEFAULT_BINAURAL_PARAMS },
  reverbParams: { ...DEFAULT_REVERB_PARAMS },
  losslessParams: { ...DEFAULT_LOSSLESS_PARAMS },
};

export function loadPreferences(): StoredAppState {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return DEFAULT_STORED_STATE;
    const parsed = JSON.parse(raw) as Partial<StoredAppState>;

    const patternValues = Object.values(MotionPattern);
    const presetValues = Object.values(ReverbPreset);

    const bp = parsed.binauralParams;
    const rp = parsed.reverbParams;
    const lp = parsed.losslessParams;

    return {
      customWallpaperUrl:
        typeof parsed.customWallpaperUrl === 'string' ? parsed.customWallpaperUrl : '',
      wallpaperDim:
        typeof parsed.wallpaperDim === 'number'
          ? Math.min(0.85, Math.max(0.15, parsed.wallpaperDim))
          : 0.48,
      binauralParams: {
        ...DEFAULT_BINAURAL_PARAMS,
        ...bp,
        pattern:
          bp?.pattern && patternValues.includes(bp.pattern)
            ? bp.pattern
            : DEFAULT_BINAURAL_PARAMS.pattern,
      },
      reverbParams: {
        ...DEFAULT_REVERB_PARAMS,
        ...rp,
        preset:
          rp?.preset && presetValues.includes(rp.preset)
            ? rp.preset
            : DEFAULT_REVERB_PARAMS.preset,
      },
      losslessParams: {
        ...DEFAULT_LOSSLESS_PARAMS,
        ...lp,
      },
    };
  } catch {
    return DEFAULT_STORED_STATE;
  }
}

export function savePreferences(state: StoredAppState): void {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
  } catch {
    // Handle storage quota exceeded silently (e.g., very large custom wallpaper data URL)
    try {
      const withoutWallpaper: StoredAppState = { ...state, customWallpaperUrl: '' };
      localStorage.setItem(STORAGE_KEY, JSON.stringify(withoutWallpaper));
    } catch {
      // Ignore if localStorage disabled
    }
  }
}

import { useCallback, useEffect, useRef, useState } from 'react';
import { Headphones, Palette } from 'lucide-react';
import { Binaural16DEngine } from './audio/Binaural16DEngine';
import { describeAngle } from './audio/Binaural16DProcessor';
import {
  AudioSourceMode,
  DEFAULT_BINAURAL_PARAMS,
  DEFAULT_SONG_STATE,
  DEFAULT_TELEMETRY,
  MotionPattern,
  NavTab,
  type Binaural16DParams,
  type BinauralTelemetry,
  type LosslessParams,
  type ReverbParams,
  type ReverbPresetMeta,
  type SongPlaybackState,
} from './audio/models';
import { COLORS, LiquidGlassBackdrop } from './components/StudioComponents';
import { loadPreferences, savePreferences } from './data/preferences';
import { HomeScreen } from './screens/HomeScreen';
import { SplashIntroScreen } from './screens/SplashIntroScreen';
import { ThemeScreen } from './screens/ThemeScreen';

const NAV_ITEMS = [
  { tab: NavTab.HOME, label: '16D', icon: Headphones },
  { tab: NavTab.THEME, label: 'Theme', icon: Palette },
];

export function App() {
  const initialPrefs = useRef(loadPreferences());

  const [showSplash, setShowSplash] = useState(true);
  const [selectedTab, setSelectedTab] = useState<NavTab>(NavTab.HOME);
  const [sourceMode, setSourceMode] = useState<AudioSourceMode>(AudioSourceMode.TEST_AUDIO);

  const [params, setParams] = useState<Binaural16DParams>(initialPrefs.current.binauralParams);
  const [reverb, setReverb] = useState<ReverbParams>(initialPrefs.current.reverbParams);
  const [lossless, setLossless] = useState<LosslessParams>(initialPrefs.current.losslessParams);
  const [customWallpaperUrl, setCustomWallpaperUrl] = useState(
    initialPrefs.current.customWallpaperUrl,
  );
  const [wallpaperDim, setWallpaperDim] = useState(initialPrefs.current.wallpaperDim);

  const [songState, setSongState] = useState<SongPlaybackState>({ ...DEFAULT_SONG_STATE });
  const [isTestPlaying, setIsTestPlaying] = useState(false);
  const [isCaptureActive, setIsCaptureActive] = useState(false);
  const [isCapturePaused, setIsCapturePaused] = useState(false);
  const [captureStatusText, setCaptureStatusText] = useState('Ready for live playback capture');
  const [captureDrmSilentHint, setCaptureDrmSilentHint] = useState(false);
  const [telemetry, setTelemetry] = useState<BinauralTelemetry>({ ...DEFAULT_TELEMETRY });
  const [toast, setToast] = useState<string | null>(null);

  const engineRef = useRef<Binaural16DEngine | null>(null);
  const idlePhaseRef = useRef(0);
  const latestRef = useRef({
    params,
    isTestPlaying,
    songPlaying: songState.isPlaying,
    isCaptureActive,
    isCapturePaused,
    captureDrmSilentHint,
  });

  latestRef.current = {
    params,
    isTestPlaying,
    songPlaying: songState.isPlaying,
    isCaptureActive,
    isCapturePaused,
    captureDrmSilentHint,
  };

  const showToast = useCallback((msg: string) => {
    setToast(msg);
  }, []);

  useEffect(() => {
    if (!toast) return;
    const t = window.setTimeout(() => setToast(null), 2600);
    return () => window.clearTimeout(t);
  }, [toast]);

  // Initialize audio engine once
  useEffect(() => {
    const engine = new Binaural16DEngine({
      onSongStateChange: (next) => setSongState({ ...next }),
      onTestPlayingChange: (playing) => setIsTestPlaying(playing),
      onCaptureStateChange: (active, paused, statusText, drmHint) => {
        setIsCaptureActive(active);
        setIsCapturePaused(paused);
        setCaptureStatusText(statusText);
        setCaptureDrmSilentHint(drmHint);
        if (!active && statusText !== 'Ready for live playback capture') {
          setToast(statusText);
        }
      },
    });
    engine.updateBinauralParams(initialPrefs.current.binauralParams);
    engine.updateReverbParams(initialPrefs.current.reverbParams);
    engine.updateLosslessParams(initialPrefs.current.losslessParams);
    engineRef.current = engine;

    return () => {
      engine.dispose();
      engineRef.current = null;
    };
  }, []);

  // Persist preferences when changed
  useEffect(() => {
    savePreferences({
      customWallpaperUrl,
      wallpaperDim,
      binauralParams: params,
      reverbParams: reverb,
      losslessParams: lossless,
    });
  }, [customWallpaperUrl, wallpaperDim, params, reverb, lossless]);

  // Sync parameters into DSP engine
  useEffect(() => {
    engineRef.current?.updateBinauralParams(params);
  }, [params]);

  useEffect(() => {
    engineRef.current?.updateReverbParams(reverb);
  }, [reverb]);

  useEffect(() => {
    engineRef.current?.updateLosslessParams(lossless);
  }, [lossless]);

  // Smooth telemetry animation loop (~32 fps)
  useEffect(() => {
    let rafId = 0;
    let lastTime = performance.now();

    const tick = (now: number) => {
      const dt = Math.min(0.1, (now - lastTime) / 1000);
      lastTime = now;

      const cur = latestRef.current;
      const audioRunning =
        cur.isTestPlaying || cur.songPlaying || (cur.isCaptureActive && !cur.isCapturePaused);

      if (audioRunning && engineRef.current) {
        const t = engineRef.current.getTelemetry();
        setTelemetry({
          ...t,
          isSilentDrmWarning: cur.isCaptureActive && cur.captureDrmSilentHint,
        });
      } else {
        const p = cur.params;
        idlePhaseRef.current =
          (idlePhaseRef.current + 2 * Math.PI * p.speedHz * dt) % (2 * Math.PI);
        const phi = idlePhaseRef.current;
        const elRange = 42 * p.elevationRange;

        let azDeg = 0;
        let elDeg = 0;
        switch (p.pattern) {
          case MotionPattern.ORBIT_360: {
            const r = phi > Math.PI ? phi - 2 * Math.PI : phi;
            azDeg = (r * 180) / Math.PI;
            elDeg = Math.sin(phi * 2) * elRange * 0.45;
            break;
          }
          case MotionPattern.SPIRAL_3D: {
            const r = phi > Math.PI ? phi - 2 * Math.PI : phi;
            azDeg = (r * 180) / Math.PI;
            elDeg = Math.sin(phi * 0.5) * elRange * 1.15;
            break;
          }
          case MotionPattern.FIGURE_8:
            azDeg = (Math.sin(phi) * Math.PI * 0.88 * 180) / Math.PI;
            elDeg = Math.sin(phi * 2) * elRange * 0.72;
            break;
          case MotionPattern.CROSS_WAVE:
            azDeg = (Math.sin(phi) * Math.PI * 0.62 * 180) / Math.PI;
            elDeg = Math.cos(phi * 2) * elRange * 0.34;
            break;
        }

        const azRad = ((azDeg * p.depth) * Math.PI) / 180;
        const absA = Math.abs(azRad);
        const lat = absA <= Math.PI * 0.5 ? absA : Math.PI - absA;
        const sign = azRad >= 0 ? 1 : -1;
        const previewItd = sign * (0.0875 / 343.0) * (lat + Math.sin(lat)) * 1_000_000.0;

        setTelemetry({
          azimuthDeg: azDeg,
          elevationDeg: elDeg,
          itdMicros: previewItd,
          leftLevel: 0.08,
          rightLevel: 0.08,
          positionLabel: describeAngle(azDeg, elDeg),
          isSilentDrmWarning: false,
        });
      }

      rafId = requestAnimationFrame(tick);
    };

    rafId = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(rafId);
  }, []);

  const handleUpdateParam = useCallback(
    <K extends keyof Binaural16DParams>(key: K, value: Binaural16DParams[K]) => {
      setParams((prev) => ({ ...prev, [key]: value }));
    },
    [],
  );

  const handleUpdateReverb = useCallback(
    <K extends keyof ReverbParams>(key: K, value: ReverbParams[K]) => {
      setReverb((prev) => ({ ...prev, [key]: value }));
    },
    [],
  );

  const handleSelectReverbPreset = useCallback((preset: ReverbPresetMeta) => {
    setReverb({
      enabled: true,
      preset: preset.id,
      mix: preset.mix,
      roomSize: preset.roomSize,
      tone: preset.tone,
      preDelayMs: preset.preDelayMs,
      stereoWidth: preset.stereoWidth,
      lowCutHz: preset.lowCutHz,
      diffusion: preset.diffusion,
      modulation: preset.modulation,
    });
  }, []);

  const handleUpdateLossless = useCallback(
    <K extends keyof LosslessParams>(key: K, value: LosslessParams[K]) => {
      setLossless((prev) => ({ ...prev, [key]: value }));
    },
    [],
  );

  const handleResetDefaults = useCallback(() => {
    setParams({ ...DEFAULT_BINAURAL_PARAMS });
    showToast('Reset to studio 16D tuning');
  }, [showToast]);

  const handlePickSongFile = useCallback((file: File) => {
    setSourceMode(AudioSourceMode.SONG_FILE);
    engineRef.current?.selectSongFile(file);
  }, []);

  const handleToggleTestAudio = useCallback(() => {
    setSourceMode(AudioSourceMode.TEST_AUDIO);
    engineRef.current?.toggleTestAudio();
  }, []);

  const handleStartLiveCapture = useCallback(() => {
    setSourceMode(AudioSourceMode.LIVE_CAPTURE);
    void engineRef.current?.startLiveCapture();
  }, []);

  const handlePickWallpaper = useCallback(
    (file: File) => {
      const reader = new FileReader();
      reader.onload = () => {
        if (typeof reader.result === 'string') {
          setCustomWallpaperUrl(reader.result);
          showToast('Custom wallpaper applied');
        }
      };
      reader.onerror = () => {
        showToast('Could not load wallpaper image');
      };
      reader.readAsDataURL(file);
    },
    [showToast],
  );

  const handleSelectPresetWallpaper = useCallback(
    (url: string, label: string) => {
      setCustomWallpaperUrl(url === '/assets/midnight_aurora.jpg' ? '' : url);
      showToast(`${label} wallpaper applied`);
    },
    [showToast],
  );

  const handleResetWallpaper = useCallback(() => {
    setCustomWallpaperUrl('');
    showToast('Restored default Midnight Aurora wallpaper');
  }, [showToast]);

  return (
    <div className="min-h-screen w-full bg-[#0E0510]">
      <LiquidGlassBackdrop customWallpaperUrl={customWallpaperUrl} wallpaperDim={wallpaperDim}>
        <div className="flex min-h-screen w-full">
          {/* Desktop Navigation Rail (>= 768px) */}
          <aside className="sticky top-0 hidden h-screen w-[88px] shrink-0 flex-col items-center justify-center border-r border-white/10 bg-[#18061C]/65 backdrop-blur-2xl md:flex">
            <nav className="flex flex-col items-center gap-3" aria-label="Primary navigation">
              {NAV_ITEMS.map(({ tab, label, icon: Icon }) => {
                const selected = selectedTab === tab;
                return (
                  <button
                    key={tab}
                    type="button"
                    onClick={() => setSelectedTab(tab)}
                    className="flex w-[64px] cursor-pointer flex-col items-center justify-center gap-1 rounded-[18px] border py-2.5 transition-all duration-150 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#FFB5A7]"
                    style={{
                      backgroundColor: selected ? 'rgba(255, 181, 167, 0.2)' : 'transparent',
                      borderColor: selected ? 'rgba(255, 181, 167, 0.5)' : 'transparent',
                      color: selected ? COLORS.cyan : '#DDC4D2',
                    }}
                  >
                    <Icon size={21} />
                    <span className="font-mono-tabular text-[10.5px] font-semibold">
                      {label}
                    </span>
                  </button>
                );
              })}
            </nav>
          </aside>

          {/* Main scrollable view */}
          <main className="min-w-0 flex-1">
            {selectedTab === NavTab.HOME ? (
              <HomeScreen
                sourceMode={sourceMode}
                params={params}
                reverb={reverb}
                lossless={lossless}
                telemetry={telemetry}
                songState={songState}
                isTestPlaying={isTestPlaying}
                isCaptureActive={isCaptureActive}
                isCapturePaused={isCapturePaused}
                captureStatusText={captureStatusText}
                captureDrmSilentHint={captureDrmSilentHint}
                onSelectSource={setSourceMode}
                onToggleMaster16D={() => handleUpdateParam('enabled', !params.enabled)}
                onSelectPattern={(pattern) => handleUpdateParam('pattern', pattern)}
                onPickSongFile={handlePickSongFile}
                onToggleSongPlay={() => engineRef.current?.toggleSongPlayPause()}
                onSeekSong={(pos) => engineRef.current?.seekSongTo(pos)}
                onToggleSongLoop={() => engineRef.current?.toggleSongLoop()}
                onToggleTestAudio={handleToggleTestAudio}
                onStartLiveCapture={handleStartLiveCapture}
                onToggleCapturePause={() => engineRef.current?.toggleCapturePause()}
                onStopLiveCapture={() => engineRef.current?.stopLiveCapture()}
                onUpdateParam={handleUpdateParam}
                onToggleReverb={() => handleUpdateReverb('enabled', !reverb.enabled)}
                onSelectReverbPreset={handleSelectReverbPreset}
                onUpdateReverb={handleUpdateReverb}
                onToggleLossless={() => handleUpdateLossless('enabled', !lossless.enabled)}
                onUpdateLossless={handleUpdateLossless}
                onResetDefaults={handleResetDefaults}
              />
            ) : (
              <ThemeScreen
                customWallpaperUrl={customWallpaperUrl}
                wallpaperDim={wallpaperDim}
                onPickWallpaper={handlePickWallpaper}
                onSelectPresetWallpaper={handleSelectPresetWallpaper}
                onResetWallpaper={handleResetWallpaper}
                onWallpaperDimChange={setWallpaperDim}
              />
            )}
          </main>
        </div>

        {/* Mobile Floating Liquid Glass Bottom Dock (< 768px) */}
        <nav
          aria-label="Primary navigation"
          className="liquid-glass-dock fixed bottom-3 left-1/2 z-30 flex w-[calc(100%-48px)] max-w-[340px] -translate-x-1/2 items-center gap-1 p-1.5 md:hidden"
        >
          {NAV_ITEMS.map(({ tab, label, icon: Icon }) => {
            const selected = selectedTab === tab;
            return (
              <button
                key={tab}
                type="button"
                onClick={() => setSelectedTab(tab)}
                className="flex h-[52px] flex-1 cursor-pointer flex-col items-center justify-center gap-0.5 rounded-[26px] border transition-all duration-150 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#FFB5A7]"
                style={{
                  background: selected
                    ? 'linear-gradient(180deg, rgba(255,255,255,0.22) 0%, rgba(255,181,167,0.2) 100%)'
                    : 'transparent',
                  borderColor: selected ? 'rgba(255, 181, 167, 0.5)' : 'transparent',
                  color: selected ? '#FFFFFF' : '#DDC4D2',
                }}
              >
                <Icon size={20} style={{ color: selected ? COLORS.cyan : '#DDC4D2' }} />
                <span className="font-mono-tabular text-[10px] font-bold">{label}</span>
              </button>
            );
          })}
        </nav>

        {/* Snackbar toast */}
        {toast && (
          <div
            role="status"
            aria-live="polite"
            className="fixed bottom-20 left-1/2 z-40 -translate-x-1/2 rounded-full border border-white/25 bg-[#210E27]/95 px-5 py-2.5 text-[12.5px] font-medium text-[#FFF7FA] shadow-2xl backdrop-blur-xl md:bottom-6"
          >
            {toast}
          </div>
        )}
      </LiquidGlassBackdrop>

      {/* Splash Intro Overlay */}
      {showSplash && (
        <SplashIntroScreen
          onFinished={() => setShowSplash(false)}
          customWallpaperUrl={customWallpaperUrl}
          wallpaperDim={wallpaperDim}
        />
      )}
    </div>
  );
}

export default App;

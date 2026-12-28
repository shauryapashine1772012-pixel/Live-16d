import { useRef } from 'react';
import {
  Activity,
  AudioLines,
  Ear,
  FileAudio,
  Headphones,
  Loader2,
  Pause,
  Play,
  Repeat,
  RotateCcw,
  SlidersHorizontal,
  Square,
} from 'lucide-react';
import {
  AUDIO_SOURCE_MODES,
  AudioSourceMode,
  getMotionPatternMeta,
  MOTION_PATTERNS,
  type Binaural16DParams,
  type BinauralTelemetry,
  type LosslessParams,
  type MotionPattern,
  type ReverbParams,
  type ReverbPresetMeta,
  type SongPlaybackState,
} from '../audio/models';
import { BinauralStageCanvas } from '../components/BinauralStageCanvas';
import { LosslessSectionCard } from '../components/LosslessSectionCard';
import { ReverbSectionCard } from '../components/ReverbSectionCard';
import {
  COLORS,
  StatusIndicator,
  StudioSectionCard,
  StudioSectionHeader,
  StudioSliderRow,
  StudioSwitch,
  type GlassAccent,
} from '../components/StudioComponents';

function formatTime(ms: number): string {
  const totalSec = Math.max(0, Math.floor(ms / 1000));
  const min = Math.floor(totalSec / 60);
  const sec = totalSec % 60;
  return `${min}:${sec.toString().padStart(2, '0')}`;
}

export interface HomeScreenProps {
  sourceMode: AudioSourceMode;
  params: Binaural16DParams;
  reverb: ReverbParams;
  lossless: LosslessParams;
  telemetry: BinauralTelemetry;
  songState: SongPlaybackState;
  isTestPlaying: boolean;
  isCaptureActive: boolean;
  isCapturePaused: boolean;
  captureStatusText: string;
  captureDrmSilentHint: boolean;
  onSelectSource: (mode: AudioSourceMode) => void;
  onToggleMaster16D: () => void;
  onSelectPattern: (pattern: MotionPattern) => void;
  onPickSongFile: (file: File) => void;
  onToggleSongPlay: () => void;
  onSeekSong: (positionMs: number) => void;
  onToggleSongLoop: () => void;
  onToggleTestAudio: () => void;
  onStartLiveCapture: () => void;
  onToggleCapturePause: () => void;
  onStopLiveCapture: () => void;
  onUpdateParam: <K extends keyof Binaural16DParams>(key: K, value: Binaural16DParams[K]) => void;
  onToggleReverb: () => void;
  onSelectReverbPreset: (preset: ReverbPresetMeta) => void;
  onUpdateReverb: <K extends keyof ReverbParams>(key: K, value: ReverbParams[K]) => void;
  onToggleLossless: () => void;
  onUpdateLossless: <K extends keyof LosslessParams>(key: K, value: LosslessParams[K]) => void;
  onResetDefaults: () => void;
}

export function HomeScreen(props: HomeScreenProps) {
  const {
    sourceMode,
    params,
    reverb,
    lossless,
    telemetry,
    songState,
    isTestPlaying,
    isCaptureActive,
    isCapturePaused,
    captureStatusText,
    captureDrmSilentHint,
    onSelectSource,
    onToggleMaster16D,
    onSelectPattern,
    onPickSongFile,
    onToggleSongPlay,
    onSeekSong,
    onToggleSongLoop,
    onToggleTestAudio,
    onStartLiveCapture,
    onToggleCapturePause,
    onStopLiveCapture,
    onUpdateParam,
    onToggleReverb,
    onSelectReverbPreset,
    onUpdateReverb,
    onToggleLossless,
    onUpdateLossless,
    onResetDefaults,
  } = props;

  const songInputRef = useRef<HTMLInputElement | null>(null);

  const isAnyPlaying =
    songState.isPlaying || isTestPlaying || (isCaptureActive && !isCapturePaused);
  const anyEffectOn = params.enabled || reverb.enabled || lossless.enabled;

  const sourceAccent: GlassAccent =
    sourceMode === AudioSourceMode.SONG_FILE
      ? 'cyan'
      : sourceMode === AudioSourceMode.TEST_AUDIO
        ? 'violet'
        : 'amber';

  const cycleSec = Math.round(1 / Math.max(0.03, params.speedHz));
  const activePatternMeta = getMotionPatternMeta(params.pattern);

  return (
    <div className="mx-auto flex w-full max-w-[680px] flex-col gap-3.5 px-4 pt-4 pb-28 sm:px-6 md:pb-12">
      {/* Hidden audio file input */}
      <input
        ref={songInputRef}
        type="file"
        accept="audio/*,.mp3,.m4a,.wav,.flac,.ogg"
        className="hidden"
        onChange={(e) => {
          const file = e.target.files?.[0];
          if (file) {
            onPickSongFile(file);
            e.target.value = '';
          }
        }}
      />

      {/* Header */}
      <header className="flex w-full items-center justify-between gap-4 px-0.5">
        <div className="min-w-0 flex-1">
          <div className="flex items-center gap-2.5">
            <h1
              className="font-display bg-clip-text text-[32px] font-bold leading-[38px] tracking-[-0.02em] text-transparent"
              style={{
                backgroundImage: `linear-gradient(120deg, #FFFFFF 0%, ${COLORS.cyan} 52%, ${COLORS.violet} 100%)`,
              }}
            >
              Live 16D
            </h1>
            <span
              className="font-mono-tabular rounded-lg border px-2 py-0.5 text-[10px] font-bold tracking-[0.06em]"
              style={{
                color: COLORS.cyan,
                backgroundColor: 'rgba(229, 140, 255, 0.16)',
                borderColor: 'rgba(255, 181, 167, 0.45)',
              }}
            >
              HRTF
            </span>
          </div>
          <p className="mt-0.5 text-[12px] text-[#DDC4D2]">
            Use headphones for true binaural 3D orbit
          </p>
        </div>

        <StatusIndicator
          label={!anyEffectOn ? 'DRY' : isAnyPlaying ? 'LIVE' : 'READY'}
          active={isAnyPlaying && anyEffectOn}
          activeColor={anyEffectOn ? COLORS.emerald : COLORS.amber}
        />
      </header>

      {/* Source Mode Switcher */}
      <div
        className="grid w-full grid-cols-3 gap-1.5 rounded-[22px] border p-1.5"
        style={{
          backgroundColor: 'rgba(255, 255, 255, 0.06)',
          borderColor: 'rgba(255, 255, 255, 0.14)',
        }}
      >
        {AUDIO_SOURCE_MODES.map((mode) => {
          const selected = mode.id === sourceMode;
          const accent =
            mode.id === AudioSourceMode.SONG_FILE
              ? COLORS.cyan
              : mode.id === AudioSourceMode.TEST_AUDIO
                ? COLORS.violet
                : COLORS.amber;

          return (
            <button
              key={mode.id}
              type="button"
              onClick={() => onSelectSource(mode.id)}
              className="flex min-h-[50px] cursor-pointer flex-col items-center justify-center rounded-[17px] border px-2 py-1.5 transition-all duration-150 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#FFB5A7]"
              style={{
                background: selected
                  ? `linear-gradient(180deg, ${accent}4D 0%, ${accent}24 100%)`
                  : 'transparent',
                borderColor: selected ? `${accent}A6` : 'transparent',
              }}
            >
              <span
                className="font-mono-tabular whitespace-nowrap text-[12.5px]"
                style={{
                  color: selected ? '#FFFFFF' : '#DDC4D2',
                  fontWeight: selected ? 700 : 500,
                }}
              >
                {mode.label}
              </span>
              <span
                className="font-mono-tabular mt-0.5 whitespace-nowrap text-[8.5px] font-medium tracking-[0.08em]"
                style={{
                  color: selected ? accent : 'rgba(221, 196, 210, 0.58)',
                }}
              >
                {mode.badge}
              </span>
            </button>
          );
        })}
      </div>

      {/* Active Source Deck */}
      <StudioSectionCard accent={sourceAccent}>
        {sourceMode === AudioSourceMode.SONG_FILE && (
          <div>
            <StudioSectionHeader
              icon={FileAudio}
              title={songState.hasSong ? songState.title : 'Pick Any Song (Pure 16D)'}
              subtitle="Zero dry doubling · MP3, M4A, WAV, FLAC, OGG"
              accentColor={COLORS.cyan}
            />

            {songState.errorMessage && (
              <p className="mt-2.5 text-[12px]" style={{ color: COLORS.coral }}>
                {songState.errorMessage}
              </p>
            )}

            {songState.hasSong && songState.durationMs > 0 && (
              <div className="mt-3">
                <input
                  type="range"
                  aria-label="Seek song position"
                  min={0}
                  max={songState.durationMs}
                  step={100}
                  value={Math.min(songState.positionMs, songState.durationMs)}
                  onChange={(e) => onSeekSong(parseInt(e.target.value, 10))}
                  className="studio-slider"
                  style={
                    {
                      '--slider-accent': COLORS.cyan,
                      '--slider-progress': `${
                        songState.durationMs > 0
                          ? (songState.positionMs / songState.durationMs) * 100
                          : 0
                      }%`,
                    } as React.CSSProperties
                  }
                />
                <div className="font-mono-tabular flex justify-between text-[10.5px] text-[#DDC4D2]">
                  <span>{formatTime(songState.positionMs)}</span>
                  <span>{formatTime(songState.durationMs)}</span>
                </div>
              </div>
            )}

            <div className="mt-3.5 flex items-center gap-2.5">
              <button
                type="button"
                onClick={() => songInputRef.current?.click()}
                className="flex h-[48px] flex-1 cursor-pointer items-center justify-center gap-2 rounded-[14px] border px-4 text-[13.5px] font-medium text-white transition-colors hover:bg-white/10 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#FFB5A7]"
                style={{ borderColor: `${COLORS.cyan}A6` }}
              >
                <FileAudio size={18} style={{ color: COLORS.cyan }} />
                <span className="whitespace-nowrap">
                  {songState.hasSong ? 'Change' : 'Choose Song'}
                </span>
              </button>

              {songState.hasSong && (
                <>
                  <button
                    type="button"
                    onClick={onToggleSongPlay}
                    className="flex h-[48px] flex-[1.2] cursor-pointer items-center justify-center gap-2 rounded-[14px] px-4 text-[13.5px] font-bold transition-transform active:scale-[0.98] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#FFB5A7]"
                    style={{
                      backgroundColor: COLORS.cyan,
                      color: '#2B0B10',
                    }}
                  >
                    {songState.isLoading ? (
                      <Loader2 size={18} className="animate-spin" />
                    ) : songState.isPlaying ? (
                      <Pause size={18} />
                    ) : (
                      <Play size={18} />
                    )}
                    <span className="whitespace-nowrap">
                      {songState.isPlaying ? 'Pause' : 'Play 16D'}
                    </span>
                  </button>

                  <button
                    type="button"
                    onClick={onToggleSongLoop}
                    aria-label={songState.isLooping ? 'Disable loop' : 'Enable loop'}
                    title={songState.isLooping ? 'Loop on' : 'Loop off'}
                    className="flex h-[48px] w-[48px] shrink-0 cursor-pointer items-center justify-center rounded-[14px] border border-white/15 transition-colors hover:bg-white/10 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#5CF2C4]"
                  >
                    <Repeat
                      size={19}
                      style={{ color: songState.isLooping ? COLORS.emerald : '#DDC4D2' }}
                    />
                  </button>
                </>
              )}
            </div>
          </div>
        )}

        {sourceMode === AudioSourceMode.TEST_AUDIO && (
          <div>
            <StudioSectionHeader
              icon={Activity}
              title="Built-in 16D Sound Test"
              subtitle="Deep sub-bass · warm chords · orbiting pluck · airy highs"
              accentColor={COLORS.violet}
            />
            <p className="mt-2.5 text-[12px] leading-[18px] text-[#DDC4D2]">
              Tap below with headphones on to hear true binaural front-to-back, ear-to-ear, and
              overhead motion instantly with zero doubling.
            </p>
            <button
              type="button"
              onClick={onToggleTestAudio}
              className="mt-3.5 flex h-[48px] w-full cursor-pointer items-center justify-center gap-2 rounded-[14px] px-4 text-[13.5px] font-bold transition-all active:scale-[0.99] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#E58CFF]"
              style={{
                backgroundColor: isTestPlaying ? COLORS.coral : COLORS.violet,
                color: isTestPlaying ? '#FFFFFF' : '#240332',
              }}
            >
              {isTestPlaying ? <Square size={18} /> : <AudioLines size={19} />}
              <span className="whitespace-nowrap">
                {isTestPlaying ? 'Stop Test Audio' : 'Play Live 16D Test'}
              </span>
            </button>
          </div>
        )}

        {sourceMode === AudioSourceMode.LIVE_CAPTURE && (
          <div>
            <StudioSectionHeader
              icon={Ear}
              title="Live App Capture (Tab / System Audio)"
              subtitle={captureStatusText}
              accentColor={COLORS.amber}
            />
            <p
              className="mt-2.5 text-[12px] leading-[18px]"
              style={{ color: captureDrmSilentHint ? COLORS.amber : '#DDC4D2' }}
            >
              {captureDrmSilentHint
                ? 'No capturable sound detected. Select "Share tab audio" in your browser picker, or use My Song for 100% pure 16D.'
                : isCaptureActive
                  ? 'Live 16D is active. Mute the original shared tab if you hear dry + 16D audio together.'
                  : 'Processes live audio from another browser tab or system output in real time. Tip: for zero dry doubling, mute the source tab or use My Song.'}
            </p>

            {!isCaptureActive ? (
              <div className="mt-3.5 flex items-center gap-2.5">
                <button
                  type="button"
                  onClick={onStartLiveCapture}
                  className="flex h-[48px] flex-[1.25] cursor-pointer items-center justify-center gap-2 rounded-[14px] px-4 text-[13.5px] font-bold transition-transform active:scale-[0.98] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#FFD8A8]"
                  style={{
                    backgroundColor: COLORS.amber,
                    color: '#2A1804',
                  }}
                >
                  <Play size={18} />
                  <span className="whitespace-nowrap">Start Capture</span>
                </button>
                <button
                  type="button"
                  onClick={() => onSelectSource(AudioSourceMode.SONG_FILE)}
                  className="flex h-[48px] flex-[0.95] cursor-pointer items-center justify-center rounded-[14px] border px-3 text-[13px] font-semibold transition-colors hover:bg-white/10 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#FFB5A7]"
                  style={{
                    borderColor: `${COLORS.cyan}8C`,
                    color: COLORS.cyan,
                  }}
                >
                  <span className="whitespace-nowrap">Use My Song</span>
                </button>
              </div>
            ) : (
              <div className="mt-3.5 flex items-center gap-2.5">
                <button
                  type="button"
                  onClick={onToggleCapturePause}
                  className="flex h-[48px] flex-1 cursor-pointer items-center justify-center gap-2 rounded-[14px] border px-4 text-[13.5px] font-semibold text-white transition-colors hover:bg-white/10"
                  style={{ borderColor: `${COLORS.amber}B3` }}
                >
                  {isCapturePaused ? (
                    <Play size={18} style={{ color: COLORS.amber }} />
                  ) : (
                    <Pause size={18} style={{ color: COLORS.amber }} />
                  )}
                  <span className="whitespace-nowrap">
                    {isCapturePaused ? 'Resume' : 'Pause'}
                  </span>
                </button>
                <button
                  type="button"
                  onClick={onStopLiveCapture}
                  className="flex h-[48px] flex-1 cursor-pointer items-center justify-center gap-2 rounded-[14px] px-4 text-[13.5px] font-bold text-white"
                  style={{ backgroundColor: COLORS.coral }}
                >
                  <Square size={17} />
                  <span className="whitespace-nowrap">Stop</span>
                </button>
              </div>
            )}
          </div>
        )}
      </StudioSectionCard>

      {/* Interactive 3D / 16D Binaural Stage Card */}
      <StudioSectionCard accent={params.enabled ? 'cyan' : 'none'}>
        <StudioSectionHeader
          icon={Headphones}
          title="Binaural 16D Stage"
          subtitle={activePatternMeta.description}
          accentColor={COLORS.cyan}
          trailing={
            <StudioSwitch
              checked={params.enabled}
              onChange={onToggleMaster16D}
              accentColor={COLORS.cyan}
              label="Toggle Binaural 16D"
            />
          }
        />

        <div className="mt-3">
          <BinauralStageCanvas
            telemetry={telemetry}
            pattern={params.pattern}
            enabled={params.enabled}
            isPlaying={isAnyPlaying}
            depth={params.depth}
            elevationRange={params.elevationRange}
          />
        </div>

        {/* Motion Pattern Selector */}
        <div className="no-scrollbar mt-3.5 flex gap-2 overflow-x-auto pb-1">
          {MOTION_PATTERNS.map((pattern) => {
            const selected = params.pattern === pattern.id;
            return (
              <button
                key={pattern.id}
                type="button"
                onClick={() => onSelectPattern(pattern.id)}
                className="font-mono-tabular shrink-0 cursor-pointer whitespace-nowrap rounded-[14px] border px-4 py-2.5 text-[12.5px] transition-all duration-150 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#FFB5A7]"
                style={{
                  backgroundColor: selected
                    ? 'rgba(255, 181, 167, 0.22)'
                    : 'rgba(255, 255, 255, 0.06)',
                  borderColor: selected ? COLORS.cyan : 'rgba(255, 255, 255, 0.16)',
                  color: selected ? '#FFFFFF' : '#DDC4D2',
                  fontWeight: selected ? 700 : 500,
                }}
              >
                {pattern.label}
              </button>
            );
          })}
        </div>
      </StudioSectionCard>

      {/* Real-Time Reverb Card */}
      <ReverbSectionCard
        reverb={reverb}
        onToggleReverb={onToggleReverb}
        onSelectPreset={onSelectReverbPreset}
        onMixChange={(v) => onUpdateReverb('mix', v)}
        onSizeChange={(v) => onUpdateReverb('roomSize', v)}
        onToneChange={(v) => onUpdateReverb('tone', v)}
        onPreDelayChange={(v) => onUpdateReverb('preDelayMs', v)}
        onWidthChange={(v) => onUpdateReverb('stereoWidth', v)}
        onLowCutChange={(v) => onUpdateReverb('lowCutHz', v)}
        onDiffusionChange={(v) => onUpdateReverb('diffusion', v)}
        onModulationChange={(v) => onUpdateReverb('modulation', v)}
      />

      {/* 16D Acoustics Tuning Card */}
      <StudioSectionCard accent="violet">
        <StudioSectionHeader
          icon={SlidersHorizontal}
          title="16D Acoustics"
          subtitle="True ITD delay · spherical head-shadow · pinna cues"
          accentColor={COLORS.violet}
          trailing={
            <button
              type="button"
              onClick={onResetDefaults}
              className="flex cursor-pointer items-center gap-1.5 rounded-[12px] px-3 py-2 text-[12px] font-semibold transition-colors hover:bg-white/10 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#FFD8A8]"
              style={{ color: COLORS.amber }}
            >
              <RotateCcw size={15} />
              <span>Reset</span>
            </button>
          }
        />

        <div className="mt-3.5 space-y-2">
          <StudioSliderRow
            id="speed-hz"
            label="Orbit Speed"
            valueText={`${cycleSec}s / loop`}
            value={params.speedHz}
            min={0.03}
            max={0.35}
            step={0.005}
            onChange={(v) => onUpdateParam('speedHz', v)}
            accentColor={COLORS.cyan}
            enabled={params.enabled}
            helperText="Smooth speed around your head (default ~8s loop)"
          />
          <StudioSliderRow
            id="depth-3d"
            label="3D Depth"
            valueText={`${Math.round(params.depth * 100)}%`}
            value={params.depth}
            min={0.1}
            max={1}
            step={0.01}
            onChange={(v) => onUpdateParam('depth', v)}
            accentColor={COLORS.violet}
            enabled={params.enabled}
            helperText="Controls ITD time delay & front/back separation"
          />
          <StudioSliderRow
            id="head-shadow"
            label="Head Shadow (ILD)"
            valueText={`${Math.round(params.headShadow * 100)}%`}
            value={params.headShadow}
            min={0}
            max={1}
            step={0.01}
            onChange={(v) => onUpdateParam('headShadow', v)}
            accentColor={COLORS.amber}
            enabled={params.enabled}
            helperText="Natural high-frequency shadowing on the far ear"
          />
          <StudioSliderRow
            id="externalization"
            label="Externalization (Out-of-Head)"
            valueText={`${Math.round(params.externalization * 100)}%`}
            value={params.externalization}
            min={0}
            max={1}
            step={0.01}
            onChange={(v) => onUpdateParam('externalization', v)}
            accentColor={COLORS.emerald}
            enabled={params.enabled}
            helperText="Ultra-short Haas reflections — crisp, never muddy"
          />
          <StudioSliderRow
            id="elevation-arc"
            label="Elevation Arc"
            valueText={`${Math.round(params.elevationRange * 100)}%`}
            value={params.elevationRange}
            min={0}
            max={1}
            step={0.01}
            onChange={(v) => onUpdateParam('elevationRange', v)}
            accentColor={COLORS.cyan}
            enabled={params.enabled}
            helperText="Pinna air cues that lift the sound above your head"
          />
          <StudioSliderRow
            id="stereo-width"
            label="Stereo Width"
            valueText={`${Math.round(params.stereoWidth * 100)}%`}
            value={params.stereoWidth}
            min={0}
            max={1}
            step={0.01}
            onChange={(v) => onUpdateParam('stereoWidth', v)}
            accentColor={COLORS.violet}
            enabled={params.enabled}
            helperText="Keeps instruments wide instead of mono-narrow"
          />
          <StudioSliderRow
            id="bass-warmth"
            label="Bass Anchor"
            valueText={`${Math.round(params.bassWarmth * 100)}%`}
            value={params.bassWarmth}
            min={0}
            max={1}
            step={0.01}
            onChange={(v) => onUpdateParam('bassWarmth', v)}
            accentColor={COLORS.amber}
            enabled={params.enabled}
            helperText="Keeps sub-bass rich & warm while vocals orbit"
          />
        </div>
      </StudioSectionCard>

      {/* Lossless HD Audio Enhancer Card */}
      <LosslessSectionCard
        lossless={lossless}
        onToggle={onToggleLossless}
        onClarityChange={(v) => onUpdateLossless('clarity', v)}
        onAirChange={(v) => onUpdateLossless('airSparkle', v)}
        onBassChange={(v) => onUpdateLossless('bassTightness', v)}
        onWidthChange={(v) => onUpdateLossless('wideDetail', v)}
      />
    </div>
  );
}

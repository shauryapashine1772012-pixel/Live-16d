import { Waves } from 'lucide-react';
import { REVERB_PRESETS, type ReverbParams, type ReverbPresetMeta } from '../audio/models';
import {
  COLORS,
  StudioSectionCard,
  StudioSectionHeader,
  StudioSliderRow,
  StudioSwitch,
} from './StudioComponents';

export function ReverbSectionCard({
  reverb,
  onToggleReverb,
  onSelectPreset,
  onMixChange,
  onSizeChange,
  onToneChange,
  onPreDelayChange,
  onWidthChange,
  onLowCutChange,
  onDiffusionChange,
  onModulationChange,
}: {
  reverb: ReverbParams;
  onToggleReverb: () => void;
  onSelectPreset: (preset: ReverbPresetMeta) => void;
  onMixChange: (value: number) => void;
  onSizeChange: (value: number) => void;
  onToneChange: (value: number) => void;
  onPreDelayChange: (value: number) => void;
  onWidthChange: (value: number) => void;
  onLowCutChange: (value: number) => void;
  onDiffusionChange: (value: number) => void;
  onModulationChange: (value: number) => void;
}) {
  return (
    <StudioSectionCard accent={reverb.enabled ? 'emerald' : 'none'}>
      <StudioSectionHeader
        icon={Waves}
        title="Real-Time Reverb"
        subtitle="8 studio spaces · lightweight · background-ready"
        accentColor={COLORS.emerald}
        trailing={
          <StudioSwitch
            checked={reverb.enabled}
            onChange={onToggleReverb}
            accentColor={COLORS.emerald}
            label="Toggle Real-Time Reverb"
          />
        }
      />

      {/* Scrollable 8-space preset bar */}
      <div className="no-scrollbar mt-3 flex gap-2 overflow-x-auto pb-1">
        {REVERB_PRESETS.map((preset) => {
          const selected = reverb.enabled && reverb.preset === preset.id;
          return (
            <button
              key={preset.id}
              type="button"
              onClick={() => onSelectPreset(preset)}
              className="font-mono-tabular shrink-0 cursor-pointer whitespace-nowrap rounded-[14px] border px-4 py-2.5 text-[12.5px] transition-all duration-150 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#5CF2C4]"
              style={{
                backgroundColor: selected
                  ? 'rgba(92, 242, 196, 0.22)'
                  : 'rgba(255, 255, 255, 0.06)',
                borderColor: selected ? COLORS.emerald : 'rgba(255, 255, 255, 0.16)',
                color: selected ? '#FFFFFF' : '#DDC4D2',
                fontWeight: selected ? 700 : 500,
              }}
            >
              {preset.label}
            </button>
          );
        })}
      </div>

      <div className="mt-3.5 space-y-1.5">
        <StudioSliderRow
          id="reverb-mix"
          label="Mix (Wet)"
          valueText={`${Math.round(reverb.mix * 100)}%`}
          value={reverb.mix}
          min={0}
          max={0.85}
          step={0.01}
          onChange={onMixChange}
          accentColor={COLORS.emerald}
          enabled={reverb.enabled}
        />
        <StudioSliderRow
          id="reverb-size"
          label="Room Size / Decay"
          valueText={`${Math.round(reverb.roomSize * 100)}%`}
          value={reverb.roomSize}
          min={0.05}
          max={1}
          step={0.01}
          onChange={onSizeChange}
          accentColor={COLORS.cyan}
          enabled={reverb.enabled}
        />
        <StudioSliderRow
          id="reverb-tone"
          label="Tone / Damping"
          valueText={
            reverb.tone < 0.35 ? 'Warm' : reverb.tone > 0.72 ? 'Bright' : 'Balanced'
          }
          value={reverb.tone}
          min={0}
          max={1}
          step={0.01}
          onChange={onToneChange}
          accentColor={COLORS.amber}
          enabled={reverb.enabled}
        />
        <StudioSliderRow
          id="reverb-predelay"
          label="Pre-Delay"
          valueText={`${Math.round(reverb.preDelayMs)} ms`}
          value={reverb.preDelayMs}
          min={0}
          max={60}
          step={1}
          onChange={onPreDelayChange}
          accentColor={COLORS.violet}
          enabled={reverb.enabled}
        />
        <StudioSliderRow
          id="reverb-width"
          label="Stereo Width"
          valueText={`${Math.round(reverb.stereoWidth * 100)}%`}
          value={reverb.stereoWidth}
          min={0}
          max={1}
          step={0.01}
          onChange={onWidthChange}
          accentColor={COLORS.cyan}
          enabled={reverb.enabled}
        />
        <StudioSliderRow
          id="reverb-lowcut"
          label="Low Cut (Clean Bass)"
          valueText={`${Math.round(reverb.lowCutHz)} Hz`}
          value={reverb.lowCutHz}
          min={60}
          max={320}
          step={5}
          onChange={onLowCutChange}
          accentColor={COLORS.amber}
          enabled={reverb.enabled}
        />
        <StudioSliderRow
          id="reverb-diffusion"
          label="Diffusion"
          valueText={`${Math.round(reverb.diffusion * 100)}%`}
          value={reverb.diffusion}
          min={0.15}
          max={1}
          step={0.01}
          onChange={onDiffusionChange}
          accentColor={COLORS.emerald}
          enabled={reverb.enabled}
        />
        <StudioSliderRow
          id="reverb-mod"
          label="Shimmer / Modulation"
          valueText={`${Math.round(reverb.modulation * 100)}%`}
          value={reverb.modulation}
          min={0}
          max={1}
          step={0.01}
          onChange={onModulationChange}
          accentColor={COLORS.violet}
          enabled={reverb.enabled}
          helperText="Subtle alive chorus motion on long Hall, Cathedral & Dream tails"
        />
      </div>
    </StudioSectionCard>
  );
}

import { Sparkles } from 'lucide-react';
import { type LosslessParams } from '../audio/models';
import {
  COLORS,
  StudioSectionCard,
  StudioSectionHeader,
  StudioSliderRow,
  StudioSwitch,
} from './StudioComponents';

export function LosslessSectionCard({
  lossless,
  onToggle,
  onClarityChange,
  onAirChange,
  onBassChange,
  onWidthChange,
}: {
  lossless: LosslessParams;
  onToggle: () => void;
  onClarityChange: (value: number) => void;
  onAirChange: (value: number) => void;
  onBassChange: (value: number) => void;
  onWidthChange: (value: number) => void;
}) {
  return (
    <StudioSectionCard accent={lossless.enabled ? 'amber' : 'none'}>
      <StudioSectionHeader
        icon={Sparkles}
        title="Lossless HD Audio"
        subtitle="De-mud · vocal clarity · air sparkle · tight bass"
        accentColor={COLORS.amber}
        trailing={
          <StudioSwitch
            checked={lossless.enabled}
            onChange={onToggle}
            accentColor={COLORS.amber}
            label="Toggle Lossless HD Audio"
          />
        }
      />

      <div className="mt-3 space-y-1.5">
        <StudioSliderRow
          id="lossless-clarity"
          label="Vocal & Detail Clarity"
          valueText={`${Math.round(lossless.clarity * 100)}%`}
          value={lossless.clarity}
          min={0}
          max={1}
          step={0.01}
          onChange={onClarityChange}
          accentColor={COLORS.amber}
          enabled={lossless.enabled}
        />
        <StudioSliderRow
          id="lossless-air"
          label="Air Sparkle (Hi-Res)"
          valueText={`${Math.round(lossless.airSparkle * 100)}%`}
          value={lossless.airSparkle}
          min={0}
          max={1}
          step={0.01}
          onChange={onAirChange}
          accentColor={COLORS.cyan}
          enabled={lossless.enabled}
        />
        <StudioSliderRow
          id="lossless-bass"
          label="Bass Tightness"
          valueText={`${Math.round(lossless.bassTightness * 100)}%`}
          value={lossless.bassTightness}
          min={0}
          max={1}
          step={0.01}
          onChange={onBassChange}
          accentColor={COLORS.emerald}
          enabled={lossless.enabled}
        />
        <StudioSliderRow
          id="lossless-width"
          label="HD Stereo Detail"
          valueText={`${Math.round(lossless.wideDetail * 100)}%`}
          value={lossless.wideDetail}
          min={0}
          max={1}
          step={0.01}
          onChange={onWidthChange}
          accentColor={COLORS.violet}
          enabled={lossless.enabled}
        />
      </div>
    </StudioSectionCard>
  );
}

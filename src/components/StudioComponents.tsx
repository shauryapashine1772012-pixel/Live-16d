import React, { useState } from 'react';
import { type LucideIcon } from 'lucide-react';

export type GlassAccent = 'none' | 'cyan' | 'violet' | 'amber' | 'emerald';

const GLASS_CLASS: Record<GlassAccent, string> = {
  none: 'liquid-glass',
  cyan: 'liquid-glass liquid-glass-cyan',
  violet: 'liquid-glass liquid-glass-violet',
  amber: 'liquid-glass liquid-glass-amber',
  emerald: 'liquid-glass liquid-glass-emerald',
};

export const COLORS = {
  cyan: '#FFB5A7',
  amber: '#FFD8A8',
  violet: '#E58CFF',
  emerald: '#5CF2C4',
  coral: '#FF6B8B',
  obsidian: '#0E0510',
  textPrimary: '#FFF7FA',
  textSecondary: '#DDC4D2',
  textTertiary: '#A08096',
};

export function LiquidGlassBackdrop({
  customWallpaperUrl,
  wallpaperDim,
  children,
}: {
  customWallpaperUrl?: string;
  wallpaperDim: number;
  children: React.ReactNode;
}) {
  const [imgFailed, setImgFailed] = useState(false);
  const dim = Math.min(0.85, Math.max(0.15, wallpaperDim));
  const src =
    customWallpaperUrl && !imgFailed ? customWallpaperUrl : '/assets/midnight_aurora.jpg';

  return (
    <div className="relative min-h-screen w-full overflow-x-hidden bg-[#0E0510]">
      {/* Fixed wallpaper background */}
      <div className="pointer-events-none fixed inset-0 z-0">
        <img
          src={src}
          alt=""
          aria-hidden="true"
          onError={() => setImgFailed(true)}
          className="h-full w-full object-cover object-center"
        />
        {/* Measured vertical dim gradient matching LiquidGlassBackdrop */}
        <div
          className="absolute inset-0"
          style={{
            background: `linear-gradient(180deg,
              rgba(14, 5, 16, ${Math.min(0.92, Math.max(0.12, dim * 1.15))}) 0%,
              rgba(14, 5, 16, ${Math.min(0.86, Math.max(0.08, dim * 0.72))}) 35%,
              rgba(14, 5, 16, ${Math.min(0.90, Math.max(0.12, dim * 0.98))}) 70%,
              rgba(14, 5, 16, ${Math.min(0.95, Math.max(0.20, dim * 1.32))}) 100%)`,
          }}
        />
        {/* Ambient breathing aurora highlights */}
        <div
          className="animate-aura-pulse absolute inset-0"
          style={{
            background: `
              radial-gradient(circle at 22% 18%, rgba(255, 181, 167, 0.14) 0%, transparent 55%),
              radial-gradient(circle at 80% 65%, rgba(229, 140, 255, 0.15) 0%, transparent 60%)
            `,
          }}
        />
      </div>

      {/* Foreground app content */}
      <div className="relative z-10 min-h-screen w-full">{children}</div>
    </div>
  );
}

export function StudioSectionCard({
  accent = 'none',
  className = '',
  children,
}: {
  accent?: GlassAccent;
  className?: string;
  children: React.ReactNode;
}) {
  return (
    <section className={`${GLASS_CLASS[accent]} w-full p-[18px] ${className}`}>
      <div className="relative z-10">{children}</div>
    </section>
  );
}

export function StudioSectionHeader({
  icon: Icon,
  title,
  subtitle,
  accentColor = COLORS.cyan,
  trailing,
}: {
  icon: LucideIcon;
  title: string;
  subtitle?: string;
  accentColor?: string;
  trailing?: React.ReactNode;
}) {
  return (
    <div className="flex w-full items-center gap-3">
      <div
        className="flex h-[38px] w-[38px] shrink-0 items-center justify-center rounded-[13px]"
        style={{
          backgroundColor: `${accentColor}2D`,
          border: `1px solid ${accentColor}66`,
          boxShadow: 'inset 0 1px 0 rgba(255,255,255,0.42)',
        }}
      >
        <Icon size={19} style={{ color: accentColor }} strokeWidth={2} />
      </div>
      <div className="min-w-0 flex-1">
        <h2 className="font-display truncate text-[15px] font-semibold leading-[21px] text-[#FFF7FA]">
          {title}
        </h2>
        {subtitle && (
          <p className="mt-0.5 text-[12px] leading-[16px] text-[#DDC4D2]">{subtitle}</p>
        )}
      </div>
      {trailing && <div className="shrink-0">{trailing}</div>}
    </div>
  );
}

export function StudioSwitch({
  checked,
  onChange,
  accentColor = COLORS.cyan,
  label,
}: {
  checked: boolean;
  onChange: (next: boolean) => void;
  accentColor?: string;
  label: string;
}) {
  return (
    <div className="flex items-center gap-2">
      <span
        className="font-mono-tabular text-[11px] font-bold tracking-[0.04em]"
        style={{ color: checked ? accentColor : '#A08096' }}
      >
        {checked ? 'ON' : 'OFF'}
      </span>
      <button
        type="button"
        role="switch"
        aria-checked={checked}
        aria-label={label}
        onClick={() => onChange(!checked)}
        className="relative inline-flex h-[30px] w-[52px] shrink-0 cursor-pointer items-center rounded-full border p-[3px] transition-colors duration-200 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#FFB5A7]"
        style={{
          backgroundColor: checked ? accentColor : 'rgba(255, 255, 255, 0.14)',
          borderColor: checked ? 'rgba(255,255,255,0.45)' : 'rgba(255,255,255,0.22)',
        }}
      >
        <span
          className="pointer-events-none block h-[22px] w-[22px] rounded-full bg-white shadow-md transition-transform duration-200"
          style={{
            transform: checked ? 'translateX(22px)' : 'translateX(0px)',
          }}
        />
      </button>
    </div>
  );
}

export function StatusIndicator({
  label,
  active,
  activeColor = COLORS.emerald,
}: {
  label: string;
  active: boolean;
  activeColor?: string;
}) {
  const color = active ? activeColor : '#DDC4D2';
  return (
    <div
      className="flex shrink-0 items-center gap-2 rounded-full border px-3 py-1.5"
      style={{
        backgroundColor: active ? `${activeColor}26` : 'rgba(255,255,255,0.08)',
        borderColor: active ? `${activeColor}88` : 'rgba(255,255,255,0.22)',
      }}
    >
      <span
        className="h-[7px] w-[7px] rounded-full"
        style={{ backgroundColor: color }}
      />
      <span
        className="font-mono-tabular whitespace-nowrap text-[11px] font-bold tracking-[0.06em]"
        style={{ color }}
      >
        {label}
      </span>
    </div>
  );
}

export function StudioSliderRow({
  label,
  valueText,
  value,
  min,
  max,
  step = 0.01,
  onChange,
  accentColor = COLORS.cyan,
  enabled = true,
  helperText,
  id,
}: {
  label: string;
  valueText: string;
  value: number;
  min: number;
  max: number;
  step?: number;
  onChange: (value: number) => void;
  accentColor?: string;
  enabled?: boolean;
  helperText?: string;
  id?: string;
}) {
  const clamped = Math.min(max, Math.max(min, value));
  const progress = max > min ? ((clamped - min) / (max - min)) * 100 : 0;

  return (
    <div className="w-full">
      <div className="mb-0.5 flex items-center justify-between gap-3">
        <div className="min-w-0 flex-1">
          <label
            htmlFor={id}
            className="block text-[13px] font-semibold leading-[18px]"
            style={{ color: enabled ? '#FFF7FA' : 'rgba(221, 196, 210, 0.5)' }}
          >
            {label}
          </label>
          {helperText && (
            <p className="mt-0.5 text-[11.5px] leading-[15px] text-[#DDC4D2]/80">
              {helperText}
            </p>
          )}
        </div>
        <span
          className="font-mono-tabular shrink-0 whitespace-nowrap rounded-full border px-2.5 py-1 text-[11px] font-medium"
          style={{
            color: enabled ? accentColor : 'rgba(221, 196, 210, 0.5)',
            backgroundColor: enabled ? `${accentColor}24` : 'rgba(255,255,255,0.05)',
            borderColor: enabled ? `${accentColor}66` : 'rgba(255,255,255,0.12)',
          }}
        >
          {valueText}
        </span>
      </div>
      <input
        id={id}
        type="range"
        min={min}
        max={max}
        step={step}
        value={clamped}
        disabled={!enabled}
        onChange={(e) => onChange(parseFloat(e.target.value))}
        className="studio-slider"
        style={
          {
            '--slider-accent': accentColor,
            '--slider-progress': `${progress}%`,
          } as React.CSSProperties
        }
      />
    </div>
  );
}

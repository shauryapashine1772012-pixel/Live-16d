import { useRef } from 'react';
import { Image, RotateCcw } from 'lucide-react';
import {
  COLORS,
  StudioSectionCard,
  StudioSectionHeader,
  StudioSliderRow,
} from '../components/StudioComponents';

const PRESET_WALLPAPERS = [
  { id: 'aurora', label: 'Midnight Aurora', url: '/assets/midnight_aurora.jpg' },
  { id: 'velvet', label: 'Velvet Dusk', url: '/assets/velvet_dusk.jpg' },
];

export function ThemeScreen({
  customWallpaperUrl,
  wallpaperDim,
  onPickWallpaper,
  onSelectPresetWallpaper,
  onResetWallpaper,
  onWallpaperDimChange,
}: {
  customWallpaperUrl: string;
  wallpaperDim: number;
  onPickWallpaper: (file: File) => void;
  onSelectPresetWallpaper: (url: string, label: string) => void;
  onResetWallpaper: () => void;
  onWallpaperDimChange: (dim: number) => void;
}) {
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const hasCustom = Boolean(customWallpaperUrl);
  const previewSrc = customWallpaperUrl || '/assets/midnight_aurora.jpg';

  return (
    <div className="mx-auto flex w-full max-w-[680px] flex-col gap-3.5 px-4 pt-4 pb-28 sm:px-6 md:pb-12">
      <input
        ref={fileInputRef}
        type="file"
        accept="image/*"
        className="hidden"
        onChange={(e) => {
          const file = e.target.files?.[0];
          if (file) {
            onPickWallpaper(file);
            e.target.value = '';
          }
        }}
      />

      <header className="px-0.5">
        <h1 className="font-display text-[26px] font-bold leading-[32px] tracking-[-0.02em] text-[#FFF7FA]">
          Look &amp; Feel
        </h1>
        <p className="mt-0.5 text-[12px] text-[#DDC4D2]">
          Custom wallpaper &amp; Velvet Glass tint
        </p>
      </header>

      <StudioSectionCard accent="cyan">
        <StudioSectionHeader
          icon={Image}
          title="Background Wallpaper"
          subtitle={
            hasCustom
              ? 'Custom wallpaper active'
              : 'Default Midnight Aurora liquid glass'
          }
          accentColor={COLORS.cyan}
        />

        <div className="mt-4 flex items-center gap-3.5">
          <div
            className="h-[96px] w-[72px] shrink-0 overflow-hidden rounded-[14px] border"
            style={{ borderColor: `${COLORS.cyan}8C` }}
          >
            <img
              src={previewSrc}
              alt="Current wallpaper preview"
              className="h-full w-full object-cover"
            />
          </div>

          <div className="flex flex-1 flex-col gap-2">
            <button
              type="button"
              onClick={() => fileInputRef.current?.click()}
              className="flex h-[48px] w-full cursor-pointer items-center justify-center gap-2 rounded-[14px] border px-4 text-[13px] font-semibold text-white transition-colors hover:bg-white/10 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#FFB5A7]"
              style={{ borderColor: `${COLORS.cyan}A6` }}
            >
              <Image size={18} style={{ color: COLORS.cyan }} />
              <span className="whitespace-nowrap">Choose Wallpaper</span>
            </button>

            {hasCustom && (
              <button
                type="button"
                onClick={onResetWallpaper}
                className="flex h-[44px] w-full cursor-pointer items-center justify-center gap-2 rounded-[14px] border px-4 text-[12.5px] font-semibold transition-colors hover:bg-white/10 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#E58CFF]"
                style={{
                  borderColor: `${COLORS.violet}8C`,
                  color: COLORS.violet,
                }}
              >
                <RotateCcw size={16} />
                <span className="whitespace-nowrap">Use Default Aurora</span>
              </button>
            )}
          </div>
        </div>

        {/* Bundled wallpaper presets */}
        <div className="mt-4 grid grid-cols-2 gap-2.5">
          {PRESET_WALLPAPERS.map((wp) => {
            const isSelected =
              (wp.id === 'aurora' && !customWallpaperUrl) ||
              customWallpaperUrl === wp.url;
            return (
              <button
                key={wp.id}
                type="button"
                onClick={() => onSelectPresetWallpaper(wp.url, wp.label)}
                className="group relative flex h-[76px] cursor-pointer items-end overflow-hidden rounded-[16px] border p-2.5 text-left transition-all"
                style={{
                  borderColor: isSelected ? COLORS.cyan : 'rgba(255,255,255,0.18)',
                }}
              >
                <img
                  src={wp.url}
                  alt={wp.label}
                  className="absolute inset-0 h-full w-full object-cover transition-transform duration-300 group-hover:scale-105"
                />
                <div className="absolute inset-0 bg-gradient-to-t from-black/80 via-black/30 to-transparent" />
                <span className="relative z-10 text-[12px] font-semibold text-white">
                  {wp.label}
                </span>
              </button>
            );
          })}
        </div>

        <div className="mt-4">
          <StudioSliderRow
            id="wallpaper-dim"
            label="Wallpaper Dim"
            valueText={`${Math.round(wallpaperDim * 100)}%`}
            value={wallpaperDim}
            min={0.15}
            max={0.85}
            step={0.01}
            onChange={onWallpaperDimChange}
            accentColor={COLORS.cyan}
          />
        </div>
      </StudioSectionCard>
    </div>
  );
}

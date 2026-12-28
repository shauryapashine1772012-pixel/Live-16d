import { useEffect, useState } from 'react';
import { COLORS, LiquidGlassBackdrop } from '../components/StudioComponents';

export function SplashIntroScreen({
  onFinished,
  customWallpaperUrl,
  wallpaperDim,
}: {
  onFinished: () => void;
  customWallpaperUrl: string;
  wallpaperDim: number;
}) {
  const [revealed, setRevealed] = useState(false);
  const [progress, setProgress] = useState(0);

  useEffect(() => {
    const raf = requestAnimationFrame(() => {
      setRevealed(true);
      setProgress(100);
    });
    const timer = window.setTimeout(() => {
      onFinished();
    }, 1800);
    return () => {
      cancelAnimationFrame(raf);
      window.clearTimeout(timer);
    };
  }, [onFinished]);

  return (
    <div
      role="button"
      tabIndex={0}
      aria-label="Enter Live 16D"
      onClick={onFinished}
      onKeyDown={(e) => {
        if (e.key === 'Enter' || e.key === ' ') onFinished();
      }}
      className="fixed inset-0 z-50 cursor-pointer"
    >
      <LiquidGlassBackdrop customWallpaperUrl={customWallpaperUrl} wallpaperDim={wallpaperDim}>
        <div className="relative flex min-h-screen w-full items-center justify-center px-6">
          {/* Ambient radial aura ring */}
          <div
            className="animate-splash-pulse pointer-events-none absolute h-[320px] w-[320px] rounded-full border border-white/25 sm:h-[400px] sm:w-[400px]"
            style={{
              background: `radial-gradient(circle, ${COLORS.cyan}38 0%, ${COLORS.violet}24 48%, transparent 72%)`,
            }}
          />

          {/* Liquid Glass Intro Card */}
          <div
            className="liquid-glass liquid-glass-cyan relative z-10 flex w-full max-w-[440px] flex-col items-center rounded-[36px] px-6 py-9 text-center transition-all duration-700"
            style={{
              opacity: revealed ? 1 : 0,
              transform: revealed ? 'scale(1)' : 'scale(0.88)',
            }}
          >
            <div
              className="font-mono-tabular rounded-full border px-3.5 py-1.5 text-[10px] font-bold tracking-[0.2em]"
              style={{
                color: COLORS.cyan,
                backgroundColor: 'rgba(255,255,255,0.12)',
                borderColor: 'rgba(255, 181, 167, 0.55)',
              }}
            >
              VELVET GLASS
            </div>

            <h1
              className="font-display mt-5 bg-clip-text text-[36px] font-bold tracking-[0.12em] text-transparent sm:text-[42px]"
              style={{
                backgroundImage: `linear-gradient(120deg, #FFFFFF 0%, ${COLORS.cyan} 52%, ${COLORS.violet} 100%)`,
              }}
            >
              丂卄卂ㄩ尺ㄚ卂
            </h1>

            <p className="font-display mt-2.5 text-[15px] font-medium tracking-[0.08em] text-[#DDC4D2]">
              Real-Time Binaural 16D
            </p>

            <div className="mt-6 h-[3.5px] w-[156px] overflow-hidden rounded-full bg-white/15">
              <div
                className="h-full rounded-full transition-[width] duration-[1650ms] ease-linear"
                style={{
                  width: `${progress}%`,
                  backgroundColor: COLORS.cyan,
                }}
              />
            </div>

            <p className="font-mono-tabular mt-3.5 text-[10.5px] tracking-[0.06em] text-[#DDC4D2]/70">
              Tap anywhere to enter
            </p>
          </div>
        </div>
      </LiquidGlassBackdrop>
    </div>
  );
}

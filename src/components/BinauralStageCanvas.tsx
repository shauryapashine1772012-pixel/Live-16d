import { useEffect, useRef } from 'react';
import { MotionPattern, type BinauralTelemetry } from '../audio/models';
import { COLORS } from './StudioComponents';

function hexToRgb(hex: string): [number, number, number] {
  const clean = hex.replace('#', '');
  const n = parseInt(clean, 16);
  return [(n >> 16) & 255, (n >> 8) & 255, n & 255];
}

function lerpColor(hexA: string, hexB: string, t: number): string {
  const k = Math.min(1, Math.max(0, t));
  const [r1, g1, b1] = hexToRgb(hexA);
  const [r2, g2, b2] = hexToRgb(hexB);
  const r = Math.round(r1 + (r2 - r1) * k);
  const g = Math.round(g1 + (g2 - g1) * k);
  const b = Math.round(b1 + (b2 - b1) * k);
  return `rgb(${r}, ${g}, ${b})`;
}

function withAlpha(rgbOrHex: string, alpha: number): string {
  if (rgbOrHex.startsWith('rgb(')) {
    return rgbOrHex.replace('rgb(', 'rgba(').replace(')', `, ${alpha})`);
  }
  const [r, g, b] = hexToRgb(rgbOrHex);
  return `rgba(${r}, ${g}, ${b}, ${alpha})`;
}

export function BinauralStageCanvas({
  telemetry,
  pattern,
  enabled,
  isPlaying,
  depth,
  elevationRange,
}: {
  telemetry: BinauralTelemetry;
  pattern: MotionPattern;
  enabled: boolean;
  isPlaying: boolean;
  depth: number;
  elevationRange: number;
}) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const containerRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    const canvas = canvasRef.current;
    const container = containerRef.current;
    if (!canvas || !container) return;

    const width = container.clientWidth;
    const height = container.clientHeight;
    if (width <= 0 || height <= 0) return;

    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    if (canvas.width !== Math.round(width * dpr) || canvas.height !== Math.round(height * dpr)) {
      canvas.width = Math.round(width * dpr);
      canvas.height = Math.round(height * dpr);
    }

    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    ctx.save();
    ctx.scale(dpr, dpr);
    ctx.clearRect(0, 0, width, height);

    const cx = width / 2;
    const cy = height / 2;
    const maxR = Math.min(width, height) * 0.43;
    const clampedDepth = Math.min(1, Math.max(0.1, depth));
    const orbitR = maxR * (0.58 + 0.36 * clampedDepth);

    // 1. Central aura glow
    const auraColor = enabled ? (isPlaying ? COLORS.cyan : COLORS.violet) : '#FFFFFF';
    const auraGrad = ctx.createRadialGradient(cx, cy, 0, cx, cy, maxR * 1.18);
    auraGrad.addColorStop(0, withAlpha(auraColor, isPlaying && enabled ? 0.22 : 0.11));
    auraGrad.addColorStop(0.55, withAlpha(COLORS.violet, enabled ? 0.09 : 0.03));
    auraGrad.addColorStop(1, 'rgba(0,0,0,0)');
    ctx.fillStyle = auraGrad;
    ctx.beginPath();
    ctx.arc(cx, cy, maxR * 1.18, 0, Math.PI * 2);
    ctx.fill();

    // 2. Concentric guide rings
    for (const scale of [0.42, 0.72, 1.0]) {
      ctx.save();
      ctx.strokeStyle = `rgba(255, 255, 255, ${scale === 1.0 ? 0.16 : 0.09})`;
      ctx.lineWidth = scale === 1.0 ? 1.2 : 0.85;
      if (scale === 0.72) {
        ctx.setLineDash([6, 7]);
      }
      ctx.beginPath();
      ctx.arc(cx, cy, maxR * scale, 0, Math.PI * 2);
      ctx.stroke();
      ctx.restore();
    }

    // 3. Crosshair axes
    ctx.strokeStyle = 'rgba(255, 255, 255, 0.08)';
    ctx.lineWidth = 0.9;
    ctx.beginPath();
    ctx.moveTo(cx, cy - maxR);
    ctx.lineTo(cx, cy + maxR);
    ctx.moveTo(cx - maxR, cy);
    ctx.lineTo(cx + maxR, cy);
    ctx.stroke();

    // 4. Orbit trajectory path
    const steps = 96;
    const elAmp = 42 * elevationRange;
    ctx.save();
    ctx.beginPath();
    for (let i = 0; i <= steps; i++) {
      const phi = (2 * Math.PI * i) / steps;
      let azRad = phi;
      let elDeg = 0;
      switch (pattern) {
        case MotionPattern.ORBIT_360:
          azRad = phi;
          elDeg = Math.sin(phi * 2) * elAmp * 0.45;
          break;
        case MotionPattern.SPIRAL_3D:
          azRad = phi;
          elDeg = Math.sin(phi * 0.5) * elAmp * 1.15;
          break;
        case MotionPattern.FIGURE_8:
          azRad = Math.sin(phi) * (Math.PI * 0.88);
          elDeg = Math.sin(phi * 2) * elAmp * 0.72;
          break;
        case MotionPattern.CROSS_WAVE:
          azRad = Math.sin(phi) * (Math.PI * 0.62);
          elDeg = Math.cos(phi * 2) * elAmp * 0.34;
          break;
      }
      const elNorm = Math.min(1, Math.max(-1, elDeg / 50));
      const r = orbitR * (1 - Math.max(0, elNorm) * 0.16);
      const x = cx + Math.sin(azRad) * r;
      const y = cy - Math.cos(azRad) * r - elNorm * orbitR * 0.1;
      if (i === 0) ctx.moveTo(x, y);
      else ctx.lineTo(x, y);
    }

    const sweepAlpha = enabled ? 0.58 : 0.18;
    const pathGrad = ctx.createLinearGradient(cx - orbitR, cy - orbitR, cx + orbitR, cy + orbitR);
    pathGrad.addColorStop(0, withAlpha(COLORS.cyan, sweepAlpha));
    pathGrad.addColorStop(0.5, withAlpha(COLORS.amber, enabled ? 0.48 : 0.14));
    pathGrad.addColorStop(1, withAlpha(COLORS.violet, sweepAlpha));
    ctx.strokeStyle = pathGrad;
    ctx.lineWidth = 2;
    ctx.lineCap = 'round';
    ctx.stroke();
    ctx.restore();

    // 5. Listener head (center)
    const headRadius = maxR * 0.21;
    const leftLevel = isPlaying ? telemetry.leftLevel : 0.15;
    const rightLevel = isPlaying ? telemetry.rightLevel : 0.15;

    // Front-facing nose marker
    ctx.fillStyle = enabled ? withAlpha(COLORS.cyan, 0.74) : 'rgba(255,255,255,0.28)';
    ctx.beginPath();
    ctx.moveTo(cx - headRadius * 0.24, cy - headRadius * 0.88);
    ctx.lineTo(cx, cy - headRadius * 1.24);
    ctx.lineTo(cx + headRadius * 0.24, cy - headRadius * 0.88);
    ctx.closePath();
    ctx.fill();

    // Ear cups
    const earW = headRadius * 0.26;
    const earH = headRadius * 0.58;
    const leftGlow = Math.min(1, Math.max(0.25, 0.35 + leftLevel * 0.65));
    const rightGlow = Math.min(1, Math.max(0.25, 0.35 + rightLevel * 0.65));

    ctx.fillStyle = withAlpha(enabled ? COLORS.cyan : '#FFFFFF', leftGlow);
    ctx.beginPath();
    ctx.roundRect(cx - headRadius - earW * 0.65, cy - earH * 0.5, earW, earH, earW * 0.5);
    ctx.fill();

    ctx.fillStyle = withAlpha(enabled ? COLORS.amber : '#FFFFFF', rightGlow);
    ctx.beginPath();
    ctx.roundRect(cx + headRadius - earW * 0.35, cy - earH * 0.5, earW, earH, earW * 0.5);
    ctx.fill();

    // Headphone headband arc
    ctx.strokeStyle = 'rgba(255,255,255,0.48)';
    ctx.lineWidth = 2.6;
    ctx.lineCap = 'round';
    ctx.beginPath();
    ctx.ellipse(
      cx,
      cy,
      headRadius * 1.06,
      headRadius * 0.96,
      0,
      Math.PI * 1.06,
      Math.PI * 1.94,
    );
    ctx.stroke();

    // Head sphere
    const headGrad = ctx.createRadialGradient(
      cx - headRadius * 0.28,
      cy - headRadius * 0.28,
      0,
      cx,
      cy,
      headRadius * 1.25,
    );
    headGrad.addColorStop(0, 'rgba(255,255,255,0.24)');
    headGrad.addColorStop(0.55, withAlpha(COLORS.violet, 0.28));
    headGrad.addColorStop(1, 'rgba(26, 9, 32, 0.92)');
    ctx.fillStyle = headGrad;
    ctx.beginPath();
    ctx.arc(cx, cy, headRadius, 0, Math.PI * 2);
    ctx.fill();

    ctx.strokeStyle = `rgba(255,255,255,${enabled ? 0.52 : 0.25})`;
    ctx.lineWidth = 1.4;
    ctx.stroke();

    // Ear ripple rings during active playback
    if (leftLevel > 0.2 && enabled) {
      ctx.strokeStyle = withAlpha(COLORS.cyan, Math.min(0.45, leftLevel * 0.45));
      ctx.lineWidth = 1.5;
      ctx.beginPath();
      ctx.arc(cx - headRadius * 1.05, cy, earH * (0.65 + leftLevel * 0.55), 0, Math.PI * 2);
      ctx.stroke();
    }
    if (rightLevel > 0.2 && enabled) {
      ctx.strokeStyle = withAlpha(COLORS.amber, Math.min(0.45, rightLevel * 0.45));
      ctx.lineWidth = 1.5;
      ctx.beginPath();
      ctx.arc(cx + headRadius * 1.05, cy, earH * (0.65 + rightLevel * 0.55), 0, Math.PI * 2);
      ctx.stroke();
    }

    // 6. Active orbiting sound orb
    const azRad = (telemetry.azimuthDeg * Math.PI) / 180;
    const elNorm = Math.min(1, Math.max(-1, telemetry.elevationDeg / 50));
    const projectedR = orbitR * (1 - Math.max(0, elNorm) * 0.16);
    const orbX = cx + Math.sin(azRad) * projectedR;
    const orbY = cy - Math.cos(azRad) * projectedR - elNorm * maxR * 0.1;

    const frontMix = Math.min(1, Math.max(0, (Math.cos(azRad) + 1) * 0.5));
    const baseOrbColor = !enabled
      ? 'rgba(255,255,255,0.5)'
      : lerpColor(
          lerpColor(COLORS.violet, COLORS.cyan, frontMix),
          COLORS.amber,
          Math.max(0, elNorm) * 0.72,
        );

    // Beam line from head to orb
    const lineGrad = ctx.createLinearGradient(cx, cy, orbX, orbY);
    lineGrad.addColorStop(0, withAlpha(baseOrbColor, 0.08));
    lineGrad.addColorStop(1, withAlpha(baseOrbColor, 0.58));
    ctx.strokeStyle = lineGrad;
    ctx.lineWidth = 2;
    ctx.lineCap = 'round';
    ctx.beginPath();
    ctx.moveTo(cx, cy);
    ctx.lineTo(orbX, orbY);
    ctx.stroke();

    const orbScale = 1 + elNorm * 0.22 + (frontMix - 0.5) * 0.18;
    const glowR = 29 * orbScale;
    const orbGlow = ctx.createRadialGradient(orbX, orbY, 0, orbX, orbY, glowR);
    orbGlow.addColorStop(0, withAlpha(baseOrbColor, enabled ? 0.58 : 0.18));
    orbGlow.addColorStop(0.5, withAlpha(baseOrbColor, enabled ? 0.18 : 0.04));
    orbGlow.addColorStop(1, 'rgba(0,0,0,0)');
    ctx.fillStyle = orbGlow;
    ctx.beginPath();
    ctx.arc(orbX, orbY, glowR, 0, Math.PI * 2);
    ctx.fill();

    // Solid core
    ctx.fillStyle = baseOrbColor;
    ctx.beginPath();
    ctx.arc(orbX, orbY, 10.5 * orbScale, 0, Math.PI * 2);
    ctx.fill();

    // Specular highlight
    ctx.fillStyle = '#FFFFFF';
    ctx.beginPath();
    ctx.arc(orbX - 1.5, orbY - 1.5, 4.5 * orbScale, 0, Math.PI * 2);
    ctx.fill();

    // Outer halo ring
    ctx.strokeStyle = 'rgba(255,255,255,0.74)';
    ctx.lineWidth = 1.2;
    ctx.beginPath();
    ctx.arc(orbX, orbY, 14 * orbScale, 0, Math.PI * 2);
    ctx.stroke();

    ctx.restore();
  }, [telemetry, pattern, enabled, isPlaying, depth, elevationRange]);

  const posColor = !enabled
    ? '#DDC4D2'
    : telemetry.positionLabel.includes('REAR')
      ? COLORS.violet
      : COLORS.cyan;

  return (
    <div className="flex w-full flex-col items-center">
      <div
        ref={containerRef}
        className="relative aspect-[1.16/1] w-full max-w-[440px] select-none"
      >
        <canvas ref={canvasRef} className="block h-full w-full" />
        <span className="font-mono-tabular pointer-events-none absolute top-0.5 left-1/2 -translate-x-1/2 text-[10px] tracking-[0.12em] text-[#DDC4D2]/80">
          FRONT
        </span>
        <span
          className="font-mono-tabular pointer-events-none absolute bottom-0.5 left-1/2 -translate-x-1/2 text-[10px] tracking-[0.12em]"
          style={{ color: withAlpha(COLORS.violet, 0.85) }}
        >
          BEHIND
        </span>
        <span
          className="font-mono-tabular pointer-events-none absolute top-1/2 left-2.5 -translate-y-1/2 text-[11px] font-bold"
          style={{ color: withAlpha(COLORS.cyan, 0.85) }}
        >
          L
        </span>
        <span
          className="font-mono-tabular pointer-events-none absolute top-1/2 right-2.5 -translate-y-1/2 text-[11px] font-bold"
          style={{ color: withAlpha(COLORS.amber, 0.85) }}
        >
          R
        </span>
      </div>

      {/* Live readout tiles */}
      <div className="mt-2 grid w-full grid-cols-[1.35fr_0.9fr_0.75fr] gap-2">
        <TelemetryTile
          label="POSITION"
          value={telemetry.positionLabel}
          accent={posColor}
        />
        <TelemetryTile
          label="ITD DELAY"
          value={`${Math.round(telemetry.itdMicros)} µs`}
          accent={COLORS.amber}
        />
        <TelemetryTile
          label="HEIGHT"
          value={`${telemetry.elevationDeg >= 0 ? '+' : ''}${Math.round(telemetry.elevationDeg)}°`}
          accent={COLORS.violet}
        />
      </div>
    </div>
  );
}

function TelemetryTile({
  label,
  value,
  accent,
}: {
  label: string;
  value: string;
  accent: string;
}) {
  return (
    <div
      className="flex flex-col items-center justify-center rounded-[14px] border px-2.5 py-1.5"
      style={{
        backgroundColor: 'rgba(255, 255, 255, 0.06)',
        borderColor: `${accent}4D`,
      }}
    >
      <span className="font-mono-tabular text-[9.5px] tracking-[0.08em] text-[#DDC4D2]/75">
        {label}
      </span>
      <span
        className="font-mono-tabular mt-0.5 truncate text-[11px] font-bold"
        style={{ color: accent }}
      >
        {value}
      </span>
    </div>
  );
}

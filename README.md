# Live 16D

Real-time binaural 16D spatial audio studio rebuilt as a React + TypeScript + Vite web application using the Web Audio API.

## Features
- **Real-Time Binaural 16D DSP Engine**: Woodworth spherical-head ITD delay line with 4-point Hermite cubic interpolation, Brown & Duda head-shadow ILD filters, outer-ear pinna front/back & elevation spectral cues, anchored bass crossover, mid/side stereo preservation, and micro Haas early-reflections.
- **3 Audio Sources**:
  - **My Song**: Play local MP3, M4A, WAV, FLAC, or OGG files routed 100% through the 16D engine with zero dry doubling, seek bar, and loop toggle.
  - **Test 16D**: Built-in 116 BPM ambient-electronic chord loop for instant headphone audition.
  - **Live Apps**: Real-time browser tab/system audio capture via `getDisplayMedia` with silent/permission hints.
- **Binaural 16D Stage**: Live high-DPI canvas visualizing the orbiting sound source, listener head, ear levels, motion trajectory, azimuth position, ITD delay (µs), and elevation angle.
- **4 Motion Patterns**: `360° Orbit`, `3D Spiral`, `Figure-8`, and `Ear Wave`.
- **Real-Time Reverb**: 8 studio presets (`Room`, `Studio`, `Plate`, `Hall`, `Concert`, `Stadium`, `Cathedral`, `Dream`) with Mix, Room Size, Tone, Pre-Delay, Stereo Width, Low Cut, Diffusion, and Shimmer/Modulation controls.
- **16D Acoustics**: Orbit Speed, 3D Depth, Head Shadow (ILD), Externalization, Elevation Arc, Stereo Width, and Bass Anchor sliders with Reset.
- **Lossless HD Audio**: Sub-rumble HP cleanup, de-mud cut, vocal presence lift, air brilliance exciter, and stereo detail widener.
- **Velvet Glass Theme**: Bundled Midnight Aurora & Velvet Dusk wallpapers, custom wallpaper upload, and adjustable wallpaper dim persisted in `localStorage`.

## Scripts
- `npm run dev` — Start development server on port 3000
- `npm run build` — Build production bundle
- `npm run lint` — Type-check with TypeScript

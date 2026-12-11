# Glass Components Android

Standalone Jetpack Compose + AGSL Liquid Glass component library and interactive showcase app, porting the optical refraction, RGB chromatic dispersion, smooth-union gooey droplets, and damped spring physics of [liquidglass.onemorethink.dev](https://liquidglass.onemorethink.dev) to Android.

## Included Components (`com.glasscomponents.android.glass`)

1. **GlassButton** (`LiquidGlassButtonExact.kt`) — Clear & Tinted liquid glass pills/circles, SM/MD/LG/XL sizes, out-of-phase X/Y wobble, fingertip specular glow, elastic gel-pull, letter-by-letter `GlassSwap`, and iOS 26 disabled glass.
2. **GlassButtonGroup & GlassMenu** (`LiquidGlassButtonGroupExact.kt`) — Shared single-lens horizontal/vertical button groups, separators & static text, 320ms `GlassReveal` icon-to-label expansion (1200ms touch hold), Default/Quick tempo, and `MENU` asymmetric pour-morph floating menu.
3. **GlassInput & GlassInputError** (`LiquidGlassInputExact.kt`) — Frosted optical field (`tint=0.74`, `blur=3.5dp`, `0.85dp` hairline outline, `swell=false`), AGSL polynomial smooth-union clear-button droplet (`dropletOut`/`dropletIn`), 200ms horizontal validation shake (`INPUT_SHAKE`), and spring-animated blurred floating error pill (`INPUT_ERROR`).
4. **GlassTabs** (`LiquidGlassExactKit.kt`) — Traveling clear refracting glass lens pill with concurrent frame-stepped springs and drag/tap support.
5. **GlassCard** (`LiquidGlassExactKit.kt`) — Translucent quarter-circle thick bevel refraction (`1 - sqrt((2 - x) * x)`), 5-tap chromatic dispersion, configurable blur/tint, and diagonal Fresnel shine.
6. **RangeSlider** (`LiquidGlassExactKit.kt`) — Resting frosted pill thumb that morphs into a wide transparent refracting lens on touch/drag.
7. **Switch** (`LiquidGlassExactKit.kt`) — Resting frosted knob that expands into a clear refracting lens across the track with flick/drag physics.
8. **DateReel** (`LiquidGlassExactKit.kt`) — 3D cylindrical inertia wheel picker with rubber-band bounds and staggered reveal.

## Optical Rendering

- **Android 13+ (API 33+)**: Real-time `RuntimeShader` (AGSL) + `RenderEffect` refraction, RGB chromatic dispersion, bevel height fields, smooth-union gooey droplets, and live `GraphicsLayer` backdrop capture (`GlassBackdropBox`).
- **Android 12–12L (API 31–32)**: Hardware `RenderEffect.createBlurEffect` Gaussian frost + live `GraphicsLayer` 2-zone optical bevel lens refraction + vibrancy boost + chromatic prism rim (`LiquidGlassCompat.kt`).
- **Android 8.0–11 (API 26–30)**: Live hardware `GraphicsLayer` 2-zone optical bevel lens refraction + 4-tap radial optical bokeh frost + Bezier gooey droplet bridge + two-layer soft shadows (`BlurMaskFilter` on API 28–30, Gaussian rings on API 26–27).

## Build & Test

```powershell
# Unit tests
.\gradlew.bat :app:testDebugUnitTest

# Build debug APK (archived to D:\apk\glass-components-android by default)
.\scripts\build-apk.ps1
```

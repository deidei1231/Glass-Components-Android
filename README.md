# Glass Components Android

Standalone Jetpack Compose + AGSL Liquid Glass component library and interactive showcase app, porting the optical refraction, RGB chromatic dispersion, smooth-union gooey droplets, and damped spring physics of [liquidglass.onemorethink.dev](https://liquidglass.onemorethink.dev) to Android.

## Included Components (`com.glasscomponents.android.glass`)

The gallery has 23 entries. The Compose functions are internal to the existing app module. Each example has a state menu in the top-right corner. See the [implementation plan](docs/组件补齐计划.md) and [Ant Design comparison](docs/AntDesign组件对照.md).

1. **GlassButton** (`LiquidGlassButtonExact.kt`) — Clear & Tinted liquid glass pills/circles, SM/MD/LG/XL sizes, out-of-phase X/Y wobble, fingertip specular glow, elastic gel-pull, letter-by-letter `GlassSwap`, and iOS 26 disabled glass.
2. **GlassButtonGroup & GlassMenu** (`LiquidGlassButtonGroupExact.kt`) — Shared single-lens horizontal/vertical button groups, separators & static text, 320ms `GlassReveal` icon-to-label expansion (1200ms touch hold), Default/Quick tempo, and `MENU` asymmetric pour-morph floating menu.
3. **GlassInput & GlassInputError** (`LiquidGlassInputExact.kt`) — Frosted optical field (`tint=0.74`, `blur=3.5dp`, `0.85dp` hairline outline, `swell=false`), AGSL polynomial smooth-union clear-button droplet (`dropletOut`/`dropletIn`), 200ms horizontal validation shake (`INPUT_SHAKE`), and spring-animated blurred floating error pill (`INPUT_ERROR`).
4. **GlassTabs** (`LiquidGlassExactKit.kt`) — Traveling clear refracting glass lens pill with concurrent frame-stepped springs and drag/tap support.
5. **GlassCard** (`LiquidGlassExactKit.kt`) — Translucent quarter-circle thick bevel refraction (`1 - sqrt((2 - x) * x)`), 5-tap chromatic dispersion, configurable blur/tint, and diagonal Fresnel shine.
6. **RangeSlider** (`LiquidGlassExactKit.kt`) — Resting frosted pill thumb that morphs into a wide transparent refracting lens on touch/drag.
7. **Switch** (`LiquidGlassExactKit.kt`) — Resting frosted knob that expands into a clear refracting lens across the track with flick/drag physics.
8. **DateReel** (`LiquidGlassExactKit.kt`) — 3D cylindrical inertia wheel picker with rubber-band bounds and staggered reveal.
9. **Select** (`GlassPopups.kt`) — Controlled single selection, disabled options, scrolling and adaptive placement.
10. **Dropdown Menu** (`GlassPopups.kt`) — Action lists anchored to a button or toolbar.
11. **Popover** (`GlassPopups.kt`) — In-place panel with a custom content slot.
12. **Menu** (`GlassPopups.kt`) — Grouped commands, shortcut hints, checked items and nested lists.
13. **Action Button** (`GlassActions.kt`) — Merging droplet, suspend action, pending, retry, success and reset.
14. **Slide to Confirm** (`GlassActions.kt`) — Drag threshold, spring return, confirmation ring and duplicate submission protection.
15. **Search** (`GlassSearch.kt`) — Source filters, ranked local matches, cancellable asynchronous results and keyboard selection.
16. **Checkbox** (`GlassControls.kt`) — Animated mark under a lens with a toggleable label.
17. **Badge** (`GlassControls.kt`) — Scrolling or stationary text behind a refracting capsule.
18. **Accordion** (`GlassControls.kt`) — Expanding pills with previous/next controls or compact tiles.
19. **Dialog** (`GlassControls.kt`) — Modal editor and alert, validation and asynchronous confirmation.
20. **Toast** (`GlassToast.kt`) — Stacked notices with swipe dismissal, undo and in-place progress updates.
21. **Sweep** (`GlassSweep.kt`) — Full-screen page transitions from the bottom, left or a configurable center.
22. **Drawer** (`GlassDrawer.kt`) — Bottom by default, with optional side panels and drag dismissal.
23. **Message** (`GlassToast.kt`) — Top messages, separate from bottom Toast notifications.

### Integration

Place `GlassOverlayHost` inside the overlays of `GlassBackdropBox` to keep anchored panels and the live backdrop in the same coordinate space. Wrap only pages that need notices in `ExactLiquidGlassToast` or `ExactLiquidGlassMessage`. Keep a `remember { GlassToastState() }` per host. Use `show` to obtain a notice ID and `update` to replace it.

Pass a suspend callback to either confirmation control. A successful return locks the control until `resetKey` changes. Throwing an exception enables retry. The examples use local data and delays. For Sweep, change the page value after the operation succeeds. The transition composes both pages briefly, so keep side effects outside the page renderer.

## Optical Rendering

- **Android 13+ (API 33+)**: Real-time `RuntimeShader` (AGSL) + `RenderEffect` refraction, RGB chromatic dispersion, bevel height fields, smooth-union gooey droplets, and live `GraphicsLayer` backdrop capture (`GlassBackdropBox`).
- **Android 12–12L (API 31–32)**: Hardware `RenderEffect.createBlurEffect` Gaussian frost + live `GraphicsLayer` 2-zone optical bevel lens refraction + vibrancy boost + chromatic prism rim (`LiquidGlassCompat.kt`).
- **Android 8.0–11 (API 26–30)**: Live hardware `GraphicsLayer` 2-zone optical bevel lens refraction + 4-tap radial optical bokeh frost + Bezier gooey droplet bridge + two-layer soft shadows (`BlurMaskFilter` on API 28–30, Gaussian rings on API 26–27).

## Build & Test

On Windows, run `.\scripts\open-preview.ps1` to open the installed showcase on the existing `GlassShowcase_API_35` AVD. A cold launch uses host OpenGL with Vulkan disabled. A running emulator on port 5570 keeps its current renderer.

```powershell
# Unit tests, lint and debug build
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug

# Build debug APK (archived to D:\apk\glass-components-android by default)
.\scripts\build-apk.ps1
```

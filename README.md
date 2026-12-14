# Iguanodon Launcher

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)
[![Platform: Android 8.0+](https://img.shields.io/badge/Android-8.0%2B%20(SDK%2026--37)-3DDC84.svg)](https://developer.android.com)
[![Renderer: Vulkan 1.3 SDF](https://img.shields.io/badge/Renderer-Vulkan%201.3%20SDF-AC162C.svg)](https://github.com/emilieroberts/iguanodon)

A hardware-accelerated **Vulkan 1.3 SDF Android Home Launcher** (`com.emilieroberts.iguanodonlauncher`) built on [**Iguanodon**](https://github.com/emilieroberts/iguanodon) (`libiguanodon_ffi.so` + pure `androidx.compose.runtime` `:iguanodon-compose`), engineered for **120Hz LTPO OLED** devices (Android 17 / SDK 37, 16 KB ELF page alignment) and compatible with Android 8.0+ (`minSdk 26`).

**100% offline & telemetry-free**: Iguanodon Launcher does not request `android.permission.INTERNET` and stores all workspace layouts and settings locally on your device.

---

## Features

- **Translucent Vulkan Swapchain & Atmospheric Shaders**
  - Composites per-pixel premultiplied Vulkan glass (`VK_COMPOSITE_ALPHA_PRE_MULTIPLIED_BIT_KHR` + `WINDOW_FORMAT_RGBA_8888`) directly over Android's live or static system wallpaper, with panoramic wallpaper parallax scrolling.
  - **Built-in Panoramic Vulkan Backdrops**: *Electric Jellyfish*, *Aurora Luminosity*, *Water Ripple Caustics*, and *Obsidian Ember Glow*, plus an optional **Wallpaper Jellyfish (Underneath)** bioluminescent layer with 9 colour presets and a live HSV custom colour picker.
  - **Non-Blocking Global Atmospheric Screen Shaders**: *Rain Drops*, *Atmospheric Fog*, *Smoke Rising*, *Candlelight Reflection*, and *Monarch Butterflies* rendered at up to 120 FPS with configurable size, intensity, density, and irregularity while passing 100% of touches cleanly through.
  - **Refractive Glass & Volumetric Borders**: Live sliders for glass surface opacity (`6%-94%`), specular refraction, theme families (Dark & Light polarity synced to system bars), border glow shaders, and per-icon corona shaders (*Rising Smoke*, *Ember Fire*, *Candlelight Halo*, *Prismatic Aura*, *Frost Shimmer*).
- **Dynamic GPU App Icon Atlas & Icon Packs**
  - Shelf-packs installed app icons and third-party **Icon Packs** (`appfilter.xml`) into a deduplicated Vulkan texture atlas (`u_icon_atlas`) with real-time analytical SDF superellipse and regular polygon masking (*Pixel 11 Squircle*, *Pure Circle*, *Hexagon*, *Octagon*, *Dodecagon*, *Liquid Superellipse*, *Rounded Square*, *Prism Chamfer*).
- **8 Hardware-Accelerated 120Hz Screen Transitions**
  - *3D Prism Cube*, *Wheel*, *Glass Slide*, *Card Stack*, *Carousel Showcase*, *Zoom & Luminosity*, *Accordion Fold*, and *Parallax Drift* — evaluated identically across Vulkan desktop pages and overlaid Android `AppWidgetHostView`s.
- **Desktop, Widgets, Folders, App Drawer & Work Profile**
  - **Freeform & Grid-Snap Placement**: Drag icons, folders, and widgets freely anywhere on the desktop canvas or snap cleanly to customizable grids (`3x4` up to `7x8`, `1-9` pages).
  - **Resizable Android AppWidgets**: Full `AppWidgetHost` support with live 120Hz corner-drag resizing, z-order layering, and a grouped searchable Widget Picker.
  - **Paged Refractive Glass Dock**: `1-4` dock pages (`3-7` icons per page), with optional frameless edge-to-edge mode.
  - **Folders & App Drawer**: Customizable folder cover styles (*2x2 Glass Grid*, *Cascading Stack*, *Luminosity Halo*) with optional swipe-up-to-launch-first-app; Vertical Continuous (+ A-Z fast-scroll rail) or Paged Horizontal App Drawer with Category Tabs, automatic **Personal / Work Profile** tabs, Hidden Apps, custom app labels, dynamic App Shortcuts, unread Notification Badges, customizable Gestures, and portable **JSON Backup & Restore**.
- **Zero-Drain Screen-Off & LTPO Static Idle Power Engine**
  - Immediately halts `Choreographer`, idles the Vulkan GPU queue (`vkDeviceWaitIdle`), pauses `AppWidgetHost` IPC, and cancels timers on `ACTION_SCREEN_OFF` or `Activity.onStop()` for `0.00%` background CPU/GPU drain, and sleeps at `0 FPS` when static over the system wallpaper.

---

## Building from Source

### Prerequisites

1. **JDK 17+** and **Android SDK** (compileSdk 37, build-tools, platform-tools).
2. A local checkout of [**Iguanodon**](https://github.com/emilieroberts/iguanodon) placed side-by-side at `../Iguanodon` (or pointed to via `-Piguanodon.dir=/path/to/Iguanodon` or the `IGUANODON_DIR` environment variable).

```bash
# Clone Iguanodon and IguanodonLauncher side-by-side
git clone https://github.com/emilieroberts/iguanodon.git Iguanodon
git clone https://github.com/emilieroberts/iguanodon-launcher.git IguanodonLauncher
cd IguanodonLauncher
```

Set `ANDROID_HOME` (or create `local.properties` with `sdk.dir=/path/to/Android/Sdk`), then run:

```bash
# Run JVM unit & headless Vulkan rendering tests and assemble Debug & Release APKs
./gradlew testDebugUnitTest assembleDebug assembleRelease

# Build & deploy Debug APK directly to a connected Android device over ADB
./scripts/deploy_pixel11.sh
```

---

## Android Permissions Rationale

Iguanodon Launcher requests **no network/internet permissions** (`INTERNET` is absent from [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml)). Every declared permission serves a direct launcher capability:

| Permission / Service | Purpose |
| :--- | :--- |
| `QUERY_ALL_PACKAGES` | Required by Android 11+ Home Launchers to list and launch installed user applications and discover third-party Icon Packs. |
| `EXPAND_STATUS_BAR` | Allows the optional *Swipe Down on Home* gesture to pull down the Android Notification Shade or Quick Settings. |
| `REQUEST_DELETE_PACKAGES` | Triggers the system uninstall confirmation dialog when selecting *Uninstall* from an app's long-press menu. |
| `SET_WALLPAPER` / `SET_WALLPAPER_HINTS` | Synchronizes panoramic wallpaper scroll offsets and desired dimensions with Android's `WallpaperManager`. |
| `VIBRATE` | Provides tactile haptic ticks on long-press, page snaps, and drag-and-drop. |
| `BIND_NOTIFICATION_LISTENER_SERVICE` | Optional user-granted access for unread notification dot/count badges on app icons and folders (zero background polling). |

---

## Contributing

Contributions, bug reports, and feature ideas are welcome! Please read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request.

---

## License

Copyright (C) 2026 Emilie Roberts.

**Iguanodon Launcher** is free software licensed under the **GNU General Public License v3.0** (or, at your option, any later version). See [`LICENSE`](LICENSE) for the full license text.

Built upon the [**Iguanodon**](https://github.com/emilieroberts/iguanodon) Vulkan 1.3 SDF UI Engine (licensed under Apache License 2.0, compatible with GPLv3).

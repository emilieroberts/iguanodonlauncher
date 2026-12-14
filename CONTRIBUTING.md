# Contributing to Iguanodon Launcher

Thank you for your interest in contributing to **Iguanodon Launcher**!

## License & Developer Certificate

By submitting a contribution (pull request or patch) to this repository, you agree to license your contribution under the **GNU General Public License v3.0 (or later)** (`SPDX-License-Identifier: GPL-3.0-or-later`), matching the project's [`LICENSE`](LICENSE).

Every new source file should carry the standard GPLv3 header at the top:

```kotlin
// Copyright (C) 2026 <Your Name>
//
// This program is free software: you can redistribute it and/or modify
// it under the terms of the GNU General Public License as published by
// the Free Software Foundation, either version 3 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
// GNU General Public License for more details.
//
// You should have received a copy of the GNU General Public License
// along with this program. If not, see <https://www.gnu.org/licenses/>.
//
// SPDX-License-Identifier: GPL-3.0-or-later
```

## Development Guidelines

1. **Zero Network / Zero Telemetry**: Do not add `android.permission.INTERNET`, analytics SDKs, or external network calls. All launcher state and backups must remain 100% local and user-controlled.
2. **Printable ASCII UI Strings**: Iguanodon's Vulkan SDF text renderer packs printable ASCII glyphs (`char.code in 32..126`) into its hardware glyph atlas. Keep built-in UI labels within printable ASCII (`"..."`, `'|'`, `'-'`) and ensure `allDisplayStringsAndTruncatedLabelsAreStrictlyPrintableAsciiForGlyphAtlas` passes.
3. **Window Insets & Edge-to-Edge**: All modal overlays and sheets must respect `topSafe` and `bottomSafe` insets from `LocalIguanodonSession` so controls are never obscured by status bars, display cutouts, 3-button system navigation bars, or the soft keyboard.
4. **Zero-Drain Idle & Screen-Off**: Backgrounded or screen-off states must never schedule timers, keep `Choreographer` active, or poll system services.
5. **Backward-Compatible Workspace Schema**: `LauncherSettings` and `LauncherBackupPayload` are persisted as JSON (`ignoreUnknownKeys = true`). When changing defaults that affect existing saved workspaces, increment `LauncherBackupPayload.schemaVersion` and add a migration step in `LauncherController.init`.

## Verification Checklist

Before submitting a pull request, run the test suite and build verification:

```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

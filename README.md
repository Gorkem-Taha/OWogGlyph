# OWogGlyph

[![Android CI](https://github.com/Gorkem-Taha/OWogGlyph/actions/workflows/android-ci.yml/badge.svg)](https://github.com/Gorkem-Taha/OWogGlyph/actions/workflows/android-ci.yml)

Native Android app and Glyph Toy for controlling the circular 25×25 Glyph Matrix on **Nothing Phone (3)** without root. Built on Nothing's official `glyph-matrix-sdk-2.0.aar` with Kotlin and Jetpack Compose.

OWogGlyph combines a frame-by-frame pixel editor, a GIF/image converter, and a priority-based rule engine that updates the back LEDs based on device state, active apps, notifications, audio playback, charging, downloads, timers, and navigation.

## Matrix Previews

Rendered directly from OWogGlyph's 25×25 frame engine:

| Audio Equalizer + App Logo | Live Charging % | Typing (`…`) | Clock, Pomodoro & Navigation |
| :---: | :---: | :---: | :---: |
| ![YouTube Audio Equalizer](docs/assets/audio-youtube.gif) | ![Live Charging Percentage](docs/assets/live-charging.gif) | ![Typing Bubble](docs/assets/typing-bubble.gif) | ![Live Clock, Pomodoro and Navigation](docs/assets/dynamic-modes.gif) |

## Compatibility

- **Primary target**: Nothing Phone (3) (`Glyph.DEVICE_23112`, 25×25 circular matrix, 0–4095 brightness)
- **Runtime downsampling**: Nothing Phone (4a) Pro (`Glyph.DEVICE_25111p`, 13×13)
- **Android**: 14+ (`minSdk = 34`, `targetSdk = 36`)
- **Root**: Not required
- **Languages**: English and Turkish (`values-tr`)

## Features

### Pixel Editor & Importer
- 25×25 circular touch-drag canvas with 4 monochrome brightness levels (`0`, `75`, `160`, `255` scaled to `0..4095`) and padding-accurate touch mapping.
- Multi-frame timeline with per-frame duration (`60–1500 ms`), duplicate/add/delete, live playback, and optional real-time LED preview on hardware.
- Drawing tools: brush, 4-way flood fill, line, circle, horizontal symmetry drawing, 4-way frame shift, flip, invert, onion-skin ghost overlay, and 40-step undo/redo.
- Compact `3×5` and `5×7` bitmap fonts (ASCII + Turkish `Ç Ğ İ Ö Ş Ü`) with automatic marquee scrolling for longer text.
- GIF (up to 32 frames) and static PNG/JPEG/WebP importer with live threshold, contrast, playback speed, and invert controls.

### Live Modes & Automatic Rules
Includes 26 built-in animations and a configurable priority rule engine (`↑ / ↓` priority controls + reset):

- **Audio equalizer with app logo**: Displays the active audio app's icon in the center (14 built-in 11×11 logos + automatic launcher icon extraction for other apps) with vertical equalizer bars on the sides. Supports live audio sync via Android `Visualizer(0)` or a no-permission rhythm mode, including while the screen is off.
- **Charging**: Live battery percentage, synchronized battery bar fill, and outer charge arc.
- **Downloads**: Live percentage and progress bar read from standard Android download notifications.
- **Clock, Pomodoro & Navigation**: Live digital clock with a 60-second outer ring, an in-app 5/15/25-minute Pomodoro timer, and turn-by-turn arrows parsed from Google Maps, Waze, Yandex, OsmAnd, and HERE notifications.
- **Device & app triggers**: In-call, per-app notifications (configurable `3–15 s` window), fallback all-notifications rule, foreground app rules, Do Not Disturb, screen off (AOD), and idle screen on.

### Power & Sensor Controls
- **Pocket Mode**: Turns off the matrix when the proximity sensor is covered inside a pocket while keeping face-down desk mode active.
- **Flip to Glyph Only**: Optional face-down gravity sensor filter so LEDs only light when the phone rests screen-down.
- **Night Schedule**: Time-range scheduler (supports overnight spans such as `23:00–07:00`) to dim LEDs to `15%` or turn them off.
- **Live Status & Pause**: Top status card showing what is currently active on the matrix with a one-tap pause/resume button and optional boot auto-start.

### Sharing & Backups
- Export or import individual animations and packs as `.owogglyph.json` (`schemaVersion = 1`) via file picker, Android Share Sheet, or clipboard.
- Full backup/restore exports all custom animations, rules, priorities, and settings into a single JSON file.

## Permissions

OWogGlyph does not request `INTERNET` or `QUERY_ALL_PACKAGES`. App listing uses a standard `<queries>` launcher intent filter. All trigger permissions are optional and can be managed from the setup wizard or the States tab:

| Permission | Used For | Notes |
| --- | --- | --- |
| `com.nothing.ketchum.permission.ENABLE` | Sending 25×25 frames to Nothing's Glyph service | Required for hardware output |
| Usage Access (`PACKAGE_USAGE_STATS`) | Detecting the current foreground app | Read locally; never stored or sent |
| Notification Listener | Per-app alerts, download %, active media app logo, navigation turns | Does not store or transmit personal message bodies |
| `RECORD_AUDIO` | Global output mix capture via `Visualizer(0)` | Does not record room audio; released immediately on pause or DRM silence; rhythm mode works without it |
| `POST_NOTIFICATIONS` / `RECEIVE_BOOT_COMPLETED` | Foreground service notification and optional auto-start after reboot | Can be toggled off anytime |

See [PRIVACY.md](PRIVACY.md) for details.

### Known Platform Notes
- **System charging animation**: When plugging in a charger, Nothing OS briefly plays its own built-in charging animation before returning matrix control to third-party apps. This can be disabled in *Settings → Glyph Interface* if preferred.
- **DRM audio streams**: Protected streams (such as Netflix) or certain Bluetooth offload paths may output zeroed buffers to Android's `Visualizer(0)`. OWogGlyph detects sustained silence and falls back to the rhythm bars automatically.

## Architecture

```text
app/src/main/java/dev/owog/glyph/
├── core/       Pure JVM models, 25×25 geometry, fonts, presets, rule engine,
│               audio/clock/timer/navigation renderers, editor ops, JSON codec
├── data/       Local JSON persistence (v1→v5 migrations) and GIF/image importer
├── service/    Ref-counted GlyphMatrixManager session, Live & Toy services,
│               audio visualizer, sensor guard, notification & typing listeners
└── ui/         Jetpack Compose screens (States, Apps, Editor, Gallery, Onboarding)
```

- `core/` has zero Android framework dependencies and is covered by JVM unit tests (`OWogGlyphCoreTest`).
- `SharedGlyphSession` in `GlyphHardwareBridge.kt` reference-counts Nothing's process-wide singleton `GlyphMatrixManager` so unbinding the Toy service (for example during AOD updates) never drops an active Live Monitor session.

## Building from Source

Requires **JDK 17** and **Android SDK (API 36)**.

```bash
# Run unit tests, lint, and build debug APK (github flavor)
./gradlew testPlayDebugUnitTest testGithubDebugUnitTest lintPlayDebug assembleGithubDebug

# Install debug build via ADB
adb install -r app/build/outputs/apk/github/debug/app-github-debug.apk
```

Release builds enable R8 minification, log stripping, and resource shrinking with dedicated `play` (Google Play `.aab`) and `github` (GitHub Releases `.apk`) distribution flavors:

```bash
# Optional signing via environment variables:
# OWOG_KEYSTORE_PATH, OWOG_KEYSTORE_PASSWORD, OWOG_KEY_ALIAS, OWOG_KEY_PASSWORD
./gradlew assembleGithubRelease bundlePlayRelease
```

Prebuilt APKs and `SHA256SUMS.txt` are also attached to [GitHub Releases](https://github.com/Gorkem-Taha/OWogGlyph/releases).

## Legal & License

Source code in this repository is licensed under the [MIT License](LICENSE).
See [PRIVACY.md](PRIVACY.md) and [TERMS.md](TERMS.md) for privacy and usage notices.
`app/libs/glyph-matrix-sdk-2.0.aar` is provided by Nothing Technology Limited under its respective SDK terms.

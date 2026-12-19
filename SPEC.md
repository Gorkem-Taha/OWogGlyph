# OWogGlyph — Specification (v2.0.0)

## Overview
**OWogGlyph** is a 100% rootless, offline-first native Android application and Nothing Glyph Matrix Toy for **Nothing Phone (3)** (`Glyph.DEVICE_23112`, 25×25 circular LED matrix) with runtime matrix-length compatibility for Nothing Phone (4a) Pro (`Glyph.DEVICE_25111p`).

## Core Capabilities
1. **Pro 25×25 Pixel Art & Frame Animation Studio**
   - Touch-drag painting on a padding-accurate circular 25×25 LED grid with 4 monochrome brightness levels (`0, 75, 160, 255` → hardware `0..4095`).
   - 40-step Undo/Redo history (`EditorHistory`), **Onion Skin** previous-frame ghost overlay, 4-way **Flood Fill**, **Horizontal Symmetry** brush, **Line & Circle** shape tools, **4-way Shift**, Flip, Invert, and live hardware LED test preview.
   - Compact **3×5** and **5×7** pixel font renderer (ASCII + Turkish `Ç Ğ İ Ö Ş Ü`) for static or marquee text animations.
   - Multi-frame **GIF** (up to 32 frames) and static **PNG/JPEG/WebP** importer (`AnimatedMediaImporter`) with live threshold, contrast, speed, and invert preview.
2. **State-Driven & Per-App Rule Engine (Priority Configurable)**
   - Deterministic priority resolver (`RuleEngine`) across 13 triggers:
     - `IN_CALL` (120), `APP_NOTIFICATION` (110), `TIMER_ACTIVE` (108), `ANY_NOTIFICATION` (105), `NAVIGATION` (100), `DOWNLOADING` (95), `TYPING` (90), `MUSIC_PLAYING` (85), `APP_FOREGROUND` (80), `CHARGING` (60), `DND_NIGHT` (40), `SCREEN_OFF_AOD` (20), `SCREEN_ON` (10).
   - Customizable notification duration (`3–15 s`) and user-adjustable rule priorities (`↑ / ↓` + Reset).
   - Automatic schema migration (`v1 → v2 → v3 → v4 → v5`) preserving custom animations and rules.
3. **Live Dynamic Renderers & 26 Built-In Animations**
   - **Audio Equalizer + App Logo (`AudioGlyphRenderer`)**: 14 handcrafted `11×11` logos + cached automatic Android launcher icon extraction (`AppIconPixelExtractor`) for any app, flanked by vertical rising/falling equalizer bars. Supports user-selectable `Visualizer(0)` live sync or no-permission rhythm mode, including screen-off playback.
   - **Live Charging % (`DynamicGlyphRenderer.renderLiveChargingFrame`)**: Real battery percentage, synced pixel battery bar, and outer circular arc.
   - **Live Download % Bar (`DynamicGlyphRenderer.renderLiveDownloadFrame`)**: Determinate `0..100%` or indeterminate sliding progress bar.
   - **Live Digital Clock, Pomodoro / Countdown Timer & Turn-by-Turn Navigation Arrows (`DynamicModesRenderer`, `NavigationParser`)**.
4. **Smart Power, Sensors & Hardware Reliability**
   - `SmartPowerPolicy` + `GlyphSensorGuard`: Pocket Mode (proximity), Flip to Glyph Only (face-down), overnight Night/Quiet schedule (`OFF` / `DIM` / `LED_OFF`), and one-tap global Pause/Resume.
   - `SharedGlyphSession`: Process-wide ref-counted wrapper around Nothing's singleton `GlyphMatrixManager` preventing `unInit()` collisions between Toy, Live Monitor, and Editor preview.
   - `OwogBootReceiver`: Optional Live Mode auto-start on reboot/update.
5. **Localization, Onboarding & Share/Backup**
   - Full English (default) & Turkish (`values-tr`) UI localization + 4-step Onboarding Wizard.
   - Versioned `.owogglyph.json` animation sharing (`schemaVersion = 1`, backward compatible) and full config backup (`GlyphFullBackup`).
   - Play Store friendly manifest (`<queries>` instead of `QUERY_ALL_PACKAGES`, zero `INTERNET` permission).

## Architecture & Verification
- **Stack**: Kotlin 2.0, Jetpack Compose (Material 3 AMOLED dark + Nothing red `#D71921`), `kotlinx.serialization`, official `glyph-matrix-sdk-2.0.aar`.
- **Verification**: `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease` (R8 minify + resource shrinking enabled on release).
- **CI/CD**: `.github/workflows/android-ci.yml` runs tests, lint, debug/release APK builds, and tag-based GitHub Releases.

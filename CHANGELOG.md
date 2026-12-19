# Changelog

All notable changes to **OWogGlyph** are documented in this file.

## [2.0.0] — 2026-12-19

### Added
- **Localization (EN + TR)**: Full `strings.xml` (English default) and `values-tr/strings.xml` (Turkish) localization across all screens, triggers, categories, service notifications, and all 26 built-in presets.
- **First-Run Onboarding Wizard**: 4-step interactive setup guide with live 25×25 previews, transparent permission descriptions, Glyph Toys shortcut, and battery optimization guide.
- **Play Store Compliance & Boot Auto-Start**: Replaced `QUERY_ALL_PACKAGES` with `<queries>` launcher intent visibility and added `OwogBootReceiver` (`BOOT_COMPLETED` / `MY_PACKAGE_REPLACED`) for automatic Live Mode restoration.
- **Smart Power & Sensor Guard**:
  - **Pocket Mode** (proximity sensor auto-off) and optional **Flip to Glyph Only** (face-down gravity/accelerometer guard).
  - **Night / Quiet Schedule** supporting overnight ranges (e.g., `23:00–07:00`) with Dim (`15%`) or LED Off.
  - **Live Status Hero Card** with real-time active LED indicator and one-tap **Pause / Resume**.
  - Configurable notification duration (`3–15 s`) and fallback **All Notifications** (`ANY_NOTIFICATION`) rule.
- **Pro Pixel Studio**:
  - **Multi-Frame GIF & Image Importer** (`AnimatedMediaImporter`) with live 25×25 threshold, contrast, speed, and invert preview dialog.
  - **Editor Tools**: 40-step Undo/Redo, **Onion Skin** ghost overlay, 4-way **Flood Fill**, **Horizontal Symmetry** brush, **4-way Shift**, and **Line / Circle** shape tools.
- **New Dynamic Modes (26 Built-In Presets)**:
  - **Live Digital Clock** (`HH / MM` + 60-second outer ring).
  - **Quick Pomodoro / Timer** (`5 / 15 / 25 min` launcher card + countdown ring + completion checkmark).
  - **Navigation Turn Arrows (Beta)** for Google Maps, Waze, Yandex, OsmAnd, and HERE (EN + TR).
- **Rule Priority Controls & Full Backup**: `↑ / ↓` priority adjustment + reset, and single-file `GlyphFullBackup` export/restore for all custom animations, rules, and settings.
- **Release Engineering & CI**: R8 minification + resource shrinking, hardened ProGuard rules, environment-based release signing, GitHub Actions CI/Release workflow, `README.md`, and `PRIVACY.md`.

### Changed & Fixed
- Redesigned **Typing (`…`)** animation into a crisp 15-frame 3-dot speech bubble.
- Replaced static equalizer with **Active App Logo + Vertical Equalizer Bars** (14 handcrafted app logos + automatic icon extraction for any app, user-selectable Live Audio Sync vs. No-Permission Rhythm, screen-off support).
- Upgraded **Charging** animation to display real battery `%` synchronized with the filling battery bar and outer progress arc.
- Fixed charging unplug freeze via process-wide ref-counted `SharedGlyphSession` (preventing `GlyphMatrixManager` singleton unbind collisions), `EXTRA_PLUGGED` + `BatteryManager` capacity reads, and power-event session reclaim.
- Fixed 30-second foreground app drop via incremental `UsageEvents` caching, fixed Pixel Editor touch-padding drift and drag stroke resets, synced Live Mode switch to real service state, and moved installed-app loading to `Dispatchers.IO`.

## [1.1.0] — 2026-12-11
- Added 11 presets (Awake Eyes, Phone Call, Typing, Live Download % Bar, Instagram, WhatsApp, Telegram, Finance Coin, YouTube, Spotify, Mail), 5-second notification window, and privacy-first typing accessibility service.

## [1.0.0] — 2026-12-11
- Initial rootless Nothing Phone (3) 25×25 Glyph Matrix Studio, 12 built-in animations, 3×5 & 5×7 Turkish pixel fonts, rule engine, and `.owogglyph.json` sharing.

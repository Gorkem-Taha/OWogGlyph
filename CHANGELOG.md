# Changelog

## [2.0.0] - 2026-12-19

### Added
- English (default) and Turkish (`values-tr`) localization across all screens, triggers, service notifications, and all 26 built-in animations.
- 4-step first-run onboarding flow covering permissions, Live Mode, Glyph Toys, and battery optimization.
- Boot auto-start (`OwogBootReceiver`) for resuming Live Mode after reboot or app updates.
- Smart power controls: Pocket Mode (proximity sensor), optional Flip to Glyph Only (face-down gravity sensor), overnight Night Schedule (`Dim 15%` or `LED Off`), Live Status card with one-tap pause/resume, configurable notification duration (`3–15 s`), and fallback All Notifications rule.
- Pixel Editor upgrades: 40-step undo/redo, onion-skin previous-frame overlay, 4-way flood fill, horizontal symmetry brush, 4-way shift, line and circle shape tools, and a multi-frame GIF/image importer with live threshold, contrast, speed, and invert controls.
- Dynamic live modes: Digital Clock (with 60-second ring), Quick Pomodoro timer (`5 / 15 / 25 min`), and turn-by-turn Navigation Arrows for Google Maps, Waze, Yandex, OsmAnd, and HERE (EN/TR).
- Rule priority adjustment (`↑ / ↓` + reset) and single-file full backup/restore (`GlyphFullBackup`).
- R8 minification and resource shrinking for release builds, ProGuard rules, and GitHub Actions CI/Release workflow.

### Changed & Fixed
- Replaced `QUERY_ALL_PACKAGES` with a `<queries>` launcher intent filter.
- Redesigned the typing animation into a 15-frame 3-dot speech bubble.
- Replaced the static equalizer with an active-app-logo + vertical equalizer bar renderer (14 built-in 11×11 logos + automatic launcher icon extraction, live `Visualizer(0)` sync or rhythm fallback, screen-off support).
- Updated charging mode to display real battery percentage alongside a synchronized battery bar and outer progress arc.
- Fixed LED freezes on charger unplug by reference-counting Nothing's singleton `GlyphMatrixManager` (`SharedGlyphSession`), using `EXTRA_PLUGGED` + `BatteryManager` capacity reads, and reclaiming the session after system power events.
- Fixed foreground app rules dropping after 30 seconds by switching to incremental `UsageEvents` tracking, fixed editor touch-padding offset and drag cancellation, synced the Live Mode switch to real service state, and moved installed-app loading off the main thread.

## [1.1.0] - 2026-12-11
- Added 11 animations (Awake Eyes, Phone Call, Typing, Live Download % Bar, Instagram, WhatsApp, Telegram, Finance Coin, YouTube, Spotify, Mail), 5-second notification alerts, and optional typing accessibility detector.

## [1.0.0] - 2026-12-11
- Initial release: 25×25 circular Glyph Matrix editor, 12 built-in animations, 3×5 and 5×7 Turkish pixel fonts, state/app rule engine, and `.owogglyph.json` import/export.

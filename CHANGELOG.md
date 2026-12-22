# Changelog

## [2.1.0] - 2026-12-22

### Added
- Android 16 (`compileSdk = 36`, `targetSdk = 36`) compatibility, dedicated `play` (`.aab`) and `github` (`.apk` + `SHA256SUMS.txt`) distribution flavors with channel-aware update links, and optional CI keystore signing.
- Mandatory first-run Privacy Policy & Terms of Use acceptance in Onboarding (plus one-time consent gate for upgraded installs), `TERMS.md`, offline Terms of Use and Open-Source Licenses dialogs, external full-backup confirmation prompt, R8 release log stripping, and full JSON rule/string sanitization.
- Adaptive launcher icon (`mipmap-anydpi` with safe-zone foreground and Material You monochrome layer) and a dedicated transparent monochrome status bar notification icon (`ic_stat_owog`).
- Preview / Studio Mode banner and simulator-safe render loop for devices without Nothing Glyph Matrix hardware.
- Prominent in-app permission disclosure dialogs before Usage Access, Notification Listener, and Audio Visualizer requests, an offline in-app Privacy Policy viewer, and a live Battery Optimization status indicator.
- Modularized Compose UI into per-screen files (`StatesScreen`, `AppRulesScreen`, `EditorScreen`, `GalleryScreen`, `SharedDialogs`) with lifecycle-aware `EditorViewModel` (rotation-safe drafts, loop/once toggle, unsaved-change guard), real cached app icons and toggles on `AppRulesScreen`, searchable animation picker, gallery search/filters/delete confirmation, live dynamic Hero previews, and `.owogglyph.json` `application/octet-stream` import support.
- Android 12+ `data_extraction_rules.xml` and `backup_rules.xml`, plus proper `<plurals>` resources for EN/TR.

### Changed & Fixed
- Removed `OwogTypingAccessibilityService` (`BIND_ACCESSIBILITY_SERVICE`) for Google Play policy compliance while preserving the Chat Bubble (`…`) preset animation and full `.owogglyph.json` backward compatibility.
- Fixed Pocket Mode vs. Flip-to-Glyph conflict: resting the phone face-down on a desk no longer triggers Pocket Mode suppression.
- Fixed international `Locale` digit formatting bug in Live Digital Clock and Night Schedule (`Locale.US`).
- Fixed Navigation Parser false positives on non-navigation ongoing Google Maps notifications and ignored `FLAG_GROUP_SUMMARY` alerts.
- Fixed `AudioSpectrumMonitor` keeping `Visualizer(0)` open during sustained DRM silence; now releases the session cleanly with retry backoff.
- Unified duplicated render loops across `LiveGlyphMonitorService` and `OwogGlyphToyService` into `GlyphRenderLoopController`, added `anim.loop = false` handling, moved AOD rendering off the main thread, switched system receivers to `RECEIVER_NOT_EXPORTED`, and guarded `startForegroundService`.
- Cached `PresetAnimations.all()`, moved store writes to a background IO executor, preserved custom rule priorities on toggle/edit, and reset dangling state rules when a custom animation is deleted.
- Preserved Pixel Editor state across tab switches, synced Play + LED Live playback to hardware, recorded frame duration edits in undo history, capped mini-text length at 40 characters, and moved JSON import/export onto `Dispatchers.IO` with a 5 MB cap.
- Removed modded third-party app entries from default rules and scoped regional banking defaults to Turkish locale.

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

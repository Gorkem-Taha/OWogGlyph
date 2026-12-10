# OWogGlyph — Specification

## Overview
**OWogGlyph** is a rootless, native Android application and Nothing Glyph Matrix Toy for **Nothing Phone (3)** (`Glyph.DEVICE_23112`, 25×25 circular LED matrix) with runtime matrix-length compatibility for Nothing Phone (4a) Pro (`Glyph.DEVICE_25111p`).

## Core Goals
1. **Interactive 25×25 Pixel Art & Frame Animation Editor**
   - Touch-drag painting on a circular 25×25 LED grid with 4 monochrome brightness levels (0, 75, 160, 255 → mapped to 0..4095 hardware scale).
   - Multi-frame timeline: add, duplicate, delete frames, per-frame duration (ms), live preview playback, mirror/invert/clear helpers.
   - Crisp compact **3×5** and **5×7** pixel font renderer (ASCII + Turkish `Ç Ğ İ Ö Ş Ü`) for clean small static or marquee text animations.
   - Image import (Bitmap → 25×25 circular grayscale pixel art).
2. **State-Driven Automatic Glyph Rules**
   - Different pixel art / animations per device state:
     - Screen Off / AOD (`SCREEN_OFF_AOD`)
     - Screen On default (`SCREEN_ON`)
     - Charging (`CHARGING`)
     - Music Playing (`MUSIC_PLAYING`)
     - Do Not Disturb / Night (`DND_NIGHT`)
3. **Per-App Pixel Art & Animations (Rootless)**
   - Assign custom pixel art or animations to any installed app:
     - When the app is in foreground (via optional Android `UsageStats` permission).
     - When a notification arrives from the app (via optional Android `NotificationListenerService` permission).
4. **Curated Built-In Animations**
   - 12 handcrafted animations covering all device states and fun themes (Sleeping Eyes, OWog Pulse, Plasma Battery, Equalizer Wave, Starfield Drift, Heart Beat, Radar Sweep, Matrix Rain, Game Invader, Camera Shutter, Cyber Cat, Mini Text).
5. **Shareable Export / Import**
   - Versioned JSON format (`.owogglyph.json`, `schemaVersion = 1`) for sharing single animations or bundles via Android Share Sheet, file picker, or clipboard.
6. **Zero Root Required**
   - Uses official Nothing `glyph-matrix-sdk-2.0.aar` (`GlyphMatrixManager`, `GlyphToy`, `setMatrixFrame`, `setAppMatrixFrame`).

## Architecture & Stack
- **Language:** Kotlin 2.0
- **UI:** Jetpack Compose (Material 3 AMOLED dark + Nothing red `#D71921`)
- **Serialization:** `kotlinx.serialization.json`
- **Build & Verification:** Gradle Kotlin DSL (`./gradlew testDebugUnitTest lintDebug assembleDebug`)
- **Testing:** Pure JVM unit tests for matrix rendering, pixel fonts, JSON codec, rule engine priority resolution, and preset integrity.

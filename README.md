# OWogGlyph

**100% Rootless 25×25 Glyph Matrix Pixel Studio, Live State & Per-App Rule Engine for Nothing Phone (3)**

> *Built with Nothing's official `glyph-matrix-sdk-2.0.aar` — offline-first, zero ads, zero telemetry, English & Turkish UI.*

---

## Highlights (v2.0.0)

- **Pro 25×25 Pixel Art & Animation Studio**
  - Circular 25×25 touch-drag canvas with 4 monochrome brightness levels (`0 / 75 / 160 / 255` → hardware `0..4095`).
  - **Pro Tools**: 40-step Undo/Redo, **Onion Skin** ghost overlay, **Flood Fill**, **Horizontal Symmetry** brush, **Line & Circle** shape tools, **4-way Shift**, Flip, Invert, and live LED test preview.
  - **Multi-Frame GIF & Image Importer**: Convert GIFs (up to 32 frames) or PNG/JPEG/WebP images with live threshold, contrast, speed, and invert sliders.
  - **Compact Pixel Fonts**: Crisp `3×5` and `5×7` bitmap fonts supporting ASCII and Turkish (`Ç Ğ İ Ö Ş Ü`) with auto-marquee scrolling.
- **26 Built-In Animations & Live Dynamic Modes**
  - **Audio Equalizer + Active App Logo**: Handcrafted `11×11` pixel logos (YouTube, ReVanced, Spotify, Instagram, TikTok, WhatsApp, Telegram, Discord, Twitch, Netflix, browsers, etc.) + automatic icon extraction for *any* other app, surrounded by vertical rising/falling equalizer bars. Choose between **Live Audio Sync** (`Visualizer(0)`) or **No-Permission Rhythm** mode, including screen-off support.
  - **Live Charging %**: Real-time battery percentage, synced filling pixel battery bar, and clockwise outer charge arc.
  - **Live Download % Bar**: Real-time download percentage and progress bar from Android progress notifications.
  - **Live Digital Clock**: Stacked `HH / MM` with a 60-second clockwise outer ring.
  - **Quick Pomodoro / Timer**: One-tap 5 / 15 / 25 min countdown ring directly on the back LEDs with completion checkmark.
  - **Navigation Turn Arrows (Beta)**: Live left/right/straight/U-turn/arrived pixel arrows parsed from Google Maps, Waze, Yandex, OsmAnd, and HERE notifications (EN & TR).
  - **Smooth Typing Bubble (`…`)**, Phone Call, Awake/Sleeping Eyes, Social, Banking/Finance, and Mail presets.
- **Smart Power & Sensor Controls**
  - **Pocket Mode** (proximity sensor auto-off) and optional **Flip to Glyph Only** (face-down gravity sensor).
  - **Night / Quiet Schedule** (handles overnight ranges such as `23:00–07:00` with Dim `15%` or LED Off).
  - **Live Status Hero Card** with one-tap **Pause / Resume**, customizable rule priorities (`↑ / ↓`), configurable notification duration (`3–15 s`), fallback **All Notifications** rule, and **Boot Auto-Start**.
- **Share & Full Backup (`.owogglyph.json`)**
  - Share single animations or packs (`schemaVersion = 1`) via file or clipboard, or export/restore a **Full Backup** (all custom animations, rules, priorities, and settings).

---

## Privacy & Permissions (100% Offline, No Root)

OWogGlyph does **not** request `INTERNET` permission and does **not** include `QUERY_ALL_PACKAGES`. Every trigger permission is optional:

| Permission | Purpose | Privacy Guarantee |
|---|---|---|
| `com.nothing.ketchum.permission.ENABLE` | Drives the 25×25 Glyph Matrix via official Nothing SDK | Hardware LED control only |
| Usage Access (`PACKAGE_USAGE_STATS`) | Detects foreground app for per-app pixel rules | Processed locally, never logged |
| Notification Listener | 5–15s app alerts, live download %, active media app logo, navigation arrows | Never reads or stores personal message text |
| Accessibility Service (optional) | Detects keyboard typing events for the `…` animation | `canRetrieveWindowContent="false"` — never reads typed text or passwords |
| Microphone (`RECORD_AUDIO`, optional) | Required by Android's `Visualizer(0)` for real-time audio sync | Never records room audio; releases immediately on pause; rhythm mode needs zero permission |

See [PRIVACY.md](PRIVACY.md) for the full policy.

---

## Build & Install

Requirements: **JDK 17** and **Android SDK (API 35)**.

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Install on a USB-connected Nothing Phone (3):

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Release build (with R8 minification & resource shrinking):

```bash
# Optional signing via environment variables:
# OWOG_KEYSTORE_PATH, OWOG_KEYSTORE_PASSWORD, OWOG_KEY_ALIAS, OWOG_KEY_PASSWORD
./gradlew assembleRelease
```

---

## Türkçe Özet

**OWogGlyph**, Nothing Phone (3) 25×25 yuvarlak Glyph Matrix için **%100 rootsuz**, reklamsız ve tamamen çevrimdışı çalışan piksel animasyon stüdyosu ve akıllı LED otomasyon uygulamasıdır:
- **26 hazır animasyon** + canlı pil yüzdesi, canlı indirme % barı, ortada uygulama logolu dikey ses ekolayzeri, canlı dijital saat, Pomodoro sayacı ve navigasyon okları.
- **Pro Piksel Editörü**: Çok kareli GIF/resim içe aktarma, Undo/Redo, Hayalet Kare (Onion Skin), Boya Kovası, Simetri Fırçası, Çizgi/Daire, 4 yönlü kaydırma ve 3×5 / 5×7 Türkçe font.
- **Akıllı Güç**: Cep Modu, Flip to Glyph (yüzüstü), Gece Zamanlayıcısı, Canlı Durum kartı + Duraklat/Devam Et ve tam yedekleme/geri yükleme.

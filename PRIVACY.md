# OWogGlyph Privacy Policy

**Last updated:** 2026-12-19

OWogGlyph is designed to be **100% offline, local-only, and privacy-first**.

## 1. No Data Collection or Network Access
- OWogGlyph does **not** request the `android.permission.INTERNET` permission.
- The app does **not** collect, transmit, sell, or share any personal data, analytics, crash logs, advertising identifiers, or usage telemetry.
- All animations, rules, and preferences are stored strictly inside your device's app-private storage (`owogglyph_store.json`) and only leave your device if you explicitly export/share a `.owogglyph.json` file.

## 2. Optional Permissions Explained
Every trigger permission below is optional and can be enabled or revoked at any time in Android Settings:

- **Nothing Glyph Matrix (`com.nothing.ketchum.permission.ENABLE`)**: Required to send monochrome `25×25` LED frames to Nothing's official Glyph Matrix service.
- **Usage Access (`PACKAGE_USAGE_STATS`)**: Used locally to detect which app is currently open in the foreground so your chosen per-app Glyph animation can be displayed.
- **Notification Listener (`BIND_NOTIFICATION_LISTENER_SERVICE`)**: Used locally to detect:
  1. Which package posted a notification (to flash your chosen alert animation for 3–15 seconds).
  2. Standard Android progress bars (for the live download `%` animation).
  3. Active media sessions via `MediaSessionManager` (to show the active audio app's logo in the equalizer).
  4. Turn direction keywords from ongoing navigation notifications (Google Maps, Waze, Yandex, OsmAnd, HERE).
  Personal chat/message bodies are never stored or transmitted.
- **Accessibility Service (`BIND_ACCESSIBILITY_SERVICE`)**: Configured strictly with `canRetrieveWindowContent="false"` and `typeViewTextChanged` only. It records a timestamp to animate the `…` typing bubble and **never** reads, inspects, or stores typed text or passwords.
- **Audio Visualizer (`RECORD_AUDIO`)**: Required by Android's `android.media.audiofx.Visualizer(0)` API to read global digital audio output energy for live equalizer bars. OWogGlyph never records room microphone audio and immediately releases the visualizer when playback pauses. Users who prefer not to grant this permission can select **No-Permission Rhythm** mode.
- **Boot Completed (`RECEIVE_BOOT_COMPLETED`) & Foreground Service**: Used solely to keep or resume your enabled Live Mode automatically after a device reboot.

## 3. Contact
For questions or privacy inquiries regarding OWogGlyph, please open an issue on the project's GitHub repository.

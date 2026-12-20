# Privacy Policy

**Last updated:** 2026-12-20

OWogGlyph runs entirely on-device and does not request network access.

## Data Collection
- OWogGlyph does not declare the `android.permission.INTERNET` permission.
- No personal data, analytics, crash telemetry, or identifiers are collected or transmitted.
- Animations, rules, and preferences are stored locally in app-private storage (`owogglyph_store.json`). Files leave your device only when you explicitly share or export a `.owogglyph.json` file.

## Permissions Used
All trigger permissions are optional and can be revoked at any time in Android Settings:

- **Nothing Glyph Matrix (`com.nothing.ketchum.permission.ENABLE`)**: Required to send monochrome 25×25 LED frames to Nothing's Glyph Matrix service.
- **Usage Access (`PACKAGE_USAGE_STATS`)**: Reads foreground app transitions locally to match per-app rules.
- **Notification Listener (`BIND_NOTIFICATION_LISTENER_SERVICE`)**: Reads notification package names, Android progress extras (for downloads), active media session package names (via `MediaSessionManager`), and turn keywords from ongoing navigation notifications (Google Maps, Waze, Yandex, OsmAnd, HERE). Message content is never stored or shared.
- **Accessibility Service (`BIND_ACCESSIBILITY_SERVICE`)**: Declared with `canRetrieveWindowContent="false"` and listens only to `typeViewTextChanged` to record a typing timestamp. It cannot inspect window hierarchy or read typed text and passwords.
- **Microphone (`RECORD_AUDIO`)**: Required by Android's `android.media.audiofx.Visualizer(0)` API to sample digital audio output levels for live equalizer bars. It does not record room audio and releases the visualizer when playback stops. Rhythm mode works without this permission.
- **Foreground Service & Boot Completed**: Keeps Live Mode active when enabled and optionally restarts it after a device reboot.

## Contact
For privacy questions, open an issue in the GitHub repository.

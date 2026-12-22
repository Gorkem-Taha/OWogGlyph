# Privacy Policy

**Last updated:** 2026-12-22

OWogGlyph is an independent, unofficial companion studio for the Nothing Phone (3) Glyph Matrix. It runs entirely on-device and does not request network access.

## Data Collection & Sharing
- OWogGlyph does not declare the `android.permission.INTERNET` permission.
- No personal data, analytics, crash telemetry, or advertising identifiers are collected, stored externally, or shared with third parties.
- Animations, rules, and preferences are stored locally in app-private storage (`owogglyph_store.json`). Files leave your device only when you explicitly share or export a `.owogglyph.json` file.

## Optional Permissions Used
All trigger permissions are optional and can be revoked at any time in Android Settings:

- **Nothing Glyph Matrix (`com.nothing.ketchum.permission.ENABLE`)**: Used to send monochrome 25×25 LED frames to Nothing's Glyph Matrix service.
- **Usage Access (`PACKAGE_USAGE_STATS`)**: Reads foreground app transitions locally in memory to match per-app LED rules. Usage history is never saved or transmitted.
- **Notification Listener (`BIND_NOTIFICATION_LISTENER_SERVICE`)**: Reads notification package names, Android progress extras (for live download %), active media session package names (via `MediaSessionManager`), and turn direction keywords from ongoing navigation notifications (Google Maps, Waze, Yandex, OsmAnd, HERE). Personal message contents are never stored or shared.
- **Microphone (`RECORD_AUDIO`)**: Required by Android's `android.media.audiofx.Visualizer(0)` API to sample digital audio output levels for live equalizer bars. It never records room audio and immediately releases the visualizer when playback pauses or enters silent/DRM playback. Rhythm mode works without this permission.
- **Notifications, Foreground Service & Boot Completed**: Keeps Live Mode active when enabled and optionally resumes it after a device reboot.

## Contact
For privacy questions or support requests, contact the developer at:
- Email: gorkemtaha1000@gmail.com
- GitHub: https://github.com/Gorkem-Taha/OWogGlyph/issues

# Changelog

## v1.0.0 (2026-12-22)

First release.

### Highlights

- iOS-style glass dialer UI built with Kotlin + Jetpack Compose.
- Keypad with T9 suggestions and quick dial actions.
- Recents with grouped history, call details, and search.
- Contacts and favourites with detail/edit flows.
- In-call screen with answer/decline, mute, speaker, keypad, and add-call UI.
- Call recording from the in-call screen, plus recordings list (play/delete).
- Contact photo picker/crop support.
- In-app update check against GitHub releases (download/install flow).

### Technical notes

- Uses Glasmio for glass UI components.
- Uses Glasmio's built-in SF Symbol asset packager (`glasmio.sfcompose.sourceRoots`) to keep only used symbols.
- Release APK is currently ~6 MB with trimmed symbol assets.
- Call recording is best-effort and depends on device/ROM/Android behavior.

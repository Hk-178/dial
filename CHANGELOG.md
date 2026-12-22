# Changelog

## v1.0.0 (2026-12-22)

Fresh first public release.

### Highlights

- iOS-style glass dialer UI built with Kotlin + Jetpack Compose.
- Keypad with T9 suggestions and quick dial actions.
- Recents with grouped history, call details, and search.
- Contacts and favourites with detail/edit flows.
- In-call screen with answer/decline, mute, speaker, keypad, and add-call UI.
- Incoming-call overlay/banner and call notification handling for ringing/ongoing/missed calls.
- Call recording controls and recordings list UI (play/delete).
- Contact photo crop and call wallpaper support (including wallpaper/profile sync option in contact edit).
- Dynamic UI scaling (base-device proportions) for better layout across screen sizes.
- GPU compatibility mode (Lowest/Low/Medium/Better/Max) to reduce visual effects for smoother performance.
- In-app update check against GitHub releases (download/install flow).

### Notes

- Uses Glasmio for glass UI components.
- Uses Glasmio's built-in SF Symbol asset packager (`glasmio.sfcompose.sourceRoots`) to keep only used symbols.
- Release APK is currently ~6 MB with trimmed symbol assets.
- Call recording behavior depends on device/ROM/Android restrictions.

<p align="center">
  <img src="docs/icon.png" width="120" alt="Dial icon" />
</p>

<h1 align="center">Dial</h1>

<p align="center">
  An iOS-style glass dialer for Android, with call recording.
</p>

<p align="center">
  <img src="docs/screenshots/keypad.jpg" width="24%" alt="Keypad" />
  <img src="docs/screenshots/recents.jpg" width="24%" alt="Recents" />
  <img src="docs/screenshots/contacts.jpg" width="24%" alt="Contacts" />
  <img src="docs/screenshots/ongoing-call.jpg" width="24%" alt="Ongoing call" />
</p>

## About

**Dial** is a personal Android phone app built with Kotlin and Jetpack Compose. It focuses on a clean iOS-inspired look with glass UI, while keeping the core dialer experience practical: keypad, recents, contacts, favourites, in-call controls, and call recording.

This is a personal project (not published on the Play Store).

## Features

- **iOS-style dialer UI** — glass interface, floating tab dock, smooth motion, and dark iOS-inspired visuals.
- **Keypad** — T9 contact suggestions, quick actions, and dial flow.
- **Recents** — grouped call history, search, call details, and quick actions.
- **Contacts & favourites** — contact list, favourites, contact details, edit flow, and photo support.
- **In-call screen** — answer/decline, mute, speaker, keypad, add call, and ongoing call controls.
- **Call recording** — record calls from the in-call screen, with a recordings list (play/delete) in Recents.
- **Contact photos** — photo picker/crop flow and contact image support.
- **Updates** — in-app GitHub release check and APK download/install flow.

## Screenshots

<p align="center">
  <img src="docs/screenshots/keypad.jpg" width="30%" alt="Keypad" />
  <img src="docs/screenshots/recents.jpg" width="30%" alt="Recents" />
  <img src="docs/screenshots/contacts.jpg" width="30%" alt="Contacts" />
</p>
<p align="center">
  <img src="docs/screenshots/contact-info.jpg" width="30%" alt="Contact info" />
  <img src="docs/screenshots/ongoing-call.jpg" width="30%" alt="Ongoing call" />
  <img src="docs/screenshots/call-recorder.jpg" width="30%" alt="Call recording" />
</p>

## Call recording note

Call recording behavior depends on Android version, device, ROM, and call audio routing. Dial requests microphone/storage permissions and includes an Accessibility service option for better capture on some devices, but recording availability/quality is device-dependent.

## Credits

- [Glasmio](https://github.com/NEORUAA/Glasmio) — glass UI components/effects.
- Jetpack Compose / AndroidX — app UI and platform APIs.
- SF Symbols assets as bundled by Glasmio.

## Docs

- [CHANGELOG.md](CHANGELOG.md)
- [ARCHITECTURE.md](ARCHITECTURE.md)

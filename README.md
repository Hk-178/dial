<p align="center">
  <img src="docs/icon.png" width="120" alt="Dial icon" />
</p>

<h1 align="center">Dial</h1>

<p align="center">
  An iOS-style glass dialer for Android, with call recording.
</p>




## About

**Dial** is a personal Android phone app built with Kotlin and Jetpack Compose. It focuses on a clean iOS-inspired look with glass UI, while keeping the core dialer experience practical: keypad, recents, contacts, favourites, in-call controls, and call recording.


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

## Permissions

Dial asks only for permissions needed for dialer features:

- **Phone / Call logs** — to place calls and show your call history.
- **Contacts** — to show, search, and edit your contacts.
- **Notifications** — to show call-related notifications.
- **Microphone / Audio** — for call recording controls.
- **Display over other apps** — to show the incoming call banner while you use your phone.
- **Accessibility (optional, for call recording)** — Android may require this for call recording on some devices. You can enable it in Settings if you want to use call recording.

On some Android versions, you may need to allow **Restricted settings** in App info before setting Dial as the default dialer.

Android may show Play Protect or other warnings (including around accessibility/settings) because of Android policy changes affecting independent/unverified developers. Dial does not collect or upload your data; everything stays on your device.

## Call recording note

Call recording behavior depends on Android version, device, ROM, and call audio routing. It is best-effort and device-dependent.

## Credits

- [Glasmio](https://github.com/NEORUAA/Glasmio) — glass UI components/effects.
- Jetpack Compose / AndroidX — app UI and platform APIs.
- SF Symbols assets as bundled by Glasmio.

## Docs

- [CHANGELOG.md](CHANGELOG.md)
- [ARCHITECTURE.md](ARCHITECTURE.md)

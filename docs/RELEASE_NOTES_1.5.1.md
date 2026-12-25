# Dial 1.5.1

A small update with call fixes, notification fixes, and smoother Contacts/Recents.

## Calls

- **Outgoing call controls.** While an outgoing call is dialing or connecting, Dial now shows the usual in-call controls (mute, speaker, keypad, more) instead of only the End button.

## Notifications & Recents

- **Missed-call badge.** The Recents badge shows new missed calls and clears when Recents is visible while Dial is in the foreground (including missed calls that arrive while you're already on Recents).
- **Missed-call notifications.** Dial handles missed-call notifications to avoid duplicate system notifications.

## Fixes

- **End call.** Fixed an issue where ending a call could sometimes lock the call screen.

## Performance

- **Smoother Contacts and Recents.** Opening and scrolling these tabs is smoother by loading rows lazily and caching grouped results off the main thread.

## Notes

- Call recording behavior depends on Android version, device, ROM, and call audio routing.
- Release APK includes both `armeabi-v7a` and `arm64-v8a` native libraries.

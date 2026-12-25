# Dial 1.5.1

A small update with call fixes, notification fixes, and smoother Contacts/Recents.

## Calls

- **Outgoing call controls.** While an outgoing call is dialing or connecting, Dial now shows the usual in-call controls (mute, speaker, keypad, more) instead of only the End button. Incoming calls still show only Answer and Decline.

## Notifications & Recents

- **Missed-call badge.** The Recents badge now counts only new missed calls (not rejected calls).
- **Badge clearing.** The badge clears only when Recents is actually visible while Dial is in the foreground (including missed calls that arrive while you're already on Recents). Opening Dial just to show a call won't clear it.
- **No duplicate missed-call notifications.** Dial takes ownership of missed-call notifications so the system doesn't post a duplicate.

## Fixes

- **End call.** Pressing End is tied to the specific call you ended, so it doesn't lock the screen for a different call. The screen stays visible until that call actually disconnects.

## Performance

- **Smoother Contacts and Recents.** Opening and scrolling these tabs is smoother by loading rows lazily and caching grouped results off the main thread.

## Notes

- Call recording behavior depends on Android version, device, ROM, and call audio routing.
- Release APK includes both `armeabi-v7a` and `arm64-v8a` native libraries.

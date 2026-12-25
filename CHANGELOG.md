# Changelog

## v1.5.2 (2026-12-25)

Setup improvements and call recording updates.

### Highlights

- **First-run setup** - a 3-step setup flow for new installs, including restricted-settings guidance on Android 13+ and live permission status.
- **Call recordings** - seek playback, share recordings, and clearer names for new recordings (`contact name : date : time`).

### Notes

- Call recording behavior depends on Android version, device, ROM, and call audio routing.
- Release APK includes both `armeabi-v7a` and `arm64-v8a` native libraries.

## v1.5.1 (2026-12-25)

Bug fixes and performance improvements.

### Fixes

- **Outgoing calls** - mute, speaker, keypad and more controls now show while an outgoing call is dialing or connecting.
- **Missed-call badge** - the Recents badge shows new missed calls and clears when Recents is visible while Dial is in the foreground (including missed calls that arrive while you're already on Recents).
- **Missed-call notifications** - Dial handles missed-call notifications to avoid duplicate system notifications.
- **End call** - fixed an issue where ending a call could sometimes lock the call screen.

### Performance

- **Contacts and Recents** - tab opening and scrolling are smoother by rendering each row as its own lazy item and caching grouped results off the main thread.

### Notes

- No behavior/visual changes intended beyond the fixes above.
- Release APK is currently ~6.4 MB and includes both `armeabi-v7a` and `arm64-v8a` native libraries.

## v1.5.0 (2026-12-23)

In-call overhaul, conference calling, contact accounts, and Trash.

### Highlights

- **One in-call layout** for incoming, dialing, and ongoing calls. Answer and Decline merge into the End pill as you answer, the header slides into place, and the other controls fade in.
- **Conference calls** - merge two calls, tap "Conference call" to expand or collapse the participants, drop or make a participant private, and animate back to a normal call when someone leaves.
- **Call waiting** - a second call slides in over the current one with its own wallpaper; attend it, swap between calls, or ignore it.
- **Audio routing** - speaker toggle, earpiece/wired, and a Bluetooth device picker anchored to the Speaker button.
- **Dual SIM** - choose which SIM places a call.
- **Call notifications** - answer, decline, hang up, mute, and speaker actions; grouped missed calls with Call back and Message; conference calls show the participant names; no heads-up while the call screen is already visible.
- **Contact accounts** - "Save to" picker on every edit screen (Google accounts or Phone), a default account in Settings, and moving contacts stored on the phone into a Google account (duplicates skipped).
- **Wallpaper & profile sync** - the contact's profile circle uses the upper 60% of the call wallpaper, with a confirmation before enabling.
- **Trash** - deleted contacts are backed up first (all data, photo, account, favourite, ringtone, wallpaper) and can be restored or deleted forever from the Recents menu. Items are purged after 30 days.
- **Faster contact info page** - the call-details page shows only the 5 most recent calls across all of the contact's numbers, applied before the rows are composed.
- **Simpler GPU modes** - Full, Reduced, and Minimum; the keypad's live blur now only runs in Full mode.
- **Shared ranked search** between Keypad and Contacts.
- **Call blocking** - block a number from the contact info page, or manage the list in Recents → More → Blocked numbers. Blocked callers are rejected before they ring, with no overlay, notification or missed-call alert.

### Fixes

- The in-app installer now opens after downloading an update (it previously failed with "Could not open installer" because the staged APK path was not exposed by the FileProvider).
- Fixed a crash when the full-screen call prompt appeared.
- Answer no longer does nothing after opening the call from the incoming banner, and a fast double-tap can no longer end an answered call.
- The on-hold bar no longer stays with a "Swap" action after a waiting call ends unanswered.
- Ending a conference now disconnects calls that were part of it even after Telecom detached them, and leaves unrelated held calls alone.
- Answer/decline/hang up from the notification or banner now fall back to Telecom when the call is unknown, and no longer dismiss the banner when the action failed.

### Notes

- Uses Glasmio for glass UI components.
- Trash and the daily purge use WorkManager; the whole contact is saved in app-private storage before it is deleted.
- Release APK is currently ~6.4 MB with trimmed symbol assets, and includes both `armeabi-v7a` and `arm64-v8a` native libraries.
- Call recording behavior depends on device/ROM/Android restrictions.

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
- Call recording behavior depends on device/ROM/Android restrictions.

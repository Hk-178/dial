# Dial 1.5.0

> **Updating:** if the update doesn't install over your current version, uninstall the previous version of Dial first, then install 1.5.0.

This update is mostly about the call experience: one clean in-call layout, real conference calling, call waiting, contact accounts, and a Trash for deleted contacts.

## Calls

- **One in-call layout.** Incoming, dialing and ongoing calls now share the same screen. When you answer, Decline and Answer merge into the End pill, the caller header slides into place, and the other controls fade in.
- **Conference calling.** Merge two calls, tap “Conference call” to expand or collapse the participants, and drop or make a participant private. If someone leaves, the screen animates back to a normal call without resetting the timer.
- **Call waiting.** A second call slides in over the current one with its own photo or wallpaper. Attend it, swap between the two, or ignore it and keep talking.
- **Audio options.** The Speaker button toggles speaker directly; with a Bluetooth headset connected it opens a menu to pick speaker, earpiece or a specific Bluetooth device.
- **Dual SIM.** Choose which SIM to use when placing a call.
- **Block numbers.** Block a caller from their contact page, or add and remove numbers in Recents → More → Blocked numbers. Blocked callers are rejected before Dial rings.
- **Proximity.** The screen turns off at your ear only while actually on an earpiece call, and stays on while a keypad, picker or menu is open.

## Notifications

- Answer, decline, hang up, mute and speaker actions are available from the call notification.
- Missed calls are grouped per number with Call back and Message actions.
- Conference calls show “Conference call” with the participant names.
- No heads-up popup while you're already looking at the call screen - the notification stays quiet in the shade instead.
- Full-screen incoming calls still appear over the lock screen.

## Contacts

- **Save to.** New contacts can be saved to a Google account or to Phone, right from the edit screen. Your default account is set in Settings.
- **Move contacts.** Contacts stored only on the phone can be moved to a Google account; contacts that already exist there with the same number are skipped.
- **Wallpaper & profile sync.** With one image for both, the profile circle now uses the upper 60% of the call wallpaper - also when the contact had no photo before. You'll get a confirmation before it replaces the photo.
- **Trash.** Deleting a contact first saves the whole contact (data, photo, account, favourite, ringtone and wallpaper) in app storage. From Recents → More → Trash you can restore it or delete it forever. Items are removed automatically after 30 days.

## Recents & performance

- The contact info page opened from a call now shows only the 5 most recent calls across all of the contact's numbers, which makes it open much faster.
- GPU compatibility modes are now Full, Reduced and Minimum. The keypad's live blur only runs in Full mode.
- Keypad and Contacts share the same ranked search.

## Fixes

- The in-app installer now opens after downloading an update - previously it could show “Could not open installer”.
- Fixed a crash when the full-screen call prompt appeared.
- Answer no longer does nothing when the call screen was opened from the incoming banner.
- A fast double-tap can no longer end a call you just answered.
- The on-hold bar no longer keeps a “Swap” action after a waiting call ends unanswered.
- Ending a conference now also disconnects calls that were part of it after they were detached, without touching unrelated held calls.
- Answer/decline/hang up from the notification or banner no longer disappear silently when the action fails.
- The APK now includes both 32-bit (`armeabi-v7a`) and 64-bit (`arm64-v8a`) ARM libraries, so it installs on 32-bit Android phones instead of showing "app not compatible".

# Dialer Fresh-Session Handoff

## Current state (2026-12-21)
- Repo: `Hk-178/dial`, branch `main`, project `/data/user/0/ai.antigem/files/home/projects/dial`
- Glasmio: Maven 0.1.7 for most modules; `glasmio-icons` is substituted via `includeBuild("../Glasmio")` for missing `SfSymbol` enum entries (person.2/circle.grid.3x3 + a few others). Local Glasmio source: `/data/user/0/ai.antigem/files/home/projects/Glasmio`.
- Debug APK installs. Package: `com.hk.dial`.
- No Material3 imports in app code (DialText wrapper used).

## What is implemented
- Glasmio root backdrop host, GlasmioNavigationBar tabs, Glasmio menus/alerts/switches/search/grouped lists/list rows used in places.
- Keypad has fixed suggestion area, GlasmioGroupedList suggestions, call button solid green.
- Contacts: alphabet sections, lazy rows, GlasmioListRow + swipe action (but see visual problem below).
- Settings: Glasmio grouped rows/switches/menu popups.
- Selection back clears via RootShell tick + local BackHandler in Contacts/Calls.
- Splash disabled (black/no preview).

## Known problems (fix next)

### 1) Keypad layout is bad (priority)
- File: `app/src/main/java/com/hk/dial/ui/keypad/KeypadScreen.kt`
- Current problem: I pushed layout down with fixed top spacer; input/suggestions/keypad are still coupled in one Column flow.
- Required structure:
  - **Top zone (below status bar):** number display/input + add-contact action.
  - **Suggestions zone:** directly under number, own reserved/animated area; must not push keypad.
  - **Bottom zone:** dialpad keys + call/backspace anchored toward bottom (above nav/safe area).
- Do not use weight-based spacers that make the keypad jump when suggestions appear.
- Keep call button plain green (not glass). Nav glass may sample it; use scrim/layer separation if needed.

### 2) Contacts look bad (priority)
- File: `app/src/main/java/com/hk/dial/ui/contacts/ContactsScreen.kt`
- Current problem: I replaced real grouped container with manual per-row Box/background/shape. Looks wrong/inconsistent with Glasmio.
- Keep performance optimizations: stable keys, contentType, flattened/sectioned rows, IO loading, Default grouping.
- Restore **Glasmio grouped look**. Recommended: one `GlasmioGroupedList` per alphabet section (section-lazy lazy item). Do not wrap whole list in one block.
- Keep swipe action (`GlasmioListSwipeActions`) and selection.

### 3) Selection cancel animation
- Bottom bar animates, but row selection indicator/row state change is abrupt. Add subtle animation for selection mode enter/exit in rows.

### 4) Refraction
- Nav glass bar samples bright keypad area/call button. Bottom scrim exists in RootShell but needs validation/tuning.
- `GlassEmphasis.Subtle` is not available in Glasmio 0.1.7 (only Regular/Prominent).

## Constraints
- No Material3.
- Glass only per Amendment A (+ selection bar = tab bar). Info (i) is plain.
- Use Glasmio components first (Aperture-style discipline).
- Do not manually manage icon assets; current working setup uses local icons module substitution only for enum.

## Files to read first
- `docs/ARCHITECTURE.md`
- `docs/v2-decisions.md`
- `docs/HANDOFF.md` (this file)
- `app/src/main/java/com/hk/dial/ui/keypad/KeypadScreen.kt`
- `app/src/main/java/com/hk/dial/ui/contacts/ContactsScreen.kt`
- `app/src/main/java/com/hk/dial/ui/RootShell.kt`

## Build/install
```bash
proot-distro login ubuntu -- bash -lc 'cd /data/data/ai.antigem/files/home/projects/dial && export ANDROID_HOME=/root/android-sdk ANDROID_SDK_ROOT=/root/android-sdk && ./gradlew :app:assembleDebug --no-daemon --console=plain'
adb -s localhost:42381 install -r app/build/outputs/apk/debug/app-debug.apk
```

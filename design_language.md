# Dial Design Language (Glasmio)

This document describes the visual and interaction language used by Dial. It is meant to be public, reusable, and easy to copy into other Glasmio-based Android projects.

## 1. Design direction

Dial is a **dark, glass-first iOS-style dialer**.

- **No Material3 UI components.** The UI is built with Glasmio components + Compose primitives.
- **Dark only.** The app uses a black base with glass surfaces and light content.
- **Calm and functional.** Screens prioritize call actions, readability, and quick scanning.
- **One accent.** Green is the primary action accent; red/coral is reserved for destructive/end/missed states; gold for favourites/star.

## 2. Foundation (Glasmio)

Dial uses `GlasmioTheme` as the root theme:

```kotlin
GlasmioTheme(
    isDark = true,
    colorScheme = glasmioColorScheme(isDark = true, accent = DialGreen),
    colors = defaultGlassColors(isDark = true, accent = DialGreen),
    content = content,
)
```

### Core tokens

- **Accent (green):** `#2FBF4A` (`DialGreen`) — call FAB, primary action, granted/active states.
- **Destructive/missed (coral/red):** `DialCoral` / red destructive button — missed calls, decline/end, delete.
- **Favourite (gold):** `DialGold` — starred/favourite indicators.
- **Text/content:** use Glasmio `LocalGlassColors.current` (`content`, `secondaryContent`, `tertiaryContent`) instead of hardcoded gray values where possible.
- **Surfaces:** use Glasmio glass surfaces/containers (`GlassSurface`, `GlasmioGroupedList`, nav bar, bottom sheet, alerts) over flat Material cards.

### Typography

- Use Glasmio typography tokens from `IosTypography` (e.g. `largeTitle`, `title2`, `headline`, `body`, `subheadline`, `footnote`).
- Text is rendered with a small app wrapper (`DialText`) around Compose `BasicText` to avoid Material text dependencies while keeping consistent style/color overrides.

## 3. Layout patterns

### App shell

- Root uses `GlasmioBackdropHost` with a black sampled backdrop.
- Main navigation is a bottom **`GlasmioNavigationBar`** (Favourites, Recents, Contacts, Keypad, Settings).
- Content screens sit above the nav; bottom clearance is applied so content is not hidden behind the bar.

### Screens

- **List screens** (Recents/Contacts/Favourites): large title/header area + scrollable list rows.
- **Detail/edit screens**: full-screen black subpages that slide in horizontally.
- **Sheets/dialogs**: use `GlasmioBottomSheet` for actions/pickers/updates and `GlasmioAlertDialog` for confirmations.
- **Permission/setup**: full-screen setup with grouped rows and clear grant status.

### Keypad

The keypad is split into stable zones so the dial pad never jumps:

1. **Top:** number/input display + add-contact affordance.
2. **Middle:** reserved suggestion area (T9 suggestions).
3. **Bottom:** fixed dial pad + call/backspace controls.

Behavior:
- Suggestions do not move the dial pad.
- When input is empty, pressing call fills the last dialed/received number first; pressing again places the call.

## 4. Components & usage

### Lists

- Use **`GlasmioGroupedList` + `GlasmioListRow`** for settings, details, edit forms, and simple menus.
- Prefer normal list rows over glass cards for dense content (recordings list, settings sections).
- Rows should have clear title/subtitle/trailing content and use SF symbol icons where helpful.

### Buttons / actions

- **`GlasmioButton`** for primary actions (save, confirm, download/install).
- **`GlasmioIconButton` / glass icon containers** for compact actions.
- **Destructive actions** use red/destructive role (delete, decline, hang up, remove).
- **Answer/call actions** use green.

### Call UI

- **Incoming call:** shows a banner/overlay (when allowed) with Answer (green) and Decline (red). Swipe/dismiss should not be treated as rejecting the call.
- **Ongoing call:** in-app call screen uses clear controls (mute/speaker/keypad/add/record/end). End call is a red action.
- **Notifications:** use Android call-style notifications for ringing/ongoing/missed call states.

### Media / avatars

- Contact avatars use circular framing.
- Contact photos/wallpapers use rounded/framed containers.
- Crop flow: pick image -> framed crop editor -> Save/Cancel.
- Optional sync mode: one image can drive both call wallpaper (full image) and profile photo (cropped upper portion).

## 5. Icons

- Use Glasmio/SF-symbol icons (`SfIcon`) as the default icon set.
- Prefer existing Glasmio-provided symbols; only add local icon fallbacks when a symbol is missing.
- Keep icons simple, monochrome, and sized consistently (typically 16–24dp in rows/controls).
- Do not guess icon names/APIs; verify against the Glasmio symbol set used by the project.

## 6. Motion

- Motion is subtle and functional:
  - subpages slide horizontally;
  - sheets use Glasmio bottom-sheet motion;
  - small state changes use fades/animated visibility;
  - call banner uses short slide/fade animation.
- Avoid playful or distracting transitions.

## 7. Content & writing

- Short, direct labels ("Recents", "Contacts", "Grant permissions").
- Destructive confirmations for irreversible actions (delete recording/contact wallpaper where appropriate).
- Explain sensitive permissions plainly (why needed, stored on device).

## 8. Reusing this in another project

1. Add Glasmio dependency and use `GlasmioTheme` with a single accent.
2. Keep the app dark and avoid mixing Material3 components.
3. Build screens from Glasmio primitives: `GlasmioBackdropHost`, `GlasmioNavigationBar`, `GlasmioGroupedList`, `GlasmioListRow`, `GlasmioBottomSheet`, `GlasmioAlertDialog`, `GlasmioButton`.
4. Centralize accent/status colors (green/red/gold) and read surface/content colors from `LocalGlassColors`.
5. Use `IosTypography` tokens consistently.
6. Prefer stable, fixed layout zones for high-frequency controls (like dial pads/call controls).
7. Keep icons in the SF-symbol/Glasmio style and verify symbol availability before use.

## 9. Dial-specific notes

- Dial targets Android dialer/contacts/call features; call recording and some call behaviors are device/ROM dependent.
- The app is designed to feel native/glass-like while remaining practical for real phone use.

# Dialer Architecture (Glasmio-first)

Status: proposal / decision record. No code changes implied until decided.

## 1. Dependency rule
- Use **local Glasmio source** (`../Glasmio`) as the UI/component source of truth, not Maven `glasmio-ui:0.1.7`.
- App modules depend on Glasmio modules (`glasmio-core`, `glasmio-glass`, `glasmio-ui`, `glasmio-scaffold`, `glasmio-icons`) via Gradle `includeBuild` or project includes (decision needed).
- Reason: required icons/controls/navigation patterns may need enum/source alignment and sample-parity; Maven artifact limits extension.

## 2. UI rules
- Glasmio components first. No hand-built component when Glasmio has one.
- No Material (`material3`/material icons). Text uses Glasmio typography (`IosTypography`) + `BasicText` wrapper only if no Glasmio text component fits.
- Icons are `SfIcon` string names from Glasmio sfcompose catalog; where a Glasmio API requires `SfSymbol` enum, extend enum in local Glasmio source.
- Glass only per Amendment A (+ selection bar = tab bar). Info (i) is plain.

## 3. Screen/component map (proposal)

### Root shell
- **Use:** `GlasmioBackdropHost`, `rememberLayerBackdrop`/`layerBackdrop`, `GlasmioNavigationBar` (or `GlasmioNavigationBarWithTrailingItem` only if needed), `GlasmioTabItem`.
- **State:** root = Keypad. Back stack: detail/settings/search -> tab; non-keypad tab -> Keypad; Keypad -> exit.
- **Avoid:** custom `GlassPillBar` once nav enum/icons are solved.

### Bottom navigation (4 tabs)
- **Use:** `GlasmioNavigationBar` + `GlasmioTabItem`.
- **Tabs:** Favourites=`star`/`star.fill`, Recents=`clock`/`clock.fill`, Contacts=`person.2`/`person.2.fill`, Keypad=`circle.grid.3x3`/`circle.grid.3x3.fill`.
- **Needed:** extend local `SfSymbol` enum for missing symbols (person.2, circle.grid.3x3, etc.) mapped to sfcompose names.
- **Selection mode:** swap nav bar with selection action bar (same glass pill style/component). Decision needed: use Glasmio nav for tab bar and a Glasmio-styled action row for selection bar.

### Keypad
- **Use:** `GlasmioBackdropProvider`/backdrop from shell, `GlassSurface` for round keys (allowed), `GlasmioButton`/`GlasmioIconButton` only where glass is allowed, `IosTypography` for number/letters.
- **Number display:** plain `BasicText`/`DialText` in reserved box (no text field, no border/caret).
- **Suggestions:** plain solid container; rows built with Glasmio row/list primitives (`GlasmioListRow`/`GlasmioListRowText` style) where it fits, or minimal plain rows if list component is too heavy.
- **Call button:** solid green circle (not glass) per spec.
- **Backspace/add contact:** plain icon / glass round button as allowed.

### Recents
- **Use:** `GlasmioPinnedListPage` (or Glasmio scaffold pattern from samples), `GlasmioSegmentedControl` for All/Missed, `GlasmioMenu`/`GlasmioMenuItem`, `GlasmioListRow`-style rows or Glasmio list components, `GlasmioAlertDialog` destructive confirm.
- **Info (i):** plain clickable `SfIcon` ("info.circle"), no glass circle.
- **Selection:** small separate action buttons (Glasmio small buttons / icon controls) with destructive style for delete.

### Contacts
- **Use:** `GlasmioPinnedListPage`, `GlasmioSearchBar`, list rows with avatar + `GlasmioListRowText`/text, A–Z scroller (decision: Glasmio has no dedicated A–Z component; may be small custom overlay).
- **Search:** GlasmioSearchBar only.

### Favourites
- **Use:** `GlasmioPinnedListPage`, `GlasmioContentUnavailableView` empty state, list rows, plain info icon.

### Contact detail
- **Use:** glass round action buttons (`GlasmioIconButton`/`GlassSurface`) for Call/Message/Video per allowlist; glass info cards if allowlist kept; `GlasmioListRow` for detail rows.
- **Info controls:** plain where not allowed.

### Settings
- **Use:** `GlasmioGroupedList`/`GlasmioListRow` (solid grouped rows), `GlasmioSwitch` (glass-allowed control), glass chevron/back controls per allowlist.
- **No Material.**

### Permissions
- **Use:** `GlasmioGroupedList`, `GlasmioListRow`, `GlasmioButton` primary.

### Notifications
- **Target:** Glasmio in-app notification/banner if available. Current local 0.1.7 source: no obvious banner component found; need confirmation/alternative.

## 4. Data/behavior (unchanged)
- Call log/contacts repositories, ContentObserver, permissions, TelecomManager calls, T9 index.

## 5. Open decisions (need user)
1. Switch dial app to local Glasmio source via `includeBuild("../Glasmio")` (recommended) or copy modules?
2. Extend `SfSymbol` enum in local Glasmio for missing tab icons?
3. Bottom nav: use `GlasmioNavigationBar` even if we must extend enum; OK?
4. Info (i) button: plain `SfIcon` + click target (no GlassSurface) — confirm.
5. Contact detail info cards: Amendment A allowed glass; keep glass or make plain?
6. A–Z scroller: Glasmio has no component; small custom overlay acceptable?
7. Missed-call banner: no Glasmio banner found; use which fallback (or build minimal in-app banner)?
8. Keypad layout: follow which Glasmio sample pattern (search/top-bar/list style) for number+suggestions?

## 6. Status / next (handoff)
- Implemented: local `glasmio-icons` includeBuild for missing SfSymbol enum entries; GlasmioNavigationBar in use; selection back hook; settings uses GlasmioMenu.
- Regressions to fix next: keypad layout (split into top input+suggestions / bottom dialpad zones), contacts visual (restore GlasmioGroupedList per section while keeping lazy/perf), selection cancel row animation, keypad/nav refraction tuning.
- See `docs/HANDOFF.md` for the fresh-session checklist.

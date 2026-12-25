# Dial Architecture

Dial is a Kotlin + Jetpack Compose Android dialer (`com.hk.dial`, minSdk 31). It uses Glasmio for glass UI components and local Android providers/Telecom APIs for dialer behavior.

## Modules / source layout

- Single app module: `:app`
- Local Glasmio build included from `../Glasmio` (icons substituted locally for custom SF symbol needs).
- Main code: `app/src/main/java/com/hk/dial/`

## Layers

### UI (`ui/*`)

Compose screens and UI state. UI reads data through `data/*` repositories/stores and triggers actions via ViewModels/helpers.

- `ui/RootShell.kt` / `ui/RootBottomControls.kt` — root tab shell, selection bar, settings/detail/call overlays.
- `ui/keypad` — keypad, T9 suggestions, dial actions.
- `ui/calls` — recents list, call grouping, recordings.
- `ui/contacts` — contacts list/search/selection.
- `ui/detail` — contact detail/edit screens.
- `ui/favourites` — favourites.
- `ui/settings` — settings sections/dialogs/tools/about/updates.
- `ui/call` — in-call screen (split into layout/actions/panels/menus/overlays/recording/dtmf/conference/transition/background/support files).
- `ui/components` — reusable UI components.
- `ui/scale` — UI/perf scaling.

### Data (`data/*`)

Android/provider access and app-facing state.

- `data/calllog` — call log reads/refresh/missed-new state.
- `data/contacts` — contacts repository/cache/sync, contact writer, accounts, wallpapers, trash.
- `data/directory` — number-to-identity lookup for UI.
- `data/recordings` — recording metadata/storage.
- `data/blocking` — blocked numbers.
- `data/update` — GitHub release/update checks.
- `data/logs` — crash/log helpers.

### Telecom (`telecom/*`)

Telecom integration and live call state.

- `DialInCallService` — InCallService bridge.
- `CallRegistry` / `CallRegistryActions` — live call snapshots, actions, conference/merge/swap/end logic.
- `CallNotifications` / `CallNotificationBuilders` / `CallNotificationMissed` — ongoing/incoming/missed notifications.
- `IncomingCallOverlay` / `IncomingCallActionReceiver` / `MissedCallNotificationReceiver` — incoming call UI actions and missed-call ownership.

### Shared helpers

- `util/*` — phone matching/formatting, date/time formatting, contact intents, avatar/color helpers.
- `search/*` — contact search/T9 matching.
- `permissions/*` — permission checks/requests.

## Key behaviors

- **Default dialer role** is required for full in-call/Telecom behavior.
- **In-call UI** is driven by `CallRegistry` snapshots (not by UI-local call state).
- **Call log badge** counts NEW missed calls and is marked read only when Recents is visible in foreground.
- **Missed notifications** are owned by Dial (receiver for `SHOW_MISSED_CALLS_NOTIFICATION`); Dial posts its own missed notifications.
- **Contacts** are read/written through contacts repositories/writer; UI does not query providers directly.
- **Large screens** are split into focused files with the same package and stable screen entry names.

## Build notes

- Gradle Kotlin DSL, AGP/Kotlin/Compose as configured in `build.gradle.kts`.
- Release build is R8/minify+shrink enabled.
- Local verification is typically `:app:compileDebugKotlin`; release builds use `:app:assembleRelease`.

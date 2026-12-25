# Dial AGENTS

This repo is a Kotlin/Jetpack Compose Android dialer (`com.hk.dial`). Keep changes small, behavior-preserving, and easy to review.

## Package layout

- `com.hk.dial` — app entry (`MainActivity`, app wiring).
- `com.hk.dial.data.*` — Android/provider/data access and app state.
  - `data/calllog` — call log repository/models/grouping.
  - `data/contacts` — contacts repository/models/writer/store.
  - `data/directory` — number/identity directory used by UI.
  - `data/blocking`, `data/recordings`, `data/update`, `data/logs` — feature-specific stores/repositories.
- `com.hk.dial.telecom` — Telecom/InCallService integration, call registry, notifications, call actions.
- `com.hk.dial.ui.*` — Compose screens and UI state.
  - `ui/call` — in-call screen.
  - `ui/calls`, `ui/contacts`, `ui/detail`, `ui/favourites`, `ui/keypad`, `ui/settings` — feature screens.
  - `ui/components` — reusable Compose components used across screens.
  - `ui/scale` — UI/perf scaling helpers.
- `com.hk.dial.util` — pure/shared helpers (phone number matching/formatting, time formatting, avatar/color helpers).
- `com.hk.dial.search` — contact/number search logic.
- `com.hk.dial.permissions` — permission helpers.
- `com.hk.dial.theme` — theme/colors.

## Naming

- Kotlin types use `PascalCase`; functions/properties use `camelCase`; constants use `UPPER_SNAKE_CASE`.
- File names match the primary type/screen they contain (e.g. `CallsScreen.kt`, `CallLogRepository.kt`).
- Compose screen entry points are named `*Screen`; reusable UI is named by component role.
- Data classes end with clear role names (`*Entry`, `*Group`, `*State`, `*Record`) when helpful.
- Repositories/stores use `*Repository` / `*Store`; Telecom state/service objects use `*Registry` / `*Service` / `*Notifications`.

## Shared code

- Put pure formatting/parsing/matching helpers in `util/`.
- Put reusable Compose UI in `ui/components/`.
- Put Android provider/system access in `data/*`, `telecom/`, or `permissions/` (not in UI composables).
- Put feature business logic next to its feature package; only move code to a shared package when it is used by more than one feature.

## Rules

- **Search first:** before writing a helper, search for an existing helper/function with the same behavior and reuse or extend it.
- **No provider access in UI:** UI code (`ui/*`) must not query Android providers/content resolvers directly (`ContactsContract`, `CallLog`, `ContentResolver.query`, etc.). UI should read through `data/*` repositories/stores/view models.
- **No behavior/visual changes during refactors:** preserve existing behavior and visuals, especially on the call screen.
- **Small commits:** make one focused change per commit so regressions are easy to isolate.
- **Consistency over novelty:** follow existing patterns in the touched package before introducing a new pattern.

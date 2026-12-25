# Dial AGENTS

This repo is a Kotlin/Jetpack Compose Android dialer (`com.hk.dial`). Keep changes small, behavior-preserving, and easy to review.

## Build / verify

- Local debug compile (project convention):  
  `proot-distro login ubuntu -- bash -lc 'cd /data/data/ai.antigem/files/home/dial && ./gradlew :app:compileDebugKotlin --console=plain'`
- Local release APK:  
  `proot-distro login ubuntu -- bash -lc 'cd /data/data/ai.antigem/files/home/dial && ./gradlew :app:assembleRelease --console=plain'`
- Output APK: `app/build/outputs/apk/release/app-release.apk`
- Runtime/device call tests are not available in this environment; verify compile after each code move and do device validation on Android.

## Package layout

- `com.hk.dial` — app entry (`MainActivity`, `DialApp`, app wiring).
- `com.hk.dial.data.*` — Android/provider/data access and app state (no UI).
  - `data/calllog` — call log repository/models/grouping.
  - `data/contacts` — contacts repository/models/writer/store/account helpers.
  - `data/directory` — number/identity directory used by UI.
  - `data/blocking`, `data/recordings`, `data/update`, `data/logs` — feature-specific stores/repositories.
- `com.hk.dial.telecom` — Telecom/InCallService integration, call registry, notifications, call actions/receivers.
- `com.hk.dial.ui.*` — Compose screens and UI state.
  - `ui/call` — in-call screen (split into focused files; keep call behavior/visuals unchanged).
  - `ui/calls`, `ui/contacts`, `ui/detail`, `ui/favourites`, `ui/keypad`, `ui/settings` — feature screens.
  - `ui/components` — reusable Compose components used across screens.
  - `ui/scale` — UI/perf scaling helpers.
- `com.hk.dial.search` — contact/number search logic.
- `com.hk.dial.permissions` — permission helpers/UI.
- `com.hk.dial.theme` — theme/colors.
- `com.hk.dial.util` — pure/shared helpers (phone number matching/formatting, time formatting, avatar/color/contact intents).

## Naming

- Kotlin types use `PascalCase`; functions/properties use `camelCase`; constants use `UPPER_SNAKE_CASE`.
- File names match the primary type/screen they contain (e.g. `CallsScreen.kt`, `CallLogRepository.kt`).
- Compose screen entry points are named `*Screen`; reusable UI is named by component role.
- Large screens may be split into focused companion files in the same package (e.g. `CallScreenLayout.kt`, `CallsRecordings.kt`, `ContactEditForm.kt`). Keep the public screen/API entry stable.
- Data classes end with clear role names (`*Entry`, `*Group`, `*State`, `*Record`, `*Args`) when helpful.
- Repositories/stores use `*Repository` / `*Store`; Telecom state/service objects use `*Registry` / `*Service` / `*Notifications` / `*Receiver`.

## Shared code

- Put pure formatting/parsing/matching helpers in `util/`.
- Put reusable Compose UI in `ui/components/`.
- Put Android provider/system access in `data/*`, `telecom/`, or `permissions/` (not in UI composables).
- Put feature business logic next to its feature package; only move code to a shared package when it is used by more than one feature.
- Prefer extending an existing helper over adding a near-duplicate.

## Rules

- **Search first:** before writing a helper, search for an existing helper/function with the same behavior and reuse or extend it.
- **No provider access in UI:** UI code (`ui/*`) must not query Android providers/content resolvers directly (`ContactsContract`, `CallLog`, `ContentResolver.query`, etc.). UI should read through `data/*` repositories/stores/view models.
- **No behavior/visual changes during refactors:** preserve existing behavior and visuals, especially on the call screen.
- **Small commits:** make one focused change per commit so regressions are easy to isolate. Commit only after the relevant compile/check passes.
- **Consistency over novelty:** follow existing patterns in the touched package before introducing a new pattern.
- **Keep files focused:** aim to keep source files under ~400 lines; when splitting, do one safe extraction at a time and keep names/locations obvious.
- **Do not touch unrelated local changes:** this repo may have local uncommitted files (e.g. release/signing config, local.properties); do not revert or include them unless asked.

## Release/docs

- Update `CHANGELOG.md` and `docs/RELEASE_NOTES_<version>.md` for user-facing releases.
- Bump `versionCode`/`versionName` in `app/build.gradle.kts` for release builds.
- Keep README/architecture notes aligned with real behavior when they become stale.

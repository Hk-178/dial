# Architecture

## Overview

Dial is a single-module Android app (`:app`) written in Kotlin with Jetpack Compose.

- **UI:** Compose + Glasmio (glass components/scaffold/icons)
- **Min SDK:** 31
- **Target/compile SDK:** 37 (preview toolchain in this project setup)
- **Package:** `com.hk.dial`

## Main areas

- `app/src/main/java/com/hk/dial/ui/`
  - `RootShell.kt` — app shell, tab navigation, floating dock, screen wiring.
  - `keypad/` — dial pad, T9 suggestions, dial actions.
  - `calls/` — recents list, call rows, call history UI.
  - `contacts/` — contacts list/search UI.
  - `favourites/` — favourites UI.
  - `detail/` — contact detail and edit screens.
  - `call/` — in-call UI and controls.
  - `settings/` — settings, about, update flow.
  - `components/` — shared UI pieces (dock, avatar, crop, list helpers).

- `app/src/main/java/com/hk/dial/data/`
  - `contacts/` — contacts repository/writer and contact-related stores.
  - `calllog/` — call log repository/models.
  - `recordings/` — call recording storage (MediaStore).
  - `update/` — GitHub release check/download/install helpers.

- `app/src/main/java/com/hk/dial/telecom/`
  - Telecom integration (`InCallService`, call state/connection handling, notifications).
  - Call recording accessibility service.

- `app/src/main/java/com/hk/dial/permissions/`
  - Runtime permission flow.

## Build notes

- Glasmio is mostly consumed from Maven, but `glasmio-icons` is substituted from local source (`../Glasmio`) via `settings.gradle.kts`.
- SF Symbol assets are trimmed by Glasmio's built-in packager using:
  - `glasmio.sfcompose.sourceRoots=app/src/main` in `gradle.properties`
- Do not keep full SF symbol asset copies in `app/src/main/assets`; the packager generates the used set.

## Release/build command (project environment)

```sh
proot-distro login ubuntu -- bash -lc 'cd /data/data/ai.antigem/files/home/projects/dial && export ANDROID_HOME=/root/android-sdk ANDROID_SDK_ROOT=/root/android-sdk && ./gradlew :app:assembleRelease --no-daemon --console=plain'
```

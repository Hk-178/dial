# Dial

A glass dialer for Android: Kotlin + Jetpack Compose, styled after the Oppo ColorOS
Phone/Contacts apps, with all glass effects from [Glasmio](https://github.com/NEORUAA/Glasmio).

Personal use only, not published on the Play Store.

## Status

Phase 1, milestone **M1**: app scaffold, dark-only theme, permissions onboarding, floating
glass tab bar and page container. See [docs/M0-glasmio-mapping.md](docs/M0-glasmio-mapping.md)
for the component mapping.

## Build

Build inside the proot Ubuntu container (the Termux side has no Android SDK):

```sh
proot-distro login ubuntu -- bash -lc 'cd /data/data/ai.antigem/files/home/projects/dial &&
  export ANDROID_HOME=/root/android-sdk ANDROID_SDK_ROOT=/root/android-sdk &&
  ./gradlew :app:assembleRelease'
```

- Release APK: `app/build/outputs/apk/release/app-release-unsigned.apk`
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`

`glasmio-icons` ships the complete SF Symbols catalog (~80 MB). The
`TrimSfSymbolAssets` task in `app/build.gradle.kts` keeps only the symbols the app and the
Glasmio controls actually use. Symbols referenced inside Glasmio components are listed in
`app/sf-symbols-library.txt`; app symbols are discovered from Kotlin string literals.

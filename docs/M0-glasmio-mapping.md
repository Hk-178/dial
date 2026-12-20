# M0: Glasmio mapping for the Glass Dialer

Read: Glasmio `README.md`, `docs/components.md`, and the source of `GlassBottomBar.kt`,
`GlassButtons.kt`, `GlassControls.kt`, `IosSheets.kt`, `IosOverlays.kt`, `IosMenus.kt`,
`IosLists.kt`, `IosAlerts.kt`, `GlassSearchBar.kt`, `IosPinnedListPage.kt`,
`GlasmioNavigationScaffold.kt`, `GlasmioNavDisplay.kt`, `GlassSurface.kt`,
`DampedDragAnimation.kt`, plus the sample app. Glasmio version: **0.1.7**.

## (a) Need → Glasmio API

### Shell and theme

| Need | Glasmio API | How |
|---|---|---|
| Dark-only theme | `GlasmioTheme(isDark = true, colors = ..., appearance = ...)` | Force dark; custom `GlassColors` for pure black background and green accent |
| Glass sampling root | `GlasmioBackdropHost(sampledContent, overlayContent)` | One per root page; page content is sampled, glass chrome lives in the overlay |
| Reduced transparency | `GlassAppearance(reduceTransparency = ...)` | Follow the system setting |
| Glass diffusion | `GlassAppearance(glassDiffusion = ...)` | Default 0.5 |

### Bottom dock

| Need | Glasmio API | How |
|---|---|---|
| Floating glass tab bar | `GlasmioNavigationBar(items, selectedKey, onSelected, onExpand, compactProgress, style = GlasmioNavigationBarStyle.Portrait)` | Two tabs, always expanded (`compactProgress = 0f`) |
| Tab model | `GlasmioTabItem(key, label, symbol)` | `phone.fill`, `person.crop.circle.fill` |
| Tab bar + FAB row | `GlasmioNavigationBarWithTrailingItem(...)` | Native shared-glass contact; see gap 11 for why the FAB may end up custom |
| Green dial FAB | **No FAB component.** `GlassSurface(shape = CircleShape, emphasis = GlassEmphasis.Prominent, navigationSurfaceColor = green, onClick = ...)` + `SfIcon` | 56 dp custom FAB with press highlight; `AnimatedContent` swaps dialpad/plus |
| Round glass buttons (search, overflow, back, star, edit) | `GlasmioIconButton(onClick = ..., size = 44.dp)` + `SfIcon` | Header and detail-page actions |

### Calls tab

| Need | Glasmio API | How |
|---|---|---|
| Page shell + large collapsing title | `GlasmioPinnedListPage(title = "Calls", actions = { ... }, listState, showScrollBar = false)` | Actions slot carries the filter pill and two icon buttons |
| All / Missed pill | `GlasmioSegmentedControl(items = listOf(0 to "All", 1 to "Missed"), selected, onSelected, height = 34.dp)` | Glass indicator slides with a spring |
| Call row | `GlasmioListRow(titleContent, subtitleContent, leading = Avatar, trailing = ...)` | Missed name uses `titleColor` coral red; separator is built in |
| Direction icons/badges | `SfIcon("arrow.up.right")`, `arrow.down.left`, `arrow.down.right` | Missed arrow in red |
| Empty state | `GlasmioContentUnavailableView(GlasmioContentUnavailableConfiguration.empty(text, systemName))` | |
| Overflow menu | `GlasmioMenu(expanded, onExpandedChange, itemCount, anchor, content)` + `GlasmioMenuItem(title, onClick, systemName)` | Default morph-from-anchor |
| Delete confirmation | `GlasmioAlertDialog(visible, title, buttons = listOf(GlasmioAlertButtonSpec(...)))` | `GlasmioAlertButtonRole.Destructive` / `Cancel` |
| Inline search | `GlasmioSearchBar(...)` for the glass variant; or a solid capsule + `GlasmioTextField`/`BasicTextField` | The spec asks for solid, so the custom capsule is the faithful one |

### Keypad

| Need | Glasmio API | How |
|---|---|---|
| Sheet above the tab bar | `GlassSurface(shape = ContinuousRoundedRectangle(38.dp), style = GlassSurfaceStyle.Navigation)` + `DampedDragAnimation` | Non-modal overlay inside the page `Box`, bottom padding = dock height. See gap 2 |
| Native sheet material (optional) | `GlasmioSheetSurface(backdrop, shape = ContinuousRoundedRectangle(38.dp))` | Sheet surface primitive without a dialog window |
| Modal auxiliary sheets (SIM chooser) | `GlasmioBottomSheet(visible, onDismissRequest, fitContent = true, sheetState = rememberGlasmioSheetState(...))` | Dialog-based; only for things that may cover the dock |
| Key pills | `GlassSurface(shape = ContinuousRoundedRectangle(20.dp), emphasis = GlassEmphasis.Regular, onClick = ...)` | 3×4 rounded rectangles, built-in press highlight |
| Call button | `GlasmioButton(emphasis = GlassEmphasis.Prominent, navigationSurfaceColor = green, onClick = ...)` | Wide green capsule |
| Backspace | `GlasmioIconButton` or `GlassSurface` | `SfIcon("delete.left")`, long-press clears all |
| Typed number | Plain `Text` + `TextFieldValue` | Auto-shrink; clipboard paste on long-press |
| T9 match rows | `GlasmioListRow(titleContent, leading, onClick)` | Matching is app-side |

### Contacts and detail

| Need | Glasmio API | How |
|---|---|---|
| Contacts page shell | `GlasmioPinnedListPage(title = "Contacts", subtitle = "N contacts", actions = { ... }, showScrollBar = false)` | Subtitle is a first-class parameter |
| A-Z fast scroller | `GlasmioSectionIndex(sections, onSectionSelected)` | Right-edge drag; prepend "☆" to the list. Haptic + bubble are ours |
| Section headers | `GlasmioSectionTitle(title)` | Small grey letter |
| Starred header | `GlasmioSectionTitle` + `SfIcon("star.fill", tint = gold)` | |
| My contact / My groups | `GlasmioListRow(title, leading = { ... }, onClick)` | |
| Contact detail glass cards | `GlassSurface(shape = ContinuousRoundedRectangle(26.dp), style = GlassSurfaceStyle.Navigation)` | `GlasmioCard` is solid, not glass (gap 3) |
| Photo header blur | `AnimatedBlurEffect.kt` → `createAnimatedBlurComposeRenderEffect(...)` on a `graphicsLayer` | Blur only the photo layer, never the scrolling cards |
| Header scrim | Custom `Brush.verticalGradient` (or `Modifier.scrollEdgeContentFade`) | Spec wants an eased scrim, not progressive blur |

### Settings and forms

| Need | Glasmio API | How |
|---|---|---|
| Settings page | `GlasmioPinnedListPage(title = "Call", onNavigateBack = ...)` | Round glass back button is provided |
| Solid cards | `GlasmioGroupedList { ... }` | Solid, rounded, no glass |
| Switch rows | `GlasmioSwitchPreference(title, checked, onCheckedChange)` / `GlasmioSwitch` | Persist to DataStore |
| Choice rows | `GlasmioListPreference(...)` | Speed dial, recording limits, etc. |
| Plain chevron rows | `GlasmioListRow(title, detail, onClick)` | Detail renders right-aligned value |
| Group labels | `GlasmioPreferenceGroupTitle(title)` / `GlasmioCardTitle(title)` | |
| New contact form | `GlasmioPinnedListPage` + `GlasmioGroupedList` + `GlasmioTextField(value, onValueChange, placeholder)` | |
| Blocklist | `GlasmioPinnedListPage` + grouped rows + `GlasmioAlertDialog` for adding/removing | |

### Navigation, motion, icons

| Need | Glasmio API | How |
|---|---|---|
| Horizontal push/pop with parallax | `GlasmioNavDisplay(backStack, motion, onBack, swipeBackEnabled = false, entryProvider = ...)` | Uses `iosTransitionSpec` / `iosPopTransitionSpec` by default |
| Back button | `GlasmioIconButton { SfIcon(SfSymbol.ChevronBack, ...) }` | |
| Icons | `SfIcon(symbol, contentDescription, size, tint)` | Enum `SfSymbol` or any catalog name as `String` |
| Haptics | **No Glasmio API.** `LocalHapticFeedback.current.performHapticFeedback(...)` or `Vibrator` | One `Haptics` wrapper for keypad, tabs, menus, A-Z, toggles |
| Remove animations | Compose `LocalMotionDurationScale` / system animator scale | App-side check |

## (b) What Glasmio cannot do, and the workaround

1. **No FAB.** Build `DialFab` on `GlassSurface(CircleShape, Prominent)` with a green navigation surface tint and `SfIcon`; swap icon with `AnimatedContent`.
2. **Keypad sheet above the tab bar.** `GlamioBottomSheet` is a modal `Dialog`: it would own the whole window and block the tab bar. Use a non-modal `GlassSurface`/`GlasmioSheetSurface` inside the page `Box`, anchored above the dock, with `DampedDragAnimation` for drag-to-dismiss. Keep `GlasmioBottomSheet` for modal auxiliary panels only.
3. **`GlasmioCard` is solid, not glass.** It paints `elevatedBackground`; its `backdrop` parameter is unused. Use `GlassSurface(ContinuousRoundedRectangle(...))` for the contact-detail cards.
4. **A-Z index has no haptics, no letter bubble, no star.** `GlasmioSectionIndex` gives drag + index callback only. Add the haptic in `onSectionSelected`, draw our own bubble overlay, and pass "☆" as the first section label.
5. **No haptics API at all.** Use Compose `LocalHapticFeedback` (`SegmentFrequentTick`, `LongPress`, `GestureThresholdActivate`) or `Vibrator` for finer control.
6. **No image loading.** Contact photos come from `ContactsContract`; write a small loader (`ContentResolver.openInputStream` + `BitmapFactory` with `inSampleSize` + `LruCache`). No Coil needed.
7. **No colour extraction.** Downsample the photo to ~24×24 and average it for the glass-card tint; cache per contact.
8. **No T9 / number matching / normalization.** Build the in-memory digit index in the app; start with `PhoneNumberUtils` and add libphonenumber only if matching proves poor.
9. **No solid inline search field.** `GlasmioSearchBar` is glass and `GlasmioTextField` is a form row. Compose a solid capsule + `BasicTextField` (or use `GlasmioSearchBar` with `sampleBackdrop = false`).
10. **Keypad keys are rounded rectangles; `GlasmioButton` is always a `Capsule`.** Use `GlasmioButton` for capsule actions (call) and `GlassSurface` with `ContinuousRoundedRectangle` for the keys.
11. **FAB visibility is tied to the bar in `GlasmioNavigationBarWithTrailingItem`.** Its trailing item cannot hide independently of the bar. Compose the dock as `Row { GlasmioNavigationBar(...); AnimatedVisibility(!keypadOpen) { DialFab() } }`; revisit the merged-contact variant if the FAB may stay visible.
12. **No photo-header scroll behavior.** Contact detail is a custom `LazyColumn` with a photo layer, blur/tint driven by scroll offset; no Glasmio page component does this.
13. **No permissions onboarding.** Plain Compose screen with `GlasmioButton`.
14. **No SIM chooser.** `GlasmioActionSheet` / `GlasmioAlertDialog` with one button per SIM.
15. **No DTMF tones.** `AudioManager.playSoundEffect(TONE_DTMF_*)` in the app.

## (c) Module and package structure

One Gradle module, `:app` (personal app, Glasmio already carries the UI split; splitting further only slows builds):

```
app/src/main/java/com/hk/dial/
  DialApplication.kt
  MainActivity.kt
  theme/            DialTheme.kt (GlasmioTheme dark-only config, DialColors, DialTypography)
  navigation/       DialDestinations.kt, DialNavDisplay.kt (GlasmioNavDisplay wiring)
  ui/
    components/     GlassDock.kt (tab bar + FAB), FilterPill.kt, GlassIconAction.kt,
                    ContactAvatar.kt, SectionHeader.kt, Haptics.kt, ScrollScrim.kt
    calls/          CallsScreen.kt, CallsViewModel.kt, CallLogRow.kt, CallGrouping.kt
    keypad/         KeypadSheet.kt, KeypadViewModel.kt, T9Index.kt, KeyButton.kt
    contacts/       ContactsScreen.kt, ContactsViewModel.kt, AzScroller.kt, ContactRow.kt
    detail/         ContactDetailScreen.kt, ContactDetailViewModel.kt, PhotoHeader.kt,
                    CallHistoryCard.kt
    settings/       SettingsScreen.kt, CallSettingsScreen.kt, CallRecordingScreen.kt,
                    BlockListScreen.kt, SettingsViewModel.kt
    newcontact/     NewContactScreen.kt, NewContactViewModel.kt
    permissions/    PermissionsScreen.kt, PermissionsViewModel.kt
  data/
    contacts/       ContactsRepository.kt, Contact.kt, ContactPhotoLoader.kt
    calllog/        CallLogRepository.kt, CallLogEntry.kt
    settings/       SettingsRepository.kt (DataStore)
    blocklist/      BlockListRepository.kt
  util/             PhoneNumbers.kt, AvatarColor.kt, TimeFormats.kt
```

## (d) SDK and dependencies

- **minSdk 31** (Glasmio's minimum; glass falls back to standard blur on 31–32, AGSL refraction needs 33)
- **targetSdk 37**, **compileSdk 37.2**, build tools 37.0.0
- **JDK 21** (Glasmio requires 21)
- Test device: OPPO Find X8 (Android 13+)

```kotlin
// build
AGP 9.5.3
org.jetbrains.kotlin.plugin.compose 2.5.0
Gradle wrapper 9.9.3

// app
implementation(platform("androidx.compose:compose-bom:2026.12.00"))
implementation("androidx.compose.ui:ui")
implementation("androidx.compose.foundation:foundation")
implementation("androidx.compose.material3:material3")
implementation("androidx.activity:activity-compose:1.13.0")
implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
implementation("androidx.datastore:datastore-preferences:1.2.1")

// Glasmio 0.1.7 (Maven Central)
implementation("io.github.neoruaa.glasmio:glasmio-ui:0.1.7")
implementation("io.github.neoruaa.glasmio:glasmio-scaffold:0.1.7")
implementation("io.github.neoruaa.glasmio:glasmio-icons:0.1.7")
```

Deliberately omitted: Coil (custom photo loader), libphonenumber (revisit if matching is poor), Material icons, navigation-compose (navigation3 comes transitively through `glasmio-scaffold`).

APK size: `glasmio-icons` ships the full SF Symbols catalog (~80 MB of assets). Copy Aperture's `TrimSfSymbolAssets` task (or vendor Glasmio's `scripts/package_sfcompose.py`) so only the shards used by the dialer are packaged.

Build environment: proot Ubuntu container with `ANDROID_HOME=/root/android-sdk` and the Gradle cache in `/root/.gradle` (same setup as Aperture). The Glasmio 0.1.7 artifacts and Compose BOM 2026.12.00 are already in that cache.

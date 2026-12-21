# Dialer v2 decisions / audits (living)

This file records pre-code audits and decisions made while implementing V2 (Amendments A/B/C).

## Decisions (unattended)
- Screenshot referenced by Amendment C was not present as an image attachment in the agent context (only markdown specs). Followed written specs + Amendment C description as source of truth; used standard iOS Phone conventions only where specs were silent.
- Bottom bar: rebuilt as reusable glass pill using `GlassSurface` + `SfIcon` strings (no `SfSymbol` enum limit), matching M1 look (glass pill, spacing/size/blur feel), no FAB. (Amendment C Q4 approved this.)
- Backdrop: kept safe `GlasmioBackdropHost` + `layerBackdrop` overlay content structure (not M1 sampledContent-inside-host) to avoid previously fixed native hwui RenderNode recursion crash; glass still samples content backdrop.
- Overflow menus: Contacts=`Settings` only. Recents=`Select`, `Delete call history`, `Settings`. Contact detail=`Edit`, `Share`, `Delete`. (Approved.)
- Settings list: Keypad tones, Haptic feedback, Contact sort order, Name display format, About/licences (Glasmio + SF Symbols). (Approved.)
- Default tab: last used tab; first launch Keypad. (Confirmed.)
- Material icons: none found in code/Gradle; will keep absent and not add.
- “Block & filter” menu removed. Project-wide feature terms (`spam/caller id/recording/speed dial/operator/blocklist`) not present as features; remaining `filter` matches are programming terms.
- Destructive actions use Glasmio destructive roles/types (`GlasmioButton` destructive / `GlasmioAlertButtonRole.Destructive` / menu destructive styling where available).

## Glass audit (Amendment A)
| Element | Screen | Allowlist | Action |
|---|---|---:|---|
| Bottom tab bar pill | Root | Yes (1) | Keep M1-style glass pill, 4 tabs |
| Selection action bar pill | Contacts/Recents/Favourites selection | Yes (1, per C) | Reuse same glass pill component |
| Keypad round number keys | Keypad tab | Yes (2) | Glass round keys |
| Search field/button | Contacts/search flows | Yes (3) | Use Glasmio search component |
| Round back/add/overflow buttons | Headers/detail | Yes (4) | Glass round buttons, inset-aware |
| Overflow popup menu | Recents/others | Yes (4) | Glasmio menu |
| Contact detail Call/Message/Video + info cards | Contact detail | Yes (5) | Glass |
| Settings toggles/chevrons | Settings | Yes (6) | Glass controls; rows/cards solid |
| All \| Missed pill | Recents | Yes (7) | Keep |
| Everything else | All | No | Plain/solid |

## Removal list (Amendment A)
| Item | Location | Action |
|---|---|---|
| Block & filter menu | `ui/calls/CallsScreen.kt` | Removed |
| Old keypad sheet/FAB/M3 dial wiring | `RootShell.kt`, `KeypadSheet.kt`, `GlassDock.kt` | Removed/replaced |
| Block/spam/caller-id/recording/speed-dial/operator features | repo-wide | Not present; none added |

## Action inventory (Amendment B + C)
| Screen | Action | Role | Library type | Glass | Icon |
|---|---|---|---|---:|---|
| Keypad | Call | primary | solid green circular button (prominent green) | No | `phone.fill` / `phone.badge.waveform.fill` |
| Keypad | Backspace | plain | plain icon | No | `delete.left` |
| Keypad | Add contact | neutral | round glass icon button | Yes | `person.badge.plus` |
| Keypad | Key press | neutral | glass key surface | Yes | text / optional `recordingtape` |
| Recents | All/Missed | toggle | `GlasmioSegmentedControl` | Yes | - |
| Recents | Search | neutral | glass round/search control | Yes | `magnifyingglass` |
| Recents | Overflow | neutral | `GlasmioIconButton`+`GlasmioMenu` | Yes | `ellipsis` |
| Recents menu | Select/Delete call history/Settings | neutral/destructive/neutral | menu items (destructive for delete) | menu glass | `checkmark.circle`/`trash`/`gearshape` |
| Selection bar | Favourite/Unfavourite | neutral toggle | reusable glass pill action | Yes (bar) | `star`/`star.fill` |
| Selection bar | Share | neutral | reusable glass pill action | Yes (bar) | `square.and.arrow.up` |
| Selection bar | Delete/Remove favs | destructive | destructive-styled action + confirm dialog destructive | Yes bar / dialog plain | `trash` |
| Delete confirm | Cancel/Delete | cancel/destructive | `GlasmioAlertButtonRole` | No | - |
| Contact detail | Back | neutral | round glass | Yes | `chevron.left` |
| Contact detail | Edit/Share/Delete | neutral/neutral/destructive | library buttons | Delete no-glass unless allowed; back/round controls per list | `pencil`/`square.and.arrow.up`/`trash` |
| Settings | toggles/chevrons/back | toggle/neutral | glass controls | Yes (6) | `chevron.left`/`chevron.right` |

## Implementation notes (per milestone)
- V1: Restored M1-style glass pill dock as reusable `GlassPillBar` (GlassSurface+SfIcon strings). 4 tabs: Favourites/Recents/Contacts/Keypad. Removed keypad sheet/FAB and dial-result coupling. Status bar inset applied at root content; dock keeps nav-bar padding.
- V2: Keypad is normal tab page with circular glass keys, solid green call button, plain backspace glyph, add-contact glass button, paste on long-press, last-dialed on empty call, SIM chooser.
- V3: Solid suggestion card (not glass) with spring enter/exit and animated content; top T9/contact match + "More Results" row opens Contacts search prefilled. Matching stays off-main-thread via existing T9 index.
- V4: Favourites/Recents/Contacts screens cleaned; Contacts uses GlasmioSearchBar (54dp) with animated result rows and green highlight.
- V4b: Bottom bar swaps to glass action bar in selection mode (Recents wired fully; Contacts has basic in-memory fav/share/delete selection; Favourites selection minimal). Top delete control replaced by Select all/Cancel text in Recents.
- V5: Basic Contact detail (glass call/message/video + info cards, back glass button) and Settings (solid grouped cards, glass toggles/chevrons/back).

## Known gaps / deviations
- No iOS screenshot image was available in context; layout follows written spec.
- GlasmioSearchBar used for Contacts; did not fully replicate iOS "expand on tap" nav animation due to library API/time.
- Contact favourite/delete/share in V4b are partially in-memory/best-effort (no full ContentResolver contact delete pipeline). Recents delete uses call-log delete.
- "More Results" count shows returned match count, not total contacts count.
- No back button existed on top-level tabs; back glass button added for Settings/Detail.
- Material icons dependency was never present.
- Keystore is outside repo (`dial-signing/release.jks`); release signing config is local/personal.

## Amendment D component mapping (strict Glasmio pass)
| UI piece | Glasmio component/symbol | Notes |
|---|---|---|
| Bottom tab bar | `GlassSurface` + `SfIcon` (`GlassPillBar`) | **Hand-built layout** (recorded reason): `GlasmioNavigationBar` requires `SfSymbol` enum; 0.1.7 enum lacks needed icons (person.2/circle.grid.3x3). Using maven dep, not local source. |
| Selection action bar | same `GlassPillBar` | same reason |
| Round glass keys | `GlassSurface` + `SfIcon`/Text | Glasmio surface used |
| Search bar (Contacts) | `GlasmioSearchBar` | Glasmio |
| Segmented All/Missed | `GlasmioSegmentedControl` | Glasmio |
| Menus | `GlasmioMenu` / `GlasmioMenuItem` | Glasmio |
| Alerts/dialogs | `GlasmioAlertDialog` | Glasmio |
| List page headers | `GlasmioPinnedListPage` | Glasmio |
| Icon buttons | `GlasmioIconButton` | Glasmio |
| Buttons | `GlasmioButton` | Glasmio |
| Switches | `GlasmioSwitch` | Glasmio |
| Grouped list (permissions) | `GlasmioGroupedList` / `GlasmioListRow` | Glasmio |
| Empty states | `GlasmioContentUnavailableView` | Glasmio |
| Typography | `IosTypography` (Glasmio core) | Glasmio |
| Colors/theme | `GlasmioTheme`/`LocalGlassColors` | Glasmio |
| Icons | `SfIcon` (Glasmio icons) | Glasmio SF Symbols |
| Text rendering | `BasicText` via `DialText` wrapper | Removed material3 Text; no Material |

## Amendment D fixes applied
- Removed material3 imports/dependency; replaced with `DialText` (BasicText) wrapper.
- Keypad is root on every launch; back goes to Keypad then exits.
- Recents: removed search, moved All/Missed into scroll content (no overlap with collapsing title).
- Contacts: search icon size 20dp, control height 56dp.
- Keypad: reserved suggestion area height so keys do not move.
- Back handler wired for detail/settings/selection/tab stack.

## Remaining constraints
- No Glasmio notification/banner component found in 0.1.7 source; missed-call in-app banner not implemented (recorded).
- Full list/row migration to GlasmioListRow everywhere not completed (would risk regressions in this pass); used Glasmio components where already present.
- Navigation still uses GlassPillBar for enum reason above.

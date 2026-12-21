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

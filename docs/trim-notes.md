# SF Symbols trim notes (Dial)

## 1. Where symbol assets live

- Source: `glasmio-icons` dependency (`io.github.neoruaa.glasmio:glasmio-icons:0.1.7`, AAR).
- Packed assets (in APK under `assets/glasmio/sfcompose/`):
  - `index.sfc` — gzip text. Header `GSFC1`, then lines: `path<TAB>shard<TAB>offset<TAB>length`.
    Example: `symbols/phone.fill.json\t0\t719892\t5748`.
  - `names.sfc` — gzip text. One entry per line: either `name` (self) or `alias<TAB>canonical`.
  - `0.sfc`, `1.sfc`, ... — binary shard files containing concatenated symbol JSON payload bytes.
- Full set size: ~10,472 symbol files across many shards (~73 MB untrimmed contribution to APK).

## 2. How symbols are looked up

- Runtime string-name lookup (not `R.drawable.*`).
- `GlasmioSfComposeAssets` (`glasmio-icons`): loads `names.sfc` into a map and resolves requested name with `resolveName(name)`; returns `null` if missing.
- `SfComposeIcon.loadGlyph()` resolves the requested name, then calls `SymbolAssetStore.load(name, ...)`.
- `SymbolAssetStore` (sfcompose library) reads payload bytes via the data source; `GlasmioSfComposeAssets.openPayload(path)` looks up `path` in `index.sfc` and reads the slice from the numbered shard using `AssetManager.ACCESS_RANDOM` + skip/read.
- App icon usage is string-based: `SfIcon("phone.fill", ...)` etc.
- Glasmio components also use:
  - string literals (e.g. `"chevron.down"`, `"xmark"`), and
  - `SfSymbol` enum values (`SfSymbol.Search` etc.). `SfSymbol` enum stores real `systemName` strings (e.g. `Search -> "magnifyingglass"`).

## 3. Shrinking / keep rules

- `app/build.gradle.kts`: release has `isMinifyEnabled = true`, `isShrinkResources = true`, default proguard optimize file + `proguard-rules.pro`.
- `shrinkResources`/R8 affect Android resources (`res/`) and code, not arbitrary `assets/` files.
- The symbol bloat is in `assets/` from the AAR, so resource shrinking does not remove it and cannot be the fix. Trimming must be done by repacking the `glasmio/sfcompose` assets.

## 4. Why earlier trim broke icons

- Previous attempt scanned source string literals and repacked assets, but it was not validated with a missing-symbol test and was too aggressive / not proven against all runtime names.
- Risk specific to this format: any name missing from `names.sfc` makes `resolveName()` return `null` => icon fails to render. Any missing index/shard payload for a resolved name also fails.
- Runtime lookup means unused-looking names may still be required by Glasmio components or by state variants.

## 5. Safe approach for this repo

- Do not hand-edit assets. Use a rerunnable script (`tools/trim_symbols.py`) that reads an allowlist and rewrites `index.sfc`/`names.sfc`/shards.
- Build allowlist from: app string literals, Glasmio UI/scaffold/core/glass/icons source string literals and `SfSymbol.*` usages mapped via `SfSymbol.kt` system names, plus explicit known names.
- Add a debug-only strict/missing-symbol diagnostic and a unit/instrumentation-style JVM test that asserts every allowlisted symbol resolves against the trimmed asset set.
- Trim in batches, clean build + test + install+manual screen check after each batch. Keep untrimmed fallback APK.
# Toolkit

A personal Android app that holds small tools: things you need on your phone but don't
want to trust to a third-party app, and that are too small to be apps of their own.

Current tools:

| Tool | What it does |
|---|---|
| **Developer options** | Quick Settings tile to show or hide Developer options. Optionally also turns off USB and wireless debugging (some banking apps check those too). |
| **Wireless debugging** | Quick Settings tile to turn ADB over Wi-Fi on and off. While it's on, the tile shows the phone's address (`ip:port`). |
| **Matiks solver** | Accessibility service limited to the Matiks app. Recognises a puzzle, screenshots its board, solves it and draws the answer as an overlay. Supports: Pipes, Tango, Wend, Flow, Queens, Sudoku, Zip, Patches, Flip (any grid size). |

### Matiks solver

Matiks draws its boards as images, so each puzzle reads its board from a screenshot. The
screen structure is only used to tell which puzzle is open (its title) and where the board
is. To add a puzzle, implement `MatiksPuzzle` under `features/matiks/puzzles/<name>/` and list
it in `MatiksPuzzles.all`. Put a board screenshot in `app/src/test/resources/matiks/` and
test the reader against it. The panel's **Dump** button saves the screen structure and a
screenshot to `/sdcard/Android/data/dev.toolkit/files/matiks/` for studying a new puzzle.

Wend reads its letters from the screen text rather than pixels, and checks words against a
bundled English word list (`app/src/main/assets/wend/words.txt`, built from
[SCOWL](http://wordlist.aspell.net/) by `tools/build_wend_words.py`; licence in
`SCOWL-LICENSE.txt` next to it). Matiks' own word list isn't public. The solver only accepts
a set of words that uses every tile, and if several do, it picks the one with the most
common words.

Ground rules the app keeps:

- **No internet permission.** Nothing in the app can send data off the phone.
- **Each permission belongs to a feature**, with a comment in `AndroidManifest.xml` saying which one.
- **No backups or device transfers** of app data (`res/xml/data_extraction_rules.xml`).
- **Tiles ask you to unlock first** when you use them from the lock screen.
- **Switching a tool off removes its components**, so its tile disappears from the tile picker as well.

## Install

Needs Android 11 or newer.

```powershell
.\gradlew.bat assembleRelease
```

```powershell
adb install -r app\build\outputs\apk\release\app-release.apk
```

The release build is minified (about 2 MB) and signed with your local debug key, so it
installs as-is. Use `assembleDebug` for a debuggable build.

### One-time permission grant

Both current tools change system settings, which needs `WRITE_SECURE_SETTINGS`. Android
only lets you grant it over ADB. You grant it once; it stays through reboots and app
updates, and uninstalling the app removes it.

```powershell
adb shell pm grant dev.toolkit android.permission.WRITE_SECURE_SETTINGS
```

On Xiaomi, Redmi and POCO phones, first turn on **USB debugging (Security settings)** in
Developer options, or the grant fails.

### Adding the tiles

On Android 13 and newer, open Toolkit and tap **Add tile** on a tool's card. On older
versions, edit the Quick Settings panel and drag the tiles in. Long-pressing a tile opens
the related system screen (Developer options).

## How it's built

```
app/src/main/kotlin/dev/toolkit/
├── FeatureRegistry.kt         ← the list of all tools (add yours here)
├── ToolkitApp.kt
├── core/                      ← shared by every tool; no tool-specific code
│   ├── Feature.kt             ← what a tool is
│   ├── Requirement.kt         ← a one-time setup step (e.g. a permission)
│   ├── FeatureState.kt        ← on/off per tool; enables/disables its components
│   ├── requirements/          ← reusable requirements (SecureSettingsPermission)
│   ├── system/                ← helpers: Settings.Global, Wi-Fi IP, system props
│   ├── tile/                  ← ToggleTileService base, long-press handler
│   └── ui/                    ← shared Compose pieces (CommandBlock, SwitchRow)
├── features/                  ← one package per tool
│   ├── developeroptions/
│   └── wirelessdebugging/
└── ui/                        ← home screen and theme
```

The home screen is generated from `FeatureRegistry`: one card per tool, with an on/off
switch, live status, the tool's own options, and an **Add tile** button. Setup steps
from all enabled tools are collected and shown once at the top.

## Adding a new tool

1. **Create a package** `features/<name>/`.
2. **Write the feature object** by subclassing `Feature`:
   ```kotlin
   object MyFeature : Feature() {
       override val id = "my_feature"          // stable: used as a preferences key
       override val title = "My feature"
       override val description = "What it does, in one sentence."
       override val icon = R.drawable.ic_tile_my_feature
       override val requirements = listOf(SecureSettingsPermission) // or none
       override val tiles = listOf(MyTileService::class.java)       // if it has tiles
       override val minSdk = Build.VERSION_CODES.R                  // if it needs newer Android
   }
   ```
   Optionally override `status()`, `systemSettingsIntent()`, or `hasSettings` and
   `SettingsContent()` for options on its card. Use `prefs(context)` for its own storage.
3. **Add any components.** For an on/off tile, extend `ToggleTileService` and implement
   `isOn()`, `setOn()` and `watchedUris`; it already handles refresh, the unlock prompt and
   missing setup. For anything that isn't a tile (a receiver, a share target, an activity),
   override `components` so the component switches on and off with the tool.
4. **Declare components in `AndroidManifest.xml`** under a `<!-- ===== Feature: ... ===== -->`
   comment. Add any permissions the tool needs, each with a comment naming the tool.
5. **Register it** in `FeatureRegistry.all`.
6. If it needs one-time setup that other tools might share (another permission, Shizuku,
   accessibility access), add a `Requirement` in `core/requirements/`.

## Notes

- **Wireless debugging needs Wi-Fi.** The tile refuses to turn on without it. The first
  time on a new network, Android asks whether to allow debugging on that network. Turning
  it on also shows Developer options, because the setting lives there.
- **The port** comes from the `service.adb.tls.port` system property. Some phones don't let
  apps read it; the tile then shows only the IP.
- **Compose is pinned** to BOM `2026.09.00`. Newer versions need `compileSdk` 37.1; install
  that platform in the SDK Manager before upgrading.

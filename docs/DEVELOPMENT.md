# Developing Moddeck

## Build

Needs the Android SDK with platform 37 and JDK 17 or newer.

```shell
./gradlew assembleRelease        # minified release APK (about 30 MB)
./gradlew assembleDebug          # debuggable build
./gradlew testDebugUnitTest      # unit tests
```

```shell
adb install -r app/build/outputs/apk/release/app-release.apk
```

The application ID and the Kotlin namespace are both `dev.moddeck`. Don't change the
application ID: Android treats a new one as a different app, so existing installs couldn't
update. Renaming a component class (a service, tile or activity) changes its system name too:
Android forgets which of its accessibility services were on and drops its tiles from Quick
Settings, so avoid it once shipped. `ModdeckApplication` moves the accessibility services over
from the old `dev.toolkit` names when it can.

Compose is pinned to BOM `2026.09.00`. Newer versions need `compileSdk` 37.1; install that
platform in the SDK Manager before upgrading.

## Signing and releases

Release builds are signed with the key in `signing/` at the repo root (`moddeck-release.jks`
and `keystore.properties` with its passwords). Git ignores that folder on purpose: anyone
with the key could sign an "update" that installs over Moddeck on everyone's phones. Keep a
backup off this PC. Android only installs an update signed with the same key, so if the key
is lost, everyone has to uninstall (losing their settings and the permission grant) to get
the next version. Without the folder, as in a fresh clone, release builds fall back to the
debug key.

To publish a release:

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Build with `./gradlew clean testDebugUnitTest assembleRelease`.
3. Check the signer's SHA-256 matches
   `11:FD:6E:FA:47:42:89:F9:D3:D6:8A:B7:2F:B6:04:05:AD:F8:22:B4:43:76:AE:CF:8C:78:C7:C0:71:CE:4E:27`:
   `apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk`.
4. Commit, tag `vX.Y.Z`, push the tag, and attach the APK to a GitHub release as
   `Moddeck-X.Y.Z.apk`.

Never put real chats, contact names or other personal data in the repo, including README
examples, comments, test data and screenshots. The repo is public.

## Project structure

```
app/src/main/kotlin/dev/moddeck/
├── FeatureRegistry.kt         ← the list of all tools (add yours here)
├── ModdeckApplication.kt
├── core/                      ← shared by every tool; no tool-specific code
│   ├── Feature.kt             ← what a tool is
│   ├── Requirement.kt         ← a one-time setup step (e.g. a permission)
│   ├── FeatureState.kt        ← on/off per tool; enables/disables its components
│   ├── adb/                   ← grants WRITE_SECURE_SETTINGS over the phone's own ADB
│   ├── requirements/          ← reusable requirements (permission, accessibility service)
│   ├── system/                ← helpers: Settings.Global, Wi-Fi IP, system props
│   ├── tile/                  ← ToggleTileService base, long-press handler
│   └── ui/                    ← shared Compose pieces
├── features/                  ← one package per tool
│   ├── developeroptions/
│   ├── edgepanel/
│   ├── matiks/
│   ├── privatedns/
│   ├── whatsapp/
│   └── wirelessdebugging/
└── ui/                        ← Tools, Quick access and Settings screens, theme
```

The Tools screen is generated from `FeatureRegistry`. Each tool gets a page with an on/off
switch, live status and its own options. Setup steps from all enabled tools are collected
and shown together. UI work follows [DESIGN.md](../DESIGN.md).

Ground rules:

- **Each permission belongs to a feature**, with a comment in `AndroidManifest.xml` saying
  which one.
- **No network** except where the user opts in (model download, Gemini).
- **No backups or device transfers** of app data (`res/xml/data_extraction_rules.xml`).
- **Switching a tool off removes its components**, so its tile disappears from the tile
  picker as well.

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
   `SettingsContent()` for options on its page. Use `prefs(context)` for its own storage.
3. **Add any components.** For an on/off tile, extend `ToggleTileService` and implement
   `isOn()`, `setOn()` and `watchedUris`; it already handles refresh, the unlock prompt and
   missing setup. For anything that isn't a tile (a receiver, a share target, an activity),
   override `components` so the component switches on and off with the tool.
4. **Declare components in `AndroidManifest.xml`** under a `<!-- ===== Feature: ... ===== -->`
   comment. Add any permissions the tool needs, each with a comment naming the tool.
5. **Register it** in `FeatureRegistry.all`.
6. If it needs one-time setup that other tools might share, add a `Requirement` in
   `core/requirements/`.

## Permission grant over the phone's own ADB

`core/adb` finds the pairing and connect ports over mDNS (only services at this phone's own
addresses), pairs using the code typed into a notification, connects to `127.0.0.1`, runs
`pm grant` and checks the result. The ADB key exists only in memory for that attempt. It
uses [libadb-android](https://github.com/MuntashirAkon/libadb-android) (dual
GPL-3.0-or-later / Apache-2.0, used under Apache-2.0), its Spake2 library (LGPL-3.0, shipped
as its own unmodified native library), BouncyCastle (MIT) and Conscrypt (Apache-2.0) for the
TLS 1.3 that pairing needs.

## Matiks solver

Matiks draws its boards as images, so each puzzle reads its board from a screenshot. The
screen structure is only used to tell which puzzle is open (its title) and where the board
is. To add a puzzle, implement `MatiksPuzzle` under `features/matiks/puzzles/<name>/` and list
it in `MatiksPuzzles.all`. Put a board screenshot in `app/src/test/resources/matiks/` and
test the reader against it. The panel's **Dump** button saves the screen structure and a
screenshot to `/sdcard/Android/data/dev.moddeck/files/matiks/` for studying a new puzzle.

Wend reads its letters from the screen text rather than pixels, and checks words against a
bundled English word list (`app/src/main/assets/wend/words.txt`, built from
[SCOWL](http://wordlist.aspell.net/) by `tools/build_wend_words.py`; licence in
`SCOWL-LICENSE.txt` next to it). The solver only accepts a set of words that uses every tile,
and if several do, it picks the one with the most common words.

## WhatsApp summaries

WhatsApp has no API, so the reader works from the chat screen. It takes the first message on
screen, scrolls forward and reads again until it reaches the bottom, merging the overlapping
screens. It taps **Read more** on long messages, and for a reply whose quote is cut short and
whose original wasn't read, it taps the quote, reads the original and scrolls back.

Each row's view id says what it is (`conversation_row_text`, `conversation_row_image`…).
Inside a row, `name_in_group_tv` is the sender, `message_text` the text, `date` the time,
and a `status` tick marks your own messages. A reply holds the quoted message: `quoted_title`
is its sender and `quoted_text` its text. The first message of a day carries the day in
`conversation_row_date_divider`, and `date_divider_header` floats the top message's day.

The pill, card and dialogs take their colours from the chat theme: the service screenshots
the chat when it opens and reads the colours of the toolbar, a bubble from each side and the
mic button. Only the colours are kept.

The model gets one numbered line per message, with day lines and replies linked to the
message they answer (the names and messages here are made up):

```
[Today]
1. 1:28 pm Kabir: 2 tickets for the 7 pm show back row please
2. 1:49 pm Neha (reply to 1): Yes
3. 1:52 pm Arjun (reply to Priya: "Lab practical moved to Monday"): what time?
```

then any instructions for the chat, then the master prompt or the question. Chats longer
than the 8k-token context are done in parts.

The on-device model is [Gemma 4 E2B](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm)
via [LiteRT-LM](https://github.com/google-ai-edge/LiteRT-LM), downloaded with Android's
DownloadManager (`ModelDownload.kt`). It loads on first use (about 10 s on a Galaxy A16), is
freed after 3 idle minutes and needs about 1.7 GB of memory while loaded. The time left is
estimated from the phone's own past runs. LiteRT-LM's dependencies ask for foreground-service,
wake-lock and boot permissions to download models through Play; the manifest removes those,
along with the Play components.

With Gemini, **Check key** lists the models the key can use and picks the newest Pro one.
Gemini gets the whole chat in one request, and Moddeck falls back to other models when one
is used up for the day.

In debug builds, `adb shell setprop debug.moddeck.whatsapp_dump N` (a new N each time) saves
the screen structure to `/sdcard/Android/data/dev.moddeck/files/whatsapp/`.

## Notes

- **Wireless debugging needs Wi-Fi.** The tile refuses to turn on without it. Turning it on
  also shows Developer options, because the setting lives there.
- **The port** comes from the `service.adb.tls.port` system property. Some phones don't let
  apps read it; the tile then shows only the IP.

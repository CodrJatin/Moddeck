# Toolkit

A personal Android app that holds small tools: things you need on your phone but don't
want to trust to a third-party app, and that are too small to be apps of their own.

Current tools:

| Tool | What it does |
|---|---|
| **Developer options** | Quick Settings tile to show or hide Developer options. Optionally also turns off USB and wireless debugging (some banking apps check those too). |
| **Wireless debugging** | Quick Settings tile to turn ADB over Wi-Fi on and off. While it's on, the tile shows the phone's address (`ip:port`). |
| **Private DNS** | Quick Settings tile and edge panel switch for Private DNS, showing which server is in use. Pick from five free servers (AdGuard, Mullvad, Quad9, AdGuard Family, Cloudflare) or add your own DNS-over-TLS hostname, such as a NextDNS one. Tapping the tile steps through the starred servers (AdGuard and Cloudflare by default) and then turns Private DNS off. In the edge panel, tapping the name moves to the next starred server and the switch turns it on and off. |
| **Matiks solver** | Accessibility service limited to the Matiks app. Recognises a puzzle, screenshots its board, solves it and draws the answer as an overlay. Supports: Pipes, Tango, Wend, Flow, Queens, Sudoku, Zip, Patches, Flip (any grid size). |
| **WhatsApp summaries** | Accessibility service limited to WhatsApp. In a chat, scroll to where you want to start and tap the **Summarize** pill: everything from there to the newest message is read, then summarised or questioned by a model that runs on the phone, with the pill showing progress and time left. The master prompt and per-chat instructions are editable. Messages are not stored. |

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

### WhatsApp summaries

WhatsApp has no API, so the reader works from the chat screen. Scroll the chat to where
reading should start and tap the **Summarize** pill just below the chat's header: the reader
takes the first message on screen, scrolls the list forward and reads again until it reaches
the bottom, merging the overlapping screens. A card then says what was read ("36 messages
from 5 people") and offers **Summarize**, **⋮** (summarise just this once with another mode:
Gemini at full, light or no reasoning, or the phone's model) and **Ask** (a question about
the messages). After an answer, **⋮** takes the place of Redo. The header has icons for the
chat's instructions and **Clear**, which drops what was read so another part of the chat can
be summed up, and the arrow in the corner minimizes the card. While the model works the pill
shows the stage and the time left, so the card can be minimized and WhatsApp used meanwhile;
tap the pill to bring the card back. The card stays with its chat and steps aside elsewhere.

The pill, card, dialogs and messages take their colours from the chat theme set in WhatsApp:
the service takes a screenshot when a chat opens and reads the colours of the toolbar, a
bubble from each side and the mic button. Only the colours are kept.

Each row's view id says what it is (`conversation_row_text`, `conversation_row_image`…).
Inside a row, `name_in_group_tv` is the sender, `message_text` the text, `date` the time,
and a `status` tick marks your own messages. A reply holds the quoted message: `quoted_title`
is its sender and `quoted_text` its text. The first message of a day carries the day in
`conversation_row_date_divider`, and `date_divider_header` floats the top message's day.
The reader taps **Read more** on long messages to get their whole text, and for a reply whose
quote is cut short and whose original wasn't read, it taps the quote, reads the original and
scrolls back down (WhatsApp's down arrow goes to the newest message, not back to the reply).

The model gets one numbered line per message, with day lines and replies linked to the
message they answer:

```
[Today]
1. 1:28 pm Kabir EE: 2 tickets for the 7 pm show back row please
2. 1:49 pm Neha EE (reply to 1): Yes
3. 1:52 pm Arjun (reply to Priya: "Lab practical moved to Monday"): what time?
```

then any instructions for the chat, then the master prompt or the question. The master prompt
is editable in the WhatsApp section, a chat's instructions from the card. Chats longer than
the 8k-token context are done in parts.

The model is [Gemma 4 E2B](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm),
run on the phone through [LiteRT-LM](https://github.com/google-ai-edge/LiteRT-LM). You download
`gemma-4-E2B-it.litertlm` (2.6 GB, Apache 2.0) with the browser and pick it with **Choose model file** in the WhatsApp section; the app copies it into
its own folder and deletes older models. The model loads on first use (about 10 s on a Galaxy
A16), is freed after 3 idle minutes and needs about 1.7 GB of memory while loaded. Writing
runs at about 18 characters a second on the A16; the time left is estimated from the phone's
own past runs (load time, reading and writing speed, and how long answers turn out).
LiteRT-LM's dependencies ask for foreground-service, wake-lock and boot permissions to
download models through Play; the manifest removes those, along with the Play components.

Instead of the phone's model, the WhatsApp section can use **Gemini** through the Gemini API,
with your own key from [AI Studio](https://aistudio.google.com/apikey). **Check key** lists the
models the key can use and picks the newest Pro one; you can choose another. Gemini gets the
whole chat in one request (no parts) and writes much better summaries, much faster, but the
messages read are sent to Google. On the free tier Google may use them to improve its models.

In debug builds, `adb shell setprop debug.toolkit.whatsapp_dump N` (a new N each time) saves the screen structure to
`/sdcard/Android/data/dev.toolkit/files/whatsapp/`.

Ground rules the app keeps:

- **Nothing leaves the phone unless you ask.** The only network use is WhatsApp summaries with
  Gemini, which is off until you choose it and add a key.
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

The release build is minified (about 30 MB, most of it the on-device model's runtime and the pairing library). Use
`assembleDebug` for a debuggable build.

### Signing and updates

Release builds are signed with the key in `signing/` at the repo root (`moddeck-release.jks`
and `keystore.properties` with its passwords). Git ignores that folder on purpose: the repo
is public, and anyone with the key could sign an "update" that installs over Moddeck on
everyone's phones. Keep a backup of the folder somewhere safe, off this PC. Android only
installs an update signed with the same key as the installed app, so if the key is lost,
everyone has to uninstall (losing their settings and the permission grant) to get the next
version. Without the folder (a fresh clone), release builds fall back to the debug key.

For each release, raise `versionCode` (and `versionName`) in `app/build.gradle.kts`. Installing
the new APK over the old one keeps the app's settings and the `WRITE_SECURE_SETTINGS` grant.
The app doesn't update itself.

### One-time permission grant

Developer options, Wireless debugging, Private DNS and the edge panel change system settings,
which needs `WRITE_SECURE_SETTINGS`. Android only lets you grant it over ADB. You grant it
once; it stays through reboots and app updates, and uninstalling the app removes it.

**On the phone, no computer (Android 11+).** Open a tool that needs the permission and tap
**Set up on this phone**. Moddeck pairs with the phone's own Wireless debugging and runs the
grant over a local ADB connection:

1. Connect to Wi-Fi (Wireless debugging needs it; Moddeck sends nothing to the internet)
   and allow Moddeck's notification.
2. In Developer options, turn on **Wireless debugging**, tap it, then **Pair device with
   pairing code**. Keep that dialog open.
3. Pull down the notifications, tap **Enter code** on Moddeck's notification and type the
   6-digit code.

Moddeck finds the pairing and connect ports over mDNS (only services at this phone's own
addresses), pairs, connects to `127.0.0.1`, runs `pm grant` and checks the result. The ADB key
it uses exists only in memory for that attempt and is destroyed afterwards. If Wireless
debugging was off when you started, Moddeck turns it off again. The phone keeps "Moddeck" in
its list of paired devices; you can forget it there.

**From a computer.** Still offered under **Use a computer instead**:

```powershell
adb shell pm grant dev.toolkit android.permission.WRITE_SECURE_SETTINGS
```

On Xiaomi, Redmi and POCO phones, first turn on **USB debugging (Security settings)** in
Developer options, or the grant fails (either way).

The on-phone grant uses [libadb-android](https://github.com/MuntashirAkon/libadb-android)
(used under Apache-2.0; it is dual GPL-3.0-or-later / Apache-2.0), its Spake2 library
(LGPL-3.0, shipped as its own unmodified native library), BouncyCastle (MIT) and
[Conscrypt](https://github.com/google/conscrypt) (Apache-2.0) for the TLS 1.3 that pairing
needs.

### Adding the tiles

On Android 13 and newer, open Toolkit and tap **Add tile** on a tool's card. On older
versions, edit the Quick Settings panel and drag the tiles in. Long-pressing a tile opens
the related system screen (Developer options, or Connections for Private DNS).

## How it's built

```
app/src/main/kotlin/dev/toolkit/
├── FeatureRegistry.kt         ← the list of all tools (add yours here)
├── ToolkitApp.kt
├── core/                      ← shared by every tool; no tool-specific code
│   ├── Feature.kt             ← what a tool is
│   ├── Requirement.kt         ← a one-time setup step (e.g. a permission)
│   ├── FeatureState.kt        ← on/off per tool; enables/disables its components
│   ├── adb/                   ← grants WRITE_SECURE_SETTINGS over the phone's own ADB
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

<div align="center">

# Moddeck

**Small, trustworthy power tools for your Android phone.**

Quick Settings tiles and an edge panel for the system switches Android hides away, plus a
puzzle solver and private WhatsApp summaries. It's open source, has no trackers, and collects
nothing.

[![Latest release](https://img.shields.io/github/v/release/CodrJatin/Moddeck?label=download&color=4f7cff)](https://github.com/CodrJatin/Moddeck/releases/latest)
![arm64](https://img.shields.io/badge/arch-arm64-lightgrey)
[![MIT License](https://img.shields.io/badge/license-MIT-blue)](LICENSE)

<img src="docs/screenshots/tools.png" width="250" alt="The Tools screen with every tool switched on and set up">&nbsp;&nbsp;
<img src="docs/screenshots/private-dns.png" width="250" alt="The Private DNS page with its list of servers">&nbsp;&nbsp;
<img src="docs/screenshots/quick-access.png" width="250" alt="Quick access with the edge panel and Quick Settings tiles">

</div>

---

## Features

### System switches

| Tool | What it does |
|---|---|
| **Developer options** | Show or hide Developer options from a Quick Settings tile. Hiding can also turn off USB and wireless debugging, for banking and other apps that refuse to run while they're on. |
| **Wireless debugging** | Turn ADB over Wi-Fi on and off from a tile. While it's on, the tile shows the phone's address (`ip:port`), ready to connect. |
| **Private DNS** | Switch Private DNS servers from a tile or the edge panel. Choose from AdGuard, AdGuard Family, Mullvad, Quad9 and Cloudflare, or add any DNS-over-TLS hostname (NextDNS, for example). Star your favourites; the tile steps through them and then off. |
| **Edge panel** | A handle on the edge of the screen that slides out a tray of switches over any app. Change its style, size, position, colour and contents in the panel studio. |

### Screen helpers

| Tool | What it does |
|---|---|
| **Matiks solver** | Recognises the puzzle open in the Matiks app, solves it and draws the answer on top. Supports Pipes, Tango, Wend, Flow, Queens, Sudoku, Zip, Patches and Flip, at any grid size. |
| **WhatsApp summaries** | In any chat, scroll to where you want to start and tap **Summarize**. Moddeck reads everything from there to the newest message, then summarises it or answers your questions about it. Summaries run privately on your phone with Google's Gemma model, or, if you choose, with Gemini using your own API key. |

## Privacy

Moddeck is built to be the kind of app you can trust with system access.

- **Nothing leaves your phone unless you ask.** There are no analytics, ads or crash reports.
  Only two things use the internet, and only when you choose them: downloading the
  on-device model, and Gemini summaries.
- **Minimal permissions.** Each permission belongs to one tool. When you switch a tool off,
  its parts are removed from the system.
- **Narrow accessibility access.** Each accessibility service is limited to the one app it
  works with (Matiks or WhatsApp). The edge panel can't read the screen at all.
- **No backups or device transfers** of app data, and messages are never stored.
- **Lock-screen safe.** Tiles ask you to unlock before they change anything.

## Requirements

- Android 11 or newer
- A 64-bit (arm64) phone, which covers almost every phone from the last several years
- Wi-Fi, for the one-time setup on the phone
- For on-device WhatsApp summaries: 2.6 GB free storage and about 2 GB of free memory

## Install

1. On your phone, open the [latest release](https://github.com/CodrJatin/Moddeck/releases/latest)
   and download **`Moddeck-x.y.z.apk`**.
2. Open the downloaded file. If Android asks, allow your browser or file manager to
   **install unknown apps**, then go back and tap **Install**.
3. If Google Play Protect shows a warning about an unrecognised app, tap **More details →
   Install anyway**. Moddeck isn't distributed through the Play Store, so Play Protect
   doesn't know it.
4. If Play Protect says **App blocked to protect your device** with no way to install, see
   [Troubleshooting](#troubleshooting).

> **Verify your download (optional).** Every release is signed with the same key. Its
> SHA-256 certificate fingerprint is
> `11:FD:6E:FA:47:42:89:F9:D3:D6:8A:B7:2F:B6:04:05:AD:F8:22:B4:43:76:AE:CF:8C:78:C7:C0:71:CE:4E:27`.
> You can check it with `apksigner verify --print-certs Moddeck-x.y.z.apk`.

## Setup

Open Moddeck. The **Tools** screen lists every tool, and any that still need a step are
marked. Tap **Fix** on the banner to go through them in order.

### 1. Allow Moddeck to change system settings (one time)

Developer options, Wireless debugging, Private DNS and the edge panel change system settings.
Android only grants that permission (`WRITE_SECURE_SETTINGS`) through ADB. You do it once,
and it survives reboots and updates.

Do this step first: with the permission granted, Moddeck can also turn on its own
accessibility services, which avoids Android's "restricted setting" block for apps installed
outside the Play Store.

**On the phone (recommended, no computer needed):**

1. Connect to Wi-Fi.
2. Turn on Developer options: **Settings → About phone**, then tap **Build number** seven
   times.
3. In Moddeck, open any tool that needs the permission and tap **Set up on this phone**.
   Allow notifications when asked.
4. In **Developer options**, turn on **Wireless debugging**, tap it, then choose **Pair
   device with pairing code**. Keep that dialog open.
5. Pull down the notification shade, tap **Enter code** on Moddeck's notification and type
   the 6-digit code.

Moddeck pairs with your phone's own Wireless debugging over `127.0.0.1`, grants the
permission and checks it worked. Nothing is sent over the internet. The key it pairs with
exists only in memory and is thrown away afterwards. If Wireless debugging was off before,
Moddeck turns it off again. You can remove "Moddeck" from the list of paired devices
afterwards if you like.

**From a computer:** tap **Use a computer instead**, turn on USB debugging, connect the
phone, and run:

```shell
adb shell pm grant dev.moddeck android.permission.WRITE_SECURE_SETTINGS
```

> **Xiaomi, Redmi and POCO:** first turn on **USB debugging (Security settings)** in
> Developer options, or the grant fails with either method.

### 2. Turn on the tools you want

Open a tool and follow its setup card. Tools that use an accessibility service (Matiks
solver, WhatsApp summaries, Edge panel) have a **Turn on** button once step 1 is done.

### 3. Add the tiles and the edge panel

- **Quick Settings tiles:** go to **Quick access** and tap **Add tile** (Android 13 and
  newer). On older versions, edit the Quick Settings panel (the pencil icon) and drag the
  Moddeck tiles in. Long-press a tile to open its system settings.
- **Edge panel:** turn it on in **Quick access**, then tap **Customize panel** to choose the
  tray style, which switches it shows, and where the handle sits.

### 4. Set up WhatsApp summaries (optional)

Pick what writes the summaries on the **WhatsApp summaries** page:

| | On this phone (Gemma) | Gemini |
|---|---|---|
| **Privacy** | Chats never leave the phone | The chat being summed up is sent to Google |
| **Setup** | Download the model (2.6 GB, one time) | Paste a free API key from [Google AI Studio](https://aistudio.google.com/apikey) |
| **Speed and quality** | Slower, simpler summaries | Much faster and better |
| **Offline** | Yes | No |

The model downloads in the background, over Wi-Fi only if you choose, and Android shows its
progress in a notification. If you already have `gemma-4-E2B-it.litertlm`, choose **Use a
file I have**. On Gemini's free tier, Google may use the messages sent to improve its
models.

To use it, open a WhatsApp chat, scroll to the first message you want included and tap the
**Summarize** pill under the chat header. You can minimise the card and keep using WhatsApp
while it works. Per-chat instructions and the master prompt are both editable.

## Updating

Download the new APK from [Releases](https://github.com/CodrJatin/Moddeck/releases) and
install it over the current version. Your settings, downloaded model and system-settings
permission are kept. Moddeck doesn't check for updates by itself; to get notified, choose
**Watch → Custom → Releases** on this repository.

Uninstalling Moddeck removes the permission, so you'd repeat step 1 after reinstalling.

## Troubleshooting

<details>
<summary><b>"App blocked to protect your device" when installing</b></summary>

In some countries, including India, Google Play Protect blocks apps installed from a browser
or file manager if they use accessibility services, which three Moddeck tools need. The
dialog only offers **OK**, and may name the app by its code name (`dev.moddeck.ModdeckApplication`, or
`dev.toolkit.ToolkitApp` in 1.0.1 and older) instead of Moddeck.
Either:

- **Pause Play Protect for the install.** In the Play Store, tap your profile picture →
  **Play Protect** → ⚙ and turn off **Scan apps with Play Protect**. Install the APK, then
  turn scanning back on.
- **Install from a computer** with ADB, which Play Protect doesn't block:
  `adb install Moddeck-x.y.z.apk`
</details>

<details>
<summary><b>Google Pay or a banking app won't let you pay</b></summary>

Google Pay and many banking and UPI apps block payments while an app installed outside the
Play Store has an accessibility service on. Before paying, turn off **Accessibility
permission** at the top of the Tools tab, from its Quick Settings tile or from the top of the
edge panel. It turns off every Moddeck service; turn it back on when you're done. If the app
still refuses, close it fully and reopen it.

Turning it back on is one tap if Moddeck can change system settings (step 1 of Setup).
Otherwise it opens Accessibility settings, where you switch the services on yourself.
</details>

<details>
<summary><b>"Restricted setting" when turning on an accessibility service</b></summary>

Android blocks accessibility access for apps installed outside the Play Store. Either finish
step 1 first, so Moddeck can turn the service on itself, or open **Settings → Apps →
Moddeck**, tap **⋮** and choose **Allow restricted settings**.
</details>

<details>
<summary><b>Pairing fails or the notification never appears</b></summary>

- Check you're on Wi-Fi and that notifications are allowed for Moddeck.
- Keep the **Pair device with pairing code** dialog open while you type the code.
- On Xiaomi, Redmi and POCO, turn on **USB debugging (Security settings)**.
- If it still fails, use the computer method.
</details>

<details>
<summary><b>The Wireless debugging tile won't turn on</b></summary>

Wireless debugging needs Wi-Fi. The first time on a new network, Android asks whether to
allow debugging on it. Some phones don't let apps read the debugging port, so the tile shows
only the IP address.
</details>

<details>
<summary><b>On-device summaries are slow or stop</b></summary>

The model takes about 10 seconds to load the first time and needs about 1.7 GB of memory.
Close heavy apps and try again, or switch to Gemini.
</details>

## Building from source

See [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) for building, the project structure, and how
to add a new tool.

## Acknowledgements

- [LiteRT-LM](https://github.com/google-ai-edge/LiteRT-LM) and
  [Gemma 4 E2B](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm) (Apache 2.0)
  for on-device summaries
- [libadb-android](https://github.com/MuntashirAkon/libadb-android) (used under Apache 2.0),
  its Spake2 library (LGPL-3.0, shipped as an unmodified native library),
  [Conscrypt](https://github.com/google/conscrypt) (Apache 2.0) and BouncyCastle (MIT) for
  on-phone pairing
- [SCOWL](http://wordlist.aspell.net/) for the Wend solver's word list

## License

Moddeck is released under the [MIT License](LICENSE). The libraries above keep their own
licences.

# Moddeck design

How Moddeck looks, moves and reads. Every new feature follows this file; if a feature needs
something this file doesn't cover, add the rule here in the same change.

The reference mock is the "Moddeck redesign mock" canvas. Where the mock and this file
disagree, this file wins.

## Principles

1. **Quiet by default, colour means something.** Screens are greyscale. Colour appears only
   where it carries information: which tool this is, what's selected, what needs fixing.
2. **State at a glance.** Every tool shows whether it's on and what it's doing (an address,
   a server, "Needs 1 step") without opening it.
3. **One obvious action per screen.** At most one primary button. Everything else is
   secondary, quiet or a row.
4. **Trust is visible.** Say plainly what a permission is for and what leaves the phone,
   next to the control that causes it.
5. **Built to grow.** Lists, the edge panel and the tile list must still look right with
   20 tools. No layout may depend on there being exactly N features.
6. **Motion explains, never decorates.** Things you touch spring; things that appear fade
   and rise. Everything obeys the user's Motion setting.

## Colour

Dark is the reference theme; light maps one to one. Never hard-code a hex in a composable:
use the theme tokens.

| Token | Dark | Light | Use |
|---|---|---|---|
| `ground` | `#0B0D10` | `#F6F7F9` | Screen background |
| `surface` | `#12151A` | `#FFFFFF` | Cards, grouped lists, inputs on ground |
| `raised` | `#1A1E24` | `#EEF0F3` | Icon tiles, chips, selected segment |
| `line` | `#1F242B` | `#E1E4E8` | Card borders |
| `divider` | `#1C2026` | `#ECEEF1` | Between rows inside a card |
| `control` | `#2A3038` | `#D5D9DF` | Off switch track, outlines of secondary buttons |
| `text` | `#ECEEF1` | `#15181C` | Titles, primary text |
| `textBody` | `#B9C0C8` | `#3E444C` | Descriptions |
| `textMuted` | `#8A939E` | `#5D6570` | Status lines, captions, section labels |
| `textOff` | `#6F7883` | `#8A9099` | Disabled only, never for text someone must read |
| `accent` | `#3D6BF2` | `#2F5BDB` | See accent budget |
| `accentText` | `#8AA6FF` | `#2F5BDB` | Links and text buttons |
| `accentTint` | accent 16% | accent 12% | Selected row or option background |
| `warning` | `#F2B84B` | `#B7791F` | Needs setup |
| `success` | `#5CD68A` | `#1E8A4C` | All clear: only the Tools all-clear card |
| `error` | `#FF6B6B` (text `#FF8A8A`) | `#D23B3B` | Failed, unsupported |

### Accent budget

The accent is **cobalt**. It marks *where you are and what you chose*, and nothing else:

- active bottom-bar item, selected radio or option card, focused input ring;
- slider fill and progress bars (downloads, setup steps);
- text buttons and links.

It is **not** used for switches, primary buttons, icons, titles or backgrounds. A screen
should show the accent in at most two or three places at once. If a design needs more, it is
using the accent as decoration.

### Monochrome controls

- **Switch:** on = `text` track with a `ground` knob; off = `control` track with a
  `textMuted` knob. The same switch everywhere, including on a tool's own page.
- **Primary button:** `text` background, `ground` label. One per screen.
- **Segmented control:** selected segment is `control` with `text` label.

### Tool hues

Each feature has one hue, declared on the `Feature` (e.g. `override val hue = ToolHue.Violet`).
The hue is the tool's **identity, never its interaction**:

- On the Tools list and in Quick access: the icon glyph, and a 12% wash of the hue over the
  `raised` tile, only while the tool is on (both fade on change). The status line stays
  `textMuted`. Off = `textMuted` glyph on a plain `raised` tile.
- On the tool's own page: the hero icon (glyph on a 14% tint of the hue). Nowhere else on
  the page: its controls use the monochrome controls and the accent like any other screen.
- Never in the edge panel, never on text, never on switches or buttons.

| Hue | Dark | Taken by |
|---|---|---|
| Lime | `#A8D86A` | Developer options |
| Cyan | `#4CC9E6` | Wireless debugging |
| Violet | `#A68CFF` | Private DNS |
| Pink | `#FF7EB8` | Matiks solver |
| Coral | `#FF9966` | WhatsApp summaries |
| Teal | `#4FD1B0` | Edge panel (its icon in Quick access) |
| Sand | `#D9B88C` | free |
| Orchid | `#D58CFF` | Accessibility permission (edge panel row, in the studio) |

New tools take the next free hue. All hues sit at the same lightness so none shouts.
Hues stay clear of cobalt (accent), amber (warning), green (success) and red (error): don't add one that
could be mistaken for those. Light theme uses each hue darkened to pass 3:1 on `raised`.

### Edge panel and overlays

Anything drawn over other apps is **black and white only**, whatever the app theme, so it
sits calmly over any wallpaper or app:

| Panel token | Value |
|---|---|
| tray | `#050506`, 1 dp border `#24262B`, or frosted (`#050506` at 72%, white 12% border, and the screen behind blurred 24 dp on Android 12+) |
| on | glyph `#F5F5F5`, switch track `#F5F5F5`, knob `#050506` |
| off | glyph `#6B6E73`, track `#2B2D31`, knob `#8C9096` |
| text / muted | `#F5F5F5` / `#8C9096` |
| handle | white, grey or black (black gets a 1 dp white outline), opacity set by the user |

No tool hues, no accent. Toasts from the panel are the same white-on-black pill.

The handle can't hide for full-screen apps: accessibility overlays sit above the status bar,
so Android never tells them whether it's showing, and finding out another way would mean
reading other apps' windows. Don't offer that option. To hide the handle (while the tray is
open), make it transparent and untouchable; never set its window `GONE`.

## Type

Fonts: **Geist** (400, 500, 600) for everything, **Geist Mono** (400, 500) for machine values:
IP addresses, hostnames, sizes, percentages, counts. Until the font files are bundled in
`res/font`, `BodyFont` and `MonoFont` in `ui/theme/Theme.kt` fall back to the system sans and
mono; swap them there only.

| Style | Size / line | Weight | Tracking |
|---|---|---|---|
| Display (page title) | 30 / 36 | 600 | −3% |
| Title (tab title) | 26 / 32 | 600 | −3% |
| Heading (row title) | 15.5 / 22 | 600 | −1% |
| Body | 14.5 / 22 | 400 | 0 |
| Caption (status line) | 12.5 / 18 | 400 | 0 |
| Label (section header) | 12 / 16, uppercase | 600 | +9% |
| Mono | 12.5 / 18 | 400 | 0 |

The wordmark is lowercase `moddeck`, Geist 600, −5% tracking. In sentences it's "Moddeck".

## Space, shape, elevation

- 4 dp grid. Screen margin 20 dp. Gap between sections 28 dp; label to its card 10 dp.
- Radii: screen-level cards 22–24 dp, inputs and small cards 14–16 dp, icon tiles 13 dp,
  buttons and pills fully round.
- Cards are `surface` with a 1 dp `line` border. No shadows inside the app; shadows only on
  things that float (sheets, edge panel, overlays).
- Touch targets ≥ 44 dp, switches 48 × 28 dp.

## Icons

- 24 dp grid, 1.8 dp stroke, round caps and joins, no fills (stars and checks excepted).
- One vector drawable per feature, used by the Tools list, its page, its Quick Settings
  tile and the edge panel. Don't draw a second version.
- Feature icons sit on a 42 dp `raised` tile (13 dp radius).

## Navigation and layout

Three tabs in a bottom bar docked to the screen edge: **Tools**, **Quick access**,
**Settings**. No floating or pill-shaped bars.

- The bar is `#0E1014` (light: `#FFFFFF`) with a 1 dp `line` border on top, full width,
  above the system gesture area. No blur, no shadow; content ends above it.
- Every tab shows its icon and its label, all the time, in equal-width slots.
- Active tab: icon in `accentText` on a 60 × 32 dp `accentTint` pill, label in `text` 600.
  Inactive: icon and label in `textMuted`. The pill slides between tabs on a spring.
- A fourth tab is allowed only if it's a top-level place used daily; otherwise it belongs
  inside one of the three.

- **Tools:** title row, a warning banner if any tool needs setup (the edge panel included;
  its *Fix* goes to Quick access) or else the all-clear card, the *Accessibility* card, then the tools that are on, grouped by category, then a
  *Turned off* group. Each section label shows its count in mono on the right. A row's switch is always **the thing the tool controls** (Developer
  options shown, Private DNS on), never whether the tool is on in Moddeck; tools without such
  a thing show their status and a chevron. Search appears only from 9 tools; it filters live
  and has an empty state.
- **Quick access:** everything for reaching tools without opening the app: the edge panel
  (on/off, preview, Customize → panel studio) and Quick Settings tiles (Add / Added). New
  quick surfaces (home-screen shortcuts, widgets) go here.
- **Accessibility permission** is one switch for all of Moddeck's accessibility services,
  because Google Pay and banking apps refuse to pay while they're on. It sits on the Tools tab
  under its own *Accessibility* label, between the banner and the tools (hidden while
  searching), with a hint saying why it exists, the line about Accessibility settings when
  Moddeck can't change system settings, and its tile's Add row. It's also a Quick Settings tile
  (belongs to no tool, so it's always there; needs an unlock only to turn on) and the top row of
  the edge panel. Turning it off from the panel removes the panel too, since the panel is one
  of the services. Its icon is the Moddeck cards with the accessibility figure. Tools whose
  service is off this way say "Paused", not "Needs 1 step". A new accessibility service is
  covered automatically as long as it calls `AccessibilityPause.attach`/`detach`.
- **Settings:** theme, motion, haptics, downloads and storage, privacy, about. No per-feature
  settings here; those live on the feature's page.

**A tool's page** always has the same parts, in this order: back + system-settings icon
button; hero (hue icon, title, one-sentence description); the live card (the switch for what
the tool controls with its live state, or "Status" and the status line); *Setup* steps if any
are missing; the tool's own settings; shortcuts to its tile and its edge-panel entry; and last,
under *Tool*, the **Use this tool** switch that takes the whole tool away (tile, edge panel
switch, service) or brings it back. Turning a tool on or off happens only there, so it's never
mistaken for the tool's own switch. A tool that's off shows only the hero and *Tool*. Opening a page uses a shared-element transition from the row's
icon tile to the hero icon.

## Code

The tokens and components live in code; use them rather than raw Material components:

- `ui/theme/Theme.kt`: `Moddeck.colors`, `Moddeck.type`, `ToolHue`, `AppSettings` (theme,
  motion, haptics).
- `ui/Common.kt`: `Group`, `ListRow`, `SwitchRow`, `ModSwitch`, `ModButton`, `Segmented`,
  `OptionCard`, `RadioRow`, `ModSlider`, `ProgressBar`, `Banner`, `EmptyState`, `Pill`,
  `IconTile`, `HeroIcon`, `fieldColors()`, plus `touchSpec()`, `fadeSpec()`, `crossFade()`,
  `riseIn()` and `rememberHaptics()`, which already follow the Motion and Haptics settings.
- Edge panel colours: `PanelInk` (one for the overlay's Views, one for the Compose preview).

## Components

| Component | Rules |
|---|---|
| Tool row | Left part (icon, title, status) opens the page. The trailing switch, when the tool has one (`Feature.switchKey`) and is set up, changes what the tool controls; otherwise a chevron. Status is `textMuted`, mono when it's a value. Warning status is `warning`. |
| Grouped list | One `surface` card per group, rows split by `divider`. Section label above. |
| Value / nav row | Title, value in `textMuted`, chevron. Opens a sheet or sub-page. |
| Option card | For 2–3 big choices (e.g. which model). Selected = accent border + `accentTint`. |
| Radio list | Accent ring and fill on the selected row; row background `accentTint`. |
| Segmented | 2–4 short options. Selected = `control`. |
| Slider | Accent fill, white thumb, value in mono on the right of its label. |
| Buttons | Primary (white), secondary (outline `control`), text (accentText), destructive (red outline). |
| Banner | Warning or error only. Icon, one line title, one line detail, one action. |
| All-clear card | Tools tab only, in the banner's place when nothing needs a step (hidden while searching). `surface` card under a `success` wash (12% → 3% top to bottom), `success` border at 32%, 22 dp radius. Green check in a 40 dp circle, "All set", and "Nothing needs fixing · N tools on". Below, up to 6 lit 36 dp icon tiles of the tools that are on, each opening its page; more fold into a "+N" pill. |
| Setup steps | Numbered, vertical line between steps, progress bar in accent, done = accent check. |
| Setup method | When a step can be done more than one way, the easiest is the primary button and the rest hide behind one text button ("Use a computer instead"). |
| Sub-steps | Inside an open setup step, instructions done elsewhere are a short numbered list: `textMuted` number, `body` text. One secondary button opens the right system screen; *Stop* is a text button. |
| Notification | Only to take input or show progress while the user is in another app (e.g. a pairing code typed over Settings). One channel per purpose, named for it ("Setup"). Title says what to do, text says where; inline reply for input; it turns into the result when done. Feature icon, monochrome. |
| Download | See below. |
| Toast | White pill with a black label, 2.4 s, one line. |
| Sheet | For choices with more than 4 options or a short form. Grabber, title, options. |
| Dialog | Only for confirming something hard to undo. Title asks the question. |
| Empty state | Icon in a `surface` tile, one line saying what's missing, one line saying what to do. |

### Downloads

Any file Moddeck fetches (the Gemma model first) uses one pattern:

1. **Before:** name, size in mono, where it comes from, and what it's for. A primary
   *Download* button and a secondary *Use a file I have*. A *Wi-Fi only* switch, on by default.
2. **During:** accent progress bar, percentage and `downloaded / total` in mono, speed and
   time left in `textMuted`, and *Cancel*. Downloads go through Android's DownloadManager:
   no extra permission, they continue with the system's progress notification when the app
   closes, wait for Wi-Fi when asked and resume after a dropped connection. It has no pause,
   so show why it's waiting ("Waiting for Wi-Fi") instead of a Pause button.
3. **After:** "Ready · 2.6 GB" and a *Delete* in Settings › Storage.
4. **Failed:** error banner with the reason ("Not enough space: needs 2.9 GB") and *Retry*.
   The file arrives under a temporary name and is renamed only when complete.

## Motion and haptics

| What | How |
|---|---|
| Switch knob, tray, tab indicator | Spring, damping 0.6, medium-low stiffness |
| Lists on first visit | Rise 12 dp + fade, 550 ms, 60 ms stagger |
| Edge panel opening | Scale 0.88 → 1 and slide 26 dp from the edge (spring); items follow 45 ms apart |
| Opening a tool | Shared element from row icon to hero, 400 ms |
| Back | Predictive back |
| Content swaps | Cross-fade 200 ms |

The Motion setting has three levels: **Full** (as above), **Calm** (150 ms fades only) and
**Off** (instant). Follow Android's "Remove animations" too.

Haptics: a light tick on every toggle, confirm when setup completes, reject on error.

## Writing

- Plain, short, sentence case. Say what happens: "Sleeps after 1 min", not "Timeout: 60000".
- Name things by what the user sees, not by the API ("Allow the chat reader", not "Enable
  AccessibilityService").
- Buttons are verbs: *Download*, *Add tile*, *Fix*. No "OK".
- Explain every permission and every network use in one sentence, next to its control.

## Accessibility

- Text contrast ≥ 4.5:1 (3:1 at 24 dp and up). `textOff` is for disabled controls only.
- State is never colour alone: switches move, warnings have an icon and a word.
- Every icon-only button has a content description. Switches announce the tool name.
- Everything works at 200% font size: rows grow, nothing truncates its title.

## Adding a feature

1. Pick the next free hue and draw one icon on the 24 dp grid.
2. Give it a one-sentence description and a live `status()` that fits on one line.
3. Build its page in the standard order. Settings use the shared components only.
4. If it has a quick action, give it an edge-panel entry (monochrome) and/or a tile, and they
   show up in Quick access automatically.
5. Explain each permission and any network use where the user turns it on.
6. Check it in dark, light, 200% font and Motion off.

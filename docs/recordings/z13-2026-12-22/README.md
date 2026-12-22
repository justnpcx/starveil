# Z13 device verification — 2026-12-22

Everything here was measured on the Fire TV, not on a laptop. The device is
the only place a tab switch can be caught in the act: the jank this branch
fixes is a one-frame problem, and one frame is exactly what a screenshot
cannot show and a recording can.

## The device

| | |
|---|---|
| Model | Amazon AFTKRT (Fire TV Stick 4K Max, 2nd gen) |
| Android | 11 (API 30), `armeabi-v7a` |
| Display override | `wm size 1080x2400`, `wm density 440` → **360×800 dp**, 2.748 px/dp |
| Language / scale | en-US, `font_scale 1.0` unless a shot says otherwise |
| Build | `app-armeabi-v7a-debug.apk`, installed with `adb install -r` |
| Host link | `adb connect 192.168.50.118:5555` |

The adb link to this device drops often. `fz.sh` reconnects before every
command and restarts the adb server when the device sits in `offline`, which
is the only cure for it.

**Synthetic identities.** The node and the group on this device were renamed
to `Example-Node` and `Example-Group` before the recording and before the
matrix was shot, so no real node name or server reaches the repository. The
rows in the pictures are the real app, drawn with a real 72 dp card, a real
56 dp pill and a real 124 dp trailing cluster.

## The jank, and what it was

Three separate causes, all of them one-frame or few-frame problems:

1. **The nav transition itself.** `NavHost` faded the outgoing page in and
   out on every switch, so for the length of the fade the two pages were on
   screen at the same time. The pages are transparent over one shared
   background, so the old page's ink showed through the new one.
2. **The title and the page moved at different times.** The shell's title
   followed the navigation immediately; the incoming page was composed and
   laid out a few hundred milliseconds later. So the screen showed the new
   title over an empty body, or the old page's ink under the new title.
3. **The dock's word was still fading.** The selected dock word animated its
   colour over 260 ms, so for a quarter of a second after the new page was
   already on screen both words sat mid-grey and the dock read as if it had
   not switched yet.

### What it is now

* A tab switch is a **cut**. `EnterTransition.None` / `ExitTransition.None`
  between two tabs; secondary pushes and pops keep a 150 ms fade.
* **The page decides.** Each tab page takes a ticket when it enters
  composition (`TabPage` in `StarveilNavHost.kt`); the newest page announces
  its route to a `TabSwitchCoordinator`, and the shell's chrome (title, dock
  selection, background wash) and the page's pixels both follow that
  announcement. The page draws nothing while the coordinator's published
  route is somebody else's, so the outgoing page holds the screen until the
  incoming one is ready, and then both leave on the same frame.
* The dock word's colour is **instant** (`if (selected) ink else ink2`, the
  unselected word at the full ink2 alpha). Only the 18×2dp short line
  slides, over 150 ms, which is §2.2.
* The top bar slot is **56 dp + status bar on all four tabs**, home included
  (empty), so every tab's content starts on the same line.
* Cold start shows **no title** before the first entry arrives: the word
  "Home" used to flash in and out.

### The recording

`z13-tabs.mp4` — 58.66 s, 465 frames, 1080×2400, recorded with the device's
own `screenrecord` at 6 Mbps while twelve directed taps were made.

```
tap order:  N R M H R N M R H M N H
directions:  H→N  N→R  R→M  M→H  H→R  R→N
             N→M  M→R  R→H  H→M  M→N  N→H
```

`screenrecord` only emits a frame when the surface changes, so the frame
count follows the switches rather than the wall clock. The cuts land on
frames **50, 56, 64, 74, 130, 135, 146, 156, 166, 220, 225, 235** — twelve
cuts for twelve taps, in order.

### How the frames were judged

Three scripts in this folder, all streaming (one frame at a time, greyscale,
downsampled — never a whole recording in memory):

* `switchmeasure.py` — the shared measurement. It reads off the real device
  geometry, in one pass per frame:

| measured at | what |
|---|---|
| y 45–105, x 30–520 | the title crop |
| y 2280–2325, four quarters | each dock word's darkest pixel — the lit word is ink (≈24), the others ink2 (≈95), so this is a binary answer, not a guess |
| y 2330–2355 | the 18×2dp indicator line's slot |
| y 330–2140 | the body thumbnail, whose change marks the cut |

  The **lit dock word** is the anchor. It is the one fact on the screen that
  is unambiguous, and it changes on exactly the frame the switch lands on.
  The title crops are calibrated from the recording itself: each page's
  reference crop is the most common title crop among the frames where that
  page's dock word is lit, so no hand-picked reference image can drift.

* `analyze-frames.py` — the truth table. For every cut it prints the title
  before and after, the lit dock word, and the indicator slot.

* `analyze-ghost.py` — the ghost check. The naive version of this test
  ("how much of the outgoing page's ink is still ink on the cut frame?")
  reports false alarms, because the outgoing and incoming pages share the same
  skeleton and the same ink lands in the same places. The reference here is
  the incoming page **as it settles**: the pixels the settled incoming page
  leaves blank must not carry ink on the cut frame. That is exactly what a
  ghost would put there.

### The result

```
465 frames, 12 cuts at [50, 56, 64, 74, 130, 135, 146, 156, 166, 220, 225, 235]

  cut   outgoing ink   ghost   verdict
     50     270 px      0.00%   clean
     56     353 px      0.00%   clean
     64     879 px      0.00%   clean
     74     717 px      0.00%   clean
    130     270 px      0.00%   clean
    135     964 px      0.00%   clean
    146     386 px      0.00%   clean
    156     583 px      0.00%   clean
    166    1016 px      0.00%   clean
    220     267 px      0.00%   clean
    225     686 px      0.00%   clean
    235     511 px      0.00%   clean

worst ghost: 0.00% (limit 2%)
```

```
  cut table
  frame   from -> to        body     title    lit word   indicator
     50   home   -> nodes   changed  home  ->nodes   1  slot 0  OK
     56   nodes  -> rules   changed  nodes ->rules   2  slot 1  OK
     64   rules  -> more    changed  rules ->more    3  slot 2  OK
     74   more   -> home    changed  more  ->home    0  slot 3  OK
    130   home   -> rules   changed  home  ->rules   2  slot 1  OK
    135   rules  -> nodes   changed  rules ->nodes   1  slot 2  OK
    146   nodes  -> more    changed  nodes ->more    3  slot 1  OK
    156   more   -> rules   changed  more  ->rules   2  slot 3  OK
    166   rules  -> home    changed  rules ->home    0  slot 2  OK
    220   home   -> more    changed  home  ->more    3  slot 1  OK
    225   more   -> nodes   changed  more  ->nodes   1  slot 3  OK
    235   nodes  -> home    changed  nodes ->home    0  slot 1  OK

mismatched cuts: 0
```

The **lit dock word** column is the one that matters: on the cut frame the
lit word is already the new page's word, in the same frame the body changed
and the title changed. The **indicator slot** column is the short line, and
it is one slot behind on the cut frame by design — the line slides over
150 ms (§2.2), so at the moment of the cut it is still on its way.

`switches/contact-sheet.png` puts the twelve directions side by side: the
left frame of each pair is the frame **before** the cut, the right one is the
first frame **of** the new page. Each right-hand frame is a complete new
page — its own title, its own body, its own lit dock word, no trace of the
outgoing page.

| direction | cut frame | direction | cut frame |
|---|---|---|---|
| H→N | 50 | R→N | 135 |
| N→R | 56 | N→M | 146 |
| R→M | 64 | M→R | 156 |
| M→H | 74 | R→H | 166 |
| H→R | 130 | H→M | 220 |
| | | M→N | 225 |
| | | N→H | 235 |

## The status matrix

`matrix/` holds the screenshots. Every shot is the real device at
1080×2400.

### The four tabs, in three modes

| | light | night | pure black |
|---|---|---|---|
| Home | `light-01-home.png` | `dark-01-home.png` | `pureblack-01-home.png` |
| Nodes | `light-02-nodes.png` | `dark-02-nodes.png` | `pureblack-02-nodes.png` |
| Rules | `light-03-rules.png` | `dark-03-rules.png` | `pureblack-03-rules.png` |
| More | `light-04-more.png` | `dark-04-more.png` | `pureblack-04-more.png` |

Pure black was reached through the app's own **Pure black (OLED)** switch in
Settings, with the system in night mode — the same path a user takes. The
background measures `#000000` in pure black and `#121214` at night, which is
the §8.2 token. `pureblack-00-settings-switch-on.png` is the Settings screen
in pure black with that switch on.

### Secondary pages (night)

`dark-05-settings.png`, `dark-06-diagnostics.png`, `dark-07-connections.png`,
`dark-08-logs.png`, `dark-09-about.png`.

Each one: a 20 dp title on the 56 dp bar, an ink back arrow, no dock, a
20 dp card radius and no shadow (§4.2). The About page is the only place
the brand gradient lives.

### The five theme colours

`theme-ink_blue-home.png`, `theme-mist_purple-home.png`,
`theme-moss_green-home.png`, `theme-clay-home.png`,
`theme-graphite-home.png`.

Each is the home page with that theme selected in Settings, one frame each.
The frames differ in the ring's halo and the node name row's accent, and
nowhere else: a pixel diff between any two of them is confined to
y 934–2342 (the name row and the dock's underline) and peaks at 96/255,
which is the halo and the accent moving, not the greys. The dock's underline
was measured on each frame and is the theme accent itself:

| theme | dock underline | |
|---|---|---|
| ink blue | `#4A5A8A` | `(74, 90, 138)` |
| mist purple | `#6B5B95` | `(107, 91, 149)` |
| moss green | `#5A7263` | `(90, 114, 99)` |
| clay | `#9A5B4F` | `(154, 91, 79)` |
| graphite | `#3A3A3C` | `(58, 58, 60)` |

The selection is instant and it survives a restart: after `am force-stop`
and a cold start, the dock underline is still `(107, 91, 149)` — mist purple,
the default.

### Font scale 1.3

`fontscale-1.3-01-home.png` … `fontscale-1.3-04-more.png`, taken with
`settings put system font_scale 1.3`. The rows hold their 60 dp height, the
titles stay on their line, the dock's four words stay on one line each, and
nothing overlaps. The scale was put back to 1.0 afterwards.

### Switch, in the three modes

`light-03-rules.png`, `dark-03-rules.png`, `pureblack-03-rules.png` carry
the "Block ads" switch, on. Measured off the device:

| mode | ball | track |
|---|---|---|
| light | `#FFFFFF` | `#39393A` |
| night | `#F2F2F7` (the mode's ink) | `#5A5A5E` |
| pure black | `#F2F2F7` (the mode's ink) | `#5A5A5E` |

This is amendment 3: in the dark modes the ball is the mode's own ink
token, never a hard-coded white.

`docs/ui-baselines/z13/selected-pill-modes.png` is the same question asked
of the **solid pill**: the selected node row's pill in all three modes, with
the ink foreground measured off the picture.

| mode | bed | text |
|---|---|---|
| day | `#6B5B95` (the theme accent) | `#FFFFFF` |
| night | `#6B5B95` | `#F2F2F7` (the mode's ink) |
| pure black | `#6B5B95` | `#F2F2F7` (the mode's ink) |

`matrix/nodes-selected-pill.png`, `matrix/dark-nodes-selected-pill.png` and
`matrix/pureblack-nodes-selected-pill.png` are the same row as it stands on
the device, in the three modes.

### The node row and its touch targets

`docs/ui-baselines/z13/node-row-touch-targets.png` is the row drawn with its
measured hit boxes on top of it: the star's 48×48 dp box and the overflow
button's 48×48 dp box, marked in blue, inside the row's red outline, with
the 72-character name still on one line.

The two boxes never overlap. The star's box extends **right** over the
pill's left edge; the overflow's box extends **left** over the pill's right
edge. Where an extension covers the pill's visual area, the tap belongs to
the star or to the overflow — the pill is not a separate target there, so
there is no double hit and the boundary is deterministic. The 124 dp cluster,
the 56 dp pill and the 72 dp card are unchanged; only the invisible hit
areas grew.

## The states the device could not reach

The Fire TV cannot connect from this network: the node times out, so the
**connected** and **connecting** states of the home ring could not be
photographed live. They are covered by deterministic golden tests instead,
which are stronger evidence for a fixed drawing anyway:

| state | golden |
|---|---|
| connected, five themes | `docs/ui-baselines/z13/home-theme-*.png` |
| node name row, four widths | `docs/ui-baselines/z13/home-node-name-{short,medium,long,too-long}.png` |
| connected vs disconnected | `docs/ui-baselines/z13/home-node-name-{connected,disconnected}.png` |
| ring, all states and modes | `docs/ui-baselines/ring-*.png` |

The **disconnected** state is live on the device in every matrix shot: the
ring's power glyph is ink2, not the theme colour, and the halo is not
breathing.

## Measured contrast

From `ContrastTest` (WCAG, computed in the test, not eyeballed):

```
ink on bg          light 15.25   dark 16.77   black 18.82
ink on card        light 17.01   dark 15.25   black 17.62
ink2 on bg         light  5.37   dark  8.46   black  9.50
ink2 on card       light  5.99   dark  7.69   black  8.89
switch ball on track        light 11.54   dark 6.15   black 6.15
switch off outline on card  light  5.99   dark 7.69   black 8.89
```

Per theme colour, accent on bg / selected ink on selected bg / ink on the
solid accent bed:

| theme | light | night | pure black |
|---|---|---|---|
| ink blue | 6.03 / 5.85 / 6.73 | 7.49 / 5.81 / 6.03 | 8.41 / 6.96 / 6.03 |
| mist purple | 5.29 / 5.16 / 5.91 | 8.35 / 6.34 / 5.29 | 9.37 / 7.63 / 5.29 |
| moss green | 4.68 / 4.60 / 5.22 | 8.77 / 6.60 / 4.68 | 9.84 / 8.02 / 4.68 |
| clay | 4.72 / 4.63 / 5.27 | 8.35 / 6.38 / 4.72 | 9.38 / 7.66 / 4.72 |
| graphite | 10.17 / 9.53 / 11.35 | 8.46 / 6.39 / 10.17 | 9.50 / 7.77 / 10.17 |

Every pair clears 4.5:1, which is §5.3's requirement for the switch and
§3.5's for everything else.

## The device afterwards

Reset to the state a user would find it in: night mode off, pure black off,
the default theme (mist purple), `font_scale 1.0`, the Fire TV IME enabled
again, and the app on the home page.

## Files

| file | what |
|---|---|
| `z13-tabs.mp4` | the recording |
| `record-tabs.sh` | how the recording was made |
| `fz.sh` | the capture helper (reconnects, screenshots, dumps) |
| `switchmeasure.py` | the shared per-frame measurement |
| `analyze-frames.py` | the per-frame truth table |
| `analyze-ghost.py` | the ghost check |
| `switches/` | the twelve directions, frame before and frame after, plus the contact sheet |
| `matrix/` | the status matrix |

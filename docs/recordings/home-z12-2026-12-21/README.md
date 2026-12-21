# Home Z12.1 — real-device verification (2026-12-21)

PR branch `feat/home-z12` (task book "首页 Z12.1 极简（单环 + 上滑信息层）").
The home page is the Ø220 ring at 42% of the window, a node-name row, a
handle and a text-only dock; the data (node, subscription, history, rates)
lives in the swipe-up info layer.

## Device

- Fire TV Stick 4K Max (AFTKRT), Android 11 / API 30, armeabi-v7a,
  `192.168.50.118:5555`.
- Test display: `wm size 1080x2400`, `wm density 440` (= 360×800dp),
  `font_scale 1.0`. Device locale is English, so the frames read "Loading" /
  "Disconnected"; the Chinese strings are covered by the Robolectric frames in
  `docs/ui-baselines/z12/`.
- Build: `app-armeabi-v7a-debug.apk` from this branch (debug, unsigned).
- The device's own dark mode was toggled with `cmd uimode night yes/no` for the
  dark frames; it was set back to `no` afterwards.

## Method

`adb install -r` → `am force-stop` → `am start` → fixed sleeps →
`screencap` for the frames, `uiautomator dump` for the geometry. Gestures were
`input swipe` (up on the page = open, down inside the sheet = dismiss),
`input tap` (node row, handle), `input keyevent 4` (back) and a long press
(`input swipe x y x y 900` on the ring) for the picker.

## Measurements (uiautomator dump, light theme, 1080×2400)

| What | Measured | Target |
| --- | --- | --- |
| Ring footprint (halo box) | 704×704 px = 256dp | Ø256 (§1.4) |
| Ring centre | y = 1008 px = 42.0% of the 2400 px window | 42% ±1% (§1.2) |
| Disk Ø (220dp) | 605 px inside the 256dp footprint | Ø220 ±2 (§1.2) |
| Node-name row | top 1399 px, bottom 1476 px = 28dp tall | 28dp row (§2) |
| Node-name row width | 902 px = 328dp | ≤328dp (§2.3) |
| Gap, disk bottom → row top | 1399 − 1311 = 88 px = 32.2dp | 32dp ±1 (§2.1) |
| Handle touch target | 132×132 px = 48×48dp | 48dp (§3.1) |
| Ring word | "Disconnected", 366×61 px | inside the disc (§1.2) |
| Dock labels | Home / Nodes / Rules / More, 12sp, four text-only tabs | (§3.2) |

## Result

- `01-loading-first-frame.png` — cold start: the ring reads **Loading** and
  the node-name row draws the neutral 120×14dp skeleton bar. No false empty
  state ("No node selected" / "Not connected" on the row) appears, and the
  row does not move when the data lands (`02-home-disconnected.png` is the
  same layout with the real node name).
- `03-info-layer.png` — the swipe-up half sheet: node name, latency pill,
  exit line, the two rate slots, 「Subscription usage」 with the update stamp
  and the refresh button. The sheet's surface is 92% `raised`, so the dock's
  words are not drawn while it is up; the bar keeps its height, so nothing
  jumps.
- `04-picker-long-press.png` — a long press on the ring opens the node picker
  (auto entry, the selected row, the ⋮ menu) and does **not** toggle the
  connection.
- `05-home-dark.png` / `06-info-layer-dark.png` — the same two screens in the
  dark theme; the node-name row shows the fading 1dp rules and the two 4dp
  diamonds around the name.

All three open paths (swipe up on the page, tap the handle, tap the node-name
row) and all three dismiss paths (swipe down inside the sheet, tap the
backdrop, the back key) were exercised on the device.

## Files

- `screenshots/01-loading-first-frame.png` — cold-start loading frame.
- `screenshots/02-home-disconnected.png` — settled home, light theme.
- `screenshots/03-info-layer.png` — the info layer, light theme.
- `screenshots/04-picker-long-press.png` — the node picker after a long press.
- `screenshots/05-home-dark.png` — home, dark theme.
- `screenshots/06-info-layer-dark.png` — the info layer, dark theme.
- `logs/uiautomator-home.txt` — the dump the measurements above come from.

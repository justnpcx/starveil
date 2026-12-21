# Cold-start loading state — real device recheck (2026-12-20)

PR #140 (`fix/home-coldstart-loading`). The state recorded in
`docs/recordings/z7-real-2026-12-20/logs/coldstart-transient.txt` (false
"No nodes / No node selected / Local config" for 3–8s while the encrypted
database opened) is replaced by an explicit loading state.

## Device

- Fire TV Stick 4K Max (AFTKRT), Android 11 / API 30, armeabi-v7a,
  `192.168.50.118:5555` (50.40 is API 25 and cannot install the app).
- Test display: `wm size 1080x2400`, `wm density 480` (= 360×800dp),
  `font_scale 1.0`. Device locale is English, so the ring reads "Loading".
- Build: `app-armeabi-v7a-debug.apk` from PR #140, commit `e4cef6b7`.

## Method

`am force-stop` → detached device-side script starts the activity and takes
`screencap` + `uiautomator dump` at fixed offsets. Two runs.

## Timeline (run 2; run 1 identical within a second)

| T (from activity start) | What is on screen |
| --- | --- |
| ~2.5s | first dump still empty (window compositing); ring not settled yet |
| ~5.5s | ring **Loading**, panel skeleton rows (`logs/uiautomator-timeline.txt` d2) |
| ~8.5s | still Loading (d3) |
| ~11.5s | resolved: node row `Z7Sub` + `Retest`, source row `Manual`, `Not connected` (d4) |
| later | `02-settled-data.png`: Disconnected / Z7Sub / Subscription usage / Updated 12-20 09:12 |

Logcat during the window shows three `SQLiteConnection: Database keying
operation returned:0` lines about four seconds apart — the SQLCipher cold
open is what the loading state is now covering. The page resolves by itself
as soon as the last first-frame source emits.

## Result

- No frame shows the false empty state ("No nodes" / "No node selected" /
  "Node source / Local config") any more: the ring says **Loading** and the
  panel draws skeletons (`01-loading-ring-skeleton.png`,
  `03-loading-second-run.png`).
- Once the stored data lands, the panel shows the real node, subscription
  and usage rows exactly as before (`02-settled-data.png`).
- The loading window on this device is ~11s (bounded by the database cold
  open, not by the UI); the earlier false-empty window was 3–8s.

## Files

- `screenshots/01-loading-ring-skeleton.png` — loading frame (run 1, T+5s).
- `screenshots/03-loading-second-run.png` — loading frame (run 2, T+5.5s).
- `screenshots/02-settled-data.png` — settled state with the Z7Sub group.
- `logs/uiautomator-timeline.txt` — `uiautomator dump` text at T+5.5 / 8.5 /
  11.5s of run 2.

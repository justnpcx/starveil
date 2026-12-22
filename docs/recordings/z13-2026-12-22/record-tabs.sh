#!/usr/bin/env bash
# Record the 12 directed tab switches and pull the result.
# Fire TV's screenrecord only emits frames while the surface changes, so the
# recorder has to run while the taps happen.
# Tap order: N R M H R N M R H M N H  -> H->N, N->R, R->M, M->H,
#             H->R, R->N, N->M, M->R, R->H, H->M, M->N, N->H
set -u
DEV=192.168.50.118:5555
HERE="$(cd "$(dirname "$0")" && pwd)"
OUT="$HERE/z13-tabs.mp4"
adb() { command adb -s "$DEV" "$@"; }

adb connect "$DEV" >/dev/null 2>&1
adb shell am start -n com.justnpcx.starveil/.MainActivity >/dev/null 2>&1
sleep 6
adb shell input tap 135 2330   # Home
sleep 2
adb shell rm -f /sdcard/z13-tabs.mp4
adb shell 'screenrecord --time-limit 60 --bit-rate 6000000 /sdcard/z13-tabs.mp4 >/dev/null 2>&1 &'
sleep 3

for x in 400 675 945 135 675 400 945 675 135 945 400 135; do
  adb shell input tap "$x" 2330
  sleep 2.2
done

# the recorder needs its full window to finalise the mp4 container
sleep 30
adb pull /sdcard/z13-tabs.mp4 "$OUT" >/dev/null 2>&1
ls -l "$OUT"
ffprobe -v error -show_entries format=duration -show_entries stream=nb_frames -of default=noprint_wrappers=1 "$OUT"

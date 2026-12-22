#!/usr/bin/env bash
# Fire TV capture helper: the adb link to 192.168.50.118 drops often, so
# every command reconnects first. Usage:
#   fz.sh shot <file>            capture the screen into <file>
#   fz.sh tap <x> <y> [sleep]    tap and wait
#   fz.sh back [sleep]           press back and wait
#   fz.sh key <keycode> [sleep]  press a key and wait
#   fz.sh swipe <x1> <y1> <x2> <y2> [ms] [sleep]
#   fz.sh launch                 cold start the app
#   fz.sh dump                   print the UI text dump
#   fz.sh text <needle>          print matching dump lines
set -u
DEV=192.168.50.118:5555

conn() {
  for _ in 1 2 3 4; do
    if adb -s "$DEV" get-state 2>/dev/null | grep -q device; then return 0; fi
    adb connect "$DEV" >/dev/null 2>&1
    if adb -s "$DEV" get-state 2>/dev/null | grep -q device; then return 0; fi
    sleep 1
  done
  # the link can sit in "offline": a full server restart is the only cure
  adb kill-server >/dev/null 2>&1
  sleep 1
  adb start-server >/dev/null 2>&1
  sleep 2
  adb connect "$DEV" >/dev/null 2>&1
  for _ in 1 2 3 4 5; do
    if adb -s "$DEV" get-state 2>/dev/null | grep -q device; then return 0; fi
    sleep 2
  done
  return 1
}

cmd="${1:-}"; shift || true
case "$cmd" in
  shot)
    conn || exit 1
    adb -s "$DEV" exec-out screencap -p > "$1"
    ;;
  tap)
    conn || exit 1
    adb -s "$DEV" shell input tap "$1" "$2"
    sleep "${3:-4}"
    ;;
  back)
    conn || exit 1
    adb -s "$DEV" shell input keyevent 4
    sleep "${1:-4}"
    ;;
  key)
    conn || exit 1
    adb -s "$DEV" shell input keyevent "$1"
    sleep "${2:-4}"
    ;;
  swipe)
    conn || exit 1
    adb -s "$DEV" shell input swipe "$1" "$2" "$3" "$4" "${5:-300}"
    sleep "${6:-4}"
    ;;
  launch)
    conn || exit 1
    adb -s "$DEV" shell am start -n com.justnpcx.starveil/.MainActivity >/dev/null
    sleep "${1:-14}"
    ;;
  dump)
    conn || exit 1
    adb -s "$DEV" shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    adb -s "$DEV" shell cat /sdcard/ui.xml | tr '<' '\n<' | grep -oE 'text="[^"]+"[^>]*bounds="[^"]+"'
    ;;
  text)
    conn || exit 1
    adb -s "$DEV" shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    adb -s "$DEV" shell cat /sdcard/ui.xml | tr '<' '\n<' | grep -oE "text=\"[^\"]+\"[^>]*bounds=\"[^\"]+\"" | grep -i "$1"
    ;;
  night)
    conn || exit 1
    adb -s "$DEV" shell cmd uimode night "$1" >/dev/null 2>&1
    sleep "${2:-3}"
    conn || exit 1
    ;;
  fontscale)
    conn || exit 1
    adb -s "$DEV" shell settings put system font_scale "$1" >/dev/null 2>&1
    sleep "${2:-3}"
    conn || exit 1
    ;;
  wm)
    # re-apply the capture geometry; an adb server restart clears the override
    conn || exit 1
    adb -s "$DEV" shell wm size 1080x2400 >/dev/null
    adb -s "$DEV" shell wm density 440 >/dev/null
    ;;
  *)
    echo "usage: fz.sh {shot|tap|back|key|swipe|launch|dump|text}" >&2
    exit 2
    ;;
esac

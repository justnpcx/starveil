#!/usr/bin/env bash
# Full-page screenshot regression, on a device.
#
# The design-system gallery (`:core:ui` DesignSystemGoldenTest) runs in CI and
# catches a change to the pieces every page is made of. This script covers the
# pages themselves: it records one baseline per page and reports drift, so a
# layout change that only shows up in a real composition is still visible.
#
# There is no device in CI, so this is the manual half of the mechanism. Record
# a baseline when the change is intended, and commit it with the change:
#
#   scripts/ui-screenshot.sh capture home
#   scripts/ui-screenshot.sh compare home
#
# Pages and how to reach them (bottom bar: Home / Nodes / Rules / Logs / More):
#   home          the first tab
#   nodes         the second tab
#   rules         the third tab
#   logs          the fourth tab
#   hub           the fifth tab ("More")
#   settings      More -> Settings
#   scenes        More -> Scenes
#   diagnostics   More -> Diagnostics
#   connections   More -> Connections
#   about         More -> About
#   keepalive     Settings -> Background -> Keep alive
#   perapp        Rules -> Per-app routing
#   dnslog        Diagnostics -> DNS log
#   rulehits      Diagnostics -> Rule hits
#   flow          Rules -> Recent flow
#
# Run it after `adb install -r` of the build under test, with the app open on
# the page named on the command line.
set -euo pipefail

PKG=com.justnpcx.starveil
ROOT=$(cd "$(dirname "$0")/.." && pwd)
DIR="$ROOT/docs/ui-baselines/pages"
if [ -n "${ANDROID_SERIAL:-}" ]; then export ANDROID_SERIAL; fi

foreground_ok() {
  adb shell "dumpsys activity activities | grep -m1 ResumedActivity" 2>/dev/null | grep -q "$PKG"
}

require_foreground() {
  if ! foreground_ok; then
    echo "REFUSING: $PKG is not the foreground app; open the page first" >&2
    exit 3
  fi
}

capture() {
  local name=${1:?page name}
  mkdir -p "$DIR"
  require_foreground
  adb exec-out screencap -p > "$DIR/$name.png"
  echo "captured $DIR/$name.png"
}

compare() {
  local name=${1:?page name}
  local base="$DIR/$name.png"
  [ -f "$base" ] || { echo "no baseline for $name; run: $0 capture $name" >&2; exit 4; }
  require_foreground
  local tmp
  tmp=$(mktemp "${TMPDIR:-/tmp}/starveil-shot.XXXXXX.png")
  adb exec-out screencap -p > "$tmp"
  python3 - "$base" "$tmp" <<'PY'
import sys
from PIL import Image, ImageChops

base = Image.open(sys.argv[1]).convert("RGB")
shot = Image.open(sys.argv[2]).convert("RGB")
if base.size != shot.size:
    print(f"DRIFT: size {base.size} -> {shot.size}")
    sys.exit(1)
diff = ImageChops.difference(base, shot)
# A status-bar clock changes every minute; ignore the top 64px.
w, h = base.size
diff = diff.crop((0, 64, w, h))
bbox = diff.getbbox()
if bbox is None:
    print("OK: identical")
    sys.exit(0)
hist = diff.convert("L").histogram()
changed = sum(hist[24:])
total = (w) * (h - 64)
share = changed / total if total else 0.0
print(f"{'DRIFT' if share > 0.002 else 'OK'}: {share:.4%} of pixels differ, region {bbox}")
sys.exit(1 if share > 0.002 else 0)
PY
}

case "${1:-}" in
  capture) shift; capture "$@" ;;
  compare) shift; compare "$@" ;;
  *) echo "usage: $0 {capture|compare} <page>" >&2; exit 2 ;;
esac

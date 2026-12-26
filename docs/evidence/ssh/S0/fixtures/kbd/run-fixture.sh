#!/usr/bin/env bash
# S0 gate 1 fixture: Paramiko multi-round / multi-prompt keyboard-interactive
# server on 127.0.0.1:2223 (round 1: echo=true "User code: " + echo=false "PIN: ";
# round 2: echo=false "OTP: "; answers alpha / 1234 / 567890).
set -euo pipefail
DIR="${STARVEIL_KBD_FIXTURE:-/tmp/starveil-kbd}"
HERE="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$DIR"
[ -f "$DIR/host_ed25519" ] || ssh-keygen -q -t ed25519 -N '' -f "$DIR/host_ed25519"
KBD_HOST_KEY="$DIR/host_ed25519" exec python3 "$HERE/server.py"

#!/usr/bin/env python3
"""Watch upstream sing-box releases and run the Starveil kernel sync.

Cron calls this every few hours. When SagerNet/sing-box publishes a stable
release newer than the version pinned in `.kernel-version`, it runs
`tools/kernel-sync.sh`, which replays the patches, rebuilds libbox for the
three shipped ABIs, opens a PR, merges after CI, tags, and waits for the
three-ABI Release.

It does not retry a failed version by itself: a patch conflict or a red build
needs a human decision, and a retry loop would only rebuild the same failure
every few hours. The failure is recorded and reported once; clear it with
`--clear-failure X.Y.Z` after fixing the cause.

Usage:
  kernel-watch.py                 # one poll (cron)
  kernel-watch.py --dry-run       # report what it would do
  kernel-watch.py --watch         # poll forever (interval below)
  kernel-watch.py --clear-failure 1.14.9
  kernel-watch.py --test-notify   # prove the ntfy path works

Env:
  KERNEL_ENV          file holding GH_TOKEN, default /root/smart-home/.env
  KERNEL_STATE_DIR    state/log dir, default /root/.cache/starveil-kernel-watch
  KERNEL_WATCH_INTERVAL  seconds between polls in --watch mode, default 21600
  KERNEL_NOTIFY       default 1
  KERNEL_NTFY_URL     default http://127.0.0.1:2586
  KERNEL_NTFY_TOPIC   default homelab
"""
from __future__ import annotations

import argparse
import fcntl
import json
import os
import re
import subprocess
import sys
import time
import urllib.request
from pathlib import Path

REPO = "SagerNet/sing-box"
STARVEIL_DIR = Path(__file__).resolve().parent.parent
ENV_FILE = Path(os.environ.get("KERNEL_ENV", "/root/smart-home/.env"))
STATE_DIR = Path(os.environ.get("KERNEL_STATE_DIR", "/root/.cache/starveil-kernel-watch"))
INTERVAL = int(os.environ.get("KERNEL_WATCH_INTERVAL", "21600"))
NOTIFY = os.environ.get("KERNEL_NOTIFY", "1") == "1"
NTFY_URL = os.environ.get("KERNEL_NTFY_URL", "http://127.0.0.1:2586")
NTFY_TOPIC = os.environ.get("KERNEL_NTFY_TOPIC", "homelab")
SYNC = STARVEIL_DIR / "tools" / "kernel-sync.sh"
PIN_FILE = STARVEIL_DIR / ".kernel-version"


def log(msg: str) -> None:
    print(f"[{time.strftime('%F %T')}] {msg}", flush=True)


def token() -> str:
    for line in ENV_FILE.read_text().splitlines():
        if line.startswith("GH_TOKEN="):
            return line.split("=", 1)[1].strip().strip('"\'')
    raise SystemExit(f"no GH_TOKEN in {ENV_FILE}")


def gh_json(url: str, tok: str) -> dict:
    req = urllib.request.Request(
        url,
        headers={
            "Authorization": f"Bearer {tok}",
            "Accept": "application/vnd.github+json",
            "X-GitHub-Api-Version": "2022-11-28",
        },
    )
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.loads(resp.read().decode())


def notify(title: str, message: str, priority: int = 4, tags=("rocket",)) -> None:
    if not NOTIFY:
        return
    payload = json.dumps(
        {"topic": NTFY_TOPIC, "title": title, "message": message,
         "priority": priority, "tags": list(tags)}
    ).encode()
    req = urllib.request.Request(
        NTFY_URL.rstrip("/") + "/", data=payload, method="POST",
        headers={"Content-Type": "application/json"},
    )
    try:
        urllib.request.urlopen(req, timeout=15).read()
    except Exception as exc:  # notification failure must not stop the watcher
        log(f"ntfy failed: {exc}")


def version_key(v: str) -> tuple[int, ...]:
    return tuple(int(x) for x in v.split("."))


def read_pin() -> str:
    # Read from origin/main when available: a local main that has not been
    # pulled must not make the watcher think a version is still current.
    try:
        out = subprocess.run(
            ["git", "-C", str(STARVEIL_DIR), "show", "origin/main:.kernel-version"],
            check=True, capture_output=True, text=True,
        ).stdout
    except subprocess.CalledProcessError:
        out = PIN_FILE.read_text()
    return out.strip()


def latest_stable(tok: str) -> str:
    rel = gh_json(f"https://api.github.com/repos/{REPO}/releases/latest", tok)
    tag = rel.get("tag_name", "")
    if rel.get("prerelease") or not re.fullmatch(r"v\d+\.\d+\.\d+", tag):
        raise SystemExit(f"latest release is not a stable vX.Y.Z tag: {tag!r}")
    return tag[1:]


def has_open_sync_pr(tok: str) -> bool:
    prs = gh_json(
        f"https://api.github.com/repos/justnpcx/starveil/pulls?state=open&per_page=100",
        tok,
    )
    return any("kernel" in (pr.get("title") or "").lower() for pr in prs)


def run_once(tok: str, dry: bool) -> int:
    subprocess.run(
        ["git", "-C", str(STARVEIL_DIR), "fetch", "-q", "origin", "main"],
        check=False,
    )
    pinned = read_pin()
    upstream = latest_stable(tok)
    log(f"pinned={pinned} upstream={upstream}")

    if version_key(upstream) <= version_key(pinned):
        log("up to date")
        return 0

    failed = STATE_DIR / f"failed-{upstream}"
    if failed.exists():
        log(f"{upstream} previously failed; waiting for --clear-failure")
        return 0

    if has_open_sync_pr(tok):
        log("a kernel sync PR is already open; leaving it alone")
        return 0

    if dry:
        log(f"would run: {SYNC} {upstream}")
        return 0

    log(f"upstream moved to {upstream}; starting sync")
    notify("Starveil 内核有新上游", f"sing-box {pinned} → {upstream}，开始自动同步", 3, ("eyes",))
    try:
        proc = subprocess.run(
            ["bash", str(SYNC), upstream],
            cwd=STARVEIL_DIR, timeout=4 * 3600,
        )
    except subprocess.TimeoutExpired:
        failed.write_text(f"timeout at {time.strftime('%F %T')}\n")
        notify("Starveil 内核同步超时", f"{upstream}: 超过 4 小时", 5, ("rotating_light",))
        return 1

    if proc.returncode != 0:
        failed.write_text(f"exit {proc.returncode} at {time.strftime('%F %T')}\n")
        notify(
            "Starveil 内核同步失败",
            f"{upstream}: exit {proc.returncode}，日志 {STATE_DIR}/sync-{upstream}.log",
            5, ("rotating_light",),
        )
        return proc.returncode

    log(f"sync {upstream} finished")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--dry-run", action="store_true")
    ap.add_argument("--watch", action="store_true")
    ap.add_argument("--clear-failure", metavar="X.Y.Z")
    ap.add_argument("--test-notify", action="store_true")
    args = ap.parse_args()

    if args.test_notify:
        notify("Starveil 内核监听测试", "ntfy 通道正常", 3, ("white_check_mark",))
        return 0

    STATE_DIR.mkdir(parents=True, exist_ok=True)
    if args.clear_failure:
        p = STATE_DIR / f"failed-{args.clear_failure}"
        p.unlink(missing_ok=True)
        log(f"cleared {p}")
        return 0

    tok = token()

    # One poll at a time, in either mode. A cron tick that lands while the
    # previous sync is still building must not start a second one.
    lock = open(STATE_DIR / "watch.lock", "w")
    try:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
    except BlockingIOError:
        log("another watcher is running")
        return 0

    if not args.watch:
        return run_once(tok, args.dry_run)

    # --watch is for a foreground monitor; cron uses one-shot mode.
    while True:
        try:
            run_once(tok, args.dry_run)
        except Exception as exc:
            log(f"poll failed: {exc}")
        time.sleep(INTERVAL)


if __name__ == "__main__":
    sys.exit(main())

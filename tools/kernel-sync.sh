#!/usr/bin/env bash
#
# Sync the Starveil kernel to a new upstream sing-box release, end to end:
# replay the six patches onto the new tag, rebuild libbox for the three shipped
# ABIs, update the checked-in AAR and the version facts, open a PR, wait for CI,
# merge, tag, and wait for the three-ABI Release.
#
# This is what tools/kernel-watch.py calls. Running it by hand is the same
# thing without the polling: `tools/kernel-sync.sh 1.14.9`.
#
# It refuses to start on a dirty tree or while another run holds the lock. A
# patch conflict stops after the replay and notifies; it never force-resolves a
# conflict, because the right answer depends on what upstream changed.
#
# Env:
#   STARVEIL_DIR     default: the parent of this script
#   SINGBOX_DIR      default /root/sing-box
#   KERNEL_ENV       file with GH_TOKEN, default /root/smart-home/.env
#   KERNEL_NOTIFY    default 1; set 0 to skip ntfy
#   KERNEL_NTFY_URL  default http://127.0.0.1:2586
#   KERNEL_NTFY_TOPIC default homelab
#   FLOOR_MB         memory floor for one ABI build, default 1200
#
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
STARVEIL_DIR="${STARVEIL_DIR:-$(cd "$SCRIPT_DIR/.." && pwd)}"
SINGBOX_DIR="${SINGBOX_DIR:-/root/sing-box}"
ENV_FILE="${KERNEL_ENV:-/root/smart-home/.env}"
STATE_DIR="${KERNEL_STATE_DIR:-/root/.cache/starveil-kernel-sync}"
NOTIFY="${KERNEL_NOTIFY:-1}"
NTFY_URL="${KERNEL_NTFY_URL:-http://127.0.0.1:2586}"
NTFY_TOPIC="${KERNEL_NTFY_TOPIC:-homelab}"
FLOOR_MB="${FLOOR_MB:-1200}"
REPO="justnpcx/starveil"
FORK_REPO="justnpcx/sing-box"

RAW_VERSION="${1:-}"
RAW_VERSION="${RAW_VERSION#v}"
if ! [[ "$RAW_VERSION" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
    echo "usage: $0 X.Y.Z" >&2
    exit 64
fi
NEW="$RAW_VERSION"
TAG="v$NEW"

mkdir -p "$STATE_DIR"
LOG="$STATE_DIR/sync-$NEW.log"
exec > >(tee -a "$LOG") 2>&1

log() { printf '[%s] %s\n' "$(date '+%F %T')" "$*"; }

notify() {  # $1 title, $2 message, $3 priority (default 4), $4 tags csv
    [ "$NOTIFY" = "1" ] || return 0
    python3 - "$NTFY_TOPIC" "$1" "$2" "${3:-4}" "${4:-rocket}" <<'PY' || true
import json, sys, urllib.request
topic, title, message, priority, tags, url = sys.argv[1:7]
payload = json.dumps({
    "topic": topic, "title": title, "message": message,
    "priority": int(priority), "tags": tags.split(","),
}).encode()
req = urllib.request.Request(
    url.rstrip("/") + "/", data=payload, method="POST",
    headers={"Content-Type": "application/json"},
)
try:
    urllib.request.urlopen(req, timeout=15).read()
except Exception as exc:
    print(f"ntfy failed: {exc}", file=sys.stderr)
PY
}

die() {
    log "ERROR: $*"
    notify "Starveil 内核同步失败" "$NEW: $*" 5 "rotating_light"
    exit 1
}

GH_TOKEN="$(grep -E '^GH_TOKEN=' "$ENV_FILE" 2>/dev/null | head -1 | cut -d= -f2- | tr -d '\r"'"'"'')"
[ -n "${GH_TOKEN:-}" ] || die "no GH_TOKEN in $ENV_FILE"
export GH_TOKEN

api() {  # method path [json]
    local method="$1" path="$2" body="${3:-}"
    if [ -n "$body" ]; then
        curl -fsS --retry 3 --retry-delay 2 -X "$method" \
            -H "Authorization: Bearer $GH_TOKEN" \
            -H "Accept: application/vnd.github+json" \
            -H "X-GitHub-Api-Version: 2022-11-28" \
            -H "Content-Type: application/json" \
            -d "$body" "https://api.github.com$path"
    else
        curl -fsS --retry 3 --retry-delay 2 -X "$method" \
            -H "Authorization: Bearer $GH_TOKEN" \
            -H "Accept: application/vnd.github+json" \
            -H "X-GitHub-Api-Version: 2022-11-28" \
            "https://api.github.com$path"
    fi
}

semver_gt() { python3 - "$1" "$2" <<'PY'
import sys
def key(v): return tuple(int(x) for x in v.split('.'))
sys.exit(0 if key(sys.argv[1]) > key(sys.argv[2]) else 1)
PY
}

# One run at a time. The watcher and a hand-run must not both build.
exec 9>"$STATE_DIR/lock"
flock -n 9 || { log "another kernel sync holds the lock; exiting"; exit 0; }

cd "$STARVEIL_DIR"
[ -z "$(git status --porcelain)" ] || die "Starveil working tree is dirty"

# Bring main up to date before reading the pin: a stale local main must not
# make an already-released version look like the one to sync from.
git fetch -q origin main || die "git fetch origin failed"
git checkout -q main
git merge -q --ff-only origin/main || die "local main cannot fast-forward to origin/main"

CURRENT="$(tr -d '[:space:]' < .kernel-version 2>/dev/null || true)"
[ -n "$CURRENT" ] || die ".kernel-version is missing"
if [ "$CURRENT" = "$NEW" ]; then
    log "already pinned to $NEW; nothing to do"
    exit 0
fi
semver_gt "$NEW" "$CURRENT" || die "$NEW is not newer than the pinned $CURRENT"

log "kernel sync $CURRENT -> $NEW (Starveil $(git rev-parse --short HEAD))"
notify "Starveil 内核升级开始" "$CURRENT → $NEW，预计 40-60 分钟" 3 "hammer"

# ---------------------------------------------------------------- fork replay
cd "$SINGBOX_DIR"
[ -z "$(git status --porcelain)" ] || die "sing-box tree is dirty"
git fetch -q upstream "tag $TAG" || die "cannot fetch upstream $TAG"
git rev-parse -q --verify "refs/tags/$TAG" >/dev/null || die "upstream tag $TAG missing"

PREV_BRANCH="starveil-$CURRENT"
git rev-parse -q --verify "refs/heads/$PREV_BRANCH" >/dev/null \
    || die "previous shipping branch $PREV_BRANCH is missing; cannot locate the patch set"
NEW_BRANCH="starveil-$NEW"
if git rev-parse -q --verify "refs/heads/$NEW_BRANCH" >/dev/null; then
    die "branch $NEW_BRANCH already exists; delete it if this is a retry"
fi

log "replaying $PREV_BRANCH patches onto $TAG"
git checkout -q -b "$NEW_BRANCH" "$TAG" || die "cannot create $NEW_BRANCH"
PATCHES="$(git rev-list --reverse "v$CURRENT..$PREV_BRANCH")"
[ -n "$PATCHES" ] || die "no patches found in v$CURRENT..$PREV_BRANCH"

for c in $PATCHES; do
    log "  cherry-pick $(git log -1 --format='%h %s' "$c")"
    if ! git cherry-pick "$c" >/dev/null 2>&1; then
        git cherry-pick --abort 2>/dev/null || true
        die "patch $(git log -1 --format=%h "$c") conflicts with $TAG; resolve by hand"
    fi
done

DESCRIBE="$(git describe --tags)"                  # v1.14.9-6-gabcdef123
REPORTED="${DESCRIBE#v}"                           # 1.14.9-6-gabcdef123
REPORTED="${REPORTED/-[0-9]*-g/-}"                 # 1.14.9-abcdef123
SHORT_SHA="$(git rev-parse --short=9 HEAD)"
log "fork ready: $DESCRIBE (reports $REPORTED)"

git push "https://x-access-token:$GH_TOKEN@github.com/$FORK_REPO.git" \
    "HEAD:refs/heads/$NEW_BRANCH" >/dev/null 2>&1 || die "cannot push $FORK_REPO $NEW_BRANCH"

# ---------------------------------------------------------------- build ABIs
cd "$STARVEIL_DIR"
BUILD_DIR="$(mktemp -d /root/libbox-$NEW-XXXXXX)"
trap 'rm -rf "$BUILD_DIR"' EXIT
export SINGBOX_DIR
export JAVA_HOME=/opt/jdk17
export ANDROID_HOME=/opt/android-sdk
export PATH="/opt/jdk17/bin:/usr/local/go1.26/bin:$PATH"

build_abi() {  # $1 = android/arm64 | android/arm | android/amd64, $2 = output label
    local platform="$1" label="$2"
    log "building $platform (log: $STATE_DIR/libbox-$label-$NEW.log)"
    rm -rf "$SINGBOX_DIR/build"
    if ! FLOOR_MB="$FLOOR_MB" /root/build-one-abi.sh "$platform" \
        > "$STATE_DIR/libbox-$label-$NEW.log" 2>&1; then
        tail -20 "$STATE_DIR/libbox-$label-$NEW.log" >&2 || true
        die "$platform build failed"
    fi
    cp "$SINGBOX_DIR/libbox.aar" "$BUILD_DIR/$label.aar" || die "missing $platform AAR"
    log "  $label AAR: $(du -h "$BUILD_DIR/$label.aar" | cut -f1)"
}

build_abi android/arm64 arm64-v8a
build_abi android/arm armeabi-v7a
build_abi android/amd64 x86_64

log "merging the three single-ABI AARs"
MERGED="$BUILD_DIR/libbox.aar"
python3 - "$BUILD_DIR/arm64-v8a.aar" "$BUILD_DIR/armeabi-v7a.aar" \
    "$BUILD_DIR/x86_64.aar" "$MERGED" <<'PY'
import sys, zipfile
base, arm, amd64, out = sys.argv[1:5]
zin = zipfile.ZipFile(base)
names = set(zin.namelist())
with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as zout:
    for item in zin.infolist():
        zout.writestr(item, zin.read(item.filename))
    for path, prefix in ((arm, "jni/armeabi-v7a/"), (amd64, "jni/x86_64/")):
        z = zipfile.ZipFile(path)
        for item in z.infolist():
            if item.filename.startswith(prefix):
                if item.filename in names:
                    continue
                zout.writestr(item, z.read(item.filename))
PY

# The version string is the one check that the artifact really came from this
# replay: the tag is injected at link time, not written into a file.
log "verifying the AAR reports $REPORTED"
VERIFY_DIR="$(mktemp -d /tmp/aar-verify-XXXXXX)"
trap 'rm -rf "$BUILD_DIR" "$VERIFY_DIR"' EXIT
unzip -q -o "$MERGED" -d "$VERIFY_DIR"
for so in "$VERIFY_DIR"/jni/*/libbox.so; do
    if ! strings "$so" | grep -qE "1\.14\.[0-9]+-[0-9a-f]{7,9}"; then
        die "no version string in $so"
    fi
    if ! strings "$so" | grep -q "$REPORTED"; then
        die "$so does not report $REPORTED"
    fi
done
AAR_SHA="$(sha256sum "$MERGED" | cut -d' ' -f1)"
AAR_SIZE="$(python3 -c 'import os,sys; print(f"{os.path.getsize(sys.argv[1])/2**20:.1f} MB")' "$MERGED")"
log "AAR sha256=$AAR_SHA size=$AAR_SIZE"

# ---------------------------------------------------------------- repo edits
APP_VERSION="$(python3 - "$STARVEIL_DIR" <<'PY'
import re, sys, pathlib
p = pathlib.Path(sys.argv[1]) / "app/build.gradle.kts"
s = p.read_text()
m = re.search(r'val appVersionName = "(\d+)\.(\d+)\.(\d+)"', s)
if not m:
    raise SystemExit("appVersionName not found")
major, minor, patch = map(int, m.groups())
print(f"{major}.{minor}.{patch + 1}")
PY
)"
[ -n "$APP_VERSION" ] || die "cannot derive the next app version"
log "Starveil version $APP_VERSION"

cp "$MERGED" core/kernel/libs/libbox.aar
printf '%s\n' "$NEW" > .kernel-version

OLD_SHA="$(git -C "$SINGBOX_DIR" rev-parse --short=9 "starveil-$CURRENT")"
python3 - "$STARVEIL_DIR" "$CURRENT" "$NEW" "$REPORTED" "$SHORT_SHA" \
    "$AAR_SHA" "$AAR_SIZE" "$APP_VERSION" "$OLD_SHA" <<'PY'
import datetime, pathlib, re, sys

root = pathlib.Path(sys.argv[1])
cur, new, reported, short_sha, aar_sha, aar_size, appver, old_sha = sys.argv[2:10]
today = datetime.date.today().isoformat()

def sub(path, pairs, required=True):
    p = root / path
    s = p.read_text()
    before = s
    for old, repl in pairs:
        s = s.replace(old, repl)
    if s == before and required:
        raise SystemExit(f"nothing replaced in {path}")
    p.write_text(s)

# app/build.gradle.kts — version name is the only hand-edited version value.
p = root / "app/build.gradle.kts"
s = p.read_text()
s, n = re.subn(r'(val appVersionName = ")\d+\.\d+\.\d+(")', rf'\g<1>{appver}\g<2>', s)
if n != 1:
    raise SystemExit("appVersionName replacement failed")
p.write_text(s)

# README badge and architecture line.
sub("README.md", [
    (f"sing--box%20{cur}", f"sing--box%20{new}"),
    (f"sing-box {cur} ", f"sing-box {new} "),
])

# The kernel doc's factual table and artifact line. The prose is deliberately
# version-agnostic so a sync only has to move the facts.
sub("docs/04-libbox-build.md", [
    (f"`v{cur}`", f"`v{new}`"),
    (f"`starveil-{cur}`", f"`starveil-{new}`"),
    (f"`{cur}-", f"`{new}-"),
    (f"upstream v{cur} plus six commits", f"upstream v{new} plus six commits"),
    (f"{cur}'s `go.mod`", f"{new}'s `go.mod`"),
    (f"starveil-{cur}@", f"starveil-{new}@"),
    (old_sha, short_sha),
])

# The old artifact hash and size sit on one table row; rewrite that row.
p = root / "docs/04-libbox-build.md"
s = p.read_text()
s = re.sub(
    r"\| `libbox\.aar` \(checked in\) \| 24 \| arm64-v8a, armeabi-v7a, x86_64 \| "
    r"the `LIBBOX_TAGS` list below \| `[0-9a-f]{64}` \| [0-9]+ MB \|",
    f"| `libbox.aar` (checked in) | 24 | arm64-v8a, armeabi-v7a, x86_64 | "
    f"the `LIBBOX_TAGS` list below | `{aar_sha}` | {aar_size} |",
    s,
)
p.write_text(s)

# The build script names the branch it builds from.
sub("tools/build-libbox.sh", [(f"starveil-{cur}", f"starveil-{new}")])

# About screen's fallback is the last resort when the kernel reports nothing.
sub("app/src/main/java/com/justnpcx/starveil/ui/AboutScreen.kt",
    [(f'?: "{cur}"', f'?: "{new}"')], required=False)

# CHANGELOG entry, newest first under [Unreleased].
p = root / "CHANGELOG.md"
s = p.read_text()
entry = (
    f"## [{appver}] — {today}\n\n"
    f"### Changed\n\n"
    f"- **Kernel sync:** sing-box {cur} → {new} (fork branch `starveil-{new}`, "
    f"the six patches replayed). The core reports `{reported}`; the checked-in "
    f"AAR is sha256 `{aar_sha[:16]}…` ({aar_size}).\n\n"
)
if "## [Unreleased]\n\n" not in s:
    raise SystemExit("CHANGELOG has no [Unreleased] section")
s = s.replace("## [Unreleased]\n\n", "## [Unreleased]\n\n" + entry, 1)
p.write_text(s)
PY

./scripts/leak-scan.sh >/dev/null || die "leak scan found something"
git diff --check >/dev/null || die "whitespace errors in the change"

BRANCH="feat/kernel-$NEW"
git checkout -q -b "$BRANCH" 2>/dev/null || git checkout -q "$BRANCH"
git add -A
git commit -q -m "KERNEL: sync sing-box to $NEW" \
    -m "Replay the six Starveil patches onto upstream $TAG, rebuild libbox for arm64-v8a/armeabi-v7a/x86_64, and check in the merged AAR ($AAR_SHA). The core reports $REPORTED." \
    || die "commit failed"
COMMIT="$(git rev-parse HEAD)"
log "committed $COMMIT on $BRANCH"

git push "https://x-access-token:$GH_TOKEN@github.com/$REPO.git" \
    "HEAD:refs/heads/$BRANCH" >/dev/null 2>&1 || die "cannot push $BRANCH"

# ---------------------------------------------------------------- PR + CI
PR_JSON="$(api POST "/repos/$REPO/pulls" "$(python3 - "$BRANCH" "$NEW" "$CURRENT" "$AAR_SHA" <<'PY'
import json, sys
branch, new, cur, sha = sys.argv[1:5]
print(json.dumps({
    "title": f"KERNEL: sync sing-box to {new}",
    "head": branch,
    "base": "main",
    "body": (
        f"Kernel sync: sing-box {cur} → {new}. The six patches replayed onto "
        f"upstream `v{new}`; libbox rebuilt for all three shipped ABIs and the "
        f"merged AAR is sha256 `{sha}`.\n\n"
        f"Automated by `tools/kernel-sync.sh`."
    ),
}))
PY
)")" || die "cannot create PR"
PR_NUM="$(python3 -c 'import json,sys; print(json.load(sys.stdin)["number"])' <<<"$PR_JSON")"
log "PR #$PR_NUM opened"

log "waiting for the required build check"
for _ in $(seq 1 120); do
    sleep 20
    STATE="$(api GET "/repos/$REPO/commits/$COMMIT/check-runs" | python3 -c '
import json, sys
runs = [r for r in json.load(sys.stdin).get("check_runs", []) if r.get("name") == "build"]
if not runs:
    print("pending")
else:
    r = runs[-1]
    print(r.get("conclusion") or r.get("status"))
' 2>/dev/null || echo pending)"
    case "$STATE" in
        success) log "build check is green"; break ;;
        failure|cancelled|timed_out|startup_failure|action_required)
            die "build check concluded $STATE (PR #$PR_NUM)" ;;
        *) : ;;
    esac
done
[ "$STATE" = "success" ] || die "build check did not finish in time (PR #$PR_NUM)"

log "merging PR #$PR_NUM"
api PUT "/repos/$REPO/pulls/$PR_NUM/merge" \
    '{"merge_method":"merge","sha":"'"$COMMIT"'","commit_title":"Merge kernel sync to '"$NEW"'"}' >/dev/null \
    || die "merge failed"

git fetch -q origin main
git checkout -q main
git merge -q --ff-only origin/main || die "cannot fast-forward main after merge"

log "tagging v$APP_VERSION"
git tag -a "v$APP_VERSION" -m "Starveil $APP_VERSION: sing-box $NEW kernel"
git push "https://x-access-token:$GH_TOKEN@github.com/$REPO.git" \
    "refs/tags/v$APP_VERSION" >/dev/null 2>&1 || die "cannot push tag v$APP_VERSION"

# ---------------------------------------------------------------- release
log "waiting for Release v$APP_VERSION"
ASSETS=""
for _ in $(seq 1 120); do
    sleep 20
    ASSETS="$(api GET "/repos/$REPO/releases/tags/v$APP_VERSION" 2>/dev/null \
        | python3 -c 'import json,sys; print(len(json.load(sys.stdin).get("assets", [])))' 2>/dev/null || echo 0)"
    if [ "$ASSETS" -ge 4 ]; then break; fi
done
[ "$ASSETS" -ge 4 ] || die "Release v$APP_VERSION did not publish 3 APKs + SHA256SUMS"

# The merged feature branch has done its job. The fork's shipping branch stays:
# it is the patch source for the next sync.
log "deleting the merged Starveil branch $BRANCH"
git push "https://x-access-token:$GH_TOKEN@github.com/$REPO.git" \
    ":refs/heads/$BRANCH" >/dev/null 2>&1 || log "warning: remote branch $BRANCH not deleted"
git branch -d "$BRANCH" >/dev/null 2>&1 || true
git fetch -q --prune origin || true

notify "Starveil $APP_VERSION 已发布" "sing-box $NEW · 三 ABI Release 就绪" 4 "white_check_mark"
log "DONE: Starveil $APP_VERSION with sing-box $NEW is released"

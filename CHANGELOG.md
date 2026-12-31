# Changelog

All notable changes to this project are documented here.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).
Milestone N ships as `0.N.0`; `versionCode` is derived from it.

## [1.0.24] — 2026-12-31

### Fixed

- **SSH host editor — key vault round trip.** The host-edit form draft is now
  held by the view model, so navigating to the key vault to import a key and
  returning no longer clears the host fields or flips the login method back to
  password. When Key auth is selected, no key is chosen yet and exactly one key
  exists, the imported key is selected automatically. This fixes hosts that
  were saved with password authentication after importing a key, causing the
  connection to be rejected.

## [1.0.23] — 2026-12-31

### Fixed

- **SSH key import — Ed25519 PKCS#8.** PKCS#8 Ed25519 private keys (OID
  `1.3.101.112`) are accepted even when the security provider reports the
  algorithm name as the bare OID string; error messages for known OIDs show
  the algorithm name instead of a raw OID.
- **SSH terminal — CJK / IME input and rendering.** Every shell-channel write
  is serialized per runtime (keyboard/IME input, tmux attach, multiplexer
  probe/kill), removing the concurrent per-codepoint write race that could
  reorder or drop UTF-8 bytes. IME backspaces are counted by code point /
  grapheme cluster instead of UTF-16 units, `ComposeMode.deleteLastChar`
  removes a whole trailing grapheme cluster, and `TerminalEmulator.updateLine`
  treats the native `getCellRun` run length as a UTF-16 character count.
  Native `getCellRun` now bounds-checks its buffer and renders wide-character
  continuation cells safely.
- **SSH fixture tests.** The fixture client key is imported through
  `SshStore.importKey` so its public key and fingerprint match the private
  key, the loopback sshd fixture disables `PerSourcePenalties` so intentional
  failed-auth tests do not delay later connections, and `run-fixture.sh`
  reuses existing fixture keys.

### Verification

- Fire TV H-2 A-segment re-check: the CJK/IME defect found in A-1/A-8 is
  fixed in this release; A-2, A-3, A-4 (host-key mismatch block), A-5 and A-7
  passed. A-6 WebDAV was not executed (no trusted https test service), the
  A-4 update-trust path and Baidu/vivo IME matrices were not executed, B-2
  biometrics and B-3 DocumentsUI were not executed on Fire TV, and
  `arm64-v8a` / `x86_64` plus 16KB-page device installs were not executed
  (no devices).

## [1.0.22] — 2026-12-30

### Changed

- **z71 A — node control row and group headers.** The node-page control row is
  now unframed plain text: the left unit is the whole "group name · N nodes"
  plus chevron (44dp hit, 8% ink press pill with a 12dp corner), the
  manual / auto-fastest mode group is 88dp (44 + 44) with the selected tab in
  ink1 SemiBold and a 14×2dp theme-accent underline centred 6dp below the
  baseline, and the row has no overflow menu. Group headers render only in the
  all-groups state (never for a single group or while searching), use the
  shared `StarveilGroupHeading` with unit-labelled counts and the ⋮ menu, and
  keep 24dp control→header, 8dp header→card and 24dp between groups. Long
  names ellipsize on one line with counts and chevrons pinned; automatic
  fastest selection sweeps latency and persists the picked node.

- **z71 B — one line chevron.** Every chevron is the single `InlineChevron`
  (24 viewport, 2 stroke scaled to 1.5dp, 18dp ink box) optically centred on
  the adjacent text (≤0.5dp deviation); `⌄` means in-place expand/collapse and
  `›` means navigate, with a 180° 200ms rotation and RTL mirroring. Glyph
  arrows are gone from production code and strings; only the three declared
  exemptions (bottom-bar indicator, ring glyph, brand marks) remain.

- **z71 C — DNS five views.** The DNS log's five text-only radio tabs (All /
  Anomalies / Recent / Most / Slowest) span 16..344dp with 44dp hits and an
  accent underline; All and Anomalies are flat live-query lists (Anomalies
  filters only, never regroups), while Recent / Most / Slowest group by domain
  with unit-labelled counts and average latency; the anomaly empty state uses
  the shared `StarveilEmptyState` ("No anomalies" / "Recent lookups all
  resolved normally").

- **z71 D — diagnostics and inputs.** The diagnostics page drops the whole
  "this session" row (arrows and 0 B), the test input is a 52dp-min 16dp-corner
  light-fill hairline field on the same 16..344 line as the chip row with no
  redundant paste button (system long-press paste stays), and the warning
  triangle becomes the 1.5-stroke line icon in a 20dp box. Across the app,
  search, form and SSH inputs share one fill / hairline / no-hard-black-border
  spec.

- **z71 E — secondary title law (52 + 12).** Every secondary page and the
  seven terminal subpages now put the title in a 52dp top bar with the 12dp
  gap below it and a bare line back chevron; titles sit at x = 56 ± 1dp, back
  targets are ≥ 44dp, and all 42 leaf routes were measured with ≤ 1dp
  deviation.

- **z71 F — one empty state and SSH host CTA.** The SSH host empty state is
  one centred card with icon, title, subtitle and the single "Add first host"
  CTA (52dp accent capsule, card 16..344dp, 96dp below the title slot); the
  new-group action only appears when hosts exist. All handwritten empty states
  collapse into `StarveilEmptyState`, SSH group headings use the shared
  `StarveilGroupHeading` (13sp SemiBold, unit count, whole-row hit), and the
  SSH `>_` icon uses the 1.5 stroke in a 30dp bed.

- **z71 G1 — unified geometry.** Cards and dialogs now share a 20dp corner and
  bottom sheets use 28dp on the top corners only; primary and secondary buttons
  are 52dp capsules of the same height; search fields are 44dp capsules on the
  shared field fill; list rows use a 60dp minimum height; the keyboard/D-pad
  focus ring is a 2dp accent outline drawn 2dp outside the container with the
  container's own corner; SSH value text is 16sp; check badges are 20dp with a
  1.5-stroke mark; and every chevron is the shared 1.5-stroke line chevron.

- **z71 G2 — type scale and fonts closed.** Every production screen and
  component now uses the converged `StarveilType` roles (title 22, body 16,
  secondary 14, group heading 13, footnote 12; SemiBold/Regular) instead of
  bare sp values; all 22 Compose TextStyles name a bundled font family (the
  Glance widget's two TextStyles were given an explicit SansSerif family in
  K); the seven private group-label copies are gone and every
  list group heading is the shared `StarveilGroupHeading`; the token check now
  rejects any bare sp outside the typography table.

- **z71 G3 — component layer closed.** The shared components and icons carry
  no bare dp literals; theme colour values are single unique tokens
  (`PaletteHex`), with a duplicate-colour check in the token task; all 60
  dialogs and 14 sheets go through `StarveilDialog` (20dp corners) and
  `StarveilSheet` (28dp top corners, square bottom); and the 703-line
  `SshComponents.kt` is split into eight focused files of at most 200 lines.

- **z71 H1 — terminal accent follows the theme.** The terminal cursor, prompt,
  key-bar indicator and armed keys, SFTP transfer progress and Forward selected
  segment now all read the app's theme accent token (light/dark/pure-black
  schemes keep their surfaces and semantics); the terminal scheme tables no
  longer pin a mist-purple accent, and switching the theme recolors an open
  terminal page immediately without resetting the page state or connection.

- **z71 H2 — SFTP rename and delete entries.** Both folders and files now open
  the action menu from a long press or the row-end overflow button (open /
  download, rename, delete); rename is prefilled with the current name, delete
  asks for a second confirmation naming the full remote path, and success
  notices appear in the page snackbar while failures show their reason inline.

- **z71 H3 — scenes delete icon.** The scene delete action uses the app's own
  24-viewport, 1.5-stroke line icon in a 20dp box with the semantic red token;
  all remaining Material filled icon imports and usages are gone from the app
  (only a bottom-bar selected state would be exempt, and none currently uses
  them).

- **z71 I1 — long text stays on one line.** Node group and subscription names,
  SSH host names and addresses, key names and metadata, saved commands, SFTP
  file names and breadcrumbs, DNS domains, rule names, scene names and the
  terminal top-bar title now ellipsize on one line: names keep a tail ellipsis,
  address/path-like text keeps both ends with a middle ellipsis, and trailing
  counts, chevrons, overflow menus, switches, latency values and status dots
  stay pinned without growing the row height.

- **z71 I2 — fixed-height text containers can grow.** The 143 call sites that
  pinned buttons and text containers to a literal 52dp height (plus search
  fields, control rows, SSH fields, the shell top bar, terminal tool buttons
  and group headings) now use `heightIn(min = ...)` with the existing height
  tokens, so text no longer clips half a glyph at fontScale 2.0 while the 1.0
  geometry stays on the same token. Pure graphics, dividers, rings, key bars
  and skeletons keep their fixed heights.

- **z71 J1 — one icon system.** Every non-brand, non-filled glyph in
  `StarveilIcons` now uses the single 1.5 stroke (brand marks `Star`/`GitHub`
  and the solid `StarFilled` are the declared exemptions), six unused icons
  (Clock, Grid, Moon, Home, Calendar, Wave) are deleted, and icon containers
  collapse to three tiers — 18dp inline, 20dp row-end, 24dp standalone — with
  the F2 30dp row-front bed, 40dp icon bed and in-swatch check declared as
  exemptions; legacy 16/22/28/36/38 tokens are gone.

- **z71 J2 — feedback instead of silence.** Terminal disconnect and paste
  failures now report through the page snackbar (paste success stays quiet,
  disconnect success says "Disconnected"); encrypted sync shows a themed
  linear progress bar with the current stage label while busy, and busy
  WebDAV/backup rows answer taps with a "syncing" notice instead of swallowing
  them; copying the local API token in Settings confirms with a "Copied"
  snackbar; and the dead font-family row in terminal settings is deleted.

- **z71 J3 — P2/P3 sweep.** The home-screen widget resolves the pure-black
  surface (#000000) and dark tokens from the same palettes as the app; the
  command-row overflow menu reads its surface, text and selected ink from
  palette tokens across all five theme colours plus dark and pure black; SFTP
  breadcrumbs scroll horizontally and auto-scroll the current directory into
  view at depth; golden visual regression tolerance is tightened from 2% to
  0.2% with updated baselines; 73 dead token definitions (53 spacing, 17
  terminal theme, 3 palette) plus 5 legacy icon tiers are removed; the
  cold-start window background matches the first frame (#F2F2F7 light,
  #121214 dark, #000000 pure black) with no grey flash; and every group count
  string carries its unit.

- **z71 K — anti-regression ratchets.** CI now runs eight zero-tolerance
  design guards (`scripts/design-ratchet.py`) with a fixture test proving
  each turns red on a deliberate violation: glyph arrows used as icons, bare
  sp, bare dp (the per-file exemption list is deleted and the remaining 13
  files' literals are named `StarveilSpacing` tokens), hardcoded theme hex,
  `TextStyle` without `fontFamily` (including the Glance widget styles), raw
  Material 3 dialog/sheet calls, duplicate colour token definitions, and
  Material filled icons (with a hardcoded bottom-bar-selected allowlist).
  `uiTokenCheck`'s radius ratchet is tightened by removing the two now-clean
  radius entries; no existing threshold is relaxed.

## [1.0.21] — 2026-12-29

### Added

- **SSH device pairing (phase 2, segment M).** The Sync page now has a
  **Device pairing** entry that pairs a new device over the encrypted WebDAV
  channel only (direct LAN pairing is not offered). The old device shows a QR
  code (temporary X25519 public key, device name, WebDAV URL and pairing object
  id, nonce, 5-minute expiry) or a 26-character Crockford base32 manual code
  with one check character; neither contains WebDAV credentials, the sync
  passphrase or the VMK. The new device scans the QR code (camera permission is
  requested on demand; a denial or missing camera falls back to the manual
  code), enters or confirms the WebDAV URL and username/password and must pass
  a connection test before continuing. The old device polls the pairing object
  every 3 seconds while the page is in the foreground and requires a manual
  approval showing the new device's name and a 6-digit confirmation code
  derived from both public keys and the nonce; only then is the VMK delivered
  in a sealed box, the new device registered and sync pulled. Expired offers,
  replayed or mismatched responses, racing joiners and tampered ciphertexts
  are rejected, and pairing objects are deleted on completion or expiry.
  Manual-code entry reveals nothing about whether an object exists and is rate
  limited after repeated failures. S3-compatible object storage is evaluated in
  `docs/evidence/ssh/M/s3-evaluation.md` and not implemented.

## [1.0.20] — 2026-12-29

### Added

- **SSH port forwarding (phase 2, segment L).** The terminal overflow menu now
  has a **Forwarding** action opening a per-host rule page for local (`-L`),
  remote (`-R`) and dynamic SOCKS5 (`-D`) forwarding. Rules are stored in a new
  `ssh_forward_rule` table (database migration 2→3 with a pre-migration
  backup) and sync with `schema_ver=3` (the rule carries no credentials).
  Rules start automatically when the session connects, stop on disconnect and
  restart on reconnect when enabled; a port already in use names the rule and
  address, and a server-rejected remote forward shows the `GatewayPorts` fix
  hint. Forwarding binds `127.0.0.1` by default; LAN binding needs an explicit
  warning switch and a local confirmation — an imported LAN intent is degraded
  to loopback-only until confirmed on this device, and the merge report lists
  it as a pending security decision. Agent and X11 forwarding remain disabled.

## [1.0.19] — 2026-12-29

### Added

- **SSH SFTP files (phase 2, segment K).** The terminal overflow menu now has
  a **Files** action that opens an SFTP page on the existing authenticated
  connection (new channel, no re-authentication). The page lists folders first
  with size and modification time, supports breadcrumbs, entering folders and
  going up, hidden-file toggle, SAF multi-select upload and SAF save download
  with byte/percent progress and cancel, overwrite confirmation, new folder,
  rename and delete with full path confirmation, and explicit permission/path
  errors. Large transfers keep the SSH foreground-service notification updated
  with progress; a dropped connection fails explicitly and never pretends to
  resume (this version has no resume; the help page states it).

## [1.0.18] — 2026-12-29

### Added

- **SSH jump chain (phase 2, segment J).** Hosts can now route through up to
  three existing hosts as jump hosts (`jump_chain_json` column, database
  migration 1→2 with a pre-migration backup, sync `schema_ver=2`). Each hop
  verifies its own host key and authenticates separately (dialogs name the
  hop); the first hop follows the device route setting while later hops use
  direct-tcpip inside the tunnel. Any failure names the hop and step without
  changing the route, the terminal subtitle shows `Via <hops> · <route>`, and
  a deleted jump host blocks before dial with a shortcut to edit the host.

## [1.0.17] — 2026-12-29

### Added

- **SSH specific-node route (phase 2, segment I).** Hosts can now choose
  **Specific node** as their route. The editor unlocks the route with a
  grouped node picker (counts, selected tick, unavailable notice), the
  terminal subtitle shows `Specific node · <name>`, and preflight reports a
  deleted/renamed/ambiguous node or a node added while the proxy is running
  (with **Restart proxy and connect**) before any dial — it never falls back
  to direct. The running kernel config now carries `ssh-node-<hash>` users
  and `auth_user` rules for every available node inside the single `ssh-in`
  inbound, with hostnames resolved remotely by the proxy.

## [1.0.16] — 2026-12-28

### Added

- **SSH terminal (phase 1, now on by default).** The More page opens with a
  Remote tools group holding **SSH terminal** and **Encrypted sync**.
- **Chinese direct input.** Terminal typing accepts Chinese IME composition
  with the candidate bar alongside the key bar (standard / tmux / minimal
  presets, paged keys, sticky Ctrl/Alt), without losing keys to the IME.
- **Keep-alive, reconnect and tmux.** Foreground and background keep-alive
  probes with 1/2/4/8/15/30/60 s backoff and jitter, host-key verification,
  and tmux/screen session persistence (`tmux new-session -A -s <name>`).
- **Key vault.** Ed25519 key generation and import, passphrase + biometric
  unlock, per-host credential binding, and Keystore-wrapped secrets.
- **Encrypted sync (P0 + P1).** Passphrase-encrypted export/import (P0) plus
  WebDAV sync with merge, conflict recovery, old-version retention and device
  revocation (P1); sync runs automatically when the app returns to the
  foreground and is debounced while editing.

## [1.0.15] — 2026-12-26

### Added

- **Unified secondary-page scaffold (A).** All secondary routes now share a
  52 dp top bar with the first element 12 dp below the title slot (measured
  1.0/2.0), while primary pages keep their 56 dp bar and 20/8/24/12 rhythm.
  The profile editor's Cancel action and large-font title row follow the same
  spacing, with new layout tokens `secondaryTopBarHeight` and
  `secondaryTitleToContent`.
- **Compressed node page header with one control bar (B).** The node page
  header is down to ~96 dp at 1.0: search moved into the top-bar magnifier
  (expanding keeps the filter button), and one two-container control bar
  replaces the old group tabs, caption and auto card — a light group capsule
  (name + unit count + 12 dp arrow) on the left and a joined, equal-width
  Manual / Auto fastest segmented control on the right, 40 dp visual height
  in 48 dp targets, 12 dp minimum gap, no dividers. Group management
  (rename, delete, refresh, new group) lives in the capsule menu and per-row
  ⋮ menu; deleting the current group falls back to Ungrouped + Manual. Three
  nodes fit fully above the dock at 360×800.
- **DNS log grouped into five views (C).** All, Anomaly, Recent, Most and
  Slowest share the same by-domain grouping (only filter and sort differ);
  Recent is the same grouping by latest time and expands to the latest five
  raw rows only. The five plain-text tabs use 16 dp ink gaps with a 20 dp
  wider split between Anomaly and Recent, a 2 dp theme underline equal to the
  selected label's ink width, 48 dp non-overlapping targets, and horizontal
  scrolling when needed. Copy, clear and export stay in the top-bar ⋮ menu.
- **Subscription sheets open fully expanded (D).** The group ⋮ sheet and the
  other bottom sheets skip the half-expanded state, pad by the navigation
  bar inset plus 16 dp, and pin destructive/last rows above the gesture area;
  long content scrolls while dropdowns and dialogs scroll their body instead
  of clipping.
- **README screenshots for 1.0.15 (G).** All six existing screenshots were
  regenerated from the current UI and two new ones added (DNS log and More),
  with updated captions, alts and version note; the generator lives under
  `docs/readme-screenshots/`.

### Fixed

- **Action height, ripple clipping and ellipsis audit (E).** `PillAction`
  now has its own 36 dp token while chips stay at 40 dp; `visualRippleClip`
  clips drawing only to each control's real visual height so the 48 dp touch
  target is never cut; the Glance widget ellipsizes long lines itself; and
  the P1/P2 sweep fixes per-app target wrapping (including zh-Hant at 2.0
  and narrow screens), the rule-editor large-font title, entry-row value
  measurement with tabular digits, and the anomaly sort order.
- **Accessibility rescan fixes.** DNS view tabs and domain rows plus the
  segmented control now expose a selectable group and a visible focus ring,
  with the custom-rule order disc naming unified and the TalkBack/hardcoded
  string denominators reconciled in the final rescan.

## [1.0.14] — 2026-12-25

### Added

- **DNS log grouped into five views (E1, E0 branch ③).** The DNS log page now
  groups lookups by hostname in the last hour across five views (All, Anomaly,
  Recent, Most, Slowest), with an expandable summary bar (left conclusion, right
  weighted average, chevron) and a two-line row (host + average; count ·
  slowest · last time) that expands in place to the three non-cached cells and
  the latest ten samples. Copy / clear / export (text and JSON) live in the top
  bar ⋯ menu; the five labels are plain text with a theme underline and 48dp
  targets, scrolling horizontally at 2.0. Because the kernel exposes no
  structured query records (resolver, cache, fallback, misrouting are not
  recorded), the page states “Probe sampling — not real queries.” and
  “Resolver, cache, fallback and misrouting are not recorded.”, hides the
  missing fields and judges anomalies by slow (≥400 ms) alone.
- **Rule order discs and the fallback ∞ disc (F2).** Custom rules drop the `#`
  prefix: the match-priority number sits in a neutral Ø28dp disc (13sp
  SemiBold tabular, 11sp at three digits, scaling with font size up to Ø36).
  Unmatched traffic occupies the same column with a transparent dashed ∞ disc
  (8dp ink, `ink2`, 1dp dash 3/2) and announces “Fallback” / “兜底” to TalkBack.
- **Short units on every count (F3, D2).** The six rules index rows read
  `N packs / N apps / N rules / N rules / N sites / N entries` (zh `个/条`,
  zh-Hant `個/條`, singular at 1), right-aligned with tabular figures and never
  ellipsized; node group headers and chips, scan counters, per-app headers,
  diagnostics summary, batch latency and flow footer counts carry their units
  too (102 count strings audited in `f-count-audit.tsv`).

### Changed

- **Spacing ruler (D1).** Four tokens now own the vertical rhythm on every
  secondary page and Hub: title slot → content 20dp, group label → card 8dp,
  card → footnote 8dp, footnote → next group label 16dp (no-footnote 24dp),
  control stack 12dp; `StarveilGroupHeader` no longer carries outer margins.
- **Group counts beside the name with units (D2).** Subscription and local
  group headers keep their count on the same line with a unit and a 96dp
  minimum name width; node chips read `All 3 nodes` / `<domain> 2 nodes`.
- **Rules fallback is a read-only card (F1).** The unmatched-traffic dead page
  and its chevron are gone: the fallback is a standalone card with no switch
  and no tap target, its value follows the active mode (Proxy / Direct), its
  subtitle reads “Matches no rule”, and a footnote names the current mode and
  the one place to change it (the Mode group on Rules).
- **Period law across the app (F4).** Inline row subtitles no longer end with a
  full stop; group footnotes always do. All 1,244 production string call sites
  were classified (47 subtitles, 30 footnotes, 1,167 others) in
  `f-strings-audit.tsv`; the mode subtitles read uniformly without periods and
  the three fallback footnotes with them.
- **Switch off state is borderless (C1, real device).** The 1dp inner stroke is
  removed; the off track is a solid `#E9E9EA` / `#39393D` fill with the white
  ball and its shadow no longer clipped by the 32dp capsule (shadow bottom
  32.5dp; P2 shadow fix).
- **Chip ripples clip to the visual capsule (C2, real device).** Ripples stay
  inside the chip's rounded bounds (40dp visual height, 48dp touch target)
  instead of filling the whole touch target.
- **Top bar actions align to the content edge (C3, real device).** Back, pills,
  icons and the ⋯ menu end on the same 16dp content edge on every page.
- **Large-type fixes (A1–A4).** Hub row subtitles keep four lines at 1.0/1.3/
  1.5; per-app targets wrap in full (third row when wider than 164dp) while the
  package column keeps 120dp; ProfileEditor's own top bar moves Cancel below the
  title at ≥1.5; Welcome body and title wrap in full at 1.3 and 2.0 with the CTA
  pinned at the bottom.
- **RTL double mirroring fixed (B3).** Segmented, NavBar and SwipeDeleteRow keep
  a single direction-aware offset; the delete action and label sit inside the
  revealed zone in RTL. Back (4) and Chevron (7) auto-mirroring sites recounted
  unchanged.
- **EntryRow value min width (B2, P2).** EntryRow measures its value text so an
  8-digit or long localised value is never ellipsized at 2.0, while the title
  yields width but keeps 120dp.

### Fixed

- **Silent single-line clipping (B1).** Every visible `maxLines = 1` text now
  carries `TextOverflow.Ellipsis` (or is one of the documented measurement /
  Glance / numeric-pill exemptions); the full 96-site final audit is in the
  1.0.14-g evidence.

## [1.0.13] — 2026-12-25

### Fixed

- **Logs large-font content vanishing (R-01, A).** `LogLevelChipsScrolling`
  no longer lets its two fade overlays stretch the outer Box with
  `fillMaxHeight()`; the overlays now live in a `matchParentSize()` layer so
  the five content states (loading, empty, logs, error, no-match) keep their
  height at 1.0/1.3/1.5/2.0. The selected level chip scrolls back into view
  after a font-scale change.
- **2.0 readability cluster (R-02 / R-03 / R-04, B).** Matcher tiles grow
  with their labels and share one row height with two-line wrapping; the top
  bar at ≥1.5 moves title and actions onto two rows with the full action set
  visible and tappable; primary labels across Connections filters, Doctor
  rows, example chips, per-app rows, More rows, add-panel tiles, entry rows
  and the seven protocol avatars wrap or ellipsize visibly instead of
  clipping.
- **RTL correctness (R-05 / R-06, C).** Rule notation display wraps the
  notation token in LRI/PDI bidi isolates (value right of action in RTL,
  leading star and tail preserved under truncation, footnote `*.` isolated
  with a non-breaking space in all three locales) while stored notation and
  `encode()` are unchanged. Back, Chevron, External and Swap icons mirror
  automatically in RTL; vertical arrows stay unmirrored and already-mirrored
  components are untouched.
- **Polish (R-07 / R-08 / R-09, D).** At fontScale ≥1.5 the pure-black
  appearance row stacks vertically and shows both option labels in full with
  word-boundary wrapping (no mid-word break); the switch clips its press
  ripple to the 52×32 capsule while keeping the focus ring and white-ball
  shadow; the fallback explanation merges the duplicated description and
  hint into one parameterised sentence naming the current value and where to
  change it, in all three locales.

## [1.0.12] — 2026-12-24

### Added

- **Launcher icon at 68% (A).** The adaptive foreground geometry was reduced
  from a 64-unit ring to a Ø49 ring on the 108 canvas (stroke 8, inner Ø33,
  star Ø28, cutout Ø12), leaving 16% breathing room per side. Legacy/composite
  100-unit assets were scaled proportionally (Ø45.4 ring, stroke 7.4, star
  Ø25.9, cutout Ø11.1); all mipmap densities, round icons, the monochrome
  silhouette (unified white) and the in-app mark were regenerated from the
  same vectors, and the 48px composite sampling was added to the icon script.
- **Node page ⋮ consolidation and star ink box (B).** The top-bar ⋮ and the
  group-tab ⋮ were removed; “New group” now lives in the ＋ add panel and the
  group menu is carried by the active caption or each section header. Node
  rows dropped their ⋮: long-press or the D-pad Menu key opens the same row
  menu (seven items, TalkBack custom actions kept, subscription nodes remain
  swipe-undeletable and TalkBack-delete-free). The trailing cluster is now
  90dp (star 34 + pill 56), the name column grew to 150dp, and the star hit
  target extends to 48dp (RTL mirrored) while the pill keeps a 42×48 effective
  zone. `StarOutline` is inset so filled and outline stars share one ink box.
- **Rules page one ruler (C).** The rules page is now a mode card, a rule-set
  card and six equal index rows with right-column grey values and no
  sublines. Rule market, per-app, configured rules, your rules, site locks and
  recent flow open dedicated secondary pages (`rules/effective`,
  `rules/custom`, `rules/site-locks`, `rules/fallback`, flow) inside the
  `rules_tab` graph with shared view models; empty categories are hidden,
  custom rules keep swipe-delete/undo/focus and long-press menu, site locks
  keep the short dialog, and recent flow gained four result-filter chips plus
  a “latest 100 only” footer and distinct no-records/no-match empty states.
- **Wildcard notation for custom rules (D).** Rule display maps to `*.value`,
  `value`, `*value*` and CIDR notation without adding matcher kinds; the rule
  row shows only the notation plus “action · N hits” (thousands-formatted),
  with full type/value available to TalkBack and the full-name dialog. The
  editor strips leading `*.` / surrounding `*` on save, previews the stored
  notation live, and adds the “*. includes the domain itself” footnote.
- **Accessibility and large-type pass (E).** Pure-black appearance previews
  give each option an 84dp column with full-width wrapping labels and a 48dp
  selectable target (disabled state uses the disabled token while keeping
  selection semantics). Landscape home clamps the ring top and steps the ring
  diameter down (floor Ø96) so the name row never overlaps the handle area;
  portrait geometry is unchanged. Fixed-height text containers were swept:
  group headers compute height from the measured line height (46dp at 1.0),
  log rows and filter chips adapt/scroll at large font scales, entry rows
  ellipsize the value at 118dp with a 120dp title floor, and
  `SegmentedSubline` allocates widths by role (dropping the target segment to
  a second line first) across the twelve verified surfaces at 1.0/1.3/2.0.
- **Contrast and icon audit (F).** Off switches keep the grey track and white
  knob and gain a 1dp inner edge stroke (`swOffEdge`: #7A7A80 light, #8E8E93
  dark/pure black) with contrast assertions against all four surfaces; the
  edge fades with the track animation and is absent when on. The More page
  icons and other neutral glyphs were audited to stay un-tinted; only signal
  layers (ring, selection, underline, favourite star, switch, links, focus)
  take accent colour. `ink3` usage was audited item by item.
- **Disconnect leak announcements and focus fixes (G).** Every disconnect
  through `ConnectionController` now publishes a sequenced event on a
  non-suspending `SharedFlow` (buffer 8, drop-oldest); the dashboard counts
  and announces a failed blocking start once for every entry point (dashboard,
  notification, tile, widget, automation), including after a user cancel, and
  restart only publishes a final failed block. The home info sheet scrim is a
  labelled Close button with the last traversal index, its focus ring is
  clipped to the visible area above the sheet, initial focus lands on the
  sheet's first control (or the scrim when none), and the last sheet control
  chains Down/Next to the scrim. The node-picker latency pill now has a 48dp
  touch height.

## [1.0.11] — 2026-12-24
## [1.0.11] — 2026-12-24

### Added

- **Design-ruler cleanup (A).** Solid keys now follow one clickability ruler:
  confirm buttons use `accentStrong` with white text, destructive actions use
  `err` solid, secondary actions use `segBg`; dialog actions are equal-split
  solid keys with a single-exit close button; three-action groups (delete)
  keep their own layout. Chips, GroupTabs, MatcherTiles and protocol cells use
  the solid selected state with white ink; Segmented pills gained a card/raised
  surface with a 1dp stroke and light shadow plus an RTL offset helper.
  `accentStrong` is a palette token (the `selInk` tier in every mode, with the
  custom-theme correction) and `ContrastTest` asserts white on `accentStrong`
  ≥4.5, destructive ≥4.5 and disabled on `segBg` ≥3.0. Standalone text actions
  use `StarveilPillAction` (36dp capsule, 48dp touch); row-inline and header
  secondary actions remain text with a judgement table. The disabled token
  deepened to `#7A7A80`.
- **Tail-favoured middle ellipsis (B).** Long names keep the tail instead of
  the head: `MiddleEllipsisText` balances the visible characters toward the
  end, so same-prefix node names stay distinguishable. Width tests pin the
  keep counts and home/info-sheet node-name ellipsis is declared unchanged.
- **Short delete labels and labelled pure-black previews (C).** Row menus and
  delete confirmations use the short label “Delete node” / “Delete”; the
  pure-black appearance previews carry their mode label in every theme.
- **App icon A' (D).** The launcher icon is now a solid mist-purple field with
  a white ring and star; adaptive foreground, monochrome and all mipmap sizes
  were regenerated from the same vectors.
- **P1 accessibility and interaction pass (E).** Thirteen groups:
  - Subscription nodes cannot be swiped or TalkBack-deleted (menu delete stays;
    manual nodes keep the custom TalkBack action).
  - First-show stagger is gated at list first composition (skeleton-first paths
    and scrolling/filtering/refresh/back never replay it); zero-height
    expansions fade/translate without a height jump.
  - Swipe-delete keeps the row collapsed, plays a 300ms ghost collapse, counts
    the undo Snackbar from the hard-delete entry, and clears ghosts on page
    switch/recycle; a second delete replaces the first ghost.
  - Kernel real failures are announced once; user cancellation suppresses
    announcements for that cycle.
  - Eleven bottom sheets recorded open/drag/close; long-text and loading/cold
    start evidence captured.
  - Switch/select semantics: `toggleable` with checked state, labelled rule
    switches, `MatcherTile` selectable groups.
  - D-pad focus is always visible (accent ring arc along the outer edge, radius
    +4dp, stroke 2dp, busy ring focusable, disabled not); focus-ring ordering
    before focusable modifiers fixed across every component and list row.
  - RTL mirroring for segmented pills, node-row star/⋮ hit zones and NavHost
    push offset.
  - Large type: EntryRow/latency pill/segmented/switch rows grow from minimum
    heights; twelve surfaces verified at 1.0/1.3/2.0 with no clipping or
    overlap (latency pill number may ellipsize at 1.3/2.0, declared).
  - 48dp touch targets: latency pill keeps retest click with star/⋮ priority
    and a 28×48 middle effective target; Snackbar undo ≥48dp; home node-name
    row visual height 44dp with a 48dp transparent overlay.
  - Contrast: group-tab counts use pure white on `accentStrong`, disabled
    titles use the disabled token, and `ContrastTest` covers the table.
  - Landscape home: ring diameter shrinks to `min(220dp, height × 0.52)` with
    the centre at 42% of the height; portrait geometry unchanged; footprints
    parameterised.
  - Reduced-motion spinner: a static 270° arc with the gap on top at animator
    scale 0, loading semantics kept; the four spinner sites share
    `StarveilSpinner`.
- **Bare-row cleanup (F).** The “Rules configured” row now expands into the
  five counted categories (preset rules, rule packs, site locks, enabled self
  rules, per-app routes), listing failed packs and disabled rules in grey as
  “Not counted”; counted items equal the “N system · M of yours” subline and
  `RulesViewModel.effectiveRuleCount` uses the same formula. The “Everything
  else” fallback row expands into a mode-aware sentence (proxy/direct) while
  keeping its final destination always visible and staying undeletable.
  Site-lock rows edit on the body tap as a single merged TalkBack action
  (domains + node), with the ⋮ button an independent 48dp sibling. The dead
  `ValueRow` was removed, `StarveilEntryRow.onClick` is now mandatory (no
  readout rows can be built from it), and the auto-fastest card keeps its
  whole-card click without an arrow.

## [1.0.10] — 2026-12-23

### Added

- **Motion ruler (M1) and nine animation scenes (M2).** Every animation in the
  app now names a token in `Motion`: durations (press 80, accept 100, micro
  120, colorSync 150, short 200, medium 300, long 450, loop 1200), three
  curves (enter / exit / standard), two springs (`springStar`,
  `springReturn`), list stagger `min(index × 25, 100) ms`, press scales, and
  the rule that every exit is the matching enter × 0.7. `motionTokenCheck`
  enforces the ruler in CI: no bare `durationMillis`, `tween(`, `spring(`,
  easing literals or animation-use `delay(`, and no `animate*AsState`,
  `AnimatedVisibility`, `Crossfade`, `animateItem`, `animateScrollBy`,
  `animateScrollToItem`, `Animatable.animateTo` or `infiniteRepeatable`
  without an explicit `Motion` spec. Nine scenes are wired: tab cut with
  sliding 18×2dp underline, 11 bottom sheets, secondary push/pop with
  predictive back, favourite FLIP + placement, ring accept/connecting
  arc/pulse/halo settle, switch and chip sync, anchored ⋮ menus,
  toast/snackbar in/out/replace, and first-show list stagger.
- **Four states across twelve surfaces (S1).** Empty states use a neutral
  line icon, one sentence and pinned actions (nodes add/import, picker
  add/close, rules new/market, connections one line, logs refresh, scenes
  create; settings/per-app/chain declared as always-content). Loading uses
  static skeletons with matching geometry; cached content stays visible with
  a reserved 2dp top progress line; no fake empty state on cold start. Errors
  are inline bars with a retry action that disables while retrying, keeping
  cached rows. Long names use single-line middle ellipsis in a 116dp column;
  sublines are structured segments (primary segment kept first); row heights
  grow from 72dp so fontScale 1.3 stays single-line.
- **Swipe-to-delete and long-press row menus (G1).** Manual nodes, self-made
  rules and scenes can be swiped left 1:1 to reveal a red delete zone; release
  at ≥72dp deletes, shorter travel springs back, diagonals over 30° scroll.
  Delete is immediate with a full snapshot (entity, favourite/group/scene
  targets, app-rule and latency references) and an undo Snackbar for at most
  5s from entry completion; undo restores original index, references, id and
  selection (without auto-reconnecting), and later edits inside the window
  are overridden by the snapshot with a Snackbar note. A second delete voids
  the first snapshot and replaces the Snackbar. Long-press opens the existing
  row menu (Edit first, right-aligned, system timeout, one haptic tier,
  0.98/`micro` press). TalkBack gets a custom Delete action, announces
  “Deleted X”, moves focus to the next/previous row or the empty-state title,
  and returns focus to the restored row after undo.
- **Accessibility (A1).** Reduced motion (`ANIMATOR_DURATION_SCALE == 0`)
  turns every token duration to zero, disables translation/overshoot/
  stagger/pulse, freezes the connecting arc and skeleton, and turns the top
  progress line into a static 35% bar; `0 < scale < 1` scales durations and
  `scale > 1` is capped at 2×. Large type is verified at 1.3 and 2.0 (rows
  grow, sheets scroll, chips stay equal-width with an 11sp floor). Touch
  targets are at least 48dp: star/⋮ extend over the pill with priority over
  it, chips have a 48dp hit row around a 36dp capsule, switch rows are 56dp
  whole-row targets, and every dock item is ≥48dp. A new `disabled` colour
  token and placeholder colours meet the declared ≥3:1 floor; the contrast
  test covers light/dark/pure-black × five presets + the custom worst case
  (`#CB30E0` → `#B245C1`). Switches, radios and the favourite star announce
  state; the ring announces connected/disconnected/failed once; sheets take
  focus on open and return it to the trigger on close; D-pad focus order
  follows visual order with a visible focus ring; swipe-delete, dock
  underline and menu anchoring mirror in RTL; landscape scrolls without
  overlap.
- **Z15–Z18 polish.** Equal-width chips with auto-shrink to the 11sp floor;
  measured 116dp name column with middle ellipsis; country-code badge;
  variable fonts (Noto SC/TC plus Inter/JetBrains Mono); preview-only custom
  theme sheet with corrupt-value fallback; unified radio mark (10dp dot,
  15sp label); 11-sheet state list; v3 dark tokens and `selInk` links;
  semantic latency pill; saturation drag; ring first-frame fix; favourite
  follow; pure-black previews; About row 56.

### Changed

- **Motion tokens are now the only animation source.** List placement,
  swipe collapse and sheet/secondary transitions use `Motion` tokens; exit
  durations are derived from enter × 0.7. `Motion.loop`/`linear` are reserved
  for the connecting arc and power pulse, and `Motion.long` for the ring
  halo settle; the top progress and refresh spin use `Motion.standard`.
- **Snackbar/toast replacement.** A new snackbar dismisses the current one
  before showing (the old undo settles); `Indefinite` is never rewritten to
  5s. Undo snackbars last at most 5s from entry completion.
- **Reduced-motion fallbacks** replace the previous partial handling: no
  fade exception, static skeleton, static top progress bar that draws nothing
  while `visible=false`, and the ring stays on its status word.
- **Disabled controls** use the new `StarveilColors.disabled` token with a
  white switch ball on a grey track instead of lowering whole-component
  alpha; text fields have explicit placeholder/disabled colours.

### Fixed

- **Connection cancel no longer reports a failure.** `DashboardScreen`
  announces a failed connection only when the real failure counter increments;
  a user cancel stays silent and a real failure announces once. The ring’s
  duplicate `liveRegion` announcement was removed.
- **List stagger is actually wired** to the first show of Nodes, Rules and
  Scenes (first show only; returning, filtering, refreshing and
  skeleton-to-content do not replay), capped at 100ms.
- **Motion ratchet blind spots closed:** `animateScrollBy`,
  `animateScrollToItem`, `Animatable` and `infiniteRepeatable` are checked;
  `LazyListFollow` and the Profiles refresh spin use Motion tokens.
- **Inline error retry** on node import/refresh, scenes save/delete/move and
  subscription refresh/import (mapped into Nodes); the rule-market pack
  failure retries in place.
- **Displacement fade** is judged by the global list index (not the local
  section index) for the node picker.
- **Scene delete icon** now uses `ink2` in dark themes (contrast), and the
  long-press rule menu anchors to the row’s end edge instead of the ⋮ box.

## [1.0.9] — 2026-12-22

### Changed

- **Z13: the whole app on one cool-grey + theme-colour design system.** The
  palette is Apple cool grey (light `#F2F2F7` / card `#FFFFFF` / ink `#1C1C1E`,
  dark `#121214`, pure black `#000000`), with five low-saturation theme
  colours (ink blue, mist purple — the default, moss green, clay, graphite)
  selectable in Settings, applied instantly app-wide and persisted. The theme
  colour only marks the ring's power glyph and arcs, the dock underline,
  selected rows and pills, the favourite star, links and focus rings; neutral
  colours cover ≥95% of every screen. The platform accent `#0B57D0`, the hub's
  four colours and the 47 old colour aliases are retired. A converged type
  scale (15 roles, weights 400/500/600, tabular numerals), radius tokens
  (card 20, sheet 28, dialog 20, menu 14, field 12, chip capsule), an 8dp
  spacing grid, and Material's 15 colour slots mapped explicitly. Every switch
  is the soft-ink track with a hollow off state (52×32); Toasts are gone for
  snackbars; 18 AlertDialogs, 10 bottom sheets and the menus share one shape.
- **Tab switch is a cut, not a cross-fade.** `Enter/ExitTransition.None`
  between tabs, each page announces its route through `TabSwitchCoordinator`
  so title, dock selection, background wash and page pixels change on the
  same frame; the dock word colour is instant and only the 18×2dp underline
  slides (150 ms). Secondary pushes keep a 150 ms fade. The top bar slot is
  56dp + status bar on all four tabs (home empty), and cold start no longer
  flashes a "Home" title.
- **Dock:** 13sp labels, selected ink/600, unselected ink2 at full alpha,
  18×2dp theme-colour underline centred under the word, 38dp fade mask that
  never intercepts touches, 66dp height.
- **Home node-name row:** the name is centred with a middle ellipsis, fading
  thin rules and 12dp diamonds at 12dp from the text, clamped to
  `clamp(name + 88dp, 160dp, 328dp)`; the latency line sits on the ring axis
  in 12.5sp graded colour (neutral 「—」 when unknown), and when disconnected
  shows no latency text and no placeholder while keeping the fixed line
  height. The ring stays Ø220 / centre 42% / 32dp gap.
- **Node row:** single-line name with a middle ellipsis, protocol subline,
  72dp card, fixed 124dp trailing cluster (star + 56dp pill + overflow);
  selected rows get the theme 10% bed and a solid pill, unselected an outlined
  pill. The star and overflow button each own a 48×48dp touch target that
  extends over the pill's edges without a double hit.
- **Secondary pages:** 20sp title on the 56dp bar, ink back arrow, no dock,
  20dp card radius without shadow.
- **Design-token ratchet in CI:** `uiTokenCheck` now also covers radius and
  alpha literals and retired aliases, each count only allowed to decrease
  (`tools/ui-ratchet-baseline.properties`).

### Fixed

- **Home halo** is a single-colour gradient of the theme accent (the same
  .28/.24/.16 alpha layers), so switching the five themes changes it in sync;
  the brand gradient now lives only on the app icon and the About mark.
- **Disconnected home** keeps the node name visible without a duplicate state
  word; the latency pill is neutral when unknown and red only on a real
  timeout; disconnected/loading ring power uses ink2, connecting/connected the
  theme colour.

## [1.0.8] — 2026-12-21

### Changed

- **Home Z12.1 (minimal: one ring + swipe-up info layer).** The home page is
  now the Ø220 ring (61% of a 360dp width, centre at 42% of the available
  height) with a Ø256 halo (extra radius 18dp; blue .28 / violet .24 / pink .16,
  disconnected zero, connecting pulse swing ≤ .08) and its power icon + state
  word, a 32dp-below node-name row with fading 1dp rules and 4dp diamonds
  (middle-ellipsis keeping the tail, graded latency, 「未连接」 / 「未选择节点」 /
  「—」), a 36×4 handle, and a text-only four-tab bottom bar. The title row,
  data panel (node / subscription / history groups), traffic line,
  subscription ring, history rows and flag/code rings are removed; rate arcs
  remain the only traffic display. Swipe up on the home, tap the handle or tap
  the node-name row opens a translucent 92% bottom info sheet (28dp top
  corners, drag/backdrop/back dismiss, reduced-motion aware) with the current
  node + latency pill, exit line (country · IPv6 exit, 「手动添加」, stale
  「出口已过期」/「检测失败」), two-slot rates, 「订阅用量」 (unlimited / remaining
  + days + 2dp progress / 「今日已用 X」, 「到期日未提供」, 更新于 MM-dd HH:mm +
  refresh keeping the selected node), and the recent-nodes list (48dp rows,
  tap switches and collapses). Long-press on the ring opens the node picker
  without toggling. All new text lives on neutral tokens; the brand gradient
  stays on the ring only.

### Fixed

- **Cold-start home empty state.** The dashboard now stays in a loading state
  (ring 「加载中」, one 120×14 node-name-row skeleton, and info-layer skeleton
  placeholders) until the stored target, nodes, groups and usage have each
  emitted once, instead of flashing "No nodes / No node selected / Local
  config" while the encrypted database opens. The ring is not tappable while
  loading and the frame does not jump when data arrives.

## [1.0.7] — 2026-12-20

### Changed

- **Home Z7 (hierarchy softened).** The ring is now Ø200 on a constant
  249×240 footprint with a 240dp ring zone, breathing glow capped at 8%, two
  mirrored log-scaled rate arcs (dead zone under 1 KB/s, 1000ms tween matching
  the 1000ms stats poll), and a 110° connecting arc. The four tab pages share
  one 28sp Bold title on a 56dp bar; the home brand wordmark is removed.
  Node, subscription/manual-source and history rows are grouped into one
  328×232 sunken panel with 64/80/52 rows, zero row gaps and hairlines from
  x=62 to 314; the old bento tiles and compact traffic row are gone.
- **Reduced motion** stops breathing (fixed at mid-value), rate-arc tweening
  and the connecting spin while keeping the arc and state word.
- **Panel contrast** keeps `ink2` on `sunken` at 7.84 / 8.37 / 9.71 in light,
  dark and pure black (all ≥ 4.5:1).

### Fixed

- **Subscription refresh lost the selected target.** `replaceGroupProfiles`
  now remaps `selectedNodeId`, scene node targets, per-app node routes and
  latency samples by node identity (`Profile.nodeKey`, disambiguated by a
  settings digest), inherits `favorite / latencyMs / country`, falls back to
  the whole group (or clears the scene target / per-app route) with a
  `StarveilRemap` log line when an identity vanishes, and runs the profile and
  sample updates in one transaction.

## [1.0.6] — 2026-12-20

### Changed

- **Kernel sync:** sing-box 1.14.9 → 1.14.10. The six Starveil patches replayed
  cleanly onto upstream `v1.14.10` (fork branch `starveil-1.14.10`, commit
  `458f501d7`); libbox was rebuilt for arm64-v8a, armeabi-v7a and x86_64. The
  core reports `1.14.10-458f501d7`; the checked-in AAR is sha256
  `40dc64a3…` (58.7 MB), and the arm64 `libbox.so` grew by 138 KB (+0.22%).
- **Home breathing room.** The row under the ring no longer pushes hints or
  warnings between the traffic line and the node card: the traffic-to-node
  gap stays 20dp in the disconnected, connected and failed states. Connection
  failures now post a low-importance system notification that opens the
  Diagnostics page; the full reason stays in Diagnostics and the logs.
- **Six-line alignment.** The node, history, subscription and manual-source
  cards share one ruler across the page: icon column at 14, text at 62,
  separator at 164, right ring at 178, right text at 226, trailing control
  right edge at 314. The subscription update time and the manual-source
  "Local config" label share the same left edge (178) and trailing slot.
- **Manual node source card.** A manually added node now shows a "Node source"
  card in the subscription row (Manual entry / No subscription quota) with a
  pencil that opens the node editor, on the same 80dp card and six-line grid
  as the subscription card.
- **Single-line traffic rates.** The traffic area is one centred line of
  down/up arrow groups (↓ / ↑) with tabular numerals; the cumulative session
  totals moved to the Diagnostics page ("This session" card).
- **Connection core rim.** The 2dp inner highlight band inside the rim is
  removed, so the material face reaches the single 1dp neutral border
  directly; the connecting arc keeps its 18dp inset from the edge.
- **Update time spacing.** The gap from the subscription update text box to
  the refresh button slot is widened from 4dp to 8dp by narrowing the update
  text track from 114dp to 110dp; the text stays at x=178, the refresh button
  right edge at 314, its 40dp touch target, the 18dp header row and the 80dp
  card. The manual-source "Local config" label and edit pencil use the same
  fix, and the text remains complete at fontScale 1.3.

### Fixed

- **Tunnel drop after connect.** About five seconds after a connection came
  up, the network-change watcher treated the VPN interface's own address as a
  new local subnet and rebuilt the tunnel; the debouncer then cancelled the
  in-flight rebuild when the VPN interface disappeared, leaving the UI
  "Connected" with no tun interface and no Kill Switch. The watcher now reads
  the physical network rather than the tunnel, and a debounced action is no
  longer cancelled by an event that arrives while it is running.

## [1.0.5] — 2026-12-19

### Changed — R round: home icon weight and same-kind sweep

- **Home icon fills.** Node and history icon circles are 36dp: the flag emoji
  is drawn from 30sp and clipped to fill the circle, with a 1dp `line` border
  on an `accentSoft` bed. Without a flag the circle shows the protocol short
  name (Bold `ink`); with neither it shows the 20dp Nodes glyph (`ink2`).
  Subscription icon circles no longer use a filled bed (replaced by the R8
  ring); the refresh button is transparent; the thin progress bar is removed.
  `chipB` is no longer used as a solid fill anywhere (audited: only outline,
  border and drag-handle uses remain).
- **Refresh button.** Transparent in all states with a 16dp `ink2` icon; while
  refreshing a same-size `ink2` spinner; disabled state at 35% icon alpha.
  Touch target is 40dp, centred on and overflowing the 18dp header, keeping
  the 18dp header and 80dp card height. Press feedback is an `accentSoft`
  circular tint inside the 40dp box (ripple retained).
- **Session duration removed.** Only the connected-duration branch is removed
  from the home context slot; failure notice, diagnostics entry and
  unprotected prompt remain. The slot now occupies height only when it has
  content: collapsed in the connected state without a notice (traffic-to-node
  gap 20dp), expanded by its content height when a notice/entry/prompt shows.
  `formatSessionDuration` is kept for tests/future diagnostics; dead
  `HomeMetrics` fields are trimmed to `topGap` / `bottomGap`.
- **Latency bands.** Global `latencyGrade` thresholds widened: reliable
  ≤350ms GOOD (green) / 351–900ms FAIR (amber) / >900ms POOR (red);
  unreliable ≤350ms FAIR / >350ms POOR, never green. Timeout/failure state is
  unified to `segBg` bed + `err` text on all four surfaces (home node pill,
  history pill, nodes page, switch sheet), keeping the "untested" vs "timeout"
  wording distinction. `LatencyTone` mapping and selected state are unchanged;
  confirmed no non-UI callers (health score / auto-pick) depend on the bands.
- **History subline.** Compact relative time (`14m ago`, `2h ago`,
  `Yesterday`, `3d ago`; minutes omit the word "minutes"). History pill is
  fixed at 52dp, node card pill at 56dp. All three states avoid truncation:
  `WG · 14m ago` complete; subscription-name fallback `Protocol · name` with
  the name middle-ellipsized keeping its tail and protocol/separator intact;
  at fontScale 1.3 protocol + time take priority and the name is ellipsized
  first.
- **Two-line blocks and 36dp circles.** Every block keeps two text lines:
  node (name / exit subline), subscription (header / value halves), history
  (icon + name / subline + pill). All icon circles are 36dp (node 44→36,
  history 28→36, subscription 36 unchanged); Spacing converges on
  `homeIcon = 36.dp` with aliases. Node name 17.5sp/22, exit subline 12.5sp/17,
  6dp gap, 45dp text block centred, pill 56dp vertically centred across both
  lines; history name 15sp/20, subline 11.5sp/16, 4dp gap, pill 52dp at the
  subline's right end. Rows stay 80dp high / 8dp apart / 256dp total.
- **Subscription title.** The header left is fixed to "Subscription usage";
  the right keeps the update time and refresh button. Bare hostnames never
  appear on home. With multiple subscriptions it shows the user's custom name,
  else the provider name, else "Subscription usage"; hostnames stay in the
  subscription detail/edit screens. Strings synced across all three locales.
- **Subscription anchors (plan D).** Both halves use a 36dp ring with a 4.5dp
  stroke and brand gradient `#4A63E0→#7B4FD0→#C04FA8` on a transparent bed;
  inside is an 18dp `accent` glyph (traffic = wave, expiry = calendar, no
  clock with its own circle). The ∞ glyph and `InfinityGlyph` are deleted;
  unlimited main values are 15sp Bold ("Unlimited traffic" / "No expiry"),
  with ring and text grouped and centred in the half. The ring encodes data:
  full ring = unlimited; finite quota arc = remaining / total; expiry arc =
  days left / total days, only when the denominator is known, otherwise full
  ring (never a fake ratio); arcs start at 12 o'clock clockwise with round
  caps on a same-width `segBg` track. Finite main values are "86 GB left" /
  "128 days left" 15sp Bold plus the existing subline; the thin progress bar
  is removed. No-quota headers show today's usage plus next refresh with a
  full ring. Expiry tri-state semantics are unchanged ("not provided" stays a
  full ring).
- **Same-kind sweep.** `ProfilesScreen.GroupKindBadge` switches from a `chipB`
  solid fill to `accentSoft` + `ink2` text (subscription selected state
  unchanged); `ProfilesScreen.SmallAction` becomes transparent without a
  border, keeping the 48dp touch target and adding a light pressed tint;
  `StarveilAutoRow` unifies its icon circle to 36dp, transparent when selected
  and `accentSoft` when not. Explicitly untouched: chip/pill `chipB` outlines,
  status/radio dots, semantic tint beds, `segBg` tracks and label beds,
  QrScanner scrim buttons, AddPanel drag handle, selected-state fills.

### Tests

- Added `HomeRGoldenTest` (34 scenes: light/dark/pure-black, fontScale 1.3,
  no-flag, latency bands, subscription tri-state, refresh disabled/spinning/
  pressed, notice-state slot shift, history states, context states),
  `PickerRGoldenTest` and `ProfilesRGoldenTest`.
- Updated `LatencyGradeTest`, `DashboardViewModelTest`, `HomeBentoTest` and
  `NodeTileGoldenTest`; new golden baselines live in
  `docs/ui-baselines/r-round/{home,picker,profiles}/` (old `q-round/` kept) and
  `docs/ui-baselines/node-tile.png` was re-recorded.
- Verified locally with `testDebugUnitTest`, `checkTranslations` (10 modules,
  1102 strings), `uiTokenCheck`, `lintDebug` and `leak-scan.sh`.

### Verification

- CI `build` green on commit `e79e1951` (run 50465148032).
- Not merged or released; `Palette.kt` untouched.

## [1.0.4] — 2026-12-19

### Changed — Q round: home, subscriptions, WireGuard, editor

- **Home.** Exactly three 80dp rows (node card, subscription card, history
  pair) 8dp apart inside 16dp margins; the tile area uses only the five type
  sizes 17.5/15/12.5/12/11.5sp. The node card shows mode, a state dot, exit IP
  and conditional freshness (fresh/stale/failed), copies the full address on
  tap, and never truncates an IPv4 warning. The subscription card shows the
  name, relative update time, a fixed refresh button aligned with the pill,
  traffic (vector ∞ at 22×13dp, remaining quota with a thin progress bar, or
  today's usage) and expiry (∞ / days left with date / not provided), with
  per-group last-refresh timestamps. History cards show protocol and last-used
  or subscription name, plus an 11.5sp latency pill. Session duration moved to
  the status line under the ring; SessionTile and ExitTile were removed.
- **Subscription expiry.** `SubscriptionUserInfo` distinguishes `expire=0`
  (never) from "not provided"; usage encoding gains a sixth field while still
  reading legacy five-field data.
- **WireGuard.** Whole `.conf` files are imported as one unit across paste,
  clipboard, QR scan and editor quick fill, with mixed-text rules and
  deduplication. DNS lines are parsed, stored, editable and validated. Pure
  IPv6-only targets enable tun IPv6, DNS64 through the imported WG DNS servers
  over the WG endpoint (ordered fallback), `prefer_ipv6` for proxied domains
  and `::/1 + 8000::/1`, leaving non-v6-only configs byte-identical; a v6-only
  node without DNS fails explicitly with a persistent notice.
- **Editor.** Four-column protocol grid (48dp cells, 8dp gaps), equal-height
  52dp quick-fill row, full-width 52dp save bar with a 1:2 cancel:save split,
  no field loss across all protocols including the new WG DNS field, and
  REALITY limited to VLESS/VMess/Trojan.

### Tests

- Added `HomeQGoldenTest` (27 home states including pressure and fontScale
  1.3), `ProfileEditorScreenshotTest` (7 protocols), `ConfigBuilderV6OnlyTest`,
  `WireGuardSettingsV6OnlyTest`, `SubscriptionUserInfoTest`, `UsageCodecTest`,
  `SettingsJsonDnsTest`, `LinkImporterTest`, `EditorFormTest` and profile
  import/preview tests; refreshed `node-tile.png` and removed `exit-tiles.png`.

## [1.0.3] — 2026-12-17

### Changed — P round device audit

- **Home tiles.** The exit tile groups the 8dp status dot and its word on the
  right with a 6dp gap; all four tile main values use Bold tabular numerals;
  the unlimited usage tile shows only a centred `∞`; recent-history rows gain
  the same 1dp border as tiles.
- **Latency pills.** `StarveilLatencyPill` has fixed 64dp (home) and 56dp
  (node row) widths and a measuring state (spinner + Testing, same width);
  untested pills show a clickable Retest instead of a bare dash; switching or
  selecting a node starts a probe automatically; the usage tile keeps its last
  main value across a target switch and only adds "Updating" to the subline.
- **Shared node row.** Nodes page, switch sheet, site-lock/per-app dialogs and
  the scene editor share `StarveilNodeRow`: 72dp two-row card with a 24dp flag
  and tail-preserving middle-ellipsis name, an 11.5sp grey protocol label with
  a colour dot (no host:port or protocol-chip fill), and a right-aligned
  star 40 + pill 56 + overflow 40 cluster; selected rows use `selBg` and the
  solid pill.
- **Switch sheet.** Content-driven height capped at 60% of the screen on both
  phone and TV, with the footnote and manage row attached to the content.
- **Doctor.** The large conclusion row is gone; problem rows are the
  conclusion, only an all-normal run shows one "All normal" line, and problem
  titles are no longer coloured red alongside their icons.
- **Site-lock list height** accounts for the caption-to-first-row gap added by
  the node-row spacing.

### Tests

- Added `DashboardViewModelTest` cases for usage retention/updating across
  target switches and automatic probe deduplication; `LayoutTokensTest` now
  pins the 72dp node card height.
- Refreshed page and preview baselines (`home`, `nodes`, `diagnostics`,
  `site-lock`, `scene-editor`, `home-tiles`, `exit-states`, and related
  states); re-recorded the `exit-tiles` golden.

## [1.0.2] — 2026-12-15

### Fixed

- **Site-lock dialog.** The node list height now includes NodeChoiceList's
  caption row (the count at the right), so the fourth row's second line is no
  longer clipped under the footer; `site-lock.png` was re-recorded.

### Changed

- **Repository links.** The repository name is lowercase everywhere:
  `UpdateChecker.REPO` is `justnpcx/starveil`, the settings About links reuse
  `UpdateChecker.REPO_URL`, and the release notes template and issue templates
  use the canonical lowercase URL.

### Tests

- Added `ConnectionCoreGoldenTest` covering disconnected/connecting/connected
  and the pressed connected face.
- Added `ExitTileGoldenTest` covering the empty, last-session, connected IPv4
  and IPv6 middle-ellipsis states; the two-part node-name tail test remains in
  `HomeBentoTest`.

### Verification

- `starveil-v1.0.2-armeabi-v7a.apk` installed and launched on Fire TV
  (Android 11 / API 30): `versionName=1.0.2`, `versionCode=10002`, no crash.

## [1.0.1] — 2026-12-15

### Changed — O round final revisions

- **Home tiles.** The current-node tile moves the latency pill to the title row
  (12sp/700, tabular) and gives the node name its own second row (17.5sp/700,
  16dp flag, unshrunk tail such as `-443`); the usage tile shows the complete
  title and `∞ 32sp` + `Unlimited` on one row; the exit tile uses a fixed 78dp
  right block (8dp dot colour-only + 48dp right-aligned state) and an IPv6
  middle ellipsis keeping the first two and last two groups.
- **Ring.** Single-layer Ø212 face with the mode's 1dp neutral border and a
  2dp edge highlight band, four-layer material face, 3.6s breathing halo in
  the 264×260 reserved footprint, 84dp icon frame with a ~61dp glyph, 5dp
  stroke, and the final brand gradient (#4A63E0→#7B4FD0→#C04FA8).
- **Ruler and pages.** Bottom-bar labels 12sp/16sp Medium 500 (selected 600);
  group header row reports 14dp so caption-to-card is 8±1dp; unselected
  node-card pills are outlined; protocol chips are fixed width; diagnostic
  chips wrap adaptively; doctor copy and services columns align; welcome adds
  a one-sentence VPN explanation before the system prompt; empty states share
  one height and no bare dashes.
- **Screenshots (`docs/ui-baselines/pages/`).** Re-recorded:
  `welcome.png`, `welcome-vpn.png`, `home.png`, `home-empty.png`,
  `home-tiles.png`, `exit-states.png`, `ring-states-day.png`,
  `ring-states-pressed.png`, `ring-states-dark.png`,
  `ring-states-pure-black.png`, `home-dark.png`, `home-pure-black.png`,
  `nodes.png`, `nodes-empty.png`, `rules.png`, `rules-empty.png`,
  `rules-lower.png`, `rule-menu.png`, `site-lock.png`, `rule-market.png`,
  `diagnostics.png`, `diagnostics-normal.png`,
  `diagnostics-normal-expanded.png`, `diagnostics-expanded.png`,
  `connections.png`, `connections-empty.png`, `hub.png`, `settings.png`,
  `scenes.png`, `scene-editor.png`, `bundle-preview.png`, `dnslog.png`,
  `rulehits.png`. `home-tiles.png`, `exit-states.png` and `ring-states-*`
  are debug preview renders of production components; the rest are real
  pages. `node-tile.png` and `design-system-{day,night,night-black}.png`
  were re-recorded as well.

## [1.0.0] — 2026-12-15

### Changed — O round (full UI prototype alignment, seven-page final)

- **Ruler.** Page margin 16dp, card inset 14dp, group title-to-card 8dp (one
  layer, including group headers with an action), group gap 16dp, card gap
  12dp, data/entry rows 56dp, node cards 64dp, bento tiles 72dp fixed, history
  rows 48dp, chips 36dp, buttons 52dp; bottom-bar labels Medium 500, selected
  SemiBold 600.
- **Home.** The core is one solid Ø212dp material button with a lit edge and a
  pressed depression, no static track ring: disconnected shows the light
  star-blue power glyph, connecting turns an arc at the rim, connected lights
  the four-stop brand rim with a breathing halo inside a reserved constant
  footprint (no clipping by the title). Tiles are fixed 72dp with two rows;
  unlimited usage is 32sp; the exit tile keeps a fixed status-dot column and
  fixed-height meta so state switches never jump; traffic halves stay equal;
  recent history rows are 48dp.
- **Nodes/rules/diagnostics/connections/more/first launch.** Selected node
  cards fill the whole row with a solid pill; long names keep their tail.
  Rule group headers sit 8dp above their card; overflow menus anchor under
  their ⋮; the site-lock dialog is content-height with the list chrome removed;
  rule-market rows are 56dp. Diagnostics is one card in two sections with
  automatic check, a one-sentence conclusion, problem rows with one-tap fixes
  and folded normal checks. Connections keeps the segmented filter plus three
  36dp chips on one row and no dash placeholders. Hub subtitles stay one line.
  First launch asks for VPN consent on the welcome screen; notification and
  battery stay deferred. Empty states share one placeholder height and no bare
  dashes.
- **Screenshots** for welcome, home (day and pure black), nodes, rules,
  rules-lower, rule menu, site lock, rule market, diagnostics, connections,
  hub and settings were re-recorded at 1080×2400.

### Changed — N round (full UI prototype alignment)

- **Ruler and density.** Removed the fixed 110dp bento tile height; home
  tiles are content-driven by their three-line structure (label / value /
  sub) with symmetric 16dp padding and equal heights per row. Removed
  stacked group-title spacing so caption-to-card is one 8dp layer everywhere.
- **Home.** Traffic halves are equal and centred with tight label/number
  pairing, tabular digits and the cumulative line in the same column. The
  power ring drops the checkmark: quiet warm-grey track + light star-blue
  power glyph when idle, rotating arc + pulsing power glyph while connecting,
  and the four-stop de-fluorescent brand gradient with glow and a raised
  centre disc when connected. The power glyph is 40% of the ring diameter with
  a 5dp round stroke.
- **Rules.** Overflow menus anchor under their ⋮ and right-align to it; site
  lock dialog has a three-line adaptive domain field, compact preset row,
  explicit selected-node check, content-height dialog and actions attached to
  the content; rule market is a bottom sheet with 56dp switch rows and Close
  16dp under the last row.
- **Diagnostics.** Doctor and services share one card in two sections. The
  doctor runs automatically on open with a one-sentence conclusion, lists
  only problem rows (24dp icon column, 16sp title, 13sp cause, 88dp
  right-aligned action column), folds normal checks into one expandable row,
  and moves Copy report to a text link under the card. Services use three
  fixed columns with Check services on the same line. Diagnostic bundle
  preview has a one-sentence privacy line, scrollable monospace body and
  buttons 16dp under the body.
- **Connections.** Live/All is a segmented control with App/Node/Rule chips
  on one 36dp row; rows have no dash placeholders (host falls back to
  destination IP:port, app to package name or System, subline adds the node).
- **Scenes and first launch.** Scene radio rows are 56dp; Save is solid and
  Cancel is text at the same 48dp height and 15dp corner; explanations move
  into placeholders. First launch shows a single welcome screen with two
  lines of copy; VPN consent, notification permission and battery optimisation
  are requested on demand (connect / first tunnel notice / Keep alive).
- **Text density.** Row subtitles are single-line ellipsis across the app;
  group footnotes are one sentence; prose-only exceptions are listed in the
  PR audit.

## [0.9.45] — 2026-12-15

### Changed — M round (global ruler and structured presentation)

- **One ruler.** `StarveilSpacing` now carries the full table with its source:
  48dp touch/menu rows, 56dp data/entry rows, 64dp node cards, 8/12/16dp gaps,
  16dp card inset, 8dp caption-to-card, 16dp group gap, 12dp card gap, 24dp
  page margin, plus 52dp compact input and 36dp chip tokens. `LayoutTokensTest`
  pins the values and the scale relations; the raw-dp baseline only shrank.
- **Home.** Four tiles keep symmetric 16dp insets with content laid from the
  top; unlimited usage shows a hero-size ∞ in the same 26sp line box as the
  other values; the node name keeps more characters and the middle ellipsis
  gives the tail the extra code point.
- **Rules.** Group captions sit 8dp above their card, groups 16dp apart and
  cards 12dp apart; the recent-flow entry is a 56dp two-line row with a 4dp
  gap. The rule card drops the permanent action row: tap edits, long-press and
  ⋮ open the same menu (edit, move to top/bottom, red delete); the switch sits
  on the card's right edge and ⋮ occupies a fixed column beside it. Site locks
  are structured as lock badge, domain chips, a locked-to node pill with its
  flag and a ⋮ menu; the empty state shares the lock-badge layout.
- **Rules scroll fix.** `animateBounds` inside a LazyColumn item rewrote row
  placement while scrolling and made the card disappear mid-fling; the scopes
  and bounds animations are removed (and no other `animateBounds` remains).
- **Diagnostics.** The rule-test field is a 52dp compact field whose
  placeholder carries "port and path are ignored"; the three example chips are
  36dp visual capsules in one equal-width row. The doctor card is three layers
  (status row with its right-side run action, problem list with warning titles
  highlighted and remedy links on the right of their row, bottom actions with
  fix/report), and services are a single-layer card with three fixed columns
  and no nested button frame.
- **Data rows and sheets.** Connections, DNS log, rule hits and recent flow use
  the same 56dp rows, 4dp main/sub gap, dividers and fixed right-aligned
  numeric columns; rule hits and flow are now card tables. The node picker's
  selected row keeps the wash + solid pill while unselected rows and readings
  have no fill and no frame. Node cards are independent 64dp cards with an 8dp
  gap and 48dp star/⋮ targets; node menu rows are 48dp.
- **Page baselines** were re-recorded for home, nodes, rules, diagnostics,
  connections, DNS log, rule hits, settings and More.

### Changed — L round (device acceptance residuals)

- **The ring says only the state.** The "Tap to disconnect" line under the
  state word is gone; the ring itself is the button. The same rule removed the
  "tap to..." wording from the auto picker and manual-mode captions.
- **The traffic line is two centred groups.** Label and number sit 8dp apart,
  unit beside the number, and the cumulative line starts on the same left edge;
  tabular digits keep the column still.
- **Home tiles fit their content.** Tiles are 110dp with 16dp insets and the
  4/8dp title→value→subtitle rhythm; the current-node tile keeps flag, name and
  reading; unlimited usage shows ∞ / "Unlimited usage" with no empty progress
  track. A golden test pins the tile's three elements.
- **Node rows and picker.** The favourite star joins the ⋮ in one right-aligned
  action group; the card has 12dp bottom padding; every latency pill is a fixed
  64dp capsule with "—" in the same box; the picker opens at 60% height
  (480dp on 360×800) and still dismisses on drag.
- **Auto mode cold connect.** Connecting in auto mode picks the fastest node
  first (with the connecting state visible) instead of failing with "no node";
  the picker's Auto row is tinted only when auto is actually in force.
- **Long names keep informative ends.** Middle ellipsis drops tail tokens that
  repeat the head (`HY2+Rea…443`, not `…443HY2`); the shared algorithm is used
  by the dashboard, node list and connection rows.
- **Connection table.** Rows lead with the app when attributed and with the
  destination domain/IP otherwise — never "Unknown app"; status, traffic and
  close occupy fixed columns; the rule name stays on the detail sheet.
- **Diagnostics.** The port/path hint moved into the field placeholder and the
  line under the field is gone; example chips wrap from the field's left edge;
  the doctor/services cards are tighter; service results use fixed
  site/status/latency columns; the empty result prompt is one line.
- **Rules, scenes, DNS log.** Rule action rows are tighter and the fallback row
  is one line (title left, action right); scene permission/empty cards size to
  content; site-lock empty padding is 16dp; the DNS log scope is a one-line
  group footnote and log rows are 56dp.
- **Chips wrap everywhere.** `StarveilChipRow` and every remaining scrolling
  chip row now flow onto multiple lines, so labels are never cut at an edge.
- **Page baselines** for home, rules, connections and diagnostics were
  re-recorded on device; the node tile has its own golden baseline.

## [0.9.44] — 2026-12-14

### Changed — K round (device acceptance and density)

- **The home tile shows the node again.** A display name that was only a flag
  (an empty profile name) rendered as flag + latency; the tile now requires a
  word and falls back to "Auto — fastest" in auto mode. A test pins the three
  elements: flag, name, reading.
- **The exit region is a GeoIP fact.** The offline table answers for the exit
  address itself; when it cannot, there is no region name at all. The device
  locale is no longer used as a region — it labelled a US exit "China".
- **The ring has four marks and a body.** 14dp stroke, a raised 140dp disc
  with an 8dp warm shadow, a gradient check when connected, a turning arc and
  pulse while connecting, a power glyph when idle, a warning triangle on
  faults; the standby ring breathes at 4s and the press is 0.98. The state
  word is small enough to fit ("Disconnected" no longer truncates).
- **Density.** Tiles are 118dp with 16dp insets and 4/8dp internal gaps; the
  traffic row is two centred halves; the rules page's three entries are one
  56dp card with one number each; the connection table is two 56dp lines with
  the rule name moved to a detail sheet; diagnostics chips are one flow row
  with no "Try" label and the result area sizes to its content; node rows and
  the picker share a 36dp icon column and a 64dp right column, with selection
  as a row wash plus a filled pill (no check slot).
- **The node menu no longer jitters.** The sheet's own drag is disabled while
  its list scrolls; the two gestures were fighting after a fling.
- **Latency is labelled.** The picker says the number is a direct TCP
  handshake to the node, not a tunnel round-trip.
- **Tokens and baselines.** The rhythm table is in `StarveilSpacing`
  (`cardInset`, `groupTitleToCard`, `groupGap` 16, `rowHeight` 56) and pinned
  by a test; four page baselines are recorded under `docs/ui-baselines/pages`.

### Fixed

- **Subscriptions ask with a Clash-compatible User-Agent.** A panel only sends
  `subscription-userinfo` to clients it recognises, so an unlimited plan was
  drawn as "the provider said nothing". The UA is one exported constant and a
  test pins it together with the header it earns. The no-header state now says
  the day has not been measured instead of showing a bare dash.
- **Browsing the node picker no longer changes the selection.** A transient
  label lookup could overwrite a good node name with null, and the home page
  then said "No node selected" over a live tunnel. The name is only replaced
  when a target is really gone, and "No nodes" is only said when there is
  neither a list nor a target. The picker opens at the partial anchor and can
  be dragged full.
- **Every card keeps its 16dp inset.** The keep-alive page's rows sat on the
  card's border and clipped the status word; rows now carry the inset.
- **No group title repeats its row, and no card explains itself.** Settings'
  Advanced group is a category rather than two row names, the Local API
  footnote no longer repeats the address on the card, crash reporting is its
  own group, and the diagnostics cards moved their paragraphs to group
  footnotes. "Rule sets" is said once.
- **Overview pages carry entries, not tables.** Recent flow and Rule hits are
  one summary row each (counts and the busiest rule) with the table on its own
  page; the flow page keeps fixed columns and the outcome word never elides.
- **One add door per block.** The rules page's page-level + is gone: Your
  rules and Site locks each own an Add on their caption, Scenes does the same,
  and the empty states no longer send the eye to a corner.
- **Chips are 36dp in a 48dp target**, logs use fixed time and level columns
  with a hairline between lines, and the exit tile falls back to the device
  region instead of a bare dash.

### Added

- **Pure black (OLED)** as a property of the Night table, with the switch
  disabled outside it.
- **A design-token check** (`uiTokenCheck`): no new raw dp outside the token
  table and shared components (per-file baseline), and no literal colour at
  all outside the palette. CI runs it before lint.
- **A screenshot baseline for the design system** in day, night and pure black
  (Robolectric, compared on every test run), plus `scripts/ui-screenshot.sh`
  for recording and comparing full pages on a device.
- **Tests stage Robolectric's SDK jars through Gradle** and run offline, with a
  mirror as the fallback. CI no longer depends on `repo1.maven.org` at test
  time, which rate-limits and turned into five red tests on the first run.

## [0.9.43] — 2026-12-13

### Changed

- **Kernel sync:** sing-box 1.14.8 → 1.14.9. The six Starveil patches replayed
  cleanly onto upstream `v1.14.9` (fork branch `starveil-1.14.9`, commit
  `f52692ea6`); libbox was rebuilt for arm64-v8a, armeabi-v7a and x86_64. The
  core reports `1.14.9-f52692ea6`; the checked-in AAR is sha256
  `1baaabf5…` (58.6 MB), and the arm64 `libbox.so` grew by 28 KB (+0.05%).
- **One ruler for every control.** A primary action is 52dp of solid confirm,
  a secondary is 48dp outlined, a text action owns 48dp of touch, and a chip is
  36dp tall with a 48dp target. Segmented controls and matcher tiles are the
  same 48dp, and selection no longer bolds, so nothing shifts when it changes.
  A switch row is one 56dp line and the whole row toggles; the sentence that
  used to sit under it is the group's footnote. Dialog text buttons join the
  same ruler at 48dp. Motion follows the system: switches tick, the preset dot
  grows, a reordered rule slides, and the rules card animates its height.
- **Every page starts on 24dp, and cards sit on two named gaps.** Scenes, the
  editor's form and save bar, privacy and per-app were still on 16dp or on no
  margin at all. Cards are 12dp apart within a group and 40dp across a group
  boundary, from tokens rather than from a number typed at the call site. The
  third ink level is gone: text is ink or ink2.
- **The rules page is three captioned groups.** Mode, Rule sets and More each
  carry a caption; More's market, per-app and configured-count entries are one
  card each with their explanation as a footnote; market pack rows are one
  56dp line; the block-ads footnote now says the switch blocks advertising
  domains while the Ads and telemetry pack adds analytics and crash reporting.
- **Diagnostics are five captioned cards.** Rule test, Doctor, Services, Rule
  hits and DNS each sit under a group caption; service results are words in the
  page's language with the time they were measured. The Doctor no longer
  reports Starveil's own tunnel as another VPN, and a connection row is two
  layers instead of three.
- **The Doctor speaks the page's language.** Findings, remedies and severity
  labels come from resources by stable id, with the values a sentence needs
  (minutes and direction, a status code, a host, a count) carried alongside;
  the copyable report stays English. A manual remedy is its own "To do" entry
  rather than the tail of the cause sentence.
- **The editor trims what the keyboard leaves behind.** SNI, fingerprint,
  reality short id, transport path/host/service/mode and the comma-separated
  lists are trimmed before they reach the model, and an unknown obfs type is a
  field error rather than a value written back into the config.
- **Smaller corrections across pages.** Settings search follows the split
  groups; latency uses one grade and one colour on every surface; the exit tile
  no longer borrows the node's country; the node menu has icons and one heading
  instead of two; the privacy page describes what the app actually sends and
  keeps its prose on a 640dp reading measure.
- **The configured count tells the whole truth.** Per-app routes join the rules
  in force (and the "of yours" share); the active scene says when it last
  rebuilt the tunnel; market pack rows say whether they block or proxy. The
  dashboard picker and the nodes page share one Auto row, and a dead third copy
  is gone.
- **The build carries less dead weight.** FontScale and its DataStore plumbing,
  ExitRow, UsageBanner, NewSceneDialog and 223 unused imports are removed; the
  connection core reads the theme's single animation-scale observer instead of
  opening a second one. Lint reports no errors.

### Fixed

- **"Show all 0" no longer opens an empty room.** The rule-hit tail's expander
  is drawn only when it has something to show, and the never-matched sentence
  is not printed when there are no rules in force.

## [0.9.42] — 2026-12-13

### Changed

- **The home page reads like an instrument.** The traffic line is two centred
  148dp columns with a fixed slot for the rate and one for its unit, so a
  changing number cannot move the column; the cumulative bytes sit under it
  with the direction spelled out. One recent node takes the whole 48dp row
  and two split it. The ring has a word for all nineteen faces — "no node"
  and "clock wrong" no longer read as "disconnected" — and the read-out says
  what a tap will do. The quota tile has the three states a provider can
  leave it in: a remainder with a forecast, "unlimited" when it reports
  `total=0`, and today's usage with "no quota from the provider" when it
  states traffic but no allowance. The session tile stops calling itself
  Connected while it is not.
- **One node list everywhere, and the nodes page stops reading the
  clipboard.** The home picker, site locks, per-app rules and the scene
  editor share a searchable list; the search appears only when there are
  more than eight rows, and a selected row shows its check even when a
  latency pill is present. Rows that would read the same get a port,
  protocol or ordinal suffix. The clipboard is only read when the import
  panel opens, and only once per payload across restarts. An import no
  longer closes the panel: it reports "Imported · View", and an import in
  flight says so. Search also matches protocol, country and group name.
- **The rules page draws a skeleton before it draws a policy.** A failed rule
  set no longer leaves a mode looking selected; the count says "configured"
  and includes site locks while subtracting a failed pack; the rule editor
  distinguishes new, loading and gone, normalises domain case, and asks
  before dropping edits. Site locks can be edited in place, and their preset
  chips light when the lock already carries the set.
- **Settings and diagnostics tell the truth about themselves.** Backup is its
  own group of rows with the explanation as a footnote; the hub's dividers
  start where the rows' text starts; export says it is building; the about
  page reads the running kernel instead of a hardcoded version. Service
  results are words in the page's language and carry the time they were
  measured, and the diagnostic bundle's secret list now includes each
  node's UUID, password and private key.

### Fixed

- **The log copy and DNS export saw the first frame.** Both top-bar actions
  were registered once, so a page opened empty kept its button disabled after
  lines arrived. They are re-registered every composition, and the DNS
  button's "Copied" returns after 1.5s.
- **Rows stopped moving under the reader.** A connection row reserved no slot
  for its close button, so it grew when one appeared; the logs list now
  shifts by the number of prepended lines when the reader is scrolled away
  from the top.
- **The scene sheet has a grip**, and its Wi-Fi chip is no longer drawn
  selected while disabled — "any Wi-Fi" works without the location
  permission, so the chip stays enabled and only the names need it.

## [0.9.41] — 2026-12-13

### Changed

- **The home page is a bento grid.** Four tiles and a chips row replace the
  connection card and the recent shelf: current node and quota, session and
  exit IP. The address and node names keep one line and shrink before they
  ellipsize in the middle; recent nodes are at most two chips. Rules and
  Settings regroup into one card per question, the font-size steps are gone
  in favour of the system scale, and the theme toggle leaves the top bar.
- **A warmer, softer interface.** The page is porcelain rather than cool
  grey, cards are 28dp slabs with a two-layer shadow and a one-pixel top
  highlight, and dialogs and sheets follow the larger corner scale. The
  palette gained `raised`/`sunken` surface steps so a card can hold a block
  without drawing a second edge.
- **The ring is a static instrument.** A plain 204dp circle with the brand
  gradient, a star on its plate, the state word and one line under it. The
  lobes, the two halo layers, the connect bloom, the rim badge and the plate's
  breathing are gone: a state change moves exactly one thing, the colour. The
  arc that turns while connecting stays, because it is progress rather than
  decoration, and the core still gives 3% under a press.
- **The navigation bar floats.** A 66dp capsule sits 14dp in from each edge
  and the page shows around it. The selected tab is told by colour alone: no
  pill, no icon scale, no weight change. Tab semantics, equal slots and the
  no-press-indicator rule are unchanged.
- **Segmented controls fill; they do not slide.** The selected slot is a flat
  `selBg` pill with `selInk` text. Width and offset no longer animate: both are
  layout properties, so every frame of the travel re-measured the row.
- **Nodes read at a glance.** The current row gets a rounded selected wash
  and edge, latency is a tinted pill in three grades (green ≤90ms, amber ≤180ms, red above), a healthy
  status dot carries a soft halo, and the group chevron rotates. The first
  read shows skeleton rows instead of "No nodes yet".
- **The hub's icon tiles give under a press**, and page changes cross-fade
  instead of cutting.
- **Nodes is one column.** The search box is the first row; the Auto row and
  the long-press hint above it are gone. Groups are tabs with counts, Auto is a
  pinned block that stays on the first screen, and nodes are full-width cards
  with a visible ⋮ (48dp target), a graded latency pill, a favourite star and
  the same current-node check the home card uses. A tap selects; the ⋮ opens
  the menu. Under All, empty folders are hidden; under their own tab they say
  why they are empty. The filter sheet keeps favourites and countries; the
  group filter moved to the tabs.
- **Home's extra Connect row is gone.** The bento card ends after its three
  blocks; connecting is the ring's job. The current node wears a check badge
  instead of the word "Current".
- **The node row opens a picker instead of leaving the page.** Switching is a
  light decision made often, so it happens in a sheet over Home: search,
  Auto pinned at the top, recent nodes, then every folder. A television gets
  the same content as a centred dialog. "Manage nodes" at the bottom is the
  only route to the Nodes tab, which keeps search, testing and editing.
- **The exit is one figure, not three tiles.** The address takes the size it
  deserves, with the tunnel's round trip and the session age on one line under
  it. The node row no longer repeats a second, differently-measured latency;
  probe latency lives in the picker, where it is being compared. A stopped
  tunnel shows the last session as one muted line under a clock — never the
  live block's grammar — and an install with no history says so plainly.
- **Rules reads as one page, not a stack of cards.** "Rule sets" is a small
  uppercase caption instead of a fourth routing choice; its action is the same
  label-sized accent text a rule row uses, so the date sits directly under the
  caption rather than below a 40dp button. "New rule" moved from a floating
  disc to the top bar — the disc covered the rule-set action and the ad switch
  — which matches Nodes and lets the list end at the bar instead of above a
  disc's worth of empty space. The "Rules in force" line no longer repeats the
  empty card's "no rules of your own".
- **Scenes follows the same rule.** Its floating disc moved to the top bar as
  well. The empty state keeps its own "Create the first scene" button, so a
  blank page still has one obvious way forward rather than a corner. That
  empty state is now centred on a wide screen too: its column shrank to the
  body's single line and sat at the card's left, which only showed on a
  television.
- **Rule market's sentence is whole again.** The subscription count moved onto
  the title line, so the description gets the row's full width instead of being
  squeezed into a narrow column and cut to "hash-chec…" beside the count.
- **One accent.** The five colour presets and Material You are gone; the app
  wears star blue. A stored VIOLET / PINE / AMBER / SYSTEM_DYNAMIC / TEAL value
  is no longer read, which is the answer an unknown value always got. This also
  fixes a quiet drift: the palette used to swap its accent family, so the
  shipping selected fill and ink were the preset table's, not the design's.
- **Every shadow and scrim is warm black.** `#201D19`, never `#000000`: pure
  black under a porcelain page reads as a hole rather than as depth. The light
  divider deepened to `#D8D2C8` and `ContrastTest` now guards it at 1.3:1.
- **The first screen is the page.** Home's stack is sized to the window and the
  status slot keeps its height, so a notice appearing does not push the two
  cards down. Scrolling is attached unconditionally and only moves when the
  content overflows. All five exit states are the same height, including "not
  connected", which now uses the same block instead of a separate two-line
  layout.
- **Motion has an off switch.** The system's animation scales are read and
  observed, not cached: with "remove animations" on, the dock's tint, the
  segment's tint, card press, page transitions, the first-show stagger, the
  skeleton shimmer and the core's halo and bloom are all cuts. Press
  feedback is one scale everywhere: 0.97.
- **The type scale is the only scale.** The sizes that repeated became tokens
  (`numHero`, `techSmall`, `labelSmall`, `rowTitle`) and the rest snapped to the
  nearest one; `copy(fontSize = …)` no longer appears in the UI. A card's face
  is one of four named tones and its corner is `block` or not, so no caller can
  pass an arbitrary colour or radius.
- **The scene editor's target list scrolls.** It was a column with a max
  height: every target past the first few was clipped and could not be picked.
  The empty state is centred, and its three lines are centred with it.
- **Every "which node?" is one list.** The home picker, site locks, per-app
  rules and the scene editor share a searchable list. The scene editor keeps
  "keep the current node" and its groups pinned above the filter, so typing
  narrows the nodes without hiding the answer already chosen.
- **The connection table keeps only what it knows.** The latency column is
  gone: the kernel records no round-trip time per connection, so the figure
  was the exit node's, repeated on every row and explained by a note under the
  table. Latency stays on the node list and the pickers, where it describes
  one node rather than a connection.
- **The log copy lives in the top bar.** "Copy shown logs" sits next to the
  page title and is disabled while there is nothing to copy; the row above the
  list is gone. The DNS log loses its Refresh button — the page already ticks
  every two seconds — leaving Clear as its one control.
- **The four exports say what they carry.** "Export diagnostics" becomes
  "Export full bundle" (confirm: "Copy bundle"), the doctor's report is "Copy
  check report", the logs action is "Copy shown logs", and the DNS export is
  "Copy DNS log" with a "DNS log" preview. Each name now matches its scope
  instead of three of them sounding like the same artefact.
- **The nodes skeleton is the page it loads** — tabs, an Auto block, one column
  of cards — and the picker no longer lists a node twice when it is already in
  the recent shelf.
- **Both editors explain a refusal.** The rule editor's Save is always live and
  names the problem (required, not a domain, not an IP/CIDR). The node editor
  checks flow, VMess security, the Shadowsocks method, SNI, transport host and
  path, WireGuard allowed IPs and REALITY's short id, and a Hysteria2 obfs type
  without a password is an error instead of a block dropped at build time.
- **Dead code left with the controls it served**: the settings page's update
  dialog (nothing there could start a check), three unused `profiles_fab_*`
  strings, and the imports, token and comments that still described a floating
  button.

### Fixed

- **The switch sheet's rows are inset again.** The shared node list has no
  margin of its own, so the home picker's rows ran edge to edge and the
  latency pill sat on the screen border. The picker pads the list the way the
  rows used to pad themselves.
- **Tiles keep their text at a large system font.** Labels ellipsize instead
  of cutting mid-word, the session clock and the quota number shrink to fit,
  and the node name and exit address budget their room by the font scale —
  at 1.3× "Subscription", "Connected" and the seconds column were being cut.
- **Global direct no longer claims a dead node.** With the preset that
  forwards nothing, silence is the preset working; the "connected, but
  nothing has gone through" warning now only fires when the tunnel is meant
  to carry traffic.
- **The service check measures the tunnel, not the phone.** Its requests now
  leave through the kernel's loopback SOCKS inbound, and the button is disabled
  while nothing is connected. Before, the app's own sockets were outside its
  tun, so the rows described a direct connection while claiming to describe
  the current exit — and, with the tunnel down, the check sent plaintext DNS
  and SNI for Google, YouTube, ChatGPT and Netflix out directly.
- **The doctor reports what actually failed.** A kernel start or crash reason
  is kept for the next run, and the card can copy the shareable report with
  this device's node addresses and credentials removed.
- **"Fix everything" no longer verifies without a tunnel.** A failed restart
  used to leave the path probe measuring the phone's own connection, which
  succeeded and read as "tunnel verified". The findings also refresh after the
  plan instead of inviting a second tap at a problem already gone.
- **The ring can name all six extra states.** Portal, clock skew, subscription
  expiry, quota exhaustion and a direct-only preset now feed the face from the
  probes and the stored subscription header. A direct-only preset is the state
  of a tunnel that is up and forwarding nothing; while stopped the ring stays
  OFF, so its CONNECT action still asks for VPN consent. "Another VPN holds the
  tunnel" is marked not applicable: `VpnService.prepare` cannot tell it apart
  from a missing consent, so the app does not guess.
- **Site locks are seven presets, and they survive a rename and a switch.**
  Claude, ChatGPT, Gemini, Grok, Perplexity, DeepSeek and Cursor can be added
  in one tap, each with its name suffixes and — where the operator publishes
  them — address ranges, so an IP-literal or ECH connection still cannot fall
  through to a direct route. A lock now matches on address and port with the
  name only breaking a tie, is rebuilt into the running tunnel when added or
  removed, and emits the locked node as an extra outbound even when it is not
  the selected one. With the Kill Switch off, disconnecting with a lock in
  force keeps a blocking tunnel up instead of dropping the tun and letting the
  locked site out directly.
- **The home page has no scroll dead zone, and the exit card no longer jumps.**
  The scroll is attached unconditionally, so content that overflows can always
  be reached and content that fits still does not move; the empty NONE state
  now reserves its meta line like the other four.
- **Usage is recorded on every refresh.** The periodic worker and the import
  path store the quota header too, so the forecast can leave "gathering"
  without the user opening the page and pulling.

## [0.9.40] — 2026-12-08

### Fixed

- **A direct rule can now reach an IPv6-only host.** `dns.strategy` was
  `ipv4_only`, so an AAAA query was answered empty before any routing rule
  ran: a domain whose only public record is AAAA (an internal service on an
  IPv6-only host, for example) never resolved, and the domain-suffix direct
  rule had nothing to match. The tun also declared no IPv6 address, so an
  AAAA would have been rejected even if one had been returned.

  When — and only when — the network under the tunnel has a global/ULA IPv6
  address, the tun now gets `fdfe:dcba:9876::1/126` and the resolver switches
  to `prefer_ipv4`. Direct-rule domains (`domain`, `domain_suffix`,
  `domain_keyword`) get matching DNS rules through `local`, so they keep the
  split-horizon answer at home and receive the AAAA they need. Every other
  AAAA is answered `NOERROR` with an empty answer, which is exactly what
  `ipv4_only` did, so proxied traffic still only sees IPv4. An IPv4-only
  network produces the previous config unchanged.

## [0.9.39] — 2026-12-06

### Changed

- **Kernel sync:** sing-box 1.14.7 → 1.14.8 (fork branch `starveil-1.14.8`,
  the six patches replayed unchanged). Upstream brings TLS-fragmentation
  recovery after HelloRetryRequest, batched UDP inbound reads with TProxy
  write-back, one shared file watcher for local rule-sets, QUIC error wrapping
  and the OpenConnect Fortinet password-cache fix. The core reports
  `1.14.8-6ae604201`.

## [0.9.38] — 2026-12-01

### Changed

- **Kernel sync:** sing-box 1.14.4 → 1.14.7 (fork branch `starveil-1.14.7`,
  the six patches replayed). The REALITY ML-KEM patch needed adapting rather
  than replaying: 1.14.7 removed the unconditional post-quantum strip and the
  ALPN workaround, so the conditional strip is re-applied to the new handshake
  and the ALPN override is gone (upstream now sets `NextProtos` on the TLS
  config before the handshake). The toolchain moves to Go 1.26, which 1.14.7's
  `go.mod` requires.

## [0.9.37] — 2026-11-15

### Changed

- **The day standby ring is one step deeper.** Amber at #D97706 measured
  2.79:1 against the page, under the 3:1 bar a state indicator has to clear;
  #C46A04 gives 3.40:1 on the page and 3.88:1 on a card. The colour still reads
  as standby — not the connected green, not the blocked red, not the brand
  gradient — and the night value (10.14:1) is unchanged. The pair is now
  asserted in `ContrastTest`, so a future edit fails in CI instead of on a
  screen.

## [0.9.36] — 2026-11-15

### Changed

- **The traffic block dims by colour, not by opacity.** With no tunnel the
  numbers drop to secondary ink instead of the whole block being drawn at 38%,
  which was the app's only opacity-as-state and lighter than the fade the exit
  rows had already dropped for being unreadable on device. The labels, units
  and totals are unchanged; the block's height is unchanged.
- **The rule editor's first tile is its default.** The matcher grid now lists
  domain suffix first, so the most common kind is both the first tile and the
  pre-selected one, matching the action control. Stored rules are unaffected:
  the database and the config keep wire names, not positions.

### Fixed

- Two notes that had gone stale — the country field still described the 0.9.34
  fallback, the card still described the old glass surface — and a colour token
  (`veil`) that no longer had a reader.

## [0.9.35] — 2026-11-15

### Changed

- **The United Nations flag is gone.** Any node the GeoIP database cannot place
  now takes the device's own region, and a node with no country at all simply
  has no flag. The database is IPv4-only, so this is what puts a flag on every
  IPv6 node — including the home tunnel the user was looking at.

  This is a **best guess, not a lookup**: a foreign IPv6 node will be labelled
  with the phone's country, and a guessed country is treated like a looked-up
  one by the country filter and the region grouping. The proper fix is an IPv6
  GeoIP table, which is a separate piece of work.

- **The session card is the page's card colour again.** The tint added in
  0.9.33 read as a second kind of card rather than one live one, and the brand
  blue is reserved for things you can act on. The "current" label, the exit
  rows and the card's place at the top already distinguish it.

## [0.9.34] — 2026-11-15

### Changed

- **A node behind a tunnel gets a flag.** The fallback for an address GeoIP
  cannot place used to cover private addresses only, so a Cloudflare Tunnel
  node resolving into 198.18/15 — a benchmarking range no public route
  reaches — still showed the United Nations flag. Non-routable now means what
  it says: private, loopback and link-local as before, plus carrier-grade NAT
  (100.64/10) and the benchmarking / fake-IP range (198.18/15). Such a node is
  a tunnel or a private build and is most likely in the phone's own country.
  A public address the database does not know is still unlabelled.

## [0.9.33] — 2026-11-15

### Changed

- **The disconnected ring is amber.** Grey read as switched off; amber says
  standby — the control is at rest and a tap connects. The ring and the star
  inside it take the same colour, solid and still, and the colour is fixed in
  both themes: it never follows the accent preset, and it is not the warning
  colour, because nothing is wrong.
- **The session card is tinted, and its row says "Current".** Two white cards
  with the same rows left the reader to work out which one was live. The card
  that holds the tunnel now has its own face and an inline label after the node
  name; the recent card stays plain, and its rows carry no label.
- **A node on the local network takes the device's country.** GeoIP cannot
  place a private address, so a home node was labelled with the United Nations
  flag — which says "somewhere else" about a machine in the same room. Private,
  loopback and link-local addresses now get the device's own region; a public
  address the database does not know still gets no flag.
- **The home rows show the latency alone.** "407 ms · online 100%" was either
  no information or wrong for a node the tunnel is carrying traffic through,
  and nothing on screen defined its window. Availability still ranks nodes for
  automatic selection and is still drawn on the health card.

### Fixed

- The last of the floating add button: an unused import and two comments.

## [0.9.32] — 2026-11-14

### Changed

- **The Nodes page is the list.** The mode switch, the search box, the filter
  chip strip and the floating plus are gone. A pinned row states automatic
  selection, names what it picked and how fast it is, and is itself the way
  back to automatic. Search and filtering are one bar that scrolls with the
  list; the funnel opens a sheet with favourites, the countries the list holds
  and its groups. Each group is a card with its mode, its count, a button that
  measures just that group and a fold; the bar's refresh measures everything.
- **Node rows are quieter**: regular-weight names, a second line that is only
  the address, and the current node marked by a check at the end of the row.
- **Region marks are inline again.** The flag is part of the name at the name's
  size — no circle, nothing taller than the line to crop — and a node whose
  country cannot be resolved shows the United Nations flag instead of nothing.
- **The About page uses the hub's icon beds**: a toned rounded square with the
  glyph in that tone's ink, rather than a bare outline.

## [0.9.31] — 2026-11-14

### Changed

- **The recent card lost its header.** The clock glyph and the "Recent"
  caption are gone, so the first row meets the card's top edge and the page
  fits a 360×800 window with three recent rows without scrolling.
- **The node name and its flag came down the scale.** The name is 14sp body
  text and the region mark a 14dp circular badge — flags are centre-cropped to
  the circle, and a node whose country cannot be resolved shows a globe of the
  same size instead of no mark at all.
- **The exit dialog shows the previous session.** Below the live rows it lists
  the last session's exit IP, latency and start time, or says there is none
  yet.
- **The hub's About row no longer ends in the version number**, which the
  About page already shows.

### Fixed

- Tapping the exit while disconnected now says it cannot probe, instead of
  doing nothing. It still does not probe: without a tunnel a probe would
  measure the phone's own connection and overwrite the last session.

## [0.9.30] — 2026-11-14

### Changed

- **The home page has one card and one control.** The node card and the exit
  card are one card with a hairline between them: the node on one line (flag,
  name, latency, availability), the exit's three rows below it. Both halves
  are real buttons — a keyboard or a D-pad can focus them and sees a focus
  ring.
- **The auto/manual control moved to the Nodes page.** A labelled "Selection —
  Fastest / By hand" row sits above the search field; the group mode stays
  where it was, in a group's long-press menu.
- **The recent rows are one line each**, under a header inside their own card.
  The brand rule under the home title is gone.

### Fixed

- The page fits a 360×800 window at its fullest (a selected node and three
  recent rows), and at the largest font size nothing is cut: the traffic block
  grows instead of clipping its total, and an exit value may take a second
  line.

## [0.9.29] — 2026-11-13

### Changed

- **The home shortcuts are gone.** The four added in 0.9.27 left with this
  release: the hub already holds them, and on the home page they cost a
  permanent row between the state and the exit. The page now ends at the exit
  card and the recently used list.
- **The exit card is permanent.** Three rows at one height in both states:
  exit IP, exit latency and the session clock. Disconnected shows the last
  session's snapshot in secondary ink — not a dimmed card, not a blank — and
  the two data rows read "Last exit IP" and "Last exit latency", so the state
  does not rely on colour alone. A running tunnel with no answer says "not
  measured"; a failed probe says "probe failed" and writes a WARN to the log.

### Added

- **Recently used nodes.** Up to three nodes the app has actually connected
  to, newest first, current excluded, under the exit card. Tapping one selects
  it through the same path the Nodes page uses; a deleted node leaves no row.

### Fixed

- **The disconnected card's clock belongs to its snapshot.** A session that
  never reached an exit could date an older address; the three rows now always
  describe one session.

## [0.9.28] — 2026-11-12

### Changed

- **Home copy and page material.** The ring's state is Title Case and one line
  ("Disconnected"), and the line under it no longer repeats the ring's own
  "Tap to connect". The three background blooms are fainter and stay round on
  a tall screen, and the node card no longer draws a diagonal weave — on a
  phone it read as a smudge rather than as material.
- **Protocol tags carry a family colour.** TLS proxies are blue, Shadowsocks
  purple, QUIC transports green and WireGuard amber; the text uses the
  text-safe ink for each family.
- **Cards move under a finger.** A tappable card scales to 98% for 120ms on a
  touch screen; the Fire TV, which has no finger, is unchanged.

### Added

- **Skeleton rows** while the node list is being read.
- **A brand rule** under the home page's title: 28×2dp of the brand gradient.
- **A node detail sheet.** Long-press now opens a header with the protocol
  tile, the name, its group and its address, followed by the latency curve
  when the node has samples.

## [0.9.27] — 2026-11-12

### Added

- **Home shortcuts.** The home page ended at the node card and left the lower
  half of a tall phone blank. One card under it now carries the four
  destinations the bottom bar does not list — scenes, diagnostics, logs and
  settings — drawn in the hub's own tone beds, so the two pages share one icon
  grammar. Each tile opens the same route the hub uses; the home page still
  owns no navigation of its own.

## [0.9.26] — 2026-11-05

### Changed

- **The hub's about row is an icon like the others.** It carried the full
  composite mark inside its bed — a filled tile inside a rounded square, and
  the loudest pixel on a page of stroked glyphs. It now draws the brand star as
  a stroke in the purple pair (light violet ink, light violet on the dark
  page), matching the six rows beside it. The composite mark keeps its proper
  homes: the launcher, the About page and the README facade.

## [0.9.25] — 2026-11-05

## [0.9.25] — 2026-11-05

### Changed

- **Launcher star sits smaller.** The adaptive foreground and monochrome
  layers now place the star at 54% of the canvas (was 59.4%), which on a
  launcher that enlarges the adaptive canvas reads as the same margin as its
  neighbours instead of touching the corners. Background, composite, legacy
  PNGs and the README image are unchanged — the static square keeps its
  original proportions.
- **About mark has rounded corners.** The 84dp brand image is clipped at the
  same corner ratio as the launcher mask, so the icon and the About page show
  one shape rather than a tile and a square.
- **Teal accent retired.** Five accents become four plus "follow system":
  teal sat a hue away from pine and made the row read as two greens. A stored
  TEAL resolves to the default blue; nothing else in the settings is touched.

### Removed

- **Appearance preview card.** The miniature under the appearance card is
  gone. The settings page already recomposes live — the segmented control, the
  swatches and the text size change the page itself the moment they are
  touched — and the card's static ring did not match the home ring's shape, so
  it taught the wrong picture rather than a preview of the right one.
## [0.9.24] — 2026-11-05

### Added

- **Follow-system accent.** The accent list gains "follow system" as its first
  entry: on Android 12+ the theme resolves the wallpaper's Material palette
  (primary / primaryContainer / onPrimaryContainer) and follows it; on older
  platforms the row is greyed with a caption rather than hidden, and the theme
  falls back to the default blue. The default does not change.
- **Appearance preview.** A miniature of the home page under the appearance
  card — the brand gradient ring, the star, four sample lines and a corner
  badge — redrawn from the theme it is drawn in, so day/night, accent and text
  size land the moment they change. It reads no state and holds no data.

### Changed

- **Final icon.** The launcher (adaptive background / foreground / monochrome),
  the in-app mark (hub about row, About page) and the README facade all move to
  the delivered final artwork: full-bleed brand gradient with the white
  four-point star and its concentric cutout. The old C2 artwork is removed.
- **Accent naming.** The accent setting reads 强调色 / 強調色 in Chinese
  (English was already "Accent colour"); storage keys and enum names are
  unchanged.

## [0.9.22] — 2026-11-04

### Added

- **Rule hit counts.** Every routing decision the kernel reports is counted by
  rule and outbound — once per connection, not once per event — and shown on
  the rules page (per rule, per subscribed pack, per preset set). The
  diagnostics page gains a distribution card: the busiest rules, the rules in
  force that have never matched, any count whose rule is gone, the window's
  start time, and a confirmed reset. Counts are batched in memory and written
  every 30 seconds or every 100 events; destinations are not recorded.
- **Connection-level actions.** Each open row on the connections page can be
  closed, and the header closes every connection after a confirmation. A
  refusal is reported in a Snackbar. Built on `CommandClient.closeConnection`
  / `closeConnections`, which libbox already exposes — no fork change.
- **End connections on node switch (off by default).** A settings switch: when
  on, changing the node or group closes every open connection before the
  tunnel is rebuilt, instead of letting sockets finish on the old node.
- **External automation.** A no-UI exported activity accepts
  `com.justnpcx.starveil.action.START` / `.STOP` / `.TOGGLE` from Tasker,
  MacroDroid or `adb shell am start`. Idempotent, asynchronous, and it opens
  the app when VPN consent is missing rather than failing silently. See
  `docs/23-automation.md`.

### Decided

- **No fallback or load-balance outbound groups.** sing-box's outbound groups
  are selector and urltest only; availability is already handled in the app
  (urltest health selection plus drop recovery). Recorded with the rest of the
  gap analysis in `docs/24-decisions.md`.

## [0.9.21] — 2026-11-04

### Fixed

- **Exit card appears behind a Cloudflare front.** The probe now tries three
  endpoints in order — the trace behind a hostname, the IP literal, then a
  non-Cloudflare echo — instead of one IP literal whose certificate the edge
  does not always match. A connected tunnel that cannot be measured says so
  ("exit not measured", tap to retry) instead of drawing nothing, and every
  failed endpoint leaves a WARN with its reason in the log ring and on the
  diagnostics page.

## [0.9.20] — 2026-11-03

### Added

- **Traditional Chinese (zh-Hant).** All 829 strings are translated, the
  language page lists 繁體中文, and `values-b+zh+Hant` serves zh-TW, zh-HK and
  zh-MO. The page now compares the full locale tag instead of the bare
  language code, so the simplified and traditional rows no longer light up
  together; Android 13's per-app language list offers it too.
- **GitHub entry on About.** One row under Open-source licences opens the
  project page in the browser. The repository address comes from the update
  checker's constant rather than a second copy of the string.

### Changed

- **Home shows one number per meaning.** The health card is gone: the node
  card's sub-line carries latency and availability and opens the curve, the
  latency label reads "node latency", and the exit card's second row reads
  "exit latency". A disconnected tunnel leaves one grey "last exit" line
  instead of a live-looking card.
- **Nodes page keeps its bottom corners.** The list card now has the same
  bottom margin as its sides, so the lower rounded edge is no longer cut by
  the navigation bar; an empty list shows a line instead of a blank card.

### Fixed

- **Connections clock column.** Rows whose start the kernel never reported
  (0) were formatted as 08:00:00; they now show —, as do starts in the future.
- **Stale exit values on Home.** While disconnected, the exit IP and smoothed
  latency keep the last reading and are prefixed with "last" instead of
  reading as current.

## [0.9.19] — 2026-11-02

### Fixed

- **Restore the trimmed libbox build.** Starveil's build script now owns the
  protocol tag list, so the 1.14.4 rebuild no longer pulls unused
  OpenVPN/OpenConnect, Tailscale and other outbounds into the APK. arm64
  `libbox.so` returns to 58.90 MiB and the arm64 release APK to 31.42 MiB.
  All seven supported protocols pass device connectivity checks.

## [0.9.18] — 2026-11-02

### Changed

- **Kernel sync:** sing-box 1.14.3 → 1.14.4 (fork branch `starveil-1.14.4`, with the six patches from `starveil-1.14.x` replayed unchanged).
- **Node actions are grouped by purpose.** Edit and the staged test come first,
  management actions sit together, and deletion is separated as the dangerous
  action. The menu is text-only and shows the current front beside Chain proxy.
- **Rule status uses rows rather than footnotes.** Rule sets put the update
  action beside the title with a status-dot line below, and Local network direct
  has an Always on badge. The selected accent colour has a visible outer ring.

## [0.9.17] — 2026-11-01

### Added

- **Chain proxying with one front node.** An exit node can now dial through a
  Cloudflare-fronted or other fast entry node while the destination sees the
  dedicated IP of the exit. The chain is an attribute of the node being set,
  not a new node type, and it applies only to that node — no rule or preset is
  changed. Latency and health measure the whole chain, and a deleted front is
  reported before the exit falls back to a direct connection.
- **Chains survive sing-box JSON import and export.** A `detour` to another
  outbound becomes the node's front and is written back on export. A single-node
  share link cannot carry a second node: the share sheet explicitly says that
  the front setting is not included instead of dropping it silently.

### Fixed

- **A working tunnel can clear a stale unreachable verdict.** A successful exit
  request now writes a successful health sample, and the node row follows the
  latest sample rather than keeping a window-level POOR verdict after recovery.
- **DNS failure is no longer reported as a dead node.** Resolution and connection
  failures have separate results and wording; a resolver that returns no address
  does not create an unreachable health sample.
## [0.9.16] — 2026-11-01

The rule sets stop being a snapshot taken at build time, and Play downloads stop
stalling under the mainland preset.

### Added

- **Rule sets update themselves.** Once a week, in the background, the app asks
  the upstream branch for its head, fetches the three files at that commit from
  either mirror, checks every one of them before writing anything, and swaps the
  batch in atomically. The previous generation is kept, so a bad batch has
  something to go back to. A failed check changes nothing and says nothing.
- **The core sets ship inside the APK.** A fresh install with no connection at
  all still gets a working mainland preset — the bundled copy goes through the
  same hash check as a download, so a build that shipped the wrong bytes is
  refused rather than trusted.
- **A Google exception under the mainland preset.** The hosts a Play download
  uses are in the upstream mainland list, so the preset sent them direct and the
  download sat at 0%. A rule ahead of the mainland set sends them through the
  proxy instead. The set is fetched only while that preset is on.
- **The rules page shows how old the rule sets are** — the upstream commit's
  date, not the install time — with a button to check now.

### Fixed

- **An update no longer gets undone by the next connect.** The read path only
  accepted the hash pinned at build time, so the first connect after an update
  discarded the new files and fetched the old ones back.
- **A file restored from the bundled copy drops the version stamp.** The stamp
  described a generation that was no longer on disk, and the rules page showed
  its date anyway.

## [0.9.15] — 2026-11-01

Four screens were each drawing their own version of the same control, and one
of them was printing a number that read as a bug.

### Changed

- **Every filter row is one component now.** The connections page had its own
  scrolling row: its first chip sat on the page margin, its last chip was cut
  by the screen edge, and there was no fade to say the row continued. It uses
  the same row the node list and the log page use, which now fades at both ends
  — and only where there is something beyond the edge.
- **The group panel is a bottom sheet.** A dialog put four text buttons in the
  middle of the screen and explained its own constraints under a greyed-out
  control. The sheet has three parts: what the group is (name, subscription or
  local, how many nodes), what mode it runs in (the three choices, applied on
  tap, with one line about the one in force), and what can be done with it
  (connect, refresh, rename), with delete set apart below a gap.
- **A folder hides the connect row rather than disabling it.** A folder is not
  something you connect through; the mode line already says what it is for, so
  the row is simply not there.

### Fixed

- **A transient message no longer sits over the add control.** The latency
  reading stayed on screen long after it stopped being news, on top of the one
  control the page is built around. It now clears itself after 2.5 seconds, a
  new message replaces the old one instead of queueing behind it, and the
  message sits above the add control rather than on it.
- **A connection with no usable start shows a dash, not thirty-nine years.**
  The kernel reports a start of 0 for a connection it only saw the end of, and
  subtracting that from the current time produced "20891617m 43s". Durations
  now read in seconds, minutes, hours or days, and an unusable start is a dash.

## [0.9.14] — 2026-11-01

A subscription that could only be reached from outside the network, and an
import that said it worked while the group stayed empty.

### Added

- **Updating a subscription through the tunnel.** Android keeps an app's own
  traffic out of its own tunnel, so a subscription URL this network cannot
  reach always failed — even with a working node connected. Settings → Advanced
  now offers the choice; off (the default) fetches directly, on dials the
  loopback proxy the kernel listens on. It only applies while the tunnel is up:
  a port with no kernel behind it would hang the fetch.
- **Subscription diagnostics.** One line each for the byte count, the format
  recognised, how many nodes survived, and the kind of failure — enough to tell
  a blocked URL from an unreadable one. Logcat tag StarveilSub.

### Fixed

- **An import into an existing empty group reported success and stored
  nothing.** A group left behind by a failed first import kept that state
  forever: the refresh said "41 nodes" and the group stayed empty. The importer
  now reads the group back through the same column the node list uses, and
  rebuilds the group and writes again when it comes back empty.

## [0.9.13] — 2026-11-01

Two things a Cloudflare-fronted subscription found: a link shape that produced
no Host header, and a resolver whose certificate could not be checked. 0.9.12
was folded into this release before it shipped.

### Added

- **ECH.** Panels ship it on by default and this app used to drop it on the
  floor. The link parameter, Clash's ech-opts block and sing-box's tls.ech are
  all read now, the block is emitted to the core, and an export writes the
  parameter back. Without it the tunnel still works — Cloudflare does not
  require ECH — but the SNI goes out in clear.

### Fixed

- **A WS link that names the host only as its SNI gets a Host header.** Those
  links carry one name, used as the certificate and as the routed host, and the
  parser took only the host parameter: the core then dialled the address and
  Cloudflare answered 403, which the app reported as a connected tunnel
  carrying nothing. The Clash and sing-box JSON importers had the same gap.
- **The proxy resolver's certificate is checked against a name.** Dialling
  1.1.1.1 and verifying the certificate against 1.1.1.1 only works when the
  endpoint returns an IP SAN; through a Cloudflare-fronted relay it does not,
  and every foreign name failed to resolve while domestic names were fine. The
  dial target is unchanged; the TLS server name is now cloudflare-dns.com.
- **The early-data hint on a WS path becomes real early data.** ed= is lifted
  out of the path and emitted as max_early_data with the
  Sec-WebSocket-Protocol header, and put back on the path when the node is
  exported.

## [0.9.11] — 2026-10-31

The hub is grouped by purpose, Settings stops pretending to be a dashboard, and
the diagnostics page becomes the one place that answers "what is going on".

### Changed

- **The hub has two groups.** Diagnostic tools — self-check, connections, logs,
  the exported bundle — and App — scenes, settings, about. Connections and the
  bundle used to be reachable only from inside Settings, which is not where a
  tool belongs.
- **Settings is preferences only.** The six diagnostic rows moved to the
  diagnostics page; the local API switch sits in a new Advanced group. Search no
  longer offers a row that is not on the screen.
- **The diagnostics page holds the DNS card.** Sampling, the p50 summary and the
  per-query log moved here from Settings, beside the self-check that reads them.
- **Scenes has one entrance.** The rules page carried a second copy of the row;
  the hub is its home.

## [0.9.10] — 2026-10-31

Two small corrections: where the add panel's tiles put their content, and what
the navigation bar's own comment claims about its presses.

### Fixed

- **The add panel's tiles are centred.** The icon, title and subtitle sat against
  the left edge with the rest of the tile empty, which reads as a layout mistake
  beside buttons and empty states that are centred everywhere else. The fix is in
  the shared tile, so every panel that uses it follows without a per-page patch.
- **The navigation bar's comment no longer promises a ripple.** It still described
  a press ripple bounded to the slot — exactly the behaviour 0.9.9 removed. A
  maintainer reading it would have put the shape back.

## [0.9.9] — 2026-10-31

The navigation bar stops reacting to touch, the app learns a second language, and
the palette opens up — a little.

### Added

- **Language, in the app.** Settings → General → Language offers System default,
  简体中文 and English, through the platform's per-app locale, so Android 13's own
  "App language" page shows the same choice and the two cannot disagree.
- **Five accent presets and three text sizes.** Star blue, violet, teal, pine and
  amber, each remapping only the accent family — the brand gradient, the icon and
  the semantic colours stay put. Text can be standard, large or largest; the home
  page's one-screen promise holds at standard and is allowed to scroll above it.

### Fixed

- **The navigation bar no longer reacts to a press at all.** The slot-sized ripple
  from 0.9.8 was still a shape appearing under the finger; a tab now changes
  colour and nothing else, the way the phone's own tab bar behaves.
- **A new text size applies while you watch.** Density is read when text is
  measured, so changing it left the screen that had already laid its text out
  untouched — the setting looked broken until the app restarted. The tree is now
  rebuilt on the change, which is what the system does when its own font size
  moves; the navigation stack survives it.
- **Segment labels are no longer cut off.** An equal-third segmented control
  painted the next pill over the tail of a long label — "Follow system" showed as
  "Follow", without even an ellipsis. Segments now take width in proportion to
  their text where the caller asks for it.

## [0.9.8] — 2026-10-31

Two things the phone found in 0.9.7.

### Fixed

- **One filter, one lit chip.** Favorites and the group were two separate flags,
  and choosing a group never cleared favorites — so two chips could be on at
  once and the list showed the intersection of two filters, which was usually
  nothing. The filter is one value now (all / favorites / one group), the chips
  and the list both read it, and six filter moves are covered by a unit test.
- **The navigation bar's press is the slot, not a pill.** Material clips its
  ripple to the 64x32 indicator, so every tab tap flashed a pill-shaped block
  even though the indicator was transparent. The item is drawn here now: equal
  slot, icon and label, ripple bounded to the whole cell, selection still the
  accent colour and a heavier label.

## [0.9.7] — 2026-10-31

Polish pass: the button that was not centred, the page that was flat in daylight,
the home screen that still needed a scroll on a 714dp phone, and the message bar
that never appeared.

### Fixed

- **Button labels are centred.** Surface lays its content out from the top-left,
  so a button stretched to half a card had its text pinned to the corner. Both
  button shapes now centre their content in both directions, and a form's save
  uses the selected fill (selBg + selInk) while cancel stays a ghost outline.
- **The home page fits a 714dp phone without scrolling.** The bottom air, the
  status slot, the gap before the node card and the top gap are all sized by the
  tier now; an empty status slot costs nothing below the standard tier, and the
  first-connect hint stops repeating what the ring already says.
- **Daylight has depth.** The light page moves from #F6F7F9 to #EDF0F4, rules
  and segment troughs darken a step, and cards carry the two-shadow pair a light
  interface usually uses. Dark mode is untouched.
- **The message bar appears.** Material's SnackbarHost drew nothing on the nodes
  page — the slot was alive and the message was there for its full four seconds,
  but not one pixel was painted. The app now draws the bar from the host state
  itself; the same state class, the same timeout, the same action.

## [0.9.6] — 2026-10-31

Four things the phone found in 0.9.5.

### Fixed

- **The chip row keeps its margins.** The page margin sat inside the scrolling
  row, so a chip scrolled to the end touched the screen edge and the row no
  longer lined up with the search field above it. The margin belongs to the
  window now, with a fade on the right when there is more to scroll.
- **A rule is edited on a page, not in a dialog.** Four matcher choices in a
  narrow column, a hint that broke mid-sentence, buttons in a corner and the
  add button peeking out behind the scrim — all of it was the dialog. The rule
  editor is a full page like the node editor: equal 2×2 tiles, one-line hints,
  a three-way segmented action, and two equal buttons at the bottom.
- **Export and restore fill the card.** Two buttons sized to their own text sat
  in the left half of a wide card and read as a group that had failed to centre
  itself.
- **A group exists from the moment it is created.** The chip row only drew
  groups that already had nodes, so a new folder was invisible; it is drawn
  now, empty ones included, and creating one switches the filter to it and says
  so. Deleting a folder asks what to do with its nodes instead of deciding.

## [0.9.5] — 2026-10-31

Three things the phone found that the desk did not.

### Fixed

- **The home page fits the screen it is on.** The fixed stack overflowed a
  700dp phone by a few dozen dp, so the health card needed a scroll on a page
  with air to spare above the ring. It now compresses in two steps — 680dp and
  below — while the ring stays 204dp and an 872dp screen keeps the 0.9.4
  composition pixel for pixel. Scrolling stays as the last resort.
- **"Check for updates" can install the update.** On the about page the row
  only ever re-checked, so a phone that had found 0.9.5 could not download it.
  The row now follows the state: check, then download, then hand the file to
  the installer, with a spinner while it works and a retry when it fails.
- **Importing a subscription looks like every other import.** It was a bare row
  with a chevron that unfolded a form; it is a tile now, opening its own page
  inside the panel, and it disappears when the clipboard already holds a
  subscription — one door per import.

## [0.9.4] — 2026-10-31

复查整改：首页在短屏上够得着，导航栏只剩一种选中信号，证据页重拍。

### Removed

- Two dead row composables in the settings screen, left behind when the about
  section moved to its own page.

### Fixed

- **The home page scrolls in portrait too.** It only scrolled in landscape, so a
  640dp-tall phone clipped the health card behind the navigation bar with no
  gesture that could bring it back. The column now scrolls in every
  orientation; on a tall screen the content is shorter than the window and
  nothing moves.
- **Navigation selection is colour, not a pill.** The selected item is the
  accent — icon, label and a heavier label weight — and the bar no longer draws
  a shape behind it. Press feedback is Material's own ripple, one layer.

## [0.9.3] — 2026-10-31

Navigation settles on the platform's own bar, the pages behind it get a hub, and
the add panel stops offering the same import twice.

### Added

- **Standard navigation bar.** A full-width Material `NavigationBar`, 80dp, with
  four destinations — Home, Nodes, Rules, More — a 64x32 selected pill, 24dp
  glyphs and labels that never hide. Every page has exactly one active item;
  the secondary pages light the hub.
- **The hub.** One card, five rows — scenes, logs, diagnostics, settings, about —
  each with its own semantic colour, and the version on the about row.
- **The about page.** The mark at 84dp, the name, the version, four entries
  (updates, what it does, privacy, licences) and a colophon.
- **The plus disc.** A 56dp disc with the brand gradient drawn as a 1.6dp ring
  and a 26dp glyph, on the nodes, rules and scenes pages only. Nodes opens the
  add panel; rules and scenes open their create dialogs.
- **Health card rows.** Exit IP and a smoothed round trip, each labelled.

### Changed

- **Add panel.** The clipboard card and the clipboard tile are mutually
  exclusive: with something importable on the clipboard the card is the one-tap
  import and the tile is gone; without it the tile is the only door and opens
  the paste form. The masked preview shows protocol, host fragment and port —
  never the credentials.
- **Switches** are Material's own, with the task book's colours: a 16dp thumb
  when off, a 24dp thumb with a tick when on, and a deep-blue thumb at night.
- **Settings** no longer carries an about card, and ends with backup and restore.
- **Node rows** show the protocol on the first line, so two nodes with one name
  are told apart without opening either.

### Removed

- The floating capsule navigation, the navigation drawer, and the page-level
  insets that existed only to clear them.

## [0.9.2] — 2026-10-30

Interaction and ergonomics overhaul, critical bugfixes, power saving, and database batching.

### Added

- **Floating capsule navigation.** A modern 44dp floating pill navigation island
  at bottom-center across the three primary views (Dashboard, Nodes, Rules).
  Expands active items with fluid spring animations and haptic feedback, while
  maintaining full clearance for the corner FAB and drawer navigation.
- **Batch database APIs.** Added `upsertAll` and single-column `setCountry` in
  `ProfileDao` and `ProfileRepository` for high-throughput node imports and
  in-place GeoIP updates without rewrites or UI re-render storms.

### Changed

- **Background radio and JNI hibernation.** Dashboard ViewModel now observes
  lifecycle transitions (`ON_START` / `ON_STOP`), immediately suspending the
  1-second kernel JNI polling and 30-second exit probe HTTP requests when
  backgrounded or navigated away, eliminating idle battery drain.
- **Macrobenchmark suite.** Upgraded `BaselineProfileGenerator` and
  `NodesScrollBenchmark` with robust bilingual UI Automator selectors and
  capsule/drawer compatibility.

### Fixed

- **Group filter isolation.** Selecting a node group chip in `ProfilesScreen` no
  longer causes other group chips to vanish; valid non-empty groups are preserved
  globally from the unfiltered dataset.
- **Rules list bottom clearance.** Replaced short bottom padding with
  `StarveilSpacing.fabClearance` so the final rules card is not obscured by the
  FAB or capsule.

## [0.9.1] — 2026-10-30

The add flow, rebuilt. 0.9.0 shipped a speed dial of pills on the nodes page and
a pair of header buttons on the other two; this release replaces all three with
one panel, and works through the details the 0.9.0 screenshots turned up. The
tunnel, the routing engine and the protocol code are untouched.

### Added

- **One create entry, three pages.** A 56dp gradient FAB opens the same
  content-height sheet on Nodes, Rules and Scenes; only the sheet's content
  changes. The node page's pill stack, the rules page's header button and the
  scenes page's button are gone, and the node page no longer offers "new
  scene" — a scene is not a node.
- **Clipboard import.** The panel reads the clipboard once when it opens and
  offers what it finds as a card at the top; the nodes page reads it once on
  resume and shows an in-page bar. Content is deduplicated by hash, so the same
  link is offered once. With nothing usable the tile is greyed out and says
  why, rather than failing on tap.
- **A full-screen scanner.** CameraX preview, a 24dp viewfinder, torch, gallery
  decoding, and continuous scanning: it counts what it has read instead of
  closing on the first code, flashes the frame and gives one haptic tap. A
  scanned subscription URL asks whether to import it as a subscription.
- **Manual add in two taps.** The protocol picker dialog is gone; the editor
  opens directly and carries the protocol as a chip row. A "paste a link" row
  fills every field and collapses into an undoable receipt. Transport, TLS and
  REALITY sit behind one "advanced" row.
- **Import feedback.** The list scrolls to the row an import produced and
  flashes it for 1.2s. A batch reports how many landed and how many lines
  failed; a link that resolves to a node already in the list adds nothing and
  points at the existing row instead.
- **Empty states with both ways in.** The nodes page centres the brand star as
  an outline and offers "add node" and "import a subscription" — the second
  opens the panel with the subscription row already unfolded.

### Changed

- The editor's save action is a sticky bar that names the first missing field
  ("still missing: port") instead of greying the button out, and pressing it
  scrolls to that field and focuses it.
- Subscription imports finish inside the panel: the sheet stays open, reports
  what arrived and offers a jump to the group. An unnamed subscription is named
  after its host instead of every one being called "Subscription".
- Rules can be created in the panel — type, match value and action — with the
  full editor one row away. A new rule is highlighted in the list for 1.2s.
- Scenes are named in the panel and then handed to the existing editor.
- Diagnostics (renamed from "rule test") gains a paste button, three example
  chips and a result area that fills the page instead of leaving the bottom
  half blank.
- Settings: the Kill Switch card and the backup card have headings, and export
  and restore are outline buttons rather than bare text links.
- The drawer's selected row is a pill inset 12dp on both sides; Scenes,
  Diagnostics and Home have their own glyphs; the header carries a
  display-only connection state.

### Fixed

- **Two nodes whose names differ only past the ellipsis are now
  distinguishable.** The collision test runs on the truncated prefix, and the
  suffix prefers the port, then the protocol, then an ordinal. The second line
  elides the host in the middle and keeps the port as its own segment, so
  "which port" is never the part that gets cut.
- One filled star per row: the gradient star means "the tunnel is on this
  node", and the favourite mark is an outline on the second line.
- The exit row says "exit round trip … (measured through the node)"; the health
  line says its EMA is smoothed from node probes. Three numbers, three stated
  sources.
- The page bloom is confined to the home page and the drawer header; the
  connection card's gauze stops at the information area and no longer runs
  under the segmented control.
- The local-network note is a footer of the preset card — built in, in force
  for every preset — instead of reading as a footnote to "Global direct".
- Lists clear the gesture bar at the bottom.

## [0.9.0] — 2026-10-30

Scheme six: the navigation and the palette are new. The tunnel, the routing
engine and the node picker are unchanged.

### Added

- **A drawer, and no bottom bar.** Pages are reached from a 280dp drawer:
  Pages (Home, Nodes, Rules, Logs), Settings and diagnostics (Settings, Scenes,
  Diagnostics), About (repository, changelog, issues). Each destination keeps
  its own scroll and filter state.
- **A day and a night table.** One token set per mode, every Material role
  mapped explicitly — including the three tonal containers that used to fall
  back to Material's lavender. Follow system, day, or night, persisted in
  DataStore; the top-bar button is a shortcut to the same setting.
- **A C2 adaptive icon.** The star is the icon; the gauze is clipped inside it,
  and a monochrome layer follows the system's themed icons.
- **A node-page speed dial.** Add node, import subscription, new scene. Each
  opens a centred dialog, not a bottom sheet.
- **A persisted auto/manual node mode.** Choosing a node by hand writes manual;
  choosing auto picks now and survives a restart.
- **Four node states**: untested (hollow), online (accent dot + latency),
  timeout (red), selected (brand star + accent outline), with selected and
  timeout allowed to coexist.
- **A compact About card** with the C2 mark, version, kernel, update/privacy
  buttons and the three repository links.

### Changed

- The home ring is a fixed 204dp; connected draws the brand gradient, idle the
  grey ring. The centre is the star, the state, and one line of instruction.
- The connection card carries the gauze and a two-segment auto/manual control;
  the card is opaque, the lists stay opaque.
- Node chips are generated only for groups that hold nodes. Subscription-backed
  groups no longer produce a chip.
- Search fields, chips, switches, dialogs and the type scale follow the new
  token table. Page titles are 22/700, card titles 17/600, numbers are tabular.
- The system bars take the page colour in both modes, with the icon grade
  following the theme.

### Removed

- The bottom navigation bar and its variants.
- The first-run onboarding flow; the home ring, the Nodes empty state and the
  FAB already carry the same actions.
- The Subscription chip and the scene FAB.

### Fixed

- Auto/manual no longer sticks in one direction; the mode is persisted.
- Empty groups no longer leave a chip behind after a subscription refresh.
- Dark-mode text that had fallen back to Compose's default black on the scene,
  rule-flow, editor, empty-state, keep-alive, per-app and privacy screens.
- System-bar seams on secondary pages.

## [0.8.7] — 2026-10-26

### Added

- **A live connection table.** Settings → Data, security and diagnostics →
  Connection details. One row per connection the kernel decided: time, app,
  domain, node, rule, bytes, duration, and whether it is still open. The
  kernel's events carry byte *deltas*, not totals, and an update event carries
  no connection object at all, so the table folds NEW/UPDATE/CLOSE into one
  row and accumulates the counters itself. Filters: app, node, rule, and a
  Live/All switch. The latency column is the exit node's measured latency —
  the kernel records no round-trip time per connection, and the screen says so.
- **A per-query DNS log.** The aggregate ring now has a 100-entry companion
  that keeps the name, the resolver, the duration and the outcome. The screen
  says "GeoIP probe, not tunnel DNS" before it shows a number, because the ring
  is fed by the app's own DoH lookups for node hostnames, not by the tunnel.
  Export is a preview then a copy: domains and timings, never the resolver.
- **A staged node test.** Long-press a node → Staged test. DNS, TCP, TLS and
  HTTP, always four rows, each with a duration or a stated reason it does not
  apply: UDP protocols are not probed with TCP, REALITY is not probed with a
  plain TLS handshake, and no proxy protocol here is HTTP. Diagnosis only —
  the health score is not touched.
- **A diagnostic bundle** for a GitHub issue. Versions, counts, DNS, the leak
  result and the last 100 log lines — never a link, password, UUID, token,
  subscription URL, node address or API token. Exact values are removed first,
  then the shapes; the preview is the only thing between the bundle and the
  clipboard, and nothing is uploaded.
- **Search in Settings.** Filters the four groups by their titles and
  descriptions, plus the words people actually type ("kill", "vpn", "backup").
- **Favorites.** Pin a node from its long-press menu; pinned nodes sort first
  and the Favorites chip shows only them. Schema v6 adds `profiles.favorite`.

### Changed

- **The home health card is a summary again.** Availability plus one sentence,
  with the curve one tap away and a legend that separates availability, latency
  EMA and loss dots. An empty reachable set says why in words instead of
  leaving a row of red dots to be read as "the tunnel is broken".
- **Scenes**: the empty state is a card with an example and a centred button,
  and creating a scene is a sheet whose save button sits above the keyboard.
  Wi-Fi names can be picked from the networks the device knows when the SSID is
  readable, with the text field still the whole input when it is not.
- **Rules**: the four matchers sit in two rows instead of a scrolling row with
  a fade, and the value field carries an example and a hint per matcher —
  written from the fields the config builder actually emits, so `domain` is
  exact and `domain_suffix` needs no leading dot. A rule can be moved to the
  top or the bottom in one action; a 35-rule list needed 34 taps before.
- **Settings' DNS row is one line of state** against the project's 30 ms p50
  budget, and taps through to the aggregate and the per-query log.
- **The exit line names both numbers** ("Exit IP … · round trip … ms") and
  taps through to address, round trip and measured-at. A first-connect hint
  ("tap the ring") appears once, in the slot that already existed, so showing
  and hiding it cannot move the ring.
- **Two nodes with the same name are told apart** by a host:port suffix, only
  when the names actually collide.
- **A selected node that is down says so** inline ("selected, unreachable").

### Fixed

- **The staged test reported "stuck at TLS" for nodes with no TLS.** A VLESS
  node with `security=none` was handshaken with a port that has no TLS, and
  the node was blamed for it.
- **Search fields had no clear button at all.** The node list passed an
  `onClear` the shared field never used; the only way out of a long query was
  the keyboard's backspace.
- **The rule test screen rendered its title twice** (app bar and page header).
- **Selecting a node changed the row's height.** The "selected, unreachable"
  warning pushed the second line onto a third one; it is one text now, with the
  warning as a red span, so the row height does not move.

## [0.8.6] — 2026-10-26

### Fixed

- **Domain rules now match anything at all.** The generated routing config had
  no `sniff` action, and a connection arriving at the tunnel carries only a
  destination address — the app resolved the name itself, or the hijacked DNS
  did it on the app's behalf. Every domain rule was therefore dead on arrival:
  the ad list sat above the preset and never fired, `geosite-cn` never fired,
  and a domain rule written by hand never fired. A sniffer now runs as the
  first rule, over TLS, HTTP and QUIC only, so a plain SSH or WireGuard
  connection is not held waiting for a name it will never send. On the Fire TV
  this turned `doubleclick.net` from a 301 through the proxy into a local
  rejection in 66 ms, and moved `www.baidu.com` from the proxy to
  `outbound/direct`.
- **Every input field has a border before you touch it.** Fields sat on a
  transparent fill with a white 75% outline, which is invisible on both the
  page and the dialog surface: the resting border was zero pixels. They now
  share one component with a visible `ink3` resting border and the accent
  border on focus, across six dialogs and three page-level fields.
- **A region group shows the nodes that are in it.** "United States" was an
  empty list because region groups are derived and own no nodes; the filter
  now matches by resolved region instead of by group id.
- **The matcher row says it can scroll.** A chip row cut off at the right edge
  looked complete; it now fades out when there is more to the right.
- **A rate never breaks its unit.** The value and the unit are separate
  texts, and `B/s` wrapped to `B/` + `s` on a narrow column. Both are
  single-line and non-wrapping now.

## [0.8.5] — 2026-10-26

### Added

- **The subscription's own quota, when the provider publishes one.** The nodes
  page shows `used / total · days left` from the `subscription-userinfo`
  header. Providers that do not send it get no line at all — a "no data" banner
  would be a permanent apology for something the user cannot act on.
- **Where traffic leaves, and how long the round trip takes.** The dashboard
  ends with one line: the address a third party sees, and the HTTPS round trip
  behind it. A proxy that silently fell back to the local connection looks
  exactly like one that works until that line says otherwise.
- **A wake that finds a dead tunnel rebuilds it.** Screen-off closes the sockets
  the kernel cannot see; on unlock the exit is probed twice, and only two
  failures trigger a rebuild.

### Changed

- **A new install starts on a policy that works**: mainland direct, everything
  else through the tunnel, ads blocked — stated in three lines at the top of
  the rules page, dismissed in one tap. The mode is derived from "no choice
  stored yet", so it cannot disagree with the routing actually in force.
- **The rules page numbers its rules and ends with "everything else"**, so the
  order is visible and the list has a bottom instead of stopping at the last
  rule the user happened to add.
- **Auto-select explains itself.** Every decision writes the probe, the
  cooldown, the stickiness margin, the challenger's score and the delta to the
  log — including the ones that kept the current node.
- **Nodes that just timed out are folded out of the list** rather than listed
  as if they were candidates.

### Fixed

- **The kill switch no longer claims a block it is not enforcing.** A failed
  rebuild left the "blocking" flag set, so the dashboard said 阻断中 with no
  tunnel and traffic going out directly.
- **The kill switch survives the process.** Being killed took the kernel with
  it and left the chosen policy unenforced; it is now put back on the next
  start.
- **The kill switch description** no longer says the modes end with the process,
  because they no longer do.

## [0.8.4] — 2026-10-25

### Fixed

- **The first screen has the depth the rest of the app has.** Onboarding
  painted its own flat page colour, so the ambient gradient stopped at it —
  the one screen in the app with no material behind the glass. It now sits on
  the same background as everything else.
- **Nothing inside the onboarding ring.** A translucent disc filled it, which
  was invisible on a flat page and reads as a smudge once there is a gradient
  behind it. The ring is a line, and the page shows through it.

## [0.8.3] — 2026-10-25

### Changed

- **The app has a new face: frosted glass.** A light page with an ambient
  gradient, translucent white cards with a 1dp highlight edge, one blue for
  marks, and no glow anywhere. The old face — pure black under a saturated
  cyan ring with a halo — was too harsh to look at for long; this one caps the
  page at 14.3:1 instead of 21:1, and spends the accent on lines and dots
  rather than fills.
- **The ring is a line.** Same size and position in every state, no halo:
  connected is one blue stroke, connecting adds a rotating highlight on the
  ring, warning is amber, blocked is red.
- **The health curve fills at 14% and fades to nothing**, instead of a
  saturated block under the line.
- **The node list reserves 72dp on the right**, so the latency column never
  passes under the add button while scrolling.

### Fixed

- **The connecting sweep was drawn outside the ring.** `drawArc` defaults to
  the canvas's radius, which is 22dp wider than the ring; the arc now shares
  the ring's radius. It was there on the dark face too, invisible against
  black.
- **Accent and error text use their own grades** (`#0066CC`, `#BE3238`).
  The mark colours are 4.01:1 and 3.33:1 as body text on the new page, which
  is under AA.

### Notes

- The ambient background is rendered into a bitmap once per size and blitted
  afterwards. Shading it every frame cost 97% janky frames on a Fire TV; the
  baked version measures 4.7%, the same as 0.8.1.

## [0.8.2] — 2026-10-24

### Added

- **DNS sampling, in developer options.** Every lookup is timed — DoH, system
  fallback, cache hit, literal address, failure — into a 512-sample ring that
  costs 4 KB, and the row under the switch reads `n · p50 · p95 · fallback% ·
  cache%` with a clear action beside it. Turning the switch off stops the
  recording without discarding what is already there. Measured on a real
  network: 224 samples, p50 51 ms, p95 138 ms, 0% fallback.

### Fixed

- **The header icon said it tested every node, and tested one.** Its
  accessibility label was "Test all nodes"; the action is
  `testSelectedNode()`, and with nothing selected it answers "Pick a node
  first." The label now says what happens: "Test the selected node".
- **The health curve's first frame comes from what is already stored.** The
  window is applied at read time, but the write path pruned by age inside the
  insert transaction, so the first probe after a night away deleted the very
  history the curve was about to draw — every cold start began at "collecting".
  (This was listed under 0.8.1, but the fix landed after that tag; it ships
  here.)

## [0.8.1] — 2026-10-24

### Fixed

- **The auto-pick is silent when nothing changes.** It compared the card's
  label (flag included) with the stored name, so the same node always looked
  like a change and every press raised a notice. It compares ids now, says
  nothing when the pick is the node already in force, and lets the card carry
  the result. The badge states the mode — Auto or Manual — and the action is a
  text link under the node rather than a pill that looked like a label.
- **No red block behind the node rows.** `SwipeToDismissBox` composes its
  background at rest, so a filled background painted a red rectangle behind
  every row and tinted the list warm. It is drawn only once a drag commits.
- **The latency is a fixed 76dp column, right-aligned**, so the unit is never
  clipped by a long node name.
- **The rules page's empty state is a card**, like every other block on it.
- **Settings groups are 16dp apart** instead of 32, and the caption sits 8dp
  above its card.
- **The rule market's subtitle is one line**, and the Kill Switch link has a
  line of its own instead of squeezing the paragraph beside it.

## [0.8.0] — 2026-10-23

### Changed

- **The whole app has one face: 曜.** The light theme is gone, and so is the
  picker. A pure black page, near-black glass cards with a 1dp edge and a 20dp
  corner, and one cyan-to-violet accent spent at most three times per screen —
  the ring, a selected marker, an on switch. Type is one sans family (display
  numbers at Light 54sp) plus the system mono for units and protocol names; the
  serif is gone with the second palette.

- **The dashboard is an instrument.** The ring is 240dp with a 4dp stroke in
  every state and never moves, so nothing below it shifts when the tunnel
  changes. The two rate columns share a baseline on each of their three rows,
  and the unit sits on the digits' baseline instead of hanging at the top
  right. The node and the health curve each get a glass card; the curve is
  1.5dp of accent over an 18% fade, not a green block.

- **Lists are one card.** Nodes, rules and the user's own rules group their
  rows inside a single glass card with hairlines instead of a stack of tinted
  blocks. A selected node is a 12% cyan wash with a 2dp leading edge.

- **Settings has groups.** Connection, per-app routing, background, backup,
  leak self-check, developer options and about — each a caption and one card,
  with the value or the control on the right.

- **The log is bare.** Mono 12.5sp on black, no card and no row rules; a level
  is a word colour, not a block.

### Removed

- The theme preference (`ThemeMode`, `dynamicColor`) and the appearance group
  in Settings, along with their strings. There is one theme.

### Fixed

- The bottom navigation clears the system navigation inset, so its labels are no
  longer under the gesture handle and a tap in that strip is no longer taken by
  the system.
- A floating button sits 16dp above the bar again; the content was being inset
  by the navigation bar twice.

## [0.7.14] — 2026-10-21

### Added

- **Share links open the app**: `ss://`, `vless://`, `vmess://`, `trojan://`,
  `hysteria2://`/`hy2://`, `tuic://` and `wireguard://` are registered, so a
  node can be handed to the app instead of copied, switched over and pasted.
  `http`/`https` are deliberately not registered — a subscription URL is one of
  those, and claiming them would put the app in the chooser for every link
  tapped in a browser.

  The link is imported on arrival and the app switches to the Nodes tab, where
  the result is shown. It goes through the same import path as a pasted link,
  so the outcome reads the same and there is no second copy of the behaviour to
  drift.

  `singleTask` comes with it: without it, tapping a link while the app is open
  starts a second copy whose tunnel belongs to the first.

### Fixed

- **Build**: `:core:data` declared the `ACCESS_NETWORK_STATE` permission it uses.
  The permission was already in `:app`'s manifest, so nothing was broken on a
  device — but lint checks the module that makes the call, and the module that
  reads the current link's addresses was new in 0.7.10 and had never been
  linted on its own. Declared rather than suppressed: a module's manifest is
  what tells its consumer what it needs.

## [0.7.13] — 2026-10-21

### Added

- **Search on the node list**: a subscription of a few hundred nodes could only
  be narrowed by group, which is useless when the name you half-remember is the
  only thing you have. The field matches the name and the address, ignoring
  case, and it narrows within the selected group rather than replacing it. "No
  node matches X" is its own sentence, separate from "this group is empty" —
  the two failures need different things from the user.

## [0.7.12] — 2026-10-21

### Added

- **A tunnel that is up but carries nothing is called out**: "connected" only
  means the kernel accepted the config — a dead node, a wrong credential and a
  route into nowhere all look identical from there, and all three leave the
  phone with no internet while the icon says connected. Ten seconds after a
  connect, if the kernel has not reported a single proxied connection, the ring
  turns amber and says so, with a line in the Logs screen for the bug report.
  The signal is the kernel's own routing decisions, so it costs nothing and
  measures the node rather than the tunnel.

## [0.7.11] — 2026-10-21

### Changed

- **A failed start stays on screen**: the reason used to arrive as a Snackbar,
  which was gone in three seconds and truncated to one line — so the one piece
  of information a bug report needs had to be retyped from memory. It now holds
  the context slot until the next attempt, and tapping it opens the whole
  message with a Copy button. The same treatment for "pick a node first" and
  "cannot build the config": those are conditions, not confirmations. Notices
  that describe something happening — dropping, reconnecting, auto-selected —
  stay one-off Snackbars, so a transient event cannot push the layout around.

## [0.7.10] — 2026-10-21

### Fixed

- **A tunnel that outlived its process**: the kernel's state lives in memory,
  so a new process starts believing nothing is connected — but the tun does
  not. The system keeps the VpnService across a process death (`START_STICKY`,
  and always-on VPN restarts it at boot), and while it is up every app is
  routed into a tunnel nothing is reading. The app said "not connected" and
  offered to connect, and connecting then failed on the cache database the dead
  daemon still held. Start-up now reconciles the two: a tunnel with no kernel is
  released, a kernel with no tunnel is stopped, and a tunnel with a kernel is
  left alone. When the release dropped a connection the user had asked to keep,
  it is restored through the ordinary connect path — a reboot with always-on VPN
  now looks like a reconnect instead of a phone with no network.

## [0.7.9] — 2026-10-21

### Fixed

- **`initialize cache-file: timeout`**: after a failed start the previous
  daemon can keep the cache database open for seconds, and every retry — the
  next tap on connect included — died the same way. A start that fails on the
  cache database now unlinks it and retries: the old holder keeps its inode and
  writes to a file nobody opens again, the new instance creates a fresh one.
  Up to three attempts, and the first connect after a failed one gets the same
  treatment instead of failing outright.

## [0.7.8] — 2026-10-21

### Fixed

- **A restart mistaken for a crash**: every in-place restart closes the command
  client on purpose, and that callback was indistinguishable from the kernel
  dying. It was read as an unexpected drop, which scheduled a second teardown
  and start on top of the first — the pair then failed with
  `initialize cache-file: timeout` while the tunnel from the first half was
  still up, so the app said "kernel failed to start" and the VPN was still
  connected. Each client now carries a generation, and a replaced client's
  disconnect is ignored.

## [0.7.7] — 2026-10-21

### Changed

- **Only the network you are on is kept direct.** The routing rule used to keep
  every private range — 10/8, 172.16/12, 192.168/16, fc00::/7 — out of the
  tunnel, which is right at home and wrong everywhere else: `192.168.50.10` is
  the NAS when the phone is in that house, and only reachable through the node
  when it is not. The rule is now built from the phone's own interface
  addresses, so the network it is standing in goes direct and every other
  private range goes through the node. No setting: moving networks rebuilds the
  tunnel once, which is the only way a static config can follow the phone.
  Loopback, multicast and link-local stay direct in every case.

  The switch added in 0.7.6 is gone. It asked the user to answer a question the
  phone can answer itself, and the wrong answer fails silently.

## [0.7.6] — 2026-10-21

### Added

- **Reach a private network through the node**: the routing page gained a
  switch for private addresses. Off, the default, keeps 10/8, 172.16/12,
  192.168/16 and fc00::/7 direct — right when the phone is on the same network
  as those devices. On, they take the tunnel, which is how a phone away from
  home reaches a NAS or a router that sits behind the node. Loopback and
  multicast stay direct either way, since a proxy cannot carry either, and the
  tunnel rebuilds when the switch changes.

## [0.7.5] — 2026-10-21

### Added

- **Subscriptions, wider**: a sing-box JSON subscription no longer drops
  REALITY outbounds — `public_key` and `short_id` map onto the node, and the
  SNI, ALPN and uTLS fingerprint come along. A Clash YAML subscription now
  reads vmess, hysteria2 and tuic instead of counting them as unsupported;
  hysteria2 keeps its obfs settings and its port range is converted into the
  form the kernel takes.

### Changed

- **Update failures are localised**: the update dialog used to append an
  internal English string ("no published release", "checksum mismatch") to a
  translated sentence. The data layer now returns a closed set of reasons and
  the screen owns the wording, so both languages get a sentence — and a new
  reason cannot ship without one.
- **XHTTP carries what the kernel reads**: a 3x-ui link's `extra` is no longer
  ignored. The fields sing-box 1.14 actually decodes — the uplink method,
  `no_grpc_header`, the three padding keys, and a downlink block that does not
  bring its own TLS — reach the config and are written back on export. Keys the
  kernel does not know are deliberately not written: options are decoded
  strictly, so an unknown key fails the whole config instead of being ignored.
- **Export keeps headers**: WebSocket headers were parsed from Clash and then
  dropped on export. They now round-trip, and `host` merges with them rather
  than replacing them.

### Fixed

- **VPN service leak**: the default-network callback was registered on every
  start and never unregistered, so each connect/disconnect cycle left one
  behind, holding the service. Both termination paths release it now, and the
  Logs screen says whether the release happened.
- **Kernel lifecycle**: start, stop, block and block-keeping-tunnel run one at a
  time. Tapping connect and disconnect in quick succession could interleave a
  teardown with a start.
- **Crash reports**: a REALITY public key is base64url, and the redaction rule
  only knew standard base64 — a key containing `-` or `_` was split into
  fragments shorter than the threshold and left the device verbatim.
- **Latency probe**: node hostnames are resolved over DoH, never through the
  system resolver, which the rest of the app already avoided. A DoH failure
  fails the probe rather than falling back to cleartext.
- **Backup restore**: the three writes share one transaction. A failure
  part-way used to leave groups and rules restored and the nodes missing.
- **Node flags**: a failed country lookup is retried after a minute instead of
  being remembered for the life of the process, so a list first read while
  offline gets its flags back without a restart.
- **Clash VLESS**: an entry that does not declare TLS is imported as plaintext.
  It used to be given a handshake it could not complete.
- **Group list**: membership comes from the profiles already in hand instead of
  one query per group per update. **Health samples** are written in one
  transaction instead of three.
- **IPv6-only nodes**: a node whose hostname has only an AAAA record could not
  be used. `dns.strategy` is `ipv4_only` so apps never receive an address the
  v4-only tunnel cannot carry, but that rule was also being applied to the
  proxy's own name — which the kernel dials on the underlying network, where
  IPv6 works. Node addresses now resolve `prefer_ipv4` (A first, AAAA when
  there is no A) while app-facing answers stay IPv4-only, and the DoH resolver
  behind the latency probe and the flags asks the second question too.

## [0.7.4] — 2026-10-20

### Changed

- **Update channel**: releases are read from this repository
  (`justnpcx/starveil`) instead of the artifact-only mirror, which no longer
  exists. The source is public now, so `releases/latest` answers without a
  token. Only 0.7.2 and 0.7.3 point at the deleted mirror and will report
  "no published release" until installed by hand; 0.7.0 and 0.7.1 named
  `justnpcx/starveil`, which is this repository today, so they can see it.
- **Node page**: group chips are one fixed 16dp shape instead of a circle for
  a short label and a capsule for a long one, an idle node card no longer
  draws an outline, and the chip row sits against the list it filters. The
  card and the chip are now shared components (`StarveilCard`,
  `StarveilChip`) rather than one screen's private drawing.

### Fixed

- **Unreadable latency badge in dark mode**: "untested" and "timeout" were
  drawn in a fixed slate meant for light surfaces, which on a dark raised card
  measured 1.2:1 — invisible, and worse with a wallpaper-derived palette. The
  dimming now follows the scheme (5.5:1 dark, 7.2:1 light, measured on device).

## [0.7.3] — 2026-10-19

### Fixed

- **Hysteria2 throughput**: sing-box 1.14 turns ChromeParrot on by default, so
  the QUIC client imitates Chrome's transport behaviour. On the same node that
  cost roughly half the throughput — 12.9 MB/s single-stream and 26.5 MB/s
  across four streams, against 20–25 and ~36 with it off. NekoBox's 1.12 core
  has no such feature, which is why it was faster on the same node. Starveil
  now sets `disable_chrome_parrot`. The trade-off is camouflage: the parrot
  exists to look like Chrome on the wire.

## [0.7.2] — 2026-10-19

### Added

- **Subscription formats**: SIP008 and full sing-box configs join base64 and
  Clash YAML. A malformed document now names the line it could not read
  ("Malformed YAML at line 4"), and a partially usable one imports the good
  nodes and reports how many were skipped.
- **Rule market**: five curated packs — ads and telemetry, telemetry only,
  streaming, developer, AI — pinned to a commit and verified by SHA-256.
  See [docs/15-rule-market.md](docs/15-rule-market.md).
- **Local Clash-compatible API** (off by default): loopback only, Bearer token
  held in the Android Keystore, endpoints for traffic, proxies, connections
  and proxy selection. See [docs/14-local-api.md](docs/14-local-api.md).
- **First-run flow**: three steps — welcome, import, auto-select and connect —
  skippable at every step and shown once.
- **Scenes**: the network decides the policy. A known SSID or mobile data picks
  a profile, and the decision is written down; coarse location is requested
  because the platform requires it to read the SSID.
- **Background health**: every node is probed, not only the selected one, so
  auto-select chooses from measurements instead of a guess.
- **Keep-alive page**: the three switches a ROM hides.
- **Node hostnames over DNS-over-HTTPS**, resolved without the system resolver.
- **Rule sets pinned to a commit and verified by SHA-256**; the local network is
  always direct.
- **Time to first proxied byte** is measured and recorded.

### Changed

- **Update channel**: releases are read from the public artifact mirror
  `justnpcx/starveil-releases`. The source repository is private, where
  `releases/latest` answers 404 without a token, and the app must not ship one.
- The drop-and-reconnect policy moved out of the dashboard view model into
  `DropRecovery`; the probe, sampler, leak-check and flow-log classes moved
  into `:core:probe`. No behaviour change, and both are testable on their own.
- Latency result copy moved into `:core:probe`, with the probe that produces
  it.
- **Dashboard, rebuilt**: one screen with fixed slots and an elastic chart; the
  connection state lives in the ring, the telemetry block is built around the
  number, auto-select is a chip, and the speed ribbons are gone.
- **APK size**: native libraries are stored compressed — 85.7 MB → 31.2 MB.

### Fixed

- **Mixed tun stack**: TCP flows again. The process is no longer excluded from
  the VPN by UID; outbound sockets are protected individually, so the kernel
  stack's listener SYN-ACKs re-enter the tunnel instead of leaking out of it.
- **Local DNS**: lookups are bounded and resolved on the underlying network,
  and no longer race the tunnel. First connection after a cold start drops
  from ~7 s to ~0.5 s.
- **IPv4-only tunnel**: AAAA destinations are no longer routed into a tunnel
  that cannot carry them, which Chrome surfaced as `ERR_CONNECTION_RESET` on
  domestic sites.
- **HY2 port hopping**: `mport` is parsed and emitted as `server_ports` /
  `hop_interval`; hopping nodes are reachable instead of refusing on the
  advertised port.
- **Dashboard**: `BLOCKED` is only claimed when a tunnel is actually dropping
  packets — on connect, at launch, and after an external stop.
- **Profiles**: deleting a group is one transaction, and the node row menu
  asks for confirmation before deleting a node.
- The mainland preset's name and description were Chinese in the default
  (English) resource file.
- **Snackbar**: the dark HUD colour in both schemes, unchanged by dynamic
  colour, and lifted a step above the cards it covers.
- **Auto-select chip**: the press is visible, and the chip no longer competes
  with the node name beside it.
- **Kill Switch**: blocks with a config instead of a dangling descriptor.
- **Tun descriptors**: every one handed to the kernel is closed.
- **Health curve**: the first point lands in half a minute, the skeleton follows
  the theme, the curve sits on the card with the same spline as the ribbons,
  and no chart draws a baseline under itself.
- **Rules**: the full flow list scrolls, the paused state is visible, and the
  screen shows one count against one baseline.
- **Profiles**: one scan entry, and the filter chips belong to the page.
- **Onboarding**: VPN consent is asked before the first connect, not after it
  fails.
- **Update**: the APK is chosen by the device's ABI rather than a hardcoded
  "arm64".

## [0.7.1] — 2026-10-18

### Added

- **Routing presets**: the single "bypass mainland" switch becomes three
  policies — bypass mainland, global proxy (default), global direct — and
  advertising domains become a separate switch that stacks on any of them.
  The rules page lists the preset's own rules in evaluation order instead of
  only counting them, and its empty state names the policy in force.
- **Node flags**: a node is placed by the address it connects to, not by what
  its name happens to say. An offline GeoIP database (`ip2region`, bundled)
  supplies the country, so imported nodes get a flag and region grouping
  without being renamed by hand. Hong Kong, Macao and Taiwan are split out of
  the database's `CN` by province.

### Changed

- The node page has one add entry (a sheet with manual entry, clipboard, QR
  scan and a subscription URL) and its actions live in the app bar, so the
  filter row holds filters and nothing else.
- The kernel version reads `1.14.3`, without the fork's commit hash.
- **Kernel**: libbox rebuilt without the outbounds this app cannot use
  (tailscale, naive, openvpn, openconnect, usbip) — 19.5 MB of the binary,
  and the arm64 APK goes from 134.7 MB to 115.2 MB.

### Fixed

- The node label keeps its flag when any other setting changes. The label was
  rebuilt from the stored name on every preference write, while the connect
  path used the flagged name, so the two disagreed until the screen reloaded.
- Changing a routing preset, or the ads switch, while connected now rebuilds
  the tunnel. The rules page said the policy was in force while the kernel
  kept running the config it was started with.
- **Grouping by region** answers every time and says what it needs, instead of
  leaving a strip of text where a dialog belongs.
- **Update**: the dialog says whether the check or the download failed.

## [0.7.0] — 2026-10-17

First beta. There was no earlier public release, so this entry describes what
the app does rather than what changed.

### Added

- **Connection**: sing-box 1.14.3 core (self-maintained fork) behind a Compose
  UI, with VLESS, VMess, Trojan, Shadowsocks, Hysteria2, TUIC and WireGuard.
  REALITY, uTLS fingerprints, WebSocket, gRPC, HTTP and XHTTP transports.
- **Nodes**: import from share links, subscription URLs, clipboard or QR;
  latency probing with a health curve over the last 30 minutes; groups with
  folder, selector and fastest-node modes.
- **Node editor**: all seven protocols, with the fields each transport needs.
- **Sharing**: a node as a link, and as a QR code.
- **Subscriptions**: re-pull on demand, refresh on a schedule, and fall back to
  the last good copy instead of dropping the nodes when a refresh fails.
- **Groups**: create, rename and delete them, move nodes between them, and
  group the list by subscription as well as by region.
- **Routing**: ordered rules by domain, domain suffix, domain keyword or CIDR,
  with proxy / direct / block actions, plus a one-tap mainland-China preset
  that sends domestic sites direct and everything else through the tunnel. The
  rules screen also shows where traffic actually went, not only what the rules
  say.
- **Per-app routing**: send an individual app direct, or through a specific
  node, independently of the tunnel's default.
- **Auto select**: picks the healthiest node, breaking ties by preferred
  region, and parks a node that failed three times in a row for 30 minutes.
  With the tunnel up, an unexpected drop can switch to the next-best node
  instead of retrying the one that just failed.
- **Grouping by region**: derives groups from node names (Chinese names, city
  names, flags, and ISO codes as whole tokens) and keeps membership derived, so
  a subscription refresh cannot undo it.
- **Kill Switch**: off, block-on-disconnect, or always-block, enforced in the
  kernel rather than in the UI.
- **Leak check**: says whether traffic is leaving outside the tunnel.
- **Dashboard**: live downlink and uplink rates and totals from the kernel's
  own counters, the selected node's 30-minute health curve, and a sparkline
  that pinch-zooms.
- **Diagnostics**: the kernel's log lines on the device, searchable and
  copyable, and a failed connect that names its reason instead of a generic
  error.
- **Theme**: light, dark, or follow the system.
- **Privacy**: the database is encrypted with SQLCipher, and the privacy policy
  is a screen rather than a link out.
- **Backup**: export and restore nodes, groups and rules as one file encrypted
  with scrypt and AES-256-GCM.
- **Surfaces**: home-screen widget, quick-settings tile, and a notification
  with a Disconnect action — all three go through the same connection path, so
  the Kill Switch and per-app rules behave identically from any of them.
- **Crash reporting**: opt-out Sentry reports. Node addresses, UUIDs, share
  links, subscription URLs and keys are replaced before the report leaves the
  device; Settings → Diagnostics turns it off.
- **Node country**: every node is placed by its address — resolved once,
  looked up in an offline GeoIP database that ships with the app, and shown
  as a flag before its name. Grouping by region uses the same answer, so a
  subscription with names like `HY2+Reality` still gets a 美国 group.
- **Update check**: Settings → About fetches the latest GitHub release,
  downloads the APK, and verifies it two ways before offering it to the
  installer — SHA-256 against the digest GitHub publishes, and the signing
  certificate against the installed app. Nothing is installed silently.
- **Languages**: English and Simplified Chinese.
- **Accessibility**: content descriptions on every chart and icon, 48dp touch
  targets, and a contrast test in CI.

### Changed

- Release builds are minified by R8 (arm64 APK 131 MB → 90 MB). The
  `benchmark` build type inherits it, so performance numbers now describe the
  shipping configuration; the recorded cold-start baseline predates it.

### Known issues

These are unverified on a device, not known-broken. They are listed because a
beta should say what it has not proven.

- Frame rate at 1000 nodes, resident memory, reconnect timing, interaction
  latency and DNS cache p50 have not been measured on hardware.
- The mainland preset and per-app routing have been verified against the real
  kernel off-device (routing decisions, config acceptance) but not end-to-end
  on a phone.
- REALITY over the XHTTP transport was fixed in the kernel and starts, but the
  full data path needs a real xhttp server to confirm.
- The database migration from schema 2 to 3 is covered by an instrumented test
  that CI does not run.
- Traditional Chinese is not translated; `values-zh` is Simplified.

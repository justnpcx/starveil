<div align="center">

<img src="docs/icon/starveil-icon-512.png" width="96" alt="Starveil icon">

# Starveil 星纱

**Starlight for the road · gauze as your shield**

An Android network-debugging and rule-based routing tool built on the sing-box kernel — connection details, DNS sampling, leak self-checks and diagnostic bundle export, so every flow is observable, explainable and reproducible.

[![Build](https://github.com/justnpcx/starveil/actions/workflows/build.yml/badge.svg)](https://github.com/justnpcx/starveil/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/justnpcx/starveil?label=latest%20release)](https://github.com/justnpcx/starveil/releases)
[![Downloads](https://img.shields.io/github/downloads/justnpcx/starveil/total)](https://github.com/justnpcx/starveil/releases)
[![License](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-10%2B-green.svg)](#download--install)
[![Kernel](https://img.shields.io/badge/kernel-sing--box%201.14.10-orange.svg)](docs/04-libbox-build.md)

[Download](#download--install) · [Features](#features) · [Screenshots](#screenshots) · [Quick start](#quick-start) · [Build](#build) · [Documentation](#documentation) · [Changelog](CHANGELOG.md) · [简体中文](README.md)

</div>

> **Current release: 1.0.21 — feature-complete and ready for daily use.** Export an encrypted backup from the in-app **Backup & restore** before changing important settings.
>
> **Disclaimer**: This is an open-source tool for network debugging and study. Follow the laws and network terms of your jurisdiction; you are responsible for any consequences of using it.

## Screenshots

<table>
  <tr>
    <td align="center" width="33%">
      <a href="docs/screenshots/home.png"><img src="docs/screenshots/home.png" width="200" alt="Home: connected ring, node name Tokyo-01 with 317 ms latency, and the bottom navigation bar"></a><br>
      <sub>Home: connected ring, node name Tokyo-01 with 317 ms latency, and the bottom navigation bar</sub>
    </td>
    <td align="center" width="33%">
      <a href="docs/screenshots/nodes.png"><img src="docs/screenshots/nodes.png" width="200" alt="Nodes: group capsule and manual/auto-fastest control bar, three node cards under the subscription group"></a><br>
      <sub>Nodes: group capsule and manual/auto-fastest control bar, three node cards under the subscription group</sub>
    </td>
    <td align="center" width="33%">
      <a href="docs/screenshots/rules.png"><img src="docs/screenshots/rules.png" width="200" alt="Rules: routing mode, rule sets and ad blocking switch, plus unit-labelled counts under More settings"></a><br>
      <sub>Rules: routing mode, rule sets and ad blocking switch, plus unit-labelled counts under More settings</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <a href="docs/screenshots/diagnostics.png"><img src="docs/screenshots/diagnostics.png" width="200" alt="Diagnostics: direct result and matched rule for baidu.com, doctor issue row and copy-report button"></a><br>
      <sub>Diagnostics: direct result and matched rule for baidu.com, doctor issue row and copy-report button</sub>
    </td>
    <td align="center" width="33%">
      <a href="docs/screenshots/dns.png"><img src="docs/screenshots/dns.png" width="200" alt="DNS log: five plain-text views (All/Anomaly/Recent/Most/Slowest) and a list grouped by domain"></a><br>
      <sub>DNS log: five plain-text views (All/Anomaly/Recent/Most/Slowest) and a list grouped by domain</sub>
    </td>
    <td align="center" width="33%">
      <a href="docs/screenshots/connections.png"><img src="docs/screenshots/connections.png" width="200" alt="Connections: filter bar and five demo connections (domain, app package, node, traffic)"></a><br>
      <sub>Connections: filter bar and five demo connections (domain, app package, node, traffic)</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <a href="docs/screenshots/more.png"><img src="docs/screenshots/more.png" width="200" alt="More: two cards for diagnostics tools and features &amp; system"></a><br>
      <sub>More: two cards for diagnostics tools and features &amp; system</sub>
    </td>
    <td align="center" width="33%">
      <a href="docs/screenshots/home-dark.png"><img src="docs/screenshots/home-dark.png" width="200" alt="Home in dark theme: the same connected ring and node name row as the light capture"></a><br>
      <sub>Home in dark theme: the same connected ring and node name row as the light capture</sub>
    </td>
    <td align="center" width="33%"></td>
  </tr>
</table>

<sub>Screenshots are from the 1.0.15 UI (rendered in a 1080×2400 viewport; not real-device photographs; nodes and connections are demo data).</sub>

## Features

**Debugging & diagnostics (the focus of this project)**
- **Connections**: where each connection went, which rule matched and which node it used — all visible
- **DNS sampling**: records each lookup's latency, reports p50 / p95, cache and fallback shares, and compares them with the 30 ms budget
- **Leak self-check & diagnostic bundle**: one-tap DNS/routing leak check; preview a diagnostic bundle (version, kernel, DNS stats, redacted logs) before sharing
- **Doctor & service availability**: the doctor checks clock, network, captive portal, Private DNS, battery optimisation and other conditions that break a tunnel, with a verdict and one-tap fix; service availability in the same card shows how common services respond through the current route (manual trigger only)
- **Flow logs**: kernel-level connection flows and app logs with level filters, search and export

**SSH terminal**
- Chinese direct input: Chinese IME composition and candidate bar work inside the terminal alongside the paged key bar (standard / tmux / minimal presets)
- Keep-alive & reconnect: foreground and background keep-alive probes, exponential backoff reconnects, and tmux / screen session persistence
- Key vault: Ed25519 key generation and import, passphrase + biometric unlock, per-host credential binding
- Encrypted sync: passphrase-encrypted export/import (P0) and WebDAV sync (P1) with merge, conflict recovery, old-version retention and device revocation
- Device pairing: the old device shows a QR code or a 26-character manual code (valid 5 minutes, one-time) on the Sync page; the new device scans it or enters the code, fills in its WebDAV credentials and exchanges pairing data over the encrypted WebDAV channel. The sync key is only delivered after both sides show the same 6-digit confirmation code and the old device approves manually; the QR/manual code contains no WebDAV credentials, sync passphrase or key
- Specific node: pin a host to a chosen node exit; an unavailable node or one added while the proxy is running is reported before dialling and never falls back to direct
- SFTP files: the terminal overflow menu opens an SFTP channel on the current connection (no re-authentication) with browsing, upload/download, new folder, rename, delete, progress and background notification; a dropped transfer fails explicitly and does not resume
- Port forwarding: the terminal overflow menu opens a per-host **Forwarding** page for local (-L), remote (-R) and dynamic SOCKS5 (-D) rules that start and stop with the session and restore on reconnect; loopback only by default, LAN binding requires explicit confirmation, and port conflicts or server rejection show a clear hint

**Connection & routing**
- Rule-based routing: domain / domain suffix / keyword / IP CIDR × proxy / direct / block, plus rule sets and presets (Bypass mainland China, Global proxy, Global direct)
- Site locks: pin a site to a specific node, even in Direct mode
- Scenes: switch routing presets automatically by Wi-Fi SSID or mobile data
- Kill Switch with two modes: block on disconnect and always block; LAN addresses always stay direct
- Per-app routing, automatic node selection (recommends "Auto — fastest" from latency, availability and cooldown; optional auto-reconnect retries once per connection and can switch nodes on drop), node health sampling (30-minute availability and smoothed latency)
- External automation: Tasker / MacroDroid / adb can start and stop the tunnel via the idempotent START · STOP · TOGGLE intents, with no UI (see [docs/23](docs/23-automation.md))

**Protocols & subscriptions**
- 7 protocols: VLESS · VMess · Trojan · Shadowsocks · Hysteria2 · TUIC · WireGuard
- Transports & security: XHTTP / REALITY / TLS and common combinations
- Four subscription formats: base64 · Clash YAML · sing-box JSON · SIP008; import via QR scan, clipboard, links or manual entry

**Privacy & security**
- Node credentials encrypted at rest with SQLCipher; backups are password-encrypted and unrecoverable without the password
- Logs and shares are always redacted: node addresses, UUIDs and keys are replaced before export; crash reporting is opt-out and redacted before sending
- Local API (127.0.0.1 + token) for automation, off by default (see [docs/14](docs/14-local-api.md))

**Experience**
- Chinese and English (follow system or switch independently), light / dark / pure black appearances (pure black is a toggle inside dark mode)
- Home-screen widget and Quick Settings tile; in-app **About → Check for updates** verifies SHA-256 and signing certificate before handing an update to the system installer

## Download & install

Download the APK for your ABI from [Releases](https://github.com/justnpcx/starveil/releases) (Android 10 / API 29 or newer):

| File | Device |
|---|---|
| `starveil-vX.Y.Z-arm64-v8a.apk` | Most phones and tablets (**recommended**) |
| `starveil-vX.Y.Z-armeabi-v7a.apk` | Older 32-bit devices (including some TV sticks) |
| `starveil-vX.Y.Z-x86_64.apk` | Emulators and x86 devices |

1. Allow "Install unknown apps" if the system asks during installation.
2. Existing installs can update from **About → Check for updates**; the downloaded package is verified against SHA-256 and the signing certificate and will not install on a mismatch.
3. To verify a file yourself, download `SHA256SUMS` from the same Release and run `sha256sum -c SHA256SUMS`.

## Quick start

1. **Download & install**: get the APK for your ABI from [Releases](https://github.com/justnpcx/starveil/releases) and install it on Android 10 / API 29 or newer (allow "Install unknown apps" if prompted).
2. **Import a subscription or add a node**: open **Nodes**, tap **+** (**Add or import**) at the top right, then choose **Scan**, **Clipboard**, **Subscription** or **Manually** in the **Add node** panel.
3. **Connect and self-check**: return to **Home** and tap the solid connection button, then open **More → Diagnostics** to run the self-check and doctor (**More → Connections** shows where traffic went and which rule matched).

## Architecture

Single Activity + Jetpack Compose with strict module boundaries:

```
:app ── navigation / wiring (never talks to the kernel directly, only via KernelBridge)
  ├── :feature:dashboard   Home (connection, telemetry, health)
  ├── :feature:profiles    Nodes / groups / subscriptions
  ├── :feature:rules       Routing rules / site locks / scenes / recent flows
  ├── :feature:editor      Node editor
  ├── :feature:logs        Logs
  └── :feature:settings    Settings / diagnostics / connections / backup
:core:kernel       ── self-maintained sing-box 1.14.10 fork (libbox) + the single KernelBridge contract
:core:probe        ── latency probes / health sampling / DNS sampling / leak self-check
:core:ui           ── design system (theme / components / icons)
:core:model        ── data models (Profile / ProxyGroup / Rule / health score / node picking)
:core:subscription ── subscription parsers (base64 / Clash YAML / sing-box JSON / SIP008)
:core:data         ── Room (SQLCipher) / DataStore
:benchmark         ── Macrobenchmark baseline measurement
```

Stack: Kotlin + Compose (Material 3) + Hilt + Coroutines/Flow + Room + WorkManager. Module responsibilities and boundary rules live in the [product guide](docs/03-top-tier-product-guide.md).

## Build

```bash
# Requires JDK 17 + Android SDK (compileSdk 36)
./gradlew :app:assembleDebug
./gradlew testDebugUnitTest checkTranslations lintDebug   # required before release
```

`checkTranslations` verifies that Chinese and English string keys and placeholders match in both directions. Kernel AAR build notes (one ABI at a time) are in [docs/04-libbox-build.md](docs/04-libbox-build.md). Signing keys are never committed; CI only builds debug APKs and runs lint.

## Automation

- **External intents**: `START` · `STOP` · `TOGGLE` start and stop the tunnel with no UI and idempotent semantics, suitable for Tasker / MacroDroid / adb (see [docs/23](docs/23-automation.md))
- **Local API**: `127.0.0.1` + token, off by default, for local automation (see [docs/14](docs/14-local-api.md))

## Security & privacy

- Encrypted credentials, redacted logs and encrypted backups; details are in the [privacy policy](docs/10-privacy-policy.md) (the same document as in the app).
- Report security issues privately as described in [SECURITY.md](SECURITY.md); do not open a public issue.

## Roadmap

| Stage | Status |
|---|---|
| Core capabilities (7 protocols / rule-based routing / site locks / Kill Switch / subscriptions) | Delivered |
| Debugging suite (connections / DNS sampling / leak self-check / doctor / diagnostic bundle) | Delivered |
| Experience polish (bilingual UI / themes / scenes / automation entry points) | Delivered |
| 1.0.x daily maintenance and bug fixes | Ongoing |

## Documentation

- [Product guide & milestones](docs/03-top-tier-product-guide.md) · [Privacy policy](docs/10-privacy-policy.md) · [Device verification](docs/11-device-verification.md)
- [Local API](docs/14-local-api.md) · [External automation](docs/23-automation.md) · [Rule market](docs/15-rule-market.md)
- [libbox build](docs/04-libbox-build.md) · [Release process](docs/12-release.md) · [Decisions](docs/24-decisions.md)
- [Changelog](CHANGELOG.md) · [Security policy](SECURITY.md) · [About metadata](docs/31-about-metadata.md)

## Contributing

Issues and PRs are welcome. Run `./gradlew testDebugUnitTest checkTranslations lintDebug` before submitting and keep Chinese and English string keys in sync; module boundary rules are in [CONTRIBUTING.md](CONTRIBUTING.md) and the [product guide](docs/03-top-tier-product-guide.md).

## Acknowledgements

- [sing-box](https://github.com/SagerNet/sing-box) ([SagerNet](https://github.com/SagerNet)) — kernel; this project maintains a [self-maintained fork](docs/04-libbox-build.md)
- [gomobile](https://github.com/sagernet/gomobile) — Android bindings
- Jetpack Compose · Material 3 · Hilt · Room — app framework

## License

**GNU General Public License v3.0** (see `LICENSE`). This project builds on GPL open-source work such as sing-box; derivatives and distributions must remain GPL-licensed and make their source available.

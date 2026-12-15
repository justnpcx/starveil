<div align="center">

<img src="docs/icon/starveil-icon-512.png" width="96" alt="Starveil icon">

# Starveil 星纱

**Starlight for the road · gauze as your shield**

An Android network-debugging and rule-based routing tool built on the sing-box kernel.

[![Build](https://github.com/justnpcx/starveil/actions/workflows/build.yml/badge.svg)](https://github.com/justnpcx/starveil/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/justnpcx/starveil?label=latest%20release)](https://github.com/justnpcx/starveil/releases)
[![Downloads](https://img.shields.io/github/downloads/justnpcx/starveil/total)](https://github.com/justnpcx/starveil/releases)
[![License](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-10%2B-green.svg)](#download)
[![Kernel](https://img.shields.io/badge/kernel-sing--box%201.14.9-orange.svg)](docs/04-libbox-build.md)

[**Download**](https://github.com/justnpcx/starveil/releases) · [Features](#features) · [Screenshots](#screenshots) · [Quick start](#quick-start) · [Build](#build) · [Documentation](#documentation) · [Changelog](CHANGELOG.md)

**English** | [简体中文](README.zh-CN.md)

</div>

> **Current release: 1.0.2** (Android 10 / API 29+). Download APKs from the main repository's [Releases](https://github.com/justnpcx/starveil/releases).
>
> **Disclaimer**: This is an open-source tool for network debugging and study. Follow the laws and network terms of your jurisdiction; you are responsible for any consequences of using it.

## Features

- **7 protocols + XHTTP**: VLESS, VMess, Trojan, Shadowsocks, Hysteria2, TUIC and WireGuard, with XHTTP transport support.
- **Rule-based routing**: domain, suffix, keyword and CIDR matchers route to proxy, direct or block, with rule sets and per-app routing.
- **Site lock**: pin a site to one node, even while the app is in Direct mode.
- **Diagnostics doctor**: checks clock, network and device conditions that break a tunnel, with a one-line verdict and fix actions; connection details and self-check live alongside it.
- **Kill Switch**: block traffic when the tunnel drops, or always block; local network traffic stays direct.
- **SQLCipher**: node credentials live in an encrypted SQLCipher database; backups are password-encrypted.

## Screenshots

**Light**

<div align="center">
<img src="docs/screenshots/home-states-light.png" width="180" alt="Home: solid connection button in disconnected, connecting and connected states">
<img src="docs/screenshots/nodes-light.png" width="180" alt="Nodes: node list with protocol and address">
<img src="docs/screenshots/rules-light.png" width="180" alt="Rules: rule sets, user rules and site locks">
<img src="docs/screenshots/diagnostics-light.png" width="180" alt="Diagnostics: self-check and doctor">
<img src="docs/screenshots/connections-light.png" width="180" alt="Connections: live connection details">
</div>

**Dark**

<div align="center">
<img src="docs/screenshots/home-states-dark.png" width="180" alt="Home: solid connection button in disconnected, connecting and connected states (dark)">
<img src="docs/screenshots/nodes-dark.png" width="180" alt="Nodes: node list with protocol and address (dark)">
<img src="docs/screenshots/rules-dark.png" width="180" alt="Rules: rule sets, user rules and site locks (dark)">
<img src="docs/screenshots/diagnostics-dark.png" width="180" alt="Diagnostics: self-check and doctor (dark)">
<img src="docs/screenshots/connections-dark.png" width="180" alt="Connections: live connection details (dark)">
</div>

<sub>1.0.2 UI captures generated in a 1080×2400 phone viewport; not real-device photographs.</sub>

## Download

Download the APK for your ABI from [Releases](https://github.com/justnpcx/starveil/releases) (Android 10 / API 29 or newer):

| File | Device |
|---|---|
| `starveil-vX.Y.Z-arm64-v8a.apk` | Most phones and tablets (**recommended**) |
| `starveil-vX.Y.Z-armeabi-v7a.apk` | Older 32-bit devices (including some TV sticks) |
| `starveil-vX.Y.Z-x86_64.apk` | Emulators and x86 devices |

Verify a download with `sha256sum -c SHA256SUMS` using the `SHA256SUMS` asset from the same Release. The in-app updater checks both SHA-256 and the signing certificate before handing an update to the system installer.

## Quick start

1. **Import**: open **Nodes** → **⋮** → **Add or import**, then scan a QR code, paste from the clipboard, import a subscription or enter a node manually.
2. **Connect**: on **Home**, tap the solid connection button. Under the default preset, domestic traffic goes direct and the rest uses the selected node.
3. **Troubleshoot**: **Connections** shows where traffic went and which rule matched; **Diagnostics** runs the self-check and doctor. Export a diagnostic bundle when opening an issue.

## Build

Requires JDK 17 and the Android SDK (compileSdk 36):

```bash
./gradlew :app:assembleDebug
./gradlew testDebugUnitTest checkTranslations lintDebug
```

`checkTranslations` verifies that Chinese and English string keys and placeholders match in both directions. Kernel AAR build notes are in [docs/04-libbox-build.md](docs/04-libbox-build.md). Signing keys are never committed; CI only builds debug APKs and runs lint.

## Documentation

- [Product guide](docs/03-top-tier-product-guide.md) · [Privacy policy](docs/10-privacy-policy.md) · [Device verification](docs/11-device-verification.md)
- [Local API](docs/14-local-api.md) · [External automation](docs/23-automation.md) · [Rule market](docs/15-rule-market.md)
- [libbox build](docs/04-libbox-build.md) · [Release process](docs/12-release.md) · [Decisions](docs/24-decisions.md)
- [Changelog](CHANGELOG.md) · [Security policy](SECURITY.md) · [About metadata](docs/31-about-metadata.md)

## License and attribution

**GNU General Public License v3.0** (see `LICENSE`). Starveil is based on [sing-box](https://github.com/SagerNet/sing-box) ([SagerNet](https://github.com/SagerNet)) through a [self-maintained fork](docs/04-libbox-build.md), uses [gomobile](https://github.com/sagernet/gomobile) for Android bindings, and builds on Jetpack Compose, Material 3, Hilt and Room. Derivative works and distributions must remain GPL-3.0 and make their source available.

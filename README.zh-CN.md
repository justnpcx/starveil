<div align="center">

<img src="docs/icon/starveil-icon-512.png" width="96" alt="Starveil 星纱图标">

# Starveil 星纱

**星光为路 · 薄纱为盾**

基于 sing-box 内核的 Android 网络调试与规则分流工具。

[![Build](https://github.com/justnpcx/starveil/actions/workflows/build.yml/badge.svg)](https://github.com/justnpcx/starveil/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/justnpcx/starveil?label=%E6%9C%80%E6%96%B0%E7%89%88%E6%9C%AC)](https://github.com/justnpcx/starveil/releases)
[![Downloads](https://img.shields.io/github/downloads/justnpcx/starveil/total)](https://github.com/justnpcx/starveil/releases)
[![License](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-10%2B-green.svg)](#下载)
[![Kernel](https://img.shields.io/badge/kernel-sing--box%201.14.9-orange.svg)](docs/04-libbox-build.md)

[**下载**](https://github.com/justnpcx/starveil/releases) · [特性](#特性) · [截图](#截图) · [快速开始](#快速开始) · [构建](#构建) · [文档](#文档) · [更新日志](CHANGELOG.md)

[English](README.md) | **简体中文**

</div>

> **当前版本：1.0.2**（Android 10 / API 29 及以上）。APK 请到主仓的 [Releases](https://github.com/justnpcx/starveil/releases) 下载。
>
> **免责声明**：本项目为网络调试与学习研究用途的开源工具。使用者应遵守所在地法律法规与网络服务条款；因使用本工具产生的任何后果由使用者自行承担。

## 特性

- **7 种协议 + XHTTP**：VLESS、VMess、Trojan、Shadowsocks、Hysteria2、TUIC、WireGuard，支持 XHTTP 传输。
- **规则分流**：域名、后缀、关键字与 CIDR 匹配，动作支持代理、直连与阻断，另有规则集与按应用分流。
- **站点锁定**：把一个站点固定到指定节点，即使当前处于直连模式也生效。
- **诊断医生**：检查时钟、网络与设备状态等会拖垮隧道的因素，给出一句结论与修复动作；连接明细与自检同页可达。
- **Kill Switch**：隧道断开时阻断流量，或始终阻断；局域网流量保持直连。
- **SQLCipher**：节点凭证存放在 SQLCipher 加密数据库中；备份为口令加密文件。

## 截图

**浅色**

<div align="center">
<img src="docs/screenshots/home-states-light.png" width="180" alt="首页：实体连接按钮的未连接、连接中、已连接三态">
<img src="docs/screenshots/nodes-light.png" width="180" alt="节点：节点列表与协议地址">
<img src="docs/screenshots/rules-light.png" width="180" alt="规则：规则集、用户规则与站点锁定">
<img src="docs/screenshots/diagnostics-light.png" width="180" alt="诊断：自检与诊断医生">
<img src="docs/screenshots/connections-light.png" width="180" alt="连接：实时连接明细">
</div>

**深色**

<div align="center">
<img src="docs/screenshots/home-states-dark.png" width="180" alt="首页：实体连接按钮的未连接、连接中、已连接三态（深色）">
<img src="docs/screenshots/nodes-dark.png" width="180" alt="节点：节点列表与协议地址（深色）">
<img src="docs/screenshots/rules-dark.png" width="180" alt="规则：规则集、用户规则与站点锁定（深色）">
<img src="docs/screenshots/diagnostics-dark.png" width="180" alt="诊断：自检与诊断医生（深色）">
<img src="docs/screenshots/connections-dark.png" width="180" alt="连接：实时连接明细（深色）">
</div>

<sub>1.0.2 界面截图，在 1080×2400 手机视口生成；非真机照片。</sub>

## 下载

到 [Releases](https://github.com/justnpcx/starveil/releases) 下载对应 ABI 的 APK（需 Android 10 / API 29 及以上）：

| 文件 | 适用设备 |
|---|---|
| `starveil-vX.Y.Z-arm64-v8a.apk` | 主流手机 / 平板（**推荐**） |
| `starveil-vX.Y.Z-armeabi-v7a.apk` | 旧款 32 位设备（含部分电视棒） |
| `starveil-vX.Y.Z-x86_64.apk` | 模拟器 / x86 设备 |

可用同一 Release 里的 `SHA256SUMS` 执行 `sha256sum -c SHA256SUMS` 校验文件。应用内更新会在交给系统安装器前校验 SHA-256 与签名证书。

## 快速开始

1. **导入**：进入 **节点** → **⋮** → **添加或导入**，可扫码、从剪贴板粘贴、导入订阅或手动填写节点。
2. **连接**：回到 **首页** 点击实体连接按钮。默认预设下国内流量直连，其余流量走所选节点。
3. **排障**：**连接** 页查看流量去向与命中规则；**诊断** 页运行自检与诊断医生；提 Issue 时可导出诊断包。

## 构建

需要 JDK 17 与 Android SDK（compileSdk 36）：

```bash
./gradlew :app:assembleDebug
./gradlew testDebugUnitTest checkTranslations lintDebug
```

`checkTranslations` 校验全模块中英字符串键与占位符双向一致。内核 AAR 的构建方式见 [docs/04-libbox-build.md](docs/04-libbox-build.md)。签名密钥不入库，CI 只做 debug 构建与 lint。

## 文档

- [产品指南](docs/03-top-tier-product-guide.md) · [隐私政策](docs/10-privacy-policy.md) · [真机验证记录](docs/11-device-verification.md)
- [本地 API](docs/14-local-api.md) · [外部自动化](docs/23-automation.md) · [规则市场](docs/15-rule-market.md)
- [libbox 构建](docs/04-libbox-build.md) · [发布流程](docs/12-release.md) · [技术裁定](docs/24-decisions.md)
- [更新日志](CHANGELOG.md) · [安全策略](SECURITY.md) · [About 元数据](docs/31-about-metadata.md)

## 许可证与归属

**GNU General Public License v3.0**（见 `LICENSE`）。Starveil 基于 [sing-box](https://github.com/SagerNet/sing-box)（[SagerNet](https://github.com/SagerNet)）的 [自维护 fork](docs/04-libbox-build.md)，使用 [gomobile](https://github.com/sagernet/gomobile) 构建 Android 绑定，并基于 Jetpack Compose、Material 3、Hilt 与 Room。衍生与分发须继续以 GPL-3.0 开源并提供源码。

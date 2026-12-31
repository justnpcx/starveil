<div align="center">

<img src="docs/icon/starveil-icon-512.png" width="96" alt="Starveil 星纱图标">

# Starveil 星纱

**星光为路 · 薄纱为盾**

基于 sing-box 内核的 Android 网络调试与规则分流工具——连接明细、DNS 采样、泄漏自检与诊断包导出，让每一条流量都可观测、可解释、可复现。

[![Build](https://github.com/justnpcx/starveil/actions/workflows/build.yml/badge.svg)](https://github.com/justnpcx/starveil/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/justnpcx/starveil?label=%E6%9C%80%E6%96%B0%E7%89%88%E6%9C%AC)](https://github.com/justnpcx/starveil/releases)
[![Downloads](https://img.shields.io/github/downloads/justnpcx/starveil/total)](https://github.com/justnpcx/starveil/releases)
[![License](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-10%2B-green.svg)](#下载与安装)
[![Kernel](https://img.shields.io/badge/kernel-sing--box%201.14.10-orange.svg)](docs/04-libbox-build.md)

[下载](#下载与安装) · [特性](#特性) · [截图](#截图) · [快速上手](#快速上手) · [构建](#构建) · [文档](#文档) · [更新日志](CHANGELOG.md) · [English](README.en.md)

</div>

> **当前版本：1.0.24，功能完整、日常可用。** 重要配置请先用 App 内「备份与恢复」导出加密备份。
>
> **免责声明**：本项目为网络调试与学习研究用途的开源工具。使用者应遵守所在地法律法规与网络服务条款；因使用本工具产生的任何后果由使用者自行承担。

## 截图

<table>
  <tr>
    <td align="center" width="33%">
      <a href="docs/screenshots/home.png"><img src="docs/screenshots/home.png" width="200" alt="首页：已连接的连接圆环、节点名 Tokyo-01 与 317 ms 延迟、底部导航栏"></a><br>
      <sub>首页：已连接的连接圆环、节点名 Tokyo-01 与 317 ms 延迟、底部导航栏</sub>
    </td>
    <td align="center" width="33%">
      <a href="docs/screenshots/nodes.png"><img src="docs/screenshots/nodes.png" width="200" alt="节点：分组胶囊与手动/自动最快控件条，订阅组下三张节点卡"></a><br>
      <sub>节点：分组胶囊与手动/自动最快控件条，订阅组下三张节点卡</sub>
    </td>
    <td align="center" width="33%">
      <a href="docs/screenshots/rules.png"><img src="docs/screenshots/rules.png" width="200" alt="规则：路由模式、规则集与去广告开关，更多设置中的带单位计数"></a><br>
      <sub>规则：路由模式、规则集与去广告开关，更多设置中的带单位计数</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <a href="docs/screenshots/diagnostics.png"><img src="docs/screenshots/diagnostics.png" width="200" alt="诊断自检：baidu.com 的直连结果与命中规则、诊断医生问题行与复制自检报告按钮"></a><br>
      <sub>诊断自检：baidu.com 的直连结果与命中规则、诊断医生问题行与复制自检报告按钮</sub>
    </td>
    <td align="center" width="33%">
      <a href="docs/screenshots/dns.png"><img src="docs/screenshots/dns.png" width="200" alt="DNS 日志：全部/异常/最近/最常/最慢五视图条与按域名分组的列表"></a><br>
      <sub>DNS 日志：全部/异常/最近/最常/最慢五视图条与按域名分组的列表</sub>
    </td>
    <td align="center" width="33%">
      <a href="docs/screenshots/connections.png"><img src="docs/screenshots/connections.png" width="200" alt="连接明细：筛选条与五条演示连接（域名、应用包名、节点、流量）"></a><br>
      <sub>连接明细：筛选条与五条演示连接（域名、应用包名、节点、流量）</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <a href="docs/screenshots/more.png"><img src="docs/screenshots/more.png" width="200" alt="更多：诊断工具与功能与系统两张入口卡"></a><br>
      <sub>更多：诊断工具与功能与系统两张入口卡</sub>
    </td>
    <td align="center" width="33%">
      <a href="docs/screenshots/home-dark.png"><img src="docs/screenshots/home-dark.png" width="200" alt="首页深色：与浅色同构图的已连接圆环与节点名行"></a><br>
      <sub>首页深色：与浅色同构图的已连接圆环与节点名行</sub>
    </td>
    <td align="center" width="33%"></td>
  </tr>
</table>

<sub>截图取自 1.0.15 页面（1080×2400 视口生成，非真机照片；图中节点与连接为演示数据）。</sub>

## 特性

**调试与诊断（本项目的重心）**
- **连接明细**：每条连接连了哪里、命中哪条规则、走的哪个节点，全程可查
- **DNS 采样统计**：逐次记录解析耗时，给出 p50 / p95、缓存与回退占比，并显示与 30 ms 预算的对比
- **泄漏自检与诊断包**：一键自检 DNS/路由泄漏；诊断包（版本、内核、DNS 统计、脱敏日志）分享前可预览
- **诊断医生与服务可用性**：诊断医生检查时钟、网络、强制门户、私人 DNS、电池优化等会打断隧道的问题，给出结论与一键修复；服务可用性同卡展示常用服务经当前线路的检测结果（仅手动触发）
- **流向日志**：内核级连接流向与应用日志分级过滤、搜索、导出

**SSH 终端**
- 中文直输：终端内支持中文输入法组合与候选栏，与可翻页键栏（标准 / tmux / 极简）并存
- 保活与重连：前后台保活探测、指数退避重连，配合 tmux / screen 保持远端会话
- 密钥库：Ed25519 密钥生成与导入，口令 + 生物识别解锁，按主机绑定凭据
- 加密同步：口令加密的导出/导入（P0）与 WebDAV 同步（P1），支持合并、冲突恢复、旧版本保留与设备吊销
- 扫码配对：旧设备在同步页生成二维码或 26 位手动码（5 分钟有效、一次性），新设备扫码或输入手动码后补齐 WebDAV 凭据、经 WebDAV 密文通道交换配对信息，双端 6 位确认码一致且旧设备手动批准后才下发同步密钥并拉取同步；二维码/手动码不含 WebDAV 凭据、同步口令与密钥
- 指定节点：主机可固定走指定节点出口，节点不可用或代理运行中新加节点在连接前明示并停住，不回退直连
- SFTP 文件：终端 ⋯ 菜单「文件」复用当前连接打开 SFTP 通道（不重新认证），支持浏览/上传/下载/新建文件夹/重命名/删除、进度与后台通知，断线不假装续传
- 端口转发：终端 ⋯ 菜单「转发」按主机管理本地（-L）/ 远程（-R）/ 动态 SOCKS5（-D）规则，随会话自动启停与重连恢复；默认仅绑定 127.0.0.1，局域网绑定需显式确认，端口占用与服务端拒绝有明确提示

**连接与分流**
- 规则分流：域名 / 域名后缀 / 关键字 / IP 段 × 代理 / 直连 / 阻断，另有规则集与预设（绕过中国大陆、全局代理、全局直连）
- 站点锁定：把站点固定走指定节点，即使处于直连模式也生效
- 场景自动化：按 Wi-Fi SSID / 移动数据自动切换路由预设
- Kill Switch 双模式：断开时阻断与始终阻断；局域网地址恒直连
- 按应用分流、自动选择节点（按延迟、可达率与冷却状态推荐「自动 — 最快」；可开启自动重连，每次连接最多重试一次，并可选择断开时切换节点）、节点健康采样（记录最近 30 分钟可达率与平滑延迟）
- 外部自动化：Tasker / MacroDroid / adb 通过 START · STOP · TOGGLE 三个 Intent 启停隧道，无界面、幂等（见 [docs/23](docs/23-automation.md)）

**协议与订阅**
- 7 种协议：VLESS · VMess · Trojan · Shadowsocks · Hysteria2 · TUIC · WireGuard
- 传输与安全：XHTTP / REALITY / TLS 等主流组合
- 订阅四格式解析：base64 · Clash YAML · sing-box JSON · SIP008；扫码、剪贴板、链接、手动填写四路导入

**隐私与安全**
- 节点凭证 SQLCipher 整库加密；备份为口令加密文件，无口令不可恢复
- 日志与分享强制脱敏：节点地址、UUID、密钥在写出前替换；崩溃上报可关，发送前脱敏
- 本地 API（127.0.0.1 + Token）供自动化调用，默认关闭（见 [docs/14](docs/14-local-api.md)）

**体验**
- 中英双语（可跟随系统或独立切换）、浅色 / 深色 / 纯黑三档外观（纯黑为深色模式开关）
- 桌面小部件与快捷设置磁贴；应用内「关于 → 版本更新」检查更新（SHA-256 与签名双校验后才交系统安装器）

## 下载与安装

到 [Releases](https://github.com/justnpcx/starveil/releases) 下载对应 ABI 的 APK（需 Android 10 / API 29 以上）：

| 文件 | 适用设备 |
|---|---|
| `starveil-vX.Y.Z-arm64-v8a.apk` | 主流手机 / 平板（**推荐**） |
| `starveil-vX.Y.Z-armeabi-v7a.apk` | 旧款 32 位设备（含部分电视棒） |
| `starveil-vX.Y.Z-x86_64.apk` | 模拟器 / x86 设备 |

1. 安装时如系统提示，允许「安装未知应用」。
2. 已装旧版可在 App 内「关于 → 版本更新」直接升级；更新包在下载后校验 SHA-256 与签名证书，不匹配不会安装。
3. 想自己核对文件：下载同一 Release 的 `SHA256SUMS`，用 `sha256sum -c SHA256SUMS` 校验。

## 快速上手

1. **下载安装**：到 [Releases](https://github.com/justnpcx/starveil/releases) 下载对应 ABI 的 APK，在 Android 10 / API 29 及以上安装（按系统提示允许「安装未知应用」）。
2. **导入订阅/添加节点**：进入 **节点** 页，点右上角 **+**（添加或导入）→ 在「添加节点」面板选择 **扫一扫**、**剪贴板导入**、**导入订阅** 或 **手动添加**。
3. **连接并自检**：回 **首页** 点实体连接按钮连接，再到 **更多 → 诊断自检** 运行自检与诊断医生（**更多 → 连接明细** 查看流量去向与命中规则）。

## 架构

单 Activity + Jetpack Compose，多模块硬边界：

```
:app ── 导航 / 装配（禁止直连内核，只经 KernelBridge）
  ├── :feature:dashboard   首页（连接、遥测、健康）
  ├── :feature:profiles    节点 / 分组 / 订阅
  ├── :feature:rules       路由规则 / 站点锁定 / 场景 / 最近流向
  ├── :feature:editor      节点编辑
  ├── :feature:logs        日志
  └── :feature:settings    设置 / 诊断 / 连接 / 备份
:core:kernel       ── sing-box 1.14.10 自维护 fork（libbox）+ KernelBridge 唯一契约
:core:probe        ── 延迟探测 / 健康采样 / DNS 采样 / 泄漏自检
:core:ui           ── 设计系统（主题 / 组件 / 图标）
:core:model        ── 数据模型（Profile / ProxyGroup / Rule / 健康评分 / 选点）
:core:subscription ── 订阅解析（base64 / Clash YAML / sing-box JSON / SIP008）
:core:data         ── Room(SQLCipher) / DataStore
:benchmark         ── Macrobenchmark 基线测量
```

技术栈：Kotlin + Compose (Material 3) + Hilt + Coroutines/Flow + Room + WorkManager。模块职责与边界规则见 [产品指南](docs/03-top-tier-product-guide.md)。

## 构建

```bash
# 需要 JDK 17 + Android SDK（compileSdk 36）
./gradlew :app:assembleDebug
./gradlew testDebugUnitTest checkTranslations lintDebug   # 发布前必跑
```

`checkTranslations` 校验全模块中英字符串键与占位符双向一致。内核 AAR 的构建方式（一次只编一个 ABI）见 [docs/04-libbox-build.md](docs/04-libbox-build.md)。签名密钥不入库，CI 只做 debug 构建与 lint。

## 自动化

- **外部 Intent**：`START` · `STOP` · `TOGGLE` 三个动作启停隧道，无界面、幂等，适合 Tasker / MacroDroid / adb（见 [docs/23](docs/23-automation.md)）
- **本地 API**：`127.0.0.1` + Token，默认关闭，供本机自动化调用（见 [docs/14](docs/14-local-api.md)）

## 安全与隐私

- 凭证加密存储、日志脱敏、备份加密，细节见 [隐私政策](docs/10-privacy-policy.md)（与 App 内版本同一份）。
- 发现安全问题请按 [SECURITY.md](SECURITY.md) 私密上报，不要开公开 Issue。

## 路线

| 阶段 | 状态 |
|---|---|
| 核心能力（7 协议 / 规则分流 / 站点锁定 / Kill Switch / 订阅） | 已交付 |
| 调试套件（连接明细 / DNS 采样 / 泄漏自检 / 诊断医生 / 诊断包） | 已交付 |
| 体验打磨（双语 / 主题 / 场景自动化 / 自动化入口） | 已交付 |
| 1.0.x 日常维护与问题修复 | 持续进行 |

## 文档

- [产品指南与里程碑定义](docs/03-top-tier-product-guide.md) · [隐私政策](docs/10-privacy-policy.md) · [真机验证记录](docs/11-device-verification.md)
- [本地 API](docs/14-local-api.md) · [外部自动化](docs/23-automation.md) · [规则市场](docs/15-rule-market.md)
- [libbox 构建](docs/04-libbox-build.md) · [发布流程](docs/12-release.md) · [技术裁定](docs/24-decisions.md)
- [更新日志](CHANGELOG.md) · [安全策略](SECURITY.md) · [About 元数据](docs/31-about-metadata.md)

## 贡献

欢迎 Issue 与 PR。提交前请跑 `./gradlew testDebugUnitTest checkTranslations lintDebug`，并保持中英文字符串键一致；模块边界规则见 [CONTRIBUTING.md](CONTRIBUTING.md) 与 [产品指南](docs/03-top-tier-product-guide.md)。

## 致谢

- [sing-box](https://github.com/SagerNet/sing-box)（[SagerNet](https://github.com/SagerNet)）—— 内核，本项目在其基础上维护 [自维护 fork](docs/04-libbox-build.md)
- [gomobile](https://github.com/sagernet/gomobile) —— Android 绑定构建
- Jetpack Compose · Material 3 · Hilt · Room —— 应用框架

## 许可证

**GNU General Public License v3.0**（见 `LICENSE`）。本项目基于 sing-box 等 GPL 开源工作，衍生与分发须继续以 GPL 开源并提供源码。

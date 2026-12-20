# Z7 真机取证目录（2026-12-20，PR #138）

本目录存放首页 Z7 + 订阅刷新身份重映射（§6）在**真机**上的补测证据。
当前为模板；有设备后按本文件采集，并把结果填进
[`PR-BACKFILL-TEMPLATE.md`](PR-BACKFILL-TEMPLATE.md) 后回填 PR #138。

## 目录约定

```
z7-real-2026-12-20/
├── README.md                     # 本文件：采集命令与命名规则
├── PR-BACKFILL-TEMPLATE.md       # 复制到 PR 评论的回填模板
├── screenshots/                  # 逐项截图（PNG）
├── logs/                         # logcat / dumpsys / 命令输出（TXT）
└── video/                        # 减动效/断连重连录屏（MP4）
```

命名统一 `NN-<项>-<状态>.<ext>`，例如：

- `screenshots/01-home-connected-light.png`
- `screenshots/02-home-disconnected.png`
- `screenshots/03-home-connecting.png`
- `screenshots/04-home-manual-source.png`
- `screenshots/05-home-long-name-ipv6.png`
- `screenshots/06-home-dark-connected.png`
- `screenshots/07-four-titles.png`
- `screenshots/08-home-tall-920.png`
- `screenshots/09-home-idle-no-arc.png`
- `screenshots/10-refresh-positive-home.png`（刷新后：延迟 pill/国旗/时间保留）
- `screenshots/11-refresh-positive-nodes.png`（刷新后：收藏星标/延迟/国旗保留）
- `screenshots/12-vanish-home-fallback-group.png`（身份消失：回退整组）
- `screenshots/13-vanish-scene-cleared.png`（身份消失：场景目标置空）
- `screenshots/14-vanish-perapp-default.png`（身份消失：分应用回落 Tunnel default）
- `screenshots/15-vanish-nodes-only-beta.png`（身份消失后节点列表）
- `logs/refresh-entry1-home.log`
- `logs/refresh-entry2-nodes.log`
- `logs/refresh-entry3-worker.log`
- `logs/refresh-vanish.log`
- `logs/coldstart-transient.txt`（冷启动首帧空态观察记录）
- `logs/regression-network-switch.log`
- `video/reduced-motion-on.mp4`
- `video/reduced-motion-off.mp4`

## 采集前记录（写入回填模板顶部）

```bash
adb devices
adb shell getprop ro.product.model
adb shell getprop ro.build.version.release
adb shell getprop ro.build.version.sdk
git rev-parse HEAD
sha256sum app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
date -Iseconds
```

要求 `ro.build.version.sdk >= 29`；192.168.50.40（API 25）装不上，优先用
192.168.50.118（Android 11）。

## 采集命令

### 1. 安装与启动

```bash
bash scripts/adb-install.sh -r app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
adb shell monkey -p com.justnpcx.starveil 1
```

无线连接失败先 `adb kill-server && adb start-server`，`adb mdns services` 里
`_adb-tls-pairing` 用于 `adb pair`，`_adb-tls-connect` 用于 `adb connect`。

### 2. §6 三入口刷新

准备：测试订阅组 ≥2 个节点；选中其中一个（不是整组）；收藏该节点；等健康探针
出延迟/国家；建一个 `SceneTarget.Node` 指向它；分应用把一个 app 指到它。

```bash
adb logcat -c
adb logcat -s StarveilRemap:I > logs/refresh-entry1-home.log   # 首页刷新钮后 Ctrl-C
# 节点页组刷新：
adb logcat -c
adb logcat -s StarveilRemap:I > logs/refresh-entry2-nodes.log
# 6h Worker 手动触发：
adb shell dumpsys jobscheduler | grep -B3 -A8 com.justnpcx.starveil
# 找到 starveil-subscription-update-<groupId> 的 job id
adb shell cmd jobscheduler run -f com.justnpcx.starveil <jobId>
adb logcat -d -s StarveilRemap:I > logs/refresh-entry3-worker.log
```

每次刷新后截图/确认：订阅行仍是订阅态、节点名/延迟 pill/国家旗/收藏星标不变、
健康曲线连续、场景仍指向同身份节点、分应用仍生效；`adb shell am force-stop
com.justnpcx.starveil` 重开后选中仍在。

身份消失负例（把测试订阅里选中节点删掉再刷新）：

```bash
adb logcat -d -s StarveilRemap:I > logs/refresh-vanish.log
```

期望日志关键字：

- `target remapped: group=… oldId=… newId=…`
- `target fallback: group=… oldId=… oldKey=… fallback=group:…`
- `scene target cleared: group=… scene=… oldId=… oldKey=… fallback=null`
- `per-app cleared: group=… package=… oldId=… oldKey=… fallback=default`

### 2.5 可选的测试订阅源（2026-12-20 补充，均已实测）

订阅抓取走 `HttpURLConnection`（跟随重定向），解析器链要求**正文是
base64（内层为换行分隔的分享链接）**——纯文本链接列表会被
`UnknownSubscriptionParser` 判为 unknown、`parsed 0`（实测踩过）。合成
VLESS 链接即可，节点名/服务器都用测试值：

```text
# V1（两条，重映射/保活测试）
vless://aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa@one.one.one.one:443?security=none&type=tcp#Z7-Alpha
vless://bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb@dns.google:443?security=none&type=tcp#Z7-Beta

# V2（仅 Beta，身份消失负例；URL 不变，只换服务端内容）
vless://bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb@dns.google:443?security=none&type=tcp#Z7-Beta
```

选用 `one.one.one.one` / `dns.google` 这类可解析主机的好处：节点页能出
**国家旗**（GeoIP）和 **延迟 pill**（Retest/健康探针 TCP 可达），
正好用来验证 favorite/latencyMs/country 三字段的继承；换成
`alpha.example.com` 则三者皆空（只测重映射时可用）。

| 源 | URL 形态 | 内容可变？ | 适用 |
|---|---|---|---|
| httpbin 静态 | `https://httpbin.org/base64/<b64(正文)>` | 否（内容编码在 URL 里） | 导入/基础刷新冒烟 |
| httpbin 跳转 | `https://httpbin.org/redirect-to?url=<已编码的可变源URL>` | 是（改跳转目标内容） | 无自有主机时的消失/恢复负例 |
| 自建可变 HTTPS 文件 | 任意可写的 HTTPS 静态文件（本机网盘/Caddy `file_server`/对象存储均可），**订阅 URL 固定指向该文件，测试时只改文件内容** | 是 | 三入口全量 + 负例（推荐） |

注意：

- Android 9+ 默认禁 cleartext，本地 `http://` 源不可用；用 HTTPS。
- 负例只要服务端内容里去掉被选中的节点再触发刷新即可，**不必改 App 内
  订阅地址**（App 也没有改地址的入口，只能删组重订）。
- 本仓库是公开仓库：自建源的真实域名/带 token 的路径**不要写进提交**，
  按上表形态用占位符描述即可；截图里若出现订阅地址需打码。

### 3. 截图

```bash
adb exec-out screencap -p > screenshots/01-home-connected-light.png
```

逐项至少覆盖：浅色已连接、未连接、连接中、手动态、极端长名 IPv6、深色已连接、
四页标题并列、高屏 920、空载无弧（0 B/s）。

### 4. 尺寸/字号/减动效

```bash
adb shell wm size 1080x2550   # 密度 3 → 约 360×850dp
adb shell wm size 1080x2760   # 约 360×920dp
adb shell wm size reset
adb shell settings put system font_scale 1.3
adb shell settings put system font_scale 1.0
adb shell settings put global animator_duration_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global window_animation_scale 0
# 录屏：adb shell screenrecord /sdcard/z7-rm.mp4 && adb pull /sdcard/z7-rm.mp4 video/
# 恢复：
adb shell settings put global animator_duration_scale 1
adb shell settings put global transition_animation_scale 1
adb shell settings put global window_animation_scale 1
```

### 5. 回归日志

```bash
adb logcat -d > logs/regression-network-switch.log
adb shell dumpsys activity activities > logs/activity.txt
```

覆盖：七协议各连一节点通流量、WG 纯 IPv6、断连重连、Wi-Fi↔移动数据切换不掉、
测速/历史切换。

## 脱敏与提交规则

- 本仓库是公开仓库：**不要提交真实订阅链接、节点域名/IP、UUID/密码/密钥、真实节点名**。
- 截图/日志先脱敏；测试用 `example.com` 与合成节点名，或对真实信息打码/替换后再放入本目录。
- 原始未脱敏证据只留本机 `/tmp` 或私有位置，不 `git add`。
- 只提交文本/截图/录屏；数据库导出（`databases/starveil.db`）含节点信息，不入库。
- 提交时在 commit message 注明 `docs(recordings): Z7 real-device evidence`，并追加到 `feat/home-z7`（PR #138）。

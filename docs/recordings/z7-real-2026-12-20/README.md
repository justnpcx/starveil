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
- `screenshots/10-scene-node-remapped.png`
- `screenshots/11-per-app-route-remapped.png`
- `logs/refresh-entry1-home.log`
- `logs/refresh-entry2-nodes.log`
- `logs/refresh-entry3-worker.log`
- `logs/refresh-vanish.log`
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

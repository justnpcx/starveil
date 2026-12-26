# 1.0.15 README 8 张截图真机对照（2026-12-26）

G 段（README 截图更新）真机验收记录：在 Fire TV Stick 4K Max 上安装 GitHub Release 的
1.0.15 正式包，逐页核对 `docs/screenshots/` 的 8 张 README 截图是否与 1.0.15 真机 UI 一致。

## 设备与包

- Fire TV Stick 4K Max（AFTKRT），Android 11 / SDK 30，armeabi-v7a，`192.168.50.118:5555`。
- APK：GitHub Release `v1.0.15` 的 `starveil-v1.0.15-armeabi-v7a.apk`（`adb install -r`）。
  arm64 包在本机报 `INSTALL_FAILED_NO_MATCHING_ABIS`（设备仅 32 位）。
- 安装后 `dumpsys package com.justnpcx.starveil`：`versionName=1.0.15`、`versionCode=10015`、
  `minSdk=29`、`targetSdk=35`（此前为 1.0.14，覆盖安装成功）。
- 显示：临时 `wm size 1080x2400`、`wm density 480`（360×800dp，与 README 截图同视口），
  验证后已 `wm size reset` / `wm density reset` 恢复 1920×1080@320。
- 语言与主题：App 内切到简体中文，日/夜间主题分别拍摄 `home.png` 与 `home-dark.png`。
  `diagnostics.png`、`connections.png`、`more.png` 拍于切换中文之前（系统默认英文），其余 5 张为中文 UI。

## 演示数据（非真实节点）

设备此前数据为空。通过 App 注册的 `vless://` VIEW intent 注入 3 个脱敏演示节点
（`tokyo-01.example` / `osaka-02.example` / `seoul-03.example`，VLESS，UUID 全 1 合成），
点选 `Tokyo-01` 后连接；假节点不产生真实流量，因此 `connections` 为 0 行空态。
验证结束后已停止隧道并 `pm clear` 清除演示数据与语言/主题设置。

## 方法

`adb install -r` → `monkey`/`am start` 启动 → `input tap`/`input swipe` 导航 →
`am start -a android.intent.action.VIEW -d 'vless://…'` 注入节点 → `screencap -p` 取帧、
`uiautomator dump` 取文本与 bounds。清理用 `am broadcast -a com.justnpcx.starveil.action.STOP`
停止隧道，`pm clear`、`wm reset`、移除 adb reverse、停止本地测试 HTTP 服务。

## 8 张逐图对照

真机帧均为 1080×2400（360×800dp），存放在本目录，文件名与 `docs/screenshots/` 一一对应。

| 真机帧 | 对应 README 图 | 真机状态 | 对照结论 / 差异 |
| --- | --- | --- | --- |
| `home.png` | `home.png` | 中文浅色，已连接：圆环 +「已连接」+ `Tokyo-01` + `511 ms` + 底部四 tab | 一致。延迟 511 ms 为真机探测值（README 317 ms 为演示值）；Fire TV 沉浸式无状态栏（README 的 9:41 状态栏为生成器固定演示状态栏） |
| `home-dark.png` | `home-dark.png` | 中文深色，同构图已连接：`Tokyo-01` + `501 ms` | 一致；仅延迟数值不同（演示值 317 ms） |
| `nodes.png` | `nodes.png` | 中文，3 节点：页头放大镜/+/刷新；左胶囊「全部 · 3 个节点 ⌄」；右连体分段「手动 / 自动最快」；组头「不分组 · 3 个节点」；Tokyo-01/Osaka-02/Seoul-03 三卡完整，Tokyo-01 显示 511 ms pill | 布局一致。数据态差异：真机为不分组、选中「手动」（README 为订阅组「订阅组 · 3 个节点 手动选择」+ ⋮、自动最快选中）；3 卡完整高于底栏，无省略号 |
| `rules.png` | `rules.png` | 中文，滚动到更多设置：全局直连/规则集（版本 2026-12-24、检查更新、去广告开关）/更多设置 6 行带单位计数（规则市场 0 个、分应用路由 0 个、已配置规则 4 条、自建规则 0 条、站点锁定 0 个、最近流向 2 条） | 一致。计数为真机真实值（README 演示值 2/2/12/5/1/3）；序号圆盘/只读兜底卡属二级页未入镜（与 G 声明一致） |
| `diagnostics.png` | `diagnostics.png` | 英文（切换中文前），baidu.com 选中：结果 `Direct`、`rule_set=geosite-cn`、`Preset fallback`、规则集 `ads, geosite-cn, geoip-cn`；诊断医生「Battery optimisation is on」问题行；「Copy check report」 | 一致；中文文案在诊断页 dump 中核对为「诊断自检 / 诊断医生 / 电池优化已开启 / 复制自检报告 / DNS 日志」 |
| `connections.png` | `connections.png` | 英文（切换中文前），分段 `Live / All` + 应用/节点/规则三筛选 chip，空态「No connection matches」 | 结构一致。假节点无真实流量故无连接行；README 5 行为演示数据 |
| `dns.png` | `dns.png` | 中文，五视图「全部 / 异常 / 最近 / 最常 / 最慢」，异常—最近加宽分界可见，选中「全部」加粗带下划线；3 个域名分组（tokyo-01/seoul-03/osaka-02.example），含次数/最慢/最近/失败；顶栏 ⋮ | 一致。计数为真机采样值（24 次查询 / 平均 643 ms）；选中下划线同样被胶囊裁剪成弧角，与 README 图渲染一致 |
| `more.png` | `more.png` | 英文（切换中文前），诊断工具 4 行 + 功能与系统 3 行，底栏 More 选中 | 一致。真机确认 1.0.15 更多页没有带单位计数与开关（与 G 的偏差声明一致） |

## 结论

- 8/8 张真机帧与 `docs/screenshots/` 的 1.0.15 README 截图在布局、组件、文案结构上一致，
  不存在 1.0.14 过期截图（Z12.1 单环首页、节点页新控件条、规则页带单位计数、DNS 五视图、
  更多页两卡均已真机确认）。
- 差异仅为演示数据值（延迟/计数/连接行）与设备语言（3 张英文帧）、Fire TV 无系统状态栏；
  这些差异不影响「README 截图代表 1.0.15 UI」的结论。
- 验证后设备已恢复：1.0.15 正式包保留安装，数据为空，显示/密度已 reset，隧道已停止。

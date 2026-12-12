# 24 · RainClash Top 5 接续书（T1、T2、T3 已落地；T4–T5 待做）

> 本文件是给下一次会话的自包含接续件：列明已完成项（勿重做）、剩余项、入口文件与已知风险。
> 分支：`feat/rainclash-top5`，切自 `feat/ui-review-fixes` 的尖端 `c482674`（PR #80 未合并，基线必须含 D1–D7）。PR #80 合并后，本分支 rebase 到 `main` 即可。

## 已完成

**T1 PowerFace**（`power/PowerFace.kt` + 首页接线 + `docs/23` 映射表）
**T2a 模型与脱敏**（`doctor/Finding.kt`、`DiagnosticReport.kt`、`diagnostics/Redactor.kt`；bundle 与 crash 均委托）
**T2b 探针**（`probes/ClockProbe`、`PortalProbe`、`PathVerification`、`KernelFailure`、`ProbeFindings`）
**T2c 环境扫描**（`probes/EnvironmentScanner` + `EnvironmentRules`）
**T2d 一键修复**（`doctor/FixRunner.kt`、`TunnelControl`、`DoctorModule`；Doctor 卡有 "Fix everything"）
**T3 服务可用性**（`services/ServiceDefinition.kt`、`ServiceChecker.kt`；诊断页 Services 卡，手动触发）
**首页矮窗口修复**：内容高度 <620dp 时挂回滚动（电视 540dp），手机不受影响

## 已完成：T1 智能电源键（PowerFace）

- `feature/dashboard/.../power/PowerFace.kt`：19 态 `PowerState`、`PowerAction`、`PowerFace`、`PowerInputs`、纯函数 `resolvePowerFace`、`ConnectionPhase` 七态、`HEAL_LADDER` 三级。
- 单测：`PowerFaceTest`，覆盖全部分支、相位映射、阶梯耗尽。
- 首页接线：环点按执行 `face.primary`；出口卡在 `face.repair != null` 时多一行修复入口；`LIVE` 在探针通过后变 `VERIFIED`。
- 27 态映射表与"仅模型/不适用"清单：`docs/23-rainclash-t1-powerface.md`。
- 未接：`VPN_TAKEN`（无法可靠检测）、`PORTAL`/`CLOCK_SKEW`（等 T2b）、`EXPIRED`/`QUOTA_EXHAUSTED`（等 T4a）、`DIRECT`（首页未读预设）。自愈阶梯第 2/3 级需要内核 hook。

## 已落地：T2 诊断医生（保留本节作为设计说明）

**T2a 模型与报告**
- 入口：`core/data/diagnostics/DiagnosticBundle.kt`（已有文本 bundle，无结构化模型）。
- 新增：`Finding(severity, cause, remedyId)`、`Remedy(kind=auto/system/manual, reach, undoable, settleMs)`、报告生成。
- 脱敏是硬要求：节点地址/端口、UUID、订阅 URL、`subscription-userinfo` 必须替换。建议写 `Redactor` 纯函数 + 单测（输入样例含真实形态的假数据，仓库不留真实节点）。

**T2b 探针**
- 时钟偏差：`HTTP Date` 响应头 vs `System.currentTimeMillis()`，阈值 ≥2min 报警。
- Captive portal：`http://connectivitycheck.gstatic.com/generate_204`，期望 204；200/302 → portal。
- 路径验证：复用 `ExitProbe`（已有 5s 超时、经隧道）。
- 不做的：Telegram 探针（调研已裁定不借鉴）。
- Go 侧故障原因枚举：本项目没有独立 Go 探针层，内核错误从 `KernelBridge`/libbox 的 reason 字符串映射到 Kotlin enum，不要为对齐 RainClash 引入 Go。

**T2c 环境扫描**
- 竞品 VPN：`VpnService.prepare(context) != null` 且本应用未授权 → 提示；无法区分具体应用。
- 私有 DNS：`LinkProperties.privateDnsServerName`（API 28+）。
- hosts 条目：`/system/etc/hosts` 只读检查非默认条目（需 try/catch，多数设备可读）。
- 电池限制：`PowerManager.isIgnoringBatteryOptimizations(packageName)`。
- 取舍：DPI 工具/境外代理无可靠公开 API，不做，写进 PR。

**T2d 一键修复**
- 计划执行器：`List<Remedy>` 里 `auto` 的按序跑，每步用路径验证确认，最后报"修好 N 项"。
- `system`/`manual` 只给入口（设置页、系统 VPN 设置），不自动跳。
- 依赖：T2a 的模型 + T2b 的验证。

## 已落地：T3 服务可用性检查（保留本节作为设计说明）

- 入口：`core/data/network/ExitProbe.kt` 是现成的"经隧道发一个请求"的样板。
- 服务清单：Google / YouTube / ChatGPT / Netflix，URL 与判定规则集中在一个 Kotlin 对象里，便于后续配置。
- 状态枚举照搬：available / unavailable / restricted / disallowed-isp / blocked / unsupported-region / originals-only / coming-soon / timeout / failed。
- 预算：并发 4、总预算 ≈ 6×单项超时、HTML 读取上限 512KiB；单测用假 `HttpURLConnection` 工厂。
- 触发：诊断页手动按钮；不做自动跑（耗电/流量）。
- 注意：不要用 `InetAddress` 判定地区；地区标记从响应体/重定向解析，解析规则写进 PR。

## 剩余：T4 流量预测

- **T4a 阻塞点**：`SubscriptionUserInfo`（`core/model`）已解析并显示在节点页，但**没有按天历史**，预测需要最近 7 天日均。
  - 方案 A：Room 加一张 `usage_snapshot(groupId, epochDay, usedBytes)`，每次刷新写一条，保留 60 天（需要 migration）。
  - 方案 B：DataStore 存一个 60 天的环形数组（无 migration，但读写整块）。
  - 建议 A：查询简单，且与现有 Room 迁移体系一致（`StarveilMigrations`）。
- **T4b**：`TrafficForecast` 纯函数 + 六态（gathering/depleted/plenty/lasts/until/early），单测覆盖六态与"提前 N 天"。展示位置建议节点页的用量条下方（现有 `UsageBanner`）。

## 剩余：T5 站点锁定

- 入口：`core/kernel/config/ConfigBuilder`（规则生成）。先读它如何把预设、用户规则、场景拼成 sing-box route。
- 目标：锁规则插在**模式与用户规则之前**；锁定的站点永不 DIRECT，即使 `GLOBAL_DIRECT`。
- 出口记忆：按"同名 + 同地址端口"匹配，改名不丢锁；订阅刷新后重解析。
- 预设七项：Claude / ChatGPT / Gemini / Grok / Perplexity / DeepSeek / Cursor，geosite/域名/地址段集中定义。
- Kill Switch 联动：断开时被锁域名保持阻断（应用侧生成 reject 规则）。
- **红线**：应用侧配置生成能表达就不加 fork 补丁；若必须改内核，停下并在 PR 里写明等裁决。

## 不做（调研已裁定）

跨平台托盘/热键、提供商平台、季节性背景、Lovense 联动、Telegram 中继、滑动多页首页、钱包式订阅卡造型。

## 通用约束（原任务书）

不动内核/协议/路由/DNS/Kill Switch 核心/订阅/加密存储；不做 M5 自动选节点（T1 的 bestNode 只在点按时）；不抄 RainClash 的 Dart 与 mihomo Go 代码；不建立对上游的持续依赖。

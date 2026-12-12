# 23 · T1 智能电源键状态机（PowerFace）

> 来源：参考实现 `lib/features/power/face.dart` 的 `resolvePowerFace`（27 态）与 `doctor/supervisor/health.dart` 的 `ConnectionPhase` / `HealStep`。只移植模型，不复制 Dart 代码。
> 实现：`feature/dashboard/.../power/PowerFace.kt`（纯函数 + 单测），首页 `DashboardScreen` 消费。

## 1. 27 态映射表

「已接线」= 首页当前有数据源，能在真机上触发；「仅模型」= 状态已存在、输入来自 T2/T4，探针落地前恒为 false；「不适用」= 与 Starveil 的产品形态无关，逐条写明原因。

| # | 参考实现 态 | Starveil | 状态 | 说明 |
|---|---|---|---|---|
| 1 | noProfile | `NO_TARGET` | 已接线 | 没有任何选中的节点/分组 |
| 2 | starting | `STARTING` | 已接线 | 连接中，环点按为 WAIT |
| 3 | accountLocked | — | 不适用 | 提供商账号体系，Starveil 无账号 |
| 4 | trafficLocked | — | 不适用 | 同上，由订阅服务器拒绝，不在客户端表达 |
| 5 | revoked | — | 不适用 | 同上 |
| 6 | noServers | `NO_SERVERS` | 已接线 | 有订阅但没有节点 |
| 7 | vpnTaken | `VPN_TAKEN` | 不适用 | 需区分"被别的 VPN 占用"与"未授权"，`VpnService.prepare` 对两者都返回非空，无法可靠区分；按裁决 6 不接线 |
| 8 | vpnLost | `VPN_LOST` | 已接线 | 仅系统收回隧道时；Kill Switch / 站点锁的主动阻断走 `BLOCKED` |
| 9 | vpnDenied | `VPN_DENIED` | 已接线 | `VpnService.prepare != null` |
| 10 | portal | `PORTAL` | 已接线 | 断开时低频跑 `PortalProbe`（90s），命中即显示 |
| 11 | offline | `OFFLINE` | 已接线 | `ConnectivityManager` 默认网络回调 |
| 12 | clock | `CLOCK_SKEW` | 已接线 | 断开时低频跑 `ClockProbe`（90s），偏差超阈值即显示 |
| 13 | expired | `EXPIRED` | 已接线 | 首页读 `subscriptionUsage` 的 `expire`，与当前目标所属分组对应 |
| 14 | exhausted | `QUOTA_EXHAUSTED` | 已接线 | 同上，`usedBytes >= totalBytes` 即显示 |
| 15 | ending | — | 不适用 | 断开在连接态内完成，没有可观察的 ending 窗口；该态已删 |
| 16 | off | `OFF` | 已接线 | 正常未连接 |
| 17 | paused | — | 不适用 | Starveil 没有"暂停隧道"概念；断开即断开 |
| 18 | verifying | `VERIFYING` | 已接线 | 隧道已起、出口探针未回 |
| 19 | recovering | `RECOVERING` | 已接线 | 自动重连/换节点进行中 |
| 20 | brokenClock | `CLOCK_SKEW` | 已接线 | 与 #12 同态，修复入口不同（设置页） |
| 21 | brokenPortal | `PORTAL` | 已接线 | 与 #10 同态 |
| 22 | broken | `BROKEN` | 已接线 | `WARNING`（泄漏/静默）或出口探针全失败 |
| 23 | brokenChain | — | 不适用 | Starveil 无链式代理 |
| 24 | waitingNetwork | `WAITING_NETWORK` | 已接线 | 隧道在、设备无网 |
| 25 | direct | `DIRECT` | 已接线 | 首页订阅 `routePreset`；仅在隧道已起时显示——断开就是 OFF |
| 26 | grace | — | 不适用 | 提供商宽限期，同 #3 |
| 27 | on | `ON` | 已接线 | 连接 + 出口探针通过（verified） |

合计：19 个状态（`ENDING` 删除、新增 `BLOCKED`）；已接线 17，不适用 9（含 VPN_TAKEN，理由见 #7）。

## 2. 主动作与修复

| 状态 | 主动作（环点按） | 修复 pill | 第二入口 |
|---|---|---|---|
| OFF | CONNECT | — | — |
| NO_TARGET | OPEN_NODES | — | — |
| NO_SERVERS | OPEN_NODES | — | OPEN_SETTINGS |
| STARTING | WAIT | — | — |
| VERIFYING | DISCONNECT | — | — |
| ON | DISCONNECT | — | — |
| BROKEN | RETRY | RETRY | OPEN_DIAGNOSTICS |
| RECOVERING | WAIT | — | OPEN_DIAGNOSTICS |
| WAITING_NETWORK | WAIT | — | OPEN_DIAGNOSTICS |
| OFFLINE | WAIT | — | OPEN_DIAGNOSTICS |
| VPN_DENIED | CONNECT | — | — |
| VPN_TAKEN | OPEN_VPN_SETTINGS | — | OPEN_DIAGNOSTICS |
| VPN_LOST | RETRY | RETRY | OPEN_DIAGNOSTICS |
| DIRECT | DISCONNECT | — | — |
| ENDING | WAIT | — | — |
| PORTAL | OPEN_DIAGNOSTICS | — | CONNECT |
| CLOCK_SKEW | OPEN_SETTINGS | — | OPEN_DIAGNOSTICS |
| EXPIRED | OPEN_NODES | — | OPEN_DIAGNOSTICS |
| QUOTA_EXHAUSTED | OPEN_NODES | — | OPEN_DIAGNOSTICS |

## 3. 自愈阶梯

`HEAL_LADDER = [RESET_CONNECTIONS, RESTART_CORE, RESTART_TUNNEL]`，`nextHealStep(attempt)` 到第四步返回 null。

当前 `RETRY` 执行第一级：断开 → 重连（内核重建 outbounds）。第二、三级需要内核层 hook，应用侧没有暴露，阶梯作为数据存在，等内核接口落地再接。**bestNode 不在阶梯上**：重试不得自动换节点。

## 4. 已验证

`verified` 只在"连接已建立且出口探针通过"时为 true。探针沿用已有的 `ExitProbe`（5s 超时、经隧道、取出口 IP），不新增第二条验证路径。出口卡的 `LIVE` 在 verified 后变为 `VERIFIED`。

**探针预算偏差（已裁定）**：`ExitProbe` 是 5s × 3 个端点（最坏 15s），任务书写的是 10s。取 5s：三个端点串行，单点 10s 会让一次全失败等 30s，而 5s 已覆盖 TLS+DNS 的常见上限；真实失败在 15s 内给出，与出口卡的 30s 刷新周期一致。不再改预算。

## 5. 未做 / 待接

- `VPN_TAKEN` 不接线：Android 没有"另一个 VPN 正在占用"的可靠信号（见 §1 #7）。
- 自愈阶梯的第 2、3 级。
- 27 态中 9 个不适用项的完整理由见 §1。
- 探针只在断开时低频运行（90s）；连接中 portal 不可见，时钟比较会走隧道，均无意义。

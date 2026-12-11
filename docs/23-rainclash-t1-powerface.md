# 23 · T1 智能电源键状态机（PowerFace）

> 来源：RainClash `lib/features/power/face.dart` 的 `resolvePowerFace`（27 态）与 `doctor/supervisor/health.dart` 的 `ConnectionPhase` / `HealStep`。只移植模型，不复制 Dart 代码。
> 实现：`feature/dashboard/.../power/PowerFace.kt`（纯函数 + 单测），首页 `DashboardScreen` 消费。

## 1. 27 态映射表

「已接线」= 首页当前有数据源，能在真机上触发；「仅模型」= 状态已存在、输入来自 T2/T4，探针落地前恒为 false；「不适用」= 与 Starveil 的产品形态无关，逐条写明原因。

| # | RainClash 态 | Starveil | 状态 | 说明 |
|---|---|---|---|---|
| 1 | noProfile | `NO_TARGET` | 已接线 | 没有任何选中的节点/分组 |
| 2 | starting | `STARTING` | 已接线 | 连接中，环点按为 WAIT |
| 3 | accountLocked | — | 不适用 | 提供商账号体系，Starveil 无账号 |
| 4 | trafficLocked | — | 不适用 | 同上，由订阅服务器拒绝，不在客户端表达 |
| 5 | revoked | — | 不适用 | 同上 |
| 6 | noServers | `NO_SERVERS` | 已接线 | 有订阅但没有节点 |
| 7 | vpnTaken | `VPN_TAKEN` | 仅模型 | 需区分"被别的 VPN 占用"与"未授权"，`VpnService.prepare` 无法可靠区分 |
| 8 | vpnLost | `VPN_LOST` | 已接线 | 内核返回 `BLOCKED` 时映射到此态 |
| 9 | vpnDenied | `VPN_DENIED` | 已接线 | `VpnService.prepare != null` |
| 10 | portal | `PORTAL` | 仅模型 | 需要 T2b 的 captive portal 探针 |
| 11 | offline | `OFFLINE` | 已接线 | `ConnectivityManager` 默认网络回调 |
| 12 | clock | `CLOCK_SKEW` | 仅模型 | 需要 T2b 的时钟偏差探针 |
| 13 | expired | `EXPIRED` | 仅模型 | 需要 T4a 把 `subscription-userinfo` 的 `expire` 接进首页 |
| 14 | exhausted | `QUOTA_EXHAUSTED` | 仅模型 | 同上，读 `total` 与 `upload+download` |
| 15 | ending | `ENDING` | 已接线 | 断开进行中（`isBusy` 且未连接） |
| 16 | off | `OFF` | 已接线 | 正常未连接 |
| 17 | paused | — | 不适用 | Starveil 没有"暂停隧道"概念；断开即断开 |
| 18 | verifying | `VERIFYING` | 已接线 | 隧道已起、出口探针未回 |
| 19 | recovering | `RECOVERING` | 已接线 | 自动重连/换节点进行中 |
| 20 | brokenClock | `CLOCK_SKEW` | 仅模型 | 与 #12 同态，修复入口不同（设置页） |
| 21 | brokenPortal | `PORTAL` | 仅模型 | 与 #10 同态 |
| 22 | broken | `BROKEN` | 已接线 | `WARNING`（泄漏/静默）或出口探针全失败 |
| 23 | brokenChain | — | 不适用 | Starveil 无链式代理 |
| 24 | waitingNetwork | `WAITING_NETWORK` | 已接线 | 隧道在、设备无网 |
| 25 | direct | `DIRECT` | 仅模型 | 需要首页读到路由预设（`GLOBAL_DIRECT`），本轮未接 |
| 26 | grace | — | 不适用 | 提供商宽限期，同 #3 |
| 27 | on | `ON` | 已接线 | 连接 + 出口探针通过（verified） |

合计：19 个状态；已接线 12，仅模型 6（VPN_TAKEN、PORTAL、CLOCK_SKEW、EXPIRED、QUOTA_EXHAUSTED、DIRECT），不适用 8。

## 2. 主动作与修复

| 状态 | 主动作（环点按） | 修复 pill | 第二入口 |
|---|---|---|---|
| OFF | CONNECT | — | — |
| NO_TARGET | OPEN_NODES | — | — |
| NO_SERVERS | OPEN_NODES | — | OPEN_SETTINGS |
| STARTING | WAIT | — | — |
| VERIFYING | WAIT | — | — |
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

## 5. 未做 / 待接

- 6 个"仅模型"状态的输入源：T2b（portal、clock）、T4a（expired、exhausted）、`VPN_TAKEN` 的可靠检测、`DIRECT` 的预设读取。
- 自愈阶梯的第 2、3 级。
- 27 态中 8 个不适用项的完整理由见 §1。

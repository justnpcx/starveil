# L 段证据：端口转发（二期）

- 基线 SHA：`d57cd6f7e2a4e425a8f5946aa640198e7e9f83f0`（K 段 PR #201 合并后的 `origin/main`）
- 分支：`feat/ssh-l`
- PR：`https://github.com/justnpcx/starveil/pull/202`（首行 `基线 SHA: d57cd6f7e2a4e425a8f5946aa640198e7e9f83f0`；CI build+unit 结果见 PR 检查）
- 版本：versionName 1.0.20 / versionCode 10020（基线 1.0.19 → patch+1；开工与发版前核对远端无同名 tag）
- 日期：2026-12-29（UTC）
- flag 状态：沿用 `SSH_FEATURE_ENABLED = true`（H 段已翻开）；本段未新增用户可见入口或新 flag，转发页入口为终端 ⋯ 菜单「Port forwarding」（已连接时可用）
- 工作树：`/root/starveil-l`
- 证据目录：`docs/evidence/ssh/L/`（12 张 Fire TV 截图、4 份脱敏日志/检查记录）

## 0. 本段 schema 标注律声明（开工登记）

| 项 | 本段决定 | 说明 |
|---|---|---|
| 数据库版本 | **2 → 3（bump）** | 新增表 `ssh_forward_rule`（列 `uuid` PK、`host_uuid` 索引 `index_ssh_forward_rule_host_uuid`、`type`、`listen_address` 默认 `127.0.0.1`、`listen_port`、`target_address`、`target_port`、`enabled`、`bind_lan`、`bind_lan_effective`、同步列 `@Embedded SyncColumns`），`MIGRATION_2_3` 建表+索引，Room `@Database` version 3；生成 schema `feature/ssh/schemas/com.justnpcx.starveil.feature.ssh.data.SshDatabase/3.json` 随提交入库。 |
| 信封 `schema_ver` | **2 → 3（bump）** | 新增 `entity_type = "forward_rule"`，`content_hash` 字段集钉死为 8 键：`host_uuid, type, listen_address, listen_port, target_address, target_port, enabled, bind_lan`（`bind_lan_effective` 仅本机列，不入哈希、不上线，线包出现该字段按 `unexpected_local_field` 拒绝）。`schema_ver > 3` 回 `UPGRADE_REQUIRED`；`< 3` 整包拒绝（`INVALID_FORMAT`）。 |
| `head.json` 的 `schema_ver` | **保持 1（不 bump）** | 沿用 G/J/K 段既有协议，本段无 head 结构变化。 |

## 1. 设计要点与改动范围

1. **数据层（`data/SshEntities.kt` / `SshDaos.kt` / `SshDatabase.kt` / `SshStore.kt` / `SshVersioning.kt`）**：
   - 新表 `ssh_forward_rule` + `SshForwardRuleDao`（`observeByHost`、按 local/remote/dynamic + listen_port 排序的 `getByHost`、`getAll`、`upsert`、`deleteByUuid`、`deleteByHost`）。
   - `SshStore.saveForwardRule` 校验类型/端口/地址（`ForwardRules.isValidAddress` 拒绝空白、控制字符、bidi、>255）；非 LAN 意图时强制 `listen_address = 127.0.0.1`；维护 `bind_lan`（用户意图）与 `bind_lan_effective`（本机实际生效）两列：
     - 导入/同步带来 `bind_lan=1` 但本机未确认时 `bind_lan_effective=0`，实际监听地址由 `ForwardRules.effectiveListenHost` 固定回 `127.0.0.1`（降级律）；
     - 仅本机确认（`setForwardRuleBindLan` 或显式保存）才置 `bind_lan_effective=1` 并按 `0.0.0.0` 绑定；
     - 关闭 LAN 开关清意图与 effective 并回 `127.0.0.1`（升版本）；仅本机 effective 变化不改 `bind_lan` 时不升版本。
   - `deleteHost` 级联 tombstone 转发规则（`tombstonedForwardRules`）。
2. **转发规则模型与安全校验（`forward/ForwardRules.kt`、`forward/ForwardModels.kt`）**：
   - 类型 `local` / `remote` / `dynamic`；常量 `LOOPBACK=127.0.0.1`、`LAN_WILDCARD=0.0.0.0`。
   - `effectiveListenHost(rule)` 保证 `bind_lan=1 && bind_lan_effective=1` 才使用规则地址（空则 `0.0.0.0`），否则一律 `127.0.0.1`；`isLanExposed` 用于提示。
   - 状态模型 `ForwardRunState { STOPPED, ACTIVE, ERROR }`、`ForwardRuleStatus`、`ForwardErrors { PORT_IN_USE, REMOTE_DENIED, FAILED }`。
3. **会话内启停与增量协调（`session/SshConnectionManager.kt`）**：
   - 连接成功（CONNECTED）后 `startForwarding(rt, client)` 按主机规则启动 enabled 规则；断开 `closeConnection` 的 `NonCancellable` 路径停止全部 forwarder 并发布状态。
   - 规则增删改开关调用 `reconcileForwarding(hostUuid)` → `reconcileForwardingRuntime`：按 `forwardFingerprint`（type|effectiveListenHost|listenPort|targetAddress|targetPort）做**增量**协调，只停/删被禁、被删或变更的规则，未变规则保持运行并复用 ACTIVE 状态；新增/重启规则失败时重试一次（`delay(120)`，等 OS 释放刚关闭的监听端口）。
   - 错误分类 `classifyForwardStartFailure`：sshlib 0.4.0 的 `localPortForward`/`remotePortForward` 在失败时吞掉异常返回 null；对 REMOTE 规则判为 `REMOTE_DENIED`（提示设置 `GatewayPorts yes (or clientspecified)` 并重启 sshd），对 LOCAL/DYNAMIC 用 `ServerSocket.reuseAddress=true; bind(host, port)` 探测是否端口冲突，冲突报 `PORT_IN_USE` 并点名规则（`Port occupied: 127.0.0.1:18082 (L Local)`），其余回落 `FAILED`。
4. **自实现 SOCKS5 转发器（`forward/DynamicSocksForwarder.kt`）**：
   - sshlib 0.4.0 自带 `DynamicPortForwarder` 的每连接协程不捕获异常：连接已断开时访问本地 SOCKS 端口会在 IO 协程抛 `IllegalStateException: Channel registry is disconnected` 导致整个进程崩溃（真机实测 `FATAL EXCEPTION`）。
   - 本段实现最小 SOCKS5（no-auth、CONNECT；IPv4/域名/IPv6 目标）转发器：接受本地连接、完成 SOCKS5 握手后调用 sshlib 公开 API `client.forwardStream(readChannel, writeChannel, targetHost, targetPort, "127.0.0.1", listenPort)`，把 socket 输入/输出经 ktor `ByteReadChannel`/`ByteChannel` 接入 sshlib 的 `DataForwarder`；每个连接协程内捕获所有异常，失败回 SOCKS5 错误码（0x01/0x07/0x08）而不是崩溃；`stop()/close()` 关闭监听与活动任务。
5. **同步（`sync/SshSyncPayload.kt` / `SshSyncService.kt`）**：
   - 信封 `SCHEMA_VERSION = 3`；`FORWARD_RULE` 入 `ENTITY_TYPES`；`validateForwardRule` 校验类型、dynamic 无 target、非 dynamic 必须有 target、`bind_lan==0 && listen_address != "127.0.0.1"` 违反 `loopback_invariant`、出现 `bind_lan_effective` 报 `unexpected_local_field`；按 schema 版本做整包接受/升级/拒绝。
   - 导出 `forwardRuleWire` 恰 8 字段 + 同步列，`bind_lan==1 && bind_lan_effective==0` 时生成 `SecurityPending(FORWARD_RULE, uuid, "bind_lan")` 报告项；导入合并 `applyForwardLocalRules` 保留本机 effective（`eff = if (base.bindLan==1) localEff else 0`），降级时同样记 SecurityPending。规则随同步 T1 不含任何凭据。
6. **UI 与导航（`ui/ForwardScreen.kt` / `ForwardViewModel.kt` / `SshTerminalScreen.kt` / `StarveilNavHost.kt` / `StarveilShell.kt`）**：
   - 终端 ⋯ 菜单新增「Port forwarding」（`ssh-menu-forward`，连接且会话存在时可用），路由 `ssh/forward/{hostUuid}?sessionUuid={sessionUuid}`，`ownsWindow` 覆盖 `ssh/forward/` 前缀。
   - 转发页：顶部标题 `Port forwarding · <主机名>`、默认 loopback 说明、`New rule`、规则卡片（类型标签 `L Local` / `R Remote` / `D Dynamic`、目标、状态、开关）、错误卡与空态。
   - 新建/编辑弹层：类型三选一；Listen port、Listen address（默认 `127.0.0.1`，仅 Allow LAN 开启时可编辑为 `0.0.0.0`）、Target address/port（dynamic 显示 SOCKS5 提示，无 target）、`Allow LAN access` 开关及警告副标题（"Warning: other devices on the network can reach this forwarded port. Off keeps the default 127.0.0.1 binding."）、Enabled 开关（"Starts when the session connects, stops on disconnect."）、表单校验（端口 1–65535、地址、target 必填）。
   - 降级确认区：`bind_lan=1 && bind_lan_effective=0` 的规则显示已降级说明并提供「确认绑定局域网」/「保持 127.0.0.1」操作。
   - 状态文案：`Forwarding · <bound>`、`Port occupied: <addr> (<type>)`、`Remote forwarding rejected by server. Set GatewayPorts yes (or clientspecified) in sshd_config and restart sshd.`、`Forwarding failed`、`Session not connected — rules start automatically after connecting`、已禁用状态；规则卡片点击打开 Edit/Delete/Close 动作弹层，删除需确认。
   - 设计律：复用 `StarveilButton`/`StarveilCard`/`SshSwitchRow`/`SshField`/`SshConfirmDialog`/`TerminalSubpageTopBar`/`ProvideTerminalTheme` 与既有 token；360dp 与 1.3 字号下无裁切（`screenshots/k2-forward-360dp.png`、`k2-forward-font13.png`）。
7. **文案与文档**：三套 `strings.xml` 各 +43 键（全仓 2207 条全部已翻译），帮助页更新端口转发说明；`CHANGELOG.md` 增 1.0.20 条目；`README.md` / `README.en.md` 版本与特性列表更新。
8. **Fire TV 真机验证中修复的问题**：
   - **端口占用不点名规则**：原实现 sshlib 吞异常返回 null，UI 只显示 `Forwarding failed`。新增 `classifyForwardStartFailure`/`isLocalPortOccupied` 后真机显示 `Port occupied: 127.0.0.1:18082 (L Local)`。
   - **切换任一规则导致全部规则重启并瞬时失败**：原 `reconcileForwarding` 先停全部再启全部；改为按指纹增量协调（`reconcileForwardingRuntime` + `ActiveForwarder(fingerprint)`），未变规则不重启；启动 null 时 `delay(120)` 重试一次。
   - **sshlib DynamicPortForwarder 断线访问 SOCKS 端口崩溃进程**：真机 logcat 显示 `FATAL EXCEPTION ... Channel registry is disconnected ← registerPendingForwarding ← DynamicPortForwarder.handleConnection`。改为自实现 `DynamicSocksForwarder`（基于公开 `forwardStream`），异常全部收敛；修复后断线时访问 1080 返回 `connection refused`/SOCKS5 错误，应用进程存活（pid 不变、logcat 无 FATAL），重连后 -D 恢复正常。
   - 开发中曾尝试 `Transport.read(8192)` 直接转发，因该 API 会阻塞直到填满 8192 字节导致小响应超时；最终改用 `forwardStream` + ktor 通道解决。

## 2. L-1 验收证据

测试服务器：本机 sshd（`192.0.2.218:2224`，账号 `svtest`，`AllowTcpForwarding yes`、`GatewayPorts no`），Fire TV `192.0.2.118` 安装 `.spike` 调试后缀包（1.0.20 / 10020）。主机 key 指纹与 UI 比对见 `logs/host-key-verify.txt`（`SHA256:LT9UxOs76wQ19LQN6rsvJvwyyMSzNXDMlHpZuM7q9ec`，截图 `screenshots/l0-host-key.png`）。

| 验收项 | 结果 | 证据 |
|---|---|---|
| 新表 `ssh_forward_rule` 升 DB version；新 `entity_type` 入同步升 `schema_ver`，content_hash 字段集钉死；旧版整包拒绝 | 通过 | schema `3.json` 入库；`SshMigrationTest` 覆盖 2→3 迁移；`SshSyncPayloadTest` 覆盖 schema 3 接受、4→`UPGRADE_REQUIRED`、2/1/0→`INVALID_FORMAT` 整包拒绝；`SshSyncForwardTest` 断言 `schema_ver:3`、8 字段哈希、`unexpected_local_field` 拒绝；`SshSyncMergeTest` 32 例；`SshSyncJumpTest` 断言 `schema_ver:3` |
| 规则按主机保存 | 通过 | `ssh_forward_rule.host_uuid` 索引 + `observeByHost`/`getByHost`；Fire TV 上 `sftptest` 主机保存 5 条规则（2 L / 2 R / 1 D）跨重启/重连保留（`screenshots/l1-rules-all.png`、`l2-reconnected.png`） |
| 会话内「转发」页（⋯ 菜单进入） | 通过 | 终端 ⋯ 菜单项 `Port forwarding` 进入 `ssh/forward/...` 页，标题 `Port forwarding · sftptest`（`screenshots/l1-local-rule.png` 等）；未连接时菜单项禁用 |
| 本地/动态默认只绑 127.0.0.1；绑局域网显式开关 + 警告 | 通过 | 新建规则弹层默认 Listen address `127.0.0.1`、Allow LAN access 关（`screenshots/l1-new-rule-default.png`）；开启后 Listen address 变 `0.0.0.0` 并显示警告 `Warning: other devices on the network can reach this forwarded port. Off keeps the default 127.0.0.1 binding.`（`screenshots/l1-lan-warning.png`）；Fire TV 监听表仅 `127.0.0.1:18081/18082/1080`（`logs/curlx-connectivity.txt`） |
| LAN 绑定受 F 段降级律：导入意图开而 effective 关、实际只绑 127.0.0.1 并在合并报告列明，本机手动确认才绑局域网 | 通过 | 单测证明：`SshStoreForwardTest`（导入后 effective 规则、本机确认翻 effective 不升版本）、`SshSyncForwardTest`（B 导入降级 + `SecurityPending` 报告 + `bind_lan_effective` 不上线）、`SshSyncMergeTest`；实现见 `ForwardRules.effectiveListenHost` / `SshStore.saveForwardRule` / `SshSyncService.applyForwardLocalRules`。口径：单设备真机验证，未做两台设备间同步端到端（见 §5） |
| 随会话启停（断开停、重连按开关恢复） | 通过 | 断开后转发页全部显示 `Session not connected — rules start automatically after connecting`（`screenshots/l2-disconnected.png`），Fire TV 访问 18081/1080 `connection refused`；恢复 sshd 后重连，规则自动恢复 `Forwarding · ...`（`screenshots/l2-reconnected.png`），L/D/R 均连通（`logs/disconnect-reconnect.txt`、`logs/curlx-connectivity.txt`） |
| 端口被占明示哪条 | 通过 | Fire TV 占用 `127.0.0.1:18082` 后规则显示 `Port occupied: 127.0.0.1:18082 (L Local)`（`screenshots/l2-port-occupied.png`）；单测/错误分类实现见 `SshConnectionManager.classifyForwardStartFailure` |
| 远程被拒（GatewayPorts 关）明示修法 | 通过 | sshd 改为 `AllowTcpForwarding local` 时两条 R 规则显示 `Remote forwarding rejected by server. Set GatewayPorts yes (or clientspecified) in sshd_config and restart sshd.`（`screenshots/l2-remote-denied.png`）；同时 L/D 保持 ACTIVE 可通 |
| 规则随同步 T1 不含凭据 | 通过 | `SshVersioning.forwardRuleFields` 仅 8 个非凭据字段；`forwardRuleWire` 无任何认证/密钥字段；`SshSyncForwardTest` 校验哈希字段集 |
| **[L-1] -L / -R / -D 各连通一次（curl 实测记录）** | 通过 | Fire TV `curlx`：`-L` `127.0.0.1:18081 → 127.0.0.1:18080` 返回 `HTTP 200 OK / L-TARGET-OK`；`-D` `127.0.0.1:1080 (SOCKS5)` 返回 `SOCKS5 HTTP 200 OK / L-TARGET-OK`；`-R` 主机 `127.0.0.1:18090 → Fire TV 127.0.0.1:18091` 返回 `HTTP 200 OK / R-TARGET-OK`（`logs/curlx-connectivity.txt`；规则列表 `screenshots/l1-rules-all.png`、单条规则 `l1-local-rule.png`、`l1-dynamic-rule.png`） |
| **[L-1] 局域网警告 / 默认 loopback / 导入局域网意图降级证明** | 通过 | 默认 loopback 与警告见 `screenshots/l1-new-rule-default.png`、`l1-lan-warning.png`；导入降级见 `SshStoreForwardTest` / `SshSyncForwardTest` / `SshSyncMergeTest` 单测与 §1 实现 |

## 3. L-2 验收证据

| 验收项 | 结果 | 证据 |
|---|---|---|
| 端口占用 | 通过 | 真机：占用 `127.0.0.1:18082` 后该规则报 `Port occupied: 127.0.0.1:18082 (L Local)`（`screenshots/l2-port-occupied.png`）；`sshd` 侧/其他规则不受影响（同屏 L 18081、R 18090 仍 Forwarding） |
| 远程被拒 | 通过 | 真机：`AllowTcpForwarding local` 时 R 规则报 `Remote forwarding rejected by server. Set GatewayPorts yes (or clientspecified) in sshd_config and restart sshd.`（`screenshots/l2-remote-denied.png`）；恢复 `AllowTcpForwarding yes` 后 R 规则恢复 |
| 会话断开 / 重连规则状态 | 通过 | 断开：所有规则 `Session not connected — rules start automatically after connecting`，18081/1080 connection refused，应用存活无 FATAL（`screenshots/l2-disconnected.png`、`logs/disconnect-reconnect.txt`）；重连：规则自动恢复 `Forwarding · ...`，-L/-D/-R 全部连通（`screenshots/l2-reconnected.png`、`logs/curlx-connectivity.txt`） |
| 断线访问 SOCKS 端口不崩溃（修复验证） | 通过 | 修复后连接断开时连续访问 `127.0.0.1:1080` 返回 `connection refused`/SOCKS5 错误，应用 pid 不变，logcat 无 `FATAL EXCEPTION` / `Channel registry is disconnected`；重连后 -D 返回 `SOCKS5 HTTP 200 OK / L-TARGET-OK`（`logs/disconnect-reconnect.txt`） |
| 规则 `0.0.0.0` 在 `GatewayPorts no` 下实际只绑 loopback | 通过（观测） | 规则 `R 0.0.0.0:18092 → 127.0.0.1:18091` 状态 ACTIVE，但主机 `ss -ltnp` 只监听 `127.0.0.1:18092` 与 `[::1]:18092`；主机 loopback 可通 `R-TARGET-OK`，主机局域网地址 `192.0.2.218:18092` `connection refused`（`logs/curlx-connectivity.txt`、`logs/sshd-config-and-session.log`） |
| 列表/弹层 360dp 截图 | 通过 | `wm size 1080x2400` + `wm density 480` 下转发列表与规则卡片完整无溢出（`screenshots/k2-forward-360dp.png`）；验证后 `wm size reset` / `wm density reset` 已恢复 |
| 列表 1.3 字号截图 | 通过 | `settings put system font_scale 1.3` 下标题/说明/卡片/状态无裁切（`screenshots/k2-forward-font13.png`）；验证后恢复 `1.0` |

## 4. 单测与静态检查

- `ForwardRulesTest`（3 例）：类型/地址校验、`effectiveListenHost` 降级、`isLanExposed`。
- `SshStoreForwardTest`（4 例）：保存/校验、loopback 强制、LAN 意图与 effective 本机确认、级联删除。
- `SshSyncForwardTest`（2 例）：`schema_ver:3` 与 8 字段哈希、B 导入降级与 `SecurityPending`、本机确认翻 effective 不升版本、`unexpected_local_field`、`schema_ver:2` 整包拒绝。
- `ForwardScreenTest`（7 例）：规则列表渲染（类型/目标/状态）、开关回调、新建对话框默认 loopback 与保存、端口/target 校验、降级确认、Add 打开弹层、动作弹层删除确认。
- `SshMigrationTest`（2 例）：含 2→3 迁移建表/索引。
- `SshSyncPayloadTest`（8 例）、`SshSyncMergeTest`（32 例）、`SshSyncJumpTest`（2 例）：schema 版本门禁与同步回归。
- 全量 `:feature:ssh:testDebugUnitTest`：554 tests，0 failures，0 errors，27 skipped（含 `SshFixtureIntegrationTest` 5 例因本次运行未启动 fixture sshd 而 skip，属既有条件跳过；L-2 真实设备行为由 Fire TV 实测覆盖）。
- 静态检查：`scripts/leak-scan.sh` → `leak-scan: clean`；`checkTranslations` → 12 modules / 2207 strings 全部已翻译；`uiTokenCheck` → 14 files with existing dp debt, all within baseline; no literal colours；`motionTokenCheck` → 120 files, all animations use Motion。
- 依赖说明：`feature:ssh` 显式声明 `io.ktor:ktor-io:3.5.1` 编译依赖（`gradle/libs.versions.toml` 新增 `ktor = "3.5.1"`）。该 artifact/版本原本已由 sshlib 0.4.0 在运行时传递引入并随 APK 分发（Apache-2.0），**未新增第三方库**，无 About/许可证新增条目。

## 5. 偏差与未宣称项

1. **`REMOTE_DENIED` 判定口径**：sshlib 0.4.0 的 `remotePortForward` 在服务器拒绝时返回 null 且不暴露原因，本段以「REMOTE 类型启动返回 null」判为远程被拒并给出 GatewayPorts 修法提示；未读取服务器具体拒绝原因。
2. **`GatewayPorts no` 下规则声明 `0.0.0.0` 的观测**：sshd 会静默把远程转发监听降级为 `127.0.0.1`/`::1`，客户端无法从协议响应区分；本段真机实测记录该现象（`logs/curlx-connectivity.txt`），规则状态显示 Forwarding，但局域网地址不可达。
3. **自实现 SOCKS5 范围**：`DynamicSocksForwarder` 仅支持 no-auth + CONNECT（IPv4/域名/IPv6），不支持 BIND/UDP ASSOCIATE；非 no-auth 客户端返回 `0xFF`，非 CONNECT 命令返回 `0x07`。底层使用 sshlib 公开 `forwardStream`（DataForwarder），未修改第三方库。
4. **导入 LAN 意图降级证明口径**：单设备 Fire TV 验证，未搭建第二台设备做双端同步端到端；导入降级/本机确认/SecurityPending 报告以 `SshStoreForwardTest`、`SshSyncForwardTest`、`SshSyncMergeTest` 单测为证。
5. **sshlib 0.4.0 连接稳定性**：Fire TV 上反复开关通道时偶发连接被重置（sshd 日志可见 `Read error ... Connection reset by peer` 或 `Unexpected SSH packet ... in the current protocol state`），应用会自动重连并按开关恢复规则（见 `logs/disconnect-reconnect.txt`）；该现象在 L 段之前的历史 sshd 日志中已存在，属 sshlib 0.4.0 限制，本段未修改/未宣称修复。
6. **截图与最终构建差异**：`l0-host-key`、`l1-*`、`l2-port-occupied`、`l2-remote-denied` 截图拍摄于 Fire TV 验证过程（同一 UI 代码）；随后仅将动态转发器替换为 `DynamicSocksForwarder`（不改 UI/状态/错误分类），最终构建重新验证了 L/D/R 连通、断开/重连与不崩溃（`l2-disconnected`、`l2-reconnected`、`k2-forward-*` 与日志为最终构建）。
7. **Fire TV 验证环境**：使用 `.spike` 调试后缀包（1.0.20 / 10020）验证，验后已卸载；验证期间临时禁用输入法（`FireTVIME`/`SogouIME`）以稳定 `input` 注入，验后已恢复并设回 `com.amazon.tv.ime/.FireTVIME`；`wm size`/`wm density`/`font_scale` 已恢复；正式包 `com.justnpcx.starveil` 保持 1.0.15 / 10015 未动；临时 sshd fixture、`curlx` 主机/设备端均已清理。
8. **脱敏口径**：真实局域网地址在日志/截图中统一替换为 TEST-NET `192.0.2.218`（主机）/ `192.0.2.118`（Fire TV）；测试账号口令不入证据；主机指纹为公钥指纹（公开信息）。
9. **H-2 残留 9 项与 16KB 页设备安装**：仍按 I 段证据口径保持「待真机/未执行」，本段未宣称通过。

## 6. 提交与 CI

- 分支：`feat/ssh-l`（基于 `d57cd6f7e2a4e425a8f5946aa640198e7e9f83f0`）。
- PR：`https://github.com/justnpcx/starveil/pull/202`（首行 `基线 SHA: d57cd6f7e2a4e425a8f5946aa640198e7e9f83f0`）。
- CI `build` + `unit`：PR #202 head `e4776352` 的 `Build` 工作流 completed / success（run 52476086631：Translations、Leak scan、Design tokens、Motion tokens、Assemble debug、Unit tests、CI watcher tests、Lint、Upload the arm64 debug APK 全部 success）。
- 合并与 tag/Release 待用户确认后执行。

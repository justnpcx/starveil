# I 段证据：指定节点（二期，复用 ssh-in 单定义 + auth_user 节点规则）

- 基线 SHA：`fb09b64035b20a366a9cb2a775e7bb5ca8301f85`（H 段 PR #198 合并后的 `origin/main`，tag `v1.0.16`）
- 分支：`feat/ssh-i`
- PR：`https://github.com/justnpcx/starveil/pull/199`（首行 `基线 SHA: fb09b64035b20a366a9cb2a775e7bb5ca8301f85`；CI build+unit 结果见 PR 检查）
- 版本：versionName 1.0.17 / versionCode 10017（基线 1.0.16 → patch+1；开工与发版前各核对远端无同名 tag）
- 日期：2026-12-29（UTC）
- flag 状态：沿用 `SSH_FEATURE_ENABLED = true`（H 段已翻开）；本段未新增用户可见入口或新 flag，指定节点控件在既有 SSH 编辑页内解禁
- 工作树：`/root/starveil-i`
- 证据目录：`docs/evidence/ssh/I/`（8 张 Fire TV 截图、4 份脱敏日志/配置/检查记录）

## 0. 二期开工声明、残留裁定与 schema 标注

### 0.1 二期触发裁定（§二期）

| 条件 | 结论 | 依据 |
|---|---|---|
| ①一期 H 已发版 | 满足 | `v1.0.16` tag 指向 `fb09b64035b20a366a9cb2a775e7bb5ca8301f85`，GitHub Release 已存在；`origin/main` = 该提交 |
| ②用户真机清单终判通过，或明示带残留进二期并记录残留 | 用户明示启动二期 I 段（`启动二期 I 段工作`），按「明示带残留进二期并记录残留」处理；**不宣称 H-2 通过** | 残留清单见 0.2 |
| ③用户明示开二期 | 满足 | 用户指令 `启动二期 I 段工作` |

### 0.2 H-2 残留清单（带入二期，均未宣称通过）

| # | H-2 项 | 状态 |
|---|---|---|
| 1 | 终端完整帧（中文组合 + 键栏 + 候选栏共存） | 待真机 |
| 2 | 三输入法红线格 | 待真机 |
| 3 | 后台/锁屏保活（含 1 小时） | 待真机 |
| 4 | KS 阻断预检与存量杀断 | 待真机 |
| 5 | 指纹变更红色页 | 待真机 |
| 6 | OSC 52 逐主机 | 待真机 |
| 7 | WebDAV 同步 | 待真机 |
| 8 | 密钥库生物识别 | 待真机 |
| 9 | Argon2 解锁耗时 | 待真机 |
| — | 16KB 页设备/模拟器安装运行 | 未执行（仅对齐检查；本机无 KVM/模拟器，Fire TV 页大小 4096） |
| — | Fire TV 建主机→终端会话 | H 段未完成；**I 段已在 Fire TV 实测完成建主机→终端连接**（见 I-1/I-2） |
| — | `Placeholders.kt` 死代码 | 保留未删（无路由入口，仅测试引用） |

### 0.3 I 段 schema 标注律（开工声明）

`route` / `node_name` / `node_server` / `node_port` 字段一期已在 `schema_ver=1` 字段集内：

- **不改表**：`ssh_host` 及全部 SSH 表结构不变，无 Migration；
- **不升 DB version**：独立库 `starveil-ssh.db` 仍为 version 1；
- **不升信封 `schema_ver`**：同步字段集与 `content_hash` 字段集不变，仍为 `schema_ver=1`；
- 无新依赖、无新权限、无新 About 归属项。

### 0.4 裁定记录

1. **auth_user 形态**：S0 已验证 `auth_user` 路由可用，本段按任务书首选项以 `auth_user` 形态实现，不新增 inbound；因此「reload 形态下 reload 期间现有会话与代理流量存活」不适用，本段无 reload 逻辑。
2. **节点按定义解析**：节点身份 = `type.name|server|port|name`（`Profile.nodeKey`）；`NodeRef.definitionId` 即该 key。`NodeResolver` 先按 endpoint（definitionServer + definitionPort）过滤，再要求 `name` 与 `definitionName` 同时精确匹配：唯一命中 → Available；0 命中 → Renamed；多命中 → Ambiguous；字段缺失 → MissingFields。删除/改名/歧义/不可用统一按 `UNAVAILABLE` 在连接前停住，绝不回退直连或分流。
3. **用户名只表意图**：`ssh-node-<定义哈希>`（`ssh-node-` + SHA-256(nodeKey) 前 16 字节 hex，共 41 字符）；所有节点用户与 `ssh-split` 共用内核会话随机口令，口令只存内存、随内核重启轮换、不落盘不入日志（证据配置已脱敏）。
4. **运行配置快照**：`SshInSession.rotate(nodeDefinitionIds)` 在代理启动重建配置时记录当时全部可用节点定义；`hasNodeInSnapshot` / `endpointForNode` 仅对快照内节点返回。代理运行中新加/改名节点不在快照 → 预检返回 `NEEDS_PROXY_RESTART`，弹层动作「重启代理并连接 / 取消」；不等到 SOCKS auth 失败才报原始错误（dial 层另有 `SocksAuthRejected` → `NODE_NEEDS_PROXY_RESTART` 兜底）。
5. **NodeB 显示名**：第二个 deep link 导入时 `%23NodeB` 未成为节点名称，节点名实际为 `server:port`（既有导入行为，非 I 段缺陷）；其 `ssh-node-` 哈希对应定义 `VLESS|server|port|<server:port>`，不影响本段结论。
6. **证据脱敏**：真实测试机/局域网地址在日志与配置中统一替换为 TEST-NET `192.0.2.218` / `192.0.2.118`；配置中随机口令替换为 `<redacted>`；截图中的 `server:port` 同步替换为 `192.0.2.218:port`；终端完整输出不入仓（仅截取顶栏副行）。主机名使用保留域 `ssh-target.test` / `ssh-target2.test`。

## 1. 实现摘要

### 1.1 内核侧（`core:kernel` / `core:model` / `feature:dashboard`）

- `core/model/SshContracts.kt`：`NodeRef` 增加 `groupId/groupName` 与 `definitionType/Server/Port/Name` 解析属性；`definitionId` 保持节点定义身份。
- `core/model/SshInSession.kt`：新增节点用户名派生 `nodeUsername(definitionId)`、运行快照 `rotate(nodeDefinitionIds)` / `snapshotNodeIds()` / `hasNodeInSnapshot` / `endpointForNode`；`clear()` 同时清快照。
- `core/kernel/config/ConfigBuilder.kt`：不新增 inbound；为全部可用节点（`usableSshNodeProfiles`）生成 `ssh-node-out-<index>` outbound/endpoint、ssh-in `users` 追加各节点用户（共用会话口令），并在 `route.rules` 的 `final` 之前生成 `auth_user:[<node user>], action:"route", outbound:"ssh-node-out-<index>"` 规则。
- `feature/dashboard/ConnectionController.kt`：代理启动/重启构建配置时收集 `configBuilder.usableSshNodeProfiles(allProfiles)` 并 `sshInSession.rotate(...)`，配置快照随内核会话固定；构建失败时 `clear()`。

### 1.2 连接层（`feature:ssh`）

- `connect/NodeResolver.kt`（新建）：按定义解析节点（Available/NotFound/Renamed/Ambiguous/MissingFields）。
- `connect/RoutePreflight.kt`：`BlockAction` 增 `RESTART_PROXY_AND_CONNECT` / `CHANGE_NODE` / `RETRY_LATER`；`BlockReason` 增 `NODE_UNAVAILABLE` / `NODE_NEEDS_PROXY_RESTART`；新增 `NodeRouteStatus`；NODE 分支矩阵见 §2。
- `connect/SshTransport.kt`：NODE 分支校验 endpoint 非空且 username 以 `ssh-node-` 开头（否则 `ProxyUnavailable`，绝不回退），使用 `Socks5hDialer.openSocket`（ATYP=0x03 域名，远端解析）。
- `session/SessionModels.kt`：`InteractionRequest.RouteBlocked` 增 `hostUuid`（供「换一个节点」导航到对应主机的编辑页）与 `nodeName` / `nodeServer`。
- `session/SshConnectionManager.kt`：预检前 `NodeResolver.resolve` + 快照比对得到 `nodeStatus`；`RouteBlocked` 携带节点信息；`RESTART_PROXY_AND_CONNECT` 调 `proxy.requestStartProxy()` 重建配置后 `continue` 重走预检；TOCTOU 复查节点仍唯一解析且在快照；NODE dial 用快照端点；dial 失败 `SocksAuthRejected` 兜底映射为 `NODE_NEEDS_PROXY_RESTART`。

### 1.3 UI 侧（`feature:ssh` / `app`）

- 编辑页 `HostEditScreen.kt`：路由三段解禁「指定节点」；选「指定节点」无节点时自动打开节点选择弹层；节点行（`ssh-edit-node-row`）显示当前节点 / 「选择节点」/「不可用」，不可用时红字提示；弹层按 `groupName ?: Ungrouped` 分组并显示 `组名 · 计数`，行内选中显示 Check tick，description 为 `server:port`，当前节点不可用时弹层顶部明示；校验 `route=node` 必须有完整节点字段；三语 strings 同步。
- 终端 `SshTerminalScreen.kt`：顶栏副行 `指定节点 · 节点名`（`routeLabel`）；预检节点不可用/需重启弹层（`SshInteractionDialogs.kt`）动作文案与按钮；`CHANGE_NODE` 动作触发 `onOpenEdit(hostUuid)` 导航到 `ssh/edit/{hostUuid}`（`StarveilNavHost.kt` 接线）。
- `app/.../RealSshContracts.kt`：`RealSshProxyContract.nodes()` 合并 `GroupRepository` 提供分组名；`SshViewModels.kt` `HostEditViewModel.nodes()` 暴露当前节点列表。
- 存量指定节点主机可连（一期连接前阻断解除，H-2/回验项「存量指定节点可连」在本段销账，见 I-1）。

## 2. KS 矩阵修订（指定节点列）

任务书要求：指定节点列更新为「代理运行中放行（KS 三模式皆然）、未起阻断」。以下为 `RoutePreflight.evaluate` 实际实现（含节点状态细分与 IPv6 zone 先行阻断）：

| 走法 | KS 模式 | 代理运行中 | 代理未运行 |
|---|---|---|---|
| 直连 | Off | 放行：本地解析，protect=true，bypass=true | 放行：本地解析，protect=false，bypass=false |
| 直连 | BlockWhenDisconnected | 放行：本地解析，protect=true，bypass=true | 阻断 `BLOCKED_NO_DIRECT`：启动代理并连接 / 改走分流 / 取消 |
| 直连 | AlwaysBlock | 阻断 `ALWAYS_BLOCK_NO_DIRECT`：改走分流 / 取消 | 阻断 `BLOCKED_NO_DIRECT`：启动代理并连接 / 改走分流 / 取消 |
| 跟随分流 | 三模式皆同 | 放行：远端解析（via proxy），protect=false，bypass=false | 阻断 `PROXY_NOT_RUNNING`：启动代理并连接 / 取消 |
| **指定节点（I 段更新）** | **Off / BlockWhenDisconnected / AlwaysBlock** | **节点 READY：放行，远端解析（via proxy），protect=false，bypass=false** | **阻断 `PROXY_NOT_RUNNING`：启动代理并连接 / 取消** |

指定节点在代理运行中的附加阻断（先于放行判定）：

| 条件 | 结果 | 动作 |
|---|---|---|
| 节点解析为 `NEEDS_PROXY_RESTART`（新加/改名后不在运行快照） | 阻断 `NODE_NEEDS_PROXY_RESTART` | 重启代理并连接 / 取消 |
| 节点解析为 `UNAVAILABLE` 或 `UNSPECIFIED`（删除/改名/歧义/字段缺失） | 阻断 `NODE_UNAVAILABLE` | 换一个节点 / 稍后再连 |
| 地址含 IPv6 zone（指定节点/分流） | 阻断 `IPV6_ZONE_VIA_PROXY` | 改走直连 / 取消 |

补充：NODE 预检 `Allowed` 后，dial 前 TOCTOU 复查 KS/代理/走法指纹，并再次解析节点且校验仍在快照；dial 阶段若仍发生 `SocksAuthRejected`，映射为 `NODE_NEEDS_PROXY_RESTART`（重启代理并连接 / 取消），不裸报原始错误。

## 3. 验收逐条对账

### [I-1] 指定节点出口 IP = 节点出口（服务端来源证明），远端解析无本地 DNS 泄漏，存量主机可连

| 项 | 结果 | 证据 |
|---|---|---|
| 指定节点出口 = 节点出口 | Fire TV 建主机 `itest`（`svtest@ssh-target.test:2222`，走法 Specific node · NodeA）连接成功；服务端 sshd 记录来源为节点出口 `192.0.2.218`（脱敏），非 Fire TV 地址 `192.0.2.118`；终端顶栏副行 `Connected · Specific node · NodeA · svtest@ssh-target.test` | `logs/sshd.sanitized.log`、`screenshots/i1-connected-nodea-topbar.png` |
| 远端解析无本地 DNS 泄漏 | Fire TV 本地 `ping ssh-target.test` = `unknown host`；sing-box 服务端日志显示 `inbound/vless[vless-a]: [0] inbound connection to ssh-target.test:2222` → `outbound/direct[direct]: outbound connection to ssh-target.test:2222`（域名以 socks5h ATYP=0x03 发到服务端解析） | `logs/singbox-server.sanitized.log`、`logs/i3-firetv-checks.txt` |
| 存量指定节点主机可连 | 一期阻断解除后，编辑页已有 `route=node` 的存量主机 `itest` 直接点按可连接（无需重建主机）；换到 NodeB 后同样经 `vless-b` inbound 连接成功 | `logs/singbox-server.sanitized.log`、`logs/sshd.sanitized.log`、`screenshots/i2-new-node-connected-nodec-topbar.png` |
| 节点专属 outbound 生效 | NodeA 走 `vless-a`（18443）、NodeB 走 `vless-b`（18444）；运行配置中 3 条 `auth_user` 规则分别指向 `ssh-node-out-0/1/2` | `logs/configuration.sanitized.json`、`logs/singbox-server.sanitized.log` |

### [I-2] 节点删除/改名/不可用三态连接前报错零回退（服务端无直连到达），换节点可连；代理运行中新加节点预检明示需重启代理、重启后可连（不裸报 auth 失败）

| 场景 | 结果 | 证据 |
|---|---|---|
| 代理运行中新加节点 | 代理运行中导入 NodeC，新建主机 `itestc` 指向 NodeC，点按连接 → 预检弹窗 `Cannot connect` / Route `Specific node · NodeC` / `A new node needs a proxy restart before it can be used.` / 动作 `Restart proxy and connect`、`Cancel`；此时未发起 SOCKS dial，未出现 socks auth 失败 | `screenshots/i2-new-node-restart-dialog.png` |
| 重启代理后可连 | 点 `Restart proxy and connect` → 重建内核配置（拉取配置出现 3 个 `ssh-node-<hash>` 用户与 3 条 `auth_user` 规则）→ 连接成功（经 NodeC，`ssh-target2.test:2222`）；首次连接有既有 shell-open-failed 重试现象（见偏差） | `logs/configuration.sanitized.json`、`screenshots/i2-new-node-connected-nodec-topbar.png` |
| 改名（不可用态 1） | NodeA 改名 NodeA2 后，存量主机 `itest`（仍指向 NodeA）点按 → 预检弹窗 Route `Specific node · NodeA`、原因 `Specific node is unavailable; this will not fall back to direct.`、动作 `Choose another node / Connect later`；sshd 与 sing-box 日志行数前后不变（零拨号、服务端零到达） | `logs/sshd.sanitized.log`、`logs/singbox-server.sanitized.log`、`screenshots/i2-delete-preflight-blocked.png`（同态） |
| 删除（不可用态 2） | 删除 NodeC 后，指向 NodeC 的主机 `itest` 点按 → 同样 `Specific node is unavailable; this will not fall back to direct.`，动作 `Choose another node / Connect later`；日志行数不变（零拨号、零到达） | `screenshots/i2-delete-preflight-blocked.png` |
| 歧义/不可用（不可用态 3） | 同名多节点定义或字段缺失 → `NodeResolver` 返回 `Ambiguous`/`MissingFields` → `UNAVAILABLE` 阻断（单测覆盖） | `NodeResolverTest`、`RoutePreflightTest`、`SshConnectionManagerTest` |
| 换节点可连 | 预检弹窗点 `Choose another node` → 打开该主机 Edit host（节点行 `Unavailable` + 红字说明）；选点弹层显示 `Current node is unavailable...`、分组计数 `Ungrouped · 3`、选中 tick（测试覆盖）→ 选 NodeC 保存 → `Reconnect conditions changed`（Before `Specific node · NodeA` / Now `Specific node · NodeC`）→ Reconnect 后连接成功；改选 NodeB 后同样经 vless-b 连接成功 | `screenshots/i2-change-node-opens-edit.png`、`i2-picker-unavailable-groups.png`、`i2-rename-unavailable-edit.png`、`i2-reconnect-node-changed.png`、`logs/singbox-server.sanitized.log` |
| 重连节点变化零拨号 | 路由/节点变化进入 `Reconnect conditions changed` 暂停确认，确认前不拨号（B 同律） | `screenshots/i2-reconnect-node-changed.png`、`SshConnectionManagerTest` |

### [I-3] ssh-in 仍单 inbound、凭据拒绝无凭据连接、代理停端口消失；reload 形态时现有会话存活实测

| 项 | 结果 | 证据 |
|---|---|---|
| 单 inbound | 拉取运行配置 `inbounds` 仅 `tun-in`、`doctor-in`(2081)、`ssh-in`(127.0.0.1:2082)；无新增 inbound | `logs/configuration.sanitized.json` |
| 节点用户与规则 | `ssh-in.users` = `ssh-split` + 3 个 `ssh-node-<hash>`（共用同一会话随机口令，证据已脱敏）；`route.rules` 3 条 `auth_user` → `ssh-node-out-0/1/2`，`final: proxy` | `logs/configuration.sanitized.json` |
| 无凭据拒绝 | Fire TV 上向 127.0.0.1:2082 发无认证 SOCKS5 握手 → 返回 `05 ff`（无可接受方法） | `logs/i3-firetv-checks.txt` |
| 错误凭据拒绝 | 发错误用户名/口令 → 返回 `05 02 01 01`（认证失败） | `logs/i3-firetv-checks.txt` |
| 代理停端口消失 | 代理运行中 `/proc/net/tcp` 有 `0100007F:0822` LISTEN；Home 停止代理后无 `0822` LISTEN，`nc` 报 `Connection refused`，`files/libbox` 仅剩 `configuration.json`（`command.sock` 消失） | `logs/i3-firetv-checks.txt` |
| reload 形态会话存活 | 不适用：本段采用 auth_user 形态，未使用 reload（见 0.4 裁定 1） | 声明 |

## 4. 测试、构建与静态检查

| 项 | 结果 | 命令/证据 |
|---|---|---|
| `:core:model` 单测 | 129 tests / 0 failed / 0 skipped（含新增 `SshNodeSessionTest`：nodeKey 解析、`ssh-node-<hash>` 派生、快照 rotate/clear/endpointForNode） | `./gradlew :core:model:testDebugUnitTest --no-daemon --max-workers=1 ...` |
| `:core:kernel` 单测 | 209 tests / 0 failed / 2 skipped（含 `ConfigBuilderSshInTest`：单 inbound、节点用户、auth_user 规则、final=proxy、快照） | 同上（`:core:kernel:testDebugUnitTest`） |
| `:feature:dashboard` 单测 | 162 tests / 0 failed / 0 skipped（含 `connect emits ssh-in node users and auth_user rules for all profiles and fixes snapshot`） | 同上（`:feature:dashboard:testDebugUnitTest`） |
| `:feature:ssh` 单测 | 493 tests / 0 failed / 27 skipped（含新增 `NodeResolverTest`、`RoutePreflightTest` 指定节点矩阵、`Socks5hTest` 节点 socks5h、`SshConnectionManagerTest` 三态/新节点重启/TOCTOU/dial 兜底、`HostEditScreenTest` 选点弹层分组计数/tick/不可用态） | 同上（`:feature:ssh:testDebugUnitTest`） |
| `:app:compileDebugKotlin` | BUILD SUCCESSFUL | 同上 |
| 静态检查 | `checkTranslations: 12 modules, 2082 strings, all translated`；`uiTokenCheck: 14 files with existing dp debt, all within baseline; no literal colours`；`motionTokenCheck: 108 files, all animations use Motion`；`scripts/leak-scan.sh` → `leak-scan: clean` | Gradle 任务输出、`scripts/leak-scan.sh` |
| 依赖/About 复核 | 无新增依赖（`gradle/libs.versions.toml`、`feature/ssh/build.gradle.kts` 未改），无新增许可证归属项 | `git diff --stat` |
| Fire TV 验证包 | `com.justnpcx.starveil.spike`（debug + 临时 `applicationIdSuffix = ".spike"`）验后已卸载；正式包 `com.justnpcx.starveil` 保留；验证期间临时禁用的 FireTVIME / SogouIME 已恢复启用 | `adb shell pm list packages`、`adb shell ime list -s` |

### 4.1 发版核对（版本 / CHANGELOG / README / About / 体积 / 16KB）

| 项 | 结果 |
|---|---|
| versionName / versionCode | `app/build.gradle.kts` `appVersionName = "1.0.17"` → versionCode 10017；`aapt dump badging` 实测 `versionCode='10017' versionName='1.0.17'` |
| CHANGELOG | 新增 `## [1.0.17] — 2026-12-29`：SSH 指定节点走法（选点弹层/预检/单 inbound auth_user 规则/不回退直连） |
| README 中英同步 | 两文件版本行 1.0.17；SSH 终端 / SSH terminal 各新增「指定节点 / Specific node」1 条；未改截图资产 |
| About 归属复核 | 无新增依赖，`about_licences_body` 既有 sshlib 等归属覆盖，无需改动 |
| 远端 tag 核对 | 开工与发版前核对 `git ls-remote --tags origin`：无 `v1.0.17`（`v1.0.16` 为当前最新） |
| 三 ABI 体积（压缩增量） | arm64-v8a 40,031,412 B（较 H 1.0.16 +23,400 B；较 S0 基线 38,959,104 B 累计 +1,072,308 B = +1.023 MiB）；armeabi-v7a 39,997,834 B（较 H +23,300 B；较 S0 累计 +1,072,452 B）；x86_64 41,560,349 B（较 H +23,312 B；较 S0 累计 +1,072,312 B）；均 ≤4 MiB/ABI | `app/build/outputs/apk/release/*.apk` 与 H/S0 证据数字 |
| 三 ABI 体积（未压缩增量） | arm64-v8a 95,543,819 B（较 H +23,361 B；较 S0 94,471,543 B 累计 +1,072,276 B）；armeabi-v7a 88,959,483 B（较 H +23,361 B；较 S0 87,887,203 B 累计 +1,072,280 B）；x86_64 99,130,395 B（较 H +23,361 B；较 S0 98,058,111 B 累计 +1,072,284 B） | zip entry file_size 求和 |
| 16KB 对齐 | 3 个 release APK `zipalign -c -P 16 -v 4`（build-tools 35.0.0）均 exit 0；ELF `PT_LOAD` 对齐 arm64-v8a/x86_64 全部 0x4000（16KB），armeabi-v7a `libbox.so` 0x1000（32 位不受 16KB 页约束） | zipalign / readelf 输出 |
| 16KB 页安装运行 | 未执行（同 H 段偏差：本机无 `/dev/kvm` 与模拟器，Fire TV 页大小 4096） |

## 5. 偏差与声明

1. **reload 不适用**：S0 已验证 `auth_user` 可用，本段采用 `auth_user` 形态（未使用 reload），因此 I-3 中「reload 形态时现有会话存活实测」不适用，不宣称执行过 reload。
2. **既有 shell-open-failed 重试现象**：首次连接或重启代理/改节点后的首次连接偶发先报 `Connection timed out or port unreachable` 或 `Connection failed: shell-open-failed`（sshd 日志 `Unexpected SSH packet SSH_MSG_GLOBAL_REQUEST in the current protocol state`），点 Retry 即成功。该行为在本次测试中多次出现，属既有 sshlib shell-open/probe 行为，非 I 段引入，已如实记录；未在本次改动中修复。
3. **NodeB 显示名**：第二个 deep link 导入的 `%23NodeB` 未成为节点名称，节点名显示为 `server:port`；I 段按定义解析仍正常工作（其定义哈希与运行配置中的 `ssh-node-` 用户一致），属既有导入行为。
4. **本地 E2E 测试与 2222 fixture**：本地临时起 sshd 2222 fixture 时，既有 `SshConnectionManagerE2ETest` 的 `key auth with authorized fixture key...` 因测试只替换 `privateCiphertext` 未更新 `publicKey` 而失败（服务端收到的是生成钥指纹）；停掉本地 fixture 后 E2E 按 `assumeTrue` 跳过，与 CI 环境一致，`feature:ssh` 493 tests / 0 failed / 27 skipped。该失败非 I 段改动引入。
5. **截图与日志脱敏**：Fire TV 截图为 1920×1080（设备 override），非 360×800dp 截图矩阵；节点选择弹层的分组计数/选中 tick 由 Robolectric `HostEditScreenTest` 断言覆盖，Fire TV 截图覆盖不可用明示与分组计数。所有真机截图与日志中的测试机地址、口令已脱敏（TEST-NET / `<redacted>`），终端完整输出不入仓。三语 strings 与 360dp 布局矩阵由既有 Robolectric 测试回归。
6. **H-2 残留**：9 项真机清单与 16KB 页安装运行仍为残留，未在本段宣称通过；本段新增 Fire TV 实测「建主机→终端连接」及指定节点全链路。
7. **README 截图资产**：未修改 `docs/screenshots/`、`docs/readme-screenshots/`；测试运行改写的 `docs/evidence/ssh/A/screenshots` PNG 已按惯例 `git checkout -- docs/` 还原，仅提交 `docs/evidence/ssh/I/` 新增证据。
8. **未启动 J–M**：本段仅交付 I 段，未提前实现 J–M。

## 6. 提交与 CI（合并前更新）

- 分支：`feat/ssh-i`，提交见 PR。
- PR：`https://github.com/justnpcx/starveil/pull/199`（首行 `基线 SHA: fb09b64035b20a366a9cb2a775e7bb5ca8301f85`；CI build+unit 结果见 PR 检查）。
- CI `build` + `unit`：PR #199 head `80011ca7` 的 `Build` 工作流 completed / success（含 checkTranslations、leak-scan、uiTokenCheck、motionTokenCheck、assembleDebug、testDebugUnitTest --rerun-tasks、ci-watch 测试、lintDebug）。
- 合并/tag/Release/清分支：等用户确认后执行（tag 钉 bump merge commit `v1.0.17`，Release 三 ABI + `SHA256SUMS`）。

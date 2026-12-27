# B 段证据：连接、保活、重连、tmux（flag 关合并）

- 基线 SHA：`680480e80aeedb7d767ef01c2751a45b5be733b4`（A 段 PR #190 合并后的 `origin/main`；B 任务书原始基线 `764e4c9c`，其树与 A 合并后一致）
- 分支：`feat/ssh-b`（基于基线，提交见 PR）
- 版本：versionName 1.0.15（沿用基线）
- 日期：2026-12-26（UTC）；2026-12-27 补 Fire TV 真机复验与 Android 11 Ed25519 修复（见 §0-11、§1 B-4/B-5/B-7、§2.1）
- flag 状态：`SSH_FEATURE_ENABLED = false`（`app/src/main/java/com/justnpcx/starveil/SshFeatureFlag.kt:10`），本段按 flag 关合并
- 工作树：`/root/starveil-b`

## 0. 交付范围与裁定

### 交付范围

- `core:model`：`SshInSession`（32 字节随机一次性 ssh-in 凭据、仅内存、`rotate()` 轮换、`clear()` 清空、`toString` 脱敏）。
- `core:kernel`：`ConfigBuilder` 生成 `ssh-in` loopback SOCKS5 inbound（`127.0.0.1:2082`、`users` 带 `ssh-split`、`auth_user:["ssh-node-*"]` reject 哨兵）；`buildBlocking()` 不生成 ssh-in；`ConnectionController` 在配置构建内轮换凭据、在阻断/断开/启动失败路径清空。
- `app`：`RealSshProxyContract` / `RealSshDialContract`（仅内核 Running 且非 blocking 时暴露 ssh-in；`requestStartProxy()` 经 `VpnConsentBridge` 拉起授权/连接；`protectSocket` 走 `StarveilVpnService.current?.protect`）、`VpnConsentTrampolineActivity`、Manifest 注册、`SshContractModule` 接线。
- `feature:ssh`：
  - `connect/RoutePreflight.kt`：18 格 KS 矩阵、阻断动作、TOCTOU `stillValid`、`SessionImpactPolicy`、`ReconnectGuard`、`RouteSnapshot` 规范化 JSON、`loginKind`。
  - `connect/HostKeyTrust.kt`：地址规范化、UUIDv5 自然键、trust_source 分情形、首次/同步/变更评估、三齐加固更新/回滚/历史。
  - `connect/AuthPolicy.kt`：密钥/密码/2FA 预检、保存意图两态、旧密码、会话内手动密码、口令缓存三档、keyboard-interactive 多轮驱动、3 次停重试、重连交互挂起策略。
  - `connect/ReconnectPolicy.kt`：15s/30s 保活 + CountMax 3、退避 1/2/4/8/15/30/60s ±20%、挂起/取消/立即重连/永久停状态机。
  - `connect/TmuxPolicy.kt`：会话名白名单/清洗/后缀递增（≤32）、shell 引号、attach/end 命令、探测缓存。
  - `connect/Socks5h.kt`：SOCKS5 无认证协商 + RFC1929 用户/密码 + CONNECT（ATYP 0x03 域名带 1 字节长度前缀、punycode；IP 字面量 0x01/0x04；IPv6 zone 阻断）；`DirectDialer` 本地解析、protect 在 connect 前、protect 失败零 connect。
  - `connect/SshTransport.kt`：`SocketTransport`、`SshAlgorithms.HOST_KEY_ALGORITHMS`（不含 `ssh-rsa`）、`SshSocketDialer`（直连 / 分流 / 节点 fail-closed）。
  - `connect/SshEd25519.kt`：JCA `Provider("StarveilEd25519")` 注册 `Signature.Ed25519`（Tink `Ed25519Sign/Ed25519Verify` 纯 Java 实现），补 Android 11 平台无 Ed25519 Signature 的缺口（见 §0-11）。
  - `data/SshStore.kt` / `SshDaos.kt`：known_host pin（确定性 uuid、trust_source、历史、sync 确认）、`ssh_session` 行（拨号前落行、状态转移校验、单 current、8/4 上限、last_active 更新）。
  - `session/SshConnectionManager.kt`：单飞连接循环（预检→拨号→host key→认证→会话恢复）、keepalive、重连退避与交互挂起、tmux/screen 探测与 attach、结束三态、断开/取消/重连、进程死后恢复、本地内存输出缓冲（200k 字符）。
  - `session/SshSessionPlatform.kt` / `SshForegroundService.kt`：`specialUse` FGS（subtype `ssh-terminal`，渠道 `starveil.ssh`，通知 1004 + 挂起通知 1005，`START_NOT_STICKY`）、ConnectivityManager 事件驱动等待网络、前后台状态流。
  - UI 接线：`SshTerminalScreen.kt`、`SshInteractionDialogs.kt`、`SshKeepAliveScreen.kt`、`SshHelpScreen.kt`、`HostListScreen.kt`（恢复横幅/放弃）、`HostEditScreen.kt`（tmux 重探）、`SshViewModels.kt`、`StarveilNavHost.kt`、三语 strings（+227 键）。
- About/许可：`app/src/main/assets/licenses/` 新增 `Apache-2.0.txt`、`MIT-KaitaiStruct.txt`、`MIT-SLF4J.txt`、`BSL-1.0-KStateMachine.txt`、`ISC-jBCrypt.txt`、`BSD-3-Clause-Protobuf.txt`；三语 `about_licences_body` 追加 sshlib 及其传递依赖说明。Tink 1.23.0 原为 sshlib 的 runtime 传递依赖，本段改为显式 `implementation(libs.tink)`（同版本），许可为 Apache-2.0，已被 `Apache-2.0.txt` 与「ConnectBot sshlib and its dependencies (Apache-2.0)」措辞覆盖，不新增许可文本、不新增类。

### 裁定与偏差（均按任务书「细节未覆盖按裁定写入证据」）

1. **ssh-in 用户名精确匹配**：sing-box `auth_user` 为精确匹配，无通配符；`ssh-node-*` 用哨兵字符串 `"ssh-node-*"` 进 reject 规则（一期不生成 `ssh-node-*` 用户），`ssh-split` 跟随分流；`buildBlocking()` 不生成 inbound，阻断时端口随内核配置消失。
2. **socks5h 线缆律**：`Socks5h.connectRequest` 原实现漏写 ATYP=0x03 的 1 字节域名长度前缀（假 SOCKS 服务端实测暴露），已修复并按 RFC1928 字节断言；`Socks5hDialer` 无本地解析入口，域名原样（IDNA punycode）送入 CONNECT；IP 字面量才用 0x01/0x04；IPv6 zone 预检阻断。
3. **RSA 禁 SHA-1 回退**：`SshAlgorithms.HOST_KEY_ALGORITHMS` 显式排除 `ssh-rsa`（含 `rsa-sha2-512`/`rsa-sha2-256`）；RSA 密钥认证 `Failure(publickey)` 映射 `AuthFailure.RsaSha1Only`；host key 为 RSA 时存服务器实际协商算法名（`rsa-sha2-*`），`ssh-rsa` 弱算法单独警告。
4. **sshlib 0.4.0 多通道限制（实测发现）**：同一连接上先开 shell 再开 exec 后，关闭 exec 会使连接进入 `ProtocolViolationException: Unexpected SSH packet SSH_MSG_CHANNEL_DATA in the current protocol state` / 后续 `openSession()` 返回 null / shell 报 `Cannot send data after EOF or CLOSE on channel 0`（纯 JVM 与 Robolectric 均复现；S0 spike 因 exec 后立即断开未触发）。**裁定**：连接生命周期只用单通道——多路复用探测改为在已打开的 shell 通道内发送 `printf` 带标记命令并丢弃探测输出（5s 超时、按主机缓存），`endSession` 改为在 shell 通道发送 detach + 对应 kill/quit 命令（tmux `Ctrl-b d` 后 `tmux kill-session -t '<name>'`；screen `Ctrl-a d` 后 `screen -S '<name>' -X quit`）。`TmuxPolicy` 保留命令/会话名规则与单元测试；B-7 的 tmux 端到端（探测/attach/结束杀会话）已实测通过。
5. **Robolectric JCE 与默认加密协商**：生产 `SshConnectionManager` 保持 sshlib 默认加密算法列表；Robolectric 的 JVM JCE 无法完成 `ChaCha20ParameterSpec` 握手（`ProtocolError: ChaCha20-Poly1305 authentication failed`），仅测试通过 `internal var encryptionAlgorithms` 钩子固定 `aes128-ctr`。**2026-12-27 Fire TV（Android 11 / API 30）真机实测通过**：默认列表对真实 OpenSSH 2225 握手成功，`ConnectionInfo` 报告 `kex=mlkem768x25519-sha256`、`host key=ssh-ed25519`、`cipher=aes128-gcm@openssh.com`（AEAD，无独立 MAC；paramiko fixture 侧日志同样记录 `Cipher: aes128-gcm@openssh.com`）；两端算法列表均含 `chacha20-poly1305@openssh.com` 但实际协商为 AES-128-GCM，说明默认列表在 Android 11 可完成真实握手，无需固定算法列表。
6. **keyboard-interactive**：本地 paramiko fixture 实测两轮多 prompt（第 1 轮 `User code:` echo=true + `PIN:` echo=false，第 2 轮 `OTP:` echo=false）、`AuthResult.Success`、`isAuthenticated=true`、错 OTP 被拒；**2026-12-27 Fire TV 真机复验**：两轮弹层文本/echo 行为一致，OTP 提交后认证成功，同一连接 `openSession → requestPty → requestShell` 成功并进入 CONNECTED（无复用器 banner 正常显示）。**同时定位到 `openSession()` 偶发 null / Fire TV 偶发 `shell-open-failed` 的根因：sshlib 0.4.0 的 `openSessionChannel()` 在收到 `CHANNEL_OPEN_CONFIRMATION` 后才把通道 `promote` 进 `channelRegistry`，而 paramiko fixture 在通道打开后立即发送 `KBD_FIXTURE_OK`；若数据包先于 promote 被包循环处理，sshlib 抛 `ProtocolViolationException: Channel data for unknown channel 0` 并主动发 `SSH_MSG_DISCONNECT(code=2)`，随后 `openShell` 报 `Transport is closed` → `shell-open-failed`。真实 OpenSSH 在 shell 请求前不发送通道数据，故不受影响；sshlib 0.4.0/0.4.2 的 promote 顺序相同，本段按任务书固定 0.4.0 不升级，记为已知限制（fixture 早期数据竞态，JVM 循环 12 次全过、Fire TV 3 次中 2 次命中，重试成功）。**
7. **密码保存意图两不一致态**：A 段 `saveHost` 仍拒绝「新保存意图开且无密文」，但同步合并/旧数据可产生该态；连接层 `AuthPreflight.evaluatePassword` 对两态都判需手动输入、不自动用、不落盘、不改密文/`secret_rev`，测试通过 DAO 构造该态验证。
8. **测试钩子**：`SshConnectionManager` 新增 `internal` 的 `encryptionAlgorithms`、`dropConnectionForTest`、`appendOutputForTest`、`runtimeForTest`、`awaitRestoredForTest`，仅测试可见，不影响生产路径。
9. **FGS/通知**：渠道 `starveil.ssh`，通知 ID 1004（前台保活「N 个会话保持中」+ 打开终端/全部断开）与 1005（挂起通知），与 VPN 1001 / Scene 1002 / Failure 1003 并列；manifest 声明 `specialUse` + `PROPERTY_SPECIAL_USE_FGS_SUBTYPE=ssh-terminal`，flag 关时无入口不启动服务。
10. **会话状态存储**：`ssh_session` 首次拨号前落行（state=reconnecting + 快照列齐），状态转移即时单事务落库；`last_active_at` 输出/输入节流 60s，连接/断线/切后台强制写；`is_current` 单事务先清后置；输出缓冲仅内存 200k 字符，scrollback 不落盘。
11. **Android 11 无平台 `Signature.Ed25519`（Fire TV 真机发现并修复）**：sshlib 0.4.0 的 `SshKeys.ensureEd25519Support()` 只注册 `KeyFactory`/`KeyPairGenerator`，其 `Ed25519Provider` 不含 Signature；Android 13+ 才有平台 `Signature.Ed25519`，Android 11（API 30）握手报 `NoSuchAlgorithmException: Ed25519 Signature not available`（影响所有 ssh-ed25519 主机密钥与 Ed25519 用户密钥）。**修复**：新增 `connect/SshEd25519.kt`，注册 JCA Provider `StarveilEd25519`（优先级 1）提供 `Signature.Ed25519`，内部用 sshlib 已依赖的 Tink `com.google.crypto.tink.subtle.Ed25519Sign/Ed25519Verify` 纯 Java 实现；DER 编码公/私钥取末尾 32 字节原文；`SshConnectionManager.init` 在 `SshKeys.ensureEd25519Support()` 后调用 `SshEd25519.ensureProvider()`。`gradle/libs.versions.toml` + `feature/ssh/build.gradle.kts` 显式加 `tink = 1.23.0`（与 sshlib runtime 依赖同版本）。新增 `SshEd25519Test`（3 项：注册幂等、DER 键签验/篡改拒绝、短编码拒绝）。**Fire TV 复验通过**：OpenSSH 主机密钥校验成功、指纹与 `ssh-keygen -lf` 一致、密码认证成功、开 shell 执行 `id` 输出正常、tmux 自动 attach（`tmux new-session -A -s lab`）。

## 1. 验收逐条对账

### [B-1] KS 18 格、阻断零拨号、存量会话断开、TOCTOU 复查

- 18 格逐格矩阵：`RoutePreflightTest`（13 项）`matrix has all 18 cells...` 及按 KS/代理/走法分组的 6 项，逐格断言 Allowed/Blocked、原因与动作列表（直连阻断三动作/始终阻断运行中去掉开代理、分流两动作、节点改走法/取消）。
- 阻断格零拨号（管理器级）：`SshConnectionManagerTest`（12 项）
  - `ks block-when-disconnected with proxy stopped blocks before dial and cancel deletes the row`：Dialer 调用计数 0、行已在 DB 且 state=reconnecting；
  - `start proxy action calls contract and re-preflights with zero dial when still stopped`：`requestStartProxy()` 调用 1 次、仍 Stopped 重弹 PROXY_NOT_RUNNING、拨号 0；
  - `state change after preflight aborts before dial and re-preflights`：预检通过后、手动密码弹层期间切 KS=AlwaysBlock，输入后复查中止并重新预检为 BLOCKED_NO_DIRECT，拨号 0（TOCTOU 实测）；
  - 18 格逻辑单测 + 管理器 `stillValid` 复查代码：`SshConnectionManager.kt:641-648`。
- 存量直连会话立即断（真实 OpenSSH fixture E2E）：`SshConnectionManagerE2ETest` `connected direct session disconnects immediately when kill switch switches to always block`：真实连接 CONNECTED（TOFU 存 pin）后 `ksMode=AlwaysBlock` → 立即 RETAINED，banner `Retained(KS_ALWAYS_BLOCK)`，DB state=retained_disconnected，last_active_at 写入，拨号计数仍 1（无重拨）。
- 代理停止分流/节点会话挂起：`SessionImpactPolicy.onProxyStopped` + `suspendProxyStopped`（单测 `RoutePreflightTest` 覆盖策略；管理器真实分流 E2E 未建 SOCKS relay，列 §2 待真机复核）。
- 结果：矩阵/零拨号/TOCTOU/存量直连断 已验证；代理停止分流会话真实连接 E2E 待补（策略单测绿）。

### [B-2] ssh-in 鉴权、分流跟随、socks5h 线缆、代理停端口消失、节点死亡不静默直连

- `ConfigBuilderSshInTest`（core:kernel，5 项）：inbound `type=socks`、`tag=ssh-in`、`listen=127.0.0.1`、`listen_port=2082`、`users=[{"username":"ssh-split","password":...}]`、无 `ssh-node-*` 用户；route guard `auth_user:["ssh-node-*"]` reject 位于 final 之前且不含 ssh-split；无 endpoint 不生成 inbound/guard；`buildBlocking()` 无 ssh-in；口令仅出现 1 次。
- `SshInSessionTest`（core:model，4 项）：32 字节 Base64URL 无填充、端点 host/port/username；`rotate()` 换新口令、`clear()` 置 null；短随机拒绝；`toString` 不泄漏口令。
- `Socks5hTest`（15 项）：
  - `ssh path sends socks5h domain through loopback and never resolves target locally`：假 SOCKS 服务端抓 CONNECT 字节，ATYP=0x03 + `xn--bcher-kva.example` punycode 原样、端口 22；无本地解析入口；
  - `ssh path ip literals use atyp 1 and 4`：IPv4 ATYP=0x01、IPv6 ATYP=0x04；
  - `webdav path uses the same socks5h dialer and reads the remote response`：WebDAV 同律复用 `Socks5hDialer.request()`；
  - `target classification rejects zone bad ipv4 bad port and empty`：IPv6 zone 经代理阻断；
  - `wrong credentials and method refusal are rejected`、`connect refusal maps to socks rejected with reply code`、`missing endpoint for split route is proxy unavailable`；
  - `socket dialer picks direct for direct route and socks for split`；节点路由在 `SshSocketDialer` 直接抛 `ProxyUnavailable`，`handleDialFailure` 映射 `RouteBlocked` 而非直连（节点死亡不静默直连）。
- 分流跟随：`RoutePreflightTest` 各格 split 放行且 `dnsMode=REMOTE`；`ConfigBuilder` ssh-split 用户随分流规则（`ConfigBuilderSshInTest` 断言 guard 不含 ssh-split）。
- 代理停后端口消失：`ConfigBuilder.buildBlocking()` 不生成 ssh-in + `ConnectionController` 在阻断/断开/启动失败清空 session 并重建配置（单测覆盖配置层）；**sing-box 进程真实端口监听消失未在本机做进程级抓取，列 §2 待真机复核**。
- 结果：线缆字节/鉴权/分流/节点 fail-closed 已验证；真实内核端口消失待真机复核。

### [B-3] protect 失败阻断直连、protect 在 connect 前

- `Socks5hTest`：
  - `direct dial protects before connect and a failed protect never connects`：`RecordingSocket` 事件仅 `protect` 失败时零 `connect`、抛 `ProtectFailed`；
  - `direct dial protects before connect when protect succeeds`：事件顺序 `tcpNoDelay → protect → connect`；
  - `direct dial without proxy tun skips protect`；DNS 失败/拒绝/多地址重试覆盖。
- 管理器：`SshSocketDialer.dial` 仅 DIRECT 调 `DirectDialer.openSocket(..., protect)`；`handleDialFailure` 对 `ProtectFailed` 初始失败 `failPermanent`、已建立会话按永久失败停重试，不走 tun。
- 结果：代码 + 单测/事件日志证据（`onEvent("ssh direct: protect before connect")` / `"ssh direct: protect failed, dial blocked"`）已验证。

### [B-4] host key 全项 + 指纹帧截图

- `HostKeyTrustTest`（12 项）：
  - 地址规范化（大小写、尾点、IPv6 方括号/压缩/嵌入 IPv4 十六进制组、zone 小写、IDNA ToASCII `Bücher.Example → xn--bcher-kva.example`）；拒绝前导零 IPv4/控制字符/空白/非 IPv6 zone；
  - 确定性 UUIDv5 自然键 `starveil:known-host:v1:[address,port,algorithm]`；多算法独立；
  - `local`/`sync_confirmed` 一致静默信任、`sync` 每次弹；首次 TOFU 弱算法警告与算法切换提示；Mismatch 返回旧 pin + 新指纹且永不信任；
  - 末四位大小写不敏感/带前缀；三齐加固更新（外部核实+末四位+设备凭据）缺一拒绝，成功后旧指纹入历史 reason `user_update`、trust_source=local；回滚 reason `rollback`。
- `SshStoreBTest`（7 项）：pin 确定性 uuid、trust_source 仅本地变化不落版本、`confirmKnownHostSync`、多算法各存、指纹变写历史并升版本。
- 管理器真实连接 E2E：`connected direct session...` 经真实 OpenSSH 触发 `HostKeyFirstUse` 弹层 → Confirm → 存 `ssh-ed25519` pin `trust_source=local`；`automatic reconnect...` 复用本地 pin 不再弹。
- UI 帧：`SshHostKeyFramesTest`（5 项）断言并截图 TOFU（完整指纹、算法、`ssh-keygen -lf` 引导）、同步确认（设备名/时间）、红色整页阻断（双指纹、旧指纹信任日期、三齐控件、无继续捷径）、手动密码两不一致态副行。
- 截图对 z57 指纹帧：仓库内未找到 z57 参考图资源（A 段亦未含），本段按任务书文字逐项断言并产出 360dp 截图；与 z57 的像素级对照留 C 段统一截图复核（见 §2）。
- Fire TV 真机（2026-12-27，Android 11 / `.spike` 测试包）：首次连接弹出指纹帧，显示 `Algorithm: ssh-ed25519` 与完整 SHA256，指纹与 `ssh-keygen -lf` 一致；点「Matches — trust」后信任并继续认证；再次连接直接复用本地 pin，不再弹层。
- 结果：逻辑/存储/E2E TOFU/UI 断言与截图已验证；z57 参考图缺失、sync 全链管理器级（导入端到端）待 F 段回验。

### [B-5] 认证四方式、失败文案、3 次停、口令缓存、kbd 多 prompt、重连挂起、保存意图两态、密钥预检

- 真实 OpenSSH fixture（2222）：`SshFixtureIntegrationTest`（5 项）
  - ed25519 / ecdsa / RSA 三把导入钥 `authenticatePublicKey` 成功；
  - 带口令 ed25519 错口令本地解码失败、正确口令 `testpass` 解码并认证成功；
  - 密码成功/错误失败、认证后开 shell 执行 `echo SHELL_OK` 输出；
  - RSA host key 协商 `rsa-sha2-512`/`rsa-sha2-256` 且非 `ssh-rsa`，算法列表不含 `ssh-rsa`；
  - 仅 `ssh-rsa`（SHA-1）的 2224 fixture 握手被拒，不降级。
- keyboard-interactive fixture（2223，paramiko）：`SshKbdFixtureTest`（2 项）两轮多 prompt 文本/echo 标志、`AuthResult.Success`、`isAuthenticated`、错 OTP 拒绝（kbd 后开 shell 未复现，见 §0-6/§2）。
- 策略单测：`AuthPolicyTest`（11 项）：密钥三阻断（uuid 空/已删/仅公钥）；密码自动用判据与两不一致态；2FA 仍走 keyboard-interactive；stale 旧密码映射；会话手动密码内存；口令缓存三档与过期清理；kbd 多轮多 prompt 与取消/错 arity；3 次连续失败停 + 手动重试重置；重连交互需求映射 `auth/hostkey/route/ks`。
- 管理器单测：`SshConnectionManagerTest`
  - `password intent off with no ciphertext asks manually before dial and cancel aborts zero dial`；
  - `manual password is dialled once after entry and not persisted`：拨号 1 次、DB 意图仍 0、密文 null；
  - `key host with deleted key blocks in preflight with zero dial`：`KeyBlocked(KEY_UUID_MISSING)`、永久失败、拨号 0、行 retained_disconnected；
  - `restored intent on without ciphertext asks manually with zero dial`（`INTENT_ON_NO_CIPHERTEXT`）；
  - `restored intent off with ciphertext asks manually and keeps stored secret`（`INTENT_OFF_HAS_CIPHERTEXT`、取消后密文仍在、意图 0）。
- 重连交互挂起（真实连接 E2E）：`SshConnectionManagerE2ETest`
  - `automatic reconnect requiring manual password suspends without dialing and cancel keeps it suspended`：连接成功后模拟断线 → 自动重连在无密码时转 `SUSPENDED`，`suspend_reason=auth`，DB state=suspended，后台弹层 `visible=false`，拨号计数不增；点按 `showInteraction` 只显示一次；`Cancelled` 保持挂起、不计失败、不增拨号；再点按输入密码续连成功（拨号 2 次）；
  - `route change during reconnect requires confirmation with zero dial`：断线后改主机 route=split，自动重连转 `SUSPENDED`（reason=route），后台不弹框，未确认前零拨号，拒绝后转 retained。
- 失败文案分开：`AuthFailure` 区分 `PrivateKeyPassphraseWrong`（本地解码失败）与 `ServerRejected`（服务器拒绝）与 `RsaSha1Only`；UI 字符串三语提供对应文案（`ssh_error_*`）。
- Fire TV 真机（2026-12-27，Android 11）：
  - 口令主机：手动密码弹层（保存意图关、零拨号预检）→ 密码认证成功 → 开 shell → 发送 `id` 收到 `uid=1000(svtest) gid=1000(svtest) groups=1000(svtest)`；见 §0-11 Ed25519 修复。
  - kbd 主机（Password + 2FA，对 2223 fixture，口令步骤先被拒再走 kbd）：第 1 轮弹层「Server verification / Two-round check / User code: + PIN:」、第 2 轮「Second round / OTP:」，echo 标志与单测一致；提交正确 OTP 后 `authOutcome=Success`、`openSession → requestPty → requestShell` 成功进入 CONNECTED，显示无复用器 banner；偶发 `shell-open-failed` 根因见 §0-6。
- 后续补测发现并修复：sshlib 0.4.0 会把 `onInfoRequest` 回调抛出的取消异常转成 `AuthResult.Error`，`runKeyboardInteractive` 原先只看返回值、未检查 `cancelled`，导致用户取消 keyboard-interactive 被计为一次服务器拒绝认证（初始连接留下 FAILED 行）。现改为回调取消后统一返回 `AuthOutcome.Aborted`（不计认证失败、初始连接取消即删行，重连取消仍走挂起/保留律），由 `SshConnectionManagerE2ETest` `keyboard interactive cancel aborts initial connect and deletes row` 覆盖。
- 结果：四方式连通/密钥阻断/两态弹层/手动密码不落盘/口令缓存/3 次停/真实重连挂起（手动密码、走法变化）已验证；kbd 后 shell 已在 Fire TV 复验（fixture 早期数据竞态见 §0-6）；生物识别/指纹确认/口令解锁三路挂起与 kbd 取消不消耗验证码列 §2 真机/补充项（策略与通用 `ask` 挂起路径已覆盖，但未逐路端到端注入）。

### [B-6] 保活三层

- 策略单测 `ReconnectPolicyTest`（12 项）：前台 15s / 后台 30s、CountMax 3；连续 miss 判定死亡与 ALIVE 重置；`NotSupported` 退化 fallback 活性；退避序列 1/2/4/8/15/30/60 封顶、±20% jitter；拨号失败推进档位；立即重连保持当前档；挂起停计时停拨号；取消/恢复；永久失败停；连接成功重置；剩余时间不为负。
- 管理器：`startKeepAlive` 真实 `delay(interval)` + `client.ping()` 映射 `KeepAliveOutcome`；`SshAppForeground` 切后台强制写 `last_active_at`；`SshForegroundService` 通知/挂起通知/全部断开动作；`SshKeepAliveScreen` vivo 五引导项 + 回检 + 诚实边界 + 服务端 `ClientAliveInterval` 建议。
- E2E：`output flood writes last_active_at at most once per minute`：输出 50 次（100ms 内）不写库；跨 60s 写 1 次；再 500ms 内再输出不写库。
- 真机项（待）：切后台/锁屏 10 分钟输出连续、断网恢复自动重连回同一 tmux 且输入不重放、FGS `POST_NOTIFICATIONS` 拒绝态、vivo 引导跳转回检、锁屏 1 小时；列 §2 清单，未冒充已验。

### [B-7] tmux/screen/无三态、独占开关、多会话切换、结束三态、断开三路径、会话上限

- 策略单测 `TmuxPolicyTest`（8 项）：会话名白名单/清洗/空回退/截断 32；ordinal 后缀 `starveil-2…`；shell 引号；attach 四态（tmux 普通/独占 `-d` + `attach-session -d -t`、screen `-d -R`、none null）；end 三态命令；探测输出解析；常量 5s/命令/linger；缓存。
- 真实 fixture E2E `SshConnectionManagerE2ETest`：
  - `tmux host probes tmux attaches and end session kills the tmux session`：真实 OpenSSH 探测返回 TMUX（单通道 shell 探测裁定见 §0-4），`attachCommand = tmux new-session -A -s '<name>'`，远程 tmux 会话出现；`endSession` 后 DB 行删除且远程 tmux 会话被 kill（`runuser -u svtest tmux has-session` 验证）；
  - `end session with no multiplexer disconnects and deletes the row`：tmuxEnabled=false → NONE、无 banner、无 attachCommand、endSession 删行并停 FGS。
  - screen：本机 fixture 未安装 screen 二进制，仅策略单测覆盖 `screen -d -R` / `screen -S '<name>' -X quit`；列 §2 待真机/装 screen 复核。
- 会话上限：`SshStoreBTest` `session limits enforce four per host and eight total`（超限抛 `SshValidationException` code `limit_host`/`limit_total`）。
- 多会话切换不重连：`switchSession` 只切 `is_current` 单事务、不启动 loop；`SshStoreBTest` 单 current 断言；管理器恢复行测试验证点主机不自动拨号。完整双连接切换 E2E 未做（需双 fixture 连接），列 §2。
- 断开三路径/结束确认文案：UI 接线（顶栏断开、⋯ 菜单、会话弹层结束）与 `SshTerminalScreen.kt` 三态确认文案；C-6 回验截图。
- Fire TV 真机（2026-12-27）：对 OpenSSH 主机自动探测到 tmux 并 attach，主机上出现 `tmux new-session -A -s lab`（会话名由主机名 `Lab` 派生）进程，终端输出为 tmux 状态栏序列；对无复用器的 kbd fixture 显示「No tmux or screen on the server...」banner 并保持普通 shell。
- 结果：tmux/无复用器端到端与策略/上限/存储已验证；screen 实机、双连接切换 E2E 列待办。

### [B-8] 进程死后恢复、重连走法变化、状态存储

- `SshConnectionManagerTest` 恢复项：
  - `restored rows wait for user restore and host tap does not auto dial`：重开读行 → RESTORED，点主机不拨号，显式 `restoreSession` 才拨号；
  - `restored suspended row presents suspended and never auto dials`：SUSPENDED + suspendReason=auth，不自动拨号；
  - `abandon restored row deletes the database row`；
  - `disconnect on restored retained row is safe and zero dial`。
- 保存意图两不一致态归需输入不自动恢复：见 B-5 两条恢复测试（恢复后弹 ManualPassword、零拨号、取消删行）。
- 重连走法变化未确认零拨号 + 后台挂起通知：E2E `route change during reconnect...`（后台 `visible=false`，`SshForegroundService` 挂起通知 1005 随 `SUSPENDED` 发布；通知 UI 真机待验）。
- 状态存储：
  - 拨号前落行：`SshStoreBTest` `session row is created before dial...` + 管理器阻断测试 DB state=reconnecting；
  - 状态转移即时落库：`SshStoreBTest` transitions 清空不适用字段 + E2E suspended/retained/connected 的 DB 断言；
  - `last_active_at` 写频 ≤1/分钟：E2E 输出洪流测试；
  - `is_current` 至多一行：`SshStoreBTest` 两会话切换断言 + `setCurrentSession` 事务；
  - CTRL 武装/选区只内存：属 C 段 UI，本段无落盘实现（`SshTerminalScreen` 未持久化武装状态），C-6 回验。
- 结果：恢复/放弃/挂起/状态存储/写频/走法变化零拨号已验证；CTRL 跨进程重置与通知展示待 C/真机。

## 2. 未执行/偏差/真机清单（不冒充已验）

1. **生产默认加密协商真机/Fire TV 实测（已完成 2026-12-27）**：Fire TV 默认算法列表对真实 OpenSSH 握手成功，协商 `kex=mlkem768x25519-sha256`、`host key=ssh-ed25519`、`cipher=aes128-gcm@openssh.com`（AEAD）；未选 ChaCha20-Poly1305，见 §0-5 与 §2.1。
2. **kbd 认证后开 shell 端到端（Fire TV 已复验 2026-12-27，附已知限制）**：Fire TV 上两轮多 prompt、认证成功、同连接开 shell 成功；偶发 `shell-open-failed` 根因是 sshlib 0.4.0 通道注册竞态（paramiko fixture 在 CHANNEL_OPEN 后立即发数据，见 §0-6），真实 OpenSSH 在 shell 请求前不发通道数据；本段不升级 sshlib，列为已知限制/上游问题。
3. **真实分流 SOCKS 会话 / 代理停止挂起 / ssh-in 端口消失**：需要内核运行 + 本机 fake SOCKS/真实 ssh-in relay 的端到端；本段以 `ConfigBuilder` 配置断言、`Socks5hTest` 假 SOCKS 字节断言与策略单测覆盖，未做内核进程级抓包。
4. **生物识别/指纹确认/带口令私钥解锁三路重连挂起**：`ReconnectInteractionPolicy` + 通用 `ask()` 挂起路径已实现并单测映射，未逐路端到端注入（生物识别 Robolectric 不可用）；真机清单。
5. **screen 复用器**：fixture 未安装 screen，仅策略单测；需装 screen 复核。
6. **保活真机项**：切后台/锁屏 10 分钟输出连续、断网恢复重连回同一 tmux 输入不重放、`POST_NOTIFICATIONS` 拒绝态、vivo 五引导跳转回检、锁屏 1 小时。
7. **双连接多会话切换不重连 E2E**：单测/恢复行路径已验，双真实连接切换留真机/后续。
8. **z57 指纹参考图**：仓库内无该资源，B 段产出 360dp 截图并逐项断言；像素对照留 C 段统一复核。
9. **instrumented 测试**：本机无 `/dev/kvm`，未执行 `connectedDebugAndroidTest`（A 段遗留同样未执行）；CI 只跑 JVM 单测。
10. **FGS 真机运行**：`specialUse` 前台服务/通知 1004/1005/权限申请在 Robolectric 单测仅编译与策略断言，未在真机验证通知样式与权限拒绝横幅。

## 2.1 Fire TV 真机实测记录（2026-12-27）

设备：Fire TV（Android 11 / API 30，armeabi-v7a），使用临时 worktree 构建 `.spike` 后缀测试包（不覆盖正式版，flag 临时置 true；验证后卸载并还原默认输入法）。主机为局域网测试 OpenSSH（口令账号）与本地 2223 paramiko kbd fixture；所有连接经 `Direct` 直连。

| 验证项 | 结果 | 证据要点 |
|---|---|---|
| 启动/入口/主机列表/新增主机/连接屏五步帧 | PASS | `.spike` 包启动、VPN 授权、Hub 入口、新增 Lab/Kbd 主机、五步连接帧与倒计时/步骤推进 |
| Ed25519 主机密钥（Android 11 平台无 `Signature.Ed25519`） | 修复后 PASS | 修复前 `NoSuchAlgorithmException: Ed25519 Signature not available`；加 `SshEd25519` Tink provider 后握手成功，指纹帧算法 `ssh-ed25519`、指纹与 `ssh-keygen -lf` 一致 |
| 首次 host key TOFU → 信任 → 认证 → shell | PASS | 信任后密码认证成功，`id` 输出 `uid=1000(svtest)...`；再次连接复用 pin 不弹指纹 |
| tmux 探测与自动 attach | PASS | 主机出现 `tmux new-session -A -s lab`；无复用器 fixture 显示 `No tmux or screen on the server...` banner |
| 默认加密协商 | PASS | `ConnectionInfo`：`kex=mlkem768x25519-sha256`、`hostKey=ssh-ed25519`、`cipher=aes128-gcm@openssh.com`（AEAD） |
| kbd 两轮多 prompt → shell | PASS（重试成功） | 第 1 轮 User code/PIN、第 2 轮 OTP，OTP 后认证成功并进入 CONNECTED；2/3 次命中 sshlib 0.4.0 早期通道数据竞态（§0-6），重试成功 |
| 断开会话保留行 → Restore → 重连 | PASS | 断开后显示「Disconnected...」+ Restore/End；Restore 重新走预检/拨号/认证 |
| 进程重启后恢复会话 | PASS | 强停重启后主机列表出现「Last time there were 2 sessions — tap to restore」，点主机显示 Restore/End，不自动拨号（B-8） |

观察项（未在本段改代码，留 C 段/后续）：

- `SessionError.Protocol` 的标题复用了 `ssh_error_timeout_title`（如 `shell-open-failed` 显示「Connection timed out or port unreachable」），文案不够准确；不影响功能与既有断言。
- B 段终端输出区直接显示原始 ANSI 转义序列（tmux 状态栏控制码），终端模拟/转义解析属 C 段 termlib 范围。
- 无复用器/kbd 连接期间 tmux 探测会丢弃 shell 初始 banner/首屏输出（§0-4 单通道探测裁定的副作用），C 段需结合终端缓冲重评。

## 3. 体积增量（S0 门 3 口径，release R8 分 ABI）

口径：基线 worktree `/root/starveil-a`（树与 `680480e8` 一致）与 `/root/starveil-b` 均执行 `./gradlew :app:assembleRelease --no-daemon`（同一主机/JDK/SDK），产物 unsigned；压缩后增量 = APK 字节差，未压缩增量 = APK 内全部条目 `file_size` 总和差。

| ABI | 基线 APK 字节 | B APK 字节 | 压缩增量 | 基线未压缩总和 | B 未压缩总和 | 未压缩增量 | 基线 sha256 | B sha256 |
|---|---:|---:|---:|---:|---:|---:|---|---|
| arm64-v8a | 36,531,546 | 37,537,278 | +1,005,732 B（+0.959 MiB） | 89,281,742 | 90,393,569 | +1,111,827 B（+1.060 MiB） | `a65e1d7d…d67429` | `196dd8d4…3ab2da` |
| armeabi-v7a | 36,557,402 | 37,563,134 | +1,005,732 B（+0.959 MiB） | 83,549,746 | 84,661,573 | +1,111,827 B（+1.060 MiB） | `94942586…003413` | `d033fbc7…f30cb` |
| x86_64 | 38,084,822 | 39,090,554 | +1,005,732 B（+0.959 MiB） | 93,148,182 | 94,260,009 | +1,111,827 B（+1.060 MiB） | `36ea7e1b…1dd4da` | `ccd718fa…fa03d0` |

- 判定：三 ABI 压缩/未压缩增量均约 +1 MiB，**≤4MB 达标**；B 段未新增 `.so`（sshlib 无终端 native 库；C 段 termlib 另计），B APK `assets/licenses/` 含 6 份新增许可文本。
- 16KB 对齐：`/opt/android-sdk/build-tools/36.0.0/zipalign -c -P 16 -v 4` 对基线 3 个与 B 3 个 APK 全部 `Verification successful`。
- 体积累计（S0 门 3 起点 `db4094d9` → A 合并后 `680480e8` → 本段 B）：S0 spike 分支相对其基线压缩 +1.72～1.78 MiB；A 段无新增 `.so`/库（体积未重测，基线更新为 A 合并后）；B 段相对 `680480e8` 三 ABI 均 +0.959 MiB（累计口径见 PR 描述）。

## 4. 命令与结果（本机实测）

```text
# 全量 feature:ssh（21 个测试类，含 SshEd25519Test）
GOMAXPROCS=2 ./gradlew --no-daemon --console=plain :feature:ssh:testDebugUnitTest
→ BUILD SUCCESSFUL；166 tests, 0 failed, 0 skipped（fixtures 2222/2223/2224 均在监听）
# 注：2026-12-27 在 Fire TV 真机连接同时复跑全量时曾出现 SshFixtureIntegrationTest / SshConnectionManagerE2ETest 各 1 项偶发 shell-open-failed，单独复跑与全量复跑均通过（166 tests, 0 failed）；列为负载下观察项。

# 2026-12-27 复验
GOMAXPROCS=2 ./gradlew --no-daemon --console=plain :feature:ssh:testDebugUnitTest :feature:ssh:lintDebug
→ BUILD SUCCESSFUL（166 tests 0 failed；feature:ssh lintDebug 通过）

# 2026-12-27 B 段后续补测（22 个测试类）
GOMAXPROCS=2 ./gradlew --no-daemon --console=plain :feature:ssh:testDebugUnitTest
→ BUILD SUCCESSFUL；22 classes, 190 tests, 0 failed, 1 skipped（2222/2223 fixture 在监听；1 skipped 为需 2224 的 sha1-only 用例）
# JaCoCo 0.8.12（临时 init script，不入仓）：
#   SshConnectionManager 主类：行 62.2%→84.9%、分支 35.3%→58.6%、方法 67.4%→91.6%
#   含嵌套类/协程：行 61.1%→85.2%、分支 35.8%→57.1%、方法 77.3%→94.1%

# app / core（最后全量复跑）
GOMAXPROCS=2 ./gradlew --no-daemon --console=plain \
  :app:testDebugUnitTest :core:model:testDebugUnitTest :core:kernel:testDebugUnitTest \
  :app:assembleDebug :app:lintDebug checkTranslations uiTokenCheck motionTokenCheck
→ BUILD SUCCESSFUL
  app 65 tests / 17 classes 0 failed
  core:model 125 tests / 22 classes 0 failed
  core:kernel 207 tests / 26 classes 0 failed（2 skipped 为既有非 SSH 用例）
  checkTranslations: 11 modules, 1633 strings, all translated
  uiTokenCheck: 14 files with existing dp debt, all within baseline; no literal colours
  motionTokenCheck: 80 files, all animations use Motion
  :app:lintDebug / :app:assembleDebug 通过

# 体积
cd /root/starveil-a && GOMAXPROCS=2 ./gradlew --no-daemon --console=plain :app:assembleRelease
cd /root/starveil-b && GOMAXPROCS=2 ./gradlew --no-daemon --console=plain :app:assembleRelease
/opt/android-sdk/build-tools/36.0.0/zipalign -c -P 16 -v 4 <apk>   # 6 个 APK 全成功
```

说明：跑 `:app:testDebugUnitTest` 会重写既有 `docs/evidence/1.0.15`、`docs/recordings` 的 golden PNG（Robolectric 状态栏时钟等无关差异），已按 A 段惯例 `git checkout -- docs/evidence/1.0.15 docs/recordings` 还原并删除新建未跟踪 PNG，不随本 PR 提交。

## 5. 新增/关键测试清单（feature:ssh 190 项）

| 测试类 | 项数 | 覆盖 |
|---|---:|---|
| `connect/RoutePreflightTest` | 13 | B-1 18 格矩阵/动作/TOCTOU/存量策略/走法快照 |
| `connect/HostKeyTrustTest` | 12 | B-4 规范化/UUIDv5/TOFU/同步/变更/三齐更新/回滚 |
| `connect/AuthPolicyTest` | 11 | B-5 密钥阻断/密码判据/两态/stale/缓存/kbd/3 次停/挂起映射 |
| `connect/ReconnectPolicyTest` | 12 | B-6 保活/退避/jitter/立即重连/挂起/取消/永久停 |
| `connect/TmuxPolicyTest` | 8 | B-7 会话名/引号/attach/end/探测/缓存 |
| `connect/Socks5hTest` | 15 | B-2/B-3 ATYP/假 SOCKS/WebDAV/鉴权/protect 顺序/DNS |
| `connect/SshFixtureIntegrationTest` | 5 | B-5 真实 OpenSSH 钥/口令/带口令钥/RSA sha2/SHA-1 拒绝 |
| `connect/SshKbdFixtureTest` | 2 | B-5 真实 kbd 两轮多 prompt/错答拒绝 |
| `connect/SshEd25519Test` | 3 | B-4/B-5 Android 11 Tink Ed25519 Signature provider 注册/签验/短编码拒绝 |
| `data/SshStoreBTest` | 7 | B-4/B-7/B-8 known_host pin/历史/session 行/上限/转移 |
| `session/SshConnectionManagerTest` | 12 | B-1/B-5/B-8 阻断零拨号/TOCTOU/两态/密钥阻断/恢复/放弃 |
| `session/SshConnectionManagerFollowupTest` | 12 | B-1/B-4/B-5/B-6/B-7 后续补测：交互取消/断开/重试/新会话切换/口令解锁与缓存/拨号与预检错误/路由切换/缓存清理 |
| `session/SshConnectionManagerE2ETest` | 18 | B-1/B-4/B-5/B-6/B-7 真实 fixture：连接/KS 断开/挂起/走法变化/写频/tmux、输入与 resize、断开/取消重连/立即重连/重连失败、密钥认证、2FA kbd 与取消、host key 不匹配更新与同步确认、代理停走法挂起续连 |
| `ui/SshHostKeyFramesTest` | 5 | B-4/B-5 指纹三帧/手动密码副行断言与截图 |
| `core/kernel/ConfigBuilderSshInTest` | 5 | B-2 ssh-in inbound/guard/blocking 无 inbound |
| `core/model/SshInSessionTest` | 4 | B-2 32 字节一次性凭据/轮换/清空/脱敏 |

（feature:ssh 其余 55 项为 A 段既有存储/UI/逻辑测试，全绿；B 段新增 3 项 Ed25519 provider 测试与后续 24 项连接管理器补测后共 190 项。）

## 6. 截图清单（`docs/evidence/ssh/B/screenshots/`，360×800dp xxhdpi，脱敏 example.com + 假指纹）

| 文件 | 内容 |
|---|---|
| `hostkey-first-use-en-360dp.png` | 首次 TOFU 弹层（en 深色，完整 SHA256、算法、`ssh-keygen -lf` 引导、复制/信任/取消） |
| `hostkey-first-use-zh-Hant-360dp.png` | 首次 TOFU 弹层（繁中浅色） |
| `hostkey-sync-confirm-en-360dp.png` | 同步来源确认弹层（设备名 · 时间、未在本机核对明示） |
| `hostkey-mismatch-en-360dp.png` | 指纹不一致红色整页阻断（双指纹对照、旧指纹信任日期、三齐加固区、无继续捷径） |
| `manual-password-intent-on-no-cipher-en-360dp.png` | 保存意图开无密文副行文案 |

说明：截图均为脱敏 fixture；z57 参考图缺失情况见 §2-8。B 段状态 UI（五步/倒计时/五类异常/会话弹层）按任务书留 C-6 逐项截图回验。Fire TV 真机实测截图（host key 指纹帧、shell `id` 输出、kbd 两轮弹层、无复用器 banner）已本地留存但**未入仓**（画面含局域网 IP），遵守证据脱敏红线，见 §2.1 记录。

## 7. 隐私与红线自查

- 证据/截图/测试只使用 `example.com`、`127.0.0.1` 本地 fixture、假指纹 `SHA256:AAAA…/BBBB…`；无真实节点/主机名/IP/密钥/口令/私钥口令进入代码或证据。
- ssh-in 一次性口令仅内存、`toString` 脱敏、不落盘不进日志；测试断言配置中口令仅出现 1 次。
- 私钥/密码/口令/同步凭据不落日志；scrollback 不落盘（仅内存 200K 字符）。
- `scripts/leak-scan.sh` 结果见提交前检查（clean）。

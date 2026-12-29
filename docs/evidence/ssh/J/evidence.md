# J 段证据：跳板链（ProxyJump，二期）

- 基线 SHA：`159c1f92044834913f92a90af59791b7e8ade65e`（I 段 PR #199 合并后的 `origin/main`，tag `v1.0.17`）
- 分支：`feat/ssh-j`
- PR：`https://github.com/justnpcx/starveil/pull/200`（首行 `基线 SHA: 159c1f92044834913f92a90af59791b7e8ade65e`；CI build+unit 结果见 PR 检查）
- 版本：versionName 1.0.18 / versionCode 10018（基线 1.0.17 → patch+1；开工与发版前核对远端无同名 tag）
- 日期：2026-12-29（UTC）
- flag 状态：沿用 `SSH_FEATURE_ENABLED = true`（H 段已翻开）；本段未新增用户可见入口或新 flag，跳板选择与显示在既有 SSH 主机编辑页 / 终端页内
- 工作树：`/root/starveil-j`
- 证据目录：`docs/evidence/ssh/J/`（8 张 Fire TV 截图、4 份脱敏日志/检查记录）

## 0. 本段 schema 标注律声明（开工登记）

| 项 | 本段决定 | 说明 |
|---|---|---|
| 数据库版本 | **1 → 2**（bump） | `SshHostEntity` 新增 `jump_chain_json TEXT`（`jump_host_uuid` 已在 phase 1 预留，存第一跳；其余跳 JSON 存本列）；`MIGRATION_1_2` 执行 `ALTER TABLE ssh_host ADD COLUMN jump_chain_json TEXT`；导出 schema `feature/ssh/schemas/com.justnpcx.starveil.feature.ssh.data.SshDatabase/2.json`。迁移前自动备份 `starveil-ssh.db.v1.bak`（含 `-wal`/`-shm`），备份或迁移失败进入 `SshDatabaseGate.migrationFailed` 并回退内存库，`SyncScreen` 显示迁移失败页（含备份路径）。`SshDatabaseGate.SUPPORTED_VERSION = 2`，降级仍走既有升级提示页。 |
| 信封 `schema_ver` | **1 → 2**（bump） | `WirePayload.SCHEMA_VERSION = 2`；主机 `content_hash` 固定字段集加入 `jump_chain_json`；校验 `bad_jump_chain`（无第一跳却带链、非 UUID 数组、空数组、超长等按记录拒绝）；旧版本设备解码 schema 2 信封按既有协议拒绝整个信封（`UPGRADE_REQUIRED` / `INVALID_FORMAT`，见 `SshSyncPayloadTest`）。 |
| `head.json` 的 `schema_ver` | **保持 1**（不 bump） | G 段任务书逐字固定 `head.json` 字段集与 `schema_ver:1` 协议；本段 J 任务书只要求同步信封（`schema_ver`）随新字段 bump。信封解码已能拒绝不兼容版本，故 head 仍为 1，避免破坏 G 段已发布协议的逐字约束。此决定在此登记。 |

## 1. 设计要点与改动范围

1. **跳板链校验（`connect/JumpChain.kt`）**：`MAX_JUMPS = 3`；链 = `[jump_host_uuid] + decodeExtra(jump_chain_json)`；保存/选择时校验 `too_long`（>3 跳）、`self`（自跳）、`cycle`（成环，含间接环路）、`duplicate`、`missing`（引用不存在）、`invalid`（JSON 形状/UUID 非法）；连接前 `resolve(host, allHosts)` 再次解析，阻塞时零拨号直接报错。
2. **逐跳 direct-tcpip 拼装（`SshConnectionManager.kt`）**：连接循环 `hopsToConnect = jumpHops + host`；第一跳按设备走法（Direct / Split / Specific node）走既有 fail-closed 预检、TOCTOU 复查与拨号；后续跳（含终点）通过上一跳 `SshClient.openDirectTcpipTransport(address, port)` 建立通道，走设备路由的规则只作用于第一跳；每跳独立 `ManagerHostKeyVerifier`（按跳板 endpoint 记录指纹）与认证（密码/密钥/Kbd/2FA 预检与弹层）；所有逐跳交互请求携带 `hopIndex/hopName`，弹层显示 `Hop N · 名称` 徽标。
3. **失败定位不换路**：任一跳失败包成 `SessionError.HopFailure(hopIndex, hopName, step, cause)`；UI 显示 `Hop N (名称) failed` 与 `Hop N · 名称 · failed at: <步骤>`；跳板被删引用报 `SessionError.JumpBlocked(MISSING, ...)`，拨号前阻断，展示 `Jump host unavailable` + 已删除提示 + `Edit host` 按钮跳转主机编辑。预检/拨号/主机密钥/认证失败均不自动切换走法（除既有 RouteBlocked 用户确认的换路动作外）。
4. **顶栏副行**：`SessionUi.jumpHostNames` 非空时顶栏与会话头显示 `Connected/Disconnected · Via jumpA → jumpB · <走法> · user@host`。
5. **编辑器 UI（`HostEditScreen.kt`）**：新增「经跳板」卡片（跳数计数、已选跳列表按顺序 `Hop N · 名称` + Remove、脚注、错误文本）；选择弹层列出其他主机（地址/用户/端口），可多选成链并实时显示 `Hop N · 名称` 与勾选，非法选择（自跳/环/重复/超 3 跳/缺失）即时提示且不修改表单；保存时再次校验，store 层 `SshValidationException("jump", code)` 兜底。
6. **同步 T1（`SshVersioning.kt` / `SshSyncPayload.kt`）**：跳板配置（`jump_host_uuid` + `jump_chain_json`）随主机记录同步；内容哈希覆盖 `jump_chain_json`，篡改链导致 `content_hash_mismatch`；非法链按记录拒绝 `bad_jump_chain`，不拖垮整批合并；无新增凭据/密钥同步面（跳板认证复用各自主机既有凭据规则）。
7. **Fire TV 真机验证中修复的问题**：
   - `SessionPasswordMemory` 由单值改为按主机 uuid 作用域存储：原实现手动输入的第 2 跳密码在拨号失败后会残留并被下一次重连的第 1 跳误用，导致 `Hop 1` 认证被拒；修复后各跳密码互不串用（新增单测 `AuthPolicyTest.session password memory isolates scopes per hop`）。
   - 后续跳（`hopIdx > 0`）`client.connect()` 的传输层错误步骤由 `HOST_KEY` 修正为 `DIAL`（跳板端口拒绝时显示 `failed at: Dial` 而非 `Host key`）。
   - 选择弹层已选徽标补上主机名（`Hop N · 名称`，原实现只显示 `Hop N · `）。

## 2. J-1 验收证据

| 验收项 | 结果 | 证据 |
|---|---|---|
| 单跳连通 | 通过 | Fire TV 建 `target`（192.0.2.218:2224，svtest）选择跳板 `jumpA`（192.0.2.218:2222）；连接成功，顶栏副行 `Connected · Via jumpA · Direct · svtest@192.0.2.218`（`screenshots/j1-single-hop-connected-topbar.png`）；sshd 日志显示 Fire TV 192.0.2.118 → jumpA:2222，target:2224 来源为 192.0.2.218（`logs/sshd.sanitized.log` §1） |
| 双跳连通 | 通过 | 跳板链 `jumpA → jumpB`（jumpB=192.0.2.218:2223，sshprobe）；连接成功，顶栏副行 `Connected · Via jumpA → jumpB · Direct · svtest@192.0.2.218`（`screenshots/j1-double-hop-connected-topbar.png`）；sshd 日志三端口均出现新连接与认证（`logs/sshd.sanitized.log` §2） |
| 每跳指纹 | 通过 | 第 1 跳弹层 `Hop 1 · jumpA`，指纹 `SHA256:TIXAT6tjUw+gKfCXaxYFW2/CjBCzlp4lSAwnSrltj/0` 与 jumpA 主机密钥一致（`screenshots/j1-hop1-jumpA-hostkey.png`）；第 2 跳弹层 `Hop 2 · jumpB`，指纹 `SHA256:t0LvpiecpGi0U9t9zmFeHSJ7myo4EWc/tsds6Fzuo/U` 一致（`screenshots/j1-hop2-jumpB-hostkey.png`）；终点 target 指纹 `SHA256:LT9UxOs76wQ19LQN6rsvJvwyyMSzNXDMlHpZuM7q9ec` 一致（`logs/auth-dialog-uihierarchy.txt`、`logs/fingerprints.txt`）；每跳指纹按 endpoint 独立记录（编辑页 Trusted fingerprints 计数随连接增加） |
| 每跳认证 | 通过 | 清除 jumpB 本地保存密码后连接 target，第 1 跳 jumpA 用已存密码自动通过，第 2 跳弹出密码框显示 `Hop 2 · jumpB` / `sshprobe@jumpB`（`logs/auth-dialog-uihierarchy.txt`）；输入密码后 sshd 2223 记录 `Accepted password for sshprobe`（`logs/sshd.sanitized.log` §2/§4）。密码弹层窗口带 FLAG_SECURE，`screencap` 输出 0 字节（系统阻止截屏），故以 UI 层级文本 + sshd 日志为证 |
| 环路拦截 | 通过 | 编辑 jumpA 时选择 target（target 链含 jumpA）立即提示 `The jump chain forms a cycle; edit the host settings.` 且不选中（`screenshots/j1-cycle-error.png`）；单测 `JumpChainTest`（自跳/直接环/间接环/重复）、`HostEditScreenTest`（`jump picker reports cycle when a jump host points back`）、`SshStoreJumpTest`（store 层拒绝 `self`/`cycle`）覆盖 |
| 超 3 跳拦截 | 通过 | 4 个候选跳板时已选 3 跳后点第 4 个提示 `At most 3 jump hops.`，第 4 个不选中（`screenshots/j1-too-long-error.png`）；单测 `JumpChainTest`、`HostEditScreenTest`（`jump picker selects chain up to three hops and blocks fourth`）、`SshStoreJumpTest`（`too_long`）覆盖 |
| 编辑器选择与保存 | 通过 | Fire TV 实测选择 1 跳/2 跳保存后连接生效（顶栏副行与日志）；列表显示 `Hop 1 · jumpA`、`Hop 2 · jumpB`，可 Remove 调整顺序；保存后 `jump_host_uuid` 存首跳、`jump_chain_json` 存其余跳（单测 `HostEditScreenTest` 断言 `jumpHostUuid`/`jumpChainJson`、`SshStoreJumpTest` 断言持久化与内容哈希变化） |

## 3. J-2 验收证据

| 验收项 | 结果 | 证据 |
|---|---|---|
| 中间跳断开重连全链重建 | 通过 | 双跳已连接时终止 jumpB 的 sshd-session：自动重连重新建立 2222/2223/2224 三跳连接（`logs/sshd.sanitized.log` §3 第一组：新连接 37222/44460/36676）；该次自动重连在 shell-open 阶段触发既有 sshlib 与 OpenSSH `hostkeys-00@openssh.com` 全局请求竞态（`Unexpected SSH packet SSH_MSG_GLOBAL_REQUEST in the current protocol state`，I 段证据已记录同一既有现象），点 Retry 后整链再次重建并成功启动 shell（§3 第二组：37228/37020/46192）；再次终止中间跳后自动重连直接成功（§3 第三组：37250/41684/39094，`Starting session: shell`）。全链重建已实测，既有 shell-open 竞态未在本段修改并如实记录 |
| 失败定位到跳 | 通过 | 停止 2223 监听后连接 target：UI 显示 `Hop 2 (jumpB) failed` 与 `Hop 2 · jumpB · failed at: Dial`（`screenshots/j2-hop2-dial-failed.png`），未切换走法；sshd 2222 日志 `connect_to 192.0.2.218 port 2223: failed.`，2223/2224 无连接（`logs/sshd.sanitized.log` §4）；单测 `SshConnectionManagerJumpTest` 覆盖预检/认证失败定位到跳与零拨号阻断、`SshJumpUiTest` 覆盖 UI 跳+步骤渲染 |
| 跳板删除引用报错 | 通过 | 删除 target 引用的 jumpB 后连接 target：拨号前报 `Jump host unavailable` + `A selected jump host was deleted. Edit the host and choose jump hosts again.`，提供 `Edit host` 按钮并实测跳转 target 编辑页（`screenshots/j2-jump-deleted-error.png`）；sshd 三端口无新连接（`logs/sshd.sanitized.log` §5）；单测 `SshConnectionManagerJumpTest`（`deleted jump blocks before dial`：0 次拨号、`JumpBlocked(MISSING, hopIndex=1)`）、`SshStoreJumpTest`（删除跳板后引用保留且 resolve 报 `MISSING`）覆盖 |

## 4. 同步与迁移验证（单测）

- `SshSyncJumpTest`：schema 2 信封携带 `jump_host_uuid` + `jump_chain_json` 往返一致、内容哈希校验通过；篡改链 → `content_hash_mismatch`；缺首跳/非法 UUID/空数组 → 按记录 `bad_jump_chain` 拒绝。
- `SshSyncPayloadTest` / `SshSyncMergeTest`：`schema_ver` 2 接受、3 按 `UPGRADE_REQUIRED` 拒绝整信封、1/0 按 `INVALID_FORMAT` 拒绝；主机字段哈希集包含 `jump_chain_json`。
- `SshMigrationTest`：Robolectric 构造 v1 `ssh_host` 表并插入行，执行 `MIGRATION_1_2` 后 `jump_chain_json` 列存在且旧行保留（null 链）。
- 全量 `:feature:ssh:testDebugUnitTest`：BUILD SUCCESSFUL（含上述新增/更新测试与既有回归）。
- 静态检查：`scripts/leak-scan.sh` clean；`checkTranslations` 12 modules / 2109 strings 全部已翻译；`uiTokenCheck` 14 files within baseline 无字面色；`motionTokenCheck` 109 files 全部使用 Motion。
- 未新增第三方依赖，无 About/许可证变更。

## 5. 偏差与未宣称项

1. **`head.json` schema_ver 保持 1**：见 §0 登记理由（G 段协议逐字固定）；信封 schema_ver 已 bump 到 2 并拒绝旧版本。
2. **密码输入弹层截图不可得**：Fire TV 密码弹层窗口启用 FLAG_SECURE，截屏为空；以 uiautomator 层级文本 + sshd 日志佐证逐跳认证弹层明示第几跳（`logs/auth-dialog-uihierarchy.txt`）。
3. **既有 sshlib shell-open 竞态**：自动重连偶发 `shell-open-failed`（sshd 记录 `Unexpected SSH packet SSH_MSG_GLOBAL_REQUEST in the current protocol state`），与 I 段证据 §偏差 2 同一既有行为，非 J 段引入；重试成功，且一次自动重连直接成功。未宣称已修复该既有问题。
4. **脱敏口径**：真实测试机/局域网地址在日志与截图中统一替换为 TEST-NET `192.0.2.218` / `192.0.2.118`；测试账号口令不入证据；终端完整输出不入仓（仅截取顶栏副行）。
5. **H-2 残留 9 项与 16KB 页设备安装**：仍按 I 段证据口径保持「待真机/未执行」，本段未宣称通过。
6. **Fire TV 验证环境**：仅使用 `.spike` 调试后缀包验证（versionName 1.0.18 / versionCode 10018），验证后已卸载并恢复输入法；正式包 `com.justnpcx.starveil` 保持 1.0.15 未动。

## 6. 提交与 CI

- 分支：`feat/ssh-j`（已合并并删除）。
- PR：`https://github.com/justnpcx/starveil/pull/200`（首行 `基线 SHA: 159c1f92044834913f92a90af59791b7e8ade65e`）。
- CI `build` + `unit`：PR #200 head `b22cc3a1` 的 `Build` 工作流 completed / success（含 checkTranslations、leak-scan、uiTokenCheck、motionTokenCheck、assembleDebug、testDebugUnitTest --rerun-tasks、ci-watch 测试、lintDebug）。
- 合并：用户确认后以 merge commit `2e0d305703307faa538c256f79dfdb7f7cd68cc5` 合并入 `main`，远端与本地 `feat/ssh-j` 分支及 worktree 已清理。tag/Release 待用户确认后执行。

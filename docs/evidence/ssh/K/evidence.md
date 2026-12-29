# K 段证据：SFTP（二期）

- 基线 SHA：`2e0d305703307faa538c256f79dfdb7f7cd68cc5`（J 段 PR #200 合并后的 `origin/main`）
- 分支：`feat/ssh-k`
- PR：`https://github.com/justnpcx/starveil/pull/201`（首行 `基线 SHA: 2e0d305703307faa538c256f79dfdb7f7cd68cc5`；CI build+unit 结果见 PR 检查）
- 版本：versionName 1.0.19 / versionCode 10019（基线 1.0.18 → patch+1；开工与发版前核对远端无同名 tag）
- 日期：2026-12-29（UTC）
- flag 状态：沿用 `SSH_FEATURE_ENABLED = true`（H 段已翻开）；本段未新增用户可见入口或新 flag，SFTP 入口为终端 ⋯ 菜单「文件」动作
- 工作树：`/root/starveil-k`
- 证据目录：`docs/evidence/ssh/K/`（9 张 Fire TV 截图、3 份脱敏日志/检查记录）

## 0. 本段 schema 标注律声明（开工登记）

| 项 | 本段决定 | 说明 |
|---|---|---|
| 数据库版本 | **保持 2**（不 bump） | 不新增同步实体、不改表；SFTP 页仅复用既有会话连接（`SshConnectionManager.openSftp` 在已认证连接上新开 SFTP 通道，不落库）。 |
| 信封 `schema_ver` | **保持 2**（不 bump） | 不新增 `entity_type`，不改任何 `content_hash` 字段集；同步格式与 J 段完全一致。 |
| `head.json` 的 `schema_ver` | **保持 1**（不 bump） | 沿用 G/J 段既有协议，本段无同步面变化。 |

## 1. 设计要点与改动范围

1. **入口与复用连接**：终端 ⋯ 菜单新增「文件」动作（`ssh-menu-files`，位于分享输出之后，不进工具条）；导航到 `ssh/sftp/{hostUuid}?sessionUuid={sessionUuid}`，`SftpScreen` 通过 `SshConnectionManager.openSftp(sessionUuid)` 在既有已认证目标连接上新开 SFTP 通道，不重新认证；通道随会话关闭/断开统一清理（`rt.sftpClients`）。
2. **SFTP 操作层（`sftp/SftpOps.kt` / `SftpModels.kt` / `SftpPaths.kt`）**：目录列表（目录在前、名称/大小带单位/修改时间）、进入/上级/面包屑路径导航、`mkdir`、`rename`、`delete`（目录递归删除，非空目录逐项清理）、上传/下载（流式分块、进度回调、失败清理）；错误映射为明示文案（权限拒绝/不存在/通用错误），`SftpPaths` 负责路径规范化/拼接/校验与字节/百分比/时间格式化。
3. **SFTP 页面（`ui/SftpScreen.kt` / `SftpViewModel.kt`）**：
   - 顶部 `Files · <主机名>`、面包屑、Upload（SAF 多选 `OpenMultipleDocuments`）/ New folder、隐藏文件开关（默认关，`.hidden` 仅开启后显示）。
   - 行操作：目录点击进入；文件 Actions 菜单提供下载（SAF `CreateDocument`）、重命名、删除；删除确认弹层明示完整路径（`Delete file <path>? This cannot be undone.`）；重命名/新建目录弹层校验名称。
   - 上传重名先弹覆盖确认（`<path> already exists. Overwrite it?`，Cancel 保留旧文件 / Overwrite 替换）；权限/路径异常显示 `Permission denied: <path>` 等错误 + Retry。
   - 进度卡显示动作与文件名、字节带单位/总量/百分比、进度条与 Cancel；取消后清理部分文件并保持会话可用。
   - 设计律：页面/弹层/进度卡复用既有 token 与组件（`StarveilButton`/`StarveilCard`/`StarveilSwitch`/`SshPromptDialog`/`SshConfirmDialog`/`TerminalSubpageTopBar`/`ProvideTerminalTheme`），360dp 与 1.3 字号下无裁切。
4. **大文件后台保活**：传输期间通过 `SshConnectionManager.ensureForegroundService()` 保持既有 `SshForegroundService` 前台服务，进度经 `SshSftpProgress` 状态流汇入常驻通知（文件名、已传/总量、百分比、进度条）；完成/取消/失败后通知恢复为常驻会话通知。
5. **断线明示不假装续传**：下载中连接断开时，UI 显示 `File error: <path>` 与 `Connection lost` / `The SSH session is not connected. Go back and reconnect first.` + Retry；本地部分文件删除，不保留可续传状态（本段不做断点续传，帮助页已声明）。
6. **帮助页**：`SshHelpScreen` 新增 SFTP 使用说明（入口、上传/下载、覆盖/删除确认、隐藏文件、后台进度、不支持断点续传）。
7. **Fire TV 真机验证中修复的问题**：
   - 外层 shell 顶栏（"Home"）覆盖 SFTP 页：`StarveilShell.ownsWindow` 增加 `ssh/sftp/` 前缀，SFTP 页独立占满窗口。
   - 进入新目录后列表仍保留旧滚动位置：`SftpScreen` 使用 `rememberLazyListState` + `LaunchedEffect(state.path) { scrollToItem(0) }`。
   - **取消传输会破坏 SSH 传输层**：实测在 SFTP 请求在途时取消协程，sshlib 0.4.0 会使整个 SSH 连接报文错乱（测试 sshd 记录 `Bad packet length 505861900 … Connection corrupted`，随后会话报 `File error` / `Connection lost` 且远端残留部分文件）。改为**合作式取消**：`SftpOps.upload/download` 增加 `shouldCancel` 标志在每个分块间检查（并抛出取消），`SftpViewModel.cancelTransfer()` 仅置标志；传输在独立 `transferScope` 运行，`onCleared` 先 join 传输协程再关客户端，清理在 `NonCancellable` 中执行。修复后取消上传会删除远端部分文件、取消下载会删除本地部分文件，会话保持连接，sshd 日志无 `Connection corrupted`。新增单测 `SftpOpsTest.cooperative cancel stops upload cleanly and keeps client usable`。
   - **Fire OS 通知丢弃导致残留 100% 进度通知**：进度更新约 80ms 一次超过 Fire OS `NotificationService` 入队速率上限（实测 `Package enqueue rate is 5.6. Shedding ...`），完成后旧进度通知残留。`SshForegroundService` 增加通知节流（最小间隔 500ms，完成时延迟发送非活跃状态更新）；修复后完成后通知恢复为 `1 sessions kept alive`（见 `logs/notification-throttle.txt`）。

## 2. K-1 验收证据

测试服务器：本机 sshd（`192.0.2.218:2224`，账号 `svtest`，启用 SFTP subsystem），Fire TV `192.0.2.118` 安装 `.spike` 调试包（1.0.19）。哈希对账明细见 `logs/hash-reconciliation.txt`。

| 验收项 | 结果 | 证据 |
|---|---|---|
| 浏览/导航 | 通过 | 从 `/` 逐级进入 `/home/svtest/sftp-test`，面包屑 `/ › home › svtest › sftp-test`，目录在前（`empty-dir`/`newdir`/`subdir`，`Folder · <mtime>`），文件显示 `<size> · <mtime>`（`screenshots/k1-browse-list.png`）；点击目录进入与面包屑返回正常；隐藏文件开关默认关（`.hidden` 不显示），开启后显示 `.hidden 7 B`（`screenshots/k1-hidden-files.png`）；空目录 `empty-dir` 可进入 |
| 上传（SAF 多选） | 通过 | Fire TV 无 DocumentsUI，经临时 SAF 选择器 helper（`com.test.safpicker`，不在仓库，验后卸载）响应 `OPEN_DOCUMENT` 多选 `k1a.txt` + `k1b.bin` 上传：远端出现两文件，sha256 与源一致（`k1a.txt` = `38ae760d…`、`k1b.bin` = `3c83f22d…`，见 `logs/hash-reconciliation.txt`）；另上传 `upload1.txt`/`upload2.bin` 哈希一致 |
| 下载（SAF 保存） | 通过 | 经 helper 响应 `CREATE_DOCUMENT` 下载 `random.bin`（5000 B）与 `hello.txt`（11 B）：Fire TV 侧取出文件 sha256 与远端一致（`random.bin` = `6d39301f…`、`hello.txt` = `7e9d38f3…`，见 `logs/hash-reconciliation.txt`） |
| 建目录 | 通过 | 页面「New folder」新建 `newdir`、`k1dir` 成功，列表刷新显示 `Folder · <mtime>`；`k1dir` 截图见 `screenshots/k2-sftp-font13.png` |
| 重命名 | 通过 | `k1a.txt` 重命名为 `k1a2.txt`、`hello.txt` 重命名为 `hello2.txt`：列表名称更新，远端文件内容哈希不变（`k1a2.txt` = `38ae760d…`、`hello2.txt` = `7e9d38f3…`） |
| 删除 | 通过 | 删除 `k1b.bin` 前弹层明示 `Delete file /home/svtest/sftp-test/k1b.bin? This cannot be undone.`（`screenshots/k1-delete-confirm.png`）；确认后列表移除、远端文件不存在（另删除 `upload2.bin` 同样生效） |
| 大文件上传哈希 | 通过 | 上传 `big40.bin`（40,000,000 B）与 `big200.bin`（209,715,200 B）完成，远端与 Fire TV 源 sha256 一致（`big40.bin` = `e2cef8f6…`、`big200.bin` = `72abf2ca…`，见 `logs/hash-reconciliation.txt`） |

## 3. K-2 验收证据

| 验收项 | 结果 | 证据 |
|---|---|---|
| 覆盖确认 | 通过 | 上传已存在的 `upload1.txt` 弹出 `Overwrite file?` / `/home/svtest/sftp-test/upload1.txt already exists. Overwrite it?`（`screenshots/k2-overwrite-confirm.png`）；点 Cancel 保留旧内容（`upload one`），重新上传点 Overwrite 后内容替换为 `upload one v2`（sha256 `faaa5660…`，见 `logs/hash-reconciliation.txt`） |
| 权限异常 | 通过 | 进入 root:root 700 的 `/home/svtest/denied`：页面显示 `Permission denied: /home/svtest/denied` + Retry 按钮，无崩溃（`screenshots/k2-permission-denied.png`）；错误由 `SftpOps` 错误映射为明示文案 |
| 取消（上传/下载） | 通过 | 上传 `big40.bin` 进行中（进度卡 `Uploading big40.bin` / `2.0 MB / 38.1 MB · 5%` / Cancel，`screenshots/k2-transfer-progress.png`）点 Cancel：进度卡消失、远端部分文件已删除、SSH 会话保持连接（后续继续操作正常，sshd 日志无连接损坏）；下载 `bigdownload.bin` 中点 Cancel：本地部分文件删除、无残留，会话保持可用；单测 `SftpOpsTest` 覆盖合作式取消后客户端仍可列目录 |
| 后台保活进度通知 | 通过 | 上传 `big40.bin` 切后台后 `dumpsys notification` 可见前台服务通知 `Uploading big40.bin` / `9.1 MB / 38.1 MB · 23%` / `android.progress=23`；完成后通知恢复为 `1 sessions kept alive`（观测记录见 `logs/notification-throttle.txt`）；通知更新已按 Fire OS 速率限制节流 |
| 断线明示失败不假装续传 | 通过 | 下载 `bigdownload.bin` 过程中终止测试 sshd 会话：页面显示 `File error: /home/svtest/sftp-test/bigdownload.bin` 与 `Connection lost` / `The SSH session is not connected. Go back and reconnect first.` + Retry（`screenshots/k2-disconnected.png`）；Fire TV 本地部分文件已删除，无续传入口；sshd 日志记录该会话被终止（`logs/sshd-sftp.log` 端口 42454 组） |
| 列表 360dp 截图 | 通过 | `wm size 1080x2400` + `wm density 480`（360dp 宽）下 SFTP 列表布局完整、行操作不溢出（`screenshots/k2-sftp-360dp.png`）；验证后 `wm size reset` / `wm density reset` 已恢复 |
| 列表 1.3 字号截图 | 通过 | `settings put system font_scale 1.3` 下标题/面包屑/按钮/行文本无裁切（`screenshots/k2-sftp-font13.png`）；验证后恢复 `1.0` |

## 4. 单测与静态检查

- `SftpPathsTest`（8 例）：路径规范化/拼接/父路径/面包屑/名称校验/隐藏过滤/字节与百分比/时间格式化。
- `SftpOpsTest`（9 例）：列表/stat/mkdir/rename/delete（含非空目录）、上传/下载分块与进度、EOF、权限错误映射、**合作式取消后会话可用**。
- `SftpScreenTest`（6 例）：列表渲染（目录在前/大小/时间/隐藏开关）、错误态与重试、覆盖确认弹层、删除确认明示路径、进度卡与取消、空目录/连接丢失态。
- 全量 `:feature:ssh:testDebugUnitTest`：BUILD SUCCESSFUL（含上述新增/更新测试与既有回归）。
- 静态检查：`scripts/leak-scan.sh` clean；`checkTranslations` 12 modules / 2164 strings 全部已翻译；`uiTokenCheck` 14 files within baseline 无字面色；`motionTokenCheck` 115 files 全部使用 Motion。
- 未新增第三方依赖，无 About/许可证变更。

## 5. 偏差与未宣称项

1. **Fire TV 无 DocumentsUI**：SAF 多选上传/保存下载在 Fire TV 上无法直接弹出系统文件选择器，故使用仅测试用的本地 helper APK（`com.test.safpicker`，实现 `OPEN_DOCUMENT`/`CREATE_DOCUMENT` 与只读 `ContentProvider`）作为 SAF 提供方完成端到端验证；helper 不在仓库、已卸载。应用代码只使用标准 `ActivityResultContracts.OpenMultipleDocuments` / `CreateDocument`，与手机/平板系统 DocumentsUI 兼容。
2. **取消传输的 sshlib 限制**：sshlib 0.4.0 在 SFTP 请求在途时取消协程会损坏 SSH 传输层（`logs/sshd-sftp.log` 端口 42358 组记录修复前的 `Bad packet length … Connection corrupted`）；本段以合作式分块间取消规避，未修改第三方库，未宣称修复 sshlib 本身。
3. **通知观测为记录整理**：Fire OS 通知丢弃与节流后的状态来自 `adb shell dumpsys notification` 观测字段（`logs/notification-throttle.txt`），非全量原始转储。
4. **断点续传**：任务书明确本段不做，帮助页已声明；断线后明示失败并清理部分文件，不提供续传。
5. **脱敏口径**：真实测试机/局域网地址在日志中统一替换为 TEST-NET `192.0.2.218` / `192.0.2.118`；测试账号口令不入证据；截图为 SFTP 页面，不含真实 IP。
6. **H-2 残留 9 项与 16KB 页设备安装**：仍按 I 段证据口径保持「待真机/未执行」，本段未宣称通过。
7. **Fire TV 验证环境**：仅使用 `.spike` 调试后缀包验证（versionName 1.0.19 / versionCode 10019），验证后已卸载并恢复默认输入法（`com.amazon.tv.ime/.FireTVIME`）；正式包 `com.justnpcx.starveil` 保持 1.0.15 未动。

## 6. 提交与 CI

- 分支：`feat/ssh-k`（基于 `2e0d305703307faa538c256f79dfdb7f7cd68cc5`；含补回的 J 段 CI 记录 docs 提交 `6b08a3f5`）。
- PR：`https://github.com/justnpcx/starveil/pull/201`（首行 `基线 SHA: 2e0d305703307faa538c256f79dfdb7f7cd68cc5`）。
- CI `build` + `unit`：PR #201 head `6b08a3f5` 的 `Build` 工作流 completed / success（run 52441809451：Translations、Leak scan、Design tokens、Motion tokens、Assemble debug、Unit tests、CI watcher tests、Lint 全部 success）。
- 合并与 tag/Release 待用户确认后执行。

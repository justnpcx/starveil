# D 段证据：常用命令、复制粘贴与 OSC 52（flag 关合并）

- 基线 SHA：`24a8900ac9d4063c233bd817087170c7ca3e7bbf`（C 段 PR #193 合并后的 `origin/main`）
- 分支：`feat/ssh-d`
- 版本：versionName 1.0.15（沿用基线）
- 日期：2026-12-28（UTC）
- flag 状态：提交时 `SSH_FEATURE_ENABLED = false`（`app/src/main/java/com/justnpcx/starveil/SshFeatureFlag.kt:10`）；真机验证使用临时把 flag 置 `true`、debug 加 `applicationIdSuffix = ".spike"` 的验证包（验后均已还原）
- 工作树：`/root/starveil-c`
- 证据目录：`docs/evidence/ssh/D/`（33 张 Fire TV 截图 + 2 份远端字节日志）

## 0. 验证环境与工具

- 设备：Fire TV Stick 4K Max（2 代），型号 `AFTKRT`，Android 11 / API 30，Fire OS 8.1.8.6。
- 显示：`wm size 1080x2400` + `wm density 480`（物理 3840×2160 / 320dpi）→ **360×800dp，3 px/dp**；`font_scale = 1.0`；默认输入法临时切搜狗 11.36（`com.sohu.inputmethod.sogou/.SogouIME`，验后已还原 `com.amazon.tv.ime/.FireTVIME`）。
- 验证包：`com.justnpcx.starveil.spike`（不覆盖正式版 `com.justnpcx.starveil`）；D 段最终验证包为 `app-armeabi-v7a-debug.apk`，含 `OscParser` 双重 base64 解码修复与 CR 告警修复。验后已卸载 `.spike` 并清理数据。
- 主机 fixture：`fixture-local`（`localhost:2222`，用户 `sshprobe`，合成密码 `SvTestPass123!`，Direct，tmux 默认开）。
  - D-1/D-2：经 `adb reverse tcp:2222 tcp:22` 连本机 sshd + tmux 会话 `starveil`；点按插入字节由 tmux 内 `rxlog_echo.py` 记录（`logs/d1_tap_insert_rx.log`）。
  - D-3/D-4：因 C-5 §5.3-3 遗留的 sshd 协议问题（`shell-open-failed` / `Unexpected SSH packet`），改用本机 paramiko fixture 服务器（`127.0.0.1:2240`，经 `adb reverse tcp:2222 tcp:2240`，复用 sshd 主机密钥使已有指纹继续受信；`bash --norc` + pty，密码认证）。服务器逐块记录客户端原始字节到 `logs/term_fixture_rx.log`，并支持从控制文件向终端输出注入原始字节（用于 OSC 52 写入/读请求、DECSET 2004 开关）。fixture 服务器对 `keepalive@openssh.com` 全局请求返回成功以保持长会话稳定。
- 剪贴板读写工具（Fire TV 无 root）：`app_process` 运行 d8 打包的 `ClipDump` / `ClipSet`（反射 `IClipboard`，shell 身份），`ClipDump` 输出内容长度、行数、label/mime、extras 与 `IS_SENSITIVE` 布尔值。设备端工具已随清理删除，源码在会话临时目录（不入仓）。

## 1. 验收逐条对账

### [D-1] 内置六条 + 种子律实测

| 验收点 | 实测 | 证据 | 结论 |
|---|---|---|---|
| 常用命令弹层副行 | 首次打开显示副行 `Tap to fill the input line only; it does not run automatically. Long-press a command to edit, disable or delete.`（zh 三语已校验） | `d1_commands_six_builtins_en_360dp.png` | 通过 |
| 六条内置起步包 | `列出文件`/`ls -la`、`查看磁盘空间`/`df -h`、`查看内存`/`free -h`、`查看容器`/`docker ps`、`查看运行时长`/`uptime`、`查看监听端口`/`ss -tlnp`，均带 `Built-in · Global` 标签 | `d1_commands_six_builtins_en_360dp.png` | 通过 |
| 首次引导两层来源只出现一次 | 首次打开弹层显示引导 `Two sources` / `Built-in starter commands sync with you. My commands can be global or only for this host.` / `Got it`；点 `Got it` 后 SharedPreferences `ssh_commands_guide.xml` 写入 `guide_seen=true`；关闭重开弹层不再出现 | `d1_commands_six_builtins_en_360dp.png`；prefs 输出 `guide_seen=true` | 通过 |
| 点按只插入不执行（远端无回车证明） | tmux 内 `rxlog_echo.py` 捕获点按 `列出文件` 的远端字节：恰好 6 字节 `6c73202d6c61`（`ls -la`），无 `0d/0a`；普通 shell 截图中 `ls -la` 停在输入行、未产生 `ls` 输出 | `logs/d1_tap_insert_rx.log`、`d1_builtin_tap_insert_only_en_360dp.png`、`d1_tap_insert_no_exec_en_360dp.png` | 通过 |
| 编辑内置后标签改「我的 · 全局」 | 长按 `查看运行时长` → Edit → 命令改 `uptime -p` → 保存；行显示 `uptime -p` 且标签变为 `Mine · Global` | `d1_builtin_edited_tag_my_global_en_360dp.png` | 通过 |
| 停用区灰显 + 可重新启用 | 长按 `查看容器` → Disable → 列表底部 `Disabled` 区灰显显示 `查看容器`/`docker ps`；点按/长按菜单含 Enable，重新启用后回到上方正常区 | `d1_disabled_section_en_360dp.png` | 通过 |
| 删除内置 | 长按 `查看磁盘空间` → Delete → 确认框 → 行移除 | `d1_after_restart_persist_en_360dp.png` | 通过 |
| 重启后编辑/停用/删除均持久且不被种子覆盖 | force-stop 重启后：`查看运行时长` 仍为 `uptime -p` / `Mine · Global`；`查看内存` 仍在 `Disabled` 区；`df -h` 仍缺失；其余内置仍在且未被覆盖 | `d1_after_restart_persist_en_360dp.png` | 通过 |
| 自建命令必填校验与命令禁控制字符 | 新建命令留空保存：`Name cannot be empty` / `Command cannot be empty`；含控制字符命令由 `SshStore.saveSnippet` 返回 `snippet_command / control_chars`（单测覆盖） | `d1_new_command_validation_en_360dp.png`；`SshStoreDTest` | 通过 |
| 自建全局 / 仅当前主机 + 标签 | 新建 `myglobal` / `echo global` → `Mine · Global`；新建 `myhost` / `echo host` → `Mine · This host`；编辑 `myglobal` 命令为 `echo edited`；停用后删除 `myhost` 成功 | `d1_user_global_and_host_tags_en_360dp.png` | 通过 |
| 种子律：双机同确定性 uuid/hash、合并不重复 | 单测：UUIDv5 六条固定向量；两台独立库 `seedBuiltins` 得到相同 uuid 与 contentHash；重复 seed 幂等、不增行不增 lamport | `SshStoreDTest`: `builtin uuids use RFC 9562 UUIDv5 deterministic vectors`、`seedBuiltins is idempotent and two devices produce same uuid and hash` | 通过（单测） |
| 种子不置 pending / 不递增 local_change_counter | 单测：六条种子 lamport 1..6、parent null、ancestor `[]`、`pending_upload=0`、`local_change_counter=0`、水位 `builtin_seed_version=1`；`seedRaw` 打开即种同理 | `SshStoreDTest`: `seedBuiltins inserts six builtins without pending or change counter`、`seedRaw on open seeds builtins and advances watermark once` | 通过（单测） |
| 补种与水位同事务、中途失败整批回滚 | 单测注入 `seedBuiltins:before-commit` 故障：失败后 0 行、水位 0、lamport 0、pending 0；下次 seed 整批补齐 6 行/水位 1 | `SshStoreDTest`: `seed failure rolls back rows and watermark then retries cleanly` | 通过（单测，模拟进程死） |
| 删除墓碑防他机种子复活 | 单测：本机删除后写 snippet 墓碑并删行；水位已过 + 墓碑双挡，重新 seed 不复活；导入记录/墓碑先于补种到达时同 uuid/同 builtin_key 缺席判据阻挡复活 | `SshStoreDTest`: `deleted builtin stays dead via tombstone and watermark`、`record or tombstone arriving before seed blocks builtin resurrection` | 通过（单测） |
| 编辑/停用内置不被种子覆盖 | 单测把水位重置为 0 后重跑 seed：编辑行保持 `user` 内容与 origin，停用行保持 `enabled=0`；设备级 force-stop 重启同样保持 | `SshStoreDTest`: `edited and disabled builtins are never overwritten by seed`；`d1_after_restart_persist_en_360dp.png` | 通过 |
| 一机编辑内置、他机未动种子时祖先链含种子哈希可快进 | 单测：两机同 uuid/同 seed hash；A 机编辑后 `origin=user`、`parent_hash == B 机 seed content_hash` 且该 hash 在 `ancestor_hashes` 中；B 机重新 seed 仍保持 6 条不重复（F 段同步合并接入后按祖先链快进，不误报冲突） | `SshStoreDTest`: `edited builtin on one device carries the seed hash so the untouched peer fast-forwards` | 通过（单测/数据层） |
| 升级改内置文案不回写存量（只新增 key 才种） | `seedRaw`/`seedBuiltins` 按 `builtin.seedVersion > builtinSeedVersion` 过滤且只插入缺失 uuid，从不更新既有行；当前 `SEED_VERSION=1` 无新增 key 可模拟，代码路径与编辑/停用不被覆盖单测共同覆盖 | `SshBuiltins.kt:118`、`SshStore.kt:806`、`SshStoreDTest` | 通过（静态 + 单测） |

### [D-2] 复制：三路 + 分享范围、软换行还原、sensitive 与自动清除

| 验收点 | 实测 | 证据 | 结论 |
|---|---|---|---|
| 复制可见屏 | 菜单 Copy visible screen → toast `Copied visible screen`；剪贴板 `len=253 lines=29`，`first=LINE-ONE`、`second=LINE-TWO` | `d2_copy_visible_toast_en_360dp.png`；ClipDump 输出 | 通过 |
| 复制全部（10000 行上限明示） | 菜单 Copy all output → toast `Copied all output (scrollback limit 10000 lines)`；剪贴板 `len=253 lines=29` 同上 | `d2_copy_all_toast_en_360dp.png` | 通过 |
| 分享可见屏 + 范围 | 菜单 Share visible screen → 系统 Share chooser 弹出（Share / COPY / Amazon Silk / VLC / SmartTube）；点 COPY 后剪贴板 `len=253` 与可见屏一致（label=null） | `d2_share_chooser_en_360dp.png` | 通过 |
| 长按选词复制 | 长按 `LINE-TWO` 出现字符选区 + 双手柄 + 浮动 Copy/⋮；点 Copy → toast `Copied selection`，剪贴板为选中字符 `E`（1 字符） | `d2_copy_selection_toast_en_360dp.png` | 通过 |
| 软换行还原 | 120 个 `W` 在 44 列终端折成 3 行显示；复制可见屏/复制全部/分享得到文本中 120W 为单个逻辑行（`lines=29` 中 120W 仅 1 行） | ClipDump 输出；`d2_copy_visible_toast_en_360dp.png` | 通过 |
| sensitive 标记 | `ClipDump` 读本地复制结果：`label=Starveil terminal mime=text/plain`、`extra[android.content.extra.IS_SENSITIVE]=true`、`sensitive=true`；OSC 52 写入同样带 sensitive=true | `d4_local_copy_unaffected_sensitive.png`；ClipDump 输出 | 通过 |
| 60 秒自动清除 | 复制后 62 秒（23:17:25 → 23:18:28）读取剪贴板返回 `no clip: null`；仅当剪贴板内容仍等于写入内容才清除由单测 `ClipboardSensitiveTest` 覆盖 | ClipDump 输出；`ClipboardSensitiveTest` 3 例 | 通过 |

### [D-3] 粘贴注入防线

| 验收点 | 实测 | 证据 | 结论 |
|---|---|---|---|
| 单行干净文本直接插入光标处、不覆盖已有输入 | 先粘贴 `PASTED1`（远端 RX `1b5b3230307e504153544544311b5b3230317e`，仅一次 200~ 包裹）；← 两次后粘贴 `XY`（RX `1b5b3230307e58591b5b3230317e`），屏幕显示 `fixture$ PASTEXYD1`（光标在 XY 后），原输入未被覆盖 | `d3_paste_insert_at_cursor.png`；`logs/term_fixture_rx.log` | 通过 |
| 多行先警告（行数明示、可取消） | 剪贴板 `echo ONE\necho TWO\necho THREE` → 弹窗 `Paste multiple lines?` / `This will insert 3 lines into the input line without running them line by line.` / `Cancel` / `Insert into input line`；点 Cancel 远端无任何 RX 字节 | `d3_paste_multiline_warning.png`；RX 日志 | 通过 |
| 多行只填入不逐行执行 | 确认后 RX 为 `1b5b3230307e` + `echo ONE\necho TWO\necho THREE` + `1b5b3230317e`（保留 `0a`、无 `0d`）；远端 readline 缓冲区显示 3 行（bracketed paste 高亮），未执行 `echo`、无输出、提示符未回到新行 | `d3_paste_multiline_inserted_no_exec.png`；RX 日志 | 通过 |
| 单行含控制字符同样警告 + 剥离 toast | 剪贴板 `echo SAFE\x07BELL` → 弹窗 `Control characters removed` / `Control characters were removed. The cleaned text will be inserted into the input line without running.`；确认后 toast `Control characters were removed from the pasted text`，RX 为 `1b5b3230307e6563686f205341464542454c4c1b5b3230317e`（`07` 已剥离） | `d3_paste_control_warning.png`、`d3_paste_sanitized_toast.png`；RX 日志 | 通过 |
| 单行隐藏 CR（C0）同样警告、剥离且零执行 | 剪贴板 `echo OK\rtouch /tmp/d3_pwned2`（单行含 CR）→ 单行控制字符警告弹窗；确认后 RX `1b5b3230307e6563686f204f4b746f756368202f746d702f64335f70776e6564321b5b3230317e`（`0d` 已剥离，文本变为 `echo OKtouch /tmp/d3_pwned2`）；`/tmp/d3_pwned2` 不存在 | `d3_malicious_singleline_cr_warning.png`、`d3_malicious_singleline_cr_inserted_no_exec.png`；RX 日志 | 通过（修复后） |
| bracketed 标记仅 DECSET 2004 开时包 | 向终端输出注入 `ESC[?2004l`（`INJECT hex=1b5b3f323030346c`）后粘贴 `OFFTEST`：RX `4f464654455354`（无标记）；注入 `ESC[?2004h`（`1b5b3f3230303468`）后粘贴 `ONTEST`：RX `1b5b3230307e4f4e544553541b5b3230317e`（有标记） | `logs/term_fixture_rx.log` | 通过 |
| 恶意样本：含 `ESC[201~` + 命令 | 剪贴板 `echo SAFE\u001b[201~\ntouch /tmp/d3_pwned\necho DONE` → 多行警告带 `Control characters were removed.`；确认后 RX `1b5b3230307e6563686f20534146450a746f756368202f746d702f64335f70776e65640a6563686f20444f4e451b5b3230317e`：仅开头一个 `ESC[200~`、结尾一个 `ESC[201~`，内嵌 `ESC[201~` 已被剥离；远端仅把 3 行填入缓冲区未执行，`/tmp/d3_pwned` 不存在 | `d3_malicious_bracket_warning.png`、`d3_malicious_bracket_inserted_no_exec.png`；RX 日志 | 通过 |
| 常用命令插入同走剥离管线 | 内置 `ls -la` 点按经 `TerminalInputPipeline.prepare` 同管线（远端 6 字节无回车，见 D-1）；用户命令保存时即拒绝控制字符 | D-1 证据；`SshStoreDTest` | 通过 |
| 上限 1MB 超限拒绝明示 | **偏差声明**：Android 11 剪贴板经 Binder 传输，单次事务上限 1MB；实测 1,100,000 ASCII 字符与 360,000 中文字符（1,080,000 UTF-8 字节）均无法写入剪贴板（`TransactionTooLargeException: data parcel size 1080220 bytes`），因此 >1MiB UTF-8 文本在设备上无法通过剪贴板到达粘贴路径。`TerminalInputPipeline.prepare` 的 `TooLarge` 分支与 `ssh_paste_too_large`（`Paste rejected: over 1 MB`）由单测覆盖：`pipeline rejects payloads over 1 MiB`（ASCII 与 3 字节中文边界） | `TerminalPasteTest`；本次 ClipSet 失败输出 | 单测覆盖（设备端受平台 Binder 限制） |

### [D-4] OSC 52

| 验收点 | 实测 | 证据 | 结论 |
|---|---|---|---|
| 默认关静默丢弃 | 主机默认 `osc52Enabled=0`；剪贴板先置 `BASELINE`（label=starveil-test），注入 `ESC]52;c;T1NDNTJIRUxMTw==BEL`（base64 `OSC52HELLO`）1.5s 后 ClipDump 仍 `len=8 first=BASELINE label=starveil-test`，无 toast、无弹窗 | 本次 ClipDump 输出；`logs/term_fixture_rx.log` | 通过 |
| 逐主机开关 + 双入口同步 | 终端设置页默认 off（`d4_settings_osc52_off.png`）；在终端设置页打开后副行变 `Applies to this host only; enabled`（`d4_settings_osc52_on.png`）；返回主机编辑页同一开关显示 `Applies to this host only; enabled`（`d4_edit_osc52_on.png`）；反向在编辑页关闭并保存后，再进终端设置页 UI dump 显示 `Applies to this host only, off by default` | 3 张截图 + UI dump 文本 | 通过（双向） |
| 开启后远端写入进剪贴板 + 来源主机 toast | 开启后注入 `OSC52HELLO`：toast `Copied to clipboard from fixture-local`，ClipDump `len=10 first=OSC52HELLO label=Starveil terminal sensitive=true`；修复双重 base64 解码后注入 base64(`TEST`)（`VEVTVA==`）得到 `len=4 first=TEST`（修复前会乱码为 `LD�`） | `d4_osc52_write_toast.png`；ClipDump 输出 | 通过（含修复后复测） |
| 读请求一律拒绝 | 注入 `ESC]52;c;?BEL` 后 1.5s 内远端日志无任何新 `RX` 字节（不回内容），本机无弹窗，剪贴板保持 `OSC52HELLO`；策略单测 `read requests are always refused` 覆盖开关两态 | `d4_osc52_read_refused.png`；RX 日志；`Osc52PolicyTest` | 通过 |
| 单次 ≤64KiB | 注入 base64 的 70,000 个 `A`（OSC 序列 93,336 字节）：剪贴板保持 `BASE2`（label=starveil-test），toast `OSC 52 write dropped (rate or size limit)` 出现一次；策略单测覆盖恰好 64KiB 通过、64KiB+1 丢弃且同窗口仅通知一次 | `d4_osc52_size_dropped_toast.png`；ClipDump 输出；`Osc52PolicyTest` | 通过 |
| 60 秒 ≤10 次 + 超限提示一次不刷屏 | 窗口内已有 1 次成功写入（`TEST`）后连续注入 12 次 `F01..F12`：剪贴板最终为 `F09`（共 10 次成功），`F10..F12` 被丢弃；同一窗口内未再弹额外丢弃提示（上次 size 丢弃已占 `lastDropNoticeAt`），单测覆盖窗口滑动后恢复写入与下一次丢弃才再通知 | ClipDump 输出 `first=F09`；RX/INJECT 日志；`Osc52PolicyTest` | 通过 |
| 本机复制不受影响 | OSC 52 达到频率上限后执行 Copy visible screen：toast `Copied visible screen`，剪贴板 `len=8 first=fixture$ label=Starveil terminal sensitive=true` | `d4_local_copy_unaffected_sensitive.png`；ClipDump 输出 | 通过 |

### [D-5] A 段回验与 §回验清单销账

| 验收点 | 实测 | 证据 | 结论 |
|---|---|---|---|
| 主机行点按接真连接 | 主机列表 `fixture-local` 行点按 → 进入终端页并显示 `Connected · Direct · sshprobe@localhost` 与真实远端提示符；D-1/D-2/D-3/D-4 全部连接均由此路径建立 | `d5_host_list_before_tap.png`、`d5_host_tap_connected.png` | 通过 |
| Hub 副行 M 会话计数三态 | 0 主机：`Add your first host`；1 主机 0 活跃会话（Disconnect 后会话为 retained_disconnected，不计入）：`1 hosts`；1 主机 1 活跃会话：`1 hosts · 1 sessions active`。计数 SQL 仅统计 `state IN ('connected','reconnecting')` | `d5_hub_zero_hosts.png`、`d5_hub_hosts_no_session.png`、`d5_hub_active_session.png`；`SshDaos.kt:153-154` | 通过 |

**§回验清单销账：**

- `Hub 副行 M 会话计数三态 | A-1 | D-5`：已销账（上表三态截图 + DAO 查询口径）。
- `主机行点按真连接 | A-3 占位 | D-5`：已销账（主机行点按进入真实连接）。
- `OSC 52 双入口同步 | A/C 段 | D-4`：已销账（设置页与主机编辑页双向同步截图/UI dump）。

## 2. 问题与修复

1. **OSC 52 载荷被 base64 解码两次（真机发现，D-4 阻断）**：native `Terminal::termSelectionSet` 已由 libvterm 解码，Java `OscParser.handleOsc52` 又尝试 `Base64.Default.decode` 再回退，导致解码后恰好是合法 base64 的文本被破坏（远端写 `TEST` 得到 `LD�`）。修复：`OscParser.handleOsc52` 直接使用 libvterm 已解码的数据，不再二次解码；写入 `third_party/termlib/PATCHES.md` 第 16 条。修复后真机复测 `TEST` 正确入剪贴板，并复测 64KiB 上限（此前 70,000 个 `A` 会因二次解码变成 52,500 字节而绕过上限）。
2. **CR 被静默剥离，未触发单行控制字符警告/toast**：任务书要求统一剥离 C0（保留 `\t`/`\n`）并在剥离时明示、单行含控制字符同样警告。修复 `TerminalPaste.sanitize`：`\r` 置 `removed = true`（仍静默丢弃字符本身，但会进入警告与 toast），同步更新单测 `carriage returns are stripped and flagged` 并新增单行 CR 警告断言；真机复测单行 CR 样本弹警告且远端零执行。
3. **多行警告「Control characters were removed.」前缺空格**：`strings.xml` 中后缀前导空格被 aapt 裁剪；改为 `\u0020Control characters were removed.`，`aapt2 dump resources` 确认编译产物为 `" Control characters were removed."`。
4. **`SshCommandsSheetTest` 失败修复**：`Mine · Global` 同时出现在活跃行与停用行（改 `onAllNodesWithText(...).assertCountEquals(2)`）；新建按钮位于可滚动弹层底部（点击前先 `performScrollTo()`）。
5. **`uiTokenCheck` 失败修复**：`SshCommandsSheet` 标签胶囊裸 `9.dp/3.dp` → 新增 `StarveilSpacing.sshTagHorizontal/sshTagVertical` 并改用 `StarveilShapes.chip`。
6. **验证环境问题（非应用缺陷）**：Fire TV 的 `adb reverse` 在设备短暂重连后丢失导致 `Connection timed out`；`adb reverse --list` 为空时重新添加即可。paramiko fixture 早期未应答 keepalive 导致约 45s 后重连，补 `check_global_request` 后长会话稳定。本机 OpenSSH 10.0p2 sshd 仍偶发 `shell-open-failed`（C-5 §5.3-3 已知 sshlib 0.4.0 协议问题，本段未修复），D-3/D-4 改走 paramiko fixture 完成字节级验证。

## 3. 单元测试与校验

- `:feature:ssh:testDebugUnitTest`：**296 tests / 0 failures / 0 errors / 25 skipped**（35 个 XML）。本段新增/更新测试：
  - `SshStoreDTest` 11 例（UUIDv5 向量、六条种子与水位、双机同 uuid/hash、open 即种、墓碑/水位防复活、编辑/停用不被覆盖、**编辑内置祖先链含他机种子哈希可快进**、补种失败回滚、导入记录/墓碑先到防复活、用户 snippet CRUD/墓碑、字段/控制字符校验）；
  - `SshCommandsSheetTest` 4 例；`TerminalPasteTest` 11 例（含 CR 告警、1MiB 边界）；`Osc52PolicyTest` 5 例；`ClipboardSensitiveTest` 3 例。
  - 跑后已 `git checkout -- docs/evidence/ssh/A/screenshots/` 还原被测试改写的既有基线截图。
- `checkTranslations`：12 modules / 1742 strings 全部有译文。
- `uiTokenCheck`：14 文件既有 dp 债在基线内、无字面色；`motionTokenCheck`：92 文件全部使用 Motion；`scripts/leak-scan.sh`：clean。
- `:feature:ssh:lintDebug` 与 `:third_party:termlib:lintDebug`：BUILD SUCCESSFUL。
- `:app:assembleDebug`（验证包构建）与 `:app:assembleRelease`（体积口径）均 BUILD SUCCESSFUL。

## 4. 体积增量与 16KB 对齐（S0 门 3 口径）

- 口径：基线 worktree `/root/starveil-s0`（`24a8900a` = C 合并后 main）与 `/root/starveil-c` 在同一主机/JDK/SDK 执行 `./gradlew :app:assembleRelease --no-daemon`（产物 unsigned）；压缩后增量 = APK 字节差，未压缩增量 = APK 内全部条目 `file_size` 总和差。基线与 D 提交态均为 `SSH_FEATURE_ENABLED = false`。

### 4.1 提交态（flag=false）

| ABI | 基线 APK 字节 | D APK 字节 | 压缩增量 | 基线未压缩总和 | D 未压缩总和 | 未压缩增量 |
|---|---:|---:|---:|---:|---:|---:|
| arm64-v8a | 37,537,778 | 38,030,017 | +492,239 B（+0.469 MiB） | 90,394,071 | 93,530,920 | +3,136,849 B（+2.992 MiB） |
| armeabi-v7a | 37,563,634 | 37,996,387 | +432,753 B（+0.413 MiB） | 84,662,075 | 86,946,584 | +2,284,509 B（+2.179 MiB） |
| x86_64 | 39,091,054 | 39,559,058 | +468,004 B（+0.446 MiB） | 94,260,511 | 97,117,496 | +2,856,985 B（+2.725 MiB） |

### 4.2 防摇掉低估（flag=true 临时构建，已还原 false）

| ABI | 基线 APK 字节 | D flag-on APK 字节 | 压缩增量 | 未压缩增量 |
|---|---:|---:|---:|---:|
| arm64-v8a | 37,537,778 | 38,979,909 | +1,442,131 B（+1.375 MiB） | +4,086,739 B（+3.897 MiB） |
| armeabi-v7a | 37,563,634 | 38,946,279 | +1,382,645 B（+1.319 MiB） | +3,234,399 B（+3.085 MiB） |
| x86_64 | 39,091,054 | 40,508,950 | +1,417,896 B（+1.352 MiB） | +3,806,875 B（+3.631 MiB） |

- 判定：两种口径下三 ABI 压缩/未压缩增量均 **≤ 4 MiB 达标**（flag-on 未压缩 arm64 3.897 MiB 最接近上限）。
- 组件预算：D 段未新增/升级依赖（SSH 库、crypto、字体增量均 0）；termlib 仅改 `OscParser.kt` 少量 Kotlin 逻辑（native `libjni_cb_term.so` 未改）。
- 16KB 对齐：`zipalign -c -P 16 -v 4` 对基线 3 个、D flag-off 3 个、D flag-on 3 个共 9 个 APK 全部通过。
- APK md5：flag-off arm64 `a01e8775b168e7419b3b5855009c4cad` / armv7 `aa5eabeb03d63acbff2861577e7ea101` / x86_64 `082fd6de9de74ebd7fe2d31fbdcc88d3`；flag-on arm64 `8eccbd287d47c878a5ca44baddb3cb90` / armv7 `b32abec83912ce0e2ddeff3cf3edb33d` / x86_64 `433bad2519a02544b34f323659be2956`。

## 5. 清理与偏差声明

- 提交前已还原：`SSH_FEATURE_ENABLED = false`、`app/build.gradle.kts` 无 `applicationIdSuffix = ".spike"`（`git diff` 无这两文件）。
- Fire TV 清理：卸载 `com.justnpcx.starveil.spike` 与数据；`wm size reset` / `wm density reset`；默认输入法还原 `com.amazon.tv.ime/.FireTVIME`；`font_scale` 1.0；移除 `adb reverse`；删除 `/data/local/tmp/cliptools` 及临时文件。正式版 `com.justnpcx.starveil` 保留未动。
- 偏差声明：
  1. **D-3 超限**：受 Android Binder 1MB 事务限制，剪贴板无法放入 >1MiB UTF-8 文本，设备端无法触达 `TooLarge` 分支；以 `TerminalPasteTest` 单测覆盖（ASCII/中文边界）并保留 toast 文案。未冒充真机实测。
  2. **D-1 种子律部分条目**：双机同 uuid/hash、合并不重复、补种失败回滚、种子不置 pending、墓碑防复活、编辑内置祖先链快进均以 `SshStoreDTest` 单测证明（F 段同步合并尚未实现，故“合并后仍六条不重复”在数据层/幂等 seed 口径验证）；设备级已验证六条内置、删除墓碑重启不复活、编辑/停用不被覆盖、标签与 CRUD。
  3. **升级改内置文案不回写存量**：当前仅 `SEED_VERSION=1`、无新 key 可演示升级增量；由 seedVersion 过滤 + 只插不更新的代码路径与单测证明。
  4. **截图语言**：真机截图以英文为主（设备 en 区域）；zh / zh-Hant 文案由 `checkTranslations` 全量校验并通过。
  5. **D-4 默认关丢弃与读请求拒绝**：在 `OscParser` 修复前构建上完成真机验证；该修复只影响开启后写入载荷的解码，默认关/读请求路径未变，并在 `Osc52PolicyTest` 中覆盖两态；开启写入、大小上限、频率上限、本机复制均在修复后构建上复测。
  6. **sshd 协议问题**：C-5 §5.3-3 的 sshlib 0.4.0 vs OpenSSH 10.0p2 `shell-open-failed` 未在本段修复；D-3/D-4 用 paramiko fixture 完成。

## 6. 结果

- D-1～D-5 验收项均已验证：真机实测为主；种子律双机/回滚/祖先链快进、1MiB 上限等按上述偏差声明由单测覆盖，未谎报。
- 本段发现并修复 2 个真实缺陷（OSC 52 双重 base64 解码、CR 静默剥离未告警）及 1 个文案空格问题，均补充/更新单测并在修复后构建复测。
- CI 结果与 PR 号：见 PR（首行 `基线 SHA: 24a8900ac9d4063c233bd817087170c7ca3e7bbf`）；合并/发版/清分支按用户偏好另行确认。

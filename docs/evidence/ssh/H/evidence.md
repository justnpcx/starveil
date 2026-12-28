# H 段证据：一期收口、全量复扫、真机清单与发版（flag 开）

- 基线 SHA：`8e45ffd58144ec6e2abb206fd6963df8d0af2ab7`（G 段 PR #197 合并后的 `origin/main`）
- 分支：`feat/ssh-h`
- PR：`https://github.com/justnpcx/starveil/pull/198`（首行 `基线 SHA: 8e45ffd58144ec6e2abb206fd6963df8d0af2ab7`；CI build+unit 结果见 PR 检查）
- 版本：versionName 1.0.16 / versionCode 10016（基线 1.0.15 → patch+1）
- 日期：2026-12-28（UTC）
- flag 状态：提交时 `SSH_FEATURE_ENABLED = true`（`app/src/main/java/com/justnpcx/starveil/SshFeatureFlag.kt:10`）
- 工作树：`/root/starveil-h`
- 证据目录：`docs/evidence/ssh/H/`（5 张 Fire TV 截图、7 份 UI XML 日志）

## 0. 验证环境与工具

- 设备：Fire TV Stick 4K Max（2 代），型号 `AFTKRT`，Android 11 / API 30，`getconf PAGE_SIZE = 4096`；按用户要求所有验证优先使用 Fire TV。
- 显示：1920×1080 / 320dpi，设备 en 区域；正式版 `com.justnpcx.starveil` 保留未动，验证包 `com.justnpcx.starveil.spike`（临时 debug `applicationIdSuffix`，flag=true）验后已卸载（`pm list packages | grep starveil` 仅剩正式版）。
- 平台限制：Fire TV 无生物识别硬件、无 `CONFIRM_DEVICE_CREDENTIAL` 可解析 Activity；主机编辑页录入测试主机时 Fire TV 软键盘与焦点切换耗时且 `input text` 易丢字，未在 Fire TV 上完成建主机→终端会话（终端/设置路由由静态接线 + Robolectric 帧测试覆盖，真机终端完整帧列入 H-2「待真机」）。
- 16KB 页环境：本机无 `/dev/kvm`，`/opt/android-sdk` 无 emulator 与 system-images，无法启动 16KB 页模拟器；Fire TV 页大小 4096，不属于 16KB 页设备。已用 `zipalign -c -P 16 -v 4` 与 ELF `PT_LOAD` 对齐检查替代，真机安装运行列偏差。
- 校验任务：`checkTranslations` 12 modules / 2,070 strings 全部有译文；`uiTokenCheck` 14 文件现有 dp 债均在基线内、无字面颜色；`motionTokenCheck` 107 文件全部使用 Motion；`scripts/leak-scan.sh` clean。
- 构建：`:app:assembleDebug`（Fire TV spike 验证包）、`:app:assembleRelease`（基线 `/root/starveil-s0` @ `8e45ffd5` 与 H 段 flag-on 各一次）均 BUILD SUCCESSFUL；未新增任何依赖（`feature/ssh/build.gradle.kts`、`gradle/libs.versions.toml` 无变更）。

## 1. 验收逐条对账

### [H-1] 全量复扫：SSH 全部表面逐项结论、无死按钮/死路由、flag 开 Hub 顺序与全路由可达

#### 1.1 复扫分母（SSH 全部表面逐项结论）

| # | 表面 | 结论 | 证据 |
|---|---|---|---|
| 1 | Hub「远程工具」组（flag 开） | Remote tools 置首，组内两行依次为 SSH terminal、Encrypted sync；副行三态（无主机/有主机/有活跃会话）沿用 D-5；下方 Diagnostic tools 与 App 两组行序与基线 `8e45ffd5` 一致，无增删改序 | Fire TV `screenshots/hub-flag-on-firetvm.png`、`logs/hub-flag-on-firetvm.xml`；`SshHubFlagTest`（flag on 顺序/副行）、`D1HubSpacingTest`、`HubRowReadabilityTest` |
| 2 | 主机列表 `ssh/hosts` | 空态（No hosts yet + 说明 + Add host/New group）、Key vault 入口、分组头点按/长按均打开组菜单（本轮修复点按死按钮）、主机行点按连接/长按编辑删除复制地址、重复三元组警告、恢复横幅、搜索清空、顶栏菜单（Keep-alive & background、Help）全部有处理器；三语完整；大字号 1.3 测试通过 | Fire TV `screenshots/hosts-flag-on-firetvm.png`、`logs/hosts-flag-on-firetvm.xml`；`HostListScreenTest`（含新增 `tap group header opens rename and delete menu`）、`HostListLogicTest` |
| 3 | 主机编辑 `ssh/edit`、`ssh/edit/{hostUuid}` | Name/Address/Port/Username 校验错误态、路由三段控件（第三项 Specific node 禁用且不可点击）、登录方式弹层（密码/密码+2FA/密钥、无密钥空态、密钥联动）、密码保存/同步开关联动、分组选择、保存；无死按钮；三语完整；1.3 大字号测试通过 | Fire TV `logs/host-edit-flag-on-firetvm.xml`（路由/禁用提示/登录方式可见）；`HostEditScreenTest`（含路由禁用 `assertHasNoClickAction`、1.3 字号） |
| 4 | 密钥库 `ssh/keyvault` | 空态（No keys yet + Generate/Import）、列表/详情、生成/导入/导出、删除确认、生物识别门禁、密钥使用开关；三语完整 | Fire TV `logs/keyvault-flag-on-firetvm.xml`；`KeyvaultScreenTest` |
| 5 | 终端 `ssh/terminal/{hostUuid}` | CONNECTING/CONNECTED/RECONNECTING/SUSPENDED/RETAINED/FAILED/RESTORED 全态、HostKeyMismatch 红页、顶栏（返回/断开/命令/字号/设置/更多）、引导行与关闭、链接弹层、命令面板、字号面板、会话面板、粘贴警告、断开/结束确认、会话上限、OSC 52 提示；键栏三预设、翻页圆点、sticky Ctrl/Alt、长按重复、上滑二键；终端与键栏强制 LTR（本轮新增 `CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr)`）；翻页圆点 `contentDescription` 本轮改为三语资源 `ssh_keybar_page`；键名 `^C` 读 `Ctrl+C`、Ctrl 武装 `stateDescription` 播报已具备；空/异常态由状态帧测试覆盖 | 代码：`SshTerminalScreen.kt`、`terminal/TerminalKeyBar.kt`、`terminal/TerminalPageChrome.kt`；`TerminalChromeTest`、`TerminalKeyBarTest`、`KeybarModelTest`、`SshStateFramesTest`、`SshHostKeyFramesTest`、`SshCommandsSheetTest`、`Osc52PolicyTest`、`ClipboardSensitiveTest`、`FontSizeSheetTest`、`TerminalPasteTest`、`SshScreensZhHantTest` |
| 6 | 终端设置 `ssh/settings/{hostUuid}` | 键栏预设（标准/tmux/极简）、^B 常驻、Alt 开关、字号、字体族固定 JetBrains Mono（信息行无点击）、其它开关；全部有处理器；三语完整 | `TerminalSettingsScreen.kt`；`SshSwitchRow` 语义修复后 `HostEditScreenTest`/`SyncScreenTest`/`KeyvaultScreenTest` 回归通过 |
| 7 | 保活与后台 `ssh/keepalive?hostUuid=` | 通知状态/设置/Recheck、App keep-alive 说明、诚实限制、vivo 后台清单（电池白名单 Open/Recheck）；Fire TV 实测可打开且无死按钮 | Fire TV `screenshots/keepalive-flag-on-firetvm.png`、`logs/keepalive-flag-on-firetvm.xml` |
| 8 | 帮助 `ssh/help?hostUuid=` | 保活/服务端持久化(tmux/screen)/登录验证/转发禁用/WebDAV 说明分节完整，Fire TV 实测可打开 | Fire TV `screenshots/help-flag-on-firetvm.png`、`logs/help-flag-on-firetvm.xml` |
| 9 | 同步 `ssh/sync` | 未设置态（设置同步口令）、已设置/锁定态、WebDAV 组（URL/用户名/口令三行、Test connection、Sync now、Auto sync 默认关、路由明示、脚注）、设备列表/吊销、冲突合并报告、恢复密钥/改口令、强制拉取/强制上传/清理全部旧版本、暂停警告卡；三语完整；G 段全部流程测试回归通过 | Fire TV `screenshots/sync-flag-on-firetvm.png`、`logs/sync-flag-on-firetvm.xml`；`SyncScreenTest`、`SyncBadgeTest`、`WebdavSectionTest`、G 段 50 例 |
| 10 | 占位页 `Placeholders.kt` | `SyncPlaceholderScreen`/`TerminalSettingsPlaceholderScreen` 未在 NavHost 注册，无路由指向，仅 `PlaceholdersTest` 引用；`ssh_placeholder_help_title` 被帮助页作分节标题复用；不构成死路由（无入口），记录为可清理死代码 | `Placeholders.kt`、`PlaceholdersTest`、`StarveilNavHost.kt` 路由表 |
| 11 | 通知权限横幅/引导/对话框 | 保活页通知权限横幅（Notification settings/Recheck）已接系统设置；终端对话框与提示均有按钮处理器；无 `TODO`/`FIXME`/`not implemented` | `SshKeepAliveScreen.kt`、`SshInteractionDialogs.kt`、`SshTerminalScreen.kt`；全仓 grep 无命中 |

#### 1.2 死按钮/死路由核对与本轮修复

- 静态核对全部 `onClick` / `onLongClick` / `onCheckedChange` / NavHost 回调：所有 SSH 导航回调均已接线（Hub→Hosts/Sync；Hosts→Edit/Keyvault/Terminal/Keepalive/Help；Edit→Keyvault；Terminal→Settings/Help；Settings→Keepalive/Help）。
- 修复 1（死按钮）：`HostListScreen.kt` 分组头 `GroupHeaderRow(onClick = {})` 点按无反应；改为与长按相同的打开分组菜单逻辑，并新增 `HostListScreenTest.tap group header opens rename and delete menu`。
- 修复 2（读屏语义）：`SshComponents.kt` `SshSwitchRow` 由 `clickable(role = Role.Switch)` 改为 `toggleable(value, role = Role.Switch, onValueChange)`，读屏可播报开关状态；`SshRouteSegmented` 改为 `selectableGroup()` + 选项 `selectable(selected, role = Role.RadioButton)`，禁用第三项保留 RadioButton/Selected/Disabled 语义但无 OnClick action。
- 修复 3（本地化）：`TerminalKeyBar.kt` 翻页圆点硬编码 `"page ${index + 1}"` 改为 `stringResource(R.string.ssh_keybar_page, index + 1)`，三语新增 `ssh_keybar_page`（Key page %1$d / 键栏第 %1$d 页 / 鍵欄第 %1$d 頁）。
- 修复 4（RTL）：`SshTerminalScreen.kt` 与 `terminal/TerminalKeyBar.kt` 增加强制 `LayoutDirection.Ltr` 包裹（终端与键栏在 RTL 语言下不镜像）；`NavRtlTest`/`NavBarRtlTest` 回归通过。
- 其余 `onClick = null` 均为信息行或由整行拥有点击的开关（Sync 默认/本机行、字体族行、`StarveilSwitch(onCheckedChange = null)`），非死按钮。
- Hub 诊断工具与功能与系统两组：基线 `8e45ffd5` 至 H 期间无他人增删 Hub 行（`git fetch` 后 `origin/main == 8e45ffd5`），本轮未改这两组，差异为空。

#### 1.3 flag 开 Fire TV 实测

- 验证包：`com.justnpcx.starveil.spike`（debug + 临时 `applicationIdSuffix = ".spike"`，flag=true），Fire TV 50.118 安装运行；验后卸载并恢复 `app/build.gradle.kts`。
- Hub：`REMOTE TOOLS` 置首，`SSH terminal`（副行 `Add your first host`）在上、`Encrypted sync`（副行 `Not set`）在下，随后 `DIAGNOSTIC TOOLS`（Diagnostics/Connections/Logs/Export full bundle）；见 `screenshots/hub-flag-on-firetvm.png` 与 `logs/hub-flag-on-firetvm.xml`。
- 路由可达：SSH hosts（空态 + Key vault 入口 + Add host/New group）、Host edit（新主机）、Key vault（空态）、Encrypted sync（未设置 + WebDAV 组）、Host list ⋯ 菜单 → Keep-alive & background、Help 均实测打开；截图/日志见 `screenshots/`、`logs/`。
- 未在 Fire TV 实跑：Terminal/TerminalSettings（需先建主机并真实连接），由代码接线与 Robolectric 帧测试覆盖，终端完整帧列 H-2「待真机」。

### [H-2] 真机验收清单（用户 vivo 逐项终判；截图不入仓；终判前全部标「待真机」）

| # | 屏幕/状态 | 预期 | 状态 |
|---|---|---|---|
| 1 | 终端完整帧（中文组合 + 键栏 + 候选栏共存） | 输入中文拼音时候选栏出现且键栏不被挤出/遮挡，上屏文本正确，终端可滚动 | 待真机 |
| 2 | 三输入法红线格 | 按网盘 `S0b-IME-checklist.md` 三输入法红线格逐格通过（组合、上屏、删除、候选、英文/数字切换、回车） | 待真机 |
| 3 | 后台/锁屏保活（含 1 小时） | 锁屏/后台 1 小时内连接保持或按退避自动重连，通知与 tmux 会话状态符合帮助说明 | 待真机 |
| 4 | KS 阻断预检与存量杀断 | KS 阻断且代理未起时连接前明确阻断、零拨号；开启 KS 时存量会话被断开并有明示 | 待真机 |
| 5 | 指纹变更红色页 | 设备指纹/主机密钥变更后进入 HostKeyMismatch 红色页，不自动信任，需用户确认 | 待真机 |
| 6 | OSC 52 逐主机 | 每台主机独立开关/策略生效，远端写剪贴板与本地复制互不影响，超限有提示 | 待真机 |
| 7 | WebDAV 同步 | 真机配置 https WebDAV、测试连接、同步/合并/暂停/恢复/吊销全流程与文案符合 G 段 | 待真机 |
| 8 | 密钥库生物识别 | 生成/导入密钥、生物识别解锁/查看、失败回退与锁定态符合预期 | 待真机 |
| 9 | Argon2 解锁耗时 | 同步口令/密钥库解锁在目标机上耗时在可接受范围且不 ANR（记录实测 ms） | 待真机 |

说明：Fire TV 无生物识别/设备凭据且软键盘与焦点限制已知，以上 9 项均需用户 vivo 真机终判；未终判前不宣称通过。

### [H-3] 发版核对（版本/CHANGELOG/README/About/tag/三 ABI 体积/16KB）

| 项 | 结果 | 证据 |
|---|---|---|
| flag 翻 true | `SshFeatureFlag.kt` `SSH_FEATURE_ENABLED = true`；`SshHubFlagTest` 改为断言 true 并通过 | `SshFeatureFlag.kt:10`、`SshHubFlagTest` |
| versionName / versionCode | `app/build.gradle.kts` `appVersionName = "1.0.16"`；`aapt dump badging` 实测 `versionCode='10016' versionName='1.0.16'` | `app/build.gradle.kts`、aapt 输出 |
| CHANGELOG | 新增 `## [1.0.16] — 2026-12-28`：SSH 终端默认开启、中文直输、保活重连 tmux、密钥库、加密同步 P0+P1 | `CHANGELOG.md` |
| README 中英同步 | 两文件版本行更新 1.0.16；特性/Features 仅新增 SSH 终端 4 条（中文直输/保活重连/密钥库/加密同步），未改截图资产与截图注记 | `README.md`、`README.en.md` |
| About 归属复核 | 三语 `about_licences_body` 补充 `Google Tink (Apache-2.0)`；SSH 依赖均为 Apache-2.0/MIT/BSD/ISC/BSL-1.0/OFL 1.1，无 GPL 新组件；`assets/licenses/` 12 份全文 + `third_party/termlib/LICENSE` + `PATCHES.md` 在位；无新增依赖 | `app/src/main/res/values*/strings.xml`、`app/src/main/assets/licenses/`、`third_party/termlib/` |
| tag 计划 | 远端 `git ls-remote --tags` 确认无 `v1.0.16`（H 开工与发版前各核对一次）；合并后 tag 钉 bump merge commit `v1.0.16` | `git ls-remote --tags` 输出 |
| 三 ABI 体积（压缩增量，同 S0 口径） | arm64-v8a 38,959,104 → 40,008,012 B（+1,048,908 B = +1.000 MiB）；armeabi-v7a 38,925,382 → 39,974,534 B（+1,049,152 B = +1.001 MiB）；x86_64 40,488,037 → 41,537,037 B（+1,049,000 B = +1.000 MiB）；均 ≤4 MiB/ABI | `/root/starveil-s0` 与 `/root/starveil-h` release APK |
| 三 ABI 体积（未压缩增量） | arm64-v8a 94,471,543 → 95,520,458 B（+1,048,915 B = +1.000 MiB）；armeabi-v7a 87,887,203 → 88,936,122 B（+1,048,919 B = +1.000 MiB）；x86_64 98,058,111 → 99,107,034 B（+1,048,923 B = +1.000 MiB） | 同上（zip entry file_size 求和） |
| 16KB 对齐 | 3 个 release APK `zipalign -c -P 16 -v 4` 均 exit 0；ELF `PT_LOAD` 对齐 arm64-v8a/x86_64 全部 0x4000（16KB），armeabi-v7a `libbox.so` 0x1000（32 位不受 16KB 页约束） | zipalign / readelf 输出 |
| 16KB 页安装运行 | 未执行：本机无 `/dev/kvm` 且 SDK 无 emulator/system-images，Fire TV 页大小 4096；已做 16KB 对齐检查，真实 16KB 设备/模拟器安装运行列偏差与后续项 | 环境检查输出 |
| 资产 | 合并后生成 3 个 release APK 改名 `starveil-v1.0.16-<abi>.apk` + `SHA256SUMS` 并创建 GitHub Release（CI build+unit 双绿后） | 发版步骤记录（待合并后补） |

### [H-4] §回验清单销账

| 回验项 | 来源 | 销账段 | 结论 |
|---|---|---|---|
| Hub 副行 M 会话计数三态 | A-1 | D-5 | 已销账（D 段 `d5_hub_*` 三态截图 + DAO 口径） |
| 主机行点按真连接 | A-3 占位 | D-5 | 已销账（D 段主机行点按进入真实连接） |
| 删除墓碑传播语义 | A-4 | F-3 + G-5 | 已销账（F 段信封 + G 段 `G5 tombstone propagates via WebDAV and stays after ack`） |
| 登录方式密钥联动完整版 | A 最小子集 | E-4 | 已销账（E 段 `[E-4]` 回归；`HostEditScreenTest` 本轮复跑通过） |
| 连接状态机全态 UI | B | C-6 | 已销账（C 段 `[C-6]` 状态帧；`SshStateFramesTest` 本轮回归通过） |
| IME 红线格真机 | S0b | C 段开工门 + C-2 | 代码侧已销账（C-2 中文直输/Raw 两态）；vivo 真机红线格仍列 H-2「待真机」，未宣称通过 |
| 存量指定节点可连 | 一期阻断 | I-1（二期） | 未销账：二期 I 段未触发（触发条件未满足，停 H 交付报告） |
| Hub 同步行占位→真页 | A 段占位 | F | 已销账（F 段同步页真实页面 + G 段 WebDAV；Fire TV 本轮 `sync-flag-on-firetvm.png`） |
| 保活/帮助占位页 | A 段菜单 | B/C | 已销账（B 段保活页 + 帮助页；Fire TV 本轮实测可达） |
| OSC 52 双入口同步 | A/C 段 | D-4 | 已销账（D 段双向同步截图/UI dump） |
| F 段 WebDAV 依赖项（inflight 对账/跨通道/T2 重拉/旧 head 槽位） | F-3/F-4 | G-5 | 已销账（G 段 `WebdavSyncServiceTest`/`WebdavPausedRetentionTest` 覆盖） |

## 2. 偏差与声明

1. **16KB 页安装运行未执行**：无 KVM/模拟器/16KB 设备，仅完成 zipalign 16KB 与 ELF 16KB 对齐检查；不宣称已在 16KB 页设备运行。
2. **Fire TV 未建主机进终端**：受 Fire TV 软键盘/焦点限制，Terminal/TerminalSettings 路由未在 Fire TV 实跑；由静态接线与 Robolectric 测试覆盖，终端完整帧列 H-2 待真机。
3. **终端与键栏强制 LTR**：以 Compose `LocalLayoutDirection` 包裹实现，Robolectric 侧无专门 RTL 断言，真机 RTL 语言下视觉复核列待真机（H-2 可附带）。
4. **占位页死代码**：`Placeholders.kt` 两个占位屏无路由入口、仅测试引用，保留不删（避免扩大本轮改动面），已在 H-1 表中记录。
5. **G 段/既有 golden 截图**：测试运行会改写 `docs/evidence/ssh/A/screenshots`、`docs/recordings` 既有 PNG，已按惯例 `git checkout -- docs/` 还原，仅提交 `docs/evidence/ssh/H/` 新增证据。
6. **二期 I–M 未启动**：触发条件 ①H 已发版 ②用户真机清单终判 ③用户明示开二期 均未同时满足，停在 H 交付报告。

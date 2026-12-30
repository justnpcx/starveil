# z71 合并整改 H 段证据（1.0.22-h）

- 基线：`c15448df207fa73b404109b1dda5bed2aa156a3b`（PR #211 合并后的 main）
- 分支：`feat/1.0.22-h`
- 证据目录：`docs/recordings/1.0.22-h-20261229/`
- 范围：H1 终端 accent 随五主题、H2 SFTP 目录/文件重命名删除入口、H3 场景删除图标换自有线图标并清零 Material 实心图标。
- 所有验收项均为二值（过/不过）；行为/量测项由 Robolectric Compose 语义与像素测试覆盖，截图为辅助证据。

## 1. H1 验收项映射

| 验收项 | 结论 | 行为/量测断言（测试名） | 证据截图 |
| --- | --- | --- | --- |
| H1-1 终端 accent 随五主题：光标、键栏指示点、SFTP 进度、Forward 选中段全部读主题 accent token | 过 | `TerminalAccentH1Test > terminal accent roles follow all five themes in every scheme`：`light`/`dark`/`pureblack` 三套终端方案 × `ThemeColor.entries` 五主题逐一断言 `colors.accent/prompt == outer.accent`、`accentSolid == outer.accentSolid`、`accentStrong == outer.accentStrong`、`onAccent == outer.onAccent`、`composeOverlayBg == outer.accentSolid`、`keyArmedBg == outer.accentStrong`、`selectionBg == outer.accent.copy(alpha = TerminalAlphas.selection)`，每套方案五主题产生 5 个互异 accent。`TerminalAccentH1Test > scheme tables derive their resting accent from palette tokens not mist hex`：静态断言四处调用点仍读 `colors.accent`/`colors.composeOverlayBg`：`SshTerminalScreen.kt:1341 cursorColor = colors.accent`、`SshTerminalScreen.kt:1342 composeOverlayColor = colors.composeOverlayBg`、`TerminalKeyBar.kt:275 if (active) colors.accent else colors.muted`、`ForwardScreen.kt:623 if (selected) colors.accent else colors.card`、`SftpScreen.kt:352,361 color = colors.accent`（SFTP `LinearProgressIndicator`）。 | `h1-sftp-progress-transfer-1.0-zh-Hans-ltr-light-inkblue.png`、`h1-sftp-progress-transfer-1.0-zh-Hans-ltr-light-mistpurple.png`、`h1-sftp-progress-transfer-1.0-zh-Hans-ltr-light-mossgreen.png`、`h1-sftp-progress-transfer-1.0-zh-Hans-ltr-light-clay.png`、`h1-sftp-progress-transfer-1.0-zh-Hans-ltr-light-graphite.png`、`h1-sftp-progress-transfer-1.0-en-ltr-dark-inkblue.png`、`h1-sftp-progress-transfer-1.0-zh-Hant-ltr-black-clay.png`、`h1-sftp-progress-transfer-1.0-zh-Hans-rtl-light-mossgreen.png` |
| H1-2 同类扫写死雾紫 hex 与 `Color(0x…)` accent | 过 | `TerminalAccentH1Test > scheme tables derive their resting accent from palette tokens not mist hex`：`TerminalTheme.kt` 中 `hexFFB3A6D9`/`hexFF6941C6`/`0x40B3A6D9`/`0x406941C6` 命中 0；`feature/ssh/src/main` 的 `Color(0x…)` 与 `0xFFxxxxxx` 命中 0；`DarkTerminal`/`LightTerminal` 的 `prompt/accent/accentSolid/accentStrong/onAccent/selectionBg/composeOverlayBg/keyArmedBg` 全部改读 `DarkPalette`/`LightPalette` token，`ProvideTerminalTheme` 再经 `withAccent(outer)` 覆盖为当前五主题值；`PaletteHex` 中因此失效的两个雾紫常量 `hexFFB3A6D9`、`hexFF6941C6` 已删除。 | 同上 |
| H1-3 切换主题已打开终端页即时变色不断连 | 过 | `TerminalAccentH1Test > switching theme recolors the open terminal accent in place without resetting state`：`StarveilTheme(themeColor)` 由 `INK_BLUE` 切到 `CLAY`，`ProvideTerminalTheme("dark")` 内读取的 `colors.accent` 与 `colors.prompt` 即时变为新主题 accent；`remember { Any() }` 页面状态 token 切换前后 `assertSame`，证明只重组不重建页面（会话连接由 ViewModel/连接管理器持有，不受重组影响）。 | 五主题 `h1-sftp-progress-*` 对比可见进度条与按钮随主题变色 |

## 2. H2 验收项映射

| 验收项 | 结论 | 行为/量测断言（测试名） | 证据截图 |
| --- | --- | --- | --- |
| H2-1 长按与行尾 ⋮ 均出菜单（打开/重命名/删除） | 过 | `SftpScreenTest > long press opens the action menu for folders and files`：长按目录行弹出菜单含 `ssh-sftp-action-open`/`-rename`/`-delete`，点打开回调 `onEnter`；长按文件行弹出菜单含 `-download`/`-rename`/`-delete`。`SftpScreenTest > row end more button opens the action menu for folders and files`：点击目录/文件行尾 `⋮`（`ssh-sftp-action-<name>`）同样弹出对应菜单。实现：`SftpEntryRow` 改 `combinedClickable(onClick, onLongClick = onAction)`，行尾统一 `StarveilIconAction(icon = StarveilIcons.More)`；目录菜单 = 打开/重命名/删除，文件菜单 = 下载/重命名/删除（文件无直接打开语义，沿用既有下载文案）。 | `h2-sftp-folder-menu-1.0-zh-Hans-ltr-dark-inkblue.png`、`h2-sftp-file-menu-1.0-en-ltr-light-clay.png`、`h2-sftp-folder-menu-1.0-zh-Hant-ltr-black-graphite.png`、`h2-sftp-folder-menu-1.0-zh-Hans-rtl-light-inkblue.png` |
| H2-2 重命名预填现名、删除二次确认，三语文案沿用 | 过 | `SftpScreenTest > rename prompt starts from the current entry name`：`renameInitialName(entry) == entry.name`，`SftpScreenContent` 以 `mutableStateOf(renameInitialName(entry))` 预填并回传 `onRename(entry, name)`；预填对话框实测截图 `h2-sftp-rename-prefill-*`（输入框显示现名 `logs`）。`SftpScreenTest > folder delete asks for confirmation and cancel keeps it`：目录删除先弹二次确认并显示完整远端路径 `/tmp/docs`，取消不删除，再确认才回调 `onDelete`；既有 `delete confirmation names the full remote path`（文件）继续通过。新增 `ssh_sftp_action_open` 三语（en `Open` / zh-CN `打开` / zh-Hant `開啟`），其余文案沿用既有三语资源。 | `h2-sftp-rename-prefill-1.0-zh-Hans-ltr-dark-inkblue.png`、`h2-sftp-delete-confirm-1.0-zh-Hans-ltr-dark-inkblue.png` |
| H2-3 成功刷新+snackbar，失败报因不静默 | 过 | `SftpScreenTest > success notice renders in the snackbar`：`SnackbarHostState` 收到 `ssh_sftp_notice_renamed` 后 `StarveilSnackbarHost` 渲染该文案；`SftpScreenTest > failure reason is shown inline`：`actionError = PERMISSION_DENIED("/tmp/locked")` 时 `ssh-sftp-error` 卡片显示含路径的错误原因。`SftpScreen.kt` 将 6 种 `SftpNotice` 从 Toast 改为页面 snackbar（`snackbar.currentSnackbarData?.dismiss()` + `showSnackbar`）；`SftpViewModel.runOp` 成功发 `RENAMED`/`DELETED` 通知、`finally` 中 `refresh()` 刷新列表，失败写入 `actionError` 并同样刷新。 | `h2-sftp-rename-snackbar-1.0-zh-Hans-ltr-light-mossgreen.png` |

## 3. H3 验收项映射

| 验收项 | 结论 | 行为/量测断言（测试名） | 证据截图 |
| --- | --- | --- | --- |
| H3-1 场景删除图标换自有线图标（24 viewport、stroke 1.5、容器 20dp、语义红 token）；全 App grep Material 实心图标，豁免仅底栏选中态 | 过 | `ScenesDeleteIconH3Test > scene delete icon is the line icon at 20dp with semantic red`：`StarveilIcons.Delete.viewportWidth/Height == 24f`、全部路径 `strokeLineWidth == 1.5f`；渲染 `ScenesScreen` 后 `scene-delete-icon-1` 边界 20×20dp；源码断言 `imageVector = StarveilIcons.Delete`、`tint = StarveilColors.err`、`StarveilSpacing.glyph20` 且无 `Icons.Filled.Delete`。`ScenesDeleteIconH3Test > no material filled icon remains in the app`：扫描 `app/src/main`、`feature/**/src/main`、`core/ui/src/main` 的 `.kt`，`androidx.compose.material.icons` import 与 `Icons.(Filled/Rounded/Default/Outlined/TwoTone/Sharp/AutoMirrored)` 命中 0；底栏选中态豁免名单当前无实际命中（全 App 已清零）。 | `h3-scenes-delete-icon-1.0-zh-Hans-ltr-light-inkblue.png`、`h3-scenes-delete-icon-1.0-en-ltr-dark-inkblue.png`、`h3-scenes-delete-icon-1.0-zh-Hant-ltr-black-clay.png`、`h3-scenes-delete-icon-1.0-zh-Hans-rtl-light-mossgreen.png` |

## 4. 截图索引

| 文件 | 面 | 状态 | fontScale | locale | 方向 | 主题 | 生成测试 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `h1-sftp-progress-transfer-1.0-zh-Hans-ltr-light-inkblue.png` | SFTP 传输进度 | 50% 上传 | 1.0 | zh-Hans | ltr | light / ink-blue | `TerminalAccentH1Test` |
| `h1-sftp-progress-transfer-1.0-zh-Hans-ltr-light-mistpurple.png` | SFTP 传输进度 | 50% 上传 | 1.0 | zh-Hans | ltr | light / mist-purple | `TerminalAccentH1Test` |
| `h1-sftp-progress-transfer-1.0-zh-Hans-ltr-light-mossgreen.png` | SFTP 传输进度 | 50% 上传 | 1.0 | zh-Hans | ltr | light / moss-green | `TerminalAccentH1Test` |
| `h1-sftp-progress-transfer-1.0-zh-Hans-ltr-light-clay.png` | SFTP 传输进度 | 50% 上传 | 1.0 | zh-Hans | ltr | light / clay | `TerminalAccentH1Test` |
| `h1-sftp-progress-transfer-1.0-zh-Hans-ltr-light-graphite.png` | SFTP 传输进度 | 50% 上传 | 1.0 | zh-Hans | ltr | light / graphite | `TerminalAccentH1Test` |
| `h1-sftp-progress-transfer-1.0-en-ltr-dark-inkblue.png` | SFTP 传输进度 | 50% 上传 | 1.0 | en | ltr | dark / ink-blue | `TerminalAccentH1Test` |
| `h1-sftp-progress-transfer-1.0-zh-Hant-ltr-black-clay.png` | SFTP 传输进度 | 50% 上传 | 1.0 | zh-Hant | ltr | pure black / clay | `TerminalAccentH1Test` |
| `h1-sftp-progress-transfer-1.0-zh-Hans-rtl-light-mossgreen.png` | SFTP 传输进度 | 强制 RTL | 1.0 | zh-Hans | rtl | light / moss-green | `TerminalAccentH1Test` |
| `h2-sftp-folder-menu-1.0-zh-Hans-ltr-dark-inkblue.png` | SFTP 目录行菜单 | 长按/⋮ 菜单 | 1.0 | zh-Hans | ltr | dark / ink-blue | `SftpH2CaptureTest` |
| `h2-sftp-rename-prefill-1.0-zh-Hans-ltr-dark-inkblue.png` | SFTP 重命名对话框 | 预填现名 | 1.0 | zh-Hans | ltr | dark / ink-blue | `SftpH2CaptureTest` |
| `h2-sftp-delete-confirm-1.0-zh-Hans-ltr-dark-inkblue.png` | SFTP 删除二次确认 | 完整远端路径 | 1.0 | zh-Hans | ltr | dark / ink-blue | `SftpH2CaptureTest` |
| `h2-sftp-rename-snackbar-1.0-zh-Hans-ltr-light-mossgreen.png` | SFTP 成功 snackbar | 已重命名 | 1.0 | zh-Hans | ltr | light / moss-green | `SftpH2CaptureTest` |
| `h2-sftp-file-menu-1.0-en-ltr-light-clay.png` | SFTP 文件行菜单 | 下载/重命名/删除 | 1.0 | en | ltr | light / clay | `SftpH2CaptureTest` |
| `h2-sftp-folder-menu-1.0-zh-Hant-ltr-black-graphite.png` | SFTP 目录行菜单 | 长按/⋮ 菜单 | 1.0 | zh-Hant | ltr | pure black / graphite | `SftpH2CaptureTest` |
| `h2-sftp-folder-menu-1.0-zh-Hans-rtl-light-inkblue.png` | SFTP 目录行菜单 | 强制 RTL | 1.0 | zh-Hans | rtl | light / ink-blue | `SftpH2CaptureTest` |
| `h3-scenes-delete-icon-1.0-zh-Hans-ltr-light-inkblue.png` | 场景卡片删除图标 | 默认 | 1.0 | zh-Hans | ltr | light / ink-blue | `ScenesDeleteIconH3Test` |
| `h3-scenes-delete-icon-1.0-en-ltr-dark-inkblue.png` | 场景卡片删除图标 | 默认 | 1.0 | en | ltr | dark / ink-blue | `ScenesDeleteIconH3Test` |
| `h3-scenes-delete-icon-1.0-zh-Hant-ltr-black-clay.png` | 场景卡片删除图标 | 默认 | 1.0 | zh-Hant | ltr | pure black / clay | `ScenesDeleteIconH3Test` |
| `h3-scenes-delete-icon-1.0-zh-Hans-rtl-light-mossgreen.png` | 场景卡片删除图标 | 强制 RTL | 1.0 | zh-Hans | rtl | light / moss-green | `ScenesDeleteIconH3Test` |

## 5. 同类扫分母对账

### 5.1 H1 终端 accent

- 写死 accent hex：`feature/ssh/src/main` 全部 `.kt` 中 `Color(0x…)` / `0xFFxxxxxx` 命中 **0**（grep 复核）；`TerminalTheme.kt` 中 `prompt/accent/accentSolid/accentStrong/onAccent/selectionBg/composeOverlayBg/keyArmedBg` 共 21 处字段定义全部改读 `DarkPalette`/`LightPalette` token（3 套方案 + `withAccent(outer)` + `asStarveilPalette` 映射）；原 `Color(0x40B3A6D9)`、`Color(0x406941C6)` 已删，改 `outer.accent.copy(alpha = TerminalAlphas.selection)`（`TerminalAlphas.selection = 0.25f`）。`PaletteHex.kt` 仅因此失效的 `hexFFB3A6D9`、`hexFF6941C6` 两个常量已删（32→30 个常量，`uiTokenCheck` 重复颜色 0）。
- 主题 accent 使用点：`SshTerminalScreen.kt:1341`（光标 `cursorColor`）、`SshTerminalScreen.kt:1342`（compose overlay）、`TerminalKeyBar.kt:275`（键栏指示点）、`TerminalKeyBar.kt:411`（armed 键 `keyArmedBg`）、`ForwardScreen.kt:623/635`（Forward 选中段）、`SftpScreen.kt:352/361`（SFTP 进度条）、`SshTerminalScreen.kt:1126` / `SshFields.kt:116` / `SshSearchField.kt:80`（输入框光标 `StarveilColors.accent`）。全部经 `ProvideTerminalTheme` 内的 `withAccent(outer)` 或 `LocalStarveilPalette` 读取，无豁免。

### 5.2 H2 SFTP 菜单

- SFTP 列表行仅 `SftpEntryRow` 一处（目录/文件两类）：两类的长按（`combinedClickable(onLongClick = onAction)`）与行尾 `⋮`（`StarveilIconAction(StarveilIcons.More)`，`testTag = ssh-sftp-action-<name>`）均打开同一动作对话框；菜单项 4 个 tag：`ssh-sftp-action-open`（目录）、`ssh-sftp-action-download`（文件）、`ssh-sftp-action-rename`、`ssh-sftp-action-delete`，无遗留旧 `StarveilTextAction("Actions")` 入口。
- 通知反馈：`SftpNotice` 6 项（UPLOAD_DONE/DOWNLOAD_DONE/CANCELLED/DELETED/RENAMED/MKDIR_DONE）全部由 Toast 改为 `SnackbarHostState` + `StarveilSnackbarHost`（页面底部 `ssh-sftp-snackbar`）；失败原因沿用 `state.actionError` → `ssh-sftp-error` 内联卡片；`SftpViewModel.runOp` 成功发通知、`finally` 刷新、失败写 `actionError`。豁免：无。

### 5.3 H3 Material 实心图标

- 扫描范围 `app/src/main`、`feature/**/src/main`、`core/ui/src/main` 的 `.kt`：`androidx.compose.material.icons` import **0**、`Icons.(Filled|Rounded|Default|Outlined|TwoTone|Sharp|AutoMirrored)` 命中 **0**（H 段前 3 个文件 4 处 import：`ScenesScreen.kt` 的 `Icons/Add/Delete`、`ProfilesScreen.kt` 的 `Icons/Refresh/Delete/Close`、`RulesSecondaryScreens.kt` 的 `Add`，其中仅 `ScenesScreen.kt:533 Icons.Filled.Delete` 为实际调用，其余为未用 import；已全部删除）。
- 场景删除：`ScenesScreen.kt:532` `imageVector = StarveilIcons.Delete`（24 viewport，5 条路径均 `strokeLineWidth = 1.5`），容器 `StarveilSpacing.glyph20`（20dp），`tint = StarveilColors.err`（语义红，与既有删除菜单文字同 token），`testTag = scene-delete-icon-<id>`；`IconButton` 48dp 触控目标保留并带既有 focusRing。底栏选中态豁免名单当前无命中（无需豁免）。

## 6. 测试与静态检查

命令模板：`GOMAXPROCS=2 ./gradlew --no-daemon --max-workers=1 -Dorg.gradle.jvmargs="-Xmx1536m -Dfile.encoding=UTF-8 -XX:+UseParallelGC" -Dkotlin.daemon.jvmargs="-Xmx1280m" ...`

| 测试类 | 模块 | 用例数 | 通过 | 失败 |
| --- | --- | --- | --- | --- |
| `TerminalAccentH1Test`（新增） | `feature/ssh` | 7 | 7 | 0 |
| `SftpScreenTest`（新增 H2 6 例，含既有 6 例） | `feature/ssh` | 12 | 12 | 0 |
| `SftpH2CaptureTest`（新增） | `feature/ssh` | 6 | 6 | 0 |
| `ScenesDeleteIconH3Test`（新增） | `feature/rules` | 5 | 5 | 0 |

- 新增 H 段用例共 **24** 例（H1 7 + H2 12 + H3 5），全部通过。
- 受影响模块全量单测：`:core:ui:testDebugUnitTest :feature:ssh:testDebugUnitTest :feature:rules:testDebugUnitTest :feature:profiles:testDebugUnitTest` → BUILD SUCCESSFUL；合计 **972** 用例，**943** 通过，**0** 失败，**29** 跳过（SSH 既有跳过）。分模块：core/ui 182/182、feature/ssh 621（592 通过 + 29 跳过）、feature/rules 64/64、feature/profiles 105/105。
- 静态检查：`./scripts/leak-scan.sh` → `leak-scan: clean`；`checkTranslations uiTokenCheck motionTokenCheck` → `checkTranslations: 12 modules, 2289 strings, all translated`、`uiTokenCheck: 13 files with existing dp debt, all within baseline; no literal colours`、`motionTokenCheck: 132 files, all animations use Motion`。
- 测试重写的 187 个历史 docs 证据已还原，仅保留本次 H 证据目录。

## 7. §0.4 自决与新发现

- H1：`TerminalColors` 静态表仍按三套方案持有 surfaces/semantics，accent 角色默认取自 `DarkPalette`/`LightPalette` token；`ProvideTerminalTheme` 以 `withAccent(outer)` 统一覆盖为当前五主题值，因此 `terminalColorsFor(scheme)` 单独调用也不再含雾紫写死值。`selectionBg` 由原 `0x40` 透明雾紫改为 `outer.accent.copy(alpha = TerminalAlphas.selection)`（0.25f），与既有 25% 选区语义一致。
- H2：目录菜单首项为「打开」（新增 `ssh_sftp_action_open` 三语），文件菜单首项沿用既有「下载」——SFTP 文件无直接打开行为，不虚构新交互。成功通知由 Toast 改为页面底部 snackbar（`StarveilSnackbarHost`），失败仍以内联错误卡片报因。重命名对话框的文本输入框在 Robolectric 下 `AlertDialog` 不进入 idle（既有 `ForwardScreenTest` 已记录同一限制），因此预填契约由 `renameInitialName` 单测 + 实际预填对话框截图覆盖，未改生产行为。
- H3：语义红选用 `StarveilColors.err`（与场景删除菜单文字同 token；`errInk` 为 SSH 表单/状态专用），20dp 容器用既有 `StarveilSpacing.glyph20`，未新增 token。Material 图标扫描范围限 `src/main`（测试源码不参与）。
- 未新增/修改内核版本、订阅逻辑或协议实现；H1–H3 仅改 UI/主题/图标与文案资源。
- 版本说明：已在 `CHANGELOG.md` 的 `[Unreleased]` 记录 H1/H2/H3 三条英文说明（L 段发版时迁移至 `[1.0.22]` 并补三语 Release notes）。

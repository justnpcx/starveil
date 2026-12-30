# 1.0.22 J 段验收记录（P2/P3 全量清扫）

- 基线 SHA: `4a7116fbfad5c672f52f717f9d3f9eb707f46e66`
- 分支: `feat/1.0.22-j`
- 范围: J1 图标体系；J2 行为反馈补齐；J3 杂项 P2/P3
- 证据目录: `docs/recordings/1.0.22-j-20261230/`（18 张 PNG + `audit.txt`，命名 `面-状态-fontScale-locale-方向-主题`）
- 静态检查: `./scripts/leak-scan.sh` clean；`checkTranslations` 12 modules, 2304 strings, all translated（I 段 2289 + J 段新增 15 条三语字符串）；`uiTokenCheck` 12 files with existing dp debt, all within baseline; no literal colours（1 baseline entry now clean）；`motionTokenCheck` 132 files, all animations use Motion
- 审计脚本: `python3 scripts/z71-j-audit.py`（输出见 `audit.txt`，三项均 PASS）

## 验收项映射

| 验收项 | 结论 | 交互/断言测试 | 截图/脚本证据 |
| --- | --- | --- | --- |
| J1-1 图标 stroke 非 1.5 生产命中 0（豁免除外）；死图标 6 个删除证明 | 过 | `core/ui` `J1IconSystemTest.six dead icons are removed and no production call site remains`（反射 getter 33 个、无 Clock/Grid/Moon/Home/Calendar/Wave、全生产源码无 `StarveilIcons.<dead>` 调用）；`every non brand non filled glyph uses the 1_5 stroke`（排除 `Brand.Star`/`Brand.GitHub`/`StarFilled` 后逐条 VectorPath 断言 strokeLineWidth == 1.5，扫描 >50 条路径）；既有 `HubIconFTest` 通过 | 断言即证据；`audit.txt` 含容器审计 |
| J1-2 图标容器尺寸分布只剩 18/20/24（+ 声明豁免档） | 过 | `J1IconSystemTest.icon container tokens collapse to 18 20 24 plus declared exemptions`（glyph18=18、glyph20=20、iconDefaultSize/stateIconSize/addPanelGlyphSize=24、warningIconSize/chevronRowEnd/homeRefreshGlyph/sheetRefreshGlyph=20、chevronInline/sshGlyphSize/addPanelRowGlyph=18；hubIconBed=30、iconBed=40、themeCheckSize=12 豁免；旧 glyph16/22/28/36/38 在 Spacing 与生产源码命中 0） | `audit.txt`「J1-2 图标容器尺寸分布」：used tiers = {18, 20, 24}，豁免档逐项列出，RESULT PASS |
| J2-1 终端断开/粘贴失败 fixture 均有反馈截图；同步 busy 进度条 + 阶段文案截图，WebDAV 行点按有响应 | 过 | `feature/ssh` `J2TerminalFeedbackTest.disconnect confirm shows a disconnected snackbar`（点 `ssh-top-disconnect` → 确认 → snackbar 文案「已断开」+ `ssh-terminal-snackbar`）；`empty clipboard paste failure shows a snackbar instead of staying silent`（空剪贴板 → 菜单粘贴 → snackbar「剪贴板为空」）；`J2SyncBusyTest.busy state renders progress and stage and busy rows still respond`（`ssh-sync-progress` + 阶段文案「正在同步…」；点 `ssh-webdav-sync-now`/`ssh-sync-export` 均走 onBusyTap、不重复触发动作）；`busy progress exposes the stage text for force pull`（阶段文案「正在拉取远端快照…」） | `j2-terminal-disconnect-1.0-zh-Hans-ltr-light.png`、`j2-terminal-paste-empty-1.0-zh-Hans-ltr-light.png`、`j2-sync-busy-1.0-zh-Hans-ltr-light.png`、`j2-sync-busy-pull-1.0-zh-Hans-ltr-light.png` |
| J2-2 设置复制动作出现「已复制」；终端设置无死行（逐行点按清单） | 过 | `feature/settings` `J2SettingsCopyTest.copy local api token shows copied snackbar`（点 `settings-local-api-copy` → snackbar `settings_copied`「已复制」+ `settings-snackbar` + 剪贴板 == test-token）；`feature/ssh` `J2TerminalFeedbackTest.terminal settings no longer has the dead font family row and every row responds`（`ssh-settings-font-family` 不存在；9 行逐行点按：字号→字体 sheet、配色→配色对话框、键栏预设→预设对话框、^B/Alt/OSC52 为 toggleable 且可点、保活/帮助回调各 1 次、输入模式→输入模式对话框） | `j2-settings-copied-1.0-zh-Hans-ltr-light.png`、`j2-terminal-settings-rows-1.0-zh-Hans-ltr-light.png`；逐行清单见下 |
| J3-1 widget 纯黑截图与 App 纯黑同底色；命令菜单五主题抽 2 + 纯黑截图配色一致 | 过 | `app` `J3WidgetPureBlackTest.widget colours mirror the app palettes including pure black`（light/dark 与 Palette 对齐；pure black surface == `PureBlackPalette.bg` == `#000000`，其余同 dark）；`pure black widget surface matches the app pure black first frame`（真实 Glance RemoteViews 渲染 `WidgetContent`，中心像素 == App 纯黑首帧像素 == `#000000`）；`dark and light widget surfaces follow the palette`；`feature/ssh` `J3CommandMenuThemeTest` 三主题（INK_BLUE light、MOSS_GREEN dark、MIST_PURPLE pure black）长按命令行打开菜单，断言编辑/停用/删除三项存在并采样菜单表面像素 == `StarveilColors.card` | `j3-widget-pureblack-1.0-zh-Hans-ltr-pureblack.png`、`j3-widget-dark-1.0-zh-Hans-ltr-dark.png`、`j3-widget-light-1.0-zh-Hans-ltr-light.png`、`j3-app-pureblack-bg-1.0-zh-Hans-ltr-pureblack.png`、`j3-command-menu-inkblue-light-1.0-zh-Hans-ltr-light.png`、`j3-command-menu-mossgreen-dark-1.0-zh-Hans-ltr-dark.png`、`j3-command-menu-pureblack-1.0-zh-Hans-ltr-pureblack.png` |
| J3-2 SFTP 深层目录（≥5 层）面包屑自动滚至当前层可见截图；手动横滚可用 | 过 | `feature/ssh` `J3SftpBreadcrumbTest.deep breadcrumb scrolls to the current directory and can scroll back`（`/home/alice/projects/2026/demo` 6 段；`ssh-sftp-crumb-last` 位于 `ssh-sftp-breadcrumb` 视口内、首段已滚出左侧；`swipeRight` 后首段回到视口内） | `j3-sftp-breadcrumb-deep-1.0-zh-Hans-ltr-light.png`、`j3-sftp-breadcrumb-manual-scroll-1.0-zh-Hans-ltr-light.png` |
| J3-3 baseline 容差 ≤2dp（配置证据）；死 token 对账表；冷启动无灰闪（浅/深各一） | 过 | 7 个 golden 测试文件共 9 处 `differenceRatio < 0.02` → `< 0.002`（配置证据见下）；`app` `J3WindowBackgroundTest.window background xml matches the light and dark first frame`（`window_background.xml` = `#F2F2F7` == LightPalette.bg；`drawable-night` = `#121214` == DarkPalette.bg；PureBlackPalette.bg = `#000000`；MainActivity 三色映射存在）；`light/dark/pure black first frame has no grey flash`（首帧中心像素 == 对应底色） | 死 token 对账见 `audit.txt`「J3-5 死 token 删除对账」（73 项 + 5 项 J1 旧档，全 deleted, refs=0）；`j3-cold-start-light-1.0-zh-Hans-ltr-light.png`、`j3-cold-start-dark-1.0-zh-Hans-ltr-dark.png`、`j3-cold-start-pureblack-1.0-zh-Hans-ltr-pureblack.png` |
| J3-4 grep 组计数无单位命中 0 | 过 | `audit.txt`「J3-4 组计数单位」：21 条 group/node_count 三语字符串全部带单位（nodes/node/个节点/個節點/台主机等），代码内 `groupCountText`/`countText` 字面量拼接 0 处 | `audit.txt`（RESULT PASS） |

## 截图 manifest

| 文件 | 面 | 状态 | fontScale | locale | 方向 | 主题 | 备注 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `j2-terminal-disconnect-1.0-zh-Hans-ltr-light.png` | 终端 | 断开确认后 snackbar「已断开」 | 1.0 | zh-Hans | ltr | light（终端深色） | Robolectric + NoopTerminalEmulator（TerminalPreview） |
| `j2-terminal-paste-empty-1.0-zh-Hans-ltr-light.png` | 终端 | 空剪贴板粘贴失败 snackbar | 1.0 | zh-Hans | ltr | light（终端深色） | 同上 |
| `j2-terminal-settings-rows-1.0-zh-Hans-ltr-light.png` | 终端设置 | 无字体死行，其余 9 行保留 | 1.0 | zh-Hans | ltr | light（终端深色） | 逐行点按后截图 |
| `j2-sync-busy-1.0-zh-Hans-ltr-light.png` | 加密同步 | busy 进度条 + 阶段文案「正在同步…」 | 1.0 | zh-Hans | ltr | light | 顶部状态卡 + 进度条 |
| `j2-sync-busy-pull-1.0-zh-Hans-ltr-light.png` | 加密同步 | busy 阶段「正在拉取远端快照…」 | 1.0 | zh-Hans | ltr | light | pausedHeadRev 场景 |
| `j2-settings-copied-1.0-zh-Hans-ltr-light.png` | 设置 | 复制本地 API Token 后「已复制」snackbar | 1.0 | zh-Hans | ltr | light | — |
| `j3-widget-pureblack-1.0-zh-Hans-ltr-pureblack.png` | 桌面 widget | 纯黑底 `#000000` | 1.0 | zh-Hans | ltr | pure black | Glance RemoteViews 真实渲染 |
| `j3-widget-dark-1.0-zh-Hans-ltr-dark.png` | 桌面 widget | 深色底 `#1C1C1E` | 1.0 | zh-Hans | ltr | dark | 同上 |
| `j3-widget-light-1.0-zh-Hans-ltr-light.png` | 桌面 widget | 浅色底 `#FFFFFF` | 1.0 | zh-Hans | ltr | light | 同上 |
| `j3-app-pureblack-bg-1.0-zh-Hans-ltr-pureblack.png` | App 首帧 | 纯黑底 `#000000` | 1.0 | zh-Hans | ltr | pure black | 与 widget 纯黑像素相等 |
| `j3-command-menu-inkblue-light-1.0-zh-Hans-ltr-light.png` | 常用命令菜单 | 菜单项 + 表面 token 配色 | 1.0 | zh-Hans | ltr | light / INK_BLUE | 五主题抽 1 |
| `j3-command-menu-mossgreen-dark-1.0-zh-Hans-ltr-dark.png` | 常用命令菜单 | 同上 | 1.0 | zh-Hans | ltr | dark / MOSS_GREEN | 五主题抽 2 |
| `j3-command-menu-pureblack-1.0-zh-Hans-ltr-pureblack.png` | 常用命令菜单 | 同上 | 1.0 | zh-Hans | ltr | pure black / MIST_PURPLE | 纯黑 |
| `j3-sftp-breadcrumb-deep-1.0-zh-Hans-ltr-light.png` | SFTP 面包屑 | 6 层深路径自动滚至当前目录 | 1.0 | zh-Hans | ltr | light（终端深色） | 首段已滚出左侧 |
| `j3-sftp-breadcrumb-manual-scroll-1.0-zh-Hans-ltr-light.png` | SFTP 面包屑 | 手动右滑回到起始段 | 1.0 | zh-Hans | ltr | light（终端深色） | swipeRight |
| `j3-cold-start-light-1.0-zh-Hans-ltr-light.png` | 冷启动首帧 | `#F2F2F7` 无灰闪 | 1.0 | zh-Hans | ltr | light | 中心像素断言 |
| `j3-cold-start-dark-1.0-zh-Hans-ltr-dark.png` | 冷启动首帧 | `#121214` 无灰闪 | 1.0 | zh-Hans | ltr | dark | 中心像素断言 |
| `j3-cold-start-pureblack-1.0-zh-Hans-ltr-pureblack.png` | 冷启动首帧 | `#000000` 无灰闪 | 1.0 | zh-Hans | ltr | pure black | 中心像素断言 |

## J1 分母对账（图标）

- 生产图标 33 个（`StarveilIcons` 反射 getter = 33）；删除死图标 6 个：Clock、Grid、Moon、Home、Calendar、Wave（grep `StarveilIcons\.(Clock|Grid|Moon|Home|Calendar|Wave)\b` = 0）。
- 描边：全部非品牌/非实心 `iconPath` 默认 `width = StarveilSpacing.strokeMid.value` = 1.5；离群 2/2.25 已不存在；豁免声明：`Star`（`Brand.Star`）、`GitHub`（`Brand.GitHub`）、`StarFilled`（实心无描边）。
- 容器三档：18dp 行内（`glyph18`/`chevronInline`/`sshGlyphSize`/`addPanelRowGlyph`）、20dp 行尾（`glyph20`/`warningIconSize`/`chevronRowEnd`/`homeRefreshGlyph`→`sheetRefreshGlyph`）、24dp 独立按钮（`iconDefaultSize`/`stateIconSize`/`addPanelGlyphSize`）。
- 声明豁免档：`hubIconBed` 30dp（F2 行前容器）、`iconBed` 40dp（关于页图标床）、`addPanelIconBed` 38dp（添加面板图标床）、`themeSwatchSize` 30dp / `themeSwatchFace` 24dp / `themeSwatchFaceSelected` 22dp（主题色板）、`themeCheckSize` 12dp（色板内对勾）、底栏冻结规格。
- 已删除旧档 token：`glyph16`/`glyph22`/`glyph28`/`glyph36`/`glyph38`（生产源码命中 0）。

## J2 声明与分母对账

- WebDAV/备份行 busy 点按反馈：二选一选「给出『同步中』反馈」——走页面既有 toast 机制显示 `ssh_sync_busy_syncing`（「正在同步…」/「Sync in progress」/「正在同步…」），不进入详情；同时阻止二次动作（测试断言 `busyTaps=2, syncTaps=0`）。
- 终端字体设置死行：选「删除」——`TerminalSettingsScreen` 中 `ssh_font_family` 行（值写死 "JetBrains Mono"，onClick=null）及其分隔线整行删除，无替代设置。
- 终端设置逐行点按清单（9 行）：`ssh-settings-font-size`（→ `ssh-font-sheet`）、`ssh-settings-color-scheme`（→ `ssh-color-dialog`）、`ssh-settings-keybar-preset`（→ `ssh-keybar-preset-dialog`）、`ssh-settings-keybar-ctrlb`（toggleable）、`ssh-settings-keybar-alt`（toggleable）、`ssh-settings-osc52`（toggleable）、`ssh-settings-keepalive`（回调 1 次）、`ssh-settings-help`（回调 1 次）、`ssh-settings-input-mode`（→ `ssh-input-mode-dialog`）。
- 设置复制类动作分母：`SettingsScreen` 本地 API Token 复制（原静默）→ 新增「已复制」snackbar（`settings_copied`）；`RuleTestScreen` 诊断报告复制与内核最后失败复制既有按钮文案切换为「已复制」（`doctor_copied`/`diagnostics_last_failure_copied`）；`DnsLogScreen` 复制条目/域名既有 toast 反馈。无其它静默复制动作。
- 终端反馈迁移：`SshTerminalScreen` 全部 Toast（OSC52 复制/丢弃、粘贴净化、超长、复制空/成功、分享空、链接打开失败、待插入净化）改为页面 snackbar；粘贴成功不弹（`InsertPlan.Send` 无 removed 时无反馈），断开成功弹「已断开」；空剪贴板→`ssh_toast_nothing_paste`，emulator/session 缺失→`ssh_paste_failed`。
- 测试 seam 声明（不改生产行为）：`TerminalScreen(..., emulatorOverride: TerminalEmulator? = null)` 默认 null 走原 `viewModel.emulatorFor`；`third_party/termlib` 新增 `NoopTerminalEmulator`（仅 Robolectric 无 JNI 时使用）；`StarveilWidget.WidgetContent` 与 `widgetColors` 由 private 改 internal 供 Robolectric/Glance 渲染测试。

## J3 声明、对账与 §0.4 自决

- J3-1 widget：纯黑 surface `#000000`（= `PureBlackPalette.bg`），其余 token 同深色（dot/strong/dim 与 dark 完全一致）；light/dark surface 分别为 `#FFFFFF`/`#1C1C1E`（= `LightPalette.card`/`DarkPalette.card`）。`StarveilApp.onCreate` 监听 `pureBlack`/`themeMode` 刷新全部 widget。
- J3-1 命令菜单：`StarveilMoreMenu` 内容提供 `LocalContentColor = StarveilColors.ink`，`StarveilDropdownMenuItem` 默认颜色改 `starveilMenuItemColors()`（text=ink、icon=ink2、disabled=ink3），不再读 MaterialTheme.colorScheme；覆盖 `SshCommandsSheet` 行菜单、终端更多菜单与其它溢出菜单。
- J3-2 SFTP 面包屑：`LaunchedEffect(state.path)` 等布局稳定后 `animateScrollTo(maxValue)`；`horizontalScroll` 保留手动滚动。
- J3-3 golden 容差自决（新发现，§0.4）：任务书写「18dp 松弛收紧至 ≤2dp」，仓库未找到 18dp 配置；实际 7 个测试文件 9 处为 `differenceRatio < 0.02`（2%），按 §0.4 自决收紧为 `< 0.002`（0.2%）。收紧后 19 张 baseline 因 J1 图标档位变化（NodeRow `glyph16→glyph20`、`homeRefreshGlyph 16→20`、`SmallAction` 统一 24dp）重生成并声明差异：
  - `docs/ui-baselines/z12/`：home-font-1.3、home-long-node-name、home-manual-node、home-short-700、home-short-node-name、home-tall-920、info-expanded、info-ipv6-exit、info-limited、info-no-quota、info-unlimited、picker-expanded（12 张）
  - `docs/ui-baselines/r-round/picker/`：picker-light、picker-dark、picker-black、picker-manual-light（4 张）
  - `docs/ui-baselines/r-round/profiles/`：profiles-components-light/dark/black（3 张，SmallAction 24dp 档）
- J3-3 死 token 对账：任务书 55，实际扫出并删除 **73**（较任务书多 18，按 §0.4 同类新项本段一并清理并记账）：Spacing 53 + TerminalTheme 17（含 `TerminalAlphas.mutedLine`）+ Palette 3（`hairlineWidth`/`selBgLightRgb`/`GlassPalette`）；另 J1 删除 5 个旧图标档 token（`glyph16/22/28/36/38`），合计 78 个 token 定义。逐项文件:行号与 refs=0 证明见 `audit.txt`。
- J3-3 启动窗：`drawable/window_background.xml` `#F7F5F0 → #F2F2F7`；`drawable-night/window_background.xml` `#131314 → #121214`；`MainActivity` 按 dark/pureBlack 在 `setContent` 首帧同步设置 `window.setBackgroundDrawable(ColorDrawable(...))`（纯黑 `#000000`）。真机冷启动录屏未在 Fire TV 上补拍（本段为纯代码/测试段，Robolectric 首帧像素与 XML 断言已覆盖）。
- J3-4 组计数单位：`ssh_node_group_count` 由 `%1$s · %2$d` 改为三语带单位（`%1$s · %2$d nodes` / `个节点` / `個節點`）；A2/F4 已落地的 core/profiles 计数经审计 21 条全部带单位。
- 既有测试调整：`ProfilesRGoldenTest` 删除 `SmallAction(size=...)` 实参（J1 移除该参数）；`AddPanelReadabilityTest` 2.0 内容高度断言由「超过 480dp」改为「到达 480dp 上限」（J1 图标缩小后内容刚好贴合上限）。

## 测试结果

| 命令 | 通过 / 失败 / 跳过 |
| --- | --- |
| `./gradlew :core:ui:testDebugUnitTest :feature:profiles:testDebugUnitTest :feature:rules:testDebugUnitTest :feature:settings:testDebugUnitTest :feature:ssh:testDebugUnitTest` | core:ui 189/0/0；profiles 105/0/0；rules 65/0/0；settings 110/0/0；ssh 638/0/29（共 1107 通过，0 失败） |
| `./gradlew :feature:dashboard:testDebugUnitTest`（含 4 个 golden 类） | 162/0/0 |
| `./gradlew :feature:editor:testDebugUnitTest --tests '*ProfileEditorScreenshotTest'` | 1/0/0 |
| `./gradlew :app:testDebugUnitTest --tests '*J3WidgetPureBlackTest' --tests '*J3WindowBackgroundTest' --tests '*WidgetEllipsizeTest'` | 9/0/0 |
| `./gradlew checkTranslations uiTokenCheck motionTokenCheck` | BUILD SUCCESSFUL（12 modules / 2304 strings；12 files baseline；132 files） |
| `./scripts/leak-scan.sh` | clean |
| `python3 scripts/z71-j-audit.py` | exit 0（三项 PASS） |

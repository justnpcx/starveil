# z71 E 段（二级页标题律）验收证据

- 基线：main `1b16b9f7`（D 段合并后，v1.0.21）
- 分支：`feat/1.0.22-e`
- 口径：360dp×800dp、页边距 16dp、内容右列 x=344；fontScale 1.0/1.3/1.5/2.0
- 截图默认 zh-Hans + 浅色；终端 7 子页使用终端自身固定深色配色（`ProvideTerminalTheme("dark")`），文件名主题位标 `dark` 并在此注明。
- 所有尺寸均为 Compose 测试 `getUnclippedBoundsInRoot()` / `TextLayoutResult` 实测值，断言容差 ±1dp（字号 ±0.5sp）。

## 验收映射

| 验收项 | 证据 | 结论 |
|---|---|---|
| E1-1 路由全集清单：路由总数=已量数，逐页四数值齐全，修后偏差 ≤1dp | 下表 42 行；`SecondaryTitleLawETest.route registry is complete and every shell secondary route measures the title law`；`TerminalSubpagesETest`；`RuleEditorTopBarTest`；`ProfileEditorTopBarTest`；各模块 gap 测试 | 过 |
| E1-2 DNS 日志、诊断自检两页截图量测 52+12 成立 | `e1-dnslog-1.0-zh-Hans-ltr-light.png`、`e1-diagnostics-1.0-zh-Hans-ltr-light.png`、`e1-logs-1.0-zh-Hans-ltr-light.png`（及 en/dark/black）；`SecondaryTitleLawETest.dns log diagnostics and logs measure 52 plus 12 under the real bar` | 过 |
| E1-3 终端 7 子页逐页截图：顶栏 52、裸 chevron、标题 x=56±1、栏下 12±1 | `e1-{terminal,sftp,forward,pairing,settings,keepalive,help}-1.0-zh-Hans-ltr-dark.png`；`TerminalSubpagesETest.seven terminal pages measure the 52 plus 12 title law` | 过 |
| E1-4 fontScale 2.0 抽查 3 个二级页标题不裁切、返回命中 ≥44dp | `e1-{dnslog,diagnostics,logs}-2.0-zh-Hans-ltr-light.png`；`SecondaryTitleLawETest.font scale 2_0 keeps the whole title and a 44dp back target on three secondary pages`；另 `e1-profile-editor-2.0-en-ltr-light.png`、`e1-rule-editor-2.0-en-ltr-light.png` | 过 |

## E1-1 路由全集清单（分母 = `StarveilNavHost.kt` 叶子路由 42 条）

分类：TAB=4（底栏页，56dp 顶栏，无返回，不适用二级律）；SHELL=22（壳顶栏 `StarveilTopBar`）；OWN_BAR=15（全窗口自绘二级顶栏）；NO_BAR=1（相机扫码全屏无顶栏）。
返回形态：所有二级页统一为裸 chevron（`StarveilChevronAction`，`ChevronDirection.Left`，20dp 容器 @ x=16，命中 44×44dp @ x=4，无卡片底无填充）。
栏下距：顶栏底边到页面首元素顶边。

| # | 路由 | 分类 | 顶栏高(dp) | 栏下距(dp) | 标题 x(dp) | 返回形态 | 实测来源 | 判定 |
|---|---|---|---|---|---|---|---|---|
| 1 | `dashboard` | TAB | 56 | 不适用 | 不适用 | 无 | `TopBarC3Test` / `SecondaryScaffoldAppTest` | 过 |
| 2 | `profiles` | TAB | 56 | 不适用 | 不适用 | 无 | 同上 | 过 |
| 3 | `rules` | TAB | 56 | 不适用 | 不适用 | 无 | 同上 | 过 |
| 4 | `hub` | TAB | 56 | 不适用 | 不适用 | 无 | 同上 | 过 |
| 5 | `logs` | SHELL | 52 | 12 | 56 | 裸 chevron 20dp@16 / 命中 44×44@4 | `SecondaryTitleLawETest`（真壳顶栏 52+12）、`D1LogsSpacingTest` | 过 |
| 6 | `settings` | SHELL | 52 | 12 | 56 | 同上 | `SecondaryTitleLawETest`（路由行）、`D1SettingsSpacingTest`（title-slot→search=12） | 过 |
| 7 | `scenes` | SHELL | 52 | 12 | 56 | 同上 | 路由行、`SecondaryScaffoldRulesTest`（scenes-empty/data/draft） | 过 |
| 8 | `scenes/new?name={name}` | SHELL | 52 | 12 | 56 | 同上 | 路由行、`SecondaryScaffoldRulesTest`（scenes-draft） | 过 |
| 9 | `about` | SHELL | 52 | 12 | 56 | 同上 | 路由行、`SecondaryScaffoldAppTest`（about-brand） | 过 |
| 10 | `perapp` | SHELL | 52 | 12 | 56 | 同上 | 路由行、`SecondaryScaffoldSettingsTest`（perapp-explainer） | 过 |
| 11 | `keepalive` | SHELL | 52 | 12 | 56 | 同上 | 路由行、`SecondaryScaffoldSettingsTest` / `SecondaryScaffoldAppTest` | 过 |
| 12 | `connections` | SHELL | 52 | 12 | 56 | 同上 | 路由行、`SecondaryScaffoldSettingsTest`（connections-filter-segmented） | 过 |
| 13 | `dnslog` | SHELL | 52 | 12 | 56 | 同上 | `SecondaryTitleLawETest`（真壳顶栏 52+12）、`SecondaryScaffoldSettingsTest` | 过 |
| 14 | `rulehits` | SHELL | 52 | 12 | 56 | 同上 | 路由行、`SecondaryScaffoldSettingsTest`（rulehits-first-group） | 过 |
| 15 | `ruletest` | SHELL | 52 | 12 | 56 | 同上 | `SecondaryTitleLawETest`（真壳顶栏 52+12）、`SecondaryScaffoldSettingsTest` | 过 |
| 16 | `privacy` | SHELL | 52 | 12 | 56 | 同上 | 路由行、`SecondaryScaffoldSettingsTest` / `SecondaryScaffoldAppTest` | 过 |
| 17 | `language` | SHELL | 52 | 12 | 56 | 同上 | 路由行、`SecondaryScaffoldSettingsTest` / `SecondaryScaffoldAppTest` | 过 |
| 18 | `rules/effective` | SHELL | 52 | 12 | 56 | 同上 | 路由行、`SecondaryScaffoldRulesTest`（effective-section） | 过 |
| 19 | `rules/custom` | SHELL | 52 | 12 | 56 | 同上 | 路由行、`SecondaryScaffoldRulesTest`（data/empty） | 过 |
| 20 | `rules/site-locks` | SHELL | 52 | 12 | 56 | 同上 | 路由行、`SecondaryScaffoldRulesTest`（data/empty） | 过 |
| 21 | `flow` | SHELL | 52 | 12 | 56 | 同上 | 路由行、`SecondaryScaffoldRulesTest`（data/empty） | 过 |
| 22 | `ssh/hosts` | SHELL | 52 | 12 | 56 | 同上 | 路由行、`SshShellPagesETest`（ssh-hosts-search） | 过 |
| 23 | `ssh/edit` | SHELL | 52 | 12 | 56 | 同上 | 路由行、`SshShellPagesETest`（ssh-edit-fields-card） | 过 |
| 24 | `ssh/edit/{hostUuid}` | SHELL | 52 | 12 | 56 | 同上 | 路由行、`SshShellPagesETest`（ssh-edit-fields-card） | 过 |
| 25 | `ssh/keyvault` | SHELL | 52 | 12 | 56 | 同上 | 路由行、`SshShellPagesETest`（ssh-keyvault-empty） | 过 |
| 26 | `ssh/sync` | SHELL | 52 | 12 | 56 | 同上 | 路由行、`SshShellPagesETest`（ssh-sync-status-card） | 过 |
| 27 | `scan` | NO_BAR | 不适用 | 不适用 | 不适用 | 无顶栏（相机全屏） | 路由行（`ownsWindow` / 无 `StarveilTopBar`） | 过（豁免） |
| 28 | `editor/rule?id={id}` | OWN_BAR | 52 | 12 | 56 | 裸 chevron 20dp@16 / 命中 44×44@4 | `RuleEditorTopBarTest`（52/56/44/20@16）、`SecondaryScaffoldRulesTest`（gap=12） | 过 |
| 29 | `ssh/pairing` | OWN_BAR | 52 | 12 | 56 | 同上 | `TerminalSubpagesETest`（pairing） | 过 |
| 30 | `ssh/terminal/{hostUuid}` | OWN_BAR | 52 | 12 | 56 | 同上 | `TerminalSubpagesETest`（terminal） | 过 |
| 31 | `ssh/sftp/{hostUuid}?sessionUuid={sessionUuid}` | OWN_BAR | 52 | 12 | 56 | 同上 | `TerminalSubpagesETest`（sftp） | 过 |
| 32 | `ssh/forward/{hostUuid}?sessionUuid={sessionUuid}` | OWN_BAR | 52 | 12 | 56 | 同上 | `TerminalSubpagesETest`（forward） | 过 |
| 33 | `ssh/settings/{hostUuid}` | OWN_BAR | 52 | 12 | 56 | 同上 | `TerminalSubpagesETest`（settings） | 过 |
| 34 | `ssh/keepalive?hostUuid={hostUuid}` | OWN_BAR | 52 | 12 | 56 | 同上 | `TerminalSubpagesETest`（keepalive） | 过 |
| 35 | `ssh/help?hostUuid={hostUuid}` | OWN_BAR | 52 | 12 | 56 | 同上 | `TerminalSubpagesETest`（help） | 过 |
| 36 | `editor/vless?id={id}` | OWN_BAR | 52 | 12 | 56 | 同上 | `ProfileEditorTopBarTest` + `SecondaryScaffoldEditorTest`（共用 `ProfileEditorScreen`） | 过 |
| 37 | `editor/trojan?id={id}` | OWN_BAR | 52 | 12 | 56 | 同上 | 同上 | 过 |
| 38 | `editor/shadowsocks?id={id}` | OWN_BAR | 52 | 12 | 56 | 同上 | 同上 | 过 |
| 39 | `editor/vmess?id={id}` | OWN_BAR | 52 | 12 | 56 | 同上 | 同上 | 过 |
| 40 | `editor/hysteria2?id={id}` | OWN_BAR | 52 | 12 | 56 | 同上 | 同上 | 过 |
| 41 | `editor/tuic?id={id}` | OWN_BAR | 52 | 12 | 56 | 同上 | 同上 | 过 |
| 42 | `editor/wireguard?id={id}` | OWN_BAR | 52 | 12 | 56 | 同上 | 同上 | 过 |

合计：路由总数 42 = 已量/已核对 42（4 TAB 不适用二级律 + 1 NO_BAR 豁免 + 37 二级页全部实测 52/12/56/裸 chevron，偏差 ≤1dp）。

### 顶栏实现同类扫分母（grep `StarveilTopBar(` / `StarveilTopAppBar(` / `secondaryTopBarHeight` / `statusBarsPadding()` 于 main 源码）

| 实现 | 文件 | 命中数 | 判定 |
|---|---|---|---|
| 壳顶栏 | `app/.../StarveilShell.kt` | 1 | 已改：标题 x 56（showBack 时 start 8dp）、22sp subPageTitle、返回 44×44 裸 chevron |
| ProfileEditor 自绘顶栏 | `feature/editor/.../ProfileEditorScreen.kt` | 1 | 已改：删旧 TopAppBar+Cancel 胶囊，自绘 52+裸 chevron+标题 22sp |
| RuleEditor 自绘顶栏 | `feature/rules/.../RuleEditorScreen.kt` | 1 | 已改：end padding 16、标题 subPageTitle、x=56 |
| 终端顶栏（`TerminalTopBar` + `TerminalSubpageTopBar`） | `feature/ssh/.../terminal/TerminalPageChrome.kt` | 2 | 已改：52、裸 chevron、标题 x=56、22sp、栏下 12 |
| 扫码页 | `feature/profiles/.../QrScannerScreen.kt` | 1（仅 statusBarsPadding） | 豁免：全屏相机无顶栏 |
| 旧 `StarveilTopAppBar` 组件定义 | `core/ui/.../StarveilTopAppBar.kt` | 定义 1 / 调用 0 | 无消费者，保留定义待 J 段清理 |

## 截图索引（`docs/recordings/1.0.22-e-20261229/`）

| 文件 | 面/状态 | fontScale | locale | 方向 | 主题 | 对应验收 |
|---|---|---|---|---|---|---|
| `e1-dnslog-1.0-zh-Hans-ltr-light.png` | DNS 日志（全部） | 1.0 | zh-Hans | ltr | light | E1-2 |
| `e1-diagnostics-1.0-zh-Hans-ltr-light.png` | 诊断自检 | 1.0 | zh-Hans | ltr | light | E1-2 |
| `e1-logs-1.0-zh-Hans-ltr-light.png` | 日志 | 1.0 | zh-Hans | ltr | light | E1-2 补充 |
| `e1-dnslog-1.0-en-ltr-light.png` | DNS 日志 | 1.0 | en | ltr | light | E1-2 语言面 |
| `e1-diagnostics-1.0-en-ltr-light.png` | 诊断自检 | 1.0 | en | ltr | light | E1-2 语言面 |
| `e1-dnslog-1.0-zh-Hans-ltr-dark.png` | DNS 日志 | 1.0 | zh-Hans | ltr | dark | E1-2 深色面 |
| `e1-dnslog-1.0-zh-Hans-ltr-black.png` | DNS 日志 | 1.0 | zh-Hans | ltr | black | E1-2 纯黑面 |
| `e1-dnslog-2.0-zh-Hans-ltr-light.png` | DNS 日志 | 2.0 | zh-Hans | ltr | light | E1-4 |
| `e1-diagnostics-2.0-zh-Hans-ltr-light.png` | 诊断自检 | 2.0 | zh-Hans | ltr | light | E1-4 |
| `e1-logs-2.0-zh-Hans-ltr-light.png` | 日志 | 2.0 | zh-Hans | ltr | light | E1-4 |
| `e1-terminal-1.0-zh-Hans-ltr-dark.png` | 终端主屏 | 1.0 | zh-Hans | ltr | terminal dark | E1-3 |
| `e1-sftp-1.0-zh-Hans-ltr-dark.png` | SFTP | 1.0 | zh-Hans | ltr | terminal dark | E1-3 |
| `e1-forward-1.0-zh-Hans-ltr-dark.png` | 端口转发 | 1.0 | zh-Hans | ltr | terminal dark | E1-3 |
| `e1-pairing-1.0-zh-Hans-ltr-dark.png` | 配对 | 1.0 | zh-Hans | ltr | terminal dark | E1-3 |
| `e1-settings-1.0-zh-Hans-ltr-dark.png` | 终端设置 | 1.0 | zh-Hans | ltr | terminal dark | E1-3 |
| `e1-keepalive-1.0-zh-Hans-ltr-dark.png` | 终端保活 | 1.0 | zh-Hans | ltr | terminal dark | E1-3 |
| `e1-help-1.0-zh-Hans-ltr-dark.png` | 终端帮助 | 1.0 | zh-Hans | ltr | terminal dark | E1-3 |
| `e1-profile-editor-{1.0,1.3,1.5,2.0}-en-ltr-light.png` | 节点编辑页（4 档） | 1.0/1.3/1.5/2.0 | en | ltr | light | E1-1/E1-4 补充 |
| `e1-profile-editor-topbar-{1.0,1.3,1.5,2.0}-en-ltr-light.png` | 节点编辑顶栏（4 档） | 1.0/1.3/1.5/2.0 | en | ltr | light | E1-1 补充 |
| `e1-rule-editor-{1.0,1.5,2.0}-en-ltr-light.png` | 规则编辑顶栏（3 档） | 1.0/1.5/2.0 | en | ltr | light | E1-1 补充 |

## 测试命令与结果

所有命令均带本机内存约束：`GOMAXPROCS=2 ./gradlew --no-daemon --max-workers=1 -Dorg.gradle.jvmargs="-Xmx1536m -Dfile.encoding=UTF-8 -XX:+UseParallelGC" -Dkotlin.daemon.jvmargs="-Xmx1280m"`。

| 命令（任务） | 通过/失败 | 说明 |
|---|---|---|
| `:core:ui:testDebugUnitTest` | 166 / 0（0 skipped） | `LayoutTokensTest` 更新 subPageTitle 22/28 |
| `:feature:editor:testDebugUnitTest` | 25 / 0 | 重写 `SecondaryScaffoldEditorTest`（2）、`ProfileEditorTopBarTest`（1）；既有 `ProfileEditorScreenshotTest` 通过 |
| `:feature:rules:testDebugUnitTest` | 59 / 0 | `RuleEditorTopBarTest` 补 52/56/44/20@16 断言；`SecondaryScaffoldRulesTest` 通过 |
| `:feature:ssh:testDebugUnitTest` | 580 / 0（29 skipped） | 新增 `TerminalSubpagesETest`（1）、`SshShellPagesETest`（1）；`TerminalChromeTest` 适配 52/44 |
| `:app:testDebugUnitTest` | 73 / 0 | 新增 `SecondaryTitleLawETest`（5）；`TopBarC3Test` 适配 44 |
| `:feature:settings:testDebugUnitTest` | 108 / 0 | 既有 `SecondaryScaffoldSettingsTest` / `D1SettingsSpacingTest` 等通过 |
| `:feature:logs:testDebugUnitTest` | 12 / 0 | 既有日志间距测试通过 |
| `./scripts/leak-scan.sh` | clean | — |
| `checkTranslations uiTokenCheck motionTokenCheck` | 全绿 | 2285 strings / 13 dp 债务文件均 baseline / 125 files Motion |

## §0.4 自决与新发现

1. 新增 token `StarveilSpacing.secondaryBackHitSize = 44.dp`（z71 E1 明示二级页返回命中 44×44dp，区别于通用 `touchTarget=48dp`）；`StarveilChevronAction` 命中盒改用该 token，内部 `InlineChevron` 加 `testTag("back-chevron")` 仅作量测 seam，不改变生产行为。
2. `StarveilType.subPageTitle` 20/25 → 22/28 SemiBold、letterSpacing 0.3sp（任务书 E1「标题 22sp SemiBold」）；同步 `LayoutTokensTest` 与所有消费者（壳顶栏、终端顶栏、节点编辑、规则编辑）。
3. 壳顶栏 `titleStart`：`showBack` 时 4dp→8dp（4dp 起始 + 44dp 命中 + 8dp 间隔 = 标题 x=56，chevron 20dp 容器落 x=16）；无返回时保持 `pageMargin - xs` 不变。
4. `ProfileEditorScreen` 删除 Material `StarveilTopAppBar` + Cancel 胶囊，改为与二级页同律的自绘顶栏（大字号 ≥1.5 仍允许标题最多 2 行、不裁切）；`RuleEditorScreen` 顶栏补 end padding 16dp 并把标题从 `pageTitle` 改 `subPageTitle`。
5. 终端顶栏：删除 `HostTitleStyle`（17sp 硬编码），hostName 用 `subPageTitle`；`TerminalTopBar`/`TerminalSubpageTopBar` 高 `heightIn(min=secondaryTopBarHeight)`，内边距 start `xs` end `pageMargin`，返回改裸 `StarveilChevronAction`（原卡片返回键删除），标题 x=56。终端 7 子页栏下统一 `secondaryTitleToContent`（12dp）：`SshTerminalScreen` 补 spacer、Sftp/Forward 16→12、TerminalSettings 24→12、Pairing/Help/KeepAlive 已是 12。
6. 终端二级页截图使用终端自身固定深色配色（`ProvideTerminalTheme("dark")`），文件名主题位标 `dark` 以符合实际画面，manifest 中注明。
7. 测试 seam：`SshKeepAliveScreen` 通知卡加 `ssh-keepalive-first-card`、`SshHelpScreen` 首卡加 `ssh-help-first-card` 以便量测栏下 12dp；`SecondaryScaffoldAppTest` 的 fake 类/对象由 `private` 改 `internal` 供 `SecondaryTitleLawETest` 复用（无生产行为改动）。
8. 新发现（留 J 段清理，不在 E 改）：`TerminalDimens.topBarRow1` / `backSize` / `backCorner` 与 `StarveilTopAppBar` 在 E 改造后已无消费者，属 J3⑤ token/死定义清理范围。
9. 既有证据目录副作用：测试运行会重写 `docs/evidence/1.0.15/*`、`docs/recordings/1.0.13-*`/`1.0.14-*` 等历史截图，提交前已全部 `git checkout` 还原，仅保留本目录新证据。

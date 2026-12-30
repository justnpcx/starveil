# 1.0.22 I 段验收记录（I1 长文本单行省略 / I2 固定高度改 heightIn(min)）

- 基线 SHA: `70b3f8f34cf8e9dbd245ea2d5ba7fcf02f4ddf78`
- 分支: `feat/1.0.22-i`
- 范围: I1 长文本单行省略全集；I2 143 处 `height(52dp)` 固定高改 `heightIn(min = 52dp)`（或对应 minHeight token）与同类固定高文本容器收口
- 证据目录: `docs/recordings/1.0.22-i-20261229/`（14 张 PNG，命名 `面-状态-fontScale-locale-方向-主题`）
- 静态检查: `./scripts/leak-scan.sh` clean；`uiTokenCheck` 13 files dp debt within baseline / no literal colours；`checkTranslations` 12 modules, 2289 strings；`motionTokenCheck` 132 files

## 验收项映射

| 验收项 | 结论 | 交互/断言测试 | 截图证据 |
| --- | --- | --- | --- |
| I1-1 长文本单行省略（节点组头与订阅名、SSH 主机名与地址、密钥名、常用命令、SFTP 文件名与面包屑、DNS 域名、规则名、场景名、终端顶栏标题；Ellipsis 尾省略，地址/路径类保尾中段省略；尾部元素=计数/chevron/⋮/开关/延迟值/状态点不被顶出） | 过 | `core/ui` `I1EllipsisTest.group heading keeps long name on one line with tail ellipsis and pinned count and menu`；`feature/ssh` `I1SshEllipsisTest.host rows keep long names and addresses on one line with stable height` / `keyvault key names and metadata stay one line with ellipsis and stable height` / `command names and command text stay one line with tag pinned` / `sftp long file names and breadcrumb stay single line with actions pinned` / `terminal top bar title stays single line with disconnect pinned`；`feature/settings` `I1DnsEllipsisTest.dns query feed and grouped domain rows middle ellipsize with trailing values pinned`；`feature/rules` `ScenesDeleteIconH3Test.scene name stays one line with middle ellipsis and delete pinned`、`RulesScreensCaptureTest.long domain notation truncates at 360dp keeping star and tail` | `i1-group-heading-1.0-zh-Hans-ltr-light-inkblue.png`、`i1-middle-ellipsis-1.0-zh-Hans-ltr-light-inkblue.png`、`i1-host-row-1.0-zh-Hans-ltr-light-inkblue.png`、`i1-host-row-1.0-en-ltr-dark-inkblue.png`、`i1-host-row-1.0-zh-Hant-ltr-black-clay.png`、`i1-host-row-1.0-zh-Hans-rtl-light-mossgreen.png`、`i1-keyvault-1.0-zh-Hans-ltr-light-inkblue.png`、`i1-commands-1.0-zh-Hans-ltr-light-inkblue.png`、`i1-sftp-1.0-zh-Hans-ltr-light-inkblue.png`、`i1-terminal-1.0-zh-Hans-ltr-light-inkblue.png`、`i1-dns-1.0-zh-Hans-ltr-light-inkblue.png`、`i1-scenes-1.0-zh-Hans-ltr-light-inkblue.png` |
| I1-2 行高不增长；尾部元素不被顶出 | 过 | 同 I1-1：host/key 行高 short==long（±0.6dp）；command/sftp 行高 short==long；group heading 1.0 行盒 18.67±1dp、2.0 单行省略；DNS 行内 duration/count/avg/chevron 边界断言；terminal disconnect 在栏内；scene delete 在名称右侧 | 同 I1-1 |
| I2-1 143 处 `height(52dp)` 改 `heightIn(min = 52dp)`（或 minHeight token）；同类固定高文本容器扫描 | 过 | `I1EllipsisTest.fixed height text containers use heightIn min in main sources`（扫 main 源码禁止 `.height(StarveilSpacing.buttonHeight/searchFieldHeight/controlRowHeight)` 与 `.height(TerminalDimens.toolHeight)`；断言 `buttonHeight == 52.dp`）；受影响模块全量单测 1359 例通过 | 代码对账见下 |
| I2-2 fontScale 2.0 禁止半字裁切；1.0/1.3/1.5/2.0 档 | 过 | `I1EllipsisTest.button grows at font scale 2_0 instead of clipping half a glyph`（1.0=52±1dp；1.3/1.5/2.0 高度≥52dp 且不回落，标签单行且按钮盒 ≥ 标签行高；2.0 高度 >52dp）；`I1EllipsisTest.group heading...` 2.0 单行省略不裁切；既有 `DiagnosticsReadabilityTest` 2.0 字段增长通过 | `i2-button-2.0-zh-Hans-ltr-light-inkblue.png`、`i1-group-heading-2.0-zh-Hans-ltr-light-inkblue.png` |

## 截图 manifest

| 文件 | 面 | 状态 | fontScale | locale | 方向 | 主题 | 备注 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `i1-group-heading-1.0-zh-Hans-ltr-light-inkblue.png` | 节点组头/订阅名 | 长名省略 + 计数/⋮ 固定 | 1.0 | zh-Hans | ltr | light / INK_BLUE | 默认面 |
| `i1-group-heading-2.0-zh-Hans-ltr-light-inkblue.png` | 节点组头/订阅名 | 长名省略 + 计数/⋮ 固定 | 2.0 | zh-Hans | ltr | light / INK_BLUE | 2.0 行高增长 |
| `i1-middle-ellipsis-1.0-zh-Hans-ltr-light-inkblue.png` | 地址中段省略组件 | 保头保尾 + a11y 全文 | 1.0 | zh-Hans | ltr | light / INK_BLUE | 默认面 |
| `i1-host-row-1.0-zh-Hans-ltr-light-inkblue.png` | SSH 主机列表 | 长主机名尾省略 + 地址中段省略 + chevron 固定 | 1.0 | zh-Hans | ltr | light / INK_BLUE | 默认面 |
| `i1-host-row-1.0-en-ltr-dark-inkblue.png` | SSH 主机列表 | 同上 | 1.0 | en | ltr | dark / INK_BLUE | 英文 + 深色 |
| `i1-host-row-1.0-zh-Hant-ltr-black-clay.png` | SSH 主机列表 | 同上 | 1.0 | zh-Hant | ltr | pure black / CLAY | 繁体 + 纯黑 |
| `i1-host-row-1.0-zh-Hans-rtl-light-mossgreen.png` | SSH 主机列表 | 同上 | 1.0 | zh-Hans | rtl（强制 LayoutDirection.Rtl） | light / MOSS_GREEN | RTL + 主题色 |
| `i1-keyvault-1.0-zh-Hans-ltr-light-inkblue.png` | 密钥库 | 密钥名尾省略 + 元数据单行省略 | 1.0 | zh-Hans | ltr | light / INK_BLUE | 默认面 |
| `i1-commands-1.0-zh-Hans-ltr-light-inkblue.png` | 常用命令 | 命令名/命令文本单行省略 + 标签固定 | 1.0 | zh-Hans | ltr | light / INK_BLUE | 默认面 |
| `i1-sftp-1.0-zh-Hans-ltr-light-inkblue.png` | SFTP 文件列表 | 文件名/面包屑单行省略 + ⋮ 固定 | 1.0 | zh-Hans | ltr | light / INK_BLUE | 默认面（终端深色） |
| `i1-terminal-1.0-zh-Hans-ltr-light-inkblue.png` | 终端顶栏 | 标题/副标题单行省略 + 断开固定 | 1.0 | zh-Hans | ltr | light / INK_BLUE | 默认面（终端深色） |
| `i1-dns-1.0-zh-Hans-ltr-light-inkblue.png` | DNS 日志 | 域名中段省略 + 延迟/计数/均值/chevron 固定 | 1.0 | zh-Hans | ltr | light / INK_BLUE | 默认面 |
| `i1-scenes-1.0-zh-Hans-ltr-light-inkblue.png` | 场景列表 | 场景名中段省略 + 删除固定 | 1.0 | zh-Hans | ltr | light / INK_BLUE | 默认面 |
| `i2-button-2.0-zh-Hans-ltr-light-inkblue.png` | 主按钮 | 2.0 高度增长不裁切 | 2.0 | zh-Hans | ltr | light / INK_BLUE | 2.0 增长证据 |

## I1 同类扫分母对账（长文本单行省略）

| 面 | 代码位置 | 判定 | 说明 / 测试 |
| --- | --- | --- | --- |
| 节点组头与订阅名 | `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilGroupHeading.kt:85,101` | 改（本次收口） | `group-name` 单行尾省略、`group-count` 不省略、⋮ 48dp 固定；`I1EllipsisTest` |
| SSH 主机名与地址 | `feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/HostListScreen.kt:620,630,734,750` | 改 | 主机名尾省略；地址副标题 `MiddleEllipsisText` 中段省略；恢复会话标题/meta 中段省略；`I1SshEllipsisTest` |
| 密钥名 | `feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/KeyvaultScreen.kt:375,683,693` | 改 | 详情/列表密钥名尾省略，算法+指纹、来源+同步单行省略；`I1SshEllipsisTest` |
| 常用命令 | `feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/SshCommandsSheet.kt:269,279` | 改 | 命令名 2 行→1 行尾省略，命令文本单行省略，标签固定；`I1SshEllipsisTest` |
| SFTP 文件名与面包屑 | `feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/SftpScreen.kt:248,667` | 改 | 面包屑与文件名单行省略，行尾 ⋮ 固定；`I1SshEllipsisTest` |
| DNS 域名 | `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/DnsLogScreen.kt:722,812` | 改 | query host 与 group host 中段省略，延迟/计数/均值/chevron 固定；`I1DnsEllipsisTest` |
| 规则名 | `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/RulesSecondaryScreens.kt:860` | 已合规 | 既有 `MiddleEllipsisText` + `notationEllipsis` + `isolate`，开关固定；本次加 `textTestTag` 并补断言 `RulesScreensCaptureTest` |
| 场景名 | `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/ScenesScreen.kt:497` | 改 | 场景名 `MiddleEllipsisText` 中段省略，删除固定；`ScenesDeleteIconH3Test` |
| 终端顶栏标题 | `feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/terminal/TerminalPageChrome.kt:108,128` | 改 | 标题/副标题单行省略 + `lineHeightBox` 固定行盒，断开按钮固定；`I1SshEllipsisTest` |
| 订阅/分组弹层名 | `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:1278` | 改 | group-menu sheet 头名称 2 行→1 行尾省略；既有 `BControlBarTest`/profiles 105 例通过 |
| 节点名（首页/信息面板） | `feature/dashboard/.../DashboardScreen.kt`、`HomeInfoSheet.kt` | 已合规 | 既有 `MiddleEllipsisText` + `nodeNameMiddleEllipsis`/`AdaptiveExitAddress`；本段未改 |
| 连接/分应用/链式代理 | `core/ui/.../NodeRow.kt`、`ChainProxySheet.kt`、`feature/settings/.../PerAppScreen.kt`、`ConnectionsScreen.kt` | 已合规 | 既有 `MiddleEllipsisText`；本段未改 |

## I2 同类扫分母对账（`.height(` 固定高）

改造前 main 源码全仓 grep `.height(` 命中 **810** = 改 **155** + 现树剩余 **655**。
现树剩余 655 = Spacer/Glance 间距 **575**（豁免：纯间距）+ 非 Spacer **80**（逐处见下表，全部豁免或已合规）。

改动 155 处 = 143 处 `.height(StarveilSpacing.buttonHeight)` → `.heightIn(min = StarveilSpacing.buttonHeight)`（17 文件）+ 12 处同类文本容器（`searchFieldHeight`×2、`controlRowHeight`×3、`touchTarget`×2、`sshFieldMinHeight`×1、`barHeight`×1、`TerminalDimens.toolHeight`×2、`sectionHeadingHeight`×1）。

### 非 Spacer 剩余 80 处逐行判定

| 文件:行 | 判定 | 理由 |
| --- | --- | --- |
| `app/src/main/java/com/justnpcx/starveil/ui/StarveilShell.kt:185` | 豁免 | 纯图形：底部 dock 渐变遮罩高度 |
| `app/src/main/java/com/justnpcx/starveil/ui/StarveilNavBar.kt:93` | 豁免 | 纯图形：底部导航 dock 背景高度 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/ThemeColorEditor.kt:68` | 豁免 | 纯图形：色点触摸区 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/ThemeColorEditor.kt:127` | 豁免 | 纯图形：色点触摸区 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/ThemeColorEditor.kt:190` | 豁免 | 纯图形：色相条 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/ThemeColorEditor.kt:263` | 豁免 | 纯图形：色板 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilSkeleton.kt:103` | 豁免 | 纯图形：骨架占位块 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilSkeleton.kt:111` | 豁免 | 纯图形：骨架占位块 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilSkeleton.kt:120` | 豁免 | 纯图形：骨架占位块 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/NodeHealthChart.kt:59` | 豁免 | 纯图形：健康图表 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/NodeHealthChart.kt:112` | 豁免 | 纯图形：健康图表 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/NodeHealthChart.kt:176` | 豁免 | 纯图形：健康图表 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilTopProgress.kt:60` | 豁免 | 纯图形：顶部进度条 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilTopProgress.kt:70` | 豁免 | 纯图形：顶部进度条 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilTopProgress.kt:79` | 豁免 | 纯图形：顶部进度条 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilSegmented.kt:108` | 豁免 | 纯图形：选中 pill 背景（行高由外层 heightIn 文本驱动） |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/ConnectionCore.kt:302` | 豁免 | 纯图形：连接环 footprint |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/ThemePreview.kt:51` | 豁免 | 纯图形：主题预览 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/ThemePreview.kt:91` | 豁免 | 分隔线 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/ThemePreview.kt:122` | 豁免 | 纯图形：主题预览 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/SwipeDeleteRow.kt:132` | 豁免 | 纯图形：删除动画 ghost 高度 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/MiddleEllipsisText.kt:116` | 已合规 | 文本行盒：lineHeightBox 绑定 style.lineHeight(sp)，随 fontScale 缩放 |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:320` | 豁免 | 纯图形：底部 sheet 把手 |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:377` | 豁免 | 纯图形：焦点环 scrim 区域 |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:849` | 豁免 | 纯图形：进度条 |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:1025` | 豁免 | 纯图形：骨架占位块 |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:1045` | 豁免 | 纯图形：骨架占位块 |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:1055` | 豁免 | 纯图形：骨架占位块 |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:1064` | 豁免 | 纯图形：骨架占位块 |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:1074` | 豁免 | 纯图形：骨架占位块 |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:1083` | 豁免 | 纯图形：骨架占位块 |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:1092` | 豁免 | 纯图形：骨架占位块 |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeBento.kt:102` | 已合规 | 文本行盒：tileLineHeight 绑定 style.lineHeight(sp)，随 fontScale 缩放 |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/DashboardScreen.kt:684` | 豁免 | 纯图形：节点装饰线 FadingRule |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/DashboardScreen.kt:704` | 豁免 | 纯图形：节点装饰线 FadingRule |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/DashboardScreen.kt:721` | 豁免 | 间距：Spacer 按 lineHeight 预留延迟行占位 |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/DashboardScreen.kt:764` | 豁免 | 纯图形：底部把手 |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/DashboardScreen.kt:784` | 豁免 | 纯图形：底部把手 |
| `feature/logs/src/main/java/com/justnpcx/starveil/feature/logs/LogsScreen.kt:351` | 豁免 | 纯图形：骨架占位块 |
| `feature/logs/src/main/java/com/justnpcx/starveil/feature/logs/LogsScreen.kt:357` | 豁免 | 纯图形：骨架占位块 |
| `feature/logs/src/main/java/com/justnpcx/starveil/feature/logs/LogsScreen.kt:363` | 豁免 | 纯图形：骨架占位块 |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:650` | 豁免 | 间距：多行 Spacer 顶距 |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:2911` | 豁免 | 分隔线：Spacer 分组间隔 |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:3151` | 豁免 | 纯图形：骨架占位块 |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:3161` | 豁免 | 纯图形：骨架占位块 |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:3172` | 豁免 | 纯图形：骨架占位块 |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:3178` | 豁免 | 纯图形：骨架占位块 |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:3183` | 豁免 | 纯图形：骨架占位块 |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:3192` | 豁免 | 纯图形：骨架占位块 |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:3198` | 豁免 | 纯图形：骨架占位块 |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:3204` | 豁免 | 纯图形：骨架占位块 |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:3209` | 豁免 | 纯图形：骨架占位块 |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/RulesScreen.kt:498` | 豁免 | 纯图形：骨架占位块 |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/RulesScreen.kt:500` | 豁免 | 纯图形：骨架占位块 |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/RulesScreen.kt:502` | 豁免 | 纯图形：骨架占位块 |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/RulesScreen.kt:507` | 豁免 | 纯图形：骨架占位块 |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/RulesScreen.kt:509` | 豁免 | 纯图形：骨架占位块 |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/RulesScreen.kt:514` | 豁免 | 纯图形：骨架占位块 |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/RulesScreen.kt:516` | 豁免 | 纯图形：骨架占位块 |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/RuleEditorScreen.kt:346` | 已合规 | IntrinsicSize.Min：取同排内容最小高，不是固定高 |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/ScenesScreen.kt:438` | 豁免 | 纯图形：骨架占位块 |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/ScenesScreen.kt:445` | 豁免 | 纯图形：骨架占位块 |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/PerAppScreen.kt:232` | 豁免 | 纯图形：骨架占位块 |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/PerAppScreen.kt:249` | 豁免 | 纯图形：骨架占位块 |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/PerAppScreen.kt:256` | 豁免 | 纯图形：骨架占位块 |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/PerAppScreen.kt:263` | 豁免 | 纯图形：骨架占位块 |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/RuleTestScreen.kt:1353` | 豁免 | 纯图形：骨架占位块 |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/RuleTestScreen.kt:1368` | 豁免 | 纯图形：骨架占位块 |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/RuleTestScreen.kt:1374` | 豁免 | 纯图形：骨架占位块 |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/ConnectionsScreen.kt:677` | 豁免 | 纯图形：骨架占位块 |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/ConnectionsScreen.kt:684` | 豁免 | 纯图形：骨架占位块 |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/ConnectionsScreen.kt:692` | 豁免 | 纯图形：骨架占位块 |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/SettingsScreen.kt:1234` | 豁免 | 纯图形：主题预览 |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/SettingsScreen.kt:1533` | 豁免 | 纯图形：主题预览 |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/SettingsScreen.kt:1632` | 豁免 | 分隔线：hairline |
| `feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/terminal/TerminalKeyBar.kt:183` | 豁免 | 纯图形：终端固定键栏/指示条 |
| `feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/terminal/TerminalKeyBar.kt:212` | 豁免 | 纯图形：终端固定键栏/指示条 |
| `feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/terminal/TerminalKeyBar.kt:263` | 豁免 | 纯图形：终端固定键栏/指示条 |
| `feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/SftpScreen.kt:352` | 豁免 | 纯图形：传输进度条 |
| `feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/SftpScreen.kt:361` | 豁免 | 纯图形：传输进度条 |

## §0.4 自决与新发现

- **新发现：编辑器输入框高度从 52dp 变 56dp。** `ProfileEditorScreen` 的粘贴链接行把 `StarveilTextField` 的固定高改为 `heightIn(min=52dp)` 后，Material3 `OutlinedTextField` 默认 bodyLarge 24sp 行高 + 上下 16dp 内边距需要 56dp，旧固定高 52dp 实际在裁切；按 I2 要求不再裁切，重新生成 `docs/ui-baselines/q-round/editor/editor-*.png` 7 张基线（同 D 段做法）。
- **新发现：节点组头行高。** `StarveilGroupHeading` 从 `.height(rowHeight)` 改 `.heightIn(min=rowHeight)` 后，CJK 回退字体行盒使 picker/列表组头在 1.0 下略高于 18dp；给名称/计数/模式文本加 `lineHeightBox(sectionHeading/sectionCount)` 固定行盒（sp 随 fontScale 缩放），dashboard 162 例与 picker/首页 golden 全部保持通过。
- **新发现：终端顶栏 CJK 行高增长 1.33dp。** 标题/副标题改为单行省略后，CJK 回退字体行盒高于 `subPageTitle`/`footnote` 指定行高，1.0 下顶栏从 52dp 长到 53.33dp；为满足 I1-2 行高不增长，将 `MiddleEllipsisText` 的 `lineHeightBox` 公开并用于顶栏两行文本（行高为 sp，随 fontScale 缩放，2.0 仍增长不裁切）。
- **新发现：`MiddleEllipsisText` 测试缝。** 新增可选参数 `textTestTag: String? = null`，仅给内层显示 Text 加 testTag，供 `GetTextLayoutResult` 读取实际显示文本；语义 `contentDescription` 仍保留全文，不改变生产行为。规则行 `RuleRow` 同步传 `textTestTag`。
- **豁免口径：** 纯图形（色点/滑条/色板、骨架块、图表、进度条、环形图、主题预览、dock/把手/遮罩、终端固定键栏）、分隔线（hairline/Spacer 分组间隔）、Spacer 间距、`lineHeightBox`/`tileLineHeight` 文本行盒（sp 随 fontScale 缩放）、`IntrinsicSize.Min`（取内容高）均不作为固定高文本容器。
- **未触碰：** 历史 H-2 残留 9 项与 16KB 页设备安装保持待真机/未执行；A–K 段不 bump 版本号，`[1.0.22]` 迁移留 L 段。

## 测试结果

| 模块 | 用例数 | 失败 | 跳过 |
| --- | --- | --- | --- |
| `core/ui` | 186 | 0 | 0 |
| `feature/ssh` | 629 | 0 | 29 |
| `feature/settings` | 109 | 0 | 0 |
| `feature/rules` | 65 | 0 | 0 |
| `feature/profiles` | 105 | 0 | 0 |
| `feature/editor` | 25 | 0 | 0 |
| `feature/dashboard` | 162 | 0 | 0 |
| `app` | 78 | 0 | 0 |
| **合计** | **1359** | **0** | **29** |

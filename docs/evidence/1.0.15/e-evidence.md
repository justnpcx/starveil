# 1.0.15 E 段证据（P1-1 / P1-2 / P1-3 + P2 随修）

- 基线：`main` `d6e4b5906220c91cf5cc0004e20a749191b836ae`（tag `v1.0.14`）
- 分支：`feat/1.0.15-e`（段序按钉死补则：E 先行，A–D 后行）
- 构建/测试命令：`GOMAXPROCS=2 ./gradlew --no-daemon --no-parallel -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=768m" <task>`
- 本目录为 1.0.15 证据根（后续 A–F 段同目录追加），截图均为 Robolectric NATIVE 360×800（en 默认浅色）。

## P1-1 PillAction 高度裁定：拆 token（chip 40 / PillAction 36）

- 新增 token `StarveilSpacing.pillActionHeight = 36.dp`；`chipHeight = 40.dp` 不动。`LayoutTokensTest` 断言两者。
- `StarveilPillAction` 内胶囊 `heightIn(min = pillActionHeight)`；`StarveilChip` 仍用 `chipHeight`；`DnsLogScreen` 五视图标签仍用 `chipHeight`。
- `chipHeight` 消费者全量（grep `chipHeight`，生产）：`Spacing.kt:222`（定义 40）、`StarveilChip.kt:62`（40）、`DnsLogScreen.kt:520,534`（40）；`PillAction` 已改指 `pillActionHeight`（36）。测试：`P1TokensAndRipplesTest` 断言顶栏/任意 PillAction 1.0 视觉高 36dp、触控 48dp，2.0 胶囊随字号增长。
- 截图：`e-pill-action-1.0-en-light.png`、`e-pill-action-2.0-en-light.png`、`e-pill-action-focus-1.0-en-light.png`。

## P1-3 VisualRippleClip 按视觉高裁剪 + 焦点环顺序

- `VisualRippleClip.kt`：改为**只裁剪绘制**（`drawWithContent + clipPath`），不再用 `Modifier.clip` 裁掉 48dp 指针命中区；形状高度恒取传入的 `visualHeight`（删除「节点高于触控目标就取整节点高」的旧分支）。
- 调用点全部按实测视觉高传入（9 处调用，1 处定义，见 `e-ripple-sites.tsv`）：`StarveilPillAction`（onSizeChanged 实测内胶囊，1.0=36）、`StarveilChip`（实测 capsule，1.0=40）、`StarveilLatencyPill`（原有实测）、`ProfilesScreen GroupTab`（padding 后实测视觉胶囊，1.0=34）、`DashboardScreen HomeNodeNameRow`（实测视觉行，1.0=44）、`DashboardScreen HomeHandle`（4×36）、`DnsLogScreen` 五视图标签（chipHeight 40）、`ThemeColorDot`（Ø30）、`AddThemeColorDot`（Ø24）。`StarveilChip` 原 `ChipRippleShape` 删除。
- `StarveilPillAction` 修饰符顺序改为 `focusRing → visualRippleClip → clickable`；焦点环画在外层 48dp 上不被裁。`P1TokensAndRipplesTest` 直接断言：1.0 视觉 36 / 目标 48，点击胶囊外 6dp 条带仍命中；2.0 裁剪高度 = 实测胶囊高；焦点时外层顶条出现 accent 环像素；`VisualRippleShape.createOutline` 36-in-48 与 44-in-60 数值断言。
- chip 直接裁剪断言：`P1TokensAndRipplesTest` 断言 2.0 胶囊高 ≥40、裁剪高 = 胶囊高、裁剪宽 = 触控宽。
- `ThemeColorDot` / `AddThemeColorDot` 涟漪裁到色点圆形；`StarveilSnackbarHost` 动作涟漪裁到 snackbar 形状；`HomeHandle` 沿用 4×36 裁剪。`P1TokensAndRipplesTest` 断言色点 48dp 触控、色点外按压仍点击、snackbar 动作存在且可点。
- 交互面复扫：生产 `clickable` 40 处 + `selectable/toggleable` 13 处 = 53 处（grep 口径，`grep -rnE '\.(clickable|selectable|toggleable)\(' */src/main`）；其中 9 处显式 `visualRippleClip`，其余由组件自身 `clip(shape)`（Card/Surface/Switch/圆角容器）或非胶囊语义容器裁剪，无新增未裁剪涟漪面。

## P1-2 B1 分母闭环

- 生产源码 `maxLines = 1` 当前 **95** 处（`e-maxlines1.tsv` 逐行可重算）：
  - 69 处显式 `overflow = TextOverflow.Ellipsis`；
  - 14 处纯测量（`TextMeasurer.measure`，不绘制）：MiddleEllipsisText 67/75、SegmentedSubline 268/271、StarveilEntryRow 88、DashboardScreen 660、HomeInfoSheet 607/616/629、LogsScreen 427/434、ProfilesScreen 1778、DnsLogScreen 458、PerAppScreen 291；
  - 2 处 Glance Widget（StarveilWidget 152/159）**本轮修复**：Glance 1.2.0 `Text` 无 `overflow` 参数，改为用 `LocalSize` 取真实宽度、按实际字号/密度自行截断并追加 `…`（`ellipsizeWidgetLine`），`WidgetEllipsizeTest` 断言超宽加省略号且宽度不超限、短文本不变；
  - 10 处刻意不省略（自绘/数值/横滚标签）：MiddleEllipsisText 89、SegmentedSubline 348、HomeInfoSheet 646、ProfilesScreen 1746/1821、RulesSecondaryScreens 669（F2 圆盘）、DnsLogScreen 385/544/614/842。
- 与 1.0.14 基线对账：B 段 98 = 43 补 Ellipsis + 41 原有 + 14 豁免（12 测量 + 2 Glance）；G 段 96 = 98 − 3（D2 合并计数） + 1（F2 圆盘）；本轮 95 = 96 − 1（RuleEditor 标题改为 `maxLines = if (largeFont) 2 else 1`，不再是字面 `maxLines = 1`，仍带 Ellipsis 且 1.5/2.0 两行全文断言）；Glance 2 从豁免转为已修复合规（仍计入 95 的 2 处）。
- 43 处改动点 2.0 截图：沿用 `docs/recordings/1.0.14-b-20261225/` 的 43 项逐行表与对应截图（b-evidence.md「全量 98 处逐行表」43 行标注 B1-修复，均有 2.0 可见省略或全文断言/截图）；本轮新表面截图：`e-ruleeditor-topbar-1.5-en-light.png`、`e-ruleeditor-topbar-2.0-en-light.png`、`e-chip-2.0-en-light.png`、`perapp-row-2.0-en-ltr-light.png`、`perapp-row-2.0-zh-Hant-ltr-light.png`。
- `softWrap` / `singleLine` 复核：生产 52 处（`e-softwrap.tsv` 逐行；基线 B 段 39 处 + 本轮/上轮新增与行号漂移 13 处：RuleEditor softWrap=largeFont、PerApp 3 处、ProfileEditor 2 处等），逐行判定为纯测量 / 单行输入框 / 按钮胶囊标签 / 自绘中段省略 / 多行换行（Welcome/PerApp/RuleEditor softWrap=true 配 Ellipsis），无新增静默裁剪。

## P2 随修逐项

| 项 | 处理 | 断言/证据 |
|---|---|---|
| A2 164dp 两侧边界 fixture | `PerAppRowTest` 新增：实测选出 ≤164dp 与 >164dp 最近边界，分别断言留在第二行 / 下沉第三行 | 通过 |
| A2 zh-Hant 最长 target | 新增 zh-rTW 2.0 测试（隧道預設 / 已刪除的節點 / 长中文节点名）全文 ≤3 行不省略 | `perapp-row-2.0-zh-Hant-ltr-light.png` |
| A2 窄屏按实际可用宽下沉 | `AppRow` 改 `BoxWithConstraints`：内联上限 = min(164dp, 实际内容列宽 − sm − 120dp)；320dp 测试选 128<w≤164 的 target，断言下沉且包名 ≥120dp | 通过 |
| A2 下沉 target Ellipsis | 下沉 `maxLines=3, softWrap=true, overflow=Ellipsis`（内联也补 Ellipsis）；超长 fixture 断言 3 行且末行 ellipsized | 通过 |
| RuleEditor 顶栏大字号律 | 新增 `largeFont`：<1.5 单行；≥1.5 标题 `maxLines=2, softWrap=true, Ellipsis`，占满剩余宽；`rule-editor-title` tag | `RuleEditorTopBarTest` + 两张 e-ruleeditor-topbar 截图 |
| EntryRow rule-index 直接断言 | `EntryRowConsumersRulesTest` 直接渲染 `IndexEntry`，断言 a11y 描述含 title/value、行可见、可点 | 通过 |
| EntryRow 值测量含字体/语言/tnum | `StarveilEntryRow` 测量键改为 `(value, density, locale, valueTabular)`，tabular 时用 `tnum` 样式测量；`EntryRowValueB2Test` zh-Hant 2.0 断言盒宽 ≈ tnum 实宽、全文不省略 | 通过 |
| SwipeDelete / NavBar / Segmented 测试加强 | Segmented：选项等宽 ≤1dp、pill 落在选中项内、RTL 顺序；SwipeDelete：标签/图标在露出的删除区内；NavBar：指示条在选中 tab 内、Home/More 顺序翻转 | 三套件通过 |
| Switch RTL 镜像 | `StarveilSwitch` 按 `LocalLayoutDirection` 翻转滑块 x（52dp−x）；像素质心断言 LTR/RTL on/off 四个位置 | `e-switch-rtl-off-1.0-en-light.png` |
| chip 裁剪直接 bounds + ThemeColorDot/Snackbar/HomeHandle 涟漪 | 见 P1-3 段；直接 `VisualRippleShape` 断言与点击断言 | `e-chip-2.0-en-light.png`、`e-swatch-snackbar-1.0-en-light.png` |
| C3 节点页双图标 fixture + 全文断言 | `TopBarC3Test` 新增双 `StarveilIconAction` fixture：右图标贴 16dp 边、两图标各 48dp 不重叠、标题左 56dp 且全文不省略不压图标 | `e-topbar-nodes-two-icons-1.0-en-light.png` |
| 跨段重扫表（B1/C2/C3/D1 新表面） | 本段新表面：PillAction/Chip/Switch/ThemeColorDot/Snackbar/PerApp/RuleEditor/DNS 标签均已入上述断言；A–D 完成后另有独立复扫 PR 在最终 HEAD 重算分母（不并入发版 PR） | 本段通过；复扫见后续 PR |
| D2 每组 ⋮ 声明 | 组头 `⋮` 仅订阅组（`onMenu != null`）存在，非当前组不切换即可管理；`D2GroupCountTest` 覆盖 | 通过（代码未改） |
| E1 异常排序改最慢单次降序 | `isAnomaly = hasFailure || slowestMs>=400`；排序：无耗时失败（duration≤0）置顶 → `slowestMs` 降序 → 最近 → host；`DnsLogModelTest` 新增四组顺序断言，`DnsLogE1Test` 更新异常含失败且 slow 在 fail 前 | `e-dns-anomaly-1.0-en-light.png` |
| F2 圆盘 token 名统一 | `ruleOrderDiscSize` / `ruleOrderDiscMaxSize` / `ruleOrderDiscStroke` / `ruleOrderDiscDashOn` / `ruleOrderDiscDashOff` / `ruleOrderDiscInfinityInk`；`LayoutTokensTest` 断言六值 | 通过 |
| F4 分母含硬编码串、读屏单列 | 生产硬编码可见文本 5 处（`" · "` / `"·"` 分隔符，非句子），读屏硬编码 0 处（全部走 stringResource）；见下节 | grep 可重算 |
| D 证据算术更正 | 1.0.14 d-evidence 组头旧块 `16+14+8` 误记为 46，正确 = **38**；引用 46 的「改前总量」行相应 −8（各「改后」断言值不受影响） | 更正入本文件 |

### F4 硬编码字符串与读屏计数（可重算口径）

- 可见硬编码：`grep -rnE 'text = "[^"$]|Text\("[^"$]' */src/main --include=*.kt` → 9 命中，其中 4 处为 `ClipData.newPlainText("Starveil", …)` 剪贴板标签（非 UI 文本），实际 UI 可见硬编码 5 处（`HomeInfoSheet.kt:528` `" · "`、`DnsLogScreen.kt:648/663/675` `"·"`、`ProfilesScreen.kt:1812` `"·"`），均为分隔符，无句末句号问题。
- 读屏硬编码：`grep -rnE 'contentDescription = "[^"$]' */src/main --include=*.kt` → **0** 处；全部读屏文案来自 `stringResource`（含三语），单列不计入可见硬编码分母。

## 测试执行

- `:core:ui:testDebugUnitTest --tests P1TokensAndRipplesTest --tests ChipRippleClipTest --tests LayoutTokensTest --tests EntryRowValueB2Test --tests SegmentedRtlTest --tests SwipeDeleteRtlTest`：通过
- `:feature:settings:testDebugUnitTest --tests PerAppRowTest --tests DnsLogModelTest --tests DnsLogE1Test`：通过
- `:feature:rules:testDebugUnitTest --tests RuleEditorTopBarTest --tests EntryRowConsumersRulesTest`：通过
- `:app:testDebugUnitTest --tests TopBarC3Test --tests NavBarRtlTest --tests WidgetEllipsizeTest`：通过

## 截图 manifest（docs/evidence/1.0.15/）

| 文件 | 来源 | 验收映射 |
|---|---|---|
| `e-pill-action-1.0-en-light.png` | P1TokensAndRipplesTest | P1-1 顶栏 pill 1.0 高 36 |
| `e-pill-action-2.0-en-light.png` | 同上 | P1-3 2.0 胶囊与裁剪 |
| `e-pill-action-focus-1.0-en-light.png` | 同上 | P1-3 焦点环不被裁 |
| `e-chip-2.0-en-light.png` | 同上 | P1-3 chip 裁剪 bounds |
| `e-switch-rtl-off-1.0-en-light.png` | 同上 | P2 Switch RTL |
| `e-swatch-snackbar-1.0-en-light.png` | 同上 | P2 色点/snackbar 涟漪 |
| `e-ruleeditor-topbar-{1.5,2.0}-en-light.png` | RuleEditorTopBarTest | P2 大字号顶栏 |
| `perapp-row-{1.0,1.3,1.5,2.0}-en-ltr-light.png`、`perapp-row-2.0-{zh-Hans,zh-Hant}-ltr-light.png` | PerAppRowTest | A2/P2 |
| `e-topbar-nodes-two-icons-1.0-en-light.png` | TopBarC3Test | P2 双图标 |
| `e-dns-anomaly-1.0-en-light.png` | DnsLogE1Test | E1 异常含失败排序 |
| `e-maxlines1.tsv` / `e-softwrap.tsv` / `e-ripple-sites.tsv` | grep | 分母逐行 |

## 待装机验项

PillAction 36dp 观感、2.0 涟漪裁剪与焦点环、开关 RTL 手感、色点/snackbar 涟漪、PerApp 窄屏下沉、RuleEditor 2.0 标题换行、节点页双图标、DNS 异常排序（真机触感/读屏待装机）。

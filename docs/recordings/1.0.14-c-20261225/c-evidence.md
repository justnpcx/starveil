# 1.0.14 C 段证据（C1 开关关态无边框 / C2 chip 涟漪裁剪 / C3 顶栏右缘对齐）

日期：2026-12-25。基线：origin/main `9c9104e1`（B 段 PR #174 合并后）。分支：`feat/1.0.14-c`。

## 改串清单

无新增或修改任何 strings 资源（三语均未动）。`checkTranslations`：10 modules, 1187 strings, all translated。

## C1 开关关态无边框

### 改动

- `StarveilSwitch.kt`：删除关态 1dp 内描边绘制（`edgeProgress`/`edgeColor`/`swOffEdge` 及 `Stroke` 引用）；关态轨实填 `StarveilColors.swOff`（light `#E9E9EA`、dark/pure-black `#39393D`）、Ø26 白球 + 径向投影；开态仍 `accentSolid`、白球不变。
- 分层：涟漪/轨道节点保持原链 `focusRing → clip(StarveilSwitchShape=CircleShape) → toggleable`，语义/`testTag` 仍在同一节点（布局 bounds 52×32，48dp 热区语义不变）；白球+投影改为同级 sibling Canvas（在涟漪 clip 之外），投影底边 = 中心 y 17dp + 半径 15.5dp = **32.5dp**（相对胶囊底 32dp 外扩 **0.5dp**），不再被 32dp 胶囊裁切。
- `Palette.kt` / `Theme.kt`：删除 `swOffEdge` token 字段与 getter（`swOff` 保留：light `#E9E9EA`、dark/pure-black `#39393D`）。
- `ContrastTest.kt`：删除 `the off switch edge clears the graphic threshold on every surface`，改判为 `the off switch track reads against the card without a border`：断言 `swOff` 对 card ≥1.15、对 bg ≥1.05（三模式 × 五主题），报告实测：light card 1.21 / bg 1.09；dark card 1.48 / bg 1.63；black card 1.71 / bg 1.83；并保留白球对开关轨对比度断言（on 4.87；off light 1.21 / dark 11.50 / black 11.50）。**用户裁定取舍说明**：原描边测试的对比度保障改由「轨色 vs 卡面/页面底色差 + 白球投影像素采样」承担；关态不再有 1dp 描边，浅色下由实填 `#E9E9EA` 与卡面 `#FFFFFF` 的色差（1.21）和白球/投影界定形状。
- `Z13PaletteTest.kt`：删除 `swOffEdge` 断言，保留 `swOff` 色值断言（`FFE9E9EA` / `FF39393D`）。
- `SwitchC1Test.kt`（新建）：浅/深/纯黑 × 关/开像素采样（关态轨顶边 0.75dp 采样 = `swOff` 证明无描边；light 关态胶囊底 +0.2dp 采样 ≠ card 证明 32.5dp 投影底完整；开态 4dp 处采样 = `accentSolid`）；五主题浅色开态 + 深/纯黑各一主题色；按压涟漪胶囊外 0 像素差、焦点环 accent 像素断言。`SwitchEdgeCaptureTest.kt`：文档改无边框、输出目录改 `docs/recordings/1.0.14-c-20261225/`、截图名 `c1-switch-grid-<theme>`（五主题 × 三模式网格）。

### 同类扫：Switch / toggleable 调用点

grep 分母（生产源码，排除 test/preview）：

- `StarveilSwitch(` 定义 1 处 + 调用 **6 处**：`RulesScreen.kt:356`、`RulesScreen.kt:561`、`RulesSecondaryScreens.kt:711`、`SettingsScreen.kt:997`、`ProfilesScreen.kt:2464`、`ProfileEditorScreen.kt:1132`。全部经同一 `StarveilSwitch` 组件，无裸 Material `Switch(` 调用（grep `\bSwitch(` 生产 0 命中）。
- `toggleable(` **6 处**：`StarveilSwitch.kt:85`（组件内）+ 行级开关 5 处：`RulesScreen.kt:325`、`RulesScreen.kt:544`、`SettingsScreen.kt:973`、`ProfilesScreen.kt:2447`、`ProfileEditorScreen.kt:1123`。行级 toggleable 的可视开关均为 `StarveilSwitch(onCheckedChange = null)` 只读呈现，统一走本段组件修复，无独立描边。
- 描边符号复核：`swOffEdge` / `edgeProgress` 生产 0 命中；`swOff` 剩余使用 `StarveilSwitch.kt:59`、`Palette.kt`、`Theme.kt` 及 `NodeRow.kt:219`（CountryCodeBadge 底色，非开关描边，不受影响）。
- 判定：**全部 11 处（6 组件调用 + 5 行级 toggleable，含组件内 toggleable）已合规/统一修复，无其他描边项。**

### 验收与截图（C1）

- 浅/深/纯黑 × 关/开：`c1-switch-light-off.png`、`c1-switch-light-on.png`、`c1-switch-dark-off.png`、`c1-switch-dark-on.png`、`c1-switch-pureblack-off.png`、`c1-switch-pureblack-on.png`（无黑圈；`SwitchC1Test` 像素断言）。
- 五主题浅色开态：`c1-switch-light-on-{ink_blue,mist_purple,moss_green,clay,graphite}.png`；深/纯黑各一主题：`c1-switch-dark-on-moss_green.png`、`c1-switch-pureblack-on-moss_green.png`。
- 三模式网格（五主题）：`c1-switch-grid-{ink_blue,mist_purple,moss_green,clay,graphite}.png`（每张：Light/Dark/Pure black × 开/关/禁用关/禁用开）。
- 按压涟漪胶囊内：`c1-switch-pressed-light.png`（`SwitchC1Test` 断言胶囊行外像素差 0）；焦点环：`c1-switch-focus-light.png`（`SwitchC1Test` 与 `SwitchRippleShapeTest` accent 像素 >10）。
- 1.0 其余形态零变化：轨道 52×32、外层 48dp 热区、焦点环、开关语义、开态颜色与白球位置不变；旧 `docs/recordings/1.0.13-d-2026-12-24/d-r08-switch-focus-dark.png` 由既有 R-08 测试重写后已恢复（历史证据不入本段变更）。

## C2 chip 涟漪裁剪

### 改动

- `StarveilChip.kt`：`clip` 从 `CircleShape` 改为按 `StarveilShapes.chip` 圆角 token 生成的**视觉胶囊形状**：节点布局保持 `heightIn(min = touchTarget)`（48dp 触控/布局 bounds），clip 轮廓纵向内缩到视觉胶囊高度 40dp（`StarveilSpacing.chipHeight`），圆角 = 视觉胶囊半高（即 chip 圆角 token 的 50% 胶囊）；顺序 `focusRing → clip → combinedClickable`；视觉 `Surface` minHeight 40dp（`chipHeight` token 40dp），选中 `accentStrong` 实填/未选 `card` + `chipB` 描边不变。
- `Spacing.kt`：`chipHeight` 36→40dp（注释同步）；`LayoutTokensTest.kt` 断言 40。
- `ChipRippleClipTest.kt`（新建）：组件级断言触控/布局高 48dp、视觉胶囊 `chip-capsule` 高 40dp 且居中、宽一致 ≤1dp；在胶囊上方 4dp 条带 touch-down/up 仍触发点击（48dp 热区有效）；五日志 chip 选中/未选像素色断言 + 按压截帧。
- **同类扫（grep `clickable` / `toggleable` / `selectable` 生产调用点）**：
  - 原始关键字行（生产、排除 test）：**109 行**（基线 52c3330 为 106 行；C 段新增 3 行注释/文档提及：`StarveilSwitch.kt:75`、`VisualRippleClip.kt:20` 及 `StarveilChip.kt:182` 注释改写）。
  - 精确调用点 grep（`\.clickable(` / `\.combinedClickable(` / `\.toggleable(` / `\.selectable(`）：57 命中 = **56 个真实生产调用点** + 1 处注释误命中（`FocusRing.kt:41` 文档里的 `.clickable(...)`）。
  - 判定：**改 6 处**（见下）、**豁免 8 处**（封闭两类）、**已合规 42 处**。无自创豁免类。
- **改（6 处）**：
  1. `StarveilChip.kt:192` `combinedClickable`：clip 到 40dp 视觉胶囊（C2 本体）。
  2. `StarveilPillAction.kt:48` `clickable`：原 48dp clip 到 `CircleShape`（比 40dp 视觉胶囊高 4dp），改 `visualRippleClip(visualHeight = chipHeight)`，涟漪裁到视觉胶囊。
  3. `StarveilLatencyPill.kt:122` `clickable`：原点击盒 `hitHeight`（节点行 48dp）无 clip、涟漪矩形 48dp 包围 20–24dp 视觉胶囊，改按实测视觉胶囊高度 `visualRippleClip(visualHeight = visualHeight, touchHeight = hitHeight)`。
  4. `ProfilesScreen.kt:1682` `clickable`（GroupTab）：48dp 目标内视觉胶囊 48−2×7=34dp，改 `visualRippleClip(visualHeight = touchTarget − verticalInset*2)`。
  5. `DashboardScreen.kt:562` `clickable`（HomeNodeNameRow）：48dp 命中盒内视觉行 44dp，改 `visualRippleClip(visualHeight = homeNodeNameRowHeight, cornerRadius = 0)`。
  6. `DashboardScreen.kt:755` `clickable`（HomeHandle）：48dp 命中盒内视觉手柄 36×4dp，改 `visualRippleClip(visualHeight = homeHandleHeight, visualWidth = homeHandleWidth)`；视觉手柄独立 sibling 不参与 clip（像素零变化）。
  - 新增 `VisualRippleClip.kt`（`Modifier.visualRippleClip(visualHeight, visualWidth, touchHeight, cornerRadius)`），默认胶囊圆角 = 视觉高半高，无 raw dp。
- **豁免（8 处，封闭两类）**：
  - 裁进容器（2 处）：`ThemeColorEditor.kt:70`（ThemeColorDot 位于 `SettingsCard` 的 `StarveilCard` clip 容器内，涟漪被卡片形状裁住）；`StarveilSnackbarHost.kt:171`（操作位于 Material `Surface(shape = snackbar)` 容器内）。
  - 图标按钮圆形光晕（6 处）：`ThemeColorEditor.kt:125`（AddThemeColorDot 48dp `clip(CircleShape)`）、`NodeRow.kt:316`（48dp `clip(CircleShape)`）、`StarveilChrome.kt:110`（StarveilIconAction 48dp `clip(CircleShape)`）、`HomeInfoSheet.kt:885`（RefreshAction 48dp `clip(CircleShape)`）、`ProfilesScreen.kt:2041`（SmallAction 48dp `clip(CircleShape)`）、`QrScannerScreen.kt:400`（48dp `clip(CircleShape)`）。
- **已合规（42 处）**：调用点自身 bounds 即视觉容器且 clip 在 clickable 之前或无需 clip（`StarveilCard.kt:129/139`、`StarveilEntryRow.kt:89`、`StarveilRadio.kt:101`、`StarveilTextButton.kt:49`、`StarveilSegmented.kt:132`、`AddPanel.kt:148/201`、`StarveilSwitch.kt:85`、`ChainProxySheet.kt:207`、`StarveilTextAction.kt:50`、`RulesScreen.kt:325/544/586/656`、`RulesSecondaryScreens.kt:656/975`、`RuleEditorScreen.kt:368`、`HomeInfoSheet.kt:354/514/975`、`NodePickerSheet.kt:275/363`、`PerAppScreen.kt:282`、`RuleTestScreen.kt:878`、`ConnectionsScreen.kt:386`、`SettingsScreen.kt:973/1115/1298`、`ProfilesAddPanel.kt:244`、`ProfilesScreen.kt:817/2440/2614`、`ProfileEditorScreen.kt:263/1007/1123`、`StarveilWidget.kt:112`、`HubScreen.kt:202/282`、`AboutScreen.kt:325`、`StarveilNavBar.kt:188`、`ConnectionCore.kt:307`（indication=null，无涟漪））。其中 `indication = null` 的 4 处（HomeInfoSheet:354、NodePickerSheet:275/363、ConnectionCore:307）无涟漪可溢出。

### 验收与截图（C2）

- 日志五 chip 选中态：`c2-log-chips-selected-light.png`（像素断言 selected=`accentStrong`、unselected=`card`）；按压态：`c2-log-chips-pressed-light.png`。
- `ChipRippleClipTest`：`chip-capsule` 高 40dp / 触控高 48dp / 居中 / 宽偏差 ≤1dp；胶囊外 4dp 条带点击命中 48dp 目标；`clip` 形状由 `StarveilShapes.chip` token 派生（轮廓 = 视觉胶囊 bounds）。

## C3 顶栏右缘对齐

### 改动

- `StarveilShell.kt` `StarveilTopBar`：
  - 小字行：`padding(horizontal = xs)` → `padding(start = xs, end = pageMargin)`；`titleStart` 计算不变（有返回 `xs`、无返回 `pageMargin − xs`），返回箭头/标题左缘零变化。
  - 大字（≥1.5）外层 Column：`padding(horizontal = xs)` → `padding(start = xs)`；标题行补 `padding(end = xs)`（标题左右形态不变）；固定动作行 `topbar-actions` padding 改为 `padding(end = pageMargin)`，end 缘精确落 16dp 线（RTL 由方向感知 padding 镜像到左侧）。
- `ProfileEditorScreen.kt` A3 大字（≥1.5）固定 Cancel 行动作行：`padding(horizontal = xs)` → `padding(start = pageMargin − xs, end = xs)`（外层 Column 仍 `start = xs`，合计 Cancel 胶囊 start 落 16dp 页边距；RTL 镜像到右侧）。
- `LogsScreen.kt`：搜索框包一层 `Box(fillMaxWidth().padding(pageMargin...))` + 字段 `testTag("logs-search")`（几何不变，仅为 bounds 断言提供视觉字段节点）；`LazyRow` 加 `testTag("logs-chips-row")`。
- 未改：`StarveilIconAction` 48dp 容器、`StarveilPillAction` 尺寸/间距、`StarveilTopAppBar`（小字 A3 分支）、`RuleEditorScreen` 自带顶栏（无 actions）。

### 清单（逐页）

| 页面 | 顶栏来源 | 动作 | 判定/验证 |
|---|---|---|---|
| 日志 Logs | `LocalTopBarActions`（LogsScreen.kt:130） | 复制可见日志胶囊（1.0/1.5 首行或固定动作行） | 共享 `StarveilTopBar` end=16；`TopBarC3Test` 日志页 bounds 1.0 复制/搜索/chip 三者 end=344dp±1、2.0 复制/搜索 end=344dp + chip 视口 end 边距、RTL 复制/搜索/chip left=16dp；截图 `c3-logs-1.0-en-ltr-light.png`、`c3-logs-2.0-en-ltr-light.png`、`c3-logs-1.0-en-rtl-light.png` |
| 节点 Nodes | `LocalTopBarActions`（ProfilesScreen.kt:537） | 添加/刷新纯图标动作 48dp | 共享 `StarveilTopBar`；`TopBarC3Test` 1.0/1.5 LTR action.right=344dp±1、容器宽 48dp、RTL left=16dp；截图 `c3-topbar-nodes-{1.0,1.5}-en-ltr-light.png`、`c3-topbar-nodes-1.0-en-rtl-light.png` |
| 自建规则 Custom | `LocalTopBarActions`（RulesSecondaryScreens.kt:352） | 添加纯图标动作 48dp | 同上；`c3-topbar-custom-{1.0,1.5}-en-ltr-light.png` |
| 站点锁定 Site locks | `LocalTopBarActions`（RulesSecondaryScreens.kt:831） | 添加纯图标动作 48dp | 同上；`c3-topbar-sitelocks-{1.0,1.5}-en-ltr-light.png` |
| DNS 日志 | `LocalTopBarActions`（DnsLogScreen.kt:80） | 导出胶囊 | 同上；`c3-topbar-dnslog-{1.0,1.5}-en-ltr-light.png` |
| 连接明细 Connections | `LocalTopBarActions`（ConnectionsScreen.kt:98） | 全部关闭胶囊（有展开行时） | 同上；`c3-topbar-connections-{1.0,1.5}-en-ltr-light.png` |
| 配置编辑 ProfileEditor | 自带 `StarveilTopAppBar`（小字）/ 固定 Cancel 行（≥1.5） | Cancel 胶囊（start 侧） | 小字形态零变化；≥1.5 `ProfileEditorTopBarTest` 断言 Cancel 胶囊 left=16dp（1.5/2.0），标题全文/表单不遮挡保持；截图 `docs/recordings/1.0.14-a-20261225/editor-topbar-{1.5,2.0}-en-ltr-light.png`（C3 对齐后更新，1.0/1.3 旧图已恢复） |
| 规则编辑 RuleEditor | 自带 Row（RuleEditorScreen.kt:159） | 无 actions（返回+标题） | 不适用 end 对齐，标题/返回形态零变化（未改） |

- 标题左缘/返回箭头零变化断言：`TopBarC3Test` 对 6 个 fixture × 1.0/1.5 断言 `topbar-title` left=56dp（有返回：4dp 行起点 + 48dp 返回 + 4dp 标题内边距）、返回箭头 left=4dp 且宽 48dp；RTL 断言返回箭头 right=root.right−4dp。

## 既有测试更新声明

- `ContrastTest.kt`：删除关态描边测试并改判为无边框轨色/卡面色差测试（见 C1，用户裁定）。
- `Z13PaletteTest.kt`：删除 `swOffEdge` 字段断言（token 已删）。
- `LayoutTokensTest.kt`：`chipHeight` 断言 36→40dp。
- `SwitchEdgeCaptureTest.kt`：文档/输出目录/截图名更新为 C1 无边框网格（`c1-switch-grid-*`）。
- `ProfileEditorTopBarTest.kt`：新增 C3 断言（≥1.5 Cancel 胶囊 left=16dp）。
- `LogsScreen.kt`：新增测试 tag（`logs-search`、`logs-chips-row`）与搜索框外层 Box（几何不变）。
- 新建：`SwitchC1Test.kt`、`ChipRippleClipTest.kt`、`TopBarC3Test.kt`、`VisualRippleClip.kt`。

## 金图 / 旧图 diff 审查

- `docs/ui-baselines/design-system-{day,night,night-black}.png`：因 chip 视觉高度 36→40dp 重新录制。逐像素审查：三张差异像素 910 / 920 / 935，差异 bbox 均 (16,62)–(287,326) px，仅覆盖 gallery 的 chip 区域；开关开态、卡片、其他组件无变化（见 `/tmp/gold-*-crop.png` 人工目检）。重录后 `DesignSystemGoldenTest` 通过。
- `docs/recordings/1.0.14-a-20261225/editor-topbar-{1.5,2.0}-en-ltr-light.png`：C3 A3 Cancel 行对齐后重写，diff bbox (24,180)–(320,300) px（Cancel 胶囊右移 8dp），保留为新证据；`editor-topbar-{1.0,1.3}` 无代码变化（仅测试重写抗锯齿噪声），已 `git checkout` 恢复。
- 历史目录 `1.0.12-e`、`1.0.13-a/b/c/d` 被既有测试重写（chip 高度/C3 对齐导致），按历史证据不更新，已全部 `git checkout` 恢复（含 `HomeHandle` 像素零变化复核：恢复后重跑 `HomeRingCaptureTest` 无 diff）。
- 1.0 零变化声明：日志页搜索框/字段宽度 328dp、chip 1.0 五等分宽度 `(328−16)/5=62.4dp` 不变；标题左缘/返回箭头不变；HomeHandle/HomeNodeNameRow 视觉像素零变化；C1 开态不变。

## 测试命令与结果

- `GOMAXPROCS=2 ./gradlew --no-daemon --no-parallel -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=768m" :core:ui:testDebugUnitTest --tests '*SwitchC1Test' --tests '*SwitchRippleShapeTest' --tests '*SwitchEdgeCaptureTest' --tests '*ChipRippleClipTest' --tests '*ChipWidthTest' --tests '*LayoutTokensTest' --tests '*ContrastTest' --tests '*Z13PaletteTest'` → PASS（42 tests）。
- `:core:ui:testDebugUnitTest` 全量 → PASS（151 tests，含重录后的 `DesignSystemGoldenTest`）。
- `:feature:logs:testDebugUnitTest` → PASS（11 tests）；`:feature:dashboard:testDebugUnitTest` → PASS（2 tests）；`:feature:editor:testDebugUnitTest` → PASS（23 tests）；`:app:testDebugUnitTest` → PASS（52 tests，含 `TopBarC3Test` / `StarveilTopBarTest`）。
- `uiTokenCheck motionTokenCheck checkTranslations` → PASS（14 files dp debt 基线内；47 files Motion；1187 strings 全译）。
- `:feature:profiles:testDebugUnitTest` → PASS（67 tests）；`:feature:rules:testDebugUnitTest` → PASS（38 tests）；`:feature:settings:testDebugUnitTest` → PASS（59 tests）。

## 截图 manifest

| 文件 | 验收项 |
|---|---|
| `c1-switch-{light,dark,pureblack}-{off,on}.png` | C1 三模式 × 关/开无黑圈、开态主题色 |
| `c1-switch-light-on-{ink_blue,mist_purple,moss_green,clay,graphite}.png` | C1 五主题浅色开态 |
| `c1-switch-{dark,pureblack}-on-moss_green.png` | C1 深/纯黑各一主题 |
| `c1-switch-grid-{ink_blue,mist_purple,moss_green,clay,graphite}.png` | C1 三模式 × 四态网格（五主题） |
| `c1-switch-pressed-light.png` / `c1-switch-focus-light.png` | C1 按压涟漪胶囊内 / 焦点环 |
| `c2-log-chips-selected-light.png` / `c2-log-chips-pressed-light.png` | C2 日志五 chip 选中/按压形态 |
| `c3-logs-1.0-en-ltr-light.png` | C3 日志页 1.0 复制/搜索/chip 右缘同线 |
| `c3-logs-2.0-en-ltr-light.png` | C3 日志页 2.0 复制/搜索右缘 + chip 横滚视口 |
| `c3-logs-1.0-en-rtl-light.png` | C3 RTL trailing 对齐 |
| `c3-topbar-{logs,connections,dnslog,nodes,custom,sitelocks}-{1.0,1.5}-en-ltr-light.png` | C3 LocalTopBarActions 六注册页 1.0/1.5 对齐 |
| `c3-topbar-{logs,nodes}-1.0-en-rtl-light.png` | C3 胶囊/图标 RTL 对齐 |

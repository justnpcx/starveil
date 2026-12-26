# 1.0.15 独立复扫 PR 证据（最终 HEAD 重算分母 + 修复 + 二次复扫）

- 基线：`main` `04f5e8e1`（D 段 PR #184 合并后，A–E 全部在基线内）；分支 `feat/1.0.15-rescan`。
- 任务书依据：补则 2「新表面复扫」、补则 3「复扫 PR 含修复时修复后二次复扫至分母冻结，证据 commit = squash 后 main HEAD」、全扫分母/判据决策树/D 豁免阈值 80%/E 分母多标签编号。
- 证据 commit：基线 `04f5e8e1`；本文件与全部 `rescan-*` 资产、修复与测试同在一个分支提交（`feat/1.0.15-rescan`，合并后 main HEAD 的树与该提交一致；见文末「提交锚点」）。
- 构建/测试命令：`GOMAXPROCS=2 ./gradlew --no-daemon --no-parallel -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=768m" <tasks>`。
- 复扫修复后全量回归：见文末「测试执行」；旧段截图（`a-*`/`b-*`/`c-*`/`d-*`/`e-*`）不作为本 PR 结案依据，本 PR 以最终 HEAD 重新生成 `rescan-*.png` 并重跑全部断言套件。

## 1. 复扫修复（修复后二次复扫至分母冻结）

| # | 文件 | 修复 | 原因 | 二次复扫断言 |
| --- | --- | --- | --- | --- |
| 1 | `feature/settings/.../DnsLogScreen.kt` | `DnsViewTabs` 两分支（row / scroll Row）加 `Modifier.selectableGroup()` | C 段五颗 `Role.Tab` 单选组缺 `SelectableGroup` 语义；补则 2 要求读屏单选组 | `DnsLogCTest.rescan tabs form a selectable group with role tabs and a visible focus ring`：`SemanticsProperties.SelectableGroup` 存在、五颗 `Role.Tab`、恰一选中 |
| 2 | `feature/settings/.../DnsLogScreen.kt` | `DnsViewTab` 在 `.selectable(...)` 前加 `.focusRing(focusRingRadiusPill, accent)` | 五颗为 D-pad/Fire TV 可达单选控件，缺焦点环；C 证据已声明复扫补 | 同上：键盘模式下 `RequestFocus` 后 `dns-tab-RECENT` 边缘条 accent 像素 > 10、未聚焦 tab = 0；截图 `rescan-dns-focus-1.0-en.png` |
| 3 | `feature/settings/.../DnsLogScreen.kt` | `DomainGroupRow` 在 `.clickable(...)` 前加 `.focusRing(focusRingRadiusLg, accent)` | 域名分组行为页面主交互行，缺焦点环 | 同上：聚焦 `dns-domain-fast.example.com` 边缘 accent 像素 > 10、tab 环清零；截图 `rescan-dns-focus-row-1.0-en.png` |
| 4 | `core/ui/.../StarveilSegmented.kt` | 分段 Row 加 `.selectableGroup()` | `StarveilSegmented` 的选项用 `clickable(role=Tab)+selected` 语义，缺单选组；三处调用（RuleEditor RuleAction、Connections 过滤） | `SegmentedRtlTest` / `ConnectionsFiltersLayoutTest` 重跑绿；`rescan-interactive.tsv` 第 22 行 |

- 未改任何布局几何：`DnsLogCTest` 原有 12 例与新增复扫例墨盒间距仍 16.33/36.67/16.00/16.33（en）、16.33/36.33/16.33/16.33（zh / zh-Hant）。
- 声明偏离（不修，附算术）：补则 3「容器横内边距 12」与「1.0/360 双容器同屏 + 左胶囊最少 4 字 + 计数 + 分段标签全文」在 en 14sp 下不可同时成立：分段 2×(80+24)=208dp，胶囊可用 328−208−12=108dp，内边距 12×2 后内容区 84dp，而「4 字+… 45.33 + 计数 52.0 + 箭头 12 + 间距 4」需 113.33dp。B 段已按宽度账取 `controlInset = 6dp`（分段 2×(80+12)=184dp，胶囊 125.33–131.7dp，间距 12.0–12.3dp，组名「Subs…」4 字+省略号、计数完整），复扫确认现状并沿用该账，不缩字号。

## 2. 分母重算（最终 HEAD，逐行 TSV 可复算）

### 2.1 B1 `maxLines = 1` 分母（`rescan-maxlines1-baseline.tsv` / `rescan-maxlines1-final.tsv`）

扫描口径：`grep -rnE 'maxLines\s*=\s*1\b' --include=*.kt */src/main`；分类互斥：`ELLIPSIS`（绘制且显式 `overflow = TextOverflow.Ellipsis`）/ `MEASURE`（`TextMeasurer.measure`，不绘制）/ `GLANCE`（Glance Widget 2 处，已由 `ellipsizeWidgetLine` 修复，仍计 2）/ `CLIP`（显式 `overflow = Clip`，自绘中段省略或固定槽标签）/ `NONE`（无 overflow，固定宽 tnum 数值）。

| 快照 | 总数 | ELLIPSIS | MEASURE | GLANCE | CLIP | NONE |
| --- | --- | --- | --- | --- | --- | --- |
| 基线 `d6e4b590`（v1.0.14） | **96** | 69 | 14 | 2 | 7 | 4 |
| 最终 HEAD（本 PR 修复后） | **103** | 70 | 19 | 2 | 9 | 3 |

- 逐行编号：基线 `rescan-maxlines1-baseline.tsv` 1..96；终态 `rescan-maxlines1-final.tsv` 1..103（每行 `no / file:line / category / snippet`）。
- 终态 103 的互斥编号 = 70 可见 Ellipsis + 19 纯测量 + 2 Glance + 9 Clip + 3 无 overflow 数值。
- **98 vs 96 对账与声明**（补则 2「E 的 98 逐项编号类别互斥（43+39+2+12=96，余 2 须点名来源，凑不满即分母改 96 并声明）」）：
  - 旧 B 段 98 行表是 1.0.14-b 分支快照（43 B1-修复 + 41 原有 Ellipsis + 12 测量 + 2 Glance）。以 v1.0.14 基线 `d6e4b590` 独立复算：D2（1.0.14-d）删除 3 处组计数 `maxLines=1`（ProfilesScreen 组 tab 名/计数与分组头计数合并，其中 3 行在旧表标 B1-修复），F2（1.0.14-f）新增 1 处圆盘数值行（RulesSecondaryScreens `FallbackOrderDisc` 值行）→ 98 − 3 + 1 = **96**，与基线 grep 一致。
  - 旧表 43+41 与基线 69 Ellipsis 的差额来自旧表分类口径（把 14 处测量中的 2 处与若干自绘 Clip 归入「已合规」）：E 段 95 行证据已列 14 处测量（比旧表 12 多 `ProfilesScreen.kt:1776` 与 `DnsLogScreen.kt:458` 两处），另 E 段「10 处刻意不省略」漏计 `SegmentedSubline.kt:318`（同一自绘中段省略组件的全宽分支，实为 11 处）。按补则「凑不满即分母改 96 并声明」：**基线分母以独立复算 96 为准**，2 处差异点名来源为上述 D2 删除 3 行 / F2 新增 1 行（净 −2）与旧表 41 中混入的 2 处测量行。
  - E 段 95 = 基线 96 − 1（RuleEditor 标题改为 `maxLines = if (largeFont) 2 else 1`，不再是字面 `maxLines = 1`）；E 段类别写作 69+14+2+10=95，其中 318 一处应为 CLIP 而非 Ellipsis，总数 95 不变；复扫更正为 68+14+2+11=95。
- **终态 103 = 基线 96 + 7（新表面逐项）**：
  - B 新表面 `NodeControlBar.kt` +6：99/100/112（MEASURE：Manual/Auto 标签实宽与 4 字+… 前缀宽）、211（ELLIPSIS 组名）、222（CLIP 计数，带单位完整不省略）、345（CLIP 分段标签，固定等宽槽全文不省略）。
  - B 新表面 `ProfilesScreen.kt` 净 +1：新增 1139（组操作弹层标题组名 ELLIPSIS）、2771（胶囊菜单组名 ELLIPSIS）、2780（胶囊菜单组计数 CLIP）；B 删除旧 `GroupTab` 名称+计数 2 行 → −2；净 +1。
  - C 新表面 `DnsLogScreen.kt` 净 +1：448/513/514（MEASURE：墨盒解算三处，替换旧 1 处测量 → +2）、695（CLIP：五颗标签固定墨盒槽全文）、767（NONE：域名平均耗时 tnum 固定宽）；删除旧 `RecentEntryRow` 1 处 NONE → −1；净 +1。
  - E 改动 `RuleEditorScreen.kt` −1（标题两行律）。
- 新表面逐项编号与类别（与基线 96 行互斥，全部落在终态 103 行内）：新增行 14 处、删除行 7 处、净 +7 = 96 − 7 + 14 = 103。新增：`NodeControlBar` 新行 no 12–17（6 处）；`ProfilesScreen` 新行 no 57（1139）/66（2771）/67（2780）（3 处，另删旧 GroupTab 名称+计数 2 处）；`DnsLogScreen` 新行 no 85–89（448/513/514/695/767）（5 处，另删旧测量/旧 tab/旧平铺行共 4 处）；删除：`RuleEditorScreen` 基线 no 67（1 处）。
- `softWrap`/`singleLine`：终态 65 行，逐行见 `rescan-softwrap.tsv`（纯测量 / 单行输入框 / 多行输入框 / 多行换行 / 自绘中段省略 Clip / 单行 Ellipsis），无新增静默裁剪。

### 2.2 `chipHeight` 消费者（`rescan-chipheight.tsv`，9 行 = 1 定义 + 8 消费）

- 定义 `Spacing.kt:238` = 40.dp（P1-1 拆 token：chip 40 / PillAction 36）。
- 8 处消费全部为 40dp 视觉高：`NodeControlBar.kt:185/198/249/269/333`（左胶囊/右分段，补则 2 钉死归 chip40）、`StarveilChip.kt:62`、`DnsLogScreen.kt:681/687`（五颗视觉带 40dp，热区 48dp 另算）。
- `pillActionHeight` 消费仅 `StarveilPillAction.kt:52/72`（36dp 视觉 + 48 热区）与 `ProfileEditorScreen.kt:200`（≥1.5 Cancel 垂直居中算式）；`P1TokensAndRipplesTest` 仍断言 36/48。

### 2.3 `VisualRippleClip` 全部调用点（`rescan-ripple-sites.tsv`，10 调用 + 1 定义）

| 调用点 | 视觉高 | 说明 |
| --- | --- | --- |
| `NodeControlBar.kt:190`（左胶囊） | 40dp（实测 `visualHeight`） | **B 新表面，替代被删 `GroupTab`（E 段旧项以新组件重验）**；`rescan-controls-focus-1.0-zh.png` |
| `NodeControlBar.kt:321`（手动/自动分段） | 40dp（实测） | B 新表面；同上 |
| `DnsLogScreen.kt:681`（DNS 五颗） | 40dp（`chipHeight`） | C 新表面；`rescan-dns-focus-1.0-en.png` |
| `StarveilChip.kt:155` | 实测 `capsuleHeight` ≥40dp | 2.0 随字号增长；`P1TokensAndRipplesTest` |
| `StarveilLatencyPill.kt:131` | 实测视觉高 | 既有范式 |
| `StarveilPillAction.kt:60` | 实测 36dp（1.0） | 顺序 `focusRing → clip → clickable` 不裁焦点环 |
| `ThemeColorEditor.kt:71` / `:130` | 30×30 / 24×24 | 色点圆形 |
| `DashboardScreen.kt:568` / `:773` | 实测 44dp 行 / 4×36dp | 首页行/手柄 |

- 全量交互面 `rescan-interactive.tsv`：54 处 `clickable/selectable/toggleable` + 6 处 `combinedClickable` = 60 处 + 5 处自定义手势（`SwipeDeleteRow` 横滑、`ThemeColorEditor` 色盘/色相条拖拽、首页下拉、HomeInfoSheet 下滑关闭）。60 处中 9 处显式 `visualRippleClip`（上表除定义外 10 调用含 `StarveilChip` 1 处 = 对应 10 个交互面），其余由组件自身圆角 clip / 非胶囊语义容器裁剪（`StarveilCard`、`StarveilChrome`、`StarveilSwitch` 等），无新增未裁剪胶囊涟漪面；自定义手势无涟漪裁剪需求。

### 2.4 焦点环（`rescan-focus-ring.tsv`，61 `focusRing` + 2 `drawFocusRing` = 63 调用 + 3 定义）

- 61 处 `Modifier.focusRing(...)` 全部在对应可聚焦修饰符之前（`FocusRing.kt` 文档要求）；本 PR 新增 2 处：`DnsLogScreen.kt:665`（DNS tab）、`DnsLogScreen.kt:728`（域名行）；B 已有的 `NodeControlBar.kt:189/320`（胶囊/分段）复扫重验。
- 2 处 `NodePickerSheet` 用 `onFocusChanged + drawFocusRing` 自绘（管理行 12dp / Auto 行 20dp）；`ConnectionCore` 在 Canvas 内按 `collectIsFocusedAsState` 自绘圆形焦点环（face 半径 +4dp）。
- 覆盖核对（与 `rescan-interactive.tsv` 并集）：60 处交互修饰符中除 Glance `StarveilWidget.kt:131`（系统桌面组件，无 D-pad 焦点模型）外均有焦点环（组件内置 `focusRing` 或上述 2 处自绘/`ConnectionCore` 圆环）；5 处自定义手势为非焦点拖拽面。
- 焦点环像素断言：`FocusRingTest`（clickable/toggleable/selectable）、`P1TokensAndRipplesTest`（PillAction 外层不被裁）、本 PR `DnsLogCTest.rescan…`（DNS tab + 域名行）与 `BControlBarTest.rescan control bar exposes roles selectable group a11y and focus ring`（胶囊 + 分段），截图 `rescan-dns-focus-1.0-en.png`、`rescan-dns-focus-row-1.0-en.png`、`rescan-controls-focus-1.0-zh.png`。

### 2.5 读屏 / 语义角色全量（与路由清单双路取并集）

- 语义角色 grep（生产）：`Role.Tab` 3 处（`StarveilNavBar.kt:191`、`DnsLogScreen.kt:667`、`StarveilSegmented.kt:132`）；`Role.RadioButton` 7 处（`RulesScreen.kt:649`、`RuleEditorScreen.kt:385`、`SettingsScreen.kt:1193/1379`、`StarveilRadio.kt:101`、`ThemeColorEditor.kt:75`、`NodeControlBar.kt:324`）；`Role.Switch` toggleable 6 处（`RulesScreen.kt:384/605`、`SettingsScreen.kt:1051`、`ProfilesScreen.kt:2591`、`ProfileEditorScreen.kt:1157`、`StarveilSwitch.kt:89`）；`selectableGroup` 5 处（`RuleEditorScreen.kt:340`、`SettingsScreen.kt:1289/1325`、`NodeControlBar.kt:275`、本 PR 补 `DnsLogScreen.kt:603/623`、`StarveilSegmented.kt:117`）。
- 读屏断言（重跑于最终 HEAD）：`BControlBarTest` 左胶囊 `contentDescription` = `profiles_group_a11y(groupName, countText)`（「全部, 3 个节点」/zh-Hant「…，3 個節點」），分段 `Role.RadioButton` + `selectableGroup` + 恰一选中；`DnsLogCTest` 五颗 `Role.Tab` + `selectableGroup` + 恰一选中；`EntryRowConsumers*`、`D2GroupCountTest` 等既有读屏断言全绿；`rescan-interactive.tsv` 每行附角色与证据。
- 路由人工清单双路并集：`rescan-routes.tsv` 30 条（一级 4 + 全窗豁免 1 + 二级 25），每条附断言套件与本 PR 新截图 `rescan-route-*` / `rescan-scaffold-*` / `rescan-rule-editor-*` / `rescan-profile-editor-*`（1.0/2.0，空/有数据/草稿/编辑态沿用 A 段状态定义并在最终 HEAD 重拍）。
- 自绘 `Canvas` / `drawText` 清单：`rescan-canvas.tsv` 16 行（连接环、延迟图、背景、Spinner、星标、开关、色盘/色相条、F2 圆盘、DNS 墨盒离屏测量），逐行判定非可见文本或已有专项测试，无遗漏的可见自绘文本表面。
- Sheet 内控件（D 段后补扫）：D 分母 13 `ModalBottomSheet` + 1 DropdownMenu 封装/5 调用 + 18 `AlertDialog`，见 `d-evidence.md` 2.1–2.3；本 PR 在最终 HEAD 重跑 `DSheetFirstFrameTest`/`DSheetComponentsTest`/`DSheetRulesTest`/`DSheetDashboardTest`/`SecondaryScaffoldSettingsTest`/`D1SettingsSpacingTest`，并新拍 `rescan-sheet-group-actions-{1.0,2.0}-en.png`、`rescan-sheet-row-menu-{1.0,2.0}-en.png`、`rescan-sheet-capsule-long-1.0-en.png`：删除/新建行 736..784（sheet 底 800，gap 16），中心点命中打开确认框；80% 豁免 4 处长列表（内容自然高 > 640dp）删除/末行钉底真实可点，其余 9 处首帧完整。

## 3. 控件条 / 分段 / 筛选条全扫（分母 22 + 复扫判定）

判据决策树：两维可同时生效 → 双容器 + 留白；多选 → 独立 chip（禁连体）；单维单选 → 连体分段 / 统一纯文字 / 等距 chip；语义分界 → 加宽留白（禁竖线）。日志等级 chip 为补则 1 点名声明例外（等距统一，不加宽不加线）。

| # | 位置 | 控件 | 维数/语义 | 复扫判定（最终 HEAD） |
| --- | --- | --- | --- | --- |
| 1 | `NodeControlBar`（B） | 分组胶囊 + 手动/自动分段 | 两维（分组 × 模式）→ 双容器 + ≥12 留白；模式互斥 → 连体等宽分段 | 合规；14sp、视觉高 40、分段等宽差 ≤1dp、无 divider；1.0/360 双容器同屏（en 长名 4 字+… + 计数完整）、1.3/1.5/2.0 横滚且选中自动滚入（全档一致）；焦点环/读屏/`selectableGroup` 已验；`rescan-controls-{en,zh,zh-hant}-{1.0,1.3,1.5,2.0}-{light,dark,black}.png` |
| 2 | `LogsScreen` 等级 chips | 等宽 chips 行（≥1.3 横滚） | 单维单选 | 声明例外：保持等距统一、不加宽不加线；`LogsRightEdgeCTest` 1.0/1.5/2.0/RTL 右缘 344±1 |
| 3 | `DnsLogScreen` 五视图（C） | 纯文字单选 Tab 14sp | 单维单选 + 语义分界（过滤｜排序） | 合规：墨盒间距 16.33/36.67/16.33/16.33（宽距差 20±2）、下划线=墨宽 2dp 主题色、热区 48 中点划分、无竖线/底轨；zh 1.0–2.0 row，en 1.0/1.3 row、1.5/2.0 scroll 且相邻可见；本 PR 补 `selectableGroup`+`focusRing`；`rescan-dns-*` 36 张矩阵 + 焦点/RTL |
| 4 | `RuleEditorScreen` RuleAction | `StarveilSegmented` | 单维单选 | 合规（连体分段）；本 PR 补 `selectableGroup` |
| 5 | `ConnectionsScreen` 仅活跃/全部 | `StarveilSegmented` | 单维单选 | 合规（连体分段）；同上 |
| 6 | `ProfilesScreen` 组 sheet 三档模式 | `StarveilChipRow` 3 颗等距 chip | 单维单选 | 合规（等距 chip，无连体/竖线） |
| 7 | `ProfilesScreen` 筛选 sheet 国家 chips | `FlowRow` 等距 chip | 单维单选（可取消） | 合规 |
| 8 | `RulesSecondaryScreens` 站点锁预设 chips | 横滚等距 chip | 多选（并集添加） | 合规（独立 chip，非连体） |
| 9 | `FlowScreen` FlowFilter chips | 等宽等距 chip | 单维单选 | 合规 |
| 10 | `ScenesScreen` Wi-Fi/移动触发 chips | 两颗等宽等距 chip | 单维单选 | 合规（等距 chip） |
| 11 | `ScenesScreen` 已知 SSID chips | `FlowRow` 等距 chip | 多选 | 合规（独立 chip） |
| 12 | `ScenesScreen` 目标节点单选 | `StarveilRadio` 列表 | 单维单选 | 合规 |
| 13 | `RuleTestScreen` 示例域名 chips | 等宽/大字号横滚 chip | 单维单选 | 合规 |
| 14 | `ConnectionsScreen` 过滤下拉 | `StarveilChip` + `StarveilDropdownMenu` | 单维单选 | 合规 |
| 15 | `ProfileEditorScreen` 选项 chips | `FlowRow` 等距 chip | 单维单选 | 合规 |
| 16 | `RulesScreen` 预设行 | `Role.RadioButton` 列表行 | 单维单选 | 合规 |
| 17 | `RuleEditorScreen` MatcherGrid | 2×2 等宽 tile，`Role.RadioButton`，`selectableGroup` | 单维单选 | 合规 |
| 18 | `SettingsScreen` 主题模式预览 | 单选预览 tile | 单维单选 | 合规 |
| 19 | `SettingsScreen` 主题色点 | 色点单选 | 单维单选 | 合规 |
| 20 | `StarveilNavBar` 底部导航 | `Role.Tab` | 导航单选 | 合规（导航非筛选控件条） |
| 21 | `ProfilesScreen` 筛选「仅收藏」 | `Switch` | 独立布尔 | 合规（非控件条） |
| 22 | `StarveilRadio` 组件自身 | `Role.RadioButton` | 单维单选 | 合规；本 PR 将 `StarveilSegmented` 归入同类并补 `selectableGroup` |

## 4. E 段先行证据在 B 新组件上的重验（GroupTab → NodeControlBar）

| E 项 | 旧落点（已删 GroupTab） | 复扫重验（NodeControlBar / 新表面） |
| --- | --- | --- |
| P1-1 chip 40 / PillAction 36 | `DnsLogScreen` 标签用 chipHeight | `rescan-chipheight.tsv`：NodeControlBar 5 行 + DNS 2 行 + Chip 1 行均 40dp；PillAction 36 未变 |
| P1-3 视觉涟漪按视觉高裁剪 | `ProfilesScreen GroupTab`（视觉高 34） | 新组件左胶囊 40dp、右分段 40dp（`rescan-ripple-sites.tsv` #2/#3）；DNS 五颗 40dp（#11）；断言见 B/DNS rescan 焦点/矩阵测试 |
| P1-3 焦点环顺序不被裁 | GroupTab 焦点环 | `NodeControlBar.kt:189/320` 均 `focusRing → visualRippleClip → clickable/selectable`；像素断言通过 |
| 读屏 / Role | GroupTab 文字 | 胶囊 `contentDescription` = 组名 + 带单位计数；分段 `Role.RadioButton` + `selectableGroup` + 恰一选中；`BControlBarTest.rescan…` 断言 |
| 三语 × 1.0/1.3/1.5/2.0 | 旧 B 仅 zh/en 矩阵 + zh-Hant 1.0 | 本 PR 补齐 zh-Hant 全矩阵（4 档 × 3 主题）：`rescan-controls-zh-hant-*` 12 张、`rescan-controls-en-*` 12 张、`rescan-controls-zh-*` 12 张；DNS 三语各 12 张 `rescan-dns-*` |
| B1 新表面 | — | 终态 103 行逐项编号（2.1） |
| P2 跨段重扫 | GroupTab 相关项 | `TopBarC3Test`、`RuleEditorTopBarTest`、`PerAppRowTest`、`EntryRowValueB2Test`、`SegmentedRtlTest`、`SwipeDeleteRtlTest`、`NavBarRtlTest`、`SwitchC1Test`、`P1TokensAndRipplesTest`、`DnsLogE1Test`、`DnsLogModelTest`、`DnsLogCTest` 全量重跑绿（见下） |

## 5. 验收项 → 复扫证据索引

| 段 | 验收项 | 复扫证据（最终 HEAD） |
| --- | --- | --- |
| A | 30 路由二级栏 52dp + 标题槽底→首元素 12±1（1.0/2.0，空/数据/编辑态） | `rescan-routes.tsv` 30 行；`SecondaryScaffoldAppTest`/`SecondaryScaffoldSettingsTest`/`SecondaryScaffoldRulesTest`/`SecondaryScaffoldEditorTest`/`D1LogsSpacingTest`/`D1SettingsSpacingTest` 重跑；新截图 `rescan-route-*`、`rescan-scaffold-*`、`rescan-rule-editor-*`、`rescan-profile-editor-*`（1.0/2.0 等） |
| B | 页头 ≤96、双容器 40dp/14sp/等宽分段/无 divider/热区 48；入口等价；1.0 双容器同屏 + 1.3/1.5/2.0 横滚；读屏/焦点/三语 | `BControlBarTest.rescan*`（3 语 × 4 档 × 3 主题 + 焦点/语义断言）；`rescan-controls-*` 36 张 + `rescan-controls-focus-1.0-zh.png`；`rescan-interactive.tsv`；2.1 新表面编号 |
| C | 五视图分组/排序/展开≤5/单组卡随内容；墨盒间距 16/36 宽距差 20；下划线墨宽 2dp；热区 48 中点；宽度矩阵；日志右缘 | `DnsLogCTest.rescan*`（en/zh/zh-Hant 矩阵 + 焦点/角色 + RTL）；`rescan-dns-*` 36 张 + 3 张焦点/RTL；`LogsRightEdgeCTest` 重跑 |
| D | 13 sheet 首帧完整/删除行钉底 16dp/长列表豁免 80% + 中心点命中；DropdownMenu/AlertDialog 首帧不裁切 | `DSheetFirstFrameTest`/`DSheetComponentsTest`/`DSheetRulesTest`/`DSheetDashboardTest`/`SecondaryScaffoldSettingsTest`/`D1SettingsSpacingTest` 重跑；`rescan-sheet-*` 5 张 |
| E | P1-1/P1-2/P1-3 + P2；GroupTab 旧项重验 | 2.1–2.4 + 第 4 节；`P1TokensAndRipplesTest`、`EntryRowValueB2Test`、`RuleEditorTopBarTest`、`PerAppRowTest`、`TopBarC3Test`、`SwitchC1Test`、`DnsLogE1Test` 等重跑 |
| 全扫 | 语义角色/可选 clickable + 路由清单并集；自绘 Canvas；sheet 内控件；判据决策树 | `rescan-interactive.tsv`（60 修饰符 + 5 手势）、`rescan-routes.tsv`（30）、`rescan-canvas.tsv`（16）、第 3 节 22 行表、D 分母 13+6+18 |

## 6. 截图与资产索引（`docs/evidence/1.0.15/`）

- `rescan-controls-{en,zh,zh-hant}-{1.0,1.3,1.5,2.0}-{light,dark,black}.png`：36 张（控制条全组合矩阵，zh-Hant 全档新增）。
- `rescan-dns-{en,zh,zh-hant}-{1.0,1.3,1.5,2.0}-{light,dark,black}.png`：36 张（DNS 五颗全组合矩阵）。
- `rescan-controls-focus-1.0-zh.png`、`rescan-dns-focus-1.0-en.png`、`rescan-dns-focus-row-1.0-en.png`、`rescan-dns-rtl-1.0-en.png`：焦点环/域名行焦点/RTL 加宽镜像。
- `rescan-sheet-group-actions-{1.0,2.0}-en.png`、`rescan-sheet-row-menu-{1.0,2.0}-en.png`、`rescan-sheet-capsule-long-1.0-en.png`：D 钉底删除/新建行首帧。
- `rescan-route-*`（40 张：logs/settings/perapp/connections/dnslog/ruletest/rulehits/keepalive/privacy/language/flow/scenes/rules-custom/rules-effective/rules-sitelocks）、`rescan-scaffold-*`（8 张：about/language/privacy/keepalive）、`rescan-rule-editor-*`（4 张）、`rescan-profile-editor-*`（6 张）：A 路由 1.0/2.0 重拍。
- TSV：`rescan-maxlines1-baseline.tsv`（96）、`rescan-maxlines1-final.tsv`（103）、`rescan-softwrap.tsv`（65）、`rescan-ripple-sites.tsv`（11）、`rescan-chipheight.tsv`（9）、`rescan-focus-ring.tsv`（63 调用 + 定义说明）、`rescan-interactive.tsv`（65）、`rescan-routes.tsv`（30）、`rescan-canvas.tsv`（16）。
- 全部截图为 Robolectric NATIVE 360×800dp（xxhdpi 1080×2400px）在最终 HEAD 生成，非真机照片；fixture 数据均为脱敏示例域/示例节点。

## 7. 测试执行

- 本 PR 新增/更新用例：
  - `feature/settings/.../DnsLogCTest.kt`：新增 `rescan en matrix`、`rescan zh matrix`、`rescan zh-Hant matrix`、`rescan tabs form a selectable group with role tabs and a visible focus ring`、`rescan rtl keeps the widened gap between anomaly and recent`。
  - `feature/profiles/.../BControlBarTest.kt`：新增 `rescan zh control bar matrix`、`rescan en control bar matrix`、`rescan zh-Hant control bar matrix`、`rescan control bar exposes roles selectable group a11y and focus ring`；`render` 增可选 `keyboard`/`accentSink` 参数（默认不变）。
  - `feature/profiles/.../DSheetFirstFrameTest.kt`：原 5 例增 `rescan-sheet-*` 截图；`SecondaryScaffoldAppTest`/`SecondaryScaffoldSettingsTest`/`SecondaryScaffoldRulesTest`/`SecondaryScaffoldEditorTest`/`D1LogsSpacingTest`/`D1SettingsSpacingTest`：原路由用例增 `rescan-*` 截图。
- 全量回归（最终 HEAD）：`testDebugUnitTest uiTokenCheck motionTokenCheck checkTranslations` → **BUILD SUCCESSFUL**（5m47s）；1348 tests / 0 failed / 0 errors / 2 skipped：app 60、core:data 237、core:kernel 202、core:model 121、core:probe 52、core:subscription 65、core:ui 160、feature:dashboard 161、feature:editor 25、feature:logs 12、feature:profiles 96、feature:rules 59、feature:settings 98；`uiTokenCheck` / `motionTokenCheck` / `checkTranslations` 全绿。
- 旧历史截图（`a-*`/`b-*`/`c-*`/`d-*`/`e-*`）测试重写后已 `git checkout` 恢复，不入本 PR diff。

## 8. 真机验收清单（复扫追加）

1. 节点页控件条：zh/en/zh-Hant × 1.0/1.3/1.5/2.0，左胶囊 4 字+…+计数完整、分段全文、1.0 双容器同屏、1.3+ 横滚选中自动滚入；Fire TV 遥控焦点环在胶囊/分段上可见且不被涟漪裁剪。
2. DNS 页：五颗 16/36 墨盒间距、下划线=墨宽 2dp、热区 48 中点切换、RTL 加宽镜像；遥控焦点环在五颗与域名行上可见；读屏逐颗播报「Tab，已选中/未选中」。
3. 分段控件（规则动作、连接过滤）：TalkBack 读作单选组，D-pad 焦点环可见。
4. 弹层：订阅组 ⋮ 删除行首帧在手势区上方 16dp，长列表可滚且删除行钉底可点；深色/纯黑容器边界可辨。
5. 日志页复制按钮/搜索框/chip 右缘 16dp 同线；等级 chip 等距统一（声明例外）。
6. 1.0.15 发布后 GitHub README 8 张新截图与版本注记核对（G 段，另行验收）。

## 9. 提交锚点

- 基线 commit `04f5e8e1`（D 段合并后）；本证据与修复、测试、`rescan-*` 资产在同一分支提交（`feat/1.0.15-rescan` 的 HEAD，PR 合并后 main HEAD 树一致；squash/merge 不改树）。分母冻结即此提交，不再追加分母改动。

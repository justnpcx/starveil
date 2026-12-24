# 1.0.13 B 段证据 — 2.0 可读性（R-02 / R-03 / R-04）

- 基线：`015f7416`（1.0.12 + A 段合并；versionName 1.0.12）
- 分支：`feat/1.0.13-b`（B 段保持 versionName 1.0.12，E 段才升 1.0.13）
- 本段开工重跑 grep：`b-start-grep.txt`（34 个模式，基线 015f7416；`maxLines = 1` 113 hits）
- 全部截图为 Robolectric 模拟器 360dp×800dp（en-rUS / zh-rCN，默认浅色），非真机；TalkBack / D-pad 真机行为未验证（见文末声明）。

## B1 — R-02 MatcherTile 四类标签 2.0 换行

- 改动：`feature/rules/.../RuleEditorScreen.kt` `MatcherGrid` 改为 `internal` 并加 `Modifier.height(IntrinsicSize.Min)`，同行两 tile `weight(1f).fillMaxHeight()` 等高；`MatcherTile` 容器 `heightIn(min = StarveilSpacing.touchTarget)`（token，不再 48.dp 字面量），内边距水平 `sm` / 垂直 `xs`；标签 `maxLines = 2, softWrap = true, overflow = Ellipsis`。
- 测试：`feature/rules/.../RuleEditorMatcherTest.kt`
  - `2_0 labels wrap in two lines and rows share one height`：en 2.0 四标签 1..2 行、`getLineEnd` 覆盖全文、无 `isLineEllipsized`、文本包围盒完整落在各自 tile 内、同行两 tile 等高、2.0 tile 高于 48dp。
  - `2_0 zh Hans labels wrap and stay whole`：zh-Hans 2.0 同上（横纵都在 tile 内）。
  - `1_0 and 1_3 stay one line in 48dp tiles`：1.0/1.3 均单行、不省略、tile 高 48dp。
- 截图：`b1-matcher-2.0-en.png`、`b1-matcher-2.0-zh-Hans.png`、`b1-matcher-1.0-en.png`、`b1-matcher-1.3-en.png`。四类标签 2.0 全文可见（Domain suffix / Domain / Domain keyword / IP CIDR；域名后缀 / 域名 / 域名关键字 / IP CIDR），无省略号；1.0/1.3 与 1.0.12 单行形态一致。

## B2 — R-03 顶栏标题与动作 2.0 重叠

- 改动：`app/.../StarveilShell.kt` `StarveilTopBar` 改为 `internal`；`fontScale < 1.5` 走原单行 Row（标题 `maxLines = 1` + 动作同行，形态零变化）；`fontScale >= 1.5` 改为 Column：第一行返回键 + 标题（`weight(1f)`、`maxLines = 2`、`Ellipsis`），第二行 `topbar-actions`（`fillMaxWidth`、`heightIn(min = touchTarget)`、`Arrangement.End`）放全部动作（pill 与 icon 同法），固定不随内容滚动。测试标签 `topbar-title` / `topbar-actions`。
- 测试：`app/.../StarveilTopBarTest.kt` 六个 fixture 覆盖全部通过 `LocalTopBarActions` 注册动作的页面：
  - `logs`：`StarveilPillAction`（Copy logs / Copied）
  - `connections`：`StarveilPillAction`（Close all，仅有打开连接时）
  - `dnslog`：`StarveilPillAction`（Copy DNS log / Copied）
  - `nodes`：两个 `StarveilIconAction`（Add or import、Test all）
  - `custom`：`StarveilIconAction`（Add rule）
  - `sitelocks`：`StarveilIconAction`（Add lock）
  - 断言：1.0/1.3 动作与标题同一行（垂直区间相交）；1.5/2.0 标题 1..2 行且全文无省略、在屏内；动作在标题下方、在屏内、可点击（计数 +1）；pill 标签单行全文不裁剪。
- 截图：`b2-topbar-{logs,connections,dnslog,nodes,custom,sitelocks}-{1.0,1.3,1.5,2.0}.png`（6×4=24 张）。1.0/1.3 与 1.0.12 单行形态一致；1.5/2.0 标题完整、动作换行后完整可点。
- 顶栏动作清单（全仓 `LocalTopBarActions` / `topBar?.content` 只有这 6 处，全部走同一 `StarveilTopBar` 法则；无其他自带顶栏动作的二级页面）：见上 6 个 fixture。

## B3 — R-04 跨页主标签截断（七项逐条）

### a. Connections 筛选芯片

- 改动：`feature/settings/.../ConnectionsScreen.kt` 抽出 `ConnectionsFiltersSection`（`internal`），`fontScale >= 1.5` 三个 `FilterMenu` 用 `FlowRow`（`fillWidth = false`，内容宽，间距 `sm`），`< 1.5` 保持 `Row` 三等分 `weight(1f)`；`FilterMenu` 加 `fillWidth` 参数；`StarveilChip` autoSize `minFontSize = 11.sp` 名义值固定不随 fontScale 改写，实际渲染跟随系统字号；超长选中值单芯片 `Ellipsis` + TalkBack 全文（`contentDescription` 保留完整 label）；下拉项 `maxLines = 1, Ellipsis` 同法。
- 测试：`feature/settings/.../ConnectionsFiltersLayoutTest.kt`：1.0/1.3 三等分等宽一行（宽 (328-16)/3 ±0.8dp）、单行全文；2.0 FlowRow 换行（不同 top ≥2）、每芯片内容宽 < 328、单行全文；超长选中值 `isLineEllipsized(0)`、语义文本完整；下拉项可见省略且语义完整。
- 截图：`b3a-connections-filters-{1.0,1.3,2.0}.png`、`b3a-connections-long-selected-2.0.png`。2.0 三芯片分两行全文可见（App: any / Node: any / Rule: any），超长值显示可见省略号。

### b. Diagnostics Doctor 行 / 示例芯片 / 输入占位符

- 改动：`feature/settings/.../RuleTestScreen.kt` `DoctorProblemRow` 改 `internal`，title/cause `maxLines = 2 + Ellipsis`，动作列 `widthIn(min = diagnosisActionColumn)` 不被挤压；示例芯片抽成 `ExampleDomainChips`（`internal`），`>= 1.5` 改 `LazyRow` 横向滚动且 `LaunchedEffect` 自动滚到选中项，`< 1.5` 保持原三等分 Row；`core/ui/.../StarveilTextField.kt` `StarveilCompactField` 占位符 `maxLines = 3`，字段 `heightIn(min = inputFieldHeight)` 随内容增高。
- 测试：`feature/settings/.../DiagnosticsReadabilityTest.kt`：2.0 占位符 ≤3 行且可见省略号（钉死 maxLines=3）、字段高度 >52dp；选中 youtube.com 芯片在屏内单行全文；Doctor title/cause ≤2 行且溢出时末行有可见省略号、不静默 Clip；动作列宽 ≥ `diagnosisActionColumn` 且不重叠。
- 截图：`b3b-diagnostics-{1.0,1.3,2.0}.png`。2.0 标注：占位符 3 行以可见省略号收尾（“Domain or address — port and path are ign…”）；Doctor title/cause 各 2 行以可见省略号收尾（“Battery optimisati…”、“The OS may freeze the t…”）；示例芯片横向滚动，选中 youtube.com 在屏内；动作 “Open” 完整。

### c. Per-App 行

- 改动：`feature/settings/.../PerAppScreen.kt` `AppRow` 改 `internal`；应用名 `maxLines = 2 + Ellipsis`；第二行 Row：包名 `MiddleEllipsisText`（`weight(1f)`，保留尾部后缀可区分）+ Spacer + target `maxLines = 1, Ellipsis, widthIn(max = entryRowValueMaxWidth)` 下沉到第二行右列（无无限宽省略）。
- 测试：`feature/settings/.../PerAppRowTest.kt`：同显示名双应用 fixture（com.amazon.mShop.android.shopping / com.amazon.aws.android），2.0 标签 ≤2 行全文、两包名中间省略保留尾部（“ing” / “oid”）且互不相同、target 在标签下方且与包名同一第二行、target 宽 ≤ 上限、在屏内；1.0/1.3 对比。
- 截图：`b3c-perapp-{1.0,1.3,2.0}.png`。2.0 标注：两行应用名完整；包名中间省略可辨尾部；target 第二行右列显示可见省略号（Tunnel …，受 entryRowValueMaxWidth 上限约束）。

### d. More HubRow / HubAboutRow

- 改动：`app/.../HubScreen.kt` `HubRow` / `HubAboutRow` 改 `internal`；title 均 `maxLines = 2`；HubRow subtitle `maxLines = 4 → 2`；HubAboutRow subtitle `maxLines = 1 → 2`（修正注释与代码矛盾）；图标保持中性不染色。
- 测试：`app/.../HubRowReadabilityTest.kt`：2.0 Export full bundle 标题/subtitle、About 标题/subtitle 均 ≤2 行，溢出时有可见省略号，全文或可见省略；1.0/1.3 对比。
- 截图：`b3d-more-{1.0,1.3,2.0}.png`。2.0 标注：Export full bundle 标题 2 行全文，subtitle 2 行可见省略（“Version, kernel, DNS stats, leak c…”）；About 标题/subtitle（“Version, features, licences”）均全文。

### e. AddPanel AddTile / New group 行

- 改动：`core/ui/.../AddPanel.kt` `AddTile` title/subtitle `maxLines = 2`，`AddActionRow` title/subtitle `maxLines = 2`；列数不变（2 列）；`feature/profiles/.../ProfilesAddPanel.kt` New group 行 `maxLines = 2`；sheet 内容仍为 `heightIn(max = maxHeight).verticalScroll(...)`。
- 测试：`feature/profiles/.../AddPanelReadabilityTest.kt`：2.0 四 tile 标题/副标题 ≤2 行，溢出时末行可见省略号（钉死 maxLines=2），New group 单行全文；内容底部超出 480dp 视口上限可滚动；`performScrollTo()` 后 New group 可见；1.0/1.3 对比。
- 截图：`b3e-addpanel-{1.0,1.3,2.0}.png`、`b3e-addpanel-new-group-2.0.png`。2.0 标注：Scan / Clipboard / Manually / Subscription 标题与副标题 2 行可见（“Subscription” 因 2.0 单字超宽按字符折行；“Link or subscription” 以可见省略号收尾）；New group 滚动后在视口内全文可见。

### f. EntryRow 兜底行

- 改动：`core/ui/.../StarveilEntryRow.kt` title `maxLines = 2 + Ellipsis`（subtitle 原已 2 行）；value 保持 `maxLines = 1, Ellipsis, widthIn(max = entryRowValueMaxWidth)`，因 title 用 `weight(1f)`、value 按自身宽度测量，数字值不会因标题变长而被省略。
- 测试：`core/ui/.../EntryRowReadabilityTest.kt`：2.0 “Everything else” ≤2 行全文无省略、与 “Direct” 不重叠、value 宽 ≤ 上限；数字值 “1234” 单行全文不省略、盒宽贴合数字实际宽度（±1.5dp）；超长标题封顶 2 行且第 2 行可见省略；1.0/1.3 单行对比。
- 截图：`b3f-entryrow-{1.0,1.3,2.0}.png`。2.0 “Everything else” 两行全文、Direct 完整；1.0/1.3 单行。
- EntryRow 消费方清单（grep `StarveilEntryRow(`，本段未改 API，仅 title 允许多 1 行）：Settings（SwitchRow 之外的入口行）、Rules（RulesSecondaryScreens 兜底行 FallbackRow、规则页入口）、Profiles（分组/节点入口）、Per-App（目标行）等；本段截图覆盖 f 项兜底行（`b3f-entryrow-2.0`）。数值右列法则不变。

### g. ProtocolAvatar 七协议

- 改动：`feature/profiles/.../ProfilesScreen.kt` `ProtocolAvatar` 改 `internal`，签名改为 `(label, tone, modifier)`；去掉固定 56dp 方框，改 `heightIn(min = secondaryRowHeight).widthIn(min = secondaryRowHeight)` + 文本 `padding(horizontal = sm, vertical = xs)`，盒随字号增长；七协议标签 `avatarLabel()`：VLESS / Trojan / SS / VMess / Hysteria2 / TUIC / WireGuard（不再缩写）；`clearAndSetSemantics { contentDescription = label }` 保证 TalkBack 只读一次且与可见文本一致；`shortName()` 保持不变（DisambiguationTest 仍断言 HY2）。
- 测试：`feature/profiles/.../ProtocolAvatarReadabilityTest.kt`：1.0 SS 盒宽 = 56dp；1.3 截图；2.0 七标签均单行、`getLineEnd` 全文、无省略、文本包围盒完全在盒内、盒宽高 ≥56dp、WireGuard 盒宽大于 1.0 且超过 56dp；语义：每个 label 恰有 1 个 contentDescription 节点，合并树中无重复文本节点。
- 截图：`b3g-protocol-avatar-{1.0,1.3,2.0}.png`。2.0 七协议全文无缩写无裁剪。

## 同类扫描 — `maxLines = 1` 判定清单

- 基线（015f7416）113 hits → 本段改动 16 hits（14 处改 `maxLines = 2` / 换 `MiddleEllipsisText`，加 WelcomeScreen 2 处改条件 `copyMaxLines`）+ 保留（钉死/条件分支）3 hits + 豁免 94 hits = 113；当前 grep 97 hits = 保留 3 + 豁免 94。
- 改动 16 hits：`HubScreen.kt` 229/315/326（HubRow title、HubAboutRow title/subtitle → 2）；`AddPanel.kt` 164/172/217/224（AddTile / AddActionRow title+subtitle → 2）；`StarveilEntryRow.kt` 94（title → 2）；`ProfilesAddPanel.kt` 251（New group → 2）；`RuleEditorScreen.kt` 362（MatcherTile → 2）；`PerAppScreen.kt` 271（label → 2）、279（package → `MiddleEllipsisText`）；`RuleTestScreen.kt` 1246/1254（DoctorProblemRow title/cause → 2）；`WelcomeScreen.kt` 73/82（`copyMaxLines`：<1.5 单行、≥1.5 最多 3 行，测试 `WelcomeScreenReadabilityTest` + 截图 `b3-sweep-welcome-{1.0,1.3,2.0}.png`）。
- 保留（钉死/条件分支）3 hits：
  - `ui/StarveilShell.kt:242` — B2：<1.5 单行；≥1.5 标题最多 2 行、动作下一行。
  - `components/StarveilEntryRow.kt:118` — B3f：值上限不变，数字不省略（测试）。
  - `ProfilesScreen.kt:2155` — B3g：协议头像盒随字号增长，七协议全文（测试）。
- 豁免类别只用任务书四类：非文本 / 非主标签有意省略 / 非记法箭头 / 已有豁免。逐条判定如下：

| # | 命中（file:line） | 判定 | 理由 |
|---|---|---|---|
| 1 | `ui/AboutScreen.kt:363` | 豁免-非主标签有意省略 | 版本值，短文案 |
| 2 | `ui/StarveilNavBar.kt:212` | 豁免-非主标签有意省略 | 底部导航词 |
| 3 | `ui/StarveilShell.kt:242` | 保留（B2 条件分支） | <1.5 单行不变；≥1.5 标题独占整行最多 2 行，动作移到下一行（见 B2） |
| 4 | `widget/StarveilWidget.kt:133` | 豁免-非主标签有意省略 | 桌面小组件文案 |
| 5 | `widget/StarveilWidget.kt:140` | 豁免-非主标签有意省略 | 桌面小组件文案 |
| 6 | `components/AddPanel.kt:286` | 豁免-非主标签有意省略 | AddActionRow 次级说明（可见省略） |
| 7 | `components/ConnectionCore.kt:565` | 豁免-已有豁免 | 连接短结果（环形状态词） |
| 8 | `components/MiddleEllipsisText.kt:52` | 豁免-非文本 | measurer.measure |
| 9 | `components/MiddleEllipsisText.kt:60` | 豁免-非文本 | measurer.measure |
| 10 | `components/MiddleEllipsisText.kt:74` | 豁免-已有豁免 | 节点名省略号算法组件内部 Text（Clip 由算法精确控制） |
| 11 | `components/NodeChoiceList.kt:374` | 豁免-非主标签有意省略 | 节点选择器分组标题（tech，可见省略） |
| 12 | `components/NodeRow.kt:154` | 豁免-已有豁免 | 节点行短协议名（固定短词） |
| 13 | `components/NodeRow.kt:227` | 豁免-非主标签有意省略 | 11sp 节点元信息 |
| 14 | `components/SegmentedSubline.kt:268` | 豁免-非文本 | measurer.measure |
| 15 | `components/SegmentedSubline.kt:271` | 豁免-非文本 | measurer.measure |
| 16 | `components/SegmentedSubline.kt:306` | 豁免-已有豁免 | 连接短结果 / 链路描述分段 |
| 17 | `components/SegmentedSubline.kt:317` | 豁免-已有豁免 | 连接短结果 / 链路描述分段 |
| 18 | `components/SegmentedSubline.kt:347` | 豁免-已有豁免 | 连接短结果 / 链路描述分段 |
| 19 | `components/StarveilAutoRow.kt:73` | 豁免-非主标签有意省略 | 固定短标题 "Auto"（2.0 可容纳） |
| 20 | `components/StarveilAutoRow.kt:79` | 豁免-非主标签有意省略 | 副标题（可见省略） |
| 21 | `components/StarveilButton.kt:95` | 豁免-非主标签有意省略 | 按钮标签（可见省略） |
| 22 | `components/StarveilChip.kt:196` | 豁免-非主标签有意省略 | 控件标签：autoSize min 11sp 名义值固定 + 可见省略（B3a 长选中值） |
| 23 | `components/StarveilEntryRow.kt:118` | 保留（B3f 钉死） | 值上限 entryRowValueMaxWidth 不变；数字实测不省略且盒宽贴合，长标题占第 2 行 |
| 24 | `components/StarveilLatencyPill.kt:168` | 豁免-已有豁免 | 节点胶囊数字 / 延迟 |
| 25 | `components/StarveilPillAction.kt:71` | 豁免-非主标签有意省略 | 顶栏胶囊动作标签；B2 测试断言 1.5/2.0 全文不裁剪 |
| 26 | `components/StarveilSegmented.kt:142` | 豁免-非主标签有意省略 | 分段控件标签（固定短词 Live/All、Proxy/Direct/Reject） |
| 27 | `components/SwipeDeleteRow.kt:256` | 豁免-非主标签有意省略 | 滑动删除动作标签（固定短词） |
| 28 | `DashboardScreen.kt:648` | 豁免-非文本 | measurer.measure |
| 29 | `DashboardScreen.kt:702` | 豁免-非主标签有意省略 | 延迟值 |
| 30 | `HomeInfoSheet.kt:523` | 豁免-非主标签有意省略 | 国家代码值 |
| 31 | `HomeInfoSheet.kt:530` | 豁免-非主标签有意省略 | 分隔符 "·" |
| 32 | `HomeInfoSheet.kt:605` | 豁免-非文本 | measurer.measure |
| 33 | `HomeInfoSheet.kt:614` | 豁免-非文本 | measurer.measure |
| 34 | `HomeInfoSheet.kt:627` | 豁免-非文本 | measurer.measure |
| 35 | `HomeInfoSheet.kt:644` | 豁免-已有豁免 | 节点名省略号算法（middleEllipsis + Clip） |
| 36 | `HomeInfoSheet.kt:688` | 豁免-非记法箭头 | 信息面板流向箭头，非规则记法 |
| 37 | `HomeInfoSheet.kt:696` | 豁免-非主标签有意省略 | 数值 + 单位 |
| 38 | `HomeInfoSheet.kt:719` | 豁免-非主标签有意省略 | 分组标签（Subscription usage） |
| 39 | `HomeInfoSheet.kt:737` | 豁免-非主标签有意省略 | 时间戳 |
| 40 | `HomeInfoSheet.kt:920` | 豁免-非主标签有意省略 | 分组标签（Recently used） |
| 41 | `HomeInfoSheet.kt:976` | 豁免-非主标签有意省略 | 国家代码 |
| 42 | `HomeInfoSheet.kt:992` | 豁免-非主标签有意省略 | 延迟 / 健康值 |
| 43 | `NodePickerSheet.kt:400` | 豁免-非主标签有意省略 | 分组标题（tech 大写，可见省略） |
| 44 | `NodePickerSheet.kt:408` | 豁免-非主标签有意省略 | 计数 |
| 45 | `ProfileEditorScreen.kt:853` | 豁免-非主标签有意省略 | 编辑器控件标签（可见省略） |
| 46 | `LogsScreen.kt:383` | 豁免-非主标签有意省略 | 时间戳（mono 固定列宽） |
| 47 | `LogsScreen.kt:392` | 豁免-非主标签有意省略 | 级别单字母 |
| 48 | `LogsScreen.kt:417` | 豁免-非文本 | measurer.measure |
| 49 | `LogsScreen.kt:424` | 豁免-非文本 | measurer.measure |
| 50 | `ProfilesScreen.kt:1156` | 豁免-已有豁免 | 链路描述（chainState，可见省略） |
| 51 | `ProfilesScreen.kt:1702` | 豁免-非主标签有意省略 | 分组筛选芯片名 |
| 52 | `ProfilesScreen.kt:1708` | 豁免-非主标签有意省略 | 计数 |
| 53 | `ProfilesScreen.kt:1731` | 豁免-非主标签有意省略 | 分组头标题（与模式/计数/⋮ 同排，可见省略） |
| 54 | `ProfilesScreen.kt:1740` | 豁免-非主标签有意省略 | 分组模式标签 |
| 55 | `ProfilesScreen.kt:1747` | 豁免-非主标签有意省略 | 计数 |
| 56 | `ProfilesScreen.kt:1820` | 豁免-非主标签有意省略 | 分组头标题（与模式/计数/⋮ 同排，可见省略） |
| 57 | `ProfilesScreen.kt:1829` | 豁免-非主标签有意省略 | 分组模式标签 |
| 58 | `ProfilesScreen.kt:1836` | 豁免-非主标签有意省略 | 计数 |
| 59 | `ProfilesScreen.kt:2089` | 豁免-非主标签有意省略 | server:port 技术值（可见省略） |
| 60 | `ProfilesScreen.kt:2155` | 保留（B3g 钉死） | 协议头像标签 maxLines=1 保留，但盒宽高随字号增长；七协议 2.0 实测全文（见 B3g） |
| 61 | `ProfilesScreen.kt:2189` | 豁免-非主标签有意省略 | 协议族标签（固定短词） |
| 62 | `ProfilesScreen.kt:2552` | 豁免-非主标签有意省略 | 分组类型徽章（Local / Subscription） |
| 63 | `ProfilesScreen.kt:2621` | 豁免-非主标签有意省略 | 菜单项文本（可见省略） |
| 64 | `QrScannerScreen.kt:312` | 豁免-非主标签有意省略 | 扫描结果 URL（可见省略） |
| 65 | `FlowScreen.kt:240` | 豁免-非主标签有意省略 | 时间（mono） |
| 66 | `FlowScreen.kt:248` | 豁免-已有豁免 | 链路描述（流记录 label，可见省略） |
| 67 | `FlowScreen.kt:258` | 豁免-已有豁免 | 链路描述（规则脚注，可见省略） |
| 68 | `FlowScreen.kt:269` | 豁免-非主标签有意省略 | 结果短词（固定） |
| 69 | `RuleEditorScreen.kt:181` | 豁免-非主标签有意省略 | 固定短标题（New rule / Edit rule，2.0 可容纳） |
| 70 | `RulesScreen.kt:296` | 豁免-非主标签有意省略 | 市场说明（可见省略） |
| 71 | `RulesScreen.kt:337` | 豁免-非主标签有意省略 | 规则包标题（固定包名，可见省略） |
| 72 | `RulesScreen.kt:351` | 豁免-非主标签有意省略 | 动作短词（Proxy / Reject） |
| 73 | `RulesSecondaryScreens.kt:1005` | 豁免-非主标签有意省略 | 站点锁字段标签（tech） |
| 74 | `RulesSecondaryScreens.kt:1053` | 豁免-非主标签有意省略 | 域名胶囊（可见省略） |
| 75 | `RulesSecondaryScreens.kt:1084` | 豁免-已有豁免 | 节点胶囊文本（可见省略） |
| 76 | `RulesSecondaryScreens.kt:1267` | 豁免-非主标签有意省略 | 兜底动作值（Direct / Proxy / Reject 短词） |
| 77 | `ConnectionsScreen.kt:436` | 豁免-非主标签有意省略 | 延迟值 |
| 78 | `ConnectionsScreen.kt:635` | 豁免-非主标签有意省略 | 下拉项：可见省略 + TalkBack 全文（B3a 同法） |
| 79 | `DnsLogScreen.kt:252` | 豁免-非主标签有意省略 | 时间（mono） |
| 80 | `DnsLogScreen.kt:259` | 豁免-非主标签有意省略 | DNS 数据行 host（可见省略） |
| 81 | `DnsLogScreen.kt:267` | 豁免-非主标签有意省略 | 耗时值 |
| 82 | `DnsLogScreen.kt:278` | 豁免-非主标签有意省略 | 解析器（可见省略） |
| 83 | `DnsLogScreen.kt:291` | 豁免-非主标签有意省略 | 结果短词（固定） |
| 84 | `PerAppScreen.kt:297` | 豁免-非主标签有意省略 | 目标值（上限 entryRowValueMaxWidth 钉死，可见省略） |
| 85 | `RuleHitsScreen.kt:206` | 豁免-非主标签有意省略 | 命中数据行规则文本（可见省略） |
| 86 | `RuleHitsScreen.kt:215` | 豁免-非主标签有意省略 | 命中副标题（可见省略） |
| 87 | `RuleHitsScreen.kt:226` | 豁免-非主标签有意省略 | 计数 |
| 88 | `RuleTestScreen.kt:1087` | 豁免-非主标签有意省略 | 会话流量短格式 |
| 89 | `RuleTestScreen.kt:1152` | 豁免-非主标签有意省略 | 诊断状态行（可见省略） |
| 90 | `RuleTestScreen.kt:1183` | 豁免-非主标签有意省略 | 诊断清洁行（可见省略） |
| 91 | `RuleTestScreen.kt:861` | 豁免-非主标签有意省略 | 动作提示短词 "To do" |
| 92 | `RuleTestScreen.kt:897` | 豁免-非主标签有意省略 | 正常项计数行（可见省略） |
| 93 | `RuleTestScreen.kt:923` | 豁免-非主标签有意省略 | 正常项文本（可见省略） |
| 94 | `RuleTestScreen.kt:949` | 豁免-非主标签有意省略 | 服务分组标题（可见省略） |
| 95 | `RuleTestScreen.kt:975` | 豁免-非主标签有意省略 | 服务名（可见省略） |
| 96 | `RuleTestScreen.kt:990` | 豁免-非主标签有意省略 | 服务状态（可见省略） |
| 97 | `RuleTestScreen.kt:999` | 豁免-非主标签有意省略 | 延迟值（tnum） |

## 回归与约束核对

- 冻结项逐条：芯片 1.0 等宽一行（B3a 测试）；开关跟随主题未改；计数同源未改；Z12.1/Z13 首页与环（未触碰）；冷灰 #F2F2F7 与五主题色未改；开关灰轨白球+1dp 内描边未改；图标环 68%、Nodes 分组头一个 ⋮ / 行内无 ⋮、Rules 索引六项、More 图标中性、通配符 `*.domain` 输入、最近流 100 条、可点有容器/选中实心、节点名省略算法、字体、Motion token、订阅节点删除语义、EntryRow onClick 必填、48dp 触控目标均未触碰；仅 B1 tile 高度从字面量 48.dp 改为 token `StarveilSpacing.touchTarget`，B2 动作行 `heightIn(min = touchTarget)`。
- 相关既有测试回归（均通过，未修改既有断言）：`ChipWidthTest`、`AddPanelPreviewTest`、`DisambiguationTest`、`RulesScreensCaptureTest`、`ConnectionsFilterTest`、`ConnectionsFormatTest`、`NavRtlTest`。
- 新增测试：`RuleEditorMatcherTest`、`StarveilTopBarTest`、`ConnectionsFiltersLayoutTest`、`DiagnosticsReadabilityTest`、`PerAppRowTest`、`HubRowReadabilityTest`、`AddPanelReadabilityTest`、`EntryRowReadabilityTest`、`ProtocolAvatarReadabilityTest`、`WelcomeScreenReadabilityTest`。
- 文案改动：无（三语字符串未改；`checkTranslations` 10 modules / 1189 strings 全通过）；`uiTokenCheck` 通过（14 个既有 dp 债文件均在 baseline）；`motionTokenCheck` 通过（47 文件）。
- 截图清单（54 张）：`b1-matcher-1.0-en.png`, `b1-matcher-1.3-en.png`, `b1-matcher-2.0-en.png`, `b1-matcher-2.0-zh-Hans.png`, `b2-topbar-connections-1.0.png`, `b2-topbar-connections-1.3.png`, `b2-topbar-connections-1.5.png`, `b2-topbar-connections-2.0.png`, `b2-topbar-custom-1.0.png`, `b2-topbar-custom-1.3.png`, `b2-topbar-custom-1.5.png`, `b2-topbar-custom-2.0.png`, `b2-topbar-dnslog-1.0.png`, `b2-topbar-dnslog-1.3.png`, `b2-topbar-dnslog-1.5.png`, `b2-topbar-dnslog-2.0.png`, `b2-topbar-logs-1.0.png`, `b2-topbar-logs-1.3.png`, `b2-topbar-logs-1.5.png`, `b2-topbar-logs-2.0.png`, `b2-topbar-nodes-1.0.png`, `b2-topbar-nodes-1.3.png`, `b2-topbar-nodes-1.5.png`, `b2-topbar-nodes-2.0.png`, `b2-topbar-sitelocks-1.0.png`, `b2-topbar-sitelocks-1.3.png`, `b2-topbar-sitelocks-1.5.png`, `b2-topbar-sitelocks-2.0.png`, `b3-sweep-welcome-1.0.png`, `b3-sweep-welcome-1.3.png`, `b3-sweep-welcome-2.0.png`, `b3a-connections-filters-1.0.png`, `b3a-connections-filters-1.3.png`, `b3a-connections-filters-2.0.png`, `b3a-connections-long-selected-2.0.png`, `b3b-diagnostics-1.0.png`, `b3b-diagnostics-1.3.png`, `b3b-diagnostics-2.0.png`, `b3c-perapp-1.0.png`, `b3c-perapp-1.3.png`, `b3c-perapp-2.0.png`, `b3d-more-1.0.png`, `b3d-more-1.3.png`, `b3d-more-2.0.png`, `b3e-addpanel-1.0.png`, `b3e-addpanel-1.3.png`, `b3e-addpanel-2.0.png`, `b3e-addpanel-new-group-2.0.png`, `b3f-entryrow-1.0.png`, `b3f-entryrow-1.3.png`, `b3f-entryrow-2.0.png`, `b3g-protocol-avatar-1.0.png`, `b3g-protocol-avatar-1.3.png`, `b3g-protocol-avatar-2.0.png`
- 真机声明：全部布局/截图证据来自 Robolectric 模拟器（360dp×800dp）；TalkBack 朗读、D-pad 焦点顺序、真实字体渲染未在真机验证（本段无可用真机）。

# 1.0.15 B 段证据（z45② 节点页头压缩 + 控件条分组语言）

- 基线：`main` `6bace396`（A 段 PR #181 合并后，E 段 PR #180 已在基线内）；分支 `feat/1.0.15-b`
- 构建/测试命令：`GOMAXPROCS=2 ./gradlew --no-daemon --no-parallel -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=768m" :core:ui:testDebugUnitTest :feature:profiles:testDebugUnitTest uiTokenCheck motionTokenCheck checkTranslations`
- 本段结果：`:core:ui:testDebugUnitTest` 绿、`:feature:profiles:testDebugUnitTest` 87/87 绿（含新增 `BControlBarTest` 11 例）、`uiTokenCheck` / `motionTokenCheck` / `checkTranslations` 绿；`ProfilesRGoldenTest` 3 份 golden 因控件条按预期替换已重生成并随本段提交。
- 截图均为 Robolectric NATIVE 360×800（密度 3.0，1080×2400px），落在本目录 `b-*.png`（33 张，见文末索引）；弹层截图按「页面 + 遮罩 + 弹层窗口」合成（`ShadowDialog.getLatestDialog()` 的 decor 绘制在页面之上）。

## 改动摘要

- 新增 `core/ui/.../components/NodeControlBar.kt`：节点页唯一控件条。左=分组胶囊（组名 + 带单位计数 + 12×12 下箭头），右=手动/自动最快连体分段（两颗等宽、同高、选中最实），双容器 + 中间弹性留白（≥12dp），无任何竖线/发丝线。
- `StarveilSpacing` 新增 token：`controlArrowSize = 12.dp`、`controlInset = 6.dp`（后者的宽度账见下文）。
- `ProfilesScreen.kt`：删除旧页头三区（搜索框行、分组 tabs `GroupTabsRow/GroupTab`、`ActiveGroupCaption`、`AutoCard`）；顶栏保留 添加 / 刷新，新增放大镜（展开/收起搜索，筛选激活时带圆点）；搜索展开行保留 `SearchFilterBar`（输入、清除、筛选按钮+激活圆点）并加 Cancel 文字按钮；控件条取代 tabs+AutoCard；新增胶囊菜单（ModalBottomSheet，行高 56dp，含「全部/各分组/不分组」+ 底部「新建分组」，每行组名+带单位计数+当前标记 ✓+行尾 ⋮ 管理入口）与组行尾 ⋮ 管理菜单（订阅组：刷新订阅/重命名/删除；手动组：重命名/删除）；组 sheet 保留三档 chips 与连接/停止，重命名/删除/刷新移入行尾 ⋮；删除当前组后落点=「不分组」+ 手动模式。
- `ProfilesViewModel.kt`：新增 `NodeFilter.Ungrouped`、`filterUngrouped()`；`deleteGroup` 删除当前过滤组时改为 `NodeFilter.Ungrouped` + `NodeSelectionMode.MANUAL`（原为 `NodeFilter.All`）。
- 三语字符串各新增 5 条：`profiles_control_manual`（Manual/手动/手動）、`profiles_control_auto`（Auto fastest/自动最快/自動最快）、`profiles_search_open`（Search nodes/搜索节点/搜尋節點）、`profiles_search_cancel`（Cancel/取消/取消）、`profiles_group_menu_title`（Groups/分组/分組）。

## B 页头量距（定义与实测，Robolectric 360×800）

- 端点定义（补则 3）：标题槽底（`title-slot` 56dp）→ 首节点卡顶（`node-card-1`）= 96±2dp。折叠态全部元素枚举：
  1. 标题槽底 → 控件条触控顶：`titleToContent` 20dp；
  2. 控件条触控高：48dp（视觉胶囊 40dp 垂直居中，热区不压缩）；
  3. 控件条底 → 组头 `profile-group-header` 顶：0dp（列表 `top = none`）；
  4. 组头高：`rowTitle` lineHeight 20dp；
  5. 组头底 → 首卡顶：8dp（`groupLabelToCard`）。
  合计 20 + 48 + 0 + 20 + 8 = **96dp**（`BControlBarTest.header is 96dp...` 断言 96±2；`D2GroupCountTest` 逐段断言 20/48/0/8/8/24）。
- 3 节点 fixture：360×800 / 1.0 / 同组（订阅组，3 节点，真实长名+副行+延迟 pill+选中态）/ 含底栏（`bottom-dock` 66dp）：card1→card2、card2→card3 各 8dp，`card3.bottom <= dock.top`（3 卡完整高于底栏）。
- 搜索展开态：`Spacer(secondaryTitleToContent - topProgressHeight = 10) + 搜索行 48 + Spacer 8 + 控件条 48 + 组头 20 + 8 = 142dp ≤ 144dp`（`BControlBarTest` 断言 ≤146 且 >100；控件条保留、筛选激活圆点在筛选按钮上、收起后放大镜带圆点）。
- 大字号（fontScale 1.3/1.5/2.0）：控件条触控 48 固定、组头 lineHeight 随字号 26/30/40dp → 标题→首卡 = 102/106/116dp，均 ≤144dp（`BControlBarTest` 矩阵断言 ≤146；截图 `b-controls-{zh,en}-{1.3,1.5,2.0}-*`）。
- 空态/加载态：节点页空态沿用既有居中 `NodesEmptyState`（不显示控件条，B 未改）；B 段量距只针对有数据态，空态居中豁免声明。

## 控件条视觉与几何断言（`BControlBarTest`）

| 项 | 断言 | 实测/结果 |
|---|---|---|
| 双容器视觉高 | 各 40dp（`chipHeight`，非 PillAction 36），顶边对齐差 ≤1dp | 40/40，顶边 80.0/80.0 |
| 热区 | 各 48dp 高，互不重叠（左胶囊热区 vs 手动/自动热区） | 48/48/48，相邻不重叠 |
| 左右贴边 | 左胶囊 left=16dp、右分段 right=344dp（LTR）；RTL 镜像为胶囊 right=344、分段 left=16 | 通过（zh/en/zh-Hant/RTL） |
| 容器间距 | ≥12dp（弹性留白，不拉伸容器；短组名留白增大） | zh 1.0 实测 84dp；en 长名 12.0–12.3dp |
| 分段等宽连体 | 两颗宽差 ≤1dp（实测 0dp），分段间间隙 ≈0（连体），整组宽 = 2×92dp（en） | 通过 |
| 无竖线/divider | 像素列扫描分段接缝 ±12dp、视觉顶+6dp 行：所有像素均属未选底或选中实填，无第三色列 | 通过（zh/en/RTL） |
| 选中态 | 主题色实填（`accentStrong`）+ 白字；未选透明底 + `ink2` | 通过 |
| 白字对比度 | `ContrastTest` 既有断言：白字对 `accentStrong` 五主题色最差值 ≥4.5（INK_BLUE 5.27 / MIST_PURPLE 5.12 / MOSS_GREEN 5.18 / CLAY 5.12 / GRAPHITE 7.06） | 未改主题色，沿用通过 |
| 下箭头 | 墨盒 12×12dp | 12.0×12.0 |
| 计数 | 原文带单位「· N 个节点」/「· N nodes」/「· N 個節點」（单数用 `_one`），不省略 | 通过（`isLineEllipsized=false`） |
| 读屏 | 左胶囊 `contentDescription` = 「组名，N 个节点」/「name, N nodes」；右分段 `selectableGroup` + `Role.RadioButton`，任一时刻恰一颗 selected | 通过（三语） |
| 手动语义 | 点「手动」取消 AUTO、写 `MANUAL`、当前节点不变（selectedId / selectedProfileId 不变） | 通过 |
| 搜索真过滤 | 收藏筛选后仅收藏节点、放大镜圆点；展开后输入 Osaka 与收藏交集为空；Cancel 清查询关框保筛选且圆点仍在；筛选按钮打开筛选弹层、清除筛选恢复全部 | 通过 |

## 宽度账（360dp / 1.0，Inter 字体在主题内实测）

`NodeControlBar` 内所有文字宽度由 `TextMeasurer` 用主题字体实测（与截图像素一致）：

| 文本 | 样式 | 实测宽 |
|---|---|---|
| `Auto fastest` | 14sp Medium（控件条标签） | 80.00dp |
| `Manual` | 14sp Medium | 48.67dp |
| `Subs…`（组名 4 字 + 省略号） | 14sp Medium | 45.33dp |
| `…` | 14sp Medium | 12.00dp |
| `· 3 nodes` | 14sp Medium | 61.33dp |
| `· 3 nodes` | `rowSub` 12.5sp Regular | 54.33dp |
| `· 3 nodes` | `tech` 11sp + 0.4sp（基线旧组头计数同款） | 52.00dp |

- **矛盾点（实测）**：若按补则 3 的「容器横内边距 12dp + 14sp 计数」：分段宽 = 2×(80+24) = 208dp，胶囊可用 = 328 − 208 − 12 = 108dp；胶囊内 12dp 内边距下内容区 84dp，而仅「4 字+省略号 45.33 + 14sp 计数 61.33 + 箭头 12」就需 118.66dp（即使计数降到 11sp 也需 24+45.33+2+52+2+12 = 137.33 > 108）。即 12dp 内边距下 360dp/en 不可能同时满足「双容器同屏 + 左胶囊至少 4 字 + 计数 + 分段标签全文」。
- **裁定**（写入本证据供复核）：
  - 标签字号不动：`Manual` / `Auto fastest` 保持 14sp Medium（不缩字号达标）；组名保持 14sp Medium；
  - 计数改用基线旧组头已有的技术计数样式 `tech.copy(letterSpacing = 0.4.sp)`（11sp，`ink`），宽度 52.00dp；
  - 两容器横内边距取 6dp（token `controlInset`），内间距 2dp（`xxs`）。
  - 结果：分段 = 2×(80 + 2×6) = 184.00dp；胶囊 = 6 + 45.33 + 2 + 52.00 + 2 + 12 + 6 = 125.33dp（因组名文本在 132dp 可用宽内取满，实测胶囊占 16.0→147.7 = 131.7dp，右分段 160.0→344.0 = 184.0dp，间距 12.0–12.3dp；组名显示「Subs…」4 字+省略号，计数「· 3 nodes」完整）。
  - zh 1.0：胶囊 16.0→124.0（108dp），分段 208.0→344.0（136dp = 2×68），中间留白 84dp（弹性 ≥12）；zh-Hant 同构，标签 手動/自動最快，计数「· 3 個節點」。
  - 截图：`b-controls-en-1.0-long-name-light.png`（en 长组名）、`b-controls-en-1.0-light.png`、`b-controls-zh-1.0-light.png`、`b-controls-zh-hant-1.0-light.png`、`b-controls-rtl-zh-1.0-light.png`。

## 宽度矩阵（1.0 / 1.3 / 1.5 / 2.0 × zh/en × light/dark/black）

- **1.0/360**：双容器完整同屏（左右贴 16dp、间距 ≥12dp、两容器均在视口内），不横滚；zh/en 均断言。
- **1.3/1.5/2.0**：统一选择「横滚」方案（全档一致，未选两行）；`control-scroll` 存在，字体不缩小（随 fontScale 放大）；选中段自动滚入视口（AUTO 滚到末端、MANUAL 滚到起点），AUTO 触控区完全在 0..360dp 内（断言 `autoTouch.left >= -0.5 && right <= 360.5`）。1.3/1.5 时胶囊可滚出左缘（如 zh 1.3 首帧见「· 3 个节点 ⌄」，向左滑可见组名）；页头预算 102/106/116dp ≤144dp。
- 三语 × 四档 × 三主题共 24 张截图（`b-controls-{zh,en}-{1.0,1.3,1.5,2.0}-{light,dark,black}.png`）；dark 用深色主题、black 用纯黑主题（容器 `segBg` 与页底可辨）。
- RTL：两容器镜像换位（胶囊贴右、分段贴左），分段内序镜像（自动在左、手动在右），间距 ≥12dp，无竖线（`b-controls-rtl-zh-1.0-light.png`）。

## 功能等价：改前 → 改后五列表

| 入口 | 展示信息 | 点击行为 | 作用域 | 失败态 |
|---|---|---|---|---|
| 顶栏 ＋（添加） | 图标按钮不变 | 打开添加面板（`ProfilesAddPanel`） | 全页 | 无变化 |
| 顶栏 刷新 | 图标按钮不变 | `refreshAll()` 刷新订阅/测速（基线行为） | 全页 | 基线提示不变 |
| 顶栏 ⋮（新建分组/按地区） | 基线 UI 树中已不存在：顶栏 ⋮ 于 1.0.12（`1a86a15a`）移除；按地区入口于 1.0.10（`2095309e`）移除 | 「新建分组」改由胶囊菜单底部行 + 添加面板底部行双入口（与补则 3 一致）；「按地区」**废除不复活**（`profiles_group_by_region` 字符串与 `groupByRegion()` 保留但无 UI 入口，基线即如此） | — | — |
| 标题行放大镜（新） | 图标按钮；筛选（收藏/国家）激活时右上角 6dp 圆点（`profiles-search-filter-dot`） | 切换搜索行展开/收起（`searchOpen`，`rememberSaveable`） | 节点列表 | — |
| 搜索展开行：输入框 | `StarveilSearchField` 占位「搜索节点/取消」；非空显示清除 ✕ | 输入实时过滤列表（`setQuery`）；清除 ✕ 清查询（`clearQuery`） | 当前过滤内 | 无匹配显示既有空态 |
| 搜索展开行：筛选按钮 + 激活圆点 | `StarveilSearchField` trailing 保留原筛选图标（18dp），激活时 tint=accent 并显示 6dp 圆点（`profiles-filter-active-dot`） | 打开筛选弹层（`FilterSheet`：仅收藏开关 + 国家 chips + 清除筛选） | 全列表 | 基线行为不变 |
| 搜索展开行：Cancel | 文字按钮（`rowSub`，`selInk`） | 清查询 + 收起搜索行，**保留筛选**（圆点仍在放大镜上） | 节点列表 | — |
| 分组 tabs（全部/各组计数） | 旧 `GroupTabsRow` 整行删除；改为左胶囊：「组名 · N 个节点 ⌄」 | 点胶囊打开分组菜单（ModalBottomSheet） | 列表过滤 + 当前组 | 组被删后落「不分组」 |
| ActiveGroupCaption ⋮ | 旧独立行删除；⋮ 并入胶囊菜单当前组行尾（`group-menu-actions`，56dp 行） | 打开该组管理菜单 | 该组（非当前组也可管理，无需切换） | — |
| AutoCard（自动选最快卡） | 旧卡片标题+副标题「当前：手动选择/正在挑选/当前：节点 · ms」删除；改为右分段「手动｜自动最快」，选中段实填白字 | 点「自动最快」= `setSelectionMode(AUTO)`（与旧 AutoCard `onClick` 同一调用）；点「手动」= `setSelectionMode(MANUAL)`（取消 AUTO、当前节点不变） | 全局选节点模式 | 无节点/全失败/重复点/分组断开见下节 |
| 分组 sheet（三档 + 连接/停止） | 组名 + 类型徽标 + 「N 个节点」+ 文件夹/手动选择/最快 chips + 当前模式说明 + 连接/停止行 | 由胶囊菜单**该组行**点入打开；chips 即点即生效（`setGroupMode`）；连接/停止切换 `selectGroup/stopUsingGroup` | 该组 | — |
| 组行尾 ⋮ 管理菜单 | 订阅组：刷新订阅 / 重命名 / 删除；手动组（文件夹）：重命名 / 删除（无刷新） | 刷新订阅=`refreshSubscription`；重命名/删除打开既有对话框；非当前组可直接管理不需先切换 | 该组 | 删除当前组→不分组+手动 |
| 新建分组 | 胶囊菜单底部行（带 + 图标）+ 添加面板底部行双入口 | 打开既有新建分组对话框（`GroupNameDialog`） | 全局 | 校验/失败态沿用基线 |
| 不分组（新行） | 胶囊菜单「不分组 · N 个节点」 | `filterUngrouped()` 仅显示不属于任何组的节点 | 列表过滤 | — |

### 自动最快语义迁移（基线 AutoCard 行为逐项断言）

`ProfilesViewModelTest` 新增 2 例（另有既有 picker 测试）：

| 场景 | 断言 | 结果 |
|---|---|---|
| 未选中任何节点时点自动最快 | picker 决策并写入 `selectedProfileId`（最快节点） | 通过 |
| 当前节点明显更慢（100 vs 300ms） | 切换到更快节点 | 通过 |
| 当前节点在粘性余量内（100 vs 105ms，margin 3） | 不切换，保持当前 | 通过 |
| 已是 AUTO 时重复点自动最快 | 仍运行 picker（陈旧慢选择会被再次纠正） | 通过 |
| 无节点 | picker 返回 null，模式仍写 AUTO，选择不变、不崩溃 | 通过 |
| 全部节点失败 | 仍选出「最快恢复」节点（非 no-op） | 通过 |
| 当前连接目标是分组（`selectedGroupId` 设值、无节点选择） | 自动选出可用节点 | 通过 |
| 点手动 | 模式写 MANUAL，当前节点与 `selectedProfileId` 不变 | 通过（VM + UI 各 1 例） |

### 分组管理矩阵（订阅组 vs 手动组）

| 能力 | 订阅组（`subscriptionUrl` 非空） | 手动组/文件夹 | 断言 |
|---|---|---|---|
| 行尾 ⋮ | 有 | 有 | 菜单行 `group-menu-actions` 恰 2 个 |
| 刷新订阅 | 有 | 无 | 文件夹菜单无「刷新订阅」 |
| 重命名 | 有 | 有 | 菜单项存在；点开打开对话框（`ShadowDialog` 非空） |
| 删除 | 有 | 有 | 确认对话框截图 `b-delete-confirm-zh-1.0-light.png` |
| 非当前组管理 | 不需切换过滤即可管理 | 同左 | 断言删除非当前组后 filter 与 mode 不变 |
| 删除当前组 | 过滤→`Ungrouped`，模式→`MANUAL`，胶囊显示「不分组 · 1 个节点」，只余未分组节点 | 同左 | VM + UI 断言；截图 `b-delete-current-landing-zh-1.0-light.png` |
| 新建分组 | 胶囊菜单底部 + 添加面板底部 | — | UI 断言存在且可点开对话框 |
| 胶囊菜单 | ModalBottomSheet，行高 56dp，组名 + 「· N 个节点」+ 当前标记 ✓（恰 1 个，位于当前行） | 同左 | 4 行（全部/订阅组/备用组/不分组）均 56dp；截图 `b-capsule-menu-zh-1.0-light.png` |

## 全 App 控件条 / 分段 / 筛选条全扫（grep 分母 + 逐条维数判定）

grep 命令：`grep -rn "StarveilSegmented(\|StarveilChipRow(\|StarveilChip(\|Role\.Tab\|Role\.RadioButton\|selectableGroup" --include=*.kt app core feature | grep -v /test/`（`SegmentedSubline` 是文本截断排版组件，非控件，单列排除）。分母 = 22 个控件点（含 B 新控件与 DNS 五颗）：

| # | 位置 | 控件 | 维数/语义 | 判定 |
|---|---|---|---|---|
| 1 | `NodeControlBar`（新 B） | 分组胶囊 + 手动/自动分段 | 两维可同时生效（分组过滤 × 模式）→ 双容器+≥12 留白；模式互斥单选 → 连体等宽分段 | **合规（本段新增）** |
| 2 | `LogsScreen` 等级 chips（全部/DEBUG/INFO/WARN/ERROR） | 等宽 chips 行（≥1.3 横滚） | 单维单选 | **声明例外**：保持等距统一、不加宽、不加线（补则 1 点名） |
| 3 | `DnsLogScreen` 五视图（全部/异常/最近/最常/最慢） | 纯文字单选 Tab（当前等分 `weight(1f)`，下划线=墨宽） | 单维单选 + 语义分界（过滤｜排序）→ 纯文字 + 异常—最近加宽留白 | 基线；**C 段按原型重做**（16/36 墨盒间距、2dp 下划线、中点热区），本段未改 |
| 4 | `RuleEditorScreen` RuleAction | `StarveilSegmented` | 单维单选 | 合规（连体分段） |
| 5 | `ConnectionsScreen` 仅活跃/全部 | `StarveilSegmented` | 单维单选 | 合规（连体分段） |
| 6 | `ProfilesScreen` 分组 sheet 三档模式 | `StarveilChipRow` 3 颗等距 chip | 单维单选 | 合规（等距 chip，无连体误导、无竖线） |
| 7 | `ProfilesScreen` 筛选 sheet 国家 chips | `FlowRow` 等距 chip | 单维单选（可取消） | 合规 |
| 8 | `RulesSecondaryScreens` 站点锁预设 chips | 横滚等距 chip | 多选（并集添加，可同时生效） | 合规（独立 chip，非连体） |
| 9 | `FlowScreen` FlowFilter chips | 等宽等距 chip | 单维单选 | 合规 |
| 10 | `ScenesScreen` Wi-Fi/移动 触发 chips | 两颗等宽等距 chip | 单维单选 | 合规（等距 chip） |
| 11 | `ScenesScreen` 已知 SSID chips | `FlowRow` 等距 chip | 多选（逐个开关） | 合规（独立 chip） |
| 12 | `ScenesScreen` 目标节点单选 | `StarveilRadio` 列表 | 单维单选 | 合规 |
| 13 | `RuleTestScreen` 示例域名 chips | 等宽/大字号横滚 chip | 单维单选 | 合规 |
| 14 | `ConnectionsScreen` 过滤下拉（应用/节点/结果） | `StarveilChip` 触发 + `StarveilDropdownMenu` | 单维单选 | 合规 |
| 15 | `ProfileEditorScreen` 选项 chips（协议/传输等） | `FlowRow` 等距 chip | 单维单选 | 合规 |
| 16 | `RulesScreen` 预设行 | `Role.RadioButton` 列表行 | 单维单选 | 合规 |
| 17 | `RuleEditorScreen` MatcherGrid | 2×2 等宽 tile，`Role.RadioButton` | 单维单选（4 选 1） | 合规（统一 tile，无竖线） |
| 18 | `SettingsScreen` 主题模式预览（ModePreviewOption / PureBlackOptionPreview） | 单选预览 tile | 单维单选 | 合规 |
| 19 | `SettingsScreen` 主题色点（ThemeColorDot / ThemeColorEditor） | 色点单选 | 单维单选 | 合规 |
| 20 | `StarveilNavBar` 底部导航 | `Role.Tab` | 导航单选 | 合规（导航非筛选控件条） |
| 21 | `ProfilesScreen` 筛选「仅收藏」 | `Switch` | 独立布尔 | 合规（非控件条） |
| 22 | `StarveilRadio` 组件自身 | `Role.RadioButton` | 单维单选 | 合规 |

- 判据：两维可同时生效→双容器+留白；多选→独立 chip（禁连体）；单维单选→连体分段/统一纯文字/等距 chip；语义分界只用加宽留白不用竖线。日志等级 chip 为声明例外。
- 未发现除节点页控件条外需要改为双容器的两维控件；DNS 五颗归 C 段重做并在复扫 PR 复核。

## B1 98 / 复扫衔接

- 本段不新增/关闭 B1 98 项；B 新增的文本表面（控件条标签/计数、胶囊菜单行与标题、行尾管理菜单、搜索 Cancel、组 sheet 文案）在 A–D 完成后的独立复扫 PR 中按新表面逐项编号并入分母（与 E 的 98+ 项互斥编号）。
- B 删除了 `GroupTab`（E 段先行证据中涉及该组件的条目），复扫 PR 必须用 `NodeControlBar` 新组件重验对应项（含 `visualRippleClip` 视觉高、焦点环、读屏、三语 × 1.0/1.3/1.5/2.0）。
- 本段新增 `VisualRippleClip` 调用点：左胶囊（视觉高 40）、手动/自动分段（视觉高 40）；焦点环：左胶囊 `focusRingRadiusPill`、两分段 `focusRingRadiusPill`；读屏：左胶囊 `contentDescription`，分段 `Role.RadioButton` + `selectableGroup`——均列入复扫 PR 的 VisualRipple/焦点环/读屏全量分母。
- 复扫 PR 证据 commit 取 squash 后 main HEAD；本段证据对应 `feat/1.0.15-b`（基线 `6bace396`）。

## 新增/更新测试

- 新增 `feature/profiles/.../BControlBarTest.kt`（11 例）：页头 96dp/3 卡含底栏、en 1.0 双容器+4 字+完整计数、zh/en 宽度×主题矩阵（1.0/1.3/1.5/2.0 × light/dark/black）、zh-Hant、RTL、手动语义、搜索展开/过滤/Cancel/筛选弹层、胶囊菜单（56dp 行/当前标记/计数/行尾动作/新建分组）、组 sheet 与删除当前组落点、新建分组入口。
- 更新 `D2GroupCountTest.kt`（4 例）：旧 tabs/AutoCard 间距改为 B 控件条 20/48/0/8/8/24 与胶囊计数/读屏断言。
- 更新 `ProfilesViewModelTest.kt`：`FakePreferences` 补 `nodeSelectionMode`；新增 `filter ungrouped...`、`deleting the current group lands on no group and manual mode`、`deleting a non-current group keeps the current filter and mode`、`auto fastest runs the picker...`、`auto fastest handles no nodes...`；原 `deleting a group removes its nodes and drops the filter` 期望 `NodeFilter.All` → `NodeFilter.Ungrouped`（B 有意变更）。
- 更新 `ProfilesRGoldenTest.kt`：`AutoCard` ×2 换成 `NodeControlBar` ×2；3 份 golden 重生成（`docs/ui-baselines/r-round/profiles/profiles-components-{light,dark,black}.png`）。

## 截图索引（`docs/evidence/1.0.15/`，33 张）

- 页头与控件条：`b-header-3nodes-zh-1.0-light.png`（3 节点+底栏，96dp）、`b-controls-en-1.0-long-name-light.png`（en 长名「Subs… · 3 nodes」+ 分段全文）、`b-controls-zh-hant-1.0-light.png`、`b-controls-rtl-zh-1.0-light.png`。
- 宽度×主题矩阵：`b-controls-{zh,en}-{1.0,1.3,1.5,2.0}-{light,dark,black}.png`（24 张）。
- 搜索：`b-search-open-zh-1.0-light.png`（搜索行+筛选按钮+激活圆点+Cancel+控件条）。
- 菜单与弹层：`b-capsule-menu-zh-1.0-light.png`（56dp 行/当前标记 ✓/行尾 ⋮/新建分组）、`b-group-sheet-zh-1.0-light.png`（三档 chips+连接/停止）、`b-delete-confirm-zh-1.0-light.png`。
- 删除落点：`b-delete-current-landing-zh-1.0-light.png`（「不分组 · 1 个节点」+ 手动选中）。

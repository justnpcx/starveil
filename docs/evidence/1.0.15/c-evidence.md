# 1.0.15 C 段证据（z45③ DNS 最近分组 + 五视图条 + 日志右缘）

- 基线：`main` `ad4b9d5a`（B 段 PR #182 合并后；E/A/B 已在基线内）；分支 `feat/1.0.15-c`
- 构建/测试命令：`GOMAXPROCS=2 ./gradlew --no-daemon --no-parallel -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=768m" <tasks>`
- 本段结果：
  - `:feature:settings:testDebugUnitTest` 全量 → PASS（91 tests；含新增 `DnsLogCTest` 12 例，`DnsLogE1Test` 8 例、`DnsLogModelTest` 6 例）
  - `:feature:logs:testDebugUnitTest` → PASS（12 tests）
  - `:core:ui:testDebugUnitTest` → PASS（157 tests）
  - `:feature:editor:testDebugUnitTest` → PASS（25 tests，含 `SecondaryScaffoldEditorTest` 的 `pill-capsule` 断言）
  - `:app:testDebugUnitTest` → PASS（60 tests，含新增 `LogsRightEdgeCTest` 1 例、`TopBarC3Test` 3 例、`StarveilTopBarTest` 1 例）
  - `uiTokenCheck` / `motionTokenCheck` / `checkTranslations` → PASS（新增 DNS token 均在 `Spacing.kt`；`measureInkColumns` 的探针色改用 `StarveilColors.ink`，无裸 `Color.Black`）
- 截图均为 Robolectric NATIVE 360×800（密度 3.0，1080×2400px），落在本目录 `c-*.png`（54 张：50 张 DNS + 4 张日志，见文末索引）。

## 改动摘要

- `feature/settings/.../DnsLogModel.kt`：五视图统一「按域名分组」；`dnsViewGroups(view, groups)`：
  - `ALL` = 分组按最近时间序（`lastAtMs` 降序，并列按 host）；`RECENT` = 同一分组最近序（`DnsView.RECENT -> emptyList()` 与平铺 `dnsViewEntries` 已删除）；`ANOMALY` = `isAnomaly`（失败或最慢 ≥400ms），失败无耗时置顶，其余按最慢单次降序；`MOST` = 次数降序（并列最近倒序）；`SLOWEST` = 最慢单次降序（并列最近倒序）。
- `feature/settings/.../DnsLogScreen.kt`：
  - 五视图条 `DnsViewTabs` 重做：14sp 纯文字单选（`Role.Tab`，`selectable`），同字号同字重（选中 `SemiBold` + `Normal` 其余，经 `withWeight` 真实换字族）；无底轨、无竖分界线、无双容器；基准相邻**墨盒**间距 16dp、`异常—最近` 36dp（+20dp）；下划线宽 = 选中粗体墨宽、粗 2dp（`StarveilSpacing.xxs`）、主题色 `accent`，不伸入间距；热区 48dp、以相邻墨盒间距中点为界非对称划分、互不重叠（未用 `minimumInteractiveComponentSize`）；窄屏/大字号放不下时横滚（`dns-tabs-scroll`）并按选中项最小滚动自动滚入，保持宽距 20 不压缩。
  - 墨盒解算：`measureInkColumns` 用 Compose `TextMeasurer` + `drawText` 把标签（Regular/SemiBold 两态）渲染到透明位图，扫 alpha>24 的列得到墨盒左右沿；按 `slot = max(boldLayout, regularLayout)` 与各标签左右墨盒内缩解出「墨盒间距」而非布局间距；可用宽不足时把基准间距压到 `dnsTabGapMin = 8dp`，仍不足则横滚。
  - 列表：单一 `StarveilCard(dns-list-card)` 内 `LazyColumn` 每域名仅一行 `DomainGroupRow`；行头（`heightIn(min=56)`）显示域名、平均耗时、次数/最慢/最近/失败、展开箭头；展开区（`dns-expanded-<host>`）显示平均/最快/最慢三格 + 原始流水**仅最近 5 条**（`dns-expanded-recent-label-<host>` = `dns_log_recent_5`，行 `dns-expanded-row-<host>-0..4`）；卡片 `weight(1f, fill = false)` 随内容高，不填屏。
  - 「最近」视图默认展开最近组（切换 `DnsView.RECENT` 时 `expandedHost = 最近组 host`；其他视图切换清空展开）；顶部结论条/⋮ 菜单（复制本视图分组、清空、导出文本预览/JSON）保留，⋮ 在顶栏右端（`dnslog-more`），不占五颗行。
  - `DomainGroupRow` 展开区不再平铺 `RecentEntryRow`；复制本视图仍按分组一行（`groupLine`）。
- `feature/settings/src/main/res/values{,-zh,-b+zh+Hant}/strings.xml`：`dns_log_recent_10` 改名/改值为 `dns_log_recent_5`（Last 5 / 最近 5 条 / 最近 5 條），三语同步。
- `core/ui/.../theme/Spacing.kt`：新增 C token `dnsTabInkGap = 16.dp`、`dnsTabWideExtra = 20.dp`、`dnsTabGapMin = 8.dp`。
- `core/ui/.../components/StarveilPillAction.kt`：`testTag("pill-capsule")` 从 `padding(horizontal = 14.dp)` 之后移到之前，使该 tag 的 bounds 等于**视觉胶囊**（含左右 14dp 内边距）而不是文字内容盒；视觉几何/高度/热区零变化（`P1TokensAndRipplesTest`、`SecondaryScaffoldEditorTest`、`TopBarC3Test` 全部仍绿）。
- `feature/settings/.../DnsLogE1Test.kt`：截图输出目录改到 `feature/settings/build/dns-e1-captures`（不再改写 `docs/evidence/1.0.15` 历史 A/E 截图）；RECENT 断言改为分组形态（每域名一行、默认展开最近组、仅最近 5 条）；1.0/1.3/2.0 宽度矩阵断言更新为 row/scroll 新形态。
- `feature/settings/.../DnsLogModelTest.kt`：RECENT 断言改为分组最近序（`fast/fail/slow` 等）。
- 新建 `feature/settings/src/test/.../DnsLogCTest.kt`（12 例，见下）与 `app/src/test/.../LogsRightEdgeCTest.kt`（1 例，见下）。

## 五视图定义（与基线差异明示）

| 视图 | 过滤 | 排序 | 展开 |
|---|---|---|---|
| 全部 | 无 | 分组最近时间降序（并列 host） | 默认全收起，点行展开最近 5 条 |
| 异常 | `hasFailure \|\| slowestMs >= 400` | 失败无耗时置顶 → 最慢单次降序 → 最近倒序 → host | 同上 |
| 最近 | 无（**与全部同为分组最近序**，不再平铺） | 分组最近时间降序 | **默认展开最近组**（`dns-expanded-<最近 host>`），其余收起 |
| 最常 | 无 | 次数降序 → 最近倒序 → host | 同上 |
| 最慢 | 无 | 最慢单次降序 → 最近倒序 → host | 同上 |

- 「最近」与「全部」的唯一差别是默认展开最近组（首帧即见该组最近 5 条原始流水）；展开流水 5 条为有意变更，全视图统一（`dns_log_recent_5`）。
- 单组卡随内容：`DnsLogCTest.single group card follows content height` 用单域名 2 条 fixture：收起卡高 < 130dp 且 bottom < 700dp；点行展开后卡高增大、`dns-expanded-row-only.example.com-1` 存在、`-2` 不存在。

## DNS 五颗视图条几何（量法 + 实测）

**口径声明（补则 1/2/3 统一）**：本段所有「间距」均指**相邻文字墨盒间距**（后一墨盒左沿 − 前一墨盒右沿，px÷density），不是布局盒间距也不是中心距；下划线不进入间距。量法：`DnsLogCTest.scanInk` 对 Robolectric NATIVE 截图逐列扫描，在 40dp 视觉带（`dns-tab-visual-<VIEW>` top+6px..bottom−4px）内取与页面底色的 RGB 差和 >60 的列，得到五个墨盒 `[left, right]`；四个间距 `gaps[i] = boxes[i+1].left − boxes[i].right`。density=3.0，px÷3→dp。

**断言（每个选中态 × en/zh/zh-Hant 各 5 态）**：
- 基准间距（`ALL|ANOMALY`、`RECENT|MOST`、`MOST|SLOWEST`）∈ 16±1dp；三者极差 ≤1dp；
- `ANOMALY|RECENT` ∈ 36±2dp，且 `wide − avg(base)` = 20±2dp；
- 间距列（墨盒之间、整个视觉带）所有像素与底色差 ≤60（无竖分界线、无下划线伸入）；
- 恰一颗选中（`isSelected()` 恰 1 个）；选中标签字重 `SemiBold`，其余 `Normal`；
- 选中下划线恰 1 条、其余 0 条；宽 = 选中粗体墨宽 ±1dp；高 2dp±0.1；位于选中墨盒内（±0.8dp）；
- 热区（`dns-tab-<VIEW>`）高 48±0.5dp、左右在 15.5..344.5dp 内容列内；视觉带高 40±0.5dp；相邻热区边界相接（差 ≤0.6dp 不重叠）且落在相邻墨盒间距中点 ±1dp。

**实测（`DnsLogCTest` stdout，`C_DNS_GAP` 行；四元组 = `ALL|ANOMALY / ANOMALY|RECENT / RECENT|MOST / MOST|SLOWEST`，单位 dp）**：

| 语言/选中态 | 间距四元组 | 说明 |
|---|---|---|
| en 五态（1.0 row） | 16.33 / 36.67 / 16.00 / 16.33（五态完全一致） | 选中态切换只换字重，槽宽不变 |
| en 1.3 row | 15.33 / 35.33 / 15.67 / 15.33 | 基准压至 15.33–15.67，宽距差 19.67–20.0 |
| zh 五态（1.0 row） | 16.33 / 36.33 / 16.33 / 16.33 | 同值 |
| zh 1.3 row | 16.67 / 36.33 / 16.67 / 16.33 | |
| zh 1.5 row | 16.67 / 36.33 / 16.67 / 16.33 | |
| zh 2.0 row | 15.33 / 35.00 / 15.00 / 15.00 | 基准 15.0–15.33（16±1 内），宽距差 ≈19.9 |
| zh-Hant 五态（1.0 row） | 16.33 / 36.33 / 16.33 / 16.33 | 同值 |
| RTL en 1.0 | 空间序 `SLOWEST-MOST / MOST-RECENT / RECENT-ANOMALY / ANOMALY-ALL` = 17.00 / 16.33 / **36.00** / 15.67 | 加宽留在逻辑 `异常—最近` 之间；`ALL` 右缘 = root.right−16 ±0.6 |

**下划线实测（`C_DNS_UNDERLINE`，宽=选中墨宽）**：en 1.0 `ALL 16.67/16.67`、`ANOMALY 42.67/42.67`、`RECENT 45.67/45.67`、`MOST 33.00/33.00`、`SLOWEST 52.67/52.67`；zh 1.0 `ALL 27.33/27.33`、`ANOMALY 26.33/26.33`、`RECENT 27.00/27.00`、`MOST 26.33/26.33`、`SLOWEST 27.00/27.00`；zh-Hant 1.0 `ALL 27.33/27.33`、`ANOMALY 26.33/26.33`、`RECENT 27.33/27.33`、`MOST 26.67/26.67`、`SLOWEST 27.33/27.33`。

**宽度账（en 1.0，`C_DNS_LABEL`，TextLayout 布局宽）**：选中 `ALL` SemiBold 17.67；`ANOMALY` 42.00、`RECENT` 46.00、`MOST` 33.00、`SLOWEST` 51.67（Regular）。zh/zh-Hant 五个标签 Regular 布局宽均 28.00（CJK fallback 字宽不随字重变，故以字重断言选中态）。字符串原文：en `All / Issues / Recent / Most / Slowest`（基线 strings 未改），zh `全部 / 异常 / 最近 / 最常 / 最慢`，zh-Hant `全部 / 異常 / 最近 / 最常 / 最慢`。

**宽度矩阵（`C_DNS_MATRIX`）**：

| 语言 | 1.0 | 1.3 | 1.5 | 2.0 |
|---|---|---|---|---|
| en | row（五颗全显） | row（五颗全显） | scroll | scroll |
| zh | row | row | row | row（五颗全显，最右墨盒 342.33 ≤ 344.5） |

- scroll 分支断言：切到任一视图后，选中 tab 完整在 15.5..344.5dp 内，且相邻 tab 至少部分同屏；若 `ANOMALY` 与 `RECENT` 同时全屏则宽距仍 36±2（不压缩间距差）。RTL 2.0 同样断言 `ALL/RECENT/SLOWEST` 选中可见 + 相邻可见。
- ⋮ 位置：`DnsLogCTest.more menu stays in the top bar and not in the five-tab row` 断言 `dnslog-more` 底边 ≤ 五颗行顶 +0.5、右缘 = 344±0.6、全页恰 1 个。

## 日志右缘定位（真机 / Robolectric 差异）与修复

- 定位：1.0.14 C3 的 `TopBarC3Test` 量的是**可点击布局节点**（`hasText(copy) and hasClickAction()`，外盒 48dp 高、宽=胶囊）右缘=344dp，通过；而 `StarveilPillAction` 里的 `pill-capsule` tag 原来挂在 `.padding(horizontal = 14.dp)` **之后**，其语义 bounds 是文字内容盒（右缘 330dp = 344−14），与视觉胶囊差 14dp——若按该 tag 量会误判「胶囊短了 14dp」。对真实帧做像素扫描（`LogsRightEdgeCTest.scanCapsulePixels`，胶囊中段 y 带、限定 x 在胶囊左右 ±8dp 内，与页面底色 RGB 差和 >12 的像素）：1.0 en LTR 视觉胶囊左/右沿 = 646..1031px ÷3 = 215.33..343.67dp，即右缘 343.67 ≈ **344dp（16dp 页边距）**，与搜索框（右 344dp）、最右 chip 胶囊（右 344dp）同线；无视觉几何缺陷。
- 修复：`StarveilPillAction` 将 `testTag("pill-capsule")` 移到 `padding(horizontal = 14.dp)` 之前（tag 现在报视觉胶囊 bounds；高度 36、48 热区、文字与背景几何不变）。新建 `LogsRightEdgeCTest`：
  - 1.0 en LTR：`pill-capsule` 右=344±1、`logs-search` 右=344±1、5 个 `chip-capsule` 最右=344±1；像素扫描胶囊右沿=344±1、chip 带最右=344±1、最左 chip 左沿=16±1；
  - 1.5 en LTR：大字号固定动作行 `pill-capsule`/`logs-search` 右=344±1；`logs-chips-row` 滚到 ERROR 后最右 `chip-capsule` 右=344±1.5；
  - 2.0 en LTR：`pill-capsule`/`logs-search` 右=344±1；滚到 ERROR 后 chip 右=344±1.5；像素扫描胶囊右沿=344±1；
  - 1.0 en RTL：`pill-capsule`/`logs-search`/最左 chip 左=16±1；像素扫描胶囊左沿=16±1、chip 带左=16±1、右=344±1。
- 结论：1.0/1.5/2.0 LTR 与 RTL 下，顶栏复制胶囊视觉右缘、搜索框、chip 内容右列均落 end=16dp（±1dp）；`ProfileEditorScreen` Cancel 仍为 start 侧例外（`ProfileEditorTopBarTest` 既有断言 1.5/2.0 Cancel 胶囊 left=16dp，未改）。

### 顶栏全部药丸 / 文字按钮同律重扫（grep 调用点）

`grep -rn "StarveilPillAction(\|StarveilTextButton(" --include=*.kt app core feature | grep -v /test/` 命中 32 行 = 2 处函数定义（`StarveilPillAction.kt:43`、`StarveilTextButton.kt:33`）+ 生产调用点 30 处（`StarveilPillAction` 26 + `StarveilTextButton` 4），逐条：

| 位置 | 类型 | 所在区 | 判定 |
|---|---|---|---|
| `LogsScreen.kt:138` | PillAction 复制 | 顶栏 actions（`StarveilTopBar` end=16） | 合规（本段 `LogsRightEdgeCTest` 视觉+像素验证） |
| `ConnectionsScreen.kt:106` | PillAction 全部关闭 | 顶栏 actions | 合规（`TopBarC3Test` fixture end=344±1） |
| `FlowScreen.kt:145`、`ScenesScreen.kt:238`、`PerAppScreen.kt:118`、`RuleTestScreen.kt:1034/1109`、`KeepAliveScreen.kt:191`、`RuleHitsScreen.kt:136`、`SettingsScreen.kt:393/591/781/788/799`、`ConnectionsScreen.kt:198`、`QrScannerScreen.kt:264`、`LogsScreen.kt:268` | PillAction | 页面内容区（非顶栏） | 合规（不属顶栏右缘；组件自身 48 热区/36 视觉高由 E 段 P1-1 锁定） |
| `MessageBanner.kt:53`、`StarveilInlineError.kt:62`、`NodeChoiceList.kt:355` | PillAction | 页内提示/选项 | 合规（非顶栏） |
| `ProfilesScreen.kt:746/761/1655/1666` | PillAction | 页内操作（节点页列表/筛选） | 合规（非顶栏） |
| `ProfileEditorScreen.kt:154/215` | PillAction（Cancel/Save） | 自带 `StarveilTopAppBar`（小字）或固定 Cancel 行（≥1.5，start 侧） | 小字形态零变化；≥1.5 Cancel 为 **start 侧声明例外**（`ProfileEditorTopBarTest`） |
| `ProfilesScreen.kt:665`、`ProfilesScreen.kt:2528`、`ProfileEditorScreen.kt:980`、`ProfilesAddPanel.kt:378` | TextButton（搜索 Cancel / 清除筛选 / Undo / 添加面板） | 页内 | 合规（非顶栏） |
| 顶栏其余图标动作（`StarveilIconAction`）：nodes 添加/刷新、custom/sitelocks 添加、dnslog ⋮、connections 关闭 | 48dp 图标 | 顶栏 actions | 合规（`TopBarC3Test` 6 fixture × 1.0/1.5/RTL end=344±1 / RTL left=16±1；`dnslog-more` 由 `DnsLogCTest` 另测） |

- 日志等级 chip（全部/DEBUG/INFO/WARN/ERROR）为补则 1 点名声明例外：保持等宽等距统一，不加宽不加线；1.0 五等分宽 `(328−16)/5 = 62.4dp`，最右 chip 胶囊 end=344±1（`LogsRightEdgeCTest` 像素+胶囊 bounds 断言）。

## 控件条全扫表（B 段 22 行表第 3 行更新）

| # | 位置 | 控件 | 维数/语义 | 判定 |
|---|---|---|---|---|
| 3 | `DnsLogScreen` 五视图（全部/异常/最近/最常/最慢） | 纯文字单选 Tab（14sp，`Role.Tab`） | 单维单选 + 语义分界（过滤 全部/异常 ｜ 排序 最近/最常/最慢）→ 纯文字统一格式 + 仅 `异常—最近` 加宽留白 | **合规（本段重做）**：墨盒间距 16/36dp（其余 16±1、宽 36±2、差 20±2）、下划线 2dp 墨宽、热区 48 中点划分、无竖线/无底轨/无 divider 节点；RTL 加宽镜像到逻辑 `异常—最近`；宽度矩阵 en 1.0/1.3 row、1.5/2.0 scroll，zh 1.0–2.0 row |

其余 21 行与 B 段一致（日志等级 chip 仍为声明例外；未发现其他需改双容器的两维控件）。

## 新建/更新测试

- `DnsLogCTest.kt`（新建，12 例）：五视图分组/排序/单行/选中态；单组卡随内容；en/zh/zh-Hant 五选中态墨盒间距+下划线+热区+字重；en/zh 宽度矩阵；RTL 镜像与加宽位置；⋮ 不占五颗行；en/zh/zh-Hant 矩阵截图（1.0/1.3/1.5/2.0 × light/dark/black + 1.0 五选中态）。
- `LogsRightEdgeCTest.kt`（新建，1 例）：见上（视觉胶囊/搜索框/chip 胶囊 bounds + 像素扫描，1.0/1.5/2.0 LTR + 1.0 RTL）。
- `DnsLogModelTest.kt`、`DnsLogE1Test.kt`：按新分组形态更新断言；`DnsLogE1Test` 截图输出改到 build 目录。
- `StarveilPillAction.kt`：tag 位置调整（无视觉变化）。
- 既有 `TopBarC3Test` / `StarveilTopBarTest` / `P1TokensAndRipplesTest` / `SecondaryScaffoldEditorTest` / `D1LogsSpacingTest` / `LogsLayoutTest` 全绿；历史目录 `docs/recordings/*` 与 A 段历史截图被测试重写后已 `git checkout` 恢复，不入本段 diff。

## 截图索引（`docs/evidence/1.0.15/`）

- DNS 矩阵（36 张）：`c-dns-{en,zh,zh-hant}-{1.0,1.3,1.5,2.0}-{light,dark,black}.png`（en 1.5/2.0 为横滚态，显示 `All Issues   Recent Most` 且选中自动滚入；zh 全档 row）。
- DNS 五选中态（12 张）：`c-dns-{en,zh,zh-hant}-1.0-light-{anomaly,recent,most,slowest}.png`（`recent` 默认展开最近组，含三格统计与「最近 5 条」原始流水）。
- DNS RTL（2 张）：`c-dns-en-1.0-light-rtl.png`（加宽在异常—最近之间，顺序镜像）、`c-dns-en-2.0-light-rtl.png`（横滚）。
- 日志右缘（4 张）：`c-logs-1.0-en-light.png`、`c-logs-1.5-en-light.png`、`c-logs-2.0-en-light.png`、`c-logs-1.0-en-rtl-light.png`。

## 声明与限制

- 五视图条 2.0/窄屏横滚时，屏幕外标签仍参与语义树（全部五颗保持组合），选中项由 `LaunchedEffect` 最小滚动滚入；证据以选中态 bounds + 相邻可见断言 + 截图为凭。
- 墨盒量法为像素级（阈值 RGB 差和 >60、视觉带上下各内缩 6px/4px），与设备渲染的亚像素抗锯齿差 ≤1px；断言容差 16±1 / 36±2 覆盖。
- 「最近」与「全部」排序相同属有意设计（区别为默认展开最近组），已在五视图定义表中明示；展开流水 5 条为有意变更。
- 复扫衔接：DNS 五颗新增的 `selectable(Role.Tab)`、`visualRippleClip`（视觉高 40）、焦点环、读屏、三语表面纳入 A–D 后独立复扫 PR 的分母（本段不自行结案）；证据 commit 取 squash 后 main HEAD。

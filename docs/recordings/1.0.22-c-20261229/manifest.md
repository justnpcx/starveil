# 1.0.22 C 段证据索引（z71 C1 DNS 五视图）

证据目录：`docs/recordings/1.0.22-c-20261229/`  
截图默认 `zh-Hans` + 浅色；另含 en、zh-Hant、深色、纯黑、RTL 与 fontScale 1.3/1.5/2.0。  
所有截图由 `:feature:settings` `DnsLogC1Test` 生成（Robolectric，360dp×800dp，xxhdpi）。  
基线：main `f6479b9b75bbe7c4827210a2305c6fe84dbe99a2`（B 段合并后）。

## 验收项 → 证据映射

| 验收项 | 交互断言 / 代码证据 | 截图证据 |
| --- | --- | --- |
| C1-1 五颗纯文字单选「全部/异常/最近/最常/最慢」space-between：首颗文字左缘 x=16、末颗右缘 x=344，命中高 44dp，选中 ink1 SemiBold + 下划线短横同 A1（14×2dp 圆角 1dp 主题色、下缘距基线 6dp），未选 ink2；「异常」与「最近」间距为其余相邻间距 1.5 倍（固定比例 spacer，360dp 量测成立）；三语/RTL/fontScale 1.0/1.3/1.5/2.0 | `DnsLogC1Test.five plain text radios spread with 1_5x gap 44dp hit and A1 underline`（zh-Hans：首标签 left=16.0±0.6、末标签 right=344.0±0.6；四间隙 base 相等且 anomaly\|recent=1.5×base±0.7；hit 高 44±0.5；选中 600/ink、未选 400/ink2；像素扫描下划线宽 14±0.9dp、高 2±0.6dp、居中±0.8dp；切 MOST 后下划线随之移动且旧/邻位无残留）；`zh-Hant tabs keep the same spread geometry`、`en tabs keep the same spread geometry`、`rtl mirrors the spread order and keeps the wide gap between anomaly and recent`、`zh tabs stay single line and unclipped at every font scale`、`en large scales scroll with full labels instead of clipping`（en 2.0 滚动但标签单行完整不省略） | `dns-all-1.0-zh-Hans-ltr-light.png`、`dns-all-1.0-zh-Hans-ltr-dark.png`、`dns-all-1.0-zh-Hans-ltr-black.png`、`dns-all-1.0-en-ltr-light.png`、`dns-all-1.0-zh-Hant-ltr-light.png`、`dns-all-1.0-zh-Hans-rtl-light.png`、`dns-all-1.3-zh-Hans-ltr-light.png`、`dns-all-1.5-zh-Hans-ltr-light.png`、`dns-all-2.0-zh-Hans-ltr-light.png` |
| C1-2 全部/异常逐条流水不分组、重复照显；异常只过滤（不重排、不分组） | `DnsLogC1Test.all and anomaly views are flat query feeds and anomaly only filters`（ALL 逐条 `dns-query-row-0..4` 顺序 newest-first，`fast.example.com` 重复出现 2 次、无 `dns-domain-*` 分组行；ANOMALY 只剩 slow(900ms) 与 fail(FAILED) 且保持流水顺序 slow 在 fail 前，无分组）；`DnsLogE1Test.conclusion bounds, five views and expanded stats match the fixture`（7 条 ALL 流水；异常 3 条 fail/slow/slow 流水序）；模型 `DnsLogModelTest.flat views keep every query and anomaly only filters in stream order`（`dnsViewQueries(ALL/ANOMALY)` 顺序与过滤断言） | `dns-all-1.0-zh-Hans-ltr-light.png`、`dns-anomaly-1.0-zh-Hans-ltr-light.png` |
| C1-3 最近/最常/最慢按域名分组（域名、次数、最近/平均耗时，行尾数字带一字短单位） | `DnsLogC1Test.recent most slowest group by domain with count latest and average units`（每个域名恰 1 行；RECENT 顺序 fast/slow/fail/mid，MOST 按次数，SLOWEST 按最慢；计数「 · 2次」贴域名、行尾「平均 105ms」、次行「最近 100ms」；`en grouped rows use compact short units`（`2×`/`avg 105ms`/`latest 100ms`）；`zh-Hant grouped rows use compact short units`（`2次`/`平均 105ms`/`最近 100ms`）；最近组默认展开、点击原地收起；`DnsLogE1Test` 展开统计 `200ms/100ms/300ms`） | `dns-recent-1.0-zh-Hans-ltr-light.png`、`dns-recent-expanded-1.0-zh-Hans-ltr-light.png`、`dns-most-1.0-zh-Hans-ltr-light.png`、`dns-slowest-1.0-zh-Hans-ltr-light.png`、`dns-recent-1.0-en-ltr-light.png`、`dns-recent-1.0-zh-Hant-ltr-light.png` |
| C1-4 异常空态主文「暂无异常记录」副文「最近的解析都正常」（en `No anomalies` / `Recent lookups all resolved normally`；zh-Hant `暫無異常記錄` / `最近的解析都正常`）居中空态组件（§F3 同一份）；探针采样标注保持 | `DnsLogC1Test.anomaly empty state zh-Hans copy and shared component` / `en copy and shared component` / `zh-Hant copy and shared component`（均断言 `dns-anomaly-empty`、`starveil-empty-state` 存在，三语标题/副文精确匹配，卡片跨内容列 x=16..344，`dns-probe-note` 保留，`dns-list-card`/流水行不存在，tabs 仍选中「异常」）；新增共享组件 `core/ui/.../StarveilEmptyState.kt`（居中 20dp 卡 + 24dp 中性图标 + 主文 + 副文 + 至多一个 CTA） | `dns-anomaly-empty-1.0-zh-Hans-ltr-light.png`、`dns-anomaly-empty-1.0-en-ltr-light.png`、`dns-anomaly-empty-1.0-zh-Hant-ltr-light.png` |

## 实现与自决（§0.4）

- 标签排布：`DnsViewTabs` 用 `BoxWithConstraints` 测宽后，Row 内以 `Spacer(weight)` 分配 1 : 1.5 : 1 : 1（`DnsLogScreen.kt:523-565`），首/末标签贴内容列左右缘；空间不足（如 en 2.0）退回横向滚动，基础间距 16dp、宽间距 24dp（=16×1.5），选中项自动滚入视口。未新增裸 dp/sp，全部复用既有 token（`controlRowHeight`、`controlUnderline*`、`chevronRowEnd`、`xs/sm/md/lg`、`pageMargin`、`cardInset`、`secondaryRowHeight`、`dataMainSubGap`、`stateIconSize`）。
- 标签字阶沿用 A1：未选 `StarveilType.rowTitle.withWeight(FontWeight.Normal)` ink2，选中 `StarveilType.rowTitleStrong` ink1；下划线实现与 `NodeControlBar.ModeLabel` 同一几何（14×2dp、圆角 1dp、基线下 6dp、居中）。
- 全部/异常流水行自决为两行结构：首行域名 + 行尾耗时（`100ms`，tnum medium），次行时间戳 + 失败标记（语义红），保留既有 `dns_log_failed` 文案与时间格式。
- 分组行自决：首行「域名 · N次」+ 行尾「平均 Xms」+ 展开 chevron（B1 唯一组件），次行「最近 Xms」+ 失败标记；展开区保留原统计三格与最近 5 条纯文字明细（B3）。
- 单位收口（同类扫）：`dns_log_duration`/`dns_log_avg`/`dns_log_slowest`/`dns_log_count_times`/`dns_log_count_times_one` 三语统一为紧凑短单位（`ms` / `次` / `×`），影响结论栏、分组行、展开区与文本/JSON 导出，测试同步更新；新增 `dns_log_row_recent` 与异常空态两条三语文案。
- 空态组件：本段先落地 §F3 唯一 `StarveilEmptyState` 并供 DNS 异常空态使用；F 段将迁移其余手写空态并删除旧副本。
- 测试调整：旧 `DnsLogCTest.kt` 的 ink-gap 几何断言与旧五视图分组模型被 C1 取代，删除并新增 `DnsLogC1Test.kt`；`DnsLogE1Test.kt` 按新模型更新回归断言；`ChevronBBehaviorTest` 的 DNS 域名展开用例先切到「最常」分组视图（ALL 现为流水）；`ReadmeScreenshotsTest` 的等待标签改为 `dns-query-row-0`（未运行、未改 README 截图资产）。

## 测试

- `:feature:settings:testDebugUnitTest` 全量通过（含 `DnsLogC1Test`、`DnsLogE1Test`、`DnsLogModelTest`、`ChevronBBehaviorTest` 及既有 100+ 用例，0 failed）。

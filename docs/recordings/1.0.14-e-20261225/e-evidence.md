# 1.0.14 E 段证据（E0 数据前提核查 / E1 DNS 日志按域名分组五视图）

日期：2026-12-25。基线：origin/main `bc1dfdb8`（D 段 PR #176 合并后）。分支：`feat/1.0.14-e`。

## E0 数据前提（开工先核，结论）

### 核查（双路 grep，符号以当时 main 为准）

1. **现有 DNS 数据源**：只有 `core/data/.../geo/DnsMetrics.kt` 的环形记录。
   - `DnsEntry(host, resolver, durationMs, outcome, atMs)`，`ENTRY_CAPACITY = 100`，`recentEntries()` 新→旧；`CAPACITY = 512` 仅聚合快照 `DnsSnapshot(samples,p50Ms,p95Ms,cacheHitPct,fallbackPct)`。
   - 写入点（生产，grep `metrics?.record` / `metrics.record`）：`DohResolver.kt:59`（LITERAL）、`:65`（DOH，resolver=DoH endpoint）、`:71`（FALLBACK/FAILED，resolver=`system`）、`:96`（`resolveStrict` 的 DOH/FAILED）、`NodeCountryResolver.kt:55`（`CACHE`，`record(0L, CACHE)` 且 **host 为空**）。
   - `DohResolver` 的用途是解析**节点域名**（GeoIP/国家识别 + 探针），不是隧道 DNS；`DataModule.provideDohResolver` 单例注入。
   - 英文符号双路核：`DnsMetrics` / `DnsEntry` / `DnsSnapshot` / `DnsOutcome` / `recentEntries` / `exportText`；strings 资源 `dns_log_*` / `settings_dns_*`。无其它 DNS 查询记录表/文件/DB。
2. **内核 DNS 真实查询是否暴露**：没有。
   - `core/kernel/.../config/ConfigBuilder.kt` 的 `dnsBlock` / `v6OnlyDnsBlock` 只生成 sing-box `dns` 配置（`local` / `dns-cn` 阿里 DoH 直连 / `dns-proxy` 经隧道 DoH、规则 `geosite-cn`→`dns-cn`、`evaluate`+`ip_is_private`、`optimistic` 缓存），没有任何查询日志 sink。
   - grep `query.*log|dns.*log|dns_query|dnsQuery|expectedResolver|错分流` 生产源码（排除 test/build）无结构化真实查询记录；`StarveilLocalDnsTransport` 只做 Android `DnsResolver` 转发与错误日志字符串，不落盘/不计数。
3. **能否拿到真实查询四字段**：不能。真实查询（隧道内 sing-box 的域名、实际生效的解析器配置名、耗时、缓存命中/回退）均不暴露；`期望解析器`（错分流判定源）也不存在。

### 判定与执行分支

**E0 分支 ③（只有探针）**，已按任务书执行：

- 页内结论条常驻明示句 `dns_log_scope`：`探针采样，非真实查询。`（en `Probe sampling — not real queries.` / zh-Hant `探針取樣，非真實查詢。`）。
- 结论条下明示缺失字段 `dns_log_missing`：`解析器、缓存、回退、错分流未记录。`（en/zh-Hant 对应）。
- **隐藏字段**：解析器名（折叠行次行不显示）、解析器构成（展开不显示）、缓存命中格（展开四格只保留平均/最快/最慢三格）、回退/错分流标记（不显示、不参与异常判定）。不编造解析器归属。
- **结论条文案**：改为「最近 1 小时 N 次查询。」（不称「分流正常」）；N = 最近 1 小时窗口内探针查询条数（排除 `CACHE` 记账、`LITERAL` 地址字面量与空 host）。
- **异常判据**：`慢 ≥ 400 ms` 单项（按域名最慢单次耗时判定）；`失败` 字段（`DnsOutcome.FAILED`）仍在折叠行与逐条明细中以 `失败` 标出，但不作为异常视图判据（分支 ③ 钉死「异常=慢≥400ms 单项」）。
- **数据缺口与所需内核接口（交付报告记录）**：需要内核暴露结构化 DNS 查询事件（域名、时间戳、实际生效的解析器 tag/配置名、耗时 ms、缓存命中、回退、成功/失败、期望解析器），并接入 `DnsMetrics` 同构的本地环形记录（100 条/1h 窗）。本轮 scope 不新建采集管线。

## E1 实现

### 数据模型（`DnsLogModel.kt`，纯函数可测）

- `DNS_WINDOW_MS = 3_600_000`（最近 1 小时，结论条/五视图/展开统计同窗）；`DNS_SLOW_MS = 400`。
- `dnsQueries(entries, nowMs)`：窗口内、host 非空、排除 `CACHE`/`LITERAL`，新→旧排序。
- `dnsGroups(queries)`：按完整主机名分组（不合并子域名）；`avgMs` 为非缓存条数加权平均（四舍五入）、`fastestMs`/`slowestMs` 取非缓存 min/max，全缓存时均为 null（UI 显示「—」并注「均为缓存」）；`hasFailure`；`lastAtMs`。
- `dnsViewGroups(view, groups)`：
  - `ALL`：按最近时间倒序（并列域名升序）。
  - `ANOMALY`：仅 `slowestMs >= 400`，按最慢单次降序（失败优先保留排序键，并列最近时间倒序）。
  - `MOST`：次数降序，并列最近时间倒序。
  - `SLOWEST`：最慢单次降序，并列最近时间倒序。
  - `RECENT`：不分组逐条流水，时间倒序（`dnsViewEntries`）。
- `dnsAverage(queries)`：全窗非缓存加权平均（结论条右端同口径）。
- `dnsExportJson(groups)`：ALL 序域名聚合数组，字段 `host/count/avgMs/fastestMs/slowestMs/lastAtMs/failed`（解析器/缓存字段按 E0 分支 ③ 隐藏）。
- `dnsStamp`：同日 `HH:mm`，跨日 `MM-dd HH:mm`。

### ViewModel（`DnsLogViewModel.kt`）

- `DnsLogUiState(entries, nowMs)`；2s tick 刷新；`clear()` 清空 `DnsMetrics`；新增 `internal constructor(metrics, clock, autoTick)` 作为测试 seam（生产 `@Inject constructor(metrics)` 行为不变）。

### 页面（`DnsLogScreen.kt`）

- **结论条**：`StarveilCard(block=true, onClick=展开/收起)`，高度 1.0 实测 ≤120dp（测试断言）；左读结论句（最近 1 小时 N 次查询。/ 空态「最近 1 小时暂无记录。」），右端成列平均耗时（`平均 314 ms` / `—`）+ 下/上 chevron（`dnsChevronSize = 18dp` token，展开旋转 180°）；展开显示指标解释人话（平均=非缓存查询耗时平均值、慢=单次 ≥400ms、探针采样说明、本地保留 100 条）。
- **五视图一排**：全部/异常/最近/最常/最慢；纯文字同字号（`rowTitle` 15sp），选中 `ink` + SemiBold + 主题色下划线（2dp，`StarveilSpacing.xxs`，无底轨），未选 `ink2`；视觉高 40（`chipHeight`）、热区高 48（`touchTarget`），`visualRippleClip(visualHeight=40)` 涟漪/下划线只画视觉区；`selectable(role=Role.Tab)` 永远只选一颗；1.0 五等分（328/5=65.6dp，测试逐颗断言）；标签自然宽+16×5 超过可用宽时自动切横滚（2.0 en 实测），每颗最小宽=标签实宽+16dp、不缩字不省略（TextLayoutResult 断言单行全文），选中项 `scrollToItem` 自动滚入。
- **域名折叠行**（两行）：首行域名（`MiddleEllipsisText` 中段省略保尾，`isolate=true`）+ 平均耗时 + chevron；次行 FlowRow：`N 次 · 最慢 X ms · 最近 HH:mm`（跨日带日期），`含失败` 时追加红色 `失败`；解析器名按 E0 分支 ③ 隐藏。点开原地展开，同时只展开一行（切换视图/展开另一行自动收起）。
- **展开**：三格（平均/最快/最慢，非缓存口径；缓存格隐藏）+ 全缓存「—」注「均为缓存」（模型支持，探针分支不出现）+「最近 10 条」逐条（时间 + 耗时 + 失败标）；解析器构成隐藏。
- **空态**：隐藏五视图与列表卡、隐藏 ⋯（`LocalTopBarActions` content = null），结论条报「最近 1 小时暂无记录。」+ 一句空态说明 `dns_log_empty_body`。
- **操作收口**：顶栏只留返回 + 标题 + ⋯（`StarveilIconAction(More)` + `StarveilMoreMenu`，end 缘由 Shell C3 规则对齐 16dp）；菜单：复制当前视图（当前视图域名行文本/最近逐条文本，剪贴板 + Snackbar 报条数：`已复制 N 个域名` / `已复制 N 条记录`，单复数三语）、清除全部记录（菜单内二次确认：首次点击原地变成 `确认清除全部记录？` + `取消`，不弹窗堆叠）、导出文本（ALL 序聚合行预览对话框）、导出 JSON（域名聚合数组预览对话框）；导出预览对话框复制沿用现有 `AlertDialog`。
- **D1 矩阵**：标题槽→结论条 20；结论条→五视图 12（`controlStack`）；五视图→列表卡 12（`controlStack`）；1.3/2.0 间距不随字号放大，只验不裁切可滚动。
- **术语**：strings 无 `p50`/`p95`/`GeoIP`（grep 三语 0 命中）；同步把诊断页 `settings_dns_metrics_stats` 与 `settings_dns_log_ok/slow` 的 `p50/p95` 改为「通常/慢时」。

### 改串清单（三语同步，`feature/settings/src/main/res/values*/strings.xml`）

- 改写：`dns_log_scope`、`dns_log_empty`、`dns_log_copy`、`dns_log_footer`；新增 `dns_log_missing`、`dns_log_conclusion_queries(_one)`、`dns_log_avg(_none)`、`dns_log_view_{all,anomaly,recent,most,slowest}`、`dns_log_count_times(_one)`、`dns_log_slowest`、`dns_log_last`、`dns_log_failed`、`dns_log_cell_{avg,fastest,slowest}`、`dns_log_all_cached`、`dns_log_recent_10`、`dns_log_more`、`dns_log_copy_view`、`dns_log_copied_domains(_one)`、`dns_log_copied_entries(_one)`、`dns_log_clear_all`、`dns_log_clear_confirm`、`dns_log_export_{text,json}`、`dns_log_explain_{avg,slow,probe}`、`dns_log_expand`、`dns_log_collapse`。
- 删除旧探针页串：`dns_log_stats`、`dns_log_clear`、`dns_log_export`、`dns_log_copied`、`dns_log_literal`、`dns_log_resolver_unknown`、`dns_log_outcome_{doh,fallback,cache,literal,failed}`、`dns_log_open`。
- 术语改写：`settings_dns_metrics_stats`（p50/p95 → 通常/慢时）、`settings_dns_log_ok/slow`（p50 → 通常）。
- `checkTranslations`：10 modules, 1215 strings, all translated。
- 句号：结论条/空态/明示句/脚注解释/empty_body 均为完整句带句号（F4 预置）。

### 既有测试更新声明

- `app/src/test/.../StarveilTopBarTest.kt` / `TopBarC3Test.kt`：`dnslog` fixture 由 pill（`dns_log_export`）改为图标动作（`dns_log_more`），验证 ⋯ 动作在顶栏 end 缘对齐；通过。
- `DnsLogViewModel` 新增测试用 internal 构造（不改变 Hilt 注入路径）。
- `Spacing.kt` 新增 `dnsChevronSize = 18.dp`（token，无 raw dp 新增；`uiTokenCheck` 通过）。

## 验收断言与截图

测试命令（`GOMAXPROCS=2 ./gradlew --no-daemon --no-parallel -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=768m"`）：

- `:feature:settings:testDebugUnitTest --tests DnsLogModelTest --tests DnsLogE1Test`：13 tests，13 通过，0 失败（`DnsLogModelTest` 5/5，`DnsLogE1Test` 8/8）。
- `:feature:settings:testDebugUnitTest` 全量：BUILD SUCCESSFUL。
- `:app:testDebugUnitTest --tests TopBarC3Test --tests StarveilTopBarTest`：BUILD SUCCESSFUL。
- `checkTranslations`：10 modules, 1215 strings, all translated；`uiTokenCheck`：14 files with existing dp debt, all within baseline; no literal colours；`motionTokenCheck`：48 files, all animations use Motion。

断言摘要：

- `DnsLogE1Test`：
  - `conclusion bounds, five views and expanded stats match the fixture`：标题槽底→结论条 20±1、结论条高 ≤120dp、结论条→五视图 12±1、五视图热区高 48、视觉高 40、五视图→列表卡 12±1；结论条 `Last hour: 7 queries.` / `avg 314 ms` / 明示句 / 缺失句；ALL 顺序 fast→fail→slow、avg 200 ms / 3 times / slowest 300 ms / failed 标；展开三格手算 200/100/300 ms、缓存格不存在、同时只展开一行；ANOMALY 只剩 slow（fast/fail 不存在）；RECENT 7 条（fast 3 / fail 1 / slow 3）；MOST 顺序 fast→slow→fail；SLOWEST 顺序 slow→fast→fail；选中唯一 + 下划线唯一。
  - `first screen shows at least eight domain rows at 1_0`：12 域名 fixture，第 8 行完整位于列表卡首屏内。
  - `scales 1_3 and 2_0 do not clip and 2_0 tabs scroll with full labels`：1.0 五等分宽 65.6dp×5；1.3 结论/列表可用；2.0 横滚 `Slowest` 单行未省略、标签实宽+16 最小宽、选中后自动滚入可见。
  - `empty state hides five views and the menu`：无数据时 `LocalTopBarActions.content == null`、结论条 `No records in the last hour.`、平均 `—`、五视图/列表不存在、空态句存在。
  - `more menu copies current view, confirms clear in place and exports json`：菜单四项；复制当前视图写剪贴板并 Snackbar 报 `Copied 3 domains`；清除二次确认不弹窗、首次点击不清空；取消恢复；导出 JSON 预览含 `"host": "fast.example.com"`；确认清除后回落空态且 ⋯ 消失。
  - `zh-Hant strings are translated`：`最近 1 小時 7 次查詢。` / `平均 314 ms` / 明示句 / 缺失句 / 五标签 / `3 次` / `最慢 300 ms`。
  - `dark theme renders the same layout`：深色下划线/结论条断言 + 截图。
  - `rtl mirrors the five views order`：RTL 首颗（All）在 trailing 侧且右缘贴页边距 16dp。
- `DnsLogModelTest`：窗口过滤与探针记账剔除；非缓存平均与全缓存 null；五视图排序/异常仅慢；JSON 字段；跨日时间戳。

### 截图 manifest（`docs/recordings/1.0.14-e-20261225/`）

| 文件 | 内容 |
|---|---|
| `dns-e1-1.0-en-light.png` | ALL 默认视图（1.0 en 浅色） |
| `dns-e1-1.0-en-light-expanded.png` | 展开 fast.example.com（三格+最近 10 条） |
| `dns-e1-1.0-en-light-anomaly.png` | 异常视图（仅 slow） |
| `dns-e1-1.0-en-light-recent.png` | 最近逐条流水 |
| `dns-e1-1.0-en-light-most.png` | 最常视图 |
| `dns-e1-1.0-en-light-slowest.png` | 最慢视图 |
| `dns-e1-1.0-en-light-rows.png` | 12 域名 fixture（首屏 ≥8 行） |
| `dns-e1-1.3-en-light.png` | 1.3 档 |
| `dns-e1-2.0-en-light.png` / `dns-e1-2.0-en-light-scroll-end.png` | 2.0 横滚（首/尾） |
| `dns-e1-empty-1.0-en-light.png` | 空态 |
| `dns-e1-1.0-zh-hant-light.png` | 繁中 |
| `dns-e1-1.0-en-dark.png` | 深色 |
| `dns-e1-1.0-en-rtl-light.png` | RTL |

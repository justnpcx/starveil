# 1.0.14 G 段证据（发版 1.0.14 / 最终态全量复验 / 跨段重扫）

日期：2026-12-25。基线：`origin/main` `c4238786`（F 段 PR #178 合并后）。分支：`feat/1.0.14-g`。
截图目录：`docs/recordings/1.0.14-g-20261225/`（本文件同目录，共 25 张 PNG）。
构建/测试统一命令：
`GOMAXPROCS=2 ./gradlew --no-daemon --no-parallel -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=768m" <task>`

## 发版预检（PR 合并前）

| 项 | 结果 | 证据 |
|---|---|---|
| versionName | `1.0.14`（`app/build.gradle.kts:37`） | grep 唯一来源；中间段 A–F 保持 1.0.13 已接受 |
| versionCode | 派生 `1*10000 + 0*100 + 14 = 10014`，生成物 `BuildConfig.VERSION_CODE = 10014` | `app/build/generated/source/buildConfig/debug/.../BuildConfig.java:10` |
| README | `README.md:22` 当前版本 1.0.14；`README.en.md:22` Current release 1.0.14 | 三处版本引用（gradle/README/README.en）一致 |
| About | 动态读 `BuildConfig.VERSION_NAME`（`AboutScreen.kt:139` `about_version_line`，`HubScreen.kt:95` 导出、`AboutScreen.kt:93/177` 更新检查） | grep 声明 N/A：无硬编码版本串 |
| CHANGELOG | `## [Unreleased]` 为空；新增 `## [1.0.14] — 2026-12-25` 记 P1 七簇+真机三处+间距计数+DNS 分组五视图（含 E0 分支③结论）+其余流量只读/序号圆盘/数字单位/句号律+P2 随修两项（白球阴影、EntryRow value 最小宽）；其余 P2 不在本轮 | `CHANGELOG.md` |
| tag `v1.0.14` | 合并前不存在（GitHub API `git/ref/tags/v1.0.14` → 404 Not Found） | 合并后创建并钉死 bump merge commit SHA |

P2 说明：本轮仅随修「白球阴影不裁切」与「EntryRow value 最小宽（数字实宽，8 位数字 2.0 不省略）」两项；其余 P2 不在本轮，未做。

## G 前最终态全量复验

测试命令：`GOMAXPROCS=2 ./gradlew --no-daemon --no-parallel -Dorg.jvmargs... testDebugUnitTest checkTranslations uiTokenCheck motionTokenCheck`
（实际参数见上；含 `--rerun-tasks` 非必须，G 只改 versionName/README/CHANGELOG，F 最终代码测试已在 F 合并前全绿，本轮 app 与 rules 套件因版本/新测试重新执行）。

**汇总：13 个模块，1273 tests，0 failures，0 errors，2 skipped（core:kernel 既有跳过）。**
`checkTranslations`：10 modules, 1245 strings, all translated；`uiTokenCheck`：14 files with existing dp debt, all within baseline; no literal colours；`motionTokenCheck`：48 files, all animations use Motion；`scripts/leak-scan.sh` clean（F 段末次）。

| 项 | 最终态复验断言/测试 | 结果 |
|---|---|---|
| A1 Hub 副标题四行 1.0/1.3/1.5 | `:app` 套件（A 段测试） | 53/53 |
| A2 Per-App target 换行 / package 120dp | `:feature:settings` 套件（PerApp 布局测试） | 73/73 |
| A3 ProfileEditor Cancel 行 ≥1.5 | `ProfileEditorTopBarTest`（`:feature:editor`） | 23/23 |
| A4 Welcome 全换行 + CTA 底部 | `:app` 套件；F4 句号律后受影响截图重取 `g-welcome-{1.0,1.3,2.0}-{en,zh-Hans,zh-Hant}-ltr-light.png` | 通过 |
| B1 改动处 + 全仓重扫 | 见下「跨段重扫 B1」；70 处显式 Ellipsis + 14 测量 + 2 Glance + 10 刻意数值/自绘/横滚 | 0 违规 |
| B2 EntryRow 消费者 | 最终态 8 个消费者（rules index、ruletest hits/dns、settings backup-export/restore/keepalive/language/privacy）；`EntryRowConsumersSettingsTest` 2/2、`EntryRowConsumersRulesTest` 1/1、`EntryRowValueB2Test` 3/3。原第 9 个 rules fallback 行已由 F1 删除（改为只读 `FallbackCard`，非 EntryRow），故 9→8，逐项声明 | 通过 |
| B3 Back/Chevron 自动镜像 | 最终态重数：Back 4 处（`StarveilShell.kt:228,276`、`ProfilesAddPanel.kt:291`、`RuleEditorScreen.kt:172`）、Chevron 7 处（`AboutScreen.kt:371`、`HubScreen.kt:281,365`、`StarveilEntryRow.kt:225`、`NodePickerSheet.kt:295`、`ProfileEditorScreen.kt:288,1032`）；`DirectionalIconsRtlTest`、`AutoMirroredIconTest`、`NavBarRtlTest`、`SegmentedRtlTest`、`SwipeDeleteRtlTest` 全绿 | 通过 |
| C1 开关无边框 | `:core:ui` 套件（C1 截图测试在 c 目录）；F 未改开关 | 151/151 |
| C2 chip 涟漪裁剪 | 既有日志 chips 测试；新表面复核：DNS 五视图 `visualRippleClip(chipHeight)` + `selectable`、结论条 `StarveilCard` 裁剪、域名行位于裁剪卡内、`FallbackCard` 无 clickable/toggleable | 通过 |
| C3 顶栏右缘（含 E ⋯） | `TopBarC3Test` 2/2、`StarveilTopBarTest` 1/1（dnslog fixture 为 ⋯ 图标动作）；E 后受影响截图重取 `g-c3-topbar-dnslog-{1.0,1.5}-en-ltr-light.png`、`g-c3-logs-{1.0-en-ltr,1.0-en-rtl,2.0-en-ltr}-light.png` | 通过 |
| D1 间距矩阵 | `D1HubSpacingTest` 1/1、`D1RulesSpacingTest` 1/1、`D1SettingsSpacingTest` 1/1、`D1LogsSpacingTest` 1/1、`D2GroupCountTest` 4/4；F 后 rules 截图重取 `g-d1-rules-{1.0,1.3,2.0}-en-light.png`；`RulesGFinalTest` 断言 custom 页 rules 卡底→fallback 卡顶 = `cardGap` 12±1.5dp、fallback 卡底→脚注顶 = `sm` 8±1.5dp | 通过 |
| D2 组计数带单位 | `D2GroupCountTest` 4/4（含 zh/zh-Hant/en/长组名）；F3 后 NodeChoiceList 计数带单位由 F 测试覆盖 | 通过 |
| E1 DNS 五视图 | `DnsLogModelTest` 5/5、`DnsLogE1Test` 8/8（含深色、RTL、zh-Hant、读屏选中/展开/⋯）；E0 分支③页内明示「探针采样，非真实查询」 | 通过 |
| F1 其余流量只读卡 + 死页删除 | `RulesF1F2Test` 8/8（三档只读、三语、无 clickable、死页清单 25 路由）；`RulesGFinalTest` 截图 | 通过 |
| F2 序号圆盘 / ∞ 盘 | `RulesF1F2Test` 8/8（Ø28/Ø36 封顶、对齐、读屏、1/9/10/100 fixture、RTL 镜像） | 通过 |
| F3 数字短单位 | `RulesF3F4Test` 7/7（六行右缘同线、全文、三语单位）；`checkTranslations` 1245 全译 | 通过 |
| F4 句号律 | `RulesF3F4Test` 7/7（副行无句末句号、脚注有句号）；`f-strings-audit.tsv` 1244 调用点分类（副行 47/脚注 30/其他 1167，违规 0） | 通过 |
| 深色/RTL/zh-Hant/读屏 | G 目录 `g-rules-custom-1.0-en-dark.png`、`g-rules-custom-1.0-zh-rtl-light.png`、`g-rules-overview-1.0-zh-hant-light.png`、`g-rules-custom-1.0-zh-hant-light.png`、`g-rules-overview-1.0-en-dark.png`；F/E 测试内含读屏断言（第 N 条/兜底、五视图选中态、展开、⋯ 播报） | 通过 |

### 后段改共享组件后受影响证据重取（逐项声明）

| 原证据 | 受影响原因 | 处理 |
|---|---|---|
| `1.0.14-d-20261225/d1-rules-{1.0,1.3,2.0}` | F1/F2/F3 改 Rules 页面与共享 `StarveilEntryRow`/`NodeChoiceList` | 复验重跑后取最终态到 `g-d1-rules-*.png`，d 目录恢复历史版 |
| `1.0.14-c-20261225/c3-topbar-dnslog-*` | E1 顶栏由 pill 改为 ⋯ 图标动作 | 重取 `g-c3-topbar-dnslog-{1.0,1.5}-en-ltr-light.png` |
| `1.0.14-c-20261225/c3-logs-*` | D1 改日志页间距 | 重取 `g-c3-logs-{1.0-en-ltr,1.0-en-rtl,2.0-en-ltr}-light.png` |
| `1.0.14-a-20261225/welcome-*` | F4 句号律改共享 strings | 重取 `g-welcome-{1.0,1.3,2.0}-{en,zh-Hans,zh-Hant}-ltr-light.png` |
| `1.0.14-b-20261225/entryrow-consumer-rules-fallback-2.0-en.png` | F1 删除 fallback 死页 | 该消费者消失（B2 9→8），最终态改由 `1.0.14-f-20261225/entryrow-consumer-rules-fallback-2.0-en.png`（只读卡）与 `RulesF1F2Test` 覆盖；b 目录保留历史版 |
| `1.0.14-d-20261225/d2-nodes-*` | F3 改 NodeChoiceList 计数（加单位） | 断言由 `D2GroupCountTest` 4/4 复验通过；D2 行文本无行为回退，历史图保留并在此声明 |
| 历史目录（1.0.12-e、1.0.13-b、1.0.14-a/c/d） | 全量测试重写截图 | `git checkout --` 恢复，未入 G 提交 |

## 跨段重扫（分母对账）

### B1 `maxLines = 1`（生产源码，grep `maxLines\s*=\s*1\b`）

**最终态分母 96 处 = 70 处显式 `TextOverflow.Ellipsis` + 14 处纯测量 + 2 处 Glance Widget + 10 处刻意不省略（数值/自绘/横滚）。**

- 纯测量（14）：`MiddleEllipsisText.kt:67,75`、`SegmentedSubline.kt:268,271`、`StarveilEntryRow.kt:81`、`DashboardScreen.kt:656`、`HomeInfoSheet.kt:607,616,629`、`LogsScreen.kt:427,434`、`ProfilesScreen.kt:1776`、`DnsLogScreen.kt:458`、`PerAppScreen.kt:290`。
- Glance（2）：`StarveilWidget.kt:133,140`（Glance 1.2.0 `Text` 无 `overflow` 参数）。
- 刻意不省略（10）：`MiddleEllipsisText.kt:89`（自绘中段省略，Clip）、`SegmentedSubline.kt:348`（自绘分段，Clip）、`HomeInfoSheet.kt:646`（地址字号降级后 Clip）、`ProfilesScreen.kt:1744,1819`（组/标签计数 Clip）、`RulesSecondaryScreens.kt:669`（F2 序号圆盘）、`DnsLogScreen.kt:385,544,614,842`（E1 数值与横滚标签，测试断言全文不省略）。
- 与 B 段旧清单 98 处差异：D2 将组头/标签计数与模式合并文本（`ProfilesScreen.kt` 14→11，-3），F2 新增序号圆盘（`RulesSecondaryScreens.kt` 4→5，+1），E1 重写 DnsLog 仍为 5 处，其余文件计数不变 → 98−3+1 = 96。B 段「可见省略而无 Ellipsis」清零结论保持。

### C2 涟漪裁剪（D/E/F 新表面）

- E1 DNS 五视图：`DnsLogScreen.kt:520` `visualRippleClip(visualHeight = chipHeight)` + `selectable`；结论条 `StarveilCard(onClick)` 由 `StarveilCard` `clip(shape)` 裁剪；域名行 `clickable` 位于裁剪卡内。
- F1 `FallbackCard`：无 `clickable`/`toggleable`/`selectable`，无涟漪。
- F2 圆盘/∞ 盘：不可点击。
- 既有日志 chips 回归测试通过；无新增未裁剪涟漪面。

### C3 顶栏右缘（含 E ⋯）

- `TopBarC3Test` 2/2、`StarveilTopBarTest` 1/1；DNS 日志空态隐藏 ⋯（`LocalTopBarActions.content = null`），有数据时 ⋯ 贴 16dp 内容右缘；`g-c3-topbar-dnslog-*` 为最终态重取。

### D1 间距矩阵

- token 断言 `LayoutTokensTest` 通过；`D1HubSpacingTest`/`D1RulesSpacingTest`/`D1SettingsSpacingTest`/`D1LogsSpacingTest`/`D2GroupCountTest` 全绿；`RulesGFinalTest` 补 F1 后 `RulesCustomScreen` 卡→fallback 卡 12dp、卡→脚注 8dp 断言。豁免仅首页 Z12.1 环布局与弹层内边距（与 D 段一致）。

### B3 Back/Chevron 分母

- Back 4 处、Chevron 7 处（文件:行号见上表），与 B 段清单一致；无新增未镜像横向图标（F/E 新增的 ∞ 盘为自绘无方向、`ChevronDown` 为纵向不镜像）。

## 截图 manifest（`docs/recordings/1.0.14-g-20261225/`）

| 文件 | 来源 | 验收映射 |
|---|---|---|
| `g-rules-overview-1.0-en-light.png` | `RulesGFinalTest` | F1/F2/F3/F4 规则页总览 1.0 浅色 |
| `g-rules-overview-1.0-en-dark.png` | `RulesGFinalTest` | 深色档 |
| `g-rules-overview-1.0-zh-hant-light.png` | `RulesGFinalTest` | zh-Hant 档 |
| `g-rules-custom-1.0-en-light.png` | `RulesGFinalTest` | F1 只读卡 + F2 圆盘/∞ 盘 + D1 间距 |
| `g-rules-custom-1.0-en-dark.png` | `RulesGFinalTest` | 深色档 |
| `g-rules-custom-1.0-zh-hant-light.png` | `RulesGFinalTest` | zh-Hant 档 |
| `g-rules-custom-1.0-zh-rtl-light.png` | `RulesGFinalTest` | RTL 镜像（圆盘列到 start） |
| `g-rules-custom-2.0-en-light.png` | `RulesGFinalTest` | 2.0 大字号 |
| `g-d1-rules-1.0-en-light.png` / `-1.3-` / `-2.0-` | `D1RulesSpacingTest`（重取） | D1 规则页三档 |
| `g-c3-topbar-dnslog-1.0-en-ltr-light.png` / `-1.5-` | `TopBarC3Test`（重取） | C3 顶栏右缘（含 E ⋯） |
| `g-c3-logs-1.0-en-ltr-light.png` / `-1.0-en-rtl-light.png` / `-2.0-en-ltr-light.png` | `C3` 测试（重取） | C3 日志页顶栏 |
| `g-welcome-{1.0,1.3,2.0}-{en,zh-Hans,zh-Hant}-ltr-light.png`（9 张） | A 段测试（重取） | A4 Welcome 最终态（F4 句号律后） |

## 发版后核对（合并与 tag 后补记）

- bump merge commit SHA：见最终报告。
- tag `v1.0.14` 指向该 bump merge commit SHA。
- Release 资产：`starveil-v1.0.14-{arm64-v8a,armeabi-v7a,x86_64}.apk` ×3 + `SHA256SUMS`；checksum 校验与 APK `versionName=1.0.14` 核对结果见最终报告。

## 待装机验项（发版 ≠ 真机验收）

以下项以 Robolectric 截图/断言为证据，真机观感与触感待装机确认：
开关无边框、chip 涟漪裁剪、顶栏右缘对齐、Hub 副标题四行、三页间距标尺、分组计数带单位、DNS 五视图与 E0 明示句、其余流量只读卡、序号圆盘/∞ 盘、数字短单位、句号律、死页删除（RulesFallback 路由不可达）。

## E0 数据缺口与所需内核接口

本轮按 E0 分支③（只有探针采样）执行，页内明示「探针采样，非真实查询」并隐藏解析器/缓存/回退/错分流字段。要显示真实分流需内核暴露结构化 DNS 查询事件（域名、时间戳、实际生效解析器配置名、耗时 ms、缓存命中、回退、成功/失败、期望解析器），并接入本地 1 小时环形记录（100 条）。本轮不新建采集管线。

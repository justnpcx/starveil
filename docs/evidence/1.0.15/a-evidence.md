# 1.0.15 A 段证据（z45① 二级页共用脚手架）

- 基线：`main` `2adf344e`（E 段 PR #180 合并后）；分支 `feat/1.0.15-a`
- 构建/测试命令：`GOMAXPROCS=2 ./gradlew --no-daemon --no-parallel -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=768m" testDebugUnitTest uiTokenCheck motionTokenCheck`
- 本段结果：`testDebugUnitTest` 全模块绿（含 4 个新增/更新的 A 测量套件）、`uiTokenCheck` / `motionTokenCheck` 绿；`ProfileEditorScreenshotTest` 7 份 golden 因脚手架按预期变更已重生成并随本段提交。
- 截图均为 Robolectric NATIVE 360×800（en 默认浅色），落在本目录 `a-*.png`（54 张）。

## 改动摘要

- `StarveilSpacing` 新增两个 token（不缩一级）：`secondaryTopBarHeight = 52.dp`、`secondaryTitleToContent = 12.dp`；`topBarHeight = 56.dp`、`titleToContent = 20.dp`、`groupLabelToCard = 8.dp`、`groupGap = 24.dp`、`navContentInset = 12.dp` 全部不动。`LayoutTokensTest` 断言 52/12 与 56/20 并存。
- `StarveilShell.StarveilTopBar`：`barHeight = if (topLevelTitle) topBarHeight else secondaryTopBarHeight`（56/52）；`topbar` testTag；≥1.5 两行结构标题行 `heightIn(min = barHeight)`、动作行 `topbar-actions` `heightIn(min = touchTarget)`。
- `StarveilTopAppBar`（仅 ProfileEditor <1.5 使用）加 `modifier` 与 `expandedHeight = secondaryTopBarHeight`（M3 默认 64dp，显式收到 52dp）。
- 全部二级页首元素起点改为 `secondaryTitleToContent`（12dp）：logs（含大字号动作行下）、settings、perapp、connections、dnslog、rulehits、keepalive、privacy、language、about、scenes、ruletest、rules/effective、rules/custom、rules/site-locks、flow、editor/rule、ProfileEditor（7 协议共用）；ProfileEditor 缺失态同改 12dp。
- ProfileEditor：<1.5 Cancel 在顶栏内、首卡距栏底 12；≥1.5 标题行底→Cancel 胶囊视觉顶 12（6dp spacer + 48/36 触控/胶囊 6dp 内缩），Cancel 动作行底→首卡 12。新增 `profile-editor-topbar` / `profile-editor-title-row` / `profile-editor-cancel` / `editor-first-card` / `editor-missing` tag。
- 一级页（dashboard / profiles / rules / hub）仍用 56dp 栏与 20/8/24/12：`D1HubSpacingTest`、`D1RulesSpacingTest` 断言 20/8/24，`LayoutTokensTest` 断言 12 与 56，全部通过；无一级页改动。

## 路由表分母（= `StarveilNavHost` 路由全集，共 30）

一级 4：`dashboard`、`profiles`、`rules`、`hub`（56dp 栏，20/8/24/12 回归断言，本段未改）。
全窗豁免 1：`scan`（`ownsWindow` 相机页，无脚手架栏，不参与 12dp 量距）。
二级 25：逐路由状态、首元素 tag、1.0/2.0 断言与截图如下（全部断言 `title槽底 → 首元素容器视觉边缘 = 12±1dp`，1.0 与 2.0 均测）：

| # | 路由 | 测得状态 | 首元素 tag | 断言套件 | 截图（1.0 / 2.0） |
|---|---|---|---|---|---|
| 1 | `logs` | 有数据；空/加载态（搜索框恒为首元素，D1LogsSpacingTest） | `logs-search` | `SecondaryScaffoldAppTest`（大字号动作行）、`D1LogsSpacingTest` | `a-logs-{1.0,2.0}-en-light.png`、`a-logs-actions-{1.5,2.0}-en-light.png` |
| 2 | `settings` | 有数据 | `settings-search` | `D1SettingsSpacingTest` | `a-settings-{1.0,2.0}-en-light.png` |
| 3 | `perapp` | 有数据；加载/空态首元素为说明卡 | `perapp-explainer` | `SecondaryScaffoldSettingsTest` | `a-perapp-{1.0,2.0}-en-light.png` |
| 4 | `connections` | 有数据 | `connections-filter-segmented` | `SecondaryScaffoldSettingsTest` | `a-connections-{1.0,2.0}-en-light.png` |
| 5 | `dnslog` | 有数据；空态首元素为结论条 | `dns-conclusion` | `SecondaryScaffoldSettingsTest`、`DnsLogE1Test` | `a-dnslog-{1.0,2.0}-en-light.png` |
| 6 | `ruletest` | 有数据 | `ruletest-first-group` | `SecondaryScaffoldSettingsTest` | `a-ruletest-{1.0,2.0}-en-light.png` |
| 7 | `rulehits` | 有数据 | `rulehits-first-group` | `SecondaryScaffoldSettingsTest` | `a-rulehits-{1.0,2.0}-en-light.png` |
| 8 | `keepalive` | 有数据 | `keepalive-intro` | `SecondaryScaffoldSettingsTest`、`SecondaryScaffoldAppTest` | `a-keepalive-{1.0,2.0}-en-light.png` |
| 9 | `privacy` | 有数据 | `privacy-intro` | `SecondaryScaffoldSettingsTest`、`SecondaryScaffoldAppTest` | `a-privacy-{1.0,2.0}-en-light.png` |
| 10 | `language` | 有数据 | `language-card` | `SecondaryScaffoldSettingsTest`、`SecondaryScaffoldAppTest` | `a-language-{1.0,2.0}-en-light.png` |
| 11 | `about` | 有数据 | `about-brand` | `SecondaryScaffoldAppTest` | `a-about-{1.0,2.0}-en-light.png` |
| 12 | `scenes` | 空 / 有数据 | `scenes-permission-card`（有权限时）否则 `scenes-group-header` | `SecondaryScaffoldRulesTest` | `a-scenes-{empty,data}-{1.0,2.0}-en-light.png` |
| 13 | `scenes/new?name={name}` | 草稿态 | 同上 | `SecondaryScaffoldRulesTest` | `a-scenes-draft-{1.0,2.0}-en-light.png` |
| 14 | `rules/effective` | 有数据 | `effective-section`（首张） | `SecondaryScaffoldRulesTest` | `a-rules-effective-{1.0,2.0}-en-light.png` |
| 15 | `rules/custom` | 有数据 / 空 | `rules-custom-first-card` | `SecondaryScaffoldRulesTest` | `a-rules-custom-{data,empty}-{1.0,2.0}-en-light.png` |
| 16 | `rules/site-locks` | 有数据 / 空 | `sitelocks-card` | `SecondaryScaffoldRulesTest` | `a-rules-sitelocks-{data,empty}-{1.0,2.0}-en-light.png` |
| 17 | `flow` | 有数据 / 空 | `flow-search` | `SecondaryScaffoldRulesTest` | `a-flow-{data,empty}-{1.0,2.0}-en-light.png` |
| 18 | `editor/rule?id` | 新建 / 编辑 | `rule-editor-first-label`（栏 `rule-editor-topbar` 高 52） | `SecondaryScaffoldRulesTest` | `a-rule-editor-{new,edit}-{1.0,2.0}-en-light.png` |
| 19 | `editor/vless` | 新建表单 / 缺失态 | `editor-first-card` / `editor-missing` | `SecondaryScaffoldEditorTest` | `a-profile-editor-{1.0,1.3,1.5,2.0}-en-light.png`、`a-profile-editor-missing-{1.0,2.0}-en-light.png` |
| 20 | `editor/vmess` | 表单（与 19 共用 `ProfileEditorScreenContent`） | 同上 | 共用 `SecondaryScaffoldEditorTest`；`ProfileEditorScreenshotTest` golden 重生成 | golden `docs/ui-baselines/q-round/editor/editor-vmess.png` |
| 21 | `editor/trojan` | 同上 | 同上 | 同上 | golden `editor-trojan.png` |
| 22 | `editor/shadowsocks` | 同上 | 同上 | 同上 | golden `editor-shadowsocks.png` |
| 23 | `editor/hysteria2` | 同上 | 同上 | 同上 | golden `editor-hysteria2.png` |
| 24 | `editor/tuic` | 同上 | 同上 | 同上 | golden `editor-tuic.png` |
| 25 | `editor/wireguard` | 同上（编辑态） | 同上 | 同上 | golden `editor-wireguard-edit.png` |

- 覆盖核对：二级 25 = 上表 25 行；一级 4 + 全窗 1 + 二级 25 = 30 = 路由全集。
- 空态/加载态豁免声明：本段所有二级页在空/加载分支仍保留页面首元素（搜索框/分段/结论条/首卡/组头）在 12dp，均已实测，**无全屏居中空/加载态需要豁免**；唯一豁免为 `scan` 全屏相机（`ownsWindow`，无脚手架）。

## 关键 bounds 结果（Robolectric 360×800）

- 二级栏高：`StarveilShell` 二级 `topbar` = 52±0.5dp，一级 `topbar` = 56±0.5dp（`SecondaryScaffoldAppTest`）；`rule-editor-topbar` = 52±0.5dp（新建/编辑，1.0/2.0）；`profile-editor-topbar` = 52±0.5dp（1.0/1.3）。
- 标题槽底→首元素：上表 25 条路由 1.0/2.0 全部 12±1dp；ProfileEditor ≥1.5 标题行底→Cancel 胶囊视觉顶 12±1dp、Cancel 触控行高 48±0.5dp、Cancel 行底→首卡 12±1dp（1.5/2.0）；缺失态栏底→文本 12±1dp（1.0/2.0）。
- 大字号两行结构：`logs` 1.5/2.0 动作行 `topbar-actions` 底→`logs-search` 顶 12±1dp（`SecondaryScaffoldAppTest`，截图 `a-logs-actions-{1.5,2.0}-en-light.png`）。
- 一级页回归：`D1HubSpacingTest` 20/8/24/8 于 1.0/1.3/2.0、`D1RulesSpacingTest` 20/8/24 于 1.0/1.3/2.0、`LayoutTokensTest` 断言 56/52/20/12 与 `navContentInset` 等 token；全部通过。
- 卡高随内容不填屏：本段未改任何卡片高度策略；既有布局测试与 golden 全绿（唯一 golden 变更是 ProfileEditor 7 份脚手架位移后重生成）。

## 新增/更新测试

- 新增：`app/.../SecondaryScaffoldAppTest.kt`（栏高 52/56、大字号动作行 12、about/language/privacy/keepalive 12）、`feature/settings/.../SecondaryScaffoldSettingsTest.kt`（perapp/connections/dnslog/ruletest/rulehits/keepalive/privacy/language 12）、`feature/rules/.../SecondaryScaffoldRulesTest.kt`（effective/custom/sitelocks/flow/scenes/rule-editor 12 与 52 栏）、`feature/editor/.../SecondaryScaffoldEditorTest.kt`（ProfileEditor 1.0/1.3/1.5/2.0 + 缺失态）。
- 更新：`LayoutTokensTest`（52/12）、`D1LogsSpacingTest`（12 + 1.0/2.0）、`D1SettingsSpacingTest`（12）、`DnsLogE1Test`（12，栏 52）。
- 证据截图：本目录 `a-*.png` 共 54 张（命名见上表）；ProfileEditor golden 7 张位于 `docs/ui-baselines/q-round/editor/`。

# 1.0.13 C 段证据 — R-05/R-06（RTL 记法隔离 + 方向性图标镜像）

- 基线：`7bc8b7e0b7dd433713061105d0a4869861f727bf`（B 段合并后的 main，versionName 仍 1.0.12）
- 分支：`feat/1.0.13-c`
- 日期：2026-12-24
- 起始 grep：`c-start-grep.txt`（34 个模式，基线 7bc8b7e0，逐命中 file:line + 当前形态）

## 实现摘要

### C1 R-05 记法展示层 bidi 隔离

- `core/model/RuleNotation.kt`：新增 `BIDI_ISOLATE_START`（U+2066）、`BIDI_ISOLATE_END`（U+2069）、`isolateBidiToken()`、`stripBidiIsolates()`。`notation()` / `ruleNotation()` / `ruleInputPreview()` / `notationEllipsis()` / `encode()` 与存储格式均未改动。
- `core/ui/components/MiddleEllipsisText.kt`：新增可选参数 `isolate: Boolean = false`。测量/截断仍在逻辑串（无隔离符）上完成，仅在最终展示串外包 `LRI…PDI`；`contentDescription` 保持干净逻辑串。默认 `false`，节点名省略算法与共享 API 语义不变。
- `feature/rules/RulesSecondaryScreens.kt`：
  - 新增 `notationActionLine(notation, action)`（只隔离记法段，动作在隔离外）与 `notCountedLine(line, notCountedLabel)`（`· 未计入` 自带隔离）。
  - 已配置 EffectiveSection：预设行（资源串内嵌隔离）、规则包行（`isolateBidiToken(packTitle)`）、站点锁定行（`isolateBidiToken(lock.domains)`，资源 `rules_effective_pack` `%1$s → %2$s`）、自建规则行（`notationActionLine`，含 `· 未计入` 后缀在独立隔离内）、每应用行。
  - `RuleRow`：`MiddleEllipsisText(..., isolate = true)`，逻辑串截断后包隔离。
  - 确认删除对话框：`isolateBidiToken(ruleNotation(kind, value))`。
  - `RulesFallbackScreen` 本段未改（D 段 R-09 处理）。
- `feature/rules/RuleEditorScreen.kt`：编辑页预览 `stringResource(R.string.rules_notation_preview, isolateBidiToken(preview))`。
- `feature/rules/src/main/res/values*/strings.xml`（en / zh-Hans / zh-Hant）：
  - `rules_effective_ads`、`rules_effective_domestic_names`、`rules_effective_domestic_addresses`、`rules_effective_lan`：记法段资源内嵌 `\u2066…\u2069`，动作在隔离外。
  - `rules_notation_footnote`：`\u2066*.\u2069\u00A0` + 文案（三语），`*.` 单次隔离 + 不换行空格。

### C2 R-06 方向性图标自动镜像

- 新增 `core/ui/components/AutoMirroredIcon.kt`：`StarveilAutoMirroredIcon(imageVector, contentDescription, modifier, tint)`，RTL 且图标属于方向性集合时 `graphicsLayer { scaleX = iconMirrorScaleX(isRtl = true) }`（-1f）；`iconMirrorScaleX(isRtl)` 纯函数供单测。
- `core/ui/icons/StarveilIcons.kt`：`ImageVector.isDirectional()` 按身份判定方向性集合：`Back`、`Chevron`、`External`、`Swap`；纵向 `Up/Down/ChevronDown` 与旋转 `Refresh` 豁免。
- 调用点全部改走助手：
  - `StarveilChrome.StarveilIconAction` 内层 `Icon` → `StarveilAutoMirroredIcon`，覆盖其所有 Back 调用点（StarveilShell 小字/大字两支、RuleEditorScreen、ProfilesAddPanel）。
  - `StarveilEntryRow` Chevron、`HubScreen` HubRow 图标与 chevron + HubAboutRow chevron、`AboutScreen` AboutRow 图标与 chevron、`ProfileEditorScreen` 链行 chevron + AdvancedHeader（`if (open) Up else Chevron`，仅闭合态 Chevron 镜像，Up 不镜像）、`NodePickerSheet` 管理行 chevron、`ProfilesScreen` SmallAction 与 StarveilSheetRow（External/Swap）。
- 已镜像组件（NavBar / SwipeDeleteRow / Segmented / NodeRow）未改动。

## C1 验收证据

截图目录：`docs/recordings/1.0.13-c-2026-12-24/`（默认 zh-rCN 360dp×800dp，RTL 通过 `LocalLayoutDirection` 强制；LTR 对照）。

| 展示面 | RTL 截图 | LTR 对照 | 断言 |
|---|---|---|---|
| 已配置 EffectiveSection（预设、规则包、站点锁定、自建 4 kind + 长域名、禁用 `· 未计入`） | `c1-effective-rtl.png` | `c1-effective-ltr.png` | `RtlNotationTest.effective screen…`：每个 token 值在隔离内、动作在隔离外；RTL 值 token 视觉横坐标 > 动作 token；禁用行后缀 `· 未计入` 单独隔离；长域名换行后仍保 `*.` 开头与 `com` 结尾且尾段与动作同行；LTR 值 < 动作；contentDescription 无隔离符 |
| 自建列表 RuleRow（4 kind + 长域名） | `c1-custom-rtl.png` | `c1-custom-ltr.png` | `RtlNotationTest.custom list…`：4 kind 展示串 == `isolateBidiToken(clean)`；长域名逻辑串截断后包隔离（首 `\u2066*.`、尾 `\u2069`、内部含 `…` 且以 `com` 结尾）；contentDescription 为干净全逻辑串；脚注 `\u2066*.\u2069\u00A0含本域` 仅 1 对隔离符 |
| 编辑页预览 | `c1-editor-preview-rtl.png` | `c1-editor-preview-ltr.png` | `RtlNotationTest.editor preview…`：`预览：` + `isolateBidiToken("*ads*")`，1 对隔离符；Back 动作存在 |
| 删除确认框 | `c1-confirm-dialog-rtl.png` | `c1-confirm-dialog-ltr.png` | `RtlNotationTest.delete confirm dialog renders right/left to right…`（2 例）：长按菜单删除 → 对话框内 `isolateBidiToken("*.example.com")` 恰好 1 个（`isDialog()` 内），背景列表同串不干扰；RTL 断言取消按钮在确认按钮右侧、LTR 相反；RTL 截图用 ar-rEG 设备配置（文案回落默认英文）并在测试内驱动弹窗 Compose 根 RTL（Robolectric 弹窗窗口未解析 view layoutDirection），LTR 用默认 zh-rCN |
| 脚注三语 | （随自建列表截图） | — | `footnote english…` / `footnote traditional chinese…`：en `\u2066*.\u2069\u00A0includes the domain itself`、zh-Hant `\u2066*.\u2069\u00A0含本域`，各 1 对隔离符 |
| 已配置自建行 / 站点锁定行 | `c1-effective-rtl.png`（同屏） | `c1-effective-ltr.png` | 同上 effective 断言逐项覆盖 `claude.ai → Test-Node-1`、规则包行、预设行 |
| 存储与记法映射 | — | — | `RuleNotationTest.bidi isolation wraps a token without changing notation or storage`（`notation()`/`ruleNotation()`/`encode()` 输出不变；`stripBidiIsolates` 还原） |

说明（RTL 横坐标断言方法）：Robolectric 下 `TextLayoutResult.getBoundingBox()` 在 RTL 段落返回的是逻辑序坐标（`layoutInput.layoutDirection=Rtl`，段落 Start 右对齐），测试按「右对齐行框镜像到节点宽度」换算视觉横坐标后比较值/动作左边界，并在 `c1-effective-rtl` 第一行用实际渲染位图墨迹分段（动作 / 箭头 / 值三段，值段宽度 > 2×动作段且贴齐节点右缘、动作段起点贴合右对齐行起点）复核渲染序。即断言同时覆盖布局框与像素渲染两层。

## C1 同类扫 `→` 分母对账

分母（基线 7bc8b7e0，`src/main`）：
- Kotlin/代码命中 37 处：其中 32 处为注释（`StarveilNavHost`、`StarveilMigrations`、`GeoIpLookup`、`PreferencesRepository`、`ProfileRepository`、`StarveilVpnService`、`NodeRegion`、`RuleNotation` 文档、`ThemeColorMath`、`AppearOnFirstShow`、`ConnectionCore`、`SegmentedSubline`、`StarveilSnackbarHost`、`Spacing`、`DashboardScreen`、`RuleEditorScreen` 注释、`RulesViewModel`、`LanguageScreen`）；实际运行代码 5 处：
  1. `RulesSecondaryScreens.kt:252`（本段新增 `notationActionLine`，记法隔离）— 已改/新增
  2. `ScenesScreen.kt:487` `separator = " → "`（场景摘要分隔）— 豁免：非记法箭头
  3. `DashboardViewModel.kt:1195` 日志文案 — 豁免：非记法箭头（日志文本，非记法展示面）
  4. `DashboardViewModel.kt:1197` 日志文案 — 豁免：非记法箭头
  5. `DashboardViewModel.kt:1737` 日志文案 — 豁免：非记法箭头
  （`RuleEditorScreen.kt:222` 预览经 `rules_notation_preview` + `isolateBidiToken` 处理，该资源不含 `→`，不在字面量分母内）
- 字符串资源命中 36 处（12 条 × 三语）：
  - 已改（资源内嵌隔离）：`rules_effective_ads`、`rules_effective_domestic_names`、`rules_effective_domestic_addresses`、`rules_effective_lan`（4 条 × 3 = 12 处）
  - 调用点隔离（资源保留 `%1$s → %2$s`）：`rules_effective_pack`（规则包行 + 站点锁定行，3 处）— 已改
  - 豁免：
    - `core_chain_path`（`ChainProxySheet.kt:95` 经 `MiddleEllipsisText`，节点链名）— 非记法箭头
    - `profiles_chain_path`（无 Kotlin 引用）— 未使用字符串
    - `rules_flow_group`（无 Kotlin 引用）— 未使用字符串
    - `scenes_empty_example`（`ScenesScreen.kt:594` 示例文案）— 非记法箭头
    - `site_lock_edit_desc`（`RulesSecondaryScreens.kt:969` `contentDescription`，`clearAndSetSemantics`）— 内容描述清洁串（规则要求 a11y 串无隔离符；站点锁定行可视记法走 EffectiveSection 的 `rules_effective_pack` 已隔离）
    - `privacy_crash_body`（隐私说明散文 "Settings → Privacy"）— 非记法箭头
    - `diagnostics_hits_row`（无 Kotlin 引用）— 未使用字符串

对账：代码 37 = 32 注释 + 1 已改/新增 + 4 豁免；字符串 36 = 15 已处理（4 条资源内嵌隔离 ×3 + `rules_effective_pack` 调用点隔离 ×3）+ 21 豁免（7 条 ×3：2 未使用、1 内容描述、4 非记法箭头）。`rules_notation_footnote` 原文无 `→`，按要求三语加了隔离+NBSP，不在 `→` 分母内。

## C2 验收证据

### 方向性图标调用点清单（`grep StarveilIcons.(Back|Chevron|External|Swap)`，src/main 全量）

| 类别 | 调用点 | 处理 | 截图（RTL / LTR 对照） |
|---|---|---|---|
| Back | `StarveilShell.kt:224`（小字顶栏） | 经 `StarveilIconAction` → 助手 | `c2-back-shell-rtl/ltr.png` |
| Back | `StarveilShell.kt:269`（大字顶栏分支） | 同上 | `c2-back-shell-2.0-rtl/ltr.png` |
| Back | `RuleEditorScreen.kt:170` | 同上 | `c2-back-ruleeditor-rtl/ltr.png` |
| Back | `ProfilesAddPanel.kt:290` | 同上 | `c2-back-addpanel-rtl/ltr.png` |
| Chevron | `StarveilEntryRow.kt:127` | `StarveilAutoMirroredIcon` | `c2-chevron-entryrow-rtl/ltr.png` |
| Chevron | `HubScreen.kt:245`（HubRow） | 助手 | `c2-chevron-hubrow-rtl/ltr.png` |
| Chevron | `HubScreen.kt:329`（HubAboutRow） | 助手 | `c2-chevron-hubabout-rtl/ltr.png` |
| Chevron | `AboutScreen.kt:368`（AboutRow） | 助手 | `c2-chevron-about-rtl/ltr.png` |
| Chevron | `ProfileEditorScreen.kt:221`（链行） | 助手 | `c2-chevron-editor-chain-rtl/ltr.png` |
| Chevron | `ProfileEditorScreen.kt:965`（AdvancedHeader 闭合态） | 助手（展开态 Up 不镜像） | `c2-chevron-editor-advanced-rtl/ltr.png` |
| Chevron | `NodePickerSheet.kt:294`（管理行） | 助手 | `c2-chevron-picker-manage-rtl/ltr.png` |
| External | `HubScreen.kt:121`（HubRow 图标） | 助手 | `c2-external-hubrow-rtl/ltr.png` |
| External | `ProfilesScreen.kt:1143`（StarveilSheetRow） | 助手 | `c2-external-swap-sheetrow-rtl/ltr.png` |
| Swap | `ProfilesScreen.kt:1166`（StarveilSheetRow） | 助手 | `c2-external-swap-sheetrow-rtl/ltr.png` |

合计：Back 4、Chevron 7、External 2、Swap 1，全部经助手。

### 豁免清单（纵向 / 旋转 / 非方向性）

- 纵向豁免：`AddPanel.kt:229`（Up/Down）、`RuleTestScreen.kt:902`（Up/Down）、`ConnectionsScreen.kt:617`（ChevronDown）、`ProfileEditorScreen.kt:965` 的 Up 分支。
- 旋转非方向性：`Refresh`（`AboutScreen.kt:148`、`HomeInfoSheet.kt:895`、`ProfilesScreen.kt:548`、`ProfilesScreen.kt:1044`）。
- 其余非方向性图标（Add/Close/Clipboard/More/Lock/Check/Search 等）不镜像，未改。

### 镜像单测与回归

- `AutoMirroredIconTest`（core/ui，2 例）：
  - `iconMirrorScaleX` LTR=1f / RTL=-1f；`isDirectional()` 真：Back/Chevron/External/Swap；假：ChevronDown/Up/Down/Refresh/Terminal/List/Search/Add/Star。
  - 像素测试：Back/Chevron/External/Swap 的 RTL 渲染 == LTR 渲染水平翻转（逐通道差 ≤10、墨迹 >50），截图 `c2-mirror-{back,chevron,external,swap}-{ltr,rtl}.png`；纵向 ChevronDown/Up/Down LTR 与 RTL 位图完全一致，截图 `c2-vertical-{chevrondown,up,down}-{ltr,rtl}.png`。
- `MiddleEllipsisRtlTest`（core/ui，2 例）：隔离模式下逻辑串截断保星保尾、展示串仅外层一对隔离符、contentDescription 干净；默认（节点名）路径不添加隔离符、行为不变。
- `RtlCallSitesTest`（core/ui，2 例）：EntryRow chevron RTL/LTR；既有已镜像组件回归：Segmented RTL/LTR（`c2-regression-segmented-{ltr,rtl}.png`）、NodeRow RTL（`c2-regression-noderow-rtl.png`）、SwipeDeleteRow RTL 拖拽后（`c2-regression-swipedel-rtl.png`）。
- `RtlIconsProfilesTest`（profiles，1 例）：AddPanel Back + StarveilSheetRow External/Swap RTL/LTR。
- `RtlIconsEditorTest`（editor，1 例）：链行 chevron、AdvancedHeader 闭合 chevron（镜像）与展开 Up（不镜像）RTL/LTR。
- `RtlIconsDashboardTest`（dashboard，1 例）：Picker 管理行 chevron RTL/LTR。
- `DirectionalIconsRtlTest`（app，1 例）：Shell Back 1.0/2.0、HubRow/HubAboutRow/AboutRow chevron、HubRow External、NavBar 回归（`c2-regression-navbar-{ltr,rtl}.png`）。
- LTR 对照零变化：所有 LTR 截图与改动前组件布局一致（仅 helper 在 LTR 不施加 graphicsLayer），`AutoMirroredIconTest` 断言 LTR scale=1f。

## 变更文件与可见性调整

- 生产：`core/model/RuleNotation.kt`、`core/ui/components/AutoMirroredIcon.kt`（新）、`core/ui/components/MiddleEllipsisText.kt`、`core/ui/components/StarveilChrome.kt`、`core/ui/components/StarveilEntryRow.kt`、`core/ui/icons/StarveilIcons.kt`、`feature/rules/RulesSecondaryScreens.kt`、`feature/rules/RuleEditorScreen.kt`、`feature/rules/res/values*/strings.xml`（三语）、`feature/dashboard/NodePickerSheet.kt`、`feature/editor/ProfileEditorScreen.kt`、`feature/profiles/ProfilesScreen.kt`、`app/HubScreen.kt`、`app/AboutScreen.kt`。
- 内部可见性 / 测试 seam（无生产行为变化）：
  - `AboutRow`、`AdvancedHeader`、`StarveilSheetRow`：`private` → `internal`（供调用点截图测试直接组合）。
  - 新增 `notationActionLine` / `notCountedLine`（`internal`）。
  - `MiddleEllipsisText` 新增可选参数 `isolate: Boolean = false`（默认关闭，共享 API 语义不变）。
  - 测试 `RulesViewModelTest.FakePreferences` 增加可选 `subscribedPacks` 参数。
  - 新增 `StarveilAutoMirroredIcon`、`iconMirrorScaleX`、`ImageVector.isDirectional()`、`isolateBidiToken`、`stripBidiIsolates`、`BIDI_ISOLATE_START/END`。
- 测试：`RuleNotationTest`（+1 例）、`RtlNotationTest`（新，8 例）、`AutoMirroredIconTest`（新，2 例）、`MiddleEllipsisRtlTest`（新，2 例）、`RtlCallSitesTest`（新，2 例）、`RtlIconsProfilesTest` / `RtlIconsEditorTest` / `RtlIconsDashboardTest` / `DirectionalIconsRtlTest`（各新 1 例）。

## 三语变更串清单

- `rules_effective_ads`、`rules_effective_domestic_names`、`rules_effective_domestic_addresses`、`rules_effective_lan`、`rules_notation_footnote`（en / zh-Hans / zh-Hant 各 5 条）。`checkTranslations` 通过（10 modules, 1189 strings, all translated）。
- `rules_effective_pack` 与 `rules_notation_preview` 资源未改，隔离在调用点注入。

## 构建与检查

- `./gradlew uiTokenCheck motionTokenCheck checkTranslations`：全部通过（uiTokenCheck 无新增 dp/颜色债；motionTokenCheck 47 文件；checkTranslations 1189 串）。
- `:core:model:testDebugUnitTest`（9 例）、`:core:ui:testDebugUnitTest`（含新 6 例）、`:feature:rules:testDebugUnitTest`（含新 8 例）、`:feature:profiles:testDebugUnitTest`、`:feature:editor:testDebugUnitTest`、`:feature:dashboard:testDebugUnitTest`、`:app:testDebugUnitTest`：全部通过。
- 既有 golden / 截图断言未重录；旧 1.0.12 证据目录的截图已还原，无污染提交。

## 真机声明

- 本段 RTL 截图与断言均在 Robolectric（sdk 34，`LocalLayoutDirection` 强制 RTL）上完成；**未在真机上验证** RTL 视觉效果与 TalkBack 朗读（真机验收待后续统一进行）。
- 本段未改动存储、路由解析或记法映射；无新增持久化。

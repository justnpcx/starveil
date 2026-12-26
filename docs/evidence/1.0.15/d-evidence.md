# D 订阅弹层完整展开（z45④）— 证据

- 基线：`main` = `d06e9c88`（C 段合并后），本段分支 `feat/1.0.15-d`。
- 任务书要求：订阅组 ⋮ 弹层默认完整展开跳过半档，底部垫安全区 inset+16dp，删除行完整在手势区之上不滚动可见；同类 sheet/menu/dialog 全扫首帧完整性。验收：首帧 bounds 删除行全可见、2.0 同。
- 补则钉死：`ProfilesScreen groupMenu sheet 缺 sheetState：skipPartiallyExpanded`；同类分母 = 全部 `ModalBottomSheet` 清单逐个；长列表 sheet 豁免完整展开但删除/末行可达；D 豁免阈值统一 **内容高 > 屏高 80%**（800dp 屏 = 640dp，内容高 = 内容自然高，不含 padding 撑高）；`DropdownMenu` / `AlertDialog` 验首帧不裁切、可滚动到达删除项/操作项。
- 量测环境：Robolectric `@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")`，`@GraphicsMode(NATIVE)`，360×800dp，`getUnclippedBoundsInRoot()`；弹层截图经 `ShadowDialog` 合成（基页 + scrim + dialog decor）。

## 1. 改动摘要

| 文件 | 改动 |
| --- | --- |
| `core/ui/.../theme/Spacing.kt` | 新增 token `dialogTextMaxHeight = 320.dp`（对话框正文上限）。 |
| `core/ui/.../components/AddPanel.kt` | `StarveilAddSheet` 根 Column `testTag("sheet-add-panel")` 置于最外层（bounds 含 padding）；既有 `skipPartiallyExpanded`、`navigationBarsPadding`、底部 16dp、60% 高度上限保留。 |
| `core/ui/.../components/ChainProxySheet.kt` | 补 `rememberModalBottomSheetState(skipPartiallyExpanded = true)`；根 Column `testTag("sheet-chain")` 最外层 + `padding(bottom = lg)`；候选列表 `testTag("sheet-chain-list")`，`weight(1f, fill = false)` 可滚、末行 "Clear chain" 钉底。 |
| `feature/dashboard/.../NodePickerSheet.kt` | `testTag("sheet-picker")` 最外层（既有 skipPartiallyExpanded、`heightIn(max = 60% 屏高)`、底部 16dp 保留）。 |
| `feature/settings/.../PerAppScreen.kt` | `skipPartiallyExpanded = false → true`；根 Column 补 `padding(bottom = lg)`、`testTag("sheet-per-app")` 最外层。 |
| `feature/settings/.../ConnectionsScreen.kt` | 详情弹层 `skipPartiallyExpanded = false → true`；根 Column 可滚 + `padding(bottom = lg)`、`testTag("sheet-connection-detail")` 最外层。 |
| `feature/settings/.../SettingsScreen.kt` | `CustomThemeSheet` 补 `testTag("sheet-theme-custom")` 最外层（底部 16dp 已由底部动作行 `padding(bottom = lg)` 提供）；`PassphraseDialog`、`backupMessage`、`confirmingTokenReset` 三个 AlertDialog 正文 `heightIn(max = dialogTextMaxHeight).verticalScroll()`。 |
| `feature/profiles/.../ProfilesScreen.kt` | 5 个 sheet 全部 `skipPartiallyExpanded = true` + `navigationBarsPadding()` + `padding(bottom = lg)` + `testTag` 最外层：`sheet-capsule-menu`（分组列表中段滚动，`New group` 钉底 `group-menu-new`）、`sheet-group-actions`（刷新/重命名中段滚动，`Delete` 钉底 `group-action-delete`）、`sheet-group-menu`（内容完整，无滚动）、`sheet-row-menu`（节点头 + 操作中段滚动，`Delete node` 钉底 `row-menu-delete`）、`sheet-filter`；节点删除/移动/分享/staged-probe AlertDialog 正文加 `heightIn(max = dialogTextMaxHeight).verticalScroll()`；`StarveilSheetRow` / `NodeMenuRow` 增 `modifier` 参数用于钉底行打标。 |
| `feature/profiles/.../ProfilesAddPanel.kt` | `ClipboardImportDialog` 正文 `heightIn(max = dialogTextMaxHeight).verticalScroll()`。 |
| `feature/rules/.../RulesScreen.kt` | `RuleMarketDialog` 补 `sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)`、`padding(bottom = lg)`、`testTag("sheet-market")` 最外层；规则包列表中段滚动，`Close` 钉底 `market-close`。 |
| `feature/rules/.../RulesSecondaryScreens.kt` | 删除规则（长 matcher）、查看全文两个 AlertDialog 正文 `heightIn(max = dialogTextMaxHeight).verticalScroll()`。 |
| `feature/rules/.../ScenesScreen.kt` | `SceneSheet` 改 `internal` 以便测试直接挂载；`testTag("sheet-scene")` 最外层（既有 skipPartiallyExpanded、94% 高度、底部动作行 `padding(bottom = lg)` 保留）；场景删除 AlertDialog 正文 `heightIn(max = dialogTextMaxHeight).verticalScroll()`。 |
| `app/.../ui/AboutScreen.kt` | `TextDialog` 正文 `heightIn(max = dialogTextMaxHeight)` + `verticalScroll()`。 |

## 2. 分母（grep 全集，逐个）

### 2.1 ModalBottomSheet — 13 处（`grep -rn "ModalBottomSheet(" --include=*.kt app feature core | grep -v /test/`）

| # | 位置 | testTag | skipPartiallyExpanded | 底部 inset+16 | 首帧完整性 / 长列表处理 | 运行证据 |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | `core/ui/.../AddPanel.kt:83` (`StarveilAddSheet`) | `sheet-add-panel` | 是 | `navigationBarsPadding + padding(bottom=lg)` | 60% 屏高上限，内部滚动 | `DSheetComponentsTest`：1.0 h=480，bottom=800，末行 `add-row-17` 可滚入 |
| 2 | `core/ui/.../ChainProxySheet.kt:66` | `sheet-chain` | 是（本段补） | 是 | 24 候选 LazyColumn 滚动，Clear 行钉底 | `DSheetComponentsTest`：1.0 sheet 48..800（h=752），Clear 行底 ≤784，末候选可滚到 Clear 之上 |
| 3 | `feature/rules/.../RulesScreen.kt:321` (`RuleMarketDialog`) | `sheet-market` | 是（本段补） | 是 | 20 包列表滚动，Close 钉底 | `DSheetRulesTest`：1.0/2.0 sheet 48..800，Close 732..784（gap=16），滚动后位置不变 |
| 4 | `feature/rules/.../ScenesScreen.kt:671` (`SceneSheet`) | `sheet-scene` | 是 | 底部动作行 `padding(bottom=lg)` | 94% 高度，表单/节点列表滚动，动作行固定 | `DSheetRulesTest`：1.0/2.0 sheet 63..800（h=737），Save 底 784 |
| 5 | `feature/dashboard/.../NodePickerSheet.kt:145` | `sheet-picker` | 是 | 是 | 60% 屏高上限，内部 LazyColumn 滚动 | `DSheetDashboardTest`：1.0/2.0 sheet 320..800（h=480） |
| 6 | `feature/settings/.../PerAppScreen.kt:395` | `sheet-per-app` | 是（false→true） | 是 | 94% 高度，目标选择可滚 | `SecondaryScaffoldSettingsTest`：1.0/2.0 sheet 93..800（h=707） |
| 7 | `feature/settings/.../ConnectionsScreen.kt:254` | `sheet-connection-detail` | 是（false→true） | 是 | 内容高度 + 纵向滚动 | `SecondaryScaffoldSettingsTest`：1.0/2.0 sheet 590.67..800（h=209.33） |
| 8 | `feature/settings/.../SettingsScreen.kt:1469` (`CustomThemeSheet`) | `sheet-theme-custom` | 是 | 底部动作行 `padding(bottom=lg)` | 94% 高度，内容滚动，动作行固定 | `D1SettingsSpacingTest`：1.0/2.0 sheet 93..800（h=707） |
| 9 | `feature/profiles/.../ProfilesScreen.kt:1025` (`capsuleMenu`) | `sheet-capsule-menu` | 是 | 是 | 20 组：列表滚动，`New group` 钉底 | `DSheetFirstFrameTest`：1.0 sheet 48..800（h=752），new 736..784；滚动后 middle 680..736、new 仍 736..784 |
| 10 | `feature/profiles/.../ProfilesScreen.kt:1114` (`groupActionMenu`) | `sheet-group-actions` | 是 | 是 | 刷新/重命名中段滚动，`Delete` 钉底 | `DSheetFirstFrameTest`：1.0/2.0 sheet 583.33..800（h=216.67），delete 736..784（gap=16） |
| 11 | `feature/profiles/.../ProfilesScreen.kt:1198` (`groupMenu`) | `sheet-group-menu` | 是 | 是 | 内容完整不滚动 | `DSheetFirstFrameTest`：1.0/2.0 sheet 576.67..800（h=223.33），Connect 文案可见 |
| 12 | `feature/profiles/.../ProfilesScreen.kt:1314` (`rowMenu`) | `sheet-row-menu` | 是 | 是 | 长节点：头+操作中段滚动，`Delete node` 钉底 | `DSheetFirstFrameTest`：1.0/2.0 sheet 256.33..800，delete 736..784（gap=16） |
| 13 | `feature/profiles/.../ProfilesScreen.kt:2549` (`FilterSheet`) | `sheet-filter` | 是 | 是 | 内容完整（可滚） | `DSheetFirstFrameTest`：1.0/2.0 sheet 680..800（h=120），Clear 可见 |

**80% 豁免口径**：内容自然高（不含 padding）> 640dp 才允许「长列表 + 末行钉底」；上述 2、3、9、12 属于该情形（自然高分别约 24 行×56≈1344、20 行×60+≈1260、21 行×56≈1176、长节点菜单 > 640），末行/删除行均在首帧钉在 800−16=784 之上并可用中心点命中。其余 9 处自然高均 < 640dp，首帧完整展开（见上表实测高度）。

### 2.2 DropdownMenu — 1 个封装 + 5 处调用（`grep -rn "StarveilMoreMenu("`，共 6 行含定义；`DropdownMenu(` 仅存在于 `StarveilMoreMenu.kt:36`）

| # | 位置 | 菜单项数 | 首帧 verdict |
| --- | --- | --- | --- |
| 定义 | `core/ui/.../StarveilMoreMenu.kt:26` | 固定宽 `menuWidth=160dp`，RTL 镜像偏移，`DropdownMenu` 自带滚动 | `DSheetComponentsTest`：14 项长菜单 1.0/2.0 首项 bounds 0..160 × 8..56 均在屏内，末项 `menu-item-13` 可滚到屏内 |
| 1 | `feature/rules/.../RulesSecondaryScreens.kt:904` | 5（编辑/置顶/置底/…） | 5×48=240dp < 640，首帧完整 |
| 2 | `feature/rules/.../RulesSecondaryScreens.kt:1231` | 2（编辑/删除） | 96dp，首帧完整 |
| 3 | `feature/rules/.../ScenesScreen.kt:531` | 2（编辑/删除） | 96dp，首帧完整 |
| 4 | `feature/settings/.../DnsLogScreen.kt:142` | 2–3（复制/清空） | ≤144dp，首帧完整 |
| 5 | `feature/settings/.../ConnectionsScreen.kt:627` | 2（任一/选项） | 96dp，首帧完整 |

### 2.3 AlertDialog — 18 处（`grep -rn "AlertDialog(" --include=*.kt app feature core | grep -v /test/`）

| # | 位置 | 正文类型 | 首帧不裁切 verdict |
| --- | --- | --- | --- |
| 1 | `app/.../ui/AboutScreen.kt:384` (`TextDialog`) | 动态长文本（许可/说明） | `heightIn(max=320).verticalScroll` ✓ |
| 2 | `feature/rules/.../RulesSecondaryScreens.kt:517` 删除规则 | 动态 matcher 文本可极长 | `heightIn(max=320).verticalScroll` ✓ |
| 3 | `feature/rules/.../RulesSecondaryScreens.kt:956` 查看全文 | 动态标题+副行 | `heightIn(max=320).verticalScroll` ✓ |
| 4 | `feature/rules/.../RuleEditorScreen.kt:297` 放弃编辑 | 静态短句 | 文案固定 ≤2 行，首帧完整 |
| 5 | `feature/rules/.../ScenesScreen.kt:351` 删除场景 | 含场景名（动态） | 本段补 `heightIn(max=320).verticalScroll` ✓ |
| 6 | `feature/settings/.../DnsLogScreen.kt:291` 日志预览 | 动态多行 | 既有 `heightIn(max=360.dp).verticalScroll` ✓ |
| 7 | `feature/settings/.../RuleHitsScreen.kt:156` 重置命中 | 静态短句 | 文案固定，首帧完整 |
| 8 | `feature/settings/.../ConnectionsScreen.kt:335` 关闭全部 | 静态短句 | 文案固定，首帧完整 |
| 9 | `feature/settings/.../SettingsScreen.kt:875` 备份结果 | 动态长消息 | `heightIn(max=320).verticalScroll` ✓ |
| 10 | `feature/settings/.../SettingsScreen.kt:899` 重置本地 API | 动态说明 | `heightIn(max=320).verticalScroll` ✓ |
| 11 | `feature/settings/.../SettingsScreen.kt:952` 口令输入 | 说明+输入框（含 supporting text） | `heightIn(max=320).verticalScroll` ✓ |
| 12 | `feature/profiles/.../ProfilesAddPanel.kt:349` 剪贴板导入 | 多行输入+格式说明 | `heightIn(max=320).verticalScroll` ✓ |
| 13 | `feature/profiles/.../ProfilesScreen.kt:1424` 删除节点 | 含节点名（动态） | 本段补 `heightIn(max=320).verticalScroll` ✓ |
| 14 | `feature/profiles/.../ProfilesScreen.kt:1475` 删除分组 | 静态正文（标题含组名） | 正文固定，首帧完整（`DSheetFirstFrameTest` 打开并取消通过） |
| 15 | `feature/profiles/.../ProfilesScreen.kt:1571` 移动到分组 | 动态分组列表 | `heightIn(max=320).verticalScroll` ✓ |
| 16 | `feature/profiles/.../ProfilesScreen.kt:1637` 新建/重命名分组 | 单个输入框 | 短内容，首帧完整（`DSheetFirstFrameTest` 打开通过） |
| 17 | `feature/profiles/.../ProfilesScreen.kt:1668` 分享 | 二维码+长链接+复制按钮 | `heightIn(max=320).verticalScroll` ✓ |
| 18 | `feature/profiles/.../ProfilesScreen.kt:2926` staged probe | 动态状态/长错误 | `heightIn(max=320).verticalScroll` ✓ |

### 2.4 相邻自定义弹层（非 ModalBottomSheet，不计入 13）

- `feature/dashboard/.../HomeInfoSheet.kt` 为 `Dialog` 自绘弹层，既有 `navigationBarsPadding().padding(bottom = sheetBottomInset = 24.dp)` 与 scrim/焦点顺序测试（`HomeInfoSheetScrimTest`），本段未改、无回归。

## 3. 首帧 bounds 表（360×800dp）

| 弹层 | 1.0 bounds (dp) | 2.0 bounds (dp) | 钉底行/末行 bounds | 底距 |
| --- | --- | --- | --- | --- |
| group-actions | sheet 0..360 × 583.33..800 | 同 1.0 | delete 0..360 × 736..784 | 16.0 |
| capsule-menu（20 组） | sheet 0..360 × 48..800 | — | new 0..360 × 736..784 | 16.0 |
| row-menu（长节点） | sheet 0..360 × 256.33..800 | 同 1.0 | delete 0..360 × 736..784 | 16.0 |
| group-menu | sheet 0..360 × 576.67..800 | 同 1.0 | — | 16.0（padding） |
| filter | sheet 0..360 × 680..800 | 同 1.0 | — | 16.0（padding） |
| add-panel | sheet 0..360 × 320..800 | — | 末行可滚入 | 16.0（padding） |
| chain（24 候选） | sheet 0..360 × 48..800 | — | clear 底 ≤784，末候选滚至 clear 上方 | 16.0 |
| more-menu（14 项） | 首项 0..160 × 8..56 | 同 1.0 | 末项可滚入屏内 | — |
| market（20 包） | sheet 0..360 × 48..800 | 同 1.0 | close 16..344 × 732..784 | 16.0 |
| scene | sheet 0..360 × 63..800 | 同 1.0 | save 底 784 | 16.0 |
| picker | sheet 0..360 × 320..800 | 同 1.0 | — | 16.0（padding） |
| per-app | sheet 0..360 × 93..800 | 同 1.0 | — | 16.0（padding） |
| connection-detail | sheet 0..360 × 590.67..800 | 同 1.0 | — | 16.0（padding） |
| theme-custom | sheet 0..360 × 93..800 | 同 1.0 | — | 16.0（padding） |

## 4. 截图索引（`docs/evidence/1.0.15/`，23 张，360×800dp @3x）

- Profiles（9）：`d-sheet-group-actions-1.0-en.png`、`d-sheet-group-actions-2.0-en.png`、`d-sheet-capsule-long-1.0-en.png`、`d-sheet-row-menu-1.0-en.png`、`d-sheet-row-menu-2.0-en.png`、`d-sheet-group-menu-1.0-en.png`、`d-sheet-group-menu-2.0-en.png`、`d-sheet-filter-1.0-en.png`、`d-sheet-filter-2.0-en.png`
- core/ui（2）：`d-sheet-add-panel-1.0-en.png`、`d-sheet-chain-1.0-en.png`
- rules（4）：`d-sheet-market-1.0-en.png`、`d-sheet-market-2.0-en.png`、`d-sheet-scene-1.0-en.png`、`d-sheet-scene-2.0-en.png`
- dashboard（2）：`d-sheet-picker-1.0-en.png`、`d-sheet-picker-2.0-en.png`
- settings（6）：`d-sheet-per-app-1.0-en.png`、`d-sheet-per-app-2.0-en.png`、`d-sheet-connection-detail-1.0-en.png`、`d-sheet-connection-detail-2.0-en.png`、`d-sheet-theme-custom-1.0-en.png`、`d-sheet-theme-custom-2.0-en.png`

## 5. 测试与复算

- 新增/扩展测试：
  - `feature/profiles/src/test/.../DSheetFirstFrameTest.kt`（5 例：group-actions 1.0/2.0 删除行首帧+中心点命中、20 组长 capsule 菜单钉底+滚动、长节点 row-menu 1.0/2.0 删除行、group-menu、filter sheet）
  - `core/ui/src/test/.../DSheetComponentsTest.kt`（3 例：AddPanel 60% 上限+末行滚入、ChainProxySheet 长列表+Clear 钉底、StarveilMoreMenu 14 项首帧+滚至末项）
  - `feature/rules/src/test/.../DSheetRulesTest.kt`（2 例：RuleMarketDialog 1.0/2.0+Close 钉底、SceneSheet 1.0/2.0+Save 底距）
  - `feature/dashboard/src/test/.../DSheetDashboardTest.kt`（1 例：NodePickerSheet 1.0/2.0 60% 上限）
  - `feature/settings/src/test/.../SecondaryScaffoldSettingsTest.kt` 增 `per app and connection detail sheets open complete at 1_0 and 2_0`
  - `feature/settings/src/test/.../D1SettingsSpacingTest.kt` 增 `custom theme sheet opens complete at 1_0 and 2_0`
- 复算命令（本机，`GOMAXPROCS=2`，单次一个重任务）：
  - `./gradlew --no-daemon --no-parallel -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=768m" :feature:profiles:testDebugUnitTest --tests "*DSheetFirstFrameTest*"`
  - `... :core:ui:testDebugUnitTest --tests "*DSheetComponentsTest*"`
  - `... :feature:rules:testDebugUnitTest --tests "*DSheetRulesTest*"`
  - `... :feature:dashboard:testDebugUnitTest --tests "*DSheetDashboardTest*"`
  - `... :feature:settings:testDebugUnitTest --tests "*SecondaryScaffoldSettingsTest.per app*" --tests "*D1SettingsSpacingTest.custom theme*"`
  - 全量回归：`uiTokenCheck motionTokenCheck checkTranslations :core:ui:testDebugUnitTest :feature:profiles:testDebugUnitTest :feature:rules:testDebugUnitTest :feature:settings:testDebugUnitTest :feature:dashboard:testDebugUnitTest :feature:editor:testDebugUnitTest :app:testDebugUnitTest`
- 回归结果（本机，2026-12-26，全部通过）：
  - 静态检查：`uiTokenCheck`、`motionTokenCheck`、`checkTranslations` 全绿。
  - 单测：`core:ui` 160、`feature:profiles` 92、`feature:rules` 59、`feature:settings` 93、`feature:dashboard` 161、`feature:editor` 25、`app` 60，合计 650 例 0 失败 0 错误 0 跳过。
  - CI `build`（checkTranslations / leak-scan / uiTokenCheck / motionTokenCheck / assembleDebug / testDebugUnitTest / ci-watch / lintDebug）：见 PR 检查结果。

## 6. 真机验收清单（D）

- [ ] 节点页订阅组行尾 ⋮ → 菜单首帧完整展开（非半屏），Delete 行完整可见且在底部手势区之上（底部留安全区+16dp），可直接点中 Delete。
- [ ] 分组胶囊（长分组列表）：列表可滚动，底部 New group 始终可见可点。
- [ ] 节点长按菜单：长节点名/多项操作时可滚动，Delete node 始终可见可点。
- [ ] 规则市场（多规则包）：Close 固定在底部，列表可滚到最后一个包。
- [ ] 场景编辑、规则详情/节点选择、每应用、连接详情、自定义主题、添加面板、链式代理等弹层均首帧完整展开（不出现半档/裁切），底部动作行在导航条之上。
- [ ] 规则删除、移动分组、剪贴板导入、分享、备份结果、自定义口令等对话框在 2.0 字号下正文可滚动、确认/关闭按钮始终可见。

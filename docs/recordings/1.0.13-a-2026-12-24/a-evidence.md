# 1.0.13 A 段（R-01 Logs 大字号内容消失）证据

基线：`06a2ab1c1eea402b2065e46fdbb53693c102bd7b`（v1.0.12）。

## 开工清单

见同目录 `a-start-grep.txt`：任务书 36 项 grep 逐项记录，每项列出命中文件:行号与现形态（基线 `06a2ab1c`）。
（`LogLevelChipsScrolling` 2 行：定义 + 调用；`fillMaxHeight` 25 行；其余见文件。）

## 修复（R-01）

`feature/logs/.../LogsScreen.kt` `LogLevelChipsScrolling`：

- 根因：两个渐隐 Box 是外层 Box 的直接子项且带 `width(pageMargin).fillMaxHeight()`；`fillMaxHeight` 把外层 Box 撑成 Column 剩余高度，随后 `when` 分支只拿到 0dp，fontScale ≥ 1.3 时只剩搜索框和芯片。
- 修复：外层 Box 只按 LazyRow 实际高度测量；两个渐隐 Box 移入 `Modifier.matchParentSize()` 的一层内，分别 `align(CenterStart/CenterEnd).width(StarveilSpacing.pageMargin).fillMaxHeight()`；没有 `width + matchParentSize` 同链。高度不写死 64dp，随 LazyRow 实际高度（1.0 下 chip 48 + 上下 padding 16 = 64dp，大字号随标签行高增长）。
- 选中芯片滚动：`LaunchedEffect(selectedIndex, fontScale)`，字体缩放变化后重新把选中项滚入视野。
- 可测性缝隙（生产行为不变）：抽出 `internal LogsContent(state, callbacks)`，`LogsScreen(viewModel)` 仅做 state 收集后委托；为五个状态分支/芯片行加 `testTag` 供布局测试定位。
- 附带：`feature/logs/build.gradle.kts` 打开 Robolectric 资源并加 Compose UI 测试依赖（与 settings/rules 模块一致）。

## 同类清扫：`fillMaxHeight`

全仓 `grep -rnF fillMaxHeight` 命中 25 行：10 行 import，15 处使用。逐条判定：

| 位置 | 现形态 | 判定 |
| --- | --- | --- |
| feature/logs/LogsScreen.kt:443,454 | 芯片行渐隐叠层 | **同类，已修**（移入 matchParentSize 层） |
| app/.../StarveilNavBar.kt:186 | dock tab `weight(1f).fillMaxHeight()` 填满固定导航栏 | 非同类：布局子项填满父行，非叠层/装饰 |
| core/ui/.../ThemePreview.kt:123,124 | 预览左右面板 `weight(1f).fillMaxHeight()` 在固定高度 Row 内 | 非同类：布局列，非叠层 |
| feature/dashboard/HomeInfoSheet.kt:849 | 进度条填充子项，父 Box 固定 `sheetProgressHeight` | 非同类：进度填充，无兄弟内容 |
| feature/profiles/ProfilesAddPanel.kt:441 | ModalBottomSheet 根修饰 | 非同类：整页根 |
| feature/rules/RulesSecondaryScreens.kt:1135 | ModalBottomSheet 根 `fillMaxHeight(0.94f)` | 非同类：整页根 |
| feature/rules/ScenesScreen.kt:670 | ModalBottomSheet 根 `fillMaxHeight(0.94f)` | 非同类：整页根 |
| feature/settings/PerAppScreen.kt:323 | ModalBottomSheet 根 `fillMaxHeight(0.94f)` | 非同类：整页根 |
| feature/settings/PrivacyScreen.kt:49 | Scaffold 内容滚动 Column 根 | 非同类：整页根 |
| feature/settings/SettingsScreen.kt:1346 | ModalBottomSheet 根 `fillMaxHeight(0.94f)` | 非同类：整页根 |
| feature/settings/SettingsScreen.kt:1374,1387 | 主题预览左右列 `weight(1f).fillMaxHeight()` | 非同类：布局列 |
| feature/settings/SettingsScreen.kt:1385 | 预览分隔线 `fillMaxHeight()` 在固定高度 Row 内 | 非同类：布局分隔线 |

无未解释的同类项。

## 截图（默认 en、浅色、360dp×800dp；Robolectric NATIVE 1080×2400）

四种 fontScale（1.0 / 1.3 / 1.5 / 2.0）× 五种状态（loading / empty / logs / error / no-match）：

- `a-logs-loading-{1.0,1.3,1.5,2.0}.png`
- `a-logs-empty-{1.0,1.3,1.5,2.0}.png`
- `a-logs-logs-{1.0,1.3,1.5,2.0}.png`
- `a-logs-error-{1.0,1.3,1.5,2.0}.png`
- `a-logs-no-match-{1.0,1.3,1.5,2.0}.png`
- 暗色：`a-logs-logs-1.0-dark.png`

1.0 芯片行与 1.0.12 对比：`fontScale < 1.3` 分支未改（仍是 `Row` + 五个 `weight(1f)` 等宽芯片，1.0 下每枚 62.4dp、同一行、行内起点 16dp / 终点 344dp）。与 1.0.12 截图 `docs/recordings/1.0.12-e-2026-12-24/e-10-logs.png` 对比：芯片几何一致；差异为本段夹具状态（有日志行而非空态）、未渲染壳层顶栏，以及固定夹具时间戳（时钟差异豁免）。

## 测试

新增 `feature/logs/src/test/.../LogsLayoutTest.kt`（Robolectric + Compose UI test，en-rUS-w360dp-h800dp）：

1. `five states stay laid out below the chips at four font scales`：四种 fontScale × 五状态逐一断言内容节点高度 > 0、顶部不低于芯片行底、底部不超出屏底；并输出上述截图。
2. `error retry is clickable at 1_0 and 2_0`：1.0/2.0 下 Retry 可见且点击触发 `onRefresh`（各一次，共 2 次）。
3. `selected chip scrolls into view and labels stay whole at large font`：1.3/1.5/2.0 选中 ERROR 时芯片在屏内，`TextLayoutResult` 无横向溢出且整词 5 字符布局完成。
4. `chips stay five equal widths on one row at 1_0`：1.0 五芯片等宽（62.4dp ± 0.6dp）、同一行、同高，行起点/终点 16/344dp，五个标签均无溢出。

结果：`:feature:logs:testDebugUnitTest` 全部通过（11 个测试）；`uiTokenCheck` / `motionTokenCheck` / `checkTranslations` 通过。

## 真机声明

本轮为 Robolectric 截图与布局断言，未在真机/模拟器手工复核大字号 Logs；真机验收项留待交付报告统一标注。

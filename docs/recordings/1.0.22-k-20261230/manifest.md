# 1.0.22 K 段验收记录（棘轮与防回退守卫）

- 基线 SHA: `29fe0d340d059e6a9021536906e8b8674ecf3e0e`
- 分支: `feat/1.0.22-k`
- 范围: K1–K8 八项零容忍设计棘轮、违规样本 fixture 单测、既有 uiTokenCheck / radius ratchet 收紧
- 证据目录: `docs/recordings/1.0.22-k-20261230/`
  - `violation-samples.txt`：八项检查各自故意违规样本的变红输出（exit 1）
  - `fixture-tests.txt`：`python3 scripts/design-ratchet.test.py` 18 个 fixture 测试输出（OK）
  - `config-diff.txt`：`build.gradle.kts`、`tools/`、`.github/workflows/build.yml` 相对基线 diff（阈值只收紧、不放宽）
  - `checks.txt`：leak-scan / design-ratchet / fixture tests 输出
  - `gradle-checks.txt`：checkTranslations / uiTokenCheck / motionTokenCheck 输出
  - `ci-run.txt`：推送后 CI run 记录（K-1 链接/步骤结果）

## K-1 八项检查在 CI 存在且当前 main 全绿

CI 新增两步（`.github/workflows/build.yml`，位于 Design tokens 之后）：

- `Design ratchet`: `python3 scripts/design-ratchet.py`
- `Design ratchet fixture tests`: `python3 scripts/design-ratchet.test.py`

检查实现：`scripts/design-ratchet.py`（8 条规则，全部上限 0，任一命中打印 `[rule] path:line: ...` 并 exit 1）：

| # | 规则 | 实现要点 | 当前树结果 |
| --- | --- | --- | --- |
| ① | `glyph-arrow` 字形箭头作图标 | 扫描 main Kotlin 字符串/代码与 `res/values*/strings.xml` 中的 `⌄ › ‹ ∨ ⌵ ▸ ▾ ▶ ◀ ◂ ▼ ▲`，以及字符串恰为 `>`；注释先 mask | 0 |
| ② | `bare-sp` 裸 sp | main Kotlin 中 `(?<![\w.])-?\d+(?:\.\d+)?\.sp`，仅 `theme/Typography.kt` 例外；同时 `uiTokenCheck` 既有裸 sp 规则保留 | 0 |
| ③ | `bare-dp` 裸 dp | main Kotlin 中裸 dp，仅 `core/ui/.../theme/` token 文件例外；`uiTokenCheck` 的 `tools/ui-token-baseline.properties` 豁免名单已删除 | 0 |
| ④ | `hardcoded-hex` 写死 accent/主题 hex | main Kotlin 中 `Color(0x........)` 与 8 位 `0x........` 十六进制字面量，仅 `theme/` token 文件例外 | 0 |
| ⑤ | `textstyle-fontfamily` 无 fontFamily 的 TextStyle | 解析每个 `TextStyle(...)` 括号体，要求存在 `fontFamily =`；Glance widget 两个 TextStyle 已补 `FontFamily.SansSerif` | 0 |
| ⑥ | `raw-m3-dialog-sheet` 裸 M3 Dialog/Sheet | main Kotlin 中 `AlertDialog(` / `ModalBottomSheet(` / `BottomSheetScaffold(` / `BasicAlertDialog(` / `DatePickerDialog(` / `TimePickerDialog(`，仅 `StarveilDialog.kt` 与 `StarveilSheet.kt` 两个壳例外 | 0 |
| ⑦ | `duplicate-color-token` 重复颜色 token 定义 | `theme/*.kt` 中 `Color(0x........)` 值重复即报错；`uiTokenCheck` 既有重复颜色检查保留 | 0 |
| ⑧ | `material-filled-icon` Material 实心图标 | main Kotlin 中 `Icons.(Filled\|Default\|Rounded\|Outlined\|TwoTone\|Sharp).*`、`Icons.AutoMirrored.*` 与 `androidx.compose.material.icons.*` 导入；底栏选中豁免名单硬编码在 `BOTTOM_BAR_SELECTED_EXEMPT`（当前 1.0.x 底栏为纯文字无图标，名单为空并已写死配置） | 0 |

当前树全绿记录：

- `python3 scripts/design-ratchet.py` → `design-ratchet: 8 rule(s), 0 violations`
- `python3 scripts/design-ratchet.test.py` → 18 tests OK
- `./gradlew checkTranslations uiTokenCheck motionTokenCheck` → `BUILD SUCCESSFUL`（12 modules / 2304 strings；uiTokenCheck 0 raw dp；132 files motion）
- `./scripts/leak-scan.sh` → `clean`

CI 记录（K-1 链接）：https://github.com/justnpcx/starveil/actions/runs/52682574102 （conclusion success；`Design ratchet` 与 `Design ratchet fixture tests` 两步均 success；完整 job/step 清单见 `ci-run.txt`）。

## K-2 八项各有违规样本变红证据

`scripts/design-ratchet.test.py` 对每条规则用临时 fixture 目录（不入仓）跑 `--only <rule>`，故意违规样本断言 exit 1 且输出含 `[rule]`；另含 clean fixture 断言 exit 0。共 18 个测试全部 OK。逐项变红输出见 `violation-samples.txt`：

| # | 规则 | 违规样本 | exit | 变红证据 |
| --- | --- | --- | --- | --- |
| ① | glyph-arrow | `val label = "›"` | 1 | `[glyph-arrow] ...:1: glyph arrow in string "›"` |
| ② | bare-sp | `val size = 13.sp` | 1 | `[bare-sp] ...:1: raw sp 13.sp` |
| ③ | bare-dp | `val gap = 12.dp` | 1 | `[bare-dp] ...:1: raw dp 12.dp` |
| ④ | hardcoded-hex | `val accent = Color(0xFF7868A4)` | 1 | `[hardcoded-hex] ...:1: hardcoded colour Color(0xFF7868A4)` |
| ⑤ | textstyle-fontfamily | `TextStyle(color = Color.Red, fontSize = ...)` 无 fontFamily | 1 | `[textstyle-fontfamily] ...:1: TextStyle without fontFamily` |
| ⑥ | raw-m3-dialog-sheet | `AlertDialog(...)` / `ModalBottomSheet(...)` | 1 | `[raw-m3-dialog-sheet] ...:1: direct Material 3 dialog/sheet call` |
| ⑦ | duplicate-color-token | 两个 theme 文件同写 `Color(0xFF112233)` | 1 | `[duplicate-color-token] ...: duplicate colour value 0xFF112233` |
| ⑧ | material-filled-icon | `val icon = Icons.Filled.Home` | 1 | `[material-filled-icon] ...:1: Material filled icon Icons.Filled.Home` |

## K-3 既有棘轮阈值未放宽（配置 diff 证明）

见 `config-diff.txt`：

- `tools/ui-token-baseline.properties`：**整文件删除**（原 13 个文件的裸 dp 豁免名单清零 → 无豁免名单）；`build.gradle.kts` 中 `baselinePath` 读取与 `allowed` 比较逻辑一并删除，`uiTokenCheck` 对任何 token 目录外的裸 dp 直接失败。
- `tools/ui-ratchet-baseline.properties`：仅删除两条已清零项（`radius|AboutScreen=1`、`radius|ScenesScreen=1`），其余 alpha/radius 阈值原样保留，未新增或增大任何阈值。
- `build.gradle.kts`：`uiTokenCheck` 原有 radius / alpha / retired-alias ratchet、裸 sp 检查、重复颜色检查、literal colour 检查逻辑保留；无阈值放宽。
- 裸 dp 迁移（13 个文件全部清零，数值均落 `StarveilSpacing` 既有/新增命名 token）：`AboutScreen.kt`、`HubScreen.kt`（基线残留 0）、`StarveilShell.kt`、`StarveilWidget.kt`、`NodePickerSheet.kt`、`LogsScreen.kt`、`ProfilesScreen.kt`、`QrScannerScreen.kt`、`RuleEditorScreen.kt`、`RulesScreen.kt`、`ScenesScreen.kt`、`DiagnosticPreviewDialog.kt`、`DnsLogScreen.kt`。
- 主题 hex 迁移：`StarveilWidget.kt` 从 `LightPalette`/`DarkPalette`/`PureBlackPalette` 取色转 ARGB Long；`MainActivity.kt` 启动窗底色改取 `PureBlackPalette.bg`/`DarkPalette.bg`/`LightPalette.bg` 的 `toArgb()`；`ThemePreview.kt` 改取 `DarkPalette.card`。
- TextStyle 补齐：`StarveilWidget.kt` 两个 Glance `TextStyle` 增加 `fontFamily = FontFamily.SansSerif`；`G2TypographyTokenTest` 更新为「所有 TextStyle 都有 fontFamily（24 个）」。
- 骨架屏高度改用 `StarveilSpacing.skeletonBlockHeight`（避免占用 `controlRowHeight`/`searchFieldHeight` 固定高度文本容器约束，保持 I1 测试语义）。

## 测试结果

| 命令 | 通过 / 失败 / 跳过 |
| --- | --- |
| `./gradlew :core:ui:testDebugUnitTest` | 189 / 0 / 0 |
| `./gradlew :app:testDebugUnitTest` | 85 / 0 / 0 |
| `./gradlew :feature:profiles:testDebugUnitTest` | 105 / 0 / 0 |
| `./gradlew :feature:dashboard:testDebugUnitTest` | 162 / 0 / 0 |
| `./gradlew :feature:rules:testDebugUnitTest` | 65 / 0 / 0 |
| `./gradlew :feature:settings:testDebugUnitTest` | 110 / 0 / 0 |
| `./gradlew :feature:logs:testDebugUnitTest` | 16 / 0 / 0 |
| 合计（受影响模块） | 732 / 0 / 0 |
| `python3 scripts/design-ratchet.test.py` | 18 / 0 / 0 |
| `python3 scripts/design-ratchet.py` | 8 rules, 0 violations |
| `./gradlew checkTranslations uiTokenCheck motionTokenCheck` | BUILD SUCCESSFUL（12 modules / 2304 strings；0 raw dp；132 files） |
| `./scripts/leak-scan.sh` | clean |

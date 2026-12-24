# 1.0.13 D 段证据（R-07 / R-08 / R-09）

基线：main `f86aac3f`（PR #170 C 段合并后），分支 `feat/1.0.13-d`，日期 2026-12-24。
屏幕基线 360dp×800dp（Robolectric `xxhdpi`，1080×2400）；D 面默认浅色，另补深色截图。
段首 grep 记录：`d-start-grep.txt`（基线 f86aac3f，逐 pattern 列 file:line 当前形态）。

---

## R-07 Pure black 行大字号断词（`SettingsScreen.kt`）

**问题（review R-07）**：`PureBlackOptionPreview` 固定 `themeOptionColumnWidth = 84.dp`、`maxLines = 3` + `Ellipsis`，en 2.0 下 “Standard dark” 被拆成 “Standa / rd dark”。

**改（钉死）**：
- `PureBlackRow`（`SettingsScreen.kt:1171`）读取 `LocalDensity.current.fontScale`：
  - `fontScale >= 1.5`（`:1184` / `:1196`）切竖排：标题整行；下方 `Row` 两个选项各 `Modifier.weight(1f)` 整行平分；选项 `largeFont = true`。
  - `< 1.5` 保持原横排 84dp 列不变。
- `PureBlackOptionPreview`（`:1270`）新可选参数 `modifier: Modifier = Modifier`、`largeFont: Boolean = false`：
  - `largeFont` 时列宽走 `fillMaxWidth()`（随 `weight(1f)` 平分），不再固定 84dp；
  - 标签 `maxLines = Int.MAX_VALUE`、`overflow = Clip`（`:1350`），全文显示、只在词边界折行；`largeFont` 关闭时仍 `maxLines = 3` + `Ellipsis`（1.0 现状）。
- 文案（`appearance_mode_standard_dark` / `appearance_mode_pure_black`）未改（钉死不改文案）。
- 无新增裸 dp：沿用 `StarveilSpacing.touchTarget / secondaryRowHeight / sm / xxs / focusRingRadiusTile`，`uiTokenCheck` 通过。
- 语义/焦点/触控目标保持：`Role.RadioButton`、`selectableGroup()`、`focusRing`、`clearAndSetSemantics {}` 标签（contentDescription 仍为完整标签）、`heightIn(min = touchTarget)`（≥48dp）；disabled 时 `StarveilColors.disabled` 令牌不变（未改颜色与描边）。

**验收测试** `PureBlackRowLargeFontTest`（新，3 例，全部通过）：
1. `en matrix 1_5 and 2_0 enabled and disabled` — 截 5 张（含 1 张深色）：
   - `d-r07-pureblack-en-1.5-enabled.png` / `-1.5-disabled.png`
   - `d-r07-pureblack-en-2.0-enabled.png` / `-2.0-disabled.png`
   - `d-r07-pureblack-en-2.0-enabled-dark.png`（D 面补的深色截图）
2. `zh Hant matrix 1_5 and 2_0 enabled and disabled`（`@Config(zh-rTW)`）— 4 张：
   - `d-r07-pureblack-zh-Hant-1.5-enabled.png` / `-1.5-disabled.png`
   - `d-r07-pureblack-zh-Hant-2.0-enabled.png` / `-2.0-disabled.png`
3. `large font keeps radio semantics, 48dp targets, focus order and full labels` — 断言：
   - 两个选项 `Role.RadioButton`、selected/not-selected、enabled 可点；禁用后 `assertIsNotEnabled()`；
   - 两选项宽高均 ≥48dp；等宽（±1dp）；LTR 下 standard 在 pure black 左侧；
   - D-pad 焦点顺序 standard →（DirectionRight）→ black（`LocalInputModeManager` 强制 Keyboard）；
   - 2.0 下按真实选项宽度测量标签：`lineCount >= 1`、每行 `isLineEllipsized == false`、各行拼回原文、换行处下一字符必须是空格（词边界，无断词）。
- 现有 `PureBlackRowTest`、`PureBlackRowCaptureTest`、Settings 其余测试在整模块回归中全部通过；禁用/选中令牌与对比度回归（`ContrastTest`）通过。
- 旧 1.0.12 截图文件被既有 capture 测试重写后已 `git checkout` 还原，未盲改旧证据。

---

## R-08 Switch 按压 ripple 裁剪（`StarveilSwitch.kt`）

**问题（review R-08）**：`StarveilSwitch` 的 `toggleable` 未裁剪，按压 ripple 画到 52×32 胶囊外的方形区域。

**改（钉死）**：
- `StarveilSwitch.kt:34` 新增 `internal val StarveilSwitchShape = CircleShape`（胶囊形状，52×32 圆角 16dp 等价）。
- 链顺序：`minimumInteractiveComponentSize().size(52.dp, 32.dp).focusRing(16.dp, accent)`（`:86`）→ `.clip(StarveilSwitchShape)`（`:90`）→ `Modifier.toggleable(...)`（`:93`）。
  - clip 在 focusRing 之后、toggleable 之前，ripple 被裁到胶囊内；焦点环由外层 FocusRingNode 在 `drawContent()` 之后绘制，不被裁剪。
  - 灰轨/白球/1dp 内描边（`swOff` / `swOffEdge` / 球半径 13dp / 阴影）几何与颜色未改。
- 同类扫（ripple 形状逐处判定）：
  - `StarveilChip.kt:147` 已有 `.clip(CircleShape)` 在 `clickable` 之前（`:187` 内层亦裁）；
  - `StarveilSegmented.kt:91`（trough）、`:109`、`:129`（tab）均有 `.clip(CircleShape)`；
  - `StarveilRadio.kt:59` / `:74` 均有 `.clip(CircleShape)`；
  - `StarveilPillAction.kt:47` / `:62` 均有 `.clip(CircleShape)`；
  - `StarveilSwitch` 是唯一缺 clip 的胶囊交互组件 → 已修；其余可点行（EntryRow/设置行等）为矩形整行容器，ripple 方形与容器一致，不属胶囊类。

**验收测试** `SwitchRippleShapeTest`（新，1 例，通过）：
- 断言 `StarveilSwitchShape === CircleShape`；
- 按下（`down` + 推进 200ms）后：胶囊外角像素与未按下完全一致（无方形 ripple）；扫描 bounds 内胶囊行外像素 delta == 0（无按压绘制逃出胶囊）；
- D-pad 焦点（Keyboard InputMode + `RequestFocus`）：边缘 2dp 条带内 accent 像素 >10，证明焦点环在裁剪外可见；
- 截图：`d-r08-switch-focus-dark.png`（深色 + 焦点环，D 面深色截图）。
- **声明（按任务书替代条款）**：Robolectric 帧捕获未栅格化 Material 按压 ripple（实测按下前后像素 delta 全 0），无法用按下帧直接证明 ripple 形状；按任务书用「形状断言（`StarveilSwitchShape === CircleShape`）+ 源码顺序（clip 位于 focusRing 后、toggleable 前）+ 外角/胶囊外零 delta 断言 + D-pad 焦点截图」替代。真机按压态待真机验证。

---

## R-09 Fallback 重复文案合并（`RulesSecondaryScreens.kt` + 三语 strings）

**问题（review R-09）**：`RulesFallbackScreen` 用 `rules_fallback_proxy_desc` / `rules_fallback_direct_desc` + `rules_fallback_hint` 两句重复表达「未命中流量走当前模式」与「去规则页模式里改」。

**改（钉死）**：
- `RulesFallbackScreen`（`RulesSecondaryScreens.kt:1283` 起）：删除 desc 分支与 hint 第二段，合并为一个 `Text`：
  `stringResource(R.string.rules_fallback_explanation, actionLabel(action))`（`:1299`），一条参数化句子同时带当前值占位符与去 Mode 修改的引导。
- 字符串（三语一致，仅 1 个 `%1$s` 占位符）：
  - en：`Unmatched traffic currently uses %1$s. Change it on the Rules page under Mode.`
  - zh-Hans：`未命中流量当前为「%1$s」。可在规则页的「模式」中修改。`
  - zh-Hant：`未命中流量目前為「%1$s」。可在規則頁的「模式」中修改。`
- 删除重复旧串前已 grep 全部引用面（`git grep rules_fallback_proxy_desc|rules_fallback_direct_desc|rules_fallback_hint`）：仅 `RulesSecondaryScreens.kt` 与三语 `strings.xml`，无其他模块/测试/资源引用；随后三语中删除这三条，新增 `rules_fallback_explanation`。
- 页面仍是只读说明页：无新增持久化、无新增可点控件（测试断言 `hasClickAction()` 为空）。

**验收测试** `FallbackScreenDTest`（新，6 例，全部通过；截图 12 张）：
- `en direct and proxy render one merged explanation` → `d-r09-fallback-{direct,proxy}-en.png`
- `zh Hans direct and proxy render one merged explanation` → `...-zh-Hans.png`
- `zh Hant direct and proxy render one merged explanation` → `...-zh-Hant.png`
- `2_0 wraps the full explanation without ellipsis` → `...-2.0.png`（断言 lineCount ≥2、无 ellipsis）
- `RTL direct and proxy render and stay read only`（zh-rCN + RTL）→ `...-rtl.png`（断言 RTL 下标题在值右侧）
- `dark theme renders the explanation` → `...-dark.png`（D 面深色截图）
- 每例断言：direct/proxy 文案各只出现 1 次（无重复句）；三语模板均恰好 1 个 `%1$s` 且无其他格式符；中文界面无英文回落（不含 “Unmatched”、含「模式」）、direct≠proxy；英文含当前值 Direct/Proxy 与 Mode；只读无 clickable。
- 既有 `RulesScreensCaptureTest` 中旧 1.0.12 证据（`rtl-fallback.png` 等）被重写后已 `git checkout` 还原；旧证据不盲改。

---

## 改动文件与可见性

生产代码：
- `core/ui/.../StarveilSwitch.kt` — 新增 `internal val StarveilSwitchShape = CircleShape`；clip 加在 focusRing 后、toggleable 前。
- `feature/settings/.../SettingsScreen.kt` — `PureBlackRow` 大字号竖排分支；`PureBlackOptionPreview` 新可选参数 `modifier` / `largeFont`（仍 private，无可见性变化）。
- `feature/rules/.../RulesSecondaryScreens.kt` — fallback 文案合并为单条参数化文本。
- `feature/rules/src/main/res/values*/strings.xml`（values / values-zh / values-b+zh+Hant）— 新增 `rules_fallback_explanation`，删 `rules_fallback_proxy_desc` / `rules_fallback_direct_desc` / `rules_fallback_hint`。

测试：
- 新：`core/ui/.../SwitchRippleShapeTest.kt`、`feature/settings/.../PureBlackRowLargeFontTest.kt`、`feature/rules/.../FallbackScreenDTest.kt`。
- 改：`feature/rules/.../RulesViewModelTest.kt` 的 `FakePreferences` 增可选 `routePresetValue: RoutePreset = RoutePreset.GLOBAL_PROXY`（仅测试夹具，生产行为不变；默认值保持原行为）。

## 验证命令与结果（本机，单任务串行）

- `./gradlew uiTokenCheck motionTokenCheck checkTranslations :core:ui:testDebugUnitTest :feature:settings:testDebugUnitTest :feature:rules:testDebugUnitTest`
  → `BUILD SUCCESSFUL in 1m 45s`（含新 3 个测试类 10 例全过 + 既有回归全过；`ContrastTest` 通过）。
- `:feature:rules:testDebugUnitTest --tests '*RtlNotationTest*'` 等 C 段回归在 D 改动后随 rules 全模块通过。
- 旧 `docs/recordings/1.0.12-*` 证据被 capture 测试重写后全部还原，工作区仅含 D 改动与 `1.0.13-d` 证据目录。

## 真机声明

以上截图/行为断言由 Robolectric（`sdk 34`，360×800 `xxhdpi`，Native graphics）产出与验证，未在实体设备上验证：
- R-07 大字号实际字体渲染（系统 fontScale）与 D-pad 真实焦点移动；
- R-08 真机按压 ripple 视觉裁剪（Robolectric 未栅格化 ripple，已按替代条款声明）；
- R-09 RTL 实际设备布局与读屏朗读。
无静默遗漏；真机验收待后续。

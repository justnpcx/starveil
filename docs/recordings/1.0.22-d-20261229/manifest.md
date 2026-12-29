# z71 D 段证据清单（1.0.22-d）

- 基线：main `8eaeda751d88278ded62e4303ebd09ed0a5204a9`（v1.0.21 / versionCode 10021 / tag `v1.0.21`）
- 分支：`feat/1.0.22-d`
- 设备口径：Robolectric 360dp × 800dp，页边距 16dp，内容宽 328dp（内容左 x=16 / 右 x=344）
- 截图命名：`面-状态-fontScale-locale-方向-主题`（默认 zh-Hans + 浅色；另含 en / zh-Hant / 深色 / 纯黑 / RTL / fontScale 1.0–2.0）
- 截图目录：`docs/recordings/1.0.22-d-20261229/`

## 验收项 → 证据映射

| 验收项 | 结论 | 行为/像素断言（测试方法） | 截图/资产 |
| --- | --- | --- | --- |
| D1-1 删「本次会话」整行（含上下箭头与 0B） | 过 | `DiagnosticsDTest.D1 input matches chips, light fill hairline, no session row or paste button`：`onAllNodesWithText("本次会话").assertCountEquals(0)`（顶部与滚到底部各一次）；`RuleTestViewModel` 已删 `sessionTraffic` flow | `d1-diagnostics-top-1.0-zh-Hans-ltr-light.png`、`d1-diagnostics-bottom-1.0-zh-Hans-ltr-light.png` |
| D1-2 诊断输入框：浅灰填充 + 发丝边 + 圆角 16dp + minHeight 52dp + 宽 328 与 chip 行同线 | 过 | 同测试：`rule-test-input` 左右缘与 `example-chips` 差 ≤1dp；minHeight ≥52dp；内部像素 = `fieldBg`（浅 `#E9E9EA`）、边缘像素 = `line` 且非 `ink`；1.3/1.5/2.0 档均 ≥52dp、2.0 档 >52dp；2.0 输入 `example.com` 后 `TextLayoutResult.size.height` ≤ 输入框高度+0.5dp；RTL 左右缘仍对齐 | `d1-diagnostics-top-1.0-zh-Hans-ltr-light.png`、`d1-diagnostics-top-1.3/1.5/2.0-zh-Hans-ltr-light.png`、`d1-diagnostics-typed-2.0-zh-Hans-ltr-light.png`、`d1-diagnostics-top-1.0-{en,zh-Hant,zh-Hans-rtl}-...png` |
| D1-3 删右侧粘贴按钮；系统长按粘贴保留 | 过 | 同测试：`onAllNodesWithContentDescription("从剪贴板粘贴").assertCountEquals(0)`；`D1 long press exposes the system paste action and pastes`：字段语义含 `SemanticsActions.OnLongClick` 与 `SemanticsActions.PasteText`，长按后执行系统粘贴动作得到 `example.com` | `d1-diagnostics-top-1.0-zh-Hans-ltr-light.png` |
| D1-4 警告三角换 strokeIcon：24 viewport / stroke 1.5 / 容器 20dp / 语义琥珀色（五主题不变） | 过 | `D1 warning triangle is the 20dp line icon in the semantic amber`：`doctor-problem-icon` 容器 20×20dp；`StarveilIcons.Warning.viewportWidth == 24f`、`VectorPath.strokeLineWidth == 1.5f`、`fill == null`；light/dark/black 三主题内琥珀像素 >10、无 ink 实心填充；`DiagnosticsReadabilityTest` 仍通过 | `d1-warning-1.0-zh-Hans-ltr-{light,dark,black}.png`、`d1-diagnostics-warning-1.0-zh-Hans-ltr-{light,dark,black}.png` |
| D2-1 全 App 输入框/粘贴按钮/警告图标三类分母对账 | 过 | 见下方三张对账表（grep 总命中 = 改 + 豁免 + 已合规，逐处文件:行号） | 本清单 |
| D2-2 抽查搜索框、表单输入、SSH 表单三面截图 | 过 | `FieldDTest`：搜索框高 44dp、胶囊圆角、`fieldBg`、无硬 ink 边；表单输入 minHeight ≥52dp、`fieldBg`、`line` 发丝边非 ink、16dp 圆角；`SshFieldDTest`：`ssh-field-box` / `ssh-password-box` 同规格，`ssh-search` 高 44dp 胶囊；`ProfileEditorScreenshotTest` 重生成 7 张 golden 复核浮动 label 缺口同色 | `d2-fields-1.0-zh-Hans-ltr-{light,dark,black}.png`、`d2-fields-2.0-zh-Hans-ltr-light.png`、`d2-ssh-fields-1.0-zh-Hans-ltr-{light,dark,black}.png`、`docs/ui-baselines/q-round/editor/editor-vless-add.png` 等 7 张 |

## D2-1 分母对账表

### ① 输入框（grep：生产源码中 `OutlinedTextField(` / `BasicTextField(` / `EditText(` 直接构造）

总命中 9 = 改 8 + 豁免 1 + 已合规 0（共享组件调用点 57 处全部继承，列于表后）。

| # | 文件:行号 | 组件 | 判定 | 理由 |
| --- | --- | --- | --- | --- |
| 1 | `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilTextField.kt:65` | `StarveilTextField`（OutlinedTextField） | 改 | D1② 规格：`fieldBg` 填充 + `line` 发丝边 + `StarveilShapes.input` 16dp + `heightIn(min=52dp)`；label cutout 背后补 `fieldBg` |
| 2 | `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilTextField.kt:149` | `StarveilCompactField`（BasicTextField） | 改 | 同 D1② 规格（诊断页输入框，52dp / 16dp / 发丝边 / 浅灰填充） |
| 3 | `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilChrome.kt:178` | `StarveilSearchField`（BasicTextField） | 改 | 搜索框 = 胶囊：`height(44dp)` + `StarveilShapes.search`（高/2）+ `fieldBg` + 发丝边；清除按钮 44dp 命中 |
| 4 | `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/SettingsScreen.kt:1557` | 自定义主题 hex 输入（BasicTextField） | 改 | 原下划线输入改 D1② 规格：52dp min / 16dp / `fieldBg` / 发丝边（错误态 `err`） |
| 5 | `feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/SshComponents.kt:148` | `SshField`（BasicTextField） | 改 | SSH 表单硬边（z61 P2）改 D1② 规格；原 40dp min → 52dp；边框 `ink2` → `line` 发丝边 |
| 6 | `feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/SshComponents.kt:265` | `SshPasswordField`（EditText） | 改 | 同 `SshField`：52dp / 16dp / `fieldBg` / `line` 发丝边；内部 EditText 保持 `IME_FLAG_NO_PERSONALIZED_LEARNING` |
| 7 | `feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/KeyvaultScreen.kt:1095` | `SshSecretMultilineField`（EditText） | 改 | 多行凭据区保留 96dp min；填充/边框/圆角统一为 `fieldBg` / `line` 发丝边 / 16dp |
| 8 | `feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/SshComponents.kt:674` | `SshSearchField`（BasicTextField） | 改 | 搜索框胶囊化：44dp + `StarveilShapes.search` + `fieldBg` + 发丝边；清除按钮 44dp 命中 |
| 9 | `feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/SshTerminalScreen.kt:1119` | 终端输入行（BasicTextField） | 豁免 | 豁免类「终端内输入区」：终端字符输入条随终端等宽/光标语义，不套表单框 |

共享组件调用点（已合规：继承上述组件规格，无独立边框/填充定义）：
- `StarveilTextField`（13）：`core/ui/.../NodeChoiceList.kt:139`；`feature/rules/.../RulesSecondaryScreens.kt:1380`；`feature/rules/.../RuleEditorScreen.kt:227`；`feature/rules/.../ScenesScreen.kt:719,756`；`feature/settings/.../PerAppScreen.kt:94`；`feature/settings/.../SettingsScreen.kt:968`；`feature/profiles/.../ProfilesAddPanel.kt:305,312,365`；`feature/profiles/.../ProfilesScreen.kt:1713`；`feature/editor/.../ProfileEditorScreen.kt:807,994`
- `StarveilCompactField`（1）：`feature/settings/.../RuleTestScreen.kt:638`
- `StarveilSearchField`（4）：`feature/rules/.../FlowScreen.kt:88`；`feature/settings/.../SettingsScreen.kt:375`；`feature/logs/.../LogsScreen.kt:164`；`feature/profiles/.../ProfilesScreen.kt:2485`
- SSH 字段（40）：`ForwardScreen.kt:651,662,683,693`；`HostEditScreen.kt:454,465,477,489,763,829,1067`；`HostListScreen.kt:230`（SshSearchField）；`KeyvaultScreen.kt:703,847,887,897,1276,1288,1299`；`PairingScreen.kt:805,814,822,833`；`SshCommandsSheet.kt:383,394`；`SshComponents.kt:496`；`SshInteractionDialogs.kt:448,524,620,631,1023`；`SyncScreen.kt:1534,1561,1646,1730,2341,2353`；`WebdavSection.kt:330,341,350`

### ② 粘贴按钮（grep：`readClipboardText` / `StarveilIcons.Clipboard` / 粘贴动作文案引用）

总命中 9 = 改（删除）2 + 豁免 2 + 已合规 5。

| # | 文件:行号 | 判定 | 理由 |
| --- | --- | --- | --- |
| 1 | `feature/settings/.../RuleTestScreen.kt`（原 `StarveilIconAction(Clipboard)` 粘贴按钮，本段删除） | 改（删） | 诊断输入框已有系统长按粘贴；冗余按钮删除，`rule_test_paste` 三语字符串一并删除 |
| 2 | `feature/profiles/.../ProfilesAddPanel.kt`（原 `ClipboardImportDialog` 的 `StarveilTextButton(add_clipboard_form_paste)`，本段删除） | 改（删） | 对话框文本域已有系统长按粘贴；`add_clipboard_form_paste` 三语字符串删除 |
| 3 | `feature/ssh/.../SshTerminalScreen.kt:436`（`ssh_menu_paste` 菜单项） | 豁免 | 豁免类「终端内输入区」：终端 ⋯ 菜单的粘贴动作，非输入框旁冗余按钮 |
| 4 | `feature/ssh/.../SshTerminalScreen.kt:767`（`ssh_paste_fill` 确认按钮） | 豁免 | 豁免类「终端内输入区」：多行/控制字符粘贴确认框的确认动作 |
| 5 | `feature/profiles/.../ProfilesAddPanel.kt:188`（`AddTile(StarveilIcons.Clipboard)`） | 已合规 | 添加节点面板的「粘贴链接」导入渠道入口，不是输入框粘贴按钮 |
| 6 | `feature/profiles/.../ProfilesScreen.kt:334`（`readClipboardText`） | 已合规 | 打开添加面板时读一次剪贴板做可导入预览卡片，无粘贴按钮 UI |
| 7 | `feature/editor/.../ProfileEditorScreen.kt:1012`（`editor_paste_fill` 「填充」） | 已合规 | 解析分享链接并回填表单的解析动作，不是系统剪贴板粘贴按钮（输入框本身用系统长按粘贴） |
| 8 | `feature/editor/.../ProfileEditorScreen.kt:978`（`editor_paste_filled` 状态文案） | 已合规 | 填充结果文案，非按钮 |
| 9 | `core/ui/.../util/Clipboard.kt:62`（`readClipboardText` 定义） | 已合规 | 剪贴板读取工具定义；当前唯一调用者为上条 `ProfilesScreen.kt:334` |

附：三语字符串 `add_row_paste` / `add_row_paste_sub` / `profiles_dialog_paste_link` / `profiles_import_paste` / `profiles_import_hint` 在主代码中无 `R.string` 引用（历史遗留死字符串，非按钮）；本段未新增/未恢复任何粘贴按钮。

### ③ 警告图标（grep：`StarveilIcons.Warning`）

总命中 4 = 改 4 + 豁免 0 + 已合规 0（另有 `StarveilInlineError` 调用点 7 处继承，列于表后）。

| # | 文件:行号 | 判定 | 理由 |
| --- | --- | --- | --- |
| 1 | `core/ui/.../components/StarveilInlineError.kt:49`（容器尺寸 `:52`） | 改 | 容器 `inlineErrorIconSize` 18dp → `warningIconSize` 20dp；图标仍为 24 viewport / stroke 1.5 线条 `StarveilIcons.Warning`，语义 `warn` 色 |
| 2 | `feature/settings/.../RuleTestScreen.kt:1214`（容器尺寸 `:1218`） | 改 | `DoctorProblemRow` 警告容器改 `warningIconSize` 20dp，语义琥珀色 |
| 3 | `feature/ssh/.../SshInteractionDialogs.kt:955`（容器尺寸 `:958`） | 改 | hostkey mismatch 警告容器改 `warningIconSize` 20dp |
| 4 | `feature/ssh/.../SshTerminalScreen.kt:1783`（容器尺寸 `:1786`） | 改 | 终端错误帧警告容器改 `warningIconSize` 20dp |

`StarveilInlineError` 调用点（已合规：继承 20dp 容器 + strokeIcon 语义色）：`feature/rules/.../RulesScreen.kt:364`；`feature/rules/.../ScenesScreen.kt:264`；`feature/settings/.../ConnectionsScreen.kt:158,180`；`feature/logs/.../LogsScreen.kt:212,239`；`feature/profiles/.../ProfilesScreen.kt:615`。

## §0.4 未覆盖细节自决

1. 新增/调整 token（全部落在既有 token 文件，无 raw dp/sp/hex 进调用点）：
   - `Palette.fieldBg`：浅 `#E9E9EA` / 深 `#2C2C2E` / 纯黑 `#1C1C1E`（`Palette.kt`；`StarveilColors.fieldBg` 暴露于 `Theme.kt`）。
   - `StarveilShapes.input = RoundedCornerShape(StarveilSpacing.inputFieldCorner)`（16dp）；旧 `StarveilShapes.field`（12dp）保留给非输入表面（ProtocolCell / 按压罩等），避免误改卡片与按钮。
   - `StarveilSpacing.inputFieldCorner = 16.dp`、`searchFieldHeight = 44.dp`；`inlineErrorIconSize`（18dp）替换为 `warningIconSize = 20.dp`。
2. Material3 1.5 `OutlinedTextField` 浮动 label 的 Cutout 会裁掉容器填充，露出卡片白底；在 `StarveilTextField` 节点 modifier 上先 `clip(shape).background(fieldBg)` 再交给 `OutlinedTextField`，缺口与填充同色，不改 Material 行为与无障碍语义。重生成 `docs/ui-baselines/q-round/editor/*.png` 7 张 golden。
3. 搜索框（`StarveilSearchField` / `SshSearchField`）用固定 `height(searchFieldHeight)` 44dp 而非 `heightIn(min=...)`，保证胶囊圆角=高/2 与清除按钮 44dp 命中；`HostListScreenTest` 搜索框期望 48→44。
4. SSH 字段统一升到 52dp 后表单变高，`ForwardScreenTest` 的 bind-lan 点击前补 `performScrollTo()`（仅测试适配，无生产行为变化）。
5. 新发现（非 D 类别，仅记录）：`Profiles` 仍有 5 个无引用的历史 paste 字符串；`StarveilShapes.field` 仍有非输入消费者（留给 G/J 段统一形态时评估）。

## 测试与静态检查

命令模板（本机内存约束：`GOMAXPROCS=2 --no-daemon --max-workers=1`）：

- `./gradlew :core:ui:testDebugUnitTest :feature:settings:testDebugUnitTest :feature:profiles:testDebugUnitTest`
- `./gradlew :feature:ssh:testDebugUnitTest`
- `./gradlew :feature:editor:testDebugUnitTest :feature:rules:testDebugUnitTest :feature:logs:testDebugUnitTest :app:testDebugUnitTest`

结果（0 failed / 0 errors）：

| 模块 | 测试数 | 失败 | 错误 | 跳过 |
| --- | --- | --- | --- | --- |
| `:core:ui` | 166 | 0 | 0 | 0 |
| `:feature:settings` | 108 | 0 | 0 | 0 |
| `:feature:ssh` | 578 | 0 | 0 | 29 |
| `:feature:profiles` | 105 | 0 | 0 | 0 |
| `:feature:editor` | 25 | 0 | 0 | 0 |
| `:feature:rules` | 59 | 0 | 0 | 0 |
| `:feature:logs` | 12 | 0 | 0 | 0 |
| `:app` | 68 | 0 | 0 | 0 |

静态检查：

- `./scripts/leak-scan.sh` → clean
- `checkTranslations` → 12 modules, 2285 strings, all translated
- `uiTokenCheck` → 13 files with existing dp debt, all within baseline; no literal colours
- `motionTokenCheck` → 125 files, all animations use Motion

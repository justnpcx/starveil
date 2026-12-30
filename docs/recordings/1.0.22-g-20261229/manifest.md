# z71 合并整改 G 段证据（1.0.22-g）

- 基线：`a38da7d5838fddf471bc320db83fd0bf7699d05c`（PR #210 合并后的 main）
- 分支：`feat/1.0.22-g`
- 证据目录：`docs/recordings/1.0.22-g-20261229/`
- 范围：G1 形态数值统一表、G2 字阶与字体收口、G3 组件层收口。
- 所有验收项均为二值（过/不过）；行为/量测项由 Robolectric Compose 像素与语义测试覆盖，截图为辅助证据。

## 1. G1 验收项映射

| 验收项 | 结论 | 行为/量测断言（测试名） | 证据截图 |
| --- | --- | --- | --- |
| G1-1 形态数值统一表：卡片 20 / 按钮胶囊（高/2）主次同高 52dp / 对话框 20 / Sheet 顶部 28 / 搜索框胶囊 44dp + 浅灰填充 / 列表行高 60 minHeight / 焦点环圆角=容器圆角、环宽 2dp、主题色、外扩 2dp / 组名→§F4 / 值文字 16sp / 勾选 20dp 容器 + 1.5 笔画 / chevron→§B1 | 过 | `G1GeometryTest > g1 tokens carry the unified geometry table`：`StarveilShapes.card/block/tile/sshCard/dialog/sshDialog == RoundedCornerShape(20.dp)`、`sheet == RoundedCornerShape(topStart=28.dp, topEnd=28.dp)`、`search/sshSearch/sshButton == RoundedCornerShape(percent=50)`；`buttonHeight=52`、`searchFieldHeight=44`、`sshRowMinHeight=60`、`focusRingStroke=2`、`focusRingOutset=2`、`focusRingRadiusCard=20`、`checkBadgeSize=20`、`themeCheckBed=20`、`strokeMid=1.5`、`chevronInline=18`、`chevronRowEnd=20`。`G1GeometryTest > card button and search field render their G1 geometry`：像素校验卡片 20dp 圆角、主/次按钮同高 52dp 且胶囊角不填充（主 `accentStrong`、次 `segBg`）、搜索框 44dp 胶囊 + `fieldBg` 填充。`G1GeometryTest > focus ring sits 2dp outside the container with its corner radius`：焦点环落在容器外 `[-2dp,0]`、线宽 2dp（像素计数 2dp±2px）、圆角处不涂方角。`G1GeometryTest > check badge chevron and value styles follow the G1 numbers`：勾选徽章 20×20、chevron 20×20、Check 图标单路径 `strokeLineWidth=1.5`。`SshG1GeometryTest > ssh value row is a 60dp row with 16sp value on a 20dp card`：SSH 值行 ≥60dp、值文本 `fontSize=16.sp`。`SshG1GeometryTest > ssh confirm dialog uses 20dp corners and two 52dp capsule buttons`：`sshDialog=20dp`、`sshButton` 胶囊，确认/取消按钮均 52dp。`SshG1GeometryTest > ssh search field is a 44dp capsule with the shared field fill`：44dp、圆角不填充、`fieldBg` 填充。组名统一见 F 段 F4（`StarveilGroupHeader` 已删除，全 App 0 引用，统一 `StarveilGroupHeading`）。 | `g1-core-controls-1.0-zh-Hans-ltr-light.png`、`g1-core-badge-chevron-1.0-zh-Hans-ltr-light.png`、`g1-ssh-value-1.0-zh-Hans-ltr-light.png`、`g1-ssh-dialog-1.0-zh-Hans-ltr-light.png`、`g1-ssh-search-1.0-zh-Hans-ltr-light.png` |
| G1-2 大字号与多态复验：fontScale 1.0/1.3/2.0 下几何不缩水、文本不裁切；深色主题沿用同一几何 | 过 | `G1GeometryTest > core controls keep their G1 geometry at font scale 2`：2.0 档按钮高度 ≥52dp、搜索框仍 44dp（胶囊不被撑成矩形）。`SshG1GeometryTest > ssh rows and search keep their G1 geometry at 1_3 in dark mode`：1.3 档深色 SSH 行高仍 ≥60dp。既有 `E3TypographyCaptureTest`（组头 1.0/1.3/2.0 行高随字号增长）同步通过。 | `g1-core-controls-2.0-zh-Hans-ltr-light.png`、`g1-ssh-value-1.3-zh-Hans-ltr-dark.png` |

## 2. 截图索引

| 文件 | 面 | 状态 | fontScale | locale | 方向 | 主题 | 生成测试 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `g1-core-controls-1.0-zh-Hans-ltr-light.png` | 核心控件（卡片/主次按钮/搜索框） | 默认 | 1.0 | zh-Hans | ltr | light | `G1GeometryTest` |
| `g1-core-controls-2.0-zh-Hans-ltr-light.png` | 核心控件（卡片/按钮/搜索框） | 默认 | 2.0 | zh-Hans | ltr | light | `G1GeometryTest` |
| `g1-core-badge-chevron-1.0-zh-Hans-ltr-light.png` | 勾选徽章与 chevron | 默认 | 1.0 | zh-Hans | ltr | light | `G1GeometryTest` |
| `g1-ssh-value-1.0-zh-Hans-ltr-light.png` | SSH 值行 + 卡片 | 默认 | 1.0 | zh-Hans | ltr | light | `SshG1GeometryTest` |
| `g1-ssh-value-1.3-zh-Hans-ltr-dark.png` | SSH 值行 + 卡片 | 默认 | 1.3 | zh-Hans | ltr | dark | `SshG1GeometryTest` |
| `g1-ssh-dialog-1.0-zh-Hans-ltr-light.png` | SSH 确认对话框 | 删除确认 | 1.0 | zh-Hans | ltr | light | `SshG1GeometryTest` |
| `g1-ssh-search-1.0-zh-Hans-ltr-light.png` | SSH 主机搜索框 | 空查询 | 1.0 | zh-Hans | ltr | light | `SshG1GeometryTest` |

说明：G1 为形态几何项，截图默认 zh-Hans + 浅色；另以 1.3 深色与 2.0 浅色复验。en / zh-Hant / 纯黑 / RTL 面由既有 A–F 证据与各页面测试覆盖，本段 G2/G3 证据补齐时再补充对应面。

## 3. 同类扫分母对账（G1）

- **卡片圆角**：`StarveilCard(` 调用 85 处，默认 `card`/`block`/`tile` 均 20dp；SSH 卡片统一显式 `shape = StarveilShapes.sshCard`（token `sshCardCorner = 20.dp`，原 18dp 已删）。豁免：无。
- **按钮胶囊与同高**：`StarveilButton(` 调用 169 处；默认形状 `CircleShape`（胶囊）、`heightIn(min = buttonHeight = 52.dp)`；SSH 调用统一 `shape = StarveilShapes.sshButton`（原 `sshButtonCorner = 16.dp` 已删，改为 `chip` 胶囊），主/次/确认/危险同高 52dp。豁免：`wide = true` 138 处保留既有 14dp 宽按钮形状（编辑页/对话框宽按钮的既有设计，非本段 16dp 目标）；`shape =` 显式覆盖仅 `sshButton`。
- **对话框 / Sheet 圆角**：`StarveilDialog` 默认 `StarveilShapes.dialog`（20dp），`StarveilSheet` 默认 `StarveilShapes.sheet`（顶部 28dp）；全 App 直接 M3 `AlertDialog(` / `ModalBottomSheet(` 调用 0（60+14 处已走包装，见 G3 对账）。
- **搜索框**：`StarveilSearchField(` 5 处、`SshSearchField(` 2 处，均为 `height(searchFieldHeight = 44.dp)` + `StarveilShapes.search`（胶囊）+ `StarveilColors.fieldBg` 填充；SSH 原 14dp 矩形 `sshSearchCorner` 已删，`sshSearch = search`。
- **列表行高**：`sshRowMinHeight` 64→60dp，`SshSwitchRow` / `SshValueRow` 均 `heightIn(min = sshRowMinHeight)`；核心 `rowHeight = 60.dp`（`entryRowHeight = rowHeight`）。SSH 多行密钥输入框 `heightIn(min = sshRowMinHeight + lg)`。
- **焦点环**：`.focusRing(` 调用 65 处，圆角全部走 `StarveilSpacing.focusRingRadius*` token；`drawFocusRing` 改为 `outset = focusRingOutset = 2.dp`、`stroke = focusRingStroke = 2.dp`、描边中心内缩半笔宽使环落在容器外 `[-2dp,0]`；组件圆角对齐：`StarveilCard`/`StarveilEntryRow`/`StarveilRadio` = `focusRingRadiusCard`(20)，`StarveilButton` 胶囊 = `buttonHeight / 2`，`StarveilChip`/`StarveilSegmented` = `chipHeight / 2`，`StarveilSwitch` = `switchHeight / 2`，`StarveilPillAction` = `pillActionHeight / 2`，`StarveilDropdownMenuItem` = `focusRingRadiusTile`，`StarveilTextAction` = `xs`（原 10dp）。
- **组名（§F4）**：`StarveilGroupHeader` 从 `StarveilChrome.kt` 删除，全 App main 0 引用；全部调用点迁移 `StarveilGroupHeading`（`RuleEditor.SectionLabel`、`PerApp.GroupLabel`、`NodeChoiceList.SectionLabel` 私有拷贝已删/重写）。
- **值文字**：`SshValueRow` 值文本 `StarveilType.body`（16sp，原 13.5sp）；SSH 两个 Android `EditText`（`KeyvaultScreen.kt` 原 13.5sp、`SshPasswordField.kt` 原 16f）统一改读 `StarveilType.body.fontSize.value`。
- **勾选标记**：`StarveilSelectedBadge` 默认 `checkBadgeSize = 20.dp`；`themeCheckBed` 18→20dp；`StarveilIcons.Check` 单路径笔画 1.5。
- **chevron（§B1）**：全 App 唯一 `InlineChevron`，笔画 `StarveilSpacing.strokeMid`（1.5dp），容器 18/20dp（`chevronInline` / `chevronRowEnd`），`SshValueRow` 行尾使用 20dp `ChevronDirection.Right`。

## 4. 测试与静态检查（G1）

命令模板：`GOMAXPROCS=2 ./gradlew --no-daemon --max-workers=1 -Dorg.gradle.jvmargs="-Xmx1536m -Dfile.encoding=UTF-8 -XX:+UseParallelGC" -Dkotlin.daemon.jvmargs="-Xmx1280m" ...`

| 测试类 | 模块 | 用例数 | 通过 | 失败 |
| --- | --- | --- | --- | --- |
| `G1GeometryTest` | `core/ui` | 5 | 5 | 0 |
| `SshG1GeometryTest` | `feature/ssh` | 4 | 4 | 0 |

- 执行命令：`:core:ui:testDebugUnitTest --tests 'com.justnpcx.starveil.core.ui.components.G1GeometryTest' :feature:ssh:testDebugUnitTest --tests 'com.justnpcx.starveil.feature.ssh.ui.SshG1GeometryTest'` → BUILD SUCCESSFUL。
- 受影响模块全量单测（新增 G1 测试前）9 个模块：1313 用例，1284 通过，0 失败，29 跳过（SSH 既有跳过）。
- `uiTokenCheck`：通过（裸 dp 仅 theme/ token 表；裸 sp 生产代码 0；theme/ 重复颜色 0）。
- 视觉回归 baseline：G1 形态变更属预期，重录 8 张（`design-system-{day,night,night-black}.png`、`r-round/picker/picker-{light,dark,black,manual-light}.png`、`z12/picker-expanded.png`）。
- 测试重写的 395 个历史 docs 证据已还原，仅保留本次 baseline 与 G 证据目录。

## 5. §0.4 自决与新发现

- 新增/调整 token：`focusRingOutset = 2.dp`、`focusRingRadiusCard = 20.dp`；`sshCardCorner` 18→20、`sshDialogCorner` 24→20、`sshRowMinHeight` 64→60；删除 `sshSearchCorner`、`sshButtonCorner`；新增 G3 组件几何 token 表（`iconDefaultSize`、`strokeMid`、`switch*`、`latencyPill*`、`skeleton*`、`autoRow*`、`addPanel*`、`core*`、`nodeChoiceLeading`、`checkBadgeSize` 等，供 G3 裸 dp 清零使用）；`themeCheckBed` 18→20。
- `StarveilType.body`（16/22）与 `secondary`（14/20）补入字阶表，供 SSH 值文字与 G2 字阶收口复用；`runtimeSp()` 作为唯一 `.sp` 转换入口（终端/角标运行时换算）。
- 焦点环改为外扩后，`E3TypographyCaptureTest` 的 1.3 档组头高度实测 21.67dp（API 34 非线性字体缩放），断言由线性预期 23.4 更新为 21.7±0.8。
- `wide = true` 宽按钮保留 14dp 既有形状（不在本段 SSH 16→胶囊目标内）；如后续设计统一要求宽按钮胶囊化，可在 J/K 段再评估。
- 版本说明：已在 `CHANGELOG.md` 的 `[Unreleased]` 记录 G1 变更（L 段发版时迁移至 `[1.0.22]` 并补三语 Release notes）。

## 6. G2 验收项映射

| 验收项 | 结论 | 行为/量测断言（测试名） | 证据截图 |
| --- | --- | --- | --- |
| G2-1 字阶收口：SSH 裸 sp 47 处全改字阶 token（标题 22 / 正文 16 / 次文 14 / 组名 13 / 说明 12，SemiBold/Regular）；全 App 生产代码除 `Typography.kt` 外裸 sp 为 0 | 过 | `G2TypographyTokenTest > no production file outside Typography writes a bare sp`：扫描 `app/src/main`、`core/ui/src/main`、`feature/*/src/main`，裸 sp 正则命中 0、`import androidx.compose.ui.unit.sp` 除 `Typography.kt` 外 0；`G2TypographyTokenTest > the converged type roles carry the G2 sizes and weights`：`pageTitle=22`、`body=16`、`secondary=14`、`sectionHeading=13`、`footnote=12`，`sectionHeading.fontWeight=600`、`footnote=400`；`SshG2TypographyTest > ssh main has no bare sp and keeps the 12 and 16 form roles`：`feature/ssh/src/main` 裸 sp 0 且无 `unit.sp` import，`SshLabelStyle=12sp/600`、`SshInputStyle=16sp/400` | `g2-type-roles-1.0-zh-Hans-ltr-light.png`、`g2-type-roles-2.0-zh-Hans-ltr-light.png`、`g2-ssh-type-1.0-zh-Hans-ltr-light.png`、`g2-ssh-type-1.3-zh-Hans-ltr-light.png`、`g2-ssh-type-2.0-zh-Hans-ltr-light.png` |
| G2-2 字体与组件收口：22 个 Compose `TextStyle` 全带 `fontFamily`；组标签 7 份并为 F4（唯一 `StarveilGroupHeading`）；K 段棘轮新增裸 sp 检查上限 0；三语/深色/纯黑/RTL 复验 | 过 | `G2TypographyTokenTest > every compose TextStyle names a bundled fontFamily`：生产代码 `TextStyle(` 共 24 处，22 个 Compose 角色全部含 `fontFamily`；仅 Glance `StarveilWidget.kt` 2 处平台 `TextStyle` 豁免（Glance API 无 `fontFamily`）。`G2TypographyTokenTest > the seven private group label copies are gone`：`StarveilGroupHeader`/`SshGroupLabel`/`SyncGroupLabel`/`SettingsGroupLabel`/`SshSectionLabel`/`GroupHeaderRow`/`SectionLabel`/`GroupLabel` 定义 0，`fun StarveilGroupHeading(` 唯一 1 处。`uiTokenCheck` 已含裸 sp 规则（`raw sp` + `use StarveilType`，上限 0）。`SshG2TypographyTest > ssh typography specimen covers scales themes and forced rtl` 与 `SshG2EnTypographyTest` / `SshG2ZhHantTypographyTest` 捕获 1.0/1.3/2.0、light/dark/black、en/zh-Hant、强制 RTL 面 | `g2-ssh-type-1.0-zh-Hans-ltr-dark.png`、`g2-ssh-type-1.0-zh-Hans-ltr-black.png`、`g2-ssh-type-1.0-zh-Hans-rtl-light.png`、`g2-ssh-type-1.0-en-ltr-light.png`、`g2-ssh-type-1.0-zh-Hant-ltr-light.png` |

## 7. G3 验收项映射

| 验收项 | 结论 | 行为/量测断言（测试名） | 证据截图 |
| --- | --- | --- | --- |
| G3-1 components 豁免区 128 处裸 dp 清零；重复颜色值合并单一 token，CI 新增颜色重复检查 | 过 | `G3ComponentsTest > components and icons carry no bare dp literal`：扫描 `core/ui/.../components` 与 `icons` 共 28 个文件裸 dp 命中 0；`build.gradle.kts` 的 `uiTokenCheck` 仅 `theme/` 为 `tokenDirs`（`if (!isToken)` 检查 dp）。`G3ComponentsTest > theme colour literals are unique single tokens`：`theme/` 目录 101 个 `Color(0x…)` 全部唯一、重复 0，`PaletteHex.kt` 存在，`uiTokenCheck` 含 `duplicate colour value` 检查 | `g3-dialog-1.0-zh-Hans-ltr-light.png`、`g3-sheet-1.0-zh-Hans-ltr-light.png` |
| G3-2 全 App Dialog 经 `StarveilDialog` 包装圆角 20dp、Sheet 经 `StarveilSheet` 包装顶部圆角 28dp | 过 | `G3ComponentsTest > dialog shell renders 20dp corners`：渲染 `StarveilDialog` 后像素测得上/下角 1dp 行内缩 11–17dp（≈20dp 圆角），方角被裁切。`G3ComponentsTest > sheet shell renders 28dp top corners and square bottom`：`StarveilSheet` 顶部 1dp 行内缩 18–23.5dp（≈28dp）、底部内缩 ≤2.5dp（平角）。`G3ComponentsTest > every dialog and sheet goes through the shared shells`：全 App 直接 M3 `AlertDialog(` / `ModalBottomSheet(` 调用 0、M3 import 0（仅包装文件内），`StarveilDialog` 调用 60 处、`StarveilSheet` 调用 14 处，默认 shape 分别为 `StarveilShapes.dialog`/`StarveilShapes.sheet` | `g3-dialog-1.0-zh-Hans-ltr-light.png`、`g3-sheet-1.0-zh-Hans-ltr-light.png` |
| G3-3 `SshComponents.kt`（703 行）拆解：整文件删除，拆分为 ≤200 行文件（二选一声明：删除 + 8 文件拆分） | 过 | `G3ComponentsTest > ssh components are split into files of at most 200 lines`：`SshComponents.kt` 不存在；8 个拆分文件均存在且行数 ≤200：`SshFields.kt` 164、`SshPasswordField.kt` 194、`SshRows.kt` 111、`SshDialogs.kt` 101、`SshPlaceholderScreen.kt` 59、`SshRouteSegmented.kt` 81、`SshCardDivider.kt` 10、`SshSearchField.kt` 107 | 同上 |

## 8. G2/G3 截图索引（续）

| 文件 | 面 | 状态 | fontScale | locale | 方向 | 主题 | 生成测试 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `g2-type-roles-1.0-zh-Hans-ltr-light.png` | 字阶角色样张 | 默认 | 1.0 | zh-Hans | ltr | light | `G2TypographyTokenTest` |
| `g2-type-roles-2.0-zh-Hans-ltr-light.png` | 字阶角色样张 | 默认 | 2.0 | zh-Hans | ltr | light | `G2TypographyTokenTest` |
| `g2-ssh-type-1.0-zh-Hans-ltr-light.png` | SSH 字阶样张 | 默认 | 1.0 | zh-Hans | ltr | light | `SshG2TypographyTest` |
| `g2-ssh-type-1.3-zh-Hans-ltr-light.png` | SSH 字阶样张 | 默认 | 1.3 | zh-Hans | ltr | light | `SshG2TypographyTest` |
| `g2-ssh-type-2.0-zh-Hans-ltr-light.png` | SSH 字阶样张 | 默认 | 2.0 | zh-Hans | ltr | light | `SshG2TypographyTest` |
| `g2-ssh-type-1.0-zh-Hans-ltr-dark.png` | SSH 字阶样张 | 默认 | 1.0 | zh-Hans | ltr | dark | `SshG2TypographyTest` |
| `g2-ssh-type-1.0-zh-Hans-ltr-black.png` | SSH 字阶样张 | 默认 | 1.0 | zh-Hans | ltr | black | `SshG2TypographyTest` |
| `g2-ssh-type-1.0-zh-Hans-rtl-light.png` | SSH 字阶样张 | 强制 RTL | 1.0 | zh-Hans | rtl | light | `SshG2TypographyTest` |
| `g2-ssh-type-1.0-en-ltr-light.png` | SSH 字阶样张 | 默认 | 1.0 | en | ltr | light | `SshG2EnTypographyTest` |
| `g2-ssh-type-1.0-zh-Hant-ltr-light.png` | SSH 字阶样张 | 默认 | 1.0 | zh-Hant | ltr | light | `SshG2ZhHantTypographyTest` |
| `g3-dialog-1.0-zh-Hans-ltr-light.png` | 共享对话框 | 标题/正文/主按钮 | 1.0 | zh-Hans | ltr | light | `G3ComponentsTest` |
| `g3-sheet-1.0-zh-Hans-ltr-light.png` | 共享底部 Sheet | 标题/说明 | 1.0 | zh-Hans | ltr | light | `G3ComponentsTest` |

## 9. G2/G3 同类扫分母对账与测试

### 9.1 字阶与字体（G2）

- 生产代码裸 sp：`app/src/main`、`core/ui/src/main`、`feature/*/src/main` 除 `core/ui/.../theme/Typography.kt`（token 表 + `runtimeSp` 唯一 `.sp` 入口）外命中 **0**；`import androidx.compose.ui.unit.sp` 除 `Typography.kt` 外 **0**（`StarveilLatencyPill.kt`/`StarveilChip.kt` 未用 import 已删）。
- SSH 裸 sp 47 处全部迁移字阶 token：`SshFields.kt`（`SshLabelStyle=footnote SemiBold 12`、`SshInputStyle=body 16`）、`SshRows.kt`（值文字 `body 16`）、`SshHelpScreen.kt`（小节标题 `footnote SemiBold`）、`SyncScreen.kt`（恢复密钥 `body SemiBold`）、`TerminalPageChrome.kt`（副行/工具文字/`Aa`/断开 = `footnote`/`secondary`、链接 `mono`）、`FontSizeSheet.kt`（`numInline SemiBold`）、`SshCommandsSheet.kt`（标签 `footnote SemiBold`）、`HostEditScreen.kt`（错误 `footnote`）、`PairingScreen.kt`（手输码 `numInline`、SAS `subPageTitle`）、`SshPasswordField.kt`/`KeyvaultScreen.kt`（Android `EditText` `setTextSize` 改读 `StarveilType.body.fontSize.value`）；`SshTerminalScreen.kt`/`TerminalKeyBar.kt`/`RulesSecondaryScreens.kt`/`NodeControlBar.kt` 的运行时换算统一走 `runtimeSp()`；`SshG2TypographyTest` 断言 `feature/ssh/src/main` 裸 sp 0。
- `TextStyle(` 生产代码共 **24** 处：`Typography.kt` 20 + `TerminalKeyBar.kt` 2 + `StarveilWidget.kt` 2；22 个 Compose 角色全部带 `fontFamily`；豁免 `StarveilWidget.kt:146,157` 为 Glance 平台 `TextStyle`（Glance 无 `fontFamily` API）。
- 组标签 7 份：`StarveilGroupHeader`（`StarveilChrome.kt`，已删）、`SshGroupLabel`（原 `SshComponents.kt`）、`SyncGroupLabel`（`SyncScreen.kt`）、`SettingsGroupLabel`（`TerminalSettingsScreen.kt`）、`SshSectionLabel`（`SshKeepAliveScreen.kt`）、`GroupHeaderRow`（`HostListScreen.kt`）、`RuleEditor.SectionLabel`/`PerApp.GroupLabel`/`NodeChoiceList.SectionLabel` 私有拷贝均已删除，全部调用点直接调用 `StarveilGroupHeading`（定义唯一 1 处）。
- 棘轮：`build.gradle.kts` 的 `uiTokenCheck` 新增 `raw sp` 正则（排除 `Typography.kt` 与 `src/test`），违规即红，上限 0。

### 9.2 组件层（G3）

- 裸 dp：`components/` + `icons/` 原 **128** 处（28 个文件：ConnectionCore 12、AddPanel 10、StarveilSwitch 9、StarveilSkeleton 9、StarveilLatencyPill 9、StarveilSegmented 6、NodeRow 6、StarveilChrome 5、StarveilCard 5、StarveilIcons 4、StarveilEntryRow 4、StarveilButton 4、NodeHealthChart 4、StarveilTextAction 3、StarveilStar 3、StarveilPillAction 3、StarveilChip 3、ChainProxySheet 3、ThemeColorEditor 2、StarveilTextButton 2、StarveilSpinner 2、StarveilSnackbarHost 2、StarveilBadge 2、StarveilAutoRow 2、NodeChoiceList 2、StarveilRadio 1、StarveilDropdownMenuItem 1、InlineChevron 1）全部迁至 `StarveilSpacing` G3 几何 token，现命中 **0**；`uiTokenCheck` 的 dp 豁免收窄为仅 `theme/`（`isToken`），components/icons 纳入强制检查。
- 重复颜色：`theme/` 原 32 组重复值（`Palette.kt` 18 组、`TerminalTheme.kt` 20 组，含跨文件重复）提为 `PaletteHex.kt` 32 个常量，`Palette.kt`/`TerminalTheme.kt`/`Theme.kt` 全部改引用；现 `theme/` 共 101 个 `Color(0x…)` 全部唯一，重复 0；`uiTokenCheck` 新增重复颜色检查（`duplicate colour value 0x…`）。
- Dialog / Sheet：全 App 原 60 处 `AlertDialog(`（含全限定写法）与 14 处 `ModalBottomSheet(` 全部替换为 `StarveilDialog(` / `StarveilSheet(`；新增 `StarveilDialog.kt`（默认 `StarveilShapes.dialog` 20dp、`card` 底、ink 文本色、`tonalElevation = none`）与 `StarveilSheet.kt`（默认 `StarveilShapes.sheet` 顶部 28dp、`card` 底）；删除 9 个文件残留的未用 M3 `ModalBottomSheet`/`AlertDialog` import；现直接 M3 调用与 import 均 **0**。
- `SshComponents.kt`：原 696/703 行整文件删除，拆为 8 个文件（164/194/111/101/59/81/10/107 行，均 ≤200）。
- 新增 G2/G3 测试：`G2TypographyTokenTest`（core/ui，5 例）、`G3ComponentsTest`（core/ui，6 例）、`SshG2TypographyTest`（2 例）+ `SshG2EnTypographyTest`（1 例）+ `SshG2ZhHantTypographyTest`（1 例）= 15 例，全部通过；加上 G1 的 9 例，G 段新增测试共 24 例。
- 静态检查：`./scripts/leak-scan.sh` → `leak-scan: clean`；`checkTranslations uiTokenCheck motionTokenCheck` → `checkTranslations: 12 modules, 2288 strings, all translated`、`uiTokenCheck: 13 files with existing dp debt, all within baseline; no literal colours`、`motionTokenCheck: 132 files, all animations use Motion`。

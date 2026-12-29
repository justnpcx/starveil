# z71 合并整改 G 段证据（1.0.22-g）

- 基线：`a38da7d5838fddf471bc320db83fd0bf7699d05c`（PR #210 合并后的 main）
- 分支：`feat/1.0.22-g`
- 证据目录：`docs/recordings/1.0.22-g-20261229/`
- 范围：G1 形态数值统一表（本文件先归档 G1；G2 字阶字体、G3 组件层收口完成后在本文件续录）。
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

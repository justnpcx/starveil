# 1.0.14 A 段（P1-1/2/3/6 大字号与回归四簇）证据

基线：`52c3330fc1524ade821b97a3e1cf5ab56caba8c4`（tag `v1.0.13`）。开工复核：`versionName=1.0.13`、`versionCode=10013`，1.0.14 各段未落地。

## 开工清单（每词：总命中 / 生产命中 / 豁免命中）

统计口径：`app/` `core/` `feature/` 下 `.kt`/`.xml`，排除 `build/`；生产命中 = `src/main/`；豁免命中 = 测试/preview/生成代码（本仓为 `src/test`、`src/benchmark`）。命中按出现次数计。

| 词 | 总命中 | 生产命中 | 豁免命中 |
| --- | ---: | ---: | ---: |
| `HubRow` | 16 | 8 | 8 |
| `HubAboutRow` | 6 | 2 | 4 |
| `hub_export_sub` | 5 | 4 | 1 |
| `PerAppScreen` | 3 | 3 | 0 |
| `ProfileEditorScreen` | 9 | 5 | 4 |
| `TopAppBar` | 8 | 8 | 0 |
| `StarveilTopAppBar` | 3 | 3 | 0 |
| `maxLines` | 133 | 124 | 9 |
| `softWrap` | 42 | 41 | 1 |
| `StarveilEntryRow(` | 16 | 10 | 6 |
| `entryRowValueMaxWidth` | 3 | 2 | 1 |
| `WelcomeScreen` | 5 | 3 | 2 |
| `StarveilSegmented` | 7 | 6 | 1 |
| `StarveilNavBar` | 3 | 2 | 1 |
| `SwipeDeleteRow` | 11 | 7 | 4 |
| `NodeRow` | 26 | 8 | 18 |
| `StarveilSwitch(` | 13 | 7 | 6 |
| `StarveilChip(` | 19 | 16 | 3 |
| `toggleable` | 20 | 12 | 8 |
| `clickable` | 90 | 77 | 13 |
| `selectable` | 27 | 20 | 7 |
| `ContrastTest` | 2 | 1 | 1 |
| `LocalTopBarActions` | 16 | 15 | 1 |
| `StarveilPillAction` | 46 | 42 | 4 |

## A1 HubRow 副标题恢复 4 行

- `app/.../HubScreen.kt`：`HubRow` 副标题 `maxLines` 2→4（保留 `Ellipsis`），标题 `maxLines=2` 不变；`HubAboutRow` 副标题 `maxLines=2` 不变。
- 6 行 HubRow 组件类型均为 `HubRow`（诊断自检/连接明细/日志/导出完整诊断包/设置/场景），1 行 `HubAboutRow`（关于）。
- 测试：`app/src/test/.../HubRowReadabilityTest.kt` 重写——en 1.0/1.3/1.5 七行标题与副标题逐行断言全文（`didOverflowHeight=false`、末行 `getLineEnd==length`、无省略）；en 2.0 断言 ≤4 行（About ≤2）且溢出必为省略号；zh-Hans 1.0 对照全文断言。

## A2 PerApp target 不限宽

- `feature/settings/.../PerAppScreen.kt` `AppRow`：删 `widthIn(max=entryRowValueMaxWidth)` 与 target 的 `Ellipsis`。
- 新增 token：`StarveilSpacing.perAppTargetInlineMaxWidth = 164.dp`、`StarveilSpacing.perAppPackageMinWidth = 120.dp`。
- 判定：用 `rememberTextMeasurer()` 测当前 fontScale/locale 下 target 单行 intrinsic 宽；≤164dp 留第二行右列（`maxLines=2`、`softWrap=true`、右对齐），>164dp 下沉第三行（`maxLines=3`、全文、右对齐）；包名 `MiddleEllipsisText` 保尾，行内态包名列 `widthIn(min=120dp)`。
- 测试：`feature/settings/src/test/.../PerAppRowTest.kt` 重写——en 1.0/1.3/1.5 的 `Tunnel default` 留第二行且包名宽 ≥120dp；en 2.0 `Tunnel default`/`Deleted node`/长节点名全文 ≤3 行、右对齐、包名保尾、同名双应用可区分；zh-Hans 2.0 最长 target 全文。

## A3 ProfileEditor 自带顶栏纳入 B2 律

- 同类扫：`grep TopAppBar/StarveilTopAppBar` 全部调用点——`core/ui/.../StarveilTopAppBar.kt` 定义；`feature/editor/.../ProfileEditorScreen.kt` 唯一调用（Shell 外自带顶栏）。Shell 内 6 注册页沿用 1.0.13 B2 不变；**无其他自带顶栏**。
- `ProfileEditorScreen.kt`：fontScale <1.5 保持原 `StarveilTopAppBar`（Cancel 胶囊与标题同行）；≥1.5 标题独占整行、`maxLines=Int.MAX_VALUE`、`softWrap=true`，Cancel 胶囊移至标题下方固定行（滚动区外，容器/48dp/标签不变），表单滚动区在其下。ProfileEditor 无独立返回箭头，Cancel 胶囊即唯一退出；遍历顺序为标题→Cancel→表单首项。
- 测试：新增 `feature/editor/src/test/.../ProfileEditorTopBarTest.kt`——1.0/1.3 同行；1.5/2.0 标题全文无省略、Cancel 在标题下方、表单首项在 Cancel 下方、Cancel 可点。

## A4 Welcome 1.3 裁切

- `app/.../WelcomeScreen.kt`：删 `copyMaxLines`/`TextOverflow.Ellipsis`；标题与 body `maxLines=Int.MAX_VALUE`、`softWrap=true`；文案区 `weight(1f)+verticalScroll` 居中可滚，CTA 固定底部可达。
- 测试：`app/src/test/.../WelcomeScreenReadabilityTest.kt` 重写——en/zh-Hans/zh-Hant × 1.0/1.3/2.0 断言标题与 body 全文无省略（1.0 保持单行），CTA 始终在屏内；删除旧「1.3 单行」断言。

## 测试命令与结果

- `:app:testDebugUnitTest --tests HubRowReadabilityTest --tests WelcomeScreenReadabilityTest`：通过（Hub 2 + Welcome 3 = 5 用例）。
- `:feature:settings:testDebugUnitTest --tests PerAppRowTest`：通过（2 用例）。
- `:feature:editor:testDebugUnitTest --tests ProfileEditorTopBarTest`：通过（1 用例）。
- `uiTokenCheck` / `motionTokenCheck` / `checkTranslations`：通过。

## 截图 manifest（en 默认浅色、360dp×800dp；Robolectric NATIVE 1080×2400）

| 验收项 | 截图 | 断言 |
| --- | --- | --- |
| A1 en 1.0/1.3/1.5 | `more-hub-1.0-en-ltr-light.png`、`more-hub-1.3-en-ltr-light.png`、`more-hub-1.5-en-ltr-light.png` | 七行标题/副标题全文（`HubRowReadabilityTest`） |
| A1 en 2.0 | `more-hub-top-2.0-en-ltr-light.png`、`more-hub-bottom-2.0-en-ltr-light.png` | 副标题 ≤4 行（About ≤2）溢出带省略号 |
| A1 zh-Hans 1.0 | `more-hub-1.0-zh-Hans-ltr-light.png` | 对照全文 |
| A2 en 1.0/1.3/1.5 | `perapp-row-1.0-en-ltr-light.png`、`perapp-row-1.3-en-ltr-light.png`、`perapp-row-1.5-en-ltr-light.png` | target 留第二行、包名 ≥120dp |
| A2 en 2.0 | `perapp-row-2.0-en-ltr-light.png` | target 全文 ≤3 行右对齐、包名保尾、同名可区分 |
| A2 zh-Hans 2.0 | `perapp-row-2.0-zh-Hans-ltr-light.png` | 最长 target 全文 |
| A3 en 1.0/1.3 | `editor-topbar-1.0-en-ltr-light.png`、`editor-topbar-1.3-en-ltr-light.png` | Cancel 与标题同行（零变化） |
| A3 en 1.5/2.0 | `editor-topbar-1.5-en-ltr-light.png`、`editor-topbar-2.0-en-ltr-light.png` | 标题全文、Cancel 在标题下方固定行、可点 |
| A4 三语 × 三档 | `welcome-{1.0,1.3,2.0}-{en,zh-Hans,zh-Hant}-ltr-light.png`（9 张） | 标题/body 全文、CTA 在屏内 |

## 零变化声明

- A1：1.0/1.3/1.5 副标题仅增加可用行数上限；1.0 原本容纳的文案行数不变。zh-Hans 1.0 对照断言全文。
- A2：1.0/1.3 对原 target ≤118dp fixture 保持第二行右列形态（测试断言）；超过 118dp 的原会省略 target 现改为下沉/全文，属本文件明改。
- A3：<1.5 分支代码保持原 `StarveilTopAppBar` 不变。
- A4：1.0 文案容纳时行数保持单行；CTA 改为固定底部为本文件明改。

# 1.0.22 A 段证据索引（z71 A1/A2/A3）

- 日期：2026-12-29
- 屏宽口径：360dp × 800dp，页边距 16dp，内容宽 328dp（内容左列 x=16、右列 x=344）
- 截图默认：zh-Hans / 浅色 / LTR；另注面见文件名
- 行为证据：Robolectric 交互断言（`BControlBarTest`、`D2GroupCountTest`、`ProfilesViewModelTest`）与同次渲染截图
- 测试命令：
  - `GOMAXPROCS=2 ./gradlew --no-daemon --max-workers=1 -Dorg.gradle.jvmargs="-Xmx1536m -Dfile.encoding=UTF-8 -XX:+UseParallelGC" -Dkotlin.daemon.jvmargs="-Xmx1280m" :feature:profiles:testDebugUnitTest --tests "com.justnpcx.starveil.feature.profiles.BControlBarTest" --tests "com.justnpcx.starveil.feature.profiles.D2GroupCountTest"`
  - `:core:ui:testDebugUnitTest :feature:profiles:testDebugUnitTest`
- 文件命名：`面-状态-fontScale-locale-方向-主题.png`

## 验收项 → 证据

| 验收项 | 要求摘要 | 交互断言（测试名） | 截图 |
| --- | --- | --- | --- |
| A1-1 | 控件行去框纯文字；左区整单元「组名 · N个节点」+ chevron，44dp 命中、按压 8% ink 圆角 12；整簇 184+16+88 位于 x=16..304，右内收 40 | `BControlBarTest > control row geometry is 184 plus 16 plus 88 on the 16dp margin`；`whole unit hit opens the same group menu from name count and chevron` | `nodes-all-1.0-zh-Hans-ltr-light.png`、`nodes-wide-1.0-zh-Hans-ltr-light.png`、`nodes-group-menu-1.0-zh-Hans-ltr-light.png` |
| A1-2 | 组名 15sp SemiBold ink1 左缘 x=16；计数同字号 ink2 居中点两侧空格；chevron 距计数尾 4dp | `control row geometry is 184 plus 16 plus 88 on the 16dp margin`（name left、count 文案、chevron 尺寸/右缘） | `nodes-all-1.0-zh-Hans-ltr-light.png`、`nodes-all-1.0-zh-Hant-ltr-light.png` |
| A1-3 | 长名尾省略，计数与 chevron 固定不省略，单行不换行 | `long name stays one line and pins the count and chevron`；`very long name keeps the same chevron and mode positions` | `nodes-long-name-1.0-zh-Hans-ltr-light.png`、`nodes-very-long-name-1.0-zh-Hans-ltr-light.png` |
| A1-4 | 模式组 88dp（手动 44+自动 44）；选中 ink1 SemiBold + 14×2dp 主题色下划线居中距基线 6dp；未选 ink2 Regular；行内无 ⋮ | `control row geometry is 184 plus 16 plus 88 on the 16dp margin`（label gap 14±2、下划线绘制）、`manual switches without measuring or changing the node` | `nodes-all-1.0-zh-Hans-ltr-light.png`、`nodes-single-group-1.0-zh-Hans-ltr-light.png` |
| A1-5 | 宽屏左置不拉伸；窄屏（内容宽 ≥272dp）不溢出、模式组不缩 | `wide 430dp keeps the cluster left aligned and adds right inset`；`narrow 304dp shrinks the group region and keeps the mode pair whole` | `nodes-wide-1.0-zh-Hans-ltr-light.png`、`nodes-narrow-1.0-zh-Hans-ltr-light.png` |
| A1-6 | 三语（en / zh-Hant / zh-Hans）+ 深色 / 纯黑 | `english control row keeps the 184 plus 16 plus 88 cluster`；`traditional chinese labels are manual and auto with the unit count`；`dark keeps the plain text row and theme underline`；`pure black keeps the plain text row and theme underline` | `nodes-all-1.0-en-ltr-light.png`、`nodes-all-1.0-zh-Hant-ltr-light.png`、`nodes-all-1.0-zh-Hans-ltr-dark.png`、`nodes-all-1.0-zh-Hans-ltr-black.png` |
| A1-7 | fontScale 1.0 / 1.3 / 1.5 / 2.0 单行、不裁切、计数与 chevron 固定 | `fontScale 1_3 keeps the row one line and the count and chevron visible`；`fontScale 1_5 keeps the row one line and the cluster intact`；`fontScale 2_0 keeps the row one line and the cluster intact` | `nodes-all-1.0-zh-Hans-ltr-light.png`、`nodes-all-1.3-zh-Hans-ltr-light.png`、`nodes-all-1.5-zh-Hans-ltr-light.png`、`nodes-all-2.0-zh-Hans-ltr-light.png` |
| A2-1 | `showHeaders = activeGroup==null && !searching && sections.isNotEmpty()`：全部态有组头、单组态无、搜索无、收藏/国家筛选保留 | `single group has no header and control to first card is 16dp`；`search without active group hides headers and favorites keeps its header`；`search expands within 144 and cancel keeps the filter dot` | `nodes-single-group-1.0-zh-Hans-ltr-light.png`、`nodes-favorites-1.0-zh-Hans-ltr-light.png`、`nodes-search-1.0-zh-Hans-ltr-light.png` |
| A2-2 | 全部态组头「组名 · N个节点」+ ⋮，右缘 x=344；组头 13sp SemiBold、计数 13sp ink2 带单位，全 App 一份组件 | `all state keeps headers with 24dp control gap and 8dp header to card`（13sp / 600 / 右缘 344） | `nodes-all-1.0-zh-Hans-ltr-light.png` |
| A2-3 | 控件→首组头 24dp、组头→卡 8dp、组间 24dp；单组态控件→首卡 16dp | `single group has no header and control to first card is 16dp`；`all state keeps headers with 24dp control gap and 8dp header to card`；`D2GroupCountTest` | `nodes-single-group-1.0-zh-Hans-ltr-light.png`、`nodes-all-1.0-zh-Hans-ltr-light.png` |
| A2-4 | 组头 ⋮ 与胶囊菜单入口可用；菜单行与控件行同文案「组名 · N个节点」、含管理 / 新建分组 | `whole unit hit opens the same group menu from name count and chevron`；`capsule menu still lists groups with counts actions and new group` | `nodes-group-menu-1.0-zh-Hans-ltr-light.png` |
| A2-5 | 组头与间距在窄屏 / 大字号 / 三语下不重叠 | `fontScale 1_3/1_5/2_0 ...`；`D2GroupCountTest`（title→first card 114dp） | `nodes-all-1.3-zh-Hans-ltr-light.png`、`nodes-all-2.0-zh-Hans-ltr-light.png` |
| A3-1 | 点「自动」立即对选择器范围测速并选延迟最低，snackbar「已选最快：<节点名> · <延迟>ms」 | `auto tap measures the scope picks the lowest latency and reports it`；`single group auto measures only that group's nodes` | `nodes-auto-picked-1.0-zh-Hans-ltr-light.png` |
| A3-2 | 测速中下划线主题色呼吸脉冲，重复点按不重复触发 | `auto tap measures the scope picks the lowest latency and reports it`（`autoTesting=true`、重复点击仅 1 次扫描） | `nodes-auto-picked-1.0-zh-Hans-ltr-light.png`（`autoTesting` 状态由断言覆盖） |
| A3-3 | 全部失败保持原节点、snackbar「测速失败，未切换节点」、模式保持自动 | `all auto tests failing keeps the node and reports failure` | `nodes-auto-failed-1.0-zh-Hans-ltr-light.png` |
| A3-4 | 点「手动」不测速不换节点 | `manual switches without measuring or changing the node` | `nodes-all-1.0-zh-Hans-ltr-light.png` |
| A3-5 | 首次点 / 长按「自动」显示说明「自动 = 自动选延迟最低的节点」，只显示一次 | `first auto tap shows the explanation once and still measures`；`first auto tap and long press show the one time explanation` | `nodes-all-1.0-zh-Hans-ltr-light.png`（提示由断言覆盖） |

## 新 token 清单（全部落入既有 theme 文件）

- `Typography.kt`：`rowTitleStrong`（15sp/600/20）、`sectionHeading`（13sp/600/18）、`sectionCount`（13sp/400/18）
- `Spacing.kt`：`controlRowHeight=44`、`controlGroupWidth=184`、`controlModeItemWidth=44`、`controlModeGroupWidth=88`、`controlModeGap=16`、`controlChevronGap=4`、`controlUnderlineWidth=14`、`controlUnderlineHeight=2`、`controlUnderlineCorner=1`、`controlUnderlineGap=6`、`chevronInline=18`、`chevronRowEnd=20`、`controlToGroupHeading=24`、`controlToFirstCard=16`、`sectionHeadingHeight=18`、`sshHeadingToCard=16`
- `Palette.kt`：`PressWashAlpha=0.08f`

## §0.4 自决记录

1. 英文模式标签（Manual / Auto）在 88dp 模式组内按测量宽度共享等比缩小字号（下限由 `controlModeGroupWidth - 2*sm` 推导），保证 44+44 命中与标签不被裁切、不溢出模式组；中文/繁体保持 15sp、间距 14dp。PR 记录为本段「新发现 / 自决」。
2. 组菜单行（`GroupMenuRow`）计数样式与控件行对齐为「 · N个节点」15sp，名称 15sp SemiBold，长名尾省略。
3. 自动模式测速范围：单组（含未分组筛选）只测该范围节点；「全部」测全部节点；结果按 `measuredMs` 最小者胜出，无结果视为失败并保持原节点与 AUTO 模式。
4. 旧 `NodeAutoPicker` 在 `ProfilesViewModel.setSelectionMode` 的健康值自动选择被 A3 的即时测速取代，旧 VM 测试同步改写为模式切换与 `applyAutoChoice` 语义。

## 同类扫分母对账（A 段）

- `ProfilesScreen` 组头拷贝：旧 `ProfileGroupHeader` 保留为薄包装并委托唯一 `StarveilGroupHeading`；其余手写组头待 F4 迁移（本段不新增第二份实现）。
- 控件行计数写法：旧 `GroupMenuRow` 的 `tech` 计数已改与 A1 一致（本段扫出并修复）。
- 组头间距/首卡间距：`D2GroupCountTest` 中旧期望 96dp 已随 A2 更新为 114dp（20+44+24+18+8）。

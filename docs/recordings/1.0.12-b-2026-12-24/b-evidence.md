# 1.0.12 B 段：节点页 ⋮ 收口 + 星墨盒 — 证据

日期：2026-12-24　基线：`099d5f19`（v1.0.11）；本段叠加在 A 段（`d3665520`，已随 PR #160 合入 main `a83356aa`）之上。

## 开工 grep 清单

基线 `099d5f19` 全仓 grep（28 个模式，253 行）见同目录 `b-grep-inventory.txt`（完整清单同时贴入 PR 正文）。

## B1 顶栏与组头

- **顶栏**：删除 ⋮（原 `ProfilesScreen.kt:561`，仅含「新建分组」一项）；只留 ＋ 与刷新。**偏离声明**：任务书来源写「只留 ＋」，但刷新是唯一的「测全部节点」入口，删掉会丢功能，故保留并在此列明。
- **新建分组入口**：并入 ＋ 打开的 `ProfilesAddPanel` 面板——CHANNELS 页瓷砖区下方新增一行「新建分组」（分隔线在行上，文案复用 `profiles_group_new`），点击先关面板再开 `GroupNameDialog`；订阅页（表单）不显示此行，返回 CHANNELS 可见。面板其余形态（剪贴板建议/订阅表单/粘贴链接/扫码/手动瓷砖/导入回显）未动，＋ 未改下拉菜单。
- **GroupTabsRow**：删除右端 ⋮（原 `:1669`），只保留分组 tab 的 FlowRow。
- **组菜单归属（状态表钉死）**：`showGroupHeaders(activeGroup, searching, hasSections) = activeGroup == null && !searching && hasSections`（`GroupHeaderStateTest` 四例单测钉死）。
  - `activeGroup != null`：caption 带 ⋮（含空分组、搜索中）；
  - `activeGroup == null && !searching && hasSections`：每个 section 的组头带 ⋮（多分组多组头多 ⋮）；
  - 搜索中且 `activeGroup == null`：无组菜单（无特定分组，**声明**：此时无分组上下文，故不提供组菜单）；
  - 收藏/国家筛选态：单组头照显（**声明**）；
  - caption 与组头共用 `onGroupMenu`，互斥。
- **标签**：只删组头/caption 的「文件夹」错位标签（订阅本身就是一组；MANUAL 分组亦不显文件夹）；组菜单/模式选择处 MANUAL 名保留；选择器/自动测速模式标签保留（真实运行模式）；删「·」分隔。组名 + 模式标签（仅 Selector/Fastest 时）+ 右列计数 + ⋮；不分组组头只剩组名 + 计数，无标签无 ⋮。
- **验收截图/录屏**（真机 Fire TV 192.168.50.118，armeabi-v7a debug 包，1920×1080）：
  - `b-add-panel-new-group.png`：＋ 面板瓷砖区下方「新建分组」行；`b-new-group-dialog.png`：点击后弹出的分组名对话框。
  - `b-empty-group-caption.png`：空分组 caption + ⋮。
  - `b-caption-manual.png`：MANUAL 分组 caption（无文件夹标签、无模式标签）+ ⋮。
  - `b-caption-selector.png`：JP Selector caption + SELECTOR 标签 + ⋮。
  - `b-caption-fastest.png`：SG Auto caption + FASTEST 标签 + ⋮。
  - `b-all-headers.png`：All 视图三组头（HK Manual 1 ⋮ / JP Selector SELECTOR 1 ⋮ / SG Auto FASTEST 1 ⋮）。
  - `b-search-all-no-group-menu.png`：All 下搜索「HK」，行可见、无组头 ⋮（无组菜单）。
  - `b-search-group-caption.png`：选中 JP Selector 下搜索「JP」，caption + ⋮ 保留。

## B2 节点行去 ⋮、名字列加宽

- **`StarveilNodeRow`**：删除 `onMenu` 参数与 ⋮ 按钮；右簇宽改为「实际槽位和」：星 34（`onFavorite != null`）+ trailing 宽（`trailing != null`，默认 `nodePillWidth` 56）；和为 0 时不留 spacer，名字列全宽。`nodeRowTrailingWidth`（124）与 `nodeRowMenuWidth` 已删除（零引用）；新增 `trailingWidth: Dp` 参数（默认 56）供站点锁定 check 槽 20 使用。
- **槽位表（360dp 页 / 328dp 卡 / 296dp 内宽）**：
  - 节点页 / 节点选择 sheet：徽 32 + 12 + 名字 **150** + 12 + 右簇 **90**（星 34 + pill 56）；
  - 场景目标（leading radio 36）：36 + 12 + 名字 **248**，右簇 0 无尾部 spacer；
  - 每应用列表：32 + 12 + 名字 **252**，右簇 0；
  - 站点锁定对话框（check 槽 20）：32 + 12 + 名字 **220** + 12 + check 20。
  - `NodeRowSlotWidthTest` 四例（新增 `node-row-name` testTag 量测名字列实际宽度）全部通过；场景/每应用/站点锁定/节点四面的真机截图见下。
- **菜单入口**：节点行改长按打开同一个 rowMenu sheet（`ProfilesScreen` 的 `rowMenu`，含详情头/编辑/探测/收藏/分享/前置链/移动/删除）；删除原 `longMenu` 两项下拉（`StarveilMoreMenu` / `StarveilDropdownMenuItem` 及 `showGroupMenu` 状态）；项不丢。D-pad 焦点在行卡时按 Menu 键走 `onPreviewKeyEvent` 的 `Key.Menu` 打开同一 sheet。
- **TalkBack 自定义动作**：`nodeRowActions` 新增：编辑 / 分享 / 前置链 / 移动 / 删除（手动节点）；收藏走星、探测走 pill（已有入口）；订阅节点删除口径不变（菜单可删、读屏自定义删除动作仅手动节点、不可滑删）。`NodeDeleteSemanticsTest` 断言手动节点 5 个自定义动作（末项调用删除）、订阅节点 4 个（无删除）。
- **共享行波及**：`NodeChoiceList` 删除 `onMenu` 透传并新增 `trailingWidth` 透传；`NodePickerSheet` / `DashboardScreen` 删除 `onMenu` 参数链；节点选择 sheet 同去 ⋮（点选不变，管理走 sheet 底部管理行，长按不设菜单）；站点锁定对话框 `NodeChoiceList(..., trailingWidth = 20.dp)`。
- **热区**：星 48dp 向右扩（0..48），pill 视觉 56（34..90）传 `hitHeight = 48`；星胜重叠区（34..48），pill 有效热区 42×48（48..90）；RTL 镜像同律（星向左扩，`touchAlign`/`absoluteOffset` 显式镜像）。行高 72、国家代码徽 32×30、延迟 pill 语义色永不染主题不变。
  - `NodeRowZ13Test`：名字列 150；星目标 48×48 在卡内，右边界 = row.right - 16 - 90 + 48；⋮ 不存在。
  - `NodeRowRtlTest`：RTL 下星 48×48、pill 56×48、星左 - pill 左 = 42、星右 - pill 左 = 90、pill 右 - 星左 = 14。
  - `PillHitZoneTest`：pill 有效热区为星目标左侧 42dp；⋮ 计数 0。
- **验收截图/录屏**：
  - `b-nodes-three-rows-light.png`（Robolectric 1080×2400，三行：收藏实心星 / 未收藏空心星 / 收藏，星墨盒同大、无 ⋮）；
  - `b-star-filled-hk01.png`、`b-all-headers-favorited.png`（真机收藏态）；
  - `b-longpress-row-menu.png` + `b-longpress-row-menu.mp4`（长按行打开 rowMenu sheet，七项齐全）；
  - `b-dpad-menu-row-sheet.png` + `b-dpad-menu-key-opens-row-menu.mp4`（D-pad Menu 键打开同一 sheet，初始焦点在首控件）；
  - `b-scene-target-node-list.png`（场景目标：leading radio + 无右簇，名字 248）；
  - `b-perapp-node-list.png`（每应用目标 sheet 节点列表，无 ⋮，名字 252）；
  - `b-sitelock-dialog-node-list.png`（站点锁定对话框：节点列表 + check 槽 20）；
  - `b-node-row-rtl-star-hit.png`（Robolectric RTL：星 48dp 热区盒向左扩，蓝色标注框 48dp RTL）。

## B3 星墨盒统一

- 根因：`StarOutline` 与 `StarFilled` 共用同一 `starPath`（bbox 17.2×16.4 / 24 视口），空心描边 1.5 画在路径外侧，墨盒比实心大一圈。
- 改：`StarveilIcons.kt` 空心改用 `starPathInset()`，围绕中心 (12, 11.8) 内缩 x 向 (17.2-1.5)/17.2、y 向 (16.4-1.5)/16.4，使路径 bbox + 描边 = 实心 bbox；`StarFilled` 路径不变；收藏切换动画（press scale / fill spring）不变。
- 验收：`StarInkBboxTest` 渲染 48dp 两态（白底、阈值 lum<250）断言宽高差 ≤1px、中心差 ≤1px，通过；`b-star-toggle-ink-bbox.mp4` 真机点星切换录屏（外框不跳）；三行截图见上。

## 测试更新清单

- `core/ui/.../theme/LayoutTokensTest.kt`：B2 簇 token 断言 34 + 56 = 90，删除 124/34 菜单断言。
- `core/ui/.../components/NodeRowZ13Test.kt`：名字 150；星热区 48；⋮ 零命中；去 `onMenu`。
- `core/ui/.../components/NodeRowRtlTest.kt`：RTL 星/pill 热区几何；去 `onMenu`。
- `core/ui/.../components/NodeRowTouchTargetTest.kt`：仅保留星 48dp 热区标注。
- `core/ui/.../components/SelectedPillGoldenTest.kt`：去 `onMenu`。
- `feature/profiles/.../PillHitZoneTest.kt`：42dp 有效热区；⋮ 零命中；去 `onMenu`。
- `feature/profiles/.../NodeDeleteSemanticsTest.kt`：`nodeRowActions` 自定义动作（手动 5 / 订阅 4）。
- 新增：`core/ui/.../icons/StarInkBboxTest.kt`、`core/ui/.../components/NodeRowSlotWidthTest.kt`、`feature/profiles/.../GroupHeaderStateTest.kt`。

## 金图更新声明

- `docs/ui-baselines/z13/node-row-touch-targets.png`：diff bbox (377,34,1034,220)，唯一变化为星热区叠加标注从「星+菜单」双框变为仅星 48dp 单框（⋮ 已删）。
- `docs/ui-baselines/z13/selected-pill-modes.png`：diff bbox (103,54,288,315)，唯一变化为行右簇从「星+pill+⋮」124 宽收为「星+pill」90 宽（⋮ 已删、pill 左移贴星）。
- `docs/ui-baselines/r-round/picker/picker-{light,dark,black}.png`：diff bbox 均为 (644,415,984,1677)，唯一变化为节点选择 sheet 行右簇 ⋮ 删除、星+pill 右移贴 cardInset、名字列加宽（三主题一致）。
- 上述金图已逐张目视 diff 审查后重录，非盲目重录。

## 声明

- **真机设备**：按用户授权使用 192.168.50.118（Fire TV Stick 4K Max，Android 11）抓取 B 段真机证据（50.40 为 API 25 无法安装 minSdk 29 包）；采集后已卸载 `com.justnpcx.starveil`、清理 `/sdcard` 临时文件、恢复 Fire TV IME。
- **无真机 TalkBack**：TalkBack 自定义动作由 `NodeDeleteSemanticsTest` 语义树断言验证，未在真机开启 TalkBack 逐项朗读；D-pad Menu 键为真机录屏验证。
- **RTL 证据**：`b-node-row-rtl-star-hit.png` 由 Robolectric 渲染（真机未切 RTL 语言）。
- **三行截图**：`b-nodes-three-rows-light.png` 由 Robolectric 1080×2400 渲染（Fire TV 1920×1080 无法同时呈现三行 72dp 行的 1.3 字号完整组合）；真机已另取 `b-star-filled-hk01.png` / `b-all-headers-favorited.png` 作为收藏/未收藏真实呈现作证。
- **未改项**：节点名省略算法（1.0.11 B 段）、行高 72、国家代码徽 32×30、pill 语义色、滑删快照/订阅节点不可滑删、圆环速率弧。

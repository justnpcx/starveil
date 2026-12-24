# 1.0.12 G 段证据（G1–G4）

基线：main `1e0a2fcf`（F 段合并后），分支 `feat/1.0.12-g`。设备：Fire TV Stick 4K Max
（192.168.50.118，Android 11，Fire OS，320dpi；竖屏模拟 1080x1920 @480dpi，font_scale 1.0）。
本段只做 1.0.11 剩余 P1 四项：G1 E-G4 / G2 E-A2 / G3 E-A5 / G4 E-G5。

## G1 E-G4：disconnect 阻断启动失败播报

### 实现
- `ConnectionController`（`feature/dashboard/.../ConnectionController.kt`）
  - `DisconnectEvent(seq, outcome)`（:103）。
  - `disconnectEvents: SharedFlow<DisconnectEvent>`（:151–:162）：`replay=0`、
    `extraBufferCapacity=8`、`DROP_OLDEST`、`tryEmit` 不挂起、`AtomicLong` 递增 seq。
  - `disconnect(publish: Boolean = true)`（:419）→ `performDisconnect()` 后按 publish 发布事件；
    所有外部调用方（VM / 通知 / tile / widget / automation）默认 `publish=true`。
  - `restart()`（:364）：内部 `disconnect(publish=false)` 不发布；`connect()` 终局为
    `Blocked && !started` 时发布一次（:372），其余终局不发布。
- `DashboardViewModel`（`feature/dashboard/.../DashboardViewModel.kt`）
  - `init` 收集 `connection.disconnectEvents`（:660）→ `onDisconnectEvent`（:1550）：
    `event.seq <= lastDisconnectSeq` 去重；仅 `Blocked && !started` 增 `connectFailureCount`
    并按 cause 设 `DashboardNotice.KillSwitchFailed / SiteLocksBlockFailed`；`Blocked(started=true)`
    不增；`onStoppedElsewhere` 仍只读 blocking 不猜失败。
  - `connect()` 的 `Blocked(!started)` 无条件 +1（:1435，不走 `failureCount()`/`cancelledByUser`）。
  - `retry()` 的 disconnect 段 `publish=false`（:1310）；VM 自身 `disconnect(publish)` 的
    outcome 处理不再增计数（:1493–:1506），只靠事件增，防双增。
- `DashboardScreen`（`feature/dashboard/.../DashboardScreen.kt`）：播报按 `state.notice`
  映射三语文案（:290–:291、:307–:323）；`failureNotice` 时抑制普通 disconnected 播报，
  避免双播；计数与 notice 在同一 `_uiState.update` 原子更新。首页不弹警告净空不变。
- 新字符串 `dashboard_info_close` 三语（values / values-zh / values-b+zh+Hant）见 G2。

### 单测（`DashboardViewModelTest.kt`，均绿）
- `a failed block on disconnect counts once and announces the kill switch failure`（:519）
- `a successful block on disconnect does not count as a failure`（:539）
- `a failed block after the user cancelled still counts and announces`（:555）
- `disconnect events are counted once per sequence and only for failed blocks`（:591）
- `restart publishes its internal disconnect only when the block fails`（:629）

### 五条路径逐条结论
| 路径 | 结论 |
| --- | --- |
| connect `Blocked(!started)` | VM 内无条件增 1 次（不经事件，不重复） |
| VM `disconnect()` 且 blockFailed | 事件通道增 1 次并播报；VM outcome 处理不增 |
| tile / widget / 通知 / automation | 均调用 `controller.disconnect()` 默认 publish=true → 同一事件通道增/播 |
| 用户取消后无阻断失败 | 不增（Blocked(started=true) 或无 Blocked 事件） |
| GiveUp / NoTarget 等 | 原有 `failureCount()` 增计数逻辑不变 |

### 外部入口证据（代码路径）
- 通知：`app/.../notification/DisconnectReceiver.kt:48` `entry.connection().disconnect()`
  （`exported=false`，`ACTION_DISCONNECT`）。
- Tile：`app/.../tile/StarveilTileService.kt:72` `controller.disconnect()`。
- Widget：`app/.../widget/StarveilWidget.kt:164` `entry.connectionController().disconnect()`。
- Automation：`app/.../automation/AutomationRunner.kt:89` `controller.disconnect()`；
  `AutomationActivity` exported，`am start -n .../.automation.AutomationActivity -a ...STOP` 可触发，
  但本机节点为 203.0.113.x 假地址无法建立真实 VPN 会话，故真机未走到「Running → disconnect 阻断失败」分支。
- 声明：Fire TV 无系统 tile/widget 宿主，通知/tile/widget 无法在真机逐一触达；四入口都只做
  「调用同一个 `ConnectionController.disconnect()`」这一件事，其行为由上面的 controller/VM 单测覆盖。
  按任务书接受「进程死亡时缓冲事件丢失」，`seq` 保证不重复计数。

## G2 E-A2：信息层 scrim 焦点

### 实现（`feature/dashboard/.../HomeInfoSheet.kt`）
- scrim 为独立可点击层（`Role.Button` + 三语 `contentDescription`「关闭/關閉/Close」+ `traversalIndex=1f`），
  语义在 `HomeInfoSheet.kt:350–:366`；`dashboard_info_close` 在三个 values 文件。
- 初始焦点（:249–:271）：`DisposableEffect` 在窗口获得焦点后请求焦点；sheet 有可聚焦控件时
  落到 sheet 首控件（`sheetFocus` + `focusGroup()`），无可聚焦控件（骨架/未选节点）时落 scrim。
- scrim 焦点序末位：sheet 最后可聚焦控件（退出地址行 / 订阅刷新 / 最近节点末行）加
  `focusProperties { down = scrimFocus; next = scrimFocus }`（:506、:871、:960），
  D-pad DOWN / TAB 从 sheet 末控件可到 scrim。
- 焦点环（:374–:388）：画在 sheet 上方可见区（高度 = `sheetTopPx`），底边落在 sheet 顶边，
  不被 sheet 表面盖住；sheet 在 scrim 之前组合，scrim `zIndex(-1f)`。

### 真机证据（Fire TV，最终 APK）
- `g2-dpad-info-sheet-focus.mp4`：D-pad 打开信息层 → 初始焦点在 sheet 首控件「Refresh subscription」
  （焦点环）→ DOWN 到 scrim「Close」→ CENTER 关闭。
- `g2-info-sheet-sheet-focus.png`：有订阅刷新控件时初始焦点落在 Refresh（环在刷新按钮）。
- `g2-info-sheet-scrim-focus.png`：DOWN 后 scrim 聚焦，焦点环仅围住 sheet 上方可见区。
- `g2-info-sheet-initial-scrim-focus.png`：无可聚焦控件时初始焦点直接落 scrim（环）。
- `g2-semantics-tree.xml`：uiautomator 语义树含 `content-desc="Close"` 的 scrim 节点。
- 单测 `HomeInfoSheetScrimTest.kt:69`：断言 scrim `contentDescription="关闭"`、`Role.Button`、
  `TraversalIndex=1f`、点击触发 `onDismiss`（三语取中文环境）。
- 声明：Fire TV 无 TalkBack 服务，TalkBack 遍历序用 `traversalIndex` 单测 + 语义树断言；
  Robolectric Dialog 内焦点状态不可观测（`assertIsFocused` 在该环境始终 false），焦点行为由真机
  D-pad 录屏证明。触屏打开时设备处于 touch mode，平台拒绝 `requestFocus`，首次 D-pad 按键即把焦点
  落到 scrim；D-pad/遥控器打开（TV 真实路径）初始焦点按上面规则落地。

## G3 E-A5：节点选择 sheet pill 热区

- `feature/dashboard/.../NodePickerSheet.kt:455–:459`：`StarveilLatencyPill(..., hitHeight = StarveilSpacing.touchTarget)`；
  视觉胶囊高度不变，热区 48dp。
- 单测 `PickerPillHitZoneTest.kt:34`：渲染 `PickerContent`，pill 可点击、bounds 56×48dp、
  点击触发 `onRetest` 一次。
- 全仓 `StarveilLatencyPill(` 调用点判定：
  | 调用点 | 可点 | hitHeight |
  | --- | --- | --- |
  | `feature/dashboard/.../NodePickerSheet.kt:441` | 是（onRetest） | 48（本段新增） |
  | `feature/profiles/.../ProfilesScreen.kt:1994` | 是（onRetest） | 48（已有） |
  | `feature/dashboard/.../HomeInfoSheet.kt:568`（LatencyReadingPill） | 否（只读） | 不传（声明只读） |

## G4 E-G5：证据补齐

B/C 段已附证据（旧 ⋮ 形态作废声明：B 段之后的菜单形态为准，B/C 中已录的新形态继续有效）：
- 节点 rowMenu 七项：`1.0.12-b-.../b-longpress-row-menu.png/.mp4`、`b-dpad-menu-key-opens-row-menu.mp4`；
- 自建规则长按菜单/滑删撤销/锁定流程：`1.0.12-c-.../c-custom-*`、`c-sitelock-fullflow.mp4`；
- TalkBack 语义：`NodeDeleteSemanticsTest`（手动 5 个自定义动作、订阅 4 个，无删除）。
本段补遗留（最终 APK）：

1. 长按菜单全集（最终形态）
   - 手动节点：`g4-rowmenu-manual.png/.mp4`（Edit / Staged test / Pin to top / Share /
     Chain proxy / Move to group / Delete node，7 项）。
   - 订阅节点：`g4-rowmenu-subscription.png`（同样 7 项，含 Delete node —— B2 口径「菜单可删」）。
2. 订阅节点三路径
   - 菜单：保留 Delete node（见上）。
   - 滑删：`g4-sub-swipe-noop.mp4`（连续左滑两次，节点仍在，无删除/无撤销条）。
   - TalkBack 自定义删除动作：仅手动节点（`NodeDeleteSemanticsTest`；订阅节点 4 动作无删除）。
3. 删除选中节点不重连
   - `g4-delete-selected-before.png`（选中 HK-A、Disconnected）→ `g4-delete-selected-confirm.png`
     （确认框）→ `g4-delete-selected-after.png`（Home：No node / No node selected，仍 Disconnected，
     无自动重连）。订阅刷新未介入。
4. 冷启动骨架到内容：`g4-cold-start-skeleton-to-content.mp4`（force-stop 后录屏启动到内容）。
5. 弹层开/关录屏（代表面）+ 全量调用点清单 `g4-overlay-call-sites.txt`
   - `g4-overlays-nodes.mp4`：Add or import sheet、Group actions sheet、rowMenu + Chain proxy sheet、
     Share（系统分享面板，非应用内 Dialog）。
   - `g4-overlays-rules.mp4`：Rule market sheet、Site locks 二级页（空状态）。
   - `g4-overlays-dialogs.mp4`：NewSiteLockDialog（站点锁定添加对话框）、GroupNameDialog（新建分组）。
   - 截图：`g4-overlay-group-actions.png`、`g4-overlay-chain-proxy.png`、`g4-overlay-row-menu.png`、
     `g4-overlay-market.png`、`g4-overlay-sitelock-page.png`、`g4-overlay-sitelock-dialog.png`、
     `g4-overlay-groupname.png`。
   - 声明：拖拽关闭仅 `ModalBottomSheet` 类（sheet）；`Dialog/AlertDialog` 类按平台交互不可拖拽，
     豁免；`g4-overlay-call-sites.txt` 逐处列名（ModalBottomSheet 11 处、Dialog/AlertDialog 25 处）。
     本段录屏覆盖各类代表面；其余同类弹层的开/关与 B/C 既有录屏/单测一致。

## 本段变更/测试清单
- 新增：`HomeInfoSheetScrimTest.kt`、`PickerPillHitZoneTest.kt`；
  `DashboardViewModelTest.kt` 增 5 个 G1 用例；三语 `dashboard_info_close`。
- 修改：`ConnectionController.kt`、`DashboardViewModel.kt`、`DashboardScreen.kt`、
  `HomeInfoSheet.kt`、`NodePickerSheet.kt`、三语 `strings.xml`。
- 既有测试：未改断言；`checkTranslations`（10 模块 1189 串全译）、`uiTokenCheck`、
  `motionTokenCheck`、`testDebugUnitTest --rerun-tasks` 全绿（见 PR CI）。
- 真机未验项声明：Fire TV 无 TalkBack/tile/widget 宿主，相关项以单测+语义树+代码路径证据交付；
  真机桌面壁纸/图标等属 A 段，不在本段。

# 1.0.12 E 段证据 — ui-ux P1（纯黑预览 / 横屏环顶 / 大字号清仓）

基线：D 段合并后 main `976737a0`（分支 `feat/1.0.12-e` 基于 D 提交 `25c321ea`）。
验证设备：Fire TV Stick 4K Max 二代（192.168.50.118:5555，Fire OS / Android 11，en-US）。
本段真机取证用 `wm size 1080x1920; wm density 480` 模拟 360dp×640dp 竖屏手机（fontScale 1.3 / 2.0 / 1.0），
取证完已恢复显示覆盖（`wm size reset; wm density reset`）、`font_scale 1.0`、IME，卸载应用并清理 `/sdcard` 临时文件。

## 改动清单

### E1 纯黑预览标签 + 热区
- `feature/settings/.../SettingsScreen.kt`
  - `PureBlackOptionPreview`：标签脱离 44dp 框宽约束，两选项列各 `StarveilSpacing.themeOptionColumnWidth = 84dp`，标题列余 116dp
    （328 − 32 内距 − 8 − 84 − 4 − 84）；框视觉 44×40 列内居中；标签 `StarveilType.rowSub`、`maxLines = 3`、`heightIn(min = themeModeLabelHeight)`（去固定 16dp 高）。
  - 整列（框 + 标签）`selectable`，最小 `touchTarget` 48dp，`role = Role.RadioButton`、`selected` 语义 + `contentDescription`；两 radio 外层
    `Modifier.selectableGroup()`。
  - 禁用态：行标题与标签统一用 `disabled` token（清 E-A6 ink3），选中勾背景 `disabled` + 白勾保留、描边 `disabled`、`selected` 语义保留；
    调用方 `PureBlackRow` 两处 `selected` 去掉 `enabled &&` 门（改 `!checked` / `checked`），禁用只降视觉不删语义。
- `core/ui/.../theme/Spacing.kt`：新增 `themeOptionColumnWidth = 84dp`（E1）、`groupHeaderLineTrim = 2dp`、`entryRowValueMaxWidth = 118dp`、
  `logMessageColumnMin = 96dp`、`sublineShortMaxWidth = 64dp`（E3）、`statusDot = 6dp`。
- 测试：`PureBlackRowTest` 新增整列 ≥48×48 热区断言；`PureBlackRowCaptureTest` 三语（zh-rCN / en-US / zh-Hant）× 三档（1.0 / 1.3 / 2.0）截图。

### E2 横屏环顶 clamp
- `core/ui/.../components/HomeRingLayout.kt`（新增）：`HomeRingDefaults`（nameRowHeightDp 46、squeezedGapDp 16、minDiameterDp 96、stepDp 8、
  reservedBottomDp 56）、`HomeRingLayout`、`homeRingLayout(windowHeightDp, contentTopDp, contentHeightDp, nameRowHeightDp)`。
  - 正常竖屏走原公式（`diameterFor(windowHeight)`、中心 0.42、环下 32dp 间隙），`clampedTop == false && nameRowBottom <= contentHeight − 56` 时原样返回；
  - 否则间隙降到 16dp，环径按 8dp 步进（下限 Ø96），`ringTop = rawTop.coerceAtLeast(0)`，名行底按 `nodeRowTop + nameRowHeight` 校验 ≤ `contentHeight − 56`。
- `feature/dashboard/.../DashboardScreen.kt`：`HomeContent` 接入 `homeRingLayout`；名行高预算 = `maxOf(46, rowTitle.lineHeight + homeNodeLatencyGap + mono.lineHeight)`（随 fontScale）；
  名行命中盒/视觉行 `.height()` → `.heightIn(min = …)`（2.0 可长高）。
- 测试：`HomeRingLayoutTest`（5 例：竖屏逐值等于旧公式、393 横屏 gap16/环顶≥0/名行底≤内容高−56/环径 96..120、分屏 clamp、下限 96、fontScale 2.0 名行高 80）；
  `HomeRingCaptureTest`（竖屏 Ø220/中心 0.42/间隙 32/视觉 44/命中 48，横屏 393×247 断言）；`HomeZ12Test` 旧横屏断言按 E2 几何更新。

### E3 大字号固定高/宽清仓
- `core/ui/.../components/StarveilChrome.kt`：`StarveilGroupHeader` 总高 = `groupGap + max(headerRowHeight, tech 行高 − 2dp) + bottomInset`
  （1.0 = 24+14+8 = 46dp，与 1.0.11 逐 dp 一致）；action 布局高随文本行高，48dp 热区溢出不报高。
- `feature/logs/.../LogsScreen.kt`：时间/级别列由 `rememberLogColumnWidths()` 按实测（`logTimeColumn`/`logLevelColumn` 为下限）随字号加宽，骨架同步；
  消息列 `widthIn(min = logMessageColumnMin = 96dp)`；五 chip：fontScale < 1.3 等宽一行；≥1.3 改 `LazyRow` 横向滚动（内容宽、选中项 `scrollToItem` 滚入可见、
  边缘渐隐用 `Color.Transparent`），不截断 DEBUG/WARN/ERROR。
- `feature/rules/.../FlowScreen.kt`（时间列 min 64 / 结果列 min 48）、`RulesSecondaryScreens.kt`（RuleRow 序号列 min 34）、
  `feature/settings/.../DnsLogScreen.kt` / `RuleHitsScreen.kt` / `RuleTestScreen.kt` / `ConnectionsScreen.kt`、`feature/profiles/.../ProfilesScreen.kt`（StageRow 标签 96）：
  固定文本列改 `widthIn(min = …)`；`StarveilTextField` / `StarveilPillAction` / `StarveilChip` 固定高改 `heightIn(min = …)`。
- `core/ui/.../components/StarveilEntryRow.kt`：value `widthIn(max = 118dp)` + 单行省略（标题保底 120dp，值先让）；subtitle `maxLines = 2`。
- `core/ui/.../components/SegmentedSubline.kt`（重写分配）：
  - 新增 `SublineRole { PRIMARY, SHORT, TARGET }`、`SublineSegment(role, wideIsPrimary)`、`effectiveSublineRoles`（仅 `wideIsPrimary` 的 SHORT 在内在宽 > 64dp 时升为 PRIMARY）。
  - `allocateSublineWidths` 级联：全适配 → TARGET 整段下沉第二行（不删）→ PRIMARY 单独超宽时按最长 primary 优先收缩（仍超才等比兜底）→
    长次要段（SHORT 且内在宽 > 64dp）最长优先中段省略至下限 → 短段（≤64dp）整段让步（不产出无意义中段省略）；分隔符只计已渲染段。
  - 两行形态：target 整段落第二行、无分隔符、行高随之长；单段超宽走 `MiddleEllipsisText`。
  - 调用方角色：场景 trigger=SHORT / preset=PRIMARY / target=TARGET（`ScenesScreen`）；连接 app=PRIMARY / outcome=SHORT+wideIsPrimary / node=TARGET（`ConnectionsScreen`）；
    链式 group=PRIMARY / latency=SHORT / 排除原因=TARGET（`ChainProxySheet`）；规则 action=PRIMARY / hits=SHORT（`RulesSecondaryScreens`）。
- 2.0 真机复验中修正：`HubRow` 副标题 `maxLines = 4`（`HubScreen.kt`）；`RuleSetVersionRow` 在 fontScale ≥ 1.5 时状态与「Check for updates」上下堆叠
  （`RulesScreen.kt`，新增 `statusDot` token 消掉重复 6dp 字面量）。
- 测试：`SegmentedSublineTest` 9 例重写（适配 / target 下沉 / wide outcome 升 primary / 长次要收缩 / 短段整段让步 / 短段最后让步 / primary 收缩 / 0 宽 / 空）；
  `SegmentedSublineFontScaleTest`（Robolectric NATIVE，fontScale 2.0 实测 “Any Wi-Fi” > 64dp、不升级、被收缩，primary 保持，target 下沉）；
  `E3TypographyCaptureTest`（GroupHeader 1.0 总高 46dp 断言 + 三档字号截图）。
- 全仓固定高/宽扫描：`e-fixed-size-sweep.txt`（319 处逐条判定：非文本 Spacer/图标/分隔线/进度条/固定槽等豁免，文本容器改 `heightIn/widthIn(min)`；无未决项）。

## 验收逐项证据

- 纯黑三档字号三语截图：`e1-pureblack-{zh-rCN,en,zh-Hant}-{1.0,1.3,2.0}.png`（Robolectric w360dp，标签整列宽、2.0 不截断）。
- 纯黑热区单测：`PureBlackRowTest`（两选项列 bounds ≥ 48×48，role RadioButton + selected 语义）；TalkBack 播报名称+选中：语义树由 `selectable`/`contentDescription`/`selected` 提供，
  未在真机开 TalkBack 逐条复听（见声明）。
- 横屏环顶：`e2-home-landscape-393x247.png`（Robolectric 873×393 窗，内容盒 92..339：环顶不裁平、gap 16、名行底 ≤ 内容高−56、环径 96..120）；
  `e2-home-portrait-360x800.png` + `HomeRingLayoutTest` 竖屏逐值等于 1.0.11（零变化）。
- GroupHeader 1.0 总高 46dp：`E3TypographyCaptureTest` 断言 + `e3-group-header-entryrow-{1.0,1.3,2.0}.png`。
- 日志 chips：`e-10-logs.png`（1.0 五 chip 等宽一行）、`e-13-logs.png` / `e-20-logs.png`（≥1.3 横向可滚）、
  `e-20-logs-chips-scrolled.png`（滚到 ERROR）、`e-20-logs-chips-error-selected.png`（选中态）、`e-logs-chips-scroll-1.3.mp4`（1.3 滚动 + 选中录屏）。
  真机日志为空（未连内核），空态截图；列宽逻辑由代码 + 单测覆盖。
- 12 面 + 新增面 1.3 截图（Fire TV 360dp 覆盖，final APK）：`e-13-home.png`、`e-13-nodes.png`、`e-13-rules-index.png` / `e-13-rules-index-rows.png`、
  `e-13-connections.png`、`e-13-logs.png`、`e-13-scenes.png` / `e-13-scenes-data.png`、`e-13-diagnostics.png`、`e-13-settings.png`、
  `e-13-perapp.png`、`e-13-add-panel.png`、`e-13-rule-editor.png` / `e-13-rule-editor-filled.png`、`e-13-chain-sheet.png`、
  `e-13-node-picker.png`、`e-13-rules-effective.png` / `e-13-rules-custom.png` / `e-13-rules-fallback.png` / `e-13-rules-sitelocks.png`、`e-13-flow.png`、`e-13-more.png` / `e-13-more-scrolled.png`。
- 新增面 2.0 截图（Fire TV 360dp 覆盖）：`e-20-home.png`、`e-20-nodes.png`、`e-20-rules-index.png` / `e-20-rules-index-rows.png` / `e-20-rules-index-entries.png`、
  `e-20-rules-effective.png` / `e-20-rules-custom.png` / `e-20-rules-fallback.png` / `e-20-rules-sitelocks.png`、`e-20-flow.png`、
  `e-20-logs.png` / `e-20-logs-chips-scrolled.png` / `e-20-logs-chips-error-selected.png`、`e-20-connections.png`、`e-20-more.png` / `e-20-more-scrolled.png`、
  `e-20-scenes.png`、`e-20-diagnostics.png`、`e-20-settings.png`、`e-20-perapp.png`、`e-20-add-panel.png`、`e-20-node-picker.png`、
  `e-20-node-rowmenu.png`、`e-20-chain-sheet.png`、`e-20-rule-editor.png` / `e-20-rule-editor-filled.png`。
- 固定高/宽判定清单：`e-fixed-size-sweep.txt`（319 条，含逐处豁免理由，0 未决）。
- 检查与测试：`checkTranslations`（10 模块 1188 串全译）、`uiTokenCheck`、`motionTokenCheck`、全模块 `testDebugUnitTest` 全绿（EXIT=0）；
  `:app:assembleDebug` 成功。

## 声明（偏离 / 豁免 / 未真机项）

- E1 标签改用 `StarveilType.rowSub`（按任务书删 tech 字距长句），`maxLines = 3`、`heightIn(min = 16dp)`；禁用态视觉用 `disabled` token 但 `selected` 语义保留。
- E2 名行高按实际排版（`rowTitle.lineHeight + gap + mono.lineHeight`）与 46dp 取大，2.0 时自然长高；竖屏路径零改动。
- E3 纯黑以外「标题/value/pill 省略」按任务书豁免：节点行 pill 2.0 可省略（读屏全文）、EntryRow value 上限 118dp 省略、
  连接行在 1.3 下短 outcome（≤64dp）整段让步（只显 app + 第二行 target）、2.0 下 outcome 升 primary 后 app 收缩保 outcome 完整；
  场景摘要 2.0 下 trigger 作为长次要段被收缩、preset 单段超宽中段省略；链式说明行 `MiddleEllipsisText` 2.0 中段省略（均非裁切/重叠）。
- 日志 chips ≥1.3 的选中滚入用 `scrollToItem`（`motionTokenCheck` 禁止无 spec 的 `animateScrollToItem`，改用即时滚动，无动画）。
- 真机日志为空态（未连接内核），日志行布局未在真机有数据态下截图；列宽随字号由 `rememberLogColumnWidths` 实现，单测/静态审阅覆盖。
- 360dp 验收通过 Fire TV 显示覆盖模拟 + Robolectric w360dp 完成，未在真实 360dp 手机上装机；TalkBack 未在真机逐条复听（语义由 Compose 单测/语义树保证）；
  RTL 本段未重跑（布局方向无新增；C/D 段已覆盖 RTL）。
- 新增字符串：本段无新增三语 key；既有 key 全译校验通过。
- 既有测试更新：`HomeZ12Test` 横屏断言按 E2 更新；`PureBlackRowTest` 增热区用例；`SegmentedSublineTest` 重写 9 例；
  新增 `HomeRingLayoutTest`、`HomeRingCaptureTest`、`SegmentedSublineFontScaleTest`、`E3TypographyCaptureTest`、`PureBlackRowCaptureTest`。

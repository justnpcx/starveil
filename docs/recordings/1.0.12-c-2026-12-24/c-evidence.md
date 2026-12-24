# 1.0.12 C 段证据 — 规则页一把尺（索引 + 二级页）

基线：main `8bc7754d`（B 段合并后）。分支：`feat/1.0.12-c`。
真机：Fire TV Stick 4K Max 二代（192.168.50.118:5555，Fire OS / Android 11，1920×1080 @ 320dpi，zh-CN），
安装 C 段 `app-armeabi-v7a-debug.apk`；取证完已恢复 IME、卸载应用、清理 `/sdcard` 临时文件。

## 改动清单

- `feature/rules/.../RulesScreen.kt`：规则索引页重写。保留模式卡 + 规则集卡（开关/单选当场生效、无 `›`、无数字副行），
  其下统一索引卡六行（`StarveilEntryRow`，60dp 行高、值右列 `ink2`、chevron 18）：
  规则市场（`subscribedPacks.size`）/ 分应用路由（`breakdown.perAppApps.size`）/ 已配置规则（`breakdown.totalCount`）/
  自建规则（`rules.size`，含禁用）/ 站点锁定（`siteLocks.size`）/ 最近流向（`recentFlow.size`，≤100）。
  删除全部标题下副行复述与内嵌块（MoreCard 展开 / FlowSection / 规则列表 / FallbackRow / SiteLocksCard）；
  索引页无行图标、无添加入口（组头 actionLabel 删除）。读屏 `contentDescription = "标题，值，打开"`（三语 key `rules_index_a11y`）。
- `feature/rules/.../RulesSecondaryScreens.kt`（新增）：四个二级页 + 站点锁定对话框：
  - `RulesEffectiveScreen`（`rules/effective`）：五类分组（预设 / 规则包 / 站点锁定 / 自建 / 分应用），空分类整组隐藏；
    明细行 `rowSub`（无 tech 11sp 长句）；禁用自建与失败包灰字 `disabled` + ` · 未计入`；与索引共用 `EffectiveBreakdown`。
  - `RulesCustomScreen`（`rules/custom`）：顶栏 `＋` 走 `LocalTopBarActions`（离开注销）；`SwipeDeleteRow` 滑删 + 撤销快照 +
    删后焦点落邻行/空态 + 新建高亮；行身点编辑、开关启停、长按 / `Key.Menu` 出菜单（编辑/查看全名/置顶/置底/删除）；
    TalkBack 自定义动作逐项等价；兜底行 `FallbackRow` 固定列表末尾（无 `#N`、不可删、不可滑删、右列值 + `›`），
    空状态时位于空状态块下方固定末尾。行内 ⋮ 已删。
  - `RulesSiteLocksScreen`（`rules/site-locks`）：顶栏 `＋` + 空状态主按钮；行身点编辑、长按菜单（编辑/删除）、
    TalkBack 删除自定义动作；`clearAndSetSemantics` 合并语义与长按共存；`NewSiteLockDialog` 复用（表单短，留在对话框，
    声明为例外）；锁定行 `NodeChoiceList` 传入 `trailingWidth = nodeCheckSlotWidth (20dp)`。
  - `RulesFallbackScreen`（`rules/fallback`）：只读展示当前兜底值 + 说明 + 去模式卡修改指引；不新造持久化语义。
  - `RuleRow`：删除行内 ⋮；`MiddleEllipsisText` 主行 + `SegmentedSubline`（动作 primary / 次数 short）；序号列保留；
    `StarveilMoreMenu` 锚定行右上 48dp 盒；`Key.Menu` 出菜单；`clearAndSetSemantics` 前合并语义保留开关。
- `feature/rules/.../FlowScreen.kt`：搜索保留；顶部四格等宽筛选 chips（全部/直连/代理/拦截，`weight(1f)`、gap xs、
  36dp 胶囊 / 48dp 热区、未选 `ink2`、选中 `accentStrong` 实填白字、`rememberSaveable` 保存筛选态）；筛选 + 搜索叠加；
  空态区分无记录 / 无匹配（无匹配给「清除搜索与筛选」同时清两者）；页脚常显「只显示最近 100 条」（`FLOW_VISIBLE_LIMIT = 100`，
  `RING_SIZE` 未改）；新增 `flowEmpty()` 供单测。搜索 query 非 saveable 维持现状（声明）。
- `core/ui/.../StarveilEntryRow.kt`：新增可选 `contentDescription` 参数（非空时 `clearAndSetSemantics` 读全句，保留
  Role.Button + onClick），其余布局/高度/值/chevron 不变。
- `app/.../StarveilNavHost.kt`：`rules_tab` 嵌套图内新增 `rules/effective`、`rules/custom`、`rules/site-locks`、`rules/fallback`
  四个 route + 既有 `FLOW_ROUTE` 移入同一图；五个页面与索引共享 `rules_tab` back-stack entry 的 `hiltViewModel(owner)`
  （`RulesViewModel` / `SiteLockViewModel` 同一实例，返回索引数字即时同步）。
- `app/.../StarveilShell.kt`：`titleFor` 登记四新 route 标题（三语 key `nav_rules_*`）。
- 三语字符串：`app` 新增 `nav_rules_effective/custom/site_locks/fallback`；`feature/rules` 新增 `rules_index_a11y`、
  `rules_fallback_hint`、`rules_flow_filter_all`、`rules_flow_clear_filters`、`rules_flow_limit_footer`、`site_lock_empty_title`，
  修改 `rules_flow_no_match_body`；三语均非空且非英文复制（`checkTranslations` 通过）。
- `tools/ui-ratchet-baseline.properties`：删除 `RulesScreen.kt` 的 alpha 过期项（已清零）。
- 测试：`feature/rules/build.gradle.kts` 增加 Robolectric / Compose UI 测试依赖 + `includeAndroidResources`；
  `RulesViewModelTest` 新增「索引右列与已配置页同源对账」；`FlowFilterTest` 新增筛选+搜索叠加、空态区分与清除后恢复；
  新增 `RulesScreensCaptureTest`（五二级页 RTL 截图 + 流向页有数据/筛选/搜索/无匹配/清除行为断言与截图）；
  `RulesViewModelTest` 测试 fakes 改为 internal 供复用（无断言变更）。

## 验收逐项证据

### C1 索引六入口
- `c-index-empty.png`：索引初始（已配置 4 / 其余 0），六行数字全右列、无副行。
- `c-index-with-rules.png`：有 4 条自建规则 + 1 条禁用时索引（已配置 7 / 自建 4）。
- `c-index-six-rows.png`：滚动到底部六行完整可见（含「最近流向」）。
- `c-index-lock-sync.png`：新增 1 条站点锁定后返回索引 → 已配置 8 / 站点锁定 1。
- `c-index-sync-after-delete.png`：删除规则后返回索引 → 已配置 5 / 自建 1（与 `c-index-with-rules.png` 对比即时同步）。
- `c-rule-market-sheet.png`：索引「规则市场」打开弹层，开关行只有 动作字 + 开关，无 `›`。

### C2 二级页
- 进出录屏：`c-secondary-pages-tour.mp4`（索引 → 已配置规则 → 返回 → 自建规则 → 其余流量 → 返回 → 返回 → 站点锁定 → 返回）。
- 已配置规则页：`c-effective.png`（空分类整组隐藏：仅 PRESET RULES / YOUR RULES 两组，无规则包/站点锁定/分应用空标题；
  禁用规则灰字 `· Not counted`）；`c-effective.png` 与 `c-index-with-rules.png` 数字对账由单测
  `RulesViewModelTest.index right column and effective page read the same breakdown` 钉死。
- 自建规则页：
  - 空态：`c-custom-empty.png`（空状态主按钮 New rule + 次按钮 Rule market；兜底行在下方固定末尾）。
  - 有数据：`c-custom-list.png`（4 条规则，行内无 ⋮；开关启停后索引计数变化见上）。
  - 长按菜单：`c-custom-longpress-menu.png`（Edit / View full name / Move to top / Move to bottom / Delete）。
  - D-pad Menu 键：`c-custom-dpad-menu.png`（焦点在行卡时按 Menu 键出同一菜单）。
  - 滑删 + 撤销：`c-custom-swipe-delete-undo.mp4`（滑删 → Snackbar「deleted / Undo」→ 撤销恢复 → 再滑删）；
    `c-custom-deleted-focus.png` 为滑删后画面（触屏路径；见下方声明）。
  - 删后焦点：`c-custom-empty-focus.png`（D-pad 路径：Menu 键 → 删除 → 确认对话框 → 删掉最后一条后焦点落在空态卡片，
    无焦点丢失；焦点环可见）；`c-custom-focus-after-menu-delete.png` 为删除后索引/列表画面。
  - 其余流量：`c-fallback.png`（只读页：标题 + 当前值 Proxy + 说明 + 去模式卡修改指引）。
- 站点锁定页：
  - 空态：`c-sitelocks-empty.png`（主按钮 Add lock；顶栏 ＋ 同步存在）。
  - 添加/编辑/删除全流程录屏：`c-sitelock-fullflow.mp4`（空态 Add lock → 预设 Claude 填充 → 选节点 → 保存 → 行点开编辑 →
    改节点 → 保存 → 长按菜单 → 删除 → 回到空态）；过程截图 `c-sitelock-dialog.png`、`c-sitelock-dialog-filled.png`、
    `c-sitelocks-list.png`、`c-sitelocks-edited.png`、`c-sitelock-menu.png`、`c-sitelocks-deleted.png`。
- 最近流向页：
  - 空态：`c-flow-empty.png`（搜索框 + 四筛选 chips + 无记录空态 + 页脚「Showing the latest 100 only」）。
  - 筛选 chips：`c-flow-filter-chips.mp4`（依次点 Proxy/Block/Direct/All，选中态切换）；
    `c-flow-filter-proxy.png`（Proxy 选中态）。
  - 有数据行 + 无匹配态（Robolectric，见声明）：`c-flow-records.png`（三条记录 + 页脚）、
    `c-flow-no-match.png`（搜索 `direct` + 筛选 `代理` → 「没有匹配的连接」+「清除搜索与筛选」+ 页脚仍显）。
  - 筛选 + 搜索叠加 / 清除同时清两者 / 无匹配与无记录区分：`RulesScreensCaptureTest` 断言通过；
    `FlowFilterTest` 覆盖 `filterFlow` 与 `flowEmpty`。
- 分应用跨图跳转：`c-perapp-crossgraph.mp4`（索引 → 分应用路由 → 返回索引），`c-perapp-page.png`。
- 返回与状态：同一 `RulesViewModel` 实例（`rules_tab` back-stack entry），索引右列即时同步由
  `c-index-lock-sync.png`、`c-index-sync-after-delete.png` 与单测证明。

### RTL 新二级页
- Robolectric `RulesScreensCaptureTest.five secondary pages render in RTL`（`LocalLayoutDirection.Rtl`）：
  `rtl-effective-rules.png`、`rtl-custom-rules.png`、`rtl-site-locks.png`、`rtl-fallback.png`、`rtl-flow.png`。
  （Fire OS 忽略 `debug.force_rtl`，故 RTL 用 Robolectric 渲染取证。）

## 声明 / 豁免

1. **流向页有数据态与无匹配态用 Robolectric 截图**：Fire TV 测试环境只有不可达的合成节点，无法产生内核流向记录；
   真实设备只取证到空态、chips 选择与页脚。有数据行、无匹配态、清除动作由 `RulesScreensCaptureTest` 在
   `zh-rCN-w360dp-h800dp-xxhdpi` 下渲染并断言，`FlowFilterTest` 覆盖纯逻辑。
2. **滑删后焦点**：触屏滑删后 Android TV 进入 touch mode，焦点环不绘制；D-pad 路径（`c-custom-empty-focus.png`）
   证明删除后焦点落到空态卡片（`focusRequester(emptyFocus)`）；删邻行逻辑与 1.0.11 一致（同一 `pendingFocus` 实现）。
3. **TalkBack 自定义动作**：自建规则行提供 编辑 / 查看全名 / 置顶 / 置底 / 删除；站点锁定行提供 删除 + 合并后的编辑点击。
   Fire TV 未安装 TalkBack 语音服务，未做 TalkBack 语音录屏；实现与语义由代码审查 + `StarveilEntryRow`
   `clearAndSetSemantics` + Compose 语义树测试覆盖（`RulesScreensCaptureTest` 使用 contentDescription 命中站点锁定行）。
4. **搜索 query 非 saveable**：维持 1.0.11 现状（`remember`），声明不改为 `rememberSaveable`。
5. **按应用筛选不做**：`FlowRecord` 无应用字段，内核数据不支持，按任务书声明否决；导出不做。
6. **站点锁定添加/编辑留在对话框**：表单短，按任务书声明为「编辑进子页」律的例外；列表在二级页。
7. **`ruleFullTitle` 显示仍为 `类型: 值`**：C 段保持既有标题/全名/删除确认/读屏文本，记法串展示与剥离规则按任务书在 D 段实施。
8. **Fire TV 取证操作**：文本输入期间临时 `ime disable com.amazon.tv.ime/.FireTVIME`，取证后已 `ime enable`；
   应用已卸载，`/sdcard/ui.xml`、截图/录屏临时文件已删；`/data/local/tmp` 仅剩 `shellWrapper.sh` 与 `dalvik-cache/`。

## 本地检查

- `checkTranslations`、`uiTokenCheck`、`motionTokenCheck`：通过。
- `:feature:rules:testDebugUnitTest`、`:app:testDebugUnitTest`、`:core:ui:testDebugUnitTest`：通过。
- 既有测试无需修改断言（本段无既有规则页 UI 测试 / 金图）；新增测试如上。
- 三语新 key：`nav_rules_effective/custom/site_locks/fallback`、`rules_index_a11y`、`rules_fallback_hint`、
  `rules_flow_filter_all`、`rules_flow_clear_filters`、`rules_flow_limit_footer`、`site_lock_empty_title`，
  及修改 `rules_flow_no_match_body`（均三语非空、非英文复制）。

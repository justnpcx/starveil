# 1.0.14 D 段证据（D1 间距标尺 token / D2 组计数带单位）

日期：2026-12-25。基线：origin/main `12eaecc7`（C 段 PR #175 合并后）。分支：`feat/1.0.14-d`。

## D1 间距标尺

### token（`core/ui/.../theme/Spacing.kt`）

| token | 值 | 说明 |
|---|---|---|
| `titleToContent` | 20dp | 标题槽底 → 首元素顶（全 App 二三级页 + Hub） |
| `groupLabelToCard` | 8dp（`sm`） | 组名底 → 卡顶（替换旧 `groupTitleToCard`） |
| `groupGap` | 24dp（`xl`） | 无脚注的上一卡/组 → 下一组名 |
| `controlStack` | 12dp（`md`） | 控件栈内相邻控件：搜索 → chip → 首组名 |
| `cardGap` | 12dp（`md`） | 相邻流量卡（不变） |
| `groupNameMinWidth` | 96dp | D2：组名最小宽 |

`LayoutTokensTest` 断言上述值（含 `controlStack <= groupGap`、`groupLabelToCard <= titleToContent`）。

### 结构律（容器拥有间距）

- `StarveilGroupHeader` 删除 `bottomInset` 参数与自带 `groupGap`/`bottomInset` 外边距；行高 = `max(headerRowHeight 14dp, tech lineHeight 16sp×fontScale − groupHeaderLineTrim 2dp)`（1.0 14dp、1.3 18.8dp、2.0 30dp）。间距全部归页面容器（`Spacer` / `Arrangement.spacedBy` / `contentPadding`）。
- 豁免（仅两类，声明）：首页 Z12.1 环布局（`DashboardScreen` 不动）；弹层内边距（`RuleMarketDialog` / `ServerDialog` / `AddSheet` / `DiagnosticPreviewDialog` 等 Sheet/Dialog 内部 padding 不动）。

### 逐面清单（面名 / 改前总量 / 改后总量）

“改前总量”按旧代码 `StarveilGroupHeader` 自带 `top=groupGap(16) + rowHeight(14) + bottom=8 = 46dp` 与页面自身 padding 相加；“改后总量”为实际断言值。

| 面 | 断点 | 改前 | 改后 |
|---|---|---|---|
| **Hub**（`HubScreen`） | 标题槽→tools 组名顶 | 0（组头自带 top 16 在 46dp 块内，字形顶 16） | 20 |
| | tools 组名底→tools 卡顶 | 8（在 46dp 块内） | 8 |
| | tools 卡底→app 组名顶 | 组头 46dp 块 = 24 卡底到块底(8)+16 | 24 |
| | app 组名底→app 卡顶 | 8 | 8 |
| **规则**（`RulesScreen`） | 标题槽→mode 组名顶 | 0（块内 16） | 20 |
| | mode 组名底→mode 卡顶 | 8 | 8 |
| | mode 卡底→mode 脚注顶 | 8（脚注自带 top=sm） | 8 |
| | mode 脚注底→rulesets 组名顶 | 旧：脚注底 + 0 + 组头块 top 16 = 16 | 16（`Spacer(lg)`） |
| | rulesets 组名底→rulesets 卡顶 | 8 | 8 |
| | rulesets 卡底→脚注顶 | 8 | 8 |
| | rulesets 脚注底→more 组名顶 | 16 | 16（`Spacer(lg)`） |
| | more 组名底→index 卡顶 | 8 | 8 |
| **设置**（`SettingsScreen`） | 标题槽→搜索框顶 | 0 | 20 |
| | 搜索框底→appearance 组名顶 | 搜索 bottom 8 + 组头块 top 16 = 24 | 12（`controlStack`） |
| | appearance 组名底→卡顶 | 8 | 8 |
| | appearance 卡底→general 组名顶 | 组头块 8+16=24 | 24 |
| | general 组名底→卡顶 | 8 | 8 |
| | general 卡底→connection 组名顶 | 24 | 24 |
| | connection 组名底→卡顶 | 8 | 8 |
| | connection 卡底→脚注顶 | 8 | 8 |
| | connection 脚注底→reconnect 组名顶 | 脚注底 + 组头块 top 16 = 16 | 16 |
| | reconnect 组名底→卡顶 | 8 | 8 |
| | reconnect 卡底→脚注顶 | 8 | 8 |
| | 其余各组（dns/routing/backup/advanced/crash/privacy） | 前组有脚注→16；无脚注→24；脚注前 8 | 同律（`groupTopGap` + `groupLabelToCard` + `Spacer(sm)`） |
| **节点**（`ProfilesScreen`） | 标题槽→搜索框顶 | 10（2dp 进度槽 + sm 8） | 20（`titleToContent - topProgressHeight` + 2） |
| | 搜索框底→tabs 顶 | 8 + 4（FlowRow 行内） | 12 |
| | tabs 底→auto 卡顶 | 8（或 active 时 8+8） | 12（active caption 时 caption 与卡间 12） |
| | auto 卡底→首组名顶 | 组头块 8+16=24 或列表 spacedBy 8 + 组头块 | 12（`controlStack`） |
| | 组名底→首卡顶 | 8（块内）+ 列表 spacedBy 8 = 16 | 8 |
| | 卡底→下一卡顶 | 8（`nodeCardGap`） | 8 |
| | 卡底→下一组名顶 | 组头块 8+16 + spacedBy 8 = 32 | 24（`groupGap`） |
| **日志**（`LogsScreen`） | 标题槽→搜索框顶 | 2（进度槽） | 20 |
| | 搜索框底→chips 顶 | 0（chips 行自带 vertical=sm 4） | 12 |
| | chips 底→列表首条文本顶 | 4（行 padding）+ 8（list top） | 16（`controlStack` 12 + `LogRow` 4） |
| **编辑器**（`ProfileEditorScreen`） | 标题槽（≥1.5 固定 Cancel 行）→表单顶 | 0 | 20（大字分支 Cancel 行下 `titleToContent`；表单 padding top = 1.5+ 时 `controlStack` 12） |
| **关于**（`AboutScreen`） | 标题槽→品牌标记顶 | 16（`xl`） | 20 |
| **欢迎**（`WelcomeScreen`） | 标题槽→首元素顶 | 0（无 top padding） | 20 |
| **规则-生效**（`RulesEffectiveScreen`） | 标题槽→首组名顶；组间 | 0；0 | 20；24（`groupGap`）；组名→卡 8 |
| **规则-自建**（`RulesCustomScreen`） | 标题槽→首元素顶 | 0 | 20 |
| **规则-站点锁定**（`RulesSiteLocksScreen`） | 标题槽→首元素顶 | 0 | 20 |
| **规则-其余流量**（`RulesFallbackScreen`，F1 将删除） | 标题槽→卡顶 | 16（`Spacer(lg)`） | 20 |
| **场景**（`ScenesScreen`） | 标题槽→首元素顶；权限卡→组名；组名→卡 | 0；16；8 | 20；24（`groupGap`）；8 |
| **流向**（`FlowScreen`） | 标题槽→搜索顶；搜索→chip；chip→列表 | 8；8；8 | 20；12；12 |
| **规则编辑器**（`RuleEditorScreen`） | 标题槽→首元素；SectionLabel 上间距 | 0（unavailable 上 md）；SectionLabel top md 12 | 20；SectionLabel 仅 bottom 8（组内段距由内容承担） |
| **分应用**（`PerAppScreen`） | 标题槽→说明顶；说明→搜索；搜索→首组；configured 卡→all 组；组名→卡 | 8；8；0（组名自带 top 16）；16；8 | 20；12；12（首组无组头时）；24（`groupGap`）；8 |
| **规则测试/诊断**（`RuleTestScreen`） | 标题槽→首组；组名→卡；卡→脚注；脚注→下一组；卡→下一组；DNS 组前 | 0；8；8；16；24；16 | 20；8；8；16（`lg`）；24（`groupGap`）；24 |
| **命中**（`RuleHitsScreen`） | 标题槽→首元素；组名→卡；卡→windowStart | 0；8；8 | 20；8；8（`Spacer(sm)`） |
| **连接**（`ConnectionsScreen`） | 标题槽→分段控件；分段→列表 | 0（扣除进度槽）；0 | 20；12（`controlStack`） |
| **DNS 日志**（`DnsLogScreen`） | 标题槽→首元素 | 12（`md`） | 20（E 段将整体重写） |
| **语言**（`LanguageScreen`） | 标题槽→首元素 | 8（`sm`） | 20 |
| **保活**（`KeepAliveScreen`） | 标题槽→首元素 | 16（`lg`） | 20 |
| **隐私**（`PrivacyScreen`） | 标题槽→首元素 | 0 | 20 |
| **节点组头（`StarveilGroupHeader` 本体）** | 块高 | 46dp（24+14+8） | 14dp（1.0）/18.8dp（1.3）/30dp（2.0） |

> 说明：`RuleTestScreen` 中 `diagnostics_card_dns` 等子组位于同一滚动 Column，间距同样按“卡→脚注 8 / 脚注→下一组 16 / 无脚注卡→组 24”统一。`DnsLogScreen` 在 D 段只改顶部 20，页面本体由 E 段重写（见 E 证据）。

### 验收断言（D1 测试）

| 测试类 | 面 | 断言 |
|---|---|---|
| `D1HubSpacingTest`（`:app`） | Hub | scale 1.0/1.3/2.0：标题槽底→tools 组名顶 = 20±1；组名底→卡顶 = 8±1；卡底→app 组名顶 = 24±1；app 组名底→卡顶 = 8±1。截图 `d1-hub-{1.0,1.3,2.0}-en-light.png` |
| `D1RulesSpacingTest`（`:feature:rules`） | 规则 | 1.0/1.3/2.0：20 / 8 / 8 / 16 / 8 / 8 / 16 / 8（mode→rulesets→more 三组全链）；2.0 mode 卡高 > 1.0。截图 `d1-rules-{1.0,1.3,2.0}-en-light.png` |
| `D1SettingsSpacingTest`（`:feature:settings`） | 设置 | 1.0/2.0：20 / 12 / 8 / 24 / 8 / 24 / 8 / 8 / 16 / 8 / 8。截图 `d1-settings-{1.0,2.0}-en-light.png` |
| `D1LogsSpacingTest`（`:feature:logs`） | 日志 | 1.0：20 / 12 / 0 / 16（chips→首条日志文本）。截图 `d1-logs-1.0-en-light.png` |
| `D2GroupCountTest`（`:feature:profiles`，含 D1 节点页断言） | 节点 | 1.0：20 / 12 / 12 / 12 / 8 / 8 / 8 / 24 / 8（标题→搜索→tabs→auto→组0→卡→卡→组1→卡）。截图 `d2-nodes-1.0-*.png` |

- **1.3 / 2.0 不放大**：间距 token 均为固定 dp（无 sp 参与）；1.3/2.0 断言值与 1.0 相同（±1）；内容仅随字号长高不裁（Rules 2.0 mode 卡高 > 1.0；`E3TypographyCaptureTest` 组头行高 1.0 14±0.5、1.3 18.8±0.8、2.0 >14）。
- **切页无跳位**：顶栏固定 `topBarHeight`，页面容器统一 `top=titleToContent`（或 `titleToContent - topProgressHeight`），页面切换时首元素基线一致。
- 豁免声明：首页 Z12.1 环布局未动；弹层内边距（Dialog/Sheet 内部）未动；`DnsLogScreen` 仅顶距 20（E 重写）。

## D2 组计数带单位

### 规格落地

- 组头格式：`<组名> · N 个节点`（en `N nodes` / `1 node`；zh `N 个节点`；zh-Hant `N 個節點`）。
  - 组名 `MiddleEllipsisText(fillWidth = false)` 贴名、`maxLines = 1` 中段省略保尾；组名最小宽 96dp（实测组名自然宽 ≥96dp 时启用 `widthIn(min = groupNameMinWidth)`，短名不撑开空白）。
  - 计数 `Text` `softWrap = false, overflow = Clip`，不省略；位于组名右侧，间隔 `xs` + `·`。
  - 组名 `maxLines = 1`；组头行高 = `StarveilType.rowTitle.lineHeight`（1.0 20dp），`⋮` 用 `SmallAction`（48dp 触控）以 `Modifier.layout` 只报告行高并垂直居中，故组名底→卡顶 = 8dp 不变。
- 组头右端：仅订阅组（`onMenu != null`）有 `⋮`（`SmallAction`，内容描述“分组操作/Group actions/分組操作”）；不分组无 `⋮`（`onMenu = null`）。两 header 右缘同列（`fillMaxWidth`，⋮ 贴 `end`）。
- 节点 chip 计数带单位：`全部 3 个` / `<域名> 2 个`（en `3 nodes`/`1 node`；zh-Hant `3 個`）。
- 读屏：组头合并语义 `contentDescription = "<组名>，N 个节点"`（en `"Sub, 2 nodes"`；zh-Hant `"订阅组，2 個節點"`）。
- 模式标签（手动选择等）保留在计数之后。
- `ProfilesScreen` 固定头部：搜索 → 12 → tabs → 12 →（active 组 caption + 12）→ auto 卡 → 12；列表项间距按 `previousEntry`：首项 none、Header 前 24（`groupGap`）、Header 后 8（`groupLabelToCard`）、卡间 8（`nodeCardGap`）。
- `ActiveGroupCaption` 委托 `ProfileGroupHeader`（`onMenu` 仅 activeGroup 非空时提供）；`GroupSectionHeader` 同理（不分组 `group == null` 无 ⋮）。

### 改串清单（三语）

新增（`feature/profiles/src/main/res/values*/strings.xml`）：

| key | en | zh | zh-Hant |
|---|---|---|---|
| `profiles_group_node_count` | `%1$d nodes` | `%1$d 个节点` | `%1$d 個節點` |
| `profiles_group_node_count_one` | `%1$d node` | `%1$d 个节点` | `%1$d 個節點` |
| `profiles_group_a11y` | `%1$s, %2$s` | `%1$s，%2$s` | `%1$s，%2$s` |
| `profiles_tab_count` | `%1$d nodes` | `%1$d 个` | `%1$d 個` |
| `profiles_tab_count_one` | `%1$d node` | `%1$d 个` | `%1$d 個` |

`checkTranslations`：10 modules, 1192 strings, all translated。

### 验收与截图

- `D2GroupCountTest`（4 tests）：zh 1.0（`d2-nodes-1.0-zh-light.png`）：两组头计数贴名（`count.left - name.right <= 32`）、`"2 个节点"`/`"1 个节点"`、TalkBack `onNodeWithContentDescription("订阅组，2 个节点")` / `"不分组，1 个节点"`、`分组操作` 仅 1 个且右缘 ≤ header.right+1、两 header 右缘同列、chip `"3 个"`/`"2 个"`；en（`d2-nodes-1.0-en-light.png`）：`"2 nodes"`/`"1 node"`、a11y `"Sub, 2 nodes"`/`"No group, 1 node"`、chip `"3 nodes"`/`"2 nodes"`；zh-Hant（`d2-nodes-1.0-zh-hant-light.png`）：`"2 個節點"`/`"1 個節點"`、a11y、chip；长组名 fixture（`d2-nodes-long-name-1.0-zh-light.png`）：组名宽 ≥96−1dp、计数单行未省略（`lineCount==1 && getLineEnd(0)==len && !isLineEllipsized(0)`）、计数全文可见且右缘不越 header、a11y 含全名。
- 既有测试更新声明：
  - `E3TypographyCaptureTest`：测试改名 `group header row is a 14dp title slot at 1_0 and grows with the caption`；输出目录改 `docs/recordings/1.0.14-d-20261225/`（不再重写 1.0.12-e 历史目录）；补 `assertTrue` import。
  - `LayoutTokensTest`：断言 `groupLabelToCard=8`、`titleToContent=20`、`controlStack=12`、`groupNameMinWidth=96`。
  - `ProfilesViewModelTest` / `EntryRowConsumersSettingsTest`：测试 fakes 可见性改 `internal` 以便新测试复用（行为零变化）。
  - `NodeCard` 修复：传入的 `modifier` 之前被丢弃，现 `StarveilNodeRow(modifier = modifier.onPreviewKeyEvent…nodeRowActions…)`（使 `node-card-*` testTag 生效；布局无变化）。
- 金图重录与 diff 审查：
  - `docs/ui-baselines/design-system-{day,night,night-black}.png`：diff 区域仅 y=167–454（`StarveilGroupHeader` 由 46dp 块变为 14dp 行致下方内容上移 32dp）；新旧图逐张目视确认，无其他像素变化。
  - `docs/ui-baselines/q-round/editor/editor-{vless-add,vmess,trojan,shadowsocks,hysteria2,tuic,wireguard-edit}.png`：7 张高度均 +12px（+4dp，来自表单 padding top 20 与旧间距差）；目视 vless 全图正常。
  - 历史目录（1.0.12-c/e、1.0.13-a/b/c/d、1.0.14-a/b/c）与 untracked 截图已恢复/删除，不入本段。

## 测试命令与结果

均以 `GOMAXPROCS=2 ./gradlew --no-daemon --no-parallel -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=768m"` 运行：

- `:core:ui:testDebugUnitTest`：151 tests，重录基线后 `DesignSystemGoldenTest` / `E3TypographyCaptureTest` 单跑通过。
- `:feature:profiles:testDebugUnitTest`：BUILD SUCCESSFUL（含 `D2GroupCountTest` 4 tests）。
- `:feature:rules:testDebugUnitTest`：BUILD SUCCESSFUL（含 `D1RulesSpacingTest` 1 test）。
- `:feature:settings:testDebugUnitTest`：BUILD SUCCESSFUL（含 `D1SettingsSpacingTest` 1 test）。
- `:feature:logs:testDebugUnitTest` + `:feature:editor:testDebugUnitTest`：BUILD SUCCESSFUL（含 `D1LogsSpacingTest` 1 test；editor 基线重录后全绿）。
- `:feature:dashboard:testDebugUnitTest`：BUILD SUCCESSFUL。
- `:app:testDebugUnitTest`：BUILD SUCCESSFUL（含 `D1HubSpacingTest` 1 test）。
- `uiTokenCheck`：14 files with existing dp debt, all within baseline; no literal colours。
- `motionTokenCheck`：47 files, all animations use Motion。
- `checkTranslations`：10 modules, 1192 strings, all translated。

## 截图 manifest（`docs/recordings/1.0.14-d-20261225/`）

- `d1-hub-{1.0,1.3,2.0}-en-light.png`
- `d1-rules-{1.0,1.3,2.0}-en-light.png`
- `d1-settings-{1.0,2.0}-en-light.png`
- `d1-logs-1.0-en-light.png`
- `d2-nodes-1.0-{zh,en,zh-hant}-light.png`
- `d2-nodes-long-name-1.0-zh-light.png`
- `e3-group-header-entryrow-{1.0,1.3,2.0}.png`

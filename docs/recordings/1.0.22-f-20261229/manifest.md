# z71 合并整改 F 段证据（1.0.22-f）

- 基线：`2e1111a33f881b4bf7fd1595d9ace8863797f7b7`（PR #209 合并后的 main）
- 分支：`feat/1.0.22-f`
- 证据目录：`docs/recordings/1.0.22-f-20261229/`
- 范围：F1 主机空态单一主动作、F2 SSH `>_` 图标与全 App 描边、F3 全 App 唯一 `StarveilEmptyState`、F4 SSH 组头统一 A2 组件。
- 所有验收项均为二值（过/不过）；行为项由 Robolectric Compose 交互/量测测试覆盖，截图为辅助证据。

## 1. 验收项映射

| 验收项 | 结论 | 行为/量测断言（测试名） | 证据截图 |
| --- | --- | --- | --- |
| F1-1 主机空态单一主动作「添加第一台主机」，删下方整块重复区 | 过 | `HostEmptyStateFTest > empty hosts show one centered card and one first-host CTA`：`ssh-add-first-host` 存在且唯一；`ssh-add-host`/`ssh-new-group`/`ssh-hosts-search`/`ssh-keyvault-entry-card`/`ssh-hosts-footnote` 均为 0；点击回调 `onOpenEdit(null)` | `hosts-empty-1.0-zh-Hans-ltr-light.png`、`hosts-empty-1.0-en-ltr-light.png` |
| F1-2 空态=居中卡（20dp）+图标+主文+副文+唯一 CTA；卡左右 16dp、卡顶距顶栏下 96dp；CTA 52dp 主题色实填白字居中 | 过 | 同上：`starveil-empty-state` 左 16/右 344（±1dp），距 `title-slot` 下沿 96dp（±1dp）；像素校验卡圆角处为页面底、卡内白色；CTA 高 52dp（±1dp），文字水平/垂直居中（±1.5dp）；像素校验主题填充 `#74659F` 与白色标签，胶囊角未填充；另在 2.0 字号复测卡位、CTA 不裁切 | `hosts-empty-2.0-zh-Hans-ltr-light.png`、`hosts-empty-1.0-zh-Hans-ltr-dark.png`、`hosts-empty-1.0-zh-Hans-ltr-black.png` |
| F1-3「新建分组」只在有主机分支出现 | 过 | `HostEmptyStateFTest > with hosts the new group and add host entries stay in the list branch`：有主机时 `ssh-hosts-search`/`ssh-keyvault-entry-card`/`ssh-new-group`/`ssh-add-host` 存在，空态节点 0；`HostListScreenTest > new group entry opens the prompt dialog` 通过 | `hosts-groups-1.0-zh-Hans-ltr-light.png`、`hosts-groups-1.0-en-ltr-light.png` |
| F2-1 SSH `>_` 图标 24 viewport stroke 1.5 墨盒 14.2×12.1dp，容器 30×30 圆角 9 中性灰；更多页远程工具两行同规格 | 过 | `HubIconFTest > ssh terminal icon is 24 viewport 1_5 stroke and 14_2 by 12_1 ink at 20dp`：viewport 24×24、默认 24dp、单路径 stroke 1.5；20dp 渲染墨盒宽 14.2dp、高 12.1dp（±0.9dp）。`remote tools rows use the 30dp 9dp-corner bed in light theme` / `...dark and pure black` / `remote tools rows zh-Hans evidence`：`hub-ssh-row` 与 `hub-sync-row` 各一个 30×30dp 床、圆角处透出卡片底色、浅色 `#E9E9EA`/`#636366`、深/纯黑 `#3A3A3C`/`#AEAEB2` | `ssh-icon-1.0-zh-Hans-ltr-light.png`、`hub-remote-1.0-zh-Hans-ltr-light.png`、`hub-remote-1.0-en-ltr-light.png`、`hub-remote-1.0-zh-Hans-ltr-dark.png`、`hub-remote-1.0-zh-Hans-ltr-black.png` |
| F2-2 全 App 图标描边统一 1.5 | 过 | `HubIconFTest > every StarveilIcons glyph uses the 1_5 stroke weight`：反射遍历全部 39 个图标，所有带描边路径 `strokeLineWidth == 1.5f`；仅品牌图形（`Brand.*`）与收藏实心星 `StarFilled` 豁免（共 2 个实心/品牌路径） | 同上 `hub-remote-*`、`ssh-icon-*` |
| F3-1 全 App 唯一 `StarveilEmptyState`，删手写空态 | 过 | `SshEmptyStateFTest > source tree keeps only the shared empty state`：`EmptyState.kt` 已删、main 源码无旧 `EmptyState` import；`EmptyStateFTest > only one shared empty state component exists and every consumer uses it`：main 源码仅 1 处 `fun StarveilEmptyState(`、无 `fun EmptyState(`，18 个消费者文件均调用并引入共享组件 | `hosts-empty-*`、`ssh-keyvault-empty-*`、`ssh-sftp-empty-*`、`ssh-forward-empty-*`、`ssh-commands-empty-*`、`logs-empty-*`、`logs-nomatch-*` |
| F3-2 消费者空态迁移（SSH 主机/密钥库/常用命令/SFTP/端口转发/DNS 异常/连接/日志） | 过 | `SshEmptyStateFTest`：密钥库、SFTP、端口转发、常用命令四页均出现 `starveil-empty-state` 与各自图标/主文/副文，密钥库/SFTP/转发卡宽 16..344dp；`EmptyStateFTest`：日志空/无匹配均为共享卡、16..344dp、卡内可点动作各 1 个；`DnsLogC1Test > anomaly empty state {zh-Hans,en,zh-Hant} copy and shared component` 校验 DNS 异常空态共享卡与 16..344dp | `ssh-keyvault-empty-1.0-zh-Hans-ltr-light.png`、`ssh-keyvault-empty-1.0-en-ltr-light.png`、`ssh-sftp-empty-1.0-zh-Hans-ltr-light.png`、`ssh-forward-empty-1.0-zh-Hans-ltr-light.png`、`ssh-commands-empty-1.0-zh-Hans-ltr-light.png`、`logs-empty-1.0-zh-Hans-ltr-light.png`、`logs-empty-1.0-en-ltr-light.png`、`logs-empty-2.0-en-ltr-light.png`、`logs-nomatch-1.0-zh-Hans-ltr-light.png`、`logs-nomatch-1.0-zh-Hans-ltr-dark.png` |
| F4-1 SSH 组名统一 A2 组头（x=16、13sp SemiBold、计数贴名带单位、整单元命中） | 过 | `SshGroupHeadingFTest > zh-Hans headings use 13sp SemiBold name unit count and 16 over 24 gaps` / `en headings show unit counts and the heading is one clickable target`：`group-name` 左缘 16dp（±1dp）、13sp、SemiBold；`group-count` 文本为「5台主机/1台主机/6台主机」/「5 hosts/1 hosts/6 hosts」，紧贴组名；`ssh-group-header` 整行宽 ≥320dp，整单元 `OnClick` 打开重命名/删除菜单（`HostListScreenTest > tap group header...` 与 `long press group header...` 通过） | `hosts-groups-1.0-zh-Hans-ltr-light.png`、`hosts-groups-1.0-en-ltr-light.png`、`hosts-groups-1.0-zh-Hans-ltr-dark.png` |
| F4-2 HostList 组头墨底→卡 16dp、组间 24dp；SSH 五份拷贝删除 | 过 | 同上：每节 `heading→card` 16dp（±1dp）、节间 `header.top - prevCard.bottom` 24dp（±1dp）；`the five ssh heading copies are gone and one component renders them`：`SshGroupLabel`/`SyncGroupLabel`/`SettingsGroupLabel`/`SshSectionLabel`/`GroupHeaderRow` 在 `feature/ssh/src/main` 命中 0，HostList 使用 `StarveilGroupHeading` + `ssh_group_count` + `sshHeadingToCard` + `groupGap` | 同 F4-1 |

## 2. 截图索引

| 文件 | 面 | 状态 | fontScale | locale | 方向 | 主题 | 生成测试 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `hosts-empty-1.0-zh-Hans-ltr-light.png` | SSH 主机 | 空态 | 1.0 | zh-Hans | ltr | light | `HostEmptyStateFTest` |
| `hosts-empty-1.0-en-ltr-light.png` | SSH 主机 | 空态 | 1.0 | en | ltr | light | `HostEmptyStateFTest` |
| `hosts-empty-1.0-zh-Hans-ltr-dark.png` | SSH 主机 | 空态 | 1.0 | zh-Hans | ltr | dark | `HostEmptyStateFTest` |
| `hosts-empty-1.0-zh-Hans-ltr-black.png` | SSH 主机 | 空态 | 1.0 | zh-Hans | ltr | black | `HostEmptyStateFTest` |
| `hosts-empty-2.0-zh-Hans-ltr-light.png` | SSH 主机 | 空态 | 2.0 | zh-Hans | ltr | light | `HostEmptyStateFTest` |
| `hosts-groups-1.0-zh-Hans-ltr-light.png` | SSH 主机 | 有主机/分组 | 1.0 | zh-Hans | ltr | light | `SshGroupHeadingFTest` |
| `hosts-groups-1.0-en-ltr-light.png` | SSH 主机 | 有主机/分组 | 1.0 | en | ltr | light | `SshGroupHeadingFTest` |
| `hosts-groups-1.0-zh-Hans-ltr-dark.png` | SSH 主机 | 有主机/分组 | 1.0 | zh-Hans | ltr | dark | `SshGroupHeadingFTest` |
| `ssh-icon-1.0-zh-Hans-ltr-light.png` | SSH 图标 | 20dp 渲染 | 1.0 | zh-Hans | ltr | light | `HubIconFTest` |
| `hub-remote-1.0-zh-Hans-ltr-light.png` | 更多页远程工具 | 两行 | 1.0 | zh-Hans | ltr | light | `HubIconFTest` |
| `hub-remote-1.0-en-ltr-light.png` | 更多页远程工具 | 两行 | 1.0 | en | ltr | light | `HubIconFTest` |
| `hub-remote-1.0-zh-Hans-ltr-dark.png` | 更多页远程工具 | 两行 | 1.0 | zh-Hans | ltr | dark | `HubIconFTest` |
| `hub-remote-1.0-zh-Hans-ltr-black.png` | 更多页远程工具 | 两行 | 1.0 | zh-Hans | ltr | black | `HubIconFTest` |
| `ssh-keyvault-empty-1.0-zh-Hans-ltr-light.png` | 密钥库 | 空态 | 1.0 | zh-Hans | ltr | light | `SshEmptyStateFTest` |
| `ssh-keyvault-empty-1.0-en-ltr-light.png` | 密钥库 | 空态 | 1.0 | en | ltr | light | `SshEmptyStateFTest` |
| `ssh-sftp-empty-1.0-zh-Hans-ltr-light.png` | SFTP | 空目录 | 1.0 | zh-Hans | ltr | light | `SshEmptyStateFTest` |
| `ssh-forward-empty-1.0-zh-Hans-ltr-light.png` | 端口转发 | 空规则 | 1.0 | zh-Hans | ltr | light | `SshEmptyStateFTest` |
| `ssh-commands-empty-1.0-zh-Hans-ltr-light.png` | 常用命令 Sheet | 空态 | 1.0 | zh-Hans | ltr | light | `SshEmptyStateFTest` |
| `logs-empty-1.0-zh-Hans-ltr-light.png` | 日志 | 空态 | 1.0 | zh-Hans | ltr | light | `EmptyStateFTest`（feature/logs） |
| `logs-empty-1.0-en-ltr-light.png` | 日志 | 空态 | 1.0 | en | ltr | light | `EmptyStateFTest` |
| `logs-empty-2.0-en-ltr-light.png` | 日志 | 空态 | 2.0 | en | ltr | light | `EmptyStateFTest` |
| `logs-nomatch-1.0-zh-Hans-ltr-light.png` | 日志 | 无匹配 | 1.0 | zh-Hans | ltr | light | `EmptyStateFTest` |
| `logs-nomatch-1.0-zh-Hans-ltr-dark.png` | 日志 | 无匹配 | 1.0 | zh-Hans | ltr | dark | `EmptyStateFTest` |

## 3. 同类扫分母对账

### 3.1 空态组件（F3）

- grep 总命中：`\bEmptyState\b`（排除 `StarveilEmptyState` 与委托包装名 `SceneEmptyState`/`PickerEmptyState`/`NodesEmptyState`）在 `core/ui/src/main`、`feature/*/src/main`、`app/src/main` = **0**。
- 已改（旧组件删除 + 调用点迁移）：`core/ui/.../components/EmptyState.kt` 整文件删除；`StarveilEmptyState` 调用点共 **24 处 / 17 个文件**：
  - `core/ui/.../NodeChoiceList.kt:348`
  - `feature/dashboard/.../NodePickerSheet.kt:313`
  - `feature/logs/.../LogsScreen.kt:246,264`
  - `feature/profiles/.../ProfilesAddPanel.kt:437`；`ProfilesScreen.kt:790,805,926`
  - `feature/rules/.../RulesSecondaryScreens.kt:403,1052`；`FlowScreen.kt:123`；`ScenesScreen.kt:605`
  - `feature/settings/.../PerAppScreen.kt:111`；`RuleTestScreen.kt:1298`；`DnsLogScreen.kt:286`；`ConnectionsScreen.kt:188,195`；`SettingsScreen.kt:388`
  - `feature/ssh/.../ForwardScreen.kt:181`；`SshCommandsSheet.kt:129`；`KeyvaultScreen.kt:274`；`HostListScreen.kt:197,293`；`SftpScreen.kt:422`
- 豁免：无（旧组件已彻底删除）。
- 已合规：`StarveilEmptyState.kt` 唯一定义，内部 `starveil-empty-state` 卡片 + `Icon` + `rowTitleStrong` 主文 + `rowSub` 副文 + 可选 `action`。
- 边距复核（卡左右 16dp）：为原先无页面边距的调用点补 `pageMargin`：`ConnectionsScreen.kt:192,199`、`SettingsScreen.kt:392`、`LogsScreen.kt:248,266`、`FlowScreen.kt:124`；移除 `SftpScreen.kt`/`ForwardScreen.kt` 与父列重复的 padding；其余调用点（Keyvault、HostList、DnsLog、Rules、Profiles、PerApp、Scenes、ProfilesAddPanel、NodePicker/NodeChoiceList、Commands Sheet）经逐处确认由父容器单次提供 16dp 边距。

### 3.2 SSH 组头拷贝（F4）

- grep 总命中：`SshGroupLabel|SyncGroupLabel|SettingsGroupLabel|SshSectionLabel|GroupHeaderRow` 在 `feature/ssh/src/main` = **0**。
- 已改：原 5 份拷贝全部删除（`HostListScreen.kt` 私有 `GroupHeaderRow`；`SshComponents.kt` `SshGroupLabel`；`SyncScreen.kt` `SyncGroupLabel`；`TerminalSettingsScreen.kt` `SettingsGroupLabel`；`SshKeepAliveScreen.kt` `SshSectionLabel`），调用点改为直接调用 `StarveilGroupHeading`：
  - `HostListScreen.kt:358`（带 `ssh_group_count` 计数）
  - `WebdavSection.kt:118`；`SyncScreen.kt:1298,1349,1366,1427`
  - `TerminalSettingsScreen.kt:115,148,183,220`
  - `SshKeepAliveScreen.kt:257,283,387`
  - `HostEditScreen.kt:514,591,663`
- 豁免：无。
- 已合规：`StarveilGroupHeading` 仍由 `ProfilesScreen.kt:1973` 使用（A2 原消费者）。

### 3.3 图标描边（F2）

- grep 总命中：`StarveilIcons.kt` 中 `strokeIcon(` **39** 个图标定义、`iconPath` **97** 处（1 处 helper 定义 + 调用点），显式 `width =` 参数 **0** 处。
- 已改：离群描边 `Calendar`/`Wave`/`Wrench`/`Shield` 的 `iconPath(width = 2f/2.25f)` 全部改为默认 1.5；`SshTerminal` 重写为 24 viewport、1.5 stroke 的 `>_` 路径。
- 豁免：品牌图形 `Brand.Star`（本身已是 1.5 描边，按 `Brand.*` 规则豁免扫描）与 `Brand.GitHub`（实心品牌标）；`StarFilled` 为收藏态实心星（`stroke = null`），非描边离群。
- 已合规：其余 37 个描边图标均为默认 1.5；测试反射遍历断言通过。

## 4. 测试与静态检查

### 4.1 单元 / Robolectric 测试（命令模板：`GOMAXPROCS=2 ./gradlew --no-daemon --max-workers=1 -Dorg.gradle.jvmargs="-Xmx1536m -Dfile.encoding=UTF-8 -XX:+UseParallelGC" -Dkotlin.daemon.jvmargs="-Xmx1280m" ...`）

| 模块 | 测试任务 | 通过 | 失败 | 跳过 |
| --- | --- | --- | --- | --- |
| `core/ui` | `:core:ui:testDebugUnitTest` | 166 | 0 | 0 |
| `feature/ssh` | `:feature:ssh:testDebugUnitTest` | 594 | 0 | 29 |
| `feature/settings` | `:feature:settings:testDebugUnitTest` | 108 | 0 | 0 |
| `feature/logs` | `:feature:logs:testDebugUnitTest` | 16 | 0 | 0 |
| `feature/rules` | `:feature:rules:testDebugUnitTest` | 59 | 0 | 0 |
| `feature/profiles` | `:feature:profiles:testDebugUnitTest` | 105 | 0 | 0 |
| `feature/dashboard` | `:feature:dashboard:testDebugUnitTest` | 162 | 0 | 0 |
| `feature/editor` | `:feature:editor:testDebugUnitTest` | 25 | 0 | 0 |
| `app` | `:app:testDebugUnitTest` | 78 | 0 | 0 |

新增 F 段测试：`HostEmptyStateFTest`（4）、`SshEmptyStateFTest`（6）、`SshGroupHeadingFTest`（4）、`HubIconFTest`（5）、`EmptyStateFTest`（feature/logs，4）。

### 4.2 静态检查

- `./scripts/leak-scan.sh` → `leak-scan: clean`
- `./gradlew checkTranslations uiTokenCheck motionTokenCheck`（同上内存参数）：
  - `checkTranslations: 12 modules, 2288 strings, all translated`
  - `uiTokenCheck: 13 files with existing dp debt, all within baseline; no literal colours`
  - `motionTokenCheck: 125 files, all animations use Motion`

## 5. §0.4 自决与新发现

- 新增间距 token：`StarveilSpacing.emptyStateTopInset = 96.dp`（`core/ui/.../theme/Spacing.kt:220`），主机空态卡顶距顶栏下沿 96dp；不引入裸 dp。
- `StarveilEmptyState` 外层 `Box(fillMaxWidth)` 承接调用方 `testTag` 与布局修饰符，内部 `StarveilCard(block = true, testTag = "starveil-empty-state")` 固定 20dp 圆角；图标 24dp 中性灰（`stateIconSize`）、主文 `rowTitleStrong`、副文 `rowSub`、可选 `action` 插槽。原有双按钮空态（规则空/节点页空/节点选择器空）保留原两个入口，避免移除功能；F3 点名消费者（SSH 主机/密钥库/常用命令/SFTP/端口转发/DNS 异常/连接/日志）均为 0 或 1 个动作。
- `StarveilGroupHeading` 在 `countText.isEmpty()` 时隐藏分隔点 `·` 与计数文本，供无计数的分组标题（同步、终端设置、保活、主机编辑、WebDAV）复用同一组件；计数仍由 HostList 以 `ssh_group_count` 提供单位（「N台主机」/「N hosts」）。
- `SshTerminal` 坐标按 24 viewport 反推：x 4.23..19.77、y 5.49..18.51，配合 1.5 stroke 在 20dp 盒内墨盒为 14.2×12.1dp；全 App 描边离群统一 1.5，品牌图形与收藏实心星按设计豁免。
- `HubRow` 的 `IconBed` 增加统一 `testTag("hub-row-icon-bed")` 作为量测 seam（所有行共用同一 30dp/9dp 组件），远程工具两行复用同一规格；`HubRow` 增加 `modifier` 参数以便行级 tag 落在整行。
- 新增三语字符串：`ssh_group_count`、`ssh_add_first_host`、`ssh_commands_empty_body`（en / zh-Hans / zh-Hant 各 3 条）。
- 测试适配：`HostListScreenTest` 组头断言改用 `contentDescription`（整单元合并语义）并按空态/有主机分支拆分；`SshScreensZhHantTest` 同步改整单元语义；`SshShellPagesETest` 的 `ssh/hosts` fixture 改为 1 台主机（空态不再有搜索框，E 段标题律仍按有内容页量测）。
- 新发现（留 G 段 G2/G3）：`StarveilGroupHeader`（Hub/Settings/Scenes 等在用）与 `StarveilGroupHeading` 仍并存，属任务书 G2「组标签 7 份并为 F4」的后续收口范围；`TerminalDimens.topBarRow1/backSize/backCorner` 等 E 段记录的残留死 token 仍留待 J3 清理。

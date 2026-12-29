# 1.0.22 B 段证据索引（z71 B1/B2/B3）

证据目录：`docs/recordings/1.0.22-b-20261229/`  
截图默认 `zh-Hans` + 浅色；深色/纯黑/RTL/fontScale 2.0 另存并在文件名标注。  
所有截图由 `:core:ui` `InlineChevronTest` 与 `:feature:settings` `ChevronBBehaviorTest` 生成（Robolectric，360dp×800dp，xxhdpi）。

## 验收项 → 证据映射

| 验收项 | 交互断言 / 代码证据 | 截图证据 |
| --- | --- | --- |
| B1-1 唯一 `InlineChevron`：24 viewport、路径 `M5.5 8.5 L12 15 L18.5 8.5`、圆头圆角、viewport stroke 2、实际笔画恒 1.5dp；18dp 墨盒 9.8×4.9、20dp 墨盒 10.8×5.4；行内下拉 18dp 距前文字 4dp，行尾/跳页 20dp | `InlineChevronTest.ink boxes and the single rotation table`（墨盒 9.8/4.9/10.8/5.4 与 200ms）；`InlineChevronTest.stroke stays 1_5dp at 18 and 20 containers`（像素墨盒含 1.5dp 笔画，误差 ≤0.6dp）；`InlineChevronTest.ink center aligns ...`（4dp 间距断言） | `chevron-down-18-1.0-zh-Hans-ltr-light.png`、`chevron-down-20-1.0-zh-Hans-ltr-light.png` |
| B1-2 方向语义与旋转：`⌄` 只表原地展开/收起，`›` 只表跳页；展开旋转 180°；RTL 下 `›` 镜像为 `‹`；旧 `StarveilIcons.Back/Up/Down/Chevron/ChevronDown` 双实现删除 | `InlineChevronTest.expanded rotates 180 and right rotates minus 90`（展开/右向像素翻转与宽高互换）；`InlineChevronTest.rtl mirrors a page jump chevron`（LTR/RTL 像素镜像）；`InlineChevronTest.ink boxes and the single rotation table`（唯一 `chevronRotationDegrees` 表全分支）；`AutoMirroredIconTest`（方向图标仅 External/Swap）；全 App 主代码旧图标引用 grep = 0 | `chevron-up-20-1.0-zh-Hans-ltr-light.png`、`chevron-right-20-1.0-zh-Hans-ltr-light.png`、`chevron-right-20-1.0-zh-Hans-rtl-light.png` |
| B1-3 展开态旋转 180° 动画 200ms 标准缓动；`ProfileEditor` 高级展开闭合态 `›` 改 `⌄` | `InlineChevronTest.ink boxes and the single rotation table` 断言 `Motion.short == 200`；实现 `InlineChevron.kt:78-82` 使用 `animateFloatAsState(target, Motion.standard(Motion.short, motionScale))`；`ProfileEditorScreen.kt:1054` 高级行传 `expanded = open`；`RtlIconsEditorTest` 覆盖链式行与高级行 LTR/RTL；golden `docs/ui-baselines/q-round/editor/editor-vless-add.png` 等 7 张已随组件形态重生成并复验 | `chevron-up-20-1.0-zh-Hans-ltr-light.png`；`RtlIconsEditorTest` 的 `c2-chevron-editor-advanced-{ltr,rtl}.png`（旧目录，测试通过） |
| B1-4 墨盒中心对齐相邻中文文字字面中线（cap-height 中线约基线以上 0.35em）偏差 ≤0.5dp | `InlineChevronTest.ink center aligns to the Chinese cap-height midline within half a dp`（实测偏差 ≤0.5dp 通过）；`InlineChevron` 发布 `FirstBaseline` 对齐线，`textSize` 取相邻文字字号；文本+chevron 同行处使用 `alignByBaseline()`，最小行高/图标行用内层 Row 居中包裹（`NodeControlBar`、`StarveilChip`、`RuleTestScreen` 正常行、`HostListScreen` 恢复条、`DnsLogScreen` 结论栏/域名行、`ProfileEditorScreen` 链式/高级行、`ProfilesScreen` 链式 trailing、`SftpScreen` 面包屑、`NodePickerSheet` 管理行、`HomeInfoSheet` 速率行） | `b-diagnostics-rows-expanded-1.0-zh-Hans-ltr-light.png`、`b-dns-domain-expanded-1.0-zh-Hans-ltr-light.png`、`b-dns-summary-expanded-1.0-zh-Hans-ltr-light.png` |
| B2-1 字形箭头清零：主代码无 `›/‹/⌄/⌵/∨/⌃/▶/◀/▼/▲/▸/▹/❯` 字形箭头；字符串资源中 `›` 已删除；`↓/↑` 速率/流量箭头改线条 chevron 或文字 | 分母对账见下表；`ChevronBBehaviorTest` 断言展开后语义树无 `›`/`⌄` 文本；`grep -rn --include=*.kt --exclude-dir=build -E "›|‹|⌄|⌵|∨|⌃|▶|◀|▼|▲|▸|▹|❯" core feature app` 仅 `InlineChevron.kt` 注释命中 | `b-diagnostics-rows-expanded-1.0-zh-Hans-ltr-light.png`、`b-dns-summary-expanded-1.0-zh-Hans-ltr-light.png` |
| B2-2 诊断页逐行核：规则命中 `›`、DNS 日志 `›` 跳页；其余 1 项正常 `⌄`；平均值 `⌄`；展开内容纯文字无 chevron/字形 | `ChevronBBehaviorTest.diagnostics rows use page jump and expand chevrons with plain text details`（`entry-row-chevron` 恰 2 个；点击 `diagnostics-hits-row`/`diagnostics-dns-row` 触发跳页回调；`diagnostics-normal-row` 点击展开 `diagnostics-normal-details`，展开后仍仅 1 个正常行 chevron、无 `›`/`⌄` 文本）；`ChevronBBehaviorTest.dns conclusion and domain rows expand in place with plain text details`（结论栏平均值行与域名行原地展开/收起，详情纯文字） | `b-diagnostics-rows-collapsed-1.0-zh-Hans-ltr-light.png`、`b-diagnostics-rows-expanded-1.0-zh-Hans-ltr-light.png`、`b-diagnostics-rows-expanded-2.0-zh-Hans-ltr-light.png`、`b-diagnostics-rows-expanded-1.0-zh-Hans-rtl-light.png`、`b-diagnostics-rows-expanded-1.0-zh-Hans-ltr-dark.png`、`b-diagnostics-rows-expanded-1.0-zh-Hans-ltr-black.png`、`b-dns-summary-collapsed-1.0-zh-Hans-ltr-light.png`、`b-dns-summary-expanded-1.0-zh-Hans-ltr-light.png` |
| B2-3 豁免仅三类：底栏指示 / 圆环内图形 / 品牌图形 | 见下方分母对账表「豁免」三行；无其他豁免 | — |
| B3-1 箭头方向/旋转样式只许组件级一份实现，禁止按页面/行类名分挂 | `InlineChevron.kt:110-122` `chevronRotationDegrees` 是唯一方向→角度映射；全 App 主代码无其它 `rotate`/方向分叉的箭头实现；`InlineChevronTest` 断言全表（Down/Up/Right/Left × LTR/RTL × expanded） | `chevron-down-20-1.0-zh-Hans-ltr-light.png`、`chevron-up-20-1.0-zh-Hans-ltr-light.png`、`chevron-right-20-1.0-zh-Hans-ltr-light.png`、`chevron-right-20-1.0-zh-Hans-rtl-light.png` |
| B3-2 DNS 分组行（最近/最常/最慢）与摘要平均行一律 `⌄` 真展开、展开内容纯文字 | `ChevronBBehaviorTest.dns conclusion and domain rows expand in place with plain text details`（结论栏 `dns-conclusion` 点击出现/移除 `dns-conclusion-details`；域名行点击出现/移除 `dns-expanded-example.com`；展开内容无 `entry-row-chevron`、无字形箭头）；`DnsLogScreen.kt:376`（摘要栏）/`:775`（域名行）均 `InlineChevron(expanded=...)` | `b-dns-summary-collapsed-1.0-zh-Hans-ltr-light.png`、`b-dns-summary-expanded-1.0-zh-Hans-ltr-light.png`、`b-dns-domain-expanded-1.0-zh-Hans-ltr-light.png`、`b-dns-domain-expanded-1.0-zh-Hans-ltr-dark.png`、`b-dns-domain-expanded-1.0-zh-Hans-ltr-black.png` |
| B3-3 可点行示能齐全；纯动作行用文字动作不挂箭头 | `ChevronBBehaviorTest`：`diagnostics-hits-row`/`diagnostics-dns-row`/`dns-conclusion`/`dns-domain-example.com`/`diagnostics-normal-row` 均 `assertHasClickAction()`；跳页行带 `entry-row-chevron`，展开行带 `expanded` chevron；纯动作行（如 `DoctorProblemRow` 的 `StarveilTextAction` 修复/打开动作、SFTP 文件 `StarveilTextAction`）使用文字动作不挂箭头（源码核验）；`StarveilEntryRow` 统一跳页 `›`、`StarveilSheetRow` 动作行不挂箭头 | `b-diagnostics-rows-expanded-1.0-zh-Hans-ltr-light.png`（规则命中/DNS 日志跳页 `›`、正常项 `⌃` 展开；诊断医生「打开」为文字动作） |

## B2 箭头分母对账（grep 总命中 = 改 + 豁免 + 已合规）

命令：

```bash
grep -rn --include=*.kt --exclude-dir=build -E "InlineChevron\(|StarveilChevronAction\(" core feature app | grep -v "/test/" | grep -v "fun InlineChevron\|fun StarveilChevronAction"
grep -rn --include=*.kt --exclude-dir=build -E "StarveilIcons\.(Back|Up|Down|Chevron|ChevronDown)\b" core feature app | grep -v "/test/"
grep -rn --include=*.kt --exclude-dir=build -E "›|‹|⌄|⌵|∨|⌃|▶|◀|▼|▲|▸|▹|❯|↓|↑|←|→" core feature app | grep -v "/test/"
grep -rn --include=*.xml --exclude-dir=build -E "›|‹|⌄|⌵|∨|⌃|▶|◀|▼|▲|▸|▹|❯" core feature app
```

### 1) 唯一组件与全部调用点（改：统一为 `InlineChevron` / `StarveilChevronAction`）

| 文件:行号 | 判定 | 理由 |
| --- | --- | --- |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/InlineChevron.kt:66` | 改（唯一实现） | 唯一 `InlineChevron`：24 viewport 路径、1.5dp 笔画、18/20 墨盒、唯一旋转表、baseline 对齐线 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/InlineChevron.kt:131` | 改（组件内） | `StarveilChevronAction` 唯一返回动作（48dp 命中、裸 chevron） |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/InlineChevron.kt:183` | 改（组件内） | `StarveilChevronAction` 内调用 `InlineChevron(size=20, Left/Right)` |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilEntryRow.kt:231` | 改 | 行尾跳页 `›`（20dp），统一组件 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilChip.kt:223` | 改 | 行内下拉 `⌄`（18dp），`trailingChevron` 参数替代旧 `trailingIcon` |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/AddPanel.kt:230` | 改 | 原地展开 `⌄`（`expanded`） |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/NodeControlBar.kt:198` | 改 | A1 控件行整体下拉 `⌄`（18dp） |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/RuleEditorScreen.kt:181` | 改 | 返回 `‹`（`StarveilChevronAction Left`） |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:688` | 改 | 原 `↓/↑` 速率字形箭头改为 `InlineChevron(Down/Up)` |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/NodePickerSheet.kt:299` | 改 | 管理节点跳页 `›` |
| `feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/terminal/TerminalPageChrome.kt:117` | 改 | 终端顶栏返回 `‹` |
| `feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/terminal/TerminalPageChrome.kt:527` | 改 | 终端子页返回 `‹` |
| `feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/SshComponents.kt:429` | 改 | SSH 行跳页 `›` |
| `feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/HostListScreen.kt:219` | 改 | 恢复会话条跳页 `›` |
| `feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/HostListScreen.kt:626` | 改 | 主机行跳页 `›` |
| `feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/SftpScreen.kt:212` | 改 | 面包屑分隔 `›`（原字形 `›`） |
| `feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/SftpScreen.kt:666` | 改 | 目录行跳页 `›`（原字形 `›`） |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/RuleTestScreen.kt:918` | 改 | 诊断「其余 N 项正常」`⌄` 原地展开 |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/DnsLogScreen.kt:376` | 改 | DNS 摘要平均栏 `⌄` 原地展开 |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/DnsLogScreen.kt:775` | 改 | DNS 域名分组行 `⌄` 原地展开 |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesAddPanel.kt:294` | 改 | 添加订阅面板返回 `‹` |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:1447` | 改 | 节点菜单链式代理行跳页 `›`（替换字符串内 `›`） |
| `feature/editor/src/main/java/com/justnpcx/starveil/feature/editor/ProfileEditorScreen.kt:305` | 改 | 链式代理行跳页 `›` |
| `feature/editor/src/main/java/com/justnpcx/starveil/feature/editor/ProfileEditorScreen.kt:1054` | 改 | 高级设置行 `⌄`（原 `›` 闭合态） |
| `app/src/main/java/com/justnpcx/starveil/ui/HubScreen.kt:360` | 改 | 更多页行跳页 `›` |
| `app/src/main/java/com/justnpcx/starveil/ui/HubScreen.kt:443` | 改 | 关于行跳页 `›` |
| `app/src/main/java/com/justnpcx/starveil/ui/StarveilShell.kt:244` | 改 | 二级页顶栏返回 `‹` |
| `app/src/main/java/com/justnpcx/starveil/ui/StarveilShell.kt:293` | 改 | 二级页顶栏返回 `‹` |
| `app/src/main/java/com/justnpcx/starveil/ui/AboutScreen.kt:374` | 改 | 关于页行跳页 `›` |

### 2) 删除的旧双实现（改：已删除，grep = 0）

| 命中 | 判定 | 理由 |
| --- | --- | --- |
| `core/ui/.../icons/StarveilIcons.kt` 中 `Back` / `Up` / `Down` / `Chevron` / `ChevronDown` 五个箭头图标 | 改（删除） | B1 删除 Down/ChevronDown 双实现，只留 `InlineChevron`；`isDirectional()` 仅保留 `External` / `Swap` |
| `core/ui/.../AutoMirroredIcon.kt:17-18` 注释中的旧图标名 | 已合规（注释） | 注释随旧图标删除更新；实际 `isDirectional` 无箭头图标 |
| 字符串资源 `profiles_row_chain_unset` / `profiles_row_chain_via`（en/zh/zh-Hant 三语）中的 `›` | 改 | 删除字形 `›`，由 `ProfilesScreen.kt:1447` 的 `InlineChevron(Right)` 承担跳页示能 |
| `feature/settings/src/main/res/values*/strings.xml` `diagnostics_session_traffic` 中的 `↓`/`↑` | 改 | 改为文字 `Down/Up`（en）、`下行/上行`（zh/zh-Hant）；该行将在 D1 整行删除 |
| `feature/dashboard/.../HomeInfoSheet.kt:664,669` 的 `↓`/`↑` | 改 | 改为 `InlineChevron(Down/Up)`（见调用点表） |

### 3) 已合规（文本语义箭头 / 键帽标签，非 UI chevron 图标）

| 文件:行号 | 判定 | 理由 |
| --- | --- | --- |
| `feature/rules/.../RulesSecondaryScreens.kt:269`、`ScenesScreen.kt:508`、`core/ui/.../strings.xml` `core_chain_path`、`feature/profiles/.../strings.xml` `profiles_chain_path`、`feature/ssh/.../strings.xml` `ssh_forward_target_label`、`feature/settings/.../strings.xml` `diagnostics_hits_row*`、`feature/rules/.../strings.xml` `rules_effective_*`/`rules_flow_group`/`scenes_empty_example`/`site_lock_edit_desc`、`feature/ssh/.../strings.xml` `ssh_keepalive_fallback`、`feature/settings/.../strings.xml` `privacy_crash_body` | 已合规 | `→` 是正文/日志/链路路径中的语义连接符（A → B），不是可点行示能或图标；不在 §0.2 字形箭头禁令清单内 |
| `feature/dashboard/.../DashboardViewModel.kt:1195,1197,1737`、`feature/ssh/.../ForwardRules.kt:62`、`feature/ssh/.../SshTerminalScreen.kt:382,951` | 已合规 | 同上：诊断日志/端口转发/跳板机路径文本中的 `→` |
| `feature/ssh/.../terminal/KeybarModel.kt:134-137,371-374` | 已合规 | `←/→/↑/↓` 是终端键栏的物理方向键键帽标签（`KeyId.LEFT/RIGHT/UP/DOWN`），有对应键值语义与 `spokenLabel`，不是导航箭头 |
| `feature/ssh/.../strings.xml` `ssh_help_keys_body` | 已合规 | 帮助正文描述方向键键位（`← = Home` 等），非图标 |
| `core/ui/.../components/InlineChevron.kt:45,48,54,64,66,67` | 已合规（注释） | 组件 KDoc 中对 `⌄`/`›`/`‹` 语义的说明文字，不参与 UI |
| `core/ui/.../components/StarveilGroupHeading.kt:133` | 已合规 | 使用 `StarveilIcons.More`（⋮）组菜单，不是箭头 |

### 4) 豁免（仅三类）

| 文件:行号 | 判定 | 理由 |
| --- | --- | --- |
| `app/src/main/java/com/justnpcx/starveil/ui/StarveilNavBar.kt:96-145` | 豁免①底栏指示 | 底栏选中指示器是 18×2dp 圆角短横条，不是箭头 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/ConnectionCore.kt:627-634` | 豁免②圆环内图形 | 圆环按钮内的电源/警告三角图形（连接状态图形），非行内箭头 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilStar.kt:41-78` | 豁免③品牌图形 | 品牌星形图形，非箭头 |

### 5) 新发现 / 自决（§0.4）

- `StarveilChip` 行内 chevron 由旧 12dp 图标改为 18dp `InlineChevron` 后，等宽筛选 chip 的可用文字宽减少 6dp，1.3 倍字号下 `Node: any` 出现省略。自决：等宽 `fillWidth` chip 水平内边距由 `sm(8dp)` 收到 `xs(4dp)`，使 1.3 倍字号下三颗 chip 仍单行完整（`ConnectionsFiltersLayoutTest` 通过），未改 chip 外宽/高度/选中态。
- `StarveilChip` 内部用 `Box(contentAlignment=Center)` 包裹基线对齐的 Row，避免 Surface `minHeight=40dp` 下 `alignByBaseline` 把文字顶到上沿；`RuleTestScreen` 正常行与 `HostListScreen` 恢复条同样用内层 Row 包裹，保证最小行高内图标/文字/chevron 垂直居中。
- `HomeInfoSheet` 速率 `↓/↑` 与 `diagnostics_session_traffic` 的 `↓/↑` 字形箭头在本段一并清除（B2 同类扫描命中），后者按 D1 计划仍会在 D 段整行删除。
- `ProfileEditorScreenshotTest` 7 张 golden 基线随链式行/高级行 chevron 形态重生成并复跑通过。

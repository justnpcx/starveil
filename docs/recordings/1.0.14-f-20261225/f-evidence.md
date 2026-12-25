# 1.0.14 F 段证据（F1 其余流量只读卡 / F2 序号圆盘与 ∞ 盘 / F3 数字短单位 / F4 句号律）

日期：2026-12-25。基线：origin/main `b9f71e5a`（E 段 PR #177 合并后）。分支：`feat/1.0.14-f`。

## F1 其余流量不进页、独立只读

### 实现

- 删除 `RulesFallbackScreen` 子页、`RULES_FALLBACK_ROUTE`、`StarveilNavHost` 路由、`StarveilShell` 标题映射与 `nav_rules_fallback` 串（三语）。
- `RulesSecondaryScreens.kt`：自建规则页（空态与非空态）末尾追加独立 `StarveilCard`（`testTag("rules-fallback-card")`）——整行只读、无开关、无 ›、无 `clickable`/`toggleable`；行内 `FallbackOrderDisc`（∞ 虚线盘）+ 标题 `rules_fallback_title` + 副行 `rules_fallback_subtitle`（「未命中任何规则」/ `Matches no rule` /「未命中任何規則」，无句号）+ 右端只读值 `actionLabel(state.fallbackAction())`（随模式：代理/直连，`tnum`）；整行 `semantics(mergeDescendants=true)` 播报「标题，右值」。
- 脚注 `FallbackFootnote`（`style = StarveilType.footnote`，`testTag("rules-fallback-footnote")`）三档钉死句：
  - `rules_fallback_footnote_bypass`：当前模式为绕过中国大陆，在规则页『模式』中修改。
  - `rules_fallback_footnote_proxy`：当前模式为全局代理，在规则页『模式』中修改。
  - `rules_fallback_footnote_direct`：当前模式为全局直连，在规则页『模式』中修改。
  - en：`Current mode is Bypass mainland China. Change it in Rules under Mode.` / `Current mode is Global proxy. Change it in Rules under Mode.` / `Current mode is Global direct. Change it in Rules under Mode.`；繁中对应翻译。
- 改模式唯一入口：规则页「模式」组（`PresetRow` 单选）；其余流量卡不提供任何入口/开关。删 `rules_fallback_explanation`（旧「由模式决定」类说明）与 `rules_fallback_title` 旁旧副行。
- 前提核查：无其余流量独立存储配置（`RulesUiState.fallbackAction()` 由 `preset` 派生），故右值按模式派生，脚注指向规则页模式组（真实入口）。

### 断言与截图（`RulesF1F2Test`）

- `fallback card is read only and follows all three presets`：GLOBAL_PROXY/BYPASS/DIRECT 三档下 `rules-fallback-value` 文本分别为 `Proxy`/`Proxy`/`Direct`，脚注文本随档同步（同源断言），整卡内 `hasClickAction()` 节点数 = 0，整行 `contentDescription` = `Everything else, Proxy`（含读屏只读值）。
- `fallback copy is pinned in zh Hans` / `zh Hant`：三语副行/右值/脚注/整行播报逐串断言。
- 截图：`f1-fallback-proxy-1.0-en-light.png`、`f1-fallback-bypass-1.0-en-light.png`、`f1-fallback-direct-1.0-en-light.png`、`f1-fallback-1.0-zh-light.png`、`f1-fallback-1.0-zh-hant-light.png`。

### 死页同类扫（全 App 导航路由逐处，`StarveilNavHost.kt` 分母 25 条）

判定标准（任务书）：子页无可操作控件且内容为入口行复述→删页改只读行；有可操作控件→保留并声明；只读但内容为独立详情（非入口行复述）→保留并声明。

| 路由 | 页面 | 判定 | 依据 |
|---|---|---|---|
| `dashboard` | DashboardScreen | 保留（有控件） | 连接环/节点选择/诊断与设置入口 |
| `nodes（profiles）` | ProfilesScreen | 保留（有控件） | 搜索/分组/添加/节点操作 |
| `scan` | QrScannerScreen | 保留（有控件） | 手电/相册/完成 |
| `rules_tab/rules` | RulesScreen | 保留（有控件） | 模式单选/规则集开关/六个入口/规则开关 |
| `rules/effective` | RulesEffectiveScreen | 保留（只读详情，声明） | 展示生效规则来源分解（系统规则/规则包/站点锁定/自建规则计数与未计入标注），非入口行复述；无控件但非死页 |
| `rules/custom` | RulesCustomScreen | 保留（有控件） | 自建规则开关/编辑入口/其余流量只读卡（F1） |
| `rules/site-locks` | RulesSiteLocksScreen | 保留（有控件） | 锁定添加/编辑/删除 |
| `flow` | FlowScreen | 保留（有控件） | 搜索/筛选/展开 |
| `logs_tab/logs` | LogsScreen | 保留（有控件） | 搜索/级别/刷新/复制 |
| `hub` | HubScreen | 保留（有控件） | 入口列表（导航页，非复述页） |
| `about` | AboutScreen | 保留（有控件） | 功能/许可对话框/隐私入口 |
| `settings_tab/settings` | SettingsScreen | 保留（有控件） | 主题/开关/搜索/入口 |
| `perapp` | PerAppScreen | 保留（有控件） | 应用搜索/路由选择 |
| `scenes_tab/scenes` | ScenesScreen | 保留（有控件） | 场景开关/编辑/删除 |
| `scenes/new` | ScenesScreen(draft) | 保留（有控件） | 场景表单/保存 |
| `diagnostics/ruletest` | RuleTestScreen | 保留（有控件） | 诊断运行/自动修复/摘要入口行 |
| `editor/rule` | RuleEditorScreen | 保留（有控件） | 规则编辑表单 |
| `connections` | ConnectionsScreen | 保留（有控件） | 过滤/连接列表 |
| `dnslog` | DnsLogScreen | 保留（有控件） | 五视图/展开/⋯ 菜单 |
| `rulehits` | RuleHitsScreen | 保留（有控件） | 统计列表/重置/复制 |
| `keepalive` | KeepAliveScreen | 保留（有控件） | 三个系统设置打开动作 |
| `privacy` | PrivacyScreen | 保留（只读信息页，声明） | 隐私政策正文，非入口行复述 |
| `language` | LanguageScreen | 保留（有控件） | 语言单选 |
| `editor/profile（8 种类型路由）` | ProfileEditorScreen | 保留（有控件） | 节点编辑表单 |
| `rules/fallback（已删）` | RulesFallbackScreen | 删页改只读卡 | 原「其余流量 代理 ›」子页只复述右值且不可操作，已按 F1 删除并改为独立只读卡 |

结论：分母 25 条路由中，唯一符合「无可操作控件且内容为入口行复述」的是 `rules/fallback`，已删页改只读卡；其余均有可操作控件，或为独立只读详情/信息页（`rules/effective`、`privacy`）声明保留。无其他死页。

## F2 序号圆盘与 ∞ 盘

### 实现

- `RuleOrderDisc(position)`：去 `#`；Ø28dp 圆盘（`StarveilSpacing.ruleOrderDisc`），盘底 `StarveilColors.sunken`（中性，不染主题），数字 `ink`、SemiBold、`tnum` 等宽、居中、单行不换行不省略；1/2 位 13sp，≥3 位 11sp；`fontScale` 放大时盘随字号等比放大至上限 Ø36dp（`ruleOrderDiscMax`），字号封顶为 base×36/28。
- `FallbackOrderDisc()`：其余流量不编号，占同一列同尺寸 Ø28dp（随字号同规则至 Ø36）透明虚线圆盘（描边 1dp `ink2`，dash 3/2），∞ 墨盒居中、墨高 8dp（`ruleOrderInfinityInk`）、`ink2`、Round cap/join；`testTag("rule-order-disc-fallback")`。
- 两卡（规则卡与其余流量卡）首行均 `start = cardInset`，圆盘后 `Spacer(sm)`，标题同一 x（bounds 差 ≤1dp）；规则行开关/副行（`Proxy · N hits`）不变，次数带「次/hits」。
- 读屏：数字盘 `contentDescription = rules_order_a11y(position)`（「第 N 条」/ `Rule N` /「第 N 條」），∞ 盘 `rules_order_fallback_a11y`（「兜底」/ `Fallback`）。

### 断言与截图（`RulesF1F2Test`）

- `disc column aligns rule title and fallback title and announces order`：圆盘宽高 Ø28±0.6；规则盘与兜底盘 left 对齐±0.6；规则标题与兜底标题 left 差 ≤1dp；无 `#1` 文本；播报 `Rule 1` / `Fallback`；截图 `f2-discs-1.0-en-light.png`、`f2-discs-1-1.0-en-light.png`。
- `one nine ten and one hundred rules keep the disc column aligned`：1/9/10/100 条 fixture 切换，圆盘列对齐、标题同 x；100 条时 `rule-order-disc-100` 组合、Ø28、`100` 单行不省略且文本宽 ≤28dp；截图 `f2-discs-1-1.0-en-light.png`、`f2-discs-9-1.0-en-light.png`、`f2-discs-10-1.0-en-light.png`、`f2-discs-100-1.0-en-light.png`。
- `disc scales with font scale up to the 36dp cap`：2.0 字号下圆盘与兜底盘均 Ø36，标题仍同 x；截图 `f2-discs-2.0-en-light.png`。
- `disc announces Chinese order and fallback`：zh 播报「第 1 条」/「兜底」。
- `disc column mirrors to start in RTL`：zh-rCN RTL 下圆盘列在 root 右半（镜像到 start）；截图 `f2-discs-1.0-zh-rtl-light.png`。

## F3 数字带短单位

### 六行语义依据与组件

| 规则页行 | 右值单位（en / zh / 繁） | 语义依据 | 实现组件 |
|---|---|---|---|
| 规则市场 | `N packs` / `N 个` / `N 個`（1 pack） | 已订阅规则集个数 | `RulesScreen.RuleIndexCard` + `StarveilEntryRow(value=..., valueTabular=true)` |
| 分应用路由 | `N apps` / `N 个` / `N 個`（1 app） | 已设应用个数 | 同上 |
| 已配置规则 | `N rules` / `N 条` / `N 條`（1 rule） | 生效规则条数 | 同上 |
| 自建规则 | `N rules` / `N 条` / `N 條`（1 rule） | 自建条数 | 同上 |
| 站点锁定 | `N sites` / `N 个` / `N 個`（1 site） | 锁定站点个数 | 同上 |
| 最近流向 | `N entries` / `N 条` / `N 條`（1 entry） | 实际保留条数（非上限） | 同上 |

- `StarveilEntryRow` 新增 `valueTabular`（`tnum` 等宽数字）；右值列右缘同线（六行 `entry-row-value` right 边缘差 ≤1dp）；单位不省略（2.0 下逐值 `lineCount == 1 && getLineEnd(0) == len && !isLineEllipsized`）；标题让宽保最小 120dp（承 B2 `entryRowTitleMinWidth`），冲突时右值下沉第二行右对齐。
- 截图：`f3-index-1.0-en-light.png`、`f3-index-1.0-zh-light.png`、`f3-index-1.0-zh-hant-light.png`、`f3-index-2.0-en-light.png`、`entryrow-consumer-rules-index-2.0-en.png`。

### 裸计数同类扫（全 App，`f-count-audit.tsv` 共 102 条带 `%d` 文案）

- 本轮清零/补单位：`core_node_count(_one)`（`NodeChoiceList.SectionLabel` + `NodePickerSheet.PickerSection` 组头计数，节点 chip 计数随 F3 补单位）、`rules_index_*_count(_one)` 六行、`diagnostics_hits_count(_one)`（命中行右值）、`diagnostics_hits_summary(_one)`（诊断页摘要副行）、`latency_batch(_one)`（批量测速「已测 N 个 · M 个可达」）、`scan_done(_one)`、`scan_count(_one)`、`add_detected(_one)`、`per_app_group_configured(_one)`（分组头「已配置（N 个）」）、`doctor_normal_checks(_one)`、`rules_flow_limit_footer(_one)`、`diagnostics_hits_row(_one)`；未引用遗留串 `rules_flow_summary`、`rules_flow_view_all`、`rules_market_subscribed` 同步补单位。
- 已有单位（74 条）：`N nodes / N rules / N packs / N apps / N groups / N findings / N domains / N characters / N lines / N ranges / N times / N samples / N issues / N checks / N entries / N hits / N queries / N fix(es) / bytes / ms / %` 等；逐条见 `f-count-audit.tsv`。
- 豁免封闭（2 条已引用 + 声明）：时间类（`%d d ago`、`%d m ago`、`%d min ago`、`%d h ago`）、HTTP 状态码（`HTTP %d`）；读屏序号 `rules_order_a11y`（「Rule N」非计数）；F2 圆盘序号 `position.toString()`（按 F2 钉死为序号，非右值计数）；`rules_flow_group` 的 `× %d` 为乘号计数（且未引用）。
- 结论：渲染面裸计数 0 处；未引用遗留串不计渲染面并已逐条列出。

## F4 句号律

### 改串（三语同步）

- 副行去句末句号：`rules_preset_desc`、`rules_preset_proxy_desc`、`rules_preset_direct_desc`；`appearance_pure_black_desc`、`kill_switch_off_desc`、`kill_switch_on_disconnect_desc`、`kill_switch_always_desc`、`keepalive_entry_desc`、`keepalive_battery_body`、`keepalive_autostart_body`、`keepalive_autostart_fallback`、`keepalive_details_body`、`backup_passphrase_min`、`settings_dns_metrics_empty`；`profiles_group_mode_folder_desc`、`profiles_group_mode_selector_desc`、`profiles_group_mode_urltest_desc`；`add_clipboard_form_formats`。
- 脚注补句末句号：`rules_notation_footnote`、`rules_flow_limit_footer`（并入 F3 单位）；新增三档 `rules_fallback_footnote_{bypass,proxy,direct}`（均带句号）；其余既有脚注（`rules_lan_footnote`、`rules_block_ads_desc`、`kill_switch_card_desc`、`settings_group_reconnect_note`、`settings_dns_metrics_desc`、`backup_explainer`、`settings_subscription_proxy_desc`、`settings_local_api_desc`、`crash_reports_desc`、`rule_test_intro`、`doctor_body` 等）均带句号保留。
- 顺带修正：`settings_dns_log_ok/slow` 英文串中的「通常」改为 `Usually`（三语同步核对）。

### 审计口径与分母对账

- 调用点定义：生产 Kotlin（`*/src/main/**/*.kt`，排除 test/build）中每个 `R.string.<key>` 引用计 1 点（同一 string 多调用点逐点计；`when` 资源映射行按其最终用途归类；搜索匹配列表中的引用归「其他（搜索关键词）」）。
- 审计总数 **1244** 个调用点 = 副行 **47** + 脚注 **30** + 其他 **1167**（逐点明细见 `f-strings-audit.tsv`，列：module/file/line/key/class/note/en/zh/zh-Hant）。
- 唯一串：副行 44 条、脚注 29 条、其他 930 条。
- 校验结果：副行类 en 以句末 `.`/`。` 结尾 = **0**；脚注类 en 无句末句号 = **0**；zh / zh-Hant 与 en 句号同步（副行无 `。`、脚注有 `。`）不一致 = **0**。
- 省略号/问号/感叹号不属本律逐串声明：`hub_export_building`（副行，结尾省略号 `…`，三语一致）；`rules_notation_footnote` 的句号位于 BiDi 隔离符后的完整句尾（`\u2066*.\u2069\u00A0includes the domain itself.`），按句号计；缩写/小数/IP/域名中的 `.`（如 `e.g.`、`30 ms`、`#CB30E0`、域名/链接中的点）不视为句末句号。
- 硬编码/非 strings 文案声明（不计入上述 1244 点）：`ProbeFindings.kt` / `EnvironmentRules.kt` 的英文 title/cause 为可复制技术报告与未知 id 兜底（界面展示经 `DoctorCopy.kt` 映射本地化 strings）；`ServiceDefinition.kt`（Google/YouTube/ChatGPT/Netflix）与 `SiteLockPresets.kt`（Claude/ChatGPT/Gemini/Grok/Perplexity/DeepSeek/Cursor）为品牌名；`NodeRegion.kt` / `GeoIpLookup.kt` 为地区识别数据；分隔符 `·`/`—` 与剪贴板 label `Starveil` 非文案。
- 读屏专用串声明：24 处 `contentDescription = stringResource(...)`（含 `*_a11y`）已计入「其他」类，不受句号律约束。

### 副行唯一串清单（44）

- `app` / `hub_about_sub` — en: Version, features, licences ｜ zh: 版本、功能介绍、隐私与许可 ｜ 繁: 版本、功能介紹、隱私與許可
- `app` / `hub_connections_sub` — en: Who connected where, and which rule matched ｜ zh: 谁连了哪里、命中哪条规则、走的哪个节点 ｜ 繁: 誰連了哪裡、命中哪條規則、走的哪個節點
- `app` / `hub_diagnostics_sub` — en: DNS, probes and connectivity ｜ zh: DNS、探测与连通性检查 ｜ 繁: DNS、探測與連通性檢查
- `app` / `hub_export_building` — en: Building the bundle… ｜ zh: 正在生成诊断包… ｜ 繁: 正在產生診斷包…
- `app` / `hub_export_sub` — en: Version, kernel, DNS stats, leak check and recent logs, previewed before sharing ｜ zh: 版本、内核、DNS 统计、泄漏自检与最近日志，分享前先预览 ｜ 繁: 版本、核心、DNS 統計、洩漏自檢與最近日誌，分享前先預覽
- `app` / `hub_logs_sub` — en: Log and recent flows ｜ zh: 连接日志与最近流向 ｜ 繁: 連線日誌與最近流向
- `app` / `hub_scenes_sub` — en: Presets and scene switching ｜ zh: 自动化预设与场景切换 ｜ 繁: 自動化預設與場景切換
- `app` / `hub_settings_sub` — en: Appearance, connection, backup ｜ zh: 外观、连接、安全与备份 ｜ 繁: 外觀、連線、安全與備份
- `feature/dashboard` / `dashboard_no_node` — en: No node selected ｜ zh: 未选择节点 ｜ 繁: 未選擇節點
- `feature/dashboard` / `dashboard_picker_auto_sub` — en: Picked by latency automatically ｜ zh: 已按延迟自动选择 ｜ 繁: 已依延遲自動選擇
- `feature/dashboard` / `dashboard_picker_auto_sub_named` — en: Picked by latency — %1$s · %2$d ms ｜ zh: 已按延迟自动选择 — %1$s · %2$d ms ｜ 繁: 已依延遲自動選擇 — %1$s · %2$d ms
- `feature/dashboard` / `dashboard_picker_manual_sub` — en: Manual pick ｜ zh: 当前手动选择 ｜ 繁: 目前手動選擇
- `feature/profiles` / `add_clipboard_form_formats` — en: vless, vmess, trojan, ss, hysteria2 and tuic links, one per line — or a subscription URL ｜ zh: 支持 vless、vmess、trojan、ss、hysteria2、tuic 链接，每行一条；也可以填订阅地址 ｜ 繁: 支援 vless、vmess、trojan、ss、hysteria2、tuic 連結，每行一條；也可以填訂閱位址
- `feature/profiles` / `add_tile_clipboard_sub` — en: Link or subscription ｜ zh: 链接或订阅地址 ｜ 繁: 連結或訂閱位址
- `feature/profiles` / `add_tile_manual_sub` — en: Fill in each field ｜ zh: 逐项填写 ｜ 繁: 逐項填寫
- `feature/profiles` / `add_tile_scan_sub` — en: Node QR code ｜ zh: 节点二维码 ｜ 繁: 節點二維碼
- `feature/profiles` / `add_tile_subscription_sub` — en: Pull every node ｜ zh: 拉取地址下的全部节点 ｜ 繁: 拉取位址下的全部節點
- `feature/profiles` / `profiles_auto_current` — en: Now: %1$s · %2$d ms ｜ zh: 当前：%1$s · %2$d ms ｜ 繁: 目前：%1$s · %2$d ms
- `feature/profiles` / `profiles_auto_current_plain` — en: Now: %1$s ｜ zh: 当前：%1$s ｜ 繁: 目前：%1$s
- `feature/profiles` / `profiles_auto_manual` — en: Now: manual pick ｜ zh: 当前：手动选择 ｜ 繁: 目前：手動選擇
- `feature/profiles` / `profiles_auto_picking` — en: Now: picking the fastest node ｜ zh: 当前：正在挑选最快的节点 ｜ 繁: 目前：正在挑選最快的節點
- `feature/profiles` / `profiles_group_mode_folder_desc` — en: A place to keep nodes. You pick one to connect ｜ zh: 只用来存放节点，连接时逐个挑选 ｜ 繁: 只用來存放節點，連線時逐個挑選
- `feature/profiles` / `profiles_group_mode_selector_desc` — en: You pick the node, and it stays until you pick another ｜ zh: 手动选一个节点，直到你换掉它 ｜ 繁: 手動選一個節點，直到你換掉它
- `feature/profiles` / `profiles_group_mode_urltest_desc` — en: Picks the node with the lowest latency ｜ zh: 自动选用延迟最低的节点 ｜ 繁: 自動選用延遲最低的節點
- `feature/rules` / `rules_fallback_subtitle` — en: Matches no rule ｜ zh: 未命中任何规则 ｜ 繁: 未命中任何規則
- `feature/rules` / `rules_preset_desc` — en: Domestic direct, the rest proxied ｜ zh: 国内直连，其余走代理 ｜ 繁: 國內直連，其餘走代理
- `feature/rules` / `rules_preset_direct_desc` — en: Everything direct; nothing forwarded ｜ zh: 全部直连，不转发流量 ｜ 繁: 全部直連，不轉發流量
- `feature/rules` / `rules_preset_proxy_desc` — en: Everything through the tunnel ｜ zh: 全部走代理 ｜ 繁: 全部走代理
- `feature/settings` / `appearance_pure_black_desc` — en: Only applies in Night mode ｜ zh: 仅在夜间模式下生效 ｜ 繁: 僅在夜間模式下生效
- `feature/settings` / `backup_passphrase_min` — en: At least %1$d characters ｜ zh: 至少 %1$d 个字符 ｜ 繁: 至少 %1$d 個字元
- `feature/settings` / `diagnostics_hits_summary` — en: Busiest %1$s · %2$d hits ｜ zh: 命中最多 %1$s · %2$d 次 ｜ 繁: 命中最多 %1$s · %2$d 次
- `feature/settings` / `diagnostics_hits_summary_empty` — en: No rule has matched yet ｜ zh: 尚无命中记录 ｜ 繁: 尚無命中紀錄
- `feature/settings` / `diagnostics_hits_summary_one` — en: Busiest %1$s · %2$d hit ｜ zh: 命中最多 %1$s · %2$d 次 ｜ 繁: 命中最多 %1$s · %2$d 次
- `feature/settings` / `keepalive_autostart_body` — en: Lets the tunnel come back by itself after a reboot ｜ zh: 重启后让隧道自己恢复 ｜ 繁: 重啟後讓隧道自己恢復
- `feature/settings` / `keepalive_autostart_fallback` — en: This ROM has no autostart page; the app settings page opens instead ｜ zh: 这台 ROM 没有自启动页，将打开应用详情页 ｜ 繁: 這臺 ROM 沒有自動啟動頁，將開啟應用詳情頁
- `feature/settings` / `keepalive_battery_body` — en: Keeps the system from freezing the tunnel after the screen goes off ｜ zh: 防止锁屏后系统冻结隧道 ｜ 繁: 防止鎖定螢幕後系統凍結隧道
- `feature/settings` / `keepalive_details_body` — en: Where most ROMs keep the background and power switches for one app ｜ zh: 多数 ROM 把单个应用的后台与耗电开关放在这里 ｜ 繁: 多數 ROM 把單個應用的背景與耗電開關放在這裡
- `feature/settings` / `keepalive_entry_desc` — en: Stop the system from killing the tunnel in the background ｜ zh: 防止系统在锁屏后杀掉隧道 ｜ 繁: 防止系統在鎖定螢幕後終止隧道
- `feature/settings` / `kill_switch_always_desc` — en: Block all traffic and show an explicit blocked state ｜ zh: 阻断全部流量，并显示明确的阻断状态 ｜ 繁: 阻斷全部流量，並顯示明確的阻斷狀態
- `feature/settings` / `kill_switch_off_desc` — en: Never block traffic ｜ zh: 从不阻断流量 ｜ 繁: 從不阻斷流量
- `feature/settings` / `kill_switch_on_disconnect_desc` — en: Allow traffic only while connected; block new connections the moment the tunnel drops ｜ zh: 只在连接期间放行流量；隧道一断立即阻断新连接 ｜ 繁: 只在連線期間放行流量；隧道一斷立即阻斷新連線
- `feature/settings` / `settings_dns_log_ok` — en: Usually %1$d ms · within the 30 ms budget · %2$d samples ｜ zh: 通常 %1$d ms · 低于 30 ms 预算 · %2$d 次 ｜ 繁: 通常 %1$d ms · 低於 30 ms 預算 · %2$d 次
- `feature/settings` / `settings_dns_log_slow` — en: Usually %1$d ms · above the 30 ms budget · %2$d samples ｜ zh: 通常 %1$d ms · 高于 30 ms 预算 · %2$d 次 ｜ 繁: 通常 %1$d ms · 高於 30 ms 預算 · %2$d 次
- `feature/settings` / `settings_dns_metrics_empty` — en: No samples yet ｜ zh: 暂无样本 ｜ 繁: 暫無樣本

### 脚注唯一串清单（29）

- `feature/dashboard` / `dashboard_latency_note` — en: Direct TCP handshake to the node; not a tunnel round-trip. ｜ zh: 到节点的直连 TCP 握手，不含隧道往返。 ｜ 繁: 到節點的直連 TCP 握手，不含隧道往返。
- `feature/profiles` / `profiles_probe_scope` — en: Diagnosis only — the health score is not changed by this test. ｜ zh: 只做诊断，不改健康评分。 ｜ 繁: 只做診斷，不改健康評分。
- `feature/rules` / `rules_block_ads_desc` — en: Advertising domains only; the Ads pack adds analytics. ｜ zh: 只拦截广告域名；增强包另含遥测统计。 ｜ 繁: 只攔截廣告網域；增強包另含遙測統計。
- `feature/rules` / `rules_fallback_footnote_bypass` — en: Current mode is Bypass mainland China. Change it in Rules under Mode. ｜ zh: 当前模式为绕过中国大陆，在规则页『模式』中修改。 ｜ 繁: 目前模式為繞過中國大陸，在規則頁『模式』中修改。
- `feature/rules` / `rules_fallback_footnote_direct` — en: Current mode is Global direct. Change it in Rules under Mode. ｜ zh: 当前模式为全局直连，在规则页『模式』中修改。 ｜ 繁: 目前模式為全域直連，在規則頁『模式』中修改。
- `feature/rules` / `rules_fallback_footnote_proxy` — en: Current mode is Global proxy. Change it in Rules under Mode. ｜ zh: 当前模式为全局代理，在规则页『模式』中修改。 ｜ 繁: 目前模式為全域代理，在規則頁『模式』中修改。
- `feature/rules` / `rules_flow_limit_footer` — en: Showing the latest %1$d entries only. ｜ zh: 只显示最近 %1$d 条。 ｜ 繁: 只顯示最近 %1$d 條。
- `feature/rules` / `rules_lan_footnote` — en: Local network stays direct in every preset. ｜ zh: 局域网在所有模式下直连。 ｜ 繁: 區域網路在所有模式下直連。
- `feature/rules` / `rules_notation_footnote` — en: \u2066*.\u2069\u00A0includes the domain itself. ｜ zh: \u2066*.\u2069\u00A0含本域。 ｜ 繁: \u2066*.\u2069\u00A0含本域。
- `feature/rules` / `scenes_permission_body` — en: Used only to read the current Wi-Fi name for matching; nothing is recorded or uploaded. ｜ zh: 仅用于读取当前 Wi-Fi 名称以匹配场景；不记录，也不上传。 ｜ 繁: 僅用於讀取目前 Wi-Fi 名稱以比對場景；不記錄，也不上傳。
- `feature/settings` / `backup_explainer` — en: Nodes, groups and rules in one encrypted file; no passphrase means no recovery. ｜ zh: 节点、分组与规则打包为一个加密文件；没有口令无法恢复。 ｜ 繁: 節點、分組與規則打包為一個加密檔案；沒有口令無法復原。
- `feature/settings` / `crash_reports_desc` — en: Stack trace, app version, Android version and device model, with secrets replaced; off sends nothing. ｜ zh: 堆栈、应用版本、Android 版本与设备型号，敏感信息已替换；关闭则不上报。 ｜ 繁: 堆疊、應用版本、Android 版本與裝置型號，敏感資訊已替換；關閉則不上報。
- `feature/settings` / `diagnostics_hits_scope` — en: Only connections seen while this app was running are counted; destinations are not recorded. ｜ zh: 仅统计本应用运行期间的连接；不记录目标地址。 ｜ 繁: 僅統計本應用程式執行期間的連線；不記錄目標位址。
- `feature/settings` / `diagnostics_preview_note` — en: Generated on this device; secrets are redacted and nothing is uploaded. ｜ zh: 在本机生成，已隐去敏感信息，不会上传。 ｜ 繁: 在本機生成，已隱去敏感資訊，不會上傳。
- `feature/settings` / `dns_log_explain_avg` — en: Average: mean of non-cached query durations. ｜ zh: 平均耗时：非缓存查询耗时的平均值。 ｜ 繁: 平均耗時：非快取查詢耗時的平均值。
- `feature/settings` / `dns_log_explain_probe` — en: Probe sampling measures node-hostname lookups, not tunnel DNS queries. ｜ zh: 探针采样：解析节点域名时的测量，不是隧道 DNS 查询。 ｜ 繁: 探針取樣：解析節點網域時的測量，不是隧道 DNS 查詢。
- `feature/settings` / `dns_log_explain_slow` — en: Slow: a single query taking 400 ms or more. ｜ zh: 慢：单次耗时 ≥ 400 ms。 ｜ 繁: 慢：單次耗時 ≥ 400 ms。
- `feature/settings` / `dns_log_footer` — en: Kept on this device only, last 100 entries. ｜ zh: 只保留在本机，最近 100 条。 ｜ 繁: 只保留在本機，最近 100 條。
- `feature/settings` / `dns_log_missing` — en: Resolver, cache, fallback and misrouting are not recorded. ｜ zh: 解析器、缓存、回退、错分流未记录。 ｜ 繁: 解析器、快取、回退、錯分流未記錄。
- `feature/settings` / `dns_log_scope` — en: Probe sampling — not real queries. ｜ zh: 探针采样，非真实查询。 ｜ 繁: 探針取樣，非真實查詢。
- `feature/settings` / `doctor_body` — en: Checks the clock and the network for problems that break a tunnel. ｜ zh: 检查时钟与网络里会打断隧道的问题。 ｜ 繁: 檢查時鐘與網路中會打斷隧道的問題。
- `feature/settings` / `keepalive_intro` — en: Chinese ROMs kill background apps on their own schedule. These are the three switches where they decide not to. ｜ zh: 国产 ROM 会按自己的规则清后台。这三个开关是它决定「不清」的地方。 ｜ 繁: 各家 ROM 會依自己的規則清背景。這三個開關是它決定「不清」的地方。
- `feature/settings` / `kill_switch_card_desc` — en: What happens to traffic when the tunnel is not up. ｜ zh: 隧道没起来时，流量按下面的方式处理。 ｜ 繁: 隧道沒起來時，流量依下面的方式處理。
- `feature/settings` / `per_app_explainer` — en: Each app can follow the tunnel, leave the device directly, or use a specific node. This is applied when the tunnel is built, so it takes effect from the next connection. ｜ zh: 每个应用都可以跟随隧道、直接出设备，或使用指定节点。该设置在建隧道时应用，因此下次连接才生效。 ｜ 繁: 每個應用都可以跟隨隧道、直接出裝置，或使用指定節點。該設定在建隧道時應用，因此下次連線才生效。
- `feature/settings` / `rule_test_intro` — en: Tests the saved rule list only; packs and per-app routes are excluded. ｜ zh: 只测试已保存的规则列表；不含规则包与分应用路由。 ｜ 繁: 只測試已儲存的規則清單；不含規則包與分應用路由。
- `feature/settings` / `settings_dns_metrics_desc` — en: Times every lookup, keeps the last 512. ｜ zh: 记录每次解析耗时，保留最近 512 次。 ｜ 繁: 記錄每次解析耗時，保留最近 512 次。
- `feature/settings` / `settings_group_reconnect_note` — en: On a drop, reconnect through the next-best node. ｜ zh: 掉线时改用下一个最佳节点重连。 ｜ 繁: 掉線時改用下一個最佳節點重連。
- `feature/settings` / `settings_local_api_desc` — en: Clash-compatible; every request needs the token. ｜ zh: 兼容 Clash；每个请求都需要令牌。 ｜ 繁: 相容 Clash；每個請求都需要權杖。
- `feature/settings` / `settings_subscription_proxy_desc` — en: For subscription URLs this network cannot reach; needs the tunnel. ｜ zh: 用于当前网络无法直达的订阅地址；需要隧道已连接。 ｜ 繁: 用於目前網路無法直達的訂閱位址；需要通道已連線。

### 验收截图

- `f4-mode-1.0-en-light.png` / `f4-mode-1.0-zh-light.png` / `f4-mode-1.0-zh-hant-light.png`（模式卡三副行无句号 + 脚注有句号；`RulesF3F4Test` 三语断言）。

## 测试命令与结果

命令：`GOMAXPROCS=2 ./gradlew --no-daemon --no-parallel -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=768m" <task>`

| 任务 | 结果 | 说明 |
|---|---|---|
| `:feature:rules:testDebugUnitTest` | 48 tests / 0 failed | 含新 `RulesF1F2Test` 8/8、`RulesF3F4Test` 7/7 |
| `:feature:settings:testDebugUnitTest` | 73 tests / 0 failed | 字符串与计数改动后重跑 |
| `:feature:profiles:testDebugUnitTest` | 71 tests / 0 failed | 字符串与计数改动后重跑 |
| `:core:probe:testDebugUnitTest` | 52 tests / 0 failed | 字符串与 `latency_batch` 改动后重跑 |
| `:core:ui:testDebugUnitTest` | 151 tests / 0 failed | 含金图/对比度检查 |
| `:feature:dashboard:testDebugUnitTest` | 160 tests / 0 failed | 金图重录后全量 |
| `:feature:logs:testDebugUnitTest` | 通过 | 未触及，回归确认 |
| `:feature:editor:testDebugUnitTest` | 通过 | 未触及，回归确认 |
| `:app:testDebugUnitTest` | 53 tests / 0 failed | 导航路由删除后重跑 |
| `checkTranslations` | 10 modules, 1245 strings, all translated | 三语同步 |
| `uiTokenCheck` | 14 files with existing dp debt, all within baseline; no literal colours | 新 token 已落 `StarveilSpacing` |
| `motionTokenCheck` | 48 files, all animations use Motion | 无动画字面量 |

## 既有测试更新声明

- 删除 `feature/rules/src/test/.../FallbackScreenDTest.kt`：其断言对象 `RulesFallbackScreen` / `rules_fallback_explanation` 已按 F1 删除。
- `RulesScreensCaptureTest.kt`：outDir 改为 `docs/recordings/1.0.14-f-20261225`；测试名改为 `secondary rules pages render in RTL`；删除 `RulesFallbackScreen(vm)` 分支与 `rtl-fallback` 截图（页面已删）。
- `RtlNotationTest.kt`：outDir 改为 `1.0.14-f-20261225`；`rules_notation_footnote` 断言更新为带句号文本（F4）。
- `EntryRowConsumersRulesTest.kt`：outDir 改为 `1.0.14-f-20261225`；index 行 a11y 期望 value 改为 `rules_index_flow_count`（「0 entries」）。
- 金图重录（5 张，逐张 diff 审查，非盲目重录）：`docs/ui-baselines/r-round/picker/picker-{light,dark,black,manual-light}.png`、`docs/ui-baselines/z12/picker-expanded.png`。原因：`NodeChoiceList.SectionLabel` 计数按 F3 加单位（`6` → `6 个节点` / `5 个节点` / `2 个节点`）。diff bbox：picker-light/dark/black (48,274)-(1080,1916)、picker-manual-light (48,274)-(1080,956)、picker-expanded (48,274)-(1080,1676)；已目视确认唯一变化为组头计数文本。旧基线备份于 `/tmp/golden-f-old/`（不入仓）。

## 证据清单（manifest）

| 文件 | 字节 | 说明 |
|---|---|---|
| `c-flow-no-match.png` | 86105 | 流向空态（F1/F4 后复验） |
| `c-flow-records.png` | 102443 | 流向记录（F1/F4 后复验） |
| `c1-confirm-dialog-ltr.png` | 39321 | C1 确认弹窗 LTR |
| `c1-confirm-dialog-rtl.png` | 37162 | C1 确认弹窗 RTL |
| `c1-custom-ltr.png` | 156796 | C1 自建规则页 LTR（更新后） |
| `c1-custom-rtl.png` | 156715 | C1 自建规则页 RTL（更新后） |
| `c1-editor-preview-ltr.png` | 100085 | C1 规则编辑预览 LTR |
| `c1-editor-preview-rtl.png` | 100057 | C1 规则编辑预览 RTL |
| `c1-effective-ltr.png` | 138997 | C1 生效规则页 LTR |
| `c1-effective-rtl.png` | 138932 | C1 生效规则页 RTL |
| `c2-back-ruleeditor-ltr.png` | 100085 | C2 规则编辑顶栏返回 LTR |
| `c2-back-ruleeditor-rtl.png` | 100057 | C2 规则编辑顶栏返回 RTL |
| `d-custom-long-domain-360dp.png` | 156796 | 长域名 360dp 复验 |
| `entryrow-consumer-rules-fallback-2.0-en.png` | 187830 | B2 消费者复验：其余流量卡 2.0 |
| `entryrow-consumer-rules-index-2.0-en.png` | 232096 | B2 消费者复验：规则页 index 2.0 |
| `f-count-audit.tsv` | 9368 | F3 全 App 带 %d 文案单位审计（102 行） |
| `f-strings-audit.tsv` | 255758 | F4 全 App strings 调用点审计（1244 行） |
| `f1-fallback-1.0-zh-hant-light.png` | 80645 | F1 三语钉死文案（zh Hant） |
| `f1-fallback-1.0-zh-light.png` | 80526 | F1 三语钉死文案（zh Hans） |
| `f1-fallback-bypass-1.0-en-light.png` | 82428 | F1 其余流量只读卡（绕过中国大陆） |
| `f1-fallback-direct-1.0-en-light.png` | 80481 | F1 其余流量只读卡（全局直连：右值 Direct + 脚注 direct） |
| `f1-fallback-proxy-1.0-en-light.png` | 81583 | F1 其余流量只读卡（全局代理：右值 Proxy + 脚注 proxy） |
| `f2-discs-1-1.0-en-light.png` | 81583 | F2 1 条规则圆盘列 + 兜底 ∞ 盘同列同尺寸 |
| `f2-discs-1.0-en-light.png` | 81583 | F2 单规则 fixture 圆盘与标题同 x |
| `f2-discs-1.0-zh-rtl-light.png` | 80535 | F2 zh RTL 圆盘列镜像到 start |
| `f2-discs-10-1.0-en-light.png` | 256794 | F2 10 条规则 fixture 两位数圆盘 |
| `f2-discs-100-1.0-en-light.png` | 269302 | F2 100 条规则 fixture 三位数 11sp 不溢出 |
| `f2-discs-2.0-en-light.png` | 139989 | F2 2.0 字号圆盘放大至 Ø36 上限 |
| `f2-discs-9-1.0-en-light.png` | 236977 | F2 9 条规则 fixture 圆盘列对齐 |
| `f3-index-1.0-en-light.png` | 186308 | F3 规则页六行带单位、右缘同线（en） |
| `f3-index-1.0-zh-hant-light.png` | 190454 | F3 规则页六行带单位（zh Hant：個/條） |
| `f3-index-1.0-zh-light.png` | 179283 | F3 规则页六行带单位（zh Hans：个/条） |
| `f3-index-2.0-en-light.png` | 228960 | F3 2.0 右值全文、标题让宽（≥120dp） |
| `f4-mode-1.0-en-light.png` | 186308 | F4 模式卡三副行无句号 + 脚注有句号（en） |
| `f4-mode-1.0-zh-hant-light.png` | 190454 | F4 模式卡三副行无句号 + 脚注有句号（zh Hant） |
| `f4-mode-1.0-zh-light.png` | 179283 | F4 模式卡三副行无句号 + 脚注有句号（zh Hans） |
| `rtl-custom-rules.png` | 156715 | RTL 自建规则页（更新后） |
| `rtl-effective-rules.png` | 130948 | RTL 生效规则页 |
| `rtl-flow.png` | 102426 | RTL 流向页 |
| `rtl-site-locks.png` | 38282 | RTL 站点锁定页 |

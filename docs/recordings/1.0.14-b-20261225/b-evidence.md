# 1.0.14 B 段证据（B1 / B2 / B3）

- 分支：`feat/1.0.14-b`（基于 `origin/main` `fda79977`，A 段合并后）
- 日期：2026-12-25
- 截图目录：`docs/recordings/1.0.14-b-20261225/`（本文件同目录；共 27 张 PNG）
- 构建/测试统一命令：
  `GOMAXPROCS=2 ./gradlew --no-daemon --no-parallel -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=768m" <task>`

## B1：`maxLines = 1` 全仓分母对账

扫描范围：全部生产源码（`*/src/main/**/*.kt`，排除 build/test/docs）。
正则：`maxLines\s*=\s*1\b`（含无空格写法；另扫 `softWrap = false` / `singleLine = true` 39 处，逐处复核见下）。

**分母：98 处 = 43 处本轮补 `overflow = TextOverflow.Ellipsis` + 41 处原有 Ellipsis（已合规）+ 14 处豁免（12 处 `TextMeasurer.measure` 纯测量、2 处 Glance Widget）。**
“可见省略而无 Ellipsis”清零：所有会绘制文本且 `maxLines = 1` 的 Text 都显式带 `overflow = TextOverflow.Ellipsis`。

豁免明细（14 处）：

| 位置 | 类别 | 理由 |
|---|---|---|
| `app/src/main/java/com/justnpcx/starveil/widget/StarveilWidget.kt:133` | Glance | Glance 1.2.0 `Text` 无 `overflow` 参数（系统组件限制），无法显式设置 |
| `app/src/main/java/com/justnpcx/starveil/widget/StarveilWidget.kt:140` | Glance | 同上 |
| `core/ui/.../MiddleEllipsisText.kt:60,68` | 纯测量 | `measurer.measure(...)` 只量宽，不绘制 |
| `core/ui/.../SegmentedSubline.kt:268,271` | 纯测量 | 同上 |
| `core/ui/.../StarveilEntryRow.kt:79` | 纯测量 | 本轮新增：B2 量 value 实宽 |
| `feature/dashboard/.../DashboardScreen.kt:649` | 纯测量 | 同上 |
| `feature/dashboard/.../HomeInfoSheet.kt:607,616,629` | 纯测量 | 地址字号降级/中段省略算法量宽 |
| `feature/logs/.../LogsScreen.kt:419,426` | 纯测量 | 等宽时间/头像字量宽 |
| `feature/settings/.../PerAppScreen.kt:272` | 纯测量 | A 段 target 宽度测量 |

`softWrap = false` / `singleLine = true` 复核：39 处全部为测量调用、单行输入框（`StarveilTextField`/`StarveilChrome` 搜索框）、按钮/胶囊标签（`StarveilButton`/`StarveilChip`/`StarveilPillAction`/`StarveilLatencyPill`）、`MiddleEllipsisText`/`NodeRow`/`SegmentedSubline` 的自绘省略算法、`StarveilNavBar` 标签、`ProfileEditorScreen`/`ProfilesScreen`/`RuleTestScreen`/`SettingsScreen` 的测量或单行输入；无新增需补 Ellipsis 的绘制点。变量形态 `maxLines`（WelcomeScreen、ProfileEditorScreen:184、SettingsScreen:1350）均已有 `Ellipsis`。

全量 98 处逐行表（文件:行号 | 判定 | 文本片段 | 理由）：

| 位置 | 判定 | 片段 | 理由 |
|---|---|---|---|
| `app/src/main/java/com/justnpcx/starveil/ui/AboutScreen.kt:365` | B1-修复 | `text = value,` | 补 overflow = TextOverflow.Ellipsis |
| `app/src/main/java/com/justnpcx/starveil/ui/StarveilNavBar.kt:209` | 已合规 | `text = label,` | 原有 Ellipsis |
| `app/src/main/java/com/justnpcx/starveil/ui/StarveilShell.kt:242` | 已合规 | `text = title,` | 原有 Ellipsis |
| `app/src/main/java/com/justnpcx/starveil/widget/StarveilWidget.kt:133` | 豁免-Glance | `text = stateText,` | Glance 1.2.0 Text 无 overflow 参数 |
| `app/src/main/java/com/justnpcx/starveil/widget/StarveilWidget.kt:140` | 豁免-Glance | `text = actionText,` | Glance 1.2.0 Text 无 overflow 参数 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/AddPanel.kt:286` | 已合规 | `text = detail,` | 原有 Ellipsis |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/ConnectionCore.kt:565` | 已合规 | `text = word,` | 原有 Ellipsis |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/MiddleEllipsisText.kt:60` | 豁免-纯测量 | `val full = measurer.measure(text, style, maxLines = 1, softW` | TextMeasurer 测量，不绘制文本 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/MiddleEllipsisText.kt:68` | 豁免-纯测量 | `val width = measurer.measure(candidate, style, maxLines = 1,` | TextMeasurer 测量，不绘制文本 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/MiddleEllipsisText.kt:82` | 已合规 | `text = if (isolate) isolateBidiToken(shown) else shown,` | 原有 Ellipsis |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/NodeChoiceList.kt:374` | 已合规 | `text = title,` | 原有 Ellipsis |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/NodeRow.kt:155` | B1-修复 | `text = nodeProtocolShortName(profile.type),` | 补 overflow = TextOverflow.Ellipsis |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/NodeRow.kt:229` | B1-修复 | `text = code,` | 补 overflow = TextOverflow.Ellipsis |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/SegmentedSubline.kt:268` | 豁免-纯测量 | `measurer.measure(separator, sepStyle, maxLines = 1, softWrap` | TextMeasurer 测量，不绘制文本 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/SegmentedSubline.kt:271` | 豁免-纯测量 | `measurer.measure(it.text, it.style, maxLines = 1, softWrap =` | TextMeasurer 测量，不绘制文本 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/SegmentedSubline.kt:306` | B1-修复 | `text = separator,` | 补 overflow = TextOverflow.Ellipsis |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/SegmentedSubline.kt:318` | 已合规 | `text = segment.text,` | 原有 Ellipsis |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/SegmentedSubline.kt:348` | 已合规 | `text = segment.text,` | 原有 Ellipsis |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilAutoRow.kt:73` | B1-修复 | `text = title,` | 补 overflow = TextOverflow.Ellipsis |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilAutoRow.kt:80` | 已合规 | `text = subtitle,` | 原有 Ellipsis |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilButton.kt:95` | 已合规 | `text = text,` | 原有 Ellipsis |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilChip.kt:196` | 已合规 | `text = label,` | 原有 Ellipsis |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilEntryRow.kt:79` | 豁免-纯测量 | `text = value,` | TextMeasurer 测量，不绘制文本 |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilEntryRow.kt:195` | 已合规 | `text = value,` | 重构保留原有 Ellipsis |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilLatencyPill.kt:168` | 已合规 | `maxLines = 1,` | 原有 Ellipsis |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilPillAction.kt:71` | 已合规 | `text = text,` | 原有 Ellipsis |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilSegmented.kt:143` | B1-修复 | `text = label,` | 补 overflow = TextOverflow.Ellipsis |
| `core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/SwipeDeleteRow.kt:261` | B1-修复 | `text = deleteLabel,` | 补 overflow = TextOverflow.Ellipsis |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/DashboardScreen.kt:649` | 豁免-纯测量 | `measurer.measure(name, nameStyle, maxLines = 1, softWrap = f` | TextMeasurer 测量，不绘制文本 |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/DashboardScreen.kt:703` | B1-修复 | `text = latency,` | 补 overflow = TextOverflow.Ellipsis |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:523` | B1-修复 | `text = country,` | 补 overflow = TextOverflow.Ellipsis |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:531` | B1-修复 | `text = " · ",` | 补 overflow = TextOverflow.Ellipsis |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:607` | 豁免-纯测量 | `maxLines = 1,` | TextMeasurer 测量，不绘制文本 |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:616` | 豁免-纯测量 | `maxLines = 1,` | TextMeasurer 测量，不绘制文本 |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:629` | 豁免-纯测量 | `maxLines = 1,` | TextMeasurer 测量，不绘制文本 |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:646` | 已合规 | `text = shown,` | 原有 Ellipsis |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:690` | B1-修复 | `text = arrow,` | 补 overflow = TextOverflow.Ellipsis |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:699` | B1-修复 | `text = "${parts.value} ${parts.unit}",` | 补 overflow = TextOverflow.Ellipsis |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:723` | B1-修复 | `text = stringResource(R.string.dashboard_sub_usage_title),` | 补 overflow = TextOverflow.Ellipsis |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:742` | B1-修复 | `text = stamp,` | 补 overflow = TextOverflow.Ellipsis |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:926` | B1-修复 | `text = stringResource(R.string.dashboard_info_recent_title),` | 补 overflow = TextOverflow.Ellipsis |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:983` | B1-修复 | `text = code,` | 补 overflow = TextOverflow.Ellipsis |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/HomeInfoSheet.kt:1000` | B1-修复 | `?: stringResource(R.string.dashboard_latency_unknown),` | 补 overflow = TextOverflow.Ellipsis |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/NodePickerSheet.kt:401` | 已合规 | `text = title.uppercase(),` | 原有 Ellipsis |
| `feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/NodePickerSheet.kt:409` | B1-修复 | `text = count.toString(),` | 补 overflow = TextOverflow.Ellipsis |
| `feature/editor/src/main/java/com/justnpcx/starveil/feature/editor/ProfileEditorScreen.kt:901` | 已合规 | `text = label,` | 原有 Ellipsis |
| `feature/logs/src/main/java/com/justnpcx/starveil/feature/logs/LogsScreen.kt:383` | B1-修复 | `text = TIME_FORMAT.format(Instant.ofEpochMilli(line.timestam` | 补 overflow = TextOverflow.Ellipsis |
| `feature/logs/src/main/java/com/justnpcx/starveil/feature/logs/LogsScreen.kt:393` | B1-修复 | `text = line.level.name.take(1),` | 补 overflow = TextOverflow.Ellipsis |
| `feature/logs/src/main/java/com/justnpcx/starveil/feature/logs/LogsScreen.kt:419` | 豁免-纯测量 | `measurer.measure("00:00:00", style, maxLines = 1, softWrap =` | TextMeasurer 测量，不绘制文本 |
| `feature/logs/src/main/java/com/justnpcx/starveil/feature/logs/LogsScreen.kt:426` | 豁免-纯测量 | `measurer.measure(it.name.take(1), style, maxLines = 1, softW` | TextMeasurer 测量，不绘制文本 |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:1157` | 已合规 | `text = chainState,` | 原有 Ellipsis |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:1703` | B1-修复 | `text = name,` | 补 overflow = TextOverflow.Ellipsis |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:1710` | B1-修复 | `text = count.toString(),` | 补 overflow = TextOverflow.Ellipsis |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:1734` | 已合规 | `text = group?.name ?: stringResource(R.string.profiles_tab_a` | 原有 Ellipsis |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:1743` | B1-修复 | `text = stringResource(group.mode.labelRes()).uppercase(),` | 补 overflow = TextOverflow.Ellipsis |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:1751` | B1-修复 | `text = count.toString(),` | 补 overflow = TextOverflow.Ellipsis |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:1825` | 已合规 | `text = section.group?.name ?: stringResource(R.string.profil` | 原有 Ellipsis |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:1834` | B1-修复 | `text = stringResource(section.group.mode.labelRes()).upperca` | 补 overflow = TextOverflow.Ellipsis |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:1842` | B1-修复 | `text = section.nodes.size.toString(),` | 补 overflow = TextOverflow.Ellipsis |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:2096` | 已合规 | `text = "${profile.server}:${profile.port}",` | 原有 Ellipsis |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:2162` | B1-修复 | `text = label,` | 补 overflow = TextOverflow.Ellipsis |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:2197` | B1-修复 | `text = label,` | 补 overflow = TextOverflow.Ellipsis |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:2561` | B1-修复 | `maxLines = 1,` | 补 overflow = TextOverflow.Ellipsis |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt:2631` | 已合规 | `text = text,` | 原有 Ellipsis |
| `feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/QrScannerScreen.kt:312` | 已合规 | `text = url,` | 原有 Ellipsis |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/FlowScreen.kt:240` | B1-修复 | `text = FLOW_DETAIL_TIME.format(` | 补 overflow = TextOverflow.Ellipsis |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/FlowScreen.kt:249` | 已合规 | `text = record.label,` | 原有 Ellipsis |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/FlowScreen.kt:259` | 已合规 | `stringResource(R.string.rules_flow_default_rule)` | 原有 Ellipsis |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/FlowScreen.kt:270` | B1-修复 | `text = stringResource(record.outcome.labelRes()),` | 补 overflow = TextOverflow.Ellipsis |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/RuleEditorScreen.kt:183` | B1-修复 | `text = stringResource(` | 补 overflow = TextOverflow.Ellipsis |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/RulesScreen.kt:296` | 已合规 | `text = stringResource(R.string.rules_market_desc),` | 原有 Ellipsis |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/RulesScreen.kt:337` | 已合规 | `text = packTitle(LocalContext.current, pack.id),` | 原有 Ellipsis |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/RulesScreen.kt:351` | B1-修复 | `maxLines = 1,` | 补 overflow = TextOverflow.Ellipsis |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/RulesSecondaryScreens.kt:1030` | B1-修复 | `text = stringResource(R.string.site_lock_node),` | 补 overflow = TextOverflow.Ellipsis |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/RulesSecondaryScreens.kt:1079` | 已合规 | `text = text,` | 原有 Ellipsis |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/RulesSecondaryScreens.kt:1110` | 已合规 | `text = text,` | 原有 Ellipsis |
| `feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/RulesSecondaryScreens.kt:1293` | B1-修复 | `text = actionLabel(action),` | 补 overflow = TextOverflow.Ellipsis |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/ConnectionsScreen.kt:436` | B1-修复 | `text = formatBytes(row.totalBytes),` | 补 overflow = TextOverflow.Ellipsis |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/ConnectionsScreen.kt:636` | 已合规 | `text = { Text(display(option), maxLines = 1, overflow = Text` | 原有 Ellipsis |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/DnsLogScreen.kt:252` | B1-修复 | `text = TIME_FORMAT.format(` | 补 overflow = TextOverflow.Ellipsis |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/DnsLogScreen.kt:260` | 已合规 | `text = entry.host.ifBlank { stringResource(R.string.dns_log_` | 原有 Ellipsis |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/DnsLogScreen.kt:268` | B1-修复 | `text = stringResource(R.string.dns_log_duration, entry.durat` | 补 overflow = TextOverflow.Ellipsis |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/DnsLogScreen.kt:280` | 已合规 | `text = entry.resolver.ifBlank { stringResource(R.string.dns_` | 原有 Ellipsis |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/DnsLogScreen.kt:293` | B1-修复 | `maxLines = 1,` | 补 overflow = TextOverflow.Ellipsis |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/PerAppScreen.kt:272` | 豁免-纯测量 | `text = target,` | TextMeasurer 测量，不绘制文本 |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/RuleHitsScreen.kt:206` | 已合规 | `text = ruleText,` | 原有 Ellipsis |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/RuleHitsScreen.kt:215` | 已合规 | `text = sub,` | 原有 Ellipsis |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/RuleHitsScreen.kt:226` | B1-修复 | `text = count.toString(),` | 补 overflow = TextOverflow.Ellipsis |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/RuleTestScreen.kt:861` | B1-修复 | `text = stringResource(R.string.doctor_remedy_manual),` | 补 overflow = TextOverflow.Ellipsis |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/RuleTestScreen.kt:898` | 已合规 | `text = stringResource(R.string.doctor_normal_checks, normalI` | 原有 Ellipsis |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/RuleTestScreen.kt:924` | 已合规 | `text = item,` | 原有 Ellipsis |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/RuleTestScreen.kt:950` | 已合规 | `stringResource(R.string.services_title)` | 原有 Ellipsis |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/RuleTestScreen.kt:976` | 已合规 | `text = result.service.label,` | 原有 Ellipsis |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/RuleTestScreen.kt:991` | 已合规 | `maxLines = 1,` | 原有 Ellipsis |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/RuleTestScreen.kt:1000` | B1-修复 | `text = result.latencyMs.toString() + " ms",` | 补 overflow = TextOverflow.Ellipsis |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/RuleTestScreen.kt:1068` | B1-修复 | `maxLines = 1,` | 补 overflow = TextOverflow.Ellipsis |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/RuleTestScreen.kt:1175` | 已合规 | `text = text,` | 原有 Ellipsis |
| `feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/RuleTestScreen.kt:1206` | 已合规 | `text = stringResource(R.string.doctor_clean),` | 原有 Ellipsis |

## B2：StarveilEntryRow 九消费者

实现（`core/ui/.../StarveilEntryRow.kt`）：
- value 最小宽 = `rememberTextMeasurer()` 按当前 `LocalDensity`（含 fontScale）实测的 `StarveilType.rowSub` 单行不换行宽度；`widthIn(min = valueWidth, max = maxOf(entryRowValueMaxWidth, valueWidth))`，数字全文优先。
- 外层改 `BoxWithConstraints` 取内容宽：`valueWidth + md + trailingGap + trailingWidth + entryRowTitleMinWidth(120dp) <= maxWidth` 时同行，标题 `weight(1f)` 实际保证 ≥120dp；不满足时 value 下沉第二行右对齐（`Arrangement.End`），标题列仍 ≥120dp（F3 同律，先在本组件落地）。新增 `StarveilSpacing.entryRowTitleMinWidth = 120.dp`。
- 所有 value/title/subtitle 仍为 `maxLines` 上限 + `Ellipsis`。

九消费者逐面清单（生产调用点全量 grep 共 9 处；**更正**：任务书旧稿中列出的 Profiles / Per-App 不是 `StarveilEntryRow` 消费者，`ProfilesScreen`/`PerAppScreen` 用各自行组件，故不在九处内）：

| # | 文件:行号 | 所在面 | 标题 / value 形态 | 2.0 断言 | 截图 |
|---|---|---|---|---|---|
| 1 | `feature/rules/.../RulesScreen.kt:245`（`IndexEntry`，`RuleIndexCard` 6 行共用） | 规则页 · 更多设置索引卡 | 6 个标题 / 计数 value | 行合并 TalkBack 句 `rules_index_a11y(title, value)` 断言存在；标题/value 组件层已断言 | `entryrow-consumer-rules-index-2.0-en.png` |
| 2 | `feature/rules/.../RulesSecondaryScreens.kt:544`（`FallbackRow`） | 自定义规则页 · 兜底行 | “Everything else” / action 标签 “Proxy” | 标题 ≤2 行全文无省略 | `entryrow-consumer-rules-fallback-2.0-en.png` |
| 3 | `feature/settings/.../RuleTestScreen.kt:1129`（`DiagnosticsSummaryEntryRows` 抽出的行 1） | 诊断页 · 规则命中摘要 | 标题 / 无 value（subtitle 句子） | 标题 ≤2 行全文无省略 | `entryrow-consumer-ruletest-hits-2.0-en.png` |
| 4 | `feature/settings/.../RuleTestScreen.kt:1144`（行 2） | 诊断页 · DNS 摘要 | 标题 / 无 value（subtitle 句子） | 同上 | `entryrow-consumer-ruletest-dns-2.0-en.png` |
| 5 | `feature/settings/.../SettingsScreen.kt:503` | 设置 · General | “Language” / “System default” | 标题 ≤2 行全文；value 与标题冲突时下沉第二行右对齐 | `entryrow-consumer-settings-language-2.0-en.png` |
| 6 | `feature/settings/.../SettingsScreen.kt:616` | 设置 · Background | “Keep-alive” / 无 value | 标题 ≤2 行全文无省略 | `entryrow-consumer-settings-keepalive-2.0-en.png` |
| 7 | `feature/settings/.../SettingsScreen.kt:635` | 设置 · Backup | “Export backup” / 无 value | 同上 | `entryrow-consumer-settings-backup-export-2.0-en.png` |
| 8 | `feature/settings/.../SettingsScreen.kt:641` | 设置 · Backup | “Restore backup” / 无 value | 同上 | `entryrow-consumer-settings-backup-restore-2.0-en.png` |
| 9 | `feature/settings/.../SettingsScreen.kt:780` | 设置 · Privacy | 隐私政策标题 / 无 value | 同上 | `entryrow-consumer-settings-privacy-2.0-en.png` |

说明：`IndexEntry` 行带 `clearAndSetSemantics`（TalkBack 合并句），其标题 Text 不在语义树内，故该面断言 TalkBack 句 + 截图，标题/value 几何由组件级测试覆盖；其余 8 面直接断言标题 `TextLayoutResult` 全文无省略。
fixture 与真实页差异声明：组件级 fixture 用长标题 + 8 位数字/带单位/小数/负号（`12345678`、`12.5 MB/s`、`-1234.56`）以覆盖最宽 value；真实页数据为短计数/短标签，故真实页截图字号 2.0 下标题均全文或按 2 行 Ellipsis 正常截断（`entryrow-value-2.0-en.png` 中长标题演示了 Ellipsis）。

测试：
- `EntryRowValueB2Test`（新增）：3 条 fixture 2.0 全文/右缘同线/标题列 ≥120dp；1.0 对照 `Direct` 宽度 ≤ `entryRowValueMaxWidth`；冲突 fixture（宽 240dp，标题 + `12345678`）验证 value 下沉第二行、标题 ≥120dp、数字全文。
- `EntryRowConsumersRulesTest`（新增）：2 消费者 2.0 截图 + 断言。
- `EntryRowConsumersSettingsTest`（新增）：诊断 2 行 + 设置 5 行 2.0 截图 + 断言。
- `EntryRowReadabilityTest`（既有，未改）：1.0 下通过，作为 1.0 零变化回归。

## B3：Segmented / NavBar / SwipeDelete 去手动镜像

| 组件 | 文件 | 改动 | 断言/证据 |
|---|---|---|---|
| StarveilSegmented | `core/ui/.../StarveilSegmented.kt` | 删 `isRtl` 与手动 `segmentedPillOffset`，改方向感知 `Modifier.offset(x = pillStart)`；选项加 `testTag`；标签补 Ellipsis | `SegmentedRtlTest`（重写）：LTR/RTL × selected 0/2，pill 与对应选项中心差 ≤2dp；`segmented-{ltr,rtl}-selected-{0,2}.png` |
| StarveilNavBar | `app/.../StarveilNavBar.kt` | 删 `isRtl` 分支，指示线用方向感知偏移 `slotWidth * selectedIndex + …`；加 `testTag("navbar-indicator")` | `NavBarRtlTest`（新增）：LTR/RTL × dashboard/hub，指示线与对应标签中心差 ≤2dp；`navbar-{ltr,rtl}-{dashboard,hub}.png` |
| SwipeDeleteRow | `core/ui/.../SwipeDeleteRow.kt` | 红区对齐改方向感知 `Alignment.CenterEnd`（RTL=左）；图标/文案/红区加 `testTag`；文案补 Ellipsis | `SwipeDeleteRtlTest`（新增）：RTL 向右拖（与 NodeRow `isDeleteDirection` 一致）揭示左侧红区，zone.left=row.left、图标文案全在红区内、label 中心在红区左半；LTR 向左拖揭示右侧红区，zone.right=row.right、label 中心在右半；`swipedel-{rtl,ltr}-revealed.png` |

动画轨迹同向说明：NavBar 指示线 `animateDpAsState` 目标值随方向布局槽位计算，RTL 选中 0→1 时轨迹从右向左（与布局镜像一致）；Segmented 无位移动画（直接摆放）；SwipeDelete 手势方向由既有 `isDeleteDirection(dx, isRtl)` 判定，本次未改手势判据，RTL 右滑/ LTR 左滑已在测试中复现。

Back 4 处回归（`StarveilAutoMirroredIcon` 自动镜像，本轮未改）：
`StarveilShell.kt:225`、`StarveilShell.kt:270`、`ProfilesAddPanel.kt:291`、`RuleEditorScreen.kt:172`。
Chevron 7 处回归（本轮未改，`StarveilEntryRow.kt:214` 因重构移动到该行）：
`AboutScreen.kt:371`、`HubScreen.kt:246`、`HubScreen.kt:330`、`StarveilEntryRow.kt:214`、`NodePickerSheet.kt:295`、`ProfileEditorScreen.kt:269`、`ProfileEditorScreen.kt:1013`。
`DirectionalIconsRtlTest`（既有）通过；`NodeRowRtlTest`、`RtlCallSitesTest`、`MiddleEllipsisRtlTest`（既有）通过。

LTR 零变化声明：Segmented LTR 选中 0 在左（与旧实现一致）；NavBar LTR 指示线位置不变；SwipeDelete LTR 揭示右侧红区、图标在文案左侧（与旧实现一致）。

## 既有测试更新声明

- 修改：`core/ui/src/test/.../SegmentedRtlTest.kt`（重写为 LTR/RTL 双态 bounds 断言 + 新截图目录；旧版只断言 RTL 偏移方向）。
- 未改：`EntryRowReadabilityTest`、`RtlCallSitesTest`、`NodeRowRtlTest`、`DirectionalIconsRtlTest`、`MiddleEllipsisRtlTest`。
- 新增：`EntryRowValueB2Test`、`SwipeDeleteRtlTest`、`NavBarRtlTest`、`EntryRowConsumersRulesTest`、`EntryRowConsumersSettingsTest`。

## 测试命令与结果

| 命令 | 结果 |
|---|---|
| `:core:ui:testDebugUnitTest --tests '*EntryRowValueB2Test'` | PASS（3 tests） |
| `:feature:rules:testDebugUnitTest --tests '*EntryRowConsumersRulesTest'` | PASS（1 test） |
| `:feature:settings:testDebugUnitTest --tests '*EntryRowConsumersSettingsTest'` | PASS（2 tests） |
| `:app:testDebugUnitTest --tests '*NavBarRtlTest'` | PASS（2 cases） |
| `:core:ui:testDebugUnitTest --tests '*EntryRowReadabilityTest' --tests '*RtlCallSitesTest' --tests '*NodeRowRtlTest' --tests '*MiddleEllipsisRtlTest' --tests '*EntryRowValueB2Test' --tests '*SegmentedRtlTest' --tests '*SwipeDeleteRtlTest'` | PASS |
| `:app:testDebugUnitTest --tests '*DirectionalIconsRtlTest' --tests '*NavBarRtlTest'` | PASS |
| `uiTokenCheck motionTokenCheck checkTranslations` | PASS（14 dp-debt 文件均基线内；0 字面颜色；1187 串全译；47 文件动画用 Motion） |


## 旧金图 diff 审查（1.0.13 目录）

本轮运行既有 RTL 回归测试时重写了 3 张 1.0.13 截图，逐张像素 diff 审查结论（均为 B3 修复的预期变化，非回归）：

| 旧图 | 像素差异 | 审查结论 |
|---|---|---|
| `docs/recordings/1.0.13-c-2026-12-24/c2-regression-navbar-rtl.png` | 指示线 x 108..161 → 918..971（y 不变） | 旧实现手动镜像 + `offset` 方向感知二次镜像，选中 Home 时指示线错误落在左侧；新实现落在 RTL start（右侧）Home 下方，与 `navbar-rtl-dashboard.png` 一致 |
| `docs/recordings/1.0.13-c-2026-12-24/c2-regression-segmented-rtl.png` | 胶囊 x 63..376 → 703..1016（y 不变） | 同上双重镜像，选中第 0 项时胶囊错误在左；新实现位于 RTL start（右侧）第 0 项 |
| `docs/recordings/1.0.13-c-2026-12-24/c2-regression-swipedel-rtl.png` | 红区 48..219 内出现 “Delete” 文案（旧图文案在不可见侧） | 旧 `CenterStart` 在 RTL 把文案放到行尾被内容遮住；新 `CenterEnd` 在 RTL=左，文案/图标完整落在揭示红区内 |
| `docs/recordings/1.0.13-c-2026-12-24/c1-editor-preview-rtl.png` | y 1136..1256 段（Segmented 胶囊）x 位置翻转 | 同 Segmented 双重镜像修复；其余像素一致 |
| `docs/recordings/1.0.13-c-2026-12-24/c2-back-ruleeditor-rtl.png` | 同上（同一页面的分段控件区域） | 同上 |

说明：运行全量模块单测时另有 1.0.12 目录旧图（`1.0.12-c/rtl-{custom-rules,effective-rules,fallback}.png`、`1.0.12-f/f1-switch-*.png`）被既有测试以当前 main 代码重写；经 diff 审查其差异来自 1.0.12 之后早已合入的 1.0.13 改动（规则写法、脚注、开关 token 等），与 B 段无关，已 `git checkout` 恢复原图、不纳入本段提交。

1.0.13-b 的 `b3f-entryrow-1.0.png`/`b3f-entryrow-1.3.png` 与 1.0.13-c 的 `c2-chevron-entryrow-{ltr,rtl}.png` 重跑后与 HEAD **像素完全一致**（首轮曾因 `BoxWithConstraints` 内层额外加 4dp 顶距导致下移，已改为内层 `heightIn(min = height - xs*2)` 恢复 1.0 几何）。

## 零变化 / 豁免声明

- 1.0 字号下 EntryRow 几何不变（`EntryRowReadabilityTest` 通过；`entryrow-value-1.0-en.png`）。
- B1 在 1.0 仅可能让原本静默裁切处显示省略号（规范要求，非布局变化）；其余布局零变化。
- B3 LTR 几何零变化。
- 豁免仅 B1 的 14 处（2 Glance 系统限制 + 12 测量）。

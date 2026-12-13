# 30 · I 轮（UI/交互全量修复 + G 轮偏差 + 内核 1.14.9）执行记录

> 任务书：UI/交互全量修复 + G 轮偏差 + sing-box 1.14.9 内核同步（2026-12-13 最终版）。
> 基线 `d9679c5`（0.9.41 已发版）。I1–I6 与 I3 残项已并入 main（`568b1d26`，PR #104）；I5 TextButton 在 `fix/i5-textbutton`。
> **不发版、不改版本号。** 已落地项勿重做，剩余按 I 号顺序做。
> 注：任务书引用的 `starveil-ui-audit-20261213/REPORT.md` 与 11 场景原型在本机不存在，本轮按任务书正文执行；如后续补档，规格以原型为准、裁决以任务书为准。

## 下一次会话从这里开始（I6 残项 + I7）

```
仓库 /root/Starveil。main 已含 I1–I6 与 I3 残项；I5 TextButton 在 PR（fix/i5-textbutton）。
下一步：
1. 合并 TextButton PR（若已合并则跳过）。
2. I6 P3：T3 body 上限复核+单测、单测补口（chips 截断、搜索索引、用量三态）。
3. I7 单独分支 feat/kernel-1.14.9（fork replay 6 补丁、三 ABI 构建与体积对比、回归清单）。
每项独立 commit，message 写项号；编译+单测+checkTranslations 后推分支等 CI。
全部完成前不发版（最新 tag v0.9.42）。
```

## I5 任务书原文（起手依据）

> 摘自任务书 §6 与 §1 相关裁定，逐字保留；实现时以本节为准。

### §6 I5 跨页系统

1. 按钮标尺全 App 落地（裁定 5）：三套系统合一，confirm 主样式用在主操作；MatcherTile 与 Segmented 同为单选同高；segmented 选中不加粗致跳动。
2. TextAction 组件抽取，文字链触摸区全 ≥48dp；开关行整行 toggleable（去广告/市场/自建等全部）。
3. 状态过渡：模式圆点滑动、规则重排 animateItem、行高变化动画、复制变勾；全 App 轻震动（切换/确认类，减动效门控）。
4. 边距统一：页边距 24 一档、顶栏标题对齐、分隔线 inset 对文字左缘。
5. 失败提示纪律：持续状态只留卡内，snackbar 只在刚失败时发一次。

### §1 相关裁定

- **裁定 5（按钮一把尺）**：主 52dp 实心 confirm + 15sp / 次 48dp 描边 / 文字链触摸区 48dp / chip 视觉 36 触摸扩 48 / 半宽按钮圆角 14–16。层级靠填充不靠大小差；同一级全 App 同高同圆角。备份导出/恢复改列表行，点行进弹层（导出设口令、恢复选文件 + 口令 + 覆盖警告确认）。
- **裁定 7（复制反馈统一）**：inline 图标变勾 1.5s，不弹 Snackbar，不静默。

### §10 验收对应

- 真机清单：按钮标尺、文字链好点。
- 必补单测不直接涉及 I5；改动触及的模块按常规跑单测 + `checkTranslations`。

## 已落地

| 项 | 提交 | 结果 |
|---|---|---|
| **I1-1** | `c7b88f6` | 流量行整组居中、两列 148dp；速率 tnum 固定槽、单位固定宽（变化位移≈0）；累计第二层居中降灰；补「下行/上行」 |
| **I1-2** | `c7b88f6` | chips：1 个满宽 48dp、2 个平分；名按实宽中间省略（乘 fontScale）；延迟固定右端；0 个不渲染 |
| **I1-3** | `ba2e0ad` | 用量三态：total>0 剩余+预测；total=0「无限制」（解析器保留 0）；无配额显示今日已用（每日读数差分）+「服务商未返回配额」；expire=0 视为无到期；「未提供配额」全删；耗尽判定排除 total=0 |
| **I1-4** | `d5737dc` | 圆环 19 个 PowerState 各有状态词（不再全显「未连接」）；读屏=状态+实际动作（8 种 action 短语）；WAIT 态圆环不可点（去假可点） |
| **I1-5** | `c7b88f6` + `d9baec4` | 会话磁贴未连接不再标「已连接」（改「Session/会话」）；顶栏标题对齐 24dp 页边距；底栏 tab 0.97 按压反馈（无水波纹）；连接页 Snackbar 改用 `StarveilSnackbarHost` |
| **I2-1（部分）** | `d446ffa` | 节点页不再主动读剪贴板、删页内横幅及其 VM 流/哈希；剪贴板只在导入面板打开时读；面板描述只显示订阅 host（原有）。**剩余**：hash 持久化跨进程只提示一次；导入结果行「已导入·查看」 |
| **I2-6（搜索）** | `dac7b81` | 搜索匹配协议 / 国家 / 分组名（分组名由调用方传入），新增单测；**剩余**：空态带清除、测速三处统一、详情地址复制变勾、切换弹层选中标记/按需搜索、收藏星标可发现 |
| **I2-1** | `860392c` | 导入面板不关：订阅/链接导入都有「已导入·查看」结果行；剪贴板卡片按 SHA-256 持久化只提示一次；importing 有 UI；扫码被拒可去系统设置、相册无码有提示 |
| **I2-2** | `6612f19` | 同名节点后缀（端口/协议/序号）真正传给 NodeCard；Auto 自动模式不再说「尚未选中节点」；点按 Auto 总有「已自动选择 X」反馈 |
| **I2-3** | `58f62b9` | 分组 tab 34dp 视觉 + 48dp 触摸；分组 ⋮ 与 SmallAction 48dp 触摸；搜索清除/漏斗 48dp |
| **I2-4** | `fe8990a` | 数字字段数字键盘（端口/MTU/Mbps/alter id）；密码掩码；传输 chip 行可滚；「基本」标题去重；校验时机原本就是保存时，高级区错误原本就会展开并聚焦 |
| **I2-5** | `32feef4` | 切换弹层延迟 pill 不再压掉选中勾；搜索 >8 行才出现；详情地址复制变勾；搜索空态「清除搜索」；收藏星标常显（空心/实心） |
| **I3-1** | `fb8b541` | 规则页首帧三卡骨架，不再先渲染默认预设/空规则 |
| **I3-2** | `89bc077` | 规则集失效时模式卡明示「未生效」且三行都不选中 |
| **I3-3** | `c857185` | 计数改「已配置」；减失败包、加站点锁（每条 1 个 reject）；**分应用未计入（规则页无该仓库），待补** |
| **I3-4** | `8f04f79` | 删除失败 snackbar（进页复弹且与卡内红字双发），失败只在卡内 |
| **I3-5** | `bd1d21b` | 分应用页 24 边距对齐、选节点弹窗文案改「搜索节点」、已配置计数用全量路由 |
| **I3-7** | `223dae1` | 规则编辑器区分新建/加载中/已删除，加载中禁保存；域名保存转小写；返回有脏数据确认 |
| **I3-8** | `ebafb68` | 站点锁可编辑（原地更新、保持顺序）；预设 chip 选中态按已含目标集判断 |
| **I3-9** | `f8a9fba` | 流向明细行去掉空 handler 的假可点 |
| **I4-1** | `208e028` | 日志/DNS 顶栏动作每帧重注册（不再首帧空列表永久禁用）；DNS「已复制」1.5s 复位 |
| **I4-2（部分）** | `673e4f7` | 备份升独立组：组标题 + 两行（导出/恢复）+ 组脚注，删卡内重复标题；**间距 token 化未做** |
| **I4-4（部分）** | `38a93a3` | Hub 五条分隔线 inset 对文字左缘（68dp）；导出忙碌态「正在生成诊断包…」；**保活/语言行边距未核查** |
| **I4-5（部分）** | `b199400` | 关于页内核版本去掉硬编码 1.14.8，未知显示「—」；**隐私文案未核对** |
| **I4-7（部分）** | `e840cf0` + `563f739` | 连接行关闭槽常驻不跳高；日志滚离顶部时按新增条数保持阅读位；场景 Sheet 加拖拽柄；Wi-Fi chip 不再「选中但禁用」 |
| **I4-6（部分）** | `a5ba952` | Doctor 复制报告：48dp 触摸 + 1.5s「已复制」+ 勾；**服务中文枚举/旧结果时间/五卡组标题未做** |
| **I6-1** | `3f7f53d` | 诊断包 secrets 改用 `Profile.secretValues()`（含 UUID/密码/私钥），新增 VLESS/Trojan/WireGuard 单测 |
| **I4-6（续）** | `43de69a` | 服务状态八态中英枚举（不再打印 AVAILABLE/DISALLOWED_ISP）；结果行标「检测于 HH:mm」 |
| **I4-4（续）** | `674c857` | 语言行补左右内边距；保活页 24dp 页边距 |
| **I5-1** | `0351007` + `160385d` | 主按钮 52dp + 15sp 新 token；次 48dp；半宽按钮 15dp 圆角（规则编辑器先行）；Segmented 与 MatcherTile 同为 48dp；选中不再加粗；设置文字链 48dp |
| **I5-2** | `1c3bd7c` | 去广告 / 市场包 / 自建规则三处开关行整行可切换 |
| **I5-3（部分）** | `70d8b73` | 所有 StarveilSwitch 轻震动（确认/关闭，减动效门控）；**模式圆点滑动、animateItem、行高动画、行点击震动未做** |
| **I5-2（续）** | `9d09aaa` + `1643094` | `StarveilTextAction`（48dp 触摸）新增；设置 LinkText、规则编辑/删除/查看全部/锁增删改、首页诊断入口、Doctor 展开与泄漏检查、规则命中重置全部迁移；顺带删掉无调用的新手卡 |
| **I5-3（续）** | 本次提交 | 预设圆点缩放淡入（减动效门控）；规则卡 `animateContentSize`；预设行/规则行点击轻震动 |
| **I6-1（续）** | `4cbd3eb` + `d5bc618` | 延迟分档统一（`LatencyGrade` + `latencyColor`，首页/弹层/节点卡同色，不可靠快读不当绿）；设置搜索索引随拆组拆分（DNS/重连/隐私各自可搜，空结果判定同步） |
| **I6-2（部分）** | `1ca4c3f` + `b476d77` | 节点菜单每行补图标、去掉重复的「Manage」标题；出口地区不再拿节点国家冒充（无出口 IP GeoIP 时显示无地区） |
| **I4-2/4-5** | `4d910f3` + `bb43dba` | 卡间距 token（12/40）；隐私页按实际出站/权限/开关位置改写（出口探测、时钟、规则集版本、更新检查、Sentry；相机/位置权限；设置→隐私） |
| **I4-3（续）** | `bbbb325` | 规则页副标题严版：更多三入口（市场/按应用/生效计数）各成一卡、56dp 单行、值右置、说明入卡内脚注；市场规则包行零副标题 56dp；Block ads 脚注移出行外（修 `bb7b149` 把它塞进 Row 的错位） |
| **I5-3（续）** | `5727edd` | 规则重排 `animateBounds`（LookaheadScope，行与分隔线带 key；不拆 LazyColumn，保住一卡一组） |
| **I5-4（续）** | `12d8ec4` | 边距 24 全页 sweep：场景列表 16→24、编辑器表单/保存栏 16→24、隐私 16→24、分应用卡片 0→24（文字 16→24） |
| **I6-P1** | `4bd8245` | CHANGELOG `[Unreleased]` 补齐 0.9.42 之后全部改动；删「首页不滚」「呼吸环」两条过期描述 |
| **I6-P2（批）** | `f086517`…`43d0edc` | Doctor 不把自家隧道当别的 VPN（`EnvironmentSignals.ownTunnelActive`）；诊断尾无内容不显「Show all 0」、无规则时不谎称全部命中；规则三卡组标题（Mode/Rule sets/More settings）；去广告双层文案区分；连接行压 2 层 |
| **I6-P3（批）** | `a514cb3` + `a06e949` + `43d0edc` | 编辑器全字段 trim（SNI/指纹/shortId/传输 path/host/service）+ obfsType 闭集；CI actions 升版（checkout v7 / setup-java v6 / setup-android v4 / upload-artifact v7 / gh-release v3；setup-gradle 留 v5 避开 v6 商业许可） |
| **I6-P2（Doctor 文案）** | 本次提交 | findings/remedies/severity 全部按稳定 id 进 string resource（EN/繁中/简中）；`Finding.args` 承载分钟/状态码/host/数量；报告正文仍为英文，不受 UI 语言影响；`doctor_clean` 语法改为 “No problems found.” |
| **I6-P2（MANUAL）** | 本次提交 | MANUAL 建议从灰色正文改成独立条目：`TO DO` 标签 + 建议文本，与严重度标签同字体，不再读成 cause 的续句 |
| **I6-P2（Auto 行）** | 本次提交 | 新增 `StarveilAutoRow`（core/ui）：bolt 圆标 + 标题/副标题 + 选中徽标；首页 picker 与节点页 AutoCard 共用，删除节点页无调用的旧 `AutoRow` |
| **I6-P3（死代码）** | 本次提交 | 删除 FontScale（枚举 + prefs 读写 + 5 处导入）、ExitRow、UsageBanner/forecastLine/formatBytes、NewSceneDialog、StarveilInnerCard 文档引用；ConnectionCore 改用 `LocalAnimationsEnabled`，不再自己开第二个 ContentObserver；按符号扫描删除 223 处未用 import、11 个随之失去引用的字符串；`lintDebug` 0 errors（108 条既有 warning） |
| **I3 残项** | 本次提交 | 分应用路由计入「已配置」（含「自建」份额，补单测）；场景激活标记补最后应用时间（`SceneApplyState.lastAppliedAtMs`）；市场包行显示 Block/Proxy 动作，五个包逐项核对 |
| **I5-1（TextButton）** | 本次提交 | 新增 `StarveilTextButton`（48dp 触摸、label 字、accent/ink2 内容色）；全 App 56 处 M3 `TextButton` 全部迁移，M3 导入清零 |

单测：`:core:model`（含 0 语义新例）、`:feature:dashboard`、`:app`、`:feature:settings` 全绿；`checkTranslations` 1023 条全翻译。

## 任务书 §7 原文（I6 P1/P2/P3，便于交接）

> P1：①诊断包 secrets 走统一 `secretValues()` 含节点密码/UUID，补单测断言 bundle 不含密码；②CHANGELOG 修订（补 G7/G8、删活环/首页不滚/copy(fontSize) 过期条目，docs/26/27/02 对齐）；③设置搜索索引与拆组同步（DNS/隐私等可搜）；④延迟 pill 可用率全处同一分档函数（节点页/弹层/首页同色）。
> P2：Doctor 文案 string resource 中英、MANUAL 显条目、环境扫描不误报自家隧道；去广告双层文案区分；出口地区名实相符（不拿节点国家冒充）、LAST 灰显；节点菜单标题去重补图标；连接行压 2 层；Auto 行组件共用；规则三卡分组标题；诊断零命中 Top5 或 docs 注明裁定。
> P3：死代码清理（FontScale、ExitRow、UsageBanner、BeginnerCard、AutoRow、NewSceneDialog、StarveilInnerCard、ConnectionCore 双观察者、未用 import 约 215 处，lint 干净）；编辑器 trim 全覆盖、obfsType 闭集；T3 body 上限复核+单测；单测补口（chips 截断、搜索索引、用量三态）；CI actions 升版消 Node20 弃用。

**诊断零命中裁定**：保留「全部列出 + 折叠」形态，不做 Top5——该段默认折叠，展开即是要看全量；只修了「Show all 0」与无规则时的假命题。已按任务书允许的「docs 注明裁定」处理。

## 剩余（按 I 号）

| 项 | 要点（详任务书） |
|---|---|

| **I3 残项** | 无（分应用计数、场景生效时间、市场动作标签已补） |
| **I4 残项** | 无（副标题严版已补到规则页更多卡与市场弹层；其余 I4 项已完成） |
| **I5 残项** | 无（TextButton 类控件已并入按钮标尺；失败提示纪律已核查） |
| **I6 残项** | P3：T3 body 上限复核+单测、单测补口（chips 截断、搜索索引、用量三态）。P1、P2 与 P3 死代码已落地 |
| **I7** | sing-box 1.14.9 未开工（fork replay 6 补丁、内核指针/watcher、三 ABI 体积对比、回归清单） |

## 已知偏差

- I1-4：任务书写「18 种 PowerFace」，枚举实为 19 个 PowerState，按 19 全覆盖。
- I1-4 状态词为直译短词（如「门户拦截」「配额用尽」），未逐条找用户裁定文案；如原型有指定措辞，仅需改字符串。
- I1-5 Snackbar 统一了宿主组件；「位置全 App 一致」的精确坐标（与底栏距离）未逐页测量。
- 任务书附档（审计报告、原型 11 场景）本机缺失，见文件头注。

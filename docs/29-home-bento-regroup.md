# 29 · 首页错落磁贴 + 拆组 + 砍字号（2026-12-12 G 轮）执行记录

> 基线 `27468c1`。分支 `feat/home-bento-regroup`。本文件是接续书：**已落地项勿重做**，剩余项按 G 号顺序做。上下文在此处收尾。

## 已落地（每项一个 commit）

| 项 | 提交 | 结果 |
|---|---|---|
| **G1** | `16799d7` | 首页四磁贴（当前节点 2/3 + 订阅用量 1/3；时长 1/3 + 出口 IP 2/3）+ 最近 chips（≤2、单行、不换行）+ 紧凑流量行。IP 17→12sp 自适应 + 中间省略 + 点按复制（toast）；节点名同规则；IPv6 压缩；五态同高；磁贴统一 card 面 + 24dp 圆角（`StarveilShapes.tile`）。纯函数（middleEllipsis / compressIpv6 / ipFontSizeSp / formatSessionDuration）带单测 |
| **G2** | `0f9237e` | 规则页拆「模式 / 规则集 / 更多 / 最近流向 / 自建规则 / 站点锁定」六卡；删新手卡、生效规则明细、「展开全部」；局域网降模式组脚注；`EntryRow` 支持无箭头 |
| **G3** | `d8168fb` | 删字号三档（控件 + FontScale 读取 + theme 倍率 + key 重建），跟随系统 fontScale；设置拆组：外观 / 通用(语言下移) / 连接(KS 独立卡) / 重连(行 56 三开关) / DNS(指标开关自诊断页迁入) / 后台(只留保活，分应用入口删) / 备份 / 订阅更新 / 本地 API(令牌掩码 + 显示/隐藏) / 隐私(崩溃开关 + 政策入口)；繁体语言摘要错显简体已修；onOpenPrivacy 已激活 |
| **G4** | `8066109` | 顶栏月亮全删（外观只在设置页）；切换弹层副标题改真话；节点菜单分组小标题（行高本就是 56，未改）；Hub 设置置顶；语言页裸行收卡；保活三卡合一；关于页拆两卡 + 隐私图标去重 |

本地全量 `testDebugUnitTest`、`checkTranslations` 通过（51 strings 新增均已三语）。

## 剩余（按号做，勿重做上面）

| 项 | 要点 |
|---|---|
| G1 收尾 | DashboardScreen 旧组件（ConnectionCard/ExitZone/RecentCard/SpeedSection/ExitDetailsDialog 等约 700 行）已不可达，删（可并入 G6）；真机验收：连/断零位移、IPv6 长地址、超长节点名、最近 0/1/2/3、深色模式阶梯、1.3 字号 |
| G2 收尾 | 模式组加场景生效感知提示（需 RulesViewModel 接场景状态）；去广告与市场包叠加文案只改了 rules_block_ads_desc 一句；设置搜索索引随拆组拆分（G3 同） |
| G3 收尾 | 系统字号 1.3 下三页不裁切（真机）；存量升级不崩（无迁移，只需回归） |
| G4 收尾 | 节点菜单行补图标；保活/语言/关于真机复核 |
| **G5 P2** | 全部 11 项未做：secondary 入口、脱敏补漏（HOSTNAME `(?i)`/JSON 密码引号/secrets 补差）、Doctor 尾巴（排序/文案资源/MANUAL 可见/环境扫描误报/自动跑一次）、死代码（ConnectionPhase/HEAL_LADDER）、站点锁输入规范化+搜索+编辑+冲突提示、T3 disallowed-isp+地区+bodyPrefix、字阶旁路收口（Profiles 12/13sp、NodePicker 12sp，grep `fontSize =` 零旁路）、骨架镜像、减动效补全（含 WINDOW_ANIMATION_SCALE 门控）、编辑器 trim/obfs、小组件暖瓷色 |
| **G6 P3** | 全部 6 项未做：CHANGELOG/docs 一致性（含 docs/26 VERIFYING、docs/27 编号、docs/02）、探针超时偏差注明、状态语义三修（ENDING 可达性/VPN_LOST 不误标 KS/vpnGranted 刷新）、死代码 lint、测试补强（T5 config 全量 build + GLOBAL_DIRECT 锁优先；T3 并发/体积上限）、CI actions 升版 |
| **G7** | 诊断页重排未做：规则测试置顶、Doctor 吸收泄漏/链式/出口失败、命中 Top5 折叠、服务行 56、页名名实相符 |
| **G8** | 节点页降高（NodeCard 72dp/Auto 56dp/头瘦身/测速入口收敛/用量行下线/延迟 pill 纳入可用率）与编辑器五卡化未做；场景页三组/单次命名/生效标记/删除确认未做；分应用两组未做 |
| **G9** | 选节点统一组件（修锁定 take(8)）、连接列表删延迟列、DNS 日志收敛、日志复制上顶栏、四处导出分工文案 — 未做 |

## 裁决偏差

- G4 节点菜单行高：代码已是 `heightIn(min = 56)`，审计说的 ~90 疑指旧版，未再改。
- G2 局域网行按裁决 12「降模式组脚注」放模式卡脚注，而非规则集卡（任务书 §3 两处表述冲突，取裁决）。
- G2 场景生效提示缺数据源，暂缓（见上）。
- G3 DNS 指标开关选「独立 DNS 卡」（任务书允许二选一）。

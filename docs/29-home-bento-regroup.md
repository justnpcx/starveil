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
| **G5 P2** | 已做 8 项：`6b31310` secondary/WAIT hint；`b3b2b6e` 脱敏（(?i) 主机名 + JSON 凭据，测试）；`G5-3` findings 排序 + MANUAL 可见 + 进页自动跑（文案资源迁移、自家隧道误报未做）；`G5-4` 删 ConnectionPhase/HEAL_LADDER；`G5-5` 锁目标规范化 + 节点搜索 + 重复拒绝（编辑入口未做）；`G5-7` 字阶旁路清零（grep 无 `fontSize = 数字`）；`G5-10` 编辑器统一 trim + obfs 反向半填报错；`G5-11` 小组件暖瓷深浅两套。`G5-6` 已做：新增 `DISALLOWED_ISP`，classify 接 `bodyPrefix`（代理横幅优先于地区句，含 4 例单测）；地区锁页识别落地为 body 判定。`G5-8` 已做：骨架补搜索框占位、Auto 70dp、节点卡 126dp。`G5-9` 已做：`WINDOW_ANIMATION_SCALE` 纳入观察；chart shimmer、节点页刷新旋转、状态点变色、扫码框 alpha、编辑器展开全部走 `LocalAnimationsEnabled` 门控。**G5 完成**。；服务清单可配置本轮不做（默认四站点硬编码，docs 注明） |
| **G6 P3** | 全部 6 项未做：CHANGELOG/docs 一致性（含 docs/26 VERIFYING、docs/27 编号、docs/02）、探针超时偏差注明、状态语义三修（ENDING 可达性/VPN_LOST 不误标 KS/vpnGranted 刷新）、死代码 lint、测试补强（T5 config 全量 build + GLOBAL_DIRECT 锁优先；T3 并发/体积上限）、CI actions 升版 |
| **G7** | 诊断页重排未做：规则测试置顶、Doctor 吸收泄漏/链式/出口失败、命中 Top5 折叠、服务行 56、页名名实相符 |
| **G8** | 节点页降高（NodeCard 72dp/Auto 56dp/头瘦身/测速入口收敛/用量行下线/延迟 pill 纳入可用率）与编辑器五卡化未做；场景页三组/单次命名/生效标记/删除确认未做；分应用两组未做 |
| **G9** | 选节点统一组件（修锁定 take(8)）、连接列表删延迟列、DNS 日志收敛、日志复制上顶栏、四处导出分工文案 — 未做 |

## 裁决偏差

- G4 节点菜单行高：代码已是 `heightIn(min = 56)`，审计说的 ~90 疑指旧版，未再改。
- G2 局域网行按裁决 12「降模式组脚注」放模式卡脚注，而非规则集卡（任务书 §3 两处表述冲突，取裁决）。
- G2 场景生效提示缺数据源，暂缓（见上）。
- G3 DNS 指标开关选「独立 DNS 卡」（任务书允许二选一）。

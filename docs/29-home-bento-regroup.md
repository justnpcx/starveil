# 29 · 首页错落磁贴 + 拆组 + 砍字号（2026-12-12 G 轮）执行记录

> 基线 `27468c1`。分支 `feat/home-bento-regroup`。本文件是接续书：**已落地项勿重做**，剩余项按 G 号顺序做。

## 已落地

| 项 | 提交 | 结果 |
|---|---|---|
| **G1** | `16799d7` | 首页四磁贴 + 最近 chips（≤2、单行）+ 紧凑流量行；IP/节点名单行中间省略、IP 17→12sp 自适应、点按复制、IPv6 压缩、五态同高；纯函数单测 10 例 |
| **G2** | `0f9237e` | 规则页拆六卡；删新手卡/生效明细/展开全部；局域网降脚注 |
| **G3** | `d8168fb` | 删字号三档（跟随系统 fontScale）；设置拆 10 组；DNS 开关迁入；令牌掩码；隐私卡；繁体摘要修复 |
| **G4** | `8066109` | 顶栏月亮删除；弹层副标题、节点菜单分组标题、Hub 设置置顶、语言页收卡、保活合一、关于拆卡 |
| **G5-1** | `6b31310` | 圆环 hint 来自 face.primary；secondary「查看诊断」可见可点 |
| **G5-2** | `b3b2b6e` | 脱敏：主机名大小写（末段仍小写）、JSON 凭据成对替换；单测 |
| **G5-3** | 已提交 | Doctor findings 按严重度排序、MANUAL 建议可见、进页自动跑一次 |
| **G5-4** | 已提交 | 删 `ConnectionPhase`/`phase()`/`HealStep`/`HEAL_LADDER` 及测试 |
| **G5-5** | 已提交 | 锁目标规范化 + 裸 IP/重复拒绝 + 节点搜索（去 take(8)） |
| **G5-6** | `ec506bf` | `DISALLOWED_ISP` + `bodyPrefix` 分类（代理横幅优先于地区句）；4 例单测 |
| **G5-7** | `c33d785` | 字阶旁路清零（`fontSize = 数字` 零结果） |
| **G5-8** | `0442a08` | 骨架补搜索框、Auto 70dp、节点卡 126dp |
| **G5-9** | `c647e95` | 观察 `WINDOW_ANIMATION_SCALE`；shimmer/旋转/状态点/扫码/编辑器全部门控 |
| **G5-10** | 已提交 | 编辑器统一 trim + obfs 反向半填报错 |
| **G5-11** | `7bfd3ea` + lint 修复 | 小组件暖瓷深浅两套 |

全量 `testDebugUnitTest`、`checkTranslations`（959 strings）、`lintDebug` 通过。

## 剩余

| 项 | 要点 |
|---|---|
| **G6 P3** | 1) CHANGELOG Unreleased 重写（删活环/五态同高/copy(fontSize) 虚报，补 T1–T5、F 轮、G 轮）；docs/26 计数与 VERIFYING 对齐；docs/27 标题/编号；docs/02 逐条；过期头注释（NavBar/Segmented/Background；ConnectionCore 不重做） 2) ExitProbe 5s×3 与任务书 10s 的偏差在 docs/26 注明 3) 状态语义三修：ENDING 可达性（不可达则删）、VPN_LOST 不误标 KS、vpnGranted 随状态刷新 4) 死代码 lint：未用 import、Motion 死常量、StarveilInnerCard、appeared、ConnectionCore 双观察者；另删 DashboardScreen 旧卡片组件约 700 行 5) 测试补强：T5 config 全量 build + 用户直连规则 + GLOBAL_DIRECT 锁优先；T3 并发/体上限 6) CI actions 升版消 Node20 warning |
| **G7** | 诊断页重排：规则测试置顶、Doctor 吸收泄漏/链式/出口失败、命中 Top5 折叠、服务行 56、页名名实相符 |
| **G8** | 节点页降高（NodeCard 72/Auto 56/头瘦身/测速收敛/用量行下线/延迟 pill 纳入可用率）、编辑器五卡化、场景页三组+单次命名+生效标记+删除确认、分应用两组 |
| **G9** | 选节点统一组件（锁定 take(8) 已去）、连接列表删延迟列、DNS 日志收敛、日志复制上顶栏、四处导出分工文案 |
| 真机 | 360×800 零滚动、IPv6 长地址、超长节点名、最近 0/1/2/3、连/断零位移、深色阶梯、1.3 字号、拆组后无超屏、弹层行高 |

## 已知偏差

- G2 局域网行放「模式」卡脚注（裁决 12 与 §3 表述冲突，取裁决）；场景生效提示缺数据源暂缓；设置/规则搜索索引未随拆组拆分。
- G3 DNS 开关选独立 DNS 卡（允许二选一）。
- G4 节点菜单行高现状已 56dp（`heightIn(min=56)`）。
- G5-3 文案资源化（中英 string resource）与「自家隧道时环境扫描误报」未做；G5-5 锁编辑入口未做；服务清单可配置本轮不做。
- G5-11 小组件按 lint 要求用 `@SuppressLint("LocalContextConfigurationRead")`（Glance 无 LocalConfiguration）。

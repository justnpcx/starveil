# 29 · 首页错落磁贴 + 拆组 + 砍字号（2026-12-12 G 轮）执行记录

> 基线 `27468c1`。分支 `feat/home-bento-regroup`。本文件是接续书：**已落地项勿重做**，剩余项按 G 号顺序做。

## 下一次会话从这里开始（G9 首页弹层）

> 复制下面这段给新会话即可，不需要重读任务书。

```
仓库 /root/Starveil，分支 feat/home-bento-regroup（PR #87，基线 main 27468c1）。
继续 G9 第 1 项：首页切换弹层接入 NodeChoiceList。
1. 给 core/ui/components/NodeChoiceList.kt 加四个可选槽：
   auto: (@Composable () -> Unit)?、recent: List<Profile>、
   groups: List<ProxyGroup>、trailing: (@Composable (Profile) -> Unit)?。
   组件内搜索、行、选中标记、空态保持现有行为。
2. 用组件替换 feature/dashboard/.../NodePickerSheet.kt 的 PickerContent 主体
   （Auto 行、最近段、分组段、未分组段、延迟 pill 全部保留）；
   删除弹层自带的 PickerSearch 与 searching 分支。
3. 场景目标列表同样接入（用 header 槽保留「保持当前」）。
4. 编译 + :feature:dashboard/:feature:rules 单测 + checkTranslations，
   提交信息写 G9，推分支，等 CI 绿。
已完成项见下方「已落地」，勿重做。
```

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
| **G6 P3** | 已做：2) 探针预算注明（`4bdff81`）3) 状态三修（`G6-3`）4) 死代码（`54e7985`：19 个旧组件、StarveilInnerCard、4 个 Motion 常量、appeared）5) 测试补强（`8b27c76`：锁序全量 build + 并发上限）6) CI Node24（`451e802`）1) 文档：docs/26 状态表与计数、docs/27 标题编号已修；CHANGELOG Unreleased 已含 F/G 轮，T1–T5 属 0.9.29–0.9.36 历史版本未重复列；docs/02 抽查一致。docs/02 已逐条核对并修正（tile 24dp、numHero 停用、首页可滚、减动效清单、深色 standby/ringOff）；`ConnectionCore` 无重复观察者。**G6 完成** |
| **G7** | **已做**：规则测试卡置顶（输入第一屏）；Doctor 吸收泄漏/链式/出口失败，findings 默认 3 条可展开；服务结果行 56dp；命中零命中/未映射折叠；DNS 卡只剩入口行（开关在设置）。真机视觉待验 |
| **G8** | 节点页已降高：NodeCard 两行 72dp（删 caption）、Auto 56dp、骨架同步、用量行下线、延迟 pill 纳入可用率（POOR 不显绿）。测速入口已收敛（顶栏「全部测速」为唯一主入口，单测在节点菜单弹层，组/分区/卡内 pill 三处按钮删除）。编辑器已卡片化（快速填充/基本/链式/协议/安全/传输六卡，安全与传输仍在折叠内）。WireGuard 已拆「本机 / 对端」两卡。场景页已做：Sheet 三组（触发/动作/节点）、新建直接进 Sheet 只问一次名字、列表生效标记（SceneApplyState.lastSceneId 轮询）、删除二次确认。分应用页已分「已配置 / 全部应用」两组，行入卡 56dp，弹窗统一 card 面 + dialog 圆角。**G8 完成** |
| **G9** | 已做：新增 `NodeChoiceList`（搜索 + 行 + 选中标记），站点锁弹层与分应用弹窗共用；锁的 take(8) 已去。**剩余（下一会话从这里接）**：
1. 首页切换弹层接入 `NodeChoiceList`——它比锁/分应用多四样东西：Auto 行、最近节点段、分组段、行尾延迟。先给组件加 `auto: (@Composable ()->Unit)?`、`recent: List<Profile>`、`groups: List<ProxyGroup>`、`trailing: (@Composable (Profile)->Unit)?` 四个可选槽，再把 `NodePickerSheet` 的 LazyColumn 主体换掉；弹层自身的搜索字段删除（组件内已有）。
2. 场景目标列表同样接入（保留「保持当前」作为 header 槽）。
3. 连接列表删延迟列；DNS 日志去刷新按钮；日志复制上顶栏；四处导出分工文案。 |
| 真机 | 360×800 零滚动、IPv6 长地址、超长节点名、最近 0/1/2/3、连/断零位移、深色阶梯、1.3 字号、拆组后无超屏、弹层行高 |

## 已知偏差

- G2 局域网行放「模式」卡脚注（裁决 12 与 §3 表述冲突，取裁决）；场景生效提示缺数据源暂缓；设置/规则搜索索引未随拆组拆分。
- G3 DNS 开关选独立 DNS 卡（允许二选一）。
- G4 节点菜单行高现状已 56dp（`heightIn(min=56)`）。
- G5-3 文案资源化（中英 string resource）与「自家隧道时环境扫描误报」未做；G5-5 锁编辑入口未做；服务清单可配置本轮不做。
- G5-11 小组件按 lint 要求用 `@SuppressLint("LocalContextConfigurationRead")`（Glance 无 LocalConfiguration）。

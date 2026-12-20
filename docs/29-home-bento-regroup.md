# 29 · 首页错落磁贴 + 拆组 + 砍字号（2026-12-12 G 轮）执行记录

> 基线 `27468c1`。分支 `feat/home-bento-regroup`。本文件是接续书：**已落地项勿重做**，剩余项按 G 号顺序做。

## 下一次会话从这里开始（G 轮已完成）

G1–G9 已全部落地，PR #87 等 CI 绿后由用户决定合并。下一步：

1. 合并 PR #87（需用户确认），然后按发版流程出包。
2. 真机验证（见下表「真机」行）：360×800 零滚动、IPv6、超长节点名、最近 0/1/2/3、连/断零位移、深色阶梯、1.3 字号、拆组后无超屏、弹层行高、日志页顶栏复制、DNS 日志页无刷新按钮。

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
| **G9** | 已做：`NodeChoiceList`（搜索 + 行 + 选中标记 + `header`/`leading`/`trailing` 槽）被首页切换弹层、站点锁、分应用、场景目标四处共用；锁的 take(8) 已去；场景目标把「保持当前」与分组固定在 header（搜索时仍可见），节点行用左置单选与上方预设一致；弹层自带搜索与死代码 `PickerSearch` 已删。连接列表删掉延迟列及表下注释，同时移除 ViewModel 里已无消费方的延迟订阅（含 `NodeHealthRepository` 注入）。DNS 日志删掉刷新按钮（页面本就每 2 秒自动刷新）及对应字符串；日志复制入口移到 shell 顶栏；四处导出改名分工：完整诊断包 / 自检报告 / 可见日志 / DNS 日志，两个预览弹窗的确认键也写明范围。**G9 完成** |
| 真机 | 360×800 零滚动、IPv6 长地址、超长节点名、最近 0/1/2/3、连/断零位移、深色阶梯、1.3 字号、拆组后无超屏、弹层行高 |

## 已知偏差

- G2 局域网行放「模式」卡脚注（裁决 12 与 §3 表述冲突，取裁决）；场景生效提示缺数据源暂缓；设置/规则搜索索引未随拆组拆分。
- G3 DNS 开关选独立 DNS 卡（允许二选一）。
- G4 节点菜单行高现状已 56dp（`heightIn(min=56)`）。
- G5-3 文案资源化（中英 string resource）与「自家隧道时环境扫描误报」未做；G5-5 锁编辑入口未做；服务清单可配置本轮不做。
- G5-11 小组件按 lint 要求用 `@SuppressLint("LocalContextConfigurationRead")`（Glance 无 LocalConfiguration）。


---

## Z7 首页层级弱化（2026-12-20，分支 `feat/home-z7`）

> 基线 `6c0ea2ea`（v1.0.6）。不新增版本号、不打 tag；本轮并入订阅刷新丢目标 bug 修复。

### 结构

- **四页标题统一**：`StarveilShell` 对 `dashboard / profiles / rules / hub` 四个页签使用 `StarveilType.tabTitle`（28sp Bold、左缘 x=16、`topBarHeight=56dp`）；二级页保持 `pageTitle` 22sp SemiBold；首页品牌字标移除。
- **圆环**：`ConnectionCoreGeometry.diameterDp` 212→200，固定足迹 249×240，环区 240；三态等高；已连接呼吸微光振幅封顶 8%，双向速率弧对数映射 0–180°、死区 <1 KB/s、tween 1000ms（stats 轮询 1000ms）；连接中弧 sweep 110°；环语义 `liveRegion=Polite`。
- **面板**：`NodeCard / SubscriptionCard / HistoryPair / CompactTrafficRow` 收进单张 sunken 卡 `HomeDataPanel`（328×232、圆角 28、无投影、左右 14 / 上下 18）；三行 64/80/52 行间零间隙，发丝线 x=62→314；六线 14/62/164/178/226/314。
- **节点行**：旗 32、名 16sp Bold、副行 11.5sp、右速率 `↓ x ↑ y` 12.5sp Mono；pill 宽 50、触摸 50×48；整行点按开弹层、IP 点按复制、pill 重测。
- **订阅/手动来源行**：头行 18（标题 12.5sp 次级色、更新时间 Mono 固定 110 宽、刷新/编辑 48×48 触摸）；下行 38 双半 32dp 圆环；手动态协议图标 + 编辑铅笔复用同一网格。
- **历史行**：52 双列，名 14sp 中段省略保尾，副行 `协议 · 相对时间` 11.5sp，延迟分档色文字、无 pill；空态行高恒定。
- **减动效**：`LocalAnimationsEnabled` 门控呼吸（定格中值）、速率弧 tween、连接中旋转与电源脉冲。

### 订阅刷新身份重映射（§6 扩围）

- 三入口（首页刷新钮、节点页组刷新、6h Worker）共用 `SubscriptionUpdater.update → ProfileRepository.replaceGroupProfiles`。
- 替换层按 `Profile.nodeKey`（`type|server|port|name`；同键多节点用 settings SHA-256 前 6 字节 hex 消歧）建立旧 id → 新 id 映射，事务内整组替换后：
  - 持久化选中目标：`selectedNodeId` 重映射到新 id；身份消失回退整组 `ConnectionTarget.Group(groupId)`；日志 tag `StarveilRemap`。
  - 场景目标：`SceneTarget.Node` 重映射；身份消失 `target = null` 并留日志。
  - 用户字段：`preserveFronts` 按 nodeKey 继承 `favorite / latencyMs / country`。
  - 健康曲线：同一事务内 `UPDATE OR REPLACE latency_samples SET profileId = newId WHERE profileId = oldId`；消失身份样本不迁。
  - 分应用路由：`AppRoute.Node` 重映射；身份消失移除条目回落到隧道默认目标（不回落 Direct，避免绕过隧道）并留日志。
- 单测：`GroupRefreshRemapTest`（含选中组内节点、身份消失回退+日志、选整组不变、重复 nodeKey 消歧、场景目标、收藏/延迟/国家、样本迁移与 PK 冲突替换、分应用路由）。

### 基线与验证

- 新录 `docs/ui-baselines/z7/home/` 21 帧（含未连接/连接中/手动态/长 IPv6/高屏 920/空载无弧/深色/纯黑/字体 1.3/四页标题并列及面板场景），`node-tile-z7.png`；重录 `ring-*.png`；删除旧 `r-round/home/*`、`node-tile.png`、`HomeRGoldenTest.kt`。
- `ContrastTest`：`ink` / `ink2` on `sunken` 三面（light 7.84 / dark 8.37 / black 9.71，ink 更高）均 ≥4.5。
- 真机回归项（七协议通流量、WG 纯 IPv6、断连重连、Wi-Fi↔移动切换、三入口实机刷新）本机无设备，记录为未在真机执行，由 CI 单测与 Robolectric 帧覆盖。

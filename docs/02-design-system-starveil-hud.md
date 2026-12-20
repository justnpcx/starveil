# 02 · 设计系统（Starveil · 暖瓷）

> **本文描述代码，不定义代码。** 有疑问先查本文，本文与代码冲突时以代码为准，并回来更新本文。
> 命名规则：Compose 引用名 = Token 名（如 `StarveilColors.accent`）。**Screen 里不写裸色值、不写裸字号**：`Color(0xFF…)` 只允许出现在 `core/ui/theme/Palette.kt`，`fontSize` 只允许出现在 `Typography.kt`。
>
> 历史：HUD 青蓝辉光（2026-10 前）→ 深空曜黑（0.8.0–0.8.2，被否决）→ 苹果毛玻璃（0.9.x）→ **暖瓷（2026-12-11 起，当前唯一依据）**。毛玻璃时代的 68% 白卡、`#E9EDF2` 底、`#0071E3` 强调色、五套强调色预设均已作废。

---

## 1. 设计语言

**一句话**：暖瓷底、白纸卡、一支星蓝、一个悬浮胶囊；仪表是静的，动作是短的。

| 关键词 | 含义 | 落地 |
|---|---|---|
| **Porcelain（暖瓷）** | 底色不是灰，是纸 | `bg #F4F1EC`，卡 `#FFFDFA`，阴影用暖黑 `#201D19`，不用纯黑 |
| **Slab（板）** | 层次来自面与边，不来自光 | 28dp 圆角卡片 + 双层阴影 + 1dp 顶高光；不发光、不描边渐变 |
| **One accent（一支强调色）** | 强调色是预算 | 只有星蓝；预设色板已删除，存量用户回落星蓝 |
| **Still instrument（静的仪表）** | 圆环是读数，不是动画 | Ø200 渐变环（足迹 249×240，环区 240），常静；连/断只换亮度与颜色 |

三条"不要做"：

1. 不要纯黑：阴影、遮罩一律 `#201D19`；深色页也不是 `#000000`。
2. 不要把强调色当大面积填充：它是线、点、字，以及一个选中填充 `selBg`。
3. 不要卡中套卡；卡内分组只用 `line` 分隔。

---

## 2. 色彩 Token

### 浅色

| Token | 值 | 用途 |
|---|---|---|
| `bg` | `#F4F1EC` | 页面底色 |
| `card` | `#FFFDFA` | 卡片（"纯白"即此值） |
| `raised` | `#FBF8F3` | 卡内抬起面 |
| `sunken` | `#EFEAE2` | 凹槽、搜索框、分段底 |
| `ink` | `#1F1F1F` | 主文字 |
| `ink2` | `#444746` | 次级文字 |
| `line` | `#D8D2C8` | 分隔线、卡边 |
| `accent` | `#0B57D0` | 星蓝：选中、开关、状态点、环 |
| `selBg` / `selInk` | `#DCE7FB` / `#0B57D0` | 选中填充 / 选中文字 |
| `segBg` | `#ECE7E0` | 分段控件底 |
| `err` / `ok` / `warn` | `#B3261E` / `#137333` / `#AC4D00` | 失败 / 健康 / 告警 |
| `standby` / `ringBorder` | `#C46A04` / `#8CBEAA96` | 待机环 / 圆环 1dp 边 |
| `shadowTint` / `scrim` | `#201D19` | 所有阴影与遮罩 |

### 深色

| Token | 值 |
|---|---|
| `bg` / `card` / `raised` / `sunken` | `#121211` / `#1D1C1A` / `#232220` / `#2A2825` |
| `ink` / `ink2` / `line` | `#E6E3DE` / `#C7C3BC` / `#3B3833` |
| `accent` | `#A8C7FA` |
| `selBg` / `selInk` | `#14324F` / `#C2E7FF` |
| `segBg` | `#262421` |
| `err` / `ok` / `warn` | `#F2B8B5` / `#81C995` / `#FFB59E` |
| `standby` / `ringBorder` | `#F2B544` / `#24FFF0DC` |
| `shadowTint` / `scrim` | `#201D19` |

**品牌渐变** `#4A63E0 → #7B4FD0（50%）→ #C04FA8`（`StarveilBrand`）只用于两处：连接圆环（含速率弧）、品牌星。任何按钮、卡片、选中态都不得使用。

### 对比度门槛（`ContrastTest` 断言）

- `ink` / `ink2` 在 `bg` 与 `card` 上 ≥ 4.5:1
- `accent` 作为文字 ≥ 4.5:1；`selInk` 在 `selBg` 上 ≥ 4.5:1
- `err` / `ok` / `warn` 作为文字 ≥ 4.5:1；`standby` 环作为图形 ≥ 3:1
- `line` 不是标记而是发丝线：在 `card` 与 `bg` 上 ≥ 1.3:1（`#D8D2C8` 实测 1.48 / 1.33）

---

## 3. 字阶

无衬线一体，技术标注与数字用系统等宽。不引入衬线、不外置字体。

| Token | 规格 | 用途 |
|---|---|---|
| `display` | Mono Medium 34sp | 速率大数字 |
| `numHero` | Mono Medium 26sp | 旧首页出口大字；G1 起首页改用 `numInline`，此档保留未用 |
| `ringWord` | Bold 26sp | 旧圆环状态词（Z7 起环内改用 `ringStateWord`） |
| `title` | Bold 22sp | 页面标题（旧式） |
| `tabTitle` | Bold 28sp | 四个页签页（首页/节点/规则/更多）共享顶栏标题 |
| `ringStateWord` | ExtraBold 19sp（字距 1.4） | Z7 圆环中心状态词 |
| `pageTitle` | SemiBold 22sp | 二级页顶栏标题（层级低于 `tabTitle`） |
| `headline` | SemiBold 17sp | 卡片标题、行主文 |
| `rowTitle` | SemiBold 14sp | 密集卡内的行名 |
| `body` | 14sp | 正文 |
| `label` | 12.5sp | 副文、说明 |
| `labelSmall` | 11sp | 小标题下的说明 |
| `tech` | Mono 11sp（字距 0.88） | 标签、单位、组标题 |
| `techSmall` | Mono 9.5sp（字距 0.76） | 徽章、计数、端口 |
| `numInline` | Mono Medium 20sp | 行内数字 |
| `log` | Mono 12.5sp | 日志行 |
| `tileHero` / `tileNumber` | Bold 16sp / Mono Bold 16sp tnum | Z7 面板节点名 / 同档数字 |
| `tileTitle` / `tileValue` | SemiBold 14sp / Bold 14sp | Z7 历史节点名 / 订阅主值 |
| `tileBody` / `tileSection` / `tileMono` | 12.5sp / Medium 12.5sp / Mono 12.5sp tnum | Z7 面板副文 / 行标题 / 速率与出口地址 |
| `tileIp` | Mono 13.5sp tnum | Z7 出口 IP 首档（下限 12.5sp） |
| `tileLabel` / `tileMeta` / `tileMetaMono` | 11.5sp / 11.5sp / Mono 11.5sp tnum | Z7 面板次级标签 / 更新时间与历史副行 |

**规则**：字号只从本表取。`copy(fontSize = …)` 在 UI 层为零（`grep` 可验）。

---

## 4. 间距与圆角

- 间距：4 / 8 / 12 / 16 / 24 / 32 dp；页面边距 16dp（`pageMargin = lg`）。
- 底栏高 `dockHeight = 66dp`；页面内容距底栏 `navContentInset = 12dp`。
- 顶栏高 `topBarHeight = 56dp`，四页签标题左缘 x=16。
- Z7 首页呼吸节奏：标题→环 20、环区 240（Ø200 足迹 249×240）、环→面板 28、面板→底栏 44（高屏封顶 64、矮屏先收至 16；850/920 多出的高度进环区，面板恒 232）。
- Z7 数据面板单卡 328×232，圆角 28，内边距左右 14 / 上下 18；三行 64（节点）/ 80（订阅或手动来源）/ 52（历史），行间零间隙，发丝线从 x=62 到 314。六线：14 / 62 / 164 / 178 / 226 / 314。
- 圆角：`card` 28、`tile` 24（旧首页磁贴，Z7 面板改用 `card`）、`dialog` 34、`sheet` 顶部 28、`field` 14、`search` / `chip` 胶囊、`block` 20。

---

## 5. 组件

**底栏（悬浮胶囊）**：66dp 高，左右各 14dp、底 10dp、顶 6dp 露出页面；30dp 圆角，阴影 10dp。四个等宽槽位，选中**只换颜色**——没有滑块、没有缩放、没有字重变化。图标 23dp，标签 12.5sp 常重。

**卡片**：`StarveilCard(tone, block, tile)`。`tone` 只有四种命名面色：`BASE`（card）、`SELECTED`（selBg 55%）、`HIGHLIGHT`（selBg）、`ACCENT`（accentSoft）；`block = true` 用 20dp 圆角，`tile = true` 用 24dp 磁贴圆角。调用方不能传任意颜色或圆角。

**分段控件**：底 `segBg`，选中填充 `selBg` 纯色、文字 `selInk`；宽度与位移不做动画（布局属性，动画会逐帧重排整行）。

**连接圆环**：`ConnectionCoreGeometry.diameterDp = 200`，固定足迹 249×240（左右光晕预留 25、上下各 20，环区 240 不裁切、不撑布局）；环面 1dp 边，品牌渐变只画在环上。连/断靠颜色与亮度区分；已连接有呼吸微光（振幅 8%）与双向速率弧（同轨半径−17、4dp 圆头，下行顺时针/上行逆时针，<1 KB/s 死区归零，对数映射 0–180°，tween 跟随 stats 轮询间隔 1000ms）；连接中沿用 sweep 110° 弧；按下有 0.97 缩放。减动效开启时呼吸定格中值、速率弧跳变、连接中弧不旋转。

**输入框**：`field` 圆角，错误态描边与辅助文字用 `err`。

**对话框 / 弹层**：`dialog` / `sheet` 圆角，遮罩用 `#201D19`。

---

## 6. 四条律（修订后）

1. **底栏是 66dp 悬浮胶囊**，满宽 80dp 的旧律废止；选中只变色。
2. **首页首屏完整**：360×800 标准字号下零滚动、零裁切；内容更高（如修复行出现）时页面可滚到底，绝不裁切。状态槽固定高度，通知出现不推动下方磁贴。
3. **Token 是唯一来源**：暖瓷表签收，旧冷灰表废止；Screen 不写裸值。
4. **节点手势**：点按 = 选中，点 ⋮ = 菜单（⋮ 触摸区 48dp）。长按菜单的旧律废止。

另有两条已定案的形态：

- **圆环是静的**：无绽放、无徽章、无八瓣活曲线；仅保留呼吸微光与双向速率弧。
- **只有星蓝**：五套强调色预设与 Material You 已删除。

---

## 7. 动效

- 状态变化 260ms ease-out；按下 120ms；颜色可以渐变，布局尺寸不渐变。
- 循环仅限两处：连接中的进度弧旋转，以及已连接状态的呼吸微光；速率弧只随速率变化，不做循环装饰。
- **减动效**：读系统动画缩放（`ANIMATOR_DURATION_SCALE` / `TRANSITION_ANIMATION_SCALE` / `WINDOW_ANIMATION_SCALE`，无障碍"移除动画"与开发者选项都写它），并由 `ContentObserver` 观察，不缓存。关闭后：导航、分段、卡片按压、页面切换、首帧入场、骨架微光、健康曲线微光、刷新旋转、状态点变色、扫码框 alpha、编辑器展开全部瞬切；唯一保留的循环是连接中的进度弧。

---

## 8. 禁止事项

- 裸色值、裸字号、裸圆角。
- 卡中套卡。
- 纯黑阴影或遮罩。
- 品牌渐变用于圆环与品牌星之外的任何地方。
- 用 `copy(fontSize = …)` 绕过字阶。
- 新增强调色预设。

---

## 9. 工程约束

- **桌面小组件**（`StarveilWidget`）是 RemoteViews 树，读不到 CompositionLocal：色值按本表解析后写死，并在注释里注明来源。
- **可访问性**：正文 ≥4.5:1，承意图形 ≥3:1，点击域 ≥48dp；动效遵循系统"移除动画"。
- **性能**：页面背景整页只画一次；阴影是原生 elevation；动效 120–260ms，禁止过冲弹簧。

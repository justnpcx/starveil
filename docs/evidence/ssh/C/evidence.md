# C 段证据：终端、中文输入、键栏（flag 关合并）

- 基线 SHA：`1d8e49c4dbc5cfb6e4a77b7909b8f34279e92c93`（B 段 PR #192 合并后的 `origin/main`）
- 分支：`feat/ssh-c`
- 版本：versionName 1.0.15（沿用基线）
- 日期：2026-12-27（UTC）
- flag 状态：提交时 `SSH_FEATURE_ENABLED = false`（`app/src/main/java/com/justnpcx/starveil/SshFeatureFlag.kt:10`）；真机验证使用临时把 flag 置 `true`、debug 加 `applicationIdSuffix = ".spike"` 的验证包（验后还原，见 §0）
- 工作树：`/root/starveil-c`

## 0. 裁定记录与验证环境

### 裁定记录（S0b 门禁）

- **2026-12-27 用户裁定**：以 Fire TV 结果作为 C 段开工门禁；S0b 按 Fire TV（AFTKRT / Android 11 / API 30）+ 搜狗输入法 11.36 真机结果销账（R1–R4 / I1–I5 通过、D1/D3 降级、D2 未测、Compose OFF 对比正常）。C 段据此开工。

### C-1 真机验证环境

- 设备：Fire TV Stick 4K Max（2 代），型号 `AFTKRT`，Android 11 / API 30，Fire OS 8.1.8.6（`RS8186/3977N`）。
- 显示：`wm size 1080x2400` + `wm density 480` 覆盖（物理 3840×2160 / 320dpi），即 **360dp × 800dp，3 px/dp**。
- 系统字号：`settings put system font_scale` 分别设为 **1.0 / 1.3 / 2.0**（终端字号为 dp，按 `dp = sp × fontScale` 换算后固定 13.0dp 不随系统字号缩放）。
- 验证包：`applicationId = com.justnpcx.starveil.spike`（不覆盖正式版 `com.justnpcx.starveil`），`SSH_FEATURE_ENABLED=true` 临时构建；提交前已还原 flag 与 `applicationIdSuffix`。
- 连接 fixture：本机 sshd（Debian 13 LXC，测试用户 `sshprobe`，主机地址在证据中脱敏为 `example.com`）；截图为清屏后的 `sshprobe@docker:~$` 提示符，未包含真实 IP。
- 系统键盘：Fire TV 无手机软键盘，C-1 明确「系统键盘不入对照」，本组截图不含系统键盘。

## 1. 验收逐条对账

### [C-1] 各主题与字号截图、宽度账、2.0 工具条换行

#### 1.1 截图矩阵（`docs/evidence/ssh/C/screenshots/`，共 85 张）

- 3 主题（`dark` / `pureblack` / `light`）× 3 系统字号（`fs1.0` / `fs1.3` / `fs2.0`）× 9 帧：
  - `terminal`、`settings`、`menu`、`font_sheet`（Aa/设置字号同一弹层）、`color_dialog`、`preset_dialog`、`help_1`、`help_2`、`help_3` = 81 张；
- 额外帧：`c1_360dp_fs1.0_dark_terminal_standard.png`（标准预设双开 20 键）、`..._terminal_tmux.png`（tmux 预设双开 20 键）、`..._terminal_minimal.png`（极简预设双开 5 键两页）、`c1_360dp_fs1.0_dark_keepalive.png`（保活页跟随终端配色）= 4 张。
- 命名：`c1_360dp_<fs>_<theme>_<frame>.png`（如 `c1_360dp_fs1.3_pureblack_font_sheet.png`）。
- 说明：仓库内未找到 z57 参考图资源（与 B 段证据 §2-8 一致）；本段按任务书 §设计律 数值逐项对账并产出 360dp 真机截图，未做像素叠加对比。全部帧已确认三套配色整套跟随（顶栏/终端/键栏/设置/弹层/菜单/帮助/保活），无只换终端区的帧。

#### 1.2 C-1 期间发现并修复的问题（真机截图暴露）

1. **帮助页/保活页未跟随终端配色**：原为壳层 App 主题（浅色）且由壳画顶栏；改为终端自有窗口（`ownsWindow` 增加 `ssh/help`、`ssh/keepalive`），新增 `TerminalSubpageTopBar` 自绘顶栏，`ProvideTerminalTheme(host?.colorScheme ?: prefs.colorScheme)` 包裹；路由带可选 `hostUuid` 以取当前主机配色（从主机列表进入时取全局偏好）。`TerminalThemeViewModel` 提供实时 scheme。
2. **设置页 2.0 大字纵向叠字**：`SshValueRow` 值列原无宽度约束，2.0 下把标题挤成每行一字；改为标题/值各 `weight(1f)`、值 `TextAlign.End` + `maxLines=2`，标题恢复正常横排，值右对齐两行省略。
3. **子页顶栏 2.0 标题被硬裁**：`TerminalSubpageTopBar` 标题加 `weight(1f)` + `maxLines=1` + `TextOverflow.Ellipsis`（设置页复用同一顶栏）。
4. **Aa 字号弹层 2.0 丢失「+」按钮**：原值文本无权重，2.0 下占满剩余宽度把右侧按钮挤出；值文本改 `weight(1f)` + 居中，2.0 下 `−` / `+` 均在屏内、数值两行居中显示。

#### 1.3 顶栏与键栏宽度账（1.0，360dp，3 px/dp）

依据 `bounds_fs1.0.txt`（uiautomator 语义树）与截图像素实测（`c1_360dp_fs1.0_dark_terminal_standard.png`，扫描 y=2280 / x=30 / y=1000）：

- 屏幕：1080×2400 px = **360×800 dp**。
- 顶栏行 1：`heightIn(min=64dp)` → **192 px**（y 0–191）；内距 8dp=24px，返回钮 48×48dp=144×144px（圆角 14dp），主机名 17sp/750 单行、副行 12.5sp 单行（单行省略）。
- 工具条（行 2）：单行 `min 56dp` → **168 px**（y 192–359）；内距 8dp/12dp=24/36px，按钮高 40dp=120px，间距 6dp=18px，Aa 宽 44dp=132px，齿轮/⋯ 各 40dp=120px；弹性留白 min 8dp。
- 终端区：容器从 y=360 到 y=2210（1851px=617dp）；左右 padding 8dp=24px、上下 12dp=36px → 终端背景实测 **x=24..1055（1032px=344dp）、y=396..2175（1779px=593dp）= 344×593dp**（与公式可用宽 344dp、行数 floor(593/(1.3×13.03))=35 一致）。
- 键栏（标准预设双开，5 页）：
  - 总高 **63dp=189px**（y=2211..2399）：键行 48dp=144px（y=2211..2354）+ 指示区 15dp=45px（y=2355..2399）；不分页时总高 48dp。
  - 两侧 padding 4dp=12px：左固定 ESC 像素起点 **x=12**（4dp），键宽 102px=34dp、键高 144px=48dp、gap 9px=3dp；ESC/CTRL/^C 起点 12 / 123 / 234（4 / 41 / 78dp），左固定总宽 108dp 止于 x=336。
  - 固定与中间间距 3dp=9px → 中间区起点 **x=345（115dp）**；中间区宽 **501px=167dp = 360−193** ✓。
  - 一页键数 `max(3, floor((167−16)/37)) = 4`；一页宽 `4×37−3 = 145dp = 435px`；页内键起点 345 / 456 / 567 / 678（115 / 152 / 189 / 226dp），下一键露出 789..845 = **57px ≈ 19dp** ✓。
  - 右固定 ↑/↓ 起点 x=855 / 966（285 / 322dp），键宽 34dp、gap 3dp，末键止于 x=1067，右 padding 12px → 1080 ✓；右固定区 71dp（2×34+3）。
  - 指示点：5dp=15px 圆点、gap 5dp=15px、指示区高 15dp=45px；5 页共 5 点，居中。
  - 注：uiautomator 语义 bounds 相对键背景左移 12px（如 ESC `[0,2211][102,2355]`），像素实测与代码布局（padding 4dp 后 ESC 起点 x=12）一致，以上以像素实测为准。
- 1.3 / 2.0 键栏像素/语义 bounds 完全不变（键 102×144px、键行 y=2211..2354、指示区至 2400；见 `bounds_fs1.3.txt` / `bounds_fs2.0.txt`）：键栏与键面为固定 dp，不随系统字号缩放。

#### 1.4 2.0 工具条换行实测

- 1.0：单行，Sessions/Commands 在左，Aa/齿轮/⋯ 在右（工具条总高 56dp=168px）。
- 1.3：溢出换行两行——行 1 `Sessions · 1`、`Commands`、`Aa`、齿轮；行 2 `⋯`（`bounds_fs1.3.txt`：More `[98,384][158,444]`；终端背景起点 y=534px）。
- 2.0：换行两行——行 1 `Sessions · 1` `[113,277][510,363]`、`Commands` `[588,277][966,363]`；行 2 `Aa` `[102,413][197,504]`、齿轮 `[263,428][323,488]`、`⋯` `[401,428][461,488]`（`bounds_fs2.0.txt`；终端背景起点 y=578px）。按钮不缩字、高度保持 40dp，两行按固有宽换行。
- 2.0 下顶栏因标题/副行文字随系统字号放大而自然增高（主机名/副行 2×，副行单行省略）；终端字号仍为 13.0dp / 44 列，键栏尺寸不变。

#### 1.5 字号与配色表现

- 设置页字号行 1.0/1.3/2.0 均显示 `13.0 dp · about 44 columns`（2.0 值列两行省略，语义文本完整）；Aa 弹层与设置字号行同一 `TerminalFontSheet`，数值同步；`Auto on this screen: 13.0 dp`。
- 三套配色截图均整套切换：页底/顶栏/键栏/终端底/卡片/前景/分隔/语义色/主题色（信号层）随 `ProvideTerminalTheme` 变化；菜单文字、设置页开关、弹层、帮助页均使用终端调色板；系统键盘未入对照。
- 纯黑主题终端底 `#000000`、卡 `#1C1C1E`、终端字 `#E6E6E6`；浅色终端底 `#FFFFFF`、页底 `#F2F2F7`；深色页底 `#1C1C1E`、终端底 `#101014`（截图像素抽检与设计律一致）。

#### 1.6 结果

- C-1 截图矩阵、宽度账 bounds 复算、2.0 工具条换行：**已验证**（Fire TV 真机，360dp，三主题 × 三系统字号）。
- 偏差/说明：仓库缺 z57 参考图，未做像素叠加对比，按 §设计律 数值对账；2.0 下设置页顶栏标题与菜单项文字按系统字号放大后换行/省略（未缩字），属于大字号可读性取舍。

### [C-2] IME 矩阵生产构建复跑 + 中文直输/Raw 两态

#### 2.1 真机环境与输入法/ROM 版本

- 设备：Fire TV Stick 4K Max（2 代），型号 `AFTKRT`（`karat`），**Fire OS 8.1.8.6（`RS8186/3977N`，display id `RS8186.3977N`）**，Android **11 / API 30**，ABI `armeabi-v7a`。
- 显示：`wm size 1080x2400` + `wm density 480` 覆盖（360dp × 800dp，3 px/dp）。
- 验证包：`com.justnpcx.starveil.spike`（debug + 临时 `SSH_FEATURE_ENABLED=true`，验后还原）；系统键盘为 **搜狗输入法 11.36（`versionCode=1960`，minSdk 21 / targetSdk 29）**，26 键拼音全键布局；系统默认输入法切到搜狗，验证前 `adb reboot` 修复 IME 绑定（`mBoundToMethod=true`）。
- 远端 fixture：本机 sshd + tmux 会话 `starveilsshprobe`；在 tmux 内运行 `stty -icanon min 1 time 0; rm -f /tmp/ime_rx; cat > /tmp/ime_rx` 捕获实际到达字节，用 `od -An -tx1` 核对；截图与字节记录均脱敏（主机地址不出现真实 IP）。
- 输入模式：默认 **中文直输**（`input_mode=zh`），另切 **Raw** 实测两态；每项测试前清空捕获文件。

#### 2.2 C-2 期间发现并修复的问题（真机暴露）

1. **系统返回键收起键盘后，点终端无法重新弹出键盘（R4 取消组合后续输入受阻）**
   - 现象：组合拼音中按系统返回键，搜狗取消组合并收起键盘（无 TX、终端无残留）；此时点终端区域键盘不再弹出（`mInputShown=false`）。
   - 根因：返回键由系统收起 IME 时 `softKeyboardVisible` 仍为 `true`，`shouldShowIme` 的 `LaunchedEffect` 不会重跑；tap 只调用 `focusRequester.requestFocus()` / `keyboardController?.show()`，无法拉起 `ImeInputView`。
   - 修复：`third_party/termlib/.../Terminal.kt` tap 分支增加 `imeInputView?.showIme()`（见 `third_party/termlib/PATCHES.md` 第 13 条）。
   - 复测：返回取消组合后点终端，`dumpsys input_method` 显示 `mInputShown=true`，候选栏为空，可继续输入。
2. **搜狗英文模式组合丢字（中文直输与 Raw 两态均复现，S0b 额外观察的后续问题）**
   - 现象：搜狗切英文模式输入 `abc`，`/tmp/ime_rx` 在空格前为 0 字节，空格后仅收到 `20`（空格），`abc` 丢失；中文直输模式下终端曾出现组合预览后消失，Raw 模式则从未转发。
   - 根因（真机 `Log.e` 抓取到的调用序列）：`setComposingText("a"/"ab"/"abc")` → `finishComposingText()` → `sendKeyEvent(ACTION_MULTIPLE)` → `commitText(" ")`。旧实现把 `finishComposingText` 当作取消（发送退格删除 compose overlay），且 Raw（`fullEditor=false`）分支的 `setComposingText` 只调用 `super`、从未转发增量。
   - 修复：`ImeInputView` 的 `setComposingText` 在两种模式都维护 `composingText` 并转发增量/退格；`finishComposingText` 按 InputConnection 语义**完成提交**——中文直输（compose overlay）先删 overlay 副本再把 pending 文本交给 `keyboardHandler.onCommittedText`，Raw 模式因增量已转发仅清理跟踪；Raw `commitText` 对先前组合做退格替换（见 `PATCHES.md` 第 9 条）。
   - 复测：中文直输与 Raw 模式下 `abc` + 空格均收到 `61 62 63 20`（`abc `），组合预览清除、无重复无丢字。

#### 2.3 矩阵逐格对账（生产构建复跑，对比 S0b Fire TV/搜狗 11.36 基线）

| 用例 | 本段生产构建实测（Fire TV / 搜狗 11.36） | 字节/TX | 截图 | 与 S0b 对账 |
|---|---|---|---|---|
| R1 拼音组合不提前发送 | 输入 `nihao` 停留组合态，候选 `ni'hao`/「你好」，终端无拼音 | **0 字节** | `ime/c2_r1_composing.png` | 一致 |
| R2 选词上屏 | 点首候选「你好」，终端显示「你好」 | `e4 bd a0 e5 a5 bd`（6B 单次） | `ime/c2_r2_selected.png` | 字节等价；S0b spike 为按字 2×3B，生产构建为整词单次 6B，无丢字/重复/提前发送，属接线差异非回归 |
| R3 组合退格 | 输入 `nihao` 后点退格，候选变短，终端无字符 | **0 字节**（无 `7f`/`08`） | `ime/c2_r3_backspace.png` | 一致 |
| R4 取消组合 | 输入 `nihao` 后按系统返回键，组合取消、键盘收起；点终端可重开键盘且候选栏为空（修复后） | **0 字节** | `ime/c2_r4_cancel.png`、`ime/c2_r4_reopen.png` | 一致（本段修复了重开键盘问题） |
| I1 finishComposing | 选「你好」后再输入 `ma` 选「吗」 | `e4 bd a0 e5 a5 bd` + `e5 90 97` | `ime/c2_i1_finish_composing.png` | 一致，无重复/丢字 |
| I2 切后台/restartInput | 组合 `nihao` 中按 HOME 再回前台，组合清理、候选栏空，可继续输入/取消 | **0 新增字节** | `ime/c2_i2_after_home.png` | 一致 |
| I3 组合中附加键 | 空格=选首候选不补空格（`e4 bd a0 e5 a5 bd`）；回车=提交原始拼音 `nihao` 无 CR/LF（`6e 69 68 61 6f`）；退格 0 字节；逗号进组合后提交 `你，`（`e4 bd a0 ef bc 8c`）；DPAD_RIGHT 0 字节 | 见左 | `ime/c2_i3_space.png`、`ime/c2_i3_enter.png`、`ime/c2_i3_comma_commit.png`、`ime/c2_i3_dpad_right.png` | 一致 |
| I4 中英双宽 | 提交 `中文abc中文`：中文占两列、ASCII 单列、光标对齐正常 | `e4 b8 ad e6 96 87` + `61 62 63` + `e4 b8 ad e6 96 87` | `ime/c2_i4_mixed_width.png` | 一致（S0b 样本为 `你好abc你好`，本段用任务书 `中文abc中文`） |
| I5 真实 tmux/vi 内中文 | 真实 tmux 会话中打开 `vi -u NONE -N`，`i` 进入 INSERT，输入 `zhongwen` 选「中文」，vi 备用屏显示「中文」；tmux capture 字节正确 | `e4 b8 ad e6 96 87` | `ime/c2_i5_vim_tmux.png` | 一致（S0b 为 Alt 备用屏代理，本段补真实 tmux/vi 复测） |
| D1 语音整句 | 点搜狗麦克风弹「温馨提示」（需完整体验模式）；拒绝后无输入、无崩溃、无 TX | **0 字节** | `ime/c2_d1_voice.png` | 降级一致 |
| D2 繁体 | 基础模式/本次未切繁体（切繁体需搜狗完整体验模式设置）；**未验证**，与 S0b 相同 | — | — | 未验证（受限） |
| D3 emoji | 点表情弹同一「温馨提示」；拒绝后无输入、无 TX | **0 字节** | `ime/c2_d3_emoji.png` | 降级一致 |
| 英文模式（中文直输） | 搜狗英文模式 `abc` + 空格，修复后整词提交 | `61 62 63 20` | `ime/c2_en_space_zh_mode.png` | S0b 观察项修复验证 |
| Raw 中文组合 | 输入 `nihao` 组合态 0 字节；候选首项为原始拼音 `nihao`、次项「你好」（Raw 无本地 compose，搜狗给出原始候选）；点首项发 `nihao`（`6e 69 68 61 6f`），点次项「你好」直接上屏（`e4 bd a0 e5 a5 bd`）；取消 0 字节 | `0` → `e4 bd a0 e5 a5 bd` | `ime/c2_raw_zh_composing.png`、`ime/c2_raw_zh_commit.png` | 两态实测；Raw 无本地组合层，实际仍可通过候选提交中文，记录真实行为 |
| Raw 英文 | 搜狗英文模式 `abc` + 空格，修复后整词提交（按字转发增量） | `61 62 63 20` | `ime/c2_en_space_raw_mode.png` | 两态实测 |

#### 2.4 说明与偏差

- **Raw 模式语义**：Raw 关闭本地 compose 组合层，不缓存/预览组合；搜狗中文模式仍会给出候选，首候选为原始拼音、其后为中文候选，选中文候选时 `commitText` 文本直接到达远端。设置页与帮助页的「Raw 下中文不可直输」按任务书文案保留，其含义为「无本地组合直输」；实测记录以本表为准。
- **搜狗自适应词频**：在 Raw 模式选择过原始拼音候选 `nihao` 后，搜狗会在后续中文模式把字面 `nihao` 排到首候选（用户词库学习），非 App 行为；R1/R2 截图取自污染前，I5 使用 `zhongwen`→「中文」避免歧义。
- **验证包状态**：`SSH_FEATURE_ENABLED=true` 与 `applicationIdSuffix=".spike"` 仅为真机验证临时改动，提交前还原；`.spike` 验证包与 Fire TV 上临时 `wm size/density`、IME 默认输入法、font_scale 等在 C 段收尾清理。

#### 2.5 结果

- C-2 矩阵（R1–R4、I1–I5 全跑；D1/D3 抽跑降级；D2 记录未验证；中文直输/Raw 两态实测；输入法与 ROM 版本记录）：**已验证**。
- 修复项：终端 tap 重开被系统收起的 IME；搜狗英文模式 `finishComposingText` 丢字（中文直输 + Raw 两态）。修复后复跑相关用例均通过，并已补记 `third_party/termlib/PATCHES.md`。

### [C-3] 键栏：分页公式、键序对账、交互与字节实测

#### 3.1 真机环境与最终验证包

- 设备/显示/输入法同 C-1/C-2：Fire TV Stick 4K Max（2 代，`AFTKRT`，Android 11 / API 30，Fire OS 8.1.8.6 `RS8186/3977N`）；`wm size 1080x2400` + `wm density 480` = **360×800dp，3 px/dp**；系统默认输入法搜狗 11.36（`com.sohu.inputmethod.sogou/.SogouIME`）。
- 最终验证包：`com.justnpcx.starveil.spike`（debug + 临时 `SSH_FEATURE_ENABLED=true`，验后还原），最终构建 APK md5 `9e22e6c5d654e29634a4a64247abae38`（含下述 C-3 三项修复）。
- 远端 fixture：本机 sshd + tmux 会话 `starveilsshprobe`。字节捕获用 `stty raw -echo -isig; python3 /tmp/rxlog.py /tmp/ime_rx`（逐字节带时间戳写入 `.log`；`-isig` 保证 `^C` 作为 `03` 到达而非信号）。tmux 默认 prefix 为 `C-b`，会吞掉 `0x02`；测 `CTRL` 上滑 `^B` 时临时把该会话 `prefix` 设为 `C-a`，测完还原 `C-b`。
- 证据目录：`docs/evidence/ssh/C/keybar/`（宽度图 `width_*.png`、语义树 `bounds_*.txt`、键面状态与组合态图）与 `keybar/matrix/`（12 组合逐页 PNG/TXT 共 45 页 + 交互前后 15 组）。主机地址在 `bounds_*.txt` 已替换为 `example.com`；`width_*.png` 已裁去顶栏（含主机副行），仅保留工具条/终端/键栏；`compose_*.png` 顶栏副行截断无地址。
- 键序/分页 45 页与 3.4–3.8 交互字节均在最终构建（md5 上）复测；宽度像素账 `width_*.png` / `bounds_*.txt` 取自同一分支更早构建，后续修复只改锚点/滚动收集器与 ALT 武装视觉，未改 `KeybarMath`/`KeybarPresets`/布局常量。

#### 3.2 分页公式与五档宽度量测

公式：中间区宽 = 屏宽 − 193；`pageSize = max(3, floor((中间区宽 − 16) ÷ 37))`；一页宽 = `pageSize×37 − 3`；露下一键 = `中间区宽 − 一页宽 − 3`；末页 offset = `min(page×pageSize×37, (键数−pageSize)×37)`（末页左对齐）。

| 宽度 | 屏幕/密度 | 中间区宽 | pageSize | 一页宽 | 露键（公式） | 20 键页数 | 像素实测（`width_*.png` / `bounds_*.txt`） |
|---|---|---|---|---|---|---|---|
| 320dp | 960×2400 @480（3 px/dp） | 127dp | 3 | 108dp | **16dp** | 7 页 7 点 | 中间 x=345..725（381px=127dp）；3 全键 345/456/567（102px=34dp，步进 111px=37dp）；露 678..725=48px=16dp；7 圆点 |
| 360dp | 1080×2400 @480（3 px/dp） | 167dp | 4 | 145dp | **19dp** | 5 页 5 点 | 中间 x=345..845（501px=167dp）；4 全键 345/456/567/678；露 789..845=57px=19dp；指示点 5×15px（5dp）、gap 15px（5dp）、指示区 45px（15dp）；分页总高 189px=63dp，不分页总高 144px=48dp |
| 390dp | 1170×2400 @480（3 px/dp） | 197dp | 4 | 145dp | **49dp** | 5 页 5 点 | 中间 x=345..935（591px=197dp）；4 全键 + 下一整键 789..890（34dp）+ 再下一键 900..935（12dp）= 49dp（整键 34 + gap 3 + 12）；按任务书已接受取舍，不判失败 |
| 412dp | 1236×2400 @480（3 px/dp） | 219dp | 5 | 182dp | **34dp** | 4 页 4 点 | 中间 x=345..1001（657px=219dp）；5 全键 345..890 + 第 6 键 900..1001 恰整键 34dp；按任务书已接受取舍，不判失败 |
| 横屏约 780dp | 1920×886 @394（2.4625 px/dp，779.7×359.8dp） | 587dp | 15 | 552dp | **32dp** | 2 页 2 点（15+5） | 固定键 10..93/101..184/192..275（84px≈34.1dp）；中间 283..1727（1444px≈586.5dp）；15 全键步进≈92px=37dp；露 1648..1727=80px=32.5dp；2 圆点 |

- 360dp 固定键像素：ESC 12..113、CTRL 123..224、^C 234..335（键宽 102px=34dp、gap 9px=3dp、两侧 padding 12px=4dp）；右固定 ↑ 855..956、↓ 966..1067（末键止于 1067 + 右 padding 12 = 1080）；^C 键面深底 `#3D1A18` 字 `#FFB4AB`。
- 不分页态（极简）：无指示区、无露键、总高 48dp（键行 y=2256..2400），3/4 键全显。
- 注：uiautomator 语义 bounds 相对像素整体左移 12px（padding 4dp），上表为像素实测；`bounds_*.txt` 保留语义原值供复核。语义树会把相邻页被裁剪的键节点一并列出（如 360dp 末页语义含上一页裁剪节点），页内实际全键数以像素 run 为准。

#### 3.3 ^B/Alt 双开关 × 三预设键序/键数/分页对账（360dp，最终构建 45 页全复拍）

每页最多 4 全键（360dp pageSize 4）；非末页右侧露下一键 19dp（57px）；末页左对齐、无露键（像素 9 run = 3 左固定 + 4 中键 + 2 右固定）；分页态非末页 10 run（含 57px 露键）。`matrix/<组合>_pN.png/.txt` 逐页可查。

| 组合 | 键数 | 页/点 | 逐页全键（360dp；末页左对齐） | 对账 |
|---|---|---|---|---|
| standard_both | 20 | 5/5 | p1 `TAB/←/→/^B`；p2 `^R/^L/ALT/^A`；p3 `^E/^U/^W/^K`；p4 `Home/End/PgUp/PgDn`；p5 `^D/^Z/|/~` | 与任务书标准双开全序逐键一致；^D/^Z 在末页末尾 |
| standard_onlyB | 19 | 5/5 | p1 `TAB/←/→/^B`；p2 `^R/^L/^A/^E`；p3 `^U/^W/^K/Home`；p4 `End/PgUp/PgDn/^D`；p5 `^D/^Z/|/~` | Alt 移除，其余相对序不变、只顺延 |
| standard_onlyAlt | 19 | 5/5 | p1 `TAB/←/→/^R`；p2 `^L/ALT/^A/^E`；p3 `^U/^W/^K/Home`；p4 `End/PgUp/PgDn/^D`；p5 `^D/^Z/|/~` | ALT 在标准列位（`^L` 后）定位 |
| standard_off | 18 | 5/5 | p1 `TAB/←/→/^R`；p2 `^L/^A/^E/^U`；p3 `^W/^K/Home/End`；p4 `PgUp/PgDn/^D/^Z`；p5 `^D/^Z/|/~` | 双关 18 键，基序不变 |
| tmux_both | 20 | 5/5 | p1 `^B/ALT/TAB/←`；p2 `→/^A/^E/^R`；p3 `^L/Home/End/PgUp`；p4 `PgDn/^U/^W/^K`；p5 `|/~/^D/^Z` | 全序 `^B/ALT/TAB/←/→/^A/^E/^R/^L/Home/End/PgUp/PgDn/^U/^W/^K/|/~/^D/^Z` 逐键一致；^D/^Z 末尾 |
| tmux_onlyB | 19 | 5/5 | p1 `^B/TAB/←/→`；p2 `^A/^E/^R/^L`；p3 `Home/End/PgUp/PgDn`；p4 `^U/^W/^K/|`；p5 `|/~/^D/^Z` | ^B 第 1 键，其余顺延 |
| tmux_onlyAlt | 19 | 5/5 | p1 `ALT/TAB/←/→`；p2 `^A/^E/^R/^L`；p3 `Home/End/PgUp/PgDn`；p4 `^U/^W/^K/|`；p5 `|/~/^D/^Z` | **^B 关 Alt 开时 ALT 居首**；其余同 onlyB |
| tmux_off | 18 | 5/5 | p1 `TAB/←/→/^A`；p2 `^E/^R/^L/Home`；p3 `End/PgUp/PgDn/^U`；p4 `^W/^K/|/~`；p5 `|/~/^D/^Z` | 基序 18 键（双关） |
| minimal_both | 5 | 2/2 | p1 `TAB/←/→/^B`（露 ALT 19dp）；p2 `←/→/^B/ALT` | **极简双开 5 键两页**，末页左对齐 |
| minimal_onlyB | 4 | 1/0 | `TAB/←/→/^B` | 不分页、无指示点、无露键 |
| minimal_onlyAlt | 4 | 1/0 | `TAB/←/→/ALT` | 不分页、无指示点、无露键 |
| minimal_off | 3 | 1/0 | `TAB/←/→` | **极简双关一页无指示点** |

#### 3.4 指示点跳页、末页吸附、滑动与锚定

- **指示点跳页**（`final_dot_p3` / `final_dot_p5`，tmux_both）：点第 3 点 → `active=[2]`，页 3 `^L/Home/End/PgUp`（露 PgDn）；点第 5 点 → `active=[4]`，末页 `|/~/^D/^Z` 左对齐、无露键（9 run 全宽）。
- **横滑与末页吸附**（`final_swipe_prev` / `final_swipe_next_snap` / `final_swipe_beyond`，tmux_both）：末页慢速右滑 → 页 4 `active=[3]` `PgDn/^U/^W/^K`（露 `|` 19dp）；左滑回末页 → `active=[4]` 左对齐吸附；再次左滑越界 → 仍停 `active=[4]` 末页（无越界空白）。
- **宽度变化重算与锚定**（`fin_360_p3` → `fin_320` → `fin_back360` → `fin_swipe_after_width`，standard_both）：360dp 页 3 `active=[2]`（锚 `^E`，全键 `^E/^U/^W/^K`）→ `wm size 960x2400`（320dp）重算 pageSize=3、7 点、`active=[2]` 全键 `ALT/^A/^E`（露 `^U` 16dp，锚 `^E` 仍首可见）→ 回 1080x2400 保留 `active=[2]` 页 3 → 横滑到末页 `active=[4]` 正确吸附左对齐。注：该组取自锚点/收集器修复后、ALT 键面修复前构建（两次构建分页与锚定代码相同，仅差 ALT 武装视觉）。
- **开关切换锚定（锚键保留）**（`final_switch_anchor_before/after`，最终构建）：tmux_both 页 3 `active=[2]`（全键 `^L/Home/End/PgUp`，锚 `^L`）→ 设置关 `Show Alt` → 返回 tmux_onlyB 页 2 `active=[1]`（全键 `^A/^E/^R/^L`，露 `Home`），锚 `^L` 仍可见、分页按公式重算。
- **开关切换锚定（被移除回退）**（`final_removed_before/after`，最终构建）：tmux_both 页 1 `active=[0]`（`^B/ALT/TAB/←`，锚 `^B`）→ 设置关 `Always show ^B` → 返回 tmux_onlyAlt 页 1 `active=[0]`（`ALT/TAB/←/→`，露 `^A`），被移除的 `^B` 锚定其后一键 `ALT` 居首。
- **设置页往返不丢锚**（`final_roundtrip_before/after`，最终构建）：tmux_onlyAlt 页 3 `active=[2]` `Home/End/PgUp/PgDn` → 进设置页原样返回 → 仍 `active=[2]` 同页同键。

#### 3.5 上滑第二键（远端 cat 实测字节）

| 键 | 角标/第二键 | 实测字节（远端 cat） | 说明 |
|---|---|---|---|
| TAB | `Shift+T` / Shift+Tab | `1b 5b 5a` | `\e[Z` |
| ← | `Home` / Home | `1b 5b 31 7e` | app 发 `\e[H`，tmux（`xterm-keys on`、`khome=\E[1~`）转 `\E[1~` |
| → | `End` / End | `1b 5b 34 7e` | app 发 `\e[F`，tmux `kend=\E[4~` 转 `\E[4~` |
| ↑ | `PgUp` / PgUp | `1b 5b 35 7e` | `\e[5~` |
| ↓ | `PgDn` / PgDn | `1b 5b 36 7e` | `\e[6~` |
| CTRL | `^B` / Ctrl+B | `02` | tmux 临时 `prefix C-a` 放行后实测，测完还原 `C-b` |
| ALT | 无第二键 | 0 字节 | 上滑不触发 tap 字节 |

- 普通点按对照：← = `1b 5b 44`、→ = `1b 5b 43`；上滑只触发第二键一次、不同时发原键。角标在键面右下可见（`Shift+T`/`Home`/`End`/`PgUp`/`PgDn`/`^B`），帮助与固定键为第二入口。

#### 3.6 长按连发

- 方向键 **↓ 按住 1500ms**（`input swipe x y x y 1500`）：远端日志 **14 次** `1b 5b 42`（42 字节），相邻事件间隔 **73 / 82–84ms**；与 `REPEAT_DELAY_MS=400`、`REPEAT_INTERVAL_MS=65` 取 `max(65, Motion.press=80)=80ms` 一致（400ms 后 14 次 ≈1.1s）；松手不补发 tap。
- **ESC / TAB / ^C 按住 1500ms**：各仅 1 字节 `1b` / `09` / `03`，**不连发**（`onRepeat=null` 无长按任务，松手按一次 tap）；ALT 按住 1500ms 为 0 字节（无连发，仅 tap 切换武装）。

#### 3.7 CTRL 三态键面、ALT 武装与自动解除

- 键面截图（最终构建）：`ctrl_off.png`、`ctrl_armed.png`（主题色实填白字 + 右上圆点）、`ctrl_locked.png`（内描边 2dp + 右上实心方点）、`ctrl_after_tap_off.png`；`alt_armed.png`（主题色实填白字 + 右上圆点）、`alt_off.png`。键面恒为 `CTRL` / `ALT`，11.5dp 固定字，34×48dp 内不溢出不加字。
- 语义/读屏：`stateDescription` = `Ctrl armed` / `Ctrl locked`（单测 `ctrl armed state is announced through state description`、`ctrl locked state is announced through state description` 断言；内容描述读全名如 `Ctrl+C`、`Ctrl+B`）。真机 `uiautomator dump` 不输出 `stateDescription` 属性，属工具限制，以单测 + 截图为据。
- 状态机与字节（远端 cat）：
  - 点 CTRL → ARMED；点 ← → `1b 5b 31 3b 35 44`（Ctrl 变体），随后状态自动回 OFF；再点 ← → `1b 5b 44`。
  - 点 CTRL → ARMED，按住 900ms → LOCKED；点 ↓ 两次均发 `1b 5b 31 3b 35 42`（锁定保持）；点 CTRL → OFF；再点 ↓ → `1b 5b 42`。ARMED/LOCKED 点 CTRL 均回 OFF。
  - 点 ALT → ARMED；点 ← → `1b 1b 5b 44`（ESC 前缀 + `\e[D`），随后回 OFF；再点 ← → `1b 5b 44`。ALT 无长按锁定。
  - **退后台（ON_STOP）**：CTRL+ALT 同时 ARMED（`onstop_before.png`）→ HOME → 重新拉起 Activity → 两者均 OFF（`onstop_after.png`），连接保持。
  - **中文组合开始**：CTRL+ALT 同时 ARMED（`compose_armed_before.png`）→ 输入 `nihao` 进入组合（终端组合预览出现）→ 两者均自动 OFF（`compose_armed_after.png`），远端 0 字节。
  - **中文组合上屏**：组合态 `nihao` 中点 CTRL → ARMED（`compose_commit_armed.png`）→ 回车提交（远端收到 `6e 69 68 61 6f 0d` = `nihao\r`）→ 组合清空、CTRL 自动 OFF（`compose_commit_after.png`）。
  - 切会话与组合上屏/开始共用同一 `clearOneShot()` 路径；组合开始/上屏与退后台已真机实测，切会话未单独真机复测（当前仅 1 个会话）。

#### 3.8 组合中附加键实测

组合态：`input text nihao` 使终端出现组合预览 `nihao`（`compose_state.png`，键盘与键栏共存、键栏在候选栏之上不被顶出屏），远端 0 字节。组合中分别按固定/方向键：

| 附加键 | 远端新增字节 | 组合处理 | 截图/记录 |
|---|---|---|---|
| ESC | **0 字节** | 取消组合、预览消失 | 取消后画面与 `compose_state.png` 对照 |
| ^C | `03`（立即发） | 丢弃组合并取消 | 日志 `03` |
| TAB | `09` | 丢弃组合后发 TAB | 日志 `09` |
| ← | `1b 5b 44` | 丢弃组合后发 ← | 日志 `1b 5b 44` |
| → | `1b 5b 43` | 丢弃组合后发 → | 日志 `1b 5b 43` |

- 说明：组合态为搜狗中文直输（默认）下 termlib compose overlay；`handleKey` 在 `composeBuffer` 非空时按上表分支处理，丢弃组合后单次发送对应键字节；`^C` 同时清 one-shot。

#### 3.9 ^D/^Z 末尾隔离

- `standard_both_p5.png`：固定左键 ESC/CTRL/^C 在最左，中间末页 `^D/^Z/|/~` 左对齐（右固定 ↑/↓ 之前）；`tmux_both_p5.png` / `final_dot_p5.png`：末页 `|/~/^D/^Z`，^D/^Z 位于中间区末尾、与固定 ^C 相隔整页（4 键 + 页间滑动），不邻接防误触；末页无露键、无越界空白（9 run 全宽）。^D/^Z 为普通键面（无确认弹层），靠隔离 + ^C 触感区分。

#### 3.10 C-3 期间发现并修复的问题

1. **宽度变化/滚动后键栏不吸附、指示点不更新、点指示点只动内容不换点**（真机暴露）
   - 现象：360→320→360 后横滑停在中间不吸附、末页不左对齐、active 指示恒为旧页；点指示点内容跳页但圆点不跟随。
   - 根因：重锚定 effect 在 `withFrameCompat` 内直接 `scroll.scrollTo`，collector 内直接 `animateScrollTo`（挂起 collector 自身）；collector 启动时的初始空闲发射 `isScrollInProgress=false` 按旧 `scroll.value` 重算 page/anchor，覆盖重锚定结果。
   - 修复（`TerminalKeyBar.kt`）：`scrollTo`/`animateScrollTo` 均放入 `scope.launch`（竞争滚动只取消本次 snap 不取消 effect/collector）；`scrollTo` 完成后直接发布 `currentPage`/`anchorKey`/`onAnchorChanged`；collector 增加 `sawScroll` 仅响应 true→false 真实滚动。
   - 复测：3.4 宽度变化、横滑吸附、末页越界、指示点跳页均通过（`fin_*`、`final_dot_*`、`final_swipe_*`）。
2. **从设置页返回后切换开关/往返丢失锚点，键栏跳回第 1 页**（真机暴露）
   - 根因：返回设置后 ViewModel 实例变化，`rememberSaveable` 未跨 composition 保留锚点/旧键序。
   - 修复：锚点状态提升到 `TerminalViewModel.keybarAnchorKey` / `keybarPreviousIds`，经 `initialAnchor` / `initialPreviousIds` / `onAnchorChanged` 传入传出（`TerminalKeyBar.kt`、`SshViewModels.kt`、`SshTerminalScreen.kt`）；`anchorAfterChange` 在锚键被移除时锚其后首个仍存在键。
   - 复测：3.4 开关锚定保留、被移除回退（`^B`→`ALT` 居首）、设置往返保留均通过（`final_switch_anchor_*`、`final_removed_*`、`final_roundtrip_*`）。
3. **ALT 武装态键面无视觉反馈**（C-3 实测暴露）
   - 现象：点 ALT 后状态实际已 ARMED（下一键带 ESC 前缀），但键面无主题色填充与角标点。
   - 根因：`MiddleKey` 调 `KeyFace` 时把 `armed/altArmed` 硬编码为 `false`（ALT 始终位于中间区，`FixedKey` 的 ALT 分支实际走不到）。
   - 修复：`MiddleKey` 按 `def.id == KeyId.ALT && modifiers.alt == AltState.ARMED` 传入 `armed` 与 `altArmed`。
   - 复测：`alt_armed.png`（主题色实填 + 圆点）、`onstop_before.png`、`compose_armed_before.png` 均显示 ALT 武装；点下一键/退后台/组合开始/上屏后恢复 OFF。

#### 3.11 单元测试与校验（本段改动后复跑）

- 新增 `TerminalKeyBarTest` 两例：`initial anchor is preserved and reported back`、`removed anchor falls back to the next surviving key`。
- `:feature:ssh:testDebugUnitTest`：**263 tests / 0 failures**（含既有键序、分页几何、修饰状态、上滑/长按、锚点回退等；跑后已 `git checkout -- docs/evidence/ssh/A/screenshots/` 还原被测试改写的基线截图）。
- `checkTranslations`：12 modules / 1704 strings 全部有译文；`uiTokenCheck`：14 文件既有 dp 债在基线内、无字面色；`motionTokenCheck`：88 文件全部使用 Motion。

#### 3.12 结果与说明

- C-3 验收项（三档宽分页/露键 + 390/412 记录、12 组合键序/键数/分页、指示点跳页、末页吸附、上滑第二键、长按连发、CTRL 三态键面不溢、自动解除、组合中附加键、^D/^Z 末尾隔离）：**已验证**（Fire TV 真机，最终构建）。
- 偏差/说明：① 390dp 露 49dp、412dp 露 34dp 为任务书明示取舍，如实记录不判失败；② 语义树含被裁剪邻键节点，页内键数以像素 run 为准；③ `uiautomator` 不暴露 `stateDescription`，读屏状态以单测断言 + 截图佐证；④ 宽度像素账与 `bounds_*.txt` 取自同分支布局代码未变前的构建，最终构建复测了全部键序页与交互；⑤ 切会话的 one-shot 清除与退后台/组合开始共用代码路径，未单独真机复测（仅 1 会话）；⑥ `^B` 字节观测需临时改 tmux prefix 为 `C-a`（已还原）；⑦ 组合上屏用回车提交原始拼音 `nihao\r`（候选选词提交见 C-2），用于验证清 one-shot。

### [C-4] 中英混排双宽样本、360dp 44 列与行数公式对账

#### 4.1 真机环境与验证包

- 设备/显示同 §0：Fire TV AFTKRT，`wm size 1080x2400` + `wm density 480`（**3 px/dp，360×800dp**），`font_scale=1.0`。
- 验证包：`app-armeabi-v7a-debug.apk` md5 `28af325af26c71975c16732cfed73fed`（`com.justnpcx.starveil.spike`，含本段 `Terminal.kt` 行高补丁；不覆盖正式版）。远端 fixture 为本机 sshd 测试用户 `sshprobe`，tmux 会话 `starveilsshprobe`。

#### 4.2 公式与实测对账（360dp 默认字号）

| 项 | 公式值 | 真机实测 | 结论 |
|---|---|---|---|
| 默认字号 | `(360−16)/(44×0.6)=13.0303dp`（39.0909px） | 终端设置显示 13.0dp | 一致 |
| 列数 | `floor(344/(0.6×13.0303))=44` | app pty **44 列**（`tmux list-clients` `client=44x35`） | 一致 |
| 行数 | `floor((617−24)/(1.3×13.0303))=floor(593/16.9394)=35` | 渲染 **35 行**、app pty **35 行**（`client=44x35`） | 一致 |
| 终端区尺寸 | 容器 1851px=617dp，扣上下 12dp padding → 1779px=593dp；左右 8dp → 1032px=344dp | 背景 x=24..1055（1032px）、y=396..2174（1779px） | 一致 |
| 行距 | 1.3em = 50.818px | 整像素行距 **50px**（35×50=1750px，余 28px 在底部） | 取整误差 1.6%，行数与公式一致 |
| 单元格宽 | 0.6em = 23.4545px | Android 提示整像素 advance **23px**；CJK **46px = 2×23px**（2:1） | 44 列（`floor(1032/23.45)=44` 与 `floor(1032/23)=44`） |

- **行数实测**：`c4/rows_35_360dp.png`（tmux 临时 `status off` 使 pane=44x35，清屏打印 `R01..R34` + 提示符）。截图像素分组 **35 组**（R01–R34 + 提示符/光标行），组中心 y=421.5…2120.5，相邻间距恒为 **50.0px**。恢复 tmux status on 后 `client=44x35`、`pane=44x34`（1 行状态条）。
- **键盘动态缩放回归**：点终端弹出键盘后 `client=44x18`，收起键盘后回 `client=44x35`（`baseCharHeight` 随 `availableHeight` 重算、pty 随之 resize，无残留旧行数）。
- **列数实测**：`c4/mixed_360dp.png` 中 44 个 ASCII 数字（`1234567890`×4+`1234`）为 44 个独立墨迹 run，中心 35.5…1024.0，平均步进 `(1024.0−35.5)/43=22.99px`；44 个 `#` 墨迹 x=25..1034 完整落在终端 x=24..1055 内（第 45 列需 1035px > 1032px，装不下）；22 个汉字步进恒为 46.0px（2:1）。TICKS 行 `0..4` 位于第 0/10/20/30/40 列，中心 35.5/265.5/495.5/725.0/955.0，与标尺同列数字中心一致。

#### 4.3 中英混排双宽样本（`docs/evidence/ssh/C/c4/`）

- 样本与文本抓取：`c4/sample_capture.txt`（`tmux capture-pane` 原文，22 行，每行 ≤44 列）；真机截图 `c4/mixed_360dp.png`（已裁去顶部 170px 含主机副行的顶栏）。
- 内容：44 列 ASCII 标尺、44 个 `#` 填充、列刻度、22 汉字（宽 44）、中英混排表格（表头 `ID/名称/状态/备注`，数据行含 `客厅灯/卧室灯/开/关/OK/中文`）、emoji 一行、组合字符一行。
- **表格双宽对齐**：表头行与两行数据行的竖线 `|` 墨迹 x 均为 **34/195/402/563/724**（对应 cell 列 0/7/16/23/30），三行完全一致，CJK 单元格按 2 列宽对齐不破格。
- **emoji 一行（只记录）**：`|😀|🚀|❤️|👨‍👩‍👧|`
  - 😀 占第 1–2 列（墨迹 x=50..91），🚀 占第 4–5 列（x=123..157），❤️（U+2764 U+FE0F）占第 7–8 列（x=188..230），其后竖线在第 9 列；
  - ZWJ 家庭序列 `👨‍👩‍👧`（U+1F468 200D U+1F469 200D U+1F467）未合成单字形，渲染为 5 个独立字形簇，占第 10–23 列（14 列），收尾竖线在第 24 列。仅记录，不作门禁判定。
- **组合字符一行（只记录）**：`|e\u0301|a\u0308|n\u0303|`
  - 竖线位于第 0/2/4/6 列；`e+◌́`、`a+◌̈`、`n+◌̃` 各占 **1 列**（组合符零宽叠加在基字单元格内，墨迹 x 49..65 / 95..111 / 141..157）。仅记录，不作门禁判定。

#### 4.4 C-4 期间发现并修复的问题

1. **360dp 默认行数为 34，比公式值 35 少 1 行（真机实测暴露）**
   - 现象：修复前 app pty `44×34`、tmux pane `44×33`，渲染行距 52px、仅 34 行；而设计律 `rows=floor((593)/(1.3×13.0303))=35`。
   - 根因：`Terminal.kt` 原 `baseCharHeight = ceil(fontMetrics.descent − ascent)` 取 JetBrains Mono 自然行高 1.32em（51.6px）向上取整为 52px，`charsPerDimension(1779, 52)=34`，同时 pty 被 resize 为 34 行。
   - 修复（`third_party/termlib/.../Terminal.kt`，`PATCHES.md` 第 14 条）：`baseCharHeight` 改为按 `linePx = textSize × 1.3` 推导，取使 `floor(availableHeight / pitch) == floor(availableHeight / linePx)` 成立的整像素 pitch（优先 `floor(linePx)`、其次 `ceil(linePx)`，否则 `floor(availableHeight / targetRows)`）；360dp 得 50px → `floor(1779/50)=35` 行，保持整像素无缝隙行矩形（issue #2069）。`availableWidth/availableHeight` 声明上移以便随测量值重算。
   - 复测：§4.2 行数 35 / pty 44×35 / 行距 50px；键盘开合动态 resize 正常；单测与校验全绿。

#### 4.5 单元测试与校验（本段改动后复跑）

- `:feature:ssh:testDebugUnitTest`：**263 tests / 0 failures**（跑后已 `git checkout -- docs/evidence/ssh/A/screenshots/` 还原被测试改写的基线截图）。
- `checkTranslations`：12 modules / 1704 strings 全部有译文；`uiTokenCheck`：14 文件既有 dp 债在基线内、无字面色；`motionTokenCheck`：88 文件全部使用 Motion。

#### 4.6 结果与说明

- C-4 验收项（中英混排双宽样本表格 + 标尺 + emoji/组合字符各一行记录真机截图；360dp 默认 44 列实测 = 公式值；行数扣 padding 后与渲染一致）：**已验证**（Fire TV 真机，构建 md5 `28af325af26c71975c16732cfed73fed`）。
- 说明：① 行距为整像素 50px（1.3em 理论 50.82px），因 35 行需整像素无缝隙行高，视觉差 1.6%；② 单元格 advance 为 Android 提示后的 23px（理论 23.45px），44 列判定与公式一致，CJK 46px 恰为 2:1；③ emoji/组合字符按任务书「只记录」处理，ZWJ 序列未合成属记录项；④ 行数实测截图通过临时 `tmux set-option status off` 让 pane 占满 35 行，已还原 `status on`。

### [C-5] 手势三件、首次引导一次、scrollback 上限、链接/OSC 8 确认、查询类转义不回送

#### 5.1 真机环境与验证包

- 设备/显示同 §0：Fire TV AFTKRT（Android 11 / API 30），`wm size 1080x2400` + `wm density 480`（**3 px/dp，360×800dp**），`font_scale=1.0`，dark 主题，默认输入法搜狗 11.36。
- 连接：本机 sshd 测试用户 `sshprobe`，**直连普通 shell（tmux 关）**，终端 44×35（键盘收起）/ 44×18（键盘弹出）。
- 验证包：`com.justnpcx.starveil.spike`（debug + 临时 `SSH_FEATURE_ENABLED=true`，验后还原；不覆盖正式版）。
  - 主验证构建：`app-armeabi-v7a-debug.apk` md5 `1f64db621d1ccf3a3b21896cd6dd87e6`（软换行修复 + libvterm resize 修复，无调试日志）。
  - **最终构建**：md5 `bb6e620893fdd821f6c0fb6910b33944`（在主验证构建之上修复 `popScrollbackLine` 宽字符展开，见 §5.3-2；原生库 `libjni_cb_term.so` md5 `f4cec46eaf07f283856d27d8023e274e` 未变）。
- 注入/抓取工具（Fire TV 无 root、`sendevent` 无权限）：单指长按/拖动/双击用 `app_process` 反射 `InputManager.injectInputEvent` 注入（`c5/tools/GestureInject.java`）；双指捏合用 `PinchInject.java`；剪贴板用 `IClipboard` binder 读取（`ClipDump.java`，因 `dumpsys clipboard` 无输出）。
- 证据目录：`docs/evidence/ssh/C/c5/`（截图 23 张、剪贴板抓取文本 10 份、脚本与摘要、tools 3 个源文件）。

#### 5.2 验收逐条对账

| 验收项 | 实测 | 证据 | 结论 |
|---|---|---|---|
| 手势三件：长按选择 | 长按 CJK 行 → 字符选区 + 双手柄；保持按压期间显示圆形放大镜 | `gesture_longpress_char.png`、`gesture_magnifier.png` | 通过 |
| 手势三件：长按拖动选区 | `drag 300,471→700,471`（先长按 900ms）选中 `-甲乙丙丁`，Copy 后剪贴板恰为 `-甲乙丙丁` | `gesture_drag_cjk.png`、`drag_cjk_clipboard.txt` | 通过 |
| 手势三件：双击选词 | 双击 row0 `ONE` → WORD 选区，Copy 得 `ONE` | `gesture_doubletap_word.png` | 通过 |
| 手势三件：捏合字号 | 默认 13.0dp/44 列；捏合 1.2× → 吸附 **15.5 dp**（~36 列，终端重排）；4× → 钳到 **18.0 dp**（~31 列）；0.125× → 钳到 **10.0 dp**（~57 列）；Aa → Restore default → 13.0 dp（Auto 13.0 dp）。松手吸附 0.5dp、范围 10–18dp 与设计律一致 | `pinch_sheet_15_5.png`、`pinch_sheet_max_18.png`、`pinch_after_terminal.png`、`pinch_values.txt` | 通过 |
| 手势三件：与键栏不冲突 | 键栏点击/长按/横滑/上滑见 C-3；本段在终端区注入长按/拖动/捏合后，键栏 ESC 仍正常回传 `0x1b`、溢出菜单操作正常 | §5.2 查询转义行、`query_result.txt` | 通过 |
| 选区双手柄与拖动 | 选区松手后显示 start/end 双手柄；拖 end 手柄 `(702,516)→(500,516)` 跨行扩展，Copy 得 `-甲乙丙丁\nSELECT-LINE-THREE-klm` | `gesture_overflow_menu.png`、`gesture_handle_drag.png`、`handle_drag_clipboard.txt` | 通过 |
| 选区浮动菜单 | Copy FAB + More 溢出菜单：`Select All` / `Share` / `Paste` / `Mode: Character`；模式循环 Character→Word→Line→Character；Share 打开系统 `ChooserActivity`，返回后连接保持；Paste 从选区菜单把 `-甲乙丙丁` 贴到提示符 | `gesture_overflow_menu.png`、`gesture_share_chooser.png`、`gesture_paste.png`、`selection_notes.txt` | 通过 |
| 边缘自动滚动 | 长按 row10 拖到**顶部**边缘保持 2.5s：视口由 ROW064.. 滚到 ROW047.. 且选区高亮保持；松手 Copy 得 ROW047 第 7 列至 ROW052 共 11 行 294 字符 | `gesture_edge_autoscroll.png`、`edge_autoscroll_clipboard.txt` | 顶部通过；**底部边缘未确认**（见 §5.4） |
| 首次引导只出现一次 | 删 `shared_prefs/ssh_terminal_guide.xml` → 冷启动恢复连接后显示引导行（`Long-press to select · pinch to change font size · swipe key bar to page; swipe up on a key for its second function`，bounds `[48,378][924,524]`，关闭钮 `Dismiss guide`）→ 点 `(990,451)` → prefs `guide_dismissed=true` → force-stop 重启再恢复连接后**不再出现** | `guide_before.png`、`guide_after.png` | 通过 |
| scrollback 上限 10000 + Copy all toast | 清 scrollback 后打印 `L00001..L10100`（10100 行）；Copy all 弹出 toast `Copied all output (scrollback limit 10000 lines)`；剪贴板 **70137 字节 / 10018 行**，L 行 10017 条为 `L00084..L10100` 连续（更老 83 行被截断，保留上限 10000 行 scrollback + 可见屏）；前序同项 70150 字节/10017 行从 `L00085` 起（可见行数随键盘状态不同） | `copy_all_toast.png`、`scrollback_10100_clipboard.txt`、`scrollback_10100_summary.txt` | 通过 |
| 软换行复制还原逻辑行 | 120 个 W 分 3 块到达（44+44+32，间隔 0.4s，44 列折 3 行）：Copy visible → 208 字节/5 行，第 2 行为单个 120 W 逻辑行；键盘开合（resize）两轮后复测仍为 120W×1；Copy all 200 行中夹 120W 得 1953 字节/206 行 120W×1；scrollback 中的 120W（45 行）得 590 字节 120W×1 | `wrap_chunk_visible.png`、`wrap_chunk_clipboard.txt`、`wrap_copyall_clipboard.txt`、`wrap_scrollback_clipboard.txt` | 通过（修复后） |
| 链接点按确认（明文 URL） | 明文 `https://example.com/c5/plain?x=1` 弹 `Open link?`，完整显示 URL；Cancel 可取消 | `link_plain.png` | 通过 |
| 链接点按确认（OSC 8 一致） | OSC 8 锚文本 = URL `https://example.com/m` → 弹层显示完整 URL，无警告 | `link_match.png` | 通过 |
| 链接点按确认（OSC 8 不一致警告） | 锚文本 `Click here`、真实 URL `https://example.com/real-target?token=abc123456789&next=/after` → 弹层显示**真实 URL 全文** + 警告行 `Warning: the displayed anchor text differs from the real URL: Click here` | `link_mismatch.png` | 通过 |
| 查询类转义不回送 | `query_probe.py` 发送 18 条查询/设置序列（DA1/DA2/DSR5/CPR6/DECRQM2004/DECRQSSm/XTVERSION/XTWINOPS 18t·21t/FOCUS_IN/FOCUS_OUT/OSC52_READ/OSC10·11·4 查询/OSC0·2 标题/DECID），全部 `recv=0 hex=`；同时键栏 ESC 回传 `recv=1 hex=1b`（证明通道正常） | `query_result.txt`、`query_screen.png`、`query_probe.py` | 通过（直连 shell） |
| 配色/字号/帮助/OSC 52 等其余渲染律 | 见 C-1（三主题三字号截图矩阵、帮助页全文）、D 段 OSC 52；本段不重复 | C-1 证据 | 引用 |

#### 5.3 C-5 期间发现并修复的问题

1. **软换行复制未还原逻辑行（两层根因 + 三处修复，`PATCHES.md` 第 15 条）**
   - 现象：120 个 W 在 44 列折 3 行（44/44/32），Copy visible/Copy all 后剪贴板仍是 3 行独立 44/44/32。
   - 根因 ①（Kotlin）：行 `softWrapped` 取自**下一行**的 libvterm `continuation`，该位只有下一行开始后才置位；长行分块到达时 damage 在行间被处理，每行更新时下一行 continuation 尚不存在。修复：`TerminalEmulatorImpl.updateLine` 同时读取 `getLineContinuation(row)`，在本行更新时刷新前一行的 `softWrapped`。
   - 根因 ②（libvterm）：`Terminal.cpp` 未启用 reflow（默认 false），`screen.c resize_buffer` 在非 reflow 分支仍执行 `new_lineinfo[new_row].continuation = (new_row > new_row_start)`，而 1:1 映射下 `new_row == new_row_start` 恒成立 → 每次 resize 把全部 continuation 清 0；键盘弹出/收起触发 rows resize，软换行标记被抹掉。修复：非 reflow 时直接复制旧行 `VTermLineInfo`。
   - 根因 ③（回调）：libvterm `sb_pushline` 回调恒读 row 1 的 continuation，resize 一次推多行时错误。修复：`pushScrollbackLine` 优先取 `currentLines[0].softWrapped`（由 `updateLine` 维护）。
   - 复测：分块 120W 在键盘显示/隐藏 resize 后、Copy all、scrollback 中均还原为单个 120W 行（见 §5.2）。

2. **键盘开合后 CJK 行在 scrollback 中乱码/丢字（`PATCHES.md` 第 15 条末条）**
   - 现象：打印 `中文选区测试-甲乙丙丁` 后开合键盘（resize），scrollback 中该行变成 `中甲` / `中选测-甲丙`；Copy all 同样得到残缺文本；当前屏最新行正常。
   - 根因：scrollback 行以**压缩形式**存 cell（每字符一个 cell，宽字符 `width=2`），`popScrollbackLine` 把它们按连续下标填回 `ScreenCell[]`；libvterm `resize_buffer` 的 `sb_popline` 回填循环按 `pos.col += cell.width` 前进，宽字符重叠导致取到错误列。键盘收起（18→35 行）触发从 scrollback 弹回即中招。
   - 修复：`popScrollbackLine` 按 `cell.width` 展开到列位置（宽字符第二列与行尾填空白 cell）。
   - 复测（最终构建 `bb6e6208…`）：`ROW01..ROW30` 中 ROW03/15/28 为 CJK，键盘开合两轮后截图 3 行完整（`cjk_pop_after_resize.png`），Copy all 630 字节/31 行含 3 条完整 CJK（`cjk_pop_clipboard.txt`）；软换行回归复测 120W 仍为单行（`wrap_chunk_clipboard_popfix.txt`）；查询转义复跑全 0 字节且 ESC=1b。

3. **运行中连接被 sshd 断开：`Unexpected SSH packet ... in the current protocol state`（发现，未修复）**
   - 现象：长按/重连尝试等时刻连接被服务端断开，App 进入 `Connection lost — reconnecting / Attempt 1 · next retry in 0s` 或 `Connection timed out or port unreachable / Connection failed: shell-open-failed / Retry`；点 Retry 或 force-stop 重启后恢复。
   - sshd 日志样本（本机 Debian 13）：`error: Received disconnect from <Fire TV>:2: Unexpected SSH packet SSH_MSG_CHANNEL_DATA in the current protocol state`（另见 `SSH_MSG_GLOBAL_REQUEST`），多次复现于 22:14–22:22。
   - 初步判断：依赖 `sshlib 0.4.0` 客户端在 keepalive ping/重连/通道写并发时发送了协议状态不允许的包；本仓不含 sshlib 源码，未定位/未修复。**影响 B 段重连稳定性与 C-6 异常帧回验，列为 C-6 待排查项**（C-6 的异常帧截图可复用本次真实触发帧）。

#### 5.4 说明与未确认项

- **tmux 与查询转义**：本项以直连普通 shell（tmux 关）为准；前序在 tmux 会话内观察到查询响应可能来自 tmux 服务端自身，故验收采用直连路径。
- **Select All 语义**：`SelectionManager.selectAll(rows, cols)` 选区范围为可见屏 `(0,0)-(rows-1,cols-1)`，**不含 scrollback**；18 行样本（键盘显示）复制得可见 10 个非空行（LINE10..LINE17 + `最后一行-中文测试` + 提示符，404 字符，`selectall_clipboard.txt`）。首次在 LINE 模式旧选区上点 Select All 曾只复制到 `ht.`（3 字节），18 行样本重测正常；原因未复现。
- **底部边缘自动滚动未确认**：长按拖到底部边缘保持 3s 后松手 Copy 剪贴板为空（0 字节），选区范围裁剪原因未定位；顶部边缘自动滚动已实测通过（见 §5.2）。
- **OSC 8 在 tmux 路径**：前序 tmux 会话内 OSC 8 不一致点击异常未定因，本次直连 shell 三例（明文/一致/不一致警告）均符合预期，以直连结果为准。
- **引导行**：关闭后仅靠 `ssh_terminal_guide` prefs 的 `guide_dismissed` 控制，卸载重装/清数据后会再次出现一次（设计即「首次」）。

#### 5.5 单元测试与校验（本段改动后复跑）

- `:feature:ssh:testDebugUnitTest`：**263 tests / 0 failures / 0 errors / 25 skipped**（含 pop 修复后复跑；跑后已 `git checkout -- docs/evidence/ssh/A/screenshots/` 还原被测试改写的基线截图）。
- `checkTranslations`：12 modules / 1704 strings 全部有译文；`uiTokenCheck`：14 文件既有 dp 债在基线内、无字面色；`motionTokenCheck`：88 文件全部使用 Motion。

#### 5.6 结果与说明

- C-5 验收项（手势三件、首次引导只出现一次、scrollback 上限、链接/OSC 8 确认、查询类转义不回送）**已验证**（Fire TV 真机）。主验证构建 `1f64db62…` 上完成全项；最终构建 `bb6e6208…`（新增 pop 宽字符修复）复测了软换行、CJK scrollback 开合、查询转义、选区溢出菜单，其余项代码路径未变。
- 附带发现并修复 2 个真机渲染缺陷（软换行复制拆分、CJK scrollback 弹回乱码），均已写入 `PATCHES.md` 第 15 条；发现 1 个未修复的 sshd 协议错误（§5.3-3），留给 C-6 回验与后续排查。
- 底部边缘自动滚动、首次 Select All 异常两项如实记为未确认/未复现，不虚报。

### [C-6] B 段状态 UI 回验（连接中五步 / 重连倒计时 / 五类异常帧 / 会话弹层）

#### 6.1 真机环境与验证包

- 设备/显示同 §0：Fire TV AFTKRT（Android 11 / API 30），`wm size 1080x2400` + `wm density 480`（**3 px/dp，360×800dp**），`font_scale=1.0`，dark 主题，默认输入法搜狗 11.36。
- **连接 fixture（paramiko）**：本机 `/tmp/c6/c6_ssh_server.py` 绑定 `127.0.0.1`，Fire TV 经 `adb reverse tcp:<port> tcp:<port>` 访问；C-6 **未走本机 sshd**（C-5 §5.3-3 的 sshd 协议错误仍未修复，见 §6.4）。端口与行为：2225 silent（无 tmux 标记）、2226 auth-delay 8s + reject（认证拒绝）、2227 host key `hk_b` + silent（指纹变更）、2231 start-delay 20s（停在 Host key 步骤）、2232 marker-screen（返回 `screen` 标记，无 tmux 开关降级为 screen）、2228 marker（重连倒计时，采集后已停）。主机密钥指纹：`hk_a = SHA256:vS3cdpAczVsY91DDS3Gq0zyiyJDiCMe4t5ozvXAO820`、`hk_b = SHA256:9MHFGglF07M9a9HA9tTEIS/SNtp+OHTabtUX20YCbJ8`（`c6/server-logs.txt` 摘录 6 端口日志）。
- **fixture 主机**（Fire TV 上仅含脱敏 fixture，不含真实主机/IP）：`fixture-dns`（`no-such-host.invalid:22`）、`fixture-dialtimeout`（`192.0.2.1:22`）、`fixture-refused`（`localhost:2229` 无监听）、`fixture-authfail`（`localhost:2226`）、`fixture-mismatch`（`localhost:2227`，已信任 `hk_a` 后服务端改 `hk_b`）、`fixture-nomux`（`localhost:2225`）、`fixture-hang`（`localhost:2231`）、`fixture-reconnect`（`localhost:2228`）、`fixture-screen`（`localhost:2232`）、`fixture-preflight`（`localhost:2233`，未存密码）。除 `fixture-preflight` 外均为密码认证已存 `SvTestPass123!`、tmux 默认开、Direct。
- 验证包：`com.justnpcx.starveil.spike`（debug + 临时 `SSH_FEATURE_ENABLED=true`，验后还原；不覆盖正式版）。
  - 主采集构建：`app-armeabi-v7a-debug.apk` md5 `f919322b5c8484df32ab4724f68328bf`（含 `connect()` 清旧 `isCurrent` 修复），C-6 大多数真机截图在此包采集。
  - FGS 修复第一版：md5 `012bba23968ec1bf30b3af6510407ffd`（`retained-banner.png` 在此包采集；该版仍复现 FGS 崩溃，见 §6.3-2）。
  - **最终构建**：md5 `6287068eaf8afce2426082ab01f6c3da`（FGS 第二版修复；已装 Fire TV 并核对）。原生库 `libjni_cb_term.so` md5 `f4cec46eaf07f283856d27d8023e274e` 未变。
- **Robolectric 补充帧**（当前源码树，`SshStateFramesTest`，`@Config(sdk=[34], qualifiers="en-rUS-w360dp-h800dp-xxhdpi")` + `@GraphicsMode(NATIVE)`，`view.draw(Canvas)` 输出 PNG）：`connect-step-preflight-password-en-360dp.png`、`connect-step-auth-key-branch-en-360dp.png`、`connect-step-auth-2fa-branch-en-360dp.png`（真机 PREFLIGHT 阶段被密码输入弹层遮挡无法干净冻结，见 §6.4）。
- 证据目录：`docs/evidence/ssh/C/c6/`（25 张 PNG + `server-logs.txt`）。

#### 6.2 验收逐条对账

| 验收项 | 实测 | 证据 | 结论 |
|---|---|---|---|
| 连接中五步：Preflight | 密码主机第一步激活；密码认证分支文案（含手动输入密码提示，无「永不弹密码框」类文案） | `connect-step-preflight-password-en-360dp.png`（Robolectric） | 通过（渲染补充） |
| 连接中五步：Dial | `fixture-dialtimeout`（`192.0.2.1`）：Preflight 绿（已完成）/ Dial 主题色激活 | `connect-step-dial.png` | 通过 |
| 连接中五步：Host key | `fixture-hang`（2231 `start-delay 20`）：Preflight 绿 / Dial 绿 / Host key 主题色激活，停在拨号后指纹交换前 | `connect-step-hostkey.png` | 通过 |
| 连接中五步：Authenticate | `fixture-authfail`（2226 `auth-delay 8`）：Host key 绿 / Authenticate 主题色激活 | `connect-step-auth.png` | 通过 |
| 连接中五步：Session restore | `fixture-nomux`（2225 silent）：前四步完成 / Session restore 主题色激活 | `connect-step-session-restore.png` | 通过 |
| 认证方式分支文案 | 公钥认证分支出现 `ssh_auth_branch_key`（写明公钥验证，不出现密码文案）；`password_2fa` 分支出现 `ssh_auth_branch_2fa`（同时提及密码与二次验证） | `connect-step-auth-key-branch-en-360dp.png`、`connect-step-auth-2fa-branch-en-360dp.png`（Robolectric） | 通过（渲染补充） |
| 重连倒计时（退避 + 抖动） | 杀 2228 服务器并移除 reverse 后：`Attempt 1 · next retry in 0s` → `Attempt 3 · next retry in 1s` → `Attempt 5 · next retry in 12s`（1/2/4/8/15/30/60s ±20% 序列；15s 档 ±20% 落在 12–18s）；标题 `Connection lost — reconnecting`，按钮 `Reconnect now` / `Cancel reconnect` | `reconnect-countdown-attempt1.png`、`reconnect-countdown-attempt3.png`、`reconnect-countdown.png` | 通过 |
| 重连按钮：Reconnect now | 点按后立即发起下一次尝试，倒计时进入下一档 `Attempt 7 · next retry in 58s`（60s 档 ±20%）；已真机实测，截图仅在 `/tmp` 未归档 | §6.4 记录 | 通过（未归档截图） |
| 重连按钮：Cancel reconnect | 点按后停止重连并进入 Retained 帧：`Restore` + `End`；无横幅（`cancelReconnectInternal` 不设 banner，既有 E2E 测试 `assertNull(retained.banner)`，按设计） | `cancel-reconnect-retained.png` | 通过 |
| 五类异常：DNS | `fixture-dns`：`Cannot resolve the address` / `Check the address in the host edit page, or the local DNS used when connecting directly.` / `Retry` | `error-dns.png` | 通过 |
| 五类异常：超时/端口 | `fixture-dialtimeout`（`192.0.2.1` 不可达）与 `fixture-refused`（`localhost:2229` 无监听）均为 `Connection timed out or port unreachable` / `Check the port and the server firewall, and whether the proxy or node is running.` / `Retry` | `error-timeout-port.png`、`error-refused.png` | 通过 |
| 五类异常：认证 | `fixture-authfail`：`Authentication failed` / `Authentication was rejected by the server: …` / `Retry`；连续 3 次失败后进入 permanent：Warning 图标 + `Authentication failed 3 times in a row; automatic retry is stopped to avoid triggering fail2ban.` + 主按钮 `I am sure it is right — retry manually` | `error-auth.png`、`error-auth-stopped.png` | 通过 |
| 五类异常：指纹变更 | ① SUSPENDED 帧：`Waiting for your confirmation to reconnect` / `Needs fingerprint confirmation` / `Dialling is paused. Tap to confirm and continue reconnecting.` / `Confirm and reconnect`；② Host key mismatch 页：`Host key mismatch — connection blocked`、`Trusted on this device SHA256:vS3cdp…`（`Trusted on 12/27/26 10:21 AM · Local verification`）、`Presented by the server SHA256:9MHFGglF07M9a9HA9tTEIS/SNtp+OHTabtUX20YCbJ8`、`Replace trusted fingerprint (hardened)` 三项、未勾选时 `Update trust` 禁用、`Cancel` | `suspended-hostkey.png`、`error-hostkey-mismatch.png` | 通过 |
| 五类异常：无 tmux 降级 | `fixture-nomux` 连接成功（Connected）并显示横幅 `No tmux or screen on the server; …`（键盘收起后整幅可见） | `banner-no-multiplexer.png` | 通过 |
| 会话弹层 | `Sessions · 4`：副行 `切换不重连，任务在服务器上继续跑。`；行 `hostName · tmuxName` + `route · state · current/-`（Disconnected (kept) / Failed / Connected · Current）+ 行尾 `End`；底部 `New session`、`Done` | `session-sheet.png` | 通过 |
| 会话弹层全状态 + 唯一 Current | `Sessions · 6`：Connected · - / Disconnected (kept) · - / Waiting for confirmation · - / Failed · - / Failed · - / Connected · Current —— 仅当前会话一行带 `Current` | `session-sheet-all-states.png` | 通过 |
| 结束确认三态 | tmux：`End this session? The tmux session on the server will be killed (tmux kill-session).`；screen：`…The screen session on the server will quit.`；无复用器：`End this session? Without tmux or screen only the connection is closed; tasks on the server are not stopped.` | `end-confirm-tmux.png`、`end-confirm-screen.png`、`end-confirm-plain.png` | 通过 |
| 断开确认 | `Disconnect this session?` / `The session stays in the list as disconnected. If tmux or screen is running, the task keeps running on the server.` / `Disconnect` | `disconnect-confirm.png` | 通过 |
| Retained 帧与横幅 | 顶栏副行 `Disconnected · Direct · svtest@loc…`，横幅 `Disconnected. If tmux is running, the task keeps running on the server.` + `fixture-nomux · svtest@localhost / Direct · starveil` + `Restore` + `End`（`012bba23…` 采集） | `retained-banner.png` | 通过 |
| 顶栏副行状态词 | `statusText = connected ? Connected : Disconnected`（`SshTerminalScreen.kt`）：仅已连接显示 `Connected`、其余显示 `Disconnected`；任务书行 45 仅定义「已连接 / 已断开」两状态词，按现状记录（Connecting 期间显示 `Disconnected` 属设计取值，见 §6.4） | 各真机截图顶栏 | 记录 |

#### 6.3 C-6 期间发现并修复的问题

1. **新建会话后会话弹层出现两个 `Current`，终端屏仍显示旧会话**
   - 现象：已有会话 A 时连接主机 B，`Sessions` 弹层中 A、B 两行均带 `Current`，终端内容仍为 A。
   - 根因：`connect()` 经 `store.createSession` 在 DB 清掉旧行的 `is_current`，但未同步内存中其他 runtime 的 `isCurrent`/`entity.isCurrent`。
   - 修复（`SshConnectionManager.kt` `connect()`）：创建新 runtime 前遍历 `runtimes.values`，置 `r.isCurrent = false` 并 `entity = entity.copy(isCurrent = 0)`，随后 `publishAll()`。
   - 复测：`session-sheet.png`（`Sessions · 4`）与 `session-sheet-all-states.png`（`Sessions · 6`）仅一行 `Current`；单测 `connect reuses a host row while newSession opens a second row and switchSession moves current` 增加内存与 DB `isCurrent` 断言。

2. **连接快速失败时进程崩溃回 Home：`RemoteServiceException: Context.startForegroundService() did not then call Service.startForeground()`**
   - 现象：点连 `fixture-dns`（DNS 立即失败）或快速停止连接时 App 崩溃退回 Home；logcat `Bringing down service while still waiting for start foreground: ServiceRecord{… SshForegroundService}`，异常 `android.app.RemoteServiceException: Context.startForegroundService() did not then call Service.startForeground()`。
   - 根因：`connect()` 调 `platform.startForegroundService()` 后循环很快失败 → `maybeStopForeground()` → `context.stopService(...)`，在服务 `onStartCommand` 调 `startForeground()` 之前就把服务拉下，Android 11 将其判为 FGS 启动违约并杀进程。
   - 修复第一版（`012bba23…`）：`SshForegroundService.onCreate()` 增加 `startInForeground(0, 0)`；`startLoop(userInitiated=true)` 统一负责启动 FGS（覆盖 connect/restore/Retry/manualRetry）；去掉 `connect()/restoreSession()` 的显式启动。**仍复现**（外部 `stopService` 仍会抢跑）。
   - 修复第二版（最终 `6287068e…`）：**彻底删除外部停服务路径**——移除 `SshSessionPlatform.stopForegroundService()` 接口与 `AndroidSshSessionPlatform` 实现、`SshConnectionManager.maybeStopForeground()` 及全部 8 处调用；服务由自身 collector 在 `active <= 0` 时 `stopSelf()`；`onCreate()` 与 `onStartCommand()` 均调用 `startInForeground(...)`；`startLoop()` 在 `userInitiated` 时调用 `platform.startForegroundService()`。同时修复了 Retry / manualRetry 成功连接后不启动保活 FGS 的问题（原仅 `connect()` 启动）。
   - 复测（最终包）：`fixture-dns` 首次连接（秒失败）与点 `Retry` 后进程均存活（pid 32188）、logcat 无 FATAL，错误帧正常显示 `Cannot resolve the address / Retry`。单测新增 `retry and manual retry start the foreground service again`（`platform.starts` 1→2→3）；`SshConnectionManagerE2ETest` / `SshConnectionManagerTest` 移除 `stops` 相关断言与 fake。

#### 6.4 说明与未确认项

- **PREFLIGHT 帧用 Robolectric 渲染补充**：密码主机在 PREFLIGHT 阶段即弹出 `ManualPassword` 模态对话框盖住五步卡片（真机 `/tmp/c6/preflight.png` 仅见变暗背景），无法干净冻结；改由 `SshStateFramesTest` 以当前源码树渲染 PREFLIGHT 与 KEY / 2FA 两个认证分支共 3 帧（非真机截图，已在文件名标注 `en-360dp`）。
- **顶栏 Connecting 期间显示 `Disconnected`**：`statusText = connected ? Connected : Disconnected`（`SshTerminalScreen.kt`）；任务书行 45 只定义已连接/已断开两状态词，未定义连接中状态词，按现状记录，不判缺陷。
- **Cancel reconnect 后 Retained 帧无横幅**：`cancelReconnectInternal` 不设 `rt.banner`，E2E 测试 `cancelReconnect on established session retains row and stops retries` 明确断言 `banner == null`，按设计；正常 `Disconnect` 路径会设 `SessionBanner.Retained(USER_DISCONNECT)` 并显示横幅（`retained-banner.png`）。
- **sshd 协议错误仍未修复**：C-5 §5.3-3 的 `Unexpected SSH packet … in the current protocol state`（sshlib 0.4.0）本段未定位/未修复；C-6 全部状态帧改用 paramiko fixture + `adb reverse` 采集，未走本机 sshd 路径，该问题保留为后续排查项。
- **Reconnect now 截图未归档**：真机实测 `Attempt 7 · next retry in 58s`（进入 60s 档 ±20%），截图仅存 `/tmp`，未复制入 `c6/`；`Reconnect now` 按钮可见于 `reconnect-countdown*.png`。
- **保活 FGS 通知未单独截图**：通知文案（`%1$d sessions kept alive` / `Tap to open the terminal, or disconnect all` / `Open terminal` / `Disconnect all` 及 suspended 变体）已在字符串与 `SshForegroundService` 中实现；C-6 以修复 FGS 崩溃与重试启动路径为验证重点，通知栏未单独截图归档。
- **会话总数上限 8 时点主机行无反馈**：达到 8 个会话后点主机行无反应、无提示（需先在 `Sessions · N` 弹层结束旧会话）；C-6 检查清单外观察项，记录不判。
- 脱敏：所有归档截图仅含 fixture 主机名/地址（`localhost`、`192.0.2.1`、`no-such-host.invalid`、`example.com`）与合成指纹 `hk_a`/`hk_b`，无真实主机信息。

#### 6.5 单元测试与校验（本段改动后复跑）

- 新增 `SshStateFramesTest` 3 例（PREFLIGHT / KEY 分支 / 2FA 分支）；`SshConnectionManagerFollowupTest` 新增 `retry and manual retry start the foreground service again` 并补充 isCurrent 断言。
- `:feature:ssh:testDebugUnitTest`：**267 tests / 0 failures / 0 errors / 25 skipped**（31 个 XML；跑后已 `git checkout -- docs/evidence/ssh/A/screenshots/` 还原被测试改写的基线截图）。
- `checkTranslations`：12 modules / 1704 strings 全部有译文；`uiTokenCheck`：14 文件既有 dp 债在基线内、无字面色；`motionTokenCheck`：88 文件全部使用 Motion。

#### 6.6 结果与说明

- C-6 验收项（连接中五步含认证分支、重连倒计时与 Reconnect now/Cancel reconnect、五类异常帧 DNS/超时端口/认证/指纹/无 tmux 降级、会话弹层、结束确认三态、断开确认、Retained 横幅）：**已验证**（Fire TV 真机为主；PREFLIGHT 与 KEY/2FA 认证分支 3 帧为 Robolectric 渲染补充，已注明）。
- 附带发现并修复 2 个真机缺陷（新会话双 `Current`、FGS 启动竞态崩溃 + Retry/manualRetry 不重启 FGS），均已补单测；FGS 最终构建 `6287068e…` 复验首次连接与 Retry 均不崩溃。
- 未修复/未归档项（sshd 协议错误、Reconnect now 截图、FGS 通知截图、会话上限无提示）如实记录，不虚报。

## 2. 体积增量与 16KB 对齐（S0 门 3 口径）

- 口径：基线 worktree `/root/starveil-s0`（`1d8e49c4` = B 合并后 main）与 `/root/starveil-c` 在同一主机/JDK/SDK 执行 `./gradlew :app:assembleRelease --no-daemon`（产物 unsigned）；压缩后增量 = APK 字节差，未压缩增量 = APK 内全部条目 `file_size` 总和差。基线与 C 提交态均为 `SSH_FEATURE_ENABLED = false`。

### 2.1 提交态（flag=false）

| ABI | 基线 APK 字节 | C APK 字节 | 压缩增量 | 基线未压缩总和 | C 未压缩总和 | 未压缩增量 |
|---|---:|---:|---:|---:|---:|---:|
| arm64-v8a | 37,537,778 | 38,003,505 | +465,727 B（+0.444 MiB） | 90,394,071 | 93,504,405 | +3,110,334 B（+2.966 MiB） |
| armeabi-v7a | 37,563,634 | 37,969,875 | +406,241 B（+0.387 MiB） | 84,662,075 | 86,920,069 | +2,257,994 B（+2.153 MiB） |
| x86_64 | 39,091,054 | 39,532,546 | +441,492 B（+0.421 MiB） | 94,260,511 | 97,090,981 | +2,830,470 B（+2.699 MiB） |

- 说明：flag=false 时 R8 把不可达的 SSH 代码进一步剥离（C 的 `classes.dex` 6,937,592 B，基线 7,429,288 B，−491,696 B；sshlib 依赖类不在 DEX），因此该口径会低估 SSH 真实成本。按门 3「防摇掉低估」另测 flag=true 口径如下（临时改 flag 构建，验后已还原 false 并核对文件内容）。

### 2.2 防摇掉低估（flag=true 临时构建，已还原）

| ABI | 基线 APK 字节 | C flag-on APK 字节 | 压缩增量 | 未压缩增量 |
|---|---:|---:|---:|---:|
| arm64-v8a | 37,537,778 | 38,920,737 | +1,382,959 B（+1.319 MiB） | +4,027,566 B（+3.841 MiB） |
| armeabi-v7a | 37,563,634 | 38,887,107 | +1,323,473 B（+1.262 MiB） | +3,175,226 B（+3.028 MiB） |
| x86_64 | 39,091,054 | 40,449,778 | +1,358,724 B（+1.296 MiB） | +3,747,702 B（+3.574 MiB） |

- 判定：两种口径下三 ABI 压缩/未压缩增量均 **≤ 4 MiB 达标**（flag-on 未压缩 arm64 3.841 MiB 最接近上限）。

### 2.3 组件预算与 16KB 对齐

- **终端库 ≤ 1.0 MiB**：`libjni_cb_term.so` 压缩后 arm64 916,216 B / armv7 856,723 B / x86_64 891,985 B（原始 3,560,648 / 2,708,308 / 3,280,784 B，deflate 存储）；termlib DEX 上界 130,157 B（flag-on DEX 解析：95 类、815 方法；code 88,290 B + class_data 6,874 B + class_def 3,040 B + 所引用 string/type/proto/field/method 表项上界 31,953 B，共享表重复计入属上界）。合计 arm64 **1,046,373 B（0.998 MiB）** / armv7 **986,880 B（0.941 MiB）** / x86_64 **1,022,142 B（0.975 MiB）**，三 ABI 均回到 ≤ 1.0 MiB（S0 spike 口径 1.005 MiB 超 4,885 B 已消除，**无需裁剪**，保留 scrollback 10000 / DECSET 2004 / 查询响应抑制等全部补丁）。
- **SSH 库 ≤ 1.5 MB**：C 未新增/升级 sshlib 依赖（B 已测 ~509 KB）；**crypto ≤ 0.8 MB**：未新增（BouncyCastle 既有，tink ~4 KB）；**字体增量 ≤ 0.7 MB**：0（仅 JetBrains Mono，另两款隐藏）。
- **16KB 对齐**：`zipalign -c -P 16 -v 4` 对基线 3 个、C flag-off 3 个、C flag-on 3 个共 9 个 APK 全部 `Verification successful`；新增 native `libjni_cb_term.so` 通过 16KB 对齐检查。
- 体积累计：基线 `1d8e49c4`（B 合并后）；C 相对基线 flag-off 压缩 +0.387～0.444 MiB / 未压缩 +2.153～2.966 MiB，flag-on 压缩 +1.262～1.319 MiB / 未压缩 +3.028～3.841 MiB，均 ≤ 4 MiB/ABI。历史段：S0 spike 相对 `db4094d9` 压缩 +1.72～1.78 MiB；B 相对 `680480e8` 三 ABI 均 +0.959 MiB；C 相对 `1d8e49c4` 如上。

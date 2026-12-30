# 任务书：v1.0.23 收口版（H-2 真机验收 + 1.0.22 遗留收口 + 发版 1.0.23）

基线：main `6631389fe7d998a9674265e07c4f13311d96336b`（PR #218 合并后）/ versionName `1.0.22` / versionCode `10022` / tag `v1.0.22`→`0dd0d5d6`。开工先 fetch 复核 HEAD 与 `app/build.gradle.kts` 的 `appVersionName`；若 main 已前进但未含本册改动，以最新 main 为基线并在 PR 首行声明；若 `versionName ≥ 1.0.23` 且 tag `v1.0.23` 已存在则停工上报。分支/PR 已存在则复用续跑；工作区不干净先声明清单、只动本任务文件。

来源：1.0.22 发版后遗留项——`docs/evidence/ssh/H/evidence.md` H-2 真机清单 9 项、16KB 页设备安装运行未执行、正式 Release APK 真机安装未执行、arm64/x86_64 无设备未执行；`docs/recordings/1.0.22-l-20261230/manifest.md` 的 L 段自决与未宣称项；`docs/32-release-checklist-1.0.23.md`。**本版为维护/收口版本，不新增功能面；`docs/16-dual-mode-ux.md`、`docs/17-benchmark-report.md` 仍受 M6/M7 门禁约束，不在本册范围；内核版本、订阅逻辑、协议实现不得改动。**

规则：**禁止提问，一次到位**。按 A→B→C→D→E→F 分段 PR 自动跑完：每段可独立提交、独立合并、独立回滚，逐段合并后下一段从新 main 开分支（分支名 `feat/1.0.23-a` … `feat/1.0.23-f`），合并方式 merge commit、由执行者自行合并；CI 绿 = 该 PR 全部必需 checks success（含 Build）。每段 PR 首行 `基线 SHA: <当前 main merge commit SHA>`，正文附 unit/Robolectric 测试命令与通过/失败数、证据 manifest 链接、自决与新发现；Build success 不替代测试证据。验收全部二值（过/不过/未执行）；未执行项必须写明原因与已有替代证据，**不得把未执行写成通过**。

屏宽口径 360dp×800dp、页边距 16dp、内容宽 328dp、内容左列 x=16、内容右列 x=344；fontScale 验收档 1.0/1.3/1.5/2.0；截图默认 zh-Hans + 浅色，另注明面加 en/zh-Hant/深色/纯黑；RTL 面强制布局方向并注明。证据目录 `docs/recordings/1.0.23-<a..f>-<YYYYMMDD>/` 入仓，文件名 `面-状态-fontScale-locale-方向-主题`，附 `manifest.md` 逐验收项映射截图/断言名。真机一律用 Fire TV Stick 4K Max（AFTKRT，Android 11 / API 30，armeabi-v7a）；测试包必须用 `.spike` 等后缀包名，不覆盖正式包 `com.justnpcx.starveil`，验后按规则卸载并恢复 IME/`wm size`/`wm density`/`font_scale`/删除临时文件。公开仓库不得出现真实节点链接/域名/密钥/凭据/局域网 IP/构建机绝对路径；截图敏感信息重绘为 TEST-NET `192.0.2.x`；`scripts/leak-scan.sh` 必须 clean。新数值一律落既有 token（`StarveilSpacing`/颜色/字阶/圆角），禁 raw `dp`/`sp`/hex 撞 `uiTokenCheck` 与 design-ratchet。同类扫分母对账：grep 总命中 = 改 + 豁免 + 已合规，逐处列文件:行号 + 判定 + 理由；扫出同类新项本段一并修，不得留待下轮。

## §0 全局冻结、禁止事项与决策规则

### 0.1 冻结不回退（本册明改处除外）
1.0.22 z71 合并整改全部成果不回退：节点页控件行无框纯文字整体下拉（组名 · 节点数 + 线条 chevron）、手动/自动带主题下划线、单组与搜索无组头、全 App 唯一 `InlineChevron` 光学居中、DNS 五视图口径与共享异常空态、诊断页与全 App 输入框统一、二级页 52+12 标题律、SSH 空态单一 CTA 与 `StarveilEmptyState`/`StarveilGroupHeading` 统一、终端随主题、SFTP 目录操作、长文本单行省略与 `heightIn(min)`、P2/P3 清扫结果；SSH 一期红线（后台不断任务、免重输凭据、回来即在、中文拼音组合上屏）与二期 I–M 功能不得回退；冷灰 + 五主题色、深色/纯黑、字体与间距 token、三语无英文占位不得回退。

### 0.2 全册硬禁（design-ratchet 守）
1. 禁止重复组头；2. 禁止字形箭头 `⌄`/`›`/`>`/`∨`/`⌵` 或实心三角；3. 禁止平行设计系统；4. 禁止写死雾紫/主题色 hex 充当 accent；5. 禁止裸 `sp`、裸 `dp`（token 定义文件除外）、无 `fontFamily` 的 `TextStyle`、复制粘贴的组标签/空态/箭头实现；6. 禁止死按钮/死入口/死行/死箭头；7. 禁止空态重复 CTA；8. 禁止输入框硬黑边/冗余粘贴按钮/Material 实心图标混入线图标体系；9. 禁止放大元素填屏/均匀等距/常驻「刚刚」文案；10. 禁止探针采样冒充真实分流数据。

### 0.3 本册额外硬禁
- 禁止顺带改 sing-box 内核版本、`.kernel-version`、订阅解析/刷新逻辑、协议配置实现（本册无相关条目）。
- 禁止在真机验收中绕过安全门禁（如为测试关闭自签证书拒绝、跳过指纹确认、关闭 FLAG_SECURE）；测试用 fixture 凭据/地址仅用合成值与 TEST-NET。
- 禁止用单元测试/Robolectric 结果冒充真机通过；Fire TV 无法覆盖的项（生物识别、DocumentsUI、百度/vivo 输入法）保持「未执行/待真机」并记录替代证据。
- 禁止修改 `docs/evidence/ssh/H/evidence.md` 中已通过项的既有结论；只允许追加/更新本版验收记录或在新证据目录记录，并在 H-2 表注明「1.0.23 复核」。
- 禁止在文档/证据中写入真实局域网 IP、构建机绝对路径（如构建机用户目录）；核验命令使用占位符或环境变量。

### 0.4 未覆盖细节自决规则
按最小改动、与既有设计语言一致、可测试优先自决，并写入该段 PR「自决记录」；涉及产品行为变更、数据格式/迁移、内核/协议/订阅的，不自行扩大范围，记录为「新发现」留给用户裁决。

## A 段：H-2 真机验收（Fire TV 可覆盖项）

目标：在 Fire TV AFTKRT 上逐项实走 H-2 清单中可在该设备验证的项目，产出截图/日志/时间记录；发现缺陷列入 B 段。

- [ ] A-1 终端完整帧：`.spike` 包连接本地临时 OpenSSH fixture（2222，测试账号/密码仅临时设置），验证中文组合 + 键栏 + 候选栏共存、候选栏出现且键栏不被挤出/遮挡、上屏文本正确、终端可滚动；截图 + `logcat` 无 FATAL。
- [ ] A-2 后台/锁屏保活（含 1 小时）：Fire TV HOME/待机 1 小时，记录会话保持或按退避自动重连、通知与 tmux 会话状态；记录起止时间、关键日志；若无法达到 1 小时须注明实际时长与原因。
- [ ] A-3 KS 阻断预检与存量杀断：Kill Switch 阻断且代理未起时连接前明确阻断、零拨号；开启 KS 时存量会话被断开并有明示；截图 + 日志（用本地 fixture/临时配置，不接真实节点）。
- [ ] A-4 指纹变更红色页：更换本地 sshd fixture 主机密钥后重连，进入 `HostKeyMismatch` 红色页，不自动信任，需用户确认；截图 + 日志。
- [ ] A-5 OSC 52 逐主机：每台主机独立开关/策略生效，远端写剪贴板与本地复制互不影响，超限有提示；截图/UI dump + 日志。
- [ ] A-6 WebDAV 同步：真机配置 https WebDAV、测试连接、同步/合并/暂停/恢复/吊销全流程与文案符合 G 段。若无法提供可信 https 测试服务（应用拒绝自签证书，禁止绕过），该项记「未执行」并附既有单测/Robolectric 证据与原因；不得用 http 或自签降级冒充。
- [ ] A-7 Argon2 解锁耗时：同步口令/密钥库解锁在 Fire TV 上实测并记录 ms，确认不 ANR；截图/日志或计时记录。
- [ ] A-8 三输入法红线格：按 S0b 红线格在 Fire TV 可用输入法（FireTVIME / 搜狗）逐格验证组合、上屏、删除、候选、英文/数字切换、回车；百度输入法/vivo 真机矩阵记「未执行」并注明（用户既定 Fire TV 设备规则）。

证据：`docs/recordings/1.0.23-a-YYYYMMDD/`（`manifest.md` + 截图/日志/计时），逐项写「过/不过/未执行」及原因；不得修改既有 H-2 表结论，在 manifest 中映射 H-2 编号。

## B 段：A 段缺陷修复与 H-2 不可覆盖项处置

目标：修复 A 段实走发现的缺陷；对 Fire TV 不可覆盖项给出明确结论与替代证据；回写 H-2 复核状态。

- [ ] B-1 缺陷修复：逐条列出 A 段发现的缺陷（编号、现象、根因、修复提交、回归测试）；P0（崩溃/阻断失效/数据丢失/凭据泄漏）必修；P1（核心交互/视觉错位）必修；P2/P3 同类扫出的新项本段一并修并记账。
- [ ] B-2 生物识别/设备凭据门禁：Fire TV 无生物识别硬件、无 `CONFIRM_DEVICE_CREDENTIAL` 可解析 Activity → 记录「未执行」；确认既有单测/Robolectric 覆盖仍在且通过，不宣称真机通过。
- [ ] B-3 DocumentsUI/SAF：Fire TV 无 DocumentsUI → 记录「未执行」；确认既有单测/Robolectric 覆盖仍在且通过，不宣称真机通过。
- [ ] B-4 H-2 复核记录：更新 `docs/evidence/ssh/H/evidence.md`（追加 1.0.23 复核小节，不改旧结论）或在 `docs/recordings/1.0.23-b-YYYYMMDD/manifest.md` 给出 9 项逐项状态表（过/不过/未执行 + 证据路径 + 原因）；9 项编号与原表一致。
- [ ] B-5 回归：修改触及的模块跑对应 `testDebugUnitTest` + `checkTranslations`/`uiTokenCheck`/`motionTokenCheck`/`leak-scan`/`design-ratchet`，失败 0。

证据：`docs/recordings/1.0.23-b-YYYYMMDD/`；H-2 9 项状态表 + 缺陷修复清单 + 测试命令/通过失败数。

## C 段：1.0.22 发布遗留与安装核验

目标：补齐 1.0.22 未执行的安装/16KB 核验，且不破坏用户正式包使用。

- [ ] C-1 正式 Release APK 真机安装：在 Fire TV 上用正式 `armeabi-v7a` Release APK 升级正式包（记录安装前版本，预期 `1.0.21 / 10021` → `1.0.23 / 10023`），验证 `primaryCpuAbi=armeabi-v7a`、启动 `MainActivity`、首页环/节点页/SSH 主机/DNS 五视图/终端打开，`logcat` 无 FATAL；记录 `dumpsys package` 版本与签名。若发版前无法拿到 1.0.23 正式包，则先用 1.0.22 正式包完成安装核验，1.0.23 发版后按 F 段复核；不得用 debug 包冒充正式包。
- [ ] C-2 16KB 对齐复核：三 ABI release APK `zipalign -c -P 16 -v 4` exit 0；ELF `PT_LOAD` 对齐 arm64/x86_64 为 0x4000；尝试 16KB 页模拟器/设备安装运行（本机无 KVM/模拟器/设备则记录「未执行」及环境检查输出，不宣称通过）。
- [ ] C-3 `arm64-v8a` / `x86_64` 真机安装：无对应设备则保持「未执行」并记录，不宣称通过。
- [ ] C-4 发布资产核验模板：记录 `gh release view`、`sha256sum -c SHA256SUMS`、`apksigner verify --print-certs`（期望 `CN=Starveil, O=justnpcx, C=CN` / SHA-256 `f904a41789da412e7b235934e13b6d72969930ef29840cf304649d670d0b268c`）、`aapt2 dump badging` 核验结果，供 F 段使用。

证据：`docs/recordings/1.0.23-c-YYYYMMDD/`；`docs/11-device-verification.md` 追加 v1.0.23 核验节（明确区分正式包/debug 包、已执行/未执行）。

## D 段：全量质量门与清扫

- [ ] D-1 全量单测：14 个含测试模块（`core:model`、`core:data`、`core:subscription`、`core:kernel`、`core:probe`、`core:ui`、`feature:dashboard`、`feature:profiles`、`feature:editor`、`feature:rules`、`feature:logs`、`feature:settings`、`feature:ssh`、`app`）逐模块串行 `testDebugUnitTest`，记录 tests / failures / errors / skipped / classes，失败数 0；受本机内存约束命令模板：
      `GOMAXPROCS=2 ./gradlew --no-daemon --max-workers=1 -Dorg.gradle.jvmargs="-Xmx1536m -Dfile.encoding=UTF-8 -XX:+UseParallelGC" -Dkotlin.daemon.jvmargs="-Xmx1280m" :<module>:testDebugUnitTest`
- [ ] D-2 构建与静态检查：`:app:assembleDebug` BUILD SUCCESSFUL（三 ABI）；`checkTranslations` 全绿（记录 modules/strings）；`uiTokenCheck` 0 raw dp / no literal colours；`motionTokenCheck` 全绿；`scripts/leak-scan.sh` clean；`scripts/design-ratchet.py` 0 violations；`scripts/design-ratchet.test.py` fixture 全过；`lintDebug` 无新增 error。
- [ ] D-3 清扫：A/B 段触及区域的死代码、未使用字符串（三语同步）、占位/原型/一期二期字样、未用 import、跳过的测试说明；同类扫分母对账（grep 总命中 = 改 + 豁免 + 已合规）。
- [ ] D-4 副作用清理：测试运行重写的 tracked docs 资产 `git checkout --` 还原；未跟踪杂图删除；仅保留本版新增证据目录与 release notes。
- [ ] D-5 证据：`docs/recordings/1.0.23-d-YYYYMMDD/test-results.txt`、`checks.txt`、`gradle-checks.txt`。

## E 段：文档与发布准备

- [ ] E-1 `app/build.gradle.kts`：`appVersionName` 由 `1.0.22` → `1.0.23`（`versionCode` 自动派生 `10023`；确认 minor/patch < 100）。
- [ ] E-2 `CHANGELOG.md`：`## [Unreleased]` 归档为 `## [1.0.23] — YYYY-MM-DD`，写明本版实际完成的 H-2 复核结论、缺陷修复、未执行项（不把未执行写成已通过）。
- [ ] E-3 新增 `docs/release-notes/v1.0.23.md`，简体中文 / 繁體中文 / English 三语齐全，内容与 CHANGELOG 一致，无原型/一期/二期字样。
- [ ] E-4 `README.md` / `README.en.md` 版本行更新 1.0.23（不动截图资产，除非本版明确要求）；About/许可如有变更三语同步。
- [ ] E-5 `docs/11-device-verification.md` 写入 v1.0.23 正式包安装/冒烟与未执行项；`docs/32-release-checklist-1.0.23.md` 逐项勾选并注明证据路径（发版前除发版项外应可勾）。
- [ ] E-6 源码/资源/文档扫描：无「原型/一期/二期/phase one/phase 1/later segment/后续段」残留；无真实节点/凭据/局域网 IP/构建机路径；`leak-scan` clean。

## F 段：发版 1.0.23 与收尾

- [ ] F-1 发版前确认 main 全量 unit/Robolectric + Build 绿；A–E 段证据 manifest 齐全并汇总链接入本段 PR。
- [ ] F-2 annotated tag `v1.0.23` 打在发版 commit（main merge commit），推送触发 `release.yml`；记录 tag object 与 peeled commit。
- [ ] F-3 等 `Release` workflow success，记录 run id；核验 `draft=false`、`prerelease=false`、`make_latest=true`；Release 正文为 `docs/release-notes/v1.0.23.md` 三语内容。
- [ ] F-4 下载全部资产：`starveil-v1.0.23-{arm64-v8a,armeabi-v7a,x86_64}.apk` + `SHA256SUMS`；`sha256sum -c SHA256SUMS` 全 OK；`apksigner verify --print-certs` 三包签名指纹与 1.0.22 一致；`aapt2 dump badging` 三包 `versionCode='10023' versionName='1.0.23'`、`package='com.justnpcx.starveil'`。
- [ ] F-5 若 C-1 尚未用 1.0.23 正式包执行，则本段用正式 Release `armeabi-v7a` 包完成安装/启动/核心路径冒烟并记录；`arm64-v8a`/`x86_64`/16KB 页设备仍按「未执行」记录。
- [ ] F-6 回填发版核验：`docs/recordings/1.0.23-f-YYYYMMDD/release-verification.txt` + `manifest.md` + `docs/11-device-verification.md`，走独立 PR（基线为发版 commit），CI 绿后合并。
- [ ] F-7 收尾：删除远端/本地分支（`feat/1.0.23-*` 与记录 PR 分支）；清理临时目录/下载的 APK/临时 sshd/sing-box/QA 服务；确认 Fire TV 正式包未被 `.spike` 覆盖且环境已恢复；输出最终中文交付报告（二值结论、测试数、证据路径、tag/Release 链接与资产、自决与未宣称项）。

## 验收总表（二值）

| 项 | 通过标准 | 证据 |
|---|---|---|
| A-1..A-8 | 每项有「过/不过/未执行」结论与证据/原因 | `docs/recordings/1.0.23-a-YYYYMMDD/manifest.md` |
| B-1..B-5 | 缺陷修复有提交与回归；H-2 9 项状态表齐全；未覆盖项不宣称通过 | `docs/recordings/1.0.23-b-YYYYMMDD/` |
| C-1..C-4 | 正式包安装核验（或注明未执行）、16KB 对齐复核、ABI 未执行声明 | `docs/recordings/1.0.23-c-YYYYMMDD/`、`docs/11-device-verification.md` |
| D-1..D-5 | 全量测试失败 0；静态检查全绿；清扫对账；副作用还原 | `docs/recordings/1.0.23-d-YYYYMMDD/` |
| E-1..E-6 | 版本 1.0.23/10023、CHANGELOG/三语 notes/README/清单/扫描全过 | E 段 PR + 证据目录 |
| F-1..F-7 | tag 指向发版 commit、Release 三 ABI+SHA256SUMS 可下载且校验通过、核验回填、清理完成 | `docs/recordings/1.0.23-f-YYYYMMDD/release-verification.txt` |

## 来源覆盖对账（逐项销账）

| 来源 | 项 | 映射段 | 处理口径 |
|---|---|---|---|
| H-2 清单 | 1 终端完整帧 | A-1 | Fire TV 实走 |
| H-2 清单 | 2 三输入法红线格 | A-8 | Fire TV 可用输入法实走；百度/vivo 未执行并注明 |
| H-2 清单 | 3 后台/锁屏保活 1h | A-2 | Fire TV 实走（记录实际时长） |
| H-2 清单 | 4 KS 阻断预检与存量杀断 | A-3 | Fire TV 实走 |
| H-2 清单 | 5 指纹变更红色页 | A-4 | Fire TV 实走（本地 fixture 换 key） |
| H-2 清单 | 6 OSC 52 逐主机 | A-5 | Fire TV 实走 |
| H-2 清单 | 7 WebDAV 同步 | A-6 | 可行则实走；不可行记录未执行 + 单测证据，禁绕过 https |
| H-2 清单 | 8 密钥库生物识别 | B-2 | Fire TV 无硬件 → 未执行 + 单测/Robolectric 证据 |
| H-2 清单 | 9 Argon2 解锁耗时 | A-7 | Fire TV 实测 ms |
| 1.0.22 遗留 | 16KB 页安装运行未执行 | C-2 | 复核对齐 + 尝试，无环境则未执行 |
| 1.0.22 遗留 | 正式 Release APK 真机安装未执行 | C-1 / F-5 | 正式包升级核验 |
| 1.0.22 遗留 | arm64/x86_64 真机安装未执行 | C-3 | 无设备保持未执行 |
| 发布清单 | 1.0.23 清单 0–6 节 | E-5 / F | 逐项勾选并留证据 |

## 自决与未覆盖项记录要求
- 每段 PR 的「自决记录」逐条写：决定、理由、影响范围；「新发现」单列，不并入本册改动。
- 所有未执行项集中列在 `docs/recordings/1.0.23-f-YYYYMMDD/manifest.md` 的「未宣称/未执行」表，并在最终交付报告原样复述。

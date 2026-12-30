# 1.0.22 L 段验收记录（发版 1.0.22）

- 基线 SHA: `812242e5948f4bae0850508f5be617df835ac65e`（K 段 PR #215 合并后的 main）
- 分支: `feat/1.0.22-l`
- 日期: 2026-12-30
- 范围: versionName 1.0.22 / versionCode 10022、CHANGELOG 与三语 Release notes、发布文案与注释清理、全量单测与构建、Fire TV 真机 1.0.22 冒烟、A–K 证据汇总与来源覆盖对账
- 证据目录: `docs/recordings/1.0.22-l-20261230/`
  - `version-evidence.txt`：`app/build.gradle.kts`、debug 构建产物 `output-metadata.json`、aapt2 badging、真机安装包版本
  - `test-results.txt`：全量 14 模块 `testDebugUnitTest` 命令与通过/失败/跳过数
  - `checks.txt`：leak-scan / design-ratchet / fixture tests 输出
  - `gradle-checks.txt`：checkTranslations / uiTokenCheck / motionTokenCheck 输出
  - `l4-*.png`：Fire TV 真机 1.0.22 冒烟截图（360dp×800dp，zh-Hans，浅色；终端固定深色）
- 发版前全量构建与测试命令模板（受本机内存约束逐模块串行执行）:
  `GOMAXPROCS=2 ./gradlew --no-daemon --max-workers=1 -Dorg.gradle.jvmargs="-Xmx1536m -Dfile.encoding=UTF-8 -XX:+UseParallelGC" -Dkotlin.daemon.jvmargs="-Xmx1280m" :<module>:testDebugUnitTest`

## L-1 versionName 1.0.22、versionCode 旧值 +1

| 项 | 值 | 证据 |
| --- | --- | --- |
| versionName | `1.0.22`（基线 `1.0.21`） | `app/build.gradle.kts:37`；`version-evidence.txt` |
| versionCode | `10022`（旧值 `10021` + 1，派生式 `1*10000 + 0*100 + 22`） | `app/build/outputs/apk/debug/output-metadata.json` 三 ABI 均 `versionCode=10022`；`version-evidence.txt` |
| 构建产物 | 三 ABI debug APK `1.0.22 / 10022`；Fire TV 冒烟包 `com.justnpcx.starveil.spike` `versionCode=10022 versionName=1.0.22` | `aapt2 dump badging` 输出；`version-evidence.txt` |

## L-2 tag `v1.0.22` 与 Release 资产

- tag `v1.0.22` 在 L 段 PR 合并后的 main 发版 commit 上创建并推送（沿用 1.0.21 先例：tag 指向 main merge commit，触发 `.github/workflows/release.yml`）。
- Release 资产沿用 1.0.21 先例：`starveil-v1.0.22-{arm64-v8a,armeabi-v7a,x86_64}.apk` + `SHA256SUMS`，签名沿用仓库 secrets 中的 release keystore（`CN=Starveil, O=justnpcx, C=CN`）。
- Release notes 通过新增的 `docs/release-notes/v1.0.22.md`（zh-Hans / zh-Hant / en 三语齐全）发布；`.github/workflows/release.yml` 新增 `Compose release body` 步骤：tag 对应 notes 文件存在时用其正文，否则回退原通用英文说明（不改变旧 tag 行为）。
- 发版后核验（2026-12-30，命令与输出见 `release-verification.txt`）：
  - tag `v1.0.22`（annotated，tag object `43f2c906`）→ 发版 commit `0dd0d5d6f59a31ea8a2ad1cc000f28bacb6b58ee`（PR #216 merge commit）。
  - Release workflow run `52692961527`（`Release`，event `push`，headSha `0dd0d5d6`）conclusion `success`，全部步骤通过。
  - Release `v1.0.22` published 2026-12-30T06:23:25Z，`draft=false`、`prerelease=false`，正文为 `docs/release-notes/v1.0.22.md` 三语内容。
  - 资产齐全可下载：`SHA256SUMS`（290 B）、`starveil-v1.0.22-arm64-v8a.apk`（40,522,184 B）、`starveil-v1.0.22-armeabi-v7a.apk`（40,488,662 B）、`starveil-v1.0.22-x86_64.apk`（42,051,249 B）；下载后 `sha256sum -c SHA256SUMS` 三个全 `OK`。
  - 签名与 1.0.21 一致：三个 APK `apksigner verify --print-certs` 均为 `CN=Starveil, O=justnpcx, C=CN`，SHA-256 `f904a41789da412e7b235934e13b6d72969930ef29840cf304649d670d0b268c`；`aapt2 dump badging` 三包均 `versionCode='10022' versionName='1.0.22'`、`package='com.justnpcx.starveil'`。

## L-3 全量测试与静态检查（失败数 0）

- 全量 `testDebugUnitTest`（14 个含测试模块，串行逐模块实跑，见 `test-results.txt`）：
  **2085 tests, 0 failures, 0 errors, 31 skipped**（`core/kernel` 2 skipped；`feature:ssh` 29 skipped 为既有 fixture/环境条件跳过，如 2222/2223 监听与真机条件）。
- 模块明细：core/model 129、core/data 237、core/subscription 65、core/kernel 209、core/probe 52、core/ui 189、feature/dashboard 162、feature/profiles 105、feature/editor 25、feature/rules 65、feature/logs 16、feature/settings 110、feature/ssh 636、app 85（共 342 个测试类）。
- 构建：`:app:assembleDebug` BUILD SUCCESSFUL（三 ABI）；`checkTranslations` 12 modules / 2296 strings 全部已翻译；`uiTokenCheck` 0 raw dp / no literal colours；`motionTokenCheck` 131 files；`scripts/leak-scan.sh` clean；`scripts/design-ratchet.py` 8 rules / 0 violations；`scripts/design-ratchet.test.py` 18 tests OK。
- CI：L 段 PR 的 `Build` 工作流执行全量 `./gradlew testDebugUnitTest --no-daemon --rerun-tasks`、`assembleDebug`、`lintDebug` 与上述静态检查（结果见 PR checks）。

## L-4 安装 1.0.22 冒烟（Fire TV 真机）

- 设备：Fire TV Stick 4K Max（AFTKRT，Android 11 / API 30，armeabi-v7a），`192.168.50.118`。
- 安装包：`com.justnpcx.starveil.spike`（1.0.22 / 10022，debug + 临时 `applicationIdSuffix=".spike"`，验后已还原源码并卸载；正式包 `com.justnpcx.starveil` 1.0.21 / 10021 未覆盖）。
- 环境：临时 `wm size 1080x2400` / `wm density 480`（360dp×800dp）、应用语言切简体中文、主题切白天；临时禁用 FireTVIME/SogouIME 以稳定输入注入，验后已恢复默认输入法 `com.amazon.tv.ime/.FireTVIME`、`wm size/density reset`、`font_scale=1.0`，删除 `/sdcard/ui.xml`。
- 冒烟过程无 Starveil FATAL / crash（`logcat` 12-30 无 FATAL EXCEPTION；`dumpsys package` 版本 1.0.22 / 10022 与 1.0.21 / 10021 并存）。

| 验收面 | 结果 | 截图 / 说明 |
| --- | --- | --- |
| 首页环 | 过 | `l4-home-ring-1.0-zh-Hans-ltr-light.png`：圆环、无节点提示、未选择节点行、四底栏 tab；无错位 |
| 节点页控件行 | 过 | `l4-nodes-control-row-1.0-zh-Hans-ltr-light.png`：去框纯文字整体下拉「全部 · 1 个节点」+ 线条 chevron，手动/自动切换带主题下划线；单组「不分组 · 1 个节点」组头与节点卡正常 |
| SSH 主机空态 | 过 | `l4-ssh-hosts-empty-1.0-zh-Hans-ltr-light.png`：单一「添加第一台主机」CTA 居中空态卡 |
| SSH 主机列表 | 过 | `l4-ssh-hosts-list-1.0-zh-Hans-ltr-light.png`：添加 `Lab`（svtest@192.168.50.218:2222，直连）后列表行/副行正常；地址已脱敏为 TEST-NET `192.0.2.218` |
| 终端打开 | 过 | `l4-terminal-connected-1.0-zh-Hans-ltr-dark.png`：本机临时 OpenSSH fixture（端口 2222，`svtest`）密码认证 + 首次主机指纹信任后进入终端，顶栏「已连接 · 直连 · svtest@…」、键栏与终端输出正常；IP 已脱敏为 `192.0.2.218` |
| DNS 五视图 | 过 | `l4-dns-all-1.0-zh-Hans-ltr-light.png`、`l4-dns-anomaly-empty-1.0-zh-Hans-ltr-light.png`、`l4-dns-recent-1.0-zh-Hans-ltr-light.png`、`l4-dns-most-1.0-zh-Hans-ltr-light.png`、`l4-dns-slowest-1.0-zh-Hans-ltr-light.png`：五颗纯文字单选切换正常、异常空态共享组件、最近/最常/最慢分组行正常，无崩溃无明显错位 |

脱敏说明：真机截图中测试主机地址 `192.168.50.218` 用 Pillow 重绘替换为 TEST-NET `192.0.2.218`；终端输出仅含临时 fixture banner 与提示符，无真实节点/凭据。

## A–K 各段验收证据 manifest 汇总

| 段 | 范围 | manifest（main） | 结论 |
| --- | --- | --- | --- |
| A | 节点控件行、组头、自动测速 | [`docs/recordings/1.0.22-a-20261229/manifest.md`](../1.0.22-a-20261229/manifest.md) · [GitHub](https://github.com/justnpcx/starveil/blob/main/docs/recordings/1.0.22-a-20261229/manifest.md) | 过 |
| B | 唯一 InlineChevron、箭头清零、展开行为 | [`docs/recordings/1.0.22-b-20261229/manifest.md`](../1.0.22-b-20261229/manifest.md) · [GitHub](https://github.com/justnpcx/starveil/blob/main/docs/recordings/1.0.22-b-20261229/manifest.md) | 过 |
| C | DNS 五视图口径与异常空态 | [`docs/recordings/1.0.22-c-20261229/manifest.md`](../1.0.22-c-20261229/manifest.md) · [GitHub](https://github.com/justnpcx/starveil/blob/main/docs/recordings/1.0.22-c-20261229/manifest.md) | 过 |
| D | 诊断页四修、全 App 输入框统一 | [`docs/recordings/1.0.22-d-20261229/manifest.md`](../1.0.22-d-20261229/manifest.md) · [GitHub](https://github.com/justnpcx/starveil/blob/main/docs/recordings/1.0.22-d-20261229/manifest.md) | 过 |
| E | 二级页 52+12 标题律、终端 7 子页顶栏 | [`docs/recordings/1.0.22-e-20261229/manifest.md`](../1.0.22-e-20261229/manifest.md) · [GitHub](https://github.com/justnpcx/starveil/blob/main/docs/recordings/1.0.22-e-20261229/manifest.md) | 过 |
| F | SSH 主机空态单一 CTA、图标 1.5、统一空态与组头 | [`docs/recordings/1.0.22-f-20261229/manifest.md`](../1.0.22-f-20261229/manifest.md) · [GitHub](https://github.com/justnpcx/starveil/blob/main/docs/recordings/1.0.22-f-20261229/manifest.md) | 过 |
| G | 形态数值统一、字阶与字体、组件层收口 | [`docs/recordings/1.0.22-g-20261229/manifest.md`](../1.0.22-g-20261229/manifest.md) · [GitHub](https://github.com/justnpcx/starveil/blob/main/docs/recordings/1.0.22-g-20261229/manifest.md) | 过 |
| H | 终端随主题、SFTP 目录操作、场景删除线图标 | [`docs/recordings/1.0.22-h-20261229/manifest.md`](../1.0.22-h-20261229/manifest.md) · [GitHub](https://github.com/justnpcx/starveil/blob/main/docs/recordings/1.0.22-h-20261229/manifest.md) | 过 |
| I | 长文本单行省略、固定高度改 heightIn(min) | [`docs/recordings/1.0.22-i-20261229/manifest.md`](../1.0.22-i-20261229/manifest.md) · [GitHub](https://github.com/justnpcx/starveil/blob/main/docs/recordings/1.0.22-i-20261229/manifest.md) | 过 |
| J | 图标体系、行为反馈、P2/P3 清扫 | [`docs/recordings/1.0.22-j-20261230/manifest.md`](../1.0.22-j-20261230/manifest.md) · [GitHub](https://github.com/justnpcx/starveil/blob/main/docs/recordings/1.0.22-j-20261230/manifest.md) | 过 |
| K | 八项零容忍设计棘轮与违规样本 fixture | [`docs/recordings/1.0.22-k-20261230/manifest.md`](../1.0.22-k-20261230/manifest.md) · [GitHub](https://github.com/justnpcx/starveil/blob/main/docs/recordings/1.0.22-k-20261230/manifest.md) | 过 |

## 来源覆盖对账（逐项销账）

| 来源 | 映射段 | 销账结果 | 证据 manifest |
| --- | --- | --- | --- |
| z59 十项（1/4 → A1，2 → A2，3 → A3，5 → B，6/7 → D1，8/9 → C1，10 → E1） | A1/A2/A3/B/D1/C1/E1 | 全部验收项过 | A（A1-1..A3-5）、B（B1-1..B3-3）、C（C1-1..C1-4）、D（D1-1..D1-4）、E（E1-1..E1-4） |
| z60 三项（P0 → F1，P1 图标 → F2，P1 空态 → F3） | F1/F2/F3 | 全部验收项过 | F（F1-1..F1-3、F2-1..F2-2、F3-1..F3-2） |
| z61 P1（G1/G2/G3、H1、F4、E1、B1、H3、H2） | G1/G2/G3/H1/F4/E1/B1/H3/H2 | 全部验收项过 | G（G1/G2/G3）、H（H1-1..H3-1）、F（F4-1..F4-2）、E（E1-1..E1-4）、B（B1-1..B1-4） |
| z61 P2/P3（J1/J2/J3、I2、D2、F3） | J1/J2/J3/I2/D2/F3 | 全部验收项过 | J（J1-1..J3-4）、I（I2-1..I2-2）、D（D2-1..D2-2）、F（F3-1..F3-2） |
| z62（A1/F1） | A1/F1 | 过 | A（A1）、F（F1） |
| z63（A1/A3/I1/D1） | A1/A3/I1/D1 | 过 | A（A1/A3）、I（I1-1..I1-2）、D（D1） |
| z65（A1 数值） | A1 | 过 | A（A1-1..A1-7 量测值） |
| z66（A2） | A2 | 过 | A（A2-1..A2-5） |
| z67（A1 去框） | A1 | 过 | A（A1-1、A1-6） |
| z68（A1 整体单元） | A1 | 过 | A（A1-1、A2-4） |
| z69（A1 居中点计数） | A1 | 过 | A（A1-2、A2-2） |
| z70（B1） | B1 | 过 | B（B1-1..B1-4） |

## L 段变更与自决记录

1. **版本与发布文案**：`app/build.gradle.kts` `appVersionName` 1.0.21 → 1.0.22（`appVersionCode` 自动派生 10022）；`README.md` / `README.en.md` 版本行更新 1.0.22；`CHANGELOG.md` 将 `[Unreleased]` 归档为 `## [1.0.22] — 2026-12-30` 并补齐 z71 A–F 条目（此前仅 G–K 有条目），覆盖节点控件行去框纯文字整体下拉、手动/自动、单组无组头、线条 chevron 光学居中、DNS 五视图口径、诊断页、二级页 52+12、SSH 空态单一 CTA 与统一设计语言、终端随主题、SFTP 目录操作、长文本/大字号、P2/P3 清扫、棘轮。
2. **三语 Release notes**：新增 `docs/release-notes/v1.0.22.md`（zh-Hans / zh-Hant / en）；`release.yml` 新增 `Compose release body`（有 `<tag>.md` 用之，否则回退原通用正文）并改用 `body_path`。属 L 段发布流水线必要改动，不影响内核/订阅/协议。
3. **发布文案与原型/一期二期字样清理**：`feature/ssh` 三语 `ssh_help_server_body`、`ssh_import_error_certificate`、`ssh_import_error_curve`、`ssh_webdav_help_body` 去除 phase one / phase 1 / 一期 / 第一阶段 / 第一階段；删除死代码 `Placeholders.kt`、`PlaceholdersTest.kt` 及 8 个未使用占位字符串（三语同步删除，`checkTranslations` 2296 strings 通过）；清理 `RulePacks.kt`、`SshInSession.kt`、`SshKeyParser.kt`、`WebdavTransport.kt`、`SshSyncService.kt`、`feature/rules` strings 注释中的 phase 字样。生产源码/资源扫描无「一期/二期/原型/phase one/phase 1/later segment/后续段」残留。
4. **全量测试执行方式**：受本机 12GiB 内存约束，未一次性跑根 `testDebugUnitTest`，按模块串行执行并逐模块清空 `build/test-results/testDebugUnitTest` 强制重跑（342 个测试类，2085 tests / 0 fail / 0 err / 31 skipped）；CI PR 侧仍按原流程跑根 `testDebugUnitTest --rerun-tasks`。
5. **Fire TV 冒烟包与脱敏**：使用 `.spike` debug 后缀包（1.0.22 / 10022）避免覆盖用户正式版 1.0.21；临时修改 `app/build.gradle.kts` 加 `applicationIdSuffix` 后已还原（提交树无后缀）。测试主机为临时本机 OpenSSH fixture（2222，测试账号 `svtest`，验后停掉 sshd）；截图中测试地址重绘为 `192.0.2.218`。
6. **测试副作用清理**：测试运行重写的 tracked docs 资产已 `git checkout --` 还原；未跟踪杂图已删除；仅保留本段证据目录与 `docs/release-notes/v1.0.22.md`。

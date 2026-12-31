# Starveil v1.0.23 发版检查清单

- 适用版本：`1.0.23`（`versionName = "1.0.23"`，`versionCode = 10023`）
- 基线：`main` @ `af342b58a63784694a50ebd338ee833f918a77b9`（v1.0.22 发版记录 PR #217 合并后）
- 使用方式：逐项勾选；未执行项必须明确写「未执行」并说明原因，不得以「已完成」冒充。
- 参考先例：`docs/12-release.md`、`docs/recordings/1.0.22-l-20261230/manifest.md`、`docs/11-device-verification.md`

## 0. 开工前确认

- [x] 确认 v1.0.23 变更范围/任务书；范围未确认前不开工、不夹带（证据：`docs/33-task-1.0.23.md`）
- [x] 确认不改内核版本、订阅逻辑、协议实现（除非任务书明确要求）（证据：本版提交未触及 `.kernel-version`/订阅/协议实现）
- [x] 确认当前 `main` 基线与各段 PR 首行 `基线 SHA: <当前 main merge commit SHA>`（证据：PR #220–#223 首行基线 SHA；E 段基线 `75785dfe`）
- [x] 确认所有新增数值落在既有 token（`StarveilSpacing` / 颜色 / 字阶 / 圆角），不引入 raw `dp` / `sp` / hex（证据：`uiTokenCheck` 0 raw dp / no literal colours）
- [x] 确认公开仓库不出现真实节点链接/域名/密钥/凭据/节点名（夹具用 `example.com`、TEST-NET `192.0.2.x`、合成密钥）（证据：`leak-scan: clean`）
- [x] 确认 §0.2 全册硬禁未回退（重复组头、字形箭头、平行设计系统、写死主题色、死按钮/死入口、空态重复 CTA、输入框硬黑边等）（证据：`design-ratchet: 8 rule(s), 0 violations`）
- [x] 确认 `scripts/design-ratchet.py` 规则与本版新增组件无冲突（证据：`design-ratchet.py` 0 违规、fixture 18 tests OK）

## 1. 版本与文案

- [x] `app/build.gradle.kts`：`appVersionName` 由 `1.0.22` 改为 `1.0.23`（`appVersionCode` 自动派生 `1*10000 + 0*100 + 23 = 10023`；确认 minor/patch < 100）
- [x] `CHANGELOG.md`：新增 `## [1.0.23] — 2026-12-31`，补齐本版全部用户可见变化与 H-2 复核结论
- [x] 新增 `docs/release-notes/v1.0.23.md`，简体中文 / 繁體中文 / English 三语齐全
- [x] `README.md` / `README.en.md` 版本行更新为 1.0.23（未动截图资产）
- [x] About / 版本 / 许可 / 归属信息无变更
- [x] 源码、资源、注释扫描无「原型 / 一期 / 二期 / phase one / phase 1 / later segment / 后续段」残留（证据：`docs/recordings/1.0.23-e-20261231/manifest.md` §E-6；历史 CHANGELOG 与任务书原文除外）
- [x] 无未使用的占位字符串/死代码（`checkTranslations: 12 modules, 2296 strings, all translated`）

## 2. 代码质量门（本地）

- [x] 本机构建前先看 `free -m`；受控内存命令模板（逐模块串行，禁止整仓 `testDebugUnitTest` 并行）：
      `GOMAXPROCS=2 ./gradlew --no-daemon --max-workers=1 -Dorg.gradle.jvmargs="-Xmx1536m -Dfile.encoding=UTF-8 -XX:+UseParallelGC" -Dkotlin.daemon.jvmargs="-Xmx1280m" :<module>:testDebugUnitTest`
- [x] 全量 14 模块单测（`core:model`、`core:data`、`core:subscription`、`core:kernel`、`core:probe`、`core:ui`、`feature:dashboard`、`feature:profiles`、`feature:editor`、`feature:rules`、`feature:logs`、`feature:settings`、`feature:ssh`、`app`），失败数 0（证据：main `75785dfe` CI Build run `52855245512` 的 `Unit tests` 步骤 `./gradlew testDebugUnitTest --no-daemon --rerun-tasks` success）
- [x] `:app:assembleDebug` BUILD SUCCESSFUL（三 ABI）（证据：CI Build run `52855245512`）
- [x] `checkTranslations` 全绿（12 modules，2296 strings）
- [x] `uiTokenCheck` 0 raw dp / no literal colours
- [x] `motionTokenCheck` 全绿（131 files）
- [x] `scripts/leak-scan.sh` clean
- [x] `scripts/design-ratchet.py` 0 violations；`scripts/design-ratchet.test.py` fixture 全过（18 tests OK）
- [x] `lintDebug` 无新增 error（证据：CI Build run `52855245512`）
- [x] 体积与对齐（如适用）：三 ABI APK 约 40.5/40.5/42.1 MB；`zipalign -c -P 16` 三包 rc=0；arm64/x86_64 ELF `PT_LOAD` 对齐 `0x4000`（证据：`docs/recordings/1.0.23-f-20261231/release-verification.txt`）
- [x] 测试副作用清理：被测试重写的 tracked docs 资产已 `git checkout --` 还原；未跟踪杂图已删除；仅保留本版新增证据与 release notes

## 3. 真机冒烟

- [x] 设备：Fire TV Stick 4K Max（AFTKRT，Android 11 / API 30，`armeabi-v7a`；连接地址按当前局域网记录，不写入仓库）
- [x] 构建 debug 冒烟包：临时在 `app/build.gradle.kts` 加 `applicationIdSuffix = ".spike"`，`versionName=1.0.23` / `versionCode=10023`，构建后还原源码（证据：A/F 段 `.spike` 验证与源码已还原）
- [x] 安装前记录正式包 `com.justnpcx.starveil` 版本；`.spike` 不覆盖正式包；验后确认正式包仍在且版本未变（证据：A 段记录 1.0.21 / 10021）
- [x] 临时 `wm size 1080x2400`、`wm density 480`（360dp×800dp）、`font_scale=1.0`；大字号/多语言/主题/RTL 由既有 Robolectric 证据覆盖（证据：`docs/recordings/1.0.23-a-20261230/manifest.md`）
- [x] 默认 `zh-Hans` + 浅色；终端面按其固定主题记录
- [x] 实走本版核心路径并截图（证据：`docs/recordings/1.0.23-a-20261230/`）
- [x] `logcat` 无 Starveil `FATAL EXCEPTION`（证据：A 段 manifest）
- [x] 截图敏感信息脱敏（真实 IP 重绘为 TEST-NET `192.0.2.x`；无真实凭据/节点）
- [x] 验后清理：卸载 `.spike`；恢复输入法 `com.amazon.tv.ime/.FireTVIME`；`wm size reset`、`wm density reset`、`font_scale 1.0`；删除临时文件；停止临时 sshd / fixture（证据：A 段 manifest §6 与本轮清理记录）
- [x] `pm list packages | grep justnpcx` 仅剩正式包（`com.justnpcx.starveil` 1.0.23）
- [x] 未执行项如实记录：H-2 真机清单 9 项、16KB 页设备安装运行、正式 Release APK 真机安装、`arm64-v8a` / `x86_64` 真机安装

## 4. 证据与 PR

- [x] 证据目录：`docs/recordings/1.0.23-a-20261230/`、`docs/recordings/1.0.23-e-20261231/` 已入仓（B/C/D/F 段按各自记录回填）
- [x] 每个 PR 首行 `基线 SHA: <当前 main merge commit SHA>`；正文附单测命令与通过/失败数、证据 manifest 链接、自决与新发现
- [x] 分支命名 `feat/1.0.23-<段>`（本段 `feat/1.0.23-e`）
- [x] CI `Build` 全绿（证据：main `75785dfe` Build run `52855245512` success；E 段 PR CI 见 PR checks）
- [x] 合并方式 merge commit（不 squash），记录 merge commit SHA（E 段 PR #224 merge `f25fa118`；发版 commit 即该 merge commit）
- [x] 删除远端与本地分支；`git fetch` 后核对 `HEAD == origin/main`（证据：`feat/1.0.23-e`、`feat/1.0.23-f`、`fix/cjk-terminal-render`、`fix/e2e-fixture-tests`、`fix/ssh-key-import-return` 远端/本地均已删除；`git fetch --prune` 后仅剩 `main`）

## 5. 发版

- [x] 发版前确认 `main` 全量 unit/Robolectric + Build 绿（main push Build run `52892566439` success）；A/E/F 段证据 manifest 已入仓，B/C/D 独立 manifest 未单独入仓（见 F manifest 未宣称表）
- [x] annotated tag `v1.0.23` 打在发版 commit `f25fa118`（tag object `38d9842e`），推送触发 `release.yml`
      `git tag -a v1.0.23 -m "Starveil v1.0.23 (<摘要>)"`
- [x] `Release` workflow run `52892581463` success
- [x] Release 状态：`draft=false`、`prerelease=false`、`releases/latest=v1.0.23`
- [x] Release 正文与 `docs/release-notes/v1.0.23.md` 三语内容一致（3080 字符）
- [x] 资产齐全：`starveil-v1.0.23-arm64-v8a.apk`、`starveil-v1.0.23-armeabi-v7a.apk`、`starveil-v1.0.23-x86_64.apk`、`SHA256SUMS`
- [x] 下载全部资产后 `sha256sum -c SHA256SUMS` 三个全 `OK`
- [x] `apksigner verify --print-certs` 三包均为 `CN=Starveil, O=justnpcx, C=CN`，SHA-256 `f904a41789da412e7b235934e13b6d72969930ef29840cf304649d670d0b268c`
- [x] `aapt2 dump badging` 三包均 `package='com.justnpcx.starveil'`、`versionCode='10023'`、`versionName='1.0.23'`
- [x] 16KB 对齐检查通过（`zipalign -c -P 16` 三包 rc=0；arm64/x86_64 ELF `PT_LOAD` 0x4000）
- [x] 正式 Release APK 真机安装核验：Fire TV `armeabi-v7a` 从 1.0.21/10021 升级到 1.0.23/10023，启动与核心路径冒烟通过，logcat 无 FATAL；终端登录未完成（见 F manifest）

## 6. 发版后收尾

- [x] 回填发版核验记录：`docs/recordings/1.0.23-f-20261231/release-verification.txt`、`manifest.md`、`docs/11-device-verification.md`
- [x] 核验记录走独立 PR（基线 `f25fa118`），CI 绿后合并
- [x] 清理：远端/本地分支、临时目录（下载的 APK、测试脚本）、临时 QA 服务、Fire TV 测试包与临时文件（证据：F manifest §清理记录）
- [x] 确认 Fire TV 正式包未受影响（仅剩 `com.justnpcx.starveil` 1.0.23；临时测试主机已删除；IME 已恢复）
- [x] 最终交付报告：各验收项二值结论、测试数、证据路径、tag/Release 链接与资产清单、自决与未宣称项（证据：`docs/recordings/1.0.23-f-20261231/delivery-report.md`）

## 7. 本版承接/待确认项

- [x] v1.0.23 范围已按 `docs/33-task-1.0.23.md` 确认：SSH 修复与 H-2 复核收口，不新增功能面
- [x] H-2 真机清单 9 项：A 段可覆盖项已复核；A-6、A-4 更新信任、百度/vivo、B-2/B-3 未执行并记录
- [x] 16KB 页设备安装运行：**未执行**（无设备；已完成对齐校验）
- [x] 正式 Release APK 真机安装：**已执行**（Fire TV `armeabi-v7a` 1.0.21 → 1.0.23）
- [x] `arm64-v8a` / `x86_64` 真机安装：**未执行**（无对应设备）

## 附：常用核验命令

```bash
export GH_TOKEN=<有 repo 权限的 GitHub token>

# tag 指向
gh api repos/justnpcx/starveil/git/refs/tags/v1.0.23 --jq '.ref + " " + .object.type + " " + .object.sha'
gh api repos/justnpcx/starveil/git/tags/<tag-object-sha> --jq '.tag + " -> " + .object.sha'

# Release 与资产
gh release view v1.0.23 --repo justnpcx/starveil --json tagName,targetCommitish,isDraft,isPrerelease,url,assets,body

# 下载并校验
mkdir -p /tmp/v1023-rel && cd /tmp/v1023-rel
gh release download v1.0.23 --repo justnpcx/starveil --pattern 'SHA256SUMS' --pattern '*.apk'
sha256sum -c SHA256SUMS
/opt/android-sdk/build-tools/36.0.0/apksigner verify --print-certs starveil-v1.0.23-armeabi-v7a.apk | grep -E 'certificate DN|SHA-256'
/opt/android-sdk/build-tools/36.0.0/aapt2 dump badging starveil-v1.0.23-armeabi-v7a.apk | head -1
```

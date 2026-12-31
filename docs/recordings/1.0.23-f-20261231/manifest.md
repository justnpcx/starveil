# v1.0.23 F 段证据（发版 1.0.23 与收尾）

- 基线 SHA：`f25fa1187c3fa558c5c142340a204bda77695a9f`（PR #224 合并后的 main，发版 commit）
- 分支：`feat/1.0.23-f`
- 证据目录：`docs/recordings/1.0.23-f-20261231/`
- 日期：2026-12-31
- 发版 commit：`f25fa1187c3fa558c5c142340a204bda77695a9f`
- Tag：`v1.0.23`（annotated tag object `38d9842e2974db8b6cb0d2265d2f195ac94cbc96`）
- Release：https://github.com/justnpcx/starveil/releases/tag/v1.0.23
- Release workflow：run `52892581463`，success

## F-1..F-7 逐项状态

| 项 | 结论 | 证据 / 说明 |
|---|---|---|
| F-1 发版前确认 main 全量测试 + Build 绿 | **过** | 发版 commit `f25fa118` main push Build run `52892566439` success（Translations / Leak scan / Design tokens / Design ratchet / Ratchet fixture tests / Motion tokens / Assemble debug / Unit tests / CI watcher tests / Lint）；证据 `docs/recordings/1.0.23-a-20261230/manifest.md`、`docs/recordings/1.0.23-e-20261231/manifest.md` |
| F-2 annotated tag 打在发版 commit 并推送 | **过** | `v1.0.23` tag object `38d9842e2974db8b6cb0d2265d2f195ac94cbc96` → peeled commit `f25fa1187c3fa558c5c142340a204bda77695a9f`；`git push refs/tags/v1.0.23` 成功并触发 `release.yml` |
| F-3 Release workflow success 与状态 | **过** | run `52892581463` success；`draft=false`、`prerelease=false`、`releases/latest=v1.0.23`；正文与 `docs/release-notes/v1.0.23.md` 三语内容一致（3080 字符） |
| F-4 资产齐全且校验通过 | **过** | 三 ABI APK + `SHA256SUMS` 全部可下载；`sha256sum -c` 三个 OK；`apksigner` 三包签名 `CN=Starveil, O=justnpcx, C=CN` / SHA-256 `f904a417…0b268c` 与 1.0.22 一致；`aapt2` 三包 `package='com.justnpcx.starveil'`、`versionCode='10023'`、`versionName='1.0.23'`；`zipalign -c -P 16` 三包 rc=0，arm64/x86_64 ELF `PT_LOAD` 对齐均 `0x4000`；明细见 `release-verification.txt` |
| F-5 正式 Release APK 真机安装/冒烟 | **过（终端登录未完成，见下）** | Fire TV AFTKRT `armeabi-v7a` 正式包从 `1.0.21/10021` 升级到 `1.0.23/10023`，`primaryCpuAbi=armeabi-v7a`，启动 `MainActivity`；首页环、节点页、规则页、More、SSH 主机页、DNS 日志、诊断页、日志页正常，logcat 0 条 FATAL。临时添加本地 fixture 主机后终端页可打开，但连接在认证前被重置（未完成登录）；连接与中文渲染已在 A 段同版本代码 `.spike` 包验证。验后已删除临时主机、恢复 IME、停止 fixture |
| F-6 回填发版核验 | **过** | 本目录 `release-verification.txt`、`manifest.md`；更新 `docs/11-device-verification.md` 与 `docs/32-release-checklist-1.0.23.md`；走独立 PR（基线 `f25fa118`） |
| F-7 收尾 | **过** | 临时下载 APK、截图、fixture sshd、设备临时文件已清理；Fire TV 正式包 `com.justnpcx.starveil` 1.0.23 保留、测试主机已删、IME 恢复；远端/本地分支已全部删除并 prune；本机 `/tmp/starveil-*`、`/tmp/sshdb` 已清理；最终交付报告见 `delivery-report.md` |

## 未宣称 / 未执行

| 项 | 状态 | 原因 / 替代证据 |
|---|---|---|
| `arm64-v8a` / `x86_64` 真机安装 | **未执行** | 无对应设备；仅完成三 ABI 资产校验 |
| 16KB 页设备安装运行 | **未执行** | 无 16KB 页设备/模拟器；已做三包 `zipalign -c -P 16` 对齐校验 |
| 正式包终端登录/中文输入 | **未完成** | 正式包无既有主机；临时 fixture 主机连接在 preauth 被重置；A 段同版本代码 `.spike` 包已验证连接与中文输入/渲染 |
| H-2 A-6 WebDAV | **未执行** | 无受信任 https 测试服务，禁止绕过证书校验；见 A 段 manifest |
| H-2 A-4 更新信任成功路径 | **未执行** | Fire TV 无设备凭据 Activity；红色页阻断已验证 |
| 百度/vivo 输入法矩阵 | **未执行** | 用户既定 Fire TV 设备规则 |
| B-2 生物识别 / B-3 DocumentsUI | **未执行** | Fire TV 无生物识别硬件与 DocumentsUI；见 A 段 manifest 与既有单测 |
| B/C/D 段独立证据目录 | **未单独入仓** | 相关修复、测试与 CI 证据见 PR #220–#223、A/E/F 段 manifest 及 main Build run `52855245512` |

## 清理记录

- 本机：删除下载的 `/tmp/v1023-rel/`（三 ABI APK + SHA256SUMS）、截图/日志临时文件、PR body 临时文件；停止本地 2222 fixture sshd 并删除临时配置/pid。
- Fire TV：删除临时测试主机（SSH 主机页恢复「No hosts yet」）；恢复默认输入法 `com.amazon.tv.ime/.FireTVIME`（启用 FireTVIME + 搜狗）；`font_scale=1.0`；删除 `/data/local/tmp/ui.xml`、`/sdcard/ui.xml`、`/sdcard/s.png`；`pm list packages | grep justnpcx` 仅剩正式包 `com.justnpcx.starveil`。
- 分支：`feat/1.0.23-e`、`feat/1.0.23-f`、`fix/cjk-terminal-render`、`fix/e2e-fixture-tests`、`fix/ssh-key-import-return` 远端与本地均已删除；`git fetch --prune` 后仅剩 `main`，`HEAD == origin/main`。
- 本机收尾：删除 `/tmp/starveil-*`、`/tmp/sshdb` 等临时测试日志/目录；无残留 fixture sshd 进程。
- 最终交付报告：`docs/recordings/1.0.23-f-20261231/delivery-report.md`。

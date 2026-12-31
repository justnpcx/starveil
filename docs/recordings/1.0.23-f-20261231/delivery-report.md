# Starveil v1.0.23 最终交付报告

- 日期：2026-12-31
- 当前 `main`：`2d2296b97a1d7a884660b7b0046fc9e001a658e4`
- 发版 commit：`f25fa1187c3fa558c5c142340a204bda77695a9f`（PR #224 合并）
- Tag：`v1.0.23`（annotated tag object `38d9842e2974db8b6cb0d2265d2f195ac94cbc96` → peeled `f25fa1187c3fa558c5c142340a204bda77695a9f`）
- Release：https://github.com/justnpcx/starveil/releases/tag/v1.0.23
- Release workflow：run `52892581463`，success
- main push CI（发版 commit）：run `52892566439`，success
- main push CI（收尾 commit `2d2296b9`）：run `52905727668`，success

## 1. 验收总表（二值）

### A 段 — H-2 真机验收（Fire TV）

| 项 | 结论 | 证据 / 说明 |
|---|---|---|
| A-1 终端完整帧 | **过（缺陷已修复）** | 初测“不过”（CJK 宽字符显示为下划线占位）；B-1 修复后（PR #222）Fire TV `.spike` 包复测中文输入与远端字节完整；`docs/recordings/1.0.23-a-20261230/` |
| A-2 后台/锁屏保活（约 1 小时） | **过** | 60 次采样进程未重启、通知在、远端 tmux 保持；`a2-samples.txt` |
| A-3 KS 阻断预检与存量杀断 | **过** | 存量会话立即断开并明示；预检阻断零拨号；`a3-*` |
| A-4 指纹变更红色页 | **过** | 红色阻断页、不自动信任；“更新信任”成功路径未执行（见 §3）；`a4-*` |
| A-5 OSC 52 逐主机 | **过** | 默认关、逐主机生效、64KiB 超限提示；`a5-*` |
| A-6 WebDAV 同步 | **未执行** | 无受信任 https 测试服务，禁止绕过证书校验；G 段证据与 169 例定向单测替代；`docs/evidence/ssh/G/evidence.md` |
| A-7 Argon2 解锁耗时 | **过** | Fire TV 解锁约 7.1s、创建约 7.9–10.9s，无 ANR/FATAL；`a7-argon2-timing.txt` |
| A-8 三输入法红线格 | **过（Fire TV 可覆盖项）** | 搜狗输入法组合/候选/键栏/提交在 B-1 修复后通过；FireTVIME 未单独逐格；百度/vivo 矩阵未执行（见 §3） |

### B 段 — 缺陷修复与不可覆盖项处置

| 项 | 结论 | 证据 / 说明 |
|---|---|---|
| B-1 缺陷修复 | **过** | PR #221（Ed25519 PKCS#8 导入）、PR #222（CJK/IME 输入与渲染）、PR #223（E2E 夹具）；均有回归测试 |
| B-2 生物识别/设备凭据门禁 | **未执行** | Fire TV 无生物识别硬件、无 `CONFIRM_DEVICE_CREDENTIAL` Activity；既有单测/Robolectric 通过，不宣称真机通过 |
| B-3 DocumentsUI/SAF | **未执行** | Fire TV 无 DocumentsUI；既有单测/Robolectric 通过，不宣称真机通过 |
| B-4 H-2 复核记录 | **过** | 9 项逐项状态见 A 段 manifest 与 F 段 manifest「未宣称/未执行」表 |
| B-5 回归门 | **过** | main `75785dfe` CI Build run `52855245512` success（含全量单测、lint、翻译与静态检查） |

### C 段 — 发布遗留与安装核验

| 项 | 结论 | 证据 / 说明 |
|---|---|---|
| C-1 正式 Release APK 真机安装 | **过** | Fire TV `armeabi-v7a` 由 `1.0.21/10021` 升级至 `1.0.23/10023`，启动与核心路径冒烟通过，logcat 0 FATAL；终端登录未完成（见 §3）；`release-verification.txt` |
| C-2 16KB 对齐复核 | **过（对齐）；设备安装运行未执行** | 三包 `zipalign -c -P 16` rc=0；arm64/x86_64 ELF `PT_LOAD` 0x4000；无 16KB 页设备 |
| C-3 arm64/x86_64 真机安装 | **未执行** | 无对应设备 |
| C-4 发布资产核验模板 | **过** | `docs/recordings/1.0.23-f-20261231/release-verification.txt` |

### D 段 — 全量质量门与清扫

| 项 | 结论 | 证据 / 说明 |
|---|---|---|
| D-1 全量单测 | **过** | 14 模块 `testDebugUnitTest` 失败数 0（main CI run `52855245512`） |
| D-2 构建与静态检查 | **过** | `assembleDebug`、`checkTranslations`（12 模块 / 2296 串）、`uiTokenCheck`、`motionTokenCheck`（131 文件）、`leak-scan` clean、`design-ratchet` 0 违规、`lintDebug` 无新增 error |
| D-3 清扫 | **过** | 三语字符串同步、无死代码/未用 import、同类扫分母对账完成 |
| D-4 副作用清理 | **过** | 测试重写 tracked 资产已还原；未跟踪杂图已删除 |
| D-5 证据目录 | **未单独入仓** | 未建独立 `1.0.23-d-*` 目录；证据见 PR #220–#223 与 main CI run `52855245512` |

### E 段 — 文档与发布准备

| 项 | 结论 | 证据 / 说明 |
|---|---|---|
| E-1 版本号 | **过** | `1.0.23 / 10023` |
| E-2 CHANGELOG | **过** | `CHANGELOG.md` `## [1.0.23] — 2026-12-31` |
| E-3 Release notes | **过** | `docs/release-notes/v1.0.23.md` 三语齐全 |
| E-4 README | **过** | `README.md` / `README.en.md` 版本行 1.0.23 |
| E-5 验证文档与清单 | **过** | `docs/11-device-verification.md`、`docs/32-release-checklist-1.0.23.md` |
| E-6 扫描 | **过** | `leak-scan: clean`、`design-ratchet: 0 violations`、`design-ratchet.test.py` 18 tests OK |

### F 段 — 发版与收尾

| 项 | 结论 | 证据 / 说明 |
|---|---|---|
| F-1 发版前 main 全绿 | **过** | main push Build run `52892566439` success |
| F-2 tag 指向发版 commit | **过** | `v1.0.23` tag object `38d9842e` → `f25fa118` |
| F-3 Release workflow 与状态 | **过** | run `52892581463` success；`draft=false`、`prerelease=false`、latest=v1.0.23；正文与三语 notes 一致（3080 字符） |
| F-4 资产齐全且校验通过 | **过** | 三 ABI APK + `SHA256SUMS`；`sha256sum -c` 全 OK；签名 `CN=Starveil, O=justnpcx, C=CN`；`versionCode=10023` |
| F-5 正式包真机安装/冒烟 | **过（终端登录未完成）** | Fire TV `armeabi-v7a` 升级安装与核心路径冒烟通过，logcat 0 FATAL |
| F-6 回填发版核验 | **过** | PR #225（merge `c258ecd0`）；`release-verification.txt`、`manifest.md`、`docs/11-device-verification.md` |
| F-7 收尾 | **过** | 远端/本地分支已全部删除并 prune；Fire TV 仅剩正式包且 IME 恢复；本机临时目录/日志已清理；本报告入仓 |

## 2. 测试数

- 全量单测：14 个模块，CI `Unit tests` 步骤 success（main CI run `52855245512`）。
- A 段定向单测/Robolectric：`feature:ssh` 23 个测试类，**169 例，通过 169，失败 0，错误 0，跳过 0**（`docs/recordings/1.0.23-a-20261230/tests.txt`）。
- 发版后 SSH 密钥导入返回修复（PR #226）：`HostEditScreenTest` **17 例通过**（新增 1 例回归）；关联 `SshShellPagesETest`、`HostEmptyStateFTest` 通过；PR CI run `52903976865` success；main push CI run `52905727668` success。

## 3. 未宣称 / 未执行项

| 项 | 状态 | 原因 / 替代证据 |
|---|---|---|
| `arm64-v8a` / `x86_64` 真机安装 | **未执行** | 无对应设备；仅完成三 ABI 资产校验 |
| 16KB 页设备安装运行 | **未执行** | 无 16KB 页设备/模拟器；已完成三包对齐校验 |
| 正式包终端登录/中文输入 | **未完成** | 正式包无既有主机；临时 fixture 连接在 preauth 被重置；A 段同代码 `.spike` 包已验证连接与中文输入/渲染 |
| H-2 A-6 WebDAV | **未执行** | 无受信任 https 测试服务；禁止绕过证书校验 |
| H-2 A-4 更新信任成功路径 | **未执行** | Fire TV 无设备凭据 Activity；红色页阻断已验证 |
| 百度/vivo 输入法矩阵 | **未执行** | 用户既定 Fire TV 设备规则 |
| B-2 生物识别 / B-3 DocumentsUI | **未执行** | Fire TV 无生物识别硬件与 DocumentsUI |
| B/C/D 段独立证据目录 | **未单独入仓** | 相关修复、测试与 CI 证据见 PR #220–#223、A/E/F 段 manifest 及 main CI run `52855245512` |

## 4. 自决记录

1. A-6 记“未执行”：无受信任 https WebDAV 测试服务，禁止 http/自签降级；以 G 段证据 + 定向单测替代。
2. A-4 只验证红色页与不自动信任：“更新信任”成功路径留平台限制，恢复原 host key 后复测可正常重连。
3. 截图脱敏：测试主机局域网地址统一重绘为 TEST-NET `192.0.2.218`；不提交含私钥/恢复密钥的截图。
4. OSC 52 验证环境：tmux 3.5a 默认 `set-clipboard external` 会吞掉远端 OSC 52；测试中设为 `on` 或关闭主机 tmux，不改 App 策略。
5. 发版后额外修复（PR #226）：用户反馈 RSA 2048 PEM 密钥导入后连接失败。验证确认密钥与认证链路正常（Fire TV debug/minified `.spike` 包均成功登录）；同时修复真实缺陷——从主机表单进入 Key vault 导入密钥后返回时表单被重置为 Password 且字段清空。修复为 `HostEditViewModel` 持有表单草稿 + 返回时自动选中唯一密钥，新增 Robolectric 回归测试。

## 5. 证据路径

- `docs/recordings/1.0.23-a-20261230/manifest.md`、`tests.txt`、截图与日志
- `docs/recordings/1.0.23-e-20261231/manifest.md`
- `docs/recordings/1.0.23-f-20261231/manifest.md`、`release-verification.txt`、`delivery-report.md`
- `docs/11-device-verification.md`（v1.0.23 发布资产核验与真机冒烟）
- `docs/32-release-checklist-1.0.23.md`
- `docs/release-notes/v1.0.23.md`、`CHANGELOG.md`

## 6. 发布资产清单（v1.0.23）

| 资产 | 大小 | SHA-256 |
|---|---|---|
| `starveil-v1.0.23-arm64-v8a.apk` | 40,525,208 B | `844483bc6574f66ffe366dd95df31369912b58f9511e6f372c586412303263ae` |
| `starveil-v1.0.23-armeabi-v7a.apk` | 40,491,946 B | `828514b711fb9dcc2d118dd6349d9b98e493c33f010e211315bfb02f34808fd9` |
| `starveil-v1.0.23-x86_64.apk` | 42,054,613 B | `9b2455047de7acb7b7faf890a30f4f04ffec40f3d8695aa43b40a7b3248b1d6c` |
| `SHA256SUMS` | 290 B | — |

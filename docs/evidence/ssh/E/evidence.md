# E 段证据：密钥库 UI、生物识别门禁、导入导出与诊断排除（flag 关合并）

- 基线 SHA：`d152b09f05142325452b8fb4d4cd03d28333d64a`（D 段 PR #194 合并后的 `origin/main`）
- 分支：`feat/ssh-e`
- PR：`https://github.com/justnpcx/starveil/pull/195`（首行 `基线 SHA: d152b09f05142325452b8fb4d4cd03d28333d64a`）
- 版本：versionName 1.0.15（沿用基线）
- 日期：2026-12-28（UTC）
- flag 状态：提交时 `SSH_FEATURE_ENABLED = false`（`app/src/main/java/com/justnpcx/starveil/SshFeatureFlag.kt:10`）；Fire TV 验证使用临时把 flag 置 `true`、debug 加 `applicationIdSuffix = ".spike"` 的验证包（验后已还原）
- 工作树：`/root/starveil-e`
- 证据目录：`docs/evidence/ssh/E/`（7 张 Fire TV 截图 + 6 份日志/文本）

## 0. 验证环境与工具

- 设备：Fire TV Stick 4K Max（2 代），型号 `AFTKRT`，Android 11 / API 30，Fire OS 8.1.8.6（按用户要求所有验证优先使用 Fire TV）。
- 显示：1920×1080 / 320dpi；默认输入法临时切搜狗 11.36（`com.sohu.inputmethod.sogou/.SogouIME`，验后还原 `com.amazon.tv.ime/.FireTVIME`）。
- 验证包：`com.justnpcx.starveil.spike`（不覆盖正式版 `com.justnpcx.starveil`，验后卸载并清数据）；`app-armeabi-v7a-debug.apk`，含 E 段 4 个提交（`67d7886b`、`6552e61f`、`ce165545`、`aced7344`）。
- 平台限制（Fire TV 实测）：无生物识别硬件、无 `CONFIRM_DEVICE_CREDENTIAL` 可解析 Activity、无 DocumentsUI（`OPEN_DOCUMENT`/`CREATE_DOCUMENT` 无 Activity）。
- 主机 fixture：本机 paramiko 服务器 `127.0.0.1:2241`（用户 `sshprobe`，密码与公钥均接受，PTY + bash，应答 keepalive），经 `adb reverse tcp:2222 tcp:2241` 连接。fixture 继承 `paramiko.Transport` 并在 `preferred_kex` 追加 `ext-info-s` 以符合 RFC 8308（见 §2 第 4 条），逐次登录记录 `PK_ALG <算法>` 与 `AUTH publickey ... type=... fp_sha256_hex=... ok=True`。
- 测试密钥（合成，位于 spike `androidTest/assets/e-keys/`，不入仓）：Ed25519 无口令/有口令（口令 `KeyPass123!`）、ECDSA P-256、RSA 2048/4096、RSA 1024、ECDSA P-384、证书密钥 `ed_nopass-cert.pub`。
- 设备端工具：`adb shell`、`dumpsys window`、`screencap`、`logcat`、`/tmp/ui.py`（UI 层级 dump）、`/tmp/cliptools`（ClipDump/ClipSet，仅用于确认剪贴板无私钥，验后删除）。

## 1. 验收逐条对账

### [E-1] 密钥生成、导入与连接实测

| 验收点 | 实测 | 证据 | 结论 |
|---|---|---|---|
| 密钥库列表字段（名称/算法/指纹/来源/同步状态） | 列表显示 4 个密钥（`gen-ed`、`gen-ec`、`impnopass`、`imppass`）的名称、算法、指纹、来源（`generated` / `imported`）与同步状态；`impnopass` 详情显示完整公钥、`Copy public key`、`Copy authorized_keys line`、指纹、创建日期、`Referencing hosts`（未引用时显示 `Not referenced by any host`） | `screenshots/e1_generated_detail.png`、`screenshots/gen_dialog.png`；UI dump | 通过 |
| 生成默认 Ed25519，可选 ECDSA P-256，名称必填，不提供 RSA 生成 | 生成弹窗仅提供 Ed25519（默认）与 ECDSA P-256 选项，名称留空提示必填；`SshStore.createKey` 对 `RSA` 抛 `SshValidationException("key_algorithm","unsupported")`（单测 `createKey supports ecdsa p256 and refuses rsa generation`）；生成后提示到服务器登记公钥 | `screenshots/gen_dialog.png`；`SshStoreETest` | 通过 |
| 导入方式（文件 + 粘贴），OpenSSH/PEM | 导入弹窗支持粘贴文本框与文件选择；Fire TV 无 DocumentsUI 时文件选择返回明确错误 `ssh_file_picker_unavailable`（`6552e61f`），粘贴路径完成导入；Android 11 上 sshlib EC 读取器不可用已由本地解析替换（`aced7344`） | `SshEVerificationInstrumentedTest.import_matrix_accepts_valid_keys_and_rejects_explicitly` | 通过（Fire TV 无文件选择器，偏差见 §5） |
| 导入无口令密钥 | `impnopass` 导入成功，`private_encrypted=0`，连接无需口令；导入后原始 OpenSSH 文本存入 Keystore 包裹信封（`STVDEK01`），DB 无明文 | `screenshots/e1_generated_connected.png`；`SshStoreETest`、`SshKeyStorageInstrumentedTest` | 通过 |
| 导入有口令密钥：保存原始加密 blob、口令不落盘、`private_encrypted=1`、连接提示口令 | `imppass`（Ed25519 加密）导入后 DB `private_encrypted=1`，原始加密 OpenSSH blob 原样包裹保存；口令仅用于验证可解密且不写入任何表/文件；连接时弹出 `PassphraseUnlock` 提示（fixture 日志 `PK_ALG ssh-ed25519` 登录成功，wrong=false）；错误口令提示 `PrivateKeyPassphraseWrong` | `logs/e1_login_matrix_fixture.log`；`SshStoreETest`、`SshKeyStorageInstrumentedTest`、`SshEVerificationInstrumentedTest` | 通过 |
| RSA 2048/4096 导入（OpenSSH/PKCS#1/PKCS#8）与 `algorithm=rsa`、rsa-sha2 登录 | 导入 `rsa2048`/`rsa4096` 成功，DB `algorithm=rsa`、公钥为 `ssh-rsa` 格式；连接 fixture 日志显示 `PK_ALG rsa-sha2-512`、`AUTH publickey ... type=ssh-rsa ... ok=True`（2048 与 4096 各一次） | `logs/e1_login_matrix_fixture.log`；`SshKeyParserTest`、`SshEVerificationInstrumentedTest` | 通过 |
| RSA <2048 显式拒绝 | 导入 `rsa1024` 返回 `RsaTooSmall` 并提示，不静默降级；单测 `imports rsa 2048 as rsa and rejects rsa 1024 explicitly` | `SshEVerificationInstrumentedTest.import_matrix_accepts_valid_keys_and_rejects_explicitly`；`SshStoreETest`、`SshKeyParserTest` | 通过 |
| 证书密钥与 P-384/P-521 显式拒绝 | 导入 `ed_nopass-cert.pub`/证书密钥返回 `UnsupportedCertificate`；导入 `ec384` 返回 `UnsupportedEcdsaCurve`（明确提示不支持 P-384/P-521），不静默降级 | 同上 instrumented 测试；`SshKeyParserTest` | 通过 |
| 生成密钥登录测试服务器 | Fire TV instrumented 测试：生成 Ed25519 与 ECDSA P-256 后连接 fixture 成功（`AUTH publickey ... type=ssh-ed25519`、`type=ecdsa-sha2-nistp256`）；UI 生成 `gen-ed` 后连接成功显示真实远端提示符 | `logs/e1_fixture_after_generated.log`、`screenshots/e1_generated_connected.png`、`logs/e1_login_matrix_fixture.log` | 通过 |
| 公钥格式与引用主机列表 | 详情页展示完整 `ssh-ed25519`/`ssh-rsa` 公钥行、`Copy public key`、`Copy authorized_keys line`；引用主机列表显示引用该密钥的主机，未引用时显示 `Not referenced by any host` | `screenshots/e1_generated_detail.png`；UI dump | 通过 |

### [E-2] 导出、删除、同步开关与认证门禁

| 验收点 | 实测 | 证据 | 结论 |
|---|---|---|---|
| 导出私钥页 `FLAG_SECURE`（不可截屏） | Fire TV 上进入导出页后 `dumpsys window` 显示 `fl=... SECURE ...`；`screencap` 输出 0 字节；返回后截图恢复 123,779 字节 | `logs/export_secure_dumpsys.txt`、`logs/export_secure_screencap.txt`、`screenshots/after_export_back.png` | 通过（见偏差声明：Fire TV 无设备凭据，验证包临时跳过门禁进入导出页，提交代码门禁完整） |
| 导出目的地 SAF + 口令加密 OpenSSH + 导出后可用新口令解密 | Fire TV 无 DocumentsUI，无法打开 `CreateDocument`；由单测/仪器测试覆盖：`KeyExportScreen` 使用固定 SAF `CreateDocument("application/octet-stream")` 写入，默认 OpenSSH 口令加密，导出后可用新口令解密且原存储 blob 不变；`private_encrypted=1` 时先在内存解密原 blob 再用新导出必填口令重加密，不透传旧格式 | `KeyvaultScreenTest`、`SshKeyStorageInstrumentedTest.encrypted_import_keeps_original_blob_and_exports_with_new_passphrase`、`SshStoreETest` | 通过（单测/仪器测试覆盖；Fire TV 无文件选择器） |
| 剪贴板不复制私钥、离页清内存 | 导出页无任何私钥复制入口，只有公钥/authorized_keys 行可复制；离页/返回时 `memory.clear()` 并清空字节数组；`ClipDump` 确认剪贴板仅含公钥文本 | `screenshots/after_export_back.png`；`KeyvaultScreenTest` | 通过 |
| 导出/删除/修改同步开关需生物识别或设备凭据 | Fire TV 上点按同步开关与导出按钮均立即失败关闭：toast `Screen lock or biometric verification is unavailable on this device`，开关保持关闭；logcat `W SshAuthGate: authenticate authenticators=0`；设备凭据不可解析时返回 `UNAVAILABLE`（`ce165545`） | `screenshots/auth_gate.png`、`screenshots/sync_gate.png`；logcat | 通过（Fire TV 无生物识别/设备凭据，失败关闭路径实测；成功路径由单测覆盖） |
| 设备凭据回退与失败次数限制 | `BiometricGate` 在无生物识别时回退 `DEVICE_CREDENTIAL`；两者均不可用返回 `UNAVAILABLE`；`AuthGateLimiter` 限制连续失败；`SshConnectionManagerAuthGateTest` 3 例覆盖门禁结果映射与 require-auth 连接行为 | `SshConnectionManagerAuthGateTest`、`KeyvaultScreenTest` | 通过（单测；Fire TV 硬件不支持） |
| 删除列出引用主机并警告 | 详情页 `Delete` 红色按钮弹出确认，列出引用主机并提示删除后密钥登录将停止；确认后删除密钥 | UI dump；`KeyvaultScreenTest` | 通过 |
| 删除级联：引用主机新版本 + 密钥墓碑单事务 | 单测 `deleteKey cascades hosts tombstone and removes keystore aliases after commit` 与 Fire TV 仪器测试 `export_rewrites_passphrase_and_delete_cascades_host_and_tombstone`：引用主机生成新版本、密钥墓碑写入同一事务，提交后删除 Keystore 别名；A 段级联律无回归 | `SshStoreETest`、`SshEVerificationInstrumentedTest` | 通过 |
| 重命名密钥 | 详情页 `Rename key` 修改名称并持久化；仪器测试 `rsa_import_rename_sync_toggle_and_legacy_migration_work_on_device` 在 Fire TV 通过 | `SshKeyStorageInstrumentedTest`；UI dump | 通过 |
| 同指纹本地重复导入不重复插入并定位已有密钥 | `importKey` 返回 `KeyImportOutcome.Duplicate(existingUuid)`，提示密钥已在库中并定位到已有密钥，不插入重复行 | `SshStoreETest`、`SshEVerificationInstrumentedTest` | 通过 |
| 双设备独立导入同密钥同步后保留两条不自动合并 | 存储层按 uuid 保存、不做指纹自动合并；删除单条仍走级联律 | `SshStoreETest`（数据层）；F 段同步合并接入后执行端到端 | 数据层通过，同步端到端待 F 段 |
| 同步开关：生成密钥不同步私钥只同步公钥；导入密钥按 key opt-in 默认关；写入 intent 与 effective 并显示未确认副行 | 详情页生成密钥显示不同步说明；导入密钥显示同步开关，默认关；点按开关需门禁（Fire TV 失败关闭保持关）；`setSyncOptIn` 同时写 intent 与 effective；单测 `rename and sync opt-in follow version rules with local-only effective confirmation` 覆盖 intent 开/effective 关副行与生效值 | `screenshots/sync_gate.png`；`SshStoreETest`、`KeyvaultScreenTest` | 通过（门禁成功路径单测覆盖） |
| 每密钥「每次连接验证」默认关；开启需门禁并重包裹 DEK 为 auth-bound；默认密钥不绑定免提示 | 默认 `requireAuthEachConnect=0`，DEK 用普通别名包裹，连接不提示；开启需门禁确认（Fire TV 实测弹出确认框后门禁失败关闭，开关保持关）；单测 `require auth each connect rewraps DEK and enforces authorized cipher` 与仪器测试 `auth_bound_keystore_key_is_created_for_require_auth`（auth 别名 `starveil.ssh.dek.auth.<uuid>`、信封 auth-bound 标志）验证 | `screenshots/auth_gate.png`；`SshStoreETest`、`SshEVerificationInstrumentedTest` | 通过（成功路径单测/仪器测试；Fire TV 无设备凭据） |
| 从后台返回按 B 段层级清除过期解锁缓存；已连接终端不重新验证 | 复用 B 段缓存层级；`SshConnectionManagerAuthGateTest` 覆盖连接鉴权门禁行为；帮助页说明手机锁屏解锁即可使用终端、依赖系统锁屏 | `SshConnectionManagerAuthGateTest`；帮助页文案 | 通过（单测 + 文案） |

### [E-3] 存储加密、日志脱敏与诊断排除

| 验收点 | 实测 | 证据 | 结论 |
|---|---|---|---|
| DB 私钥仅密文：每密钥 DEK + Keystore AES-GCM 包裹 | `SshStoreETest` 直接读取 SQLCipher 表原始字节：`STVDEK01` 信封、无明文 PEM/私钥；Fire TV 仪器测试 `rawCiphertext` 在真实设备 SQLCipher + AndroidKeyStore 上断言信封与无明文；生成密钥别名 `starveil.ssh.dek.<uuid>`，删除后别名清理 | `SshStoreETest`、`SshKeyStorageInstrumentedTest`、`SshEVerificationInstrumentedTest` | 通过 |
| 查看公钥/指纹不设门禁；导出/删除/改同步开关设门禁 | 详情页查看公钥/指纹/复制公钥无需认证；导出、删除、同步开关、开启 require-auth 均走 `gate(...)`；Fire TV 失败关闭 toast 与 logcat 证据 | `screenshots/e1_generated_detail.png`、`screenshots/auth_gate.png`、`screenshots/sync_gate.png`；logcat | 通过 |
| 日志不出现私钥/口令/主机名/IP/指纹样本 | 采集 Fire TV 导入/导出/登录全流程 logcat 3,843 行，大小写敏感子串检索：`BEGIN OPENSSH` 0、`BEGIN PRIVATE KEY` 0、`KeyPass123` 0、`ssh-ed25519 AAAAC3` 0、指纹前缀 `Pblh+vErwU1t` 0、`127.0.0.1` 0、`192.168.50` 0、`sshprobe` 0 | `logs/logcat_grep_summary.txt` | 通过 |
| 诊断包默认排除 SSH 数据，预览明示 | 诊断预览页副行显示 `Generated on this device; secrets are redacted, SSH data is not included, and nothing is uploaded.`；生成 695 字节诊断包仅含配置计数/DNS/泄漏自检/内核日志，无 SSH 主机、密钥、指纹、口令或数据库内容 | `screenshots/diagnostics_preview.png`、`logs/diagnostics_preview_text.txt` | 通过 |
| 备份规则排除 SSH DB | 备份规则未包含 SSH 数据库文件（沿用既有备份排除配置，E 段未引入新 DB 路径） | 静态检查 | 通过 |
| 新依赖署名与完整许可证 | 新增 `androidx.biometric:biometric:1.1.0`（Apache-2.0）：About 页追加 `AndroidX Biometric (Apache-2.0)` 署名，`app/src/main/assets/licenses/Apache-2.0-AndroidX-Biometric.txt` 附完整许可证；无其他新依赖 | `gradle/libs.versions.toml`、`app/src/main/assets/licenses/Apache-2.0-AndroidX-Biometric.txt` | 通过 |

### [E-4] A 段最小子集回归

| 验收点 | 实测 | 证据 | 结论 |
|---|---|---|---|
| 密钥列表/详情/删除/引用关系无回归 | Fire TV 仪器测试 `SshKeyStorageInstrumentedTest` 3/3 通过（真实 Keystore 信封、删除清别名、加密导入原 blob 保留、RSA 导入/重命名/同步开关/旧数据迁移）；UI 实测密钥列表、详情字段、引用主机列表、删除门禁 | `SshKeyStorageInstrumentedTest`、`screenshots/e1_generated_detail.png` | 通过 |
| 既有存储与连接单测无回归 | `SshStoreTest` 15 例、`SshStoreETest` 10 例、`KeyvaultScreenTest` 8 例、`SshKeyParserTest` 18 例、`EnvelopeKeyMaterialCipherTest` 5 例、`SshConnectionManagerAuthGateTest` 3 例全部通过；connect 包 101 例（含 7 skipped）0 失败；`SshScreensZhHantTest` 通过 | 本次定向单测运行输出 | 通过 |
| 三语翻译与设计令牌 | `checkTranslations` 12 modules / 1,830 strings 全部有译文；`uiTokenCheck`、`motionTokenCheck` 通过；CI `build` 任务（含 leak scan、lint）通过 | CI run `52230031139` | 通过 |

## 2. 问题与修复

1. **Android 11 上 sshlib 0.4.0 EC 解析/签名 `NoSuchMethodError: BigInteger(int,byte[],int,int)`**：Fire TV API 30 无该构造器，导致 ECDSA 导入与登录失败。修复（`aced7344`）：`SshKeyParser` 本地解析 OpenSSH EC（含 bcrypt 加密段）、PKCS#8 EC、SEC1 EC 与旧 PEM（AES-CBC EVP_BytesToKey），显式拒绝 P-384/P-521；连接层新增 `KeyPairAuthHandler` 直接使用本地解码的 `KeyPair` 经 `SshSigning.signWithKeyPair` 签名（RSA 走 rsa-sha2）。修复后 Fire TV 仪器测试生成/导入 ECDSA 与 RSA 2048/4096 均登录成功。
2. **Fire TV 无 DocumentsUI，点击导入文件崩溃**：`OpenDocument` 无 Activity 抛 `ActivityNotFoundException`。修复（`6552e61f`）：捕获并提示 `ssh_file_picker_unavailable`，保留粘贴导入路径。
3. **Fire TV 无生物识别且 `CONFIRM_DEVICE_CREDENTIAL` 不可解析，门禁调用无响应/挂起**：修复（`ce165545`）：`resolveAuthenticators` 在仅设备凭据时检查 `createConfirmDeviceCredentialIntent` 可解析性，返回 0 时 `authenticateWithBiometric` 立即返回 `UNAVAILABLE`，UI 提示 `Screen lock or biometric verification is unavailable on this device`，开关保持原值（失败关闭）。
4. **RSA 登录在 paramiko fixture 上 `Auth(failure=ServerRejected)` 且无 `PK_ALG`**：根因是 paramiko 服务端模式 KEXINIT 从不通告 `ext-info-s`，严格遵循 RFC 8308 的 sshlib 忽略其 `EXT_INFO`（`server-sig-algs`），导致 `negotiateRsaAlgorithm()` 返回 null 而不签名。仅修改临时 fixture（`ExtInfoTransport.preferred_kex` 追加 `ext-info-s`）后，fixture 通告 `server-sig-algs=...,rsa-sha2-512,rsa-sha2-256`，RSA 2048/4096 登录成功且 `PK_ALG rsa-sha2-512`，无 SHA-1 回退；生产代码无需改动。
5. **仪器测试会话复用导致超时与 4 会话上限**：`connect(host)` 复用数据库恢复的 `restored=true` 会话不会自动启动；连续登录未删会话触发 `session:limit_host`。测试改为 `newSession = true` 并在成功后 `deleteSession`，7 次登录全部通过。

## 3. 单元测试与校验

- 定向单测（`:feature:ssh:testDebugUnitTest` 指定类）：`crypto.*`、`SshStoreETest`、`SshStoreTest`、`KeyvaultScreenTest`、`SshConnectionManagerAuthGateTest`、`connect.*`、`SshScreensZhHantTest` 全部通过；E 相关用例：`SshKeyParserTest` 18、`EnvelopeKeyMaterialCipherTest` 5、`SshStoreETest` 10、`KeyvaultScreenTest` 8、`SshConnectionManagerAuthGateTest` 3。
- Fire TV 仪器测试（spike 包，`connectedDebugAndroidTest` 定向运行）：
  - `SshEVerificationInstrumentedTest` 4 例：导入矩阵（接受 Ed25519/加密 Ed25519/ECDSA P-256/RSA 2048/4096，拒绝 RSA 1024/P-384/证书，重复指纹定位已有密钥，原 blob 与口令不落盘）、导出重加密与删除级联主机新版本+墓碑、require-auth 创建 auth-bound Keystore 别名、生成/导入 ECDSA/RSA/加密密钥登录 fixture。
  - `SshKeyStorageInstrumentedTest` 3 例：真实 Keystore 信封与删除清别名、加密导入保留原 blob 并用新口令导出、RSA 导入/重命名/同步开关/旧数据迁移。
- `checkTranslations`：12 modules / 1,830 strings 全部有译文；`uiTokenCheck`、`motionTokenCheck` 通过。
- `:app:assembleDebug`（spike 验证包）与 `:app:assembleRelease`（体积口径，flag-off 与 flag-on 各一次）均 BUILD SUCCESSFUL。
- CI：run `52223264709`（`ce165545`）success；run `52230031139`（`aced7344`）success（`build` 任务含 translations、leak scan、design/motion tokens、assemble debug、unit tests、lint、arm64 debug APK 上传）。

## 4. 体积增量与 16KB 对齐（S0 门 3 口径）

- 口径：基线 worktree `/root/starveil-c`（`d152b09f`）与 `/root/starveil-e` 在同一主机/JDK/SDK 执行 `./gradlew :app:assembleRelease --no-daemon`（产物 unsigned；R8 需 `-Xmx3072m`）；压缩后增量 = APK 字节差，未压缩增量 = APK 内全部条目 `file_size` 总和差。基线与 E 提交态均为 `SSH_FEATURE_ENABLED = false`。

### 4.1 提交态（flag=false）

| ABI | 基线 APK 字节 | E APK 字节 | 压缩增量 | 基线未压缩总和 | E 未压缩总和 | 未压缩增量 |
|---|---:|---:|---:|---:|---:|---:|
| arm64-v8a | 38,030,017 | 38,587,852 | +557,835 B（+0.532 MiB） | 93,530,920 | 94,100,132 | +569,212 B（+0.543 MiB） |
| armeabi-v7a | 37,996,387 | 38,554,222 | +557,835 B（+0.532 MiB） | 86,946,584 | 87,515,796 | +569,212 B（+0.543 MiB） |
| x86_64 | 39,559,058 | 40,116,785 | +557,727 B（+0.532 MiB） | 97,117,496 | 97,686,708 | +569,212 B（+0.543 MiB） |

### 4.2 防摇掉低估（flag=true 临时构建，已还原 false）

| ABI | 基线 APK 字节 | E flag-on APK 字节 | 压缩增量 | 未压缩增量 |
|---|---:|---:|---:|---:|
| arm64-v8a | 38,030,017 | 39,520,516 | +1,490,499 B（+1.421 MiB） | +1,501,875 B（+1.432 MiB） |
| armeabi-v7a | 37,996,387 | 39,486,886 | +1,490,499 B（+1.421 MiB） | +1,501,875 B（+1.432 MiB） |
| x86_64 | 39,559,058 | 41,049,449 | +1,490,391 B（+1.421 MiB） | +1,501,875 B（+1.432 MiB） |

- 判定：两种口径下三 ABI 压缩/未压缩增量均 **≤ 4 MiB 达标**（flag-on 未压缩 1.432 MiB，远低于上限）。
- 组件预算：E 段仅新增依赖 `androidx.biometric:biometric:1.1.0`（AAR 194,748 B）；SSH DB/terminal/crypto/fonts 均未新增依赖或超预算；无新增 native 库（9 个 APK 内 `.so` 均为 DEFLATED；`libjni_cb_term.so` 因构建重编译 md5 与基线不同，但 file_size 完全一致且 `third_party/` 相对基线无改动）。
- 16KB 对齐：`zipalign -c -P 16 -v 4` 对基线 3 个、E flag-off 3 个、E flag-on 3 个共 9 个 APK 全部 `Verification successful`。
- APK md5：flag-off arm64 `91737d3fbbb3ef94c697a62753db0bcc` / armv7 `c366d26343379f3505201db0dbee6e94` / x86_64 `f5d25032c6e2f3d36c347d95629c2a2e`；flag-on arm64 `fbab583ebf8cee6f48e4b5c5a47b956a` / armv7 `fed8ed3a7ef8439a93e379efec199171` / x86_64 `f9ba063578b79f5423245fcf9c2c0024`。

## 5. 清理与偏差声明

- 提交前已还原：`SSH_FEATURE_ENABLED = false`、`app/build.gradle.kts` 无 `applicationIdSuffix = ".spike"`（`git diff` 无这两文件）。
- Fire TV 清理：卸载 `com.justnpcx.starveil.spike` 与测试包及数据；默认输入法还原 `com.amazon.tv.ime/.FireTVIME`；清除临时 PIN 并恢复锁屏禁用状态；移除 `adb reverse tcp:2222`；删除 `/data/local/tmp/cliptools`、`/data/local/tmp/keyfile`、`/data/local/tmp/clipboard.txt` 与 `/sdcard/Download/ed_*` 测试密钥；正式版 `com.justnpcx.starveil` 保留未动。
- 偏差声明：
  1. **Fire TV 无生物识别硬件与设备凭据 UI**：无法在 Fire TV 上执行生物识别/设备凭据「成功」路径及 require-auth 开启后的真实重连行为。已在 Fire TV 实测失败关闭（toast + `authenticators=0`、开关保持关、确认框文案），成功路径由 `SshConnectionManagerAuthGateTest`、`KeyvaultScreenTest`、`SshStoreETest` 与仪器测试 `auth_bound_keystore_key_is_created_for_require_auth` 覆盖；未冒充真机成功路径。
  2. **Fire TV 无 DocumentsUI**：SAF 导入文件选择与导出保存目的地无法在 Fire TV 打开；导入粘贴路径、`ssh_file_picker_unavailable` 错误提示在 Fire TV 实测，导出重加密/原 blob 保留/SAF 代码路径由仪器测试与 `KeyvaultScreenTest` 覆盖。
  3. **`FLAG_SECURE` 验证包临时跳过导出前门禁**：因 Fire TV 无设备凭据无法通过导出按钮进入导出页，spike 验证包临时绕过 `onExportStart` 门禁以进入 `KeyExportScreen` 验证窗口 `SECURE` 标志与 `screencap` 失败；该改动仅在临时验证工作树，提交代码门禁完整（`git diff` 无绕过代码）。
  4. **双设备同步同指纹保留两条**：F 段同步尚未实现，当前由存储层按 uuid 保存、不做指纹自动合并与重复导入定位已有密钥的单测/仪器测试证明；端到端同步合并待 F 段验证。
  5. **RSA 登录 fixture 修正**：仅临时 paramiko fixture 增加 `ext-info-s` 以符合 RFC 8308；生产代码与仓库夹具未改，RSA 2048/4096 登录（rsa-sha2-512，无 SHA-1）在 Fire TV 实测通过。
  6. **截图语言**：真机截图以英文为主（设备 en 区域）；zh / zh-Hant 文案由 `checkTranslations` 全量校验通过。
  7. **既有遗留**：C-5 §5.3-3 的 sshlib 0.4.0 vs OpenSSH 10.0p2 `shell-open-failed` 未在本段修复，E 段连接验证使用 paramiko fixture；A 段 `SshDatabaseInstrumentedTest` 未在 Fire TV 运行（不在本段验收范围）。

## 6. 结果

- E-1～E-4 验收项均已验证：Fire TV 实测为主（生成/导入/连接、密钥库 UI、门禁失败关闭、`FLAG_SECURE`、日志与诊断脱敏、仪器测试矩阵），Fire TV 平台不具备的能力按上述偏差声明由单测/仪器测试覆盖，未谎报。
- 本段发现并修复 3 个真实缺陷（Android 11 sshlib EC 解析/签名崩溃、Fire TV 无文件选择器崩溃、无设备凭据时门禁未失败关闭），并确认 RSA 登录的 fixture 协议通告问题。
- CI 结果与 PR 号：PR #195（首行 `基线 SHA: d152b09f05142325452b8fb4d4cd03d28333d64a`）；合并/发版/清分支按用户偏好另行确认。

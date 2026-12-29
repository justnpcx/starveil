# M 段证据：设备配对（二期）

- 基线 SHA：`52d5fe43dcbf7499bd3fb2277fe1fd50c3f3d8a1`（L 段 PR #202 合并后的 `origin/main`）
- 分支：`feat/ssh-m`
- PR：`https://github.com/justnpcx/starveil/pull/203`（首行 `基线 SHA: 52d5fe43dcbf7499bd3fb2277fe1fd50c3f3d8a1`；CI build+unit 结果见 §6）
- 版本：versionName 1.0.21 / versionCode 10021（基线 1.0.20 → patch+1；开工与发版前核对远端无同名 tag）
- 日期：2026-12-29（UTC）
- flag 状态：沿用 `SSH_FEATURE_ENABLED = true`（H 段已翻开）；本段未新增 flag，入口为「加密同步」页设备分组底部 `Device pairing` / `Pair this device`
- 工作树：`/root/starveil-m`
- 证据目录：`docs/evidence/ssh/M/`（28 张 Fire TV 截图、16 份脱敏日志、`s3-evaluation.md`）

## 0. 本段 schema 标注律声明（开工登记）

| 项 | 本段决定 | 说明 |
|---|---|---|
| 数据库版本 | **保持 3（不 bump）** | 配对不新增表/列：设备登记复用既有 `ssh_device`（`PairingService.registerDevice` 写入设备 UUID/名称/首次同步版本），Room `@Database` 仍为 version 3，无新迁移、无新 schema 文件。 |
| 信封 `schema_ver` | **保持 3（不 bump）** | 配对对象走 WebDAV 独立路径 `starveil-pairing/v1/`（`q/<objectId>/{offer,response,sealed}`、`m/{offer,response,sealed}-<id>`），**不进同步信封、不入同步对象根 `starveil-sync/v1/`**；配对完成后的设备登记与 VMK 写入由既有同步路径（`SshSyncService` / `head.json`）承载，信封结构不变。 |
| `head.json` 的 `schema_ver` | **保持 1（不 bump）** | 沿用 G/J/K/L 段既有协议，本段无 head 结构变化。 |

## 1. 设计要点与改动范围

1. **配对协议与模型（`pairing/PairingModels.kt`）**：
   - 两种模式 `qr` / `manual` 共用同一 X25519 + SAS + sealed-box 尾部；错误码 `PairingError`（`not_configured`、`sync_not_configured`、`locked`、`already_configured`、`blocked`、`webdav`、`decrypt_failed`、`expired`、`offer_invalid`、`offer_mismatch`、`response_invalid`、`already_responded`、`not_ready`、`rejected`、`closed`、`too_many_attempts`、`sealed_invalid`、`sync_failed`）。
   - 限额 `PairingLimits`：offer TTL 5 分钟、host 轮询 3 秒、joiner 轮询 2 秒、手动码失败上限 5 次/锁定 60 秒、设备名 ≤64 字符。
   - QR payload `starveil-pair://v1?u=<WebDAV URL>&o=<objectId>&k=<host ephemeral pub>&n=<nonce>&d=<device name>&e=<expiresAtMs>`，**只含地址、对象 id、临时公钥、nonce、设备名、过期时间**；解析时校验字段集合恰为 `u,o,k,n,d,e`、objectId 为 32 位 hex、公钥 32B、nonce 16B、设备名非空 ≤64、过期时间 >0，并用 `WebdavUrls.validate` 强制 `https` 且拒绝 userinfo/query/fragment。
   - 手动码 `ManualCodeCodec`：16 字节随机码 → 26 个 Crockford Base32 数据字符 + 1 个 5-bit SHA-256 校验字符（`XXXXXX-XXXXXX-XXXXXX-XXXXXX-X`），解码规范化（去分隔符、大小写/易混字符 0/O、1/I/L、U→V 归一）。
   - 对象路径 `PairingPaths`：`starveil-pairing/v1/q/<objectId>/{offer,response,sealed}`（QR）、`starveil-pairing/v1/m/{offer,response,sealed}-<id>`（手动）；手动码对象 id 为 `hex(HKDF-SHA256(ikm=code, salt=domain))`（domain 为空/`response`/`sealed`），**对象名不含码明文、不泄露码是否有效**。
   - 会话 `HostPairingSession` / `JoinSession` 持有临时私钥与码字节，`close/cancel` 时 `fill(0)` 擦除。

2. **密码学（`pairing/PairingCrypto.kt`）**：
   - X25519（`generateKeyPair`/`agree`）、HKDF-SHA256 域分离（`starveil-pairing-offer`/`object`/`response`/`sealed`/`sas`）。
   - 手动模式：offer 用码派生密钥 AEAD 加密（AD 绑定 offer 对象 id）；response/sealed 同样以码派生密钥加密并绑定各自对象 id；服务端替换 offer 公钥/密文 → 解密失败 `decrypt_failed`。
   - QR 模式：offer 明文（仅含临时公钥/nonce/设备名/过期时间），response 携带 `proof`：用 X25519(host pub, joiner priv) 派生密钥对 `{objectId, device_id, device_name, nonce}` 做 AEAD，绑定 host 临时公钥；抢配者/重放者无法伪造。
   - SAS：双方 X25519 共享密钥 + 双方临时公钥 + nonce 经 HKDF 派生 6 位十进制确认码，双端一致供人工比对。
   - Sealed box：host 以 X25519(host priv, joiner pub) 派生密钥 AEAD 封装 VMK（`{"v":1,"nonce":"<b64>","ct":"<b64>"}`），AD 绑定双方临时公钥与 nonce；仅新设备可解。
   - AEAD 统一 ChaCha20-Poly1305（BouncyCastle `BcChaCha20Poly1305`，既有依赖）。

3. **配对服务（`pairing/SshPairingService.kt`）**：
   - host 侧：`hostPrecondition()`（`READY/NO_WEBDAV/NO_SYNC/LOCKED`）、`startQrSession`/`startManualSession`（创建 `If-None-Match:*` offer 对象）、`pollHostSession`（3 秒轮询 response，校验过期/字段/proof/AEAD；返回 `Waiting/AwaitingApproval(deviceId, deviceName, sas)/Expired/InvalidResponse`）、`approveHostSession`（`If-None-Match:*` 上传 sealed 后登记设备、删除 offer/response/sealed 中本端已消费对象）、`rejectHostSession`/`cancelHostSession`（清理全部配对对象）。
   - joiner 侧：`joinerPrecondition()`（`READY/ALREADY_CONFIGURED`）、`testCredentials`（测试 WebDAV 连接，写/读/删探针）、`startQrJoin`（解析 payload、GET offer、校验过期/公钥、生成 response+proof 上传）、`startManualJoin`（先按码派生 offer 对象 id GET，解密失败计入失败次数，超 5 次锁定 60 秒；成功后上传加密 response）、`pollJoin`（2 秒轮询 sealed，先读 sealed 再兜底重读一次避免 host 先删 response 的竞态；解 sealed 取 VMK → `SshSyncKeyManager.adoptPairedVmk` → 拉取同步）、`cancelJoin`（删除本端对象并擦除）。
   - 服务端对象生命周期：成功/拒绝/过期/取消路径均删除 offer/response/sealed；`GET/DELETE` 对不存在对象返回 404 不区分「码错」与「不存在」（避免存在性泄露）。
   - 凭据保存：joiner 在 `startQrJoin/startManualJoin` 前把 WebDAV 地址/用户名/密码保存到本机加密存储（`WebdavSecretCipher`），不随配对对象/二维码/手动码传输。

4. **同步侧改动（`sync/WebdavSyncService.kt` / `sync/SshSyncKeyManager.kt` / `di/SshModule.kt`）**：
   - `WebdavSyncService` 新增 `testConnectionWith`（用表单凭据走真实 WebDAV OPTIONS + 探针写入/读取/删除）与 `completePairing`（用新收到的 VMK 解密/拉取同步并写 head，返回 `WebdavSyncOutcome`）。
   - `SshSyncKeyManager.adoptPairedVmk`：把配对得到的 VMK 包装成本机 keystore 保护的密钥材料并解锁，与既有「已有同步口令」路径互斥（`already_configured`）。
   - `SshModule.provideSshPairingService` 注入既有 WebDAV transport/route/secret cipher/同步服务。

5. **UI 与导航（`ui/PairingScreen.kt` / `ui/PairingViewModel.kt` / `ui/SyncScreen.kt` / `StarveilNavHost.kt` / `StarveilShell.kt`）**：
   - 「加密同步」页设备分组底部新增 `Device pairing`（未配 WebDAV 时副标题 `Configure encrypted sync's WebDAV first`，点击进配对页显示阻断提示 + `Open encrypted sync`）；配对页入口「Add a new device」/「Pair this device」。
   - Host 流程：生成 QR（ZXing `QrCodeImage`，尺寸按 `minOf(screenWidthDp*0.55, screenHeightDp*0.42)` 自适应，居中）或手动码；显示 `Expires in m:ss`、`Waiting for the new device...`、`Checking every 3 seconds. Refresh to issue a new code.`、`Refresh code`、`Cancel`；收到 response 后进入审批页显示新设备名与 6 位确认码、`Approve`/`Reject`；成功后 `Device paired` + 设备名 + `Done`。
   - Joiner 流程：先填 `WebDAV URL`/`Username`/`Password`（手动码模式另有 `Manual code`），`Test connection` 必须成功（`Connection OK`）才启用 `Continue`；错误显示 `Authentication failed`；过期码显示 `Pairing code expired`；等待页显示 `Waiting for approval on the old device…`、旧设备名、6 位确认码、倒计时与 `Cancel pairing`；被拒显示 `Pairing was rejected`；成功显示 `Paired and synced` + 同步结果 + `Synced to revision N`。
   - 扫码：`Scan QR code` 触发运行时相机权限；拒绝后显示 `Camera permission is required to scan the QR code. You can enter a manual code instead.` 与 `Enter manual code`/`Cancel` 兜底。
   - 路由 `ssh/pairing?role=host|joiner`（`StarveilNavHost`/`StarveilShell` 的 `ownsWindow` 覆盖），全部文案三语（`values`/`values-zh`/`values-b+zh+Hant` 各 +77 键）。
   - 设计律：复用既有 `StarveilButton`/`StarveilCard`/`TerminalSubpageTopBar`/`ProvideTerminalTheme` 与 token，无裸 `dp` 字面量/字面颜色/非 `Motion` 动画。

6. **文案与文档**：三套 `strings.xml` 各 +77 键；`CHANGELOG.md` 增 1.0.21 条目；`README.md` / `README.en.md` 版本与特性列表更新；S3 评估报告 `docs/evidence/ssh/M/s3-evaluation.md`。

7. **Fire TV 真机验证中修复的问题**：
   - **横屏 TV 上 QR 图超出屏幕导致不可扫**：原 `Modifier.fillMaxWidth(0.78f).aspectRatio(1f)` 在 1920×1080（1024dp 宽 × 540dp 高）下算出约 799dp 高，QR 下半部分与倒计时/等待文案被挤出屏幕，截图用 ZXing 解码报 `NotFoundException`。改为按 `minOf(screenWidthDp*0.55f, screenHeightDp*0.42f).dp` 定尺寸并居中（`Box` + `Modifier.size`）；重建安装后 QR 可被 ZXing 解码出完整 payload，全部文案可见（`screenshots/m1-host-qr.png`）。

## 2. M-1 验收证据

验证环境：本机临时 HTTPS WebDAV fixture（Python `ThreadingHTTPServer` + TLS，端口 18443，通配证书（域名已脱敏），Basic Auth，支持 OPTIONS/GET(ETag)/HEAD/PUT(`If-None-Match:*` → 412，临时文件原子替换)/DELETE/MKCOL，日志不记 Authorization/body），根目录 `/tmp/starveil-pairing-fixture/dav`。Fire TV `192.168.50.118`（Android 11/API 30，armeabi-v7a）安装 `.spike` 调试后缀包（1.0.21 / 10021），正式包 `com.justnpcx.starveil` 1.0.15 / 10015 未动。

双端口径：**场景 A** Fire TV 为旧设备（host，UI 生成 QR/手动码/审批），JVM 侧 `PairingLiveIntegrationTest` 为另一台真实设备（joiner，使用真实 `SocketWebdavTransport` 严格 TLS + 主机名校验（真实域名已脱敏为 `auth.example.com`），仅 DNS 解析覆盖到本机 fixture IP），`logs/live-*.log` 为 joiner 断言输出；**场景 B** JVM 侧为旧设备（host），Fire TV 为新设备（joiner，UI 输入 WebDAV 凭据与手动码），`logs/host-*.log/.out` 为 host 断言输出。

| 验收项 | 结果 | 证据 |
|---|---|---|
| **[M-1] 双设备配对全流程（QR）** | 通过 | 场景 A：Fire TV 生成 QR（截图 ZXing 解码 payload `starveil-pair://v1?u=https%3A%2F%2Fdav.example.com%3A18443%2Fdav&o=705b234e350bd3105a8c3db06a40d150&k=...&n=...&d=AFTKRT&e=1798537796142`，见 `logs/a-qr-payload.txt`，无用户名/密码/口令/VMK）；JVM joiner 测试连接成功、显示 SAS `520801`；Fire TV 审批页显示新设备 `JvmPhone` 与确认码 `520801`（`screenshots/m1-host-qr-approval.png`）；点 Approve → `Device paired`（`screenshots/m1-host-qr-done.png`）；joiner 输出 `Completed(Synced(... mergedRev=2, added=7 ...))`、`hosts=[pairhost]`、`devices=[JvmPhone:1, AFTKRT:0]`、`isUnlocked=true`（`logs/live-joiner-qr.log`）；Fire TV Sync 页 Registered devices 出现 `JvmPhone`（`screenshots/m1-sync-devices-registered.png`）；server 日志显示 PUT offer → GET offer → PUT response → 轮询 GET sealed 404/GET response 200 → 审批后 PUT sealed → DELETE offer/response → joiner GET sealed → 同步 GET head/object → 清理 DELETE（`logs/a-server.log`） |
| **[M-1] 双设备配对全流程（手动码）** | 通过 | 场景 A：Fire TV 生成手动码 `4JJ70A-5Z5YAZ-D3W5X5-M19X4F-RGZ`（`screenshots/m1-host-manual-code.png`）；JVM joiner 手动码寻址 offer、SAS `394612`；Fire TV 审批页 `JvmManualPhone`/`394612`（`screenshots/m1-host-manual-approval.png`）；Approve → `Completed`，`hosts=[pairhost]`、`devices=[JvmManualPhone:1, AFTKRT:0]`（`logs/live-joiner-manual.log`）；对象 `/m/offer-2145…`、`/m/response-88e3…`、`/m/sealed-7cbd…` 全部删除，对象名为 HKDF hex 不含码明文（`logs/a-server.log`） |
| 场景 B：Fire TV 为新设备（手动码）成功配对 | 通过 | JVM host 生成码 `RB0H34-4VAHQ2-Z7M0MB-12SJB9-V4M`；Fire TV 表单输入地址/凭据，先以错误密码测试得 `Authentication failed`（`screenshots/m2-joiner-test-wrong-pass.png`），改正确密码 `Connection OK`（`screenshots/m2-joiner-test-ok.png`），Continue 后等待页显示旧设备 `JvmHost`、确认码 `548460`（`screenshots/m2-joiner-waiting-success.png`），与 host 日志 `AwaitingApproval(deviceName=AFTKRT, sas=548460)` 一致（`logs/host-pair.log`、`host-pair.out`）；host 触发 approve → `host.devices=[JvmHost:1, AFTKRT:0]`、`host.done=ok`；Fire TV 显示 `Paired and synced` / `Synced to revision 1`（`screenshots/m2-joiner-done.png`）；Done 后 Sync 页 Registered devices 显示 `AFTKRT (This device)` + `JvmHost`（`screenshots/m2-joiner-sync-devices.png`），SSH 主机列表出现 `pairhost root@10.1.2.4 · Direct`（`screenshots/m2-joiner-hosts.png`）；server 日志 PUT sealed → DELETE offer/response → GET sealed 200 → GET head/object → DELETE sealed/offer/response 全 204/404（`logs/b-server-success.log`） |
| 旧设备批准 / 拒绝生效 | 通过 | 批准：两场景 Approve 后设备登记且 joiner 解锁并同步（上两行）；拒绝：场景 B 触发 host reject → `host.rejected_by_operator`、`host.done=rejected`（`logs/host-reject.log`、`host-reject.out`），Fire TV 等待页显示确认码 `813834`（与 host 一致，`screenshots/m2-joiner-waiting-reject-flow.png`）后转为 `Pairing was rejected`（`screenshots/m2-joiner-rejected.png`）；host 清理 offer/response/sealed（`logs/b-server-reject.log`） |
| 确认码（SAS）双端一致 | 通过 | QR：`520801`（Fire TV 审批页 vs `live-joiner-qr.log`）；手动码：`394612`（Fire TV 审批页 vs `live-joiner-manual.log`）；场景 B 成功：`548460`（Fire TV 等待页 vs `host-pair.log`）；场景 B 拒绝：`813834`（Fire TV 等待页 vs `host-reject.log`） |
| 过期 offer 拒绝 | 通过 | 场景 B：host 时钟偏移 `-360000ms` 生成已过期码 `JDQF77-4GRWD0-P2PCNN-KKF878-HC8`；Fire TV 表单点 Continue 后显示 `Pairing code expired`（`screenshots/m2-joiner-expired.png`）；server 日志 GET offer 200 → joiner 立即 DELETE offer 204、DELETE response/sealed 404（`logs/b-server-expired.log`、`host-expired.log/.out`）；单测 `SshPairingServiceTest` 覆盖 host/joiner 两侧过期判定 |
| 重放/重用码拒绝 | 通过 | 场景 A：已用过的同一手动码再次 `startManualJoin` → `expected_error=decrypt_failed`、`joiner.done=negative_ok`（`logs/live-reuse.log`，原因：offer 已删除/不可解，与错误码不泄露存在性一致）；单测覆盖已响应/重复 response 拒绝 |
| 抢配（response 抢先写入）拒绝 | 通过 | 场景 A：Fire TV 生成手动码 `Z9Z80G-H8DPJK-T4V1CA-9E35WJ-P41`，后台每 0.5 秒对 response 对象 PUT 垃圾 24B（`response-f0f2dc7cb95794e746d8f0fa612ee96d`）→ joiner 得到 `expected_error=already_responded`（`logs/live-race.log`）；Fire TV 轮询校验失败显示 `New device response failed verification`（`screenshots/m1-host-race-rejected.png`）；Cancel 后对象清理为 0（`logs/a-server.log` 末尾 DELETE offer 204、response 404、sealed 404）；单测 `SshPairingServiceTest` 覆盖 create-only 抢配与 InvalidResponse 清理 |
| 服务端替换 offer 公钥被 AEAD 拒绝 | 通过 | 场景 A：Fire TV 生成手动码 `KV91EH-VH9SZ9-XGYQNE-Z1RWZ5-SMT`，测试工具用另一密钥对重算/覆盖 `PUT /dav/starveil-pairing/v1/m/offer-d1ce9305cc7a85f7c1365b927cabb929`（201）→ JVM joiner `expected_error=decrypt_failed`、`negative_ok`（`logs/live-tamper.log`）；Fire TV 仍显示等待（`screenshots/m1-host-manual-tampered-waiting.png`），Cancel 后对象 0（`logs/a-server.log`）；单测 `PairingCryptoTest` 覆盖 AD/密钥不匹配解密失败 |
| 配对对象删除（offer/response/sealed 全清） | 通过 | 场景 A/B 各路径 server 日志末尾均见 `DELETE offer/response/sealed`（成功为 204 + 幂等 404；过期/拒绝为 204/404）；脚本清点 `starveil-pairing` 文件数 0；`SshPairingServiceTest` 断言成功/拒绝/取消后 `pairingPaths()` 为空 |
| 手动码寻址 offer（无码明文、错误码不泄露存在性、限次） | 通过 | 对象 id = HKDF(code, domain) hex（`logs/a-server.log` 中 `/m/offer-2145…` 等与码 `4JJ70A-…` 无对应）；错误/过期/重用码均返回 `decrypt_failed`（`live-reuse.log`/`live-tamper.log`）；失败 5 次锁 60 秒由 `SshPairingServiceTest` 与 `PairingCryptoTest` 覆盖（`too_many_attempts`） |
| 相机权限拒绝兜底 / 手动码兜底 | 通过 | 新装 `.spike` 点 `Scan QR code` → 系统权限对话框（`screenshots/m2-scanner-permission.png`）→ Deny → 显示 `Camera permission is required to scan the QR code. You can enter a manual code instead.` 与 `Enter manual code`/`Cancel`（`screenshots/m2-scanner-denied-fallback.png`）→ 点 `Enter manual code` 进入手动码表单（URL 为空需手动输入地址与凭据，`screenshots/m2-scanner-manual-fallback.png`） |
| 360dp 与 1.3 字号无裁切 | 通过 | `wm size 1080x2400` + `wm density 480`：配对落地页与手动码表单完整无溢出（`screenshots/m2-pairing-360dp.png`、`m2-joiner-form-360dp.png`）；`font_scale 1.3`：落地页与表单无裁切（`screenshots/m2-pairing-font13.png`、`m2-joiner-form-font13.png`）；验证后已 `wm size reset`/`wm density reset`/`font_scale 1.0` |

## 3. M-2 验收证据

| 验收项 | 结果 | 证据 |
|---|---|---|
| QR 内容不含 VMK / 同步口令 / WebDAV 凭据 | 通过 | 真机 QR 截图经 ZXing 解码得到的 payload 仅含 `u/o/k/n/d/e` 六字段（`logs/a-qr-payload.txt`，地址已脱敏为 `dav.example.com`），无用户名/密码/口令/VMK；`PairingQrPayload.parse` 拒绝多余/缺失字段、非 https 地址、userinfo/query/fragment（`PairingCryptoTest`）；`SshPairingService` 生成 QR/offer 不读取 VMK 或同步口令，仅持有临时公钥/设备名/过期时间 |
| 手动码内容不含 VMK / 同步口令 / WebDAV 凭据 | 通过 | 手动码仅为 16 字节随机数 + 校验字符（`ManualCodeCodecTest` 往返/校验/规范化）；对象名由 HKDF 派生 hex，不含码明文（`logs/a-server.log`）；WebDAV 用户名/密码仅保存在 joiner 本机加密存储，不写入配对对象（`SshPairingService.saveJoinerConfig`） |
| 新设备补 WebDAV 凭据引导实测 | 通过 | 场景 B：Fire TV 新装 `.spike` 无 WebDAV 配置，进入手动码表单须填 `WebDAV URL`/`Username`/`Password`；错误密码测试连接显示 `Authentication failed` 且 Continue 不可用（`screenshots/m2-joiner-test-wrong-pass.png`、`m2-joiner-form-empty.png`）；正确凭据测试连接 `Connection OK` 才可 Continue（`screenshots/m2-joiner-test-ok.png`）；配对成功后同步完成（`m2-joiner-done.png`） |
| S3 兼容对象存储评估报告入证据（只评估不实现） | 通过 | `docs/evidence/ssh/M/s3-evaluation.md`（86 行）：现有 WebDAV 模型映射表、S3 寻址/签名（SigV4）/条件写（S3 PutObject 无 `If-None-Match:*`，需 HEAD 预检 + 协议层 AEAD/proof 兜底，ETag/`If-Match` 辅助，DeleteObject 幂等，ListObjectsV2 清理）、与 `head.json` 映射（不升 `schema_ver`，无跨设备 CAS，沿用冲突恢复口径）、凭据/安全风险表（长期 AK/SK 最小权限、不落日志/预签名、对象名元数据可见、必须 https、生命周期规则、区域合规）、工作量拆分与触发裁定条件；结论为**本段不实现**，未改 schema/About/许可证 |
| 依赖与 About/许可证 | 通过（无新增第三方库） | `feature:ssh` 新增 `zxing-android-embedded` 与 CameraX（`camera-core/camera2/lifecycle/view`）依赖；这些库原已随 `:app`/`:feature:profiles` 分发并在 About 许可证页（三语）列有 AndroidX/Jetpack Compose 与 ZXing（Apache-2.0）条目，本段**未新增第三方库**，About/`assets/licenses/` 无变更 |

## 4. 单测与静态检查

- `ManualCodeCodecTest`（4 例）：编解码往返、校验字符、规范化（大小写/分隔符/易混字符）、单字符错误拒绝（≥25/27 被拒，位置 0 必拒；5-bit 校验对固定码在位置 14/25 存在 1/32 碰撞属校验强度固有限制）。
- `PairingCryptoTest`（6 例）：QR payload 编解码与畸形/非 https 拒绝、X25519 共享密钥/HKDF 域分离、手动码 AEAD 加解密与 AD 绑定、QR proof 生成/验证、SAS 双端一致、sealed box 封装/解封与篡改拒绝。
- `SshPairingServiceTest`（11 例）：QR 全流程（offer→response→approval→sealed→VMK→同步）、手动码全流程、过期、重放/重用、抢配（create-only 412 + InvalidResponse 清理）、服务端替换 offer 拒绝、拒绝/取消清理对象、手动码失败限次锁定、错误码不泄露存在性、precondition 门禁、设备登记。
- `PairingLiveIntegrationTest`（2 例）：环境变量驱动的真实 HTTPS WebDAV 双端集成测试（`liveJoinerPairs`/`liveHostPairs`）；无 env 时 `assumeTrue` 跳过（CI 中 skip，本段真机验证时由上述场景 A/B 实跑）。
- 全量 `:feature:ssh:testDebugUnitTest`：577 tests，0 failures，0 errors，29 skipped（含 `PairingLiveIntegrationTest` 2 例无 env 跳过、`SshFixtureIntegrationTest` 5 例既有 fixture sshd 条件跳过等既有条件跳过）。
- 静态检查（QR 尺寸修复后复跑）：`scripts/leak-scan.sh` → `leak-scan: clean`；`checkTranslations` → 12 modules / 2284 strings 全部已翻译；`uiTokenCheck` → 14 files with existing dp debt, all within baseline; no literal colours；`motionTokenCheck` → 125 files, all animations use Motion。

## 5. 偏差与未宣称项

1. **双设备口径**：Fire TV 只有一台且无摄像头/无第二台 Android 真机；QR/手动码双端流程采用「Fire TV（真机）+ JVM 测试客户端（真实 `SocketWebdavTransport` 严格 TLS，仅 DNS 解析指向本机 fixture）」双向验证：场景 A Fire TV 为 host、JVM 为 joiner；场景 B JVM 为 host、Fire TV 为 joiner。JVM 侧使用 Robolectric 环境，但网络/加密/同步路径为生产实现（`SshPairingService` + `SocketWebdavTransport` + `SshSyncService`）。
2. **QR 扫描相机路径未在真机端到端验证**：Fire TV 无摄像头，无法实际对准屏幕扫码；本段验证了 QR 生成与可解码（ZXing 解码截图 payload 并交给 JVM joiner 走 `startQrJoin` 成功），以及 Fire TV 上 `Scan QR code` 的权限请求与拒绝后手动码兜底 UI。相机取景解码逻辑依赖 `zxing-android-embedded` 既有 `ScanContract` 流程，未在带摄像头设备上实扫。
3. **Fire TV 环境与脱敏**：验证使用 `.spike` 调试后缀包（1.0.21 / 10021），验后已卸载，正式包 `com.justnpcx.starveil` 保持 1.0.15 / 10015 未动；验证期间临时禁用 `com.amazon.tv.ime/.FireTVIME` 与 `com.sohu.inputmethod.sogou/.SogouIME` 以稳定输入注入，验后已恢复并设回 `FireTVIME`；`wm size`/`wm density`/`font_scale` 已恢复；`/sdcard/ui.xml` 已删除；临时 HTTPS WebDAV fixture、测试脚本/日志目录与辅助 APK 均已清理。截图中的真实地址已用 Pillow 重绘替换为 `dav.example.com`，日志不含真实域名/IP/口令/VMK（`a-qr-payload.txt` 同步替换）。
4. **测试凭证**：fixture 账号为一次性测试账号（不入证据）；同步口令与 VMK 仅存在于内存/测试进程，未写入任何证据文件。
5. **对象存储 S3**：仅评估不实现（`s3-evaluation.md`），未改 schema、About、许可证，未新增依赖。
6. **单字符校验碰撞**：手动码 5-bit 校验对固定码在少数位置存在 1/32 概率漏检（单测以 ≥25/27 拒绝与首字符必拒断言）；不宣称「任意单字符错误 100% 检出」。
7. **H-2 残留 9 项与 16KB 页设备安装**：仍按 I 段证据口径保持「待真机/未执行」，本段未宣称通过。
8. **测试工具辅助**：`PairingLiveIntegrationTest` 仅由环境变量启用，CI 中 skip；未改变 CI 工作流或新增常驻服务。

## 6. 提交与 CI

- 分支：`feat/ssh-m`（基于 `52d5fe43dcbf7499bd3fb2277fe1fd50c3f3d8a1`）。
- PR：`https://github.com/justnpcx/starveil/pull/203`（首行 `基线 SHA: 52d5fe43dcbf7499bd3fb2277fe1fd50c3f3d8a1`）。
- CI `build` + `unit`：PR #203 head `5864397e` 的 `Build` 工作流 completed / success（run 52498664524：Translations、Leak scan、Design tokens、Motion tokens、Assemble debug、Unit tests、CI watcher tests、Lint、Upload the arm64 debug APK 全部 success）。
- 合并与 tag/Release 待用户确认后执行。

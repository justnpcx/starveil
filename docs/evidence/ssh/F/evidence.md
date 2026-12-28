# F 段证据：同步 P0 加密信封、分级、合并、密钥槽与吊销（flag 关合并）

- 基线 SHA：`39f4082242aa51349fb942d6f79305d66484f144`（E 段 PR #195 合并后的 `origin/main`）
- 分支：`feat/ssh-f`
- PR：`https://github.com/justnpcx/starveil/pull/196`（首行 `基线 SHA: 39f4082242aa51349fb942d6f79305d66484f144`）
- 版本：versionName 1.0.15（沿用基线）
- 日期：2026-12-28（UTC）
- flag 状态：提交时 `SSH_FEATURE_ENABLED = false`（`app/src/main/java/com/justnpcx/starveil/SshFeatureFlag.kt:10`）；Fire TV 验证使用临时把 flag 置 `true`、debug 加 `applicationIdSuffix = ".spike"` 的验证包（验后已还原）
- 工作树：`/root/starveil-f`
- 证据目录：`docs/evidence/ssh/F/`（11 张 Fire TV 截图、10 份日志/文本、1 个独立解包脚本）

## 0. 验证环境与工具

- 设备：Fire TV Stick 4K Max（2 代），型号 `AFTKRT`，Android 11 / API 30（按用户要求所有验证优先使用 Fire TV）。
- 显示：1920×1080 / 320dpi，设备 en 区域；正式版 `com.justnpcx.starveil` 保留未动。
- 平台限制（Fire TV 实测）：无生物识别硬件、无 `CONFIRM_DEVICE_CREDENTIAL` 可解析 Activity、无 DocumentsUI（`OPEN_DOCUMENT`/`CREATE_DOCUMENT` 无 Activity）。
- 验证包：`com.justnpcx.starveil.spike`（临时 flag=true + debug 后缀，不覆盖正式版，验后卸载并清数据）与测试包 `com.justnpcx.starveil.spike.test`（`app-armeabi-v7a-debug.apk` + `app-debug-androidTest.apk`）。
- 设备端真实加密链路：临时仪器测试 `FRoundTripInstrumentedTest`（不提交仓库，验后删除）使用真实 SQLCipher（`SshDatabase.build` + `SshKeystoreSecretStore`）与 AndroidKeyStore（`AndroidKeystoreAesGcm` / `EnvelopeKeyMaterialCipher`），非 JVM 假实现。第一阶段导出后卸载应用（清数据并重建新 SQLCipher DB 与新 Keystore 口令文件）再安装导入，满足「跨清数据 + 新 Keystore」口径。
- JVM/Robolectric 单测：`feature:ssh` 427 例（27 skipped：既有 `SshConnectionManagerE2ETest` 20 例与 fixture 依赖用例在无 fixture 时跳过，`SshFixtureIntegrationTest` 5 + `SshKbdFixtureTest` 2 为既有跳过）；`app` 68 例。
- 本地连接 fixture：`127.0.0.1:2222` 最小 paramiko 服务器（用户 `svtest`，密码认证，PTY + bash，应答 keepalive），仅用于 F-3 两个合并活会话 E2E 测试；日志见 `logs/f3-live-session-e2e.txt`。
- 独立解包脚本：`docs/evidence/ssh/F/unpack_envelope.py`（Python `cryptography` 51.0.0：Argon2id + ChaCha20-Poly1305），按 F 段信封头字段序、口令槽 AD、载荷 AD 独立实现；只输出结构摘要，不输出载荷内容。脚本对 Fire TV 导出的信封实测可解开，并验证错误口令被拒（`logs/f2-default-off-unpack.txt`、`logs/f1-unpack-wrong-passphrase.txt`）。

## 1. 验收逐条对账

### [F-1] 信封往返、七类拒绝、槽位 AD、无自动轮换、前向兼容、跨实现互通

| 验收点 | 实测 | 证据 | 结论 |
|---|---|---|---|
| 跨清数据 + 新 Keystore 往返（同机往返不算过） | Fire TV 真实设备两阶段：phase1 在真实 SQLCipher + AndroidKeyStore 上建同步（Argon2id 64MiB/t3/p1）、生成恢复密钥并验证恢复密钥解锁、写分组/主机/命令/known_host/生成密钥/7 项偏好后导出信封（7,785 B，头 223 B，载荷密文 7,562 B，记录 18 条含 pref 7 条，rev=1）；卸载应用（清数据）后全新安装（新 DB + 新 Keystore 口令文件），phase2 断言无本地槽位、无主机；无口令导入返回 `NeedsPassphrase`，错口令与篡改尾字节均 `Rejected` 且槽位仍为空；正确口令导入 `Completed`（`slotAdopted=true`，rejected 0，added 12 / updated 0，6 条内置命令因哈希相等跳过），逐项恢复分组、主机、命令、known_host、密钥公钥与 7 项偏好；状态 `max_seen_rev=1`、本地 `rev` 保持 0、两槽/两盐/`kdf_params` 与信封头一致；随后再导出 rev=2 且两槽/两盐/参数与导入头一致 | `logs/device-phase1-export.txt`（`setupMs=12389 exportMs=200 bytes=7785 header=223 payloadCt=7562 records=18 prefs=7 rev=1`）、`logs/device-phase2-import.txt`（`importMs=8196 added=12 updated=0 groups=1 hosts=1 snippets=7 knownHosts=1 keys=1 prefs=7 rev=2`）、`logs/f2-default-off-unpack.txt`、`SshSyncServiceTest.new device import restores records prefs and adopts slots`、`SshSyncMergeTest.new device restores all prefs item by item and recovery key unlocks` | 通过（Fire TV 实测） |
| 七类拒绝：错口令 / 篡改头部任一字节 / 篡改密文 / 超钳制参数 / 未知版本 / payload_len 与文件长不符（含尾部多余字节）/ 头与载荷 rev·device 不一致 | 错口令：单测 `SshEnvelopeTest` + Fire TV phase2；头部任一字节：`SshEnvelopeTest` 循环篡改 223 个头字节逐一断言解析或载荷 AEAD 拒绝；密文篡改：末字节翻转断言 `TAMPERED`（Fire TV phase2 同测）；超钳制参数：`argon_m_kib=1GiB`/`argon_t=0`/`argon_p=5` 在派生前置校验拒绝且耗时 <500 ms（不触发大内存 KDF）；未知版本：`format_ver=2`/`kdf_id=2`/`wrap_alg=2` 返回 `UPGRADE_REQUIRED`；长度不符：尾部多 1 字节与截断 1 字节返回 `LENGTH_MISMATCH`；头与载荷 `rev`/`device` 不一致：`SshSyncMergeTest.header payload rev and device mismatch rejected with state untouched` 断言状态不变 | `SshEnvelopeTest`（7 例）、`SshSyncMergeTest`、`logs/device-phase2-import.txt` | 通过 |
| 恢复槽 AD（改口令/换 argon 参数后恢复密钥仍解、两槽互换解不开、篡改 argon 参数口令槽解不开） | `SshEnvelopeTest.recovery slot ad survives passphrase change and argon param change while swapped slots fail`：改口令重包口令槽、改 argon 参数后旧恢复密钥仍解出同一 VMK；口令槽与恢复槽互换（nonce+密文）互相解不开；篡改头内 argon 参数后口令槽 AD 不匹配解不开 | `SshEnvelopeTest` | 通过 |
| 无自动轮换（连导 10001 次 VMK/两槽不变、grep 无 `vmk_encrypt_count`） | `SshEnvelopeTest.exporting repeatedly does not rotate vmk or slots`：首导 + 连导 10,000 次共 10,001 次导出，口令槽/恢复槽/两盐/两包裹密文完全不变，VMK 可由恢复密钥解出，载荷 nonce 每次随机不同；全仓 `grep vmk_encrypt_count` 无结果 | `SshEnvelopeTest`；静态 grep | 通过 |
| 前向兼容（schema_ver=2 / 未知 entity / 未知枚举 / 未知 pref 键整包拒绝且 max_seen/webdav_head_rev/槽位/last_head_hash 全不动） | `SshSyncMergeTest.forward compatibility rejects newer schema unknown entity enum pref key with state untouched`：四类包均 `Rejected(UPGRADE_REQUIRED)`；导入后 `max_seen_rev=0`、`webdav_head_rev=0`、`last_head_hash=null`，口令槽/恢复槽/kdf_salt 字节与导入前一致 | `SshSyncMergeTest`、`SshSyncPayloadTest` | 通过 |
| 跨 crypto 实现互通 | BouncyCastle 1.86 与平台 JCE ChaCha20-Poly1305 双向互通单测 `SshEnvelopeTest.bc and jce chacha20 poly1305 implementations interoperate`；另用独立 Python `cryptography` 实现解开 Fire TV 导出信封，并在错误口令下 `InvalidTag` 拒绝 | `SshEnvelopeTest`、`logs/f2-default-off-unpack.txt`、`logs/f1-unpack-wrong-passphrase.txt`、`unpack_envelope.py` | 通过 |

### [F-2] 分级证明、T2 开关存储、安全开关降级报告

| 验收点 | 实测 | 证据 | 结论 |
|---|---|---|---|
| T2 默认关解包无密码/私钥/订阅（测试口令解包脚本入证据） | Fire TV phase1 信封由独立脚本 `unpack_envelope.py` 解包：记录计数 `group=1 host=1 key=1 known_host=1 pref=7 snippet=7`；检查 `host_password_fields=0`、`key_private_key_fields=0`、`subscription_records=0`，`t2_default_off_clean=true`；phase1 同时断言载荷 JSON 与原始字节均无明文主机密码、无私钥、无 `blob_base64` | `logs/f2-default-off-unpack.txt`、`unpack_envelope.py`、`logs/device-phase1-export.txt`、`SshSyncServiceTest.T2 defaults omit secrets and per-item opt-in exports only enabled items` | 通过 |
| 逐项开只含所开项 | `SshSyncServiceTest.T2 defaults omit secrets and per-item opt-in exports only enabled items`：打开主机密码同步 + 导入密钥同步 + 订阅 T2 后，导出载荷才出现主机密码、`private_key`、`blob_base64`，且 `secretSkippedEffectiveOff=0` | `SshSyncServiceTest` | 通过 |
| T0 永不出现 | 本机生成密钥仅同步公钥（载荷无 `private_key`，导入端 `privateCiphertext=null`）；`SshSyncPayloadTest` 意图不变量拒绝 `source=generated` 且 `sync_opt_in=1` 的记录；Fire TV phase1 生成密钥后脚本检查 `key_private_key_fields=0`；会话表 `ssh_session` 不在实体类型与载荷序列化中 | `SshSyncServiceTest`、`SshSyncPayloadTest`、`logs/f2-default-off-unpack.txt` | 通过 |
| 订阅 T2 开关存 `subscription_sync_enabled`（默认 0、重启保留、信封内无此字段、他机开启不改变本机值、关后元数据保留不写墓碑） | `SshSyncServiceTest.subscription materialization respects local T2 switch and does not propagate switch`：本机默认 0；他机开启并导出后，信封 JSON 不含 `subscription_sync_enabled`，本机导入被跳过、本机值仍 0、本地订阅 blob 仍为 null；本机开启后再导入才应用。`SshSyncMergeTest.T2 off retains metadata without tombstone and re enable materializes changes`：关后 `ssh_sync_blob` 元数据保留、不写订阅墓碑、导出不含 `blob_base64`，关期间改动在重开后成新版本并接旧链。Fire TV 强杀重启后同步配置与锁定状态保留（见 F-4 截图/日志），开关列存于独立 Room 状态表 | `SshSyncServiceTest`、`SshSyncMergeTest`、`screenshots/hub-sync-locked.png` | 通过 |
| 安全开关导入降级报告 | `SshSyncMergeTest.security switch downgrade reported on import and not propagated back`：导入后主机 `password_sync=1` 但 `password_sync_effective=0`，报告 `securityPending` 列明 `password_sync`；本机再导出不含 `password_sync_effective`，源设备 effective 保持开启不被回写；`HostEditScreenTest` 覆盖 OSC52 待确认副行、intent-only/local-only 状态与旧秘密版本提示；`KeyvaultScreenTest` 覆盖导入密钥同步开关 | `SshSyncMergeTest`、`HostEditScreenTest`、`KeyvaultScreenTest` | 通过 |

### [F-3] 合并语义、秘密应用、墓碑、祖先链、复活、活会话、校验、顺序、确定性 uuid、trust_source、物化

| 验收点 | 实测 | 证据 | 结论 |
|---|---|---|---|
| 快进（含离线连改两步不误报冲突）/跳过 | `SshSyncMergeTest.offline two step edits fast forward and local descendant skip keeps local edit`；`SshSyncServiceTest.tombstone propagates and old package cannot resurrect`（旧包不复活）；`SshSyncMergeTest.incoming record descending from deleted version resurrects automatically` | `SshSyncMergeTest`、`SshSyncServiceTest` | 通过 |
| 分叉冲突 UI 与裁决后他机收敛 | `SshSyncServiceTest.fork conflict requires decision and both devices converge`（取消零落库、选入方、对端再导入不冲突）；`SyncScreenTest.conflict dialog requires a choice and applies or cancels`；冲突项按 `(entity_type, uuid)` 定序 | `SshSyncServiceTest`、`SyncScreenTest` | 通过 |
| 墓碑传播与不自动 GC（全设备 ack + 满 180 天 + 吊销后墓碑仍保留、旧包带回被删记录仍被拦截） | `SshSyncMergeTest.tombstones retained after all acks elapsed time and revocation`（所有设备 ack、时间推进超过 180 天、吊销后墓碑仍在）；`SshSyncServiceTest.tombstone propagates and old package cannot resurrect`（强制导入旧包仍不复活）；`SshSyncMergeTest.tombstone tombstone merge and orphan tombstone store without conflict` | `SshSyncMergeTest`、`SshSyncServiceTest` | 通过 |
| pref 逐键与 subscription 记录级合并（双改不互覆盖） | `SshSyncMergeTest.pref per key merges without overwrite and subscription conflicts per record`；`SshSyncServiceTest.pref materialization versions per key and applies tombstones`（逐键版本、改回原值不产生版本、清除写墓碑）；`SshSyncMergeTest.subscription clear materializes tombstone and peer clears` | `SshSyncMergeTest`、`SshSyncServiceTest` | 通过 |
| 安全开关意图开而 effective 关且降级不传播回源设备 | 同 F-2 `security switch downgrade reported on import and not propagated back`；主机编辑页/终端设置页/密钥详情页 UI 测试见 F-2 | `SshSyncMergeTest`、`HostEditScreenTest`、`KeyvaultScreenTest` | 通过 |
| 重复三元组警告 / known_hosts 红色帧 / 合并报告计数对账 | `HostListScreenTest.duplicate host triple shows warning card and unique list hides it`（重复三元组显示警告卡、唯一列表隐藏）；`SshSyncMergeTest.known host fingerprint conflict uses red frame and keep local converges peer`（同 uuid 不同指纹红色帧，保留本机写裁决版本后对端收敛不重复弹窗）；`SshSyncMergeTest.package inconsistency and dangling refs reported without placeholder records`（`danglingHostsGroup=1`、`danglingHostsKey=1`、`danglingSnippets=1`、坏记录拒绝计数）；各合并测试对 `added/updated/deleted/conflictsResolved/rejectedRecords/securityPending` 计数断言 | `HostListScreenTest`、`SshSyncMergeTest` | 通过 |
| 秘密传播与应用（只改密码经 secret_rev 传播、哈希输入无秘密、无秘密保留密文、版本不一致不转出旧秘密、结果 secret_rev=null 清密文；仅 secret_rev 相等应用：哈希相等补齐、后代/选本机/未裁决不应用、选入方应用、null 却带秘密拒绝、意图不变量违反拒绝） | `SshSyncServiceTest.password change propagates via secret_rev and is applied only at matching rev`（只改密码 `secret_rev` 变化、载荷含新密码不含旧密码、effective 关不导出并报告、确认后应用）；`SshSyncMergeTest` 中 `hash equal import fills missing secret without new version`、`incoming without secret keeps local ciphertext and mismatch is not exported`、`result secret rev null clears local ciphertext`、`secret with null rev rejected and save intent without secret imports with validation`、`conflict undecided and keep local discard incoming secret decision incoming applies`；`SshSyncPayloadTest.intent invariant violations are rejected per record` | `SshSyncServiceTest`、`SshSyncMergeTest`、`SshSyncPayloadTest` | 通过 |
| 保存意图开而本机无密文的导入态 UI 与校验 | `SshSyncMergeTest.secret with null rev rejected and save intent without secret imports with validation`（意图开无密文合法导入态）；`HostEditScreenTest` 中 `intent-only and local-only mismatch states show their own copy`、`stale secret rev shows the old password copy`、`local-only mismatch keeps the clear row visible`、`password save and sync switches are linked and require a password` | `SshSyncMergeTest`、`HostEditScreenTest` | 通过 |
| 墓碑五分支（直删、删后改、并发改删冲突、墓碑合并、孤墓碑存入）与裁决后对端收敛 | `SshSyncServiceTest.tombstone propagates and old package cannot resurrect`（直删）；`SshSyncMergeTest.incoming record descending from deleted version resurrects automatically`（删后改）；`tombstone versus local edit conflict delete path converges` / `tombstone versus local edit conflict keep resurrects and converges`（并发冲突两路裁决收敛）；`tombstone tombstone merge and orphan tombstone store without conflict`（墓碑合并/孤墓碑）；`record versus local tombstone conflict keep accepts and delete keeps tombstone`（记录对本地墓碑两路） | `SshSyncMergeTest`、`SshSyncServiceTest` | 通过 |
| 祖先链顺序截断（两链各满 32 互不重叠裁决后 parent/被弃方哈希保留、交换角色结果链一致、内容改回旧值链不含自身、坏链四类拒绝） | `AncestorChainTest` 7 例（`newChain prepends old hash removes new self and caps at 32`、`mergeChains is deterministic and keeps pinned slots`、`validate rejects duplicates self overlong and parent mismatch`、`tombstoneChain starts with parent and dedupes` 等）；`SshSyncMergeTest.decision role swap yields identical chain and content changed back excludes self`；`SshSyncPayloadTest.record ancestor chain rejects all four bad chain classes` | `AncestorChainTest`、`SshSyncMergeTest`、`SshSyncPayloadTest` | 通过 |
| 复活优先级（同包记录+墓碑同 uuid 整组拒绝、lamport/updated_at 更大但互不为祖先不自动复活进冲突、活会话/种子不复活） | `SshSyncMergeTest.package inconsistency and dangling refs reported without placeholder records`（同包同 uuid 记录+墓碑 `package_inconsistent`，该 uuid 组拒绝、其余记录正常合并）；墓碑表分支测试中非祖先并发走冲突不自动复活；`incoming record descending from deleted version resurrects automatically` 仅祖先链成立时复活；活会话/种子不参与复活判定（合并只按祖先链分类） | `SshSyncMergeTest` | 通过 |
| 合并活会话（删主机不断连接、断开后不重连且会话行保留、复活重绑；改 tmux 名更新行+横幅；改地址/删钥/清秘密/换指纹后重连按新值预检） | 本地 paramiko fixture 上 2 个 E2E 实测通过：`sync host delete keeps connected session until transport drops then retains without redial`（连接不断、断开后 `retained_disconnected` 且不再拨号、会话行保留、复活清横幅）；`sync tmux rename updates session row and banner without breaking connection`（连接不断、横幅与行内 tmux 名更新、拨号数不变）。`SshConnectionManagerSyncTest` 3 例覆盖恢复会话行删除/复活、删钥清口令缓存、清秘密/known_host 通知；既有 B 段预检测试 `SshConnectionManagerTest.key host with deleted key blocks in preflight with zero dial`、`state change after preflight aborts before dial and re-preflights` 验证重连按最新值预检；known_host 通知不改活连接、下次拨号读取新 pin | `logs/f3-live-session-e2e.txt`、`SshConnectionManagerSyncTest`、`SshConnectionManagerTest` | 通过（E2E 在本地 fixture 运行，非 Fire TV；见偏差声明） |
| 导入校验拒绝样本（控制字符、超长、坏会话名、content_hash 复算不符） | `SshSyncPayloadTest.per record validation rejects bad content hash control chars and overlong fields`、`valid records pass and round trip through encode decode`；`SshSyncPayloadTest.tombstone validation rejects bad chains and unknown pref keys`；`SshSyncPayloadTest.decode rejects newer schema unknown entity unknown enum and too many records` | `SshSyncPayloadTest` | 通过 |
| 合并顺序（同包记录随机打乱重导结果一致、引用目标后到/缺席/已墓碑三路悬空呈现与报告计数、分叉整包暂存不部分提交且取消零落库、秘密/effective 以合并前快照为准） | `SshSyncPayloadTest.encode sorts records tombstones and devices so shuffled input is byte identical`；`SshSyncMergeTest.package inconsistency and dangling refs reported without placeholder records`；`SshSyncServiceTest.fork conflict requires decision and both devices converge`（取消后本地值不变、零落库）；`SshSyncMergeTest.external pref written before room commit reimports idempotently`、`export abandons and rebuilds when pref changes after snapshot`（快照隔离/外部值复核） | `SshSyncPayloadTest`、`SshSyncMergeTest`、`SshSyncServiceTest` | 通过 |
| 确定性 uuid（known_host 双机独立 TOFU 同 uuid 合并一条、规范化三向量、伪造 uuid 记录拒绝、清除指纹墓碑传播后重新 TOFU 复活他机接受不冲突） | `SshSyncServiceTest.known_host deterministic uuid merges independent tofu on two devices`（不同大小写/尾点/算法大小写得同一 uuid，同内容哈希跳过保留 local）；`SshSyncPayloadTest.known host deterministic uuid and normalization vectors`（主机名大小写+尾点、IPv6 全写、IDNA punycode 三向量与 UUIDv5 向量）；`SshSyncPayloadTest` 伪造 uuid/非规范地址拒绝；`SshSyncMergeTest.known host clear tombstone propagates and re tofu resurrection converges` | `SshSyncServiceTest`、`SshSyncPayloadTest`、`SshSyncMergeTest` | 通过 |
| trust_source 分情形（新入/快进置 sync、哈希相等不降级 local/sync_confirmed、选入方置 sync、红色帧保留本机写裁决版本后对端收敛） | `SshSyncMergeTest.known host deterministic uuid...`（哈希相等保持 `local`）；`SshSyncMergeTest.known host fingerprint conflict uses red frame and keep local converges peer`（保留本机指纹写裁决版本、trust_source 保持本机，对端快进收敛并置 `sync`/待确认）；新入/快进置 `sync` 在 Fire TV phase2 实测（known_host 导入后 `trustSource="sync"`）及合并测试覆盖 | `SshSyncMergeTest`、`logs/device-phase2-import.txt` | 通过 |
| pref/subscription 物化（SSH 外订阅变更导出成版、未物化改动不被快进吞、改回无版本、清除写墓碑、T2 关不读不导出且入方跳过不改元数据、外部值写 Room 未提交杀进程重导幂等、导出中值变弃包重建、非规范 value_json/base64 拒绝） | `SshSyncServiceTest.subscription materialization respects local T2 switch and does not propagate switch`、`pref materialization versions per key and applies tombstones`；`SshSyncMergeTest.T2 off retains metadata without tombstone and re enable materializes changes`、`subscription clear materializes tombstone and peer clears`、`external pref written before room commit reimports idempotently`、`export abandons and rebuilds when pref changes after snapshot`、`rev consumed even when file write fails and adoption rolls back on commit fault`；`SshSyncPayloadTest` 非规范值/非规范 base64 拒绝（`valid records...`/`per record validation...`） | `SshSyncServiceTest`、`SshSyncMergeTest`、`SshSyncPayloadTest` | 通过 |

### [F-4] 恢复密钥槽、查看门禁、改口令重包、重入、锁定 pending、旧 rev、rev 消耗、本地盐、采纳事务

| 验收点 | 实测 | 证据 | 结论 |
|---|---|---|---|
| 恢复密钥槽恢复、查看门禁（生物识别 + 设备凭据兜底）、改口令重包 | `SshSyncKeyManagerTest` 12 例：`setup creates both slots salts and recovery key and commits unlocked`、`unlock passphrase and recovery key wrong values fail`、`change passphrase re wraps only pass slot and keeps recovery slot and vmk`、`change passphrase when locked requires current passphrase`、`regenerate recovery key invalidates old and updates local wrapped copy`、`view recovery key returns null when local copy missing and regenerate restores`、`auto lock after idle and mark sync operation resets timer`、`new manager process start is locked and refresh reports state`。Fire TV：配置后恢复密钥弹窗显示恢复密钥与重新生成/已保存按钮，窗口 `FLAG_SECURE`（`dumpsys` SECURE、`screencap` 0 字节）；查看恢复密钥/导出/改口令均先门禁，Fire TV 无生物识别/设备凭据时立即失败关闭 toast 且不进入页面；锁定页与口令解锁弹窗、错误口令提示实测 | `SshSyncKeyManagerTest`、`logs/recovery-dialog-secure.txt`、`logs/recovery-dialog-controls.txt`、`logs/sync-setup-dialog-secure.txt`、`screenshots/sync-view-recovery-gate-fail-closed.png`、`screenshots/sync-export-gate-fail-closed.png`、`screenshots/sync-locked.png`、`logs/sync-unlock-wrong-passphrase-ui.xml`、`screenshots/sync-unlocked-after-passphrase.png` | 通过（Fire TV 门禁失败关闭实测；成功路径单测覆盖，偏差见 §5） |
| 其他设备输新口令重入（换 VMK 与仅改口令两路、未更新口令槽前不上传） | `SshSyncMergeTest.vmk changed requires new passphrase and adopts both slots on reentry`（换 VMK 后旧口令打不开、需新口令，采纳两槽与参数并合并本地记录）；`SshSyncMergeTest.passphrase only change blocks old device until new passphrase adopts slot and params`（仅改口令时旧设备仍能用本地 VMK 读新包，但检测到口令槽不一致返回 `PASS_SLOT_CHANGED`，本地 `pending_upload` 保留不被清、导出被阻止，输入新口令采纳槽位/参数后可继续）；`SshSyncMergeTest.forced old package after passphrase change does not roll back local new slot`；`SyncScreenTest.locked content shows locked status pending and reentry banner` | `SshSyncMergeTest`、`SyncScreenTest` | 通过 |
| VMK 锁定 pending 不上传解锁续传 | `SshSyncServiceTest.locked sync rejects export without consuming rev and keeps pending until unlock`：锁定后 `prepareFileExport` 返回 `locked`，`rev` 不消耗、`pending_upload=1` 保留；用口令解锁后导出成功（rev=1、`max_seen_rev=1`），文件通道不清 `pending_upload`（按规格由 G 段 WebDAV 发布确认清除）；`SyncScreenTest.locked content shows locked status pending and reentry banner` 验证锁定页显示待解锁/待上传/重入横幅；Fire TV 锁定页与 Hub「Sync locked」实测 | `SshSyncServiceTest`、`SyncScreenTest`、`screenshots/sync-locked.png`、`screenshots/hub-sync-locked.png` | 通过（文件通道；WebDAV 续传属 G-5） |
| 旧 rev 拒绝与强行导入路径（强行导入旧包只合并记录、不采纳旧包槽位/盐/kdf_params、报告列明；改口令后导入旧包本地新口令槽不回滚） | `SshSyncServiceTest.tombstone propagates and old package cannot resurrect`（旧包无 force 返回 `NeedsOldRevConfirm`，force 导入 `oldPackageSlotsNotAdopted=true` 且不复活已删记录）；`SshSyncMergeTest.forced old package after passphrase change does not roll back local new slot`；`revocation rotates...` 中第二设备强行导入旧包槽位不变、导入新包需新口令 | `SshSyncServiceTest`、`SshSyncMergeTest` | 通过 |
| rev 消耗持久化（文件通道：分配后杀进程/写文件失败两路，下次导出 rev 跳号不复用、max_seen_rev 未误推进；object 已写 head 未更新属 WebDAV 移 G 段） | `SshSyncMergeTest.rev is consumed before bytes are written and survives service restart`（分配后新服务实例导出 rev 跳号不复用）；`rev consumed even when file write fails and adoption rolls back on commit fault`（写文件失败 rev 仍消耗、`max_seen_rev` 不误推进；合并提交故障槽位/盐/参数/恢复密钥副本全回滚）；Fire TV phase2 导入 rev=1 后本地 rev 仍 0、再导出 rev=2 | `SshSyncMergeTest`、`logs/device-phase2-import.txt` | 通过（文件通道；object 已写 head 未更新一路按任务书移 G-5 回验） |
| 本地槽位盐落库（清数据后仅凭口令/恢复密钥解包、导出信封头两盐与本地一致） | Fire TV phase1 锁定后用恢复密钥解锁成功（`unlockWithRecoveryKey`）并再次查看恢复密钥；phase2 清数据重装后仅凭口令解包；导入后本地 `kdf_salt`/`recovery_salt`/两槽/`kdf_params` 与信封头逐字节一致，随后导出 rev=2 头部两盐/两槽/参数与本地一致 | `logs/device-phase1-export.txt`、`logs/device-phase2-import.txt`、`SshSyncMergeTest.new device restores...` | 通过（Fire TV 实测） |
| 采纳事务（恢复槽变更后 `wrapped_recovery_key` 置 null、查看只许重新生成且报告列明；`kdf_params` 随信封头更新、后续导出头参数与槽一致可解；VMK 变更 biometric 重包或置 null；合并失败/杀进程槽/盐/参数/恢复密钥副本全回滚、冲突取消本地槽不动） | `SshSyncMergeTest.recovery slot change adopts new slot clears local recovery copy and reports invalidation`（恢复槽变化采纳后本地恢复密钥副本置 null、报告 `recoveryKeyInvalidated`，查看仅允许重新生成）；`SshSyncKeyManagerTest.adopt state updates slots salts kdf params and recovery invalidation`、`biometric slot setup unlock and rotation rewrap or clear`；`rev consumed even when file write fails and adoption rolls back on commit fault`；`SshSyncServiceTest.fork conflict requires decision and both devices converge`（取消导入本地值/槽位不变）；Fire TV phase2 采纳后导出头参数/槽与本地一致 | `SshSyncMergeTest`、`SshSyncKeyManagerTest`、`SshSyncServiceTest`、`logs/device-phase2-import.txt` | 通过 |
| WebDAV 依赖项（inflight 对账、rev 跨通道、T2 关→开强制重拉、旧 head 不采纳槽位） | 按任务书 §回验清单移 G-5 回验；F 段只实现并验证文件通道与信封/合并本体，相关 inflight 列与跨通道 rev 分配逻辑已就位 | 任务书 F-4 / §回验清单 | 不在 F 段验收，移 G-5 |

### [F-5] 吊销攻击者视角、吊销清单缺项明示、订阅凭据恢复后第二设备可用

| 验收点 | 实测 | 证据 | 结论 |
|---|---|---|---|
| 吊销攻击者视角（旧设备持旧口令 + 旧恢复密钥 + 旧 WebDAV 凭据解不开吊销后新信封） | `SshSyncServiceTest.revocation rotates vmk passphrase and recovery key so old credentials fail`：吊销后 VMK 变化；旧口令无法打开新信封口令槽；旧恢复密钥无法打开新信封恢复槽；新口令与新恢复密钥解出同一 VMK；第二设备持有旧包/旧 VMK 时强行导入旧包只合并记录、不采纳槽位，导入新包旧口令被拒、输入新口令重入成功。旧 WebDAV 凭据维度按 F 段边界属 G 段 WebDAV 配置（F 未实现 WebDAV 凭据存储/访问，无法在 F 实测）；吊销文案明确旧备份包仍可被旧口令解开需自行销毁 | `SshSyncServiceTest`、`SshSyncMergeTest`、`SyncScreenTest.revoke dialog enforces checklist and passphrase` | 通过（信封/口令/恢复密钥维度；WebDAV 凭据维度随 G 段实现后回验） |
| 吊销清单缺项时 UI 明示未完成 | `SshSyncMergeTest.revocation checklist incomplete refuses and revoked device marker is sticky`（缺项拒绝完成、已吊销设备标记不被旧包复活）；`SyncScreenTest.revoke dialog enforces checklist and passphrase`（已配 WebDAV 时需逐项勾选确认、缺项不允许确认，文案诚实）；Fire TV 上吊销入口先过门禁失败关闭 | `SshSyncMergeTest`、`SyncScreenTest` | 通过（单测 + Fire TV 门禁失败关闭；Fire TV 无设备凭据无法进入吊销对话框，偏差见 §5） |
| 订阅凭据恢复后第二设备可用（fixture 订阅刷新成功） | `SubscriptionCredentialContractTest.write restores subscriptions refreshes second device and read round trips`：第二设备 `RealSubscriptionCredentialContract.write(blob)` 创建订阅分组并触发注入的 `SubscriptionRefresher` 回调成功（latch 3s 内触发、刷新参数为新建分组 id 与订阅 URL），`read()` 返回规范不透明 blob；重复写入不重复建组；`write(null)` 清除订阅 URL 但保留分组/节点；非法 blob 拒绝且不动已有数据 | `SubscriptionCredentialContractTest`（app 模块 3 例） | 通过（fixture 刷新回调模拟成功，未访问真实外部订阅源；见 §5） |

## 2. 问题与修复

1. **Fire TV 强杀后界面短暂显示「未设置」的排查**：force-stop 重启后 Hub 最初显示 `Not set`、同步页显示 `Sync not set up`，一度疑似丢数据。先用临时仪器诊断读取真实 SQLCipher 库确认数据完整（`configured=true rev=0 maxSeen=0 recovery=true tables=12`，Keystore 口令文件存在、`isDowngrade=false`），再用临时日志定位为 Fire TV 冷启动 SQLCipher/Room 首次 Flow 发射约 19 秒（`flow lock UNCONFIGURED` → `flow devices 1` → `flow state true`），状态到达后 Hub 正常显示 `Sync locked`。非数据丢失，未改生产代码；作为 Fire TV 冷启动性能观察记录在 §5。
2. **Fire TV 无 `testInstrumentationRunner` 配置导致仪器测试无法发现 JUnit4 用例**：临时在 `app/build.gradle.kts` `defaultConfig` 加入 `androidx.test.runner.AndroidJUnitRunner` 并在 debug buildType 加 `applicationIdSuffix = ".spike"` 以运行设备端往返验证；验后已还原（提交 `git diff` 无这两处）。
3. **设备端往返测试断言口径修正（临时测试，不入仓）**：phase2 首次运行发现断言写错——导入时 6 条内置命令因同 uuid/同哈希跳过，新增应为 12 条（1 分组 + 1 主机 + 1 自定义命令 + 1 密钥 + 1 known_host + 7 偏好），且导入不推进本地 `rev`（仅推进 `max_seen_rev`），本地 `rev` 保持 0、下次导出分配 2；修正断言后 Fire TV 两阶段全绿。
4. **本机基线 APK 首次构建缺失 `libjni_cb_term.so`**：`/root/starveil-s0` 旧 intermediates 中无 termlib native 产物，导致首次基线体积偏小约 3.56 MiB；重新执行 `:app:assembleRelease` 生成 `libjni_cb_term.so` 后再取基线（`lib/arm64-v8a/libjni_cb_term.so` 存在，file_size 3,560,648），避免体积增量被低估/误判。

## 3. 单元测试与校验

- 定向/模块单测：
  - `:feature:ssh:testDebugUnitTest` 全量 427 例，0 失败，27 skipped（既有 fixture 依赖跳过）；F 新增/相关：`SshEnvelopeTest` 7、`SshSyncPayloadTest` 8、`SshSyncKeyManagerTest` 12、`SshSyncServiceTest` 10、`SshSyncMergeTest` 32、`AncestorChainTest` 7、`SyncBadgeTest` 5、`SyncScreenTest` 10、`SshConnectionManagerSyncTest` 3，以及 `HostEditScreenTest` 12、`HostListScreenTest` 9、`KeyvaultScreenTest` 8、`TerminalChromeTest` 7 中的同步相关断言。
  - `:app:testDebugUnitTest` 68 例，0 失败；其中 `SubscriptionCredentialContractTest` 3 例、`SshHubFlagTest` 5 例（flag 关 Hub 隐藏/显示断言）。
  - 本地 paramiko fixture 上单独运行 F-3 两个新增活会话 E2E 测试（`SshConnectionManagerE2ETest` 中 `sync host delete...`、`sync tmux rename...`）2/2 通过（见 `logs/f3-live-session-e2e.txt`）；无 fixture 的常规运行中该类 20 例按既有 `assumeTrue` 跳过。
- Fire TV 仪器测试（临时 `FRoundTripInstrumentedTest`，不入仓）：
  - phase1：真实 SQLCipher + AndroidKeyStore 建同步、恢复密钥解锁、写 T1 记录与 7 偏好、导出信封并校验头/密文/载荷字段、写 `files/f_roundtrip.svs`（7,785 B）。
  - phase2：卸载重装（新 DB/新 Keystore 口令文件）后导入，验证无口令/错口令/篡改尾字节拒绝且槽位不采纳，正确口令导入完成并逐项断言记录/偏好/槽位/盐/参数，再导出 rev=2 且槽位盐参数不变。
- Fire TV 手工 UI 验证：Hub 远程工具分组顺序与同步行副标题（未设置/上次同步时间·rev/锁定）；同步页未配置态（备份包/默认同步/逐项可选/脚注/已注册设备）、配置后解锁态（导出/导入/查看恢复密钥/改口令/重入口令/锁定）、锁定态（待解锁/解锁按钮）、设置口令弹窗校验（长度/强度提示/两次不一致/整窗 SECURE）、恢复密钥弹窗（整窗 SECURE、重新生成/已保存）、订阅 T2 开关门禁失败关闭、导出与查看恢复密钥门禁失败关闭、锁定后口令解锁与错误口令提示、强杀重启后锁定态持久化。截图与日志见 `screenshots/`、`logs/`。
- 校验任务：`checkTranslations` 12 modules / 1,984 strings 全部有译文；`uiTokenCheck` 14 文件现有 dp 债均在基线内、无字面颜色；`motionTokenCheck` 102 文件全部使用 Motion；`scripts/leak-scan.sh` clean。
- 构建：`:app:assembleDebug`（spike 验证包）、`:app:assembleDebugAndroidTest`、`:app:assembleRelease`（flag-off 与临时 flag-on 各一次）均 BUILD SUCCESSFUL。

## 4. 体积增量与 16KB 对齐（S0 门 3 口径）

- 口径：基线 worktree `/root/starveil-s0`（`39f40822`）与 `/root/starveil-f` 在同一主机/JDK/SDK 执行 `./gradlew :app:assembleRelease --no-daemon`（unsigned；R8 需 `-Xmx3072m`）；压缩后增量 = APK 字节差，未压缩增量 = APK 内全部条目 `file_size` 总和差。基线与 F 提交态均为 `SSH_FEATURE_ENABLED = false`；另做一次临时 flag=true 构建防摇掉低估（已还原 false）。

### 4.1 提交态（flag=false）

| ABI | 基线 APK 字节 | F APK 字节 | 压缩增量 | 基线未压缩总和 | F 未压缩总和 | 未压缩增量 |
|---|---:|---:|---:|---:|---:|---:|
| arm64-v8a | 38,587,716 | 38,685,980 | +98,264 B（+0.094 MiB） | 94,100,156 | 94,198,492 | +98,336 B（+0.094 MiB） |
| armeabi-v7a | 38,553,994 | 38,652,370 | +98,376 B（+0.094 MiB） | 87,515,816 | 87,614,156 | +98,340 B（+0.094 MiB） |
| x86_64 | 40,116,649 | 40,215,069 | +98,420 B（+0.094 MiB） | 97,686,724 | 97,785,068 | +98,344 B（+0.094 MiB） |

### 4.2 防摇掉低估（flag=true 临时构建，已还原 false）

| ABI | 基线 APK 字节 | F flag-on APK 字节 | 压缩增量 | 未压缩增量 |
|---|---:|---:|---:|---:|
| arm64-v8a | 38,587,716 | 39,839,256 | +1,251,540 B（+1.194 MiB） | +1,251,613 B（+1.194 MiB） |
| armeabi-v7a | 38,553,994 | 39,805,646 | +1,251,652 B（+1.194 MiB） | +1,251,617 B（+1.194 MiB） |
| x86_64 | 40,116,649 | 41,368,345 | +1,251,696 B（+1.194 MiB） | +1,251,621 B（+1.194 MiB） |

- 判定：两种口径下三 ABI 压缩/未压缩增量均 **≤ 4 MiB 达标**（flag-on 1.194 MiB，远低于上限）。
- 组件预算：F 段未新增依赖（`feature/ssh` 既有 BouncyCastle 1.86 提供 Argon2id/ChaCha20-Poly1305；无 libsodium 依赖；`gradle/libs.versions.toml` 与各模块 `build.gradle.kts` 相对基线无改动），无需新增 About 署名/许可证文件。`.so` 均为 DEFLATED；`libjni_cb_term.so` 因重新编译 file_size 差 24 B（3,560,648 vs 3,560,672），`third_party/` 相对基线无改动。
- 16KB 对齐：`zipalign -c -P 16 -v 4` 对基线 3 个、F flag-off 3 个、F flag-on 3 个共 9 个 APK 全部 `Verification successful`。
- APK md5：基线 arm64 `35d791a7f1b94ae16d0f0a1201cb03e1` / armv7 `3c669756b6a666dfb3d12c0f961f2bc2` / x86_64 `979e4823681f4bb6c934f8e69b1a53b5`；flag-off arm64 `9a0ae9bfcb2f372a0e605e2bc915ab95` / armv7 `a585f04ec84e59b6344e42287664f69e` / x86_64 `6e4c6559c4664114064ef6b0867a4707`；flag-on arm64 `57be26da892b78b23e43a30be1bee950` / armv7 `bbb7578efcee379bf06fe24bc3b7b951` / x86_64 `5dbcfdcdc4653e9456e5d537d6811f29`。

## 5. 清理与偏差声明

- 提交前已还原：`SSH_FEATURE_ENABLED = false`、`app/build.gradle.kts` 无 `applicationIdSuffix = ".spike"` 与临时 `testInstrumentationRunner`（`git diff` 无这两文件）；临时 `app/src/androidTest/`（`FDebugInstrumentedTest`、`FRoundTripInstrumentedTest`）已删除；临时 `SshViewModels` 调试日志已移除；`docs/` 下测试生成的截图改动已还原。
- Fire TV 清理：卸载 `com.justnpcx.starveil.spike` 与 `com.justnpcx.starveil.spike.test` 及数据；删除 `/sdcard/window_dump.xml`；正式版 `com.justnpcx.starveil` 保留未动。
- 偏差声明：
  1. **Fire TV 无生物识别硬件与设备凭据 UI**：无法在 Fire TV 上执行门禁「成功」路径（查看恢复密钥/导出/导入/订阅开关/吊销等），已实测门禁立即失败关闭（toast + 保持原状态）与 `FLAG_SECURE`（设置口令/恢复密钥弹窗整窗 SECURE、`screencap` 0 字节）；成功路径与对话框校验由 `SshSyncKeyManagerTest`、`SyncScreenTest`、`SshConnectionManagerAuthGateTest` 等单测覆盖，未冒充真机成功路径。
  2. **Fire TV 无 DocumentsUI**：SAF 导出保存与导入文件选择无法在 Fire TV 打开；Fire TV 实测页面与门禁，信封导出/导入往返由设备端仪器测试直接经服务读写应用私有文件完成（非 SAF 文件选择），SAF 代码路径由实现与单测覆盖，未做真机 SAF 选择器验证。
  3. **Fire TV 冷启动 Flow 延迟**：强杀重启后 Room Flow 约 19 秒才发射，期间 Hub/同步页短暂显示未设置，随后恢复锁定态；已确认数据库与 Keystore 数据完整（临时诊断实测），非数据丢失。此延迟为 Fire TV 设备性能观察，未在本段改 UI 加载态。
  4. **WebDAV 依赖项移 G 段**：inflight 对账、rev 跨通道、T2 关→开强制重拉、旧 head 不采纳槽位、WebDAV 旧凭据吊销验证按任务书 §回验清单移 G-5；F 段只验文件通道与信封/合并本体。
  5. **活会话 E2E 在本地 paramiko fixture 运行**：Fire TV 手工验证聚焦 Hub/同步页 UI 与设备端加密往返；合并活会话的 2 个 E2E 用例在本地 `127.0.0.1:2222` fixture 上通过（非 Fire TV），其余会话通知逻辑由 Robolectric 单测覆盖。
  6. **订阅刷新 fixture**：`SubscriptionCredentialContractTest` 使用注入的 `SubscriptionRefresher` 回调模拟刷新成功并断言被调用与建组，未访问真实外部订阅源；真实订阅刷新集成属既有 app 订阅模块，不在 F 段改网络路径。
  7. **截图语言**：真机截图英文（设备 en 区域）；zh / zh-Hant 文案由 `checkTranslations` 全量校验通过。
  8. **既有遗留**：`SshConnectionManagerE2ETest` 20 例在无本地 fixture 时按既有 `assumeTrue` 跳过（其中 2 个 F 段新增同步用例已在本机 fixture 上单独跑通）；OpenSSH 10.0p2 `shell-open-failed` 等 C-5 遗留未在本段修复；A 段 `SshDatabaseInstrumentedTest` 未在 Fire TV 运行（不在本段验收范围）；Phase 2（I–M）未启动。

## 6. 结果

- F-1～F-5 验收项均按上述表格逐条验证：Fire TV 实测设备端 SQLCipher + AndroidKeyStore 跨清数据往返、独立 Python 解包脚本 T2 默认关检查、Fire TV 同步页/Hub UI 与门禁失败关闭、`FLAG_SECURE`、锁定/解锁/持久化；JVM/Robolectric 单测覆盖七类拒绝、槽位 AD、10001 次无轮换、前向兼容、分级、合并全分支、秘密应用、墓碑五分支、祖先链、确定性 uuid、trust_source、物化、恢复密钥/改口令/重入/旧 rev/rev 消耗/采纳事务/吊销；本地 fixture 通过 2 个合并活会话 E2E。平台不具备的能力与移 G 段项目已按 §5 偏差声明如实列出，未谎报。
- 本段发现并修复 1 个真实构建基线问题（基线 worktree 缺失 termlib native 产物导致体积低估，重建后取得正确基线）；未发现生产代码缺陷（设备端失败均为临时测试断言口径问题，已修正后通过）。
- CI 结果与 PR 号：PR #196（首行 `基线 SHA: 39f4082242aa51349fb942d6f79305d66484f144`）；合并/发版/清分支按用户偏好另行确认。

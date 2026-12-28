# G 段证据：WebDAV 同步、自动同步与旧 head 暂停/人工处理（flag 关合并）

- 基线 SHA：`c7f2f3af05ebafc853f7dd02f1ed3d311f0ec07a`（F 段 PR #196 合并后的 `origin/main`）
- 分支：`feat/ssh-g`
- PR：`https://github.com/justnpcx/starveil/pull/197`（首行 `基线 SHA: c7f2f3af05ebafc853f7dd02f1ed3d311f0ec07a`；CI run `52313727360` build 10m19s 全绿）
- 版本：versionName 1.0.15（沿用基线）
- 日期：2026-12-28（UTC）
- flag 状态：提交时 `SSH_FEATURE_ENABLED = false`（`app/src/main/java/com/justnpcx/starveil/SshFeatureFlag.kt:10`）；Fire TV 验证使用临时把 flag 置 `true`、debug 加 `applicationIdSuffix = ".spike"` 的验证包（验后已还原并卸载测试包）
- 工作树：`/root/starveil-g`
- 证据目录：`docs/evidence/ssh/G/`（5 张 Fire TV 截图、5 份 UI XML 日志）

## 0. 验证环境与工具

- 设备：Fire TV Stick 4K Max（2 代），型号 `AFTKRT`，Android 11 / API 30（按用户要求所有验证优先使用 Fire TV）。
- 显示：1920×1080 / 320dpi，设备 en 区域；正式版 `com.justnpcx.starveil` 保留未动，验证包 `com.justnpcx.starveil.spike` 验后已卸载（`pm list packages | grep justnpcx` 仅剩正式版）。
- 平台限制（Fire TV 实测）：无生物识别硬件、无 `CONFIRM_DEVICE_CREDENTIAL` 可解析 Activity；Fire TV 软键盘（`com.amazon.tv.ime/.FireTVIME`）可见时遥控方向键由输入法消费，需按 BACK 收起键盘后再用方向键在字段间移动；WebDAV 配置弹窗为 `FLAG_SECURE`（`screencap` 无图像，界面证据用 `uiautomator dump`）。
- 设备端真实链路：Fire TV 上的 spike 包使用真实 SQLCipher（`starveil-ssh.db`）与 AndroidKeyStore（`KeystoreSecretCipher`）；保存的 WebDAV 配置（URL/用户名/口令）在应用重装并重启后仍在，口令行显示 `Saved (Keystore encrypted)`（`logs/webdav-config-saved-ui.xml`、`screenshots/webdav-configured-lower.png`）。
- JVM/Robolectric 单测：G 段新增 6 个测试类共 50 例（`WebdavProtocolTest` 6、`WebdavSyncServiceTest` 15、`WebdavPausedRetentionTest` 9、`WebdavAutoSyncTest` 5、`WebdavTransportTest` 10、`WebdavSectionTest` 5）；与 F 段同步回归（`SshSyncServiceTest`、`SshSyncMergeTest`、`SyncBadgeTest`、`SyncScreenTest`）合并运行共 109 例全部通过；另与 `HostEditScreenTest` 合并复跑通过。
- 本地 TLS / SOCKS5 fixture（`WebdavTransportTest`）：`LocalHttpsServer`（`SSLServerSocket` 自签 PKCS12，SAN `dns:localhost,ip:127.0.0.1`，支持 chunked 响应）、`LocalSocks5Server`（RFC 1928/1929 用户名口令 `ssh-split`，CONNECT 目标记录）。测试在 `@BeforeClass` 临时移除 Robolectric 安装的 Conscrypt provider、`@AfterClass` 还原，并使用 `SSLContext.getInstance("TLS","SunJSSE")` 避免跨测试 provider 干扰；生产默认信任链未改。
- 校验任务：`checkTranslations` 12 modules / 2,069 strings 全部有译文；`uiTokenCheck` 14 文件现有 dp 债均在基线内、无字面颜色；`motionTokenCheck` 107 文件全部使用 Motion；`scripts/leak-scan.sh` clean。
- 构建：`:app:assembleDebug`（spike 验证包）、`:app:assembleRelease`（基线 `/root/starveil-s0` 与 G 段 flag-off、临时 flag-on 各一次）均 BUILD SUCCESSFUL。未新增任何依赖（`feature/ssh/build.gradle.kts`、`gradle/libs.versions.toml` 无变更，无需新增 About 归属与许可文本）。

## 1. 验收逐条对账

### [G-1] 完整流程：配置/测试/上传/第二设备拉取合并/自动同步防抖与杀进程续传/服务器文件密文/head 无明文元数据

| 验收点 | 实测 | 证据 | 结论 |
|---|---|---|---|
| 配置（服务器 URL/用户名/口令，口令 Keystore 包裹且与同步口令分离）、测试连接、同步 | Fire TV 实测：配置弹窗录入 `https://dav.example.com/dav` / `alice` / 口令保存成功，Sync 页三行显示 URL、`alice`、`Saved (Keystore encrypted)`；重装并重启后仍在（真实 SQLCipher + Keystore）；`http://` URL 保存被拒并显示明确错误 `HTTP is rejected; use https`；Test connection 直连（KS off、代理未运行）返回 toast `Connection failed: Unreachable`；同步口令未设置时 Sync now 返回 `Set a sync passphrase first`（见 §2 修复）。单测：`G1 full flow uploads ciphertext and second device pulls merge`（配置→`testConnection` 成功→上传 rev1→第二设备导入包后 WebDAV 拉取→A 增记录上传 rev2→B 增记录拉取合并上传 rev3→A 拉取收敛）、`G3 http rejected and config password wrapped`（http 被拒、DB 中口令为 Keystore 密文非明文） | `screenshots/webdav-test-connection-unreachable-toast.png`、`screenshots/webdav-sync-now-need-setup-toast.png`、`screenshots/webdav-configured-lower.png`、`logs/webdav-config-saved-ui.xml`、`logs/webdav-config-http-rejected-ui.xml`、`logs/webdav-configured-lower-ui.xml`、`WebdavSyncServiceTest`、`WebdavSectionTest` | 通过（Fire TV 配置/校验/错误提示实测；跨设备同步链路单测 + Fire TV 同设备真实加密存储） |
| 第二设备拉取合并 | 同 G-1 全流程测试：B 导入加密包后 WebDAV 同步，A/B 双向新增记录合并后两边主机集合均为 `boxA,boxB,boxC`，`webdav_head_rev`/`last_head_hash` 与服务器 head 一致、`pending_upload=0` | `WebdavSyncServiceTest.G1 full flow...`、`WebdavPausedRetentionTest` | 通过（JVM 假传输 + 真实信封/合并引擎；见偏差声明） |
| 自动同步默认关、开启后前台 + 数据变更 30s 防抖上传、App 被杀待上传标记下次前台续传（不用 WorkManager，Phase 1 明确） | `WebdavAutoSyncTest` 5 例：默认关不上传，开启时前台立即同步；前台返回立即同步，后续变更按防抖合并为一次上传（测试用 400ms 防抖；生产 30s）；后台留下的 `pending_upload=1` 下次前台立即上传并清除；锁定态不自动同步；暂停态只重读 head 不上传。Fire TV：Auto sync 行显示 `Off; manual sync only`；同步页脚注明旧对象仍可被旧口令解开、吊销后需手工清理、保留最近 5 个版本对象 | `WebdavAutoSyncTest`、`screenshots/webdav-configured-lower.png`、`logs/webdav-configured-lower-ui.xml` | 通过 |
| 服务器文件仅密文、无明文主机名等 | `G1 full flow` 断言：服务器 `head.json` 文本不含 `boxA`/`10.1.2.3`/`alice`；对象字节（ISO-8859-1 检查）同样不含；对象哈希 = 文件字节 SHA-256；head 字段集严格 canonical（见 G-2） | `WebdavSyncServiceTest.G1 full flow...`、`WebdavProtocolTest` | 通过 |
| head 无明文元数据、字段集固定 | `WebdavProtocolTest.head canonical json exact field set and validation`：`head.json` 仅 7 字段（`device_id`/`object_hash`/`object_name`/`parent_hash`/`rev`/`schema_ver`/`updated_at`），键排序、无空白、UTF-8；`sha256 hex is lowercase over envelope bytes` 断言小写 64 位 hex | `WebdavProtocolTest` | 通过 |

### [G-2] 并发/失败/head 协议/ETag 与无 ETag 回退/重试上限

| 验收点 | 实测 | 证据 | 结论 |
|---|---|---|---|
| 两设备并发同改合并后新 rev 上传不丢 | `G2 ETag supported conflict merges then retries with new rev` 与 `G2 unsupported If-Match write overwritten merges and retransmits no loss`：冲突合并后以新分配 rev 重传，双方记录均保留 | `WebdavSyncServiceTest` | 通过 |
| object 已写 head 失败重试 rev 跳号不复用 | `G2 object written head failure retry skips consumed rev`：head PUT 失败后仅 1 个 rev2 对象，重试分配 rev3（不复用 rev2），成功后 head 指向 rev3 | `WebdavSyncServiceTest` | 通过 |
| head 更新成功但进程被杀（本地未确认）重启对账确认，不重传不自合并 | `G2 head success then process kill reconciles without reupload or self merge`：服务器 head 已是 inflight 哈希时下次同步直接确认并清 inflight，不产生新对象/PUT、不把自身对象当远端合并 | `WebdavSyncServiceTest` | 通过 |
| 冲突后重读旧 head/分叉停止重试不自动合并 | `G2 reread old fork head stops retry and pauses without auto merge`；`G2 retry limit stops after three retries`（最多 3 次，不无限循环） | `WebdavSyncServiceTest` | 通过 |
| head 协议校验五类失败进入暂停不合并 | `G2 head protocol validation failures pause without merge`：`schema_ver≠1`、`object_name` 不符合 rev/hash 模式、下载字节哈希≠`object_hash`、head 与信封 rev/device 不一致、`parent_hash==object_hash` 五类均 `paused_reason=head_mismatch`、不合并、暂停快照为出错 head；`parent_hash` 仅审计链不做身份认证 | `WebdavSyncServiceTest`、`WebdavProtocolTest.head canonical json exact field set and validation` | 通过 |
| 未读 head 不得分配 rev | `G2 unread head does not allocate rev`：head 读取失败/未读时不分配 rev、不上传对象 | `WebdavSyncServiceTest` | 通过 |
| 写顺序 object→head、对象不可变、同名不同哈希暂停、head 指向缺失对象暂停 | 引擎 `prepareWebdavPublish`/`registerInflight`/`completeWebdavPublish` 固定顺序；`G4 object missing makes forced pull unavailable and forced upload works` 断言缺失对象暂停、强制拉取不可用且不把旧 rev 当替代；`WebdavPausedRetentionTest` 覆盖保留清理不删 head/parent/inflight 引用对象 | `WebdavSyncServiceTest`、`WebdavPausedRetentionTest` | 通过 |
| ETag/If-Match 支持与不支持两路均测（含模拟不支持服务器） | `G2 ETag supported conflict merges then retries with new rev`（If-Match 412 → 合并 → 新 rev 重传）；`G2 unsupported If-Match write overwritten merges and retransmits no loss`（`FakeWebdavServer` `ifMatch=false` 模拟无 ETag：写后重读发现被覆盖 → 本轮不算发布成功、不清 pending、合并新 head 后新 rev 重传，无静默丢失）；`G2 reread old fork head...`（写后重读仍是旧/分叉 head → 停止重试转人工，不自动合并） | `WebdavSyncServiceTest`、`WebdavTestSupport.kt` | 通过 |
| 重试上限 3 次不无限循环 | `G2 retry limit stops after three retries` | `WebdavSyncServiceTest` | 通过 |

### [G-3] https 拒绝 http、证书/认证/不可达/跨域重定向五态、路由六格矩阵

| 验收点 | 实测 | 证据 | 结论 |
|---|---|---|---|
| 仅 https，http 直接拒绝并明确提示 | Fire TV 配置弹窗输入 `http://dav.example.com/dav` 保存 → 弹窗内显示 `HTTP is rejected; use https`；`WebdavProtocolTest.https url validation rejects http and normalizes base path`；`WebdavSyncServiceTest.G3 http rejected and config password wrapped` | `logs/webdav-config-http-rejected-ui.xml`、`WebdavProtocolTest`、`WebdavSyncServiceTest` | 通过（Fire TV 实测） |
| 证书错误拒绝（不 trust-all、自签 Phase 1 不支持） | `WebdavTransportTest.self signed certificate is rejected by default trust`：默认信任链的 `SocketWebdavTransport` 对本地自签 HTTPS 报 `CERTIFICATE` 且服务器收到 0 请求（测试仅向测试用 transport 注入 trustAll，生产未改） | `WebdavTransportTest` | 通过（本地 TLS fixture） |
| 认证失败明确 | `WebdavTransportTest.auth failures map to AUTH with status detail`（401/403 → `AUTH` + 状态码）；`WebdavSectionTest`/`SyncScreen` 错误文案映射；Fire TV Test connection 实测不可达 toast | `WebdavTransportTest`、`WebdavSectionTest`、`screenshots/webdav-test-connection-unreachable-toast.png` | 通过（认证失败为本地 fixture；不可达为 Fire TV 实测） |
| 不可达明确 | `WebdavTransportTest.closed port maps to UNREACHABLE`（detail `direct`）；Fire TV 直连 `https://dav.example.com/dav` toast `Connection failed: Unreachable` | `WebdavTransportTest`、`screenshots/webdav-test-connection-unreachable-toast.png` | 通过（Fire TV 实测） |
| 跨域重定向不带凭据、https→http 降级拒绝、同域重定向保留凭据、循环上限 | `WebdavTransportTest.cross host redirect is rejected before contacting the other host`（跨主机重定向在连另一主机前拒绝，另一服务器 0 连接/0 请求）；`https to http downgrade redirect is rejected`；`same host redirect is followed with credentials and query preserved`；`redirect loop stops after max redirects`；`WebdavProtocolTest.redirects follow same-host https only and reject cross-host and downgrade` | `WebdavTransportTest`、`WebdavProtocolTest` | 通过（本地 TLS fixture） |
| 同步路由并入 KS 矩阵六格（KS 三模式 × 代理运行/未运行：经代理 / 显式直连 / 显式阻断），不绕过 KS、不直连偷跑 | `WebdavProtocolTest.router implements six KS matrix cells`；`WebdavSyncServiceTest.G3 route matrix six cells and blocked explicit`（六格逐一断言路由结果与阻断原因 `ks_blocked_no_proxy`/`proxy_endpoint_unavailable`）；`WebdavTransportTest.blocked route is rejected without opening a socket`（阻断不开 socket，0 连接）；`WebdavTransportTest.via proxy dials target through socks5h with credentials`（经 SOCKS5h 认证 `ssh-split` 拨目标）；`WebdavSectionTest.blocked route shows explicit matrix message`；Fire TV 直连态 Sync 页显示 `This sync is direct` | `WebdavProtocolTest`、`WebdavSyncServiceTest`、`WebdavTransportTest`、`WebdavSectionTest`、`screenshots/webdav-configured-lower.png`、`logs/webdav-configured-lower-ui.xml` | 通过（Fire TV 直连格实测；其余格单测 + 本地 SOCKS5 fixture） |
| 主地址唯一、Google Drive 不支持、私有 Git 拒绝写入帮助 | 帮助页新增 WebDAV 说明节（3 语言）；`SshHelpScreen` 文案更新 | `SshHelpScreen.kt`、三语言 `strings.xml` | 通过 |

### [G-4] 吊销联动、保留 5 版本、清理全部旧版本、旧 head 不自动合并、暂停状态机、人工两路处理

| 验收点 | 实测 | 证据 | 结论 |
|---|---|---|---|
| 新对象旧口令解不开（吊销联动） | `G4 revocation makes new object undecryptable with old passphrase and vice versa`：吊销轮换 VMK/口令/恢复密钥后，旧口令解不开新对象、新口令可解；反向亦然 | `WebdavPausedRetentionTest` | 通过 |
| 保留最近 5 个版本对象清理（不删 head/parent/inflight 引用） | `G4 retention keeps five protected objects and clear all keeps only head`：超过 5 个版本删除更旧对象，head/parent/inflight 引用受保护；`G4` 清理全部旧版本后仅保留当前 head 对象（及在途）；Fire TV 同步页显示 `Clear all old versions` 与脚注「保留最近 5 个版本对象、旧对象仍可被旧口令解开、吊销后需手工清理」 | `WebdavPausedRetentionTest`、`screenshots/webdav-configured-lower.png`、`logs/webdav-configured-lower-ui.xml` | 通过（清理动作单测；Fire TV 显示文案实测） |
| 旧 head 不自动合并（rev < webdav_head_rev 回滚 / 同 rev 不同哈希分叉两路） | `G4 rollback and fork pause persist across restart without auto merge`：两路均暂停、不下载合并、不上传覆盖、`last_head_hash`/`webdav_head_rev` 不更新、`pending_upload` 保留；暂停三列落库，重建服务实例（模拟进程重启）后仍暂停并显示；`WebdavAutoSyncTest.paused auto sync only re-reads head and never uploads`（自动同步只重读 head，无 PUT/新对象）；`WebdavSectionTest.paused card shows explicit warning reason and both actions`；Hub 副标题与 Sync 页警告卡文案「服务器上的同步数据比本机旧或不一致，已暂停自动同步」3 语言已加 | `WebdavPausedRetentionTest`、`WebdavAutoSyncTest`、`WebdavSectionTest`、`SshViewModels.kt`、三语言 strings | 通过 |
| 文件通道抬高 max_seen 后 WebDAV head rev 介于 webdav_head_rev 与 max_seen_rev 之间仍正常合并不误暂停 | `G5 file export raises max seen then lower WebDAV head merges normally`：文件导出抬高 `max_seen_rev` 后，WebDAV 新 head rev 较低仍按「rev > webdav_head_rev」正常拉取合并，不误判回滚 | `WebdavSyncServiceTest` | 通过 |
| 人工处理 ① 强制拉取合并（门禁 + 明确警告 + 记录级合并 + 冲突 UI + max_seen 不回退 + 成功后 last_head_hash=该 head、清暂停、置 pending 待传新 rev、旧包不采纳槽位） | `G4 forced pull old head merges sets pending and keeps slots`：强制拉取合并成功、清暂停、`last_head_hash`=该 head、`pending_upload=1`、本地口令/恢复/生物识别槽、盐、`kdf_params` 全部不变；`WebdavSectionTest.paused card...` 两按钮与门禁；Fire TV 无设备凭据/生物识别，门禁失败关闭（沿用 F 段平台限制） | `WebdavPausedRetentionTest`、`WebdavSectionTest`、`SyncScreen.kt` | 通过（门禁成功路径单测；Fire TV 平台限制见偏差） |
| 人工处理 ② 本地胜出重新上传（新 rev 按 rev 法分配 > 旧 head，parent=旧 head hash，object→head，成功同事务更新三水位、旧 head 改动不删除） | `G4 local wins forced upload updates watermarks and keeps old objects`：新 rev 更新 `last_head_hash`/`max_seen_rev`/`webdav_head_rev`，旧对象保留在服务器；`WebdavSectionTest` 覆盖按钮与状态 | `WebdavPausedRetentionTest`、`WebdavSectionTest` | 通过 |
| 处理前重读 head 与暂停快照比对，不一致中止并按新 head 重分类（不分配 rev、不合并）；冲突取消/网络失败仍暂停且快照不变；强制拉取冲突取消后裁决提交继续上传；强制上传结果未知先对账再重试（不重复分配 rev 链）；head 指向缺失对象时强制拉取不可用（显式）、只留强制上传 | `G4 pre-handling head change aborts reclassifies without allocating rev`；`G4 forced pull conflict cancel keeps paused and resolve commits then uploads`；`G4 forced upload unknown result reconciles before retry`；`G4 object missing makes forced pull unavailable and forced upload works`；`WebdavSectionTest.object missing paused state hides forced pull and keeps forced upload` | `WebdavPausedRetentionTest`、`WebdavSectionTest` | 通过 |
| 强制拉取成功设 pending 后分类例外：head=last_head_hash 且 rev≤webdav_head_rev 且 pending=1 为「已接受旧 head 待上传」，只允许上传不重新暂停；哈希再变重新分类 | 引擎 `classifyAndAct` 例外分支；`G4 forced pull old head merges sets pending and keeps slots` 后再次同步以新 rev 上传成功，不误暂停 | `WebdavSyncServiceTest`、`WebdavPausedRetentionTest` | 通过 |

### [G-5] 回验清单：墓碑传播、F 段 WebDAV 依赖项（inflight 三路、本地变更不清 pending、跨通道 rev、T2 重拉、旧 head 槽位）

| 验收点 | 实测 | 证据 | 结论 |
|---|---|---|---|
| 删除墓碑传播语义（A-4 墓碑经 WebDAV 第二设备删除，全设备 ack 后墓碑仍保留） | `G5 tombstone propagates via WebDAV and stays after ack`：A 删除主机写墓碑并上传，B 同步后主机被删；ack 后墓碑仍保留不自动 GC，旧包无法复活 | `WebdavSyncServiceTest` | 通过（回验清单「删除墓碑传播语义」闭环） |
| inflight 对账三路（head 已更新进程杀 → 确认不重传；head 未更新 → 清 inflight 新 rev 重做；head 被他人改为其他值 → 重分类合并） | `G2 head success then process kill reconciles without reupload or self merge`；`G5 inflight head not updated clears inflight and redoes with new rev`；`G5 inflight head changed to another value reclassifies`（B 先传 rev2，A inflight rev3，B 停机期间再传 rev3，A 重启合并并上传 rev4，主机集合完整） | `WebdavSyncServiceTest` | 通过（F 段 WebDAV 依赖项闭环） |
| 上传中本地变更不清 pending（含快照后分配 rev 前变更） | `G5 local change during upload keeps pending`：上传期间本地新增记录保留 `pending_upload=1`，下一轮继续上传不丢 | `WebdavSyncServiceTest` | 通过 |
| rev 跨通道（文件导出抬高 max_seen 后 WebDAV 低 rev 仍正常合并；文件导入不推进 `webdav_head_rev`/`last_head_hash`/`ack_rev`/墓碑 rev；墓碑不自动 GC、ack 不触发清理） | `G5 file export raises max seen then lower WebDAV head merges normally`；`G5 tombstone propagates via WebDAV and stays after ack`；`SshSyncServiceTest`/`SshSyncMergeTest` F 段回归保持通过 | `WebdavSyncServiceTest`、F 同步回归 | 通过 |
| 订阅 T2 关→开强制重拉当前 head 合并一次（即使 rev/hash 已同步也补订阅记录；仍走合并法与冲突 UI） | `G5 T2 off to on forces re-pull current head to restore subscription record`：关闭期间他机订阅更新，本机重开后强制重拉补回订阅记录；`setSubscriptionSyncEnabled(true)` 触发 `syncNow(forcePullCurrentHead=true)` | `WebdavSyncServiceTest`、`WebdavSyncService.kt` | 通过 |
| 旧 head 强制拉取不采纳槽位（本地口令/恢复/生物识别槽、盐、`kdf_params` 不变，F 旧包法） | `G4 forced pull old head merges sets pending and keeps slots` 逐项断言槽位/盐/参数不变 | `WebdavPausedRetentionTest` | 通过 |

## 2. 问题与修复

1. **Fire TV 实测发现 Sync now 提示误导**：WebDAV 已配置但尚未设置同步口令时，`WebdavSyncService.syncInternal` 先判断 `wrapped_vmk_passphrase == null` 返回 `NotConfigured`，UI toast 显示「Configure WebDAV first」。修复：新增 `WebdavSyncOutcome.NeedsSetup`，先校验 WebDAV 配置存在再判断同步口令未设置；toast 文案改为「Set a sync passphrase first」（3 语言）。Fire TV 重新验证 toast 正确（`screenshots/webdav-sync-now-need-setup-toast.png`）。
2. **WebDAV 配置弹窗在 Fire TV 遥控上的字段焦点顺序**：初版 `SshField`（Compose `BasicTextField`）与密码 `AndroidView EditText`/「Show password」混排，遥控上下键焦点搜索乱序。修复：`SshField` 增加可选 `focusProperties` 与单行 DPAD 上/下 `onPreviewKeyEvent`（走 `focusManager.moveFocus`），`SshPasswordField` 支持字段与切换按钮的 `FocusRequester`/`focusProperties`，`WebdavConfigForm` 为 URL→用户名→密码→显示口令建立显式上下焦点链。Fire TV 实测收起键盘后从 Save 按上可依次到 Show password→Password→Username。说明：Fire TV 软键盘可见时方向键由输入法消费，需先按 BACK 收起键盘再移动字段，这是平台输入法行为，已记入偏差声明。
3. **Robolectric 下 `AlertDialog` + `BasicTextField` 永不空闲**：`WebdavSectionTest` 在 Robolectric 中把 `SshField` 放入 `AlertDialog` 时 Compose 测试 60s 无法 idle（隔离复现，非生产问题；Fire TV 真机渲染正常）。处理：把配置表单抽取为 `WebdavConfigForm` 与 `webdavSavePassword` 直接测试，弹窗接线与真机交互由 Fire TV 实测覆盖（偏差声明）。
4. **`WebdavTransportTest` 跨测试 TLS 失败**：与 Robolectric 类同跑时 Robolectric 安装的 Conscrypt provider 导致 SunJSSE `NamedGroup` 初始化异常。修复：测试 `@BeforeClass` 临时移除 Conscrypt、`@AfterClass` 还原，并显式使用 `SunJSSE` provider 与 `SunX509` KeyManagerFactory；生产默认信任链未改。

## 3. 单元测试与校验

- 定向单测（本地）：`WebdavProtocolTest` 6、`WebdavSyncServiceTest` 15、`WebdavPausedRetentionTest` 9、`WebdavAutoSyncTest` 5、`WebdavTransportTest` 10、`WebdavSectionTest` 5 = 50 例全过；与 `SshSyncServiceTest`、`SshSyncMergeTest`、`SyncBadgeTest`、`SyncScreenTest` 合并 109 例全过；与 `HostEditScreenTest` 合并复跑通过（`SshComponents` 焦点改动无回归）。
- 模块全量（`feature:ssh` 与 `app`）由 GitHub Actions CI `build` 任务执行（本地按内存红线不跑全仓 `testDebugUnitTest`）。
- Fire TV 手工 UI 验证：Sync 页 WebDAV 分组未配置态（URL/用户名/口令、Test connection、Sync now、Auto sync 默认关、状态未同步、路由 `This sync is direct`、Clear all old versions、旧对象脚注）；配置弹窗结构、`http://` 拒绝错误 `HTTP is rejected; use https`；保存 https 配置（URL/用户名/口令 `Saved (Keystore encrypted)`，重装重启后保留）；Test connection 不可达 toast `Connection failed: Unreachable`；Sync now 未设同步口令 toast `Set a sync passphrase first`；配置后下半屏（Auto sync off、Sync status、路由直连、Clear all old versions、脚注）。截图与日志见 `screenshots/`、`logs/`。
- 校验：`checkTranslations` 12 modules / 2,069 strings；`uiTokenCheck` 14 文件无新增 dp/字面色；`motionTokenCheck` 107 文件；`leak-scan` clean。

## 4. 体积增量与 16KB 对齐（S0 门 3 口径）

- 口径：基线 worktree `/root/starveil-s0`（`c7f2f3af`）与 `/root/starveil-g` 在同一主机/JDK/SDK 执行 `./gradlew :app:assembleRelease --no-daemon`（unsigned；R8 需 `-Xmx3072m`）；压缩后增量 = APK 字节差，未压缩增量 = APK 内全部条目 `file_size` 总和差。基线与 G 提交态均为 `SSH_FEATURE_ENABLED = false`；另做一次临时 flag=true 构建防摇掉低估（已还原 false）。上限 ≤4 MiB/ABI。

### 4.1 提交态（flag=false）

| ABI | 基线 APK 字节 | G APK 字节 | 压缩增量 | 基线未压缩总和 | G 未压缩总和 | 未压缩增量 |
|---|---:|---:|---:|---:|---:|---:|
| arm64-v8a | 38,686,072 | 38,959,056 | +272,984 B（+0.260 MiB） | 94,198,516 | 94,471,519 | +273,003 B（+0.260 MiB） |
| armeabi-v7a | 38,652,350 | 38,925,278 | +272,928 B（+0.260 MiB） | 87,614,176 | 87,887,183 | +273,007 B（+0.260 MiB） |
| x86_64 | 40,215,005 | 40,488,221 | +273,216 B（+0.261 MiB） | 97,785,084 | 98,058,095 | +273,011 B（+0.260 MiB） |

### 4.2 临时 flag=true（防摇掉低估，已还原）

| ABI | 基线 APK 字节 | G flag-on APK 字节 | 压缩增量 | 未压缩增量 |
|---|---:|---:|---:|---:|
| arm64-v8a | 38,686,072 | 40,006,408 | +1,320,336 B（+1.259 MiB） | +1,320,355 B（+1.259 MiB） |
| armeabi-v7a | 38,652,350 | 39,972,630 | +1,320,280 B（+1.259 MiB） | +1,320,359 B（+1.259 MiB） |
| x86_64 | 40,215,005 | 41,535,573 | +1,320,568 B（+1.259 MiB） | +1,320,363 B（+1.259 MiB） |

- 结论：flag-off 与 flag-on 均远低于 4 MiB/ABI；无新增依赖，体积增量来自 WebDAV 协议/传输/同步引擎/自动同步/UI 与文案。
- 16KB 对齐：基线 3 个 APK、G flag-off 3 个 APK、G flag-on 3 个 APK 全部 `zipalign -c -P 16 -v 4` 通过（每个 APK 1,627 条目 verified，exit 0）。

## 5. 偏差与未覆盖声明

1. **HTTP 传输实现**：未引入第三方 HTTP 客户端（零新依赖），在 `WebdavTransport.kt` 用阻塞 socket 实现最小 HTTP/1.1 客户端（Basic 认证、chunked/Content-Length、HEAD/GET/PUT/PROPFIND/DELETE/OPTIONS、301/302/303/307/308 同域重定向、跨域拒绝、https→http 降级拒绝、重定向上限 5），复用既有 `Socks5hDialer`/`DirectDialer` 与 `SshProxyContract.protectSocket`；TLS 使用默认信任链 + `endpointIdentificationAlgorithm="HTTPS"`，不信任自签（Phase 1 明确）。所有网络测试走真实本地 TLS/SOCKS5 socket，同步引擎用内存假传输。
2. **Fire TV 软键盘与焦点**：Fire TV 软键盘可见时遥控方向键由输入法消费；配置弹窗需按 BACK 收起键盘后用方向键移动字段。已加显式焦点链与单行 DPAD 预览处理，但「键盘可见时直接方向键跳字段」受平台输入法限制未实现。
3. **Fire TV 未实测项**：暂停警告卡/强制拉取/强制上传/清理全部旧版本按钮/认证失败/证书错误/跨域重定向/阻断路由等状态，由 Robolectric 与本地 TLS/SOCKS5 fixture 单测覆盖；Fire TV 上无设备凭据/生物识别，门禁按 F 段既定平台限制失败关闭；暂停状态需服务器 head 异常，未在 TV 上人工造数。Fire TV 实测覆盖：配置保存（真实 SQLCipher/Keystore）、http 拒绝、Test connection 不可达、Sync now 需先设口令、直连路由与 Sync 页完整布局/文案。
4. **自动同步调度**：按任务书 Phase 1 约束不使用 WorkManager，只在前台 + 数据变更 30s 防抖；App 被杀期间不运行，靠 `pending_upload` 下次前台立即补传；自动同步只在已解锁且已配置 WebDAV 时运行。
5. **旧 head 暂停快照持久化**：复用 F 段 `ssh_sync_state.paused_head_rev/paused_head_hash/paused_reason` 三列（F 段已建列，本段未改数据库版本/迁移）；暂停状态跨进程重启保留由单测重建服务实例验证。
6. **Fire TV 验证包**：临时 flag=true + debug `applicationIdSuffix=".spike"`，不覆盖正式版；验证完成后已还原源码并卸载 `com.justnpcx.starveil.spike`，正式版 `com.justnpcx.starveil` 保留。

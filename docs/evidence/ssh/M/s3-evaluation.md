# S3 兼容对象存储适配评估报告（M 段，只评估不实现）

- 日期：2026-12-29（UTC）
- 结论：**本段不实现 S3 后端**；现有 WebDAV 对象 + `head.json` 同步模型可映射到 S3 兼容存储（Amazon S3 API），但需要新增签名、预签名与冲突控制实现，并引入服务端凭据风险面。是否实现待另行触发裁定。
- 参考实现范围：`feature/ssh/.../sync/WebdavSyncService.kt`、`WebdavProtocol.kt`、`WebdavTransport.kt`、`pairing/SshPairingService.kt`（本段配对对象路径）。

## 1. 现有 WebDAV 模型要点（映射基线）

| 维度 | 现状（WebDAV） | 代码位置 |
|---|---|---|
| 连接配置 | `SshWebdavConfigEntity`：归一化 base URL、用户名、密码密文（`WebdavSecretCipher` 加密） | `sync/WebdavSyncService.kt`、`data/SshEntities.kt` |
| 对象寻址 | 相对路径（`starveil-sync/v1/...` 同步对象、`head.json`；本段新增 `starveil-pairing/v1/...` 配对对象），经 `WebdavUrls` 校验/归一化 | `sync/WebdavProtocol.kt`、`pairing/PairingModels.kt` |
| 认证 | HTTP Basic（由 `WebdavTransport` 在请求层注入 Authorization） | `sync/WebdavTransport.kt` |
| 读写语义 | `OPTIONS` 探测；`GET`/`HEAD` 读；`PUT` 写（部分场景带 `If-None-Match: *` 防覆盖）；`DELETE` 删；`MKCOL` 建目录 | `sync/WebdavTransport.kt`、`pairing/SshPairingService.kt` |
| 并发/冲突 | 读取 `ETag`/`head.rev`，以 `rev` 单调递增与 `schema_ver` 做版本门禁；对象级冲突以重读合并解决 | `WebdavSyncService`、`SshSyncService` |
| 路由 | `decideRoute()` 决定走代理（`SshProxyContract`）还是直连（`SshDialContract`），传输层只做 HTTPS 主机名校验 | `WebdavSyncService.decideRoute` |
| 配对对象 | `starveil-pairing/v1/{q,m}/...`，短生命周期（5 分钟）、一次性、完成后删除；QR 路径含随机 `objectId`，手动码路径对象名为 HKDF 派生 hex | `pairing/SshPairingService.kt`、`pairing/PairingCrypto.kt` |

关键点：**同步内容本身已在客户端加密**（`SshEnvelope` 的 passphrase/recovery 槽 + ChaCha20-Poly1305 信封），WebDAV 凭据只保护「对象容器」；配对对象同理（QR 路径依赖随机 objectId + 响应 proof / sealed box，手动码路径对 offer/response 做 HKDF+AEAD）。因此更换对象存储后端不改变端到端加密模型，只改变传输/认证与对象语义。

## 2. S3 映射设计

### 2.1 Endpoint 与区域

- 配置项建议：`endpoint`（如 `https://s3.us-east-1.amazonaws.com` 或自建 MinIO/R2 的兼容 endpoint）、`region`、`bucket`、`prefix`（默认 `starveil/`）、`accessKeyId`、`secretAccessKey`（可选 `sessionToken`）、`pathStyle` 开关（自建 MinIO 常用 path-style，AWS 默认 virtual-hosted-style）。
- 现有 `WebdavUrls.validate` 可复用为 endpoint URL 校验（必须 https、禁止 userinfo、禁止非标准 scheme）；S3 还需校验 bucket 名（3–63 字符、小写字母/数字/连字符/点）与 region 非空。
- 路由：继续复用 `decideRoute()` 的代理/直连判定，无需新增路由逻辑；S3 SDK 需支持自定义 `HostnameVerifier`/代理配置（若用 OkHttp 客户端则与现有代理拨号模型兼容）。

### 2.2 Bucket 与对象键

- 对象键 = `prefix + 相对路径`，与现有 WebDAV 相对路径一一对应：
  - `starveil-sync/v1/head.json` → `<prefix>starveil-sync/v1/head.json`
  - 同步信封对象、设备/主机/密钥等包对象同理
  - 配对对象 `starveil-pairing/v1/q/<id>/offer|response|sealed`、`starveil-pairing/v1/m/{offer,response,sealed}-<id>` 同理
- S3 没有真实目录，`MKCOL` 语义消失（不需要建目录）；`DELETE` 目录/前缀清理需改为逐对象删除或依赖生命周期规则。
- 对象键中的 `:`、空格等需 URL 编码（S3 SigV4 规范要求 URI-encode 每段，保留 `/`）；现有路径字符集（`[a-z0-9/_.-]`）已安全，但建议实现时统一走 SigV4 编码函数。

### 2.3 SigV4 签名

- 需要实现/引入 AWS Signature Version 4：`CanonicalRequest`（method、canonical URI、canonical query string、canonical headers 含 `host`/`x-amz-content-sha256`/`x-amz-date`、signed headers、payload hash）、`StringToSign`、`SigningKey = HMAC(HMAC(HMAC(HMAC("AWS4"+secret, date), region), service="s3"), "aws4_request")`、`Authorization: AWS4-HMAC-SHA256 Credential=.../..., SignedHeaders=..., Signature=...`。
- 载荷哈希：同步对象为小体积密文，建议直接计算 SHA-256（`x-amz-content-sha256` 为 hex）；大文件（若未来 SFTP/文件同步走同一后端）需改为 `UNSIGNED-PAYLOAD` 或分片上传（multipart），否则内存与重试成本高。
- 时钟偏差：SigV4 要求请求时间与服务器偏差在 15 分钟内；客户端需检测 `RequestTimeTooSkewed` 并提示校准系统时间（与现有诊断医生「时钟」项可联动）。
- 依赖：可选 AWS SDK for Android（`aws-android-sdk-s3`，Apache-2.0）或自实现轻量 SigV4（仅 HMAC-SHA256 + SHA-256，Android 平台已提供 `javax.crypto.Mac` / `MessageDigest`，无新依赖）。若引入 SDK，需要按项目规则在 About 归属 + `assets/licenses/` 放全文许可证并评估体积（SDK 体积较大）。

### 2.4 预签名 URL

- 预签名 GET/PUT URL 可用于：新设备扫码后无需本地保存长期密钥的场景、或让外部浏览器/系统下载器代传（当前项目未使用，属于可选能力）。
- 风险：预签名 URL 在有效期内是 bearer 凭据（任何人持有即可读写该对象），且会出现在日志/剪贴板/浏览器历史。若未来用于配对，**不得**把预签名 URL 放入二维码/手动码（会泄露对象访问权，违反 M 段「码内不含凭据」约束），且有效期应 ≤ 配对对象 TTL（5 分钟）。本段评估结论：**不纳入配对协议**，仅作为普通同步的可选优化评估。

### 2.5 条件写与并发控制

| WebDAV 语义 | S3 对应 | 备注 |
|---|---|---|
| `PUT` 普通覆盖 | `PUT Object` | 强一致（S3 自 2020 起） |
| `PUT` + `If-None-Match: *`（配对对象防抢写） | `PutObject` 不支持 `If-None-Match`（S3 条件写仅支持 `If-Match`/`If-None-Match` 于部分新 API/对象锁）；需改用：先 `HEAD` 检查 + 失败重试，或使用 `CreateMultipartUpload` 条件头（新特性，兼容性不一），或接受「后写覆盖」并由协议层 proof/AD 拒绝伪造（现有配对协议已能检测替换：QR 响应 proof 绑定 host/joiner 公钥与 objectId；手动码 offer 被替换会 AEAD 解密失败） | 最稳妥：保留协议层校验为最终防线，S3 侧 `HEAD` 预检仅做优化 |
| `ETag`/`If-Match` 乐观锁 | `ETag` + `If-Match`/`If-None-Match`（S3 支持 `If-Match`） | `head.rev` 仍由应用层维护，S3 ETag 仅辅助 |
| `DELETE` 单对象 | `DeleteObject` | 幂等（删除不存在对象也返回 204） |
| 目录列举/清理 | `ListObjectsV2`（按 prefix） | 配对完成/过期清理单对象即可；异常残留可用 prefix 列举兜底 |

### 2.6 与 `head.json` 模型映射

- `head.json` 继续作为普通对象存放在 `<prefix>starveil-sync/v1/head.json`，读写语义不变；`head.rev`/`schema_ver` 门禁与合并逻辑完全复用，**不需要升 `schema_ver`**（S3 只是传输后端）。
- 需要注意 S3 最终一致历史问题已消除（强一致读后写），但多设备并发 `PUT head.json` 仍是「最后写入者胜」；现有 WebDAV 同样存在该窗口，依赖客户端「拉取—合并—再写」与 `rev` 校验处理。S3 后端不能提供跨设备原子 CAS（除非改用 DynamoDB 锁或 S3 Object Lock，复杂度高），因此保持与 WebDAV 相同的冲突恢复口径即可。

## 3. 凭据与安全风险

| 风险 | 说明 | 缓解建议（若未来实现） |
|---|---|---|
| 长期 AK/SK 泄露 | S3 的 access key/secret key 通常长期有效，且权限往往覆盖整个 bucket；设备丢失或备份泄露即等同 bucket 读写权 | 优先引导用户使用**仅限该 bucket+prefix 的最小权限 IAM 用户/策略**；凭据用现有 `WebdavSecretCipher` 同级加密存储（建议复用 `SecretCipher`，不落明文）；提供「清除凭据」入口 |
| 凭据进入日志/诊断包 | 签名头含 AccessKeyId（非 secret），但预签名 URL 与错误响应可能带敏感参数 | 沿用项目日志脱敏规则：不记录 `Authorization`、`X-Amz-Signature`、预签名 URL；诊断包过滤 |
| 服务端可见元数据 | 对象名（路径、设备 UUID、配对 objectId）对 bucket 拥有者可见；虽然内容加密，但流量分析可推断设备数量/同步频率 | 配对对象名已是随机/HKDF hex；同步对象路径沿用现有结构；如需隐藏可对路径做 HMAC 混淆（增加复杂度，暂不建议） |
| 第三方托管 S3 兼容服务 | R2/MinIO/云厂商可读取对象大小/时间/访问模式，且可能被要求配合审查 | 端到端加密已保证内容机密性；在 UI 明示「服务端只能看到密文与对象名」 |
| 传输中间人 | 自建 MinIO 常用自签证书/HTTP | 必须 https + 平台信任库 + 主机名校验（沿用现有 `SocketWebdavTransport` 策略）；禁止明文 HTTP |
| 预签名 URL 泄露 | 有效期内 bearer 权限 | 不用于配对；若用于同步下载，限制短有效期与单对象、不落日志 |
| 删除/生命周期 | 过期配对对象若清理失败会残留（含密文 offer/response） | 建议 bucket 侧配置短生命周期规则（如 `starveil-pairing/` 前缀 1 天过期）作为兜底；客户端仍按协议删除 |
| 区域/合规 | 数据出境/驻留要求因用户而异 | endpoint/region 由用户填写，UI 说明数据存放位置由所选服务决定 |

## 4. 工作量与触发条件（建议）

- 若未来触发实现，建议拆分为独立段：
  1. **对象存储抽象**：把 `WebdavTransport` 抽象为 `RemoteObjectStore`（`probe`/`get`/`head`/`put(createOnly)`/`delete`），WebDAV 实现保持现状，新增 `S3ObjectStore`（自实现 SigV4 或引入 SDK，需 About/许可证评估）。
  2. **配置与 UI**：同步页增加存储类型选择（WebDAV / S3 兼容），S3 表单（endpoint/region/bucket/prefix/AK/SK/path-style）+ 测试连接 + 凭据加密存储 + 路由复用。
  3. **配对兼容**：配对对象走同一 `RemoteObjectStore`；`If-None-Match` 语义在 S3 用 HEAD 预检 + 协议层 AEAD/proof 兜底；清理用单对象 DELETE。
  4. **验证**：MinIO 本地 fixture 实测（含错误 region/签名失败/时钟偏差/权限不足提示），单测覆盖 SigV4 测试向量（AWS 官方示例）。
- **触发裁定条件**（建议由用户决定）：有明确用户需求（例如只提供 S3/R2 存储、或 WebDAV 服务不可用）、且接受新增凭据管理复杂度与潜在 SDK 体积/许可工作。
- 本段不实现、不新增依赖、不改 About/许可证、不改 schema（DB version 3、信封 `schema_ver` 3、`head.json` schema_ver 1 均保持）。

# Starveil SSH 终端 S0 Spike 证据（S0a 实测 + S0b 交付清单）

- 基线（开工核验后）：`origin/main` = `db4094d90e69a28e5103b256099b79ca58b80ab1`（Merge PR #188，docs/1.0.15-device-record）。
  - 任务书钉死基线 `d77369764ea253bb4fef3516deb33359162ac022`（tag `v1.0.15`）经 `git merge-base --is-ancestor` 实测为 `origin/main` 祖先；`origin/main` 较其只推进 1 个 docs 提交（#188），`app/build.gradle.kts:37` 的 `appVersionName = "1.0.15"`（≥ 1.0.15）。按 §0.1 以 `origin/main` HEAD 作为 S0 新基线，后续各段 PR 首行沿用本 SHA。
  - 体积基线用同一新基线 `db4094d9` 在独立 worktree（`/root/starveil-base`）构建，未用本地旧 `main`。
- spike 分支：`feat/ssh-s0-spike` @ `c6727b790f04fcc3d6f2ee1a62f18a85600e9ebb`（只含 spike 代码/测试工程/依赖声明，**永不合并 main**；远程同名分支留档，不开合并 PR）。
- 证据 PR 分支：`feat/ssh-s0`（自 `db4094d9` 切出，只含本文件 + `docs/evidence/ssh/S0/fixtures/**`；不含生产代码与生产依赖声明）。
- 环境：Linux 4 核 / 12GiB RAM；JDK 17（`/opt/jdk17`）；Android SDK `/opt/android-sdk`（platforms 35/36，build-tools 36.0.0）；Gradle 8.13，AGP 8.13.0；无 `/dev/kvm`、无模拟器；sing-box fork 源码 `/root/sing-box`（分支 `starveil-1.14.10`，`v1.14.10-6-g458f501d7`），Go 1.27.2 构建探针二进制。
- S0 时限：S0a 全部项在同一工作日内完成；无超时止损。止损切换：**未触发**（见文末 S0-6）。

## 依赖坐标与许可证（新增部分）

直接依赖（spike 分支实测解析；生产段 A/C 引入时同坐标）：

| 坐标 | 版本 | 许可证 | 用途 |
|---|---|---|---|
| `org.connectbot.sshlib:sshlib` | 0.4.0 | Apache-2.0 | SSH 客户端（cbssh） |
| `org.connectbot:sshlib` 的 runtime `org.connectbot.sshlib:protocol` | 0.4.0 | Apache-2.0 | SSH 协议消息（Kaitai） |
| `org.connectbot:termlib` | 0.1.0 | Apache-2.0（内含 libvterm fork，MIT） | 终端仿真 + Compose 视图 + IME 桥 |

传递依赖（`sshlib-0.4.0.pom` 声明版本；Gradle 实际解析可能被仓库既有依赖上调）：

| 坐标 | 声明版本 | 许可证 | 引入自 | GPL-3.0-only 兼容结论 / 义务 |
|---|---|---|---|---|
| `org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm` | 1.11.0 | Apache-2.0 | sshlib / ktor | 兼容；随包分发许可证文本与版权声明 |
| `io.github.nsk90:kstatemachine-jvm` | 0.38.1 | **Boost Software License 1.0**（POM 实测，非 Business Source） | sshlib | 兼容；保留版权与许可声明 |
| `io.ktor:ktor-network-jvm` | 3.5.1 | Apache-2.0 | sshlib | 兼容；许可证文本随包 |
| `io.ktor:ktor-utils-jvm` / `io.ktor:ktor-io-jvm` | 3.5.1 | Apache-2.0 | ktor-network | 同上 |
| `org.jetbrains.kotlinx:kotlinx-serialization-core-jvm` | 3.5.1 传递 | Apache-2.0 | ktor | 同上 |
| `org.slf4j:slf4j-api` | 2.0.18 | MIT | sshlib / ktor | 兼容；保留 MIT 声明 |
| `com.google.crypto.tink:tink` | 1.23.0 | Apache-2.0 | sshlib | 兼容；许可证文本随包 |
| `com.google.code.findbugs:jsr305` | 3.0.2 | Apache-2.0（BSD 风格声明） | tink | 兼容；保留声明 |
| `com.google.code.gson:gson` | 2.13.2 | Apache-2.0 | tink | 兼容 |
| `com.google.errorprone:error_prone_annotations` | 2.41.0 | Apache-2.0 | tink | 兼容 |
| `com.google.http-client:google-http-client` | 1.43.3 | Apache-2.0 | tink | 兼容 |
| `com.google.protobuf:protobuf-java` | 4.33.6 | BSD-3-Clause | tink | 兼容；保留 BSD 声明 |
| `org.conscrypt:conscrypt-openjdk-uber` | 2.6-alpha2 | Apache-2.0 | tink | 兼容（仅 tink 传递声明，APK 实际保留类极少） |
| `asia.hombre:kyber-jvm` | 2.0.1 | Apache-2.0 | sshlib | 兼容 |
| `org.kotlincrypto.random:crypto-rand-jvm` | 0.5.0 | Apache-2.0 | kyber | 兼容 |
| `asia.hombre:keccak-jvm` | 2.0.1 | Apache-2.0 | kyber | 兼容 |
| `org.connectbot:jbcrypt` | 1.0.2 | ISC | sshlib | 兼容；保留 ISC 声明 |
| `io.kaitai:kaitai-struct-runtime` | 0.11 | MIT | protocol | 兼容；保留 MIT 声明 |

- `termlib:0.1.0` 的 AndroidX 传递依赖（`androidx.compose.*`、`androidx.core:core-ktx`、`androidx.appcompat`、`com.google.android.material`）在 app 中 `exclude`（仓库已有 Compose BOM 2025.10.00 / AndroidX 版本），仅保留 `kotlin-parcelize-runtime 2.3.21`（与工具链 Kotlin 同版）。
- 新增依赖无 LGPL/MPL/EPL，无 GPL-2.0/AGPL/专有库；全部为 Apache-2.0/MIT/BSD/ISC/Boost 1.0，与根 `LICENSE`（GPL-3.0-only）兼容。
- 义务动作：① 生产段引入依赖的当段（A/C）更新 About 归属三语 `about_licences_body`（`app/src/main/res/values/strings.xml:73`、`values-zh/strings.xml:64`、`values-b+zh+Hant/strings.xml:64`）加入 cbssh/sshlib、termlib（含 libvterm）与上述传递库；② 在 `app/src/main/assets/licenses/` 增加对应许可证全文（现有 4 份 OFL 文本同目录）；③ Apache-2.0 无 NOTICE 文件要求（如上游包内含 NOTICE 则随包保留）；④ libvterm 为 MIT，随 termlib 的 Apache-2.0 分发须保留其版权与许可声明；若 C 段 vendor termlib 源码，保留上游版权/许可证并在仓库记录 patch 清单。

## 门 1：SSH 库能力（cbssh / sshlib）

选型决策（verify-first）：`org.connectbot.sshlib:sshlib:0.4.0`。
- 0.6.0 / 0.4.2 的 Kotlin metadata 2.4 与仓库 Hilt 2.57.2（最高 metadata 2.2）冲突；Hilt 2.59+ 需要 AGP 9。选定 0.4.0 后按库要求把工具链升到 Kotlin 2.3.21 / KSP 2.3.16 / Hilt 2.58（AGP 8.13.0 / Compose BOM 2025.10.00 / Room 2.8.3 / BC 1.86 / SQLCipher 4.19.1 均不变）。工具链升级仅在 spike 分支验证；生产段 A 引入时同版本。

Fixture（可复跑，全部 127.0.0.1，凭据为一次性测试夹具，非真实节点）：
- OpenSSH 10.0p2：`docs/evidence/ssh/S0/fixtures/sshd/run-fixture.sh` + `sshd_config.template`（端口 2222；`PasswordAuthentication yes`、`KbdInteractiveAuthentication yes`、`PubkeyAuthentication yes`、`UsePAM yes`、`AllowUsers svtest`、`Subsystem sftp internal-sftp`；host key 生成 ed25519/ecdsa/rsa 三套；client key 生成 ed25519/ecdsa/rsa 与带口令 ed25519（口令 `testpass`，仅测试））。
- Paramiko 多轮 keyboard-interactive：`docs/evidence/ssh/S0/fixtures/kbd/run-fixture.sh` + `server.py`（端口 2223；第 1 轮 `User code: ` echo=true + `PIN: ` echo=false，第 2 轮 `OTP: ` echo=false；接受 pty/shell，回显 `KBD_FIXTURE_OK`）。
- 测试工程：spike 分支 `:spike-jvm`（`spike-jvm/src/test/kotlin/com/justnpcx/starveil/spike/SshLibSpikeTest.kt`）。

复跑命令（在 `/root/starveil` 的 `feat/ssh-s0-spike` 分支）：
```
bash docs/evidence/ssh/S0/fixtures/sshd/run-fixture.sh
bash docs/evidence/ssh/S0/fixtures/kbd/run-fixture.sh &   # 常驻 2223
./gradlew :spike-jvm:test --no-daemon
```
结果：`SshLibSpikeTest` 9 tests / 0 failures / 0 errors，总耗时 2.686s（XML 报告实测）：

| 用例（测试名） | 实测内容 | 结果 |
|---|---|---|
| `passwordAuthWorks` | 密码认证成功，OpenSSH 上执行命令得到预期输出 | PASS |
| `publicKeyAuthEd25519EcdsaRsaAndEncrypted` | Ed25519 / ECDSA-P256 / RSA(SHA-2) 公钥认证；带口令私钥 `authenticatePublicKey(user, pem, passphrase)` 正确口令成功、错误口令失败 | PASS |
| `keyboardInteractivePromptHasEchoFlag` | OpenSSH keyboard-interactive 回调拿到 `Prompt(text, echo)`，echo 开关如实传递 | PASS |
| `keyboardInteractiveMultiRoundMultiPrompt` | 2223 fixture 两轮三 prompt：第 1 轮 `[User code: true, PIN: false]`，第 2 轮 `[OTP: false]`；正确应答 `AuthResult.Success` 且 shell 收到 `KBD_FIXTURE_OK`；错误 OTP 不成功 | PASS |
| `hostKeyCallbackGetsAlgorithmAndSha256AndCanBlock` | host key 回调拿到算法名 + SHA-256 指纹；回调返回拒绝时连接被阻断 | PASS |
| `ptyResizeExecAndPing` | `requestPty` + `resizeTerminal(cols, rows, 0, 0)`（cols 在前）+ `requestShell` + `requestExec`；OpenSSH 上 `ping()` 连续两次 `PingResult.Success`（80ms 间隔） | PASS |
| `customSocketTransportProtectBeforeConnect` | 自定义 `TransportFactory` 直连 socket：**connect 前**调用 protect 钩子；protect 返回失败时以 `TransportError` 阻断，不发 SYN | PASS |
| `customSocketInjectionThroughSocks5hDomainNoLocalDns` | 本地假 SOCKS5 服务端 + 自定义 Transport：SSH 主机名 `ssh.example.invalid` 以 ATYP=0x03 域名交给代理（`atyp=3 host=ssh.example.invalid port=2222`），本地不做 DNS 解析，认证成功 | PASS |
| `algorithmsAndPhase2ApisExist` | 算法集含 `curve25519-sha256`、`chacha20-poly1305@openssh.com` / `aes256-gcm@openssh.com`、host key `ssh-ed25519` / `ecdsa-sha2-nistp256` / `rsa-sha2-512`；`openSftp()` 为 `SftpResult.Success`、`openDirectTcpipTransport()` 非空、`localPortForward` / `dynamicPortForward` / `remotePortForward` 非空并可 `stop()` | PASS |

逐项结论：
- 认证 4 方法（password / publickey / keyboard-interactive / 带口令私钥）：全部实测通过。
- pty + resize + exec：通过；`resizeTerminal` 参数顺序 cols, rows 已在测试中固定。
- host key：回调同时给算法与 SHA-256 指纹，可阻断（B 段 TOFU/pin 直接基于此实现）。
- 自定义 Socket 注入：`TransportFactory { ... : Transport }` 可把任意已连接 socket/流交 SSH 层；直连路径可在 connect 前 protect，失败阻断；SOCKS5h 域名 ATYP 可用（ssh-in 路径）。
- 算法集：curve25519 KEX、chacha20-poly1305 / aes256-gcm、ed25519/ecdsa/rsa host key 均被库支持。
- keepalive：**sshlib 0.4.0 无运行时可改的 keepalive 间隔/计数 API**（`SshClientConfig.Builder` 只有 `rekeyIntervalMs` / `rekeyBytesLimit` / `obscureKeystrokeTimingIntervalMs` 等，无 keepalive 字段）。库提供 `ping(): PingResult`：OpenSSH 上返回 `Success(elapsedNs)`，无 ping 扩展的服务器（paramiko fixture）返回 `NotSupported`。**裁定**：红线“keepalive 可配间隔/计数且运行时可改（前台 15s / 后台 30s）”由**宿主调度器**补足——B 段实现应用级 ping 定时器（前台 15s / 后台 30s 动态切换，连续失败计数 3 判定断线；`NotSupported` 时退化为通道/传输层活性检测），不触发换 sshj（宿主可拼装，非缺失红线）。
- 其它实测注意：最后一条 channel 关闭后库会自动断开连接（B 段需按会话层管理保持 channel）；`openSessionChannel` 对 pty/shell 请求的自动应答行为未依赖，B 段按显式请求处理。
- 二期 API 存在性（只验存在，未实现）：SFTP 子系统（`openSftp`）、`direct-tcpip`（`openDirectTcpipTransport`）、本地/动态/远程转发（`localPortForward` / `dynamicPortForward` / `remotePortForward`）**全部存在**；二期止损（换库/补实现）未触发。

## 门 2：termlib 中文 IME + 终端能力

选型决策：`org.connectbot:termlib:0.1.0`（Apache-2.0，含 libvterm MIT JNI，四个 ABI `libjni_cb_term.so`）。0.2.1+ 需要 compileSdk 37 / AGP 9.1，与基线 compileSdk 36 / AGP 8.13 不兼容；0.1.0 的 AndroidX 传递依赖已在 app 侧 exclude（见依赖表）。

S0a 静态/编译验证（spike 分支）：
- Compose 接线 API 存在并编译通过：`Terminal(..., onComposeControllerAvailable = { controller -> ... })`；`ComposeController.startComposeMode()` / `stopComposeMode()` / `toggleComposeMode()` / `isComposeModeActive` / `getComposedText()`；`ComposeMode`（activate/deactivate/appendChar/appendText/deleteLastChar/commit/cancel）。
- `ImeInputView`（`onCreateInputConnection` / `onCheckIsTextEditor` / `resetImeBuffer` / `restartInputSoon` → `InputMethodManager.restartInput`）存在，`onRestartInput` 回调可供宿主在切后台/切输入法时清理旧组合；spike 活动实测编译期调用成功（真机行为待 S0b 矩阵）。
- spike 测试 APK：`SshSpikeActivity`（Compose 默认 ON，顶部显示 `Compose=ON/OFF`，日志记录 `TX` 十六进制字节、IME 可见性、compose 缓冲区；带 Alt 备用屏按钮与 sshlib 自检按钮）。该 APK 只交付用户真机测试，不入仓、不经第三方分发。
  - 交付文件：网盘 `/mnt/pssd/netdisk/ssh-task/starveil-ssh-s0b-spike-arm64.apk`（98,299,914 bytes，sha256 `f7d35a50ef20e735c0177a2dc156a56895a836ff6bc8836ca31f5e275a8551e6`，debug 签名、arm64、本地回显不联网）；逐格清单 `/mnt/pssd/netdisk/ssh-task/S0b-IME-checklist.md`。
- 宿主接线要求（C 段必须做）：`EditorInfo` 设 `IME_FLAG_NO_PERSONALIZED_LEARNING`；`key(emulator)` 防旧实例复用；组合中附加键/取消由 `KeyboardHandler` + `ComposeMode` 处理；`ImeInputView.resetImeBuffer()` 兜底 `deleteSurroundingText`。

终端能力清单核查（对 termlib 0.1.0 AAR 字节码/`libjni_cb_term.so` 字符串实测；标“待 C 实测”的项 S0a 无真机/模拟器无法交互验证）：

| 能力 | 证据 | 结论 |
|---|---|---|
| scrollback 行数可配（10000） | `TerminalEmulatorImpl` 构造器字节码固定 `sipush 1000` → `maxScrollbackLines`，无公开 setter / 工厂参数（`TerminalEmulatorFactory.create` 仅 looper/rows/cols/bg/fg/回调/autoDetectUrls/boldAsBright） | **缺口**：0.1.0 固定 1000 行，不可配。C 段按门 2 止损序② fork termlib 源码 vendor 入仓，改 `maxScrollbackLines` 可配为 10000 并记 patch 清单；0.2.1 源码可参考但不可直接依赖（compileSdk 37/AGP 9.1） |
| 选区双手柄 | `SelectionManager` / `SelectionController`（start/toggle/move/selectAll/finish/copy/clear）、`TerminalKt.applyHandleDrag` / `drawSelectionHandle` / `HandleDragResult` 存在 | API 存在；交互待 C 实测 |
| 链接 / OSC 8 识别 | `TerminalUrlSource$Osc8`、`TerminalUrlSource$AutoDetected`、`getUrls(UrlScanScope)`、`autoDetectUrls` | 存在 |
| OSC 52 回调可阻断读请求 | Kotlin：`OscParser.handleOsc52` 解析写入 → `Action$ClipboardCopy(selection,data)` → `TerminalEmulatorImpl.onOscSequence` 调用可选 `onClipboardCopy`（默认 `null`，不接线即丢弃=阻断）；native：`termSelectionQuery: mask=%04X (ignored for security)` 对读请求忽略 | 写可回调/可阻断（默认关，逐主机开）；读请求 native 侧直接忽略；真机待 C 实测 |
| DECSET 2004 状态可读 | native 有 `bracketpaste` / `vterm_keyboard_start_paste` / `vterm_keyboard_end_paste`；但 Kotlin `setTermProp` 仅处理 prop 7 标题、prop 1/2/3 光标可见/闪烁/备用屏、prop 6 光标形状，`TerminalSnapshot` 无 bracketed-paste 字段，无公开读取 API | **缺口**：0.1.0 未暴露 DECSET 2004 状态；C 段 vendor patch 时一并暴露（长粘贴 bracketed 包裹依赖此状态） |
| truecolor | native `VTERM_COLOR_RGB` / `vterm_color_rgb` / `vterm_screen_convert_color_to_rgb` | native 支持；渲染效果待 C 实测 |
| alternate screen | native `VTERM_PROP_ALTSCREEN`；Kotlin `setTermProp` prop 3 → `isAltScreenActive` 进入 `TerminalSnapshot` | 存在 |
| 转义查询响应面 | native libvterm 实现 DA/DSR 等标准查询；OSC 52 读忽略（见上）；OSC 0/2 标题经 `VTERM_PROP_TITLE` → `TerminalSnapshot.terminalTitle`；OSC 10/11 颜色查询与 XTWINOPS 未在 0.1.0 发现专门处理代码 | 部分已证；逐项查询响应面留 C 段用真机/夹具逐条实测记录 |

IME 矩阵（S0b，真机由用户在 vivo 上执行并回填，本证据只交付清单，不冒充通过）：
- 红线格（任一输入法失败 = 未过，C 段不得开工）：R1 拼音组合不提前发送（远端/日志零字节）、R2 选词整词上屏、R3 组合退格不漏 DEL、R4 取消组合不漏字节。
- 重要格（失败须有宿主接线修复路径并在 C 段复跑）：I1 finishComposing、I2 切后台/切输入法 restartInput、I3 组合中附加键、I4 中英双宽、I5 tmux/vim 内中文。
- 可降级格（记录降级说明，不挡 C）：D1 语音整句、D2 繁体、D3 emoji。
- 当前状态：清单与 spike APK 已交付；**真机结果未回填（待用户）**。C 段开工前必须回填红线格并通过，否则停在 C 门报告。输入法/ROM 版本由用户在清单表头填写并随结果记录。

## 门 3：体积与 16KB 对齐

口径：分 ABI release APK、R8 开（`isMinifyEnabled=true`，基线既有配置）；基线与 spike 均用同一命令 `./gradlew :app:assembleRelease --no-daemon`（无签名环境，产出 unsigned APK），同一主机、同一 JDK/SDK；基线来自 `db4094d9` worktree，spike 来自 `feat/ssh-s0-spike`。spike 分支含 `SshSpikeActivity` 与 sshlib 自检调用链（刻意保留真实可达调用链，防 R8 摇掉低估；生产段调用面收窄后复测）。

| ABI | 基线 APK 字节 | spike APK 字节 | 压缩后增量 | 基线未压缩总和 | spike 未压缩总和 | 未压缩增量 | 基线 sha256 | spike sha256 |
|---|---|---|---|---|---|---|---|---|
| arm64-v8a | 36,314,974 | 38,181,029 | **+1,866,055 B（+1.78 MiB）** | 89,063,307 | 93,665,228 | +4,601,921 B（+4.39 MiB） | `12b9bc0950db7b9e9bc6bf32ffd2af9926b80d7cb1e9c7ae89adff8397ba908e` | `4835c594a3b13f473c6a9b3fa6c119bd42e9a93abb339f23b11503c84fce3724` |
| armeabi-v7a | 36,340,830 | 38,146,283 | **+1,805,453 B（+1.72 MiB）** | 83,331,311 | 87,081,496 | +3,750,185 B（+3.58 MiB） | `751302ab9b62bd5209a97fe933d1bfd185e777ef994da7e1d78026b6621e4b6a` | `bd471ea070e8837b7648190167e350782fc00dff131f7565662e7a9ca3ca3609` |
| x86_64 | 37,868,250 | 39,710,170 | **+1,841,920 B（+1.76 MiB）** | 92,929,747 | 97,253,068 | +4,323,321 B（+4.12 MiB） | `9f857bcf3c753a0d266a8ba53372583d2b8b0f3bda363b128827479d31bf14d3` | `96c3c09c6b81ad5dbd41c0dd6ab83cae83b55da9b22a3a12eade2ef93c22a584` |

- 判定：按压缩后 APK 增量口径，三 ABI 均 +1.72～1.78 MiB，**≤ 4MB 达标**。按未压缩条目总和（安装体积近似）口径，arm64 +4.39 MiB、x86_64 +4.12 MiB 略超 4 MiB（armv7 +3.58 MiB 达标）；超出主要来自 `libjni_cb_term.so` 未压缩 3.55 MiB（arm64）与 DEX 增量（含 spike 自检）。该数已如实记录；生产段 C 收窄调用链后复测，若该口径仍超须按止损处理。
- 组件预算（spike 实测，按 mapping.txt 归因到原包名 + APK 条目）：
  - SSH 库（sshlib 331,123 B / 480 类 + protocol 同包归因 + kotlinx.coroutines 121,300 B + io.ktor 29,203 B + slf4j 7,983 B + tink 4,130 B + kaitai 2,789 B + asia.hombre 12,709 B = **约 509 KB**）≤ 1.5MB 达标；另 tink 带入的 `google/protobuf/*.proto` 资源约 31KB（压缩后）、kaitai `*.ksy` 约 4KB。
  - 终端库：`libjni_cb_term.so` 压缩后 arm64 914,549 B / armv7 853,943 B / x86_64 890,422 B（≤ 1.0MB），加 termlib DEX 138,912 B（138 类）后合计 **1,053,461 B（1.005 MiB）**，比 1.0 MiB 超 4,885 B（0.47%，spike 口径）。**偏差声明**：spike 终端库合计略超预算 0.5%；C 段 vendor termlib 源码时一并评估裁剪/收窄（同时需补 scrollback/2004），并以生产 APK 复测重报。
  - crypto：spike 未新增 crypto 依赖（复用基线 `core/data` 的 BouncyCastle 1.86）；sshlib 传递的 tink 仅保留 2 类 4,130 B，远低于 0.8MB。
  - 字体：增量 **0**（基线已含 JetBrains Mono / Inter / Noto Sans SC/TC；spike 未加 Fira Code / Cascadia Code）。按门 3 止损与 C 段设计律，字体只上 JetBrains Mono（另两款隐藏，不做死选项），增量 ≤ 0.7MB 达标。
- 16KB 对齐：
  - `zipalign -c -P 16 -v 4` 对基线 3 个与 spike 3 个 APK 全部输出 `Verification successful`。
  - ELF PT_LOAD 对齐（逐 .so 解析）：spike 三 ABI 新增 `libjni_cb_term.so` 全部 LOAD 段 `0x4000`；基线全部 .so 亦为 `0x4000`，唯一例外是基线既有 `lib/armeabi-v7a/libbox.so` 的 LOAD 段 `0x1000`（**基线既有问题，非本次 SSH 引入**，arm64/x86_64 libbox 为 `0x4000`）。该既有项在 H 段 16KB 页设备实测时一并复核。
  - 打包方式：所有 .so 均以 DEFLATED（压缩）存储，未使用未压缩存储；`libjni_cb_term.so` 未压缩大小 arm64 3,555,328 / armv7 2,703,592 / x86 2,631,132 / x86_64 3,276,728 B（来自 termlib 0.1.0 AAR）。
  - 真机/16KB 页设备实际安装运行：留 H 段（S0 无模拟器/设备条件）。
- minSdk 29 / targetSdk 35 / compileSdk 36 不变。

## 门 4：仓库接线 verify-first

① ssh-in 机制（sing-box fork `starveil-1.14.10` @ `458f501d7`，实测探针 `docs/evidence/ssh/S0/fixtures/singbox/singbox-probe.py`，结果 `SUMMARY 6/6 passed`）：
- socks inbound `users` 本身：**支持**。`option/simple.go:10,16` 定义 `Users []auth.User`；`protocol/socks/inbound.go:50` `auth.NewAuthenticator(options.Users)`，`:76` `socks.HandleConnectionEx(..., h.authenticator, ...)`，`:90-106` 从 context 取 user 并校验。探针实测：无认证被拒（`no-acceptable-method`，`05 ff`）、错误口令被拒（`auth-failed`，`01 01`）。
- 路由 `auth_user` 匹配：**支持**。`option/rule.go:144` `AuthUser badoption.Listable[string] json:"auth_user"`；`route/rule/rule_item_auth_user.go:28-29` `Match(metadata) = r.userMap[metadata.User]`。探针实测：`ssh-split` 命中规则走 direct 并成功转发；`ssh-node-deadbeef` 命中 reject 被拒（即使 final=direct）；`final` 指向 dead-node 时 `ssh-split` 连接失败，**无静默回落 direct**；SOCKS 域名 ATYP 正确透传到路由/出站。
- 配置 reload 是否保现有连接：**不保**。`daemon/started_service.go:251-286` 的 `StartOrReloadService` 先 `oldInstance.Close()` 再 `newInstance(...)`；`experimental/libbox/command_server.go:201-216` 直接转调；app `RealKernelBridge.kt:216-230` 注释记录真机实测 `startOrReloadService` 在活服务上会因 cache file 占用报 `initialize cache-file: timeout`，必须整段 teardown 后重启（`:343` 调用 `startOrReloadService`）。结论：内核配置变更/重启会断开经 ssh-in 的 SSH 连接，B 段按“应用层重连 + tmux 恢复”处理，不能假设 reload 保活。
- 动态增删 inbound API：**不存在**。`experimental/libbox/command_server.go:140-316` 仅暴露 Start/Close/StartOrReloadService/CloseService/Pause/Wake/RecordScreenState/ResetNetwork/UpdateWIFIState/NewHTTPClient 等，无 AddInbound/RemoveInbound；app 侧无动态 inbound 通道。结论：B 段 `ConfigBuilder` 在 VPN 启动时静态生成 ssh-in socks inbound（127.0.0.1:2082 + `users` + `auth_user` 规则），不依赖动态增删。

② protect 通道位置与调用方式：
- `core/kernel/src/main/java/com/justnpcx/starveil/core/kernel/libbox/StarveilPlatformInterface.kt:99-104`：`autoDetectInterfaceControl(fd)` 调 `StarveilVpnService.current?.protect(fd)`；失败只记诊断不阻断内核自身（内核自身直连节点需走物理网）。
- `core/kernel/src/main/java/com/justnpcx/starveil/core/kernel/vpn/StarveilVpnService.kt:261-275`：注释明确**不能用 UID 排除**（tun 内核监听 SYN-ACK 会被排出去导致握手卡死），按 socket protect；历史注释提到某些设备 protect 行为差异，最终口径为 per-socket protect。
- 契约 `SshProxyContract.protectSocket(socket)` 在 app 层实现（`VpnService.protect(socket)`），feature:ssh 自定义直连 Transport 在 `connect()` **之前**调用，失败即阻断（门 1 已用 fixture 验证该路径）。`ConfigBuilder.kt:1122` 注释确认 `auto_detect_interface=true` 走平台 protect 通道。无静默走 tun 路径。
- doctor-in 2081 路由语义（仅记录，不复用）：`core/model/.../LoopbackPorts.kt:23` `DIAGNOSTIC_PROXY = 2081`；`ConfigBuilder.kt:1171-1177` 常驻 socks inbound（127.0.0.1:2081，无 `users`）；`ConfigBuilder.kt:1216` `"final" to finalTag`（PROXY_TAG/AUTO_TAG/DIRECT 等）；长连接回收由应用层/内核生命周期决定（配置 reload 即 teardown，同上）。SSH 不复用 2081，按任务书登记新端口 2082。

③ 现有库存量：
- HTTP 客户端：全仓库统一 `java.net.HttpURLConnection`（如 `core/data/.../diagnostics/services/ServiceChecker.kt:4,189`、`ruleset/RuleSetVersion.kt:63`、`network/ExitProbe.kt:42`），无 OkHttp / ktor client；`URL.openConnection(proxy)` 已有带 Proxy 的用法（ServiceChecker.kt:189），G 段 WebDAV 可复用 `HttpURLConnection`（手动 `If-Match`/`ETag` 头；如需经 ssh-in SOCKS，可用 `Proxy(Proxy.Type.SOCKS, ...)` 或本地桥接，不新增 HTTP 库）。
- 加密库存量：BouncyCastle `bcprov-jdk18on:1.86` 已在 `core/data`（`core/data/build.gradle.kts:55`，`gradle/libs.versions.toml`）；`BackupCrypto.kt:10-12,35,37,52` 为 scrypt + AES-256-GCM（信封 `"SVB"`）；`KeystoreSecretStore.kt:25,87,88` 为 AndroidKeyStore `AES/GCM/NoPadding` 包裹。基线无 Conscrypt（sshlib→tink 仅传递声明，APK 保留极少）。JVM 探针已证 BC ChaCha20-Poly1305 IETF 与 JCE ChaCha20-Poly1305 互通、BC X25519、BC HKDF-SHA256 可用（见门 5②）；Android 真机 ChaCha20 行为列真机待验。
- preferences 形态：`core/data/src/main/java/com/justnpcx/starveil/core/data/preferences/PreferencesRepository.kt:86-87` `preferencesDataStore(name = "starveil_preferences")`，接口 `:103`，实现 `:609`，位于 `core:data`；按工程总则 `feature:ssh` 只依赖 `core:ui`/`core:model`，不可达 → **fallback 裁定**：终端偏好（字号/字体/配色/键栏预设/^B/Alt/input_mode）在 `feature:ssh` 内自建 DataStore（feature 私有、非秘密），不新增 `feature:ssh → core:data` 依赖、不搬动现有机制。A 段按此实现。
- CI 是否真跑 unit：`.github/workflows/build.yml:72` 跑 `./gradlew testDebugUnitTest --no-daemon --rerun-tasks`（另有 `checkTranslations` `:43`、`leak-scan.sh` `:48`、ui/motion token 检查、`:app:assembleDebug`、`lintDebug` `:79`）。**结论：unit job 已存在且真跑**，A 段无需补 unit job。S0 为纯 docs 证据 PR，CI 按 `pull_request` 触发仓库既有检查（不假装 unit 覆盖 spike）。
- 许可页形态：`app/src/main/res/values/strings.xml:73`、`values-zh/strings.xml:64`、`values-b+zh+Hant/strings.xml:64` 的 `about_licences_body`；`app/src/main/assets/licenses/` 现有 `OFL-Inter.txt`、`OFL-JetBrainsMono.txt`、`OFL-NotoSansSC.txt`、`OFL-NotoSansTC.txt`。新依赖归属与许可全文在 A/C 生产段补齐（义务见依赖表）。
- 诊断包导出范围：`core/data/.../diagnostics/DiagnosticBundle.kt:15-44` 的 `DiagnosticInput` 只接收计数/版本/日志（日志经 `Redactor` 脱敏），不打包数据库文件；`feature/settings/.../DiagnosticExportViewModel.kt:79-105` 组装文本 bundle。SSH 数据在独立库 `starveil-ssh.db`（feature:ssh），不进入 `DiagnosticInput` → **天然排除**；A 段在导出预览/文案明示“不含 SSH”并确认不向 bundle 添加任何 SSH 字段。

## 门 5：平台与传输探针

① specialUse FGS（targetSdk 35）：
- 静态：`core/kernel/src/main/AndroidManifest.xml:17-31` 已声明 `StarveilVpnService` `foregroundServiceType="specialUse"` + `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" android:value="vpn"/>`；`app/src/main/AndroidManifest.xml:25-27` 已声明 `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`、`POST_NOTIFICATIONS`。既有通知 ID：VPN `1001`（`StarveilVpnService.kt:386-388`，渠道 `starveil.kernel`）、Scene `1002`（`app/.../scene/SceneNotifications.kt:24`）、Failure `1003`（`app/.../notification/FailureNotifications.kt:28`）。
- 裁定：SSH 保活 FGS 采用**独立通知 ID + 同渠道组并列**（默认结论），不与 VPN 1001 共用 ID，避免 detach/替换生命周期耦合。
- 待真机（targetSdk 35 / Android 15 设备或模拟器；本机无 `/dev/kvm`，当前 adb 设备为 API 30 Fire TV，不适合作为 targetSdk 35 运行时证据）：后台启动限制（仅用户可见动作后启动）、`POST_NOTIFICATIONS` 拒绝时服务行为、与 VPN 通知并列实测。列真机/后续设备清单，H 段收口复核。

② Argon2id 探针（`docs/evidence/ssh/S0/fixtures/crypto/CryptoProbe.java`，JVM 实测）：
- 运行：`javac -cp <bcprov-jdk18on-1.86.jar> -d /tmp/cryptoprobe CryptoProbe.java && java -Xms16m -Xmx128m -cp /tmp/cryptoprobe:<bcprov> CryptoProbe`
- 结果：`m=65536KiB t=3 p=1`：best 233～245ms，avg 259～271ms（两次运行）；`m=32768KiB t=3 p=1`：best 102～113ms，avg 106～116ms；受限堆下进程 VmHWM 197,160 kB。
- 结论：解锁目标 ≤2s 达标，**保留 m=64MiB/t=3/p=1**（不降 m=32MiB）；真机耗时/内存峰值列真机清单项。ChaCha20-Poly1305（BC↔JCE 互通）、X25519 协商一致、HKDF-SHA256 均输出 OK（`bc-chacha20-poly1305-ietf roundtrip`、`jce-chacha20-poly1305 decrypts-bc`、`x25519-agree-equal=true`、`hkdf-sha256 okm OK`）。

③ WebDAV ETag / If-Match 探针（`docs/evidence/ssh/S0/fixtures/webdav/server.py` + `probe.py`，运行 `python3 docs/evidence/ssh/S0/fixtures/webdav/probe.py`）：
- `--etag-if-match`（模拟 Nextcloud/SabreDAV：强 ETag + 条件 PUT）：create 201 + ETag、stale `If-Match` 返回 412、fresh `If-Match` 200 且 ETag 变化、GET 返回新内容 —— 5/5 PASS。
- `--no-if-match`（忽略 If-Match 的服务端）：stale `If-Match` 返回 200（覆盖成功）—— 按预期记录，G 段走预写降级策略（不依赖 If-Match 做并发保护，改用 head 协议/对象唯一名等）。
- Nextcloud 类行为记录：以 fixture 的强 ETag + 412 语义建模；本机无真实 Nextcloud 实例，未连真实 Nextcloud（G 段真机/用户自托管实测时复核）。

④ SQLCipher 独立库 + Room schema + instrumented 测试：
- 基线配置：`core/data/build.gradle.kts:41` `room.schemaLocation = $projectDir/schemas`，`:54` `sqlcipher-android`，`:55` `bcprov-jdk18on`；`core/data/src/main/java/com/justnpcx/starveil/core/data/StarveilDatabase.kt:47` `exportSchema = true`；schema 导出 `core/data/schemas/com.justnpcx.starveil.core.data.StarveilDatabase/1.json … 10.json` 齐全；SQLCipher `SupportOpenHelperFactory` 在 `core/data/.../di/DataModule.kt:136`；instrumented 测试 `core/data/src/androidTest/java/com/justnpcx/starveil/core/data/SqlCipherDatabaseTest.kt:59`（4 个用例：keystore 口令稳定、库加密往返、错误口令打不开、迁移失败不清库）。
- 运行状态：**未跑**。原因：本机无 `/dev/kvm` 无法起模拟器；用户在用真机（192.168.50.118，API 30）不安装调试 APK。命令已备：`./gradlew :core:data:connectedDebugAndroidTest`。SSH 独立库 `starveil-ssh.db` 在 A 段创建，将复用同一 SQLCipher/Room 形态并补迁移/建库测试；此项按“待模拟器/真机”列入清单，不冒充 unit。

⑤ 扫码 / X25519 sealed box 库存在性（M 段，只记录）：
- 扫码：仓库已有 `com.journeyapps:zxing-android-embedded:4.3.0`（`gradle/libs.versions.toml:22,101`）。
- X25519：现有 BC 1.86 提供 `org.bouncycastle.math.ec.rfc7748.X25519`，探针 `x25519-agree-equal=true`；HKDF-SHA256 可用（BC `HKDFBytesGenerator`）；ChaCha20-Poly1305 互通已验证。未发现专用 libsodium sealed-box 依赖；M 段可用 X25519 + HKDF + ChaCha20-Poly1305 组合（仅记录，未实现）。

## S0 验收对照

- [S0-1] 基线 SHA/versionName、cbssh/termlib 确切坐标/版本/许可证、门 1 逐项实测 + sshd fixture 可复跑：见文首、依赖表、门 1。**已满足**。
- [S0-2] IME 矩阵分级逐格记录（S0a 可验部分 + spike APK 与真机清单已交付）：见门 2；S0a 静态/编译与能力清单已记录，spike APK + 清单已交付网盘；**红线格真机结果未回填（待用户）**，C 段开工前必须回填销账，未回填 C 不得开工。
- [S0-3] 三 ABI 体积增量同口径实测、组件预算逐项、16KB 对齐逐 .so：见门 3（压缩 APK 增量 1.72–1.78 MiB ≤4MB；未压缩口径 arm64/x86_64 略超 4MiB 已如实列明；终端库组件超 0.5% 已列明；对齐除基线既有 armv7 libbox 外全 0x4000）。**已满足（偏差已声明）**。
- [S0-4] ssh-in 四项分开报、protect 通道、FGS 形态、HTTP/crypto/字体/许可/诊断/preferences/CI 结论各有代码引用或实测：见门 4、门 5①。**已满足**。
- [S0-5] 门 5 五项探针结果 + 全量许可证表入证据：见门 5 与依赖表（含传递依赖与义务动作）。**已满足**；其中 FGS targetSdk 35 运行时、Argon2id 真机、SQLCipher instrumented 为已注明待设备项。
- [S0-6] 止损切换若发生写明触发数据/耗时/复测；未触发写“未触发”；spike 分支未合并证明（main 无 spike 依赖）：止损切换**未触发**（sshlib 红线能力齐备，keepalive 由宿主调度补足；termlib 缺口走 C 段 vendor 止损序②，未到 xterm.js WebView）。`feat/ssh-s0-spike` 独立留档、不合并 main；证据 PR `feat/ssh-s0` 只含 `docs/evidence/ssh/S0-spike.md` + fixtures，`main`（`db4094d9`）无任何 spike 依赖/代码。

## 真机/后续待办清单

1. **S0b 真机 IME 矩阵（用户 vivo）**：安装网盘 `starveil-ssh-s0b-spike-arm64.apk`，回填 `S0b-IME-checklist.md`（R1–R4 红线、I1–I5 重要、D1–D3 可降级），记录设备型号/ROM/输入法版本；红线未回填/失败 → C 段停工门。
2. Android 真机 ChaCha20-Poly1305（JCE）与 Argon2id 实测耗时/内存。
3. targetSdk 35 设备/模拟器：specialUse FGS 启动/后台限制、`POST_NOTIFICATIONS` 拒绝行为、与 VPN 通知 1001 并列；H 段 16KB 页设备安装运行（含复核基线 armv7 `libbox.so` 的 0x1000 对齐问题）。
4. 模拟器/真机跑 `./gradlew :core:data:connectedDebugAndroidTest`（SQLCipher 建库/迁移测试）；A 段另跑 SSH 独立库建库测试。
5. 真实 Nextcloud/自托管 WebDAV 实例的 ETag/If-Match 行为复核（G 段）。
6. 终审真机清单（H 段，由用户终判；代码完成与真机完成分开报告）。

## 复现命令与证据文件索引

- Fixtures（本目录）：`fixtures/sshd/{run-fixture.sh,sshd_config.template}`、`fixtures/kbd/{run-fixture.sh,server.py}`、`fixtures/singbox/singbox-probe.py`、`fixtures/webdav/{server.py,probe.py}`、`fixtures/crypto/CryptoProbe.java`。
- 门 1：spike 分支 `:spike-jvm:test`（9 tests）；`bash docs/evidence/ssh/S0/fixtures/sshd/run-fixture.sh`、`bash docs/evidence/ssh/S0/fixtures/kbd/run-fixture.sh`。
- 门 4：`SING_BOX=/path/to/sing-box python3 docs/evidence/ssh/S0/fixtures/singbox/singbox-probe.py`（需用 `/root/sing-box` `starveil-1.14.10` 构建的二进制；本机探针 `/tmp/sing-box-probe`）。
- 门 5：`python3 docs/evidence/ssh/S0/fixtures/webdav/probe.py`；`javac/java ... CryptoProbe`（见上）；SQLCipher instrumented 命令见门 5④。
- 门 3：基线 worktree `db4094d9` 与 spike 分支分别执行 `./gradlew :app:assembleRelease --no-daemon`；`/opt/android-sdk/build-tools/36.0.0/zipalign -c -P 16 -v 4 <apk>`；ELF LOAD 对齐由解析 APK 内 .so 的 PT_LOAD `p_align` 得到（全部 0x4000，基线 armv7 libbox 0x1000 例外）。
- S0b：APK 与清单在网盘 `/mnt/pssd/netdisk/ssh-task/`（不入仓）。

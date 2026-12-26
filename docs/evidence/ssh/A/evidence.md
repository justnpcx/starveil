# A 段证据：入口、主机、密钥最小子集（flag 关合并）

- 基线 SHA：`764e4c9cb684e1d100419ea6266a266128f9731c`（`origin/main`，PR #189 合并后）
- 分支：`feat/ssh-a`（基于基线，提交见 PR）
- 版本：versionName 1.0.15（沿用基线）
- 日期：2026-12-26
- flag 状态：`SSH_FEATURE_ENABLED = false`（`app/src/main/java/com/justnpcx/starveil/SshFeatureFlag.kt:10`），本段按 flag 关合并
- 工作树：`/root/starveil-a`

## 0. 交付范围与结构

- 新模块 `:feature:ssh`（`settings.gradle.kts` include；`app/build.gradle.kts` 依赖）。模块依赖仅 `:core:ui`、`:core:model`（`feature/ssh/build.gradle.kts:58-59`），无反向依赖、无 app 依赖。
- 契约：`core/model/.../SshContracts.kt`（`SshProxyContract` / `SshDialContract` / `SubscriptionCredentialContract`、`SshInEndpoint` 脱敏 `toString`、`LoopbackPorts.SSH_PROXY = 2082`）。
- 独立库：`feature/ssh/.../data/SshDatabase.kt`（`DATABASE_NAME = "starveil-ssh.db"`、`version = 1`、12 表、无 destructive fallback、SQLCipher `SupportOpenHelperFactory`、`seedCallback` 同事务写 self 设备与 sync_state）、`SshEntities.kt`、`SshDaos.kt`、`SshVersioning.kt`（祖先链/内容哈希）、`SshStore.kt`（保存/级联/墓碑/密钥最小子集）、`crypto/`（Keystore 口令、密文、Ed25519）。
- schema 入仓：`feature/ssh/schemas/com.justnpcx.starveil.feature.ssh.data.SshDatabase/1.json`。
- flag 接线：`HubScreen.kt:85,94,173`、`StarveilNavHost.kt:172,274,536`、`StarveilShell.kt` 9 条 ssh 标题。
- Hub 远程工具组两行（flag 开时置首）：`HubScreen.kt:173-200`；SSH 副行三态 + 同步副行「未设置」占位由 `HubScreen.kt:94-118` 计算，测试直接经 `HubScreenContent` 参数驱动。
- About 许可：`app/src/main/res/values*/strings.xml` `about_licences_body` 含 Bouncy Castle 1.86。
- 备份规则：`app/src/main/res/xml/backup_rules.xml`、`data_extraction_rules.xml` 排除 `starveil-ssh.db` 及 `-wal/-shm/-journal`、`starveil.ssh.db.passphrase`、`ssh_prefs.preferences_pb`；Manifest 挂接 `fullBackupContent` / `dataExtractionRules`。
- 三语 strings：`feature/ssh/src/main/res/values*/strings.xml` + app 侧 `hub_ssh_*` / `hub_sync_*` / `ssh_nav_*`（en / zh / zh-Hant）。

## 1. 验收逐条对账

### [A-1] flag 关/开 Hub 行为与路由

测试：`app/src/test/java/com/justnpcx/starveil/ui/SshHubFlagTest.kt`（5 项，Robolectric + Compose，`sdk=34, en-rUS-w360dp-h800dp-xxhdpi`）。

| 验收点 | 实测/断言 | 结果 |
|---|---|---|
| 交付 flag 为关 | `assertFalse(SSH_FEATURE_ENABLED)` + 源码正则 `const val SSH_FEATURE_ENABLED: Boolean = false` | 绿 |
| flag 关 Hub 无远程工具组 | `HubScreenContent(sshEnabled=false)`：`hub-remote-label` / `hub-remote-card` / 文案 "Remote tools" / "SSH terminal" / "Encrypted sync" 均 `assertDoesNotExist`；诊断工具组 → App 组行序保持（label/card 纵坐标断言） | 绿 |
| flag 关路由不可达 | 源码断言：`StarveilNavHost.kt:274-275` 对任何 `ssh*` 路由重定向 Hub；`:536` `if (sshEnabled) { navigation(...) }` 仅开时注册嵌套图；`sshEnabled: Boolean = SSH_FEATURE_ENABLED` | 绿（静态） |
| flag 关不建 `starveil-ssh.db` | `SshModule.kt` 每个 `@Provides` 都有 `@Singleton`（计数相等）+ 全 `feature/ssh/src/main` 仅 `SshModule.kt` 调用 `SshDatabase.build(`；flag 关时无任何入口注入 `SshDatabase`/`SshStore`，DB 为惰性构造 | 绿（静态）；运行期文件不落盘待真机/模拟器复核（见 §4 待办） |
| flag 开远程工具组置首 | `hub-remote-label` 在 `hub-remote-card` 上方、`hub-remote-card` 在 `hub-tools-label` 上方、`hub-tools-label` 在 `hub-app-label` 上方 | 绿 |
| 组内两行顺序 | "SSH terminal" 行在 "Encrypted sync" 行上方，且两行都在远程工具卡内 | 绿 |
| SSH 行副行三态 | 传入三态文案 "Add your first host" / "3 hosts" / "3 hosts · 1 sessions active" 均呈现（同一测试内状态切换断言） | 绿 |
| 同步行副行 A 段占位态 | "Not set" 呈现；四态与优先级留 F/G 回验 | 绿（占位） |
| 两行点击回调 | 点按两行各触发对应回调 1 次 | 绿 |
| 图标墨盒实测 | 像素级测量 `HubRow` 墨盒 `#E9E9EA` 边界：宽=高=30dp（xxhdpi 90px±1.5px）；四角像素非墨盒色（圆角 9dp）；中心与边中点为墨盒色；存在 `#636366` 墨迹像素；浅/深色角色值 `#E9E9EA/#636366`、`#3A3A3C/#AEAEB2` 与 `Palette.kt` 一致 | 绿 |
| 诊断工具与 App 两组不增删改序 | 见上纵坐标断言；`D1HubSpacingTest`、`HubRowReadabilityTest` 全量 app 单测通过（`sshEnabled` 默认 false 不改变基线） | 绿 |
| 首页无 SSH 入口 | 本段未改首页/欢迎页；仅 Hub 组与 NavHost 嵌套图 | 绿（无 diff） |
| 并排截图 | `screenshots/hub-flag-on-en-360dp.png`、`screenshots/hub-flag-off-en-360dp.png` | 已生成并肉眼复核 |

注：Hub 图标墨盒按任务书 §设计律第 49 行由基线 40dp 字段底改为 30×30 圆角 9、前景 `#636366/#AEAEB2`（`Spacing.kt:496-497`、`Palette.kt`、`HubScreen.kt:286-291,459-461`）。该视觉变化会改变既有 Hub 录制图；全量测试重写既有 `docs/recordings|evidence` PNG 后已 `git checkout` 还原，不随本 PR 提交（其中含 Robolectric 状态栏时钟等无关差异）。

### [A-2] 独立库建库、schema、无 FK、主库未动

- instrumented 测试：`feature/ssh/src/androidTest/java/com/justnpcx/starveil/feature/ssh/data/SshDatabaseInstrumentedTest.kt`（5 项）
  - 建库后 12 表齐（`sqlite_master` 精确集合断言）、self 设备行与 `ssh_sync_state(id=1)` 种子值断言（同事务回调）；
  - 全表读写经 DAO round-trip：group / host（含密文字节、分组与密钥查询索引）/ key（密文字节）/ known_host + history / snippet / session（activeCount）/ tombstone / device（getSelf + rename）/ sync_state（含字节列与 clearPendingUpload）/ sync_blob / webdav_config；
  - `sqlite_master.sql` 无 `FOREIGN KEY`；8 个逻辑引用索引名齐，`index_ssh_known_host_address_port_algorithm` 经 `PRAGMA index_list` 确认 unique=1；
  - 文件头非 `"SQLite format 3\0"`；错口令打开失败；
  - 生产 `SshDatabase.build(context, passphrase, "Pixel")` 落盘 `starveil-ssh.db` 且种子可读。
- **执行状态**：`./gradlew :feature:ssh:compileDebugAndroidTestKotlin` 已编译绿；**`connectedDebugAndroidTest` 未在本机执行**（本机无 `/dev/kvm`，无法起模拟器；CI 只跑 JVM 单测）。待模拟器/真机执行，命令：`./gradlew :feature:ssh:connectedDebugAndroidTest`。不冒充已跑绿。
- schema 1.json 入仓：`feature/ssh/schemas/com.justnpcx.starveil.feature.ssh.data.SshDatabase/1.json`（version 1，12 表，`FOREIGN KEY` 计数 0）。
- 无 destructive fallback：`grep -rn "fallbackToDestructiveMigration" feature/ssh app` → 空。
- 主库 version 未动：`core/data/.../StarveilDatabase.kt` 仍 `version = 10`，本段 diff 无 `core/data` 改动。
- 依赖方向：`feature/ssh/build.gradle.kts:58-59` 仅 `project(":core:ui")`、`project(":core:model")`。

### [A-3] 主机列表

测试：`feature/ssh/src/test/.../ui/HostListLogicTest.kt`（6 项纯逻辑）+ `HostListScreenTest.kt`（7 项 Compose/Robolectric，含截图）。

- 搜索：名称/地址/用户名忽略大小写过滤、去重、非空搜索平铺不分组（无 `ssh-group-*`、有 `ssh-flat-list`）、空结果 `ssh-search-empty`（文案「没有匹配的主机 / 换个关键词，或添加一台新的」三语）。
- 最近组复制呈现：上限 5、按 `last_connected_at` 降序、同主机同时留在原组、无连接记录不入组（逻辑测试 + UI 中 h1 行出现 2 次断言）。
- 分组计数带单位：`ssh_group_header="%1$s · %2$d hosts"`、zh「%1$s · %2$d 台」、zh-Hant「%1$s · %2$d 台」；密钥库入口 `ssh_keyvault_entry`（en `Key vault · %1$d keys`，zh 把 / zh-Hant 把）；组排序按名忽略大小写；空组呈现；悬空 `group_uuid` 归未分组。
- 长按菜单：主机行编辑 / 复制地址 / 删除（删除确认 `ssh_delete_host_confirm` 回调 uuid）；组头重命名 / 删除（确认 `ssh_delete_group_confirm` 显示 N 台并回调 groupUuid）。
- 空态（`ssh-hosts-empty` + 添加按钮 + 新建分组入口）、搜索空态、密钥库入口行（`ssh-keyvault-entry-card`）、脚注、底部 52dp 添加按钮、行高 ≥64dp、组头 ≥32dp、搜索框 48dp。
- 点行占位行为：点主机行路由进 `ssh/terminal/{uuid}` 连接占位页（`ConnectPlaceholderScreen`，明示后续段开放，`PlaceholdersTest` 绿）；Hub 加密同步行点按进 `SyncPlaceholderScreen`。
- 截图：`host-list-en-360dp-1.0.png`、`host-list-en-360dp-1.3.png`、`host-list-search-flat-en.png`、`host-list-search-empty-en.png`、`host-list-empty-en-360dp.png`。

### [A-4] 主机编辑页与级联/版本律

测试：`feature/ssh/src/test/.../data/SshStoreTest.kt`（28 项，Robolectric + in-memory Room + 真 `SshDatabase.seedCallback`）与 `ui/HostEditScreenTest.kt`（11 项 Compose）。

- 四字段校验：名称/地址/用户名非空、端口 1–65535、地址+端口+用户名三元组去重；空表单保存报三错且不保存、定位首错（`FocusRequester`）。
- 分组选择：已有组 / 新建组 / 未分组，值列显组名；选组保存 `groupUuid=g1`。
- 路由分段三档：直连 / 跟随分流 / 指定节点；第三档 45% 不透明且 `assertHasNoClickAction`；脚注三语；选 Split 保存 `route=split`。
- 两密码开关联动：同步开→保存开（无密文报 `ssh_error_password_required` 并定位密码行）；保存关→同步关；有密文关保存触发确认 `ssh_confirm_turn_off_save` 后才清。
- 密码行显隐/必填/保留/更换/清除：无密文必填；已有密文空置保存保留旧密、`secret_rev` 不变；输入新值换 `secret_rev`；清除按钮确认后密文/`secret_rev`/`secret_rev_local`/保存意图/同步意图/effective 一并清并落版本；同密码重输不换 rev 不落版本。
- 两 mismatch 态：意图开无密文（开关开 + 副行「同步里已开，本机还没有密码」+ 密码行必填）；意图关有密文（开关关 + 副行「本机已保存密码，同步里未开」+ 独立「清除已保存密码」行，不自动清也不自动启用）。`secret_rev_local ≠ secret_rev` 副行提示已覆盖测试。
- 删除文案与级联：`deleteHost` 同一事务：`scope=host` 命令逐条墓碑+删（global 保留）、session 删除、known_host 保留、host 墓碑；计数 +3（2 snippet + 1 host）；故障注入 `deleteHost:after-host-tombstone` 整事务回滚。
- 删组：受影响主机按 uuid 序逐条新版本（`group_uuid=null`、`secret_rev`/保存与同步意图不变、`parent_hash`/祖先链/lamport 递增/content_hash 重算/device_id=self），组墓碑同事务；state 计数 +4（3 主机+1 组）；0 主机仍写墓碑并 +1；`deleteGroup:before-commit` 故障整事务回滚。
- 删钥：引用主机逐条新版本（`key_uuid=null`、`auth_method` 保持 `key`），钥墓碑同事务，计数 +3；0 主机 +1；`deleteKey:before-commit` 回滚；删后保存阻断 `key:key_missing`。
- 无变更保存：原样保存、重输同密码、开关往返、`touchLastConnected` 均不落版本、`lamportCounter`/`pendingUpload`/`localChangeCounter`/祖先链/`updated_at` 全不动（断言 state 序列化前后相等）。
- 无物理 FK：schema `FOREIGN KEY` 计数 0（grep）；悬空 `group_uuid`/`key_uuid` 在列表呈现未分组、在保存时阻断（`key:key_missing`）；导入不存在的 group/key 逻辑引用保留原 uuid。
- 截图：`host-edit-new-en-360dp-1.0.png`、`host-edit-new-en-360dp-1.3.png`、`host-edit-new-validation-en-360dp.png`、`host-edit-password-mismatch-en-360dp.png`、`host-edit-intent-only-en-360dp.png`、`host-edit-local-only-en-360dp.png`、`host-edit-zh-Hant-360dp.png`。

### [A-5] 密钥最小子集

测试：`SshStoreTest.kt`（生成/删除部分）+ `AncestorChainTest.kt`（7 项：链/合并/哈希/Ed25519 公钥与指纹）+ `KeyvaultScreenTest.kt`（5 项）。

- 生成 Ed25519：名称 trim 必填、重名校验；私钥经 Keystore 包裹写入 `ssh_key.private_ciphertext`；查库证明：库中 raw blob == 存储密文、不含 `BEGIN PRIVATE KEY`、测试 cipher unwrap 后非空且不同于密文；公钥 OpenSSH 格式与 `SHA256:` 指纹由 `AncestorChainTest` 验证。
- 列表：名称 / `ed25519 · SHA256:…` / 详情弹层（算法、指纹、公钥、复制公钥按钮、删除按钮）；公钥复制走 `writeClipboard`。
- 删除引用明示：确认文案显示引用主机数 N（`ssh_delete_key_confirm` / 无引用 `ssh_delete_key_confirm_zero`）；引用主机逐条新版本（`key_uuid=null`、`auth_method=key` 不变）+ 钥墓碑单事务；故障回滚。
- 截图：`keyvault-empty-en-360dp.png`、`keyvault-list-en-360dp.png`、`keyvault-detail-en-360dp.png`（详情为独立 AlertDialog 窗口，截图为 base + scrim + dialog 合成）。

### [A-6] 三语与无硬编码

- 三语 `values` / `values-zh` / `values-b+zh+Hant` 键集合一致，`checkTranslations` 绿。
- `grep -rn 'Text("' feature/ssh/src/main/java app/src/main/java/com/justnpcx/starveil/ui/HubScreen.kt` → 无匹配（界面文案全部走 `stringResource`；唯一例外为测试/搜索清空钮原 "×" 已改为图标 + `ssh_search_clear`）。
- zh-Hant 截图抽查：`host-list-zh-Hant-360dp.png`（`最近連線 · 1 台`、`工作 · 1 台`、`金鑰庫 · 1 把`）、`host-edit-zh-Hant-360dp.png`。

## 2. 设计裁定与实现偏差记录

1. **`SshStore` 墓碑计数**：初版 `writeTombstone` 未计入 `recordChange`，导致 0 主机删组/删钥时 `commitTxn` 提前返回、lamport/pending/local_change_counter 不落库；已改为墓碑内计 1 次变更，删主机/清指纹去掉重复计数。测试覆盖。
2. **密码开关联动顺序**：修正为「同步开先连带保存开；保存关再关同步意图与 effective」，避免非法组合被静默改写导致版本 hash 误判。
3. **故障注入钩子**：`SshStore` 新增 `deleteGroup:before-commit`、`deleteKey:before-commit`、`clearKnownHosts:before-commit`（均在事务内），与既有 `deleteHost:after-host-tombstone` 一起用于回滚测试。
4. **Robolectric 弹层文本输入框不 idle**：`AlertDialog` 内含 `BasicTextField` 时 Compose 永不 idle（既有 `BControlBarTest` 同因）。因此「新建分组」「生成密钥」弹层测试只断言 `ShadowDialog.getLatestDialog()` 出现；弹层内校验/回调逻辑由 `SshStoreTest` 覆盖。测试在 `performClick()` 之后才关闭 `autoAdvance`。
5. **新建分组入口位置**：置于列表滚动列 `when` 块之外，空态与搜索空态也可见（`ssh-new-group`）。
6. **搜索清空钮**：由硬编码 `Text("×")` 改为 `StarveilIcons.Close` 图标 + 44dp 触达容器 + 三语文案 `ssh_search_clear`。
7. **token 化**：新增 `StarveilSpacing.hubIconBed/hubIconBedCorner/ssh*`、`StarveilPalette.iconBedBg/iconBedInk/errInk`、`StarveilShapes.hubIconBed/sshCard/sshButton/sshDialog/sshSearch/sshSegmentContainer/sshSegmentThumb`；`StarveilCard` 新增可选 `shape` 参数；`uiTokenCheck` 绿（HubScreen 保持基线 4 处既有 raw dp，其余新文件 0）。
8. **英文复数**：`ssh_group_header="%1$s · %2$d hosts"` 在 N=1 时显示 "1 hosts"（截图可见）。任务书只要求计数带单位，保留该形式；如后续要求严格单复数可改 `plurals`。
9. **详情弹层截图**：`captureDialog` 以 `ShadowDialog.getLatestDialog()` 的 decor 合成到页面 + scrim，避免只截到背景页。
10. **既有 golden 图片**：全量测试会重写 `docs/recordings` 与 `docs/evidence/1.0.15` 下既有 PNG（含状态栏时钟等无关差异），已还原不提交；本段新增截图仅在 `docs/evidence/ssh/A/screenshots/`。

## 3. 验证命令与结果（本机实测）

```bash
cd /root/starveil-a
GOMAXPROCS=2 ./gradlew uiTokenCheck checkTranslations motionTokenCheck \
  :feature:ssh:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug \
  --no-daemon --console=plain
# BUILD SUCCESSFUL in 2m 54s
# :feature:ssh 单测 58 tests / 0 failures / 0 skipped
# :app 单测 65 tests / 0 failures / 0 skipped（含 SshHubFlagTest 5 项）

GOMAXPROCS=2 ./gradlew :app:lintDebug --no-daemon --console=plain
# BUILD SUCCESSFUL in 6m 42s

GOMAXPROCS=2 ./gradlew :feature:ssh:compileDebugAndroidTestKotlin --no-daemon --console=plain
# BUILD SUCCESSFUL（仅编译，未执行）

bash scripts/leak-scan.sh   # leak-scan: clean
grep -rn "fallbackToDestructiveMigration" feature/ssh app   # 空
grep -c "FOREIGN KEY" feature/ssh/schemas/com.justnpcx.starveil.feature.ssh.data.SshDatabase/1.json   # 0
```

- `:app:assembleDebug` 产物（本机 debug，含未 minify 的 spike 时代依赖差异，仅记录当前值）：
  - arm64-v8a 86,245,235 B；armeabi-v7a 86,328,539 B；x86_64 88,124,139 B。
  - 体积口径沿用 S0 门 3 基线（release R8，spike 压缩后 +1.72–1.78 MiB/ABI）；A 段未引入 sshlib/termlib 原生库，无新增 `.so`，B/C 段接库后按同口径复测。

## 4. 偏差 / 待办（如实声明）

- **[A-2] instrumented 建库/全表读写未执行**：本机无 `/dev/kvm`，无法起模拟器；测试已编译绿并入仓，待在模拟器/真机执行 `./gradlew :feature:ssh:connectedDebugAndroidTest` 后销账（不冒充已绿）。
- **[A-1] flag 关不创建 `starveil-ssh.db`**：已以源码静态断言 + 惰性注入链路证明；运行期文件系统落盘复核并入上述模拟器/真机执行项。
- 真机视觉复核（Hub 图标墨盒并排实拍、1.3/1.5 字体边界、深色/纯黑主题截图）待后续真机批次；本段以 Robolectric 像素测量与 360dp 截图为准。
- B/C 段未开工（C 仍受 S0b 手机真机 IME 矩阵红线门约束）。
- 编辑页「已信任指纹」清除的生物识别/设备凭据确认、历史保留与墓碑写入：页面与 `SshStore.clearKnownHosts` 已实现并有单测；真机凭据弹窗流程列真机待办。
- 编辑页 OSC 52 / 同步密码 effective 降级副行、连接语义（B 段）、同步四态（F/G 段）按任务书留后续段回验。

## 5. 截图清单（`docs/evidence/ssh/A/screenshots/`，18 张）

- Hub：`hub-flag-on-en-360dp.png`、`hub-flag-off-en-360dp.png`
- 主机列表：`host-list-en-360dp-1.0.png`、`host-list-en-360dp-1.3.png`、`host-list-search-flat-en.png`、`host-list-search-empty-en.png`、`host-list-empty-en-360dp.png`、`host-list-zh-Hant-360dp.png`
- 主机编辑：`host-edit-new-en-360dp-1.0.png`、`host-edit-new-en-360dp-1.3.png`、`host-edit-new-validation-en-360dp.png`、`host-edit-password-mismatch-en-360dp.png`、`host-edit-intent-only-en-360dp.png`、`host-edit-local-only-en-360dp.png`、`host-edit-zh-Hant-360dp.png`
- 密钥库：`keyvault-empty-en-360dp.png`、`keyvault-list-en-360dp.png`、`keyvault-detail-en-360dp.png`

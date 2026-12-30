# v1.0.23 A 段证据（H-2 真机验收 — Fire TV 可覆盖项）

- 基线 SHA：`e65b0bf634544cfc856502d285a00e3cdff953a4`（PR #219 合并后的 main）
- 分支：`feat/1.0.23-a`
- 证据目录：`docs/recordings/1.0.23-a-20261230/`
- 日期：2026-12-30（UTC/CST）
- 设备：Fire TV Stick 4K Max 2 代（`AFTKRT`，Android 11 / API 30，armeabi-v7a）
- 显示：`wm size 1080x2400` + `wm density 480`（360×800dp，3 px/dp），`font_scale=1.0`，zh-Hans，浅色主题（终端按设计为深色配色）
- 验证包：`com.justnpcx.starveil.spike`（1.0.22 / 10022，debug + `.spike` 后缀；不覆盖正式包 `com.justnpcx.starveil`）
- 本地 fixture：临时 sshd（2222 / 2223，`/tmp/starveil-j-sshd/`，合成测试账号，验后停止并清理）；tmux 会话 `starveil`
- 公开仓库脱敏：所有截图中局域网地址已重绘为 TEST-NET `192.0.2.218`；日志已替换为 `192.0.2.218`；不含真实节点/域名/密钥/凭据/构建机路径
- 验收口径：二值（过/不过/未执行）；未执行项写明原因与替代证据，不写成通过

## 1. 逐项验收与 H-2 映射

| 项 | H-2 # | 结论 | 证据 | 说明 |
| --- | --- | --- | --- | --- |
| A-1 终端完整帧（中文组合 + 键栏 + 候选栏共存、候选栏出现且键栏不被挤出/遮挡、上屏文本正确、终端可滚动） | #1 | **不过** | `a1-terminal-compose-1.0-zh-Hans-ltr-light.png`、`a1-terminal-committed-1.0-zh-Hans-ltr-light.png`、`a1-terminal-chinese-output-1.0-zh-Hans-ltr-light.png`、`a1-terminal-scroll-1.0-zh-Hans-ltr-light.png`、`tests.txt` | 中文组合态候选栏与键栏共存、键栏未被挤出/遮挡；终端可滚动；logcat 无 FATAL。**但上屏文本显示不正确**：CJK 宽字符在 compose overlay 与终端行中渲染为下划线占位（如 `____nihao`），`base64 -d` 输出中文与提交后的中文均显示为下划线/转义残片，远端 tmux 收到的字节与预期不一致（详见“新发现 1”，列入 B-1 必修 P1） |
| A-2 后台/锁屏保活（含 1 小时） | #3 | **过** | `a2-samples.txt`、`a2-terminal-resumed-1.0-zh-Hans-ltr-light.png` | 终端已连接并运行 tmux 后，2026-12-30T12:57:24Z 开始计时（12:57:38Z 回桌面，12:57:45Z 息屏），13:57:56Z 结束（约 60 分钟）。60 次采样（约每分钟 1 次）全部为 `state=device pid=10886 notif=1 tmux_clients=2`，进程未重启、前台通知在、远端 tmux 客户端保持 2 个；唤醒后恢复已连接终端，tmux 会话 `starveil` 完整保留 |
| A-3 KS 阻断预检与存量杀断 | #4 | **过** | `a3-ks-session-disconnected-1.0-zh-Hans-ltr-light.png`、`a3-ks-reconnect-dialog-1.0-zh-Hans-ltr-light.png`、`a3-ks-blocked-preflight-1.0-zh-Hans-ltr-light.png`、`a3-ks-reconnect-ui.txt`、`a3-ks-blocked-ui.txt` | KS 改为始终阻断时存量直连会话立即断开并显示明示横幅“因断网保护设为始终阻断，已立即断开。tmux 任务在服务器上保留。”；KS 阻断且代理未运行时重连先出现“重连条件已变化（关闭→始终阻断）”，继续后预检阻断“已阻断：没有直拨。”，sshd 日志行数 107→107（零拨号）；提供“开启代理后连接 / 改走跟随分流再连 / 取消” |
| A-4 指纹变更红色页 | #5 | **过** | `a4-hostkey-mismatch-1.0-zh-Hans-ltr-light.png`、`a4-hostkey-mismatch-ui.txt` | 本地 sshd 更换 host key 后重连进入红色页“主机指纹不一致，已阻断连接”，列出本机信任指纹与服务器新指纹；不自动信任；更新信任需“我已带外核实新指纹 + 新指纹后 4 位 + 验证设备凭据”三项全部完成。Fire TV 无设备凭据 Activity，未执行“更新信任”成功路径（B-2 平台限制）；恢复原 host key 后重连成功 |
| A-5 OSC 52 逐主机 | #6 | **过** | `a5-osc52-toggle-off-1.0-zh-Hans-ltr-light.png`、`a5-osc52-addhost-default-off-1.0-zh-Hans-ltr-light.png`、`a5-osc52-over-limit-1.0-zh-Hans-ltr-light.png`、`a5-osc52-ui.txt`、`tests.txt` | 设置页标明 OSC 52“仅本机生效”且默认关；新建主机默认关；Lab（开启）执行 OSC 52 写入显示“已复制到剪贴板（来自 Lab）”；写入 70000B 超过 64KiB/次上限显示“OSC 52 写入超限，已丢弃”；Lab2（默认关）执行同脚本无提示、未写入剪贴板；本地“复制可见屏/粘贴”仍走系统剪贴板，不受该开关影响。注：tmux 3.5a 默认 `set-clipboard external` 会吞掉 OSC 52，需 `set -g set-clipboard on` 或关闭主机 tmux（见新发现 2） |
| A-6 WebDAV 同步 | #7 | **未执行** | `docs/evidence/ssh/G/evidence.md`（G 段 50 例 + Fire TV 配置/http 拒绝/不可达/文案实测）；`tests.txt`（Webdav*/SshSync* 在本段 169 例中通过） | **未执行原因**：无受信任的 https WebDAV 测试服务；应用按设计拒绝自签证书与 http 降级，任务书禁止绕过。未用 http/自签降级冒充。既有 G 段证据覆盖：Fire TV 配置保存（真实 SQLCipher/Keystore）、http 拒绝、Test connection 不可达、Sync now 需先设口令、Auto sync 默认关/文案；完整同步/合并/暂停/恢复/吊销由 Robolectric 单测覆盖 |
| A-7 Argon2 解锁耗时 | #9 | **过** | `a7-argon2-timing.txt`、`tests.txt` | Fire TV 实测：创建同步口令 → 恢复密钥页约 7.9–10.9 s；立即锁定 → 口令解锁 → 已就绪 7069 ms；logcat 无 FATAL/ANR（app pid 10886）。与 F 段 Fire TV 实测 setupMs=12389 / importMs=8196 量级一致。64MiB/t3/p1 属安全规格，本段不改参数 |
| A-8 三输入法红线格 | #2 | **不过** | `a1-terminal-compose-1.0-zh-Hans-ltr-light.png`、`a1-terminal-committed-1.0-zh-Hans-ltr-light.png`、`a1-terminal-chinese-output-1.0-zh-Hans-ltr-light.png`、`tests.txt` | Fire TV 搜狗输入法（11.36）在 A-1 实测中文组合、候选栏与键栏共存、提交与滚动；但上屏/终端 CJK 显示为下划线占位且远端字节与预期不一致，红线格“上屏文本正确”不满足，故整体判**不过**（缺陷见新发现 1，B-1 必修 P1）。FireTVIME 未单独逐格执行（A-1 使用搜狗）；百度输入法 / vivo 真机矩阵按既定 Fire TV 设备规则**未执行** |

## 2. 截图索引

| 文件 | 面 | 状态 | fontScale | locale | 方向 | 主题 |
| --- | --- | --- | --- | --- | --- | --- |
| `a1-terminal-compose-1.0-zh-Hans-ltr-light.png` | SSH 终端 | 中文组合 + 候选栏 + 键栏共存（显示缺陷） | 1.0 | zh-Hans | ltr | light |
| `a1-terminal-committed-1.0-zh-Hans-ltr-light.png` | SSH 终端 | 中文提交后（显示缺陷） | 1.0 | zh-Hans | ltr | light |
| `a1-terminal-chinese-output-1.0-zh-Hans-ltr-light.png` | SSH 终端 | base64 中文输出（显示缺陷） | 1.0 | zh-Hans | ltr | light |
| `a1-terminal-scroll-1.0-zh-Hans-ltr-light.png` | SSH 终端 | 上滑滚动 | 1.0 | zh-Hans | ltr | light |
| `a2-terminal-resumed-1.0-zh-Hans-ltr-light.png` | SSH 终端 | 后台/待机恢复后 | 1.0 | zh-Hans | ltr | light |
| `a3-ks-session-disconnected-1.0-zh-Hans-ltr-light.png` | SSH 终端 | KS 开启后存量会话断开横幅 | 1.0 | zh-Hans | ltr | light |
| `a3-ks-reconnect-dialog-1.0-zh-Hans-ltr-light.png` | SSH 终端 | 重连条件已变化（关闭→始终阻断） | 1.0 | zh-Hans | ltr | light |
| `a3-ks-blocked-preflight-1.0-zh-Hans-ltr-light.png` | SSH 终端 | KS 预检阻断“已阻断：没有直拨。” | 1.0 | zh-Hans | ltr | light |
| `a4-hostkey-mismatch-1.0-zh-Hans-ltr-light.png` | SSH 终端 | HostKeyMismatch 红色页 | 1.0 | zh-Hans | ltr | light |
| `a5-osc52-toggle-off-1.0-zh-Hans-ltr-light.png` | 终端设置 | OSC 52 仅本机生效、默认关 | 1.0 | zh-Hans | ltr | light |
| `a5-osc52-addhost-default-off-1.0-zh-Hans-ltr-light.png` | 主机编辑 | 新主机 OSC 52 默认关 | 1.0 | zh-Hans | ltr | light |
| `a5-osc52-over-limit-1.0-zh-Hans-ltr-light.png` | SSH 终端 | OSC 52 超限提示 | 1.0 | zh-Hans | ltr | light |

说明：截图默认 zh-Hans + 浅色；终端按设计为深色终端配色。Fire TV 上 1.0/1.3/1.5/2.0 大字号与 en/zh-Hant/深色/纯黑/RTL 面由既有 G/D 段 Robolectric 像素与帧测试覆盖，本段为真机交互验收，不重复截取全部组合。

## 3. 测试与静态检查

- 定向单测/Robolectric：`feature:ssh` 23 个测试类共 **169 例，通过 169，失败 0，错误 0，跳过 0**，BUILD SUCCESSFUL（1m 36s）。命令与类名见 `tests.txt`。
- 静态检查：`scripts/leak-scan.sh` → `leak-scan: clean`；`scripts/design-ratchet.py` → `design-ratchet: 8 rule(s), 0 violations`。
- 本段仅新增证据文档与截图，未改生产源码/资源/依赖/内核/订阅/协议。

## 4. 自决与新发现

### 4.1 自决记录

1. **A-6 记“未执行”**：无受信任 https WebDAV 测试服务，禁止用 http/自签降级；以 G 段既有证据 + 本段定向测试（Webdav*/SshSync* 全部通过）作为替代证据，不宣称真机全流程通过。
2. **A-4 只验证红色页与不自动信任**：Fire TV 无 `CONFIRM_DEVICE_CREDENTIAL` 可解析 Activity，“更新信任”成功路径留 B-2 平台限制；恢复原 host key 后复测可正常重连，未改动信任数据。
3. **截图脱敏重绘**：Fire TV 截图中的测试主机局域网地址统一重绘为 TEST-NET `192.0.2.218`；不提交包含临时测试私钥/恢复密钥的截图（如含私钥输出的起始画面改用干净终端画面或不入仓）。
4. **OSC 52 验证环境**：tmux 3.5a 默认 `set-clipboard external` 会吞掉远端 OSC 52；测试中在服务器 tmux 执行 `set -g set-clipboard on`（或关闭该主机 tmux）以让 OSC 52 到达 App，属 tmux 行为，不改 App 策略。

### 4.2 新发现

1. **终端 CJK 宽字符渲染缺陷（P1，B-1 必修）**：Fire TV 上搜狗拼音组合/提交后，compose overlay 与终端行把 CJK 字符显示为下划线占位（`____nihao`）；`echo 5L2g5aW9|base64 -d` 的中文输出也显示为下划线/转义残片；远端 tmux 收到的字节与预期不一致。候选栏/键栏共存与滚动正常，但“上屏文本正确”不满足，故 A-1 判“不过”。
2. **tmux 默认 `set-clipboard external` 吞 OSC 52**：真实主机 tmux 3.5a 默认设置下，远端 OSC 52 不会到达 App（无提示）；`set -g set-clipboard on` 或关闭 tmux 后正常。建议在帮助/同步说明中提示该 tmux 设置（不改变 App 逐主机开关与策略）。
3. **Argon2id 在 Fire TV 约 7–11 s**：64MiB/t3/p1 解锁/创建耗时明显高于手机，但无 ANR/FATAL；属安全参数规格，本段不改，记录为观察项。
4. **Fire TV 无设备凭据 Activity**：HostKeyMismatch 更新信任需设备凭据验证，Fire TV 无法完成该步（B-2 已知平台限制）。
5. **uiautomator 工具自身崩溃**：轮询期间出现一次 `uiautomator` 进程 NullPointerException（非应用进程），应用无 FATAL/ANR。

## 5. 未宣称/未执行

- A-6 WebDAV 真机全流程：未执行（无受信任 https 测试服务；禁止绕过证书校验）。
- A-4 “更新信任”成功路径：Fire TV 无设备凭据 Activity，未执行（红色页阻断与不自动信任已验证）。
- A-8 百度输入法 / vivo 真机矩阵：未执行（用户既定 Fire TV 设备规则；Fire TV 仅覆盖 FireTVIME / 搜狗）。
- 大字号 1.3/1.5/2.0、en/zh-Hant/深色/纯黑/RTL 真机截图：本段未逐面截取，由既有 G/D 段 Robolectric 证据覆盖。

## 6. 清理记录

- **Fire TV**：
  - 卸载验证包 `com.justnpcx.starveil.spike`（`pm uninstall` 返回 `Success`）；确认正式包 `com.justnpcx.starveil` 保留为 1.0.21 / 10021，未被 `.spike` 覆盖。
  - 输入法恢复：启用并设默认 `com.amazon.tv.ime/.FireTVIME`；当前 `enabled_input_methods` 为搜狗 + FireTVIME。
  - 显示与字号恢复：执行 `wm size reset`、`wm density reset`，当前物理 3840×2160 / 默认 1920×1080、density 320、`font_scale=1.0`。
  - 删除本段设备临时文件 `/sdcard/s.png`、`/sdcard/ui.xml`（设备上既有的 H/C 段遗留文件未动）。
- **本机**：
  - 终止临时 sshd 监听 2222 / 2223（后台任务已停止，端口无监听），删除 `/tmp/starveil-j-sshd/` fixture 目录。
  - 删除本段临时脚本/缓存：`/tmp/osc52_*.sh`、`/tmp/argon`、`/tmp/san_test*`、`/tmp/sanitize_a.py`、`/tmp/a2_*`、`/tmp/a*.png`、`/tmp/chk_a*`、`/tmp/crop_a*`、`/tmp/ui.xml`、`/tmp/recovery_ui.xml`、`/tmp/starveil-1.0.22-spike-armeabi-v7a.apk`、`/tmp/starveil-1.0.23-task.md`。
  - tmux `set-clipboard` 保持 `external`（默认）。
- **保留项**：本地测试账号 `svtest` 沿用既有账号未删除；Fire TV `/sdcard` 上 H/C 段遗留的 `h*.xml` / png 等未动（非本段产物）。

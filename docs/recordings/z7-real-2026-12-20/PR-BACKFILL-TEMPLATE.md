<!-- 复制本模板到 PR #138 评论，按实际结果填写；未执行写「未执行」并说明原因。 -->

## Z7 真机补测记录（2026-12-20）

### 环境

| 项 | 值 |
|---|---|
| 设备型号 / Android / API | 例：AFTKRT / Android 11 / 30 |
| 测试 commit | `c62e3976`（或后续 head） |
| APK 路径 + sha256 | `app-arm64-v8a-debug.apk` / `<sha256>` |
| 日期 / 执行人 | `2026-12-20` / `<name>` |
| 订阅测试源 | 自建测试订阅（已脱敏，无真实节点信息） |

### §6 订阅刷新（三入口 + 同类引用）

| 检查项 | 结果 | 证据 |
|---|---|---|
| 入口 1：首页刷新钮 → 选中同身份节点、订阅行保持订阅态、名/pill 不变 | ✅/❌/未执行 | `logs/refresh-entry1-home.log` |
| 入口 2：节点页组刷新 → 同上 | ✅/❌/未执行 | `logs/refresh-entry2-nodes.log` |
| 入口 3：6h Worker（jobscheduler 手动触发）→ 同上 | ✅/❌/未执行 | `logs/refresh-entry3-worker.log` |
| 重启 App 后选中仍在、未翻手动 | ✅/❌/未执行 | `screenshots/…` |
| 场景 Node 目标重映射 / 消失置 null + 日志 | ✅/❌/未执行 | `logs/refresh-vanish.log` |
| 收藏星标 / Favorites 筛选 / 延迟 pill / 国家旗保留 | ✅/❌/未执行 | `screenshots/…` |
| 健康曲线不断（样本迁新 id） | ✅/❌/未执行 | `screenshots/…` |
| 分应用 Node 路由重映射 / 消失回落默认 + 日志 | ✅/❌/未执行 | `logs/refresh-vanish.log` |
| 身份消失：选中目标回退整组 `fallback=group:<id>` | ✅/❌/未执行 | `logs/refresh-vanish.log` |

### Z7 视觉与交互

| 检查项 | 结果 | 证据 |
|---|---|---|
| 360×800 零滚动、面板完整、底栏不切 | ✅/❌/未执行 | `screenshots/…` |
| 浅色已连接 / 未连接 / 连接中 三态 y 不跳 | ✅/❌/未执行 | `screenshots/01..03` |
| 手动态来源行与改前对版、六线 14/62/164/178/226/314 | ✅/❌/未执行 | `screenshots/04` |
| 60 字长节点名中段省略保尾、完整 IPv6 自适应不与速率重叠 | ✅/❌/未执行 | `screenshots/05` |
| 深色 + 纯黑 + 字体 1.3 | ✅/❌/未执行 | `screenshots/06` 等 |
| 四页标题 28 Bold / x=16 / 56dp 一致、首页无品牌字标 | ✅/❌/未执行 | `screenshots/07-four-titles.png` |
| 高屏 920：面板→底栏 ≤64、余量进环区、20/28/面板 232 不变 | ✅/❌/未执行 | `screenshots/08-home-tall-920.png` |
| 空载无弧（<1 KB/s 死区） | ✅/❌/未执行 | `screenshots/09-home-idle-no-arc.png` |
| 刷新钮 / 延迟 pill / 编辑铅笔 ≥48×48 可点 | ✅/❌/未执行 | `screenshots/…` + 点按记录 |
| 减动效开：呼吸定格、弧跳变、连接中不旋转；关：恢复 | ✅/❌/未执行 | `video/reduced-motion-on.mp4`、`-off.mp4` |

### 回归

| 检查项 | 结果 | 证据 |
|---|---|---|
| 七协议各连一节点通流量（VMess/VLESS/Trojan/SS/Hysteria2/TUIC/WireGuard） | ✅/❌/未执行 | `logs/regression-*.log` |
| WG 纯 IPv6 节点可用 | ✅/❌/未执行 | `logs/regression-*.log` |
| 断连重连正常 | ✅/❌/未执行 | `logs/regression-network-switch.log` |
| Wi-Fi↔移动数据切换隧道不掉（PR #136 不回退） | ✅/❌/未执行 | `logs/regression-network-switch.log` |
| 测速 / 历史切换正常 | ✅/❌/未执行 | `screenshots/…` |

### 失败项 / 阻塞

| 项 | 现象 | logcat 关键字 | 后续 |
|---|---|---|---|
| — | — | — | — |

### 结论

- [ ] 全部真机项通过
- [ ] 存在失败项，已开修复提交到 `feat/home-z7`
- 备注（未执行原因/环境限制）：

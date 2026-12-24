# 1.0.13 E 段 — Release 1.0.13（版本号 / 变更日志 / README 同步 / 最终状态复验）

基线：main `f1baf6a7`（PR #171 D 段合并后），分支 `feat/1.0.13-e`，日期 2026-12-25。

## 发布改动

- `app/build.gradle.kts:37`：`appVersionName` `1.0.12` → `1.0.13`。
  - 推导 `appVersionCode = 1*10000 + 0*100 + 13 = 10013`；已核对生成的
    `app/build/generated/source/buildConfig/debug/com/justnpcx/starveil/BuildConfig.java`：
    `VERSION_NAME = "1.0.13"`、`VERSION_CODE = 10013`（与期望 10013 一致）。
- `CHANGELOG.md`：`## [Unreleased]` 改为 `## [1.0.13] — 2026-12-25`，记录
  R-01（A）、R-02/R-03/R-04（B）、R-05/R-06（C）、R-07/R-08/R-09（D）全部九项；
  保留空 `## [Unreleased]` 段。
- README / About 版本同步核对：
  - `README.md:22`：`当前版本：1.0.11` → `1.0.13`（1.0.12 发布时漏更，本次一并同步）。
  - `README.en.md:22`：`Current release: 1.0.11` → `1.0.13`。
  - About 页版本来自 `BuildConfig.VERSION_NAME`（`AboutScreen.kt:138`），无硬编码版本；
    随 versionName 自动显示 `1.0.13`。
  - 全仓其余 `1.0.11` 命中均为注释（历史几何说明），不涉版本展示。
- 中间段（A–D）保持 versionName 1.0.12 已按任务书声明；E 段统一升 1.0.13。

## 最终状态复验（1.0.13 最终代码，合并前）

在最终 main 状态（含 A/B/C/D 全部改动）重新执行相关测试与截图（Robolectric
sdk 34，360dp×800dp xxhdpi）：

| 项 | 测试类（结果） | 截图/证据 | 最终状态结论 |
| --- | --- | --- | --- |
| A：四档 fontScale × 五态 Logs（B 改 Shell/Chip 后重拍） | `feature:logs` `LogsLayoutTest` 4/4 通过 | `docs/recordings/1.0.13-a-2026-12-24/a-logs-*`（4×5 + 1 dark） | 重拍后与已提交 A 证据逐字节一致（`git status` 无 PNG 改动） |
| B2：顶栏 6 页 × 1.0/1.3/1.5/2.0 | `app` `StarveilTopBarTest` 1/1 通过（24 fixture） | `docs/recordings/1.0.13-b-2026-12-24/b2-topbar-*`（24 张） | 重拍后逐字节一致 |
| B3a：Connections 筛选 chips | `feature:settings` `ConnectionsFiltersLayoutTest` 3/3 通过 | `docs/recordings/1.0.13-b-2026-12-24/b3a-*`（4 张） | 重拍后逐字节一致 |
| C：记法展示全集（已配置 / RuleRow / 自建 / 预览 / 确认框 / 锁定行 / 脚注） | `feature:rules` `RtlNotationTest` 8/8 通过 | `docs/recordings/1.0.13-c-2026-12-24/c1-*`、`c2-back-ruleeditor-*` | 复验通过；`c1-custom-ltr.png` / `c1-custom-rtl.png` 因 R-08 switch clip 更新（见下） |
| D R-07：pure-black 大字号 | `feature:settings` `PureBlackRowLargeFontTest` 3/3 通过 | `docs/recordings/1.0.13-d-2026-12-24/d-r07-*`（9 张） | 重拍后逐字节一致 |
| D R-08：switch ripple 形状/焦点 | `core:ui` `SwitchRippleShapeTest` 1/1 通过 | `d-r08-switch-focus-dark.png` | 重拍后逐字节一致 |
| D R-09：fallback 合并文案 | `feature:rules` `FallbackScreenDTest` 6/6 通过 | `d-r09-fallback-*`（12 张） | 重拍后逐字节一致 |

### Golden 图像差异逐项审阅

- 最终状态复验只产生两处 PNG 字节差异：`docs/recordings/1.0.13-c-2026-12-24/c1-custom-ltr.png`
  与 `c1-custom-rtl.png`。
- 差异范围：LTR 为 x=840..995、RTL 为 x=84..239（52dp 宽），y=42..858，共 1765 px，
  即列表每行右侧/左侧的 `StarveilSwitch` 列；最大通道差 60。原因：D 段 R-08 给
  switch 加 `.clip(StarveilSwitchShape)` 后胶囊边缘/阴影抗锯齿像素变化；记法文本、
  LRI/PDI 顺序、首尾星与箭头区域像素零变化。
- 已按任务书逐项审阅后保留这两张更新（最终状态证据），其余 A/B/C/D 证据均未盲改。

### 约束检查

- `uiTokenCheck`、`motionTokenCheck`（47 文件）、`checkTranslations`（10 modules，
  1187 strings，D 段删 3 加 1 后计数）全部通过。
- 无新增字符串；三语资源与 1.0.13 代码一致。

## 待发布后核对（tag/Release，不在本 PR 提交内）

- 合并本 PR 后确认 main HEAD 的 `build` check 绿；在该 HEAD 打轻量 tag `v1.0.13`；
  等 Release workflow 完成，核对 3 个 ABI APK + `SHA256SUMS` 资产，并验证 APK 内
  `versionName=1.0.13` / `versionCode=10013`；结果记入交付报告。任何 workflow
  失败直接停止上报，不绕过。

## 真机声明（Release ≠ 真机验收）

本版本发布为构建/自动化验收；以下真机项仍待实体设备验证，本段无可用真机：
- A 大字号 Logs（1.5/2.0 实际系统字体）与 B2 顶栏大字号真实渲染；
- C RTL 记法/方向图标真实设备布局与 TalkBack 朗读；
- D R-07 系统大字号纯黑行、R-08 真机按压 ripple（Robolectric 未栅格化，已按替代条款声明）、R-09 RTL 真机呈现。

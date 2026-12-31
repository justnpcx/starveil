# v1.0.23 E 段证据（文档与发布准备）

- 基线 SHA：`75785dfe0837caa2f87d8fb589f489a96699371a`（PR #223 合并后的 main）
- 分支：`feat/1.0.23-e`
- 证据目录：`docs/recordings/1.0.23-e-20261231/`
- 日期：2026-12-31

## E-1 版本号

- `app/build.gradle.kts`：`appVersionName = "1.0.23"`，派生 `appVersionCode = 10023`（minor/patch < 100）。

## E-2 CHANGELOG

- `CHANGELOG.md` 新增 `## [1.0.23] — 2026-12-31`，记录 Ed25519 PKCS#8 导入修复、SSH 终端 CJK/IME 输入与渲染修复、SSH 测试夹具修复，以及 H-2 A 段复核结论与未执行项。

## E-3 Release notes

- 新增 `docs/release-notes/v1.0.23.md`，简体中文 / 繁體中文 / English 三语齐全，与 CHANGELOG 一致，无原型/一期/二期字样。

## E-4 README

- `README.md`：当前版本行更新为 `1.0.23`。
- `README.en.md`：Current release 行更新为 `1.0.23`。
- 未改动截图资产；About/许可/归属无变更。

## E-5 验证文档与清单

- `docs/11-device-verification.md` 追加 `v1.0.23 发布核验与 H-2 复核 — 2026-12-31` 节，写明 H-2 A 段复核结论、未执行项与正式包核验待 F 段回填。
- `docs/32-release-checklist-1.0.23.md` 勾选已完成项并注明证据路径；发版与发版后回填项保持未勾选，由 F 段完成。

## E-6 扫描结果

- `scripts/leak-scan.sh`：`leak-scan: clean`
- `scripts/design-ratchet.py`：`design-ratchet: 8 rule(s), 0 violations`
- `scripts/design-ratchet.test.py`：`Ran 18 tests ... OK`
- `./gradlew checkTranslations uiTokenCheck motionTokenCheck --no-daemon --max-workers=1`：`BUILD SUCCESSFUL`；`checkTranslations: 12 modules, 2296 strings, all translated`；`uiTokenCheck: 0 files with raw dp (must be 0); no literal colours`；`motionTokenCheck: 131 files, all animations use Motion`
- 源码/资源/本版 release notes/README 扫描无「原型 / 一期 / 二期 / phase one / phase 1 / later segment / 后续段」残留（历史 CHANGELOG 条目与任务书原文除外）。
- 无真实节点/凭据/局域网 IP/构建机绝对路径写入公开仓库。
- main 基线 CI：Build run `52855245512`（commit `75785dfe`）success，覆盖 Translations / Leak scan / Design tokens / Design ratchet / Ratchet fixture tests / Motion tokens / Assemble debug / Unit tests / CI watcher tests / Lint。

## 未执行 / 待发版后回填

- 正式 Release APK 真机安装核验、三 ABI 资产校验与发版记录：按任务书 F 段执行并在独立回填 PR 中更新。
- `arm64-v8a` / `x86_64` 真机安装与 16KB 页设备安装：无设备，保持未执行。

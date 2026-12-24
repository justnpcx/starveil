# 1.0.12 D 段证据 — 自建规则通配符记法

基线：C 段合并后（main `77d98da2`，分支 `feat/1.0.12-d` 基于 C 提交 `4b54ed81`）。
真机：Fire TV Stick 4K Max 二代（192.168.50.118:5555，Fire OS / Android 11，1920×1080 @ 320dpi，en-US），
安装 D 段 `app-armeabi-v7a-debug.apk`；取证完已恢复 IME、卸载应用、清理 `/sdcard` 临时文件。

## 改动清单

- `core/model/.../RuleNotation.kt`（新增纯函数）：
  - 显示映射 `RuleMatcher.notation()` / `ruleNotation(kind, value)`：`DOMAIN_SUFFIX → *.value`、`DOMAIN → value`、
    `DOMAIN_KEYWORD → *value*`、`IP_CIDR → value`。不新增 kind、不加类型前缀；存储 `encode()` 不变。
  - 剥离 `stripRuleInput(kind, raw)`：先 trim；DOMAIN/SUFFIX 剥一层首 `*.`（纯星值 `*`/`*.`/`**` 归一为空）；
    DOMAIN 同样剥首 `*.` 但 kind 不变；DOMAIN_KEYWORD 剥一层首尾 `*`（`**a**`→`*a*`，内嵌星保留，keyword 不小写）；
    IP_CIDR 不剥（手打星留待校验拒绝）。
  - 归一化 `normalizeRuleInput`：剥离后仅域名类转小写。
  - 校验 `validateRuleInput`：空 → REQUIRED（覆盖 `*`/`*.`/`**` 孤星「必填等价」）；域名类 `ruleHostValid`、CIDR `ruleCidrValid`
    （校验器由 `RuleEditorScreen` 迁入 core/model，编辑器复用）。
  - 预览 `ruleInputPreview(kind, raw)`：归一化后记法串（含小写），空值返回 null。
  - `notationEllipsis(text, maxCodePoints)`：记法专用中段省略，保首星（`*.` 或 `*`）+ 至少 3 字符头 + 至少 3 字符尾；
    预算 < 6 时退化为平衡头尾（仍保首星）。
  - `formatRuleHits(hits)`：按当前 Locale 千分位分组。
- `feature/rules/.../RulesSecondaryScreens.kt`：
  - `RuleRow` 主行只显记法串（`MiddleEllipsisText` + `notationEllipsis`）；副行仅「动作 · N 次」（`formatRuleHits`，0 次照显）；
    序号 `#N` 保留；删除「域名后缀: 」长串与类型词。
  - 读屏：行 `contentDescription` = `类型: 值 · 动作 · N 次`（`kindLabel` 保留给读屏与编辑页）；标题/副行 `clearAndSetSemantics {}`
    避免重复朗读；TalkBack 自定义动作不变。
  - 删除确认框文字 = 记法串；「查看全名」对话框 = 类型 + 值全文 + 副行。
  - 已配置清单自建行 = 记法串 + ` → ` + 动作。
  - 自建规则页脚注 `*. 含本域`（三语 key `rules_notation_footnote`）。
- `feature/rules/.../RuleEditorScreen.kt`：
  - 管线 trim → 剥离 → 校验 → 小写（域名类）→ 保存；保存值走 `normalizeRuleInput`；校验走 `validateRuleInput`。
  - 值输入框下方预览行 `Preview: <记法>`（`rules_notation_preview`，随 kind/value 实时变，空/纯星不显；含小写）。
  - 脏检查：编辑时比剥离归一后的值；新建时以剥离后非空为准。
- `feature/rules/src/main/res/values*/strings.xml`（三语）：`rules_hits_suffix` 改 `%1$s` 字符串参数；新增
  `rules_notation_footnote`、`rules_notation_preview`（三语非空、非英文复制）。
- 测试：`core/model/.../RuleNotationTest.kt`（映射/剥离逐 kind 边界/归一化/校验/预览/省略/千分位 8 个用例）；
  `feature/rules/.../RulesScreensCaptureTest.kt` 样例加入长域名并新增 360dp 截断截图用例。

## 验收逐项证据

- 四 kind 行 + 长域名：`d-rows-four-kinds-long.png`（真机 1080p：`*.example.com`、`*ads*`、`exact.test`、`10.0.0.0/24`、
  `*.very-long-subdomain-name-for-truncation-test.example.com`，副行 `Direct · 0 hits` 等，序号 #1–#5，脚注 `*. includes the domain itself`）。
- 长域名截断（360dp）：`d-custom-long-domain-360dp.png`（Robolectric zh-rCN w360dp：`*.very-long-subdo…ple.com`，
  首星与尾段保留，至少 3 字符头/尾；单测 `notationEllipsis` 断言长度/首星/头尾下限）。
- 编辑页预览随切换：`d-editor-preview-switch.mp4`（New rule：选 Domain keyword 输入 `ads` → `*ads*`；切 Domain suffix → `*.ads`；
  切 Domain → `ads`；切 IP CIDR → `ads`；随后取消并丢弃）；`d-editor-preview.png`（Domain suffix 输入 `example.com` →
  `Preview: *.example.com`，Direct 选中）。
- 读屏全句：`d-a11y-dump.xml`（uiautomator 语义树，五行 content-desc 分别为
  `Domain suffix: example.com · Direct · 0 hits`、`Domain keyword: ads · Block · 0 hits`、
  `Domain: exact.test · Proxy · 0 hits`、`IP CIDR: 10.0.0.0/24 · Proxy · 0 hits`、
  `Domain suffix: very-long-...example.com · Proxy · 0 hits`）。
- 确认框记法串：`d-confirm-notation.png`（长按 #5 → Delete → 确认框正文 `*.very-long-subdomain-name-for-truncation-test.example.com`）。
- 查看全名对话框类型+值全文：`d-fullname-dialog.png`（`Domain suffix: very-long-subdomain-name-for-truncation-test.example.com`，
  副行 `Proxy · 0 hits`）。
- 已配置清单同记法：`d-effective-notation.png`（YOUR RULES：`*.example.com → Direct`、`*ads* → Block`、`exact.test → Proxy`、
  `10.0.0.0/24 → Proxy`、`*.very-long-... → Proxy`）。
- 单测：`RuleNotationTest` 全绿（映射、剥离逐例、`*`/`*.`/`**` 必填等价、KEYWORD `*.`→`.`、`**a**` 一层、
  尾星拒绝、CIDR 手打星拒绝、预览含小写、省略保星保尾、千分位）。

## 声明

1. **`**a**` 预览边界**：按任务书「只剥一层」剥离后存 `*a*`；预览按「剥离后记法」再包一层星，显示为 `**a**`
   （任务书写作 `***a***`，应为把包裹层多计了一层）。已按「只剥一层 + 预览显剥离后记法」实现并单测钉死；如确需 `***a***`
   需改为预览不剥或双包，请裁定。
2. **360dp 截断截图用 Robolectric**：Fire TV 1080p 等效宽度 640dp，长域名整串可放下；360dp 口径的截断由
   `RulesScreensCaptureTest`（`zh-rCN-w360dp-h800dp-xxhdpi`）渲染取证，省略算法由 `RuleNotationTest` 单测。
3. **编辑页预览录屏在 Fire TV 上完成**：文本输入期间临时禁用 `com.amazon.tv.ime/.FireTVIME`，取证后已恢复；
   应用已卸载，`/sdcard` 临时文件已清。
4. **读屏全句**：Fire TV 未装 TalkBack 语音服务，以 uiautomator 语义树（`d-a11y-dump.xml`）验证行 contentDescription 全句。
5. **`hits` 千分位**：`formatRuleHits` 用 `NumberFormat.getIntegerInstance()` 按当前 Locale 分组；单测在 `Locale.US` 下断言
   `1,234` / `1,234,567`。

## 本地检查

- `checkTranslations`、`uiTokenCheck`、`motionTokenCheck`：通过。
- `:core:model:testDebugUnitTest`、`:feature:rules:testDebugUnitTest`：通过。
- 新增三语 key：`rules_notation_footnote`、`rules_notation_preview`；修改 `rules_hits_suffix` 参数类型 `%1$d`→`%1$s`（三语同步）。

# G evidence — README screenshots for 1.0.15

- Source commit (app code): `0662bd8b25a64fe2bead250801100d15f7e8d67c` (rescan freeze HEAD; tree identical to `cb186031`).
- Generator location: `docs/readme-screenshots/` (only `docs/`; no App/test source changes).
- Timing: after the A–E rescan PR was merged and before the F release PR; no F tag existed when these were captured.

## Reproduction (one command)

```bash
cd /root/starveil
GOMAXPROCS=2 ./gradlew --no-daemon --no-parallel \
  -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=768m" \
  --init-script docs/readme-screenshots/init.gradle \
  :app:testReleaseUnitTest --tests "com.justnpcx.starveil.readme.ReadmeScreenshotsTest"
```

- `docs/readme-screenshots/init.gradle` injects `docs/readme-screenshots/src` into `:app`'s **test** source set at run time and adds `androidx.compose.ui:ui-test-manifest:1.9.3` to `releaseImplementation` only for that invocation; normal builds and CI never compile these files or add that dependency.
- The **release** unit-test variant is used so `ConnectionsScreen` does not show the debug-only sample rows (`DebugConnections.extraRows`).
- The generator renders the real composables inside `StarveilShell` (real top bar, bottom dock, background wash) with `StarveilTheme` default mist-purple (`ThemeColor.DEFAULT`), `LocalAnimationsEnabled = false`, `TimeZone = Asia/Shanghai`, and a fixed demo clock `DEMO_NOW = 1_700_000_000_000` (2023-11-15 06:13:20 +08:00). DNS view model pins that clock through the module-internal constructor so "最近 HH:mm" is identical on every run.
- Output is `docs/screenshots/<name>.png` via `decorView.draw(Canvas(bitmap))` (no image editing, no compositing, no prototype HTML).

## Eight images

All: 1080×2400 px (360×800 dp @ density 3.0), PNG ARGB_8888, Chinese UI, default mist-purple light theme except `home-dark.png`, fixed demo status bar (9:41 + signal/Wi-Fi/battery drawn by `DemoStatusBar`, not cropped; total height stays 2400 px). Every file is under 800 KB.

| File | Page / route | State shown | Size (px) | Bytes | SHA-256 |
| --- | --- | --- | --- | --- | --- |
| `home.png` | Dashboard / `dashboard` | Connected (connected ring + "已连接"), node name row `Tokyo-01`, `317 ms`, bottom dock `首页` selected, light | 1080×2400 | 569430 | `490800fdc7b88715666d535ea50bdc69116e2515a8595ee22c8a2469ba36b4e3` |
| `home-dark.png` | Dashboard / `dashboard` | Same state as `home.png`, dark theme | 1080×2400 | 657482 | `fa592942720f3089caa63024781e776b5adc1fa6c8a83951a23961e5daada34b` |
| `nodes.png` | Profiles / `profiles` | Header + search/add/refresh; group capsule `全部 · 3 个节点`; segmented `手动 | 自动最快` (自动最快 selected); group header `订阅组 · 3 个节点 手动选择`; three complete node cards Tokyo-01 / Osaka-02 / Seoul-03 (VLESS, 180/240/300 ms) | 1080×2400 | 124768 | `4c28562d72f1da8df9ba3fc413d494eb1dd784fa7f6936f456c070ac32f815db` |
| `rules.png` | Rules / `rules` | Default scroll: routing mode card (绕过中国大陆 selected), rule-set card (版本 尚未安装, 去广告 switch off), More settings index card with unit-labelled counts (规则市场 2 个, 分应用路由 2 个, 已配置规则 12 条 visible; card continues below the fold) | 1080×2400 | 176618 | `03d6721d60e9a48b84f6af2e2cffd2bd6b85f8003c35a2ad72e09bd2ab9bd348` |
| `diagnostics.png` | Diagnostics / `ruletest` | Non-empty: query `baidu.com` (chip selected), result `直连`, matched `rule_set=geosite-cn`, doctor card with one issue row (电池优化已开启) and service check text, 复制自检报告 button | 1080×2400 | 208181 | `6d4ab7b20e9727f0e999508c3927e5258901d4c6fd321bd4be26d2424f29b5d9` |
| `connections.png` | Connections / `connections` | Non-empty: 进行中/全部 segmented, three filter chips, five demo connection rows (www.example.com, mail.example.org, cdn.example.net, intranet.example.cn, maps.example.org) with app package, outcome, node and bytes | 1080×2400 | 157532 | `a3b4e8a795718062768493f11569ee495d621f49f022df3f4e0e690a0f59ff95` |
| `dns.png` | DNS log / `dnslog` | 全部 selected (bold + underline) in the five plain-text views 全部/异常/最近/最常/最慢 (wider gap between 异常 and 最近), five domain groups (fast/dead/fail/slow/mid.example.com), top-bar ⋮ menu | 1080×2400 | 192519 | `db1f7ac83c490ae36a0da38e7721761d10f05adc7b2e1edc39de86c6a7819cab` |
| `more.png` | Hub / `hub` | Two entry cards: 诊断工具 (4 rows) and 功能与系统 (3 rows), dock `更多` selected | 1080×2400 | 202150 | `e0c8f820c31ec92a4fe468310f88c47880d4b29414fb7c00aa170d964a542d2c` |

## Old vs new hash reconciliation (baseline `d6e4b590` = 1.0.14)

All six existing files changed; the two new files are new paths. No old image was reused or renamed.

| File | Baseline (`d6e4b590`) SHA-256 | Baseline bytes | 1.0.15 SHA-256 | Changed? |
| --- | --- | --- | --- | --- |
| `home.png` | `06faad6935cc6985a38b49b97d110a268e37c1e7becf12f270d2c6009a5ee605` | 425446 | `490800fdc7b88715666d535ea50bdc69116e2515a8595ee22c8a2469ba36b4e3` | yes |
| `home-dark.png` | `904697c2fe814e632acd2f5b42c8a22bc5437cba2a58523a92f17fc6b9c1cd78` | 461853 | `fa592942720f3089caa63024781e776b5adc1fa6c8a83951a23961e5daada34b` | yes |
| `nodes.png` | `be25cc9c1b4ff6d46e7d2b90116679db17280fe9786bb35c5cea96ece5dbe246` | 242607 | `4c28562d72f1da8df9ba3fc413d494eb1dd784fa7f6936f456c070ac32f815db` | yes |
| `rules.png` | `5b30e5bd56ef9228f2f35e777675943552682954c91a79ef2d75efbd12e7165d` | 195721 | `03d6721d60e9a48b84f6af2e2cffd2bd6b85f8003c35a2ad72e09bd2ab9bd348` | yes |
| `diagnostics.png` | `68824772810ddded3e0396bc23b4b8cc6235b4c52b0dc937e5b5ed04d016e1e1` | 191779 | `6d4ab7b20e9727f0e999508c3927e5258901d4c6fd321bd4be26d2424f29b5d9` | yes |
| `connections.png` | `e299c02a605b00dd12b537cd33557ebb4fca446b01077222217c71a1639178b6` | 101554 | `a3b4e8a795718062768493f11569ee495d621f49f022df3f4e0e690a0f59ff95` | yes |
| `dns.png` | — (new file) | — | `db1f7ac83c490ae36a0da38e7721761d10f05adc7b2e1edc39de86c6a7819cab` | new |
| `more.png` | — (new file) | — | `e0c8f820c31ec92a4fe468310f88c47880d4b29414fb7c00aa170d964a542d2c` | new |

## Caption ↔ visible elements

| File | README.md caption / alt | README.en.md caption / alt | Visible in the image |
| --- | --- | --- | --- |
| `home.png` | 首页：已连接的连接圆环、节点名 Tokyo-01 与 317 ms 延迟、底部导航栏 | Home: connected ring, node name Tokyo-01 with 317 ms latency, and the bottom navigation bar | 9:41 status bar, centered ring with power glyph + 已连接, `Tokyo-01` with diamonds and `317 ms`, dock 首页/节点/规则/更多 with 首页 selected, mist-purple wash |
| `nodes.png` | 节点：分组胶囊与手动/自动最快控件条，订阅组下三张节点卡 | Nodes: group capsule and manual/auto-fastest control bar, three node cards under the subscription group | 节点 title + search/+/refresh; left capsule `全部 · 3 个节点`; right joined segmented `手动` / `自动最快` (selected); group row `订阅组 · 3 个节点 手动选择`; three complete cards Tokyo-01/Osaka-02/Seoul-03 with VLESS and 180/240/300 ms |
| `rules.png` | 规则：路由模式、规则集与去广告开关，更多设置中的带单位计数 | Rules: routing mode, rule sets and ad blocking switch, plus unit-labelled counts under More settings | 规则 title; 模式 card (绕过中国大陆 selected, 全局代理, 全局直连); 规则集 card (版本 尚未安装, 检查更新, 去广告 off switch); 更多设置 card rows 规则市场 2 个 / 分应用路由 2 个 / 已配置规则 12 条; dock 规则 selected |
| `diagnostics.png` | 诊断自检：baidu.com 的直连结果与命中规则、诊断医生问题行与复制自检报告按钮 | Diagnostics: direct result and matched rule for baidu.com, doctor issue row and copy-report button | 诊断自检 title + back; input `baidu.com`; chips google.com/baidu.com/youtube.com (baidu.com selected); result 直连 with `rule_set=geosite-cn`; 诊断医生 card with 电池优化已开启 issue and 打开 action; 复制自检报告 button |
| `connections.png` | 连接明细：筛选条与五条演示连接（域名、应用包名、节点、流量） | Connections: filter bar and five demo connections (domain, app package, node, traffic) | 连接 title + 关闭全部; 进行中/全部 segmented; chips 应用: 全部 / 节点: 全部 / 规则: 全部; five rows www.example.com, mail.example.org, cdn.example.net, intranet.example.cn (direct), maps.example.org with package, outcome/node and byte counts |
| `dns.png` | DNS 日志：全部/异常/最近/最常/最慢五视图条与按域名分组的列表 | DNS log: five plain-text views (All/Anomaly/Recent/Most/Slowest) and a list grouped by domain | DNS 日志 title + back + ⋮; summary card 最近 1 小时 14 次查询 / 平均 219 ms; five tabs with 全部 bold/selected and wider gap before 最近; five domain groups fast/dead/fail/slow/mid.example.com with counts, slowest, 最近 06:13 and 失败 markers |
| `more.png` | 更多：诊断工具与功能与系统两张入口卡 | More: two cards for diagnostics tools and features & system | 更多 title; 诊断工具 card (诊断自检, 连接明细, 日志, 导出完整诊断包); 功能与系统 card (设置, 场景, 关于); dock 更多 selected |
| `home-dark.png` | 首页深色：与浅色同构图的已连接圆环与节点名行 | Home in dark theme: the same connected ring and node name row as the light capture | Same composition as `home.png` in dark theme (9:41 status bar, ring + 已连接, Tokyo-01, 317 ms, dock) |

## Quality gate

- All eight: 1080×2400 px, same scale (density 3.0), PNG, each < 800 KB (largest `home-dark.png` 657,482 B).
- No real status bar notifications/clock: generator draws a fixed demo status bar (9:41, signal, Wi-Fi, battery); not cropped.
- No keyboard, dialog, sheet, or menu overlays; no ellipsized page titles; no blank-fill page (`more.png` has empty space below the two cards because the page has only two cards, not a missing capture).
- `rules.png` was captured at the default scroll position (no programmatic scroll) so the top of the page is not cut mid-glyph; the counts are visible in the lower card.
- `dns.png` selected tab underline: layout width equals the selected label's ink width and height is 2 dp (asserted by `DnsLogCTest`); in rendered pixels the underline's bottom corners are clipped into an arc by the tab's capsule `visualRippleClip`. This is the 1.0.15 UI as merged; G does not modify App code, so the capture shows it as-is.

## Desensitization

- Nodes: `Tokyo-01` / `Osaka-02` / `Seoul-03`, servers `tokyo-01.example` / `osaka-02.example` / `seoul-03.example:443`, UUID `11111111-2222-3333-4444-555555555555` (synthetic).
- Subscription group: `订阅组`, URL `https://sub.example.com/demo` (not displayed).
- DNS hosts: `fast/dead/fail/slow/mid.example.com`; resolver string in fixture `223.5.5.5` (not rendered in the list).
- Connections: `www.example.com`, `mail.example.org`, `cdn.example.net`, `intranet.example.cn`, `maps.example.org`; destinations in `203.0.113.0/24` (TEST-NET-3); app packages `com.example.browser/mail/chat/notes/maps`.
- Diagnostics: query `baidu.com` with example chips `google.com`/`baidu.com`/`youtube.com`; exit address `203.0.113.42` (TEST-NET-3); rule sets `geosite-cn`, `geoip-cn`, `geosite-ads` from repo assets.
- No real node address, subscription domain, UUID, IP, DNS domain, package name, or subscription group name appears.

## Declarations / deviations

1. **`more.png` (G2 "含带单位计数与无边框开关")**: the 1.0.15 `HubScreen` has only two entry cards (4 + 3 rows) with no unit-labelled counts and no switches. Per the "页面已合并/改名则停报不张冠李戴" rule, the page is captured as-is; unit-labelled counts appear in `rules.png` and a borderless switch appears in `rules.png` (去广告). The "more page with counts/switch" item cannot be satisfied because those elements do not exist on this page in 1.0.15.
2. **`rules.png` (G1 "序号圆盘/其余流量只读卡")**: the custom-rule order discs and the read-only fallback card live in the secondary pages (`rules/custom` etc.), which have the 52 dp secondary top bar and no bottom dock; they cannot share a screen with the Rules tab. The screenshot shows the Rules tab with the unit-labelled counts index card; the discs/read-only card are not in frame.
3. **Status bar**: the 9:41 status bar is drawn in-composition by the generator (`DemoSupport.kt` `DemoStatusBar`), identical across all eight images; it is not a real-device status bar and not image editing.
4. **Release variant**: used to avoid debug-only connection rows; `ui-test-manifest` is added only via the init script.
5. **README.en.md** reuses the same Chinese-UI images; only captions/alts are translated (per supplement).
6. **Evidence location**: stored under `docs/readme-screenshots/evidence.md` (part of the new generator directory) so the PR diff stays within `docs/screenshots/`, `docs/readme-screenshots/`, `README.md`, `README.en.md`.

## README reference reconciliation

- `README.md`: 8 `<a href>` + 8 `<img src>` under `docs/screenshots/` (home, nodes, rules, diagnostics, dns, connections, more, home-dark), all 8 files exist; no broken links.
- `README.en.md`: same 8 references and files; only captions/alts translated.
- Old caption residuals: `1.0.2` = 0 occurrences in both files. `磁贴` = 0 occurrences in the screenshot sections; the only remaining match is the unrelated feature bullet `桌面小部件与快捷设置磁贴` in `README.md` (Quick Settings tile feature, not a screenshot caption).
- Version note: both READMEs say screenshots are from the **1.0.15** UI; the "当前版本 / Current release" line is still 1.0.14 (changed only by the F release PR).

## Diff scope (G5)

Only `docs/screenshots/` (6 replaced + 2 new PNGs), `docs/readme-screenshots/` (generator + init script + this evidence), `README.md`, and `README.en.md`. No App, feature, core, or test source changes.

## Real-device checklist addition (G6)

- Open the GitHub README page and check each of the 8 images against the 1.0.15 build on a real device: home light/dark connected ring + node row, nodes header controls and 3 node cards, rules mode/rule-set/counts, diagnostics self-test + doctor rows, connections filters + rows, DNS five-view bar + domain groups, more two cards; confirm the images match 1.0.15 and are not stale 1.0.14 captures.

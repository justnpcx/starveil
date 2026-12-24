# 1.0.12 F 段证据 — ui-ux P2 + 更多页图标一把尺

基线：E 段合并后 main `c2f4d9b5`（分支 `feat/1.0.12-f` 基于 E 合并提交）。
验证设备：Fire TV Stick 4K Max 二代（192.168.50.118:5555，Fire OS / Android 11，en-US）；
真机取证用 `wm size 1080x1920; wm density 480` 模拟 360dp×640dp 竖屏（fontScale 1.0），
取证完已恢复显示覆盖与 IME、卸载应用、清理 `/sdcard` 临时文件。

## F1 开关关态对比

- `core/ui/.../theme/Palette.kt`：新增独立 token `swOffEdge`（与 `disabled` 同值但独立，防语义耦合）：
  浅表 `#7A7A80`、深表 `#8E8E93`、纯黑表继承 `#8E8E93`；`Theme.kt` 增 `StarveilColors.swOffEdge` getter。
- `core/ui/.../components/StarveilSwitch.kt`：关态轨道不变（浅 `#E9E9EA` / 深 `#39393D`，苹果式灰轨定版），
  在轨道内侧画 1dp 内描边（`inset = stroke/2`，圆角半径同步内收，不骑边）；开态无描边；
  描边透明度由 `animateFloatAsState` 按 `Motion.standard(Motion.short)` 与轨道动画同步淡入/淡出（checked 1→0）；
  禁用态描边取轨道色（与 `disabled` 同色，实际不可见）；白球与阴影保留不变。
- 对比表（`ContrastTest` 实测输出，`swOffEdge` 对四底面）：

  | 模式 | card | bg | selBg | sunken |
  |---|---|---|---|---|
  | 浅（#7A7A80） | 4.27 | 3.82 | 3.77 | 3.53 |
  | 深（#8E8E93） | 5.22 | 5.74 | 4.37 | 4.63 |
  | 纯黑（#8E8E93） | 6.03 | 6.44 | 4.37 | 5.54 |

  （旧关态轨道 `#E9E9EA` 对白卡 1.21:1 不变，描边补足识别。）
- 测试：`ContrastTest` 新增 `the off switch edge clears the graphic threshold on every surface`
  （浅表四底面 ≥3.5、深/纯黑 ≥4.3；五主题 + 自定义最坏例对 card/selBg ≥3.0）并在 `report every measured ratio` 输出四底面；
  `Z13PaletteTest` 断言 `swOffEdge` 不随五主题变化且固定 `FF7A7A80` / `FF8E8E93`；
  `SwitchEdgeCaptureTest` 输出五主题 × 浅/深/纯黑截图。
- 证据：`f1-switch-{ink_blue,mist_purple,moss_green,clay,graphite}.png`（每张含 Light/Dark/Pure black 三行：
  开、关、关禁用、开禁用，可见关态内描边与白球阴影；禁用描边与轨道同色不可见）；对比表见上。

## F2 更多页图标（审计，不改代码）

- 结论：`HubRow` / `HubAboutRow` 已是 `sunken` 床 + `ink2` 字形，中性恒定，只随明暗表反转；
  全 App 审计未发现误染主题色的图标，本段不改代码。规则页索引无行图标（C 段，仅 chevron `ink2`）；
  站点锁定二级页 `LockBadge` 保留（`sunken` 圆床 + `ink2` 锁，不染）；索引页无图标范围声明。
- 图标审计表（`tint =` 全仓逐处）：

  | 面 / 位置 | 图标与色 | 染主题色？ | 理由 |
  |---|---|---|---|
  | 更多 HubScreen.kt:219/248/305/334 | 床 sunken + 字形 ink2 | 否 | 异质目录中性恒定，只随明暗反转 |
  | 关于 AboutScreen.kt:339/370 | ink2 | 否 | 中性 |
  | 顶栏 StarveilChrome.kt:123（默认 ink）、:166/:207 ink2；StarveilShell.kt:216 ink | ink/ink2 | 否 | 导航/搜索/清除中性 |
  | 规则索引 StarveilEntryRow.kt:127 | chevron ink2 | 否 | 无行图标（C 段），仅去向箭头 |
  | 规则二级页 LockBadge RulesSecondaryScreens.kt:911 | sunken 床 + ink2 | 否 | 站点锁定标记中性 |
  | 规则编辑器 RuleEditorScreen.kt:170 | ink | 否 | 返回/操作中性 |
  | 站点锁定选中勾 RulesSecondaryScreens.kt:1210 | accent | 是 | 选中信号层 |
  | 设置 SettingsScreen.kt:1153/1284 | onAccent（accentSolid 底上的勾） | 是（底） | 选中勾（信号层） |
  | 设置/列表 ThemeColorEditor.kt:148、ProfileEditorScreen.kt:223/967、ConnectionsScreen.kt:486、ScenesScreen.kt:500、HomeInfoSheet.kt:771、StarveilAutoRow.kt:63 | ink2 | 否 | 中性；色板勾 ThemeColorEditor.kt:95 为 Color.White（色块上的白勾） |
  | 节点徽（国家代码 32×30）与延迟 pill | 徽：中性；pill 语义色（ok/warn/err/selInk） | 否 | 语义色永不随主题（B2 不回退） |
  | 底栏 StarveilNavBar.kt:170 | 选中 ink / 未选 ink2 | 否 | 字形中性；短横线 :149 accent 染（信号层） |
  | 空态 EmptyState.kt:74 | ink2 | 否 | 中性 |
  | 菜单/操作行 ProfilesScreen.kt:2563（selInk / 破坏 err）、ChainProxySheet.kt:194（选中勾 selInk / 破坏 err）、NodePickerSheet.kt:296（管理行 selInk）、AddPanel.kt:156（瓷砖 selInk）、:208（展开 selInk）、:231/:275 ink2 | selInk / err / ink2 | 链接/选中层染，破坏 err，其余否 | 链接与展开/选中为信号层；err 为语义色 |
  | 收藏星 NodeRow.kt:182 | 收藏 accent / 未收藏 ink2 | 是（收藏态） | 收藏星（信号层） |
  | 开关 StarveilSwitch.kt | 开轨 accentSolid；关轨 swOff + swOffEdge；球白 | 是（开轨） | 开关信号层；关态/描边中性 |
  | 过滤器 ProfilesScreen.kt:2317 | 激活 accent / 未激活 ink2 | 是（激活） | 过滤激活信号层 |
  | 扫码 QrScannerScreen.kt:406 | 选中 accent / 未选 Color.White | 是（选中） | 相机预览覆盖层，选中信号层（相机黑底豁免） |
  | 状态/错误 RuleTestScreen.kt:902/1188 ok、:1236 tone、:918 ink2；StarveilInlineError.kt:51 err；SwipeDeleteRow.kt:249 zoneInk | ok/err/ink2 | 否 | 语义色/中性 |
  | 徽章 StarveilBadge.kt:81、StarveilChip.kt:212 | onAccent 于 accentSolid / 选中 chip content | 是 | 选中/勾信号层 |
  | 焦点环（全仓 focusRing(..., accent)） | accent | 是 | 焦点信号层 |

- 证据：`f2-five-theme-switch.mp4`（360dp 真机录屏：更多页 → 设置主题色依次切 Ink blue/Mist purple/Moss green/Clay/Graphite →
  滚到设置开关区 → 返回更多页；只有信号层换色）；`f2-more-{ink_blue,mist_purple,moss_green,clay,graphite}.png`
  五主题同屏截图；像素对比：以 ink_blue 为基准，其余四张差异仅 320 px，包围盒 (918,1851)-(972,1857) =
  底栏选中短横线；`y < 1760` 区域 bbox 为 None（更多页全部图标/床/文字零变化）。

## F3 ink3 用法核对

全仓 `ink3` 共 11 处，无组件在用：

- `core/ui/.../theme/Palette.kt:50/149/190`、`Theme.kt:64-65`：token 定义与 getter（保留）。
- `core/ui/.../components/StarveilButton.kt:35`：注释「never ink3」（无调用）。
- `core/ui/.../components/ThemePreview.kt:174-178`：主题预览占位色板用 `palette.ink3` 填 5 个角色（占位/预览豁免，非真实 UI 文本/图标，保留）。
- 纯黑行标题/标签已在 E1 改 `disabled`；其余无禁用/预览之外的 ink3 用法。`chipB`/`line` 低对比边界按任务书可选不改（声明不改）。

## 检查与测试

- `checkTranslations`（10 模块 1188 串全译）、`uiTokenCheck`、`motionTokenCheck`、全模块 `testDebugUnitTest` 全绿；
  `:app:assembleDebug` 成功；无新增三语 key。
- 声明：F1 五主题截图由 Robolectric w360dp 渲染（五张 `f1-switch-*.png`）；真机录屏为 360dp 显示覆盖（Fire TV）；
  未在真实 360dp 手机复拍；F2 审计基于源码逐处 `tint =` 清单；无代码改动。

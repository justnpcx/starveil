# 1.0.12 A 段：桌面图标环收至 68% — 证据

日期：2026-12-24　基线：`099d5f19`（v1.0.11）

## 几何（全部由 `icon-final/make_vectors.py` / `render_icons.py` 单一来源生成）

| 画布 | 环外径 | 描边 | 内径 | 星墨盒 | 镂空星 |
|---|---|---|---|---|---|
| 108（adaptive） | 49（68.1% of 72dp mask，每边留白 11.5 = 16.0%） | 8 | 33 | 28 | 12.0（比例 0.429） |
| 100（legacy/composite/mark） | 45.4 | 7.4 | 30.6 | 25.9 | 11.1 |

- 底色 `#8674B8` 实底、白环白星不变，仅缩几何。
- 全套同步：`icon-final/make_vectors.py` / `render_icons.py` 参数、`drawable/ic_launcher_{foreground,monochrome,background}.xml`、`core/ui/.../ic_starveil_mark.xml`、`mipmap-*/ic_launcher(_round).png`、`icon-final/icon-composite-{48,72,96,144,192,512}.png`、`icon-final/starveil-icon-{foreground,monochrome,composite}.svg`、`starveil-icon-{foreground,monochrome}-432.png`、`docs/icon/starveil-icon-512.png`。
- `render_icons.py` 环上采样点随几何改到环带中点（100 画布 x=69.0），48px composite 采样纳入脚本（四角+镂空中心 `#8674B8`、环带白）。
- monochrome SVG 剪影颜色统一白色（`#FFFFFF`），与 XML/PNG 一致；过期注释同步清理。

## 像素采样（`a-sampling.txt`）

- composite 512 四角 `(134,116,184)`，镂空中心 `(134,116,184)`，环带 `(255,255,255)`。
- composite 48 四角 `(134,116,184)`，环带 `(255,255,255)`；镂空中心含抗锯齿，与底色逐通道差 ≤4。
- round 角 alpha=0；foreground/monochrome 角 alpha=0；background 角 `(134,116,184)`。
- monochrome 432 环带 `(255,255,255,255)`。
- 旧几何参数位（RING_OUTER 32 / RING_INNER 27 / STAR 38 / CUTOUT 14 / x=0.75 / Ø64 / star 38 / #000000）在图标源中零命中。
- 主星路径坐标命中（未改的 master 路径 5..95）：`icon-final/make_vectors.py:25`、`icon-final/render_icons.py:26,38`，逐处声明为 100 单位母路径。

## 图像清单

| 文件 | 内容 |
|---|---|
| `a-specimen-{16,32,48,64}.png`、`a-specimens-sheet.png` | 64/48/32/16px 标本与 176px 圆/方预览 |
| `a-mask-circle.png` / `a-mask-rounded-square.png` / `a-mask-squircle.png` | 三遮罩 512px |
| `a-monochrome-themed.png` | 单色主题图标剪影（白） |
| `a-visible-72-circle.png` | 72dp 可见区内的圆环留白核对（环占 49/72） |
| `a-desktop-{flower,light,dark}.png` | 三壁纸桌面预览（合成模拟，见下声明） |
| `a-firetv-app-list-row.png` | 真机 Fire TV 应用列表行图标（新几何，留白可见） |
| `a-firetv-app-info-icon.png` | 真机 Fire TV Applications 设置页入口截图 |

## 声明

- **桌面三壁纸为合成模拟**：本机无 Android 模拟器/AVD，Fire TV 桌面（Fire OS launcher）只显示横幅瓦片、不显示 adaptive 图标，无法换三壁纸。三张 `a-desktop-*` 以真实 `a-mask-circle.png`（512px 渲染产物）缩至 144px 合成到花/浅/深三种模拟壁纸上，用于核对遮罩外透明角与不同底色下的视觉占比；真机 adaptive 图标呈现由 `a-firetv-app-list-row.png`（Fire TV 实机，1.0.11 debug 包内已是新图标）作证。**待真机/模拟器补验三壁纸桌面实景**。
- 真机证据采自 192.168.50.118（Fire TV，按调试设备例外授权），采后已卸载 Starveil 并清理 `/sdcard` 临时截图。

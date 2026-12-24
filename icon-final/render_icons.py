"""Render icon A' rasters and SVGs (solid mist-purple, white ring + star).

Geometry (see make_vectors.py):
- 108 canvas: ring outer 49 / stroke 8 / inner 33, star 28, cutout 12.0
- 100 canvas: ring outer 45.4 / stroke 7.4 / inner 30.6, star 25.9, cutout 11.1
- base #8674B8 solid, no gradient

Paths are resolved relative to the repository so the script runs from anywhere.
"""

import os
import re
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

SS = 4  # supersample factor

ROOT = Path(__file__).resolve().parent.parent
ICONS = ROOT / "icon-final"
BASE = (0x86, 0x74, 0xB8)
BASE_HEX = "#8674B8"
WHITE = (255, 255, 255)

MASTER_PATH = "M50 5 C59.5 35.5 64.5 40.5 95 50 C64.5 59.5 59.5 64.5 50 95 C40.5 64.5 35.5 59.5 5 50 C35.5 40.5 40.5 35.5 50 5 Z"

# 108 canvas (adaptive)
C108, RING_OUTER_108, RING_INNER_108 = 54.0, 24.5, 16.5
STAR_108, CUTOUT_108 = 28.0, 12.0

# 100 canvas (legacy / composite / in-app mark), 100/108 of the 108 geometry
C100, RING_OUTER_100, RING_INNER_100 = 50.0, 45.4 / 2, 45.4 / 2 - 7.4
STAR_100, CUTOUT_100 = 25.9, 11.1


def transform(tx, ty, s):
    nums = [float(n) for n in re.findall(r'-?\d+(?:\.\d+)?', MASTER_PATH)]
    out = []
    for k, n in enumerate(nums):
        v = tx + s * n if k % 2 == 0 else ty + s * n
        out.append(f"{round(v, 3):g}")
    m = out[0:2]
    cs = [out[2 + i * 6: 2 + (i + 1) * 6] for i in range(4)]
    parts = [f"M{m[0]},{m[1]}"]
    for c in cs:
        parts.append("C" + ",".join(f"{c[j]},{c[j + 1]}" for j in range(0, 6, 2)))
    return " ".join(parts) + " Z"


def star_path(cx, cy, diameter):
    s = diameter / 90.0
    t = cx - 50.0 * s
    return transform(t, t, s)


def circle_path(cx, cy, r):
    k = 0.5522847498 * r
    return (
        f"M{cx:g},{cy - r:g} "
        f"C{cx + k:g},{cy - r:g} {cx + r:g},{cy - k:g} {cx + r:g},{cy:g} "
        f"C{cx + r:g},{cy + k:g} {cx + k:g},{cy + r:g} {cx:g},{cy + r:g} "
        f"C{cx - k:g},{cy + r:g} {cx - r:g},{cy + k:g} {cx - r:g},{cy:g} "
        f"C{cx - r:g},{cy - k:g} {cx - k:g},{cy - r:g} {cx:g},{cy - r:g} Z"
    )


def ring_path(cx, cy, outer_r, inner_r):
    return f"{circle_path(cx, cy, outer_r)} {circle_path(cx, cy, inner_r)}"


def bez(p0, c1, c2, p3, n=80):
    pts = []
    for i in range(n):
        t = i / n
        mt = 1 - t
        x = mt**3*p0[0] + 3*mt*mt*t*c1[0] + 3*mt*t*t*c2[0] + t**3*p3[0]
        y = mt**3*p0[1] + 3*mt*mt*t*c1[1] + 3*mt*t*t*c2[1] + t**3*p3[1]
        pts.append((x, y))
    return pts


def star_points(cx, cy, diameter, scale):
    s = diameter / 90.0
    tx = cx - 50.0 * s
    ty = cy - 50.0 * s
    segs = [
        ((50, 5), (59.5, 35.5), (64.5, 40.5), (95, 50)),
        ((95, 50), (64.5, 59.5), (59.5, 64.5), (50, 95)),
        ((50, 95), (40.5, 64.5), (35.5, 59.5), (5, 50)),
        ((5, 50), (35.5, 40.5), (40.5, 35.5), (50, 5)),
    ]
    pts = []
    for p0, c1, c2, p3 in segs:
        pts += bez(p0, c1, c2, p3)
    return [((tx + s * x) * scale, (ty + s * y) * scale) for x, y in pts]


def mask_from(cx, cy, ring_outer, ring_inner, star_d, cutout_d, unit, big):
    scale = big / unit
    m = Image.new("L", (big, big), 0)
    d = ImageDraw.Draw(m)
    # Ring annulus.
    d.ellipse(
        ((cx - ring_outer) * scale, (cy - ring_outer) * scale,
         (cx + ring_outer) * scale, (cy + ring_outer) * scale),
        fill=255,
    )
    d.ellipse(
        ((cx - ring_inner) * scale, (cy - ring_inner) * scale,
         (cx + ring_inner) * scale, (cy + ring_inner) * scale),
        fill=0,
    )
    # Star minus its concentric cutout.
    d.polygon(star_points(cx, cy, star_d, scale), fill=255)
    d.polygon(star_points(cx, cy, cutout_d, scale), fill=0)
    return m


def render_composite(size, circle=False):
    big = size * SS
    m = mask_from(C100, C100, RING_OUTER_100, RING_INNER_100,
                  STAR_100, CUTOUT_100, 100, big)
    base = Image.new("RGB", (big, big), BASE)
    white = Image.new("RGB", (big, big), WHITE)
    img = Image.composite(white, base, m)
    if circle:
        cm = Image.new("L", (big, big), 0)
        ImageDraw.Draw(cm).ellipse((0, 0, big - 1, big - 1), fill=255)
        out = Image.new("RGBA", (big, big), (0, 0, 0, 0))
        out.paste(img, (0, 0), cm)
        return out.resize((size, size), Image.LANCZOS)
    return img.resize((size, size), Image.LANCZOS)


def render_layer(size):
    big = size * SS
    m = mask_from(C108, C108, RING_OUTER_108, RING_INNER_108,
                  STAR_108, CUTOUT_108, 108, big)
    img = Image.new("RGBA", (big, big), (255, 255, 255, 0))
    white = Image.new("RGB", (big, big), WHITE)
    img.paste(white, (0, 0), m)
    img.putalpha(m)
    return img.resize((size, size), Image.LANCZOS)


def render_background(size):
    return Image.new("RGB", (size, size), BASE)


# --- icon-final raster set (100-unit composite square)
for n in (512, 192, 144, 96, 72, 48):
    render_composite(n).save(ICONS / f"icon-composite-{n}.png")

# README / store icon mirrors the 512 composite.
docs_icon = ROOT / "docs/icon"
docs_icon.mkdir(parents=True, exist_ok=True)
render_composite(512).save(docs_icon / "starveil-icon-512.png")

# --- adaptive layers (108-unit canvas)
render_background(432).save(ICONS / "ic_launcher_background-432.png")
render_layer(432).save(ICONS / "starveil-icon-foreground-432.png")
render_layer(432).save(ICONS / "starveil-icon-monochrome-432.png")

# --- Android legacy mipmaps
res = ROOT / "app/src/main/res"
buckets = {"mdpi": 1.0, "hdpi": 1.5, "xhdpi": 2.0, "xxhdpi": 3.0, "xxxhdpi": 4.0}
for name, f in buckets.items():
    d = res / f"mipmap-{name}"
    d.mkdir(parents=True, exist_ok=True)
    legacy = int(48 * f)
    render_composite(legacy).save(d / "ic_launcher.png")
    render_composite(legacy, circle=True).save(d / "ic_launcher_round.png")

# --- icon-final SVGs (same geometry as the Android vectors)
(ICONS / "starveil-icon-background.svg").write_text(
    f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108">
  <!-- Adaptive background, icon A': solid mist-purple {BASE_HEX}, full bleed. -->
  <rect width="108" height="108" fill="{BASE_HEX}"/>
</svg>
'''
)

fg_shapes = (
    f'  <path d="{ring_path(C108, C108, RING_OUTER_108, RING_INNER_108)}" fill="#FFFFFF" fill-rule="evenodd"/>\n'
    f'  <path d="{star_path(C108, C108, STAR_108)} {star_path(C108, C108, CUTOUT_108)}" fill="#FFFFFF" fill-rule="evenodd"/>\n'
)
(ICONS / "starveil-icon-foreground.svg").write_text(
    f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108">
  <!-- Adaptive foreground, icon A': white ring (outer 49, stroke 8) + star 28 with cutout 12.0. -->
{fg_shapes}</svg>
'''
)
mono_shapes = (
    f'  <path d="{ring_path(C108, C108, RING_OUTER_108, RING_INNER_108)}" fill="#FFFFFF" fill-rule="evenodd"/>\n'
    f'  <path d="{star_path(C108, C108, STAR_108)} {star_path(C108, C108, CUTOUT_108)}" fill="#FFFFFF" fill-rule="evenodd"/>\n'
)
(ICONS / "starveil-icon-monochrome.svg").write_text(
    f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108">
  <!-- Monochrome (themed icon) layer, icon A': single-colour silhouette, cutout transparent. -->
{mono_shapes}</svg>
'''
)
(ICONS / "starveil-icon-composite.svg").write_text(
    f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">
  <!-- Starveil icon A' composite (store / legacy / About): solid {BASE_HEX}, white ring + star with cutout. -->
  <rect width="100" height="100" fill="{BASE_HEX}"/>
  <path d="{ring_path(C100, C100, RING_OUTER_100, RING_INNER_100)}" fill="#FFFFFF" fill-rule="evenodd"/>
  <path d="{star_path(C100, C100, STAR_100)} {star_path(C100, C100, CUTOUT_100)}" fill="#FFFFFF" fill-rule="evenodd"/>
</svg>
'''
)

# --- pixel sampling assertions (composite square + layer corners)
comp = Image.open(ICONS / "icon-composite-512.png").convert("RGB")
w, h = comp.size
corners = [comp.getpixel(p) for p in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1))]
center = comp.getpixel((w // 2, h // 2))
ring_pt = comp.getpixel((int(w * 0.69), h // 2))  # ring band midpoint: x = 50 + 19 units
assert all(c == BASE for c in corners), f"composite corners not base: {corners}"
assert center == BASE, f"composite cutout centre not base: {center}"
assert ring_pt == WHITE, f"composite ring point not white: {ring_pt}"
# 48px composite (mdpi legacy) sampled too: corners, cutout centre, ring band.
comp48 = Image.open(ICONS / "icon-composite-48.png").convert("RGB")
c48 = [comp48.getpixel(p) for p in ((0, 0), (47, 0), (0, 47), (47, 47))]
assert all(c == BASE for c in c48), f"48px corners not base: {c48}"
# The 48px cutout is only ~5px wide, so its centre is anti-aliased: allow
# ±4 per channel instead of exact base.
c48_center = comp48.getpixel((24, 24))
assert all(abs(a - b) <= 4 for a, b in zip(c48_center, BASE)), f"48px cutout centre off base: {c48_center}"
assert comp48.getpixel((int(48 * 0.69), 24)) == WHITE, "48px ring band not white"
fg = Image.open(ICONS / "starveil-icon-foreground-432.png").convert("RGBA")
mono = Image.open(ICONS / "starveil-icon-monochrome-432.png").convert("RGBA")
bg = Image.open(ICONS / "ic_launcher_background-432.png").convert("RGB")
assert fg.getpixel((0, 0))[3] == 0 and mono.getpixel((0, 0))[3] == 0
assert bg.getpixel((0, 0)) == BASE
# Monochrome silhouette is white everywhere (svg / xml / png share one colour).
mono_ring = mono.getpixel((int(432 * 0.69), 216))
assert mono_ring == (255, 255, 255, 255), f"monochrome ring not white: {mono_ring}"
rnd = Image.open(res / "mipmap-xxxhdpi/ic_launcher_round.png").convert("RGBA")
assert rnd.getpixel((0, 0))[3] == 0
print("rendered")
print("composite corners:", corners, "center:", center, "ring:", ring_pt)
print("48px corners:", c48, "ring:", comp48.getpixel((int(48 * 0.69), 24)))
print("round corner alpha:", rnd.getpixel((0, 0))[3],
      "fg/mono corner alpha:", fg.getpixel((0, 0))[3], mono.getpixel((0, 0))[3],
      "bg corner:", bg.getpixel((0, 0)))

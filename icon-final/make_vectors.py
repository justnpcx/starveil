"""Emit the adaptive and in-app vector layers for icon A'.

Geometry (icon A', 1.0.12 ring shrink):
- solid mist-purple base #8674B8 (no gradient)
- white ring, outer diameter 49 on the 108 canvas (49/72 = 68.1% of the
  visible 72dp mask, 11.5 units of margin each side), stroke 8
  (inner diameter 33)
- white four-point star, bounding diameter 28 (does not touch the ring)
- concentric small star cutout, bounding diameter 12.0 (12 / 28 = 0.429)
- legacy 100-unit canvas scales the same geometry by 100/108:
  ring outer 45.4, stroke 7.4, inner 30.6, star 25.9, cutout 11.1

Run from anywhere; outputs are resolved relative to this repository.
"""

import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

BASE = "#8674B8"
WHITE = "#FFFFFFFF"

# Master star path: bounding box is 5..95 (diameter 90) on a 100-unit canvas.
PATH = "M50 5 C59.5 35.5 64.5 40.5 95 50 C64.5 59.5 59.5 64.5 50 95 C40.5 64.5 35.5 59.5 5 50 C35.5 40.5 40.5 35.5 50 5 Z"


def transform(tx, ty, s):
    nums = [float(n) for n in re.findall(r'-?\d+(?:\.\d+)?', PATH)]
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


def star(cx, cy, diameter):
    """Master star scaled so its bounding-box diameter is `diameter`."""
    s = diameter / 90.0
    t = cx - 50.0 * s
    return transform(t, t, s)


def circle(cx, cy, r):
    k = 0.5522847498 * r
    return (
        f"M{cx:g},{cy - r:g} "
        f"C{cx + k:g},{cy - r:g} {cx + r:g},{cy - k:g} {cx + r:g},{cy:g} "
        f"C{cx + r:g},{cy + k:g} {cx + k:g},{cy + r:g} {cx:g},{cy + r:g} "
        f"C{cx - k:g},{cy + r:g} {cx - r:g},{cy + k:g} {cx - r:g},{cy:g} "
        f"C{cx - r:g},{cy - k:g} {cx - k:g},{cy - r:g} {cx:g},{cy - r:g} Z"
    )


def ring_path(cx, cy, outer_radius, inner_radius):
    return f"{circle(cx, cy, outer_radius)} {circle(cx, cy, inner_radius)}"


# 108 canvas (adaptive layers)
C108 = 54.0
RING_OUTER_108 = 24.5   # diameter 49 (49/72 = 68.1% of the 72dp visible mask)
RING_INNER_108 = 16.5   # diameter 33, stroke 8
STAR_108 = 28.0
CUTOUT_108 = 12.0

# 100 canvas (in-app mark / composite), same geometry scaled by 100/108
C100 = 50.0
RING_OUTER_100 = 45.4 / 2
RING_INNER_100 = 45.4 / 2 - 7.4
STAR_100 = 25.9
CUTOUT_100 = 11.1

fg_ring = ring_path(C108, C108, RING_OUTER_108, RING_INNER_108)
fg_star = f"{star(C108, C108, STAR_108)} {star(C108, C108, CUTOUT_108)}"
mk_ring = ring_path(C100, C100, RING_OUTER_100, RING_INNER_100)
mk_star = f"{star(C100, C100, STAR_100)} {star(C100, C100, CUTOUT_100)}"

fg = f'''<?xml version="1.0" encoding="utf-8"?>
<!--
    Adaptive foreground, icon A' (108 canvas): white ring (outer 49, stroke 8,
    inner 33) plus the white four-point star (bounding diameter 28) with its
    concentric cutout (bounding diameter 12.0). The cutout shows the solid
    #8674B8 background through. Corners stay transparent.
-->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:fillColor="{WHITE}"
        android:fillType="evenOdd"
        android:pathData="{fg_ring}" />
    <path
        android:fillColor="{WHITE}"
        android:fillType="evenOdd"
        android:pathData="{fg_star}" />
</vector>
'''

mono = f'''<?xml version="1.0" encoding="utf-8"?>
<!--
    Adaptive monochrome layer, icon A': the ring and star silhouette in one
    colour. The system tints it; only the alpha of these shapes is honoured,
    so the cutout and the corners stay transparent.
-->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:fillColor="{WHITE}"
        android:fillType="evenOdd"
        android:pathData="{fg_ring}" />
    <path
        android:fillColor="{WHITE}"
        android:fillType="evenOdd"
        android:pathData="{fg_star}" />
</vector>
'''

bg = f'''<?xml version="1.0" encoding="utf-8"?>
<!--
    Adaptive background, icon A': solid mist-purple {BASE}, full bleed on the
    108 canvas. No gradient.
-->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:fillColor="#FF{BASE[1:]}"
        android:pathData="M0,0 H108 V108 H0 Z" />
</vector>
'''

mark = f'''<?xml version="1.0" encoding="utf-8"?>
<!--
    The in-app mark, icon A': solid mist-purple {BASE} bed, white ring and
    white four-point star with concentric cutout. Used by the hub's about row
    and the about page. Same geometry as the launcher layers on the 100-unit
    canvas (ring outer 45.4, stroke 7.4, inner 30.6, star 25.9, cutout 11.1).
-->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="100dp"
    android:height="100dp"
    android:viewportWidth="100"
    android:viewportHeight="100">
    <path
        android:fillColor="#FF{BASE[1:]}"
        android:pathData="M0,0 H100 V100 H0 Z" />
    <path
        android:fillColor="{WHITE}"
        android:fillType="evenOdd"
        android:pathData="{mk_ring}" />
    <path
        android:fillColor="{WHITE}"
        android:fillType="evenOdd"
        android:pathData="{mk_star}" />
</vector>
'''

(ROOT / "app/src/main/res/drawable/ic_launcher_foreground.xml").write_text(fg)
(ROOT / "app/src/main/res/drawable/ic_launcher_monochrome.xml").write_text(mono)
(ROOT / "app/src/main/res/drawable/ic_launcher_background.xml").write_text(bg)
(ROOT / "core/ui/src/main/res/drawable/ic_starveil_mark.xml").write_text(mark)
print("vectors written")
print("fg ring:", fg_ring)
print("fg star:", fg_star)

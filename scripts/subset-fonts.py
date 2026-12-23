#!/usr/bin/env python3
"""Generate the bundled typefaces for Starveil (T14 / font scheme A).

Scheme A keeps the CJK families variable: one Noto Sans SC file and one Noto
Sans TC file, each retaining the wght axis for 400/500/600. Inter 400/500/600
and JetBrains Mono 400/500 stay static. No other weights are produced.

Charset split (no duplicated full sets):

  * SC subset = GB2312 level-1 (3755) + every non-ASCII character in the
    simplified string resources (values + values-zh),
  * TC subset = the first 2500 Big5 level-1 characters + every non-ASCII
    character in the Traditional string resources (values-b+zh+Hant),
  * Inter / JetBrains Mono carry printable ASCII plus common punctuation.

CJK subsets only supplement the punctuation that actually appears in their
strings, never a blanket punctuation table.

Requires: python3 -m pip install fonttools
Sources are fetched from the Google Fonts repository into build/font-src/.
Run from anywhere: python3 scripts/subset-fonts.py
"""
from __future__ import annotations

import glob
import os
import sys
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "build" / "font-src"
OUT = ROOT / "core" / "ui" / "src" / "main" / "assets" / "fonts"

SOURCES = {
    "notosanssc.ttf": "https://raw.githubusercontent.com/google/fonts/main/ofl/notosanssc/NotoSansSC%5Bwght%5D.ttf",
    "notosanstc.ttf": "https://raw.githubusercontent.com/google/fonts/main/ofl/notosanstc/NotoSansTC%5Bwght%5D.ttf",
    "inter.ttf": "https://raw.githubusercontent.com/google/fonts/main/ofl/inter/Inter%5Bopsz,wght%5D.ttf",
    "jetbrainsmono.ttf": "https://raw.githubusercontent.com/google/fonts/main/ofl/jetbrainsmono/JetBrainsMono%5Bwght%5D.ttf",
}

PUNCTUATION = (
    " 0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
    ".,:;!?()[]{}<>+-_=/%\\\"'@#&*|~^`"
    "\u00a0\u00b7\u2013\u2014\u2018\u2019\u201c\u201d\u2026\u2022\u00d7\u00f7"
    "\u00b0\u2103\n\t"
)

# Number of common Traditional characters (Big5 level-1 is frequency ordered).
TC_TRADITIONAL_COUNT = int(os.environ.get("STARVEIL_TC_TRAD_CHARS", "2500"))


def fetch_sources() -> None:
    SRC.mkdir(parents=True, exist_ok=True)
    for name, url in SOURCES.items():
        target = SRC / name
        if not target.exists() or target.stat().st_size == 0:
            print(f"fetching {name}")
            urllib.request.urlretrieve(url, target)


def string_chars(traditional: bool) -> set[str]:
    chars: set[str] = set()
    files = sorted(
        glob.glob(str(ROOT / "**" / "src" / "main" / "res" / "values*" / "strings.xml"), recursive=True)
    )
    for path in files:
        if "/build/" in path.replace("\\", "/"):
            continue
        norm = path.replace("\\", "/")
        is_hant = "/values-b+zh+Hant/" in norm
        if is_hant != traditional:
            continue
        root = ET.parse(path).getroot()
        for node in root.findall("string"):
            if node.text:
                chars.update(node.text)
    return chars


def gb2312_level1() -> set[str]:
    chars: set[str] = set()
    for hi in range(0xB0, 0xD8):
        for lo in range(0xA1, 0xFF):
            try:
                chars.add(bytes([hi, lo]).decode("gb2312"))
            except UnicodeDecodeError:
                pass
    return chars


def common_traditional(count: int) -> set[str]:
    chars: list[str] = []
    seen: set[str] = set()
    for hi in range(0xA4, 0xC7):
        for lo in list(range(0x40, 0x7F)) + list(range(0xA1, 0xFF)):
            try:
                ch = bytes([hi, lo]).decode("big5")
            except UnicodeDecodeError:
                continue
            if "\u4e00" <= ch <= "\u9fff" and ch not in seen:
                seen.add(ch)
                chars.append(ch)
                if len(chars) >= count:
                    return set(chars)
    return set(chars)


def subset_font(
    src: Path,
    out: Path,
    axes: dict[str, float] | None,
    chars: str,
) -> tuple[int, int]:
    font = TTFont(src)
    if axes is not None:
        instantiateVariableFont(font, axes, inplace=True)
    options = subset.Options()
    options.hinting = False
    options.layout_features = ["*"]
    options.name_IDs = [0, 1, 2, 3, 4, 5, 6, 13, 14]
    options.name_legacy = True
    options.notdef_outline = True
    options.recalc_bounds = True
    options.drop_tables += ["DSIG"]
    sub = subset.Subsetter(options=options)
    sub.populate(text=chars)
    sub.subset(font)
    out.parent.mkdir(parents=True, exist_ok=True)
    font.save(out)
    # Characters actually present in the subset cmap.
    present = len(TTFont(out).getBestCmap())
    return len(chars), present


def main() -> int:
    fetch_sources()
    OUT.mkdir(parents=True, exist_ok=True)
    # Remove the old static CJK files if present; scheme A ships one variable
    # file per CJK family.
    for stale in list(OUT.glob("noto_sans_sc_*.ttf")) + list(OUT.glob("noto_sans_tc_*.ttf")):
        stale.unlink()
    simp = {c for c in string_chars(False) if ord(c) >= 0x80}
    trad = {c for c in string_chars(True) if ord(c) >= 0x80}
    sc = simp | gb2312_level1()
    tc = trad | common_traditional(TC_TRADITIONAL_COUNT)
    latin = set(PUNCTUATION) | {c for c in string_chars(False) | string_chars(True) if ord(c) < 0x80}
    print(f"SC charset: {len(sc)} (GB2312 L1 3755 + {len(simp)} non-ASCII string chars)")
    print(f"TC charset: {len(tc)} (common Traditional {TC_TRADITIONAL_COUNT} + {len(trad)} non-ASCII string chars)")
    print(f"Latin/mono charset: {len(latin)}")

    jobs = []
    for weight, label in [(400, "regular"), (500, "medium"), (600, "semibold")]:
        jobs.append(("inter.ttf", f"inter_{label}.ttf", {"opsz": 14, "wght": weight}, latin))
    jobs.append(("notosanssc.ttf", "noto_sans_sc.ttf", None, sc))
    jobs.append(("notosanstc.ttf", "noto_sans_tc.ttf", None, tc))
    for weight, label in [(400, "regular"), (500, "medium")]:
        jobs.append(("jetbrainsmono.ttf", f"jetbrains_mono_{label}.ttf", {"wght": weight}, latin))

    for src, name, axes, charset in jobs:
        chars = "".join(sorted(charset))
        requested, present = subset_font(SRC / src, OUT / name, axes, chars)
        size = (OUT / name).stat().st_size
        print(f"{name}: {present}/{requested} glyphs, {size} bytes")
    return 0


if __name__ == "__main__":
    sys.exit(main())

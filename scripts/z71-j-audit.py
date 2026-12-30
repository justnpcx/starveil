#!/usr/bin/env python3
"""z71 J-segment audits: icon container tiers, group count units, dead tokens.

Usage: python3 scripts/z71-j-audit.py
Exits non-zero when an audit fails.
"""
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MAIN_DIRS = [
    ROOT / "app/src/main",
    ROOT / "core/ui/src/main",
    *sorted((ROOT / "feature").glob("*/src/main")),
]

ICON_TOKENS = [
    "glyph18", "glyph20", "iconDefaultSize", "stateIconSize", "warningIconSize",
    "chevronInline", "chevronRowEnd", "sshGlyphSize", "addPanelGlyphSize",
    "addPanelRowGlyph", "homeRefreshGlyph", "sheetRefreshGlyph", "themeCheckSize",
    "glyph16", "glyph22", "glyph28", "glyph36", "glyph38",
]
ICON_EXEMPTIONS = {
    "hubIconBed": "F2 row-front bed 30dp",
    "iconBed": "About icon bed 40dp",
    "addPanelIconBed": "add-panel icon bed 38dp",
    "themeSwatchSize": "theme swatch 30dp",
    "themeSwatchFace": "theme swatch face 24dp",
    "themeSwatchFaceSelected": "theme swatch face selected 22dp",
    "themeCheckSize": "in-swatch check glyph 12dp (inside 22dp face)",
}

DEAD_SPACING = """tileVerticalInset tileTopRow tileValueRow emptyStateHeight exitStatusColumn
exitMetaWidth exitMetaColumn exitMetaGap flagGap protocolChipWidth controlArrowSize
dnsTabWideExtra dnsTabGapMin controlInset themeSwatchGap themePreviewDivider
themeModeRingGap themeSwatchSlot statusColumn dnsChevronSize outcomeColumn
headerRowHeight groupHeaderLineTrim homeBaseLogicalHeight homeTitleToRing
homeRingZoneHeight homeRingToPanel homePanelToBottom homePanelToBottomMax
homePanelToBottomMin homePanelHeight homePanelPaddingVertical homeNodeRowHeight
homeSubRowHeight homeHistoryRowHeight homePanelHairlineInset homeNodeIcon homeSubIcon
homeHistoryIcon homeHistoryTextGap homeSubHeader homeSubLower homeNodeTextGap
homeRefreshTouch homeNodeEmptyGlyph homeRingSize homeRingIcon homeIconTextGap
homeSubTrailingWidth homeNodePillWidth homeDotSize skeletonCardHeight
sshGroupHeaderMinHeight""".split()
DEAD_GLYPH = "glyph16 glyph22 glyph28 glyph36 glyph38".split()
DEAD_TERMINAL = """topBarRow1 topBarGap backSize backCorner disconnectCorner keybarPagedHeight
keyCorner keybarFixedWidth keybarPageSide keybarBadge sheetPad sheetRow scopeRow guidePadH
keybarArrowGlyph toolbarIconSize mutedLine""".split()
DEAD_PALETTE = "hairlineWidth selBgLightRgb GlassPalette".split()


def main_sources():
    out = []
    for base in MAIN_DIRS:
        if not base.exists():
            continue
        for p in sorted(base.rglob("*.kt")):
            out.append((p, p.read_text(encoding="utf-8")))
    return out


def spacing_values():
    text = (ROOT / "core/ui/src/main/java/com/justnpcx/starveil/core/ui/theme/Spacing.kt").read_text()
    return {m.group(1): int(m.group(2)) for m in re.finditer(r"val\s+(\w+)\s*=\s*(\d+)\.dp", text)}


def audit_icons(sources):
    values = spacing_values()
    print("## J1-2 图标容器尺寸分布")
    print("tier token -> value dp, main usages:")
    used = {}
    for token in ICON_TOKENS:
        if token not in values or token in ICON_EXEMPTIONS:
            continue
        hits = sum(len(re.findall(r"StarveilSpacing\." + token + r"\b", src)) for _, src in sources)
        print(f"- {token} = {values[token]}dp, hits={hits}")
        if hits:
            used.setdefault(values[token], []).append(token)
    print("used icon container sizes:", {k: v for k, v in sorted(used.items())})
    allowed = {18, 20, 24}
    bad = {k: v for k, v in used.items() if k not in allowed}
    print("declared exemptions:")
    for token, why in ICON_EXEMPTIONS.items():
        print(f"- {token} = {values.get(token)}dp ({why})")
    ok = not bad
    print("RESULT:", "PASS" if ok else f"FAIL unexpected tiers {bad}")
    return ok


def audit_group_units():
    print("\n## J3-4 组计数单位")
    rows = []
    for base in [ROOT / "app/src/main/res", ROOT / "core/ui/src/main/res",
                 *sorted((ROOT / "feature").glob("*/src/main/res"))]:
        if not base.exists():
            continue
        for p in sorted(base.rglob("strings.xml")):
            for line_no, line in enumerate(p.read_text().splitlines(), 1):
                m = re.search(r'<string name="([^"]+)">(.*?)</string>', line)
                if not m:
                    continue
                name, value = m.group(1), m.group(2)
                if re.search(r"(group.*count|count.*group|node_count)", name):
                    unit = re.search(r"(node|nodes|节点|節點|host|hosts|主机|主機|台)", value)
                    rows.append((p.relative_to(ROOT), line_no, name, value, bool(unit)))
    bad = [r for r in rows if not r[4]]
    for p, ln, name, value, ok in rows:
        print(f"- {p}:{ln} {name} = {value!r} -> {'unit' if ok else 'MISSING UNIT'}")
    print(f"group count strings checked={len(rows)}, without unit={len(bad)}")
    # Any code-built group count without a resource?
    raw = []
    for p, src in main_sources():
        for line_no, line in enumerate(src.splitlines(), 1):
            if re.search(r"(groupCountText|countText)\s*=\s*\"[^\"]*(\$|\d)", line):
                raw.append(f"{p.relative_to(ROOT)}:{line_no}: {line.strip()}")
    print("raw literal group count assignments:", len(raw))
    for r in raw:
        print("-", r)
    ok = not bad and not raw
    print("RESULT:", "PASS" if ok else "FAIL")
    return ok


def audit_dead_tokens(sources):
    print("\n## J3-5 死 token 删除对账")
    all_src = [(p.relative_to(ROOT), src) for p, src in sources]
    groups = [
        ("core/ui/src/main/java/com/justnpcx/starveil/core/ui/theme/Spacing.kt", DEAD_SPACING),
        ("core/ui/src/main/java/com/justnpcx/starveil/core/ui/theme/Spacing.kt", DEAD_GLYPH),
        ("core/ui/src/main/java/com/justnpcx/starveil/core/ui/theme/TerminalTheme.kt", DEAD_TERMINAL),
        ("core/ui/src/main/java/com/justnpcx/starveil/core/ui/theme/Palette.kt", DEAD_PALETTE),
    ]
    total = 0
    bad = []
    for path, names in groups:
        head = subprocess.check_output(
            ["git", "-C", str(ROOT), "show", f"HEAD:{path}"], text=True
        )
        lines = head.splitlines()
        print(f"\n### {path}")
        for name in names:
            total += 1
            line_no = next(
                (i + 1 for i, l in enumerate(lines) if re.search(r"\b" + name + r"\b\s*(?::[^=]+)?=", l)),
                0,
            )
            refs = []
            for rel, src in all_src:
                if rel == Path(path):
                    continue
                for i, l in enumerate(src.splitlines(), 1):
                    if re.search(r"\b" + name + r"\b", l):
                        refs.append(f"{rel}:{i}")
            status = "deleted, refs=0" if not refs else f"STILL REFERENCED {refs[:3]}"
            if refs:
                bad.append((name, refs))
            print(f"- {path.split('/')[-1]}:{line_no} `{name}` -> {status}")
    j3_total = total - len(DEAD_GLYPH)
    print(f"\ndead tokens accounted: J3={j3_total} (Spacing {len(DEAD_SPACING)} + TerminalTheme {len(DEAD_TERMINAL)} + Palette {len(DEAD_PALETTE)}) + J1 legacy glyph tiers {len(DEAD_GLYPH)} = {total}; still referenced={len(bad)}")
    ok = not bad
    print("RESULT:", "PASS" if ok else "FAIL")
    return ok


def main():
    sources = main_sources()
    ok1 = audit_icons(sources)
    ok2 = audit_group_units()
    ok3 = audit_dead_tokens(sources)
    return 0 if (ok1 and ok2 and ok3) else 1


if __name__ == "__main__":
    sys.exit(main())

#!/usr/bin/env python3
"""z71 K: eight zero-tolerance design-system ratchets.

The existing Gradle checks (checkTranslations, uiTokenCheck, motionTokenCheck)
keep the older rules. This script is the K-stage guard: every rule has an
upper bound of zero, and any hit exits non-zero so CI turns red.

Rules:
  1. glyph-arrow          no text glyphs (⌄ › > ∨ ⌵ / solid triangles) used as icons
  2. bare-sp              no raw sp outside Typography.kt
  3. bare-dp              no raw dp outside the token table (no baseline/exemption list)
  4. hardcoded-hex        no hardcoded accent/theme hex outside the theme token tables
  5. textstyle-fontfamily every TextStyle(...) constructor declares fontFamily
  6. raw-m3-dialog-sheet  no direct Material 3 AlertDialog / ModalBottomSheet calls
  7. duplicate-color-token no repeated Color(0x...) literal in the theme token tables
  8. material-filled-icon no Material filled icon (except the hardcoded bottom-bar
                          selected allowlist below)

Run `python3 scripts/design-ratchet.py` from anywhere; `--root` and `--only`
exist so `scripts/design-ratchet.test.py` can exercise each rule on a temp
fixture tree.
"""
from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

DEFAULT_ROOT = Path(__file__).resolve().parent.parent

SOURCE_DIRS = ("app/src/main", "feature", "core/ui/src/main")
TOKEN_DIR = "core/ui/src/main/java/com/justnpcx/starveil/core/ui/theme/"
TYPOGRAPHY_FILE = (
    "core/ui/src/main/java/com/justnpcx/starveil/core/ui/theme/Typography.kt"
)
M3_SHELL_ALLOW = {
    "core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilDialog.kt",
    "core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilSheet.kt",
}

# K-8: the bottom-bar's selected state is the only place a Material filled
# icon is allowed. The 1.0.x dock is text-only (Z13 §2), so this hardcoded
# allowlist is empty; adding a selected icon means naming its file here.
BOTTOM_BAR_SELECTED_EXEMPT: frozenset[str] = frozenset()

RULE_IDS = (
    "glyph-arrow",
    "bare-sp",
    "bare-dp",
    "hardcoded-hex",
    "textstyle-fontfamily",
    "raw-m3-dialog-sheet",
    "duplicate-color-token",
    "material-filled-icon",
)

ARROW_GLYPHS = "⌄›‹∨⌵▸▾▶◀◂▼▲"
ARROW_CHARS = set(ARROW_GLYPHS)
DP_RE = re.compile(r"(?<![\w.])-?\d+(?:\.\d+)?\.dp\b")
SP_RE = re.compile(r"(?<![\w.])-?\d+(?:\.\d+)?\.sp\b")
COLOR_HEX_RE = re.compile(r"Color\(\s*0x[0-9A-Fa-f]{8}\s*\)")
BARE_HEX_RE = re.compile(r"(?<![\w])0x[0-9A-Fa-f]{8}\b")
TEXTSTYLE_RE = re.compile(r"\bTextStyle\s*\(")
M3_CALL_RE = re.compile(
    r"\b(?:AlertDialog|ModalBottomSheet|BottomSheetScaffold|BasicAlertDialog|"
    r"DatePickerDialog|TimePickerDialog)\s*\("
)
DUPLICATE_HEX_RE = re.compile(r"Color\(\s*0x([0-9A-Fa-f]{8})\s*\)")
MATERIAL_FILLED_RE = re.compile(
    r"\bIcons\.(?:Filled|Default|Rounded|Outlined|TwoTone|Sharp)\.[A-Z]\w*"
    r"|\bIcons\.AutoMirrored\.(?:Filled|Rounded|Outlined|TwoTone|Sharp)\.[A-Z]\w*"
    r"|androidx\.compose\.material\.icons\.(?:filled|rounded|outlined|twotone|sharp)\."
)


def line_of(source: str, index: int) -> int:
    return source.count("\n", 0, index) + 1


def mask_comments(source: str) -> str:
    """Blank out Kotlin // and /* */ comments while keeping offsets/newlines.

    String contents are kept: rules 1 and 4 need to see literals, and a `//`
    inside a string must not swallow the rest of the line.
    """
    out: list[str] = []
    i = 0
    n = len(source)
    state = "code"
    while i < n:
        c = source[i]
        if state == "code":
            if c == "/" and i + 1 < n and source[i + 1] == "/":
                out.append("  ")
                i += 2
                state = "line"
                continue
            if c == "/" and i + 1 < n and source[i + 1] == "*":
                out.append("  ")
                i += 2
                state = "block"
                continue
            if source.startswith('"""', i):
                out.append('"""')
                i += 3
                state = "rawstring"
                continue
            if c == '"':
                out.append('"')
                i += 1
                state = "string"
                continue
            out.append(c)
            i += 1
        elif state == "line":
            if c == "\n":
                out.append("\n")
                state = "code"
            else:
                out.append(" ")
            i += 1
        elif state == "block":
            if c == "*" and i + 1 < n and source[i + 1] == "/":
                out.append("  ")
                i += 2
                state = "code"
            elif c == "\n":
                out.append("\n")
                i += 1
            else:
                out.append(" ")
                i += 1
        elif state == "string":
            if c == "\\" and i + 1 < n:
                out.append(c)
                out.append(source[i + 1])
                i += 2
                continue
            out.append(c)
            i += 1
            if c == '"' or c == "\n":
                state = "code"
        elif state == "rawstring":
            if source.startswith('"""', i):
                out.append('"""')
                i += 3
                state = "code"
                continue
            out.append(c)
            i += 1
    return "".join(out)


def kotlin_sources(root: Path) -> list[tuple[str, Path]]:
    out: list[tuple[str, Path]] = []
    for base_rel in SOURCE_DIRS:
        base = root / base_rel
        if not base.is_dir():
            continue
        for path in sorted(base.rglob("*.kt")):
            rel = path.relative_to(root).as_posix()
            if "/build/" in rel or "/src/test/" in rel:
                continue
            out.append((rel, path))
    return out


def string_xml_sources(root: Path) -> list[tuple[str, Path]]:
    out: list[tuple[str, Path]] = []
    for base_rel in SOURCE_DIRS:
        base = root / base_rel
        if not base.is_dir():
            continue
        for path in sorted(base.rglob("values*/strings.xml")):
            rel = path.relative_to(root).as_posix()
            if "/build/" in rel or "/src/test/" in rel:
                continue
            out.append((rel, path))
    return out


def check_glyph_arrow(root: Path) -> list[str]:
    problems: list[str] = []
    for rel, path in kotlin_sources(root):
        source = mask_comments(path.read_text())
        for match in re.finditer(r'"(?:\\.|[^"\\])*"', source):
            content = match.group(0)[1:-1]
            if any(ch in ARROW_CHARS for ch in content) or content.strip() == ">":
                problems.append(
                    f"{rel}:{line_of(source, match.start())}: glyph arrow in "
                    f"string {match.group(0)} (use InlineChevron)"
                )
        # Unicode arrow glyphs outside strings are also icon glyphs.
        for match in re.finditer(f"[{re.escape(ARROW_GLYPHS)}]", source):
            if source[max(0, match.start() - 1):match.start()] == '"':
                continue  # already reported as a string literal
            # skip a match that sits inside a string literal (covered above)
            line_start = source.rfind("\n", 0, match.start()) + 1
            line_end = source.find("\n", match.start())
            line = source[line_start: line_end if line_end >= 0 else len(source)]
            if '"' in line and line.count('"') >= 2:
                continue
            problems.append(
                f"{rel}:{line_of(source, match.start())}: glyph arrow "
                f"{match.group(0)!r} (use InlineChevron)"
            )
    for rel, path in string_xml_sources(root):
        text = path.read_text()
        for match in re.finditer(r"<string[^>]*>(.*?)</string>", text, re.S):
            value = match.group(1)
            if any(ch in ARROW_CHARS for ch in value) or value.strip() == ">":
                problems.append(
                    f"{rel}:{line_of(text, match.start())}: glyph arrow in "
                    f"string resource {value!r} (use InlineChevron)"
                )
    return problems


def check_bare_sp(root: Path) -> list[str]:
    problems: list[str] = []
    for rel, path in kotlin_sources(root):
        if rel == TYPOGRAPHY_FILE:
            continue
        source = mask_comments(path.read_text())
        for match in SP_RE.finditer(source):
            problems.append(
                f"{rel}:{line_of(source, match.start())}: raw sp {match.group(0)} "
                "(use StarveilType)"
            )
    return problems


def check_bare_dp(root: Path) -> list[str]:
    problems: list[str] = []
    for rel, path in kotlin_sources(root):
        if rel.startswith(TOKEN_DIR):
            continue
        source = mask_comments(path.read_text())
        for match in DP_RE.finditer(source):
            problems.append(
                f"{rel}:{line_of(source, match.start())}: raw dp {match.group(0)} "
                "(use StarveilSpacing / a shared component)"
            )
    return problems


def check_hardcoded_hex(root: Path) -> list[str]:
    problems: list[str] = []
    for rel, path in kotlin_sources(root):
        if rel.startswith(TOKEN_DIR):
            continue
        source = mask_comments(path.read_text())
        color_spans = []
        for match in COLOR_HEX_RE.finditer(source):
            color_spans.append(match.span())
            problems.append(
                f"{rel}:{line_of(source, match.start())}: hardcoded colour "
                f"{match.group(0)} (use StarveilColors / PaletteHex)"
            )
        for match in BARE_HEX_RE.finditer(source):
            if any(start <= match.start() < end for start, end in color_spans):
                continue
            problems.append(
                f"{rel}:{line_of(source, match.start())}: hardcoded theme hex "
                f"{match.group(0)} (use StarveilColors / PaletteHex)"
            )
    return problems


def check_textstyle_fontfamily(root: Path) -> list[str]:
    problems: list[str] = []
    for rel, path in kotlin_sources(root):
        source = mask_comments(path.read_text())
        for match in TEXTSTYLE_RE.finditer(source):
            open_paren = source.find("(", match.start())
            if open_paren < 0:
                continue
            depth = 0
            close = open_paren
            i = open_paren
            while i < len(source):
                if source[i] == "(":
                    depth += 1
                elif source[i] == ")":
                    depth -= 1
                    if depth == 0:
                        close = i
                        break
                i += 1
            body = source[open_paren: close + 1]
            if not re.search(r"\bfontFamily\s*=", body):
                problems.append(
                    f"{rel}:{line_of(source, match.start())}: TextStyle without "
                    "fontFamily (use a StarveilType token or set fontFamily)"
                )
    return problems


def check_raw_m3_dialog_sheet(root: Path) -> list[str]:
    problems: list[str] = []
    for rel, path in kotlin_sources(root):
        if rel in M3_SHELL_ALLOW:
            continue
        source = mask_comments(path.read_text())
        for match in M3_CALL_RE.finditer(source):
            problems.append(
                f"{rel}:{line_of(source, match.start())}: direct Material 3 "
                "dialog/sheet call (use StarveilDialog / StarveilSheet)"
            )
    return problems


def check_duplicate_color_token(root: Path) -> list[str]:
    problems: list[str] = []
    theme_dir = root / TOKEN_DIR
    if not theme_dir.is_dir():
        return problems
    seen: dict[str, str] = {}
    for path in sorted(theme_dir.glob("*.kt")):
        rel = path.relative_to(root).as_posix()
        source = mask_comments(path.read_text())
        for match in DUPLICATE_HEX_RE.finditer(source):
            value = match.group(1).upper()
            first = seen.get(value)
            if first is not None:
                problems.append(
                    f"{rel}:{line_of(source, match.start())}: duplicate colour "
                    f"value 0x{value} (already defined in {first})"
                )
            else:
                seen[value] = rel
    return problems


def check_material_filled_icon(root: Path) -> list[str]:
    problems: list[str] = []
    for rel, path in kotlin_sources(root):
        if rel in BOTTOM_BAR_SELECTED_EXEMPT:
            continue
        source = mask_comments(path.read_text())
        for match in MATERIAL_FILLED_RE.finditer(source):
            problems.append(
                f"{rel}:{line_of(source, match.start())}: Material filled icon "
                f"{match.group(0)} (use StarveilIcons)"
            )
    return problems


CHECKERS = {
    "glyph-arrow": check_glyph_arrow,
    "bare-sp": check_bare_sp,
    "bare-dp": check_bare_dp,
    "hardcoded-hex": check_hardcoded_hex,
    "textstyle-fontfamily": check_textstyle_fontfamily,
    "raw-m3-dialog-sheet": check_raw_m3_dialog_sheet,
    "duplicate-color-token": check_duplicate_color_token,
    "material-filled-icon": check_material_filled_icon,
}


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="z71 K design-system ratchets")
    parser.add_argument("--root", default=str(DEFAULT_ROOT), help="repository root")
    parser.add_argument(
        "--only",
        action="append",
        choices=RULE_IDS,
        help="run only this rule (repeatable; for fixture tests)",
    )
    args = parser.parse_args(argv)
    root = Path(args.root).resolve()
    selected = args.only or list(RULE_IDS)
    total = 0
    for rule in selected:
        problems = CHECKERS[rule](root)
        for problem in problems:
            print(f"[{rule}] {problem}")
        total += len(problems)
    if total:
        print(f"design-ratchet: {total} violation(s) across {len(selected)} rule(s)")
        return 1
    print(f"design-ratchet: {len(selected)} rule(s), 0 violations")
    return 0


if __name__ == "__main__":
    sys.exit(main())

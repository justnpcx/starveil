#!/usr/bin/env python3
"""K-2: prove each of the eight design ratchets fails on a violating fixture."""
from __future__ import annotations

import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).with_name("design-ratchet.py")
DEMO = "feature/demo/src/main/java/demo/Demo.kt"
THEME = "core/ui/src/main/java/com/justnpcx/starveil/core/ui/theme/"


def run(root: Path, rule: str) -> subprocess.CompletedProcess[str]:
    return subprocess.run(
        [sys.executable, str(SCRIPT), "--root", str(root), "--only", rule],
        capture_output=True,
        text=True,
    )


class RatchetFixtureTest(unittest.TestCase):
    def setUp(self) -> None:
        self._tmp = tempfile.TemporaryDirectory()
        self.root = Path(self._tmp.name)

    def tearDown(self) -> None:
        self._tmp.cleanup()

    def write(self, rel: str, content: str) -> None:
        path = self.root / rel
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content)

    def assert_red(self, rule: str, rel: str, content: str) -> None:
        self.write(rel, content)
        result = run(self.root, rule)
        self.assertEqual(
            1,
            result.returncode,
            f"{rule} should fail on fixture; stdout={result.stdout!r} stderr={result.stderr!r}",
        )
        self.assertIn(f"[{rule}]", result.stdout)

    def assert_green(self, rule: str, rel: str, content: str) -> None:
        self.write(rel, content)
        result = run(self.root, rule)
        self.assertEqual(
            0,
            result.returncode,
            f"{rule} should pass on clean fixture; stdout={result.stdout!r} stderr={result.stderr!r}",
        )

    def test_1_glyph_arrow_fails(self) -> None:
        self.assert_red("glyph-arrow", DEMO, 'val label = "›"\n')

    def test_1_glyph_arrow_string_resource_fails(self) -> None:
        self.assert_red(
            "glyph-arrow",
            "feature/demo/src/main/res/values/strings.xml",
            '<resources><string name="arrow">⌄</string></resources>\n',
        )

    def test_1_glyph_arrow_clean(self) -> None:
        self.assert_green(
            "glyph-arrow",
            DEMO,
            'val label = "Settings"\n// comment may mention ⌄ without being an icon\n',
        )

    def test_2_bare_sp_fails(self) -> None:
        self.assert_red("bare-sp", DEMO, "val size = 13.sp\n")

    def test_2_bare_sp_clean(self) -> None:
        self.assert_green(
            "bare-sp",
            DEMO,
            "val size = StarveilType.navLabel.fontSize\n",
        )

    def test_3_bare_dp_fails(self) -> None:
        self.assert_red("bare-dp", DEMO, "val gap = 12.dp\n")

    def test_3_bare_dp_clean(self) -> None:
        self.assert_green("bare-dp", DEMO, "val gap = StarveilSpacing.md\n")

    def test_4_hardcoded_hex_fails(self) -> None:
        self.assert_red("hardcoded-hex", DEMO, "val accent = Color(0xFF7868A4)\n")

    def test_4_hardcoded_hex_clean(self) -> None:
        self.assert_green("hardcoded-hex", DEMO, "val accent = StarveilColors.accent\n")

    def test_5_textstyle_without_fontfamily_fails(self) -> None:
        self.assert_red(
            "textstyle-fontfamily",
            DEMO,
            "val style = TextStyle(color = Color.Red, fontSize = StarveilType.caption.fontSize)\n",
        )

    def test_5_textstyle_with_fontfamily_clean(self) -> None:
        self.assert_green(
            "textstyle-fontfamily",
            DEMO,
            "val style = TextStyle(color = Color.Red, fontFamily = FontFamily.Default)\n",
        )

    def test_6_raw_m3_dialog_sheet_fails(self) -> None:
        self.assert_red(
            "raw-m3-dialog-sheet",
            DEMO,
            "val d = AlertDialog(onDismissRequest = {}, confirmButton = {})\n",
        )

    def test_6_raw_m3_sheet_fails(self) -> None:
        self.assert_red(
            "raw-m3-dialog-sheet",
            DEMO,
            "val s = ModalBottomSheet(onDismissRequest = {}, content = {})\n",
        )

    def test_6_raw_m3_shell_wrapper_clean(self) -> None:
        self.assert_green(
            "raw-m3-dialog-sheet",
            "core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/StarveilDialog.kt",
            "val d = AlertDialog(onDismissRequest = {}, confirmButton = {})\n",
        )

    def test_7_duplicate_color_token_fails(self) -> None:
        self.write(THEME + "A.kt", "val a = Color(0xFF112233)\n")
        self.assert_red("duplicate-color-token", THEME + "B.kt", "val b = Color(0xFF112233)\n")

    def test_7_duplicate_color_token_clean(self) -> None:
        self.write(THEME + "A.kt", "val a = Color(0xFF112233)\n")
        self.assert_green("duplicate-color-token", THEME + "B.kt", "val b = Color(0xFF445566)\n")

    def test_8_material_filled_icon_fails(self) -> None:
        self.assert_red("material-filled-icon", DEMO, "val icon = Icons.Filled.Home\n")

    def test_8_material_filled_icon_clean(self) -> None:
        self.assert_green("material-filled-icon", DEMO, "val icon = StarveilIcons.Home\n")


if __name__ == "__main__":
    unittest.main(verbosity=2)

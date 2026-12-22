#!/usr/bin/env python3
"""Frame-by-frame truth table for a tab-switch recording.

For every switch it asks three questions, and all three must agree on the
same frame:

  * did the **body** change? (the page is different)
  * is the **title word** on screen the new page's?
  * is the **lit dock word** the new page's?

The cut is anchored on the dock's lit word moving, because the body also
changes when a page finishes loading (the skeleton becomes the real list),
and that is not a switch. The body and the title then have to agree with
it on the same frame — that is what "a cut lands on one frame" means.

The 18x2dp indicator line is reported too. It slides over 150 ms by design
(§2.2), so at the cut it is still on its way; that is the expected one-frame
lag and it is listed as such.

See switchmeasure.py for the geometry.
"""

from __future__ import annotations

import sys

from switchmeasure import PAGES, Recording, difference


def main() -> int:
    rec = Recording()
    refs = rec.title_refs()
    cuts = rec.cuts()
    print(f"{len(rec.names)} frames, {len(cuts)} cuts at {[c + 1 for c in cuts]}")

    print("\ncut table")
    print("  frame   from -> to        body     title    lit word   indicator")
    bad = 0
    for i in cuts:
        page_before = PAGES[rec.lit[i - 1]]
        page_after = PAGES[rec.lit[i]]
        body_changed = difference(rec.bodies[i], rec.bodies[i - 1]) > 0.5
        title_now = PAGES[rec.title_of(i, refs)]
        title_before = PAGES[rec.title_of(i - 1, refs)]
        mark = rec.marks[i]
        slot = "-"
        if mark:
            centres = [k * 270 + 135 for k in range(4)]
            slot = str(min(range(4), key=lambda k: abs(((mark[0] + mark[1]) / 2) - centres[k])))
        ok = body_changed and title_now == page_after and title_before == page_before
        if not ok:
            bad += 1
        print(
            f"  {i + 1:5d}   {page_before:6s} -> {page_after:6s}  "
            f"{'changed' if body_changed else 'SAME   '}  {title_before:6s}->{title_now:6s}  "
            f"{rec.lit[i]}  slot {slot}  {'OK' if ok else 'MISMATCH'}"
        )
    print(f"\nmismatched cuts: {bad}")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())

#!/usr/bin/env python3
"""Ghost check for a tab-switch recording.

A ghost is the outgoing page's ink still on screen after the switch. The
naive version of this test — "how many of the outgoing page's ink pixels
are still ink on the cut frame?" — gives false alarms, because the outgoing
and incoming pages share the same skeleton (a title, cards, rows) and the
same ink lands in the same places.

So the reference is the incoming page as it settles: the pixels the settled
incoming page leaves blank must not carry ink on the cut frame. That is
exactly what a ghost would put there.

See switchmeasure.py for the geometry and for how the cut is found.
"""

from __future__ import annotations

import os
import sys

from PIL import Image

from switchmeasure import Recording

FRAME_DIR = "/tmp/z13frames"
INK = 200
# A ghost is a real one when more than this share of the outgoing ink shows
# up where the settled incoming page is blank.
GHOST_LIMIT = 0.02
THUMB = (108, 240)


def body_pixels(path: str) -> list[int]:
    with Image.open(path) as im:
        grey = im.convert("L").crop((0, 330, 1080, 2140)).resize(THUMB, Image.BILINEAR)
        return list(grey.getdata())


def main() -> int:
    rec = Recording()
    cuts = rec.cuts()
    print(f"{len(rec.names)} frames, {len(cuts)} cuts\n")

    # The body at the full thumbnail resolution, for the ghost check.
    names = rec.names
    bodies = []
    for name in names:
        bodies.append(body_pixels(os.path.join(FRAME_DIR, name)))

    print("  cut   outgoing ink   ghost   verdict")
    worst = 0.0
    for n, i in enumerate(cuts):
        settled = cuts[n + 1] - 1 if n + 1 < len(cuts) else len(bodies) - 1
        outgoing = bodies[i - 1]
        incoming = bodies[settled]
        cut = bodies[i]
        # The pixels the settled incoming page leaves blank.
        blank = [
            k
            for k in range(len(incoming))
            if incoming[k] >= INK and outgoing[k] < INK
        ]
        if not blank:
            print(f"  {i + 1:5d}   (no shared layout)")
            continue
        ghost = sum(1 for k in blank if cut[k] < INK) / len(blank)
        worst = max(worst, ghost)
        verdict = "clean" if ghost <= GHOST_LIMIT else "GHOST"
        print(f"  {i + 1:5d}   {len(blank):5d} px      {ghost * 100:5.2f}%   {verdict}")
    print(f"\nworst ghost: {worst * 100:.2f}% (limit {GHOST_LIMIT * 100:.0f}%)")
    return 1 if worst > GHOST_LIMIT else 0


if __name__ == "__main__":
    sys.exit(main())

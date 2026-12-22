#!/usr/bin/env python3
"""Shared frame measurement for the Z13 switch recordings.

Everything here is measured off the real device geometry (1080x2400):

  * which dock word is lit — the selected word is drawn in ink (near-black,
    ~24) at SemiBold, the others in ink2 (mid-grey, ~95), so the darkest
    pixel in each word's box is a binary answer, not a guess;
  * where the 18x2dp indicator line sits;
  * which page's title word is on screen;
  * the body thumbnail.

The cut is anchored on the **lit dock word changing**, not on the body
changing. The body also changes when a page finishes loading (the skeleton
becomes the real list), and that is not a switch; the dock's word is what a
switch actually moves.

Memory: one frame at a time, greyscale, downsampled; only the small crops
and the per-frame numbers are kept.
"""

from __future__ import annotations

import os

from PIL import Image

FRAME_DIR = "/tmp/z13frames"

TITLE_BOX = (30, 45, 520, 105)     # the title word
BODY_BOX = (0, 330, 1080, 2140)    # the page body
DOCK_WORD_ROWS = (2280, 2325)      # the four words
INDICATOR_ROWS = (2330, 2355)      # the short line
INK = 200
SELECTED_MAX = 60                  # ink is ~24, ink2 is ~95
BODY_THUMB = (64, 96)
TITLE_THUMB = (48, 12)

# The dock order, and the page each word opens.
PAGES = ("home", "nodes", "rules", "more")


def frame_files(frame_dir: str = FRAME_DIR) -> list[str]:
    out = [n for n in os.listdir(frame_dir) if n.startswith("f") and n.endswith(".png")]
    out.sort()
    return out


def load(path: str):
    with Image.open(path) as im:
        return im.convert("L")


def body_thumb(grey) -> list[float]:
    return list(grey.crop(BODY_BOX).resize(BODY_THUMB, Image.BILINEAR).getdata())


def title_crop(grey) -> list[float]:
    return list(grey.crop(TITLE_BOX).resize(TITLE_THUMB, Image.BILINEAR).getdata())


def dock_words(grey) -> list[tuple[int, int]]:
    """(darkest pixel, ink count) for each of the four dock words."""
    px = grey.load()
    quarter = grey.width // 4
    out = []
    for i in range(4):
        darkest = 255
        count = 0
        for y in range(DOCK_WORD_ROWS[0], DOCK_WORD_ROWS[1]):
            for x in range(i * quarter, (i + 1) * quarter):
                v = px[x, y]
                if v < INK:
                    count += 1
                    if v < darkest:
                        darkest = v
        out.append((darkest, count))
    return out


def indicator_span(grey) -> tuple[int, int] | None:
    px = grey.load()
    xs = [
        x
        for y in range(INDICATOR_ROWS[0], INDICATOR_ROWS[1])
        for x in range(grey.width)
        if px[x, y] < INK
    ]
    if not xs:
        return None
    return min(xs), max(xs)


def difference(a: list[float], b: list[float]) -> float:
    if len(a) != len(b):
        return 99.0
    return sum(abs(x - y) for x, y in zip(a, b)) / len(a)


class Recording:
    """Every frame of a recording, measured once and kept small."""

    def __init__(self, frame_dir: str = FRAME_DIR):
        self.names = frame_files(frame_dir)
        self.bodies: list[list[float]] = []
        self.titles: list[list[float]] = []
        self.docks: list[list[tuple[int, int]]] = []
        self.marks: list[tuple[int, int] | None] = []
        for name in self.names:
            grey = load(os.path.join(frame_dir, name))
            self.bodies.append(body_thumb(grey))
            self.titles.append(title_crop(grey))
            self.docks.append(dock_words(grey))
            self.marks.append(indicator_span(grey))
        self.lit = [self._lit(d) for d in self.docks]

    @staticmethod
    def _lit(d: list[tuple[int, int]]) -> int:
        return min(range(4), key=lambda i: d[i][0])

    def cuts(self) -> list[int]:
        """The frames the lit dock word moved on.

        A page that finishes loading changes the body without being a
        switch, so the body is not the signal here — the dock's word is.
        """
        out: list[int] = []
        for i in range(1, len(self.lit)):
            if self.lit[i] != self.lit[i - 1]:
                out.append(i)
        return out

    def title_refs(self) -> dict[int, list[float]]:
        """Each page's title crop, learned from the recording itself.

        The frames where a dock word is lit belong to that page, so the
        title crop that shows up most often in them is the page's title.
        """
        refs: dict[int, list[float]] = {}
        for word in range(4):
            counts: dict[bytes, tuple[list[float], int]] = {}
            for i, lit in enumerate(self.lit):
                if lit != word:
                    continue
                key = bytes(int(v) for v in self.titles[i])
                if key in counts:
                    crop, n = counts[key]
                    counts[key] = (crop, n + 1)
                else:
                    counts[key] = (self.titles[i], 1)
            if not counts:
                continue
            best = max(counts.values(), key=lambda t: t[1])
            refs[word] = best[0]
        return refs

    def title_of(self, index: int, refs: dict[int, list[float]]) -> int:
        crop = self.titles[index]
        return min(refs, key=lambda w: difference(crop, refs[w]))

#!/usr/bin/env python3
"""The Android app's font must cover every language we ship, and its licence must ship with it.

A missing letter doesn't crash: the phone quietly draws it in another font, which is easy to miss.
Run: python3 Tools/test_app_font.py
"""
import re
import struct
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "android/app/src/main/res"
LICENCES = ROOT / "android/app/src/main/assets/licenses"

# Pictures rather than letters. The phone's own font draws these, as it does Chinese.
SYMBOLS = set("Δ✓✦\u200b")


def tables(data):
    count = struct.unpack(">H", data[4:6])[0]
    rows = (struct.unpack(">4sLLL", data[12 + i * 16:28 + i * 16]) for i in range(count))
    return {tag.decode(): data[start:start + size] for tag, _, start, size in rows}


def characters(cmap):
    """Every code point the font maps to a real glyph (cmap formats 4 and 12)."""
    found = set()
    for i in range(struct.unpack(">H", cmap[2:4])[0]):
        sub = cmap[struct.unpack(">L", cmap[8 + i * 8:12 + i * 8])[0]:]
        kind = struct.unpack(">H", sub[:2])[0]
        if kind == 12:
            for g in range(struct.unpack(">L", sub[12:16])[0]):
                first, last, glyph = struct.unpack(">LLL", sub[16 + g * 12:28 + g * 12])
                found.update(c for c in range(first, last + 1) if glyph + c - first)
        elif kind == 4:
            n = struct.unpack(">H", sub[6:8])[0] // 2
            read = lambda at: struct.unpack(f">{n}H", sub[at:at + 2 * n])
            ends, starts = read(14), read(16 + 2 * n)
            deltas, offsets = read(16 + 4 * n), read(16 + 6 * n)
            for s in range(n):
                for c in range(starts[s], min(ends[s], 0xFFFE) + 1):
                    glyph = c
                    if offsets[s]:
                        at = 16 + 6 * n + 2 * s + offsets[s] + 2 * (c - starts[s])
                        glyph = struct.unpack(">H", sub[at:at + 2])[0]
                    if glyph and (glyph + deltas[s]) & 0xFFFF:
                        found.add(c)
    return found


class AppFontTest(unittest.TestCase):
    def setUp(self):
        self.fonts = sorted((RES / "font").glob("*.ttf"))
        self.assertTrue(self.fonts)

    def test_covers_every_language(self):
        for font in self.fonts:
            have = characters(tables(font.read_bytes())["cmap"])
            for strings in sorted(RES.glob("values*/strings.xml")):
                if strings.parent.name == "values-zh":
                    continue
                text = re.sub(r"<!--.*?-->", "", strings.read_text(encoding="utf-8"), flags=re.S)
                missing = {c for c in text if ord(c) > 32 and ord(c) not in have} - SYMBOLS
                self.assertEqual(set(), missing, f"{font.name} lacks letters used in {strings.parent.name}")

    def test_has_equal_width_digits_and_weights(self):
        for font in self.fonts:
            parts = tables(font.read_bytes())
            self.assertIn(b"tnum", parts["GSUB"], f"{font.name}: live numbers would jiggle")
            self.assertIn(b"wght", parts["fvar"], f"{font.name}: needs every weight in one file")

    def test_licence_ships_and_is_credited(self):
        names = {f.stem.split("_")[0] for f in self.fonts}
        self.assertEqual(names, {f.name.removesuffix("-OFL.txt").lower() for f in LICENCES.glob("*-OFL.txt")})
        notice = (ROOT / "NOTICE").read_text(encoding="utf-8").lower()
        for name in names:
            self.assertIn(f"{name} — https://", notice)


if __name__ == "__main__":
    unittest.main()

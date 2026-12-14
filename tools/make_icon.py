#!/usr/bin/env python3
"""Draws assets/icon.png.

Drawn at four times the final size and scaled down with LANCZOS, so the
rounded pill, the disc and the battery outline come out smooth at 256 px.
Run from the repository root: python tools/make_icon.py
"""

import os

from PIL import Image, ImageDraw

SIZE = 256
SCALE = 4

TOP = (0xF9, 0xB7, 0x4C)
BOTTOM = (0xD9, 0x7F, 0x21)
PILL = (0x1D, 0x24, 0x29)
DISC = (0x59, 0xAE, 0xAA)
GLYPH = (0xFF, 0xFF, 0xFF)
OUTLINE = (0xD8, 0xE0, 0xE4)


def s(value):
    return int(round(value * SCALE))


def background():
    side = SIZE * SCALE
    image = Image.new("RGB", (side, side))
    draw = ImageDraw.Draw(image)
    for y in range(side):
        t = y / (side - 1)
        draw.line(
            [(0, y), (side - 1, y)],
            fill=(
                round(TOP[0] + (BOTTOM[0] - TOP[0]) * t),
                round(TOP[1] + (BOTTOM[1] - TOP[1]) * t),
                round(TOP[2] + (BOTTOM[2] - TOP[2]) * t),
            ),
        )
    return image


def rounded(draw, box, radius, fill):
    draw.rounded_rectangle([s(v) for v in box], radius=s(radius), fill=fill)


def main():
    image = background()
    draw = ImageDraw.Draw(image)

    # Dark pill that holds the battery.
    rounded(draw, (20, 89, 235, 167), 39, PILL)

    # Teal disc at the pill's left end.
    cx, cy, r = 67.5, 128, 36
    draw.ellipse([s(cx - r), s(cy - r), s(cx + r), s(cy + r)], fill=DISC)

    # White battery: body, cap, and a light stroke for definition on the teal.
    body = (cx - 14, cy - 21, cx + 14, cy + 22)
    cap = (cx - 6, cy - 27, cx + 6, cy - 20)
    rounded(draw, cap, 2.5, GLYPH)
    rounded(draw, body, 6, GLYPH)
    draw.rounded_rectangle(
        [s(v) for v in body], radius=s(6), outline=OUTLINE, width=s(3)
    )
    draw.rounded_rectangle(
        [s(v) for v in cap], radius=s(2.5), outline=OUTLINE, width=s(3)
    )

    # A filled level band so the glyph reads as a battery, not a box.
    rounded(draw, (cx - 9, cy - 6, cx + 9, cy + 16), 3.5, DISC)

    # Outlined low battery on the right, as the family's right-hand glyphs are drawn.
    draw.rounded_rectangle([s(v) for v in (150, 113, 186, 143)], radius=s(4), outline=OUTLINE, width=s(3))
    rounded(draw, (187, 122, 192, 134), 1.5, OUTLINE)
    rounded(draw, (156, 119, 163, 137), 1.5, OUTLINE)

    icon = image.resize((SIZE, SIZE), Image.LANCZOS).convert("RGBA")
    out = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "assets", "icon.png")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    icon.save(out, "PNG", optimize=True)
    print("wrote", out, icon.size, os.path.getsize(out), "bytes")


if __name__ == "__main__":
    main()

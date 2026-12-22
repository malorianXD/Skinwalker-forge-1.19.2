#!/usr/bin/env python3
"""Generates 16x16 pixel-art textures for the Skinwalker Game Table block."""
import os
import sys

if os.path.isdir("/tmp/pydeps") and "/tmp/pydeps" not in sys.path:
    sys.path.insert(0, "/tmp/pydeps")

from PIL import Image

OUT_DIR = os.path.join("src", "main", "resources", "assets", "skinwalker", "textures", "block")


def make_top():
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    wood_dark = (68, 42, 23, 255)
    wood_mid = (98, 63, 34, 255)
    wood_hi = (124, 83, 46, 255)
    brass = (196, 162, 74, 255)
    felt_a = (28, 76, 48, 255)
    felt_b = (33, 86, 54, 255)
    felt_border = (21, 58, 36, 255)
    felt_line = (166, 146, 86, 255)
    card_bg = (232, 222, 198, 255)
    card_red = (168, 46, 46, 255)
    die_bg = (218, 208, 186, 255)
    die_pip = (42, 30, 22, 255)

    for y in range(16):
        for x in range(16):
            if x in (0, 15) or y in (0, 15):
                px[x, y] = wood_dark if (x + y) % 4 == 0 else wood_mid
            elif x in (1, 14) or y in (1, 14):
                px[x, y] = wood_hi if (x in (1,) and y < 14) or (y == 1 and x < 14) else wood_dark
            elif x in (2, 13) or y in (2, 13):
                px[x, y] = felt_border
            else:
                px[x, y] = felt_a if ((x * 3 + y * 5) % 3 == 0) else felt_b

    # Brass corner studs
    for cx, cy in [(1, 1), (14, 1), (1, 14), (14, 14)]:
        px[cx, cy] = brass

    # Subtle gold inner stitching
    for i in range(4, 12, 2):
        px[i, 3] = felt_line
        px[i, 12] = felt_line
    for j in range(4, 12, 2):
        px[3, j] = felt_line
        px[12, j] = felt_line

    # Tiny playing card resting on felt
    for y in range(6, 11):
        for x in range(5, 8):
            px[x, y] = card_bg
    px[6, 8] = card_red

    # Tiny bone die resting beside card
    for y in range(6, 9):
        for x in range(9, 12):
            px[x, y] = die_bg
    px[9, 6] = die_pip
    px[11, 8] = die_pip
    px[10, 7] = die_pip

    img.save(os.path.join(OUT_DIR, "game_table_top.png"))


def make_side():
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    wood_dark = (58, 36, 19, 255)
    wood_mid = (92, 58, 31, 255)
    wood_hi = (118, 78, 42, 255)
    felt_trim = (30, 82, 52, 255)
    panel = (46, 28, 16, 255)
    brass = (188, 154, 70, 255)

    for y in range(16):
        for x in range(16):
            if y == 0:
                px[x, y] = felt_trim
            elif y in (1, 2):
                px[x, y] = wood_hi if y == 1 else wood_mid
            elif y == 3:
                px[x, y] = wood_dark
            elif x < 2 or x >= 14:
                px[x, y] = wood_mid if (x in (1, 14)) else wood_dark
            elif y >= 13:
                px[x, y] = panel
            elif y in (4, 5, 6):
                px[x, y] = wood_mid if ((x + y) % 3 != 0) else wood_dark
            else:
                px[x, y] = panel if (3 <= x <= 12 and 8 <= y <= 13) else wood_dark
    # Subtle brass drawer handle / trim
    px[7, 5] = brass
    px[8, 5] = brass
    img.save(os.path.join(OUT_DIR, "game_table_side.png"))


def make_bottom():
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    c1 = (78, 50, 27, 255)
    c2 = (66, 41, 22, 255)
    c3 = (90, 58, 32, 255)
    for y in range(16):
        for x in range(16):
            if y % 4 == 0:
                px[x, y] = c2
            elif (x + y * 2) % 5 == 0:
                px[x, y] = c3
            else:
                px[x, y] = c1
    img.save(os.path.join(OUT_DIR, "game_table_bottom.png"))


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    make_top()
    make_side()
    make_bottom()
    print("Generated game table textures in", OUT_DIR)


if __name__ == "__main__":
    main()

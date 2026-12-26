"""Generates the launcher icon for the installer app (reuses the add-on PNG writer)."""

import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "tools"))
from gen_assets import write_png  # noqa: E402

SIZE = 192
RADIUS = 30

BG = (29, 20, 9, 255)
EDGE = (58, 42, 21, 255)
GOLD = (247, 211, 90, 255)
GOLD_DARK = (196, 145, 24, 255)
WOOD = (139, 90, 43, 255)
WOOD_DARK = (94, 58, 26, 255)
CLEAR = (0, 0, 0, 0)


def in_rounded(x, y):
    for cx, cy in ((RADIUS, RADIUS), (SIZE - RADIUS, RADIUS), (RADIUS, SIZE - RADIUS), (SIZE - RADIUS, SIZE - RADIUS)):
        if (x < RADIUS or x > SIZE - RADIUS) and (y < RADIUS or y > SIZE - RADIUS):
            if (x - cx) ** 2 + (y - cy) ** 2 > RADIUS ** 2:
                return False
    return True


def icon():
    px = [[CLEAR] * SIZE for _ in range(SIZE)]
    for y in range(SIZE):
        for x in range(SIZE):
            if in_rounded(x, y):
                border = x < 3 or y < 3 or x > SIZE - 4 or y > SIZE - 4
                px[y][x] = EDGE if border else BG

    # tray
    for y in range(132, 156):
        for x in range(44, 148):
            edge = y in (132, 155) or x in (44, 147)
            px[y][x] = WOOD_DARK if edge else WOOD

    # arrow shaft
    for y in range(40, 116):
        for x in range(88, 104):
            px[y][x] = GOLD_DARK if x in (88, 103) else GOLD

    # arrow head
    for step in range(22):
        for x in range(88 - step, 104 + step):
            y = 116 + step
            if 0 <= y < SIZE:
                px[y][x] = GOLD_DARK if step == 21 else GOLD

    return px


def main():
    out = Path(__file__).resolve().parent / "res" / "drawable" / "ic_launcher.png"
    write_png(out, icon())
    print(f"wrote {out}")


if __name__ == "__main__":
    main()

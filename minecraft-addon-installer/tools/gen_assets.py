"""Generates the pack icons and the wand item texture as raw PNG files (no PIL needed)."""

import struct
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

TRANSPARENT = (0, 0, 0, 0)
WOOD = (139, 90, 43, 255)
WOOD_DARK = (94, 58, 26, 255)
GOLD = (247, 211, 90, 255)
GOLD_DARK = (196, 145, 24, 255)
GEM = (90, 235, 235, 255)
GEM_DARK = (36, 158, 178, 255)
OUTLINE = (26, 20, 12, 255)
STONE = (58, 48, 42, 255)
BACKDROP = (24, 18, 32, 255)


def write_png(path, rows):
    height = len(rows)
    width = len(rows[0])
    raw = b"".join(b"\x00" + b"".join(bytes(px) for px in row) for row in rows)

    def chunk(tag, data):
        return (
            struct.pack(">I", len(data))
            + tag
            + data
            + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)
        )

    png = (
        b"\x89PNG\r\n\x1a\n"
        + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
        + chunk(b"IDAT", zlib.compress(raw, 9))
        + chunk(b"IEND", b"")
    )
    Path(path).parent.mkdir(parents=True, exist_ok=True)
    Path(path).write_bytes(png)


def blank(size, colour=TRANSPARENT):
    return [[colour for _ in range(size)] for _ in range(size)]


def wand_texture():
    px = blank(16)

    # shaft running bottom-left to top-right
    for i in range(10):
        row, col = 14 - i, 1 + i
        px[row][col] = WOOD
        if row + 1 < 16:
            px[row + 1][col] = WOOD_DARK

    # gold collar under the gem
    for row, col in ((4, 11), (5, 11), (4, 12), (5, 12)):
        px[row][col] = GOLD
    px[3][12] = GOLD_DARK
    px[6][11] = GOLD_DARK

    # gem head
    for row, col in ((1, 11), (1, 12), (1, 13), (2, 12), (3, 12), (2, 11), (2, 13), (0, 12)):
        px[row][col] = GEM
    px[1][12] = GEM_DARK
    px[0][11] = OUTLINE
    px[0][13] = OUTLINE
    px[3][13] = OUTLINE
    px[2][10] = OUTLINE
    px[4][10] = OUTLINE

    # soft outline around the lower shaft
    for i in range(10):
        row, col = 14 - i, 1 + i
        if row + 1 < 16 and col - 1 >= 0 and px[row + 1][col - 1] == TRANSPARENT:
            px[row + 1][col - 1] = OUTLINE

    return px


def pack_icon(size=128):
    px = blank(size, BACKDROP)
    letters = {
        "T": ["###", ".#.", ".#.", ".#.", ".#."],
        "A": [".#.", "#.#", "###", "#.#", "#.#"],
        "H": ["#.#", "#.#", "###", "#.#", "#.#"],
    }
    word = [["".join(letters[ch][row]) for ch in "TAHA"] for row in range(5)]
    rows = [".".join(part for part in line) for line in word]

    cell = 8
    width = len(rows[0]) * cell
    height = len(rows) * cell
    left = (size - width) // 2
    top = (size - height) // 2

    for ry, line in enumerate(rows):
        for cx, char in enumerate(line):
            if char != "#":
                continue
            for dy in range(cell):
                for dx in range(cell):
                    y = top + ry * cell + dy
                    x = left + cx * cell + dx
                    edge = dy in (0, cell - 1) or dx in (0, cell - 1)
                    px[y][x] = GOLD_DARK if edge else GOLD

    for x in range(size):
        px[0][x] = STONE
        px[size - 1][x] = STONE
    for y in range(size):
        px[y][0] = STONE
        px[y][size - 1] = STONE

    return px


def main():
    write_png(ROOT / "resource_pack/textures/items/taha_wand.png", wand_texture())
    icon = pack_icon()
    write_png(ROOT / "behavior_pack/pack_icon.png", icon)
    write_png(ROOT / "resource_pack/pack_icon.png", icon)
    print("assets written")


if __name__ == "__main__":
    main()

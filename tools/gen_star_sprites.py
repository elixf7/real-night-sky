"""Generates src/main/resources/assets/realnightsky/textures/sky/star_sprites.png (32x32, white + alpha).
Layout must match src/main/java/io/github/elixf7/realnightsky/render/StarSprite.java.

Stars are drawn as solid rectangles (Complementary-style, D-011 revised 2026-11-23), so the sheet only needs a
solid block for them plus two small debug sprites. Sprites are separated by empty texels (LINEAR sampling).
Run from the repo root: python tools/gen_star_sprites.py
"""
import math
import struct
import zlib

N = 32
px = [[0] * N for _ in range(N)]


def put(x, y, a):
    px[y][x] = max(px[y][x], int(round(min(1.0, a) * 255)))


# SOLID: 3x3 block at (0,0), sampled only at its center texel (1,1)
for y in range(3):
    for x in range(3):
        put(x, y, 1.0)

# PLANET: 2x2 at (4,0)
put(4, 0, 1.0)
put(5, 0, 1.0)
put(4, 1, 0.85)
put(5, 1, 0.85)

# MARKER: 8x8 disc at (8,0), debug only
for y in range(8):
    for x in range(8):
        r = math.hypot(x - 3.5, y - 3.5)
        if r <= 3.6:
            put(8 + x, y, 1.0 if r < 2.2 else 0.55)

FILTER_NONE = bytes([0])
rows = b"".join(FILTER_NONE + b"".join(bytes([255, 255, 255, a]) for a in row) for row in px)


def chunk(tag, data):
    return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)


PNG_SIGNATURE = bytes([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A])
png = (PNG_SIGNATURE
       + chunk(b"IHDR", struct.pack(">IIBBBBB", N, N, 8, 6, 0, 0, 0))
       + chunk(b"IDAT", zlib.compress(rows, 9))
       + chunk(b"IEND", b""))
with open("src/main/resources/assets/realnightsky/textures/sky/star_sprites.png", "wb") as f:
    f.write(png)

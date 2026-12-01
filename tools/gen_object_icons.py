"""Generates Real Night Sky's pixel-art GUI sprites (Phase 7): object icons for info cards and the spyglass frame.

Output (all our own art, MIT like the code):
  src/main/resources/assets/realnightsky/textures/gui/sprites/object/<name>.png   16x16 icons
  src/main/resources/assets/realnightsky/textures/gui/sprites/scope/frame.png     32x32 nine-slice frame (+ .mcmeta)
  src/main/resources/assets/realnightsky/textures/gui/sprites/scope/notch.png     notch marks for the frame's side middles
  build/icon_preview.png                                                       every icon at 4x, for review

Run from the repo root:  python tools/gen_object_icons.py   (no dependencies: writes PNGs with zlib)

Style: like Minecraft item sprites. A dark outline (a darker shade of the neighboring color), 3-4 shades,
light from the top left. Star icons come in the 7 star colors x 3 sizes (star, giant, supergiant).
"""
import json
import math
import os
import struct
import zlib

OUT = "src/main/resources/assets/realnightsky/textures/gui/sprites"
N = 16


# ---------- tiny PNG writer ----------
def write_png(path, pixels, width, height):
    """pixels: list of rows, each a list of (r, g, b, a) or None (transparent)."""
    raw = bytearray()
    for row in pixels:
        raw.append(0)
        for p in row:
            raw.extend(p if p else (0, 0, 0, 0))

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)

    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n")
        f.write(chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)))
        f.write(chunk(b"IDAT", zlib.compress(bytes(raw), 9)))
        f.write(chunk(b"IEND", b""))


# ---------- colors ----------
def rgb(h):
    n = int(h[1:], 16)
    return [(n >> 16) & 255, (n >> 8) & 255, n & 255]


def hx(c):
    return "#" + "".join(f"{max(0, min(255, round(v))):02x}" for v in c)


def mul(h, f):
    return hx([v * f for v in rgb(h)])


def mix(a, b, t):
    A, B = rgb(a), rgb(b)
    return hx([A[i] + (B[i] - A[i]) * t for i in range(3)])


def grid():
    return [[None] * N for _ in range(N)]


def outline(G, f=0.38):
    O = grid()
    for y in range(N):
        for x in range(N):
            if G[y][x]:
                continue
            for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                nx, ny = x + ox, y + oy
                if 0 <= nx < N and 0 <= ny < N and G[ny][nx]:
                    O[y][x] = mul(G[ny][nx], f)
                    break
    for y in range(N):
        for x in range(N):
            if O[y][x] and not G[y][x]:
                G[y][x] = O[y][x]
    return G


# ---------- shapes ----------
STAR_COLORS = {
    "blue": "#9db4ff", "blue_white": "#bcd0ff", "white": "#e4ecff", "yellow_white": "#fff6dc",
    "yellow": "#ffe58a", "orange": "#ffb560", "red": "#ff7a52",
}


def sparkle(G, cx, cy, base, size):
    """size 0 tiny, 1 normal, 2 giant, 3 supergiant."""
    arm, core, half = [2, 5, 6, 7][size], [0, 1, 2, 3][size], [0, 2, 3, 3][size]
    for y in range(N):
        for x in range(N):
            dx, dy = abs(x - cx), abs(y - cy)
            d = dx + dy
            inside = (d <= core or (dx == 0 and dy <= arm) or (dy == 0 and dx <= arm)
                      or (size > 0 and dx <= 1 and dy <= half and d <= half + 1)
                      or (size > 0 and dy <= 1 and dx <= half and d <= half + 1))
            if not inside:
                continue
            if d == 0:
                c = "#ffffff"
            elif d <= core:
                c = mix(base, "#ffffff", 0.55)
            elif max(dx, dy) >= arm - 1:
                c = mul(base, 0.82)
            else:
                c = base
            if size == 0 and d == 1:
                c = mix(base, "#ffffff", 0.3)
            G[y][x] = c
    if size == 3:
        for y in range(N):
            for x in range(N):
                dx, dy = abs(x - cx), abs(y - cy)
                if not G[y][x] and dx + dy == core + 3 and dx > 0 and dy > 0 and (x + y) % 2 == 0:
                    G[y][x] = mul(base, 0.6)
    return G


def disc(G, r, tones, cx=7.5, cy=7.5, feature=None):
    for y in range(N):
        for x in range(N):
            nx, ny = (x - cx) / r, (y - cy) / r
            rr = nx * nx + ny * ny
            if rr > 1:
                continue
            nz = math.sqrt(1 - rr)
            t = (-0.55 * nx - 0.6 * ny + 0.58 * nz)
            t = max(0.0, min(0.999, (t + 0.25) / 1.2))
            c = tones[int(t * len(tones))]
            if feature:
                f = feature(x, y, nx, ny, t)
                if f:
                    c = f
            G[y][x] = c
    return G


def star(color, size):
    return outline(sparkle(grid(), 7, 7, STAR_COLORS[color], size))


def white_dwarf():
    return outline(sparkle(grid(), 7, 7, "#cfe0ff", 0))


def double_star():
    G = grid()
    sparkle(G, 5, 6, STAR_COLORS["orange"], 1)
    sparkle(G, 11, 11, STAR_COLORS["blue"], 0)
    return outline(G)


def variable_star(color):
    G = sparkle(grid(), 7, 6, STAR_COLORS[color], 1)
    for x, y in ((2, 14), (3, 13), (4, 13), (5, 14), (6, 15), (7, 15), (8, 14), (9, 13), (10, 13), (11, 14), (12, 15), (13, 15)):
        G[y][x] = "#ffd27f"
    return outline(G)


def mercury():
    return outline(disc(grid(), 5.5, ["#4a4440", "#7a716a", "#a69c92", "#cfc6bb"],
                        feature=lambda x, y, nx, ny, t: "#5d5650" if (x, y) in ((6, 5), (9, 9), (5, 10)) else None))


def venus():
    return outline(disc(grid(), 6.5, ["#9a7b3e", "#d1b26a", "#ecd9a0", "#fff4d0"],
                        feature=lambda x, y, nx, ny, t: "#e0c584" if (y == 6 and 3 < x < 9) or (y == 10 and x > 6) else None))


def mars():
    def f(x, y, nx, ny, t):
        if ny < -0.78:
            return "#f4eee8"
        if (x, y) in ((6, 8), (7, 8), (9, 10)):
            return "#8a3317"
        return None
    return outline(disc(grid(), 5.5, ["#6e2513", "#a8401f", "#d0612f", "#f08a52"], feature=f))


def jupiter():
    tones = ["#6d4f36", "#a5835f", "#d6bf98", "#f3e6cc"]

    def f(x, y, nx, ny, t):
        if y == 10 and x in (10, 11):
            return "#c2512f"
        if y in (4, 7, 10, 12):
            return mix(tones[int(t * 4)], "#8a5a35", 0.45)
        return None
    return outline(disc(grid(), 7.2, tones, feature=f))


def saturn():
    G = grid()
    tones = ["#7a6236", "#b8995a", "#e2c98d", "#fbeec4"]

    def ring(x, y):
        a = -0.38
        X = (x - 7.5) * math.cos(a) - (y - 7.5) * math.sin(a)
        Y = (x - 7.5) * math.sin(a) + (y - 7.5) * math.cos(a)
        return (X / 7.6) ** 2 + (Y / 2.5) ** 2, Y
    for y in range(N):
        for x in range(N):
            e, Y = ring(x, y)
            if 0.55 < e < 1.05 and Y < 0:
                G[y][x] = "#cdb47c" if e < 0.8 else "#9c834f"
    disc(G, 4.6, tones)
    for y in range(N):
        for x in range(N):
            e, Y = ring(x, y)
            if 0.55 < e < 1.05 and Y >= 0:
                G[y][x] = "#e8d39c" if e < 0.8 else "#b39a62"
    return outline(G)


def uranus():
    return outline(disc(grid(), 5.5, ["#3f7d86", "#6fb3bb", "#9fd8dc", "#d2f3f2"]))


def neptune():
    def f(x, y, nx, ny, t):
        if (x, y) == (9, 9):
            return "#1a2668"
        if y == 6 and 4 <= x <= 6:
            return "#c8d8ff"
        return None
    return outline(disc(grid(), 5.5, ["#1d2f8a", "#3150c2", "#4f78e6", "#86a8ff"], feature=f))


def moon_io():
    spots = {(6, 6), (9, 8), (7, 10), (10, 5)}
    return outline(disc(grid(), 5.0, ["#8a6a1e", "#c9a63a", "#e8d070", "#f6e9a4"],
                        feature=lambda x, y, nx, ny, t: "#c8783a" if (x, y) in spots else ("#a33e1e" if (x, y) == (8, 7) else None)))


def moon_europa():
    def f(x, y, nx, ny, t):
        if (x + 2 * y) % 7 == 0 or (2 * x - y) % 9 == 0:
            return "#a0705a"  # the reddish cracks across its ice
        return None
    return outline(disc(grid(), 4.6, ["#8c8476", "#c9c0ae", "#e9e2d2", "#fbf7ee"], feature=f))


def moon_ganymede():
    def f(x, y, nx, ny, t):
        if math.sin(nx * 5 + 1) + math.cos(ny * 4) > 1.0:
            return "#6e6254"  # darker old terrain
        return None
    return outline(disc(grid(), 6.0, ["#6b6359", "#9c9182", "#c3b8a6", "#e2d9ca"], feature=f))


def moon_callisto():
    craters = {(5, 6), (9, 5), (8, 9), (6, 10), (10, 9)}
    return outline(disc(grid(), 5.5, ["#3e372f", "#5e554a", "#7f7466", "#9d9283"],
                        feature=lambda x, y, nx, ny, t: "#d8d0c2" if (x, y) in craters else None))


def moon_titan():
    return outline(disc(grid(), 5.6, ["#8a5a1c", "#c48a34", "#e0a850", "#f2c878"],
                        feature=lambda x, y, nx, ny, t: "#f6d79a" if nx * nx + ny * ny > 0.75 and ny < 0 else None))


def moon_rhea():
    craters = {(5, 6), (9, 6), (7, 9), (10, 10), (6, 11)}
    return outline(disc(grid(), 4.8, ["#6c6a66", "#a3a09a", "#cfccc6", "#ecebe8"],
                        feature=lambda x, y, nx, ny, t: "#8a8782" if (x, y) in craters else None))


def moon_tethys():
    # Odysseus, the giant crater
    return outline(disc(grid(), 4.4, ["#77746f", "#b3b0aa", "#dcdad5", "#f6f5f2"],
                        feature=lambda x, y, nx, ny, t: "#9d9a94" if (nx + 0.3) ** 2 + (ny + 0.25) ** 2 < 0.16 else None))


def moon_dione():
    # the bright ice cliffs ("wisps") on its trailing side
    return outline(disc(grid(), 4.4, ["#6e6c68", "#a6a39d", "#cfccc6", "#eae9e5"],
                        feature=lambda x, y, nx, ny, t: "#fbfbfa" if nx > 0.15 and (x + y) % 3 == 0 else None))


def moon_iapetus():
    # two-faced: dark leading half, bright trailing half
    def f(x, y, nx, ny, t):
        return "#3a3028" if nx < -0.05 else None
    return outline(disc(grid(), 4.8, ["#7d766c", "#b9b2a6", "#ddd6ca", "#f2ede4"], feature=f))


def moon_enceladus():
    # brilliant white, blue "tiger stripes" near the south pole
    return outline(disc(grid(), 3.8, ["#a9b4ba", "#dfe6ea", "#f6f9fa", "#ffffff"],
                        feature=lambda x, y, nx, ny, t: "#8fc0dc" if ny > 0.45 and x % 2 == 0 else None))


def moon_titania():
    return outline(disc(grid(), 5.0, ["#5a5550", "#8a837c", "#b0a8a0", "#cfc8c0"],
                        feature=lambda x, y, nx, ny, t: "#6f6862" if abs(nx * 0.8 - ny + 0.1) < 0.12 else None))


def moon_oberon():
    craters = {(6, 6), (9, 8), (7, 10)}
    return outline(disc(grid(), 4.8, ["#4f4740", "#7a6f66", "#9c9087", "#bab0a6"],
                        feature=lambda x, y, nx, ny, t: "#3a332e" if (x, y) in craters else None))


def moon_triton():
    # pinkish, with a pale southern cap and "cantaloupe" terrain
    def f(x, y, nx, ny, t):
        if ny > 0.35:
            return "#f6e8e0"
        return "#b8968a" if (x * 3 + y * 5) % 7 == 0 else None
    return outline(disc(grid(), 5.2, ["#7e6660", "#b89c92", "#d8bcb2", "#efdcd4"], feature=f))


def pluto():
    def f(x, y, nx, ny, t):
        # Tombaugh Regio, the pale "heart"
        hx, hy = nx + 0.15, ny - 0.1
        if (hx * hx + (hy - abs(hx) * 0.8) ** 2) < 0.16:
            return "#f3e6d4"
        return None
    return outline(disc(grid(), 5.0, ["#5e4a3a", "#9a7e64", "#c9ab8c", "#e2cdb3"], feature=f))


def nebula():
    G = grid()
    for y in range(N):
        for x in range(N):
            v = (math.sin(x * 0.9 + 1) + math.sin(y * 0.8 + x * 0.3) + math.cos((x - y) * 0.55) + 1.6
                 - ((x - 7.5) ** 2 + (y - 7.5) ** 2) / 16)
            if v > 1.6:
                G[y][x] = "#ffb3d9"
            elif v > 0.9:
                G[y][x] = "#e0569a"
            elif v > 0.35 and (x + y) % 2 == 0:
                G[y][x] = "#8a3d8f"
            elif v > -0.1 and (x + y) % 4 == 0:
                G[y][x] = "#4b2a6b"
    G[5][10] = "#ffffff"
    G[11][4] = "#ffffff"
    return G


def planetary_nebula():
    G = grid()
    for y in range(N):
        for x in range(N):
            r = math.hypot(x - 7.5, y - 7.5)
            if 4.4 < r < 6.6:
                G[y][x] = "#2f9e8c" if r > 5.6 else "#7ee0c5"
            elif 1 < r <= 4.4 and (x + y) % 2 == 0:
                G[y][x] = "#2a5d6b"
    G[7][7] = G[8][8] = "#ffffff"
    G[7][8] = G[8][7] = "#bfefff"
    return outline(G, 0.45)


def galaxy():
    G = grid()
    for y in range(N):
        for x in range(N):
            a = 0.5
            X = (x - 7.5) * math.cos(a) + (y - 7.5) * math.sin(a)
            Y = (-(x - 7.5) * math.sin(a) + (y - 7.5) * math.cos(a)) * 2.1
            r = math.hypot(X, Y)
            th = math.atan2(Y, X)
            arm = math.cos(2 * th - 1.6 * math.log(r + 0.5) * 2.2)
            if r < 1.6:
                G[y][x] = "#fff6d8"
            elif r < 2.8:
                G[y][x] = "#f3d98f"
            elif r < 7.8 and arm > 0.35:
                G[y][x] = "#a9b9ff" if r < 5 else "#6276c9"
            elif r < 7.8 and arm > -0.2 and (x + y) % 2 == 0:
                G[y][x] = "#3a447e"
    return G


def open_cluster():
    G = grid()
    for x, y, s in ((4, 4, 1), (10, 3, 0), (12, 8, 0), (7, 8, 1), (3, 11, 0), (10, 12, 0), (6, 13, 0), (13, 13, 0)):
        sparkle(G, x, y, STAR_COLORS["blue"], 1 if s else 0)
    return G


def globular_cluster():
    G = grid()
    seed = [7]

    def rnd():
        seed[0] = (seed[0] * 9301 + 49297) % 233280
        return seed[0] / 233280
    for y in range(N):
        for x in range(N):
            r = math.hypot(x - 7.5, y - 7.5)
            p = 1 if r < 2 else 0.95 * math.exp(-(r - 2) / 2.2) if r < 6.8 else 0
            if rnd() < p:
                G[y][x] = "#fff3cc" if r < 2.5 else ("#ffd98a" if rnd() < 0.5 else "#e8b867")
    return G


def meteor():
    G = grid()
    for i in range(11):
        x = y = 2 + i
        G[y][x] = "#ffffff" if i > 8 else "#ffe08a" if i > 5 else "#ff9a3c" if i > 2 else "#9a3d1c"
        if i > 4:
            G[y][x - 1] = "#fff2b0" if i > 8 else "#c5582a"
    G[13][13] = "#ffffff"
    G[12][13] = G[13][12] = G[14][14] = "#ffe9a8"
    return G


def constellation():
    G = grid()
    line_color = "#86a2d0"
    pts = [(2, 3), (7, 6), (12, 4), (9, 11), (4, 13)]

    def line(a, b):
        n = max(abs(b[0] - a[0]), abs(b[1] - a[1]))
        for i in range(1, n):
            x = round(a[0] + (b[0] - a[0]) * i / n)
            y = round(a[1] + (b[1] - a[1]) * i / n)
            G[y][x] = line_color
    line(pts[0], pts[1])
    line(pts[1], pts[2])
    line(pts[1], pts[3])
    line(pts[3], pts[4])
    for x, y in pts:
        G[y][x] = "#ffffff"
        for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            X, Y = x + ox, y + oy
            if 0 <= X < N and 0 <= Y < N:
                G[Y][X] = "#d6e4ff"
    return G


# Mission silhouettes use large features you can still see in a 16px icon:
# NASA/JPL Voyager (dish and diagonal boom), NASA Pioneer (twin RTG arms),
# NASA/APL/SwRI New Horizons (gold triangular bus), NASA/ESA/CSA Webb (mirror and shield).
VISITOR_COLORS = {
    "s": "#333b53", "b": "#697b9b", "w": "#b6c9df", "W": "#f6fcff",
    "d": "#4a2928", "o": "#9e5c37", "g": "#e8a94b", "G": "#ffe39a",
    "p": "#40324f", "v": "#726282", "V": "#b1a0c7", "S": "#dad2ef",
    "r": "#3d3a44", "m": "#6b6875", "k": "#938b8b", "K": "#c8c0b3",
    "t": "#274042", "a": "#456d68", "n": "#8dbca0", "N": "#e0f7cf",
}


def visitor_icon(rows):
    assert len(rows) == N and all(len(row) == N for row in rows)
    return [[VISITOR_COLORS.get(pixel) for pixel in row] for row in rows]


VISITORS = {
    # Voyager's oversized circular dish overlaps the bus. One boom extends to the bottom-left.
    "craft_voyager": (
        "................",
        ".......sssss....",
        ".....ssWWWWwss..",
        "....sWWWWbWWWws.",
        "....sWWWwbWWwws.",
        "....sWWwbwwwwws.",
        "....sWwbwwwwwbs.",
        ".....swwwwwwbs..",
        "......ssbbbss...",
        ".....swwsGGgod..",
        "....swwsdGgood..",
        "...swws..ddddd..",
        "..swws..........",
        ".swws...........",
        ".sbs............",
        "..s.............",
    ),
    # Pioneer is face-on: the dish is centered between wide, splayed RTG arms.
    "craft_pioneer": (
        "................",
        ".....ssssss.....",
        "....sWWWWwws....",
        "...sWWWWWWwws...",
        "...sWWwbwWwws...",
        "...sWwwbwwwws...",
        "...swwwwwwwbs...",
        "....swwwwwbs....",
        ".....ssbbss.....",
        "...sswwddwwss...",
        "..swws....sbbs..",
        ".swws......sbbs.",
        ".ddo........odd.",
        ".dog........god.",
        "..dd........dd..",
        "................",
    ),
    # New Horizons is a gold wedge with a smaller dish. Keep the body wider than the dish.
    "craft_new_horizons": (
        "................",
        "................",
        "........ssss....",
        "......ssWWwws...",
        "......sWWwwbs...",
        ".......sbbbss...",
        ".......ddddd....",
        "......dGGggod...",
        ".....dGGGggodd..",
        "....dGGGgggoodd.",
        "...dGGgggggoodd.",
        "..dGGggggggood..",
        ".dgggggggggood..",
        ".ddooooooooood..",
        "...dddddddddd...",
        "................",
    ),
    # Webb's mirror reads as three rows of illuminated cells above a wide lavender shield.
    "craft_jwst": (
        "................",
        "......dddd......",
        "....ddGGGGdd....",
        "...dGGgoGGggd...",
        "...dGGgoGGgod...",
        "..dooodddooood..",
        "..dGGgoGGgogod..",
        "..dGGgoGGgogod..",
        "...dooodddood...",
        "....dGgogod.....",
        "....pdddddp.....",
        "..ppSSVSSVVpp...",
        ".pSSSVSSVVVVvp..",
        "..pVVVVVvvvvp...",
        "...ppppppppp....",
        "................",
    ),
    "asteroid": (
        "................",
        "................",
        "......rrr.......",
        "....rrKKkrr.....",
        "...rKKKKkkkr....",
        "..rKKmKkkkkrr...",
        "..rkkmmkkmmkkr..",
        "..rkkkKkkkkmmr..",
        "..rkKkkkkkmmmr..",
        "..rkkkkmkmkmr...",
        "...rkmkkmmmrr...",
        "...rrmmmmmr.....",
        ".....rrrrr......",
        "................",
        "................",
        "................",
    ),
    "comet": (
        "................",
        ".............tt.",
        "...........ttat.",
        ".........ttaat..",
        "........taanat..",
        "......ttannat...",
        ".....taannat....",
        "....tannnat.....",
        "...tannnat......",
        "..tanNNnat......",
        ".tanNNNnat......",
        ".tanNNnat.......",
        "..taaaat........",
        "...tttt.........",
        "................",
        "................",
    ),
}





# Milestone icons use the same palettes as the visitor art. The shapes also read in silhouette.
ACHIEVEMENTS = {
    "achievement_tab": (
        "................",
        ".....ddd.ddd....",
        ".....dgd.dgd....",
        ".....dgd.dgd....",
        "......dgdgd.....",
        ".....ddddd......",
        "....dGGggod.....",
        "...dGGGggood....",
        "...dGggggood....",
        "...dGggGgood....",
        "...dggGGgood....",
        "....dgoood......",
        ".....dddd.......",
        "................",
        "................",
        "................",
    ),
    "achievement_comet_and_get_it": (
        "................",
        ".............tt.",
        "..........ttaat.",
        ".......ttaanat..",
        "......taannat...",
        ".....tannat.....",
        "...ttannat......",
        "..tannat........",
        ".taNnnat........",
        ".tNNNnat........",
        ".tanNnat...p....",
        "..taaat...pVp...",
        "...ttt.....p....",
        "................",
        "................",
        "................",
    ),
    "achievement_the_long_game": (
        "................",
        "..dddd..........",
        ".dGGgod.........",
        ".dGGogod........",
        ".dgggood........",
        "..doood.........",
        "...ddd....ddd...",
        ".........dGGod..",
        ".......ddGGgod..",
        "......dGGgogodd.",
        "......dooggggod.",
        "........dddddd..",
        "..........ddd...",
        "................",
        "................",
        "................",
    ),
    "achievement_double_feature": (
        "................",
        "................",
        ".....ddddd......",
        "...ddGGggodd....",
        "..dGGGGgggodd...",
        "..dgoooggoood...",
        ".dGoooddggoood..",
        ".dGGGdddggooood.",
        ".dGGGGgggdddodd.",
        ".dgooooggdddood.",
        "..dgggggggoddd..",
        "..dogggggooood..",
        "...dooooooodd...",
        "....dddddddd....",
        "................",
        "................",
    ),
}


def icons():
    out = {}
    for color in STAR_COLORS:
        out[f"star_{color}"] = star(color, 1)
        out[f"star_{color}_giant"] = star(color, 2)
        out[f"star_{color}_supergiant"] = star(color, 3)
        out[f"star_{color}_variable"] = variable_star(color)
    out.update({
        "star_white_dwarf": white_dwarf(), "star_double": double_star(),
        "planet_mercury": mercury(), "planet_venus": venus(), "planet_mars": mars(), "planet_jupiter": jupiter(),
        "planet_saturn": saturn(), "planet_uranus": uranus(), "planet_neptune": neptune(), "planet_pluto": pluto(),
        "nebula": nebula(), "planetary_nebula": planetary_nebula(), "galaxy": galaxy(),
        "open_cluster": open_cluster(), "globular_cluster": globular_cluster(),
        "meteor": meteor(), "constellation": constellation(),
        "moon_io": moon_io(), "moon_europa": moon_europa(), "moon_ganymede": moon_ganymede(),
        "moon_callisto": moon_callisto(), "moon_titan": moon_titan(),
        "moon_rhea": moon_rhea(), "moon_tethys": moon_tethys(), "moon_dione": moon_dione(), "moon_iapetus": moon_iapetus(),
        "moon_enceladus": moon_enceladus(), "moon_titania": moon_titania(), "moon_oberon": moon_oberon(),
        "moon_triton": moon_triton(),
    })
    out.update({name: visitor_icon(rows) for name, rows in (VISITORS | ACHIEVEMENTS).items()})
    for name in ACHIEVEMENTS:
        if name != "achievement_tab":
            out[name + "_locked"] = [["#3a3360" if pixel else None for pixel in row] for row in out[name]]
    return out


def to_pixels(G):
    return [[tuple(rgb(c)) + (255,) if c else None for c in row] for row in G]


# ---------- spyglass frame (nine-slice, border 8) ----------
BAYER = [[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]
# Outer edge inward: dark outline, lit, copper body x2, shade, dark inner lip; then 2 px of dithered shadow.
FRAME_LIT = ["#1c0f07", "#e39a68", "#b0643a", "#a85a32", "#6b3b1c", "#1c0f07"]
FRAME_SHADE = ["#1c0f07", "#8a4826", "#8a4a28", "#7f4523", "#552d14", "#1c0f07"]


def frame():
    size = 32
    px = [[None] * size for _ in range(size)]
    for y in range(size):
        for x in range(size):
            # Depth from the nearest edge, and which edge (top/left lit, bottom/right in shade).
            d_left, d_top, d_right, d_bottom = x, y, size - 1 - x, size - 1 - y
            d = min(d_left, d_top, d_right, d_bottom)
            lit = d in (d_left, d_top) and not (d == d_right or d == d_bottom) or (d_left == d and d_left < d_bottom) or (d_top == d and d_top < d_right)
            if d < len(FRAME_LIT):
                c = (FRAME_LIT if lit else FRAME_SHADE)[d]
                px[y][x] = tuple(rgb(c)) + (255,)
            elif d < len(FRAME_LIT) + 2:
                p = 0.55 if d == len(FRAME_LIT) else 0.25
                if (BAYER[y & 3][x & 3] + 0.5) / 16 < p:
                    px[y][x] = (0, 0, 0, 150)
    return px


def notch():
    # A 4x7 mark: two light ticks, drawn at the middle of the left and right frame edges.
    px = [[None] * 4 for _ in range(7)]
    for x in range(4):
        px[0][x] = (246, 208, 166, 255)
        px[6][x] = (246, 208, 166, 255)
    return px


def preview(all_icons):
    names = list(all_icons)
    cols = 10
    scale = 4
    cell = 16 * scale + 8
    rows = (len(names) + cols - 1) // cols
    w, h = cols * cell + 8, rows * cell + 8
    px = [[(29, 29, 36, 255)] * w for _ in range(h)]
    px = [list(r) for r in px]
    for k, name in enumerate(names):
        ox = 8 + (k % cols) * cell
        oy = 8 + (k // cols) * cell
        G = all_icons[name]
        for y in range(N):
            for x in range(N):
                if G[y][x]:
                    c = tuple(rgb(G[y][x])) + (255,)
                    for sy in range(scale):
                        for sx in range(scale):
                            px[oy + y * scale + sy][ox + x * scale + sx] = c
    return px, w, h


def main():
    all_icons = icons()
    for name, G in all_icons.items():
        write_png(os.path.join(OUT, "object", name + ".png"), to_pixels(G), N, N)
    write_png(os.path.join(OUT, "scope", "frame.png"), frame(), 32, 32)
    with open(os.path.join(OUT, "scope", "frame.png.mcmeta"), "w", encoding="utf-8", newline="\n") as f:
        json.dump({"gui": {"scaling": {"type": "nine_slice", "width": 32, "height": 32, "border": 8, "stretch_inner": True}}}, f, indent=2)
        f.write("\n")
    write_png(os.path.join(OUT, "scope", "notch.png"), notch(), 4, 7)
    px, w, h = preview(all_icons)
    write_png("build/icon_preview.png", px, w, h)
    print(f"{len(all_icons)} icons, frame, notch; preview at build/icon_preview.png")


if __name__ == "__main__":
    main()

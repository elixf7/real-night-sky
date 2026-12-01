"""Paint Real Night Sky's visitor journal plates at 64×64. Run from the repo root with Pillow.

Spacecraft shapes follow the mission references in Phase 17 research §11.
Ceres and Vesta are interpretive Dawn views, emphasizing Occator and Rheasilvia.
"""
from pathlib import Path

from PIL import Image, ImageDraw

OUT = Path("src/main/resources/assets/realnightsky/textures/plate/visitor")
METAL = ("#333b53", "#697b9b", "#b6c9df", "#f6fcff")
GOLD = ("#4a2928", "#9e5c37", "#e8a94b", "#ffe39a")
SHIELD = ("#40324f", "#726282", "#b1a0c7", "#dad2ef")


def plate(name):
    im = Image.new("RGBA", (64, 64))
    p = ImageDraw.Draw(im)
    if name == "craft_voyager":
        p.line((41, 31, 8, 56), fill=METAL[0], width=6)
        p.line((39, 31, 8, 54), fill=METAL[2], width=3)
        for i in range(5):
            p.point((12 + 4*i, 52 - 3*i), fill=METAL[0])
        p.polygon([(28, 33), (50, 33), (57, 40), (51, 48), (36, 48), (26, 42)], GOLD[2], GOLD[0], 2)
        p.line((30, 39, 51, 39), GOLD[3], 2)
        p.line((35, 46, 49, 46, 54, 42), GOLD[1], 3)
        p.ellipse((21, 8, 57, 39), METAL[2], METAL[0], 2)
        p.ellipse((23, 10, 52, 30), METAL[3])
        p.arc((23, 10, 54, 35), 25, 175, METAL[1], 2)
        p.line((36, 30, 43, 17, 47, 31), METAL[1], 2)
        p.rectangle((41, 16, 45, 18), METAL[0])
    elif name == "craft_pioneer":
        for side in (-1, 1):
            x = 32 + side * 23
            p.line([(32, 29), (x, 48), (x, 56)], fill=METAL[0], width=6)
            p.line([(32, 29), (x, 48), (x, 56)], fill=METAL[2 if side < 0 else 1], width=2)
            p.rectangle((x-4, 47, x+3, 56), GOLD[1], GOLD[0], 1)
            for y in range(48, 56, 2):
                p.line((x-3, y, x+2, y), GOLD[2])
        p.ellipse((14, 7, 49, 38), METAL[2], METAL[0], 2)
        p.ellipse((17, 9, 45, 29), METAL[3])
        p.arc((15, 9, 47, 35), 25, 175, METAL[1], 2)
        p.line((25, 29, 32, 16, 40, 31), METAL[1], 2)
        p.rectangle((30, 15, 34, 18), METAL[0])
    elif name == "craft_new_horizons":
        p.polygon([(28, 21), (49, 27), (57, 45), (33, 53), (8, 46)], GOLD[1], GOLD[0], 2)
        p.polygon([(29, 23), (47, 28), (54, 41), (32, 48), (10, 44)], GOLD[2], GOLD[0], 1)
        p.polygon([(29, 26), (46, 31), (29, 41), (14, 43)], GOLD[3])
        p.line((14, 46, 32, 50, 53, 44), GOLD[3], 1)
        p.line((50, 41, 60, 34), METAL[0], 5)
        p.line((53, 39, 59, 34), METAL[1], 2)
        p.ellipse((26, 10, 48, 29), METAL[2], METAL[0], 2)
        p.ellipse((28, 11, 45, 24), METAL[3])
        p.line((34, 23, 39, 15, 42, 24), METAL[1], 1)
    elif name == "craft_jwst":
        for k in range(5):
            p.polygon([(4, 43+k), (16, 35+k), (49, 35+k), (60, 44+k), (41, 54+k), (20, 52+k)],
                      SHIELD[2 if k == 0 else 1], SHIELD[0], 1)
            p.line((6, 43+k, 20, 48+k, 41, 50+k, 58, 44+k), SHIELD[3 if k == 0 else 2])
        for row, count in enumerate((3, 4, 4, 4, 3)):
            for col in range(count):
                if (row, col) == (2, 2):
                    continue
                x = 32 + (col-(count-1)/2)*9 + (row == 2)*4
                y = 12 + row*6
                p.polygon([(x,y-5), (x+4,y-3), (x+4,y+2), (x,y+5), (x-4,y+2), (x-4,y-3)],
                          GOLD[2 if row+col > 3 else 3], GOLD[0], 1)
                p.line((x-3, y-2, x, y-4, x+2, y-3), GOLD[3])
        p.line((22, 43, 37, 18, 47, 43), SHIELD[0], 2)
        p.ellipse((34, 16, 39, 20), METAL[2], METAL[0])
    elif name == "comet":
        shade = ("#263c40", "#38625b", "#5b9581", "#a6ceab", "#e3f5cc")
        p.polygon([(10, 38), (23, 30), (31, 27), (44, 16), (60, 11), (56, 18),
                   (46, 27), (36, 35), (21, 49), (13, 50)], shade[0])
        p.polygon([(13, 38), (26, 31), (36, 27), (45, 20), (56, 14), (47, 24), (34, 34), (19, 46)], shade[1])
        p.polygon([(14, 40), (24, 33), (37, 27), (27, 38), (19, 46)], shade[2])
        p.ellipse((8, 34, 27, 52), shade[1], shade[0], 2)
        p.ellipse((10, 35, 23, 48), shade[2])
        p.ellipse((12, 37, 21, 45), shade[3])
        p.rectangle((15, 39, 17, 42), shade[4])
    else:
        colors = ("#342f38", "#5f5961", "#8c8587", "#b4a7a2") if name != "vesta" else (
            "#39343a", "#72645e", "#a88f79", "#d0b6a0")
        silhouette = {
            "ceres": [(8,27),(14,16),(25,10),(39,9),(50,16),(56,26),(55,39),(48,50),(37,55),(23,53),(12,46),(7,36)],
            "vesta": [(7,23),(17,12),(32,7),(46,10),(56,23),(57,39),(50,49),(35,57),(21,54),(11,46),(6,34)],
            "pallas": [(9,21),(20,11),(33,7),(45,13),(56,24),(52,40),(48,52),(35,56),(23,53),(10,42),(6,29)],
            "juno": [(10,23),(14,13),(29,9),(47,15),(54,26),(57,34),(51,48),(39,53),(27,52),(14,45),(7,35)],
        }
        p.polygon(silhouette[name], colors[2], colors[0], 2)
        p.polygon([(9,31),(13,21),(22,14),(35,12),(44,15),(40,22),(31,25),(29,35),(17,37)], colors[3])
        p.polygon([(10,37),(18,42),(35,44),(45,34),(52,26),(54,35),(48,47),(36,53),(25,51),(16,46)], colors[1])
        p.ellipse((23,20,32,27), colors[1])
        p.arc((23,20,32,27), 20, 140, colors[3])
        p.ellipse((39,28,48,34), colors[1])
        if name == "ceres":
            p.ellipse((27,29,42,41), colors[1])
            p.arc((27,29,42,41), 15, 150, colors[3], 2)
            p.rectangle((33,33,36,35), "#e6e0cb")
            p.point((37,36), "#cec9bc")
        if name == "vesta":
            p.ellipse((19,35,48,50), colors[1])
            p.arc((19,34,47,48), 14, 180, colors[3], 2)
            p.polygon([(26,43),(32,36),(39,42),(34,45)], colors[2])
    return im


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for name in ("craft_voyager", "craft_pioneer", "craft_new_horizons", "craft_jwst", "ceres", "vesta", "pallas", "juno", "comet"):
        plate(name).save(OUT / f"{name}.png")

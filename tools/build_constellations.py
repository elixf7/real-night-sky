"""Converts Stellarium's "modern" constellation figures and art into Real Night Sky's bundled data.

Inputs (download, never commit; all in third_party_downloads/):
  constellations/stellarium_modern_index.json
      https://github.com/Stellarium/stellarium/blob/master/skycultures/modern/index.json
      (Stellarium sky culture "modern": text and data CC BY-SA 4.0)
  constellations/illustrations/*.png   (only with --art)
      https://github.com/Stellarium/stellarium/tree/master/skycultures/modern/illustrations
      (Free Art License)
  hygdata_v41.csv   (HYG v4.1, CC BY-SA 4.0; same file tools/build_star_catalog.py reads)

Outputs (src/main/resources/assets/realnightsky/), read by data/ConstellationCatalog.java:
  data/constellations.tsv
    '#' lines are comments. One row per line segment, tab-separated:
      con  hip1 x1 y1 z1 mag1  hip2 x2 y2 z2 mag2
    con is the IAU abbreviation (e.g. "Ori"); x y z is the star's unit vector (equatorial J2000: +X -> RA 0h,
    +Y -> RA 6h, +Z -> north pole) and mag its visual magnitude. Each end carries its own position, so the lines
    don't depend on the star catalog's magnitude cut (two figure stars are fainter than 6.5). Rows of one
    constellation are contiguous, in Stellarium's polyline order.
  data/constellation_art.tsv and textures/constellation/<con lowercased>.png   (with --art; needs Pillow)
    One row per illustrated constellation:
      con  texture  u1 v1 x1 y1 z1  u2 v2 x2 y2 z2  u3 v3 x3 y3 z3
    Three anchors: a point in the image (u, v in 0..1, v down) and the star it sits on (unit vector).
    Textures are the illustrations shrunk to pixel art: about ART_TEXEL_DEGREES of sky per texel.

With --print-lang, also prints the en_us.json entries ("realnightsky.constellation.Ori": "Orion") using
Stellarium's "native" (IAU Latin) names.

Run from the repo root:  python tools/build_constellations.py [--art] [--print-lang]
(--art needs Pillow:  python -m pip install pillow)
"""
import argparse
import csv
import json
import math
import os
import sys

FIGURES = "third_party_downloads/constellations/stellarium_modern_index.json"
ILLUSTRATIONS = "third_party_downloads/constellations/"
HYG = "third_party_downloads/hygdata_v41.csv"
ASSETS = "src/main/resources/assets/realnightsky/"
OUT = ASSETS + "data/constellations.tsv"
ART_OUT = ASSETS + "data/constellation_art.tsv"
TEXTURE_DIR = ASSETS + "textures/constellation/"
# Sky covered by one texel of the pixel-art illustrations (playtest, 2026-11-24: lines + pixel art by default).
ART_TEXEL_DEGREES = 0.35
ART_MIN_TEXELS = 24
ART_MAX_TEXELS = 128


def dot(a, b):
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]


def cross(a, b):
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def normalize(a):
    length = math.sqrt(dot(a, a))
    return (a[0] / length, a[1] / length, a[2] / length)


def image_to_sky(anchors):
    """Maps image pixels to sky directions through the tangent plane at the anchors' center (as at runtime)."""
    center = normalize(tuple(sum(v[i] for _, v in anchors) for i in range(3)))
    helper = (1.0, 0.0, 0.0) if abs(center[2]) > 0.9 else (0.0, 0.0, 1.0)
    east = normalize(cross(helper, center))
    north = cross(center, east)

    def plane(v):
        k = dot(v, center)
        return (dot(v, east) / k, dot(v, north) / k)

    rows = [(px, py, 1.0) for (px, py), _ in anchors]
    targets = [plane(v) for _, v in anchors]

    def det(m):
        return (m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1]) - m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0])
                + m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0]))

    d = det(rows)
    coefficients = []
    for axis in range(2):
        solution = []
        for col in range(3):
            m = [list(r) for r in rows]
            for i in range(3):
                m[i][col] = targets[i][axis]
            solution.append(det(m) / d)
        coefficients.append(solution)

    def sky(px, py):
        x = coefficients[0][0] * px + coefficients[0][1] * py + coefficients[0][2]
        y = coefficients[1][0] * px + coefficients[1][1] * py + coefficients[1][2]
        return normalize(tuple(center[i] + x * east[i] + y * north[i] for i in range(3)))

    return sky


def angle_degrees(a, b):
    return math.degrees(math.acos(max(-1.0, min(1.0, dot(a, b)))))


def build_art(culture, stars):
    from PIL import Image  # only needed for --art

    os.makedirs(TEXTURE_DIR, exist_ok=True)
    rows = []
    names = set()
    for con in culture["constellations"]:
        image = con.get("image")
        if image is None:
            continue
        abbr = con["id"].split()[-1]
        texture = abbr.lower()
        if texture in names:
            raise SystemExit(f"texture name clash: {texture}")
        names.add(texture)
        width, height = image["size"]
        anchors = [((a["pos"][0], a["pos"][1]), stars[a["hip"]][:3]) for a in image["anchors"]]
        sky = image_to_sky(anchors)
        span = max(angle_degrees(sky(0, height / 2), sky(width, height / 2)),
                   angle_degrees(sky(width / 2, 0), sky(width / 2, height)))
        texels = max(ART_MIN_TEXELS, min(ART_MAX_TEXELS, round(span / ART_TEXEL_DEGREES)))
        source = Image.open(ILLUSTRATIONS + image["file"]).convert("L")
        small = source.resize((texels, max(1, round(texels * height / width))), Image.BOX)
        rgba = Image.new("RGBA", small.size)
        rgba.putdata([(g, g, g, 255 if g > 0 else 0) for g in small.getdata()])
        rgba.save(TEXTURE_DIR + texture + ".png", optimize=True)
        fields = [abbr, texture]
        for (px, py), v in anchors:
            fields += [f"{px / width:.5f}", f"{py / height:.5f}"] + [f"{c:.6f}" for c in v]
        rows.append("\t".join(fields))
        print(f"  {abbr}: {span:.0f} deg across -> {small.size[0]}x{small.size[1]} texels")

    with open(ART_OUT, "w", encoding="utf-8", newline="\n") as out:
        out.write("# Constellation art anchors. Illustrations from Stellarium's \"modern\" sky culture (Free Art License),\n")
        out.write("# shrunk to pixel art; anchor star positions from HYG v4.1 (CC BY-SA 4.0). Generated by\n")
        out.write("# tools/build_constellations.py --art. See NOTICE.\n")
        out.write("# con\ttexture\tu1\tv1\tx1\ty1\tz1\tu2\tv2\tx2\ty2\tz2\tu3\tv3\tx3\ty3\tz3\n")
        for row in rows:
            out.write(row + "\n")
    print(f"Wrote {len(rows)} illustrations to {ART_OUT} and {TEXTURE_DIR}")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--art", action="store_true")
    parser.add_argument("--print-lang", action="store_true")
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding="utf-8")

    stars = {}
    with open(HYG, newline="", encoding="utf-8") as f:
        for row in csv.DictReader(f):
            if not row["hip"].strip():
                continue
            ra = float(row["rarad"])
            dec = float(row["decrad"])
            stars[int(row["hip"])] = (
                math.cos(dec) * math.cos(ra), math.cos(dec) * math.sin(ra), math.sin(dec), float(row["mag"]))

    with open(FIGURES, encoding="utf-8") as f:
        culture = json.load(f)

    rows = []
    names = {}
    for con in culture["constellations"]:
        abbr = con["id"].split()[-1]
        names[abbr] = con["common_name"]["native"]
        for polyline in con["lines"]:
            for a, b in zip(polyline, polyline[1:]):
                if a not in stars or b not in stars:
                    raise SystemExit(f"{abbr}: HIP {a if a not in stars else b} not in HYG")
                rows.append((abbr, a, stars[a], b, stars[b]))

    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", encoding="utf-8", newline="\n") as out:
        out.write("# Constellation figures from Stellarium's \"modern\" sky culture (CC BY-SA 4.0), star positions from\n")
        out.write("# HYG v4.1 (CC BY-SA 4.0). Generated by tools/build_constellations.py. See NOTICE.\n")
        out.write("# con\thip1\tx1\ty1\tz1\tmag1\thip2\tx2\ty2\tz2\tmag2\n")
        for abbr, hip_a, a, hip_b, b in rows:
            def end(hip, star):
                return f"{hip}\t{star[0]:.6f}\t{star[1]:.6f}\t{star[2]:.6f}\t{star[3]:.2f}"
            out.write(f"{abbr}\t{end(hip_a, a)}\t{end(hip_b, b)}\n")
    print(f"Wrote {len(rows)} segments for {len(names)} constellations to {OUT}")

    if args.art:
        build_art(culture, stars)

    if args.print_lang:
        for abbr in sorted(names, key=lambda k: names[k]):
            print(f'  "realnightsky.constellation.{abbr}": "{names[abbr]}",')


if __name__ == "__main__":
    main()

"""Converts the HYG v4.1 star database into Real Night Sky's bundled star assets.

Input : third_party_downloads/hygdata_v41.csv  (download from
        https://github.com/astronexus/HYG-Database/tree/main/hyg/CURRENT; CC BY-SA 4.0, never committed)
Output: src/main/resources/assets/realnightsky/data/stars.bin       (numeric data, brightest first)
        src/main/resources/assets/realnightsky/data/star_names.tsv  (names for stars that have any)

Run from the repo root:  python tools/build_star_catalog.py [--max-mag 9.0]

The naked-eye sky uses the stars to mag 6.5 (a prefix, since the file is sorted); the rest (6.5 to 9.0) only show
through the spyglass (Phase 7, D-019).

stars.bin format v3 (little-endian), read by data/StarCatalog.java:
  header : magic b"SKYW", int32 version (3), int32 count,
           uint8 constellation count n, then n 3-byte ASCII abbreviations (index 255 = none)
  record : float32 x, y, z  (unit vector, equatorial J2000: +X -> RA 0h, +Y -> RA 6h, +Z -> north pole)
           float32 mag      (apparent visual magnitude)
           float32 bv       (B-V color index, NaN if unknown)
           int32   hip      (Hipparcos number, 0 if none)
           int32   hd       (Henry Draper number, 0 if none)
           float32 dist_ly  (distance in light-years, NaN if unknown or dubious)
           float32 lum      (visual luminosity in Suns, NaN if unknown)
           uint8   con      (constellation index into the header table, 255 if none)
           uint8   sp_class (index into SPECTRAL_CLASSES + 1, 0 if unknown)
           uint8   sp_sub   (subclass x 10, e.g. 25 for "B2.5", 255 if unknown)
           uint8   sp_lum   (luminosity class code, see LUM_CODES; 0 if unknown)
           uint8   flags    (bit 0: variable star, bit 1: part of a multiple-star system,
                             bit 2: strongly variable, swings of 0.5 magnitude or more)
           3 bytes padding
           float32 rv       (radial velocity in km/s, + = moving away; NaN if unknown)
           float32 pm       (proper motion across the sky, milliarcseconds per year; NaN if unknown)
  52 bytes per star, sorted by magnitude (brightest first) so a magnitude cutoff is a prefix.

Spectral sanity check (Phase 7, a check of the star icons): about 1% of HYG's spectral types contradict the
star's measured B-V color, a few famous ones included (Capella is listed as M1 but is a yellow G giant; Dubhe as F7V
but is an orange K giant). When the color says the type is wrong (see plausible_type), the type is replaced by the
class the color implies, with the luminosity class left unknown so the size is worked out from the luminosity.
"""
import argparse
import csv
import math
import os
import re
import struct

SRC = "third_party_downloads/hygdata_v41.csv"
OUT_DIR = "src/main/resources/assets/realnightsky/data"
MAGIC = b"SKYW"
VERSION = 3
LY_PER_PC = 3.26156
SPECTRAL_CLASSES = "OBAFGKMWCSNLTYD"
# Luminosity class codes: 1 hypergiant (0, Ia+), 2 supergiant (Ia, Iab, Ib, I), 3 bright giant (II), 4 giant (III),
# 5 subgiant (IV), 6 dwarf / main sequence (V), 7 subdwarf (VI, sd), 8 white dwarf (VII, D)
LUM_CODES = [("Ia0", 1), ("Ia+", 1), ("0", 1), ("Iab", 2), ("Ia", 2), ("Ib", 2), ("III", 4), ("II", 3),
             ("IV", 5), ("VII", 8), ("VI", 7), ("V", 6), ("I", 2)]
SPECTRAL = re.compile(r"^(sd|esd|d|g|c)?([OBAFGKMWCSNLTYD])(\d+(?:\.\d+)?)?")
DIST_UNKNOWN = 100000.0  # HYG: dist >= 100000 means missing or dubious parallax
# Plausible B-V range per spectral class (generous; real stars rarely fall outside).
BV_RANGE = {"O": (-0.5, 0.5), "B": (-0.4, 0.6), "A": (-0.2, 0.6), "F": (0.1, 0.85), "G": (0.4, 1.3),
            "K": (0.6, 1.9), "M": (1.1, 2.6)}
# Interstellar dust reddens distant stars, so a too-red hot star is only treated as wrong when it's close.
REDDENING_FREE_LY = 1500.0
REDDENING_SLACK = 0.15


def parse_float(text, default=math.nan):
    try:
        return float(text) if text.strip() != "" else default
    except ValueError:
        return default


def spectral(text):
    """MK spectral type -> (class index + 1 or 0, subclass x 10 or 255, luminosity code or 0)."""
    m = SPECTRAL.match(text)
    if not m:
        return 0, 255, 0
    prefix, letter, sub = m.group(1), m.group(2), m.group(3)
    sp_class = SPECTRAL_CLASSES.index(letter) + 1
    sp_sub = min(254, round(float(sub) * 10)) if sub else 255
    lum = 0
    if letter == "D":
        lum = 8
    elif prefix in ("sd", "esd"):
        lum = 7
    else:
        rest = text[m.end():]
        for numeral, code in LUM_CODES:
            if rest.lstrip(" :").startswith(numeral) or re.search(r"(?<![A-Za-z])" + re.escape(numeral), rest):
                lum = code
                break
        if not lum and prefix == "d":
            lum = 6
        elif not lum and prefix == "g":
            lum = 4
        elif not lum and prefix == "c":
            lum = 2
    return sp_class, sp_sub, lum


def class_from_bv(bv):
    return "B" if bv < 0.0 else "A" if bv < 0.3 else "F" if bv < 0.58 else "G" if bv < 0.81 else "K" if bv < 1.4 else "M"


def plausible_type(spec, bv, dist_ly, amplitude):
    """Returns spec, or (class from B-V, unknown subclass, unknown size) when the color contradicts the type."""
    sp_class, sp_sub, sp_lum = spec
    if sp_class == 0 or math.isnan(bv):
        return spec
    letter = SPECTRAL_CLASSES[sp_class - 1]
    if letter not in BV_RANGE:
        return spec
    lo, hi = BV_RANGE[letter]
    too_blue = bv < lo and not amplitude >= 1.0  # big variables (Mira) change color through their cycle
    too_red = bv > hi + REDDENING_SLACK and not math.isnan(dist_ly) and dist_ly < REDDENING_FREE_LY
    if too_blue or too_red:
        return SPECTRAL_CLASSES.index(class_from_bv(bv)) + 1, 255, 0
    return spec


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--max-mag", type=float, default=9.0)
    args = parser.parse_args()

    stars = []
    corrected = []
    with open(SRC, newline="", encoding="utf-8") as f:
        for row in csv.DictReader(f):
            if row["id"] == "0":  # the Sun
                continue
            mag = parse_float(row["mag"])
            if math.isnan(mag) or mag > args.max_mag:
                continue
            ra = float(row["rarad"])
            dec = float(row["decrad"])
            x = math.cos(dec) * math.cos(ra)
            y = math.cos(dec) * math.sin(ra)
            z = math.sin(dec)
            hip = int(row["hip"]) if row["hip"].strip() else 0
            dist = parse_float(row["dist"])
            hd = int(row["hd"]) if row["hd"].strip() else 0
            lum = parse_float(row["lum"])
            var_min, var_max = parse_float(row["var_min"]), parse_float(row["var_max"])
            amplitude = abs(var_min - var_max) if not (math.isnan(var_min) or math.isnan(var_max)) else 0.0
            flags = ((1 if row["var"].strip() else 0) | (2 if row["base"].strip() else 0)
                     | (4 if row["var"].strip() and amplitude >= 0.5 else 0))
            bv = parse_float(row["ci"])
            dist_ly = math.nan if math.isnan(dist) or dist >= DIST_UNKNOWN else dist * LY_PER_PC
            spec = plausible_type(spectral(row["spect"].strip()), bv, dist_ly, amplitude)
            if spec != spectral(row["spect"].strip()):
                corrected.append((row["proper"] or row["bf"].strip() or hip, row["spect"].strip(), bv, mag))
            rv = parse_float(row["rv"])
            pm = math.hypot(parse_float(row["pmra"], 0.0), parse_float(row["pmdec"], 0.0))
            stars.append({
                "x": x, "y": y, "z": z, "mag": mag, "bv": bv, "hip": hip, "hd": hd,
                "dist_ly": dist_ly, "lum": lum if lum > 0 else math.nan, "spec": spec, "flags": flags,
                "rv": rv if rv != 0.0 else math.nan, "pm": pm if pm > 0 else math.nan,
                "proper": row["proper"].strip(), "bayer": row["bf"].strip(), "con": row["con"].strip(),
            })

    stars.sort(key=lambda s: s["mag"])
    os.makedirs(OUT_DIR, exist_ok=True)

    constellations = sorted({s["con"] for s in stars if s["con"]})
    if len(constellations) > 254 or any(len(c) != 3 for c in constellations):
        raise SystemExit(f"unexpected constellation codes: {constellations}")
    con_index = {c: i for i, c in enumerate(constellations)}
    with open(os.path.join(OUT_DIR, "stars.bin"), "wb") as f:
        f.write(MAGIC + struct.pack("<iiB", VERSION, len(stars), len(constellations)))
        for c in constellations:
            f.write(c.encode("ascii"))
        for s in stars:
            sp_class, sp_sub, sp_lum = s["spec"]
            f.write(struct.pack("<fffffiiffBBBBBxxxff", s["x"], s["y"], s["z"], s["mag"], s["bv"], s["hip"], s["hd"],
                                s["dist_ly"], s["lum"], con_index.get(s["con"], 255), sp_class, sp_sub, sp_lum, s["flags"],
                                s["rv"], s["pm"]))

    named = 0
    with open(os.path.join(OUT_DIR, "star_names.tsv"), "w", encoding="utf-8", newline="\n") as f:
        f.write("# Derived from HYG v4.1 (CC BY-SA 4.0), filtered and converted by Real Night Sky. See NOTICE.\n")
        f.write("hip\tproper\tbayer_flamsteed\n")
        for s in stars:
            if s["hip"] and (s["proper"] or s["bayer"]):
                f.write(f"{s['hip']}\t{s['proper']}\t{s['bayer']}\n")
                named += 1
    unknown_spec = sum(1 for s in stars if s["spec"][0] == 0)
    unknown_lum = sum(1 for s in stars if s["spec"][2] == 0)
    print(f"spectral types replaced by the B-V class: {len(corrected)}; brightest:",
          ", ".join(f"{n} ({sp}, B-V {bv})" for n, sp, bv, m in sorted(corrected, key=lambda c: c[3])[:8]))
    print(f"constellations: {len(constellations)}; spectral class unknown: {unknown_spec}, "
          f"luminosity class unknown: {unknown_lum}")

    no_hip = sum(1 for s in stars if s["hip"] == 0)
    no_bv = sum(1 for s in stars if math.isnan(s["bv"]))
    print(f"stars <= mag {args.max_mag}: {len(stars)} (no HIP: {no_hip}, no B-V: {no_bv}), named rows: {named}")
    print("brightest:", ", ".join(f"{s['proper'] or s['bayer']} {s['mag']:.2f}" for s in stars[:5]))


if __name__ == "__main__":
    main()

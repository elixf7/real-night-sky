"""Builds Real Night Sky's deeper spyglass stars (Phase 13, D-023) from AT-HYG v4.0.

Input : third_party_downloads/athyg/athyg_40_reduced_m11.csv.gz  (AT-HYG v4.0, stars to mag 11; CC BY-SA 4.0,
        David Nash / astronexus, https://codeberg.org/astronexus/athyg; download from that repo's
        data/subsets folder (Git LFS: use the /media/branch/main/... link); never committed)
        third_party_downloads/hygdata_v41.csv                    (to leave out the stars stars.bin already has)
Output: src/main/resources/assets/realnightsky/data/deep_stars.bin  (CC BY-SA 4.0, because it adapts AT-HYG)

Run from the repo root:  python tools/build_deep_stars.py [--max-mag 10.5]

Plain idea: stars.bin (HYG) has the stars to magnitude 9, but HYG thins out past ~8 because Hipparcos was a chosen
list, not a complete survey. AT-HYG is built on Tycho-2, which is complete to about magnitude 11. This file holds
every AT-HYG star to --max-mag that stars.bin doesn't already have: the gaps between 6.5 and 9, and the new layer
from 9 to 10.5.

Magnitudes: AT-HYG's "mag" is Tycho VT and "ci" is BT-VT for Tycho stars (mag_src "T", which is nearly all of them).
They're converted to Johnson V and B-V with the standard approximations from the Hipparcos and Tycho Catalogues
(ESA 1997, Vol. 1, Section 1.3, eq. 1.3.20):  V = VT - 0.090 (BT-VT),  B-V = 0.850 (BT-VT).

deep_stars.bin format v1 (little-endian), read by data/DeepStarCatalog.java:
  header : magic b"SKYD", int32 version (1), int32 count,
           uint8 constellation count n, then n 3-byte ASCII abbreviations (index 255 = none)
  record : uint24 ra    (right ascension, J2000: ra / 360 deg * 2^24, wrapping)
           uint24 dec   ((dec + 90) / 180 * (2^24 - 1))
           uint8  mag   (V = 6.0 + code / 50; so 6.0 to 11.1 in steps of 0.02)
           uint8  bv    (B-V = code / 80 - 0.5; 255 = unknown)
           uint16 dist  (light-years = 10^(code / 8000); 65535 = unknown)
           uint32 tyc   (Tycho-2 id: tyc1 << 18 | tyc2 << 2 | tyc3; 0 = none)
           uint8  con   (constellation index into the header table, 255 if none)
  15 bytes per star, sorted by magnitude (brightest first), so a magnitude cutoff is a prefix.
"""
import argparse
import csv
import gzip
import math
import os
import struct

SRC = "third_party_downloads/athyg/athyg_40_reduced_m11.csv.gz"
HYG = "third_party_downloads/hygdata_v41.csv"
OUT = "src/main/resources/assets/realnightsky/data/deep_stars.bin"
HYG_MAX_MAG = 9.0  # what stars.bin holds (tools/build_star_catalog.py --max-mag)
MAGIC = b"SKYD"
VERSION = 1
LY_PER_PC = 3.26156
DIST_UNKNOWN_PC = 100000.0


def tycho_to_johnson(vt, bt_vt):
    """Tycho VT and BT-VT to Johnson V and B-V (ESA 1997, Vol. 1, Sec. 1.3)."""
    if math.isnan(bt_vt):
        return vt, math.nan
    return vt - 0.090 * bt_vt, 0.850 * bt_vt


def parse_float(text):
    try:
        return float(text)
    except ValueError:
        return math.nan


def hyg_ids_in_stars_bin():
    """HYG ids of the stars that stars.bin already holds (same rule as build_star_catalog.py), their HIP numbers,
    and their positions on a 1-degree grid (to catch the same star listed under different ids)."""
    ids, hips, grid = set(), {}, {}
    with open(HYG, newline="", encoding="utf-8") as f:
        for row in csv.DictReader(f):
            if row["id"] == "0":
                continue
            mag = parse_float(row["mag"])
            if not math.isnan(mag) and mag <= HYG_MAX_MAG:
                ids.add(row["id"])
                ra, dec = float(row["ra"]) * 15.0, float(row["dec"])
                grid.setdefault((int(ra), int(dec + 90.0)), []).append(unit(ra, dec))
            if row["hip"].strip():
                hips[row["id"]] = row["hip"].strip()
    return ids, hips, grid


def unit(ra, dec):
    a, d = math.radians(ra), math.radians(dec)
    return math.cos(d) * math.cos(a), math.cos(d) * math.sin(a), math.sin(d)


# Tycho-2 splits some pairs that HYG lists as one star (or lists one star twice). Closer than this to a stars.bin
# star counts as the same star: it couldn't be told apart at 80x (~2" per pixel) anyway. Wider companions stay:
# they're real double stars the deep zoom can split.
DUPLICATE_ARCSEC = 3.0


def near_stars_bin(grid, ra, dec):
    v = unit(ra, dec)
    limit = math.cos(math.radians(DUPLICATE_ARCSEC / 3600.0))
    for dx in (-1, 0, 1):
        for dy in (-1, 0, 1):
            for w in grid.get(((int(ra) + dx) % 360, int(dec + 90.0) + dy), ()):
                if v[0] * w[0] + v[1] * w[1] + v[2] * w[2] > limit:
                    return True
    return False


def tyc_code(text):
    if not text:
        return 0
    a, b, c = (int(p) for p in text.split("-"))
    if not (0 < a < (1 << 14) and 0 < b < (1 << 16) and 0 < c < 4):
        raise SystemExit(f"Tycho id out of range: {text}")
    return (a << 18) | (b << 2) | c


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--max-mag", type=float, default=10.5)
    args = parser.parse_args()

    have, hyg_hips, grid = hyg_ids_in_stars_bin()
    stars = []
    skipped_hyg = mismatched = duplicates = 0
    with gzip.open(SRC, "rt", newline="", encoding="utf-8") as f:
        for row in csv.DictReader(f):
            if row["proper"] == "Sol":
                continue
            hyg = row["hyg"].strip()
            if hyg and row["hip"].strip() and hyg_hips.get(hyg) not in (None, row["hip"].strip()):
                mismatched += 1  # the HYG id doesn't point at the same star: don't trust it for de-duplication
                hyg = ""
            if hyg in have:
                skipped_hyg += 1
                continue
            mag = parse_float(row["mag"])
            ci = parse_float(row["ci"])
            if row["mag_src"] == "T":
                mag, bv = tycho_to_johnson(mag, ci)
            else:
                bv = ci
            if math.isnan(mag) or mag > args.max_mag:
                continue
            ra, dec = float(row["ra"]) * 15.0, float(row["dec"])
            if mag <= HYG_MAX_MAG + 0.5 and near_stars_bin(grid, ra, dec):
                duplicates += 1
                continue
            dist = parse_float(row["dist"])
            ly = math.nan if math.isnan(dist) or dist <= 0 or dist >= DIST_UNKNOWN_PC else dist * LY_PER_PC
            stars.append((mag, ra, dec, bv, ly, tyc_code(row["tyc"].strip()), row["con"].strip()))

    stars.sort(key=lambda s: s[0])
    constellations = sorted({s[6] for s in stars if s[6]})
    if len(constellations) > 254 or any(len(c) != 3 for c in constellations):
        raise SystemExit(f"unexpected constellation codes: {constellations}")
    con_index = {c: i for i, c in enumerate(constellations)}
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "wb") as f:
        f.write(MAGIC + struct.pack("<iiB", VERSION, len(stars), len(constellations)))
        for c in constellations:
            f.write(c.encode("ascii"))
        for mag, ra, dec, bv, ly, tyc, con in stars:
            ra_code = int(round(ra / 360.0 * (1 << 24))) % (1 << 24)
            dec_code = max(0, min((1 << 24) - 1, int(round((dec + 90.0) / 180.0 * ((1 << 24) - 1)))))
            mag_code = max(0, min(255, int(round((mag - 6.0) * 50.0))))
            bv_code = 255 if math.isnan(bv) else max(0, min(254, int(round((bv + 0.5) * 80.0))))
            dist_code = 65535 if math.isnan(ly) else max(0, min(65534, int(round(math.log10(max(ly, 1.0)) * 8000.0))))
            f.write(struct.pack("<I", ra_code)[:3] + struct.pack("<I", dec_code)[:3]
                    + struct.pack("<BBHIB", mag_code, bv_code, dist_code, tyc, con_index.get(con, 255)))

    size = os.path.getsize(OUT)
    by_band = {}
    for s in stars:
        band = "6.5-9.0 (fills HYG's gaps)" if s[0] <= 9.0 else f"{math.floor(s[0] * 2) / 2:.1f}-{math.floor(s[0] * 2) / 2 + 0.5:.1f}"
        by_band[band] = by_band.get(band, 0) + 1
    print(f"deep stars <= V {args.max_mag}: {len(stars)}; left out as already in stars.bin: {skipped_hyg}; "
          f"HYG ids not matching HIP: {mismatched}; within {DUPLICATE_ARCSEC}\" of a stars.bin star: {duplicates}")
    for band in sorted(by_band):
        print(f"  {band}: {by_band[band]}")
    print(f"wrote {OUT}: {size / 1e6:.2f} MB")


if __name__ == "__main__":
    main()

"""Builds Real Night Sky's deep-sky catalog (Phase 9): all 110 Messier objects plus 7 famous naked-eye extras.

Input (git-ignored): third_party_downloads/openngc/NGC.csv and addendum.csv from OpenNGC (CC BY-SA 4.0,
https://github.com/mattiaverga/OpenNGC). Positions, sizes, position angles and magnitudes come from there.
Names, types, distances, the naked-eye flag and the painter come from the table below (ours; distances are
rounded common values from NASA/ESA/SEDS pages).

Phase 14 painter families: globular clusters get "king:" painters from the
Harris catalogue of Milky Way globular clusters (Harris 1996, AJ 112, 1487, 2010 edition; free of charge, credit
the source: https://physics.mcmaster.ca/~harris/mwgc.dat, put in third_party_downloads/harris/), disk galaxies get
"galaxy:" painters from their de Vaucouleurs type (GALAXY_TYPES below, from each object's Wikipedia infobox, read
2026-11-26), and the Ring and Owl get "planetary:" painters.

Output: src/main/resources/assets/realnightsky/data/deep_sky.tsv  (CC BY-SA 4.0, because it adapts OpenNGC)
        and, with --print-lang, the English names for en_us.json.

Run from the repo root:  py -3.12 -I tools/build_deep_sky.py [--print-lang]
"""
import csv
import math
import os
import re
import sys

SRC = ["third_party_downloads/openngc/NGC.csv", "third_party_downloads/openngc/addendum.csv"]
HARRIS = "third_party_downloads/harris/mwgc.dat"

# De Vaucouleurs types of the disk galaxies drawn with the "galaxy" family (Wikipedia infoboxes, which quote RC3 /
# NED; read 2026-11-26), plus what the type can't say: flocculent arms (floc), lopsided disks (lop, toward lopa
# degrees), star-forming knots to show close up (knots). Bar angles in the galaxy's plane aren't in any catalog; ba
# is a visual choice.
GALAXY_TYPES = {
    "m33": ("SA(s)cd", "floc=0.6,knots=30"),         # flocculent multi-armed disk; NGC 604 is its biggest knot
    "m58": ("SAB(rs)b", ""),
    "m61": ("SAB(rs)bc", "knots=24"),                 # bright star-forming nebulae across the disk
    "m63": ("SA(rs)bc", "floc=0.9,knots=22"),         # the classic flocculent spiral
    "m65": ("SAB(rs)a", ""),
    "m66": ("SAB(s)b", ""),
    "m74": ("SA(s)c", "knots=26"),                    # the grand-design archetype
    "m77": ("(R)SA(rs)b", ""),                        # bar seen only in infrared
    "m81": ("SA(s)ab", ""),                           # grand design
    "m83": ("SAB(s)c", "knots=26"),
    "m88": ("SA(rs)b", ""),
    "m90": ("SAB(rs)ab", "knots=0"),                  # smooth, featureless arms (gas stripped by the Virgo cluster)
    "m91": ("SBb(rs)", ""),
    "m94": ("(R)SA(r)ab", ""),                        # bright inner ring
    "m95": ("SB(r)b", ""),
    "m96": ("SAB(rs)ab", "lop=0.25,lopa=60"),         # weak, asymmetric arms
    "m98": ("SAB(s)ab", ""),
    "m99": ("SA(s)c", "lop=0.3,lopa=250,knots=24"),   # one arm more extended
    "m100": ("SAB(s)bc", "knots=22"),
    "m101": ("SAB(rs)cd", "floc=0.45,lop=0.35,lopa=200,knots=34"),  # lopsided, full of H II regions
    "m106": ("SAB(s)bc", ""),
    "m109": ("SB(rs)bc", ""),
}

STAGES = [("cd", 6), ("bc", 4), ("ab", 2), ("a", 1), ("b", 3), ("c", 5), ("d", 7), ("m", 8)]


def galaxy_painter(oid, messier):
    """A "galaxy:" painter key from a de Vaucouleurs type: stage, bar strength and inner ring."""
    kind, extra = GALAXY_TYPES[oid]
    t = kind.replace("(R)", "")
    bar = 1.0 if t.startswith("SB") else 0.5 if t.startswith("SAB") else 0.0
    body = re.sub(r"\(.*?\)", "", t[3:] if t.startswith("SAB") else t[2:])
    stage = next((v for k, v in STAGES if body.startswith(k)), 4)
    bl = 0.28 if bar >= 1 else 0.22
    ring = f",ring={bl * 1.15:.2f}" if "(r)" in t else ""
    parts = [f"s={stage}", f"bar={bar}", f"bl={bl}", "ba=40" + ring, f"seed={messier}"]
    return "galaxy:" + ",".join(parts) + ("," + extra if extra else "")


def read_harris():
    """Harris (2010 edition) structure per cluster id ("NGC6205"): c, rc, rh (arcmin), mu_V, and ellipticity."""
    def key(name):
        if name.strip().startswith("Pal 11"):
            return "MWSC3171"  # OpenNGC's id for Palomar 11
        m = re.match(r"(NGC|IC)\s*0*(\d+)", name.strip())
        return f"{m.group(1)}{int(m.group(2)):04d}" if m else name.strip()
    part, ellip, structure, ellip_col = 0, {}, {}, 0
    with open(HARRIS, encoding="latin-1") as fh:
        for line in fh:
            # The tables start at their column headers (the intro also mentions "PART II" and "PART III").
            if "[Fe/H]" in line and "ellip" in line:
                part = 2
                ellip_col = line.index("ellip") - 2
                continue
            if "v_r" in line and "r_c" in line:
                part = 3
                continue
            if part == 0:
                continue
            if not line.startswith(" ") or len(line) < 20 or not re.match(r" (NGC|IC|Pal|Ter|E |Ko|AM|Eridanus|Pyxis|Rup|Arp|Lynga|BH|Djorg|Ton|HP|UKS|FSR|2MS|GLIMPSE|Whiting|Liller|1636|Segue|Munoz|BH|Sag)", line):
                continue
            name, rest = line[:12], line[12:].split()
            if part == 2 and len(line.rstrip()) > ellip_col:
                try:
                    ellip[key(name)] = float(rest[-1])  # rows that reach the column end with it ("F3/4  0.05")
                except ValueError:
                    pass
            elif part == 3 and len(rest) >= 7:
                try:
                    lgth, lgtc, rho, mu, rh, rc = (float(v) for v in rest[-1:-7:-1])
                    c = float(rest[-8]) if rest[-7] in ("c", "c:") else float(rest[-7])  # "c" = core collapsed
                except ValueError:
                    continue
                structure[key(name)] = (c, rc, rh, mu)
    return {k: v + (ellip.get(k, 0.0),) for k, v in structure.items()}
OUT = "src/main/resources/assets/realnightsky/data/deep_sky.tsv"
NAMES_OUT = "tools/content/deep_sky_names.json"

# id, OpenNGC name (None = find by Messier number), English name, type, distance (ly), naked eye, painter,
# overrides (mag, major', minor', PA)
T = [
    ("m1", None, "Crab Nebula", "supernova_remnant", 6500, 0, "m1", {}),
    ("m2", None, "Messier 2", "globular_cluster", 37500, 0, "globular", {}),
    ("m3", None, "Messier 3", "globular_cluster", 34000, 0, "globular", {}),
    ("m4", None, "Messier 4", "globular_cluster", 7200, 0, "globular", {}),
    ("m5", None, "Messier 5", "globular_cluster", 24500, 0, "globular", {}),
    ("m6", None, "Butterfly Cluster", "open_cluster", 1600, 0, "open", {}),
    ("m7", None, "Ptolemy's Cluster", "open_cluster", 980, 1, "open", {"major": 80}),
    ("m8", None, "Lagoon Nebula", "emission_nebula", 4100, 1, "m8", {"mag": 6.0, "major": 90, "minor": 40, "pa": 90}),
    ("m9", None, "Messier 9", "globular_cluster", 25800, 0, "globular", {}),
    ("m10", None, "Messier 10", "globular_cluster", 14300, 0, "globular", {}),
    ("m11", None, "Wild Duck Cluster", "open_cluster", 6200, 0, "m11", {}),
    ("m12", None, "Messier 12", "globular_cluster", 15700, 0, "globular", {}),
    ("m13", None, "Hercules Cluster", "globular_cluster", 22200, 0, "m13", {"major": 20}),
    ("m14", None, "Messier 14", "globular_cluster", 30300, 0, "globular", {}),
    ("m15", None, "Messier 15", "globular_cluster", 33600, 0, "globular", {}),
    ("m16", None, "Eagle Nebula", "star_forming", 7000, 0, "m16", {"major": 35, "minor": 28}),
    ("m17", None, "Omega Nebula", "emission_nebula", 5500, 0, "m17", {"major": 20, "minor": 15, "pa": 120}),
    ("m18", None, "Messier 18", "open_cluster", 4900, 0, "open", {}),
    ("m19", None, "Messier 19", "globular_cluster", 28700, 0, "globular", {}),
    ("m20", None, "Trifid Nebula", "emission_nebula", 5200, 0, "m20", {"major": 28, "minor": 28}),
    ("m21", None, "Messier 21", "open_cluster", 4250, 0, "open", {}),
    ("m22", None, "Messier 22", "globular_cluster", 10600, 0, "m22", {"mag": 5.1}),
    ("m23", None, "Messier 23", "open_cluster", 2150, 0, "open", {}),
    ("m24", None, "Sagittarius Star Cloud", "star_cloud", 10000, 0, "m24", {"mag": 4.6}),
    ("m25", None, "Messier 25", "open_cluster", 2000, 0, "open", {}),
    ("m26", None, "Messier 26", "open_cluster", 5000, 0, "open", {}),
    ("m27", None, "Dumbbell Nebula", "planetary_nebula", 1360, 0, "m27", {"major": 8.0, "minor": 5.6, "pa": 30}),
    ("m28", None, "Messier 28", "globular_cluster", 17900, 0, "globular", {}),
    ("m29", None, "Messier 29", "open_cluster", 4000, 0, "open", {}),
    ("m30", None, "Messier 30", "globular_cluster", 27100, 0, "globular", {}),
    ("m31", None, "Andromeda Galaxy", "spiral_galaxy", 2500000, 1, "m31", {"major": 190, "minor": 60}),
    ("m32", None, "Messier 32", "elliptical_galaxy", 2500000, 0, "elliptical", {}),
    ("m33", None, "Triangulum Galaxy", "spiral_galaxy", 2730000, 0, "m33", {}),
    ("m34", None, "Messier 34", "open_cluster", 1500, 0, "open", {}),
    ("m35", None, "Messier 35", "open_cluster", 2800, 0, "open", {"mag": 5.3}),
    ("m36", None, "Pinwheel Cluster", "open_cluster", 4100, 0, "open", {}),
    ("m37", None, "Messier 37", "open_cluster", 4500, 0, "open", {}),
    ("m38", None, "Starfish Cluster", "open_cluster", 4200, 0, "open", {}),
    ("m39", None, "Messier 39", "open_cluster", 1000, 0, "open", {}),
    ("m40", None, "Winnecke 4", "double_star", 500, 0, "none", {"mag": 8.4}),
    ("m41", None, "Messier 41", "open_cluster", 2300, 0, "open", {}),
    ("m42", None, "Orion Nebula", "star_forming", 1340, 1, "m42", {"major": 85, "minor": 60}),
    ("m43", None, "De Mairan's Nebula", "emission_nebula", 1340, 0, "m43", {"major": 20, "minor": 15}),
    ("m44", None, "Beehive Cluster", "open_cluster", 577, 1, "open", {}),
    ("m45", None, "Pleiades", "open_cluster", 444, 1, "m45", {"mag": 1.6, "major": 110, "minor": 110}),
    ("m46", None, "Messier 46", "open_cluster", 5500, 0, "open", {}),
    ("m47", None, "Messier 47", "open_cluster", 1600, 0, "open", {}),
    ("m48", None, "Messier 48", "open_cluster", 1500, 0, "open", {}),
    ("m49", None, "Messier 49", "elliptical_galaxy", 56000000, 0, "elliptical", {}),
    ("m50", None, "Messier 50", "open_cluster", 3200, 0, "open", {}),
    ("m51", None, "Whirlpool Galaxy", "spiral_galaxy", 31000000, 0, "m51", {"major": 11.2, "minor": 6.9}),
    ("m52", None, "Messier 52", "open_cluster", 5000, 0, "open", {}),
    ("m53", None, "Messier 53", "globular_cluster", 58000, 0, "globular", {}),
    ("m54", None, "Messier 54", "globular_cluster", 87000, 0, "globular", {}),
    ("m55", None, "Messier 55", "globular_cluster", 17600, 0, "globular", {}),
    ("m56", None, "Messier 56", "globular_cluster", 32900, 0, "globular", {}),
    ("m57", None, "Ring Nebula", "planetary_nebula", 2570, 0, "m57", {"major": 1.4, "minor": 1.0, "pa": 60}),
    ("m58", None, "Messier 58", "barred_spiral", 62000000, 0, "spiral", {}),
    ("m59", None, "Messier 59", "elliptical_galaxy", 60000000, 0, "elliptical", {}),
    ("m60", None, "Messier 60", "elliptical_galaxy", 57000000, 0, "elliptical", {}),
    ("m61", None, "Messier 61", "spiral_galaxy", 52000000, 0, "spiral", {}),
    ("m62", None, "Messier 62", "globular_cluster", 22500, 0, "globular", {"mag": 6.5}),
    ("m63", None, "Sunflower Galaxy", "spiral_galaxy", 29000000, 0, "spiral", {}),
    ("m64", None, "Black Eye Galaxy", "spiral_galaxy", 17000000, 0, "m64", {}),
    ("m65", None, "Messier 65", "spiral_galaxy", 35000000, 0, "spiral", {}),
    ("m66", None, "Messier 66", "spiral_galaxy", 36000000, 0, "spiral", {}),
    ("m67", None, "Messier 67", "open_cluster", 2700, 0, "open", {}),
    ("m68", None, "Messier 68", "globular_cluster", 33000, 0, "globular", {}),
    ("m69", None, "Messier 69", "globular_cluster", 29700, 0, "globular", {"mag": 7.6}),
    ("m70", None, "Messier 70", "globular_cluster", 29300, 0, "globular", {"mag": 7.9}),
    ("m71", None, "Messier 71", "globular_cluster", 13000, 0, "globular", {"mag": 6.1}),
    ("m72", None, "Messier 72", "globular_cluster", 55000, 0, "globular", {}),
    ("m73", None, "Messier 73", "asterism", 2500, 0, "none", {"mag": 8.9}),
    ("m74", None, "Phantom Galaxy", "spiral_galaxy", 32000000, 0, "spiral", {}),
    ("m75", None, "Messier 75", "globular_cluster", 67500, 0, "globular", {}),
    ("m76", None, "Little Dumbbell Nebula", "planetary_nebula", 2500, 0, "m76", {"major": 2.7, "minor": 1.8, "pa": 40}),
    ("m77", None, "Cetus A", "spiral_galaxy", 47000000, 0, "spiral", {}),
    ("m78", None, "Messier 78", "reflection_nebula", 1350, 0, "reflection", {"major": 8, "minor": 6}),
    ("m79", None, "Messier 79", "globular_cluster", 41000, 0, "globular", {}),
    ("m80", None, "Messier 80", "globular_cluster", 32600, 0, "globular", {}),
    ("m81", None, "Bode's Galaxy", "spiral_galaxy", 11800000, 0, "m81", {}),
    ("m82", None, "Cigar Galaxy", "irregular_galaxy", 12000000, 0, "m82", {}),
    ("m83", None, "Southern Pinwheel Galaxy", "barred_spiral", 15000000, 0, "spiral", {}),
    ("m84", None, "Messier 84", "lenticular_galaxy", 60000000, 0, "elliptical", {}),
    ("m85", None, "Messier 85", "lenticular_galaxy", 60000000, 0, "elliptical", {}),
    ("m86", None, "Messier 86", "lenticular_galaxy", 52000000, 0, "elliptical", {}),
    ("m87", None, "Virgo A", "elliptical_galaxy", 53500000, 0, "m87", {}),
    ("m88", None, "Messier 88", "spiral_galaxy", 47000000, 0, "spiral", {}),
    ("m89", None, "Messier 89", "elliptical_galaxy", 50000000, 0, "elliptical", {}),
    ("m90", None, "Messier 90", "spiral_galaxy", 60000000, 0, "spiral", {}),
    ("m91", None, "Messier 91", "barred_spiral", 63000000, 0, "spiral", {}),
    ("m92", None, "Messier 92", "globular_cluster", 26700, 0, "globular", {}),
    ("m93", None, "Messier 93", "open_cluster", 3600, 0, "open", {}),
    ("m94", None, "Cat's Eye Galaxy", "spiral_galaxy", 16000000, 0, "spiral", {}),
    ("m95", None, "Messier 95", "barred_spiral", 33000000, 0, "spiral", {}),
    ("m96", None, "Messier 96", "spiral_galaxy", 31000000, 0, "spiral", {}),
    ("m97", None, "Owl Nebula", "planetary_nebula", 2000, 0, "m97", {"major": 3.4, "minor": 3.3}),
    ("m98", None, "Messier 98", "spiral_galaxy", 44000000, 0, "spiral", {}),
    ("m99", None, "Messier 99", "spiral_galaxy", 50000000, 0, "spiral", {}),
    ("m100", None, "Messier 100", "spiral_galaxy", 55000000, 0, "spiral", {}),
    ("m101", None, "Pinwheel Galaxy", "spiral_galaxy", 21000000, 0, "m101", {}),
    ("m102", "NGC5866", "Spindle Galaxy", "lenticular_galaxy", 50000000, 0, "edge", {}),
    ("m103", None, "Messier 103", "open_cluster", 10000, 0, "open", {}),
    ("m104", None, "Sombrero Galaxy", "spiral_galaxy", 31000000, 0, "m104", {}),
    ("m105", None, "Messier 105", "elliptical_galaxy", 32000000, 0, "elliptical", {}),
    ("m106", None, "Messier 106", "spiral_galaxy", 24000000, 0, "spiral", {}),
    ("m107", None, "Messier 107", "globular_cluster", 20900, 0, "globular", {"mag": 7.9}),
    ("m108", None, "Surfboard Galaxy", "barred_spiral", 46000000, 0, "edge", {}),
    ("m109", None, "Messier 109", "barred_spiral", 83000000, 0, "spiral", {}),
    ("m110", None, "Messier 110", "elliptical_galaxy", 2690000, 0, "elliptical", {}),
    # Famous naked-eye objects outside Messier's list (he worked from Paris, too far north for the southern ones).
    ("double_cluster", "C014", "Double Cluster", "open_cluster", 7500, 1, "double_cluster", {"mag": 3.7, "major": 60, "minor": 30, "pa": 90}),
    ("hyades", "C041", "Hyades", "open_cluster", 153, 1, "open", {"mag": 0.5}),
    ("omega_centauri", "NGC5139", "Omega Centauri", "globular_cluster", 17700, 1, "omega_centauri", {"major": 36}),
    ("tuc47", "NGC0104", "47 Tucanae", "globular_cluster", 14700, 1, "tuc47", {"mag": 4.1}),
    ("lmc", "ESO056-115", "Large Magellanic Cloud", "dwarf_galaxy", 163000, 1, "lmc", {"mag": 0.9}),
    ("smc", "NGC0292", "Small Magellanic Cloud", "dwarf_galaxy", 200000, 1, "smc", {"mag": 2.7, "major": 320, "minor": 185, "pa": 45}),
    ("carina_nebula", "NGC3372", "Carina Nebula", "star_forming", 8500, 1, "carina", {"mag": 1.0}),
]


# Planetary nebulae drawn with the "planetary" family. The Owl's eyes run roughly east-west (eyea is measured from
# its major axis; visual choice checked against north-up photos).
PLANETARY = {
    "m57": "planetary:shape=ring,boost=3",
    "m97": "planetary:shape=disk,bright=0.95,eye=0.32,eyea=100,boost=1.5",
}


def deg(text, hours):
    sign = -1 if text.strip().startswith("-") else 1
    parts = [float(p) for p in text.strip().lstrip("+-").split(":")]
    value = parts[0] + parts[1] / 60 + (parts[2] if len(parts) > 2 else 0) / 3600
    return sign * value * (15 if hours else 1)


def num(text):
    try:
        return float(text)
    except (TypeError, ValueError):
        return math.nan


CUT = 10.5
SKIP_TYPES = {"Dup", "*", "**", "*Ass", "Other", "NonEx", "Nova", "GPair", "GTrpl", "GGroup", "DrkN"}
# Virgo Cluster: galaxies within VIRGO_RADIUS degrees of M87 with radial velocities in this range count as members
# (their own velocities scatter too much to give a distance); 16.5 Mpc (Mei et al. 2007) is about 54 million ly.
VIRGO = (187.70593, 12.39112)
VIRGO_RADIUS = 8.0
VIRGO_LY = 54000000
# Nebulae (not the Phase 9 objects): OpenNGC's magnitude is often its lighting star's (IC 4592 "3.1" is nu Scorpii),
# which would make a famously faint glow blaze. Their glow is held to at most this surface brightness (mag per square
# arcminute; the Orion Nebula, the brightest, is 13.0). The catalog value still shows on the card for Caldwell and
# hand-listed objects ("cardmag="); for the rest the card hides it ("magest").
NEBULA_SB_FLOOR = 13.5
GLOWS = ("emission_nebula", "reflection_nebula", "star_forming", "supernova_remnant")
HUBBLE = 70.0  # km/s/Mpc, for galaxies outside the Local Volume and Virgo
LY_PER_MPC = 3.2616e6


def harris_extras():
    """Harris (2010) R_Sun (kpc, Part I) and integrated V_t (Part II) per cluster key."""
    def key(name):
        name = name.strip()
        if name.startswith("Pal 11"):
            return "MWSC3171"  # OpenNGC's id for Palomar 11
        m = re.match(r"(NGC|IC)\s*0*(\d+)", name)
        return f"{m.group(1)}{int(m.group(2)):04d}" if m else name
    dist, vt, part, vcol = {}, {}, 0, 0
    with open(HARRIS, encoding="latin-1") as fh:
        for line in fh:
            if "R_Sun" in line and "R_gc" in line:
                part = 1
                continue
            if "[Fe/H]" in line and "V_t" in line:
                part, vcol = 2, line.index("V_t")
                continue
            if "v_r" in line and "r_c" in line:
                part = 3
                continue
            if part not in (1, 2) or not line.startswith(" ") or len(line) < 20 or not line[1].isalpha():
                continue
            k = key(line[:12])
            try:
                if part == 1:
                    dist[k] = float(line[12:].split()[-5])
                else:
                    vt[k] = float(line[vcol - 1:vcol + 5])
            except (ValueError, IndexError):
                pass
    return dist, vt


DESIGNATIONS = {}  # extra names for rows that aren't in OpenNGC (dark nebulae)
DARK_OUTLINES = "src/main/resources/assets/realnightsky/data/dark_nebulae.tsv"


def designation(name):
    """How a catalog row's name is written on the card ("NGC 253", "IC 342", "Barnard 33")."""
    if name in DESIGNATIONS:
        return DESIGNATIONS[name]
    special = {"C009": "Sh2-155", "C014": "NGC 869 & 884", "C041": "Melotte 25", "C099": "", "B033": "Barnard 33",
               "MWSC3171": "Palomar 11", "ESO056-115": ""}
    if name in special:
        return special[name]
    for prefix, label in (("NGC", "NGC"), ("IC", "IC"), ("Mel", "Melotte"), ("UGC", "UGC"), ("PGC", "PGC"), ("H", "Harvard")):
        if name.startswith(prefix) and name[len(prefix):].isdigit():
            return f"{label} {int(name[len(prefix):])}"
    m = re.match(r"ESO(\d+)-(\d+)", name)
    if m:
        return f"ESO {int(m.group(1))}-{int(m.group(2))}"
    return name


def galaxy_from_hubble(hubble, major, minor, seed):
    """(type key, painter) for a galaxy from OpenNGC's Hubble type and shape."""
    h = hubble.strip()
    q = minor / major if major > 0 else 1.0
    if h.startswith("E") or h.startswith("S0"):
        kind = "elliptical_galaxy" if h.startswith("E") and "S0" not in h else "lenticular_galaxy"
        return kind, "elliptical"
    if h.startswith("I") or h.endswith("m"):
        return "dwarf_irregular", f"irregular:bar={0.6 if h.startswith(('IB', 'SB')) else 0},knots=8,seed={seed}"
    bar = 1.0 if h.startswith("SB") else 0.5 if h.startswith("SAB") else 0.0
    kind = "barred_spiral" if bar >= 1 else "spiral_galaxy"
    body = h[3:] if h.startswith("SAB") else h[2:] if h.startswith(("SB", "SA")) else h[1:]
    stage = next((v for k, v in STAGES if body.startswith(k)), 4)
    if q < 0.3:
        # Edge-on (Phase 16 family): early types have a big bulge and a strong lane; late types a thin, bluer disk.
        bulge = max(0.08, 0.5 - 0.07 * stage)
        lane = 0.85 if stage <= 4 else 0.6
        return kind, f"edge:bulge={bulge:.2f},lane={lane},off=0.1,warm={1 if stage <= 4 else 0},seed={seed}"
    bl = 0.28 if bar >= 1 else 0.22
    return kind, f"galaxy:s={stage},bar={bar},bl={bl},ba=40,seed={seed}"


def angular_deg(ra1, dec1, ra2, dec2):
    a1, d1, a2, d2 = map(math.radians, (ra1, dec1, ra2, dec2))
    c = math.sin(d1) * math.sin(d2) + math.cos(d1) * math.cos(d2) * math.cos(a1 - a2)
    return math.degrees(math.acos(max(-1.0, min(1.0, c))))


def magnitude(row):
    """V, or B - 0.8 without V (Phase 16's rule; the Phase 9 rows keep their old values)."""
    v, b = num(row["V-Mag"]), num(row["B-Mag"])
    return v if not math.isnan(v) else b - 0.8


def auto_painter(kind, row, seed):
    """A painter for a hand-listed object from its type (hand designs replace these in plan steps 4-5)."""
    if kind == "open_cluster":
        return "open"
    if kind == "planetary_nebula":
        return "planetary:shape=disk,eye=0,teal=1,bright=0.85,boost=6"
    if kind == "reflection_nebula":
        return f"emission:color=blue,bright=0.8,seed={seed}"
    if kind == "supernova_remnant":
        return f"filament:shell=1,threads=3,seed={seed}"
    if kind in ("emission_nebula", "star_forming"):
        return f"emission:seed={seed}"
    if kind == "dark_nebula":
        return "dark"
    if kind in ("elliptical_galaxy", "lenticular_galaxy", "dwarf_elliptical"):
        return "elliptical"
    major, minor = num(row["MajAx"]), num(row["MinAx"])
    return galaxy_from_hubble(row["Hubble"] or "Sbc", major, minor if not math.isnan(minor) else major, seed)[1]


def type_and_painter(row, seed, harris, harris_dist, harris_vt):
    """(type key, painter, distance ly, overrides) for an object from the cut."""
    t, name = row["Type"], row["Name"]
    if t == "G":
        major, minor = num(row["MajAx"]), num(row["MinAx"])
        kind, painter = galaxy_from_hubble(row["Hubble"], major, minor if not math.isnan(minor) else major, seed)
        return kind, painter, 0, {}
    if t == "GCl":
        h = harris.get(name)
        if h is None:
            return "globular_cluster", "globular", 0, {}  # clusters of the Magellanic Clouds (card-only anyway)
        over = {} if not math.isnan(num(row["V-Mag"])) else {"mag": harris_vt.get(name, magnitude(row))}
        return ("globular_cluster", "king:c={:.2f},rc={:.2f},rh={:.2f},mu={:.2f},e={:.2f}".format(*h),
                round(harris_dist.get(name, 0) * 3261.6, -2), over)
    if t == "OCl":
        return "open_cluster", "open", 0, {}
    if t == "PN":
        return "planetary_nebula", "planetary:shape=disk,eye=0,teal=1,bright=0.85,boost=6", 0, {}
    if t == "RfN":
        return "reflection_nebula", f"emission:color=blue,bright=0.8,seed={seed}", 0, {}
    if t == "SNR":
        return "supernova_remnant", f"filament:shell=1,threads=3,seed={seed}", 0, {}
    if t == "Cl+N":
        return "star_forming", f"emission:seed={seed}", 0, {}
    return "emission_nebula", f"emission:seed={seed}", 0, {}


def galaxy_distance(row, ra, dec):
    """About how far: Virgo Cluster members at the cluster's distance, others by the Hubble law past 1000 km/s."""
    v = num(row["RadVel"])
    if math.isnan(v):
        return 0
    if angular_deg(ra, dec, *VIRGO) < VIRGO_RADIUS and -500 < v < 2800:
        return VIRGO_LY
    if v < 1000:
        return 0  # nearby: their own motions swamp the expansion
    return round(v / HUBBLE * LY_PER_MPC, -6)


def main():
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    import deep_sky_caldwell as cw
    by_name, by_messier = {}, {}
    for path in SRC:
        with open(path, encoding="utf-8") as fh:
            for row in csv.DictReader(fh, delimiter=";"):
                by_name[row["Name"]] = row
                if row["M"] and row["Type"] != "Dup":
                    by_messier[int(row["M"])] = row
    lines = ["# Real Night Sky deep-sky catalog. Adapted from OpenNGC (CC BY-SA 4.0, Mattia Verga, "
             "https://github.com/mattiaverga/OpenNGC); this file is CC BY-SA 4.0.",
             "# id\tmessier\tsource\ttype\traDeg\tdecDeg\tmag\tmajorArcmin\tminorArcmin\tpaDeg\tdistanceLy\tconst\tnakedEye\tpainter"
             "\tcaldwell\tdesignation\talsoKnownAs\tflags"]
    lang = {}
    harris = read_harris()
    harris_dist, harris_vt = harris_extras()
    aka = {}
    for part, host in cw.MERGE.items():
        aka.setdefault(host, []).append(designation(part))
    rows = []  # (id, messier, row, kind, dist, naked, painter, overrides, caldwell, flags)

    def king(oid, row):
        h = harris.get(row["Name"])
        if h is None:
            sys.exit(f"{oid}: {row['Name']} not in the Harris catalogue")
        return "king:c={:.2f},rc={:.2f},rh={:.2f},mu={:.2f},e={:.2f}".format(*h)

    # 1. The 117 Phase 9 objects, exactly as before (plus their Caldwell number).
    used = set()
    for oid, source, name, kind, dist, naked, painter, over in T:
        messier = int(oid[1:]) if oid[0] == "m" and oid[1:].isdigit() else 0
        row = by_name[source] if source else by_messier[messier]
        if kind == "globular_cluster":
            painter = king(oid, row)
        elif oid in GALAXY_TYPES:
            painter = galaxy_painter(oid, messier)
        elif oid in PLANETARY:
            painter = PLANETARY[oid]
        if "mag" not in over:
            over = dict(over, mag=num(row["V-Mag"]) if row["V-Mag"] else num(row["B-Mag"]))  # the Phase 9 rule
        rows.append((oid, messier, row, kind, dist, naked, painter, over, cw.EXISTING.get(oid, 0), ""))
        lang[f"realnightsky.dso.{oid}"] = name
        used.add(row["Name"])

    # 2. The Caldwell objects not already in.
    for number, (source, name, kind, dist, naked, over) in sorted(cw.CALDWELL.items()):
        oid = f"c{number}"
        row = by_name[source]
        if kind == "globular_cluster":
            painter = king(oid, row)
            dist = dist or round(harris_dist[row["Name"]] * 3261.6, -2)
            if "mag" not in over and math.isnan(num(row["V-Mag"])):
                over = dict(over, mag=harris_vt[row["Name"]])
        else:
            painter = auto_painter(kind, row, number)
        if oid in cw.PART_OF:
            painter = "part"
        rows.append((oid, 0, row, kind, dist, naked, painter, over, number, ""))
        lang[f"realnightsky.dso.{oid}"] = name or designation(source)
        used.add(row["Name"])

    # 3. Famous nebulae the cut misses.
    for oid, (source, name, kind, dist, over, estimated) in cw.HAND.items():
        row = by_name[source]
        painter = "part" if oid in cw.PART_OF else auto_painter(kind, row, len(rows))
        rows.append((oid, 0, row, kind, dist, 0, painter, over, 0, "magest" if estimated else ""))
        lang[f"realnightsky.dso.{oid}"] = name
        used.add(row["Name"])

    # 4. Everything else in OpenNGC to V 10.5 (B - 0.8 without V).
    clouds = []
    for r in rows:
        if r[0] in ("lmc", "smc"):
            clouds.append((deg(r[2]["RA"], True), deg(r[2]["Dec"], False), r[7].get("major", num(r[2]["MajAx"])) / 2))
    for name, row in by_name.items():
        if row["Type"] in SKIP_TYPES or row["M"] or name in used or name in cw.MERGE:
            continue
        mag = magnitude(row)
        if not mag <= CUT:
            continue
        oid = re.sub(r"^(NGC|IC|Mel|UGC|PGC|H|ESO|MWSC)0*", lambda m: m.group(1).lower(), name)
        oid = re.sub(r"[^a-z0-9]+", "_", oid.lower())
        ra, dec = deg(row["RA"], True), deg(row["Dec"], False)
        in_cloud = any(angular_deg(ra, dec, cra, cdec) * 60 < radius for cra, cdec, radius in clouds)
        kind, painter, dist, over = type_and_painter(row, len(rows), harris, harris_dist, harris_vt)
        if in_cloud and name not in cw.CLOUD_EXCEPTIONS:
            painter = "part"
        dist = cw.CUT_DISTANCES.get(name, dist)
        if row["Type"] == "G" and not dist:
            dist = galaxy_distance(row, ra, dec)
        over = dict(over, **cw.CUT_OVERRIDES.get(name, {}))
        naked = 1 if mag <= 4.0 and row["Type"] in ("OCl", "Cl+N", "GCl") and not in_cloud else 0
        kind = cw.CUT_TYPES.get(name, kind)
        rows.append((oid, 0, row, kind, dist, naked, painter, over, 0, "cut"))
        lang[f"realnightsky.dso.{oid}"] = cw.NAMES.get(name, designation(name))
        used.add(name)

    # 4b. Dark nebulae without an OpenNGC row: placed at the middle of their traced outline (dark_nebulae.tsv).
    outlines = {}
    with open(DARK_OUTLINES, encoding="utf-8") as fh:
        for line in fh:
            if not line.startswith("#") and "\t" in line:
                oid, pts = line.rstrip("\n").split("\t")
                outlines[oid] = [tuple(map(float, p.split(","))) for p in pts.split(";")]
    for oid, (name, const, dist, naked, desig, inside) in cw.DARK.items():
        pts = outlines[oid]
        vx = sum(math.cos(math.radians(d)) * math.cos(math.radians(r)) for r, d in pts)
        vy = sum(math.cos(math.radians(d)) * math.sin(math.radians(r)) for r, d in pts)
        vz = sum(math.sin(math.radians(d)) for r, d in pts)
        ra, dec = math.degrees(math.atan2(vy, vx)) % 360, math.degrees(math.atan2(vz, math.hypot(vx, vy)))
        size = max(angular_deg(ra, dec, r, d) for r, d in pts) * 2 * 60
        ra, dec = inside
        fake = {"Name": oid.upper(), "RA": "0:0:0", "Dec": "0:0:0", "MajAx": "", "MinAx": "", "PosAng": "", "V-Mag": "", "B-Mag": "",
                "Const": const}
        rows.append((oid, 0, fake, "dark_nebula", dist, naked, "dark", {"ra": ra, "dec": dec, "major": round(size), "minor": round(size * 0.6)},
                     0, ""))
        lang[f"realnightsky.dso.{oid}"] = name
        DESIGNATIONS[fake["Name"]] = desig

    # 5. Hand-designed pictures replace the generated ones (painter and shape fixes).
    for i, r in enumerate(rows):
        if r[0] in cw.SHOWPIECES:
            painter, shape = cw.SHOWPIECES[r[0]]
            rows[i] = r[:6] + (painter, dict(r[7], **shape)) + r[8:]

    PHASE9_IDS = {t[0] for t in T}
    ids = set()
    for oid, messier, row, kind, dist, naked, painter, over, caldwell, flags in rows:
        if oid in ids:
            sys.exit(f"duplicate id {oid}")
        ids.add(oid)
        ra, dec = over.get("ra", deg(row["RA"], True)), over.get("dec", deg(row["Dec"], False))
        mag = over.get("mag", magnitude(row))
        major = over.get("major", num(row["MajAx"]))
        minor = over.get("minor", num(row["MinAx"]))
        if math.isnan(major):
            major = 5.0
        if math.isnan(minor):
            minor = major
        pa = over.get("pa", num(row["PosAng"]))
        if math.isnan(pa):
            pa = 0.0
        if math.isnan(mag):
            if kind != "dark_nebula":
                sys.exit(f"{oid}: no magnitude")
            mag, flags = 99.0, "nomag"
        flags = "" if flags == "cut" else flags
        if kind in GLOWS and kind != "reflection_nebula" and messier == 0 and oid not in PHASE9_IDS:
            # Mostly deep-red hydrogen light, which dark-adapted eyes barely see (DeepSkyVisibility.RED_GLOW).
            flags = ",".join(x for x in (flags, "red") if x)
        if kind in GLOWS and messier == 0 and oid not in PHASE9_IDS:
            floor = NEBULA_SB_FLOOR - 2.5 * math.log10(math.pi / 4 * max(1.0, major) * max(1.0, minor))
            if mag < floor:
                cut_row = flags == "" and caldwell == 0 and oid not in cw.HAND and kind != "star_forming"
                flags = ",".join(x for x in (flags, "magest" if cut_row else f"cardmag={mag:.1f}") if x)
                mag = floor
        const = "Ser" if row["Const"] in ("Se1", "Se2") else row["Const"][:3]  # OpenNGC splits Serpens in two
        lines.append("\t".join([oid, str(messier), row["Name"], kind, f"{ra:.5f}", f"{dec:.5f}", f"{mag:.1f}",
                                f"{major:.2f}", f"{minor:.2f}", f"{pa:.0f}", str(int(dist)), const, str(naked), painter,
                                str(caldwell), designation(row["Name"]).split(" NED")[0] or "-", ",".join(aka.get(oid, [])) or "-",
                                flags or "-"]))
    with open(OUT, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lines) + "\n")
    print("wrote", OUT, len(rows), "objects,", sum(1 for r in rows if r[8]), "Caldwell")
    if "--print-lang" in sys.argv:
        for k, v in lang.items():
            print(f'\t"{k}": "{v}",')
    if "--write-names" in sys.argv:
        import json
        with open(NAMES_OUT, "w", encoding="utf-8", newline="\n") as f:
            json.dump(dict({"_note": "Deep-sky names, written by tools/build_deep_sky.py --write-names (Phase 16)."}, **lang),
                      f, ensure_ascii=False, indent="\t")
            f.write("\n")


if __name__ == "__main__":
    main()

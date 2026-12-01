"""Phase 16 tables for tools/build_deep_sky.py: the Caldwell catalogue, hand-picked nebulae, names, merges.

All of this is typed by us (MIT): designations, names, types and rounded distances are facts.
- Caldwell list: checked against two lists (Wikipedia "Caldwell catalogue" and Fred Espenak's AstroPixels table,
  both read 2026-11-26; they agree on all 109).
- Distances: the Caldwell lists' values (rounded); galaxies updated to their Wikipedia infobox values (recent TRGB and
  Cepheid distances, read 2026-11-27; the Antennae's published values range 45-72 million ly, we use 70); globulars use
  the Harris catalogue instead (in the build tool). They're re-checked against NASA's Hubble Caldwell pages when the Stories are written (plan step 6).
- Size and magnitude overrides fix the OpenNGC values found during research (each one says why).
"""

# Caldwell number -> (OpenNGC row, English name or "" for the designation, type key, distance ly, naked eye,
# overrides). Numbers already in the mod (14, 41, 80, 92, 106) are in EXISTING instead.
CALDWELL = {
    1: ("NGC0188", "Polarissima Cluster", "open_cluster", 5400, 0, {}),
    2: ("NGC0040", "Bow-Tie Nebula", "planetary_nebula", 3500, 0, {}),
    3: ("NGC4236", "", "barred_spiral", 14000000, 0, {}),
    4: ("NGC7023", "Iris Nebula", "reflection_nebula", 1300, 0, {"major": 18, "minor": 18}),  # OpenNGC 10'x8' misses the outer dust
    5: ("IC0342", "Hidden Galaxy", "spiral_galaxy", 11000000, 0, {}),
    6: ("NGC6543", "Cat's Eye Nebula", "planetary_nebula", 3300, 0, {}),
    7: ("NGC2403", "", "spiral_galaxy", 9700000, 0, {}),
    8: ("NGC0559", "", "open_cluster", 3700, 0, {}),
    9: ("C009", "Cave Nebula", "emission_nebula", 2400, 0, {"mag": 7.7}),  # both lists: 7.7
    10: ("NGC0663", "", "open_cluster", 7200, 0, {}),
    11: ("NGC7635", "Bubble Nebula", "emission_nebula", 7100, 0, {"mag": 10.0}),
    12: ("NGC6946", "Fireworks Galaxy", "spiral_galaxy", 25000000, 0, {}),
    13: ("NGC0457", "Owl Cluster", "open_cluster", 7900, 0, {}),
    15: ("NGC6826", "Blinking Planetary", "planetary_nebula", 2200, 0, {}),
    16: ("NGC7243", "", "open_cluster", 2500, 0, {}),
    17: ("NGC0147", "", "dwarf_elliptical", 2500000, 0, {}),
    18: ("NGC0185", "", "dwarf_elliptical", 2100000, 0, {}),
    19: ("IC5146", "Cocoon Nebula", "star_forming", 3300, 0, {"major": 12, "minor": 12}),
    20: ("NGC7000", "North America Nebula", "emission_nebula", 2600, 1, {"minor": 100, "mag": 4.0}),  # both lists: ~4  # OpenNGC minor 30' is far too small
    21: ("NGC4449", "", "irregular_galaxy", 13000000, 0, {}),
    22: ("NGC7662", "Blue Snowball", "planetary_nebula", 3200, 0, {}),
    23: ("NGC0891", "Silver Sliver Galaxy", "spiral_galaxy", 27000000, 0, {}),
    24: ("NGC1275", "Perseus A", "elliptical_galaxy", 225000000, 0, {}),
    25: ("NGC2419", "Intergalactic Wanderer", "globular_cluster", 0, 0, {}),
    26: ("NGC4244", "", "spiral_galaxy", 14000000, 0, {}),
    27: ("NGC6888", "Crescent Nebula", "emission_nebula", 4700, 0, {}),
    28: ("NGC0752", "", "open_cluster", 1400, 0, {}),
    29: ("NGC5005", "", "spiral_galaxy", 65000000, 0, {}),
    30: ("NGC7331", "", "spiral_galaxy", 44000000, 0, {}),
    31: ("IC0405", "Flaming Star Nebula", "emission_nebula", 1500, 0, {"major": 37, "minor": 19}),  # Wikipedia 37'x19'
    32: ("NGC4631", "Whale Galaxy", "barred_spiral", 30000000, 0, {}),
    33: ("NGC6992", "Eastern Veil Nebula", "supernova_remnant", 2400, 0, {"major": 60, "minor": 8, "pa": 20}),
    34: ("NGC6960", "Western Veil Nebula", "supernova_remnant", 2400, 0, {"major": 70, "minor": 6, "pa": 170}),  # OpenNGC gives the whole loop's size
    35: ("NGC4889", "", "elliptical_galaxy", 320000000, 0, {}),
    36: ("NGC4559", "", "spiral_galaxy", 25000000, 0, {}),
    37: ("NGC6882", "", "open_cluster", 1950, 0, {"mag": 5.7}),  # C37 is "NGC 6885" (OpenNGC: same cluster as 6882); its 14.1 is wrong
    38: ("NGC4565", "Needle Galaxy", "spiral_galaxy", 38000000, 0, {}),
    39: ("NGC2392", "Eskimo Nebula", "planetary_nebula", 4200, 0, {}),
    40: ("NGC3626", "", "lenticular_galaxy", 75000000, 0, {}),
    42: ("NGC7006", "", "globular_cluster", 0, 0, {}),
    43: ("NGC7814", "", "spiral_galaxy", 40000000, 0, {}),
    44: ("NGC7479", "", "barred_spiral", 105000000, 0, {}),
    45: ("NGC5248", "", "spiral_galaxy", 69000000, 0, {}),
    46: ("NGC2261", "Hubble's Variable Nebula", "reflection_nebula", 2500, 0, {}),
    47: ("NGC6934", "", "globular_cluster", 0, 0, {}),
    48: ("NGC2775", "", "spiral_galaxy", 67000000, 0, {}),
    # The Rosette: one picture centered on its cluster NGC 2244 (OpenNGC row NGC2239); 80'x60' from both lists.
    49: ("NGC2239", "Rosette Nebula", "emission_nebula", 5200, 0, {"mag": 5.2, "major": 80, "minor": 60}),  # mag: NGC 2238 B - 0.8
    50: ("NGC2239", "", "open_cluster", 5200, 1, {}),
    51: ("IC1613", "", "dwarf_irregular", 2400000, 0, {}),
    52: ("NGC4697", "", "elliptical_galaxy", 40000000, 0, {}),
    53: ("NGC3115", "", "lenticular_galaxy", 32000000, 0, {}),  # nicknamed "Spindle", which M102 already uses
    54: ("NGC2506", "", "open_cluster", 10000, 0, {}),
    55: ("NGC7009", "Saturn Nebula", "planetary_nebula", 3000, 0, {}),
    56: ("NGC0246", "Skull Nebula", "planetary_nebula", 1600, 0, {"mag": 8.0}),  # OpenNGC V 10.9 is the star; both lists 8.0
    57: ("NGC6822", "Barnard's Galaxy", "dwarf_irregular", 1600000, 0, {}),
    58: ("NGC2360", "Caroline's Cluster", "open_cluster", 3700, 0, {}),
    59: ("NGC3242", "Ghost of Jupiter", "planetary_nebula", 4800, 0, {}),
    60: ("NGC4038", "Antennae Galaxies", "interacting_galaxies", 70000000, 0, {}),
    61: ("NGC4039", "", "interacting_galaxies", 70000000, 0, {}),
    62: ("NGC0247", "", "spiral_galaxy", 11000000, 0, {}),
    63: ("NGC7293", "Helix Nebula", "planetary_nebula", 650, 0, {"major": 25, "minor": 25}),  # outer halo ~25'
    64: ("NGC2362", "Tau Canis Majoris Cluster", "open_cluster", 4400, 1, {"mag": 4.1}),
    65: ("NGC0253", "Sculptor Galaxy", "spiral_galaxy", 11000000, 0, {"mag": 7.1}),  # OpenNGC V 11.1 is wrong; B 7.9
    66: ("NGC5694", "", "globular_cluster", 0, 0, {}),
    67: ("NGC1097", "", "barred_spiral", 45000000, 0, {}),
    68: ("NGC6729", "", "reflection_nebula", 420, 0, {"major": 1.5, "minor": 1.0, "mag": 9.7}),  # OpenNGC 25' is the whole dark cloud
    69: ("NGC6302", "Bug Nebula", "planetary_nebula", 3400, 0, {}),
    70: ("NGC0300", "", "spiral_galaxy", 6100000, 0, {}),
    71: ("NGC2477", "", "open_cluster", 4700, 0, {}),
    72: ("NGC0055", "", "barred_spiral", 6500000, 0, {}),
    73: ("NGC1851", "", "globular_cluster", 0, 0, {}),
    74: ("NGC3132", "Eight-Burst Nebula", "planetary_nebula", 2500, 0, {"mag": 8.2}),  # OpenNGC V 9.2 / B 8.2; both lists ~8
    75: ("NGC6124", "", "open_cluster", 1500, 0, {}),
    76: ("NGC6231", "", "open_cluster", 5200, 1, {}),
    77: ("NGC5128", "Centaurus A", "elliptical_galaxy", 12000000, 0, {}),
    78: ("NGC6541", "", "globular_cluster", 0, 0, {}),
    79: ("NGC3201", "", "globular_cluster", 0, 0, {}),
    81: ("NGC6352", "", "globular_cluster", 0, 0, {}),
    82: ("NGC6193", "", "open_cluster", 3800, 0, {"mag": 5.2}),
    83: ("NGC4945", "", "barred_spiral", 11000000, 0, {"mag": 8.5}),  # OpenNGC V 11.9 is wrong; B 9.3
    84: ("NGC5286", "", "globular_cluster", 0, 0, {}),
    85: ("IC2391", "Omicron Velorum Cluster", "open_cluster", 500, 1, {}),
    86: ("NGC6397", "", "globular_cluster", 0, 0, {}),
    87: ("NGC1261", "", "globular_cluster", 0, 0, {}),
    88: ("NGC5823", "", "open_cluster", 3400, 0, {}),
    89: ("NGC6087", "S Normae Cluster", "open_cluster", 3300, 0, {}),
    90: ("NGC2867", "", "planetary_nebula", 5500, 0, {}),
    91: ("NGC3532", "Wishing Well Cluster", "open_cluster", 1600, 1, {"major": 50}),  # OpenNGC 12' is the core; lists ~50'
    93: ("NGC6752", "", "globular_cluster", 0, 0, {}),
    94: ("NGC4755", "Jewel Box", "open_cluster", 6400, 1, {"mag": 4.2}),
    95: ("NGC6025", "", "open_cluster", 2500, 0, {}),
    96: ("NGC2516", "Southern Beehive", "open_cluster", 1300, 1, {}),
    97: ("NGC3766", "Pearl Cluster", "open_cluster", 5800, 0, {}),
    98: ("NGC4609", "", "open_cluster", 4200, 0, {}),
    # Coalsack: OpenNGC's C099 position (12h31m) is on the cloud's western edge; the outline traced from our Milky Way
    # map (tools/build_dark_nebulae.py) is centered at 12h57m -62.7, near Wikipedia's 12h50m -62.5. Size: Wikipedia 7°x5°.
    99: ("C099", "Coalsack", "dark_nebula", 590, 1, {"major": 420, "minor": 300, "ra": 193.5, "dec": -62.6}),
    100: ("IC2944", "Running Chicken Nebula", "star_forming", 6000, 0, {"major": 75, "minor": 40}),  # the glow, not only the cluster
    101: ("NGC6744", "", "spiral_galaxy", 24000000, 0, {}),
    102: ("IC2602", "Southern Pleiades", "open_cluster", 480, 1, {"mag": 1.9}),
    103: ("NGC2070", "Tarantula Nebula", "star_forming", 160000, 0, {"major": 40, "minor": 25}),  # OpenNGC 16' is the core
    104: ("NGC0362", "", "globular_cluster", 0, 0, {}),
    105: ("NGC4833", "", "globular_cluster", 0, 0, {}),
    107: ("NGC6101", "", "globular_cluster", 0, 0, {}),
    108: ("NGC4372", "", "globular_cluster", 0, 0, {}),
    109: ("NGC3195", "", "planetary_nebula", 5400, 0, {}),
}

# Caldwell objects already in the mod since Phase 9: id -> Caldwell number.
EXISTING = {"double_cluster": 14, "hyades": 41, "omega_centauri": 80, "carina_nebula": 92, "tuc47": 106}

# Famous objects the magnitude cut misses (no magnitude in OpenNGC), from each Wikipedia infobox (read 2026-11-26).
# id -> (OpenNGC row, name, type, distance, overrides, magnitude is an estimate for brightness only)
HAND = {
    "ngc2024": ("NGC2024", "Flame Nebula", "emission_nebula", 1350, {"mag": 10.0}, False),
    "ngc281": ("NGC0281", "Pacman Nebula", "emission_nebula", 9500, {"mag": 7.4}, False),
    # IC 1396 (the Elephant's Trunk's glow): OpenNGC's 14'x4' is the trunk; the H II region is ~170' (image scales).
    "ic1396": ("IC1396", "Elephant's Trunk Nebula", "star_forming", 2400, {"major": 170, "minor": 140, "mag": 3.5}, True),
    "ngc2359": ("NGC2359", "Thor's Helmet", "emission_nebula", 12000, {"major": 9, "minor": 6, "mag": 11.5}, True),
    "ngc6334": ("NGC6334", "Cat's Paw Nebula", "emission_nebula", 4400, {"major": 35, "minor": 20, "mag": 8.0}, True),
    "ngc1977": ("NGC1977", "Running Man Nebula", "reflection_nebula", 1500, {"major": 20, "minor": 10, "mag": 7.0}, False),
    "ngc2174": ("NGC2174", "Monkey Head Nebula", "emission_nebula", 6400, {"major": 40, "minor": 40, "mag": 6.8}, False),
    "ngc2736": ("NGC2736", "Pencil Nebula", "supernova_remnant", 815, {"mag": 12.0}, False),
    "ic443": ("IC0443", "Jellyfish Nebula", "supernova_remnant", 5000, {}, False),
    "b33": ("B033", "Horsehead Nebula", "dark_nebula", 1375, {"major": 8, "minor": 6, "mag": 6.8}, True),
}

# Names we give objects from the cut (well-known nicknames; everything else shows its designation).
NAMES = {
    "IC1805": "Heart Nebula",
    "IC1848": "Soul Nebula", "IC2574": "Coddington's Nebula", "IC4604": "Rho Ophiuchi Nebula", "IC5070": "Pelican Nebula",
    "NGC1316": "Fornax A", "NGC1499": "California Nebula", "NGC1555": "Hind's Variable Nebula", "NGC1980": "Lower Sword Cluster",
    "NGC1981": "Upper Sword Cluster", "NGC2264": "Christmas Tree Cluster", "NGC2301": "Great Bird Cluster",
    "NGC3918": "Blue Planetary", "NGC4490": "Cocoon Galaxy", "NGC6818": "Little Gem Nebula", "NGC6819": "Foxhead Cluster",
    "ESO351-030": "Sculptor Dwarf Galaxy", "ESO356-004": "Fornax Dwarf Galaxy", "PGC088608": "Sextans Dwarf Galaxy",
    "UGC05470": "Leo I Dwarf Galaxy", "MWSC3171": "Palomar 11",
}

# Size fixes for objects from the cut (Wikipedia infoboxes, read 2026-11-26).
CUT_OVERRIDES = {
    "IC1805": {"major": 150, "minor": 150},  # Heart: OpenNGC 60' is the cluster area
    "IC1848": {"major": 150, "minor": 75},   # Soul
    "IC0434": {"major": 60, "minor": 40},
}

# Types for objects from the cut that their OpenNGC class doesn't say (dwarf spheroidals are "E" there).
CUT_TYPES = {"ESO351-030": "dwarf_elliptical", "ESO356-004": "dwarf_elliptical", "PGC088608": "dwarf_elliptical",
             "UGC05470": "dwarf_elliptical"}

# Distances for objects from the cut that the data can't give (ly; Wikipedia, read 2026-11-26).
CUT_DISTANCES = {
    "NGC1316": 62000000, "ESO351-030": 290000, "ESO356-004": 460000, "PGC088608": 280000, "UGC05470": 820000,
    "IC2574": 13000000, "IC0405": 1500, "IC1805": 7500, "IC1848": 7500, "IC5070": 1800, "NGC1499": 1000,
    "IC0434": 1350, "IC4604": 460, "NGC2264": 2400,
}

# Parts of one object: OpenNGC row -> the id of the object that draws it (the row becomes an "also known as").
MERGE = {
    "NGC0869": "double_cluster", "NGC0884": "double_cluster", "NGC6523": "m8", "NGC6530": "m8", "IC4703": "m16",
    "NGC5195": "m51", "NGC6995": "c33", "NGC2238": "c49", "NGC2246": "c49", "NGC2237": "c49", "NGC1973": "ngc1977",
    "NGC1975": "ngc1977",
}

# Card-only objects (painter "part"): inside another object's picture, still clickable.
PART_OF = {"c61": "c60", "c103": "lmc", "b33": "ic434"}

# Objects inside the Magellanic Clouds are card-only, except this foreground Milky Way globular.
CLOUD_EXCEPTIONS = {"NGC0362"}

# Hand-designed pictures (Phase 16 steps 4-5): id -> (painter, shape overrides). Shapes were measured on north-up
# DSS2 / Pan-STARRS / Mellinger cutouts from CDS hips2fits (2026-11-26/27), in arcminutes from the
# catalog position, x west, y south. The drawings are ours; no pixels are copied.
SHOWPIECES = {
    "ic434": ("ic434", {}),  # IC 434 with the Horsehead cut out (NebulaFamilies.horsehead)
    # Supernova remnants
    "c34": ("filament:seed=34,bow=0.21,ox=-4.1,oy=-3.75,threads=3", {"major": 63, "minor": 6, "pa": 343}),   # 52 Cyg on the arc
    "c33": ("filament:seed=33,bow=-0.36,ox=4.7,oy=15,threads=3,lead=-1", {"major": 66, "minor": 8, "pa": 328}),  # bows east
    "ngc2736": ("filament:seed=2736,bow=0.05,ox=0.9,oy=2.2,threads=3", {"major": 22, "minor": 3, "pa": 19}),
    "ic443": ("filament:seed=443,shell=1,side=270,ox=-7.7,oy=-4.6,threads=3", {"major": 32, "minor": 30, "pa": 0}),  # bright east side
    "c27": ("filament:seed=27,shell=1,side=90,ox=-1,oy=1,threads=3", {"major": 15, "minor": 13, "pa": 35}),  # Crescent: N and W bright
    # Glowing nebulae
    "c20": ("glow:seed=20,bright=0.75,o=-44/-90;2/-97;39/-83;46/-46;39/-18;30/6;16/18;2/25;-12/32;-3/51;18/67;2/74;-21/55;-44/28;"
            "-58/-14;-58/-60,d=18/35/14/11,r=-15/38/15/64/3", {}),
    "ic5070": ("glow:seed=5070,bright=0.75,ox=8,oy=15,r=-8/-8/12/10/2", {}),
    "c9": ("glow:seed=9,bright=0.55,r=-1.7/-10.7/10/-6.7/1.2;10/-6.7/11.7/-1.7/1.2,d=4.3/-3.3/4/3", {}),
    "c11": ("glow:seed=11,bright=0.8,sc=0.7,ox=1,oy=-1,q=0.2/1.5/1.4/0.2/0", {}),
    "c31": ("glow:seed=31,bright=0.75,sc=0.85,ox=4,oy=-8,b=2/2.6/4/3.5", {"pa": 60}),
    "c49": ("emission:seed=49,hollow=0.25", {}),
    "c4": ("glow:seed=4,color=blue,sc=0.8,k=0/0/1.6/1.6", {}),
    "c19": ("glow:seed=19,sc=0.8,d=2.8/1.7/0.7/0.7", {}),
    "c100": ("glow:seed=100,sc=0.9,ox=-12,oy=15,k=-20/30/10/8", {"pa": 135}),
    "c46": ("glow:seed=46,color=blue,boost=6,o=-0.13/0.5;-0.5/0;-0.6/-1;-0.4/-2.3;0.3/-2.6;0.7/-1.6;0.5/-0.4;0.1/0.45,"
            "k=-0.15/0.15/0.35/0.4", {"major": 3.2, "minor": 1.4}),
    "c68": ("glow:seed=68,color=blue,boost=6,sc=1,k=0/0/0.4/0.4", {}),
    "ngc2024": ("glow:seed=2024,sc=0.6,oy=-1.5,s=-0.8/-1.5/-0.8/6.9/0.6;-0.8/0/-5/-0.8/0.4;-0.8/0.5/3.5/-3.5/0.4,"
                "k=-5.4/0/3.5/3.5;4.6/0/3.5/3.5", {}),
    "ngc281": ("glow:seed=281,sc=0.75,ox=1,oy=-2,s=-3/4/11/2/1.0,d=-1.5/1.5/1.5/1.5", {}),
    "ic1396": ("glow:seed=1396,bright=0.6,oy=-6,s=45/-5/30/0/2;30/0/22/2/1.5,r=45/-7.5/22/-1.5/0.8", {}),
    "ngc2359": ("glow:seed=2359,bright=0.6,sc=0.5,q=0.46/-0.77/1.9/0.3/1,r=-1.5/1.9/3.5/3.5/0.5;0/-1.9/-8/-2.3/0.5;3.5/3.5/8.5/3.1/0.5",
                {"major": 18, "minor": 8}),
    "ngc6334": ("glow:seed=6334,bright=0.6,sc=1,ox=6,oy=-8,k=0/-12.7/4.2/4.2;0/-0.5/5/5;12.7/-0.5/3.5/3.5;12.7/-15/4.5/4,d=6/-22/1/1",
                {"major": 50, "minor": 40}),
    "ngc1977": ("glow:seed=1977,color=blue,ox=-0.6,oy=-0.6,k=-0.6/-9.9/1.5/1.5;2.2/-6.8/1.8/1.6,d=0.6/3.8/2/1.5", {"major": 14, "minor": 7, "pa": 90}),
    "ngc2174": ("glow:seed=2174,sc=0.65,ox=-5.8,oy=4.6,r=1.5/-3/3.5/10/1.2", {}),  # rim on the west side
    "ngc1499": ("glow:seed=1499,bright=0.7,ox=38,oy=-10,r=-29.9/11.1/94.9/-52.5/4", {"major": 156, "minor": 30, "pa": 117}),
    "ic1805": ("glow:seed=1805,bright=0.7,rim=0.8,o=0/-16.4;-20.5/-31;-41/-26;-47.6/-8.2;-36.9/16.4;-20.5/41;0/64;16.4/45;28.7/20.5;"
               "32.8/-8.2;23/-26;8.2/-26,k=45/-37/5/5", {}),
    "ic1848": ("glow:seed=1848,bright=0.6,ox=-26,oy=-4", {"pa": 90}),
    # Planetary nebulae (shapes from references and the literature; tiny ones boosted while small)
    "c6": ("planetary:shape=shells,halo=2.2", {"major": 0.45, "minor": 0.35, "pa": 10}),
    "c69": ("planetary:shape=bipolar", {"major": 2.0, "minor": 0.9, "pa": 100}),
    "c55": ("planetary:shape=ansae", {"major": 0.7, "minor": 0.45, "pa": 75}),
    "c59": ("planetary:shape=shells,halo=1.8", {}),  # no north-up reference for its ansae: shells only
    "c39": ("planetary:shape=shells,halo=1.6", {}),
    "c2": ("planetary:shape=ring,boost=6", {}),
    "c63": ("planetary:shape=ring,bright=0.5,boost=1", {}),  # big and faint
    "c74": ("planetary:shape=ring,boost=6", {}),
    "c56": ("planetary:shape=ring,bright=0.6,boost=2", {}),
    "c109": ("planetary:shape=ring,bright=0.8,boost=6", {}),
    "c15": ("planetary:shape=disk,eye=0,teal=1,bright=1.0,boost=8", {}),
    "c22": ("planetary:shape=disk,eye=0,teal=1,bright=1.1,boost=8", {}),
    "c90": ("planetary:shape=disk,eye=0,teal=1,bright=0.9,boost=8", {}),
    # Galaxies
    "c77": ("cena", {}),
    "c60": ("antennae", {}),
    "c23": ("edge:bulge=0.25,lane=0.9,off=0.12,seed=23", {}),
    "c38": ("edge:bulge=0.45,lane=0.9,off=0.12,seed=38", {}),
    "c32": ("edge:bulge=0.1,lane=0.35,off=0.1,warm=0,seed=32", {}),
    "c26": ("edge:bulge=0.05,lane=0.4,off=0.1,warm=0,seed=26", {}),
    "c43": ("edge:bulge=0.6,lane=0.8,off=0.1,seed=43", {}),
    "c65": ("edge:bulge=0.15,lane=0.55,off=0.2,warm=0,seed=65", {}),
    "c57": ("irregular:bar=1,barlen=0.6,knots=12,seed=57", {"major": 17.4, "minor": 14, "pa": 10}),
    "c72": ("irregular:bar=1,barlen=0.7,knots=10,seed=72", {}),
    "c21": ("irregular:bar=0.6,barlen=0.6,knots=16,seed=21", {}),
    "c51": ("irregular:bar=0,knots=10,seed=51", {}),
    "c67": ("galaxy:s=3,bar=1.0,bl=0.4,ba=40,seed=67,knots=20", {}),
    "c5": ("galaxy:s=6,bar=0.5,bl=0.22,ba=40,seed=5,floc=0.3,knots=24", {}),
    "c12": ("galaxy:s=6,bar=0.5,bl=0.22,ba=40,seed=12,floc=0.35,knots=30", {}),
    "c7": ("galaxy:s=6,bar=0.5,bl=0.22,ba=40,seed=7,floc=0.5,knots=30", {}),
    "c70": ("galaxy:s=6,bar=0.0,bl=0.22,ba=40,seed=70,floc=0.4,knots=24", {}),
}

# Dark nebulae with no OpenNGC row (Phase 16): id -> (name, constellation, distance ly, naked eye, designation).
# Their position and size come from the outline traced by tools/build_dark_nebulae.py (dark_nebulae.tsv).
# Pipe: Barnard 59 (stem) to Barnard 78 (bowl), ~650 ly (Wikipedia, read 2026-11-26).
# The card position is a point inside the cloud (the outline's average point can fall outside a bent shape): the Pipe's
# bowl, Barnard 78 (17h33m -26.0), and a point in the Rift's lane in Aquila.
DARK = {
    "pipe": ("Pipe Nebula", "Oph", 650, 1, "Barnard 59, 65-67, 78", (263.3, -26.0)),
    "great_rift": ("Great Rift", "Aql", 0, 1, "", (284.0, 2.0)),
}

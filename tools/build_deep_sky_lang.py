"""Merges Phase 9 text (deep-sky names, types, settings and card facts) into en_us.json.

Run from the repo root:  py -3.12 -I tools/build_deep_sky_lang.py
Existing keys with the same names are replaced; everything else in the file is kept in order.
"""
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_deep_sky  # noqa: E402
import deep_sky_facts_catalog  # noqa: E402
import deep_sky_facts_naked  # noqa: E402
import deep_sky_facts_show  # noqa: E402

LANG = "src/main/resources/assets/realnightsky/lang/en_us.json"

TEXT = {
    "realnightsky.dso.type.supernova_remnant": "Supernova remnant",
    "realnightsky.dso.type.globular_cluster": "Ball of ancient stars",
    "realnightsky.dso.type.open_cluster": "Young star family",
    "realnightsky.dso.type.emission_nebula": "Glowing gas cloud",
    "realnightsky.dso.type.star_forming": "Star nursery",
    "realnightsky.dso.type.star_cloud": "Milky Way star cloud",
    "realnightsky.dso.type.planetary_nebula": "Shell of a dying star",
    "realnightsky.dso.type.spiral_galaxy": "Spiral galaxy",
    "realnightsky.dso.type.elliptical_galaxy": "Elliptical galaxy",
    "realnightsky.dso.type.lenticular_galaxy": "Lens-shaped galaxy",
    "realnightsky.dso.type.barred_spiral": "Barred spiral galaxy",
    "realnightsky.dso.type.irregular_galaxy": "Starburst galaxy",
    "realnightsky.dso.type.dwarf_galaxy": "Dwarf galaxy, our neighbor",
    "realnightsky.dso.type.reflection_nebula": "Dust lit by starlight",
    "realnightsky.dso.type.double_star": "Two stars, not a nebula",
    "realnightsky.dso.type.asterism": "Chance group of stars",
    "realnightsky.dso.kind.galaxy": "Galaxy",
    "realnightsky.dso.kind.nebula": "Nebula",
    "realnightsky.dso.kind.planetary_nebula": "Planetary nebula",
    "realnightsky.dso.kind.open_cluster": "Star cluster",
    "realnightsky.dso.kind.globular_cluster": "Globular cluster",
    "realnightsky.dso.kind.stars": "Stars",
    "realnightsky.dso.up_close": "%s · up close",
    "realnightsky.dso.distance": "About %s light-years",
    "realnightsky.dso.size_moons": "%s full Moons wide",
    "realnightsky.dso.size_arcmin": "%s′ across",
    "realnightsky.find.tip_dark_sky": "Best on a dark, moonless night; hold the spyglass and click it.",
    "realnightsky.config.group.deep_sky": "Milky Way & deep sky",
    "realnightsky.config.show_milky_way": "Milky Way",
    "realnightsky.config.show_milky_way.description": "The glow of our galaxy, from NASA's all-sky map, on dark nights. Faint on purpose, like a real dark sky; the Moon washes it out. With Complementary, turn off its own made-up \"night nebula\" so they don't double up.",
    "realnightsky.config.milky_way_brightness": "Milky Way brightness",
    "realnightsky.config.milky_way_brightness.description": "100% is about as bright as from a dark countryside. Higher looks more like a long-exposure photo.",
    "realnightsky.config.milky_way_dust": "Star dust",
    "realnightsky.config.milky_way_dust.description": "Tiny squares in the mod's star style, thickest where the Milky Way is brightest, so it looks built from stars. Through the spyglass they grow into a field of faint stars.",
    "realnightsky.config.show_deep_sky": "Nebulae, clusters & galaxies",
    "realnightsky.config.show_deep_sky.description": "All 110 Messier objects and 7 famous extras, as pixel pictures through the spyglass. The 13 you can see by eye also show as faint smudges and can be clicked like planets.",
    "realnightsky.config.deep_sky_brightness": "Deep-sky brightness",
    "realnightsky.config.deep_sky_brightness.description": "How bright the nebula, cluster and galaxy pictures are.",
}


def main():
    with open(LANG, encoding="utf-8") as f:
        lang = json.load(f)
    add = dict(TEXT)
    for oid, _src, name, *_ in build_deep_sky.T:
        add[f"realnightsky.dso.{oid}"] = name
    count = 0
    for oid, sets in deep_sky_facts_naked.FACTS.items():
        for set_name, facts in sets.items():
            for i, fact in enumerate(facts, 1):
                add[f"realnightsky.dso.{oid}.{set_name}.{i}"] = fact
                count += 1
    for module in (deep_sky_facts_show, deep_sky_facts_catalog):
        for oid, facts in module.FACTS.items():
            for i, fact in enumerate(facts, 1):
                add[f"realnightsky.dso.{oid}.fact.{i}"] = fact
                count += 1
    ids = {t[0] for t in build_deep_sky.T}
    naked = {t[0] for t in build_deep_sky.T if t[5]}
    missing = [i for i in ids if f"realnightsky.dso.{i}.fact.1" not in add and f"realnightsky.dso.{i}.hold.1" not in add]
    if missing:
        sys.exit("no facts for: " + ", ".join(sorted(missing)))
    wrong = [i for i in naked if f"realnightsky.dso.{i}.hold.1" not in add]
    if wrong:
        sys.exit("naked-eye objects need hold/zoom sets: " + ", ".join(sorted(wrong)))
    # Drop old Phase 9 keys, then append the new ones at the end.
    lang = {k: v for k, v in lang.items() if not k.startswith("realnightsky.dso.")}
    lang.update(add)
    with open(LANG, "w", encoding="utf-8", newline="\n") as f:
        json.dump(lang, f, ensure_ascii=False, indent="\t")
        f.write("\n")
    print(f"wrote {LANG}: {len(add)} Phase 9 keys, {count} facts")


if __name__ == "__main__":
    main()

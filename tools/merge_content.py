"""Merges Phase 10 content batches (tools/content/*.json) into the English lang file.

Run from the repo root:  python tools/merge_content.py
Keys starting with "_" are notes and are skipped. Existing keys are replaced; new ones are added at the end.
"""
import collections
import json
import pathlib

LANG = pathlib.Path("src/main/resources/assets/realnightsky/lang/en_us.json")
lang = json.loads(LANG.read_text(encoding="utf-8"), object_pairs_hook=collections.OrderedDict)
added = changed = 0
for batch in sorted(pathlib.Path("tools/content").glob("*.json")):
    for key, value in json.loads(batch.read_text(encoding="utf-8")).items():
        if key.startswith("_"):
            continue
        if key not in lang:
            added += 1
        elif lang[key] != value:
            changed += 1
        lang[key] = value
LANG.write_text(json.dumps(lang, ensure_ascii=False, indent="\t") + "\n", encoding="utf-8")
print(f"merged: {added} added, {changed} changed, {len(lang)} keys in all")

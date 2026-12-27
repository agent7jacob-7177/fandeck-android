#!/usr/bin/env python3
"""R18's test stats.json, built from the soccer pack the app is built with (docs/REGRESSION.md).

Usage: r18_stats_file.py STEP OUT
Writes the app's stored form (an empty ETag line, then the file) to OUT. Every player's revision is STEP
higher than the pack's, so the file counts. With STEP 2 every player also has one more appearance and one
more goal than the pack, so whichever card is pinned has news.
"""
from __future__ import annotations

import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools" / "content"))
import stats_json  # noqa: E402
from wikidata_map import is_senior_team  # noqa: E402


def one_more(entry: dict, names: dict[str, str]) -> None:
    """Adds a match with a goal to a spell the card counts (the running club one if any) and to the block."""
    # A college side or the like is not counted by the card, and a spell without numbers is often one.
    counted = [s for s in entry.get("teams") or [] if "a" in s and is_senior_team(names[s["i"]])]
    if counted:
        running = [s for s in counted if "e" not in s and not s.get("n")]
        spell = (running or counted)[-1]
        spell["a"] += 1
        spell["g"] = spell.get("g", 0) + 1
    block = entry.get("all_competitions") or {}
    for key in ("appearances", "goals", "league_appearances", "league_goals"):
        if key in block:
            block[key] += 1


def main(step: int, out: Path) -> None:
    pack = ROOT / "app" / "src" / "main" / "assets" / "content" / "soccer" / "pack.json"
    athletes = {a["id"]: a for a in json.loads(pack.read_text(encoding="utf-8"))["athletes"]}
    doc = stats_json.build(athletes)
    for qid, entry in doc["players"].items():
        entry["revid"] = stats_json.pack_revid(athletes[qid]) + step
        if step == 2:
            one_more(entry, doc["teams"])
    out.write_text("\n" + stats_json.dumps(doc), encoding="utf-8")


if __name__ == "__main__":
    main(int(sys.argv[1]), Path(sys.argv[2]))

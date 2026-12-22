#!/usr/bin/env python3
"""Copy refreshed fields from the drafts into the published extra packs (task 1827).

Usage:
    python3 tools/content/rebuild_extras.py [--dry-run]

For every athlete of every extra pack in index.json: `awards` (with content/overrides/<sport>.json applied),
`birth_place` and `all_competitions` are taken from the draft. Nothing else changes, so the reviewed text and
the pack's own `team` and `squad_number` stay. A pack with a change gets the next pack_version.
"""
from __future__ import annotations

import argparse
import json
import sys
from datetime import datetime, timezone
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from build_pack import ASSETS_DIR, INDEX_PATH, V1_DIR, _copy_to_assets, _load_json, _write_json  # noqa: E402
from overrides import apply_award_overrides, load_overrides  # noqa: E402

ATHLETES = Path(__file__).resolve().parents[2] / "content" / "athletes"
FIELDS = ("awards", "birth_place", "all_competitions")


def load_drafts(sport: str) -> dict[str, dict]:
    """{qid: draft}; the featured draft wins, because the daily refresh keeps it current."""
    drafts: dict[str, dict] = {}
    for directory in sorted(ATHLETES.glob(f"{sport}*")):  # "soccer" sorts before "soccer-epl"
        for path in directory.glob("Q*.json"):
            drafts.setdefault(path.stem, _load_json(path))
    return drafts


def update_athlete(athlete: dict, draft: dict, entry: dict | None) -> bool:
    """Copy FIELDS from the draft; True when something changed."""
    source = dict(draft, awards=apply_award_overrides(draft.get("awards") or [], entry))
    changed = False
    for field in FIELDS:
        value = source.get(field)
        if value is not None and athlete.get(field) != value:
            athlete[field] = value
            changed = True
    page = (athlete.get("all_competitions") or {}).get("source_url", "").split("#", 1)[0]
    if page and page not in athlete.setdefault("sources", []):
        athlete["sources"].append(page)
        changed = True
    return changed


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Update awards, birthplaces and totals in the extra packs")
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args(argv)

    index = _load_json(INDEX_PATH)
    drafts: dict[str, dict[str, dict]] = {}
    any_change = False
    for ref in index.get("extra_packs", []):
        sport = ref["sport"]
        if sport not in drafts:
            drafts[sport] = load_drafts(sport)
        overrides = load_overrides(sport)
        path = V1_DIR / ref["path"]
        pack = _load_json(path)
        changed = sum(
            update_athlete(a, drafts[sport][a["id"]], overrides.get(a["id"]))
            for a in pack["athletes"] if a["id"] in drafts[sport]
        )
        totals = sum("all_competitions" in a for a in pack["athletes"])
        print(f"{ref['path']}: {changed} of {len(pack['athletes'])} changed, {totals} with an all-competitions total")
        if not changed:
            continue
        any_change = True
        ref["pack_version"] += 1
        pack["pack_version"] = ref["pack_version"]
        pack["generated_at"] = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
        if not args.dry_run:
            _write_json(path, pack)
    if any_change and not args.dry_run:
        _write_json(INDEX_PATH, index)
        _copy_to_assets(INDEX_PATH, ASSETS_DIR / "index.json")
    return 0


if __name__ == "__main__":
    sys.exit(main())

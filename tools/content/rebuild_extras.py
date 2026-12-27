#!/usr/bin/env python3
"""Copy refreshed fields from the drafts into the published extra packs (task 1827).

Usage:
    python3 tools/content/rebuild_extras.py [--dry-run]

For every athlete of every extra pack in index.json: `awards` (with content/overrides/<sport>.json applied),
`birth_place` and `all_competitions` are taken from the draft. A player who is also in the sport's featured pack
gets that pack's `teams` and `stats_revid`: its spells are corrected and refreshed daily, the extra packs' are
Wikidata's (task 2283). Every other soccer player gets the draft's numbers of the running spells, and its
`stats_revid`. A changed `stats_revid` alone is no change.
Nothing else changes, so the reviewed text and the pack's own `team` and `squad_number` stay. A pack with a change gets the next pack_version.
"""
from __future__ import annotations

import argparse
import copy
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


def featured_athletes(index: dict, sport: str) -> dict[str, dict]:
    """{qid: athlete} of the sport's published featured pack."""
    paths = [V1_DIR / ref["path"] for ref in index.get("packs", []) if ref["sport"] == sport]
    return {a["id"]: a for path in paths for a in _load_json(path)["athletes"]}


def running_spells(teams: list[dict], draft_teams: list[dict]) -> list[dict]:
    """A copy of `teams` with the draft's numbers on the running club and national spells."""
    def key(t: dict) -> tuple:
        return t.get("team_id"), t.get("kind"), t.get("start")

    drafted = {key(t): t.get("stats") for t in draft_teams
               if t.get("kind") in ("club", "national") and not t.get("end")}
    out = copy.deepcopy(teams)
    for team in out:
        if not team.get("end") and drafted.get(key(team)) is not None:
            team["stats"] = dict(drafted[key(team)])
    return out


def update_athlete(athlete: dict, draft: dict, entry: dict | None, teams: list[dict] | None = None,
                   featured_revid: int | None = None) -> bool:
    """Copy FIELDS and the running spells' numbers from the draft, or the featured pack's `teams` when given.

    True when something other than `stats_revid` changed.
    """
    source = dict(draft, awards=apply_award_overrides(draft.get("awards") or [], entry))
    changed = False
    revid = featured_revid
    if teams is None and athlete.get("sport") == "soccer":
        teams, revid = running_spells(athlete.get("teams", []), draft.get("teams", [])), draft.get("stats_revid")
    if teams is not None and athlete.get("teams") != teams:
        athlete["teams"] = copy.deepcopy(teams)
        changed = True
    if revid:
        athlete["stats_revid"] = revid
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
        featured = featured_athletes(index, sport)
        path = V1_DIR / ref["path"]
        pack = _load_json(path)
        changed = sum(
            update_athlete(a, drafts[sport][a["id"]], overrides.get(a["id"]), featured.get(a["id"], {}).get("teams"),
                           featured.get(a["id"], {}).get("stats_revid"))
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

#!/usr/bin/env python3
"""Copy refreshed fields from the drafts into the published extra packs (task 1827).

Usage:
    python3 tools/content/rebuild_extras.py [--dry-run]

For every athlete of every extra pack in index.json: `awards` (with content/overrides/<sport>.json applied),
`birth_place` and `all_competitions` are taken from the draft. A player who is also in the sport's featured pack
gets that pack's `teams` and `stats_revid`: its spells are corrected and refreshed daily, the extra packs' are
Wikidata's (task 2283). Every other soccer player gets the draft's numbers of the running spells, and its
`stats_revid`. A changed `stats_revid` alone is no change.
Then every listed pack gets the signatures of content/signatures/ (signatures.py).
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
import signatures  # noqa: E402
from build_pack import ASSETS_DIR, INDEX_PATH, V1_DIR, _copy_to_assets, _load_json, _write_json  # noqa: E402
from overrides import apply_award_overrides, load_overrides  # noqa: E402

ATHLETES = Path(__file__).resolve().parents[2] / "content" / "athletes"
WC_ATHLETES = ATHLETES / "soccer-wc2026"
FIELDS = ("awards", "birth_place", "all_competitions")


def load_wc_drafts() -> dict[str, dict]:
    """{qid: draft} for the World Cup 2026 pack."""
    if not WC_ATHLETES.is_dir():
        return {}
    return {path.stem: _load_json(path) for path in sorted(WC_ATHLETES.glob("Q*.json"))}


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


def sync_wc_national_spells(athlete: dict, teams: list[dict], wc_draft: dict,
                            undated: list[str] | None = None) -> list[dict]:
    """Sync senior `national` spells from `wc_draft` into `teams` by `team_id`."""
    out = copy.deepcopy(teams)
    for wc_spell in wc_draft.get("teams", []):
        if wc_spell.get("kind") != "national":
            continue
        tid = wc_spell.get("team_id")
        idx = next((i for i, t in enumerate(out) if t.get("kind") == "national" and t.get("team_id") == tid), None)
        if idx is None:
            start = wc_spell.get("start") or ""
            pos = next((i for i, t in enumerate(out) if (t.get("start") or "") > start), len(out))
            out.insert(pos, copy.deepcopy(wc_spell))
            continue
        cur = out[idx]
        if cur.get("stats") == wc_spell.get("stats"):
            continue
        cur_as_of = cur.get("as_of") or ""
        wc_as_of = wc_spell.get("as_of") or ""
        if not cur_as_of and not wc_as_of:
            if undated is not None:
                undated.append(f"{athlete.get('id')} {athlete.get('name', '')} ({tid})")
        elif wc_as_of > cur_as_of:
            out[idx] = copy.deepcopy(wc_spell)
    return out


def update_athlete(athlete: dict, draft: dict, entry: dict | None, teams: list[dict] | None = None,
                   featured_revid: int | None = None, wc_draft: dict | None = None,
                   undated: list[str] | None = None) -> bool:
    """Copy FIELDS and the running spells' numbers from the draft, or the featured pack's `teams` when given.

    True when something other than `stats_revid` changed.
    """
    source = dict(draft, awards=apply_award_overrides(draft.get("awards") or [], entry))
    changed = False
    revid = featured_revid
    if teams is None and athlete.get("sport") == "soccer":
        teams, revid = running_spells(athlete.get("teams", []), draft.get("teams", [])), draft.get("stats_revid")
        if wc_draft is not None:
            teams = sync_wc_national_spells(athlete, teams, wc_draft, undated)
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
    wc_drafts = load_wc_drafts()
    any_change = False
    for ref in index.get("extra_packs", []):
        sport = ref["sport"]
        if sport not in drafts:
            drafts[sport] = load_drafts(sport)
        overrides = load_overrides(sport)
        featured = featured_athletes(index, sport)
        path = V1_DIR / ref["path"]
        pack = _load_json(path)
        undated: list[str] = []
        use_wc = ref.get("pack_id") != "soccer-wc2026"
        changed = sum(
            update_athlete(a, drafts[sport][a["id"]], overrides.get(a["id"]), featured.get(a["id"], {}).get("teams"),
                           featured.get(a["id"], {}).get("stats_revid"),
                           wc_drafts.get(a["id"]) if use_wc else None, undated)
            for a in pack["athletes"] if a["id"] in drafts[sport]
        )
        totals = sum("all_competitions" in a for a in pack["athletes"])
        print(f"{ref['path']}: {changed} of {len(pack['athletes'])} changed, {totals} with an all-competitions total")
        for item in undated:
            print(f"  undated conflict: {item}")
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
    # The same player's signature goes into the other packs, sport packs included.
    for path in signatures.sync(V1_DIR, ASSETS_DIR, V1_DIR.parent / "signatures", dry_run=args.dry_run):
        print(f"{path}: signatures changed")
    return 0


if __name__ == "__main__":
    sys.exit(main())

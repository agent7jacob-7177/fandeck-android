#!/usr/bin/env python3
"""Build stats.json from the soccer packs of this repository (docs/STATS_JSON.md).

Usage:
    python3 tools/content/stats_json.py --check                  # build in memory and verify, write nothing
    python3 tools/content/stats_json.py --out FILE [--watch FILE]

--out writes the file, --watch the watcher's list {qid: Wikipedia title}. Nothing is published.
The packs are the only input: build_pack.py has already applied the overrides to them.
Exit code: 0 = fine, 1 = a problem (printed) or an unreadable input (traceback).
"""
from __future__ import annotations

import argparse
import gzip
import json
import sys
import urllib.parse
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from wikidata_map import date_key, is_senior_team  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
V1_DIR = ROOT / "content" / "v1"
VERSION = 1
# all_competitions keys carried as the packs have them; revid moves up to the record, source_url follows from the pack.
TOTAL_KEYS = ("goals", "appearances", "league_goals", "league_appearances", "country_goals", "country_appearances",
              "as_of")
STAT_KEYS = {"appearances": "a", "goals": "g"}
# The soccer card_stat_keys, goals first.
CARD_KEYS = ("goals", "appearances")


def _load(path: Path) -> dict:
    return json.loads(path.read_text(encoding="utf-8"))


def load_athletes(v1: Path = V1_DIR) -> dict[str, dict]:
    """{qid: athlete} of the soccer packs; the featured pack wins, then the lowest pack_id (DATA_FORMAT section 3)."""
    index = _load(v1 / "index.json")
    refs = list(index["packs"]) + sorted(index.get("extra_packs", []), key=lambda r: r["pack_id"])
    athletes: dict[str, dict] = {}
    for ref in refs:
        if ref["sport"] != "soccer":
            continue
        for athlete in _load(v1 / ref["path"])["athletes"]:
            athletes.setdefault(athlete["id"], athlete)
    return athletes


def _spell(team: dict) -> dict:
    unknown = set(team.get("stats") or {}) - set(STAT_KEYS)
    if unknown:
        raise ValueError(f"{team['team_id']}: stats {sorted(unknown)} have no place in stats.json")
    out: dict = {"i": team["team_id"]}
    if team["kind"] == "national":
        out["n"] = 1
    if team.get("start"):
        out["s"] = team["start"]
    if team.get("end"):
        out["e"] = team["end"]
    if team.get("loan"):
        out["l"] = 1
    out.update({short: team["stats"][key] for key, short in STAT_KEYS.items() if key in (team.get("stats") or {})})
    return out


def record(athlete: dict) -> dict:
    """One player's entry: club and senior national spells (not youth), and the all-competitions block."""
    out: dict = {}
    block = athlete.get("all_competitions")
    if block and block.get("revid"):
        out["revid"] = block["revid"]
    # stats_revid: the revision the running spells were last read from (optional, DATA_FORMAT athlete section).
    stats_revid = athlete.get("stats_revid")
    if stats_revid is not None:
        out["stats_revid"] = stats_revid
    spells = [_spell(t) for t in athlete.get("teams", []) if t["kind"] in ("club", "national")]
    if spells:
        out["teams"] = spells
    if block:
        out["all_competitions"] = {k: block[k] for k in TOTAL_KEYS if k in block}
    return out


def build(athletes: dict[str, dict]) -> dict:
    names = {t["team_id"]: t["team_name"] for a in athletes.values() for t in a.get("teams", [])
             if t["kind"] in ("club", "national")}
    return {"v": VERSION, "teams": dict(sorted(names.items())),
            "players": {qid: record(athletes[qid]) for qid in sorted(athletes)}}


def _compact(value: object) -> str:
    return json.dumps(value, ensure_ascii=False, separators=(",", ":"))


def dumps(doc: dict) -> str:
    """The file's bytes: one player per line, so the watcher can replace a line without parsing the file.

    No timestamp: unchanged numbers give unchanged bytes and therefore the same ETag.
    """
    players = ",\n".join(f"{_compact(qid)}:{_compact(entry)}" for qid, entry in doc["players"].items())
    return f'{{"v":{doc["v"]},"teams":{_compact(doc["teams"])},"players":{{\n{players}\n}}}}\n'


def watch_list(athletes: dict[str, dict]) -> dict[str, str]:
    """{qid: English Wikipedia title} of the players the watcher has to sweep."""
    out = {}
    for qid in sorted(athletes):
        url = (athletes[qid].get("links") or {}).get("wikipedia")
        if url:
            out[qid] = urllib.parse.unquote(url.rsplit("/wiki/", 1)[1]).replace("_", " ")
    return out


def merge(athlete: dict, entry: dict | None, names: dict[str, str]) -> dict:
    """The athlete the phone shows and compares: the pack's, or with the file's numbers when those are newer.

    The file wins only when its revid is higher than the pack's. The pack's revid is the higher one of
    `all_competitions.revid` and `stats_revid` (0 without either). Equal or lower: the pack, which may hold
    a reviewed correction. Numbers, spells and their date always come from one side.
    """
    pack_revid = max((athlete.get("all_competitions") or {}).get("revid") or 0, athlete.get("stats_revid") or 0)
    if not entry or entry.get("revid", 0) <= pack_revid:
        return athlete
    spells = [t for t in athlete.get("teams", []) if t["kind"] not in ("club", "national")]
    for s in entry.get("teams", []):
        team = {"team_id": s["i"], "team_name": names[s["i"]], "kind": "national" if s.get("n") else "club",
                "loan": bool(s.get("l")), "stats": {k: s[short] for k, short in STAT_KEYS.items() if short in s}}
        team.update({k: s[short] for k, short in (("start", "s"), ("end", "e")) if short in s})
        spells.append(team)
    spells.sort(key=lambda t: date_key(t.get("start")))
    out = dict(athlete, teams=spells)
    if "all_competitions" in entry:
        out["all_competitions"] = dict(entry["all_competitions"], revid=entry["revid"])
    else:
        out.pop("all_competitions", None)
    return out


def card_totals(athlete: dict) -> dict[str, tuple]:
    """{key: (total, league, cups, country)} as the app's careerTotals() works them out (CareerTotal.kt)."""
    block = athlete.get("all_competitions") or {}
    out = {}
    for key in CARD_KEYS:
        total, league, country = (block.get(k) for k in (key, f"league_{key}", f"country_{key}"))
        if total is not None and league is not None and country is not None and total >= league + country:
            out[key] = (total, league, total - league - country, country)
    if len(out) == len(CARD_KEYS):
        return out
    out = {}
    for key in CARD_KEYS:
        sides = [[t for t in athlete.get("teams", []) if t["kind"] == "club" and is_senior_team(t["team_name"])],
                 [t for t in athlete.get("teams", []) if t["kind"] == "national"]]
        sums = [sum(t["stats"].get(key, 0) for t in side) if any(key in t["stats"] for t in side) else None
                for side in sides]
        if sums != [None, None]:
            out[key] = (sum(s or 0 for s in sums), sums[0], None, sums[1])
    return out


def problems(text: str, athletes: dict[str, dict]) -> list[str]:
    """Why `text` is not a valid stats.json of these packs: players, team names, and the card's numbers."""
    doc = json.loads(text)
    if doc.get("v") != VERSION:
        return [f"v is {doc.get('v')!r}, expected {VERSION}"]
    out = []
    for qid in sorted(set(athletes) ^ set(doc["players"])):
        out.append(f"{qid}: {'missing from the file' if qid in athletes else 'in no soccer pack'}")
    for qid in sorted(set(athletes) & set(doc["players"])):
        entry = doc["players"][qid]
        unnamed = [s["i"] for s in entry.get("teams", []) if s["i"] not in doc["teams"]]
        if unnamed:
            out.append(f"{qid}: no name for {unnamed}")
            continue
        # A newer revid makes merge() take the file's side, so this compares the file's numbers with the pack's.
        newer = dict(entry, revid=sys.maxsize)
        if card_totals(merge(athletes[qid], newer, doc["teams"])) != card_totals(athletes[qid]):
            out.append(f"{qid}: the card would show other totals from the file than from the pack")
    return out


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Build stats.json from the soccer packs")
    action = parser.add_mutually_exclusive_group(required=True)
    action.add_argument("--check", action="store_true", help="verify, write nothing")
    action.add_argument("--out", type=Path, help="write stats.json here")
    parser.add_argument("--watch", type=Path, help="with --out: write the watcher's title list here")
    args = parser.parse_args(argv)
    if args.watch and not args.out:
        parser.error("--watch needs --out")

    athletes = load_athletes()
    text = dumps(build(athletes))
    found = problems(text, athletes)
    for line in found:
        print(line, file=sys.stderr)
    raw = text.encode()
    print(f"{len(athletes)} players, {len(raw)} bytes, {len(gzip.compress(raw, mtime=0))} gzipped, "
          f"{-(-len(watch_list(athletes)) // 50)} revision requests per sweep, {len(found)} problems")
    if found:
        return 1
    if args.out:
        args.out.write_bytes(raw)
    if args.watch:
        args.watch.write_text(_compact(watch_list(athletes)) + "\n", encoding="utf-8")
    return 0


if __name__ == "__main__":
    sys.exit(main())

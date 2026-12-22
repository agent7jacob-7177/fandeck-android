"""Curated per-athlete team-spell overrides (DATA_FORMAT section 5a).

content/overrides/<sport>.json holds fixes that must survive a rebuild of the pack: stats Wikidata
lacks, spells it lacks or duplicates. `build_pack.py` applies them after normalising, to a copy of
the draft, so content/athletes/ keeps the raw Wikidata data and pack.json is always
"drafts + normalise + overrides".

Each op has a `match` ({team_id, kind, start[, end]}) that must select exactly one spell, a
`source` ("infobox", "wikidata" or "both") and an `as_of` date (the infobox's own "as of" date, or
null when it gives none). Ops: update (stats and/or fields), add (a whole spell), remove.

An entry's `awards` list fixes the award list: {"op": "add" or "remove", "name", "years": [...],
"source_url", "note"}. The year is the one the award was given in, for a season award the year it ended.
"""
from __future__ import annotations

import copy
import json
import re
from pathlib import Path

from wikidata_map import date_key

OVERRIDES_DIR = Path(__file__).resolve().parents[2] / "content" / "overrides"
OPS = {"update", "add", "remove"}
SOURCES = {"infobox", "wikidata", "both"}
STAT_KEYS = {"appearances", "goals"}
DATE_RE = re.compile(r"^\d{4}(-\d{2}(-\d{2})?)?$")
FIELDS = {"start", "end", "loan"}


class OverrideError(ValueError):
    pass


def apply_award_overrides(awards: list[dict], entry: dict | None) -> list[dict]:
    """A copy of `awards` with the entry's award ops applied.

    Adding a year that is already there changes nothing; an undated award of that name gives way to the
    dated ones. A removal that matches nothing changes nothing either: Wikidata may have been corrected.
    """
    out = [dict(a) for a in awards]
    for op in (entry or {}).get("awards", []):
        name, years = op["name"], op["years"]
        if op["op"] == "remove":
            out = [a for a in out if not (a["name"] == name and a.get("year") in years)]
            continue
        out = [a for a in out if a["name"] != name or a.get("year")]
        have = {a["year"][:4] for a in out if a["name"] == name}
        out += [{"name": name, "year": y} for y in years if y[:4] not in have]
    return out


def _award_problems(entry: dict, at: str) -> list[str]:
    problems = []
    for n, op in enumerate(entry.get("awards", [])):
        w = f"{at} award op {n}"
        if op.get("op") not in {"add", "remove"} or not op.get("name") or not op.get("note"):
            problems.append(f"{w}: needs op add or remove, a name and a note")
        years = op.get("years")
        if not isinstance(years, list) or not years or not all(DATE_RE.match(str(y)) for y in years):
            problems.append(f"{w}: years must be a non-empty list of dates")
        if not str(op.get("source_url", "")).startswith("https://"):
            problems.append(f"{w}: source_url must be an https URL")
    return problems


def load_overrides(sport: str, directory: Path | None = None) -> dict:
    """The {qid: entry} map for a sport, {} when the sport has no override file."""
    path = (directory or OVERRIDES_DIR) / f"{sport}.json"
    if not path.exists():
        return {}
    return json.loads(path.read_text(encoding="utf-8")).get("athletes", {})


def _select(teams: list[dict], match: dict, where: str) -> int:
    hits = [i for i, t in enumerate(teams)
            if all(t.get(k) == v for k, v in match.items() if k != "end") and ("end" not in match or t.get("end") == match["end"])]
    if len(hits) != 1:
        raise OverrideError(f"{where}: match {match} selects {len(hits)} spells, expected exactly 1")
    return hits[0]


def apply_overrides(athlete: dict, entry: dict | None) -> dict:
    """A copy of `athlete` with the entry's team ops applied (the input is left alone)."""
    if not entry:
        return athlete
    out = copy.deepcopy(athlete)
    if entry.get("awards"):
        out["awards"] = apply_award_overrides(out.get("awards") or [], entry)
    teams = out["teams"]
    for n, op in enumerate(entry.get("teams", [])):
        where = f"{athlete.get('id')} op {n} ({op.get('op')})"
        kind = op.get("op")
        if kind == "add":
            spell = copy.deepcopy(op["team"])
            pos = next((i for i, t in enumerate(teams) if date_key(t.get("start")) > date_key(spell.get("start"))), len(teams))
            teams.insert(pos, spell)
            continue
        i = _select(teams, op["match"], where)
        if kind == "remove":
            del teams[i]
        elif kind == "update":
            if "stats" in op:
                teams[i]["stats"] = dict(op["stats"])
            teams[i].update(op.get("fields", {}))
        else:
            raise OverrideError(f"{where}: unknown op")
    return out


def validate_overrides(sport: str, drafts: dict[str, dict], directory: Path | None = None) -> list[str]:
    """Problems with content/overrides/<sport>.json; `drafts` is {qid: draft athlete}."""
    path = (directory or OVERRIDES_DIR) / f"{sport}.json"
    if not path.exists():
        return []
    problems: list[str] = []
    try:
        doc = json.loads(path.read_text(encoding="utf-8"))
    except json.JSONDecodeError as exc:
        return [f"{path.name}: invalid JSON - {exc}"]
    if doc.get("schema_version") != 1:
        problems.append(f"{path.name}: schema_version must be 1")
    for qid, entry in (doc.get("athletes") or {}).items():
        at = f"{path.name} {qid}"
        if qid not in drafts:
            problems.append(f"{at}: no draft athlete with this id")
            continue
        problems += _award_problems(entry, at)
        if not entry.get("teams") and entry.get("awards"):
            continue  # each award op names its own source
        problems += _award_problems(entry, at)
        if not entry.get("teams") and entry.get("awards"):
            continue  # each award op names its own source
        if not str(entry.get("source_url", "")).startswith("https://"):
            problems.append(f"{at}: source_url must be an https URL")
        if not isinstance(entry.get("revid"), int):
            problems.append(f"{at}: revid must be an integer")
        for key in ("revision_date", "retrieved"):
            if not DATE_RE.match(str(entry.get(key, ""))):
                problems.append(f"{at}: {key} must be a date")
        spells = copy.deepcopy(drafts[qid].get("teams", []))
        for n, op in enumerate(entry.get("teams", [])):
            w = f"{at} op {n}"
            if op.get("op") not in OPS:
                problems.append(f"{w}: op must be one of {sorted(OPS)}")
                continue
            if op.get("source") not in SOURCES:
                problems.append(f"{w}: source must be one of {sorted(SOURCES)}")
            if op.get("as_of") is not None and not DATE_RE.match(str(op["as_of"])):
                problems.append(f"{w}: as_of must be a date or null")
            if not op.get("note"):
                problems.append(f"{w}: note is required")
            stats = op["team"].get("stats") if op["op"] == "add" and isinstance(op.get("team"), dict) else op.get("stats")
            if stats is not None:
                if not isinstance(stats, dict) or not stats or set(stats) - STAT_KEYS or not all(
                        isinstance(v, int) and not isinstance(v, bool) and v >= 0 for v in stats.values()):
                    problems.append(f"{w}: stats must be a non-empty object of non-negative integers, keys {sorted(STAT_KEYS)}")
            if set(op.get("fields", {})) - FIELDS:
                problems.append(f"{w}: fields may only set {sorted(FIELDS)}")
            if op["op"] == "add":
                team = op.get("team")
                if not isinstance(team, dict) or team.get("kind") not in {"club", "national"}:
                    problems.append(f"{w}: add needs a team spell of kind club or national")
                else:
                    spells.append(team)
            else:
                try:
                    i = _select(spells, op.get("match") or {}, w)
                    if op["op"] == "remove":
                        del spells[i]
                except OverrideError as exc:
                    problems.append(str(exc))
    return problems

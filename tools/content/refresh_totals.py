#!/usr/bin/env python3
"""Refresh the goal totals that move with every match, for the players with an `all_competitions` total.

Usage:
    python3 tools/content/refresh_totals.py [--dry-run] [--max-goals N] [--max-apps N]

For each of those players in the featured soccer pack, reads the current English Wikipedia article and
updates, only when a number changed:
- `all_competitions` in content/athletes/soccer/<qid>.json (career statistics table, all_competitions.py);
- the running club and national spell in content/overrides/soccer.json (infobox, career_stats.py).

A value that goes down, jumps by more than the limits or can't be read is held: the old one stays and a
HELD line says why. Prints one line per change. Rebuild with build_pack.py when anything changed.
Exit code: 0 = no change, 10 = files changed, 1 = error. HELD lines can come with 0 or 10.
"""
from __future__ import annotations

import argparse
import datetime
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(Path(__file__).resolve().parent))
import all_competitions as ac  # noqa: E402
import career_stats as cs  # noqa: E402
from overrides import apply_overrides  # noqa: E402

ATHLETES = ROOT / "content" / "athletes" / "soccer"
OVERRIDES = ROOT / "content" / "overrides" / "soccer.json"
MAX_GOALS = 8
MAX_APPS = 10


def hold_reason(old: dict, new: dict, max_goals: int, max_apps: int) -> str | None:
    """Why `new` {goals, appearances} must not replace `old`, or None when it is a plausible update."""
    for key, limit in (("goals", max_goals), ("appearances", max_apps)):
        if old.get(key) is None:
            continue
        if new.get(key) is None:
            return f"{key} can't be read (was {old[key]})"
        step = new[key] - old[key]
        if step < 0 or step > limit:
            return f"{key} {old[key]} -> {new[key]}"
    if new.get("goals", 0) - old.get("goals", 0) > 0 and new.get("appearances") == old.get("appearances") is not None:
        return f"goals {old['goals']} -> {new['goals']} without a new match"
    return None


def running_row(rows: list[dict]) -> dict | None:
    """The infobox row of the running spell ("2023–"), None unless there is exactly one."""
    open_rows = [r for r in rows if r["years"].rstrip().endswith(("–", "-"))]
    return open_rows[0] if len(open_rows) == 1 else None


def refresh_spells(athlete: dict, entry: dict, wiki: dict, limits: tuple[int, int]) -> tuple[list[str], list[str]]:
    """Update the override ops of the running club and national spell in `entry`. Returns (changes, held)."""
    changes: list[str] = []
    held: list[str] = []
    box = cs.parse_infobox(wiki["wikitext"])
    teams = apply_overrides(athlete, entry)["teams"]
    for kind, rows, update_key in (("club", box["clubs"], "club_update"), ("national", box["national"], "national_update")):
        row = running_row(rows)
        spells = [t for t in teams if t["kind"] == kind and not t.get("end")]
        if row is None or len(spells) != 1:
            continue
        spell = spells[0]
        op = next((o for o in entry["teams"] if o["op"] == "update"
                   and all(o["match"].get(k) == spell.get(k) for k in ("team_id", "kind", "start"))), None)
        # The start year ties the infobox row to the spell: after a transfer they differ until the draft is redone.
        if op is None or not row["years"].startswith((spell.get("start") or "?")[:4]):
            continue
        new = {"appearances": row["apps"], "goals": row["goals"]}
        old = spell["stats"]
        if new == old:
            continue
        label = f"{athlete['name']} {spell['team_name']}"
        reason = hold_reason(old, new, *limits)
        if reason:
            held.append(f"{label}: {reason}")
            continue
        op["stats"] = new
        op["as_of"] = ac._parse_date_text(box.get(update_key) or "") or wiki["timestamp"][:10]
        op["note"] = f"infobox row {row['years']} {row['team']} {row['apps']}/{row['goals']}; running spell, refresh_totals.py"
        changes.append(f"{label}: {old.get('goals')} -> {new['goals']} goals, {old.get('appearances')} -> {new['appearances']} apps")
    if changes:
        entry.update(revid=wiki["revid"], revision_date=wiki["timestamp"][:10], retrieved=datetime.date.today().isoformat())
    return changes, held


def refresh_total(athlete: dict, wiki: dict, limits: tuple[int, int]) -> tuple[list[str], list[str]]:
    """Update athlete["all_competitions"] in place. Returns (changes, held)."""
    old = athlete["all_competitions"]
    name = athlete["name"]
    new = ac.parse_career_stats(wiki["wikitext"], athlete["links"]["wikipedia"], wiki["revid"],
                                fetch_date=datetime.date.today().isoformat())
    if new is None:
        return [], [f"{name}: no readable career total"]
    if (new["goals"], new.get("appearances")) == (old["goals"], old.get("appearances")):
        return [], []
    reason = hold_reason(old, new, *limits)
    if reason:
        return [], [f"{name}: all competitions {reason}"]
    athlete["all_competitions"] = {k: new[k] for k in ("goals", "appearances", "as_of", "source_url", "revid") if k in new}
    return [f"{name}: all competitions {old['goals']} -> {new['goals']} goals, "
            f"{old.get('appearances')} -> {new.get('appearances')} apps (as of {new['as_of']})"], []


def fetch(url: str) -> dict:
    """The article's current revision, past the career_stats cache."""
    title = cs.title_from_url(url)
    ac.cache_path_for(title).unlink(missing_ok=True)
    return cs.fetch_wikitext(title)


def write_json(path: Path, data: dict) -> None:
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Refresh all-competitions totals and running spells")
    parser.add_argument("--dry-run", action="store_true")
    parser.add_argument("--max-goals", type=int, default=MAX_GOALS)
    parser.add_argument("--max-apps", type=int, default=MAX_APPS)
    args = parser.parse_args(argv)
    limits = (args.max_goals, args.max_apps)

    overrides = json.loads(OVERRIDES.read_text(encoding="utf-8"))
    changes: list[str] = []
    held: list[str] = []
    for path in sorted(ATHLETES.glob("Q*.json")):
        athlete = json.loads(path.read_text(encoding="utf-8"))
        if "all_competitions" not in athlete:
            continue
        wiki = fetch(athlete["links"]["wikipedia"])
        total_changes, total_held = refresh_total(athlete, wiki, limits)
        if total_changes and not args.dry_run:
            write_json(path, athlete)
        entry = overrides["athletes"].get(athlete["id"])
        spell_changes, spell_held = refresh_spells(athlete, entry, wiki, limits) if entry else ([], [])
        changes += total_changes + spell_changes
        held += total_held + spell_held
    if changes and not args.dry_run:
        write_json(OVERRIDES, overrides)
    for line in changes:
        print(line)
    for line in held:
        print("HELD " + line)
    return 10 if changes else 0


if __name__ == "__main__":
    sys.exit(main())

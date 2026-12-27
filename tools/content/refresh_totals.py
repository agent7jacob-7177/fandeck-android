#!/usr/bin/env python3
"""Refresh the all-competitions totals from English Wikipedia (tasks 1824, 1831).

Usage:
    python3 tools/content/refresh_totals.py [--all] [--first-reading] [--dry-run] [--max-goals N] [--max-apps N] [--pages DIR]

Without --all: the featured soccer players. With --all: every drafted soccer player of every pack.
Reads each player's current article and updates:
- `all_competitions` in content/athletes/<dir>/<qid>.json (career table, all_competitions.py). A player
  without the block gets one when the table has the league and country split and no missing seasons;
- the running club and national spell (infobox): for featured players in content/overrides/soccer.json,
  with --all also for every other drafted player, in the athlete file.

When at least one running spell was matched and none was held, the revision is noted (`stats_revid` in the
athlete file, `revid` in the override entry), also when no number changed. That alone is no change.
--first-reading: for the spells of a player outside the featured pack that were never read from Wikipedia (no
`stats_revid`), a rise above the limits, or goals without a new match, is accepted and printed. A number that
goes down or can't be read stays held. It does not apply to `all_competitions`.
A spell outside the override file is also held when its goals would lift the card's above `all_competitions`.

A spell is held when the infobox row names another team.

A value that goes down, jumps by more than the limits or can't be read any more is held: the old one stays.
Prints one line per change; HELD lines name the featured players, other players are only counted.
With --first-reading every held spell is named.
--pages reads DIR/<qid>.json (fetch_many entries) instead of the network.
Rebuild with build_pack.py (and rebuild_extras.py after --all) when anything changed.
Exit code: 0 = no change, 10 = files changed, 1 = error. HELD lines can come with 0 or 10.
"""
from __future__ import annotations

import argparse
import datetime
import json
import re
import sys
import unicodedata
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(Path(__file__).resolve().parent))
import all_competitions as ac  # noqa: E402
import career_stats as cs  # noqa: E402
from overrides import apply_overrides  # noqa: E402

ATHLETES = ROOT / "content" / "athletes" / "soccer"
OVERRIDES = ROOT / "content" / "overrides" / "soccer.json"
PACK = OVERRIDES.parent.parent / "v1" / "soccer" / "pack.json"
MAX_GOALS = 8
MAX_APPS = 10
# Words that do not tell one team from another, and names Wikidata and Wikipedia write differently.
TEAM_WORDS = frozenset(
    "ac afc as bc bk ca cd cf cfc club clube de del do fc ff fk fsv if la ld national football futbol calcio soccer rc sc "
    "sco sd sk ssc sv team the tsg ud vfb vfl men mens women womens association".split())
TEAM_ALIASES = {"canadian": "canada", "czechia": "czech republic", "crvena zvezda": "red star belgrade",
                "buxoro": "bukhara", "viciebsk": "vitebsk", "al-nasser": "al-nasr"}
LETTERS = str.maketrans({"ø": "o", "Ø": "O", "ı": "i", "ł": "l", "Ł": "L", "đ": "d", "ß": "ss", "æ": "ae", "’": "'"})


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
    if (old.get("goals") is not None and new.get("goals", 0) > old["goals"]
            and new.get("appearances") == old.get("appearances") is not None):
        return f"goals {old['goals']} -> {new['goals']} without a new match"
    return None


def _team_words(name: str) -> set[str]:
    """The words that identify a team: "Crystal Palace F.C." -> {crystal, palace}."""
    text = unicodedata.normalize("NFKD", name.translate(LETTERS)).encode("ascii", "ignore").decode().lower()
    text = re.sub(r"\b(?:[a-z]\.){2,}", lambda m: m[0].replace(".", ""), text).replace("'s", "")
    for alias, usual in TEAM_ALIASES.items():
        text = re.sub(rf"\b{alias}\b", usual, text)
    return {w[:-1] if len(w) > 4 and w.endswith("s") else w for w in re.findall(r"[a-z0-9]+", text) if w not in TEAM_WORDS}


def same_team(spell: dict, row: dict) -> bool:
    """The infobox row's team is the spell's. A move within one year gives both the same start year.

    A club may be named shorter on one side (Betis, Real Betis Balompié); a national team may not, else
    "Spain U21" is Spain. An unknown spelling is no match: the spell is held until someone looks.
    """
    team = _team_words(spell["team_name"])
    names = [n for n in (_team_words(row["team"]), _team_words(row.get("link") or "")) if n]
    if spell["kind"] == "national":
        return team in names
    return bool(team) and any(team <= n or n <= team for n in names)


def running_row(rows: list[dict]) -> dict | None:
    """The infobox row of the running spell ("2023–"), None unless there is exactly one."""
    open_rows = [r for r in rows if r["years"].rstrip().endswith(("–", "-"))]
    return open_rows[0] if len(open_rows) == 1 else None


def league_from_table(row: dict, wikitext: str) -> dict | None:
    """The career table's row of the club, when the infobox row holds its all-competitions numbers by mistake.

    An editor can put every match into the infobox, which counts league matches only (Lautaro Martínez,
    December 2026: 386/185 where the league is 277/139). None when that is not what happened.
    """
    table = ac.club_spell(wikitext, row["link"]) if row.get("link") else None
    if table is None or row["apps"] is None or row["goals"] is None or table["all_apps"] == table["apps"]:
        return None
    near_all = abs(row["apps"] - table["all_apps"]) <= MAX_APPS and abs(row["goals"] - table["all_goals"]) <= 3
    nearer = abs(row["apps"] - table["all_apps"]) < abs(row["apps"] - table["apps"])
    return table if near_all and nearer else None


def lowered(old: dict, new: dict) -> bool:
    """A number of `old` that went down or can't be read in `new`."""
    return any(old.get(k) is not None and (new.get(k) is None or new[k] < old[k]) for k in ("goals", "appearances"))


def _numbers(apps: int | None, goals: int | None) -> dict:
    """Spell stats as stored: a number the article does not give has no key."""
    return {k: v for k, v in (("appearances", apps), ("goals", goals)) if v is not None}


def refresh_spells(athlete: dict, entry: dict | None, wiki: dict, limits: tuple[int, int],
                   first_reading: bool = False) -> tuple[list[str], list[str]]:
    """Update the running club and national spell. Returns (changes, held).

    With an override `entry` (featured players) its ops are updated, else the spells of `athlete` itself.
    The revision is noted (`entry["revid"]` or `athlete["stats_revid"]`) when a spell was matched and none held.
    `first_reading` only applies without an entry, to an athlete without `stats_revid`.
    """
    changes: list[str] = []
    held: list[str] = []
    matched = False
    first = first_reading and entry is None and not athlete.get("stats_revid")
    box = cs.parse_infobox(wiki["wikitext"])
    teams = apply_overrides(athlete, entry)["teams"] if entry is not None else athlete.get("teams", [])
    for kind, rows, update_key in (("club", box["clubs"], "club_update"), ("national", box["national"], "national_update")):
        row = running_row(rows)
        spells = [t for t in teams if t["kind"] == kind and not t.get("end")]
        if row is None or len(spells) != 1:
            continue
        spell = spells[0]
        op = None
        if entry is not None:
            op = next((o for o in entry.get("teams", []) if o["op"] == "update"
                       and all(o["match"].get(k) == spell.get(k) for k in ("team_id", "kind", "start"))), None)
            if op is None:
                continue
        # The start year ties the infobox row to the spell: after a transfer they differ until the draft is redone.
        if not row["years"].startswith((spell.get("start") or "?")[:4]):
            continue
        if not same_team(spell, row):
            held.append(f"{athlete['name']} {spell['team_name']}: the infobox row is {row['team']}")
            continue
        matched = True
        new = _numbers(row["apps"], row["goals"])
        old = spell.get("stats") or {}
        if new == old:
            continue
        label = f"{athlete['name']} {spell['team_name']}"
        reason = hold_reason(old, new, *limits)
        as_of = ac._parse_date_text(box.get(update_key) or "")
        note = f"infobox row {row['years']} {row['team']} {row['apps']}/{row['goals']}; running spell, refresh_totals.py"
        table = league_from_table(row, wiki["wikitext"]) if reason and kind == "club" else None
        if table:
            new = _numbers(table["apps"], table["goals"])
            if new == old:
                continue
            reason = hold_reason(old, new, *limits)
            as_of = table["as_of"]
            note = (f"career table, league {table['apps']}/{table['goals']}: the infobox row {row['apps']}/{row['goals']} "
                    "counts all competitions; running spell, refresh_totals.py")
        accepted = ""
        if reason:
            if not first or lowered(old, new):
                held.append(f"{label}: {reason}")
                continue
            accepted = " (accepted on first reading)"
        if op is None:
            total = (athlete.get("all_competitions") or {}).get("goals")
            card = _card_goals(athlete) - (old.get("goals") or 0) + (new.get("goals") or 0)
            # validate.py refuses such an athlete, and with it everything else of the run.
            if total is not None and new.get("goals", 0) > old.get("goals", 0) and card > total:
                held.append(f"{label}: card goals would be {card}, all competitions {total}")
                continue
            spell["stats"] = new
        else:
            op["stats"] = new
            op["as_of"] = as_of or wiki["timestamp"][:10]
            op["note"] = note
        changes.append(f"{label}: {old.get('goals', '?')} -> {new.get('goals', '?')} goals, "
                       f"{old.get('appearances', '?')} -> {new.get('appearances', '?')} apps{accepted}")
    if matched and not held:
        if entry is None:
            athlete["stats_revid"] = wiki["revid"]
        elif entry.get("revid") != wiki["revid"]:
            entry.update(revid=wiki["revid"], revision_date=wiki["timestamp"][:10],
                         retrieved=datetime.date.today().isoformat())
    return changes, held


def _card_goals(athlete: dict) -> int:
    """League and country goals of the senior teams in the draft."""
    return sum((t.get("stats") or {}).get("goals") or 0 for t in athlete.get("teams", [])
               if t.get("kind") in ac.CARD_STAT_KINDS and ac.is_senior_team(t.get("team_name", "")))


def refresh_total(athlete: dict, wiki: dict, limits: tuple[int, int], known_league: int = 0) -> tuple[list[str], list[str]]:
    """Update or add athlete["all_competitions"] in place. Returns (changes, held).

    `known_league`: league matches on the reviewed card, 0 when there is none.
    """
    old = athlete.get("all_competitions")
    name = athlete["name"]
    parsed = ac.parse_career_stats(wiki["wikitext"], athlete["links"]["wikipedia"], wiki["revid"],
                                   fetch_date=datetime.date.today().isoformat())
    problem = "no readable career total" if parsed is None else ac.missing_seasons(parsed, wiki["wikitext"], known_league)
    if not problem and (not parsed["appearances"] or parsed["goals"] < _card_goals(athlete)):
        problem = f"total {parsed['goals']}/{parsed['appearances']} is below the card's own goals or games"
    if problem:
        return [], [f"{name}: {problem}"] if old else []
    new = ac.block(parsed)
    if old and all(new.get(k) == old.get(k) for k in ac.NUMBER_KEYS):
        return [], []
    reason = hold_reason(old, new, *limits) if old else None
    if reason:
        return [], [f"{name}: all competitions {reason}"]
    athlete["all_competitions"] = new
    before = f"{old['goals']} goals, {old.get('appearances')} apps" if old else "none"
    return [f"{name}: all competitions {before} -> {new['goals']} goals, {new['appearances']} apps (as of {new['as_of']})"], []


def reviewed_league_appearances() -> dict[str, int]:
    """{qid: league matches} of the published featured cards. The drafts lack the reviewed team corrections."""
    pack = json.loads(PACK.read_text(encoding="utf-8"))
    return {a["id"]: ac.card_league_appearances(a) for a in pack["athletes"]}


def load_athletes(everyone: bool) -> list[tuple[Path, dict]]:
    """(file, athlete) of the featured players, or of every drafted soccer player."""
    dirs = sorted(ATHLETES.parent.glob("soccer*")) if everyone else [ATHLETES]
    found = [(p, json.loads(p.read_text(encoding="utf-8"))) for d in dirs for p in sorted(d.glob("Q*.json"))]
    return [(p, a) for p, a in found if (a.get("links") or {}).get("wikipedia")]


def load_pages(athletes: list[tuple[Path, dict]], pages: Path | None) -> dict[str, dict]:
    """{qid: article} from `pages`, or the current revisions from Wikipedia."""
    if pages:
        ids = {a["id"] for _, a in athletes}
        return {i: json.loads((pages / f"{i}.json").read_text(encoding="utf-8")) for i in ids if (pages / f"{i}.json").exists()}
    titles = {a["id"]: cs.title_from_url(a["links"]["wikipedia"]) for _, a in athletes}
    got = cs.fetch_many(sorted(set(titles.values())))
    return {i: got[t] for i, t in titles.items() if t in got}


def write_json(path: Path, data: dict) -> None:
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Refresh all-competitions totals and running spells")
    parser.add_argument("--all", action="store_true", help="every drafted player, not only the featured ones")
    parser.add_argument("--first-reading", action="store_true",
                        help="accept a larger rise of spells never read from Wikipedia, and name every held spell")
    parser.add_argument("--dry-run", action="store_true")
    parser.add_argument("--max-goals", type=int, default=MAX_GOALS)
    parser.add_argument("--max-apps", type=int, default=MAX_APPS)
    parser.add_argument("--pages", type=Path, help="folder with saved articles instead of the network")
    args = parser.parse_args(argv)
    limits = (args.max_goals, args.max_apps)

    overrides = json.loads(OVERRIDES.read_text(encoding="utf-8"))
    athletes = load_athletes(args.all)
    articles = load_pages(athletes, args.pages)
    reviewed = reviewed_league_appearances()
    # By id, not by folder: extra folders hold drafts of featured players too, and their spells come from the override.
    featured_ids = {p.stem for p in ATHLETES.glob("Q*.json")}
    changes: list[str] = []
    held: list[str] = []
    quiet = 0
    overrides_before = json.dumps(overrides, sort_keys=True)
    for path, athlete in athletes:
        wiki = articles.get(athlete["id"])
        if wiki is None:
            continue
        featured = path.parent == ATHLETES
        before = json.dumps(athlete, sort_keys=True)
        new, waiting = refresh_total(athlete, wiki, limits, reviewed.get(athlete["id"], 0) if featured else 0)
        entry = overrides["athletes"].get(athlete["id"]) if featured else None
        spells: list[str] = []
        spells_held: list[str] = []
        if entry or (args.all and athlete["id"] not in featured_ids):
            spells, spells_held = refresh_spells(athlete, entry, wiki, limits, args.first_reading)
        if json.dumps(athlete, sort_keys=True) != before and not args.dry_run:
            write_json(path, athlete)
        changes += new + spells
        if featured:
            held += waiting + spells_held
        elif args.first_reading:
            held += spells_held
            quiet += len(waiting)
        else:
            quiet += len(waiting) + len(spells_held)
    if json.dumps(overrides, sort_keys=True) != overrides_before and not args.dry_run:
        write_json(OVERRIDES, overrides)
    # A player drafted in two folders is read twice.
    changes, held = list(dict.fromkeys(changes)), list(dict.fromkeys(held))
    for line in changes:
        print(line)
    for line in held:
        print("HELD " + line)
    print(f"{len(articles)} articles, {len(changes)} changes, {len(held)} held, {quiet} more held outside the featured pack",
          file=sys.stderr)
    return 10 if changes else 0


if __name__ == "__main__":
    sys.exit(main())

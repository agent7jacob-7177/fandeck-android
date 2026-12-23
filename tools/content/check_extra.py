#!/usr/bin/env python3
"""Machine fact check for an extra pack's drafts (DATA_FORMAT section 4a), e.g. World Cup 2026.

Runs after draft_facts.py, whose items already passed two gates: the quote appears verbatim in the
article, and the local model confirmed the quote alone supports the claim. This step adds
deterministic rules, no model:

Items it drops (kept in review.evidence with `rejected: true` and a `reason`):
  - a number in the text that its quote does not contain;
  - opinions and praise ("one of the best", "widely regarded");
  - present-tense claims about the current club or role ("plays for", "currently"), which go stale;
  - an event dated after --today;
  - an event that only repeats a team spell (signed/joined/loaned, same year as a spell's start);
  - an event whose quote is also a kept fact's quote (the fact stays);
  - a short fact that only repeats the birth date (the card shows it already);
  - a second item with the same text.

Then it compares the draft with the list row and flags what a reviewer should look at:
  review flags (the spot check reads every card carrying one)
    record_claim          a kept item claims a first/only ... to, record, youngest, most, all-time,
                          "in the club's history": records change and are easy to overstate
    birth_date_odd        no birth date, or age at --tournament-start outside 15-45
    no_facts              nothing survived drafting and checking
  info flags (counted, not each read; they describe Wikidata, not drafted text)
    no_photo, no_intro, no_article, no_wikipedia_source, no_teams, no_club_stats,
    fewer_than_3_facts, club_not_in_teams (the list's club is not among the club spells),
    no_national_spell, name_differs (list name vs Wikidata label),
    position_differs_from_list (the list's GK/DF/MF/FW is not among the Wikidata positions' groups),
    position_from_list (Wikidata has no position, so the list's group becomes `positions`)

It writes `team` and `squad_number` from the list into each draft, sets review.status `checked`
(reviewed stays false), and writes a JSON + Markdown report for the spot check, including a
deterministic sample of --sample-share of the athletes spread over the teams.

Star lists (content/lists/<sport>_stars.csv of cricket, basketball, tennis, baseball, american_football:
columns qid,name,group,gender,note and sometimes country, position) have no `team` column. Then:
  - `team` and `squad_number` are neither read nor written (an old value in a draft is left alone);
  - the soccer-only checks are skipped: the squad's national team (no_national_spell), the list's
    GK/DF/MF/FW position (position_from_list, position_differs_from_list) and the club (no `club` column);
  - the age check is not the tournament one (15-45 at --tournament-start). birth_date_odd then means: no birth
    date, a birth date after --today, a death before the birth, or a living person under 15 (--today). There is
    no upper age, so a legend who has died or retired long ago is not flagged;
  - a tennis player with no teams is not flagged `no_teams`;
  - the sample is spread over the list's `group` (current, legend, ...) instead of the teams.
The item rules (numbers, opinions, present-tense claims, future events, duplicates, quotes), the record
claim, name, intro and fact-count flags run as for any list. A list with a `team` column behaves as before.

Usage:
    python3 tools/content/check_extra.py --list wc2026.csv --athletes-dir soccer-wc2026 \\
        --report content/review/wc2026_check
    python3 tools/content/check_extra.py --list cricket_stars.csv --athletes-dir cricket \\
        --report content/review/cricket_check --title "Cricket stars"
"""
from __future__ import annotations

import argparse
import csv
import json
import random
import re
import sys
import unicodedata
from datetime import date
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from wikidata_map import POSITIONS, club_stem, normalise_positions  # noqa: E402

BASE = Path(__file__).resolve().parents[2]
ATHLETES_DIR = BASE / "content" / "athletes"
LISTS_DIR = BASE / "content" / "lists"

CHECKED_BY = "machine check (check_extra.py) after quote match + local-model support check"
REVIEW_FLAGS = ("record_claim", "birth_date_odd", "no_facts")
INFO_FLAGS = (
    "no_photo", "no_intro", "no_article", "no_wikipedia_source", "no_teams", "no_club_stats",
    "fewer_than_3_facts", "club_not_in_teams", "no_national_spell", "name_differs",
    "position_from_list", "position_differs_from_list",
)
# Flags this step owns; recomputed on every run so a re-run does not duplicate them.
OWN_FLAGS = set(REVIEW_FLAGS) | {
    "no_intro", "club_not_in_teams", "no_national_spell", "name_differs", "position_from_list",
    "position_differs_from_list",
}

OPINION = re.compile(
    r"\b(widely (regarded|considered)|regarded as|considered (one|the|to be)|one of the (best|greatest|finest|most talented)"
    r"|greatest|legendary|world-class)\b",
    re.IGNORECASE,
)
PRESENT_ROLE = re.compile(
    r"\b(currently|now plays|plays (as|for|in|at)|is (a|an|the) [^.]*?\b(player|footballer|goalkeeper|defender|"
    r"midfielder|forward|striker|winger|captain) (for|of|at)\b|captains\b|is the captain\b|is captain\b)",
    re.IGNORECASE,
)
RECORD = re.compile(
    r"\b(all-time|records?|youngest|oldest|most|highest|fastest|history)\b"
    r"|\b(first|only)\b[^.]{0,60}?\bto (score|win|play|reach|make|be|have|become|appear|receive|captain|lead|earn|"
    r"feature|start|represent|keep|net|claim|achieve|join|sign|record|top|finish)\b",
    re.IGNORECASE,
)
# League and award names that contain a record word but claim nothing ("Czech First League").
NOT_RECORD = re.compile(r"\b(first|second|third) (league|division|liga|team)\b|\bfirst-team\b", re.IGNORECASE)
BIRTH = re.compile(r"\bborn\b", re.IGNORECASE)
GENERIC_CLUB_WORDS = {
    "united", "city", "real", "sporting", "athletic", "atletico", "deportivo", "olympique", "racing", "inter",
    "union", "sport", "sports", "de", "la", "le", "del", "the", "town", "rovers", "wanderers", "club",
}
# Other names a national team goes by in Wikidata labels (list team name -> extra spellings).
TEAM_ALIASES = {
    "czech republic": ["czechia"],
    "united states": ["usa", "u.s.", "us men's"],
    "turkey": ["turkiye"],
    "dr congo": ["democratic republic of the congo", "congo dr"],
    "ivory coast": ["cote d'ivoire"],
    "south korea": ["korea republic"],
    "canada": ["canadian"],
    "cape verde": ["cabo verde"],
    "iran": ["islamic republic of iran"],
}
TRANSFER = re.compile(r"\b(signed|signs|joined|joins|transferr?ed|moved|loaned|on loan|loan move|transfer)\b", re.IGNORECASE)
NUMBER = re.compile(r"\d+(?:[.,]\d+)*")
LIST_GROUP = {"GK": "goalkeeper", "DF": "defender", "MF": "midfielder", "FW": "forward"}


# ---------------------------------------------------------------------------
# Item rules
# ---------------------------------------------------------------------------


def _plain(text: str) -> str:
    text = unicodedata.normalize("NFKD", text or "").encode("ascii", "ignore").decode().lower()
    return re.sub(r"\s+", " ", text).strip()


def _numbers(text: str) -> set[str]:
    """Numbers in text, thousands separators removed ("1,000" == "1000"), leading zeros kept off."""
    out = set()
    for match in NUMBER.findall(text or ""):
        n = re.sub(r"(?<=\d)[,.](?=\d{3}\b)", "", match)
        out.add(n.lstrip("0") or "0")
    return out


def _number_words_ok(text: str, quote: str) -> set[str]:
    """Numbers in text the quote lacks; a year written as a season ("2020–21") counts for both years."""
    have = _numbers(quote)
    for start, end in re.findall(r"\b((?:19|20)\d{2})[–\-/](\d{2})\b", quote or ""):
        have.add(start)
        have.add(start[:2] + end)
    missing = {n for n in _numbers(text) if n not in have}
    return missing


def item_problem(item: dict, quote: str, kind: str, today: str) -> str | None:
    """Why a kept fact or event should be dropped, or None."""
    text = item.get("text", "")
    missing = _number_words_ok(text, quote)
    if missing:
        return f"number(s) {', '.join(sorted(missing))} not in the quote"
    if OPINION.search(text):
        return "opinion or praise"
    if kind == "fact" and BIRTH.search(text) and len(text.split()) <= 14:
        return "only repeats the birth date"
    if PRESENT_ROLE.search(text):
        return "present-tense club or role claim"
    if kind == "event" and item.get("date", "") > today:
        return f"dated after {today}"
    return None


def _evidence_quote(evidence: list[dict], kind: str, text: str) -> str | None:
    for entry in evidence:
        if entry.get("type") == kind and entry.get("text") == text and not entry.get("rejected"):
            return entry.get("quote") or ""
    return None


def _reject(evidence: list[dict], kind: str, text: str, reason: str) -> None:
    for entry in evidence:
        if entry.get("type") == kind and entry.get("text") == text and not entry.get("rejected"):
            entry["rejected"] = True
            entry["reason"] = f"check: {reason}"
            return
    evidence.append({"type": kind, "text": text, "quote": "", "rejected": True, "reason": f"check: {reason}"})


def check_items(athlete: dict, today: str) -> list[dict]:
    """Drop facts and events that break the item rules; return [{type, text, reason}] for the report."""
    review = athlete.setdefault("review", {})
    evidence = review.setdefault("evidence", [])
    dropped: list[dict] = []
    start_years = {t["start"][:4] for t in athlete.get("teams", []) if t.get("start")}

    def drop(kind: str, item: dict, reason: str) -> None:
        _reject(evidence, kind, item.get("text", ""), reason)
        dropped.append({"type": kind, "text": item.get("text", ""), "reason": reason})

    facts, fact_quotes, seen = [], set(), set()
    for fact in athlete.get("facts", []):
        quote = _evidence_quote(evidence, "fact", fact.get("text", ""))
        if quote is None:
            drop("fact", fact, "no evidence quote")
            continue
        key = _plain(fact.get("text", ""))
        problem = item_problem(fact, quote, "fact", today) or ("repeats another item" if key in seen else None)
        if problem:
            drop("fact", fact, problem)
            continue
        seen.add(key)
        fact_quotes.add(_plain(quote))
        facts.append(fact)

    events = []
    for event in athlete.get("events", []):
        quote = _evidence_quote(evidence, "event", event.get("text", ""))
        if quote is None:
            drop("event", event, "no evidence quote")
            continue
        key = _plain(event.get("text", ""))
        problem = item_problem(event, quote, "event", today)
        if not problem and key in seen:
            problem = "repeats another item"
        if not problem and _plain(quote) in fact_quotes:
            problem = "same quote as a kept fact"
        if (
            not problem
            and event.get("kind", "other") == "other"
            and TRANSFER.search(event.get("text", ""))
            and event.get("date", "")[:4] in start_years
        ):
            problem = "transfer that repeats a team spell"
        if problem:
            drop("event", event, problem)
            continue
        seen.add(key)
        events.append(event)

    athlete["facts"], athlete["events"] = facts, events
    return dropped


# ---------------------------------------------------------------------------
# Athlete rules
# ---------------------------------------------------------------------------


def _age(birth: str, on: str) -> int | None:
    if not birth or len(birth) < 4:
        return None
    years = int(on[:4]) - int(birth[:4])
    if len(birth) >= 10 and birth[5:10] > on[5:10]:
        years -= 1
    return years


def _same_club_name(a: str, b: str) -> bool:
    """Loose club name match for a flag: equal stems, or a shared distinctive word."""
    sa, sb = club_stem(a), club_stem(b)
    if not sa or not sb:
        return False
    if sa == sb or sa in sb or sb in sa:
        return True
    words = lambda s: {w for w in s.split() if len(w) >= 4 and w not in GENERIC_CLUB_WORDS and not w.isdigit()}  # noqa: E731
    return bool(words(sa) & words(sb))


def _birth_date_odd(athlete: dict, today: str) -> bool:
    """Star lists: no birth date, a date in the future, a death before the birth, or a living person under 15."""
    birth, death = athlete.get("birth_date", ""), athlete.get("death_date", "")
    if not birth or len(birth) < 4 or birth[:10] > today[:len(birth[:10])]:
        return True
    if death and death[:len(birth)] < birth[:len(death)]:
        return True
    age = _age(birth, death or today)
    return age is None or age < 15 or (not death and age > 120)


def athlete_flags(athlete: dict, row: dict, tournament_start: str, today: str | None = None) -> list[str]:
    """Review and info flags this step owns (see the module docstring).

    A row without a `team` key (a star list) skips the squad checks and uses `_birth_date_odd` with `today`.
    """
    star = "team" not in row
    flags: list[str] = []
    text = " ".join(i.get("text", "") for i in athlete.get("facts", []) + athlete.get("events", []))
    if RECORD.search(NOT_RECORD.sub(" ", text)):
        flags.append("record_claim")
    group = None if star else LIST_GROUP.get((row.get("position") or "").strip().upper())
    sport = athlete.get("sport", "")
    positions = normalise_positions(athlete.get("positions") or [], sport)
    vocab = POSITIONS.get(sport) or {}
    groups = {vocab.get(p) or p for p in positions}
    if group and not positions:
        flags.append("position_from_list")
    elif group and group not in groups:
        flags.append("position_differs_from_list")
    if star:
        if _birth_date_odd(athlete, today or date.today().isoformat()):
            flags.append("birth_date_odd")
    else:
        age = _age(athlete.get("birth_date", ""), tournament_start)
        if age is None or not 15 <= age <= 45:
            flags.append("birth_date_odd")
    if not athlete.get("facts") and not athlete.get("events"):
        flags.append("no_facts")
    if not athlete.get("intro"):
        flags.append("no_intro")
    club = (row.get("club") or "").strip()
    if club and not any(_same_club_name(club, t.get("team_name", "")) for t in athlete.get("teams", [])
                        if t.get("kind") == "club"):
        flags.append("club_not_in_teams")
    team = _plain(row.get("team", ""))
    names = [team] + TEAM_ALIASES.get(team, [])
    national = [_plain(t.get("team_name", "")) for t in athlete.get("teams", []) if t.get("kind") == "national"]
    if not star and team and not any(name in n for n in national for name in names):
        flags.append("no_national_spell")
    if _plain(row.get("name", "")) != _plain(athlete.get("name", "")):
        flags.append("name_differs")
    return flags


def check_athlete(athlete: dict, row: dict, today: str, tournament_start: str) -> dict:
    """Apply the item and athlete rules in place; return the report entry."""
    review = athlete.setdefault("review", {})
    star = "team" not in row
    had_list_position = "position_from_list" in review.get("flags", [])
    check_items(athlete, today)
    kept = [f for f in review.get("flags", []) if f not in OWN_FLAGS and f != "fewer_than_3_facts"]
    if star and athlete.get("sport") == "tennis":
        kept = [f for f in kept if f != "no_teams"]  # tennis has no teams
    if len(athlete.get("facts", [])) < 3:
        kept.append("fewer_than_3_facts")
    flags = list(dict.fromkeys(kept + athlete_flags(athlete, row, tournament_start, today)))
    group = None if star else LIST_GROUP.get((row.get("position") or "").strip().upper())
    if had_list_position and athlete.get("positions") == [group]:
        flags.append("position_from_list")  # set by an earlier run; keep saying where it came from
    if "position_from_list" in flags:
        # Wikidata lists no position: use the squad list's group (GK/DF/MF/FW), a vocabulary position.
        athlete["positions"] = [LIST_GROUP[row["position"].strip().upper()]]
    if review.get("status") == "approved":
        # A card the spot check approved stays approved; a re-run only refreshes its flags.
        review["flags"] = flags
        athlete["reviewed"] = True
    else:
        review.update({"status": "checked", "checked_by": CHECKED_BY, "flags": flags})
        athlete["reviewed"] = False
    if not star:
        athlete["team"] = row["team"]
        number = (row.get("squad_number") or "").strip()
        if number.isdigit() and 1 <= int(number) <= 99:
            athlete["squad_number"] = int(number)
        else:
            athlete.pop("squad_number", None)
    evidence = review.get("evidence", [])
    # Everything this step ever dropped, so a re-run reports the same list (the drops live in evidence).
    dropped = [
        {"type": e.get("type"), "text": e.get("text"), "reason": e["reason"][len("check: "):]}
        for e in evidence if str(e.get("reason", "")).startswith("check: ")
    ]
    return {
        "id": athlete["id"],
        "name": athlete.get("name"),
        "team": None if star else row["team"],
        "group": (row.get("group") or "").strip() or None,
        "squad_number": None if star else athlete.get("squad_number"),
        "list_position": row.get("position"),
        "list_club": row.get("club"),
        "positions": athlete.get("positions"),
        "birth_date": athlete.get("birth_date"),
        "wikipedia": (athlete.get("links") or {}).get("wikipedia"),
        "photo_licence": (athlete.get("photo") or {}).get("licence"),
        "review_flags": [f for f in flags if f in REVIEW_FLAGS],
        "info_flags": [f for f in flags if f not in REVIEW_FLAGS],
        "facts": [
            {"text": f["text"], "quote": _evidence_quote(evidence, "fact", f["text"])} for f in athlete.get("facts", [])
        ],
        "events": [
            {"date": e.get("date"), "kind": e.get("kind"), "text": e["text"],
             "quote": _evidence_quote(evidence, "event", e["text"])}
            for e in athlete.get("events", [])
        ],
        "dropped_by_check": dropped,
        "rejected_at_draft": sum(1 for e in evidence if e.get("rejected") and "reason" not in e),
        "drafted_by": review.get("drafted_by"),
    }


# ---------------------------------------------------------------------------
# Sample and report
# ---------------------------------------------------------------------------


def spot_check_sample(entries: list[dict], share: float, seed: str) -> list[str]:
    """A deterministic sample of about `share` of the athletes, at least one per team, unflagged first.

    Flagged athletes are all read anyway, so the sample is drawn from the others when it can be.
    """
    rng = random.Random(seed)
    want = max(1, round(len(entries) * share))
    by_team: dict[str, list[dict]] = {}
    for entry in entries:  # a star list has no team: spread over its groups instead
        by_team.setdefault(entry["team"] or entry.get("group") or "", []).append(entry)
    picked: list[str] = []
    teams = sorted(by_team)
    rng.shuffle(teams)
    pools = {}
    for team in teams:
        pool = sorted(by_team[team], key=lambda e: e["id"])
        rng.shuffle(pool)
        pool.sort(key=lambda e: bool(e["review_flags"]))  # unflagged first, stable
        pools[team] = pool
    while len(picked) < want and any(pools.values()):
        for team in teams:
            if pools[team] and len(picked) < want:
                picked.append(pools[team].pop(0)["id"])
    return picked


def write_report(entries: list[dict], sample: list[str], base: Path, meta: dict) -> None:
    flagged = [e for e in entries if e["review_flags"]]
    counts: dict[str, int] = {}
    for entry in entries:
        for flag in entry["review_flags"] + entry["info_flags"]:
            counts[flag] = counts.get(flag, 0) + 1
    data = {
        **meta,
        "athletes": len(entries),
        "flagged": len(flagged),
        "flag_counts": dict(sorted(counts.items())),
        "review_flags": list(REVIEW_FLAGS),
        "spot_check_sample": sample,
        "entries": entries,
    }
    base.parent.mkdir(parents=True, exist_ok=True)
    base.with_suffix(".json").write_text(json.dumps(data, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")

    lines = [
        f"# {meta.get('title', 'Extra pack')} machine check",
        "",
        f"{len(entries)} athletes checked, {len(flagged)} with a review flag, "
        f"{sum(len(e['facts']) for e in entries)} facts and {sum(len(e['events']) for e in entries)} events kept, "
        f"{sum(len(e['dropped_by_check']) for e in entries)} items dropped by the check.",
        "",
        "Every item kept passed: the quote is verbatim in the Wikipedia article, the local model said the quote "
        "alone supports the claim, and the rules of `tools/content/check_extra.py`. Everything is "
        "`reviewed: false`, `review.status: checked`.",
        "",
        "Spot check: read every athlete with a review flag, plus the sample in `spot_check_sample` of the JSON "
        f"({len(sample)} athletes, spread over the teams). The JSON has each kept item with its quote and each "
        "dropped item with the reason.",
        "",
        "## Flag counts",
        "",
        "| flag | kind | athletes |",
        "|---|---|---|",
    ]
    for flag, n in sorted(counts.items(), key=lambda kv: (kv[0] not in REVIEW_FLAGS, kv[0])):
        lines.append(f"| {flag} | {'review' if flag in REVIEW_FLAGS else 'info'} | {n} |")
    lines += ["", "## Flagged athletes", ""]
    for entry in sorted(flagged, key=lambda e: (e["team"] or e.get("group") or "", e["squad_number"] or 0,
                                                e["name"] or "")):
        if entry["team"] is None:
            where = entry.get("group") or "-"
        else:
            where = f"{entry['team']} #{entry['squad_number']}"
        lines.append(f"- {where} {entry['name']} ({entry['id']}): " + ", ".join(entry["review_flags"]))
    base.with_suffix(".md").write_text("\n".join(lines) + "\n", encoding="utf-8")


# ---------------------------------------------------------------------------
# Run
# ---------------------------------------------------------------------------


def run(list_csv: str, athletes_dir: str, report: Path, today: str, tournament_start: str,
        sample_share: float = 0.1, title: str = "Extra pack") -> dict:
    with open(LISTS_DIR / list_csv, newline="", encoding="utf-8") as f:
        rows = list(csv.DictReader(f))
    entries, skipped = [], []
    for row in rows:
        path = ATHLETES_DIR / athletes_dir / f"{row['qid']}.json"
        if not path.exists():
            skipped.append({"id": row["qid"], "name": row["name"], "reason": "no draft file"})
            continue
        athlete = json.loads(path.read_text(encoding="utf-8"))
        if "evidence" not in (athlete.get("review") or {}):
            skipped.append({"id": row["qid"], "name": row["name"], "reason": "not drafted"})
            continue
        entries.append(check_athlete(athlete, row, today, tournament_start))
        path.write_text(json.dumps(athlete, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    sample = spot_check_sample(entries, sample_share, seed=list_csv)
    write_report(entries, sample, report, {"title": title, "list": list_csv, "checked_on": today,
                                           "skipped": skipped})
    result = {"checked": len(entries), "flagged": sum(1 for e in entries if e["review_flags"]),
              "skipped": len(skipped), "sample": len(sample)}
    print(json.dumps(result))
    return result


def main(argv: list[str] | None = None) -> None:
    parser = argparse.ArgumentParser(description="Machine fact check of an extra pack's drafts")
    parser.add_argument("--list", required=True, help="CSV under content/lists/; team and squad_number columns optional (a star list has none)")
    parser.add_argument("--athletes-dir", required=True, help="directory under content/athletes/ with the drafts")
    parser.add_argument("--report", required=True, help="report path without suffix; writes .json and .md")
    parser.add_argument("--today", default=date.today().isoformat(), help="events after this date are dropped")
    parser.add_argument("--tournament-start", default="2026-06-11", help="date for the age check")
    parser.add_argument("--sample-share", type=float, default=0.1, help="spot-check sample share (default 0.1)")
    parser.add_argument("--title", default="World Cup 2026")
    args = parser.parse_args(argv)
    run(args.list, args.athletes_dir, BASE / args.report, args.today, args.tournament_start,
        args.sample_share, args.title)


if __name__ == "__main__":
    main()

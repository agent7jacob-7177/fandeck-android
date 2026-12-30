#!/usr/bin/env python3
"""Read `career_stats` (docs/DATA_FORMAT.md 5b) from English Wikipedia articles: the five sports besides soccer.

Usage:
    python3 tools/content/sport_stats.py cricket "Virat Kohli" "Pat Cummins"
    python3 tools/content/sport_stats.py refresh [--sport S] [--dry-run] [--pages DIR]

`read(sport, wikitext)` returns (blocks, problems). A block has scope, stats, as_of and through when the
article states them; the caller adds source_url and revid, and the revision date where as_of is missing. A value that cannot be read is left out and named
in `problems`; nothing is guessed.

`refresh` (the daily refresh of the five sports) rereads every drafted athlete of content/athletes/<sport>/
and updates `career_stats` only where a block changed. A block is HELD, and keeps its last good values, as_of,
through, source_url and revid, when a stat disappears (or its whole scope), a count or a win-loss side drops,
a best ranking gets worse, or a value jumps by more than the limit of its key (LIMITS). A cricket bowling average
is judged by the runs conceded behind it (RUNS_PER_MATCH), and an explicit dash for wickets confirms a kept 0. Prints one line per
change and one HELD line per held block. --pages reads DIR/<qid>.json (fetch_many entries) instead of the
network. Exit code: 0 = no change, 10 = files changed, 1 = error. Rebuild the packs when anything changed.
"""
from __future__ import annotations

import argparse
import json
import re
import sys
import urllib.parse
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from career_stats import _params, fetch_many, title_from_url  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
ATHLETES = ROOT / "content" / "athletes"

BOX = {
    "cricket": r"cricketer(?: biography)?",
    "tennis": r"tennis (?:biography|player)",
    "baseball": r"(?:baseball biography|MLB player|NPB player)",
    "american_football": r"(?:gridiron football biography|NFL (?:biography|player))",
}
MONTHS = {m: i for i, m in enumerate(
    "january february march april may june july august september october november december".split(), 1)}


def plain(value: str | None) -> str:
    """Wiki markup as the text a reader sees, on one line."""
    text = re.sub(r"<!--.*?-->", "", value or "", flags=re.S)
    text = re.sub(r"<ref[^>/]*/>|<ref.*?</ref>", "", text, flags=re.S)
    text = re.sub(r"\{\{(?:nowrap|small|nobold)\|([^{}]*)\}\}", r"\1", text, flags=re.I)
    while re.search(r"\{\{[^{}]*\}\}", text):
        text = re.sub(r"\{\{[^{}]*\}\}", "", text)
    text = re.sub(r"\[\[(?:[^\[\]|]*\|)?([^\[\]]*)\]\]", r"\1", text)
    text = re.sub(r"<[^>]+>|'{2,}", " ", text).replace("&nbsp;", " ").replace("&ndash;", "–")
    return " ".join(text.split())


def infobox(sport: str, wikitext: str) -> dict[str, str] | None:
    """The named parameters of the sport's infobox, keys in lower case."""
    text = re.sub(r"<!--.*?-->", "", wikitext, flags=re.S)
    start = re.search(r"\{\{\s*Infobox " + BOX[sport] + r"\s*(?=[|}\n])", text, re.I)
    if not start:
        return None
    depth, i = 0, start.start()
    while i < len(text):
        if text.startswith("{{", i):
            depth, i = depth + 1, i + 2
        elif text.startswith("}}", i):
            depth, i = depth - 1, i + 2
            if depth == 0:
                return {k.strip().lower(): v.strip() for k, v in _params(text[start.start():i]).items()}
        else:
            i += 1
    return None


def number(value: str | None) -> str | None:
    """A count or average as text: no thousands separators, the source's decimals; None when unreadable."""
    text = plain(value).replace(",", "").rstrip("*%†‡ ")
    return text if re.fullmatch(r"\d*\.?\d+", text) else None


def record(value: str | None) -> str | None:
    """'33–19', '{{tennis record|won=33|lost=19}}' or '{{tennis win loss percentage|W=33|L=19}}' as '33-19'."""
    template = re.match(r"\s*\{\{\s*tennis (?:record|win loss percentage)\s*\|(.*?)\}\}", value or "", re.I | re.S)
    if template:
        given = {k.lower(): v.replace(",", "") for k, v in re.findall(r"\b(won|lost|W|L)\s*=\s*(\d[\d,]*)", template[1])}
        won, lost = given.get("won", given.get("w")), given.get("lost", given.get("l"))
        return f"{won}-{lost}" if won and lost else None
    m = re.match(r"(\d[\d,]*)\s*[–—−-]\s*(\d[\d,]*)", plain(value))
    return f"{m[1]}-{m[2]}".replace(",", "") if m else None


def date(value: str | None) -> str | None:
    """'14 December 2026' or 'December 14, 2026' as '2026-12-14'."""
    text = plain(value)
    m = re.search(r"(\d{1,2}) ([A-Za-z]+),? (\d{4})", text)
    day, month, year = m.groups() if m else (None, None, None)
    if not m and (m := re.search(r"([A-Za-z]+) (\d{1,2}),? (\d{4})", text)):
        month, day, year = m.groups()
    if not m or month.lower() not in MONTHS:
        return None
    return f"{year}-{MONTHS[month.lower()]:02d}-{int(day):02d}"


def _block(scope: str, stats: dict[str, str | None], as_of: str | None = None, through: str | None = None) -> dict | None:
    kept = {k: v for k, v in stats.items() if v is not None}
    if not kept:
        return None
    out: dict = {"scope": scope, "stats": kept}
    if as_of:
        out["as_of"] = as_of
    if through:
        out["through"] = through
    return out


CRICKET_SCOPES = {"TEST": "Test", "TESTS": "Test", "ODI": "ODI", "ODIS": "ODI", "T20I": "T20I", "T20IS": "T20I"}


def cricket(p: dict[str, str], problems: list[str]) -> list[dict | None]:
    blocks = []
    as_of = date(p.get("date"))
    for i in range(1, 7):
        head = plain(p.get(f"column{i}")).replace(" ", "").upper()
        scope = CRICKET_SCOPES.get(head.removeprefix("W"))
        if not scope:
            continue
        hundreds = re.match(r"\d+(?=\s*/)", plain(p.get(f"100s/50s{i}") or p.get(f"100s_50s{i}")))
        blocks.append(_block(scope, {
            "matches": number(p.get(f"matches{i}")), "runs": number(p.get(f"runs{i}")),
            "hundreds": hundreds[0] if hundreds else None,
            "batting_average": number(p.get(f"bat_avg{i}") or p.get(f"bat avg{i}")),
            "wickets": number(p.get(f"wickets{i}")),
            "bowling_average": number(p.get(f"bowl_avg{i}") or p.get(f"bowl avg{i}")),
            "five_wicket_hauls": number(p.get(f"five_for{i}") or p.get(f"fivefor{i}")),
        }, as_of))
    # Some articles leave out a format the player has few matches in; a total over formats is then short.
    have = {b["scope"] for b in blocks if b}
    for scope in ("Test", "ODI", "T20I"):
        if scope not in have and plain(p.get(f"{scope.lower()}_debut_year") or p.get(f"{scope.lower()}debutyear")):
            problems.append(f"{scope}: played, but the infobox has no numbers for it")
    return blocks


def dashed_wickets(wikitext: str) -> set[str]:
    """Cricket scopes whose wickets field is an explicit dash: the player has not bowled there."""
    p = infobox("cricket", wikitext) or {}
    found = set()
    for i in range(1, 7):
        head = plain(p.get(f"column{i}")).replace(" ", "").upper().removeprefix("W")
        scope = CRICKET_SCOPES.get(head)
        if scope and plain(p.get(f"wickets{i}")) in ("–", "—", "−", "-"):
            found.add(scope)
    return found


def tennis(p: dict[str, str], problems: list[str]) -> list[dict | None]:
    def low(*names: str) -> str | None:
        return next((p[n] for n in names if p.get(n)), None)

    stats: dict[str, str | None] = {}
    for key, names in {"australian_open_titles": ("australian_open", "australianopenresult"),
                       "french_open_titles": ("french_open", "frenchopenresult"),
                       "wimbledon_titles": ("wimbledon", "wimbledonresult"),
                       "us_open_titles": ("us_open", "usopenresult")}.items():
        text = plain(low(*names))
        if text and not re.match(r"W\b", text):
            stats[key] = "0"
        elif text:
            years: set[int] = set()
            for a, b in re.findall(r"\b((?:19|20)\d\d)(?:\s*[–-]\s*((?:19|20)\d\d))?", text):
                years |= set(range(int(a), int(b or a) + 1))
            stats[key] = str(len(years)) if years else None
            if not years:
                problems.append(f"{key}: won, but no years in '{text}'")
    titles = re.match(r"[\d,]+", plain(low("singles_titles", "singlestitles")))
    best = re.search(r"No\.?\s*(\d+)", plain(low("highest_singles_ranking", "highestsinglesranking")))
    current = low("current_singles_ranking", "currentsinglesranking")
    rank = re.search(r"No\.?\s*(\d+)", plain(current))
    stats |= {"singles_titles": titles[0].replace(",", "") if titles else None,
              "win_loss": record(low("singles_record", "singlesrecord")), "best_ranking": best[1] if best else None}
    return [_block("Singles", stats, date(p.get("updated"))),
            _block("Ranking", {"current_ranking": rank[1] if rank else None}, date(current))]


BASEBALL = {"batting average": "batting_average", "home runs": "home_runs", "runs batted in": "rbi", "rbi": "rbi",
            "hits": "hits", "win–loss record": "win_loss", "earned run average": "era", "strikeouts": "strikeouts"}


def baseball(p: dict[str, str], problems: list[str]) -> list[dict | None]:
    blocks = []
    for pre in ("stat", "stat2", "stat3", "stat4"):
        league = plain(p.get(f"{pre}_league")) or plain(p.get("statleague" if pre == "stat" else f"{pre}league"))
        stats: dict[str, str | None] = {}
        for i in range(1, 11):
            label = plain(p.get(f"{pre}_label{i}") or p.get(f"{pre}{i}label")).lower().replace("-", "–")
            value = p.get(f"{pre}_value{i}") or p.get(f"{pre}{i}value")
            key = BASEBALL.get(label)
            if key and value:
                stats[key] = record(value) if key == "win_loss" else number(value)
                if stats[key] is None:
                    problems.append(f"{league} {label}: '{plain(value)}'")
        year = re.search(r"\b(?:19|20)\d\d\b", plain(p.get(f"{pre}_year")))
        if stats and not league:
            league = "MLB"
        if league in ("MLB", "NPB"):
            blocks.append(_block(league, stats, year[0] if year else None, year[0] if year else None))
        elif stats:
            problems.append(f"league '{league}' is not read")
    return blocks


FOOTBALL = {"passing yards": "passing_yards", "passing touchdowns": "passing_touchdowns",
            "passer rating": "passer_rating", "interceptions thrown": "passing_interceptions",
            "rushing yards": "rushing_yards", "rushing touchdowns": "rushing_touchdowns",
            "rushing attempts": "carries", "carries": "carries", "receiving yards": "receiving_yards",
            "receiving touchdowns": "receiving_touchdowns", "receptions": "receptions",
            "total tackles": "tackles", "tackles": "tackles", "sacks": "sacks", "interceptions": "interceptions",
            "interception": "interceptions",
            "forced fumbles": "forced_fumbles", "games played": "games"}


def american_football(p: dict[str, str], problems: list[str]) -> list[dict | None]:
    stats: dict[str, str | None] = {}
    for i in range(1, 16):
        label = p.get(f"stat_label{i}") or p.get(f"statlabel{i}") or ""
        label = re.sub(r"\{\{\s*abbr\s*\|([^|{}]*)\|[^{}]*\}\}", r"\1", label, flags=re.I)  # {{abbr|TD|Touchdowns}} is TD
        label = plain(label).lower().replace("-", "–")
        value = p.get(f"stat_value{i}") or p.get(f"statvalue{i}")
        if not label or not value:
            continue
        if re.fullmatch(r"(td|touchdowns?|passing touchdowns)\s*–\s*(int|interceptions?)", label):
            pair = record(value)
            if pair:
                stats["passing_touchdowns"], stats["passing_interceptions"] = pair.split("-")
            else:
                problems.append(f"{label}: '{plain(value)}'")
        elif key := FOOTBALL.get(label):
            stats[key] = number(value)
            if stats[key] is None:
                problems.append(f"{label}: '{plain(value)}'")
    if "passing_yards" in stats and "interceptions" in stats:
        stats["passing_interceptions"] = stats.pop("interceptions")
    season = re.search(r"(?:19|20)\d\d", plain(p.get("stat_season") or p.get("statseason")))
    week = plain(p.get("stat_week") or p.get("statweek"))
    through = f"{season[0]} week {week}" if season and week.isdigit() else season[0] if season else None
    return [_block("NFL", stats, season[0] if season else None, through)]


# Cells of the "Career" row, counted from the game column.
NBA = {"games": 0, "rebounds_per_game": 6, "assists_per_game": 7}
CELLS = {"NBA": 11, "WNBA": 12}


def basketball(wikitext: str, problems: list[str]) -> list[dict | None]:
    """The "Career" row of the regular-season table; active players have no numbers in the infobox."""
    text = re.sub(r"<!--.*?-->", "", wikitext, flags=re.S)
    text = re.sub(r"<ref[^>/]*/>|<ref.*?</ref>", "", text, flags=re.S)
    blocks = []
    for league in ("NBA", "WNBA"):
        for m in re.finditer(r"\{\{\s*" + league + r" player statistics start[^\n]*", text, re.I):
            before = re.findall(r"^(=+)\s*(.*?)\s*=+\s*$", text[:m.start()], re.M)
            heads, level = [], 9
            for marks, title in reversed(before):
                if len(marks) < level:
                    heads.append(plain(title).lower())
                    level = len(marks)
            caption = (" ".join(heads[:-1] if len(heads) > 1 else heads) + " " + plain(m[0].split("caption=")[-1]
                       if "caption=" in m[0] else "")).lower()
            if re.search(r"playoff|college|ncaa|euroleague|preseason|cup|all-star|g league|international|domestic", caption):
                continue
            end = re.search(r"\{\{\s*(?:s-end|end)\s*\}\}|^\|\}", text[m.end():], re.I | re.M)
            table = text[m.end():m.end() + end.start()] if end else text[m.end():]
            rows = re.split(r"^\|-[^\n]*$", table, flags=re.M)
            career = next((r for r in rows if re.search(r"\|\s*'*\s*Career\b", r, re.I)), None)
            if career is None:
                problems.append(f"{league}: no Career row")
                break
            cells = [c.rsplit("|", 1)[-1] for c in re.split(r"\|\||\n\s*[|!]", re.sub(r"\{\{[^{}]*\}\}|\[\[[^\]]*\|", "", career))]
            values = [plain(c).strip(" †‡°*") for c in cells]
            values = [v for v in values if re.fullmatch(r"[\d,]*\.?\d+|[–—-]", v)]
            if len(values) != CELLS[league]:
                problems.append(f"{league}: Career row has {len(values)} numbers, not {CELLS[league]}")
                break
            stats = {k: number(values[i]) for k, i in NBA.items()} | {"points_per_game": number(values[-1])}
            years = [int(y) for r in rows if r is not career
                     for y in re.findall(r"(?:nbay\|?|wnbay\|?|WNBA Year\||nbapy\|)\s*\|?((?:19|20)\d\d)"
                                         r"|\[\[((?:19|20)\d\d)", r, re.I)[:1] for y in y if y]
            last = max(years, default=None)
            if last:
                nba = league == "NBA"
                blocks.append(_block(league, stats, str(last + nba), f"{last}–{(last + 1) % 100:02d}" if nba else str(last)))
            else:
                problems.append(f"{league}: no season in the table")
                blocks.append(_block(league, stats))
            break
    if not blocks and not problems:
        blocks.append(_early_nba(text, problems))
    return blocks


def _early_nba(text: str, problems: list[str]) -> dict | None:
    """Careers before steals and blocks were counted (Wilt Chamberlain): a plain table whose Career row is
    games, minutes, field goals, free throws, rebounds, assists, points."""
    section = re.search(r"^==\s*(?:NBA )?Career statistics\s*==\s*$", text, re.I | re.M)
    if not section or not re.search(r"\bNBA\b", text[section.end():]):
        return None
    row = re.search(r"\|\s*'*Career'*[^\n]*\n((?:[^\n]*\|\|[^\n]*\n?)+)", text[section.end():])
    if not row:
        return None
    cells = [plain(re.sub(r"\{\{[^{}]*\}\}", "", c).rsplit("|", 1)[-1]).strip(" †‡°*") for c in row[1].strip().lstrip("|").split("||")]
    if len(cells) != 7 or None in map(number, cells):
        problems.append(f"NBA: early Career row has {len(cells)} cells, not 7")
        return None
    return _block("NBA", {"games": number(cells[0]), "rebounds_per_game": number(cells[4]),
                          "assists_per_game": number(cells[5]), "points_per_game": number(cells[6])})


READERS = {"cricket": cricket, "tennis": tennis, "baseball": baseball, "american_football": american_football}


def read(sport: str, wikitext: str) -> tuple[list[dict], list[str]]:
    problems: list[str] = []
    if sport == "basketball":
        blocks = basketball(wikitext, problems)
    else:
        params = infobox(sport, wikitext)
        if params is None:
            return [], [f"no {sport} infobox"]
        blocks = READERS[sport](params, problems)
    kept = [b for b in blocks if b]
    if not kept:
        problems.append("no numbers found")
    return kept, problems


# Largest step one refresh may take, per sport and key. A count may also never go down; an average or a rating
# may move either way by at most the limit; win_loss is (wins, losses), each may only grow by its limit.
LIMITS: dict[str, dict[str, float | tuple[int, int]]] = {
    "cricket": {"matches": 30, "runs": 1500, "hundreds": 8, "batting_average": 5, "wickets": 100,
                "five_wicket_hauls": 6},
    "basketball": {"games": 90, "points_per_game": 3, "rebounds_per_game": 2, "assists_per_game": 2},
    "tennis": {"australian_open_titles": 2, "french_open_titles": 2, "wimbledon_titles": 2, "us_open_titles": 2,
               "singles_titles": 6, "win_loss": (80, 40), "best_ranking": 0},
    "baseball": {"home_runs": 70, "batting_average": 0.03, "rbi": 200, "hits": 300, "win_loss": (30, 25),
                 "era": 1.0, "strikeouts": 400},
    "american_football": {"games": 25, "passing_yards": 7000, "passing_touchdowns": 70,
                          "passing_interceptions": 35, "passer_rating": 10, "rushing_yards": 3000,
                          "rushing_touchdowns": 30, "carries": 600, "receiving_yards": 2500,
                          "receiving_touchdowns": 25, "receptions": 200, "tackles": 250, "sacks": 30,
                          "interceptions": 15, "forced_fumbles": 12},
}
# A bowling average has no fixed limit: with 1 wicket, 8 more runs move it by 8. The runs conceded behind it
# (average x wickets) may not drop, and may rise by at most this much per new match (at least one match's worth).
# Each is just above the most a bowler has conceded in one match (Test 374, ODI 115, T20I under 100).
RUNS_PER_MATCH = {"Test": 400, "ODI": 120, "T20I": 100}
# Keys that move freely or are not compared by size: only their disappearance is held.
FREE = {"current_ranking"}


def _jump_reason(sport: str, key: str, old: str, new: str) -> str | None:
    """Why `new` must not replace `old` for this key, or None when it is a plausible step."""
    limit = LIMITS[sport].get(key)
    if key in FREE or limit is None or old == new:
        return None
    if key == "win_loss":
        pairs = [(int(a), int(b), int(lim)) for a, b, lim in zip(old.split("-"), new.split("-"), limit)]
        if any(n < o or n - o > lim for o, n, lim in pairs):
            return f"{key} {old} -> {new}"
        return None
    o, n = float(old), float(new)
    if key == "best_ranking":
        return f"{key} {old} -> {new}" if n > o else None
    averages = {"batting_average", "bowling_average", "points_per_game", "rebounds_per_game", "assists_per_game",
                "passer_rating", "era"}
    if key in averages:
        return f"{key} {old} -> {new}" if abs(n - o) > limit + 1e-9 else None
    return f"{key} {old} -> {new}" if not 0 <= n - o <= limit else None


def _rounding(average: str, wickets: int) -> float:
    """How far the runs conceded may be off because the average is rounded to the decimals shown."""
    return wickets * 0.5 * 10 ** -len(average.partition(".")[2])


def _bowling_reason(scope: str, old: dict[str, str], new: dict[str, str]) -> str | None:
    """Why the new bowling average must not replace the old one, judged by the runs conceded."""
    a, b = old["bowling_average"], new["bowling_average"]
    changed = f"bowling_average {a} -> {b}"
    if (a, old.get("wickets")) == (b, new.get("wickets")):
        return None
    if "wickets" not in old or "wickets" not in new:
        return f"{changed} without wickets to check it" if a != b else None
    old_wickets, new_wickets = int(old["wickets"]), int(new["wickets"])
    slack = _rounding(a, old_wickets) + _rounding(b, new_wickets) + 1e-9
    rise = float(b) * new_wickets - float(a) * old_wickets
    matches = int(new.get("matches", 0)) - int(old.get("matches", 0))
    if -slack <= rise <= RUNS_PER_MATCH[scope] * max(1, matches) + slack:
        return None
    return f"{changed} (runs conceded {float(a) * old_wickets:.0f} -> {float(b) * new_wickets:.0f})"


def hold_reason(sport: str, old: dict, new: dict | None) -> str | None:
    """Why block `new` must not replace block `old` (both career_stats blocks of one scope), or None."""
    if new is None:
        return "scope can't be read any more"
    for key, value in old["stats"].items():
        if key not in new["stats"]:
            return f"{key} can't be read (was {value})"
        if sport == "cricket" and key == "bowling_average":
            reason = _bowling_reason(old["scope"], old["stats"], new["stats"])
        else:
            reason = _jump_reason(sport, key, value, new["stats"][key])
        if reason:
            return reason
    return None


def refresh_blocks(athlete: dict, blocks: list[dict], wiki: dict, url: str,
                   dashed: set[str] = frozenset()) -> tuple[list[str], list[str]]:
    """Update athlete["career_stats"] in place from the freshly read `blocks`. Returns (changes, held).

    An athlete with no block yet gets the blocks as read; the validator checks them. A held block keeps
    everything it had, so values, as_of and revid always belong together. `dashed` are the scopes of
    dashed_wickets(): there a kept "0" for wickets stays 0 instead of counting as unreadable.
    """
    sport, name = athlete["sport"], athlete["name"]
    old = athlete.get("career_stats") or []
    fresh = {b["scope"]: b for b in blocks}
    changes: list[str] = []
    held: list[str] = []
    result: list[dict] = []
    for block in old:
        new = fresh.pop(block["scope"], None)
        if new and block["scope"] in dashed and block["stats"].get("wickets") == "0" and "wickets" not in new["stats"]:
            stats = new["stats"] | {"wickets": "0"}
            new = {**new, "stats": {k: stats[k] for k in [*block["stats"], *stats] if k in stats}}
        reason = hold_reason(sport, block, new)
        if reason:
            held.append(f"{name} {block['scope']}: {reason}")
            result.append(block)
        elif new["stats"] == block["stats"]:
            result.append(block)
        else:
            new = {**new, "source_url": url, "revid": wiki["revid"]}
            new.setdefault("as_of", wiki["timestamp"][:10])
            result.append(new)
            diff = ", ".join(f"{k} {block['stats'].get(k, 'none')} -> {v}" for k, v in new["stats"].items()
                             if block["stats"].get(k) != v)
            changes.append(f"{name} {block['scope']}: {diff} (as of {new['as_of']})")
    for scope, new in fresh.items():
        new = {**new, "source_url": url, "revid": wiki["revid"]}
        new.setdefault("as_of", wiki["timestamp"][:10])
        result.append(new)
        changes.append(f"{name} {scope}: new block {new['stats']} (as of {new['as_of']})")
    if changes:
        athlete["career_stats"] = result
    return changes, held


def load_athletes(sports: list[str], root: Path = ATHLETES) -> list[tuple[Path, dict]]:
    """(file, athlete) of every drafted athlete of the sports that has a Wikipedia article."""
    found = [(p, json.loads(p.read_text(encoding="utf-8"))) for s in sports for p in sorted((root / s).glob("Q*.json"))]
    return [(p, a) for p, a in found if (a.get("links") or {}).get("wikipedia")]


def refresh(args: argparse.Namespace) -> int:
    sports = [args.sport] if args.sport else sorted(LIMITS)
    athletes = load_athletes(sports, args.root)
    if args.pages:
        articles = {a["id"]: json.loads((args.pages / f"{a['id']}.json").read_text(encoding="utf-8"))
                    for _, a in athletes if (args.pages / f"{a['id']}.json").exists()}
    else:
        titles = {a["id"]: title_from_url(a["links"]["wikipedia"]) for _, a in athletes}
        got = fetch_many(sorted(set(titles.values())))
        articles = {i: got[t] for i, t in titles.items() if t in got}
    changes: list[str] = []
    held: list[str] = []
    for path, athlete in athletes:
        wiki = articles.get(athlete["id"])
        if wiki is None:
            continue
        blocks, problems = read(athlete["sport"], wiki["wikitext"])
        url = "https://en.wikipedia.org/wiki/" + urllib.parse.quote(wiki["title"].replace(" ", "_"))
        dashed = dashed_wickets(wiki["wikitext"]) if athlete["sport"] == "cricket" else set()
        new, waiting = refresh_blocks(athlete, blocks, wiki, url, dashed)
        if not blocks and athlete.get("career_stats"):
            waiting = [f"{athlete['name']}: {'; '.join(problems)}"]
        if new and not args.dry_run:
            path.write_text(json.dumps(athlete, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
        changes += new
        held += waiting
    for line in changes:
        print(line)
    for line in held:
        print("HELD " + line)
    print(f"{len(articles)} articles, {len(changes)} changes, {len(held)} held", file=sys.stderr)
    return 10 if changes else 0


def main(argv: list[str]) -> int:
    if argv and argv[0] == "refresh":
        parser = argparse.ArgumentParser(prog="sport_stats.py refresh", description="Refresh career_stats")
        parser.add_argument("--sport", choices=sorted(LIMITS))
        parser.add_argument("--dry-run", action="store_true")
        parser.add_argument("--pages", type=Path, help="folder with saved articles instead of the network")
        parser.add_argument("--root", type=Path, default=ATHLETES, help=argparse.SUPPRESS)
        return refresh(parser.parse_args(argv[1:]))
    sport, titles = argv[0], argv[1:]
    for title, page in fetch_many(titles).items():
        blocks, problems = read(sport, page["wikitext"])
        url = "https://en.wikipedia.org/wiki/" + urllib.parse.quote(page["title"].replace(" ", "_"))
        for block in blocks:
            block.setdefault("as_of", page["timestamp"][:10])
            block |= {"source_url": url, "revid": page["revid"]}
        print(json.dumps({"title": title, "career_stats": blocks, "problems": problems}, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))

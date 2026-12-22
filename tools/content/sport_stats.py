#!/usr/bin/env python3
"""Read `career_stats` (docs/DATA_FORMAT.md 5b) from English Wikipedia articles: the five sports besides soccer.

Usage:
    python3 tools/content/sport_stats.py cricket "Virat Kohli" "Pat Cummins"

`read(sport, wikitext)` returns (blocks, problems). A block has scope, stats, as_of and through when the
article states them; the caller adds source_url and revid, and the revision date where as_of is missing. A value that cannot be read is left out and named
in `problems`; nothing is guessed.
"""
from __future__ import annotations

import json
import re
import sys
import urllib.parse
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from career_stats import _params, fetch_many  # noqa: E402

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
    """'33–19' as '33-19'."""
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


def cricket(p: dict[str, str], problems: list[str]) -> list[dict | None]:
    blocks = []
    as_of = date(p.get("date"))
    for i in range(1, 7):
        head = plain(p.get(f"column{i}")).replace(" ", "").upper()
        scope = {"TEST": "Test", "TESTS": "Test", "ODI": "ODI", "ODIS": "ODI", "T20I": "T20I", "T20IS": "T20I"}.get(
            head.removeprefix("W"))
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
            "forced fumbles": "forced_fumbles", "games played": "games"}


def american_football(p: dict[str, str], problems: list[str]) -> list[dict | None]:
    stats: dict[str, str | None] = {}
    for i in range(1, 16):
        label = plain(p.get(f"stat_label{i}") or p.get(f"statlabel{i}")).lower().replace("-", "–")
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


def main(argv: list[str]) -> None:
    sport, titles = argv[0], argv[1:]
    for title, page in fetch_many(titles).items():
        blocks, problems = read(sport, page["wikitext"])
        url = "https://en.wikipedia.org/wiki/" + urllib.parse.quote(page["title"].replace(" ", "_"))
        for block in blocks:
            block.setdefault("as_of", page["timestamp"][:10])
            block |= {"source_url": url, "revid": page["revid"]}
        print(json.dumps({"title": title, "career_stats": blocks, "problems": problems}, ensure_ascii=False))


if __name__ == "__main__":
    main(sys.argv[1:])

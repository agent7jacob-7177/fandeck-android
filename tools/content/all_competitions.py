#!/usr/bin/env python3
"""Fetch and parse all-competitions career totals from English Wikipedia (task 1253).

Usage:
    python3 tools/content/all_competitions.py fetch content/v1/soccer/pack.json [--top 20]
    python3 tools/content/all_competitions.py parse content/v1/soccer/pack.json [--top 20]

Reuses the wikitext cache and User-Agent from tools/content/career_stats.py.
"""
from __future__ import annotations

import argparse
import datetime
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(Path(__file__).resolve().parent))
import career_stats as cs  # noqa: E402
from wikidata_map import is_senior_team  # noqa: E402

MONTHS = {
    "january": 1, "february": 2, "march": 3, "april": 4,
    "may": 5, "june": 6, "july": 7, "august": 8,
    "september": 9, "october": 10, "november": 11, "december": 12,
}
YOUTH_TEAM_RE = re.compile(r"under-\d+|\bu-?\d{2}\b|\bolympic|\bB$", re.IGNORECASE)
# National rows that are no senior FIFA team: youth, B and Olympic sides, regional selections.
NOT_COUNTRY_RE = re.compile(
    YOUTH_TEAM_RE.pattern + r"|\byouth\b|universiade|\bA['\u2019]|\bfutsal\b|\bbeach\b|^great britain"
    r"|^(catalonia|basque country|galicia|andalusia|brittany|corsica|occitania|canary islands|community of madrid)\b",
    re.IGNORECASE)
CARD_STAT_KINDS = {"club", "national"}
LOAN_MARKS = re.compile(r"^→\s*|\s*\(loan\)$")  # how Wikipedia tables mark a loan
CAREER_TOTAL_LABELS = {"career total", "career totals", "total career"}


# ---------------------------------------------------------------------------
# Wikitext cleaning & date parsing
# ---------------------------------------------------------------------------


def _strip_balanced_templates(text: str) -> str:
    """Remove {{...}} templates, including nested ones."""
    out: list[str] = []
    depth = 0
    i = 0
    while i < len(text):
        if text.startswith("{{", i):
            depth += 1
            i += 2
        elif text.startswith("}}", i) and depth > 0:
            depth -= 1
            i += 2
        elif depth == 0:
            out.append(text[i])
            i += 1
        else:
            i += 1
    return "".join(out)


def _clean_cell(value: str) -> str:
    """Strip refs, comments, templates, HTML tags, and unwrap [[wikilinks]]."""
    v = re.sub(r"<!--.*?-->", "", value, flags=re.S)
    v = re.sub(r"<ref\b[^>]*>.*?</ref>", "", v, flags=re.S | re.I)
    v = re.sub(r"<ref\b[^>]*/\s*>", "", v, flags=re.I)
    v = _strip_balanced_templates(v)
    v = re.sub(r"\[\[(?:[^\]|]*\|)?([^\]]*)\]\]", r"\1", v)
    v = re.sub(r"<[^>]+>", "", v)
    return re.sub(r"\s+", " ", v).strip()


def _parse_int(value: str | None) -> int | None:
    """Parse a plain integer cell (allowing comma thousands separators); None otherwise."""
    if value is None:
        return None
    cleaned = _clean_cell(value).replace(",", "").strip()
    return int(cleaned) if re.fullmatch(r"\d+", cleaned) else None


def _parse_date_text(text: str) -> str | None:
    """Parse 'D Month YYYY', 'Month D, YYYY', or 'YYYY-MM-DD' into ISO YYYY-MM-DD."""
    m = re.search(r"\b(\d{4})-(\d{2})-(\d{2})\b", text)
    if m:
        try:
            return datetime.date(int(m.group(1)), int(m.group(2)), int(m.group(3))).isoformat()
        except ValueError:
            return None
    m = re.search(r"\b(\d{1,2})\s+([A-Za-z]+)\s+(\d{4})\b", text)
    if m and m.group(2).lower() in MONTHS:
        try:
            return datetime.date(int(m.group(3)), MONTHS[m.group(2).lower()], int(m.group(1))).isoformat()
        except ValueError:
            return None
    m = re.search(r"\b([A-Za-z]+)\s+(\d{1,2}),\s*(\d{4})\b", text)
    if m and m.group(1).lower() in MONTHS:
        try:
            return datetime.date(int(m.group(3)), MONTHS[m.group(1).lower()], int(m.group(2))).isoformat()
        except ValueError:
            return None
    return None


def _extract_as_of_dates(text: str) -> list[str]:
    """Find ISO dates in {{updated|...}} templates or 'As of ...' lines."""
    dates: list[str] = []
    for m in re.finditer(r"\{\{\s*updated\s*\|([^}]+)\}\}", text, re.I):
        d = _parse_date_text(m.group(1))
        if d:
            dates.append(d)
    for m in re.finditer(r"\bAs of\b[^\n.<]*", text, re.I):
        d = _parse_date_text(m.group(0))
        if d:
            dates.append(d)
    return dates


# ---------------------------------------------------------------------------
# Wikitext section & table parsing
# ---------------------------------------------------------------------------


def _career_statistics_section(wikitext: str) -> str | None:
    """Return the '== Career statistics ==' section text, or None if absent."""
    m = re.search(r"^==\s*Career statistics\s*==\s*$", wikitext, re.M | re.I)
    if not m:
        return None
    rest = wikitext[m.end():]
    nxt = re.search(r"^==[^=]", rest, re.M)
    return rest[:nxt.start()] if nxt else rest


def _split_subsections(section: str) -> list[tuple[str, str]]:
    """Split a level-2 section into [(heading_lower, body), ...]."""
    headings = list(re.finditer(r"^===\s*(.*?)\s*===\s*$", section, re.M))
    if not headings:
        return [("", section)]
    parts: list[tuple[str, str]] = []
    if headings[0].start() > 0:
        parts.append(("", section[:headings[0].start()]))
    for idx, hm in enumerate(headings):
        end = headings[idx + 1].start() if idx + 1 < len(headings) else len(section)
        parts.append((hm.group(1).strip().lower(), section[hm.end():end]))
    return parts


def _extract_tables(text: str) -> list[str]:
    """Return all top-level {| ... |} wikitable blocks in text."""
    tables: list[str] = []
    i = 0
    while i < len(text):
        pos = text.find("{|", i)
        if pos == -1:
            break
        depth = 1
        j = pos + 2
        while j < len(text) and depth > 0:
            if text.startswith("{|", j):
                depth += 1
                j += 2
            elif text.startswith("|}", j):
                depth -= 1
                j += 2
            else:
                j += 1
        if depth == 0:
            tables.append(text[pos:j])
            i = j
        else:
            break
    return tables


def _split_outside_markup(line: str, delimiters: tuple[str, ...]) -> list[str]:
    """Split a table line on `delimiters` only when outside [[...]], {{...}}, and <...>."""
    parts: list[str] = []
    cur: list[str] = []
    bracket_depth = 0
    brace_depth = 0
    in_tag = False
    i = 0
    while i < len(line):
        two = line[i:i + 2]
        ch = line[i]
        if two in ("[[", "{{"):
            if two == "[[":
                bracket_depth += 1
            else:
                brace_depth += 1
            cur.append(two)
            i += 2
            continue
        if two == "]]" and bracket_depth > 0:
            bracket_depth -= 1
            cur.append(two)
            i += 2
            continue
        if two == "}}" and brace_depth > 0:
            brace_depth -= 1
            cur.append(two)
            i += 2
            continue
        if bracket_depth == 0 and brace_depth == 0:
            if ch == "<":
                in_tag = True
            elif ch == ">" and in_tag:
                in_tag = False
            elif not in_tag:
                matched = next((d for d in delimiters if line.startswith(d, i)), None)
                if matched:
                    parts.append("".join(cur))
                    cur = []
                    i += len(matched)
                    continue
        cur.append(ch)
        i += 1
    parts.append("".join(cur))
    return parts


def _split_attr_content(cell_raw: str) -> tuple[str, str]:
    """Split a cell's optional `attr|content` on the first single `|` outside markup."""
    bracket_depth = 0
    brace_depth = 0
    in_tag = False
    in_quote = False
    i = 0
    while i < len(cell_raw):
        two = cell_raw[i:i + 2]
        ch = cell_raw[i]
        if two in ("[[", "{{"):
            if two == "[[":
                bracket_depth += 1
            else:
                brace_depth += 1
            i += 2
            continue
        if two == "]]" and bracket_depth > 0:
            bracket_depth -= 1
            i += 2
            continue
        if two == "}}" and brace_depth > 0:
            brace_depth -= 1
            i += 2
            continue
        if bracket_depth == 0 and brace_depth == 0:
            if ch == "<":
                in_tag = True
            elif ch == ">" and in_tag:
                in_tag = False
            elif not in_tag:
                if ch == '"':
                    in_quote = not in_quote
                elif ch == "|" and not in_quote:
                    return cell_raw[:i].strip(), cell_raw[i + 1:].strip()
        i += 1
    return "", cell_raw.strip()


def _parse_rows(table_text: str) -> list[dict]:
    """Parse a wikitable into rows with `raw` text and parsed `cells`."""
    lines = table_text.splitlines()
    raw_rows: list[list[str]] = []
    cur_lines: list[str] = []
    started = False
    for line in lines:
        s = line.strip()
        if not started:
            if s.startswith("{|"):
                started = True
            continue
        if s.startswith("|}"):
            break
        if s.startswith("|+"):
            continue
        if s.startswith("|-"):
            if cur_lines:
                raw_rows.append(cur_lines)
                cur_lines = []
            continue
        cur_lines.append(line)
    if cur_lines:
        raw_rows.append(cur_lines)

    parsed_rows: list[dict] = []
    for rlines in raw_rows:
        cells: list[dict] = []
        for line in rlines:
            s = line.lstrip()
            if s.startswith("!"):
                is_hdr = True
                chunks = _split_outside_markup(s[1:], ("!!", "||"))
                for chunk in chunks:
                    attrs, content = _split_attr_content(chunk)
                    cells.append({"header": is_hdr, "attrs": attrs, "content": content})
            elif s.startswith("|"):
                is_hdr = False
                chunks = _split_outside_markup(s[1:], ("||",))
                for chunk in chunks:
                    attrs, content = _split_attr_content(chunk)
                    cells.append({"header": is_hdr, "attrs": attrs, "content": content})
            elif cells:
                cells[-1]["content"] = (cells[-1]["content"] + " " + s).strip()
        if cells:
            parsed_rows.append({"raw": "\n".join(rlines).strip(), "cells": cells})
    return parsed_rows


def _header_trailing_non_stat_cols(rows: list[dict]) -> int | None:
    """Verify the table has Apps & Goals headers and return trailing columns after the last Goals."""
    for row in rows[:4]:
        labels = [_clean_cell(c["content"]).lower() for c in row["cells"]]
        if any(l in ("apps", "app") for l in labels) and "goals" in labels:
            last_goals = max(i for i, l in enumerate(labels) if l == "goals")
            if last_goals >= 1 and labels[last_goals - 1] in ("apps", "app"):
                return len(labels) - 1 - last_goals
    return None


def _extract_apps_goals(cells: list[dict], trailing: int) -> tuple[int | None, int | None]:
    """Read (appearances, goals) from a total row given trailing non-stat columns."""
    end = len(cells) - trailing
    if end < 3:
        return None, None
    apps = _parse_int(cells[end - 2]["content"])
    goals = _parse_int(cells[end - 1]["content"])
    return apps, goals


def _league_pair(cells: list[dict], state_league: bool = False) -> tuple[int | None, int | None]:
    """(appearances, goals) of the League columns: the first two numbers side by side in a row.

    A bare season ("2015") in front of them is not a number of games. With `state_league` (Brazil) the next
    two columns are the state championship, which infoboxes count as league matches too; a dash adds nothing.
    """
    values = [_parse_int(c["content"]) for c in cells]
    for i, (apps, goals) in enumerate(zip(values, values[1:])):
        if apps is not None and goals is not None and not (i < 2 and apps >= 1850):
            state = values[i + 2:i + 4] if state_league else []
            if len(state) == 2 and None not in state:
                return apps + state[0], goals + state[1]
            return apps, goals
    return None, None


def _has_state_league(rows: list[dict]) -> bool:
    """Whether the column right after League is the (Brazilian) state championship."""
    for row in rows[:3]:
        labels = [_clean_cell(c["content"]).lower() for c in row["cells"]]
        if "league" in labels:
            after = labels[labels.index("league") + 1:]
            return bool(after) and "state" in after[0]
    return False


def _minus(value: int | None, part: int | None) -> int | None:
    return value - part if value is not None and part is not None else None


# ---------------------------------------------------------------------------
# Club & international parsers
# ---------------------------------------------------------------------------


def _reserve_totals(rows: list[dict], trailing: int, state: bool = False) -> tuple[int | None, int | None, int | None, int | None]:
    """(appearances, goals, league appearances, league goals) of the club table's reserve-team season rows.

    Wikipedia's "Career total" includes reserve sides (Barcelona B, Monaco II); published career totals do
    not. A club cell covers `rowspan` rows. Its own "Total" header row is skipped, the season rows add up.
    None for a number that can't be read.
    """
    sums: list[int | None] = [0, 0, 0, 0]
    left = 0
    for row in rows:
        first = row["cells"][0]
        if left == 0:
            if first["header"] or is_senior_team(_clean_cell(first["content"])):
                continue
            span = re.search(r"rowspan\s*=\s*\"?(\d+)", first["attrs"], re.I)
            left = int(span.group(1)) if span else 1
        left -= 1
        if first["header"]:
            continue
        values = (*_extract_apps_goals(row["cells"], trailing), *_league_pair(row["cells"], state))
        sums = [a + b if a is not None and b is not None else None for a, b in zip(sums, values)]
    return sums[0], sums[1], sums[2], sums[3]


def _parse_club_tables(tables: list[str]) -> dict | None:
    """The 'Career total' row less the reserve-team rows: {apps, goals, league_apps, league_goals, raw}, or None."""
    for table in tables:
        rows = _parse_rows(table)
        trailing = _header_trailing_non_stat_cols(rows)
        if trailing is None:
            continue
        for row in rows:
            first_label = _clean_cell(row["cells"][0]["content"]).lower()
            if first_label in CAREER_TOTAL_LABELS:
                apps, goals = _extract_apps_goals(row["cells"], trailing)
                state = _has_state_league(rows)
                league_apps, league_goals = _league_pair(row["cells"][1:], state)
                r_apps, r_goals, r_league_apps, r_league_goals = _reserve_totals(rows, trailing, state)
                if goals is None or r_goals is None:
                    return None
                return {"apps": _minus(apps, r_apps), "goals": goals - r_goals,
                        "league_apps": _minus(league_apps, r_league_apps),
                        "league_goals": _minus(league_goals, r_league_goals), "raw": row["raw"]}
    return None


def club_spell(wikitext: str, club: str) -> dict | None:
    """The career table's "Total" row of `club` (its article title): league and all-competitions numbers.

    {"apps", "goals", "all_apps", "all_goals", "as_of"}; None unless the club has exactly one block of season
    rows with a readable total. Two spells at one club are two blocks, so they give None as well, also when
    the table links only one of them.
    """
    section = _career_statistics_section(wikitext) or ""
    texts = [body for heading, body in _split_subsections(section) if heading in ("club", "club career", "club statistics")]
    dates = _extract_as_of_dates("\n".join(texts))
    for table in (t for text in texts for t in _extract_tables(text)):
        rows = _parse_rows(table)
        trailing = _header_trailing_non_stat_cols(rows)
        if trailing is None:
            continue
        links = [cs._link(row["cells"][0]["content"]) for row in rows]
        labels = [LOAN_MARKS.sub("", _clean_cell(row["cells"][0]["content"])).lower() for row in rows]
        named = {labels[i] for i, link in enumerate(links) if link == club}
        blocks = [i for i, link in enumerate(links) if link == club or (link is None and labels[i] in named)]
        if len(blocks) != 1:
            return None
        span = re.search(r"rowspan\s*=\s*\"?(\d+)", rows[blocks[0]]["cells"][0]["attrs"], re.I)
        block = rows[blocks[0]:blocks[0] + int(span.group(1))] if span else []
        total = next((r["cells"] for r in block if _clean_cell(r["cells"][0]["content"]).lower() == "total"), None)
        if total is None:
            return None
        apps, goals = _league_pair(total[1:], _has_state_league(rows))
        all_apps, all_goals = _extract_apps_goals(total, trailing)
        if None in (apps, goals, all_apps, all_goals):
            return None
        return {"apps": apps, "goals": goals, "all_apps": all_apps, "all_goals": all_goals,
                "as_of": max(dates) if dates else None}
    return None


def _country(table: dict | None, infobox: dict | None) -> dict | None:
    """The country numbers: the table's when the infobox agrees, else the infobox's.

    A table can lag behind, or hold a second team in the next columns (Spain and Catalonia). Numbers the
    infobox does not know at all are not used.
    """
    if table is None or infobox is None or table["apps"] is None:
        return infobox if table is None else table
    if abs(table["apps"] - infobox["apps"]) <= 3 and abs(table["goals"] - infobox["goals"]) <= 2:
        return table
    return infobox if infobox["apps"] else None


def _infobox_country(wikitext: str) -> dict | None:
    """Senior caps and goals from the infobox, for an article without an international table.

    0 and 0 when the infobox lists no senior national team; None when its numbers can't be read.
    """
    if cs._infobox(wikitext) is None:
        return None
    rows = [r for r in cs.parse_infobox(wikitext)["national"] if r["team"] and not NOT_COUNTRY_RE.search(r["team"])]
    if any(r["apps"] is None or r["goals"] is None for r in rows):
        return None
    return {"apps": sum(r["apps"] for r in rows), "goals": sum(r["goals"] for r in rows),
            "raw": "; ".join(f"infobox {r['years']} {r['team']} {r['apps']}/{r['goals']}" for r in rows)}


def _parse_international_tables(tables: list[str]) -> dict | None:
    """Find the senior international total row(s) and return {apps, goals, raw} or None."""
    for table in tables:
        rows = _parse_rows(table)
        trailing = _header_trailing_non_stat_cols(rows)
        if trailing is None:
            continue
        current_team = ""
        senior_totals: list[tuple[int | None, int, str]] = []
        any_youth = False
        for row in rows:
            first_label = _clean_cell(row["cells"][0]["content"]).lower()
            if first_label == "total":
                apps, goals = _extract_apps_goals(row["cells"], trailing)
                if goals is None:
                    continue
                if current_team and YOUTH_TEAM_RE.search(current_team):
                    any_youth = True
                else:
                    senior_totals.append((apps, goals, row["raw"]))
                continue
            if first_label == "career total":
                # Career total in a multi-team table includes youth teams; skip when team totals exist.
                if not senior_totals and not any_youth:
                    apps, goals = _extract_apps_goals(row["cells"], trailing)
                    if goals is not None:
                        senior_totals.append((apps, goals, row["raw"]))
                continue
            # Track the team label when a non-header data row introduces a team cell (often rowspan).
            if not row["cells"][0]["header"]:
                candidate = _clean_cell(row["cells"][0]["content"])
                if candidate and not re.fullmatch(r"\d{4}.*", candidate) and not re.fullmatch(r"[\d,]+", candidate):
                    current_team = candidate
        if senior_totals:
            total_goals = sum(g for _, g, _ in senior_totals)
            apps_vals = [a for a, _, _ in senior_totals]
            total_apps = sum(apps_vals) if all(a is not None for a in apps_vals) else None
            raw = "\n---\n".join(r for _, _, r in senior_totals)
            return {"apps": total_apps, "goals": total_goals, "raw": raw}
    return None


def parse_career_stats(
    wikitext: str,
    source_url: str,
    revid: int,
    fetch_date: str | None = None,
) -> dict | None:
    """Parse club career-total + senior international total from Wikipedia wikitext.

    Returns a dict with goals, optional appearances, as_of, source_url, revid, and raw row text,
    or None if either the club career-total row or the international total row is missing.
    """
    section = _career_statistics_section(wikitext)
    if section is None:
        return None

    club_texts: list[str] = []
    intl_texts: list[str] = []
    for heading, body in _split_subsections(section):
        if heading in ("club", "club career", "club statistics"):
            club_texts.append(body)
        elif heading in ("international", "international career", "international statistics"):
            intl_texts.append(body)

    if not club_texts:
        return None

    club_tables = [t for txt in club_texts for t in _extract_tables(txt)]
    intl_tables = [t for txt in intl_texts for t in _extract_tables(txt)]
    club = _parse_club_tables(club_tables)
    intl = _country(_parse_international_tables(intl_tables), _infobox_country(wikitext))
    if club is None or intl is None:
        return None

    as_of_dates = _extract_as_of_dates("\n".join(club_texts + intl_texts))
    if as_of_dates:
        as_of = max(as_of_dates)
    else:
        as_of = fetch_date or datetime.date.today().isoformat()

    url_base = source_url.split("#", 1)[0]
    out: dict = {
        "goals": club["goals"] + intl["goals"],
        "as_of": as_of,
        "source_url": f"{url_base}#Career_statistics",
        "revid": revid,
        "club_goals": club["goals"],
        "club_apps": club["apps"],
        "international_goals": intl["goals"],
        "international_apps": intl["apps"],
        "club_row": club["raw"],
        "international_row": intl["raw"],
    }
    if club["apps"] is not None and intl["apps"] is not None:
        out["appearances"] = club["apps"] + intl["apps"]
    parts = {"league_goals": club["league_goals"], "league_appearances": club["league_apps"],
             "country_goals": intl["goals"], "country_appearances": intl["apps"]}
    if ("appearances" in out and all(v is not None and v >= 0 for v in parts.values())
            and club["goals"] >= parts["league_goals"] and club["apps"] >= parts["league_appearances"]):
        out.update(parts)
    return out


# An older table that also has fewer matches than the infobox was not kept up to date.
MAX_TABLE_AGE_DAYS = 200


def missing_seasons(parsed: dict, wikitext: str, known_league: int = 0) -> str | None:
    """Why the career table looks incomplete, or None.

    Some tables lack whole seasons or clubs, so their total is too low. The infobox lists the league matches
    and goals of every club: a table that differs by more than 5% (or 3) is not used, unless it covers
    `known_league`, the league matches of a reviewed card (an infobox can be wrong too).
    """
    if "league_appearances" not in parsed:
        return "no league and country split"
    rows = [c for c in cs.parse_infobox(wikitext)["clubs"]
            if is_senior_team(c["team"]) and is_senior_team(c["link"] or "")]
    infobox = sum(c["apps"] or 0 for c in rows)
    goals = sum(c["goals"] or 0 for c in rows)
    league = parsed["league_appearances"]
    if known_league and known_league - 1 <= league <= 1.05 * known_league + 3:  # a table's sum can be one match off
        return None
    if abs(league - infobox) > max(3, 0.05 * infobox):
        return f"table has {league} league matches, infobox {infobox}"
    if abs(parsed["league_goals"] - goals) > max(3, 0.05 * goals):
        return f"table has {parsed['league_goals']} league goals, infobox {goals}"
    age = (datetime.date.today() - datetime.date.fromisoformat(parsed["as_of"])).days
    if age > MAX_TABLE_AGE_DAYS and league < infobox:
        return f"table is from {parsed['as_of']} and has {league} league matches, infobox {infobox}"
    return None


# The keys an athlete's `all_competitions` block carries (DATA_FORMAT section 4).
BLOCK_KEYS = ("goals", "appearances", "league_goals", "league_appearances", "country_goals", "country_appearances",
              "as_of", "source_url", "revid")

NUMBER_KEYS = BLOCK_KEYS[:6]


def block(parsed: dict) -> dict:
    """The `all_competitions` block of a parsed article."""
    return {k: parsed[k] for k in BLOCK_KEYS if k in parsed}


# ---------------------------------------------------------------------------
# Pack selection & cache reading
# ---------------------------------------------------------------------------


def card_goals(athlete: dict) -> int:
    """Sum senior club + national goals as the card counts them."""
    return sum(
        (t.get("stats") or {}).get("goals") or 0
        for t in athlete.get("teams", [])
        if t.get("kind") in CARD_STAT_KINDS and is_senior_team(t.get("team_name", ""))
    )


def card_league_appearances(athlete: dict) -> int:
    """League matches of the card's club spells."""
    return sum((t.get("stats") or {}).get("appearances") or 0 for t in athlete.get("teams", [])
               if t.get("kind") == "club" and is_senior_team(t.get("team_name", "")))


def select_athletes(pack: dict, top: int | None = None) -> list[dict]:
    """Return pack athletes sorted by card goals descending, optionally capped at `top`."""
    athletes = list(pack.get("athletes", []))
    athletes.sort(key=lambda a: (-card_goals(a), a.get("name", "")))
    return athletes[:top] if top is not None else athletes


def cache_path_for(title: str) -> Path:
    """Path inside career_stats.CACHE for a Wikipedia article title."""
    return cs.CACHE / (re.sub(r"[^A-Za-z0-9_.-]", "_", title) + ".json")


def read_cached_wikitext(title: str) -> tuple[dict, str] | None:
    """Read cached {title, revid, timestamp, wikitext} and its fetch date (UTC mtime date)."""
    path = cache_path_for(title)
    if not path.exists():
        return None
    data = json.loads(path.read_text(encoding="utf-8"))
    mtime_date = datetime.datetime.fromtimestamp(path.stat().st_mtime, tz=datetime.timezone.utc).date().isoformat()
    return data, mtime_date


# ---------------------------------------------------------------------------
# CLI
# ---------------------------------------------------------------------------


def main(argv: list[str] | None = None) -> None:
    parser = argparse.ArgumentParser(description="Fetch and parse all-competitions career totals")
    parser.add_argument("command", choices=("fetch", "parse"))
    parser.add_argument("pack", help="Path to pack.json (relative to repo root or absolute)")
    parser.add_argument("--top", type=int, default=None, help="Limit to top N scorers by card goals")
    args = parser.parse_args(argv)

    pack_path = Path(args.pack)
    if not pack_path.is_absolute():
        pack_path = ROOT / pack_path
    pack = json.loads(pack_path.read_text(encoding="utf-8"))
    athletes = select_athletes(pack, args.top)

    if args.command == "fetch":
        fetched = 0
        for ath in athletes:
            url = (ath.get("links") or {}).get("wikipedia")
            if not url:
                print(f"no wikipedia link: {ath['id']} ({ath.get('name')})", file=sys.stderr)
                continue
            cs.fetch_wikitext(cs.title_from_url(url))
            fetched += 1
        print(f"cached {fetched} pages in {cs.CACHE}")
        return

    out: dict[str, dict] = {}
    for ath in athletes:
        url = (ath.get("links") or {}).get("wikipedia")
        if not url:
            print(f"no wikipedia link: {ath['id']} ({ath.get('name')})", file=sys.stderr)
            continue
        cached = read_cached_wikitext(cs.title_from_url(url))
        if cached is None:
            print(f"not cached (run fetch first): {ath['id']} ({ath.get('name')})", file=sys.stderr)
            continue
        w, fetch_date = cached
        parsed = parse_career_stats(w["wikitext"], url, w["revid"], fetch_date=fetch_date)
        if parsed is None:
            print(f"no readable career-total/international row: {ath['id']} ({ath.get('name')})", file=sys.stderr)
            continue
        out[ath["id"]] = {"name": ath["name"], **parsed}
    print(json.dumps(out, indent=2, ensure_ascii=False))


if __name__ == "__main__":
    main()

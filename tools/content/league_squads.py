#!/usr/bin/env python3
"""Build and check content/lists/<league>.csv: club squad rosters for a given league.

Source: English Wikipedia individual club season pages. Each club's first-team
squad is parsed from whichever format the page uses (wiki table, {{fb si player}},
or {{Fs player}}). Player names are resolved to Wikidata QIDs via
pageprops.wikibase_item (50 titles per call, redirects followed).

    python3 tools/content/league_squads.py build --league mls
    python3 tools/content/league_squads.py build --league epl
    python3 tools/content/league_squads.py build --league laliga
    python3 tools/content/league_squads.py build --league bundesliga
    python3 tools/content/league_squads.py check --league mls
    python3 tools/content/league_squads.py check --league mls --offline

The parsing and checking functions take plain data so tests run without network.
"""
from __future__ import annotations

import argparse
import csv
import json
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from collections import Counter
from pathlib import Path

BASE = Path(__file__).resolve().parents[2]
WP_API = "https://en.wikipedia.org/w/api.php"
WD_API = "https://www.wikidata.org/w/api.php"
UA = "FanDeck-content/1.0 (https://github.com/agent7jacob-7177/fandeck-android)"
BATCH = 50

# ---------------------------------------------------------------------------
# League definitions
# ---------------------------------------------------------------------------

LEAGUES: dict[str, dict] = {
    "mls": {
        "season_page": "2026 Major League Soccer season",
        "clubs": [
            "Atlanta United FC",
            "Austin FC",
            "CF Montr\u00e9al",
            "Charlotte FC",
            "Chicago Fire FC",
            "Colorado Rapids",
            "Columbus Crew",
            "D.C. United",
            "FC Cincinnati",
            "FC Dallas",
            "Houston Dynamo FC",
            "Inter Miami CF",
            "LA Galaxy",
            "Los Angeles FC",
            "Minnesota United FC",
            "Nashville SC",
            "New England Revolution",
            "New York City FC",
            "New York Red Bulls",
            "Orlando City SC",
            "Philadelphia Union",
            "Portland Timbers",
            "Real Salt Lake",
            "San Diego FC",
            "San Jose Earthquakes",
            "Seattle Sounders FC",
            "Sporting Kansas City",
            "St. Louis City SC",
            "Toronto FC",
            "Vancouver Whitecaps FC",
        ],
        "expected_clubs": 30,
        "squad_size_range": (18, 40),
    },
    "epl": {
        "season_page": "2025\u201326 Premier League",
        "clubs": [
            "Arsenal F.C.",
            "Aston Villa",
            "Bournemouth",
            "Brentford F.C.",
            "Brighton & Hove Albion",
            "Chelsea F.C.",
            "Crystal Palace",
            "Everton F.C.",
            "Fulham F.C.",
            "Liverpool F.C.",
            "Luton Town",
            "Manchester City",
            "Manchester United",
            "Newcastle United",
            "Nottingham Forest",
            "Sheffield United",
            "Tottenham Hotspur",
            "West Ham United",
            "Wolverhampton Wanderers",
            "Burnley",
        ],
        "expected_clubs": 20,
        "squad_size_range": (18, 40),
    },
    "laliga": {
        "season_page": "2025\u201326 La Liga",
        "clubs": [
            "Athletic Bilbao",
            "Atl\u00e9tico Madrid",
            "Barcelona",
            "Celta Vigo",
            "Deportivo Alav\u00e9s",
            "Espanyol",
            "Getafe",
            "Girona",
            "Las Palmas",
            "M\u00e1laga",
            "Osasuna",
            "Real Betis",
            "Real Madrid",
            "Real Sociedad",
            "Sevilla",
            "Valencia",
            "Valladolid",
            "Villarreal",
            "Zaragoza",
            "Levante",
        ],
        "expected_clubs": 20,
        "squad_size_range": (18, 40),
    },
    "bundesliga": {
        "season_page": "2025\u201326 Bundesliga",
        "clubs": [
            "Bayern Munich",
            "Bayer Leverkusen",
            "Borussia Dortmund",
            "Borussia M\u00f6nchengladbach",
            "RB Leipzig",
            "SC Freiburg",
            "Eintracht Frankfurt",
            "VfL Wolfsburg",
            "Union Berlin",
            "FSV Mainz 05",
            "Werder Bremen",
            "VfB Stuttgart",
            "TSG Hoffenheim",
            "FC Augsburg",
            "FC St. Pauli",
            "Holstein Kiel",
            "VfL Bochum",
            "Heidenheim",
        ],
        "expected_clubs": 18,
        "squad_size_range": (18, 40),
    },
}

# Club name -> Wikipedia season page title mapping
def _club_page_title(club: str, league: str) -> str:
    """Return the Wikipedia season page title for a club in a given league."""
    season_prefix = {
        "mls": "2026",
        "epl": "2026\u201327",
        "laliga": "2026\u201327",
        "bundesliga": "2026\u201327",
    }
    season = season_prefix[league]
    name = club.strip()
    wiki_patterns = {
        "Arsenal F.C.": "Arsenal F.C.",
        "Aston Villa": "Aston Villa F.C.",
        "Bournemouth": "AFC Bournemouth",
        "Brentford F.C.": "Brentford F.C.",
        "Brighton & Hove Albion": "Brighton & Hove Albion F.C.",
        "Chelsea F.C.": "Chelsea F.C.",
        "Crystal Palace": "Crystal Palace F.C.",
        "Everton F.C.": "Everton F.C.",
        "Fulham F.C.": "Fulham F.C.",
        "Liverpool F.C.": "Liverpool F.C.",
        "Manchester City": "Manchester City F.C.",
        "Manchester United": "Manchester United F.C.",
        "Newcastle United": "Newcastle United F.C.",
        "Tottenham Hotspur": "Tottenham Hotspur F.C.",
        "West Ham United": "West Ham United F.C.",
        "Wolverhampton Wanderers": "Wolverhampton Wanderers F.C.",
        "Barcelona": "FC Barcelona",
        "Real Madrid": "Real Madrid CF",
        "Bayern Munich": "FC Bayern Munich",
        "Borussia Dortmund": "Borussia Dortmund",
        "Bayer Leverkusen": "Bayer 04 Leverkusen",
        "Athletic Bilbao": "Athletic Bilbao",
        "Atl\u00e9tico Madrid": "Atl\u00e9tico Madrid",
        "Sevilla": "Sevilla FC",
        "Real Betis": "Real Betis Balompi\u00e9",
    }
    wiki_name = wiki_patterns.get(name, name)
    # Special cases: clubs whose squad data is on the main club page, not a season page
    main_page_clubs = {
        "Portland Timbers": "Portland Timbers",
    }
    if name in main_page_clubs:
        return main_page_clubs[name]
    return f"{season} {wiki_name} season"


COLUMNS = [
    "qid",
    "name",
    "group",
    "gender",
    "note",
    "team",
    "squad_number",
    "position",
    "club",
    "enwiki",
]
POSITIONS = {"GK", "DF", "MF", "FW"}
HUMAN = "Q5"
FOOTBALLER = "Q937857"  # association football player (P106)
FOOTBALL = "Q2736"  # association football (P641)
QID_RE = re.compile(r"^Q[1-9][0-9]*$")


# ---------------------------------------------------------------------------
# Network helpers
# ---------------------------------------------------------------------------


def _get(url: str, params: dict) -> dict:
    q = urllib.parse.urlencode({**params, "format": "json", "formatversion": "2", "maxlag": "5"})
    for attempt in range(4):
        req = urllib.request.Request(f"{url}?{q}", headers={"User-Agent": UA})
        try:
            with urllib.request.urlopen(req, timeout=60) as r:
                data = json.load(r)
            if data.get("error", {}).get("code") == "maxlag":
                time.sleep(5)
                continue
            time.sleep(0.5)  # polite: serial requests with a pause
            return data
        except urllib.error.HTTPError as e:
            if e.code in (429, 503) and attempt < 3:
                time.sleep(int(e.headers.get("Retry-After") or 5))
                continue
            raise
    raise RuntimeError(f"gave up on {url}")


def fetch_wikitext(page: str) -> str:
    """Fetch the wikitext of a Wikipedia page."""
    return _get(WP_API, {"action": "parse", "page": page, "prop": "wikitext", "redirects": "1"})[
        "parse"
    ]["wikitext"]


def resolve_titles(titles: list[str], get=_get) -> dict[str, str]:
    """enwiki title -> QID via pageprops.wikibase_item (redirects and normalisation followed)."""
    out: dict[str, str] = {}
    uniq = list(dict.fromkeys(t for t in titles if t))
    for i in range(0, len(uniq), BATCH):
        chunk = uniq[i : i + BATCH]
        q = get(
            WP_API,
            {
                "action": "query",
                "prop": "pageprops",
                "ppprop": "wikibase_item",
                "redirects": "1",
                "titles": "|".join(chunk),
            },
        )["query"]
        alias = {}
        for n in q.get("normalized", []):
            alias[n["from"]] = n["to"]
        redirects = {r["from"]: r["to"] for r in q.get("redirects", [])}
        qid_by_title = {
            p["title"]: p.get("pageprops", {}).get("wikibase_item", "")
            for p in q.get("pages", [])
            if not p.get("missing")
        }
        for t in chunk:
            final = alias.get(t, t)
            final = redirects.get(final, final)
            if qid_by_title.get(final):
                out[t] = qid_by_title[final]
    return out


def fetch_entities(qids: list[str], get=_get) -> dict[str, dict]:
    """Claims needed by the check (P31, P106, P641) and the enwiki sitelink, 50 ids per call."""
    out = {}
    uniq = list(dict.fromkeys(qids))
    for i in range(0, len(uniq), BATCH):
        chunk = uniq[i : i + BATCH]
        ents = get(
            WD_API,
            {
                "action": "wbgetentities",
                "ids": "|".join(chunk),
                "props": "claims|sitelinks",
                "sitefilter": "enwiki",
            },
        )["entities"]
        for qid, e in ents.items():
            claims = e.get("claims", {})
            out[qid] = {
                prop: sorted(
                    {
                        c["mainsnak"].get("datavalue", {}).get("value", {}).get("id", "")
                        for c in claims.get(prop, [])
                        if c.get("rank") != "deprecated"
                    }
                    - {""}
                )
                for prop in ("P31", "P106", "P641")
            }
            out[qid]["enwiki"] = e.get("sitelinks", {}).get("enwiki", {}).get("title", "")
    return out


# ---------------------------------------------------------------------------
# Parsing functions
# ---------------------------------------------------------------------------


def _normalize_position(pos_raw: str) -> str:
    """Normalise a position string to GK/DF/MF/FW."""
    pos = pos_raw.strip().upper()
    if pos.startswith("GK") or "GOALKEEPER" in pos:
        return "GK"
    if pos.startswith("DF") or "DEFENDER" in pos or "CB" in pos or "LB" in pos or "RB" in pos:
        return "DF"
    if pos.startswith("MF") or "MIDFIELDER" in pos or "AM" in pos or "DM" in pos or "CM" in pos:
        return "MF"
    if pos.startswith("FW") or "FORWARD" in pos or "ST" in pos or "WINGER" in pos or "STR" in pos:
        return "FW"
    if pos.startswith("G"):
        return "GK"
    if pos.startswith("D"):
        return "DF"
    if pos.startswith("M"):
        return "MF"
    if pos.startswith("F") or pos.startswith("S"):
        return "FW"
    return pos_raw.strip()


def _extract_player_name_from_wikilink(text: str) -> tuple[str, str]:
    """Extract (display_name, enwiki_title) from text that starts with a wikilink.

    The text is expected to start with a wikilink like:
    - Lucas Hoyos]]  (bare title, no display)
    - Matthew Edwards (soccer)|Matthew Edwards]]  (title|display)
    - [[Lucas Hoyos]]  (with [[ prefix)
    - [[Lucas Hoyos|Display]]  (with [[ prefix and display)
    - {{sortname|First|Last}}  (sortname template)
    - {{sort name|First|Last}}  (sort name template with space)

    Returns (display_name, enwiki_title).
    """
    # Strip leading [[ if present
    if text.startswith("[["):
        text = text[2:]

    # Try {{sort name|First|Last}} or {{sortname|First|Last}}
    m = re.match(r"\{\{sort(?:\s+)?name\s*\|\s*([^\|}]+)\s*\|\s*([^\|}]+)\}\}", text)
    if m:
        first = m.group(1).strip()
        last = m.group(2).strip()
        name = f"{first} {last}"
        return name, name

    # Try [[Link|Display]] or [[Link]] (without [[ prefix)
    m = re.match(r"([^\]|]+)(?:\|([^]]+))?\]\]", text)
    if m:
        enwiki = m.group(1).strip()
        name = (m.group(2) or enwiki).strip()
        return name, enwiki

    return "", ""


def _extract_position_from_rest(rest: str) -> str:
    """Extract position (GK/DF/MF/FW) from the rest of the row.

    Looks for position abbreviations in wikilinks like:
    - [[Goalkeeper (association football)|GK]]
    - [[Defender (association football)|CB]]
    """
    # Try [[Position (sport)|ABBREV]] - but NOT inside parentheses like ([[Category|ABBREV]])
    # Use a more specific pattern to avoid matching category links
    m = re.search(r"(?<!\()\[\[[^\]]+\|([A-Z]{2,4})\]\]", rest)
    if m:
        pos = m.group(1)
        # Skip category labels like HGP, CF, DP, etc. and club abbreviations
        skip = {"HGP", "CF", "DP", "LW", "RW", "CD", "DM", "AM", "AIK",
                "SPA", "DEN", "POR", "SWE", "BRA", "USA", "ENG", "GER",
                "FRA", "ITA", "JPN", "KOR", "MEX", "ARG", "URU", "CHI",
                "COL", "ECU", "PER", "VEN", "BOL", "PAR", "PRY", "NED",
                "BEL", "POR", "GRE", "TUR", "POL", "CRO", "SRB", "UKR",
                "RUS", "ROU", "BUL", "HUN", "CZE", "SVK", "SVN", "AUT",
                "SUI", "DEN", "NOR", "SWE", "FIN", "ISL", "IRL", "NIR",
                "WAL", "SCO"}
        if pos not in skip:
            return _normalize_position(pos)

    # Try bare ABBREV
    m = re.search(r"\b(GK|DF|MF|FW|Goalkeeper|Defender|Midfielder|Forward|Striker|Winger)\b", rest)
    if m:
        return _normalize_position(m.group(1))

    return ""


def parse_wiki_table(wikitext: str) -> list[dict[str, str]]:
    """Parse a Wikipedia club squad wiki table.

    Handles various formats:
    - | 1 | [[Lucas Hoyos]] | ... | [[Goalkeeper (association football)|GK]] | (Atlanta United)
    - | 1 ||align="left"| [[Brad Stuver]] || ... || [[Goalkeeper|GK]] || (Austin FC)
    - | 13 | align="left" | {{sortname|Luis|Barraza}} | ... | [[Goalkeeper|GK]] | (Inter Miami)
    - | align=center | 4 || {{sort name|Ryan|Sailor}} || ... (Seattle Sounders)

    Returns list of dicts with keys: number, name, position, enwiki.
    """
    rows: list[dict[str, str]] = []

    # Strategy 1: Match rows that start with a number (squad number) followed by a player wikilink
    # This handles: | number | [[Player]] or | number ||align="left"| [[Player]]
    # Also handles: | number \n| {{flagicon|...}} [[Player]] (Chicago Fire FC format)
    # Also handles: | number || [[Player]] (LAFC format)
    for m in re.finditer(r"\|\s*(\d+)\s*(?:\|\s*\[\[|!!\s*(?:align=\"[a-z]+\"\|\s*)?\[\[|\|\s*\|\s*align=\"[a-z]+\"\s*\|\s*\[\[|\|\s*align=\"[a-z]+\"\s*\|\s*\[\[|\|\|\[\[|\s*\|\s*\{\{flag(?:icon)?\|[^}]*\}\}\s*\[\[|\s*\|\|\s*\[\[)", wikitext):
        number = m.group(1)
        # Get the rest of the row (up to the next |-\n or next == heading)
        rest = wikitext[m.end() : m.end() + 2000]

        # Extract player name from the wikilink (rest starts right after [[)
        name, enwiki = _extract_player_name_from_wikilink(rest)
        if not name:
            continue

        # Extract position from the rest of the row
        position = _extract_position_from_rest(rest)

        # Skip category headers (e.g., GK, LB, CB, HGP, CF, etc.)
        # These are position/category labels, not player names
        if name in ("GK", "DF", "MF", "FW", "LB", "RB", "CB", "HGP", "CF", "LW", "RW",
                    "DP", "CM", "DM", "AM", "CD", "ST", "Winger",
                    "Goalkeeper", "Defender", "Midfielder", "Forward",
                    "Goalkeeper (association football)", "Defender (association football)",
                    "Midfielder (association football)", "Forward (association football)",
                    "Homegrown Player Rule (Major League Soccer)",
                    "Designated Player Rule"):
            continue

        rows.append(
            {
                "number": number,
                "name": name,
                "position": position,
                "enwiki": enwiki,
            }
        )

    # Strategy 2: Match rows with align="left" | {{sortname|First|Last}}
    # This handles: | 13 | align="left" | {{sortname|Luis|Barraza}} | ... | [[Goalkeeper|GK]] |
    for m in re.finditer(r"\|\s*(\d+)\s*\|\s*align=\"[a-z]+\"\s*\|\s*\{\{(?:sort(?:\s+)?)?name\s*\|\s*([^\|}]+)\s*\|\s*([^\|}]+)\}", wikitext):
        number = m.group(1)
        first = m.group(2).strip()
        last = m.group(3).strip()
        name = f"{first} {last}"
        enwiki = name

        # Get the rest of the row
        rest = wikitext[m.end() : m.end() + 2000]
        position = _extract_position_from_rest(rest)

        rows.append(
            {
                "number": number,
                "name": name,
                "position": position,
                "enwiki": enwiki,
            }
        )

    # Strategy 3: Match rows with align=center | number || {{sort name|First|Last}}
    # This handles: | align=center | 4 || {{sort name|Ryan|Sailor}} || ...
    for m in re.finditer(r'\|\s*align=(?:"[^"]+"|[a-z]+)\s*\|\s*(\d+)\s*\|\|\s*\{\{(?:sort(?:\s+)?)?name\s*\|\s*([^\|}]+)\s*\|\s*([^\|}]+)\}', wikitext):
        number = m.group(1)
        first = m.group(2).strip()
        last = m.group(3).strip()
        name = f"{first} {last}"
        enwiki = name

        # Get the rest of the row
        rest = wikitext[m.end() : m.end() + 2000]
        position = _extract_position_from_rest(rest)

        rows.append(
            {
                "number": number,
                "name": name,
                "position": position,
                "enwiki": enwiki,
            }
        )

    # Deduplicate by (number, name) - keep the first occurrence
    seen: set[tuple[str, str]] = set()
    unique_rows: list[dict[str, str]] = []
    for r in rows:
        key = (r["number"], r["name"])
        if key not in seen:
            seen.add(key)
            unique_rows.append(r)

    return unique_rows


def parse_fb_si_player(wikitext: str) -> list[dict[str, str]]:
    """Parse {{fb si player}} template instances (Barcelona/La Liga style)."""
    rows = []
    for m in re.finditer(r"\{\{fb\s+si\s+player\s+([^}]+)\}\}", wikitext):
        params = m.group(1)
        n_match = re.search(r"\|\s*n\s*=\s*(\d+)", params)
        pos_match = re.search(r"\|\s*pos\s*=\s*([A-Z]+)", params)
        p_match = re.search(r"\|\s*p\s*=\s*\[\[([^\]|]+)(?:\|([^]]+))?\]\]", params)

        if n_match and p_match:
            number = n_match.group(1)
            enwiki = p_match.group(1).strip()
            name = (p_match.group(2) or enwiki).strip()
            position = _normalize_position(pos_match.group(1)) if pos_match else ""

            rows.append(
                {
                    "number": number,
                    "name": name,
                    "position": position,
                    "enwiki": enwiki,
                }
            )
    return rows


def parse_fs_player(wikitext: str) -> list[dict[str, str]]:
    """Parse {{Fs player}} / {{fs player}} template instances (Bundesliga style)."""
    rows = []
    for m in re.finditer(r"\{\{(?:fs|Fs)\s+player\s*\|([^}]+)\}\}", wikitext):
        params = m.group(1)
        no_match = re.search(r"\bno\s*=\s*(\d+)", params)
        pos_match = re.search(r"\bpos\s*=\s*([A-Z]+)", params)
        name_match = re.search(r"\bname\s*=\s*\[\[([^\]|]+)(?:\|([^]]+))?\]\]", params)

        if no_match and name_match:
            number = no_match.group(1)
            enwiki = name_match.group(1).strip()
            name = (name_match.group(2) or enwiki).strip()
            position = _normalize_position(pos_match.group(1)) if pos_match else ""

            rows.append(
                {
                    "number": number,
                    "name": name,
                    "position": position,
                    "enwiki": enwiki,
                }
            )
    return rows


def parse_football_squad_player(wikitext: str) -> list[dict[str, str]]:
    """Parse {{football squad player}} template instances (NYCFC style)."""
    rows = []
    for m in re.finditer(r"\{\{football squad player\s*\|([^}]+)\}\}", wikitext):
        params = m.group(1)
        no_match = re.search(r"\bno\s*=\s*(\d+)", params)
        pos_match = re.search(r"\bpos\s*=\s*([A-Z]+)", params)
        name_match = re.search(r"\bname\s*=\s*\[\[([^\]|]+)(?:\|([^]]+))?\]\]", params)

        if no_match and name_match:
            number = no_match.group(1)
            enwiki = name_match.group(1).strip()
            name = (name_match.group(2) or enwiki).strip()
            position = _normalize_position(pos_match.group(1)) if pos_match else ""

            rows.append(
                {
                    "number": number,
                    "name": name,
                    "position": position,
                    "enwiki": enwiki,
                }
            )
    return rows


def parse_club_squad(wikitext: str) -> list[dict[str, str]]:
    """Parse a club's first-team squad from wikitext.

    Tries multiple formats in order of likelihood:
    1. Wiki table (most common)
    2. {{fb si player}}
    3. {{Fs player}} / {{fs player}}
    4. {{football squad player}} (NYCFC style)

    Returns list of dicts with keys: number, name, position, enwiki.
    """
    # Try wiki table first
    rows = parse_wiki_table(wikitext)
    if len(rows) >= 10:
        return rows

    # Try {{fb si player}}
    rows = parse_fb_si_player(wikitext)
    if len(rows) >= 10:
        return rows

    # Try {{Fs player}}
    rows = parse_fs_player(wikitext)
    if len(rows) >= 10:
        return rows

    # Try {{football squad player}}
    rows = parse_football_squad_player(wikitext)
    if len(rows) >= 10:
        return rows

    return []


def fetch_club_squad(club: str, league: str) -> list[dict[str, str]]:
    """Fetch and parse a single club's squad from Wikipedia."""
    page_title = _club_page_title(club, league)
    try:
        wikitext = fetch_wikitext(page_title)
    except Exception as e:
        print(f"  WARNING: Could not fetch {page_title}: {e}")
        return []

    # Extract the squad section - try various heading patterns
    import re

    # Section headings to look for (in order of priority)
    section_patterns = [
        r"==First-team squad==",
        r"==First team squad==",
        r"===First team squad===",
        r"==Current squad==",
        r"== Current squad ==",
        r"==Squad==",
        r"== Squad ==",
        r"===First-team roster===",
        r"=== First-team roster ===",
        r"==Players and staff==",
        r"== Players and staff ==",
        r"===Roster===",
        r"=== Roster ===",
        r"==First team==",
        r"==First Team==",
        r"== Club ==",
        r"== Club==",
        r"==Roster==",
        r"== Roster ==",
        r"==Roster===\s*<!",
        r"==Players==",
        r"== Players ==",
        r"===First team squad===\s*\{\{updated",
    ]

    for pattern in section_patterns:
        m = re.search(pattern, wikitext)
        if m:
            idx = m.start()
            # Get content up to next == heading
            next_heading = wikitext.find("==", idx + len(m.group()))
            if next_heading > 0:
                section = wikitext[idx:next_heading]
            else:
                section = wikitext[idx : idx + 20000]
            parsed = parse_club_squad(section)
            if len(parsed) >= 10:
                return parsed

    # If no known section found, try to find any section with player data
    for m in re.finditer(r"^==[^=]{3,60}==", wikitext, re.M):
        section = wikitext[m.start() : m.start() + 20000]
        parsed = parse_club_squad(section)
        if len(parsed) >= 10:
            return parsed

    return []


# ---------------------------------------------------------------------------
# Build
# ---------------------------------------------------------------------------


def build_league(league: str) -> list[dict[str, str]]:
    """Build the roster CSV for a league. Returns the rows."""
    info = LEAGUES[league]
    rows: list[dict[str, str]] = []
    missing_sections = []

    print(f"Building {league.upper()} roster...")
    for club in info["clubs"]:
        print(f"  Fetching {club}...")
        club_rows = fetch_club_squad(club, league)
        if not club_rows:
            missing_sections.append(club)
        for r in club_rows:
            rows.append(
                {
                    "qid": "",
                    "name": r["name"],
                    "group": "current",
                    "gender": "male",
                    "note": "",
                    "team": club,
                    "squad_number": r["number"],
                    "position": r["position"],
                    "club": club,
                    "enwiki": r["enwiki"],
                }
            )

    # Deduplicate by (club, enwiki) - keep the first occurrence
    seen: set[tuple[str, str]] = set()
    unique_rows: list[dict[str, str]] = []
    for r in rows:
        key = (r["club"], r["enwiki"])
        if key not in seen:
            seen.add(key)
            unique_rows.append(r)

    # Resolve QIDs
    titles = [r["enwiki"] for r in unique_rows if r["enwiki"]]
    print(f"  Resolving {len(titles)} player titles to QIDs...")
    qids = resolve_titles(titles)
    unresolved_qids = []
    for r in unique_rows:
        r["qid"] = qids.get(r["enwiki"], "")
        if not r["qid"] and r["enwiki"]:
            unresolved_qids.append(f"{r['team']}: {r['name']} [[{r['enwiki']}]]")

    print(f"  Resolved: {len(qids)}, Unresolved: {len(unresolved_qids)}")
    for u in unresolved_qids[:10]:
        print(f"    UNRESOLVED {u}")
    if len(unresolved_qids) > 10:
        print(f"    ... and {len(unresolved_qids) - 10} more")

    if missing_sections:
        print(f"  WARNING: No squad data for {len(missing_sections)} clubs:")
        for c in missing_sections:
            print(f"    {c}")

    # Write the CSV
    list_path = BASE / "content" / "lists" / f"{league}.csv"
    write_list(unique_rows, list_path)
    print(f"Wrote {len(unique_rows)} rows to {list_path.relative_to(BASE)}")
    return unique_rows


def write_list(rows: list[dict[str, str]], path: Path) -> None:
    with open(path, "w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=COLUMNS)
        w.writeheader()
        w.writerows(rows)


def read_list(league: str, path: Path | None = None) -> list[dict[str, str]]:
    if path is None:
        path = BASE / "content" / "lists" / f"{league}.csv"
    with open(path, newline="", encoding="utf-8") as f:
        return list(csv.DictReader(f))


# ---------------------------------------------------------------------------
# Checks
# ---------------------------------------------------------------------------


def check_rows(
    rows: list[dict[str, str]],
    expected_clubs: int,
    squad_size_range: tuple[int, int],
) -> tuple[list[str], list[str]]:
    """Offline checks. Returns (errors, notes)."""
    errors, notes = [], []
    if rows and list(rows[0].keys()) != COLUMNS:
        errors.append(f"columns {list(rows[0].keys())} != {COLUMNS}")

    clubs = Counter(r["club"] for r in rows)
    if len(clubs) != expected_clubs:
        errors.append(f"{len(clubs)} clubs, expected {expected_clubs}")

    for club, n in sorted(clubs.items()):
        if n < squad_size_range[0] or n > squad_size_range[1]:
            notes.append(f"{club}: {n} players (expected {squad_size_range[0]}-{squad_size_range[1]})")

    # Check squad numbers
    for club in sorted(clubs):
        club_rows = [r for r in rows if r["club"] == club]
        nums = [r["squad_number"] for r in club_rows if r["squad_number"]]
        dup = [k for k, v in Counter(nums).items() if v > 1]
        if dup:
            errors.append(f"{club}: duplicate squad numbers {dup}")

    # Check individual rows
    for i, r in enumerate(rows, start=2):
        where = f"line {i} ({r['club']}: {r['name']})"
        if not QID_RE.match(r["qid"] or ""):
            errors.append(f"{where}: missing or malformed QID {r['qid']!r}")
        if r["position"] and r["position"] not in POSITIONS:
            errors.append(f"{where}: position {r['position']!r}")
        if r["squad_number"] and not r["squad_number"].isdigit():
            errors.append(f"{where}: squad number {r['squad_number']!r}")

    # Check for duplicate QIDs within the same club
    for club in sorted(clubs):
        club_rows = [r for r in rows if r["club"] == club]
        qids = Counter(r["qid"] for r in club_rows if r["qid"])
        for qid, n in qids.items():
            if n > 1:
                who = [f"{r['name']}" for r in club_rows if r["qid"] == qid]
                errors.append(f"{club}: duplicate QID {qid}: {who}")

    return errors, notes


def check_entities(rows: list[dict[str, str]], entities: dict[str, dict]) -> list[str]:
    """Every QID is a human (P31=Q5) who plays football (P106 footballer or P641 football),
    and its enwiki sitelink matches the article the squad list links to."""
    errors = []
    for r in rows:
        e = entities.get(r["qid"])
        where = f"{r['club']}: {r['name']} ({r['qid']})"
        if e is None:
            errors.append(f"{where}: not found on Wikidata")
            continue
        if HUMAN not in e["P31"]:
            errors.append(f"{where}: P31 {e['P31']} lacks Q5")
        if FOOTBALLER not in e["P106"] and FOOTBALL not in e["P641"]:
            errors.append(f"{where}: no footballer occupation / football sport")
        if not e.get("enwiki"):
            errors.append(f"{where}: no enwiki sitelink")
        # Check enwiki matches
        if e.get("enwiki") and r["enwiki"] and e["enwiki"] != r["enwiki"]:
            errors.append(f"{where}: enwiki {e['enwiki']} != {r['enwiki']}")
    return errors


# ---------------------------------------------------------------------------
# CLI
# ---------------------------------------------------------------------------


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=(__doc__ or "").split("\n")[0])
    ap.add_argument("command", choices=["build", "check"])
    ap.add_argument("--league", required=True, help="League code: mls, epl, laliga, bundesliga")
    ap.add_argument("--offline", action="store_true", help="check: skip the live Wikidata checks")
    args = ap.parse_args(argv)

    if args.command == "build":
        rows = build_league(args.league)
        errors, notes = check_rows(
            rows,
            LEAGUES[args.league]["expected_clubs"],
            LEAGUES[args.league]["squad_size_range"],
        )
        print(f"\n{len(rows)} players, {len(set(r['club'] for r in rows))} clubs")
        for n in notes:
            print(f"  NOTE {n}")
        for e in errors:
            print(f"  ERROR {e}")
        print("OK" if not errors else f"{len(errors)} error(s)")
        return 1 if errors else 0

    elif args.command == "check":
        rows = read_list(args.league)
        errors, notes = check_rows(
            rows,
            LEAGUES[args.league]["expected_clubs"],
            LEAGUES[args.league]["squad_size_range"],
        )
        if not args.offline:
            qids = list(dict.fromkeys(r["qid"] for r in rows if QID_RE.match(r["qid"])))
            errors += check_entities(rows, fetch_entities(qids))
        clubs = Counter(r["club"] for r in rows)
        print(f"{len(rows)} players, {len(clubs)} clubs, {len({r['qid'] for r in rows})} distinct QIDs")
        for n in notes:
            print(f"  NOTE {n}")
        for e in errors:
            print(f"  ERROR {e}")
        print("OK" if not errors else f"{len(errors)} error(s)")
        return 1 if errors else 0

    return 0


if __name__ == "__main__":
    sys.exit(main())

#!/usr/bin/env python3
"""Teams, honours, country and position from the English Wikipedia infobox, for the five sports besides soccer.

Usage (prints what would be set; fetch.py calls `enrich` for --sport cricket|basketball|tennis|baseball|american_football):
    python3 tools/content/sport_career.py basketball "LeBron James"

docs/DATA_FORMAT.md section 5 (teams, awards, positions), 5c (the award names a card profile counts), 5d.

- Teams (not tennis): the infobox's team rows with their years, each team link resolved to a Wikidata QID.
- Honours: every line of the infobox's honours list that names years becomes one award per year, with the
  names the card profiles count ("NBA All-Star", "MLB All-Star", "Pro Bowl"...). Tennis: each Grand Slam title
  is an award with its year, and `countries` replaces teams.
- Position: from the infobox when Wikidata has none usable (through `wikidata_map.normalise_positions`).
- Against Wikidata: where both have the same team or award and differ, the infobox wins and a review flag
  names the difference. A date the infobox does not give is never filled in.

Templates (`{{nbay|2008|end}}`, `{{NFL Year|2017|2025}}`, `{{POL}}`) are expanded by MediaWiki's own
`expandtemplates`, so the years are the ones a reader sees.
"""
from __future__ import annotations

import re
import sys
import unicodedata
import urllib.parse
from datetime import date
from pathlib import Path
from typing import Callable

sys.path.insert(0, str(Path(__file__).parent))
import sport_stats  # noqa: E402
from career_stats import _post, fetch_wikitext  # noqa: E402
from sport_stats import infobox, plain  # noqa: E402
from wikidata_map import date_key, normalise_positions, team_kind  # noqa: E402

SPORTS = ("cricket", "basketball", "tennis", "baseball", "american_football")
# sport_stats.infobox knows no basketball box: its basketball reader works on the statistics table instead.
sport_stats.BOX.setdefault("basketball", r"basketball biography")

SLAMS = {"australian_open": "Australian Open", "french_open": "French Open",
         "wimbledon": "Wimbledon", "us_open": "US Open"}

# Infobox label (lower case, as a reader sees it) to the award name a card profile counts (section 5c).
CANON = {
    "basketball": {
        "nba champion": "NBA champion", "wnba champion": "WNBA champion",
        "nba most valuable player": "NBA Most Valuable Player", "nba mvp": "NBA Most Valuable Player",
        "wnba most valuable player": "WNBA Most Valuable Player", "wnba mvp": "WNBA Most Valuable Player",
        "nba all-star": "NBA All-Star", "wnba all-star": "WNBA All-Star",
    },
    "baseball": {
        "mlb all-star": "MLB All-Star", "world series champion": "World Series champion",
        "al mvp": "American League Most Valuable Player",
        "american league mvp": "American League Most Valuable Player",
        "american league most valuable player": "American League Most Valuable Player",
        "nl mvp": "National League Most Valuable Player",
        "national league mvp": "National League Most Valuable Player",
        "national league most valuable player": "National League Most Valuable Player",
    },
    "american_football": {
        "super bowl champion": "Super Bowl champion", "pro bowl": "Pro Bowl",
        "nfl defensive player of the year": "NFL Defensive Player of the Year",
    },
}
# Parts of an honours list that are not what the athlete won as a professional player.
SKIPPED_SECTIONS = re.compile(r"record|college|ncaa|international|olympic|high school|coach|executive|owner|manag", re.I)
LEAGUES = ("MLB", "NPB")
# Wikidata's names of awards that every infobox lists under its own name. With an honours list they are left out:
# they would show the award twice, or one the player never won.
IN_INFOBOX = re.compile(
    r"(W?NBA|Major League Baseball|National Football League|Nippon Professional Baseball) .*Most Valuable Player( Award)?"
    r"|Bill Russell NBA Finals Most Valuable Player Award|(League Championship|World) Series Most Valuable Player Award"
    r"|Super Bowl Most Valuable Player Award|W?NBA Rookie of the Year Award|W?NBA All-Rookie Team|All-W?NBA Team"
    r"|W?NBA All-Defensive Team|Major League Baseball All-Star Game|Major League Baseball Rookie of the Year Award"
    r"|Major League Baseball Comeback Player of the Year Award|Rawlings Gold Glove Award|Cy Young Award|Hank Aaron Award"
    r"|All-MLB Team|National Football League .*Player of the Year Award")
# Names one club has had. The infobox names the one the athlete played for.
CLUB_NAMES = (
    {"Brooklyn Dodgers", "Los Angeles Dodgers"}, {"Milwaukee Braves", "Atlanta Braves", "Boston Braves"},
    {"Orix BlueWave", "Orix Buffaloes"}, {"Seattle SuperSonics", "Oklahoma City Thunder"},
    {"Tulsa Shock", "Dallas Wings", "Detroit Shock"}, {"San Antonio Stars", "Las Vegas Aces", "San Antonio Silver Stars"},
    {"Oakland Raiders", "Los Angeles Raiders", "Las Vegas Raiders"}, {"San Diego Chargers", "Los Angeles Chargers"},
    {"St. Louis Rams", "Los Angeles Rams"}, {"Washington Redskins", "Washington Football Team", "Washington Commanders"})
# Unrivaled: a 3-on-3 league of a few winter weeks. Its clubs would replace the WNBA team as the current one.
UNRIVALED = {"Breeze BC", "Hive BC", "Laces BC", "Lunar Owls BC", "Mist BC", "Phantom BC", "Rose BC", "Vinyl BC"}
# A player who won it in both leagues has one infobox line, "4× MVP", without the league.
MLB_MVP = "Major League Baseball Most Valuable Player"
LEAGUE_MVPS = ("American League Most Valuable Player", "National League Most Valuable Player")


# ---------------------------------------------------------------------------
# MediaWiki
# ---------------------------------------------------------------------------

def expand_templates(text: str) -> str:
    """`text` with every template replaced by what it renders as (still wikitext)."""
    data = _post({"action": "expandtemplates", "text": text, "prop": "wikitext", "format": "json", "formatversion": 2})
    return data["expandtemplates"]["wikitext"]


def resolve_qids(titles: list[str]) -> dict[str, str]:
    """{page title: Wikidata QID} for the titles that have one (redirects followed)."""
    out: dict[str, str] = {}
    wanted = list(dict.fromkeys(titles))
    for start in range(0, len(wanted), 50):
        asked = wanted[start:start + 50]
        data = _post({"action": "query", "prop": "pageprops", "ppprop": "wikibase_item", "redirects": 1,
                      "titles": "|".join(asked), "format": "json", "formatversion": 2})
        step_to = {s["from"]: s["to"] for s in data["query"].get("normalized", []) + data["query"].get("redirects", [])}
        qids = {p["title"]: p.get("pageprops", {}).get("wikibase_item") for p in data["query"]["pages"]}
        for title in asked:  # two titles may lead to one page: each gets its QID
            page = title
            for _ in range(3):
                page = step_to.get(page, page)
            if qids.get(page):
                out[title] = qids[page]
    return out


# ---------------------------------------------------------------------------
# Reading the infobox
# ---------------------------------------------------------------------------

def wanted_params(sport: str, params: dict[str, str]) -> dict[str, str]:
    """The infobox parameters that carry teams, honours, country and position."""
    keep = {"position", "role", "country", "highlights", "awards", "teams", "past_teams", *SLAMS}
    if sport == "cricket":
        keep |= {"female", "country2", "international_span", "international_span2"}
    pattern = re.compile(r"(?:club|year|years|team)\d+")
    return {k: v for k, v in params.items() if v.strip() and (k in keep or pattern.fullmatch(k))}


def expand_params(params: dict[str, str], expand: Callable[[str], str]) -> dict[str, str]:
    """One `expand` call for all parameters, split again by marker lines."""
    sent = "".join(f"\n@@{k}@@\n{v}" for k, v in params.items())
    parts = re.split(r"^@@(\w+)@@$", expand(sent), flags=re.M)
    return {parts[i]: parts[i + 1].strip() for i in range(1, len(parts) - 1, 2)}


def clean(text: str) -> str:
    """Rendered wikitext as one line of text: no footnote markers, no flag images."""
    text = re.sub(r"'\"`UNIQ--.*?-QINU`\"'", "", text)
    text = re.sub(r"\[\[(?:File|Image):[^\]]*\]\]", "", text, flags=re.I)
    return plain(text).strip(" ,;")


def first_link(text: str) -> str | None:
    """The page a team entry links to, without a #section. "St. Louis / Los Angeles Rams" is one club that moved: its name today."""
    text = re.sub(r"\[\[(?:File|Image):[^\]]*\]\]", "", text, flags=re.I)
    links = re.findall(r"\[\[([^\[\]|#]+)", text)
    moved = re.search(r"\]\]\s*/\s*(?:<br\s*/?>)?\s*\[\[", text)
    return " ".join(links[-1 if moved else 0].split()) if links else None


def roman(text: str) -> int | None:
    if text == "50":  # Super Bowl 50, the only one written in digits
        return 50
    values = {"I": 1, "V": 5, "X": 10, "L": 50, "C": 100}
    if not re.fullmatch(r"[IVXLC]+", text):
        return None
    total = 0
    for a, b in zip(text, text[1:] + " "):
        total += -values[a] if values.get(b, 0) > values[a] else values[a]
    return total


def years_of(text: str, problems: list[str], label: str = "") -> list[str]:
    """Every year named in `text` ("2005–2026", "2018, 2021–2026"), ranges spelled out, in order, once each."""
    text = text.replace("−", "–").replace("—", "–")
    years: list[int] = []
    for m in re.finditer(r"(?<!\d)((?:19|20)\d\d)(?![\ds])(?:\s*–\s*(\d{4}|\d{2})(?![\ds]))?", text):
        start, end = int(m[1]), m[2]
        if end and len(end) == 2:
            problems.append(f"{label}: season range '{m[0]}' is not read")
        elif end and int(end) >= start:
            years += range(start, int(end) + 1)
        else:
            years.append(start)
    return [str(y) for y in dict.fromkeys(years)]


def honours(sport: str, text: str, problems: list[str]) -> list[dict]:
    """Awards, one per year, from the honours list of an expanded infobox."""
    canon = CANON.get(sport, {})
    out: list[dict] = []
    section = None
    skipping = False
    for line in text.splitlines():
        line = line.strip()
        if line.startswith(";") or "'''" in line and not line.startswith("*"):
            section = clean(line.lstrip(";:").replace("'''", "")).strip(" :") or None
            skipping = bool(SKIPPED_SECTIONS.search(section or ""))
            continue
        if not line.startswith("*") or skipping:
            continue
        body = clean(line.lstrip("* "))
        m = re.match(r"(?:(\d+)\s*[×xX]\s*|(Two|Three|Four|Five)\s+)?(.*?)\s*\(([^()]*)\)$", body)
        if not m:
            continue
        count = int(m[1]) if m[1] else {"Two": 2, "Three": 3, "Four": 4, "Five": 5}.get(m[2] or "", 0)
        label, inner = m[3], m[4]
        if re.search(r"January|February|March|April|May|June|July|August|September|October|November|December", inner):
            continue
        parts = re.split(r"\s*[,;]\s*", inner)
        if sport == "american_football" and "Super Bowl" in label and all(roman(p) for p in parts):
            years = [str(1966 + roman(p)) for p in parts]  # Super Bowl N is played in the season of 1966 + N
        else:
            years = years_of(inner, problems, label)
        if not years:
            continue
        if sport == "baseball" and label.lower() == "all-star":
            name = f"{section if section in LEAGUES else 'MLB'} All-Star"
        else:
            name = canon.get(label.lower()) or label
            if sport == "baseball" and name == "MVP" and section in (None, "MLB"):
                name = MLB_MVP
        if count and count != len(years):
            problems.append(f"{name}: the infobox says {count}×, but names {len(years)} years")
        out += [{"name": name, "year": y} for y in years if {"name": name, "year": y} not in out]
    return out


def slam_titles(params: dict[str, str]) -> list[dict]:
    """A title is a "W (year, year)" entry of the Grand Slam rows."""
    out = []
    for key, tournament in SLAMS.items():
        text = clean(params.get(key, ""))
        for m in re.finditer(r"(?<![A-Za-z])W\s*\(([^)]*)\)", text):
            out += [{"name": f"{tournament} champion", "year": y} for y in years_of(m[1], [])]
    return out


def team_rows(sport: str, params: dict[str, str]) -> list[tuple[str, str | None, str]]:
    """(link target or name, display text, years text) per team row."""
    rows: list[tuple[str, str | None, str]] = []
    if sport in ("cricket", "basketball"):
        names = ("club", "year") if sport == "cricket" else ("team", "years")
        for i in range(1, 30):
            team, years = params.get(f"{names[0]}{i}", ""), params.get(f"{names[1]}{i}", "")
            if team and (link := first_link(team) or clean(team)):
                rows.append((link, clean(team), clean(years)))
    elif sport in ("baseball", "american_football"):
        for line in (params.get("teams") or params.get("past_teams") or "").splitlines():
            if not line.strip().startswith("*"):
                if line.strip().startswith(";") and re.search(r"minor|coach|manager|staff", line, re.I):
                    break
                continue
            if re.search(r"\)\s*\*$", line.strip()):
                continue  # "(2005)*": offseason or practice squad only, never played for the team
            m = re.match(r"\*\s*(.*?)\s*(?:\(([^()]*)\))?\s*$", line.strip())
            if m and (link := first_link(m[1]) or clean(m[1])):
                rows.append((link, clean(m[1]), clean(m[2] or "")))
    return rows


def spell_years(text: str) -> list[tuple[str, str | None]]:
    """Every (start, end) of a team row, in order; end None while the player is still there.

    "1984–1993, 1995–1998" is two spells; "2008" is ("2008", "2008"). A season written over two years ends in the
    second one: "2015/16" is ("2015", "2016"), "2007/08–2018/19" is ("2007", "2019"). "2026–" is open.
    """
    text = re.sub(r"[−—-]", "–", text)
    year = r"((?:19|20)\d\d)(?:/(\d\d))?(?!\d)"
    spells: list[tuple[str, str | None]] = []
    for part in re.split(r"[,;&]|\band\b", text):
        m = re.fullmatch(rf"\s*{year}(?:\s*(–)\s*(?:{year}|(\d\d)|(present|current))?)?\s*", part, re.I)
        if not m:
            continue
        start, season, dash, end, end_season, short, _ = m.groups()
        if end or short or season and not dash:
            end = _season_end(end or start, end_season or short or (season if not end else None))
        elif not dash:
            end = start
        spells.append((start, end))
    return spells


def _season_end(year: str, short: str | None) -> str:
    """"2015", "16" as "2016"; "1999", "00" as "2000"; without a second year the year itself."""
    if not short:
        return year
    end = int(year[:2] + short)
    return str(end if end >= int(year) else end + 100)


def current_country(text: str) -> str:
    """The country a player represents now: the last one of "Serbia and Montenegro (2003–2006)<br>Serbia (2006–present)"."""
    lines = [clean(re.sub(r"\([^()]*\d{4}[^()]*\)", "", part)) for part in re.split(r"<br\s*/?>|\n", text)]
    return next((line for line in reversed(lines) if line), "")


def national_cricket_rows(params: dict[str, str]) -> list[tuple[str, str, str]]:
    """Like `team_rows`, for the national sides: "country = India, international_span = 2013–present, female = true"."""
    team = "women's cricket team" if params.get("female", "").strip().lower() in ("true", "yes") else "cricket team"
    rows = []
    for suffix in ("", "2"):
        country, span = clean(params.get("country" + suffix, "")), clean(params.get("international_span" + suffix, ""))
        if country and span:
            rows.append((f"{country} {team}", country, span))
    return rows


def infobox_teams(sport: str, params: dict[str, str], qids: dict[str, str], problems: list[str]) -> list[dict]:
    spells = []
    national = national_cricket_rows(params) if sport == "cricket" else []
    for link, shown, years in team_rows(sport, params) + national:
        qid = qids.get(link)
        if not qid:
            problems.append(f"team '{shown or link}': no Wikidata item for '{link}'")
            continue
        name = re.sub(r"\s*\([^)]*\)$", "", link)
        found = spell_years(years)
        if years and len(found) != len([p for p in re.split(r"[,;&]|\band\b", years) if p.strip()]):
            problems.append(f"team '{shown or link}': the years '{years}' are not read in full")
        for start, end in found or [(None, None)]:
            kind = team_kind(name)
            if sport == "cricket" and kind != "youth":  # a "club" row can be Barbados' domestic side
                kind = "national" if (link, shown, years) in national else "club"
            spell = {"team_id": qid, "team_name": name, "kind": kind}
            if start:
                spell["start"] = start
            if end:
                spell["end"] = end
            spells.append(spell | {"loan": False, "stats": {}})
    return spells


def read(sport: str, wikitext: str, expand: Callable[[str], str] = expand_templates,
         resolve: Callable[[list[str]], dict[str, str]] = resolve_qids) -> tuple[dict, list[str]]:
    """What the infobox says: {"teams", "awards", "countries", "positions"} (keys only when read) and problems."""
    problems: list[str] = []
    raw = infobox(sport, wikitext)
    if raw is None:
        return {}, [f"no {sport} infobox"]
    params = expand_params(wanted_params(sport, raw), expand)
    out: dict = {}
    if sport == "tennis":
        out["awards"] = slam_titles(params)
        country = current_country(params.get("country", ""))
        if country:
            out["countries"] = [country]
    else:
        out["awards"] = honours(sport, params.get("highlights") or params.get("awards") or "", problems)
        rows = team_rows(sport, params)
        if sport == "cricket":
            rows += national_cricket_rows(params)
            if country := clean(params.get("country", "")):
                out["countries"] = [country]
        qids = resolve([link for link, _, _ in rows]) if rows else {}
        out["teams"] = infobox_teams(sport, params, qids, problems)
    labels = [clean(p) for p in re.split(r"/|,|<br\s*/?>|\band\b", params.get("position") or params.get("role") or "")]
    out["positions"] = normalise_positions([p for p in labels if p], sport)
    return out, problems


# ---------------------------------------------------------------------------
# Against Wikidata
# ---------------------------------------------------------------------------

def _span(spell: dict) -> str:
    return f"{spell.get('start', '?')}–{spell.get('end', 'present' if spell.get('start') else '?')}"


def merge_teams(wikidata: list[dict], infobox_spells: list[dict], flags: list[str]) -> list[dict]:
    """Infobox spells win where both sources have the team; Wikidata-only teams stay, and every difference is flagged."""
    by_id: dict[str, list[dict]] = {}
    for spell in wikidata:
        by_id.setdefault(spell["team_id"], []).append(spell)
    out: list[dict] = []
    seen: set[str] = set()
    for qid in dict.fromkeys(s["team_id"] for s in infobox_spells):
        mine = [s for s in infobox_spells if s["team_id"] == qid]
        theirs = by_id.get(qid)
        seen.add(qid)
        if theirs is None:
            flags += [f"teams: {s['team_name']} {_span(s)} is only in the infobox" for s in mine]
        elif len(mine) != len(theirs):
            flags.append(f"teams: {mine[0]['team_name']} has {len(mine)} spell(s) in the infobox "
                         f"({', '.join(map(_span, mine))}) and {len(theirs)} on Wikidata ({', '.join(map(_span, theirs))})")
        else:
            for a, b in zip(mine, sorted(theirs, key=lambda s: date_key(s.get("start")))):
                if (a.get("start"), a.get("end")) != (b.get("start", "")[:4] or None, b.get("end", "")[:4] or None):
                    flags.append(f"teams: {a['team_name']} is {_span(a)} in the infobox, {_span(b)} on Wikidata")
                else:  # the same years: keep Wikidata's finer dates ("2010-07-10")
                    a |= {k: b[k] for k in ("start", "end") if k in b}
                a["team_name"], a["loan"] = b["team_name"], b.get("loan", False)
        out += mine
    names = {s["team_name"].lower() for s in out}
    for qid, spells in by_id.items():
        if qid not in seen and infobox_spells:
            # Wikidata-only: another name of a club that is there, a team without years, or one never closed.
            renamed = any(spells[0]["team_name"].lower() in family and names & family
                          for family in ({n.lower() for n in f} for f in CLUB_NAMES))
            left = [s for s in spells if renamed or not s.get("start") or (s["kind"] == "club" and not s.get("end"))]
            flags += [f"teams: {s['team_name']} {_span(s)} is only on Wikidata and left out" for s in left]
            spells = [s for s in spells if s not in left]
            flags += [f"teams: {s['team_name']} {_span(s)} is only on Wikidata" for s in spells]
        if qid not in seen:
            out += spells
    return sorted(out, key=lambda s: date_key(s.get("start")))


def merge_awards(sport: str, wikidata: list[dict], infobox_awards: list[dict], flags: list[str]) -> list[dict]:
    mine: dict[str, list[str]] = {}
    for a in infobox_awards:
        mine.setdefault(a["name"], []).append(a["year"])
    theirs: dict[str, list[dict]] = {}
    for a in wikidata:
        theirs.setdefault(a["name"], []).append(a)
    counted = set(CANON.get(sport, {}).values()) | {f"{t} champion" for t in SLAMS.values()}
    out = [{"name": n, "year": y} for n, years in mine.items() for y in sorted(years)]
    for name, entries in theirs.items():
        if name in mine:
            a, b = sorted(set(mine[name])), sorted({e["year"][:4] for e in entries if e.get("year")})
            if b and a != b:
                flags.append(f"awards: {name} is {', '.join(a)} in the infobox, {', '.join(b)} on Wikidata")
        else:
            if infobox_awards and IN_INFOBOX.fullmatch(name):
                flags.append(f"awards: {name} ({len(entries)}) is only on Wikidata and left out")
                continue
            if name in LEAGUE_MVPS and MLB_MVP in mine:
                continue  # the same awards, by league: counting both would double them
            out += entries
            if name in counted and infobox_awards:
                flags.append(f"awards: {name} is only on Wikidata ({len(entries)})")
    return out


def _plain(text: str) -> str:
    text = unicodedata.normalize("NFKD", text).encode("ascii", "ignore").decode()
    return re.sub(r"\W+", " ", text).lower().strip()


# Today's name and the one the article uses for the time of birth.
SAME_PLACE = ({"mumbai", "bombay"}, {"bengaluru", "bangalore"}, {"gqeberha", "port elizabeth"}, {"zhigulyovsk", "zhigulevsk"})


def birth_place(known: str | None, infobox_text: str) -> str | None:
    """Wikidata's place when the infobox has it too, else the infobox's town ("Glasgow" of "Glasgow, Scotland")."""
    text = clean(re.sub(r"<ref[^>/]*/>|<ref.*?</ref>", "", infobox_text, flags=re.S))
    town = text.split(",")[0].strip()
    if not town or "{" in town or (known and _plain(known) in _plain(text)):
        return known
    if known and any(_plain(known) in same and _plain(town) in same for same in SAME_PLACE):
        return known
    return town


POSITION_NAMES = {
    "baseball": ("catcher", "first baseman", "second baseman", "third baseman", "shortstop", "left fielder", "center fielder",
                 "right fielder", "infielder", "outfielder", "designated hitter", "pitcher"),
    "basketball": ("point guard", "shooting guard", "small forward", "power forward", "center"),
}


def positions(sport: str, box: dict, known: list[str]) -> list[str]:
    """The infobox's positions in its order: Wikidata's are often old (a third baseman listed as a shortstop).

    *known* stays for the other sports, for a two-way player, and when the infobox names no position of the sport.
    """
    names = POSITION_NAMES.get(sport)
    if not names or "two-way player" in known:
        return known
    found = []
    for field in ("position", "career_position"):
        text = clean(re.sub(r"<!--.*?-->", "", box.get(field) or "", flags=re.S)).lower()
        for name in re.findall("|".join(names), text):
            if name not in found:
                found.append(name)
        if found:
            return found
    return known


def enrich(athlete: dict, sport: str, page: dict, expand: Callable[[str], str] = expand_templates,
           resolve: Callable[[list[str]], dict[str, str]] = resolve_qids) -> list[str]:
    """Set teams, awards, countries and positions of a Wikidata-mapped athlete from the Wikipedia page; return review flags."""
    flags: list[str] = []
    found, problems = read(sport, page["wikitext"], expand, resolve)
    known = normalise_positions(athlete.get("positions", []), sport)
    athlete["positions"] = known or found.get("positions", [])
    if known and found.get("positions") and not set(known) & set(found["positions"]):
        flags.append(f"positions: {', '.join(found['positions'])} in the infobox, {', '.join(known)} on Wikidata")
    if not found:
        return [f"infobox: {p}" for p in problems]
    if sport == "cricket" and any(t["kind"] == "national" for t in found.get("teams", [])):
        # Wikidata often has a wrong national side (the men's team for a woman) or only the Test years.
        mine = {t["team_id"] for t in found["teams"]}
        wrong = [t for t in athlete.get("teams", [])
                 if t["kind"] == "national" and "cricket" in t["team_name"] and t["team_id"] not in mine]
        flags += [f"teams: {t['team_name']} {_span(t)} on Wikidata left out, the infobox names another national side" for t in wrong]
        athlete["teams"] = [t for t in athlete.get("teams", []) if t not in wrong]
    if "teams" in found:
        athlete["teams"] = merge_teams(athlete.get("teams", []), found["teams"], flags) if found["teams"] else athlete.get("teams", [])
    elif sport == "tennis":
        athlete["teams"] = []
    if found.get("awards"):
        athlete["awards"] = merge_awards(sport, athlete.get("awards", []), found["awards"], flags)
    if found.get("countries") and found["countries"] != athlete.get("countries"):
        if athlete.get("countries"):
            flags.append(f"countries: {', '.join(found['countries'])} in the infobox, {', '.join(athlete['countries'])} on Wikidata")
        athlete["countries"] = found["countries"]
    place = birth_place(athlete.get("birth_place"), (infobox(sport, page["wikitext"]) or {}).get("birth_place", ""))
    if place != athlete.get("birth_place"):
        flags.append(f"birth_place: {place} in the infobox, {athlete.get('birth_place')} on Wikidata")
        athlete["birth_place"] = place
    now = positions(sport, infobox(sport, page["wikitext"]) or {}, athlete.get("positions") or [])
    if now != athlete.get("positions"):
        flags.append(f"positions: {', '.join(now)} in the infobox, {', '.join(athlete.get('positions') or [])} on Wikidata")
        athlete["positions"] = now
    this_year = date.today().year
    athlete["teams"] = [t for t in athlete.get("teams", []) if t["team_name"] not in UNRIVALED
                        and int((t.get("start") or "0")[:4]) <= this_year]
    url = "https://en.wikipedia.org/wiki/" + urllib.parse.quote(page["title"].replace(" ", "_"))
    if url not in athlete.setdefault("sources", []):
        athlete["sources"].append(url)
    return flags + [f"infobox: {p}" for p in problems]


def enrich_from_wikipedia(athlete: dict, sport: str, title: str) -> list[str]:
    """`enrich` with the live article (cached under content/.cache/career_stats)."""
    return enrich(athlete, sport, fetch_wikitext(title, sleep=1.0))


def main(argv: list[str]) -> None:
    import json
    sport, titles = argv[0], argv[1:]
    for title in titles:
        page = fetch_wikitext(title)
        athlete = {"positions": [], "teams": [], "awards": [], "countries": []}
        flags = enrich(athlete, sport, page)
        print(json.dumps({"title": title, **athlete, "flags": flags}, ensure_ascii=False))


if __name__ == "__main__":
    main(sys.argv[1:])

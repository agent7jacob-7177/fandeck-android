#!/usr/bin/env python3
"""Build the league roster lists under content/lists/ from English Wikipedia (docs/LEAGUE_PACKS.md).

    python3 tools/content/league_rosters_fetch.py clubs mls            # list the league's clubs
    python3 tools/content/league_rosters_fetch.py build epl            # write content/lists/epl.csv
    python3 tools/content/league_rosters_fetch.py ucl                  # write ucl2026_clubs.csv
    python3 tools/content/league_rosters_fetch.py build ucl_extra      # squads of the UCL clubs outside the four leagues
    python3 tools/content/league_rosters_fetch.py p54 epl              # cross-check against Wikidata P54 (no end time)

Sources: the league's 2026-27 season article (its club table gives the clubs) and each club's article, section
"Current squad" / "First-team squad" / "Current roster" ({{Fs player}}, {{Football squad player}}, {{Fb si player}} rows,
or a wikitable). Players out on loan, reserve, academy and youth sections are skipped. Each player's linked article is
resolved to a QID through pageprops.wikibase_item (50 titles per call), never by name search. The P54 cross-check
(member of sports team, no P582 end time) only reports differences; it never adds rows, because P54 of a club also
lists every past player.

The parsers take plain text so the tests run offline against the trimmed fixtures in tests/fixtures/.
"""
from __future__ import annotations

import argparse
import csv
import html as htmllib
import json
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import wc2026_squads as wc  # noqa: E402

LISTS = wc.BASE / "content" / "lists"
WP_API, UA, BATCH = wc.WP_API, wc.UA, wc.BATCH
SPARQL = "https://query.wikidata.org/sparql"
SLEEP = 0.25

# league -> (season article, expected clubs)
LEAGUES = {
    "mls": ("2026 Major League Soccer season", 30),
    "epl": ("2026–27 Premier League", 20),
    "laliga": ("2026–27 La Liga", 20),
    "bundesliga": ("2026–27 Bundesliga", 18),
}
UCL_PAGE = "2026–27 UEFA Champions League league phase"
UCL_CLUBS = 36
UCL_COLUMNS = ["team", "country", "qid", "enwiki"]

# ---------------------------------------------------------------------------
# HTTP (polite: User-Agent, small sleeps, back off on 429/5xx)
# ---------------------------------------------------------------------------


def _get(url: str, params: dict, retries: int = 6) -> dict:
    full = url + "?" + urllib.parse.urlencode(params)
    for attempt in range(retries):
        time.sleep(SLEEP)
        try:
            req = urllib.request.Request(full, headers={"User-Agent": UA})
            with urllib.request.urlopen(req, timeout=60) as r:
                return json.load(r)
        except urllib.error.HTTPError as e:
            if e.code not in (429, 500, 502, 503, 504) or attempt == retries - 1:
                raise
            wait = int(e.headers.get("Retry-After") or 0) or 5 * 2 ** attempt
            print(f"  HTTP {e.code}, waiting {wait}s", file=sys.stderr)
            time.sleep(wait)
        except (urllib.error.URLError, TimeoutError):
            if attempt == retries - 1:
                raise
            time.sleep(5 * 2 ** attempt)
    raise RuntimeError("unreachable")


def fetch_wikitext(title: str, get=_get) -> str:
    d = get(WP_API, {"action": "query", "prop": "revisions", "rvprop": "content", "rvslots": "main",
                     "titles": title, "redirects": 1, "format": "json", "formatversion": 2})
    page = d["query"]["pages"][0]
    if "revisions" not in page:
        raise LookupError(f"no such page: {title}")
    return page["revisions"][0]["slots"]["main"]["content"]


def fetch_html(title: str, get=_get) -> str:
    d = get(WP_API, {"action": "parse", "page": title, "prop": "text", "redirects": 1, "format": "json",
                     "formatversion": 2})
    return d["parse"]["text"]


# ---------------------------------------------------------------------------
# League and Champions League club tables (rendered HTML)
# ---------------------------------------------------------------------------

_TABLE_RE = re.compile(r'<table[^>]*class="[^"]*wikitable[^"]*"[^>]*>.*?</table>', re.S)
_ROW_RE = re.compile(r"<tr[^>]*>(.*?)</tr>", re.S)
_CELL_RE = re.compile(r"<t[hd][^>]*>(.*?)</t[hd]>", re.S)
_A_RE = re.compile(r'<a href="/wiki/([^"#?]+)"[^>]*>(.*?)</a>', re.S)
_ASSOC_RE = re.compile(r"Football[_ ](Association|Federation)|Association[_ ]of[_ ]Football", re.I)


def _text(fragment: str) -> str:
    return re.sub(r"\s+", " ", htmllib.unescape(re.sub(r"<[^>]+>", "", fragment))).strip()


def _links(cell: str) -> list[tuple[str, str]]:
    """(article title, label) for each link in a cell."""
    out = []
    for m in _A_RE.finditer(cell):
        target = htmllib.unescape(urllib.parse.unquote(m.group(1))).replace("_", " ")
        label = _text(m.group(2)) or target  # a flag image links with no text
        if label and not target.startswith(("File:", "Category:")):
            out.append((target, label))
    return out


def club_table(page_html: str, expected: int) -> list[tuple[str, str]]:
    """(article, label) of the clubs: the first wikitable with exactly `expected` rows that start with a club link."""
    for table in _TABLE_RE.findall(page_html):
        clubs = []
        for row in _ROW_RE.findall(table):
            for cell in _CELL_RE.findall(row)[:2]:
                links = [lk for lk in _links(cell) if not _ASSOC_RE.search(lk[0])]
                if links:
                    clubs.append(links[0])
                    break
        if len(clubs) == expected and len({a for a, _ in clubs}) == expected:
            return clubs
    return []


def ucl_table(page_html: str, expected: int = UCL_CLUBS) -> list[dict[str, str]]:
    """Rows article/label/assoc of the first table with `expected` clubs, each next to its football association."""
    for table in _TABLE_RE.findall(page_html):
        rows = []
        for row in _ROW_RE.findall(table):
            cells = _CELL_RE.findall(row)
            if len(cells) < 2:
                continue
            links = _links(cells[0])  # flag (association) and club name share the row header
            assoc = [lk for lk in links if _ASSOC_RE.search(lk[0])]
            club = [lk for lk in links if lk not in assoc]
            if assoc and club:
                rows.append({"article": club[0][0], "label": club[0][1], "assoc": assoc[0][0]})
        if len({r["article"] for r in rows}) == expected:
            return rows
    return []


ASSOC_COUNTRY = {
    "French Football Federation": "France", "German Football Association": "Germany",
    "Royal Spanish Football Federation": "Spain", "The Football Association": "England",
    "Italian Football Federation": "Italy", "Portuguese Football Federation": "Portugal",
    "Royal Belgian Football Association": "Belgium", "Royal Dutch Football Association": "Netherlands",
    "Norwegian Football Federation": "Norway", "Turkish Football Federation": "Turkey",
    "Ukrainian Association of Football": "Ukraine",
    "Football Association of the Czech Republic": "Czech Republic", "Slovak Football Association": "Slovakia",
    "Hellenic Football Federation": "Greece", "Austrian Football Association": "Austria",
    "Association of Football Federations of Azerbaijan": "Azerbaijan",
}

# ---------------------------------------------------------------------------
# Squad wikitext
# ---------------------------------------------------------------------------

PLAYER_TEMPLATES = ("fs player", "football squad player", "fb si player", "fs2 player", "fs player2")
_START_RE = re.compile(r"\{\{\s*(?:" + "|".join(re.escape(t) for t in PLAYER_TEMPLATES) + r")\s*\|", re.I)
_HEAD_RE = re.compile(r"^(={2,6})\s*(.*?)\s*\1\s*$", re.M)
_COMMENT_RE = re.compile(r"<!--.*?-->", re.S)
_INCLUDE = re.compile(r"squad|roster|players|first.?team", re.I)
_EXCLUDE = re.compile(r"loan|reserve|academy|youth|under|\bu-?\d\d\b|\bii\b|\bb team|\bnext pro|former|past|retired|"
                      r"notable|hall of|internationals|award|honou?rs|history|women|ladies|"
                      r"affiliat|farm|development|transfers|released|departed", re.I)
_LOAN_NEAR = re.compile(r"out on loan|on loan|loaned out|players out", re.I)
_BLOCK_START = re.compile(r"\{\{\s*(?:fs start|fb si start|football squad start|fs2 start)\b", re.I)
POS_MAP = {"GK": "GK", "G": "GK", "GOALKEEPER": "GK", "DF": "DF", "D": "DF", "DEF": "DF", "DEFENDER": "DF",
           "MF": "MF", "M": "MF", "MID": "MF", "MIDFIELDER": "MF", "FW": "FW", "F": "FW", "ST": "FW", "FWD": "FW",
           "FORWARD": "FW", "ATTACKER": "FW"}


def _balanced(text: str, start: int) -> tuple[str, int]:
    """Body of the {{ }} template starting at `start`, and the index after it."""
    depth, i = 0, start
    while i < len(text):
        two = text[i:i + 2]
        if two == "{{":
            depth += 1
            i += 2
        elif two == "}}":
            depth -= 1
            i += 2
            if depth == 0:
                return text[start + 2:i - 2], i
        else:
            i += 1
    return text[start + 2:], len(text)


def _heading_stack(headings: list[tuple[int, int, str]], offset: int) -> list[str]:
    stack: list[tuple[int, str]] = []
    for pos, level, title in headings:
        if pos > offset:
            break
        stack = [(lv, t) for lv, t in stack if lv < level] + [(level, title)]
    return [t for _, t in stack]


def _squad_section_ok(stack: list[str]) -> bool:
    return any(_INCLUDE.search(t) for t in stack) and not any(_EXCLUDE.search(t) for t in stack)


def _normalize_pos(raw: str) -> str:
    raw = re.sub(r"\{\{|\}\}|\[\[|\]\]", "", raw).strip().upper()
    raw = raw.split("|")[-1].split("/")[0].strip()
    return POS_MAP.get(raw, "")


def _sortname(name: str) -> str:
    """{{sortname|First|Last|Article|nolink=1}} as the wikilink it renders: [[Article|First Last]]."""
    m = re.fullmatch(r"\s*\{\{\s*sortname\s*\|(.*)\}\}\s*", name, re.I | re.S)
    if not m:
        return name
    pos = [a.strip() for a in m.group(1).split("|") if "=" not in a]
    named = {a.split("=", 1)[0].strip(): a.split("=", 1)[1].strip() for a in m.group(1).split("|") if "=" in a}
    full = " ".join(pos[:2]).strip()
    if named.get("nolink"):
        return full
    target = named.get("link") or (pos[2] if len(pos) > 2 and pos[2] else "")
    if not target and named.get("dab"):
        target = f"{full} ({named['dab']})"
    target = target or full
    return f"[[{target}|{full}]]"


def _headings(text: str) -> list[tuple[int, int, str]]:
    return [(m.start(), len(m.group(1)), re.sub(r"\[\[(?:[^\]|]*\|)?([^\]]*)\]\]", r"\1", m.group(2)))
            for m in _HEAD_RE.finditer(text)]


def parse_squad_templates(wikitext: str) -> list[dict[str, str]]:
    """Players of the current squad from the squad templates. Rows: name, enwiki (link target, '' if none),
    squad_number, position."""
    text = _COMMENT_RE.sub("", wikitext)
    headings = _headings(text)
    blocks = [m.start() for m in _BLOCK_START.finditer(text)]
    rows = []
    for m in _START_RE.finditer(text):
        if not _squad_section_ok(_heading_stack(headings, m.start())):
            continue
        # a loan sub-list inside the squad section is introduced by a line mentioning loans before its start template
        prev = [b for b in blocks if b < m.start()]
        if prev:
            last_head = max([p for p, _, _ in headings if p < prev[-1]] or [0])
            lead = text[max(last_head, prev[-1] - 250):prev[-1]]
            if _LOAN_NEAR.search(lead):
                continue
        body, _ = _balanced(text, m.start())
        params = wc._template_params(body)
        name = _sortname(params.get("name", ""))
        link = wc._link(name)
        label = wc._plain(name)
        if not label:
            continue
        rows.append({"name": (link[1] if link else label), "enwiki": link[0] if link else "",
                     "squad_number": re.sub(r"\D", "", params.get("no", "")),
                     "position": _normalize_pos(params.get("pos", ""))})
    return rows


def parse_squad_table(wikitext: str) -> list[dict[str, str]]:
    """Fallback: wikitable rows (number, position, linked name) inside a squad section."""
    text = _COMMENT_RE.sub("", wikitext)
    headings = _headings(text)
    rows = []
    for tm in re.finditer(r"\{\|.*?\n\|\}", text, re.S):
        if not _squad_section_ok(_heading_stack(headings, tm.start())):
            continue
        for chunk in re.split(r"\n\|-+[^\n]*", tm.group(0))[1:]:
            cells = [c.strip() for c in re.split(r"\n[|!]\s*|\|\|", chunk) if c.strip()]
            num = pos = ""
            link = None
            for c in cells:
                plain = wc._plain(c)
                if not num and re.fullmatch(r"\d{1,2}", plain):
                    num = plain
                elif not pos and len(plain) <= 3 and _normalize_pos(plain):
                    pos = _normalize_pos(plain)
                elif link is None and (pos or num):
                    for target, label in wc._LINK_RE.findall(c):
                        if not re.match(r"(File|Image|Category):", target) and not re.fullmatch(r"[A-Z]{2,3}", label or target):
                            link = (target.strip(), (label or target).strip())
                            break
            if link and (num or pos):
                rows.append({"name": link[1], "enwiki": link[0], "squad_number": num, "position": pos})
    return rows


_SECTION_RE = re.compile(r"\{\{#section(?:-h)?:\s*([^|{}]+?)\s*\|\s*([^|{}]+?)\s*\}\}", re.I)


def section_text(wikitext: str, heading: str) -> str:
    """The section `heading` of a page's wikitext, subsections included, under a synthetic '== heading ==' line."""
    text = _COMMENT_RE.sub("", wikitext)
    heads = _headings(text)
    for i, (pos, level, title) in enumerate(heads):
        if title.strip().lower() == heading.strip().lower():
            end = next((p for p, lv, _ in heads[i + 1:] if lv <= level), len(text))
            body = text[text.index("\n", pos) + 1:end] if "\n" in text[pos:] else ""
            return f"== {title} ==\n{body}"
    return ""


def expand_sections(wikitext: str, fetch=None) -> str:
    """Append the sections the page transcludes with {{#section-h:Page|Heading}} (MLS clubs keep their roster on
    the season article)."""
    fetch = fetch or fetch_wikitext
    extra = []
    for m in _SECTION_RE.finditer(_COMMENT_RE.sub("", wikitext)):
        page = fetch(m.group(1))
        # the heading named in the transclusion can be stale: fall back to the usual squad headings
        for heading in (m.group(2), "First-team squad", "First team squad", "Current squad", "Squad", "Roster"):
            sec = section_text(page, heading)
            if sec:
                extra.append(sec)
                break
    return wikitext + "\n" + "\n".join(extra)


def parse_squad(wikitext: str, fetch=None) -> list[dict[str, str]]:
    if _SECTION_RE.search(wikitext):
        wikitext = expand_sections(wikitext, fetch)
    rows = parse_squad_templates(wikitext)
    return rows if len(rows) >= 10 else (parse_squad_table(wikitext) or rows)


# ---------------------------------------------------------------------------
# Resolution
# ---------------------------------------------------------------------------


def resolve_titles(titles: list[str], get=_get) -> dict[str, str]:
    """enwiki title -> QID (redirects followed). Titles with no Wikidata item are absent."""
    out: dict[str, str] = {}
    uniq = sorted({t for t in titles if t})
    for i in range(0, len(uniq), BATCH):
        d = get(WP_API, {"action": "query", "prop": "pageprops", "ppprop": "wikibase_item",
                         "titles": "|".join(uniq[i:i + BATCH]), "redirects": 1, "format": "json", "formatversion": 2})
        q = d.get("query", {})
        alias = {}
        for n in q.get("normalized", []) + q.get("redirects", []):
            alias[n["from"]] = n["to"]
        qid_of = {p["title"]: p["pageprops"]["wikibase_item"] for p in q.get("pages", [])
                  if p.get("pageprops", {}).get("wikibase_item")}
        for t in uniq[i:i + BATCH]:
            cur, seen = t, set()
            while cur in alias and cur not in seen:
                seen.add(cur)
                cur = alias[cur]
            if cur in qid_of:
                out[t] = qid_of[cur]
    return out


def build_rows(club: str, players: list[dict[str, str]], qids: dict[str, str], wc_qids: set[str],
               seen: set[str] | None = None) -> tuple[list[dict[str, str]], list[str]]:
    """CSV rows for one club's players. Returns (rows, skipped names: no article/QID or already listed)."""
    seen = set() if seen is None else seen
    rows, skipped = [], []
    for p in players:
        qid = qids.get(p["enwiki"], "")
        if not qid:
            skipped.append(f"{club}: {p['name']} (no QID)")
            continue
        if qid in seen:
            skipped.append(f"{club}: {p['name']} ({qid} already listed)")
            continue
        seen.add(qid)
        rows.append({"qid": qid, "name": p["name"], "group": "current", "gender": "male",
                     "note": "wc2026" if qid in wc_qids else "", "team": club,
                     "squad_number": p["squad_number"], "position": p["position"], "club": club,
                     "enwiki": p["enwiki"]})
    return rows, skipped


def write_csv(path: Path, columns: list[str], rows: list[dict[str, str]]) -> None:
    with path.open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=columns, lineterminator="\n")
        w.writeheader()
        w.writerows(rows)


# ---------------------------------------------------------------------------
# Commands
# ---------------------------------------------------------------------------


def league_clubs(league: str) -> list[tuple[str, str]]:
    page, n = LEAGUES[league]
    clubs = club_table(fetch_html(page), n)
    if not clubs:
        raise SystemExit(f"{league}: no club table with {n} clubs found on {page}")
    return clubs


def ucl_clubs() -> list[dict[str, str]]:
    """The 36 league-phase clubs: team (spelled as in the league files), country, qid, enwiki."""
    rows = ucl_table(fetch_html(UCL_PAGE))
    if len(rows) != UCL_CLUBS:
        raise SystemExit(f"{UCL_PAGE}: {len(rows)} clubs found, expected {UCL_CLUBS}")
    names: dict[str, str] = {}  # club QID -> name used in the league files
    for league in LEAGUES:
        if not (LISTS / f"{league}.csv").exists():
            raise SystemExit(f"{league}.csv missing: build the four league files first")
        clubs = league_clubs(league)
        qids = resolve_titles([a for a, _ in clubs])
        names.update({qids[a]: label for a, label in clubs})
    qids = resolve_titles([r["article"] for r in rows])
    return [{"team": names.get(qids.get(r["article"], ""), r["label"]),
             "country": ASSOC_COUNTRY.get(r["assoc"], r["assoc"]), "qid": qids.get(r["article"], ""),
             "enwiki": r["article"]} for r in rows]


def build_squads(clubs: list[tuple[str, str]]) -> list[dict[str, str]]:
    """clubs: (club article, club name)."""
    wc_qids = {r["qid"] for r in wc.read_list(LISTS / "wc2026.csv")}
    per_club = []
    for article, club in clubs:
        players = parse_squad(fetch_wikitext(article))
        print(f"  {club}: {len(players)} players parsed", file=sys.stderr)
        per_club.append((club, players))
    qids = resolve_titles([p["enwiki"] for _, ps in per_club for p in ps])
    rows, skipped, seen = [], [], set()
    for club, players in per_club:
        r, s = build_rows(club, players, qids, wc_qids, seen)
        rows += r
        skipped += s
    rows, dropped = drop_non_footballers(rows)
    skipped += dropped
    for s in skipped:
        print("  SKIPPED", s, file=sys.stderr)
    return rows


def drop_non_footballers(rows: list[dict[str, str]], entities: dict[str, dict] | None = None
                         ) -> tuple[list[dict[str, str]], list[str]]:
    """Rows whose QID is not a human association football player on Wikidata (disambiguation pages, items without
    an occupation) are dropped, since league_squads.py would reject them. Returns (kept, dropped descriptions)."""
    entities = wc.fetch_entities([r["qid"] for r in rows]) if entities is None else entities
    kept, dropped = [], []
    for r in rows:
        errs = wc.check_entities([r], entities)
        if errs:
            dropped.append(f"{r['team']}: {r['name']} ({r['qid']}) dropped: {errs[0].split(': ', 1)[-1]}")
        else:
            kept.append(r)
    return kept, dropped


def p54_current(club_qids: list[str]) -> dict[str, set[str]]:
    """club QID -> QIDs with a P54 statement for it that has no P582 end time."""
    out: dict[str, set[str]] = {q: set() for q in club_qids}
    values = " ".join(f"wd:{q}" for q in club_qids)
    query = (f"SELECT ?p ?c WHERE {{ VALUES ?c {{ {values} }} ?p p:P54 ?s . ?s ps:P54 ?c . "
             "FILTER NOT EXISTS { ?s pq:P582 ?end } }")
    d = _get(SPARQL, {"query": query, "format": "json"})
    for b in d["results"]["bindings"]:
        out[b["c"]["value"].rsplit("/", 1)[1]].add(b["p"]["value"].rsplit("/", 1)[1])
    return out


def _read_ucl() -> list[dict[str, str]]:
    with (LISTS / "ucl2026_clubs.csv").open(encoding="utf-8", newline="") as f:
        return list(csv.DictReader(f))


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=(__doc__ or "").split("\n")[0])
    sub = ap.add_subparsers(dest="cmd", required=True)
    sub.add_parser("clubs").add_argument("league", choices=list(LEAGUES))
    sub.add_parser("build").add_argument("league", choices=[*LEAGUES, "ucl_extra"])
    sub.add_parser("ucl")
    sub.add_parser("p54").add_argument("league", choices=[*LEAGUES, "ucl_extra"])
    args = ap.parse_args(argv)

    if args.cmd == "clubs":
        for a, label in league_clubs(args.league):
            print(f"{label}\t{a}")
    elif args.cmd == "ucl":
        rows = ucl_clubs()
        write_csv(LISTS / "ucl2026_clubs.csv", UCL_COLUMNS, rows)
        print(f"{len(rows)} clubs written")
    elif args.cmd == "build":
        if args.league == "ucl_extra":
            inside = {r["team"] for lg in LEAGUES for r in wc.read_list(LISTS / f"{lg}.csv")}
            clubs = [(r["enwiki"], r["team"]) for r in _read_ucl() if r["team"] not in inside]
        else:
            clubs = [(a, label) for a, label in league_clubs(args.league)]
        rows = build_squads(clubs)
        write_csv(LISTS / f"{args.league}.csv", wc.COLUMNS, rows)
        print(f"{len(rows)} players, {len(clubs)} clubs written")
    elif args.cmd == "p54":
        rows = wc.read_list(LISTS / f"{args.league}.csv")
        teams = sorted({r["team"] for r in rows})
        if args.league == "ucl_extra":
            club_qid = {r["team"]: r["qid"] for r in _read_ucl()}
        else:
            clubs = league_clubs(args.league)
            q = resolve_titles([a for a, _ in clubs])
            club_qid = {label: q[a] for a, label in clubs}
        cur = p54_current([club_qid[t] for t in teams])
        for t in teams:
            mine = {r["qid"] for r in rows if r["team"] == t}
            theirs = cur[club_qid[t]]
            print(f"{t}: {len(mine)} listed, {len(theirs)} with current P54, "
                  f"{len(mine - theirs)} listed without P54, {len(theirs - mine)} P54 not listed")
    return 0


if __name__ == "__main__":
    sys.exit(main())

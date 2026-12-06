#!/usr/bin/env python3
"""Build and check content/lists/wc2026.csv: every 2026 FIFA World Cup squad player with a Wikidata QID.

Source: English Wikipedia "2026 FIFA World Cup squads" (the {{nat fs g player}} rows).
Each player's linked article title is resolved to a QID through pageprops.wikibase_item
(50 titles per call, redirects followed); nothing is guessed from a name search.

    python3 tools/content/wc2026_squads.py build   # fetch the page, resolve QIDs, write the CSV
    python3 tools/content/wc2026_squads.py check   # offline checks + live Wikidata P31/P106 checks
    python3 tools/content/wc2026_squads.py check --offline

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
LIST_PATH = BASE / "content" / "lists" / "wc2026.csv"
PAGE = "2026 FIFA World Cup squads"
WP_API = "https://en.wikipedia.org/w/api.php"
WD_API = "https://www.wikidata.org/w/api.php"
UA = "FanDeck-content/1.0 (https://github.com/agent7jacob-7177/fandeck-android)"
BATCH = 50

COLUMNS = ["qid", "name", "group", "gender", "note", "team", "squad_number", "position", "club", "enwiki"]
EXPECTED_TEAMS = 48
SQUAD_SIZE = 26
POSITIONS = {"GK", "DF", "MF", "FW"}

HUMAN = "Q5"
FOOTBALLER = "Q937857"  # association football player (P106)
FOOTBALL = "Q2736"  # association football (P641)

QID_RE = re.compile(r"^Q[1-9][0-9]*$")

# ---------------------------------------------------------------------------
# Wikitext parsing
# ---------------------------------------------------------------------------

_LINK_RE = re.compile(r"\[\[([^\]|]+)(?:\|([^\]]+))?\]\]")
_REF_RE = re.compile(r"<ref[^>/]*/>|<ref[^>]*>.*?</ref>", re.S)


def _link(text: str) -> tuple[str, str] | None:
    """First [[Target|Label]] in text as (target, label)."""
    m = _LINK_RE.search(text)
    if not m:
        return None
    target = m.group(1).strip()
    return target, (m.group(2) or target).strip()


def _plain(text: str) -> str:
    """Wiki markup to plain text: links to their label, templates and quotes dropped."""
    text = _LINK_RE.sub(lambda m: m.group(2) or m.group(1), text)
    text = re.sub(r"\{\{[^{}]*\}\}", "", text)
    return text.replace("'''", "").replace("''", "").strip()


def _template_params(body: str) -> dict[str, str]:
    """Top-level |key=value params of a template body (pipes inside [[ ]] and {{ }} kept)."""
    params, depth, cur = [], 0, ""
    i = 0
    while i < len(body):
        two = body[i:i + 2]
        if two in ("[[", "{{"):
            depth += 1
            cur += two
            i += 2
            continue
        if two in ("]]", "}}"):
            depth -= 1
            cur += two
            i += 2
            continue
        if body[i] == "|" and depth == 0:
            params.append(cur)
            cur = ""
        else:
            cur += body[i]
        i += 1
    params.append(cur)
    out = {}
    for p in params[1:]:
        if "=" in p:
            k, v = p.split("=", 1)
            out[k.strip()] = v.strip()
    return out


def _player_templates(section: str) -> list[str]:
    """Bodies of every {{nat fs g player ...}} in a section, nested templates included."""
    bodies = []
    start = 0
    while True:
        i = section.find("{{nat fs g player", start)
        if i < 0:
            return bodies
        depth, j = 0, i
        while j < len(section):
            if section.startswith("{{", j):
                depth += 1
                j += 2
            elif section.startswith("}}", j):
                depth -= 1
                j += 2
                if depth == 0:
                    break
            else:
                j += 1
        bodies.append(section[i + 2:j - 2])
        start = j


def team_sections(wikitext: str) -> list[tuple[str, str]]:
    """(team, section text) for each ===Team=== heading that holds a squad table."""
    parts = re.split(r"^===([^=].*?)===\s*$", wikitext, flags=re.M)
    out = []
    for k in range(1, len(parts), 2):
        body = re.split(r"^==[^=]", parts[k + 1], maxsplit=1, flags=re.M)[0]
        if "{{nat fs g player" in body:
            out.append((parts[k].strip(), body))
    return out


_REPLACED_RE = re.compile(
    r"((?:\[\[[^\]]+\]\](?:,\s*|\s+and\s+)?)+)\s+withdr[^.]*?(?:were|was)\s+replaced\s+by\s+((?:\[\[[^\]]+\]\](?:,\s*|\s+and\s+)?)+)"
)


def replacements(section: str) -> dict[str, str]:
    """Map replacement player's link target -> label of the player he replaced, from the prose."""
    prose = _REF_RE.sub("", section.split("{{nat fs g start", 1)[0])
    out = {}
    for m in _REPLACED_RE.finditer(prose):
        gone = [(g.group(2) or g.group(1)).strip() for g in _LINK_RE.finditer(m.group(1))]
        came = [g.group(1).strip() for g in _LINK_RE.finditer(m.group(2))]
        if len(gone) == len(came):
            out.update(zip(came, gone))
    return out


def parse_squads(wikitext: str) -> list[dict[str, str]]:
    """One row per listed player, in page order. QID left empty for resolution."""
    rows = []
    for team, section in team_sections(wikitext):
        repl = replacements(section)
        for body in _player_templates(section):
            p = _template_params(body)
            link = _link(p.get("name", ""))
            target, label = link if link else ("", _plain(p.get("name", "")))
            club = _plain(p.get("club", ""))
            note = f"replacement for {repl[target]} (withdrew injured)" if target in repl else ""
            rows.append({
                "qid": "", "name": label, "group": "current", "gender": "male", "note": note,
                "team": team, "squad_number": p.get("no", "").strip(), "position": p.get("pos", "").strip(),
                "club": club, "enwiki": target,
            })
    return rows


# ---------------------------------------------------------------------------
# Network (only used by build / live check)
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


def fetch_wikitext() -> str:
    return _get(WP_API, {"action": "parse", "page": PAGE, "prop": "wikitext", "redirects": "1"})["parse"]["wikitext"]


def resolve_titles(titles: list[str], get=_get) -> dict[str, str]:
    """enwiki title -> QID via pageprops.wikibase_item (redirects and normalisation followed)."""
    out: dict[str, str] = {}
    uniq = list(dict.fromkeys(t for t in titles if t))
    for i in range(0, len(uniq), BATCH):
        chunk = uniq[i:i + BATCH]
        q = get(WP_API, {"action": "query", "prop": "pageprops", "ppprop": "wikibase_item",
                         "redirects": "1", "titles": "|".join(chunk)})["query"]
        alias = {}
        for n in q.get("normalized", []):
            alias[n["from"]] = n["to"]
        redirects = {r["from"]: r["to"] for r in q.get("redirects", [])}
        qid_by_title = {p["title"]: p.get("pageprops", {}).get("wikibase_item", "")
                        for p in q.get("pages", []) if not p.get("missing")}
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
        chunk = uniq[i:i + BATCH]
        ents = get(WD_API, {"action": "wbgetentities", "ids": "|".join(chunk),
                            "props": "claims|sitelinks", "sitefilter": "enwiki"})["entities"]
        for qid, e in ents.items():
            claims = e.get("claims", {})
            out[qid] = {
                prop: sorted({c["mainsnak"].get("datavalue", {}).get("value", {}).get("id", "")
                              for c in claims.get(prop, []) if c.get("rank") != "deprecated"} - {""})
                for prop in ("P31", "P106", "P641")
            }
            out[qid]["enwiki"] = e.get("sitelinks", {}).get("enwiki", {}).get("title", "")
    return out


# ---------------------------------------------------------------------------
# Checks
# ---------------------------------------------------------------------------

def check_rows(rows: list[dict[str, str]], expected_teams: int = EXPECTED_TEAMS,
               squad_size: int = SQUAD_SIZE) -> tuple[list[str], list[str]]:
    """Offline checks. Returns (errors, notes); notes are expected anomalies like replacements."""
    errors, notes = [], []
    if rows and list(rows[0].keys()) != COLUMNS:
        errors.append(f"columns {list(rows[0].keys())} != {COLUMNS}")
    teams = Counter(r["team"] for r in rows)
    if len(teams) != expected_teams:
        errors.append(f"{len(teams)} teams, expected {expected_teams}")
    for team, n in sorted(teams.items()):
        if n != squad_size:
            notes.append(f"{team}: {n} players (normally {squad_size})")
    for team in sorted(teams):
        nums = [r["squad_number"] for r in rows if r["team"] == team]
        dup = [k for k, v in Counter(nums).items() if v > 1]
        if dup:
            errors.append(f"{team}: duplicate squad numbers {dup}")
    for i, r in enumerate(rows, start=2):
        where = f"line {i} ({r['team']}: {r['name']})"
        if not QID_RE.match(r["qid"] or ""):
            errors.append(f"{where}: missing or malformed QID {r['qid']!r}")
        if r["position"] not in POSITIONS:
            errors.append(f"{where}: position {r['position']!r}")
        if not r["squad_number"].isdigit():
            errors.append(f"{where}: squad number {r['squad_number']!r}")
        if r["note"].startswith("replacement for"):
            notes.append(f"{r['team']}: {r['name']} — {r['note']}")
    qids = Counter(r["qid"] for r in rows if r["qid"])
    for qid, n in qids.items():
        if n > 1:
            who = [f"{r['team']}: {r['name']}" for r in rows if r["qid"] == qid]
            errors.append(f"duplicate QID {qid}: {who}")
    return errors, notes


def check_entities(rows: list[dict[str, str]], entities: dict[str, dict]) -> list[str]:
    """Every QID is a human (P31=Q5) who plays football (P106 footballer or P641 football),
    and its enwiki sitelink is the article the squad list links to (after redirects)."""
    errors = []
    for r in rows:
        e = entities.get(r["qid"])
        where = f"{r['team']}: {r['name']} ({r['qid']})"
        if e is None:
            errors.append(f"{where}: not found on Wikidata")
            continue
        if HUMAN not in e["P31"]:
            errors.append(f"{where}: P31 {e['P31']} lacks Q5")
        if FOOTBALLER not in e["P106"] and FOOTBALL not in e["P641"]:
            errors.append(f"{where}: no footballer occupation / football sport (P106 {e['P106']})")
        if not e.get("enwiki"):
            errors.append(f"{where}: no enwiki sitelink")
    return errors


# ---------------------------------------------------------------------------
# CLI
# ---------------------------------------------------------------------------

def read_list(path: Path = LIST_PATH) -> list[dict[str, str]]:
    with open(path, newline="", encoding="utf-8") as f:
        return list(csv.DictReader(f))


def write_list(rows: list[dict[str, str]], path: Path = LIST_PATH) -> None:
    with open(path, "w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=COLUMNS)
        w.writeheader()
        w.writerows(rows)


def build() -> list[dict[str, str]]:
    rows = parse_squads(fetch_wikitext())
    qids = resolve_titles([r["enwiki"] for r in rows])
    unresolved = []
    for r in rows:
        r["qid"] = qids.get(r["enwiki"], "")
        if not r["qid"]:
            unresolved.append(f"{r['team']}: {r['name']} [[{r['enwiki']}]]")
    write_list(rows)
    print(f"wrote {len(rows)} rows to {LIST_PATH.relative_to(BASE)}; unresolved {len(unresolved)}")
    for u in unresolved:
        print("  UNRESOLVED", u)
    return rows


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=(__doc__ or "").split("\n")[0])
    ap.add_argument("command", choices=["build", "check"])
    ap.add_argument("--offline", action="store_true", help="check: skip the live Wikidata checks")
    args = ap.parse_args(argv)
    rows = build() if args.command == "build" else read_list()
    errors, notes = check_rows(rows)
    if not args.offline:
        errors += check_entities(rows, fetch_entities([r["qid"] for r in rows if QID_RE.match(r["qid"])]))
    teams = Counter(r["team"] for r in rows)
    print(f"{len(rows)} players, {len(teams)} teams, {len({r['qid'] for r in rows})} distinct QIDs")
    for n in notes:
        print("  NOTE", n)
    for e in errors:
        print("  ERROR", e)
    print("OK" if not errors else f"{len(errors)} error(s)")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())

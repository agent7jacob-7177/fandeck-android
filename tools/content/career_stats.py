#!/usr/bin/env python3
"""Fetch and parse the English Wikipedia football infobox of each featured-pack athlete (task 931).

Usage:
    python3 tools/content/career_stats.py fetch content/v1/soccer/pack.json   # cache wikitext + revid
    python3 tools/content/career_stats.py parse content/v1/soccer/pack.json   # print parsed infobox JSON

Raw API responses are cached under content/.cache/career_stats/ (git-ignored). The parser reads
`{{Infobox football biography}}`: years/clubs/caps/goals = club league matches; nationalyears/
nationalteam/nationalcaps/nationalgoals = senior international; youth* and manager* rows are skipped.
"""
from __future__ import annotations

import json
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
CACHE = ROOT / "content" / ".cache" / "career_stats"
API = "https://en.wikipedia.org/w/api.php"
UA = "FanDeckContentTools/1.0 (open-source fan-card app content pipeline; career stats check)"


def title_from_url(url: str) -> str:
    return urllib.parse.unquote(url.rsplit("/wiki/", 1)[1])


def fetch_wikitext(title: str, sleep: float = 2.0) -> dict:
    """Return {"title", "revid", "timestamp", "wikitext"} from the cache or the MediaWiki API."""
    CACHE.mkdir(parents=True, exist_ok=True)
    path = CACHE / (re.sub(r"[^A-Za-z0-9_.-]", "_", title) + ".json")
    if path.exists():
        return json.loads(path.read_text(encoding="utf-8"))
    qs = urllib.parse.urlencode({
        "action": "query", "prop": "revisions", "rvprop": "ids|timestamp|content", "rvslots": "main",
        "titles": title, "redirects": 1, "format": "json", "formatversion": 2})
    req = urllib.request.Request(f"{API}?{qs}", headers={"User-Agent": UA})
    for attempt in range(6):
        try:
            with urllib.request.urlopen(req, timeout=30) as resp:
                data = json.load(resp)
            break
        except urllib.error.HTTPError as e:
            if e.code != 429 or attempt == 5:
                raise
            time.sleep(float(e.headers.get("Retry-After") or 0) or 20 * (attempt + 1))
    page = data["query"]["pages"][0]
    rev = page["revisions"][0]
    out = {"title": page["title"], "revid": rev["revid"], "timestamp": rev["timestamp"],
           "wikitext": rev["slots"]["main"]["content"]}
    path.write_text(json.dumps(out, ensure_ascii=False), encoding="utf-8")
    time.sleep(sleep)
    return out


def fetch_many(titles: list[str], sleep: float = 1.5, batch: int = 25) -> dict[str, dict]:
    """{title: {"title", "revid", "timestamp", "wikitext"}} of the current revisions, uncached, many per request."""
    out: dict[str, dict] = {}
    for start in range(0, len(titles), batch):
        asked = {t.replace("_", " "): t for t in titles[start:start + batch]}
        params = {"action": "query", "prop": "revisions", "rvprop": "ids|timestamp|content", "rvslots": "main",
                  "titles": "|".join(asked), "redirects": 1, "format": "json", "formatversion": 2}
        more: dict = {}
        while True:
            data = _post(params | more)
            source: dict[str, str] = {}
            for step in data["query"].get("normalized", []) + data["query"].get("redirects", []):
                source[step["to"]] = source.get(step["from"], step["from"])
            for page in data["query"]["pages"]:
                title = asked.get(page["title"]) or asked.get(source.get(page["title"], ""))
                if title and page.get("revisions"):
                    rev = page["revisions"][0]
                    out[title] = {"title": page["title"], "revid": rev["revid"], "timestamp": rev["timestamp"],
                                  "wikitext": rev["slots"]["main"]["content"]}
            if "continue" not in data:
                break
            more = data["continue"]
        time.sleep(sleep)
    return out


def _post(params: dict) -> dict:
    """One MediaWiki API answer; waits when Wikipedia asks for it (429, 503)."""
    body = urllib.parse.urlencode(params).encode()
    for attempt in range(6):
        try:
            with urllib.request.urlopen(urllib.request.Request(API, data=body, headers={"User-Agent": UA}), timeout=120) as resp:
                return json.load(resp)
        except urllib.error.HTTPError as e:
            if e.code not in (429, 503) or attempt == 5:
                raise
            time.sleep(float(e.headers.get("Retry-After") or 0) or 20 * (attempt + 1))
    raise AssertionError("unreachable")


def _infobox(wikitext: str) -> str | None:
    m = re.search(r"\{\{\s*Infobox (football biography|footballer)", wikitext, re.I)
    if not m:
        return None
    depth, i = 0, m.start()
    while i < len(wikitext):
        if wikitext.startswith("{{", i):
            depth += 1
            i += 2
        elif wikitext.startswith("}}", i):
            depth -= 1
            i += 2
            if depth == 0:
                return wikitext[m.start():i]
        else:
            i += 1
    return None


def _params(box: str) -> dict[str, str]:
    """Top-level `| key = value` pairs (nested templates and links kept intact)."""
    params: dict[str, str] = {}
    depth, cur, parts = 0, [], []
    body = box[2:-2]
    i = 0
    while i < len(body):
        two = body[i:i + 2]
        if two in ("{{", "[["):
            depth += 1
            cur.append(two)
            i += 2
        elif two in ("}}", "]]"):
            depth -= 1
            cur.append(two)
            i += 2
        elif body[i] == "|" and depth == 0:
            parts.append("".join(cur))
            cur = []
            i += 1
        else:
            cur.append(body[i])
            i += 1
    parts.append("".join(cur))
    for part in parts[1:]:
        if "=" in part:
            k, v = part.split("=", 1)
            params[k.strip().lower()] = re.sub(r"<!--.*?-->", "", v, flags=re.S).strip()
    return params


def _int(value: str | None) -> int | None:
    """An infobox number; None for blanks, '?' or anything that is not a plain integer."""
    if value is None:
        return None
    v = re.sub(r"<ref.*?(</ref>|/>)", "", value, flags=re.S)
    v = re.sub(r"\[\[(?:[^\]|]*\|)?([^\]]*)\]\]", r"\1", v)
    v = re.sub(r"\{\{[^}]*\}\}", "", v).replace(",", "").strip()
    return int(v) if re.fullmatch(r"\d+", v) else None


def _text(value: str | None) -> str:
    v = re.sub(r"<ref.*?(</ref>|/>)", "", value or "", flags=re.S)
    v = re.sub(r"\[\[(?:[^\]|]*\|)?([^\]]*)\]\]", r"\1", v)
    return re.sub(r"\s+", " ", re.sub(r"\{\{[^}]*\}\}|<[^>]+>", "", v)).strip()


def _link(value: str | None) -> str | None:
    """Target page of the first [[wikilink]] in an infobox cell (the club's article), None without one."""
    m = re.search(r"\[\[([^\]|#]+)", value or "")
    return m.group(1).strip().replace("_", " ") if m else None


def parse_infobox(wikitext: str) -> dict:
    """{"clubs": [...], "national": [...], "pcupdate", "ntupdate", "totalcaps", "totalgoals"}."""
    box = _infobox(wikitext)
    if box is None:
        return {"clubs": [], "national": []}
    p = _params(box)

    def get(*names: str) -> str | None:
        return next((p[n] for n in names if n in p), None)

    clubs, national = [], []
    for n in range(1, 60):
        if f"clubs{n}" in p:
            clubs.append({"n": n, "years": _text(p.get(f"years{n}")), "team": _text(p[f"clubs{n}"]),
                          "link": _link(p[f"clubs{n}"]), "loan": "loan" in p[f"clubs{n}"].lower() or "→" in p[f"clubs{n}"],
                          "apps": _int(p.get(f"caps{n}")), "goals": _int(p.get(f"goals{n}")),
                          "raw_caps": p.get(f"caps{n}", ""), "raw_goals": p.get(f"goals{n}", "")})
        team = get(f"national_team{n}", f"nationalteam{n}")
        if team is not None:
            years = get(f"national_years{n}", f"nationalyears{n}")
            caps = get(f"national_caps{n}", f"nationalcaps{n}")
            goals = get(f"national_goals{n}", f"nationalgoals{n}")
            national.append({"n": n, "years": _text(years), "team": _text(team), "apps": _int(caps),
                             "goals": _int(goals), "raw_caps": caps or "", "raw_goals": goals or ""})
    return {"clubs": clubs, "national": national,
            "club_update": _text(get("club_update", "pcupdate")),
            "national_update": _text(get("national_team_update", "ntupdate")),
            "totalcaps": _int(get("total_caps", "totalcaps")), "totalgoals": _int(get("total_goals", "totalgoals"))}


def main(argv: list[str]) -> None:
    if len(argv) < 2 or argv[0] not in ("fetch", "parse"):
        sys.exit(__doc__)
    pack = json.loads((ROOT / argv[1]).read_text(encoding="utf-8"))
    out = {}
    for ath in pack["athletes"]:
        url = (ath.get("links") or {}).get("wikipedia")
        if not url:
            print(f"no wikipedia link: {ath['id']}", file=sys.stderr)
            continue
        w = fetch_wikitext(title_from_url(url))
        out[ath["id"]] = {"name": ath["name"], "title": w["title"], "revid": w["revid"],
                          "timestamp": w["timestamp"], **parse_infobox(w["wikitext"])}
    if argv[0] == "parse":
        print(json.dumps(out, indent=1, ensure_ascii=False))
    else:
        print(f"cached {len(out)} pages in {CACHE}")


if __name__ == "__main__":
    main(sys.argv[1:])


# ---------------------------------------------------------------------------
# Wikidata side: P54 spells with P1350 (matches) / P1351 (goals) qualifiers, and any dates
# ---------------------------------------------------------------------------

WD_API = "https://www.wikidata.org/w/api.php"


def fetch_wikidata_claims(qids: list[str], sleep: float = 2.0) -> dict:
    """{qid: {"revid", "p54": [{team_id, start, end, apps, goals, point_in_time, retrieved}]}} (cached)."""
    CACHE.mkdir(parents=True, exist_ok=True)
    out = {}
    for i in range(0, len(qids), 25):
        chunk = qids[i:i + 25]
        path = CACHE / f"wd_{'_'.join(chunk[:1])}_{len(chunk)}.json"
        if path.exists():
            data = json.loads(path.read_text(encoding="utf-8"))
        else:
            qs = urllib.parse.urlencode({"action": "wbgetentities", "ids": "|".join(chunk), "props": "claims|info",
                                         "format": "json"})
            req = urllib.request.Request(f"{WD_API}?{qs}", headers={"User-Agent": UA})
            with urllib.request.urlopen(req, timeout=60) as resp:
                data = json.load(resp)
            path.write_text(json.dumps(data, ensure_ascii=False), encoding="utf-8")
            time.sleep(sleep)
        for qid, ent in data["entities"].items():
            spells = []
            for st in ent.get("claims", {}).get("P54", []):
                q = st.get("qualifiers", {})

                def val(prop):
                    snaks = q.get(prop) or []
                    v = snaks[0].get("datavalue", {}).get("value") if snaks else None
                    if isinstance(v, dict):
                        return v.get("amount") or v.get("time")
                    return v
                retrieved = [r["snaks"]["P813"][0]["datavalue"]["value"]["time"] for r in st.get("references", [])
                             if "P813" in r.get("snaks", {})]
                spells.append({"team_id": st["mainsnak"].get("datavalue", {}).get("value", {}).get("id"),
                               "start": val("P580"), "end": val("P582"), "apps": val("P1350"), "goals": val("P1351"),
                               "point_in_time": val("P585"), "retrieved": retrieved})
            out[qid] = {"revid": ent.get("lastrevid"), "modified": ent.get("modified"), "p54": spells}
    return out

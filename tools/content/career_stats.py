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

import html
import json
import random
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from collections import Counter, defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
CACHE = ROOT / "content" / ".cache" / "career_stats"
API = "https://en.wikipedia.org/w/api.php"
UA = "FanDeckContentTools/1.0 (open-source fan-card app content pipeline; career stats check)"


def title_from_url(url: str) -> str:
    return urllib.parse.unquote(url.rsplit("/wiki/", 1)[1])


def cache_path(title: str) -> Path:
    return CACHE / (re.sub(r"[^A-Za-z0-9_.-]", "_", title) + ".json")


def fetch_wikitext(title: str, sleep: float = 2.0) -> dict:
    """Return {"title", "revid", "timestamp", "wikitext"} from the cache or the MediaWiki API."""
    CACHE.mkdir(parents=True, exist_ok=True)
    path = cache_path(title)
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


def fetch_cached(titles: list[str], sleep: float = 2.0, batch: int = 25) -> dict[str, dict]:
    """Return {title: {"title", "revid", "timestamp", "wikitext"}} using CACHE and batching uncached titles."""
    CACHE.mkdir(parents=True, exist_ok=True)
    out: dict[str, dict] = {}
    missing: list[str] = []
    for t in dict.fromkeys(titles):
        p = cache_path(t)
        if p.exists():
            out[t] = json.loads(p.read_text(encoding="utf-8"))
        else:
            missing.append(t)
    if missing:
        fetched = fetch_many(missing, sleep=sleep, batch=batch)
        for t, data in fetched.items():
            cache_path(t).write_text(json.dumps(data, ensure_ascii=False), encoding="utf-8")
            out[t] = data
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
    m = re.search(r"\{\{\s*Infobox (football biography|footballer|soccer biography)", wikitext, re.I)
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
    v = html.unescape(re.sub(r"\{\{[^}]*\}\}|<[^>]+>", "", v))
    return re.sub(r"\s+", " ", v).strip()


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


NON_SENIOR_NAT = re.compile(
    r"\b(u-?\d+|under-\d+|olympic|youth|b|c|a'|a2|xi|amateur|schoolboy|universiade)\b", re.I
)


def _parse_years(years: str) -> tuple[str | None, str | None]:
    """Parse infobox years ('2021–', '2018–2022', '2024') into (start, end)."""
    y = years.strip()
    m = re.match(r"^(\d{4})\s*([–-])\s*(\d{4}|present)?$", y, re.I)
    if m:
        start = m.group(1)
        end_raw = m.group(3)
        end = None if not end_raw or end_raw.lower() == "present" else end_raw
        return start, end
    m_single = re.match(r"^(\d{4})$", y)
    if m_single:
        return m_single.group(1), m_single.group(1)
    return None, None


def _canonical_national_teams(drafts: list[dict]) -> dict[str, tuple[str, str]]:
    """Map squad country name -> most common (team_id, team_name) from existing national spells."""
    counts: dict[str, Counter] = defaultdict(Counter)
    for d in drafts:
        sq = d.get("team")
        if not sq:
            continue
        for t in d.get("teams", []):
            if t.get("kind") == "national" and t.get("team_id") and t.get("team_name"):
                counts[sq][(t["team_id"], t["team_name"])] += 1
    return {sq: c.most_common(1)[0][0] for sq, c in counts.items()}


def _match_senior_national(info: dict, team_name: str) -> dict | None:
    """Return the unique senior national infobox row matching team_name, or None."""
    import refresh_totals as rt
    import wikidata_map as wm

    stub = {"team_name": team_name, "kind": "national"}
    hits = [
        r for r in info.get("national", [])
        if not NON_SENIOR_NAT.search(r["team"])
        and wm.is_senior_team(r["team"])
        and rt.same_team(stub, r)
    ]
    return hits[0] if len(hits) == 1 else None


def fill_wc2026_national(drafts_dir: Path | None = None, dry_run: bool = False) -> dict:
    """Fill missing senior national spells/stats in soccer-wc2026 drafts from cached infoboxes.

    Never touches spells that already have numbers. Returns summary with filled and still_missing lists.
    """
    import all_competitions as ac
    import refresh_totals as rt
    import wikidata_map as wm

    d_dir = drafts_dir or (ROOT / "content" / "athletes" / "soccer-wc2026")
    paths = sorted(d_dir.glob("Q*.json"))
    drafts = [json.loads(p.read_text(encoding="utf-8")) for p in paths]
    canon = _canonical_national_teams(drafts)

    filled: list[dict] = []
    still_missing: list[dict] = []
    skipped_has_stats = 0

    for p, d in zip(paths, drafts):
        sq = d.get("team", "")
        if sq not in canon:
            still_missing.append({"id": d["id"], "name": d["name"], "team": sq, "reason": "no canonical national team"})
            continue
        tid, tname = canon[sq]
        nats = [t for t in d.get("teams", []) if t.get("kind") == "national"]
        matching_existing = [
            t for t in nats
            if t.get("team_id") == tid or rt.same_team({"team_name": tname, "kind": "national"}, {"team": t.get("team_name", "")})
        ]
        if any(bool(t.get("stats")) for t in matching_existing):
            skipped_has_stats += 1
            continue

        url = (d.get("links") or {}).get("wikipedia", "")
        if not url:
            still_missing.append({"id": d["id"], "name": d["name"], "team": sq, "reason": "no Wikipedia link"})
            continue
        cp = cache_path(title_from_url(url))
        if not cp.exists():
            still_missing.append({"id": d["id"], "name": d["name"], "team": sq, "reason": "Wikipedia page not cached"})
            continue
        w = json.loads(cp.read_text(encoding="utf-8"))
        info = parse_infobox(w["wikitext"])
        row = _match_senior_national(info, tname)
        as_of = ac._parse_date_text(info.get("national_update") or "")

        if row is None:
            still_missing.append({
                "id": d["id"], "name": d["name"], "team": sq,
                "reason": "no senior national row in Wikipedia infobox (youth/uncapped)",
            })
            continue

        start, end = _parse_years(row["years"])
        if row["apps"] is None:
            if not matching_existing:
                spell: dict = {"team_id": tid, "team_name": tname, "kind": "national"}
                if start:
                    spell["start"] = start
                if end:
                    spell["end"] = end
                spell.update({"loan": False, "stats": {}, "source": "infobox", "as_of": as_of,
                              "source_url": url, "revid": w["revid"]})
                pos = next((i for i, t in enumerate(d["teams"])
                            if wm.date_key(t.get("start")) > wm.date_key(spell.get("start"))), len(d["teams"]))
                d["teams"].insert(pos, spell)
                if not dry_run:
                    p.write_text(json.dumps(d, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
            still_missing.append({
                "id": d["id"], "name": d["name"], "team": sq,
                "reason": "infobox national row has no caps/goals numbers",
            })
            continue

        goals = row["goals"] if row["goals"] is not None else 0
        stats = {"appearances": row["apps"], "goals": goals}
        action = "updated" if matching_existing else "added"
        if matching_existing:
            target = matching_existing[0]
            if start and not target.get("start"):
                target["start"] = start
            if end and not target.get("end"):
                target["end"] = end
            target["stats"] = stats
            target["source"] = "infobox"
            target["as_of"] = as_of
            target["source_url"] = url
            target["revid"] = w["revid"]
        else:
            spell = {"team_id": tid, "team_name": tname, "kind": "national"}
            if start:
                spell["start"] = start
            if end:
                spell["end"] = end
            spell.update({"loan": False, "stats": stats, "source": "infobox",
                          "as_of": as_of, "source_url": url, "revid": w["revid"]})
            pos = next((i for i, t in enumerate(d["teams"])
                        if wm.date_key(t.get("start")) > wm.date_key(spell.get("start"))), len(d["teams"]))
            d["teams"].insert(pos, spell)

        if not dry_run:
            p.write_text(json.dumps(d, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

        filled.append({
            "id": d["id"], "name": d["name"], "team": sq, "action": action,
            "years": row["years"], "appearances": stats["appearances"], "goals": stats["goals"],
            "as_of": as_of, "revid": w["revid"],
        })

    return {
        "total": len(drafts),
        "skipped_has_stats": skipped_has_stats,
        "filled": filled,
        "still_missing": still_missing,
    }


def spot_check_national(pack_path: Path, n: int = 50, seed: int = 932) -> list[dict]:
    """Compare n random players' pack senior national stats against their cached Wikipedia infobox."""
    import refresh_totals as rt

    pack = json.loads(pack_path.read_text(encoding="utf-8"))
    athletes = pack["athletes"]
    rng = random.Random(seed)
    sample = rng.sample(athletes, min(n, len(athletes)))
    canon = _canonical_national_teams(athletes)
    rows = []
    for a in sample:
        sq = a.get("team", "")
        tid, tname = canon.get(sq, ("", sq))
        nats = [t for t in a.get("teams", []) if t.get("kind") == "national"
                and (t.get("team_id") == tid or rt.same_team({"team_name": tname, "kind": "national"}, {"team": t.get("team_name", "")}))]
        pack_apps = sum((t.get("stats") or {}).get("appearances", 0) or 0 for t in nats) if any(t.get("stats") for t in nats) else None
        pack_goals = sum((t.get("stats") or {}).get("goals", 0) or 0 for t in nats) if any(t.get("stats") for t in nats) else None
        url = (a.get("links") or {}).get("wikipedia", "")
        cp = cache_path(title_from_url(url)) if url else None
        wiki_apps, wiki_goals = None, None
        if cp and cp.exists():
            info = parse_infobox(json.loads(cp.read_text(encoding="utf-8"))["wikitext"])
            row = _match_senior_national(info, tname)
            if row:
                wiki_apps, wiki_goals = row["apps"], row["goals"]
        rows.append({
            "id": a["id"], "name": a["name"], "team": sq,
            "pack_apps": pack_apps, "pack_goals": pack_goals,
            "wiki_apps": wiki_apps, "wiki_goals": wiki_goals,
            "match": pack_apps == wiki_apps and pack_goals == wiki_goals,
        })
    return rows


def main(argv: list[str]) -> None:
    if not argv or argv[0] not in ("fetch", "parse", "fill-wc2026", "spot-check"):
        sys.exit(__doc__)
    if argv[0] == "fill-wc2026":
        dry = "--dry-run" in argv[1:]
        report_idx = argv.index("--report-md") if "--report-md" in argv else -1
        res = fill_wc2026_national(dry_run=dry)
        print(f"total={res['total']} skipped={res['skipped_has_stats']} "
              f"filled={len(res['filled'])} still_missing={len(res['still_missing'])}")
        for m in res["still_missing"]:
            print(f"  missing: {m['id']} {m['name']} ({m['team']}): {m['reason']}")
        if report_idx != -1 and report_idx + 1 < len(argv):
            lines = [
                "# WC2026 Senior National Stats Fill Report (Task 932)\n",
                f"- Total players: {res['total']}",
                f"- Already had senior national stats (untouched): {res['skipped_has_stats']}",
                f"- Filled from English Wikipedia infobox: {len(res['filled'])}",
                f"- Still without numbers: {len(res['still_missing'])}\n",
                "## Still Without Numbers\n",
                "| QID | Name | Squad | Reason |",
                "|---|---|---|---|",
            ]
            for m in res["still_missing"]:
                lines.append(f"| {m['id']} | {m['name']} | {m['team']} | {m['reason']} |")
            lines.extend([
                "\n## Players Filled\n",
                "| QID | Name | Squad | Action | Years | Caps | Goals | As Of | RevID |",
                "|---|---|---|---|---|---|---|---|---|",
            ])
            for f in res["filled"]:
                lines.append(
                    f"| {f['id']} | {f['name']} | {f['team']} | {f['action']} | {f['years']} "
                    f"| {f['appearances']} | {f['goals']} | {f['as_of'] or ''} | {f['revid']} |"
                )
            Path(argv[report_idx + 1]).write_text("\n".join(lines) + "\n", encoding="utf-8")
        return
    if len(argv) < 2:
        sys.exit(__doc__)
    if argv[0] == "spot-check":
        rows = spot_check_national(ROOT / argv[1])
        mismatches = sum(1 for r in rows if not r["match"])
        print(f"spot-check {len(rows)} players, mismatches={mismatches}")
        for r in rows:
            print(f"| {r['id']} | {r['name']} | {r['team']} | {r['pack_apps']}/{r['pack_goals']} | {r['wiki_apps']}/{r['wiki_goals']} | {'OK' if r['match'] else 'DIFF'} |")
        return
    pack = json.loads((ROOT / argv[1]).read_text(encoding="utf-8"))
    titles = [
        (ath["id"], title_from_url(ath["links"]["wikipedia"]))
        for ath in pack["athletes"]
        if (ath.get("links") or {}).get("wikipedia")
    ]
    for ath in pack["athletes"]:
        if not (ath.get("links") or {}).get("wikipedia"):
            print(f"no wikipedia link: {ath['id']}", file=sys.stderr)
    pages = fetch_cached([t for _, t in titles], sleep=2.0)
    out = {}
    for qid, title in titles:
        w = pages.get(title)
        if w is None:
            print(f"missing page: {qid} ({title})", file=sys.stderr)
            continue
        ath = next(a for a in pack["athletes"] if a["id"] == qid)
        out[qid] = {"name": ath["name"], "title": w["title"], "revid": w["revid"],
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

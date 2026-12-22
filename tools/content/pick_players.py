#!/usr/bin/env python3
"""Rank a sport's players by English Wikipedia page views, for the star pack lists (docs/MULTI_SPORT.md 4).

Usage:
    python3 tools/content/pick_players.py cricket --months 2025-12 2026-11 --out content/review/picks/cricket.csv

Candidates are the people Wikidata lists with the sport's occupation (P106) and an English article, above a
minimum number of Wikipedia languages. The output holds every candidate, most viewed first; choosing the 60
(balance of women and men, legends, roles) is an editor's step on top of it.
"""
from __future__ import annotations

import argparse
import csv
import json
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

UA = "FanDeckContentTools/1.0 (https://github.com/agent7jacob-7177/fandeck-android)"
# occupations (baseball files most pitchers under "baseball pitcher" only), minimum number of Wikipedia languages
SPORTS = {"cricket": ("wd:Q12299841", 8), "basketball": ("wd:Q3665646", 15), "tennis": ("wd:Q10833314", 20),
          "baseball": ("wd:Q10871364 wd:Q11336312", 5), "american_football": ("wd:Q19204627", 6)}
FIELDS = ["rank", "qid", "name", "gender", "born", "died", "views", "enwiki"]


def _get(url: str, data: bytes | None = None) -> dict | None:
    """The JSON answer; None for 404; waits on 429 and 5xx."""
    for attempt in range(6):
        try:
            req = urllib.request.Request(url, data=data, headers={"User-Agent": UA})
            with urllib.request.urlopen(req, timeout=90) as resp:
                return json.load(resp)
        except urllib.error.HTTPError as e:
            if e.code == 404:
                return None
            if e.code not in (429, 500, 502, 503, 504) or attempt == 5:
                raise
            time.sleep(float(e.headers.get("Retry-After") or 0) or 5 * (attempt + 1))
    raise AssertionError("unreachable")


def parse_candidates(rows: list[dict]) -> dict[str, dict]:
    out: dict[str, dict] = {}
    for r in rows:
        qid = r["p"]["value"].rsplit("/", 1)[1]
        gender = r.get("g", {}).get("value", "").rsplit("/", 1)[-1]
        out.setdefault(qid, {
            "qid": qid, "enwiki": urllib.parse.unquote(r["a"]["value"].rsplit("/wiki/", 1)[1]).replace("_", " "),
            "gender": {"Q6581072": "female", "Q6581097": "male"}.get(gender, ""),
            "born": r.get("dob", {}).get("value", "")[:4], "died": "yes" if "dod" in r else ""})
    return out


def candidates(sport: str) -> dict[str, dict]:
    occupation, languages = SPORTS[sport]
    query = f"""SELECT ?p ?a ?g ?dob ?dod WHERE {{ VALUES ?o {{ {occupation} }} ?p wdt:P106 ?o; wikibase:sitelinks ?n.
      FILTER(?n >= {languages}) ?a schema:about ?p; schema:isPartOf <https://en.wikipedia.org/>.
      OPTIONAL {{ ?p wdt:P21 ?g }} OPTIONAL {{ ?p wdt:P569 ?dob }} OPTIONAL {{ ?p wdt:P570 ?dod }} }}"""
    body = urllib.parse.urlencode({"query": query, "format": "json"}).encode()
    return parse_candidates(_get("https://query.wikidata.org/sparql", body)["results"]["bindings"])


def views(title: str, first: str, last: str) -> int:
    """Page views by people (not bots) from month `first` to month `last`, both included."""
    name = urllib.parse.quote(title.replace(" ", "_"), safe="")
    data = _get("https://wikimedia.org/api/rest_v1/metrics/pageviews/per-article/en.wikipedia/all-access/user/"
                f"{name}/monthly/{first.replace('-', '')}01/{last.replace('-', '')}28")
    return sum(i["views"] for i in data["items"]) if data else 0


def ranked(people: list[dict]) -> list[dict]:
    order = sorted(people, key=lambda p: (-p["views"], p["qid"]))
    return [{"rank": i, "name": p["enwiki"].split(" (")[0]} | p for i, p in enumerate(order, 1)]


def main(argv: list[str]) -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("sport", choices=SPORTS)
    ap.add_argument("--months", nargs=2, required=True, metavar=("FIRST", "LAST"))
    ap.add_argument("--out", required=True)
    args = ap.parse_args(argv)
    people = list(candidates(args.sport).values())
    with ThreadPoolExecutor(4) as pool:
        for person, n in zip(people, pool.map(lambda p: views(p["enwiki"], *args.months), people)):
            person["views"] = n
    path = Path(args.out)
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, FIELDS)
        w.writeheader()
        w.writerows(ranked(people))
    print(f"{args.sport}: {len(people)} candidates, {sum(p['gender'] == 'female' for p in people)} women")


if __name__ == "__main__":
    main(sys.argv[1:])

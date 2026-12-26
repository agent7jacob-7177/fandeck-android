#!/usr/bin/env python3
"""Golden articles for the two infobox and career-table parsers (tools/content/fixtures/stats/).

Usage:
    python3 tools/content/stats_fixtures.py record "Manuel Neuer" ...   # fetch, trim, write with the parsers' numbers

A fixture is {title, revid, timestamp, wikitext, expected}; the first four are what career_stats.py reads.
"""
from __future__ import annotations

import datetime
import json
import re
import sys
import unicodedata
from pathlib import Path
from types import SimpleNamespace

sys.path.insert(0, str(Path(__file__).resolve().parent))
import all_competitions as ac  # noqa: E402
import career_stats as cs  # noqa: E402

FIXTURES = Path(__file__).resolve().parent / "fixtures" / "stats"


def trim(wikitext: str) -> str:
    """The infobox and the Career statistics section, unchanged: all the two parsers look at."""
    box = cs._infobox(wikitext)
    if box is None:
        raise ValueError("no football infobox")
    section = ac._career_statistics_section(wikitext)
    return box + "\n" + ("" if section is None else f"\n== Career statistics =={section.rstrip()}\n")


def expected(article: dict) -> dict:
    """What the Python parsers give for the article, with "today" fixed to the revision's date."""
    text = article["wikitext"]
    day = article["timestamp"][:10]
    box = cs.parse_infobox(text)
    for rows in (box["clubs"], box["national"]):
        for row in rows:
            del row["raw_caps"], row["raw_goals"]
    url = "https://en.wikipedia.org/wiki/" + article["title"].replace(" ", "_")
    parsed = ac.parse_career_stats(text, url, article["revid"], fetch_date=day)

    class RevisionDay(datetime.date):
        @classmethod
        def today(cls):
            return cls.fromisoformat(day)

    real = ac.datetime
    ac.datetime = SimpleNamespace(date=RevisionDay)
    try:
        problem = None if parsed is None else ac.missing_seasons(parsed, text)
    finally:
        ac.datetime = real
    return {"infobox": box, "all_competitions": None if parsed is None else ac.block(parsed), "table_problem": problem}


def slug(title: str) -> str:
    plain = unicodedata.normalize("NFKD", title.translate(str.maketrans("Øøİıł", "OoIil")))
    return re.sub(r"[^a-z0-9]+", "_", plain.encode("ascii", "ignore").decode().lower()).strip("_")


def record(titles: list[str]) -> None:
    FIXTURES.mkdir(parents=True, exist_ok=True)
    pages = cs.fetch_many(titles)
    for title in titles:
        page = pages[title]
        article = dict(page, wikitext=trim(page["wikitext"]))
        if expected(article) != expected(page):
            raise ValueError(f"{title}: trimming changes the numbers")
        article["expected"] = expected(article)
        path = FIXTURES / f"{slug(page['title'])}.json"
        path.write_text(json.dumps(article, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
        print(f"{path.name}: revid {page['revid']}, {len(article['wikitext'])} characters")


if __name__ == "__main__":
    if len(sys.argv) < 3 or sys.argv[1] != "record":
        sys.exit(__doc__)
    record(sys.argv[2:])

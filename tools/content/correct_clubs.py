#!/usr/bin/env python3
"""Correct the clubs of players whose running club spell is out of date (task 3071).

Usage:
    python3 tools/content/correct_clubs.py [--dry-run] [--pages DIR] [--report FILE]

Compares every soccer player of the published packs with the open row of the English Wikipedia infobox. Where the
open club differs, the old spell gets its end (and the row's numbers), and every later senior club row becomes a
spell, the item taken from the row's link. A player is left alone, and listed, when anything has two readings or
the numbers do not fit the career total.

Writes: featured players into content/overrides/soccer.json (their drafts keep the raw Wikidata data), everyone
else into the drafts, and both into the pack files. No pack_version is raised.
--pages DIR: articles and link items are read from DIR, and fetched into it when missing.
A second run changes nothing. Exit code: 0 = no change, 10 = files changed.
"""
from __future__ import annotations

import argparse
import copy
import datetime
import json
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import all_competitions as ac  # noqa: E402
import career_stats as cs  # noqa: E402
import fetch  # noqa: E402
import refresh_totals as rt  # noqa: E402
import stats_json  # noqa: E402
from overrides import apply_overrides  # noqa: E402
from wikidata_map import date_key, is_senior_team, merge_same_club  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
BATCH = 50
YEARS = re.compile(r"^(\d{4})(\s*[–-]\s*(\d{4})?)?$")


class LeftAlone(Exception):
    """Why a player whose open club differs is not corrected."""


def years(row: dict) -> tuple[str, str | None] | None:
    """(start, end) of an infobox row, end None while it runs; None when the cell is anything else."""
    m = YEARS.match(row["years"].strip())
    if not m:
        return None
    return m[1], (m[3] if m[2] else m[1])


def senior_rows(box: dict) -> list[dict]:
    return [r for r in box["clubs"] if is_senior_team(r["team"]) and is_senior_team(r["link"] or "")]


def open_rows(box: dict, year: int) -> list[dict]:
    """The running senior club rows. A row that starts after the revision's year is an announcement."""
    found = [r for r in senior_rows(box) if r["years"].rstrip().endswith(("–", "-"))]
    return [r for r in found if not ((years(r) or ("0",))[0] > str(year))]


def open_spells(athlete: dict) -> list[dict]:
    return [t for t in athlete.get("teams", [])
            if t["kind"] == "club" and not t.get("end") and is_senior_team(t["team_name"])]


def is_club(spell: dict, row: dict, items: dict) -> bool:
    """The row's team is the spell's: the same item behind the link, or a name refresh_totals.py matches."""
    return items.get(row["link"]) == spell["team_id"] or rt.same_team(spell, row)


def differs(athlete: dict, box: dict, year: int, items: dict) -> bool:
    """The infobox has a running club, and the pack has another one or none."""
    spells, rows = open_spells(athlete), open_rows(box, year)
    return bool(rows) and (not spells or not all(any(is_club(s, r, items) for r in rows) for s in spells))


def _numbers(row: dict) -> dict:
    if row["apps"] is None or row["goals"] is None:
        raise LeftAlone(f"row {row['years']} {row['team']}: appearances or goals are not a plain number")
    return {"appearances": row["apps"], "goals": row["goals"]}


def _loan(spell: dict, row: dict) -> bool:
    """Wikidata often has no word about a loan; the infobox row marks it."""
    return bool(spell.get("loan") or row["loan"])


def plan(athlete: dict, box: dict, year: int, items: dict, names: dict, labels: dict) -> dict:
    """{"close": [(old spell, start, end, stats, loan)], "add": [spell]} for a player who differs().

    An old spell without a start takes the row's, when its club has exactly one row and no other spell that year.
    """
    running = open_rows(box, year)
    if len(running) != 1:
        raise LeftAlone(f"{len(running)} open club rows: " + ", ".join(r["team"] for r in running))
    current = running[0]
    rows = senior_rows(box)
    clubs = [t for t in athlete["teams"] if t["kind"] == "club" and is_senior_team(t["team_name"])]
    close, anchors = [], []
    for spell in open_spells(athlete):
        if is_club(spell, current, items):
            continue
        start = (spell.get("start") or "")[:4]
        of_club = [r for r in rows if items.get(r["link"]) == spell["team_id"]] or \
            [r for r in rows if rt.same_team(spell, r)]
        found = [r for r in of_club if years(r) and (not start or years(r)[0] == start)]
        if len(found) != 1 or (not start and len(of_club) != 1):
            what = f"starting {start}" if start else "(the pack's spell has no start)"
            raise LeftAlone(f"open spell {spell['team_name']}: {len(found)} of {len(of_club)} infobox rows of the club "
                            f"fit {what}")
        row = found[0]
        start, end = years(row)
        if not spell.get("start") and any(t is not spell and t["team_id"] == spell["team_id"]
                                          and (t.get("start") or "")[:4] == start for t in clubs):
            raise LeftAlone(f"{spell['team_name']}: an undated open spell beside one from {start}")
        if end is None or row["n"] > current["n"]:
            raise LeftAlone(f"open spell {spell['team_name']}: its row is not an earlier, finished one")
        stats = _numbers(row)
        if rt.lowered(spell.get("stats") or {}, stats):
            raise LeftAlone(f"{spell['team_name']}: the row has {stats}, fewer than the pack's {spell.get('stats')}")
        if row["n"] in anchors:
            raise LeftAlone(f"{row['team']} {row['years']}: two open spells of the pack fit this one row")
        close.append((copy.deepcopy(spell), spell.get("start") or start, end, stats, _loan(spell, row)))
        anchors.append(row["n"])

    if not open_spells(athlete):
        # No running club in the pack: what is missing starts after the last row the pack has.
        if not clubs:
            raise LeftAlone("the pack has no senior club at all: a missing career, not an out-of-date club")
        anchors = [r["n"] for r in rows if years(r) and r["n"] < current["n"] and any(
            is_club(t, r, items) and (t.get("start") or "")[:4] == years(r)[0] for t in clubs)]
        if not anchors:
            raise LeftAlone("no open club in the pack, and none of its clubs matches an earlier row")
        anchors = [max(anchors)]
    elif not anchors:
        raise LeftAlone("the pack also has the current club open beside another")

    add, seen = [], []
    for row in rows:
        if row["n"] <= min(anchors) or row["n"] > current["n"] or row["n"] in anchors:  # an anchor is a closed spell
            continue
        span = years(row)
        if span is None:
            raise LeftAlone(f"row {row['years']!r} {row['team']}: the years have no single reading")
        start, end = span
        same = [t for t in clubs if is_club(t, row, items)]
        undated = [t for t in same if not t.get("start") and not any(t == old for old, *_ in close)]
        if undated:
            # The pack has this spell, only without its start: it takes the row's, it is not added a second time.
            old = undated[0]
            if len(undated) != 1 or sum(r["link"] == row["link"] for r in rows) != 1 \
                    or (old.get("end") and old["end"][:4] != (end or "")) \
                    or any((t.get("start") or "")[:4] == start for t in same):
                raise LeftAlone(f"{row['team']} {row['years']}: the pack has this club without a start, and it has two readings")
            stats = _numbers(row)
            if rt.lowered(old.get("stats") or {}, stats):
                raise LeftAlone(f"{row['team']}: the row has {stats}, fewer than the pack's {old.get('stats')}")
            close.append((copy.deepcopy(old), start, old.get("end") or end, stats, _loan(old, row)))
            continue
        had = [t for t in same if _span(t) == (start, end or "") and t not in seen]
        if had:
            seen.append(had[0])
            continue
        # A loan and the permanent move can start in the same year; a spell no row accounts for is a second reading.
        spans = [years(r) for r in rows if r["link"] == row["link"]]
        if any(_span(t)[0] == start and (t.get("start"), t.get("end")) not in [(o.get("start"), o.get("end")) for o, *_ in close]
               and not any(y and _span(t) == (y[0], y[1] or "") for y in spans) for t in same):
            raise LeftAlone(f"{row['team']} {row['years']}: the pack's spell has other years")
        near = [t for t in same if t not in seen and (t.get("start") or "9999")[:4] <= (end or "9999")
                and start <= (t.get("end") or "9999")[:4] and t.get("end") != t.get("start")
                and not any(t == old for old, *_ in close)]
        if near:
            raise LeftAlone(f"{row['team']} {row['years']}: the pack has {near[0].get('start')}-{near[0].get('end', '')}")
        item = items.get(row["link"])
        if not item:
            raise LeftAlone(f"row {row['years']} {row['team']}: no link with a Wikidata item")
        # As the watcher names a new club: the known name, else the article's title when it matches, else the row's text.
        name = names.get(item) or next(
            (n for n in (labels.get(item), row["link"]) if n and rt.same_team({"kind": "club", "team_name": n}, row)),
            re.sub(r"^→\s*|\s*\(loan\)\s*$", "", row["team"]))
        if not rt.same_team({"kind": "club", "team_name": name}, row):
            raise LeftAlone(f"{row['team']}: its item {item} is named {name}, which the watcher would not match")
        names[item] = name
        spell = {"team_id": item, "team_name": name, "kind": "club", "start": start, "loan": row["loan"],
                 "stats": _numbers(row)}
        if end is not None:
            spell["end"] = end
        add.append(spell)
    if not any(s["team_id"] == items.get(current["link"]) and not s.get("end") for s in add) \
            and not any(is_club(t, current, items) for t in open_spells(athlete)):
        raise LeftAlone(f"the open row {current['years']} {current['team']} would not become a spell")
    return {"close": close, "add": add}


def apply_plan(athlete: dict, change: dict) -> dict:
    """A copy with the plan applied to whatever of it is still missing."""
    out = copy.deepcopy(athlete)
    teams = out["teams"]
    for old, start, end, stats, loan in change["close"]:
        for t in [t for t in teams if _key(t) == _key(old) and (not t.get("start") or not t.get("end"))]:
            t.update(start=start, stats=dict(stats), loan=loan)
            if end:
                t["end"] = end
    for spell in change["add"]:
        if not any(_key(t)[:2] == _key(spell)[:2] and _span(t) == _span(spell) for t in teams):
            teams.append(copy.deepcopy(spell))
    # The order of a pack (merge_same_club): by start, undated last.
    # Of two spells from one year, the running one comes last.
    teams.sort(key=lambda t: (date_key(t.get("start")), bool(t.get("start")) and not t.get("end")))
    return out


def _span(team: dict) -> tuple[str, str]:
    return (team.get("start") or "")[:4], (team.get("end") or "")[:4]


def _key(team: dict) -> tuple:
    return team.get("team_id"), team.get("kind"), team.get("start")


def check_totals(athlete: dict, after: dict, wikitext: str, box: dict) -> None:
    """The corrected spells have to fit the pack's all-competitions block and the article's career total."""
    if len(merge_same_club(after["teams"])) < len(merge_same_club(athlete["teams"])) + len(after["teams"]) - len(athlete["teams"]):
        raise LeftAlone("a new spell and one of the pack are one club under two Wikidata items")
    block = athlete.get("all_competitions") or {}
    card = [t for t in after["teams"] if t["kind"] in ac.CARD_STAT_KINDS and is_senior_team(t["team_name"])]
    goals = sum(t["stats"].get("goals", 0) for t in card)
    if block.get("goals") is not None and goals > block["goals"]:
        raise LeftAlone(f"card goals would be {goals}, all competitions {block['goals']}")
    for stat in ("appearances", "goals"):
        total = block.get(f"league_{stat}")
        league = sum(t["stats"].get(stat, 0) for t in card if t["kind"] == "club")
        if total is not None and league > total + max(3, 0.05 * total):
            raise LeftAlone(f"spells would have {league} league {stat}, the pack's block {total}")
    url = athlete["links"]["wikipedia"]
    parsed = ac.parse_career_stats(wikitext, url, 0, fetch_date=datetime.date.today().isoformat())
    problem = ac.missing_seasons(parsed, wikitext) if parsed else None
    if problem and problem.startswith("table has"):
        raise LeftAlone(f"career total does not fit: {problem}")


def correct(athlete: dict, wiki: dict, items: dict, names: dict, labels: dict) -> dict | None:
    """The plan for the player, None when the running club does not differ; LeftAlone when it is in doubt."""
    box = cs.parse_infobox(wiki["wikitext"])
    year = int(wiki["timestamp"][:4])
    if not differs(athlete, box, year, items):
        return None
    change = plan(athlete, box, year, items, names, labels)
    after = apply_plan(athlete, change)
    check_totals(athlete, after, wiki["wikitext"], box)
    return change


def override_entry(entry: dict | None, athlete: dict, change: dict, wiki: dict) -> dict:
    """The override entry with the plan's ops. The running spell gets an update op for refresh_totals.py."""
    out = copy.deepcopy(entry) if entry else {"name": athlete["name"]}
    out.update(source_url=athlete["links"]["wikipedia"], revid=wiki["revid"], revision_date=wiki["timestamp"][:10],
               retrieved=datetime.date.today().isoformat())
    ops = out.setdefault("teams", [])
    base = {"source": "infobox", "as_of": None}
    def running(spell: dict) -> None:
        # "end": None tells the spell from a loan at the same club that started the same year.
        ops.append({"op": "update", "match": {"team_id": spell["team_id"], "kind": "club", "start": spell["start"],
                                              "end": None},
                    "stats": spell["stats"], **base, "note": "running spell (correct_clubs.py)"})

    for old, start, end, stats, loan in change["close"]:
        match = {k: old.get(k) for k in ("team_id", "kind", "start", "end")}
        note = "start, end and numbers from the infobox row (correct_clubs.py)"
        if end:
            fields = {k: v for k, v in (("start", start), ("end", end), ("loan", loan)) if v != old.get(k)}
            ops.append({"op": "update", "match": match, "fields": fields, "stats": stats, **base, "note": note})
        else:
            # A running spell that gets its start: replaced, as validate_overrides() does not follow a changed start.
            spell = {**old, "start": start, "stats": stats, "loan": loan}
            ops += [{"op": "remove", "match": match, **base, "note": note},
                    {"op": "add", "team": spell, **base, "note": note}]
            running(spell)
    for spell in change["add"]:
        ops.append({"op": "add", "team": spell, **base,
                    "note": "infobox row missing in the pack (correct_clubs.py)"})
        if not spell.get("end"):
            running(spell)
    return out


def _cached(path: Path | None) -> dict:
    return json.loads(path.read_text(encoding="utf-8")) if path and path.exists() else {}


def load_articles(titles: dict[str, str], pages: Path | None) -> dict[str, dict]:
    """{qid: article}, at most one request at a time."""
    got = {}
    if pages:
        pages.mkdir(parents=True, exist_ok=True)
        got = {q: _cached(pages / f"{q}.json") for q in titles}
        got = {q: page for q, page in got.items() if page}
    missing = sorted({t for q, t in titles.items() if q not in got})
    fetched = cs.fetch_many(missing, batch=BATCH) if missing else {}
    for qid, title in titles.items():
        if title in fetched:
            got[qid] = fetched[title]
            if pages:
                rt.write_json(pages / f"{qid}.json", fetched[title])
    return got


def link_items(links: list[str], pages: Path | None) -> dict[str, str | None]:
    """{link title: Wikidata item of the article it leads to, or None}."""
    path = pages / "links.json" if pages else None
    known = _cached(path)
    missing = sorted(set(links) - set(known))
    for start in range(0, len(missing), BATCH):
        asked = missing[start:start + BATCH]
        data = cs._post({"action": "query", "prop": "pageprops", "ppprop": "wikibase_item", "titles": "|".join(asked),
                         "redirects": 1, "format": "json", "formatversion": 2})["query"]
        steps = {s["from"]: s["to"] for s in data.get("normalized", [])}
        redirects = {s["from"]: s["to"] for s in data.get("redirects", [])}
        found = {p["title"]: p.get("pageprops", {}).get("wikibase_item") for p in data["pages"]}
        for link in asked:
            title = steps.get(link, link)
            known[link] = found.get(redirects.get(title, title))
        time.sleep(1.5)
    if path and missing:
        rt.write_json(path, known)
    return known


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Correct out-of-date running clubs")
    parser.add_argument("--dry-run", action="store_true")
    parser.add_argument("--pages", type=Path, help="folder that keeps the articles and link items")
    parser.add_argument("--report", type=Path, help="write the players corrected and left alone here (JSON)")
    args = parser.parse_args(argv)
    content = ROOT / "content"
    athletes = stats_json.load_athletes(content / "v1")
    titles = {q: cs.title_from_url(a["links"]["wikipedia"]) for q, a in athletes.items()
              if (a.get("links") or {}).get("wikipedia")}
    articles = load_articles(titles, args.pages)
    # Items are needed only where a name does not already match.
    doubtful = {}
    for qid, wiki in articles.items():
        box = cs.parse_infobox(wiki["wikitext"])
        if differs(athletes[qid], box, int(wiki["timestamp"][:4]), {}):
            doubtful[qid] = box
    items = link_items([r["link"] for box in doubtful.values() for r in senior_rows(box) if r["link"]], args.pages)

    names = {t["team_id"]: t["team_name"] for a in athletes.values() for t in a.get("teams", []) if t["kind"] == "club"}
    unnamed = sorted({i for i in items.values() if i and i not in names})
    labels = fetch.fetch_labels(unnamed) if unnamed else {}

    plans, left = {}, {}
    for qid in sorted(doubtful):
        try:
            change = correct(athletes[qid], articles[qid], items, names, labels)
        except LeftAlone as why:
            left[qid] = str(why)
            continue
        if change:
            plans[qid] = change

    changed: list[Path] = []
    overrides_path = content / "overrides" / "soccer.json"
    overrides = json.loads(overrides_path.read_text(encoding="utf-8"))
    featured = {p.stem for p in (content / "athletes" / "soccer").glob("Q*.json")}

    def save(path: Path, data: dict, before: str) -> None:
        if json.dumps(data, sort_keys=True) != before:
            changed.append(path)
            if not args.dry_run:
                rt.write_json(path, data)

    before = json.dumps(overrides, sort_keys=True)
    for qid in sorted(set(plans) & featured):
        entry = overrides["athletes"].get(qid)
        entry = override_entry(entry, athletes[qid], plans[qid], articles[qid])
        draft = json.loads((content / "athletes" / "soccer" / f"{qid}.json").read_text(encoding="utf-8"))
        # The ops must give the same spells on the draft, or the next build_pack.py run would differ or fail.
        built = apply_overrides(draft, entry)
        want = apply_plan(athletes[qid], plans[qid])
        if list(map(_spell_view, built["teams"])) != list(map(_spell_view, want["teams"])):
            left[qid] = "featured player: the override on the draft would not give the corrected spells"
            del plans[qid]
            continue
        overrides["athletes"][qid] = entry
    save(overrides_path, overrides, before)

    def update(athlete: dict, pack: bool) -> None:
        qid = athlete["id"]
        if qid not in plans:
            return
        athlete["teams"] = apply_plan(athlete, plans[qid])["teams"]
        revid = articles[qid]["revid"]
        if pack or athlete.get("stats_revid") is not None:
            athlete["stats_revid"] = max(revid, athlete.get("stats_revid") or 0)
        else:
            athlete["stats_revid"] = revid

    for path in sorted((content / "athletes").glob("soccer*/Q*.json")):
        if path.stem in plans and path.stem not in featured:
            athlete = json.loads(path.read_text(encoding="utf-8"))
            before = json.dumps(athlete, sort_keys=True)
            update(athlete, False)
            save(path, athlete, before)
    index = json.loads((content / "v1" / "index.json").read_text(encoding="utf-8"))
    for ref in index["packs"] + index.get("extra_packs", []):
        if ref["sport"] != "soccer":
            continue
        path = content / "v1" / ref["path"]
        pack = json.loads(path.read_text(encoding="utf-8"))
        before = json.dumps(pack, sort_keys=True)
        for athlete in pack["athletes"]:
            update(athlete, True)
        save(path, pack, before)
        asset = ROOT / "app" / "src" / "main" / "assets" / "content" / ref["path"]
        if path in changed and asset.exists() and not args.dry_run:
            asset.write_bytes(path.read_bytes())

    report = {"players": len(athletes), "articles": len(articles), "differ": len(doubtful),
              "corrected": {q: {"name": athletes[q]["name"], **plans[q]} for q in plans},
              "left_alone": {q: {"name": athletes[q]["name"], "reason": why} for q, why in sorted(left.items())}}
    if args.report:
        rt.write_json(args.report, report)
    for qid, why in sorted(left.items()):
        print(f"LEFT {qid} {athletes[qid]['name']}: {why}")
    print(f"{len(athletes)} players, {len(articles)} articles, {len(plans)} corrected, {len(left)} left alone, "
          f"{len(changed)} files changed")
    return 10 if changed else 0


def _spell_view(team: dict) -> str:
    return json.dumps({k: team.get(k) for k in ("team_id", "kind", "start", "end", "loan", "stats")}, sort_keys=True)


if __name__ == "__main__":
    sys.exit(main())

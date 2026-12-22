#!/usr/bin/env python3
"""Refresh awards and birthplaces of every drafted soccer player from Wikidata (tasks 1827, 1829).

Usage:
    python3 tools/content/refresh_awards.py [--dry-run] [--claims DIR]

Rewrites only `awards` and `birth_place` in content/athletes/soccer*/<qid>.json, with the rules of
wikidata_map.py. Reviewed text, teams and stats stay as they are. A player whose new list is shorter than
the old one is HELD and keeps the old list, so an edit on Wikidata can't empty a card.
--claims reads DIR/<qid>.json (an entity with its P19 and P166 claims) instead of the network.
Afterwards rebuild with build_pack.py and rebuild_extras.py.
"""
from __future__ import annotations

import argparse
import collections
import json
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import career_stats as cs  # noqa: E402
from wikidata_map import _awards, _item_id, all_statements, birth_place  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
ATHLETES = ROOT / "content" / "athletes"
API = "https://www.wikidata.org/w/api.php"
BATCH = 40
# Labels the review dropped because they don't say which award it was (content/review/soccer_check.md).
VAGUE = {
    "gold medal", "silver medal", "bronze medal", "title of honor", "FIFPRO", "LFP Awards", "World Soccer Award",
    "Globe Soccer Awards", "UEFA Club Football Awards", "FIFA U-20 World Cup awards", "Best Young Player Award",
    "National Order of Merit", "Female football player of the year", "2015 FIFA Women's World Cup",
}
# Wikidata label -> the name on the cards.
RENAMED = {
    "European Golden boot": "European Golden Shoe",
    "List of most influential women in Catalonia": "Most influential women in Catalonia",
}


def reviewed_names(awards: list[dict], known: set[str]) -> list[dict]:
    """The awards under their card names, without vague labels unless the card has them already."""
    named = [dict(a, name=RENAMED.get(a["name"], a["name"])) for a in awards]
    return [a for a in named if a["name"] not in VAGUE or a["name"] in known]


def _get(params: dict) -> dict:
    """One Wikidata API answer; waits when asked to (429, 503)."""
    body = urllib.parse.urlencode(params | {"action": "wbgetentities", "format": "json"}).encode()
    for attempt in range(8):
        try:
            request = urllib.request.Request(API, data=body, headers={"User-Agent": cs.UA})
            with urllib.request.urlopen(request, timeout=120) as resp:
                return json.load(resp)["entities"]
        except urllib.error.HTTPError as e:
            if e.code not in (429, 503) or attempt == 7:
                raise
            wait = min(60.0, float(e.headers.get("Retry-After") or 0) or 10 * (attempt + 1))
            print(f"Wikidata asks to wait ({e.code}), {wait:.0f} s", file=sys.stderr, flush=True)
            time.sleep(wait)
    raise AssertionError("unreachable")


def _batches(ids: list[str]):
    for start in range(0, len(ids), BATCH):
        yield ids[start:start + BATCH]


def load_entities(ids: list[str], claims: Path | None) -> dict[str, dict]:
    if claims:
        return {i: json.loads((claims / f"{i}.json").read_text(encoding="utf-8")) for i in ids if (claims / f"{i}.json").exists()}
    out: dict[str, dict] = {}
    for batch in _batches(ids):
        out.update(_get({"ids": "|".join(batch), "props": "claims"}))
        time.sleep(1)
    return out


def load_labels(entities: dict[str, dict]) -> dict[str, str]:
    """English (else language-neutral) labels of every award and birthplace."""
    ids = {_item_id(s["mainsnak"]) for e in entities.values() for p in ("P19", "P166") for s in all_statements(e, p)}
    labels: dict[str, str] = {}
    for batch in _batches(sorted(i for i in ids if i)):
        for i, entity in _get({"ids": "|".join(batch), "props": "labels", "languages": "en|mul"}).items():
            found = entity.get("labels", {})
            label = (found.get("en") or found.get("mul") or {}).get("value")
            if label:
                labels[i] = label
        time.sleep(1)
    return labels


def refresh(athlete: dict, entity: dict, labels: dict[str, str]) -> tuple[bool, str | None]:
    """Update `athlete` in place: (changed, reason its awards were held)."""
    before = (athlete.get("awards"), athlete.get("birth_place"))
    known = {a["name"] for a in athlete.get("awards") or []}
    awards, held = reviewed_names(_awards(entity, labels), known), None
    if len(awards) < len(athlete.get("awards") or []):
        held = f"awards {len(athlete['awards'])} -> {len(awards)}"
    else:
        athlete["awards"] = awards
    place = birth_place(entity, labels)
    if place and athlete.get("birth_place"):
        athlete["birth_place"] = place
    return before != (athlete.get("awards"), athlete.get("birth_place")), held


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Refresh awards and birthplaces from Wikidata")
    parser.add_argument("--dry-run", action="store_true")
    parser.add_argument("--claims", type=Path, help="folder with saved entities instead of the network")
    args = parser.parse_args(argv)

    files = sorted(p for d in ATHLETES.glob("soccer*") for p in d.glob("Q*.json"))
    athletes = [(p, json.loads(p.read_text(encoding="utf-8"))) for p in files]
    entities = load_entities(sorted({a["id"] for _, a in athletes}), args.claims)
    labels = load_labels(entities)
    counts: dict[str, collections.Counter] = collections.defaultdict(collections.Counter)
    for path, athlete in athletes:
        count = counts[path.parent.name]
        count["players"] += 1
        entity = entities.get(athlete["id"])
        if entity is None:
            count["no entity"] += 1
            continue
        old_count, old_place = len(athlete.get("awards") or []), athlete.get("birth_place")
        changed, held = refresh(athlete, entity, labels)
        if held:
            print(f"HELD {path.parent.name} {athlete['name']} ({athlete['id']}): {held}")
        if athlete.get("birth_place") != old_place:
            count["birthplaces changed"] += 1
            print(f"PLACE {athlete['name']}: {old_place} -> {athlete['birth_place']}")
        added = len(athlete.get("awards") or []) - old_count
        if added:
            count["players with more awards"] += 1
            count["awards added"] += added
        if changed:
            count["changed"] += 1
            if not args.dry_run:
                path.write_text(json.dumps(athlete, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    for name, count in counts.items():
        print(name, dict(count))
    return 0


if __name__ == "__main__":
    sys.exit(main())

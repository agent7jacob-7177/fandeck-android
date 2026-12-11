#!/usr/bin/env python3
"""Check a league roster list, content/lists/<league>.csv (docs/LEAGUE_PACKS.md, "Roster files").

Same columns as wc2026.csv; `team` and `club` are both the club name, and `note` contains `wc2026`
when the QID is also in wc2026.csv. The checks: the expected number of clubs, 18 to 40 players a
club, every row resolved to one QID that is a human (Q5) association football player, and no QID
twice in a file. Unresolved names are listed.

    python3 tools/content/league_squads.py --league epl             # offline checks + live Wikidata
    python3 tools/content/league_squads.py --league epl --offline

`ucl_extra` has no fixed club count (`--clubs N` sets one); its clubs must be among the `team`
column of content/lists/ucl2026_clubs.csv when that file exists.

The row and Wikidata checks are wc2026_squads.py's; tests run without network.
"""
from __future__ import annotations

import argparse
import sys
from collections import Counter
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import wc2026_squads as wc  # noqa: E402

LISTS_DIR = wc.BASE / "content" / "lists"
CLUB_COUNTS: dict[str, int | None] = {"mls": 30, "epl": 20, "laliga": 20, "bundesliga": 18, "ucl_extra": None}
SQUAD_MIN, SQUAD_MAX = 18, 40


def check_rows(rows: list[dict[str, str]], expected_clubs: int | None, wc_qids: set[str],
               allowed_clubs: set[str] | None = None) -> tuple[list[str], list[str]]:
    """Offline checks. Returns (errors, unresolved names)."""
    if not rows:
        return ["no rows"], []
    errors, unresolved = [], []
    if list(rows[0].keys()) != wc.COLUMNS:
        return [f"columns {list(rows[0].keys())} != {wc.COLUMNS}"], []
    clubs = Counter(r["team"] for r in rows)
    if expected_clubs is not None and len(clubs) != expected_clubs:
        errors.append(f"{len(clubs)} clubs, expected {expected_clubs}")
    for club, n in sorted(clubs.items()):
        if not SQUAD_MIN <= n <= SQUAD_MAX:
            errors.append(f"{club}: {n} players, expected {SQUAD_MIN}-{SQUAD_MAX}")
        if allowed_clubs is not None and club not in allowed_clubs:
            errors.append(f"{club}: not in ucl2026_clubs.csv")
    for i, r in enumerate(rows, start=2):
        where = f"line {i} ({r['team']}: {r['name']})"
        if not r["qid"]:
            unresolved.append(f"{r['team']}: {r['name']} [[{r['enwiki']}]]")
        elif not wc.QID_RE.match(r["qid"]):
            errors.append(f"{where}: malformed QID {r['qid']!r}")
        if not r["team"] or r["team"] != r["club"]:
            errors.append(f"{where}: team {r['team']!r} and club {r['club']!r} must be the same club name")
        if ("wc2026" in r["note"]) != (r["qid"] in wc_qids):
            errors.append(f"{where}: note {r['note']!r} does not match membership of wc2026.csv")
    for qid, n in Counter(r["qid"] for r in rows if r["qid"]).items():
        if n > 1:
            who = [f"{r['team']}: {r['name']}" for r in rows if r["qid"] == qid]
            errors.append(f"duplicate QID {qid}: {who}")
    if unresolved:
        errors.append(f"{len(unresolved)} unresolved name(s)")
    return errors, unresolved


def _column(path: Path, name: str) -> set[str] | None:
    return {r[name] for r in wc.read_list(path) if r.get(name)} if path.exists() else None


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=(__doc__ or "").split("\n")[0])
    ap.add_argument("--league", required=True, choices=list(CLUB_COUNTS))
    ap.add_argument("--clubs", type=int, help="expected number of clubs, instead of the league's")
    ap.add_argument("--offline", action="store_true", help="skip the live Wikidata checks")
    args = ap.parse_args(argv)
    path = LISTS_DIR / f"{args.league}.csv"
    if not path.exists():
        print(f"ERROR {path} does not exist")
        return 1
    rows = wc.read_list(path)
    allowed = _column(LISTS_DIR / "ucl2026_clubs.csv", "team") if args.league == "ucl_extra" else None
    errors, unresolved = check_rows(rows, args.clubs or CLUB_COUNTS[args.league],
                                    _column(LISTS_DIR / "wc2026.csv", "qid") or set(), allowed)
    if not args.offline:
        found = [r for r in rows if wc.QID_RE.match(r.get("qid") or "")]
        errors += wc.check_entities(found, wc.fetch_entities([r["qid"] for r in found]))
    print(f"{len(rows)} players, {len({r.get('team') for r in rows})} clubs")
    for name in unresolved:
        print("  UNRESOLVED", name)
    for e in errors:
        print("  ERROR", e)
    print("OK" if not errors else f"{len(errors)} error(s)")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())

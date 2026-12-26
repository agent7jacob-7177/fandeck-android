#!/usr/bin/env python3
"""Generate stats.json for FanDeck Phase 2 (change watcher + near-real-time alerts).

Usage:
    python3 tools/content/stats_json.py [--dry-run] [--check] [--output PATH]

Reads athletes from the published packs in content/v1/, builds every pack
athlete's numbers the same way the pack does (teams from the draft,
all_competitions from the career table), and writes a single JSON file
suitable for the Cloudflare Worker to publish.

--check: validates the output against the golden fixtures in
         tools/content/fixtures/stats/ and exits 0 on match, 1 on mismatch.
--dry-run: prints the output to stdout instead of writing to disk.
--output PATH: write to PATH instead of the default.

The output schema is defined in docs/STATS_JSON.md.
"""
from __future__ import annotations

import argparse
import copy
import datetime
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
# The packs live in the original repo; use the other clone
ORIGINAL_REPO = Path.home() / "Code" / "fandeck-android"
sys.path.insert(0, str(Path(__file__).resolve().parent))
import all_competitions as ac  # noqa: E402
import career_stats as cs  # noqa: E402
from build_pack import INDEX_PATH, V1_DIR, _load_json, _write_json  # noqa: E402
from overrides import apply_overrides  # noqa: E402

FIXTURES_DIR = Path(__file__).resolve().parent / "fixtures" / "stats"


def load_pack_athletes() -> list[dict]:
    """Load all athletes from all published packs, deduplicated by ID.

    Featured pack athletes win (they have corrected teams from overrides).
    Extra and sport packs fill in missing athletes.
    """
    # Use original repo for packs
    index_path = ORIGINAL_REPO / "content/v1/index.json"
    if not index_path.exists():
        index_path = ROOT / "content/v1/index.json"
    index = json.loads(index_path.read_text())

    athletes: dict[str, dict] = {}
    base_v1 = ORIGINAL_REPO / "content/v1"
    if not base_v1.exists():
        base_v1 = ROOT / "content/v1"

    # Featured packs first (they win)
    for ref in index.get("packs", []):
        path = base_v1 / ref["path"]
        if not path.exists():
            continue
        pack = json.loads(path.read_text())
        for a in pack["athletes"]:
            athletes[a["id"]] = copy.deepcopy(a)

    # Extra packs
    for ref in index.get("extra_packs", []):
        path = base_v1 / ref["path"]
        if not path.exists():
            continue
        pack = json.loads(path.read_text())
        for a in pack["athletes"]:
            if a["id"] not in athletes:
                athletes[a["id"]] = copy.deepcopy(a)

    # Sport packs
    for ref in index.get("sport_packs", []):
        path = base_v1 / ref["path"]
        if not path.exists():
            continue
        pack = json.loads(path.read_text())
        for a in pack["athletes"]:
            if a["id"] not in athletes:
                athletes[a["id"]] = copy.deepcopy(a)

    return list(athletes.values())


def athlete_to_player(athlete: dict) -> dict | None:
    """Convert a pack athlete to a stats.json player entry.

    Returns None if the athlete has no tracked numbers.
    """
    sport = athlete.get("sport", "")

    # Soccer: use all_competitions if available
    if sport == "soccer":
        ac_data = athlete.get("all_competitions")
        if ac_data is None:
            return None

        teams = athlete.get("teams", [])
        # Apply overrides for featured players (best-effort; skip on error)
        if athlete.get("sport") == "soccer":
            overrides = _load_overrides("soccer")
            entry = overrides.get(athlete["id"])
            if entry:
                try:
                    teams = apply_overrides(athlete, entry).get("teams", teams)
                except Exception:
                    # Overrides can fail for retired players or when match
                    # criteria don't align with the draft data. Fall back to
                    # the athlete's own teams data.
                    pass

        player = {
            "id": athlete["id"],
            "name": athlete["name"],
            "sport": "soccer",
            "teams": teams,
            "all_competitions": {
                "goals": ac_data["goals"],
                "appearances": ac_data.get("appearances"),
                "league_goals": ac_data.get("league_goals"),
                "league_appearances": ac_data.get("league_appearances"),
                "country_goals": ac_data.get("country_goals"),
                "country_appearances": ac_data.get("country_appearances"),
                "as_of": ac_data["as_of"],
                "source_url": ac_data.get("source_url"),
                "revid": ac_data.get("revid"),
            },
            "as_of": ac_data["as_of"],
            "revid": ac_data.get("revid"),
        }
        return player

    # Other sports: use career_stats
    career = athlete.get("careerStats")
    if not career:
        return None

    player = {
        "id": athlete["id"],
        "name": athlete["name"],
        "sport": sport,
        "teams": athlete.get("teams", []),
        "all_competitions": None,
        "career_stats": career,
        "as_of": _latest_as_of(career),
        "revid": _latest_revid(career),
    }
    return player


def _latest_as_of(career_stats: list[dict]) -> str:
    """Return the latest as_of date from a career_stats list."""
    dates = [s.get("asOf") for s in career_stats if s.get("asOf")]
    return max(dates) if dates else datetime.date.today().isoformat()


def _latest_revid(career_stats: list[dict]) -> int | None:
    """Return the latest revid from a career_stats list."""
    revs = [s.get("revid") for s in career_stats if s.get("revid")]
    return max(revs) if revs else None


def _load_overrides(sport: str) -> dict:
    """Load overrides for a sport: {qid: entry}."""
    for base in (ORIGINAL_REPO, ROOT):
        overrides_path = base / "content/overrides" / f"{sport}.json"
        if overrides_path.exists():
            data = json.loads(overrides_path.read_text())
            return data.get("athletes", {})
    return {}


def generate_stats_json(athletes: list[dict]) -> dict:
    """Build the stats.json structure from pack athletes."""
    players: list[dict] = []
    for athlete in athletes:
        player = athlete_to_player(athlete)
        if player is not None:
            players.append(player)

    # Sort by ID for deterministic output
    players.sort(key=lambda p: p["id"])

    return {
        "schema_version": 1,
        "version": datetime.datetime.now(datetime.timezone.utc).strftime(
            "%Y-%m-%dT%H:%M:%SZ"
        ),
        "generated_at": datetime.datetime.now(datetime.timezone.utc).strftime(
            "%Y-%m-%dT%H:%M:%SZ"
        ),
        "players": players,
    }


def write_json(path: Path, data: dict) -> None:
    """Write JSON with trailing newline."""
    path.write_text(
        json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8"
    )


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Generate stats.json for FanDeck Phase 2"
    )
    parser.add_argument(
        "--dry-run",
        action="store_true",
        help="Print output to stdout instead of writing",
    )
    parser.add_argument(
        "--check",
        action="store_true",
        help="Validate against golden fixtures",
    )
    parser.add_argument(
        "--output",
        type=Path,
        help="Output file path (default: stdout or content/v1/fandeck/stats.json)",
    )
    args = parser.parse_args(argv)

    # Load athletes from packs
    athletes = load_pack_athletes()
    print(f"Loaded {len(athletes)} unique athletes from packs", file=sys.stderr)

    # Generate stats.json
    stats = generate_stats_json(athletes)
    player_count = len(stats["players"])
    print(f"Generated stats.json with {player_count} players", file=sys.stderr)

    # Check mode: validate against golden fixtures
    if args.check:
        return run_check(stats)

    # Output
    if args.dry_run:
        print(json.dumps(stats, indent=2, ensure_ascii=False))
        return 0

    # Write to disk
    output_path = args.output or ORIGINAL_REPO / "content" / "v1" / "fandeck" / "stats.json"
    output_path.parent.mkdir(parents=True, exist_ok=True)
    write_json(output_path, stats)

    import gzip
    raw_size = output_path.stat().st_size
    gz_size = len(gzip.compress(output_path.read_bytes()))
    print(
        f"Wrote {output_path} ({raw_size} bytes raw, {gz_size} bytes gzipped)",
        file=sys.stderr,
    )
    return 0


def run_check(stats: dict) -> int:
    """Validate stats.json against golden fixtures."""
    if not FIXTURES_DIR.exists():
        print(f"No golden fixtures found at {FIXTURES_DIR}", file=sys.stderr)
        return 1

    fixture_files = sorted(FIXTURES_DIR.glob("*.json"))
    if not fixture_files:
        print(f"No golden fixture files found at {FIXTURES_DIR}", file=sys.stderr)
        return 1

    # Build a lookup from the generated stats
    player_lookup = {p["id"]: p for p in stats["players"]}

    all_ok = True
    for fixture_path in fixture_files:
        fixture = json.loads(fixture_path.read_text(encoding="utf-8"))
        fixture_id = fixture["id"]

        if fixture.get("all_competitions") is None:
            # Pelé case: should be omitted from generated output
            if fixture_id in player_lookup:
                print(
                    f"FAIL: {fixture_id} should be omitted (no all_competitions) but found",
                    file=sys.stderr,
                )
                all_ok = False
            continue

        if fixture_id not in player_lookup:
            print(f"FAIL: {fixture_id} not found in generated stats", file=sys.stderr)
            all_ok = False
            continue

        generated = player_lookup[fixture_id]

        # Compare all_competitions if present
        if fixture.get("all_competitions") and generated.get("all_competitions"):
            for key in ("goals", "appearances", "league_goals", "league_appearances",
                        "country_goals", "country_appearances"):
                f_val = fixture["all_competitions"].get(key)
                g_val = generated["all_competitions"].get(key)
                if f_val != g_val:
                    print(
                        f"FAIL: {fixture_id} all_competitions.{key}: "
                        f"fixture={f_val}, generated={g_val}",
                        file=sys.stderr,
                    )
                    all_ok = False

        # Compare as_of
        if fixture.get("as_of") != generated.get("as_of"):
            print(
                f"FAIL: {fixture_id} as_of: fixture={fixture.get('as_of')}, "
                f"generated={generated.get('as_of')}",
                file=sys.stderr,
            )
            all_ok = False

        # Compare revid
        if fixture.get("revid") is not None and generated.get("revid") is not None:
            if fixture["revid"] != generated["revid"]:
                print(
                    f"FAIL: {fixture_id} revid: fixture={fixture['revid']}, "
                    f"generated={generated['revid']}",
                    file=sys.stderr,
                )
                all_ok = False

    if all_ok:
        print(f"Check passed: {len(fixture_files)} fixtures match", file=sys.stderr)
    else:
        print("Check failed: some fixtures mismatch", file=sys.stderr)

    return 0 if all_ok else 1


if __name__ == "__main__":
    sys.exit(main())

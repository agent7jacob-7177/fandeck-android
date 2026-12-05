#!/usr/bin/env python3
"""Validate athlete JSON files and pack.json against DATA_FORMAT sections 4-5.

Checks every content/athletes/<sport>/*.json and content/v1/<sport>/pack.json
for required fields, correct types, partial-date format, team kind, photo
rules, facts count, source_url coverage, handle format, and pack review state.

Exit 1 with a readable list of problems when anything is wrong.
"""
from __future__ import annotations

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(Path(__file__).resolve().parent))
from wikidata_map import (  # noqa: E402
    ARCHAIC_POSITIONS,
    NUMBER,
    POSITIONS,
    EMPTY_AUTHOR,
    FILE_PREFIX,
    REPEAT,
    TAG,
    UNKNOWN_AUTHOR,
    club_stem,
    photo_url_problem,
    same_club,
)
ALLOWED_LICENCE = re.compile(
    r"^(CC BY(-SA)? \d(\.\d)?( [a-z-]+)?|CC0( \d\.\d)?|Public domain|PD.*)$",
    re.IGNORECASE,
)
PARTIAL_DATE_RE = re.compile(r"^\d{4}(-\d{1,2})?(-\d{1,2})?$")
TEAM_KINDS = {"club", "national", "youth"}
VALID_EVENT_KINDS = {"debut", "milestone", "record", "injury", "retirement", "other"}

# ── Validation helpers ──────────────────────────────────────────────────────


def _ok_date(v):
    """Return True when *v* is a valid partial date string."""
    return isinstance(v, str) and bool(PARTIAL_DATE_RE.match(v))


def _ok_id(v):
    """QID or team ID: string starting with Q followed by digits."""
    return isinstance(v, str) and re.match(r"^Q\d+$", v) is not None


def _ok_handle(v):
    """Handle without @ or URL characters."""
    if v is None:
        return True
    if not isinstance(v, str):
        return False
    if "@" in v:
        return False
    if re.search(r"[a-zA-Z0-9]", v):
        # contains alphanumeric – check no URL chars
        if re.search(r"[/:#@?&=]", v):
            return False
    return True


# ── Athlete validation ──────────────────────────────────────────────────────


def _validate_athlete(athlete: dict, path: str | Path) -> list[str]:
    """Return a list of human-readable problems for one athlete dict."""
    problems: list[str] = []

    # Required scalar fields
    for field in ("id", "name", "sport", "reviewed"):
        if field not in athlete:
            problems.append(f"{path}: missing required field '{field}'")
        elif field == "id" and not _ok_id(athlete[field]):
            problems.append(f"{path}: 'id' must be a QID string (Q\\d+)")
        elif field == "name" and not isinstance(athlete["name"], str):
            problems.append(f"{path}: 'name' must be a string")
        elif field == "sport" and not isinstance(athlete["sport"], str):
            problems.append(f"{path}: 'sport' must be a string")
        elif field == "reviewed" and not isinstance(athlete["reviewed"], bool):
            problems.append(f"{path}: 'reviewed' must be a boolean")

    # Arrays that are required (may be empty)
    for field in ("countries", "positions", "teams", "awards", "sources"):
        if field not in athlete:
            problems.append(f"{path}: missing required field '{field}'")
        elif not isinstance(athlete.get(field), list):
            problems.append(f"{path}: '{field}' must be an array")

    # Optional arrays
    for field in ("awards", "facts", "events"):
        if field in athlete and not isinstance(athlete[field], list):
            problems.append(f"{path}: '{field}' must be an array")

    # Optional scalar fields
    for field in ("description", "birth_date", "death_date", "birth_place"):
        if field in athlete:
            if field in ("birth_date", "death_date") and not _ok_date(athlete[field]):
                problems.append(f"{path}: '{field}' must be a partial date (YYYY, YYYY-MM, or YYYY-MM-DD)")
            elif field not in ("birth_date", "death_date") and not isinstance(athlete[field], str):
                problems.append(f"{path}: '{field}' must be a string")

    # height_cm
    if "height_cm" in athlete:
        if not isinstance(athlete["height_cm"], int):
            problems.append(f"{path}: 'height_cm' must be an integer")

    # intro
    if "intro" in athlete:
        intro = athlete["intro"]
        if not isinstance(intro, dict):
            problems.append(f"{path}: 'intro' must be an object")
        else:
            if "text" not in intro or not isinstance(intro["text"], str):
                problems.append(f"{path}: 'intro.text' must be a string")
            if "source_url" not in intro or not isinstance(intro.get("source_url"), str):
                problems.append(f"{path}: 'intro.source_url' must be a string")
            if "licence" not in intro or not isinstance(intro.get("licence"), str):
                problems.append(f"{path}: 'intro.licence' must be a string")

    # photo
    if "photo" in athlete:
        photo = athlete["photo"]
        if not isinstance(photo, dict):
            problems.append(f"{path}: 'photo' must be an object")
        else:
            for pfield in ("url", "page_url", "credit", "licence"):
                if pfield not in photo or not isinstance(photo.get(pfield), str):
                    problems.append(f"{path}: 'photo.{pfield}' must be a string")
            if "licence" in photo:
                lic = photo["licence"]
                if not ALLOWED_LICENCE.match(lic):
                    problems.append(f"{path}: photo licence '{lic}' is not allowed (must be PD, CC0, CC BY, or CC BY-SA)")

    # teams
    if "teams" in athlete and isinstance(athlete["teams"], list):
        for i, team in enumerate(athlete["teams"]):
            if not isinstance(team, dict):
                problems.append(f"{path}: teams[{i}] must be an object")
                continue
            for tfield in ("team_id", "team_name", "kind", "loan"):
                if tfield not in team:
                    problems.append(f"{path}: teams[{i}] missing '{tfield}'")
                elif tfield == "kind" and team["kind"] not in TEAM_KINDS:
                    problems.append(f"{path}: teams[{i}].kind must be one of {TEAM_KINDS}")
                elif tfield == "team_id" and not _ok_id(team["team_id"]):
                    problems.append(f"{path}: teams[{i}].team_id must be a QID string")
                elif tfield == "loan" and not isinstance(team["loan"], bool):
                    problems.append(f"{path}: teams[{i}].loan must be a boolean")
            if "start" in team and not _ok_date(team["start"]):
                problems.append(f"{path}: teams[{i}].start must be a partial date")
            if "end" in team and not _ok_date(team["end"]):
                problems.append(f"{path}: teams[{i}].end must be a partial date")

    # awards
    if "awards" in athlete and isinstance(athlete["awards"], list):
        for i, aw in enumerate(athlete["awards"]):
            if not isinstance(aw, dict):
                problems.append(f"{path}: awards[{i}] must be an object")
                continue
            if "name" not in aw or not isinstance(aw["name"], str):
                problems.append(f"{path}: awards[{i}] missing or invalid 'name'")
            if "year" in aw and not _ok_date(aw["year"]):
                problems.append(f"{path}: awards[{i}].year must be a partial date")

    # links
    if "links" in athlete:
        links = athlete["links"]
        if not isinstance(links, dict):
            problems.append(f"{path}: 'links' must be an object")
        else:
            handle_fields = ("x", "instagram", "facebook", "bluesky")
            url_fields = ("wikipedia", "official_site", "youtube_channel_id")
            all_link_keys = handle_fields + url_fields + ("youtube_channel_id",)
            for lk in all_link_keys:
                if lk in links:
                    if lk in handle_fields:
                        if not _ok_handle(links[lk]):
                            problems.append(f"{path}: links.{lk} must not contain '@' or URL characters")
                    elif lk == "youtube_channel_id":
                        if not isinstance(links[lk], str):
                            problems.append(f"{path}: links.youtube_channel_id must be a string")
                    else:
                        if not isinstance(links[lk], (str, type(None))):
                            problems.append(f"{path}: links.{lk} must be a string or null")

    # facts (pack only – at least 3)
    if "facts" in athlete and isinstance(athlete["facts"], list):
        for i, f in enumerate(athlete["facts"]):
            if not isinstance(f, dict):
                problems.append(f"{path}: facts[{i}] must be an object")
                continue
            if "text" not in f or not isinstance(f.get("text"), str):
                problems.append(f"{path}: facts[{i}] missing or invalid 'text'")
            if "source_url" not in f or not isinstance(f.get("source_url"), str):
                problems.append(f"{path}: facts[{i}] missing or invalid 'source_url'")

    # events
    if "events" in athlete and isinstance(athlete["events"], list):
        for i, ev in enumerate(athlete["events"]):
            if not isinstance(ev, dict):
                problems.append(f"{path}: events[{i}] must be an object")
                continue
            for ef in ("date", "kind", "text", "source_url"):
                if ef not in ev or not isinstance(ev.get(ef), str):
                    problems.append(f"{path}: events[{i}] missing or invalid '{ef}'")
            if "kind" in ev and ev["kind"] not in VALID_EVENT_KINDS:
                problems.append(f"{path}: events[{i}].kind must be one of {VALID_EVENT_KINDS}")

    # sources
    if "sources" in athlete and isinstance(athlete["sources"], list) and len(athlete["sources"]) > 0:
        sources_set = set(athlete["sources"])
        # Check facts source_urls
        if "facts" in athlete:
            for i, f in enumerate(athlete["facts"]):
                if isinstance(f, dict) and "source_url" in f:
                    if f["source_url"] not in sources_set:
                        problems.append(f"{path}: fact {i} source_url '{f['source_url']}' not in sources")
        # Check events source_urls
        if "events" in athlete:
            for i, ev in enumerate(athlete["events"]):
                if isinstance(ev, dict) and "source_url" in ev:
                    if ev["source_url"] not in sources_set:
                        problems.append(f"{path}: event {i} source_url '{ev['source_url']}' not in sources")

    return problems


# ── Pack data rules (DATA_FORMAT section 5, "Pack data rules") ──────────────


def _pack_data_problems(athlete: dict, path: str | Path) -> list[str]:
    """Positions, photo and club-spell rules that hold for every athlete in a pack."""
    problems: list[str] = []
    sport = athlete.get("sport", "")

    positions = athlete.get("positions")
    if isinstance(positions, list):
        groups = POSITIONS.get(sport)
        archaic = ARCHAIC_POSITIONS.get(sport, {})
        if len(set(positions)) != len(positions):
            problems.append(f"{path}: positions repeat a value {positions}")
        for position in positions:
            if not isinstance(position, str):
                continue
            if NUMBER.match(position.strip()):
                problems.append(f"{path}: position '{position}' is a number, not a position")
            elif position.lower() in archaic:
                problems.append(f"{path}: position '{position}' is archaic (use '{archaic[position.lower()]}')")
            elif groups is not None and position not in groups:
                problems.append(f"{path}: position '{position}' is not in the {sport} position vocabulary")
        if groups:
            for i, position in enumerate(positions):
                group = groups.get(position)
                if group in positions[:i]:
                    problems.append(f"{path}: position '{position}' must come before its group '{group}'")

    photo = athlete.get("photo")
    if isinstance(photo, dict):
        credit = photo.get("credit")
        if isinstance(credit, str):
            if TAG.search(credit):
                problems.append(f"{path}: photo.credit contains HTML")
            if REPEAT.fullmatch(credit):
                problems.append(f"{path}: photo.credit repeats itself ('{credit}'; use it once, or '{UNKNOWN_AUTHOR}')")
            if FILE_PREFIX.search(credit) or EMPTY_AUTHOR.search(credit):
                problems.append(f"{path}: photo.credit has Commons page text left in it ('{credit}')")
            if credit != " ".join(credit.split()):
                problems.append(f"{path}: photo.credit has stray whitespace")
        url = photo.get("url")
        if isinstance(url, str):
            problem = photo_url_problem(url)
            if problem:
                problems.append(f"{path}: photo.url {problem}: {url}")

    teams = athlete.get("teams")
    if isinstance(teams, list):
        spells = [t for t in teams if isinstance(t, dict)]
        for i, a in enumerate(spells):
            for b in spells[i + 1:]:
                if same_club(a, b):
                    problems.append(
                        f"{path}: club spells '{a.get('team_name')}' ({a.get('team_id')}) and "
                        f"'{b.get('team_name')}' ({b.get('team_id')}) are one club "
                        f"(stem '{club_stem(a.get('team_name', ''))}', spells touch); merge them"
                    )
    return problems


# ── Pack validation ─────────────────────────────────────────────────────────


def _validate_pack(pack: dict, path: str | Path, data_rules: bool = True) -> list[str]:
    """Return problems for one pack.json.

    `data_rules` adds the pack data rules (positions, photo credit and URL, same-club spells). Every
    published pack must pass them; only the app's test fixture pack, which keeps raw Wikidata values on
    purpose, is checked without them.
    """
    problems: list[str] = []

    for field in ("schema_version", "pack_version", "sport", "generated_at", "licence", "athletes"):
        if field not in pack:
            problems.append(f"{path}: missing required field '{field}'")

    if "schema_version" in pack and not isinstance(pack["schema_version"], int):
        problems.append(f"{path}: 'schema_version' must be an integer")
    if "pack_version" in pack and not isinstance(pack["pack_version"], int):
        problems.append(f"{path}: 'pack_version' must be an integer")
    if "sport" in pack and not isinstance(pack["sport"], str):
        problems.append(f"{path}: 'sport' must be a string")
    if "licence" in pack and not isinstance(pack["licence"], str):
        problems.append(f"{path}: 'licence' must be a string")
    if "generated_at" in pack and not isinstance(pack["generated_at"], str):
        problems.append(f"{path}: 'generated_at' must be a string")

    if "athletes" in pack and isinstance(pack["athletes"], list):
        for i, ath in enumerate(pack["athletes"]):
            apath = f"{path} athletes[{i}]"
            # reviewed must be true
            if not ath.get("reviewed"):
                problems.append(f"{apath}: reviewed must be true in a pack")
            # review must exist and status must be approved
            review = ath.get("review")
            if not isinstance(review, dict):
                problems.append(f"{apath}: review must be an object")
            else:
                if review.get("status") != "approved":
                    problems.append(f"{apath}: review.status must be 'approved'")
            # facts >= 3
            facts = ath.get("facts", [])
            if not isinstance(facts, list) or len(facts) < 3:
                problems.append(f"{apath}: facts must have at least 3 entries in a pack")

            # Run full athlete validation
            problems.extend(_validate_athlete(ath, apath))
            if data_rules:
                problems.extend(_pack_data_problems(ath, apath))

    return problems


# ── Main ────────────────────────────────────────────────────────────────────


def validate_all() -> list[str]:
    """Walk all athlete and pack files; return a list of problems."""
    problems: list[str] = []

    # Validate athlete files: content/athletes/<sport>/*.json
    athletes_dir = ROOT / "content" / "athletes"
    if athletes_dir.exists():
        for sport_dir in sorted(athletes_dir.iterdir()):
            if not sport_dir.is_dir():
                continue
            for json_file in sorted(sport_dir.glob("*.json")):
                try:
                    data = json.loads(json_file.read_text(encoding="utf-8"))
                except json.JSONDecodeError as exc:
                    problems.append(f"{json_file.relative_to(ROOT)}: invalid JSON – {exc}")
                    continue
                problems.extend(_validate_athlete(data, json_file.relative_to(ROOT)))

    # Validate pack files: content/v1/<sport>/pack.json
    v1_dir = ROOT / "content" / "v1"
    if v1_dir.exists():
        for sport_dir in sorted(v1_dir.iterdir()):
            if not sport_dir.is_dir():
                continue
            pack_file = sport_dir / "pack.json"
            if not pack_file.exists():
                continue
            try:
                data = json.loads(pack_file.read_text(encoding="utf-8"))
            except json.JSONDecodeError as exc:
                problems.append(f"{pack_file.relative_to(ROOT)}: invalid JSON – {exc}")
                continue
            problems.extend(_validate_pack(data, pack_file.relative_to(ROOT)))

    return problems


def main() -> None:
    problems = validate_all()
    if problems:
        for p in problems:
            print(f"FAIL: {p}", file=sys.stderr)
        print(f"\n{len(problems)} problem(s) found", file=sys.stderr)
        sys.exit(1)
    else:
        print("OK – all files valid", file=sys.stderr)
        sys.exit(0)


if __name__ == "__main__":
    main()

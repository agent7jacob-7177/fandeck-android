#!/usr/bin/env python3
"""Validate athlete JSON files and pack.json against DATA_FORMAT sections 4-5.

Checks every content/athletes/<sport>/*.json, content/v1/<sport>/pack.json and the extra
packs content/v1/index.json lists (extra_packs, DATA_FORMAT 3 and 4a)
for required fields, correct types, partial-date format, team kind, photo
rules, facts count, source_url coverage, handle format, and pack review state.

Exit 1 with a readable list of problems when anything is wrong.
"""
from __future__ import annotations

import datetime
import json
import re
import sys
import urllib.parse
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(Path(__file__).resolve().parent))
import signatures  # noqa: E402
from overrides import apply_award_overrides, apply_overrides, load_overrides, validate_overrides  # noqa: E402
from wikidata_map import (  # noqa: E402
    is_senior_team,
    ARCHAIC_POSITIONS,
    NUMBER,
    POSITIONS,
    EMPTY_AUTHOR,
    FILE_PREFIX,
    REPEAT,
    TAG,
    UNKNOWN_AUTHOR,
    club_stem,
    normalise_for_pack,
    photo_url_problem,
    same_club,
)
ALLOWED_LICENCE = re.compile(
    r"^(CC BY(-SA)? \d(\.\d)?( [a-z-]+)?|CC0( \d\.\d)?|Public domain|PD.*)$",
    re.IGNORECASE,
)
PARTIAL_DATE_RE = re.compile(r"^\d{4}(-\d{1,2})?(-\d{1,2})?$")
STRICT_PARTIAL_DATE_RE = re.compile(r"^\d{4}(-\d{2}(-\d{2})?)?$")
TEAM_KINDS = {"club", "national", "youth"}
VALID_EVENT_KINDS = {"debut", "milestone", "record", "injury", "retirement", "other"}

# ── Validation helpers ──────────────────────────────────────────────────────


def _ok_date(v):
    """Return True when *v* is a valid partial date string."""
    # Same rule as the app's PartialDate parser: the month must be 01-12 and the day a real date,
    # so a season such as "2022-23" fails here instead of making the whole pack unreadable in the app.
    if not (isinstance(v, str) and STRICT_PARTIAL_DATE_RE.match(v)):
        return False
    parts = [int(x) for x in v.split("-")]
    if len(parts) >= 2 and not 1 <= parts[1] <= 12:
        return False
    if len(parts) == 3:
        try:
            datetime.date(*parts)
        except ValueError:
            return False
    return True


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

    # team and squad_number (extra packs, DATA_FORMAT section 4a)
    if "team" in athlete and (not isinstance(athlete["team"], str) or not athlete["team"].strip()):
        problems.append(f"{path}: 'team' must be a non-empty string")
    if "squad_number" in athlete:
        number = athlete["squad_number"]
        if isinstance(number, bool) or not isinstance(number, int) or not 1 <= number <= 99:
            problems.append(f"{path}: 'squad_number' must be an integer from 1 to 99")

    # signature (DATA_FORMAT "Signature"); null or left out means none
    signature = athlete.get("signature")
    if signature is not None:
        problems.extend(f"{path}: {p}" for p in signatures.problems(signature))
        url = signature.get("source_url") if isinstance(signature, dict) else None
        sources = athlete.get("sources")
        if isinstance(url, str) and (not isinstance(sources, list) or url not in sources):
            problems.append(f"{path}: signature.source_url '{url}' not in sources")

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
            if "focus" in photo:
                focus = photo["focus"]
                if not isinstance(focus, dict) or set(focus) != {"x", "y"}:
                    problems.append(f"{path}: 'photo.focus' must be an object with x and y")
                else:
                    for axis in ("x", "y"):
                        value = focus[axis]
                        if isinstance(value, bool) or not isinstance(value, (int, float)) or not 0 <= value <= 1:
                            problems.append(f"{path}: 'photo.focus.{axis}' must be a number from 0 to 1")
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
            if ev.get("date") is not None and not _ok_date(ev["date"]):
                problems.append(f"{path}: events[{i}].date must be a partial date, not '{ev['date']}'")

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

    # tennis positions must be empty (DATA_FORMAT 5d)
    if athlete.get("sport") == "tennis" and isinstance(athlete.get("positions"), list) and athlete["positions"]:
        problems.append(f"{path}: tennis athletes must have empty positions")

    # all_competitions (optional)
    if "all_competitions" in athlete:
        problems.extend(_validate_all_competitions(athlete, path))

    if "stats_revid" in athlete and not _is_positive_int(athlete["stats_revid"]):
        problems.append(f"{path}: 'stats_revid' must be a positive integer")

    # career_stats (optional, non-soccer sports; DATA_FORMAT 5b)
    if "career_stats" in athlete:
        problems.extend(_validate_career_stats(athlete, path))

    # review actor fields: neutral model/role names only (no hostnames or personal names)
    if isinstance(athlete.get("review"), dict):
        problems.extend(_review_actor_problems(athlete["review"], path))

    return problems


_HOST_SUFFIX_RE = re.compile(r"(?:\s+on\s+[a-z0-9_-]+|\s*\([^)]*\d[^)]*\))$", re.IGNORECASE)
_SINGLE_WORD_RE = re.compile(r"^[a-zA-Z]{2,}$")
_NEUTRAL_SINGLE_APPROVERS = frozenset({"owner", "fixture", "human", "test", "editor", "reviewer", "bot"})


def _review_actor_problems(review: dict, path: str | Path) -> list[str]:
    """Reject machine hostnames and personal names in review.drafted_by/checked_by/approved_by."""
    problems: list[str] = []
    for field in ("drafted_by", "checked_by", "approved_by"):
        val = review.get(field)
        if val is None:
            continue
        if not isinstance(val, str) or not val.strip():
            problems.append(f"{path}: review.{field} must be a non-empty string")
            continue
        stripped = val.strip()
        if _HOST_SUFFIX_RE.search(stripped):
            problems.append(f"{path}: review.{field} must not include a machine hostname ({stripped!r})")
        elif field == "approved_by" and _SINGLE_WORD_RE.match(stripped) and stripped.lower() not in _NEUTRAL_SINGLE_APPROVERS:
            problems.append(f"{path}: review.approved_by must use a neutral role/tool name, not {stripped!r}")
    return problems


ISO_DATE_RE = re.compile(r"^\d{4}-\d{2}-\d{2}$")


def _is_positive_int(value) -> bool:
    return _is_count(value) and value > 0


def _is_count(value) -> bool:
    return isinstance(value, int) and not isinstance(value, bool) and value >= 0


ALL_COMPETITIONS_PARTS = ("league_goals", "league_appearances", "country_goals", "country_appearances")


def _wikipedia_source_url_problems(source_url, athlete: dict, field_path: str) -> list[str]:
    """Validate that `source_url` is an en.wikipedia.org/wiki/... URL whose base page is in `athlete['sources']`."""
    if not isinstance(source_url, str):
        return [f"{field_path} must be an en.wikipedia.org URL"]
    problems: list[str] = []
    parsed_url = urllib.parse.urlparse(source_url)
    if (
        parsed_url.scheme != "https"
        or parsed_url.netloc != "en.wikipedia.org"
        or not parsed_url.path.startswith("/wiki/")
        or len(parsed_url.path) <= len("/wiki/")
    ):
        problems.append(f"{field_path} must be an https://en.wikipedia.org/wiki/... URL")
    base_url = source_url.split("#", 1)[0]
    sources = athlete.get("sources")
    if isinstance(sources, list) and base_url not in set(sources):
        problems.append(f"{field_path} page '{base_url}' not in sources")
    return problems


def _validate_all_competitions(athlete: dict, path: str | Path) -> list[str]:
    """Validate optional `all_competitions` object on an athlete."""
    ac = athlete["all_competitions"]
    if not isinstance(ac, dict):
        return [f"{path}: 'all_competitions' must be an object"]
    problems: list[str] = []

    goals = ac.get("goals")
    if not _is_count(goals):  # a goalkeeper may have none
        problems.append(f"{path}: all_competitions.goals must be a non-negative integer")

    if "appearances" in ac and not _is_positive_int(ac["appearances"]):
        problems.append(f"{path}: all_competitions.appearances must be a positive integer")

    parts = [ac.get(k) for k in ALL_COMPETITIONS_PARTS]
    if any(p is not None for p in parts):
        if not all(_is_count(p) for p in parts):
            problems.append(f"{path}: all_competitions needs all of {', '.join(ALL_COMPETITIONS_PARTS)} as counts, or none")
        elif _is_count(goals) and _is_count(ac.get("appearances")) and (
                parts[0] + parts[2] > goals or parts[1] + parts[3] > ac["appearances"]):
            problems.append(f"{path}: all_competitions league + country is more than the total")

    as_of = ac.get("as_of")
    if not isinstance(as_of, str) or not ISO_DATE_RE.match(as_of):
        problems.append(f"{path}: all_competitions.as_of must be an ISO date (YYYY-MM-DD)")
    else:
        try:
            parsed_date = datetime.date.fromisoformat(as_of)
        except ValueError:
            problems.append(f"{path}: all_competitions.as_of '{as_of}' is not a valid calendar date")
        else:
            if parsed_date > datetime.date.today():
                problems.append(f"{path}: all_competitions.as_of '{as_of}' cannot be in the future")

    problems.extend(_wikipedia_source_url_problems(ac.get("source_url"), athlete, f"{path}: all_competitions.source_url"))

    revid = ac.get("revid")
    if isinstance(revid, bool) or not isinstance(revid, int):
        problems.append(f"{path}: all_competitions.revid must be an integer")

    if _is_count(goals) and isinstance(athlete.get("teams"), list):
        card_goals = sum(
            t["stats"]["goals"]
            for t in athlete["teams"]
            if isinstance(t, dict)
            and t.get("kind") in ("club", "national")
            and is_senior_team(str(t.get("team_name", "")))
            and isinstance(t.get("stats"), dict)
            and isinstance(t["stats"].get("goals"), int)
            and not isinstance(t["stats"].get("goals"), bool)
        )
        if goals < card_goals:
            problems.append(f"{path}: all_competitions.goals ({goals}) is less than card goals ({card_goals})")

    return problems


# ── Career stats & card profiles (DATA_FORMAT sections 5b, 5c, 5d) ──────────

SPORT_PACK_SPORTS = {"cricket", "basketball", "tennis", "baseball", "american_football"}

# Key -> (kind, (min_val, max_val)); win_loss stores (wins_max, losses_max) with min 0.
CAREER_STATS_SPECS: dict[str, dict] = {
    "cricket": {
        "scopes": {"Test", "ODI", "T20I"},
        "keys": {
            "matches": ("count", (1, 1000)),
            "runs": ("count", (0, 30000)),
            "hundreds": ("count", (0, 150)),
            "batting_average": ("average", (0.0, 500.0)),
            "wickets": ("count", (0, 1500)),
            "bowling_average": ("average", (0.0, 500.0)),
            "five_wicket_hauls": ("count", (0, 150)),
        },
    },
    "basketball": {
        "scopes": {"NBA", "WNBA"},
        "keys": {
            "games": ("count", (1, 2500)),
            "points_per_game": ("average", (0.0, 60.0)),
            "rebounds_per_game": ("average", (0.0, 35.0)),
            "assists_per_game": ("average", (0.0, 25.0)),
        },
    },
    "tennis": {
        "scopes": {"Singles", "Ranking"},
        "keys": {
            "australian_open_titles": ("count", (0, 25)),
            "french_open_titles": ("count", (0, 25)),
            "wimbledon_titles": ("count", (0, 25)),
            "us_open_titles": ("count", (0, 25)),
            "singles_titles": ("count", (0, 250)),
            "win_loss": ("record", (2500, 1500)),
            "best_ranking": ("record", (1, 5000)),
            "current_ranking": ("record", (1, 5000)),
        },
    },
    "baseball": {
        "scopes": {"MLB", "NPB"},
        "keys": {
            "home_runs": ("count", (0, 1200)),
            "batting_average": ("average", (0.0, 1.0)),
            "rbi": ("count", (0, 3000)),
            "hits": ("count", (0, 5500)),
            "win_loss": ("record", (700, 500)),
            "era": ("average", (0.0, 50.0)),
            "strikeouts": ("count", (0, 7000)),
        },
    },
    "american_football": {
        "scopes": {"NFL"},
        "keys": {
            "games": ("count", (1, 500)),
            "passing_yards": ("count", (0, 150000)),
            "passing_touchdowns": ("count", (0, 1000)),
            "passing_interceptions": ("count", (0, 500)),
            "passer_rating": ("average", (0.0, 158.3)),
            "rushing_yards": ("count", (0, 30000)),
            "rushing_touchdowns": ("count", (0, 300)),
            "carries": ("count", (0, 7000)),
            "receiving_yards": ("count", (0, 35000)),
            "receiving_touchdowns": ("count", (0, 300)),
            "receptions": ("count", (0, 2500)),
            "tackles": ("count", (0, 3500)),
            "sacks": ("count", (0.0, 300.0)),
            "interceptions": ("count", (0, 150)),
            "forced_fumbles": ("count", (0, 150)),
        },
    },
}

TENNIS_SLAM_KEYS = (
    "australian_open_titles",
    "french_open_titles",
    "wimbledon_titles",
    "us_open_titles",
)

COUNT_INT_RE = re.compile(r"^(?:0|[1-9]\d*)$")
COUNT_HALF_RE = re.compile(r"^(?:0|[1-9]\d*)(?:\.5)?$")
AVERAGE_RE = re.compile(r"^(?:(?:0|[1-9]\d*)?\.\d+|0|[1-9]\d*)$")
WIN_LOSS_RE = re.compile(r"^(?:0|[1-9]\d*)-(?:0|[1-9]\d*)$")
RANK_RE = re.compile(r"^[1-9]\d*$")


def _validate_stat_value(sport: str, key: str, val, kind: str, bounds: tuple, bpath: str) -> list[str]:
    """Validate text format and plausible range for one entry in `career_stats[].stats`."""
    if not isinstance(val, str):
        return [f"{bpath}.stats.{key} must be a string"]
    if kind == "count":
        pattern = COUNT_HALF_RE if key == "sacks" else COUNT_INT_RE
        if not pattern.match(val):
            return [f"{bpath}.stats.{key} '{val}' is not a valid count string"]
        num = float(val) if key == "sacks" else int(val)
        lo, hi = bounds
        if not lo <= num <= hi:
            return [f"{bpath}.stats.{key} '{val}' is outside plausible range [{lo}, {hi}]"]
    elif kind == "average":
        if not AVERAGE_RE.match(val):
            return [f"{bpath}.stats.{key} '{val}' is not a valid average string"]
        num = float(val)
        lo, hi = bounds
        if not lo <= num <= hi:
            return [f"{bpath}.stats.{key} '{val}' is outside plausible range [{lo}, {hi}]"]
    elif kind == "record":
        if key == "win_loss":
            if not WIN_LOSS_RE.match(val):
                return [f"{bpath}.stats.{key} '{val}' must be '<wins>-<losses>' with an ASCII hyphen"]
            wins, losses = (int(x) for x in val.split("-"))
            max_w, max_l = bounds
            if not (0 <= wins <= max_w and 0 <= losses <= max_l):
                return [f"{bpath}.stats.{key} '{val}' is outside plausible range [0-{max_w}, 0-{max_l}]"]
        else:
            if not RANK_RE.match(val):
                return [f"{bpath}.stats.{key} '{val}' must be a positive integer ranking string"]
            rank = int(val)
            lo, hi = bounds
            if not lo <= rank <= hi:
                return [f"{bpath}.stats.{key} '{val}' is outside plausible range [{lo}, {hi}]"]
    return []


def _validate_career_stats(athlete: dict, path: str | Path) -> list[str]:
    """Validate optional `career_stats` array on an athlete (DATA_FORMAT section 5b)."""
    sport = athlete.get("sport", "")
    cs = athlete["career_stats"]
    if sport == "soccer":
        return [f"{path}: 'career_stats' is not used for soccer"]
    if not isinstance(cs, list):
        return [f"{path}: 'career_stats' must be an array"]
    spec = CAREER_STATS_SPECS.get(sport)
    if spec is None:
        return [f"{path}: 'career_stats' is not supported for sport '{sport}'"] if cs else []

    problems: list[str] = []
    seen_scopes: set[str] = set()
    allowed_scopes = spec["scopes"]
    allowed_keys = spec["keys"]

    for i, block in enumerate(cs):
        bpath = f"{path} career_stats[{i}]"
        if not isinstance(block, dict):
            problems.append(f"{bpath}: must be an object")
            continue

        scope = block.get("scope")
        if not isinstance(scope, str) or scope not in allowed_scopes:
            problems.append(f"{bpath}.scope '{scope}' is not valid for {sport} (expected one of {sorted(allowed_scopes)})")
        elif scope in seen_scopes:
            problems.append(f"{bpath}: duplicate scope '{scope}'")
        else:
            seen_scopes.add(scope)

        stats = block.get("stats")
        if not isinstance(stats, dict) or not stats:
            problems.append(f"{bpath}.stats must be a non-empty object")
        else:
            for key, val in stats.items():
                if key not in allowed_keys:
                    problems.append(f"{bpath}.stats.{key} is not a valid key for {sport}")
                    continue
                if sport == "tennis":
                    if scope == "Ranking" and key != "current_ranking":
                        problems.append(f"{bpath}.stats.{key} is not allowed in tennis 'Ranking' scope")
                        continue
                    if scope == "Singles" and key == "current_ranking":
                        problems.append(f"{bpath}.stats.current_ranking belongs in 'Ranking' scope, not 'Singles'")
                        continue
                kind, bounds = allowed_keys[key]
                problems.extend(_validate_stat_value(sport, key, val, kind, bounds, bpath))

            if sport == "tennis" and scope == "Singles" and "singles_titles" in stats:
                present_slams = [k for k in TENNIS_SLAM_KEYS if k in stats]
                if present_slams and COUNT_INT_RE.match(str(stats["singles_titles"])) and all(
                    COUNT_INT_RE.match(str(stats[k])) for k in present_slams
                ):
                    slam_sum = sum(int(stats[k]) for k in present_slams)
                    singles = int(stats["singles_titles"])
                    if slam_sum > singles:
                        problems.append(
                            f"{bpath}: Grand Slam titles sum ({slam_sum}) exceeds singles_titles ({singles})"
                        )

        if not _ok_date(block.get("as_of")):
            problems.append(f"{bpath}.as_of must be a partial date (YYYY, YYYY-MM, or YYYY-MM-DD)")

        if "through" in block and (not isinstance(block["through"], str) or not block["through"].strip()):
            problems.append(f"{bpath}.through must be a non-empty string")

        problems.extend(_wikipedia_source_url_problems(block.get("source_url"), athlete, f"{bpath}.source_url"))

        if not _is_positive_int(block.get("revid")):
            problems.append(f"{bpath}.revid must be a positive integer")

    return problems


def _card_profile_for(athlete: dict, card_profiles: list[dict]) -> dict | None:
    """First card profile matching one of the athlete's positions or its group, else default (DATA_FORMAT 5c)."""
    sport = athlete.get("sport", "")
    groups = POSITIONS.get(sport, {})
    positions = athlete.get("positions") if isinstance(athlete.get("positions"), list) else []
    ath_pos_and_groups: set[str] = set()
    for pos in positions:
        if isinstance(pos, str):
            ath_pos_and_groups.add(pos)
            grp = groups.get(pos)
            if grp:
                ath_pos_and_groups.add(grp)

    default = None
    for profile in card_profiles:
        if not isinstance(profile, dict):
            continue
        p_positions = profile.get("positions") or []
        if not p_positions:
            if default is None:
                default = profile
        elif any(p in ath_pos_and_groups for p in p_positions):
            return profile
    return default


def _missing_hero_problems(athlete: dict, card_profiles: list[dict], path: str | Path) -> list[str]:
    """Verify a featured sport-pack athlete has every hero number of the applicable card profile (5c)."""
    profile = _card_profile_for(athlete, card_profiles)
    if not profile:
        return []
    career_stats = athlete.get("career_stats")
    blocks = [b for b in career_stats if isinstance(b, dict)] if isinstance(career_stats, list) else []
    by_scope = {b.get("scope"): b.get("stats") for b in blocks if isinstance(b.get("stats"), dict)}

    problems: list[str] = []
    for hero in profile.get("hero", []):
        if not isinstance(hero, dict):
            continue
        scopes = [s for s in hero.get("scopes", []) if isinstance(s, str)]
        combine = hero.get("combine", "single")
        label = hero.get("label") or hero.get("key") or "hero"
        matching_scopes = [s for s in scopes if s in by_scope]
        if not matching_scopes:
            problems.append(
                f"{path}: missing hero stat '{label}' for profile '{profile.get('id')}' "
                f"(no career_stats block in {scopes})"
            )
            continue
        if "keys" in hero:
            keys = [k.get("key") for k in hero["keys"] if isinstance(k, dict) and isinstance(k.get("key"), str)]
            # Missing tennis Grand Slam keys count as 0 (DATA_FORMAT 5b, 5c).
            if set(keys) <= set(TENNIS_SLAM_KEYS):
                continue
            for s in matching_scopes:
                missing = [k for k in keys if k not in by_scope[s]]
                if missing:
                    problems.append(
                        f"{path}: missing hero stat '{label}' ({missing}) in scope '{s}' "
                        f"for profile '{profile.get('id')}'"
                    )
                    break
        else:
            key = hero.get("key")
            if not isinstance(key, str):
                continue
            if combine == "sum":
                missing_in = [s for s in matching_scopes if key not in by_scope[s]]
                if missing_in:
                    problems.append(
                        f"{path}: missing hero stat '{key}' in scope(s) {missing_in} "
                        f"for profile '{profile.get('id')}'"
                    )
            else:
                first_scope = matching_scopes[0]
                if key not in by_scope[first_scope]:
                    problems.append(
                        f"{path}: missing hero stat '{key}' in scope '{first_scope}' "
                        f"for profile '{profile.get('id')}'"
                    )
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


def _validate_pack(
    pack: dict,
    path: str | Path,
    data_rules: bool = True,
    extra: bool = False,
    sport_pack: bool = False,
    featured: bool = False,
    card_profiles: list[dict] | None = None,
) -> list[str]:
    """Return problems for one pack.json, an extra pack (`extra`, 4a), or a sport pack (`sport_pack`, 4b).

    `data_rules` adds the pack data rules (positions, photo credit and URL, same-club spells). Every
    published pack must pass them; only the app's test fixture pack, which keeps raw Wikidata values on
    purpose, is checked without them.

    A featured pack (`not extra` or `sport_pack and featured`) holds only reviewed, approved athletes with
    at least 3 facts; a featured sport pack also requires the hero number of its applicable card profile.
    An extra or league sport pack may hold `reviewed: false` athletes (review.status `checked`) and needs no
    facts. Extra packs (4a) require `team` on every athlete; sport packs (4b) do not, and require every
    athlete's `sport` to equal the pack's `sport`.
    """
    problems: list[str] = []
    has_pack_header = extra or sport_pack
    is_featured = (not extra and not sport_pack) or (sport_pack and featured)

    required = ["schema_version", "pack_version", "sport", "generated_at", "licence", "athletes"]
    if has_pack_header:
        required += ["pack_id", "title"]
    for field in required:
        if field not in pack:
            problems.append(f"{path}: missing required field '{field}'")

    if "schema_version" in pack and not isinstance(pack["schema_version"], int):
        problems.append(f"{path}: 'schema_version' must be an integer")
    if "pack_version" in pack and not isinstance(pack["pack_version"], int):
        problems.append(f"{path}: 'pack_version' must be an integer")
    if "sport" in pack and not isinstance(pack["sport"], str):
        problems.append(f"{path}: 'sport' must be a string")
    elif sport_pack and pack.get("sport") not in SPORT_PACK_SPORTS:
        problems.append(f"{path}: sport '{pack.get('sport')}' is not a valid sport_packs sport")
    if "licence" in pack and not isinstance(pack["licence"], str):
        problems.append(f"{path}: 'licence' must be a string")
    if "generated_at" in pack and not isinstance(pack["generated_at"], str):
        problems.append(f"{path}: 'generated_at' must be a string")
    if has_pack_header and "pack_id" in pack and not _ok_pack_id(pack["pack_id"]):
        problems.append(f"{path}: 'pack_id' must match {PACK_ID_RE.pattern}")
    if has_pack_header and "title" in pack and (not isinstance(pack["title"], str) or not pack["title"].strip()):
        problems.append(f"{path}: 'title' must be a non-empty string")

    if "athletes" in pack and isinstance(pack["athletes"], list):
        seen: set[str] = set()
        for i, ath in enumerate(pack["athletes"]):
            apath = f"{path} athletes[{i}]"
            if not isinstance(ath, dict):
                problems.append(f"{apath}: must be an object")
                continue
            qid = ath.get("id")
            if isinstance(qid, str):
                if qid in seen:
                    problems.append(f"{apath}: id {qid} appears twice in the pack")
                seen.add(qid)
            if sport_pack and isinstance(pack.get("sport"), str) and ath.get("sport") != pack["sport"]:
                problems.append(f"{apath}: sport '{ath.get('sport')}' does not match pack sport '{pack['sport']}'")
            problems.extend(_review_problems(ath, apath, not is_featured))
            # facts >= 3 in a featured pack; an extra or league pack may have fewer
            facts = ath.get("facts", [])
            if not isinstance(facts, list) or (is_featured and len(facts) < 3):
                problems.append(f"{apath}: facts must have at least 3 entries in a pack")
            if extra and not sport_pack and "team" not in ath:
                problems.append(f"{apath}: missing required field 'team' in an extra pack")

            # Run full athlete validation
            problems.extend(_validate_athlete(ath, apath))
            if data_rules:
                problems.extend(_pack_data_problems(ath, apath))
            if sport_pack and featured and card_profiles:
                problems.extend(_missing_hero_problems(ath, card_profiles, apath))

    return problems


def _review_problems(ath: dict, apath: str, extra: bool) -> list[str]:
    """Featured packs: reviewed and approved. Extra packs: approved when reviewed, else checked."""
    problems: list[str] = []
    reviewed = ath.get("reviewed")
    if not extra and not reviewed:
        problems.append(f"{apath}: reviewed must be true in a pack")
    review = ath.get("review")
    if not isinstance(review, dict):
        problems.append(f"{apath}: review must be an object")
        return problems
    status = review.get("status")
    if not extra or reviewed is True:
        if status != "approved":
            problems.append(f"{apath}: review.status must be 'approved'")
    elif status != "checked":
        problems.append(f"{apath}: review.status must be 'checked' when reviewed is false")
    return problems


# ── Index: extra packs (DATA_FORMAT section 3, `extra_packs`) ───────────────

PACK_ID_RE = re.compile(r"^[a-z0-9][a-z0-9-]{0,63}$")
EXTRA_PATH_RE = re.compile(r"^[a-z0-9_]+/[a-z0-9][a-z0-9_-]*\.json$")


def _ok_pack_id(v) -> bool:
    return isinstance(v, str) and bool(PACK_ID_RE.match(v))


def _validate_pack_ref_common(ref: dict, rpath: str, sports: set[str], required_fields: tuple[str, ...]) -> list[str]:
    """Shared validation for `extra_packs` and `sport_packs` index entries."""
    problems: list[str] = []
    for field in required_fields:
        if field not in ref:
            problems.append(f"{rpath}: missing required field '{field}'")
    if "sport" in ref and ref["sport"] not in sports:
        problems.append(f"{rpath}: sport '{ref['sport']}' is not listed in sports")
    if "pack_id" in ref and not _ok_pack_id(ref["pack_id"]):
        problems.append(f"{rpath}: 'pack_id' must match {PACK_ID_RE.pattern}")
    for field in ("pack_version", "count"):
        value = ref.get(field)
        if field in ref and (isinstance(value, bool) or not isinstance(value, int) or value < 1):
            problems.append(f"{rpath}: '{field}' must be a positive integer")
    path = ref.get("path")
    if "path" in ref:
        if not isinstance(path, str) or not EXTRA_PATH_RE.match(path) or path.endswith("/pack.json"):
            problems.append(f"{rpath}: 'path' must be '<sport>/<name>.json' and not pack.json")
        elif "sport" in ref and not path.startswith(f"{ref['sport']}/"):
            problems.append(f"{rpath}: 'path' must be under its sport's directory")
    if "title" in ref and (not isinstance(ref["title"], str) or not ref["title"].strip()):
        problems.append(f"{rpath}: 'title' must be a non-empty string")
    return problems


def _validate_extra_ref(ref, rpath: str, sports: set[str]) -> list[str]:
    """Problems with one `extra_packs` entry on its own (not its file)."""
    if not isinstance(ref, dict):
        return [f"{rpath}: must be an object"]
    problems = _validate_pack_ref_common(ref, rpath, sports, ("sport", "pack_id", "pack_version", "count", "path", "title"))
    if "bundled" in ref and not isinstance(ref["bundled"], bool):
        problems.append(f"{rpath}: 'bundled' must be a boolean")
    return problems


def _validate_sport_pack_ref(ref, rpath: str, sports: set[str]) -> list[str]:
    """Problems with one `sport_packs` entry on its own (DATA_FORMAT section 3)."""
    if not isinstance(ref, dict):
        return [f"{rpath}: must be an object"]
    problems = _validate_pack_ref_common(
        ref, rpath, sports, ("sport", "pack_id", "pack_version", "count", "path", "title", "featured")
    )
    if "sport" in ref and ref["sport"] not in SPORT_PACK_SPORTS:
        problems.append(f"{rpath}: sport '{ref['sport']}' is not allowed in sport_packs")
    if "featured" in ref and not isinstance(ref["featured"], bool):
        problems.append(f"{rpath}: 'featured' must be a boolean")
    if "bundled" in ref:
        problems.append(f"{rpath}: sport_packs entries must not have 'bundled'")
    return problems


def _validate_card_profiles(sport_id: str, card_profiles, spath: str) -> list[str]:
    """Validate `card_profiles` on a sport entry (DATA_FORMAT section 5c)."""
    if sport_id == "soccer":
        return [f"{spath}: soccer must not have card_profiles"] if card_profiles else []
    if not isinstance(card_profiles, list):
        return [f"{spath}: 'card_profiles' must be an array"]
    spec = CAREER_STATS_SPECS.get(sport_id)
    if spec is None:
        return [f"{spath}: card_profiles is not supported for sport '{sport_id}'"] if card_profiles else []
    problems: list[str] = []
    seen_ids: set[str] = set()
    default_index: int | None = None
    allowed_scopes = spec["scopes"]
    allowed_keys = spec["keys"]

    for i, prof in enumerate(card_profiles):
        ppath = f"{spath} card_profiles[{i}]"
        if not isinstance(prof, dict):
            problems.append(f"{ppath}: must be an object")
            continue
        pid = prof.get("id")
        if not isinstance(pid, str) or not pid.strip():
            problems.append(f"{ppath}.id must be a non-empty string")
        elif pid in seen_ids:
            problems.append(f"{ppath}: duplicate profile id '{pid}'")
        else:
            seen_ids.add(pid)

        positions = prof.get("positions")
        if not isinstance(positions, list) or not all(isinstance(p, str) for p in positions):
            problems.append(f"{ppath}.positions must be an array of strings")
        elif not positions:
            if default_index is not None:
                problems.append(f"{ppath}: at most one default card profile (empty positions) is allowed")
            default_index = i

        hero = prof.get("hero")
        if not isinstance(hero, list) or not 1 <= len(hero) <= 2:
            problems.append(f"{ppath}.hero must have 1 or 2 items")
        else:
            for j, item in enumerate(hero):
                problems.extend(_validate_profile_item(item, f"{ppath}.hero[{j}]", allowed_scopes, allowed_keys, is_hero=True))

        tiles = prof.get("tiles")
        if not isinstance(tiles, list) or len(tiles) > 6:
            problems.append(f"{ppath}.tiles must have 0 to 6 items")
        else:
            for j, item in enumerate(tiles):
                problems.extend(_validate_profile_item(item, f"{ppath}.tiles[{j}]", allowed_scopes, allowed_keys, is_hero=False))

    if default_index is not None and default_index != len(card_profiles) - 1:
        problems.append(f"{spath}: default card profile (empty positions) must be last")
    return problems


def _validate_profile_item(item, ipath: str, allowed_scopes: set[str], allowed_keys: dict, is_hero: bool) -> list[str]:
    """Validate one hero or tile object inside `card_profiles` (DATA_FORMAT 5c)."""
    if not isinstance(item, dict):
        return [f"{ipath}: must be an object"]
    problems: list[str] = []
    if not isinstance(item.get("label"), str) or not item["label"].strip():
        problems.append(f"{ipath}.label must be a non-empty string")

    if "awards" in item:
        if is_hero:
            problems.append(f"{ipath}: hero item cannot use 'awards'")
        awards = item["awards"]
        if not isinstance(awards, list) or not awards or not all(isinstance(a, str) and a.strip() for a in awards):
            problems.append(f"{ipath}.awards must be a non-empty array of strings")
        return problems

    scopes = item.get("scopes")
    if not isinstance(scopes, list) or not scopes or any(s not in allowed_scopes for s in scopes):
        problems.append(f"{ipath}.scopes must be a non-empty array of valid scopes")

    combine = item.get("combine")
    if combine not in ("sum", "single"):
        problems.append(f"{ipath}.combine must be 'sum' or 'single'")

    if "keys" in item:
        if not is_hero:
            problems.append(f"{ipath}: tile item cannot use 'keys'")
        if combine != "sum":
            problems.append(f"{ipath}.combine must be 'sum' when 'keys' is used")
        keys = item["keys"]
        if not isinstance(keys, list) or not keys:
            problems.append(f"{ipath}.keys must be a non-empty array")
        else:
            for k in keys:
                if not isinstance(k, dict) or k.get("key") not in allowed_keys or not isinstance(k.get("label"), str):
                    problems.append(f"{ipath}.keys entries must have a valid 'key' and string 'label'")
                elif allowed_keys[k["key"]][0] != "count":
                    problems.append(f"{ipath}: 'sum' is allowed only for count keys (not '{k['key']}')")
        return problems

    key = item.get("key")
    if key not in allowed_keys:
        problems.append(f"{ipath}.key '{key}' is not a valid stat key")
    elif combine == "sum" and allowed_keys[key][0] != "count":
        problems.append(f"{ipath}: 'sum' is allowed only for count keys (not '{key}')")
    return problems


def _validate_index(index: dict, path: str | Path, v1_dir: Path | None = None) -> list[str]:
    """Problems with the index's `packs`, `extra_packs`, `card_profiles`, and `sport_packs`; with `v1_dir`, pack files too."""
    problems: list[str] = []
    sports_by_id: dict[str, dict] = {}
    for i, s in enumerate(index.get("sports", [])):
        if isinstance(s, dict) and isinstance(s.get("id"), str):
            sports_by_id[s["id"]] = s
            if "card_profiles" in s:
                problems.extend(_validate_card_profiles(s["id"], s["card_profiles"], f"{path} sports[{i}]"))
    sports = set(sports_by_id)

    featured = [p.get("sport") for p in index.get("packs", []) if isinstance(p, dict)]
    for sport in sorted({s for s in featured if featured.count(s) > 1}):
        problems.append(f"{path}: packs lists sport '{sport}' more than once (use extra_packs)")

    extras = index.get("extra_packs", [])
    if not isinstance(extras, list):
        return problems + [f"{path}: 'extra_packs' must be an array"]
    extra_ids: set[str] = set()
    extra_paths: set[str] = set()
    for i, ref in enumerate(extras):
        rpath = f"{path} extra_packs[{i}]"
        ref_problems = _validate_extra_ref(ref, rpath, sports)
        problems.extend(ref_problems)
        if not isinstance(ref, dict):
            continue
        if ref.get("pack_id") in extra_ids:
            problems.append(f"{rpath}: pack_id '{ref.get('pack_id')}' is listed twice")
        if ref.get("path") in extra_paths:
            problems.append(f"{rpath}: path '{ref.get('path')}' is listed twice")
        extra_ids.add(ref.get("pack_id"))
        extra_paths.add(ref.get("path"))
        if v1_dir is not None and not ref_problems:
            problems.extend(_validate_listed_pack_file(ref, rpath, v1_dir, extra=True))

    deck_ids = {d.get("deck_id") for d in index.get("club_decks", []) if isinstance(d, dict)}
    sport_packs = index.get("sport_packs", [])
    if not isinstance(sport_packs, list):
        return problems + [f"{path}: 'sport_packs' must be an array"]
    sp_ids: set[str] = set()
    sp_paths: set[str] = set()
    featured_sports: set[str] = set()
    for i, ref in enumerate(sport_packs):
        rpath = f"{path} sport_packs[{i}]"
        ref_problems = _validate_sport_pack_ref(ref, rpath, sports)
        problems.extend(ref_problems)
        if not isinstance(ref, dict):
            continue
        pid = ref.get("pack_id")
        if pid in sp_ids:
            problems.append(f"{rpath}: pack_id '{pid}' is listed twice")
        if pid in extra_ids or pid in deck_ids:
            problems.append(f"{rpath}: pack_id '{pid}' collides with extra_packs or club_decks")
        if ref.get("path") in sp_paths or ref.get("path") in extra_paths:
            problems.append(f"{rpath}: path '{ref.get('path')}' is listed twice")
        if ref.get("featured") is True:
            sp = ref.get("sport")
            if sp in featured_sports:
                problems.append(f"{rpath}: sport '{sp}' has more than one featured sport_pack")
            elif isinstance(sp, str):
                featured_sports.add(sp)
        sp_ids.add(pid)
        sp_paths.add(ref.get("path"))
        if v1_dir is not None and not ref_problems:
            card_profiles = sports_by_id.get(ref["sport"], {}).get("card_profiles")
            problems.extend(
                _validate_listed_pack_file(
                    ref,
                    rpath,
                    v1_dir,
                    sport_pack=True,
                    featured=ref["featured"],
                    card_profiles=card_profiles,
                )
            )
    return problems


def _validate_listed_pack_file(ref: dict, rpath: str, v1_dir: Path, **pack_kwargs) -> list[str]:
    """The pack file an index entry points to: present, valid, and agreeing with the entry."""
    file = v1_dir / ref["path"]
    if not file.exists():
        return [f"{rpath}: {ref['path']} does not exist"]
    try:
        pack = json.loads(file.read_text(encoding="utf-8"))
    except json.JSONDecodeError as exc:
        return [f"{ref['path']}: invalid JSON – {exc}"]
    if not isinstance(pack, dict):
        return [f"{ref['path']}: must be a JSON object"]
    problems = _validate_pack(pack, ref["path"], **pack_kwargs)
    for field in ("pack_id", "sport", "pack_version", "title"):
        if field in pack and pack[field] != ref[field]:
            problems.append(f"{rpath}: '{field}' is {ref[field]!r} but {ref['path']} has {pack[field]!r}")
    athletes = pack.get("athletes")
    if isinstance(athletes, list):
        if not athletes:
            problems.append(f"{ref['path']}: athletes must not be empty")
        if len(athletes) != ref["count"]:
            problems.append(f"{rpath}: count is {ref['count']} but {ref['path']} has {len(athletes)} athletes")
    return problems


# ── Main ────────────────────────────────────────────────────────────────────


def _override_pack_problems(sport: str, drafts: dict[str, dict]) -> list[str]:
    """The pack's `teams` and `awards` must equal the normalised draft plus its overrides, so a hand edit of pack.json is caught."""
    pack_file = ROOT / "content" / "v1" / sport / "pack.json"
    if not pack_file.exists():
        return _override_sport_pack_problems(sport, drafts)
    try:
        pack = json.loads(pack_file.read_text(encoding="utf-8"))
    except json.JSONDecodeError:
        return []
    overrides = load_overrides(sport)
    problems = []
    for ath in pack.get("athletes", []):
        entry = overrides.get(ath.get("id"))
        draft = drafts.get(ath.get("id"))
        if not entry or draft is None:
            continue
        try:
            expected = apply_overrides(normalise_for_pack(draft), entry)
        except ValueError as exc:
            problems.append(f"content/overrides/{sport}.json: {exc}")
            continue
        for field in ("teams", "awards"):
            if expected.get(field) != ath.get(field):
                problems.append(f"content/v1/{sport}/pack.json: {ath['id']} {field} differ from draft + overrides; rebuild with build_pack.py")
    return problems


def _override_sport_pack_problems(sport: str, drafts: dict[str, dict]) -> list[str]:
    """A sport pack's `awards` must equal the draft's plus the override's award ops."""
    pack_file = ROOT / "content" / "v1" / sport / "stars.json"
    try:
        athletes = json.loads(pack_file.read_text(encoding="utf-8"))["athletes"]
    except (OSError, ValueError, KeyError):
        return []  # no sport pack, or the pack checks report it
    overrides = load_overrides(sport, ROOT / "content" / "overrides")
    problems = []
    for ath in athletes:
        entry = overrides.get(ath.get("id"))
        draft = drafts.get(ath.get("id"))
        if not entry or not entry.get("awards") or draft is None:
            continue
        if apply_award_overrides(draft.get("awards") or [], entry) != ath.get("awards"):
            problems.append(f"content/v1/{sport}/stars.json: {ath['id']} awards differ from draft + overrides; "
                            "rebuild with build_pack.py --build-sport-pack")
    return problems


def _signature_problems(v1_dir: Path) -> list[str]:
    """Wrong approved rows of content/signatures/, and a player whose signature differs between listed packs."""
    problems: list[str] = []
    for file in sorted((v1_dir.parent / "signatures").glob("*.csv")):
        try:
            signatures.load(file.stem, file.parent)
        except ValueError as exc:
            problems.append(f"content/signatures: {exc}")
    try:
        index = json.loads((v1_dir / "index.json").read_text(encoding="utf-8"))
        entries = signatures.listed_packs(index)
    except (OSError, ValueError, KeyError, TypeError, AttributeError):
        return problems  # _validate_index reports a broken index
    seen: dict[tuple, tuple] = {}
    for entry in entries:
        try:
            athletes = json.loads((v1_dir / entry["path"]).read_text(encoding="utf-8"))["athletes"]
            players = [((a.get("sport"), a.get("id")), a.get("signature")) for a in athletes]
        except (OSError, ValueError, KeyError, TypeError, AttributeError):
            continue  # reported by the pack checks
        for key, signature in players:
            first, path = seen.setdefault(key, (signature, entry["path"]))
            if first != signature:
                problems.append(f"content/v1/{entry['path']}: {key[1]} signature differs from the one in {path}; "
                                "run tools/content/signatures.py")
    return problems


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

    # Override files: content/overrides/<sport>.json (DATA_FORMAT 5a); the pack must be drafts + overrides
    overrides_dir = ROOT / "content" / "overrides"
    if overrides_dir.exists():
        for ov_file in sorted(overrides_dir.glob("*.json")):
            sport = ov_file.stem
            drafts = {}
            for json_file in sorted((athletes_dir / sport).glob("*.json")):
                try:
                    d = json.loads(json_file.read_text(encoding="utf-8"))
                    drafts[d["id"]] = d
                except (json.JSONDecodeError, KeyError):
                    continue
            problems.extend(validate_overrides(sport, drafts))
            problems.extend(_override_pack_problems(sport, drafts))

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

        # The index and the extra packs it lists (content/v1/<sport>/<name>.json)
        index_file = v1_dir / "index.json"
        if index_file.exists():
            try:
                index = json.loads(index_file.read_text(encoding="utf-8"))
            except json.JSONDecodeError as exc:
                problems.append(f"{index_file.relative_to(ROOT)}: invalid JSON – {exc}")
            else:
                problems.extend(_validate_index(index, index_file.relative_to(ROOT), v1_dir))
        problems.extend(_signature_problems(v1_dir))

    return problems


def validate_extra_file(path: str, v1_dir: Path | None = None) -> list[str]:
    """Problems with an extra pack file that the index does not list yet (DATA_FORMAT 4a).

    `path` is relative to content/v1/, e.g. `soccer/wc2026.json`. Used before `build_pack.py
    --register-extra` lists the pack; once listed, validate_all() checks it through the index.
    """
    file = (v1_dir or ROOT / "content" / "v1") / path
    if not file.exists():
        return [f"{path}: does not exist"]
    try:
        pack = json.loads(file.read_text(encoding="utf-8"))
    except json.JSONDecodeError as exc:
        return [f"{path}: invalid JSON – {exc}"]
    if not isinstance(pack, dict):
        return [f"{path}: must be a JSON object"]
    problems = _validate_pack(pack, path, extra=True)
    if isinstance(pack.get("athletes"), list) and not pack["athletes"]:
        problems.append(f"{path}: athletes must not be empty")
    return problems


def main(argv: list[str] | None = None) -> None:
    import argparse

    parser = argparse.ArgumentParser(description="Validate FanDeck content files")
    parser.add_argument("--extra", action="append", default=[], metavar="PATH",
                        help="also validate this unlisted extra pack file under content/v1/ (repeatable)")
    args = parser.parse_args(argv)
    problems = validate_all()
    for path in args.extra:
        problems.extend(validate_extra_file(path))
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

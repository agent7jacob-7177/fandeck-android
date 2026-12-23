"""Tests for career_stats (DATA_FORMAT 5b), card_profiles hero rules (5c), and sport_packs (3, 4b) in validate.py.

Each rule has at least one passing and one failing test. Tests use only stdlib + pytest; no network.
"""
from __future__ import annotations

import copy
import json
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import validate as v  # noqa: E402

ROOT = Path(__file__).resolve().parents[3]
MULTI_SPORT_DIR = ROOT / "docs" / "fixtures" / "multi_sport"
SPORT_STATS_FIXTURE = Path(__file__).parent / "fixtures" / "sport_stats.json"


def _index_example() -> dict:
    return json.loads((MULTI_SPORT_DIR / "index_example.json").read_text(encoding="utf-8"))


def _profiles_for(sport: str) -> list[dict]:
    return next(s["card_profiles"] for s in _index_example()["sports"] if s["id"] == sport)


def _athlete(sport: str = "cricket", **overrides) -> dict:
    url = "https://en.wikipedia.org/wiki/Test_Athlete"
    base = {
        "id": "Q1",
        "name": "Test Athlete",
        "sport": sport,
        "reviewed": True,
        "countries": ["India"],
        "positions": [] if sport == "tennis" else ["batter"] if sport == "cricket" else [],
        "teams": [],
        "awards": [],
        "facts": [{"text": f"Fact {i}", "source_url": url} for i in range(3)],
        "events": [],
        "links": {"wikipedia": url},
        "sources": [url],
        "review": {"status": "approved", "checked_by": "test", "approved_by": "test", "flags": []},
    }
    base.update(overrides)
    return base


def _block(scope: str, stats: dict[str, str], **overrides) -> dict:
    blk = {
        "scope": scope,
        "stats": stats,
        "as_of": "2026-12-14",
        "source_url": "https://en.wikipedia.org/wiki/Test_Athlete",
        "revid": 1392413243,
    }
    blk.update(overrides)
    return blk


def _sport_pack(sport: str, athletes: list[dict], pack_id: str | None = None, title: str = "Test stars") -> dict:
    return {
        "schema_version": 1,
        "pack_id": pack_id or f"{sport.replace('_', '-')}-stars",
        "pack_version": 1,
        "sport": sport,
        "title": title,
        "generated_at": "2026-12-22T00:00:00Z",
        "licence": "CC BY-SA 4.0",
        "athletes": athletes,
    }


# ── Known scope and keys per sport (DATA_FORMAT 5b) ─────────────────────────


@pytest.mark.parametrize(
    ("sport", "blocks"),
    [
        ("cricket", [_block("Test", {"matches": "10", "runs": "500"}), _block("ODI", {"wickets": "12"}), _block("T20I", {"hundreds": "0"})]),
        ("basketball", [_block("NBA", {"games": "100", "points_per_game": "20.5"}), _block("WNBA", {"rebounds_per_game": "8.1"})]),
        ("tennis", [_block("Singles", {"singles_titles": "10", "win_loss": "120-30", "best_ranking": "2"}), _block("Ranking", {"current_ranking": "5"})]),
        ("baseball", [_block("MLB", {"home_runs": "50", "batting_average": ".280"}), _block("NPB", {"era": "2.10", "win_loss": "10-5"})]),
        ("american_football", [_block("NFL", {"games": "50", "passing_yards": "12000", "sacks": "0.5"})]),
    ],
)
def test_known_scopes_and_keys_good(sport, blocks):
    ath = _athlete(sport, career_stats=blocks)
    assert v._validate_athlete(ath, f"{sport}.json") == []


@pytest.mark.parametrize(
    ("sport", "block", "snippet"),
    [
        ("cricket", _block("IPL", {"matches": "10"}), "not valid for cricket"),
        ("basketball", _block("EuroLeague", {"games": "10"}), "not valid for basketball"),
        ("tennis", _block("Doubles", {"singles_titles": "5"}), "not valid for tennis"),
        ("baseball", _block("KBO", {"home_runs": "10"}), "not valid for baseball"),
        ("american_football", _block("NCAA", {"games": "10"}), "not valid for american_football"),
        ("cricket", _block("Test", {"sixes": "5"}), "not a valid key for cricket"),
        ("basketball", _block("NBA", {"steals_per_game": "1.5"}), "not a valid key for basketball"),
        ("tennis", _block("Singles", {"aces": "100"}), "not a valid key for tennis"),
        ("tennis", _block("Singles", {"current_ranking": "3"}), "belongs in 'Ranking'"),
        ("tennis", _block("Ranking", {"best_ranking": "1"}), "not allowed in tennis 'Ranking'"),
        ("baseball", _block("MLB", {"stolen_bases": "15"}), "not a valid key for baseball"),
        ("american_football", _block("NFL", {"fumbles": "4"}), "not a valid key for american_football"),
    ],
)
def test_unknown_scope_or_key_bad(sport, block, snippet):
    ath = _athlete(sport, career_stats=[block])
    problems = v._validate_athlete(ath, f"{sport}.json")
    assert any(snippet in p for p in problems), problems


def test_empty_stats_map_bad():
    ath = _athlete("cricket", career_stats=[_block("Test", {})])
    problems = v._validate_athlete(ath, "cricket.json")
    assert any("non-empty object" in p for p in problems)


# ── Text format per kind: count, average, record ────────────────────────────


@pytest.mark.parametrize(
    ("sport", "scope", "stats"),
    [
        ("cricket", "Test", {"matches": "1", "runs": "0"}),
        ("american_football", "NFL", {"sacks": "130.5", "tackles": "422"}),
        ("baseball", "MLB", {"batting_average": ".291", "era": "2.61"}),
        ("basketball", "NBA", {"assists_per_game": ".5", "points_per_game": "26.8"}),
        ("cricket", "ODI", {"bowling_average": "136.00"}),
        ("tennis", "Singles", {"win_loss": "329-70", "best_ranking": "1"}),
        ("tennis", "Ranking", {"current_ranking": "1221"}),
    ],
)
def test_stat_text_format_good(sport, scope, stats):
    ath = _athlete(sport, career_stats=[_block(scope, stats)])
    assert v._validate_athlete(ath, "good.json") == []


@pytest.mark.parametrize(
    ("sport", "scope", "stats", "snippet"),
    [
        ("cricket", "Test", {"runs": "9,230"}, "valid count"),
        ("cricket", "Test", {"runs": "-5"}, "valid count"),
        ("cricket", "Test", {"runs": "10.5"}, "valid count"),
        ("cricket", "Test", {"runs": "05"}, "valid count"),
        ("american_football", "NFL", {"sacks": "130.2"}, "valid count"),
        ("cricket", "Test", {"runs": 9230}, "must be a string"),
        ("baseball", "MLB", {"batting_average": "0.291*"}, "valid average"),
        ("baseball", "MLB", {"era": "1,234.5"}, "valid average"),
        ("basketball", "NBA", {"points_per_game": "-2.0"}, "valid average"),
        ("basketball", "NBA", {"points_per_game": "00.5"}, "valid average"),
        ("basketball", "NBA", {"points_per_game": ""}, "valid average"),
        ("tennis", "Singles", {"win_loss": "329–70"}, "ASCII hyphen"),
        ("tennis", "Singles", {"win_loss": "329 - 70"}, "ASCII hyphen"),
        ("baseball", "MLB", {"win_loss": "33"}, "ASCII hyphen"),
        ("tennis", "Singles", {"best_ranking": "No. 1"}, "positive integer ranking"),
        ("tennis", "Ranking", {"current_ranking": "0"}, "positive integer ranking"),
    ],
)
def test_stat_text_format_bad(sport, scope, stats, snippet):
    ath = _athlete(sport, career_stats=[_block(scope, stats)])
    problems = v._validate_athlete(ath, "bad.json")
    assert any(snippet in p for p in problems), problems


# ── as_of, source_url, revid, duplicate scope ───────────────────────────────


@pytest.mark.parametrize("as_of", ["2026", "2026-12", "2026-12-14"])
def test_as_of_partial_date_good(as_of):
    ath = _athlete("cricket", career_stats=[_block("Test", {"runs": "100"}, as_of=as_of)])
    assert v._validate_athlete(ath, "a.json") == []


@pytest.mark.parametrize("as_of", ["2025-26", "2026-2", "2026-02-30", "14 Dec 2026", None, ""])
def test_as_of_bad(as_of):
    blk = _block("Test", {"runs": "100"}, as_of=as_of)
    if as_of is None:
        del blk["as_of"]
    ath = _athlete("cricket", career_stats=[blk])
    problems = v._validate_athlete(ath, "a.json")
    assert any(".as_of must be a partial date" in p for p in problems), problems


def test_source_url_good_with_fragment():
    ath = _athlete(
        "cricket",
        career_stats=[_block("Test", {"runs": "100"}, source_url="https://en.wikipedia.org/wiki/Test_Athlete#Career_statistics")],
    )
    assert v._validate_athlete(ath, "a.json") == []


@pytest.mark.parametrize(
    ("url", "snippet"),
    [
        ("https://fr.wikipedia.org/wiki/Test_Athlete", "en.wikipedia.org"),
        ("http://en.wikipedia.org/wiki/Test_Athlete", "en.wikipedia.org"),
        ("https://espncricinfo.com/player", "en.wikipedia.org"),
        ("https://en.wikipedia.org/wiki/Other_Player", "not in sources"),
        (None, "en.wikipedia.org"),
    ],
)
def test_source_url_bad(url, snippet):
    blk = _block("Test", {"runs": "100"}, source_url=url)
    if url is None:
        del blk["source_url"]
    ath = _athlete("cricket", career_stats=[blk])
    problems = v._validate_athlete(ath, "a.json")
    assert any(snippet in p for p in problems), problems


def test_revid_good():
    ath = _athlete("cricket", career_stats=[_block("Test", {"runs": "100"}, revid=1)])
    assert v._validate_athlete(ath, "a.json") == []


@pytest.mark.parametrize("revid", [0, -10, True, "1392413243", 1.5, None])
def test_revid_bad(revid):
    blk = _block("Test", {"runs": "100"}, revid=revid)
    if revid is None:
        del blk["revid"]
    ath = _athlete("cricket", career_stats=[blk])
    problems = v._validate_athlete(ath, "a.json")
    assert any(".revid must be a positive integer" in p for p in problems), problems


def test_no_scope_twice_good_and_bad():
    good = _athlete("cricket", career_stats=[_block("Test", {"runs": "100"}), _block("ODI", {"runs": "200"})])
    assert v._validate_athlete(good, "a.json") == []

    bad = _athlete("cricket", career_stats=[_block("Test", {"runs": "100"}), _block("Test", {"runs": "200"})])
    problems = v._validate_athlete(bad, "a.json")
    assert any("duplicate scope 'Test'" in p for p in problems)


# ── Tennis rules: empty positions & Slams sum <= singles_titles ─────────────


def test_tennis_positions_empty_good_and_bad():
    good = _athlete("tennis", positions=[])
    assert v._validate_athlete(good, "t.json") == []

    bad = _athlete("tennis", positions=["singles"])
    problems = v._validate_athlete(bad, "t.json")
    assert any("tennis athletes must have empty positions" in p for p in problems)


def test_tennis_slams_sum_le_singles_titles_good():
    equal = _athlete(
        "tennis",
        career_stats=[_block("Singles", {"french_open_titles": "4", "wimbledon_titles": "1", "singles_titles": "5"})],
    )
    assert v._validate_athlete(equal, "t.json") == []

    no_titles = _athlete("tennis", career_stats=[_block("Singles", {"wimbledon_titles": "2"})])
    assert v._validate_athlete(no_titles, "t.json") == []

    no_slams = _athlete("tennis", career_stats=[_block("Singles", {"singles_titles": "5"})])
    assert v._validate_athlete(no_slams, "t.json") == []


def test_tennis_slams_sum_gt_singles_titles_bad():
    bad = _athlete(
        "tennis",
        career_stats=[
            _block(
                "Singles",
                {
                    "australian_open_titles": "1",
                    "french_open_titles": "2",
                    "wimbledon_titles": "2",
                    "us_open_titles": "2",
                    "singles_titles": "6",
                },
            )
        ],
    )
    problems = v._validate_athlete(bad, "t.json")
    assert any("exceeds singles_titles" in p for p in problems)


# ── Plausible ranges & fixtures ─────────────────────────────────────────────


@pytest.mark.parametrize(
    "fixture_name",
    ["cricket.json", "basketball.json", "tennis.json", "baseball.json", "american_football.json"],
)
def test_docs_multi_sport_fixtures_pass(fixture_name):
    ath = json.loads((MULTI_SPORT_DIR / fixture_name).read_text(encoding="utf-8"))
    assert v._validate_career_stats(ath, fixture_name) == []


def test_all_sport_stats_fixture_players_pass():
    pages = json.loads(SPORT_STATS_FIXTURE.read_text(encoding="utf-8"))
    for name, page in pages.items():
        url = f"https://en.wikipedia.org/wiki/{name.replace(' ', '_')}"
        blocks = [
            {
                "scope": b["scope"],
                "stats": b["stats"],
                "as_of": b.get("as_of", "2026-12-22"),
                "source_url": url,
                "revid": page["revid"],
            }
            for b in page["blocks"]
        ]
        ath = _athlete(page["sport"], name=name, sources=[url], career_stats=blocks)
        assert v._validate_career_stats(ath, name) == []


@pytest.mark.parametrize(
    ("sport", "scope", "stats"),
    [
        ("cricket", "Test", {"matches": "0"}),
        ("cricket", "Test", {"matches": "5000"}),
        ("cricket", "ODI", {"runs": "50000"}),
        ("cricket", "Test", {"batting_average": "600.0"}),
        ("basketball", "NBA", {"games": "0"}),
        ("basketball", "NBA", {"points_per_game": "80.0"}),
        ("basketball", "NBA", {"rebounds_per_game": "50.0"}),
        ("basketball", "NBA", {"assists_per_game": "40.0"}),
        ("tennis", "Singles", {"australian_open_titles": "30"}),
        ("tennis", "Singles", {"win_loss": "3000-10"}),
        ("tennis", "Ranking", {"current_ranking": "9999"}),
        ("baseball", "MLB", {"batting_average": "1.500"}),
        ("baseball", "MLB", {"home_runs": "2000"}),
        ("baseball", "MLB", {"era": "99.0"}),
        ("american_football", "NFL", {"passer_rating": "158.4"}),
        ("american_football", "NFL", {"passing_yards": "200000"}),
        ("american_football", "NFL", {"sacks": "500.5"}),
    ],
)
def test_implausible_ranges_bad(sport, scope, stats):
    ath = _athlete(sport, career_stats=[_block(scope, stats)])
    problems = v._validate_athlete(ath, "range.json")
    assert any("outside plausible range" in p for p in problems), problems


# ── Featured sport pack hero requirement (DATA_FORMAT 5c) ───────────────────


@pytest.mark.parametrize(
    ("sport", "positions", "blocks"),
    [
        # Cricket: default batter profile via sub-position
        ("cricket", ["top-order batter"], [_block("Test", {"runs": "9230"}), _block("ODI", {"runs": "15449"})]),
        # Cricket: group match (fast bowler -> bowler)
        ("cricket", ["fast bowler"], [_block("Test", {"wickets": "241"}), _block("T20I", {"wickets": "126"})]),
        # Cricket: multi-hero (all-rounder)
        ("cricket", ["all-rounder"], [_block("Test", {"runs": "4000", "wickets": "300"})]),
        # Basketball: default player profile
        ("basketball", ["small forward"], [_block("NBA", {"points_per_game": "26.8"})]),
        # Tennis: missing Grand Slam keys count as 0 when Singles block is present
        ("tennis", [], [_block("Singles", {"singles_titles": "5", "win_loss": "120-50", "best_ranking": "18"})]),
        # Baseball: two-way player (both home_runs and era)
        ("baseball", ["two-way player"], [_block("MLB", {"home_runs": "310", "era": "2.83"})]),
        # American football: group match (outside linebacker -> linebacker -> defender)
        ("american_football", ["outside linebacker"], [_block("NFL", {"sacks": "130.5", "tackles": "422"})]),
    ],
)
def test_featured_sport_pack_hero_good(sport, positions, blocks):
    ath = _athlete(sport, positions=positions, career_stats=blocks)
    pack = _sport_pack(sport, [ath])
    problems = v._validate_pack(
        pack, "stars.json", sport_pack=True, featured=True, card_profiles=_profiles_for(sport)
    )
    assert problems == []


@pytest.mark.parametrize(
    ("sport", "positions", "blocks", "snippet"),
    [
        # Missing career_stats completely
        ("basketball", ["guard"], None, "missing hero stat 'Points per game'"),
        # Single-combine profile missing one of two hero stats
        ("american_football", ["quarterback"], [_block("NFL", {"passing_yards": "39489"})], "missing hero stat 'passing_touchdowns'"),
        # Sum-combine profile missing key in one of athlete's scopes (5c: never partial total)
        ("cricket", ["batter"], [_block("Test", {"runs": "5000"}), _block("ODI", {"matches": "100"})], "missing hero stat 'runs'"),
        # Tennis player with Ranking only (no Singles block)
        ("tennis", [], [_block("Ranking", {"current_ranking": "15"})], "missing hero stat 'Grand Slam titles'"),
        # Group-matched baseball pitcher missing era
        ("baseball", ["starting pitcher"], [_block("MLB", {"win_loss": "100-50"})], "missing hero stat 'era'"),
    ],
)
def test_featured_sport_pack_hero_bad(sport, positions, blocks, snippet):
    kwargs = {"positions": positions}
    if blocks is not None:
        kwargs["career_stats"] = blocks
    ath = _athlete(sport, **kwargs)
    pack = _sport_pack(sport, [ath])
    problems = v._validate_pack(
        pack, "stars.json", sport_pack=True, featured=True, card_profiles=_profiles_for(sport)
    )
    assert any(snippet in p for p in problems), problems


def test_league_sport_pack_does_not_require_hero_and_team_is_optional():
    ath = _athlete(
        "basketball",
        reviewed=False,
        facts=[],
        positions=["guard"],
        review={"status": "checked", "checked_by": "bot", "flags": []},
    )
    pack = _sport_pack("basketball", [ath], pack_id="basketball-nba-2026-27", title="NBA 2026-27")
    problems = v._validate_pack(
        pack, "nba.json", sport_pack=True, featured=False, card_profiles=_profiles_for("basketball")
    )
    assert problems == []


# ── sport_packs index & file validation (DATA_FORMAT 3 & 4b) ────────────────


def test_index_example_passes_validation():
    assert v._validate_index(_index_example(), "index_example.json") == []


def test_sport_packs_end_to_end_good(tmp_path):
    index = _index_example()
    cricket_ath = _athlete(
        "cricket",
        positions=["top-order batter"],
        career_stats=[_block("Test", {"runs": "9230"})],
    )
    league_ath = _athlete(
        "cricket",
        reviewed=False,
        facts=[],
        positions=["bowler"],
        review={"status": "checked", "checked_by": "bot", "flags": []},
    )
    index["sport_packs"] = [
        {
            "sport": "cricket",
            "pack_id": "cricket-stars",
            "pack_version": 1,
            "count": 1,
            "path": "cricket/stars.json",
            "title": "Cricket stars",
            "featured": True,
        },
        {
            "sport": "cricket",
            "pack_id": "cricket-ipl-2027",
            "pack_version": 1,
            "count": 1,
            "path": "cricket/ipl-2027.json",
            "title": "IPL 2027",
            "featured": False,
        },
    ]
    (tmp_path / "cricket").mkdir()
    (tmp_path / "cricket" / "stars.json").write_text(
        json.dumps(_sport_pack("cricket", [cricket_ath], title="Cricket stars")), encoding="utf-8"
    )
    (tmp_path / "cricket" / "ipl-2027.json").write_text(
        json.dumps(_sport_pack("cricket", [league_ath], pack_id="cricket-ipl-2027", title="IPL 2027")),
        encoding="utf-8",
    )
    assert v._validate_index(index, "index.json", tmp_path) == []


def test_sport_packs_index_rules_bad():
    index = _index_example()
    index["sports"].append({"id": "soccer", "name": "Soccer", "wikidata_sport_qids": ["Q2736"], "position_label": "Position"})
    index["extra_packs"] = [
        {
            "sport": "soccer",
            "pack_id": "taken-id",
            "pack_version": 1,
            "count": 1,
            "path": "soccer/extra.json",
            "title": "Extra",
        }
    ]
    index["sport_packs"] = [
        {
            "sport": "soccer",
            "pack_id": "taken-id",
            "pack_version": 1,
            "count": 1,
            "path": "soccer/stars.json",
            "title": "Bad soccer",
            "featured": True,
            "bundled": False,
        },
        {
            "sport": "cricket",
            "pack_id": "cricket-stars-2",
            "pack_version": 1,
            "count": 1,
            "path": "cricket/stars2.json",
            "title": "Stars 2",
            "featured": True,
        },
        {
            "sport": "cricket",
            "pack_id": "cricket-stars-3",
            "pack_version": 1,
            "count": 1,
            "path": "cricket/stars3.json",
            "title": "Stars 3",
            "featured": True,
        },
    ]
    problems = v._validate_index(index, "index.json")
    assert any("not allowed in sport_packs" in p for p in problems)
    assert any("collides with extra_packs" in p for p in problems)
    assert any("must not have 'bundled'" in p for p in problems)
    assert any("more than one featured sport_pack" in p for p in problems)


def test_sport_pack_athlete_sport_mismatch_bad():
    ath = _athlete("basketball", career_stats=[_block("NBA", {"points_per_game": "25.0"})])
    pack = _sport_pack("cricket", [ath])
    problems = v._validate_pack(pack, "stars.json", sport_pack=True, featured=True)
    assert any("does not match pack sport 'cricket'" in p for p in problems)


# ── Soccer athletes unaffected ──────────────────────────────────────────────


def test_soccer_athletes_unaffected():
    soccer = {
        "id": "Q615",
        "name": "Lionel Messi",
        "sport": "soccer",
        "reviewed": False,
        "countries": ["Argentina"],
        "positions": ["forward"],
        "teams": [{"team_id": "Q7156", "team_name": "FC Barcelona", "kind": "club", "loan": False, "stats": {"goals": 474}}],
        "awards": [],
        "sources": ["https://en.wikipedia.org/wiki/Lionel_Messi"],
        "links": {},
    }
    assert v._validate_athlete(soccer, "messi.json") == []

    bad = copy.deepcopy(soccer)
    bad["career_stats"] = [_block("Test", {"runs": "10"})]
    problems = v._validate_athlete(bad, "messi.json")
    assert any("not used for soccer" in p for p in problems)

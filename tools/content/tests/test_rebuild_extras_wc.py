"""Tests for syncing senior national spells from World Cup 2026 drafts into extra packs."""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import rebuild_extras as rx  # noqa: E402


def _spell(team_id, kind, start, stats, **extra):
    out = {
        "team_id": team_id,
        "team_name": f"Team {team_id}",
        "kind": kind,
        "start": start,
        "loan": False,
        "stats": stats,
    }
    out.update(extra)
    return out


def test_missing_senior_national_spell_added_in_date_order():
    athlete = {
        "id": "Q1",
        "name": "Player One",
        "sport": "soccer",
        "awards": [],
        "teams": [
            _spell("Q10", "club", "2019", {"appearances": 20, "goals": 2}),
            _spell("Q20", "club", "2023", {"appearances": 50, "goals": 10}),
        ],
    }
    draft = {"id": "Q1", "awards": [], "teams": athlete["teams"]}
    wc_spell = _spell(
        "Q30",
        "national",
        "2021",
        {"appearances": 32, "goals": 3},
        source="infobox",
        as_of="2026-07-04",
        source_url="https://en.wikipedia.org/wiki/Player_One",
        revid=1384578379,
    )
    wc_draft = {"id": "Q1", "teams": [wc_spell]}

    assert rx.update_athlete(athlete, draft, None, wc_draft=wc_draft)
    assert [t["team_id"] for t in athlete["teams"]] == ["Q10", "Q30", "Q20"]
    added = athlete["teams"][1]
    assert added["stats"] == {"appearances": 32, "goals": 3}
    assert added["source"] == "infobox"
    assert added["as_of"] == "2026-07-04"
    assert added["source_url"] == "https://en.wikipedia.org/wiki/Player_One"
    assert added["revid"] == 1384578379


def test_newer_as_of_wins_and_undated_conflict_is_listed():
    # WC draft has newer as_of -> WC wins
    athlete = {
        "id": "Q1",
        "name": "Newer WC",
        "sport": "soccer",
        "awards": [],
        "teams": [_spell("Q30", "national", "2021", {"appearances": 10, "goals": 1}, as_of="2026-01-01")],
    }
    draft = {"id": "Q1", "awards": [], "teams": []}
    wc_draft = {
        "id": "Q1",
        "teams": [_spell("Q30", "national", "2021", {"appearances": 15, "goals": 2}, as_of="2026-07-01")],
    }
    undated = []
    assert rx.update_athlete(athlete, draft, None, wc_draft=wc_draft, undated=undated)
    assert athlete["teams"][0]["stats"] == {"appearances": 15, "goals": 2}
    assert undated == []

    # Pack spell has newer as_of -> pack wins
    athlete2 = {
        "id": "Q2",
        "name": "Newer Pack",
        "sport": "soccer",
        "awards": [],
        "teams": [_spell("Q30", "national", "2021", {"appearances": 20, "goals": 4}, as_of="2026-09-01")],
    }
    assert not rx.update_athlete(athlete2, draft, None, wc_draft=wc_draft, undated=undated)
    assert athlete2["teams"][0]["stats"] == {"appearances": 20, "goals": 4}
    assert undated == []

    # Neither has as_of -> change nothing and list the player
    athlete3 = {
        "id": "Q3",
        "name": "Undated Player",
        "sport": "soccer",
        "awards": [],
        "teams": [_spell("Q30", "national", "2021", {"appearances": 10, "goals": 1})],
    }
    wc_undated = {"id": "Q3", "teams": [_spell("Q30", "national", "2021", {"appearances": 12, "goals": 2})]}
    assert not rx.update_athlete(athlete3, draft, None, wc_draft=wc_undated, undated=undated)
    assert athlete3["teams"][0]["stats"] == {"appearances": 10, "goals": 1}
    assert len(undated) == 1 and "Q3" in undated[0]


def test_featured_player_untouched_by_wc_draft():
    featured_teams = [_spell("Q30", "national", "2021", {"appearances": 50, "goals": 10})]
    athlete = {
        "id": "Q1",
        "name": "Featured",
        "sport": "soccer",
        "awards": [],
        "teams": featured_teams,
    }
    draft = {"id": "Q1", "awards": [], "teams": []}
    wc_draft = {
        "id": "Q1",
        "teams": [_spell("Q30", "national", "2021", {"appearances": 99, "goals": 99}, as_of="2026-12-01")],
    }
    assert not rx.update_athlete(athlete, draft, None, teams=featured_teams, wc_draft=wc_draft)
    assert athlete["teams"][0]["stats"] == {"appearances": 50, "goals": 10}


def test_youth_and_club_spells_untouched():
    youth = _spell("Q40", "youth", "2018", {"appearances": 5, "goals": 0})
    club = _spell("Q10", "club", "2019", {"appearances": 20, "goals": 2})
    athlete = {"id": "Q1", "name": "Youth", "sport": "soccer", "awards": [], "teams": [youth, club]}
    draft = {"id": "Q1", "awards": [], "teams": [youth, club]}
    wc_draft = {
        "id": "Q1",
        "teams": [
            _spell("Q40", "youth", "2018", {"appearances": 9, "goals": 1}, as_of="2026-07-01"),
            _spell("Q99", "club", "2020", {"appearances": 30, "goals": 5}, as_of="2026-07-01"),
        ],
    }
    assert not rx.update_athlete(athlete, draft, None, wc_draft=wc_draft)
    assert athlete["teams"] == [youth, club]


def test_second_run_without_changes():
    athlete = {
        "id": "Q1",
        "name": "Idempotent",
        "sport": "soccer",
        "awards": [],
        "teams": [_spell("Q10", "club", "2019", {"appearances": 20, "goals": 2})],
    }
    draft = {"id": "Q1", "awards": [], "teams": athlete["teams"]}
    wc_draft = {
        "id": "Q1",
        "teams": [_spell("Q30", "national", "2021", {"appearances": 32, "goals": 3}, as_of="2026-07-04")],
    }
    assert rx.update_athlete(athlete, draft, None, wc_draft=wc_draft)
    assert not rx.update_athlete(athlete, draft, None, wc_draft=wc_draft)

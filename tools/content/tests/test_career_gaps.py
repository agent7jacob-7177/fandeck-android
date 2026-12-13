"""Tests for tools/content/career_gaps.py.

Each issue is tested with a fixture that triggers it; sums verify youth
spells are excluded and that missing stats count as 0 in sums.
"""
import json
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import career_gaps as cg  # noqa: E402


# ── Fixtures ────────────────────────────────────────────────────────────────


def _pack(athletes: list[dict]) -> dict:
    return {
        "schema_version": 1,
        "pack_version": 1,
        "sport": "soccer",
        "generated_at": "2026-12-01T00:00:00Z",
        "licence": "CC BY-SA 4.0",
        "athletes": athletes,
    }


def _row(pack_path: str, ath: dict) -> dict:
    return cg._build_row(pack_path, ath)


# ── Helper row fields ───────────────────────────────────────────────────────


def _assert_row(r: dict, *, issues: list[str] | None = None, **fields) -> None:
    for k, v in fields.items():
        assert r[k] == v, f"{k}: expected {v!r}, got {r[k]!r}"
    if issues is not None:
        actual = sorted(r["issues"].split(";")) if r["issues"] else []
        assert actual == sorted(issues), (
            f"issues: expected {issues!r}, got {r['issues']!r}"
        )


# ── Good athlete (all stats present) ────────────────────────────────────────


def test_good_athlete():
    ath = {
        "id": "Q1",
        "name": "Test Athlete",
        "teams": [
            {
                "team_id": "Q2",
                "team_name": "FC Club",
                "kind": "club",
                "start": "2020",
                "end": "2023",
                "stats": {"appearances": 100, "goals": 30},
            },
            {
                "team_id": "Q3",
                "team_name": "National Team",
                "kind": "national",
                "start": "2021",
                "end": "2024",
                "stats": {"appearances": 50, "goals": 5},
            },
        ],
    }
    r = _row("test_pack.json", ath)
    _assert_row(
        r,
        id="Q1",
        name="Test Athlete",
        squad_team="",
        n_club=1,
        n_club_no_stats=0,
        n_national=1,
        n_national_no_stats=0,
        club_apps=100,
        club_goals=30,
        national_apps=50,
        national_goals=5,
        career_apps=150,
        career_goals=35,
        issues=[],
    )


# ── no_national_spell ───────────────────────────────────────────────────────


def test_no_national_spell():
    ath = {
        "id": "Q10",
        "name": "Club Only",
        "teams": [
            {
                "team_id": "Q2",
                "team_name": "Club X",
                "kind": "club",
                "start": "2020",
                "end": "2023",
                "stats": {"appearances": 200, "goals": 80},
            },
        ],
    }
    r = _row("test_pack.json", ath)
    _assert_row(
        r,
        id="Q10",
        n_club=1,
        n_national=0,
        club_apps=200,
        club_goals=80,
        national_apps=0,
        national_goals=0,
        career_apps=200,
        career_goals=80,
        issues=["no_national_spell"],
    )


# ── national_no_stats ───────────────────────────────────────────────────────


def test_national_no_stats():
    ath = {
        "id": "Q11",
        "name": "No National Stats",
        "teams": [
            {
                "team_id": "Q2",
                "team_name": "Club Y",
                "kind": "club",
                "start": "2020",
                "end": "2023",
                "stats": {"appearances": 150, "goals": 50},
            },
            {
                "team_id": "Q3",
                "team_name": "National Team",
                "kind": "national",
                "start": "2021",
                "end": "2024",
                "stats": {},
            },
        ],
    }
    r = _row("test_pack.json", ath)
    _assert_row(
        r,
        id="Q11",
        n_club=1,
        n_national=1,
        n_national_no_stats=1,
        club_apps=150,
        club_goals=50,
        national_apps=0,
        national_goals=0,
        career_apps=150,
        career_goals=50,
        issues=["national_no_stats"],
    )


# ── club_no_stats ───────────────────────────────────────────────────────────


def test_club_no_stats():
    ath = {
        "id": "Q12",
        "name": "Club No Stats",
        "teams": [
            {
                "team_id": "Q2",
                "team_name": "Club Z",
                "kind": "club",
                "start": "2020",
                "end": "2023",
                "stats": {},
            },
            {
                "team_id": "Q3",
                "team_name": "National Team",
                "kind": "national",
                "start": "2021",
                "end": "2024",
                "stats": {"appearances": 30, "goals": 2},
            },
        ],
    }
    r = _row("test_pack.json", ath)
    _assert_row(
        r,
        id="Q12",
        n_club=1,
        n_club_no_stats=1,
        n_national=1,
        club_apps=0,
        club_goals=0,
        national_apps=30,
        national_goals=2,
        career_apps=30,
        career_goals=2,
        issues=["club_no_stats"],
    )


# ── extra_empty_national ────────────────────────────────────────────────────


def test_extra_empty_national():
    ath = {
        "id": "Q13",
        "name": "Two National Spells",
        "teams": [
            {
                "team_id": "Q2",
                "team_name": "Club A",
                "kind": "club",
                "start": "2020",
                "end": "2023",
                "stats": {"appearances": 100, "goals": 20},
            },
            {
                "team_id": "Q3",
                "team_name": "National Senior",
                "kind": "national",
                "start": "2021",
                "end": "2024",
                "stats": {"appearances": 40, "goals": 3},
            },
            {
                "team_id": "Q4",
                "team_name": "National B Team",
                "kind": "national",
                "start": "2019",
                "end": "2020",
                "stats": {},
            },
        ],
    }
    r = _row("test_pack.json", ath)
    _assert_row(
        r,
        id="Q13",
        n_national=2,
        n_national_no_stats=1,
        club_apps=100,
        club_goals=20,
        national_apps=40,
        national_goals=3,
        career_apps=140,
        career_goals=23,
        issues=["extra_empty_national"],
    )


# ── Youth spells excluded from sums ─────────────────────────────────────────


def test_youth_excluded():
    ath = {
        "id": "Q14",
        "name": "Youth Player",
        "teams": [
            {
                "team_id": "Q5",
                "team_name": "Youth Academy",
                "kind": "youth",
                "start": "2015",
                "end": "2019",
                "stats": {"appearances": 200, "goals": 150},
            },
            {
                "team_id": "Q2",
                "team_name": "Club B",
                "kind": "club",
                "start": "2020",
                "end": "2023",
                "stats": {"appearances": 50, "goals": 10},
            },
        ],
    }
    r = _row("test_pack.json", ath)
    _assert_row(
        r,
        id="Q14",
        n_club=1,
        n_national=0,
        club_apps=50,
        club_goals=10,
        national_apps=0,
        national_goals=0,
        career_apps=50,
        career_goals=10,
        issues=["no_national_spell"],
    )


# ── Multiple club spells, mixed stats ───────────────────────────────────────


def test_multiple_club_spells():
    ath = {
        "id": "Q15",
        "name": "Multi Club",
        "teams": [
            {
                "team_id": "Q2",
                "team_name": "Club 1",
                "kind": "club",
                "start": "2020",
                "end": "2022",
                "stats": {"appearances": 80, "goals": 25},
            },
            {
                "team_id": "Q3",
                "team_name": "Club 2",
                "kind": "club",
                "start": "2022",
                "end": "2025",
                "stats": {"appearances": 60, "goals": 15},
            },
            {
                "team_id": "Q4",
                "team_name": "National",
                "kind": "national",
                "start": "2021",
                "end": "2025",
                "stats": {"appearances": 35, "goals": 4},
            },
        ],
    }
    r = _row("test_pack.json", ath)
    _assert_row(
        r,
        id="Q15",
        n_club=2,
        n_national=1,
        club_apps=140,
        club_goals=40,
        national_apps=35,
        national_goals=4,
        career_apps=175,
        career_goals=44,
        issues=[],
    )


# ── Empty national spell with stats on one triggers both issues ─────────────


def test_national_no_stats_and_extra_empty():
    """Two national spells, one empty → national_no_stats + extra_empty_national."""
    ath = {
        "id": "Q16",
        "name": "Mixed National",
        "teams": [
            {
                "team_id": "Q2",
                "team_name": "Club C",
                "kind": "club",
                "start": "2020",
                "end": "2023",
                "stats": {"appearances": 100, "goals": 40},
            },
            {
                "team_id": "Q3",
                "team_name": "National A",
                "kind": "national",
                "start": "2021",
                "end": "2024",
                "stats": {"appearances": 20, "goals": 1},
            },
            {
                "team_id": "Q4",
                "team_name": "National B",
                "kind": "national",
                "start": "2018",
                "end": "2020",
                "stats": {},
            },
        ],
    }
    r = _row("test_pack.json", ath)
    _assert_row(
        r,
        id="Q16",
        n_national=2,
        n_national_no_stats=1,
        club_apps=100,
        club_goals=40,
        national_apps=20,
        national_goals=1,
        career_apps=120,
        career_goals=41,
        issues=["extra_empty_national"],
    )


# ── Missing stats key entirely ──────────────────────────────────────────────


def test_missing_stats_key():
    """Spell without a stats key at all should count as no stats."""
    ath = {
        "id": "Q17",
        "name": "No Stats Key",
        "teams": [
            {
                "team_id": "Q2",
                "team_name": "Club D",
                "kind": "club",
                "start": "2020",
                "end": "2023",
            },
        ],
    }
    r = _row("test_pack.json", ath)
    _assert_row(
        r,
        id="Q17",
        n_club=1,
        n_club_no_stats=1,
        club_apps=0,
        club_goals=0,
        issues=["club_no_stats", "no_national_spell"],
    )


# ── squad_team from athlete ─────────────────────────────────────────────────


def test_squad_team():
    ath = {
        "id": "Q18",
        "name": "Squad Player",
        "team": "Czech Republic",
        "teams": [],
    }
    r = _row("test_pack.json", ath)
    _assert_row(r, squad_team="Czech Republic", n_club=0, n_national=0, issues=["no_national_spell"])


# ── Empty pack ──────────────────────────────────────────────────────────────


def test_empty_pack():
    pack = _pack([])
    for ath in pack["athletes"]:
        _row("empty.json", ath)  # should not raise

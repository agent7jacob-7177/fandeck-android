"""Tests for tools/content/validate.py.

Each rule is tested with a good fixture (passes) and a bad fixture (fails).
Tests use only stdlib + pytest; no network.
"""
import json
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import validate as v  # noqa: E402

ROOT = Path(__file__).resolve().parents[3]


# ── Helper to write / read temp fixtures ──────────────────────────────────


def _write_athlete_fixture(sport: str, data: dict) -> Path:
    """Write a temporary athlete JSON and return its path."""
    d = ROOT / "content" / "athletes" / sport
    d.mkdir(parents=True, exist_ok=True)
    path = d / f"test_{id(data)}.json"
    path.write_text(json.dumps(data, indent=2), encoding="utf-8")
    return path


def _remove_athlete_fixture(path: Path) -> None:
    """Remove a temporary athlete file."""
    if path.exists():
        path.unlink()


def _write_pack_fixture(sport: str, data: dict) -> Path:
    """Write a temporary pack.json and return its path."""
    d = ROOT / "content" / "v1" / sport
    d.mkdir(parents=True, exist_ok=True)
    path = d / "pack.json"
    path.write_text(json.dumps(data, indent=2), encoding="utf-8")
    return path


def _remove_pack_fixture(sport: str) -> None:
    """Remove a temporary pack file."""
    path = ROOT / "content" / "v1" / sport / "pack.json"
    if path.exists():
        path.unlink()


# ── Required fields (section 5) ──────────────────────────────────────────


def test_athlete_required_fields_good():
    """All required fields present."""
    ath = {
        "id": "Q1",
        "name": "Test Athlete",
        "sport": "soccer",
        "reviewed": False,
        "countries": ["Argentina"],
        "positions": ["forward"],
        "teams": [],
        "awards": [],
        "sources": ["https://example.com"],
        "links": {},
    }
    problems = v._validate_athlete(ath, "test.json")
    assert problems == []


def test_athlete_required_fields_bad():
    """Missing required fields."""
    ath = {"id": "Q1", "name": "Test"}
    problems = v._validate_athlete(ath, "test.json")
    assert any("missing required field" in p for p in problems)
    assert any("'countries'" in p for p in problems)
    assert any("'positions'" in p for p in problems)
    assert any("'teams'" in p for p in problems)


def test_athlete_id_must_be_qid():
    ath = {
        "id": "not_a_qid",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "sources": [],
        "links": {},
    }
    problems = v._validate_athlete(ath, "test.json")
    assert any("QID" in p for p in problems)


def test_reviewed_must_be_boolean():
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": "true",
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "sources": [],
        "links": {},
    }
    problems = v._validate_athlete(ath, "test.json")
    assert any("'reviewed' must be a boolean" in p for p in problems)


# ── Partial dates ────────────────────────────────────────────────────────


def test_partial_date_good():
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "birth_date": "2004-07-01",
        "death_date": "2004",
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "sources": [],
        "links": {},
    }
    problems = v._validate_athlete(ath, "test.json")
    assert problems == []


def test_partial_date_bad():
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "birth_date": "2004-07-01T00:00:00Z",
        "death_date": "July 2004",
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "sources": [],
        "links": {},
    }
    problems = v._validate_athlete(ath, "test.json")
    assert any("'birth_date' must be a partial date" in p for p in problems)
    assert any("'death_date' must be a partial date" in p for p in problems)


# ── Team kind ────────────────────────────────────────────────────────────


def test_team_kind_good():
    team = {
        "team_id": "Q7156",
        "team_name": "FC Barcelona",
        "kind": "club",
        "start": "2004",
        "loan": False,
    }
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [team],
        "awards": [],
        "sources": [],
        "links": {},
    }
    problems = v._validate_athlete(ath, "test.json")
    assert problems == []


def test_team_kind_bad():
    team = {
        "team_id": "Q1",
        "team_name": "Test",
        "kind": "invalid_kind",
        "start": "2004",
        "loan": False,
    }
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [team],
        "awards": [],
        "sources": [],
        "links": {},
    }
    problems = v._validate_athlete(ath, "test.json")
    assert any("kind must be one of" in p for p in problems)


# ── Photo rule ───────────────────────────────────────────────────────────


def test_photo_good():
    photo = {
        "url": "https://upload.wikimedia.org/thumb.jpg",
        "page_url": "https://commons.wikimedia.org/wiki/File:Test.jpg",
        "credit": "Jane Doe",
        "licence": "CC BY-SA 4.0",
    }
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "sources": [],
        "links": {},
        "photo": photo,
    }
    problems = v._validate_athlete(ath, "test.json")
    assert problems == []


def _athlete_with_photo(**extra):
    photo = {
        "url": "https://upload.wikimedia.org/thumb.jpg",
        "page_url": "https://commons.wikimedia.org/wiki/File:Test.jpg",
        "credit": "Jane Doe",
        "licence": "CC BY-SA 4.0",
        **extra,
    }
    return {
        "id": "Q1", "name": "Test", "sport": "cricket", "reviewed": False, "countries": [], "positions": [],
        "teams": [], "awards": [], "sources": [], "links": {}, "photo": photo,
    }


def test_photo_focus_valid():
    assert v._validate_athlete(_athlete_with_photo(focus={"x": 0, "y": 1}), "t.json") == []
    assert v._validate_athlete(_athlete_with_photo(focus={"x": 0.4, "y": 0.25}), "t.json") == []


@pytest.mark.parametrize(
    "focus",
    [{"x": 1.2, "y": 0.5}, {"x": 0.5, "y": -0.1}, {"x": 0.5}, {"x": "a", "y": 0.5}, {"x": True, "y": 0.5}, [0.5, 0.5], None,
     {"x": 0.5, "y": 0.5, "z": 1}],
)
def test_photo_focus_invalid(focus):
    problems = v._validate_athlete(_athlete_with_photo(focus=focus), "t.json")
    assert any("photo.focus" in p for p in problems)


def test_photo_missing_credit():
    photo = {
        "url": "https://upload.wikimedia.org/thumb.jpg",
        "page_url": "https://commons.wikimedia.org/wiki/File:Test.jpg",
        "licence": "CC BY-SA 4.0",
    }
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "sources": [],
        "links": {},
        "photo": photo,
    }
    problems = v._validate_athlete(ath, "test.json")
    assert any("'photo.credit' must be a string" in p for p in problems)


def test_photo_bad_licence():
    photo = {
        "url": "https://upload.wikimedia.org/thumb.jpg",
        "page_url": "https://commons.wikimedia.org/wiki/File:Test.jpg",
        "credit": "Jane Doe",
        "licence": "Non-free PD",
    }
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "sources": [],
        "links": {},
        "photo": photo,
    }
    problems = v._validate_athlete(ath, "test.json")
    assert any("not allowed" in p for p in problems)


def test_photo_missing_page_url():
    photo = {
        "url": "https://upload.wikimedia.org/thumb.jpg",
        "credit": "Jane Doe",
        "licence": "CC BY 3.0",
    }
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "sources": [],
        "links": {},
        "photo": photo,
    }
    problems = v._validate_athlete(ath, "test.json")
    assert any("'photo.page_url' must be a string" in p for p in problems)


# ── Facts >= 3 in a pack ────────────────────────────────────────────────


def test_pack_facts_good():
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": True,
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "facts": [
            {"text": "Fact 1", "source_url": "https://example.com"},
            {"text": "Fact 2", "source_url": "https://example.com"},
            {"text": "Fact 3", "source_url": "https://example.com"},
        ],
        "sources": ["https://example.com"],
        "links": {},
    }
    problems = v._validate_athlete(ath, "test.json")
    assert problems == []


def test_pack_facts_too_few():
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": True,
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "facts": [
            {"text": "Fact 1", "source_url": "https://example.com"},
        ],
        "sources": ["https://example.com"],
        "links": {},
    }
    problems = v._validate_athlete(ath, "test.json")
    assert problems == []  # facts count is only enforced in pack context


def test_pack_facts_count_bad():
    pack = {
        "schema_version": 1,
        "pack_version": 1,
        "sport": "soccer",
        "generated_at": "2026-12-01T00:00:00Z",
        "licence": "CC BY-SA 4.0",
        "athletes": [
            {
                "id": "Q1",
                "name": "Test",
                "sport": "soccer",
                "reviewed": True,
                "countries": [],
                "positions": [],
                "teams": [],
                "awards": [],
                "facts": [{"text": "Only one fact", "source_url": "https://example.com"}],
                "sources": ["https://example.com"],
                "links": {},
                "review": {"status": "approved", "checked_by": "x", "approved_by": "y", "flags": []},
            }
        ],
    }
    problems = v._validate_pack(pack, "test.json")
    assert any("facts must have at least 3" in p for p in problems)


# ── Every source_url listed in sources ───────────────────────────────────


def test_sources_coverage_good():
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "facts": [{"text": "Fact", "source_url": "https://example.com"}],
        "sources": ["https://example.com"],
        "links": {},
    }
    problems = v._validate_athlete(ath, "test.json")
    assert problems == []


def test_sources_coverage_bad():
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "facts": [{"text": "Fact", "source_url": "https://missing.com"}],
        "sources": ["https://example.com"],
        "links": {},
    }
    problems = v._validate_athlete(ath, "test.json")
    assert any("not in sources" in p for p in problems)


# ── Handles without @ or URL ────────────────────────────────────────────


def test_handle_good():
    links = {"x": "leomessi", "instagram": "leomessi", "facebook": "LeoMessi", "bluesky": "leo.bsky.social"}
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "sources": [],
        "links": links,
    }
    problems = v._validate_athlete(ath, "test.json")
    assert problems == []


def test_handle_with_at_bad():
    links = {"x": "@leomessi", "instagram": "leomessi"}
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "sources": [],
        "links": links,
    }
    problems = v._validate_athlete(ath, "test.json")
    assert any("must not contain '@'" in p for p in problems)


def test_handle_with_url_bad():
    links = {"x": "https://x.com/leomessi", "instagram": "leomessi"}
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "sources": [],
        "links": links,
    }
    problems = v._validate_athlete(ath, "test.json")
    assert any("must not contain" in p for p in problems)


# ── Pack athletes reviewed + approved ────────────────────────────────────


def test_pack_reviewed_approved_good():
    pack = {
        "schema_version": 1,
        "pack_version": 1,
        "sport": "soccer",
        "generated_at": "2026-12-01T00:00:00Z",
        "licence": "CC BY-SA 4.0",
        "athletes": [
            {
                "id": "Q1",
                "name": "Test",
                "sport": "soccer",
                "reviewed": True,
                "countries": [],
                "positions": [],
                "teams": [],
                "awards": [],
                "facts": [
                    {"text": "Fact 1", "source_url": "https://example.com"},
                    {"text": "Fact 2", "source_url": "https://example.com"},
                    {"text": "Fact 3", "source_url": "https://example.com"},
                ],
                "sources": ["https://example.com"],
                "links": {},
                "review": {"status": "approved", "checked_by": "x", "approved_by": "y", "flags": []},
            }
        ],
    }
    problems = v._validate_pack(pack, "test.json")
    assert problems == []


def test_pack_reviewed_false_bad():
    pack = {
        "schema_version": 1,
        "pack_version": 1,
        "sport": "soccer",
        "generated_at": "2026-12-01T00:00:00Z",
        "licence": "CC BY-SA 4.0",
        "athletes": [
            {
                "id": "Q1",
                "name": "Test",
                "sport": "soccer",
                "reviewed": False,
                "countries": [],
                "positions": [],
                "teams": [],
                "awards": [],
                "facts": [
                    {"text": "Fact 1", "source_url": "https://example.com"},
                    {"text": "Fact 2", "source_url": "https://example.com"},
                    {"text": "Fact 3", "source_url": "https://example.com"},
                ],
                "sources": ["https://example.com"],
                "links": {},
                "review": {"status": "approved", "checked_by": "x", "approved_by": "y", "flags": []},
            }
        ],
    }
    problems = v._validate_pack(pack, "test.json")
    assert any("reviewed must be true" in p for p in problems)


def test_pack_review_status_not_approved_bad():
    pack = {
        "schema_version": 1,
        "pack_version": 1,
        "sport": "soccer",
        "generated_at": "2026-12-01T00:00:00Z",
        "licence": "CC BY-SA 4.0",
        "athletes": [
            {
                "id": "Q1",
                "name": "Test",
                "sport": "soccer",
                "reviewed": True,
                "countries": [],
                "positions": [],
                "teams": [],
                "awards": [],
                "facts": [
                    {"text": "Fact 1", "source_url": "https://example.com"},
                    {"text": "Fact 2", "source_url": "https://example.com"},
                    {"text": "Fact 3", "source_url": "https://example.com"},
                ],
                "sources": ["https://example.com"],
                "links": {},
                "review": {"status": "draft", "checked_by": "x", "approved_by": "y", "flags": []},
            }
        ],
    }
    problems = v._validate_pack(pack, "test.json")
    assert any("review.status must be 'approved'" in p for p in problems)


# ── pack_version integer ─────────────────────────────────────────────────


def test_pack_version_integer_good():
    pack = {
        "schema_version": 1,
        "pack_version": 1,
        "sport": "soccer",
        "generated_at": "2026-12-01T00:00:00Z",
        "licence": "CC BY-SA 4.0",
        "athletes": [],
    }
    problems = v._validate_pack(pack, "test.json")
    assert problems == []


def test_pack_version_not_integer_bad():
    pack = {
        "schema_version": 1,
        "pack_version": "1",
        "sport": "soccer",
        "generated_at": "2026-12-01T00:00:00Z",
        "licence": "CC BY-SA 4.0",
        "athletes": [],
    }
    problems = v._validate_pack(pack, "test.json")
    assert any("'pack_version' must be an integer" in p for p in problems)


# ── Event kind validation ────────────────────────────────────────────────


def test_event_kind_good():
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "sources": [],
        "links": {},
        "events": [
            {"date": "2022-12-18", "kind": "milestone", "text": "Scored 100 goals", "source_url": "https://example.com"},
            {"date": "2023-01-01", "kind": "debut", "text": "First cap", "source_url": "https://example.com"},
        ],
    }
    problems = v._validate_athlete(ath, "test.json")
    assert problems == []


def test_event_kind_bad():
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "sources": [],
        "links": {},
        "events": [
            {"date": "2022-12-18", "kind": "invalid_kind", "text": "Test", "source_url": "https://example.com"},
        ],
    }
    problems = v._validate_athlete(ath, "test.json")
    assert any("kind must be one of" in p for p in problems)


# ── Height cm ────────────────────────────────────────────────────────────


def test_height_cm_integer_good():
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "sources": [],
        "links": {},
        "height_cm": 175,
    }
    problems = v._validate_athlete(ath, "test.json")
    assert problems == []


def test_height_cm_bad():
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "sources": [],
        "links": {},
        "height_cm": "175cm",
    }
    problems = v._validate_athlete(ath, "test.json")
    assert any("'height_cm' must be an integer" in p for p in problems)


# ── Intro validation ────────────────────────────────────────────────────


def test_intro_good():
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "sources": [],
        "links": {},
        "intro": {
            "text": "A great player.",
            "source_url": "https://en.wikipedia.org/wiki/Test",
            "licence": "CC BY-SA 4.0",
        },
    }
    problems = v._validate_athlete(ath, "test.json")
    assert problems == []


def test_intro_bad():
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "sources": [],
        "links": {},
        "intro": {"text": "A great player."},
    }
    problems = v._validate_athlete(ath, "test.json")
    assert any("'intro.source_url'" in p for p in problems)
    assert any("'intro.licence'" in p for p in problems)


# ── Events source_url coverage ───────────────────────────────────────────


def test_event_sources_coverage_good():
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "sources": ["https://example.com"],
        "links": {},
        "events": [
            {"date": "2022-12-18", "kind": "milestone", "text": "Test", "source_url": "https://example.com"},
        ],
    }
    problems = v._validate_athlete(ath, "test.json")
    assert problems == []


def test_event_sources_coverage_bad():
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "sources": ["https://example.com"],
        "links": {},
        "events": [
            {"date": "2022-12-18", "kind": "milestone", "text": "Test", "source_url": "https://missing.com"},
        ],
    }
    problems = v._validate_athlete(ath, "test.json")
    assert any("not in sources" in p for p in problems)


# ── Full integration: validate_all on real fixtures ──────────────────────


def test_validate_all_on_real_pack():
    """The recorded fixture pack should pass validation.

    Without the pack data rules: the app's tests rely on its raw Wikidata values (Megan Rapinoe's
    "wing half", Commons URLs with their query string). `test_published_pack_passes_data_rules` covers them.
    """
    pack_path = ROOT / "shared" / "src" / "androidHostTest" / "resources" / "fixtures" / "soccer" / "pack.json"
    if not pack_path.exists():
        pytest.skip("fixture pack.json not found")
    pack = json.loads(pack_path.read_text(encoding="utf-8"))
    problems = v._validate_pack(pack, "fixtures/soccer/pack.json", data_rules=False)
    assert problems == [], f"Unexpected problems: {problems}"


def test_validate_all_on_recorded_athletes():
    """Each expected athlete should pass validation."""
    expected_dir = ROOT / "shared" / "src" / "androidHostTest" / "resources" / "fixtures" / "expected"
    if not expected_dir.exists():
        pytest.skip("fixtures/expected/ not found")
    for json_file in sorted(expected_dir.glob("athlete_*.json")):
        ath = json.loads(json_file.read_text(encoding="utf-8"))
        problems = v._validate_athlete(ath, json_file.name)
        assert problems == [], f"{json_file.name}: {problems}"


def test_validate_all_empty_dir():
    """No athletes or packs → no problems."""
    # Ensure no temp files interfere
    problems = v.validate_all()
    assert problems == []


def test_validate_all_cleans_up():
    """validate_all should not leave temp files behind (it reads, doesn't write)."""
    # Write a temp file, run validate_all, verify it's still there (validate reads, doesn't delete)
    path = _write_athlete_fixture("test_cleanup", {
        "id": "Q999",
        "name": "Cleanup Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "sources": [],
        "links": {},
    })
    v.validate_all()
    assert path.exists()
    _remove_athlete_fixture(path)


def test_validate_all_bad_athlete_reported():
    """A bad athlete in content/athletes/ should be reported."""
    path = _write_athlete_fixture("test_bad", {
        "id": "bad_id",
        "name": "Bad",
        "sport": "soccer",
        "reviewed": "not_bool",
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [],
        "sources": ["https://example.com"],
        "links": {},
    })
    problems = v.validate_all()
    _remove_athlete_fixture(path)
    assert any("QID" in p for p in problems)


def test_validate_all_bad_pack_reported():
    """A bad pack in content/v1/ should be reported."""
    path = _write_pack_fixture("test_bad_pack", {
        "schema_version": 1,
        "pack_version": "not_int",
        "sport": "soccer",
        "generated_at": "2026-12-01T00:00:00Z",
        "licence": "CC BY-SA 4.0",
        "athletes": [],
    })
    problems = v.validate_all()
    _remove_pack_fixture("test_bad_pack")
    assert any("pack_version" in p for p in problems)


def test_team_start_end_partial_dates():
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [
            {"team_id": "Q1", "team_name": "Test", "kind": "club", "start": "bad_date", "loan": False},
            {"team_id": "Q2", "team_name": "Test2", "kind": "club", "start": "2004", "end": "bad_date", "loan": False},
        ],
        "awards": [],
        "sources": [],
        "links": {},
    }
    problems = v._validate_athlete(ath, "test.json")
    assert any("teams[0].start must be a partial date" in p for p in problems)
    assert any("teams[1].end must be a partial date" in p for p in problems)


def test_award_year_partial_date():
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": False,
        "countries": [],
        "positions": [],
        "teams": [],
        "awards": [{"name": "Award", "year": "not_a_date"}],
        "sources": [],
        "links": {},
    }
    problems = v._validate_athlete(ath, "test.json")
    assert any("awards[0].year must be a partial date" in p for p in problems)


def test_root_is_repo_root():
    """Verify ROOT points to the repo root (parent of tools/content)."""
    assert v.ROOT == Path(__file__).resolve().parents[3]


# ── Pack data rules (task 425) ──────────────────────────────────────────────


def _pack_with(**fields):
    athlete = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": True,
        "countries": [],
        "positions": ["forward"],
        "teams": [],
        "awards": [],
        "facts": [{"text": f"Fact {i}", "source_url": "https://example.com"} for i in range(3)],
        "sources": ["https://example.com"],
        "links": {},
        "review": {"status": "approved", "checked_by": "x", "approved_by": "y", "flags": []},
    }
    athlete.update(fields)
    return {
        "schema_version": 1,
        "pack_version": 2,
        "sport": "soccer",
        "generated_at": "2026-12-04T00:00:00Z",
        "licence": "CC BY-SA 4.0",
        "athletes": [athlete],
    }


PHOTO = {
    "url": "https://thumb.wikimedia.org/wikipedia/commons/thumb/1/1c/P.jpg/960px-P.jpg",
    "page_url": "https://commons.wikimedia.org/wiki/File:P.jpg",
    "credit": "Bryan Berlin",
    "licence": "CC BY-SA 4.0",
}


def test_pack_data_rules_good():
    pack = _pack_with(
        positions=["attacking midfielder", "midfielder"],
        photo=PHOTO,
        teams=[
            {"team_id": "Q2", "team_name": "Kolbotn Fotball", "kind": "club", "loan": False, "start": "2010", "end": "2011"},
            {"team_id": "Q3", "team_name": "Kolbotn IL", "kind": "club", "loan": False, "start": "2013", "end": "2014"},
        ],
    )
    assert v._validate_pack(pack, "p.json") == []


def test_pack_archaic_first_position_bad():
    problems = v._validate_pack(_pack_with(positions=["wing half", "forward"]), "p.json")
    assert any("'wing half' is archaic" in p for p in problems)
    problems = v._validate_pack(_pack_with(positions=["centerhalf"]), "p.json")
    assert any("'centerhalf' is archaic" in p for p in problems)


def test_pack_number_position_bad():
    problems = v._validate_pack(_pack_with(positions=["10"]), "p.json")
    assert any("'10' is a number" in p for p in problems)
    problems = v._validate_pack(_pack_with(sport="cricket", positions=["10"]), "p.json")
    assert any("'10' is a number" in p for p in problems)


def test_pack_position_outside_vocabulary_or_out_of_order_bad():
    problems = v._validate_pack(_pack_with(positions=["inside left"]), "p.json")
    assert any("not in the soccer position vocabulary" in p for p in problems)
    problems = v._validate_pack(_pack_with(positions=["defender", "sweeper"]), "p.json")
    assert any("'sweeper' must come before its group 'defender'" in p for p in problems)
    problems = v._validate_pack(_pack_with(positions=["forward", "forward"]), "p.json")
    assert any("repeat" in p for p in problems)


def test_pack_sport_without_vocabulary_keeps_its_labels():
    assert v._validate_pack(_pack_with(sport="cricket", positions=["batter", "wicket-keeper"]), "p.json") == []


def test_pack_credit_repeating_itself_bad():
    for credit in ("Unknown authorUnknown author", "Bryan Berlin Bryan Berlin"):
        problems = v._validate_pack(_pack_with(photo={**PHOTO, "credit": credit}), "p.json")
        assert any("repeats itself" in p for p in problems), credit
    problems = v._validate_pack(_pack_with(photo={**PHOTO, "credit": "<a href='x'>Ailura</a>"}), "p.json")
    assert any("contains HTML" in p for p in problems)


def test_pack_photo_url_must_be_960_step_or_original():
    for url in (
        "https://thumb.wikimedia.org/wikipedia/commons/thumb/1/1c/P.jpg/640px-P.jpg",
        "https://upload.wikimedia.org/wikipedia/commons/1/1c/P.jpg?utm_source=commons.wikimedia.org",
        "https://example.com/P.jpg",
    ):
        problems = v._validate_pack(_pack_with(photo={**PHOTO, "url": url}), "p.json")
        assert any("photo.url" in p for p in problems), url
    original = {**PHOTO, "url": "https://upload.wikimedia.org/wikipedia/commons/1/1c/P.jpg"}
    assert v._validate_pack(_pack_with(photo=original), "p.json") == []


def test_pack_same_club_spells_that_touch_bad():
    teams = [
        {"team_id": "Q2", "team_name": "Kolbotn Fotball", "kind": "club", "loan": False, "start": "2010", "end": "2011"},
        {"team_id": "Q3", "team_name": "Kolbotn IL", "kind": "club", "loan": False, "start": "2011", "end": "2011"},
    ]
    problems = v._validate_pack(_pack_with(teams=teams), "p.json")
    assert any("are one club" in p and "kolbotn" in p for p in problems)
    undated = [teams[0], {"team_id": "Q3", "team_name": "Kolbotn IL", "kind": "club", "loan": False}]
    assert any("are one club" in p for p in v._validate_pack(_pack_with(teams=undated), "p.json"))


def test_pack_data_rules_apply_to_packs_only():
    athlete = _pack_with(positions=["wing half"])["athletes"][0]
    assert v._validate_athlete(athlete, "draft.json") == []


def test_published_pack_passes_data_rules():
    pack = json.loads((ROOT / "content" / "v1" / "soccer" / "pack.json").read_text(encoding="utf-8"))
    assert pack["pack_version"] >= 2
    assert v._validate_pack(pack, "content/v1/soccer/pack.json") == []
    for athlete in pack["athletes"]:
        first = athlete["positions"][0] if athlete["positions"] else None
        assert first not in ("wing half", "centerhalf", "10"), athlete["name"]


def test_bundled_pack_is_byte_identical_to_published():
    assets = ROOT / "app" / "src" / "main" / "assets" / "content"
    v1 = ROOT / "content" / "v1"
    assert (assets / "index.json").read_bytes() == (v1 / "index.json").read_bytes()
    assert (assets / "soccer" / "pack.json").read_bytes() == (v1 / "soccer" / "pack.json").read_bytes()


# ── all_competitions (task 1253) ────────────────────────────────────────────


def _athlete_with_all_comp(**ac_overrides):
    ac_data = {
        "goals": 989,
        "appearances": 1351,
        "as_of": "2026-12-12",
        "source_url": "https://en.wikipedia.org/wiki/Cristiano_Ronaldo#Career_statistics",
        "revid": 1391448785,
    }
    ac_data.update(ac_overrides)
    return {
        "id": "Q11571",
        "name": "Cristiano Ronaldo",
        "sport": "soccer",
        "reviewed": False,
        "countries": ["Portugal"],
        "positions": ["forward"],
        "teams": [
            {"team_id": "Q18656", "team_name": "Man Utd", "kind": "club", "loan": False, "stats": {"goals": 613}},
            {"team_id": "Q267245", "team_name": "Portugal", "kind": "national", "loan": False, "stats": {"goals": 146}},
            {"team_id": "Q3590754", "team_name": "Portugal U17", "kind": "youth", "loan": False, "stats": {"goals": 500}},
        ],
        "awards": [],
        "sources": ["https://en.wikipedia.org/wiki/Cristiano_Ronaldo"],
        "links": {},
        "all_competitions": ac_data,
    }


def test_all_competitions_optional_and_valid():
    ath = _athlete_with_all_comp()
    assert v._validate_athlete(ath, "a.json") == []
    del ath["all_competitions"]["appearances"]
    assert v._validate_athlete(ath, "a.json") == []
    del ath["all_competitions"]
    assert v._validate_athlete(ath, "a.json") == []


@pytest.mark.parametrize("bad_ac, snippet", [
    ({"league_goals": 5}, "or none"),
    ({"league_goals": 9999, "league_appearances": 1, "country_goals": 1, "country_appearances": 1}, "more than the total"),
    ({"goals": -5}, "all_competitions.goals"),
    ({"goals": True}, "all_competitions.goals"),
    ({"goals": "989"}, "all_competitions.goals"),
    ({"appearances": 0}, "all_competitions.appearances"),
    ({"appearances": -1}, "all_competitions.appearances"),
    ({"appearances": False}, "all_competitions.appearances"),
    ({"as_of": "2026-12"}, "all_competitions.as_of"),
    ({"as_of": "2026-02-30"}, "valid calendar date"),
    ({"as_of": "2099-01-01"}, "in the future"),
    ({"source_url": "https://fr.wikipedia.org/wiki/Cristiano_Ronaldo#Career_statistics"}, "en.wikipedia.org"),
    ({"source_url": "https://en.wikipedia.org/wiki/Lionel_Messi#Career_statistics"}, "not in sources"),
    ({"revid": "1391448785"}, "all_competitions.revid"),
    ({"revid": True}, "all_competitions.revid"),
    ({"goals": 758}, "less than card goals"),
])
def test_all_competitions_rejects_invalid_fields(bad_ac, snippet):
    ath = _athlete_with_all_comp(**bad_ac)
    problems = v._validate_athlete(ath, "a.json")
    assert any(snippet in p for p in problems), f"expected {snippet!r} in {problems}"


def test_all_competitions_must_be_object():
    ath = _athlete_with_all_comp()
    ath["all_competitions"] = "invalid"
    problems = v._validate_athlete(ath, "a.json")
    assert any("'all_competitions' must be an object" in p for p in problems)


@pytest.mark.parametrize("field, bad_value", [
    ("drafted_by", "qwen3.6-35b-a3b on worker01"),
    ("drafted_by", "qwen3.6-35b-a3b (worker01)"),
    ("checked_by", "claude-sonnet (worker2)"),
    ("approved_by", "alice"),
    ("approved_by", "   "),
])
def test_review_actor_rejects_host_and_personal_names(field, bad_value):
    ath = _athlete_with_all_comp()
    ath["review"] = {"status": "approved", field: bad_value, "flags": []}
    problems = v._validate_athlete(ath, "a.json")
    assert problems, f"expected {field}={bad_value!r} to be rejected"


@pytest.mark.parametrize("review", [
    {"status": "approved", "drafted_by": "qwen3.6-35b-a3b", "checked_by": "claude-sonnet", "approved_by": "owner", "flags": []},
    {"status": "approved", "checked_by": "machine check (check_extra.py) after quote match", "approved_by": "Opus spot check, task 536", "flags": []},
    {"status": "approved", "checked_by": "fixture", "approved_by": "fixture", "flags": []},
])
def test_review_actor_allows_neutral_names(review):
    ath = _athlete_with_all_comp()
    ath["review"] = review
    assert v._validate_athlete(ath, "a.json") == []


# ── stats_revid validation ─────────────────────────────────────────────────


def test_stats_revid_accepted_as_integer():
    """validate.py accepts stats_revid as an integer on an athlete."""
    ath = _athlete_with_all_comp()
    ath["stats_revid"] = 12345
    assert v._validate_athlete(ath, "a.json") == []


def test_stats_revid_rejected_as_string():
    """validate.py rejects stats_revid as a string."""
    ath = _athlete_with_all_comp()
    ath["stats_revid"] = "12345"
    problems = v._validate_athlete(ath, "a.json")
    assert any("stats_revid" in p for p in problems)


def test_stats_revid_rejected_as_boolean():
    """validate.py rejects stats_revid as a boolean."""
    ath = _athlete_with_all_comp()
    ath["stats_revid"] = True
    problems = v._validate_athlete(ath, "a.json")
    assert any("stats_revid" in p for p in problems)


def test_stats_revid_optional():
    """validate.py does not require stats_revid."""
    ath = _athlete_with_all_comp()
    assert v._validate_athlete(ath, "a.json") == []

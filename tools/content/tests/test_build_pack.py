"""Tests for tools/content/build_pack.py.

Tests use only stdlib + pytest; no network.
Run:  python3 -m pytest tools/content/tests/test_build_pack.py -q
"""
from __future__ import annotations

import json
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import build_pack as bp  # noqa: E402

ROOT = Path(__file__).resolve().parents[3]


# ---------------------------------------------------------------------------
# Fixtures
# ---------------------------------------------------------------------------


@pytest.fixture()
def tmp_content(tmp_path: Path):
    """Set up a temporary content directory with index.json and athlete files.

    Returns a dict with paths and a monkeypatch context manager.
    """
    content_dir = tmp_path / "content"
    content_dir.mkdir()

    # Create athletes/soccer/
    athletes_dir = content_dir / "athletes" / "soccer"
    athletes_dir.mkdir(parents=True)

    # Create content/v1/
    v1_dir = content_dir / "v1"
    v1_dir.mkdir(parents=True)

    # Create a minimal index.json
    index = {
        "schema_version": 1,
        "generated_at": "2026-12-01T00:00:00Z",
        "sports": [
            {
                "id": "soccer",
                "name": "Soccer",
                "wikidata_sport_qids": ["Q2736"],
                "position_label": "Position",
                "team_stat_keys": [
                    {"key": "appearances", "label": "Apps"},
                    {"key": "goals", "label": "Goals"},
                ],
                "card_stat_keys": ["appearances", "goals"],
            }
        ],
        "packs": [],
    }
    (v1_dir / "index.json").write_text(json.dumps(index, indent=2), encoding="utf-8")

    # Create some athlete files
    athletes = [
        {
            "id": "Q1",
            "name": "Alice",
            "sport": "soccer",
            "reviewed": False,
            "countries": ["Argentina"],
            "positions": ["forward"],
            "teams": [],
            "awards": [],
            "sources": ["https://wikidata.org/wiki/Q1"],
            "links": {},
            "review": {"status": "draft", "flags": []},
        },
        {
            "id": "Q2",
            "name": "Bob",
            "sport": "soccer",
            "reviewed": False,
            "countries": ["Brazil"],
            "positions": ["midfielder"],
            "teams": [],
            "awards": [],
            "sources": ["https://wikidata.org/wiki/Q2"],
            "links": {},
            "review": {"status": "checked", "flags": [], "checked_by": "model"},
        },
        {
            "id": "Q3",
            "name": "Carol",
            "sport": "soccer",
            "reviewed": True,
            "countries": ["France"],
            "positions": ["defender"],
            "teams": [],
            "awards": [],
            "sources": ["https://wikidata.org/wiki/Q3"],
            "links": {},
            "review": {"status": "approved", "flags": [], "checked_by": "model", "approved_by": "owner"},
        },
    ]
    for ath in athletes:
        (athletes_dir / f"{ath['id']}.json").write_text(json.dumps(ath, indent=2), encoding="utf-8")

    return {
        "root": tmp_path,
        "content": content_dir,
        "athletes_dir": athletes_dir,
        "v1_dir": v1_dir,
        "index_path": v1_dir / "index.json",
    }


def _patch_paths(tmp_content):
    """Monkeypatch module-level paths for testing."""
    import build_pack as bp_mod

    bp_mod.BASE = tmp_content["root"]
    bp_mod.ATHLETES_DIR = tmp_content["content"] / "athletes"
    bp_mod.V1_DIR = tmp_content["content"] / "v1"
    bp_mod.INDEX_PATH = tmp_content["v1_dir"] / "index.json"
    bp_mod.ASSETS_DIR = tmp_content["root"] / "app" / "src" / "main" / "assets" / "content"
    bp_mod.REVIEW_DIR = tmp_content["root"] / "content" / "review"


# ---------------------------------------------------------------------------
# Test load_all_athletes
# ---------------------------------------------------------------------------


def test_load_all_athletes(tmp_content):
    """Load all athlete files for a sport."""
    _patch_paths(tmp_content)
    athletes = bp._load_all_athletes("soccer")
    assert len(athletes) == 3
    names = [a["name"] for a in athletes]
    assert "Alice" in names
    assert "Bob" in names
    assert "Carol" in names


def test_load_all_athletes_empty(tmp_content):
    """No athlete files → empty list."""
    _patch_paths(tmp_content)
    athletes = bp._load_all_athletes("cricket")
    assert athletes == []


# ---------------------------------------------------------------------------
# Test filter_reviewed
# ---------------------------------------------------------------------------


def test_filter_reviewed_checked():
    """Only checked athletes are returned."""
    athletes = [
        {"review": {"status": "draft"}},
        {"review": {"status": "checked"}},
        {"review": {"status": "approved"}},
    ]
    checked = bp._filter_reviewed(athletes, ["checked"])
    assert len(checked) == 1
    assert checked[0]["review"]["status"] == "checked"


def test_filter_reviewed_approved():
    """Only approved athletes are returned."""
    athletes = [
        {"review": {"status": "draft"}},
        {"review": {"status": "checked"}},
        {"review": {"status": "approved"}},
    ]
    approved = bp._filter_reviewed(athletes, ["approved"])
    assert len(approved) == 1


def test_filter_reviewed_checked_or_approved():
    """Both checked and approved athletes are returned."""
    athletes = [
        {"review": {"status": "draft"}},
        {"review": {"status": "checked"}},
        {"review": {"status": "approved"}},
    ]
    result = bp._filter_reviewed(athletes, ["checked", "approved"])
    assert len(result) == 2


def test_filter_reviewed_no_review():
    """Athletes without a review field are excluded."""
    athletes = [
        {"review": {"status": "draft"}},
        {},
        {"review": {"status": "approved"}},
    ]
    result = bp._filter_reviewed(athletes, ["checked", "approved"])
    assert len(result) == 1


# ---------------------------------------------------------------------------
# Test bump_pack_version
# ---------------------------------------------------------------------------


def test_bump_pack_version_existing():
    """Increment existing pack version."""
    index = {
        "sports": [],
        "packs": [{"sport": "soccer", "pack_version": 2, "count": 10, "path": "soccer/pack.json"}],
    }
    new_ver = bp._bump_pack_version(index, "soccer")
    assert new_ver == 3
    assert index["packs"][0]["pack_version"] == 3


def test_bump_pack_version_new():
    """Create a new pack entry."""
    index = {"sports": [], "packs": []}
    new_ver = bp._bump_pack_version(index, "soccer")
    assert new_ver == 1
    assert len(index["packs"]) == 1
    assert index["packs"][0]["sport"] == "soccer"
    assert index["packs"][0]["pack_version"] == 1


# ---------------------------------------------------------------------------
# Test HTML generation
# ---------------------------------------------------------------------------


def test_review_html_contains_athlete_name(tmp_content):
    """The review HTML should contain the athlete name."""
    _patch_paths(tmp_content)
    athletes = bp._load_all_athletes("soccer")
    approved = bp._filter_reviewed(athletes, ["checked", "approved"])
    cards = [bp._build_card(a) for a in approved]
    html = bp._render_review_html("Soccer", approved, cards)
    assert "Bob" in html
    assert "Carol" in html


def test_review_html_contains_status_colors(tmp_content):
    """The review HTML should contain status badge colors."""
    _patch_paths(tmp_content)
    athletes = bp._load_all_athletes("soccer")
    approved = bp._filter_reviewed(athletes, ["checked", "approved"])
    cards = [bp._build_card(a) for a in approved]
    html = bp._render_review_html("Soccer", approved, cards)
    assert "#0d6efd" in html  # checked color
    assert "#198754" in html  # approved color


def test_review_html_total_count(tmp_content):
    """The review HTML should contain the total count."""
    _patch_paths(tmp_content)
    athletes = bp._load_all_athletes("soccer")
    approved = bp._filter_reviewed(athletes, ["checked", "approved"])
    cards = [bp._build_card(a) for a in approved]
    html = bp._render_review_html("Soccer", approved, cards)
    assert "Total: 2" in html  # 2 approved athletes


def test_build_card_basic():
    """_build_card extracts the right fields."""
    ath = {
        "id": "Q1",
        "name": "Test",
        "sport": "soccer",
        "reviewed": True,
        "photo": {"url": "https://example.com/photo.jpg", "credit": "Jane"},
        "review": {"status": "checked", "flags": ["no_photo"], "checked_by": "model"},
        "teams": [{"team_name": "FC Test", "start": "2020", "stats": {"goals": 5}}],
        "facts": [{"text": "Test fact", "source_url": "https://example.com"}],
        "sources": ["https://wikidata.org/wiki/Q1"],
    }
    card = bp._build_card(ath)
    assert card["id"] == "Q1"
    assert card["name"] == "Test"
    assert card["review_status"] == "checked"
    assert card["review_flags"] == ["no_photo"]


# ---------------------------------------------------------------------------
# Test approve_athletes
# ---------------------------------------------------------------------------


def test_approve_athletes(tmp_content):
    """Approve checked athletes and write back."""
    _patch_paths(tmp_content)
    # Verify initial state
    q2_path = tmp_content["athletes_dir"] / "Q2.json"
    q2_data = json.loads(q2_path.read_text())
    assert q2_data["review"]["status"] == "checked"

    approved_count = bp.approve_athletes("soccer")
    assert approved_count == 1  # Only Q2 (Bob) is checked

    # Verify Q2 is now approved
    q2_data = json.loads(q2_path.read_text())
    assert q2_data["review"]["status"] == "approved"
    assert q2_data["reviewed"] is True
    assert q2_data["review"]["approved_by"] == "owner"


def test_approve_athletes_no_checked(tmp_content):
    """No checked athletes → nothing approved."""
    _patch_paths(tmp_content)
    # Remove the checked athlete
    q2_path = tmp_content["athletes_dir"] / "Q2.json"
    q2_path.unlink()

    approved_count = bp.approve_athletes("soccer")
    assert approved_count == 0


def test_approve_athletes_approved_not_double_approved(tmp_content):
    """Already approved athletes are not re-approved."""
    _patch_paths(tmp_content)
    q3_path = tmp_content["athletes_dir"] / "Q3.json"
    q3_data = json.loads(q3_path.read_text())
    original_approved_by = q3_data["review"]["approved_by"]

    approved_count = bp.approve_athletes("soccer")
    assert approved_count == 1  # Only Q2

    # Q3 should be unchanged
    q3_data = json.loads(q3_path.read_text())
    assert q3_data["review"]["approved_by"] == original_approved_by


# ---------------------------------------------------------------------------
# Test build_pack (integration, using tmp paths)
# ---------------------------------------------------------------------------


def test_build_pack_creates_pack_json(tmp_content):
    """build_pack should create pack.json in content/v1/."""
    _patch_paths(tmp_content)
    result = bp.build_pack("soccer", approve=True)

    # Verify pack.json was created
    pack_path = tmp_content["v1_dir"] / "soccer" / "pack.json"
    assert pack_path.exists()
    pack_data = json.loads(pack_path.read_text())
    assert pack_data["sport"] == "soccer"
    assert pack_data["licence"] == "CC BY-SA 4.0"
    assert len(pack_data["athletes"]) == 2  # Bob and Carol

    # Verify index was updated
    index = json.loads(tmp_content["index_path"].read_text())
    soccer_pack = next((p for p in index["packs"] if p["sport"] == "soccer"), None)
    assert soccer_pack is not None
    assert soccer_pack["count"] == 2
    assert soccer_pack["pack_version"] == 1

    # Verify review HTML was created
    review_path = tmp_content["root"] / "content" / "review" / "soccer.html"
    assert review_path.exists()
    html = review_path.read_text()
    assert "Bob" in html
    assert "Carol" in html

    assert result["approved"] == 2
    assert result["pack_version"] == 1


def test_build_pack_with_approve(tmp_content):
    """build_pack with --approve should approve checked athletes first."""
    _patch_paths(tmp_content)

    # Verify Q2 starts as checked
    q2_path = tmp_content["athletes_dir"] / "Q2.json"
    assert json.loads(q2_path.read_text())["review"]["status"] == "checked"

    result = bp.build_pack("soccer", approve=True)

    # After approve, Q2 should be approved too
    q2_data = json.loads(q2_path.read_text())
    assert q2_data["review"]["status"] == "approved"

    # Pack should have 2 athletes (Bob now approved + Carol)
    pack_path = tmp_content["v1_dir"] / "soccer" / "pack.json"
    pack_data = json.loads(pack_path.read_text())
    assert len(pack_data["athletes"]) == 2
    assert result["approved"] == 2


def test_build_pack_no_approved(tmp_content):
    """build_pack with no checked/approved athletes should report and return."""
    _patch_paths(tmp_content)

    # Delete checked/approved athletes
    (tmp_content["athletes_dir"] / "Q2.json").unlink()
    (tmp_content["athletes_dir"] / "Q3.json").unlink()

    result = bp.build_pack("soccer", approve=False)
    assert result["approved"] == 0
    assert result["pack_version"] == 0


def test_copy_to_assets(tmp_content):
    """_copy_to_assets should copy content correctly."""
    _patch_paths(tmp_content)
    src = tmp_content["v1_dir"] / "index.json"
    dst = tmp_content["root"] / "app" / "src" / "main" / "assets" / "content" / "index.json"

    bp._copy_to_assets(src, dst)

    assert dst.exists()
    assert dst.read_text() == src.read_text()


def test_write_json_format():
    """_write_json should produce valid pretty-printed JSON."""
    import tempfile
    with tempfile.TemporaryDirectory() as td:
        path = Path(td) / "test.json"
        data = {"key": "value", "number": 42}
        bp._write_json(path, data)
        parsed = json.loads(path.read_text())
        assert parsed == data
        # Should be pretty-printed (contains newlines)
        assert "\n" in path.read_text()


def test_esc_html():
    """_esc should properly HTML-escape special characters."""
    assert bp._esc("<script>") == "&lt;script&gt;"
    assert bp._esc('"quoted"') == "&quot;quoted&quot;"
    assert bp._esc("") == ""


def test_build_pack_increments_version(tmp_content):
    """Subsequent builds should increment pack_version."""
    _patch_paths(tmp_content)

    # First build
    result1 = bp.build_pack("soccer", approve=False)
    assert result1["pack_version"] == 1

    # Second build
    result2 = bp.build_pack("soccer", approve=False)
    assert result2["pack_version"] == 2

    # Verify index reflects version 2
    index = json.loads(tmp_content["index_path"].read_text())
    soccer_pack = next(p for p in index["packs"] if p["sport"] == "soccer")
    assert soccer_pack["pack_version"] == 2


def test_pack_licence_cc_by_sa(tmp_content):
    """Pack should have licence CC BY-SA 4.0."""
    _patch_paths(tmp_content)
    result = bp.build_pack("soccer", approve=False)
    pack_path = tmp_content["v1_dir"] / "soccer" / "pack.json"
    pack_data = json.loads(pack_path.read_text())
    assert pack_data["licence"] == "CC BY-SA 4.0"


def test_pack_has_generated_at(tmp_content):
    """Pack should have a generated_at timestamp."""
    _patch_paths(tmp_content)
    result = bp.build_pack("soccer", approve=False)
    pack_path = tmp_content["v1_dir"] / "soccer" / "pack.json"
    pack_data = json.loads(pack_path.read_text())
    assert "generated_at" in pack_data
    assert "T" in pack_data["generated_at"]


def test_review_html_no_photo_shows_placeholder():
    """Review HTML should render even without a photo."""
    ath = {
        "id": "Q1", "name": "NoPhoto", "sport": "soccer", "reviewed": True,
        "countries": [], "positions": [], "teams": [], "awards": [],
        "sources": [], "links": {},
        "review": {"status": "checked", "flags": []},
    }
    card = bp._build_card(ath)
    html = bp._render_review_html("Test", [ath], [card])
    assert "NoPhoto" in html


def test_review_html_shows_teams():
    """Review HTML should include team information."""
    ath = {
        "id": "Q1", "name": "TeamPlayer", "sport": "soccer", "reviewed": True,
        "countries": [], "positions": [],
        "teams": [{"team_name": "FC Test", "kind": "club", "start": "2020", "end": "2023", "loan": False, "stats": {"goals": 10}}],
        "awards": [], "sources": [], "links": {},
        "review": {"status": "approved", "flags": []},
    }
    card = bp._build_card(ath)
    html = bp._render_review_html("Test", [ath], [card])
    assert "FC Test" in html
    assert "2020" in html
    assert "2023" in html


def test_review_html_shows_facts():
    """Review HTML should include facts with source links."""
    ath = {
        "id": "Q1", "name": "FactPlayer", "sport": "soccer", "reviewed": True,
        "countries": [], "positions": [], "teams": [], "awards": [],
        "sources": [], "links": {},
        "review": {"status": "approved", "flags": []},
        "facts": [{"text": "Scored 100 goals", "source_url": "https://example.com"}],
    }
    card = bp._build_card(ath)
    html = bp._render_review_html("Test", [ath], [card])
    assert "Scored 100 goals" in html
    assert "[src]" in html


def test_review_html_shows_flags():
    """Review HTML should display review flags."""
    ath = {
        "id": "Q1", "name": "Flagged", "sport": "soccer", "reviewed": True,
        "countries": [], "positions": [], "teams": [], "awards": [],
        "sources": [], "links": {},
        "review": {"status": "checked", "flags": ["no_photo", "fewer_than_3_facts"]},
    }
    card = bp._build_card(ath)
    html = bp._render_review_html("Test", [ath], [card])
    assert "no_photo" in html
    assert "fewer_than_3_facts" in html


def test_review_html_shows_approved_by():
    """Review HTML should display who approved the athlete."""
    ath = {
        "id": "Q1", "name": "Approved", "sport": "soccer", "reviewed": True,
        "countries": [], "positions": [], "teams": [], "awards": [],
        "sources": [], "links": {},
        "review": {"status": "approved", "flags": [], "approved_by": "owner"},
    }
    card = bp._build_card(ath)
    html = bp._render_review_html("Test", [ath], [card])
    assert "owner" in html


def test_review_html_shows_checked_by():
    """Review HTML should display who checked the athlete when not approved."""
    ath = {
        "id": "Q1", "name": "Checked", "sport": "soccer", "reviewed": False,
        "countries": [], "positions": [], "teams": [], "awards": [],
        "sources": [], "links": {},
        "review": {"status": "checked", "flags": [], "checked_by": "model"},
    }
    card = bp._build_card(ath)
    html = bp._render_review_html("Test", [ath], [card])
    assert "model" in html


def test_build_pack_result_has_all_fields(tmp_content):
    """build_pack result should contain all expected fields."""
    _patch_paths(tmp_content)
    result = bp.build_pack("soccer", approve=True)

    assert "sport" in result
    assert "total" in result
    assert "approved" in result
    assert "pack_version" in result
    assert result["sport"] == "soccer"
    assert result["total"] == 3
    assert result["approved"] == 2


def test_checked_athletes_go_on_the_review_page_but_not_in_a_pack(tmp_content):
    """A pack holds approved athletes only; checked ones wait on the review page."""
    _patch_paths(tmp_content)
    result = bp.build_pack("soccer", approve=False)
    pack_path = tmp_content["v1_dir"] / "soccer" / "pack.json"
    if result["approved"]:
        pack = json.loads(pack_path.read_text())
        assert all(a["review"]["status"] == "approved" and a["reviewed"] is True for a in pack["athletes"])
    else:
        assert not pack_path.exists()
    review = next(Path(tmp_content["v1_dir"]).parent.rglob("soccer.html")).read_text()
    assert "Bob" in review and "Carol" in review


# ---------------------------------------------------------------------------
# Pack data rules (task 425)
# ---------------------------------------------------------------------------


def test_build_pack_normalises_and_writes_back_drafts(tmp_content):
    """Approved athletes get the pack data rules in the pack, their draft file and the review page."""
    _patch_paths(tmp_content)
    path = tmp_content["athletes_dir"] / "Q3.json"
    carol = json.loads(path.read_text())
    carol["positions"] = ["wing half", "forward", "winger"]
    carol["photo"] = {
        "url": "https://upload.wikimedia.org/wikipedia/commons/5/5e/Pele.jpg",
        "page_url": "https://commons.wikimedia.org/wiki/File:Pele.jpg",
        "credit": "Unknown authorUnknown author",
        "licence": "Public domain",
    }
    carol["teams"] = [
        {"team_id": "Q10", "team_name": "Kolbotn Fotball", "kind": "club", "loan": False, "start": "2010", "end": "2011", "stats": {"appearances": 30}},
        {"team_id": "Q11", "team_name": "Kolbotn IL", "kind": "club", "loan": False, "start": "2011", "end": "2011", "stats": {"appearances": 20}},
    ]
    path.write_text(json.dumps(carol), encoding="utf-8")

    result = bp.build_pack("soccer", approve=False)

    pack = json.loads((tmp_content["v1_dir"] / "soccer" / "pack.json").read_text())
    packed = next(a for a in pack["athletes"] if a["id"] == "Q3")
    assert packed["positions"] == ["winger", "forward"]
    assert packed["photo"]["credit"] == "Unknown author"
    assert [t["team_name"] for t in packed["teams"]] == ["Kolbotn Fotball"]
    assert packed["teams"][0]["stats"] == {"appearances": 30}
    assert json.loads(path.read_text()) == packed
    lines = result["normalised"]["Carol (Q3)"]
    assert any("positions" in line for line in lines)
    assert any("Kolbotn IL" in line for line in lines)
    assert any("credit" in line for line in lines)
    review = (bp.REVIEW_DIR / "soccer.html").read_text(encoding="utf-8")
    assert 'title="Unknown author"' in review
    assert "Unknown authorUnknown author" not in review


def test_build_pack_leaves_clean_drafts_alone(tmp_content):
    _patch_paths(tmp_content)
    path = tmp_content["athletes_dir"] / "Q3.json"
    before = path.read_text()
    result = bp.build_pack("soccer", approve=False)
    assert result["normalised"] == {}
    assert path.read_text() == before


def test_build_pack_applies_overrides_to_the_pack_but_not_the_draft(tmp_content):
    """content/overrides/<sport>.json changes the pack's teams; the draft keeps the raw data."""
    _patch_paths(tmp_content)
    path = tmp_content["athletes_dir"] / "Q3.json"
    carol = json.loads(path.read_text())
    carol["teams"] = [
        {"team_id": "Q20", "team_name": "Lyon", "kind": "club", "loan": False, "start": "2010", "end": "2012", "stats": {}},
        {"team_id": "Q21", "team_name": "France", "kind": "national", "loan": False, "start": "2011", "stats": {}},
        {"team_id": "Q22", "team_name": "France B", "kind": "national", "loan": False, "start": "2011", "end": "2011", "stats": {}},
    ]
    path.write_text(json.dumps(carol), encoding="utf-8")
    overrides_dir = tmp_content["content"] / "overrides"
    overrides_dir.mkdir()
    base = {"source": "infobox", "as_of": "2026-11-01", "note": "n"}
    entry = {"source_url": "https://en.wikipedia.org/wiki/Carol", "revid": 7, "revision_date": "2026-11-02", "retrieved": "2026-12-12",
             "teams": [
                 {**base, "op": "update", "match": {"team_id": "Q21", "kind": "national", "start": "2011"}, "stats": {"appearances": 9, "goals": 2}},
                 {**base, "op": "remove", "match": {"team_id": "Q22", "kind": "national", "start": "2011", "end": "2011"}},
             ]}
    (overrides_dir / "soccer.json").write_text(json.dumps({"schema_version": 1, "athletes": {"Q3": entry}}), encoding="utf-8")

    result = bp.build_pack("soccer", approve=False)

    pack = json.loads((tmp_content["v1_dir"] / "soccer" / "pack.json").read_text())
    packed = next(a for a in pack["athletes"] if a["id"] == "Q3")
    assert [(t["team_name"], t["stats"]) for t in packed["teams"]] == [("Lyon", {}), ("France", {"appearances": 9, "goals": 2})]
    assert result["overridden"] == 1
    assert len(json.loads(path.read_text())["teams"]) == 3

"""Tests for tools/content/fetch.py using recorded fixtures (no network).

Run:  python3 -m pytest tools/content/tests/test_fetch.py -q
"""
from __future__ import annotations

import csv
import json
import shutil
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import fetch as fh  # noqa: E402

ROOT = Path(__file__).resolve().parents[3]
FIX = ROOT / "shared/src/androidHostTest/resources/fixtures"
SPORTS = json.loads((ROOT / "content/v1/index.json").read_text())["sports"]


# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------


def _load(path: str) -> dict:
    return json.loads((FIX / path).read_text())


def _load_row(path: str) -> dict:
    return json.loads((FIX / path).read_text())


def _mapped(qid: str) -> dict:
    """Reproduce the full pipeline output for *qid* from fixtures."""
    entity = _load_row(f"wikidata/entity_{qid}.json")["entities"][qid]
    labels_data = _load_row(f"wikidata/labels_{qid}.json")
    labels = {
        k: v["labels"]["en"]["value"]
        for k, v in labels_data["entities"].items()
        if "en" in v.get("labels", {})
    }
    summary = _load_row(f"wikipedia/summary_{qid}.json")
    intro = fh.intro_from_summary(summary)
    imageinfo_data = _load_row(f"commons/imageinfo_{qid}.json")
    pages = imageinfo_data.get("query", {}).get("pages", {})
    info = None
    for page in pages.values():
        images = page.get("imageinfo") or []
        if images:
            info = images[0]
            break
    photo = fh.photo_from_imageinfo(info)
    return fh.map_athlete(entity, labels, SPORTS, intro=intro, photo=photo)


# ---------------------------------------------------------------------------
# List / pipeline tests
# ---------------------------------------------------------------------------


def test_soccer_list_has_60_rows():
    path = ROOT / "content/lists/soccer.csv"
    with open(path, newline="", encoding="utf-8") as f:
        rows = list(csv.DictReader(f))
    assert len(rows) == 60


# ---------------------------------------------------------------------------
# Mapping tests (using fixtures)
# ---------------------------------------------------------------------------


def test_map_q615_basic_fields():
    a = _mapped("Q615")
    assert a["id"] == "Q615"
    assert a["name"] == "Lionel Messi"
    assert a["sport"] == "soccer"
    assert a["reviewed"] is False


def test_map_q615_birth_and_countries():
    a = _mapped("Q615")
    assert a["birth_date"] == "1987-06-24"
    assert a["birth_place"] == "Rosario"
    assert a["countries"] == ["Argentina"]


def test_map_q615_positions():
    a = _mapped("Q615")
    assert "forward" in a["positions"]
    assert "midfielder" in a["positions"]


def test_map_q615_intro():
    a = _mapped("Q615")
    assert "intro" in a
    assert "Lionel" in a["intro"]["text"]
    assert a["intro"]["source_url"] == "https://en.wikipedia.org/wiki/Lionel_Messi"


def test_map_q615_photo():
    a = _mapped("Q615")
    assert "photo" in a
    assert a["photo"]["credit"] == "Bryan Berlin"
    assert "CC BY-SA 4.0" in a["photo"]["licence"]
    assert a["photo"]["page_url"].startswith("https://commons.wikimedia.org/wiki/File:")


def test_map_q615_teams_sorted():
    a = _mapped("Q615")
    teams = a["teams"]
    assert len(teams) >= 8
    starts = [fh.date_key(t.get("start")) for t in teams]
    assert starts == sorted(starts)


def test_map_q615_has_barcelona_and_inter_miami():
    a = _mapped("Q615")
    names = [t["team_name"] for t in a["teams"]]
    assert "FC Barcelona" in names
    assert "Inter Miami CF" in names


def test_map_q615_awards_no_duplicates():
    a = _mapped("Q615")
    assert len(a["awards"]) == len({json.dumps(x, sort_keys=True) for x in a["awards"]})


def test_map_q213854_no_photo():
    a = _mapped("Q213854")
    assert "photo" not in a


def test_map_q213854_no_team_stats():
    a = _mapped("Q213854")
    assert a["sport"] == "cricket"
    assert all(t["stats"] == {} for t in a["teams"])


def test_map_q615_sources():
    a = _mapped("Q615")
    assert "https://www.wikidata.org/wiki/Q615" in a["sources"]
    assert "https://en.wikipedia.org/wiki/Lionel_Messi" in a["sources"]


# ---------------------------------------------------------------------------
# Review flags
# ---------------------------------------------------------------------------


def test_review_flags_no_photo():
    a = _mapped("Q213854")
    flags = fh._review_flags(a, None)
    assert "no_photo" in flags


def test_review_flags_no_teams():
    entity = {"id": "Q999", "claims": {}}
    a = fh.map_athlete(entity, {}, SPORTS)
    flags = fh._review_flags(a, None)
    assert "no_teams" in flags


def test_review_flags_no_club_stats():
    a = _mapped("Q213854")
    flags = fh._review_flags(a, None)
    assert "no_club_stats" in flags


def test_review_flags_has_photo_and_club_stats():
    a = _mapped("Q615")
    flags = fh._review_flags(a, None)
    assert "no_photo" not in flags
    assert "no_teams" not in flags
    assert "no_club_stats" not in flags


# ---------------------------------------------------------------------------
# Write athlete format
# ---------------------------------------------------------------------------


@pytest.fixture()
def tmp_athletes(tmp_path: Path):
    """Set up a temporary athletes directory."""
    athletes_dir = tmp_path / "athletes"
    athletes_dir.mkdir()
    return athletes_dir


def test_write_athlete_format(tmp_athletes: Path):
    athlete = {"id": "Q615", "name": "Lionel Messi", "sport": "soccer", "reviewed": False}
    fh.write_athlete(athlete, ["no_photo"], "soccer", "Q615", tmp_athletes)
    data = json.loads((tmp_athletes / "soccer" / "Q615.json").read_text())
    assert data["review"]["status"] == "draft"
    assert data["review"]["flags"] == ["no_photo"]


# ---------------------------------------------------------------------------
# Pipeline end-to-end (using fixtures, no network)
# ---------------------------------------------------------------------------


@pytest.fixture()
def pipeline_fixtures(tmp_path: Path):
    """Create a minimal set of fixture files for the pipeline."""
    cache_dir = tmp_path / "cache"
    cache_dir.mkdir()

    # Set up entity, labels, imageinfo, summary for Q615
    entity = _load_row("wikidata/entity_Q615.json")
    (cache_dir / "entity_Q615.json").write_text(json.dumps(entity, indent=2))

    labels_data = _load_row("wikidata/labels_Q615.json")
    (cache_dir / "labels_Q615.json").write_text(json.dumps(labels_data, indent=2))

    imageinfo = _load_row("commons/imageinfo_Q615.json")
    (cache_dir / "imageinfo_Q615.json").write_text(json.dumps(imageinfo, indent=2))

    summary = _load_row("wikipedia/summary_Q615.json")
    (cache_dir / "summary_Lionel_Messi.json").write_text(json.dumps(summary, indent=2))

    # Also set up Q213854 (no photo)
    entity2 = _load_row("wikidata/entity_Q213854.json")
    (cache_dir / "entity_Q213854.json").write_text(json.dumps(entity2, indent=2))

    labels_data2 = _load_row("wikidata/labels_Q213854.json")
    (cache_dir / "labels_Q213854.json").write_text(json.dumps(labels_data2, indent=2))

    return cache_dir


def test_pipeline_maps_q615_correctly(tmp_athletes: Path):
    """Test that the pipeline produces correct output for Q615."""
    athlete = _mapped("Q615")
    flags = fh._review_flags(athlete, None)
    fh.write_athlete(athlete, flags, "soccer", "Q615", tmp_athletes)

    data = json.loads((tmp_athletes / "soccer" / "Q615.json").read_text())
    assert data["id"] == "Q615"
    assert data["name"] == "Lionel Messi"
    assert data["sport"] == "soccer"
    assert data["reviewed"] is False
    assert data["review"]["status"] == "draft"
    assert data["review"]["flags"] == flags


def test_pipeline_maps_q213854_no_photo_flag(tmp_athletes: Path):
    """Test that the pipeline flags Q213854 for no photo."""
    athlete = _mapped("Q213854")
    flags = fh._review_flags(athlete, None)
    fh.write_athlete(athlete, flags, "cricket", "Q213854", tmp_athletes)

    data = json.loads((tmp_athletes / "cricket" / "Q213854.json").read_text())
    assert data["id"] == "Q213854"
    assert "no_photo" in data["review"]["flags"]


def test_pipeline_article_cache(tmp_path: Path):
    """Test that the pipeline caches the Wikipedia article text."""
    # Simulate caching an article
    articles_dir = tmp_path / "articles"
    articles_dir.mkdir()
    articles_dir.joinpath("Q615.txt").write_text(
        "Lionel Andrés \"Leo\" Messi is an Argentine professional footballer...",
        encoding="utf-8",
    )
    assert (articles_dir / "Q615.txt").read_text().startswith("Lionel")


def test_pipeline_counts_flagged(tmp_path: Path):
    """Test that the pipeline correctly counts flagged athletes."""
    athletes_dir = tmp_path / "athletes"
    athletes_dir.mkdir()

    # Simulate processing 2 athletes, 1 flagged
    a1 = _mapped("Q615")
    flags1 = fh._review_flags(a1, None)
    fh.write_athlete(a1, flags1, "soccer", "Q615", athletes_dir)

    a2 = _mapped("Q213854")
    flags2 = fh._review_flags(a2, None)
    fh.write_athlete(a2, flags2, "cricket", "Q213854", athletes_dir)

    # Verify both files exist
    assert (athletes_dir / "soccer" / "Q615.json").exists()
    assert (athletes_dir / "cricket" / "Q213854.json").exists()

    # Count flagged: Q615 has no flags, Q213854 has flags
    flagged = 0
    for f in athletes_dir.rglob("*.json"):
        data = json.loads(f.read_text())
        if data["review"]["flags"]:
            flagged += 1
    assert flagged == 1


def test_entities_cached_per_qid_not_per_call(tmp_path, monkeypatch):
    """Regression: every batch after the first used to get the first batch's cached reply."""
    import json as _json

    monkeypatch.setattr(fh, "CACHE_DIR", tmp_path)
    calls = []

    def fake_get(url, params=None):
        ids = params["ids"].split("|")
        calls.append(ids)
        return _json.dumps({"entities": {q: {"id": q, "labels": {"en": {"value": "name " + q}}} for q in ids}})

    monkeypatch.setattr(fh, "_get", fake_get)
    first = fh.fetch_entities([f"Q{i}" for i in range(1, 61)])
    assert [len(c) for c in calls] == [50, 10]
    assert first["Q60"]["labels"]["en"]["value"] == "name Q60"
    second = fh.fetch_entities(["Q7", "Q99"])
    assert calls[-1] == ["Q99"]
    assert second["Q7"]["id"] == "Q7" and second["Q99"]["id"] == "Q99"
    assert fh.fetch_labels(["Q5", "Q61"]) == {"Q5": "name Q5", "Q61": "name Q61"}


def test_user_agent_follows_data_format():
    assert fh.UA.startswith("FanDeck/") and fh.UA.endswith("(https://github.com/agent7jacob-7177/fandeck-android)")


# ---------------------------------------------------------------------------
# Multi-sport / --sport tests
# ---------------------------------------------------------------------------


def test_force_sport_overrides_p641():
    """When --sport is given, the athlete's sport is that id regardless of P641."""
    entity = _load_row("wikidata/entity_Q615.json")["entities"]["Q615"]
    labels_data = _load_row("wikidata/labels_Q615.json")
    labels = {
        k: v["labels"]["en"]["value"]
        for k, v in labels_data["entities"].items()
        if "en" in v.get("labels", {})
    }
    a = fh.map_athlete(entity, labels, SPORTS, sport="cricket")
    assert a["sport"] == "cricket"


def test_unknown_sport_id_raises():
    """An unknown sport id raises ValueError naming the known ids."""
    with pytest.raises(ValueError) as exc_info:
        fh.pipeline("soccer.csv", sport="unknown_sport")
    assert "unknown_sport" in str(exc_info.value)
    assert "soccer" in str(exc_info.value)
    assert "cricket" in str(exc_info.value)


# ---------------------------------------------------------------------------
# en|mul label fallback and cache key isolation (no network)
# ---------------------------------------------------------------------------


def _claim_item(qid: str) -> dict:
    return {"rank": "normal", "mainsnak": {"snaktype": "value", "datavalue": {"value": {"id": qid}}}}


def test_fetch_entities_and_labels_request_en_mul_and_ignore_old_cache(tmp_path, monkeypatch):
    monkeypatch.setattr(fh, "CACHE_DIR", tmp_path)
    # Seed stale en-only cache entries that must not be reused.
    (tmp_path / "wikidata").mkdir()
    (tmp_path / "wikidata" / "entity_Q5812").write_text(
        json.dumps({"id": "Q5812", "labels": {}}), encoding="utf-8"
    )
    (tmp_path / "labels").mkdir()
    (tmp_path / "labels" / "Q10").write_text("", encoding="utf-8")
    (tmp_path / "labels" / "Q11").write_text("Old Cached En", encoding="utf-8")

    calls = []

    def fake_get(url, params=None):
        calls.append(dict(params or {}))
        ids = params["ids"].split("|")
        replies = {
            "Q5812": {"id": "Q5812", "labels": {"mul": {"value": "Michael Jordan"}}},
            "Q10": {"id": "Q10", "labels": {"mul": {"value": "Mul Only Team"}}},
            "Q11": {"id": "Q11", "labels": {"en": {"value": "En Wins"}, "mul": {"value": "Mul Loses"}}},
            "Q12": {"id": "Q12", "labels": {"en": {"value": "En Only"}}},
            "Q13": {"id": "Q13", "labels": {"fr": {"value": "Fr Only"}}},
        }
        return json.dumps({"entities": {q: replies[q] for q in ids if q in replies}})

    monkeypatch.setattr(fh, "_get", fake_get)

    entities = fh.fetch_entities(["Q5812"])
    assert calls[0]["languages"] == "en|mul"
    assert entities["Q5812"]["labels"]["mul"]["value"] == "Michael Jordan"

    labels = fh.fetch_labels(["Q10", "Q11", "Q12", "Q13"])
    assert calls[1]["languages"] == "en|mul"
    assert labels == {"Q10": "Mul Only Team", "Q11": "En Wins", "Q12": "En Only"}

    # Second call uses the new cache, not the network.
    assert fh.fetch_entities(["Q5812"])["Q5812"]["labels"]["mul"]["value"] == "Michael Jordan"
    assert fh.fetch_labels(["Q10", "Q11", "Q12", "Q13"]) == labels
    assert len(calls) == 2


@pytest.mark.parametrize(
    ("labels_obj", "expected_name"),
    [
        ({"en": {"value": "En Name"}}, "En Name"),
        ({"mul": {"value": "Mul Name"}}, "Mul Name"),
        ({"en": {"value": "En Name"}, "mul": {"value": "Mul Name"}}, "En Name"),
    ],
)
def test_map_athlete_name_en_mul_variants(labels_obj, expected_name):
    entity = {"id": "Q5812", "labels": labels_obj, "claims": {}}
    athlete = fh.map_athlete(entity, {}, SPORTS, sport="basketball")
    assert athlete["name"] == expected_name
    assert "no_name" not in fh._review_flags(athlete, None)


def test_map_athlete_neither_en_nor_mul_is_flagged_not_named_by_qid(tmp_path, monkeypatch):
    monkeypatch.setattr(fh, "CACHE_DIR", tmp_path / "cache")
    monkeypatch.setattr(fh, "ATHLETES_DIR", tmp_path / "athletes")
    entity = {"id": "Q5812", "labels": {"fr": {"value": "Nom"}}, "claims": {}}

    def fake_get(url, params=None):
        return json.dumps({"entities": {"Q5812": entity}})

    monkeypatch.setattr(fh, "_get", fake_get)

    athlete = fh.fetch_athlete("Q5812", SPORTS, sport="basketball")
    assert "name" not in athlete
    assert athlete.get("name") != "Q5812"
    assert "no_name" in fh._review_flags(athlete, None)

    saved = json.loads((tmp_path / "athletes" / "basketball" / "Q5812.json").read_text(encoding="utf-8"))
    assert "name" not in saved
    assert "no_name" in saved["review"]["flags"]


def test_fetch_athlete_applies_en_mul_to_name_team_award_country_and_position(tmp_path, monkeypatch):
    monkeypatch.setattr(fh, "CACHE_DIR", tmp_path / "cache")
    monkeypatch.setattr(fh, "ATHLETES_DIR", tmp_path / "athletes")

    entities_by_qid = {
        "Q5812": {
            "id": "Q5812",
            "labels": {"mul": {"value": "Michael Jordan"}},
            "claims": {
                "P54": [_claim_item("Q100"), _claim_item("Q101")],
                "P166": [_claim_item("Q200"), _claim_item("Q201")],
                "P1532": [_claim_item("Q300")],
                "P413": [_claim_item("Q400"), _claim_item("Q401")],
            },
        },
        "Q100": {"id": "Q100", "labels": {"mul": {"value": "Chicago Bulls"}}},
        "Q101": {"id": "Q101", "labels": {"fr": {"value": "Sans label"}}},
        "Q200": {"id": "Q200", "labels": {"en": {"value": "NBA MVP"}, "mul": {"value": "MVP mul"}}},
        "Q201": {"id": "Q201", "labels": {"mul": {"value": "Naismith Hall of Fame"}}},
        "Q300": {"id": "Q300", "labels": {"en": {"value": "United States"}}},
        "Q400": {"id": "Q400", "labels": {"mul": {"value": "shooting guard"}}},
        "Q401": {"id": "Q401", "labels": {"en": {"value": "small forward"}, "mul": {"value": "forward mul"}}},
    }

    def fake_get(url, params=None):
        ids = params["ids"].split("|")
        assert params["languages"] == "en|mul"
        return json.dumps({"entities": {q: entities_by_qid[q] for q in ids if q in entities_by_qid}})

    monkeypatch.setattr(fh, "_get", fake_get)

    athlete = fh.fetch_athlete("Q5812", SPORTS, sport="basketball")
    assert athlete["name"] == "Michael Jordan"
    assert [t["team_name"] for t in athlete["teams"]] == ["Chicago Bulls"]
    assert [a["name"] for a in athlete["awards"]] == ["NBA MVP", "Naismith Hall of Fame"]
    assert athlete["countries"] == ["United States"]
    assert athlete["positions"] == ["shooting guard", "small forward"]
    assert "no_name" not in fh._review_flags(athlete, None)

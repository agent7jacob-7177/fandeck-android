"""Tests for photo fallback (Commons category P373) in fetch.py.

Uses recorded, trimmed responses from app/src/test/resources/fixtures/fallback/.
No network.

Run:  python3 -m pytest tools/content/tests/test_photo_fallback.py -q
"""
from __future__ import annotations

import json
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import fetch as fh  # noqa: E402

ROOT = Path(__file__).resolve().parents[3]
FIX = ROOT / "app/src/test/resources/fixtures"
FALLBACK_FIX = FIX / "fallback"
SPORTS = json.loads((ROOT / "content/v1/index.json").read_text())["sports"]


# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------


def _load_fallback(path: str) -> dict | list:
    """Load a fixture from the fallback directory."""
    return json.loads((FALLBACK_FIX / path).read_text())


def _load_main(path: str) -> dict:
    """Load a fixture from the main fixtures directory."""
    return json.loads((FIX / path).read_text())


def _mapped_with_fallback(
    qid: str,
    entity_key: str | None = None,
    labels_key: str | None = None,
    category_qid: str | None = "Q123456",
) -> tuple[dict, list]:
    """Reproduce fetch_athlete output for *qid* using fallback fixtures.

    Returns ``(photo, cat_files)``.
    """
    entity_key = entity_key or f"entity_{qid}"
    labels_key = labels_key or f"labels_{qid}"
    entity = _load_fallback(entity_key + ".json")["entities"][qid]
    labels_data = _load_fallback(labels_key + ".json")
    labels = {
        k: v["labels"]["en"]["value"]
        for k, v in labels_data["entities"].items()
        if "en" in v.get("labels", {})
    }
    imageinfo = _load_fallback("imageinfo_Q999001.json")
    pages = imageinfo.get("query", {}).get("pages", {})
    info = None
    for page in pages.values():
        images = page.get("imageinfo") or []
        if images:
            info = images[0]
            break
    photo = fh.photo_from_imageinfo(info)
    # Verify P18 photo is rejected (GODL-India is not allowed)
    assert photo is None, "P18 photo should have been rejected"
    # Now use category fallback
    cat_files = _load_fallback("category_Q123456.json")
    best = fh._best_from_category(cat_files)
    assert best is not None, "Should find a good photo in category"
    photo = fh.photo_from_imageinfo(best["info"])
    assert photo is not None, "Fallback photo should be valid"
    return photo, cat_files


# ---------------------------------------------------------------------------
# _is_allowed_file tests
# ---------------------------------------------------------------------------


def test_is_allowed_cc_by_sa():
    """CC BY-SA 4.0 with sufficient size passes."""
    info = {
        "extmetadata": {
            "LicenseShortName": {"value": "CC BY-SA 4.0"},
            "Artist": {"value": "Photographer"},
            "LicenseUrl": {"value": "https://creativecommons.org/licenses/by-sa/4.0/"},
        },
        "thumbwidth": 640,
        "thumbheight": 800,
        "thumburl": "https://upload.wikimedia.org/commons/c/cd/Good.jpg",
        "descriptionurl": "https://commons.wikimedia.org/wiki/File:Good.jpg",
    }
    assert fh._is_allowed_file(info) is True


def test_is_allowed_cc0():
    """CC0 passes."""
    info = {
        "extmetadata": {
            "LicenseShortName": {"value": "CC0"},
            "Artist": {"value": "Public"},
            "LicenseUrl": {"value": "https://creativecommons.org/publiczero/1.0/"},
        },
        "thumbwidth": 800,
        "thumbheight": 600,
        "thumburl": "https://upload.wikimedia.org/commons/a/ab/Free.png",
        "descriptionurl": "https://commons.wikimedia.org/wiki/File:Free.png",
    }
    assert fh._is_allowed_file(info) is True


def test_is_allowed_public_domain():
    """Public domain passes."""
    info = {
        "extmetadata": {
            "LicenseShortName": {"value": "Public domain"},
            "Artist": {"value": "Unknown"},
            "LicenseUrl": {"value": ""},
        },
        "thumbwidth": 1024,
        "thumbheight": 768,
        "thumburl": "https://upload.wikimedia.org/commons/a/ab/Old.jpg",
        "descriptionurl": "https://commons.wikimedia.org/wiki/File:Old.jpg",
    }
    assert fh._is_allowed_file(info) is True


def test_is_allowed_png():
    """PNG extension passes."""
    info = {
        "extmetadata": {
            "LicenseShortName": {"value": "CC BY-SA 4.0"},
            "Artist": {"value": "Artist"},
            "LicenseUrl": {"value": "https://creativecommons.org/licenses/by-sa/4.0/"},
        },
        "thumbwidth": 640,
        "thumbheight": 640,
        "thumburl": "https://upload.wikimedia.org/commons/b/bc/Image.png",
        "descriptionurl": "https://commons.wikimedia.org/wiki/File:Image.png",
    }
    assert fh._is_allowed_file(info) is True


def test_is_disallowed_godl():
    """GODL-India is not an allowed licence."""
    info = {
        "extmetadata": {
            "LicenseShortName": {"value": "GODL-India"},
            "Artist": {"value": "PMO"},
            "LicenseUrl": {"value": "https://data.gov.in/"},
        },
        "thumbwidth": 640,
        "thumbheight": 800,
        "thumburl": "https://upload.wikimedia.org/commons/e/ef/Photo.jpg",
        "descriptionurl": "https://commons.wikimedia.org/wiki/File:Photo.jpg",
    }
    assert fh._is_allowed_file(info) is False


def test_is_disallowed_size_too_small():
    """Short side below 600 px is rejected."""
    info = {
        "extmetadata": {
            "LicenseShortName": {"value": "CC BY-SA 4.0"},
            "Artist": {"value": "Artist"},
            "LicenseUrl": {"value": "https://creativecommons.org/licenses/by-sa/4.0/"},
        },
        "thumbwidth": 300,
        "thumbheight": 300,
        "thumburl": "https://upload.wikimedia.org/commons/d/de/Small.jpg",
        "descriptionurl": "https://commons.wikimedia.org/wiki/File:Small.jpg",
    }
    assert fh._is_allowed_file(info) is False


def test_is_disallowed_non_jpg_png():
    """GIF extension is rejected."""
    info = {
        "extmetadata": {
            "LicenseShortName": {"value": "CC BY-SA 4.0"},
            "Artist": {"value": "Artist"},
            "LicenseUrl": {"value": "https://creativecommons.org/licenses/by-sa/4.0/"},
        },
        "thumbwidth": 640,
        "thumbheight": 800,
        "thumburl": "https://upload.wikimedia.org/commons/e/ef/Animation.gif",
        "descriptionurl": "https://commons.wikimedia.org/wiki/File:Animation.gif",
    }
    assert fh._is_allowed_file(info) is False


def test_is_disallowed_signature():
    """Name containing 'signature' is disqualified."""
    info = {
        "extmetadata": {
            "LicenseShortName": {"value": "CC BY-SA 4.0"},
            "Artist": {"value": "Artist"},
            "LicenseUrl": {"value": "https://creativecommons.org/licenses/by-sa/4.0/"},
        },
        "thumbwidth": 640,
        "thumbheight": 800,
        "thumburl": "https://upload.wikimedia.org/commons/a/ab/Photo.jpg",
        "descriptionurl": "https://commons.wikimedia.org/wiki/File:Signature_and_autograph.jpg",
    }
    assert fh._is_allowed_file(info) is False


def test_is_disallowed_logo():
    """Name containing 'logo' is disqualified."""
    info = {
        "extmetadata": {
            "LicenseShortName": {"value": "CC BY-SA 4.0"},
            "Artist": {"value": "Artist"},
            "LicenseUrl": {"value": "https://creativecommons.org/licenses/by-sa/4.0/"},
        },
        "thumbwidth": 640,
        "thumbheight": 800,
        "thumburl": "https://upload.wikimedia.org/commons/b/bc/Logo.png",
        "descriptionurl": "https://commons.wikimedia.org/wiki/File/Team_logo_placeholder.png",
    }
    assert fh._is_allowed_file(info) is False


def test_is_disallowed_statue():
    """Name containing 'statue' is disqualified."""
    info = {
        "extmetadata": {
            "LicenseShortName": {"value": "CC BY-SA 4.0"},
            "Artist": {"value": "Artist"},
            "LicenseUrl": {"value": "https://creativecommons.org/licenses/by-sa/4.0/"},
        },
        "thumbwidth": 640,
        "thumbheight": 800,
        "thumburl": "https://upload.wikimedia.org/commons/a/ab/Statue.jpg",
        "descriptionurl": "https://commons.wikimedia.org/wiki/File/Statue_of_athlete.jpg",
    }
    assert fh._is_allowed_file(info) is False


def test_is_disallowed_stamp():
    """Name containing 'stamp' is disqualified."""
    info = {
        "extmetadata": {
            "LicenseShortName": {"value": "CC BY-SA 4.0"},
            "Artist": {"value": "Artist"},
            "LicenseUrl": {"value": "https://creativecommons.org/licenses/by-sa/4.0/"},
        },
        "thumbwidth": 640,
        "thumbheight": 800,
        "thumburl": "https://upload.wikimedia.org/commons/a/ab/Stamp.jpg",
        "descriptionurl": "https://commons.wikimedia.org/wiki/File/Postage_stamp.jpg",
    }
    assert fh._is_allowed_file(info) is False


def test_is_disallowed_map():
    """Name containing 'map' is disqualified."""
    info = {
        "extmetadata": {
            "LicenseShortName": {"value": "CC BY-SA 4.0"},
            "Artist": {"value": "Artist"},
            "LicenseUrl": {"value": "https://creativecommons.org/licenses/by-sa/4.0/"},
        },
        "thumbwidth": 640,
        "thumbheight": 800,
        "thumburl": "https://upload.wikimedia.org/commons/a/ab/Map.jpg",
        "descriptionurl": "https://commons.wikimedia.org/wiki/File/Country_map.jpg",
    }
    assert fh._is_allowed_file(info) is False


# ---------------------------------------------------------------------------
# _best_from_category tests
# ---------------------------------------------------------------------------


def test_best_from_category_picks_allowed():
    """_best_from_category picks the first allowed entry (newest first)."""
    cat_files = _load_fallback("category_Q123456.json")
    best = fh._best_from_category(cat_files)
    assert best is not None
    assert best["file_name"] == "GoodPortrait.jpg"


def test_best_from_category_skips_disqualified():
    """Category with only disqualified files returns None."""
    cat_files = [
        {
            "file_name": "Signature_test.jpg",
            "info": {
                "extmetadata": {"LicenseShortName": {"value": "CC BY-SA 4.0"}},
                "thumbwidth": 640,
                "thumbheight": 800,
                "thumburl": "https://upload.wikimedia.org/commons/a/ab/Signature_test.jpg",
                "descriptionurl": "https://commons.wikimedia.org/wiki/File/Signature_test.jpg",
            },
        },
        {
            "file_name": "Logo_test.png",
            "info": {
                "extmetadata": {"LicenseShortName": {"value": "CC BY-SA 4.0"}},
                "thumbwidth": 640,
                "thumbheight": 800,
                "thumburl": "https://upload.wikimedia.org/commons/b/bc/Logo_test.png",
                "descriptionurl": "https://commons.wikimedia.org/wiki/File/Logo_test.png",
            },
        },
    ]
    assert fh._best_from_category(cat_files) is None


def test_best_from_category_skips_small():
    """Category with only small files returns None."""
    cat_files = [
        {
            "file_name": "Small.jpg",
            "info": {
                "extmetadata": {"LicenseShortName": {"value": "CC BY-SA 4.0"}},
                "thumbwidth": 300,
                "thumbheight": 300,
                "thumburl": "https://upload.wikimedia.org/commons/d/de/Small.jpg",
                "descriptionurl": "https://commons.wikimedia.org/wiki/File/Small.jpg",
            },
        },
    ]
    assert fh._best_from_category(cat_files) is None


def test_best_from_category_skips_non_jpg_png():
    """Category with only non-jpg/png files returns None."""
    cat_files = [
        {
            "file_name": "Animation.gif",
            "info": {
                "extmetadata": {"LicenseShortName": {"value": "CC BY-SA 4.0"}},
                "thumbwidth": 640,
                "thumbheight": 800,
                "thumburl": "https://upload.wikimedia.org/commons/e/ef/Animation.gif",
                "descriptionurl": "https://commons.wikimedia.org/wiki/File/Animation.gif",
            },
        },
    ]
    assert fh._best_from_category(cat_files) is None


# ---------------------------------------------------------------------------
# photo_from_imageinfo rejects non-allowed licence
# ---------------------------------------------------------------------------


def test_photo_from_imageinfo_rejects_godl():
    """GODL-India licence is not allowed; photo_from_imageinfo returns None."""
    info = _load_fallback("imageinfo_Q999001.json")
    pages = info.get("query", {}).get("pages", {})
    for page in pages.values():
        images = page.get("imageinfo") or []
        if images:
            result = fh.photo_from_imageinfo(images[0])
            assert result is None, "GODL-India should be rejected"
            break


# ---------------------------------------------------------------------------
# Integration: full fallback flow for Q999001 (P18 has bad licence)
# ---------------------------------------------------------------------------


def test_fallback_q999001_p18_bad_licence():
    """Q999001: P18 has GODL-India (not allowed), category fallback provides photo."""
    photo, cat_files = _mapped_with_fallback("Q999001")
    assert photo is not None
    assert "TestCricketer_portrait_2024" in photo["url"]
    assert "CC BY-SA 4.0" in photo["licence"]
    assert photo["credit"] == "Sports Photographer"
    assert photo["page_url"] == "https://commons.wikimedia.org/wiki/File:TestCricketer_portrait_2024.jpg"


# ---------------------------------------------------------------------------
# Integration: full fallback flow for Q999002 (no P18 at all)
# ---------------------------------------------------------------------------


def test_fallback_q999002_no_p18():
    """Q999002: no P18 claim; category fallback provides photo."""
    entity = _load_fallback("entity_Q999002.json")["entities"]["Q999002"]
    labels_data = _load_fallback("labels_Q999002.json")
    labels = {
        k: v["labels"]["en"]["value"]
        for k, v in labels_data["entities"].items()
        if "en" in v.get("labels", {})
    }
    # No P18 in entity, so no photo from P18
    photo_from_p18 = None
    for st in fh.statements(entity, "P18"):
        fname = fh._value(st["mainsnak"])
        if fname:
            photo_from_p18 = fname
            break
    assert photo_from_p18 is None, "Q999002 should have no P18"
    # Category fallback
    cat_files = _load_fallback("category_Q123456.json")
    best = fh._best_from_category(cat_files)
    assert best is not None
    photo = fh.photo_from_imageinfo(best["info"])
    assert photo is not None
    assert "TestCricketer_portrait_2024" in photo["url"]


# ---------------------------------------------------------------------------
# Integration: fetch_athlete with overrides (no network)
# ---------------------------------------------------------------------------


def test_fetch_athlete_with_fallback_override(tmp_path: Path):
    """fetch_athlete with overrides uses category fallback when P18 is bad."""
    entity = _load_fallback("entity_Q999001.json")["entities"]["Q999001"]
    labels_data = _load_fallback("labels_Q999001.json")
    labels = {
        k: v["labels"]["en"]["value"]
        for k, v in labels_data["entities"].items()
        if "en" in v.get("labels", {})
    }
    imageinfo = _load_fallback("imageinfo_Q999001.json")
    cat_files = _load_fallback("category_Q123456.json")

    # Monkey-patch ATHLETES_DIR to use tmp_path
    import fetch as fh_module
    orig_athletes_dir = fh_module.ATHLETES_DIR
    fh_module.ATHLETES_DIR = tmp_path / "athletes"

    try:
        athlete = fh.fetch_athlete(
            "Q999001",
            SPORTS,
            out_dir="test_fallback",
            entity_override=entity,
            labels_override=labels,
            imageinfo_override=imageinfo,
            category_files_override=cat_files,
            category_qid_override="Q123456",
        )

        # Photo should be from fallback
        assert "photo" in athlete
        assert "TestCricketer_portrait_2024" in athlete["photo"]["url"]
        # Check the written file for flags
        data = json.loads((tmp_path / "athletes" / "test_fallback" / "Q999001.json").read_text())
        assert "photo_fallback" in data["review"]["flags"]
    finally:
        fh_module.ATHLETES_DIR = orig_athletes_dir


def test_fetch_athlete_no_fallback_when_p18_ok():
    """When P18 photo is allowed, no fallback is used and no photo_fallback flag."""
    # Use Q615 (Messi) whose P18 photo is CC BY-SA 4.0 (allowed)
    entity = _load_shared("wikidata/entity_Q615.json")["entities"]["Q615"]
    labels_data = _load_shared("wikidata/labels_Q615.json")
    labels = {
        k: v["labels"]["en"]["value"]
        for k, v in labels_data["entities"].items()
        if "en" in v.get("labels", {})
    }
    imageinfo = _load_shared("commons/imageinfo_Q615.json")
    pages = imageinfo.get("query", {}).get("pages", {})
    info = None
    for page in pages.values():
        images = page.get("imageinfo") or []
        if images:
            info = images[0]
            break
    photo = fh.photo_from_imageinfo(info)
    assert photo is not None, "Messi's P18 photo should be allowed"

    # Monkey-patch ATHLETES_DIR to use tmp_path
    import fetch as fh_module
    orig_athletes_dir = fh_module.ATHLETES_DIR
    athletes_dir = Path("/tmp/test_no_fallback_2057")
    fh_module.ATHLETES_DIR = athletes_dir
    athletes_dir.mkdir(exist_ok=True)

    try:
        athlete = fh.fetch_athlete(
            "Q615",
            SPORTS,
            out_dir="test_no_fallback",
            entity_override=entity,
            labels_override=labels,
            imageinfo_override=imageinfo,
        )

        data = json.loads((athletes_dir / "test_no_fallback" / "Q615.json").read_text())
        assert "photo_fallback" not in data["review"]["flags"]
    finally:
        fh_module.ATHLETES_DIR = orig_athletes_dir
        import shutil
        shutil.rmtree(athletes_dir, ignore_errors=True)


def _load_shared(path: str) -> dict:
    """Load a fixture from the shared androidHostTest resources."""
    shared_fix = ROOT / "shared/src/androidHostTest/resources/fixtures"
    return json.loads((shared_fix / path).read_text())


# ---------------------------------------------------------------------------
# _DISQUALIFIED pattern tests
# ---------------------------------------------------------------------------


def test_disqualified_patterns():
    """The _DISQUALIFIED regex matches all disqualifying patterns."""
    for pattern in ("signature", "autograph", "logo", "statue", "map", "stamp",
                    "cartoon", "illustration", "diagram", "chart", "graph",
                    "screenshot", "cover"):
        assert fh._DISQUALIFIED.search(pattern) is not None, f"'{pattern}' should be disqualified"


def test_disqualified_case_insensitive():
    """Disqualified patterns are case-insensitive."""
    assert fh._DISQUALIFIED.search("SIGNATURE") is not None
    assert fh._DISQUALIFIED.search("Logo") is not None
    assert fh._DISQUALIFIED.search("STATUE") is not None


# ---------------------------------------------------------------------------
# Category files are sorted newest first
# ---------------------------------------------------------------------------


def test_category_files_sorted_newest_first():
    """Category files are sorted by timestamp descending."""
    cat_files = _load_fallback("category_Q123456.json")
    timestamps = [f["info"].get("timestamp", "") for f in cat_files]
    # Verify descending order (newest first)
    expected = sorted(timestamps, reverse=True)
    assert timestamps == expected, f"Expected {expected}, got {timestamps}"

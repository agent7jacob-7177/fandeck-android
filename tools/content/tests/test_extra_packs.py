"""Extra packs (DATA_FORMAT sections 3 and 4a): validate.py and build_pack.py --register-extra.

Tests use only stdlib + pytest; no network.
"""
from __future__ import annotations

import copy
import json
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import build_pack as bp  # noqa: E402
import validate as v  # noqa: E402

ROOT = Path(__file__).resolve().parents[3]
FIXTURES = ROOT / "shared" / "src" / "androidHostTest" / "resources" / "fixtures"
WC_PACK = FIXTURES / "soccer" / "wc2026.json"
WC_INDEX = FIXTURES / "wc2026" / "index.json"


def _wc_pack() -> dict:
    return json.loads(WC_PACK.read_text(encoding="utf-8"))


def _wc_index() -> dict:
    return json.loads(WC_INDEX.read_text(encoding="utf-8"))


def _ref(**changes) -> dict:
    ref = {
        "sport": "soccer",
        "pack_id": "soccer-wc2026",
        "pack_version": 1,
        "count": 5,
        "path": "soccer/wc2026.json",
        "bundled": False,
        "title": "World Cup 2026",
    }
    ref.update(changes)
    return ref


def _index_with(*refs) -> dict:
    index = _wc_index()
    index["extra_packs"] = list(refs)
    return index


# ── The app's fixture pack ──────────────────────────────────────────────────


def test_fixture_extra_pack_passes_with_data_rules():
    pack = _wc_pack()
    assert len(pack["athletes"]) == 5
    assert all(a.get("team") for a in pack["athletes"])
    assert v._validate_pack(pack, "wc2026.json", extra=True) == []


def test_fixture_index_and_its_extra_pack_agree():
    assert v._validate_index(_wc_index(), "wc2026/index.json", FIXTURES) == []


def test_extra_pack_is_not_a_featured_pack():
    """The same file fails the featured rules: unreviewed athletes and fewer than 3 facts."""
    problems = v._validate_pack(_wc_pack(), "wc2026.json")
    assert any("reviewed must be true" in p for p in problems)
    assert any("at least 3 entries" in p for p in problems)


# ── Extra pack file rules ───────────────────────────────────────────────────


def test_unreviewed_athlete_must_be_checked_not_approved():
    pack = _wc_pack()
    unreviewed = next(a for a in pack["athletes"] if a["reviewed"] is False)
    unreviewed["review"]["status"] = "approved"
    problems = v._validate_pack(pack, "wc.json", extra=True)
    assert any("must be 'checked' when reviewed is false" in p for p in problems)


def test_reviewed_athlete_in_extra_pack_must_be_approved():
    pack = _wc_pack()
    reviewed = next(a for a in pack["athletes"] if a["reviewed"] is True)
    reviewed["review"]["status"] = "checked"
    problems = v._validate_pack(pack, "wc.json", extra=True)
    assert any("review.status must be 'approved'" in p for p in problems)


def test_extra_pack_athlete_needs_a_team():
    pack = _wc_pack()
    del pack["athletes"][0]["team"]
    problems = v._validate_pack(pack, "wc.json", extra=True)
    assert any("'team' in an extra pack" in p for p in problems)


@pytest.mark.parametrize("team", ["", "  ", 7, None])
def test_team_must_be_a_non_empty_string(team):
    pack = _wc_pack()
    pack["athletes"][0]["team"] = team
    problems = v._validate_pack(pack, "wc.json", extra=True)
    assert any("'team' must be a non-empty string" in p for p in problems)


@pytest.mark.parametrize("number", [0, 100, "10", True, 9.5])
def test_squad_number_must_be_1_to_99(number):
    pack = _wc_pack()
    pack["athletes"][0]["squad_number"] = number
    problems = v._validate_pack(pack, "wc.json", extra=True)
    assert any("squad_number" in p for p in problems)


def test_squad_number_is_optional():
    pack = _wc_pack()
    for athlete in pack["athletes"]:
        athlete.pop("squad_number", None)
    assert v._validate_pack(pack, "wc.json", extra=True) == []


@pytest.mark.parametrize("field", ["pack_id", "title"])
def test_extra_pack_needs_pack_id_and_title(field):
    pack = _wc_pack()
    del pack[field]
    problems = v._validate_pack(pack, "wc.json", extra=True)
    assert any(f"missing required field '{field}'" in p for p in problems)


@pytest.mark.parametrize("extra", [False, True])
def test_an_id_twice_in_one_pack_fails(extra):
    pack = _wc_pack()
    pack["athletes"].append(copy.deepcopy(pack["athletes"][1]))
    problems = v._validate_pack(pack, "wc.json", extra=extra)
    assert any("appears twice" in p for p in problems)


# ── Index rules ─────────────────────────────────────────────────────────────


def test_old_index_without_extra_packs_is_valid():
    index = json.loads((FIXTURES / "index.json").read_text(encoding="utf-8"))
    assert "extra_packs" not in index
    assert v._validate_index(index, "index.json", FIXTURES) == []


def test_published_index_is_valid():
    index = json.loads((ROOT / "content" / "v1" / "index.json").read_text(encoding="utf-8"))
    assert v._validate_index(index, "index.json", ROOT / "content" / "v1") == []


@pytest.mark.parametrize(
    ("changes", "message"),
    [
        ({"pack_id": "Soccer WC"}, "'pack_id' must match"),
        ({"pack_id": "../x"}, "'pack_id' must match"),
        ({"path": "../wc2026.json"}, "'path' must be"),
        ({"path": "/soccer/wc2026.json"}, "'path' must be"),
        ({"path": "soccer/pack.json"}, "'path' must be"),
        ({"path": "cricket/wc2026.json"}, "under its sport's directory"),
        ({"sport": "hockey"}, "not listed in sports"),
        ({"pack_version": 0}, "'pack_version' must be a positive integer"),
        ({"count": "5"}, "'count' must be a positive integer"),
        ({"bundled": "no"}, "'bundled' must be a boolean"),
        ({"title": ""}, "'title' must be a non-empty string"),
    ],
)
def test_bad_extra_pack_entry(changes, message):
    problems = v._validate_index(_index_with(_ref(**changes)), "index.json")
    assert any(message in p for p in problems), problems


def test_extra_pack_entry_listed_twice():
    problems = v._validate_index(_index_with(_ref(), _ref()), "index.json")
    assert any("listed twice" in p for p in problems)


def test_second_featured_entry_for_a_sport_fails():
    index = _wc_index()
    index["packs"].append(dict(index["packs"][0], path="soccer/wc2026.json"))
    problems = v._validate_index(index, "index.json")
    assert any("more than once (use extra_packs)" in p for p in problems)


@pytest.mark.parametrize(
    ("changes", "message"),
    [
        ({"count": 4}, "count is 4"),
        ({"pack_version": 2}, "'pack_version' is 2"),
        ({"title": "Euro 2028"}, "'title' is 'Euro 2028'"),
        ({"pack_id": "soccer-wc2030"}, "'pack_id' is 'soccer-wc2030'"),
        ({"path": "soccer/missing.json"}, "does not exist"),
    ],
)
def test_entry_and_file_must_agree(changes, message):
    problems = v._validate_index(_index_with(_ref(**changes)), "index.json", FIXTURES)
    assert any(message in p for p in problems), problems


def test_empty_extra_pack_fails(tmp_path):
    pack = _wc_pack()
    pack["athletes"] = []
    (tmp_path / "soccer").mkdir()
    (tmp_path / "soccer" / "wc2026.json").write_text(json.dumps(pack), encoding="utf-8")
    problems = v._validate_index(_index_with(_ref(count=1)), "index.json", tmp_path)
    assert any("must not be empty" in p for p in problems)


# ── build_pack.py --register-extra ──────────────────────────────────────────


@pytest.fixture()
def tmp_v1(tmp_path: Path, monkeypatch):
    v1 = tmp_path / "content" / "v1"
    (v1 / "soccer").mkdir(parents=True)
    index = json.loads((FIXTURES / "index.json").read_text(encoding="utf-8"))
    (v1 / "index.json").write_text(json.dumps(index), encoding="utf-8")
    pack = _wc_pack()
    for key in ("pack_id", "title", "pack_version"):
        del pack[key]
    (v1 / "soccer" / "wc2026.json").write_text(json.dumps(pack), encoding="utf-8")
    assets = tmp_path / "assets"
    monkeypatch.setattr(bp, "V1_DIR", v1)
    monkeypatch.setattr(bp, "INDEX_PATH", v1 / "index.json")
    monkeypatch.setattr(bp, "ASSETS_DIR", assets)
    monkeypatch.setattr(bp, "_run_validate", lambda: True)
    return {"v1": v1, "assets": assets}


def test_register_extra_pack_lists_it_at_version_1(tmp_v1):
    result = bp.register_extra_pack("soccer/wc2026.json", "soccer-wc2026", "World Cup 2026")
    assert result == {"pack_id": "soccer-wc2026", "pack_version": 1, "count": 5, "validate_ok": True}
    index = json.loads((tmp_v1["v1"] / "index.json").read_text(encoding="utf-8"))
    assert index["extra_packs"] == [_ref()]
    assert [p["path"] for p in index["packs"]] == ["soccer/pack.json"]
    pack = json.loads((tmp_v1["v1"] / "soccer" / "wc2026.json").read_text(encoding="utf-8"))
    assert (pack["pack_id"], pack["title"], pack["pack_version"]) == ("soccer-wc2026", "World Cup 2026", 1)
    assert v._validate_index(index, "index.json", tmp_v1["v1"]) == []


def test_register_extra_pack_copies_the_index_but_never_the_pack(tmp_v1):
    bp.register_extra_pack("soccer/wc2026.json", "soccer-wc2026", "World Cup 2026")
    assert (tmp_v1["assets"] / "index.json").read_text(encoding="utf-8") == (
        tmp_v1["v1"] / "index.json"
    ).read_text(encoding="utf-8")
    assert not (tmp_v1["assets"] / "soccer" / "wc2026.json").exists()


def test_register_extra_pack_again_bumps_only_its_version(tmp_v1):
    bp.register_extra_pack("soccer/wc2026.json", "soccer-wc2026", "World Cup 2026")
    result = bp.register_extra_pack("soccer/wc2026.json", "soccer-wc2026", "World Cup 2026")
    assert result["pack_version"] == 2
    index = json.loads((tmp_v1["v1"] / "index.json").read_text(encoding="utf-8"))
    assert index["extra_packs"][0]["pack_version"] == 2
    assert index["packs"][0]["pack_version"] == 1


def test_register_extra_pack_refuses_a_moved_path(tmp_v1):
    bp.register_extra_pack("soccer/wc2026.json", "soccer-wc2026", "World Cup 2026")
    (tmp_v1["v1"] / "soccer" / "other.json").write_text(
        (tmp_v1["v1"] / "soccer" / "wc2026.json").read_text(encoding="utf-8"), encoding="utf-8"
    )
    with pytest.raises(ValueError):
        bp.register_extra_pack("soccer/other.json", "soccer-wc2026", "World Cup 2026")


def test_register_extra_pack_refuses_an_empty_pack(tmp_v1):
    path = tmp_v1["v1"] / "soccer" / "wc2026.json"
    pack = json.loads(path.read_text(encoding="utf-8"))
    pack["athletes"] = []
    path.write_text(json.dumps(pack), encoding="utf-8")
    with pytest.raises(ValueError):
        bp.register_extra_pack("soccer/wc2026.json", "soccer-wc2026", "World Cup 2026")


def test_partial_dates_follow_the_app_parser():
    """A season ("2022-23") or a padded-less month made the whole extra pack unreadable in the app (task 538)."""
    import validate

    assert validate._ok_date("2015")
    assert validate._ok_date("2015-06")
    assert validate._ok_date("2015-06-30")
    assert not validate._ok_date("2022-23")
    assert not validate._ok_date("2015-6")
    assert not validate._ok_date("2015-02-30")


# ── Club decks (task 819) ───────────────────────────────────────────────────


def test_register_club_deck_lists_each_club_once_and_replaces(tmp_path, monkeypatch):
    lists = tmp_path / "content" / "lists"
    lists.mkdir(parents=True)
    (lists / "clubs.csv").write_text("team\nArsenal\nCeltic\nArsenal\n", encoding="utf-8")
    index_path = tmp_path / "index.json"
    index_path.write_text(json.dumps(_wc_index()), encoding="utf-8")
    monkeypatch.setattr(bp, "BASE", tmp_path)
    monkeypatch.setattr(bp, "INDEX_PATH", index_path)
    monkeypatch.setattr(bp, "ASSETS_DIR", tmp_path / "assets")

    for title in ("Old title", "Champions League"):
        bp.register_club_deck("soccer-ucl", title, "clubs.csv", "soccer")

    decks = json.loads(index_path.read_text(encoding="utf-8"))["club_decks"]
    assert decks == [{"deck_id": "soccer-ucl", "sport": "soccer", "title": "Champions League",
                      "clubs": ["Arsenal", "Celtic"]}]
    assert (tmp_path / "assets" / "index.json").read_text() == index_path.read_text()
    with pytest.raises(ValueError):
        bp.register_club_deck("soccer-wc2026", "Taken", "clubs.csv", "soccer")
    with pytest.raises(ValueError):
        bp.register_club_deck("soccer-ucl", "Unknown sport", "clubs.csv", "chess")

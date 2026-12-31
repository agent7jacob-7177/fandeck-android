import csv
import json
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import build_pack as bp  # noqa: E402
import rebuild_extras  # noqa: E402
import signatures  # noqa: E402
import validate  # noqa: E402

COLUMNS = ["qid", "name", "kind", "words", "note", "style", "sound_idea", "source_url", "source_quote",
           "second_url", "confidence", "approved", "sound"]
URL = "https://example.org/article"
SIGNATURE = {"words": "SIUUU!", "note": "His shout after a goal", "style": "shout", "sound": "crowd_siuuu",
             "source_url": URL}


def row(**changes):
    return dict({"qid": "Q1", "name": "A", "kind": "shout", "approved": "yes"}, **SIGNATURE) | changes


def write_csv(directory, rows, columns=COLUMNS, sport="soccer"):
    directory.mkdir(parents=True, exist_ok=True)
    with open(directory / f"{sport}.csv", "w", newline="", encoding="utf-8") as f:
        writer = csv.DictWriter(f, columns, extrasaction="ignore")
        writer.writeheader()
        writer.writerows(rows)


def put(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data), encoding="utf-8")


def get(path):
    return json.loads(path.read_text(encoding="utf-8"))


@pytest.fixture
def content(tmp_path):
    """A featured, an extra and a sport pack that hold player Q1; the last is another sport."""
    v1 = tmp_path / "content" / "v1"
    athlete = {"id": "Q1", "name": "A", "sport": "soccer", "sources": []}
    other = {"id": "Q2", "name": "B", "sport": "soccer", "sources": []}
    put(v1 / "index.json", {
        "packs": [{"sport": "soccer", "pack_version": 3, "path": "soccer/pack.json"}],
        "extra_packs": [{"sport": "soccer", "pack_id": "x", "pack_version": 1, "path": "soccer/x.json"}],
        "sport_packs": [{"sport": "cricket", "pack_id": "c", "pack_version": 1, "path": "cricket/stars.json"}],
    })
    put(v1 / "soccer" / "pack.json", {"pack_version": 3, "athletes": [athlete, other]})
    put(v1 / "soccer" / "x.json", {"pack_version": 1, "athletes": [athlete]})
    put(v1 / "cricket" / "stars.json", {"pack_version": 1, "athletes": [dict(athlete, sport="cricket")]})
    return tmp_path


def sync(root, **kwargs):
    return signatures.sync(root / "content" / "v1", root / "assets", root / "content" / "signatures", **kwargs)


def test_an_approved_row_goes_into_every_pack_of_the_player(content):
    write_csv(content / "content" / "signatures", [row()])
    assert sync(content) == ["soccer/pack.json", "soccer/x.json"]
    v1 = content / "content" / "v1"
    for path, version in (("soccer/pack.json", 4), ("soccer/x.json", 2)):
        pack = get(v1 / path)
        assert pack["pack_version"] == version
        assert pack["athletes"][0]["signature"] == SIGNATURE
        assert pack["athletes"][0]["sources"] == [URL]
    assert "signature" not in get(v1 / "soccer" / "pack.json")["athletes"][1]
    assert get(content / "assets" / "soccer" / "pack.json") == get(v1 / "soccer" / "pack.json")
    assert not (content / "assets" / "soccer" / "x.json").exists()
    assert [p["pack_version"] for p in get(content / "assets" / "index.json")["extra_packs"]] == [2]
    assert sync(content) == []


@pytest.mark.parametrize("changes", [{"approved": ""}, {"approved": "no"}, {"kind": "none"}])
def test_other_rows_write_nothing(content, changes):
    write_csv(content / "content" / "signatures", [row(**changes)])
    assert sync(content) == []


def test_no_file_or_no_approved_column_approves_nothing(content):
    assert sync(content) == []
    write_csv(content / "content" / "signatures", [row()], [c for c in COLUMNS if c not in ("approved", "sound")])
    assert sync(content) == []


def test_a_row_no_longer_approved_is_removed(content):
    directory = content / "content" / "signatures"
    write_csv(directory, [row()])
    sync(content)
    write_csv(directory, [row(approved="")])
    assert sync(content) == ["soccer/pack.json", "soccer/x.json"]
    assert "signature" not in get(content / "content" / "v1" / "soccer" / "x.json")["athletes"][0]


def test_an_empty_sound_is_left_out(content):
    write_csv(content / "content" / "signatures", [row(sound="")])
    assert "sound" not in signatures.load("soccer", content / "content" / "signatures")["Q1"]


@pytest.mark.parametrize("changes, message", [
    ({"words": ""}, "words"), ({"words": "a" * 17}, "words"), ({"note": ""}, "note"), ({"note": "a" * 41}, "note"),
    ({"note": "two\nlines"}, "one line"), ({"note": "Stop."}, "full stop"), ({"style": "spin"}, "style"),
    ({"style": ""}, "style"), ({"source_url": "http://example.org"}, "https"), ({"source_url": ""}, "https"),
    ({"sound": "Crowd"}, "lower case"), ({"sound": "no_such_sound"}, "no file"), ({"qid": ""}, "QID"),
])
def test_a_wrong_approved_row_stops_the_run_before_any_write(content, changes, message):
    write_csv(content / "content" / "signatures", [row(**changes)])
    with pytest.raises(ValueError, match=message):
        sync(content)
    assert get(content / "content" / "v1" / "soccer" / "pack.json")["pack_version"] == 3


def test_two_approved_rows_for_a_player_are_refused(content):
    write_csv(content / "content" / "signatures", [row(), row()])
    with pytest.raises(ValueError, match="two approved rows"):
        sync(content)


def athlete_problems(**athlete):
    base = {"id": "Q1", "name": "A", "sport": "soccer", "reviewed": True, "countries": [], "positions": [],
            "teams": [], "awards": [], "links": {}, "sources": [URL]}
    return [p for p in validate._validate_athlete(base | athlete, "x") if "signature" in p]


def test_validate_checks_the_athlete_signature():
    assert athlete_problems(signature=SIGNATURE) == []
    assert athlete_problems(signature=None) == []
    assert "not in sources" in athlete_problems(signature=SIGNATURE, sources=[])[0]
    assert "not in sources" in athlete_problems(signature=SIGNATURE, sources=["https://other.org"])[0]
    assert "no file" in athlete_problems(signature=SIGNATURE | {"sound": "nope"})[0]
    assert "object" in athlete_problems(signature="SIUUU")[0]
    assert "known field" in athlete_problems(signature=SIGNATURE | {"extra": 1})[0]


def test_validate_checks_that_a_player_has_one_signature_and_the_rows(content):
    v1 = content / "content" / "v1"
    assert validate._signature_problems(v1) == []
    pack = get(v1 / "soccer" / "x.json")
    pack["athletes"][0]["signature"] = SIGNATURE
    put(v1 / "soccer" / "x.json", pack)
    assert "differs" in validate._signature_problems(v1)[0]
    write_csv(content / "content" / "signatures", [row(style="spin")])
    assert any("style" in p for p in validate._signature_problems(v1))


def test_rebuild_extras_copies_the_signature(content, monkeypatch):
    v1 = content / "content" / "v1"
    monkeypatch.setattr(rebuild_extras, "V1_DIR", v1)
    monkeypatch.setattr(rebuild_extras, "INDEX_PATH", v1 / "index.json")
    monkeypatch.setattr(rebuild_extras, "ASSETS_DIR", content / "assets")
    monkeypatch.setattr(rebuild_extras, "load_drafts", lambda sport: {})
    monkeypatch.setattr(rebuild_extras, "load_wc_drafts", dict)
    write_csv(content / "content" / "signatures", [row()])
    write_csv(content / "content" / "signatures", [row()], sport="cricket")
    assert rebuild_extras.main([]) == 0
    for path in ("soccer/x.json", "cricket/stars.json"):
        assert get(v1 / path)["athletes"][0]["signature"] == SIGNATURE


def test_a_rebuild_from_the_drafts_keeps_the_signature(content, monkeypatch):
    """The daily refresh rebuilds packs from drafts, which never hold a signature."""
    v1 = content / "content" / "v1"
    monkeypatch.setattr(bp, "BASE", content)
    monkeypatch.setattr(bp, "V1_DIR", v1)
    monkeypatch.setattr(bp, "INDEX_PATH", v1 / "index.json")
    monkeypatch.setattr(bp, "ASSETS_DIR", content / "assets")
    monkeypatch.setattr(bp, "ATHLETES_DIR", content / "content" / "athletes")
    monkeypatch.setattr(bp, "REVIEW_DIR", content / "content" / "review")
    monkeypatch.setattr(bp, "_run_validate", lambda: True)
    draft = {"id": "Q1", "name": "A", "sport": "soccer", "reviewed": True, "countries": [], "positions": [],
             "teams": [], "awards": [], "facts": [], "events": [], "links": {}, "sources": [],
             "review": {"status": "approved"}}
    put(content / "content" / "athletes" / "soccer" / "Q1.json", draft)
    write_csv(content / "content" / "signatures", [row()])
    for _ in range(2):
        bp.build_pack("soccer")
        for path in ("soccer/pack.json", "soccer/x.json"):
            assert get(v1 / path)["athletes"][0]["signature"] == SIGNATURE
    assert get(content / "assets" / "soccer" / "pack.json")["athletes"][0]["signature"] == SIGNATURE
    assert "signature" not in get(content / "content" / "athletes" / "soccer" / "Q1.json")

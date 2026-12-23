"""Photos chosen by hand (content/photos/chosen.json): used first, and only for the athlete they name."""
import json

import fetch as fh


def test_chosen_photo_is_read_by_qid(tmp_path, monkeypatch):
    monkeypatch.setattr(fh, "BASE", tmp_path)
    assert fh.chosen_photo("Q1") is None
    folder = tmp_path / "content" / "photos"
    folder.mkdir(parents=True)
    (folder / "chosen.json").write_text(json.dumps({"Q1": {"name": "A", "file": "A at work.jpg"}}), encoding="utf-8")
    assert fh.chosen_photo("Q1") == "A at work.jpg"
    assert fh.chosen_photo("Q2") is None


def test_every_choice_names_a_player_and_a_picture():
    choices = json.loads((fh.BASE / "content" / "photos" / "chosen.json").read_text(encoding="utf-8"))
    for qid, choice in choices.items():
        assert qid[1:].isdigit() and choice["name"]
        assert choice["file"] is None or choice["file"].lower().endswith((".jpg", ".jpeg", ".png"))


def test_name_and_country_of_the_approved_list_win(monkeypatch, tmp_path):
    entity = {"id": "Q1", "labels": {"en": {"value": "Andy Example Bartoli"}}, "claims": {}, "sitelinks": {}}
    written = {}
    monkeypatch.setattr(fh, "fetch_entity", lambda qid: entity)
    monkeypatch.setattr(fh, "fetch_labels", lambda refs: {})
    monkeypatch.setattr(fh, "write_athlete", lambda a, flags, out, qid: written.update(a, flags=flags))
    sports = [{"id": "tennis", "wikidata_sport_qids": [], "team_stat_keys": []}]
    fh.fetch_athlete("Q1", sports, "tennis", "tennis", {"name": "Andy Example", "country": "United States", "position": "two-way player"})
    assert written["name"] == "Andy Example" and written["countries"] == ["United States"]
    assert written["positions"] == ["two-way player"]
    assert any("Bartoli" in f for f in written["flags"])


def test_chosen_focus_is_read_and_copied_to_the_photo(tmp_path, monkeypatch):
    monkeypatch.setattr(fh, "BASE", tmp_path)
    monkeypatch.setattr(fh, "CACHE_DIR", tmp_path / "cache")
    monkeypatch.setattr(fh, "ATHLETES_DIR", tmp_path / "athletes")
    folder = tmp_path / "content" / "photos"
    folder.mkdir(parents=True)
    (folder / "chosen.json").write_text(
        json.dumps({"Q1": {"name": "A", "file": "A.jpg", "focus": {"x": 0.4, "y": 0.25}}, "Q2": {"name": "B", "file": "B.jpg"}}),
        encoding="utf-8",
    )
    assert fh.chosen_focus("Q1") == {"x": 0.4, "y": 0.25}
    assert fh.chosen_focus("Q2") is None
    entity = {"id": "Q1", "labels": {"en": {"value": "A"}}, "claims": {}}
    info = {
        "query": {
            "pages": {
                "1": {
                    "imageinfo": [
                        {
                            "url": "https://upload.wikimedia.org/a.jpg",
                            "descriptionurl": "https://commons.wikimedia.org/wiki/File:A.jpg",
                            "extmetadata": {"Artist": {"value": "Jo"}, "LicenseShortName": {"value": "CC BY 4.0"}},
                        }
                    ]
                }
            }
        }
    }
    monkeypatch.setattr(fh, "fetch_entity", lambda q: entity)
    monkeypatch.setattr(fh, "fetch_labels", lambda ids: {})
    monkeypatch.setattr(fh, "fetch_imageinfo", lambda name: info)
    athlete = fh.fetch_athlete("Q1", [], sport="cricket")
    assert athlete["photo"]["focus"] == {"x": 0.4, "y": 0.25}


def test_every_chosen_focus_is_inside_the_picture():
    choices = json.loads((fh.BASE / "content" / "photos" / "chosen.json").read_text(encoding="utf-8"))
    for choice in choices.values():
        if "focus" in choice:
            assert set(choice["focus"]) == {"x", "y"}
            assert all(0 <= v <= 1 for v in choice["focus"].values())


def test_null_file_means_no_photo(tmp_path, monkeypatch):
    monkeypatch.setattr(fh, "BASE", tmp_path)
    folder = tmp_path / "content" / "photos"
    folder.mkdir(parents=True)
    (folder / "chosen.json").write_text(json.dumps({"Q1": {"name": "A", "file": None}, "Q2": {"name": "B", "file": "B.jpg"}}))
    assert fh.no_photo("Q1") and not fh.no_photo("Q2") and not fh.no_photo("Q3")

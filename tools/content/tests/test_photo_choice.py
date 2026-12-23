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
        assert choice["file"].lower().endswith((".jpg", ".jpeg", ".png"))


def test_name_and_country_of_the_approved_list_win(monkeypatch, tmp_path):
    entity = {"id": "Q1", "labels": {"en": {"value": "Andy Example Bartoli"}}, "claims": {}, "sitelinks": {}}
    written = {}
    monkeypatch.setattr(fh, "fetch_entity", lambda qid: entity)
    monkeypatch.setattr(fh, "fetch_labels", lambda refs: {})
    monkeypatch.setattr(fh, "write_athlete", lambda a, flags, out, qid: written.update(a, flags=flags))
    sports = [{"id": "tennis", "wikidata_sport_qids": [], "team_stat_keys": []}]
    fh.fetch_athlete("Q1", sports, "tennis", "tennis", {"name": "Andy Example", "country": "United States"})
    assert written["name"] == "Andy Example" and written["countries"] == ["United States"]
    assert any("Bartoli" in f for f in written["flags"])

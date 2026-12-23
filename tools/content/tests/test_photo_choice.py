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

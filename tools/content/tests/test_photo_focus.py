"""photo_focus.py with a stub detector: no OpenCV, no network."""
import json
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import photo_focus as pf  # noqa: E402

PHOTO = {"url": "https://upload.wikimedia.org/a.jpg", "page_url": "p", "credit": "c", "licence": "CC BY 4.0"}


def _write(folder, qid, photo):
    athlete = {"id": qid, "name": f"N {qid}", "photo": photo}
    (folder / f"{qid}.json").write_text(json.dumps(athlete), encoding="utf-8")


def _read(folder, qid):
    return json.loads((folder / f"{qid}.json").read_text(encoding="utf-8"))


def test_one_face_sets_the_centre_as_a_fraction(tmp_path):
    _write(tmp_path, "Q1", dict(PHOTO))
    filled, check = pf.run("cricket", tmp_path, lambda b: (200, 400, [(50, 40, 100, 80)]), lambda u: b"")
    assert filled == ["Q1"] and check == []
    assert _read(tmp_path, "Q1")["photo"]["focus"] == {"x": 0.5, "y": 0.2}


def test_no_face_or_several_leave_focus_out_and_are_listed(tmp_path):
    _write(tmp_path, "Q1", dict(PHOTO))
    _write(tmp_path, "Q2", dict(PHOTO))
    faces = {"Q1": [], "Q2": [(0, 0, 10, 10), (50, 50, 10, 10)]}
    order = iter(["Q1", "Q2"])
    filled, check = pf.run("tennis", tmp_path, lambda b: (100, 100, faces[next(order)]), lambda u: b"")
    assert filled == []
    assert "no face" in check[0] and "2 faces" in check[1]
    assert "focus" not in _read(tmp_path, "Q1")["photo"] and "focus" not in _read(tmp_path, "Q2")["photo"]


def test_a_focus_already_set_is_never_overwritten(tmp_path):
    _write(tmp_path, "Q1", {**PHOTO, "focus": {"x": 0.1, "y": 0.9}})
    called = []
    filled, check = pf.run("cricket", tmp_path, lambda b: called.append(1) or (100, 100, [(0, 0, 10, 10)]), lambda u: b"")
    assert filled == [] and check == [] and not called
    assert _read(tmp_path, "Q1")["photo"]["focus"] == {"x": 0.1, "y": 0.9}


def test_dry_run_and_no_photo_change_nothing(tmp_path):
    _write(tmp_path, "Q1", dict(PHOTO))
    _write(tmp_path, "Q2", None)
    filled, _ = pf.run("cricket", tmp_path, lambda b: (100, 100, [(0, 0, 10, 10)]), lambda u: b"", dry_run=True)
    assert filled == ["Q1"]
    assert "focus" not in _read(tmp_path, "Q1")["photo"]


def test_a_failed_download_is_listed_not_fatal(tmp_path):
    _write(tmp_path, "Q1", dict(PHOTO))

    def boom(url):
        raise OSError("404")

    _, check = pf.run("cricket", tmp_path, lambda b: (1, 1, []), boom)
    assert "404" in check[0]


def test_soccer_is_refused(tmp_path, capsys):
    with pytest.raises(ValueError):
        pf.run("soccer", tmp_path, lambda b: (1, 1, []))
    assert pf.main(["soccer"]) == 1
    assert "soccer" in capsys.readouterr().err


def test_missing_detector_says_so(monkeypatch, capsys):
    monkeypatch.setitem(sys.modules, "cv2", None)  # makes `import cv2` fail
    assert pf.main(["cricket"]) == 1
    assert "OpenCV" in capsys.readouterr().err


def test_the_face_clearly_in_front_counts():
    crowd = [(10, 10, 10, 10), (40, 20, 40, 40), (90, 10, 12, 12)]
    assert pf.focus_of(100, 100, crowd) == {"x": 0.6, "y": 0.4}
    assert pf.focus_of(100, 100, [(0, 0, 30, 30), (50, 0, 28, 28)]) is None

"""Offline tests for tools/content/league_squads.py (a generated list, a recorded-shape API reply)."""
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import league_squads as ls  # noqa: E402
import wc2026_squads as wc  # noqa: E402

FIXTURE = Path(__file__).resolve().parent / "fixtures" / "league_entities_sample.json"


def _row(n, club="Atlantis FC", **changes):
    row = dict.fromkeys(wc.COLUMNS, "")
    row.update(qid=f"Q{n}", name=f"Player {n}", team=club, club=club, enwiki=f"Player {n}")
    row.update(changes)
    return row


def _squad(first, size=18, club="Atlantis FC"):
    return [_row(n, club) for n in range(first, first + size)]


def test_a_good_list_passes():
    rows = _squad(1) + _squad(100, 40, "Lemuria FC")
    rows[0]["note"] = "wc2026"
    assert ls.check_rows(rows, 2, {"Q1"}) == ([], [])


def test_club_count_squad_size_and_duplicates():
    rows = _squad(1, 17) + _squad(100, 41, "Lemuria FC")
    rows[1]["qid"] = "Q1"
    errors, _ = ls.check_rows(rows, 3, set())
    assert "2 clubs, expected 3" in errors
    assert "Atlantis FC: 17 players, expected 18-40" in errors
    assert "Lemuria FC: 41 players, expected 18-40" in errors
    assert any(e.startswith("duplicate QID Q1") for e in errors)


def test_unresolved_names_are_listed():
    rows = _squad(1)
    rows[3]["qid"] = ""
    errors, unresolved = ls.check_rows(rows, 1, set())
    assert unresolved == ["Atlantis FC: Player 4 [[Player 4]]"]
    assert "1 unresolved name(s)" in errors


def test_note_club_and_ucl_membership():
    rows = _squad(1)
    rows[0]["note"] = "wc2026"
    rows[2]["club"] = "Elsewhere"
    errors, _ = ls.check_rows(rows, None, {"Q2"}, allowed_clubs={"Lemuria FC"})
    assert sum("wc2026.csv" in e for e in errors) == 2
    assert any("same club name" in e for e in errors)
    assert "Atlantis FC: not in ucl2026_clubs.csv" in errors


def test_entities_must_be_human_footballers():
    reply = json.loads(FIXTURE.read_text(encoding="utf-8"))
    entities = wc.fetch_entities(["Q1", "Q2"], get=lambda url, params: reply)
    errors = wc.check_entities([_row(1), _row(2)], entities)
    assert len(errors) == 1 and "Q2" in errors[0] and "footballer" in errors[0]


def test_main_reads_the_leagues_file(tmp_path, monkeypatch, capsys):
    monkeypatch.setattr(ls, "LISTS_DIR", tmp_path)
    assert ls.main(["--league", "epl", "--offline"]) == 1
    wc.write_list(_squad(1), tmp_path / "epl.csv")
    assert ls.main(["--league", "epl", "--clubs", "1", "--offline"]) == 0
    assert ls.main(["--league", "epl", "--offline"]) == 1
    assert "1 clubs, expected 20" in capsys.readouterr().out

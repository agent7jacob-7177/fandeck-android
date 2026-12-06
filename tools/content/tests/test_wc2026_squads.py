"""Offline tests for tools/content/wc2026_squads.py (fixture wikitext, fake API, no network)."""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import wc2026_squads as wc  # noqa: E402

FIXTURE = Path(__file__).resolve().parent / "fixtures" / "wc2026_squads_sample.wikitext"


def _rows():
    return wc.parse_squads(FIXTURE.read_text(encoding="utf-8"))


def _with_qids(rows):
    for i, r in enumerate(rows, start=1):
        r["qid"] = f"Q{i}"
    return rows


def test_parse_teams_players_and_fields():
    rows = _rows()
    assert [r["team"] for r in rows] == ["Atlantis"] * 3 + ["Lemuria"] * 2
    cy = rows[1]
    assert list(cy) == wc.COLUMNS
    assert cy["name"] == "Cy New"
    assert cy["squad_number"] == "7"
    assert cy["position"] == "DF"
    assert cy["club"] == "Wolverhampton Wanderers"
    assert cy["enwiki"] == "Cy New"
    assert (cy["group"], cy["gender"]) == ("current", "male")
    dee = rows[2]
    assert dee["name"] == "Dee Fresh"
    assert dee["enwiki"] == "Dee Fresh (footballer, born 2001)"


def test_replacements_paired_in_order_with_respectively():
    rows = _rows()
    notes = {r["name"]: r["note"] for r in rows}
    assert notes["Cy New"] == "replacement for Ann Gone (withdrew injured)"
    assert notes["Dee Fresh"] == "replacement for Bob Out (withdrew injured)"
    assert notes["Al Keeper"] == ""


def test_check_rows_counts_and_notes():
    rows = _with_qids(_rows())
    errors, notes = wc.check_rows(rows, expected_teams=2, squad_size=3)
    assert errors == []
    assert "Lemuria: 2 players (normally 3)" in notes
    assert any("Cy New" in n and "Ann Gone" in n for n in notes)


def test_check_rows_flags_missing_duplicate_and_team_count():
    rows = _with_qids(_rows())
    rows[0]["qid"] = ""
    rows[4]["qid"] = rows[3]["qid"]
    rows[3]["squad_number"] = rows[4]["squad_number"]
    errors, _ = wc.check_rows(rows, expected_teams=48, squad_size=3)
    text = "\n".join(errors)
    assert "2 teams, expected 48" in text
    assert "Al Keeper" in text and "missing or malformed QID" in text
    assert "duplicate QID Q4" in text
    assert "Lemuria: duplicate squad numbers" in text


def test_check_entities():
    rows = _with_qids(_rows())[:3]
    ok = {"P31": ["Q5"], "P106": ["Q937857"], "P641": [], "enwiki": "x"}
    entities = {
        "Q1": ok,
        "Q2": {"P31": ["Q4167410"], "P106": [], "P641": [], "enwiki": "x"},  # disambiguation page
    }
    errors = wc.check_entities(rows, entities)
    assert len([e for e in errors if "Q1)" in e]) == 0
    assert any("Q2)" in e and "lacks Q5" in e for e in errors)
    assert any("Q2)" in e and "no footballer" in e for e in errors)
    assert any("Q3)" in e and "not found" in e for e in errors)


def test_resolve_titles_batches_and_follows_redirects():
    calls = []

    def fake_get(url, params):
        titles = params["titles"].split("|")
        calls.append(len(titles))
        pages = [{"title": t, "pageprops": {"wikibase_item": f"Q{100 + int(t[1:])}"}} for t in titles if t != "P0"]
        pages.append({"title": "Target", "pageprops": {"wikibase_item": "Q7"}})
        return {"query": {"redirects": [{"from": "P0", "to": "Target"}], "pages": pages}}

    titles = [f"P{i}" for i in range(60)]
    out = wc.resolve_titles(titles + ["P1"], get=fake_get)
    assert calls == [50, 10]
    assert out["P0"] == "Q7"
    assert out["P59"] == "Q159"
    assert len(out) == 60


def test_fetch_entities_batches_and_drops_deprecated():
    calls = []

    def fake_get(url, params):
        ids = params["ids"].split("|")
        calls.append(len(ids))
        claim = {"mainsnak": {"datavalue": {"value": {"id": "Q5"}}}, "rank": "normal"}
        dep = {"mainsnak": {"datavalue": {"value": {"id": "Q937857"}}}, "rank": "deprecated"}
        return {"entities": {q: {"claims": {"P31": [claim], "P106": [dep]},
                                 "sitelinks": {"enwiki": {"title": q}}} for q in ids}}

    out = wc.fetch_entities([f"Q{i}" for i in range(1, 61)], get=fake_get)
    assert calls == [50, 10]
    assert out["Q60"] == {"P31": ["Q5"], "P106": [], "P641": [], "enwiki": "Q60"}


def test_committed_list_passes_offline_checks():
    rows = wc.read_list()
    errors, _ = wc.check_rows(rows)
    assert errors == []
    assert len(rows) == 48 * 26

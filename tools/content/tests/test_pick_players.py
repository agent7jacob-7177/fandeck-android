import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import pick_players as pp  # noqa: E402


def row(qid, title, **more):
    return {"p": {"value": f"http://www.wikidata.org/entity/{qid}"},
            "a": {"value": f"https://en.wikipedia.org/wiki/{title}"}} | {k: {"value": v} for k, v in more.items()}


def test_candidates_are_one_per_person_with_decoded_titles():
    got = pp.parse_candidates([
        row("Q1", "Iga_%C5%9Awi%C4%85tek", g="http://www.wikidata.org/entity/Q6581072", dob="2001-05-31T00:00:00Z"),
        row("Q1", "Iga_%C5%9Awi%C4%85tek", dob="2001-01-01T00:00:00Z"),
        row("Q2", "X", dod="2000-01-01T00:00:00Z")])
    assert got["Q1"] == {"qid": "Q1", "enwiki": "Iga Świątek", "gender": "female", "born": "2001", "died": ""}
    assert got["Q2"]["died"] == "yes" and got["Q2"]["gender"] == ""


def test_most_viewed_first_and_names_without_disambiguation():
    got = pp.ranked([{"qid": "Q1", "enwiki": "Josh Allen (quarterback)", "views": 5}, {"qid": "Q2", "enwiki": "B", "views": 9}])
    assert [(p["rank"], p["name"]) for p in got] == [(1, "B"), (2, "Josh Allen")]


def test_an_article_without_views_counts_zero(monkeypatch):
    monkeypatch.setattr(pp, "_get", lambda *a: None)
    assert pp.views("Nobody", "2025-12", "2026-11") == 0

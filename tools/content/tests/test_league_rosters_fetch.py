"""Offline tests for tools/content/league_rosters_fetch.py, against small trimmed fixtures."""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import league_rosters_fetch as lr  # noqa: E402
import wc2026_squads as wc  # noqa: E402

FIX = Path(__file__).resolve().parent / "fixtures"


def _read(name):
    return (FIX / name).read_text(encoding="utf-8")


def test_current_roster_only_with_links_numbers_and_positions():
    rows = lr.parse_squad(_read("club_squad_sample.wikitext"))
    assert [r["name"] for r in rows] == ["Gonzalo Luján", "Miguel Gutiérrez", "Diego Luna", "Brian White",
                                         "Jason Shokalook", "Player Six"]
    assert rows[1]["enwiki"] == "Miguel Gutiérrez (footballer, born 2001)"
    assert rows[2]["enwiki"] == "Diego Luna (soccer, born 2003)"  # {{sortname|..|..|Article}}
    assert rows[3]["enwiki"] == "Brian White (soccer)"  # {{sortname|..|..|link=Article}}
    assert rows[4]["enwiki"] == ""  # nolink
    assert [r["squad_number"] for r in rows] == ["1", "2", "3", "4", "5", "6"]
    assert [r["position"] for r in rows] == ["GK", "DF", "MF", "FW", "FW", "DF"]


def test_loan_list_after_a_bold_heading_is_skipped():
    rows = lr.parse_squad(_read("club_squad_loan_block.wikitext"))
    assert [r["name"] for r in rows] == ["Kept One"]


def test_roster_transcluded_from_the_season_article_with_a_stale_heading():
    fetched = []

    def fetch(title):
        fetched.append(title)
        return _read("club_squad_season_article.wikitext")

    rows = lr.parse_squad(_read("club_squad_section_transclusion.wikitext"), fetch)
    assert fetched == ["2026 Sample FC season"]
    assert [r["name"] for r in rows] == ["Geiner Martínez", "Jovan Lukić"]


def test_club_table_takes_the_first_table_with_the_expected_clubs():
    html = _read("league_table_sample.html")
    assert lr.club_table(html, 3) == [("Arsenal F.C.", "Arsenal"),
                                      ("Brighton & Hove Albion F.C.", "Brighton & Hove Albion"),
                                      ("Atlético Madrid", "Atlético Madrid")]
    assert lr.club_table(html, 5) == []


def test_ucl_table_pairs_each_club_with_its_association():
    rows = lr.ucl_table(_read("league_table_sample.html"), 2)
    assert rows == [{"article": "Paris Saint-Germain FC", "label": "Paris Saint-Germain",
                     "assoc": "French Football Federation"},
                    {"article": "Arsenal F.C.", "label": "Arsenal", "assoc": "The Football Association"}]
    assert lr.ASSOC_COUNTRY[rows[0]["assoc"]] == "France"


def test_resolve_titles_follows_normalisation_and_redirects_and_batches():
    calls = []

    def get(url, params):
        calls.append(params["titles"])
        return {"query": {"normalized": [{"from": "foo bar", "to": "Foo bar"}],
                          "redirects": [{"from": "Foo bar", "to": "Foo Bar"}],
                          "pages": [{"title": "Foo Bar", "pageprops": {"wikibase_item": "Q1"}},
                                    {"title": "Plain", "pageprops": {"wikibase_item": "Q2"}},
                                    {"title": "No Item"}]}}

    out = lr.resolve_titles(["foo bar", "Plain", "No Item", ""], get)
    assert out == {"foo bar": "Q1", "Plain": "Q2"}
    assert len(calls) == 1
    many = [f"T{i}" for i in range(120)]
    calls.clear()
    lr.resolve_titles(many, lambda url, params: calls.append(params["titles"]) or {"query": {}})
    assert [len(c.split("|")) for c in calls] == [50, 50, 20]


def test_build_rows_marks_wc2026_and_skips_unresolved_and_duplicates():
    players = [{"name": "A", "enwiki": "A", "squad_number": "1", "position": "GK"},
               {"name": "B", "enwiki": "B", "squad_number": "2", "position": "DF"},
               {"name": "C", "enwiki": "C", "squad_number": "3", "position": "MF"},
               {"name": "A again", "enwiki": "A", "squad_number": "4", "position": "MF"}]
    seen = set()
    rows, skipped = lr.build_rows("Club", players, {"A": "Q1", "B": "Q2"}, {"Q2"}, seen)
    assert list(rows[0]) == wc.COLUMNS
    assert [(r["qid"], r["note"], r["team"], r["club"]) for r in rows] == [("Q1", "", "Club", "Club"),
                                                                            ("Q2", "wc2026", "Club", "Club")]
    assert skipped == ["Club: C (no QID)", "Club: A again (Q1 already listed)"]
    rows2, skipped2 = lr.build_rows("Other", players[:1], {"A": "Q1"}, set(), seen)
    assert rows2 == [] and skipped2 == ["Other: A (Q1 already listed)"]


def test_drop_non_footballers_uses_the_checkers_rules():
    rows = [{"qid": "Q1", "name": "A", "team": "C"}, {"qid": "Q2", "name": "B", "team": "C"}]
    ents = {"Q1": {"P31": ["Q5"], "P106": ["Q937857"], "P641": [], "enwiki": "A"},
            "Q2": {"P31": ["Q22808320"], "P106": [], "P641": [], "enwiki": "B"}}
    kept, dropped = lr.drop_non_footballers(rows, ents)
    assert [r["qid"] for r in kept] == ["Q1"]
    assert len(dropped) == 1 and "Q2" in dropped[0]

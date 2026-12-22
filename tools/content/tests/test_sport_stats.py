"""sport_stats.py against recorded Wikipedia text (fixtures/sport_stats.json, revision ids inside)."""
import json
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import sport_stats as ss  # noqa: E402

PAGES = json.loads((Path(__file__).parent / "fixtures" / "sport_stats.json").read_text(encoding="utf-8"))


def stats(name, scope):
    blocks, _ = ss.read(PAGES[name]["sport"], PAGES[name]["wikitext"])
    return next(b["stats"] for b in blocks if b["scope"] == scope)


@pytest.mark.parametrize("name", PAGES)
def test_recorded_page(name):
    page = PAGES[name]
    assert ss.read(page["sport"], page["wikitext"]) == (page["blocks"], page["problems"])


def test_numbers_of_the_approved_cards():
    """Written by hand from docs/design/multi-sport/cards.jpg, not from the reader."""
    formats = ("Test", "ODI", "T20I")
    assert sum(int(stats("Virat Kohli", f)["runs"]) for f in formats) == 28867
    assert sum(int(stats("Virat Kohli", f)["hundreds"]) for f in formats) == 88
    assert sum(int(stats("Jasprit Bumrah", f)["wickets"]) for f in formats) == 523
    assert stats("LeBron James", "NBA") == {
        "games": "1622", "rebounds_per_game": "7.5", "assists_per_game": "7.4", "points_per_game": "26.8"}
    assert stats("A'ja Wilson", "WNBA") == {
        "games": "308", "rebounds_per_game": "9.3", "assists_per_game": "2.4", "points_per_game": "22.1"}
    assert stats("Carlos Alcaraz", "Singles")["win_loss"] == "329-70"
    assert stats("Iga Świątek", "Singles")["australian_open_titles"] == "0"
    assert stats("Iga Świątek", "Singles")["french_open_titles"] == "4"
    assert stats("Aaron Judge", "MLB") == {"batting_average": ".291", "home_runs": "386", "rbi": "871"}
    assert stats("Yoshinobu Yamamoto", "MLB") == {"win_loss": "33-19", "era": "2.61", "strikeouts": "488"}
    assert stats("Patrick Mahomes", "NFL")["passing_touchdowns"] == "291"
    assert stats("Myles Garrett", "NFL")["sacks"] == "130.5"


def test_a_format_without_numbers_is_named():
    assert any(p.startswith("T20I") for p in PAGES["Joe Root"]["problems"])


def test_first_table_is_the_nba_one_not_the_euroleague():
    assert stats("Aleksandar Vezenkov", "NBA")["games"] == "42"


def test_missing_values_are_left_out():
    box = "{{Infobox cricketer\n| column1 = [[Test cricket|Test]]\n| matches1 = 5\n| runs1 = –\n| wickets1 = \n}}"
    assert ss.read("cricket", box)[0] == [{"scope": "Test", "stats": {"matches": "5"}}]


def test_career_row_of_another_shape_is_refused():
    page = "===Regular season===\n{{NBA player statistics start}}\n|-\n| Career\n| 10 || 9 || 8.0\n{{s-end}}"
    blocks, problems = ss.read("basketball", page)
    assert blocks == [] and "not 11" in problems[0]


def test_other_infobox_is_a_problem():
    assert ss.read("tennis", "{{Infobox person|name=X}}") == ([], ["no tennis infobox"])


def test_early_nba_career_row():
    page = ("==Career statistics==\n===NBA===\n{|\n|-\n|style=\"text-align:center;\" colspan=\"2\"|Career\n"
            "|1,045 || style=\"width:3em\"|45.8{{double-dagger}} || .540 || .511 || 22.9{{double-dagger}}||4.4||30.1\n|}")
    assert ss.read("basketball", page) == ([{"scope": "NBA", "stats": {
        "games": "1045", "rebounds_per_game": "22.9", "assists_per_game": "4.4", "points_per_game": "30.1"}}], [])


def test_npb_infobox_name_is_read():
    box = "{{Infobox NPB player\n| stat_league = MLB\n| stat_label1 = Home runs\n| stat_value1 = 30\n}}"
    assert ss.read("baseball", box)[0] == [{"scope": "MLB", "stats": {"home_runs": "30"}}]

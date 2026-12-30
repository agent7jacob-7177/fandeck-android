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


# --- daily refresh (hold back drops, jumps and missing stats) ---

def _athlete(**stats):
    block = {"scope": "Test", "stats": stats, "as_of": "2026-01-01", "source_url": "u", "revid": 1}
    return {"id": "Q1", "name": "A", "sport": "cricket", "career_stats": [block]}


def _fresh(**stats):
    return [{"scope": "Test", "stats": stats, "as_of": "2026-12-01"}]


WIKI = {"revid": 9, "timestamp": "2026-12-22T00:00:00Z"}


def test_refresh_takes_a_plausible_step():
    a = _athlete(matches="100", runs="8000")
    changes, held = ss.refresh_blocks(a, _fresh(matches="104", runs="8300"), WIKI, "url")
    assert len(changes) == 1 and not held
    assert a["career_stats"][0] == {"scope": "Test", "stats": {"matches": "104", "runs": "8300"},
                                    "as_of": "2026-12-01", "source_url": "url", "revid": 9}


@pytest.mark.parametrize("fresh", [
    {"matches": "99", "runs": "8000"},                    # a count drops
    {"matches": "100", "runs": "9600"},                   # jump beyond the limit of runs
    {"matches": "100"},                                   # a stat disappears
    {"matches": "100", "runs": "8000", "hundreds": "9"},  # fine alone, but see below
])
def test_refresh_holds_and_keeps_the_last_good_block(fresh):
    a = _athlete(matches="100", runs="8000")
    before = json.loads(json.dumps(a))
    changes, held = ss.refresh_blocks(a, _fresh(**fresh), WIKI, "url")
    if fresh.get("hundreds"):
        assert changes and not held  # a new key is no reason to hold
    else:
        assert not changes and len(held) == 1 and held[0].startswith("A Test: ")
        assert a == before  # values, as_of and revid stay together


def test_refresh_holds_a_scope_that_disappears_and_adds_a_new_one():
    a = _athlete(matches="100")
    odi = {"scope": "ODI", "stats": {"matches": "5"}, "as_of": "2026-12-01"}
    changes, held = ss.refresh_blocks(a, [odi], WIKI, "url")
    assert len(held) == 1 and "scope can't be read" in held[0]
    assert [b["scope"] for b in a["career_stats"]] == ["Test", "ODI"] and len(changes) == 1


def test_refresh_unchanged_numbers_keep_their_as_of():
    a = _athlete(matches="100")
    assert ss.refresh_blocks(a, _fresh(matches="100"), WIKI, "url") == ([], [])
    assert a["career_stats"][0]["as_of"] == "2026-01-01"


def test_jump_rules_per_kind():
    j = ss._jump_reason
    assert j("baseball", "batting_average", ".291", ".285") is None      # an average may fall
    assert j("baseball", "batting_average", ".291", ".200")              # but not by much
    assert j("baseball", "win_loss", "33-19", "33-18")                   # a side may not drop
    assert j("baseball", "win_loss", "33-19", "45-25") is None
    assert j("tennis", "best_ranking", "2", "3")                         # best ranking only improves
    assert j("tennis", "best_ranking", "2", "1") is None
    assert j("tennis", "current_ranking", "3", "250") is None            # a current ranking moves freely
    assert j("american_football", "sacks", "130.5", "135") is None


def _bowled(wickets, average, matches="42", **extra):
    return {"matches": matches, "wickets": wickets, "bowling_average": average, **extra}


@pytest.mark.parametrize("old, new", [
    (_bowled("1", "127.00"), _bowled("1", "135.00", "43")),        # 8 more runs, 1 wicket (Harry Brook)
    (_bowled("1", "135.00"), _bowled("2", "67.50")),               # a second wicket, no runs: the average halves
    (_bowled("3", "33.33"), _bowled("6", "16.67")),                # runs 99.99 -> 100.02: rounding only
    (_bowled("3", "33.67"), _bowled("6", "16.83")),                # runs 101.01 -> 100.98: rounding only
    (_bowled("1", "127.00"), _bowled("1", "527.00")),              # the whole of one match's allowance
    (_bowled("1", "127.00"), _bowled("1", "927.00", "44")),        # two matches, twice the allowance
])
def test_bowling_average_takes_plausible_runs(old, new):
    a = _athlete(**old)
    changes, held = ss.refresh_blocks(a, _fresh(**new), WIKI, "url")
    assert len(changes) == 1 and not held


@pytest.mark.parametrize("old, new", [
    (_bowled("1", "127.00"), _bowled("1", "528.00")),              # too many runs for one match
    (_bowled("200", "19.50"), _bowled("200", "25.00", "43")),      # 1100 runs in one match
    (_bowled("1", "127.00"), _bowled("1", "119.00", "43")),        # runs conceded go down
    (_bowled("2", "63.50"), _bowled("3", "33.00", "43")),          # down although a wicket was added
])
def test_bowling_average_holds_implausible_runs(old, new):
    a = _athlete(**old)
    changes, held = ss.refresh_blocks(a, _fresh(**new), WIKI, "url")
    assert not changes and held[0].startswith("A Test: bowling_average ")


def _box(wickets):
    field = "" if wickets is None else f"| wickets1 = {wickets}\n"
    return "{{Infobox cricketer\n| column1 = [[Women's Test cricket|WTest]]\n| matches1 = 5\n" + field + "}}"


def _dash_refresh(ours, wickets):
    a = _athlete(matches="4", wickets=ours)
    box = _box(wickets)
    return a, ss.refresh_blocks(a, ss.read("cricket", box)[0], WIKI, "url", ss.dashed_wickets(box))


@pytest.mark.parametrize("dash", ["–", "—", "-", "&ndash;"])
def test_dash_keeps_zero_wickets(dash):
    a, (changes, held) = _dash_refresh("0", dash)
    assert len(changes) == 1 and not held
    assert a["career_stats"][0]["stats"] == {"matches": "5", "wickets": "0"}


@pytest.mark.parametrize("ours, wickets", [("2", "–"), ("0", None), ("0", ""), ("0", "?")])
def test_wickets_still_held(ours, wickets):
    _, (changes, held) = _dash_refresh(ours, wickets)
    assert not changes and held == [f"A Test: wickets can't be read (was {ours})"]


def test_refresh_command_writes_and_holds(tmp_path, capsys):
    page = PAGES["Virat Kohli"]
    root, pages = tmp_path / "athletes", tmp_path / "pages"
    (root / "cricket").mkdir(parents=True)
    pages.mkdir()
    blocks, _ = ss.read("cricket", page["wikitext"])
    mine = {"id": "Q213854", "name": "Virat Kohli", "sport": "cricket",
            "links": {"wikipedia": "https://en.wikipedia.org/wiki/Virat_Kohli"},
            "career_stats": [{**b, "stats": {**b["stats"], "runs": str(int(b["stats"]["runs"]) - 100)}, "source_url": "x", "revid": 1}
                             for b in blocks if b["scope"] == "Test"]
            + [{**b, "stats": {**b["stats"], "runs": str(int(b["stats"]["runs"]) - 9000)}, "source_url": "x", "revid": 1}
               for b in blocks if b["scope"] == "ODI"]}
    path = root / "cricket" / "Q213854.json"
    path.write_text(json.dumps(mine), encoding="utf-8")
    (pages / "Q213854.json").write_text(json.dumps(
        {"title": "Virat Kohli", "wikitext": page["wikitext"], "revid": page["revid"], "timestamp": "2026-12-22T00:00:00Z"}),
        encoding="utf-8")
    assert ss.main(["refresh", "--root", str(root), "--pages", str(pages), "--sport", "cricket", "--dry-run"]) == 10
    assert json.loads(path.read_text(encoding="utf-8")) == mine
    assert ss.main(["refresh", "--root", str(root), "--pages", str(pages)]) == 10
    out = capsys.readouterr().out
    assert "HELD Virat Kohli ODI: runs" in out
    saved = {b["scope"]: b for b in json.loads(path.read_text(encoding="utf-8"))["career_stats"]}
    assert saved["Test"]["revid"] == page["revid"] and saved["ODI"]["revid"] == 1
    assert ss.main(["refresh", "--root", str(root), "--pages", str(pages)]) == 0


@pytest.mark.parametrize("text, expected", [
    ("{{tennis record|won=444|lost=176}}", "444-176"), ("{{tennis record |won=870 |lost=274}} (76.0%)", "870-274"),
    ("{{tennis win loss percentage|dec=1|W=158|L=98}}", "158-98"), ("{{tennis win loss percentage|W=1442|L=219|dec=2}}", "1442-219"),
    ("{{tennis record|won=404|lost=206}}{{efn|in [[ATP Tour]]}}", "404-206"), ("33–19", "33-19"), ("{{tennis record|won=4}}", None)])
def test_record(text, expected):
    assert ss.record(text) == expected


def test_football_labels_with_abbreviations_and_in_the_singular():
    box = ("{{Infobox NFL biography\n| stat_label1 = [[Touchdown|{{abbr|TD|Touchdowns}}]]–[[Interception|{{abbr|INT|Interceptions}}]]\n"
           "| stat_value1 = 116–43\n| stat_label2 = [[Passing yards]]\n| stat_value2 = 15,161\n}}")
    stats = ss.read("american_football", box)[0][0]["stats"]
    assert (stats["passing_touchdowns"], stats["passing_interceptions"], stats["passing_yards"]) == ("116", "43", "15161")
    box = "{{Infobox NFL biography\n| stat_label1 = [[Interception]]\n| stat_value1 = 53\n}}"
    assert ss.read("american_football", box)[0][0]["stats"] == {"interceptions": "53"}

"""refresh_totals.py: the plausibility gate, the running spell and the reserve-team rule."""
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import all_competitions as ac  # noqa: E402
import refresh_totals as rt  # noqa: E402
from wikidata_map import is_senior_team  # noqa: E402

LIMITS = (8, 10)

RESERVES_WIKITEXT = """==Career statistics==
===Club===
{{updated|20 December 2026}}
{| class="wikitable"
!rowspan="2"|Club!!rowspan="2"|Season!!colspan="3"|League!!colspan="2"|Total
|-
!Division!!Apps!!Goals!!Apps!!Goals
|-
|[[FC Barcelona C|Barcelona C]]
|[[2003-04 Tercera|2003-04]]
|Tercera
|10||5||10||5
|-
|rowspan="3"|[[FC Barcelona B|Barcelona B]]
|2003-04
|Segunda B
|5||0||5||0
|-
|2004-05
|Segunda B
|17||6||17||6
|-
!colspan="2"|Total
!22!!6!!22!!6
|-
|[[FC Barcelona|Barcelona]]
|2004-05
|La Liga
|7||1||9||1
|-
!colspan="3"|Career total
!39!!12!!41!!12
|}

===International===
{| class="wikitable"
!National team!!Year!!Apps!!Goals
|-
|Argentina||2005||3||2
|-
!colspan="2"|Total||3||2
|}
"""
INFOBOX = """{{Infobox football biography
| years1 = 2003-2004 | clubs1 = [[Old FC]] | caps1 = 5 | goals1 = 1
| years2 = 2023– | clubs2 = [[New FC]] | caps2 = %s | goals2 = %s
| club_update = 20 December 2026
}}
"""


def test_reserve_rows_are_left_out_of_the_club_total():
    res = ac.parse_career_stats(RESERVES_WIKITEXT, "https://en.wikipedia.org/wiki/X", 1)
    assert (res["club_goals"], res["club_apps"]) == (1, 9)
    assert (res["goals"], res["appearances"]) == (3, 12)


def test_unreadable_reserve_goals_give_no_value():
    text = RESERVES_WIKITEXT.replace("|17||6||17||6", "|17||6||17||?")
    assert ac.parse_career_stats(text, "https://en.wikipedia.org/wiki/X", 1) is None


@pytest.mark.parametrize("name", ["FC Barcelona Atlètic", "Real Madrid Castilla", "Hamburger SV II", "Jong PSV",
                                  "Columbus Crew 2", "Portugal Olympic football team", "Juventus F.C. Next Gen",
                                  "Stanford Cardinal women's soccer", "→ FC Porto B (loan)", "Bilbao Athletic"])
def test_reserve_and_olympic_teams(name):
    assert not is_senior_team(name)


@pytest.mark.parametrize("name", ["Willem II", "D.C. United", "R.C. Lens", "1. FC Köln", "Athletic Bilbao", "Hannover 96",
                                  "United States women's national soccer team"])
def test_first_teams(name):
    assert is_senior_team(name)


@pytest.mark.parametrize("team, row", [("FK Buxoro", "Bukhara"), ("FC Maxline Viciebsk", "Maxline Vitebsk"),
                                       ("Al-Nasser SC", "Al-Nasr (LBY)")])
def test_club_spellings_of_wikidata_and_wikipedia(team, row):
    assert rt.same_team({"kind": "club", "team_name": team}, {"team": row})


@pytest.mark.parametrize("goals, apps, held", [
    (991, 1352, False), (989, 1352, False), (988, 1352, True), (998, 1353, True), (990, 1351, True),
    (990, None, True), (989, 1362, True)])
def test_hold_reason(goals, apps, held):
    new = {"goals": goals, "appearances": apps}
    assert bool(rt.hold_reason({"goals": 989, "appearances": 1351}, new, *LIMITS)) is held


def _refresh(caps, goals, start="2023-01"):
    match = {"team_id": "Q2", "kind": "club", "start": start}
    athlete = {"id": "Q1", "name": "P", "teams": [
        {"team_id": "Q2", "team_name": "New FC", "kind": "club", "start": start, "loan": False, "stats": {}}]}
    entry = {"teams": [{"op": "update", "match": match, "stats": {"appearances": 121, "goals": 113}, "source": "both"}]}
    wiki = {"wikitext": INFOBOX % (caps, goals), "revid": 7, "timestamp": "2026-12-21T10:00:00Z"}
    return entry, rt.refresh_spells(athlete, entry, wiki, LIMITS)


def test_running_spell_follows_the_infobox():
    entry, (changes, held) = _refresh(122, 115)
    assert len(changes) == 1 and not held
    assert entry["teams"][0]["stats"] == {"appearances": 122, "goals": 115}
    assert entry["teams"][0]["as_of"] == "2026-12-20" and entry["revid"] == 7


def test_implausible_spell_is_held_and_a_transfer_is_skipped():
    entry, (changes, held) = _refresh(122, 511)
    assert not changes and len(held) == 1
    assert entry["teams"][0]["stats"]["goals"] == 113
    assert _refresh(122, 115, start="2021")[1] == ([], [])


def test_league_and_country_parts_leave_out_reserves():
    res = ac.parse_career_stats(RESERVES_WIKITEXT, "https://en.wikipedia.org/wiki/X", 1)
    assert (res["league_goals"], res["league_appearances"]) == (1, 7)
    assert (res["country_goals"], res["country_appearances"]) == (2, 3)


def _career(infobox_caps, updated="20 December 2026"):
    box = "{{Infobox football biography\n| years1 = 2004– | clubs1 = [[FC Barcelona]] | caps1 = %d | goals1 = 1\n}}\n" % infobox_caps
    return box + RESERVES_WIKITEXT.replace("20 December 2026", updated)


@pytest.mark.parametrize("infobox_caps, updated, known, missing", [
    (7, "20 December 2026", 0, False),    # the table has every league match
    (20, "20 December 2026", 0, True),    # seasons are missing
    (20, "20 December 2026", 7, False),   # the reviewed card agrees with the table: the infobox is wrong
    (20, "20 December 2026", 8, False),   # and so it does when the table's own sum is one match short
    (20, "20 December 2026", 20, True),   # the reviewed card has more too
])
def test_a_table_with_missing_seasons_is_not_used(infobox_caps, updated, known, missing):
    text = _career(infobox_caps, updated)
    parsed = ac.parse_career_stats(text, "https://en.wikipedia.org/wiki/X", 1)
    assert bool(ac.missing_seasons(parsed, text, known)) is missing


def test_a_new_player_gets_a_total_and_a_drop_is_held():
    athlete = {"id": "Q1", "name": "P", "links": {"wikipedia": "https://en.wikipedia.org/wiki/X"}}
    wiki = {"wikitext": _career(7), "revid": 5}
    changes, held = rt.refresh_total(athlete, wiki, LIMITS)
    assert len(changes) == 1 and not held and athlete["all_competitions"]["league_goals"] == 1
    assert rt.refresh_total(athlete, wiki, LIMITS) == ([], [])
    athlete["all_competitions"]["goals"] += 1
    assert len(rt.refresh_total(athlete, wiki, LIMITS)[1]) == 1


@pytest.mark.parametrize("table, infobox, expected", [
    ((133, 13), (133, 13), (133, 13)),
    ((66, 33), (65, 32), (66, 33)),    # one match apart: the table is fresher
    ((3, 1), (150, 43), (150, 43)),    # the table's last columns are Catalonia
    ((19, 5), (0, 0), None),           # youth caps in the table
    (None, (12, 1), (12, 1)),
    ((12, 1), None, (12, 1)),
])
def test_country_numbers_must_agree_with_the_infobox(table, infobox, expected):
    def row(pair):
        return {"apps": pair[0], "goals": pair[1]} if pair else None

    assert ac._country(row(table), row(infobox)) == row(expected)


def test_regional_and_youth_sides_are_no_country():
    text = """{{Infobox football biography
| nationalyears1 = 2013– | nationalteam1 = [[Spain national team|Spain]] | nationalcaps1 = 150 | nationalgoals1 = 43
| nationalyears2 = 2014 | nationalteam2 = [[Catalonia national team|Catalonia]] | nationalcaps2 = 3 | nationalgoals2 = 1
| nationalyears3 = 2011 | nationalteam3 = [[Spain U19]] | nationalcaps3 = 20 | nationalgoals3 = 13
}}"""
    country = ac._infobox_country(text)
    assert (country["apps"], country["goals"]) == (150, 43)


TABLE_WIKITEXT = """{{Infobox football biography
| years1 = 2015–2018 | clubs1 = [[Old FC]] | caps1 = 48 | goals1 = 22
| years2 = 2018– | clubs2 = [[New FC]] | caps2 = %s | goals2 = %s
| club_update = 18 December 2026
}}
==Career statistics==
===Club===
{{updated|22 December 2026}}
{| class="wikitable"
!rowspan="2"|Club!!rowspan="2"|Season!!colspan="3"|League!!colspan="2"|Cup!!colspan="2"|Total
|-
!Division!!Apps!!Goals!!Apps!!Goals!!Apps!!Goals
|-
|rowspan="2"|[[Old FC]]
|2015
|Liga
|48||22||14||5||62||27
|-
!colspan="2"|Total
!48!!22!!14!!5!!62!!27
|-
|rowspan="3"|[[New FC]]
|2018
|Serie A
|267||132||111||46||378||178
|-
|2026
|Serie A
|10||7||4||0||14||7
|-
!colspan="2"|Total
!277!!139!!115!!46!!392!!185
|-
!colspan="3"|Career total
!325!!161!!129!!51!!454!!212
|}
"""


def _refresh_table(caps, goals, old, text=TABLE_WIKITEXT):
    match = {"team_id": "Q2", "kind": "club", "start": "2018"}
    athlete = {"id": "Q1", "name": "P", "teams": [dict(match, team_name="New FC", loan=False, stats={})]}
    entry = {"teams": [{"op": "update", "match": match, "stats": dict(zip(("appearances", "goals"), old)), "source": "both"}]}
    wiki = {"wikitext": text % (caps, goals), "revid": 7, "timestamp": "2026-12-23T10:00:00Z"}
    return entry["teams"][0], rt.refresh_spells(athlete, entry, wiki, LIMITS)


def test_an_infobox_row_with_all_competitions_gives_way_to_the_career_table():
    op, (changes, held) = _refresh_table(386, 185, (275, 137))
    assert op["stats"] == {"appearances": 277, "goals": 139} and op["as_of"] == "2026-12-22"
    assert len(changes) == 1 and not held
    assert _refresh_table(386, 185, (277, 139))[1] == ([], [])  # nothing new: no change and no daily report


def test_other_jumps_and_a_second_spell_at_the_club_stay_held():
    assert len(_refresh_table(330, 160, (275, 137))[1][1]) == 1       # neither the league nor all competitions
    assert len(_refresh_table(386, 185, (240, 110))[1][1]) == 1       # the table jumps too far as well
    twice = TABLE_WIKITEXT.replace("[[Old FC]]\n|2015", "[[New FC]]\n|2015")
    assert len(_refresh_table(386, 185, (275, 137), twice)[1][1]) == 1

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
                                  "Columbus Crew 2", "Portugal Olympic football team", "Juventus F.C. Next Gen"])
def test_reserve_and_olympic_teams(name):
    assert not is_senior_team(name)


@pytest.mark.parametrize("name", ["Willem II", "D.C. United", "R.C. Lens", "1. FC Köln", "Athletic Bilbao", "Hannover 96"])
def test_first_teams(name):
    assert is_senior_team(name)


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

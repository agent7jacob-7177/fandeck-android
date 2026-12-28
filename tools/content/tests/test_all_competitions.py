"""Tests for tools/content/all_competitions.py (no network)."""
from __future__ import annotations

import json
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import all_competitions as ac  # noqa: E402


# Trimmed Career statistics fixture based on Cristiano Ronaldo (revid 1391448785):
# tests comma-formatted numbers, {{updated|...}}, and skipping youth/Career total rows in International.
RONALDO_WIKITEXT = """==Career statistics==
===Club===
{{updated|match played 12 December 2026}}
{| class="wikitable nowrap" style="text-align:center"
!rowspan=2|Club
!rowspan=2|Season
!colspan=3|League
!colspan=2|National cup
!colspan=2|League cup
!colspan=2|Continental
!colspan=2|Other
!colspan=2|Total
|-
!Division||Apps||Goals||Apps||Goals||Apps||Goals||Apps||Goals||Apps||Goals||Apps||Goals
|-
|[[Al-Nassr FC|Al-Nassr]]||2026–27||Saudi Pro League||14||11||0||0||colspan="2"|—||4||2||0||0||18||13
|-
!colspan="3"|Career total
!774!!611!!78!!44!!12!!4!!220!!160!!33!!24!!1,117!!843
|}

===International===
{|class="wikitable" style="text-align:center"
!rowspan=2|Team
!rowspan=2|Year
!colspan=2|Competitive
!colspan=2|Friendly
!colspan=2|Total
|-
!Apps!!Goals!!Apps!!Goals!!Apps!!Goals
|-
|rowspan=2|[[Portugal national under-17 football team|Portugal U17]]
|2001||4||3||3||2||7||5
|-
!Total
!4
!3
!3
!2
!7
!5
|-
| rowspan="2" |[[Portugal national football team|Portugal]]
|2026||6||5||2||1||8||6
|-
!Total
!178
!124
!56
!22
!234
!146
|-
!colspan=2|Career total
!193
!131
!75
!33
!268
!164
|}
"""

# Trimmed Career statistics fixture based on Harry Kane (revid 1391549538):
# tests two {{updated|...}} dates (picks latest) and 4-column International table with || separators.
KANE_WIKITEXT = """==Career statistics==
===Club===
{{updated|match played 20 November 2026}}
{| class="wikitable" style="text-align: center;"
!rowspan="2"|Club
!rowspan="2"|Season
!colspan="3"|League
!colspan="2"|National cup
!colspan="2"|League cup
!colspan="2"|Europe
!colspan="2"|Other
!colspan="2"|Total
|-
!Division!!Apps!!Goals!!Apps!!Goals!!Apps!!Goals!!Apps!!Goals!!Apps!!Goals!!Apps!!Goals
|-
|[[FC Bayern Munich|Bayern Munich]]||2026–27||Bundesliga||10||4||1||2||colspan="2"|—||4||4||1||0||16||10
|-
!colspan="3"|Career total
!477||329||36||30||22||7||118||82||10||4||663||452
|}

===International===
{{updated|match played 15 November 2026}}
{| class="wikitable" style="text-align: center;"
!National team!!Year!!Apps!!Goals
|-
|rowspan="2"|[[England national football team|England]]
|2026||15||15
|-
!colspan="2"|Total||127||93
|}
"""

# Trimmed Career statistics fixture based on Diego Maradona (revid 1388252469):
# tests retired player with no {{updated}} line (falls back to fetch_date) and U20 filtering.
MARADONA_WIKITEXT = """==Career statistics==
===Club===
{| class="wikitable" style="text-align:center"
!rowspan="2"|Club
!rowspan="2"|Season
!colspan="3"|League
!colspan="2"|National cup
!colspan="2"|Continental
!colspan="2"|Other
!colspan="2"|Total
|-
!Division!!Apps!!Goals!!Apps!!Goals!!Apps!!Goals!!Apps!!Goals!!Apps!!Goals
|-
|[[Boca Juniors]]||1997–98||Argentine Primera División||5||2||colspan="2"|–||colspan="2"|–||colspan="2"|–||5||2
|-
!colspan="3"|Career total
!491||259||58||35||32||13||8||4||589||311
|}

===International===
{| class="wikitable" style="text-align:center"
!rowspan="2"|Team
!rowspan="2"|Year
!colspan="2"|Competitive
!colspan="2"|Friendly
!colspan="2"|Total
|-
!Apps!!Goals!!Apps!!Goals!!Apps!!Goals
|-
|rowspan="2"|[[Argentina U20]]
|1977||3||0||0||0||3||0
|-
!Total||14||7||1||1||15||8
|-
|rowspan="2"|[[Argentina national football team|Argentina]]
|1994||2||1||5||1||7||2
|-
!Total||46||17||45||17||91||34
|-
!colspan="2"|Career total||60||24||46||18||106||42
|}
"""

NO_CAREER_TOTAL_WIKITEXT = """==Career statistics==
===Club===
{| class="wikitable"
!rowspan="2"|Club!!rowspan="2"|Season!!colspan="2"|League!!colspan="2"|Total
|-
!Apps!!Goals!!Apps!!Goals
|-
|[[Santos FC|Santos]]||1974||10||1||27||10
|-
!Total
!410!!468!!659!!643
|}

===International===
{| class="wikitable"
!Team!!Year!!Apps!!Goals
|-
|[[Brazil national football team|Brazil]]||1971||2||1
|-
!colspan="2"|Total||92||77
|}
"""

NO_INTL_TABLE_WIKITEXT = """==Career statistics==
===Club===
{{updated|2 October 2026}}
{| class="wikitable"
!rowspan="2"|Club!!rowspan="2"|Season!!colspan="3"|League!!colspan="2"|Total
|-
!Division!!Apps!!Goals!!Apps!!Goals
|-
!colspan="3"|Career total
!364!!234!!462!!323
|}

===International===
As of 2 August 2025, she has scored 122 goals in 213 appearances.
"""

MISSING_APPS_WIKITEXT = """==Career statistics==
===Club===
{{updated|10 May 2026}}
{| class="wikitable"
!rowspan="2"|Club!!rowspan="2"|Season!!colspan="3"|League!!colspan="2"|Total
|-
!Division!!Apps!!Goals!!Apps!!Goals
|-
!colspan="3"|Career total
!200!!150!!—!!180
|}

===International===
{| class="wikitable"
!National team!!Year!!Apps!!Goals
|-
|[[Team]]||2020||50||30
|-
!colspan="2"|Total||50||30
|}
"""


def test_parse_cristiano_ronaldo_fixture():
    res = ac.parse_career_stats(
        RONALDO_WIKITEXT,
        "https://en.wikipedia.org/wiki/Cristiano_Ronaldo",
        1391448785,
        fetch_date="2026-12-15",
    )
    assert res is not None
    assert res["goals"] == 989
    assert res["appearances"] == 1351
    assert res["as_of"] == "2026-12-12"
    assert res["source_url"] == "https://en.wikipedia.org/wiki/Cristiano_Ronaldo#Career_statistics"
    assert res["revid"] == 1391448785
    assert "1,117!!843" in res["club_row"]
    assert "!234\n!146" in res["international_row"]


def test_parse_harry_kane_fixture():
    res = ac.parse_career_stats(
        KANE_WIKITEXT,
        "https://en.wikipedia.org/wiki/Harry_Kane",
        1391549538,
        fetch_date="2026-12-15",
    )
    assert res is not None
    assert res["goals"] == 545
    assert res["appearances"] == 790
    assert res["as_of"] == "2026-11-20"
    assert res["source_url"] == "https://en.wikipedia.org/wiki/Harry_Kane#Career_statistics"
    assert res["revid"] == 1391549538
    assert "663||452" in res["club_row"]
    assert "127||93" in res["international_row"]


def test_parse_diego_maradona_fixture_uses_fetch_date_and_skips_u20():
    res = ac.parse_career_stats(
        MARADONA_WIKITEXT,
        "https://en.wikipedia.org/wiki/Diego_Maradona",
        1388252469,
        fetch_date="2026-12-15",
    )
    assert res is not None
    assert res["goals"] == 345
    assert res["appearances"] == 680
    assert res["as_of"] == "2026-12-15"
    assert res["source_url"] == "https://en.wikipedia.org/wiki/Diego_Maradona#Career_statistics"
    assert res["revid"] == 1388252469
    assert "589||311" in res["club_row"]
    assert "91||34" in res["international_row"]


def test_page_without_career_total_row_gives_no_value():
    assert ac.parse_career_stats(
        NO_CAREER_TOTAL_WIKITEXT,
        "https://en.wikipedia.org/wiki/Pel%C3%A9",
        1,
        fetch_date="2026-12-15",
    ) is None
    assert ac.parse_career_stats(
        NO_INTL_TABLE_WIKITEXT,
        "https://en.wikipedia.org/wiki/Marta_(footballer)",
        2,
        fetch_date="2026-12-15",
    ) is None
    assert ac.parse_career_stats(
        "== Biography ==\nNo career stats section.",
        "https://en.wikipedia.org/wiki/Example",
        3,
        fetch_date="2026-12-15",
    ) is None


def test_missing_appearances_leaves_key_out():
    res = ac.parse_career_stats(
        MISSING_APPS_WIKITEXT,
        "https://en.wikipedia.org/wiki/Example",
        4,
        fetch_date="2026-12-15",
    )
    assert res is not None
    assert res["goals"] == 210
    assert "appearances" not in res
    assert res["as_of"] == "2026-05-10"


def test_card_goals_counts_club_and_national_only(tmp_path):
    ath = {
        "id": "Q1",
        "name": "Player",
        "teams": [
            {"kind": "club", "stats": {"goals": 100}},
            {"kind": "national", "stats": {"goals": 20}},
            {"kind": "youth", "stats": {"goals": 50}},
        ],
    }
    assert ac.card_goals(ath) == 120
    pack_path = tmp_path / "pack.json"
    pack_path.write_text(json.dumps({"athletes": [ath]}), encoding="utf-8")
    assert [a["id"] for a in ac.select_athletes(json.loads(pack_path.read_text()), top=1)] == ["Q1"]


@pytest.mark.parametrize("name, club", [("neymar", "Santos FC"), ("gianluigi_buffon", "Juventus FC"),
                                        ("gianluigi_buffon", "Parma Calcio 1913")])
def test_club_spell_gives_none_when_the_second_spell_at_the_club_is_not_linked(name, club):
    path = Path(__file__).resolve().parents[1] / "fixtures" / "stats" / f"{name}.json"
    assert ac.club_spell(json.loads(path.read_text(encoding="utf-8"))["wikitext"], club) is None

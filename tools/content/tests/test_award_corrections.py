"""The award years corrected in task 3578 stay corrected after a refresh and a rebuild (no network)."""
from __future__ import annotations

import copy
import json
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import overrides as ov  # noqa: E402
import rebuild_extras  # noqa: E402

CONTENT = Path(__file__).resolve().parents[3] / "content"

# sport, athlete, award, the wrong years Wikidata gave, the years the award's own page gives
CORRECTIONS = [
    ("soccer", "Q357984", "German Footballer of the Year", ["2014"], ["2015"]),
    ("soccer", "Q25253293", "African Footballer of the Year", ["2022"], ["2023"]),
    ("soccer", "Q68060", "Adidas Golden Ball", ["2017"], []),
    ("soccer", "Q11571", "Trofeo Alfredo Di Stéfano", ["2011"], ["2012", "2013", "2014", "2016"]),
    ("soccer", "Q615", "El País King of European Soccer", ["2009", "2010", "2011", "2012"],
     ["2009", "2010", "2011", "2012", "2015"]),
    ("basketball", "Q926248", "NBA Most Improved Player Award", ["2012"], []),
]


def years(awards: list[dict], name: str) -> list[str]:
    return sorted(a["year"][:4] for a in awards if a["name"] == name)


def listed_paths(sport: str) -> list[str]:
    index = json.loads((CONTENT / "v1" / "index.json").read_text(encoding="utf-8"))
    return [r["path"] for key in ("packs", "extra_packs", "sport_packs") for r in index.get(key, [])
            if r["sport"] == sport]


@pytest.mark.parametrize("sport,qid,name,wrong,right", CORRECTIONS)
def test_a_refreshed_draft_is_corrected_again(sport, qid, name, wrong, right):
    draft = {"id": qid, "sport": sport, "teams": [], "awards": [{"name": name, "year": y} for y in wrong]}
    entry = ov.load_overrides(sport)[qid]
    assert years(ov.apply_award_overrides(draft["awards"], entry), name) == right
    # The extra packs take their awards from the draft on every rebuild.
    athlete = copy.deepcopy(draft)
    rebuild_extras.update_athlete(athlete, draft, entry)
    assert years(athlete["awards"], name) == right


@pytest.mark.parametrize("sport,qid,name,wrong,right", CORRECTIONS)
def test_every_published_card_has_the_corrected_years(sport, qid, name, wrong, right):
    cards = [a for path in listed_paths(sport)
             for a in json.loads((CONTENT / "v1" / path).read_text(encoding="utf-8"))["athletes"] if a["id"] == qid]
    assert cards
    for card in cards:
        assert years(card["awards"], name) == right

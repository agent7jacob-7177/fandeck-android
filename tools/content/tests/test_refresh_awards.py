"""refresh_awards.py and rebuild_extras.py: only the refreshed fields change (no network)."""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import rebuild_extras as rx  # noqa: E402
import refresh_awards as ra  # noqa: E402


def _award(item, *years):
    dates = [{"snaktype": "value", "datavalue": {"value": {"time": f"+{y}-00-00T00:00:00Z", "precision": 9}}} for y in years]
    return {"rank": "normal", "mainsnak": {"snaktype": "value", "datavalue": {"value": {"id": item}}}, "qualifiers": {"P585": dates}}


def test_awards_grow_but_never_shrink():
    athlete = {"id": "Q1", "name": "P", "summary": "text", "awards": [{"name": "Cup", "year": "2009"}]}
    fuller = {"id": "Q1", "claims": {"P166": [_award("Q2", 2009, 2010)]}}
    assert ra.refresh(athlete, fuller, {"Q2": "Cup"}) == (True, None)
    assert [a["year"] for a in athlete["awards"]] == ["2009", "2010"] and athlete["summary"] == "text"
    changed, held = ra.refresh(athlete, {"id": "Q1", "claims": {}}, {})
    assert not changed and held and len(athlete["awards"]) == 2


def test_extra_pack_takes_only_the_refreshed_fields():
    total = {"goals": 5, "source_url": "https://en.wikipedia.org/wiki/X#Career_statistics"}
    draft = {"id": "Q1", "team": "Draft FC", "awards": [{"name": "Cup", "year": "2009"}], "all_competitions": total}
    athlete = {"id": "Q1", "team": "Pack FC", "awards": [], "birth_place": "Rome", "sources": []}
    assert rx.update_athlete(athlete, draft, None)
    assert athlete["team"] == "Pack FC" and athlete["birth_place"] == "Rome" and athlete["all_competitions"] == total
    assert athlete["sources"] == ["https://en.wikipedia.org/wiki/X"]
    assert not rx.update_athlete(athlete, draft, None)


def test_the_review_decisions_on_award_names_stay():
    awards = [{"name": "gold medal", "year": "2019"}, {"name": "European Golden boot", "year": "2010"}, {"name": "FIFPRO"}]
    assert ra.reviewed_names(awards, {"FIFPRO"}) == [{"name": "European Golden Shoe", "year": "2010"}, {"name": "FIFPRO"}]


def test_a_featured_player_gets_the_featured_teams_and_the_others_keep_theirs():
    old, new = [{"team_id": "Q2", "stats": {"goals": 68}}], [{"team_id": "Q2", "stats": {"goals": 76}}]
    draft = {"id": "Q1", "awards": [], "teams": old}
    athlete = {"id": "Q1", "awards": [], "team": "Pack FC", "teams": old}
    assert not rx.update_athlete(athlete, draft, None)
    assert rx.update_athlete(athlete, draft, None, new)
    assert athlete["teams"] == new and athlete["teams"] is not new and athlete["team"] == "Pack FC"
    assert not rx.update_athlete(athlete, draft, None, new)

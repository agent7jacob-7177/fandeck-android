import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import wikidata_map as wm  # noqa: E402

ROOT = Path(__file__).resolve().parents[3]
FIX = ROOT / "app/src/test/resources/fixtures"
SPORTS = json.loads((ROOT / "content/v1/index.json").read_text())["sports"]


def load(path):
    return json.loads((FIX / path).read_text())


def mapped(qid):
    entity = load(f"wikidata/entity_{qid}.json")["entities"][qid]
    labels = {k: v["labels"]["en"]["value"] for k, v in load(f"wikidata/labels_{qid}.json")["entities"].items() if "en" in v["labels"]}
    intro = wm.intro_from_summary(load(f"wikipedia/summary_{qid}.json"))
    pages = load(f"commons/imageinfo_{qid}.json")["query"]["pages"]
    info = next(iter(pages.values()))["imageinfo"][0]
    return wm.map_athlete(entity, labels, SPORTS, intro=intro, photo=wm.photo_from_imageinfo(info))


def test_fixtures_match_expected_output():
    for qid in ("Q615", "Q213854", "Q36159"):
        assert mapped(qid) == load(f"expected/athlete_{qid}.json"), qid


def test_messi_keeps_whole_career_although_current_team_is_preferred():
    teams = mapped("Q615")["teams"]
    names = [t["team_name"] for t in teams]
    assert len(teams) >= 8
    assert "FC Barcelona" in names and "Inter Miami CF" in names
    barcelona = next(t for t in teams if t["team_name"] == "FC Barcelona")
    assert barcelona["kind"] == "club" and barcelona["start"] == "2004" and barcelona["stats"]["goals"] > 400
    starts = [wm.date_key(t.get("start")) for t in teams]
    assert starts == sorted(starts)


def test_sport_and_stat_keys_come_from_config():
    assert mapped("Q615")["sport"] == "soccer"
    kohli = mapped("Q213854")
    assert kohli["sport"] == "cricket"
    assert all(t["stats"] == {} for t in kohli["teams"])
    assert mapped("Q36159")["sport"] == "basketball"
    assert wm.sport_for({"claims": {}}, SPORTS) == ("other", None)


def test_awards_have_no_exact_duplicates():
    awards = mapped("Q615")["awards"]
    assert len(awards) == len({json.dumps(a, sort_keys=True) for a in awards})


def test_photo_with_unlisted_licence_is_dropped():
    assert "photo" not in mapped("Q213854")
    photo = mapped("Q615")["photo"]
    assert photo["credit"] and photo["licence"] and photo["page_url"].startswith("https://commons.wikimedia.org/wiki/File:")


def test_partial_date_follows_precision():
    assert wm.partial_date({"time": "+2004-00-00T00:00:00Z", "precision": 9}) == "2004"
    assert wm.partial_date({"time": "+2004-07-00T00:00:00Z", "precision": 10}) == "2004-07"
    assert wm.partial_date({"time": "+2004-07-01T00:00:00Z", "precision": 11}) == "2004-07-01"
    assert wm.partial_date({"time": "+1900-00-00T00:00:00Z", "precision": 7}) is None
    assert wm.partial_date(None) is None


def test_date_key_orders_year_only_first_and_undated_last():
    dates = ["2004-07-01", None, "2004", "2003-12", "2004-07"]
    assert sorted(dates, key=wm.date_key) == ["2003-12", "2004", "2004-07", "2004-07-01", None]


def test_team_kind_from_label():
    assert wm.team_kind("Argentina national under-20 football team") == "youth"
    assert wm.team_kind("Spain U21") == "youth"
    assert wm.team_kind("India national cricket team") == "national"
    assert wm.team_kind("FC Barcelona") == "club"
    assert wm.team_kind("Nationals Park Rangers") == "club"


def test_deprecated_and_novalue_statements_are_ignored():
    entity = {"claims": {"P569": [
        {"rank": "deprecated", "mainsnak": {"snaktype": "value", "datavalue": {"value": {"time": "+1990-01-01T00:00:00Z", "precision": 11}}}},
        {"rank": "normal", "mainsnak": {"snaktype": "somevalue"}},
        {"rank": "normal", "mainsnak": {"snaktype": "value", "datavalue": {"value": {"time": "+1991-00-00T00:00:00Z", "precision": 9}}}},
    ]}}
    assert len(wm.statements(entity, "P569")) == 1
    athlete = wm.map_athlete(dict(entity, id="Q1"), {}, SPORTS)
    assert athlete["birth_date"] == "1991" and athlete["name"] == "Q1" and athlete["teams"] == []


def test_team_without_english_label_is_skipped():
    entity = {"id": "Q1", "claims": {"P54": [{"rank": "normal", "mainsnak": {"snaktype": "value", "datavalue": {"value": {"id": "Q999"}}}}]}}
    assert wm.referenced_ids(entity) == ["Q999"]
    assert wm.map_athlete(entity, {}, SPORTS)["teams"] == []


def test_fixture_pack_is_reviewed_and_sourced():
    pack = load("soccer/pack.json")
    assert pack["sport"] == "soccer" and len(pack["athletes"]) == 3
    for athlete in pack["athletes"]:
        assert athlete["reviewed"] is True and athlete["review"]["status"] == "approved"
        assert len(athlete["facts"]) >= 3
        assert all(f["source_url"] in athlete["sources"] for f in athlete["facts"])

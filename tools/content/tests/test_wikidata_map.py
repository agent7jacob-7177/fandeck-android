import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import wikidata_map as wm  # noqa: E402

ROOT = Path(__file__).resolve().parents[3]
FIX = ROOT / "shared/src/androidHostTest/resources/fixtures"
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
    assert wm.team_kind("FC Barcelona B") == "club"
    assert wm.team_kind("Nationals Park Rangers") == "club"

    # Non-senior national sides
    assert wm.team_kind("Scotland B national football team") == "youth"
    assert wm.team_kind("Ghana A' national football team") == "youth"
    assert wm.team_kind("Ghana A’ national football team") == "youth"
    assert wm.team_kind("Turkey A2 national football team") == "youth"
    assert wm.team_kind("England national association football C team") == "youth"
    assert wm.team_kind("Germany national football B team") == "youth"
    assert wm.team_kind("Turkey national youth football team") == "youth"
    assert wm.team_kind("Denmark League XI national football team") == "youth"

    # Senior national sides that must stay national
    assert wm.team_kind("Brazil men's national football team") == "national"
    assert wm.team_kind("Algeria men's national football team") == "national"
    assert wm.team_kind("Czech Republic national football team") == "national"
    assert wm.team_kind("Costa Rica national football team") == "national"
    assert wm.team_kind("Argentina national football team") == "national"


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


# ── Pack normalisation (task 425) ───────────────────────────────────────────


def test_archaic_position_dropped_when_a_modern_one_is_listed():
    assert wm.normalise_positions(["wing half", "forward"], "soccer") == ["forward"]
    assert wm.normalise_positions(["wing half", "forward", "midfielder"], "soccer") == ["forward", "midfielder"]


def test_archaic_position_alone_becomes_its_modern_position():
    assert wm.normalise_positions(["centerhalf"], "soccer") == ["midfielder"]
    assert wm.normalise_positions(["wing half"], "soccer") == ["midfielder"]


def test_number_ten_is_attacking_midfielder_and_other_numbers_are_dropped():
    assert wm.normalise_positions(["10"], "soccer") == ["attacking midfielder"]
    assert wm.normalise_positions(["7", "winger"], "soccer") == ["winger"]
    assert wm.normalise_positions(["10", "batter"], "cricket") == ["batter"]


def test_specific_position_comes_before_its_group_and_duplicates_go():
    assert wm.normalise_positions(["wing half", "forward", "winger"], "soccer") == ["winger", "forward"]
    assert wm.normalise_positions(["defender", "sweeper"], "soccer") == ["sweeper", "defender"]
    assert wm.normalise_positions(["Midfielder", "10", "attacking midfielder"], "soccer") == [
        "attacking midfielder",
        "midfielder",
    ]
    assert wm.normalise_positions(["forward", "midfielder"], "soccer") == ["forward", "midfielder"]


def test_aliases_map_to_vocabulary():
    assert wm.normalise_positions(["center-back", "fullback"], "soccer") == ["centre-back", "full-back"]


def test_credit_hidden_duplicate_is_removed():
    raw = 'Unknown author<span style="display: none;">Unknown author</span>'
    assert wm.clean_credit(raw) == "Unknown author"
    assert wm.clean_credit("Unknown authorUnknown author") == "Unknown author"
    assert wm.clean_credit("Bryan Berlin Bryan Berlin") == "Bryan Berlin"
    assert wm.clean_credit('<a href="//commons.wikimedia.org/wiki/User:Ailura">Ailura</a>') == "Ailura"
    assert wm.clean_credit("Rob Poetsch on Flickr; cropped by Blackcat") == "Rob Poetsch on Flickr; cropped by Blackcat"
    assert wm.clean_credit("<span></span>") is None


def test_photo_from_imageinfo_does_not_repeat_hidden_credit():
    info = {
        "descriptionurl": "https://commons.wikimedia.org/wiki/File:Pele.jpg",
        "thumburl": "https://upload.wikimedia.org/wikipedia/commons/5/5e/Pele.jpg",
        "extmetadata": {
            "Artist": {"value": 'Unknown author<span style="display: none;">Unknown author</span>'},
            "LicenseShortName": {"value": "Public domain"},
        },
    }
    assert wm.photo_from_imageinfo(info)["credit"] == "Unknown author"


def _spell(team_id, name, start=None, end=None, **stats):
    spell = {"team_id": team_id, "team_name": name, "kind": "club", "loan": False, "stats": stats}
    if start:
        spell["start"] = start
    if end:
        spell["end"] = end
    return spell


def test_club_stem_drops_club_words_accents_and_dots():
    assert wm.club_stem("Kolbotn Fotball") == wm.club_stem("Kolbotn IL") == "kolbotn"
    assert wm.club_stem("Santos FC") == wm.club_stem("Santos F.C.") == "santos"
    assert wm.club_stem("Umeå IK") == "umea"
    assert wm.club_stem("FC Barcelona C") != wm.club_stem("FC Barcelona")
    assert wm.club_stem("Real Madrid Castilla") != wm.club_stem("Real Madrid Club de Fútbol")


def test_same_club_items_whose_spells_touch_are_merged():
    teams = [
        _spell("Q3289333", "Kolbotn Fotball", "2010", "2011", appearances=30, goals=15),
        {**_spell("Q751994", "Norway women's national football team", "2011"), "kind": "national"},
        _spell("Q1779098", "Kolbotn IL", "2011", "2011", appearances=20, goals=12),
        _spell("Q1368012", "Stabæk Fotball Kvinner", "2012", "2012"),
    ]
    merged = wm.merge_same_club(teams)
    kolbotn = [t for t in merged if wm.club_stem(t["team_name"]) == "kolbotn"]
    assert kolbotn == [_spell("Q3289333", "Kolbotn Fotball", "2010", "2011", appearances=30, goals=15)]
    assert len(merged) == 3


def test_undated_duplicate_merges_into_dated_spell_and_open_end_wins():
    merged = wm.merge_same_club([
        _spell("Q20792292", "Umeå IK", "2004", "2008", appearances=103),
        _spell("Q1856774", "Umeå IK"),
    ])
    assert merged == [_spell("Q20792292", "Umeå IK", "2004", "2008", appearances=103)]
    merged = wm.merge_same_club([_spell("Q1", "Kolbotn IL", "2015"), _spell("Q2", "Kolbotn Fotball", "2010", "2015")])
    assert merged == [{**_spell("Q2", "Kolbotn Fotball", "2010"), "stats": {}}]


def test_spells_that_do_not_touch_or_share_an_item_stay_apart():
    apart = [_spell("Q1", "Santos FC", "2009", "2010"), _spell("Q2", "Santos F.C.", "2011", "2011")]
    assert wm.merge_same_club(apart) == apart
    same_item = [_spell("Q1", "Santos FC", "2009", "2010"), _spell("Q1", "Santos FC", "2009", "2009")]
    assert wm.merge_same_club(same_item) == same_item
    reserve = [_spell("Q1", "FC Barcelona C", "2003", "2004"), _spell("Q2", "FC Barcelona", "2004", "2021")]
    assert wm.merge_same_club(reserve) == reserve


def test_photo_url_rule_accepts_960_step_and_originals_only():
    base = "https://thumb.wikimedia.org/wikipedia/commons/thumb/1/1c/Pedri.jpg/"
    assert wm.photo_url_problem(base + "960px-Pedri.jpg") is None
    assert wm.photo_url_problem("https://upload.wikimedia.org/wikipedia/commons/3/39/Birgit_Prinz.jpg") is None
    assert "640px" in wm.photo_url_problem(base + "640px-Pedri.jpg")
    assert wm.photo_url_problem("https://upload.wikimedia.org/wikipedia/commons/3/39/B.jpg?utm_source=x")
    assert wm.photo_url_problem("https://example.com/b.jpg")


def test_normalise_for_pack_is_idempotent_on_the_published_pack():
    pack = json.loads((ROOT / "content/v1/soccer/pack.json").read_text())
    for athlete in pack["athletes"]:
        assert wm.normalise_for_pack(athlete) == athlete, athlete["name"]


RULES = json.loads(
    (Path(__file__).resolve().parents[3] / "shared/src/androidHostTest/resources/fixtures/rules/data_rules.json").read_text("utf-8")
)


def test_rule_tables_match_the_fixture_the_app_is_tested_with():
    assert wm.POSITIONS == RULES["positions"]
    assert wm.POSITION_ALIASES == RULES["aliases"]
    assert wm.ARCHAIC_POSITIONS == RULES["archaic"]


POSITIONS_FIXTURE = json.loads((ROOT / "docs/fixtures/multi_sport/positions.json").read_text("utf-8"))


def test_multi_sport_positions_fixture():
    sports_seen = {case["sport"] for case in POSITIONS_FIXTURE}
    assert {"cricket", "basketball", "tennis", "baseball", "american_football", "soccer"} <= sports_seen
    for sport in sports_seen:
        assert sum(1 for case in POSITIONS_FIXTURE if case["sport"] == sport) >= 6, sport
    for case in POSITIONS_FIXTURE:
        assert wm.normalise_positions(case["input"], case["sport"]) == case["expected"], case


def test_multi_sport_position_tables_are_well_formed():
    assert set(wm.POSITIONS) == {"soccer", "cricket", "basketball", "tennis", "baseball", "american_football"}
    assert wm.POSITIONS["tennis"] == {}
    for sport, vocab in wm.POSITIONS.items():
        for pos, group in vocab.items():
            assert pos == pos.lower()
            if group is not None:
                assert group in vocab, (sport, pos, group)
        for alias, target in wm.POSITION_ALIASES.get(sport, {}).items():
            assert alias == alias.lower()
            assert target in vocab, (sport, alias, target)
    assert wm.normalise_positions(["center", "centre", "forward"], "basketball") == ["center", "forward"]
    assert wm.normalise_positions(["center", "centre", "forward"], "american_football") == ["center"]
    assert wm.normalise_positions(["center", "centre", "forward"], "baseball") == []
    assert wm.normalise_positions(["center", "centre", "forward"], "tennis") == []
    assert wm.normalise_positions(["center", "centre", "forward"], "soccer") == ["center", "centre", "forward"]


def test_shared_position_cases():
    for case in RULES["position_cases"]:
        assert wm.normalise_positions(case["in"], case["sport"]) == case["out"], case


def test_shared_credit_cases():
    for case in RULES["credit_cases"]:
        assert wm.credit_from_artist(case["in"]) == case["out"], case


def test_fetch_uses_the_shared_credit_rules():
    import fetch

    assert fetch.credit_from_artist is wm.credit_from_artist
    info = {
        "url": "https://upload.wikimedia.org/wikipedia/commons/a/aa/A.jpg",
        "descriptionurl": "https://commons.wikimedia.org/wiki/File:A.jpg",
        "extmetadata": {"LicenseShortName": {"value": "CC0"}, "Artist": {"value": "Unknown authorUnknown author"}},
    }
    assert fetch.photo_from_imageinfo(info)["credit"] == "Unknown author"


def _award_statement(item, *times):
    snaks = [{"snaktype": "value", "datavalue": {"value": {"time": time, "precision": precision}}} for time, precision in times]
    return {"rank": "normal", "mainsnak": {"snaktype": "value", "datavalue": {"value": {"id": item}}}, "qualifiers": {"P585": snaks}}


def test_an_award_keeps_every_year_of_its_statement():
    years = [a["year"] for a in mapped("Q615")["awards"] if a["name"] in ("Ballon d'Or", "FIFA Ballon d'Or")]
    assert len(years) == 8 and "2023" in years
    entity = {"id": "Q1", "claims": {"P166": [
        _award_statement("Q2", ("+2009-00-00T00:00:00Z", 9), ("+2015-00-00T00:00:00Z", 9)),
        _award_statement("Q2", ("+2015-11-00T00:00:00Z", 10)),
        _award_statement("Q3"),
    ]}}
    awards = wm.map_athlete(entity, {"Q2": "Team of the Year", "Q3": "Medal"}, SPORTS)["awards"]
    assert awards == [{"name": "Team of the Year", "year": "2009"}, {"name": "Team of the Year", "year": "2015-11"}, {"name": "Medal"}]


def test_birth_place_is_the_town_not_the_hospital():
    def place(item, rank="normal"):
        return {"rank": rank, "mainsnak": {"snaktype": "value", "datavalue": {"value": {"id": item}}}}

    labels = {"Q2": "Hospital Dr. Nélio Mendonça", "Q3": "Funchal", "Q4": "L'Hospitalet de Llobregat"}
    both = {"id": "Q1", "claims": {"P19": [place("Q3"), place("Q2", "preferred")]}}
    assert wm.referenced_ids(both) == ["Q3", "Q2"]
    assert wm.map_athlete(both, labels, SPORTS)["birth_place"] == "Funchal"
    assert wm.map_athlete({"id": "Q1", "claims": {"P19": [place("Q2")]}}, labels, SPORTS)["birth_place"] == labels["Q2"]
    assert wm.map_athlete({"id": "Q1", "claims": {"P19": [place("Q4"), place("Q3")]}}, labels, SPORTS)["birth_place"] == labels["Q4"]

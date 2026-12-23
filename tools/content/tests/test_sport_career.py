"""sport_career.py against recorded Wikipedia infoboxes and Wikidata items (fixtures/sport_career.json, no network).

The fixture holds, per player of docs/design/multi-sport/cards.json: the infobox parameters read (verbatim, revision
id inside), what MediaWiki's expandtemplates answered for them, the QIDs the team links resolved to, and the
teams, awards, positions and countries the Wikidata item maps to.
"""
import json
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import fetch as fh  # noqa: E402
import sport_career as sc  # noqa: E402

ROOT = Path(__file__).resolve().parents[3]
PAGES = json.loads((Path(__file__).parent / "fixtures" / "sport_career.json").read_text(encoding="utf-8"))
CARDS = json.loads((ROOT / "docs/design/multi-sport/cards.json").read_text(encoding="utf-8"))
MULTI = ROOT / "docs/fixtures/multi_sport"


def run(name, wikidata=None):
    page = PAGES[name]
    athlete = json.loads(json.dumps(page["wikidata"] if wikidata is None else wikidata))

    def expand(text):
        assert text == page["sent"], "the parameters sent to expandtemplates changed: record the fixture again"
        return page["expanded"]

    flags = sc.enrich(athlete, page["sport"], page, expand, lambda titles: {t: page["qids"][t] for t in titles if t in page["qids"]})
    return athlete, flags


def counts(athlete):
    out = {}
    for a in athlete["awards"]:
        out[a["name"]] = out.get(a["name"], 0) + 1
    return out


def years(athlete, name):
    return [a["year"] for a in athlete["awards"] if a["name"] == name]


def test_every_fixture_player_is_a_card():
    assert {c["name"] for c in CARDS} == set(PAGES)
    assert {c["qid"] for c in CARDS} == {p["qid"] for p in PAGES.values()}


# What the approved cards show, written by hand from cards.jpg / cards.json (not from the reader).
@pytest.mark.parametrize("name, expected", [
    ("LeBron James", {"NBA champion": 4, "NBA Most Valuable Player": 4, "NBA All-Star": 22}),
    ("A'ja Wilson", {"WNBA champion": 3, "WNBA Most Valuable Player": 5, "WNBA All-Star": 8}),
    ("Aaron Judge", {"American League Most Valuable Player": 3, "MLB All-Star": 8}),
    ("Yoshinobu Yamamoto", {"World Series champion": 2, "MLB All-Star": 2, "NPB All-Star": 5}),
    ("Patrick Mahomes", {"Super Bowl champion": 3}),
    ("Myles Garrett", {"NFL Defensive Player of the Year": 2, "Pro Bowl": 7}),
    ("Carlos Alcaraz", {"Australian Open champion": 1, "French Open champion": 2, "Wimbledon champion": 2, "US Open champion": 2}),
    ("Iga Świątek", {"French Open champion": 4, "Wimbledon champion": 1, "US Open champion": 1}),
])
def test_honours_counts_of_the_cards(name, expected):
    found = counts(run(name)[0])
    assert {k: found.get(k, 0) for k in expected} == expected


def test_mahomes_super_bowls_are_the_years_they_were_played_in():
    assert years(run("Patrick Mahomes")[0], "Super Bowl champion") == ["2020", "2023", "2024"]  # LIV, LVII, LVIII


def test_template_years_are_what_a_reader_sees():
    athlete, _ = run("LeBron James")
    assert years(athlete, "NBA Most Valuable Player") == ["2009", "2010", "2012", "2013"]  # {{nbay|2008|end}}
    assert years(athlete, "NBA All-Star")[0] == "2005" and years(athlete, "NBA All-Star")[-1] == "2026"
    assert years(run("Myles Garrett")[0], "Pro Bowl") == ["2018", "2020", "2021", "2022", "2023", "2024", "2025"]


@pytest.mark.parametrize("name, file", [("LeBron James", "basketball"), ("Yoshinobu Yamamoto", "baseball"),
                                        ("Patrick Mahomes", "american_football")])
def test_awards_years_equal_the_approved_fixture_athletes(name, file):
    fixture = json.loads((MULTI / f"{file}.json").read_text(encoding="utf-8"))
    assert fixture["name"] == name
    athlete, _ = run(name)
    for award in {a["name"] for a in fixture["awards"]}:
        assert years(athlete, award) == [a["year"] for a in fixture["awards"] if a["name"] == award]


def test_counted_names_are_names_of_the_card_profiles():
    index = json.loads((MULTI / "index_example.json").read_text(encoding="utf-8"))
    counted = {n for sport in index["sports"] for p in sport.get("card_profiles", [])
               for t in p["tiles"] for n in t.get("awards", [])}
    for sport, table in sc.CANON.items():
        assert set(table.values()) <= counted, sport
    for name in counts(run("Yoshinobu Yamamoto")[0]):
        assert name in counted or name not in sc.CANON["baseball"].values()


def test_tennis_has_country_and_no_teams():
    athlete, flags = run("Iga Świątek")
    assert athlete["teams"] == [] and athlete["countries"] == ["Poland"] and athlete["positions"] == []
    assert run("Carlos Alcaraz")[0]["countries"] == ["Spain"]


def test_infobox_teams_with_qids_and_years():
    athlete, flags = run("LeBron James")
    assert [(t["team_id"], t["team_name"], t["start"][:4], t.get("end", "")[:4]) for t in athlete["teams"]] == [
        ("Q162990", "Cleveland Cavaliers", "2003", "2010"), ("Q169138", "Miami Heat", "2010", "2014"),
        ("Q162990", "Cleveland Cavaliers", "2014", "2018"), ("Q121783", "Los Angeles Lakers", "2018", "2026"),
        ("Q138089", "Philadelphia 76ers", "2026", "")]
    assert athlete["teams"][1]["start"] == "2010-07-10"  # same year as the infobox: Wikidata's finer date stays
    assert not [f for f in flags if f.startswith("teams:")]


def test_difference_with_wikidata_is_flagged_and_the_infobox_wins():
    athlete, flags = run("Myles Garrett")
    browns = next(t for t in athlete["teams"] if t["team_name"] == "Cleveland Browns")
    assert browns["end"] == "2025"
    assert "teams: Cleveland Browns is 2017–2025 in the infobox, 2017–present on Wikidata" in flags
    assert "teams: Los Angeles Rams 2026–present is only in the infobox" in flags
    athlete, flags = run("A'ja Wilson")
    assert years(athlete, "Best WNBA Player ESPY Award") == ["2023", "2024", "2026"]
    assert "awards: Best WNBA Player ESPY Award is 2023, 2024, 2026 in the infobox, 2023, 2024 on Wikidata" in flags


def test_wikidata_only_teams_stay_and_are_flagged():
    athlete, flags = run("Aaron Judge")
    assert "Fresno State Bulldogs baseball" in [t["team_name"] for t in athlete["teams"]]
    assert "teams: Fresno State Bulldogs baseball 2011–2013 is only on Wikidata" in flags


def test_position_from_the_infobox_only_when_wikidata_has_none():
    assert PAGES["Jasprit Bumrah"]["wikidata"]["positions"] == []
    assert run("Jasprit Bumrah")[0]["positions"] == ["bowler"]
    assert run("Virat Kohli")[0]["positions"] == ["batter"]  # Wikidata's, not "top-order batter"
    assert run("Virat Kohli", {**PAGES["Virat Kohli"]["wikidata"], "positions": []})[0]["positions"] == ["top-order batter"]
    assert run("LeBron James", {**PAGES["LeBron James"]["wikidata"], "positions": ["10", "guard-forward"]})[0]["positions"] \
        == ["small forward", "power forward"]
    athlete, flags = run("Myles Garrett")
    assert athlete["positions"] == ["defensive end"]
    assert "positions: outside linebacker in the infobox, defensive end on Wikidata" in flags


def test_article_is_added_to_sources():
    athlete, _ = run("Carlos Alcaraz")
    assert athlete["sources"] == ["https://en.wikipedia.org/wiki/Carlos_Alcaraz"]


# ---- the readers on their own

def test_years_of():
    problems = []
    assert sc.years_of("2018, 2019, 2021–2023", problems) == ["2018", "2019", "2021", "2022", "2023"]
    assert sc.years_of("2020−2022", problems) == ["2020", "2021", "2022"]
    assert sc.years_of("2010s", problems) == [] and not problems
    assert sc.years_of("1999–00", problems, "X") == [] and problems == ["X: season range '1999–00' is not read"]


def test_honours_never_invent_a_year():
    problems = []
    text = "* 3× [[Foo Award]] (2019, 2021)\n* [[Bar Award]]\n* Baz record: 62\n* AP Athlete of the Decade (2010s)\n; Records\n* [[Qux]] (2020)"
    assert sc.honours("basketball", text, problems) == [{"name": "Foo Award", "year": "2019"}, {"name": "Foo Award", "year": "2021"}]
    assert problems == ["Foo Award: the infobox says 3×, but names 2 years"]


def test_baseball_all_star_follows_the_section():
    text = ";NPB\n*5× NPB All-Star (2018, 2019)\n;MLB\n* 2× All-Star (2025, 2026)\n;International\n* All-Star (2021)"
    assert [(a["name"], a["year"]) for a in sc.honours("baseball", text, [])] == [
        ("NPB All-Star", "2018"), ("NPB All-Star", "2019"), ("MLB All-Star", "2025"), ("MLB All-Star", "2026")]
    assert sc.honours("baseball", "*[[All-Star]] (2020)", []) == [{"name": "MLB All-Star", "year": "2020"}]


def test_slam_titles_ignore_other_results():
    params = {"french_open": "'''W''' (2020, 2022–2023)<br>F (2021)", "wimbledon": "WD (2019)", "us_open": "SF (2022)"}
    assert [(a["name"], a["year"]) for a in sc.slam_titles(params)] == [
        ("French Open champion", "2020"), ("French Open champion", "2022"), ("French Open champion", "2023")]


@pytest.mark.parametrize("text, expected", [
    ("2003–2010", ("2003", "2010")), ("2026–present", ("2026", None)), ("2008", ("2008", "2008")),
    ("2018−2019", ("2018", "2019")), ("1999–00", ("1999", "2000")), ("", (None, None))])
def test_spell_years(text, expected):
    assert sc.spell_years(text) == expected


def test_team_without_wikidata_item_is_left_out_and_named():
    spells = sc.infobox_teams("basketball", {"team1": "[[Nowhere Stars]]", "years1": "2001–2002"}, {}, problems := [])
    assert spells == [] and problems == ["team 'Nowhere Stars': no Wikidata item for 'Nowhere Stars'"]


def test_no_infobox():
    assert sc.read("tennis", "no box here") == ({}, ["no tennis infobox"])
    athlete = {"positions": [], "teams": [], "awards": []}
    assert sc.enrich(athlete, "tennis", {"title": "X", "wikitext": "none"}) == ["infobox: no tennis infobox"]


# ---- fetch.py

def test_fetch_calls_it_for_the_five_sports_only(tmp_path, monkeypatch):
    monkeypatch.setattr(fh, "CACHE_DIR", tmp_path / "cache")
    monkeypatch.setattr(fh, "ATHLETES_DIR", tmp_path / "athletes")
    entity = {"id": "Q1", "labels": {"en": {"value": "Test Player"}}, "claims": {},
              "sitelinks": {"enwiki": {"title": "Test Player"}}}
    monkeypatch.setattr(fh, "fetch_entity", lambda qid: entity)
    monkeypatch.setattr(fh, "fetch_labels", lambda ids: {})
    monkeypatch.setattr(fh, "fetch_summary", lambda title: {})
    monkeypatch.setattr(fh, "fetch_article_text", lambda title: "")
    calls = []

    def fake(athlete, sport, title):
        calls.append((sport, title))
        athlete["countries"] = ["Spain"]
        return ["countries: test flag"]

    import sport_career
    monkeypatch.setattr(sport_career, "enrich_from_wikipedia", fake)
    sports = [{"id": "soccer"}, {"id": "tennis"}]
    fh.fetch_athlete("Q1", sports, sport="soccer")
    assert calls == []
    fh.fetch_athlete("Q1", sports, sport=None)
    assert calls == []
    athlete = fh.fetch_athlete("Q1", sports, sport="tennis")
    assert calls == [("tennis", "Test Player")] and athlete["countries"] == ["Spain"]
    saved = json.loads((tmp_path / "athletes" / "tennis" / "Q1.json").read_text())
    assert "countries: test flag" in saved["review"]["flags"] and "no_teams" not in saved["review"]["flags"]

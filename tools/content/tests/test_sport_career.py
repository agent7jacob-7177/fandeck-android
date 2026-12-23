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


@pytest.mark.parametrize("text, expected", [  # every form found on the pages of the 300 star players
    ("2003–2010", [("2003", "2010")]), ("2026–present", [("2026", None)]), ("2008", [("2008", "2008")]),
    ("2018−2019", [("2018", "2019")]), ("1999–00", [("1999", "2000")]), ("2015–16", [("2015", "2016")]), ("", []),
    ("1984–1993, 1995–1998", [("1984", "1993"), ("1995", "1998")]),
    ("2017–2020, 2022", [("2017", "2020"), ("2022", "2022")]), ("2024; 2026", [("2024", "2024"), ("2026", "2026")]),
    ("2015/16", [("2015", "2016")]), ("1999/00", [("1999", "2000")]), ("2007/08–2018/19", [("2007", "2019")]),
    ("2019/20–2023", [("2019", "2023")]), ("2020/21–present", [("2020", None)]),
    ("2014/15–2016/17, 2024/25–present", [("2014", "2017"), ("2024", None)]),
    ("2023-2024", [("2023", "2024")]), ("2026 - present", [("2026", None)]), ("2023–Present", [("2023", None)]),
    ("2026–", [("2026", None)]), ("2025-", [("2025", None)])])
def test_spell_years(text, expected):
    assert sc.spell_years(text) == expected


def test_two_stays_at_one_team_are_two_spells():
    params = {"team1": "[[Chicago Bulls]]", "years1": "1984–1993,<br />1995–1998"}
    spells = sc.infobox_teams("basketball", params, {"Chicago Bulls": "Q128109"}, problems := [])
    assert [(s["start"], s["end"]) for s in spells] == [("1984", "1993"), ("1995", "1998")]
    assert problems == []


def test_years_that_are_not_read_are_named():
    params = {"club1": "[[Example Club]]", "year1": "2015–2017, summer 2019"}
    spells = sc.infobox_teams("cricket", params, {"Example Club": "Q1"}, problems := [])
    assert len(spells) == 1 and "not read in full" in problems[0]


def test_offseason_only_team_is_left_out():
    rows = sc.team_rows("american_football", {"teams": "* [[Seattle Seahawks]] (2004)\n* [[Denver Broncos]] (2005)*"})
    assert [r[0] for r in rows] == ["Seattle Seahawks"]


@pytest.mark.parametrize("text, expected", [
    ("[[Serbia and Montenegro]] (2003–2006)<br>[[Serbia]] (2006–present)", "Serbia"),
    ("[[Russia]] (2014–2018)<br>[[Kazakhstan]] (2018–)", "Kazakhstan"),
    ("[[Great Britain Davis Cup team|Great Britain]]", "Great Britain"), ("", "")])
def test_current_country(text, expected):
    assert sc.current_country(text) == expected


@pytest.mark.parametrize("heading", ["; As coach:", "'''As assistant coach:'''", "'''NASCAR team owner:'''", ";NFL records"])
def test_only_honours_as_a_player_count(heading):
    text = f"'''As player:'''\n* NBA champion (1971)\n{heading}\n* 2× NBA champion (2009, 2010)"
    assert sc.honours("basketball", text, []) == [{"name": "NBA champion", "year": "1971"}]


def test_bold_league_headings_are_sections():
    text = "'''NPB'''\n* 2× All-Star (1994, 1995)\n'''MLB'''\n* All-Star (2001)"
    assert [a["name"] for a in sc.honours("baseball", text, [])] == ["NPB All-Star", "NPB All-Star", "MLB All-Star"]


@pytest.mark.parametrize("text, expected", [
    ("[[St. Louis Rams|St. Louis]] / [[Los Angeles Rams]]", "Los Angeles Rams"),
    ("[[Seattle SuperSonics]] / <br />[[Oklahoma City Thunder]]", "Oklahoma City Thunder"),
    ("[[Boston Celtics]]", "Boston Celtics")])
def test_a_club_that_moved_has_its_name_of_today(text, expected):
    assert sc.first_link(text) == expected


def test_mvp_without_a_league_is_counted_once():
    awards = sc.honours("baseball", ";MLB\n* 4× MVP (2021, 2023–2025)\n;NPB\n* MVP (2016)", [])
    assert [a["year"] for a in awards if a["name"] == sc.MLB_MVP] == ["2021", "2023", "2024", "2025"]
    wikidata = [{"name": n, "year": y} for n, y in zip(sc.LEAGUE_MVPS, ("2021", "2024"))]
    merged = sc.merge_awards("baseball", wikidata, awards, [])
    assert not [a for a in merged if a["name"] in sc.LEAGUE_MVPS]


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


def test_national_cricket_side_comes_from_country_and_span():
    params = {"female": "true", "country": "India", "international_span": "2013–Present", "country2": "Barbados"}
    assert sc.national_cricket_rows(params) == [("India women's cricket team", "India", "2013–Present")]
    spells = sc.infobox_teams("cricket", params, {"India women's cricket team": "Q6019705"}, problems := [])
    assert spells == [{"team_id": "Q6019705", "team_name": "India women's cricket team", "kind": "national",
                       "start": "2013", "loan": False, "stats": {}}]
    assert problems == []


def test_wrong_national_side_on_wikidata_is_left_out():
    text = "{{Infobox cricketer\n| female = true\n| country = England\n| international = true\n| international_span = 2013–present\n}}"
    athlete = {"countries": ["Japan"], "positions": [], "teams": [
        {"team_id": "Q1", "team_name": "Japan national cricket team", "kind": "national", "stats": {}},
        {"team_id": "Q2", "team_name": "Surrey Stars", "kind": "club", "stats": {}}]}
    page = {"wikitext": text, "title": "Example"}
    flags = sc.enrich(athlete, "cricket", page, lambda x: x, lambda titles: {"England women's cricket team": "Q5378062"})
    assert athlete["countries"] == ["England"]
    assert [t["team_name"] for t in athlete["teams"] if t["kind"] == "national"] == ["England women's cricket team"]
    assert any("Japan national cricket team" in f and "left out" in f for f in flags)


def test_domestic_side_of_a_country_is_a_club():
    params = {"club1": "[[Barbados women's national cricket team|Barbados]]", "year1": "2010–present"}
    spells = sc.infobox_teams("cricket", params, {"Barbados women's national cricket team": "Q4858985"}, [])
    assert [s["kind"] for s in spells] == ["club"]


def test_super_bowl_50_is_read():
    text = "* 2× [[Super Bowl champion]] ([[Super Bowl XLI|XLI]], [[Super Bowl 50|50]])"
    assert [a["year"] for a in sc.honours("american_football", text, [])] == ["2007", "2016"]


def test_wikidata_award_names_the_infobox_covers_are_left_out():
    wikidata = [{"name": "National Football League Most Valuable Player Award", "year": "2020"}, {"name": "Bert Bell Award", "year": "2020"}]
    flags = []
    merged = sc.merge_awards("american_football", wikidata, [{"name": "Pro Bowl", "year": "2019"}], flags)
    assert [a["name"] for a in merged] == ["Pro Bowl", "Bert Bell Award"] and "left out" in flags[0]
    assert sc.merge_awards("american_football", wikidata, [], []) == wikidata


def _spell(name, start=None, end=None, qid=None):
    return {"team_id": qid or name, "team_name": name, "kind": "club"} | ({"start": start} if start else {}) | ({"end": end} if end else {})


def test_wikidata_only_teams_that_mislead_are_left_out():
    wikidata = [_spell("Los Angeles Dodgers", "1947", "1956"), _spell("UCLA Bruins football"), _spell("KOBE CHIBEN", "2019"),
                _spell("Texas Tech Red Raiders baseball", "2015", "2016")]
    merged = sc.merge_teams(wikidata, [_spell("Brooklyn Dodgers", "1947", "1956")], [])
    assert {t["team_name"] for t in merged} == {"Brooklyn Dodgers", "Texas Tech Red Raiders baseball"}


@pytest.mark.parametrize("known, infobox, expected", [
    ("Chiriquí Province", "[[Glasgow]], Scotland", "Glasgow"), ("Mumbai", "[[Bombay]], India", "Mumbai"),
    ("Holguin", "[[Holguín]], Cuba", "Holguin"), (None, "[[Rikuzentakata]], Iwate, Japan", "Rikuzentakata"), ("Oslo", "", "Oslo")])
def test_birth_place(known, infobox, expected):
    assert sc.birth_place(known, infobox) == expected


@pytest.mark.parametrize("sport, box, known, expected", [
    ("baseball", {"position": "[[Third baseman]]"}, ["shortstop"], ["third baseman"]),
    ("baseball", {"position": "[[Left fielder]] / [[Designated hitter]]"}, ["catcher"], ["left fielder", "designated hitter"]),
    ("baseball", {"position": "[[Pitcher]]"}, ["two-way player"], ["two-way player"]),
    ("basketball", {"position": "Consultant", "career_position": "[[Small forward]] / [[Power forward (basketball)|Power forward]]"},
     ["power forward"], ["small forward", "power forward"]),
    ("basketball", {}, ["center"], ["center"]), ("tennis", {"position": "center"}, [], [])])
def test_positions_of_the_infobox(sport, box, known, expected):
    assert sc.positions(sport, box, known) == expected

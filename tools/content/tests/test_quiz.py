"""quiz.py against the contract's test cases (docs/QUIZ.md section 7), on a recorded copy of the packs.

The committed question files are checked for their own shape only, never against the live packs: the daily
numbers change those, and that must not fail a pull request.
"""
import copy
import datetime
import json
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import quiz  # noqa: E402

FIXTURES = Path(__file__).parent / "fixtures" / "quiz"
TODAY = datetime.date(2027, 1, 1)
LISTS = quiz.load_lists()


def pack(sport):
    return json.loads((FIXTURES / f"{sport}.json").read_text(encoding="utf-8"))


def build(sport, lists=LISTS, packed=None):
    state = quiz.Sport(sport, packed or pack(sport), lists, TODAY)
    return state, state.build()


@pytest.fixture(scope="module")
def built():
    return {sport: build(sport) for sport in quiz.SPORTS}


def player(sport, name, packed=None):
    return next(a for a in (packed or pack(sport))["athletes"] if name in a["name"])


def clubs(sport):
    return quiz.Clubs(LISTS["clubs"][sport])


def rows(sport, name):
    return [(r["year"], r["name"]) for r in quiz.moves(player(sport, name), clubs(sport))]


def questions(built, sport, name, kind):
    pid = player(sport, name)["id"]
    return [q for q in built[sport][1]["questions"] if q["player"] == pid and q["type"] == kind]


def blank_years(built, sport, name):
    return [q["year"] for q in sorted(questions(built, sport, name, "club_blank"), key=lambda q: q["year"])]


def award(built, sport, name, group):
    return [q for q in questions(built, sport, name, "award_year_blank") if q["award"]["group"] == group]


def teammates(sport, a, b):
    return sorted((club, spans[0]) for club, spans in
                  quiz.together(player(sport, a), player(sport, b), clubs(sport)).items())


# ── moves (D1 to D6) ────────────────────────────────────────────────────────


def test_a_return_is_its_own_move():
    assert rows("basketball", "LeBron") == [
        (2003, "Cleveland Cavaliers"), (2010, "Miami Heat"), (2014, "Cleveland Cavaliers"),
        (2018, "Los Angeles Lakers"), (2026, "Philadelphia 76ers")]


def test_spells_that_follow_each_other_are_one():
    assert [y for y, _ in rows("soccer", "Salah")] == [2010, 2012, 2014, 2015, 2015, 2017, 2026]
    assert [y for y, _ in rows("soccer", "Mbapp")] == [2015, 2017, 2024]


def test_two_clubs_in_a_year_are_not_joined():
    assert rows("baseball", "Verlander") == [
        (2005, "Detroit Tigers"), (2017, "Houston Astros"), (2023, "Houston Astros"), (2023, "New York Mets"),
        (2025, "San Francisco Giants"), (2026, "Detroit Tigers")]


def test_youth_and_college_teams_are_left_out():
    assert rows("soccer", "Yamal") == [(2023, "FC Barcelona")]
    assert "Texas" not in " ".join(name for _, name in rows("basketball", "Durant"))


def test_durant_2007_was_seattle(built):
    assert rows("basketball", "Durant")[0] == (2007, "Seattle SuperSonics")
    asked = next(q for q in questions(built, "basketball", "Durant", "club_blank") if q["year"] == 2007)
    assert asked["answer"] == {"club": "Q180950", "name": "Seattle SuperSonics"}
    assert "Oklahoma City Thunder" not in [w["name"] for w in asked["wrong"]]


def test_kohli_joined_bangalore_not_bengaluru(built):
    asked = next(q for q in questions(built, "cricket", "Kohli", "club_blank") if q["year"] == 2008)
    assert asked["answer"] == {"club": "Q1156897", "name": "Royal Challengers Bangalore"}


def test_one_club_under_two_ids_is_one_club():
    sport = clubs("baseball")
    assert sport.canonical("Q131926583") == "Q504339"
    assert sport.name("Q131926583", 2013, "Oakland Athletics") == "Oakland Athletics"


# ── blanks (D7 to D16) ──────────────────────────────────────────────────────


def test_club_blanks(built):
    assert blank_years(built, "basketball", "LeBron") == [2010, 2018, 2026]
    assert blank_years(built, "soccer", "Courtois") == [2009, 2018]  # 2011: Atlético (loan) and Chelsea
    assert blank_years(built, "baseball", "Verlander") == [2025]
    assert blank_years(built, "soccer", "Yamal") == []
    assert blank_years(built, "cricket", "Suryakumar") == [2009, 2010]  # 2014: the photo credit names the club


def test_the_photo_credit_is_the_reason_for_suryakumar(built):
    pid = player("cricket", "Suryakumar")["id"]
    assert (f"cricket-{pid}-club-2014-Q1156894", "club: the photo credit names the answer") in built["cricket"][0].dropped


def test_a_wrong_club_was_never_the_players(built):
    for sport, (state, data) in built.items():
        for q in (q for q in data["questions"] if q["type"] == "club_blank"):
            had = quiz.all_clubs(state.players[q["player"]], state.clubs)
            assert not had & {w["club"] for w in q["wrong"]}, q["id"]


def test_ballon_dor_is_one_award_for_messi(built):
    asked = award(built, "soccer", "Messi", "ballon_dor")
    assert sorted(q["answer"]["year"] for q in asked) == [2009, 2010, 2011, 2012, 2015, 2019, 2021, 2023]
    wrong = {w["year"] for q in asked for w in q["wrong"]}
    assert wrong <= {2004, 2005, 2006, 2007, 2017, 2025, 2026}


def test_ohtani_and_judge_won_the_same_award(built):
    ohtani, judge = award(built, "baseball", "Ohtani", "mvp"), award(built, "baseball", "Judge", "mvp")
    assert sorted(q["answer"]["year"] for q in ohtani) == [2016, 2021, 2023, 2024, 2025]
    assert sorted(q["answer"]["year"] for q in judge) == [2022, 2024, 2025]
    assert ohtani[0]["award"] == judge[0]["award"]
    assert {"Major League Baseball Most Valuable Player", "American League Most Valuable Player",
            "National League Most Valuable Player"} <= set(judge[0]["award"]["names"])
    assert {w["year"] for q in judge for w in q["wrong"]} <= set(range(2016, 2021))


def test_two_wins_in_a_year_are_not_asked():
    lists = copy.deepcopy(LISTS)
    lists["awards"]["soccer"] = [{"group": "month", "title": "La Liga Player of the Month",
                                  "names": ["La Liga Player of the Month"]}]
    state, data = build("soccer", lists)
    yamal = player("soccer", "Yamal")["id"]
    assert f"soccer-{yamal}-award-month-2025" not in [q["id"] for q in data["questions"]]
    assert (f"soccer-{yamal}-award-month-2025", "award: two wins in that year") in state.dropped


def test_a_win_without_a_year_drops_the_award(built):
    haaland = player("soccer", "Haaland")["id"]
    assert award(built, "soccer", "Haaland", "golden_boy") == []
    assert (f"soccer-{haaland}-award-golden_boy", "award: a win without a year") in built["soccer"][0].dropped


def test_the_right_year_is_first_middle_and_last(built):
    places = [sorted([q["answer"]["year"]] + [w["year"] for w in q["wrong"]]).index(q["answer"]["year"])
              for _, data in built.values() for q in data["questions"] if q["type"] == "award_year_blank"]
    assert min(places.count(p) for p in (0, 1, 2)) > len(places) / 5


def test_a_world_cup_award_is_asked_among_world_cup_years(built):
    asked = award(built, "soccer", "Messi", "world_cup_golden_ball")
    assert sorted(q["answer"]["year"] for q in asked) == [2014, 2022]
    assert {w["year"] for q in asked for w in q["wrong"]} <= {2006, 2010, 2018, 2026}


def test_an_award_the_cards_hold_only_partly_is_not_asked_or_is_flagged(built):
    # Messi also won Argentina's award in 2022, 2023 and 2026, which his card does not say.
    assert award(built, "soccer", "Messi", "argentina_footballer") == []
    for sport in ("soccer", "cricket"):
        state, data = built[sport]
        assert all(q["id"] in state.flags for q in data["questions"] if q["type"] == "award_year_blank")


def test_only_cricket_clubs_are_cricket_clubs():
    listed = clubs("cricket").by_id
    assert [listed[c]["senior"] for c in ("Q1321565", "Q15668112", "Q2936203")] == [False] * 3


def test_a_reviewer_can_reject_a_question():
    lists = copy.deepcopy(LISTS)
    rejected = f"basketball-{player('basketball', 'LeBron')['id']}-club-2010-Q169138"
    lists["dropped"] = {"questions": {rejected: "the shirt shows it"}}
    state, data = build("basketball", lists)
    assert rejected not in [q["id"] for q in data["questions"]]
    assert (rejected, "rejected in review: the shirt shows it") in state.dropped


# ── teammates (D17 to D24) ──────────────────────────────────────────────────


@pytest.mark.parametrize("sport, a, b, expected", [
    ("soccer", "Haaland", "Bellingham", [("Q41420", (2020, 2022))]),
    ("soccer", "Zidane", "Buffon", []),  # Zidane left Juventus the year Buffon came
    ("soccer", "Courtois", "De Bruyne", [("Q216032", (2009, 2011))]),  # not Chelsea: both were out on loan
    ("soccer", "Courtois", "Salah", [("Q9616", (2014, 2015))]),
    ("american_football", "Mahomes", "Kelce", [("Q223522", (2017, quiz.OPEN))]),
    ("cricket", "Kohli", "Mandhana", []),
    ("basketball", "Durant", "Harden", [("Q180950", (2009, 2012)), ("Q572134", (2021, 2022))]),
])
def test_together(sport, a, b, expected):
    assert teammates(sport, a, b) == expected


def test_no_guest_question_across_mens_and_womens_sides(built):
    sides = LISTS["sides"]["cricket"]
    for q in (q for q in built["cricket"][1]["questions"] if q["type"] == "guest"):
        assert len({sides[p] for p in [q["player"]] + [c["player"] for c in [q["answer"]] + q["wrong"]]}) == 1, q["id"]


def test_buttler_and_mandhana_shared_a_club_id_but_not_a_side(built):
    buttler, mandhana = player("cricket", "Buttler")["id"], player("cricket", "Mandhana")["id"]
    assert (f"cricket-{buttler}-guest-{mandhana}-Q85783571", "guest: men's and women's sides") in built["cricket"][0].dropped


def test_a_wrong_guest_was_not_there_with_the_pin(built):
    for sport, (state, data) in built.items():
        for q in (q for q in data["questions"] if q["type"] == "guest"):
            pin = state.players[q["player"]]
            for wrong in q["wrong"]:
                spans = quiz.together(pin, state.players[wrong["player"]], state.clubs)
                assert q["club"]["club"] not in spans, q["id"]


# ── the files, the phone's check ────────────────────────────────────────────


def test_no_answer_stands_in_the_photo_credit(built):
    for sport, (state, data) in built.items():
        for q in data["questions"]:
            credit = (state.players[q["player"]].get("photo") or {}).get("credit") or ""
            name = q["answer"].get("name")
            assert not (name and quiz.contains_name(credit, name)), q["id"]


def test_built_questions_pass_the_phone_check_and_the_format(built):
    for sport, (state, data) in built.items():
        assert quiz.unusable(data, sport) == []
        assert json.loads(quiz.dump(data)) == data
        reader = quiz.Clubs(data["clubs"])  # the app has only what the file carries
        assert [q["id"] for q in data["questions"] if quiz.outdated(q, state.players, reader)] == []


def lebron_2010(built):
    return next(q for q in questions(built, "basketball", "LeBron", "club_blank") if q["year"] == 2010)


@pytest.mark.parametrize("spell, passed_over", [
    ({"team_id": "Q131371", "team_name": "Boston Celtics", "start": "2027"}, True),  # a wrong choice became true
    ({"team_id": "Q169138", "team_name": "Miami Heat", "start": "2027"}, True),  # a return
    ({"team_id": "Q128109", "team_name": "Chicago Bulls", "start": "2010"}, True),  # a second move in 2010
    ({"team_id": "Q128109", "team_name": "Chicago Bulls", "start": "2027"}, False),
])
def test_a_changed_card(built, spell, passed_over):
    question = lebron_2010(built)
    question["wrong"] = [{"club": "Q131371", "name": "Boston Celtics"}, {"club": "Q159729", "name": "Spurs"}]
    packed = pack("basketball")
    player("basketball", "LeBron", packed)["teams"].append({"kind": "club", "loan": False, **spell})
    players = {a["id"]: a for a in packed["athletes"]}
    assert bool(quiz.outdated(question, players, clubs("basketball"))) is passed_over


def write_repo(tmp_path, built, change=None):
    quiz_dir, v1 = tmp_path / "quiz", tmp_path / "v1"
    quiz_dir.mkdir()
    for sport, (_, data) in built.items():
        (quiz_dir / f"{sport}.json").write_text(quiz.dump(data), encoding="utf-8")
        path = quiz.pack_path(v1, sport)
        path.parent.mkdir(parents=True)
        packed = pack(sport)
        if change:
            change(sport, packed)
        path.write_text(json.dumps(packed), encoding="utf-8")
    return quiz_dir, v1


def test_check_reports_an_outdated_question_and_still_succeeds(tmp_path, built, monkeypatch, capsys):
    def transfer(sport, packed):
        if sport == "basketball":
            player(sport, "LeBron", packed)["teams"].append(
                {"team_id": "Q169138", "team_name": "Miami Heat", "kind": "club", "start": "2027", "loan": False})

    quiz_dir, v1 = write_repo(tmp_path, built, transfer)
    check = quiz.check
    monkeypatch.setattr(quiz, "check", lambda: check(quiz_dir, v1))
    assert quiz.main(["check"]) == 0
    assert "::warning::quiz: basketball-Q36159-club-2010-Q169138" in capsys.readouterr().out
    assert quiz.main(["check", "--strict"]) == 1


def test_check_fails_on_a_file_that_cannot_be_read(tmp_path, built):
    quiz_dir, v1 = write_repo(tmp_path, built)
    assert quiz.check(quiz_dir, v1) == ([], [])
    (quiz_dir / "cricket.json").write_text("{", encoding="utf-8")
    assert quiz.check(quiz_dir, v1)[0]


@pytest.mark.parametrize("sport", quiz.SPORTS)
def test_the_committed_file_can_be_used(sport):
    data = json.loads((quiz.QUIZ_DIR / f"{sport}.json").read_text(encoding="utf-8"))
    assert data["questions"]
    assert quiz.unusable(data, sport) == []


def test_every_listed_side_is_m_or_w():
    assert {side for sides in LISTS["sides"].values() for side in sides.values()} == {"m", "w"}
    assert all(entry.get("source", "").startswith("https://")
               for entries in LISTS["clubs"].values() for entry in entries if "names" in entry)


def test_youth_club_blanks_dropped_and_senior_debuts_kept(built):
    assert blank_years(built, "soccer", "Cristiano Ronaldo") == [2002, 2009, 2018, 2023]
    assert 1969 not in blank_years(built, "soccer", "Maradona")
    assert 1992 in blank_years(built, "soccer", "Maradona")
    assert 2016 in blank_years(built, "soccer", "Haaland")
    assert 2019 in blank_years(built, "soccer", "Bellingham")

    # Even with plenty of clubs present in 1969 and 2001-2026, Maradona 1969 and Putellas 2001/2006 are dropped.
    packed = pack("soccer")
    for side, cid, name in (("m", "Q900001", "Club M1"), ("m", "Q900002", "Club M2"),
                            ("w", "Q900003", "Club W1"), ("w", "Q900004", "Club W2")):
        packed["athletes"].append({
            "id": f"Q{cid[1:]}", "name": name, "sport": "soccer",
            "teams": [{"team_id": cid, "team_name": name, "kind": "club", "start": "1960", "end": "2027", "loan": False}],
            "awards": [],
        })
    lists = copy.deepcopy(LISTS)
    lists["sides"]["soccer"].update({"Q900001": "m", "Q900002": "m", "Q900003": "w", "Q900004": "w"})
    state, data = build("soccer", lists, packed)
    qids = {q["id"] for q in data["questions"]}
    assert "soccer-Q17515-club-1969-Q220621" not in qids
    assert sorted(q["year"] for q in data["questions"]
                  if q["player"] == "Q4721366" and q["type"] == "club_blank") == [2011, 2026]
    dropped = {qid: why for qid, why in state.dropped}
    assert "rejected in review" in dropped["soccer-Q17515-club-1969-Q220621"]
    assert "rejected in review" in dropped["soccer-Q4721366-club-2006-Q592748"]


def test_hayley_matthews_barbados_national_team_not_asked_as_club(built):
    assert clubs("cricket").by_id["Q106797855"]["senior"] is False
    assert 2010 not in blank_years(built, "cricket", "Hayley Matthews")


def test_parse_senior_rows_skips_youth_and_reserve_rows():
    wt = """{{Infobox football biography
| youth_years1 = 2006–2008
| youth_clubs1 = [[RCD Espanyol (women)|Espanyol]]
| years1 = 2008–2010
| clubs1 = [[RCD Espanyol (women)|Espanyol B]]
| years2 = 2010–2011
| clubs2 = [[RCD Espanyol (women)|Espanyol]]
| years3 = 2019
| clubs3 = → [[FC Barcelona Femení|Barcelona]] (loan)
| years4 = 2020–
| clubs4 = [[FC Barcelona|Barcelona]]
}}"""
    rows = quiz.parse_senior_rows(wt)
    assert rows == [
        {"start": 2010, "end": 2011, "team": "Espanyol", "link": "RCD Espanyol (women)"},
        {"start": 2019, "end": 2019, "team": "Barcelona", "link": "FC Barcelona Femení"},
        {"start": 2020, "end": quiz.OPEN, "team": "Barcelona", "link": "FC Barcelona"},
    ]


def test_check_fails_on_soccer_club_blank_without_matching_senior_row(tmp_path, built, monkeypatch):
    quiz_dir, v1 = write_repo(tmp_path, built)
    soccer_path = quiz_dir / "soccer.json"
    data = json.loads(soccer_path.read_text(encoding="utf-8"))
    data["questions"].append({
        "id": "soccer-Q11571-club-1992-Q3434146",
        "type": "club_blank",
        "player": "Q11571",
        "year": 1992,
        "answer": {"club": "Q3434146", "name": "CF Andorinha"},
        "wrong": [{"club": "Q8682", "name": "Real Madrid"}, {"club": "Q7156", "name": "FC Barcelona"}],
        "reveal": None,
    })
    soccer_path.write_text(quiz.dump(data), encoding="utf-8")
    broken, _ = quiz.check(quiz_dir, v1)
    assert any("soccer-Q11571-club-1992-Q3434146: no matching senior row" in b for b in broken)
    monkeypatch.setattr(quiz, "QUIZ_DIR", quiz_dir)
    monkeypatch.setattr(quiz, "V1_DIR", v1)
    assert quiz.main(["check"]) == 1


def test_check_lists_club_blanks_at_age_16_or_younger(tmp_path, built, monkeypatch, capsys):
    def with_births(sport, packed):
        if sport == "soccer":
            player(sport, "Haaland", packed)["birth_date"] = "2000-07-21"
            player(sport, "Bellingham", packed)["birth_date"] = "2003-06-29"

    quiz_dir, v1 = write_repo(tmp_path, built, with_births)
    young = quiz.young_club_blanks(quiz_dir, v1)
    assert any("Q28967995-club-2016-Q995313" in line and "age 16" in line for line in young)
    assert any("Q66241169-club-2019-Q19444" in line and "age 16" in line for line in young)
    monkeypatch.setattr(quiz, "QUIZ_DIR", quiz_dir)
    monkeypatch.setattr(quiz, "V1_DIR", v1)
    assert quiz.main(["check"]) == 0
    out = capsys.readouterr().out
    assert "club blanks at age 16 or younger" in out
    assert "Erling Haaland age 16 in 2016" in out
    assert "Jude Bellingham age 16 in 2019" in out


def test_check_flags_and_fails_on_national_team_asked_as_club(tmp_path, built):
    quiz_dir, v1 = write_repo(tmp_path, built)
    cricket_path = quiz_dir / "cricket.json"
    data = json.loads(cricket_path.read_text(encoding="utf-8"))
    data["clubs"] = [c for c in data["clubs"] if c["club"] != "Q106797855"]
    data["questions"].append({
        "id": "cricket-Q21621458-club-2010-Q106797855",
        "type": "club_blank",
        "player": "Q21621458",
        "year": 2010,
        "answer": {"club": "Q106797855", "name": "Barbados women's national cricket team"},
        "wrong": [{"club": "Q1378539", "name": "Mumbai cricket team"}, {"club": "Q3177444", "name": "Yorkshire County Cricket Club"}],
        "reveal": None,
    })
    cricket_path.write_text(quiz.dump(data), encoding="utf-8")
    broken, stale = quiz.check(quiz_dir, v1)
    assert any("national team asked as a club" in b for b in broken)
    assert any("Q106797855" in s and "national team" in s for s in stale)


def test_check_never_goes_online_by_itself(monkeypatch):
    def offline(*args, **kwargs):
        raise AssertionError("the check went online")

    monkeypatch.setattr(quiz.cs, "fetch_cached", offline)
    new = {"id": "Q999999", "name": "New Player", "sources": ["https://en.wikipedia.org/wiki/New_Player"]}
    assert "Q999999" not in quiz.load_soccer_senior({"Q999999": new})

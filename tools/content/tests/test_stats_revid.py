"""Running spells of players outside the featured pack, `stats_revid` and `--first-reading`."""
import copy
import json
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import build_pack as bp  # noqa: E402
import rebuild_extras as rx  # noqa: E402
import refresh_totals as rt  # noqa: E402
import stats_json as sj  # noqa: E402
import validate  # noqa: E402

LIMITS = (8, 10)


def _wiki(club=("122", "115"), national=None, years="2023–", revid=7):
    lines = ["{{Infobox football biography", f"| years1 = {years} | clubs1 = [[New FC]] | caps1 = {club[0]} | goals1 = {club[1]}"]
    if national:
        lines.append(f"| nationalyears1 = 2020– | nationalteam1 = [[Spain]] | nationalcaps1 = {national[0]} "
                     f"| nationalgoals1 = {national[1]}")
    return {"wikitext": "\n".join(lines + ["}}"]), "revid": revid, "timestamp": "2026-12-21T10:00:00Z"}


def _athlete(club=(121, 113), national=None, **extra):
    def spell(team_id, kind, start, numbers):
        stats = {k: v for k, v in zip(("appearances", "goals"), numbers) if v is not None}
        return {"team_id": team_id, "team_name": {"club": "New F.C.", "national": "Spain men's national football team"}[kind], "kind": kind, "start": start, "loan": False,
                "stats": stats}

    teams = [spell("Q2", "club", "2023", club)]
    if national:
        teams.append(spell("Q3", "national", "2020", national))
    return dict({"id": "Q1", "name": "P", "teams": teams}, **extra)


def _stats(athlete, i=0):
    return athlete["teams"][i]["stats"]


def test_a_spell_outside_the_featured_pack_follows_the_infobox():
    athlete = _athlete()
    changes, held = rt.refresh_spells(athlete, None, _wiki(), LIMITS)
    assert (len(changes), held) == (1, [])
    assert _stats(athlete) == {"appearances": 122, "goals": 115}
    assert athlete["stats_revid"] == 7


@pytest.mark.parametrize("first", [False, True])
def test_after_a_transfer_the_new_clubs_numbers_stay_off_the_old_spell(first):
    athlete = _athlete()
    assert rt.refresh_spells(athlete, None, _wiki(years="2026–"), LIMITS, first) == ([], [])
    assert athlete == _athlete()


def test_a_move_within_the_same_year_keeps_the_new_teams_numbers_off_the_old_spell():
    athlete = _athlete(stats_revid=3)
    wiki = _wiki()
    wiki["wikitext"] = wiki["wikitext"].replace("[[New FC]]", "[[Everton F.C.|Everton]]")
    before = copy.deepcopy(athlete)
    changes, held = rt.refresh_spells(athlete, None, wiki, LIMITS, True)
    assert (changes, held) == ([], ["P New F.C.: the infobox row is Everton"])
    assert athlete == before


@pytest.mark.parametrize("kind, spell, team, link, same", [
    ("club", "Crystal Palace F.C.", "Everton", "Everton F.C.", False),
    ("club", "Royal Antwerp F.C.", "Sunderland", "Sunderland A.F.C.", False),
    ("club", "Manchester City F.C.", "Hull City", "Hull City A.F.C.", False),
    ("club", "Manchester City F.C.", "Manchester United", None, False),
    ("club", "Real Madrid CF", "Atlético Madrid", None, False),
    ("club", "Real Betis Balompié", "Betis", "Real Betis", True),
    ("club", "N.E.C.", "NEC", "NEC Nijmegen", True),
    ("club", "Red Bull New York", "New York Red Bulls", None, True),
    ("club", "FK Crvena zvezda", "Red Star Belgrade", None, True),
    ("national", "Costa Rica men's national football team", "Panama", None, False),
    ("national", "Spain men's national football team", "Spain U21", None, False),
    ("national", "Guinea men's national football team", "Guinea-Bissau", None, False),
    ("national", "Canadian men's national soccer team", "Canada", None, True),
    ("national", "Czechia men's national football team", "Czech Republic", None, True),
])
def test_same_team(kind, spell, team, link, same):
    assert rt.same_team({"kind": kind, "team_name": spell}, {"team": team, "link": link}) is same


@pytest.mark.parametrize("club", [("100", "120"), ("140", "110"), ("", "130"), ("200", "")])
def test_a_drop_or_unreadable_number_is_held_on_a_first_reading(club):
    athlete = _athlete()
    changes, held = rt.refresh_spells(athlete, None, _wiki(club), LIMITS, True)
    assert (changes, len(held)) == ([], 1)
    assert athlete == _athlete()


@pytest.mark.parametrize("club", [("150", "130"), ("121", "115")])
def test_a_first_reading_accepts_a_rise_and_goals_without_a_match_once(club):
    athlete = _athlete()
    assert len(rt.refresh_spells(athlete, None, _wiki(club), LIMITS)[1]) == 1
    changes, held = rt.refresh_spells(athlete, None, _wiki(club), LIMITS, True)
    assert (len(changes), held) == (1, [])
    later = _wiki(("190", "140"))
    assert len(rt.refresh_spells(athlete, None, later, LIMITS, True)[1]) == 1


def test_numbers_the_infobox_does_not_give_are_left_out():
    athlete = _athlete(club=(None, None))
    rt.refresh_spells(athlete, None, _wiki(("12", "")), LIMITS)
    assert _stats(athlete) == {"appearances": 12}


def test_unreadable_goals_of_a_spell_without_goals_do_not_crash():
    athlete = _athlete(club=(10, None))
    assert rt.refresh_spells(athlete, None, _wiki(("10", "")), LIMITS) == ([], [])


def test_a_held_spell_beside_a_matched_one_leaves_stats_revid():
    athlete = _athlete(national=(30, 5), stats_revid=3)
    changes, held = rt.refresh_spells(athlete, None, _wiki(national=("29", "5")), LIMITS)
    assert (len(changes), len(held)) == (1, 1)
    assert athlete["stats_revid"] == 3


def test_stats_revid_is_written_when_no_number_changed():
    athlete = _athlete(club=(122, 115))
    assert rt.refresh_spells(athlete, None, _wiki(), LIMITS) == ([], [])
    assert athlete["stats_revid"] == 7


def test_no_matched_spell_leaves_stats_revid_out():
    athlete = _athlete()
    rt.refresh_spells(athlete, None, _wiki(years="2026–"), LIMITS)
    assert "stats_revid" not in athlete


def test_a_spell_that_would_beat_the_all_competitions_goals_is_held():
    athlete = _athlete(all_competitions={"goals": 114})
    changes, held = rt.refresh_spells(athlete, None, _wiki(), LIMITS, True)
    assert (changes, len(held)) == ([], 1)
    assert _stats(athlete) == {"appearances": 121, "goals": 113}


def _entry():
    return {"revid": 3, "teams": [{"op": "update", "match": {"team_id": "Q2", "kind": "club", "start": "2023"},
                                   "stats": {"appearances": 121, "goals": 113}}]}


def test_the_override_revid_follows_a_reading_without_a_new_number():
    entry = _entry()
    assert rt.refresh_spells(_athlete(), entry, _wiki(("121", "113")), LIMITS) == ([], [])
    assert entry["revid"] == 7


def test_the_override_revid_stays_when_a_spell_is_held():
    entry = _entry()
    changes, held = rt.refresh_spells(_athlete(), entry, _wiki(("150", "130")), LIMITS, True)
    assert (changes, len(held), entry["revid"]) == ([], 1, 3)


TOTAL = {"goals": 40, "appearances": 100, "as_of": "2026-12-01", "revid": 5}


def _run(tmp_path, monkeypatch, athlete, wiki, parsed, *args):
    """main() over one player outside the featured pack; `parsed` is the article's career table."""
    drafts = tmp_path / "athletes"
    (drafts / "soccer").mkdir(parents=True)
    (drafts / "soccer-x").mkdir()
    (tmp_path / "pages").mkdir()
    path = drafts / "soccer-x" / "Q1.json"
    path.write_text(json.dumps(dict(athlete, links={"wikipedia": "https://en.wikipedia.org/wiki/P"})))
    (tmp_path / "pages" / "Q1.json").write_text(json.dumps(wiki))
    overrides = tmp_path / "soccer.json"
    overrides.write_text('{"athletes": {}}')
    monkeypatch.setattr(rt, "ATHLETES", drafts / "soccer")
    monkeypatch.setattr(rt, "OVERRIDES", overrides)
    monkeypatch.setattr(rt, "reviewed_league_appearances", dict)
    monkeypatch.setattr(rt.ac, "parse_career_stats", lambda *a, **k: parsed)
    monkeypatch.setattr(rt.ac, "missing_seasons", lambda *a: None)
    monkeypatch.setattr(rt.ac, "block", lambda p: dict(p, revid=wiki["revid"]))
    code = rt.main(["--all", "--pages", str(tmp_path / "pages"), *args])
    return code, json.loads(path.read_text())


def test_a_stats_revid_alone_is_written_but_is_no_change(tmp_path, monkeypatch, capsys):
    code, athlete = _run(tmp_path, monkeypatch, _athlete(club=(122, 115)), _wiki(), None)
    assert (code, athlete["stats_revid"], capsys.readouterr().out) == (0, 7, "")


def test_first_reading_lets_no_jump_of_all_competitions_through(tmp_path, monkeypatch):
    athlete = _athlete(club=(122, 115), all_competitions=dict(TOTAL, goals=120, appearances=130))
    jump = {"goals": 150, "appearances": 190, "as_of": "2026-12-20"}
    code, after = _run(tmp_path, monkeypatch, athlete, _wiki(), jump, "--first-reading")
    assert (code, after["all_competitions"]["goals"]) == (0, 120)


def test_a_new_total_does_not_end_the_first_reading(tmp_path, monkeypatch):
    athlete = _athlete(national=(8, 1), all_competitions=dict(TOTAL, goals=150, appearances=180))
    total = {"goals": 151, "appearances": 181, "as_of": "2026-12-20"}
    wiki = _wiki(("150", "130"), ("60", "9"))
    code, after = _run(tmp_path, monkeypatch, athlete, wiki, total, "--first-reading")
    assert (code, _stats(after), _stats(after, 1)) == (
        10, {"appearances": 150, "goals": 130}, {"appearances": 60, "goals": 9})


@pytest.mark.parametrize("args, printed", [([], False), (["--first-reading"], True)])
def test_held_spells_outside_the_featured_pack_are_named_with_first_reading(tmp_path, monkeypatch, capsys, args, printed):
    _run(tmp_path, monkeypatch, _athlete(), _wiki(("100", "113")), None, *args)
    assert ("HELD P New F.C." in capsys.readouterr().out) is printed


def _pack_athlete(**extra):
    return _athlete(sport="soccer", awards=[], sources=[], **extra)


def test_a_stats_revid_alone_does_not_change_an_extra_pack():
    assert not rx.update_athlete(_pack_athlete(), _pack_athlete(stats_revid=7), None)


def test_new_spell_numbers_reach_the_extra_pack_with_their_revision():
    pack = _pack_athlete()
    draft = _pack_athlete(club=(122, 115), stats_revid=7)
    assert rx.update_athlete(pack, draft, None)
    assert (_stats(pack), pack["stats_revid"]) == ({"appearances": 122, "goals": 115}, 7)


def test_a_pack_version_is_not_raised_for_stats_revid(tmp_path, monkeypatch):
    index = {"packs": [], "extra_packs": [{"sport": "soccer", "path": "soccer/x.json", "pack_version": 1}]}
    pack = {"pack_version": 1, "athletes": [_pack_athlete()]}
    files = {"index.json": index, "soccer/x.json": pack}
    (tmp_path / "soccer").mkdir()
    for name, data in files.items():
        (tmp_path / name).write_text(json.dumps(data))
    monkeypatch.setattr(rx, "V1_DIR", tmp_path)
    monkeypatch.setattr(rx, "INDEX_PATH", tmp_path / "index.json")
    monkeypatch.setattr(rx, "load_drafts", lambda sport: {"Q1": _pack_athlete(stats_revid=7)})
    monkeypatch.setattr(rx, "load_overrides", lambda sport: {})
    rx.main([])
    assert {name: json.loads((tmp_path / name).read_text()) for name in files} == files


@pytest.mark.parametrize("total, spells, expected", [(100, 200, 200), (200, 100, 200), (None, 100, 100)])
def test_the_file_carries_the_higher_revision_and_no_stats_revid(total, spells, expected):
    athlete = _athlete(stats_revid=spells)
    if total:
        athlete["all_competitions"] = dict(TOTAL, revid=total)
    entry = sj.record(athlete)
    assert (entry["revid"], "stats_revid" in entry) == (expected, False)


def test_the_file_needs_a_revision_above_the_packs_stats_revid():
    athlete = _athlete(stats_revid=200)
    older = {"revid": 200, "teams": []}
    assert sj.merge(athlete, older, {}) == athlete
    assert sj.merge(athlete, dict(older, revid=201), {})["teams"] == []


@pytest.mark.parametrize("value, ok", [(1, True), (0, False), (-3, False), ("7", False), (True, False), (None, False)])
def test_validate_wants_a_positive_integer(value, ok):
    problems = validate._validate_athlete(copy.deepcopy(_athlete(stats_revid=value)), "x")
    assert any("stats_revid" in p for p in problems) is not ok


def test_the_featured_pack_takes_the_override_revision():
    athletes = [{"id": "Q1"}, {"id": "Q2"}, {"id": "Q3"}]
    overrides = {"Q1": {"revid": 9}, "Q2": {"awards": []}}
    assert bp.with_stats_revid(athletes, overrides) == [{"id": "Q1", "stats_revid": 9}, {"id": "Q2"}, {"id": "Q3"}]


def test_the_stats_revid_row_of_the_docs_is_a_table_row():
    doc = (Path(__file__).resolve().parents[3] / "docs" / "DATA_FORMAT.md").read_text(encoding="utf-8")
    rows = [line for line in doc.splitlines() if "`stats_revid` |" in line]
    assert [line[:17] for line in rows] == ["| `stats_revid` |"]

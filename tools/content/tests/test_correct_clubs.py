import json
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import correct_clubs as cc  # noqa: E402
from overrides import validate_overrides  # noqa: E402

CLUBS = {"Gillingham F.C.": "Q1", "Brentford F.C.": "Q2", "Hull City A.F.C.": "Q3"}


def wikitext(*rows):
    lines = [f"| years{n} = {y}\n| clubs{n} = {t}\n| caps{n} = {a}\n| goals{n} = {g}"
             for n, (y, t, a, g) in enumerate(rows, 1)]
    return "{{Infobox football biography\n" + "\n".join(lines) + "\n}}"


ROWS = [("2014–2016", "[[Gillingham F.C.|Gillingham]]", 30, 1),
        ("2016–2024", "[[Brentford F.C.|Brentford]]", 100, 5),
        ("2024", "→ [[Hull City A.F.C.|Hull City]] (loan)", 10, 0),
        ("2024–", "[[Hull City A.F.C.|Hull City]]", 40, 2)]


def spell(item, name, start=None, end=None, **stats):
    out = {"team_id": item, "team_name": name, "kind": "club", "loan": False, "stats": stats}
    out.update({k: v for k, v in (("start", start), ("end", end)) if v})
    return out


def athlete(*teams, qid="Q100"):
    return {"id": qid, "name": "John Egan", "sport": "soccer", "teams": list(teams),
            "links": {"wikipedia": "https://en.wikipedia.org/wiki/John_Egan"}}


def run(player, *rows):
    wiki = {"wikitext": wikitext(*rows), "revid": 7, "timestamp": "2026-12-28T00:00:00Z"}
    items = {name: item for name, item in CLUBS.items()}
    names = {item: name for name, item in CLUBS.items()}
    change = cc.correct(player, wiki, items, names, {})
    return change and cc.apply_plan(player, change)["teams"]


def view(teams):
    return [(t["team_id"], t.get("start"), t.get("end"), t["loan"], t["stats"].get("appearances")) for t in teams]


def test_closes_the_old_spell_and_adds_the_clubs_after_it():
    player = athlete(spell("Q1", "Gillingham F.C.", "2014"))
    after = run(player, *ROWS)
    assert view(after) == [("Q1", "2014", "2016", False, 30), ("Q2", "2016", "2024", False, 100),
                           ("Q3", "2024", "2024", True, 10), ("Q3", "2024", None, False, 40)]
    assert run(dict(player, teams=after), *ROWS) is None


def test_an_old_spell_without_a_start_takes_the_rows():
    after = run(athlete(spell("Q1", "Gillingham F.C.")), *ROWS)
    assert view(after)[0] == ("Q1", "2014", "2016", False, 30)


def test_an_undated_current_spell_is_dated_not_doubled():
    after = run(athlete(spell("Q1", "Gillingham F.C.", "2014"), spell("Q3", "Hull City A.F.C.")),
                ROWS[0], ROWS[1], ROWS[3])
    assert [t["team_id"] for t in after] == ["Q1", "Q2", "Q3"]
    assert view(after)[2] == ("Q3", "2024", None, False, 40)


def test_a_loan_row_marks_the_packs_spell_as_a_loan():
    rows = [ROWS[0], ROWS[1], ("2018–2019", "→ [[Hull City A.F.C.|Hull City]] (loan)", 10, 0),
            ("2024–", "[[Leeds United F.C.|Leeds United]]", 40, 2)]
    player = athlete(spell("Q1", "Gillingham F.C.", "2014", "2016"), spell("Q2", "Brentford F.C.", "2016"),
                     spell("Q3", "Hull City A.F.C."))
    wiki = {"wikitext": wikitext(*rows), "revid": 7, "timestamp": "2026-12-28T00:00:00Z"}
    items = {**CLUBS, "Leeds United F.C.": "Q4"}
    names = {i: n for n, i in items.items()}
    change = cc.correct(player, wiki, items, names, {})
    after = cc.apply_plan(player, change)["teams"]
    assert [(t["team_id"], t["loan"]) for t in after] == [("Q1", False), ("Q2", False), ("Q3", True), ("Q4", False)]
    built = cc.apply_overrides(player, cc.override_entry(None, player, change, wiki))["teams"]
    assert sorted(view(built), key=str) == sorted(view(after), key=str)


@pytest.mark.parametrize("player, rows, reason", [
    (athlete(spell("Q1", "Gillingham F.C.", "2014"), dict(spell("Q1", "Gillingham F.C.", "2014"), loan=True)), ROWS,
     "two open spells of the pack fit this one row"),
    (athlete(spell("Q1", "Gillingham F.C.", "2013")), ROWS, "0 of 1 infobox rows"),
    (athlete(spell("Q1", "Gillingham F.C.")), [ROWS[0], ("2017–2018", ROWS[0][1], 3, 0), ROWS[3]], "2 of 2"),
    (athlete(spell("Q1", "Gillingham F.C.", "2014")), [ROWS[0], ("2016–2024", ROWS[1][1], "?", 5), ROWS[3]],
     "not a plain number"),
    (athlete(spell("Q1", "Gillingham F.C.", "2014", appearances=31)), ROWS, "fewer than"),
    (athlete(spell("Q1", "Gillingham F.C.", "2014")), [*ROWS, ("2026–", "→ [[Brentford F.C.]] (loan)", 1, 0)],
     "2 open club rows"),
    (athlete(spell("Q1", "Gillingham F.C.", "2014")), [ROWS[0], ("2016–2024", "Nowhere", 1, 0), ROWS[3]],
     "no link with a Wikidata item"),
    (athlete(), ROWS, "no senior club at all"),
    (dict(athlete(spell("Q1", "Gillingham F.C.", "2014")),
          all_competitions={"goals": 6, "league_goals": 6, "league_appearances": 180}), ROWS, "card goals would be 8"),
])
def test_a_player_in_doubt_is_left_alone(player, rows, reason):
    with pytest.raises(cc.LeftAlone, match=reason):
        run(player, *rows)


@pytest.mark.parametrize("featured", [False, True])
def test_the_command_writes_and_a_second_run_changes_nothing(tmp_path, monkeypatch, featured):
    def write(path, data):
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(data), encoding="utf-8")

    player = athlete(spell("Q1", "Gillingham F.C.", "2014"))
    content = tmp_path / "content"
    draft = content / "athletes" / ("soccer" if featured else "soccer-epl") / "Q100.json"
    write(draft, player)
    write(content / "overrides" / "soccer.json", {"schema_version": 1, "athletes": {}})
    write(content / "v1" / "index.json", {"packs": [], "extra_packs": [
        {"sport": "soccer", "pack_id": "soccer-epl", "path": "soccer/epl.json", "pack_version": 3}]})
    # Other players name the clubs, so nothing has to be looked up.
    others = athlete(*(spell(i, n, "2000", "2001") for n, i in CLUBS.items()), qid="Q200")
    del others["links"]
    write(content / "v1" / "soccer" / "epl.json", {"pack_version": 3, "athletes": [player, others]})
    pages = tmp_path / "pages"
    write(pages / "Q100.json", {"wikitext": wikitext(*ROWS), "revid": 7, "timestamp": "2026-12-28T00:00:00Z"})
    write(pages / "links.json", CLUBS)
    monkeypatch.setattr(cc, "ROOT", tmp_path)

    assert cc.main(["--pages", str(pages)]) == 10
    pack = json.loads((content / "v1" / "soccer" / "epl.json").read_text(encoding="utf-8"))
    assert pack["pack_version"] == 3
    assert len(pack["athletes"][0]["teams"]) == 4 and pack["athletes"][0]["stats_revid"] == 7
    overrides = json.loads((content / "overrides" / "soccer.json").read_text(encoding="utf-8"))["athletes"]
    saved = json.loads(draft.read_text(encoding="utf-8"))
    if featured:
        assert saved == player
        assert validate_overrides("soccer", {"Q100": player}, content / "overrides") == []
        assert view(cc.apply_overrides(player, overrides["Q100"])["teams"]) == view(pack["athletes"][0]["teams"])
    else:
        assert not overrides and saved["teams"] == pack["athletes"][0]["teams"]
    assert cc.main(["--pages", str(pages)]) == 0


def test_the_override_of_an_undated_current_spell_builds_the_same_spells():
    player = athlete(spell("Q1", "Gillingham F.C.", "2014"), spell("Q3", "Hull City A.F.C."))
    rows = [ROWS[0], ROWS[1], ROWS[3]]
    wiki = {"wikitext": wikitext(*rows), "revid": 7, "timestamp": "2026-12-28T00:00:00Z"}
    change = cc.correct(player, wiki, CLUBS, {i: n for n, i in CLUBS.items()}, {})
    entry = cc.override_entry(None, player, change, wiki)
    assert view(cc.apply_overrides(player, entry)["teams"]) == view(cc.apply_plan(player, change)["teams"])

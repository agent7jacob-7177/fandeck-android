"""Tests for tools/content/overrides.py and tools/content/career_stats.py (no network)."""
from __future__ import annotations

import json
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import career_stats as cs  # noqa: E402
import overrides as ov  # noqa: E402

ROOT = Path(__file__).resolve().parents[3]


def spell(team_id, kind="club", start="2010", end=None, stats=None, name="X"):
    s = {"team_id": team_id, "team_name": name, "kind": kind, "start": start, "loan": False, "stats": stats or {}}
    if end:
        s["end"] = end
    return s


def athlete():
    return {"id": "Q1", "name": "A", "teams": [
        spell("Q10", start="2005", end="2009", stats={"appearances": 5, "goals": 1}),
        spell("Q11", start="2009", end="2010"),
        spell("Q11", start="2009", end="2009"),
        spell("Q12", kind="national", start="2011", stats={}),
    ]}


def op(kind, **kw):
    return {"op": kind, "source": "infobox", "as_of": "2026-11-01", "note": "n", **kw}


def test_update_sets_stats_and_fields_on_a_copy():
    a = athlete()
    entry = {"teams": [op("update", match={"team_id": "Q12", "kind": "national", "start": "2011"},
                          stats={"appearances": 9, "goals": 2}, fields={"end": "2020"})]}
    out = ov.apply_overrides(a, entry)
    assert out["teams"][3]["stats"] == {"appearances": 9, "goals": 2} and out["teams"][3]["end"] == "2020"
    assert a["teams"][3]["stats"] == {} and "end" not in a["teams"][3]


def test_match_end_tells_duplicates_apart_and_remove_drops_one():
    out = ov.apply_overrides(athlete(), {"teams": [op("remove", match={"team_id": "Q11", "kind": "club", "start": "2009", "end": "2009"})]})
    assert [(t["team_id"], t.get("end")) for t in out["teams"]] == [("Q10", "2009"), ("Q11", "2010"), ("Q12", None)]


def test_ambiguous_or_missing_match_fails_loudly():
    for match in ({"team_id": "Q11", "kind": "club", "start": "2009"}, {"team_id": "Q99", "kind": "club", "start": "2009"}):
        with pytest.raises(ov.OverrideError):
            ov.apply_overrides(athlete(), {"teams": [op("remove", match=match)]})


def test_add_keeps_teams_sorted_by_start_and_undated_last():
    new = spell("Q13", kind="national", start="2007", stats={"appearances": 1})
    out = ov.apply_overrides(athlete(), {"teams": [op("add", team=new)]})
    assert [t["start"] for t in out["teams"]] == ["2005", "2007", "2009", "2009", "2011"]
    out = ov.apply_overrides(athlete(), {"teams": [op("add", team=spell("Q14", start="2030"))]})
    assert out["teams"][-1]["team_id"] == "Q14"


def test_no_entry_returns_the_athlete_unchanged():
    a = athlete()
    assert ov.apply_overrides(a, None) is a


def write_doc(tmp_path, ops, **entry):
    base = {"source_url": "https://en.wikipedia.org/wiki/A", "revid": 1, "revision_date": "2026-12-01", "retrieved": "2026-12-12", "teams": ops}
    (tmp_path / "soccer.json").write_text(json.dumps({"schema_version": 1, "athletes": {"Q1": {**base, **entry}}}))


def test_validate_accepts_a_good_file(tmp_path):
    write_doc(tmp_path, [op("update", match={"team_id": "Q12", "kind": "national", "start": "2011"}, stats={"appearances": 9, "goals": 2})])
    assert ov.validate_overrides("soccer", {"Q1": athlete()}, tmp_path) == []


@pytest.mark.parametrize("bad, text", [
    (op("update", match={"team_id": "Q12", "kind": "national", "start": "2011"}, stats={"appearances": -1}), "non-negative"),
    (op("update", match={"team_id": "Q12", "kind": "national", "start": "2011"}, stats={"caps": 3}), "non-negative"),
    (op("update", match={"team_id": "Q77", "kind": "national", "start": "2011"}, stats={"goals": 3}), "selects 0"),
    ({**op("update", match={"team_id": "Q12", "kind": "national", "start": "2011"}, stats={"goals": 3}), "source": "memory"}, "source must be"),
    ({**op("update", match={"team_id": "Q12", "kind": "national", "start": "2011"}, stats={"goals": 3}), "as_of": "last week"}, "as_of"),
    ({**op("update", match={"team_id": "Q12", "kind": "national", "start": "2011"}, stats={"goals": 3}), "note": ""}, "note"),
    (op("add", team=spell("Q5", kind="youth")), "kind club or national"),
])
def test_validate_rejects(tmp_path, bad, text):
    write_doc(tmp_path, [bad])
    assert any(text in p for p in ov.validate_overrides("soccer", {"Q1": athlete()}, tmp_path))


def test_validate_rejects_unknown_athlete_and_bad_source_fields(tmp_path):
    write_doc(tmp_path, [], source_url="http://x", revid="1")
    problems = ov.validate_overrides("soccer", {"Q1": athlete()}, tmp_path)
    assert any("source_url" in p for p in problems) and any("revid" in p for p in problems)
    assert any("no draft" in p for p in ov.validate_overrides("soccer", {}, tmp_path))


def test_the_shipped_overrides_apply_to_the_drafts_and_match_the_pack():
    drafts = {}
    for f in (ROOT / "content" / "athletes" / "soccer").glob("*.json"):
        d = json.loads(f.read_text(encoding="utf-8"))
        drafts[d["id"]] = d
    assert ov.validate_overrides("soccer", drafts) == []
    pack = json.loads((ROOT / "content" / "v1" / "soccer" / "pack.json").read_text(encoding="utf-8"))
    entries = ov.load_overrides("soccer")
    assert entries
    for a in pack["athletes"]:
        if a["id"] in entries:
            assert ov.apply_overrides(drafts[a["id"]], entries[a["id"]])["teams"] == a["teams"]


# --- infobox parser -------------------------------------------------------

WIKITEXT = """{{Short description|x}}
{{Infobox football biography
| name = Test Player
| years1 = 2000–2002 | clubs1 = [[A FC|A]] | caps1 = 16 | goals1 = 4
| years2 = 2002–
| clubs2 = → [[B FC]] (loan)
| caps2 = 1,203<ref name="x">{{cite web|url=http://e}}</ref>
| goals2 = [[List of goals|122]]
| years3 = 2010 | clubs3 = C | caps3 = ? | goals3 =
| national_years1 = 2002
| national_team1 = [[Brazil U19]]
| national_years2 = 2002–
| national_team2 = [[Brazil national team|Brazil]]
| national_caps2 = 214
| national_goals2 = {{0}}
| nationalteam3 = Old-style
| nationalcaps3 = 3
| club_update = 03:26, 8 November 2026 (UTC)
| national_team_update = 10 August 2024
}}
'''Test Player''' is a footballer."""


def test_parse_infobox_reads_clubs_national_and_dates():
    p = cs.parse_infobox(WIKITEXT)
    assert [(c["team"], c["apps"], c["goals"]) for c in p["clubs"]] == [("A", 16, 4), ("→ B FC (loan)", 1203, 122), ("C", None, None)]
    assert [(n["team"], n["apps"], n["goals"]) for n in p["national"]] == [("Brazil U19", None, None), ("Brazil", 214, None), ("Old-style", 3, None)]
    assert p["club_update"] == "03:26, 8 November 2026 (UTC)" and p["national_update"] == "10 August 2024"


def test_parse_infobox_without_a_box():
    assert cs.parse_infobox("no infobox here") == {"clubs": [], "national": []}


def test_title_from_url():
    assert cs.title_from_url("https://en.wikipedia.org/wiki/Marta_(footballer)") == "Marta_(footballer)"
    assert cs.title_from_url("https://en.wikipedia.org/wiki/Xavi_Hern%C3%A1ndez") == "Xavi_Hernández"


def _award(op_name, name, years):
    return {"op": op_name, "name": name, "years": years, "source_url": "https://en.wikipedia.org/wiki/X", "note": "n"}


def test_award_ops_add_missing_years_and_remove_wrong_ones():
    awards = [{"name": "Ballon d'Or", "year": "2008-12"}, {"name": "Golden Boot", "year": "2007"}, {"name": "Golden Shoe"}]
    entry = {"awards": [_award("add", "Ballon d'Or", ["2008", "2016"]), _award("remove", "Golden Boot", ["2007"]),
                        _award("add", "Golden Boot", ["2008"]), _award("add", "Golden Shoe", ["2014"]),
                        _award("remove", "Not there", ["2001"])]}
    assert ov.apply_award_overrides(awards, entry) == [
        {"name": "Ballon d'Or", "year": "2008-12"}, {"name": "Ballon d'Or", "year": "2016"},
        {"name": "Golden Boot", "year": "2008"}, {"name": "Golden Shoe", "year": "2014"}]
    assert len(awards) == 3 and ov.apply_award_overrides(awards, None) == awards


def test_award_ops_are_validated():
    assert ov._award_problems({"awards": [_award("add", "A", ["2016"])]}, "x") == []
    bad = {"op": "set", "name": "A", "years": [], "source_url": "http://x", "note": "n"}
    assert len(ov._award_problems({"awards": [bad]}, "x")) == 3

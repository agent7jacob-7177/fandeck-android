"""stats.json (docs/STATS_JSON.md) and the golden articles both parsers share."""
from __future__ import annotations

import json
import subprocess
import sys
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[3]
CONTENT = ROOT / "tools" / "content"
sys.path.insert(0, str(CONTENT))
import stats_fixtures as sf  # noqa: E402
import stats_json as sj  # noqa: E402

ARTICLES = {p.name: json.loads(p.read_text(encoding="utf-8")) for p in sorted(sf.FIXTURES.glob("*.json"))}


@pytest.fixture(scope="module")
def athletes():
    return sj.load_athletes()


@pytest.fixture(scope="module")
def text(athletes):
    return sj.dumps(sj.build(athletes))


@pytest.mark.parametrize("name", ARTICLES)
def test_python_parsers_give_the_recorded_numbers(name):
    article = ARTICLES[name]
    assert sf.expected(article) == article["expected"]


def test_fixtures_cover_the_cases():
    assert len(ARTICLES) >= 12
    expected = {name: a["expected"] for name, a in ARTICLES.items()}
    assert expected["timothy_fayulu.json"]["all_competitions"] is None
    assert "== Career statistics" not in ARTICLES["timothy_fayulu.json"]["wikitext"]
    assert expected["pele.json"]["all_competitions"] is None
    assert expected["marta_footballer.json"]["table_problem"]
    for name in ("antoine_semenyo.json", "mary_earps.json", "robert_lewandowski.json"):
        assert any(r["years"] == "2026–" for r in expected[name]["infobox"]["clubs"]), name
    assert not any(r["years"].endswith("–") for r in expected["gianluigi_buffon.json"]["infobox"]["clubs"])


def test_file_has_every_soccer_player_and_the_same_card_numbers(athletes, text):
    assert sj.problems(text, athletes) == []
    assert set(json.loads(text)["players"]) == set(athletes)


def test_file_is_stable_and_has_one_player_per_line(athletes, text):
    assert sj.dumps(sj.build(dict(reversed(athletes.items())))) == text
    lines = text.splitlines()
    assert len(lines) == len(athletes) + 2
    assert all(line.startswith('"Q') for line in lines[1:-1])


def test_check_reports_a_wrong_number_and_a_missing_player(athletes, text):
    doc = json.loads(text)
    qid = next(q for q, e in doc["players"].items() if "all_competitions" in e)
    doc["players"][qid]["all_competitions"]["goals"] += 1
    gone = next(q for q in doc["players"] if q != qid)
    del doc["players"][gone]
    found = sj.problems(json.dumps(doc), athletes)
    assert any(line.startswith(f"{qid}: the card") for line in found)
    assert f"{gone}: missing from the file" in found


def _athlete(revid=None):
    athlete = {"id": "Q1", "teams": [
        {"team_id": "Q9", "team_name": "Youth", "kind": "youth", "start": "2000", "loan": False, "stats": {}},
        {"team_id": "Q2", "team_name": "Club", "kind": "club", "start": "2004", "loan": False,
         "stats": {"goals": 5, "appearances": 10}}]}
    if revid:
        athlete["all_competitions"] = {"goals": 7, "appearances": 12, "as_of": "2026-01-01", "revid": revid}
    return athlete


def test_the_file_wins_only_with_a_newer_revision():
    newer = {"revid": 200, "teams": [{"i": "Q3", "s": "2026", "a": 1, "g": 1}]}
    merged = sj.merge(_athlete(100), newer, {"Q3": "New club"})
    assert [t["team_name"] for t in merged["teams"]] == ["Youth", "New club"]
    assert "all_competitions" not in merged  # one side only: the pack's total does not stay beside the file's spells
    for pack_revid, entry in ((200, newer), (300, newer), (None, {"teams": newer["teams"]}), (100, None)):
        athlete = _athlete(pack_revid)
        assert sj.merge(athlete, entry, {"Q3": "New club"}) == athlete


def test_only_soccer_and_the_featured_pack_wins(tmp_path):
    def pack(path, *players):
        (tmp_path / path).parent.mkdir(exist_ok=True)
        (tmp_path / path).write_text(json.dumps({"athletes": [{"id": i, "from": path} for i in players]}))

    pack("soccer/pack.json", "Q1")
    pack("soccer/b.json", "Q1", "Q2")
    pack("soccer/a.json", "Q2")
    (tmp_path / "index.json").write_text(json.dumps({
        "packs": [{"sport": "soccer", "path": "soccer/pack.json"}],
        "extra_packs": [{"sport": "soccer", "pack_id": i, "path": f"soccer/{i}.json"} for i in ("b", "a")],
        "sport_packs": [{"sport": "cricket", "pack_id": "c", "path": "cricket/stars.json"}]}))
    assert {q: a["from"] for q, a in sj.load_athletes(tmp_path).items()} == {"Q1": "soccer/pack.json", "Q2": "soccer/a.json"}


def test_an_unknown_stat_stops_the_build():
    athlete = _athlete()
    athlete["teams"][1]["stats"]["assists"] = 3
    with pytest.raises(ValueError, match="assists"):
        sj.record(athlete)


def test_command_line(tmp_path):
    script = str(CONTENT / "stats_json.py")
    run = subprocess.run([sys.executable, script, "--check"], cwd=tmp_path, capture_output=True, text=True)
    assert run.returncode == 0, run.stderr
    assert list(tmp_path.iterdir()) == []
    run = subprocess.run([sys.executable, script, "--out", "s.json", "--watch", "w.json"], cwd=tmp_path,
                         capture_output=True, text=True)
    assert run.returncode == 0, run.stderr
    assert set(json.loads((tmp_path / "w.json").read_text())) == set(json.loads((tmp_path / "s.json").read_text())["players"])


# ── stats_revid in record() and merge() ─────────────────────────────────────


def test_record_carries_stats_revid():
    """record() carries stats_revid from the athlete."""
    athlete = {"id": "Q1", "teams": [
        {"team_id": "Q2", "team_name": "Club", "kind": "club", "start": "2020", "loan": False,
         "stats": {"goals": 10, "appearances": 50}}
    ], "stats_revid": 123}
    entry = sj.record(athlete)
    assert entry["stats_revid"] == 123


def test_record_no_stats_revid_when_unset():
    """record() leaves out stats_revid when it is not set."""
    athlete = {"id": "Q1", "teams": [
        {"team_id": "Q2", "team_name": "Club", "kind": "club", "start": "2020", "loan": False,
         "stats": {"goals": 10, "appearances": 50}}
    ]}
    entry = sj.record(athlete)
    assert "stats_revid" not in entry


def test_merge_uses_higher_of_all_competitions_revid_and_stats_revid():
    """merge() uses the higher of all_competitions.revid and stats_revid for the pack's revid."""
    # pack has all_competitions.revid=100, stats_revid=200 → pack revid = 200
    athlete = {"id": "Q1", "teams": [
        {"team_id": "Q2", "team_name": "Club", "kind": "club", "start": "2020", "loan": False,
         "stats": {"goals": 10, "appearances": 50}}
    ], "all_competitions": {"goals": 50, "appearances": 100, "as_of": "2026-01-01", "revid": 100},
               "stats_revid": 200}
    entry = {"revid": 150, "teams": [{"i": "Q3", "s": "2026", "a": 1, "g": 1}]}
    merged = sj.merge(athlete, entry, {"Q3": "New club"})
    # pack revid = max(100, 200) = 200 > 150 → pack wins
    assert merged["teams"][-1]["team_name"] == "Club"  # file's teams are not carried
    # Actually: pack wins, so the pack's athlete is returned unchanged
    assert merged is athlete or merged["teams"][-1]["team_name"] == "Club"


def test_merge_stats_revid_higher_than_all_competitions():
    """When stats_revid > all_competitions.revid, stats_revid is used."""
    athlete = {"id": "Q1", "teams": [
        {"team_id": "Q2", "team_name": "Club", "kind": "club", "start": "2020", "loan": False,
         "stats": {"goals": 10, "appearances": 50}}
    ], "all_competitions": {"goals": 50, "appearances": 100, "as_of": "2026-01-01", "revid": 50},
               "stats_revid": 200}
    entry = {"revid": 100, "teams": [{"i": "Q3", "s": "2026", "a": 1, "g": 1}]}
    merged = sj.merge(athlete, entry, {"Q3": "New club"})
    # pack revid = max(50, 200) = 200 > 100 → pack wins
    assert "teams" not in merged or merged["teams"][-1].get("team_name") == "Club"


def test_merge_no_all_competitions_uses_stats_revid():
    """When there is no all_competitions, stats_revid is used."""
    athlete = {"id": "Q1", "teams": [
        {"team_id": "Q2", "team_name": "Club", "kind": "club", "start": "2020", "loan": False,
         "stats": {"goals": 10, "appearances": 50}}
    ], "stats_revid": 300}
    entry = {"revid": 200, "teams": [{"i": "Q3", "s": "2026", "a": 1, "g": 1}]}
    merged = sj.merge(athlete, entry, {"Q3": "New club"})
    # pack revid = max(0, 300) = 300 > 200 → pack wins
    assert "teams" not in merged or merged["teams"][-1].get("team_name") == "Club"


def test_merge_file_wins_when_higher():
    """When the file's revid > pack's, the file's teams replace the pack's."""
    athlete = {"id": "Q1", "teams": [
        {"team_id": "Q2", "team_name": "Club", "kind": "club", "start": "2020", "loan": False,
         "stats": {"goals": 10, "appearances": 50}}
    ], "all_competitions": {"goals": 50, "appearances": 100, "as_of": "2026-01-01", "revid": 100},
               "stats_revid": 50}
    entry = {"revid": 200, "teams": [{"i": "Q3", "s": "2026", "a": 1, "g": 1}]}
    merged = sj.merge(athlete, entry, {"Q3": "New club"})
    # pack revid = max(100, 50) = 100 < 200 → file wins; file's teams replace pack's club/national teams
    assert len(merged["teams"]) == 1
    assert merged["teams"][0]["team_name"] == "New club"


def test_merge_no_stats_revid_no_all_competitions():
    """When neither all_competitions nor stats_revid exist, pack revid is 0."""
    athlete = {"id": "Q1", "teams": [
        {"team_id": "Q2", "team_name": "Club", "kind": "club", "start": "2020", "loan": False,
         "stats": {"goals": 10, "appearances": 50}}
    ]}
    entry = {"revid": 1, "teams": [{"i": "Q3", "s": "2026", "a": 1, "g": 1}]}
    merged = sj.merge(athlete, entry, {"Q3": "New club"})
    # pack revid = max(0, 0) = 0 < 1 → file wins
    assert len(merged["teams"]) == 1
    assert merged["teams"][0]["team_name"] == "New club"

"""Star lists (cricket, basketball, tennis, baseball, american_football; no team column) in check_extra.py,
spot_check.py and `build_pack.py --build-sport-pack` (task 2229), plus "lists with a team column unchanged".

Stdlib + pytest only; no network, no model.
"""
from __future__ import annotations

import copy
import csv
import hashlib
import json
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import build_pack as bp  # noqa: E402
import check_extra as ce  # noqa: E402
import spot_check as sc  # noqa: E402
import validate as v  # noqa: E402

WIKI = "https://en.wikipedia.org/wiki/Test_Player"
TODAY = "2026-12-23"
STAR_FIELDS = ["qid", "name", "group", "gender", "note"]


def _athlete(qid="Q1", name="Test Player", sport="cricket", **extra) -> dict:
    ath = {
        "id": qid, "name": name, "sport": sport, "reviewed": False, "birth_date": "1988-11-05",
        "countries": ["India"], "positions": ["batter"] if sport == "cricket" else [],
        "teams": [{"team_id": "Q10", "team_name": "Delhi", "kind": "club", "loan": False, "stats": {}}]
        if sport != "tennis" else [],
        "awards": [], "facts": [], "events": [],
        "links": {"wikipedia": WIKI}, "sources": ["https://www.wikidata.org/wiki/" + qid, WIKI],
        "review": {"status": "draft", "flags": [], "evidence": []},
    }
    ath.update(extra)
    return ath


def _with_items(ath: dict, facts=(), events=()) -> dict:
    for text, quote in facts:
        ath["facts"].append({"text": text, "source_url": WIKI})
        ath["review"]["evidence"].append({"type": "fact", "text": text, "quote": quote})
    for date, kind, text, quote in events:
        ath["events"].append({"date": date, "kind": kind, "text": text, "source_url": WIKI})
        ath["review"]["evidence"].append({"type": "event", "text": text, "quote": quote})
    return ath


def _row(qid="Q1", name="Test Player", group="current") -> dict:
    return {"qid": qid, "name": name, "group": group, "gender": "male", "note": ""}


def _check(ath, row=None, today=TODAY):
    return ce.check_athlete(ath, row or _row(ath["id"], ath["name"]), today, "2026-06-11")


# ── check_extra on a star list ──────────────────────────────────────────────


def test_star_row_writes_no_team_or_squad_number_and_does_not_raise():
    ath = _athlete()
    entry = _check(ath)
    assert "team" not in ath and "squad_number" not in ath
    assert entry["team"] is None and entry["squad_number"] is None and entry["group"] == "current"
    assert ath["review"]["status"] == "checked" and ath["reviewed"] is False
    assert "no_national_spell" not in entry["info_flags"] and "club_not_in_teams" not in entry["info_flags"]


def test_star_row_leaves_an_existing_team_alone():
    ath = _athlete(team="Elsewhere", squad_number=7)
    _check(ath)
    assert (ath["team"], ath["squad_number"]) == ("Elsewhere", 7)


def test_star_list_skips_the_soccer_position_and_squad_checks():
    row = _row() | {"position": "GK", "country": "India"}
    entry = _check(_athlete(positions=["batter"]), row)
    assert not {"position_from_list", "position_differs_from_list", "no_national_spell"} & set(entry["info_flags"])
    ath = _athlete(positions=[])
    _check(ath, row)
    assert ath["positions"] == []  # nothing invented from the list


def test_birth_date_rules_for_star_lists():
    flags = lambda **kw: _check(_athlete(**kw))["review_flags"]  # noqa: E731
    assert "birth_date_odd" not in flags(birth_date="1973-04-24")  # retired legend, 53: not flagged
    assert "birth_date_odd" not in flags(birth_date="1936", death_date="2010-01-01")  # died
    assert "birth_date_odd" not in flags(birth_date="2011-03-27")  # 15, current
    assert "birth_date_odd" in flags(birth_date="2013-01-01")  # under 15
    assert "birth_date_odd" in flags(birth_date="2027-01-01")  # future
    assert "birth_date_odd" in flags(birth_date="1990", death_date="1980")  # died before born
    assert "birth_date_odd" in flags(birth_date="1890")  # living at 136
    a = _athlete()
    del a["birth_date"]
    assert "birth_date_odd" in _check(a)["review_flags"]


def test_item_rules_still_run_on_a_star_list():
    ath = _with_items(
        _athlete(),
        facts=[("He scored 120 runs.", "He scored 100 runs."),                       # number not in quote
               ("He is one of the best batters.", "He is one of the best batters."),  # opinion
               ("He plays for Delhi.", "He plays for Delhi."),                        # present tense
               ("He won the cup in 2022.", "He won the cup in 2022."),
               ("He won the cup in 2022.", "He won the cup in 2022.")],               # duplicate
        events=[("2030-01-01", "other", "He won a later title.", "He won a later title."),  # future
                ("2020", "milestone", "He made a debut.", "He made a debut.")],
    )
    entry = _check(ath)
    assert [f["text"] for f in ath["facts"]] == ["He won the cup in 2022."]
    assert [e["text"] for e in ath["events"]] == ["He made a debut."]
    reasons = {d["reason"] for d in entry["dropped_by_check"]}
    assert "number(s) 120 not in the quote" in reasons and "opinion or praise" in reasons
    assert "present-tense club or role claim" in reasons and "repeats another item" in reasons
    assert f"dated after {TODAY}" in reasons
    assert "fewer_than_3_facts" in entry["info_flags"]


def test_record_claim_and_name_flags_still_run_on_a_star_list():
    ath = _with_items(_athlete(name="Other Name"), facts=[("He is the youngest to score.", "the youngest to score")])
    entry = _check(ath, _row("Q1", "Test Player"))
    assert "record_claim" in entry["review_flags"] and "name_differs" in entry["info_flags"]


def test_tennis_player_without_teams_is_not_flagged_no_teams():
    ath = _athlete(sport="tennis")
    ath["review"]["flags"] = ["no_teams", "no_photo"]
    entry = _check(ath)
    assert "no_teams" not in entry["info_flags"] and "no_photo" in entry["info_flags"]
    cricket = _athlete()
    cricket["review"]["flags"] = ["no_teams"]
    assert "no_teams" in _check(cricket)["info_flags"]  # other sports keep it


def test_approved_card_stays_approved_on_a_star_list():
    ath = _athlete(reviewed=True)
    ath["review"].update({"status": "approved", "approved_by": "x"})
    _check(ath)
    assert ath["reviewed"] is True and ath["review"]["status"] == "approved"


@pytest.fixture()
def star_env(tmp_path, monkeypatch):
    content = tmp_path / "content"
    lists = content / "lists"
    lists.mkdir(parents=True)
    athletes = content / "athletes"
    rows = [_row("Q3", "Third", "legend"), _row("Q1", "Test Player"), _row("Q2", "Second"), _row("Q4", "Fourth")]
    for sport, qids in (("cricket", ["Q1", "Q2", "Q3"]), ("tennis", ["Q4"])):
        (athletes / sport).mkdir(parents=True)
    with open(lists / "cricket_stars.csv", "w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=STAR_FIELDS)
        w.writeheader()
        w.writerows(rows[:3])
    for qid, name in (("Q1", "Test Player"), ("Q2", "Second"), ("Q3", "Third")):
        a = _with_items(_athlete(qid, name), facts=[(f"{name} won the cup in 2022.", f"{name} won the cup in 2022.")])
        (athletes / "cricket" / f"{qid}.json").write_text(json.dumps(a), encoding="utf-8")
    (athletes / "cricket" / "Q2.json").write_text(json.dumps(_athlete("Q2", "Second")), encoding="utf-8")
    undrafted = _athlete("Q2", "Second")
    del undrafted["review"]["evidence"]
    (athletes / "cricket" / "Q2.json").write_text(json.dumps(undrafted), encoding="utf-8")
    monkeypatch.setattr(ce, "ATHLETES_DIR", athletes)
    monkeypatch.setattr(ce, "LISTS_DIR", lists)
    monkeypatch.setattr(sc, "ATHLETES_DIR", athletes)
    return {"content": content, "athletes": athletes}


def test_run_on_a_star_list_writes_report_and_drafts(star_env):
    report = star_env["content"] / "review" / "cricket_check"
    result = ce.run("cricket_stars.csv", "cricket", report, TODAY, "2026-06-11", title="Cricket stars")
    assert result == {"checked": 2, "flagged": 0, "skipped": 1, "sample": 1}
    data = json.loads(report.with_suffix(".json").read_text(encoding="utf-8"))
    assert [e["id"] for e in data["entries"]] == ["Q3", "Q1"]
    assert all(e["team"] is None for e in data["entries"])
    assert data["skipped"] == [{"id": "Q2", "name": "Second", "reason": "not drafted"}]
    draft = json.loads((star_env["athletes"] / "cricket" / "Q1.json").read_text(encoding="utf-8"))
    assert "team" not in draft and draft["review"]["status"] == "checked"
    assert report.with_suffix(".md").read_text(encoding="utf-8").startswith("# Cricket stars")


def test_markdown_report_lists_flagged_star_players_by_group(tmp_path):
    entries = [{"id": "Q1", "name": "A", "team": None, "group": "legend", "squad_number": None,
                "review_flags": ["record_claim"], "info_flags": [], "facts": [], "events": [], "dropped_by_check": []}]
    ce.write_report(entries, [], tmp_path / "r", {"title": "T"})
    assert "- legend A (Q1): record_claim" in (tmp_path / "r.md").read_text(encoding="utf-8")


def test_sample_of_a_star_list_spreads_over_groups():
    entries = [{"id": f"Q{g}{i}", "team": None, "group": g, "review_flags": []}
               for g in ("current", "legend") for i in range(10)]
    sample = ce.spot_check_sample(entries, 0.1, "seed")
    assert len(sample) == 2 and {s[1] for s in sample} == {"c", "l"} or len({s[:3] for s in sample}) == 2
    assert sample == ce.spot_check_sample(copy.deepcopy(entries), 0.1, "seed")


def test_team_list_behaviour_is_unchanged():
    """A row with a `team` key still writes team and squad_number and uses the 15-45 tournament age."""
    row = _row() | {"team": "Czech Republic", "squad_number": "7", "position": "GK", "club": "Delhi"}
    ath = _athlete(sport="soccer", positions=[])
    entry = ce.check_athlete(ath, row, TODAY, "2026-06-11")
    assert (ath["team"], ath["squad_number"]) == ("Czech Republic", 7)
    assert entry["team"] == "Czech Republic" and entry["squad_number"] == 7
    assert ath["positions"] == ["goalkeeper"] and "position_from_list" in entry["info_flags"]
    assert "no_national_spell" in entry["info_flags"]
    old = _athlete(sport="soccer", birth_date="1970")
    assert "birth_date_odd" in ce.check_athlete(old, row, TODAY, "2026-06-11")["review_flags"]
    assert "birth_date_odd" not in ce.check_athlete(_athlete(sport="soccer"), row, TODAY, "2026-06-11")["review_flags"]
    # a blank squad number is still dropped
    ath["squad_number"] = 9
    ce.check_athlete(ath, row | {"squad_number": ""}, TODAY, "2026-06-11")
    assert "squad_number" not in ath


# ── spot_check with a star-list athletes dir ────────────────────────────────


def test_spot_check_export_apply_and_page_work_without_a_team(star_env, tmp_path):
    report = star_env["content"] / "review" / "cricket_check"
    ce.run("cricket_stars.csv", "cricket", report, TODAY, "2026-06-11", title="Cricket stars")
    out = tmp_path / "shards"
    cards = sc.export("cricket", report.with_suffix(".json"), out, 1)
    assert [c["id"] for c in cards] and all(c["team"] is None for c in cards)
    decisions = tmp_path / "d.json"
    decisions.write_text(json.dumps([{"id": q, "card": "approve", "items": []} for q in ("Q1", "Q3")]), encoding="utf-8")
    log = tmp_path / "log.json"
    logs = sc.apply("cricket", [decisions], log)
    assert {r["id"] for r in logs} == {"Q1", "Q3"}
    draft = json.loads((star_env["athletes"] / "cricket" / "Q1.json").read_text(encoding="utf-8"))
    assert draft["reviewed"] is True and draft["review"]["status"] == "approved" and "team" not in draft
    page = tmp_path / "page.html"
    chosen = sc.page("cricket", report.with_suffix(".json"), log, page, 2)
    assert sorted(chosen) == ["Q1", "Q3"]
    html = page.read_text(encoding="utf-8")
    assert "Test Player" in html and "None" not in html


def test_choose_cards_without_teams_spreads_over_groups():
    athletes = {f"Q{i}": {"id": f"Q{i}", "facts": [{"text": "f"}] * 3, "events": [], "photo": {"url": "x"}}
                for i in range(6)}
    entries = {q: {"team": None, "group": "legend" if i % 2 else "current", "review_flags": []}
               for i, q in enumerate(athletes)}
    records = {q: {"card": "approve", "fixed": [], "dropped": []} for q in athletes}
    chosen = sc.choose_cards(athletes, entries, records, 4)
    assert len(chosen) == 4 and {entries[q]["group"] for q in chosen} == {"current", "legend"}


# ── build_pack --build-sport-pack ───────────────────────────────────────────


def _index() -> dict:
    return {
        "schema_version": 1, "generated_at": "2026-12-01T00:00:00Z",
        "sports": [{"id": s, "name": s, "wikidata_sport_qids": [q], "position_label": "Role",
                    "team_stat_keys": [], "card_stat_keys": []}
                   for s, q in (("soccer", "Q2736"), ("cricket", "Q5375"), ("tennis", "Q847"))],
        "packs": [{"sport": "soccer", "pack_version": 3, "count": 1, "path": "soccer/pack.json"}],
        "extra_packs": [{"sport": "soccer", "pack_id": "soccer-wc2026", "pack_version": 4, "count": 1,
                         "path": "soccer/wc2026.json", "bundled": False, "title": "World Cup"}],
        "club_decks": [{"deck_id": "soccer-ucl", "sport": "soccer", "title": "UCL", "clubs": ["A"]}],
    }


def _approved(qid, name, sport="cricket") -> dict:
    ath = _with_items(_athlete(qid, name, sport),
                      facts=[(f"{name} fact {i} in 2020.", f"{name} fact {i} in 2020.") for i in range(3)])
    ath["review"].update({"status": "approved", "approved_by": "x", "flags": []})
    ath["reviewed"] = True
    # exactly as drafted: soccer's normalisation would change these
    ath["awards"] = [{"name": "Padma Shri", "year": "2017"}]
    ath["positions"] = ["opening batter"] if sport == "cricket" else []
    ath["career_stats"] = [{"scope": "Test" if sport == "cricket" else "Singles", "stats": {"matches": "10"} if sport == "cricket" else {"singles_titles": "3"},
                            "as_of": "2026-12-01", "source_url": WIKI, "revid": 1}]
    return ath


@pytest.fixture()
def pack_env(tmp_path, monkeypatch):
    content = tmp_path / "content"
    (content / "lists").mkdir(parents=True)
    v1 = content / "v1"
    (v1 / "soccer").mkdir(parents=True)
    (v1 / "index.json").write_text(json.dumps(_index(), indent=2) + "\n", encoding="utf-8")
    for name, text in (("pack.json", "{}"), ("wc2026.json", "{}")):
        (v1 / "soccer" / name).write_text(text, encoding="utf-8")
    assets = tmp_path / "assets"
    for sport, rows in (("cricket", [("Q3", "Third"), ("Q1", "Test Player"), ("Q2", "Second")]),
                        ("tennis", [("Q4", "Fourth")])):
        (content / "athletes" / sport).mkdir(parents=True)
        with open(content / "lists" / f"{sport}_stars.csv", "w", newline="", encoding="utf-8") as f:
            w = csv.DictWriter(f, fieldnames=STAR_FIELDS + ["country"])
            w.writeheader()
            w.writerows(_row(q, n) | {"country": "India"} for q, n in rows)
            for q, n in rows:
                a = _approved(q, n, sport)
                (content / "athletes" / sport / f"{q}.json").write_text(json.dumps(a), encoding="utf-8")
    monkeypatch.setattr(bp, "BASE", tmp_path)
    monkeypatch.setattr(bp, "ATHLETES_DIR", content / "athletes")
    monkeypatch.setattr(bp, "V1_DIR", v1)
    monkeypatch.setattr(bp, "INDEX_PATH", v1 / "index.json")
    monkeypatch.setattr(bp, "ASSETS_DIR", assets)
    monkeypatch.setattr(bp, "REVIEW_DIR", tmp_path / "review")
    monkeypatch.setattr(v, "ROOT", tmp_path)
    validated = []

    def fake_validate():
        validated.append(1)
        # the soccer files here are stubs: only the sport pack's own problems count
        problems = [p for p in v.validate_all() if "soccer" not in p]
        for p in problems:
            print("FAIL", p)
        return not problems

    monkeypatch.setattr(bp, "_run_validate", fake_validate)
    return {"content": content, "v1": v1, "assets": assets, "validated": validated, "root": tmp_path}


def _digest(root: Path, rel: str) -> dict[str, str]:
    return {str(p.relative_to(root)): hashlib.sha256(p.read_bytes()).hexdigest()
            for p in sorted((root / rel).rglob("*")) if p.is_file()}


def _build(env, **kw):
    return bp.build_sport_pack("cricket", "cricket-stars", "Cricket stars", featured=True, **kw)


def test_builds_a_featured_star_pack_in_list_order_without_evidence(pack_env):
    result = _build(pack_env)
    assert result["validate_ok"] and pack_env["validated"] and result["pack_version"] == 1
    pack = json.loads((pack_env["v1"] / "cricket" / "stars.json").read_text(encoding="utf-8"))
    assert [a["id"] for a in pack["athletes"]] == ["Q3", "Q1", "Q2"]  # the list's order, not the file order
    assert (pack["pack_id"], pack["sport"], pack["title"], pack["pack_version"]) == (
        "cricket-stars", "cricket", "Cricket stars", 1)
    assert all(a["reviewed"] is True and a["review"]["status"] == "approved" for a in pack["athletes"])
    assert all("evidence" not in a["review"] for a in pack["athletes"])
    draft = json.loads((pack_env["content"] / "athletes" / "cricket" / "Q1.json").read_text(encoding="utf-8"))
    assert draft["review"]["evidence"]  # drafts keep theirs
    assert [p for p in v.validate_all() if "soccer" not in p] == []


def test_index_entry_added_then_bumped_and_only_index_is_copied(pack_env):
    _build(pack_env)
    index = json.loads((pack_env["v1"] / "index.json").read_text(encoding="utf-8"))
    assert index["sport_packs"] == [{"sport": "cricket", "pack_id": "cricket-stars", "pack_version": 1, "count": 3,
                                     "path": "cricket/stars.json", "title": "Cricket stars", "featured": True}]
    assert _digest(pack_env["root"], "assets") == {
        "assets/index.json": hashlib.sha256((pack_env["v1"] / "index.json").read_bytes()).hexdigest()}
    assert not (pack_env["assets"] / "cricket").exists()  # sport packs are never bundled
    assert _build(pack_env)["pack_version"] == 2
    assert _build(pack_env)["pack_version"] == 3
    index = json.loads((pack_env["v1"] / "index.json").read_text(encoding="utf-8"))
    assert [r["pack_version"] for r in index["sport_packs"]] == [3]
    assert json.loads((pack_env["v1"] / "cricket" / "stars.json").read_text())["pack_version"] == 3


def test_version_never_goes_down_even_if_the_index_entry_is_behind_the_file(pack_env):
    _build(pack_env)
    index = json.loads((pack_env["v1"] / "index.json").read_text(encoding="utf-8"))
    index["sport_packs"][0]["pack_version"] = 1
    pack = json.loads((pack_env["v1"] / "cricket" / "stars.json").read_text(encoding="utf-8"))
    pack["pack_version"] = 5
    (pack_env["v1"] / "cricket" / "stars.json").write_text(json.dumps(pack), encoding="utf-8")
    (pack_env["v1"] / "index.json").write_text(json.dumps(index), encoding="utf-8")
    assert _build(pack_env)["pack_version"] == 6


def test_a_player_not_approved_stops_the_build_with_his_name_and_writes_nothing(pack_env):
    path = pack_env["content"] / "athletes" / "cricket" / "Q1.json"
    ath = json.loads(path.read_text(encoding="utf-8"))
    ath["review"]["status"] = "checked"
    ath["reviewed"] = False
    path.write_text(json.dumps(ath), encoding="utf-8")
    (pack_env["content"] / "athletes" / "cricket" / "Q2.json").unlink()  # no draft at all
    before = _digest(pack_env["root"], "content")
    with pytest.raises(ValueError) as err:
        _build(pack_env)
    assert "Test Player" in str(err.value) and "Second" in str(err.value) and "Third" not in str(err.value)
    assert _digest(pack_env["root"], "content") == before
    assert not pack_env["assets"].exists() and not pack_env["validated"]


def test_reviewed_false_with_approved_status_is_not_enough(pack_env):
    path = pack_env["content"] / "athletes" / "cricket" / "Q3.json"
    ath = json.loads(path.read_text(encoding="utf-8"))
    ath["reviewed"] = False
    path.write_text(json.dumps(ath), encoding="utf-8")
    with pytest.raises(ValueError, match="Third"):
        _build(pack_env)


def test_soccer_files_and_other_index_keys_are_untouched(pack_env):
    before_index = json.loads((pack_env["v1"] / "index.json").read_text(encoding="utf-8"))
    before_soccer = _digest(pack_env["root"], "content/v1/soccer")
    _build(pack_env)
    after = json.loads((pack_env["v1"] / "index.json").read_text(encoding="utf-8"))
    for key in ("schema_version", "generated_at", "sports", "packs", "extra_packs", "club_decks"):
        assert after[key] == before_index[key]
    assert _digest(pack_env["root"], "content/v1/soccer") == before_soccer


def test_soccer_and_unknown_sports_are_refused(pack_env):
    for sport in ("soccer", "golf"):
        with pytest.raises(ValueError):
            bp.build_sport_pack(sport, "x-stars", "X", featured=True)
    assert not (pack_env["v1"] / "soccer" / "stars.json").exists()
    with pytest.raises(SystemExit):  # the CLI: --sport soccer does not go with it
        bp.sys.argv = ["build_pack.py", "--build-sport-pack", "cricket", "--sport", "soccer", "--pack-id", "a", "--title", "A"]
        bp.main()


def test_draft_data_goes_out_exactly_as_drafted(pack_env, monkeypatch):
    def boom(*a, **k):
        raise AssertionError("soccer's normalisation and overrides must not run for a sport pack")

    for name in ("normalise_athletes", "normalise_for_pack", "apply_overrides"):
        monkeypatch.setattr(bp, name, boom)
    _build(pack_env)
    pack = json.loads((pack_env["v1"] / "cricket" / "stars.json").read_text(encoding="utf-8"))
    for a in pack["athletes"]:
        draft = json.loads((pack_env["content"] / "athletes" / "cricket" / f"{a['id']}.json").read_text(encoding="utf-8"))
        assert a["awards"] == draft["awards"] == [{"name": "Padma Shri", "year": "2017"}]
        assert a["positions"] == draft["positions"] == ["opening batter"]  # no group added, nothing rewritten
        assert a["career_stats"] == draft["career_stats"]
        assert {k: v_ for k, v_ in a.items() if k != "review"} == {k: v_ for k, v_ in draft.items() if k != "review"}


def test_award_overrides_survive_a_rebuild_and_a_hand_edit_is_caught(pack_env):
    directory = pack_env["content"] / "overrides"
    directory.mkdir()
    remove = {"op": "remove", "name": "Padma Shri", "years": ["2017"], "source_url": "https://example.org", "note": "n"}
    (directory / "cricket.json").write_text(json.dumps(
        {"schema_version": 1, "athletes": {"Q1": {"awards": [remove]}}}), encoding="utf-8")
    draft = pack_env["content"] / "athletes" / "cricket" / "Q1.json"
    before = draft.read_text(encoding="utf-8")
    path = pack_env["v1"] / "cricket" / "stars.json"
    for _ in range(2):
        assert _build(pack_env)["validate_ok"]
        awards = {a["id"]: a["awards"] for a in json.loads(path.read_text(encoding="utf-8"))["athletes"]}
        assert awards["Q1"] == [] and awards["Q2"] == [{"name": "Padma Shri", "year": "2017"}]
    assert draft.read_text(encoding="utf-8") == before
    pack = json.loads(path.read_text(encoding="utf-8"))
    next(a for a in pack["athletes"] if a["id"] == "Q1")["awards"] = [{"name": "Padma Shri", "year": "2017"}]
    path.write_text(json.dumps(pack), encoding="utf-8")
    assert any("Q1 awards differ from draft + overrides" in p for p in v.validate_all())


def test_tennis_pack_and_custom_list(pack_env):
    result = bp.build_sport_pack("tennis", "tennis-stars", "Tennis stars", featured=True)
    assert result["count"] == 1 and result["validate_ok"]
    shutil_list = pack_env["content"] / "lists" / "mine.csv"
    shutil_list.write_text("qid,name,group,gender,note\nQ1,Test Player,current,male,\n", encoding="utf-8")
    result = bp.build_sport_pack("cricket", "cricket-mine", "Mine", featured=False, list_csv="mine.csv")
    assert result["count"] == 1
    index = json.loads((pack_env["v1"] / "index.json").read_text(encoding="utf-8"))
    assert [(r["pack_id"], r["featured"]) for r in index["sport_packs"]] == [("tennis-stars", True),
                                                                              ("cricket-mine", False)]


def test_index_clashes_are_refused_before_anything_is_written(pack_env):
    _build(pack_env)
    before = _digest(pack_env["root"], "content")
    with pytest.raises(ValueError):
        bp.build_sport_pack("cricket", "soccer-wc2026", "X", featured=False)  # an extra pack's id
    with pytest.raises(ValueError):
        bp.build_sport_pack("cricket", "soccer-ucl", "X", featured=False)  # a club deck's id
    with pytest.raises(ValueError):
        bp.build_sport_pack("cricket", "cricket-other", "X", featured=True)  # same path, other id
    with pytest.raises(ValueError):
        bp.build_sport_pack("cricket", "Bad Id", "X")
    assert _digest(pack_env["root"], "content") == before


def test_a_failing_validate_exits_not_zero(pack_env, monkeypatch, capsys):
    monkeypatch.setattr(bp, "_run_validate", lambda: False)
    monkeypatch.setattr(sys, "argv", ["build_pack.py", "--build-sport-pack", "cricket", "--pack-id", "cricket-stars",
                                      "--title", "Cricket stars", "--featured"])
    with pytest.raises(SystemExit) as exit_:
        bp.main()
    assert exit_.value.code == 1
    monkeypatch.setattr(bp, "_run_validate", lambda: True)
    with pytest.raises(SystemExit) as exit_:
        bp.main()
    assert exit_.value.code == 0
    assert '"pack_version": 2' in capsys.readouterr().out


def test_cli_stops_with_a_name_and_exit_code_when_a_player_is_unapproved(pack_env, monkeypatch, capsys):
    (pack_env["content"] / "athletes" / "cricket" / "Q1.json").unlink()
    monkeypatch.setattr(sys, "argv", ["build_pack.py", "--build-sport-pack", "cricket", "--pack-id", "cricket-stars",
                                      "--title", "Cricket stars", "--featured"])
    with pytest.raises(SystemExit) as exit_:
        bp.main()
    assert exit_.value.code != 0 and "Test Player" in capsys.readouterr().err


def test_validate_catches_a_broken_star_pack(pack_env):
    _build(pack_env)
    path = pack_env["v1"] / "cricket" / "stars.json"
    pack = json.loads(path.read_text(encoding="utf-8"))
    pack["athletes"][0]["facts"] = pack["athletes"][0]["facts"][:2]
    path.write_text(json.dumps(pack), encoding="utf-8")
    assert any("facts must have at least 3" in p for p in v.validate_all())


def test_soccer_build_output_is_unchanged(pack_env, monkeypatch):
    """The soccer build still normalises and writes packs/pack.json as before (the sport pack code is separate)."""
    soccer = pack_env["content"] / "athletes" / "soccer"
    soccer.mkdir()
    ath = _approved("Q9", "Soccer Guy", "soccer")
    ath["positions"] = ["Goalkeeper"]
    ath["awards"] = []
    ath.pop("career_stats")
    ath["countries"] = ["Czech Republic"]
    (soccer / "Q9.json").write_text(json.dumps(ath), encoding="utf-8")
    result = bp.build_pack("soccer")
    pack = json.loads((pack_env["v1"] / "soccer" / "pack.json").read_text(encoding="utf-8"))
    assert result["approved"] == 1 and pack["pack_version"] == 4 and pack["athletes"][0]["positions"] == ["goalkeeper"]
    assert result["normalised"]  # soccer's rule lower-cased the position
    index = json.loads((pack_env["v1"] / "index.json").read_text(encoding="utf-8"))
    assert "sport_packs" not in index and index["packs"][0]["pack_version"] == 4

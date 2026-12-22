"""The extra-pack pipeline parameters (task 535): fetch/draft into their own directory, the machine
check (check_extra.py), build_pack.py --build-extra and validate.py --extra.

Stdlib + pytest only; no network, no model.
"""
from __future__ import annotations

import copy
import csv
import json
import sys
import urllib.error
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import build_pack as bp  # noqa: E402
import check_extra as ce  # noqa: E402
import draft_facts as df  # noqa: E402
import fetch as fh  # noqa: E402
import validate as v  # noqa: E402

ROOT = Path(__file__).resolve().parents[3]
FIXTURES = ROOT / "shared" / "src" / "androidHostTest" / "resources" / "fixtures"
WIKI = "https://en.wikipedia.org/wiki/Test_Player"
LIST_FIELDS = ["qid", "name", "group", "gender", "note", "team", "squad_number", "position", "club", "enwiki"]


def _athlete(qid="Q1", name="Test Player", **extra) -> dict:
    athlete = {
        "id": qid,
        "name": name,
        "sport": "soccer",
        "reviewed": False,
        "birth_date": "2000-05-17",
        "countries": ["Czech Republic"],
        "positions": ["goalkeeper"],
        "teams": [
            {"team_id": "Q10", "team_name": "PSV Eindhoven", "kind": "club", "start": "2023", "loan": False, "stats": {}},
            {"team_id": "Q11", "team_name": "Czechia men's national football team", "kind": "national", "loan": False,
             "stats": {}},
        ],
        "awards": [],
        "facts": [],
        "events": [],
        "links": {"wikipedia": WIKI},
        "sources": ["https://www.wikidata.org/wiki/" + qid, WIKI],
        "review": {"status": "draft", "flags": [], "evidence": []},
    }
    athlete.update(extra)
    return athlete


def _with_items(athlete: dict, facts=(), events=()) -> dict:
    """Add kept facts/events with their evidence quotes: facts are (text, quote), events (date, kind, text, quote)."""
    for text, quote in facts:
        athlete["facts"].append({"text": text, "source_url": WIKI})
        athlete["review"]["evidence"].append({"type": "fact", "text": text, "quote": quote})
    for date, kind, text, quote in events:
        athlete["events"].append({"date": date, "kind": kind, "text": text, "source_url": WIKI})
        athlete["review"]["evidence"].append({"type": "event", "text": text, "quote": quote})
    return athlete


def _row(qid="Q1", name="Test Player", team="Czech Republic", number="1", position="GK", club="PSV Eindhoven") -> dict:
    return {"qid": qid, "name": name, "group": "current", "gender": "male", "note": "", "team": team,
            "squad_number": number, "position": position, "club": club, "enwiki": name}


# ── fetch.py --out-dir / --skip-existing ────────────────────────────────────


@pytest.fixture()
def fetch_env(tmp_path, monkeypatch):
    lists = tmp_path / "lists"
    lists.mkdir()
    with open(lists / "wc.csv", "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerow(["qid", "name"])
        for q in ("Q1", "Q2", "Q3"):
            writer.writerow([q, q])
    athletes = tmp_path / "athletes"
    monkeypatch.setattr(fh, "LISTS_DIR", lists)
    monkeypatch.setattr(fh, "ATHLETES_DIR", athletes)
    monkeypatch.setattr(fh, "fetch_entities", lambda qids: {q: {"id": q} for q in qids})
    monkeypatch.setattr(fh, "fetch_labels", lambda refs: {})
    calls = []

    def fake_fetch_athlete(qid, sports, out_dir=None, sport=None):
        calls.append((qid, out_dir))
        if qid == "Q2":
            raise urllib.error.URLError("boom")
        athlete = {"id": qid, "sport": "soccer", "teams": []}
        fh.write_athlete(athlete, [], out_dir or "soccer", qid, athletes)
        return athlete

    monkeypatch.setattr(fh, "fetch_athlete", fake_fetch_athlete)
    return {"athletes": athletes, "calls": calls}


def test_fetch_pipeline_writes_to_out_dir_and_reports_failures(fetch_env):
    result = fh.pipeline("wc.csv", out_dir="soccer-wc2026")
    assert sorted(p.name for p in (fetch_env["athletes"] / "soccer-wc2026").iterdir()) == ["Q1.json", "Q3.json"]
    assert not (fetch_env["athletes"] / "soccer").exists()
    assert set(result["errors"]) == {"Q2"}
    assert result["fetched"] == 2


def test_fetch_skip_existing_never_refetches_a_draft(fetch_env):
    fh.pipeline("wc.csv", out_dir="soccer-wc2026")
    fetch_env["calls"].clear()
    result = fh.pipeline("wc.csv", out_dir="soccer-wc2026", skip_existing=True)
    assert [q for q, _ in fetch_env["calls"]] == ["Q2"]
    assert result["skipped"] == 2


def test_fetch_cli_skip_existing_needs_out_dir():
    with pytest.raises(SystemExit):
        fh.main(["--list", "wc.csv", "--skip-existing"])


# ── draft_facts.py: directories, resume, endpoint retries ───────────────────


@pytest.fixture()
def draft_env(tmp_path, monkeypatch):
    content = tmp_path / "content"
    (content / "athletes" / "soccer-wc2026").mkdir(parents=True)
    (content / ".cache" / "articles").mkdir(parents=True)
    (content / "lists").mkdir()
    (content / "v1").mkdir()
    (content / "v1" / "index.json").write_text(
        json.dumps({"sports": [{"id": "soccer", "name": "Soccer", "wikidata_sport_qids": ["Q2736"],
                              "position_label": "Position", "team_stat_keys": [], "card_stat_keys": []}]}),
        encoding="utf-8")
    with open(content / "lists" / "wc.csv", "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerow(["qid", "name"])
        writer.writerow(["Q1", "A"])
        writer.writerow(["Q2", "B"])
    for qid in ("Q1", "Q2"):
        athlete = _athlete(qid)
        del athlete["review"]["evidence"]
        (content / "athletes" / "soccer-wc2026" / f"{qid}.json").write_text(json.dumps(athlete), encoding="utf-8")
        (content / ".cache" / "articles" / f"{qid}.txt").write_text("He was born in 2000.", encoding="utf-8")
    monkeypatch.setattr(df, "BASE", tmp_path)
    monkeypatch.setattr(df, "ARTICLES_DIR", content / ".cache" / "articles")
    monkeypatch.setattr(df, "ATHLETES_DIR", content / "athletes")
    monkeypatch.setattr(df, "LISTS_DIR", content / "lists")
    calls = []

    def fake_llm(prompt):
        calls.append(prompt)
        return json.dumps({"facts": [{"text": "He was born in 2000.", "quote": "He was born in 2000."}], "events": []})

    monkeypatch.setattr(df, "_llm_call", fake_llm)
    monkeypatch.setattr(df, "_supported", lambda text, quote, date=None, name=None: True)
    return {"dir": content / "athletes" / "soccer-wc2026", "calls": calls}


def test_draft_run_uses_list_and_athletes_dir(draft_env):
    result = df.run(list_csv="wc.csv", athletes_dir="soccer-wc2026")
    assert result["with_article"] == 2 and result["errors"] == 0
    drafted = json.loads((draft_env["dir"] / "Q1.json").read_text(encoding="utf-8"))
    assert drafted["facts"][0]["text"] == "He was born in 2000."
    assert "evidence" in drafted["review"]


def test_draft_skip_drafted_resumes(draft_env):
    df.run(qids=["Q1"], athletes_dir="soccer-wc2026")
    draft_env["calls"].clear()
    result = df.run(list_csv="wc.csv", athletes_dir="soccer-wc2026", skip_drafted=True)
    assert result["skipped_drafted"] == 1
    assert all("Test Player" in c for c in draft_env["calls"])  # only Q2 was drafted, one extraction call
    assert len(draft_env["calls"]) == 1


def test_llm_call_retries_endpoint_errors(monkeypatch):
    answers = [urllib.error.URLError("refused"), ConnectionResetError("reset"), "ok"]

    def fake_request(prompt):
        answer = answers.pop(0)
        if isinstance(answer, Exception):
            raise answer
        return answer

    monkeypatch.setattr(df, "_llm_request", fake_request)
    monkeypatch.setattr(df, "LLM_RETRY_WAIT", 0.0)
    monkeypatch.setattr(df.time, "sleep", lambda s: None)
    assert df._llm_call("x") == "ok"


def test_llm_call_gives_up_after_the_retry_window(monkeypatch):
    def fake_request(prompt):
        raise urllib.error.URLError("refused")

    monkeypatch.setattr(df, "_llm_request", fake_request)
    monkeypatch.setattr(df, "LLM_RETRY_SECONDS", 0.0)
    monkeypatch.setattr(df.time, "sleep", lambda s: None)
    with pytest.raises(urllib.error.URLError):
        df._llm_call("x")


def test_llm_call_does_not_retry_a_client_error(monkeypatch):
    calls = []

    def fake_request(prompt):
        calls.append(prompt)
        raise urllib.error.HTTPError("u", 400, "bad request", None, None)  # type: ignore[arg-type]

    monkeypatch.setattr(df, "_llm_request", fake_request)
    with pytest.raises(urllib.error.HTTPError):
        df._llm_call("x")
    assert len(calls) == 1


# ── check_extra.py: item rules ──────────────────────────────────────────────


def _check(athlete, row=None, today="2026-12-06"):
    return ce.check_athlete(athlete, row or _row(), today, "2026-06-11")


def test_number_missing_from_quote_drops_the_item():
    a = _with_items(_athlete(), facts=[
        ("He signed for €5 million in 2021.", "In August 2021 he signed for a reported €4 million."),
        ("He scored 12 goals in 2020–21.", "In the 2020–21 season he scored 12 goals."),
    ])
    entry = _check(a)
    assert [f["text"] for f in a["facts"]] == ["He scored 12 goals in 2020–21."]
    assert entry["dropped_by_check"][0]["reason"] == "number(s) 5 not in the quote"
    rejected = [e for e in a["review"]["evidence"] if e.get("rejected")]
    assert rejected[0]["reason"].startswith("check: number")


def test_season_in_quote_covers_both_years():
    assert ce._number_words_ok("He won the league in 2021.", "He won the 2020–21 league.") == set()
    assert ce._number_words_ok("He had 1,000 appearances.", "He made 1000 appearances.") == set()


def test_opinion_and_present_tense_role_are_dropped():
    a = _with_items(_athlete(), facts=[
        ("He is widely regarded as one of the best keepers.", "He is widely regarded as one of the best keepers."),
        ("He plays as a goalkeeper for PSV.", "He plays as a goalkeeper for PSV."),
        ("He is a Czech professional footballer who plays as a goalkeeper for PSV.",
         "He is a Czech professional footballer who plays as a goalkeeper for PSV."),
        ("He won the Czech Cup in 2022.", "He won the Czech Cup in 2022."),
        ("He was named the league's best player in 2023.", "He was named the league's best player in 2023."),
    ])
    entry = _check(a)
    assert [f["text"] for f in a["facts"]] == ["He won the Czech Cup in 2022.", "He was named the league's best player in 2023."]
    assert [d["reason"] for d in entry["dropped_by_check"]] == [
        "opinion or praise", "present-tense club or role claim", "present-tense club or role claim"]


def test_short_birth_fact_is_dropped():
    a = _with_items(_athlete(), facts=[("Test Player was born on 17 May 2000.", "Test Player (born 17 May 2000)")])
    _check(a)
    assert a["facts"] == []


def test_event_rules_future_transfer_and_same_quote():
    a = _with_items(
        _athlete(),
        facts=[("He made his debut for Brno in 2018.", "He made his debut for Brno on 2 May 2018.")],
        events=[
            ("2018-05-02", "debut", "Debut for Brno.", "He made his debut for Brno on 2 May 2018."),
            ("2023-08-15", "other", "He joined PSV Eindhoven.", "On 15 August 2023 he joined PSV Eindhoven."),
            ("2027-01-01", "milestone", "He reached 100 games.", "On 1 January 2027 he reached 100 games."),
            ("2024-05-01", "milestone", "He won the league.", "On 1 May 2024 he won the league."),
        ],
    )
    entry = _check(a)
    assert [e["text"] for e in a["events"]] == ["He won the league."]
    assert [d["reason"] for d in entry["dropped_by_check"]] == [
        "same quote as a kept fact", "transfer that repeats a team spell", "dated after 2026-12-06"]


def test_an_item_without_evidence_is_dropped():
    a = _athlete()
    a["facts"] = [{"text": "Unquoted.", "source_url": WIKI}]
    entry = _check(a)
    assert a["facts"] == [] and entry["dropped_by_check"][0]["reason"] == "no evidence quote"


# ── check_extra.py: flags and fields ────────────────────────────────────────


def test_record_claims_are_flagged_but_league_names_are_not():
    plain = _with_items(_athlete(), facts=[("He won the Czech First League in 2022.", "He won the Czech First League in 2022.")])
    assert _check(plain)["review_flags"] == []
    record = _with_items(_athlete(), facts=[
        ("He became the first Czech player to score at a World Cup in 2026.",
         "He became the first Czech player to score at a World Cup in 2026."),
    ])
    assert "record_claim" in _check(record)["review_flags"]
    history = _with_items(_athlete(), facts=[("It was the club's biggest sale in its history in 2020.",
                                               "It was the club's biggest sale in its history in 2020.")])
    assert "record_claim" in _check(history)["review_flags"]
    callup = _with_items(_athlete(), facts=[("He received his first call-up to the national team in 2024.",
                                              "He received his first call-up to the national team in 2024.")])
    assert "record_claim" not in _check(callup)["review_flags"]


def test_team_number_status_and_checked_by_are_set():
    a = _with_items(_athlete(), facts=[("He won the Czech Cup in 2022.", "He won the Czech Cup in 2022.")])
    _check(a, _row(number="23"))
    assert a["team"] == "Czech Republic" and a["squad_number"] == 23
    assert a["review"]["status"] == "checked" and a["reviewed"] is False
    assert a["review"]["checked_by"] == ce.CHECKED_BY


def test_rerun_never_demotes_an_approved_card():
    a = _with_items(_athlete(), facts=[("He won the Czech Cup in 2022.", "He won the Czech Cup in 2022.")])
    a["reviewed"] = True
    a["review"].update({"status": "approved", "approved_by": "Claude Opus spot check", "checked_by": "x"})
    _check(a)
    assert a["reviewed"] is True and a["review"]["status"] == "approved" and a["review"]["checked_by"] == "x"


def test_positions_come_from_the_list_only_when_wikidata_has_none():
    empty = _athlete(positions=[])
    entry = _check(empty, _row(position="DF"))
    assert empty["positions"] == ["defender"] and "position_from_list" in entry["info_flags"]
    differs = _athlete(positions=["midfielder"])
    entry = _check(differs, _row(position="DF"))
    assert differs["positions"] == ["midfielder"] and "position_differs_from_list" in entry["info_flags"]
    winger = _athlete(positions=["winger"])
    assert "position_differs_from_list" not in _check(winger, _row(position="FW"))["info_flags"]


def test_identity_info_flags():
    a = _athlete()
    entry = _check(a, _row(club="TSG Hoffenheim", team="Czech Republic", name="Other Name"))
    assert {"club_not_in_teams", "name_differs", "no_facts"} <= set(entry["info_flags"] + entry["review_flags"])
    assert "no_national_spell" not in entry["info_flags"]  # "Czechia men's national football team" is an alias
    assert ce._same_club_name("TSG Hoffenheim", "TSG 1899 Hoffenheim")
    assert ce._same_club_name("Slavia Prague", "SK Slavia Praha")
    assert not ce._same_club_name("Manchester United", "Newcastle United")


def test_birth_date_odd():
    assert "birth_date_odd" in _check(_athlete(birth_date="1970"))["review_flags"]
    a = _athlete()
    del a["birth_date"]
    assert "birth_date_odd" in _check(a)["review_flags"]
    assert "birth_date_odd" not in _check(_athlete(birth_date="1990-06-12"))["review_flags"]


def test_rerun_reports_the_same_drops_and_list_position():
    a = _with_items(_athlete(positions=[]), facts=[
        ("He plays as a goalkeeper for PSV.", "He plays as a goalkeeper for PSV."),
        ("He won the Czech Cup in 2022.", "He won the Czech Cup in 2022."),
    ])
    first = _check(a)
    second = _check(a)
    assert first["dropped_by_check"] == second["dropped_by_check"] == [
        {"type": "fact", "text": "He plays as a goalkeeper for PSV.", "reason": "present-tense club or role claim"}]
    assert "position_from_list" in second["info_flags"] and a["positions"] == ["goalkeeper"]


def test_rerun_keeps_fetch_flags_and_does_not_duplicate():
    a = _with_items(_athlete(), facts=[("He won the Czech Cup in 2022.", "He won the Czech Cup in 2022.")])
    a["review"]["flags"] = ["no_photo", "fewer_than_3_facts"]
    _check(a)
    first = list(a["review"]["flags"])
    _check(a)
    assert a["review"]["flags"] == first
    assert first.count("fewer_than_3_facts") == 1 and "no_photo" in first


def test_spot_check_sample_is_deterministic_and_spread():
    entries = [{"id": f"Q{t}{i}", "team": f"T{t}", "review_flags": ["record_claim"] if i == 0 else []}
               for t in range(4) for i in range(10)]
    sample = ce.spot_check_sample(entries, 0.1, "seed")
    assert len(sample) == 4
    assert sample == ce.spot_check_sample(copy.deepcopy(entries), 0.1, "seed")
    assert {s[:2] for s in sample} == {"Q0", "Q1", "Q2", "Q3"}
    assert not any(s.endswith("0") and len(s) == 3 for s in sample)  # unflagged first


# ── run + build_pack --build-extra + validate --extra ───────────────────────


@pytest.fixture()
def extra_env(tmp_path, monkeypatch):
    content = tmp_path / "content"
    drafts = content / "athletes" / "soccer-wc2026"
    drafts.mkdir(parents=True)
    lists = content / "lists"
    lists.mkdir()
    v1 = content / "v1"
    (v1 / "soccer").mkdir(parents=True)
    index = json.loads((FIXTURES / "index.json").read_text(encoding="utf-8"))
    (v1 / "index.json").write_text(json.dumps(index), encoding="utf-8")
    rows = [_row("Q2", "Second", number="2", position="DF"), _row("Q1", "Test Player", number="1"),
            _row("Q3", "Third", number="3", position="FW")]
    with open(lists / "wc.csv", "w", newline="", encoding="utf-8") as f:
        writer = csv.DictWriter(f, fieldnames=LIST_FIELDS)
        writer.writeheader()
        writer.writerows(rows)
    for qid, name in (("Q1", "Test Player"), ("Q2", "Second")):
        a = _with_items(_athlete(qid, name), facts=[("He won the Czech Cup in 2022.", "He won the Czech Cup in 2022.")])
        a["photo"] = {
            "url": "https://upload.wikimedia.org/wikipedia/commons/a/ab/X.jpg",
            "page_url": "https://commons.wikimedia.org/wiki/File:X.jpg",
            "credit": "Jane Doe", "licence": "CC BY-SA 4.0",
        }
        (drafts / f"{qid}.json").write_text(json.dumps(a), encoding="utf-8")
    undrafted = _athlete("Q3", "Third")
    del undrafted["review"]["evidence"]
    (drafts / "Q3.json").write_text(json.dumps(undrafted), encoding="utf-8")
    for module in (ce, bp):
        monkeypatch.setattr(module, "ATHLETES_DIR", content / "athletes")
    monkeypatch.setattr(ce, "LISTS_DIR", lists)
    monkeypatch.setattr(bp, "BASE", tmp_path)
    monkeypatch.setattr(bp, "V1_DIR", v1)
    monkeypatch.setattr(bp, "INDEX_PATH", v1 / "index.json")
    return {"content": content, "v1": v1, "index": (v1 / "index.json").read_text(encoding="utf-8")}


def test_check_build_and_validate_an_extra_pack(extra_env):
    result = ce.run("wc.csv", "soccer-wc2026", extra_env["content"] / "review" / "wc_check", "2026-12-06", "2026-06-11")
    assert result == {"checked": 2, "flagged": 0, "skipped": 1, "sample": 1}
    report = json.loads((extra_env["content"] / "review" / "wc_check.json").read_text(encoding="utf-8"))
    assert report["skipped"] == [{"id": "Q3", "name": "Third", "reason": "not drafted"}]
    assert (extra_env["content"] / "review" / "wc_check.md").read_text(encoding="utf-8").startswith("# ")

    built = bp.build_extra_pack("soccer/wc2026.json", "soccer-wc2026", "wc.csv", "soccer-wc2026", "World Cup 2026",
                                strip_evidence=True)
    assert built["count"] == 2 and built["pack_version"] == 1
    assert [x["id"] for x in built["left_out"]] == ["Q3"]
    pack = json.loads((extra_env["v1"] / "soccer" / "wc2026.json").read_text(encoding="utf-8"))
    assert [a["id"] for a in pack["athletes"]] == ["Q2", "Q1"]  # list order
    assert [(a["team"], a["squad_number"]) for a in pack["athletes"]] == [("Czech Republic", 2), ("Czech Republic", 1)]
    assert all(a["reviewed"] is False and "evidence" not in a["review"] for a in pack["athletes"])
    assert (pack["pack_id"], pack["title"], pack["sport"]) == ("soccer-wc2026", "World Cup 2026", "soccer")
    assert v.validate_extra_file("soccer/wc2026.json", extra_env["v1"]) == []
    # the index is untouched: listing the pack is --register-extra's job
    assert (extra_env["v1"] / "index.json").read_text(encoding="utf-8") == extra_env["index"]
    # drafts keep their evidence
    draft = json.loads((extra_env["content"] / "athletes" / "soccer-wc2026" / "Q1.json").read_text(encoding="utf-8"))
    assert draft["review"]["evidence"]


def test_build_extra_takes_shared_players_from_a_later_dir(extra_env):
    ce.run("wc.csv", "soccer-wc2026", extra_env["content"] / "review" / "wc_check", "2026-12-06", "2026-06-11")
    league = extra_env["content"] / "athletes" / "soccer-epl"
    league.mkdir()
    own = json.loads((extra_env["content"] / "athletes" / "soccer-wc2026" / "Q2.json").read_text(encoding="utf-8"))
    (league / "Q2.json").write_text(json.dumps(own), encoding="utf-8")
    (extra_env["content"] / "athletes" / "soccer-wc2026" / "Q2.json").unlink()
    rows = [_row("Q2", "Second", number="2", position="DF"), _row("Q1", "Test Player", number="9"),
            _row("Q3", "Third", number="3", position="FW")]
    for r in rows:
        r["team"] = "Arsenal"
    with open(extra_env["content"] / "lists" / "epl.csv", "w", newline="", encoding="utf-8") as f:
        writer = csv.DictWriter(f, fieldnames=LIST_FIELDS)
        writer.writeheader()
        writer.writerows(rows)
    shared_before = (extra_env["content"] / "athletes" / "soccer-wc2026" / "Q1.json").read_text(encoding="utf-8")
    built = bp.build_extra_pack("soccer/epl.json", "soccer-epl,soccer-wc2026", "epl.csv", "soccer-epl", "Premier League",
                                strip_evidence=True, exclude=frozenset({"Q3"}))
    assert built["count"] == 2
    assert built["left_out"] == [{"id": "Q3", "name": "Third", "status": "excluded"}]
    pack = json.loads((extra_env["v1"] / "soccer" / "epl.json").read_text(encoding="utf-8"))
    assert [(a["id"], a["team"]) for a in pack["athletes"]] == [("Q2", "Arsenal"), ("Q1", "Arsenal")]
    # the shared World Cup draft is read, not rewritten with the league's team
    assert (extra_env["content"] / "athletes" / "soccer-wc2026" / "Q1.json").read_text(encoding="utf-8") == shared_before


def test_build_extra_refuses_when_nothing_is_checked(extra_env):
    with pytest.raises(ValueError):
        bp.build_extra_pack("soccer/wc2026.json", "soccer-wc2026", "wc.csv", "soccer-wc2026", "World Cup 2026")


def test_validate_extra_catches_an_unlisted_bad_pack(tmp_path):
    pack = json.loads((FIXTURES / "soccer" / "wc2026.json").read_text(encoding="utf-8"))
    (tmp_path / "soccer").mkdir()
    (tmp_path / "soccer" / "wc2026.json").write_text(json.dumps(pack), encoding="utf-8")
    assert v.validate_extra_file("soccer/wc2026.json", tmp_path) == []
    del pack["athletes"][0]["team"]
    (tmp_path / "soccer" / "wc2026.json").write_text(json.dumps(pack), encoding="utf-8")
    assert any("'team'" in p for p in v.validate_extra_file("soccer/wc2026.json", tmp_path))
    assert v.validate_extra_file("soccer/missing.json", tmp_path) == ["soccer/missing.json: does not exist"]


# ── Photo URL: a smaller thumbnail step becomes the original ────────────────


def test_photo_uses_the_original_when_commons_returns_a_smaller_step():
    base = "https://upload.wikimedia.org/wikipedia/commons/3/3a/Francis_de_Vries.jpg"
    info = {
        "url": base + "?utm_source=commons.wikimedia.org&utm_content=original",
        "thumburl": "https://thumb.wikimedia.org/wikipedia/commons/thumb/3/3a/Francis_de_Vries.jpg/"
                    "500px-Francis_de_Vries.jpg?utm_source=commons.wikimedia.org",
        "descriptionurl": "https://commons.wikimedia.org/wiki/File:Francis_de_Vries.jpg",
        "extmetadata": {"LicenseShortName": {"value": "CC BY-SA 4.0"}, "Artist": {"value": "Jane Doe"}},
    }
    photo = fh.photo_from_imageinfo(info)
    assert photo["url"] == base
    info["thumburl"] = info["thumburl"].replace("500px-", "960px-")
    assert fh.photo_from_imageinfo(info)["url"].endswith("/960px-Francis_de_Vries.jpg")


def test_positions_seen_in_the_world_cup_squads_map_to_the_vocabulary():
    import wikidata_map as wm

    raw = ["left winger", "right winger", "inverted winger", "right-back", "left back", "attacker", "stopper"]
    out = wm.normalise_positions(raw, "soccer")
    assert out == ["winger", "full-back", "forward", "centre-back"]

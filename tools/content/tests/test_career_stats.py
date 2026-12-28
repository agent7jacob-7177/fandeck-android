"""Tests for tools/content/career_stats.py (task 932 extensions)."""
from __future__ import annotations

import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import career_stats as cs  # noqa: E402


def test_infobox_soccer_biography():
    wt = "{{Infobox soccer biography\n| name = Test\n| nationalyears1 = 2022&ndash;\n| nationalteam1 = [[United States men's national soccer team|United States]]\n| nationalcaps1 = 10\n| nationalgoals1 = 2\n}}"
    info = cs.parse_infobox(wt)
    assert len(info["national"]) == 1
    assert info["national"][0]["years"] == "2022–"
    assert info["national"][0]["apps"] == 10
    assert info["national"][0]["goals"] == 2
    assert info["national"][0]["team"] == "United States"


def test_parse_years():
    assert cs._parse_years("2021–") == ("2021", None)
    assert cs._parse_years("2021–present") == ("2021", None)
    assert cs._parse_years("2018–2022") == ("2018", "2022")
    assert cs._parse_years("2024") == ("2024", "2024")
    assert cs._parse_years("") == (None, None)


def test_match_senior_national_skips_youth_and_olympic():
    info = {
        "national": [
            {"n": 1, "years": "2021", "team": "South Africa Olympic", "link": "South Africa national football team", "apps": 3, "goals": 1},
            {"n": 2, "years": "2019", "team": "South Africa U20", "link": "South Africa national football team", "apps": 5, "goals": 0},
            {"n": 3, "years": "2021–", "team": "South Africa", "link": "South Africa national football team", "apps": 30, "goals": 6},
        ]
    }
    row = cs._match_senior_national(info, "South Africa men's national football team")
    assert row is not None
    assert row["n"] == 3
    assert row["apps"] == 30


def test_fill_wc2026_national(tmp_path, monkeypatch):
    cache_dir = tmp_path / "cache"
    cache_dir.mkdir()
    monkeypatch.setattr(cs, "CACHE", cache_dir)

    drafts_dir = tmp_path / "drafts"
    drafts_dir.mkdir()

    # Canonical anchor player (already has stats -> must not be touched)
    (drafts_dir / "Q1.json").write_text(json.dumps({
        "id": "Q1", "name": "Existing", "team": "Spain",
        "links": {"wikipedia": "https://en.wikipedia.org/wiki/Existing"},
        "teams": [{"team_id": "Q42267", "team_name": "Spain men's national football team", "kind": "national", "start": "2020", "loan": False, "stats": {"appearances": 10, "goals": 1}}],
    }), encoding="utf-8")

    # Missing national spell -> should be added
    (drafts_dir / "Q2.json").write_text(json.dumps({
        "id": "Q2", "name": "Missing Spell", "team": "Spain",
        "links": {"wikipedia": "https://en.wikipedia.org/wiki/Missing_Spell"},
        "teams": [{"team_id": "Q8682", "team_name": "Real Madrid", "kind": "club", "start": "2019", "loan": False, "stats": {"appearances": 50, "goals": 5}}],
    }), encoding="utf-8")
    cs.cache_path("Missing_Spell").write_text(json.dumps({
        "title": "Missing Spell", "revid": 12345, "timestamp": "2026-12-20T00:00:00Z",
        "wikitext": "{{Infobox football biography|nationalyears1=2023–|nationalteam1=[[Spain national football team|Spain]]|nationalcaps1=12|nationalgoals1=3|ntupdate=15 November 2026}}",
    }), encoding="utf-8")

    res = cs.fill_wc2026_national(drafts_dir=drafts_dir, dry_run=False)
    assert res["skipped_has_stats"] == 1
    assert len(res["filled"]) == 1
    assert res["still_missing"] == []

    q2 = json.loads((drafts_dir / "Q2.json").read_text(encoding="utf-8"))
    nats = [t for t in q2["teams"] if t["kind"] == "national"]
    assert len(nats) == 1
    assert nats[0]["team_id"] == "Q42267"
    assert nats[0]["stats"] == {"appearances": 12, "goals": 3}
    assert nats[0]["source"] == "infobox"
    assert nats[0]["as_of"] == "2026-11-15"
    assert nats[0]["revid"] == 12345

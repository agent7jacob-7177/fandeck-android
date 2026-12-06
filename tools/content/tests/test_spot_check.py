"""The spot check of an extra pack (task 536): hints, applying decisions, the review page helpers.

Stdlib + pytest only; no network.
"""
from __future__ import annotations

import json
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import spot_check as sc  # noqa: E402
import validate as v  # noqa: E402

WIKI = "https://en.wikipedia.org/wiki/Test_Player"


def _athlete() -> dict:
    facts = [
        ("Player has won eight titles.", "He has won eight titles."),
        ("Player signed for Sparta Prague in 2019.", "In 2019, he signed for Sparta Prague."),
    ]
    events = [
        ("2022-09-10", "debut", "Player made his debut for Sparta Prague.", "He made his debut on 10 September 2022."),
        ("2021-05-01", "milestone", "Player scored his first goal.", "He scored his first goal in 2021."),
    ]
    ath = {
        "id": "Q1", "name": "Test Player", "sport": "soccer", "reviewed": False, "countries": [], "positions": [],
        "teams": [], "awards": [], "links": {"wikipedia": WIKI}, "sources": [WIKI], "team": "Czech Republic",
        "facts": [{"text": t, "source_url": WIKI} for t, _ in facts],
        "events": [{"date": d, "kind": k, "text": t, "source_url": WIKI} for d, k, t, _ in events],
        "review": {"status": "checked", "flags": ["record_claim"], "evidence":
                   [{"type": "fact", "text": t, "quote": q} for t, q in facts]
                   + [{"type": "event", "text": t, "quote": q} for _, _, t, q in events]},
    }
    return ath


def test_hints_point_at_unquoted_names_dates_and_running_totals():
    ath = _athlete()
    hints = sc.item_hints(ath["events"][0], "He made his debut on 10 September 2022.", "event", ath["name"])
    assert hints == ["not in quote: Prague, Sparta"]
    assert sc.item_hints(ath["events"][1], "He scored his first goal in 2021.", "event", ath["name"]) == [
        "month may not in quote"]
    assert "present perfect" in sc.item_hints(ath["facts"][0], "He has won eight titles.", "fact", ath["name"])[0]
    assert sc.item_hints({"date": "2019", "text": "x"}, "in the 2019–20 season", "event", "") == []


def test_apply_fixes_drops_and_approves_with_a_record():
    ath = _athlete()
    decision = {"id": "Q1", "card": "approve", "items": [
        {"type": "fact", "n": 0, "action": "drop", "cat": "undated_standing", "reason": "no date"},
        {"type": "event", "n": 0, "action": "fix", "cat": "unsupported_detail", "text": "Player made his debut.",
         "reason": "quote names no club"},
        {"type": "event", "n": 1, "action": "fix", "cat": "wrong_date", "text": "Player scored his first goal.",
         "date": "2021"},
    ]}
    log = sc.apply_card(ath, decision)
    assert ath["reviewed"] is True
    assert ath["review"]["status"] == "approved" and ath["review"]["approved_by"] == sc.APPROVED_BY
    assert [f["text"] for f in ath["facts"]] == ["Player signed for Sparta Prague in 2019."]
    assert [(e["date"], e["text"]) for e in ath["events"]] == [
        ("2022-09-10", "Player made his debut."), ("2021", "Player scored his first goal.")]
    ev = ath["review"]["evidence"]
    assert ev[0]["rejected"] and ev[0]["reason"].startswith("spot check (task 536)")
    assert ev[2]["text"] == "Player made his debut." and ev[2]["fixed_from"].endswith("for Sparta Prague.")
    assert log["kept"] == 1 and len(log["fixed"]) == 2 and len(log["dropped"]) == 1
    assert log["fixed"][1]["changed"] == {"date": ["2021-05-01", "2021"]}
    # The quote still resolves for the fixed text, and a second run leaves the card alone.
    assert sc._quote(ev, "event", "Player made his debut.") == "He made his debut on 10 September 2022."
    assert sc.apply_card(ath, decision) == {"id": "Q1", "skipped": "already approved"}


def test_apply_hold_keeps_the_card_checked_and_rejects_bad_input():
    ath = _athlete()
    sc.apply_card(ath, {"id": "Q1", "card": "hold", "note": "intro is about someone else"})
    assert ath["reviewed"] is False and ath["review"]["status"] == "checked"
    with pytest.raises(ValueError):
        sc.apply_card(_athlete(), {"id": "Q1", "card": "approve", "items": [{"type": "fact", "n": 9, "action": "drop"}]})
    with pytest.raises(ValueError):
        sc.apply_card(_athlete(), {"id": "Q1", "card": "approve", "items": [
            {"type": "event", "n": 0, "action": "fix", "text": "x", "date": "10 Sep 2022"}]})


def test_approved_extra_pack_athlete_passes_validate():
    ath = _athlete()
    sc.apply_card(ath, {"id": "Q1", "card": "approve", "items": []})
    assert not [p for p in v._review_problems(ath, "a", extra=True)]


def test_text_fragment_link_highlights_the_quote():
    assert sc.text_fragment_url(WIKI, "He made his debut, aged 17.") == WIKI + "#:~:text=He%20made%20his%20debut%2C%20aged%2017"
    long = "On 9 October 2011, under interim-coach Alfredo Tena, Jiménez made his professional debut against Morelia."
    url = sc.text_fragment_url(WIKI, long)
    assert url.startswith(WIKI + "#:~:text=On%209%20October%202011%2C%20under,")
    assert url.endswith("professional%20debut%20against%20Morelia") and "interim-coach" not in url
    assert sc.text_fragment_url(WIKI, "") == WIKI


def test_choose_cards_spreads_teams_and_covers_kinds():
    athletes, entries, records = {}, {}, {}
    for i in range(60):
        q = f"Q{i}"
        n_items = i % 4
        athletes[q] = {"id": q, "photo": None if i % 5 == 0 else {"url": "x"},
                       "facts": [{"text": "f"}] * n_items, "events": []}
        entries[q] = {"team": f"T{i % 25}", "review_flags": ["record_claim"] if i % 2 else []}
        records[q] = {"card": "approve", "fixed": [{"x": 1}] if i % 3 == 0 else [], "dropped": []}
    chosen = sc.choose_cards(athletes, entries, records, 20)
    assert len(chosen) == len(set(chosen)) == 20
    assert len({entries[q]["team"] for q in chosen}) >= 18  # a quota may repeat a team when it must
    assert any(not athletes[q]["facts"] for q in chosen)
    assert any(athletes[q]["photo"] is None for q in chosen)
    assert any(not entries[q]["review_flags"] for q in chosen)
    assert any(entries[q]["review_flags"] and records[q]["fixed"] for q in chosen)


def test_page_card_shows_quote_link_fix_and_drop(tmp_path):
    ath = _athlete()
    log = sc.apply_card(ath, {"id": "Q1", "card": "approve", "items": [
        {"type": "fact", "n": 0, "action": "drop", "cat": "undated_standing", "reason": "no date"},
        {"type": "event", "n": 0, "action": "fix", "cat": "unsupported_detail", "text": "Player made his debut."}]})
    html = sc._render_card(ath, {"team": "Czech Republic", "review_flags": ["record_claim"], "why": "flagged"},
                           log, tmp_path)
    assert "Player made his debut." in html and "He made his debut on 10 September 2022." in html
    assert "#:~:text=He%20made%20his%20debut" in html
    assert "made his debut for Sparta Prague." in html  # the "was" line
    assert "<s>Player has won eight titles.</s>" in html
    assert "no photo" in html
    json.dumps(log)  # the log is plain JSON

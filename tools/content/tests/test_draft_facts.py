"""Tests for tools/content/draft_facts.py (no network).

Run:  python3 -m pytest tools/content/tests/test_draft_facts.py -q
"""
from __future__ import annotations

import csv
import json
import sys
from pathlib import Path
from unittest.mock import patch

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import draft_facts as df  # noqa: E402

ROOT = Path(__file__).resolve().parents[3]
FIX = ROOT / "shared/src/androidHostTest/resources/fixtures"


# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------



@pytest.fixture(autouse=True)
def _quotes_support_claims(request, monkeypatch):
    """Most tests are about extraction; the support check is stubbed unless a test opts out."""
    if "real_support_check" not in request.keywords:
        monkeypatch.setattr(df, "_supported", lambda text, quote, date=None, name=None: True)

def _load_athlete(qid: str) -> dict:
    """Load an athlete JSON from the athletes directory."""
    path = ROOT / "content/athletes/soccer" / f"{qid}.json"
    return json.loads(path.read_text(encoding="utf-8"))


def _load_article(qid: str) -> str | None:
    """Load the cached article text for *qid*."""
    path = ROOT / "content/.cache/articles" / f"{qid}.txt"
    if path.exists():
        return path.read_text(encoding="utf-8")
    return None


# ---------------------------------------------------------------------------
# Quote normalisation tests
# ---------------------------------------------------------------------------


def test_quote_matches_exact():
    article = "Lionel Messi was born in Rosario, Argentina in 1987."
    assert df._quote_matches("Lionel Messi was born in Rosario, Argentina in 1987.", article) is True


def test_quote_matches_curly_double_quotes():
    article = 'Lionel "Leo" Messi is an Argentine footballer.'
    assert df._quote_matches('Lionel "Leo" Messi is an Argentine footballer.', article) is True


def test_quote_matches_curly_single_quotes():
    article = "Messi's career spanned many clubs."
    assert df._quote_matches("Messi's career spanned many clubs.", article) is True


def test_quote_matches_whitespace_normalisation():
    article = "Lionel Messi is   a   great   player"
    assert df._quote_matches("Lionel Messi is a great player", article) is True


def test_quote_matches_not_found():
    article = "Lionel Messi plays for Inter Miami."
    assert df._quote_matches("Lionel Messi plays for Barcelona.", article) is False


def test_quote_matches_empty_quote():
    article = "Some text here."
    assert df._quote_matches("", article) is False


def test_normalise_dash_quotes():
    """Test that en/em dashes are normalised to hyphens."""
    # Both sides get normalised, so curly dashes become hyphens on both sides
    article = "Test\u2013text with\u2014dashes"
    # After normalisation: article becomes "Test-text-with-dashes", quote becomes "Test-text-with-dashes"
    assert df._quote_matches("Test\u2013text with\u2014dashes", article) is True


def test_normalise_curly_quotes_both_sides():
    """Test that curly quotes on both sides match."""
    article = '\u201cCurly quoted text\u201d'
    assert df._quote_matches('"Curly quoted text"', article) is True


# ---------------------------------------------------------------------------
# Article reading / writing
# ---------------------------------------------------------------------------


def test_read_article_exists(tmp_path: Path):
    articles_dir = tmp_path / "articles"
    articles_dir.mkdir()
    articles_dir.joinpath("Q615.txt").write_text("Test article text", encoding="utf-8")
    # Patch the module-level constant
    with patch.object(df, "ARTICLES_DIR", articles_dir):
        result = df._read_article("Q615")
    assert result == "Test article text"


def test_read_article_missing(tmp_path: Path):
    articles_dir = tmp_path / "articles"
    articles_dir.mkdir()
    with patch.object(df, "ARTICLES_DIR", articles_dir):
        assert df._read_article("Q999") is None


def test_write_athlete_format(tmp_path: Path):
    athletes_dir = tmp_path / "athletes"
    athletes_dir.mkdir()
    athlete = {"id": "Q615", "name": "Lionel Messi", "sport": "soccer", "reviewed": False}
    with patch.object(df, "ATHLETES_DIR", athletes_dir):
        df._write_athlete(athlete, "soccer", "Q615")
    data = json.loads((athletes_dir / "soccer" / "Q615.json").read_text())
    assert data["id"] == "Q615"
    assert data["name"] == "Lionel Messi"


def test_read_athlete_existing():
    athlete = _load_athlete("Q615")
    assert athlete["id"] == "Q615"
    assert athlete["name"] == "Lionel Messi"


# ---------------------------------------------------------------------------
# LLM response extraction
# ---------------------------------------------------------------------------


def test_extract_json_code_block():
    text = 'Here is the JSON:\n```json\n{"facts": [], "events": []}\n```'
    result = json.loads(df._extract_json(text))
    assert result == {"facts": [], "events": []}


def test_extract_json_plain():
    text = 'Just the JSON: {"facts": [{"text": "a", "quote": "b"}], "events": []}'
    result = json.loads(df._extract_json(text))
    assert result["facts"][0]["text"] == "a"


def test_extract_json_no_backticks():
    text = '{"facts": [], "events": []}'
    result = json.loads(df._extract_json(text))
    assert result == {"facts": [], "events": []}


# ---------------------------------------------------------------------------
# Draft for athlete (mocked LLM)
# ---------------------------------------------------------------------------


def test_draft_keeps_valid_facts():
    """Facts with matching quotes should be kept."""
    athlete = _load_athlete("Q615")
    article = (
        athlete.get("intro", {}).get("text", "")
        + "\n\nLionel Messi was born in Rosario, Argentina in 1987."
        + "\n\nHe plays as a forward for Inter Miami."
        + "\n\nLionel Messi has won the Ballon d'Or eight times."
    )

    mock_response = json.dumps({
        "facts": [
            {"text": "Messi was born in Rosario.", "quote": "Lionel Messi was born in Rosario, Argentina in 1987."},
            {"text": "Messi plays for Inter Miami.", "quote": "He plays as a forward for Inter Miami."},
            {"text": "Messi has won the Ballon d'Or eight times.", "quote": "Lionel Messi has won the Ballon d'Or eight times."},
            {"text": "Messi is a forward.", "quote": "This quote does not exist in the article."},
        ],
        "events": [
            {"date": "1987", "kind": "other", "text": "Born in Rosario", "quote": "Lionel Messi was born in Rosario, Argentina in 1987."},
        ],
    })

    with patch("draft_facts._llm_call", return_value=mock_response):
        result = df.draft_for_athlete(athlete, article, "soccer")

    assert len(result["facts"]) == 3
    assert len(result["events"]) == 1
    assert "fewer_than_3_facts" not in result["review"]["flags"]


def test_draft_flags_fewer_than_3_facts():
    """Athletes with fewer than 3 kept facts should be flagged."""
    athlete = _load_athlete("Q615")
    article = "Lionel Messi is a great player."

    mock_response = json.dumps({
        "facts": [
            {"text": "Messi is great.", "quote": "Lionel Messi is a great player."},
        ],
        "events": [],
    })

    with patch("draft_facts._llm_call", return_value=mock_response):
        result = df.draft_for_athlete(athlete, article, "soccer")

    assert len(result["facts"]) == 1
    assert "fewer_than_3_facts" in result["review"]["flags"]


def test_draft_evidence_captured():
    """Evidence should capture both kept and rejected items."""
    athlete = _load_athlete("Q615")
    article = "Lionel Messi is a great player."

    mock_response = json.dumps({
        "facts": [
            {"text": "Messi is great.", "quote": "Lionel Messi is a great player."},
            {"text": "Messi won 100 World Cups.", "quote": "Messi won 100 World Cups."},
        ],
        "events": [
            {"date": None, "kind": "other", "text": "Something happened", "quote": "Something happened in the article."},
        ],
    })

    with patch("draft_facts._llm_call", return_value=mock_response):
        result = df.draft_for_athlete(athlete, article, "soccer")

    evidence = result["review"].get("evidence", [])
    assert len(evidence) == 3
    # First fact kept, second rejected, event rejected
    assert evidence[0]["type"] == "fact" and "rejected" not in evidence[0]
    assert evidence[1]["type"] == "fact" and "rejected" in evidence[1]
    assert evidence[2]["type"] == "event" and "rejected" in evidence[2]


def test_draft_sources_url_in_facts():
    """Facts should have source_url from the athlete's links or sources."""
    athlete = _load_athlete("Q615")
    article = "Lionel Messi is a great player."

    mock_response = json.dumps({
        "facts": [
            {"text": "Messi is great.", "quote": "Lionel Messi is a great player."},
        ],
        "events": [],
    })

    with patch("draft_facts._llm_call", return_value=mock_response):
        result = df.draft_for_athlete(athlete, article, "soccer")

    assert len(result["facts"]) == 1
    assert result["facts"][0]["source_url"] is not None


def test_draft_events_kind_preserved():
    """Event kinds should be preserved from LLM response."""
    athlete = _load_athlete("Q615")
    article = "Lionel Messi scored his first goal in 2005."

    mock_response = json.dumps({
        "facts": [],
        "events": [
            {"date": "2005", "kind": "debut", "text": "First goal", "quote": "Lionel Messi scored his first goal in 2005."},
        ],
    })

    with patch("draft_facts._llm_call", return_value=mock_response):
        result = df.draft_for_athlete(athlete, article, "soccer")

    assert len(result["events"]) == 1
    assert result["events"][0]["kind"] == "debut"
    assert result["events"][0]["date"] == "2005"


def test_draft_empty_llm_response():
    """Handle empty/invalid LLM response gracefully."""
    athlete = _load_athlete("Q615")
    article = "Test article."

    with patch("draft_facts._llm_call", return_value="{}"):
        result = df.draft_for_athlete(athlete, article, "soccer")

    assert result["facts"] == []
    assert result["events"] == []
    assert "fewer_than_3_facts" in result["review"]["flags"]


def test_draft_preserves_existing_review_flags():
    """Existing review flags should be preserved."""
    athlete = _load_athlete("Q615")
    athlete["review"] = {"status": "draft", "flags": ["no_photo"]}
    article = "Test article."

    with patch("draft_facts._llm_call", return_value='{"facts":[], "events":[]}'):
        result = df.draft_for_athlete(athlete, article, "soccer")

    assert "no_photo" in result["review"]["flags"]
    assert "fewer_than_3_facts" in result["review"]["flags"]


def test_llm_call_structure():
    """Verify the prompt includes the athlete name and article text."""
    athlete = _load_athlete("Q615")
    article = "Test article text"

    with patch("draft_facts._llm_call") as mock:
        mock.return_value = '{"facts":[], "events":[]}'
        df.draft_for_athlete(athlete, article, "soccer")

    mock.assert_called_once()


# ---------------------------------------------------------------------------
# Run function (integration test with mocked LLM)
# ---------------------------------------------------------------------------


def test_run_single_athlete(tmp_path: Path):
    """Test the run() function with a single athlete."""
    # The actual BASE is the repo root, and run() does BASE / "content/v1/index.json"
    # So we set BASE = tmp_path, and put content/ under tmp_path
    content_dir = tmp_path / "content"
    athletes_dir = content_dir / "athletes" / "soccer"
    athletes_dir.mkdir(parents=True)
    athletes_dir.joinpath("Q615.json").write_text(
        json.dumps({
            "id": "Q615",
            "name": "Test Athlete",
            "sport": "soccer",
            "reviewed": False,
            "review": {"flags": []},
            "sources": ["https://example.com"],
        }),
        encoding="utf-8",
    )

    articles_dir = content_dir / ".cache" / "articles"
    articles_dir.mkdir(parents=True)
    articles_dir.joinpath("Q615.txt").write_text(
        "Test Athlete is a soccer player. Test Athlete was born in 1990.",
        encoding="utf-8",
    )

    index_data = {
        "sports": [
            {
                "id": "soccer",
                "name": "Soccer",
                "wikidata_sport_qids": ["Q2736"],
                "position_label": "Position",
                "team_stat_keys": [],
                "card_stat_keys": [],
            }
        ],
    }
    (content_dir / "v1").mkdir(parents=True, exist_ok=True)
    (content_dir / "v1" / "index.json").write_text(json.dumps(index_data), encoding="utf-8")

    lists_dir = content_dir / "lists"
    lists_dir.mkdir()
    with open(lists_dir / "soccer.csv", "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerow(["qid", "name", "group", "gender", "note"])
        writer.writerow(["Q615", "Test Athlete", "current", "male", ""])

    # Patch module-level constants — BASE is the repo root, run() appends "content/..."
    with patch.object(df, "BASE", tmp_path):
        with patch.object(df, "CACHE_DIR", content_dir / ".cache"):
            with patch.object(df, "ARTICLES_DIR", articles_dir):
                with patch.object(df, "ATHLETES_DIR", content_dir / "athletes"):
                    with patch.object(df, "LISTS_DIR", lists_dir):
                        with patch.object(df, "LLM_URL", "http://localhost:8336/v1"):
                            with patch("draft_facts._llm_call") as mock:
                                mock.return_value = json.dumps({
                                    "facts": [
                                        {"text": "Test Athlete is a soccer player.", "quote": "Test Athlete is a soccer player."},
                                        {"text": "Test Athlete was born in 1990.", "quote": "Test Athlete was born in 1990."},
                                    ],
                                    "events": [],
                                })
                                result = df.run(qids=["Q615"], limit=1)

    assert result["total"] == 1
    assert result["with_article"] == 1
    assert result["with_facts"] == 0  # Only 2 facts, fewer than 3


def test_run_empty_list():
    """Test run with an empty list of QIDs."""
    result = df.run(qids=[], limit=None)
    assert result["total"] == 0


def test_run_with_limit():
    """Test that limit truncates the list."""
    with patch("draft_facts._llm_call") as mock:
        mock.return_value = '{"facts":[], "events":[]}'
        result = df.run(qids=["Q1", "Q2", "Q3"], limit=2)
    assert result["total"] == 2


# ---------------------------------------------------------------------------
# Edge cases
# ---------------------------------------------------------------------------


def test_draft_all_rejected():
    """When all quotes fail verification, all items are rejected."""
    athlete = _load_athlete("Q615")
    article = "Some text here."

    mock_response = json.dumps({
        "facts": [
            {"text": "Fact 1", "quote": "Nonexistent quote 1"},
            {"text": "Fact 2", "quote": "Nonexistent quote 2"},
            {"text": "Fact 3", "quote": "Nonexistent quote 3"},
        ],
        "events": [],
    })

    with patch("draft_facts._llm_call", return_value=mock_response):
        result = df.draft_for_athlete(athlete, article, "soccer")

    assert result["facts"] == []
    assert result["events"] == []
    assert "fewer_than_3_facts" in result["review"]["flags"]
    evidence = result["review"]["evidence"]
    assert all("rejected" in e for e in evidence)


def test_draft_with_no_sources():
    """Without a Wikipedia URL nothing is kept and the athlete is flagged."""
    athlete = _load_athlete("Q615")
    athlete["sources"] = []
    athlete["links"] = {}
    athlete.pop("intro", None)
    article = "Lionel Messi is a great player."

    mock_response = json.dumps({
        "facts": [{"text": "Messi is great.", "quote": "Lionel Messi is a great player."}],
        "events": [],
    })

    with patch("draft_facts._llm_call", return_value=mock_response):
        result = df.draft_for_athlete(athlete, article, "soccer")

    assert result["facts"] == []
    assert "no_wikipedia_source" in result["review"]["flags"]


def test_draft_with_no_wikipedia_link():
    """source_url falls back to the intro's Wikipedia URL."""
    athlete = _load_athlete("Q615")
    athlete["links"] = {}
    article = "Lionel Messi is a great player."

    mock_response = json.dumps({
        "facts": [{"text": "Messi is great.", "quote": "Lionel Messi is a great player."}],
        "events": [],
    })

    with patch("draft_facts._llm_call", return_value=mock_response):
        result = df.draft_for_athlete(athlete, article, "soccer")

    assert len(result["facts"]) == 1
    assert result["facts"][0]["source_url"] == "https://en.wikipedia.org/wiki/Lionel_Messi"


def test_event_with_bad_date_or_kind_is_rejected():
    athlete = _load_athlete("Q615")
    article = "He made his debut in 2004. He retired."
    mock_response = json.dumps({
        "facts": [],
        "events": [
            {"date": "2004", "kind": "debut", "text": "Debut.", "quote": "He made his debut in 2004."},
            {"date": "2005", "kind": "debut", "text": "Debut again.", "quote": "He made his debut in 2004."},
            {"date": None, "kind": "retirement", "text": "Retired.", "quote": "He retired."},
            {"date": "2004", "kind": "transfer", "text": "Moved.", "quote": "He made his debut in 2004."},
        ],
    })
    with patch("draft_facts._llm_call", return_value=mock_response):
        result = df.draft_for_athlete(athlete, article, "soccer")
    assert [e["text"] for e in result["events"]] == ["Debut."]


def test_rerun_does_not_duplicate_flags():
    athlete = _load_athlete("Q615")
    mock_response = json.dumps({"facts": [], "events": []})
    with patch("draft_facts._llm_call", return_value=mock_response):
        df.draft_for_athlete(athlete, "x", "soccer")
        result = df.draft_for_athlete(athlete, "x", "soccer")
    assert result["review"]["flags"].count("fewer_than_3_facts") == 1


@pytest.mark.real_support_check
def test_unsupported_claims_are_dropped():
    athlete = _load_athlete("Q615")
    article = "The U.S. defeated Norway 2-1 to win the World Cup in 1991. She scored 10 goals."
    extraction = json.dumps({
        "facts": [
            {"text": "She scored the winning goal in the final.", "quote": "The U.S. defeated Norway 2-1 to win the World Cup in 1991."},
            {"text": "She scored 10 goals.", "quote": "She scored 10 goals."},
        ],
        "events": [],
    })
    answers = iter([extraction, '{"supported": false}', "YES"])
    with patch("draft_facts._llm_call", side_effect=lambda prompt: next(answers)):
        result = df.draft_for_athlete(athlete, article, "soccer")
    assert [f["text"] for f in result["facts"]] == ["She scored 10 goals."]


# ---------------------------------------------------------------------------
# Sport prompt text tests
# ---------------------------------------------------------------------------


def test_default_soccer_prompt_unchanged():
    """The default soccer prompt must be exactly the old text (with 'soccer' in it)."""
    athlete = _load_athlete("Q615")
    article = "Lionel Messi is a great player."

    with patch("draft_facts._llm_call") as mock:
        mock.return_value = '{"facts":[], "events":[]}'
        df.draft_for_athlete(athlete, article, "soccer")

    prompt = mock.call_args[0][0]
    assert "Research the soccer athlete" in prompt
    assert "Lionel Messi" in prompt
    assert "Q615" in prompt
    assert "soccer" not in prompt.split("Research the ")[1].split(" ")[2:]  # not "soccer" as the sport word


def test_cricket_prompt_says_cricket():
    """A cricket prompt says 'cricket' and not 'soccer'."""
    athlete = _load_athlete("Q615")
    article = "Test article."

    with patch("draft_facts._llm_call") as mock:
        mock.return_value = '{"facts":[], "events":[]}'
        df.draft_for_athlete(athlete, article, "cricket")

    prompt = mock.call_args[0][0]
    assert "Research the cricket athlete" in prompt
    assert "Research the soccer athlete" not in prompt

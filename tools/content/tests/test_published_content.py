"""The files under content/v1/ as they would go live: a pack the app cannot read must not merge."""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import validate as v  # noqa: E402


def test_published_content_is_valid():
    assert v.validate_all() == []


def test_a_season_is_not_an_event_date():
    athlete = {"events": [{"date": "2012-13", "kind": "other", "text": "Won the league."}]}
    assert any("events[0].date" in p for p in v._validate_athlete(athlete, "a.json"))

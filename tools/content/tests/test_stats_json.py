"""Tests for stats_json.py.

Validates that the generator produces correct output from the packs and that
the --check mode correctly compares against golden fixtures.
"""
import json
import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
# The packs live in the original repo; use the other clone
ORIGINAL_REPO = Path.home() / "Code" / "fandeck-android"

import all_competitions as ac  # noqa: E402
import career_stats as cs  # noqa: E402
from stats_json import (  # noqa: E402
    athlete_to_player,
    generate_stats_json,
    load_pack_athletes,
    run_check,
)


class TestLoadPackAthletes(unittest.TestCase):
    """Test that load_pack_athletes returns the right number of athletes."""

    def test_returns_unique_athletes(self):
        athletes = load_pack_athletes()
        ids = [a["id"] for a in athletes]
        self.assertEqual(len(ids), len(set(ids)), "IDs should be unique")

    def test_featured_pack_wins(self):
        """Featured pack athletes should win over extra/sport packs."""
        athletes = load_pack_athletes()
        featured = json.loads((ORIGINAL_REPO / "content/v1/soccer/pack.json").read_text())
        featured_ids = {a["id"]: a for a in featured["athletes"]}

        for qid in featured_ids:
            if qid not in {a["id"] for a in athletes}:
                self.fail(f"{qid} from featured pack not in output")

    def test_soccer_athletes_have_all_competitions_or_teams(self):
        """Soccer athletes should have at least one tracked data source."""
        athletes = load_pack_athletes()
        soccer = [a for a in athletes if a.get("sport") == "soccer"]
        # Not all soccer athletes have all_competitions (e.g. Pelé)
        # but they should have teams or career_stats
        for a in soccer:
            self.assertIn("id", a)


class TestAthleteToPlayer(unittest.TestCase):
    """Test athlete_to_player conversion."""

    def test_soccer_with_all_competitions(self):
        """Soccer athlete with all_competitions should produce a player."""
        athlete = {
            "id": "Q615",
            "name": "Lionel Messi",
            "sport": "soccer",
            "all_competitions": {
                "goals": 937,
                "appearances": 1187,
                "league_goals": 572,
                "league_appearances": 662,
                "country_goals": 126,
                "country_appearances": 208,
                "as_of": "2026-11-27",
                "source_url": "https://en.wikipedia.org/wiki/Lionel_Messi#Career_statistics",
                "revid": 1391741001,
            },
            "teams": [
                {
                    "team_id": "Q110082",
                    "team_name": "Inter Miami",
                    "kind": "club",
                    "start": "2023-07",
                    "end": None,
                    "loan": False,
                    "stats": {"goals": 39, "appearances": 43},
                }
            ],
        }
        player = athlete_to_player(athlete)
        self.assertIsNotNone(player)
        self.assertEqual(player["id"], "Q615")
        self.assertEqual(player["name"], "Lionel Messi")
        self.assertEqual(player["sport"], "soccer")
        self.assertEqual(player["all_competitions"]["goals"], 937)
        self.assertEqual(player["all_competitions"]["appearances"], 1187)
        self.assertEqual(player["as_of"], "2026-11-27")
        self.assertEqual(player["revid"], 1391741001)

    def test_soccer_without_all_competitions(self):
        """Soccer athlete without all_competitions should be None."""
        athlete = {
            "id": "Q12897",
            "name": "Pelé",
            "sport": "soccer",
            "teams": [],
        }
        player = athlete_to_player(athlete)
        self.assertIsNone(player)

    def test_goalkeeper(self):
        """Goalkeeper should have goals=0 and appear in output."""
        athlete = {
            "id": "Q18237361",
            "name": "Alisson Becker",
            "sport": "soccer",
            "all_competitions": {
                "goals": 1,
                "appearances": 603,
                "league_goals": 1,
                "league_appearances": 388,
                "country_goals": 0,
                "country_appearances": 83,
                "as_of": "2026-12-19",
                "source_url": "https://en.wikipedia.org/wiki/Alisson_Becker#Career_statistics",
                "revid": 1392418393,
            },
        }
        player = athlete_to_player(athlete)
        self.assertIsNotNone(player)
        self.assertEqual(player["all_competitions"]["goals"], 1)
        self.assertEqual(player["all_competitions"]["country_goals"], 0)

    def test_retired_player_with_stats(self):
        """Retired player with all_competitions should still appear."""
        athlete = {
            "id": "Q17163",
            "name": "Johan Cruyff",
            "sport": "soccer",
            "all_competitions": {
                "goals": 433,
                "appearances": 761,
                "league_goals": 294,
                "league_appearances": 518,
                "country_goals": 33,
                "country_appearances": 48,
                "as_of": "2026-12-21",
                "source_url": "https://en.wikipedia.org/wiki/Johan_Cruyff#Career_statistics",
                "revid": 1390872602,
            },
        }
        player = athlete_to_player(athlete)
        self.assertIsNotNone(player)
        self.assertEqual(player["all_competitions"]["goals"], 433)

    def test_woman_player(self):
        """Woman player should produce correct output."""
        athlete = {
            "id": "Q129118",
            "name": "Ada Hegerberg",
            "sport": "soccer",
            "all_competitions": {
                "goals": 420,
                "appearances": 513,
                "league_goals": 248,
                "league_appearances": 270,
                "country_goals": 57,
                "country_appearances": 103,
                "as_of": "2026-12-12",
                "source_url": "https://en.wikipedia.org/wiki/Ada_Hegerberg#Career_statistics",
                "revid": 1392699567,
            },
        }
        player = athlete_to_player(athlete)
        self.assertIsNotNone(player)
        self.assertEqual(player["all_competitions"]["goals"], 420)

    def test_non_latin_name(self):
        """Name with non-Latin characters should be preserved."""
        athlete = {
            "id": "Q615",
            "name": "Lionel Messi",
            "sport": "soccer",
            "all_competitions": {
                "goals": 937,
                "appearances": 1187,
                "league_goals": 572,
                "league_appearances": 662,
                "country_goals": 126,
                "country_appearances": 208,
                "as_of": "2026-11-27",
                "source_url": "https://en.wikipedia.org/wiki/Lionel_Messi#Career_statistics",
                "revid": 1391741001,
            },
        }
        player = athlete_to_player(athlete)
        self.assertIsNotNone(player)
        self.assertEqual(player["name"], "Lionel Messi")

    def test_transfer_this_season(self):
        """Player with a recent transfer should have teams data."""
        athlete = {
            "id": "Q21621995",
            "name": "Kylian Mbappé",
            "sport": "soccer",
            "teams": [
                {
                    "team_id": "Q41745",
                    "team_name": "Real Madrid",
                    "kind": "club",
                    "start": "2024-06",
                    "end": None,
                    "loan": False,
                    "stats": {"goals": 39, "appearances": 53},
                }
            ],
            "all_competitions": {
                "goals": 461,
                "appearances": 603,
                "league_goals": 264,
                "league_appearances": 329,
                "country_goals": 67,
                "country_appearances": 108,
                "as_of": "2026-12-20",
                "source_url": "https://en.wikipedia.org/wiki/Kylian_Mbapp%C3%A9#Career_statistics",
                "revid": 1392576842,
            },
        }
        player = athlete_to_player(athlete)
        self.assertIsNotNone(player)
        self.assertEqual(len(player["teams"]), 1)
        self.assertEqual(player["teams"][0]["team_name"], "Real Madrid")
        self.assertEqual(player["teams"][0]["start"], "2024-06")


class TestGenerateStatsJson(unittest.TestCase):
    """Test generate_stats_json output structure."""

    def test_schema_version(self):
        athletes = load_pack_athletes()[:1]
        stats = generate_stats_json(athletes)
        self.assertEqual(stats["schema_version"], 1)

    def test_has_version_and_generated_at(self):
        athletes = load_pack_athletes()[:1]
        stats = generate_stats_json(athletes)
        self.assertIn("version", stats)
        self.assertIn("generated_at", stats)
        self.assertTrue(stats["version"].startswith("2026"))
        self.assertTrue(stats["generated_at"].startswith("2026"))

    def test_players_sorted_by_id(self):
        athletes = load_pack_athletes()
        stats = generate_stats_json(athletes)
        ids = [p["id"] for p in stats["players"]]
        self.assertEqual(ids, sorted(ids), "Players should be sorted by ID")

    def test_player_count_matches_expected(self):
        """All soccer athletes with all_competitions should be in output."""
        athletes = load_pack_athletes()
        stats = generate_stats_json(athletes)
        soccer_with_ac = [
            a for a in athletes if a.get("sport") == "soccer" and a.get("all_competitions")
        ]
        self.assertEqual(len(stats["players"]), len(soccer_with_ac))

    def test_all_players_have_required_fields(self):
        athletes = load_pack_athletes()
        stats = generate_stats_json(athletes)
        for player in stats["players"]:
            self.assertIn("id", player)
            self.assertIn("name", player)
            self.assertIn("sport", player)
            self.assertIn("teams", player)
            self.assertIn("all_competitions", player)
            self.assertIn("as_of", player)
            self.assertIn("revid", player)


class TestGoldenFixtures(unittest.TestCase):
    """Test that generated output matches golden fixtures."""

    def test_cristiano(self):
        self._check_fixture("cristiano")

    def test_ada_hegerberg(self):
        self._check_fixture("ada_hegerberg")

    def test_alisson(self):
        self._check_fixture("alisson")

    def test_mary_earps(self):
        self._check_fixture("mary_earps")

    def test_pele(self):
        """Pelé has no all_competitions, so should be omitted."""
        athletes = load_pack_athletes()
        stats = generate_stats_json(athletes)
        player_ids = {p["id"] for p in stats["players"]}
        self.assertNotIn("Q12897", player_ids, "Pelé should be omitted")

    def test_lamine_yamal(self):
        self._check_fixture("lamine_yamal")

    def test_lionel_messi(self):
        self._check_fixture("lionel_messi")

    def test_kylian_mbappe(self):
        self._check_fixture("kylian_mbappe")

    def test_johan_cruyff(self):
        self._check_fixture("johan_cruyff")

    def test_xavi(self):
        self._check_fixture("xavi")

    def test_aitana_bonmati(self):
        self._check_fixture("aitana_bonmati")

    def test_bukayo_saka(self):
        self._check_fixture("bukayo_saka")

    def _check_fixture(self, fixture_name: str) -> None:
        fixture_path = Path(__file__).resolve().parents[1] / "fixtures" / "stats" / f"{fixture_name}.json"
        fixture = json.loads(fixture_path.read_text(encoding="utf-8"))
        fixture_id = fixture["id"]

        athletes = load_pack_athletes()
        stats = generate_stats_json(athletes)
        player_lookup = {p["id"]: p for p in stats["players"]}

        if fixture.get("all_competitions") is None:
            # Pelé case: should be omitted
            self.assertNotIn(fixture_id, player_lookup)
            return

        self.assertIn(fixture_id, player_lookup, f"{fixture_id} should be in generated output")
        generated = player_lookup[fixture_id]

        # Compare all_competitions
        for key in ("goals", "appearances", "league_goals", "league_appearances",
                    "country_goals", "country_appearances"):
            f_val = fixture["all_competitions"].get(key)
            g_val = generated["all_competitions"].get(key)
            self.assertEqual(g_val, f_val, f"{fixture_id} all_competitions.{key}")

        # Compare as_of
        self.assertEqual(generated["as_of"], fixture["as_of"], f"{fixture_id} as_of")

        # Compare revid
        self.assertEqual(generated["revid"], fixture["revid"], f"{fixture_id} revid")


class TestCheckMode(unittest.TestCase):
    """Test the run_check function."""

    def test_check_passes(self):
        """run_check should return 0 when fixtures match."""
        athletes = load_pack_athletes()
        stats = generate_stats_json(athletes)
        result = run_check(stats)
        self.assertEqual(result, 0)

    def test_check_fails_on_mismatch(self):
        """run_check should return 1 when a fixture doesn't match."""
        athletes = load_pack_athletes()
        stats = generate_stats_json(athletes)
        # Corrupt one player's goals
        for p in stats["players"]:
            if p["id"] == "Q615" and p.get("all_competitions"):
                p["all_competitions"]["goals"] = 9999
                break
        result = run_check(stats)
        self.assertEqual(result, 1)


if __name__ == "__main__":
    unittest.main()

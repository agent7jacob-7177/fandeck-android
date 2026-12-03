package com.code7.fandeck.domain

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell
import com.code7.fandeck.data.user.Interest
import com.code7.fandeck.data.user.InterestKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InterestScoreTest {
    private fun athlete(
        id: String = "Q1",
        sport: String = "soccer",
        countries: List<String> = emptyList(),
        positions: List<String> = emptyList(),
        teams: List<TeamSpell> = emptyList(),
    ) = Athlete(
        id = id,
        name = "Athlete $id",
        sport = sport,
        reviewed = false,
        countries = countries,
        positions = positions,
        teams = teams,
    )

    @Test
    fun scoreMatchesSport() {
        val athlete = athlete(sport = "soccer")
        val weights = listOf(Interest("soccer", InterestKind.SPORT, 5.0, 100))

        val scores = score(athlete, weights)

        assertEquals(1, scores.size)
        assertEquals(InterestKind.SPORT, scores[0].kind)
        assertEquals("soccer", scores[0].key)
        assertEquals(5.0, scores[0].weight, 0.001)
    }

    @Test
    fun scoreMissesNonMatchingSport() {
        val athlete = athlete(sport = "cricket")
        val weights = listOf(Interest("soccer", InterestKind.SPORT, 5.0, 100))

        val scores = score(athlete, weights)

        assertTrue(scores.isEmpty())
    }

    @Test
    fun scoreMatchesSeniorTeam() {
        val athlete =
            athlete(
                teams =
                    listOf(
                        TeamSpell("Q10", "FC Barcelona", TeamKind.CLUB, start = null),
                    ),
            )
        val weights = listOf(Interest("FC Barcelona", InterestKind.TEAM, 3.0, 100))

        val scores = score(athlete, weights)

        assertEquals(1, scores.size)
        assertEquals("FC Barcelona", scores[0].key)
    }

    @Test
    fun scoreMissesYouthTeam() {
        val athlete =
            athlete(
                teams =
                    listOf(
                        TeamSpell("Q10", "U19 Team", TeamKind.YOUTH, start = null),
                    ),
            )
        val weights = listOf(Interest("U19 Team", InterestKind.TEAM, 3.0, 100))

        val scores = score(athlete, weights)

        assertTrue(scores.isEmpty())
    }

    @Test
    fun scoreMatchesNationalTeam() {
        val athlete =
            athlete(
                teams =
                    listOf(
                        TeamSpell("Q20", "Argentina", TeamKind.NATIONAL, start = null),
                    ),
            )
        val weights = listOf(Interest("Argentina", InterestKind.TEAM, 3.0, 100))

        val scores = score(athlete, weights)

        assertEquals(1, scores.size)
        assertEquals("Argentina", scores[0].key)
    }

    @Test
    fun scoreMatchesCountry() {
        val athlete = athlete(countries = listOf("England", "France"))
        val weights = listOf(Interest("England", InterestKind.COUNTRY, 4.0, 100))

        val scores = score(athlete, weights)

        assertEquals(1, scores.size)
        assertEquals("England", scores[0].key)
    }

    @Test
    fun scoreMissesNonMatchingCountry() {
        val athlete = athlete(countries = listOf("England"))
        val weights = listOf(Interest("France", InterestKind.COUNTRY, 4.0, 100))

        val scores = score(athlete, weights)

        assertTrue(scores.isEmpty())
    }

    @Test
    fun scoreMatchesPosition() {
        val athlete = athlete(positions = listOf("Forward", "Midfielder"))
        val weights = listOf(Interest("Forward", InterestKind.POSITION, 2.0, 100))

        val scores = score(athlete, weights)

        assertEquals(1, scores.size)
        assertEquals("Forward", scores[0].key)
    }

    @Test
    fun scoreMissesNonMatchingPosition() {
        val athlete = athlete(positions = listOf("Forward"))
        val weights = listOf(Interest("Goalkeeper", InterestKind.POSITION, 2.0, 100))

        val scores = score(athlete, weights)

        assertTrue(scores.isEmpty())
    }

    @Test
    fun scoreMultipleMatches() {
        val athlete =
            athlete(
                sport = "soccer",
                countries = listOf("England"),
                positions = listOf("Forward"),
                teams =
                    listOf(
                        TeamSpell("Q10", "TeamX", TeamKind.CLUB, start = null),
                    ),
            )
        val weights =
            listOf(
                Interest("soccer", InterestKind.SPORT, 1.0, 100),
                Interest("TeamX", InterestKind.TEAM, 2.0, 100),
                Interest("England", InterestKind.COUNTRY, 3.0, 100),
                Interest("Forward", InterestKind.POSITION, 4.0, 100),
                Interest("cricket", InterestKind.SPORT, 5.0, 100),
            )

        val scores = score(athlete, weights)

        assertEquals(4, scores.size)
    }

    @Test
    fun scoreEmptyWeightsReturnsEmpty() {
        val athlete = athlete()
        val scores = score(athlete, emptyList())

        assertTrue(scores.isEmpty())
    }

    @Test
    fun scoreEmptyAthleteWithMatchingWeightsStillScores() {
        val athlete = athlete(id = "Q1", sport = "other")
        val weights =
            listOf(
                Interest("soccer", InterestKind.SPORT, 1.0, 100),
            )

        val scores = score(athlete, weights)

        assertTrue(scores.isEmpty())
    }
}

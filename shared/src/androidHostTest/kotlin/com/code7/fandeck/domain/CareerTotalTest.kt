package com.code7.fandeck.domain

import com.code7.fandeck.data.model.AllCompetitions
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.model.StatKey
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell
import com.code7.fandeck.ui.card.Part
import com.code7.fandeck.ui.card.grouped
import com.code7.fandeck.ui.card.parts
import org.junit.Assert.assertEquals
import org.junit.Test

class CareerTotalTest {
    private val goals = StatKey("goals", "Goals")
    private val games = StatKey("appearances", "Appearances")
    private val soccer =
        SportConfig(
            id = "soccer",
            name = "Soccer",
            positionLabel = "Position",
            teamStatKeys = listOf(games, goals),
            cardStatKeys = listOf("appearances", "goals"),
        )
    private val block =
        AllCompetitions(
            goals = 991,
            appearances = 1351,
            leagueGoals = 613,
            leagueAppearances = 773,
            countryGoals = 146,
            countryAppearances = 234,
        )
    private val ronaldo =
        Athlete(
            id = "Q11571",
            name = "Cristiano Ronaldo",
            sport = "soccer",
            reviewed = true,
            teams =
                listOf(
                    TeamSpell("Q1", "Al-Nassr", TeamKind.CLUB, stats = mapOf("goals" to 115, "appearances" to 122)),
                    TeamSpell("Q2", "Portugal", TeamKind.NATIONAL, stats = mapOf("goals" to 146, "appearances" to 234)),
                ),
            allCompetitions = block,
        )
    private val leagueAndCountry =
        listOf(CareerTotal(goals, 261, 115, null, 146), CareerTotal(games, 356, 122, null, 234))

    @Test
    fun allCompetitionsWithTheirPartsGoalsFirst() {
        val expected = listOf(CareerTotal(goals, 991, 613, 232, 146), CareerTotal(games, 1351, 773, 344, 234))
        assertEquals(expected, careerTotals(ronaldo, soccer))
    }

    @Test
    fun withoutPartsOrWithOnesThatDoNotAddUpTheCardShowsLeagueAndCountry() {
        listOf(
            null,
            AllCompetitions(goals = 991, appearances = 1351),
            block.copy(appearances = null),
            block.copy(leagueGoals = 900),
        ).forEach {
            assertEquals(leagueAndCountry, careerTotals(ronaldo.copy(allCompetitions = it), soccer))
        }
    }

    @Test
    fun aSportWithoutCardStatsHasNoTotals() {
        assertEquals(emptyList<CareerTotal>(), careerTotals(ronaldo, soccer.copy(cardStatKeys = emptyList())))
        assertEquals(emptyList<CareerTotal>(), careerTotals(ronaldo, null))
    }

    @Test
    fun aPartOfZeroIsLeftOut() {
        assertEquals(listOf(Part.LEAGUE to 3), parts(CareerTotal(goals, 3, 3, 0, 0)))
        assertEquals(emptyList<Pair<Part, Int>>(), parts(CareerTotal(goals, 0, 0, null, null)))
    }

    @Test
    fun thousandsAreGrouped() {
        assertEquals(listOf("0", "991", "1,351", "12,345"), listOf(0, 991, 1351, 12345).map(::grouped))
    }
}

package com.code7.fandeck.domain

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.model.StatKey
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardStatsTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun readResource(path: String): String =
        javaClass.classLoader
            .getResource(path)!!
            .openStream()
            .bufferedReader()
            .use { it.readText() }

    @Test
    fun q615SoccerBothKeysPresentGoalsAbove500() =
        runTest {
            val raw = readResource("fixtures/expected/athlete_Q615.json")
            val athlete = json.decodeFromString(Athlete.serializer(), raw)

            val rawIndex = readResource("fixtures/index.json")
            val index =
                json.decodeFromString(
                    com.code7.fandeck.data.model.ContentIndex
                        .serializer(),
                    rawIndex,
                )
            val soccerConfig = index.sports.find { it.id == "soccer" }!!

            val byKey = cardStats(athlete, soccerConfig).associateBy { it.key.key }
            val apps = byKey.getValue("appearances")
            val goals = byKey.getValue("goals")

            // Messi: club 650 / 564, country 208 / 126; youth, Barcelona B and C are left out.
            assertEquals(CareerStat(StatKey("appearances", "Appearances"), 858, 650, 208), apps)
            assertEquals(CareerStat(StatKey("goals", "Goals"), 690, 564, 126), goals)
            assertTrue(goals.career > 500)
        }

    @Test
    fun q213854CricketEmpty() =
        runTest {
            val raw = readResource("fixtures/expected/athlete_Q213854.json")
            val athlete = json.decodeFromString(Athlete.serializer(), raw)

            val rawIndex = readResource("fixtures/index.json")
            val index =
                json.decodeFromString(
                    com.code7.fandeck.data.model.ContentIndex
                        .serializer(),
                    rawIndex,
                )
            val cricketConfig = index.sports.find { it.id == "cricket" }!!

            val stats = cardStats(athlete, cricketConfig)
            assertEquals(0, stats.size)
        }

    @Test
    fun nullSportGivesEmptyList() =
        runTest {
            val athlete =
                Athlete(
                    id = "Q1",
                    name = "A",
                    sport = "soccer",
                    reviewed = false,
                    teams =
                        listOf(
                            TeamSpell(
                                teamId = "Q10",
                                teamName = "TeamX",
                                kind = TeamKind.CLUB,
                                start = PartialDate.parseOrNull("2010"),
                                stats = mapOf("goals" to 100),
                            ),
                        ),
                )

            val stats = cardStats(athlete, null)
            assertEquals(0, stats.size)
        }

    @Test
    fun keyWithNoValuesLeftOut() =
        runTest {
            val athlete =
                Athlete(
                    id = "Q2",
                    name = "B",
                    sport = "soccer",
                    reviewed = false,
                    teams =
                        listOf(
                            TeamSpell(
                                teamId = "Q10",
                                teamName = "TeamX",
                                kind = TeamKind.CLUB,
                                start = PartialDate.parseOrNull("2010"),
                                stats = mapOf("goals" to 50),
                            ),
                        ),
                )

            val soccerConfig =
                SportConfig(
                    id = "soccer",
                    name = "Soccer",
                    positionLabel = "Position",
                    teamStatKeys =
                        listOf(
                            StatKey("goals", "Goals"),
                            StatKey("assists", "Assists"),
                        ),
                    cardStatKeys = listOf("goals", "assists"),
                )

            val stats = cardStats(athlete, soccerConfig)
            assertEquals(listOf(CareerStat(StatKey("goals", "Goals"), 50, 50, null)), stats)
        }

    private val config =
        SportConfig(
            id = "soccer",
            name = "Soccer",
            positionLabel = "Position",
            teamStatKeys = listOf(StatKey("goals", "Goals")),
            cardStatKeys = listOf("goals"),
        )

    private fun spell(
        kind: TeamKind,
        stats: Map<String, Int>,
    ) = TeamSpell(teamId = "Q10", teamName = "T", kind = kind, start = PartialDate.parseOrNull("2010"), stats = stats)

    private fun athlete(vararg spells: TeamSpell) =
        Athlete(id = "Q3", name = "C", sport = "soccer", reviewed = false, teams = spells.toList())

    @Test
    fun clubOnlyHasNoCountrySide() {
        val stat = cardStats(athlete(spell(TeamKind.CLUB, mapOf("goals" to 7))), config).single()
        assertEquals(CareerStat(StatKey("goals", "Goals"), 7, 7, null), stat)
    }

    @Test
    fun nationalOnlyHasNoClubSide() {
        val stat = cardStats(athlete(spell(TeamKind.NATIONAL, mapOf("goals" to 4))), config).single()
        assertEquals(CareerStat(StatKey("goals", "Goals"), 4, null, 4), stat)
    }

    @Test
    fun bothSumIntoCareer() {
        val a =
            athlete(
                spell(TeamKind.CLUB, mapOf("goals" to 7)),
                spell(TeamKind.CLUB, mapOf("goals" to 3)),
                spell(TeamKind.NATIONAL, mapOf("goals" to 4)),
            )
        assertEquals(CareerStat(StatKey("goals", "Goals"), 14, 10, 4), cardStats(a, config).single())
    }

    @Test
    fun youthIsIgnored() {
        val a = athlete(spell(TeamKind.YOUTH, mapOf("goals" to 9)))
        assertEquals(emptyList<CareerStat>(), cardStats(a, config))
        val b = athlete(spell(TeamKind.CLUB, mapOf("goals" to 1)), spell(TeamKind.YOUTH, mapOf("goals" to 9)))
        assertEquals(CareerStat(StatKey("goals", "Goals"), 1, 1, null), cardStats(b, config).single())
    }

    @Test
    fun reserveAndOlympicTeamsAreIgnored() {
        val senior = athlete(spell(TeamKind.CLUB, mapOf("goals" to 7)))
        val others =
            listOf(
                "FC Barcelona C",
                "FC Barcelona Atlètic",
                "AS Monaco FC II",
                "Atlanta United 2",
                "Jong Ajax",
                "Portugal Olympic football team",
            ).map { spell(TeamKind.CLUB, mapOf("goals" to 5)).copy(teamName = it) }
        val a = senior.copy(teams = senior.teams + others)
        assertEquals(CareerStat(StatKey("goals", "Goals"), 7, 7, null), cardStats(a, config).single())
    }

    @Test
    fun firstTeamsWithSimilarNamesCount() {
        listOf("Willem II", "1. FC Köln", "D.C. United", "R.C. Lens", "Athletic Bilbao", "Hannover 96").forEach {
            assertTrue(it, isSeniorTeam(it))
        }
    }
}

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

            val stats = cardStats(athlete, soccerConfig)
            val statsMap = stats.toMap()

            assertTrue(statsMap.containsKey(StatKey("appearances", "Apps")))
            assertTrue(statsMap.containsKey(StatKey("goals", "Goals")))

            val clubSpells = athlete.teams.filter { it.kind == TeamKind.CLUB }
            val expectedGoals = clubSpells.sumOf { it.stats["goals"] ?: 0 }
            val expectedApps = clubSpells.sumOf { it.stats["appearances"] ?: 0 }

            assertEquals(expectedGoals, statsMap[StatKey("goals", "Goals")])
            assertEquals(expectedApps, statsMap[StatKey("appearances", "Apps")])
            assertTrue(expectedGoals > 500)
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
            val statsMap = stats.toMap()

            assertTrue(statsMap.containsKey(StatKey("goals", "Goals")))
            assertTrue(!statsMap.containsKey(StatKey("assists", "Assists")))
        }
}

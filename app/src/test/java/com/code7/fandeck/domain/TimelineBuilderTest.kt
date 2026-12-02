package com.code7.fandeck.domain

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Award
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineBuilderTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun readResource(path: String): String =
        javaClass.classLoader
            .getResource(path)!!
            .openStream()
            .bufferedReader()
            .use { it.readText() }

    private fun pd(text: String) = PartialDate.parseOrNull(text)!!

    @Test
    fun birthTwoClubsAwardDeathOrder() =
        runTest {
            val athlete =
                Athlete(
                    id = "Q1",
                    name = "A",
                    sport = "soccer",
                    reviewed = false,
                    birthDate = pd("1990-01-01"),
                    birthPlace = "PlaceA",
                    teams =
                        listOf(
                            TeamSpell(
                                teamId = "Q10",
                                teamName = "TeamAlpha",
                                kind = TeamKind.CLUB,
                                start = pd("2010-06-01"),
                                end = pd("2015-06-01"),
                                stats = emptyMap(),
                            ),
                            TeamSpell(
                                teamId = "Q20",
                                teamName = "TeamBeta",
                                kind = TeamKind.CLUB,
                                start = pd("2015-07-01"),
                                end = pd("2020-06-01"),
                                stats = emptyMap(),
                            ),
                        ),
                    awards = listOf(Award(name = "Best Player", year = pd("2018"))),
                    deathDate = pd("2030-12-31"),
                )

            val entries = TimelineBuilder.build(athlete)

            assertEquals(7, entries.size)
            assertEquals(TimelineKind.BIRTH, entries[0].kind)
            assertEquals(pd("1990-01-01"), entries[0].date)
            assertEquals("PlaceA", entries[0].subject)

            assertEquals(TimelineKind.JOINED, entries[1].kind)
            assertEquals(pd("2010-06-01"), entries[1].date)
            assertEquals("TeamAlpha", entries[1].subject)

            assertEquals(TimelineKind.LEFT, entries[2].kind)
            assertEquals(pd("2015-06-01"), entries[2].date)
            assertEquals("TeamAlpha", entries[2].subject)

            assertEquals(TimelineKind.JOINED, entries[3].kind)
            assertEquals(pd("2015-07-01"), entries[3].date)
            assertEquals("TeamBeta", entries[3].subject)

            assertEquals(TimelineKind.AWARD, entries[4].kind)
            assertEquals(pd("2018"), entries[4].date)
            assertEquals("Best Player", entries[4].subject)

            assertEquals(TimelineKind.LEFT, entries[5].kind)
            assertEquals(pd("2020-06-01"), entries[5].date)
            assertEquals("TeamBeta", entries[5].subject)

            assertEquals(TimelineKind.DEATH, entries[6].kind)
            assertEquals(pd("2030-12-31"), entries[6].date)
        }

    @Test
    fun yearOnlySortsBeforeFullDate() =
        runTest {
            val athlete =
                Athlete(
                    id = "Q2",
                    name = "B",
                    sport = "soccer",
                    reviewed = false,
                    birthDate = pd("1990-01-01"),
                    teams =
                        listOf(
                            TeamSpell(
                                teamId = "Q10",
                                teamName = "TeamX",
                                kind = TeamKind.CLUB,
                                start = pd("2004-07-01"),
                                stats = emptyMap(),
                            ),
                        ),
                    awards = listOf(Award(name = "Rookie", year = pd("2004"))),
                )

            val entries = TimelineBuilder.build(athlete)

            val awardIdx = entries.indexOfFirst { it.kind == TimelineKind.AWARD }
            val joinedIdx = entries.indexOfFirst { it.kind == TimelineKind.JOINED }
            assertTrue(awardIdx < joinedIdx)
        }

    @Test
    fun sameDateKeepsBuildOrder() =
        runTest {
            val athlete =
                Athlete(
                    id = "Q3",
                    name = "C",
                    sport = "soccer",
                    reviewed = false,
                    birthDate = pd("1990-01-01"),
                    teams =
                        listOf(
                            TeamSpell(
                                teamId = "Q10",
                                teamName = "TeamY",
                                kind = TeamKind.CLUB,
                                start = pd("2010"),
                                stats = emptyMap(),
                            ),
                        ),
                    awards = listOf(Award(name = "MVP", year = pd("2010"))),
                )

            val entries = TimelineBuilder.build(athlete)

            val joinedIdx = entries.indexOfFirst { it.kind == TimelineKind.JOINED }
            val awardIdx = entries.indexOfFirst { it.kind == TimelineKind.AWARD }
            assertTrue(joinedIdx < awardIdx)
        }

    @Test
    fun leftSkippedWhenSameTeamStartsInEndYear() =
        runTest {
            val athlete =
                Athlete(
                    id = "Q4",
                    name = "D",
                    sport = "soccer",
                    reviewed = false,
                    teams =
                        listOf(
                            TeamSpell(
                                teamId = "Q10",
                                teamName = "TeamZ",
                                kind = TeamKind.CLUB,
                                start = pd("2010"),
                                end = pd("2015"),
                                stats = emptyMap(),
                            ),
                            TeamSpell(
                                teamId = "Q10",
                                teamName = "TeamZ",
                                kind = TeamKind.CLUB,
                                start = pd("2015"),
                                stats = emptyMap(),
                            ),
                        ),
                )

            val entries = TimelineBuilder.build(athlete)

            val leftEntries = entries.filter { it.kind == TimelineKind.LEFT }
            assertEquals(0, leftEntries.size)
        }

    @Test
    fun leftKeptWhenDifferentTeamStartsInEndYear() =
        runTest {
            val athlete =
                Athlete(
                    id = "Q5",
                    name = "E",
                    sport = "soccer",
                    reviewed = false,
                    teams =
                        listOf(
                            TeamSpell(
                                teamId = "Q10",
                                teamName = "TeamA",
                                kind = TeamKind.CLUB,
                                start = pd("2010"),
                                end = pd("2015"),
                                stats = emptyMap(),
                            ),
                            TeamSpell(
                                teamId = "Q20",
                                teamName = "TeamB",
                                kind = TeamKind.CLUB,
                                start = pd("2015"),
                                stats = emptyMap(),
                            ),
                        ),
                )

            val entries = TimelineBuilder.build(athlete)

            val leftEntries = entries.filter { it.kind == TimelineKind.LEFT }
            assertEquals(1, leftEntries.size)
            assertEquals("TeamA", leftEntries[0].subject)
        }

    @Test
    fun noStartNoEndProducesNoEntries() =
        runTest {
            val athlete =
                Athlete(
                    id = "Q6",
                    name = "F",
                    sport = "soccer",
                    reviewed = false,
                    teams =
                        listOf(
                            TeamSpell(
                                teamId = "Q10",
                                teamName = "TeamNoStart",
                                kind = TeamKind.CLUB,
                                stats = emptyMap(),
                            ),
                        ),
                )

            val entries = TimelineBuilder.build(athlete)
            assertEquals(0, entries.size)
        }

    @Test
    fun awardWithoutYearProducesNone() =
        runTest {
            val athlete =
                Athlete(
                    id = "Q7",
                    name = "G",
                    sport = "soccer",
                    reviewed = false,
                    birthDate = pd("1990-01-01"),
                    awards = listOf(Award(name = "No Year Award")),
                )

            val entries = TimelineBuilder.build(athlete)
            assertEquals(1, entries.size)
        }

    @Test
    fun loanSpellSetsLoanTrue() =
        runTest {
            val athlete =
                Athlete(
                    id = "Q8",
                    name = "H",
                    sport = "soccer",
                    reviewed = false,
                    birthDate = pd("1990-01-01"),
                    teams =
                        listOf(
                            TeamSpell(
                                teamId = "Q10",
                                teamName = "LoanTeam",
                                kind = TeamKind.CLUB,
                                start = pd("2010"),
                                loan = true,
                                stats = emptyMap(),
                            ),
                        ),
                )

            val entries = TimelineBuilder.build(athlete)
            val joined = entries.find { it.kind == TimelineKind.JOINED }!!
            assertTrue(joined != null)
            assertTrue(joined.loan)
        }

    @Test
    fun q615FixtureSorted() =
        runTest {
            val raw = readResource("fixtures/expected/athlete_Q615.json")
            val athlete = json.decodeFromString(Athlete.serializer(), raw)

            val entries = TimelineBuilder.build(athlete)

            assertEquals(TimelineKind.BIRTH, entries[0].kind)
            assertEquals(pd("1987-06-24"), entries[0].date)

            val barcaJoined =
                entries.find {
                    it.kind == TimelineKind.JOINED && it.subject == "FC Barcelona" && it.date.value == "2004"
                }
            assertTrue(barcaJoined != null)

            val dates = entries.map { it.date }
            assertEquals(dates.sorted(), dates)
        }

    @Test
    fun spellThatStartsAndEndsInTheSameYearStillHasItsLeftEntry() {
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
                            teamName = "Olympic team",
                            kind = TeamKind.YOUTH,
                            start = pd("2008"),
                            end = pd("2008"),
                        ),
                    ),
            )

        val kinds = TimelineBuilder.build(athlete).map { it.kind }

        assertEquals(listOf(TimelineKind.JOINED, TimelineKind.LEFT), kinds)
    }
}

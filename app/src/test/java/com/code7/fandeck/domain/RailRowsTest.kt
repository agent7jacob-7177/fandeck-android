package com.code7.fandeck.domain

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Award
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.model.StatKey
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RailRowsTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun readResource(path: String): String =
        javaClass.classLoader
            .getResource(path)!!
            .openStream()
            .bufferedReader()
            .use { it.readText() }

    private fun pd(text: String) = PartialDate.parseOrNull(text)!!

    @Test
    fun messi2009RailRows() =
        runTest {
            val raw = readResource("fixtures/expected/athlete_Q615.json")
            val athlete = json.decodeFromString(Athlete.serializer(), raw)

            val entries = TimelineBuilder.build(athlete)
            val rows = railRows(entries)

            val row2009 = rows.find { it.year == 2009 }
            // 2009: no senior team joined, 10 awards
            assertEquals(10, row2009!!.awardCount)
            assertEquals("10 awards", row2009.label)
        }

    @Test
    fun messi2003RailRowsBirthAndYouth() =
        runTest {
            val raw = readResource("fixtures/expected/athlete_Q615.json")
            val athlete = json.decodeFromString(Athlete.serializer(), raw)

            val entries = TimelineBuilder.build(athlete)
            val rows = railRows(entries)

            val row1987 = rows.find { it.year == 1987 }
            assertEquals(0, row1987!!.awardCount)
            assertEquals("Born · Rosario", row1987.label)

            val row2003 = rows.find { it.year == 2003 }
            assertEquals(0, row2003!!.awardCount)
            assertEquals("FC Barcelona C", row2003.label)
            assertEquals(TeamKind.CLUB, row2003.teamKind)
        }

    @Test
    fun messi2004RailRowsMultipleYouthJoins() =
        runTest {
            val raw = readResource("fixtures/expected/athlete_Q615.json")
            val athlete = json.decodeFromString(Athlete.serializer(), raw)

            val entries = TimelineBuilder.build(athlete)
            val rows = railRows(entries)

            val row2004 = rows.find { it.year == 2004 }
            // FC Barcelona Atlètic joined, FC Barcelona joined
            assertEquals(0, row2004!!.awardCount)
            // First senior team joined in 2004 is FC Barcelona Atlètic
            assertEquals("FC Barcelona Atlètic", row2004.label)
        }

    @Test
    fun messi2005NationalTeamAndAwards() =
        runTest {
            val raw = readResource("fixtures/expected/athlete_Q615.json")
            val athlete = json.decodeFromString(Athlete.serializer(), raw)

            val entries = TimelineBuilder.build(athlete)
            val rows = railRows(entries)

            val row2005 = rows.find { it.year == 2005 }
            assertEquals(3, row2005!!.awardCount)
            // Footballer of Year Argentina + Golden Boy + FIFA U-20 World Cup awards
            assertEquals("Argentina national football team", row2005.label)
            assertEquals(TeamKind.NATIONAL, row2005.teamKind)
        }

    @Test
    fun messiLeftLabel() =
        runTest {
            val raw = readResource("fixtures/expected/athlete_Q615.json")
            val athlete = json.decodeFromString(Athlete.serializer(), raw)

            val entries = TimelineBuilder.build(athlete)
            val rows = railRows(entries)

            val row2021 = rows.find { it.year == 2021 }
            // JOINED has priority over LEFT per spec; PSG joined in 2021
            assertEquals("Paris Saint-Germain FC", row2021!!.label)
        }

    @Test
    fun seniorTeamJoinWithCountAndLoan() =
        runTest {
            val athlete =
                Athlete(
                    id = "Q1",
                    name = "Test",
                    sport = "soccer",
                    reviewed = false,
                    birthDate = pd("1990"),
                    birthPlace = "Place",
                    teams =
                        listOf(
                            TeamSpell(
                                teamId = "Q10",
                                teamName = "TeamA",
                                kind = TeamKind.CLUB,
                                start = pd("2010"),
                                end = pd("2015"),
                            ),
                            TeamSpell(
                                teamId = "Q10",
                                teamName = "TeamA",
                                kind = TeamKind.CLUB,
                                start = pd("2018"),
                                loan = true,
                            ),
                        ),
                )

            val entries = TimelineBuilder.build(athlete)
            val rows = railRows(entries)

            val row2010 = rows.find { it.year == 2010 }
            assertEquals("TeamA +1 (loan)", row2010!!.label)
            assertEquals(TeamKind.CLUB, row2010.teamKind)
            assertEquals(true, row2010.loan)
        }

    @Test
    fun leftLabelWhenNoPrioritiesMatch() =
        runTest {
            val athlete =
                Athlete(
                    id = "Q1",
                    name = "Test",
                    sport = "soccer",
                    reviewed = false,
                    teams =
                        listOf(
                            TeamSpell(
                                teamId = "Q10",
                                teamName = "TeamX",
                                kind = TeamKind.CLUB,
                                start = pd("2010"),
                                end = pd("2015"),
                            ),
                        ),
                )

            val entries = TimelineBuilder.build(athlete)
            val rows = railRows(entries)

            val row2015 = rows.find { it.year == 2015 }
            assertEquals("Left TeamX", row2015!!.label)
        }

    @Test
    fun emptyEntriesReturnsEmpty() =
        runTest {
            val rows = railRows(emptyList())
            assertEquals(0, rows.size)
        }

    @Test
    fun noBirthNoTeamNoAwardsNoLeft() =
        runTest {
            val athlete =
                Athlete(
                    id = "Q1",
                    name = "Test",
                    sport = "soccer",
                    reviewed = false,
                    teams =
                        listOf(
                            TeamSpell(
                                teamId = "Q10",
                                teamName = "TeamNoDates",
                                kind = TeamKind.CLUB,
                            ),
                        ),
                )

            val entries = TimelineBuilder.build(athlete)
            val rows = railRows(entries)
            assertEquals(0, rows.size)
        }
}

class YearFaceTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun readResource(path: String): String =
        javaClass.classLoader
            .getResource(path)!!
            .openStream()
            .bufferedReader()
            .use { it.readText() }

    private fun pd(text: String) = PartialDate.parseOrNull(text)!!

    @Test
    fun messi2009ClubSpell() =
        runTest {
            val raw = readResource("fixtures/expected/athlete_Q615.json")
            val athlete = json.decodeFromString(Athlete.serializer(), raw)

            val soccerConfig =
                SportConfig(
                    id = "soccer",
                    name = "Soccer",
                    positionLabel = "Position",
                    teamStatKeys =
                        listOf(
                            StatKey("appearances", "Apps"),
                            StatKey("goals", "Goals"),
                        ),
                )

            val face = yearFace(athlete, soccerConfig, 2009)

            assertEquals("FC Barcelona", face.clubSpell?.teamName)
            assertEquals(2004, face.clubSpell?.startYear)
            assertEquals(2021, face.clubSpell?.endYear)
            assertEquals(520, face.clubSpell?.stats["appearances"])
            assertEquals(474, face.clubSpell?.stats["goals"])
        }

    @Test
    fun messi2009NationalSpell() =
        runTest {
            val raw = readResource("fixtures/expected/athlete_Q615.json")
            val athlete = json.decodeFromString(Athlete.serializer(), raw)

            val soccerConfig =
                SportConfig(
                    id = "soccer",
                    name = "Soccer",
                    positionLabel = "Position",
                    teamStatKeys =
                        listOf(
                            StatKey("appearances", "Apps"),
                            StatKey("goals", "Goals"),
                        ),
                )

            val face = yearFace(athlete, soccerConfig, 2009)

            assertEquals("Argentina national football team", face.nationalSpell?.teamName)
            assertEquals(2005, face.nationalSpell?.startYear)
            assertEquals(2026, face.nationalSpell?.endYear)
            assertEquals(208, face.nationalSpell?.stats["appearances"])
            assertEquals(126, face.nationalSpell?.stats["goals"])
        }

    @Test
    fun messi2009Awards() =
        runTest {
            val raw = readResource("fixtures/expected/athlete_Q615.json")
            val athlete = json.decodeFromString(Athlete.serializer(), raw)

            val soccerConfig =
                SportConfig(
                    id = "soccer",
                    name = "Soccer",
                    positionLabel = "Position",
                    teamStatKeys = emptyList(),
                )

            val face = yearFace(athlete, soccerConfig, 2009)

            assertEquals(10, face.awards.size)
        }

    @Test
    fun messi2009AgeTurned() =
        runTest {
            val raw = readResource("fixtures/expected/athlete_Q615.json")
            val athlete = json.decodeFromString(Athlete.serializer(), raw)

            val soccerConfig =
                SportConfig(
                    id = "soccer",
                    name = "Soccer",
                    positionLabel = "Position",
                    teamStatKeys = emptyList(),
                )

            val face = yearFace(athlete, soccerConfig, 2009)

            assertEquals(22, face.ageTurned)
        }

    @Test
    fun messi2009FullYearFace() =
        runTest {
            val raw = readResource("fixtures/expected/athlete_Q615.json")
            val athlete = json.decodeFromString(Athlete.serializer(), raw)

            val soccerConfig =
                SportConfig(
                    id = "soccer",
                    name = "Soccer",
                    positionLabel = "Position",
                    teamStatKeys =
                        listOf(
                            StatKey("appearances", "Apps"),
                            StatKey("goals", "Goals"),
                        ),
                )

            val face = yearFace(athlete, soccerConfig, 2009)

            assertEquals("FC Barcelona", face.clubSpell?.teamName)
            assertEquals(520, face.clubSpell?.stats["appearances"])
            assertEquals(474, face.clubSpell?.stats["goals"])
            assertEquals("Argentina national football team", face.nationalSpell?.teamName)
            assertEquals(208, face.nationalSpell?.stats["appearances"])
            assertEquals(126, face.nationalSpell?.stats["goals"])
            assertEquals(10, face.awards.size)
            assertEquals(22, face.ageTurned)
        }

    @Test
    fun messiNoClubSpellInYearWithoutSpell() =
        runTest {
            val raw = readResource("fixtures/expected/athlete_Q615.json")
            val athlete = json.decodeFromString(Athlete.serializer(), raw)

            val soccerConfig =
                SportConfig(
                    id = "soccer",
                    name = "Soccer",
                    positionLabel = "Position",
                    teamStatKeys = emptyList(),
                )

            val face = yearFace(athlete, soccerConfig, 1995)

            assertNull(face.clubSpell)
            assertNull(face.nationalSpell)
            assertEquals(0, face.awards.size)
            assertEquals(8, face.ageTurned)
        }

    @Test
    fun basketballNoStatKeys() =
        runTest {
            val athlete =
                Athlete(
                    id = "Q277209",
                    name = "LeBron James",
                    sport = "basketball",
                    reviewed = false,
                    birthDate = pd("1984-12-30"),
                    birthPlace = "Akron",
                    teams =
                        listOf(
                            TeamSpell(
                                teamId = "Q23753",
                                teamName = "Cleveland Cavaliers",
                                kind = TeamKind.CLUB,
                                start = pd("2003"),
                                end = pd("2010"),
                            ),
                            TeamSpell(
                                teamId = "Q23753",
                                teamName = "Cleveland Cavaliers",
                                kind = TeamKind.CLUB,
                                start = pd("2014"),
                            ),
                        ),
                    awards = emptyList(),
                )

            val basketballConfig =
                SportConfig(
                    id = "basketball",
                    name = "Basketball",
                    positionLabel = "Position",
                    teamStatKeys = emptyList(),
                )

            val face = yearFace(athlete, basketballConfig, 2007)

            assertEquals("Cleveland Cavaliers", face.clubSpell?.teamName)
            assertEquals(2003, face.clubSpell?.startYear)
            assertEquals(2010, face.clubSpell?.endYear)
            // No stat keys means empty stats
            assertEquals(0, face.clubSpell?.stats?.size)
            assertNull(face.nationalSpell)
            assertEquals(0, face.awards.size)
            assertEquals(23, face.ageTurned)
        }

    @Test
    fun chhetriNoPhoto() =
        runTest {
            val raw = readResource("fixtures/expected/athlete_Q561004.json")
            val athlete = json.decodeFromString(Athlete.serializer(), raw)

            val soccerConfig =
                SportConfig(
                    id = "soccer",
                    name = "Soccer",
                    positionLabel = "Position",
                    teamStatKeys =
                        listOf(
                            StatKey("appearances", "Apps"),
                            StatKey("goals", "Goals"),
                        ),
                )

            val face = yearFace(athlete, soccerConfig, 2015)

            // In 2015, Chhetri was at Bengaluru FC (joined 2013, ended 2015) and Mumbai City FC (joined 2015)
            // Bengaluru has more appearances (140 vs 11)
            assertEquals("Bengaluru FC", face.clubSpell?.teamName)
            assertEquals(140, face.clubSpell?.stats["appearances"])
            assertEquals(58, face.clubSpell?.stats["goals"])
            // National team started 2005, no end
            assertEquals("India men's national football team", face.nationalSpell?.teamName)
            // 2015: 0 awards that year
            assertEquals(0, face.awards.size)
            assertEquals(31, face.ageTurned)
        }

    @Test
    fun yearFaceMultipleClubSpellsMostAppearances() =
        runTest {
            val athlete =
                Athlete(
                    id = "Q1",
                    name = "Test",
                    sport = "soccer",
                    reviewed = false,
                    birthDate = pd("1990"),
                    birthPlace = "Place",
                    teams =
                        listOf(
                            TeamSpell(
                                teamId = "Q10",
                                teamName = "Small Club",
                                kind = TeamKind.CLUB,
                                start = pd("2010"),
                                end = pd("2015"),
                                stats = mapOf("appearances" to 50, "goals" to 10),
                            ),
                            TeamSpell(
                                teamId = "Q20",
                                teamName = "Big Club",
                                kind = TeamKind.CLUB,
                                start = pd("2010"),
                                end = pd("2015"),
                                stats = mapOf("appearances" to 200, "goals" to 80),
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
                            StatKey("appearances", "Apps"),
                            StatKey("goals", "Goals"),
                        ),
                )

            val face = yearFace(athlete, soccerConfig, 2012)

            assertEquals("Big Club", face.clubSpell?.teamName)
            assertEquals(200, face.clubSpell?.stats["appearances"])
        }

    @Test
    fun yearFaceNoBirthDate() =
        runTest {
            val athlete =
                Athlete(
                    id = "Q1",
                    name = "Test",
                    sport = "soccer",
                    reviewed = false,
                    teams =
                        listOf(
                            TeamSpell(
                                teamId = "Q10",
                                teamName = "TeamX",
                                kind = TeamKind.CLUB,
                                start = pd("2010"),
                            ),
                        ),
                )

            val soccerConfig =
                SportConfig(
                    id = "soccer",
                    name = "Soccer",
                    positionLabel = "Position",
                    teamStatKeys = emptyList(),
                )

            val face = yearFace(athlete, soccerConfig, 2012)

            assertEquals(0, face.ageTurned)
        }

    @Test
    fun yearFaceNullSportReturnsNullSpells() =
        runTest {
            val athlete =
                Athlete(
                    id = "Q1",
                    name = "Test",
                    sport = "soccer",
                    reviewed = false,
                    birthDate = pd("1990"),
                    teams =
                        listOf(
                            TeamSpell(
                                teamId = "Q10",
                                teamName = "TeamX",
                                kind = TeamKind.CLUB,
                                start = pd("2010"),
                                end = pd("2015"),
                                stats = mapOf("appearances" to 100),
                            ),
                        ),
                )

            val face = yearFace(athlete, null, 2012)

            assertNull(face.clubSpell)
            assertNull(face.nationalSpell)
            assertEquals(22, face.ageTurned)
        }
}

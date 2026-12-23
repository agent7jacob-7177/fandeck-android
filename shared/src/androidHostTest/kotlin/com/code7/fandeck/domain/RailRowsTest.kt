package com.code7.fandeck.domain

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Award
import com.code7.fandeck.data.model.EventKind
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

    /** Task 417: the rail runs from the most recent year back to the start of the career. */
    @Test
    fun rowsRunFromTheMostRecentYearBack() {
        val raw = readResource("fixtures/expected/athlete_Q615.json")
        val athlete = json.decodeFromString(Athlete.serializer(), raw)

        val years = railRows(TimelineBuilder.build(athlete)).map { it.year }

        assertEquals(years.sortedDescending(), years)
        assertEquals(years.distinct(), years)
        // Task 427: the birth (1987, Rosario) is on the card face, not in the CAREER rail.
        assertEquals(2003, years.last())
    }

    @Test
    fun messi2009RailRows() =
        runTest {
            val raw = readResource("fixtures/expected/athlete_Q615.json")
            val athlete = json.decodeFromString(Athlete.serializer(), raw)

            val entries = TimelineBuilder.build(athlete)
            val rows = railRows(entries)

            val row2009 = rows.find { it.year == 2009 }
            // 2009: no senior team joined, 15 awards
            assertEquals(15, row2009!!.awardCount)
            assertEquals("", row2009.label) // the UI formats "15 awards"
            assertEquals(RailRowType.AWARD, row2009.type)
        }

    @Test
    fun messi2003RailRowsYouthAndNoBirthRow() =
        runTest {
            val raw = readResource("fixtures/expected/athlete_Q615.json")
            val athlete = json.decodeFromString(Athlete.serializer(), raw)

            val entries = TimelineBuilder.build(athlete)
            val rows = railRows(entries)

            assertNull(rows.find { it.year == 1987 })

            val row2003 = rows.find { it.year == 2003 }
            assertEquals(0, row2003!!.awardCount)
            assertEquals("FC Barcelona C", row2003.label)
            assertEquals(RailRowType.CLUB, row2003.type)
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
            // First senior team joined in 2004 is FC Barcelona Atlètic, +2 extra teams
            assertEquals("FC Barcelona Atlètic", row2004.label)
            assertEquals(2, row2004.extraTeams)
            assertEquals(RailRowType.CLUB, row2004.type)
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
            assertEquals(RailRowType.NATIONAL, row2005.type)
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
            assertEquals("TeamA", row2010!!.label)
            assertEquals(RailRowType.CLUB, row2010.type)
            assertEquals(false, row2010.loan)
        }

    @Test
    fun multipleTeamsSameYearDistinctCount() =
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
                                end = pd("2012"),
                            ),
                            TeamSpell(
                                teamId = "Q11",
                                teamName = "TeamB",
                                kind = TeamKind.CLUB,
                                start = pd("2010"),
                                end = pd("2012"),
                            ),
                            TeamSpell(
                                teamId = "Q12",
                                teamName = "TeamC",
                                kind = TeamKind.CLUB,
                                start = pd("2010"),
                            ),
                        ),
                )

            val entries = TimelineBuilder.build(athlete)
            val rows = railRows(entries)

            val row2010 = rows.find { it.year == 2010 }
            // 3 distinct teams joined in 2010; first shown, +2 extra
            assertEquals("TeamA", row2010!!.label)
            assertEquals(2, row2010.extraTeams)
            assertEquals(RailRowType.CLUB, row2010.type)
        }

    @Test
    fun youthOnlyYearShowsYouthTeam() =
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
                                teamName = "Argentina U23",
                                kind = TeamKind.YOUTH,
                                start = pd("2008"),
                            ),
                        ),
                )

            val entries = TimelineBuilder.build(athlete)
            val rows = railRows(entries)

            val row2008 = rows.find { it.year == 2008 }
            // Youth-only year: show youth team name, not blank
            assertEquals("Argentina U23", row2008!!.label)
            assertEquals(RailRowType.YOUTH, row2008.type)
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
            assertEquals("TeamX", row2015!!.label)
            assertEquals(RailRowType.LEFT, row2015.type)
            assertEquals(RailRowType.LEFT, row2015.type)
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

    @Test
    fun birthIsNotARailRow() =
        runTest {
            val athlete =
                Athlete(
                    id = "Q1",
                    name = "Test",
                    sport = "soccer",
                    reviewed = false,
                    birthDate = pd("1990-01-15"),
                    birthPlace = "Rosario",
                    teams = emptyList(),
                    awards = emptyList(),
                )

            val entries = TimelineBuilder.build(athlete)
            val rows = railRows(entries)

            assertEquals(emptyList<RailRow>(), rows)
        }

    /**
     * Task 427: Ada Hegerberg's 2021 comeback for Lyon (event kind `other`, from the bundled pack)
     * is the only entry that year and was drawn with no text.
     */
    @Test
    fun everyEventKeepsItsTextWhateverItsKind() {
        val raw = readResource("fixtures/pack/athlete_Q129118.json")
        val athlete = json.decodeFromString(Athlete.serializer(), raw)
        val rows = railRows(TimelineBuilder.build(athlete))

        val comeback = athlete.events.single { it.kind == EventKind.OTHER }
        val row2021 = rows.single { it.year == 2021 }
        assertEquals(RailRowType.EVENT, row2021.type)
        assertEquals(listOf(comeback.text), row2021.events)

        // Events in a year with a team change are kept beside the team, not dropped.
        assertEquals(athlete.events.map { it.text }, rows.flatMap { it.events }.reversed())
        assertEquals(RailRowType.CLUB, rows.single { it.year == 2010 }.type)
        assertEquals(1, rows.single { it.year == 2010 }.events.size)
        assertNull(rows.find { it.year == 1995 })
    }

    @Test
    fun aYearOfDeathAloneIsADeathRow() {
        val athlete =
            Athlete(
                id = "Q1",
                name = "Test",
                sport = "soccer",
                reviewed = false,
                birthDate = pd("1940-10-23"),
                deathDate = pd("2022-12-29"),
            )

        val rows = railRows(TimelineBuilder.build(athlete))

        assertEquals(listOf(RailRow(year = 2022, label = "", type = RailRowType.DEATH)), rows)
    }

    @Test
    fun singleAwardShowsName() =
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
                                teamName = "TeamA",
                                kind = TeamKind.CLUB,
                                start = pd("2010"),
                            ),
                        ),
                    awards =
                        listOf(
                            Award(name = "Player of the Year", year = pd("2015")),
                        ),
                )

            val entries = TimelineBuilder.build(athlete)
            val rows = railRows(entries)

            val row2015 = rows.find { it.year == 2015 }
            assertEquals("Player of the Year", row2015!!.label)
            assertEquals(RailRowType.AWARD, row2015.type)
            assertEquals(1, row2015.awardCount)
        }

    @Test
    fun loanFlagOnLoanTeam() =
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
                                teamName = "LoanTeam",
                                kind = TeamKind.CLUB,
                                start = pd("2015"),
                                loan = true,
                            ),
                        ),
                )

            val entries = TimelineBuilder.build(athlete)
            val rows = railRows(entries)

            val row2015 = rows.find { it.year == 2015 }
            assertEquals("LoanTeam", row2015!!.label)
            assertEquals(RailRowType.CLUB, row2015.type)
            assertEquals(true, row2015.loan)
        }

    @Test
    fun mixedYouthAndSeniorShowsSenior() =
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
                                teamName = "SeniorClub",
                                kind = TeamKind.CLUB,
                                start = pd("2010"),
                            ),
                            TeamSpell(
                                teamId = "Q11",
                                teamName = "YouthTeam",
                                kind = TeamKind.YOUTH,
                                start = pd("2010"),
                            ),
                        ),
                )

            val entries = TimelineBuilder.build(athlete)
            val rows = railRows(entries)

            val row2010 = rows.find { it.year == 2010 }
            // Senior takes priority over youth
            assertEquals("SeniorClub", row2010!!.label)
            assertEquals(1, row2010.extraTeams)
            assertEquals(RailRowType.CLUB, row2010.type)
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
                            StatKey("appearances", "Appearances"),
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
                            StatKey("appearances", "Appearances"),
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

            assertEquals(15, face.awards.size)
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
                            StatKey("appearances", "Appearances"),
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
            assertEquals(15, face.awards.size)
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
                            StatKey("appearances", "Appearances"),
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
                            StatKey("appearances", "Appearances"),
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
    fun yearFaceNullSportStillShowsTheTeamWithNoStats() =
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

            // A sport missing from the config still shows the year's team (agent07, T9 review), without numbers.
            assertEquals("TeamX", face.clubSpell?.teamName)
            assertEquals(emptyMap<String, Int>(), face.clubSpell?.stats)
            assertNull(face.nationalSpell)
            assertEquals(22, face.ageTurned)
        }

    /** Task 2041: a sport without per-team numbers names its awards; soccer's rows stay as they were. */
    @Test
    fun listAwardsKeepsTheNamesOfTheYear() {
        val entries =
            TimelineBuilder.build(
                json.decodeFromString(Athlete.serializer(), readResource("fixtures/multi_sport/tennis.json")).copy(
                    awards = listOf(Award("French Open", pd("2024")), Award("Wimbledon", pd("2024"))),
                ),
            )
        assertEquals(emptyList<String>(), railRows(entries).first { it.year == 2024 }.awards)
        assertEquals(
            listOf("French Open", "Wimbledon"),
            railRows(entries, listAwards = true).first { it.year == 2024 }.awards,
        )
    }
}

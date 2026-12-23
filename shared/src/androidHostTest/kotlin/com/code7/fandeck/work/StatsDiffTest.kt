package com.code7.fandeck.work

import com.code7.fandeck.data.model.Award
import com.code7.fandeck.data.model.CareerStats
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell
import com.code7.fandeck.data.user.PinSnapshot
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class StatsDiffTest {
    private fun spell(
        id: String,
        start: String? = "2020",
        apps: Int? = 10,
        goals: Int? = 5,
    ) = TeamSpell(
        teamId = id,
        teamName = "Team $id",
        kind = TeamKind.CLUB,
        start = start?.let(::PartialDate),
        stats = listOfNotNull(apps?.let { "appearances" to it }, goals?.let { "goals" to it }).toMap(),
    )

    private fun award(year: String?) = Award("Cup", year?.let(::PartialDate))

    private val base = PinSnapshot(listOf(spell("Q1")), listOf(award("2020")))

    @Test
    fun noChange() {
        assertEquals(emptyList<StatsChange>(), StatsDiff.diff(base, base.copy()))
    }

    @Test
    fun teamAdded() {
        val new = base.copy(teams = base.teams + spell("Q2"))
        assertEquals(listOf(StatsChange.TeamAdded("Team Q2")), StatsDiff.diff(base, new))
    }

    @Test
    fun secondSpellAtAKnownTeamIsATeamAdded() {
        val new = base.copy(teams = base.teams + spell("Q1", start = "2025", apps = 1, goals = 0))
        assertEquals(listOf(StatsChange.TeamAdded("Team Q1")), StatsDiff.diff(base, new))
    }

    @Test
    fun appsAndGoalsChanged() {
        val new = base.copy(teams = listOf(spell("Q1", apps = 11, goals = 7)))
        val stats = listOf(StatValue("appearances", 11, 1), StatValue("goals", 7, 2))
        assertEquals(listOf(StatsChange.StatsChanged("Team Q1", stats)), StatsDiff.diff(base, new))
    }

    @Test
    fun aStatSeenForTheFirstTimeHasNoDelta() {
        val old = base.copy(teams = listOf(spell("Q1", goals = null)))
        val stats = listOf(StatValue("appearances", 10, 0), StatValue("goals", 5, null))
        assertEquals(listOf(StatsChange.StatsChanged("Team Q1", stats)), StatsDiff.diff(old, base))
    }

    @Test
    fun awardAdded() {
        val new = base.copy(awards = listOf(award("2020"), award("2026")))
        assertEquals(listOf(StatsChange.AwardAdded(award("2026"))), StatsDiff.diff(base, new))
    }

    @Test
    fun removalsAndCorrectedDatesAreNotReported() {
        val corrected = PinSnapshot(listOf(spell("Q1", start = "2020-07")), listOf(award(null)))
        assertEquals(emptyList<StatsChange>(), StatsDiff.diff(base, corrected))
        assertEquals(emptyList<StatsChange>(), StatsDiff.diff(base, PinSnapshot()))
    }

    @Test
    fun awardYearsFromNewerRulesAreNotNews() {
        val fuller = base.copy(awards = base.awards + award("2019"), awardsVersion = PinSnapshot.AWARDS_VERSION)
        assertEquals(emptyList<StatsChange>(), StatsDiff.diff(base, fuller))
        assertEquals(1, StatsDiff.diff(fuller, fuller.copy(awards = fuller.awards + award("2021"))).size)
    }

    @Test
    fun oldSnapshotJsonWithoutCareerStatsParses() {
        val json = Json { ignoreUnknownKeys = true }
        val raw =
            """
            {
              "teams": [
                {
                  "team_id": "Q1",
                  "team_name": "Team Q1",
                  "kind": "club",
                  "start": "2020",
                  "stats": {"appearances": 10, "goals": 5}
                }
              ],
              "awards": [{"name": "Cup", "year": "2020"}],
              "awards_version": 2
            }
            """.trimIndent()
        val parsed = json.decodeFromString(PinSnapshot.serializer(), raw)
        assertEquals(base.copy(awardsVersion = 2), parsed)
        assertEquals(emptyList<CareerStats>(), parsed.careerStats)
    }

    @Test
    fun careerStatChangedWhenScopeAndKeyInBothAndTextDiffers() {
        val old =
            PinSnapshot(
                careerStats =
                    listOf(
                        CareerStats("NBA", mapOf("points_per_game" to "26.8", "games" to "1500")),
                        CareerStats("Test", mapOf("runs" to "9230")),
                    ),
            )
        val new =
            PinSnapshot(
                careerStats =
                    listOf(
                        CareerStats("NBA", mapOf("points_per_game" to "27.0", "games" to "1500")),
                        CareerStats("Test", mapOf("runs" to "9230")),
                    ),
            )
        assertEquals(
            listOf(StatsChange.CareerStatChanged("NBA", "points_per_game", "26.8", "27.0")),
            StatsDiff.diff(old, new),
        )
    }

    @Test
    fun careerStatAsOfChangeAloneIsNotReported() {
        val old =
            PinSnapshot(
                careerStats =
                    listOf(
                        CareerStats(
                            scope = "NBA",
                            stats = mapOf("points_per_game" to "26.8"),
                            asOf = PartialDate("2026-12-01"),
                        ),
                    ),
            )
        val new =
            PinSnapshot(
                careerStats =
                    listOf(
                        CareerStats(
                            scope = "NBA",
                            stats = mapOf("points_per_game" to "26.8"),
                            asOf = PartialDate("2026-12-15"),
                            through = "2026-27",
                            revid = 12345L,
                        ),
                    ),
            )
        assertEquals(emptyList<StatsChange>(), StatsDiff.diff(old, new))
    }

    @Test
    fun careerStatNewScopeMissingBlockOrDroppedOrNewKeyNotReported() {
        val nbaOnly =
            PinSnapshot(
                careerStats =
                    listOf(
                        CareerStats("NBA", mapOf("points_per_game" to "26.8", "games" to "1500")),
                    ),
            )
        val empty = PinSnapshot()
        // Missing old block
        assertEquals(emptyList<StatsChange>(), StatsDiff.diff(empty, nbaOnly))

        // New scope added
        val withSecondScope =
            PinSnapshot(
                careerStats =
                    nbaOnly.careerStats + CareerStats("ODI", mapOf("runs" to "15449")),
            )
        assertEquals(emptyList<StatsChange>(), StatsDiff.diff(nbaOnly, withSecondScope))

        // Key dropped in new block and new key added in existing block
        val droppedAndAddedKey =
            PinSnapshot(
                careerStats =
                    listOf(
                        CareerStats("NBA", mapOf("points_per_game" to "26.8", "assists_per_game" to "7.4")),
                    ),
            )
        assertEquals(emptyList<StatsChange>(), StatsDiff.diff(nbaOnly, droppedAndAddedKey))

        // Whole scope dropped
        assertEquals(emptyList<StatsChange>(), StatsDiff.diff(nbaOnly, empty))
    }

    @Test
    fun version2SnapshotAgainstFullerVersion3GivesNoTeamAddedOrAwardAdded() {
        val old = base.copy(awardsVersion = 2)
        val fuller =
            old.copy(
                teams = old.teams + spell("Q2"),
                awards = old.awards + award("2021"),
                awardsVersion = PinSnapshot.AWARDS_VERSION,
            )
        assertEquals(3, PinSnapshot.AWARDS_VERSION)
        assertEquals(emptyList<StatsChange>(), StatsDiff.diff(old, fuller))
    }

    @Test
    fun version2AgainstVersion3ReportsKnownTeamStatsButNoTeamAdded() {
        val old = base.copy(awardsVersion = 2)
        val fuller =
            old.copy(
                teams = listOf(spell("Q1", apps = 11, goals = 7), spell("Q2")),
                awards = old.awards + award("2021"),
                awardsVersion = PinSnapshot.AWARDS_VERSION,
            )
        val stats = listOf(StatValue("appearances", 11, 1), StatValue("goals", 7, 2))
        assertEquals(listOf(StatsChange.StatsChanged("Team Q1", stats)), StatsDiff.diff(old, fuller))
    }

    @Test
    fun sameVersion3StillReportsTeamAddedAndAwardAdded() {
        val old = base.copy(awardsVersion = PinSnapshot.AWARDS_VERSION)
        val fuller =
            old.copy(
                teams = old.teams + spell("Q2"),
                awards = old.awards + award("2021"),
            )
        assertEquals(
            listOf(StatsChange.TeamAdded("Team Q2"), StatsChange.AwardAdded(award("2021"))),
            StatsDiff.diff(old, fuller),
        )
    }
}

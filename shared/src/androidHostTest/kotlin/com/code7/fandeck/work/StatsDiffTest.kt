package com.code7.fandeck.work

import com.code7.fandeck.data.model.Award
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell
import com.code7.fandeck.data.user.PinSnapshot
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
}

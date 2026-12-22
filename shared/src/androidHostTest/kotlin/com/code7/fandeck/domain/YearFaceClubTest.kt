package com.code7.fandeck.domain

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.model.StatKey
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The club a year face shows when several spells hold the year, and for a sport the config does not list. */
class YearFaceClubTest {
    private val soccer =
        SportConfig(
            id = "soccer",
            name = "Soccer",
            positionLabel = "Position",
            teamStatKeys = listOf(StatKey("appearances", "Appearances"), StatKey("goals", "Goals")),
        )

    private fun spell(
        name: String,
        start: String,
        end: String?,
        stats: Map<String, Int> = emptyMap(),
        kind: TeamKind = TeamKind.CLUB,
    ) = TeamSpell("Q$name", name, kind, start = PartialDate(start), end = end?.let(::PartialDate), stats = stats)

    private fun athlete(
        teams: List<TeamSpell>,
        sport: String = "soccer",
    ) = Athlete(id = "Q1", name = "Test Athlete", sport = sport, reviewed = true, teams = teams)

    @Test
    fun theClubWithTheMostAppearancesWinsOverTheOneWithTheMostGoals() {
        val teams =
            listOf(
                spell("Scorers", "2009", "2010", mapOf("appearances" to 20, "goals" to 30)),
                spell("Regulars", "2008", "2012", mapOf("appearances" to 90, "goals" to 2)),
            )
        assertEquals("Regulars", yearFace(athlete(teams), soccer, 2009).clubSpell?.teamName)
    }

    @Test
    fun equalAppearancesKeepTheFirstSpellListed() {
        val teams = listOf(spell("First", "2009", "2010"), spell("Second", "2009", "2009"))
        assertEquals("First", yearFace(athlete(teams), soccer, 2009).clubSpell?.teamName)
    }

    @Test
    fun aSportMissingFromTheConfigStillShowsTheTeamsOfTheYear() {
        val teams =
            listOf(
                spell("Youth", "2000", "2003", kind = TeamKind.YOUTH),
                spell("Old Club", "1999", "2002", mapOf("appearances" to 10)),
                spell("New Club", "2003", null, mapOf("appearances" to 80)),
                spell("Country", "2001", null, mapOf("appearances" to 40), TeamKind.NATIONAL),
            )
        val face = yearFace(athlete(teams, sport = "other"), sport = null, year = 2002)
        assertEquals("Old Club", face.clubSpell?.teamName)
        assertEquals(1999, face.clubSpell?.startYear)
        // No stat keys to show without a config.
        assertEquals(emptyMap<String, Int>(), face.clubSpell?.stats)
        assertEquals("Country", face.nationalSpell?.teamName)
    }

    @Test
    fun aYearWithNoTeamShowsNone() {
        val face = yearFace(athlete(listOf(spell("Club", "2010", "2012"))), sport = null, year = 2009)
        assertNull(face.clubSpell)
        assertNull(face.nationalSpell)
    }
}

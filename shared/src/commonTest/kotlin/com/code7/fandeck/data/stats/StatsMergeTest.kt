package com.code7.fandeck.data.stats

import com.code7.fandeck.data.model.AllCompetitions
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.domain.careerTotals
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class StatsMergeTest {
    private val file = StatsFixtures.file()

    private fun entry(id: String) = file.players.getValue(id)

    private fun fileWith(
        id: String,
        entry: StatsEntry,
    ) = file.copy(players = file.players + (id to entry))

    private fun totals(athlete: Athlete) =
        careerTotals(athlete, StatsFixtures.soccer).associate { it.key.key to it.total }

    /** The fixture's entry with a later revision and one more goal and appearance in the block. */
    private fun newer(
        athlete: Athlete,
        by: Long = 1,
    ): StatsFile {
        val entry = entry(athlete.id)
        val block = checkNotNull(entry.allCompetitions)
        return fileWith(
            athlete.id,
            entry.copy(
                revid = checkNotNull(entry.revid) + by,
                allCompetitions =
                    block.copy(
                        goals = block.goals + 1,
                        appearances = checkNotNull(block.appearances) + 1,
                        asOf = PartialDate("2027-01-02"),
                    ),
            ),
        )
    }

    @Test
    fun theGeneratedFileParsesWithItsNationalAndLoanFlags() {
        val spells = entry(StatsFixtures.HAKIMI).teams
        assertTrue(spells.any { it.loan == 1 })
        assertTrue(spells.any { it.national == 1 })
        val merged = StatsFixtures.hakimi().withStats(newer(StatsFixtures.hakimi()))
        assertEquals(
            StatsFixtures.hakimi().teams.filter { it.kind != TeamKind.YOUTH },
            merged.teams.filter { it.kind != TeamKind.YOUTH },
        )
    }

    @Test
    fun aNewerFileReplacesSpellsAndBlockTogether() {
        val pack = StatsFixtures.mbappe()
        val before = totals(pack)

        val merged = pack.withStats(newer(pack))

        assertEquals(before.getValue("goals") + 1, totals(merged).getValue("goals"))
        assertEquals(before.getValue("appearances") + 1, totals(merged).getValue("appearances"))
        assertEquals(PartialDate("2027-01-02"), merged.allCompetitions?.asOf)
        assertEquals(checkNotNull(pack.allCompetitions?.revid) + 1, merged.allCompetitions?.revid)
    }

    @Test
    fun anEqualOrOlderFileLeavesThePack() {
        val pack = StatsFixtures.mbappe()
        assertSame(pack, pack.withStats(file))
        assertSame(pack, pack.withStats(newer(pack, by = 0)))
        assertSame(pack, pack.withStats(newer(pack, by = -1)))
    }

    @Test
    fun theGeneratorsFileGivesTheCardTheSameTotalsAsThePack() {
        listOf(StatsFixtures.mbappe(), StatsFixtures.hakimi(), StatsFixtures.sinclair()).forEach { pack ->
            // Sinclair's entry has no revid; any revision makes the file's side the one taken.
            val merged = pack.withStats(fileWith(pack.id, entry(pack.id).copy(revid = Long.MAX_VALUE)))
            assertEquals(totals(pack), totals(merged), pack.name)
        }
    }

    @Test
    fun youthSpellsAndAwardsStayThePacks() {
        val pack = StatsFixtures.mbappe()
        val youth = pack.teams.filter { it.kind == TeamKind.YOUTH }
        assertTrue(youth.isNotEmpty())
        assertTrue(entry(pack.id).teams.none { spell -> youth.any { it.teamId == spell.teamId } })

        val merged = pack.withStats(newer(pack))

        assertEquals(youth, merged.teams.filter { it.kind == TeamKind.YOUTH })
        assertEquals(pack.awards, merged.awards)
        assertEquals(pack.name, merged.name)
    }

    @Test
    fun spellsTheFileNoLongerHasGo() {
        val pack = StatsFixtures.mbappe()
        val entry = entry(pack.id)
        val dropped = entry.teams.first()

        val merged = pack.withStats(fileWith(pack.id, entry.copy(revid = Long.MAX_VALUE, teams = entry.teams.drop(1))))

        assertEquals(entry.teams.size - 1, merged.teams.count { it.kind != TeamKind.YOUTH })
        assertTrue(merged.teams.none { it.teamId == dropped.teamId && it.start == dropped.start })
    }

    @Test
    fun aSecondSpellAtTheSameClubIsKept() {
        val pack = StatsFixtures.mbappe()
        val entry = entry(pack.id)
        val again = entry.teams.first().copy(start = PartialDate("2027"), end = null, appearances = 3, goals = 2)

        val merged = pack.withStats(fileWith(pack.id, entry.copy(revid = Long.MAX_VALUE, teams = entry.teams + again)))

        assertEquals(entry.teams.size + 1, merged.teams.count { it.kind != TeamKind.YOUTH })
        assertEquals(2, merged.teams.count { it.teamId == again.teamId && it.kind == TeamKind.CLUB })
        assertEquals(PartialDate("2027"), merged.teams.last().start)
    }

    @Test
    fun withoutARevisionInThePackAnyRevisionWins() {
        val pack = StatsFixtures.sinclair()
        assertNull(pack.allCompetitions)
        assertNull(entry(pack.id).revid)
        assertSame(pack, pack.withStats(file))
        val entry = entry(pack.id)
        val fewer = entry.copy(revid = 1, teams = entry.teams.dropLast(1))

        val merged = pack.withStats(fileWith(pack.id, fewer))

        assertEquals(fewer.teams.size, merged.teams.count { it.kind != TeamKind.YOUTH })
    }

    @Test
    fun aHigherStatsRevidThanTheBlocksKeepsThePack() {
        val block = checkNotNull(StatsFixtures.mbappe().allCompetitions?.revid)
        val pack = StatsFixtures.mbappe().copy(statsRevid = block + 5)

        assertSame(pack, pack.withStats(newer(pack, by = 5)))
        assertEquals(block + 6, pack.withStats(newer(pack, by = 6)).allCompetitions?.revid)
    }

    @Test
    fun statsRevidIsReadFromThePack() {
        val text = StatsFixtures.MBAPPE_PACK.replaceFirst("{", "{\"stats_revid\":7,")
        assertEquals(7L, StatsFixtures.athlete(text).statsRevid)
    }

    @Test
    fun aMissingOrEmptyEntryLeavesThePack() {
        val pack = StatsFixtures.mbappe()
        assertSame(pack, pack.withStats(file.copy(players = file.players - pack.id)))
        assertSame(pack, pack.withStats(fileWith(pack.id, StatsEntry())))
        assertSame(pack, pack.withStats(null))
    }

    @Test
    fun soccerOnly() {
        val other = StatsFixtures.mbappe().copy(sport = "cricket")
        assertSame(other, other.withStats(newer(other)))
    }

    @Test
    fun aTeamWithoutANameInTheFileKeepsThePacksName() {
        val pack = StatsFixtures.mbappe()

        val merged = pack.withStats(newer(pack).copy(teams = emptyMap()))

        assertEquals(
            pack.teams.map { it.teamName }.toSet(),
            merged.teams.map { it.teamName }.toSet(),
        )
        assertNotNull(merged.allCompetitions)
    }

    @Test
    fun anEntryWithATeamNobodyNamesIsNotUsed() {
        val pack = StatsFixtures.mbappe()
        val unknown = StatsSpell(teamId = "Q0", start = PartialDate("2027"))
        val entry = StatsEntry(revid = Long.MAX_VALUE, teams = listOf(unknown), allCompetitions = AllCompetitions(1))

        assertSame(pack, pack.withStats(fileWith(pack.id, entry)))
    }
}

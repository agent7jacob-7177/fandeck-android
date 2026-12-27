package com.code7.fandeck.work

import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell
import com.code7.fandeck.data.stats.StatsFixtures
import com.code7.fandeck.data.user.NumbersSource
import com.code7.fandeck.data.user.PinSnapshot
import com.code7.fandeck.data.user.RecordedChange
import com.code7.fandeck.domain.careerTotals
import com.code7.fandeck.domain.isSeniorTeam
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Decision 18 on Mbappé's real spells and block. */
class NumbersAlertTest {
    private val athlete = StatsFixtures.mbappe()
    private val block = checkNotNull(athlete.allCompetitions)
    private val start =
        PinSnapshot(teams = athlete.teams, allCompetitions = block, numbersFrom = NumbersSource.PACK)
    private val card =
        careerTotals(athlete, StatsFixtures.soccer).associate { it.key.key to it.total }
    private val goals = card.getValue("goals")

    private fun changes(
        old: PinSnapshot,
        new: PinSnapshot,
    ) = StatsDiff.diff(old, new, StatsFixtures.soccer)

    /** The running club spell (the infobox) [by] matches and goals higher. */
    private fun PinSnapshot.infobox(by: Int): PinSnapshot {
        val running = teams.last { it.kind == TeamKind.CLUB && it.end == null }
        return copy(
            teams =
                teams.map {
                    if (it == running) it.copy(stats = it.stats.mapValues { (_, value) -> value + by }) else it
                },
        )
    }

    /** The career table's league columns and totals [by] higher. */
    private fun PinSnapshot.table(by: Int): PinSnapshot {
        val now = checkNotNull(allCompetitions)
        return copy(
            allCompetitions =
                now.copy(
                    goals = now.goals + by,
                    appearances = checkNotNull(now.appearances) + by,
                    leagueGoals = checkNotNull(now.leagueGoals) + by,
                    leagueAppearances = checkNotNull(now.leagueAppearances) + by,
                ),
        )
    }

    private fun rise(
        apps: Int,
        goals: Int,
        by: Int = 1,
    ) = listOf(
        StatsChange.TotalChanged("appearances", apps, apps + by),
        StatsChange.TotalChanged("goals", goals, goals + by),
    )

    /**
     * The real entry with its running spell set so that the spells add up to league plus country (`S == L`):
     * a snapshot whose infobox and career table agree.
     */
    private val level: PinSnapshot =
        start.let { snapshot ->
            val spells = NumbersAlert.totals(snapshot, StatsFixtures.soccer, withBlock = false)
            val leagueAndCountry =
                careerTotals(athlete, StatsFixtures.soccer).associate {
                    it.key.key to checkNotNull(it.league) + checkNotNull(it.country)
                }
            val running = snapshot.teams.last { it.kind == TeamKind.CLUB && it.end == null }
            val stats =
                running.stats.mapValues { (key, value) ->
                    value + leagueAndCountry.getValue(key) - spells.getValue(key)
                }
            snapshot.copy(teams = snapshot.teams.map { if (it == running) it.copy(stats = stats) else it })
        }

    @Test
    fun theTotalIsTheLargerOfSpellsAndLeagueAndCountryPlusCups() {
        val totals = NumbersAlert.totals(start, StatsFixtures.soccer)
        val spells = NumbersAlert.totals(start, StatsFixtures.soccer, withBlock = false)

        // Reserve sides (Monaco II) are in no total.
        val senior = athlete.teams.filter { it.kind != TeamKind.YOUTH && isSeniorTeam(it.teamName) }
        assertEquals(senior.sumOf { it.stats["goals"] ?: 0 }, spells.getValue("goals"))
        val league = checkNotNull(block.leagueGoals) + checkNotNull(block.countryGoals)
        assertEquals(maxOf(spells.getValue("goals"), league) + (block.goals - league), totals.getValue("goals"))
    }

    @Test
    fun infoboxFirstAndCareerTableLaterIsOneAlert() {
        val infobox = level.infobox(1)
        val both = infobox.table(1)

        val first = changes(level, infobox)

        assertEquals(listOf("appearances", "goals"), first.map { (it as StatsChange.TotalChanged).key })
        assertEquals(listOf(1, 1), first.map { (it as StatsChange.TotalChanged).delta })
        assertEquals(emptyList(), changes(infobox, both))
    }

    @Test
    fun careerTableFirstAndInfoboxLaterIsOneAlert() {
        val table = level.table(1)

        assertEquals(rise(totalOf(level, "appearances"), totalOf(level, "goals")), changes(level, table))
        assertEquals(emptyList(), changes(table, table.infobox(1)))
    }

    private fun totalOf(
        snapshot: PinSnapshot,
        key: String,
    ) = NumbersAlert.totals(snapshot, StatsFixtures.soccer).getValue(key)

    @Test
    fun aCupMatchAlerts() {
        val cup =
            level.copy(
                allCompetitions =
                    block.copy(goals = block.goals + 1, appearances = checkNotNull(block.appearances) + 1),
            )

        assertEquals(rise(totalOf(level, "appearances"), totalOf(level, "goals")), changes(level, cup))
    }

    @Test
    fun aPlayerMissingFromTheFileHasNoReadingSoNothingAlerts() {
        val file = StatsFixtures.file()

        val reading = checkNotNull(NumbersAlert.reading(athlete, file))

        assertEquals(athlete.teams, reading.teams)
        assertEquals(block, reading.allCompetitions)
        assertEquals(NumbersSource.PACK, reading.from)
        assertNull(NumbersAlert.reading(athlete, file.copy(players = file.players - athlete.id)))
        assertNull(NumbersAlert.reading(athlete.copy(sport = "cricket"), file))
    }

    @Test
    fun aDropIsNoAlert() {
        assertEquals(emptyList(), changes(level.table(1).infobox(1), level))
    }

    @Test
    fun theFirstReadingAfterWikidataIsNoneAndTheSecondWithARiseIsOne() {
        // Every snapshot that exists today: no block, no source, fewer matches.
        val wikidata = PinSnapshot(teams = athlete.teams.dropLast(2))

        assertEquals(emptyList(), changes(wikidata, level))
        assertEquals(2, changes(level, level.table(1)).size)
    }

    @Test
    fun withoutABlockTheSpellsCount() {
        val old = level.copy(allCompetitions = null)
        val spells = NumbersAlert.totals(old, StatsFixtures.soccer)

        assertEquals(
            rise(spells.getValue("appearances"), spells.getValue("goals"), by = 2),
            changes(old, old.infobox(2)),
        )
    }

    @Test
    fun aBlockThatAppearsOrGoesDoesNotBringItsCupsAsARise() {
        val without = level.copy(allCompetitions = null)

        assertEquals(emptyList(), changes(without, level))
        assertEquals(emptyList(), changes(level, without))
        val played = changes(without, level.infobox(1))
        assertEquals(listOf(1, 1), played.map { (it as StatsChange.TotalChanged).delta })
        assertEquals(goals, (played.last() as StatsChange.TotalChanged).new)
    }

    @Test
    fun aPlayerWhoseSpellsAddUpToMoreThanTheTableIsAlertedWithTheCardsNumber() {
        // As Iñaki Williams: the infobox counts matches the career table does not have.
        val ahead = level.infobox(40)
        val apps = card.getValue("appearances")

        assertEquals(goals + 40, totalOf(ahead, "goals"))
        assertEquals(rise(apps, goals), changes(ahead, ahead.infobox(1)))
        val cup = ahead.copy(allCompetitions = block.copy(goals = goals + 1, appearances = apps + 1))
        assertEquals(rise(apps, goals), changes(ahead, cup))
        assertEquals(emptyList(), changes(ahead, ahead.table(1)))
    }

    private fun spell(
        id: String,
        name: String,
        start: String,
        end: String? = null,
    ) = TeamSpell(id, name, TeamKind.CLUB, PartialDate(start), end?.let(::PartialDate))

    private fun PinSnapshot.closed() =
        copy(
            teams =
                teams.map {
                    if (it.kind == TeamKind.CLUB && it.end == null) it.copy(end = PartialDate("2027")) else it
                },
        )

    @Test
    fun aNewClubAlertsAlsoForAClubTheyPlayedForBefore() {
        val former =
            level.teams.first { it.kind == TeamKind.CLUB && it.end != null && isSeniorTeam(it.teamName) }
        val moved = level.closed()

        val joined = moved.copy(teams = moved.teams + spell("Q1", "New Club", "2027"))
        val returned = moved.copy(teams = moved.teams + spell(former.teamId, former.teamName, "2027"))

        assertEquals(listOf(StatsChange.TeamAdded("New Club")), changes(level, joined))
        assertEquals(listOf(StatsChange.TeamAdded(former.teamName)), changes(level, returned))
    }

    @Test
    fun aFinishedSpellAddedOrAClosedOneIsNoNewClub() {
        assertEquals(emptyList(), changes(level, level.closed()))
        assertEquals(
            emptyList(),
            changes(level, level.copy(teams = level.teams + spell("Q1", "Old Club", "2010", "2011"))),
        )
    }

    @Test
    fun aLoanMadePermanentOrAnOlderSpellAtTheCurrentClubIsNoNewClub() {
        val running = level.teams.last { it.kind == TeamKind.CLUB && it.end == null }
        val permanent = level.closed()
        val stayed = permanent.copy(teams = permanent.teams + spell(running.teamId, running.teamName, "2027"))
        val earlier = level.copy(teams = level.teams + spell(running.teamId, running.teamName, "2010", "2011"))

        assertEquals(emptyList(), changes(level, stayed))
        assertEquals(emptyList(), changes(level, earlier))
    }

    @Test
    fun aRiseIsRecordedByKeyAndMergesWithTheNextOne() {
        val first = RecordedChange.of(listOf(StatsChange.TotalChanged("goals", goals, goals + 1)), 1)
        val second = RecordedChange.of(listOf(StatsChange.TotalChanged("goals", goals + 1, goals + 3)), 2)

        val merged = RecordedChange.merge(first, second).single()

        assertEquals(RecordedChange.KIND_TOTAL, merged.kind)
        assertEquals("goals" to "$goals", merged.key to merged.old)
        assertEquals("${goals + 3}" to 2L, merged.new to merged.foundAt)
    }

    @Test
    fun aSnapshotStoredBeforeTheseFieldsStillDecodes() {
        val stored =
            """{"teams":[{"team_id":"Q1","team_name":"A","kind":"club","stats":{"goals":1}}],"awards_version":3}"""

        val snapshot = StatsFixtures.json.decodeFromString(PinSnapshot.serializer(), stored)

        assertEquals(NumbersSource.WIKIDATA, snapshot.numbersFrom)
        assertEquals(null, snapshot.allCompetitions)
        assertEquals(1, snapshot.teams.size)
    }
}

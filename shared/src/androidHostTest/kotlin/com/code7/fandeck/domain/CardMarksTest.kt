package com.code7.fandeck.domain

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.user.RecordedChange
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardMarksTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun resource(path: String): String =
        javaClass.classLoader!!
            .getResource(path)!!
            .readText()

    private val multi =
        json.decodeFromString(
            ContentIndex.serializer(),
            resource("fixtures/multi_sport/index_example.json"),
        )
    private val soccer = json.decodeFromString(ContentIndex.serializer(), resource("fixtures/index.json"))

    private val athletes: Map<String, Athlete> =
        (
            listOf("cricket", "basketball", "tennis", "baseball", "american_football")
                .map { json.decodeFromString(Athlete.serializer(), resource("fixtures/multi_sport/$it.json")) } +
                json.decodeFromString(
                    ListSerializer(Athlete.serializer()),
                    resource("fixtures/multi_sport/card_athletes.json"),
                )
        ).associateBy { it.id }
    private val messi = json.decodeFromString(Athlete.serializer(), resource("fixtures/expected/athlete_Q615.json"))

    private fun marks(
        athlete: Athlete,
        vararg changes: RecordedChange,
    ): CardMarks {
        val config: SportConfig? = (multi.sports + soccer.sports).firstOrNull { it.id == athlete.sport }
        val entries = TimelineBuilder.build(athlete)
        return cardMarks(athlete, config, entries, railRows(entries), changes.toList())
    }

    private fun career(
        scope: String,
        key: String,
        old: String?,
        new: String,
    ) = RecordedChange(RecordedChange.KIND_CAREER, 1L, scope = scope, key = key, old = old, new = new)

    @Test
    fun aCricketTileIsMarkedAndSaysItRose() {
        val kohli = athletes.getValue("Q213854")

        val marks = marks(kohli, career("Test", "hundreds", "29", "30"))

        val tile = marks.numbers.single()
        assertEquals(NumberPlace.TILE, tile.place)
        assertEquals("Hundreds", tile.label)
        assertEquals("1", tile.rise)
        assertEquals(tile, marks.tile(tile.index))
        assertNull(marks.hero(0))
    }

    @Test
    fun aBasketballNumberThatIsNotACountIsMarkedWithoutARise() {
        val lebron = athletes.getValue("Q36159")

        val marks = marks(lebron, career("NBA", "points_per_game", "26.7", "26.8"))

        val hero = marks.numbers.single()
        assertEquals(NumberPlace.HERO, hero.place)
        assertEquals("0.1", hero.rise)
    }

    @Test
    fun aTennisTitleMarksTheGrandSlamSum() {
        val alcaraz = athletes.getValue("Q85518537")

        val marks = marks(alcaraz, career("Singles", "wimbledon_titles", "1", "2"))

        val hero = marks.numbers.single()
        assertEquals(NumberPlace.HERO, hero.place)
        assertTrue(hero.label.startsWith("Grand Slam"))
        assertEquals("1", hero.rise)
        assertEquals(listOf("wimbledon_titles"), hero.changes.map { it.key })
    }

    @Test
    fun aBaseballTileAndFootballHeroAreMarked() {
        val yamamoto = athletes.getValue("Q30935992")
        val mahomes = athletes.getValue("Q19667998")

        assertEquals("Strikeouts", marks(yamamoto, career("MLB", "strikeouts", "480", "488")).numbers.single().label)
        val hero = marks(mahomes, career("NFL", "passing_yards", "39000", "39489")).numbers.single()
        assertEquals(NumberPlace.HERO, hero.place)
        assertEquals("489", hero.rise)
    }

    @Test
    fun aSoccerGoalsChangeMarksTheTotalAndNotThePerClubNumber() {
        val marks =
            marks(
                messi,
                RecordedChange(
                    RecordedChange.KIND_STAT,
                    1L,
                    team = "Inter Miami CF",
                    key = "goals",
                    old = "67",
                    new = "68",
                ),
            )

        assertEquals("1", marks.total("goals")?.rise)
        assertNull(marks.total("appearances"))
        assertEquals(1, marks.notes.size)
    }

    @Test
    fun aNewTeamAndANewAwardMarkTheirRows() {
        val marks =
            marks(
                messi,
                RecordedChange(RecordedChange.KIND_TEAM, 1L, team = "FC Barcelona C"),
                RecordedChange(RecordedChange.KIND_AWARD, 1L, name = "FIFA Ballon d'Or", year = 2010),
            )

        assertEquals(listOf(2010, 2003), marks.rowYears)
        assertTrue(marks.row(2003) && marks.row(2010) && !marks.row(2004))
        assertEquals(listOf(ChangeNote.Team("FC Barcelona C"), ChangeNote.Award("FIFA Ballon d'Or")), marks.notes)
    }

    @Test
    fun twoChangesAtOnceMarkTwoPlaces() {
        val kohli = athletes.getValue("Q213854")

        val marks =
            marks(
                kohli,
                career("Test", "hundreds", "29", "30"),
                career("ODI", "runs", "15448", "15449"),
            )

        assertEquals(
            setOf("Hundreds"),
            marks.numbers
                .filter { it.place == NumberPlace.TILE }
                .map { it.label }
                .toSet(),
        )
        assertEquals(1, marks.numbers.count { it.place == NumberPlace.HERO })
        assertEquals(2, marks.notes.size)
    }

    @Test
    fun aChangeWithNoPlaceOnTheCardIsNamedInTheLineOnly() {
        val lebron = athletes.getValue("Q36159")

        val marks =
            marks(
                lebron,
                career("NBA", "blocks_per_game", "0.7", "0.8"),
                RecordedChange(RecordedChange.KIND_TEAM, 1L, team = "Nowhere FC"),
            )

        assertTrue(marks.numbers.isEmpty())
        assertTrue(marks.rowYears.isEmpty())
        assertEquals(
            listOf(ChangeNote.Number("0.8", "blocks per game", "0.1", "NBA"), ChangeNote.Team("Nowhere FC")),
            marks.notes,
        )
        assertEquals(marks.notes, marks.offCard)
        assertTrue(!marks.isEmpty)
    }

    /** An alert reads live data; the pack's card may still have the old number (task 2267). */
    @Test
    fun aNumberTheCardDoesNotHaveYetIsNotMarkedButNamedUnderIt() {
        val goal = RecordedChange(RecordedChange.KIND_STAT, 1L)
        val marks = marks(messi, goal.copy(team = "Inter Miami CF", key = "goals", old = "68", new = "69"))
        val kohli = marks(athletes.getValue("Q213854"), career("Test", "hundreds", "30", "31"))

        assertNull(marks.total("goals"))
        assertEquals(listOf(ChangeNote.Number("69", "goals", "1", "Inter Miami CF")), marks.offCard)
        assertTrue(kohli.numbers.isEmpty())
        assertEquals(listOf(ChangeNote.Number("31", "hundreds", "1", "Test")), kohli.offCard)
    }

    @Test
    fun whatTheCardShowsIsNotRepeatedUnderIt() {
        val marks =
            marks(
                athletes.getValue("Q213854"),
                career("Test", "hundreds", "29", "30"),
            )

        assertEquals(1, marks.notes.size)
        assertTrue(marks.offCard.isEmpty())
    }

    @Test
    fun noChangesMarkNothing() {
        assertTrue(marks(messi).isEmpty)
    }
}

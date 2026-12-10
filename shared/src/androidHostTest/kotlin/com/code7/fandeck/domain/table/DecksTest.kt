package com.code7.fandeck.domain.table

import com.code7.fandeck.data.content.PackMerge
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Pack
import com.code7.fandeck.data.settings.DeckChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The merge of featured and extra packs, and what each deck deals (task 534). */
class DecksTest {
    private fun athlete(
        id: String,
        reviewed: Boolean = false,
        team: String? = null,
        name: String = id,
    ) = Athlete(id = id, name = name, sport = "soccer", reviewed = reviewed, team = team)

    private val featured =
        Pack(
            packVersion = 3,
            sport = "soccer",
            athletes =
                listOf(
                    athlete("Q615", reviewed = true, name = "Messi (featured)"),
                    athlete("Q2", reviewed = true),
                ),
        )
    private val wc =
        Pack(
            packVersion = 1,
            sport = "soccer",
            packId = "soccer-wc2026",
            title = "World Cup 2026",
            athletes =
                listOf(
                    athlete("Q615", team = "Argentina", name = "Messi (wc)"),
                    athlete("Q10", team = "Argentina"),
                    athlete("Q11", team = "Côte d'Ivoire"),
                    athlete("Q12", team = "Curaçao"),
                    athlete("Q13", team = "Brazil"),
                    athlete("Q13", team = "Brazil"),
                ),
        )
    private val other =
        Pack(
            packVersion = 1,
            sport = "soccer",
            packId = "a-first",
            title = "First",
            athletes = listOf(athlete("Q10", team = "Elsewhere", name = "Q10 (a-first)"), athlete("Q20", team = "X")),
        )
    private val extras = mapOf("soccer-wc2026" to wc)

    // ── PackMerge ──

    @Test
    fun `merge keeps each QID once, featured first and winning`() {
        val merged = PackMerge.athletes(listOf(featured), extras)
        assertEquals(listOf("Q615", "Q2", "Q10", "Q11", "Q12", "Q13"), merged.map { it.id })
        assertEquals("Messi (featured)", merged.first().name)
    }

    @Test
    fun `between extra packs the pack_id that sorts first wins`() {
        val merged = PackMerge.athletes(listOf(featured), mapOf("soccer-wc2026" to wc, "a-first" to other))
        assertEquals("Q10 (a-first)", merged.single { it.id == "Q10" }.name)
        assertEquals(
            "Q10 (a-first)",
            PackMerge
                .athlete(
                    "Q10",
                    listOf(featured),
                    mapOf(
                        "soccer-wc2026" to wc,
                        "a-first" to other,
                    ),
                )?.name,
        )
    }

    @Test
    fun `merge with no extra packs is the featured list`() {
        assertEquals(featured.athletes, PackMerge.athletes(listOf(featured), emptyMap()))
    }

    @Test
    fun `teams are listed once, alphabetically with accents in place`() {
        assertEquals(listOf("Argentina", "Brazil", "Côte d'Ivoire", "Curaçao"), PackMerge.teams(wc))
    }

    // ── Decks ──

    @Test
    fun `the featured deck deals reviewed featured athletes only`() {
        val pool = Decks.pool(DeckChoice(), listOf(featured), extras)
        assertEquals(listOf("Q615", "Q2"), pool.map { it.id })
        assertTrue(pool.all { it.reviewed })
    }

    @Test
    fun `the whole extra deck deals each athlete once, unreviewed included, featured card standing in`() {
        val pool = Decks.pool(DeckChoice("soccer-wc2026"), listOf(featured), extras)
        assertEquals(listOf("Q615", "Q10", "Q11", "Q12", "Q13"), pool.map { it.id })
        assertEquals("Messi (featured)", pool.first().name)
    }

    @Test
    fun `every team chip deals only that team`() {
        for (team in PackMerge.teams(wc)) {
            val pool = Decks.pool(DeckChoice("soccer-wc2026", team), listOf(featured), extras)
            val expected =
                wc.athletes
                    .filter { it.team == team }
                    .map { it.id }
                    .distinct()
            assertEquals(team, expected, pool.map { it.id })
        }
    }

    @Test
    fun `the featured copy of a team member is dealt for that team`() {
        val pool = Decks.pool(DeckChoice("soccer-wc2026", "Argentina"), listOf(featured), extras)
        assertEquals(listOf("Messi (featured)", "Q10"), pool.map { it.name })
    }

    @Test
    fun `a missing pack falls back to the featured deck, a missing team to the whole pack`() {
        assertEquals(DeckChoice(), Decks.effective(DeckChoice("gone", "Argentina"), extras))
        assertEquals(DeckChoice("soccer-wc2026"), Decks.effective(DeckChoice("soccer-wc2026", "Narnia"), extras))
        assertEquals(listOf("Q615", "Q2"), Decks.pool(DeckChoice("gone"), listOf(featured), extras).map { it.id })
    }

    @Test
    fun `options are offered only once an extra pack is installed`() {
        assertNull(Decks.options(DeckChoice(), emptyMap()))
        val options =
            Decks.options(
                DeckChoice("soccer-wc2026", "Brazil"),
                mapOf(
                    "soccer-wc2026" to wc,
                    "a-first" to other,
                ),
            )!!
        assertEquals(DeckChoice("soccer-wc2026", "Brazil"), options.current)
        assertEquals(listOf("a-first", "soccer-wc2026"), options.packs.map { it.packId })
        assertEquals("World Cup 2026", options.packs.last().title)
        assertEquals(
            4,
            options.packs
                .last()
                .teams.size,
        )
    }

    @Test
    fun `a pack with no title is offered by its id`() {
        val options = Decks.options(DeckChoice(), mapOf("x" to wc.copy(title = null)))!!
        assertEquals("x", options.packs.single().title)
    }
}

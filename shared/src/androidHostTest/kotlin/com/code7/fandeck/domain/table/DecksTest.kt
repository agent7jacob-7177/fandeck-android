package com.code7.fandeck.domain.table

import com.code7.fandeck.data.content.PackMerge
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Pack
import com.code7.fandeck.data.model.SportPackRef
import com.code7.fandeck.data.settings.DeckChoice
import com.code7.fandeck.data.settings.Sports
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    // ── Multi-sport grouped decks (task 2043) ──

    @Test
    fun `groupedOptions stays flat when no sport pack is listed for followed sports`() {
        val cricketRef = SportPackRef("cricket", "cricket-stars", 1, 2, "cricket/stars.json", "Cricket stars", true)
        val flat =
            Decks.groupedOptions(
                choice = DeckChoice(),
                extras = extras,
                sportPackRefs = listOf(cricketRef),
                sportPacks = emptyMap(),
                featuredSoccer = featured,
                followed = setOf(Sports.SOCCER),
            )!!
        assertTrue(flat.groups.isEmpty())
        assertEquals(listOf("soccer-wc2026"), flat.packs.map { it.packId })
    }

    @Test
    fun `groupedOptions orders sports, puts featured first, and marks uninstalled league packs`() {
        val cricketStarsRef =
            SportPackRef("cricket", "cricket-stars", 1, 2, "cricket/stars.json", "Cricket stars", featured = true)
        val iplRef =
            SportPackRef("cricket", "cricket-ipl", 1, 10, "cricket/ipl.json", "IPL 2027", featured = false)
        val nbaRef =
            SportPackRef("basketball", "basketball-nba", 1, 10, "basketball/nba.json", "NBA 2026-27", featured = false)
        val cricketStars =
            Pack(
                packVersion = 1,
                sport = "cricket",
                packId = "cricket-stars",
                title = "Cricket stars",
                athletes = listOf(athlete("Q99", reviewed = true).copy(sport = "cricket")),
            )

        val options =
            Decks.groupedOptions(
                choice = DeckChoice("cricket-ipl"),
                extras = extras,
                sportPackRefs = listOf(nbaRef, iplRef, cricketStarsRef),
                sportPacks = mapOf("cricket-stars" to cricketStars),
                featuredSoccer = featured,
                followed = Sports.ALL.toSet(),
            )!!

        // IPL is not installed yet so current falls back to featured.
        assertEquals(DeckChoice(), options.current)
        assertEquals(listOf("soccer", "cricket", "basketball"), options.groups.map { it.sport })

        val soccerGroup = options.groups[0]
        assertEquals(listOf(Decks.SOCCER_FEATURED_ID, "soccer-wc2026"), soccerGroup.packs.map { it.packId })
        assertTrue(soccerGroup.packs.all { it.installed })

        val cricketGroup = options.groups[1]
        assertEquals(listOf("cricket-stars", "cricket-ipl"), cricketGroup.packs.map { it.packId })
        assertTrue(cricketGroup.packs[0].installed)
        assertFalse(cricketGroup.packs[1].installed)

        val nbaGroup = options.groups[2]
        assertEquals(listOf("basketball-nba"), nbaGroup.packs.map { it.packId })
        assertFalse(nbaGroup.packs.single().installed)
    }

    @Test
    fun `sport pack pool uses same-sport featured cards only, and soccer featured deals only soccer`() {
        val cricketFeatured =
            Pack(
                packVersion = 1,
                sport = "cricket",
                packId = "cricket-stars",
                athletes = listOf(athlete("Q615", reviewed = true, name = "Cricket Q615").copy(sport = "cricket")),
            )
        val ipl =
            Pack(
                packVersion = 1,
                sport = "cricket",
                packId = "cricket-ipl",
                athletes =
                    listOf(
                        athlete("Q615", team = "MI", name = "IPL Q615").copy(sport = "cricket"),
                        athlete("Q700", team = "RCB", name = "IPL Q700").copy(sport = "cricket"),
                    ),
            )
        val installed =
            Decks.installedDecks(
                extras = extras,
                sportPackRefs =
                    listOf(
                        SportPackRef("cricket", "cricket-stars", 1, 1, "cricket/stars.json", "Cricket stars", true),
                        SportPackRef("cricket", "cricket-ipl", 1, 2, "cricket/ipl.json", "IPL 2027", false),
                    ),
                sportPacks = mapOf("cricket-stars" to cricketFeatured, "cricket-ipl" to ipl),
                featuredSoccer = featured,
                followed = Sports.ALL.toSet(),
            )

        val iplPool = Decks.pool(DeckChoice("cricket-ipl"), listOf(featured), installed, listOf(cricketFeatured))
        assertEquals(listOf("Cricket Q615", "IPL Q700"), iplPool.map { it.name })

        val soccerPool =
            Decks.pool(DeckChoice(Decks.SOCCER_FEATURED_ID), listOf(featured), installed, listOf(cricketFeatured))
        assertEquals(listOf("Messi (featured)", "Q2"), soccerPool.map { it.name })
    }
}

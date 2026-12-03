package com.code7.fandeck.domain.table

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.user.Interest
import com.code7.fandeck.data.user.InterestKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DealerTest {
    private fun athlete(
        id: String = "Q1",
        name: String = "Athlete $id",
        sport: String = "soccer",
        countries: List<String> = emptyList(),
        positions: List<String> = emptyList(),
    ) = Athlete(
        id = id,
        name = name,
        sport = sport,
        reviewed = true,
        countries = countries,
        positions = positions,
    )

    private val pool =
        listOf(
            athlete("Q1", "Alice", "soccer", listOf("England"), listOf("Forward")),
            athlete("Q2", "Bob", "soccer", listOf("France"), listOf("Midfielder")),
            athlete("Q3", "Charlie", "soccer", listOf("Germany"), listOf("Defender")),
            athlete("Q4", "Diana", "soccer", listOf("Spain"), listOf("Goalkeeper")),
            athlete("Q5", "Eve", "soccer", listOf("Italy"), listOf("Forward")),
        )

    // -------------------------------------------------------------------
    // Cold start
    // -------------------------------------------------------------------

    @Test
    fun coldStartEmptyPoolReturnsEmpty() {
        val dealer = Dealer(java.util.Random(0))
        val result = dealer.deal(emptyList(), emptySet(), emptyList(), 0)
        assertTrue("Empty pool should return empty list", result.isEmpty())
    }

    @Test
    fun coldStartZeroCountReturnsEmpty() {
        val dealer = Dealer(java.util.Random(0))
        val result = dealer.deal(pool, emptySet(), emptyList(), 0)
        assertTrue("Zero count should return empty list", result.isEmpty())
    }

    // -------------------------------------------------------------------
    // Pins always being dealt
    // -------------------------------------------------------------------

    @Test
    fun pinnedCardsAlwaysDealt() {
        val dealer = Dealer(java.util.Random(0))
        val pins = setOf("Q1", "Q3")
        val result = dealer.deal(pool, pins, emptyList(), 3)

        val dealtIds = result.map { it.athlete.id }.toSet()
        assertTrue("Pinned Q1 should be dealt", dealtIds.contains("Q1"))
        assertTrue("Pinned Q3 should be dealt", dealtIds.contains("Q3"))
    }

    @Test
    fun pinnedCardsComeFirst() {
        val dealer = Dealer(java.util.Random(0))
        val pins = setOf("Q3", "Q1")
        val result = dealer.deal(pool, pins, emptyList(), 4)

        // All pinned cards should appear before any non-pinned card.
        val firstNonPinnedIndex = result.indexOfFirst { it.athlete.id !in pins }
        if (firstNonPinnedIndex >= 0) {
            for (i in 0 until firstNonPinnedIndex) {
                assertTrue("Card $i should be pinned", result[i].athlete.id in pins)
            }
        }
    }

    @Test
    fun allPinsDealtWhenCountExceedsPins() {
        val dealer = Dealer(java.util.Random(0))
        val pins = setOf("Q1", "Q2", "Q3", "Q4", "Q5")
        val result = dealer.deal(pool, pins, emptyList(), 5)

        assertEquals(5, result.size)
        for (pin in pins) {
            assertTrue("Pinned $pin should be dealt", result.any { it.athlete.id == pin })
        }
    }

    @Test
    fun pinnedCardsWithWeights() {
        val dealer = Dealer(java.util.Random(0))
        val pins = setOf("Q2")
        val weights = listOf(Interest("soccer", InterestKind.SPORT, 5.0, 100))
        val result = dealer.deal(pool, pins, weights, 3)

        val dealtIds = result.map { it.athlete.id }.toSet()
        assertTrue("Pinned Q2 should be dealt with weights", dealtIds.contains("Q2"))
    }

    // -------------------------------------------------------------------
    // Wildcard count
    // -------------------------------------------------------------------

    @Test
    fun wildcardCountIsCorrect() {
        val dealer = Dealer(java.util.Random(0))
        val result = dealer.deal(pool, emptySet(), emptyList(), 3, wildcards = 2)

        val wildcardCount = result.count { it.wildcard }
        assertEquals("Should have 2 wildcards", 2, wildcardCount)
    }

    @Test
    fun wildcardCountWhenNotEnoughRemaining() {
        val dealer = Dealer(java.util.Random(0))
        // Request 5 cards with 4 wildcards, but only 5 athletes total.
        val result = dealer.deal(pool, emptySet(), emptyList(), 5, wildcards = 4)

        val wildcardCount = result.count { it.wildcard }
        assertTrue("Wildcards should be at most remaining cards", wildcardCount <= 5)
    }

    @Test
    fun zeroWildcards() {
        val dealer = Dealer(java.util.Random(0))
        val result = dealer.deal(pool, emptySet(), emptyList(), 3, wildcards = 0)

        assertTrue("No cards should be wildcards", result.none { it.wildcard })
    }

    // -------------------------------------------------------------------
    // No duplicates
    // -------------------------------------------------------------------

    @Test
    fun noDuplicateAthletes() {
        val dealer = Dealer(java.util.Random(0))
        val result = dealer.deal(pool, emptySet(), emptyList(), 5)

        val ids = result.map { it.athlete.id }
        assertEquals("Should have no duplicates", ids.size, ids.distinct().size)
    }

    @Test
    fun noDuplicateAthletesWithPins() {
        val dealer = Dealer(java.util.Random(0))
        val pins = setOf("Q1", "Q2")
        val result = dealer.deal(pool, pins, emptyList(), 4)

        val ids = result.map { it.athlete.id }
        assertEquals("Should have no duplicates with pins", ids.size, ids.distinct().size)
    }

    @Test
    fun noDuplicateAthletesWithWeights() {
        val dealer = Dealer(java.util.Random(0))
        val weights = listOf(Interest("soccer", InterestKind.SPORT, 5.0, 100))
        val result = dealer.deal(pool, emptySet(), weights, 4)

        val ids = result.map { it.athlete.id }
        assertEquals("Should have no duplicates with weights", ids.size, ids.distinct().size)
    }

    @Test
    fun noDuplicateAthletesWithPinsAndWeights() {
        val dealer = Dealer(java.util.Random(0))
        val pins = setOf("Q1", "Q3")
        val weights = listOf(Interest("soccer", InterestKind.SPORT, 5.0, 100))
        val result = dealer.deal(pool, pins, weights, 4)

        val ids = result.map { it.athlete.id }
        assertEquals("Should have no duplicates with pins and weights", ids.size, ids.distinct().size)
    }

    // -------------------------------------------------------------------
    // Random deal (no weights)
    // -------------------------------------------------------------------

    @Test
    fun randomDealReturnsCorrectCount() {
        val dealer = Dealer(java.util.Random(0))
        val result = dealer.deal(pool, emptySet(), emptyList(), 3)

        assertEquals("Should deal 3 cards", 3, result.size)
    }

    @Test
    fun randomDealRespectsPoolSize() {
        val dealer = Dealer(java.util.Random(0))
        val result = dealer.deal(pool, emptySet(), emptyList(), 10)

        assertEquals("Should not exceed pool size", 5, result.size)
    }

    // -------------------------------------------------------------------
    // Scored deal (with weights)
    // -------------------------------------------------------------------

    @Test
    fun scoredDealReturnsCorrectCount() {
        val dealer = Dealer(java.util.Random(0))
        val weights = listOf(Interest("soccer", InterestKind.SPORT, 5.0, 100))
        val result = dealer.deal(pool, emptySet(), weights, 3)

        assertEquals("Should deal 3 cards", 3, result.size)
    }

    @Test
    fun scoredDealWithWildcards() {
        val dealer = Dealer(java.util.Random(0))
        val weights = listOf(Interest("soccer", InterestKind.SPORT, 5.0, 100))
        val result = dealer.deal(pool, emptySet(), weights, 4, wildcards = 1)

        assertEquals("Should deal 4 cards", 4, result.size)
        val wildcardCount = result.count { it.wildcard }
        assertTrue("Should have at least 1 wildcard", wildcardCount >= 1)
    }

    // -------------------------------------------------------------------
    // DealtCard
    // -------------------------------------------------------------------

    @Test
    fun dealtCardEquality() {
        val a = DealtCard(athlete("Q1"), false)
        val b = DealtCard(athlete("Q1"), false)
        val c = DealtCard(athlete("Q1"), true)
        val d = DealtCard(athlete("Q2"), false)

        assertEquals(a, b)
        assertTrue("Different wildcard should not be equal", a != c)
        assertTrue("Different athlete should not be equal", a != d)
    }
}

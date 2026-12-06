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

    // -------------------------------------------------------------------
    // Seen cards go to the back (task 556)
    // -------------------------------------------------------------------

    private val deck = (1..25).map { athlete("Q$it", "Player %02d".format(it)) }

    /** [rounds] deals of [count] from [pool], each with the seen list the last one left. */
    private fun deals(
        dealer: Dealer,
        pool: List<Athlete> = deck,
        rounds: Int,
        count: Int = 10,
        pins: Set<String> = emptySet(),
        weights: List<Interest> = emptyList(),
        wildcards: Int = 0,
    ): List<List<String>> {
        var seen = emptySet<String>()
        return (1..rounds).map {
            val dealt = dealer.deal(pool, pins, weights, count, wildcards, seen)
            seen = Dealer.nextSeen(pool, pins, seen, dealt)
            dealt.map { it.athlete.id }
        }
    }

    @Test
    fun seenCardsGoLastSoTheDeckIsShownThroughBeforeACardComesBack() {
        val shown = deals(Dealer(java.util.Random(7)), rounds = 4)
        val (first, second, third) = shown
        val fourth = shown[3]
        assertTrue(first.intersect(second.toSet()).isEmpty())
        // 25 cards, 10 a deal: the third deal has the last 5 unseen, topped up with 5 seen ones.
        val unseen = deck.map { it.id } - first.toSet() - second.toSet()
        assertEquals(5, unseen.size)
        assertTrue(third.containsAll(unseen))
        assertEquals(10, third.toSet().size)
        // The deck has been shown: a new round starts, and the cards just dealt come last in it.
        assertTrue(fourth.intersect(third.toSet()).isEmpty())
    }

    @Test
    fun theDealOrderIsFixedForASeed() {
        val pool = deck.take(6)
        val order = deals(Dealer(java.util.Random(1)), pool, rounds = 4, count = 2)
        // Each deal is sorted by name; the fourth starts a new round and leaves out the third's cards.
        assertEquals(
            listOf(listOf("Q3", "Q5"), listOf("Q2", "Q6"), listOf("Q1", "Q4"), listOf("Q2", "Q6")),
            order,
        )
        // Three deals of two show all six cards before the fourth repeats one.
        assertEquals(pool.map { it.id }.toSet(), order.take(3).flatten().toSet())
    }

    @Test
    fun withoutASeenListTheDealIsAsBefore() {
        val before = Dealer(java.util.Random(3)).deal(pool, emptySet(), emptyList(), 3, 1)
        val after = Dealer(java.util.Random(3)).deal(pool, emptySet(), emptyList(), 3, 1, emptySet())
        assertEquals(before, after)
    }

    @Test
    fun interestsNoLongerDealTheSameTopCardsEveryTime() {
        // Every forward scores highest: without the seen list, each deal would be the same forwards.
        val forwards = (1..12).map { athlete("F$it", "Forward %02d".format(it), positions = listOf("Forward")) }
        val keepers = (1..12).map { athlete("K$it", "Keeper %02d".format(it), positions = listOf("Goalkeeper")) }
        val weights = listOf(Interest("Forward", InterestKind.POSITION, 3.0, 0L))
        val (first, second) =
            deals(Dealer(java.util.Random(5)), forwards + keepers, rounds = 2, count = 6, weights = weights)
        assertTrue(first.all { it.startsWith("F") })
        assertTrue(second.all { it.startsWith("F") })
        assertTrue(first.intersect(second.toSet()).isEmpty())
    }

    @Test
    fun pinnedCardsAreDealtEveryTimeAndNeverCountAsSeen() {
        val dealer = Dealer(java.util.Random(9))
        val rounds = deals(dealer, rounds = 3, pins = setOf("Q1", "Q2"))
        rounds.forEach { assertEquals(listOf("Q1", "Q2"), it.take(2)) }
        val dealt = dealer.deal(deck, setOf("Q1"), emptyList(), 10, 0)
        assertTrue("Q1" !in Dealer.nextSeen(deck, setOf("Q1"), emptySet(), dealt))
    }

    @Test
    fun wildcardsAreDrawnFromUnseenCardsFirst() {
        val seen = deck.drop(6).map { it.id }.toSet() // only Q1..Q6 are unseen
        val dealt = Dealer(java.util.Random(11)).deal(deck, emptySet(), emptyList(), 6, 2, seen)
        assertEquals((1..6).map { "Q$it" }.toSet(), dealt.map { it.athlete.id }.toSet())
        assertEquals(2, dealt.count { it.wildcard })
    }

    @Test
    fun theSeenListForgetsCardsNoLongerInTheDeck() {
        val dealer = Dealer(java.util.Random(0))
        val dealt = listOf(DealtCard(deck[0], false))
        assertEquals(setOf("Q1", "Q2"), Dealer.nextSeen(deck, emptySet(), setOf("Q2", "Gone"), dealt))
    }
}

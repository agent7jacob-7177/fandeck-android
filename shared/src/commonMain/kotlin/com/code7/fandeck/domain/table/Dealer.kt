package com.code7.fandeck.domain.table

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.user.Interest
import com.code7.fandeck.domain.JavaRandom
import com.code7.fandeck.domain.score
import com.code7.fandeck.domain.shuffleLikeJava

/** Score threshold for grouping close scores into tiers. */
private object Constants {
    const val SCORE_TIER_THRESHOLD = 0.1
}

/**
 * A dealt card on the table.
 *
 * @param athlete the athlete represented by this card.
 * @param wildcard true when this card was dealt as a wildcard.
 */
data class DealtCard(
    val athlete: Athlete,
    val wildcard: Boolean,
)

/**
 * The dealer that picks cards from a pool, respecting pins, weights, and wildcards.
 *
 * Pinned athletes are always dealt first. With no weights, the remaining cards
 * are chosen randomly. With weights, the top-scoring athletes are selected with
 * a random pick among close scores, followed by wildcard cards drawn at random
 * from the remaining pool.
 *
 * Cards already [seen][deal] in this round of the deck go to the back (task 556): every pick,
 * wildcards too, is made from the unseen cards first, and seen ones only fill what is left. So a
 * deck, the World Cup's 1,248 players or one team's squad, is shown through before a card comes
 * back. [nextSeen] keeps the round.
 *
 * @param random the source of randomness (for deterministic tests).
 */
class Dealer(
    private val random: JavaRandom = JavaRandom(),
) {
    /**
     * Deal cards from the reviewed pack.
     *
     * @param pool the reviewed pack athletes (only).
     * @param pins the [card keys][key] of the pinned cards, which and must always be dealt.
     * @param weights the interest weights used for scoring.
     * @param count the total number of cards to deal.
     * @param wildcards the number of wildcard cards to add from the remaining pool.
     * @param seen the card keys of the unpinned cards already dealt in this round of the deck; they are dealt only
     * when the unseen ones run out.
     * @return a list of [DealtCard] with pinned cards first, then scored or random picks.
     */
    fun deal(
        pool: List<Athlete>,
        pins: Set<String>,
        weights: List<Interest>,
        count: Int,
        wildcards: Int = 2,
        seen: Set<String> = emptySet(),
    ): List<DealtCard> {
        require(count >= 0) { "count must be non-negative" }
        require(wildcards >= 0) { "wildcards must be non-negative" }
        require(pool.isNotEmpty() || count == 0) { "pool must not be empty when count > 0" }

        val result = mutableListOf<DealtCard>()

        if (count == 0 || pool.isEmpty()) return result

        val pinnedCards = extractPinned(pool, pins)
        val remaining = pool.filter { it.key !in pinnedIds(pinnedCards) }

        if (remaining.isNotEmpty()) {
            val (stale, fresh) = remaining.partition { it.key in seen }
            val picked = pickNonWildcards(fresh, weights, count, pinnedCards, wildcards)
            val topUp = pickNonWildcards(stale, weights, count - picked.size, pinnedCards, wildcards)
            val wildcardCards = pickWildcards(fresh, pinnedCards, picked + topUp, wildcards)
            val staleWildcards = pickWildcards(stale, pinnedCards, picked + topUp, wildcards - wildcardCards.size)
            result.addAll(assemble(pinnedCards, picked + topUp, wildcardCards + staleWildcards))
        } else {
            result.addAll(pinnedCards.map { DealtCard(it, false) })
        }

        return result.take(count)
    }

    /** Extract pinned athletes from the pool. */
    private fun extractPinned(
        pool: List<Athlete>,
        pins: Set<String>,
    ): List<Athlete> = pool.filter { it.key in pins }

    /** Collect IDs of pinned athletes. */
    private fun pinnedIds(cards: List<Athlete>): Set<String> = cards.mapTo(mutableSetOf()) { it.key }

    /** Pick non-wildcard cards: random when no weights, scored otherwise. */
    private fun pickNonWildcards(
        remaining: List<Athlete>,
        weights: List<Interest>,
        count: Int,
        pinnedCards: List<Athlete>,
        wildcards: Int,
    ): List<Athlete> {
        val needed = (count - wildcards).coerceAtLeast(0) - pinnedCards.size
        if (needed <= 0 || remaining.isEmpty()) return emptyList()

        return if (weights.isEmpty()) {
            randomPick(remaining, needed)
        } else {
            scoredPick(remaining, weights, needed)
        }
    }

    /** Pick cards randomly from the remaining pool. */
    private fun randomPick(
        remaining: List<Athlete>,
        needed: Int,
    ): List<Athlete> {
        val shuffled = remaining.toMutableList()
        shuffled.shuffleLikeJava(random)
        return shuffled.take(needed.coerceAtMost(shuffled.size))
    }

    /** Pick top-scoring athletes with random among close scores. */
    private fun scoredPick(
        remaining: List<Athlete>,
        weights: List<Interest>,
        needed: Int,
    ): List<Athlete> {
        val scored =
            remaining.map { athlete ->
                athlete to score(athlete, weights).sumOf { it.weight }
            }
        val sorted =
            scored.sortedWith(
                compareByDescending<Pair<Athlete, Double>> { it.second }
                    .thenBy { it.first.name },
            )

        val tiers = buildTiers(sorted)
        return pickFromTiers(tiers, needed)
    }

    /** Group athletes into score tiers where close scores are within threshold. */
    private fun buildTiers(sorted: List<Pair<Athlete, Double>>): List<List<Athlete>> {
        if (sorted.isEmpty()) return emptyList()

        val tiers = mutableListOf<List<Athlete>>()
        var currentTier = mutableListOf(sorted.first().first)

        for (i in 1 until sorted.size) {
            val (athlete, athleteScore) = sorted[i]
            val prevScore = sorted[i - 1].second
            if (prevScore - athleteScore < Constants.SCORE_TIER_THRESHOLD) {
                currentTier.add(athlete)
            } else {
                tiers.add(currentTier)
                currentTier = mutableListOf(athlete)
            }
        }
        if (currentTier.isNotEmpty()) tiers.add(currentTier)
        return tiers
    }

    /** Pick athletes from tiers until we have enough. */
    private fun pickFromTiers(
        tiers: List<List<Athlete>>,
        needed: Int,
    ): List<Athlete> {
        val picked = mutableListOf<Athlete>()
        var pickedCount = 0

        for (tier in tiers) {
            if (pickedCount >= needed) break
            val shuffledTier = tier.toMutableList()
            shuffledTier.shuffleLikeJava(random)
            val actualTake =
                shuffledTier.size -
                    (pickedCount + shuffledTier.size - needed).coerceAtLeast(0)
            val take = actualTake.coerceIn(0, shuffledTier.size)
            picked.addAll(shuffledTier.take(take))
            pickedCount += take
        }
        return picked
    }

    /** Pick wildcard cards from the remaining pool. */
    private fun pickWildcards(
        remaining: List<Athlete>,
        pinnedCards: List<Athlete>,
        picked: List<Athlete>,
        wildcards: Int,
    ): List<Athlete> {
        val dealtIds = pinnedIds(pinnedCards) + picked.map { it.key }.toSet()
        val notDealt = remaining.filter { it.key !in dealtIds }

        if (wildcards <= 0 || notDealt.isEmpty()) return emptyList()

        val shuffled = notDealt.toMutableList()
        shuffled.shuffleLikeJava(random)
        return shuffled.take(wildcards.coerceAtMost(shuffled.size))
    }

    /** Assemble the final deal: pinned first, then scored/random, then wildcards. */
    private fun assemble(
        pinnedCards: List<Athlete>,
        picked: List<Athlete>,
        wildcardCards: List<Athlete>,
    ): List<DealtCard> {
        val result = pinnedCards.map { DealtCard(it, false) }.toMutableList()
        val scoredCards = picked.map { DealtCard(it, false) }
        val wildcardDealt = wildcardCards.map { DealtCard(it, true) }
        result.addAll(scoredCards.sortedBy { it.athlete.name })
        result.addAll(wildcardDealt.sortedBy { it.athlete.name })
        return result
    }

    companion object {
        /**
         * The seen list after [dealt] came from [pool] (task 556): the unpinned cards of [seen] still in
         * the deck, plus the ones just dealt. Once that covers the whole deck, a new round starts with
         * only the cards just dealt, so they come last in it too. Pinned cards are never in it.
         */
        fun nextSeen(
            pool: List<Athlete>,
            pins: Set<String>,
            seen: Set<String>,
            dealt: List<DealtCard>,
        ): Set<String> {
            val deck = pool.mapTo(mutableSetOf()) { it.key } - pins
            val justDealt = dealt.mapTo(mutableSetOf()) { it.athlete.key } intersect deck
            val shown = (seen intersect deck) + justDealt
            return if (shown.containsAll(deck)) justDealt else shown
        }
    }
}

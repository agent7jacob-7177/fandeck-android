package com.code7.fandeck.domain

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.SportConfig

/** A number a change is about: [scope] (a competition, or the club of a soccer number) and [key] (CARD_FEEL section 3). */
data class NumberChange(
    val scope: String,
    val key: String,
    val old: String?,
    val new: String,
)

/** Where a number is on the card. */
enum class NumberPlace { HERO, TILE }

/**
 * A number of the card that one or more changes touch. [rise] is how much it went up ("1"), or null
 * when it did not rise or is not a count. A number the card shows as a sum is marked when any
 * part of the sum changed.
 */
data class MarkedNumber(
    val place: NumberPlace,
    val index: Int,
    val label: String,
    val value: String,
    val rise: String?,
    val changes: List<NumberChange>,
)

/**
 * The numbers of [athlete]'s card that [changes] touch, found through the same rules that built
 * the numbers ([sportCardStats]): a change finds its number by scope and key, so the Wimbledon
 * titles mark "Grand Slam titles".
 */
fun markedSportNumbers(
    athlete: Athlete,
    sport: SportConfig?,
    changes: List<NumberChange>,
): List<MarkedNumber> {
    val built = build(athlete, sport) ?: return emptyList()
    val found = mutableListOf<MarkedNumber>()

    fun add(
        place: NumberPlace,
        index: Int,
        label: String,
        value: String,
        source: Source?,
    ) {
        val hits = source?.let { s -> changes.filter { it.key in s.keys && it.scope in s.blocks.map { b -> b.scope } } }
        if (!hits.isNullOrEmpty()) {
            found += MarkedNumber(place, index, label, value, riseOf(hits), hits)
        }
    }
    built.heroes.forEachIndexed { i, h -> add(NumberPlace.HERO, i, h.hero.label, h.hero.value, h.source) }
    built.tiles.forEachIndexed { i, t -> add(NumberPlace.TILE, i, t.label, t.value, t.source) }
    return found
}

/** The rise of [old] to [new] as the card writes a count ("1"), or null when it did not rise or is not a count. */
fun sportRise(
    old: String?,
    new: String,
): String? {
    val before = SportText.tenths(old)
    val after = SportText.tenths(new)
    return if (before != null && after != null && after > before) SportText.count(after - before) else null
}

internal fun riseOf(hits: List<NumberChange>): String? {
    var total = 0L
    for (hit in hits) {
        val before = SportText.tenths(hit.old)
        val after = SportText.tenths(hit.new)
        if (before == null || after == null || after < before) return null
        total += after - before
    }
    return if (total > 0) SportText.count(total) else null
}

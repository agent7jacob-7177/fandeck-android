package com.code7.fandeck.domain.table

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** A card as it is drawn: [rect] turned by [degrees] about its centre. */
data class TurnedRect(
    val rect: PlaceRect,
    val degrees: Float,
) {
    private val centreX = rect.left + rect.width * HALF
    private val centreY = rect.top + rect.height * HALF
    private val cos = cos(degrees * PI / HALF_TURN).toFloat()
    private val sin = sin(degrees * PI / HALF_TURN).toFloat()

    /** Whether the point ([x], [y]) lies on the turned card. */
    fun contains(
        x: Float,
        y: Float,
    ): Boolean {
        val dx = x - centreX
        val dy = y - centreY
        return abs(dx * cos + dy * sin) <= rect.width * HALF && abs(dy * cos - dx * sin) <= rect.height * HALF
    }

    /** Points spread evenly over the turned card. */
    internal fun samples(): List<Pair<Float, Float>> =
        (0 until SAMPLES_ACROSS).flatMap { column ->
            val u = ((column + HALF) / SAMPLES_ACROSS - HALF) * rect.width
            (0 until SAMPLES_DOWN).map { row ->
                val v = ((row + HALF) / SAMPLES_DOWN - HALF) * rect.height
                centreX + u * cos - v * sin to centreY + u * sin + v * cos
            }
        }

    internal companion object {
        const val SAMPLES_ACROSS = 16
        const val SAMPLES_DOWN = 22
        private const val HALF = 0.5f
        private const val HALF_TURN = 180.0
    }
}

/**
 * One card of a deal as laid out. A pin has [pinned] set, and [moved] when it lies where it was
 * dragged; a new card has the grid [place] it was dealt into.
 */
data class LaidCard(
    val box: TurnedRect,
    val pinned: Boolean,
    val moved: Boolean = false,
    val place: Int? = null,
)

/** The limits of [keepPinsInSight] (task 2565). */
object PinsInSight {
    /** The most of a moved pin's showing part that new cards may cover. */
    const val MAX_COVERED = 0.5f

    /** A moved pin showing less than this under the other pins is buried by its own pile: skipped. */
    const val MIN_SHOWING = 0.25f

    /** How much stricter than the two limits the rule is, so that its sample points can be trusted. */
    internal const val SAMPLING_MARGIN = 0.01f

    /** More places than this are given up one at a time only if no two do the job. */
    internal const val USUAL_MOST_GIVEN_UP = 2
}

/**
 * The [places] new cards can be dealt into with every moved pin still in sight (task 2565): new
 * cards together cover at most [PinsInSight.MAX_COVERED] of the part of a moved pin that shows from under
 * the pins drawn over it. Places are given up one at a time, the one whose card covers most of the
 * buried pins first; then any that turns out to be safe after all is taken back. Where that would
 * still cost more than two places, any two that do the job are given up instead. [layOut] gives the
 * whole deal, in draw order, for the places left; giving one up shifts the cards after it, so the
 * deal is laid out and judged again each time.
 */
fun keepPinsInSight(
    places: List<Int>,
    layOut: (List<Int>) -> List<LaidCard>,
): List<Int> {
    var open = places
    val givenUp = mutableListOf<Int>()
    while (true) {
        val worst = coveringMost(layOut(open)) ?: break
        givenUp += worst
        open = open - worst
    }
    // The last one given up was needed: only the earlier ones can have become safe.
    givenUp.dropLast(1).forEach { place ->
        val with = places.filter { it == place || it in open }
        if (coveringMost(layOut(with)) == null) open = with
    }
    if (places.size - open.size <= PinsInSight.USUAL_MOST_GIVEN_UP) return open
    return withoutTwo(places).firstOrNull { coveringMost(layOut(it)) == null } ?: open
}

/** [places] without each pair of them in turn. */
private fun withoutTwo(places: List<Int>): Sequence<List<Int>> =
    places.indices.asSequence().flatMap { first ->
        (first + 1 until places.size).asSequence().map { second ->
            places.filterIndexed { index, _ -> index != first && index != second }
        }
    }

/** The place whose new card covers most of the moved pins that are buried; null while none is. */
private fun coveringMost(cards: List<LaidCard>): Int? {
    val covered = buriedPins(cards).flatten()
    return cards
        .filter { !it.pinned && it.place != null }
        .map { card -> card.place to covered.count { (x, y) -> card.box.contains(x, y) } }
        .filter { it.second > 0 }
        .maxByOrNull { it.second }
        ?.first
}

/** For each moved pin that new cards cover too much of, the sample points they cover. */
private fun buriedPins(cards: List<LaidCard>): List<List<Pair<Float, Float>>> =
    cards.withIndex().filter { (_, card) -> card.moved }.mapNotNull { (index, pin) ->
        val above = cards.subList(index + 1, cards.size)
        val (pins, new) = above.partition { it.pinned }
        val samples = pin.box.samples()
        val showing = samples.filter { (x, y) -> pins.none { it.box.contains(x, y) } }
        val covered = showing.filter { (x, y) -> new.any { it.box.contains(x, y) } }
        covered.takeIf {
            showing.size >= samples.size * (PinsInSight.MIN_SHOWING - PinsInSight.SAMPLING_MARGIN) &&
                covered.size > showing.size * (PinsInSight.MAX_COVERED - PinsInSight.SAMPLING_MARGIN)
        }
    }

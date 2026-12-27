package com.code7.fandeck.ui.table

import kotlin.math.max
import kotlin.math.min

private object RoomSpec {
    /** The share of a card that must show, with a margin over the quarter it may never go under. */
    const val SHOWING = 0.3f

    /** The shares a card that has to move is offered, best first. */
    val WANTED = floatArrayOf(0.9f, 0.6f, SHOWING)

    /** The step between the spots a card is offered, in dp. */
    const val STEP = 8f

    /** Points across and down a card at which it is checked for being covered. */
    const val SAMPLES = 10
}

/** How a card came to lie where it does, first to keep its place first (task 2943). */
internal enum class Claim {
    /** Dragged on this window: it lies where the user put it, over or under whatever they chose. */
    DRAGGED_HERE,

    /** A pin moved by hand on another window, at its relative spot. */
    MOVED_PIN,

    /** Another card dragged on another window. */
    MOVED,

    /** A card nobody moved. */
    DEALT,
}

/**
 * A card as it would be drawn: its [box], its place in the drawing order [z] (higher lies on top),
 * and whether it was last arranged on this window ([here]).
 */
internal data class Lying(
    val box: CardBox,
    val z: Float,
    val claim: Claim,
    val here: Boolean,
)

/**
 * The window changed since cards were moved by hand, and what fitted the other one may now hide
 * cards here (task 2943). Cards take their places in the order of their [Claim]; one that would
 * leave itself or an earlier card showing less than [RoomSpec.SHOWING] goes to the nearest spot
 * where it does not, so pins keep their relative place as far as room allows and dealt cards make
 * room. An overlap the user made on this window stays. The result has a box for each card that has
 * to move, else null; nothing of it is saved.
 */
internal fun makeRoom(
    cards: List<Lying>,
    cardWidth: Float,
    area: TableArea,
): List<CardBox?> {
    val room = Room(cardWidth, area)
    val placed = mutableListOf<Lying>()
    val moves = MutableList<CardBox?>(cards.size) { null }
    cards.indices
        // Among equals, the card on top is settled first.
        .sortedWith(compareBy<Int> { cards[it].claim }.thenByDescending { cards[it].z }.thenByDescending { it })
        .forEach { index ->
            val card = cards[index]
            // Equal z draws in the list's order.
            val ranked = card.copy(z = card.z + index / (cards.size + 1f))
            val stays = card.claim == Claim.DRAGGED_HERE || room.fits(ranked, placed, RoomSpec.SHOWING, asMade = true)
            val taken = if (stays) ranked else room.nearest(ranked, placed)
            if (taken.box != card.box) moves[index] = taken.box
            placed += taken
        }
    return moves
}

private class Room(
    private val width: Float,
    private val area: TableArea,
) {
    private val height = width * TableSpec.CARD_ASPECT

    /**
     * The spot nearest to where [card] lies at which it and every card in [placed] still show; on a
     * table with no such spot, the one that hides the least.
     */
    fun nearest(
        card: Lying,
        placed: List<Lying>,
    ): Lying {
        val spots =
            steps(area.width - width)
                .flatMap { x -> steps(area.height - height).map { y -> x to y } }
                .map { (x, y) ->
                    val (inX, inY) = TableGeometry.keepInside(x, y, card.box.rotation, width, area)
                    card.copy(box = card.box.copy(x = inX, y = inY))
                }.sortedBy {
                    val dx = it.box.x - card.box.x
                    val dy = it.box.y - card.box.y
                    dx * dx + dy * dy
                }
        return RoomSpec.WANTED
            .asSequence()
            .mapNotNull { share -> spots.firstOrNull { fits(it, placed, share, asMade = false) } }
            .firstOrNull()
            ?: spots.maxByOrNull { showing(it, placed, asMade = false) }
            ?: card
    }

    /**
     * Whether [card] shows [share] of itself among [placed], and hides none of them beyond
     * [RoomSpec.SHOWING]. With [asMade], overlaps the user made on this window do not count.
     */
    fun fits(
        card: Lying,
        placed: List<Lying>,
        share: Float,
        asMade: Boolean,
    ): Boolean {
        if (showing(card, placed, asMade) < share) return false
        val all = placed + card
        return placed.all { under ->
            under.z > card.z ||
                !overlap(under.box, card.box) ||
                under.claim == Claim.DRAGGED_HERE ||
                showing(under, all, asMade) >= RoomSpec.SHOWING
        }
    }

    /** The share of [card] that no card of [others] drawn above it covers. */
    private fun showing(
        card: Lying,
        others: List<Lying>,
        asMade: Boolean,
    ): Float {
        val above =
            others.filter { it.z > card.z && overlap(it.box, card.box) && !(asMade && madeHere(it, card)) }
        if (above.isEmpty()) return 1f
        var free = 0
        for (across in 0 until RoomSpec.SAMPLES) {
            for (down in 0 until RoomSpec.SAMPLES) {
                val x = card.box.x + (across + HALF) * width / RoomSpec.SAMPLES
                val y = card.box.y + (down + HALF) * height / RoomSpec.SAMPLES
                if (above.none { covers(it.box, x, y) }) {
                    free++
                }
            }
        }
        return free.toFloat() / (RoomSpec.SAMPLES * RoomSpec.SAMPLES)
    }

    private fun covers(
        box: CardBox,
        x: Float,
        y: Float,
    ) = x - box.x in 0f..width && y - box.y in 0f..height

    private fun madeHere(
        first: Lying,
        second: Lying,
    ) = first.claim == Claim.DRAGGED_HERE || second.claim == Claim.DRAGGED_HERE || (first.here && second.here)

    private fun overlap(
        first: CardBox,
        second: CardBox,
    ) = max(first.x, second.x) < min(first.x, second.x) + width &&
        max(first.y, second.y) < min(first.y, second.y) + height

    /** Every [RoomSpec.STEP] from 0 to [last], and [last] itself. */
    private fun steps(last: Float): List<Float> =
        generateSequence(0f) { it + RoomSpec.STEP }.takeWhile { it < last }.toList() + max(last, 0f)

    private companion object {
        const val HALF = 0.5f
    }
}

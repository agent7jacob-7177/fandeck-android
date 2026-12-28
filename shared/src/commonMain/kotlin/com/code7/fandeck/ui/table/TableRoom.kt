package com.code7.fandeck.ui.table

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private object RoomSpec {
    /**
     * The least of a card that may show, on a table with no better spot: a margin over the quarter
     * it may never go under, for the samples' grid and the drift of a tilted phone.
     */
    const val LEAST = 0.35f

    /** A card stays where it lies while it and the cards under it show this much. */
    const val COMFORT = 0.5f

    /** The shares a card that has to move is offered, best first; the last is [COMFORT]. */
    val WANTED = floatArrayOf(0.9f, 0.6f, COMFORT)

    /** The step between the spots a card is offered, in dp. */
    const val STEP = 8f

    /** Points across and down a card at which it is checked for being covered. */
    const val SAMPLES = 10

    /** More than the samples can be off by, so a spot is ruled out by area alone only when certain. */
    const val SAMPLING = 0.1f

    /** Spots are looked through in rings this wide (dp), nearest first. */
    const val RING = 48f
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
 * leave itself or an earlier card showing less than [RoomSpec.COMFORT] goes to the nearest free
 * spot, so pins keep their relative place as far as room allows and dealt cards make room. Only
 * where the table has no such spot does a card show less, never under [RoomSpec.LEAST]. An overlap
 * the user made on this window stays. The result has a box for each card that has to move, else
 * null; nothing of it is saved.
 *
 * A card's share is measured as drawn, turned by its tilt, and also as a screen reader and the UI
 * dump count it: its flat box, less the upright bounds of the turned cards over it (task 2979).
 */
internal fun makeRoom(
    cards: List<Lying>,
    cardWidth: Float,
    area: TableArea,
): List<CardBox?> {
    val room = Room(cardWidth, area)
    val moves = MutableList<CardBox?>(cards.size) { null }
    inTurn(cards).forEach { (index, card) ->
        val box = room.settle(card)
        if (box != card.box) moves[index] = box
    }
    return moves
}

/**
 * Whether [makeRoom] would move no card. It only looks at the cards where they lie, which is quick
 * enough to do while the table is composed; the search for spots is not.
 */
internal fun allStay(
    cards: List<Lying>,
    cardWidth: Float,
    area: TableArea,
): Boolean {
    val room = Room(cardWidth, area)
    return inTurn(cards).all { (_, card) -> room.keeps(card) }
}

/** The cards with their place in the list, in the order they take their places. */
private fun inTurn(cards: List<Lying>): List<Pair<Int, Lying>> =
    cards.indices
        // Among equals, the card on top is settled first.
        .sortedWith(compareBy<Int> { cards[it].claim }.thenByDescending { cards[it].z }.thenByDescending { it })
        // Equal z draws in the list's order.
        .map { it to cards[it].copy(z = cards[it].z + it / (cards.size + 1f)) }

/** A card as it covers others: its middle, its tilt, and the upright bounds of the turned card. */
private class Shape(
    private val width: Float,
    private val height: Float,
    rotation: Float,
) {
    var x = 0f
        private set
    var y = 0f
        private set
    private val angle = rotation * Angles.RADIANS_PER_DEGREE
    val cos = cos(angle).toFloat()
    val sin = sin(angle).toFloat()
    val reachX = (width * abs(cos) + height * abs(sin)) / 2
    val reachY = (height * abs(cos) + width * abs(sin)) / 2

    /** Puts the card's top left corner at ([left], [top]). */
    fun moveTo(
        left: Float,
        top: Float,
    ) {
        x = left + width / 2
        y = top + height / 2
    }

    /** Whether the turned card covers the point. */
    fun covers(
        px: Float,
        py: Float,
    ): Boolean {
        val dx = px - x
        val dy = py - y
        return abs(dx * cos + dy * sin) <= width / 2 && abs(dy * cos - dx * sin) <= height / 2
    }

    /** Whether the upright bounds of the turned card hold the point. */
    fun boundsHold(
        px: Float,
        py: Float,
    ): Boolean = abs(px - x) <= reachX && abs(py - y) <= reachY

    fun near(other: Shape): Boolean =
        abs(x - other.x) < reachX + other.reachX && abs(y - other.y) < reachY + other.reachY

    /** The area of this card's flat box inside the upright bounds of [over]. */
    fun flatUnder(over: Shape): Float {
        val across = min(x + width / 2, over.x + over.reachX) - max(x - width / 2, over.x - over.reachX)
        val down = min(y + height / 2, over.y + over.reachY) - max(y - height / 2, over.y - over.reachY)
        return max(across, 0f) * max(down, 0f)
    }
}

/**
 * The sample points of a card still in sight, as offsets from the table's corner: turned with the
 * card and covered by turned cards, or, with [flat], in its flat box and covered by their bounds.
 */
private class Points(
    private val width: Float,
    private val height: Float,
    private val flat: Boolean,
) {
    private val xs = FloatArray(ALL)
    private val ys = FloatArray(ALL)
    var left = ALL
        private set

    /** All the points of a card at [shape], in sight again. */
    fun reset(shape: Shape): Points {
        for (i in 0 until ALL) {
            val dx = (i / RoomSpec.SAMPLES + HALF) * width / RoomSpec.SAMPLES - width / 2
            val dy = (i % RoomSpec.SAMPLES + HALF) * height / RoomSpec.SAMPLES - height / 2
            xs[i] = shape.x + if (flat) dx else dx * shape.cos - dy * shape.sin
            ys[i] = shape.y + if (flat) dy else dx * shape.sin + dy * shape.cos
        }
        left = ALL
        return this
    }

    /** How many of the points in sight [over] leaves in sight. */
    fun leftUnder(over: Shape): Int {
        var free = 0
        for (i in 0 until left) {
            if (!hidden(over, i)) free++
        }
        return free
    }

    fun cover(over: Shape) {
        var kept = 0
        for (i in 0 until left) {
            if (!hidden(over, i)) {
                xs[kept] = xs[i]
                ys[kept] = ys[i]
                kept++
            }
        }
        left = kept
    }

    private fun hidden(
        over: Shape,
        i: Int,
    ) = if (flat) over.boundsHold(xs[i], ys[i]) else over.covers(xs[i], ys[i])

    companion object {
        private const val HALF = 0.5f
        const val ALL = RoomSpec.SAMPLES * RoomSpec.SAMPLES
    }
}

/** A card that has its place, with what still shows of it: [drawn] turned, [flat] as the dump counts. */
private class Placed(
    val card: Lying,
    val shape: Shape,
    val drawn: Points,
    val flat: Points,
)

/** What a spot leaves in sight: [own] of the card, and [under], the least of any card it covers more of. */
private data class Fit(
    val own: Float,
    val under: Float,
) {
    val least get() = min(own, under)

    companion object {
        val NONE = Fit(0f, 0f)
    }
}

/** The best spots seen so far, each the first, so the nearest, of its kind. */
private class Spots {
    private val wanted = arrayOfNulls<Pair<Float, Float>>(RoomSpec.WANTED.size)
    private var enough: Pair<Float, Float>? = null
    private var best: Pair<Float, Float>? = null
    private var most = -1f

    /** The share a spot must show to be worth anything here. */
    val need get() = if (enough != null) RoomSpec.COMFORT else most

    val done get() = wanted[0] != null

    val chosen get() = wanted.firstNotNullOfOrNull { it } ?: enough ?: best

    fun offer(
        spot: Pair<Float, Float>,
        fit: Fit,
    ) {
        if (fit.under >= RoomSpec.COMFORT) {
            RoomSpec.WANTED.forEachIndexed { tier, share ->
                if (wanted[tier] == null && fit.own >= share) wanted[tier] = spot
            }
        }
        if (enough == null && fit.least >= RoomSpec.LEAST) enough = spot
        if (fit.least > most) {
            best = spot
            most = fit.least
        }
    }
}

private class Room(
    private val width: Float,
    private val area: TableArea,
) {
    private val height = width * TableSpec.CARD_ASPECT
    private val placed = mutableListOf<Placed>()
    private val drawn = Points(width, height, flat = false)
    private val flat = Points(width, height, flat = true)

    /** Gives [card] its place among the cards placed before it, and returns its box. */
    fun settle(card: Lying): CardBox {
        val shape = shapeOf(card.box)
        var box = card.box
        if (!fitsAsItLies(card, shape)) {
            val (x, y) = nearest(card, shape)
            box = card.box.copy(x = x, y = y)
            shape.moveTo(x, y)
        }
        place(card.copy(box = box), shape)
        return box
    }

    /** Places [card] where it lies, if it may stay there. */
    fun keeps(card: Lying): Boolean {
        val shape = shapeOf(card.box)
        if (!fitsAsItLies(card, shape)) return false
        place(card, shape)
        return true
    }

    private fun shapeOf(box: CardBox) = Shape(width, height, box.rotation).also { it.moveTo(box.x, box.y) }

    private fun fitsAsItLies(
        card: Lying,
        shape: Shape,
    ) = card.claim == Claim.DRAGGED_HERE || fit(card, shape, asMade = true, need = 0f).least >= RoomSpec.COMFORT

    private fun place(
        card: Lying,
        shape: Shape,
    ) {
        val own = listOf(Points(width, height, flat = false), Points(width, height, flat = true))
        own.forEach { it.reset(shape) }
        placed.forEach { other ->
            if (!shape.near(other.shape)) return@forEach
            if (other.card.z > card.z) {
                own.forEach { it.cover(other.shape) }
            } else {
                other.drawn.cover(shape)
                other.flat.cover(shape)
            }
        }
        placed += Placed(card, shape, own.first(), own.last())
    }

    /**
     * The corner nearest to where [card] lies at which it shows the most of the shares wanted; on a
     * table with none, where it lies or the nearest spot that shows [RoomSpec.LEAST], else the one
     * that hides the least. Moves [shape] about as it looks.
     */
    private fun nearest(
        card: Lying,
        shape: Shape,
    ): Pair<Float, Float> {
        val (fromX, fromY) = card.box.x to card.box.y
        // Kept on the table, each axis on its own.
        val turn = card.box.rotation
        val xs = steps(area.width - width).map { TableGeometry.keepInside(it, 0f, turn, width, area).first }
        val ys = steps(area.height - height).map { TableGeometry.keepInside(0f, it, turn, width, area).second }
        val found = Spots()

        fun look(
            x: Float,
            y: Float,
        ) {
            shape.moveTo(x, y)
            found.offer(x to y, fit(card, shape, asMade = false, need = found.need))
        }
        look(fromX, fromY)
        var inner = 0f
        val farthest = (area.width + area.height).let { it * it }
        while (!found.done && inner < farthest) {
            val radius = sqrt(inner) + RoomSpec.RING
            val outer = radius * radius
            for ((x, y) in ring(xs, ys, card.box, inner, outer)) {
                look(x, y)
                if (found.done) break
            }
            inner = outer
        }
        return found.chosen ?: (fromX to fromY)
    }

    /**
     * What [card] at [shape] shows, and leaves of the cards under it. With [asMade], overlaps the
     * user made on this window do not count. A card the user dragged here may be covered. A spot
     * that cannot show [need] of the card is [Fit.NONE] without a closer look.
     */
    private fun fit(
        card: Lying,
        shape: Shape,
        asMade: Boolean,
        need: Float,
    ): Fit {
        val over = (1 - need + RoomSpec.SAMPLING) * width * height
        val counted = placed.filter { shape.near(it.shape) && !(asMade && madeHere(it.card, card)) }
        val (above, below) = counted.partition { it.card.z > card.z }
        val hopeless = above.any { shape.flatUnder(it.shape) > over }
        drawn.reset(shape)
        flat.reset(shape)
        if (hopeless || !cover(above, need)) return Fit.NONE
        val under =
            below
                .filter { it.card.claim != Claim.DRAGGED_HERE }
                .minOfOrNull { left(it, shape) } ?: 1f
        return Fit(min(drawn.left, flat.left).toFloat() / Points.ALL, under)
    }

    /** Lays [above] on the card looked at; false once it cannot show [need] of itself. */
    private fun cover(
        above: List<Placed>,
        need: Float,
    ): Boolean =
        above.all { other ->
            flat.cover(other.shape)
            drawn.cover(other.shape)
            flat.left >= need * Points.ALL
        }

    /** The share of [other] left with [over] on it; all of it where [over] hides no more. */
    private fun left(
        other: Placed,
        over: Shape,
    ): Float {
        val turned = other.drawn.leftUnder(over)
        val upright = other.flat.leftUnder(over)
        if (turned == other.drawn.left && upright == other.flat.left) return 1f
        return min(turned, upright).toFloat() / Points.ALL
    }

    private fun madeHere(
        first: Lying,
        second: Lying,
    ) = first.claim == Claim.DRAGGED_HERE || second.claim == Claim.DRAGGED_HERE || (first.here && second.here)
}

/** Every [RoomSpec.STEP] from 0 to [last], and [last] itself. */
private fun steps(last: Float): List<Float> =
    generateSequence(0f) { it + RoomSpec.STEP }.takeWhile { it < last }.toList() + max(last, 0f)

/**
 * The corners of [xs] and [ys] whose squared distance from [box] is from [from] to under [until],
 * nearest first.
 */
private fun ring(
    xs: List<Float>,
    ys: List<Float>,
    box: CardBox,
    from: Float,
    until: Float,
): List<Pair<Float, Float>> =
    xs
        .flatMap { x ->
            val across = (x - box.x) * (x - box.x)
            if (across >= until) {
                emptyList()
            } else {
                ys.map { y -> across + (y - box.y) * (y - box.y) to (x to y) }
            }
        }.filter { (away, _) -> away >= from && away < until }
        .sortedBy { it.first }
        .map { it.second }

package com.code7.fandeck.ui.table

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.TableSpot
import com.code7.fandeck.domain.table.LaidCard
import com.code7.fandeck.domain.table.PlaceRect
import com.code7.fandeck.domain.table.TurnedRect
import com.code7.fandeck.domain.table.evenSlots
import com.code7.fandeck.domain.table.freePlaces
import com.code7.fandeck.domain.table.keepPinsInSight
import com.code7.fandeck.domain.table.key

/** The table as the screen last measured it (dp): where the next deal looks for free places. */
data class TableWindow(
    val width: Float,
    val height: Float,
    val bottom: Float = TableSpec.DECK_STRIP,
    val fontScale: Float = 1f,
) {
    /** The table laid out for a deal of [limit] places. */
    internal fun area(limit: Int): TableArea =
        TableArea(width, height, TableGeometry.columns(width, height, limit, fontScale, bottom), bottom)
}

/**
 * What the next start needs to deal on the table as it was, before the screen has measured it
 * (task 2565): its size, the band at the bottom while a deal's note lay there ([noteBottom]), and
 * the [limit] of a deal on it.
 */
internal data class MeasuredTable(
    val width: Float,
    val height: Float,
    val fontScale: Float,
    val noteBottom: Float,
    val limit: Int,
) {
    fun encode(): String = listOf(width, height, fontScale, noteBottom, limit).joinToString(",")

    /**
     * Whether this was measured on the window [guess] was made from: the same width and text size,
     * so not turned or resized since, and a height a bar or banner can explain.
     */
    fun fits(guess: TableWindow): Boolean =
        width == guess.width &&
            fontScale == guess.fontScale &&
            height in guess.height * MIN_HEIGHT_SHARE..guess.height + HEIGHT_SLACK

    companion object {
        private const val MIN_HEIGHT_SHARE = 0.7f
        private const val HEIGHT_SLACK = 80f
        private const val FIELDS = 5

        /** The table [encode] wrote; null for nothing, or anything else. */
        fun decode(text: String?): MeasuredTable? {
            val fields = text?.split(',')?.mapNotNull { it.toFloatOrNull() }
            if (fields?.size != FIELDS) return null
            val (width, height, fontScale) = fields
            val (noteBottom, limit) = fields.takeLast(2)
            return MeasuredTable(width, height, fontScale, noteBottom, limit.toInt())
        }
    }
}

/**
 * How a deal uses its grid places while pinned cards lie where they were moved (task 2517).
 *
 * [open] are the places, as indices into `evenSlots(limit, columns)`, for the cards that need one:
 * first the pins in [unplaced] (never moved, with no usable slot), then [newCards] new cards.
 * [givenUp] are the places left empty because a card there would bury a moved pin (task 2565).
 * [leftOut] are the never-moved pins past the limit, which are not dealt. A moved pin needs no
 * place and is never left out.
 */
internal data class PlacePlan(
    val open: List<Int>,
    val unplaced: Set<String>,
    val newCards: Int,
    val leftOut: Set<String>,
    val givenUp: List<Int> = emptyList(),
)

/**
 * The plan for a deal of [limit] places on [window] with [pins] on the table, in deal order. A pin
 * never moved keeps the place of its saved slot. A moved pin hides what it lies on, and every place
 * it leaves free takes a new card; there are never fewer new cards than [limit] less the pins,
 * except that no card is dealt where it would bury a moved pin ([keepPinsInSight]). That is judged
 * on the cards as they will be drawn, so [seed] is the deal's: it sets each card's tilt and jitter.
 * A pin that already lies on the table keeps its tilt instead, from [tilts] (degrees, by card key).
 */
internal fun placePlan(
    limit: Int,
    window: TableWindow,
    pins: List<Pin>,
    seed: Long = 0L,
    tilts: Map<String, Float> = emptyMap(),
): PlacePlan {
    val area = window.area(limit)
    val cells = evenSlots(limit, area.columns)
    val places = cells.map { TableGeometry.placeRect(it, limit, area) }
    val (moved, still) = pins.partition { it.spot != null }
    val dealt = still.take(limit)
    val held = mutableMapOf<Pair<Int, Int>, String>()
    val rows = TableGeometry.rows(limit, area)
    dealt.forEach { pin ->
        val slot = pin.slot?.takeIf { it >= 0 && it / area.columns < rows } ?: return@forEach
        val cell = slot % area.columns to slot / area.columns
        if (cell !in held) held[cell] = pin.key
    }
    val unplaced = dealt.map { it.key }.toSet() - held.values.toSet()
    val covers =
        moved.map { TableGeometry.spotRect(checkNotNull(it.spot), limit, area) } +
            held.keys.map { TableGeometry.placeRect(it, limit, area) }
    val open =
        freePlaces(
            places,
            covers,
            atLeast = (limit - pins.size).coerceAtLeast(0) + unplaced.size,
            atMost = limit - held.size,
            candidates = cells.indices.filter { cells[it] !in held },
        )
    val leftOut = still.drop(limit).map { it.key }.toSet()
    val onTable = pins.filter { it.key !in leftOut }
    // The places for pins never moved without a slot come first, and are never given up.
    val forPins = open.take(unplaced.size)
    val inSight =
        forPins +
            keepPinsInSight(open.drop(unplaced.size)) { new ->
                laidOut(Drawing(limit, area, seed, tilts), onTable, unplaced, forPins + new)
            }
    return PlacePlan(inSight, unplaced, inSight.size - unplaced.size, leftOut, open - inSight.toSet())
}

/** What the table draws a deal of [limit] places with. */
private data class Drawing(
    val limit: Int,
    val area: TableArea,
    val seed: Long,
    val tilts: Map<String, Float>,
)

/** The deal of [pins] and new cards in the [open] places, where the table will draw each card. */
private fun laidOut(
    drawing: Drawing,
    pins: List<Pin>,
    unplaced: Set<String>,
    open: List<Int>,
): List<LaidCard> {
    val (limit, area, seed) = drawing
    val places = open.iterator()
    val pinCards =
        pins.map { pin ->
            val place = if (pin.key in unplaced) places.next() else null
            val slot = pin.slot.takeIf { pin.spot == null && place == null }
            standIn(pin.key, pinned = true, slot = slot, place = place, offGrid = pin.spot)
        }
    val newCards = places.asSequence().map { standIn("new $it", pinned = false, place = it) }
    val cards = pinCards + newCards
    val width = TableGeometry.cardWidth(limit, area)
    // Only the tilt of these counts: a box off the grid never holds a card to its place.
    val resting = drawing.tilts.mapValues { CardBox(0f, 0f, it.value, column = -1, row = -1) }
    return cards.zip(TableGeometry.boxes(cards, seed, area, resting, limit, limit)).map { (card, box) ->
        LaidCard(
            TurnedRect(PlaceRect(box.x, box.y, width, width * TableSpec.CARD_ASPECT), box.rotation),
            card.pinned,
            moved = card.offGrid != null,
            place = card.place,
        )
    }
}

/** A card that only takes up room: [TableGeometry.boxes] reads nothing of its athlete but the key. */
private fun standIn(
    key: String,
    pinned: Boolean,
    slot: Int? = null,
    place: Int? = null,
    offGrid: TableSpot? = null,
) = TableCardUi(
    Athlete(id = key, name = key, sport = Sports.SOCCER, reviewed = true),
    wildcard = false,
    pinned = pinned,
    badge = null,
    slot = slot,
    place = place,
    offGrid = offGrid,
)

/** Where a card moved to [spot] lies on [area], laid out for [count] places. */
internal fun TableGeometry.spotRect(
    spot: TableSpot,
    count: Int,
    area: TableArea,
): PlaceRect {
    val width = cardWidth(count, area)
    val (x, y) = fromSpot(spot, 0f, width, area)
    return PlaceRect(x, y, width, width * TableSpec.CARD_ASPECT)
}

package com.code7.fandeck.ui.table

import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.TableSpot
import com.code7.fandeck.domain.table.PlaceRect
import com.code7.fandeck.domain.table.evenSlots
import com.code7.fandeck.domain.table.freePlaces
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
 * How a deal uses its grid places while pinned cards lie where they were moved (task 2517).
 *
 * [open] are the places, as indices into `evenSlots(limit, columns)`, for the cards that need one:
 * first the pins in [unplaced] (never moved, with no usable slot), then [newCards] new cards.
 * [leftOut] are the never-moved pins past the limit, which are not dealt. A moved pin needs no
 * place and is never left out.
 */
internal data class PlacePlan(
    val open: List<Int>,
    val unplaced: Set<String>,
    val newCards: Int,
    val leftOut: Set<String>,
)

/**
 * The plan for a deal of [limit] places on [window] with [pins] on the table, in deal order. A pin
 * never moved keeps the place of its saved slot. A moved pin hides what it lies on, and every place
 * it leaves free takes a new card; there are never fewer new cards than [limit] less the pins.
 */
internal fun placePlan(
    limit: Int,
    window: TableWindow,
    pins: List<Pin>,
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
    return PlacePlan(open, unplaced, open.size - unplaced.size, still.drop(limit).map { it.key }.toSet())
}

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

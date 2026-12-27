package com.code7.fandeck.ui.table

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

private object SpreadSpec {
    /** The share of a card another may lie over before a moved pin counts as covered. */
    const val COVERED_SHARE = 0.15f

    /** The felt kept between two spread cards, in dp. */
    const val GAP = 4f
}

/**
 * Pins moved on a larger table lie closer together on a small one and hide each other's names
 * (task 2882). If a moved pin among [cards] is covered, or covers another card, this is a box for
 * every card: each takes the cell, of a grid over the table, nearest to where it lay, so the
 * arrangement stays roughly as it was. Where the cards do not all fit side by side, the rows
 * overlap evenly. Null when nothing is covered. Only what is drawn changes, never a saved spot.
 * [boxes] are the deal's boxes, in the order of [cards].
 */
internal fun spreadCovered(
    cards: List<TableCardUi>,
    boxes: List<CardBox>,
    cardWidth: Float,
    area: TableArea,
): List<CardBox>? {
    val moved = cards.map { card -> card.pinned && card.spot != null }
    val lying =
        cards.zip(boxes).map { (card, box) ->
            val spot = card.spot.takeIf { card.pinned } ?: return@map box
            val (x, y) = TableGeometry.fromSpot(spot, box.rotation, cardWidth, area)
            box.copy(x = x, y = y)
        }
    val cardHeight = cardWidth * TableSpec.CARD_ASPECT
    if (!anyCovered(lying, moved, cardWidth, cardHeight)) return null

    val usable = area.height - TableSpec.TOP_CLEAR - area.bottom
    val columns = max(1, (area.width / (cardWidth + SpreadSpec.GAP)).toInt())
    val rows = max(max(1, (usable / cardHeight).toInt()), ceil(lying.size / columns.toFloat()).toInt())
    val columnWidth = area.width / columns
    val rowPitch = if (rows > 1) (usable - cardHeight) / (rows - 1) else 0f
    val top = TableSpec.TOP_CLEAR + if (rows > 1) 0f else (usable - cardHeight) / 2
    val cells =
        (0 until rows).flatMap { row ->
            (0 until columns).map { column ->
                column * columnWidth + (columnWidth - cardWidth) / 2 to top + row * rowPitch
            }
        }
    // The closest pairs of a card and a cell are settled first.
    val pairs =
        lying.indices
            .flatMap { card -> cells.indices.map { cell -> card to cell } }
            .sortedBy { (card, cell) ->
                val dx = lying[card].x - cells[cell].first
                val dy = lying[card].y - cells[cell].second
                dx * dx + dy * dy
            }
    val given = mutableMapOf<Int, Int>()
    val taken = mutableSetOf<Int>()
    pairs.forEach { (card, cell) ->
        if (card !in given && cell !in taken) {
            given[card] = cell
            taken += cell
        }
    }
    return lying.mapIndexed { index, box ->
        val (x, y) = cells[given.getValue(index)]
        box.copy(x = x, y = y, rotation = 0f)
    }
}

private fun anyCovered(
    boxes: List<CardBox>,
    moved: List<Boolean>,
    width: Float,
    height: Float,
): Boolean =
    boxes.indices.any { first ->
        (first + 1 until boxes.size).any { second ->
            val across = width - (max(boxes[first].x, boxes[second].x) - min(boxes[first].x, boxes[second].x))
            val down = height - (max(boxes[first].y, boxes[second].y) - min(boxes[first].y, boxes[second].y))
            (moved[first] || moved[second]) &&
                across > 0f &&
                down > 0f &&
                across * down > SpreadSpec.COVERED_SHARE * width * height
        }
    }

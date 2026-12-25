package com.code7.fandeck.domain.table

import com.code7.fandeck.domain.JavaRandom

/** Layout constants: bars clear (dp); 14% overlap; jitter (dp) and tilt (deg). */
private object L {
    const val TOP_BAR_DP = 56f
    const val OVERLAP_MARGIN = 1.14f
    const val MAX_JITTER = 12f
    const val MAX_ROTATION = 8f
    const val Z_COLUMN_MULT = 100
}

/**
 * A single card placement on the table layout grid.
 *
 * @param index position in the returned list (0-based).
 * @param column column index (0-based, within the current column count).
 * @param row row index within the column (0-based).
 * @param x horizontal offset in dp from the column origin.
 * @param y vertical offset in dp from the row origin.
 * @param rotation tilt angle in degrees, clamped to [-8, 8].
 * @param z depth layer (0 = back, higher = front).
 */
data class CardPlacement(
    val index: Int,
    val column: Int,
    val row: Int,
    val x: Float,
    val y: Float,
    val rotation: Float,
    val z: Int,
)

/**
 * The grid the table is laid out on.
 *
 * @param columns the number of columns; the screen picks it from the window (task 419): 4 on
 * typical phones, 3 on narrow ones or with large text, more on tablets.
 */
data class LayoutConfig(
    val columns: Int = DEFAULT_COLUMNS,
) {
    init {
        require(columns > 0) { "columns must be positive" }
    }

    companion object {
        const val DEFAULT_COLUMNS = 3

        /** The deck strip at the bottom of the table, in dp, which `layoutTable` keeps clear by default. */
        const val DECK_STRIP = 66f
    }
}

/**
 * Layout a set of cards onto a grid-based table with jitter and tilt.
 *
 * @param count number of cards to place.
 * @param width total layout width in dp.
 * @param height total layout height in dp.
 * @param seed deterministic seed for the pseudo-random jitter/rotation.
 * @param pinnedSlots map from card index to (column, row) to force placement.
 * @param bottomClear the band at the bottom kept clear, in dp: the deck strip (66 dp) by default,
 * more when a note lies above the deck (task 426), so no card lies under it.
 * @param places the number of grid places that sets the slot height: [count], unless the table
 * holds more or fewer cards than it has places (task 2518).
 * @return a list of [CardPlacement] sorted by z (back to front), then column, then row.
 *
 * The layout uses a column-based grid:
 * - [LayoutConfig.columns] columns (3 by default; the table screen passes its own).
 * - Top bar and the bottom band ([bottomClear], at least the 66 dp deck strip) are kept clear.
 * - Each slot gets +/-12 dp jitter in x/y and +/-8 deg tilt.
 * - Overlap between cards stays under 14 % of card height.
 * - Pinned slots are respected exactly.
 */
fun layoutTable(
    count: Int,
    width: Float,
    height: Float,
    seed: Long = 0L,
    pinnedSlots: Map<Int, Pair<Int, Int>> = emptyMap(),
    config: LayoutConfig = LayoutConfig(),
    bottomClear: Float = LayoutConfig.DECK_STRIP,
    places: Int = count,
): List<CardPlacement> {
    require(count >= 0) { "count must be non-negative" }
    require(bottomClear >= 0) { "bottomClear must not be negative" }
    require(width > 0) { "width must be positive" }
    require(height > 0) { "height must be positive" }

    val columnCount = config.columns
    val usableHeight = height - L.TOP_BAR_DP - bottomClear
    val cardHeight = computeCardHeight(places, columnCount, usableHeight)
    val slotHeight = cardHeight * L.OVERLAP_MARGIN

    val grid = buildGrid(count, columnCount, pinnedSlots)
    val placements = generatePlacements(grid, width, columnCount, slotHeight, seed)

    return placements.sortedBy { it.z }
}

/** Compute the height allocated per card. */
private fun computeCardHeight(
    count: Int,
    columnCount: Int,
    usableHeight: Float,
): Float {
    val cardsPerColumn = if (count > 0) (count + columnCount - 1) / columnCount else 0
    if (cardsPerColumn <= 0) return usableHeight
    // slotHeight * cardsPerColumn <= usableHeight → cardHeight * L.OVERLAP_MARGIN * cardsPerColumn <= usableHeight
    return usableHeight / (cardsPerColumn * L.OVERLAP_MARGIN)
}

/**
 * Build the column-row grid and assign card indices. Pinned cards take their slots; the others
 * fill the [evenSlots] left over, in deal order.
 */
private fun buildGrid(
    count: Int,
    columnCount: Int,
    pinnedSlots: Map<Int, Pair<Int, Int>>,
): MutableMap<Pair<Int, Int>, MutableList<Int>> {
    val grid = mutableMapOf<Pair<Int, Int>, MutableList<Int>>()

    // Assign pinned slots first
    for ((cardIdx, slot) in pinnedSlots) {
        if (cardIdx < count) {
            val (col, row) = slot
            if (col in 0 until columnCount && row >= 0) {
                grid.getOrPut(col to row) { mutableListOf() }.add(cardIdx)
            }
        }
    }

    // Never share a slot with a pinned card (agent07 review fix). The even slots left over always
    // number at least the unpinned cards; rows below them are only a safety net.
    val placed = grid.values.flatten().toSet()
    val rows = (count + columnCount - 1) / columnCount
    val below =
        generateSequence(rows) { it + 1 }.flatMap { row ->
            (0 until columnCount).asSequence().map { col -> col to row }
        }
    val free = (evenSlots(count, columnCount).asSequence() + below).filter { it !in grid }.iterator()
    for (cardIdx in 0 until count) {
        if (cardIdx !in placed) grid.getOrPut(free.next()) { mutableListOf() }.add(cardIdx)
    }

    return grid
}

/**
 * [count] slots filled row by row, as evenly as the rows allow, as in `main.html` screen 1: ten
 * cards on three columns lie 3, 3, 2, 2, never 3, 3, 3 and a lone card. A row that is not full
 * spreads its cards across the table (two of three take the outer columns), which leaves its gap
 * in the middle, where a card put down from the overlay lands. On four columns, the short rows
 * leave their gap on alternate sides.
 */
internal fun evenSlots(
    count: Int,
    columnCount: Int,
): List<Pair<Int, Int>> {
    if (count <= 0) return emptyList()
    val rows = (count + columnCount - 1) / columnCount
    val base = count / rows
    val extra = count % rows
    return (0 until rows).flatMap { row ->
        val inRow = base + if (row < extra) 1 else 0
        // An uneven spread (three of four) is mirrored on every other row, so the short rows'
        // gaps do not line up into one empty column (task 419).
        val columns = spread(inRow, columnCount)
        val mirror = row % 2 == 0 && columns != columns.map { columnCount - 1 - it }.reversed()
        (if (mirror) columns.map { columnCount - 1 - it }.sorted() else columns).map { col -> col to row }
    }
}

/** [k] columns of [columnCount], spread from the left edge to the right one; a single card sits in the middle. */
private fun spread(
    k: Int,
    columnCount: Int,
): List<Int> =
    when {
        k >= columnCount -> (0 until columnCount).toList()
        k == 1 -> listOf((columnCount - 1) / 2)
        else -> (0 until k).map { j -> kotlin.math.round(j * (columnCount - 1) / (k - 1f)).toInt() }
    }

/** Generate [CardPlacement] objects with jitter and rotation. */
private fun generatePlacements(
    grid: MutableMap<Pair<Int, Int>, MutableList<Int>>,
    width: Float,
    columnCount: Int,
    slotHeight: Float,
    seed: Long,
): List<CardPlacement> {
    val rng = JavaRandom(seed)
    val placements = mutableListOf<CardPlacement>()

    for ((cardIdx, placement) in grid.entries
        .flatMap { (slot, indices) ->
            indices.map { idx -> idx to slot }
        }.sortedBy { it.first }) {
        val (col, row) = placement
        val baseX = col * (width / columnCount)
        val baseY = L.TOP_BAR_DP + row * slotHeight

        val jitterX = rng.nextFloat() * L.MAX_JITTER * 2 - L.MAX_JITTER
        // Row 0 never jitters upward, so cards stay clear of the top bar (agent07 review fix).
        val jitterY =
            (rng.nextFloat() * L.MAX_JITTER * 2 - L.MAX_JITTER).let {
                if (row ==
                    0
                ) {
                    kotlin.math.abs(it)
                } else {
                    it
                }
            }
        val rotation =
            (rng.nextFloat() * L.MAX_ROTATION * 2 - L.MAX_ROTATION)
                .coerceIn(-L.MAX_ROTATION, L.MAX_ROTATION)

        placements.add(
            CardPlacement(
                index = cardIdx,
                column = col,
                row = row,
                x = baseX + jitterX,
                y = baseY + jitterY,
                rotation = rotation,
                z = col * L.Z_COLUMN_MULT + row,
            ),
        )
    }

    return placements
}

/**
 * The app window in dp, as Android's `Configuration` gives it (`screenWidthDp`, `screenHeightDp`,
 * `smallestScreenWidthDp`, `fontScale`): the first deal's guess before the table is measured.
 */
data class WindowDp(
    val widthDp: Int,
    val heightDp: Int,
    val smallestWidthDp: Int,
    val fontScale: Float,
)

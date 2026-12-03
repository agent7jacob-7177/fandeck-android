package com.code7.fandeck.domain.table

/** Layout constants: 3 columns on phones, 4 on tablets; bars clear (dp); 14% overlap; jitter (dp) and tilt (deg). */
private object L {
    const val MOBILE_COLUMNS = 3
    const val TABLET_COLUMNS = 4
    const val TOP_BAR_DP = 56f
    const val BOTTOM_STRIP_DP = 66f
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
 * The number of columns used for the table layout.
 *
 * @param tablet true when the device width is large enough for 4 columns.
 */
data class LayoutConfig(
    val tablet: Boolean = false,
)

/**
 * Layout a set of cards onto a grid-based table with jitter and tilt.
 *
 * @param count number of cards to place.
 * @param width total layout width in dp.
 * @param height total layout height in dp.
 * @param seed deterministic seed for the pseudo-random jitter/rotation.
 * @param pinnedSlots map from card index to (column, row) to force placement.
 * @return a list of [CardPlacement] sorted by z (back to front), then column, then row.
 *
 * The layout uses a column-based grid:
 * - Mobile: 3 columns, Tablet: 4 columns.
 * - Top bar and bottom deck strip (66 dp) are kept clear.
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
): List<CardPlacement> {
    require(count >= 0) { "count must be non-negative" }
    require(width > 0) { "width must be positive" }
    require(height > 0) { "height must be positive" }

    val columnCount = if (config.tablet) L.TABLET_COLUMNS else L.MOBILE_COLUMNS
    val usableHeight = height - L.TOP_BAR_DP - L.BOTTOM_STRIP_DP
    val cardHeight = computeCardHeight(count, columnCount, usableHeight)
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

/** Build the column-row grid and assign card indices. */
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

    // Fill remaining cards into the grid in round-robin fashion
    val nextRow = mutableMapOf<Int, Int>()
    for (col in 0 until columnCount) {
        nextRow[col] = 0
    }

    var cardIdx = 0
    while (cardIdx < count) {
        if (cardIdx in pinnedSlots.keys) {
            cardIdx++
            continue
        }
        val targetCol = findLeastLoadedColumn(grid, nextRow, columnCount)
        var row = nextRow.getValue(targetCol)
        // Never share a slot with a pinned card (agent07 review fix).
        while (grid.containsKey(targetCol to row)) row++
        grid.getOrPut(targetCol to row) { mutableListOf() }.add(cardIdx)
        nextRow[targetCol] = row + 1
        cardIdx++
    }

    return grid
}

/** Find the column with the fewest assigned cards. */
@Suppress("UNUSED_PARAMETER")
private fun findLeastLoadedColumn(
    grid: MutableMap<Pair<Int, Int>, MutableList<Int>>,
    nextRow: MutableMap<Int, Int>,
    columnCount: Int,
): Int {
    val counts = IntArray(columnCount)
    for ((slot, indices) in grid) {
        val col = slot.first
        counts[col] += indices.size
    }
    var minCol = 0
    var minCount = counts[0]
    for (col in 1 until columnCount) {
        if (counts[col] < minCount) {
            minCount = counts[col]
            minCol = col
        }
    }
    return minCol
}

/** Generate [CardPlacement] objects with jitter and rotation. */
private fun generatePlacements(
    grid: MutableMap<Pair<Int, Int>, MutableList<Int>>,
    width: Float,
    columnCount: Int,
    slotHeight: Float,
    seed: Long,
): List<CardPlacement> {
    val rng = java.util.Random(seed)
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

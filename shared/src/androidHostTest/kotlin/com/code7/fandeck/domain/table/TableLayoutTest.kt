package com.code7.fandeck.domain.table

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TableLayoutTest {
    private companion object {
        private const val WIDTH = 1080f
        private const val HEIGHT = 1920f
        private const val TOP_BAR = 56f
        private const val BOTTOM_STRIP = 66f
        private const val CARD_WIDTH_RATIO = 0.9f
        private const val OVERLAP_MARGIN = 1.14f
        private const val MAX_OVERLAP_RATIO = 0.15f
        private const val MAX_JITTER_DP = 12f

        /** Replicate the card height computation from [layoutTable]. */
        fun computeActualCardHeight(
            count: Int,
            columnCount: Int,
            height: Float,
        ): Float {
            val usableHeight = height - TOP_BAR - BOTTOM_STRIP
            val cardsPerColumn = if (count > 0) (count + columnCount - 1) / columnCount else 0
            if (cardsPerColumn <= 0) return usableHeight
            // Ensure slotHeight * cardsPerColumn <= usableHeight
            return usableHeight / (cardsPerColumn * OVERLAP_MARGIN)
        }
    }

    // -------------------------------------------------------------------
    // Determinism
    // -------------------------------------------------------------------

    @Test
    fun layoutIsDeterministicPerSeed() {
        val a = layoutTable(20, WIDTH, HEIGHT, seed = 42L)
        val b = layoutTable(20, WIDTH, HEIGHT, seed = 42L)
        assertEquals(a, b)
    }

    @Test
    fun differentSeedsProduceDifferentLayouts() {
        val a = layoutTable(20, WIDTH, HEIGHT, seed = 1L)
        val b = layoutTable(20, WIDTH, HEIGHT, seed = 2L)
        // Verify at least one placement differs by checking rotation (jitter-dependent)
        val rotationsA = a.map { it.rotation }
        val rotationsB = b.map { it.rotation }
        assertTrue(
            "Different seeds should produce different layouts",
            rotationsA != rotationsB,
        )
    }

    // -------------------------------------------------------------------
    // Zero / edge cases
    // -------------------------------------------------------------------

    @Test
    fun emptyLayoutReturnsEmptyList() {
        val result = layoutTable(0, WIDTH, HEIGHT, seed = 0L)
        assertTrue("Empty count should produce empty list", result.isEmpty())
    }

    @Test
    fun singleCardLayout() {
        val result = layoutTable(1, WIDTH, HEIGHT, seed = 0L)
        assertEquals(1, result.size)
        assertEquals(0, result[0].index)
        // A lone card lies in the middle of the first row.
        assertEquals(1, result[0].column)
        assertEquals(0, result[0].row)
    }

    // -------------------------------------------------------------------
    // Slot clearance (top bar and bottom strip)
    // -------------------------------------------------------------------

    @Test
    fun noCardOverlapsTopBar() {
        val result = layoutTable(30, WIDTH, HEIGHT, seed = 0L)
        for (card in result) {
            assertTrue(
                "Card ${card.index} at y=${card.y} overlaps top bar ($TOP_BAR dp)",
                card.y >= TOP_BAR - MAX_JITTER_DP,
            )
        }
    }

    @Test
    fun noCardOverlapsBottomStrip() {
        val result = layoutTable(30, WIDTH, HEIGHT, seed = 0L)
        val maxY = HEIGHT - BOTTOM_STRIP + MAX_JITTER_DP
        for (card in result) {
            val cardBottom = card.y + computeActualCardHeight(30, 3, HEIGHT)
            assertTrue(
                "Card ${card.index} bottom $cardBottom overlaps bottom strip ($HEIGHT - $BOTTOM_STRIP = $maxY)",
                cardBottom <= maxY,
            )
        }
    }

    // -------------------------------------------------------------------
    // Pinned slots
    // -------------------------------------------------------------------

    @Test
    fun pinnedSlotKeepsColumn() {
        val result =
            layoutTable(
                count = 6,
                width = WIDTH,
                height = HEIGHT,
                seed = 0L,
                pinnedSlots = mapOf(0 to (2 to 3)),
            )
        val pinnedCard = result.find { it.index == 0 }
        assertEquals("Pinned card 0 should be in column 2", 2, pinnedCard!!.column)
        assertEquals("Pinned card 0 should be in row 3", 3, pinnedCard.row)
    }

    @Test
    fun pinnedSlotKeepsRow() {
        val result =
            layoutTable(
                count = 6,
                width = WIDTH,
                height = HEIGHT,
                seed = 0L,
                pinnedSlots = mapOf(1 to (1 to 5)),
            )
        val pinnedCard = result.find { it.index == 1 }
        assertEquals("Pinned card 1 should be in row 5", 5, pinnedCard!!.row)
    }

    @Test
    fun pinnedSlotOutsideColumnsIsIgnored() {
        val result =
            layoutTable(
                count = 3,
                width = WIDTH,
                height = HEIGHT,
                seed = 0L,
                pinnedSlots = mapOf(0 to (99 to 0)),
            )
        // Card 0 should not have column 99
        for (card in result) {
            assertTrue("No card should have column 99", card.column != 99)
        }
    }

    // -------------------------------------------------------------------
    // Overlap bound
    // -------------------------------------------------------------------

    @Test
    fun overlapStaysUnder14PercentOfCardHeight() {
        val result = layoutTable(30, WIDTH, HEIGHT, seed = 0L)
        val cardHeight = computeActualCardHeight(30, 3, HEIGHT)

        for (i in result.indices) {
            for (j in i + 1 until result.size) {
                val a = result[i]
                val b = result[j]
                val cardWidth = (WIDTH / 3) * CARD_WIDTH_RATIO
                // Check horizontal overlap
                val aLeft = a.x
                val aRight = a.x + cardWidth
                val bLeft = b.x
                val bRight = b.x + cardWidth
                val hOverlap = maxOf(0f, minOf(aRight, bRight) - maxOf(aLeft, bLeft))

                // Check vertical overlap
                val aBottom = a.y + cardHeight
                val bBottom = b.y + cardHeight
                val vOverlap = maxOf(0f, minOf(aBottom, bBottom) - maxOf(a.y, b.y))

                if (hOverlap > 0f && vOverlap > 0f) {
                    val overlapArea = hOverlap * vOverlap
                    val totalArea = cardWidth * cardHeight
                    assertTrue(
                        "Overlap between cards ${a.index} and ${b.index} exceeds 14%: " +
                            "$overlapArea / $totalArea = ${overlapArea / totalArea}",
                        overlapArea / totalArea <= MAX_OVERLAP_RATIO,
                    )
                }
            }
        }
    }

    // -------------------------------------------------------------------
    // Rotation bounds
    // -------------------------------------------------------------------

    @Test
    fun rotationClampedTo8Degrees() {
        val result = layoutTable(30, WIDTH, HEIGHT, seed = 0L)
        for (card in result) {
            assertTrue(
                "Card ${card.index} rotation ${card.rotation} exceeds ±8°",
                card.rotation >= -8f && card.rotation <= 8f,
            )
        }
    }

    // -------------------------------------------------------------------
    // Column count
    // -------------------------------------------------------------------

    @Test
    fun mobileLayoutHas3Columns() {
        val result = layoutTable(30, WIDTH, HEIGHT, seed = 0L, config = LayoutConfig(columns = 3))
        for (card in result) {
            assertTrue("Mobile card ${card.index} should be in 0..2 columns", card.column in 0..2)
        }
    }

    @Test
    fun tabletLayoutHas4Columns() {
        val result = layoutTable(40, WIDTH, HEIGHT, seed = 0L, config = LayoutConfig(columns = 4))
        for (card in result) {
            assertTrue("Tablet card ${card.index} should be in 0..3 columns", card.column in 0..3)
        }
    }

    // -------------------------------------------------------------------
    // Jitter range
    // -------------------------------------------------------------------

    @Test
    fun jitterXWithin12Dp() {
        val result = layoutTable(30, WIDTH, HEIGHT, seed = 0L)
        for (card in result) {
            val colWidth = WIDTH / 3
            val baseX = card.column * colWidth
            val jitterX = card.x - baseX
            assertTrue(
                "Card ${card.index} jitterX $jitterX exceeds ±12 dp",
                jitterX >= -MAX_JITTER_DP && jitterX <= MAX_JITTER_DP,
            )
        }
    }

    @Test
    fun jitterYWithin12Dp() {
        val result = layoutTable(30, WIDTH, HEIGHT, seed = 0L)
        val cardHeight = computeActualCardHeight(30, 3, HEIGHT)
        val slotHeight = cardHeight * OVERLAP_MARGIN
        for (card in result) {
            val baseY = TOP_BAR + card.row * slotHeight
            val jitterY = card.y - baseY
            assertTrue(
                "Card ${card.index} jitterY $jitterY exceeds ±12 dp",
                jitterY >= -MAX_JITTER_DP && jitterY <= MAX_JITTER_DP,
            )
        }
    }

    // -------------------------------------------------------------------
    // Determinism with pinned slots
    // -------------------------------------------------------------------

    @Test
    fun pinnedSlotsDeterministic() {
        val a =
            layoutTable(
                count = 10,
                width = WIDTH,
                height = HEIGHT,
                seed = 99L,
                pinnedSlots = mapOf(0 to (1 to 2), 5 to (2 to 0)),
            )
        val b =
            layoutTable(
                count = 10,
                width = WIDTH,
                height = HEIGHT,
                seed = 99L,
                pinnedSlots = mapOf(0 to (1 to 2), 5 to (2 to 0)),
            )
        assertEquals(a, b)
    }

    // -------------------------------------------------------------------
    // All indices present
    // -------------------------------------------------------------------

    @Test
    fun allCardIndicesPresent() {
        val count = 25
        val result = layoutTable(count, WIDTH, HEIGHT, seed = 0L)
        val indices = result.map { it.index }.toSet()
        for (i in 0 until count) {
            assertTrue("Card index $i should be present", indices.contains(i))
        }
    }

    // -------------------------------------------------------------------
    // CardPlacement equality
    // -------------------------------------------------------------------

    @Test
    fun cardPlacementEquality() {
        val a = CardPlacement(0, 1, 2, 100f, 200f, 5f, 102)
        val b = CardPlacement(0, 1, 2, 100f, 200f, 5f, 102)
        val c = CardPlacement(0, 1, 2, 101f, 200f, 5f, 102)
        assertEquals(a, b)
        assertTrue("Different x should not be equal", a != c)
    }

    // -------------------------------------------------------------------
    // LayoutConfig
    // -------------------------------------------------------------------

    @Test
    fun layoutConfigDefaults() {
        assertEquals(3, LayoutConfig().columns)
    }

    @Test(expected = IllegalArgumentException::class)
    fun layoutConfigNeedsAColumn() {
        LayoutConfig(columns = 0)
    }

    @Test
    fun fourColumnPhoneRowsFillEvenly() {
        // Task 419: ten cards on four columns lie 4, 3, 3, with each short row missing an inner column.
        assertEquals(listOf(4, 3, 3), rowCounts(10, columns = 4))
        assertEquals(listOf(0 to 1, 2 to 1, 3 to 1), evenSlots(10, 4).filter { it.second == 1 })
        // ...and the next short row leaves its gap on the other side, so no column runs empty.
        assertEquals(listOf(0 to 2, 1 to 2, 3 to 2), evenSlots(10, 4).filter { it.second == 2 })
        val six = layoutTable(16, WIDTH, HEIGHT, seed = 1L, config = LayoutConfig(columns = 6))
        assertTrue(six.all { it.column in 0..5 })
    }

    @Test
    fun pinnedSlotIsNeverShared() {
        val placements = layoutTable(9, 360f, 800f, seed = 7L, pinnedSlots = mapOf(4 to (0 to 0)))
        val slots = placements.map { it.column to it.row }
        assertEquals(slots.size, slots.toSet().size)
        assertEquals(0 to 0, placements.single { it.index == 4 }.let { it.column to it.row })
    }

    @Test
    fun firstRowStaysBelowTopBar() {
        for (seed in 0L until 50L) {
            layoutTable(10, 360f, 800f, seed = seed).filter { it.row == 0 }.forEach { assertTrue(it.y >= 56f) }
        }
    }

    // -------------------------------------------------------------------
    // Even rows (agent07, T11 review): no lone card on the last row
    // -------------------------------------------------------------------

    private fun rowCounts(
        count: Int,
        columns: Int = 3,
    ): List<Int> =
        layoutTable(count, WIDTH, HEIGHT, seed = 1L, config = LayoutConfig(columns))
            .groupingBy { it.row }
            .eachCount()
            .toSortedMap()
            .values
            .toList()

    @Test
    fun rowsFillAsEvenlyAsTheyCan() {
        assertEquals(listOf(3, 3, 2, 2), rowCounts(10))
        assertEquals(listOf(3, 3, 3, 2), rowCounts(11))
        assertEquals(listOf(3, 3, 3), rowCounts(9))
        assertEquals(listOf(4, 4, 4, 4), rowCounts(16, columns = 4))
        assertEquals(listOf(4, 3, 3), rowCounts(10, columns = 4))
    }

    @Test
    fun aRowThatIsNotFullLeavesItsGapInTheMiddle() {
        // As in main.html screen 1: rows three and four hold the outer columns.
        assertEquals(
            listOf(0 to 0, 1 to 0, 2 to 0, 0 to 1, 1 to 1, 2 to 1, 0 to 2, 2 to 2, 0 to 3, 2 to 3),
            evenSlots(10, 3),
        )
        assertEquals(listOf(0 to 0, 3 to 0), evenSlots(2, 4))
        assertEquals(emptyList<Pair<Int, Int>>(), evenSlots(0, 3))
    }

    @Test
    fun cardsFillTheEvenSlotsThatPinnedCardsLeave() {
        // The pinned card takes the middle of row 2, which the even layout leaves free.
        val placements = layoutTable(10, WIDTH, HEIGHT, seed = 1L, pinnedSlots = mapOf(3 to (1 to 2)))
        val slots = placements.map { it.column to it.row }
        assertEquals(slots.size, slots.toSet().size)
        assertEquals(1 to 2, placements.single { it.index == 3 }.let { it.column to it.row })
        assertTrue(placements.all { it.row <= 3 })
    }

    /** Task 426: a note over the deck widens the band kept clear at the bottom; the rows shrink to fit above it. */
    @Test
    fun aWiderBottomBandKeepsEveryRowAboveIt() {
        val count = 10
        val columns = 4
        val bottomClear = 200f
        val placements =
            layoutTable(count, 320f, 640f, seed = 7L, config = LayoutConfig(columns), bottomClear = bottomClear)
        val rows = (count + columns - 1) / columns
        val slot = (640f - TOP_BAR - bottomClear) / rows
        val cardHeight = slot / OVERLAP_MARGIN
        placements.forEach {
            assertTrue(
                "row ${it.row} ends at ${it.y + cardHeight}",
                it.y + cardHeight <= 640f - bottomClear + MAX_JITTER_DP,
            )
        }
        assertEquals(
            layoutTable(count, 320f, 640f, seed = 7L, config = LayoutConfig(columns)),
            layoutTable(
                count,
                320f,
                640f,
                seed = 7L,
                config = LayoutConfig(columns),
                bottomClear = LayoutConfig.DECK_STRIP,
            ),
        )
    }
}

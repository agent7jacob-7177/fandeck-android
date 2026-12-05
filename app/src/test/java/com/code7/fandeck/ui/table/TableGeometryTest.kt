package com.code7.fandeck.ui.table

import com.code7.fandeck.domain.table.LayoutConfig
import com.code7.fandeck.domain.table.layoutTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class TableGeometryTest {
    private val phone = TableArea(width = 411f, height = 891f, columns = 4)
    private val tablet = TableArea(width = 800f, height = 1280f, columns = 4)
    private val landscape = TableArea(width = 1280f, height = 776f, columns = 6)

    @Test
    fun `cards fit their column and the space between the bars`() {
        val width = TableGeometry.cardWidth(10, phone)
        assertTrue(width <= phone.width / 4 - 12f)
        val height = width * TableSpec.CARD_ASPECT
        val boxes = TableGeometry.boxes(TableSamples.cards(), 1L, phone, emptyMap())
        assertEquals(10, boxes.size)
        boxes.forEach {
            assertTrue(it.y >= TableSpec.TOP_CLEAR)
            assertTrue(it.y + height <= phone.height - TableSpec.DECK_STRIP + TableSpec.JITTER)
            assertTrue(it.x >= 0f && it.x + width <= phone.width)
        }
        assertEquals(4, TableGeometry.boxes(TableSamples.cards(16), 1L, tablet, emptyMap()).maxOf { it.column } + 1)
    }

    @Test
    fun `a pinned card goes back to its saved slot`() {
        val cards =
            TableSamples.cards(pinned = setOf("Q1")).let { list ->
                listOf(list[0].copy(slot = 7)) + list.drop(1)
            }
        repeat(5) { seed ->
            val box = TableGeometry.boxes(cards, seed.toLong(), phone, emptyMap()).first()
            assertEquals(7, TableGeometry.slot(box, phone))
        }
    }

    @Test
    fun `a saved slot past the last row is dropped`() {
        val cards =
            TableSamples
                .cards(
                    count = 3,
                    pinned = setOf("Q1"),
                ).let { listOf(it[0].copy(slot = 40)) + it.drop(1) }
        val box = TableGeometry.boxes(cards, 1L, phone, emptyMap()).first()
        assertEquals(0, box.row)
    }

    @Test
    fun `a pinned card that rested on the table keeps its exact spot, an unpinned one does not`() {
        val kept = CardBox(x = 33f, y = 444f, rotation = 3f, column = 0, row = 3)
        val cards = TableSamples.cards(pinned = setOf("Q1"))
        assertEquals(kept, TableGeometry.boxes(cards, 9L, phone, mapOf("Q1" to kept)).first())
        val unpinned = TableSamples.cards()
        assertTrue(TableGeometry.boxes(unpinned, 9L, phone, mapOf("Q1" to kept)).first() != kept)
    }

    @Test
    fun `cards that stayed do not fly and the rest are staggered in deal order`() {
        val cards = TableSamples.cards(count = 4)
        assertEquals(
            mapOf("Q1" to 0, "Q3" to 1, "Q4" to 2),
            TableGeometry.flightOrder(cards, setOf("Q2"), animate = true),
        )
        assertEquals(emptyMap<String, Int>(), TableGeometry.flightOrder(cards, emptySet(), animate = false))
    }

    @Test
    fun `the deal keyframes`() {
        assertEquals(180f, TableGeometry.flipAngle(0f))
        assertEquals(180f, TableGeometry.flipAngle(0.55f))
        assertEquals(0f, TableGeometry.flipAngle(1f))
        assertEquals(1.05f, TableGeometry.scale(0f), 1e-4f)
        assertEquals(1.04f, TableGeometry.scale(0.85f), 1e-4f)
        assertEquals(1f, TableGeometry.scale(1f), 1e-4f)
    }

    @Test
    fun `nothing to place on an empty or zero-sized table`() {
        assertTrue(TableGeometry.boxes(emptyList(), 1L, phone, emptyMap()).isEmpty())
        assertTrue(TableGeometry.boxes(TableSamples.cards(), 1L, phone.copy(height = 0f), emptyMap()).isEmpty())
    }

    @Test
    fun `a card put down goes into the free slot nearest the middle, and nothing else moves`() {
        val dealt = TableGeometry.boxes(TableSamples.cards(10), 3L, phone, emptyMap())
        val taken = dealt.map { it.column to it.row }.toSet()
        val extras =
            TableSamples.athletes
                .drop(
                    10,
                ).take(2)
                .map { TableCardUi(it, false, false, null, null, landings = 1) }

        val landed = TableGeometry.landingBoxes(dealt, extras, 3L, phone)
        assertEquals(2, landed.size)
        val slots = landed.map { it.column to it.row }
        assertTrue(slots.none { it in taken })
        assertEquals(2, slots.toSet().size)
        // 3 rows of 4: the free slot nearest the middle comes first.
        val middle = 1.5f to 1f
        val distances =
            slots.map { (c, r) -> (c - middle.first) * (c - middle.first) + (r - middle.second) * (r - middle.second) }
        assertTrue(distances[0] <= distances[1])
        landed.forEach {
            assertTrue(it.y >= TableSpec.TOP_CLEAR)
            assertTrue(it.rotation in -8f..8f)
        }
        assertEquals(dealt, TableGeometry.boxes(TableSamples.cards(10), 3L, phone, emptyMap()))
        assertTrue(TableGeometry.landingBoxes(dealt, emptyList(), 3L, phone).isEmpty())
    }

    @Test
    fun `a free slot prefers a pinned card's saved slot, and goes below a full grid`() {
        val taken = setOf(0 to 0, 1 to 0, 2 to 0, 0 to 1, 2 to 1)
        assertEquals(1 to 1, TableGeometry.freeSlot(null, taken, rows = 2, columns = 3))
        assertEquals(1 to 1, TableGeometry.freeSlot(0, taken, rows = 2, columns = 3)) // saved slot is taken
        assertEquals(1 to 1, TableGeometry.freeSlot(9, taken, rows = 2, columns = 3)) // past the last row
        assertEquals(2 to 2, TableGeometry.freeSlot(8, taken, rows = 3, columns = 3))
        val full = taken + (1 to 1)
        assertEquals(1 to 2, TableGeometry.freeSlot(null, full, rows = 2, columns = 3))
        assertEquals(1 to 3, TableGeometry.freeSlot(null, full + (1 to 2), rows = 2, columns = 3))
    }

    @Test
    fun `the landing keyframes`() {
        assertEquals(1.04f, LandingKeyframes.landScale(0f), 1e-4f)
        assertEquals(0.97f, LandingKeyframes.landScale(0.25f), 1e-4f)
        assertEquals(1.01f, LandingKeyframes.landScale(0.55f), 1e-4f)
        assertEquals(1f, LandingKeyframes.landScale(1f), 1e-4f)
        assertEquals(0f, LandingKeyframes.landAlpha(0f), 1e-4f)
        assertEquals(1f, LandingKeyframes.landAlpha(0.25f), 1e-4f)
        assertEquals(0f, LandingKeyframes.glow(0f), 1e-4f)
        assertEquals(1f, LandingKeyframes.glow(0.3f), 1e-4f)
        assertEquals(0.45f, LandingKeyframes.glow(1f), 1e-4f)
    }

    @Test
    fun `a dragged card is kept on the table, clear of the top bar and the deck (task 421)`() {
        val width = 90f
        val height = width * TableSpec.CARD_ASPECT
        val area = phone.copy(bottom = 120f)
        assertEquals(30f to 300f, TableGeometry.keepInside(30f, 300f, 0f, width, area))
        assertEquals(0f to TableSpec.TOP_CLEAR, TableGeometry.keepInside(-500f, -500f, 0f, width, area))
        val (x, y) = TableGeometry.keepInside(5_000f, 5_000f, 0f, width, area)
        assertEquals(area.width - width, x, 0.01f)
        assertEquals(area.height - 120f - height, y, 0.01f)
        // A tilted card's corners stay inside too.
        val (tx, ty) = TableGeometry.keepInside(-500f, -500f, 8f, width, area)
        val (halfWidth, halfHeight) = turnedHalfSize(width, height, 8f)
        assertEquals(halfWidth, tx + width / 2, 0.01f)
        assertEquals(TableSpec.TOP_CLEAR + halfHeight, ty + height / 2, 0.01f)
        // A table smaller than the card: it is centred, not thrown.
        val tiny = TableArea(width = 50f, height = 100f, columns = 3)
        assertEquals(25f - width / 2, TableGeometry.keepInside(0f, 0f, 0f, width, tiny).first, 0.01f)
    }

    @Test
    fun `tilted cards stay inside the side edges`() {
        // The CI emulator's width, and a wide phone where cards fill their columns.
        val areas = listOf(TableArea(320f, 568f, columns = 3), phone, TableArea(360f, 700f, columns = 4), landscape)
        areas.forEach { area ->
            (0L until 40L).forEach { seed ->
                val width = TableGeometry.cardWidth(10, area)
                val height = width * TableSpec.CARD_ASPECT
                TableGeometry.boxes(TableSamples.cards(), seed, area, emptyMap()).forEach { box ->
                    val angle = Math.toRadians(box.rotation.toDouble())
                    val half = width / 2 * cos(angle) + height / 2 * abs(sin(angle))
                    val center = box.x + width / 2
                    assertTrue("seed $seed: $box", center - half >= -EDGE && center + half <= area.width + EDGE)
                }
            }
        }
    }

    @Test
    fun `cards stop growing on tablets`() {
        val big = TableArea(width = 1280f, height = 1800f, columns = 4)
        assertEquals(TableSpec.MAX_CARD_WIDTH, TableGeometry.cardWidth(16, big), 1e-3f)
        // A table narrower than a tilted card keeps it centred.
        assertEquals(0f, TableGeometry.insideEdges(30f, 8f, 100f, TableArea(100f, 400f, columns = 4)), 1e-3f)
    }

    @Test
    fun `phones lay out four columns, narrow phones and large text three (task 419)`() {
        assertEquals(4, TableGeometry.columns(411f, 820f, 10))
        assertEquals(4, TableGeometry.columns(360f, 700f, 10))
        assertEquals(3, TableGeometry.columns(320f, 500f, 10))
        assertEquals(3, TableGeometry.columns(411f, 820f, 10, fontScale = 1.3f))
        assertEquals(3, TableGeometry.columns(360f, 700f, 10, fontScale = 1.15f))
        assertEquals(4, TableGeometry.columns(411f, 820f, 10, fontScale = 0.85f))
        // Every phone card stays at least the readable minimum.
        listOf(336f, 360f, 411f, 480f).forEach { width ->
            val area = TableArea(width, 800f, TableGeometry.columns(width, 800f, 10))
            assertTrue("$width", TableGeometry.cardWidth(10, area) >= TableSpec.MIN_CARD_WIDTH)
        }
    }

    @Test
    fun `tablets size the grid from the window, not a phone constant (review 338)`() {
        // The review's 2560x1600 tablet: four columns would leave small cards and wide gaps.
        val columns = TableGeometry.columns(landscape.width, landscape.height, 16)
        assertTrue(columns > 4)
        val wide = TableGeometry.cardWidth(16, landscape.copy(columns = columns))
        assertTrue(wide > TableGeometry.cardWidth(16, landscape.copy(columns = 4)) * 1.2f)
        // Portrait: four columns already fill the width with big cards.
        val portrait = TableGeometry.columns(tablet.width, tablet.height, 16)
        assertEquals(4, portrait)
        assertTrue(TableGeometry.cardWidth(16, tablet) > 160f)
    }

    @Test
    fun `width-bound rows close up in the middle of the table, height-bound ones do not move`() {
        val boxes = TableGeometry.boxes(TableSamples.cards(), 1L, phone, emptyMap())
        val height = TableGeometry.cardWidth(10, phone) * TableSpec.CARD_ASPECT
        val tops =
            boxes
                .groupBy { it.row }
                .toSortedMap()
                .values
                .map { row -> row.minOf { it.y } }
        // Rows are about 1.3 card heights apart (give or take two jitters), not a third of the table.
        tops.zipWithNext().forEach { (a, b) -> assertEquals(height * TableSpec.ROW_PITCH, b - a, 2 * TableSpec.JITTER) }
        // The block is centred: as much felt above the first row as below the last.
        val above = tops.first() - TableSpec.TOP_CLEAR
        val below = phone.height - TableSpec.DECK_STRIP - (boxes.maxOf { it.y } + height)
        assertEquals(above, below, 3 * TableSpec.JITTER)
        // The CI emulator's 320dp table is height-bound: rows keep the slots layoutTable gives them.
        val narrow = TableArea(320f, 568f, columns = 3)
        val placements =
            layoutTable(
                10,
                320f,
                568f,
                1L,
                config =
                    com.code7.fandeck.domain.table
                        .LayoutConfig(3),
            ).associateBy { it.index }
        TableGeometry.boxes(TableSamples.cards(), 1L, narrow, emptyMap()).forEachIndexed { i, box ->
            assertEquals(placements.getValue(i).y, box.y, 1e-3f)
        }
    }

    private companion object {
        const val EDGE = 0.01
    }
}

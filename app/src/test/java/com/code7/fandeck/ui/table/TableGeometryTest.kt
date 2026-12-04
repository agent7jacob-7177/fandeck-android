package com.code7.fandeck.ui.table

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class TableGeometryTest {
    private val phone = TableArea(width = 411f, height = 891f, tablet = false)
    private val tablet = TableArea(width = 800f, height = 1280f, tablet = true)

    @Test
    fun `cards fit their column and the space between the bars`() {
        val width = TableGeometry.cardWidth(10, phone)
        assertTrue(width <= phone.width / 3 - 24f)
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
        // 4 rows of 3: the free slot nearest the middle comes first.
        val middle = 1f to 1.5f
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
    fun `tilted cards stay inside the side edges`() {
        // The CI emulator's width, and a wide phone where cards fill their columns.
        listOf(TableArea(320f, 568f, tablet = false), phone, TableArea(360f, 700f, tablet = false)).forEach { area ->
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
        val big = TableArea(width = 1280f, height = 1800f, tablet = true)
        assertEquals(TableSpec.MAX_CARD_WIDTH, TableGeometry.cardWidth(16, big), 1e-3f)
        // A table narrower than a tilted card keeps it centred.
        assertEquals(0f, TableGeometry.insideEdges(30f, 8f, 100f, TableArea(100f, 400f, tablet = false)), 1e-3f)
    }

    private companion object {
        const val EDGE = 0.01
    }
}

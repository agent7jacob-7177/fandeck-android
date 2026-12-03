package com.code7.fandeck.ui.table

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
}

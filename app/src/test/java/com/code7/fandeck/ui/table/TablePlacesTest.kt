package com.code7.fandeck.ui.table

import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.TableSpot
import com.code7.fandeck.domain.table.evenSlots
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 2517: which grid places a deal fills when pinned cards were moved. */
class TablePlacesTest {
    private val phone = TableWindow(411f, 819f)
    private val small = TableWindow(360f, 592f)
    private val large = TableWindow(448f, 926f)
    private val tablet = TableWindow(800f, 1232f)
    private val landscape = TableWindow(1232f, 800f)

    private fun pin(
        n: Int,
        spot: TableSpot? = null,
        slot: Int? = null,
    ) = Pin("Q$n", "Athlete $n", "soccer", 0L, notify = false, snapshot = null, slot = slot, badge = null, spot = spot)

    /** A tight pile in the bottom left corner. */
    private fun pile(n: Int) = List(n) { pin(it, TableSpot(0.10f + 0.012f * it, 0.90f - 0.007f * it)) }

    /** A fan down the right edge, as on Jacob's phone. */
    private fun fan(n: Int) =
        List(n) { pin(it, TableSpot(0.858f - 0.047f * it / (n - 1), 0.151f + 0.17f * it / (n - 1))) }

    private fun scattered() =
        listOf(0.30f to 0.27f, 0.72f to 0.36f, 0.50f to 0.50f, 0.24f to 0.66f, 0.76f to 0.70f, 0.48f to 0.84f)
            .mapIndexed { i, (x, y) -> pin(i, TableSpot(x, y)) }

    private fun newCards(
        limit: Int,
        window: TableWindow,
        pins: List<Pin>,
    ) = placePlan(limit, window, pins).newCards

    @Test
    fun `without pins every place takes a new card`() {
        val plan = placePlan(16, phone, emptyList())
        assertEquals((0..15).toList(), plan.open)
        assertEquals(16, plan.newCards)
    }

    @Test
    fun `a corner pile leaves room for all but one or two cards`() {
        assertEquals(15, newCards(16, phone, pile(6)))
        assertEquals(19, newCards(20, large, pile(6)))
        assertEquals(9, newCards(10, small, pile(6)))
        assertEquals(23, newCards(24, tablet, pile(6)))
    }

    @Test
    fun `a fan at the right edge leaves room for most of the table`() {
        assertEquals(14, newCards(16, phone, fan(12)))
        assertEquals(14, newCards(16, phone, fan(6)))
        assertTrue(newCards(24, tablet, fan(6)) >= 21)
    }

    @Test
    fun `scattered pins leave the limit less the pins, but for places that would bury one`() {
        listOf(10 to small, 16 to phone, 20 to large, 24 to tablet).forEach { (limit, window) ->
            val plan = placePlan(limit, window, scattered())
            assertTrue("$limit: ${plan.newCards}", plan.newCards + plan.givenUp.size >= limit - 6)
            assertTrue("$limit: ${plan.givenUp}", plan.givenUp.size <= 2)
            assertEquals(plan.open.size, plan.open.toSet().size)
        }
    }

    @Test
    fun `no card is dealt where it would bury a pin left between places`() {
        val pins = MovedPinsSamples.scattered().mapIndexed { i, spot -> pin(i, spot) }
        val plan = placePlan(20, TableWindow(411f, 891f), pins, seed = 7L)

        assertTrue("${plan.givenUp}", plan.givenUp.size in 1..2)
        assertTrue(plan.open.none { it in plan.givenUp })
    }

    @Test
    fun `pins never moved keep their slots and count against the limit, as before`() {
        val pins = List(6) { pin(it, slot = it) }
        val plan = placePlan(16, phone, pins)
        assertEquals(10, plan.newCards)
        val cells = evenSlots(16, 4)
        assertTrue(plan.open.none { cells[it].let { (column, row) -> row * 4 + column } < 6 })
    }

    @Test
    fun `a pin never moved without a usable slot takes one of the places`() {
        val plan = placePlan(16, phone, listOf(pin(1), pin(2, slot = 99), pin(3, slot = 0), pin(4, slot = 0)))
        assertEquals(setOf("Q1", "Q2", "Q4"), plan.unplaced)
        assertEquals(12, plan.newCards)
        assertEquals(15, plan.open.size)
    }

    @Test
    fun `a kept slot is not dealt into, though a moved card hides another place as much`() {
        // One pin keeps the first place, a moved one lies squarely on the sixth, and fifteen more
        // never-moved pins want every place there is. Over many widths, as rounding decides whether
        // the two places come out exactly as hidden.
        val still = listOf(pin(2, slot = 0)) + List(15) { pin(10 + it) }
        for (width in 360..460) {
            val window = TableWindow(width.toFloat(), 819f)
            val area = window.area(16)
            val covered = TableGeometry.placeRect(1 to 1, 16, area)
            val moved = pin(1, TableGeometry.toSpot(covered.left, covered.top, covered.width, area))
            val plan = placePlan(16, window, listOf(moved) + still)
            assertTrue("$width: ${plan.open}", 0 !in plan.open)
        }
    }

    @Test
    fun `twenty moved pins still leave most of the table`() {
        // Never moved, twenty pins would leave no new card at all.
        assertEquals(21, newCards(24, tablet, pile(20)))
        assertEquals(14, newCards(16, phone, pile(20)))
        assertEquals(9, newCards(10, small, fan(20)))
    }

    @Test
    fun `with more pins than the limit, moved ones stay and new cards fill what they leave`() {
        val plan = placePlan(10, phone, fan(12))
        assertEquals(emptySet<String>(), plan.leftOut)
        assertEquals(9, plan.newCards)
    }

    @Test
    fun `with more pins than the limit, only never-moved ones are left out`() {
        val still = List(12) { pin(100 + it) }
        val plan = placePlan(10, phone, still + fan(3))
        assertEquals(setOf("Q110", "Q111"), plan.leftOut)
        assertEquals(0, plan.newCards)
        assertEquals(10, plan.open.size)
    }

    @Test
    fun `tablets and landscape find the room too`() {
        assertTrue(newCards(24, tablet, pile(6)) > 24 - 6)
        assertTrue(newCards(24, landscape, pile(6)) > 24 - 6)
        assertTrue(newCards(10, TableWindow(819f, 411f), pile(6)) > 10 - 6)
    }

    @Test
    fun `large text lays the places out on fewer columns and still finds room`() {
        val window = phone.copy(fontScale = 1.3f)
        assertEquals(3, window.area(10).columns)
        assertTrue(newCards(10, window, pile(6)) > 4)
    }
}

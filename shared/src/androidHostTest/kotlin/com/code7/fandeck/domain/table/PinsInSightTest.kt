package com.code7.fandeck.domain.table

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 2565: which places are given up so that no moved pin is buried. */
class PinsInSightTest {
    // A 100 by 100 pin, and places that are strips of it, each from [left] and [width] wide.
    private val pin = card(0f, 100f, pinned = true, moved = true)

    private fun card(
        left: Float,
        width: Float,
        pinned: Boolean = false,
        moved: Boolean = false,
        place: Int? = null,
    ) = LaidCard(TurnedRect(PlaceRect(left, 0f, width, 100f), 0f), pinned, moved, place)

    /** The places kept of [strips] (left to width), dealt over [pins]. */
    private fun kept(
        vararg strips: Pair<Float, Float>,
        pins: List<LaidCard> = listOf(pin),
    ) = keepPinsInSight(strips.indices.toList()) { open ->
        pins + open.map { card(strips[it].first, strips[it].second, place = it) }
    }

    @Test
    fun `cards that leave half a pin showing all stay`() {
        assertEquals(listOf(0, 1), kept(0f to 20f, 80f to 20f))
    }

    @Test
    fun `cards count together, and the one covering most is given up first`() {
        assertEquals(listOf(0, 2), kept(0f to 20f, 20f to 30f, 80f to 20f))
    }

    @Test
    fun `places are given up until the pin shows enough`() {
        assertEquals(listOf(2), kept(0f to 50f, 50f to 45f, 95f to 5f))
    }

    @Test
    fun `only the part showing from under other pins counts`() {
        // A pin over the left 60 leaves 40 showing, of which a card may cover 20.
        val pins = listOf(pin, card(0f, 60f, pinned = true))
        assertEquals(listOf(0), kept(60f to 15f, pins = pins))
        assertEquals(emptyList<Int>(), kept(60f to 25f, pins = pins))
    }

    @Test
    fun `a pin showing less than a quarter under its pile is skipped`() {
        val pins = listOf(pin, card(0f, 80f, pinned = true))
        assertEquals(listOf(0), kept(80f to 20f, pins = pins))
    }

    @Test
    fun `a pin never moved may be covered`() {
        assertEquals(listOf(0), kept(0f to 100f, pins = listOf(card(0f, 100f, pinned = true))))
    }

    @Test
    fun `a card turned on the pin covers what its turned shape does`() {
        val upright = TurnedRect(PlaceRect(0f, 0f, 100f, 20f), 0f)
        val turned = upright.copy(degrees = 90f)
        assertTrue(upright.contains(5f, 10f))
        assertFalse(turned.contains(5f, 10f))
        assertTrue(turned.contains(50f, 55f))
    }
}

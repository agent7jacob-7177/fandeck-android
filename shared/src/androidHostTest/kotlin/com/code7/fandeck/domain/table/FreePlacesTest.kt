package com.code7.fandeck.domain.table

import org.junit.Assert.assertEquals
import org.junit.Test

class FreePlacesTest {
    // Four 100 by 100 places in a row.
    private val places = (0..3).map { PlaceRect(it * 100f, 0f, 100f, 100f) }

    @Test
    fun `without pins every place is free`() {
        assertEquals(listOf(0, 1, 2, 3), freePlaces(places, emptyList(), atLeast = 0))
    }

    @Test
    fun `a place a quarter hidden is free, more than that is not`() {
        val covers = listOf(PlaceRect(0f, 0f, 100f, 25f), PlaceRect(100f, 0f, 100f, 26f))
        assertEquals(listOf(0, 2, 3), freePlaces(places, covers, atLeast = 0))
    }

    @Test
    fun `overlapping pins are counted once`() {
        val pin = PlaceRect(0f, 0f, 50f, 40f)
        assertEquals(0.2f, hiddenShare(places[0], listOf(pin, pin)), 0.001f)
        assertEquals(0.3f, hiddenShare(places[0], listOf(pin, PlaceRect(25f, 0f, 50f, 40f))), 0.001f)
    }

    @Test
    fun `short of free places, the least hidden ones make up the number`() {
        val covers =
            listOf(PlaceRect(0f, 0f, 100f, 90f), PlaceRect(100f, 0f, 100f, 40f), PlaceRect(200f, 0f, 100f, 60f))
        assertEquals(listOf(1, 2, 3), freePlaces(places, covers, atLeast = 3))
    }

    @Test
    fun `never more than asked for, and only from the candidates`() {
        assertEquals(listOf(0, 1), freePlaces(places, emptyList(), atLeast = 0, atMost = 2))
        assertEquals(listOf(1, 3), freePlaces(places, emptyList(), atLeast = 4, candidates = listOf(1, 3)))
    }
}

package com.code7.fandeck.data.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PartialDateTest {
    @Test
    fun threeFormsParse() {
        val year = PartialDate.parseOrNull("2004")
        assertEquals(PartialDate("2004"), year)
        assertEquals(2004, year!!.year)
        assertNull(year.month)
        assertNull(year.day)

        val yearMonth = PartialDate.parseOrNull("2004-07")
        assertEquals(PartialDate("2004-07"), yearMonth)
        assertEquals(2004, yearMonth!!.year)
        assertEquals(7, yearMonth.month)
        assertNull(yearMonth.day)

        val full = PartialDate.parseOrNull("2004-07-01")
        assertEquals(PartialDate("2004-07-01"), full)
        assertEquals(2004, full!!.year)
        assertEquals(7, full.month)
        assertEquals(1, full.day)
    }

    @Test
    fun badInputsGiveNull() {
        assertNull(PartialDate.parseOrNull(""))
        assertNull(PartialDate.parseOrNull("04"))
        assertNull(PartialDate.parseOrNull("2004-13"))
        assertNull(PartialDate.parseOrNull("2004-7-1"))
        assertNull(PartialDate.parseOrNull("abcd"))
        assertNull(PartialDate.parseOrNull(null))
    }

    @Test
    fun sorting() {
        val input = listOf("2004-07-01", "2004", "2003-12", "2004-07").mapNotNull { PartialDate.parseOrNull(it) }
        val sorted = input.sorted()
        val expected = listOf("2003-12", "2004", "2004-07", "2004-07-01").map { PartialDate(it) }
        assertEquals(expected, sorted)
    }

    @Test
    fun jsonRoundTrip() {
        val pd = PartialDate("2004-07-01")
        val json = Json { ignoreUnknownKeys = true }
        val encoded = json.encodeToString(PartialDateSerializer, pd)
        assertEquals("\"2004-07-01\"", encoded)
        val decoded = json.decodeFromString(PartialDateSerializer, encoded)
        assertEquals(pd, decoded)
    }
}

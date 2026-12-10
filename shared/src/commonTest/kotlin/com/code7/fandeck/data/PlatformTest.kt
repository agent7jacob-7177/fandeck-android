package com.code7.fandeck.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlatformTest {
    @Test
    fun decompositionSplitsOffAccents() {
        assertEquals("é", decomposeCanonical("é"))
        assertEquals("Mbappe", decomposeCanonical("Mbappé").replace(Regex("\\p{M}+"), ""))
    }

    @Test
    fun englishCollationIgnoresCaseAndAccentsFirst() {
        val sorted = listOf("Zenit", "atlético", "Ajax", "Éibar", "bayern").sortedWith(englishCollator())
        assertEquals(listOf("Ajax", "atlético", "bayern", "Éibar", "Zenit"), sorted)
        assertTrue(englishCollator().compare("a", "B") < 0)
    }

    @Test
    fun theClockIsAfter2025() {
        assertTrue(currentTimeMillis() > 1_735_689_600_000L)
    }
}

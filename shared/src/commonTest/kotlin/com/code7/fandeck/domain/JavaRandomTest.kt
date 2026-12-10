package com.code7.fandeck.domain

import kotlin.test.Test
import kotlin.test.assertEquals

/** Values recorded from `java.util.Random` (JDK 21), so iOS deals and lays out tables as Android does. */
class JavaRandomTest {
    @Test
    fun seededNumbersMatchTheJdk() {
        val random = JavaRandom(42)
        assertEquals(listOf(0, 3, 8, 4), List(4) { random.nextInt(10) })
        assertEquals(4, random.nextInt(16))
        assertEquals(595021505, random.nextInt(1000000007))
        assertEquals(-5391787952107853122L, random.nextLong())
        assertEquals(1684641590762760125L, random.nextLong())
        assertEquals(1055329070, random.nextFloat().toRawBits())
        assertEquals(0.36878288f, random.nextFloat())
    }

    @Test
    fun aNegativeSeedMatchesTheJdk() {
        val random = JavaRandom(-3)
        assertEquals(4957811011739826691L, random.nextLong())
        assertEquals(1, random.nextInt(3))
        assertEquals(0.15022379f, random.nextFloat())
    }

    @Test
    fun shuffleMatchesCollectionsShuffle() {
        val list = MutableList(10) { it }
        list.shuffleLikeJava(JavaRandom(7))
        assertEquals(listOf(0, 1, 9, 3, 7, 4, 8, 5, 2, 6), list)
    }
}

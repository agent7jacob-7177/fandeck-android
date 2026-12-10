package com.code7.fandeck.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Collections
import java.util.Random

/** [JavaRandom] against the JDK's own generator, over many seeds and bounds. */
class JavaRandomParityTest {
    private val seeds =
        listOf(0L, 1L, 2L, 7L, 42L, -1L, Long.MIN_VALUE, Long.MAX_VALUE, 0x5DEECE66DL) + (1..40).map { it * 7919L }

    @Test
    fun nextIntNextLongAndNextFloatMatch() {
        for (seed in seeds) {
            val jdk = Random(seed)
            val ours = JavaRandom(seed)
            for (bound in listOf(1, 2, 3, 5, 8, 10, 16, 31, 100, 1 shl 20, 1_000_000_007, Int.MAX_VALUE)) {
                assertEquals("nextInt($bound), seed $seed", jdk.nextInt(bound), ours.nextInt(bound))
            }
            repeat(20) {
                assertEquals("nextLong, seed $seed", jdk.nextLong(), ours.nextLong())
                assertEquals("nextFloat, seed $seed", jdk.nextFloat().toRawBits(), ours.nextFloat().toRawBits())
            }
        }
    }

    @Test
    fun shuffleMatchesCollectionsShuffle() {
        for (seed in seeds) {
            for (size in listOf(0, 1, 2, 4, 5, 6, 30)) {
                val jdk = MutableList(size) { it }.also { Collections.shuffle(it, Random(seed)) }
                val ours = MutableList(size) { it }.also { it.shuffleLikeJava(JavaRandom(seed)) }
                assertEquals("size $size, seed $seed", jdk, ours)
            }
        }
    }
}

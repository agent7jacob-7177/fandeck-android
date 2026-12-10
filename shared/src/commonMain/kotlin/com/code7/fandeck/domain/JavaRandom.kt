package com.code7.fandeck.domain

/**
 * The generator of `java.util.Random`, in common Kotlin: the same seed gives the same numbers on
 * Android and iOS, and the same as before the move to Kotlin Multiplatform (seeded table layouts,
 * deals in tests). JavaRandomParityTest checks it against the JDK's.
 */
class JavaRandom(
    seed: Long = kotlin.random.Random.nextLong(),
) {
    private var state = (seed xor MULTIPLIER) and MASK

    private fun next(bits: Int): Int {
        state = (state * MULTIPLIER + ADDEND) and MASK
        return (state ushr (STATE_BITS - bits)).toInt()
    }

    /** As `java.util.Random.nextInt(bound)`: from 0 until [bound], which must be positive. */
    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive" }
        var r = next(INT_BITS)
        val m = bound - 1
        if (bound and m == 0) {
            return ((bound.toLong() * r.toLong()) shr INT_BITS).toInt()
        }
        var u = r
        while (true) {
            r = u % bound
            if (u - r + m >= 0) return r
            u = next(INT_BITS)
        }
    }

    /** As `java.util.Random.nextLong()`. */
    fun nextLong(): Long = (next(Int.SIZE_BITS).toLong() shl Int.SIZE_BITS) + next(Int.SIZE_BITS)

    /** As `java.util.Random.nextFloat()`: from 0 until 1, in steps of 2^-24. */
    fun nextFloat(): Float = next(FLOAT_BITS) * FLOAT_UNIT

    private companion object {
        const val MULTIPLIER = 0x5DEECE66DL
        const val ADDEND = 0xBL
        const val STATE_BITS = 48
        const val MASK = (1L shl STATE_BITS) - 1
        const val INT_BITS = 31
        const val FLOAT_BITS = 24
        const val FLOAT_UNIT = 1f / (1 shl FLOAT_BITS)
    }
}

/** Shuffles in place exactly as `java.util.Collections.shuffle(list, random)` does. */
fun <T> MutableList<T>.shuffleLikeJava(random: JavaRandom) {
    for (i in size downTo 2) {
        val j = random.nextInt(i)
        this[i - 1] = this[j].also { this[j] = this[i - 1] }
    }
}

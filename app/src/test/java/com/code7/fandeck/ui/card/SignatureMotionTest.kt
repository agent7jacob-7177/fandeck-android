package com.code7.fandeck.ui.card

import com.code7.fandeck.data.model.SignatureStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The times of `draw(t)` in the demo, in seconds after the sound starts. */
class SignatureMotionTest {
    private fun parts(
        words: String,
        style: SignatureStyle,
    ) = SignatureParts.of(words, style)

    private fun alpha(
        style: SignatureStyle,
        part: SignaturePart,
        seconds: Float,
    ) = SignatureMotion.entrance(style, part, seconds).alpha

    @Test
    fun aShoutComesLetterByLetterAndItsHeldSoundWaves() {
        val letters = parts("SIUUU!", SignatureStyle.SHOUT)
        assertEquals(listOf("S", "I", "U", "U", "U", "!"), letters.map { it.text })
        assertEquals(listOf(2, 3, 4), letters.filter { it.waves }.map { it.index })
        assertEquals(0f, alpha(SignatureStyle.SHOUT, letters[2], 0.105f), 1e-4f)
        assertTrue(alpha(SignatureStyle.SHOUT, letters[2], 0.12f) > 0f)
        assertEquals(1.9f, SignatureMotion.entrance(SignatureStyle.SHOUT, letters[0], 0f).scale, 1e-4f)
        assertEquals(1f, SignatureMotion.entrance(SignatureStyle.SHOUT, letters[0], 0.35f).scale, 1e-4f)
        assertEquals(0f, SignatureMotion.entrance(SignatureStyle.SHOUT, letters[3], 1.5f).dy, 1e-4f)
        // Without a held letter every letter waves.
        assertTrue(parts("Hey", SignatureStyle.SHOUT).all { it.waves })
    }

    @Test
    fun aSoftSecondWordSinksInLater() {
        val letters = parts("Night night", SignatureStyle.SOFT)
        val second = letters[6]
        assertEquals("n", second.text)
        assertEquals(0f, alpha(SignatureStyle.SOFT, second, 0.86f), 1e-4f)
        assertEquals(1f, alpha(SignatureStyle.SOFT, second, 1.26f), 1e-4f)
        assertEquals(-10f, SignatureMotion.entrance(SignatureStyle.SOFT, letters[0], 0f).dy, 1e-4f)
        assertEquals(0f, SignatureMotion.entrance(SignatureStyle.SOFT, letters[0], 0.7f).dy, 1e-4f)
    }

    @Test
    fun aStompLandsAGroupOnEachBeat() {
        val groups = parts("The Silencer", SignatureStyle.STOMP)
        assertEquals(listOf("The ", "Sil", "encer"), groups.map { it.text })
        listOf(0.42f, 0.72f, 1.02f).forEachIndexed { i, beat ->
            assertEquals(0f, alpha(SignatureStyle.STOMP, groups[i], beat - 0.01f), 1e-4f)
            assertEquals(1f, alpha(SignatureStyle.STOMP, groups[i], beat), 1e-4f)
            assertEquals(6f, SignatureCardMotion.nudge(SignatureStyle.STOMP, beat, groups.size).dy, 0.01f)
        }
        assertEquals(listOf("Put ", "the ", "lid on"), parts("Put the lid on", SignatureStyle.STOMP).map { it.text })
        assertEquals(listOf("Boom"), parts("Boom", SignatureStyle.STOMP).map { it.text })
    }

    @Test
    fun theCardTremblesRocksOrDipsAndThenIsStill() {
        SignatureStyle.entries.forEach {
            assertEquals(CardNudge(), SignatureCardMotion.nudge(it, 0f, 3))
            val after = SignatureCardMotion.nudge(it, SignatureMotion.ENTRANCE_SECONDS, 3)
            assertEquals(0f, after.dx + after.dy + after.rotation + after.grow, 1e-4f)
        }
        val rock = SignatureCardMotion.nudge(SignatureStyle.SOFT, 0.525f, 2)
        assertEquals(2.2f, rock.rotation, 1e-4f)
    }

    @Test
    fun theTextsFadeInAt2Point1And2Point2SecondsFromTheLift() {
        assertEquals(0f, SignatureMotion.labelAlpha(2.1f - 0.32f), 1e-4f)
        assertEquals(1f, SignatureMotion.labelAlpha(2.5f - 0.32f), 1e-4f)
        assertEquals(0f, SignatureMotion.noteAlpha(2.2f - 0.32f), 1e-4f)
        assertEquals(1f, SignatureMotion.noteAlpha(2.6f - 0.32f), 1e-4f)
    }

    @Test
    fun aReplaySwellsOnceByATenth() {
        assertEquals(1.1f, SignatureMotion.swell(0.25f), 1e-4f)
        assertEquals(1f, SignatureMotion.swell(0.5f), 1e-4f)
        assertEquals(1f, SignatureMotion.swell(SignatureMotion.REPLAY_SECONDS), 1e-4f)
    }
}

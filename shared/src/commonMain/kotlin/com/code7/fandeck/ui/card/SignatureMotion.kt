package com.code7.fandeck.ui.card

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.util.lerp
import com.code7.fandeck.data.model.SignatureStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/*
 * The motion of a signature's entrance and replay (CARD_FEEL section 5), as `draw(t)` of
 * `docs/design/signature-moments/demo.html` has it. Times are seconds since the sound started;
 * distances are dp.
 */

/**
 * One piece of the words that moves on its own. [index] counts the pieces; [word] and [letter] place
 * it for `soft`, [beat] for `stomp`, and [waves] says whether it takes part in a `shout`'s wave.
 */
internal data class SignaturePart(
    val text: String,
    val index: Int,
    val word: Int,
    val letter: Int,
    val beat: Int,
    val waves: Boolean,
)

/** How one part is drawn: its opacity, how far down it is moved (dp) and its size. */
internal data class PartPose(
    val alpha: Float = 1f,
    val dy: Float = 0f,
    val scale: Float = 1f,
)

/** How the card is moved by the entrance: [dx] and [dy] in dp, [rotation] in degrees, [grow] a fraction. */
internal data class CardNudge(
    val dx: Float = 0f,
    val dy: Float = 0f,
    val rotation: Float = 0f,
    val grow: Float = 0f,
)

/** Cuts a signature's words into the pieces that move on their own. */
internal object SignatureParts {
    /** The least a syllable group split off a word leaves behind. */
    private const val MIN_GROUP = 3
    private const val VOWELS = "aeiouyAEIOUY"

    /** The pieces of [words]: letters, or for `stomp` one word or syllable group for each beat. */
    fun of(
        words: String,
        style: SignatureStyle,
    ): List<SignaturePart> = if (style == SignatureStyle.STOMP) groups(words) else letters(words)

    private fun letters(words: String): List<SignaturePart> {
        val glyphs = glyphs(words)
        val waving = longestRun(glyphs)
        var word = 0
        var letter = 0
        return glyphs.mapIndexed { i, glyph ->
            val part = SignaturePart(glyph, i, word, letter, beat = 0, waves = waving.isEmpty() || i in waving)
            if (glyph == " ") {
                word++
                letter = 0
            } else {
                letter++
            }
            part
        }
    }

    // A surrogate pair and a letter's combining marks stay together.
    private fun glyphs(words: String): List<String> {
        val glyphs = mutableListOf<String>()
        for (char in words) {
            val joins = char.isLowSurrogate() || char.category == CharCategory.NON_SPACING_MARK
            if (joins && glyphs.isNotEmpty()) glyphs[glyphs.lastIndex] += char else glyphs += char.toString()
        }
        return glyphs
    }

    /** The held sound of a shout, "UUU" in "SIUUU!": the longest run of one letter; empty when none. */
    private fun longestRun(glyphs: List<String>): IntRange {
        var best = IntRange.EMPTY
        var start = 0
        for (i in 1..glyphs.size) {
            if (i < glyphs.size && glyphs[i].equals(glyphs[start], ignoreCase = true)) continue
            val long = i - start > 1 && i - start > best.count() && glyphs[start].first().isLetter()
            if (long) best = start until i
            start = i
        }
        return best
    }

    private fun groups(words: String): List<SignaturePart> {
        val split = words.trim().split(' ').filter { it.isNotEmpty() }
        val head = split.take(minOf(split.size - 1, SignatureCardMotion.Beats.size - 1))
        val tail = split.drop(head.size).joinToString(" ")
        val rest = if (' ' in tail) listOf(tail) else syllables(tail, SignatureCardMotion.Beats.size - head.size)
        val texts = head.map { "$it " } + rest
        return texts.mapIndexed { i, text -> SignaturePart(text, i, word = i, letter = 0, beat = i, waves = false) }
    }

    /** [word] in at most [count] groups, cut after the first consonant that follows a vowel: "Sil", "encer". */
    private fun syllables(
        word: String,
        count: Int,
    ): List<String> {
        val cut =
            (1..word.length - MIN_GROUP).firstOrNull {
                word[it] !in VOWELS && word[it].isLetter() && word[it - 1] in VOWELS
            }
        return if (count <= 1 || cut == null) {
            listOf(word)
        } else {
            listOf(word.substring(0, cut + 1)) + syllables(word.substring(cut + 1), count - 1)
        }
    }
}

/** How the entrance moves the card. */
internal object SignatureCardMotion {
    /** When a `stomp`'s groups land, and the card dips. */
    val Beats = listOf(0.42f, 0.72f, 1.02f)

    private const val TREMBLE = 1f
    private const val TREMBLE_SPEED = 62f
    private const val TREMBLE_FROM = 0.1f
    private const val TREMBLE_RISE = 0.2f
    private const val TREMBLE_END = 1.2f
    private const val TREMBLE_DIE = 0.5f
    private const val ROCK = 2.2f
    private const val ROCK_PERIOD = 2.1f
    private const val ROCK_DIE_FROM = 1.2f
    private const val ROCK_DIE = 0.9f
    private const val DIP = 6f
    private const val DIP_SECONDS = 0.26f
    private const val DIP_DECAY = 13f
    private const val DIP_SPEED = 42f
    private const val DIP_GROW = 0.012f

    /** The card at [seconds] after the sound started; [beats] is the number of a `stomp`'s groups. */
    fun nudge(
        style: SignatureStyle,
        seconds: Float,
        beats: Int,
    ): CardNudge =
        when (style) {
            SignatureStyle.SHOUT -> {
                tremble(seconds)
            }

            SignatureStyle.SOFT -> {
                val swing = sin(unit(seconds / ROCK_PERIOD) * 2 * PI.toFloat())
                CardNudge(rotation = ROCK * swing * (1f - unit((seconds - ROCK_DIE_FROM) / ROCK_DIE)))
            }

            SignatureStyle.STOMP -> {
                dips(seconds, beats)
            }
        }

    private fun tremble(seconds: Float): CardNudge {
        if (seconds <= TREMBLE_FROM || seconds >= TREMBLE_END) return CardNudge()
        val strength = unit((seconds - TREMBLE_FROM) / TREMBLE_RISE) * unit((TREMBLE_END - seconds) / TREMBLE_DIE)
        return CardNudge(dx = TREMBLE * sin(seconds * TREMBLE_SPEED) * strength)
    }

    private fun dips(
        seconds: Float,
        beats: Int,
    ): CardNudge {
        var dy = 0f
        var grow = 0f
        for (beat in Beats.take(beats)) {
            val since = seconds - beat
            if (since < 0f || since >= DIP_SECONDS) continue
            val decay = exp(-since * DIP_DECAY)
            dy += DIP * decay * cos(since * DIP_SPEED)
            grow += DIP_GROW * decay
        }
        return CardNudge(dy = dy, grow = grow)
    }

    private fun unit(value: Float) = value.coerceIn(0f, 1f)
}

/** How the line's words and texts move. */
internal object SignatureMotion {
    /** When the entrance and the fade-in of its texts are over. */
    const val ENTRANCE_SECONDS = 2.6f

    const val REPLAY_SECONDS = 1.7f

    /** The label and the explanation fade in, timed from the lift. */
    private const val LABEL_AT = 2.1f
    private const val NOTE_AT = 2.2f
    private const val TEXT_FADE = 0.4f
    private const val SOUND_AT = 0.32f

    private val Out = CubicBezierEasing(0.2f, 0.7f, 0.2f, 1f)

    private const val SHOUT_APART = 0.055f
    private const val SHOUT_FADE = 0.08f
    private const val SHOUT_SHRINK = 0.35f
    private const val SHOUT_SIZE = 1.9f
    private const val WAVE = 3.5f
    private const val WAVE_SPEED = 11f
    private const val WAVE_STEP = 0.9f
    private const val WAVE_RISE = 0.3f
    private const val WAVE_END = 1.5f
    private const val WAVE_DIE = 0.8f
    private const val REPLAY_WAVE_END = 1.6f

    private const val SOFT_SECOND_WORD = 0.86f
    private const val SOFT_APART = 0.05f
    private const val SOFT_FADE = 0.4f
    private const val SOFT_SINK = 0.7f
    private const val SOFT_DROP = 10f

    private const val STOMP_LAND = 0.16f
    private const val STOMP_SIZE = 1.5f

    private const val SWELL = 0.1f
    private const val SWELL_SECONDS = 0.5f

    /** [part] at [seconds] after the sound started. */
    fun entrance(
        style: SignatureStyle,
        part: SignaturePart,
        seconds: Float,
    ): PartPose =
        when (style) {
            SignatureStyle.SHOUT -> {
                val since = seconds - part.index * SHOUT_APART
                PartPose(
                    alpha = unit(since / SHOUT_FADE),
                    dy = if (part.waves) wave(seconds, part.index, WAVE_END) * unit(seconds / WAVE_RISE) else 0f,
                    scale = lerp(SHOUT_SIZE, 1f, Out.transform(unit(since / SHOUT_SHRINK))),
                )
            }

            SignatureStyle.SOFT -> {
                val since = seconds - minOf(part.word, 1) * SOFT_SECOND_WORD - part.letter * SOFT_APART
                PartPose(
                    alpha = unit(since / SOFT_FADE),
                    dy = lerp(-SOFT_DROP, 0f, Out.transform(unit(since / SOFT_SINK))),
                )
            }

            SignatureStyle.STOMP -> {
                val since = seconds - SignatureCardMotion.Beats[part.beat]
                PartPose(
                    alpha = if (since >= 0f) 1f else 0f,
                    scale = lerp(STOMP_SIZE, 1f, Out.transform(unit(since / STOMP_LAND))),
                )
            }
        }

    /** [part] at [seconds] after a tap on the line: a shout's held letters wave again. */
    fun replay(
        style: SignatureStyle,
        part: SignaturePart,
        seconds: Float,
    ): PartPose =
        if (style == SignatureStyle.SHOUT && part.waves && seconds in 0f..REPLAY_SECONDS) {
            PartPose(dy = wave(seconds, part.index, REPLAY_WAVE_END))
        } else {
            PartPose()
        }

    /** The one swell of the line at [seconds] after a tap. */
    fun swell(seconds: Float): Float = 1f + SWELL * sin(unit(seconds / SWELL_SECONDS) * PI.toFloat())

    private fun wave(
        seconds: Float,
        index: Int,
        end: Float,
    ) = -WAVE * sin(seconds * WAVE_SPEED - index * WAVE_STEP) * unit((end - seconds) / WAVE_DIE)

    /** The opacity of the "Signature" label, [seconds] after the sound started. */
    fun labelAlpha(seconds: Float): Float = unit((seconds + SOUND_AT - LABEL_AT) / TEXT_FADE)

    /** The opacity of the explanation. */
    fun noteAlpha(seconds: Float): Float = unit((seconds + SOUND_AT - NOTE_AT) / TEXT_FADE)

    private fun unit(value: Float) = value.coerceIn(0f, 1f)
}

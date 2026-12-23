package com.code7.fandeck.ui.card

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.code7.fandeck.domain.CardMarks
import com.code7.fandeck.domain.ChangeNote
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.marks_line
import com.code7.fandeck.resources.marks_note_award
import com.code7.fandeck.resources.marks_note_number
import com.code7.fandeck.resources.marks_note_number_up
import com.code7.fandeck.resources.marks_note_team
import com.code7.fandeck.resources.marks_note_where
import com.code7.fandeck.resources.marks_rise
import com.code7.fandeck.resources.marks_separator
import org.jetbrains.compose.resources.stringResource

/** The mark of a changed number or row (`.glow` and `.up2` in `docs/design/card-feel/demo.html`). */
internal object ChangeMark {
    /** The test tag of a marked number. */
    const val TAG = "card-changed"

    val Gold = Color(0xFFD79A1B)
    val Tint = Color(0xFFFFF0C9)
    val Rise = Color(0xFFB8432F)
    val Outline = 2.dp
    val Glow = 7.dp
    const val PULSES = 3
    const val PULSE_MILLIS = 1100
    const val GLOW_ALPHA = 0.33f
}

/** How many times the glow swells: three, or none with reduced motion. */
internal fun pulses(reduceMotion: Boolean): Int = if (reduceMotion) 0 else ChangeMark.PULSES

/**
 * Marks what changed: a gold outline and a soft tint, and, unless [reduceMotion], a glow that
 * swells three times. The tint is left out ([tinted] false) on the dark rail. The outline stays while
 * the card is open. [shape] is the shape of the marked box.
 */
@Suppress("ModifierComposed") // the mark owns the animation of its glow
internal fun Modifier.changeMark(
    marked: Boolean,
    reduceMotion: Boolean,
    shape: Shape = RoundedCornerShape(5.dp),
    tinted: Boolean = true,
): Modifier =
    if (!marked) {
        this
    } else {
        composed {
            val glow = remember { Animatable(0f) }
            LaunchedEffect(reduceMotion) {
                repeat(pulses(reduceMotion)) {
                    glow.animateTo(1f, tween(ChangeMark.PULSE_MILLIS / 2, easing = LinearEasing))
                    glow.animateTo(0f, tween(ChangeMark.PULSE_MILLIS / 2, easing = LinearEasing))
                }
            }
            this
                .drawBehind {
                    val spread = ChangeMark.Glow.toPx() * glow.value
                    if (spread > 0f) {
                        drawRoundRect(
                            color = ChangeMark.Gold.copy(alpha = ChangeMark.GLOW_ALPHA),
                            topLeft = Offset(-spread, -spread),
                            size = Size(size.width + 2 * spread, size.height + 2 * spread),
                            cornerRadius = CornerRadius(spread),
                        )
                    }
                }.background(if (tinted) ChangeMark.Tint else Color.Transparent, shape)
                .border(ChangeMark.Outline, ChangeMark.Gold, shape)
        }
    }

/** [content] with the mark of a changed number around it, and its [rise] on the corner. */
@Composable
internal fun Marked(
    marked: Boolean,
    rise: String?,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(5.dp),
    content: @Composable () -> Unit,
) {
    if (!marked) {
        Box(modifier) { content() }
        return
    }
    Box(modifier) {
        Box(Modifier.testTag(ChangeMark.TAG).changeMark(true, reduceMotion, shape).padding(2.dp)) { content() }
        if (rise != null) RiseTag(rise, Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-5).dp))
    }
}

/** "+1" in a small red pill on the corner of a number that went up. Decoration: the line names the rise. */
@Composable
internal fun RiseTag(
    rise: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .background(ChangeMark.Rise, RoundedCornerShape(9.dp))
            .padding(horizontal = 5.dp)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(Res.string.marks_rise, rise),
            style = bigCardText(7.5.dp, FontWeight.Bold),
            color = Color.White,
            maxLines = 1,
        )
    }
}

/** The line a screen reader gets: "New: 54 hundreds, up 1". Null when nothing changed. */
@Composable
internal fun markLine(marks: CardMarks): String? = notesLine(marks.notes)

/** [notes] in one line; null when there are none. */
@Composable
internal fun notesLine(notes: List<ChangeNote>): String? {
    if (notes.isEmpty()) return null
    val items = notes.map { noteText(it) }
    return stringResource(Res.string.marks_line, items.joinToString(stringResource(Res.string.marks_separator)))
}

@Composable
private fun noteText(note: ChangeNote): String =
    when (note) {
        is ChangeNote.Number -> {
            val label = inSentence(note.label)
            val number =
                if (note.rise == null) {
                    stringResource(Res.string.marks_note_number, note.value, label)
                } else {
                    stringResource(Res.string.marks_note_number_up, note.value, label, note.rise)
                }
            // Last, so large text shortens the place and not the number.
            note.where?.let { stringResource(Res.string.marks_note_where, number, it) } ?: number
        }

        is ChangeNote.Team -> {
            stringResource(Res.string.marks_note_team, note.name)
        }

        is ChangeNote.Award -> {
            stringResource(Res.string.marks_note_award, note.name)
        }
    }

/** Lower case after a number, but an abbreviation stays: "Hundreds" is "hundreds", "RBI" is "RBI". */
private fun inSentence(label: String): String =
    label.split(" ").joinToString(" ") { word ->
        if (word.drop(1).any { it.isUpperCase() }) word else word.lowercase()
    }

package com.code7.fandeck.ui.card

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.code7.fandeck.data.model.Signature
import com.code7.fandeck.data.model.SignatureStyle
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.signature_description
import com.code7.fandeck.resources.signature_label
import com.code7.fandeck.resources.signature_play
import com.code7.fandeck.ui.feedback.LocalCardFeedback
import com.code7.fandeck.ui.feedback.SignatureMoment
import com.code7.fandeck.ui.theme.TableTokens
import org.jetbrains.compose.resources.stringResource

/** Sizes of the signature line (CARD_FEEL section 5, for the 411 dp wide phone). */
internal object SignatureLineSpec {
    /** Below the card's edge, lifted and resting. */
    val Gap = 13.dp
    val HintGap = 25.dp

    /** Under the lifted card the line is this much larger. */
    const val BIG_SCALE = 1.42f

    /** With less room than this under the lifted card the words would be unreadable: no entrance. */
    const val MIN_BIG_SCALE = 0.6f

    val Label = 10.5.sp
    val LabelHeight = 15.sp
    val LabelSpacing = 1.9.sp
    val Words = 32.sp
    val WordsHeight = 38.sp
    val Note = 12.5.sp
    val NoteHeight = 16.sp
    val Icon = 13.dp
    val IconGap = 5.dp
    const val CLOSE_FADE_MILLIS = 200

    /** Room left over when the words are shrunk, for the rounding of their widths. */
    const val FIT_MARGIN = 0.98f

    /** A screen reader reads the line just before the hint. */
    const val TRAVERSAL_BEFORE_HINT = 0.1f
}

/** What there is room for under the resting card: first the hint goes, then the explanation, then everything. */
internal enum class SignatureRoom { ALL, NO_HINT, WORDS, NONE }

/** The heights of the line's pieces at the current font scale. */
internal data class SignatureHeights(
    val label: Dp,
    val words: Dp,
    val note: Dp,
    val hint: Dp,
) {
    val short = label + words
    val full = short + note

    fun room(free: Dp): SignatureRoom =
        when {
            free >= full + SignatureLineSpec.HintGap + hint -> SignatureRoom.ALL
            free >= full -> SignatureRoom.NO_HINT
            free >= short -> SignatureRoom.WORDS
            else -> SignatureRoom.NONE
        }
}

/**
 * The lifted card's signature line: what plays it, whether its sound started by itself (and so the
 * words come in), and the clocks of the entrance and of a replay. Not saved: after a screen turn the
 * line is simply there.
 */
@Stable
internal class SignatureLineState(
    val moment: SignatureMoment,
) {
    var entrance by mutableStateOf(false)
    private val entranceClock = Animatable(0f)
    private val replayClock = Animatable(SignatureMotion.REPLAY_SECONDS)
    var replays by mutableIntStateOf(0)
        private set

    /** Seconds since the sound started by itself. */
    val seconds: Float get() = if (entrance) entranceClock.value else SignatureMotion.ENTRANCE_SECONDS

    /** Seconds since the last tap. */
    val sinceTap: Float get() = replayClock.value

    /** How far the line has got from under the lifted card (0) to under the resting one (1); used when drawn. */
    var travelled = 0f

    fun replay(soundId: String) {
        moment.replay(soundId)
        replays++
    }

    suspend fun runEntrance() {
        val millis = (SignatureMotion.ENTRANCE_SECONDS * MILLIS).toInt()
        val left = millis - (entranceClock.value * MILLIS).toInt()
        entranceClock.animateTo(SignatureMotion.ENTRANCE_SECONDS, tween(left, easing = LinearEasing))
    }

    suspend fun runSwell() {
        replayClock.snapTo(0f)
        val millis = (SignatureMotion.REPLAY_SECONDS * MILLIS).toInt()
        replayClock.animateTo(SignatureMotion.REPLAY_SECONDS, tween(millis, easing = LinearEasing))
    }

    private companion object {
        const val MILLIS = 1000
    }
}

@Composable
internal fun rememberSignatureLine(athleteKey: String): SignatureLineState {
    val feedback = LocalCardFeedback.current
    val line = remember(feedback, athleteKey) { SignatureLineState(SignatureMoment(feedback)) }
    // Runs with the sound even where the line has no room, so that it does not come in late, without
    // its sound, when the window gets larger.
    if (line.entrance) LaunchedEffect(line) { line.runEntrance() }
    return line
}

@Composable
internal fun signatureHeights(): SignatureHeights =
    with(LocalDensity.current) {
        SignatureHeights(
            label = max(SignatureLineSpec.LabelHeight.toDp(), SignatureLineSpec.Icon),
            words = SignatureLineSpec.WordsHeight.toDp(),
            note = SignatureLineSpec.NoteHeight.toDp(),
            hint = HintLineHeight.toDp(),
        )
    }

/**
 * Where the line goes. At rest its top left corner is at [rest] and it is [width] wide. An entrance
 * starts centred [bigShift] away from there, [bigScale] times as large; null when there is no entrance.
 * [swells] is false with reduced motion, where a tap moves nothing.
 */
internal data class SignaturePlace(
    val rest: DpOffset,
    val width: Dp,
    val room: SignatureRoom,
    val bigScale: Float?,
    val bigShift: DpOffset,
    val swells: Boolean,
)

/** The open card's signature, its state and where its line goes. */
internal class ShownSignature(
    val signature: Signature,
    val line: SignatureLineState,
    val place: SignaturePlace,
) {
    /** The entrance moves the card too: only when the sound started and the line has room to come in. */
    val movesCard get() = line.entrance && place.room != SignatureRoom.NONE && place.bigScale != null
}

/**
 * The signature under the card: the words, with "Signature" above and the explanation below. A year
 * face and a closing card hide it; without an entrance it fades in when [resting].
 * [progress] is how far the card has slid from the middle to its resting place.
 */
@Composable
internal fun SignatureLine(
    shown: ShownSignature,
    state: CardOverlayUiState.Open,
    resting: Boolean,
    progress: () -> Float,
) {
    val closing = state.closing
    val visible = !closing && state.year == null
    val line = shown.line
    val place = shown.place
    if (place.room == SignatureRoom.NONE) return
    val entering = line.entrance && place.bigScale != null
    LaunchedEffect(line, line.replays) { if (line.replays > 0 && place.swells) line.runSwell() }
    val fade = tween<Float>(if (closing) SignatureLineSpec.CLOSE_FADE_MILLIS else OverlaySpec.NOTE_FADE_MILLIS)
    AnimatedVisibility(
        visible = visible && (resting || entering),
        // An entrance has its own way in; a fade over it would hide its first letters.
        enter = if (entering && line.seconds < SignatureMotion.ENTRANCE_SECONDS) EnterTransition.None else fadeIn(fade),
        exit = fadeOut(fade),
        modifier = Modifier.offset(place.rest.x, place.rest.y).width(place.width),
    ) {
        LineBlock(shown.signature, line, place, entering, Modifier.travel(line, place, entering, closing, progress))
    }
}

/** From under the lifted card to under the resting one as the card slides, and the swell of a replay. */
private fun Modifier.travel(
    line: SignatureLineState,
    place: SignaturePlace,
    entering: Boolean,
    closing: Boolean,
    progress: () -> Float,
) = graphicsLayer {
    // Read when drawn; a closing card leaves the line where it was.
    if (!closing) line.travelled = progress()
    val away = if (entering) 1f - line.travelled else 0f
    val big = place.bigScale ?: 1f
    translationX = place.bigShift.x.toPx() * away
    // The big line's top stays under the lifted card, however large it is.
    translationY = (place.bigShift.y.toPx() + size.height * (big - 1f) / 2) * away
    val scale = lerp(1f, big, away) * SignatureMotion.swell(line.sinceTap)
    scaleX = scale
    scaleY = scale
}

/** The line's three rows as one element: what a screen reader reads and what a tap plays. */
@Composable
private fun LineBlock(
    signature: Signature,
    line: SignatureLineState,
    place: SignaturePlace,
    entering: Boolean,
    modifier: Modifier,
) {
    val feedback = LocalCardFeedback.current
    val sound = signature.sound?.takeIf(feedback::hasSignature)
    val description = stringResource(Res.string.signature_description, signature.words, signature.note)
    val playLabel = stringResource(Res.string.signature_play)
    Column(
        modifier =
            modifier
                .testTag("card-signature-line")
                .clearAndSetSemantics {
                    contentDescription = description
                    traversalIndex = OverlaySpec.NOTE_ORDER - SignatureLineSpec.TRAVERSAL_BEFORE_HINT
                    if (sound != null) {
                        role = Role.Button
                        onClick(playLabel) {
                            line.replay(sound)
                            true
                        }
                    }
                }.then(
                    if (sound != null) {
                        Modifier.clickable(onClickLabel = playLabel, role = Role.Button) { line.replay(sound) }
                    } else {
                        // Nothing to play, and the tap must not reach the scrim, which puts the card down.
                        Modifier.pointerInput(Unit) { detectTapGestures { } }
                    },
                ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val heights = signatureHeights()
        Label(sound != null, Modifier.height(heights.label).entranceAlpha(entering) { labelAlpha(line.seconds) })
        Words(signature.words, signature.style, line, place.width, entering)
        if (place.room != SignatureRoom.WORDS) {
            val measurer = rememberTextMeasurer()
            val style = noteStyle()
            Text(
                text = signature.note,
                modifier = Modifier.height(heights.note).entranceAlpha(entering) { noteAlpha(line.seconds) },
                style = style.copy(fontSize = fitted(measurer, listOf(signature.note), style, place.width)),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private fun Modifier.entranceAlpha(
    entering: Boolean,
    alpha: SignatureMotion.() -> Float,
) = if (entering) graphicsLayer { this.alpha = SignatureMotion.alpha() } else this

@Composable
private fun Label(
    speaker: Boolean,
    modifier: Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(SignatureLineSpec.IconGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (speaker) {
            Icon(
                SpeakerIcon,
                contentDescription = null,
                modifier = Modifier.size(SignatureLineSpec.Icon),
                tint = TableTokens.FoilBright,
            )
        }
        Text(
            text = stringResource(Res.string.signature_label).uppercase(),
            style =
                TextStyle(
                    fontFamily = TableTokens.CardFont,
                    fontWeight = FontWeight.Black,
                    fontSize = SignatureLineSpec.Label,
                    lineHeight = SignatureLineSpec.LabelHeight,
                    letterSpacing = SignatureLineSpec.LabelSpacing,
                ),
            color = TableTokens.FoilBright,
            maxLines = 1,
        )
    }
}

/** The words on one line, smaller if they don't fit, each part moving as [style] says. */
@Composable
private fun Words(
    words: String,
    style: SignatureStyle,
    line: SignatureLineState,
    width: Dp,
    entering: Boolean,
) {
    val parts = remember(words, style) { SignatureParts.of(words, style) }
    val measurer = rememberTextMeasurer()
    val text =
        TextStyle(
            fontFamily = TableTokens.CardFont,
            fontWeight = FontWeight.Black,
            fontSize = SignatureLineSpec.Words,
            lineHeight = SignatureLineSpec.WordsHeight,
        )
    // A lone space has no width in a Text of its own; a no-break space has.
    val shown = parts.map { it.text.replace(' ', '\u00A0') }
    val size = fitted(measurer, shown, text, width)
    Row(Modifier.height(signatureHeights().words), verticalAlignment = Alignment.CenterVertically) {
        parts.forEachIndexed { i, part ->
            Text(
                text = shown[i],
                modifier =
                    Modifier.graphicsLayer {
                        val replayed = SignatureMotion.replay(style, part, line.sinceTap)
                        val tapped = line.sinceTap < SignatureMotion.REPLAY_SECONDS
                        val pose =
                            if (entering) SignatureMotion.entrance(style, part, line.seconds) else PartPose()
                        alpha = pose.alpha
                        translationY = (if (tapped) replayed.dy else pose.dy).dp.toPx()
                        scaleX = pose.scale
                        scaleY = pose.scale
                    },
                style = text.copy(fontSize = size),
                color = TableTokens.FoilBright,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** [style]'s font size, made smaller until [parts] side by side fit in [width]. */
@Composable
private fun fitted(
    measurer: TextMeasurer,
    parts: List<String>,
    style: TextStyle,
    width: Dp,
): TextUnit {
    val density = LocalDensity.current
    return remember(parts, style, width, density) {
        val wanted = parts.sumOf { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width }
        val there = with(density) { width.toPx() }
        if (wanted <= there) style.fontSize else style.fontSize * (there / wanted * SignatureLineSpec.FIT_MARGIN)
    }
}

@Composable
private fun noteStyle() =
    TextStyle(
        fontFamily = TableTokens.CardFont,
        fontSize = SignatureLineSpec.Note,
        lineHeight = SignatureLineSpec.NoteHeight,
    )

/** The hint's line height, shared with the room the line needs. */
internal val HintLineHeight = 15.4.sp

/** The demo's speaker with two waves. */
private val SpeakerIcon: ImageVector by lazy {
    ImageVector
        .Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .apply {
            addPath(
                PathParser().parsePathString("M4 9.5v5h3.5L12 18.5v-13L7.5 9.5z").toNodes(),
                fill = SolidColor(Color.Black),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
            )
            addPath(
                PathParser().parsePathString("M15.5 9a4 4 0 0 1 0 6M18 6.5a8 8 0 0 1 0 11").toNodes(),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
            )
        }.build()
}

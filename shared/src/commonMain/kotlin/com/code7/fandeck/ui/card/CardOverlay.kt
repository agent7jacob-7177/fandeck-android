@file:Suppress("TooManyFunctions") // one small composable per part of the overlay keeps each function short

package com.code7.fandeck.ui.card

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.code7.fandeck.data.model.Signature
import com.code7.fandeck.domain.table.key
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.overlay_back_on_table
import com.code7.fandeck.resources.overlay_back_to_today
import com.code7.fandeck.resources.overlay_close
import com.code7.fandeck.resources.overlay_failed
import com.code7.fandeck.resources.overlay_loading
import com.code7.fandeck.resources.overlay_share
import com.code7.fandeck.resources.overlay_tap_year
import com.code7.fandeck.ui.feedback.FeedbackEvent
import com.code7.fandeck.ui.feedback.LocalCardFeedback
import com.code7.fandeck.ui.layout.TabletWidth
import com.code7.fandeck.ui.layout.safeAreaPadding
import com.code7.fandeck.ui.layout.tabletArea
import com.code7.fandeck.ui.pin.LocalPinControl
import com.code7.fandeck.ui.pin.PinButton
import com.code7.fandeck.ui.pin.PinSource
import com.code7.fandeck.ui.pin.PinState
import com.code7.fandeck.ui.pin.PinStatusLine
import com.code7.fandeck.ui.platform.BackHandler
import com.code7.fandeck.ui.platform.blurSupported
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.code7.fandeck.ui.theme.TableTokens
import com.code7.fandeck.ui.theme.rememberReduceMotion
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/**
 * Where a card lies on the table: its bounds in root pixels before its tilt, and the tilt in
 * degrees. The overlay lifts a card from its spot and drops it back onto one.
 */
data class CardSpot(
    val bounds: Rect,
    val rotation: Float,
)

/** What the overlay's controls do. [dropped] is called once a closed card has landed on the table. */
class CardOverlayActions(
    val selectYear: (Int) -> Unit,
    val backToToday: () -> Unit,
    val close: () -> Unit,
    val pin: () -> Unit,
    val dropped: () -> Unit,
    val share: () -> Unit = {},
)

/** Sizes and timings from `main.html` screens 4–7 (`.lift`, `.toleft`, `.rail`, `.drop`); CSS px are dp. */
internal object OverlaySpec {
    // `.lift`: from the card's spot to the middle, straightened and scaled to 1.45.
    const val LIFT_MILLIS = 1600
    const val LIFT_SCALE = 1.45f
    val LiftRise = 4.dp
    val LiftEasing = CubicBezierEasing(0.2f, 0.75f, 0.2f, 1f)

    // Lifted from search: the mockup's start pose, relative to the lifted pose.
    val SearchOffsetX = (-37).dp
    val SearchOffsetY = (-130).dp
    const val SEARCH_ROTATION = -5f
    const val SEARCH_SCALE = 0.62f

    // `.toleft`: the card slides to the left edge at its rest size, below the bar.
    const val SLIDE_MILLIS = 1000
    val SlideEasing = CubicBezierEasing(0.3f, 0.8f, 0.3f, 1f)
    val RestLeft = 8.dp

    // Mockup (task 848): the rail's line sits at this fraction of the width, and the resting card
    // grows into the room left of the year column, up to [MAX_REST_SCALE].
    const val LINE_FRACTION = 0.75f
    const val MAX_REST_SCALE = 2f

    /** From the rail's left edge to the middle of its line. */
    val LineInset = 38.dp
    val CardRailGap = 4.dp

    /** Kept free under the resting card for the note or "Back to today". */
    val UnderCardRoom = 100.dp
    val BackGap = 14.dp
    val NoteGap = 18.dp
    val RestTop = 88.dp

    // `.rail` and the rows' entrance (rows start once the card has slid left).
    val RailTop = 72.dp
    val RailEnd = 6.dp
    val RailBottom = 20.dp
    const val RAIL_DELAY_MILLIS = 1000

    // `.cbar`: three round buttons; 44px in the mockup, 48dp touch targets here.
    val BarTop = 4.dp
    val BarSide = 6.dp
    val BarGap = 6.dp
    val Button = 48.dp
    val Glyph = 22.dp
    const val BUTTON_FILL = 0.10f
    const val BUTTON_LINE = 0.14f

    // `.backto` and `.tapnote`, under the card.
    val BackWidth = 178.dp
    val BackHeight = 48.dp
    val BackGlyph = 16.dp
    const val BACK_FILL = 0.7f
    const val BACK_LINE = 0.5f
    const val NOTE_FADE_MILLIS = 500

    // Large text (see ReadableCard.LARGE_TEXT_SCALE): the card rests on top, the rail below it across the screen.
    val StackTop = 60.dp
    val StackGap = 8.dp
    val StackUnder = 68.dp

    // Table blur and scrim (`.blurhold`, `.scrim`): in at .2s over .6s. The mockup clears them at
    // 1.5s over .7s, so the table could not be used for 2.2s after a close (T12 review);
    // they clear from the moment the card lands (70% of the drop) over .5s, usable after 1.55s.
    val Blur = 6.dp
    const val DIM_DELAY_MILLIS = 200
    const val DIM_MILLIS = 600
    const val UNDIM_DELAY_MILLIS = 1050L
    const val UNDIM_MILLIS = 500

    /**
     * The scrim is the felt's edge colour (`TableTokens.FeltEdge`). The mockup's 62% leaves the
     * rail's grey text at 3.1:1 where the rail lies over a blurred white card or the linen; at 75%
     * every rail colour reads at 4.8:1 or more over white (T18 contrast pass, `ContrastTest`).
     */
    const val SCRIM_ALPHA = 0.75f
    const val FADE_MILLIS = 300

    // `.drop`: 1.5s; the card reaches its spot at 70% and fades out by 82%.
    const val DROP_MILLIS = 1500
    const val DROP_TRAVEL_END = 0.7f
    const val DROP_FADE_END = 0.82f
    val DropEasing = CubicBezierEasing(0.5f, 0f, 0.6f, 1f)

    // Shadow: `drop-shadow(0 30px 40px)` lifted, `(0 22px 26px)` at rest, `(0 4px 5px)` landing.
    val LiftElevation = 30.dp
    val RestElevation = 22.dp
    val LandElevation = 4.dp

    /** TalkBack reads the bar, the card, the "Tap a year" note, the rail, then "Back to today". */
    const val BACK_ORDER = 3f
    const val NOTE_ORDER = 1.5f

    // `.toast.t7`.
    const val TOAST_DELAY_MILLIS = 400L
    const val TOAST_MILLIS = 4_000L
    val ToastBottom = 76.dp
    const val TOAST_FILL = 0.86f
    const val TOAST_LINE = 0.35f
}

/** How far the card has got: lifting, sliding left, resting beside the rail, or dropping. */
internal enum class Stage { LIFT, SLIDE, REST, DROP }

/** Centre (px, in the overlay's area), scale and tilt of the big card. */
internal data class Pose(
    val x: Float,
    val y: Float,
    val scale: Float,
    val rotation: Float,
) {
    fun lerpTo(
        other: Pose,
        t: Float,
    ) = Pose(lerp(x, other.x, t), lerp(y, other.y, t), lerp(scale, other.scale, t), lerp(rotation, other.rotation, t))
}

/**
 * Where the resting card (its top left corner), the note or "Back to today" under it, and the
 * rail go: side by side as in the mockup, or, for large text, stacked: the card on top in the
 * middle and the rail across the screen under it, where its text has room to grow.
 */
internal class RestLayout(
    val card: DpOffset,
    val note: DpOffset,
    val back: DpOffset,
    val rail: PaddingValues,
    val cardScale: Float = 1f,
)

internal fun restLayout(
    width: Dp,
    height: Dp,
    stacked: Boolean,
): RestLayout {
    if (!stacked) {
        // Narrow screens: the line gives way before the card is covered.
        val railStart =
            (width * OverlaySpec.LINE_FRACTION - OverlaySpec.LineInset)
                .coerceAtLeast(OverlaySpec.RestLeft + BigCardSize.Width + OverlaySpec.CardRailGap)
        val widthFit = (railStart - OverlaySpec.RestLeft - OverlaySpec.CardRailGap) / BigCardSize.Width
        val heightFit = (height - OverlaySpec.RestTop - OverlaySpec.UnderCardRoom) / BigCardSize.Height
        val scale = minOf(widthFit, heightFit, OverlaySpec.MAX_REST_SCALE).coerceAtLeast(1f)
        val cardWidth = BigCardSize.Width * scale
        val bottom = OverlaySpec.RestTop + BigCardSize.Height * scale
        return RestLayout(
            card = DpOffset(OverlaySpec.RestLeft, OverlaySpec.RestTop),
            note = DpOffset(OverlaySpec.RestLeft, bottom + OverlaySpec.NoteGap),
            back =
                DpOffset(
                    OverlaySpec.RestLeft + (cardWidth - OverlaySpec.BackWidth) / 2,
                    bottom + OverlaySpec.BackGap,
                ),
            cardScale = scale,
            rail =
                PaddingValues(
                    railStart,
                    OverlaySpec.RailTop,
                    OverlaySpec.RailEnd,
                    OverlaySpec.RailBottom,
                ),
        )
    }
    val left = ((width - BigCardSize.Width) / 2).coerceAtLeast(0.dp)
    val under = OverlaySpec.StackTop + BigCardSize.Height + OverlaySpec.StackGap
    return RestLayout(
        card = DpOffset(left, OverlaySpec.StackTop),
        note = DpOffset(left, under),
        back = DpOffset(left + (BigCardSize.Width - OverlaySpec.BackWidth) / 2, under),
        rail =
            PaddingValues(
                start = OverlaySpec.RestLeft,
                top = under + OverlaySpec.StackUnder,
                end = OverlaySpec.RestLeft,
                bottom = OverlaySpec.RailBottom,
            ),
    )
}

/** The card's poses in an area of [width] × [height] px; at rest its top left corner is at [restAt] (dp). */
internal class OverlayGeometry(
    val width: Float,
    val height: Float,
    private val density: Float,
    private val restAt: DpOffset = DpOffset(OverlaySpec.RestLeft, OverlaySpec.RestTop),
    private val restScale: Float = 1f,
) {
    private val cardWidth = BigCardSize.Width.value * density
    private val cardHeight = BigCardSize.Height.value * density

    /** In the middle, at 1.45 or as large as fits. */
    val lift: Pose
        get() {
            val margin = OverlaySpec.RestLeft.value * density * 2
            val fit = minOf((width - margin) / cardWidth, (height - margin) / cardHeight)
            val scale = minOf(OverlaySpec.LIFT_SCALE, fit).coerceAtLeast(restScale)
            return Pose(width / 2, height / 2 - OverlaySpec.LiftRise.value * density, scale, 0f)
        }

    /** Beside the rail (or above it), at rest size. */
    val rest: Pose
        get() =
            Pose(
                restAt.x.value * density + cardWidth * restScale / 2,
                restAt.y.value * density + cardHeight * restScale / 2,
                restScale,
                0f,
            )

    /** Where a card from search starts its lift (its spot is on another screen). */
    val fromSearch: Pose
        get() =
            lift.let {
                Pose(
                    it.x + OverlaySpec.SearchOffsetX.value * density,
                    it.y + OverlaySpec.SearchOffsetY.value * density,
                    OverlaySpec.SEARCH_SCALE,
                    OverlaySpec.SEARCH_ROTATION,
                )
            }

    /** A table card's [spot], seen from an area whose top left corner is at [areaOrigin] in the root. */
    fun pose(
        spot: CardSpot,
        areaOrigin: Offset,
    ) = Pose(
        spot.bounds.center.x - areaOrigin.x,
        spot.bounds.center.y - areaOrigin.y,
        spot.bounds.width / cardWidth,
        spot.rotation,
    )
}

/** The drop's travel (0 to 1) at time [t] of the drop. */
internal fun dropTravel(t: Float): Float =
    OverlaySpec.DropEasing.transform((t / OverlaySpec.DROP_TRAVEL_END).coerceIn(0f, 1f))

/** The dropping card's opacity: whole until it lands, then gone by 82%. */
internal fun dropAlpha(t: Float): Float {
    val fade = (t - OverlaySpec.DROP_TRAVEL_END) / (OverlaySpec.DROP_FADE_END - OverlaySpec.DROP_TRAVEL_END)
    return 1f - OverlaySpec.DropEasing.transform(fade.coerceIn(0f, 1f))
}

/**
 * The card lifted off the table (`main.html` screens 4–7) over the [table], which it blurs
 * (API 31+) and dims while a card is up. The card lifts from [origin] (or, when null, from where
 * the search results lie) to the middle, then slides left as the career rail fills in. Tapping a
 * year turns the card; closing turns it back and drops it onto [target], its spot on the table.
 * With [reduceMotion] the card and the dim fade in and out instead.
 *
 * [signature] is the open athlete's, null for a player without one (CARD_FEEL section 5): its line lies
 * under the card and its sound plays.
 *
 * [table] is told whether it is covered, so it can hide its top bar and keep TalkBack off it.
 */
@Composable
fun CardOverlay(
    state: CardOverlayUiState,
    actions: CardOverlayActions,
    modifier: Modifier = Modifier,
    origin: CardSpot? = null,
    target: CardSpot? = null,
    reduceMotion: Boolean = rememberReduceMotion(),
    shareEnabled: Boolean = CardOverlayViewModel.SHARE_ENABLED,
    signature: Signature? = null,
    table: @Composable (covered: Boolean) -> Unit,
) {
    val open = state !is CardOverlayUiState.Closed
    val closing = (state as? CardOverlayUiState.Open)?.closing == true
    val currentActions by rememberUpdatedState(actions)
    val feedback = LocalCardFeedback.current
    var landedName by remember { mutableStateOf<String?>(null) }
    val dim =
        rememberDim(state, reduceMotion) { name ->
            feedback.play(FeedbackEvent.PUT_DOWN)
            landedName = name
            currentActions.dropped()
        }
    BackHandler(enabled = open && !closing) { currentActions.close() }

    Box(modifier.fillMaxSize()) {
        val blur = OverlaySpec.Blur * dim.value
        Box(
            Modifier
                .fillMaxSize()
                .then(
                    if (blurSupported &&
                        blur > 0.dp
                    ) {
                        Modifier.blur(blur)
                    } else {
                        Modifier
                    },
                ).then(if (open) Modifier.clearAndSetSemantics {} else Modifier),
        ) { table(open) }
        if (open || dim.value > 0f) Scrim(dim.value, tappable = open && !closing, onTap = { currentActions.close() })
        // The lifted card and its controls use the dark colours in both themes: they lie on the dimmed table.
        FanDeckTheme(darkTheme = true) {
            when (state) {
                CardOverlayUiState.Closed -> {
                    Unit
                }

                is CardOverlayUiState.Loading -> {
                    Waiting(failed = false, onClose = { currentActions.close() })
                }

                is CardOverlayUiState.Failed -> {
                    Waiting(failed = true, onClose = { currentActions.close() })
                }

                is CardOverlayUiState.Open -> {
                    val line = rememberSignatureLine(state.athlete.key)
                    SignatureSoundEffects(state, signature?.sound, line.moment) { line.entrance = true }
                    val placement = Placement(origin, target)
                    val shown = signature?.let { it to line }
                    Lifted(state, currentActions, placement, reduceMotion, shareEnabled, shown)
                }
            }
            LandedToast(landedName, onDone = { landedName = null })
        }
    }
}

/**
 * The table's blur and dim (0 to 1): in as a card opens; out once a closing card has landed, after
 * which [onLanded] gets the athlete's name.
 */
@Composable
private fun rememberDim(
    state: CardOverlayUiState,
    reduceMotion: Boolean,
    onLanded: (String) -> Unit,
): Animatable<Float, *> {
    val open = state !is CardOverlayUiState.Closed
    val closingName = (state as? CardOverlayUiState.Open)?.takeIf { it.closing }?.athlete?.name
    val landed by rememberUpdatedState(onLanded)
    val dim = remember { Animatable(0f) }
    LaunchedEffect(open, closingName) {
        when {
            closingName != null -> {
                if (!reduceMotion) delay(OverlaySpec.UNDIM_DELAY_MILLIS)
                dim.animateTo(0f, tween(if (reduceMotion) OverlaySpec.FADE_MILLIS else OverlaySpec.UNDIM_MILLIS))
                landed(closingName)
            }

            open -> {
                val delayMillis = if (reduceMotion) 0 else OverlaySpec.DIM_DELAY_MILLIS
                dim.animateTo(1f, tween(OverlaySpec.DIM_MILLIS, delayMillis = delayMillis))
            }

            else -> {
                dim.animateTo(0f, tween(OverlaySpec.FADE_MILLIS))
            }
        }
    }
    return dim
}

/** Where the card comes from and where it goes back to. */
private class Placement(
    val origin: CardSpot?,
    val target: CardSpot?,
)

@Composable
private fun Scrim(
    alpha: Float,
    tappable: Boolean,
    onTap: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(TableTokens.FeltEdge.copy(alpha = OverlaySpec.SCRIM_ALPHA * alpha))
            .then(
                // Swallows taps so the table under it can't be used; a tap on the scrim puts the card down.
                if (tappable) Modifier.pointerInput(Unit) { detectTapGestures { onTap() } } else Modifier,
            ),
    )
}

@Stable
private class CardMotion(
    start: Stage,
) {
    var stage by mutableStateOf(start)
    val time = Animatable(0f)
    var dropFrom by mutableStateOf<Pose?>(null)
    val fade = Animatable(0f)

    fun pose(
        geometry: OverlayGeometry,
        origin: Pose,
        target: Pose?,
    ): Pose {
        val t = time.value
        return when (stage) {
            Stage.LIFT -> origin.lerpTo(geometry.lift, t)
            Stage.SLIDE -> geometry.lift.lerpTo(geometry.rest, t)
            Stage.REST -> geometry.rest
            Stage.DROP -> (dropFrom ?: geometry.rest).let { from -> from.lerpTo(target ?: from, dropTravel(t)) }
        }
    }

    /** How far the card has slid from the middle to its resting place. */
    fun slid(): Float =
        when (stage) {
            Stage.LIFT -> 0f
            Stage.SLIDE -> time.value
            Stage.REST, Stage.DROP -> 1f
        }

    fun elevation(): Dp {
        val t = time.value
        return when (stage) {
            Stage.LIFT -> {
                androidx.compose.ui.unit
                    .lerp(TableTokens.RestElevation, OverlaySpec.LiftElevation, t)
            }

            Stage.SLIDE -> {
                androidx.compose.ui.unit
                    .lerp(OverlaySpec.LiftElevation, OverlaySpec.RestElevation, t)
            }

            Stage.REST -> {
                OverlaySpec.RestElevation
            }

            Stage.DROP -> {
                androidx.compose.ui.unit.lerp(
                    OverlaySpec.RestElevation,
                    OverlaySpec.LandElevation,
                    dropTravel(t),
                )
            }
        }
    }
}

@Composable
private fun Lifted(
    state: CardOverlayUiState.Open,
    actions: CardOverlayActions,
    placement: Placement,
    reduceMotion: Boolean,
    shareEnabled: Boolean,
    signature: Pair<Signature, SignatureLineState>?,
) {
    var areaOrigin by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .safeAreaPadding()
            // A tablet keeps the card and its rail together in the middle.
            .tabletArea(TabletWidth.Card, TabletWidth.CardHeight)
            .onGloballyPositioned { areaOrigin = it.positionInRoot() }
            .semantics { paneTitle = state.athlete.name },
    ) {
        val density = LocalDensity.current.density
        // Large text: the rail's words need more width than the side of the card leaves.
        val layout = restLayout(maxWidth, maxHeight, stacked = largeText())
        val geometry =
            OverlayGeometry(
                constraints.maxWidth.toFloat(),
                constraints.maxHeight.toFloat(),
                density,
                layout.card,
                layout.cardScale,
            )
        val motion = remember(state.athlete.key) { CardMotion(if (reduceMotion) Stage.REST else Stage.LIFT) }
        TurnFeedback(state)
        val origin = placement.origin?.let { geometry.pose(it, areaOrigin) } ?: geometry.fromSearch
        val target = placement.target?.let { geometry.pose(it, areaOrigin) }
        CardMotionEffects(motion, state, reduceMotion) { motion.pose(geometry, origin, target) }

        val resting = motion.stage == Stage.REST && !state.closing
        val shown = shownSignature(signature, state, layout, geometry, maxHeight, reduceMotion)
        LiftedCard(state, motion, reduceMotion, hasTarget = target != null, shown?.takeIf { it.movesCard }) {
            motion.pose(geometry, origin, target)
        }
        if (!state.closing && motion.stage >= Stage.SLIDE) {
            CareerRail(
                rows = state.rows,
                selectedYear = state.year,
                onSelectYear = actions.selectYear,
                modifier = railModifier(layout.rail),
                startDelayMillis = if (reduceMotion) 0 else OverlaySpec.RAIL_DELAY_MILLIS,
                markedYears = state.marks.rowYears,
            )
        }
        if (!state.closing) {
            MarksAnnouncement(state, resting)
            TopControls(
                athleteKey = state.athlete.key,
                pin = state.pin,
                shareEnabled = shareEnabled,
                actions = actions,
                modifier = Modifier.semantics { traversalIndex = 0f },
            )
        }
        shown?.let { SignatureLine(it, state, resting, progress = motion::slid) }
        UnderCard(state, visible = resting, layout = layout, place = shown?.place, actions.backToToday)
    }
}

/** The line to draw, or null: what is new and not on the card takes its place (CARD_FEEL section 3). */
@Composable
private fun shownSignature(
    signature: Pair<Signature, SignatureLineState>?,
    state: CardOverlayUiState.Open,
    layout: RestLayout,
    geometry: OverlayGeometry,
    height: Dp,
    reduceMotion: Boolean,
): ShownSignature? {
    if (signature == null || notesLine(state.marks.offCard) != null) return null
    val place = signaturePlace(layout, geometry, height, largeText(), reduceMotion)
    return ShownSignature(signature.first, signature.second, place)
}

/** Plays `TURN` as the card turns to a year's face or back. */
@Composable
private fun TurnFeedback(state: CardOverlayUiState.Open) {
    val feedback = LocalCardFeedback.current
    var previousYear by remember(state.athlete.key) { mutableStateOf(state.year) }
    LaunchedEffect(state.athlete.key, state.year) {
        if (state.year != previousYear) {
            previousYear = state.year
            feedback.play(FeedbackEvent.TURN)
        }
    }
}

/**
 * The signature line's places: under the resting card, and, for the entrance, under the lifted one.
 * The stacked layout has only the gap above the rail; otherwise the room is what is left of [height].
 */
@Composable
private fun signaturePlace(
    layout: RestLayout,
    geometry: OverlayGeometry,
    height: Dp,
    stacked: Boolean,
    reduceMotion: Boolean,
): SignaturePlace {
    val density = LocalDensity.current.density
    val heights = signatureHeights()
    val width = BigCardSize.Width * layout.cardScale
    val restBottom = layout.card.y + BigCardSize.Height * layout.cardScale
    val top = restBottom + SignatureLineSpec.Gap
    val aboveRail = OverlaySpec.StackGap + OverlaySpec.StackUnder - SignatureLineSpec.Gap
    val free = if (stacked) minOf(height - top, aboveRail) else height - top
    val lift = geometry.lift
    val liftBottom = (lift.y / density).dp + BigCardSize.Height * (lift.scale / 2)
    val bigFit = (height - liftBottom - SignatureLineSpec.Gap) / heights.short
    val bigScale =
        minOf(SignatureLineSpec.BIG_SCALE, bigFit, (geometry.width / density).dp / width)
            .takeIf { !reduceMotion && it >= SignatureLineSpec.MIN_BIG_SCALE }
    val middle = (geometry.width / density / 2).dp
    return SignaturePlace(
        rest = DpOffset(layout.card.x, top),
        width = width,
        room = heights.room(free),
        bigScale = bigScale,
        bigShift = DpOffset(middle - layout.card.x - width / 2, liftBottom - restBottom),
        swells = !reduceMotion,
    )
}

private fun railModifier(padding: PaddingValues) =
    Modifier
        .fillMaxSize()
        .padding(padding)
        .semantics { traversalIndex = OverlaySpec.BACK_ORDER - 1f }

/**
 * Names what changed for a screen reader, once the card is at rest, and plays `ALERT_LANDED` when the
 * card was opened from an alert (CARD_FEEL section 3). Saved, so a screen turn does not play it again.
 */
@Composable
private fun MarksAnnouncement(
    state: CardOverlayUiState.Open,
    resting: Boolean,
) {
    val line = markLine(state.marks)
    val feedback = LocalCardFeedback.current
    var landed by rememberSaveable(state.athlete.key, state.marks) { mutableStateOf(false) }
    val fromAlert = state.fromAlert && line != null
    LaunchedEffect(resting, fromAlert) {
        if (resting && fromAlert && !landed) {
            landed = true
            feedback.play(FeedbackEvent.ALERT_LANDED)
        }
    }
    if (line != null && resting) {
        Box(
            Modifier
                .size(1.dp)
                .testTag("card-marks-line")
                .semantics {
                    contentDescription = line
                    liveRegion = LiveRegionMode.Polite
                },
        )
    }
}

/** Runs the lift and slide when a card opens, and the drop (or the fade) when it closes. */
@Composable
private fun CardMotionEffects(
    motion: CardMotion,
    state: CardOverlayUiState.Open,
    reduceMotion: Boolean,
    currentPose: () -> Pose,
) {
    val feedback = LocalCardFeedback.current
    // Saved, so a card that is up when the screen turns is not picked up again.
    var pickedUp by rememberSaveable(state.athlete.key) { mutableStateOf(false) }
    LaunchedEffect(motion) {
        if (!pickedUp) feedback.play(FeedbackEvent.PICK_UP)
        pickedUp = true
        if (reduceMotion) {
            motion.fade.animateTo(1f, tween(OverlaySpec.FADE_MILLIS))
            return@LaunchedEffect
        }
        motion.fade.snapTo(1f)
        motion.time.animateTo(1f, tween(OverlaySpec.LIFT_MILLIS, easing = OverlaySpec.LiftEasing))
        motion.stage = Stage.SLIDE
        motion.time.snapTo(0f)
        motion.time.animateTo(1f, tween(OverlaySpec.SLIDE_MILLIS, easing = OverlaySpec.SlideEasing))
        motion.stage = Stage.REST
    }
    LaunchedEffect(motion, state.closing) {
        if (!state.closing) return@LaunchedEffect
        if (reduceMotion) {
            motion.fade.animateTo(0f, tween(OverlaySpec.FADE_MILLIS))
            return@LaunchedEffect
        }
        motion.dropFrom = currentPose()
        motion.stage = Stage.DROP
        motion.time.snapTo(0f)
        motion.time.animateTo(1f, tween(OverlaySpec.DROP_MILLIS, easing = LinearEasing))
    }
}

@Composable
private fun LiftedCard(
    state: CardOverlayUiState.Open,
    motion: CardMotion,
    reduceMotion: Boolean,
    hasTarget: Boolean,
    movedBy: ShownSignature?,
    pose: () -> Pose,
) {
    val beats = movedBy?.signature?.let { SignatureParts.of(it.words, it.style).size } ?: 0
    BigCard(
        athlete = state.athlete,
        sport = state.sport,
        year = state.year,
        elevation = motion.elevation(),
        reduceMotion = reduceMotion,
        marks = state.marks,
        modifier =
            Modifier
                .semantics { traversalIndex = OverlaySpec.BACK_ORDER - 2f }
                .graphicsLayer {
                    val p = pose()
                    translationX = p.x - size.width / 2
                    translationY = p.y - size.height / 2
                    scaleX = p.scale
                    scaleY = p.scale
                    rotationZ = p.rotation
                    if (movedBy != null && motion.stage != Stage.DROP) {
                        val style = movedBy.signature.style
                        val nudge = SignatureCardMotion.nudge(style, movedBy.line.seconds, beats)
                        translationX += nudge.dx.dp.toPx()
                        translationY += nudge.dy.dp.toPx()
                        rotationZ += nudge.rotation
                        scaleX += nudge.grow
                        scaleY += nudge.grow
                    }
                    alpha =
                        when {
                            motion.stage != Stage.DROP -> motion.fade.value
                            hasTarget -> dropAlpha(motion.time.value)
                            else -> 1f - motion.time.value // nowhere to land: it fades where it is
                        }
                },
    )
}

/**
 * Close on the left; pin and (behind a flag) share on the right (`.cbar`). The pin button steps
 * the card's pin, and the line that names the new state lies under it for a moment.
 */
@Composable
private fun TopControls(
    athleteKey: String,
    pin: PinState,
    shareEnabled: Boolean,
    actions: CardOverlayActions,
    modifier: Modifier = Modifier,
) {
    val control = LocalPinControl.current
    Box(modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = OverlaySpec.BarSide, end = OverlaySpec.BarSide, top = OverlaySpec.BarTop),
            horizontalArrangement = Arrangement.spacedBy(OverlaySpec.BarGap),
        ) {
            RoundButton(
                CloseIcon,
                stringResource(Res.string.overlay_close),
                on = false,
                onClick = actions.close,
                modifier = Modifier.testTag("card-close-button"),
            )
            Spacer(Modifier.weight(1f))
            PinButton(
                state = control.stateOf(athleteKey, fallback = pin),
                onClick = actions.pin,
                modifier = Modifier.testTag("card-pin-button"),
            )
            if (shareEnabled) {
                RoundButton(
                    ShareIcon,
                    stringResource(Res.string.overlay_share),
                    on = false,
                    onClick = actions.share,
                )
            }
        }
        control.status?.takeIf { it.key == athleteKey && it.source == PinSource.BUTTON }?.let {
            PinStatusLine(
                it,
                Modifier
                    .align(
                        Alignment.TopEnd,
                    ).padding(top = OverlaySpec.BarTop + OverlaySpec.Button, end = OverlaySpec.BarSide),
            )
        }
    }
}

/** `.iconbtn.sm`, amber when [on] (`.iconbtn.on`). */
@Composable
private fun RoundButton(
    icon: ImageVector,
    label: String,
    on: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ink = MaterialTheme.colorScheme.onBackground
    Box(
        modifier =
            modifier
                .size(OverlaySpec.Button)
                .background(if (on) TableTokens.FoilBright else ink.copy(alpha = OverlaySpec.BUTTON_FILL), CircleShape)
                .border(1.dp, ink.copy(alpha = if (on) 0f else OverlaySpec.BUTTON_LINE), CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(OverlaySpec.Glyph),
            tint = if (on) TableTokens.WildcardInk else ink,
        )
    }
}

/**
 * Under the resting card: the hint (`.tapnote`) on the front, "Back to today" (`.backto`) on a year face.
 * What is new and not on the card itself takes the hint's place (CARD_FEEL section 3).
 */
@Composable
private fun UnderCard(
    state: CardOverlayUiState.Open,
    visible: Boolean,
    layout: RestLayout,
    place: SignaturePlace?,
    onBackToToday: () -> Unit,
) {
    val year = state.year
    val offCard = notesLine(state.marks.offCard)
    // With a signature line the hint sits below it, and is the first to go when there is no room.
    val line = place?.takeIf { it.room != SignatureRoom.NONE }
    val heights = signatureHeights()
    val noteY = line?.let { it.rest.y + heights.full + SignatureLineSpec.HintGap } ?: layout.note.y
    val fade = tween<Float>(OverlaySpec.NOTE_FADE_MILLIS)
    AnimatedVisibility(
        visible = visible && year == null && (line == null || line.room == SignatureRoom.ALL),
        enter = fadeIn(fade),
        exit = fadeOut(fade),
        modifier =
            Modifier
                .offset(layout.note.x, noteY)
                .width(BigCardSize.Width * layout.cardScale)
                .semantics { traversalIndex = OverlaySpec.NOTE_ORDER },
    ) {
        if (offCard != null) {
            NewsLine(offCard)
            return@AnimatedVisibility
        }
        Text(
            text = stringResource(Res.string.overlay_tap_year),
            style =
                TextStyle(
                    fontFamily = TableTokens.CardFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    lineHeight = HintLineHeight,
                ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
    AnimatedVisibility(
        visible = visible && year != null,
        enter = fadeIn(fade),
        exit = fadeOut(fade),
        modifier =
            Modifier
                .offset(layout.back.x, layout.back.y)
                .semantics { traversalIndex = OverlaySpec.BACK_ORDER },
    ) {
        BackToToday(onBackToToday)
    }
}

/** What is new and not on the card, in the gold of the marks. Screen readers get it from [MarksAnnouncement]. */
@Composable
private fun NewsLine(text: String) {
    val shape = RoundedCornerShape(OverlaySpec.BackHeight / 2)
    Text(
        text = text,
        modifier =
            Modifier
                .testTag("card-news-line")
                .background(ChangeMark.Tint, shape)
                .border(ChangeMark.Outline, ChangeMark.Gold, shape)
                .padding(horizontal = 12.dp, vertical = 5.dp)
                .clearAndSetSemantics {},
        style =
            TextStyle(
                fontFamily = TableTokens.CardFont,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                lineHeight = 15.4.sp,
            ),
        color = TableTokens.CardInk,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun BackToToday(onClick: () -> Unit) {
    val shape = RoundedCornerShape(OverlaySpec.BackHeight / 2)
    val amber = MaterialTheme.colorScheme.tertiary
    Row(
        modifier =
            Modifier
                // At least the mockup's size; larger text makes it grow rather than spill.
                .sizeIn(minWidth = OverlaySpec.BackWidth, minHeight = OverlaySpec.BackHeight)
                .testTag("card-back-to-today-button")
                .background(MaterialTheme.colorScheme.background.copy(alpha = OverlaySpec.BACK_FILL), shape)
                .border(1.dp, amber.copy(alpha = OverlaySpec.BACK_LINE), shape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(TurnIcon, contentDescription = null, modifier = Modifier.size(OverlaySpec.BackGlyph), tint = amber)
        Text(
            text = stringResource(Res.string.overlay_back_to_today),
            style = TextStyle(fontFamily = TableTokens.CardFont, fontWeight = FontWeight.Black, fontSize = 12.sp),
            color = amber,
        )
    }
}

/** While a live athlete loads, or when it could not be: a spinner or a note, and the close button. */
@Composable
private fun Waiting(
    failed: Boolean,
    onClose: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .safeAreaPadding()
            .tabletArea(TabletWidth.Card, TabletWidth.CardHeight),
    ) {
        Row(Modifier.padding(start = OverlaySpec.BarSide, top = OverlaySpec.BarTop)) {
            RoundButton(CloseIcon, stringResource(Res.string.overlay_close), on = false, onClick = onClose)
        }
        if (failed) {
            Text(
                text = stringResource(Res.string.overlay_failed),
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
        } else {
            val label = stringResource(Res.string.overlay_loading)
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center).semantics { contentDescription = label },
                color = MaterialTheme.colorScheme.tertiary,
            )
        }
    }
}

/** "Name is back on the table" (`.toast.t7`), shortly after the card has landed. */
@Composable
private fun LandedToast(
    name: String?,
    onDone: () -> Unit,
) {
    var shown by remember(name) { mutableStateOf(false) }
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(name) {
        if (name == null) return@LaunchedEffect
        delay(OverlaySpec.TOAST_DELAY_MILLIS)
        shown = true
        delay(OverlaySpec.TOAST_MILLIS)
        done()
    }
    if (name == null || !shown) return
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier.fillMaxSize().safeAreaPadding(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Text(
            text = stringResource(Res.string.overlay_back_on_table, name),
            modifier =
                Modifier
                    .padding(bottom = OverlaySpec.ToastBottom)
                    .background(colors.background.copy(alpha = OverlaySpec.TOAST_FILL), shape)
                    .border(1.dp, colors.tertiary.copy(alpha = OverlaySpec.TOAST_LINE), shape)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            style = TextStyle(fontFamily = TableTokens.CardFont, fontWeight = FontWeight.Black, fontSize = 12.5.sp),
            color = colors.onBackground,
            textAlign = TextAlign.Center,
        )
    }
}

private fun icon(block: ImageVector.Builder.() -> ImageVector.Builder): ImageVector =
    ImageVector
        .Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .block()
        .build()

private fun path(data: String) = PathParser().parsePathString(data).toNodes()

private val CloseIcon: ImageVector by lazy {
    icon {
        addPath(
            path("M6 6l12 12M18 6 6 18"),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.4f,
            strokeLineCap = StrokeCap.Round,
        )
    }
}

private val ShareIcon: ImageVector by lazy {
    icon {
        addPath(
            // The three dots of `.cbar`'s share glyph.
            path(
                "M8.6 12a2.6 2.6 0 1 1-5.2 0a2.6 2.6 0 1 1 5.2 0z" +
                    "M20.6 6a2.6 2.6 0 1 1-5.2 0a2.6 2.6 0 1 1 5.2 0z" +
                    "M20.6 18a2.6 2.6 0 1 1-5.2 0a2.6 2.6 0 1 1 5.2 0z",
            ),
            fill = SolidColor(Color.Black),
        )
        addPath(path("M8 11l8-4M8 13l8 4"), stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f)
    }
}

/** `.backto`'s two turning arrows. */
private val TurnIcon: ImageVector by lazy {
    icon {
        addPath(
            path("M4 12a8 8 0 0 1 14-5.3M20 12a8 8 0 0 1-14 5.3M18 3v4h-4M6 21v-4h4"),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.2f,
            strokeLineCap = StrokeCap.Round,
        )
    }
}

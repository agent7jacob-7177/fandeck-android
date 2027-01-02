@file:Suppress("TooManyFunctions") // one small composable per part of the table keeps each function short

package com.code7.fandeck.ui.table

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.user.TableSpot
import com.code7.fandeck.domain.table.CardPlacement
import com.code7.fandeck.domain.table.LayoutConfig
import com.code7.fandeck.domain.table.PlaceRect
import com.code7.fandeck.domain.table.evenSlots
import com.code7.fandeck.domain.table.hiddenShare
import com.code7.fandeck.domain.table.key
import com.code7.fandeck.domain.table.layoutTable
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.about_overflow
import com.code7.fandeck.resources.deck_overflow
import com.code7.fandeck.resources.interest_banner_show
import com.code7.fandeck.resources.interest_overflow
import com.code7.fandeck.resources.interest_overflow_why
import com.code7.fandeck.resources.interest_reset
import com.code7.fandeck.resources.sports_overflow
import com.code7.fandeck.resources.table_card_back_letter
import com.code7.fandeck.resources.table_cards
import com.code7.fandeck.resources.table_deal_again
import com.code7.fandeck.resources.table_dealt_random
import com.code7.fandeck.resources.table_dealt_random_hint
import com.code7.fandeck.resources.table_dismiss
import com.code7.fandeck.resources.table_empty
import com.code7.fandeck.resources.table_logo_end
import com.code7.fandeck.resources.table_logo_start
import com.code7.fandeck.resources.table_offline
import com.code7.fandeck.resources.table_offline_description
import com.code7.fandeck.resources.table_pick_up
import com.code7.fandeck.resources.table_search
import com.code7.fandeck.resources.table_tip
import com.code7.fandeck.ui.card.CardOverlay
import com.code7.fandeck.ui.card.CardOverlayActions
import com.code7.fandeck.ui.card.CardOverlayUiState
import com.code7.fandeck.ui.card.CardOverlayViewModel
import com.code7.fandeck.ui.card.CardSpot
import com.code7.fandeck.ui.feedback.FeedbackEvent
import com.code7.fandeck.ui.feedback.LocalCardFeedback
import com.code7.fandeck.ui.layout.safeAreaPadding
import com.code7.fandeck.ui.layout.safeTopPadding
import com.code7.fandeck.ui.layout.tabletWidth
import com.code7.fandeck.ui.pin.LocalPinControl
import com.code7.fandeck.ui.pin.PinControl
import com.code7.fandeck.ui.pin.PinHost
import com.code7.fandeck.ui.pin.PinSource
import com.code7.fandeck.ui.pin.PinState
import com.code7.fandeck.ui.pin.pinActionLabel
import com.code7.fandeck.ui.platform.LightStatusBarContent
import com.code7.fandeck.ui.platform.blurSupported
import com.code7.fandeck.ui.platform.boldHtml
import com.code7.fandeck.ui.platform.smallestScreenWidthDp
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.code7.fandeck.ui.theme.TableColorStop
import com.code7.fandeck.ui.theme.TableSurfaceSpec
import com.code7.fandeck.ui.theme.TableTokens
import com.code7.fandeck.ui.theme.circleBrush
import com.code7.fandeck.ui.theme.radialBrush
import com.code7.fandeck.ui.theme.rememberReduceMotion
import com.code7.fandeck.ui.theme.tableGradient
import com.code7.fandeck.ui.theme.tableShadow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

// Theme.kt colours that the deck keeps the same in both themes (as in TableCard.kt).
private val DeepGreen = Color(0xFF005138) // dark primaryContainer
private val NightGreen = Color(0xFF003826) // dark onPrimary

/** Sizes and timings from `main.html` (screens 1 and 2), in dp and milliseconds. */
internal object TableSpec {
    // The bands `layoutTable` keeps clear, and its slot geometry (domain/table/TableLayout.kt).
    const val TOP_CLEAR = 56f
    const val DECK_STRIP = LayoutConfig.DECK_STRIP

    // The notes over the deck: their bottom edge above the table's, and the felt kept between the
    // note and the last row of cards (task 426).
    const val TOAST_BOTTOM = 76f
    const val TIP_BOTTOM = 72f
    const val NOTE_GAP = 8f
    const val OVERLAP_MARGIN = 1.14f
    const val JITTER = 12f
    const val CARD_ASPECT = 136f / 98f

    /** Tablets: cards stop growing at this width (dp), so a big screen shows a table, not posters. */
    const val MAX_CARD_WIDTH = 180f

    /**
     * The narrowest card the table deals at the default font size (dp; the mockup's card is 98):
     * four columns need a 336dp table, so 360dp phones get four and 320dp ones three (task 419).
     * Card text ignores the font scale, so with large text this grows by the font scale instead.
     */
    const val MIN_CARD_WIDTH = 72f
    const val MIN_COLUMNS = 3

    /**
     * A deal grows past the device's baseline (10 cards on phones, 16 on tablets) only while every
     * card stays at least this wide (dp; grown by a large font scale), so a bigger window holds more
     * cards rather than bigger ones (task 554). 90dp lets a tall 411dp phone fill its empty rows
     * (more cards on such a phone was asked for); cards keep their four-column size there.
     */
    const val ROOMY_CARD_WIDTH = 90f

    /** The most cards a deal holds on any window: past this the table reads as a list, not a hand. */
    const val MAX_CARDS = 24

    /** Rows of width-bound cards close up to this many card heights apart (a 30% gap for the names). */
    const val ROW_PITCH = 1.3f
    const val PHONE_COLUMNS = 4

    const val TOP_BAR = 52

    /** The narrowest card that is still readable (dp): about 48 by 67 (task 2882). */
    const val READABLE_CARD_WIDTH = 48f

    /** Cards narrower than this (dp) have no room to spare: their tilt is kept off the bars too. */
    const val COMPACT_CARD_WIDTH = 64f

    /** A table lower than this (dp, within the bars) spreads pins that cover each other (task 2882). */
    const val SHORT_TABLE = 540f

    /**
     * A table lower than this (dp, under the banner) keeps its cards readable with more columns and
     * overlapping rows, and deals fewer. Phones stay above it.
     */
    const val LOW_TABLE = 400f

    /** The sport chips row's height in dp: 48 for the touch targets, and the gap to the cards. */
    const val SPORT_CHIPS = 52
    const val DEAL_MILLIS = 850
    const val STAGGER_MILLIS = 300
    const val TOAST_MILLIS = 4_000L

    // `.card.dealt`: the flight eases with cubic-bezier(.2,.7,.25,1) and ends its travel at 85%;
    // the flip holds the back until 55% and then turns with ease-out; the card fades in by 8%.
    val FlightEasing = CubicBezierEasing(0.2f, 0.7f, 0.25f, 1f)
    val FlipEasing = CubicBezierEasing(0f, 0f, 0.58f, 1f)
    const val TRAVEL_END = 0.85f
    const val FLIP_START = 0.55f
    const val FADE_END = 0.08f
    const val START_SCALE = 1.05f
    const val LAND_SCALE = 1.04f
    const val HALF_TURN = 180f
    const val QUARTER_TURN = 90f
    const val CAMERA_DISTANCE = 12f

    // `.deck span`: five backs, each 2dp higher and 1.2deg further round than the one below.
    const val DECK_CARDS = 5
    const val DECK_RISE = 2f
    const val DECK_TURN = 1.2f
    const val DECK_TURN_START = -2f
    const val DECK_BORDER = 3
    const val DECK_CORNER = 6
    const val DECK_LETTER_TOP = 8
    const val DECK_LETTER = 26

    const val HEADER_ALPHA = 0.9f
    const val BUTTON_FILL_DARK = 0.10f
    const val BUTTON_FILL_LIGHT = 0.06f
    const val BUTTON_LINE_DARK = 0.14f
    const val BUTTON_LINE_LIGHT = 0.12f
    const val NOTICE_FILL = 0.86f
    const val TOAST_LINE = 0.35f
    const val TIP_FILL = 0.88f
    const val TIP_LINE = 0.14f
    const val DARK_LUMINANCE = 0.5f
    const val GLOW_END = 0.7f // the lamp glow is transparent from 70%

    // TalkBack reads the top bar, then the "Dealt for you" banner, then the cards, then the deck.

    /** Added to the banner's height: with the 4dp TOP_CLEAR already leaves under the bar, 8dp above the first row. */
    const val BANNER_GAP = 4f
    const val BAR_ORDER = -2f
    const val BANNER_ORDER = -1f
    const val DECK_ORDER = 1f

    // `.card.landed`: a card put back from the overlay shows as the big card lands (1.4s after the
    // close), overshoots (1.04, .97 at 25%, 1.01 at 55%, 1) over .9s, then glows from 1.9s for 2s.
    const val LAND_DELAY_MILLIS = 1400
    const val LAND_MILLIS = 900
    const val LAND_FADE_MILLIS = 300
    const val LAND_START_SCALE = 1.04f
    const val LAND_DIP_SCALE = 0.97f
    const val LAND_RISE_SCALE = 1.01f
    const val LAND_DIP_AT = 0.25f
    const val LAND_RISE_AT = 0.55f
    const val GLOW_DELAY_MILLIS = 1900
    const val GLOW_MILLIS = 2000
    const val GLOW_PEAK_AT = 0.3f
    const val GLOW_REST = 0.45f
    const val GLOW_ALPHA = 0.55f
    const val GLOW_STOP = 0.7f
    const val GLOW_SPREAD = 10f
    const val GLOW_CORNER = 16f

    /** `.blurhold`: the table under search is blurred by 6dp. */
    const val SEARCH_BLUR = 6
}

/**
 * Where one card rests: top left corner in the table area, tilt, and the layout slot. A card that
 * takes no grid place (a moved pin, task 2518) has column and row -1.
 */
internal data class CardBox(
    val x: Float,
    val y: Float,
    val rotation: Float,
    val column: Int,
    val row: Int,
) {
    val onGrid: Boolean get() = row >= 0
}

/**
 * The table area in dp, and the number of grid [columns] it is laid out on. [bottom] is the band
 * at the bottom no card lies in: the deck strip, or up to the top of a note over the deck (task 426).
 */
internal data class TableArea(
    val width: Float,
    val height: Float,
    val columns: Int,
    val bottom: Float = TableSpec.DECK_STRIP,
)

/** Where the dealt cards go, and how they move as they are dealt. */
internal object TableGeometry {
    /**
     * Card width for [count] cards. Cards are never made narrower than
     * [TableSpec.READABLE_CARD_WIDTH] while one row has the height for it: a table too low for all
     * of them overlaps its rows instead (task 2882).
     */
    fun cardWidth(
        count: Int,
        area: TableArea,
    ): Float {
        val oneRow = (area.height - TableSpec.TOP_CLEAR - area.bottom) / TableSpec.CARD_ASPECT
        val readable = if (area.height < TableSpec.LOW_TABLE) TableSpec.READABLE_CARD_WIDTH else 1f
        val floor = minOf(readable, area.width / area.columns - TableSpec.JITTER, oneRow)
        return maxOf(fittedWidth(count, area), floor).coerceAtLeast(1f)
    }

    /** Whether [count] cards lie at a readable size on the table, no row over another. */
    fun readable(
        count: Int,
        width: Float,
        height: Float,
        fontScale: Float = 1f,
        bottom: Float = TableSpec.DECK_STRIP,
    ): Boolean {
        val columns = columns(width, height, count, fontScale, bottom)
        return fittedWidth(count, TableArea(width, height, columns, bottom)) >= TableSpec.READABLE_CARD_WIDTH
    }

    /** The width at which [count] cards fit: from the slot height `layoutTable` uses and the column width. */
    private fun fittedWidth(
        count: Int,
        area: TableArea,
    ): Float {
        val rows = rows(count, area)
        val usable = area.height - TableSpec.TOP_CLEAR - area.bottom
        val byHeight = usable / (rows * TableSpec.OVERLAP_MARGIN) / TableSpec.CARD_ASPECT
        // Neighbours jittered towards each other may overlap by up to one jitter (12dp, about 14%
        // of a phone card), as rows may by the overlap margin.
        val byWidth = area.width / area.columns - TableSpec.JITTER
        return minOf(byHeight, byWidth, TableSpec.MAX_CARD_WIDTH)
    }

    /**
     * The columns for [count] cards on a [width] by [height] table, from the window and not a
     * phone constant (task 419): as many as keep each card at least [TableSpec.MIN_CARD_WIDTH]
     * (grown by a large [fontScale]) wide, but no fewer than three. From four up, the count that
     * gives the biggest cards wins, the fewest columns on a tie: four on a phone, more on a
     * landscape tablet, where four would leave small cards and wide gaps. A table too low to show
     * them readably on those takes more, narrower columns (task 2882).
     */
    fun columns(
        width: Float,
        height: Float,
        count: Int,
        fontScale: Float = 1f,
        bottom: Float = TableSpec.DECK_STRIP,
    ): Int {
        val roomy = roomyColumns(width, height, count, fontScale, bottom)
        val most = (width / (TableSpec.READABLE_CARD_WIDTH + TableSpec.JITTER)).toInt()
        val fitted = { columns: Int -> fittedWidth(count, TableArea(width, height, columns, bottom)) }
        val enough = height >= TableSpec.LOW_TABLE || fitted(roomy) >= TableSpec.READABLE_CARD_WIDTH
        if (enough || most <= roomy) return roomy
        return (roomy..most).maxBy(fitted)
    }

    private fun roomyColumns(
        width: Float,
        height: Float,
        count: Int,
        fontScale: Float,
        bottom: Float,
    ): Int {
        val minCard = TableSpec.MIN_CARD_WIDTH * fontScale.coerceAtLeast(1f)
        val fit = (width / (minCard + TableSpec.JITTER)).toInt()
        if (fit < TableSpec.PHONE_COLUMNS) return TableSpec.MIN_COLUMNS
        return (TableSpec.PHONE_COLUMNS..fit).maxBy { cardWidth(count, TableArea(width, height, it, bottom)) }
    }

    /**
     * How many cards to deal on a [width] by [height] table (task 554): the most, up to
     * [TableSpec.MAX_CARDS], that keep every card at least [TableSpec.ROOMY_CARD_WIDTH] wide (grown
     * by a large [fontScale]) on the columns [columns] picks for them; never fewer than [baseline],
     * except on a table too low to show [baseline] cards readably, which holds as many as it can
     * (task 2882).
     * Sizes are dp, from the window, never raw pixels.
     */
    fun capacity(
        width: Float,
        height: Float,
        baseline: Int,
        fontScale: Float = 1f,
        bottom: Float = TableSpec.DECK_STRIP,
    ): Int {
        if (width <= 0f || height <= 0f) return baseline
        val low = height < TableSpec.LOW_TABLE && !readable(baseline, width, height, fontScale, bottom)
        val roomy = TableSpec.ROOMY_CARD_WIDTH * fontScale.coerceAtLeast(1f)
        return if (low) {
            (baseline - 1 downTo 1).firstOrNull { readable(it, width, height, fontScale, bottom) } ?: 1
        } else {
            ((baseline + 1)..TableSpec.MAX_CARDS)
                .takeWhile { count ->
                    val columns = columns(width, height, count, fontScale, bottom)
                    cardWidth(count, TableArea(width, height, columns, bottom)) >= roomy
                }.lastOrNull() ?: baseline
        }
    }

    /**
     * The top of a card that `layoutTable` put at [y] in [row]. When the width sets the card size
     * (a phone's four columns), the rows' slots are taller than the cards: the rows then close up
     * to [TableSpec.ROW_PITCH] card heights and the block sits in the middle of the table, rather
     * than spreading over it with bands of empty felt. When the height sets it, nothing moves.
     */
    private fun rowTop(
        y: Float,
        row: Int,
        count: Int,
        cardWidth: Float,
        area: TableArea,
    ): Float {
        val rows = rows(count, area)
        val usable = area.height - TableSpec.TOP_CLEAR - area.bottom
        val slot = usable / rows
        val cardHeight = cardWidth * TableSpec.CARD_ASPECT
        // Rows too many for the height lie over each other, the last one still above the deck.
        if (cardHeight > slot && rows > 1) return TableSpec.TOP_CLEAR + row * (usable - cardHeight) / (rows - 1)
        val pitch = minOf(slot, cardWidth * TableSpec.CARD_ASPECT * TableSpec.ROW_PITCH)
        val top = (usable - rows * pitch + (pitch - cardWidth * TableSpec.CARD_ASPECT * TableSpec.OVERLAP_MARGIN)) / 2
        val jitter = y - (TableSpec.TOP_CLEAR + row * slot)
        return TableSpec.TOP_CLEAR + top.coerceAtLeast(0f) + row * pitch + jitter
    }

    /**
     * The left edge for a card of [cardWidth] centred in its column at [x], moved in just enough
     * that the card, tilted by [rotation] degrees, stays inside the table's side edges.
     */
    fun insideEdges(
        x: Float,
        rotation: Float,
        cardWidth: Float,
        area: TableArea,
    ): Float {
        val angle = (rotation.toDouble() * Angles.RADIANS_PER_DEGREE)
        val cardHeight = cardWidth * TableSpec.CARD_ASPECT
        val halfWidth = (cardWidth / 2 * abs(cos(angle)) + cardHeight / 2 * abs(sin(angle))).toFloat()
        val center = x + cardWidth / 2
        val low = halfWidth
        val high = area.width - halfWidth
        // A table narrower than one tilted card: keep it centred rather than throw.
        val clamped = if (low <= high) center.coerceIn(low, high) else area.width / 2
        return clamped - cardWidth / 2
    }

    /**
     * The top left corner nearest ([x], [y]) at which a card of [cardWidth], turned by [rotation]
     * degrees, lies wholly on the table: clear of the top bar and of the deck strip (or the note
     * over it), and inside the side edges (task 421).
     */
    fun keepInside(
        x: Float,
        y: Float,
        rotation: Float,
        cardWidth: Float,
        area: TableArea,
    ): Pair<Float, Float> {
        val cardHeight = cardWidth * TableSpec.CARD_ASPECT
        val (halfWidth, halfHeight) = turnedHalfSize(cardWidth, cardHeight, rotation)
        val centerX = clampCentre(x + cardWidth / 2, halfWidth, area.width - halfWidth)
        val centerY =
            clampCentre(y + cardHeight / 2, TableSpec.TOP_CLEAR + halfHeight, area.height - area.bottom - halfHeight)
        return centerX - cardWidth / 2 to centerY - cardHeight / 2
    }

    /** Card top left ([x], [y]) as a [TableSpot]: its centre as a fraction of [area] (task 555). */
    fun toSpot(
        x: Float,
        y: Float,
        cardWidth: Float,
        area: TableArea,
    ): TableSpot =
        TableSpot(
            ((x + cardWidth / 2) / area.width).coerceIn(0f, 1f),
            ((y + cardWidth * TableSpec.CARD_ASPECT / 2) / area.height).coerceIn(0f, 1f),
        )

    /**
     * The top left corner for a card centred on [spot] of this [area], kept wholly on the table: a
     * spot saved on another screen size or orientation lands on the same part of the table.
     */
    fun fromSpot(
        spot: TableSpot,
        rotation: Float,
        cardWidth: Float,
        area: TableArea,
    ): Pair<Float, Float> {
        val x = spot.x * area.width - cardWidth / 2
        val y = spot.y * area.height - cardWidth * TableSpec.CARD_ASPECT / 2
        return keepInside(x, y, rotation, cardWidth, area)
    }

    /** [center] kept between [low] and [high]; halfway between them on a table too small for the card. */
    private fun clampCentre(
        center: Float,
        low: Float,
        high: Float,
    ): Float = if (low <= high) center.coerceIn(low, high) else (low + high) / 2

    fun rows(
        count: Int,
        area: TableArea,
    ): Int = ceil(count.coerceAtLeast(1) / area.columns.toFloat()).toInt()

    /**
     * The card-sized rectangle of grid [cell] (column, row) with [count] places on [area]: where
     * [boxes] puts a card, without its jitter and tilt.
     */
    fun placeRect(
        cell: Pair<Int, Int>,
        count: Int,
        area: TableArea,
    ): PlaceRect {
        val (column, row) = cell
        val width = cardWidth(count, area)
        val columnWidth = area.width / area.columns
        val slot = (area.height - TableSpec.TOP_CLEAR - area.bottom) / rows(count, area)
        val x = insideEdges(column * columnWidth + (columnWidth - width) / 2, 0f, width, area)
        val y = rowTop(TableSpec.TOP_CLEAR + row * slot, row, count, width, area)
        return PlaceRect(x, y, width, width * TableSpec.CARD_ASPECT)
    }

    /**
     * Places the dealt [cards] with `layoutTable`. A pinned card goes back to its saved slot, and one
     * that rested on the table in the last deal ([kept]) keeps its exact spot and tilt. [count] is
     * the grid's size, which sets the rows and so the card size. With [places] (task 2518) each card
     * lies in the place it was dealt into, and a card moved off the grid lies at its spot.
     */
    fun boxes(
        cards: List<TableCardUi>,
        seed: Long,
        area: TableArea,
        kept: Map<String, CardBox>,
        count: Int = cards.size,
        places: Int? = null,
        tilts: Map<String, Float> = emptyMap(),
    ): List<CardBox> {
        if (cards.isEmpty() || area.width <= 0f || area.height <= 0f) return emptyList()
        val cardWidth = cardWidth(count, area)
        // A card that rested on a larger table may lie off this one: it is laid out anew (task 2783).
        val onTable = kept.filterValues { centredOn(it, cardWidth, area) }
        val cells =
            if (places == null) {
                pinnedCells(cards, onTable, area, count)
            } else {
                placedCells(cards, area, count, places)
            }
        val columnWidth = area.width / area.columns
        val placements: Map<Int, CardPlacement> =
            layoutTable(
                if (places == null) count else cards.size,
                area.width,
                area.height,
                seed,
                cells,
                LayoutConfig(area.columns),
                area.bottom,
                places = count,
            ).associateBy { it.index }
        return cards.mapIndexed { index, card ->
            val placement = placements.getValue(index)
            val rested = onTable[card.athlete.key]?.takeIf { card.pinned }
            val rotation = rested?.rotation ?: tilts[card.athlete.key]?.takeIf { card.pinned } ?: placement.rotation
            if (card.offGrid != null) {
                offGridBox(card.offGrid, rotation, cardWidth, area)
            } else {
                // With places, a resting box counts only while it is the cell the card was given.
                val stays =
                    rested?.takeIf {
                        places == null || (card.place == null && it.column to it.row == cells[index])
                    }
                stays ?: run {
                    val left = placement.x + (columnWidth - cardWidth) / 2
                    val x = insideEdges(left, rotation, cardWidth, area)
                    val y = rowTop(placement.y, placement.row, count, cardWidth, area)
                    settled(CardBox(x, y, rotation, placement.column, placement.row), cardWidth, area)
                }
            }
        }
    }

    /** [box], kept off the bars and the deck when its card is too small to lose any of itself there. */
    private fun settled(
        box: CardBox,
        cardWidth: Float,
        area: TableArea,
    ): CardBox {
        if (cardWidth >= TableSpec.COMPACT_CARD_WIDTH) return box
        val (x, y) = keepInside(box.x, box.y, box.rotation, cardWidth, area)
        return box.copy(x = x, y = y)
    }

    /** Whether the middle of a card of [cardWidth] in [box] is on the table. */
    private fun centredOn(
        box: CardBox,
        cardWidth: Float,
        area: TableArea,
    ): Boolean =
        box.x + cardWidth / 2 in 0f..area.width &&
            box.y + cardWidth * TableSpec.CARD_ASPECT / 2 in 0f..area.height

    /** The cells of the pinned cards that keep one, by card index; `layoutTable` fills the rest. */
    private fun pinnedCells(
        cards: List<TableCardUi>,
        kept: Map<String, CardBox>,
        area: TableArea,
        count: Int,
    ): Map<Int, Pair<Int, Int>> =
        cards
            .withIndex()
            .filter { (_, card) -> card.pinned }
            .mapNotNull { (index, card) -> pinnedSlot(card, kept, area, count)?.let { index to it } }
            .toMap()

    /**
     * The cell of every card that takes one in a deal with [places]: the place it was dealt into,
     * else its saved slot, else the free cell nearest the middle (a slot taken after a rotation).
     */
    private fun placedCells(
        cards: List<TableCardUi>,
        area: TableArea,
        count: Int,
        places: Int,
    ): Map<Int, Pair<Int, Int>> {
        val grid = evenSlots(places, area.columns)
        val cells = mutableMapOf<Int, Pair<Int, Int>>()
        cards.forEachIndexed { index, card -> card.place?.let { cells[index] = grid[it] } }
        cards
            .withIndex()
            .filter { (_, card) -> card.place == null && card.offGrid == null }
            .sortedBy { (_, card) -> card.slot == null }
            .forEach { (index, card) ->
                val saved = card.slot.takeIf { card.pinned }
                cells[index] = freeSlot(saved, cells.values.toSet(), rows(count, area), area.columns)
            }
        return cells
    }

    /** The box of a card that lies at [spot], outside the grid. */
    private fun offGridBox(
        spot: TableSpot,
        rotation: Float,
        cardWidth: Float,
        area: TableArea,
    ): CardBox {
        val (x, y) = fromSpot(spot, rotation, cardWidth, area)
        return CardBox(x, y, rotation, column = -1, row = -1)
    }

    /** The (column, row) a pinned card keeps; a saved slot below the last row (another screen size) is dropped. */
    private fun pinnedSlot(
        card: TableCardUi,
        kept: Map<String, CardBox>,
        area: TableArea,
        count: Int,
    ): Pair<Int, Int>? {
        val keptBox = kept[card.athlete.key]?.takeIf { it.onGrid }
        val slot = card.slot?.takeIf { it >= 0 && it / area.columns < rows(count, area) }
        return keptBox?.let { it.column to it.row } ?: slot?.let { it % area.columns to it / area.columns }
    }

    /** The table position saved for a pinned card: row by row, left to right. */
    fun slot(
        box: CardBox,
        area: TableArea,
    ): Int = box.row * area.columns + box.column

    /** Stagger position of each card that flies from the deck; a pinned card that [stayed] does not. */
    fun flightOrder(
        cards: List<TableCardUi>,
        stayed: Set<String>,
        animate: Boolean,
    ): Map<String, Int> {
        if (!animate) return emptyMap()
        return cards
            .map { it.athlete.key }
            .filter { it !in stayed }
            .withIndex()
            .associate { (order, id) -> id to order }
    }

    /** `@keyframes deal`: 1.05 at the deck, 1.04 when the travel ends at 85%, then 1. */
    fun scale(t: Float): Float =
        if (t < TableSpec.TRAVEL_END) {
            lerp(TableSpec.START_SCALE, TableSpec.LAND_SCALE, t / TableSpec.TRAVEL_END)
        } else {
            lerp(TableSpec.LAND_SCALE, 1f, (t - TableSpec.TRAVEL_END) / (1f - TableSpec.TRAVEL_END))
        }

    /**
     * Boxes for the cards put down after the deal ([extras]), one free slot each: a pinned card's
     * saved slot when it is free, else the free slot nearest the middle of the table (as in screen
     * 7). `layoutTable` places each one with every other card held in its slot, so nothing moves.
     * A slot mostly under a moved pin ([covers]), or one the deal [givenUp] to keep such a pin in
     * sight (task 2565), is taken only when no other is free, and a moved pin put down lies at its
     * spot (task 2518). [count] is the grid's size, and [places] the deal's places, which [givenUp]
     * counts in. [count] is not the number of cards: moved pins take no place (task 2783).
     */
    fun landingBoxes(
        dealt: List<CardBox>,
        extras: List<TableCardUi>,
        seed: Long,
        area: TableArea,
        count: Int = dealt.size + extras.size,
        covers: List<PlaceRect> = emptyList(),
        givenUp: List<Int> = emptyList(),
        places: Int = count,
    ): List<CardBox> {
        if (extras.isEmpty() || area.width <= 0f || area.height <= 0f) return emptyList()
        val total = count
        val cardWidth = cardWidth(total, area)
        val columnWidth = area.width / area.columns
        val rows = rows(total, area)
        val boxes = dealt.toMutableList()
        val dealGrid = evenSlots(places, area.columns)
        val covered = coveredCells(covers, total, area) + givenUp.map { dealGrid[it] }
        extras.forEach { card ->
            if (card.offGrid != null) {
                boxes += offGridBox(card.offGrid, 0f, cardWidth, area)
                return@forEach
            }
            val taken = boxes.filter { it.onGrid }.mapTo(mutableSetOf()) { it.column to it.row }
            val clear = freeSlot(card.slot, taken + covered, rows, area.columns)
            val slot = if (clear.second < rows) clear else freeSlot(card.slot, taken, rows, area.columns)
            val index = boxes.size
            val held = boxes.mapIndexed { i, box -> i to (box.column to box.row) }.toMap() + (index to slot)
            // Every card up to this one is laid out; `total` still sets the slot height, so the size.
            val placement =
                layoutTable(
                    maxOf(total, index + 1),
                    area.width,
                    area.height,
                    seed,
                    held,
                    LayoutConfig(area.columns),
                    area.bottom,
                    places = total,
                ).first { it.index == index }
            val box =
                CardBox(
                    insideEdges(placement.x + (columnWidth - cardWidth) / 2, placement.rotation, cardWidth, area),
                    rowTop(placement.y, placement.row, total, cardWidth, area),
                    placement.rotation,
                    slot.first,
                    slot.second,
                )
            boxes += settled(box, cardWidth, area)
        }
        return boxes.drop(dealt.size)
    }

    /** The cells of a [count] card grid that [covers] hide too much of to count as free. */
    private fun coveredCells(
        covers: List<PlaceRect>,
        count: Int,
        area: TableArea,
    ): Set<Pair<Int, Int>> {
        if (covers.isEmpty()) return emptySet()
        return (0 until rows(count, area))
            .flatMap { row -> (0 until area.columns).map { column -> column to row } }
            .filter { hiddenShare(placeRect(it, count, area), covers) > PlaceRect.MAX_HIDDEN }
            .toSet()
    }

    /** The free (column, row) for a card; below the grid when all [rows] are taken. */
    fun freeSlot(
        saved: Int?,
        taken: Set<Pair<Int, Int>>,
        rows: Int,
        columns: Int,
    ): Pair<Int, Int> {
        val savedSlot = saved?.takeIf { it >= 0 }?.let { it % columns to it / columns }
        if (savedSlot != null && savedSlot.second < rows && savedSlot !in taken) return savedSlot
        val middle = (columns - 1) / 2f to (rows - 1) / 2f
        val free =
            (0 until rows)
                .flatMap { row -> (0 until columns).map { column -> column to row } }
                .filter { it !in taken }
                .minByOrNull { (column, row) ->
                    (column - middle.first) * (column - middle.first) + (row - middle.second) * (row - middle.second)
                }
        return free ?: generateSequence(rows) { it + 1 }
            .map { row -> columns / 2 to row }
            .first { it !in taken }
    }

    /** `@keyframes flipin`: face down until 55%, then over onto the face. */
    fun flipAngle(t: Float): Float {
        if (t <= TableSpec.FLIP_START) return TableSpec.HALF_TURN
        val turn = TableSpec.FlipEasing.transform((t - TableSpec.FLIP_START) / (1f - TableSpec.FLIP_START))
        return TableSpec.HALF_TURN * (1f - turn)
    }
}

/**
 * The table with the card overlay over it. Tapping a card lifts it from its spot; closing the
 * overlay puts the card down on the table ([TableViewModel.putDown]). A card opened elsewhere
 * (search, a deep link) is lifted with [CardOverlayViewModel.open] and lands on the table too.
 * Holding a table card, or the overlay's pin button, steps its pin.
 *
 * While [search] is set, it is drawn over the table, which blurs and drops its top bar (task 420);
 * a card opened from it lifts over search, and closing that card puts it down and calls
 * [onSearchDone], so the card is seen to land on the table.
 */
@Composable
fun TableScreen(
    viewModel: TableViewModel,
    overlayViewModel: CardOverlayViewModel,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = rememberReduceMotion(),
    search: (@Composable (SearchLayer) -> Unit)? = null,
    onSearchDone: () -> Unit = {},
    onAbout: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
) {
    // The deck choice (task 534) lies over everything else; it is offered once a pack is downloaded.
    var deckOpen by rememberSaveable { mutableStateOf(false) }
    val decks by viewModel.decks.collectAsStateWithLifecycle()
    val deckDownload by viewModel.deckDownload.collectAsStateWithLifecycle()
    // In the app the search for free spots runs in the background (task 2979).
    CompositionLocalProvider(LocalRoomContext provides Dispatchers.Default) {
        DeckSheetHost(
            options = decks.takeIf { deckOpen },
            onChoose = { choice -> viewModel.chooseDeck(choice) { deckOpen = false } },
            onDismiss = {
                viewModel.cancelDeckDownload()
                deckOpen = false
            },
            modifier = modifier,
            downloadState = deckDownload,
        ) {
            TableWithSheets(
                viewModel,
                overlayViewModel,
                onSearch,
                reduceMotion,
                search,
                onSearchDone,
                openDeck = { deckOpen = true }.takeIf { decks != null },
                onAbout = onAbout,
                onSettings = onSettings,
            )
        }
    }
}

/** [TableScreen] under the deck sheet: the table, the card overlay, the pin control and the interest sheet. */
@Composable
private fun TableWithSheets(
    viewModel: TableViewModel,
    overlayViewModel: CardOverlayViewModel,
    onSearch: () -> Unit,
    reduceMotion: Boolean,
    search: (@Composable (SearchLayer) -> Unit)?,
    onSearchDone: () -> Unit,
    openDeck: (() -> Unit)?,
    onAbout: (() -> Unit)?,
    onSettings: (() -> Unit)?,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val overlay by overlayViewModel.state.collectAsStateWithLifecycle()
    val spots = remember { mutableStateMapOf<String, CardSpot>() }
    var origin by remember { mutableStateOf<CardSpot?>(null) }
    OverTableEffects(viewModel, overlay, searching = search != null)
    val closingId = (overlay as? CardOverlayUiState.Open)?.takeIf { it.closing }?.athlete?.key
    var why by rememberSaveable { mutableStateOf(false) }
    InterestSheetHost(interestSheet(state).takeIf { why }, viewModel::resetInterests, { why = false }, reduceMotion) {
        PinHost(overlayViewModel.pinning) {
            val pins = LocalPinControl.current
            CardOverlay(
                state = overlay,
                actions =
                    overlayActions(
                        overlayViewModel,
                        close = closeCard(overlayViewModel, viewModel) { if (search != null) onSearchDone() },
                        pin = { stepOpenCard(overlay, pins) },
                    ) { origin = null },
                origin = origin,
                target = closingId?.let { spots[it] },
                signature = (overlay as? CardOverlayUiState.Open)?.athlete?.signature,
                reduceMotion = reduceMotion,
            ) { covered ->
                val inView = !covered && search == null // the top bar shows and the cards drift (task 422)
                TableContent(
                    modifier = if (search != null) Modifier.underSearch() else Modifier,
                    state = state,
                    offline = viewModel.offline.collectAsStateWithLifecycle().value,
                    onSearch = onSearch,
                    onDealAgain = viewModel::dealAgain,
                    onCardClick = { id ->
                        if (overlay == CardOverlayUiState.Closed) {
                            origin = spots[id]
                            overlayViewModel.open(id)
                        }
                    },
                    onDismissNotice = viewModel::dismissNotice,
                    onCardHold = { id -> holdCard(state, overlay, id, pins) },
                    onKeepSlot = viewModel::keepSlot,
                    onKeepSpot = viewModel::keepSpot,
                    onSportChoose = viewModel::chooseSport,
                    onColumns = { viewModel.columns = it },
                    onCapacity = { viewModel.cardCount = it },
                    onChipsCapacity = { viewModel.chipsCardCount = it },
                    onTableWindow = { viewModel.tableWindow = it },
                    onPinTilts = { viewModel.pinTilts = it },
                    interestActions = interestActions(viewModel, openDeck, onAbout, onSettings) { why = true },
                    reduceMotion = reduceMotion,
                    overlay = tableLink(inView, overlay, spots),
                )
                SearchOverTable(search, covered) { id, spot ->
                    origin = spot
                    overlayViewModel.open(id)
                }
            }
        }
    }
}

/** Tells [viewModel] of a lifted card, and keeps the status bar readable over the card and over search. */
@Composable
private fun OverTableEffects(
    viewModel: TableViewModel,
    overlay: CardOverlayUiState,
    searching: Boolean,
) {
    val lifted = overlay != CardOverlayUiState.Closed
    SideEffect { viewModel.lifted = lifted }
    // Both lie on a dark backdrop in either theme (task 2914).
    if (searching || lifted) LightStatusBarContent()
}

/** [search], if it is open, over the table; [openCard] lifts a result from where it lay. */
@Composable
private fun SearchOverTable(
    search: (@Composable (SearchLayer) -> Unit)?,
    covered: Boolean,
    openCard: (id: String, from: CardSpot?) -> Unit,
) {
    search?.invoke(SearchLayer(covered, openCard))
}

/** Closing the lifted card: it is put down on the table, then [after] runs (search is closed). */
private fun closeCard(
    overlayViewModel: CardOverlayViewModel,
    viewModel: TableViewModel,
    after: () -> Unit,
): () -> Unit =
    {
        overlayViewModel.close()?.let(viewModel::putDown)
        after()
    }

/** The banner's and the overflow's actions on [viewModel]; [why] opens the sheet. */
private fun interestActions(
    viewModel: TableViewModel,
    deck: (() -> Unit)?,
    about: (() -> Unit)?,
    settings: (() -> Unit)?,
    why: () -> Unit,
) = TableInterestActions(
    why = why,
    reset = viewModel::resetInterests,
    hide = { viewModel.setBannerHidden(true) },
    show = { viewModel.setBannerHidden(false) },
    deck = deck,
    about = about,
    settings = settings,
)

/** What the table is told of the overlay; it reports where its cards lie into [spots]. */
private fun tableLink(
    inView: Boolean,
    overlay: CardOverlayUiState,
    spots: MutableMap<String, CardSpot>,
) = TableOverlayLink(inView, liftedId(overlay), drift = inView) { id, spot -> spots[id] = spot }

/** The card that is up off the table, and so drawn there as a gap; null when none is. */
private fun liftedId(overlay: CardOverlayUiState): String? =
    when (overlay) {
        is CardOverlayUiState.Open -> overlay.athlete.key.takeUnless { overlay.closing }
        is CardOverlayUiState.Loading -> overlay.id
        is CardOverlayUiState.Failed -> overlay.id
        CardOverlayUiState.Closed -> null
    }

/** The overlay's pin button steps the lifted card's pin. */
private fun stepOpenCard(
    overlay: CardOverlayUiState,
    pins: PinControl,
) {
    (overlay as? CardOverlayUiState.Open)?.let { pins.step(it.athlete, PinSource.BUTTON) }
}

/** Holding table card [id] steps its pin, unless a card is lifted. */
private fun holdCard(
    table: TableUiState,
    overlay: CardOverlayUiState,
    id: String,
    pins: PinControl,
) {
    val card = (table as? TableUiState.Dealt)?.cards?.firstOrNull { it.athlete.key == id }
    if (overlay == CardOverlayUiState.Closed && card != null) pins.step(card.athlete, PinSource.HOLD)
}

/** The overlay's actions: [close] puts the card down, [pin] steps the card's pin, [dropped] follows the landing. */
private fun overlayActions(
    overlayViewModel: CardOverlayViewModel,
    close: () -> Unit,
    pin: () -> Unit,
    dropped: () -> Unit,
) = CardOverlayActions(
    selectYear = overlayViewModel::selectYear,
    backToToday = overlayViewModel::backToToday,
    close = close,
    pin = pin,
    dropped = {
        dropped()
        overlayViewModel.dropped()
    },
)

/**
 * What the table gives the search drawn over it: whether a card is [covered] it (back then puts
 * the card down, not search away), and [openCard], which lifts a result from where it lay.
 */
class SearchLayer(
    val covered: Boolean,
    val openCard: (id: String, from: CardSpot?) -> Unit,
)

/** The table under search (`.blurhold`): blurred where the platform can (API 31+), and hidden from TalkBack. */
internal fun Modifier.underSearch(): Modifier =
    then(if (blurSupported) Modifier.blur(TableSpec.SEARCH_BLUR.dp) else Modifier)
        .clearAndSetSemantics {}

/** The "Why these cards?" sheet for the table's deal; null when there is nothing learned to show. */
private fun interestSheet(state: TableUiState): InterestSheetState? =
    (state as? TableUiState.Dealt)
        ?.takeIf { it.interests.isNotEmpty() }
        ?.let { InterestSheetState(it.interests, it.forYou, TableViewModel.WILDCARDS) }

/**
 * The banner's "Why these?" (also in the overflow) and the overflow's "Reset interests"; [hide]
 * puts the banner away and [show], in the overflow while it is hidden, brings it back (task 418).
 * [deck] opens the deck choice (task 534), from the overflow and the deck note; null while there
 * is no downloaded deck to choose. [about] opens About & credits (task 917), last in the overflow.
 */
class TableInterestActions(
    val why: () -> Unit = {},
    val reset: () -> Unit = {},
    val hide: () -> Unit = {},
    val show: () -> Unit = {},
    val deck: (() -> Unit)? = null,
    val about: (() -> Unit)? = null,
    val settings: (() -> Unit)? = null,
)

/**
 * What the table shares with the card overlay: whether to show its [topBar] (the overlay has its
 * own), which card is lifted off it ([liftedId], drawn as a gap), and each card's spot. [drift]
 * lets the cards drift with the phone (task 422): only while the table is in view, as the sensor
 * is listened to only then.
 */
class TableOverlayLink(
    val topBar: Boolean = true,
    val liftedId: String? = null,
    val drift: Boolean = false,
    val onCardSpot: (String, CardSpot) -> Unit = { _, _ -> },
)

/**
 * The card table (`main.html` screens 1 and 2): felt or linen under the lamp, the top bar, the
 * dealt cards and the deck. Cards fly from the deck and flip as they land, unless [reduceMotion].
 */
@Composable
fun TableContent(
    state: TableUiState,
    onSearch: () -> Unit,
    onDealAgain: () -> Unit,
    onCardClick: (String) -> Unit,
    onDismissNotice: () -> Unit,
    modifier: Modifier = Modifier,
    onKeepSlot: (String, Int) -> Unit = { _, _ -> },
    reduceMotion: Boolean = rememberReduceMotion(),
    overlay: TableOverlayLink = TableOverlayLink(),
    onCardHold: (String) -> Unit = {},
    interestActions: TableInterestActions = TableInterestActions(),
    onColumns: (Int) -> Unit = {},
    offline: Boolean = false,
    onCapacity: (Int) -> Unit = {},
    onKeepSpot: (String, TableSpot) -> Unit = { _, _ -> },
    onSportChoose: (String?) -> Unit = {},
    onTableWindow: (TableWindow) -> Unit = {},
    onPinTilts: (Map<String, Float>) -> Unit = {},
    onChipsCapacity: (Int?) -> Unit = {},
) {
    val tilt = rememberTableTilt(enabled = overlay.drift && !reduceMotion)
    val feedback = LocalCardFeedback.current
    CompositionLocalProvider(LocalTableTilt provides tilt) {
        TableLayers(
            state,
            TableActions(
                {
                    // The user's own deal, from the deck or its accessibility action; an automatic one is silent.
                    feedback.play(FeedbackEvent.DEAL)
                    onDealAgain()
                },
                onCardClick,
                onCardHold,
                onDismissNotice,
                GridLink(
                    onKeepSlot,
                    onColumns,
                    CapacityLink(onCapacity, onChipsCapacity),
                    onKeepSpot,
                    onTableWindow,
                    onPinTilts,
                ),
                overlay,
            ),
            onSearch,
            interestActions,
            reduceMotion,
            modifier,
            offline,
            onSportChoose,
        )
    }
}

/** The surface, the dealt table over it, and the top bar with the banner over both. */
@Composable
private fun TableLayers(
    state: TableUiState,
    actions: TableActions,
    onSearch: () -> Unit,
    interestActions: TableInterestActions,
    reduceMotion: Boolean,
    modifier: Modifier,
    offline: Boolean = false,
    onSportChoose: (String?) -> Unit = {},
) {
    val overlay = actions.overlay
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < TableSpec.DARK_LUMINANCE
    val dealt = state as? TableUiState.Dealt
    val banner = dealt?.banner == true
    // The cards lie below the banner, as in screen 10. Kept while the overlay hides the banner, so
    // the cards do not move under a lifted card; a banner the user hid gives its room back.
    var bannerHeight by remember { mutableFloatStateOf(0f) }
    var chipsHeight by remember { mutableFloatStateOf(0f) }
    val chips = dealt?.sportChips
    // The chips take room under the top bar, above the banner, and stay (like the banner) under the overlay.
    val chipsClear = if (chips != null) maxOf(TableSpec.SPORT_CHIPS.toFloat(), chipsHeight).dp else 0.dp
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val room = topRoom(dealt, chipsClear, bannerHeight)
        TableSurface(TableTokens.surface(darkTheme), Modifier.fillMaxSize())
        TableBody(state, room, reduceMotion, actions)
        if (offline && overlay.topBar) OfflineNote(Modifier.align(Alignment.BottomStart))
        val deckLabel = dealt?.deck
        if (deckLabel != null && overlay.topBar) {
            DeckNote(deckLabel, interestActions.deck ?: {}, Modifier.align(Alignment.BottomEnd))
        }
        if (overlay.topBar) {
            val learned = dealt?.interests?.isNotEmpty() == true
            val hidden = dealt?.personalised == true && dealt.bannerHidden
            val menu = OverflowState(canReset = learned, canShowBanner = learned && hidden)
            TableBars(
                dealt?.takeIf { banner },
                room.bannerFits,
                menu,
                onSearch,
                interestActions,
                chips,
                chipsClear,
                onSportChoose,
                onChipsHeight = { chipsHeight = it },
                onBannerHeight = { bannerHeight = it },
            )
        }
    }
}

/** What lies over the cards: the chips, and the banner unless it gives way. */
private data class TopRoom(
    val clear: Dp,
    val bannerFits: Boolean,
    /** A window so low that the banner and the note give way, and covered pins are spread. */
    val short: Boolean,
    /** The window the table is on, in dp. */
    val window: Size,
)

/** On a short window the banner gives way before the cards do (task 2882). */
@Composable
private fun BoxWithConstraintsScope.topRoom(
    dealt: TableUiState.Dealt?,
    chipsClear: Dp,
    bannerHeight: Float,
): TopRoom {
    val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
    val direction = LocalLayoutDirection.current
    // The table within the bars, with no chips and no banner.
    val height = maxHeight - insets.calculateTopPadding() - insets.calculateBottomPadding()
    val width = maxWidth - insets.calculateLeftPadding(direction) - insets.calculateRightPadding(direction)
    val banner = dealt?.banner == true
    val bannerRoom = if (banner) (bannerHeight + TableSpec.BANNER_GAP).dp else 0.dp
    val short = height.value < TableSpec.SHORT_TABLE
    val need =
        maxOf(TableViewModel.cardCount(smallestScreenWidthDp()), dealt?.let { it.places ?: it.dealtCount } ?: 0)
    val fontScale = LocalDensity.current.fontScale
    val under = (height - chipsClear - bannerRoom).value
    val fits = !banner || !short || TableGeometry.readable(need, width.value, under, fontScale)
    return TopRoom(chipsClear + if (fits) bannerRoom else 0.dp, fits, short, Size(maxWidth.value, maxHeight.value))
}

/** The felt under the top bar, the chips and the banner: the dealt cards and the deck. */
@Composable
private fun TableBody(
    state: TableUiState,
    room: TopRoom,
    reduceMotion: Boolean,
    actions: TableActions,
) {
    BoxWithConstraints(
        Modifier.fillMaxSize().safeAreaPadding().padding(top = room.clear),
    ) {
        val width = maxWidth.value
        val height = maxHeight.value
        ReportCapacity(state, room.short, width, height, actions.grid)
        when (state) {
            TableUiState.Loading -> {
                Unit
            }

            TableUiState.Empty -> {
                EmptyTable(Modifier.align(Alignment.Center))
            }

            is TableUiState.Dealt -> {
                DealtTable(state, TableSize(width, height, room.short, room.window), reduceMotion, actions)
            }
        }
    }
}

/**
 * Tells how many cards the next deal holds, from the window in dp (task 554). A short window has
 * room for fewer under the sport chips, which may only come with the next deal (task 2882), so it
 * tells both numbers.
 */
@Composable
private fun ReportCapacity(
    state: TableUiState,
    short: Boolean,
    width: Float,
    height: Float,
    grid: GridLink,
) {
    val baseline = TableViewModel.cardCount(smallestScreenWidthDp())
    val fontScale = LocalDensity.current.fontScale
    val shown = if ((state as? TableUiState.Dealt)?.sportChips != null) TableSpec.SPORT_CHIPS else 0
    val capacity =
        remember(width, height, shown, short, baseline, fontScale) {
            TableGeometry.capacity(width, if (short) height + shown else height, baseline, fontScale)
        }
    val under =
        remember(width, height, shown, short, baseline, fontScale) {
            val chipped = height + shown - TableSpec.SPORT_CHIPS
            if (short) TableGeometry.capacity(width, chipped, baseline, fontScale) else null
        }
    LaunchedEffect(capacity) { grid.capacity.plain(capacity) }
    LaunchedEffect(under) { grid.capacity.underChips(under) }
}

/**
 * The offline note (task 428): a small chip in the corner beside the deck, in the band no card
 * lies in, so it moves nothing on the table.
 */
@Composable
private fun OfflineNote(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val description = stringResource(Res.string.table_offline_description)
    Text(
        text = stringResource(Res.string.table_offline),
        modifier =
            modifier
                .safeAreaPadding()
                .padding(start = 12.dp, bottom = 12.dp)
                .background(colors.surface.copy(alpha = TableSpec.NOTICE_FILL), CircleShape)
                .border(1.dp, colors.onSurface.copy(alpha = TableSpec.BUTTON_LINE_DARK), CircleShape)
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .semantics {
                    contentDescription = description
                    liveRegion = LiveRegionMode.Polite
                },
        style = TextStyle(fontFamily = TableTokens.CardFont, fontWeight = FontWeight.Bold, fontSize = 12.sp),
        color = colors.onSurface,
        maxLines = 1,
    )
}

/** What the overflow offers: "Why these cards?" and "Reset interests", and "Show Dealt for you". */
private data class OverflowState(
    val canReset: Boolean,
    val canShowBanner: Boolean,
)

/**
 * The top bar, and under it the "Dealt for you" banner when [forYou] is a personalised deal.
 * [menu] says what the overflow offers.
 * [onBannerHeight] gets the banner's height in dp, so the cards can lie below it.
 */
@Composable
private fun TableBars(
    forYou: TableUiState.Dealt?,
    bannerShown: Boolean,
    menu: OverflowState,
    onSearch: () -> Unit,
    interestActions: TableInterestActions,
    chips: SportChips?,
    chipsClear: Dp,
    onSportChoose: (String?) -> Unit,
    onChipsHeight: (Float) -> Unit,
    onBannerHeight: (Float) -> Unit,
) {
    val density = LocalDensity.current
    if (forYou != null) {
        DealtForYouBanner(
            rows = forYou.interests,
            wildcards = forYou.cards.count { it.wildcard },
            onWhy = interestActions.why,
            onHide = interestActions.hide,
            modifier =
                Modifier
                    // Measured even while it gives way, to know when there is room for it again.
                    .placedIf(bannerShown)
                    .semantics { traversalIndex = TableSpec.BANNER_ORDER }
                    .safeTopPadding()
                    .padding(start = 12.dp, top = TableSpec.TOP_BAR.dp + chipsClear, end = 12.dp)
                    .tabletWidth()
                    .onSizeChanged { onBannerHeight(with(density) { it.height.toDp().value }) },
        )
    }
    if (chips != null) {
        SportChipsRow(
            chips,
            onSportChoose,
            Modifier
                .safeTopPadding()
                .padding(top = TableSpec.TOP_BAR.dp)
                .onSizeChanged { onChipsHeight(with(density) { it.height.toDp().value }) }
                .semantics {
                    traversalIndex = TableSpec.BAR_ORDER
                },
        )
    }
    TopBar(
        onSearch = onSearch,
        interestActions = interestActions,
        menu = menu,
        modifier =
            Modifier.fillMaxWidth().semantics {
                isTraversalGroup = true
                traversalIndex = TableSpec.BAR_ORDER
            },
    )
}

private fun Modifier.placedIf(placed: Boolean): Modifier =
    layout { measurable, constraints ->
        val content = measurable.measure(constraints)
        layout(content.width, content.height) { if (placed) content.place(0, 0) }
    }

/** The table area in dp; [short] is a window so low that pins may have to be spread (task 2882). */
private data class TableSize(
    val width: Float,
    val height: Float,
    val short: Boolean,
    val window: Size,
)

private class TableActions(
    val dealAgain: () -> Unit,
    val cardClick: (String) -> Unit,
    val cardHold: (String) -> Unit,
    val dismissNotice: () -> Unit,
    val grid: GridLink,
    val overlay: TableOverlayLink,
)

/** The cards the window holds, and under the sport chips on a short one (else null). */
private class CapacityLink(
    val plain: (Int) -> Unit,
    val underChips: (Int?) -> Unit,
)

/**
 * What the table tells its ViewModel about the grid: a pinned card's slot, the column count, and
 * how many cards the window holds (task 554).
 */
private class GridLink(
    val keepSlot: (String, Int) -> Unit,
    val columns: (Int) -> Unit,
    val capacity: CapacityLink,
    val keepSpot: (String, TableSpot) -> Unit,
    val window: (TableWindow) -> Unit,
    val tilts: (Map<String, Float>) -> Unit,
)

/** What [DealtTable] lays out first: the deal's note, measured but not drawn, then the table. */
private enum class NoteSlot { MEASURE, TABLE }

/**
 * The dealt table. The deal's note (the toast or the tip) lies over the deck, so it is measured
 * first and the cards are laid out above it (task 426): no card lies under the note, whatever the
 * width, the font scale or the banner. The room is kept until the next deal, so putting the note
 * away moves no card.
 */
@Composable
private fun DealtTable(
    state: TableUiState.Dealt,
    size: TableSize,
    reduceMotion: Boolean,
    actions: TableActions,
) {
    // Saved: a fold recreates the activity, maybe after the note was put away (task 2883).
    val note = rememberSaveable(state.number) { mutableStateOf(state.notice) }.value
    val fontScale = LocalDensity.current.fontScale
    SubcomposeLayout { constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val noteHeight =
            note
                ?.let { notice ->
                    subcompose(NoteSlot.MEASURE) {
                        // Measured only: never placed, and never read by TalkBack.
                        FanDeckTheme(darkTheme = true) {
                            NotePill(notice, state.cards.size, Modifier.clearAndSetSemantics {})
                        }
                    }.maxOfOrNull { it.measure(loose).height }
                }?.toDp()
                ?.value ?: 0f
        val noted =
            note?.let { maxOf(TableSpec.DECK_STRIP, noteBottom(it) + noteHeight + TableSpec.NOTE_GAP) }
                ?: TableSpec.DECK_STRIP
        // The note gives way before the cards do (task 2882).
        val count = state.places ?: state.dealtCount
        val room = !size.short || TableGeometry.readable(count, size.width, size.height, fontScale, noted)
        val bottom = if (room) noted else TableSpec.DECK_STRIP
        val shown = if (room) state else state.copy(notice = null)
        val table =
            subcompose(NoteSlot.TABLE) {
                Box(Modifier.fillMaxSize()) { DealtCards(shown, size, bottom, reduceMotion, actions) }
            }.map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) { table.forEach { it.place(0, 0) } }
    }
}

/** How far above the table's bottom edge [notice]'s note lies (its bottom edge), in dp. */
private fun noteBottom(notice: TableNotice): Float =
    when (notice) {
        TableNotice.RANDOM_DEAL -> TableSpec.TOAST_BOTTOM
        TableNotice.TIP -> TableSpec.TIP_BOTTOM
    }

@Composable
private fun DealtCards(
    state: TableUiState.Dealt,
    size: TableSize,
    bottom: Float,
    reduceMotion: Boolean,
    actions: TableActions,
) {
    val (width, height, short) = size
    // Sized from the window (task 419). Chosen for the deal, so a card put down never reflows the grid.
    val fontScale = LocalDensity.current.fontScale
    // With places (task 2518) they, not the number of cards, set the columns, rows and card size.
    val gridCount = state.places ?: state.dealtCount
    val columns =
        remember(width, height, bottom, gridCount, fontScale) {
            TableGeometry.columns(width, height, gridCount, fontScale, bottom)
        }
    LaunchedEffect(columns) { actions.grid.columns(columns) }
    val window = TableWindow(width, height, bottom, fontScale)
    LaunchedEffect(window) { actions.grid.window(window) }
    val area = TableArea(width, height, columns, bottom)
    // Pinned cards resting on the table: they stay put when the deck deals again.
    // Their tilts also survive activity recreation on rotation, so edge-clamped pins do not shift.
    val resting = remember { mutableMapOf<String, CardBox>() }
    val savedTilts = rememberSaveable(saver = TiltsSaver) { mutableMapOf<String, Float>() }
    val dealtCards = state.cards.take(state.dealtCount)
    // Laid out for every card on the grid: a card put down into a new row resizes the rest.
    val total = state.places?.let { maxOf(it, state.cards.count { c -> c.offGrid == null }) } ?: state.cards.size
    val deal =
        remember(state.number, area, TableGeometry.rows(total, area)) {
            val pinnedIds = dealtCards.filter { it.pinned }.mapTo(mutableSetOf()) { it.athlete.key }
            val kept = resting.filterKeys { it in pinnedIds }
            val boxes = TableGeometry.boxes(dealtCards, state.seed, area, kept, total, state.places, savedTilts)
            resting.clear()
            DealLayout(boxes, stayed = kept.keys)
        }
    // Cards put down from the overlay since the deal, each in a free slot; the dealt cards stay put.
    val extras = state.cards.drop(state.dealtCount)
    val landed = remember(deal, extras.map { it.athlete.key }) { landedBoxes(state, deal.boxes, total, area) }
    val dealt = DealLayout(deal.boxes + landed, deal.stayed)
    recordPinnedTilts(state.cards, dealt.boxes, resting, savedTilts)
    ReportTilts(resting, actions.grid.tilts)
    val unsaved = unsavedSlots(state.cards.zip(dealt.boxes), area)
    LaunchedEffect(state.number, unsaved) {
        unsaved.forEach { (card, box) -> actions.grid.keepSlot(card.athlete.key, TableGeometry.slot(box, area)) }
    }
    val cardWidth = TableGeometry.cardWidth(total, area)
    val deckTop = height - TableSpec.DECK_STRIP
    val deckLeft = (width - cardWidth) / 2
    Deck(
        cardWidth = cardWidth.dp,
        onDealAgain = actions.dealAgain,
        modifier = Modifier.offset(deckLeft.dp, deckTop.dp).semantics { traversalIndex = TableSpec.DECK_ORDER },
    )
    // A deal flies from the deck once: coming back to the table (from search) shows it at rest.
    var played by rememberSaveable { mutableIntStateOf(0) }
    val fresh = remember(state.number) { state.number > played }
    LaunchedEffect(state.number) { played = maxOf(played, state.number) }
    val flights =
        TableGeometry.flightOrder(
            // A card put down from the overlay lands from above; it does not fly from the deck.
            state.cards.filter { it.landings == 0 },
            dealt.stayed,
            animate = !reduceMotion && fresh,
        )
    val moved = rememberMovedCards(state.number)
    moved.window = size.window
    KeepDroppedSpots(state.cards.zip(dealt.boxes), CardDrag(cardWidth, area, moved), actions.grid.keepSpot)
    val apart = rememberApart(state, dealt.boxes, CardDrag(cardWidth, area, moved, short))
    val drag = CardDrag(cardWidth, area, moved, short, apart)
    CardList(state, dealt.boxes, flights, drag, deckLeft to deckTop, actions, reduceMotion)
    val settle = if (flights.isEmpty()) 0L else (flights.size - 1L) * TableSpec.STAGGER_MILLIS + TableSpec.DEAL_MILLIS
    AfterDeal(state, settle, actions.dismissNotice)
}

/**
 * What waits for the deal to land ([settle] ms): the deal's note, and the loading of the signature
 * sounds, those of the cards on the table first.
 */
@Composable
private fun AfterDeal(
    state: TableUiState.Dealt,
    settle: Long,
    onDismissNotice: () -> Unit,
) {
    Notice(state, settle, onDismissNotice)
    val feedback = LocalCardFeedback.current
    val sounds = state.cards.mapNotNull { it.athlete.signature?.sound }
    LaunchedEffect(feedback, state.number, sounds) {
        delay(settle)
        feedback.signaturesInView(sounds)
    }
}

/**
 * Where cards lie instead of where they were dealt or left: spread on a short window while pins
 * cover each other (task 2882), and out of the way of cards moved on another window (task 2943).
 * Worked out once for a window, a table and its cards, so a card dropped by hand moves no other.
 */
@Composable
private fun rememberApart(
    state: TableUiState.Dealt,
    boxes: List<CardBox>,
    drag: CardDrag,
): List<CardBox?> {
    // The window the deal was first laid out on: where the cards nobody moved were arranged.
    val window = listOf(drag.moved.window.width, drag.moved.window.height)
    val dealtHere = rememberSaveable(state.number) { window } == window
    val keys = listOf(state.number, drag.area, drag.moved.window, drag.short, state.cards.map { it.athlete.key })
    val (spread, crowded) =
        remember(keys) {
            val spread = if (drag.short) spreadCovered(state.cards, boxes, drag.cardWidth, drag.area) else null
            val spreadDrag = CardDrag(drag.cardWidth, drag.area, drag.moved, drag.short, spread.orEmpty())
            val lying =
                state.cards.zip(boxes).mapIndexed { index, (card, box) ->
                    val id = card.athlete.key
                    val here = drag.moved.isMovedHere(id)
                    val claim =
                        when {
                            here -> Claim.DRAGGED_HERE
                            card.pinned && card.spot != null -> Claim.MOVED_PIN
                            drag.moved.isMoved(id) -> Claim.MOVED
                            else -> Claim.DEALT
                        }
                    val shown = spreadDrag.frame(index, card, box).shown(id, drag.moved)
                    Lying(shown, drag.moved.z(id), claim, if (drag.moved.isMoved(id)) here else dealtHere)
                }
            // With nothing moved by hand, or all of it arranged on this window, the cards are as they should be.
            val rearranged = lying.any { it.claim != Claim.DEALT } && lying.any { !it.here }
            spread to lying.takeIf { rearranged && !allStay(it, drag.cardWidth, drag.area) }
        }
    // Finding spots can take many frames: it is done off the composition, and the cards then move.
    var moves by remember(keys) { mutableStateOf(emptyList<CardBox?>()) }
    val context = LocalRoomContext.current
    if (crowded != null) {
        LaunchedEffect(keys) { moves = withContext(context) { makeRoom(crowded, drag.cardWidth, drag.area) } }
    }
    return List(state.cards.size) { moves.getOrNull(it) ?: spread?.getOrNull(it) }
}

/**
 * Where [makeRoom] searches. The app's table gives it a background dispatcher; left empty, in tests
 * and previews, the search runs on the composition's own, which they wait for.
 */
internal val LocalRoomContext = staticCompositionLocalOf<CoroutineContext> { EmptyCoroutineContext }

/** Tells the tilts the pins rest at, which the next deal is planned with (task 2565). */
@Composable
private fun ReportTilts(
    resting: Map<String, CardBox>,
    report: (Map<String, Float>) -> Unit,
) {
    val tilts = resting.mapValues { it.value.rotation }
    LaunchedEffect(tilts) { report(tilts) }
}

/** Where the cards put down since the deal lie, on a grid of [total] beside the [dealt] ones. */
private fun landedBoxes(
    state: TableUiState.Dealt,
    dealt: List<CardBox>,
    total: Int,
    area: TableArea,
): List<CardBox> =
    TableGeometry.landingBoxes(
        dealt,
        state.cards.drop(state.dealtCount),
        state.seed,
        area,
        total,
        covers = movedPinRects(state, total, area),
        givenUp = state.givenUp,
        places = state.places ?: total,
    )

/** Where the pins that take no grid place lie now, on a grid of [count] (task 2518). */
private fun movedPinRects(
    state: TableUiState.Dealt,
    count: Int,
    area: TableArea,
): List<PlaceRect> =
    state.cards
        .mapNotNull { card -> card.offGrid?.let { card.spot ?: it } }
        .map { TableGeometry.spotRect(it, count, area) }

/**
 * The pinned cards that save the slot they lie in: one pinned without a slot (dealt, put down, or
 * pinned on the overlay), and one never moved that was dealt into another place (task 2518).
 */
private fun unsavedSlots(
    cards: List<Pair<TableCardUi, CardBox>>,
    area: TableArea,
): List<Pair<TableCardUi, CardBox>> =
    cards.filter { (card, box) ->
        val replaced = card.place != null && card.spot == null && card.slot != TableGeometry.slot(box, area)
        card.pinned && box.onGrid && (card.slot == null || replaced)
    }

/**
 * A card dragged in this deal and pinned after, with no spot saved yet, keeps the spot it was left
 * at (task 555); a card pinned first saves its spot as it is dropped. So does a card pinned again
 * while it lies off the grid (task 2518).
 */
@Composable
private fun KeepDroppedSpots(
    cards: List<Pair<TableCardUi, CardBox>>,
    drag: CardDrag,
    keepSpot: (String, TableSpot) -> Unit,
) {
    val unsaved =
        cards.filter { (card, box) ->
            card.pinned && card.spot == null && (drag.moved.isMoved(card.athlete.key) || !box.onGrid)
        }
    LaunchedEffect(unsaved) {
        unsaved.forEach { (card, box) ->
            val at = drag.moved.shown(card.athlete.key, box, drag.cardWidth, drag.area)
            keepSpot(card.athlete.key, TableGeometry.toSpot(at.x, at.y, drag.cardWidth, drag.area))
        }
    }
}

/** What a card needs to be dragged about the table and drawn where it was left (task 421). */
private class CardDrag(
    val cardWidth: Float,
    val area: TableArea,
    val moved: MovedCards,
    val short: Boolean = false,
    /** Where cards lie instead, by index, where they would hide each other; nothing of it is saved. */
    val apart: List<CardBox?> = emptyList(),
) {
    /**
     * Card [index] lies where it was dragged on this table, else out of the way, else at a pin's saved
     * spot, else in [dealt]. On a [short] window, and for a pin after the window changed, a drag made
     * on the other table gives way to the last three.
     */
    fun frame(
        index: Int,
        card: TableCardUi,
        dealt: CardBox,
    ): DragFrame {
        val instead = apart.getOrNull(index)
        val saved = card.spot.takeIf { card.pinned && instead == null }
        val refit = instead != null || (saved != null && (short || !moved.isMovedHere(card.athlete.key)))
        return DragFrame(instead ?: dealt, cardWidth, area, saved, refit)
    }
}

private data class DealLayout(
    val boxes: List<CardBox>,
    val stayed: Set<String>,
)

private fun recordPinnedTilts(
    cards: List<TableCardUi>,
    boxes: List<CardBox>,
    resting: MutableMap<String, CardBox>,
    savedTilts: MutableMap<String, Float>,
) {
    val pinnedIds = cards.filter { it.pinned }.mapTo(mutableSetOf()) { it.athlete.key }
    savedTilts.keys.retainAll(pinnedIds)
    cards.zip(boxes).forEach { (card, box) ->
        if (card.pinned) {
            resting[card.athlete.key] = box
            savedTilts[card.athlete.key] = box.rotation
        }
    }
}

private val TiltsSaver =
    listSaver<MutableMap<String, Float>, Any>(
        save = { tilts -> tilts.entries.flatMap { (key, rotation) -> listOf(key, rotation) } },
        restore = { saved ->
            mutableMapOf<String, Float>().apply {
                saved.chunked(2).forEach { pair ->
                    val key = pair.getOrNull(0) as? String
                    val rotation = pair.getOrNull(1) as? Float
                    if (key != null && rotation != null) put(key, rotation)
                }
            }
        },
    )

@Composable
private fun CardList(
    state: TableUiState.Dealt,
    boxes: List<CardBox>,
    flights: Map<String, Int>,
    drag: CardDrag,
    deck: Pair<Float, Float>,
    actions: TableActions,
    reduceMotion: Boolean,
) {
    val listLabel = stringResource(Res.string.table_cards)
    val dealAgainLabel = stringResource(Res.string.table_deal_again)
    val pickUp = stringResource(Res.string.table_pick_up)
    // A card is held for longer than the system's long press before its pin steps.
    val system = LocalViewConfiguration.current
    val holding =
        remember(system) {
            object : ViewConfiguration by system {
                override val longPressTimeoutMillis: Long = PinSpec.HOLD_MILLIS
            }
        }
    Box(
        // The list ends where the deck begins: the screen reader is given only what of a node
        // nothing above it covers, and a full table list hid the deck from it (task 2558).
        Modifier.fillMaxWidth().height(deck.second.coerceAtLeast(0f).dp).semantics {
            paneTitle = listLabel
            isTraversalGroup = true
            collectionInfo = CollectionInfo(rowCount = state.cards.size, columnCount = 1)
            customActions =
                listOf(
                    CustomAccessibilityAction(dealAgainLabel) {
                        actions.dealAgain()
                        true
                    },
                )
        },
    ) {
        state.cards.zip(boxes).forEachIndexed { index, (card, dealtBox) ->
            key(state.number, card.athlete.key) {
                val presses = remember { MutableInteractionSource() }
                val id = card.athlete.key
                // A pinned card lies where it was last dropped, in this deal or an earlier one (task 555).
                val frame = drag.frame(index, card, dealtBox)
                val box = frame.shown(id, drag.moved)
                CompositionLocalProvider(LocalViewConfiguration provides holding) {
                    FlyingCard(
                        card = card,
                        box = box,
                        cardWidth = drag.cardWidth,
                        from = (deck.first - box.x) to (deck.second - box.y),
                        order = flights[id],
                        lifted = id == actions.overlay.liftedId,
                        reduceMotion = reduceMotion,
                        modifier =
                            Modifier
                                .tableSlot(id, box, index, actions.overlay)
                                .dragAround(id, frame, drag.moved) { spot -> actions.grid.keepSpot(id, spot) }
                                .holdRing(presses, reduceMotion)
                                .combinedClickable(
                                    interactionSource = presses,
                                    indication = LocalIndication.current,
                                    onClickLabel = pickUp,
                                    onLongClickLabel = holdLabel(id, card.pinned),
                                    onLongClick = { actions.cardHold(card.athlete.key) },
                                ) { actions.cardClick(card.athlete.key) },
                    )
                }
            }
        }
    }
}

/** The accessibility action of a held card: its pin's next step. [pinned] is the table's view when no host is above. */
@Composable
private fun holdLabel(
    key: String,
    pinned: Boolean,
): String = pinActionLabel(LocalPinControl.current.stateOf(key, if (pinned) PinState.QUIET else PinState.OFF))

/** A card's place on the table: where it lies, its turn in deal order, and its spot for the overlay. */
private fun Modifier.tableSlot(
    id: String,
    box: CardBox,
    index: Int,
    overlay: TableOverlayLink,
): Modifier =
    offset(box.x.dp, box.y.dp)
        .testTag("table-card-$index")
        .onGloballyPositioned {
            overlay.onCardSpot(id, CardSpot(Rect(it.positionInRoot(), it.size.toSize()), box.rotation))
        }.semantics {
            traversalIndex = index.toFloat()
            collectionItemInfo = CollectionItemInfo(index, 1, 0, 1)
        }

/**
 * One card: it flies from the deck ([from] is the deck's offset from its resting place) and
 * flips as it lands, starting [order] staggers after the first. A null [order] rests at once.
 * While [lifted] the card is up in the overlay and leaves a gap; each landing from the overlay
 * plays `.card.landed` (overshoot, then a glow that stays).
 */
@Composable
private fun FlyingCard(
    card: TableCardUi,
    box: CardBox,
    cardWidth: Float,
    from: Pair<Float, Float>,
    order: Int?,
    lifted: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val landing = rememberLanding(card.landings, reduceMotion)
    val time = remember { Animatable(if (order == null) 1f else 0f) }
    LaunchedEffect(time) {
        if (order != null) {
            time.animateTo(
                1f,
                tween(TableSpec.DEAL_MILLIS, delayMillis = order * TableSpec.STAGGER_MILLIS, easing = LinearEasing),
            )
        }
    }
    val showBack by remember { derivedStateOf { TableGeometry.flipAngle(time.value) > TableSpec.QUARTER_TURN } }
    val density = LocalDensity.current
    val tilt = LocalTableTilt.current
    val depth = remember(card.athlete.key) { cardDepth(card.athlete.key) }
    Box(
        modifier
            .graphicsLayer {
                val t = time.value
                val travel = TableSpec.FlightEasing.transform((t / TableSpec.TRAVEL_END).coerceIn(0f, 1f))
                val px = density.density
                // Read here, in the draw phase: the phone's movement redraws the cards, it does not recompose them.
                val drift = cardDrift(tilt.value, depth)
                translationX = (lerp(from.first, 0f, travel) + drift.x) * px
                translationY = (lerp(from.second, 0f, travel) + drift.y) * px
                rotationZ = lerp(0f, box.rotation, travel) + drift.rotation
                val land = landing.time.value
                val scale = TableGeometry.scale(t) * LandingKeyframes.landScale(land)
                scaleX = scale
                scaleY = scale
                alpha = if (lifted) 0f else (t / TableSpec.FADE_END).coerceIn(0f, 1f) * LandingKeyframes.landAlpha(land)
                rotationY = TableGeometry.flipAngle(t)
                cameraDistance = TableSpec.CAMERA_DISTANCE * px
            }.landingGlow(landing.glow),
    ) {
        if (showBack) {
            // Turned once more so the back's letter reads the right way round mid-flip.
            TableCardBack(cardWidth.dp, Modifier.graphicsLayer { rotationY = TableSpec.HALF_TURN })
        } else {
            TableCard(
                card.athlete,
                cardWidth.dp,
                pinned = card.pinned,
                alertsOn = card.alertsOn,
                wildcard = card.wildcard,
                badge = card.badge,
                textScale = tableCardTextScale(density.fontScale),
            )
        }
    }
}

/** `.card.landed` and its glow, as functions of keyframe time (0 to 1). */
internal object LandingKeyframes {
    /** `@keyframes landed`, scale: 1.04, .97 at 25%, 1.01 at 55%, then 1. */
    fun landScale(t: Float): Float =
        when {
            t < TableSpec.LAND_DIP_AT -> {
                lerp(TableSpec.LAND_START_SCALE, TableSpec.LAND_DIP_SCALE, t / TableSpec.LAND_DIP_AT)
            }

            t < TableSpec.LAND_RISE_AT -> {
                val part = (t - TableSpec.LAND_DIP_AT) / (TableSpec.LAND_RISE_AT - TableSpec.LAND_DIP_AT)
                lerp(TableSpec.LAND_DIP_SCALE, TableSpec.LAND_RISE_SCALE, part)
            }

            else -> {
                lerp(TableSpec.LAND_RISE_SCALE, 1f, (t - TableSpec.LAND_RISE_AT) / (1f - TableSpec.LAND_RISE_AT))
            }
        }

    /** `@keyframes landed`, opacity: in by 25%. */
    fun landAlpha(t: Float): Float = (t / TableSpec.LAND_DIP_AT).coerceIn(0f, 1f)

    /** `@keyframes glow`: up to full at 30%, then down to .45, where it stays. */
    fun glow(t: Float): Float =
        if (t < TableSpec.GLOW_PEAK_AT) {
            t / TableSpec.GLOW_PEAK_AT
        } else {
            lerp(1f, TableSpec.GLOW_REST, (t - TableSpec.GLOW_PEAK_AT) / (1f - TableSpec.GLOW_PEAK_AT))
        }
}

/** A card's landing from the overlay: [time] runs `@keyframes landed`, [glow] the glow's opacity. */
private class Landing(
    val time: Animatable<Float, *>,
    val glow: Animatable<Float, *>,
)

/** Plays the landing each time [landings] goes up; a card that never landed rests with no glow. */
@Composable
private fun rememberLanding(
    landings: Int,
    reduceMotion: Boolean,
): Landing {
    val landing = remember(landings) { Landing(Animatable(if (landings > 0) 0f else 1f), Animatable(0f)) }
    LaunchedEffect(landing) {
        if (landings == 0) return@LaunchedEffect
        if (reduceMotion) {
            // Reduce motion: the card fades into place, with its glow at rest.
            launch { landing.glow.animateTo(TableSpec.GLOW_REST, tween(TableSpec.LAND_FADE_MILLIS)) }
            landing.time.animateTo(1f, tween(TableSpec.LAND_FADE_MILLIS, easing = LinearEasing))
            return@LaunchedEffect
        }
        launch {
            landing.glow.animateTo(1f, tween(TableSpec.GLOW_MILLIS, TableSpec.GLOW_DELAY_MILLIS, LinearEasing))
        }
        landing.time.animateTo(1f, tween(TableSpec.LAND_MILLIS, TableSpec.LAND_DELAY_MILLIS, LinearEasing))
    }
    return landing
}

/**
 * `.card.landed:before`: an amber glow 10dp round the card, under it. [glow] is the keyframe time,
 * or with reduce motion the glow's level itself.
 */
private fun Modifier.landingGlow(glow: Animatable<Float, *>): Modifier =
    drawBehind {
        val value = glow.value
        if (value <= 0f) return@drawBehind
        val level = if (glow.targetValue == TableSpec.GLOW_REST) value else LandingKeyframes.glow(value)
        val spread = TableSpec.GLOW_SPREAD * density
        val glowSize = Size(size.width + 2 * spread, size.height + 2 * spread)
        val brush =
            circleBrush(
                0f to TableTokens.FoilBright.copy(alpha = TableSpec.GLOW_ALPHA),
                TableSpec.GLOW_STOP to Color.Transparent,
                center = center,
                radius = hypot(glowSize.width, glowSize.height) / 2,
            )
        drawRoundRect(
            brush = brush,
            topLeft = Offset(-spread, -spread),
            size = glowSize,
            cornerRadius = CornerRadius(TableSpec.GLOW_CORNER * density),
            alpha = level,
        )
    }

/** The felt or linen, the lamp's warm glow and the edge vignette (`.felt`, `.lamp`). */
@Composable
private fun TableSurface(
    surface: TableSurfaceSpec,
    modifier: Modifier = Modifier,
) {
    val glow =
        remember(surface) {
            listOf(TableColorStop(0f, surface.lampGlow), TableColorStop(TableSpec.GLOW_END, Color.Transparent))
                .radialBrush(TableTokens.LampEllipse)
        }
    val vignette =
        remember(surface) {
            listOf(
                TableColorStop(0f, Color.Transparent),
                TableColorStop(surface.vignetteStart, Color.Transparent),
                TableColorStop(1f, surface.vignette),
            ).radialBrush(TableTokens.VignetteEllipse)
        }
    Box(
        modifier
            .tableGradient(surface)
            .drawBehind {
                drawRect(glow)
                drawRect(vignette)
            },
    )
}

/** Logo and the search button over a fade of the background (`.hdr`). */
@Composable
private fun TopBar(
    onSearch: () -> Unit,
    interestActions: TableInterestActions,
    menu: OverflowState,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < TableSpec.DARK_LUMINANCE
    val fade = Brush.verticalGradient(listOf(colors.background.copy(alpha = TableSpec.HEADER_ALPHA), Color.Transparent))
    Box(modifier.background(fade).safeTopPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(TableSpec.TOP_BAR.dp).padding(start = 20.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text =
                    buildAnnotatedString {
                        append(stringResource(Res.string.table_logo_start))
                        withStyle(
                            SpanStyle(color = colors.tertiary),
                        ) { append(stringResource(Res.string.table_logo_end)) }
                    },
                modifier = Modifier.weight(1f).semantics { heading() },
                style = TextStyle(fontFamily = TableTokens.CardFont, fontWeight = FontWeight.Black, fontSize = 22.sp),
                color = colors.onBackground,
            )
            val fill = if (dark) TableSpec.BUTTON_FILL_DARK else TableSpec.BUTTON_FILL_LIGHT
            val line = if (dark) TableSpec.BUTTON_LINE_DARK else TableSpec.BUTTON_LINE_LIGHT
            Box(
                modifier =
                    Modifier
                        .size(48.dp)
                        .background(colors.onBackground.copy(alpha = fill), CircleShape)
                        .border(1.dp, colors.onBackground.copy(alpha = line), CircleShape)
                        .clickable(role = Role.Button, onClick = onSearch)
                        .testTag("table-search-button"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = SearchIcon,
                    contentDescription = stringResource(Res.string.table_search),
                    modifier = Modifier.size(22.dp),
                    tint = colors.onBackground,
                )
            }
            Overflow(interestActions, menu)
        }
    }
}

/**
 * The overflow menu, which stands in for Settings until there is one: "Why these cards?" (the
 * sheet, also while the banner is hidden), "Show Dealt for you" once it is hidden, and "Reset
 * interests".
 */
@Composable
private fun Overflow(
    actions: TableInterestActions,
    menu: OverflowState,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag("table-overflow-button")) {
            Icon(
                imageVector = OverflowIcon,
                contentDescription = stringResource(Res.string.interest_overflow),
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val item: @Composable (StringResource, Boolean, () -> Unit) -> Unit = { text, enabled, action ->
                DropdownMenuItem(
                    text = { Text(stringResource(text)) },
                    enabled = enabled,
                    onClick = {
                        open = false
                        action()
                    },
                )
            }
            actions.deck?.let { item(Res.string.deck_overflow, true, it) }
            item(Res.string.interest_overflow_why, menu.canReset, actions.why)
            if (menu.canShowBanner) item(Res.string.interest_banner_show, true, actions.show)
            item(Res.string.interest_reset, menu.canReset, actions.reset)
            actions.settings?.let { item(Res.string.sports_overflow, true, it) }
            actions.about?.let { item(Res.string.about_overflow, true, it) }
        }
    }
}

/** Three dots, one over the other. */
private val OverflowIcon: ImageVector by lazy {
    ImageVector
        .Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            pathData =
                PathParser()
                    .parsePathString(
                        "M12 3.5a2 2 0 1 0 0 4a2 2 0 1 0 0-4zM12 10a2 2 0 1 0 0 4a2 2 0 1 0 0-4z" +
                            "M12 16.5a2 2 0 1 0 0 4a2 2 0 1 0 0-4z",
                    ).toNodes(),
            fill = SolidColor(Color.Black),
        ).build()
}

/** The deck at the bottom edge (`.deck`): five backs, mostly below the screen; tap to deal again. */
@Composable
private fun Deck(
    cardWidth: Dp,
    onDealAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(Res.string.table_deal_again)
    val shape = RoundedCornerShape(TableSpec.DECK_CORNER.dp)
    val shadow = TableTokens.surface(MaterialTheme.colorScheme.background.luminance() < TableSpec.DARK_LUMINANCE)
    Box(
        modifier
            .size(cardWidth, cardWidth * TableSpec.CARD_ASPECT)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onDealAgain)
            .testTag("table-deck")
            .semantics { contentDescription = label },
    ) {
        repeat(TableSpec.DECK_CARDS) { k ->
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = -k * TableSpec.DECK_RISE * density
                        rotationZ = k * TableSpec.DECK_TURN + TableSpec.DECK_TURN_START
                    }.tableShadow(2.dp, shadow.cardShadow, shape)
                    .background(Brush.linearGradient(listOf(DeepGreen, NightGreen)), shape)
                    .border(TableSpec.DECK_BORDER.dp, TableTokens.WildcardTag, shape),
                contentAlignment = Alignment.TopCenter,
            ) {
                if (k == TableSpec.DECK_CARDS - 1) {
                    Text(
                        text = stringResource(Res.string.table_card_back_letter),
                        modifier = Modifier.padding(top = TableSpec.DECK_LETTER_TOP.dp).clearAndSetSemantics {},
                        style =
                            TextStyle(
                                fontFamily = TableTokens.CardFont,
                                fontWeight = FontWeight.Black,
                                fontSize = with(LocalDensity.current) { TableSpec.DECK_LETTER.dp.toSp() },
                            ),
                        color = TableTokens.FoilBright,
                    )
                }
            }
        }
    }
}

/** True while the first start's sports picker covers the table: the deal's note waits for it to go. */
val LocalTableCovered = staticCompositionLocalOf { false }

/**
 * The first-launch toast (`.toast`) or the tip (`.tip`), shown once the deal has landed
 * ([settle] milliseconds) and nothing covers the table ([LocalTableCovered]). The toast hides
 * itself after a few seconds; either hides on tap.
 */
@Composable
private fun Notice(
    state: TableUiState.Dealt,
    settle: Long,
    onDismiss: () -> Unit,
) {
    val notice = state.notice ?: return
    var shown by remember(state.number) { mutableStateOf(settle == 0L) }
    val covered = LocalTableCovered.current
    LaunchedEffect(state.number, notice, covered) {
        if (covered) return@LaunchedEffect
        delay(settle)
        shown = true
        if (notice == TableNotice.RANDOM_DEAL) {
            delay(TableSpec.TOAST_MILLIS)
            onDismiss()
        }
    }
    if (!shown) return
    // Both notes are dark glass in either theme, as in the mockup.
    FanDeckTheme(darkTheme = true) {
        Box(Modifier.fillMaxSize()) {
            val dismiss = stringResource(Res.string.table_dismiss)
            val tap = Modifier.clickable(onClickLabel = dismiss, onClick = onDismiss)
            NotePill(
                notice,
                state.cards.size,
                Modifier.align(Alignment.BottomCenter).padding(bottom = noteBottom(notice).dp),
                tap,
            )
        }
    }
}

/** [notice]'s note as it lies over the deck; [DealtTable] also measures it to keep its room clear. */
@Composable
private fun NotePill(
    notice: TableNotice,
    count: Int,
    modifier: Modifier,
    tap: Modifier = Modifier,
) {
    when (notice) {
        TableNotice.RANDOM_DEAL -> Notes.RandomDealToast(count, tap, modifier)
        TableNotice.TIP -> Notes.Tip(tap, modifier.tabletWidth().padding(horizontal = 16.dp))
    }
}

/** The two notes under the cards. */
private object Notes {
    @Composable
    fun RandomDealToast(
        count: Int,
        tap: Modifier,
        modifier: Modifier = Modifier,
    ) {
        val colors = MaterialTheme.colorScheme
        val shape = RoundedCornerShape(22.dp)
        Column(
            modifier =
                modifier
                    .background(colors.background.copy(alpha = TableSpec.NOTICE_FILL), shape)
                    .border(1.dp, colors.tertiary.copy(alpha = TableSpec.TOAST_LINE), shape)
                    .then(tap)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = pluralStringResource(Res.plurals.table_dealt_random, count, count),
                style = TextStyle(fontFamily = TableTokens.CardFont, fontWeight = FontWeight.Black, fontSize = 12.5.sp),
                color = colors.onBackground,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(Res.string.table_dealt_random_hint),
                modifier = Modifier.padding(top = 2.dp),
                style = TextStyle(fontFamily = TableTokens.CardFont, fontSize = 11.sp),
                color = colors.tertiary,
                textAlign = TextAlign.Center,
            )
        }
    }

    @Composable
    fun Tip(
        tap: Modifier,
        modifier: Modifier = Modifier,
    ) {
        val colors = MaterialTheme.colorScheme
        val shape = RoundedCornerShape(16.dp)
        val html = boldHtml(stringResource(Res.string.table_tip))
        // The words in bold are drawn in amber.
        val text =
            AnnotatedString(
                html.text,
                html.spanStyles.map { it.copy(item = it.item.merge(SpanStyle(color = colors.tertiary))) },
            )
        Row(
            modifier =
                modifier
                    .fillMaxWidth()
                    .background(colors.background.copy(alpha = TableSpec.TIP_FILL), shape)
                    .border(1.dp, colors.onBackground.copy(alpha = TableSpec.TIP_LINE), shape)
                    .then(tap)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(SparkIcon, contentDescription = null, modifier = Modifier.size(22.dp), tint = colors.tertiary)
            Text(
                text = text,
                style = TextStyle(fontFamily = TableTokens.CardFont, fontSize = 12.sp, lineHeight = 16.8.sp),
                color = colors.onBackground,
            )
        }
    }
}

@Composable
private fun EmptyTable(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(Res.string.table_empty),
        modifier = modifier.padding(24.dp),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center,
    )
}

/** The mockup's search glyph: a ring and a handle. */
private val SearchIcon: ImageVector by lazy {
    ImageVector
        .Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            pathData = PathParser().parsePathString("M17 10.5a6.5 6.5 0 1 1-13 0a6.5 6.5 0 1 1 13 0z").toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.2f,
        ).addPath(
            pathData = PathParser().parsePathString("M15.5 15.5 21 21").toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.4f,
            strokeLineCap = StrokeCap.Round,
        ).build()
}

/** The tip's four-point spark (`.tip-a`). */
private val SparkIcon: ImageVector by lazy {
    ImageVector
        .Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            pathData = PathParser().parsePathString("M12 2l2 7 7 3-7 3-2 7-2-7-7-3 7-3z").toNodes(),
            fill = SolidColor(Color.Black),
        ).build()
}

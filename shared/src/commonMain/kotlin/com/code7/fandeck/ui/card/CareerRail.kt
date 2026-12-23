@file:Suppress("TooManyFunctions") // one small composable per part of the rail keeps each function short

package com.code7.fandeck.ui.card

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.code7.fandeck.domain.RailRow
import com.code7.fandeck.domain.RailRowType
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.marks_new
import com.code7.fandeck.resources.rail_award_count
import com.code7.fandeck.resources.rail_died
import com.code7.fandeck.resources.rail_extra_teams_suffix
import com.code7.fandeck.resources.rail_left_prefix
import com.code7.fandeck.resources.rail_loan
import com.code7.fandeck.resources.rail_title
import com.code7.fandeck.ui.feedback.FeedbackEvent
import com.code7.fandeck.ui.feedback.LocalCardFeedback
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.code7.fandeck.ui.theme.TableTokens
import com.code7.fandeck.ui.theme.rememberReduceMotion
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private val LineX = 37.dp

/** The year column at font scale 1; it grows with the font scale. */
private val YearWidth = 30.dp
private val TitleSize = 9.5.sp
private val TextSize = 9.sp
private val CountSize = 8.sp
private val TagSize = 7.5.sp

internal object RailSpec {
    /** Delay between one row's entrance and the next. */
    const val STAGGER_MILLIS = 70
    const val ROW_IN_MILLIS = 450
    const val SELECT_MILLIS = 300

    /** The rail is opaque down to this fraction of its height, then fades out. */
    const val FADE_START = 0.82f
    const val LINE_GREEN_STOP = 0.4f
    const val LINE_END_ALPHA = 0.2f

    const val STAR_VIEWPORT = 24f
}

private val RowShape = RoundedCornerShape(9.dp)

private val StarPath =
    PathParser()
        .parsePathString(
            "M12 2.5l2.9 6 6.6.8-4.9 4.6 1.3 6.6L12 17.3l-5.9 3.2 1.3-6.6L2.5 9.3l6.6-.8z",
        ).toPath()

/**
 * The career rail beside the maximised card (`.rail` in `docs/design/table/main.html`): one row
 * per year, joined by a vertical line. Tapping a row reports its year; the caller owns the
 * selection. The rail lies on the dimmed table, so it uses the dark colours in both themes.
 *
 * It scrolls within the height it is given and fades out at the bottom. Rows slide in one after
 * another, starting after [startDelayMillis]; with reduce motion they are there at once.
 */
@Composable
fun CareerRail(
    rows: List<RailRow>,
    selectedYear: Int?,
    onSelectYear: (Int) -> Unit,
    modifier: Modifier = Modifier,
    startDelayMillis: Int = 0,
    markedYears: List<Int> = emptyList(),
) {
    val reduceMotion = rememberReduceMotion()
    val scroll = rememberScrollState()
    // A rail that opens on a selected year (the overlay keeps the year on reopening) keeps that
    // row at the top, not half a row below a clipped one (newer years are above it), while rows
    // above it settle, until the reader drags the rail or picks another year.
    // The first marked row (the latest year) is what the rail opens on, when no year is selected.
    val firstSelected = remember { selectedYear }
    val openingYear = remember { selectedYear ?: markedYears.firstOrNull() }
    var followOpeningYear by remember { mutableStateOf(openingYear != null) }
    if (selectedYear != firstSelected) followOpeningYear = false
    LaunchedEffect(scroll) {
        scroll.interactionSource.interactions.first { it is DragInteraction.Start }
        followOpeningYear = false
    }
    // Where each row sits in the rail. The scroll is re-applied as the rail's height settles, and
    // when the rail cannot scroll that far (an early year) it stops on a row's top edge instead.
    val rowTops = remember { mutableStateMapOf<Int, Int>() }
    CareerRailScrollEffects(scroll, rowTops, openingYear) { followOpeningYear }
    FanDeckTheme(darkTheme = true) {
        BoxWithConstraints(modifier = modifier.fadeOutBottom()) {
            // Room to scroll the last row up out of the faded area.
            val tail = if (constraints.hasBoundedHeight) maxHeight * (1f - RailSpec.FADE_START) else 0.dp
            Column {
                Text(
                    text = stringResource(Res.string.rail_title).uppercase(),
                    modifier = Modifier.padding(start = 6.dp, top = 2.dp, bottom = 6.dp).semantics { heading() },
                    color = MaterialTheme.colorScheme.primary,
                    style = sansStyle(TitleSize).copy(letterSpacing = 0.16.em),
                )
                Column(modifier = Modifier.verticalScroll(scroll)) {
                    // The year column grows with the font scale, and the line moves with it.
                    val yearWidth = YearWidth * LocalDensity.current.fontScale.coerceAtLeast(1f)
                    Column(modifier = Modifier.fillMaxWidth().railLine(yearWidth).selectableGroup()) {
                        rows.forEachIndexed { index, row ->
                            key(row.year) {
                                RailItem(
                                    row = row,
                                    modifier =
                                        Modifier.testTag("card-year-$index").onPlaced {
                                            rowTops[row.year] =
                                                it.positionInParent().y.roundToInt()
                                        },
                                    yearWidth = yearWidth,
                                    selected = row.year == selectedYear,
                                    marked = row.year in markedYears,
                                    onClick = { onSelectYear(row.year) },
                                    reduceMotion = reduceMotion,
                                    delayMillis = startDelayMillis + index * RailSpec.STAGGER_MILLIS,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(tail))
                }
            }
        }
    }
}

/**
 * Follows the opening year while [follow] says so, and ticks once per year row that the reader's own
 * scroll passes. The app only scrolls the rail while it follows, so nothing it does makes a tick.
 */
@Composable
private fun CareerRailScrollEffects(
    scroll: ScrollState,
    rowTops: Map<Int, Int>,
    openingYear: Int?,
    follow: () -> Boolean,
) {
    val feedback by rememberUpdatedState(LocalCardFeedback.current)
    LaunchedEffect(scroll) {
        snapshotFlow { if (follow()) openingScroll(rowTops, openingYear, scroll.maxValue) else null }
            .collect { target -> if (target != null && scroll.value != target) scroll.scrollTo(target) }
    }
    LaunchedEffect(scroll) {
        var last: Int? = null
        snapshotFlow { currentScrollYear(rowTops, scroll.value) }
            .collect { year ->
                val byReader = !follow() && scroll.isScrollInProgress
                val passedRow = last != null && year != null && year != last
                if (byReader && passedRow) feedback.play(FeedbackEvent.YEAR_TICK)
                last = year
            }
    }
}

/** The year whose row is at the top of the rail. */
private fun currentScrollYear(
    rowTops: Map<Int, Int>,
    scrollValue: Int,
): Int? =
    rowTops.entries
        .filter { it.value <= scrollValue }
        .maxByOrNull { it.value }
        ?.key

/**
 * The scroll that puts [year]'s row at the top of the rail, or, when the rail cannot scroll that
 * far ([maxScroll]), the last row top before it, so the top row is never cut in half.
 */
internal fun openingScroll(
    rowTops: Map<Int, Int>,
    year: Int?,
    maxScroll: Int,
): Int? {
    val top = year?.let(rowTops::get)
    return top?.let { rowTops.values.filter { it <= minOf(top, maxScroll) }.maxOrNull() ?: 0 }
}

@Composable
private fun RailItem(
    row: RailRow,
    modifier: Modifier,
    yearWidth: Dp,
    selected: Boolean,
    marked: Boolean,
    onClick: () -> Unit,
    reduceMotion: Boolean,
    delayMillis: Int,
) {
    val entrance = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            entrance.snapTo(1f)
        } else {
            entrance.animateTo(1f, tween(RailSpec.ROW_IN_MILLIS, delayMillis, EaseOut))
        }
    }
    val colors = MaterialTheme.colorScheme
    val pill by animateColorAsState(
        targetValue = if (selected) colors.tertiary else colors.tertiary.copy(alpha = 0f),
        animationSpec = if (reduceMotion) snap() else tween(RailSpec.SELECT_MILLIS, easing = EaseOut),
        label = "railPill",
    )

    val isAward = row.type == RailRowType.AWARD
    // Not by colour alone: a screen reader says the row is new.
    val newText = if (marked) stringResource(Res.string.marks_new) else null

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .changeMark(marked, reduceMotion, RowShape, tinted = false)
                .graphicsLayer {
                    alpha = entrance.value
                    translationX = (1f - entrance.value) * 24.dp.toPx()
                }.clip(RowShape)
                .background(pill)
                .selectable(selected = selected, role = Role.Tab, onClick = onClick)
                .semantics { if (newText != null) stateDescription = newText }
                .heightIn(min = 48.dp)
                .padding(start = 2.dp, top = 3.dp, end = 4.dp, bottom = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = row.year.toString(),
            // Never broken over two lines: large text widens the column (and moves the line).
            modifier = Modifier.width(yearWidth),
            maxLines = 1,
            softWrap = false,
            color = if (selected) colors.onTertiary else colors.onSurfaceVariant,
            style = monoStyle(TextSize),
        )
        Box(modifier = Modifier.width(14.dp), contentAlignment = Alignment.CenterStart) {
            if (isAward) {
                Star(if (selected) colors.onTertiary else colors.tertiary, Modifier.size(12.dp))
            } else {
                Dot(row.type)
            }
        }
        RowText(row, selected, isAward, Modifier.weight(1f))
    }
}

/** The row's label, events and awards (named, or counted). */
@Composable
private fun RowText(
    row: RailRow,
    selected: Boolean,
    isAward: Boolean,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = modifier) {
        val listed = row.awards.isNotEmpty()
        // Named honours are the row's text; an award row then has no label of its own.
        val label = if (listed && isAward) "" else railLabelText(row)
        if (label.isNotEmpty()) Label(row, label, selected, isAward)
        row.events.forEach { event -> EventText(event, selected, alone = label.isEmpty() && !listed) }
        if (listed) {
            row.awards.forEach { HonourText(it, selected, star = !isAward) }
        } else if (!isAward && row.awardCount > 0) {
            StarCount(row.awardCount, if (selected) colors.onTertiary else colors.tertiary)
        }
    }
}

@Composable
private fun Label(
    row: RailRow,
    baseLabel: String,
    selected: Boolean,
    awardRow: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val color =
        when {
            selected -> colors.onTertiary
            awardRow -> colors.onTertiaryContainer
            else -> colors.onSurface
        }
    val loan = stringResource(Res.string.rail_loan)
    val extraCount = if (row.extraTeams > 0) stringResource(Res.string.rail_extra_teams_suffix, row.extraTeams) else ""
    val hasLoanSuffix = row.loan

    val text: AnnotatedString =
        buildAnnotatedString {
            append(baseLabel)
            if (extraCount.isNotEmpty()) {
                withStyle(
                    monoStyle(TagSize).copy(color = if (selected) colors.onTertiary else colors.tertiary).toSpanStyle(),
                ) {
                    append(extraCount)
                }
            }
            if (row.loan && hasLoanSuffix) {
                append(" ")
                withStyle(
                    monoStyle(TagSize).copy(color = if (selected) colors.onTertiary else colors.primary).toSpanStyle(),
                ) {
                    append(loan)
                }
            }
        }
    Text(
        text = text,
        color = color,
        style = sansStyle(TextSize).copy(lineHeight = 1.2.em),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * One event's text (task 427), whatever its kind, in full: the rail scrolls, so it is never cut.
 * [alone] when the year has nothing but events, so the event reads as the row's label.
 */
@Composable
private fun EventText(
    text: String,
    selected: Boolean,
    alone: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    Text(
        text = text,
        modifier = Modifier.padding(top = 1.dp),
        color =
            when {
                selected -> colors.onTertiary
                alone -> colors.onSurface
                else -> colors.onSurfaceVariant
            },
        style =
            TextStyle(
                fontFamily = TableTokens.CardFont,
                fontWeight = FontWeight.Normal,
                fontSize = TextSize,
                lineHeight = 1.2.em,
            ),
    )
}

/** One honour of the year (tennis: a title) on a line of its own. */
@Composable
private fun HonourText(
    name: String,
    selected: Boolean,
    star: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.padding(top = 1.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // An award row already has its star in the glyph column.
        if (star) Star(if (selected) colors.onTertiary else colors.tertiary, Modifier.padding(top = 1.dp).size(8.dp))
        Text(
            text = name,
            color = if (selected) colors.onTertiary else colors.onSurface,
            style = sansStyle(TextSize).copy(lineHeight = 1.2.em),
        )
    }
}

/**
 * The year's dot: filled for national and youth teams, a ring otherwise.
 * Event and death rows get a ring in the text colour.
 */
@Composable
private fun Dot(type: RailRowType) {
    val colors = MaterialTheme.colorScheme
    val filled = type == RailRowType.NATIONAL || type == RailRowType.YOUTH
    val plain = type == RailRowType.EVENT || type == RailRowType.DEATH
    val ring =
        when {
            plain -> colors.onSurface
            filled -> colors.onPrimaryContainer
            else -> colors.primary
        }
    Box(
        modifier =
            Modifier
                .size(10.dp)
                .background(if (filled) ring else colors.background, CircleShape)
                .border(2.dp, ring, CircleShape),
    )
}

@Composable
private fun StarCount(
    count: Int,
    color: Color,
) {
    val description = pluralStringResource(Res.plurals.rail_award_count, count, count)
    Row(
        // As text, not a content description: the row merges it with the year and the label, and
        // TalkBack reads a merged content description instead of the text ("3 awards" alone).
        modifier = Modifier.padding(top = 1.dp).clearAndSetSemantics { text = AnnotatedString(description) },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Star(color, Modifier.size(8.dp))
        Text(text = count.toString(), color = color, style = monoStyle(CountSize))
    }
}

@Composable
private fun Star(
    color: Color,
    modifier: Modifier,
) {
    Canvas(modifier) {
        scale(size.width / RailSpec.STAR_VIEWPORT, pivot = Offset.Zero) { drawPath(StarPath, color) }
    }
}

/** The vertical line behind the dots, amber at the top running into green. */
@Composable
private fun Modifier.railLine(yearWidth: Dp): Modifier {
    val amber = MaterialTheme.colorScheme.tertiary
    val green = MaterialTheme.colorScheme.primary
    return drawBehind {
        val top = 6.dp.toPx()
        if (size.height <= top) return@drawBehind
        drawRect(
            brush =
                Brush.verticalGradient(
                    0f to amber,
                    RailSpec.LINE_GREEN_STOP to green,
                    1f to green.copy(alpha = RailSpec.LINE_END_ALPHA),
                    startY = top,
                    endY = size.height,
                ),
            topLeft = Offset((LineX + yearWidth - YearWidth).toPx(), top),
            size = Size(2.dp.toPx(), size.height - top),
        )
    }
}

private fun Modifier.fadeOutBottom(): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(
                brush = Brush.verticalGradient(RailSpec.FADE_START to Color.Black, 1f to Color.Transparent),
                blendMode = BlendMode.DstIn,
            )
        }

private fun sansStyle(size: TextUnit) =
    TextStyle(fontFamily = TableTokens.CardFont, fontWeight = FontWeight.Black, fontSize = size)

private fun monoStyle(size: TextUnit) =
    TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = size)

/**
 * The row's text: the UI adds "Left", "Died" and the award count so they can be translated. Empty
 * for a row of events only, whose events are its text.
 */
@Composable
private fun railLabelText(row: RailRow): String =
    when {
        row.type == RailRowType.DEATH -> {
            stringResource(Res.string.rail_died)
        }

        row.type == RailRowType.LEFT -> {
            stringResource(Res.string.rail_left_prefix) + row.label
        }

        row.type == RailRowType.AWARD && row.awardCount > 1 -> {
            pluralStringResource(Res.plurals.rail_award_count, row.awardCount, row.awardCount)
        }

        else -> {
            row.label
        }
    }

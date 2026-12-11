@file:Suppress("TooManyFunctions") // one small composable per part of the banner and the sheet

package com.code7.fandeck.ui.table

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.code7.fandeck.data.user.Interest
import com.code7.fandeck.data.user.InterestKind
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.interest_banner_hide
import com.code7.fandeck.resources.interest_banner_title
import com.code7.fandeck.resources.interest_banner_why
import com.code7.fandeck.resources.interest_banner_wildcards
import com.code7.fandeck.resources.interest_kind_country
import com.code7.fandeck.resources.interest_kind_position
import com.code7.fandeck.resources.interest_kind_sport
import com.code7.fandeck.resources.interest_kind_team
import com.code7.fandeck.resources.interest_mix_for_you
import com.code7.fandeck.resources.interest_mix_label
import com.code7.fandeck.resources.interest_mix_wildcards
import com.code7.fandeck.resources.interest_reset
import com.code7.fandeck.resources.interest_row_description
import com.code7.fandeck.resources.interest_share
import com.code7.fandeck.resources.interest_sheet_close
import com.code7.fandeck.resources.interest_sheet_done
import com.code7.fandeck.resources.interest_sheet_subtitle
import com.code7.fandeck.resources.interest_sheet_title
import com.code7.fandeck.ui.layout.tabletWidth
import com.code7.fandeck.ui.platform.BackHandler
import com.code7.fandeck.ui.theme.TableTokens
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** One learned interest as shown: [share] is its weight against the strongest one (0 to 1). */
data class InterestRow(
    val label: String,
    val kind: InterestKind,
    val share: Float,
)

/** How many interests the sheet draws bars for, and how many the banner names. */
private object InterestCounts {
    const val SHEET_ROWS = 5
    const val BANNER_CHIPS = 3
}

/**
 * The strongest interests (as many as the sheet draws), heaviest first. Sports are left out unless
 * [withSports] (a catalogue of one sport says nothing by them). A sport is stored by id, so [sportName]
 * gives its name; other keys are already names. Labels start with a capital.
 */
fun interestRows(
    weights: List<Interest>,
    withSports: Boolean = true,
    sportName: (String) -> String?,
): List<InterestRow> {
    val strongest =
        weights
            .filter { it.weight > 0.0 && (withSports || it.kind != InterestKind.SPORT) }
            .sortedWith(compareByDescending<Interest> { it.weight }.thenBy { it.kind }.thenBy { it.key })
            .take(InterestCounts.SHEET_ROWS)
    val top = strongest.firstOrNull()?.weight ?: return emptyList()
    return strongest.map { interest ->
        val name = if (interest.kind == InterestKind.SPORT) sportName(interest.key) else null
        InterestRow(
            label = (name ?: interest.key).replaceFirstChar { it.uppercase() },
            kind = interest.kind,
            share = (interest.weight / top).toFloat(),
        )
    }
}

/** Sizes and timings of the banner and the sheet (`main.html` screens 10 and 11). */
internal object InterestSpec {
    const val BANNER_FILL_DARK = 0.82f
    const val BANNER_FILL_LIGHT = 0.88f
    const val BANNER_LINE = 0.3f
    const val CHIP_FILL = 0.16f
    const val SCRIM_ALPHA = 0.55f
    const val SHEET_TINT = 0.06f
    const val TRACK_ALPHA = 0.1f
    const val DARK_LUMINANCE = 0.5f
    const val PERCENT = 100
    const val GROW_MILLIS = 700
    const val GROW_STAGGER_MILLIS = 120
    val Blur = 6.dp
    val Touch = 48.dp
    val ChipPadding = 8.dp

    /**
     * The banner's title row without its two texts: start padding 12, spark 14 and its gap 6, the
     * chip's gap 8, "Why these?"'s padding 16 and the hide button 48.
     */
    val TitleRowFixed = 104.dp
    val LabelWidth = 132.dp
    val BarHeight = 8.dp
}

/**
 * "Dealt for you" over a personalised deal (`.foryou`): the top three interests, how
 * many of the cards are [wildcards], the way into the sheet, and [onHide], which puts the banner
 * away (task 418; the table's overflow menu brings it back).
 */
@Composable
fun DealtForYouBanner(
    rows: List<InterestRow>,
    wildcards: Int,
    onWhy: () -> Unit,
    modifier: Modifier = Modifier,
    onHide: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val dark = isDark()
    val fill =
        if (dark) {
            colors.background.copy(alpha = InterestSpec.BANNER_FILL_DARK)
        } else {
            Color.White.copy(alpha = InterestSpec.BANNER_FILL_LIGHT)
        }
    val wildcardText =
        if (wildcards > 0) pluralStringResource(Res.plurals.interest_banner_wildcards, wildcards, wildcards) else null
    val title = stringResource(Res.string.interest_banner_title)
    val why = stringResource(Res.string.interest_banner_why)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // The wildcards chip sits beside the title when it fits there whole; otherwise (large text,
        // a narrow screen) it leads the chips below rather than being cut to "+2 …" (task 426).
        val chipBeside =
            wildcardText != null &&
                with(density) {
                    val width = { text: String, style: TextStyle ->
                        measurer
                            .measure(text, style, maxLines = 1, softWrap = false)
                            .size.width
                            .toDp()
                    }
                    width(wildcardText, InterestText.Chip) + InterestSpec.ChipPadding * 2 <=
                        maxWidth - InterestSpec.TitleRowFixed - width(title, InterestText.Banner) -
                        width(why, InterestText.Why)
                }
        BannerContent(
            rows = rows,
            title = title,
            why = why,
            wildcards = wildcardText,
            chipBeside = chipBeside,
            onWhy = onWhy,
            onHide = onHide,
            fill = fill,
        )
    }
}

@Suppress("LongParameterList") // the banner's parts, measured by DealtForYouBanner
@Composable
private fun BannerContent(
    rows: List<InterestRow>,
    title: String,
    why: String,
    wildcards: String?,
    chipBeside: Boolean,
    onWhy: () -> Unit,
    onHide: () -> Unit,
    fill: Color,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .background(fill, shape)
            .border(1.dp, colors.tertiary.copy(alpha = InterestSpec.BANNER_LINE), shape)
            // A tap on the banner must not pick up a card under it.
            .pointerInput(Unit) { detectTapGestures {} }
            // TalkBack reads the title, wildcards and chips as one line; "Why these?" stays its own button.
            .semantics(mergeDescendants = true) {}
            .padding(start = 12.dp, end = 0.dp, bottom = 9.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(SparkIcon, contentDescription = null, modifier = Modifier.size(14.dp), tint = colors.tertiary)
            Text(
                text = title,
                modifier = Modifier.padding(start = 6.dp),
                style = InterestText.Banner,
                color = colors.onSurface,
            )
            Box(Modifier.weight(1f).padding(start = 8.dp)) {
                if (wildcards != null && chipBeside) Chip(wildcards, wildcard = true)
            }
            Box(
                Modifier.heightIn(min = InterestSpec.Touch).clickable(role = Role.Button, onClick = onWhy),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = why,
                    modifier = Modifier.padding(horizontal = 8.dp),
                    style = InterestText.Why,
                    color = colors.primary,
                )
            }
            HideButton(onHide)
        }
        // Chips that do not fit on one line (long names, large text) go on to the next.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (wildcards != null && !chipBeside) Chip(wildcards, wildcard = true)
            rows.take(InterestCounts.BANNER_CHIPS).forEach { Chip(it.label, wildcard = false) }
        }
    }
}

/** The banner's cross (task 418), with a 48dp target. */
@Composable
private fun HideButton(onHide: () -> Unit) {
    val label = stringResource(Res.string.interest_banner_hide)
    Box(
        Modifier
            .size(InterestSpec.Touch)
            .clickable(role = Role.Button, onClick = onHide)
            .testTag("interest-banner-hide-button")
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            CloseIcon,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Chip(
    text: String,
    wildcard: Boolean,
    modifier: Modifier = Modifier,
    style: TextStyle = InterestText.Chip,
) {
    val colors = MaterialTheme.colorScheme
    val dark = isDark()
    val (fill, ink) =
        when {
            wildcard && dark -> colors.onTertiary to colors.onTertiaryContainer
            wildcard -> colors.tertiaryContainer to colors.onTertiaryContainer
            dark -> colors.primary.copy(alpha = InterestSpec.CHIP_FILL) to colors.onPrimaryContainer
            else -> colors.primaryContainer to colors.onPrimaryContainer
        }
    Text(
        text = text,
        modifier =
            modifier
                .background(fill, RoundedCornerShape(10.dp))
                .padding(horizontal = InterestSpec.ChipPadding, vertical = 3.dp),
        style = style,
        color = ink,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** What the sheet shows: the learned [rows] and the mix of each deal. */
data class InterestSheetState(
    val rows: List<InterestRow>,
    val forYou: Int,
    val wildcards: Int,
)

/**
 * [content] with the "Why these cards?" sheet over it while [state] is set. [content] is dimmed,
 * blurred (API 31+) and hidden from TalkBack while the sheet is up.
 */
@Composable
fun InterestSheetHost(
    state: InterestSheetState?,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier.fillMaxSize()) {
        Box(if (state != null) Modifier.blur(InterestSpec.Blur).clearAndSetSemantics {} else Modifier) { content() }
        if (state != null) {
            BackHandler(onBack = onDismiss)
            Scrim(onDismiss)
            InterestSheet(
                state = state,
                onReset = {
                    onReset()
                    onDismiss()
                },
                onDone = onDismiss,
                reduceMotion = reduceMotion,
                modifier = Modifier.align(Alignment.BottomCenter).statusBarsPadding().tabletWidth(),
            )
        }
    }
}

@Composable
private fun Scrim(onDismiss: () -> Unit) {
    val label = stringResource(Res.string.interest_sheet_close)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = InterestSpec.SCRIM_ALPHA))
            .pointerInput(onDismiss) { detectTapGestures { onDismiss() } }
            .semantics {
                onClick(label) {
                    onDismiss()
                    true
                }
            },
    )
}

@Composable
private fun InterestSheet(
    state: InterestSheetState,
    onReset: () -> Unit,
    onDone: () -> Unit,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val title = stringResource(Res.string.interest_sheet_title)
    Column(
        modifier
            .fillMaxWidth()
            .background(
                colors.onSurface.copy(alpha = InterestSpec.SHEET_TINT).compositeOver(colors.surface),
                RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            )
            // Taps on the sheet's own background must not reach the scrim.
            .pointerInput(Unit) { detectTapGestures {} }
            .semantics { paneTitle = title }
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, top = 10.dp, end = 20.dp, bottom = 26.dp),
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp).background(colors.outline, CircleShape))
        Spacer(Modifier.height(14.dp))
        Text(title, Modifier.semantics { heading() }, style = InterestText.Title, color = colors.onSurface)
        Text(
            text = stringResource(Res.string.interest_sheet_subtitle),
            modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
            style = InterestText.Subtitle,
            color = colors.onSurfaceVariant,
        )
        state.rows.forEachIndexed { index, row -> WeightBar(row, index, reduceMotion) }
        Mix(state.forYou, state.wildcards)
        // Large text puts Done under Reset rather than squeezing it.
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onReset,
                modifier = Modifier.heightIn(min = InterestSpec.Touch),
                border = BorderStroke(1.dp, colors.outline),
            ) {
                Text(
                    stringResource(Res.string.interest_reset),
                    style = InterestText.Button,
                    color = colors.onSurface,
                )
            }
            Button(onClick = onDone, modifier = Modifier.heightIn(min = InterestSpec.Touch)) {
                Text(stringResource(Res.string.interest_sheet_done), style = InterestText.Button)
            }
        }
    }
}

/** One interest: its name and kind, and a bar that grows to its share (`.ib`). */
@Composable
private fun WeightBar(
    row: InterestRow,
    index: Int,
    reduceMotion: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val grow = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(grow) {
        grow.animateTo(1f, tween(InterestSpec.GROW_MILLIS, delayMillis = index * InterestSpec.GROW_STAGGER_MILLIS))
    }
    val kind =
        stringResource(
            when (row.kind) {
                InterestKind.SPORT -> Res.string.interest_kind_sport
                InterestKind.TEAM -> Res.string.interest_kind_team
                InterestKind.COUNTRY -> Res.string.interest_kind_country
                InterestKind.POSITION -> Res.string.interest_kind_position
            },
        )
    val percent = stringResource(Res.string.interest_share, (row.share * InterestSpec.PERCENT).roundToInt())
    // One stop for TalkBack: "Forward, position, 92%". A merged row would carry the bar's
    // percentage as its content description, which TalkBack reads instead of the label.
    val description = stringResource(Res.string.interest_row_description, row.label, kind, percent)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.5.dp).clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(InterestSpec.LabelWidth)) {
            Text(
                row.label,
                style = InterestText.Label,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(kind, style = InterestText.Kind, color = colors.onSurfaceVariant)
        }
        // The bar says nothing by itself; the row's description reads its share as a percentage.
        Box(
            Modifier
                .weight(1f)
                .height(InterestSpec.BarHeight)
                .clip(CircleShape)
                .background(colors.onSurface.copy(alpha = InterestSpec.TRACK_ALPHA)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(row.share)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = grow.value
                        transformOrigin = TransformOrigin(0f, 0f)
                    }.background(Brush.horizontalGradient(listOf(colors.primary, colors.tertiary)), CircleShape),
            )
        }
    }
}

/** "Each deal: 8 for you, 2 wildcards" (`.mix`). */
@Composable
private fun Mix(
    forYou: Int,
    wildcards: Int,
) {
    FlowRow(
        Modifier.padding(top = 14.dp, bottom = 16.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(Res.string.interest_mix_label),
            style = InterestText.Subtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Chip(stringResource(Res.string.interest_mix_for_you, forYou), wildcard = false, style = InterestText.Mix)
        Chip(
            pluralStringResource(Res.plurals.interest_mix_wildcards, wildcards, wildcards),
            wildcard = true,
            style = InterestText.Mix,
        )
    }
}

@Composable
private fun isDark(): Boolean = MaterialTheme.colorScheme.background.luminance() < InterestSpec.DARK_LUMINANCE

/** The banner's and the sheet's type sizes. */
private object InterestText {
    val Title = black(17.sp)
    val Banner = black(12.5.sp)
    val Why = black(11.5.sp)
    val Button = black(13.sp)
    val Label = black(12.sp)
    val Chip = black(10.5.sp)
    val Mix = black(11.sp)
    val Subtitle = regular(12.sp)
    val Kind = regular(10.sp)

    private fun black(size: TextUnit) = of(size, FontWeight.Black)

    private fun regular(size: TextUnit) = of(size, FontWeight.Normal)

    private fun of(
        size: TextUnit,
        weight: FontWeight,
    ) = TextStyle(fontFamily = TableTokens.CardFont, fontSize = size, fontWeight = weight)
}

/** The mockup's four-point spark. */
private val SparkIcon: ImageVector by lazy {
    ImageVector
        .Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            pathData = PathParser().parsePathString("M12 2l2 7 7 3-7 3-2 7-2-7-7-3 7-3z").toNodes(),
            fill = SolidColor(Color.Black),
        ).build()
}

/** A thin cross: hides the banner. */
private val CloseIcon: ImageVector by lazy {
    ImageVector
        .Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            pathData = PathParser().parsePathString("M6 6L18 18M18 6L6 18").toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.4f,
            strokeLineCap = StrokeCap.Round,
        ).build()
}

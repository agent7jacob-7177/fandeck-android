package com.code7.fandeck.ui.table

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.code7.fandeck.R
import com.code7.fandeck.domain.table.CardPlacement
import com.code7.fandeck.domain.table.LayoutConfig
import com.code7.fandeck.domain.table.layoutTable
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.code7.fandeck.ui.theme.TableColorStop
import com.code7.fandeck.ui.theme.TableSurfaceSpec
import com.code7.fandeck.ui.theme.TableTokens
import com.code7.fandeck.ui.theme.brush
import com.code7.fandeck.ui.theme.radialBrush
import com.code7.fandeck.ui.theme.rememberReduceMotion
import com.code7.fandeck.ui.theme.tableShadow
import kotlinx.coroutines.delay
import kotlin.math.ceil

// Theme.kt colours that the deck keeps the same in both themes (as in TableCard.kt).
private val DeepGreen = Color(0xFF005138) // dark primaryContainer
private val NightGreen = Color(0xFF003826) // dark onPrimary

/** Sizes and timings from `main.html` (screens 1 and 2), in dp and milliseconds. */
internal object TableSpec {
    // The bands `layoutTable` keeps clear, and its slot geometry (domain/table/TableLayout.kt).
    const val TOP_CLEAR = 56f
    const val DECK_STRIP = 66f
    const val OVERLAP_MARGIN = 1.14f
    const val JITTER = 12f
    const val CARD_ASPECT = 136f / 98f

    const val TOP_BAR = 52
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
}

/** Where one card rests: top left corner in the table area, tilt, and the layout slot. */
internal data class CardBox(
    val x: Float,
    val y: Float,
    val rotation: Float,
    val column: Int,
    val row: Int,
)

/** The table area in dp, and whether it is laid out with the tablet's four columns. */
internal data class TableArea(
    val width: Float,
    val height: Float,
    val tablet: Boolean,
) {
    val columns: Int get() = if (tablet) TABLET_COLUMNS else PHONE_COLUMNS

    private companion object {
        const val PHONE_COLUMNS = 3
        const val TABLET_COLUMNS = 4
    }
}

/** Where the dealt cards go, and how they move as they are dealt. */
internal object TableGeometry {
    /** Card width for [count] cards, from the slot height `layoutTable` uses and the column width. */
    fun cardWidth(
        count: Int,
        area: TableArea,
    ): Float {
        val rows = rows(count, area)
        val usable = area.height - TableSpec.TOP_CLEAR - TableSpec.DECK_STRIP
        val byHeight = usable / (rows * TableSpec.OVERLAP_MARGIN) / TableSpec.CARD_ASPECT
        val byWidth = area.width / area.columns - 2 * TableSpec.JITTER
        return minOf(byHeight, byWidth).coerceAtLeast(1f)
    }

    private fun rows(
        count: Int,
        area: TableArea,
    ): Int = ceil(count.coerceAtLeast(1) / area.columns.toFloat()).toInt()

    /**
     * Places the dealt [cards] with `layoutTable`. A pinned card goes back to its saved slot, and one
     * that rested on the table in the last deal ([kept]) keeps its exact spot and tilt.
     */
    fun boxes(
        cards: List<TableCardUi>,
        seed: Long,
        area: TableArea,
        kept: Map<String, CardBox>,
    ): List<CardBox> {
        if (cards.isEmpty() || area.width <= 0f || area.height <= 0f) return emptyList()
        val pinnedSlots =
            cards
                .withIndex()
                .filter { (_, card) -> card.pinned }
                .mapNotNull { (index, card) -> pinnedSlot(card, kept, area, cards.size)?.let { index to it } }
                .toMap()
        val cardWidth = cardWidth(cards.size, area)
        val columnWidth = area.width / area.columns
        val placements: Map<Int, CardPlacement> =
            layoutTable(cards.size, area.width, area.height, seed, pinnedSlots, LayoutConfig(area.tablet))
                .associateBy { it.index }
        return cards.mapIndexed { index, card ->
            kept[card.athlete.id]?.takeIf { card.pinned } ?: placements.getValue(index).let {
                CardBox(it.x + (columnWidth - cardWidth) / 2, it.y, it.rotation, it.column, it.row)
            }
        }
    }

    /** The (column, row) a pinned card keeps; a saved slot below the last row (another screen size) is dropped. */
    private fun pinnedSlot(
        card: TableCardUi,
        kept: Map<String, CardBox>,
        area: TableArea,
        count: Int,
    ): Pair<Int, Int>? {
        val keptBox = kept[card.athlete.id]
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
            .map { it.athlete.id }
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

    /** `@keyframes flipin`: face down until 55%, then over onto the face. */
    fun flipAngle(t: Float): Float {
        if (t <= TableSpec.FLIP_START) return TableSpec.HALF_TURN
        val turn = TableSpec.FlipEasing.transform((t - TableSpec.FLIP_START) / (1f - TableSpec.FLIP_START))
        return TableSpec.HALF_TURN * (1f - turn)
    }
}

@Composable
fun TableScreen(
    viewModel: TableViewModel,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    onCardClick: (String) -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    TableContent(
        state = state,
        onSearch = onSearch,
        onDealAgain = viewModel::dealAgain,
        onCardClick = onCardClick,
        onDismissNotice = viewModel::dismissNotice,
        onKeepSlot = viewModel::keepSlot,
        modifier = modifier,
    )
}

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
) {
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < TableSpec.DARK_LUMINANCE
    Box(modifier = modifier.fillMaxSize()) {
        TableSurface(TableTokens.surface(darkTheme), Modifier.fillMaxSize())
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {
            val width = maxWidth.value
            val height = maxHeight.value
            when (state) {
                TableUiState.Loading -> {
                    Unit
                }

                TableUiState.Empty -> {
                    EmptyTable(Modifier.align(Alignment.Center))
                }

                is TableUiState.Dealt -> {
                    DealtTable(
                        state = state,
                        size = width to height,
                        reduceMotion = reduceMotion,
                        actions = TableActions(onDealAgain, onCardClick, onDismissNotice, onKeepSlot),
                    )
                }
            }
        }
        TopBar(onSearch = onSearch, modifier = Modifier.fillMaxWidth())
    }
}

private class TableActions(
    val dealAgain: () -> Unit,
    val cardClick: (String) -> Unit,
    val dismissNotice: () -> Unit,
    val keepSlot: (String, Int) -> Unit,
)

@Composable
private fun DealtTable(
    state: TableUiState.Dealt,
    size: Pair<Float, Float>,
    reduceMotion: Boolean,
    actions: TableActions,
) {
    val (width, height) = size
    val tablet = LocalConfiguration.current.smallestScreenWidthDp >= TableViewModel.TABLET_MIN_WIDTH_DP
    val area = TableArea(width, height, tablet)
    // Pinned cards resting on the table: they stay put when the deck deals again.
    val resting = remember { mutableMapOf<String, CardBox>() }
    val dealt =
        remember(state.number, area) {
            val pinnedIds = state.cards.filter { it.pinned }.mapTo(mutableSetOf()) { it.athlete.id }
            val kept = resting.filterKeys { it in pinnedIds }
            val boxes = TableGeometry.boxes(state.cards, state.seed, area, kept)
            resting.clear()
            DealLayout(boxes, stayed = kept.keys)
        }
    state.cards.zip(dealt.boxes).forEach { (card, box) -> if (card.pinned) resting[card.athlete.id] = box }
    LaunchedEffect(state.number, dealt) {
        state.cards.zip(dealt.boxes).forEach { (card, box) ->
            if (card.pinned && card.slot == null) actions.keepSlot(card.athlete.id, TableGeometry.slot(box, area))
        }
    }
    val cardWidth = TableGeometry.cardWidth(state.cards.size, area)
    val deckTop = height - TableSpec.DECK_STRIP
    val deckLeft = (width - cardWidth) / 2
    Deck(
        cardWidth = cardWidth.dp,
        onDealAgain = actions.dealAgain,
        modifier = Modifier.offset(deckLeft.dp, deckTop.dp),
    )
    val flights = TableGeometry.flightOrder(state.cards, dealt.stayed, animate = !reduceMotion)
    CardList(state, dealt.boxes, flights, cardWidth, deckLeft to deckTop, actions)
    val settle = if (flights.isEmpty()) 0L else (flights.size - 1L) * TableSpec.STAGGER_MILLIS + TableSpec.DEAL_MILLIS
    Notice(state, settle, actions.dismissNotice)
}

private data class DealLayout(
    val boxes: List<CardBox>,
    val stayed: Set<String>,
)

@Composable
private fun CardList(
    state: TableUiState.Dealt,
    boxes: List<CardBox>,
    flights: Map<String, Int>,
    cardWidth: Float,
    deck: Pair<Float, Float>,
    actions: TableActions,
) {
    val listLabel = stringResource(R.string.table_cards)
    val dealAgainLabel = stringResource(R.string.table_deal_again)
    val pickUp = stringResource(R.string.table_pick_up)
    Box(
        Modifier.fillMaxSize().semantics {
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
        state.cards.zip(boxes).forEachIndexed { index, (card, box) ->
            key(state.number, card.athlete.id) {
                FlyingCard(
                    card = card,
                    box = box,
                    cardWidth = cardWidth,
                    from = (deck.first - box.x) to (deck.second - box.y),
                    order = flights[card.athlete.id],
                    modifier =
                        Modifier
                            .offset(box.x.dp, box.y.dp)
                            .semantics {
                                traversalIndex = index.toFloat()
                                collectionItemInfo = CollectionItemInfo(index, 1, 0, 1)
                            }.clickable(onClickLabel = pickUp) { actions.cardClick(card.athlete.id) },
                )
            }
        }
    }
}

/**
 * One card: it flies from the deck ([from] is the deck's offset from its resting place) and
 * flips as it lands, starting [order] staggers after the first. A null [order] rests at once.
 */
@Composable
private fun FlyingCard(
    card: TableCardUi,
    box: CardBox,
    cardWidth: Float,
    from: Pair<Float, Float>,
    order: Int?,
    modifier: Modifier = Modifier,
) {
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
    Box(
        modifier.graphicsLayer {
            val t = time.value
            val travel = TableSpec.FlightEasing.transform((t / TableSpec.TRAVEL_END).coerceIn(0f, 1f))
            val px = density.density
            translationX = lerp(from.first, 0f, travel) * px
            translationY = lerp(from.second, 0f, travel) * px
            rotationZ = lerp(0f, box.rotation, travel)
            val scale = TableGeometry.scale(t)
            scaleX = scale
            scaleY = scale
            alpha = (t / TableSpec.FADE_END).coerceIn(0f, 1f)
            rotationY = TableGeometry.flipAngle(t)
            cameraDistance = TableSpec.CAMERA_DISTANCE * px
        },
    ) {
        if (showBack) {
            // Turned once more so the back's letter reads the right way round mid-flip.
            TableCardBack(cardWidth.dp, Modifier.graphicsLayer { rotationY = TableSpec.HALF_TURN })
        } else {
            TableCard(card.athlete, cardWidth.dp, pinned = card.pinned, wildcard = card.wildcard, badge = card.badge)
        }
    }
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
            .background(surface.brush())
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
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < TableSpec.DARK_LUMINANCE
    val fade = Brush.verticalGradient(listOf(colors.background.copy(alpha = TableSpec.HEADER_ALPHA), Color.Transparent))
    Box(modifier.background(fade).statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(TableSpec.TOP_BAR.dp).padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text =
                    buildAnnotatedString {
                        append(stringResource(R.string.table_logo_start))
                        withStyle(
                            SpanStyle(color = colors.tertiary),
                        ) { append(stringResource(R.string.table_logo_end)) }
                    },
                modifier = Modifier.weight(1f),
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
                        .clickable(role = Role.Button, onClick = onSearch),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = SearchIcon,
                    contentDescription = stringResource(R.string.table_search),
                    modifier = Modifier.size(22.dp),
                    tint = colors.onBackground,
                )
            }
        }
    }
}

/** The deck at the bottom edge (`.deck`): five backs, mostly below the screen; tap to deal again. */
@Composable
private fun Deck(
    cardWidth: Dp,
    onDealAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.table_deal_again)
    val shape = RoundedCornerShape(TableSpec.DECK_CORNER.dp)
    val shadow = TableTokens.surface(MaterialTheme.colorScheme.background.luminance() < TableSpec.DARK_LUMINANCE)
    Box(
        modifier
            .size(cardWidth, cardWidth * TableSpec.CARD_ASPECT)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onDealAgain)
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
                        text = stringResource(R.string.table_card_back_letter),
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

/**
 * The first-launch toast (`.toast`) or the tip (`.tip`), shown once the deal has landed
 * ([settle] milliseconds). The toast hides itself after a few seconds; either hides on tap.
 */
@Composable
private fun Notice(
    state: TableUiState.Dealt,
    settle: Long,
    onDismiss: () -> Unit,
) {
    val notice = state.notice ?: return
    var shown by remember(state.number) { mutableStateOf(settle == 0L) }
    LaunchedEffect(state.number, notice) {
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
            val dismiss = stringResource(R.string.table_dismiss)
            val tap = Modifier.clickable(onClickLabel = dismiss, onClick = onDismiss)
            when (notice) {
                TableNotice.RANDOM_DEAL -> {
                    Notes.RandomDealToast(
                        state.cards.size,
                        tap,
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 76.dp),
                    )
                }

                TableNotice.TIP -> {
                    Notes.Tip(
                        tap,
                        Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = 72.dp),
                    )
                }
            }
        }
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
                text = pluralStringResource(R.plurals.table_dealt_random, count, count),
                style = TextStyle(fontFamily = TableTokens.CardFont, fontWeight = FontWeight.Black, fontSize = 12.5.sp),
                color = colors.onBackground,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.table_dealt_random_hint),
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
        val html = AnnotatedString.fromHtml(stringResource(R.string.table_tip))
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
        text = stringResource(R.string.table_empty),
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

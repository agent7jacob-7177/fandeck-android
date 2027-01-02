@file:Suppress("TooManyFunctions") // one small composable per part of the overlay keeps each function short

package com.code7.fandeck.ui.search

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.wikidata.SearchHit
import com.code7.fandeck.domain.table.key
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.search_all_sports
import com.code7.fandeck.resources.search_clear
import com.code7.fandeck.resources.search_close
import com.code7.fandeck.resources.search_empty
import com.code7.fandeck.resources.search_error
import com.code7.fandeck.resources.search_featured
import com.code7.fandeck.resources.search_hint
import com.code7.fandeck.resources.search_label
import com.code7.fandeck.resources.search_live
import com.code7.fandeck.resources.search_loading
import com.code7.fandeck.resources.search_offline
import com.code7.fandeck.resources.search_retry
import com.code7.fandeck.resources.search_unreviewed
import com.code7.fandeck.resources.table_pick_up
import com.code7.fandeck.resources.table_sport_filter
import com.code7.fandeck.ui.card.CardSpot
import com.code7.fandeck.ui.feedback.LocalCardFeedback
import com.code7.fandeck.ui.layout.fadeAtSideInsets
import com.code7.fandeck.ui.layout.safeAreaPadding
import com.code7.fandeck.ui.layout.safeBottomPadding
import com.code7.fandeck.ui.layout.safeSidePadding
import com.code7.fandeck.ui.layout.safeSideValues
import com.code7.fandeck.ui.layout.safeSideWidth
import com.code7.fandeck.ui.pin.LocalPinControl
import com.code7.fandeck.ui.pin.PinSource
import com.code7.fandeck.ui.pin.pinActionLabel
import com.code7.fandeck.ui.platform.BackHandler
import com.code7.fandeck.ui.table.PinSpec
import com.code7.fandeck.ui.table.SportChip
import com.code7.fandeck.ui.table.TableCard
import com.code7.fandeck.ui.table.holdRing
import com.code7.fandeck.ui.theme.FanDeckTheme
import com.code7.fandeck.ui.theme.SportStyle
import com.code7.fandeck.ui.theme.TableTokens
import com.code7.fandeck.ui.theme.rememberReduceMotion
import com.code7.fandeck.ui.theme.sportStyle
import kotlinx.coroutines.flow.drop
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Sizes from `main.html` screen 3 (`.sbar`, `.sres`, `.fan`, `.live`), in dp and sp. */
private object SearchSpec {
    const val SCRIM_ALPHA = 0.62f
    const val BAR_FILL = 0.07f
    const val ROW_FILL = 0.07f
    const val LABEL_SPACING = 0.12f
    const val INITIALS = 2

    /** The featured cards, a third bigger than the mockup's table card, and their alternating tilt. */
    val CardWidth = 128.dp
    const val TILT_LEFT = -5f
    const val TILT_RIGHT = 4f
    val BarHeight = 52.dp
    val Touch = 48.dp
    val Avatar = 32.dp
    val MaxWidth = 640.dp
    val ChipRowTopPadding = 4.dp
    val ChipRowHorizontalPadding = 12.dp
    val ChipRowListTopPadding = 4.dp
    val ListTopPadding = 12.dp
    val ListBottomPadding = 16.dp
    val RowCorner = 14.dp
    val RowOuterHorizontal = 16.dp
    val RowOuterVertical = 2.dp
    val RowInnerHorizontal = 14.dp
    val RowInnerVertical = 9.dp
    val RowGap = 10.dp
    val BadgeTopPadding = 4.dp
    val BadgeCorner = 8.dp
    val BadgeHorizontalPadding = 6.dp
    val BadgeVerticalPadding = 2.dp
    val BadgeIconGap = 4.dp
    val BadgeIconSize = 11.dp

    /**
     * Below this height, left under the status bar and above the keyboard, the search is compact: the
     * least the normal layout needs to show one whole featured card (bar 60, chips 52, label and
     * padding 49, card 178).
     */
    val CompactBelow = 340.dp
    val BarTopPadding = 8.dp
    val CompactBarHeight = 48.dp
    val CompactBarTopPadding = 4.dp
}

/**
 * Search as an overlay over the table (`main.html` screen 3, task 420): the pill search bar and
 * the results lie on a scrim over the blurred table, which the caller draws. Featured hits are
 * cards; live hits are rows with an initials avatar. Holding a card steps its pin, as on the
 * table, through the [LocalPinControl] of the host around it.
 *
 * [onOpenCard] gets the athlete and, for a card, where it lay. Back and the bar's arrow call
 * [onClose], unless [covered] (a card lifted from search is up over it and back puts it down).
 */
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onOpenCard: (String, CardSpot?) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    covered: Boolean = false,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var spot by remember { mutableStateOf<CardSpot?>(null) }
    val pins = LocalPinControl.current
    BackHandler(enabled = !covered, onBack = onClose)
    PreloadSignatures(state)
    SearchContent(
        state = state,
        onTermChange = viewModel::onTermChange,
        onRetry = viewModel::retry,
        onHitClick = { id ->
            // A card reports its spot just before; a live row has none.
            onOpenCard(id, spot)
            spot = null
        },
        modifier = modifier,
        onSportSelect = viewModel::onSportSelect,
        onCardSpot = { spot = it },
        onCardHold = { pins.step(it, PinSource.HOLD) },
        onClose = onClose,
        focus = !covered,
    )
}

/**
 * The overlay itself, stateless: scrim, search bar and results. It uses the dark colours in both
 * themes, as the card overlay does: it lies on the dimmed table. With [focus], the field takes the
 * focus (and the keyboard) when it opens, and gives it up when a card lifts over the search.
 */
@Composable
fun SearchContent(
    state: SearchUiState,
    onTermChange: (String) -> Unit,
    onRetry: () -> Unit,
    onHitClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSportSelect: (String?) -> Unit = {},
    onCardSpot: (CardSpot) -> Unit = {},
    onCardHold: (Athlete) -> Unit = {},
    onClose: () -> Unit = {},
    focus: Boolean = false,
) {
    FanDeckTheme(darkTheme = true) {
        val title = stringResource(Res.string.search_label)
        Box(
            modifier
                .fillMaxSize()
                .background(TableTokens.FeltEdge.copy(alpha = SearchSpec.SCRIM_ALPHA))
                // Taps on the scrim must not reach the table under it.
                .pointerInput(Unit) { detectTapGestures {} }
                .semantics { paneTitle = title },
        ) {
            // On a tablet the bar and rows keep a phone's reading width, in the middle. The side insets
            // are padded by each part, not here, so that a row of cards can run to the screen edge.
            val sideWidth = safeSideWidth()
            BoxWithConstraints(
                Modifier
                    .align(Alignment.TopCenter)
                    .safeAreaPadding(WindowInsetsSides.Top)
                    // The insets on top of the cap: a wide window's side inset takes nothing from the rows.
                    .widthIn(max = SearchSpec.MaxWidth + sideWidth)
                    .fillMaxSize()
                    .imePadding(),
            ) {
                val available = maxHeight
                val compact = available < SearchSpec.CompactBelow
                Column(Modifier.fillMaxSize()) {
                    val showChips = state.status is SearchUiState.Status.Results && state.sports.size > 1
                    val chipScroll = rememberScrollState()
                    val chips: @Composable () -> Unit = {
                        SportChips(state.sports, state.selectedSport, onSportSelect, chipScroll)
                    }
                    // Its place in the tree is the same in both layouts, so the field keeps text and focus.
                    SearchBar(state.term, onTermChange, onClose, focus, compact)
                    if (showChips && !compact) chips()
                    SearchResults(
                        state = state,
                        actions = CardActions(onHitClick, onCardSpot, onCardHold),
                        // In a compact layout the chips are the list's first item, and scroll away.
                        chips = chips.takeIf { showChips && compact },
                        // The chips hold the line under the bar, which a side column's clock reaches into.
                        cardsUnderChips = showChips && !compact,
                        compact = compact,
                        height = available,
                        topPadding =
                            when {
                                compact -> 0.dp
                                showChips -> SearchSpec.ChipRowListTopPadding
                                else -> SearchSpec.ListTopPadding
                            },
                        // Only as tall as its content, so Retry follows it, or stays above the keyboard.
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                    )
                    // Outside the list: in landscape the keyboard leaves it too little room to show a button.
                    if (state.status == SearchUiState.Status.Error) {
                        Button(
                            onClick = onRetry,
                            modifier =
                                Modifier
                                    .safeBottomPadding()
                                    .padding(start = 22.dp, bottom = 4.dp)
                                    .testTag("search-retry-button"),
                        ) { Text(stringResource(Res.string.search_retry)) }
                    }
                }
            }
        }
    }
}

/** The signatures of the results shown load before the others. */
@Composable
private fun PreloadSignatures(state: SearchUiState) {
    val results = state.status as? SearchUiState.Status.Results ?: return
    val feedback = LocalCardFeedback.current
    val sounds =
        results.athletes.values
            .filter { state.selectedSport == null || it.sport == state.selectedSport }
            .mapNotNull { it.signature?.sound }
    LaunchedEffect(feedback, sounds) { feedback.signaturesInView(sounds) }
}

/**
 * The scrolling part under the bar. The compact list opens on its first result, with [chips] and the
 * section label above it, out of view; it has its own scroll position, so the normal one is left alone.
 */
@Composable
private fun SearchResults(
    state: SearchUiState,
    actions: CardActions,
    chips: (@Composable () -> Unit)?,
    cardsUnderChips: Boolean,
    compact: Boolean,
    height: Dp,
    topPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val normalList = rememberLazyListState()
    val compactList = rememberLazyListState()
    val list: LazyListState = if (compact) compactList else normalList
    val status = state.status
    val hasHits = status is SearchUiState.Status.Results && status.filteredHits(state.selectedSport).isNotEmpty()
    // Past the chips, if any, and the section label.
    val firstResult = if (hasHits) (if (chips != null) 2 else 1) else 0
    // The height is a key because the keyboard slides up: the first frames leave nothing to scroll.
    LaunchedEffect(compact, height, status, state.selectedSport) {
        if (compact) compactList.scrollToItem(firstResult)
    }
    LazyColumn(
        modifier = modifier.testTag("search-results-list"),
        state = list,
        contentPadding = PaddingValues(top = topPadding, bottom = SearchSpec.ListBottomPadding),
    ) {
        if (chips != null) item { chips() }
        status(status, state.selectedSport, actions, Layout(compact, cardsUnderChips))
        item { Box(Modifier.safeBottomPadding()) }
    }
}

/**
 * The field takes the focus while [focus], and gives it up when that ends. Without the focus the
 * keyboard goes too: it must not lie over the lifted card.
 */
@Composable
private fun Modifier.takesFocus(focus: Boolean): Modifier {
    val requester = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(focus) {
        if (focus) {
            requester.requestFocus()
        } else if (focused) {
            manager.clearFocus()
        }
    }
    // Before Android 9 a cleared focus goes straight back to the first view that takes it, which is
    // this field, and the keyboard comes up again (task 3477): so it takes none without [focus].
    return focusProperties { canFocus = focus }
        .focusRequester(requester)
        .onFocusChanged { focused = it.isFocused }
}

/**
 * The field's state. The field owns its text: each edit is reported through [onTermChange], and
 * [term] is put into the field only when it is not one of those reports coming back (task 2566).
 */
@Composable
private fun rememberSearchField(
    term: String,
    onTermChange: (String) -> Unit,
): TextFieldState {
    // Saved over rotation and process death; a fresh field starts with the term.
    val field = rememberTextFieldState(term)
    val echoes = remember(field) { TermEchoes(term) }
    val currentOnTermChange by rememberUpdatedState(onTermChange)
    // A restored text the owner does not have yet (after process death) is reported too.
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.collect { if (echoes.report(it)) currentOnTermChange(it) }
    }
    LaunchedEffect(term) {
        if (echoes.isFromOutside(term, field.text.toString())) field.setTextAndPlaceCursorAtEnd(term)
    }
    return field
}

/** `.sbar`: back, the field, and clear once there is a term. */
@Composable
private fun SearchBar(
    term: String,
    onTermChange: (String) -> Unit,
    onClose: () -> Unit,
    focus: Boolean,
    compact: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val height = if (compact) SearchSpec.CompactBarHeight else SearchSpec.BarHeight
    val top = if (compact) SearchSpec.CompactBarTopPadding else SearchSpec.BarTopPadding
    val shape = RoundedCornerShape(height / 2)
    val field = rememberSearchField(term, onTermChange)
    Row(
        Modifier
            .safeSidePadding()
            .padding(start = 10.dp, top = top, end = 10.dp)
            .fillMaxWidth()
            .height(height)
            .background(colors.onBackground.copy(alpha = SearchSpec.BAR_FILL).compositeOver(colors.background), shape)
            .border(1.5.dp, colors.primary, shape)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarButton(BackIcon, stringResource(Res.string.search_close), "search-back-button", onClose)
        val label = stringResource(Res.string.search_label)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (term.isEmpty()) {
                Text(
                    label,
                    Modifier.clearAndSetSemantics {},
                    style = SearchText.Field,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            BasicTextField(
                state = field,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .takesFocus(focus)
                        .testTag("search-field")
                        .semantics { contentDescription = label },
                textStyle = SearchText.Field.copy(color = colors.onBackground),
                lineLimits = TextFieldLineLimits.SingleLine,
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            )
        }
        if (term.isNotEmpty()) {
            BarButton(ClearIcon, stringResource(Res.string.search_clear), "search-clear-button") { field.clearText() }
        }
    }
}

@Composable
private fun BarButton(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .testTag(tag)
            .size(SearchSpec.Touch)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** What a result does when tapped (open), where its card lies, and what holding a card does (pin). */
private class CardActions(
    val open: (String) -> Unit,
    val spot: (CardSpot) -> Unit,
    val hold: (Athlete) -> Unit,
)

/**
 * How the results lie: [compact] under a low window, and [cardsUnderChips] when the row of featured
 * cards lies below the sport chips, so below a side column's clock too.
 */
private class Layout(
    val compact: Boolean,
    val cardsUnderChips: Boolean,
)

private fun LazyListScope.status(
    status: SearchUiState.Status,
    selectedSport: String?,
    actions: CardActions,
    layout: Layout,
) {
    when (status) {
        SearchUiState.Status.Idle -> {
            item { Message(Res.string.search_hint) }
        }

        SearchUiState.Status.Loading -> {
            item {
                Row(
                    Modifier.safeSidePadding().padding(horizontal = 22.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Text(
                        stringResource(Res.string.search_loading),
                        style = SearchText.Message,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }

        SearchUiState.Status.Empty -> {
            item { Message(Res.string.search_empty) }
        }

        SearchUiState.Status.Error -> {
            item { Message(Res.string.search_error) }
        }

        is SearchUiState.Status.Results -> {
            results(status, selectedSport, actions, layout)
        }
    }
}

@Composable
private fun Message(
    text: StringResource,
    modifier: Modifier = Modifier,
) {
    Text(
        stringResource(text),
        modifier.safeSidePadding().padding(horizontal = 22.dp, vertical = 8.dp),
        style = SearchText.Message,
        color = MaterialTheme.colorScheme.onBackground,
    )
}

private fun LazyListScope.results(
    status: SearchUiState.Status.Results,
    selectedSport: String?,
    actions: CardActions,
    layout: Layout,
) {
    val compact = layout.compact
    val filtered = status.filteredHits(selectedSport)
    val featured = filtered.filter { it.pack && it.key in status.featuredIds }
    val live = filtered.filterNot { it.pack && it.key in status.featuredIds }
    if (featured.isEmpty() && live.isEmpty()) {
        item { Message(Res.string.search_empty) }
    }
    // Compact: the offline note stands over the first result; under the last one it would be out of view.
    val noteOnTop = status.offline && compact && filtered.isNotEmpty()
    if (featured.isNotEmpty()) {
        featuredResults(featured, status, actions, layout, note = noteOnTop)
    }
    if (live.isNotEmpty()) {
        liveResults(live, actions, note = noteOnTop && featured.isEmpty())
    }
    if (status.offline && !noteOnTop) item { Message(Res.string.search_offline) }
}

/** The featured section: its label, then the cards, or rows in the [compact] layout. */
private fun LazyListScope.featuredResults(
    featured: List<SearchHit>,
    status: SearchUiState.Status.Results,
    actions: CardActions,
    layout: Layout,
    note: Boolean,
) {
    item { SectionLabel(stringResource(Res.string.search_featured, featured.size)) }
    if (note) item { Message(Res.string.search_offline) }
    if (layout.compact) {
        itemsIndexed(featured, key = { _, hit -> hit.key }) { index, hit ->
            FeaturedRow(status.athlete(hit), actions, Modifier.safeSidePadding().testTag("search-result-$index"))
        }
    } else {
        item { FeaturedCards(featured, status, actions, toEdge = layout.cardsUnderChips) }
    }
}

private fun LazyListScope.liveResults(
    live: List<SearchHit>,
    actions: CardActions,
    note: Boolean,
) {
    item { SectionLabel(stringResource(Res.string.search_live)) }
    if (note) item { Message(Res.string.search_offline) }
    itemsIndexed(live, key = { _, hit -> "${hit.pack}:${hit.key}" }) { index, hit ->
        HitRow(hit, actions.open, Modifier.safeSidePadding().testTag("search-live-result-$index"))
    }
}

/** The pack athlete of a featured [hit], so its card or row shows what the table's card shows. */
private fun SearchUiState.Status.Results.athlete(hit: SearchHit): Athlete =
    // A featured hit is a reviewed pack athlete, so a stand-in carries no "Unreviewed" tag.
    athletes[hit.key] ?: hit.toAthlete().copy(reviewed = true)

/**
 * `.fan`: the cards lie tilted, as dealt, at a fixed size (not stretched to the screen). With
 * [toEdge] the row runs under the side insets, and its content padding lets the last card be
 * scrolled clear of them. Else it shares a line with a side column's clock: it stays beside the
 * inset and fades there.
 */
@Composable
private fun FeaturedCards(
    featured: List<SearchHit>,
    status: SearchUiState.Status.Results,
    actions: CardActions,
    toEdge: Boolean,
) {
    val row = rememberLazyListState()
    val sides = safeSideValues()
    val direction = LocalLayoutDirection.current
    val left = if (toEdge) sides.calculateLeftPadding(direction) else 0.dp
    val right = if (toEdge) sides.calculateRightPadding(direction) else 0.dp
    LazyRow(
        modifier =
            (if (toEdge) Modifier else Modifier.safeSidePadding().fadeAtSideInsets(row))
                .testTag("search-featured-cards"),
        state = row,
        contentPadding =
            PaddingValues.Absolute(left = 32.dp + left, top = 18.dp, right = 32.dp + right, bottom = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        itemsIndexed(featured, key = { _, hit -> hit.key }) { index, hit ->
            val tilt = if (index % 2 == 0) SearchSpec.TILT_LEFT else SearchSpec.TILT_RIGHT
            ResultCard(status.athlete(hit), tilt, actions, Modifier.testTag("search-result-$index"))
        }
    }
}

/** `.sl`: a small mint label in capitals. */
@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        // TalkBack reads the words, not the capitals letter by letter.
        modifier =
            Modifier.safeSidePadding().padding(horizontal = 22.dp, vertical = 6.dp).semantics {
                heading()
                contentDescription = text
            },
        style = SearchText.Label,
        color = MaterialTheme.colorScheme.primary,
    )
}

/** A featured hit as a card: a tap lifts it, a hold fills the ring and steps its pin. */
@Composable
private fun ResultCard(
    athlete: Athlete,
    tilt: Float,
    actions: CardActions,
    modifier: Modifier = Modifier,
) {
    var spot by remember { mutableStateOf<CardSpot?>(null) }
    val open = {
        spot?.let(actions.spot)
        actions.open(athlete.key)
    }
    HoldToPin(athlete, actions.hold, open) { gestures ->
        Box(
            modifier =
                modifier
                    .rotate(tilt)
                    .onGloballyPositioned {
                        spot = CardSpot(Rect(it.positionInRoot(), it.size.toSize()), rotation = tilt)
                    }.then(gestures),
        ) {
            TableCard(athlete = athlete, width = SearchSpec.CardWidth)
        }
    }
}

/**
 * A featured hit in the compact layout: name, sport and country on one line, which wraps only when
 * they do not fit. It taps and holds as its card does.
 */
@Composable
private fun FeaturedRow(
    athlete: Athlete,
    actions: CardActions,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(SearchSpec.RowCorner)
    HoldToPin(athlete, actions.hold, { actions.open(athlete.key) }) { gestures ->
        FlowRow(
            modifier =
                modifier
                    .padding(horizontal = SearchSpec.RowOuterHorizontal, vertical = SearchSpec.RowOuterVertical)
                    .fillMaxWidth()
                    .heightIn(min = SearchSpec.Touch)
                    .background(colors.onBackground.copy(alpha = SearchSpec.ROW_FILL), shape)
                    .then(gestures)
                    .padding(horizontal = SearchSpec.RowInnerHorizontal, vertical = SearchSpec.RowInnerVertical),
            horizontalArrangement = Arrangement.spacedBy(SearchSpec.RowGap),
            verticalArrangement = Arrangement.Center,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                athlete.name,
                style = SearchText.Name,
                color = colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            sportStyle(athlete.sport)?.let { HitSportBadge(it) }
            athlete.countries.firstOrNull()?.let {
                Text(it, style = SearchText.Description, color = colors.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

/** The gestures of a featured hit: [content] puts its modifier on what is tapped or held. */
@Composable
private fun HoldToPin(
    athlete: Athlete,
    onHold: (Athlete) -> Unit,
    onOpen: () -> Unit,
    content: @Composable (Modifier) -> Unit,
) {
    val presses = remember { MutableInteractionSource() }
    val system = LocalViewConfiguration.current
    val holding =
        remember(system) {
            object : ViewConfiguration by system {
                override val longPressTimeoutMillis: Long = PinSpec.HOLD_MILLIS
            }
        }
    CompositionLocalProvider(LocalViewConfiguration provides holding) {
        content(
            Modifier
                .holdRing(presses, rememberReduceMotion())
                .combinedClickable(
                    interactionSource = presses,
                    indication = LocalIndication.current,
                    onClickLabel = stringResource(Res.string.table_pick_up),
                    onLongClickLabel = pinActionLabel(LocalPinControl.current.stateOf(athlete.key)),
                    onLongClick = { onHold(athlete) },
                    onClick = onOpen,
                ),
        )
    }
}

/** Convert a lightweight [SearchHit] into a minimal [Athlete] for [TableCard]. */
private fun SearchHit.toAthlete(): Athlete =
    Athlete(id = id, name = label, description = description, sport = "other", reviewed = false)

/** The sport filter of the search: the table's chips ([SportChip]), filtering by sport id. */
@Composable
private fun SportChips(
    sports: List<String>,
    selectedSport: String?,
    onSelect: (String?) -> Unit,
    scroll: ScrollState,
) {
    val all = stringResource(Res.string.search_all_sports)
    val filter = stringResource(Res.string.table_sport_filter)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = SearchSpec.ChipRowTopPadding)
                .safeSidePadding()
                .fadeAtSideInsets(scroll)
                .horizontalScroll(scroll)
                .selectableGroup()
                .semantics { contentDescription = filter }
                .padding(horizontal = SearchSpec.ChipRowHorizontalPadding)
                .testTag("search-sport-chips"),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        SportChip(all, all, null, selectedSport == null, "search-sport-all") { onSelect(null) }
        sports.forEach { sportId ->
            val style = sportStyle(sportId) ?: return@forEach
            val name = stringResource(style.name)
            SportChip(name, stringResource(style.longName), style, selectedSport == sportId, "search-sport-$sportId") {
                onSelect(sportId)
            }
        }
    }
}

/** `.live`: a live hit, with an initials avatar, its description, sport badge and "unreviewed" tag. */
@Composable
private fun HitRow(
    hit: SearchHit,
    onClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(SearchSpec.RowCorner)
    val style = hit.sport?.let(::sportStyle)
    Column(
        modifier =
            modifier
                .padding(horizontal = SearchSpec.RowOuterHorizontal, vertical = SearchSpec.RowOuterVertical)
                .fillMaxWidth()
                .heightIn(min = SearchSpec.Touch)
                .background(colors.onBackground.copy(alpha = SearchSpec.ROW_FILL), shape)
                .clickable(role = Role.Button) { onClick(hit.key) }
                .padding(horizontal = SearchSpec.RowInnerHorizontal, vertical = SearchSpec.RowInnerVertical),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(SearchSpec.RowGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(SearchSpec.Avatar)
                    .background(colors.primaryContainer, CircleShape)
                    .clearAndSetSemantics {},
                contentAlignment = Alignment.Center,
            ) {
                Text(initials(hit.label), style = SearchText.Initials, color = colors.onPrimaryContainer)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    hit.label,
                    style = SearchText.Name,
                    color = colors.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                hit.description?.let {
                    Text(
                        it,
                        style = SearchText.Description,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                stringResource(Res.string.search_unreviewed).uppercase(),
                style = SearchText.Tag,
                color = colors.tertiary,
            )
        }
        if (style != null) {
            HitSportBadge(
                style,
                Modifier.padding(start = SearchSpec.Avatar + SearchSpec.RowGap, top = SearchSpec.BadgeTopPadding),
            )
        }
    }
}

@Composable
private fun HitSportBadge(
    style: SportStyle,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(style.longName)
    Row(
        modifier =
            modifier
                .background(style.accent, RoundedCornerShape(SearchSpec.BadgeCorner))
                .padding(horizontal = SearchSpec.BadgeHorizontalPadding, vertical = SearchSpec.BadgeVerticalPadding)
                .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SearchSpec.BadgeIconGap),
    ) {
        Icon(
            imageVector = style.icon,
            contentDescription = null,
            modifier = Modifier.size(SearchSpec.BadgeIconSize),
            tint = Color.White,
        )
        Text(
            text = stringResource(style.name).uppercase(),
            style = SearchText.Badge,
            color = Color.White,
            maxLines = 1,
        )
    }
}

/** The first letters of the first and last words of [name], as on a card with no photo. */
internal fun initials(name: String): String {
    val words = name.split(' ').filter { it.isNotBlank() }
    return listOfNotNull(words.firstOrNull(), words.drop(1).lastOrNull())
        .take(SearchSpec.INITIALS)
        .joinToString("") { it.take(1).uppercase() }
}

private object SearchText {
    val Field = TextStyle(fontFamily = TableTokens.CardFont, fontWeight = FontWeight.Medium, fontSize = 17.sp)
    val Message = TextStyle(fontFamily = TableTokens.CardFont, fontSize = 15.sp, lineHeight = 21.sp)
    val Label =
        TextStyle(
            fontFamily = TableTokens.CardFont,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 11.sp,
            letterSpacing = SearchSpec.LABEL_SPACING.em,
        )
    val Name = TextStyle(fontFamily = TableTokens.CardFont, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    val Description = TextStyle(fontFamily = TableTokens.CardFont, fontSize = 12.sp)
    val Initials = TextStyle(fontFamily = TableTokens.CardFont, fontWeight = FontWeight.Black, fontSize = 13.sp)
    val Tag = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.sp)
    val Badge =
        TextStyle(
            fontFamily = TableTokens.CardFont,
            fontWeight = FontWeight.Black,
            fontSize = 9.5.sp,
            letterSpacing = 0.05.em,
        )
}

/** `.bk2`: a chevron back. */
private val BackIcon: ImageVector by lazy {
    ImageVector
        .Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            pathData = PathParser().parsePathString("M15 5l-7 7 7 7").toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.4f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
}

/** `.clr`: a thin cross. */
private val ClearIcon: ImageVector by lazy {
    ImageVector
        .Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            pathData = PathParser().parsePathString("M6 6l12 12M18 6 6 18").toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.4f,
            strokeLineCap = StrokeCap.Round,
        ).build()
}

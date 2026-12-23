@file:Suppress("TooManyFunctions") // one small composable per part of the overlay keeps each function short

package com.code7.fandeck.ui.search

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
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
import androidx.compose.ui.focus.focusRequester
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.wikidata.SearchHit
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.pin_hold_action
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
import com.code7.fandeck.ui.card.CardSpot
import com.code7.fandeck.ui.platform.BackHandler
import com.code7.fandeck.ui.table.PinRequest
import com.code7.fandeck.ui.table.PinSheetActions
import com.code7.fandeck.ui.table.PinSheetHost
import com.code7.fandeck.ui.table.PinSpec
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
    val ChipGap = 7.dp
    val ChipHeight = 32.dp
    val ChipHorizontalPadding = 9.dp
    val ChipVerticalPadding = 5.dp
    val ChipIconGap = 5.dp
    val ChipIconSize = 15.dp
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
}

/**
 * Search as an overlay over the table (`main.html` screen 3, task 420): the pill search bar and
 * the results lie on a scrim over the blurred table, which the caller draws. Featured hits are
 * cards; live hits are rows with an initials avatar. Holding a card opens the pin sheet, as on the
 * table: [pins] are the saved pins and [onPin] and [onUnpin] save the sheet's choice.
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
    pins: List<Pin> = emptyList(),
    onPin: (athlete: Athlete, notify: Boolean, onFull: () -> Unit) -> Unit = { _, _, _ -> },
    onUnpin: (String) -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var held by remember { mutableStateOf<Athlete?>(null) }
    var spot by remember { mutableStateOf<CardSpot?>(null) }
    val request =
        held?.let { athlete ->
            val pin = pins.firstOrNull { it.athleteId == athlete.id }
            PinRequest(athlete, pinned = pin != null, notify = pin?.notify == true)
        }
    BackHandler(enabled = !covered && held == null, onBack = onClose)
    PinSheetHost(request = request, actions = PinSheetActions(onPin, onUnpin) { held = null }, modifier = modifier) {
        SearchContent(
            state = state,
            onTermChange = viewModel::onTermChange,
            onRetry = viewModel::retry,
            onHitClick = { id ->
                // A card reports its spot just before; a live row has none.
                onOpenCard(id, spot)
                spot = null
            },
            onSportSelect = viewModel::onSportSelect,
            onCardSpot = { spot = it },
            onCardHold = { held = it },
            onClose = onClose,
            focus = !covered,
        )
    }
}

/**
 * The overlay itself, stateless: scrim, search bar and results. It uses the dark colours in both
 * themes, as the card overlay does: it lies on the dimmed table. With [focus], the field takes the
 * focus (and the keyboard) when it opens.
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
            // On a tablet the bar and rows keep a phone's reading width, in the middle.
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .widthIn(max = SearchSpec.MaxWidth)
                    .fillMaxSize()
                    .statusBarsPadding()
                    .imePadding(),
            ) {
                val showChips = state.status is SearchUiState.Status.Results && state.sports.size > 1
                SearchBar(state.term, onTermChange, onClose, focus)
                if (showChips) {
                    SportChips(
                        sports = state.sports,
                        selectedSport = state.selectedSport,
                        onSelect = onSportSelect,
                    )
                }
                LazyColumn(
                    // Only as tall as its content, so Retry follows it, or stays above the keyboard.
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false).testTag("search-results-list"),
                    contentPadding =
                        PaddingValues(
                            top = if (showChips) SearchSpec.ChipRowListTopPadding else SearchSpec.ListTopPadding,
                            bottom = SearchSpec.ListBottomPadding,
                        ),
                ) {
                    status(state.status, state.selectedSport, CardActions(onHitClick, onCardSpot, onCardHold))
                    item { Box(Modifier.navigationBarsPadding()) }
                }
                // Outside the list: in landscape the keyboard leaves it too little room to show a button.
                if (state.status == SearchUiState.Status.Error) {
                    Button(
                        onClick = onRetry,
                        modifier =
                            Modifier
                                .navigationBarsPadding()
                                .padding(start = 22.dp, bottom = 4.dp)
                                .testTag("search-retry-button"),
                    ) { Text(stringResource(Res.string.search_retry)) }
                }
            }
        }
    }
}

/** `.sbar`: back, the field, and clear once there is a term. */
@Composable
private fun SearchBar(
    term: String,
    onTermChange: (String) -> Unit,
    onClose: () -> Unit,
    focus: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(SearchSpec.BarHeight / 2)
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(focus) { if (focus) focusRequester.requestFocus() }
    // The field edits its own text and the term follows it; a term set from outside (clear) is shown.
    val field = rememberTextFieldState(term)
    val currentOnTermChange by rememberUpdatedState(onTermChange)
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.drop(1).collect { currentOnTermChange(it) }
    }
    LaunchedEffect(term) { if (field.text.toString() != term) field.setTextAndPlaceCursorAtEnd(term) }
    Row(
        Modifier
            .padding(start = 10.dp, top = 8.dp, end = 10.dp)
            .fillMaxWidth()
            .height(SearchSpec.BarHeight)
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
                        .focusRequester(
                            focusRequester,
                        ).testTag("search-field")
                        .semantics { contentDescription = label },
                textStyle = SearchText.Field.copy(color = colors.onBackground),
                lineLimits = TextFieldLineLimits.SingleLine,
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            )
        }
        if (term.isNotEmpty()) {
            BarButton(ClearIcon, stringResource(Res.string.search_clear), "search-clear-button") { onTermChange("") }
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

private fun LazyListScope.status(
    status: SearchUiState.Status,
    selectedSport: String?,
    actions: CardActions,
) {
    when (status) {
        SearchUiState.Status.Idle -> {
            item { Message(Res.string.search_hint) }
        }

        SearchUiState.Status.Loading -> {
            item {
                Row(
                    Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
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
            results(status, selectedSport, actions)
        }
    }
}

@Composable
private fun Message(
    text: StringResource,
    modifier: Modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
) {
    Text(stringResource(text), modifier, style = SearchText.Message, color = MaterialTheme.colorScheme.onBackground)
}

private fun LazyListScope.results(
    status: SearchUiState.Status.Results,
    selectedSport: String?,
    actions: CardActions,
) {
    val filtered = status.filteredHits(selectedSport)
    val featured = filtered.filter { it.id in status.featuredIds }
    val live = filtered.filter { it.id !in status.featuredIds }
    if (featured.isEmpty() && live.isEmpty()) {
        item { Message(Res.string.search_empty) }
    }
    if (featured.isNotEmpty()) {
        item { SectionLabel(stringResource(Res.string.search_featured, featured.size)) }
        item {
            // `.fan`: the cards lie tilted, as dealt, at a fixed size (not stretched to the screen).
            LazyRow(
                contentPadding = PaddingValues(horizontal = 32.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                itemsIndexed(featured, key = { _, hit -> hit.id }) { index, hit ->
                    // The pack athlete, so the card shows what the table's card shows.
                    val tilt = if (index % 2 == 0) SearchSpec.TILT_LEFT else SearchSpec.TILT_RIGHT
                    // A featured hit is a reviewed pack athlete, so a stand-in card carries no "Unreviewed" tag.
                    ResultCard(
                        status.athletes[hit.id] ?: hit.toAthlete().copy(reviewed = true),
                        tilt,
                        actions,
                        Modifier.testTag("search-result-$index"),
                    )
                }
            }
        }
    }
    if (live.isNotEmpty()) {
        item { SectionLabel(stringResource(Res.string.search_live)) }
        itemsIndexed(live, key = { _, hit -> hit.id }) { index, hit ->
            HitRow(hit, actions.open, Modifier.testTag("search-live-result-$index"))
        }
    }
    if (status.offline) item { Message(Res.string.search_offline) }
}

/** `.sl`: a small mint label in capitals. */
@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        // TalkBack reads the words, not the capitals letter by letter.
        modifier =
            Modifier.padding(horizontal = 22.dp, vertical = 6.dp).semantics {
                heading()
                contentDescription = text
            },
        style = SearchText.Label,
        color = MaterialTheme.colorScheme.primary,
    )
}

/** A featured hit as a card: a tap lifts it, a hold fills the ring and opens the pin sheet. */
@Composable
private fun ResultCard(
    athlete: Athlete,
    tilt: Float,
    actions: CardActions,
    modifier: Modifier = Modifier,
) {
    var spot by remember { mutableStateOf<CardSpot?>(null) }
    val presses = remember { MutableInteractionSource() }
    val system = LocalViewConfiguration.current
    val holding =
        remember(system) {
            object : ViewConfiguration by system {
                override val longPressTimeoutMillis: Long = PinSpec.HOLD_MILLIS
            }
        }
    CompositionLocalProvider(LocalViewConfiguration provides holding) {
        Box(
            modifier =
                modifier
                    .rotate(tilt)
                    .onGloballyPositioned {
                        spot = CardSpot(Rect(it.positionInRoot(), it.size.toSize()), rotation = tilt)
                    }.holdRing(presses, rememberReduceMotion())
                    .combinedClickable(
                        interactionSource = presses,
                        indication = LocalIndication.current,
                        onClickLabel = stringResource(Res.string.table_pick_up),
                        onLongClickLabel = stringResource(Res.string.pin_hold_action),
                        onLongClick = { actions.hold(athlete) },
                    ) {
                        spot?.let(actions.spot)
                        actions.open(athlete.id)
                    },
        ) {
            TableCard(athlete = athlete, width = SearchSpec.CardWidth)
        }
    }
}

/** Convert a lightweight [SearchHit] into a minimal [Athlete] for [TableCard]. */
private fun SearchHit.toAthlete(): Athlete =
    Athlete(id = id, name = label, description = description, sport = "other", reviewed = false)

/** The table's sport filter chips (`docs/design/multi-sport/screens.html`), filtering by sport id. */
@Composable
private fun SportChips(
    sports: List<String>,
    selectedSport: String?,
    onSelect: (String?) -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(top = SearchSpec.ChipRowTopPadding).testTag("search-sport-chips"),
        contentPadding = PaddingValues(horizontal = SearchSpec.ChipRowHorizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(SearchSpec.ChipGap),
    ) {
        item(key = "all") {
            val allLabel = stringResource(Res.string.search_all_sports)
            SportFilterChip(
                label = allLabel,
                accessibilityLabel = allLabel,
                icon = null,
                selected = selectedSport == null,
                tag = "search-sport-all",
                onClick = { onSelect(null) },
            )
        }
        items(sports, key = { it }) { sportId ->
            sportStyle(sportId)?.let { style ->
                val shortName = stringResource(style.name)
                val longName = stringResource(style.longName)
                SportFilterChip(
                    label = shortName,
                    accessibilityLabel = longName,
                    icon = style.icon,
                    selected = selectedSport == sportId,
                    tag = "search-sport-$sportId",
                    onClick = { onSelect(sportId) },
                )
            }
        }
    }
}

@Composable
private fun SportFilterChip(
    label: String,
    accessibilityLabel: String,
    icon: ImageVector?,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val ink = if (selected) colors.onPrimary else colors.onBackground
    val pillModifier =
        Modifier
            .heightIn(min = SearchSpec.ChipHeight)
            .then(
                if (selected) {
                    Modifier.background(colors.primary, CircleShape)
                } else {
                    Modifier.border(1.dp, colors.outline, CircleShape)
                },
            ).padding(horizontal = SearchSpec.ChipHorizontalPadding, vertical = SearchSpec.ChipVerticalPadding)
    val semanticsModifier =
        if (accessibilityLabel != label) {
            Modifier.clearAndSetSemantics {
                this.selected = selected
                contentDescription = accessibilityLabel
            }
        } else {
            Modifier
        }
    Box(
        modifier =
            Modifier
                .widthIn(min = SearchSpec.Touch)
                .heightIn(min = SearchSpec.Touch)
                .testTag(tag)
                .selectable(selected = selected, role = Role.Tab, onClick = onClick)
                .then(semanticsModifier),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = pillModifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SearchSpec.ChipIconGap),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(SearchSpec.ChipIconSize),
                    tint = ink,
                )
            }
            Text(
                text = label,
                style = if (selected) SearchText.ChipSelected else SearchText.Chip,
                color = ink,
                maxLines = 1,
            )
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
                .clickable(role = Role.Button) { onClick(hit.id) }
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
    val Chip = TextStyle(fontFamily = TableTokens.CardFont, fontSize = 12.5.sp)
    val ChipSelected = TextStyle(fontFamily = TableTokens.CardFont, fontWeight = FontWeight.Black, fontSize = 12.5.sp)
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

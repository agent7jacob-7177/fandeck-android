package com.code7.fandeck.ui.search

import android.content.res.Configuration
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.code7.fandeck.R
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.wikidata.SearchHit
import com.code7.fandeck.ui.card.CardSpot
import com.code7.fandeck.ui.table.PinRequest
import com.code7.fandeck.ui.table.PinSheetActions
import com.code7.fandeck.ui.table.PinSheetHost
import com.code7.fandeck.ui.table.PinSpec
import com.code7.fandeck.ui.table.TableCard
import com.code7.fandeck.ui.table.holdRing
import com.code7.fandeck.ui.theme.rememberReduceMotion

/** Fraction of screen width used for the card row area. */
private const val SCREENWIDTHFRACTION = 0.9f

/** Horizontal padding gap between the card row and the screen edges. */
private val paddingCardGap = 32.dp

/**
 * Search, with the featured hits as cards. Holding a card opens the pin sheet, as on the table:
 * [pins] are the saved pins and [onPin] and [onUnpin] save the sheet's choice (the card overlay's
 * ViewModel does both for the table too).
 */
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onOpenCard: (String) -> Unit,
    modifier: Modifier = Modifier,
    onCardSpot: (CardSpot) -> Unit = {},
    pins: List<Pin> = emptyList(),
    onPin: (athlete: Athlete, notify: Boolean, onFull: () -> Unit) -> Unit = { _, _, _ -> },
    onUnpin: (String) -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var held by remember { mutableStateOf<Athlete?>(null) }
    val request =
        held?.let { athlete ->
            val pin = pins.firstOrNull { it.athleteId == athlete.id }
            PinRequest(athlete, pinned = pin != null, notify = pin?.notify == true)
        }
    PinSheetHost(request = request, actions = PinSheetActions(onPin, onUnpin) { held = null }, modifier = modifier) {
        SearchContent(
            state = state,
            onTermChange = viewModel::onTermChange,
            onRetry = viewModel::retry,
            onHitClick = onOpenCard,
            onCardSpot = onCardSpot,
            onCardHold = { held = it },
        )
    }
}

@Composable
fun SearchContent(
    state: SearchUiState,
    onTermChange: (String) -> Unit,
    onRetry: () -> Unit,
    onHitClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onCardSpot: (CardSpot) -> Unit = {},
    onCardHold: (Athlete) -> Unit = {},
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = state.term,
                onValueChange = onTermChange,
                label = { Text(stringResource(R.string.search_label)) },
                singleLine = true,
                trailingIcon = {
                    if (state.term.isNotEmpty()) {
                        IconButton(onClick = { onTermChange("") }) {
                            Icon(clearIcon, contentDescription = stringResource(R.string.search_clear))
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            StatusContent(state.status, onRetry, CardActions(onHitClick, onCardSpot, onCardHold))
        }
    }
}

/** What a result does when tapped (open), where its card lies, and what holding a card does (pin). */
private class CardActions(
    val open: (String) -> Unit,
    val spot: (CardSpot) -> Unit,
    val hold: (Athlete) -> Unit,
)

@Composable
private fun StatusContent(
    status: SearchUiState.Status,
    onRetry: () -> Unit,
    actions: CardActions,
) {
    when (status) {
        SearchUiState.Status.Idle -> {
            Text(stringResource(R.string.search_hint), style = MaterialTheme.typography.bodyLarge)
        }

        SearchUiState.Status.Loading -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CircularProgressIndicator()
                Text(stringResource(R.string.search_loading), style = MaterialTheme.typography.bodyLarge)
            }
        }

        SearchUiState.Status.Empty -> {
            Text(stringResource(R.string.search_empty), style = MaterialTheme.typography.bodyLarge)
        }

        SearchUiState.Status.Error -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.search_error), style = MaterialTheme.typography.bodyLarge)
                Button(onClick = onRetry) { Text(stringResource(R.string.search_retry)) }
            }
        }

        is SearchUiState.Status.Results -> {
            ResultsContent(status, actions)
        }
    }
}

@Composable
private fun ResultsContent(
    status: SearchUiState.Status.Results,
    actions: CardActions,
) {
    val featuredHits = status.hits.filter { it.id in status.featuredIds }
    val liveHits = status.hits.filter { it.id !in status.featuredIds }
    val cardWidth =
        LocalConfiguration.current.let { conf ->
            val screenWidth = (conf.screenWidthDp.dp * SCREENWIDTHFRACTION).value
            val availableWidth = screenWidth - paddingCardGap.value
            val count = featuredHits.size.coerceAtLeast(1)
            (availableWidth / count).dp
        }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (featuredHits.isNotEmpty()) {
            Text(
                text = stringResource(R.string.search_featured),
                style = MaterialTheme.typography.titleMedium,
            )
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(featuredHits, key = { it.id }) { hit ->
                    // The pack athlete, so the card shows what the table's card shows.
                    ResultCard(status.athletes[hit.id] ?: hit.toAthlete(), cardWidth, actions)
                }
            }
        }
        if (liveHits.isNotEmpty()) {
            Text(
                text = stringResource(R.string.search_live),
                style = MaterialTheme.typography.titleMedium,
            )
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(liveHits, key = { it.id }) { hit -> HitRow(hit, actions.open) }
            }
        }
    }
}

/** A featured hit as a card: a tap lifts it onto the table, a hold fills the ring and opens the pin sheet. */
@Composable
private fun ResultCard(
    athlete: Athlete,
    width: Dp,
    actions: CardActions,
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
                Modifier
                    .onGloballyPositioned {
                        spot = CardSpot(Rect(it.positionInRoot(), it.size.toSize()), rotation = 0f)
                    }.holdRing(presses, rememberReduceMotion())
                    .combinedClickable(
                        interactionSource = presses,
                        indication = LocalIndication.current,
                        onClickLabel = stringResource(R.string.table_pick_up),
                        onLongClickLabel = stringResource(R.string.pin_hold_action),
                        onLongClick = { actions.hold(athlete) },
                    ) {
                        spot?.let(actions.spot)
                        actions.open(athlete.id)
                    },
        ) {
            TableCard(athlete = athlete, width = width)
        }
    }
}

/** Convert a lightweight [SearchHit] into a minimal [Athlete] for [TableCard]. */
private fun SearchHit.toAthlete(): Athlete {
    val parts = label.split(' ').filter { it.isNotBlank() }
    val firstName = parts.firstOrNull().orEmpty()
    val lastName = parts.lastOrNull().takeIf { it != firstName }.orEmpty()
    val displayName = if (lastName.isNotBlank()) "$firstName $lastName" else firstName
    return Athlete(
        id = id,
        name = displayName.ifBlank { label },
        description = description,
        sport = "other",
        reviewed = id in emptySet<String>(),
        countries = emptyList(),
        positions = emptyList(),
    )
}

@Composable
private fun HitRow(
    hit: SearchHit,
    onClick: (String) -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { onClick(hit.id) }
                .padding(vertical = 8.dp),
    ) {
        Text(hit.label, style = MaterialTheme.typography.titleMedium)
        hit.description?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

/** Material "clear" glyph, drawn here because the icons library is not a dependency. */
private val clearIcon: ImageVector by lazy {
    val path = "M19,6.41L17.59,5 12,10.59 6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 12,13.41 17.59,19 19,17.59 13.41,12z"
    ImageVector
        .Builder(
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData =
                PathParser().parsePathString(path).toNodes(),
            fill = SolidColor(Color.Black),
        ).build()
}

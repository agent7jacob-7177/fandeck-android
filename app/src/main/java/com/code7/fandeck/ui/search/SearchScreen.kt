package com.code7.fandeck.ui.search

import android.content.res.Configuration
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.code7.fandeck.R
import com.code7.fandeck.data.wikidata.SearchHit
import com.code7.fandeck.ui.card.CardSpot
import com.code7.fandeck.ui.table.TableCard

/** Fraction of screen width used for the card row area. */
private const val SCREENWIDTHFRACTION = 0.9f

/** Horizontal padding gap between the card row and the screen edges. */
private val paddingCardGap = 32.dp

@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onOpenCard: (String) -> Unit,
    modifier: Modifier = Modifier,
    onCardSpot: (CardSpot) -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SearchContent(
        state = state,
        onTermChange = viewModel::onTermChange,
        onRetry = viewModel::retry,
        onHitClick = onOpenCard,
        modifier = modifier,
        onCardSpot = onCardSpot,
    )
}

@Composable
fun SearchContent(
    state: SearchUiState,
    onTermChange: (String) -> Unit,
    onRetry: () -> Unit,
    onHitClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onCardSpot: (CardSpot) -> Unit = {},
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
            StatusContent(state.status, onRetry, onHitClick, onCardSpot)
        }
    }
}

@Composable
private fun StatusContent(
    status: SearchUiState.Status,
    onRetry: () -> Unit,
    onHitClick: (String) -> Unit,
    onCardSpot: (CardSpot) -> Unit,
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
            ResultsContent(status, onHitClick, onCardSpot)
        }
    }
}

@Composable
private fun ResultsContent(
    status: SearchUiState.Status.Results,
    onHitClick: (String) -> Unit,
    onCardSpot: (CardSpot) -> Unit,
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
                    var spot by remember { mutableStateOf<CardSpot?>(null) }
                    Box(
                        modifier =
                            Modifier
                                .onGloballyPositioned {
                                    spot = CardSpot(Rect(it.positionInRoot(), it.size.toSize()), rotation = 0f)
                                }.clickable {
                                    spot?.let(onCardSpot)
                                    onHitClick(hit.id)
                                },
                    ) {
                        TableCard(
                            athlete = hit.toAthlete(),
                            width = cardWidth,
                        )
                    }
                }
            }
        }
        if (liveHits.isNotEmpty()) {
            Text(
                text = stringResource(R.string.search_live),
                style = MaterialTheme.typography.titleMedium,
            )
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(liveHits, key = { it.id }) { hit -> HitRow(hit, onHitClick) }
            }
        }
    }
}

/** Convert a lightweight [SearchHit] into a minimal [Athlete] for [TableCard]. */
private fun SearchHit.toAthlete(): com.code7.fandeck.data.model.Athlete {
    val parts = label.split(' ').filter { it.isNotBlank() }
    val firstName = parts.firstOrNull().orEmpty()
    val lastName = parts.lastOrNull().takeIf { it != firstName }.orEmpty()
    val displayName = if (lastName.isNotBlank()) "$firstName $lastName" else firstName
    return com.code7.fandeck.data.model.Athlete(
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

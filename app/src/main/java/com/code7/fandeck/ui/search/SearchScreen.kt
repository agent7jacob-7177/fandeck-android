package com.code7.fandeck.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.code7.fandeck.R
import com.code7.fandeck.data.wikidata.SearchHit

@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onOpenProfile: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SearchContent(
        state = state,
        onTermChange = viewModel::onTermChange,
        onRetry = viewModel::retry,
        onHitClick = onOpenProfile,
        modifier = modifier,
    )
}

@Composable
fun SearchContent(
    state: SearchUiState,
    onTermChange: (String) -> Unit,
    onRetry: () -> Unit,
    onHitClick: (String) -> Unit,
    modifier: Modifier = Modifier,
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
            StatusContent(state.status, onRetry, onHitClick)
        }
    }
}

@Composable
private fun StatusContent(
    status: SearchUiState.Status,
    onRetry: () -> Unit,
    onHitClick: (String) -> Unit,
) {
    when (status) {
        SearchUiState.Status.Idle -> {
            Text(stringResource(R.string.search_hint), style = MaterialTheme.typography.bodyLarge)
        }

        SearchUiState.Status.Loading -> {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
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
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(status.hits, key = { it.id }) { hit -> HitRow(hit, onHitClick) }
            }
        }
    }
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

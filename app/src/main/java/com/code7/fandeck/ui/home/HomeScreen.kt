package com.code7.fandeck.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.code7.fandeck.ui.AppViewModelFactory
import com.code7.fandeck.ui.card.CardOverlayViewModel
import com.code7.fandeck.ui.table.TableScreen
import com.code7.fandeck.ui.table.TableViewModel

/**
 * Home is the card table. This bridge keeps `FanDeckNavHost` (owned by the navigation task, T17)
 * compiling until it routes `Route.Home` to [TableScreen] directly; T17 deletes this file.
 */
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    onSearch: () -> Unit = {},
) {
    val viewModel: TableViewModel = viewModel(factory = AppViewModelFactory.table())
    val overlayViewModel: CardOverlayViewModel = viewModel(factory = AppViewModelFactory.cardOverlay())
    TableScreen(viewModel = viewModel, overlayViewModel = overlayViewModel, onSearch = onSearch, modifier = modifier)
}

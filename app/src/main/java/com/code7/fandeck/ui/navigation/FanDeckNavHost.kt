package com.code7.fandeck.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.code7.fandeck.ui.card.CardOverlayUiState
import com.code7.fandeck.ui.card.CardOverlayViewModel
import com.code7.fandeck.ui.card.CardSpot
import com.code7.fandeck.ui.search.SearchScreen
import com.code7.fandeck.ui.search.SearchViewModel
import com.code7.fandeck.ui.table.TableScreen
import com.code7.fandeck.ui.table.TableViewModel

/**
 * The app's screens. The table and the card overlay have one ViewModel each for the whole host, so
 * a card opened from search or from a link lies over the same table.
 *
 * A non-null [linkedCardId] (a tapped notification) goes to [Route.Profile]; [onLinkHandled] then
 * clears it.
 */
@Composable
fun FanDeckNavHost(
    linkedCardId: String? = null,
    onLinkHandled: () -> Unit = {},
    factories: NavFactories = remember { NavFactories() },
) {
    val navController = rememberNavController()
    // Created outside the NavHost: scoped to the activity, not to one destination.
    val table: TableViewModel = viewModel(factory = factories.table)
    val overlay: CardOverlayViewModel = viewModel(factory = factories.overlay)
    // Where the card tapped in search lay, for the lift to start from.
    var searchSpot by remember { mutableStateOf<CardSpot?>(null) }
    val tableScreen: @Composable () -> Unit = {
        TableScreen(
            viewModel = table,
            overlayViewModel = overlay,
            onSearch = {
                searchSpot = null
                navController.navigate(Route.Search) { launchSingleTop = true }
            },
            liftFrom = searchSpot,
        )
    }

    NavHost(navController = navController, startDestination = Route.Home) {
        composable<Route.Home> { tableScreen() }
        composable<Route.Search> { searchEntry ->
            val search: SearchViewModel = viewModel(factory = factories.search)
            val pins by overlay.pins.collectAsStateWithLifecycle()
            SearchScreen(
                viewModel = search,
                onOpenCard = { id ->
                    // Only the first tap counts: the screen stays touchable while it fades out.
                    if (navController.currentDestination?.id == searchEntry.destination.id) {
                        overlay.open(id)
                        navController.popBackStack()
                    }
                },
                onCardSpot = { spot -> searchSpot = spot },
                // Holding a result card pins it, as on the table.
                pins = pins,
                onPin = overlay::pin,
                onUnpin = overlay::unpin,
            )
        }
        composable<Route.Profile> { entry ->
            val id = entry.toRoute<Route.Profile>().id
            // Once per visit: coming back from search must not lift a card that was put down.
            var lifted by rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(id) {
                if (!lifted) {
                    lifted = true
                    searchSpot = null
                    lift(id, table, overlay)
                }
            }
            tableScreen()
        }
    }

    LaunchedEffect(linkedCardId) {
        if (linkedCardId != null) {
            // The linked table replaces whatever was showing, so back never leads to a second table.
            navController.navigate(Route.Profile(linkedCardId)) {
                popUpTo(navController.graph.id) { inclusive = true }
            }
            onLinkHandled()
        }
    }
}

/** Lifts card [id], first putting down any other card that is up. */
private fun lift(
    id: String,
    table: TableViewModel,
    overlay: CardOverlayViewModel,
) {
    val current = overlay.state.value
    val up = current is CardOverlayUiState.Open && current.athlete.id == id && !current.closing
    if (up) return
    overlay.close()?.let(table::putDown)
    overlay.dropped()
    overlay.open(id)
}

package com.code7.fandeck.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.code7.fandeck.ui.AppViewModelFactory
import com.code7.fandeck.ui.card.CardOverlayViewModel
import com.code7.fandeck.ui.profile.ProfileViewModel
import com.code7.fandeck.ui.search.SearchScreen
import com.code7.fandeck.ui.search.SearchViewModel
import com.code7.fandeck.ui.table.TableScreen
import com.code7.fandeck.ui.table.TableViewModel

@Composable
fun FanDeckNavHost() {
    val navController = rememberNavController()
    val overlayViewModel: CardOverlayViewModel =
        viewModel(factory = AppViewModelFactory.cardOverlay())
    NavHost(navController = navController, startDestination = Route.Home) {
        composable<Route.Home> {
            val viewModel: TableViewModel =
                viewModel(factory = AppViewModelFactory.table())
            TableScreen(
                viewModel = viewModel,
                overlayViewModel = overlayViewModel,
                onSearch = { navController.navigate(Route.Search) },
            )
        }
        composable<Route.Search> {
            val viewModel: SearchViewModel =
                viewModel(factory = AppViewModelFactory.search())
            SearchScreen(
                viewModel = viewModel,
                onOpenProfile = { id -> navController.navigate(Route.Profile(id)) },
            )
        }
        composable<Route.Profile> { entry ->
            val id = entry.toRoute<Route.Profile>().id
            val ov: CardOverlayViewModel =
                viewModel(factory = AppViewModelFactory.cardOverlay())
            LaunchedEffect(id) {
                navController.navigate(Route.Home) {
                    popUpTo(Route.Profile(id)) { inclusive = true }
                }
                ov.open(id)
            }
            Box {}
        }
    }
}

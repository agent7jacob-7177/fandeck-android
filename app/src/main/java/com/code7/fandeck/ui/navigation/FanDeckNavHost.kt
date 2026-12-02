package com.code7.fandeck.ui.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.code7.fandeck.ui.AppViewModelFactory
import com.code7.fandeck.ui.home.HomeScreen
import com.code7.fandeck.ui.profile.ProfileScreen
import com.code7.fandeck.ui.profile.ProfileViewModel
import com.code7.fandeck.ui.search.SearchScreen
import com.code7.fandeck.ui.search.SearchViewModel

@Composable
fun FanDeckNavHost() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = Route.Home) {
        composable<Route.Home> { HomeScreen(onSearch = { navController.navigate(Route.Search) }) }
        composable<Route.Search> {
            val viewModel: SearchViewModel = viewModel(factory = AppViewModelFactory.search())
            SearchScreen(
                viewModel = viewModel,
                onOpenProfile = { navController.navigate(Route.Profile(it)) },
            )
        }
        composable<Route.Profile> { entry ->
            val id = entry.toRoute<Route.Profile>().id
            val viewModel: ProfileViewModel = viewModel(factory = AppViewModelFactory.profile(id))
            ProfileScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }
    }
}

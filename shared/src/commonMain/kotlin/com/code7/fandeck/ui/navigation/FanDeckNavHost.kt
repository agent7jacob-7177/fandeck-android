package com.code7.fandeck.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.code7.fandeck.data.settings.SportsStep
import com.code7.fandeck.domain.table.key
import com.code7.fandeck.ui.about.AboutScreen
import com.code7.fandeck.ui.card.CardOverlayUiState
import com.code7.fandeck.ui.card.CardOverlayViewModel
import com.code7.fandeck.ui.search.SearchScreen
import com.code7.fandeck.ui.search.SearchViewModel
import com.code7.fandeck.ui.settings.SportPicker
import com.code7.fandeck.ui.settings.SportsNotice
import com.code7.fandeck.ui.settings.SportsSettingsScreen
import com.code7.fandeck.ui.settings.SportsViewModel
import com.code7.fandeck.ui.table.TableScreen
import com.code7.fandeck.ui.table.TableViewModel

/**
 * The app's screens. The table and the card overlay have one ViewModel each for the whole host, so
 * a card opened from search or from a link lies over the same table. Search is not a screen of its
 * own: it opens as an overlay over the table (task 420), and back closes it.
 *
 * A non-null [linkedCardId] (a tapped notification) goes to [Route.Profile]; [onLinkHandled] then
 * clears it. A non-null [startSearch] opens search with that term once at launch (iOS `-screen`
 * launch argument, see [StartScreen]).
 */
@Composable
fun FanDeckNavHost(
    linkedCardId: String? = null,
    onLinkHandled: () -> Unit = {},
    startSearch: String? = null,
    factories: NavFactories = remember { NavFactories() },
) {
    val navController = rememberNavController()
    // Created outside the NavHost: scoped to the activity, not to one destination.
    val table: TableViewModel = viewModel(factory = factories.table)
    val overlay: CardOverlayViewModel = viewModel(factory = factories.overlay)
    val search: SearchViewModel = viewModel(factory = factories.search)
    var searching by rememberSearching(startSearch, search)
    val closeSearch = {
        searching = false
        // The next search starts empty, as the mockup's does.
        search.onTermChange("")
    }
    val sports: SportsViewModel? = factories.sports?.let { viewModel(factory = it) }
    val tableScreen: @Composable () -> Unit = {
        val pins by overlay.pins.collectAsStateWithLifecycle()
        TableScreen(
            viewModel = table,
            overlayViewModel = overlay,
            onSearch = { searching = true },
            search =
                if (searching) {
                    { layer ->
                        SearchScreen(
                            viewModel = search,
                            onOpenCard = layer.openCard,
                            onClose = closeSearch,
                            covered = layer.covered,
                            // Holding a result card pins it, as on the table.
                            pins = pins,
                            onPin = overlay::pin,
                            onUnpin = overlay::unpin,
                        )
                    }
                } else {
                    null
                },
            onSearchDone = closeSearch,
            onAbout = { navController.navigate(Route.About) },
            onSettings = sports?.let { { navController.navigate(Route.Settings) } },
        )
    }

    Box {
        NavHost(navController = navController, startDestination = Route.Home) {
            composable<Route.Home> { tableScreen() }
            aboutRoute(factories.versionName) { navController.popBackStack() }
            sports?.let { settingsRoute(it) { navController.popBackStack() } }
            profileRoute(table, overlay, tableScreen)
        }
        sports?.let { SportsLayer(it) { navController.navigate(Route.Settings) } }
    }

    LaunchedEffect(linkedCardId) {
        if (linkedCardId != null) {
            if (searching) closeSearch()
            // The linked table replaces whatever was showing, so back never leads to a second table.
            navController.navigate(Route.Profile(linkedCardId)) {
                popUpTo(navController.graph.id) { inclusive = true }
            }
            onLinkHandled()
        }
    }
}

/**
 * Whether search is open: it opens with [startTerm] typed in, once at launch, when [startTerm] is
 * not null.
 */
@Composable
private fun rememberSearching(
    startTerm: String?,
    search: SearchViewModel,
): MutableState<Boolean> {
    val searching = rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(startTerm) {
        if (startTerm != null) {
            searching.value = true
            search.onTermChange(startTerm)
        }
    }
    return searching
}

/** Lifts card [id], first putting down any other card that is up. */
private fun lift(
    id: String,
    table: TableViewModel,
    overlay: CardOverlayViewModel,
) {
    val current = overlay.state.value
    val up = current is CardOverlayUiState.Open && current.athlete.key == id && !current.closing
    if (up) return
    overlay.close()?.let(table::putDown)
    overlay.dropped()
    overlay.open(id)
}

/** About & credits (task 917); [versionName] is read once per visit. */
private fun NavGraphBuilder.aboutRoute(
    versionName: () -> String,
    onBack: () -> Unit,
) {
    composable<Route.About> { AboutScreen(versionName = remember { versionName() }, onBack = onBack) }
}

/** Settings (task 2038): the sports choice. */
private fun NavGraphBuilder.settingsRoute(
    sports: SportsViewModel,
    onBack: () -> Unit,
) {
    composable<Route.Settings> {
        val followed by sports.followed.collectAsStateWithLifecycle()
        val soundsOn by sports.soundsOn.collectAsStateWithLifecycle()
        val vibrationOn by sports.vibrationOn.collectAsStateWithLifecycle()
        SportsSettingsScreen(
            selected = followed,
            onToggle = sports::toggleFollowed,
            onBack = onBack,
            soundsOn = soundsOn,
            onSoundsChange = sports::setSoundsOn,
            vibrationOn = vibrationOn,
            onVibrationChange = sports::setVibrationOn,
        )
    }
}

/**
 * Over everything: the sports picker at a first start (it must be answered), or the one-time notice
 * for an existing user, whose "Choose sports" opens Settings.
 */
@Composable
private fun SportsLayer(
    sports: SportsViewModel,
    openSettings: () -> Unit,
) {
    val step by sports.step.collectAsStateWithLifecycle()
    when (step) {
        SportsStep.PICK -> {
            val picked by sports.picked.collectAsStateWithLifecycle()
            SportPicker(picked, sports::togglePicked, sports::confirmPicked)
        }

        SportsStep.NOTICE -> {
            SportsNotice(
                onChoose = {
                    sports.dismissNotice()
                    openSettings()
                },
                onGotIt = sports::dismissNotice,
            )
        }

        SportsStep.DONE -> {
            Unit
        }
    }
}

/** The table with the linked card lifted, once per visit. */
private fun NavGraphBuilder.profileRoute(
    table: TableViewModel,
    overlay: CardOverlayViewModel,
    tableScreen: @Composable () -> Unit,
) {
    composable<Route.Profile> { entry ->
        val id = entry.toRoute<Route.Profile>().id
        // Once per visit: coming back from search must not lift a card that was put down.
        var lifted by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(id) {
            if (!lifted) {
                lifted = true
                lift(id, table, overlay)
            }
        }
        tableScreen()
    }
}

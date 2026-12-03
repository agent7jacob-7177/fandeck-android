package com.code7.fandeck.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.code7.fandeck.AppContainer
import com.code7.fandeck.FanDeckApp
import com.code7.fandeck.data.user.InterestRepository
import com.code7.fandeck.domain.table.Dealer
import com.code7.fandeck.ui.card.CardOverlayViewModel
import com.code7.fandeck.ui.profile.ProfileViewModel
import com.code7.fandeck.ui.search.SearchViewModel
import com.code7.fandeck.ui.table.TableViewModel
import kotlinx.coroutines.Dispatchers

/** Factories that take their dependencies from the application's [AppContainer]. */
object AppViewModelFactory {
    private fun CreationExtras.container(): AppContainer =
        (checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) as FanDeckApp).container

    fun search(): ViewModelProvider.Factory =
        viewModelFactory {
            initializer {
                val container = container()
                SearchViewModel(container.athleteRepository, container.ready, container.contentRepository)
            }
        }

    fun profile(id: String): ViewModelProvider.Factory =
        viewModelFactory {
            initializer {
                val container = container()
                ProfileViewModel(
                    id,
                    container.athleteRepository,
                    container.ready,
                ) {
                    container.contentRepository.index.value
                        ?.sports
                        .orEmpty()
                }
            }
        }

    /** The card table: 10 cards on phones, 16 on tablets (smallest width 600dp or more). */
    fun table(): ViewModelProvider.Factory =
        viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) as FanDeckApp
                val container = app.container
                TableViewModel(
                    content = container.contentRepository,
                    user = container.userRepository,
                    // AppContainer has no InterestRepository yet; it is a stateless wrapper over the DAO.
                    interests = InterestRepository(container.database.interestDao(), io = Dispatchers.IO),
                    dealer = Dealer(),
                    ready = container.ready,
                    cardCount = TableViewModel.cardCount(app.resources.configuration.smallestScreenWidthDp),
                    // Pinned athletes outside the reviewed pack still lie on the table.
                    live = { id -> container.athleteRepository.athlete(id).getOrNull() },
                    columns = TableViewModel.columns(app.resources.configuration.smallestScreenWidthDp),
                )
            }
        }

    /** The card lifted over the table (featured pack first, then cached or live). */
    fun cardOverlay(): ViewModelProvider.Factory =
        viewModelFactory {
            initializer {
                val container = container()
                CardOverlayViewModel(
                    loadAthlete = { id -> container.athleteRepository.athlete(id).getOrNull() },
                    sport = container.contentRepository::sport,
                    user = container.userRepository,
                    interests = InterestRepository(container.database.interestDao(), io = Dispatchers.IO),
                )
            }
        }
}

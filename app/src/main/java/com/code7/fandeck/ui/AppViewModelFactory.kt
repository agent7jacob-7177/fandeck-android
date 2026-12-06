package com.code7.fandeck.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.code7.fandeck.AppContainer
import com.code7.fandeck.FanDeckApp
import com.code7.fandeck.data.settings.DeckChoice
import com.code7.fandeck.data.settings.SettingsRepository
import com.code7.fandeck.domain.table.Dealer
import com.code7.fandeck.domain.table.SeenCards
import com.code7.fandeck.ui.card.CardOverlayViewModel
import com.code7.fandeck.ui.search.SearchViewModel
import com.code7.fandeck.ui.table.TableViewModel
import kotlinx.coroutines.flow.first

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

    /**
     * The card table: 10 cards on phones, 16 on tablets (smallest width 600dp or more), more on a
     * window with room for them (task 554). The first deal goes on a guess from the window; the
     * table screen then reports the number its measured table holds.
     */
    fun table(): ViewModelProvider.Factory =
        viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) as FanDeckApp
                val container = app.container
                TableViewModel(
                    content = container.contentRepository,
                    user = container.userRepository,
                    interests = container.interestRepository,
                    dealer = Dealer(),
                    ready = container.ready,
                    cardCount = TableViewModel.firstCardCount(app.resources.configuration),
                    // Pinned athletes outside the reviewed pack still lie on the table.
                    live = { id -> container.athleteRepository.athlete(id).getOrNull() },
                    columns = TableViewModel.columns(app.resources.configuration.smallestScreenWidthDp),
                    bannerHidden = container.settingsRepository.dealtForYouHidden,
                    saveBannerHidden = container.settingsRepository::setDealtForYouHidden,
                    online = container.online,
                    deck = container.settingsRepository.deck,
                    saveDeck = container.settingsRepository::setDeck,
                    seen = seenCards(container.settingsRepository),
                )
            }
        }

    /** Each deck's seen cards (task 556), kept with the other table settings in DataStore. */
    private fun seenCards(settings: SettingsRepository): SeenCards =
        object : SeenCards {
            override suspend fun get(deck: DeckChoice) = settings.seen(deck)

            override suspend fun set(
                deck: DeckChoice,
                ids: Set<String>,
            ) = settings.setSeen(deck, ids)
        }

    /** The card lifted over the table (featured pack first, then cached or live). */
    fun cardOverlay(): ViewModelProvider.Factory =
        viewModelFactory {
            initializer {
                val container = container()
                CardOverlayViewModel(
                    loadAthlete = { id ->
                        // A linked card can be asked for before the pack is loaded.
                        container.ready.first { it }
                        container.athleteRepository.athlete(id).getOrNull()
                    },
                    sport = container.contentRepository::sport,
                    user = container.userRepository,
                    interests = container.interestRepository,
                )
            }
        }
}

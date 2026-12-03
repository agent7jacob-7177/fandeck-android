package com.code7.fandeck.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.code7.fandeck.AppContainer
import com.code7.fandeck.FanDeckApp
import com.code7.fandeck.ui.profile.ProfileViewModel
import com.code7.fandeck.ui.search.SearchViewModel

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
}

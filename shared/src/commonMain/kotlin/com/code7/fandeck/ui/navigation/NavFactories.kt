package com.code7.fandeck.ui.navigation

import androidx.lifecycle.ViewModelProvider
import com.code7.fandeck.AppGraph
import com.code7.fandeck.ui.AppViewModelFactory

/** The factories of the screens' ViewModels; tests replace them. */
class NavFactories(
    val table: ViewModelProvider.Factory = AppViewModelFactory.table(),
    val overlay: ViewModelProvider.Factory = AppViewModelFactory.cardOverlay(),
    val search: ViewModelProvider.Factory = AppViewModelFactory.search(),
    /** The sports choice (picker, notice, Settings); null leaves it out, as in tests of the table alone. */
    val sports: ViewModelProvider.Factory? = null,
    /** The version the About screen shows. */
    val versionName: () -> String = { AppGraph.container.versionName },
)

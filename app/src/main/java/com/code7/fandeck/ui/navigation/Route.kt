package com.code7.fandeck.ui.navigation

import kotlinx.serialization.Serializable

/** Type-safe navigation routes. */
sealed interface Route {
    @Serializable
    data object Home : Route

    @Serializable
    data object Search : Route

    /** The table with card [id] lifted: where links to a card (a notification tap) go. */
    @Serializable
    data class Profile(
        val id: String,
    ) : Route
}

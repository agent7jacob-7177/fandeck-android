package com.code7.fandeck.ui.navigation

import kotlinx.serialization.Serializable

/** Type-safe navigation routes. */
sealed interface Route {
    @Serializable
    data object Home : Route

    /** About & credits (task 917), opened from the table's overflow menu. */
    @Serializable
    data object About : Route

    /** Settings (task 2038): the sports choice, opened from the table's overflow menu. */
    @Serializable
    data object Settings : Route

    /** The table with card [id] lifted: where links to a card (a notification tap) go. */
    @Serializable
    data class Profile(
        val id: String,
    ) : Route
}

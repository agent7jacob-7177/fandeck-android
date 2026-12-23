package com.code7.fandeck.ui.navigation

import com.code7.fandeck.data.settings.Sports

/**
 * What a tapped alert asks the app to open: the card of [athleteId] and the [sport] it was pinned in
 * (null for an alert of 1.0, which has none). Build it with [parse]: the activity that receives
 * alerts is exported, so both parts are checked.
 */
data class CardLink(
    val athleteId: String,
    val sport: String? = null,
) {
    companion object {
        private val EntityId = Regex("Q[0-9]+")

        /**
         * The link for [athleteId] and [sport], or null when the id is not a Wikidata item id.
         * An unknown sport is dropped.
         */
        fun parse(
            athleteId: String?,
            sport: String?,
        ): CardLink? =
            athleteId
                ?.takeIf(EntityId::matches)
                ?.let { CardLink(it, sport?.takeIf { known -> known in Sports.ALL }) }
    }
}

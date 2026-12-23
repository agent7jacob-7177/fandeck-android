package com.code7.fandeck.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEmpty

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

/**
 * What the table deals from (task 534): the featured packs when [packId] is null, else the extra
 * pack [packId], all of it or only [team]'s athletes.
 */
data class DeckChoice(
    val packId: String? = null,
    val team: String? = null,
)

class SettingsRepository(
    private val dataStore: DataStore<Preferences>,
) {
    companion object {
        private val THEME_MODE_KEY = stringPreferencesKey("theme_mode")
        private val DEALT_FOR_YOU_HIDDEN_KEY = booleanPreferencesKey("dealt_for_you_hidden")
        private val DECK_PACK_KEY = stringPreferencesKey("deck_pack")
        private val DECK_TEAM_KEY = stringPreferencesKey("deck_team")
        private val FOLLOWED_SPORTS_KEY = stringSetPreferencesKey("followed_sports")
        private val SPORT_FILTER_KEY = stringPreferencesKey("sport_filter")

        /** The seen list's key for [deck] (task 556): `seen/featured`, `seen/<pack>` or `seen/<pack>/<team>`. */
        internal fun seenKey(deck: DeckChoice): Preferences.Key<Set<String>> =
            stringSetPreferencesKey(
                listOfNotNull("seen", deck.packId ?: "featured", deck.team?.takeIf { deck.packId != null })
                    .joinToString("/"),
            )
    }

    /** The cards dealt so far in [deck]'s current round (task 556); empty at first. */
    suspend fun seen(deck: DeckChoice): Set<String> = dataStore.data.first()[seenKey(deck)].orEmpty()

    suspend fun setSeen(
        deck: DeckChoice,
        ids: Set<String>,
    ) {
        dataStore.edit { preferences -> preferences[seenKey(deck)] = ids }
    }

    /** The chosen deck (task 534); the featured packs until the user picks another. */
    val deck: Flow<DeckChoice> =
        dataStore.data
            .map { preferences ->
                val pack = preferences[DECK_PACK_KEY]
                DeckChoice(pack, preferences[DECK_TEAM_KEY]?.takeIf { pack != null })
            }.onEmpty { emit(DeckChoice()) }

    suspend fun setDeck(deck: DeckChoice) {
        dataStore.edit { preferences ->
            if (deck.packId == null) preferences.remove(DECK_PACK_KEY) else preferences[DECK_PACK_KEY] = deck.packId
            if (deck.packId == null || deck.team == null) {
                preferences.remove(DECK_TEAM_KEY)
            } else {
                preferences[DECK_TEAM_KEY] = deck.team
            }
        }
    }

    /** The sports the user follows (MULTI_SPORT.md section 3.3); null until they choose, which means every sport. */
    val followedSports: Flow<Set<String>?> =
        dataStore.data
            .map { preferences -> preferences[FOLLOWED_SPORTS_KEY] }
            .onEmpty { emit(null) }

    suspend fun setFollowedSports(sports: Set<String>?) {
        dataStore.edit { preferences ->
            if (sports == null) preferences.remove(FOLLOWED_SPORTS_KEY) else preferences[FOLLOWED_SPORTS_KEY] = sports
        }
    }

    /** The sport the table's chips last chose; null is "All". */
    val sportFilter: Flow<String?> =
        dataStore.data
            .map { preferences -> preferences[SPORT_FILTER_KEY] }
            .onEmpty { emit(null) }

    suspend fun setSportFilter(sport: String?) {
        dataStore.edit { preferences ->
            if (sport == null) preferences.remove(SPORT_FILTER_KEY) else preferences[SPORT_FILTER_KEY] = sport
        }
    }

    /** True once the user has hidden the table's "Dealt for you" banner (task 418); false by default. */
    val dealtForYouHidden: Flow<Boolean> =
        dataStore.data
            .map { preferences -> preferences[DEALT_FOR_YOU_HIDDEN_KEY] ?: false }
            .onEmpty { emit(false) }

    suspend fun setDealtForYouHidden(hidden: Boolean) {
        dataStore.edit { preferences -> preferences[DEALT_FOR_YOU_HIDDEN_KEY] = hidden }
    }

    val themeMode: Flow<ThemeMode> =
        dataStore.data
            .map { preferences ->
                preferences[THEME_MODE_KEY]?.let { stored ->
                    ThemeMode.entries.find { it.name == stored } ?: ThemeMode.SYSTEM
                } ?: ThemeMode.SYSTEM
            }.onEmpty { emit(ThemeMode.SYSTEM) }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { preferences ->
            preferences[THEME_MODE_KEY] = mode.name
        }
    }
}

package com.code7.fandeck.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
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

/** The six sports, in the order the picker and Settings show them (MULTI_SPORT section 3.3). */
object Sports {
    const val SOCCER = "soccer"
    val ALL: List<String> = listOf(SOCCER, "cricket", "basketball", "tennis", "baseball", "american_football")
}

/** Where the user is in choosing sports: the picker (first start), the one-time notice (update), or neither. */
enum class SportsStep {
    PICK,
    NOTICE,
    DONE,
}

@Suppress("TooManyFunctions")
class SettingsRepository(
    private val dataStore: DataStore<Preferences>,
) {
    companion object {
        private val FOLLOWED_KEY = stringSetPreferencesKey("followed_sports")
        private val SPORTS_STEP_KEY = stringPreferencesKey("sports_step")
        private const val STEP_PICK = "pick"
        private const val STEP_NOTICE = "notice"
        private const val STEP_DONE = "done"

        private val THEME_MODE_KEY = stringPreferencesKey("theme_mode")
        private val DEALT_FOR_YOU_HIDDEN_KEY = booleanPreferencesKey("dealt_for_you_hidden")
        private val DECK_PACK_KEY = stringPreferencesKey("deck_pack")
        private val DECK_TEAM_KEY = stringPreferencesKey("deck_team")
        private val SPORT_FILTER_KEY = stringPreferencesKey("sport_filter")
        private val TABLE_KEY = stringPreferencesKey("measured_table")
        private val SOUNDS_KEY = booleanPreferencesKey("feedback_sounds")
        private val VIBRATION_KEY = booleanPreferencesKey("feedback_vibration")
        private val STATS_DUE_KEY = longPreferencesKey("stats_due_at")
        private val DAILY_DONE_KEY = longPreferencesKey("daily_done_at")

        /** The seen list's key for [deck] (task 556): `seen/featured`, `seen/<pack>` or `seen/<pack>/<team>`. */
        internal fun seenKey(deck: DeckChoice): Preferences.Key<Set<String>> =
            stringSetPreferencesKey(
                listOfNotNull("seen", deck.packId ?: "featured", deck.team?.takeIf { deck.packId != null })
                    .joinToString("/"),
            )
    }

    /**
     * Decides, once, how the sports choice starts: an empty store is a first start (the picker); a
     * store with anything in it belongs to an existing user (all sports on, one notice). Call it
     * before anything else writes settings. Does nothing once a choice or a step is stored.
     */
    suspend fun startSports() {
        dataStore.edit { preferences ->
            if (preferences[SPORTS_STEP_KEY] == null && preferences[FOLLOWED_KEY] == null) {
                preferences[SPORTS_STEP_KEY] = if (preferences.asMap().isEmpty()) STEP_PICK else STEP_NOTICE
            }
        }
    }

    /** What the sports choice shows now; [SportsStep.DONE] once the user has been through it. */
    val sportsStep: Flow<SportsStep> =
        dataStore.data.map { preferences ->
            when (preferences[SPORTS_STEP_KEY]) {
                STEP_PICK -> SportsStep.PICK
                STEP_NOTICE -> SportsStep.NOTICE
                else -> SportsStep.DONE
            }
        }

    /**
     * The sports followed. All of them until the user chooses, except at a first start, where only
     * soccer counts until the picker is confirmed, so nothing of a sport is downloaded before it is chosen.
     * Never empty.
     */
    val followedSports: Flow<Set<String>> =
        dataStore.data.map { preferences ->
            preferences[FOLLOWED_KEY]?.filterTo(mutableSetOf()) { it in Sports.ALL }?.takeIf { it.isNotEmpty() }
                ?: if (preferences[SPORTS_STEP_KEY] == STEP_PICK) setOf(Sports.SOCCER) else Sports.ALL.toSet()
        }

    /** Stores the followed sports; an empty choice (or one of unknown sports) is ignored: one sport stays on. */
    suspend fun setFollowedSports(sports: Set<String>) {
        val valid = sports.filterTo(mutableSetOf()) { it in Sports.ALL }
        if (valid.isEmpty()) return
        dataStore.edit { preferences -> preferences[FOLLOWED_KEY] = valid }
    }

    /** Ends the picker or the notice; with [sports] it also stores them as the choice. */
    suspend fun finishSportsStep(sports: Set<String>? = null) {
        sports?.let { setFollowedSports(it) }
        dataStore.edit { preferences -> preferences[SPORTS_STEP_KEY] = STEP_DONE }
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

    /** The card table as last measured, as the table wrote it (task 2565); null before the first. */
    val measuredTable: Flow<String?> =
        dataStore.data
            .map { preferences -> preferences[TABLE_KEY] }
            .onEmpty { emit(null) }

    suspend fun setMeasuredTable(table: String) {
        dataStore.edit { preferences -> preferences[TABLE_KEY] = table }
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

    /** Whether the card's sounds are on (CARD_FEEL section 1); on by default. */
    val soundsOn: Flow<Boolean> =
        dataStore.data
            .map { preferences -> preferences[SOUNDS_KEY] ?: true }
            .onEmpty { emit(true) }

    suspend fun setSoundsOn(on: Boolean) {
        dataStore.edit { preferences -> preferences[SOUNDS_KEY] = on }
    }

    /** Whether the card's vibration is on; on by default. */
    val vibrationOn: Flow<Boolean> =
        dataStore.data
            .map { preferences -> preferences[VIBRATION_KEY] ?: true }
            .onEmpty { emit(true) }

    suspend fun setVibrationOn(on: Boolean) {
        dataStore.edit { preferences -> preferences[VIBRATION_KEY] = on }
    }

    /** When `stats.json` may be asked for again (wall clock, ms), by the last answer's `max-age`; 0 before one. */
    val statsDueAt: Flow<Long> =
        dataStore.data
            .map { preferences -> preferences[STATS_DUE_KEY] ?: 0L }
            .onEmpty { emit(0L) }

    suspend fun setStatsDueAt(millis: Long) {
        dataStore.edit { preferences -> preferences[STATS_DUE_KEY] = millis }
    }

    /** When iOS's background refresh last did its daily work (wall clock, ms); 0 before it did. */
    suspend fun dailyDoneAt(): Long = dataStore.data.first()[DAILY_DONE_KEY] ?: 0L

    suspend fun setDailyDoneAt(millis: Long) {
        dataStore.edit { preferences -> preferences[DAILY_DONE_KEY] = millis }
    }
}

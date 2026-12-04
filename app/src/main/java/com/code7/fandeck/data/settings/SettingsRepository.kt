package com.code7.fandeck.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEmpty

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

class SettingsRepository(
    private val dataStore: DataStore<Preferences>,
) {
    companion object {
        private val THEME_MODE_KEY = stringPreferencesKey("theme_mode")
        private val DEALT_FOR_YOU_HIDDEN_KEY = booleanPreferencesKey("dealt_for_you_hidden")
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

package com.code7.fandeck.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepositoryTest {
    @get:Rule
    val tempFolder = org.junit.rules.TemporaryFolder()

    private fun createRepository(dataStore: DataStore<Preferences>): SettingsRepository = SettingsRepository(dataStore)

    private fun createDataStore(): DataStore<Preferences> =
        PreferenceDataStoreFactory.create {
            File(tempFolder.root, "settings.preferences_pb")
        }

    @Test
    fun defaultThemeModeIsSystem() =
        runTest {
            val dataStore = createDataStore()
            val repository = createRepository(dataStore)

            val mode = repository.themeMode.first()
            assertEquals(ThemeMode.SYSTEM, mode)
        }

    @Test
    fun setThemeModeDarkThenReadGivesDark() =
        runTest {
            val dataStore = createDataStore()
            val repository = createRepository(dataStore)

            repository.setThemeMode(ThemeMode.DARK)
            val mode = repository.themeMode.first()
            assertEquals(ThemeMode.DARK, mode)
        }

    @Test
    fun setThemeModeLightAfterDarkGivesLight() =
        runTest {
            val dataStore = createDataStore()
            val repository = createRepository(dataStore)

            repository.setThemeMode(ThemeMode.DARK)
            repository.setThemeMode(ThemeMode.LIGHT)
            val mode = repository.themeMode.first()
            assertEquals(ThemeMode.LIGHT, mode)
        }

    @Test
    fun storedGarbageStringReadsAsSystem() =
        runTest {
            val dataStore = createDataStore()
            val repository = createRepository(dataStore)

            // Write a garbage value directly through the DataStore
            dataStore.edit { preferences ->
                val key = stringPreferencesKey("theme_mode")
                preferences[key] = "PURPLE"
            }

            val mode = repository.themeMode.first()
            assertEquals(ThemeMode.SYSTEM, mode)
        }

    @Test
    fun dealtForYouShowsUntilHiddenAndComesBack() =
        runTest {
            val repository = createRepository(createDataStore())
            assertEquals(false, repository.dealtForYouHidden.first())
            repository.setDealtForYouHidden(true)
            assertEquals(true, repository.dealtForYouHidden.first())
            repository.setDealtForYouHidden(false)
            assertEquals(false, repository.dealtForYouHidden.first())
        }
}

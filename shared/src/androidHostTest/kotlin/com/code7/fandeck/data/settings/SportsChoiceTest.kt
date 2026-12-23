package com.code7.fandeck.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File

/** The sports choice's stored state (task 2038). */
class SportsChoiceTest {
    @get:Rule
    val tempFolder = org.junit.rules.TemporaryFolder()

    private fun dataStore(): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { File(tempFolder.root, "settings.preferences_pb") }

    private val all = Sports.ALL.toSet()

    @Test
    fun emptyStoreIsAFirstStartAndFollowsOnlySoccerUntilChosen() =
        runTest {
            val repository = SettingsRepository(dataStore())
            repository.startSports()
            assertEquals(SportsStep.PICK, repository.sportsStep.first())
            assertEquals(setOf(Sports.SOCCER), repository.followedSports.first())
        }

    @Test
    fun storeWithSettingsIsAnExistingUserWithAllSportsAndTheNotice() =
        runTest {
            val store = dataStore()
            store.edit { it[stringPreferencesKey("theme_mode")] = "DARK" }
            val repository = SettingsRepository(store)
            repository.startSports()
            assertEquals(SportsStep.NOTICE, repository.sportsStep.first())
            assertEquals(all, repository.followedSports.first())
        }

    @Test
    fun theStartIsDecidedOnceEvenWhenSettingsAreWrittenAfterIt() =
        runTest {
            val store = dataStore()
            val repository = SettingsRepository(store)
            repository.startSports()
            repository.setDeck(DeckChoice("some-pack"))
            repository.startSports()
            assertEquals(SportsStep.PICK, repository.sportsStep.first())
        }

    @Test
    fun finishingThePickerStoresTheChoice() =
        runTest {
            val repository = SettingsRepository(dataStore())
            repository.startSports()
            repository.finishSportsStep(setOf("cricket", "tennis"))
            assertEquals(SportsStep.DONE, repository.sportsStep.first())
            assertEquals(setOf("cricket", "tennis"), repository.followedSports.first())
        }

    @Test
    fun anEmptyChoiceIsIgnoredSoOneSportStaysOn() =
        runTest {
            val repository = SettingsRepository(dataStore())
            repository.setFollowedSports(setOf("tennis"))
            repository.setFollowedSports(emptySet())
            repository.setFollowedSports(setOf("curling"))
            assertEquals(setOf("tennis"), repository.followedSports.first())
        }

    @Test
    fun endingTheNoticeKeepsAllSportsOn() =
        runTest {
            val store = dataStore()
            store.edit { it[stringPreferencesKey("theme_mode")] = "DARK" }
            val repository = SettingsRepository(store)
            repository.startSports()
            repository.finishSportsStep()
            assertEquals(SportsStep.DONE, repository.sportsStep.first())
            assertEquals(all, repository.followedSports.first())
        }
}

package com.code7.fandeck.ui.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.viewModelScope
import com.code7.fandeck.data.settings.SettingsRepository
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.data.settings.SportsStep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File

/** The sports choice's rules (task 2038): one sport stays on; switching one on downloads. */
@OptIn(ExperimentalCoroutinesApi::class)
class SportsViewModelTest {
    @get:Rule
    val tempFolder = org.junit.rules.TemporaryFolder()

    private val applied = mutableListOf<Set<String>>()
    private var downloads = 0
    private val models = mutableListOf<SportsViewModel>()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() {
        // Wait for the ViewModel's work to end before Main goes: a cancelled store still comes back from
        // DataStore's thread, and without Main its exception fails whichever test runs next.
        runBlocking {
            models.forEach {
                it.viewModelScope.coroutineContext.job
                    .cancelAndJoin()
            }
        }
        Dispatchers.resetMain()
    }

    private fun viewModel(): Pair<SportsViewModel, SettingsRepository> {
        val settings =
            SettingsRepository(PreferenceDataStoreFactory.create { File(tempFolder.root, "settings.preferences_pb") })
        return SportsViewModel(settings, { applied += it }, { downloads++ }).also { models += it } to settings
    }

    /** The ViewModel stores through DataStore's own thread, so a test waits for the effect to show. */
    private suspend fun await(condition: () -> Boolean) = withTimeout(AWAIT_MS) { while (!condition()) delay(10) }

    @Test
    fun thePickerStartsWithEverySportOnAndKeepsTheLastOne() {
        val (model, _) = viewModel()
        assertEquals(Sports.ALL.toSet(), model.picked.value)
        Sports.ALL.drop(1).forEach(model::togglePicked)
        assertEquals(setOf(Sports.SOCCER), model.picked.value)
        model.togglePicked(Sports.SOCCER)
        assertEquals(setOf(Sports.SOCCER), model.picked.value)
    }

    @Test
    fun confirmingThePickerStoresTheChoiceAndDownloads() =
        runBlocking {
            val (model, settings) = viewModel()
            settings.startSports()
            model.togglePicked("tennis")
            model.confirmPicked()
            await { downloads == 1 }
            assertEquals(SportsStep.DONE, settings.sportsStep.first())
            assertEquals(Sports.ALL.toSet() - "tennis", settings.followedSports.first())
            assertEquals(listOf(Sports.ALL.toSet() - "tennis"), applied)
            assertEquals(1, downloads)
        }

    @Test
    fun theFeedbackSwitchesAreStoredAndReadBack() =
        runBlocking {
            val (model, settings) = viewModel()
            assertEquals(true, model.soundsOn.value)
            model.setSoundsOn(false)
            await { !model.soundsOn.value }
            assertEquals(false, settings.soundsOn.first())
            assertEquals(true, settings.vibrationOn.first())
            model.setVibrationOn(false)
            await { !model.vibrationOn.value }
            assertEquals(false, settings.vibrationOn.first())
        }

    @Test
    fun switchingASportOffStopsItAndOnDownloadsItsStarPack() =
        runBlocking {
            val (model, settings) = viewModel()
            model.toggleFollowed("cricket")
            await { applied.size == 1 }
            assertEquals(Sports.ALL.toSet() - "cricket", settings.followedSports.first())
            assertEquals(0, downloads)
            model.toggleFollowed("cricket")
            await { downloads == 1 }
            assertEquals(Sports.ALL.toSet(), settings.followedSports.first())
        }

    @Test
    fun theLastSportCannotBeSwitchedOff() =
        runBlocking {
            val (model, settings) = viewModel()
            settings.setFollowedSports(setOf("baseball"))
            model.toggleFollowed("baseball")
            delay(200)
            assertEquals(setOf("baseball"), settings.followedSports.first())
            assertEquals(emptyList<Set<String>>(), applied)
        }

    private companion object {
        const val AWAIT_MS = 5_000L
    }
}

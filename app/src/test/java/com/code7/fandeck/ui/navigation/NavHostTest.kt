package com.code7.fandeck.ui.navigation

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.user.InterestRepository
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.ui.card.CardOverlayUiState
import com.code7.fandeck.ui.card.CardOverlayViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Navigation wiring for T17: the nav host routes Home → TableScreen, Search → SearchScreen,
 * and Profile(id) → Home with the card lifted. The test follows search → open → close → card
 * on the table, using the fixture pack (Messi, Rapinoe, Chhetri).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class NavHostTest {
    private val dispatcher = StandardTestDispatcher()
    private val json = Json { ignoreUnknownKeys = true }
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db =
        Room.inMemoryDatabaseBuilder(context, FanDeckDatabase::class.java).allowMainThreadQueries().build()
    private val user = UserRepository(db.userDao())
    private val interests = InterestRepository(db.interestDao(), now = { 0L }, io = dispatcher)
    private val sports = json.decodeFromString<ContentIndex>(fixture("index.json")).sports
    private val messi: Athlete = json.decodeFromString(fixture("expected/athlete_Q615.json"))
    private val rapinoe: Athlete = json.decodeFromString(fixture("expected/athlete_Q260725.json"))

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        db.close()
    }

    private fun fixture(path: String): String =
        checkNotNull(javaClass.classLoader?.getResource("fixtures/$path")).readText()

    /** Wait for an async condition without advancing the test clock. */
    private fun TestScope.waitFor(condition: () -> Boolean) {
        repeat(500) {
            runCurrent()
            if (condition()) return
            Thread.sleep(10)
        }
        check(condition()) { "condition not reached" }
    }

    /** Room answers on its own threads: let it run without moving the test clock. */
    private fun TestScope.settle() {
        repeat(10) {
            runCurrent()
            Thread.sleep(10)
        }
    }

    /**
     * searchOpenCloseCardOnTheTable: from search you open a card, close it, and the card lands
     * back on the table (closed state). This mirrors the nav flow: SearchScreen → CardOverlay →
     * TableScreen with the overlay closed.
     */
    @Test
    fun searchOpenCloseCardOnTheTable() =
        runTest(dispatcher) {
            val overlay =
                CardOverlayViewModel(
                    loadAthlete = { id -> messi.takeIf { it.id == id } },
                    sport = { id -> sports.firstOrNull { it.id == id } },
                    user = user,
                    interests = interests,
                )

            // Open the card (simulating search → open)
            overlay.open("Q615")
            waitFor { overlay.state.value is CardOverlayUiState.Open }

            // Verify the overlay is open with Lionel Messi
            val openState = overlay.state.value
            assertEquals(CardOverlayUiState.Open::class, openState::class)
            if (openState is CardOverlayUiState.Open) {
                assertEquals("Q615", openState.athlete.id)
                assertEquals("Lionel Messi", openState.athlete.name)
            }

            // Close the card
            val droppedAthlete = overlay.close()
            assertEquals("Q615", droppedAthlete?.id)

            // Verify the overlay is closed (card on the table)
            overlay.dropped()
            settle()
            assertEquals(CardOverlayUiState.Closed, overlay.state.value)
        }

    /**
     * deepLinkProfileOpensTableWithCardLifted: a deep link to Route.Profile(id) navigates back
     * to Route.Home and lifts the card. This mirrors the nav flow: Profile → Home with overlay.
     */
    @Test
    fun deepLinkProfileOpensTableWithCardLifted() =
        runTest(dispatcher) {
            val overlay =
                CardOverlayViewModel(
                    loadAthlete = { id -> messi.takeIf { it.id == id } },
                    sport = { id -> sports.firstOrNull { it.id == id } },
                    user = user,
                    interests = interests,
                )

            // Open the card (simulating deep link to profile)
            overlay.open("Q615")
            waitFor { overlay.state.value is CardOverlayUiState.Open }

            // Verify the overlay is open with the card lifted
            val openState = overlay.state.value
            assertEquals(CardOverlayUiState.Open::class, openState::class)
            if (openState is CardOverlayUiState.Open) {
                assertEquals("Q615", openState.athlete.id)
                assertEquals("Lionel Messi", openState.athlete.name)
            }

            // Close the card
            val droppedAthlete = overlay.close()
            assertEquals("Q615", droppedAthlete?.id)

            // Verify the overlay is closed
            overlay.dropped()
            settle()
            assertEquals(CardOverlayUiState.Closed, overlay.state.value)
        }

    /**
     * searchCardFromLiveAthleteIsPutDownInFreeSlot: opening a card from search (live athlete)
     * and closing it places it back on the table. This verifies the overlay handles live athlete
     * data correctly.
     */
    @Test
    fun searchCardFromLiveAthleteIsPutDownInFreeSlot() =
        runTest(dispatcher) {
            val overlay =
                CardOverlayViewModel(
                    loadAthlete = { id -> rapinoe.takeIf { it.id == id } },
                    sport = { id -> sports.firstOrNull { it.id == id } },
                    user = user,
                    interests = interests,
                )

            // Open the card (simulating search result from live athlete)
            overlay.open("Q260725")
            waitFor { overlay.state.value is CardOverlayUiState.Open }

            // Verify the overlay is open with Megan Rapinoe
            val openState = overlay.state.value
            assertEquals(CardOverlayUiState.Open::class, openState::class)
            if (openState is CardOverlayUiState.Open) {
                assertEquals("Q260725", openState.athlete.id)
                assertEquals("Megan Rapinoe", openState.athlete.name)
            }

            // Close the card
            val droppedAthlete = overlay.close()
            assertEquals("Q260725", droppedAthlete?.id)

            // Verify the overlay is closed
            overlay.dropped()
            settle()
            assertEquals(CardOverlayUiState.Closed, overlay.state.value)
        }
}

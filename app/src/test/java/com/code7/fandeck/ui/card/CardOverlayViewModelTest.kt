package com.code7.fandeck.ui.card

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.data.model.AllCompetitions
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.user.InterestKind
import com.code7.fandeck.data.user.InterestRepository
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.domain.ChangeNote
import com.code7.fandeck.ui.pin.PinState
import com.code7.fandeck.ui.withClearedViewModel
import com.code7.fandeck.work.StatsChange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CardOverlayViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val json = Json { ignoreUnknownKeys = true }
    private val context = ApplicationProvider.getApplicationContext<Context>()

    // Room on the test scheduler, not its own thread pool: a pool thread would resume viewModelScope on
    // Dispatchers.Main at any time, even while tearDown resets it.
    private val db =
        Room
            .inMemoryDatabaseBuilder(context, FanDeckDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryCoroutineContext(dispatcher)
            .build()
    private val user = UserRepository(db.userDao())
    private val interests = InterestRepository(db.interestDao(), now = { 0L }, io = dispatcher)

    private val sports = json.decodeFromString<ContentIndex>(fixture("index.json")).sports
    private val messi: Athlete = json.decodeFromString(fixture("expected/athlete_Q615.json"))
    private val loads = mutableListOf<String>()

    /** What the packs hold after a new `stats.json`, and the signal that there is one. */
    private var merged: Athlete? = null
    private val newNumbers = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun fixture(path: String): String =
        checkNotNull(javaClass.classLoader?.getResource("fixtures/$path")).readText()

    private fun test(block: suspend TestScope.(CardOverlayViewModel) -> Unit) =
        runTest(dispatcher) {
            withClearedViewModel({
                CardOverlayViewModel(
                    loadAthlete = { id ->
                        loads += id
                        messi.takeIf { it.id == id }
                    },
                    sport = { id -> sports.firstOrNull { it.id == id } },
                    user = user,
                    interests = interests,
                    newNumbers = newNumbers,
                    packAthlete = { id -> merged?.takeIf { it.id == id } },
                )
            }) { block(it) }
        }

    private fun CardOverlayViewModel.open() = state.value as CardOverlayUiState.Open

    /** Like `until`, but never moves the test clock, so the dwell timer only runs when a test says so. */
    private fun TestScope.waitFor(condition: () -> Boolean) {
        runCurrent()
        check(condition()) { "condition not reached" }
    }

    /** Runs everything due now, Room included, without moving the test clock. */
    private fun TestScope.settle() = runCurrent()

    /**
     * Reads on the test scheduler without moving the clock: a suspended test body would let runTest skip
     * ahead and fire the dwell timer.
     */
    private fun <T> TestScope.now(block: suspend () -> T): T {
        val read = async { block() }
        runCurrent()
        return read.getCompleted()
    }

    private fun TestScope.opened(vm: CardOverlayViewModel): CardOverlayUiState.Open {
        waitFor { vm.state.value is CardOverlayUiState.Open }
        return vm.open()
    }

    private fun TestScope.weightIs(expected: Double?) = waitFor { sportWeight() == expected }

    private fun TestScope.sportWeight(): Double? =
        now { interests.weights.first() }
            .firstOrNull { it.kind == InterestKind.SPORT && it.key == "soccer" }
            ?.weight

    @Test
    fun `an open card takes the athlete of a new stats file and stays on its year`() =
        test { vm ->
            vm.open(messi.id)
            opened(vm)
            vm.selectYear(2009)
            waitFor { vm.open().year == 2009 }
            val changed = messi.copy(allCompetitions = AllCompetitions(goals = 1000))

            merged = changed
            newNumbers.tryEmit(Unit)

            waitFor { vm.open().athlete == changed }
            assertEquals(2009, vm.open().year)
            assertEquals(listOf(messi.id), loads)
        }

    @Test
    fun `opening a card loads it with its rail, clears its badge and records an open`() =
        test { vm ->
            user.pin(messi, notify = false)
            user.setBadge(messi.id, "+2 goals")
            vm.open(messi.id)
            waitFor {
                vm.state.value == CardOverlayUiState.Loading(messi.id) ||
                    vm.state.value is CardOverlayUiState.Open
            }

            waitFor { (vm.state.value as? CardOverlayUiState.Open)?.pin == PinState.QUIET }
            val open = vm.open()
            assertEquals(messi, open.athlete)
            assertEquals("soccer", open.sport?.id)
            assertNull(open.year)
            assertEquals(PinState.QUIET, open.pin)
            // Most recent year first (task 417), back to the birth year.
            // Most recent year first (task 417), back to the first career year (no birth row, task 427).
            assertEquals(2003, open.rows.last().year)
            assertTrue(open.rows.any { it.year == 2009 })
            waitFor {
                now { user.pins.first() }
                    .single()
                    .badge == null
            }
            weightIs(1.0)
        }

    @Test
    fun `a pinned card opens with its recorded changes marked and closing clears them`() =
        test { vm ->
            user.pin(messi, notify = true)
            user.recordChanges(messi.id, listOf(StatsChange.TeamAdded("FC Barcelona C")))
            vm.open(messi.id, fromAlert = true)

            val open = opened(vm)
            assertEquals(listOf(2003), open.marks.rowYears)
            assertEquals(listOf(ChangeNote.Team("FC Barcelona C")), open.marks.notes)
            assertTrue(open.fromAlert)
            assertEquals(1, now { user.recordedChanges(messi.id) }.size)

            vm.close()
            vm.dropped()
            waitFor { now { user.recordedChanges(messi.id) }.isEmpty() }
            vm.open(messi.id)
            assertTrue(opened(vm).marks.isEmpty)
        }

    @Test
    fun `a card opened any other way shows the marks too, without the alert flag`() =
        test { vm ->
            user.pin(messi, notify = true)
            user.recordChanges(messi.id, listOf(StatsChange.TeamAdded("FC Barcelona C")))
            vm.open(messi.id)

            val open = opened(vm)
            assertFalse(open.fromAlert)
            assertFalse(open.marks.isEmpty)
        }

    @Test
    fun `a card that is not pinned has no marks`() =
        test { vm ->
            vm.open(messi.id, fromAlert = true)

            val open = opened(vm)
            assertTrue(open.marks.isEmpty)
            assertTrue(open.fromAlert)
        }

    @Test
    fun `an alert for the card that is up shows what was recorded since it opened`() =
        test { vm ->
            user.pin(messi, notify = true)
            vm.open(messi.id)
            opened(vm)
            user.recordChanges(messi.id, listOf(StatsChange.TeamAdded("FC Barcelona C")))

            vm.alertLanded()

            waitFor { vm.open().marks.rowYears == listOf(2003) }
            assertTrue(vm.open().fromAlert)
        }

    @Test
    fun `a card open for five seconds records dwell time once`() =
        test { vm ->
            vm.open(messi.id)
            opened(vm)
            weightIs(1.0)
            advanceTimeBy(CardOverlayViewModel.DWELL_MILLIS - 1)
            settle()
            assertEquals(1.0, sportWeight())
            advanceTimeBy(2)
            weightIs(1.5)
            advanceTimeBy(CardOverlayViewModel.DWELL_MILLIS * 3)
            settle()
            assertEquals(1.5, sportWeight())
        }

    @Test
    fun `closing before five seconds records no dwell`() =
        test { vm ->
            vm.open(messi.id)
            opened(vm)
            weightIs(1.0)
            assertEquals(messi, vm.close())
            advanceTimeBy(CardOverlayViewModel.DWELL_MILLIS * 2)
            settle()
            assertEquals(1.0, sportWeight())
        }

    @Test
    fun `a year turns the card and back to today turns it back`() =
        test { vm ->
            vm.open(messi.id)
            opened(vm)
            vm.selectYear(2009)
            waitFor { vm.open().year == 2009 }
            vm.selectYear(2012)
            waitFor { vm.open().year == 2012 }
            vm.backToToday()
            waitFor { vm.open().year == null }
        }

    @Test
    fun `closing turns the card to its front, hands it to the table, and ends when it has dropped`() =
        test { vm ->
            vm.open(messi.id)
            opened(vm)
            vm.selectYear(2009)
            waitFor { vm.open().year == 2009 }

            assertSame(messi, vm.close())
            waitFor { vm.open().closing }
            assertNull(vm.open().year)
            // The card is on its way down: the rail and a second close do nothing.
            vm.selectYear(2010)
            assertNull(vm.close())
            settle()
            assertNull(vm.open().year)

            vm.dropped()
            waitFor { vm.state.value == CardOverlayUiState.Closed }
            assertNull(vm.close())
        }

    @Test
    fun `only one card is up at a time`() =
        test { vm ->
            vm.open(messi.id)
            vm.open("Q2")
            assertEquals(messi, opened(vm).athlete)
            assertEquals(listOf(messi.id), loads)
            vm.dropped() // not closing: nothing happens
            settle()
            assertEquals(messi, vm.open().athlete)
        }

    @Test
    fun `an athlete that can't be loaded shows the failure, and closes at once`() =
        test { vm ->
            vm.open("Q0")
            waitFor { vm.state.value == CardOverlayUiState.Failed("Q0") }
            assertNull(vm.close())
            waitFor { vm.state.value == CardOverlayUiState.Closed }
            assertTrue(now { interests.weights.first() }.isEmpty())
        }

    @Test
    fun `closing while the card loads cancels it`() =
        test { vm ->
            vm.open(messi.id)
            assertNull(vm.close())
            settle()
            assertEquals(CardOverlayUiState.Closed, vm.state.value)
            assertTrue(loads.isEmpty())
            assertTrue(now { interests.weights.first() }.isEmpty())
        }

    @Test
    fun `a pin steps through alerts and quiet to off, and is recorded once`() =
        test { vm ->
            vm.open(messi.id)
            assertEquals(PinState.OFF, opened(vm).pin)

            vm.pinning.tap(messi)
            waitFor { vm.open().pin == PinState.ALERTS }
            assertTrue(
                vm.pins.value
                    .single()
                    .notify,
            )
            weightIs(4.0) // open 1 + pin 3

            vm.pinning.tap(messi)
            waitFor { vm.open().pin == PinState.QUIET }
            assertFalse(
                vm.pins.value
                    .single()
                    .notify,
            )
            weightIs(4.0) // changing the alerts is not a new pin

            vm.pinning.tap(messi)
            waitFor { vm.open().pin == PinState.OFF }
            assertTrue(now { user.pins.first() }.isEmpty())
        }

    @Test
    fun `share stays hidden`() = assertFalse(CardOverlayViewModel.SHARE_ENABLED)
}

package com.code7.fandeck.ui.pin

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.user.Favorite
import com.code7.fandeck.data.user.InterestKind
import com.code7.fandeck.data.user.InterestRepository
import com.code7.fandeck.data.user.PinSnapshot
import com.code7.fandeck.data.user.TableSpot
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.domain.table.key
import com.code7.fandeck.ui.table.AlertsBlock
import com.code7.fandeck.ui.table.PinAlerts
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The pin's three states and how every control steps them: queueing, permission, Undo. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PinStepperTest {
    private val dispatcher = StandardTestDispatcher()

    // Room on the test scheduler, so nothing happens until a test runs it and no clock is moved by waiting.
    private val db =
        Room
            .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), FanDeckDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryCoroutineContext(dispatcher)
            .build()
    private val user = UserRepository(db.userDao()) { 1_000L }
    private val interests = InterestRepository(db.interestDao(), now = { 0L }, io = dispatcher)
    private val athlete = athlete("Q1")
    private val gate = FakeAlerts()

    @After
    fun tearDown() = db.close()

    private fun athlete(id: String) = Athlete(id = id, name = "Athlete $id", sport = "soccer", reviewed = false)

    private class FakeAlerts : PinAlerts {
        var permission = false
        var blocked: AlertsBlock? = null
        var requests = 0
        override val revision = 0

        override fun needsPermission() = permission

        override fun requestPermission() {
            requests++
        }

        override fun block(wanted: Boolean) = blocked

        override fun openSettings(block: AlertsBlock?) = Unit

        override fun refresh() = Unit
    }

    private fun test(block: suspend TestScope.(PinStepper) -> Unit) =
        runTest(dispatcher) {
            val stepper = PinStepper(user, interests, backgroundScope)
            stepper.alerts = gate
            block(stepper)
        }

    /** Runs what is due now. The clock stays, so a status line's two seconds only pass when a test says so. */
    private fun TestScope.settle() = runCurrent()

    private fun <T> TestScope.now(block: suspend () -> T): T {
        val read = CompletableDeferred<T>()
        backgroundScope.launch { read.complete(block()) }
        runCurrent()
        return read.getCompleted()
    }

    private fun TestScope.stateOf(
        stepper: PinStepper,
        who: Athlete = athlete,
    ) = stepper.shown.value[who.key] ?: PinState.OFF

    private fun TestScope.row(who: Athlete = athlete): Favorite? = now { db.userDao().find(who.id) }

    private fun TestScope.events(stepper: PinStepper): Channel<PinEvent> {
        val seen = Channel<PinEvent>(Channel.UNLIMITED)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { stepper.events.collect { seen.trySend(it) } }
        return seen
    }

    private fun Channel<PinEvent>.drain(): List<PinEvent> =
        buildList {
            while (true) {
                add(tryReceive().getOrNull() ?: break)
            }
        }

    @Test
    fun `the states step from off to alerts to quiet to off`() {
        assertEquals(PinState.ALERTS, PinState.OFF.next())
        assertEquals(PinState.QUIET, PinState.ALERTS.next())
        assertEquals(PinState.OFF, PinState.QUIET.next())
        assertEquals(PinState.OFF, PinState.of(null))
    }

    @Test
    fun `a tap pins with alerts, the next without, the next unpins`() =
        test { stepper ->
            stepper.tap(athlete)
            settle()
            assertEquals(PinState.ALERTS, stateOf(stepper))
            assertEquals(true, row()?.notify)

            stepper.tap(athlete)
            settle()
            assertEquals(PinState.QUIET, stateOf(stepper))
            assertEquals(false, row()?.notify)

            stepper.tap(athlete)
            settle()
            assertEquals(PinState.OFF, stateOf(stepper))
            assertNull(row())
        }

    @Test
    fun `a new pin is one interest signal, a step is not`() =
        test { stepper ->
            stepper.tap(athlete)
            stepper.tap(athlete)
            settle()
            val weights = now { interests.weights.first() }
            assertEquals(3.0, weights.single { it.kind == InterestKind.SPORT }.weight, 0.001)
        }

    @Test
    fun `fast taps are applied in order and the state shown never skips one`() =
        test { stepper ->
            val seen = mutableListOf<PinState>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                stepper.shown.map { it[athlete.key] ?: PinState.OFF }.collect { seen += it }
            }
            repeat(4) { stepper.tap(athlete) }
            settle()
            // OFF, ALERTS, QUIET, OFF, ALERTS: each state once, in order, though all four taps came at once.
            assertEquals(
                listOf(PinState.OFF, PinState.ALERTS, PinState.QUIET, PinState.OFF, PinState.ALERTS),
                seen.fold(emptyList<PinState>()) { all, next -> if (all.lastOrNull() == next) all else all + next },
            )
            assertEquals(true, row()?.notify)
        }

    @Test
    fun `the state shown is one step ahead of the saved one while a tap is saved`() =
        test { stepper ->
            stepper.tap(athlete)
            // Queued, not started: nothing yet.
            assertEquals(PinState.OFF, stateOf(stepper))
            settle()
            assertEquals(PinState.ALERTS, stateOf(stepper))
        }

    @Test
    fun `without the permission a pin is saved quiet and the system is asked once`() =
        test { stepper ->
            val events = events(stepper)
            gate.permission = true
            stepper.tap(athlete)
            settle()
            assertEquals(PinState.QUIET, stateOf(stepper))
            assertEquals(1, gate.requests)
            assertEquals(emptyList<PinEvent>(), events.drain())

            gate.permission = false
            stepper.permissionResult(true)
            settle()
            assertEquals(PinState.ALERTS, stateOf(stepper))
            assertEquals(true, row()?.notify)
            assertEquals(1, gate.requests)
        }

    @Test
    fun `a refused permission keeps the pin quiet, says so, and the next tap unpins`() =
        test { stepper ->
            val events = events(stepper)
            gate.permission = true
            stepper.tap(athlete)
            settle()
            stepper.permissionResult(false)
            settle()
            assertEquals(PinState.QUIET, stateOf(stepper))
            assertEquals(listOf<PinEvent>(PinEvent.Refused), events.drain())

            stepper.tap(athlete)
            settle()
            assertEquals(PinState.OFF, stateOf(stepper))
        }

    @Test
    fun `settings that block alerts keep the pin quiet and ask for nothing`() =
        test { stepper ->
            val events = events(stepper)
            gate.blocked = AlertsBlock.CHANNEL
            stepper.tap(athlete)
            settle()
            assertEquals(PinState.QUIET, stateOf(stepper))
            assertEquals(0, gate.requests)
            assertEquals(listOf<PinEvent>(PinEvent.Blocked(AlertsBlock.CHANNEL)), events.drain())

            stepper.tap(athlete)
            settle()
            assertEquals(PinState.OFF, stateOf(stepper))
        }

    @Test
    fun `an answer that comes after the pin was stepped on is ignored`() =
        test { stepper ->
            gate.permission = true
            stepper.tap(athlete)
            settle()
            stepper.tap(athlete) // unpinned while the dialog was up
            settle()
            stepper.permissionResult(true)
            settle()
            assertEquals(PinState.OFF, stateOf(stepper))
            assertNull(row())
        }

    @Test
    fun `stepping a pin that already has alerts needs no permission`() =
        test { stepper ->
            now { user.pin(athlete, notify = true) }
            gate.permission = true
            stepper.tap(athlete) // ALERTS -> QUIET
            settle()
            assertEquals(PinState.QUIET, stateOf(stepper))
            assertEquals(0, gate.requests)
        }

    @Test
    fun `a full table says so and the card stays off`() =
        test { stepper ->
            val events = events(stepper)
            now { repeat(UserRepository.MAX_PINS) { user.pin(athlete("Q1$it"), notify = false) } }
            stepper.tap(athlete)
            settle()
            assertEquals(PinState.OFF, stateOf(stepper))
            assertNull(row())
            assertEquals(listOf<PinEvent>(PinEvent.Full), events.drain())
            assertEquals(UserRepository.MAX_PINS, now { db.userDao().count() })
        }

    @Test
    fun `undo puts back every column of the row`() =
        test { stepper ->
            val events = events(stepper)
            now {
                user.pin(athlete, notify = false)
                user.setSlot(athlete.id, 7)
                user.setSpot(athlete.id, TableSpot(0.25f, 0.75f))
                user.setBadge(athlete.id, "+2 goals")
                user.setSnapshot(athlete.id, PinSnapshot(awardsVersion = 3))
            }
            val before = row()!!
            assertEquals(7, before.slot)
            assertEquals(0.25f, before.spotX)
            assertEquals("+2 goals", before.badge)
            assertTrue(before.snapshot != null)

            stepper.tap(athlete)
            settle()
            assertNull(row())
            val token = (events.drain().single() as PinEvent.Unpinned).token

            stepper.undo(token)
            settle()
            // The stored entity, whole: a column added later is in it without a change here.
            assertEquals(before, row())
            assertEquals(PinState.QUIET, stateOf(stepper))
        }

    @Test
    fun `undo brings back a quiet pin quiet, and only the last unpin`() =
        test { stepper ->
            val events = events(stepper)
            val other = athlete("Q2")
            now {
                user.pin(athlete, notify = false)
                user.pin(other, notify = false)
            }
            stepper.tap(athlete)
            stepper.tap(other)
            settle()
            val tokens = events.drain().map { (it as PinEvent.Unpinned).token }

            stepper.undo(tokens.first()) // an earlier unpin is no longer undoable
            settle()
            assertNull(row())
            stepper.undo(tokens.last())
            settle()
            assertEquals(false, row(other)?.notify)
            assertEquals(PinState.QUIET, stateOf(stepper, other))
        }

    @Test
    fun `undo does not run over a card pinned again, and says when the table is full`() =
        test { stepper ->
            val events = events(stepper)
            now { user.pin(athlete, notify = false) }
            stepper.tap(athlete)
            settle()
            val token = (events.drain().single() as PinEvent.Unpinned).token
            now { repeat(UserRepository.MAX_PINS) { user.pin(athlete("Q1$it"), notify = false) } }
            stepper.undo(token)
            settle()
            assertNull(row())
            assertEquals(listOf<PinEvent>(PinEvent.Full), events.drain())
        }

    @Test
    fun `the line naming the new state stays for two seconds`() =
        test { stepper ->
            stepper.tap(athlete, PinSource.HOLD)
            settle()
            val status = stepper.status.value!!
            assertEquals(PinStatus(athlete.key, PinState.ALERTS, PinSource.HOLD, status.serial), status)
            advanceTimeBy(PinStepper.STATUS_MILLIS - 1)
            assertEquals(PinState.ALERTS, stepper.status.value?.state)
            advanceTimeBy(2)
            assertNull(stepper.status.value)
        }
}

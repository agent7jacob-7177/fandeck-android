package com.code7.fandeck.work

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.PinNews
import com.code7.fandeck.data.user.PinSnapshot
import com.code7.fandeck.data.user.UserRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Delivery where the system holds the night's notification itself, as iOS does. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PinAlertsTest {
    private lateinit var db: FanDeckDatabase
    private lateinit var users: UserRepository
    private val morning = FakeMorning(holds = true)
    private val posted = mutableListOf<List<StatsChange>>()
    private var followed = Sports.ALL.toSet()

    private val notifier =
        object : PinNotifier {
            override fun post(
                pin: Pin,
                changes: List<StatsChange>,
            ) {
                posted += changes
            }

            override fun badge(changes: List<StatsChange>) = "news"
        }

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, FanDeckDatabase::class.java).allowMainThreadQueries().build()
        users = UserRepository(db.userDao())
        runBlocking {
            users.pin(Athlete(id = ID, name = "Messi", sport = Sports.SOCCER, reviewed = true), notify = true)
            users.setSnapshot(ID, PinSnapshot())
        }
    }

    @After
    fun teardown() = db.close()

    private val alerts get() = PinAlerts(users, morning, { followed }) { notifier }

    private fun goals(
        old: Int,
        new: Int,
    ) = StatsChange.TotalChanged("goals", old, new)

    /** A check finds [changes]: the snapshot is written and they are kept with the pin. */
    private var writes = 0

    private suspend fun found(vararg changes: StatsChange) {
        writes++
        users.updateSnapshot(ID, { PinNews(changes.toList(), "news") }) {
            (it ?: PinSnapshot()).copy(awardsVersion = writes + 1)
        }
    }

    private suspend fun pin() = users.pins.first().single()

    private val team = StatsChange.TeamAdded("Newell's Old Boys")

    @Test
    fun byNightTheSystemIsGivenEverythingAndAgainWhenMoreComes() =
        runBlocking {
            morning.night = true
            found(goals(1, 2))
            alerts.deliver()
            assertEquals(listOf(goals(1, 2)), morning.kept.getValue(ID))
            assertTrue(pin().pending!!.held)

            found(goals(2, 3), team)
            alerts.deliver()

            assertEquals(listOf(goals(1, 3), team), morning.kept.getValue(ID))
            assertTrue(posted.isEmpty())
        }

    @Test
    fun whatTheSystemShowedIsNotToldAgain() =
        runBlocking {
            morning.night = true
            found(goals(1, 2))
            alerts.deliver()

            morning.morningComes()
            alerts.deliver()
            assertNull(pin().pending)

            // The next night starts over.
            morning.night = true
            alerts.deliver()
            found(team)
            alerts.deliver()

            assertEquals(listOf(team), morning.kept.getValue(ID))
            assertTrue(posted.isEmpty())
        }

    @Test
    fun aClockThatLeftTheNightPostsAtOnce() =
        runBlocking {
            morning.night = true
            found(goals(1, 2))
            alerts.deliver()

            // By the new time zone it is day, though the system still holds the notification.
            morning.night = false
            alerts.deliver()

            assertEquals(listOf(listOf(goals(1, 2))), posted)
            assertNull(pin().pending)
        }

    @Test
    fun anUnpinnedPlayersHeldAlertIsTakenBack() =
        runBlocking {
            morning.night = true
            found(goals(1, 2))
            alerts.deliver()

            users.unpin(ID)
            alerts.deliver()

            assertTrue(morning.kept.isEmpty())
        }

    @Test
    fun alertsOffTakesTheHeldAlertBack() =
        runBlocking {
            morning.night = true
            found(goals(1, 2))
            alerts.deliver()

            users.pin(Athlete(id = ID, name = "Messi", sport = Sports.SOCCER, reviewed = true), notify = false)
            alerts.deliver()

            assertTrue(morning.kept.isEmpty())
            assertNull(pin().pending)
        }

    @Test
    fun anUndoneUnpinIsHeldAgain() =
        runBlocking {
            morning.night = true
            found(goals(1, 2))
            alerts.deliver()
            val row = users.takeOut(ID)!!
            alerts.deliver()

            users.restore(row)
            alerts.deliver()

            assertEquals(listOf(goals(1, 2)), morning.kept.getValue(ID))
        }

    @Test
    fun aSportSwitchedOffIsToldNothing() =
        runBlocking {
            morning.night = true
            found(goals(1, 2))
            alerts.deliver()

            followed = setOf("tennis")
            alerts.deliver()

            assertTrue(morning.kept.isEmpty())
            assertTrue(posted.isEmpty())
        }

    @Test
    fun whatArrivedSinceItWasReadIsNotMarkedAsTold() =
        runBlocking {
            found(goals(1, 2))
            val read = pin().pending!!
            found(team)

            users.alertTold(ID, read)
            users.holdAlert(ID, read)

            assertEquals(listOf(goals(1, 2), team), pin().pending!!.changes)
            assertTrue(!pin().pending!!.held)
        }

    private companion object {
        const val ID = "Q615"
    }
}

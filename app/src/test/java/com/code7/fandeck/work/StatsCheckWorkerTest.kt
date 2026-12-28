package com.code7.fandeck.work

import androidx.work.ListenableWorker
import com.code7.fandeck.data.content.packAthlete
import com.code7.fandeck.data.user.NumbersSource
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.PinNews
import com.code7.fandeck.data.user.PinSnapshot
import com.code7.fandeck.work.StatsWorld.Companion.MESSI
import com.code7.fandeck.work.StatsWorld.Companion.OTHER
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/** The near-real-time job end to end: what it tells, and what the two jobs leave of one snapshot. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StatsCheckWorkerTest {
    private lateinit var world: StatsWorld

    @Before
    fun setup() {
        world = StatsWorld()
    }

    @After
    fun teardown() = world.close()

    private fun at(time: String) {
        world.time = LocalDateTime.parse("2026-12-$time:00")
    }

    /** Messi pinned with alerts and his numbers from the file saved. */
    private fun baseline() {
        world.pin()
        world.serve(Numbers(revid = 10))
        world.check()
        assertEquals(NumbersSource.PACK, world.pinned().snapshot!!.numbersFrom)
    }

    private fun delayOfNext(name: String): Long = world.waitingJobs(name).single().initialDelayMillis

    private class Counting : PinNotifier {
        /** Runs while an alert is being posted. */
        var whilePosting: () -> Unit = {}
        val posted = mutableListOf<List<StatsChange>>()

        override fun post(
            pin: Pin,
            changes: List<StatsChange>,
        ) {
            synchronized(posted) { posted += changes }
            whilePosting()
        }

        override fun badge(changes: List<StatsChange>) = "news"
    }

    // ── The first check after the app update ──

    @Test
    fun theFirstCheckAfterTheUpdateIsSilentAndARiseAlertsExactlyOnce() {
        world.pin()
        world.pin(OTHER)
        // Today's snapshots, from Wikidata, as an installed app has them.
        world.daily()
        assertEquals(NumbersSource.WIKIDATA, world.pinned().snapshot!!.numbersFrom)
        assertTrue(
            world
                .pinned()
                .snapshot!!
                .teams
                .isNotEmpty(),
        )

        world.serve(Numbers(revid = 10))
        world.check()

        assertTrue(world.alerts().isEmpty())
        assertNull(world.pinned().badge)
        assertNull(world.pinned(OTHER).badge)
        assertEquals(NumbersSource.PACK, world.pinned().snapshot!!.numbersFrom)

        world.serve(Numbers(revid = 11, goals = 101, apps = 201))
        world.check()
        world.check()
        world.daily()

        assertEquals(
            listOf("Lionel Messi has new numbers" to "201 appearances (+1)\n101 goals (+1)"),
            world.alerts(),
        )
        assertEquals("+1 goals", world.pinned().badge)
        assertNull(world.pinned(OTHER).badge)
        assertNull(world.pinned().pending)
    }

    // ── Nothing to compare with ──

    @Test
    fun aMissingBrokenOrUnknownFileChangesNothingAndTheNextRunIsBooked() {
        baseline()
        val snapshot = world.pinned().snapshot
        val card = world.card()
        val unknown = world.file(Numbers(revid = 20, goals = 150)).replace("\"v\":1", "\"v\":2")
        val answers =
            listOf(
                Answer("not found", HttpStatusCode.NotFound),
                Answer("{\"v\":1,\"teams\""),
                Answer(unknown),
            )

        for (answer in answers) {
            world.workManager
                .cancelUniqueWork(StatsCheckSchedule.WORK_NAME)
                .result
                .get()
            world.answer = answer

            assertEquals(ListenableWorker.Result.success(), world.check())

            assertTrue(world.alerts().isEmpty())
            assertNull(world.pinned().badge)
            assertEquals(snapshot, world.pinned().snapshot)
            assertEquals(card, world.card())
            assertEquals(1, world.waitingJobs(StatsCheckSchedule.WORK_NAME).size)
        }
    }

    @Test
    fun aPackPlayerNeverGoesBackToWikidataNumbers() {
        baseline()
        val numbers = world.pinned().snapshot!!.teams
        world.answer = Answer(world.file(Numbers(revid = 20)).replace("\"v\":1", "\"v\":2"))
        world.check()
        // The stored file is gone too.
        world.loseStoredFile()
        world.restart()

        world.daily()

        assertEquals(numbers, world.pinned().snapshot!!.teams)
        assertEquals(NumbersSource.PACK, world.pinned().snapshot!!.numbersFrom)
        assertTrue(
            world
                .pinned()
                .snapshot!!
                .awards
                .isNotEmpty(),
        )
        assertTrue(world.alerts().isEmpty())
    }

    // ── Two jobs, one snapshot ──

    /** [beforeNumbers] and [beforeDaily] run when that job asks for its notifier, as it does before writing. */
    private fun bothJobs(
        notifier: Counting = Counting(),
        posts: IntRange = 2..2,
        beforeNumbers: suspend () -> Unit = {},
        beforeDaily: suspend () -> Unit = {},
        run: (numbers: suspend () -> Unit, daily: suspend () -> Unit) -> Unit,
    ) {
        baseline()
        world.daily()
        val saved = world.pinned().snapshot!!
        assertTrue(saved.awards.size > 1)
        // One award and one goal that are new to the snapshot.
        runBlocking {
            world.container.userRepository.setSnapshot(MESSI, saved.copy(awards = saved.awards.drop(1)))
        }
        world.serve(Numbers(revid = 11, goals = 101, apps = 201))
        val morning = AndroidMorningAlerts(world.clock) {}
        val check =
            world.container.numbersCheck(morning, world.clock::millis) {
                beforeNumbers()
                notifier
            }
        val daily =
            PinnedStatsCheck(
                world.container.userRepository,
                world.container.wikidataApi,
                {
                    world.container.contentRepository.index.value!!
                        .sports
                },
                {
                    beforeDaily()
                    notifier
                },
                morning,
                world.container.contentRepository::packAthlete,
                statsFile = { world.container.contentRepository.stats.value },
            )

        run({ check.run() }, { daily.run() })

        assertTrue("${notifier.posted.size} alerts", notifier.posted.size in posts)
        val told = notifier.posted.flatten()
        assertEquals(1, told.count { it is StatsChange.AwardAdded })
        assertEquals(
            listOf("appearances", "goals"),
            told.filterIsInstance<StatsChange.TotalChanged>().map { it.key },
        )
        assertEquals(3, told.size)
        val after = world.pinned().snapshot!!
        assertEquals(saved.awards, after.awards)
        assertEquals(101, after.teams.single().stats["goals"])
        assertEquals(NumbersSource.PACK, after.numbersFrom)
        assertNull(world.pinned().pending)
    }

    @Test
    fun theNumbersCheckThenTheDailyCheck() =
        bothJobs { numbers, daily ->
            runBlocking {
                numbers()
                daily()
                numbers()
                daily()
            }
        }

    @Test
    fun theDailyCheckThenTheNumbersCheck() =
        bothJobs { numbers, daily ->
            runBlocking {
                daily()
                numbers()
                daily()
                numbers()
            }
        }

    @Test
    fun bothChecksAtTheSameTime() =
        // One alert when both wrote before either told, else two; every change is told once either way.
        bothJobs(posts = 1..2) { numbers, daily ->
            runBlocking(Dispatchers.IO) {
                List(8) { listOf(launch { numbers() }, launch { daily() }) }.flatten().joinAll()
            }
        }

    @Test
    fun anAwardFoundWhileTheNumbersAreToldDoesNotTellThemAgain() =
        foundWhileTelling(numbersFirst = true) { it.awards.size > 1 }

    @Test
    fun numbersFoundWhileAnAwardIsToldDoNotTellItAgain() =
        foundWhileTelling(numbersFirst = false) { it.teams.single().stats["goals"] == 101 }

    /**
     * One job is about to write when the other posts its alert. The post lasts until that write has landed,
     * or for two seconds when the write has to wait for the post to be over.
     */
    private fun foundWhileTelling(
        numbersFirst: Boolean,
        written: (PinSnapshot) -> Boolean,
    ) {
        val notifier = Counting()
        val aboutToWrite = CompletableDeferred<Unit>()
        val posting = CompletableDeferred<Unit>()
        val waitForThePost: suspend () -> Unit = {
            aboutToWrite.complete(Unit)
            posting.await()
        }
        bothJobs(
            notifier = notifier,
            beforeNumbers = if (numbersFirst) ({}) else waitForThePost,
            beforeDaily = if (numbersFirst) waitForThePost else ({}),
        ) { numbers, daily ->
            notifier.whilePosting = {
                if (posting.complete(Unit)) {
                    runBlocking {
                        withTimeoutOrNull(2.seconds) {
                            world.container.userRepository.pins
                                .first { pins -> written(pins.single().snapshot!!) }
                        }
                    }
                }
            }
            runBlocking(Dispatchers.IO) {
                val second = launch { if (numbersFirst) daily() else numbers() }
                aboutToWrite.await()
                if (numbersFirst) numbers() else daily()
                second.join()
            }
        }
    }

    // ── Quiet hours ──

    @Test
    fun theNightStartsAtTenAndEndsAtEight() {
        val times = mapOf("26T21:59" to false, "26T22:00" to true, "27T07:59" to true, "27T08:00" to false)
        at("26T12:00")
        baseline()
        var goals = 100
        for ((time, night) in times) {
            at(time)
            world.dismissAlerts()
            goals++
            world.serve(Numbers(revid = goals.toLong(), goals = goals))

            world.check()

            // By night the card has it and nothing sounds; by day the alert is there at once.
            assertEquals(time, "+1 goals", world.pinned().badge)
            assertEquals(time, if (night) 0 else 1, world.alerts().size)
            assertEquals(time, night, world.pinned().pending != null)
        }
    }

    @Test
    fun twoChangesInOneNightAreOneAlertAtEightThatNamesBoth() {
        baseline()

        at("26T23:00")
        world.serve(Numbers(revid = 11, goals = 101, apps = 201))
        world.check()

        assertTrue(world.alerts().isEmpty())
        assertEquals("+1 goals", world.pinned().badge)
        assertEquals(
            101,
            world
                .pinned()
                .snapshot!!
                .teams
                .single()
                .stats["goals"],
        )
        assertEquals(9.hours.inWholeMilliseconds, delayOfNext(StatsCheckSchedule.MORNING_WORK_NAME))

        at("27T03:00")
        world.serve(Numbers(revid = 12, goals = 101, apps = 201, newClub = "Newell's Old Boys"))
        world.check()

        assertTrue(world.alerts().isEmpty())
        assertEquals(5.hours.inWholeMilliseconds, delayOfNext(StatsCheckSchedule.MORNING_WORK_NAME))

        // The process is killed in the night.
        world.restart()
        at("27T08:00")
        world.morning()

        val (title, text) = world.alerts().single()
        assertEquals("Lionel Messi has new numbers", title)
        assertEquals("201 appearances (+1)\n101 goals (+1)\nNew team: Newell's Old Boys", text)
        assertNull(world.pinned().pending)

        world.dismissAlerts()
        world.morning()
        world.check()
        assertTrue(world.alerts().isEmpty())
    }

    @Test
    fun aPlayerUnpinnedOrWithAlertsOffInTheNightGetsNoAlert() {
        for (switchOff in listOf({ world.unpin() }, { world.pin(notify = false) })) {
            at("26T12:00")
            baseline()
            at("26T23:00")
            world.serve(Numbers(revid = 11, goals = 101))
            world.check()
            assertNotNull(world.pinned().pending)

            switchOff()
            at("27T08:00")
            world.morning()

            assertTrue(world.alerts().isEmpty())
            world.unpin()
        }
    }

    @Test
    fun alertsSwitchedOffAndOnAgainInTheNightBringNoOldAlert() {
        baseline()
        at("26T23:00")
        world.serve(Numbers(revid = 11, goals = 101))
        world.check()

        world.pin(notify = false)
        world.pin(notify = true)
        at("27T08:00")
        world.morning()

        assertTrue(world.alerts().isEmpty())
    }

    @Test
    fun anUndoneUnpinKeepsTheNightsAlert() {
        baseline()
        at("26T23:00")
        world.serve(Numbers(revid = 11, goals = 101))
        world.check()

        runBlocking {
            val row = world.container.userRepository.takeOut(MESSI)!!
            world.container.userRepository.restore(row)
        }
        at("27T08:00")
        world.morning()

        assertEquals(1, world.alerts().size)
    }

    @Test
    fun aTimeZoneChangeBooksTheNextEightInsteadOfLosingTheAlert() {
        baseline()
        at("26T23:00")
        world.serve(Numbers(revid = 11, goals = 101))
        world.check()

        // The job comes due at 08:00 UTC; the phone is now where it is only 02:00.
        at("27T02:00")
        world.zone = ZoneId.of("America/Chicago")
        // The booked job is the one that runs now.
        world.workManager
            .cancelUniqueWork(StatsCheckSchedule.MORNING_WORK_NAME)
            .result
            .get()
        world.morning()

        assertTrue(world.alerts().isEmpty())
        assertNotNull(world.pinned().pending)
        assertEquals(6.hours.inWholeMilliseconds, delayOfNext(StatsCheckSchedule.MORNING_WORK_NAME))

        at("27T08:00")
        world.morning()
        assertEquals(1, world.alerts().size)
    }

    @Test
    fun anEightOClockJobThatRunsTooEarlyBooksOneJobForAllThePins() {
        world.pin(OTHER)
        baseline()
        world.daily()
        for (id in listOf(MESSI, OTHER)) {
            val news = PinNews(listOf(StatsChange.TotalChanged("goals", 1, 2)), "+1 goals")
            runBlocking {
                world.container.userRepository.updateSnapshot(id, { news }) { it!!.copy(awardsVersion = 0) }
            }
        }
        at("27T02:00")
        world.workManager
            .cancelUniqueWork(StatsCheckSchedule.MORNING_WORK_NAME)
            .result
            .get()

        world.morning()

        assertEquals(1, world.waitingJobs(StatsCheckSchedule.MORNING_WORK_NAME).size)
        at("27T08:00")
        world.morning()
        assertEquals(2, world.alerts().size)
    }

    @Test
    fun anAlertThatWaitsIsToldWhenTheAppRunsByDay() {
        baseline()
        at("26T23:00")
        world.serve(Numbers(revid = 11, goals = 101))
        world.check()

        // The 08:00 job never ran; the app is opened at 09:00 (a clock or zone change can do that).
        at("27T09:00")
        world.restart()
        runBlocking { world.numbersCheck().onOpen(flowOf(true)) }

        assertEquals(1, world.alerts().size)
    }

    @Test
    fun theNightAlsoQuietsTheDailyCheck() {
        world.pin()
        world.daily()
        val saved = world.pinned().snapshot!!
        runBlocking { world.container.userRepository.setSnapshot(MESSI, saved.copy(awards = saved.awards.drop(1))) }

        at("26T23:00")
        world.daily()

        assertTrue(world.alerts().isEmpty())
        at("27T08:00")
        world.morning()
        assertEquals(1, world.alerts().size)
    }
}

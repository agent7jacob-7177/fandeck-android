package com.code7.fandeck.work

import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.testing.TestListenableWorkerBuilder
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.work.StatsWorld.Companion.LIVE
import com.code7.fandeck.work.StatsWorld.Companion.MESSI
import com.code7.fandeck.work.StatsWorld.Companion.TENNIS
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** When the near-real-time job is there, how its chain goes on, and when the app's opening asks. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StatsCheckScheduleTest {
    private lateinit var world: StatsWorld

    @Before
    fun setup() {
        world = StatsWorld()
    }

    @After
    fun teardown() = world.close()

    private val name = StatsCheckSchedule.WORK_NAME

    /** What the app's start does with the pins as they are now. */
    private fun follow() =
        runBlocking {
            StatsCheckSchedule.follow(world.numbersCheck().wanted.take(1), world.workManager)
        }

    private fun book(
        after: kotlin.time.Duration,
        running: UUID = UUID.randomUUID(),
    ) = runBlocking { StatsCheckSchedule.bookNext(world.workManager, running, after) }

    // ── When the job is there ──

    @Test
    fun aSoccerPackPlayerWithAlertsHasTheJob() {
        world.pin()
        follow()

        val job = world.waitingJobs(name).single()
        assertEquals(NetworkType.CONNECTED, job.constraints.requiredNetworkType)
        // A random start within the shortest interval.
        assertTrue(job.initialDelayMillis in 0 until 2.hours.inWholeMilliseconds)
        assertEquals(null, job.periodicityInfo)
    }

    @Test
    fun noJobForATennisPlayerASearchedOneOrAlertsOff() {
        world.pin(TENNIS, sport = "tennis")
        world.pin(LIVE)
        world.pin(MESSI, notify = false)

        follow()

        assertTrue(world.jobs(name).isEmpty())
    }

    @Test
    fun noJobWhileSoccerIsSwitchedOff() =
        runBlocking {
            world.pin()
            world.container.settingsRepository.setFollowedSports(setOf("tennis"))
            world.container.contentRepository.followed
                .first { it == setOf("tennis") }

            follow()

            assertTrue(world.jobs(name).isEmpty())
        }

    @Test
    fun theJobGoesWhenTheAlertIsSwitchedOff() {
        world.pin()
        follow()
        world.pin(notify = false)
        follow()

        assertEquals(WorkInfo.State.CANCELLED, world.jobs(name).single().state)
    }

    @Test
    fun appStartsKeepAWaitingJobAndReplaceAnEndedOne() {
        world.pin()
        follow()
        val first = world.waitingJobs(name).single()
        follow()
        assertEquals(first.id, world.waitingJobs(name).single().id)

        // A chain that ended for whatever reason starts again with the app's process.
        world.workManager
            .cancelWorkById(first.id)
            .result
            .get()
        follow()

        assertTrue(world.waitingJobs(name).single().id != first.id)
    }

    // ── The chain ──

    @Test
    fun aRunBooksTheNextOneAfterTheFilesMaxAge() {
        world.pin()
        world.serve(Numbers(revid = 10))

        world.check()

        assertEquals(4.hours.inWholeMilliseconds, world.waitingJobs(name).single().initialDelayMillis)
    }

    @Test
    fun aFailedRequestBooksTheNextRunAfterTheShortestInterval() {
        world.pin()

        assertEquals(ListenableWorker.Result.success(), world.check())

        assertEquals(2.hours.inWholeMilliseconds, world.waitingJobs(name).single().initialDelayMillis)
    }

    @Test
    fun aRunThatThrowsStillSucceedsAndBooksTheNext() {
        world.pin()
        world.serve(Numbers(revid = 10))
        // The notifier fails in the middle of the check.
        val morning = AndroidMorningAlerts(world.clock) {}
        val broken = world.container.numbersCheck(morning, world.clock::millis) { error("no texts") }
        val worker =
            TestListenableWorkerBuilder<StatsCheckWorker>(world.app)
                .setWorkerFactory(factoryOf { context, params -> StatsCheckWorker(context, params, broken) })
                .build()

        assertEquals(ListenableWorker.Result.success(), runBlocking { worker.doWork() })

        assertEquals(1, world.waitingJobs(name).size)
    }

    @Test
    fun aRunThatIsRepeatedBooksNoSecondJob() {
        world.pin()
        book(3.hours)
        book(5.hours)

        assertEquals(3.hours.inWholeMilliseconds, world.waitingJobs(name).single().initialDelayMillis)
    }

    @Test
    fun theNextRunIsAppendedBehindTheRunningOne() {
        val running =
            OneTimeWorkRequestBuilder<StatsCheckWorker>()
                .setInitialDelay(1, java.util.concurrent.TimeUnit.HOURS)
                .build()
        world.workManager
            .enqueueUniqueWork(name, ExistingWorkPolicy.KEEP, running)
            .result
            .get()

        book(3.hours, running.id)

        val jobs = world.waitingJobs(name)
        assertEquals(2, jobs.size)
        assertEquals(WorkInfo.State.BLOCKED, jobs.single { it.id != running.id }.state)
    }

    @Test
    fun aRunThatIsNoLongerWantedBooksNothing() {
        world.pin(notify = false)

        world.check()

        assertTrue(world.jobs(name).isEmpty())
        assertEquals(0, world.statsRequests)
    }

    // ── On opening the app ──

    private fun open() = runBlocking { world.numbersCheck().onOpen(flowOf(true)) }

    @Test
    fun openingAsksOncePerMaxAgeAlsoWithoutPins() {
        world.serve(Numbers(revid = 10))

        open()
        open()
        assertEquals(1, world.statsRequests)

        world.time = world.time.plusHours(3)
        open()
        assertEquals(1, world.statsRequests)

        world.time = world.time.plusHours(1)
        open()
        assertEquals(2, world.statsRequests)
    }

    @Test
    fun aClockSetBackDoesNotStopTheAsking() {
        world.serve(Numbers(revid = 10))
        open()

        world.time = world.time.minusDays(30)
        open()

        assertEquals(2, world.statsRequests)
    }

    @Test
    fun theJobsRequestCountsForTheNextOpening() {
        world.pin()
        world.serve(Numbers(revid = 10))
        world.check()

        world.time = world.time.plusMinutes(30.minutes.inWholeMinutes)
        open()

        assertEquals(1, world.statsRequests)
    }

    private fun factoryOf(create: (android.content.Context, androidx.work.WorkerParameters) -> ListenableWorker) =
        object : androidx.work.WorkerFactory() {
            override fun createWorker(
                appContext: android.content.Context,
                workerClassName: String,
                workerParameters: androidx.work.WorkerParameters,
            ) = create(appContext, workerParameters)
        }
}

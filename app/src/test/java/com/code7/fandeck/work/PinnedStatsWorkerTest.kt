package com.code7.fandeck.work

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.CareerStats
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.PinSnapshot
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.data.wikidata.WikidataApi
import com.code7.fandeck.data.wikidata.WikimediaClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PinnedStatsWorkerTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val json = Json { ignoreUnknownKeys = true }
    private val sports: List<SportConfig> =
        json.decodeFromString(ContentIndex.serializer(), fixture("index.json")).sports
    private val notifications = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val requests = mutableListOf<String>()
    private var status = HttpStatusCode.OK
    private lateinit var db: FanDeckDatabase
    private lateinit var users: UserRepository

    @Before
    fun setup() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        db = Room.inMemoryDatabaseBuilder(app, FanDeckDatabase::class.java).allowMainThreadQueries().build()
        users = UserRepository(db.userDao())
    }

    @After
    fun teardown() = db.close()

    private fun fixture(name: String): String = javaClass.getResource("/fixtures/$name")!!.readText()

    private fun run(packAthlete: (String) -> Athlete? = { null }): ListenableWorker.Result {
        val engine =
            MockEngine { request ->
                val props = request.url.parameters["props"].orEmpty()
                requests += props
                val kind = if (props == "labels") "labels" else "entity"
                respond(fixture("wikidata/${kind}_Q615.json"), status)
            }
        val deps =
            PinnedStatsDeps(
                users,
                WikidataApi(WikimediaClient(engine, "1.0", Dispatchers.IO), json),
                packAthlete,
                // By day, whenever the tests run: an alert at night waits for 08:00.
                clock = LocalClock(now = { Instant.parse("2026-12-26T12:00:00Z") }, zone = { ZoneOffset.UTC }),
            ) { sports }
        val factory =
            object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters,
                ) = PinnedStatsWorker(appContext, workerParameters, deps)
            }
        val worker = TestListenableWorkerBuilder<PinnedStatsWorker>(app).setWorkerFactory(factory).build()
        return runBlocking { worker.doWork() }
    }

    private fun pinMessi(notify: Boolean = true) =
        runBlocking {
            users.pin(Athlete(id = "Q615", name = "Lionel Messi", sport = "soccer", reviewed = false), notify)
        }

    private fun pin(): Pin = runBlocking { users.pins.first().single() }

    /** Rewinds the saved snapshot to before Barcelona's last match and two goals. */
    private fun rewind() =
        runBlocking {
            val saved = pin().snapshot!!
            val teams =
                saved.teams.map { spell ->
                    if (spell.teamName != "FC Barcelona") {
                        spell
                    } else {
                        spell.copy(stats = mapOf("appearances" to 519, "goals" to 472))
                    }
                }
            users.setSnapshot("Q615", PinSnapshot(teams, saved.awards))
        }

    @Test
    fun firstRunOnlySavesTheSnapshot() {
        pinMessi()
        assertEquals(ListenableWorker.Result.success(), run())
        assertNotNull(pin().snapshot)
        assertNull(pin().badge)
        assertEquals(0, shadowOf(notifications).size())
        assertEquals(1, requests.count { it != "labels" })
    }

    @Test
    fun theSnapshotTakesCareerStatsFromThePack() {
        pinMessi()
        val stats = listOf(CareerStats("Test", mapOf("runs" to "9230")))
        run { id -> Athlete(id = id, name = "Pack", sport = "cricket", reviewed = true, careerStats = stats) }
        assertEquals(stats, pin().snapshot!!.careerStats)
    }

    @Test
    fun aChangePostsExactlyOneNotificationAndSetsTheBadge() {
        pinMessi()
        run()
        val current = pin().snapshot
        rewind()

        run()
        run()

        assertEquals(1, shadowOf(notifications).size())
        val posted = shadowOf(notifications).allNotifications.single()
        assertEquals("Lionel Messi has new numbers", posted.extras.getString(Notification.EXTRA_TITLE) ?: "")
        assertEquals(
            "FC Barcelona: 520 appearances (+1), 474 goals (+2)",
            posted.extras.getCharSequence(Notification.EXTRA_TEXT).toString(),
        )
        assertEquals(listOf("Open card", "Unpin"), posted.actions.map { it.title.toString() })
        assertEquals(PinnedNotifier.CHANNEL_ID, posted.channelId)
        assertEquals("+2 goals", pin().badge)
        assertEquals(current, pin().snapshot)
    }

    @Test
    fun withoutPermissionTheBadgeIsStillSet() {
        pinMessi()
        run()
        rewind()
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        run()

        assertEquals(0, shadowOf(notifications).size())
        assertEquals("+2 goals", pin().badge)
    }

    @Test
    fun aFailedRequestRetriesAndKeepsTheSnapshot() {
        pinMessi()
        status = HttpStatusCode.InternalServerError
        assertEquals(ListenableWorker.Result.retry(), run())
        assertNull(pin().snapshot)
    }

    @Test
    fun pinsWithoutAlertsAreNotFetched() {
        pinMessi(notify = false)
        assertEquals(ListenableWorker.Result.success(), run())
        assertEquals(emptyList<String>(), requests)
    }
}

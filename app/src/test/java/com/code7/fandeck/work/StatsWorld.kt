package com.code7.fandeck.work

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import coil3.ImageLoader
import com.code7.fandeck.AppContainer
import com.code7.fandeck.AppPlatform
import com.code7.fandeck.data.content.ContentSource
import com.code7.fandeck.data.content.packAthlete
import com.code7.fandeck.data.model.AllCompetitions
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.model.Pack
import com.code7.fandeck.data.model.PackRef
import com.code7.fandeck.data.model.PartialDate
import com.code7.fandeck.data.model.TeamKind
import com.code7.fandeck.data.model.TeamSpell
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.data.stats.StatsEntry
import com.code7.fandeck.data.stats.StatsFile
import com.code7.fandeck.data.stats.StatsSpell
import com.code7.fandeck.data.user.FanDeckDatabase
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.domain.table.WindowDp
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.io.IOException
import kotlinx.io.files.Path
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.nio.file.Files
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.random.Random

/** Messi's numbers as a `stats.json` of these tests carries them. */
data class Numbers(
    val revid: Long,
    val goals: Int = 100,
    val apps: Int = 200,
    /** A second, running club spell: a transfer. */
    val newClub: String? = null,
)

/** What the website answers for `stats.json`. */
data class Answer(
    val body: String,
    val status: HttpStatusCode = HttpStatusCode.OK,
)

/**
 * The app as installed, for the near-real-time check: the real [AppContainer], database, settings and
 * WorkManager (test mode) and the real workers. Only the network, the packs and the clock are made up.
 */
class StatsWorld {
    val app: Application = ApplicationProvider.getApplicationContext()
    private val directory = Files.createTempDirectory("stats-world").toFile()
    private val dbName = "stats-world-${Random.nextInt()}.db"
    private val settings: DataStore<Preferences> =
        PreferenceDataStoreFactory.create { File(directory, "settings.preferences_pb") }
    private val notifications = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    /** What `stats.json` answers now; 404 until the test serves a file. */
    var answer = Answer("not found", HttpStatusCode.NotFound)
    var statsRequests = 0
        private set

    var time: LocalDateTime = LocalDateTime.parse("2026-12-26T12:00:00")
    var zone: ZoneId = ZoneOffset.UTC
    val clock = LocalClock(now = { time.atZone(zone).toInstant() }, zone = { zone })

    private var db: FanDeckDatabase? = null
    lateinit var container: AppContainer
        private set
    val workManager: WorkManager

    init {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        workManager = WorkManager.getInstance(app)
        start()
        runBlocking { container.settingsRepository.finishSportsStep(Sports.ALL.toSet()) }
    }

    /** A new process over the same files: what was only in memory is gone. */
    fun restart() {
        db?.close()
        start()
    }

    fun close() {
        db?.close()
        app.deleteDatabase(dbName)
        directory.deleteRecursively()
    }

    /** Removes the stored `stats.json`, as if it had never come. */
    fun loseStoredFile() {
        require(File(directory, "content/stats.cache").delete())
    }

    private fun start() {
        container = AppContainer(Platform())
        runBlocking { container.start() }
    }

    fun serve(vararg numbers: Numbers) {
        answer = Answer(file(numbers.single()))
    }

    fun file(numbers: Numbers): String {
        val spells =
            buildList {
                add(
                    StatsSpell(
                        teamId = OLD_CLUB,
                        start = PartialDate("2021"),
                        end = numbers.newClub?.let { PartialDate("2026") },
                        appearances = numbers.apps,
                        goals = numbers.goals,
                    ),
                )
                numbers.newClub?.let { add(StatsSpell(teamId = NEW_CLUB, start = PartialDate("2026"))) }
            }
        val names = mapOf(OLD_CLUB to "Inter Miami CF", NEW_CLUB to numbers.newClub.orEmpty())
        val block: AllCompetitions? = null
        val players = mapOf(MESSI to StatsEntry(numbers.revid, spells, block), OTHER to StatsEntry())
        return container.json.encodeToString(StatsFile.serializer(), StatsFile(StatsFile.VERSION, names, players))
    }

    fun pin(
        id: String = MESSI,
        sport: String = Sports.SOCCER,
        notify: Boolean = true,
    ) = runBlocking {
        container.userRepository.pin(
            Athlete(id = id, name = names.getValue(id), sport = sport, reviewed = true),
            notify,
        )
    }

    fun unpin(id: String = MESSI) = runBlocking { container.userRepository.unpin(id) }

    fun pinned(id: String = MESSI): Pin =
        runBlocking {
            container.userRepository.pins.first().single {
                it.athleteId ==
                    id
            }
        }

    /** The pack athlete as every screen reads it: with the file's numbers when those are newer. */
    fun card(id: String = MESSI): Athlete = container.contentRepository.packAthlete(id)!!

    /** One run of the near-real-time job. */
    fun check(): ListenableWorker.Result =
        work<StatsCheckWorker> { context, params -> StatsCheckWorker(context, params, numbersCheck()) }

    /** The one-off 08:00 job. */
    fun morning(): ListenableWorker.Result =
        work<MorningAlertsWorker> { context, params -> MorningAlertsWorker(context, params, container, clock) }

    /** The daily job that was there before. */
    fun daily(): ListenableWorker.Result =
        work<PinnedStatsWorker> { context, params ->
            val deps =
                PinnedStatsDeps(
                    container.userRepository,
                    container.wikidataApi,
                    container.contentRepository::packAthlete,
                    { container.settingsRepository.followedSports.first() },
                    { container.contentRepository.stats.value },
                    clock,
                ) {
                    container.contentRepository.index.value!!
                        .sports
                }
            PinnedStatsWorker(context, params, deps)
        }

    fun numbersCheck(): NumbersCheck = androidNumbersCheck(app, container, clock)

    private inline fun <reified W : CoroutineWorker> work(
        crossinline create: (Context, WorkerParameters) -> W,
    ): ListenableWorker.Result {
        val factory =
            object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters,
                ): ListenableWorker = create(appContext, workerParameters)
            }
        val worker = TestListenableWorkerBuilder<W>(app).setWorkerFactory(factory).build()
        return runBlocking { worker.doWork() }
    }

    /** The notifications on screen, one per athlete, as title and text. */
    fun alerts(): List<Pair<String, String>> =
        shadowOf(notifications).allNotifications.map {
            it.extras.getString(Notification.EXTRA_TITLE).orEmpty() to
                it.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        }

    fun dismissAlerts() = notifications.cancelAll()

    fun jobs(name: String): List<WorkInfo> = workManager.getWorkInfosForUniqueWork(name).get()

    fun waitingJobs(name: String): List<WorkInfo> = jobs(name).filter { !it.state.isFinished }

    private fun fixture(name: String): String = javaClass.getResource("/fixtures/$name")!!.readText()

    private inner class Platform : AppPlatform {
        override val contentCacheDir = Path(File(directory, "content").path)

        override fun bundledContent() =
            ContentSource { path ->
                val json = container.json
                when (path) {
                    "index.json" -> {
                        val sports = json.decodeFromString(ContentIndex.serializer(), fixture("index.json")).sports
                        val packs = listOf(PackRef(Sports.SOCCER, 1, 2, "soccer/pack.json"))
                        json.encodeToString(ContentIndex.serializer(), ContentIndex(sports = sports, packs = packs))
                    }

                    "soccer/pack.json" -> {
                        val athletes = listOf(packPlayer(MESSI), packPlayer(OTHER))
                        val pack = Pack(packVersion = 1, sport = Sports.SOCCER, athletes = athletes)
                        json.encodeToString(Pack.serializer(), pack)
                    }

                    else -> {
                        throw IOException("not bundled: $path")
                    }
                }
            }

        private fun packPlayer(id: String) =
            Athlete(
                id = id,
                name = names.getValue(id),
                sport = Sports.SOCCER,
                reviewed = true,
                teams =
                    listOf(
                        TeamSpell(
                            teamId = OLD_CLUB,
                            teamName = "Inter Miami CF",
                            kind = TeamKind.CLUB,
                            start = PartialDate("2021"),
                            stats = mapOf("appearances" to 190, "goals" to 90),
                        ),
                    ),
            )

        override fun database(): FanDeckDatabase =
            Room
                .databaseBuilder(app, FanDeckDatabase::class.java, dbName)
                .allowMainThreadQueries()
                .build()
                .also { db = it }

        override fun settingsDataStore() = settings

        override fun versionName() = "1.0"

        override fun imageLoader(userAgent: String): ImageLoader = error("no photos here")

        override fun online(): Flow<Boolean> = flowOf(true)

        override fun window() = WindowDp(411, 891, 411, 1f)

        override fun httpEngine(): HttpClientEngine =
            MockEngine { request ->
                if (request.url.encodedPath.endsWith("stats.json")) {
                    statsRequests++
                    val cache = headersOf(HttpHeaders.CacheControl, "public, max-age=14400")
                    respond(answer.body, answer.status, cache)
                } else {
                    // Wikidata: the daily check's answers for Messi.
                    val labels = request.url.parameters["props"] == "labels"
                    respond(fixture("wikidata/${if (labels) "labels" else "entity"}_$MESSI.json"))
                }
            }
    }

    companion object {
        const val MESSI = "Q615"
        const val OTHER = "Q11571"
        const val TENNIS = "Q85518537"
        const val LIVE = "Q999999"
        const val OLD_CLUB = "Q1"
        const val NEW_CLUB = "Q2"
        val names =
            mapOf(
                MESSI to "Lionel Messi",
                OTHER to "Cristiano Ronaldo",
                TENNIS to "Carlos Alcaraz",
                LIVE to "Someone Searched",
            )
    }
}

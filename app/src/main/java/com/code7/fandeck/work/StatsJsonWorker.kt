package com.code7.fandeck.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.code7.fandeck.FanDeckApp
import com.code7.fandeck.data.model.StatsJson
import com.code7.fandeck.data.stats.StatsJsonFetcher
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.data.content.packAthlete
import com.code7.fandeck.domain.isQuietHours
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

/**
 * Schedule for the stats JSON background worker.
 * Runs about every 2 hours (min 2h, max 24h) when there is a network
 * and a soccer pack player is pinned with alerts on.
 */
object StatsJsonSchedule {
    const val WORK_NAME = "stats-json"
    private const val MIN_INTERVAL = 2L
    private const val MAX_INTERVAL = 24L

    /**
     * Enqueue the periodic work while any pin has alerts on and cancels it otherwise.
     * Never returns for a live flow.
     */
    suspend fun follow(
        pins: () -> List<Pin>,
        workManager: WorkManager,
    ) {
        val hasAlerts = pins().any { it.notify }
        if (hasAlerts) {
            enqueue(workManager)
        } else {
            workManager.cancelUniqueWork(WORK_NAME)
        }
    }

    private fun enqueue(workManager: WorkManager) {
        val request = PeriodicWorkRequestBuilder<StatsJsonWorker>(MIN_INTERVAL, TimeUnit.HOURS, MAX_INTERVAL, TimeUnit.HOURS)
            .setConstraints(CONNECTED)
            .build()
        workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    private val CONNECTED = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
}

/**
 * The stats JSON worker: fetches `stats.json` with ETag, merges with pack data,
 * compares pinned players against their snapshots, and posts alerts.
 *
 * The first read after an update saves a new snapshot without alerting.
 * Alerts are suppressed during quiet hours (22:00 to 08:00 local time).
 */
class StatsJsonWorker(
    context: Context,
    params: androidx.work.WorkerParameters,
    private val deps: StatsJsonDeps,
) : androidx.work.CoroutineWorker(context, params) {
    /** Used by WorkManager's default factory. */
    constructor(context: Context, params: androidx.work.WorkerParameters) :
        this(context, params, StatsJsonDeps.from(context))

    override suspend fun doWork(): Result {
        val etag = deps.readEtag()
        val fetchResult = StatsJsonFetcher.fetch(deps.client, etag, deps.json)

        return when (fetchResult) {
            is StatsJsonFetcher.Result.Success -> {
                deps.writeEtag(fetchResult.etag)
                val check = StatsJsonCheck(
                    users = deps.users,
                    sports = { deps.container.contentRepository.index.value?.sports.orEmpty() },
                    packAthlete = { id -> deps.container.contentRepository.packAthlete(id) },
                    notifier = { sports -> PinnedNotifier(applicationContext, sports) },
                    followed = { deps.settingsRepository.followedSports.first() },
                    quietHours = { isQuietHours() },
                )
                if (check.run(fetchResult.data)) {
                    Result.success()
                } else {
                    Result.retry()
                }
            }
            is StatsJsonFetcher.Result.NotModified -> {
                // Nothing changed; keep the old ETag.
                deps.writeEtag(fetchResult.etag)
                Result.success()
            }
            is StatsJsonFetcher.Result.Failed -> {
                // Network error or unexpected status: retry later.
                Result.retry()
            }
        }
    }
}

/** Dependencies for [StatsJsonWorker]. */
class StatsJsonDeps(
    val container: com.code7.fandeck.AppContainer,
    val users: UserRepository,
    val settingsRepository: com.code7.fandeck.data.settings.SettingsRepository,
    val client: io.ktor.client.HttpClient,
    val json: kotlinx.serialization.json.Json,
    val readEtag: () -> String?,
    val writeEtag: (String) -> Unit,
) {
    companion object {
        const val SHARED_PREFS_NAME = "stats_json"
        const val ETAG_KEY = "etag"

        fun from(context: Context): StatsJsonDeps {
            val app = context.applicationContext as FanDeckApp
            val container = app.container
            val ktorClient = io.ktor.client.HttpClient(io.ktor.client.engine.okhttp.OkHttp)
            return StatsJsonDeps(
                container = container,
                users = container.userRepository,
                settingsRepository = container.settingsRepository,
                client = ktorClient,
                json = container.json,
                readEtag = {
                    val prefs = context.getSharedPreferences(SHARED_PREFS_NAME, Context.MODE_PRIVATE)
                    prefs.getString(ETAG_KEY, null)
                },
                writeEtag = { etag ->
                    val prefs = context.getSharedPreferences(SHARED_PREFS_NAME, Context.MODE_PRIVATE)
                    prefs.edit().putString(ETAG_KEY, etag).apply()
                },
            )
        }
    }
}

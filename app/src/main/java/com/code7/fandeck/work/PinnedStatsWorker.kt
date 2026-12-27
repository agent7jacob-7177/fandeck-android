package com.code7.fandeck.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.code7.fandeck.FanDeckApp
import com.code7.fandeck.data.content.packAthlete
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.data.stats.StatsFile
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.data.wikidata.WikidataApi
import kotlinx.coroutines.flow.first

/** What the check needs. [sports] suspends until the content index is loaded; [packAthlete] is read after it. */
class PinnedStatsDeps(
    val users: UserRepository,
    val wikidata: WikidataApi,
    val packAthlete: (String) -> Athlete? = { null },
    val followed: suspend () -> Set<String> = { Sports.ALL.toSet() },
    val statsFile: () -> StatsFile? = { null },
    val clock: LocalClock = LocalClock(),
    val sports: suspend () -> List<SportConfig>,
) {
    companion object {
        fun from(context: Context): PinnedStatsDeps {
            val container = (context.applicationContext as FanDeckApp).container
            return PinnedStatsDeps(
                container.userRepository,
                container.wikidataApi,
                container.contentRepository::packAthlete,
                { container.settingsRepository.followedSports.first() },
                { container.contentRepository.stats.value },
            ) {
                container.ready.first { it }
                container.contentRepository.index.value
                    ?.sports
                    .orEmpty()
            }
        }
    }
}

/**
 * The daily check of pinned athletes with alerts on. The first check of a pin only saves its snapshot. For
 * soccer pack players it does the awards; their numbers are [StatsCheckWorker]'s.
 */
class PinnedStatsWorker(
    context: Context,
    params: WorkerParameters,
    private val deps: PinnedStatsDeps,
) : CoroutineWorker(context, params) {
    /** Used by WorkManager's default factory. */
    constructor(context: Context, params: WorkerParameters) :
        this(context, params, PinnedStatsDeps.from(context))

    override suspend fun doWork(): Result {
        val morning =
            AndroidMorningAlerts(deps.clock) {
                StatsCheckSchedule.bookMorning(WorkManager.getInstance(applicationContext), it)
            }
        val check =
            PinnedStatsCheck(
                deps.users,
                deps.wikidata,
                deps.sports,
                { sports -> PinnedNotifier(applicationContext, sports) },
                morning,
                deps.packAthlete,
                deps.followed,
                deps.statsFile,
            )
        return if (check.run()) Result.success() else Result.retry()
    }
}
